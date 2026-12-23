package com.teamtokito.tokito.automation

import android.Manifest
import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import com.teamtokito.tokito.R
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.email.EmailAgentController
import com.teamtokito.tokito.services.ExtractionEngine
import com.teamtokito.tokito.ui.T
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Model-driven tool calls for requests the regex routes did not catch: the on-device LLM picks a
 * tool as JSON, we run it. Unknown or malformed output returns null and chat continues normally.
 * Parse successes/failures are logged under "TokitoToolRouter" so reliability can be measured.
 */
object ToolRouter {
    private const val TAG = "TokitoToolRouter"
    private const val MODEL_TIMEOUT_MS = 5_000L
    private const val MAX_QUERY_CHARS = 160
    private val parsed = AtomicInteger()
    private val malformed = AtomicInteger()

    // Cheap gate so ordinary chat never pays for the extra model call.
    private val maybeTool = Regex(
        "(?i)\\b(mails?|inbox|contacts?|who|number|phone|someone|person|know|calendar|schedule|meetings?|events?|reminders?|agenda)\\b"
    )

    /** Pulls the first {...} object out of the model's reply; null when there isn't a valid one. */
    fun parse(raw: String): JSONObject? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull()
    }

    internal enum class Direct { ATTENTION, CALENDAR, REMINDERS, SCAM_SIGNS }

    /**
     * Plain questions about stored things, in the app's three languages, and how to spot a scam: safety advice is
     * fixed text because a small model gets it wrong. Null for anything else.
     */
    internal fun directTool(query: String): Direct? {
        val q = query.trim().lowercase()
        // Long text or an order ("add to my calendar") is not one of these questions.
        if (q.length > 80 || Regex("\\b(add|create|set|delete|remove|cancel|mail|emails?)\\b").containsMatchIn(q)) return null
        return when {
            Regex("\\b(show|list|what|any|do i have|my)\\b.*\\breminders\\b").containsMatchIn(q) ||
                q.contains("రిమైండర్లు") || q.contains("रिमाइंडर दिखा") -> Direct.REMINDERS
            Regex("\\b(what|what's|whats|show|anything)\\b.*\\bmy (calendar|schedule|agenda)\\b").containsMatchIn(q) ||
                q.contains("నా క్యాలెండర్‌లో") || q.contains("मेरे कैलेंडर में") -> Direct.CALENDAR
            Regex("\\bwhat\\b.*\\b(needs? my attention|is due|is urgent|do i need to do)\\b").containsMatchIn(q) ||
                q.contains("నేను చూడాల్సినవి") || q.contains("मुझे किन बातों पर ध्यान") -> Direct.ATTENTION
            Regex("^how\\b.*\\b(spot|recogni[sz]e|identify|tell|know|detect)\\b.*\\b(scams?|frauds?|phishing)\\b").containsMatchIn(q) ||
                q.contains("మోసపు సందేశాన్ని ఎలా") || q.contains("ठगी वाला संदेश कैसे") -> Direct.SCAM_SIGNS
            else -> null
        }
    }

    suspend fun direct(context: Context, query: String): AssistantResponse? = when (directTool(query)) {
        Direct.REMINDERS -> reminders(context)
        Direct.CALENDAR -> calendar(context)
        Direct.ATTENTION -> attention(context)
        Direct.SCAM_SIGNS -> reply(T.s(R.string.tr_scam_signs), T.s(R.string.tr_l_scam))
        null -> null
    }

    private suspend fun attention(context: Context): AssistantResponse {
        val db = AppDatabase.getDatabase(context)
        val events = db.eventDao().getAllEventsSync().take(8).map { e ->
            "- **${e.extractedWhat ?: e.rawText.take(80)}**" + e.extractedWhen?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
        }
        val lines = events + reminderLines(context)
        return reply(
            if (lines.isEmpty()) T.s(R.string.tr_due_none)
            else "**${T.s(R.string.tr_due)}**\n" + lines.joinToString("\n"),
            T.s(R.string.tab_today)
        )
    }

    suspend fun route(
        context: Context,
        engine: ExtractionEngine,
        query: String,
        actionExecutor: ActionExecutor?
    ): AssistantResponse? {
        if (query.length > MAX_QUERY_CHARS || !maybeTool.containsMatchIn(query)) return null
        // A slow model must not stall the chat; on timeout we fall through to normal chat.
        val raw = withTimeoutOrNull(MODEL_TIMEOUT_MS) { engine.pickTool(query) } ?: return null
        val json = parse(raw)
        if (json == null) {
            Log.w(TAG, "malformed tool reply (${malformed.incrementAndGet()} bad / ${parsed.get()} ok)")
            return null
        }
        Log.d(TAG, "tool=${json.optString("tool")} (${parsed.incrementAndGet()} ok / ${malformed.get()} bad)")
        return when (json.optString("tool")) {
            "person_lookup" -> json.optString("name").takeIf { it.isNotBlank() }
                ?.let { PersonLookup.lookup(context, it) }
            "read_mail" -> {
                val filter = json.optString("filter").takeIf { it.isNotBlank() }
                val text = buildString {
                    append(if (json.optBoolean("unread")) "check my unread mail" else "check my mail")
                    if (filter != null) append(" from $filter")
                }
                EmailAgentController.handleQuery(context, text, actionExecutor)
            }
            "calendar" -> calendar(context)
            "reminders" -> reminders(context)
            else -> null
        }
    }

    private fun reply(text: String, label: String) = AssistantResponse(
        message = text,
        spokenText = text.replace("**", ""),
        actionLabel = label,
        routedModelBadge = "$label · On-device"
    )

    private fun calendar(context: Context): AssistantResponse {
        if (!PermissionChecker.isGranted(context, Manifest.permission.READ_CALENDAR)) {
            return reply(T.s(R.string.tr_cal_perm), T.s(R.string.tr_l_cal))
        }
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            android.content.ContentUris.appendId(it, now)
            android.content.ContentUris.appendId(it, now + 7 * 24 * 3_600_000L)
        }.build()
        val fmt = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())
        // All-day events are stored as midnight UTC, so they have a date but no time here.
        val dayFmt = SimpleDateFormat("EEE d MMM", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        val lines = mutableListOf<String>()
        runCatching {
            context.contentResolver.query(
                uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
                null, null, "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { c ->
                while (c.moveToNext() && lines.size < 8) lines += "- **${c.getString(0) ?: T.s(R.string.tr_no_title)}** — ${(if (c.getInt(2) == 1) dayFmt else fmt).format(Date(c.getLong(1)))}"
            }
        }
        return reply(
            if (lines.isEmpty()) T.s(R.string.tr_cal_none) else "**${T.s(R.string.tr_cal)}**\n" + lines.joinToString("\n"),
            T.s(R.string.tr_l_cal)
        )
    }

    private suspend fun reminderLines(context: Context): List<String> {
        val db = AppDatabase.getDatabase(context)
        val fmt = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())
        return db.reminderDao().getUpcoming(System.currentTimeMillis()).take(8).map { r ->
            "- **${db.taskDao().getTaskById(r.taskId)?.title ?: "Reminder"}** — ${fmt.format(Date(r.triggerTime))}"
        }
    }

    private suspend fun reminders(context: Context): AssistantResponse {
        val lines = reminderLines(context)
        return reply(
            if (lines.isEmpty()) T.s(R.string.tr_rem_none) else "**${T.s(R.string.tr_rem)}**\n" + lines.joinToString("\n"),
            T.s(R.string.tr_l_rem)
        )
    }
}
