package com.cliboard.app.testutil

import com.cliboard.app.core.Clock
import com.cliboard.app.data.local.EphemeralCaptureDao
import com.cliboard.app.data.local.EphemeralCaptureEntity
import com.cliboard.app.storage.PurgeScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeClock(initialMillis: Long = 1_700_000_000_000L) : Clock {
    private var currentMillis: Long = initialMillis

    override fun nowMillis(): Long = currentMillis

    fun setMillis(millis: Long) {
        currentMillis = millis
    }

    fun advanceByMillis(deltaMillis: Long) {
        currentMillis += deltaMillis
    }

    fun advanceByHours(hours: Long) {
        currentMillis += hours * 60L * 60L * 1_000L
    }
}

class RecordingPurgeScheduler : PurgeScheduler {
    var periodicScheduleCount: Int = 0
        private set
    val scheduledNextDelaysMillis: MutableList<Long> = mutableListOf()
    var cancelNextCount: Int = 0
        private set

    override fun ensurePeriodicSweepScheduled() {
        periodicScheduleCount++
    }

    override fun scheduleNextExpirySweep(delayMillis: Long) {
        scheduledNextDelaysMillis += delayMillis
    }

    override fun cancelNextExpirySweep() {
        cancelNextCount++
    }
}

/**
 * Pure-JVM fake Room DAO mirroring EphemeralCaptureDao SQL queries for sub-millisecond unit tests.
 */
class InMemoryEphemeralCaptureDao : EphemeralCaptureDao {
    private val items = MutableStateFlow<Map<String, EphemeralCaptureEntity>>(emptyMap())

    override fun observeActive(nowMillis: Long): Flow<List<EphemeralCaptureEntity>> =
        items.map { map ->
            map.values
                .filter { it.expiresAtMillis > nowMillis }
                .sortedByDescending { it.createdAtMillis }
        }

    override fun observeAll(): Flow<List<EphemeralCaptureEntity>> =
        items.map { map -> map.values.sortedByDescending { it.createdAtMillis } }

    override suspend fun getById(id: String): EphemeralCaptureEntity? = items.value[id]

    override suspend fun getByFileName(fileName: String): EphemeralCaptureEntity? =
        items.value.values.firstOrNull { it.fileName == fileName }

    override fun getByFileNameBlocking(fileName: String): EphemeralCaptureEntity? =
        items.value.values.firstOrNull { it.fileName == fileName }

    override suspend fun getExpired(nowMillis: Long): List<EphemeralCaptureEntity> =
        items.value.values.filter { it.expiresAtMillis <= nowMillis }

    override suspend fun getAllOldestFirst(): List<EphemeralCaptureEntity> =
        items.value.values.sortedBy { it.createdAtMillis }

    override suspend fun getAllFileNames(): List<String> =
        items.value.values.map { it.fileName }

    override suspend fun getNextExpiryMillis(nowMillis: Long): Long? =
        items.value.values
            .filter { it.expiresAtMillis > nowMillis }
            .minOfOrNull { it.expiresAtMillis }

    override suspend fun getTotalSizeBytes(): Long =
        items.value.values.sumOf { it.sizeBytes }

    override suspend fun insert(entity: EphemeralCaptureEntity) {
        items.value = items.value + (entity.id to entity)
    }

    override suspend fun markPromotedToGallery(id: String) {
        val current = items.value[id] ?: return
        items.value = items.value + (id to current.copy(promotedToGallery = true))
    }

    override suspend fun deleteById(id: String): Int = deleteByIdBlocking(id)

    override fun deleteByIdBlocking(id: String): Int {
        if (!items.value.containsKey(id)) return 0
        items.value = items.value - id
        return 1
    }

    override suspend fun deleteByIds(ids: List<String>): Int {
        val idSet = ids.toSet()
        val before = items.value.size
        items.value = items.value.filterKeys { it !in idSet }
        return before - items.value.size
    }

    override suspend fun deleteAll(): Int {
        val count = items.value.size
        items.value = emptyMap()
        return count
    }
}
