package com.cliboard.app.storage

import com.cliboard.app.data.local.EphemeralCaptureEntity
import com.cliboard.app.testutil.FakeClock
import com.cliboard.app.testutil.InMemoryEphemeralCaptureDao
import com.cliboard.app.testutil.RecordingPurgeScheduler
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PurgeOrchestratorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val twentyFourHoursMs = 24L * 60L * 60L * 1_000L

    @Test
    fun `24 hour TTL boundary retains item 1ms early and purges at exact expiry`() = runTest {
        val clock = FakeClock(initialMillis = 1_000_000L)
        val dao = InMemoryEphemeralCaptureDao()
        val fileStore = EphemeralFileStore(tempFolder.root)
        val scheduler = RecordingPurgeScheduler()
        var recordedTimestamp = 0L

        val orchestrator = PurgeOrchestrator(
            dao = dao,
            fileStore = fileStore,
            clock = clock,
            purgeScheduler = scheduler,
            onPurgeCompleted = { recordedTimestamp = it }
        )

        val stored = fileStore.writeBytesAtomic("cap-1.png", ByteArray(256) { 0x7 })
        dao.insert(
            EphemeralCaptureEntity(
                id = "cap-1",
                fileName = stored.fileName,
                filePath = stored.file.absolutePath,
                mimeType = "image/png",
                width = 1080,
                height = 2400,
                sizeBytes = stored.sizeBytes,
                createdAtMillis = clock.nowMillis(),
                expiresAtMillis = clock.nowMillis() + twentyFourHoursMs
            )
        )

        // 23h 59m 59.999s -> still active
        clock.advanceByMillis(twentyFourHoursMs - 1L)
        val beforeExpiry = orchestrator.purgeExpired()
        assertEquals(0, beforeExpiry.expiredRemoved)
        assertTrue(stored.file.exists())
        assertNotNull(dao.getById("cap-1"))
        assertEquals(1L, scheduler.scheduledNextDelaysMillis.last())

        // Exact 24h 00m 00.000s -> strictly purged
        clock.advanceByMillis(1L)
        val atExpiry = orchestrator.purgeExpired()
        assertEquals(1, atExpiry.expiredRemoved)
        assertEquals(256L, atExpiry.freedBytes)
        assertEquals(0L, atExpiry.remainingBytes)
        assertFalse(stored.file.exists())
        assertNull(dao.getById("cap-1"))
        assertEquals(1, scheduler.cancelNextCount)
        assertEquals(clock.nowMillis(), recordedTimestamp)
    }

    @Test
    fun `mixed-age captures purge only expired entries and reschedule next exact expiry`() = runTest {
        val clock = FakeClock(initialMillis = 0L)
        val dao = InMemoryEphemeralCaptureDao()
        val fileStore = EphemeralFileStore(tempFolder.root)
        val scheduler = RecordingPurgeScheduler()
        val orchestrator = PurgeOrchestrator(dao, fileStore, clock, scheduler)

        suspend fun addCapture(id: String, createdHour: Long) {
            val createdMs = createdHour * 3_600_000L
            val stored = fileStore.writeBytesAtomic("$id.png", ByteArray(100))
            dao.insert(
                EphemeralCaptureEntity(
                    id = id,
                    fileName = stored.fileName,
                    filePath = stored.file.absolutePath,
                    mimeType = "image/png",
                    width = 100,
                    height = 100,
                    sizeBytes = stored.sizeBytes,
                    createdAtMillis = createdMs,
                    expiresAtMillis = createdMs + twentyFourHoursMs
                )
            )
        }

        addCapture("oldest", createdHour = 0L)
        addCapture("middle", createdHour = 12L)
        addCapture("newest", createdHour = 20L)

        // At hour 24, only "oldest" expires; "middle" expires at hour 36 (12h delay)
        clock.advanceByHours(24L)
        val report = orchestrator.purgeExpired()

        assertEquals(1, report.expiredRemoved)
        assertNull(dao.getById("oldest"))
        assertNotNull(dao.getById("middle"))
        assertNotNull(dao.getById("newest"))
        assertEquals(12L * 3_600_000L, scheduler.scheduledNextDelaysMillis.last())
    }

    @Test
    fun `LRU safety cap evicts oldest captures first and protects active capture`() = runTest {
        val clock = FakeClock(initialMillis = 10_000L)
        val dao = InMemoryEphemeralCaptureDao()
        val fileStore = EphemeralFileStore(tempFolder.root)
        val scheduler = RecordingPurgeScheduler()
        val orchestrator = PurgeOrchestrator(dao, fileStore, clock, scheduler)

        for (index in 1..4) {
            val stored = fileStore.writeBytesAtomic("lru-$index.png", ByteArray(60))
            dao.insert(
                EphemeralCaptureEntity(
                    id = "lru-$index",
                    fileName = stored.fileName,
                    filePath = stored.file.absolutePath,
                    mimeType = "image/png",
                    width = 64,
                    height = 64,
                    sizeBytes = stored.sizeBytes,
                    createdAtMillis = clock.nowMillis() + index * 1_000L,
                    expiresAtMillis = clock.nowMillis() + twentyFourHoursMs
                )
            )
        }

        // Total is 240 bytes; cap is 150 bytes -> oldest two (lru-1, lru-2) evicted -> 120 bytes left
        val report = orchestrator.enforceLruCap(maxCacheBytes = 150L, protectedId = "lru-4")

        assertEquals(2, report.lruEvicted)
        assertEquals(120L, report.freedBytes)
        assertEquals(120L, report.remainingBytes)
        assertNull(dao.getById("lru-1"))
        assertNull(dao.getById("lru-2"))
        assertNotNull(dao.getById("lru-3"))
        assertNotNull(dao.getById("lru-4"))
        assertFalse(fileStore.resolveFile("lru-1.png").exists())
        assertTrue(fileStore.resolveFile("lru-4.png").exists())
    }

    @Test
    fun `purgeAll wipes database rows, disk files, and cancels scheduled exact expiry`() = runTest {
        val clock = FakeClock(initialMillis = 5_000L)
        val dao = InMemoryEphemeralCaptureDao()
        val fileStore = EphemeralFileStore(tempFolder.root)
        val scheduler = RecordingPurgeScheduler()
        val orchestrator = PurgeOrchestrator(dao, fileStore, clock, scheduler)

        val stored = fileStore.writeBytesAtomic("wipe.png", ByteArray(128))
        dao.insert(
            EphemeralCaptureEntity(
                id = "wipe",
                fileName = stored.fileName,
                filePath = stored.file.absolutePath,
                mimeType = "image/png",
                width = 10,
                height = 10,
                sizeBytes = stored.sizeBytes,
                createdAtMillis = 5_000L,
                expiresAtMillis = 5_000L + twentyFourHoursMs
            )
        )

        val removed = orchestrator.purgeAll()

        assertEquals(1, removed)
        assertEquals(0L, dao.getTotalSizeBytes())
        assertTrue(fileStore.listManagedFiles().isEmpty())
        assertEquals(1, scheduler.cancelNextCount)
    }
}
