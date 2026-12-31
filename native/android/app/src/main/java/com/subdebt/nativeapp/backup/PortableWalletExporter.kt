package com.subdebt.nativeapp.backup

import com.subdebt.nativeapp.data.DomainWalletItem
import com.subdebt.nativeapp.data.DomainWalletMedia
import com.subdebt.nativeapp.data.SecurityRepository
import com.subdebt.nativeapp.security.SealedSecretEnvelope
import com.subdebt.nativeapp.security.WalletCryptoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object PortableWalletExporter {
    fun latestMediaBySlot(records: List<DomainWalletMedia>): List<DomainWalletMedia> =
        records
            .groupBy { it.slot }
            .mapNotNull { (_, slotRecords) -> slotRecords.maxByOrNull { it.createdAtEpochMs } }

    fun openItemPlaintext(item: DomainWalletItem): String {
        val env =
            SealedSecretEnvelope(
                item.ciphertextB64,
                item.ivB64,
                item.keyAlias,
                item.aadVersion.toInt(),
            )
        return WalletCryptoStore.open(env, "wallet:${item.id}").toString(Charsets.UTF_8)
    }

    fun openMediaBytes(
        mediaDir: File,
        itemId: String,
        rec: DomainWalletMedia,
    ): ByteArray? =
        runCatching {
            val file = resolveSafeMediaFile(mediaDir, rec.relativePath) ?: return@runCatching null
            if (!file.exists()) return@runCatching null
            val env = SealedSecretEnvelope(file.readText(Charsets.UTF_8), rec.ivB64, rec.keyAlias, 1)
            WalletCryptoStore.open(env, "wallet_media:$itemId:${rec.slot}")
        }.getOrNull()

    fun resolveSafeMediaFile(
        mediaDir: File,
        relativePath: String,
    ): File? {
        if (relativePath.isBlank()) return null
        return runCatching {
            val baseCanonical = mediaDir.canonicalPath + File.separator
            val candidate = File(mediaDir, relativePath)
            if (candidate.canonicalPath.startsWith(baseCanonical)) candidate else null
        }.getOrNull()
    }

    fun deleteSafeMediaFile(
        mediaDir: File,
        relativePath: String,
    ) {
        resolveSafeMediaFile(mediaDir, relativePath)?.takeIf { it.exists() }?.let { runCatching { it.delete() } }
    }

    suspend fun exportBundle(
        securityRepo: SecurityRepository,
        mediaDir: File,
        outputFile: File,
        setup: RecoverySetupMaterial,
        nowEpochMs: Long,
    ): Int {
        val items = securityRepo.listWalletItems(null, null, true).getOrThrow()
        val portableItems =
            items.map { item ->
                val plain = withContext(Dispatchers.IO) { openItemPlaintext(item) }
                PortableWalletEntry(
                    item.id,
                    item.category,
                    item.nickname,
                    item.issuer,
                    item.maskedLast4,
                    plain,
                    item.isArchived,
                    item.needsLegacyReview,
                    item.createdAtEpochMs,
                    item.updatedAtEpochMs,
                )
            }
        val portableMedia =
            items.flatMap { item ->
                val recs = latestMediaBySlot(securityRepo.listWalletMedia(item.id).getOrDefault(emptyList()))
                recs.mapNotNull { rec ->
                    val raw = withContext(Dispatchers.IO) { openMediaBytes(mediaDir, item.id, rec) }
                    raw?.let {
                        PortableWalletMediaEntry(
                            rec.id,
                            item.id,
                            rec.slot,
                            rec.mimeType,
                            it,
                            rec.createdAtEpochMs,
                        )
                    }
                }
            }
        val sealedB64 =
            withContext(Dispatchers.Default) {
                val bundle = PortableWalletBundle(portableItems, portableMedia, nowEpochMs)
                PortableWalletBundleCodec.sealBundle(bundle, setup)
            }
        withContext(Dispatchers.IO) {
            outputFile.parentFile?.mkdirs()
            outputFile.writeText(sealedB64, Charsets.UTF_8)
        }
        return portableItems.size
    }
}
