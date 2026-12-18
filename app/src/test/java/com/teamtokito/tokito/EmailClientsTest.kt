package com.teamtokito.tokito

import com.sun.net.httpserver.HttpServer
import com.teamtokito.tokito.email.EmailComposeRequest
import com.teamtokito.tokito.email.EmailFolder
import com.teamtokito.tokito.email.EmailOAuthManager
import com.teamtokito.tokito.email.EmailProvider
import com.teamtokito.tokito.email.GmailRestClient
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.Base64

class EmailClientsTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun pkceChallengeMatchesRfc7636Vector() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val challenge = EmailOAuthManager.pkceChallenge(verifier)
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challenge)
    }

    @Test
    fun buildAuthUrlContainsPkceAndRedirect() {
        val gmailUrl = EmailOAuthManager.buildAuthUrl(
            provider = EmailProvider.GMAIL,
            clientId = "google-cid",
            state = "st1",
            challenge = "ch1"
        )
        assertTrue(gmailUrl.contains("accounts.google.com"))
        assertTrue(gmailUrl.contains("client_id=google-cid"))
        assertTrue(gmailUrl.contains("code_challenge=ch1"))

    }

    @Test
    fun gmailClientListsParsesDraftsSendsAndTrashesOverHttp() = runBlocking {
        val bodyPlain = "Hello Alice from local Gmail test"
        val bodyB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(bodyPlain.toByteArray(StandardCharsets.UTF_8))
        var capturedDraftJson = ""
        var capturedSendJson = ""
        var trashed = false

        server.createContext("/gmail/v1/users/me/profile") { ex ->
            val resp = """{"emailAddress":"alice@gmail.com"}"""
            ex.sendResponseHeaders(200, resp.length.toLong())
            ex.responseBody.use { it.write(resp.toByteArray()) }
        }
        server.createContext("/gmail/v1/users/me/messages") { ex ->
            val path = ex.requestURI.path
            when {
                ex.requestMethod == "GET" && path == "/gmail/v1/users/me/messages" -> {
                    val resp = """{"messages":[{"id":"m1","threadId":"t1"}]}"""
                    ex.sendResponseHeaders(200, resp.length.toLong())
                    ex.responseBody.use { it.write(resp.toByteArray()) }
                }
                ex.requestMethod == "GET" && path == "/gmail/v1/users/me/messages/m1" -> {
                    val resp = """{
                        "id":"m1","threadId":"t1","labelIds":["INBOX","UNREAD"],
                        "snippet":"Hello Alice","internalDate":"1700000000000",
                        "payload":{
                            "headers":[
                                {"name":"From","value":"Bob <bob@example.com>"},
                                {"name":"To","value":"alice@gmail.com"},
                                {"name":"Subject","value":"Sprint Review"}
                            ],
                            "mimeType":"text/plain",
                            "body":{"data":"$bodyB64"}
                        }
                    }"""
                    ex.sendResponseHeaders(200, resp.length.toLong())
                    ex.responseBody.use { it.write(resp.toByteArray()) }
                }
                ex.requestMethod == "POST" && path == "/gmail/v1/users/me/messages/m1/trash" -> {
                    trashed = true
                    val resp = """{"id":"m1"}"""
                    ex.sendResponseHeaders(200, resp.length.toLong())
                    ex.responseBody.use { it.write(resp.toByteArray()) }
                }
                ex.requestMethod == "POST" && path == "/gmail/v1/users/me/messages/send" -> {
                    capturedSendJson = ex.requestBody.bufferedReader().readText()
                    val resp = """{"id":"m2"}"""
                    ex.sendResponseHeaders(200, resp.length.toLong())
                    ex.responseBody.use { it.write(resp.toByteArray()) }
                }
                else -> ex.sendResponseHeaders(404, 0)
            }
        }
        server.createContext("/gmail/v1/users/me/drafts") { ex ->
            capturedDraftJson = ex.requestBody.bufferedReader().readText()
            val resp = """{"id":"d1"}"""
            ex.sendResponseHeaders(200, resp.length.toLong())
            ex.responseBody.use { it.write(resp.toByteArray()) }
        }

        val client = GmailRestClient(baseUrl = "$baseUrl/gmail/v1/users/me")
        val profile = client.fetchProfile("tok")
        assertEquals("alice@gmail.com", profile.emailAddress)

        val msgs = client.listMessages("tok", EmailFolder.INBOX, maxResults = 5)
        assertEquals(1, msgs.size)
        assertEquals("Sprint Review", msgs[0].subject)
        assertEquals(bodyPlain, msgs[0].bodyText)
        assertTrue(msgs[0].isUnread)

        client.createDraft("tok", EmailComposeRequest("bob@example.com", "Hi", "Draft body"))
        assertTrue(capturedDraftJson.contains("\"raw\""))

        client.sendMessage("tok", EmailComposeRequest("bob@example.com", "Hi", "Sent body"))
        assertTrue(capturedSendJson.contains("\"raw\""))

        client.deleteMessage("tok", "m1")
        assertTrue(trashed)
    }

}
