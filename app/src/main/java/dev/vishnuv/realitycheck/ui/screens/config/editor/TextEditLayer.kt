package dev.vishnuv.realitycheck.ui.screens.config.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val pillShape = RoundedCornerShape(12.dp)

fun TextOverlay.textStyle(): TextStyle = TextStyle(
    color = textColor,
    fontFamily = font.family,
    fontWeight = font.weight,
    fontStyle = font.style,
    fontSize = fontSizeSp.sp,
    textAlign = align,
    // Light shadow keeps plain text readable on busy images
    shadow = if (background == TextBackgroundStyle.NONE) {
        Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 6f)
    } else null
)

fun Modifier.textPill(overlay: TextOverlay): Modifier =
    background(overlay.pillColor, pillShape).padding(horizontal = 12.dp, vertical = 6.dp)

/** Text as it appears on the canvas and in the saved image. */
@Composable
fun OverlayText(overlay: TextOverlay, modifier: Modifier = Modifier) {
    Text(
        text = overlay.text,
        style = overlay.textStyle(),
        modifier = modifier.textPill(overlay)
    )
}

/**
 * Full-screen keyboard editor shown over the canvas, modelled on WhatsApp:
 * "Done" top-left, alignment and background toggles, vertical color slider on the
 * right edge and font chips above the keyboard. Tapping outside the text also finishes.
 */
