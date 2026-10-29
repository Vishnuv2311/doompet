package dev.vishnuv.realitycheck.scene.living

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {
    @Test fun `marks follow every reel up to 24`() {
        assertEquals(3, markCount(3, 10))
        assertEquals(10, markCount(10, 10))
        assertEquals(24, markCount(24, 24))
    }

    @Test fun `with a big limit marks spread over the whole day`() {
        assertEquals(24, markCount(30, 30))
        assertEquals(24, markCount(25, 25))
        assertEquals(12, markCount(250, 500))
        assertEquals(23, markCount(499, 500))
        assertEquals(24, markCount(500, 500))
    }

    @Test fun `marks never grow by more than one per reel`() {
        for (limit in listOf(25, 30, 49, 100, 500)) {
            val counts = (0..limit).map { markCount(it, limit) }
            counts.zipWithNext().forEach { (a, b) -> assertTrue(b - a in 0..1) }
            assertEquals(24, counts.last())
        }
    }

    @Test fun `past the limit nothing grows further`() {
        assertEquals(markCount(500, 500), markCount(900, 500))
        assertEquals(1f, damageFraction(40, 30))
    }

    @Test fun `a limit of zero or one does not divide by zero`() {
        assertEquals(1f, damageFraction(1, 0))
        assertTrue(atLimit(1, 1))
        assertEquals(1, markCount(1, 0))
    }

    @Test fun `the hurt move fades in around hurt_from`() {
        assertEquals(0f, hurtWeight(0.40f, 0.5f), 1e-4f)
        assertEquals(1f / 3, hurtWeight(0.5f, 0.5f), 1e-4f)
        assertEquals(1f, hurtWeight(0.6f, 0.5f), 1e-4f)
    }

    @Test fun `the hurt look shows from hurt_from until the final`() {
        assertFalse(showsHurtLook(4, 10, 0.5f))
        assertTrue(showsHurtLook(5, 10, 0.5f))
        assertFalse(showsHurtLook(10, 10, 0.5f))
    }
}
