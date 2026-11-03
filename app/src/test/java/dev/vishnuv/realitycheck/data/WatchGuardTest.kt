package dev.vishnuv.realitycheck.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchGuardTest {
    @Test fun writesOncePerDay() {
        val guard = WatchGuard()
        assertTrue(guard.shouldWrite(20000))
        assertFalse(guard.shouldWrite(20000))
        assertTrue(guard.shouldWrite(20001))
        assertFalse(guard.shouldWrite(20001))
    }

    @Test fun aFailedWriteIsTriedAgain() {
        val guard = WatchGuard()
        assertTrue(guard.shouldWrite(20000))
        guard.forget()
        assertTrue(guard.shouldWrite(20000))
    }
}