@Composable
fun TextEditLayer(
    overlay: TextOverlay,
    onChange: (TextOverlay.() -> TextOverlay) -> Unit,
    onDone: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    var fieldValue by rememberSaveable(overlay.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(overlay.text, TextRange(overlay.text.length)))
    }
    LaunchedEffect(overlay.id) { focusRequester.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures { onDone() } }
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Done",
                color = Color.White,
                style = TextStyle(fontSize = 16.sp),
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
            Spacer(Modifier.weight(1f))
            CircleIconButton(
                onClick = {
                    onChange {
                        copy(
                            align = when (align) {
                                TextAlign.Center -> TextAlign.Left
                                TextAlign.Left -> TextAlign.Right
                                else -> TextAlign.Center
                            }
                        )
                    }
                },
                contentDescription = "Text alignment"
            ) {
                Icon(
                    imageVector = when (overlay.align) {
                        TextAlign.Left -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                        TextAlign.Right -> Icons.AutoMirrored.Rounded.FormatAlignRight
                        else -> Icons.Rounded.FormatAlignCenter
                    },
                    contentDescription = null,
                    tint = Color.White
                )
            }
            Spacer(Modifier.width(12.dp))
            CircleIconButton(
                onClick = {
                    onChange {
                        copy(background = TextBackgroundStyle.entries[(background.ordinal + 1) % TextBackgroundStyle.entries.size])
                    }
                },
                contentDescription = "Text background"
            ) {
                TextBackgroundIcon(overlay.background)
            }
            // Leaves room for the color slider below the toggles
            Spacer(Modifier.width(40.dp))
        }

        BasicTextField(
            value = fieldValue,
            onValueChange = {
                fieldValue = it
                onChange { copy(text = it.text) }
            },
            textStyle = overlay.textStyle(),
            cursorBrush = SolidColor(if (overlay.background == TextBackgroundStyle.NONE) Color.White else overlay.textColor),
            modifier = Modifier
                .align(
                    when (overlay.align) {
                        TextAlign.Left -> Alignment.CenterStart
                        TextAlign.Right -> Alignment.CenterEnd
                        else -> Alignment.Center
                    }
                )
                .padding(start = 24.dp, end = 56.dp)
                // Empty field spans the width so the hint follows the alignment; typed text wraps in its pill
                .then(if (fieldValue.text.isEmpty()) Modifier.fillMaxWidth() else Modifier.widthIn(min = 2.dp))
                .focusRequester(focusRequester),
            decorationBox = { innerTextField ->
                if (fieldValue.text.isEmpty()) {
                    Box {
                        Text(
                            text = "Add text",
                            style = overlay.textStyle().copy(color = Color.White.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        )
                        innerTextField()
                    }
                } else {
                    Box(Modifier.textPill(overlay)) {
                        innerTextField()
                    }
                }
            }
        )

        VerticalColorSlider(
            color = overlay.color,
            onColorChange = { color -> onChange { copy(color = color) } },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 80.dp, end = 8.dp)
        )

        LazyRow(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(TextFont.entries) { font ->
                val selected = font == overlay.font
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(if (selected) Color.White else Color.Black.copy(alpha = 0.5f), CircleShape)
                        .clickable { onChange { copy(font = font) } },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        color = if (selected) Color.Black else Color.White,
                        fontFamily = font.family,
                        fontWeight = font.weight,
                        fontStyle = font.style,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
fun CircleIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .background(Color.Black.copy(alpha = 0.4f), CircleShape)
            .clickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// Small "A" tile previewing the current background style
@Composable
private fun TextBackgroundIcon(style: TextBackgroundStyle) {
    val tileModifier = when (style) {
        TextBackgroundStyle.NONE -> Modifier.border(1.5.dp, Color.White, RoundedCornerShape(5.dp))
        TextBackgroundStyle.SOLID -> Modifier.background(Color.White, RoundedCornerShape(5.dp))
        TextBackgroundStyle.TRANSLUCENT -> Modifier.background(Color.White.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
    }
    Box(modifier = Modifier.size(22.dp).then(tileModifier), contentAlignment = Alignment.Center) {
        Text(
            text = "A",
            color = if (style == TextBackgroundStyle.SOLID) Color.Black else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private val sliderColors = listOf(
    Color.White, Color.Black, Color(0xFFFF1744), Color(0xFFFF9100), Color(0xFFFFEA00),
    Color(0xFF00E676), Color(0xFF00E5FF), Color(0xFF2979FF), Color(0xFF651FFF),
    Color(0xFFD500F9), Color(0xFFFF4081)
)

private fun colorAt(fraction: Float): Color {
    val position = fraction.coerceIn(0f, 1f) * (sliderColors.size - 1)
    val index = position.toInt().coerceAtMost(sliderColors.size - 2)
    return lerp(sliderColors[index], sliderColors[index + 1], position - index)
}

/** Drag or tap along the rainbow bar to pick a color; the bubble shows the current pick. */
@Composable
fun VerticalColorSlider(
    color: Color,
    onColorChange: (Color) -> Unit,
    modifier: Modifier = Modifier
) {
    val barHeight = 260.dp
    var fraction by remember {
        val index = sliderColors.indexOf(color)
        mutableFloatStateOf(if (index >= 0) index / (sliderColors.size - 1f) else 0f)
    }
    var dragging by remember { mutableStateOf(false) }
    val barHeightPx = with(LocalDensity.current) { barHeight.toPx() }

    fun pick(y: Float) {
        fraction = (y / barHeightPx).coerceIn(0f, 1f)
        onColorChange(colorAt(fraction))
    }

    Box(
        modifier = modifier
            .width(36.dp)
            .height(barHeight)
            .pointerInput(Unit) { detectTapGestures { pick(it.y) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragging = true; pick(it.y) },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, _ -> pick(change.position.y) }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barWidth = 8.dp.toPx()
            drawRoundRect(
                brush = Brush.verticalGradient(sliderColors),
                topLeft = Offset((size.width - barWidth) / 2f, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
        val thumbSize = if (dragging) 36.dp else 22.dp
        val thumbY = with(LocalDensity.current) { (fraction * barHeightPx).roundToInt() - (thumbSize / 2).roundToPx() }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(if (dragging) -48.dp.roundToPx() else 0, thumbY) }
                .size(thumbSize)
                .background(color, CircleShape)
                .border(2.dp, Color.White, CircleShape)
        )
    }
}
