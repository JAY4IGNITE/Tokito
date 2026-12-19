package com.teamtokito.tokito

import com.teamtokito.tokito.security.Permission
import com.teamtokito.tokito.security.RateLimiter
import com.teamtokito.tokito.security.Rbac
import com.teamtokito.tokito.security.Role
import com.teamtokito.tokito.sync.Pairing
import com.teamtokito.tokito.sync.SyncCrypto
import com.teamtokito.tokito.sync.ThreatSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class ThreatSyncTest {
    private val key = ByteArray(32) { 7 }

    @Test fun opensWhatTheLaptopAgentSealed() {
        // Produced by agent/src/crypto.js seal(Buffer.alloc(32, 7), {hello:"tokito",n:1}, "abcdef012345").
        val fromAgent = "la1MfIepzwiuo270Q2n7wWZ8Ox2gYFREKe1NtGgYzFIML0GBf7yULPE5p5l029Dqg+JRmQ=="
        assertEquals("""{"hello":"tokito","n":1}""", SyncCrypto.open(key, fromAgent, "abcdef012345"))
    }

    @Test fun roundTripsAndRejectsWrongKeyAadAndTampering() {
        val env = SyncCrypto.seal(key, "hi", "pair1")
        assertEquals("hi", SyncCrypto.open(key, env, "pair1"))
        for (bad in listOf({ SyncCrypto.open(ByteArray(32), env, "pair1") }, { SyncCrypto.open(key, env, "pair2") })) {
            try { bad(); fail("should not open") } catch (_: Exception) {}
        }
        val raw = Base64.getDecoder().decode(env); raw[14] = (raw[14].toInt() xor 1).toByte()
        try { SyncCrypto.open(key, Base64.getEncoder().encodeToString(raw), "pair1"); fail() } catch (_: Exception) {}
    }

    @Test fun indicatorsAreShortHashesNotText() {
        val h = SyncCrypto.indicator("evil.com")
        assertEquals(16, h.length)
        assertFalse(h.contains("evil"))
        assertEquals(h, SyncCrypto.indicator("evil.com"))
    }

    @Test fun pairingParsesAgentCodeAndRefusesJunk() {
        val code = """{"v":1,"name":"Laptop","hosts":["192.168.1.5","bad host"],"port":8443,"pairId":"abcdef012345","key":"${Base64.getEncoder().encodeToString(key)}"}"""
        val p = assertNotNull(Pairing.parse(code)).let { Pairing.parse(code)!! }
        assertEquals(listOf("192.168.1.5"), p.hosts)
        assertEquals(8443, p.port)
        assertNull(Pairing.parse("not json"))
        assertNull(Pairing.parse(code.replace("abcdef012345", "xyz")))
        assertNull(Pairing.parse(code.replace(Base64.getEncoder().encodeToString(key), "AAAA")))
        assertNull(Pairing.parse(code.replace("\"v\":1", "\"v\":2")))
        assertTrue(Pairing.looksLikePairing(code))
        assertFalse(Pairing.looksLikePairing("https://example.com"))
    }

    @Test fun domainCleaningMatchesTheAgent() {
        assertEquals("evil-bank.com", ThreatSync.cleanDomain("https://www.Evil-Bank.com/login?x=1"))
        for (bad in listOf("", "localhost", "1.2.3.4", "no spaces.com", "-x.com", "x", "a..com", "0.0.0.0 evil.com")) assertNull(bad, ThreatSync.cleanDomain(bad))
    }

    @Test fun rolesGetOnlyWhatTheyShould() {
        assertTrue(Rbac.can(Role.Owner, Permission.ManageBlocklist))
        assertFalse(Rbac.can(Role.Family, Permission.ManageBlocklist))
        assertFalse(Rbac.can(Role.Family, Permission.ViewPersonalData))
        assertTrue(Rbac.can(Role.Family, Permission.ViewAlerts))
        assertFalse(Rbac.can(Role.Owner, Permission.ViewAuditLog))
        assertTrue(Role.entries.all { Rbac.can(Role.Admin, Permission.ManageRoles) || it != Role.Admin })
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
