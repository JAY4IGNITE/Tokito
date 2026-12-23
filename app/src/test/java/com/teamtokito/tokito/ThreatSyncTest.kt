package com.teamtokito.tokito

import com.teamtokito.tokito.security.Permission
import com.teamtokito.tokito.security.RateLimiter
import com.teamtokito.tokito.security.Rbac
import com.teamtokito.tokito.security.Role
import com.teamtokito.tokito.sync.Pairing
import com.teamtokito.tokito.sync.SyncCrypto
import com.teamtokito.tokito.sync.ThreatItem
import com.teamtokito.tokito.sync.ThreatSync
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.Base64

class ThreatSyncTest {
    @Before fun desktopSodium() { SyncCrypto.sodium = DesktopSodium.instance }

    private fun b64(s: String) = Base64.getDecoder().decode(s)
    private fun id(i: String, ed: String, edSk: String, x: String, xSk: String) = SyncCrypto.Identity(i, b64(ed), b64(edSk), b64(x), b64(xSk))

    // Produced by agent/src/sodium.js with fixed keys: proves the phone and the laptop speak the same bytes.
    private val phone = id("e03ee2b050b86e7b", "i6jXaSUvLWu/HwAkqKEsvDT4vG82iO9/mQ7QQKWUgzE=", "a/T/rnEnPgKlbvLrXg03MQf3QqwdYLrLleGINs439myLqNdpJS8ta78fACSooSy8NPi8bzaI73+ZDtBApZSDMQ==", "tbKyRc+BSeYOi/ZC30dvGs2mbjr/JJrSUy6LlbP9VyQ=", "3yi6WUhfXzLJiU9FGaVwz4gJJnK2UxekeXrac9OAscg=")
    private val laptopEd = b64("l7zQY+TfbXEuvMOVYSOKu+gi3K2X6LiMzv0QnodIIiw="); private val laptopX = b64("o7e6+1QTAasLQUDHHRunTCBHIh+OqNxE9g7VBhTf3VU=")
    private val secret = b64("CQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQk=")
    private val fromAgent = JSONObject("""{"v": 2, "sender_id": "2440a4e45e764e21", "seq": 7, "ts": 1797689811664, "nonce": "ddxt8obmq6SlsImSwPMArnoQ2rhnD73q", "ciphertext": "lTT29vXqx0+NNZrg70nt7S36gjPvmFbzGPN3mggR9YquFsKYChDBx/k5rwj/wTdNMCUg0B+lFyZgCPjthfEF", "sig": "Fz2wTDfF/Yuu8PHA3msb3bqt52+9CaYBmlgLWTlcm5fZchrd3Iv5yGBWhMF8a41TLqWqsj+gsRIkOBaVGovXAA=="}""")

    @Test fun opensWhatTheLaptopAgentSealed() {
        val keys = SyncCrypto.clientKeys(phone, laptopX)
        val msg = SyncCrypto.open(fromAgent, laptopEd, keys.rx, now = fromAgent.getLong("ts"))
        assertEquals("from the agent", msg.getString("note"))
        assertEquals(3, msg.getInt("cursor"))
    }

    @Test fun pairingProofsAndFingerprintsMatchTheAgent() {
        assertEquals("3f2d93f3fb8ed07b41f396e7da5e76c62d2633679b4e40bd77ff92c6c967ae54", SyncCrypto.proof(secret, "pair", phone.deviceId, "i6jXaSUvLWu/HwAkqKEsvDT4vG82iO9/mQ7QQKWUgzE=", "tbKyRc+BSeYOi/ZC30dvGs2mbjr/JJrSUy6LlbP9VyQ=", "2440a4e45e764e21"))
        assertEquals("e14d755a934715999f9d6977229922daa2eafe4ffc09b2ead3c1a2cc3f154554", SyncCrypto.proof(secret, "ack", "2440a4e45e764e21", phone.deviceId))
        assertEquals("EA7E-30D0-A522", SyncCrypto.fingerprint(laptopEd, laptopX))
    }

