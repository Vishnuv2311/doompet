package dev.vishnuv.realitycheck.ui.builder

import androidx.annotation.DrawableRes

// How Your AI's pictures should look: one of the styles everyone shares (KitStyle), or None, which leaves the style to
// the user's AI (the message has no style line). Our AI and the market offer the same styles without None.
data class YourAiLook(val style: KitStyle?) {
    val label: String get() = style?.label ?: "None"
    val words: String? get() = style?.words
    val group: LookGroup get() = style?.group ?: LookGroup.MOST
    @get:DrawableRes val sample: Int? get() = style?.sample

    companion object {
        val NONE = YourAiLook(null)

        // None first, then every style in KitStyle's order
        val entries: List<YourAiLook> = listOf(NONE) + KitStyle.entries.map(::YourAiLook)
    }
}

// How many looks the row shows before See all
const val LOOK_ROW = 8

// The row: the first looks, with the chosen one brought in after the first when it's further down. withNone false is
// Our AI's and the market's picker, which has no None.
fun lookRow(chosen: YourAiLook, withNone: Boolean = true): List<YourAiLook> {
    val row = looks(withNone).take(LOOK_ROW)
    return if (chosen in row) row else listOf(row.first(), chosen) + row.drop(1)
}

// Every look a picker offers
fun looks(withNone: Boolean): List<YourAiLook> = if (withNone) YourAiLook.entries else YourAiLook.entries.drop(1)

// A market listing's or Our AI's style, as a look
fun KitStyle.look(): YourAiLook = YourAiLook(this)
