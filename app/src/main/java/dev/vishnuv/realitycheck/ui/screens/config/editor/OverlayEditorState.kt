package dev.vishnuv.realitycheck.ui.screens.config.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import java.util.UUID

data class TextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val color: Color = Color.White,
    val fontFamily: FontFamily = FontFamily.Default,
    val fontSizeSp: Float = 24f,
    val offset: Offset = Offset.Zero,
    val rotation: Float = 0f,
    val scale: Float = 1f
)

data class OverlayState(
    val backgroundColor: Color = Color.Black,
    val backgroundImageUri: String? = null,
    val textOverlays: List<TextOverlay> = emptyList(),
    val selectedTextId: String? = null
)
