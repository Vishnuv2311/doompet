package dev.vishnuv.realitycheck.ui

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartIntentTest {
    @Test fun `a fresh start follows its intent`() {
        assertTrue(followsStartIntent(restored = false, flags = 0))
        assertTrue(followsStartIntent(restored = false, flags = Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @Test fun `a restored activity doesn't, its route is on the saved stack`() {
        assertFalse(followsStartIntent(restored = true, flags = 0))
    }

    // BUG-48: the tracking notice's intent came back from Recents and showed "Android stopped it" again
    @Test fun `Recents starting it again with the old intent doesn't`() {
        assertFalse(followsStartIntent(restored = false, flags = Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
