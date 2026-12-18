package com.teamtokito.tokito.email

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.teamtokito.tokito.MainActivity
import com.teamtokito.tokito.TokitoWidgetProvider
import com.teamtokito.tokito.db.entities.CachedEmailEntity

/** One alert per new mail that looks like phishing; tapping it opens the Emails screen. */
object EmailThreatNotifier {

    private const val CHANNEL_ID = "tokito_email_threats"
    private const val PREFS = "tokito_prefs"
    private const val KEY_ENABLED = "email_threat_alerts"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun alert(context: Context, mail: CachedEmailEntity) {
        if (!isEnabled(context)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Email scam alerts", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Warnings about phishing or scam mail in your connected inboxes" }
        )

        val open = PendingIntent.getActivity(
            context,
            mail.id.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(TokitoWidgetProvider.EXTRA_WIDGET_ACTION, TokitoWidgetProvider.VALUE_EMAIL)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sender = mail.fromAddress.substringBefore('<').trim().ifBlank { mail.fromAddress }
        val why = mail.threatReasons.lineSequence().firstOrNull().orEmpty()
        // The lock screen shows only that something was flagged, not who wrote or what it said.
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.teamtokito.tokito.R.drawable.ic_stat_tokito)
            .setColor(0xFFF0B31C.toInt())
            .setContentTitle("Possible scam email")
            .setContentText(why.ifBlank { "Open Tokito to see why it was flagged" })
            .setStyle(NotificationCompat.BigTextStyle().bigText("From $sender\n$why\n\nDon't click links or reply. Open Tokito to see why."))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(com.teamtokito.tokito.R.drawable.ic_stat_tokito)
                    .setContentTitle("Possible scam email")
                    .build()
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(mail.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
    }
}
