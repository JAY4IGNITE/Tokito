package com.teamtokito.tokito.ui.screens

import androidx.lifecycle.repeatOnLifecycle

import android.content.Context
import com.teamtokito.tokito.db.entities.AutomationHistory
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

private val ACRONYMS = setOf("sms", "url", "otp", "api", "id", "ui", "gps", "qr", "pdf")

/** OPEN_APP -> "Open app", SEND_SMS -> "Send SMS". */
fun humaniseAction(raw: String): String {
    val words = raw.trim().split('_', '-', ' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return "Action"
    return words.joinToString(" ") { word ->
        val lower = word.lowercase(Locale.getDefault())
        if (lower in ACRONYMS) lower.uppercase(Locale.getDefault()) else lower
    }.replaceFirstChar { it.uppercase() }
}

enum class Outcome { Success, Failed, Cancelled, Pending, Other }

fun outcomeOf(result: String): Outcome {
    val r = result.trim().lowercase(Locale.getDefault())
    return when {
        r.startsWith("success") -> Outcome.Success
        r.startsWith("failed") || r.startsWith("error") -> Outcome.Failed
        r.startsWith("cancel") -> Outcome.Cancelled
        r.isEmpty() -> Outcome.Pending
        else -> Outcome.Other
    }
}

/** Clean human-readable detail line for an executed action (strips raw JSON keys). */
fun actionDetail(item: AutomationHistory): String? {
    val result = item.result.indexOf(':').takeIf { it >= 0 }?.let { item.result.substring(it + 1).trim() }?.takeIf { it.isNotEmpty() }
    var params = item.parameters.trim()
    if (params.isEmpty() || params == "{}" || params == "[]" || params.equals("null", ignoreCase = true)) params = ""
    if (params.startsWith("{") && params.endsWith("}")) params = params.substring(1, params.length - 1)
    val pairs = params.split(',').mapNotNull { segment ->
        val clean = segment.replace("\"", "").trim()
        if (clean.isEmpty()) return@mapNotNull null
        val colon = clean.indexOf(':')
        if (colon >= 0) {
            val k = clean.substring(0, colon).trim().lowercase()
            val v = clean.substring(colon + 1).trim()
            if (v.isEmpty()) null
            else if (k == "on") if (v.equals("true", ignoreCase = true)) "Turned on" else "Turned off"
            else if (k in setOf("app", "query", "target", "package", "message", "text")) v
            else "${k.replaceFirstChar { it.uppercase() }}: $v"
        } else {
            clean
        }
    }.distinctBy { it.lowercase() }
    val formattedParams = pairs.joinToString(" · ")
    return listOfNotNull(result, formattedParams.takeIf { it.isNotEmpty() })
        .distinctBy { it.lowercase() }
        .joinToString(" · ")
        .takeIf { it.isNotEmpty() }
}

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
