package com.teamtokito.tokito.security

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.teamtokito.tokito.R

/**
 * Home-screen widget for one-tap ScanGuard QR, malicious link, and verified UPI scanning.
 */
class ScanGuardWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val scanIntent = Intent(context, ScanGuardActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pending = PendingIntent.getActivity(
            context,
            202,
            scanIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val defaultUpi = UpiRouter.preferredUpiLabel(context)
        val subtitle = if (defaultUpi != null) "Blocks unsafe links · UPI: $defaultUpi" else "Scan QR, links & UPI safely"

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_scanguard)
            views.setTextViewText(R.id.widget_scanguard_subtitle, subtitle)
            views.setOnClickPendingIntent(R.id.widget_scanguard_root, pending)
            views.setOnClickPendingIntent(R.id.widget_scanguard_scan_btn, pending)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
