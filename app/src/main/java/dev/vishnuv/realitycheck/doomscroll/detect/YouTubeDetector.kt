package dev.vishnuv.realitycheck.doomscroll.detect

// Stateful: remembers the fingerprint of the page on screen so labels that load late don't make it look like a new reel
class YouTubeDetector : ReelDetector {

    private var memoPage: Any? = null
    private var memoHandle: String? = null
    private var memoFingerprint: String? = null

    private companion object {
        private const val ID = "com.google.android.youtube:id/"
        private const val MAX_NODES = 600
        private val HANDLE = Regex("@([A-Za-z0-9_.\\-]{3,30})")
        private val PROGRESS_MARKERS = listOf(" seconds of ", " second of ", " minutes of ", " minute of ")
        private const val LIKE_LABEL = "like this video along with"
        // Button labels shared by every reel; using them as the "title" makes different reels collide
        private val GENERIC_PREFIXES = listOf(
            "go to channel", "subscribe to", "see more videos using this sound", "i'm not interested", "remix this short",
            LIKE_LABEL, "view ", "share this video", "comments disabled",
        )
    }

    override fun detect(root: ReelNode): Detection {
        if (root.findByViewId("${ID}reel_recycler").none { it.isVisibleToUser }) return Detection.NotReelScreen
        // Comments or description sheet open: the user isn't scrolling reels
        if (root.findByViewId("${ID}app_engagement_panel").isNotEmpty() ||
            root.findByViewId("${ID}design_bottom_sheet").isNotEmpty()
        ) return Detection.NotReelScreen

        // The recycler keeps neighbouring reels in the tree; only the visible page is the one being watched
        val source = root.findByViewId("${ID}reel_player_page_content").firstOrNull { it.isVisibleToUser } ?: root
        val texts = source.bfs(MAX_NODES)
            .filter { it.isVisibleToUser }
            .filterNot { it.hasRangeInfo || it.className?.contains("SeekBar") == true }
            .mapNotNull { node -> (node.text?.trim()?.ifEmpty { null } ?: node.contentDescription?.trim())?.ifEmpty { null } }
            .filterNot(::isProgress)
            .toList()

        val handle = texts.firstNotNullOfOrNull { HANDLE.find(it)?.groupValues?.get(1)?.trimEnd('.') }.orEmpty()
        val longText = texts.firstOrNull { it.length > 20 && !isGeneric(it) }
            // Ads often have no handle or title; the like count is the only thing that tells them apart
            ?: texts.firstOrNull { it.lowercase().startsWith(LIKE_LABEL) }
            ?: ""
        val pageId = source.stableId.takeIf { source !== root }
        if (pageId != null && pageId == memoPage && handle == memoHandle) memoFingerprint?.let { return Detection.Reel(it) }

        if (handle.isEmpty() && longText.isEmpty()) return Detection.ReelScreenUnknown
        val fingerprint = "yt_" + "${handle}_$longText".take(40)
        // Only freeze once a real title is in; a half-loaded page would otherwise keep a weaker fingerprint
        if (pageId != null && longText.isNotEmpty()) {
            memoPage = pageId
            memoHandle = handle
            memoFingerprint = fingerprint
        }
        return Detection.Reel(fingerprint)
    }

    private fun isGeneric(text: String): Boolean {
        val lower = text.lowercase()
        return GENERIC_PREFIXES.any { lower.startsWith(it) }
    }

    private fun isProgress(text: String): Boolean {
        val lower = text.lowercase()
        return lower == "video progress" || PROGRESS_MARKERS.any { lower.contains(it) }
    }
}
