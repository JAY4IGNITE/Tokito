package com.teamtokito.tokito.email

import com.teamtokito.tokito.email.EmailJson.arrVal
import com.teamtokito.tokito.email.EmailJson.objVal
import com.teamtokito.tokito.email.EmailJson.str
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Direct REST client for Gmail API (`https://gmail.googleapis.com/gmail/v1/users/me`).
 */
class GmailRestClient(
    private val baseUrl: String = "https://gmail.googleapis.com/gmail/v1/users/me"
) : EmailProviderClient {

    private fun cleanBase() = baseUrl.trimEnd('/')

    override suspend fun fetchProfile(accessToken: String): RemoteProfile {
        val raw = EmailHttp.request("${cleanBase()}/profile", "GET", accessToken)
        val obj = EmailJson.parseObject(raw)
        val email = obj.str("emailAddress").ifBlank { throw EmailApiException("Missing Gmail profile email.") }
        return RemoteProfile(emailAddress = email, displayName = email.substringBefore('@'))
    }

    override suspend fun listMessages(accessToken: String, folder: EmailFolder, maxResults: Int): List<RemoteEmailMessage> {
        val label = when (folder) {
            EmailFolder.INBOX -> "INBOX"
            EmailFolder.DRAFTS -> "DRAFT"
            EmailFolder.SENT -> "SENT"
        }
        val listRaw = EmailHttp.request(
            "${cleanBase()}/messages?maxResults=$maxResults&labelIds=${URLEncoder.encode(label, "UTF-8")}",
            "GET",
            accessToken
        )
        val listObj = EmailJson.parseObject(listRaw)
        val refs = listObj.arrVal("messages").mapNotNull { it as? Map<*, *> }
        // Four at a time: one request per message, in order, was 20 round trips back to back.
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        return kotlinx.coroutines.coroutineScope {
            refs.take(maxResults).mapNotNull { (it["id"] as? String)?.takeIf(String::isNotEmpty) }.map { id ->
                async {
                    gate.withPermit {
                        val detailRaw = EmailHttp.request("${cleanBase()}/messages/$id?format=full", "GET", accessToken)
                        parseMessage(EmailJson.parseObject(detailRaw), folder)
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    override suspend fun createDraft(accessToken: String, req: EmailComposeRequest) {
        val rawMime = encodeMimeBase64Url(req)
        val payload = EmailJson.obj("message" to EmailJson.RawJson(EmailJson.obj("raw" to rawMime)))
        EmailHttp.request("${cleanBase()}/drafts", "POST", accessToken, body = payload)
    }

    override suspend fun sendMessage(accessToken: String, req: EmailComposeRequest) {
        val rawMime = encodeMimeBase64Url(req)
        val payload = EmailJson.obj("raw" to rawMime)
        EmailHttp.request("${cleanBase()}/messages/send", "POST", accessToken, body = payload)
    }

    override suspend fun deleteMessage(accessToken: String, remoteId: String) {
        EmailHttp.request("${cleanBase()}/messages/$remoteId/trash", "POST", accessToken, body = "{}")
    }

    override suspend fun markSpam(accessToken: String, remoteId: String) {
        val body = EmailJson.obj(
            "addLabelIds" to listOf("SPAM"),
            "removeLabelIds" to listOf("INBOX")
        )
        EmailHttp.request("${cleanBase()}/messages/$remoteId/modify", "POST", accessToken, body = body)
    }

    private fun parseMessage(msg: Map<String, Any?>, folder: EmailFolder): RemoteEmailMessage? {
        val id = msg.str("id")
        if (id.isEmpty()) return null
        val threadId = msg.str("threadId")
        val snippet = msg.str("snippet")
        val receivedAt = msg.str("internalDate").toLongOrNull() ?: System.currentTimeMillis()
        val labels = msg.arrVal("labelIds").mapNotNull { it as? String }
        val isUnread = "UNREAD" in labels

        val payload = msg.objVal("payload")
        val headers = payload.arrVal("headers").mapNotNull { it as? Map<*, *> }
        fun header(name: String): String =
            headers.firstOrNull { (it["name"] as? String).equals(name, ignoreCase = true) }
                ?.get("value")?.toString().orEmpty()

        val bodyText = extractBody(payload).ifBlank { snippet }
        val authResults = headers
            .filter { (it["name"] as? String).equals("Authentication-Results", ignoreCase = true) }
            .joinToString(" ") { it["value"]?.toString().orEmpty() }
        return RemoteEmailMessage(
            remoteId = id,
            threadId = threadId,
            folder = folder,
            fromAddress = header("From"),
            toAddresses = header("To"),
            subject = header("Subject").ifBlank { "(No subject)" },
            snippet = snippet.ifBlank { bodyText.take(140) },
            bodyText = bodyText,
            receivedAt = receivedAt,
            isUnread = isUnread,
            links = EmailHttp.extractAnchors(findHtml(payload)),
            authFailed = EmailHttp.authFailed(authResults)
        )
    }

    /** The decoded text/html part, wherever it sits in the MIME tree; empty when there is none. */
    @Suppress("UNCHECKED_CAST")
    private fun findHtml(part: Map<String, Any?>): String {
        val data = part.objVal("body").str("data")
        if (data.isNotEmpty() && part.str("mimeType").equals("text/html", ignoreCase = true)) {
            return decodeBase64Url(data)
        }
        for (p in part.arrVal("parts").mapNotNull { it as? Map<String, Any?> }) {
            findHtml(p).takeIf { it.isNotEmpty() }?.let { return it }
        }
        return ""
    }

    @Suppress("UNCHECKED_CAST")
    private fun extractBody(part: Map<String, Any?>): String {
        val mime = part.str("mimeType").lowercase()
        val data = part.objVal("body").str("data")
        if (data.isNotEmpty() && (mime == "text/plain" || mime.isEmpty())) {
            return decodeBase64Url(data)
        }
        val parts = part.arrVal("parts").mapNotNull { it as? Map<String, Any?> }
        for (p in parts) {
            if (p.str("mimeType").equals("text/plain", ignoreCase = true)) {
                val text = extractBody(p)
                if (text.isNotBlank()) return text
            }
        }
        for (p in parts) {
            val nested = extractBody(p)
            if (nested.isNotBlank()) return nested
        }
        if (data.isNotEmpty() && mime == "text/html") {
            return EmailHttp.stripHtml(decodeBase64Url(data))
        }
        return ""
    }

    private fun decodeBase64Url(encoded: String): String = runCatching {
        val bytes = Base64.getUrlDecoder().decode(encoded)
        String(bytes, StandardCharsets.UTF_8)
    }.getOrDefault("")

    // shortcut: one encoded-word, so a non-ASCII subject over ~45 characters is not split per RFC 2047; split it if long ones show up.
    internal fun encodeHeader(value: String): String =
        if (value.all { it.code < 128 }) value
        else "=?UTF-8?B?" + java.util.Base64.getEncoder().encodeToString(value.toByteArray(StandardCharsets.UTF_8)) + "?="

    private fun encodeMimeBase64Url(req: EmailComposeRequest): String {
        val rfc2822 = buildString {
            append("To: ").append(req.to.replace("\r", "").replace("\n", "")).append("\r\n")
            append("Subject: ").append(encodeHeader(req.subject.replace("\r", "").replace("\n", ""))).append("\r\n")
            append("MIME-Version: 1.0\r\n")
            append("Content-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: 8bit\r\n\r\n")
            append(req.body)
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(rfc2822.toByteArray(StandardCharsets.UTF_8))
    }
}