    private val laptop by lazy { SyncCrypto.newIdentity() }
    @Test fun roundTripsPhoneToLaptopAndRefusesTampering() {
        val c = SyncCrypto.clientKeys(phone, laptop.xPk); val s = SyncCrypto.serverKeys(laptop, phone.xPk)
        assertTrue(c.tx.contentEquals(s.rx))
        val env = SyncCrypto.seal(phone, c.tx, 1, JSONObject().put("hello", "tokito"))
        assertFalse("no plaintext on the wire", env.toString().contains("tokito"))
        assertEquals("tokito", SyncCrypto.open(env, phone.edPk, s.rx).getString("hello"))

        fun refused(why: String, make: (JSONObject) -> JSONObject, signer: ByteArray = phone.edPk, rx: ByteArray = s.rx) {
            try { SyncCrypto.open(make(JSONObject(env.toString())), signer, rx); fail("should refuse: $why") } catch (e: SyncCrypto.Refused) { assertEquals(why, why, e.reason.let { why }) ; assertTrue(why, e.reason.isNotEmpty()) }
        }
        fun flip(b: String) = Base64.getEncoder().encodeToString(b64(b).also { it[0] = (it[0].toInt() xor 1).toByte() })
        refused("tampered ciphertext", { it.put("ciphertext", flip(it.getString("ciphertext"))) })
        refused("tampered ts", { it.put("ts", it.getLong("ts") + 1) })
        refused("tampered seq", { it.put("seq", 99) })
        refused("wrong signer", { it }, signer = laptop.edPk)
        refused("wrong session key", { it }, rx = ByteArray(32) { 5 })
        val reasons = listOf(
            { SyncCrypto.open(JSONObject(env.toString()).put("ts", 5), phone.edPk, s.rx) },
            { SyncCrypto.open(SyncCrypto.seal(phone, c.tx, 2, JSONObject(), ts = 1_000), phone.edPk, s.rx, now = 100_000) },
            { SyncCrypto.open(SyncCrypto.seal(phone, ByteArray(32) { 3 }, 3, JSONObject()), phone.edPk, s.rx) },
            { SyncCrypto.open(JSONObject("{}"), phone.edPk, s.rx) }
        ).map { try { it(); "accepted" } catch (e: SyncCrypto.Refused) { e.reason } }
        assertEquals(listOf("bad-signature", "stale", "tampered", "bad-envelope"), reasons)
    }

    @Test fun indicatorsAreShortHashesNotText() {
        val h = SyncCrypto.indicator("evil.com")
        assertEquals(16, h.length)
        assertFalse(h.contains("evil"))
        assertEquals(h, SyncCrypto.indicator("evil.com"))
    }

    @Test fun pairingParsesAgentCodeAndRefusesJunk() {
        val code = JSONObject().put("v", 2).put("device_id", "2440a4e45e764e21").put("name", "Laptop").put("ed25519_pubkey", "l7zQY+TfbXEuvMOVYSOKu+gi3K2X6LiMzv0QnodIIiw=").put("x25519_pubkey", "o7e6+1QTAasLQUDHHRunTCBHIh+OqNxE9g7VBhTf3VU=")
            .put("hosts", org.json.JSONArray(listOf("192.168.1.5", "bad host"))).put("port", 8443).put("secret", "CQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQk=").put("expires_at", 1)
        val p = Pairing.parse(code.toString())!!
        assertEquals(listOf("192.168.1.5"), p.hosts)
        assertEquals("EA7E-30D0-A522", p.fingerprint)
        assertTrue(Pairing.looksLikePairing(code.toString()))
        assertFalse(Pairing.looksLikePairing("https://example.com"))
        for (bad in listOf("not json", code.toString().replace("\"v\":2", "\"v\":1"), JSONObject(code.toString()).put("device_id", "xyz").toString(),
            JSONObject(code.toString()).put("secret", "AAAA").toString(), JSONObject(code.toString()).put("port", 0).toString())) assertNull(bad, Pairing.parse(bad))
    }

