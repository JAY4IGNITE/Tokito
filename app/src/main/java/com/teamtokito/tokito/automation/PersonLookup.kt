package com.teamtokito.tokito.automation

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.teamtokito.tokito.db.AppDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Do you know who X is?" — searches every local source (contacts, mail, saved memories,
 * captured notifications) and merges what it finds. Returns null when nothing matched so the
 * question falls through to the normal chat path.
 */
object PersonLookup {

    private val askRegex = Regex(
        "(?i)^(?:do you know\\s+(?:who\\s+(?:is\\s+)?)?|who(?:'s|\\s+is|\\s+was)\\s+|what do you know about\\s+|tell me about\\s+|look ?up\\s+)(?:my\\s+|the\\s+)?(.+?)[?.!\\s]*$"
    )

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** "Prompt Ist", "prompt-ist" and "promptist" all match each other. */
    fun fuzzy(text: String, name: String): Boolean = norm(name).let { it.length >= 2 && norm(text).contains(it) }

    fun parseName(cleaned: String): String? =
        askRegex.find(cleaned.trim())?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 2 }

    suspend fun lookup(context: Context, name: String): AssistantResponse? {
        val db = AppDatabase.getDatabase(context)
        val fmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
        val contactsGranted = PermissionChecker.isGranted(context, Manifest.permission.READ_CONTACTS)
        val sections = mutableListOf<String>()

        // Source 1: phone contacts (needs READ_CONTACTS).
        if (contactsGranted) {
            val lines = contactLines(context, name)
            if (lines.isNotEmpty()) sections += "**Contacts:**\n" + lines.joinToString("\n")
        }

        // Source 2: cached mail only (no network: the background worker refreshes it every 30 min).
        // The cache holds just the latest ~20 inbox messages per account, hence "recent".
        val mails = db.emailDao().getRecentEmailsSync("INBOX", 300).filter {
            fuzzy(it.fromAddress, name) || fuzzy(it.subject, name) || fuzzy(it.snippet, name)
        }
        if (mails.isNotEmpty()) {
            sections += "**Recent email (${mails.size}):**\n" + mails.take(4).joinToString("\n") {
                "- ${it.subject} — ${it.fromAddress.substringBefore('<').trim()} (${fmt.format(Date(it.receivedAt))})"
            }
        }

        // Source 3: saved memories.
        val memories = db.memoryDao().getAllMemoriesSync().filter { fuzzy(it.key, name) || fuzzy(it.value, name) }
        if (memories.isNotEmpty()) {
            sections += "**Saved notes:**\n" + memories.take(4).joinToString("\n") { "- ${it.key}: ${it.value}" }
        }

        // Source 4: captured notifications/messages.
        val events = db.eventDao().getAllEventsSync().filter {
            fuzzy(it.extractedWho.orEmpty(), name) || fuzzy(it.rawText, name)
        }
        if (events.isNotEmpty()) {
            sections += "**Recent messages (${events.size}):**\n" + events.take(3).joinToString("\n") {
                "- ${it.sourceApp}: ${it.rawText.take(90)}"
            }
        }

        val needsPermission = !contactsGranted
        if (sections.isEmpty() && !needsPermission) return null
        val body = if (sections.isEmpty()) "I found nothing about **$name** in recent mail, notes or messages." else sections.joinToString("\n\n")
        val note = if (needsPermission) "\n\n_Allow Contacts access in Settings so I can search your contacts too._" else ""
        return AssistantResponse(
            message = "Here's what I know about **$name**:\n\n$body$note",
            spokenText = "Here is what I found about $name.",
            actionLabel = "Person Lookup",
            routedModelBadge = "Contacts · Mail · Memory · On-device"
        )
    }

    private fun contactLines(context: Context, name: String): List<String> {
        val out = linkedMapOf<String, MutableSet<String>>()
        // Fast path: the indexed system filter (exact-ish match). Only if it finds nothing do we
        // read every row and fuzzy-filter in Kotlin ("Prompt Ist" vs "promptist").
        fun scan(uri: Uri, dataCol: String, trusted: Boolean) {
            context.contentResolver.query(
                uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, dataCol), null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0) ?: continue
                    if ((!trusted && !fuzzy(n, name)) || (n !in out && out.size >= 5)) continue
                    out.getOrPut(n) { linkedSetOf() }.add(c.getString(1) ?: continue)
                }
            }
        }
        runCatching {
            val q = Uri.encode(name)
            scan(Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, q), Phone.NUMBER, trusted = true)
            scan(Uri.withAppendedPath(Email.CONTENT_FILTER_URI, q), Email.ADDRESS, trusted = true)
            if (out.isEmpty()) {
                scan(Phone.CONTENT_URI, Phone.NUMBER, trusted = false)
                scan(Email.CONTENT_URI, Email.ADDRESS, trusted = false)
            }
        }
        return out.map { (n, d) -> "- **$n** — ${d.joinToString(", ")}" }
    }
}
