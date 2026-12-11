package com.cliboard.app.storage

import com.cliboard.app.data.local.EphemeralCaptureEntity
import com.cliboard.app.testutil.FakeClock
import com.cliboard.app.testutil.InMemoryEphemeralCaptureDao
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileProviderTtlGateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `gate allows open before expiry and blocks plus deletes at exact expiry`() = runTest {
        val clock = FakeClock(initialMillis = 10_000L)
        val dao = InMemoryEphemeralCaptureDao()
        val fileStore = EphemeralFileStore(tempFolder.root)
        val gate = DatabaseFileProviderTtlGate(dao, fileStore, clock)

        val ttlMs = 24L * 60L * 60L * 1_000L
        val stored = fileStore.writeBytesAtomic("gate-test.png", ByteArray(64))
        dao.insert(
            EphemeralCaptureEntity(
                id = "gate-1",
                fileName = stored.fileName,
                filePath = stored.file.absolutePath,
                mimeType = "image/png",
                width = 32,
                height = 32,
                sizeBytes = stored.sizeBytes,
                createdAtMillis = 10_000L,
                expiresAtMillis = 10_000L + ttlMs
            )
        )

        clock.advanceByMillis(ttlMs - 1L)
        assertTrue(gate.allowOpenAndPurgeIfExpired("gate-test.png"))
        assertTrue(stored.file.exists())

        clock.advanceByMillis(1L)
        assertFalse(gate.allowOpenAndPurgeIfExpired("gate-test.png"))
        assertFalse(stored.file.exists())
        assertNull(dao.getById("gate-1"))
    }

    @Test
    fun `gate denies untracked file and deletes orphan from disk`() {
        val clock = FakeClock()
        val dao = InMemoryEphemeralCaptureDao()
        val fileStore = EphemeralFileStore(tempFolder.root)
        val gate = DatabaseFileProviderTtlGate(dao, fileStore, clock)

        val orphan = fileStore.writeBytesAtomic("untracked.png", ByteArray(32))

        assertFalse(gate.allowOpenAndPurgeIfExpired("untracked.png"))
        assertFalse(orphan.file.exists())
    }
}
