package com.cliboard.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cliboard.app.core.DispatcherProvider
import com.cliboard.app.data.model.CaptureFormat
import com.cliboard.app.data.preferences.UserPreferencesRepository
import com.cliboard.app.storage.EphemeralFileStore
import com.cliboard.app.storage.PurgeOrchestrator
import com.cliboard.app.testutil.FakeClock
import com.cliboard.app.testutil.InMemoryEphemeralCaptureDao
import com.cliboard.app.testutil.RecordingPurgeScheduler
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EphemeralRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `saveEncodedBytes sets 24h expiry and lazy read purges expired entry`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = object : DispatcherProvider {
            override val io: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val main: CoroutineDispatcher = testDispatcher
        }
        val clock = FakeClock(initialMillis = 100_000L)
        val dao = InMemoryEphemeralCaptureDao()
        val fileStore = EphemeralFileStore(tempFolder.root)
        val scheduler = RecordingPurgeScheduler()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "test_prefs.preferences_pb") }
        )
        val prefsRepo = UserPreferencesRepository(dataStore)
        val orchestrator = PurgeOrchestrator(dao, fileStore, clock, scheduler)
        val repository = EphemeralRepository(
            dao = dao,
            fileStore = fileStore,
            purgeOrchestrator = orchestrator,
            preferencesRepository = prefsRepo,
            clock = clock,
            dispatchers = dispatchers
        )

        val saved = repository.saveEncodedBytes(
            bytes = ByteArray(128) { 0xA },
            width = 1080,
            height = 2400,
            format = CaptureFormat.PNG
        )

        assertEquals(100_000L + 24L * 3_600_000L, saved.expiresAtMillis)
        assertEquals(1, repository.observeActiveCaptures().first().size)
        assertNotNull(repository.getCaptureIfActive(saved.id))

        // Advance past 24 hours without running background worker -> lazy read must block and purge
        clock.advanceByHours(24L)
        assertTrue(repository.observeActiveCaptures().first().isEmpty())
        assertNull(repository.getCaptureIfActive(saved.id))
        assertFalse(fileStore.resolveFile(saved.fileName).exists())
        assertNull(dao.getById(saved.id))
    }
}
