package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class PetPoseTest {
    @Test fun `health poses run idle_0 to idle_4 before the limit`() {
        assertEquals("idle_0", petPose(count = 0, limit = 10, incoming = false))
        assertEquals("idle_2", petPose(count = 5, limit = 10, incoming = false))
        assertEquals("idle_4", petPose(count = 9, limit = 10, incoming = false))
    }

    @Test fun `the pet is dead from the limit on, whatever is incoming`() {
        assertEquals("dead", petPose(count = 10, limit = 10, incoming = false))
        assertEquals("dead", petPose(count = 30, limit = 10, incoming = true))
    }

    @Test fun `an upright pet panics while a shot is incoming`() {
        assertEquals("afraid", petPose(count = 0, limit = 10, incoming = true))
        assertEquals("afraid", petPose(count = 5, limit = 10, incoming = true))
    }

    @Test fun `a pet already lying hurt stays down when a shot is incoming`() {
        assertEquals("idle_3", petPose(count = 7, limit = 10, incoming = true))
    }
}

class ArcAngleTest {
    @Test fun `a flat throw points along its direction at the top of the arc`() {
        val arc = Arc(fromX = 200f, fromY = 0f, toX = 0f, toY = 0f, apex = 50f)
        assertEquals(180f, arc.angle(0.5f), 0.01f)
    }

    @Test fun `it climbs at launch and falls on landing`() {
        val arc = Arc(fromX = 0f, fromY = 0f, toX = 200f, toY = 0f, apex = 50f)
        // y grows downward on screen: climbing is a negative angle
        assertEquals(-45f, arc.angle(0f), 0.01f)
        assertEquals(45f, arc.angle(1f), 0.01f)
    }
}
