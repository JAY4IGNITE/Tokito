package com.teamtokito.tokito.email

import android.content.Context
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.automation.ActionCategory
import com.teamtokito.tokito.automation.ActionExecutor
import com.teamtokito.tokito.automation.ActionId
import com.teamtokito.tokito.automation.AssistantResponse
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.db.entities.EmailAccountEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface EmailAgentCommand {
    data class ReadInbox(
        val providerFilter: EmailProvider? = null,
        val unreadOnly: Boolean = false,
        val filterQuery: String? = null
    ) : EmailAgentCommand

    data class DraftEmail(
        val to: String,
        val subject: String,
        val body: String,
        val providerFilter: EmailProvider? = null
    ) : EmailAgentCommand

    data class SendEmail(
        val to: String,
        val subject: String,
        val body: String,
        val providerFilter: EmailProvider? = null
    ) : EmailAgentCommand

    data class DeleteEmail(
        val query: String,
        val providerFilter: EmailProvider? = null
    ) : EmailAgentCommand

    data object OpenHub : EmailAgentCommand
}

private sealed interface PendingAgentAction {
    val account: EmailAccountEntity
    val createdAt: Long

    data class Send(
        override val account: EmailAccountEntity,
        val request: EmailComposeRequest,
        override val createdAt: Long = System.currentTimeMillis()
    ) : PendingAgentAction

    data class Delete(
        override val account: EmailAccountEntity,
        val target: CachedEmailEntity,
        override val createdAt: Long = System.currentTimeMillis()
    ) : PendingAgentAction
}

/**
 * Hermes-style local on-device email agent controller for connected Gmail & Outlook accounts.
 * Operates strictly on-device against [EmailRepository] and local Room cache — zero cloud AI calls.
 */
object EmailAgentController {

    @Volatile
    private var pendingAction: PendingAgentAction? = null
    private const val PENDING_TTL_MS = 2 * 60_000L

    fun clearPending() {
        pendingAction = null
    }

