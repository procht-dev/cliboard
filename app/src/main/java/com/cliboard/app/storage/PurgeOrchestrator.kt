package com.cliboard.app.storage

import com.cliboard.app.core.Clock
import com.cliboard.app.data.local.EphemeralCaptureDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PurgeReport(
    val expiredRemoved: Int = 0,
    val lruEvicted: Int = 0,
    val orphanFilesRemoved: Int = 0,
    val freedBytes: Long = 0L,
    val remainingBytes: Long = 0L
)

/**
 * Coordinates dual-layer ephemeral cache maintenance:
 * 1. Strict TTL expiry removal (files + Room rows + orphan disk sweep).
 * 2. LRU byte-cap enforcement (default 150 MB) protecting the active newly-saved capture.
 * 3. Re-arming the next exact-expiry WorkManager job whenever active items remain.
 */
class PurgeOrchestrator(
    private val dao: EphemeralCaptureDao,
    private val fileStore: EphemeralFileStore,
    private val clock: Clock,
    private val purgeScheduler: PurgeScheduler,
    private val onPurgeCompleted: suspend (timestampMillis: Long) -> Unit = {}
) {
    private val mutex = Mutex()

    suspend fun purgeExpired(recordTimestamp: Boolean = true): PurgeReport = mutex.withLock {
        purgeExpiredLocked(recordTimestamp)
    }

    suspend fun enforceLruCap(
        maxCacheBytes: Long,
        protectedId: String? = null
    ): PurgeReport = mutex.withLock {
        enforceLruCapLocked(maxCacheBytes, protectedId)
    }

    suspend fun runFullMaintenance(
        maxCacheBytes: Long,
        protectedId: String? = null,
        recordTimestamp: Boolean = true
    ): PurgeReport = mutex.withLock {
        val expiredReport = purgeExpiredLocked(recordTimestamp = false)
        val lruReport = enforceLruCapLocked(maxCacheBytes, protectedId)
        val now = clock.nowMillis()
        scheduleNextFromDbLocked(now)
        if (recordTimestamp) {
            onPurgeCompleted(now)
        }
        PurgeReport(
            expiredRemoved = expiredReport.expiredRemoved,
            lruEvicted = lruReport.lruEvicted,
            orphanFilesRemoved = expiredReport.orphanFilesRemoved,
            freedBytes = expiredReport.freedBytes + lruReport.freedBytes,
            remainingBytes = lruReport.remainingBytes
        )
    }

    suspend fun purgeAll(): Int = mutex.withLock {
        val deletedRows = dao.deleteAll()
        fileStore.deleteAll()
        purgeScheduler.cancelNextExpirySweep()
        onPurgeCompleted(clock.nowMillis())
        deletedRows
    }

    private suspend fun purgeExpiredLocked(recordTimestamp: Boolean): PurgeReport {
        val now = clock.nowMillis()
        val expiredEntities = dao.getExpired(now)
        var freedBytes = 0L

        if (expiredEntities.isNotEmpty()) {
            for (entity in expiredEntities) {
                fileStore.deleteFile(entity.fileName)
                freedBytes += entity.sizeBytes
            }
            dao.deleteByIds(expiredEntities.map { it.id })
        }

        val trackedFileNames = dao.getAllFileNames().toSet()
        val orphansRemoved = fileStore.deleteOrphanFiles(trackedFileNames)
        val remainingBytes = dao.getTotalSizeBytes()

        scheduleNextFromDbLocked(now)
        if (recordTimestamp) {
            onPurgeCompleted(now)
        }

        return PurgeReport(
            expiredRemoved = expiredEntities.size,
            orphanFilesRemoved = orphansRemoved,
            freedBytes = freedBytes,
            remainingBytes = remainingBytes
        )
    }

    private suspend fun enforceLruCapLocked(
        maxCacheBytes: Long,
        protectedId: String?
    ): PurgeReport {
        var currentBytes = dao.getTotalSizeBytes()
        if (currentBytes <= maxCacheBytes) {
            return PurgeReport(remainingBytes = currentBytes)
        }

        val oldestFirst = dao.getAllOldestFirst()
        val evictedIds = mutableListOf<String>()
        var freedBytes = 0L

        for (entity in oldestFirst) {
            if (currentBytes <= maxCacheBytes) break
            if (entity.id == protectedId) continue

            fileStore.deleteFile(entity.fileName)
            evictedIds += entity.id
            currentBytes = (currentBytes - entity.sizeBytes).coerceAtLeast(0L)
            freedBytes += entity.sizeBytes
        }

        if (evictedIds.isNotEmpty()) {
            dao.deleteByIds(evictedIds)
            scheduleNextFromDbLocked(clock.nowMillis())
        }

        return PurgeReport(
            lruEvicted = evictedIds.size,
            freedBytes = freedBytes,
            remainingBytes = dao.getTotalSizeBytes()
        )
    }

    private suspend fun scheduleNextFromDbLocked(nowMillis: Long) {
        val nextExpiry = dao.getNextExpiryMillis(nowMillis)
        if (nextExpiry != null) {
            val delay = (nextExpiry - nowMillis).coerceAtLeast(0L)
            purgeScheduler.scheduleNextExpirySweep(delay)
        } else {
            purgeScheduler.cancelNextExpirySweep()
        }
    }
}
