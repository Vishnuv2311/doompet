package dev.vishnuv.realitycheck.ui.onboarding

import androidx.annotation.DrawableRes
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.SceneChoice

// The words and choices of Welcome and Pick, kept apart from the screens so a test can read them.

/** Under Welcome's title. */
fun welcomeLine(limit: Int): String = "Each reel you scroll throws one of these. It survives $limit a day."

/** Under the picked victim's name on Pick. */
fun pickLine(limit: Int): String = "It survives $limit a day. You can swap it later in Scenes."

/** The victims Pick offers, in the order of its row of tiles. */
val PICK_CHOICES: List<SceneChoice> = listOf(
    SceneChoice.CAT,
    SceneChoice.DOG,
    SceneChoice.BUNNY,
    SceneChoice.PANDA,
    SceneChoice.CAR,
)

/** The picture on a tile: the pet standing up, or the car whole. */
@DrawableRes
fun tileArt(choice: SceneChoice): Int = when (choice) {
    SceneChoice.CAT -> R.drawable.behaviour_cat_1
    SceneChoice.DOG -> R.drawable.behaviour_dog_1
    SceneChoice.BUNNY -> R.drawable.behaviour_bunny_1
    SceneChoice.PANDA -> R.drawable.behaviour_panda_1
    SceneChoice.CAR -> R.drawable.scene_car_intact
}
