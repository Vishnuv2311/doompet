package dev.vishnuv.realitycheck.doomscroll.detect

object SnapchatDetector : ReelDetector {

    private const val ID = "com.snapchat.android:id/"
    private const val MAX_NODES = 1500
    private const val COUNTER_CHARS = "0123456789kKmM.,+ "
    // Each snap page in the viewer carries this description; the pager keeps neighbouring pages in the tree
    private const val PAGE_DESCRIPTION = "opera_content_index"

    override fun detect(root: ReelNode): Detection {
        if (root.findByViewId("${ID}spotlight_container").none { it.isVisibleToUser }) return Detection.NotReelScreen
        val viewer = root.findByViewId("${ID}opera_viewer").firstOrNull { it.isVisibleToUser }
            ?: return Detection.ReelScreenUnknown

        // The tab bar and header sit outside the page, so only the creator, caption and song are left
        val page = viewer.bfs(MAX_NODES)
            .filter { it.isVisibleToUser && it.contentDescription?.startsWith(PAGE_DESCRIPTION) == true }
            .maxByOrNull { it.boundsHeight }
            ?: return Detection.ReelScreenUnknown
        // The "is this video relevant" survey shows up partway through some snaps
        val survey = page.findByViewId("${ID}spotlight_cta_survey").flatMap { it.bfs(MAX_NODES).mapNotNull(ReelNode::text) }.toSet()

        // Snapchat obfuscates most ids, so the visible strings are the fingerprint; view/like counters churn and are dropped
        val texts = page.bfs(MAX_NODES)
            .filter { it.isVisibleToUser }
            .mapNotNull { it.text?.trim()?.ifEmpty { null } }
            .filterNot { text -> text in survey || text.all { it in COUNTER_CHARS } }
            .toList()

        if (texts.isEmpty()) return Detection.ReelScreenUnknown
        return Detection.Reel("sc_" + texts.joinToString("_").take(80))
    }
}
