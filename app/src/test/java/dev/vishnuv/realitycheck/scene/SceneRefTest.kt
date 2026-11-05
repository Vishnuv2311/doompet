package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class SceneRefTest {
    @Test fun `built-in and pack refs round-trip`() {
        listOf(SceneRef.BuiltIn("CAT"), SceneRef.Installed("0f8fad5b-d9cb-469f-a165-70867728950e")).forEach {
            assertEquals(it, SceneRef.decode(it.encode()))
        }
    }

    @Test fun `a bare built-in name still decodes`() {
        assertEquals(SceneRef.BuiltIn("DOG"), SceneRef.decode("DOG"))
    }

    @Test fun `the default is the baby`() {
        assertEquals(SceneRef.BuiltIn("BABY"), SceneRef.DEFAULT)
    }

    @Test fun `missing or malformed values fall back to the default`() {
        assertEquals(SceneRef.DEFAULT, SceneRef.decode(null))
        assertEquals(SceneRef.DEFAULT, SceneRef.decode("pack:"))
        assertEquals(SceneRef.DEFAULT, SceneRef.decode("pack:../etc"))
    }

    @Test fun `lab scenes round-trip`() {
        assertEquals(SceneRef.Lab("pigeon"), SceneRef.decode("lab:pigeon"))
        assertEquals("lab:pigeon", SceneRef.Lab("pigeon").encode())
    }

    @Test fun `bad lab ids fall back to the default`() {
        listOf("lab:../x", "lab:", "lab:Pigeon").forEach { assertEquals(it, SceneRef.DEFAULT, SceneRef.decode(it)) }
    }
}
