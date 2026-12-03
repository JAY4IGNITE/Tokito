package com.teamtokito.tokito.automation

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager

/**
 * Screen auto-wake and keyguard unlock controller.
 * Dispatches keyguard dismissal prompts securely on device without any cloud dependency.
 */
object KeyguardUnlocker {

    private const val TAG = "KeyguardUnlocker"

    /**
     * Wakes the device screen up and turns on the display.
     */
    fun wakeScreen(context: Context) {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive == false) {
                @Suppress("DEPRECATION")
                val wakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "tokito:screen_autowake"
                )
                wakeLock.acquire(3000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to wake screen: ${e.message}")
        }
    }

    /**
     * Configures an Activity to show above the lock screen and request keyguard dismissal.
     */
    fun unlock(activity: Activity, onUnlocked: (() -> Unit)? = null) {
        wakeScreen(activity)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            activity.window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }

        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                km.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        Log.i(TAG, "Keyguard dismissal succeeded")
                        onUnlocked?.invoke()
                    }

                    override fun onDismissCancelled() {
                        Log.w(TAG, "Keyguard dismissal cancelled by user")
                    }

                    override fun onDismissError() {
                        Log.e(TAG, "Keyguard dismissal encountered an error")
                    }
                })
            } else {
                onUnlocked?.invoke()
            }
        } else {
            onUnlocked?.invoke()
        }
    }
}
