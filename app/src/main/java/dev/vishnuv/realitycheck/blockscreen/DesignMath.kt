package dev.vishnuv.realitycheck.blockscreen

import kotlin.math.abs

const val SNAP = 0.015f

data class Box(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * The largest box of [aspect] (width / height) that fits the screen, centred in it. An aspect that
 * is not finite or not positive gives the whole screen.
 */
fun fitCanvas(screenW: Float, screenH: Float, aspect: Float): Box {
    if (!aspect.isFinite() || aspect <= 0f) return Box(0f, 0f, screenW, screenH)
    val width = minOf(screenW, screenH * aspect)
    val height = width / aspect
    return Box((screenW - width) / 2f, (screenH - height) / 2f, width, height)
}

/** 0.5 when [value] is within [threshold] of the centre, else null. */
fun snap(value: Float, threshold: Float = SNAP): Float? = if (abs(value - 0.5f) <= threshold) 0.5f else null

fun overBin(pointerX: Float, pointerY: Float, binCx: Float, binCy: Float, radius: Float): Boolean {
    val dx = pointerX - binCx
    val dy = pointerY - binCy
    return dx * dx + dy * dy <= radius * radius
}

/**
 * The layer ids in the order a screen reader should speak them: top to bottom on screen (by [TextLayer.cy]),
 * then left to right (by [TextLayer.cx]), then in `layers` order. Drawing order stays `layers` order.
 */
fun readingOrder(layers: List<TextLayer>): List<String> =
    layers.sortedWith(compareBy<TextLayer> { it.cy }.thenBy { it.cx }).map { it.id }

/** Undo history that forgets its oldest step past [cap]. There is no redo. */
class UndoStack<T>(private val cap: Int = 50) {
    private val items = ArrayDeque<T>()

    val canUndo: Boolean get() = items.isNotEmpty()

    fun push(state: T) {
        items.addLast(state)
        while (items.size > cap) items.removeFirst()
    }

    fun pop(): T? = items.removeLastOrNull()
}
