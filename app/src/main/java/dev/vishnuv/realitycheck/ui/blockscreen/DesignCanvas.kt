package dev.vishnuv.realitycheck.ui.blockscreen

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.BASE_TEXT
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.blockscreen.fitCanvas
import dev.vishnuv.realitycheck.blockscreen.readingOrder
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import kotlin.math.roundToInt

/** A layer is at most this share of the canvas width, padding included (the mockup's 330 of 411). */
private const val MAX_TEXT_WIDTH = 0.8f
/** Keeps a layer's width inside what a Constraints can hold. */
private const val MAX_LAYER_PX = 100_000
private const val LINE_HEIGHT = 1.22f
private const val PILL_PAD_X = 0.3f
private const val PILL_PAD_Y = 0.12f
private const val PILL_CORNER = 0.25f
private const val TRANSLUCENT_ALPHA = 0.7f

/** The selection frame: one hairline in white, 5 dp clear of the layer, whatever the layer's size. */
private val FRAME_WIDTH = 1.dp
private val FRAME_GAP = 5.dp
private const val FRAME_ALPHA = 0.8f

/** Black or white, whichever reads against [argb] (white on dark colours, black on light ones). */
fun contrasting(argb: Int): Int = if (Color(argb).luminance() > 0.5f) Color.Black.toArgb() else Color.White.toArgb()

/**
 * Draws [design] at any size: the editor, the limit sheet's preview and the block screen all use this, so
 * they match. The background fills the bounds (a colour, or [photo] cropped to fill); the layers sit inside
 * the centred box of the design's own aspect ([fitCanvas]), sized from that box's width, so a design made on
 * one screen looks the same, scaled, on another. Text ignores the system font size.
 *
 * [selectedId] gets a hairline frame; [hiddenId] is left out (the layer being typed into). [layerModifier]
 * is applied to each layer's box, for the editor's gestures and actions; [describe] is what a screen reader
 * says for a layer (its text; the editor adds what it is). The caller's [modifier] must give a bounded size.
 */
