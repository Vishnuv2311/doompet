package dev.vishnuv.realitycheck.util

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// Every string resource formats: positional arguments only, numbered from 1 with no gaps, and a lone % escaped.
// Translations then can't crash the screen that shows them by reordering arguments.
class StringsFormatTest {
    private val dir = listOf(File("src/main/res/values"), File("app/src/main/res/values")).first { it.isDirectory }
    private val entry = Regex("""<(string|item)\b([^>]*)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
    private val arg = Regex("""%(\d+)\$[sd]""")

    @Test fun everyStringFormats() {
        var checked = 0
        for (file in dir.listFiles().orEmpty().filter { it.name.startsWith("strings") }) {
            for (m in entry.findAll(file.readText())) {
                if ("formatted=\"false\"" in m.groupValues[2]) continue
                val text = m.groupValues[3]
                val numbers = arg.findAll(text).map { it.groupValues[1].toInt() }.toSortedSet()
                val rest = arg.replace(text, "").replace("%%", "")
                if ('%' in rest) fail("${file.name}: a % that isn't a positional argument in \"$text\"")
                if (numbers.isNotEmpty() && numbers != (1..numbers.last()).toSortedSet()) fail("${file.name}: arguments skip a number in \"$text\"")
                checked++
            }
        }
        assertTrue(checked > 300)
    }
}
