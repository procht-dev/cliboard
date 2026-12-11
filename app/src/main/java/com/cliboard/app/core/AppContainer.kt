package com.cliboard.app.core

import android.content.Context
import com.cliboard.app.clipboard.ClipboardWriter
import com.cliboard.app.data.EphemeralRepository
import com.cliboard.app.data.local.EphemeralDatabase
import com.cliboard.app.data.preferences.UserPreferencesRepository
import com.cliboard.app.storage.DatabaseFileProviderTtlGate
import com.cliboard.app.storage.EphemeralFileProvider
import com.cliboard.app.storage.EphemeralFileStore
import com.cliboard.app.storage.PurgeOrchestrator
import com.cliboard.app.storage.PurgeScheduler
import com.cliboard.app.storage.WorkManagerPurgeScheduler

/**
 * Lightweight manual dependency container keeping cold-start overhead and APK size minimal
 * for mobile gaming sessions.
 */
class AppContainer(
    context: Context,
    val clock: Clock = SystemClock,
    val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
    databaseOverride: EphemeralDatabase? = null,
    purgeSchedulerOverride: PurgeScheduler? = null
) {
    private val appContext = context.applicationContext

    val database: EphemeralDatabase = databaseOverride ?: EphemeralDatabase.create(appContext)
    val captureDao = database.ephemeralCaptureDao()
    val fileStore: EphemeralFileStore = EphemeralFileStore(appContext.filesDir)
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val purgeScheduler: PurgeScheduler =
        purgeSchedulerOverride ?: WorkManagerPurgeScheduler(appContext)

    val purgeOrchestrator: PurgeOrchestrator = PurgeOrchestrator(
        dao = captureDao,
        fileStore = fileStore,
        clock = clock,
        purgeScheduler = purgeScheduler,
        onPurgeCompleted = { timestamp ->
            preferencesRepository.recordLastPurgeTimestamp(timestamp)
        }
    )

    val ephemeralRepository: EphemeralRepository = EphemeralRepository(
        dao = captureDao,
        fileStore = fileStore,
        purgeOrchestrator = purgeOrchestrator,
        preferencesRepository = preferencesRepository,
        clock = clock,
        dispatchers = dispatchers
    )

    val clipboardWriter: ClipboardWriter = ClipboardWriter(
        context = appContext,
        fileStore = fileStore
    )

    fun attachFileProviderTtlGate() {
        EphemeralFileProvider.ttlGate = DatabaseFileProviderTtlGate(
            dao = captureDao,
            fileStore = fileStore,
            clock = clock
        )
    }
}