@Composable
fun DesignCanvas(
    design: BlockDesign,
    photo: ImageBitmap?,
    modifier: Modifier,
    selectedId: String? = null,
    hiddenId: String? = null,
    layerModifier: (TextLayer) -> Modifier = { Modifier },
    describe: (TextLayer) -> String = { it.text },
) {
    // Text is sized in px from the canvas width; reading sp with the font scale left out keeps it that size
    val system = LocalDensity.current
    val density = remember(system.density) { Density(system.density, 1f) }
    CompositionLocalProvider(LocalDensity provides density) {
        BoxWithConstraints(modifier.clipToBounds()) {
            require(constraints.hasBoundedWidth && constraints.hasBoundedHeight) { stringResource(R.string.design_canvas_designcanvas_needs_a_bounded_size) }
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val box = fitCanvas(w.toFloat(), h.toFloat(), design.aspect)
            val reading = readingOrder(design.layers)
            val shown = design.layers.withIndex().filter { it.value.id != hiddenId }

            when (val bg = design.background) {
                is Background.Colour -> Box(Modifier.fillMaxSize().background(Color(bg.argb)))
                is Background.Photo -> if (photo != null) {
                    Image(photo, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().background(Color.Black))
                }
            }

            Layout(
                content = {
                    shown.forEach { (_, layer) ->
                        key(layer.id) {
                            LayerBox(layer, reading.indexOf(layer.id), box.width * BASE_TEXT * layer.scale, layer.id == selectedId, layerModifier(layer), describe(layer))
                        }
                    }
                },
                modifier = Modifier.fillMaxSize().semantics { isTraversalGroup = true },
            ) { measurables, c ->
                layout(c.maxWidth, c.maxHeight) {
                    measurables.forEachIndexed { i, m ->
                        val layer = shown[i].value
                        // Wrapping is decided at scale 1 and the layer then grows, as the mockup's CSS scale does
                        val maxWidth = (box.width * MAX_TEXT_WIDTH * layer.scale).roundToInt().coerceAtMost(MAX_LAYER_PX)
                        val p = m.measure(Constraints(maxWidth = maxWidth))
                        val x = box.left + layer.cx * box.width - p.width / 2f
                        val y = box.top + layer.cy * box.height - p.height / 2f
                        p.place(IntOffset(x.roundToInt(), y.roundToInt()))
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerBox(layer: TextLayer, readingIndex: Int, basePx: Float, selected: Boolean, extra: Modifier, description: String) {
    val fontPx = basePx * layer.font.sizeFactor()
    val density = LocalDensity.current
    val (textColor, fill) = when (layer.pill) {
        Pill.NONE -> Color(layer.argb) to null
        Pill.SOLID -> Color(layer.argb) to Color(contrasting(layer.argb))
        Pill.TRANSLUCENT -> Color(contrasting(layer.argb)) to Color(layer.argb).copy(alpha = TRANSLUCENT_ALPHA)
    }
    val corner = PILL_CORNER * LINE_HEIGHT * fontPx
    val frameGap = with(density) { FRAME_GAP.toPx() }
    val frameWidth = with(density) { FRAME_WIDTH.toPx() }
    val style: TextStyle = layer.font.textStyle().copy(
        color = textColor,
        fontSize = with(density) { fontPx.toSp() },
        lineHeight = TextUnit(LINE_HEIGHT, TextUnitType.Em),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        textAlign = when (layer.align) {
            Align.CENTER -> TextAlign.Center
            Align.START -> TextAlign.Start
            Align.END -> TextAlign.End
        },
        shadow = if (layer.pill == Pill.NONE) {
            Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, fontPx * 2f / 32f), fontPx * 6f / 32f)
        } else {
            null
        },
    )
    var box = Modifier
        .graphicsLayer { rotationZ = layer.rotation }
        .then(extra)
        .clearAndSetSemantics {
            contentDescription = description
            traversalIndex = readingIndex.toFloat()
        }
        .width(IntrinsicSize.Max)
    if (selected) {
        box = box.drawBehind {
            drawRoundRect(
                color = Color.White.copy(alpha = FRAME_ALPHA),
                topLeft = Offset(-frameGap, -frameGap),
                size = Size(size.width + 2 * frameGap, size.height + 2 * frameGap),
                cornerRadius = CornerRadius(corner + frameGap),
                style = Stroke(frameWidth),
            )
        }
    }
    if (fill != null) box = box.background(fill, RoundedCornerShape(CornerSize(corner)))
    val padX = with(density) { (PILL_PAD_X * fontPx).toDp() }
    val padY = with(density) { (PILL_PAD_Y * fontPx).toDp() }
    Box(box.padding(horizontal = padX, vertical = padY)) {
        BasicText(layer.text, style = style)
    }
}

// ---- Previews. The design draws the same in either theme; the frame around it shows the letterbox. ----

private fun layer(id: String, text: String, argb: Int, font: DesignFont, pill: Pill, cx: Float, cy: Float, scale: Float = 1f, rotation: Float = 0f, align: Align = Align.CENTER) =
    TextLayer(id, text, argb, font, pill, align, cx, cy, scale, rotation)

private val white = 0xFFFFFFFF.toInt()
private val yellow = 0xFFFFEA00.toInt()
private val cyan = 0xFF00E5FF.toInt()

private val threeLayers = BlockDesign(
    aspect = 0.45f,
    background = Background.Colour(PALETTE[3]),
    layers = listOf(
        layer("a", str(R.string.design_canvas_put_it_down), yellow, DesignFont.IMPACT, Pill.NONE, 0.5f, 0.25f, 1.75f, -4f),
        layer("b", str(R.string.design_canvas_you_said_45_minutes), cyan, DesignFont.SERIF, Pill.TRANSLUCENT, 0.5f, 0.42f),
        layer("c", str(R.string.design_canvas_not_today), white, DesignFont.TYPEWRITER, Pill.SOLID, 0.5f, 0.6f, 1.2f, 6f),
    ),
)

private val allFonts = BlockDesign(
    aspect = 0.45f,
    background = Background.Colour(PALETTE[14]),
    layers = DesignFont.entries.mapIndexed { i, f ->
        layer("f$i", f.label(), white, f, Pill.NONE, 0.5f, 0.1f + i * 0.11f, 0.9f)
    },
)

private fun standInPhoto(): ImageBitmap {
    val bitmap = ImageBitmap(200, 400)
    val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
    val paint = androidx.compose.ui.graphics.Paint()
    paint.shader = androidx.compose.ui.graphics.LinearGradientShader(
        Offset.Zero, Offset(200f, 400f), listOf(Color(0xFFF4A06B), Color(0xFF6A4C73), Color(0xFF1D1B27)),
    )
    canvas.drawRect(0f, 0f, 200f, 400f, paint)
    return bitmap
}

private val photoDesign = threeLayers.copy(background = Background.Photo())

@Composable
private fun PreviewBoth(modifier: Modifier = Modifier.width(240.dp).height(520.dp), content: @Composable (Modifier) -> Unit) {
    Column {
        listOf(false, true).forEach { dark ->
            DoomPetTheme(darkTheme = dark) {
                Box(Modifier.fillMaxWidth().background(if (dark) Color(0xFF111111) else Color(0xFFEEEEEE)).padding(8.dp)) {
                    content(modifier)
                }
            }
        }
    }
}

@Preview(name = "Colour, three pills, one selected", widthDp = 260)
@Composable
private fun ColourPreview() = PreviewBoth { m -> DesignCanvas(threeLayers, null, m, selectedId = "b") }

@Preview(name = "Every font", widthDp = 260)
@Composable
private fun FontsPreview() = PreviewBoth { m -> DesignCanvas(allFonts, null, m) }

@Preview(name = "Photo", widthDp = 260)
@Composable
private fun PhotoPreview() = PreviewBoth { m -> DesignCanvas(photoDesign, standInPhoto(), m) }

@Preview(name = "Landscape 844x390 of a portrait design", widthDp = 860)
@Composable
private fun LandscapePreview() = PreviewBoth(Modifier.width(844.dp).height(390.dp)) { m -> DesignCanvas(threeLayers, null, m) }

@Preview(name = "Font scale 2", widthDp = 260, fontScale = 2f)
@Composable
private fun FontScalePreview() = PreviewBoth { m -> DesignCanvas(threeLayers, null, m) }
