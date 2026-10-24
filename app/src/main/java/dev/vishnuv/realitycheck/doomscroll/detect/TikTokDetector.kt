package dev.vishnuv.realitycheck.doomscroll.detect

class TikTokDetector(private val appPackage: String) : ReelDetector {

    // Obfuscated title ids seen in older builds; expected to break on app updates
    private val fallbackTitleIds =
        if (appPackage == "com.ss.android.ugc.trill") listOf("s4q", "fb6") else listOf("wbs", "go5")

    override fun detect(root: ReelNode): Detection {
        val page = root.findByViewId("$appPackage:id/view_rootview").firstOrNull { it.isVisibleToUser }
            ?: return Detection.NotReelScreen

        val title = (listOf("title") + fallbackTitleIds).firstNotNullOfOrNull { page.textOf(it) }
            ?: return Detection.ReelScreenUnknown
        val desc = page.textOf("desc")

        return Detection.Reel("tt_${title.hashCode()}" + (desc?.let { "_${it.hashCode()}" } ?: ""))
    }

    private fun ReelNode.textOf(id: String): String? =
        findByViewId("$appPackage:id/$id").firstNotNullOfOrNull { it.text?.takeIf(String::isNotBlank) }
}
