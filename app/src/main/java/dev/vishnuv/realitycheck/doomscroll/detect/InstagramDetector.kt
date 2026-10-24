package dev.vishnuv.realitycheck.doomscroll.detect

object InstagramDetector : ReelDetector {

    private const val ID = "com.instagram.android:id/"
    private const val MAX_NODES = 800
    private const val MAX_PAGE_SEARCH = 10

    // Comment box, snackbar or any bottom sheet means the user stopped scrolling.
    // The comment box id changed to *_multiline in late 2026 builds; keep both.
    private val BLOCKING_IDS = listOf(
        "layout_comment_thread_edittext",
        "layout_comment_thread_edittext_multiline",
        "igds_snackbar",
        "bottom_sheet_container",
    )

    override fun detect(root: ReelNode): Detection {
        val pager = root.findByViewId("${ID}clips_viewer_view_pager").firstOrNull { it.isVisibleToUser }
            ?: return Detection.NotReelScreen
        if (BLOCKING_IDS.any { root.findByViewId("$ID$it").isNotEmpty() }) return Detection.NotReelScreen

        // Mid-swipe two pages are on screen; media and caption must come from the same one
        val page = currentPage(pager)
        val media = page.firstVisible("clips_video_container") ?: page.firstVisible("clips_media_component")
        val mediaDescription = media?.contentDescription ?: return Detection.ReelScreenUnknown

        val caption = page.firstVisible("clips_caption_component")
            ?.bfs(MAX_NODES)
            ?.mapNotNull { it.contentDescription?.trim() }
            ?.filter { it.length > 5 }
            ?.maxByOrNull { it.length }
            ?: return Detection.ReelScreenUnknown

        return Detection.Reel("ig_${mediaDescription.hashCode()}_${caption.take(20)}")
    }

    private fun currentPage(pager: ReelNode): ReelNode {
        val list = pager.bfs(MAX_PAGE_SEARCH).firstOrNull { it.className?.endsWith("RecyclerView") == true } ?: return pager
        return (0 until list.childCount).mapNotNull(list::child)
            .filter { it.isVisibleToUser }
            .maxByOrNull { it.boundsHeight }
            ?: pager
    }

    private fun ReelNode.firstVisible(id: String) = findByViewId("$ID$id").firstOrNull { it.isVisibleToUser }
}
