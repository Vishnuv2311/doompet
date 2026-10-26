package dev.vishnuv.realitycheck.doomscroll

import androidx.annotation.RawRes
import dev.vishnuv.realitycheck.R

// Lottie files come from tools/animals/generate_lottie.py and share the AnimalMarkers contract
enum class Animal(val displayName: String, @RawRes val lottieRes: Int) {
    CAT("Cat", R.raw.animal_cat),
    DOG("Dog", R.raw.animal_dog),
    BUNNY("Bunny", R.raw.animal_bunny),
    PANDA("Panda", R.raw.animal_panda),
}

object AnimalMarkers {
    fun idle(stage: Int) = "idle_$stage"
    const val HIT = "hit"
    const val DEATH = "death"
    const val DEAD = "dead"
    // Panicked face (wide eyes, gasp, ears back) while an arrow is on its way
    const val AFRAID = "afraid"
    // The afraid art sits up like idle_0..idle_2; from idle_3 the pet lies hurt, and springing up to
    // panic would look like it recovered for every shot, so a weak pet stays down and only cowers
    const val LAST_UPRIGHT_STAGE = 2

    fun pose(state: AnimalState, incoming: Boolean): String = when {
        state.dead -> DEAD
        incoming && state.stage <= LAST_UPRIGHT_STAGE -> AFRAID
        else -> idle(state.stage)
    }
}
