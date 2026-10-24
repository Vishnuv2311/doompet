package dev.vishnuv.realitycheck.doomscroll.detect

data class FakeNode(
    override val viewId: String? = null,
    override val text: String? = null,
    override val contentDescription: String? = null,
    override val className: String? = null,
    override val packageName: String? = null,
    override val isVisibleToUser: Boolean = true,
    override val boundsWidth: Int = 1080,
    override val boundsHeight: Int = 2400,
    override val hasRangeInfo: Boolean = false,
    override val stableId: Any? = null,
    val children: List<FakeNode> = emptyList(),
) : ReelNode {
    override val childCount: Int get() = children.size
    override fun child(index: Int): ReelNode? = children.getOrNull(index)
    override fun findByViewId(viewId: String): List<ReelNode> = bfs(Int.MAX_VALUE).filter { it.viewId == viewId }.toList()
}
