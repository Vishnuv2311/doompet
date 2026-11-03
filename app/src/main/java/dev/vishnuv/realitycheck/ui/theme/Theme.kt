package dev.vishnuv.realitycheck.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.vishnuv.realitycheck.data.ThemeMode

// Material components that are still used (dialogs, text fields, pickers) read these,
// so they are mapped onto the monochrome palette instead of Material's tonal colors
private fun materialScheme(c: RcColors) = if (c.isDark) {
    darkColorScheme(
        primary = c.ink, onPrimary = c.onInk,
        primaryContainer = c.cardRaised, onPrimaryContainer = c.textPrimary,
        secondary = c.textSecondary, onSecondary = c.background,
        secondaryContainer = c.card, onSecondaryContainer = c.textPrimary,
        tertiary = c.textSecondary, onTertiary = c.background,
        background = c.background, onBackground = c.textPrimary,
        surface = c.background, onSurface = c.textPrimary,
        surfaceVariant = c.card, onSurfaceVariant = c.textSecondary,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.card,
        surfaceContainer = c.card, surfaceContainerHigh = c.card, surfaceContainerHighest = c.cardRaised,
        outline = c.border, outlineVariant = c.border,
        error = c.danger,
    )
} else {
    lightColorScheme(
        primary = c.ink, onPrimary = c.onInk,
        primaryContainer = c.card, onPrimaryContainer = c.textPrimary,
        secondary = c.textSecondary, onSecondary = c.background,
        secondaryContainer = c.card, onSecondaryContainer = c.textPrimary,
        tertiary = c.textSecondary, onTertiary = c.background,
        background = c.background, onBackground = c.textPrimary,
        surface = c.background, onSurface = c.textPrimary,
        surfaceVariant = c.card, onSurfaceVariant = c.textSecondary,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.background,
        surfaceContainer = c.background, surfaceContainerHigh = c.background, surfaceContainerHighest = c.card,
        outline = c.border, outlineVariant = c.border,
        error = c.danger,
    )
}

private val RcShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DoomPetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkRcColors else LightRcColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val context = view.context
            if (context is Activity) {
                val controller = WindowCompat.getInsetsController(context.window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalRcColors provides colors) {
        MaterialTheme(
            colorScheme = materialScheme(colors),
            typography = Typography,
            shapes = RcShapes,
            content = content
        )
    }
}

object RcTheme {
    val colors: RcColors
        @Composable @ReadOnlyComposable get() = LocalRcColors.current
}

/** Whether this mode shows the dark palette now; SYSTEM follows the phone. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
