package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ClientIdsTest {
    private var next = 0
    private val ids = ClientIds { "id${next++}" }

    // The call may have reached the server, so a retry must find the job it started instead of paying again
    @Test fun `the same request gets the same id until it succeeds`() {
        assertEquals(ids.idFor("make 10"), ids.idFor("make 10"))
    }

    @Test fun `a different request gets a new id`() {
        assertNotEquals(ids.idFor("make 10"), ids.idFor("make 20"))
    }

    @Test fun `after success the same request is a new job`() {
        val first = ids.idFor("make 10")
        ids.succeeded()
        assertNotEquals(first, ids.idFor("make 10"))
    }
}
