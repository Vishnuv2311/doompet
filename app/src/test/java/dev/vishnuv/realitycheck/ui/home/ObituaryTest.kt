package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.data.AppCount
import org.junit.Assert.assertEquals
import org.junit.Test

class ObituaryTest {
    private val instagram = "com.instagram.android"
    private val youtube = "com.google.android.youtube"

    @Test fun twoApps() = assertEquals(
        "34 reels. 23 on Instagram, 11 on YouTube.",
        obituary(listOf(AppCount(instagram, 23), AppCount(youtube, 11))),
    )

    @Test fun oneApp() = assertEquals("30 reels, all on Instagram.", obituary(listOf(AppCount(instagram, 30))))

    @Test fun singleReel() = assertEquals("1 reel, all on YouTube.", obituary(listOf(AppCount(youtube, 1))))

    @Test fun empty() = assertEquals("", obituary(emptyList()))

    @Test fun labels() {
        assertEquals("Instagram", appLabel(instagram))
        assertEquals("YouTube", appLabel(youtube))
        assertEquals("Tiktok", appLabel("com.zhiliaoapp.musically.tiktok"))
        assertEquals("Solo", appLabel("solo"))
    }
}
