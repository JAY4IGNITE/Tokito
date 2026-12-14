package com.teamtokito.tokito.security

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.Log

data class UpiApp(
    val packageName: String,
    val label: String,
    val icon: Drawable? = null
)

/**
 * Discovers installed UPI payment apps (PhonePe, Google Pay, Paytm, BHIM, etc.),
 * stores the user's optional default payment app preference, and launches verified UPI intents.
 */
object UpiRouter {

    private const val TAG = "TokitoUpiRouter"
    private const val PREFS = "tokito_prefs"
    private const val KEY_DEFAULT_UPI_PKG = "scanguard_default_upi_package"

    private val PREFERRED_ORDER = listOf(
        "com.phonepe.app",
        "com.google.android.apps.nbu.paisa.user",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "in.amazon.mShop.android.shopping",
        "com.dreamplug.androidapp"
    )

    fun installedUpiApps(context: Context): List<UpiApp> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=test@upi&pn=Test&cu=INR"))
        val resolved = pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
        return resolved
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .map { info ->
                UpiApp(
                    packageName = info.packageName,
                    label = info.loadLabel(pm).toString(),
                    icon = runCatching { info.loadIcon(pm) }.getOrNull()
                )
            }
            .sortedWith(
                compareBy<UpiApp> { app ->
                    val idx = PREFERRED_ORDER.indexOf(app.packageName)
                    if (idx >= 0) idx else Int.MAX_VALUE
                }.thenBy { it.label.lowercase() }
            )
    }

    fun preferredUpiPackage(context: Context): String? {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DEFAULT_UPI_PKG, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return saved.takeIf { pkg -> installedUpiApps(context).any { it.packageName == pkg } }
    }

    fun preferredUpiLabel(context: Context): String? {
        val pkg = preferredUpiPackage(context) ?: return null
        return installedUpiApps(context).firstOrNull { it.packageName == pkg }?.label
    }

    fun setPreferredUpiPackage(context: Context, packageName: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (packageName.isNullOrBlank()) remove(KEY_DEFAULT_UPI_PKG)
            else putString(KEY_DEFAULT_UPI_PKG, packageName)
        }.apply()
    }

    fun launch(context: Context, upiUri: String, packageName: String? = preferredUpiPackage(context)): Boolean {
        val uri = Uri.parse(upiUri)
        val targetIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!packageName.isNullOrBlank()) setPackage(packageName)
        }
        return try {
            if (packageName.isNullOrBlank()) {
                val chooser = Intent.createChooser(targetIntent, "Pay with").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } else {
                context.startActivity(targetIntent)
            }
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No UPI handler for package=$packageName: ${e.message}")
            if (!packageName.isNullOrBlank()) {
                launch(context, upiUri, packageName = null)
            } else {
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "UPI launch failed: ${e.message}")
            false
        }
    }
}
