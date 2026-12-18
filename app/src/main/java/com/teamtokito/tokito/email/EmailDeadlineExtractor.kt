package com.teamtokito.tokito.email

import android.content.Context
import android.util.Log
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.automation.ReminderScheduler
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.db.entities.Reminder
import com.teamtokito.tokito.db.entities.Task
import com.teamtokito.tokito.services.ExtractionEngine
import com.teamtokito.tokito.services.ImportanceScorer
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Calendar
import java.util.Locale

/**
 * Extracts actionable commitments and deadlines from newly synced safe emails,
 * stores them as [CapturedEvent] + [Task] rows, and arms [ReminderScheduler]
 * when a future deadline time can be parsed.
 */
object EmailDeadlineExtractor {

    private const val TAG = "EmailDeadlineExtractor"

    private val DATE_FORMATTERS = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM d yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d/M/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("M/d/yyyy", Locale.ENGLISH)
    )

    private val MONTH_DAY_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
    )

    /**
     * Parses a natural-language deadline string (e.g. "tomorrow 10am", "2026-12-20", "Dec 22 5pm")
     * into epoch millis, returning null if blank, unparseable, or not in the future.
     */
    internal fun parseDeadlineTriggerTime(
        whenTime: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val raw = whenTime.trim()
        if (raw.isBlank()) return null
        val lower = raw.lowercase(Locale.ROOT)

        // 1. Relative: "in 30 minutes", "in 2 hours", "in 3 days"
        val rel = Regex("\\bin\\s+(\\d+|a|an|one|two|three|four|five|ten|fifteen|twenty|thirty)\\s*(minutes?|mins?|hours?|hrs?|days?)\\b")
            .find(lower)
        if (rel != null) {
            val n = when (rel.groupValues[1]) {
                "a", "an", "one" -> 1L; "two" -> 2L; "three" -> 3L; "four" -> 4L; "five" -> 5L
                "ten" -> 10L; "fifteen" -> 15L; "twenty" -> 20L; "thirty" -> 30L
                else -> rel.groupValues[1].toLongOrNull() ?: 0L
            }
            val unit = rel.groupValues[2]
            val ms = when {
                unit.startsWith("min") -> n * 60_000L
                unit.startsWith("h") -> n * 3_600_000L
                else -> n * 86_400_000L
            }
            if (ms > 0L) return nowMillis + ms
        }

        val parsedTime = extractTimeOfDay(lower)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        // 2. Explicit date: ISO (2026-12-20), "20 Dec 2026", "Dec 20, 2026", "Dec 20", "20 Dec"
        val explicitDate = extractExplicitDate(raw, today)
        if (explicitDate != null) {
            val time = parsedTime ?: LocalTime.of(9, 0)
            val trigger = explicitDate.atTime(time).atZone(zone).toInstant().toEpochMilli()
            return trigger.takeIf { it > nowMillis }
        }

        // 3. Relative day words ("today", "tonight", "tomorrow") or standalone time ("at 5pm")
        val hasTomorrow = lower.contains("tomorrow")
        val hasToday = lower.contains("today") || lower.contains("tonight")
        if (hasTomorrow || hasToday || parsedTime != null) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                val t = parsedTime ?: if (lower.contains("tonight")) LocalTime.of(20, 0) else LocalTime.of(9, 0)
                set(Calendar.HOUR_OF_DAY, t.hour)
                set(Calendar.MINUTE, t.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (hasTomorrow) cal.add(Calendar.DAY_OF_YEAR, 1)
            if (!hasTomorrow && !hasToday && cal.timeInMillis <= nowMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis.takeIf { it > nowMillis }
        }

        return null
    }

    private fun extractTimeOfDay(lower: String): LocalTime? {
        val m = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)\\b|\\bat\\s+(\\d{1,2})(?::(\\d{2}))?\\b")
            .find(lower) ?: return null
        val hourStr = m.groupValues[1].ifBlank { m.groupValues[4] }
        val minStr = m.groupValues[2].ifBlank { m.groupValues[5] }
        val ampm = m.groupValues[3].replace(".", "")
        var hour = hourStr.toIntOrNull() ?: return null
        val minute = minStr.toIntOrNull() ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        if (ampm == "pm" && hour < 12) hour += 12
        if (ampm == "am" && hour == 12) hour = 0
        return LocalTime.of(hour, minute)
    }

    private fun extractExplicitDate(raw: String, today: LocalDate): LocalDate? {
        val candidates = listOf(
            Regex("\\b\\d{4}-\\d{2}-\\d{2}\\b"),
            Regex("\\b\\d{1,2}/\\d{1,2}/\\d{4}\\b"),
            Regex("\\b\\d{1,2}\\s+[A-Za-z]{3,9}(?:\\s+\\d{4})?\\b"),
            Regex("\\b[A-Za-z]{3,9}\\s+\\d{1,2}(?:,?\\s+\\d{4})?\\b")
        ).mapNotNull { it.find(raw)?.value?.trim() }

        for (candidate in candidates) {
            val normalized = candidate.replace(Regex("\\s+"), " ")
            for (fmt in DATE_FORMATTERS) {
                try {
                    return LocalDate.parse(normalized, fmt)
                } catch (_: DateTimeParseException) {
                    // try next formatter
                }
            }
            for (fmt in MONTH_DAY_FORMATTERS) {
                try {
                    val withYear = "$normalized ${today.year}"
                    val fullFmt = DateTimeFormatter.ofPattern(
                        if (fmt == MONTH_DAY_FORMATTERS[0]) "d MMM yyyy" else "MMM d yyyy",
                        Locale.ENGLISH
                    )
                    var d = LocalDate.parse(withYear, fullFmt)
                    if (d.isBefore(today)) d = d.plusYears(1)
                    return d
                } catch (_: DateTimeParseException) {
                    // try next formatter
                }
            }
        }
        return null
    }

    suspend fun extractAndScheduleDeadlines(
        context: Context,
        provider: EmailProvider,
        newSafeUnreadMessages: List<CachedEmailEntity>
    ) {
        if (newSafeUnreadMessages.isEmpty()) return
        val prefs = context.getSharedPreferences("tokito_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("watch_deadlines", true)) return

        val app = context.applicationContext as? TokitoApp
        val db = AppDatabase.getDatabase(context)
        val engine = app?.extractionEngine

        for (mail in newSafeUnreadMessages.take(8)) {
            if (mail.threatLevel == EmailThreatScanner.DANGER) continue
            val text = "Subject: ${mail.subject}\nFrom: ${mail.fromAddress}\n${mail.bodyText.take(1500)}"
            val extracted = runCatching {
                engine?.extract(text) ?: ExtractionEngine.ruleBased(text)
            }.getOrNull() ?: continue

            if (extracted.what.isBlank()) continue

            val importance = ImportanceScorer.score(
                extractedWhat = extracted.what,
                extractedWhen = extracted.whenTime,
                urgency = extracted.urgency,
                category = extracted.category,
                rawText = text
            )
            val priority = ImportanceScorer.toPriority(importance)
            val sender = mail.fromAddress.substringBefore('<').trim().ifBlank { mail.fromAddress }

            db.eventDao().insertEvent(
                CapturedEvent(
                    sourceApp = "email:${provider.name.lowercase(Locale.ROOT)}",
                    rawText = "${mail.subject}\n${mail.snippet.ifBlank { mail.bodyText.take(300) }}",
                    extractedWhat = extracted.what,
                    extractedWhen = extracted.whenTime.ifBlank { null },
                    extractedWho = sender,
                    category = extracted.category,
                    urgency = extracted.urgency,
                    status = "extracted",
                    timestamp = mail.receivedAt
                )
            )

            val taskId = db.taskDao().insertTask(
                Task(
                    title = extracted.what,
                    description = "From: $sender\nSubject: ${mail.subject}\nWhen: ${extracted.whenTime.ifBlank { "unspecified" }}",
                    status = "pending",
                    priority = priority,
                    sourceType = "email",
                    sourceId = mail.remoteId.hashCode()
                )
            ).toInt()

            val triggerTime = parseDeadlineTriggerTime(extracted.whenTime)
            if (triggerTime != null) {
                db.reminderDao().insertReminder(Reminder(taskId = taskId, triggerTime = triggerTime))
                ReminderScheduler.schedule(context, taskId, extracted.what, triggerTime)
                Log.d(TAG, "Scheduled email deadline reminder for '${extracted.what}' at $triggerTime")
            }
        }
    }
}
