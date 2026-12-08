package dev.vishnuv.realitycheck.stats

import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatEventTest {
    // One of every event, with ids and names that must never reach Analytics
    private val events = listOf(
        StatEvent.OnboardingDone,
        StatEvent.TrackingOn,
        StatEvent.ScenePicked(SceneRef.BuiltIn("BABY"), SceneSource.ONBOARDING),
        StatEvent.ScenePicked(SceneRef.Installed("secret-local-id-1234"), SceneSource.MARKET),
        StatEvent.ScenePicked(SceneRef.Lab("snow"), SceneSource.LIST),
        StatEvent.ScenePicked(SceneRef.Installed("secret-local-id-1234"), SceneSource.MARKET, "0b6f3c1e-8a2d-4f5b-9c7e-1d2a3b4c5d6e"),
        StatEvent.SceneJobStarted(frames = 20, ultra = false, photo = true, fromListing = true, remake = false, free = true),
        StatEvent.BuyStarted("credits_5"),
        StatEvent.RedoStarted(3),
        StatEvent.SceneReady,
        StatEvent.FeedbackSent,
        StatEvent.YourAiSaved(10),
        StatEvent.Shared(Shareable.SCENE),
        StatEvent.Shared(Shareable.OBITUARY),
        StatEvent.SignedIn,
        StatEvent.AppLimitSet(30),
        StatEvent.DetectCheck("instagram", "412.0.0.35.87 a very long version name that goes on and on", "not_found"),
        StatEvent.AccessSettingsOpened,
        StatEvent.LimitReached,
        StatEvent.TrackingLost(enabled = true),
        StatEvent.UpdateAsked(required = false),
        StatEvent.WidgetAdded,
        StatEvent.HomeCardAnswered("widget", yes = true),
        StatEvent.NotesAllowed(false),
    ) + SceneSource.entries.map { StatEvent.ScenePicked(SceneRef.DEFAULT, it) } + ShopSource.entries.map { StatEvent.ShopOpened(it) }

    // GA's rules: https://support.google.com/analytics/answer/9267744
    private val gaName = Regex("[a-zA-Z][a-zA-Z0-9_]{0,39}")
    private val reserved = listOf("firebase_", "google_", "ga_")

    @Test
    fun namesAndParamsKeepAnalyticsRules() {
        for (e in events) {
            assertTrue(e.name, gaName.matches(e.name))
            assertTrue(e.name, reserved.none { e.name.startsWith(it) })
            assertTrue("${e.name}: at most 25 params", e.params.size <= 25)
            for ((k, v) in e.params) {
                assertTrue("${e.name}.$k", gaName.matches(k))
                assertTrue("${e.name}.$k", reserved.none { k.startsWith(it) })
                assertTrue("${e.name}.$k is ${v.javaClass}", v is String || v is Long || v is Double)
                if (v is String) assertTrue("${e.name}.$k too long", v.length <= 100)
            }
        }
    }

    @Test
    fun theShopSaysWhereItOpenedAndWhichPackWasTapped() {
        assertEquals("shop_open", StatEvent.ShopOpened(ShopSource.FIX).name)
        assertEquals(mapOf("source" to "fix"), StatEvent.ShopOpened(ShopSource.FIX).params)
        assertEquals(listOf("make", "fix", "settings"), ShopSource.entries.map { it.value })
        assertEquals("buy_start", StatEvent.BuyStarted("credits_15").name)
        assertEquals(mapOf("pack" to "credits_15"), StatEvent.BuyStarted("credits_15").params)
        assertEquals("yes", StatEvent.SceneJobStarted(10, ultra = false, photo = false, fromListing = false, remake = false, free = true).params["free"])
        assertEquals("no", StatEvent.SceneJobStarted(10, ultra = false, photo = false, fromListing = false, remake = false, free = false).params["free"])
    }

    @Test
    fun anInstalledPackIsOnlyAPack() {
        val picked = StatEvent.ScenePicked(SceneRef.Installed("secret-local-id-1234"), SceneSource.IMPORT)
        assertEquals(mapOf("scene_kind" to "pack", "source" to "import"), picked.params)
        assertFalse(picked.params.values.any { it.toString().contains("secret") })
        assertEquals("pack", StatEvent.sceneKey(SceneRef.Installed("secret-local-id-1234")))
    }

    @Test
    fun aBuiltInSceneIsNamed() {
        val picked = StatEvent.ScenePicked(SceneRef.BuiltIn("BABY"), SceneSource.ONBOARDING)
        assertEquals(mapOf("scene_kind" to "builtin", "scene" to "baby", "source" to "onboarding"), picked.params)
        assertEquals("baby", StatEvent.sceneKey(SceneRef.BuiltIn("BABY")))
    }

    @Test
    fun aMarketSceneIsNamedByItsListing() {
        val listing = "0b6f3c1e-8a2d-4f5b-9c7e-1d2a3b4c5d6e"
        val picked = StatEvent.ScenePicked(SceneRef.Installed("secret-local-id-1234"), SceneSource.MARKET, listing)
        assertEquals(mapOf("scene_kind" to "market", "listing" to listing, "source" to "market"), picked.params)
        assertEquals("market", StatEvent.sceneKey(SceneRef.Installed("secret-local-id-1234"), fromMarket = true))
        assertEquals(36, StatEvent.listingId(listing + "-and-more").length)
        // A built-in is never a market scene
        assertEquals("baby", StatEvent.sceneKey(SceneRef.BuiltIn("BABY"), fromMarket = true))
        assertEquals(mapOf("scene_kind" to "builtin", "scene" to "baby"), StatEvent.sceneParams(SceneRef.BuiltIn("BABY"), listing))
    }

    // The scene is also the Analytics user property "scene" (Stats.sceneInUse): GA caps its value at 36 characters
    @Test
    fun everySceneFitsAUserProperty() {
        val refs = SceneChoice.entries.map { it.ref } + SceneRef.Lab("a-long-test-scene-id-that-goes-on-and-on") +
            SceneRef.Installed("secret-local-id-1234")
        for (ref in refs) for (fromMarket in listOf(false, true)) {
            val value = StatEvent.sceneKey(ref, fromMarket)
            assertTrue(value, gaName.matches(value) && value.length <= 36)
            assertFalse(value, value.contains("secret"))
        }
    }

    @Test
    fun screenNamesCarryNoIds() {
        val routes = listOf(
            Route.Home, Route.Scenes, Route.Settings, Route.Record, Route.Market,
            Route.Welcome, Route.Pick, Route.Accessibility(true), Route.Accessibility(false),
            Route.Make(), Route.Make(remaking = "secret", yourAi = true, fromListing = "secret"),
            Route.Redo("secret"), Route.Limits(open = "com.secret.app"), Route.SceneDetail(SceneRef.Installed("secret-local-id-1234")),
            Route.BlockEditor("com.secret.app", 30, shared = false), Route.MarketScene("secret"),
            Route.About, Route.Talk,
        )
        val names = routes.map(::screenName) + BLOCK_SCREEN
        for (n in names) {
            assertTrue(n, Regex("[a-z_]{1,40}").matches(n))
            assertFalse(n, n.contains("secret"))
        }
        assertEquals("about", screenName(Route.About))
        assertEquals("talk", screenName(Route.Talk))
        assertEquals("make_your_ai", screenName(Route.Make(yourAi = true)))
        assertEquals("onboarding_access", screenName(Route.Accessibility(true)))
    }

    @Test
    fun loggingBeforeStartDoesNothing() {
        // As in every other JVM test: Stats.start never ran, so these must not reach Firebase or throw
        Stats.log(StatEvent.SceneReady)
        Stats.screen("home", "MainActivity")
        Stats.error("test", RuntimeException("boom"))
        Stats.key("scene", "baby")
    }

    @Test
    fun aNonFatalKeepsClassesAndStacksButNoMessages() {
        val root = java.io.FileNotFoundException("/data/block_screens/com.secret.app/photo.jpg")
        val wrapped = IllegalStateException("scene.json: secret words", root)
        val sent = Stats.scrub("design load failed", wrapped)

        assertEquals("design load failed: java.lang.IllegalStateException", sent.message)
        assertEquals("caused by: java.io.FileNotFoundException", sent.cause?.message)
        assertTrue(sent.stackTrace.contentEquals(wrapped.stackTrace))
        assertTrue(sent.cause!!.stackTrace.contentEquals(root.stackTrace))
        var t: Throwable? = sent
        while (t != null) {
            assertFalse(t.toString(), t.toString().contains("secret"))
            t = t.cause
        }
    }

    @Test
    fun aLongCauseChainIsCut() {
        var e: Throwable = RuntimeException("0")
        repeat(50) { e = RuntimeException("x", e) }
        var depth = 0
        var t: Throwable? = Stats.scrub("deep", e)
        while (t != null) { depth++; t = t.cause }
        assertTrue("depth $depth", depth <= 9)
    }
}
