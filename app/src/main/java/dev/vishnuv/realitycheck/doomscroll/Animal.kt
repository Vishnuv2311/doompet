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
}
