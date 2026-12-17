package com.alifinance.paymaster.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.entity.AttachmentEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copies picked files into private storage so attachments survive the source being deleted. */
@Singleton
class AttachmentStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
) {
    val directory: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(a: AttachmentEntity) = File(directory, a.storedName)

    suspend fun add(transactionId: Long, uri: Uri): AttachmentEntity = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = "attachment"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                name = c.getString(0) ?: name
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        require(size < 0 || size <= MAX_BYTES) { "too_large" }
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val ext = name.substringAfterLast('.', "").take(8).filter { it.isLetterOrDigit() }
        val stored = UUID.randomUUID().toString() + if (ext.isNotEmpty()) ".$ext" else ""
        val target = File(directory, stored)
        var copied = 0L
        resolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "unreadable" }
            target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    copied += n
                    if (copied > MAX_BYTES) { target.delete(); throw IllegalArgumentException("too_large") }
                    out.write(buf, 0, n)
                }
            }
        }
        val entity = AttachmentEntity(transactionId = transactionId, displayName = name, mimeType = mime, sizeBytes = copied, storedName = stored)
        try {
            entity.copy(id = db.transactionDao().insertAttachment(entity))
        } catch (e: Exception) {
            target.delete(); throw e
        }
    }

    suspend fun remove(id: Long) = withContext(Dispatchers.IO) {
        val a = db.transactionDao().getAttachment(id) ?: return@withContext
        db.transactionDao().deleteAttachment(id)
        File(directory, a.storedName).delete()
    }

    /** Removes files that no row references any more (after deletes or cascades). */
    suspend fun cleanupOrphans() = withContext(Dispatchers.IO) {
        val known = db.transactionDao().allAttachments().map { it.storedName }.toSet()
        directory.listFiles()?.filter { it.isFile && it.name !in known }?.forEach { it.delete() }
    }

    companion object {
        const val DIR = "attachments"
        const val MAX_BYTES = 20L * 1024 * 1024
    }
}
