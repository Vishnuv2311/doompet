package dev.vishnuv.realitycheck.reel

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

// A uiautomator dump read back as the tree the accessibility service would see
class DumpNode(
    override val viewId: String?,
    override val text: String?,
    override val description: String?,
    override val bounds: Box,
    private val children: List<DumpNode>,
    override val className: String? = null,
    override val clickable: Boolean = false,
    override val scrollable: Boolean = false,
    override val longClickable: Boolean = false,
) : ReelNode {
    override var parent: DumpNode? = null
        private set
    override val key: Any get() = this

    init {
        children.forEach { it.parent = this }
    }

    override val childCount: Int get() = children.size
    override fun child(index: Int): ReelNode = children[index]

    override fun findByViewId(id: String): List<ReelNode> {
        val found = mutableListOf<ReelNode>()
        fun visit(node: DumpNode) {
            if (node.viewId == id) found += node
            node.children.forEach(::visit)
        }
        visit(this)
        return found
    }

    companion object {
        val PHONE = Box(0, 0, 1080, 2400)

        // rewrite: the dump's text before parsing, e.g. to stand in for the reel app in another language
        fun load(name: String, rewrite: (String) -> String = { it }): DumpNode {
            val stream = DumpNode::class.java.getResourceAsStream("/dumps/$name.xml") ?: error("No dump $name")
            val xml = rewrite(stream.bufferedReader().readText())
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
            val hierarchy = doc.documentElement
            val roots = hierarchy.childElements().map(::parse)
            return DumpNode(null, null, null, PHONE, roots)
        }

        private fun parse(e: Element): DumpNode {
            val (l, t, r, b) = Regex("""-?\d+""").findAll(e.getAttribute("bounds")).map { it.value.toInt() }.toList()
            return DumpNode(
                viewId = e.getAttribute("resource-id").ifEmpty { null },
                text = e.getAttribute("text").ifEmpty { null },
                description = e.getAttribute("content-desc").ifEmpty { null },
                bounds = Box(l, t, r, b),
                children = e.childElements().map(::parse),
                className = e.getAttribute("class").ifEmpty { null },
                clickable = e.getAttribute("clickable") == "true",
                scrollable = e.getAttribute("scrollable") == "true",
                longClickable = e.getAttribute("long-clickable") == "true",
            )
        }

        private fun Element.childElements(): List<Element> =
            (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()
    }
}
