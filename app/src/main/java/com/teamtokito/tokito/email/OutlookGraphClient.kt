package com.teamtokito.tokito.email

import com.teamtokito.tokito.email.EmailJson.arrVal
import com.teamtokito.tokito.email.EmailJson.bool
import com.teamtokito.tokito.email.EmailJson.objVal
import com.teamtokito.tokito.email.EmailJson.str
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Direct REST client for Microsoft Graph API (`https://graph.microsoft.com/v1.0/me`).
 */
class OutlookGraphClient(
    private val baseUrl: String = "https://graph.microsoft.com/v1.0/me"
) : EmailProviderClient {

    private fun cleanBase() = baseUrl.trimEnd('/')

    override suspend fun fetchProfile(accessToken: String): RemoteProfile {
        val raw = EmailHttp.request("${cleanBase()}?\$select=displayName,mail,userPrincipalName", "GET", accessToken)
        val obj = EmailJson.parseObject(raw)
        val email = obj.str("mail").ifBlank { obj.str("userPrincipalName") }
        if (email.isBlank()) throw EmailApiException("Missing Outlook account email.")
        val name = obj.str("displayName").ifBlank { email.substringBefore('@') }
        return RemoteProfile(emailAddress = email, displayName = name)
    }

    override suspend fun listMessages(accessToken: String, folder: EmailFolder, maxResults: Int): List<RemoteEmailMessage> {
        val folderSegment = when (folder) {
            EmailFolder.INBOX -> "inbox"
            EmailFolder.DRAFTS -> "drafts"
            EmailFolder.SENT -> "sentitems"
        }
        val select = "\$top=$maxResults&\$orderby=receivedDateTime%20desc&\$select=id,conversationId,subject,bodyPreview,body,from,toRecipients,receivedDateTime,isRead,internetMessageHeaders"
        val raw = EmailHttp.request("${cleanBase()}/mailFolders/$folderSegment/messages?$select", "GET", accessToken)
        val items = EmailJson.parseObject(raw).arrVal("value").mapNotNull {
            @Suppress("UNCHECKED_CAST")
            it as? Map<String, Any?>
        }
        return items.mapNotNull { item ->
            val id = item.str("id")
            if (id.isEmpty()) return@mapNotNull null
            val fromObj = item.objVal("from").objVal("emailAddress")
            val fromAddr = fromObj.str("address").let { addr ->
                val n = fromObj.str("name")
                if (n.isNotBlank() && addr.isNotBlank()) "$n <$addr>" else addr.ifBlank { n }
            }
            val toList = item.arrVal("toRecipients").mapNotNull { rec ->
                @Suppress("UNCHECKED_CAST")
                val r = rec as? Map<String, Any?>
                r?.objVal("emailAddress")?.str("address")?.takeIf { it.isNotBlank() }
            }.joinToString(", ")

            val bodyObj = item.objVal("body")
            val rawContent = bodyObj.str("content")
            val isHtml = bodyObj.str("contentType").equals("html", ignoreCase = true)
            val authResults = item.arrVal("internetMessageHeaders")
                .mapNotNull { it as? Map<*, *> }
                .filter { (it["name"] as? String).equals("Authentication-Results", ignoreCase = true) }
                .joinToString(" ") { it["value"]?.toString().orEmpty() }
            val bodyText = if (isHtml) {
                EmailHttp.stripHtml(rawContent)
            } else {
                rawContent
            }.ifBlank { item.str("bodyPreview") }

            RemoteEmailMessage(
                remoteId = id,
                threadId = item.str("conversationId"),
                folder = folder,
                fromAddress = fromAddr,
                toAddresses = toList,
                subject = item.str("subject").ifBlank { "(No subject)" },
                snippet = item.str("bodyPreview").ifBlank { bodyText.take(140) },
                bodyText = bodyText,
                receivedAt = parseIso8601(item.str("receivedDateTime")),
                isUnread = !item.bool("isRead"),
                links = if (isHtml) EmailHttp.extractAnchors(rawContent) else emptyList(),
                authFailed = EmailHttp.authFailed(authResults)
            )
        }
    }

    override suspend fun createDraft(accessToken: String, req: EmailComposeRequest) {
        val payload = messageJson(req)
        EmailHttp.request("${cleanBase()}/messages", "POST", accessToken, body = payload)
    }

    override suspend fun sendMessage(accessToken: String, req: EmailComposeRequest) {
        val payload = EmailJson.obj(
            "message" to EmailJson.RawJson(messageJson(req)),
            "saveToSentItems" to true
        )
        EmailHttp.request("${cleanBase()}/sendMail", "POST", accessToken, body = payload)
    }

    override suspend fun deleteMessage(accessToken: String, remoteId: String) {
        EmailHttp.request("${cleanBase()}/messages/$remoteId", "DELETE", accessToken)
    }

    override suspend fun markSpam(accessToken: String, remoteId: String) {
        val body = EmailJson.obj("destinationId" to "junkemail")
        EmailHttp.request("${cleanBase()}/messages/$remoteId/move", "POST", accessToken, body = body)
    }

    private fun messageJson(req: EmailComposeRequest): String {
        val recipients = req.to.split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { addr -> mapOf("emailAddress" to mapOf("address" to addr)) }
        return EmailJson.obj(
            "subject" to req.subject,
            "body" to mapOf("contentType" to "Text", "content" to req.body),
            "toRecipients" to recipients
        )
    }

    private fun parseIso8601(raw: String): Long {
        if (raw.isBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return System.currentTimeMillis()
    }
}
