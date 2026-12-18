package com.teamtokito.tokito.email

enum class EmailProvider(val label: String) {
    GMAIL("Gmail"),
    OUTLOOK("Outlook")
}

enum class EmailFolder(val label: String) {
    INBOX("Inbox"),
    DRAFTS("Drafts"),
    SENT("Sent")
}

data class EmailTokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtEpochSec: Long
)

/** An anchor in an HTML mail: what the reader sees ([text]) and where it really goes ([href]). */
data class EmailLink(val text: String, val href: String)

data class RemoteEmailMessage(
    val remoteId: String,
    val threadId: String,
    val folder: EmailFolder,
    val fromAddress: String,
    val toAddresses: String,
    val subject: String,
    val snippet: String,
    val bodyText: String,
    val receivedAt: Long,
    val isUnread: Boolean,
    val links: List<EmailLink> = emptyList(),
    /** The receiving server reported SPF, DKIM or DMARC failing for this message. */
    val authFailed: Boolean = false
)

data class RemoteProfile(
    val emailAddress: String,
    val displayName: String
)

data class EmailComposeRequest(
    val to: String,
    val subject: String,
    val body: String
)
