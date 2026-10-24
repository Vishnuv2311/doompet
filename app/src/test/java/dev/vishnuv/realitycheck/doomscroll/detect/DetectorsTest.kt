package dev.vishnuv.realitycheck.doomscroll.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorsTest {

    @Test
    fun `forPackage returns null for unknown`() {
        assertNull(Detectors.forPackage("com.whatsapp"))
    }

    @Test
    fun `youtube is not experimental`() {
        assertFalse("com.google.android.youtube" in Detectors.EXPERIMENTAL)
    }

    @Test
    fun `instagram is not experimental`() {
        assertFalse("com.instagram.android" in Detectors.EXPERIMENTAL)
    }

    @Test
    fun `EXPERIMENTAL size is 3`() {
        assertEquals(3, Detectors.EXPERIMENTAL.size)
    }

    @Test
    fun `every supported package has a detector`() {
        assertEquals(5, Detectors.SUPPORTED.count { Detectors.forPackage(it) != null })
    }
}
