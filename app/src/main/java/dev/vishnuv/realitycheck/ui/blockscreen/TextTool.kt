package dev.vishnuv.realitycheck.ui.blockscreen

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.MAX_CHARS
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.ui.theme.Manrope

/** The field's text size before the layer's own scale, which is held between 0.8 and 1.5 here (the mockup's). */
private val FIELD_BASE = 32.dp
private const val LINE_HEIGHT = 1.22f
private const val PILL_PAD_X = 0.3f
private const val PILL_PAD_Y = 0.12f
private const val PILL_CORNER = 0.25f
private const val TRANSLUCENT_ALPHA = 0.7f
private val INK = Color(0xFF1C1C1E)
private val CHIP = 40.dp

/** The family behind each chip, for its spoken name ("Bold, Manrope"). */
private fun DesignFont.face(): String = when (this) {
    DesignFont.BOLD -> "Manrope"
    DesignFont.REGULAR -> "Inter"
    DesignFont.SERIF -> "Lora"
    DesignFont.SERIF_BOLD -> str(R.string.text_tool_playfair_display)
    DesignFont.ITALIC -> str(R.string.text_tool_instrument_serif)
    DesignFont.SCRIPT -> str(R.string.text_tool_dancing_script)
    DesignFont.IMPACT -> "Anton"
    DesignFont.TYPEWRITER -> str(R.string.text_tool_courier_prime)
}

private fun Pill.next(): Pill = Pill.entries[(ordinal + 1) % Pill.entries.size]
private fun Align.next(): Align = Align.entries[(ordinal + 1) % Align.entries.size]

private fun Pill.spoken(): String = when (this) {
    Pill.NONE -> "none"
    Pill.SOLID -> "solid"
    Pill.TRANSLUCENT -> "see-through"
}

private fun Align.spoken(): String = when (this) {
    Align.CENTER -> "center"
    Align.START -> "left"
    Align.END -> "right"
}

/**
 * The text tool, over the dimmed canvas: A (the pill) and alignment centred at the top with Done on the
 * trailing side, the field in the middle, the colour bar on the trailing edge and the font chips flush above
 * the keyboard. Tapping outside the field, Back and Done all finish; [onDone] gets what was typed, and an
 * empty text deletes the layer (the model decides that).
 */
@Composable
internal fun TextTool(
    layer: TextLayer,
    onDone: (text: String, font: DesignFont, argb: Int, pill: Pill, align: Align) -> Unit,
    focus: Boolean = true,
) {
    var value by rememberSaveable(layer.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(layer.text, TextRange(layer.text.length)))
    }
    var font by rememberSaveable(layer.id) { mutableStateOf(layer.font) }
    var pill by rememberSaveable(layer.id) { mutableStateOf(layer.pill) }
    var align by rememberSaveable(layer.id) { mutableStateOf(layer.align) }
    var argb by rememberSaveable(layer.id) { mutableIntStateOf(layer.argb) }
    var fraction by rememberSaveable(layer.id) { mutableFloatStateOf(fractionFor(layer.argb)) }
    var finished by remember(layer.id) { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val shown = remember { Animatable(0f) }

    fun done() {
        if (finished) return
        finished = true
        keyboard?.hide()
        onDone(value.text, font, argb, pill, align)
    }

    BackHandler { done() }
    LaunchedEffect(layer.id) {
        if (focus) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(150, easing = EditorEase)) }

    Box(Modifier.fillMaxSize()) {
        // The dim itself is the editor's, so it can fade out after Done; this is where a tap outside lands
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { done() } })
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shown.value }
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(48.dp)) {
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    EditorButton(stringResource(R.string.text_tool_text_background, pill.spoken()), onClick = { pill = pill.next() }) { PillIcon(pill) }
                    EditorButton(stringResource(R.string.text_tool_alignment, align.spoken()), onClick = { align = align.next() }) {
                        Icon(
                            when (align) {
                                Align.CENTER -> Icons.Rounded.FormatAlignCenter
                                Align.START -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                                Align.END -> Icons.AutoMirrored.Rounded.FormatAlignRight
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                EditorPillButton(stringResource(R.string.background_done), onClick = ::done, modifier = Modifier.align(Alignment.CenterEnd))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Box(
                    Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 12.dp),
                    contentAlignment = when (align) {
                        Align.CENTER -> Alignment.Center
                        Align.START -> Alignment.CenterStart
                        Align.END -> Alignment.CenterEnd
                    },
                ) {
                    Field(
                        value = value,
                        onValue = { v ->
                            value = if (v.text.length <= MAX_CHARS) v else v.copy(text = v.text.take(MAX_CHARS), selection = TextRange(minOf(v.selection.end, MAX_CHARS)))
                        },
                        font = font,
                        argb = argb,
                        pill = pill,
                        align = align,
                        scale = layer.scale,
                        modifier = Modifier.focusRequester(focusRequester),
                    )
                }
                ColourSlider(
                    fraction = fraction,
                    onChange = { t ->
                        fraction = t
                        argb = colourAt(t)
                    },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp),
                )
            }
            FontChips(font, onFont = { font = it })
        }
    }
}

