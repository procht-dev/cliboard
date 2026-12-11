package com.cliboard.app.data

import android.graphics.Bitmap
import com.cliboard.app.core.Clock
import com.cliboard.app.core.DispatcherProvider
import com.cliboard.app.data.local.EphemeralCaptureDao
import com.cliboard.app.data.local.EphemeralCaptureEntity
import com.cliboard.app.data.model.CaptureFormat
import com.cliboard.app.data.model.EphemeralCapture
import com.cliboard.app.data.preferences.UserPreferencesRepository
import com.cliboard.app.storage.EphemeralFileStore
import com.cliboard.app.storage.PurgeOrchestrator
import com.cliboard.app.storage.PurgeReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class EphemeralRepository(
    private val dao: EphemeralCaptureDao,
    private val fileStore: EphemeralFileStore,
    private val purgeOrchestrator: PurgeOrchestrator,
    private val preferencesRepository: UserPreferencesRepository,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) {
    /**
     * Emits only non-expired captures, filtering lazily against the current clock on every emission.
     */
    fun observeActiveCaptures(): Flow<List<EphemeralCapture>> =
        dao.observeAll().map { entities ->
            val now = clock.nowMillis()
            entities
                .asSequence()
                .map { it.toDomain() }
                .filterNot { it.isExpired(now) }
                .toList()
        }

    suspend fun saveBitmap(
        bitmap: Bitmap,
        formatOverride: CaptureFormat? = null,
        recycleSource: Boolean = false
    ): EphemeralCapture = withContext(dispatchers.io) {
        try {
            val prefs = preferencesRepository.currentPreferences()
            val format = formatOverride ?: prefs.captureFormat
            val id = UUID.randomUUID().toString()
            val fileName = "$id.${format.extension}"
            val width = bitmap.width
            val height = bitmap.height

            val stored = fileStore.writeBitmapAtomic(
                fileName = fileName,
                bitmap = bitmap,
                format = format
            )

            persistAndMaintain(
                id = id,
                fileName = stored.fileName,
                filePath = stored.file.absolutePath,
                mimeType = format.mimeType,
                width = width,
                height = height,
                sizeBytes = stored.sizeBytes,
                ttlMillis = prefs.ttlMillis,
                maxCacheBytes = prefs.maxCacheBytes
            )
        } finally {
            if (recycleSource && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    suspend fun saveEncodedBytes(
        bytes: ByteArray,
        width: Int,
        height: Int,
        format: CaptureFormat = CaptureFormat.PNG,
        ttlMillisOverride: Long? = null,
        maxCacheBytesOverride: Long? = null
    ): EphemeralCapture = withContext(dispatchers.io) {
        val prefs = preferencesRepository.currentPreferences()
        val id = UUID.randomUUID().toString()
        val fileName = "$id.${format.extension}"

        val stored = fileStore.writeBytesAtomic(fileName, bytes)

        persistAndMaintain(
            id = id,
            fileName = stored.fileName,
            filePath = stored.file.absolutePath,
            mimeType = format.mimeType,
            width = width,
            height = height,
            sizeBytes = stored.sizeBytes,
            ttlMillis = ttlMillisOverride ?: prefs.ttlMillis,
            maxCacheBytes = maxCacheBytesOverride ?: prefs.maxCacheBytes
        )
    }

    suspend fun getCaptureIfActive(id: String): EphemeralCapture? = withContext(dispatchers.io) {
        val entity = dao.getById(id) ?: return@withContext null
        val domain = entity.toDomain()
        if (domain.isExpired(clock.nowMillis())) {
            fileStore.deleteFile(entity.fileName)
            dao.deleteById(entity.id)
            return@withContext null
        }
        domain
    }

    suspend fun markPromotedToGallery(id: String) = withContext(dispatchers.io) {
        dao.markPromotedToGallery(id)
    }

    suspend fun deleteCapture(id: String): Boolean = withContext(dispatchers.io) {
        val entity = dao.getById(id) ?: return@withContext false
        fileStore.deleteFile(entity.fileName)
        dao.deleteById(id) > 0
    }

    suspend fun runPurgeNow(): PurgeReport = withContext(dispatchers.io) {
        val prefs = preferencesRepository.currentPreferences()
        purgeOrchestrator.runFullMaintenance(
            maxCacheBytes = prefs.maxCacheBytes,
            recordTimestamp = true
        )
    }

    suspend fun purgeAll(): Int = withContext(dispatchers.io) {
        purgeOrchestrator.purgeAll()
    }

    private suspend fun persistAndMaintain(
        id: String,
        fileName: String,
        filePath: String,
        mimeType: String,
        width: Int,
        height: Int,
        sizeBytes: Long,
        ttlMillis: Long,
        maxCacheBytes: Long
    ): EphemeralCapture {
        val now = clock.nowMillis()
        val capture = EphemeralCapture(
            id = id,
            fileName = fileName,
            filePath = filePath,
            mimeType = mimeType,
            width = width,
            height = height,
            sizeBytes = sizeBytes,
            createdAtMillis = now,
            expiresAtMillis = now + ttlMillis,
            promotedToGallery = false
        )
        dao.insert(EphemeralCaptureEntity.fromDomain(capture))
        purgeOrchestrator.runFullMaintenance(
            maxCacheBytes = maxCacheBytes,
            protectedId = id,
            recordTimestamp = false
        )
        return capture
    }
}
