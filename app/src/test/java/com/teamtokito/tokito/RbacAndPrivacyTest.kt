package com.teamtokito.tokito

import com.teamtokito.tokito.net.DnsBlockNotifier
import com.teamtokito.tokito.security.AuditLog
import com.teamtokito.tokito.security.Permission
import com.teamtokito.tokito.security.Privacy
import com.teamtokito.tokito.security.RateLimiter
import com.teamtokito.tokito.security.Rbac
import com.teamtokito.tokito.security.Role
import com.teamtokito.tokito.security.ThreatReview
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RbacAndPrivacyTest {
    @Test fun familyMemberCanOnlyViewAndChat() {
        assertTrue(Rbac.can(Role.Family, Permission.ViewAlerts))
        assertTrue(Rbac.can(Role.Family, Permission.UseChat))
        for (p in Permission.entries - setOf(Permission.ViewAlerts, Permission.UseChat)) assertFalse("$p", Rbac.can(Role.Family, p))
    }

    @Test fun ownerManagesDevicesButNotRolesOrAuditLog() {
        for (p in listOf(Permission.ManageBlocklist, Permission.ManageSync, Permission.ViewPersonalData, Permission.ChangeSettings)) assertTrue("$p", Rbac.can(Role.Owner, p))
        assertFalse(Rbac.can(Role.Owner, Permission.ManageRoles))
        assertFalse(Rbac.can(Role.Owner, Permission.ViewAuditLog))
    }

    @Test fun adminHasEveryPermission() {
        for (p in Permission.entries) assertTrue("$p", Rbac.can(Role.Admin, p))
    }

    @Test fun everyStepUpTheLadderNeedsTheOwnersUnlock() {
        assertTrue(Rbac.needsOwnerVerification(Role.Family, Role.Owner))
        assertTrue(Rbac.needsOwnerVerification(Role.Family, Role.Admin))
        assertTrue("Owner to Admin must be verified too", Rbac.needsOwnerVerification(Role.Owner, Role.Admin))
    }

    @Test fun movingDownOrStayingNeedsNoUnlock() {
        assertFalse(Rbac.needsOwnerVerification(Role.Admin, Role.Owner))
        assertFalse(Rbac.needsOwnerVerification(Role.Admin, Role.Family))
        assertFalse(Rbac.needsOwnerVerification(Role.Owner, Role.Family))
        for (r in Role.entries) assertFalse(Rbac.needsOwnerVerification(r, r))
    }

    @Test fun rateLimiterAllowsTheLimitThenWaitsThenRecovers() {
        var now = 0L
        val limiter = RateLimiter(3, 60_000) { now }
        repeat(3) { assertEquals(0, limiter.check("k")) }
        assertTrue("fourth hit must wait", limiter.check("k") > 0)
        assertEquals("another key is not affected", 0, limiter.check("other"))
        now = 60_000
        assertEquals("window passed", 0, limiter.check("k"))
    }

    @Test fun messageTextIsNotKeptUnlessTheOwnerOptsIn() {
        assertEquals("", Privacy.storable(false, "Your electricity will be cut tonight"))
        assertEquals("hello", Privacy.storable(true, "hello"))
    }

    @Test fun auditLogStoresOnlyAHashOfTheTarget() {
        val line = AuditLog.entryJson(1L, "Owner", "dns.block", "ok", "fake-bank-login.com")
        assertFalse(line.toString().contains("fake-bank-login"))
        assertEquals(16, line.getString("target").length)
        assertEquals("", AuditLog.entryJson(1L, "Owner", "x", "ok", "").getString("target"))
    }

    @Test fun trustingASenderClearsItsFlagsAndKeepsOthers() {
        val flag = { key: String -> JSONObject().put("key", key).put("ts", 1) }
        val o = JSONObject().put("flags", JSONArray().put(flag("a|bank")).put(flag("b|shop")))
        val after = ThreatReview.withTrust(o, "a|bank")
        assertTrue(ThreatReview.contains(after, "trusted", "a|bank"))
        assertEquals(1, after.getJSONArray("flags").length())
        assertEquals("b|shop", after.getJSONArray("flags").getJSONObject(0).getString("key"))
    }

    @Test fun blockingASenderRemovesItFromTrusted() {
        val trusted = ThreatReview.withTrust(JSONObject(), "a|bank")
        val blocked = ThreatReview.withBlock(trusted, "a|bank")
        assertTrue(ThreatReview.contains(blocked, "blocked", "a|bank"))
        assertFalse(ThreatReview.contains(blocked, "trusted", "a|bank"))
    }

    @Test fun aBlockedSiteIsAnnouncedOnceEveryTenMinutes() {
        var now = 0L
        val limiter = RateLimiter(1, DnsBlockNotifier.WINDOW_MS) { now }
        assertTrue(DnsBlockNotifier.due("fake-bank-login.com", limiter))
        assertFalse(DnsBlockNotifier.due("fake-bank-login.com", limiter))
        assertTrue("another site is announced", DnsBlockNotifier.due("other-scam.example", limiter))
        now = DnsBlockNotifier.WINDOW_MS
        assertTrue("after ten minutes", DnsBlockNotifier.due("fake-bank-login.com", limiter))
    }
}
