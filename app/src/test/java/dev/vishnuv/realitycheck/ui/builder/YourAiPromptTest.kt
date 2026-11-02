package dev.vishnuv.realitycheck.ui.builder

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YourAiPromptTest {
    private val prompt = YourAiPrompt.prompt("THE REFERENCE TEXT", "my red car, stones", KitStyle.CLAY, 20)

    @Test fun `the prompt holds what the user asked for`() {
        assertTrue(prompt.contains("my red car, stones"))
        assertTrue(prompt.contains(KitStyle.CLAY.words))
        assertTrue(prompt.contains("20 frames"))
    }

    @Test fun `the prompt holds the whole format and how to send it`() {
        assertTrue(prompt.contains("THE REFERENCE TEXT"))
        assertTrue(prompt.contains("One image per reply"))
        assertTrue(prompt.contains("transparent", ignoreCase = true))
    }

    // docs/scene-format is the format's one definition, and the app carries a copy to put in the prompt
    @Test fun `the app's copy of the format is the real one`() {
        assertArrayEquals(File("../docs/scene-format/README.md").readBytes(), File("src/main/assets/scene-format.md").readBytes())
    }
}
