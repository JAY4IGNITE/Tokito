package com.teamtokito.tokito.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Keeps the phone and the paired laptop in step in the background, not only while the Device sync screen is open. */
class ThreatSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    // A laptop that is off or on another network is normal; the next run tries again.
    override suspend fun doWork(): Result { ThreatSync.sync(applicationContext); return Result.success() }

    companion object {
        private const val NAME = "tokito_threat_sync"

        /** Runs every 15 minutes (the minimum) while a laptop is paired, and not at all otherwise. */
        fun refresh(context: Context) {
            val wm = WorkManager.getInstance(context)
            if (ThreatSync.pairedWith(context) == null) { wm.cancelUniqueWork(NAME); return }
            val request = PeriodicWorkRequestBuilder<ThreatSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()) // Wi-Fi, where the laptop is
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
