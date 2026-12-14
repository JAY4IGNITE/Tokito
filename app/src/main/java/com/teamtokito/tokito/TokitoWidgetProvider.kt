package com.teamtokito.tokito

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.security.ScanGuardActivity

/**
 * Branded OLED home-screen dock widget providing one-tap Ask chat, Voice Assistant,
 * and ScanGuard QR launcher matching Tokito's dark glass dock theme.
 */
class TokitoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val askIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_WIDGET_ASK
            putExtra(EXTRA_WIDGET_ACTION, VALUE_ASK)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val voiceIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_WIDGET_VOICE
            putExtra(EXTRA_WIDGET_ACTION, VALUE_VOICE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val scanIntent = Intent(context, ScanGuardActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val askPending = PendingIntent.getActivity(context, 301, askIntent, flags)
        val voicePending = PendingIntent.getActivity(context, 302, voiceIntent, flags)
        val scanPending = PendingIntent.getActivity(context, 303, scanIntent, flags)

        val activeId = ModelCatalog.getActiveModelId(context)
        val modeName = ModelCatalog.getModelById(activeId)
            ?.let { if (it.isRuleBased) "Instant Mode" else it.name }
            ?: "Instant Mode"
        val subtitle = "$modeName · Voice & camera ready"

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_tokito)
            views.setTextViewText(R.id.widget_tokito_subtitle, subtitle)
            views.setOnClickPendingIntent(R.id.widget_tokito_root, askPending)
            views.setOnClickPendingIntent(R.id.widget_tokito_brand_btn, askPending)
            views.setOnClickPendingIntent(R.id.widget_tokito_ask_area, askPending)
            views.setOnClickPendingIntent(R.id.widget_tokito_scan_btn, scanPending)
            views.setOnClickPendingIntent(R.id.widget_tokito_mic_btn, voicePending)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "tokito_widget_action"
        const val VALUE_ASK = "ask"
        const val VALUE_VOICE = "voice"
        private const val ACTION_WIDGET_ASK = "com.teamtokito.tokito.action.WIDGET_ASK"
        private const val ACTION_WIDGET_VOICE = "com.teamtokito.tokito.action.WIDGET_VOICE"
    }
}
