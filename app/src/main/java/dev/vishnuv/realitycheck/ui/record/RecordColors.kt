package dev.vishnuv.realitycheck.ui.record

import androidx.compose.ui.graphics.Color
import dev.vishnuv.realitycheck.ui.theme.RcColors

// The colours only the record uses, from the mockup's --c-day, --c-day-dead and --c-bar-past
object RecordColors {
    // A day the pet is alive (or the day is still going)
    fun day(c: RcColors): Color = if (c.isDark) Color(0xFF33231A) else Color(0xFFE1E2E7)

    // A day the pet died: cold in both themes
    fun dayDead(c: RcColors): Color = if (c.isDark) Color(0xFF1F2A39) else Color(0xFFC4CFDC)

    // A day DoomPet wasn't watching: flat grey, its face greyed on top
    fun dayAway(c: RcColors): Color = if (c.isDark) Color(0xFF2E2926) else Color(0xFFE9E9ED)

    // Past days' bars are faint on purpose; today's bar is the chosen colour
    fun barPast(c: RcColors): Color = if (c.isDark) Color(0xFF3A332E) else Color(0xFFDCDCE0)

    // A day's count pill: nearly opaque, so the number reads over any part of the art
    fun pill(c: RcColors): Color = if (c.isDark) Color(0xD10F0D0C) else Color(0xE6FFFFFF)

    // The number on a red pill: dark's danger red is light, so it takes dark text
    fun onOver(c: RcColors): Color = if (c.isDark) Color(0xFF160C04) else Color.White

    // The day of the month in a tile's corner
    fun date(c: RcColors): Color = c.textPrimary.copy(alpha = 0.7f)
}
