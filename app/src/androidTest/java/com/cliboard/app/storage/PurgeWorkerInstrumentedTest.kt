package com.cliboard.app.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.cliboard.app.CliboardApplication
import com.cliboard.app.data.local.EphemeralCaptureEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PurgeWorkerInstrumentedTest {

    @After
    fun tearDown() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>() as CliboardApplication
        app.appContainer.ephemeralRepository.purgeAll()
    }

    @Test
    fun purgeWorker_deletesExpiredEntriesAndRetainsActiveEntries() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>() as CliboardApplication
        val container = app.appContainer
        val now = container.clock.nowMillis()

        val expiredFile = container.fileStore.writeBytesAtomic("worker-expired.png", ByteArray(64))
        val activeFile = container.fileStore.writeBytesAtomic("worker-active.png", ByteArray(64))

        container.captureDao.insert(
            EphemeralCaptureEntity(
                id = "w-expired",
                fileName = expiredFile.fileName,
                filePath = expiredFile.file.absolutePath,
                mimeType = "image/png",
                width = 32,
                height = 32,
                sizeBytes = expiredFile.sizeBytes,
                createdAtMillis = now - 90_000_000L,
                expiresAtMillis = now - 1_000L
            )
        )
        container.captureDao.insert(
            EphemeralCaptureEntity(
                id = "w-active",
                fileName = activeFile.fileName,
                filePath = activeFile.file.absolutePath,
                mimeType = "image/png",
                width = 32,
                height = 32,
                sizeBytes = activeFile.sizeBytes,
                createdAtMillis = now,
                expiresAtMillis = now + 86_400_000L
            )
        )

        val worker = TestListenableWorkerBuilder<PurgeWorker>(app).build()
        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertFalse(expiredFile.file.exists())
        assertNull(container.captureDao.getById("w-expired"))
        assertTrue(activeFile.file.exists())
        assertNotNull(container.captureDao.getById("w-active"))
    }
}
