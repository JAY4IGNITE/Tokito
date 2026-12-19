package com.teamtokito.tokito.security

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.teamtokito.tokito.R
import com.teamtokito.tokito.sync.ThreatSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The Block, Ignore and Listen buttons on a LinkGuard alert, so a family member can act without opening the app. */
class LinkAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val url = intent.getStringExtra(EXTRA_URL) ?: return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        when (intent.action) {
            BLOCK -> {
                nm.cancel(url.hashCode())
                if (!Rbac.require(context, Permission.ManageBlocklist)) return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try { ThreatSync.block(context, LinkScannerHost.of(url)) } finally { pending.finish() }
                }
            }
            IGNORE -> {
                AuditLog.record(context, "alert.ignore", "ok", url)
                nm.cancel(url.hashCode())
            }
            LISTEN -> {
                val reason = intent.getStringExtra(EXTRA_REASON).orEmpty().ifBlank { context.getString(R.string.lg_unsafe) }
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    val speaker = com.teamtokito.tokito.voice.AlertSpeaker(context.applicationContext)
                    try { speaker.speak(com.teamtokito.tokito.ui.T.s(R.string.lg_spoken, reason)) } finally { speaker.release(); pending.finish() }
                }
            }
        }
    }

    companion object {
        const val BLOCK = "com.teamtokito.tokito.ALERT_BLOCK"
        const val IGNORE = "com.teamtokito.tokito.ALERT_IGNORE"
        const val LISTEN = "com.teamtokito.tokito.ALERT_LISTEN"
        const val EXTRA_URL = "url"
        const val EXTRA_REASON = "reason"
    }
}

private object LinkScannerHost {
    fun of(url: String): String = LinkScanner.scan(url).host
}
