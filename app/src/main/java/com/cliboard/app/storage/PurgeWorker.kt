package com.cliboard.app.storage

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cliboard.app.CliboardApplication

class PurgeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CliboardApplication
            ?: return Result.failure()

        return try {
            val container = app.appContainer
            val prefs = container.preferencesRepository.currentPreferences()
            container.purgeOrchestrator.runFullMaintenance(
                maxCacheBytes = prefs.maxCacheBytes,
                recordTimestamp = true
            )
            Result.success()
        } catch (t: Throwable) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }

    private companion object {
        const val MAX_RETRY_ATTEMPTS: Int = 3
    }
}
