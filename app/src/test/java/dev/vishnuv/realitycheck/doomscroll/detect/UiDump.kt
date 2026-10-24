package dev.vishnuv.realitycheck.doomscroll.detect

import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

// Turns a `uiautomator dump` file into a FakeNode tree; uiautomator only dumps visible nodes
object UiDump {

    fun load(name: String): FakeNode {
        val stream = requireNotNull(javaClass.getResourceAsStream("/dumps/$name")) { "Missing dump $name" }
        return stream.use { parse(it.readBytes().decodeToString()) }
    }

    fun parse(xml: String): FakeNode {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
        val children = doc.documentElement.childElements().map(::toNode)
        return FakeNode(packageName = children.firstOrNull()?.packageName, children = children)
    }

    private fun toNode(e: Element): FakeNode = FakeNode(
        viewId = e.attr("resource-id"),
        text = e.attr("text"),
        contentDescription = e.attr("content-desc"),
        className = e.attr("class"),
        packageName = e.attr("package"),
        boundsWidth = bounds(e.getAttribute("bounds")).let { it[2] - it[0] },
        boundsHeight = bounds(e.getAttribute("bounds")).let { it[3] - it[1] },
        children = e.childElements().map(::toNode),
    )

    private fun Element.attr(name: String): String? = getAttribute(name).ifEmpty { null }

    private fun Element.childElements(): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().filter { it.tagName == "node" }

    private fun bounds(bounds: String): List<Int> {
        val n = Regex("-?\\d+").findAll(bounds).map { it.value.toInt() }.toList()
        return if (n.size == 4) n else listOf(0, 0, 0, 0)
    }
}
