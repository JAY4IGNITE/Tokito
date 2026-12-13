package com.teamtokito.tokito

import com.teamtokito.tokito.email.EmailTokenStore
import com.teamtokito.tokito.email.EmailTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailTokenStoreTest {

    @Test
    fun tokenExpiryCheckTriggersRefreshWithinSixtySeconds() {
        val fresh = EmailTokens("acc", "ref", expiresAtEpochSec = 2000L)
        val expiring = EmailTokens("acc", "ref", expiresAtEpochSec = 1050L)
        assertFalse(EmailTokenStore.isExpiringSoon(fresh, nowEpochSec = 1000L))
        assertTrue(EmailTokenStore.isExpiringSoon(expiring, nowEpochSec = 1000L))
    }

    @Test
    fun vaultSlotNameRestrictsCharactersSafely() {
        assertEquals("email_tok_acc-123", EmailTokenStore.tokenFileName("acc-123"))
        assertEquals("email_tok_user_1", EmailTokenStore.tokenFileName("user/1"))
    }
}
