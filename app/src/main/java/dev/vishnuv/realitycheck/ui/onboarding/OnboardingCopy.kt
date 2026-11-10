package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.util.str
import androidx.annotation.DrawableRes
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef

// The words and choices of Welcome and Pick, kept apart from the screens so a test can read them.

/** Under Welcome's title. */
fun welcomeLine(limit: Int): String = str(R.string.onboarding_copy_each_reel_you_scroll_throws, limit)

/** Under the picked victim's name on Pick. The baby gets very sick at the limit; the others die. */
fun pickLine(limit: Int, choice: SceneChoice? = null): String =
    if (choice == SceneChoice.BABY) str(R.string.onboarding_copy_bites_a_day_makes_it, limit)
    else str(R.string.onboarding_copy_it_survives_a_day_you, limit)

/**
 * What Welcome says about the scene on its stage. The baby is bitten by mosquitoes and gets very sick, so it
 * has its own words and a mosquito on the pill ([bites]); every other scene is thrown at and dies.
 */
data class WelcomeCopy(val title: String, val line: String, val pill: String, val button: String, val bites: Boolean)

fun welcomeCopy(ref: SceneRef, limit: Int): WelcomeCopy =
    if (ref == SceneChoice.BABY.ref) {
        WelcomeCopy(str(R.string.onboarding_copy_meet_your_baby), str(R.string.onboarding_copy_each_reel_you_scroll_sends, limit), str(R.string.onboarding_copy_send_a_mosquito), str(R.string.pick_next), bites = true)
    } else {
        WelcomeCopy(str(R.string.onboarding_copy_meet_your_pet), welcomeLine(limit), str(R.string.onboarding_copy_tap_to_throw), str(R.string.onboarding_copy_pick_your_pet), bites = false)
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

/** The picture on a tile: the pet standing up, or the car whole. Only [PICK_CHOICES] have tiles. */
@DrawableRes
fun tileArt(choice: SceneChoice): Int = when (choice) {
    SceneChoice.BABY -> R.drawable.scene_baby_tile
    SceneChoice.CAT -> R.drawable.behaviour_cat_1
    SceneChoice.DOG -> R.drawable.behaviour_dog_1
    SceneChoice.BUNNY -> R.drawable.behaviour_bunny_1
    SceneChoice.PANDA -> R.drawable.behaviour_panda_1
    SceneChoice.CAR -> R.drawable.scene_car_intact
    else -> R.drawable.behaviour_cat_1
}
