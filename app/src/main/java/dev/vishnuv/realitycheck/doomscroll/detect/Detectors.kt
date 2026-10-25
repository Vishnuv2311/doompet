package dev.vishnuv.realitycheck.doomscroll.detect

object Detectors {

    private const val YOUTUBE = "com.google.android.youtube"
    private const val INSTAGRAM = "com.instagram.android"
    private const val TIKTOK = "com.zhiliaoapp.musically"
    private const val TIKTOK_ASIA = "com.ss.android.ugc.trill"
    private const val SNAPCHAT = "com.snapchat.android"
    private const val X = "com.twitter.android"

    val SUPPORTED: Set<String> = setOf(YOUTUBE, INSTAGRAM, TIKTOK, TIKTOK_ASIA, SNAPCHAT, X)

    // Not yet verified on a real device
    val EXPERIMENTAL: Set<String> = SUPPORTED - YOUTUBE - INSTAGRAM

    private val youTube = YouTubeDetector()
    private val x = XDetector()

    fun forPackage(packageName: String): ReelDetector? = when (packageName) {
        YOUTUBE -> youTube
        INSTAGRAM -> InstagramDetector
        TIKTOK, TIKTOK_ASIA -> TikTokDetector(packageName)
        SNAPCHAT -> SnapchatDetector
        X -> x
        else -> null
    }
}