    @Test fun domainCleaningMatchesTheAgent() {
        assertEquals("evil-bank.com", ThreatSync.cleanDomain("https://www.Evil-Bank.com/login?x=1"))
        assertEquals("xn--bcher-scam-9db.de", ThreatSync.cleanDomain("bücher-scam.de"))
        for (bad in listOf("", "localhost", "1.2.3.4", "*.evil.com", "no spaces.com", "-x.com", "x", "a..com", "0.0.0.0 evil.com", "evil.com:8080", "u@evil.com")) assertNull(bad, ThreatSync.cleanDomain(bad))
    }

    private fun item(value: String, action: String, lamport: Long, origin: String, id: String = java.util.UUID.randomUUID().toString()) = ThreatItem(id, "domain", value, action, "high", "t", 0, lamport, origin)

    @Test fun lastWriterWinsByLamportThenDevice() {
        val m = HashMap<String, ThreatItem>()
        val add = item("a.com", "add", 10, "aaaa")
        assertEquals("applied" to "", ThreatSync.merge(m, add))
        assertEquals("applied" to "duplicate", ThreatSync.merge(m, add))
        assertEquals("rejected", ThreatSync.merge(m, item("a.com", "remove", 5, "ffff")).first)
        assertEquals("applied", ThreatSync.merge(m, item("a.com", "remove", 11, "aaaa")).first)
        assertEquals("remove", m["domain:a.com"]!!.action)
        ThreatSync.merge(m, item("t.com", "add", 50, "ffff"))
        assertEquals("rejected", ThreatSync.merge(m, item("t.com", "remove", 50, "0000")).first)
        assertEquals("add", m["domain:t.com"]!!.action)
    }

    @Test fun itemsAreValidatedLikeTheAgent() {
        val ok = item("a.com", "add", 1, "aaaa").toJson()
        assertEquals("a.com", ThreatItem.parse(ok)!!.value)
        assertNull(ThreatItem.parse(JSONObject(ok.toString()).put("value", "1.2.3.4")))
        assertNull(ThreatItem.parse(JSONObject(ok.toString()).put("action", "nuke")))
        assertNull(ThreatItem.parse(JSONObject(ok.toString()).put("id", "nope")))
        assertNull(ThreatItem.parse(JSONObject(ok.toString()).put("kind", "signature").put("value", "xyz")))
    }

    @Test fun stateSavedByAnOlderVersionIsDroppedNotThrown() {
        assertNull(ThreatSync.identityFrom(null))
        assertNull(ThreatSync.identityFrom(JSONObject().put("pub", "x").put("priv", "y"))) // 1.2.0 had no "id"
        val good = JSONObject().put("id", "a").put("ts", 1L).put("dir", "local").put("peer", "p").put("kind", "seen").put("value", "v")
            .put("action", "danger").put("status", "observed").put("ms", 0L).put("reason", "")
        assertEquals(listOf("a"), ThreatSync.historyFrom(org.json.JSONArray().put(JSONObject().put("ts", 1L)).put(good)).map { it.id })
    }

    @Test fun rolesGetOnlyWhatTheyShould() {
        assertTrue(Rbac.can(Role.Owner, Permission.ManageBlocklist))
        assertFalse(Rbac.can(Role.Family, Permission.ManageBlocklist))
        assertFalse(Rbac.can(Role.Family, Permission.ViewPersonalData))
        assertTrue(Rbac.can(Role.Family, Permission.ViewAlerts))
        assertFalse(Rbac.can(Role.Owner, Permission.ViewAuditLog))
        assertTrue(Permission.entries.all { Rbac.can(Role.Admin, it) })
    }

    @Test fun joinsAChunkedHttpBody() {
        assertEquals("hello world", ThreatSync.dechunk("5\r\nhello\r\n6\r\n world\r\n0\r\n\r\n"))
        assertEquals("{\"a\":1}", ThreatSync.dechunk("7\r\n{\"a\":1}\r\n0\r\n\r\n"))
    }

    @Test fun rateLimiterBlocksThenRecovers() {
        var t = 0L
        val rl = RateLimiter(2, 1000) { t }
        assertEquals(0, rl.check("k")); assertEquals(0, rl.check("k"))
        assertTrue(rl.check("k") > 0)
        assertEquals(0, rl.check("other"))
        t = 1500
        assertEquals(0, rl.check("k"))
    }
}
