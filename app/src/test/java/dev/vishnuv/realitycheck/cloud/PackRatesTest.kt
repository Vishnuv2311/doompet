package dev.vishnuv.realitycheck.cloud

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PackRatesTest {
    @Test fun bestValueNeedsAClearWinner() {
        assertEquals(2, bestValueIndex(listOf(PackPrice(5, 480_000_000), PackPrice(15, 1_150_000_000), PackPrice(40, 2_650_000_000))))
        assertNull(bestValueIndex(listOf(PackPrice(5, 480_000_000))))
        assertNull(bestValueIndex(listOf(PackPrice(5, 500_000_000), PackPrice(10, 1_000_000_000)))) // equal
        assertNull(bestValueIndex(listOf(PackPrice(10, 1_000_000_000), PackPrice(20, 1_960_000_000)))) // 2% only
        assertNull(bestValueIndex(emptyList()))
    }

    @Test fun aFreePackIsNoBestValue() {
        assertNull(bestValueIndex(listOf(PackPrice(5, 0), PackPrice(15, 1_150_000_000))))
        assertNull(bestValueIndex(listOf(PackPrice(5, 480_000_000), PackPrice(15, -1))))
        assertNull(bestValueIndex(listOf(PackPrice(0, 480_000_000), PackPrice(15, 1_150_000_000))))
    }

    @Test fun ratePerCredit() {
        assertEquals("₹96 a credit", rateText(480_000_000, 5, "INR", Locale("en", "IN")))
        assertEquals("₹77 a credit", rateText(1_150_000_000, 15, "INR", Locale("en", "IN")))
        assertEquals("$1.00 a credit", rateText(4_990_000, 5, "USD", Locale.US))
    }

    @Test fun noRateWithoutAPriceOrACurrency() {
        assertNull(rateText(480_000_000, 5, "", Locale.US))
        assertNull(rateText(480_000_000, 5, "ZZZ", Locale.US))
        assertNull(rateText(0, 5, "INR", Locale("en", "IN")))
        assertNull(rateText(480_000_000, 0, "INR", Locale("en", "IN")))
    }

    @Test fun wholeUnitsOnceItRoundsToTen() {
        assertEquals("₹10 a credit", rateText(49_980_000, 5, "INR", Locale("en", "IN"))) // 9.996
        assertEquals("₹9.99 a credit", rateText(49_950_000, 5, "INR", Locale("en", "IN")))
    }

    @Test fun digitsAreLatin() {
        val text = rateText(4_990_000, 5, "USD", Locale.forLanguageTag("ar-EG"))!!
        assertFalse(text, text.any { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' })
    }
}
