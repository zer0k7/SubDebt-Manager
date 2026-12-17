import { encryptVaultData, decryptVaultData, isEncryptedVaultPayload } from '../../utils/cryptoVault';
import { computeShortSha256 } from '../../utils/backupDigest';
import { CloudMediaManifest, ComprehensiveExportData } from '../../utils/exportData';
import { CloudBackupError, CloudBackupFileMeta, CloudCredentials, CloudProvider } from './types';

export const CLOUD_MEDIA_PREFIX = 'SubDebt_Media_';
export const CLOUD_AUTO_BACKUP_PREFIX = 'SubDebt_AutoBackup_';
export const CLOUD_MANUAL_BACKUP_PREFIX = 'SubDebt_CloudBackup_';
export const MAX_CLOUD_AUTO_BACKUPS = 2;

export const isCloudMediaFile = (fileName: string): boolean =>
  fileName.startsWith(CLOUD_MEDIA_PREFIX) && fileName.endsWith('.json');

export const isCloudSnapshotFile = (fileName: string): boolean =>
  !isCloudMediaFile(fileName) && fileName.endsWith('.json');

interface CloudMediaBlobPayload {
  type: 'subdebt_media_blob';
  version: 1;
  bucket: 'receipt' | 'wallet';
  fileName: string;
  base64: string;
}

const syncBucketMedia = async (
  provider: CloudProvider,
  creds: CloudCredentials,
  bucket: 'receipt' | 'wallet',
  imageMap: Record<string, string> | undefined,
  existingByName: Map<string, CloudBackupFileMeta>,
  encEnabled: boolean,
  masterPassword: string | null
): Promise<Record<string, string> | undefined> => {
  if (!imageMap || Object.keys(imageMap).length === 0) return undefined;

  const manifest: Record<string, string> = {};
  for (const [origName, base64] of Object.entries(imageMap)) {
    if (!origName || typeof base64 !== 'string' || base64.length === 0) continue;
    const hash = await computeShortSha256(`${bucket}:${base64}`, 20);
    const cloudName = `${CLOUD_MEDIA_PREFIX}${bucket}_${hash}.json`;

    if (!existingByName.has(cloudName)) {
      const blob: CloudMediaBlobPayload = {
        type: 'subdebt_media_blob',
        version: 1,
        bucket,
        fileName: origName,
        base64,
      };
      let content = JSON.stringify(blob);
      if (encEnabled && masterPassword) {
        content = await encryptVaultData(content, masterPassword);
      }
      const uploadedMeta = await provider.upload(creds, cloudName, content);
      existingByName.set(cloudName, uploadedMeta);
    }

    manifest[origName] = cloudName;
  }

  return Object.keys(manifest).length > 0 ? manifest : undefined;
};

export const prepareIncrementalCloudExport = async (
  provider: CloudProvider,
  creds: CloudCredentials,
  exportData: ComprehensiveExportData & { triggerType?: string },
  encEnabled: boolean,
  masterPassword: string | null
): Promise<{
  payload: ComprehensiveExportData & { triggerType?: string };
  existingFiles: CloudBackupFileMeta[];
  referencedMediaNames: Set<string>;
}> => {
  const existingFiles = await provider.list(creds);
  const existingByName = new Map(existingFiles.map((f) => [f.name, f]));

  const receiptManifest = await syncBucketMedia(
    provider,
    creds,
    'receipt',
    exportData.receiptImages,
    existingByName,
    encEnabled,
    masterPassword
  );
  const walletManifest = await syncBucketMedia(
    provider,
    creds,
    'wallet',
    exportData.walletImages,
    existingByName,
    encEnabled,
    masterPassword
  );

  const mediaManifest: CloudMediaManifest = {};
  const referencedMediaNames = new Set<string>();

  if (receiptManifest) {
    mediaManifest.receiptImages = receiptManifest;
    Object.values(receiptManifest).forEach((name) => referencedMediaNames.add(name));
  }
  if (walletManifest) {
    mediaManifest.walletImages = walletManifest;
    Object.values(walletManifest).forEach((name) => referencedMediaNames.add(name));
  }

  const hasManifest = Boolean(receiptManifest || walletManifest);
  const trimmedData: ComprehensiveExportData & { triggerType?: string } = {
    ...exportData,
    receiptImages: undefined,
    walletImages: undefined,
    mediaManifest: hasManifest ? mediaManifest : undefined,
  };

  return {
    payload: trimmedData,
    existingFiles: Array.from(existingByName.values()),
    referencedMediaNames,
  };
};

