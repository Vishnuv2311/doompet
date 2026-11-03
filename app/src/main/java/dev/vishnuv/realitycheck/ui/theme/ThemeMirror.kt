package dev.vishnuv.realitycheck.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.toArgb
import dev.vishnuv.realitycheck.data.ThemeMode

/** Whether this mode shows the dark palette, given the phone's setting. */
fun ThemeMode.darkFor(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** The window's colour before Compose draws, so a forced theme never flashes the phone's. */
fun windowBackground(dark: Boolean): Int =
    (if (dark) DarkRcColors else LightRcColors).background.toArgb()

fun systemDark(config: Configuration): Boolean =
    config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/**
 * A copy of the stored theme mode that can be read without blocking, for the first frame.
 * DataStore stays the source of truth.
 */
object ThemeMirror {
    private const val FILE = "theme_mirror"
    private const val KEY = "theme_mode"

    fun read(context: Context): ThemeMode =
        ThemeMode.decode(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))

    fun write(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
    }
}
