package dev.vishnuv.realitycheck.ui.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneKitLineTest {
    @Test fun askCarriesTheWordsStyleAndFrames() {
        assertEquals(
            "make a DoomPet scene: my red car, people throw stones at it. Cartoon look, 14 frames",
            kitAsk("my red car, people throw stones at it", KitStyle.CARTOON.look(), 14),
        )
        assertEquals("make a DoomPet scene: a cat. Realistic look, 20 frames", kitAsk("a cat", KitStyle.PHOTO.look(), 20))
        assertEquals("make a DoomPet scene: a cat. 3D clay look, 10 frames", kitAsk("a cat.", KitStyle.CLAY.look(), 10))
    }

    @Test fun noneLeavesTheLookToTheKit() {
        assertEquals("make a DoomPet scene: a cat. 20 frames", kitAsk("a cat", YourAiLook.NONE, 20))
    }

    @Test fun blankWordsLeaveTheIdeaToTheAi() {
        assertEquals("make a DoomPet scene. Pixel art look, 14 frames", kitAsk("  \n ", KitStyle.PIXEL.look(), 14))
    }

    @Test fun shellCharactersAndBreaksNeverReachTheLine() {
        val ask = kitAsk("say \"hi\" \$HOME `x` \\ ! \n  now", KitStyle.CARTOON.look(), 14)
        assertEquals("make a DoomPet scene: say hi HOME x now. Cartoon look, 14 frames", ask)
        for (bad in listOf("\"", "`", "$", "\\", "!", "\n")) assertFalse(bad, ask.contains(bad))
    }

    @Test fun onlyLettersDigitsAndPlainPunctuationReachTheLine() {
        val ask = kitAsk("a cat \u201Chi\u201D \u2018x\u2019 %PATH% ; | & < > ^ (y) {z} #1, it's ok-ish.", KitStyle.CARTOON.look(), 14)
        assertEquals("make a DoomPet scene: a cat hi x PATH y z 1, it's ok-ish. Cartoon look, 14 frames", ask)
        assertEquals("make a DoomPet scene: मेरी बिल्ली. Cartoon look, 14 frames", kitAsk("मेरी बिल्ली", KitStyle.CARTOON.look(), 14))
    }

    @Test fun longWordsAreCapped() {
        val ask = kitAsk("ab".repeat(1000), KitStyle.CARTOON.look(), 14)
        assertEquals("make a DoomPet scene: ${"ab".repeat(MAX_KIT_WORDS / 2)}. Cartoon look, 14 frames", ask)
    }

    @Test fun tooFewWordsAskForNoIdea() {
        assertEquals("make a DoomPet scene. Cartoon look, 14 frames", kitAsk("a", KitStyle.CARTOON.look(), 14))
    }

    @Test fun fullLineInstallsThenAsks() {
        val ask = kitAsk("a cat", KitStyle.CARTOON.look(), 14)
        assertEquals(
            "claude plugin marketplace add Vishnuv2311/doompet-scene-kit && claude plugin install doompet@doompet-scene-kit && claude \"$ask\"",
            kitLine(KitTool.CLAUDE, ask, short = false),
        )
        assertEquals(
            "codex plugin marketplace add Vishnuv2311/doompet-scene-kit && codex plugin add doompet@doompet-scene-kit && codex \"$ask\"",
            kitLine(KitTool.CODEX, ask, short = false),
        )
    }

    @Test fun shortLineOnlyAsks() {
        assertEquals("codex \"make a DoomPet scene: a cat. Cartoon look, 14 frames\"", kitLine(KitTool.CODEX, kitAsk("a cat", KitStyle.CARTOON.look(), 14), short = true))
    }

    @Test fun messageNamesTheToolAndTheWayBack() {
        val line = kitLine(KitTool.CODEX, kitAsk("a cat", KitStyle.CARTOON.look(), 14), short = false)
        val text = kitMessage(KitTool.CODEX, line)
        assertTrue(text.contains(line))
        assertTrue(text.contains("It needs Codex and Python."))
        assertTrue(text.endsWith("open DoomPet: Scenes, Import a scene."))
    }
}