export const hydrateCloudMediaForRestore = async (
  provider: CloudProvider,
  creds: CloudCredentials,
  data: any,
  candidatePassword?: string
): Promise<void> => {
  const manifest = data?.mediaManifest as CloudMediaManifest | undefined;
  if (!manifest) return;

  const receiptRefs = Object.entries(manifest.receiptImages || {});
  const walletRefs = Object.entries(manifest.walletImages || {});
  if (receiptRefs.length === 0 && walletRefs.length === 0) return;

  const cloudFiles = await provider.list(creds);
  const byName = new Map(cloudFiles.map((f) => [f.name, f]));

  const downloadBlob = async (origName: string, cloudFileName: string): Promise<string> => {
    const targetFile = byName.get(cloudFileName);
    if (!targetFile) {
      throw new CloudBackupError(`Missing cloud media attachment (${origName}). Restore aborted safely.`);
    }
    let rawContent = await provider.download(creds, targetFile);
    let parsed: any;
    try {
      parsed = JSON.parse(rawContent);
    } catch {
      throw new CloudBackupError(`Corrupted cloud media attachment (${origName}).`);
    }
    if (isEncryptedVaultPayload(parsed)) {
      if (!candidatePassword) {
        throw new CloudBackupError(`Master password required to decrypt attached photo (${origName}).`);
      }
      const decrypted = await decryptVaultData(rawContent, candidatePassword);
      parsed = JSON.parse(decrypted);
    }
    if (!parsed || typeof parsed.base64 !== 'string' || parsed.base64.length === 0) {
      throw new CloudBackupError(`Invalid photo payload (${origName}).`);
    }
    return parsed.base64;
  };

  if (receiptRefs.length > 0) {
    const restoredReceipts: Record<string, string> = { ...(data.receiptImages || {}) };
    for (const [origName, cloudFileName] of receiptRefs) {
      if (!restoredReceipts[origName]) {
        restoredReceipts[origName] = await downloadBlob(origName, cloudFileName);
      }
    }
    data.receiptImages = restoredReceipts;
  }

  if (walletRefs.length > 0) {
    const restoredWallet: Record<string, string> = { ...(data.walletImages || {}) };
    for (const [origName, cloudFileName] of walletRefs) {
      if (!restoredWallet[origName]) {
        restoredWallet[origName] = await downloadBlob(origName, cloudFileName);
      }
    }
    data.walletImages = restoredWallet;
  }
};

export const enforceCloudRetention = async (
  provider: CloudProvider,
  creds: CloudCredentials,
  newlyUploadedFileName: string,
  currentReferencedMedia: Set<string>,
  storedPassword: string | null
): Promise<void> => {
  try {
    const allFiles = await provider.list(creds);
    const hasNewUpload = allFiles.some((f) => f.name === newlyUploadedFileName);
    if (!hasNewUpload) return;

    const autoSnapshots = allFiles
      .filter((f) => f.name.startsWith(CLOUD_AUTO_BACKUP_PREFIX) && f.name.endsWith('.json'))
      .sort((a, b) => new Date(b.modifiedAt).getTime() - new Date(a.modifiedAt).getTime());

    const staleAutoSnapshots = autoSnapshots.slice(MAX_CLOUD_AUTO_BACKUPS);
    for (const stale of staleAutoSnapshots) {
      try {
        await provider.delete(creds, stale);
      } catch {}
    }

    const staleIds = new Set(staleAutoSnapshots.map((s) => s.id));
    const retainedSnapshots = allFiles.filter(
      (f) => isCloudSnapshotFile(f.name) && f.name !== newlyUploadedFileName && !staleIds.has(f.id)
    );

    const allReferencedMedia = new Set(currentReferencedMedia);
    for (const snap of retainedSnapshots) {
      try {
        let content = await provider.download(creds, snap);
        let parsed = JSON.parse(content);
        if (isEncryptedVaultPayload(parsed)) {
          if (!storedPassword) return;
          content = await decryptVaultData(content, storedPassword);
          parsed = JSON.parse(content);
        }
        const manifest = parsed?.mediaManifest as CloudMediaManifest | undefined;
        if (manifest) {
          Object.values(manifest.receiptImages || {}).forEach((name) => allReferencedMedia.add(name));
          Object.values(manifest.walletImages || {}).forEach((name) => allReferencedMedia.add(name));
        }
      } catch {
        return;
      }
    }

    const orphanMediaFiles = allFiles.filter(
      (f) => isCloudMediaFile(f.name) && !allReferencedMedia.has(f.name)
    );
    for (const orphan of orphanMediaFiles) {
      try {
        await provider.delete(creds, orphan);
      } catch {}
    }
  } catch {}
};
