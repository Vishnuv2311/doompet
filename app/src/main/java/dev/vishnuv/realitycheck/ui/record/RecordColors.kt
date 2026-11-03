package dev.vishnuv.realitycheck.ui.record

import androidx.compose.ui.graphics.Color
import dev.vishnuv.realitycheck.ui.theme.RcColors

// The colours only the record uses, from the mockup's --c-day, --c-day-dead and --c-bar-past
object RecordColors {
    // A day the pet is alive (or the day is still going)
    fun day(c: RcColors): Color = if (c.isDark) Color(0xFF2B221B) else Color(0xFFE1E2E7)

    // A day the pet died: cold in both themes
    fun dayDead(c: RcColors): Color = if (c.isDark) Color(0xFF1A2330) else Color(0xFFC4CFDC)

    // A day DoomPet wasn't watching: flat grey, its face greyed on top
    fun dayAway(c: RcColors): Color = if (c.isDark) Color(0xFF26262A) else Color(0xFFE9E9ED)

    // Past days' bars are faint on purpose; today's bar is ink
    fun barPast(c: RcColors): Color = if (c.isDark) Color(0xFF3A3A3D) else Color(0xFFDCDCE0)
}
