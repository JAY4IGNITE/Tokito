package com.teamtokito.tokito.ui.screens

import androidx.lifecycle.repeatOnLifecycle

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/*
 * Text shared by several screens, so a time, an app name or an action reads the same everywhere.
 */

/** "just now", "5m ago", "3h ago", "2d ago", then a date. */
fun relativeTime(time: Long, now: Long = System.currentTimeMillis()): String {
    val delta = now - time
    val minutes = delta / 60_000L
    val hours = delta / 3_600_000L
    val days = delta / 86_400_000L
    return when {
        delta < 0L -> SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(time))
        minutes < 1L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 24L -> "${hours}h ago"
        days < 7L -> "${days}d ago"
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(time))
    }
}

/** Section a timestamp belongs to in a day-grouped list. */
fun dayBucket(time: Long, now: Long = System.currentTimeMillis()): String {
    val today = Calendar.getInstance().apply { timeInMillis = now; startOfDay() }.timeInMillis
    val yesterday = today - 86_400_000L
    return when {
        time >= today -> "Today"
        time >= yesterday -> "Yesterday"
        time >= today - 6 * 86_400_000L -> "This week"
        else -> "Earlier"
    }
}

private fun Calendar.startOfDay() {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}

private val appLabelCache = ConcurrentHashMap<String, String>()

fun cachedAppLabel(packageName: String): String? = appLabelCache[packageName]

/** The app's real name from the package manager; falls back to the last package segment. */
@Suppress("DEPRECATION") // the flags overload is API 33+; minSdk is 26
fun appLabel(context: Context, packageName: String): String {
    appLabelCache[packageName]?.let { return it }
    val resolved = try {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    } catch (e: Exception) {
        packageName.substringAfterLast('.').ifBlank { packageName }.replaceFirstChar { it.uppercase() }
    }
    appLabelCache[packageName] = resolved
    return resolved
}

enum class Outcome { Success, Failed, Cancelled, Pending, Other }

fun String.titleCase(): String = replaceFirstChar { it.uppercase() }

@androidx.compose.runtime.Composable
internal fun rememberMinute(): Long {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    return androidx.compose.runtime.produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                kotlinx.coroutines.delay(60_000L - value % 60_000L)
            }
        }
    }.value
}
