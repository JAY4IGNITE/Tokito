package com.teamtokito.tokito.automation

import android.Manifest
import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.email.EmailAgentController
import com.teamtokito.tokito.services.ExtractionEngine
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
            return reply("Allow Calendar access in Settings so I can read your upcoming events.", "Calendar")
        }
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            android.content.ContentUris.appendId(it, now)
            android.content.ContentUris.appendId(it, now + 7 * 24 * 3_600_000L)
        }.build()
        val fmt = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())
        val lines = mutableListOf<String>()
        runCatching {
            context.contentResolver.query(
                uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN),
                null, null, "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { c ->
                while (c.moveToNext() && lines.size < 8) lines += "- **${c.getString(0) ?: "(no title)"}** — ${fmt.format(Date(c.getLong(1)))}"
            }
        }
        return reply(
            if (lines.isEmpty()) "Nothing on your calendar in the next 7 days." else "**Next 7 days:**\n" + lines.joinToString("\n"),
            "Calendar"
        )
    }

    private suspend fun reminders(context: Context): AssistantResponse {
        val db = AppDatabase.getDatabase(context)
        val fmt = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())
        val lines = db.reminderDao().getUpcoming(System.currentTimeMillis()).take(8).map { r ->
            "- **${db.taskDao().getTaskById(r.taskId)?.title ?: "Reminder"}** — ${fmt.format(Date(r.triggerTime))}"
        }
        return reply(
            if (lines.isEmpty()) "You have no upcoming reminders." else "**Upcoming reminders:**\n" + lines.joinToString("\n"),
            "Reminders"
        )
    }
}
