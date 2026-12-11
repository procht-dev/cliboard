package com.cliboard.app.storage

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

interface PurgeScheduler {
    fun ensurePeriodicSweepScheduled()
    fun scheduleNextExpirySweep(delayMillis: Long)
    fun cancelNextExpirySweep()
}

class WorkManagerPurgeScheduler(
    private val workManager: WorkManager
) : PurgeScheduler {

    constructor(context: Context) : this(WorkManager.getInstance(context.applicationContext))

    override fun ensurePeriodicSweepScheduled() {
        val request = PeriodicWorkRequestBuilder<PurgeWorker>(
            repeatInterval = 1L,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
            flexTimeInterval = 15L,
            flexTimeIntervalUnit = TimeUnit.MINUTES
        ).build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    override fun scheduleNextExpirySweep(delayMillis: Long) {
        val clampedDelay = delayMillis.coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<PurgeWorker>()
            .setInitialDelay(clampedDelay, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_NEXT_EXPIRY_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    override fun cancelNextExpirySweep() {
        workManager.cancelUniqueWork(UNIQUE_NEXT_EXPIRY_WORK_NAME)
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME: String = "cliboard_periodic_purge"
        const val UNIQUE_NEXT_EXPIRY_WORK_NAME: String = "cliboard_exact_expiry_purge"
    }
}
