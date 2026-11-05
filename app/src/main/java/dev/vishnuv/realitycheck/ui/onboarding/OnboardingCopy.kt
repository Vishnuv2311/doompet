package dev.vishnuv.realitycheck.ui.onboarding

import androidx.annotation.DrawableRes
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef

// The words and choices of Welcome and Pick, kept apart from the screens so a test can read them.

/** Under Welcome's title. */
fun welcomeLine(limit: Int): String = "Each reel you scroll throws one of these. It survives $limit a day."

/** Under the picked victim's name on Pick. The baby gets very sick at the limit; the others die. */
fun pickLine(limit: Int, choice: SceneChoice? = null): String =
    if (choice == SceneChoice.BABY) "$limit bites a day makes it very sick. You can swap it later in Scenes."
    else "It survives $limit a day. You can swap it later in Scenes."

/**
 * What Welcome says about the scene on its stage. The baby is bitten by mosquitoes and gets very sick, so it
 * has its own words and a mosquito on the pill ([bites]); every other scene is thrown at and dies.
 */
data class WelcomeCopy(val title: String, val line: String, val pill: String, val button: String, val bites: Boolean)

fun welcomeCopy(ref: SceneRef, limit: Int): WelcomeCopy =
    if (ref == SceneChoice.BABY.ref) {
        WelcomeCopy("Meet your baby.", "Each reel you scroll sends a mosquito. By $limit bites, it's very sick.", "Send a mosquito", "Next", bites = true)
    } else {
        WelcomeCopy("Meet your pet.", welcomeLine(limit), "Tap to throw", "Pick your pet", bites = false)
    }

/** The victims Pick offers, in the order of its row of tiles. */
val PICK_CHOICES: List<SceneChoice> = listOf(
    SceneChoice.BABY,
    SceneChoice.CAT,
    SceneChoice.DOG,
    SceneChoice.BUNNY,
    SceneChoice.PANDA,
    SceneChoice.CAR,
)

/** The picture on a tile: the pet standing up, or the car whole. */
@DrawableRes
fun tileArt(choice: SceneChoice): Int = when (choice) {
    SceneChoice.BABY -> R.drawable.scene_baby_tile
    SceneChoice.CAT -> R.drawable.behaviour_cat_1
    SceneChoice.DOG -> R.drawable.behaviour_dog_1
    SceneChoice.BUNNY -> R.drawable.behaviour_bunny_1
    SceneChoice.PANDA -> R.drawable.behaviour_panda_1
    SceneChoice.CAR -> R.drawable.scene_car_intact
}
