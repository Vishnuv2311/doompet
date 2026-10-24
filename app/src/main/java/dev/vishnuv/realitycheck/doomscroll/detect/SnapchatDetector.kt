package dev.vishnuv.realitycheck.doomscroll.detect

object SnapchatDetector : ReelDetector {

    private const val MAX_NODES = 1500
    private const val COUNTER_CHARS = "0123456789kKmM.,+ "

    override fun detect(root: ReelNode): Detection {
        if (root.findByViewId("com.snapchat.android:id/spotlight_container").isEmpty()) return Detection.NotReelScreen

        // Snapchat obfuscates most ids, so the visible strings are the fingerprint; view/like counters churn and are dropped
        val texts = root.bfs(MAX_NODES)
            .mapNotNull { (it.text ?: it.contentDescription)?.trim()?.ifEmpty { null } }
            .filterNot { text -> text.all { it in COUNTER_CHARS } }
            .toSortedSet()

        if (texts.isEmpty()) return Detection.ReelScreenUnknown
        return Detection.Reel("sc_" + texts.take(5).joinToString("_"))
    }
}