    fun parseCommand(cleaned: String): EmailAgentCommand? {
        val text = cleaned.trim()
        val lower = text.lowercase(Locale.ROOT)
        val providerHint = when {
            Regex("\\bgmail\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> EmailProvider.GMAIL
            Regex("\\boutlook\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> EmailProvider.OUTLOOK
            else -> null
        }

        if (Regex("^(?:open|show|manage|connect|add)\\s+(?:my\\s+)?(?:e?-?mails?|inbox|gmail|outlook)\\b", RegexOption.IGNORE_CASE).matches(lower)) {
            return EmailAgentCommand.OpenHub
        }

        val isMailDomain = Regex("\\b(e?-?mail|mails?|inbox|gmail|outlook)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)
        if (!isMailDomain) return null

        // Draft: "draft an email to alice@example.com about Standup saying I'll be late"
        val draftRegex = Regex(
            "(?i)^(?:create\\s+a\\s+|write\\s+a\\s+|compose\\s+a\\s+|draft\\s+(?:a\\s+|an\\s+)?)?(?:gmail|outlook)?\\s*e?-?mail\\s+(?:draft\\s+)?to\\s+(\\S+@\\S+)(?:\\s+(?:about|subject|re)\\s+(.+?))?(?:\\s+(?:saying|with\\s+body|body|text|:)\\s+(.+))?$"
        )
        if (lower.startsWith("draft") || lower.startsWith("compose") || lower.startsWith("write a")) {
            draftRegex.find(text)?.let { m ->
                val to = m.groupValues[1].trim().trimEnd(',', '.')
                val subj = m.groupValues[2].trim().ifBlank { "Quick note" }
                val body = m.groupValues[3].trim().ifBlank { subj }
                return EmailAgentCommand.DraftEmail(to, subj, body, providerHint)
            }
        }

        // Send: "send [outlook] email/mail to bob@company.com about Report saying Attached"
        val sendRegex = Regex(
            "(?i)^send\\s+(?:a\\s+|an\\s+)?(?:gmail|outlook)?\\s*e?-?mail\\s+to\\s+(\\S+@\\S+)(?:\\s+(?:about|subject|re)\\s+(.+?))?(?:\\s+(?:saying|with\\s+body|body|text|:)\\s+(.+))?$"
        )
        if (lower.startsWith("send ")) {
            sendRegex.find(text)?.let { m ->
                val to = m.groupValues[1].trim().trimEnd(',', '.')
                val subj = m.groupValues[2].trim().ifBlank { "Message from Tokito" }
                val body = m.groupValues[3].trim().ifBlank { subj }
                return EmailAgentCommand.SendEmail(to, subj, body, providerHint)
            }
        }

        // Delete: "delete/trash/remove [the] [gmail|outlook] email [from|about] <query>"
        val deleteRegex = Regex(
            "(?i)^(?:delete|remove|trash)\\s+(?:the\\s+|my\\s+)?(?:gmail|outlook)?\\s*e?-?mails?\\s*(?:from|about|with\\s+subject|matching)?\\s*(.+)?$"
        )
        if (lower.startsWith("delete") || lower.startsWith("remove") || lower.startsWith("trash")) {
            deleteRegex.find(text)?.let { m ->
                val q = m.groupValues[1].trim()
                if (q.isNotBlank()) return EmailAgentCommand.DeleteEmail(q, providerHint)
            }
        }

        // Read / check / summarize / search inbox
        // Needs a read-intent phrase aimed at the user's own mail, so "show me how to write an
        // email" or "write a new email to my boss" never trigger a network sync.
        val readIntent = Regex(
            "\\b(check|read|summar\\w*|recap|sync|list|show|search|find|what'?s in|any new|latest)\\b.*\\b(my|the|our)\\b.*\\b(e?-?mails?|inbox|gmail|outlook)\\b" +
                "|\\b(check|read|summar\\w*|recap|sync)\\b\\s+(?:my\\s+)?(?:unread\\s+)?(?:gmail\\s+|outlook\\s+)?(?:e?-?mails?|inbox)\\b" +
                "|\\bunread\\b|\\bany new\\b|\\b(?:e?-?mails?|inbox)\\s+(?:from|about)\\b",
            RegexOption.IGNORE_CASE
        )
        if (!lower.contains("how to") && readIntent.containsMatchIn(lower)) {
            val unreadOnly = lower.contains("unread") || lower.contains("new ")
            val fromMatch = Regex("(?i)\\b(?:from|about|matching)\\s+(.+)$").find(text)
            val filter = fromMatch?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
            return EmailAgentCommand.ReadInbox(providerHint, unreadOnly, filter)
        }

        return null
    }

    private fun filterEmails(
        emails: List<CachedEmailEntity>,
        filter: String?,
        unreadOnly: Boolean
    ): List<CachedEmailEntity> = emails.filter { email ->
        val okUnread = !unreadOnly || email.isUnread
        val okFilter = filter.isNullOrBlank() ||
            email.fromAddress.contains(filter, ignoreCase = true) ||
            email.subject.contains(filter, ignoreCase = true) ||
            email.snippet.contains(filter, ignoreCase = true)
        okUnread && okFilter
    }

    fun formatInboxSummary(
        emails: List<CachedEmailEntity>,
        filter: String? = null,
        unreadOnly: Boolean = false
    ): String {
        val filtered = filterEmails(emails, filter, unreadOnly)
        if (filtered.isEmpty()) {
            return if (!filter.isNullOrBlank()) {
                "No emails matching \"$filter\" found across your connected accounts."
            } else if (unreadOnly) {
                "No unread emails in your connected inboxes."
            } else {
                "Your connected inbox cache is empty right now."
            }
        }
        val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
        return buildString {
            append("**Emails (${filtered.size} matched · on-device):**\n")
            filtered.take(6).forEach { m ->
                val tag = if (m.isUnread) "Unread · " else ""
                val sender = m.fromAddress.substringBefore('<').trim().ifBlank { m.fromAddress }
                append("- **${m.subject}** — *$sender* (${m.provider}, $tag${fmt.format(Date(m.receivedAt))})\n")
                if (m.snippet.isNotBlank()) {
                    append("  ${m.snippet.take(110)}\n")
                }
            }
        }.trim()
    }

    suspend fun handleQuery(
        context: Context,
        cleaned: String,
        actionExecutor: ActionExecutor? = null
    ): AssistantResponse? {
        val lower = cleaned.trim().lowercase(Locale.ROOT)
        // A "yes" minutes later in some other conversation must not send or delete anything.
        val activePending = pendingAction?.takeIf { System.currentTimeMillis() - it.createdAt < PENDING_TTL_MS }
        if (activePending != null) {
            if (lower in setOf("confirm", "yes", "yes confirm", "confirm send", "confirm delete", "proceed")) {
                pendingAction = null
                return executeConfirmed(context, activePending, actionExecutor)
            }
            if (lower in setOf("cancel", "no", "stop", "abort", "never mind")) {
                pendingAction = null
                return AssistantResponse(
                    message = "Cancelled pending email action.",
                    actionLabel = "Email Cancelled",
                    routedModelBadge = "On-Device Email"
                )
            }
        }

        val cmd = parseCommand(cleaned) ?: return null
        val dao = AppDatabase.getDatabase(context).emailDao()
        val accounts = dao.getAccountsSync()

        if (cmd is EmailAgentCommand.OpenHub) {
            return if (accounts.isEmpty()) {
                AssistantResponse(
                    message = "No email accounts connected yet. Open **Library → Connected Emails** or say \"connect email\" from settings to add Gmail or Outlook accounts privately on this device.",
                    actionLabel = "Email",
                    routedModelBadge = "On-Device Email"
                )
            } else {
                AssistantResponse(
                    message = "Connected accounts (${accounts.size}): " + accounts.joinToString(", ") { "${it.emailAddress} (${it.provider})" } + ". You can ask me to read, draft, send, or delete emails right here.",
                    actionLabel = "Email",
                    routedModelBadge = "On-Device Email"
                )
            }
        }

        if (accounts.isEmpty()) {
            return AssistantResponse(
                message = "No Gmail or Outlook accounts are connected on this device yet. Go to **Library → Connected Emails** to link your accounts privately.",
                actionSuccess = false,
                actionLabel = "Email Not Connected",
                routedModelBadge = "On-Device Email"
            )
        }

        return when (cmd) {
            is EmailAgentCommand.ReadInbox -> {
                val matchingAccounts = accounts.filter { cmd.providerFilter == null || it.provider == cmd.providerFilter.name }
                if (matchingAccounts.isEmpty()) {
                    return AssistantResponse(
                        message = "No ${cmd.providerFilter?.label ?: ""} account is connected yet.",
                        actionSuccess = false,
                        actionLabel = "Email",
                        routedModelBadge = "On-Device Email"
                    )
                }
                for (acc in matchingAccounts) {
                    EmailRepository.syncAccountFolder(context, acc.id, EmailFolder.INBOX)
                }
                val emails = matchingAccounts.flatMap { acc ->
                    dao.getRecentEmailsForAccountSync(acc.id, EmailFolder.INBOX.name, 25)
                }.sortedByDescending { it.receivedAt }
                val filtered = filterEmails(emails, cmd.filterQuery, cmd.unreadOnly)
                val llmSummary = if (filtered.isNotEmpty()) {
                    (context.applicationContext as? TokitoApp)?.extractionEngine?.summarizeEmails(filtered)
                } else null
                val text = llmSummary ?: formatInboxSummary(emails, cmd.filterQuery, cmd.unreadOnly)
                actionExecutor?.recordExternal(
                    ActionId.EMAIL_READ,
                    mapOf("accounts" to matchingAccounts.size.toString(), "filter" to (cmd.filterQuery ?: "")),
                    true,
                    "Read ${emails.size} cached/synced emails locally"
                )
                AssistantResponse(
                    message = text,
                    spokenText = text.replace("**", "").replace("*", ""),
                    actionLabel = "On-Device Mail",
                    routedModelBadge = if (llmSummary != null) "Gmail / Outlook · On-Device LLM" else "Gmail / Outlook · Local"
                )
            }
            is EmailAgentCommand.DraftEmail -> {
                val target = pickAccount(accounts, cmd.providerFilter)
                    ?: return AssistantResponse("Multiple accounts found; specify Gmail or Outlook.", actionSuccess = false, actionLabel = "Email")
                val res = EmailRepository.createDraft(context, target.id, EmailComposeRequest(cmd.to, cmd.subject, cmd.body))
                actionExecutor?.recordExternal(
                    ActionId.EMAIL_DRAFT,
                    mapOf("account" to target.emailAddress, "to" to cmd.to, "subject" to cmd.subject),
                    res.isSuccess,
                    if (res.isSuccess) "Draft saved in ${target.provider}" else (res.exceptionOrNull()?.message ?: "Draft failed")
                )
                if (res.isSuccess) {
                    AssistantResponse(
                        message = "Saved draft in **${target.emailAddress}** (${target.provider}):\n- **To:** ${cmd.to}\n- **Subject:** ${cmd.subject}\n- **Body:** ${cmd.body}",
                        spokenText = "Saved email draft to ${cmd.to}.",
                        actionLabel = "Draft Saved",
                        routedModelBadge = "${target.provider} · Local"
                    )
                } else {
                    AssistantResponse(
                        message = "Could not save draft: ${res.exceptionOrNull()?.message ?: "network or auth error"}",
                        actionSuccess = false,
                        actionLabel = "Draft Failed",
                        routedModelBadge = "${target.provider} · Local"
                    )
                }
            }
            is EmailAgentCommand.SendEmail -> {
                val target = pickAccount(accounts, cmd.providerFilter)
                    ?: return AssistantResponse("Multiple accounts found; specify Gmail or Outlook.", actionSuccess = false, actionLabel = "Email")
                val req = EmailComposeRequest(cmd.to, cmd.subject, cmd.body)
                pendingAction = PendingAgentAction.Send(target, req)
                AssistantResponse(
                    message = "Confirm sending email from **${target.emailAddress}**?\n- **To:** ${req.to}\n- **Subject:** ${req.subject}\n- **Body:** ${req.body}\n\nReply **\"confirm\"** to send now, or **\"cancel\"** to abort.",
                    spokenText = "Confirm sending email to ${req.to}. Say confirm to send.",
                    actionType = ActionCategory.CONVERSATION,
                    actionLabel = "Confirm Send",
                    routedModelBadge = "${target.provider} · Confirmation"
                )
            }
            is EmailAgentCommand.DeleteEmail -> {
                val pool = accounts
                    .filter { cmd.providerFilter == null || it.provider == cmd.providerFilter.name }
                    .flatMap { dao.getRecentEmailsForAccountSync(it.id, EmailFolder.INBOX.name, 50) }
                val match = pool.firstOrNull { m ->
                    m.fromAddress.contains(cmd.query, ignoreCase = true) ||
                        m.subject.contains(cmd.query, ignoreCase = true) ||
                        m.snippet.contains(cmd.query, ignoreCase = true)
                } ?: return AssistantResponse(
                    message = "Couldn't find an inbox email matching \"${cmd.query}\". Try reading your inbox first to sync latest messages.",
                    actionSuccess = false,
                    actionLabel = "Email Not Found",
                    routedModelBadge = "On-Device Email"
                )
                val owner = accounts.firstOrNull { it.id == match.accountId } ?: accounts.first()
                pendingAction = PendingAgentAction.Delete(owner, match)
                AssistantResponse(
                    message = "Confirm deleting email from **${owner.emailAddress}**?\n- **From:** ${match.fromAddress}\n- **Subject:** ${match.subject}\n\nReply **\"confirm\"** to move it to Trash, or **\"cancel\"**.",
                    spokenText = "Confirm deleting email ${match.subject}. Say confirm to delete.",
                    actionLabel = "Confirm Delete",
                    routedModelBadge = "${owner.provider} · Confirmation"
                )
            }
        }
    }

    private suspend fun executeConfirmed(
        context: Context,
        pending: PendingAgentAction,
        actionExecutor: ActionExecutor?
    ): AssistantResponse = when (pending) {
        is PendingAgentAction.Send -> {
            val res = EmailRepository.sendEmail(context, pending.account.id, pending.request)
            actionExecutor?.recordExternal(
                ActionId.EMAIL_SEND,
                mapOf("account" to pending.account.emailAddress, "to" to pending.request.to, "subject" to pending.request.subject),
                res.isSuccess,
                if (res.isSuccess) "Sent email to ${pending.request.to}" else (res.exceptionOrNull()?.message ?: "Send failed")
            )
            if (res.isSuccess) {
                AssistantResponse(
                    message = "Email sent from **${pending.account.emailAddress}** to **${pending.request.to}**.",
                    spokenText = "Email sent to ${pending.request.to}.",
                    actionLabel = "Email Sent",
                    routedModelBadge = "${pending.account.provider} · Local"
                )
            } else {
                AssistantResponse(
                    message = "Failed to send email: ${res.exceptionOrNull()?.message ?: "unknown error"}",
                    actionSuccess = false,
                    actionLabel = "Send Failed",
                    routedModelBadge = "${pending.account.provider} · Local"
                )
            }
        }
        is PendingAgentAction.Delete -> {
            val res = EmailRepository.deleteEmail(context, pending.target)
            actionExecutor?.recordExternal(
                ActionId.EMAIL_DELETE,
                mapOf("account" to pending.account.emailAddress, "subject" to pending.target.subject),
                res.isSuccess,
                if (res.isSuccess) "Deleted email: ${pending.target.subject}" else (res.exceptionOrNull()?.message ?: "Delete failed")
            )
            if (res.isSuccess) {
                AssistantResponse(
                    message = "Moved **\"${pending.target.subject}\"** to Trash on **${pending.account.emailAddress}**.",
                    spokenText = "Deleted the email ${pending.target.subject}.",
                    actionLabel = "Email Deleted",
                    routedModelBadge = "${pending.account.provider} · Local"
                )
            } else {
                AssistantResponse(
                    message = "Failed to delete email: ${res.exceptionOrNull()?.message ?: "unknown error"}",
                    actionSuccess = false,
                    actionLabel = "Delete Failed",
                    routedModelBadge = "${pending.account.provider} · Local"
                )
            }
        }
    }

    private fun pickAccount(accounts: List<EmailAccountEntity>, hint: EmailProvider?): EmailAccountEntity? {
        val scoped = if (hint == null) accounts else accounts.filter { it.provider == hint.name }
        return scoped.firstOrNull()
    }
}
