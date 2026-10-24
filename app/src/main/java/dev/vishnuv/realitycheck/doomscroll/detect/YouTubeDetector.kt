package dev.vishnuv.realitycheck.doomscroll.detect

object YouTubeDetector : ReelDetector {

    private const val ID = "com.google.android.youtube:id/"
    private const val MAX_NODES = 600
    private val HANDLE = Regex("@([A-Za-z0-9_.\\-]{3,30})")
    private val PROGRESS_MARKERS = listOf(" seconds of ", " second of ", " minutes of ", " minute of ")

    override fun detect(root: ReelNode): Detection {
        if (root.findByViewId("${ID}reel_recycler").none { it.isVisibleToUser }) return Detection.NotReelScreen
        // Comments or description sheet open: the user isn't scrolling reels
        if (root.findByViewId("${ID}app_engagement_panel").isNotEmpty() ||
            root.findByViewId("${ID}design_bottom_sheet").isNotEmpty()
        ) return Detection.NotReelScreen

        val source = root.findByViewId("${ID}reel_player_page_content").firstOrNull() ?: root
        val texts = source.bfs(MAX_NODES)
            .filterNot { it.hasRangeInfo || it.className?.contains("SeekBar") == true }
            .mapNotNull { node -> (node.text?.trim()?.ifEmpty { null } ?: node.contentDescription?.trim())?.ifEmpty { null } }
            .filterNot(::isProgress)
            .toList()

        val handle = texts.firstNotNullOfOrNull { HANDLE.find(it)?.groupValues?.get(1)?.trimEnd('.') }.orEmpty()
        val longText = texts.firstOrNull { it.length > 20 }.orEmpty()
        if (handle.isEmpty() && longText.isEmpty()) return Detection.ReelScreenUnknown
        return Detection.Reel("yt_" + "${handle}_$longText".take(40))
    }

    private fun isProgress(text: String): Boolean {
        val lower = text.lowercase()
        return lower == "video progress" || PROGRESS_MARKERS.any { lower.contains(it) }
    }
}
