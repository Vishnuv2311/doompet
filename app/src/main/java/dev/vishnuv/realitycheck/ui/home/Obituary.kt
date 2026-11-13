package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.data.AppCount

fun appLabel(packageName: String): String = when (packageName) {
    "com.instagram.android" -> "Instagram"
    "com.google.android.youtube" -> "YouTube"
    "com.snapchat.android" -> "Snapchat"
    "com.facebook.katana" -> "Facebook"
    "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> "TikTok"
    "com.ss.android.ugc.aweme" -> "Douyin"
    "com.zhiliaoapp.musically.go" -> "TikTok Lite"
    "com.instagram.lite" -> "Instagram Lite"
    "com.facebook.lite" -> "Facebook Lite"
    "com.google.android.apps.youtube.kids" -> "YouTube Kids"
    "app.revanced.android.youtube" -> "YouTube"
    else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
}

// "34 reels. 23 on Instagram, 11 on YouTube." The counts arrive biggest first.
fun obituary(perApp: List<AppCount>): String {
    val apps = perApp.filter { it.count > 0 }
    if (apps.isEmpty()) return ""
    val total = apps.sumOf { it.count }
    val reels = if (total == 1) "1 reel" else "$total reels"
    if (apps.size == 1) return str(R.string.obituary_all_on, reels, appLabel(apps[0].packageName))
    return "$reels. " + apps.joinToString(", ") { "${it.count} on ${appLabel(it.packageName)}" } + "."
}
