package dev.vishnuv.realitycheck.ui.share

import androidx.compose.ui.graphics.Color
import dev.vishnuv.realitycheck.data.AppCount
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.ui.home.spotColorAt
import dev.vishnuv.realitycheck.ui.home.spotlight
import dev.vishnuv.realitycheck.ui.theme.contrast
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val apps = listOf(AppCount("com.instagram.android", 23), AppCount("com.google.android.youtube", 11))
private val day = LocalDate.of(2026, 11, 3)

class ObituaryCardTest {
    @Test fun deadCard() = assertEquals(
        ObituaryCard("Cat didn't make it.", "34 reels. 23 on Instagram, 11 on YouTube.", "Tue 3 Nov", 34),
        obituaryCard(Today(34, 30, "Cat", true), apps, day),
    )

    @Test fun aliveHasNoCard() = assertNull(obituaryCard(Today(18, 30, "Cat", true), apps, day))

    @Test fun cardIgnoresPhoneLocale() {
        val was = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("Tue 3 Nov", obituaryDate(day))
            assertEquals("34 reels. 23 on Instagram, 11 on YouTube.", obituaryCard(Today(34, 30, "Cat", true), apps, day)!!.line)
            assertEquals("doompet-obituary-2026-11-03.png", obituaryFileName(day))
        } finally {
            Locale.setDefault(was)
        }
    }

    @Test fun clearableKeepsOtherKinds() = assertEquals(
        listOf("doompet-obituary-2026-11-02.png"),
        clearable(
            listOf("Robot.doompet", "doompet-obituary-2026-11-02.png", "doompet-obituary-2026-11-03.png"),
            OBITUARY_PREFIX, ".png", keep = "doompet-obituary-2026-11-03.png",
        ),
    )

    @Test fun clearablePacks() = assertEquals(
        listOf("Robot.doompet"),
        clearable(listOf("Robot.doompet", "doompet-obituary-2026-11-03.png"), "", ".doompet", keep = null),
    )

    @Test fun cardTextReads() = listOf(CardSpec.text, CardSpec.textDim).forEach {
        assertTrue(contrast(it, CardSpec.edge) >= 4.5)
    }

    // A picture has no link to tap, so the card shows the address people type: the site, which leads to the store
    @Test fun cardNamesTheSite() = assertEquals("doompet.app", CardSpec.site)

    @Test fun petSeparatesOnTheCard() {
        assertTrue(contrast(Color(0xFFF3E6D6), CardSpec.pool) >= 3.0) // cream fur
        assertTrue(contrast(Color(0xFF2B211C), CardSpec.pool) >= 3.0) // dark outline, panda
    }

    // Each text block's top edge, at its distance from the light's centre, still reads on the light behind it
    @Test fun textReadsOverTheLight() {
        val stops = spotlight(CardSpec.pool, CardSpec.edge, dark = true)
        val cy = CardSpec.lightCentreY
        listOf(
            CardSpec.headerTop to CardSpec.textDim, CardSpec.titleTop to CardSpec.text,
            CardSpec.lineTop to CardSpec.text, CardSpec.footerTop to CardSpec.textDim,
            CardSpec.footerTop to CardSpec.text,
        ).forEach { (top, colour) ->
            val behind = spotColorAt(stops, abs(top - cy) / CardSpec.lightRadius)
            assertTrue("text at $top", contrast(colour, behind) >= 4.5)
        }
    }
}
