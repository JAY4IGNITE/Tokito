package com.teamtokito.tokito.security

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
import com.teamtokito.tokito.ui.T

/**
 * Heads-up alert for a message whose wording looks like a scam, in plain words, with Block, Ignore and Listen.
 * The message itself is never put in the alert or stored; only the kind of scam and the sender's name are shown.
 */
object ScamTextNotifier {
    private const val TAG = "ScamTextNotifier"
    private const val CHANNEL_ID = "tokito_scamtext"

    fun notificationId(senderKey: String) = ("scam" + senderKey).hashCode()

    private fun action(context: Context, name: String, senderKey: String, spoken: String = ""): PendingIntent = PendingIntent.getBroadcast(
        context, (name + senderKey).hashCode(),
        Intent(context, LinkAlertReceiver::class.java).setAction(name)
            .putExtra(LinkAlertReceiver.EXTRA_SENDER_KEY, senderKey).putExtra(LinkAlertReceiver.EXTRA_REASON, spoken),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun show(context: Context, senderKey: String, sender: String, kind: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) { Log.w(TAG, "POST_NOTIFICATIONS not granted; dropping a scam alert"); return }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) { Log.w(TAG, "Notifications disabled; dropping a scam alert"); return }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, T.s(R.string.nt_sm_channel), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = T.s(R.string.nt_sm_channel_d) }
        )
        val body = T.s(R.string.nt_sm_body, kind)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tokito)
            .setColor(0xFFF0B31C.toInt())
            .setContentTitle(T.s(R.string.nt_sm_title, sender))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .addAction(0, context.getString(R.string.sm_block), action(context, LinkAlertReceiver.SCAM_BLOCK, senderKey))
            .addAction(0, context.getString(R.string.lg_ignore), action(context, LinkAlertReceiver.SCAM_IGNORE, senderKey))
            .addAction(0, context.getString(R.string.lg_listen), action(context, LinkAlertReceiver.SCAM_LISTEN, senderKey, body))
            .setAutoCancel(true)
            .build()
        try { manager.notify(notificationId(senderKey), notification) } catch (e: SecurityException) { Log.w(TAG, "Could not post scam alert", e) }
    }
}
