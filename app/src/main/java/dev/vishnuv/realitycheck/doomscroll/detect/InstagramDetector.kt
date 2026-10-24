package dev.vishnuv.realitycheck.doomscroll.detect

object InstagramDetector : ReelDetector {

    private const val ID = "com.instagram.android:id/"
    private const val MAX_NODES = 800

    // Comment box, snackbar or any bottom sheet means the user stopped scrolling.
    // The comment box id changed to *_multiline in late 2026 builds; keep both.
    private val BLOCKING_IDS = listOf(
        "layout_comment_thread_edittext",
        "layout_comment_thread_edittext_multiline",
        "igds_snackbar",
        "bottom_sheet_container",
    )

    override fun detect(root: ReelNode): Detection {
        if (root.findByViewId("${ID}clips_viewer_view_pager").none { it.isVisibleToUser }) return Detection.NotReelScreen
        if (BLOCKING_IDS.any { root.findByViewId("$ID$it").isNotEmpty() }) return Detection.NotReelScreen

        val media = root.firstVisible("clips_video_container") ?: root.firstVisible("clips_media_component")
        val mediaDescription = media?.contentDescription ?: return Detection.ReelScreenUnknown

        val caption = root.firstVisible("clips_caption_component")
            ?.bfs(MAX_NODES)
            ?.mapNotNull { it.contentDescription?.trim() }
            ?.filter { it.length > 5 }
            ?.maxByOrNull { it.length }
            ?: return Detection.ReelScreenUnknown

        return Detection.Reel("ig_${mediaDescription.hashCode()}_${caption.take(20)}")
    }

    private fun ReelNode.firstVisible(id: String) = findByViewId("$ID$id").firstOrNull { it.isVisibleToUser }
}
