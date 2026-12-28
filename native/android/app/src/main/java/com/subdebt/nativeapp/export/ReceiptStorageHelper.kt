package com.subdebt.nativeapp.export

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

data class StoredReceiptFile(
    val relativePath: String,
    val mimeType: String,
    val byteSize: Long,
    val displayName: String,
)

object ReceiptStorageHelper {
    private const val RECEIPTS_DIR = "receipts"
    private const val MAX_BYTES = 10L * 1024L * 1024L

    fun copyFromPickerUri(
        context: Context,
        uri: Uri,
        displayName: String,
    ): Result<StoredReceiptFile> =
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "image/jpeg"
            require(mime.startsWith("image/") || mime == "application/pdf") { "Unsupported file type." }
            val dir = File(context.noBackupFilesDir, RECEIPTS_DIR).apply { mkdirs() }
            val ext =
                when {
                    mime == "application/pdf" -> "pdf"
                    mime.contains("png") -> "png"
                    mime.contains("webp") -> "webp"
                    else -> "jpg"
                }
            val rel = "$RECEIPTS_DIR/${UUID.randomUUID()}.$ext"
            val dest = File(context.noBackupFilesDir, rel)
            var written = 0L
            resolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Could not open selected file." }
                dest.outputStream().use { output ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        written += read
                        if (written > MAX_BYTES) {
                            dest.delete()
                            error("File exceeds 10 MB limit.")
                        }
                        output.write(buf, 0, read)
                    }
                }
            }
            StoredReceiptFile(rel, mime, written, displayName.ifBlank { "Receipt.$ext" })
        }

    fun resolveFile(
        context: Context,
        relativePath: String,
    ): File? {
        val file = File(context.noBackupFilesDir, relativePath)
        return file.takeIf { it.exists() && it.isFile }
    }

    fun deleteFile(
        context: Context,
        relativePath: String,
    ) {
        File(context.noBackupFilesDir, relativePath).delete()
    }
}
