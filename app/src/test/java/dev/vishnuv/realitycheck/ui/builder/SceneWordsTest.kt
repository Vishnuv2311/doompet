package dev.vishnuv.realitycheck.ui.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// functions/src/test/sceneWords.test.ts holds the server to these same words
class SceneWordsTest {
    @Test fun tooLittleToDrawFrom() {
        listOf("", "   ", "a", "ab", "a b", "aaa", "AAA?", "!!!", "123", "🐱🐱🐱").forEach {
            assertFalse(it, enoughWords(it))
        }
    }

    @Test fun enoughToDrawFrom() {
        listOf("cat", "a car", "my red car, people throw stones at it", "कार", "मेरी बिल्ली", "小猫咪", "кот").forEach {
            assertTrue(it, enoughWords(it))
        }
    }

    @Test fun onlyWhatWasTypedIsTooShort() {
        assertEquals(false, wordsTooShort(""))
        assertEquals(false, wordsTooShort("  "))
        assertEquals(true, wordsTooShort("a"))
        assertEquals(false, wordsTooShort("a car"))
    }
}
