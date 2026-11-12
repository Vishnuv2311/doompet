package dev.vishnuv.realitycheck.ui.share

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import androidx.compose.ui.graphics.Color
import dev.vishnuv.realitycheck.data.AppCount
import dev.vishnuv.realitycheck.ui.home.Ending
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.ui.home.obituary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

const val OBITUARY_PREFIX = "doompet-obituary-"

// What the shared picture says. Null while the pet is alive: there's nothing to share. The heading is
// "Obituary" only for a pet that dies; one that ends hurt or very sick gets "The damage".
data class ObituaryCard(
    val title: String,
    val line: String,
    val date: String,
    val count: Int,
    val heading: String = str(R.string.home_obituary),
)

fun obituaryCard(today: Today, perApp: List<AppCount>, date: LocalDate): ObituaryCard? {
    if (!today.dead) return null
    return ObituaryCard(today.title, obituary(perApp), obituaryDate(date), today.count, obituaryHeading(today.ending))
}

fun obituaryHeading(ending: Ending): String = str(if (ending == Ending.DIES) R.string.home_obituary else R.string.home_the_damage)

// The share sheet's title and the failure line follow the same split
fun obituaryShareTitle(ending: Ending): String =
    str(if (ending == Ending.DIES) R.string.share_obituary_button_share_the_obituary else R.string.share_obituary_button_share_the_damage)

fun obituaryFailed(ending: Ending): String = str(if (ending == Ending.DIES) R.string.toast_obituary_failed else R.string.toast_damage_failed)

private val dateFormat = DateTimeFormatter.ofPattern(str(R.string.record_eee_d_mmm), Locale.ENGLISH)

// "Tue 3 Nov". The card is English whatever the phone's language, like the app's other copy.
fun obituaryDate(date: LocalDate): String = dateFormat.format(date)

// The name carries only the date
fun obituaryFileName(date: LocalDate): String = "$OBITUARY_PREFIX$date.png"

// The card has one fixed look in both themes. Sizes are pixels of the 1080 x 1350 picture.
object CardSpec {
    const val width = 1080f
    const val height = 1350f

    // Shown in the footer, so someone who sees the picture can find the app. The site's button opens the store.
    const val site = "doompet.app"

    val edge = Color(0xFF0E0E0F)

    // The cold light's centre. Its luminance (about 0.21) sits inside the band where cream fur and dark outlines both clear 3:1.
    val pool = Color(0xFF788090)
    val text = Color(0xFFF2F2F3)
    val textDim = Color(0xFF8E8E93)

    const val pad = 72f
    const val headerTop = 72f

    const val petSize = 640f
    const val petTop = 170f

    // Centred like the home's dead stage
    const val lightCentreY = petTop + petSize / 2 + 0.18f * petSize
    const val lightRadius = 400f

    const val titleTop = 860f
    const val titleLineHeight = 76f

    // The highest the line can start (a one-line title); the painter puts it under the title's real height
    const val lineTop = titleTop + titleLineHeight + 28f
    const val footerTop = 1230f
}
