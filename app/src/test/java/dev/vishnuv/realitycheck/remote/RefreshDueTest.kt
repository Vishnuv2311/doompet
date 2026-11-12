package dev.vishnuv.realitycheck.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshDueTest {
    private val now = 10L * MIN_REFRESH_MS

    @Test fun `the first refresh is due`() {
        assertTrue(refreshDue(now, lastRead = 0, lastTry = 0, force = false))
    }

    @Test fun `a full read waits the long spacing`() {
        assertFalse(refreshDue(now, lastRead = now - MIN_REFRESH_MS + 1, lastTry = now - MIN_REFRESH_MS + 1, force = false))
        assertTrue(refreshDue(now, lastRead = now - MIN_REFRESH_MS, lastTry = now - MIN_REFRESH_MS, force = false))
    }

    @Test fun `a failed try is retried after a few minutes, not hours`() {
        val readLongAgo = now - 2 * MIN_REFRESH_MS
        assertFalse(refreshDue(now, lastRead = readLongAgo, lastTry = now - RETRY_AFTER_MS + 1, force = false))
        assertTrue(refreshDue(now, lastRead = readLongAgo, lastTry = now - RETRY_AFTER_MS, force = false))
    }

    @Test fun `force skips both spacings`() {
        assertTrue(refreshDue(now, lastRead = now, lastTry = now, force = true))
    }
}
