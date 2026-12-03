package com.teamtokito.tokito.automation

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.teamtokito.tokito.services.TokitoAccessibilityService

object PermissionChecker {

    fun hasPermissions(context: Context, action: ActionId): Boolean {
        return action.requiredPermissions.all { isGranted(context, it) }
    }

    fun getMissingPermissions(context: Context, action: ActionId): List<String> {
        return action.requiredPermissions.filterNot { isGranted(context, it) }
    }

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun hasMicPermission(context: Context): Boolean =
        isGranted(context, Manifest.permission.RECORD_AUDIO)

    fun hasNotificationListenerPermission(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun hasPostNotificationsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || isGranted(context, Manifest.permission.POST_NOTIFICATIONS)

    /**
     * Reads the system setting instead of the service singleton: the singleton is null until the
     * system (re)binds the service, which can lag app start by seconds (and ~11 s after a crash
     * restart), which made onboarding reappear on every cold start.
     */
    fun hasAccessibilityPermission(context: Context): Boolean {
        val expected = ComponentName(context, TokitoAccessibilityService::class.java)
        val enabled = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        val listed = enabled.split(':').any { entry ->
            val parsed = ComponentName.unflattenFromString(entry)
            (parsed != null && parsed == expected) ||
                entry.equals(expected.flattenToString(), ignoreCase = true) ||
                entry.equals(expected.flattenToShortString(), ignoreCase = true)
        }
        return listed || TokitoAccessibilityService.instance != null
    }

    fun openSettingsSafely(context: Context, action: String, data: Uri? = null): Boolean {
        val intent = Intent(action).apply { if (data != null) setData(data) }
        return runCatching { context.startActivity(intent); true }
            .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)); true }
            .getOrDefault(false)
    }
}
