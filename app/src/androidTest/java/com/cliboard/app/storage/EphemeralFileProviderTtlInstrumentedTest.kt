package com.cliboard.app.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cliboard.app.core.Clock
import com.cliboard.app.data.local.EphemeralCaptureEntity
import com.cliboard.app.data.local.EphemeralDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileNotFoundException

@RunWith(AndroidJUnit4::class)
class EphemeralFileProviderTtlInstrumentedTest {

    private lateinit var context: Context
    private lateinit var db: EphemeralDatabase
    private lateinit var fileStore: EphemeralFileStore
    private var previousGate = EphemeralFileProvider.ttlGate

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = EphemeralDatabase.createInMemory(context)
        fileStore = EphemeralFileStore(context.filesDir)
        previousGate = EphemeralFileProvider.ttlGate
    }

    @After
    fun tearDown() {
        EphemeralFileProvider.ttlGate = previousGate
        db.close()
        fileStore.deleteAll()
    }

    @Test
    fun openFileDescriptor_succeedsBeforeExpiry_andThrowsPlusPurgesAfterExpiry() = runTest {
        var nowMillis = 50_000L
        val clock = Clock { nowMillis }
        val ttlMs = 24L * 60L * 60L * 1_000L
        EphemeralFileProvider.ttlGate = DatabaseFileProviderTtlGate(
            dao = db.ephemeralCaptureDao(),
            fileStore = fileStore,
            clock = clock
        )

        val stored = fileStore.writeBytesAtomic("ttl-provider-test.png", byteArrayOf(1, 2, 3, 4))
        db.ephemeralCaptureDao().insert(
            EphemeralCaptureEntity(
                id = "ttl-1",
                fileName = stored.fileName,
                filePath = stored.file.absolutePath,
                mimeType = "image/png",
                width = 16,
                height = 16,
                sizeBytes = stored.sizeBytes,
                createdAtMillis = nowMillis,
                expiresAtMillis = nowMillis + ttlMs
            )
        )

        val uri = EphemeralFileProvider.uriForFile(context, stored.file)

        // Active capture opens cleanly
        context.contentResolver.openFileDescriptor(uri, "r").use { pfd ->
            assertNotNull(pfd)
        }

        // Advance past 24h TTL -> ContentResolver open must fail and purge file + DB row
        nowMillis += ttlMs + 1L
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.close()
            fail("Expected FileNotFoundException after TTL expiry")
        } catch (_: FileNotFoundException) {
            // Expected
        }

        assertFalse("Expired file should be deleted on blocked open", stored.file.exists())
        assertNull("Expired DB row should be deleted on blocked open", db.ephemeralCaptureDao().getById("ttl-1"))
    }
}
