package com.teamtokito.tokito.email

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.teamtokito.tokito.db.AppDatabase
import java.util.concurrent.TimeUnit

/** Checks every connected inbox in the background, so a scam mail is flagged before it is opened. */
class EmailSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val (_, errors) = EmailRepository.syncAllAccounts(applicationContext, EmailFolder.INBOX)
        // Per-account errors (expired sign-in) are recorded on the account and shown in the app;
        // retrying them every 15 minutes would only drain the battery.
        return if (errors.isEmpty() || runAttemptCount >= 2) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "tokito_email_sync"

        /** Runs the periodic check while at least one account is connected, and stops it otherwise. */
        suspend fun refresh(context: Context) {
            val wm = WorkManager.getInstance(context)
            if (AppDatabase.getDatabase(context).emailDao().getAccountsSync().isEmpty()) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<EmailSyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
