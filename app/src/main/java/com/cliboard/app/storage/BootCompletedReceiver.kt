package com.cliboard.app.storage

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-arms the periodic WorkManager sweep and queues an immediate maintenance pass
 * after device reboot or app update without performing blocking I/O on the main thread.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val scheduler = WorkManagerPurgeScheduler(context.applicationContext)
            scheduler.ensurePeriodicSweepScheduled()
            scheduler.scheduleNextExpirySweep(delayMillis = 0L)
        }
    }
}
