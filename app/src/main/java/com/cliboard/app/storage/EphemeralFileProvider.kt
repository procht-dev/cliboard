package com.cliboard.app.storage

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import com.cliboard.app.core.Clock
import com.cliboard.app.data.local.EphemeralCaptureDao
import java.io.File
import java.io.FileNotFoundException

/**
 * Synchronous TTL enforcement gate invoked by EphemeralFileProvider.openFile()
 * whenever an external app (e.g., WhatsApp, Discord, Gboard) reads a pasted clipboard URI.
 */
fun interface FileProviderTtlGate {
    /**
     * Returns true if the file is active and permitted to be opened;
     * returns false (and purges expired artifacts) if expired or untracked.
     */
    fun allowOpenAndPurgeIfExpired(fileName: String): Boolean
}

class DatabaseFileProviderTtlGate(
    private val dao: EphemeralCaptureDao,
    private val fileStore: EphemeralFileStore,
    private val clock: Clock
) : FileProviderTtlGate {
    override fun allowOpenAndPurgeIfExpired(fileName: String): Boolean {
        val entity = dao.getByFileNameBlocking(fileName) ?: run {
            fileStore.deleteFile(fileName)
            return false
        }
        val now = clock.nowMillis()
        if (now >= entity.expiresAtMillis) {
            fileStore.deleteFile(entity.fileName)
            dao.deleteByIdBlocking(entity.id)
            return false
        }
        return true
    }
}

/**
 * Custom FileProvider guarding app-private ephemeral captures with a strict zero-wakeup TTL check.
 * Even if Android Doze delays WorkManager, expired screenshots become strictly unreadable
 * at exact millisecond T + TTL.
 */
class EphemeralFileProvider : FileProvider() {

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val fileName = uri.lastPathSegment
            ?: throw FileNotFoundException("Invalid ephemeral URI: $uri")

        val gate = ttlGate
        if (gate != null && !gate.allowOpenAndPurgeIfExpired(fileName)) {
            throw FileNotFoundException("Ephemeral capture expired or unavailable: $fileName")
        }

        return super.openFile(uri, mode)
    }

    companion object {
        @Volatile
        var ttlGate: FileProviderTtlGate? = null

        fun authority(context: Context): String = "${context.packageName}.fileprovider"

        fun uriForFile(context: Context, file: File): Uri =
            getUriForFile(context, authority(context), file)
    }
}
