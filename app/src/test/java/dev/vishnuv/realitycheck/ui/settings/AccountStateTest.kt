package dev.vishnuv.realitycheck.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountStateTest {
    @Test fun accountStates() {
        assertEquals(AccountState.Unavailable, accountState(signInReady = false, signedIn = false, email = null, credits = null))
        assertEquals(AccountState.SignedOut, accountState(true, false, null, null))
        assertEquals(AccountState.SignedIn("asha.k@example.com", 9), accountState(true, true, "asha.k@example.com", 9))
    }

    @Test fun creditsLabelLoading() = assertEquals("Checking credits…", creditsLabel(null))

    @Test fun creditsLabelCounts() {
        assertEquals("1 credit", creditsLabel(1))
        assertEquals("0 credits", creditsLabel(0))
        assertEquals("9 credits", creditsLabel(9))
    }

    @Test fun avatar() {
        assertEquals("A", avatarLetter("asha.k@example.com"))
        assertNull(avatarLetter(null))
        assertNull(avatarLetter(""))
    }
}
