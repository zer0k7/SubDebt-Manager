export type CloudProviderId = 'googleDrive' | 'dropbox' | 'oneDrive' | 'webdav';

export interface CloudBackupFileMeta {
  id: string;
  name: string;
  modifiedAt: string;
  size: number;
}

export interface CloudCredentials {
  accessToken?: string;
  refreshToken?: string;
  expiresAt?: number;
  accountEmail?: string;
  serverUrl?: string;
  username?: string;
  password?: string;
}

export interface WebDavConfig {
  serverUrl: string;
  username: string;
  password: string;
}

export interface CloudConnection {
  providerId: CloudProviderId;
  accountLabel: string;
  connectedAt: string;
  lastBackupAt?: string;
}

export interface CloudProvider {
  id: CloudProviderId;
  connect: (config?: WebDavConfig) => Promise<{ creds: CloudCredentials; accountLabel: string }>;
  disconnect?: () => Promise<void>;
  ensureValidToken: (creds: CloudCredentials) => Promise<CloudCredentials>;
  upload: (creds: CloudCredentials, fileName: string, content: string) => Promise<CloudBackupFileMeta>;
  list: (creds: CloudCredentials) => Promise<CloudBackupFileMeta[]>;
  download: (creds: CloudCredentials, file: CloudBackupFileMeta) => Promise<string>;
  delete: (creds: CloudCredentials, file: CloudBackupFileMeta) => Promise<void>;
}

export class CloudBackupError extends Error {
  status?: number;

  constructor(message: string, status?: number) {
    super(message);
    this.status = status;
  }
}

export class CloudBackupPasswordError extends CloudBackupError {
  encryptedContent: string;

  constructor(message: string, encryptedContent: string) {
    super(message);
    this.encryptedContent = encryptedContent;
  }
}
