package dev.vishnuv.realitycheck.util

import dev.vishnuv.realitycheck.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * A [Txt] read back in English from res/values/strings*.xml, for JVM tests: the R ids are mapped to their names
 * by reflection, and the format and plural rules are English's (one for 1, other for the rest).
 */
fun english(t: Txt): String = when (t) {
    is Txt.Str -> format(English.strings.getValue(name(R.string::class.java, t.id)), t.args)
    is Txt.Plural -> {
        val forms = English.plurals.getValue(name(R.plurals::class.java, t.id))
        format(forms[if (t.count == 1) "one" else "other"] ?: forms.getValue("other"), t.args)
    }
}

// str() in JVM tests (src/test/resources/META-INF/services)
class EnglishStringSource : StringSource {
    override fun get(id: Int, args: Array<out Any>): String = english(Txt.Str(id, args.toList()))

    override fun resolve(t: Txt): String = english(t)
}

private fun format(pattern: String, args: List<Any>): String {
    val values = args.map { if (it is Txt) english(it) else it }.toTypedArray()
    return if (values.isEmpty()) pattern else String.format(java.util.Locale.ENGLISH, pattern, *values)
}

private fun name(type: Class<*>, id: Int): String =
    type.fields.firstOrNull { it.getInt(null) == id }?.name ?: error("No resource $id in ${type.simpleName}")

private object English {
    val strings = HashMap<String, String>()
    val plurals = HashMap<String, Map<String, String>>()

    init {
        val dir = listOf(File("src/main/res/values"), File("app/src/main/res/values")).first { it.isDirectory }
        for (file in dir.listFiles().orEmpty().filter { it.name.startsWith("strings") }) {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
            doc.children("string").forEach { strings[it.getAttribute("name")] = unescape(it.textContent) }
            doc.children("plurals").forEach { p ->
                plurals[p.getAttribute("name")] = p.children("item").associate { it.getAttribute("quantity") to unescape(it.textContent) }
            }
        }
    }

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().filter { it.tagName == tag }

    private fun unescape(s: String): String {
        val t = if (s.length >= 2 && s.startsWith('"') && s.endsWith('"')) s.substring(1, s.length - 1) else s
        return t.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\@", "@").replace("\\?", "?")
    }
}
