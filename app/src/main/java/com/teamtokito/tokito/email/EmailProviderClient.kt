package com.teamtokito.tokito.email

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class EmailApiException(message: String, val httpCode: Int = 0) : IOException(message)

interface EmailProviderClient {
    suspend fun fetchProfile(accessToken: String): RemoteProfile
    suspend fun listMessages(accessToken: String, folder: EmailFolder, maxResults: Int = 20): List<RemoteEmailMessage>
    suspend fun createDraft(accessToken: String, req: EmailComposeRequest)
    suspend fun sendMessage(accessToken: String, req: EmailComposeRequest)
    suspend fun deleteMessage(accessToken: String, remoteId: String)
}

internal object EmailHttp {

    private const val CONNECT_MS = 15_000
    private const val READ_MS = 25_000

    suspend fun request(
        url: String,
        method: String,
        bearerToken: String? = null,
        contentType: String = "application/json; charset=UTF-8",
        body: String? = null
    ): String = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_MS
            readTimeout = READ_MS
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType)
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = when (code) {
                    401 -> "Email session expired. Please reconnect account."
                    403 -> "Insufficient Gmail/Outlook permissions."
                    404 -> "Email message was not found on server."
                    else -> "Email server error ($code)."
                }
                throw EmailApiException(msg, code)
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    fun stripHtml(html: String): String = html
        .replace(Regex("(?is)<style.*?</style>"), " ")
        .replace(Regex("(?is)<script.*?</script>"), " ")
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}
