package dev.vishnuv.realitycheck.cloud

import java.util.Locale
import org.junit.Assert.assertEquals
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

    @Test fun ratePerCredit() {
        assertEquals("₹96 a credit", rateText(480_000_000, 5, "INR", Locale("en", "IN")))
        assertEquals("₹77 a credit", rateText(1_150_000_000, 15, "INR", Locale("en", "IN")))
        assertEquals("$1.00 a credit", rateText(4_990_000, 5, "USD", Locale.US))
    }
}
