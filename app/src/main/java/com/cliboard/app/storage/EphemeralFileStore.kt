package com.cliboard.app.storage

import android.graphics.Bitmap
import com.cliboard.app.data.model.CaptureFormat
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class StoredFile(
    val fileName: String,
    val file: File,
    val sizeBytes: Long
)

/**
 * Manages atomic, app-private screenshot storage inside <filesDir>/ephemeral/.
 * Never writes to MediaStore or shared external storage, and places a defensive .nomedia
 * marker inside the directory.
 */
class EphemeralFileStore(
    private val appFilesDir: File
) {
    val ephemeralDir: File
        get() = File(appFilesDir, EPHEMERAL_DIR_NAME)

    fun ensureDirectoryReady(): File {
        val dir = ephemeralDir
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Failed to create ephemeral directory: ${dir.absolutePath}")
        }
        val noMedia = File(dir, NO_MEDIA_FILE_NAME)
        if (!noMedia.exists()) {
            runCatching { noMedia.createNewFile() }
        }
        return dir
    }

    /**
     * Compresses a Bitmap directly to a temporary file stream and atomically renames it into place,
     * avoiding allocating a duplicate full-file ByteArray on the heap.
     */
    fun writeBitmapAtomic(
        fileName: String,
        bitmap: Bitmap,
        format: CaptureFormat
    ): StoredFile {
        validateFileName(fileName)
        val dir = ensureDirectoryReady()
        val tempFile = File(dir, ".$fileName$TEMP_SUFFIX")
        val targetFile = File(dir, fileName)

        try {
            FileOutputStream(tempFile).use { fos ->
                val ok = bitmap.compress(format.compressFormat, format.quality, fos)
                if (!ok) {
                    throw IOException("Bitmap compression returned false for $fileName (${format.name})")
                }
                fos.flush()
                fos.fd.sync()
            }
            moveAtomically(tempFile, targetFile)
            return StoredFile(
                fileName = fileName,
                file = targetFile,
                sizeBytes = targetFile.length()
            )
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    /**
     * Atomically writes raw pre-encoded image bytes (used in tests and direct stream pipelines).
     */
    fun writeBytesAtomic(fileName: String, bytes: ByteArray): StoredFile {
        validateFileName(fileName)
        val dir = ensureDirectoryReady()
        val tempFile = File(dir, ".$fileName$TEMP_SUFFIX")
        val targetFile = File(dir, fileName)

        try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            moveAtomically(tempFile, targetFile)
            return StoredFile(
                fileName = fileName,
                file = targetFile,
                sizeBytes = targetFile.length()
            )
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    fun resolveFile(fileName: String): File {
        validateFileName(fileName)
        return File(ephemeralDir, fileName)
    }

    fun deleteFile(fileName: String): Boolean {
        validateFileName(fileName)
        val file = File(ephemeralDir, fileName)
        return !file.exists() || file.delete()
    }

    fun listManagedFiles(): List<File> {
        val dir = ephemeralDir
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    file.name != NO_MEDIA_FILE_NAME &&
                    !file.name.endsWith(TEMP_SUFFIX)
            }
            .orEmpty()
    }

    fun deleteOrphanFiles(trackedFileNames: Set<String>): Int {
        var deleted = 0
        for (file in listManagedFiles()) {
            if (file.name !in trackedFileNames && file.delete()) {
                deleted++
            }
        }
        // Also sweep stale temp files left by crashed writes (older than 5 minutes)
        val dir = ephemeralDir
        val cutoff = System.currentTimeMillis() - STALE_TEMP_AGE_MS
        dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(TEMP_SUFFIX) && it.lastModified() < cutoff }
            ?.forEach { it.delete() }
        return deleted
    }

    fun deleteAll(): Int {
        var deleted = 0
        for (file in listManagedFiles()) {
            if (file.delete()) {
                deleted++
            }
        }
        return deleted
    }

    private fun moveAtomically(source: File, destination: File) {
        if (destination.exists()) {
            destination.delete()
        }
        if (!source.renameTo(destination)) {
            source.copyTo(destination, overwrite = true)
            source.delete()
        }
    }

    private fun validateFileName(fileName: String) {
        require(fileName.isNotBlank()) { "File name must not be blank" }
        require(
            !fileName.contains('/') &&
                !fileName.contains('\\') &&
                !fileName.contains("..")
        ) {
            "Unsafe file name rejected: $fileName"
        }
    }

    companion object {
        const val EPHEMERAL_DIR_NAME: String = "ephemeral"
        const val NO_MEDIA_FILE_NAME: String = ".nomedia"
        private const val TEMP_SUFFIX: String = ".tmp"
        private const val STALE_TEMP_AGE_MS: Long = 5L * 60L * 1_000L
    }
}
