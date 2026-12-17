package com.alifinance.paymaster.migration.paymaster

import java.io.File
import java.io.InputStream
import net.lingala.zip4j.ZipFile

/**
 * Reads a backup made by Paymaster 9.5 and extracts its database into private storage.
 *
 * Paymaster writes backups as `Paymaster_<date>.pbk`: a ZIP holding `paymaster.db` (a VACUUM
 * copy of its Room database) and `prefs.xml`. The ZIP is AES-256 encrypted with one password
 * compiled into every copy of that app, identical for all users and unrelated to any account,
 * licence or purchase. It is part of the file format, so it is used here only to read the
 * user's own records. A bare `paymaster.db` file is also accepted.
 *
 * The source stream is only read. Nothing is ever written back to it.
 */
class PaymasterBackupReader(private val maxBytes: Long = 512L * 1024 * 1024) {

    class ReadException(val code: Code, message: String? = null, cause: Throwable? = null) :
        Exception(message ?: code.name, cause) {
        enum class Code { NOT_PAYMASTER_BACKUP, NO_DATABASE_IN_BACKUP, CANNOT_DECRYPT, TOO_LARGE, IO_FAILURE }
    }

    /** Copies [input] into [workDir] and returns the extracted Paymaster database file. */
    fun extract(input: InputStream, workDir: File): File {
        workDir.deleteRecursively()
        workDir.mkdirs()
        val incoming = File(workDir, "incoming.bin")
        copyLimited(input, incoming)
        val header = incoming.inputStream().use { s -> ByteArray(16).also { s.read(it) } }
        return when {
            String(header, 0, 15, Charsets.US_ASCII) == "SQLite format 3" -> incoming
            header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() -> extractFromZip(incoming, workDir).also { incoming.delete() }
            else -> throw ReadException(ReadException.Code.NOT_PAYMASTER_BACKUP)
        }
    }

    private fun extractFromZip(zipFile: File, workDir: File): File {
        val zip = ZipFile(zipFile)
        if (!zip.isValidZipFile) throw ReadException(ReadException.Code.NOT_PAYMASTER_BACKUP)
        if (zip.isEncrypted) zip.setPassword(PASSWORD.toCharArray())
        // Only the database entry is read, by name, straight into a fixed file. No paths from the
        // archive are used, so a crafted entry name cannot write outside the work folder.
        val entry = zip.fileHeaders.firstOrNull { !it.isDirectory && it.fileName.substringAfterLast('/') == DB_ENTRY }
            ?: throw ReadException(ReadException.Code.NO_DATABASE_IN_BACKUP)
        val target = File(workDir, DB_ENTRY)
        try {
            zip.getInputStream(entry).use { copyLimited(it, target) }
        } catch (e: ReadException) {
            throw e
        } catch (e: Exception) {
            throw ReadException(ReadException.Code.CANNOT_DECRYPT, e.message, e)
        }
        val ok = target.length() > 100 && target.inputStream().use { s ->
            val b = ByteArray(16); s.read(b) == 16 && String(b, 0, 15, Charsets.US_ASCII) == "SQLite format 3"
        }
        if (!ok) throw ReadException(ReadException.Code.CANNOT_DECRYPT)
        return target
    }

    private fun copyLimited(input: InputStream, target: File) {
        var total = 0L
        try {
            target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw ReadException(ReadException.Code.TOO_LARGE)
                    out.write(buf, 0, n)
                }
            }
        } catch (e: ReadException) {
            throw e
        } catch (e: Exception) {
            throw ReadException(ReadException.Code.IO_FAILURE, e.message, e)
        }
    }

    companion object {
        const val DB_ENTRY = "paymaster.db"
        const val FILE_EXTENSION = "pbk"

        /** Format constant from Paymaster 9.5 (`od.c`): "paymaster" reversed, same for every user. */
        internal const val PASSWORD = "retsamyap"
    }
}
