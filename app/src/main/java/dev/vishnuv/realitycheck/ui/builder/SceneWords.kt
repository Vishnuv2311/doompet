package dev.vishnuv.realitycheck.ui.builder

// Enough words for an AI to draw a scene from. Letters of any script count, with their marks (Hindi's vowel signs
// are marks); digits, punctuation and emoji don't. "a" and "aaa" aren't enough. It can't tell sense from nonsense,
// only that there is something to read. functions/src/sceneWords.ts holds the server to the same rule.
private const val MIN_LETTERS = 3
private const val MIN_DIFFERENT = 2

fun enoughWords(text: String): Boolean {
    val letters = text.codePoints().toArray().filter { Character.isLetter(it) || isMark(it) }
    return letters.size >= MIN_LETTERS && letters.distinct().size >= MIN_DIFFERENT
}

// Something typed that isn't enough yet. An empty field has its own placeholder to say what goes there.
fun wordsTooShort(text: String): Boolean = text.isNotBlank() && !enoughWords(text)

private fun isMark(codePoint: Int): Boolean = when (Character.getType(codePoint).toByte()) {
    Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
    else -> false
}
