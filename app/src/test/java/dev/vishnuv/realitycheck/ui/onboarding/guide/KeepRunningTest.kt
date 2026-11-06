package dev.vishnuv.realitycheck.ui.onboarding.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepRunningTest {
    @Test fun `makers are told apart by their manufacturer name`() {
        assertEquals(Brand.COLOROS, brandOf("OPPO"))
        assertEquals(Brand.COLOROS, brandOf("realme"))
        assertEquals(Brand.COLOROS, brandOf("OnePlus"))
        assertEquals(Brand.VIVO, brandOf("vivo"))
        assertEquals(Brand.VIVO, brandOf("iQOO"))
        assertEquals(Brand.XIAOMI, brandOf("POCO"))
        assertEquals(Brand.GENERIC, brandOf("Google"))
    }

    @Test fun `phones that stop apps get autostart or sleeping-app steps, and the lock in Recents`() {
        for (brand in listOf(Brand.XIAOMI, Brand.COLOROS, Brand.VIVO, Brand.SAMSUNG)) {
            val steps = keepRunningSteps(brand)
            assertTrue(brand.name, steps.any { it.target == KeepTarget.AUTOSTART || it.target == KeepTarget.SAMSUNG_BATTERY })
            assertTrue(brand.name, steps.any { it.target == KeepTarget.APP_INFO })
            assertEquals(brand.name, KeepTarget.NONE, steps.last().target)
            assertTrue(brand.name, stopsServices(brand))
        }
    }

    @Test fun `other phones only need battery without restrictions`() {
        assertEquals(listOf(KeepTarget.APP_INFO), keepRunningSteps(Brand.GENERIC).map { it.target })
        assertFalse(stopsServices(Brand.GENERIC))
    }

    @Test fun `every step that opens a maker's page has one to try`() {
        for (brand in Brand.entries) {
            val opensOwn = keepRunningSteps(brand).any { it.target == KeepTarget.AUTOSTART || it.target == KeepTarget.SAMSUNG_BATTERY }
            assertEquals(brand.name, opensOwn, autostartPages(brand).isNotEmpty())
        }
    }

    @Test fun `the new makers use the stock accessibility steps`() {
        assertEquals(guideSteps(GuideKind.ACCESSIBILITY, Brand.GENERIC), guideSteps(GuideKind.ACCESSIBILITY, Brand.COLOROS))
        assertEquals(guideSteps(GuideKind.ACCESSIBILITY, Brand.GENERIC), guideSteps(GuideKind.ACCESSIBILITY, Brand.VIVO))
    }
}