@Composable
private fun Field(
    value: TextFieldValue,
    onValue: (TextFieldValue) -> Unit,
    font: DesignFont,
    argb: Int,
    pill: Pill,
    align: Align,
    scale: Float,
    modifier: Modifier,
) {
    // Sized like the canvas: in px from dp, with the system font size left out
    val system = LocalDensity.current
    val density = remember(system.density) { Density(system.density, 1f) }
    CompositionLocalProvider(LocalDensity provides density) {
        val fontDp: Dp = FIELD_BASE * scale.coerceIn(0.8f, 1.5f) * font.sizeFactor()
        val (textColour, fill) = when (pill) {
            Pill.NONE -> Color(argb) to null
            Pill.SOLID -> Color(argb) to Color(contrasting(argb))
            Pill.TRANSLUCENT -> Color(contrasting(argb)) to Color(argb).copy(alpha = TRANSLUCENT_ALPHA)
        }
        val fontPx = with(density) { fontDp.toPx() }
        val style: TextStyle = font.textStyle().copy(
            color = textColour,
            fontSize = fontDp.value.sp,
            lineHeight = TextUnit(LINE_HEIGHT, TextUnitType.Em),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            textAlign = when (align) {
                Align.CENTER -> TextAlign.Center
                Align.START -> TextAlign.Start
                Align.END -> TextAlign.End
            },
            shadow = if (pill == Pill.NONE) Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, fontPx * 2f / 32f), fontPx * 6f / 32f) else null,
        )
        val corner = fontDp * PILL_CORNER * LINE_HEIGHT
        BasicTextField(
            value = value,
            onValueChange = onValue,
            textStyle = style,
            cursorBrush = SolidColor(if (pill == Pill.NONE) Color.White else textColour),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = modifier.widthIn(min = 4.dp),
            decorationBox = { inner ->
                var box = Modifier.padding(horizontal = fontDp * PILL_PAD_X, vertical = fontDp * PILL_PAD_Y)
                if (fill != null) box = Modifier.background(fill, RoundedCornerShape(CornerSize(corner))).then(box)
                // An empty field is still a text field's minimum width, so the hint takes the text's alignment
                // and sits on the cursor rather than at the field's start
                val hintAt = when (align) {
                    Align.CENTER -> Alignment.Center
                    Align.START -> Alignment.CenterStart
                    Align.END -> Alignment.CenterEnd
                }
                Box(box, contentAlignment = hintAt) {
                    if (value.text.isEmpty()) {
                        BasicText(stringResource(R.string.block_editor_add_text), style = style.copy(color = textColour.copy(alpha = 0.5f)))
                    }
                    inner()
                }
            },
        )
    }
}

// Each chip says "Aa" in its own face; the chosen one is solid white. The row scrolls when it can't fit.
@Composable
private fun FontChips(selected: DesignFont, onFont: (DesignFont) -> Unit) {
    val system = LocalDensity.current
    val density = remember(system.density) { Density(system.density, 1f) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .widthIn(min = width)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            DesignFont.entries.forEach { f ->
                val on = f == selected
                Box(
                    Modifier
                        .size(CHIP)
                        .background(if (on) Color.White else Color.Black.copy(alpha = 0.45f), CircleShape)
                        .selectable(selected = on, role = Role.RadioButton, onClick = { onFont(f) })
                        .clearAndSetSemantics {
                            contentDescription = "${f.label()}, ${f.face()}"
                            this.selected = on
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // A sample of the face, not a label, so it keeps its size at any font setting
                    CompositionLocalProvider(LocalDensity provides density) {
                        BasicText(
                            stringResource(R.string.text_tool_aa),
                            style = f.textStyle().copy(color = if (on) INK else Color.White, fontSize = (17f * f.sizeFactor()).sp, lineHeight = (17f * f.sizeFactor()).sp, letterSpacing = 0.sp),
                        )
                    }
                }
            }
        }
    }
}

// The A button's face: an "A" on no tile, a solid one or a see-through one, as the pill it sets
@Composable
private fun PillIcon(pill: Pill) {
    val shape = RoundedCornerShape(5.dp)
    val tile = when (pill) {
        Pill.NONE -> Modifier.border(1.7.dp, Color.White, shape)
        Pill.SOLID -> Modifier.background(Color.White, shape)
        Pill.TRANSLUCENT -> Modifier.background(Color.White.copy(alpha = 0.42f), shape)
    }
    val system = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides remember(system.density) { Density(system.density, 1f) }) {
        Box(Modifier.size(20.dp).then(tile), contentAlignment = Alignment.Center) {
            BasicText(
                "A",
                style = TextStyle(
                    fontFamily = Manrope,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    lineHeight = 12.sp,
                    color = if (pill == Pill.SOLID) INK else Color.White,
                ),
            )
        }
    }
}
