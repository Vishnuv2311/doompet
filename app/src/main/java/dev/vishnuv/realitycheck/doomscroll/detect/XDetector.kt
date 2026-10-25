package dev.vishnuv.realitycheck.doomscroll.detect

// Stateful: X has no reels tab, so the video viewer is entered by tapping a timeline video.
// That first video isn't doom scrolling; only videos reached by swiping are counted.
class XDetector : ReelDetector {

    // Fingerprint of the video the viewer opened on; reset when the viewer closes
    private var entry: String? = null

    private companion object {
        // Compose test tag exposed as the resource id, so it has no package prefix
        private const val VIDEO_TAB = "VideoTab"
        private const val MAX_NODES = 400
        private val HANDLE = Regex("^@([A-Za-z0-9_]{1,15})$")
    }

    override fun detect(root: ReelNode): Detection {
        // Compose ids aren't reliably resolvable through findAccessibilityNodeInfosByViewId, so walk the tree
        val tab = root.bfs(MAX_NODES).firstOrNull { it.viewId == VIDEO_TAB && it.isVisibleToUser }
        if (tab == null) {
            entry = null
            return Detection.NotReelScreen
        }

        val texts = tab.bfs(MAX_NODES)
            .filter { it.isVisibleToUser }
            .filterNot { it.hasRangeInfo || it.className?.contains("SeekBar") == true }
            .mapNotNull { it.text?.trim()?.ifEmpty { null } }
            .toList()
        val handle = texts.firstNotNullOfOrNull { HANDLE.find(it)?.groupValues?.get(1) }
            ?: return Detection.ReelScreenUnknown
        // Counts and the timer are short and change while watching; the caption or display name is the longest text
        val caption = texts.filterNot { HANDLE.matches(it) }.maxByOrNull { it.length }.orEmpty()
        val fingerprint = "x_${handle}_${caption.take(30)}"

        if (entry == null) entry = fingerprint
        // Swiping back to the opening video doesn't count it either
        return if (fingerprint == entry) Detection.ReelScreenUnknown else Detection.Reel(fingerprint)
    }
}
