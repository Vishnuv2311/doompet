package dev.vishnuv.realitycheck.ui.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptKitTest {
    private val car = KitInput(subject = "my red car", thrown = "stones")

    @Test fun `slots run start, in-betweens, final, thrown, mark`() {
        assertEquals(
            listOf(Slot.START, Slot.MIDDLE_1, Slot.MIDDLE_2, Slot.END, Slot.PROJECTILE, Slot.MARK),
            PromptKit.slots(car),
        )
        assertEquals(listOf(Slot.START, Slot.END, Slot.PROJECTILE, Slot.MARK), PromptKit.slots(car.copy(middles = 0)))
    }

    @Test fun `blink frames follow their stage, never the final one`() {
        val slots = PromptKit.slots(car.copy(middles = 1, blinks = true, life = LifeChoice.CREATURE))
        assertEquals(
            listOf(Slot.START, Slot.START_ALT, Slot.MIDDLE_1, Slot.MIDDLE_1_ALT, Slot.END, Slot.PROJECTILE, Slot.MARK),
            slots,
        )
    }

    @Test fun `a still scene gets no blink frames`() {
        assertFalse(PromptKit.slots(car.copy(blinks = true, life = LifeChoice.STILL)).any { it.parent != null })
    }

    @Test fun `prompt numbers one line per slot and says what is thrown`() {
        val input = car.copy(middles = 3, blinks = true, life = LifeChoice.CREATURE)
        val prompt = PromptKit.prompt(input)
        val numbered = prompt.lines().filter { Regex("^\\d+\\. ").containsMatchIn(it) }
        assertEquals(PromptKit.slots(input).size, numbered.size)
        assertTrue(numbered.first().startsWith("1. Start: my red car"))
        assertTrue(prompt.contains("eyes closed"))
        assertTrue(prompt.contains("stones get thrown"))
        assertTrue(prompt.contains("Transparent background"))
    }

    @Test fun `nose-first projectiles are drawn pointing up`() {
        assertTrue(PromptKit.prompt(car.copy(alongPath = true)).contains("pointing straight up"))
        assertFalse(PromptKit.prompt(car).contains("pointing straight up"))
    }

    @Test fun `the prompt is the same whichever AI makes the images`() {
        assertEquals(PromptKit.prompt(car), PromptKit.prompt(car.copy(ai = KitAi.GEMINI)))
    }

    @Test fun `kit needs a subject and what gets thrown`() {
        assertTrue(car.ready)
        assertFalse(car.copy(thrown = " ").ready)
    }
}
