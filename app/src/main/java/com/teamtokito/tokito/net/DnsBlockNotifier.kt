package com.teamtokito.tokito.net

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.teamtokito.tokito.R
import com.teamtokito.tokito.security.LinkAlertReceiver
import com.teamtokito.tokito.security.RateLimiter
import com.teamtokito.tokito.sync.SyncCrypto
import com.teamtokito.tokito.ui.T

/** Why web protection stopped a lookup: the built-in phishing list, or a domain the user blocked. */
enum class DnsBlockReason { PhishingList, UserBlocklist }

/**
 * Tells the user, in plain words, which site web protection stopped and why. At most one notice per site every
 * 10 minutes, so a page that retries does not bury the phone in alerts. Sites are tracked by short hash only.
 */
object DnsBlockNotifier {
    private const val TAG = "DnsBlockNotifier"
    private const val CHANNEL_ID = "tokito_dnsblock"
    const val WINDOW_MS = 10 * 60 * 1000L
    private val limiter = RateLimiter(1, WINDOW_MS)

    /** True when this site has not been announced in the last 10 minutes (and records that it now has). */
    internal fun due(host: String, limiter: RateLimiter = this.limiter): Boolean = limiter.check(SyncCrypto.indicator(host)) == 0

    fun notify(context: Context, host: String, reason: DnsBlockReason) {
        if (!due(host)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, T.s(R.string.nt_dns_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = T.s(R.string.nt_dns_channel_d) }
        )
        val id = SyncCrypto.indicator(host).hashCode()
        fun act(name: String) = PendingIntent.getBroadcast(
            context, (name + host).hashCode(),
            Intent(context, LinkAlertReceiver::class.java).setAction(name).putExtra(LinkAlertReceiver.EXTRA_HOST, host),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = T.s(if (reason == DnsBlockReason.PhishingList) R.string.nt_dns_body_list else R.string.nt_dns_body_user, host)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tokito)
            .setContentTitle(T.s(R.string.nt_dns_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.lg_ignore), act(LinkAlertReceiver.DNS_IGNORE))
        // A site on the built-in list cannot be switched off here; only the user's own blocks can be undone.
        if (reason == DnsBlockReason.UserBlocklist) builder.addAction(0, context.getString(R.string.dns_unblock), act(LinkAlertReceiver.DNS_UNBLOCK))
        try { manager.notify(id, builder.build()) } catch (e: SecurityException) { Log.w(TAG, "Could not post block notice", e) }
    }
}
