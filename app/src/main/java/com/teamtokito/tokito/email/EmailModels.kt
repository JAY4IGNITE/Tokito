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
    val isUnread: Boolean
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
