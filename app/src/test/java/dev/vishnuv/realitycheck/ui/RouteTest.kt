package dev.vishnuv.realitycheck.ui

import dev.vishnuv.realitycheck.scene.SceneRef
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteTest {
    private val routes = listOf(
        Route.Home,
        Route.Scenes,
        Route.Settings,
        Route.Make(),
        Route.Make(remaking = null, yourAi = true),
        Route.Make(remaking = "a1b2", yourAi = false),
        Route.Make(remaking = "a1b2", yourAi = true),
        Route.Make(remaking = ""),
        Route.Redo("c3d4"),
        Route.SceneKit,
        Route.About,
        Route.Talk,
        Route.Welcome,
        Route.Pick,
        Route.Accessibility(true),
        Route.Accessibility(false),
        Route.Accessibility(false, stopped = true),
        Route.Record,
        Route.Limits(),
        Route.Limits("com.instagram.android"),
        Route.Limits(""),
        Route.Limits("com.instagram.android", askAccess = true),
        Route.Limits(null, askAccess = true),
        Route.SceneDetail(SceneRef.Installed("a1b2c3d4")),
        Route.BlockEditor("com.instagram.android", limitToSave = null, shared = false),
        Route.BlockEditor("com.instagram.android", limitToSave = 45, shared = false),
        Route.BlockEditor("com.google.android.youtube", limitToSave = 30, shared = true),
        Route.Market,
        Route.MarketScene("L1"),
        Route.Make(fromListing = "L1"),
        Route.Make(remaking = "x", yourAi = true, fromListing = "L1"),
    )

    @Test fun roundTrips() {
        for (route in routes) assertEquals(route, Route.decode(route.encode()))
    }

    @Test fun idsWithTheSeparatorAndOtherOddCharacters() {
        for (id in listOf("a|b", "|", "||x", "100%", "=", "sp ace", "é|☃", "make|1|0")) {
            assertEquals(Route.Make(id, true), Route.decode(Route.Make(id, true).encode()))
            assertEquals(Route.Redo(id), Route.decode(Route.Redo(id).encode()))
            assertEquals(Route.Limits(id), Route.decode(Route.Limits(id).encode()))
            assertEquals(Route.Limits(id, askAccess = true), Route.decode(Route.Limits(id, askAccess = true).encode()))
            assertEquals(Route.MarketScene(id), Route.decode(Route.MarketScene(id).encode()))
            assertEquals(Route.Make(fromListing = id), Route.decode(Route.Make(fromListing = id).encode()))
        }
    }

    @Test fun marketRoutes() {
        assertEquals(Route.Market, Route.decode(Route.Market.encode()))
        assertEquals(Route.MarketScene("a|b%c"), Route.decode(Route.MarketScene("a|b%c").encode()))
        assertEquals(Route.Home, Route.decode("mscene"))
        assertEquals(Route.Home, Route.decode("market|x"))
        assertEquals(Route.Home, Route.decode("scenekit|x"))
    }

    @Test fun makeFromListing() {
        assertEquals(Route.Make(fromListing = "L1"), Route.decode(Route.Make(fromListing = "L1").encode()))
        assertEquals(
            Route.Make(remaking = "x", yourAi = true, fromListing = "L1"),
            Route.decode(Route.Make(remaking = "x", yourAi = true, fromListing = "L1").encode()),
        )
        // The three-part form saved before fromListing still reads
        assertEquals(Route.Make(), Route.decode("make||0"))
    }

    @Test fun nullRemakingStaysNull() {
        assertEquals(null, (Route.decode(Route.Make(null, true).encode()) as Route.Make).remaking)
    }

    @Test fun sceneRoutes() {
        for (ref in listOf(SceneRef.Installed("a1b2c3d4"), SceneRef.Lab("dog"), SceneRef.BuiltIn("CAT"))) {
            assertEquals(Route.SceneDetail(ref), Route.decode(Route.SceneDetail(ref).encode()))
        }
        assertEquals(Route.Home, Route.decode("scene"))
        assertEquals(Route.Home, Route.decode("scene|a|b"))
    }

    @Test fun unknownOrMalformedIsHome() {
        for (s in listOf("", "nope", "make", "make|x|1", "make||2", "make||1|extra", "redo", "redo|a|b", "redo|%zz", "scenes|x", "HOME", "accessibility", "accessibility|3", "welcome|x", "record|x", "limits", "limits|x", "limits||x", "limits||2", "limits|=a|1|x", "limits|x|1", "blockeditor", "blockeditor|com.a.b|x|0", "blockeditor|com.a.b||2", "blockeditor||5|0", "blockeditor|com.a.b|0|0", "blockeditor|com.a.b|5|0|x", "mscene", "mscene|", "market|x", "make||0|x", "make||0|=a|b")) {
            assertEquals(s, Route.Home, Route.decode(s))
        }
    }

    // A back stack saved by the build before askAccess still reads
    @Test fun limitsWithoutTheAccessFlag() {
        assertEquals(Route.Limits(), Route.decode("limits|"))
        assertEquals(Route.Limits("com.instagram.android"), Route.decode("limits|=com.instagram.android"))
    }

    @Test fun leavingTheEditorAfterSavingALimitAsksForAccess() {
        val pkg = "com.instagram.android"
        val editor = Route.BlockEditor(pkg, limitToSave = 30, shared = false)
        assertEquals(listOf(Route.Home, Route.Limits(pkg, askAccess = true)), leaveBlockEditor(listOf(Route.Home, Route.Limits(), editor), pkg, askAccess = true))
        assertEquals(listOf(Route.Home, Route.Limits(pkg, askAccess = true)), leaveBlockEditor(listOf(Route.Home, editor), pkg, askAccess = true))
        // Closed or saved without a limit: nothing to ask
        assertEquals(listOf(Route.Home, Route.Limits(pkg)), leaveBlockEditor(listOf(Route.Home, Route.Limits(), editor), pkg, askAccess = false))
    }

    @Test fun anAddedSceneLeavesTheBuilderScreens() {
        val make = Route.Make(yourAi = true)
        assertEquals(listOf(Route.Home, Route.Scenes), leaveBuilder(listOf(Route.Home, Route.Scenes, make, Route.SceneKit)))
        assertEquals(listOf(Route.Home, Route.Scenes), leaveBuilder(listOf(Route.Home, Route.Scenes, make)))
        assertEquals(listOf(Route.Home), leaveBuilder(listOf(Route.Home, make, Route.SceneKit)))
        // Whatever isn't the builder stays, and the stack is never left empty
        assertEquals(listOf(Route.Home, Route.Scenes), leaveBuilder(listOf(Route.Home, Route.Scenes)))
        assertEquals(listOf(Route.Home), leaveBuilder(listOf(make)))
    }

    @Test fun leavingTheEditorReopensTheSheetBelowIt() {
        val pkg = "com.instagram.android"
        val editor = Route.BlockEditor(pkg, limitToSave = 30, shared = false)
        // Pushed above Limits: the Limits entry becomes the one that opens this app's sheet, no second Limits
        assertEquals(listOf(Route.Home, Route.Limits(pkg)), leaveBlockEditor(listOf(Route.Home, Route.Limits(), editor), pkg, askAccess = false))
        assertEquals(listOf(Route.Home, Route.Limits(pkg)), leaveBlockEditor(listOf(Route.Home, Route.Limits("com.other.app"), editor), pkg, askAccess = false))
        // Below it is something else: Limits is pushed
        assertEquals(listOf(Route.Home, Route.Limits(pkg)), leaveBlockEditor(listOf(Route.Home, editor), pkg, askAccess = false))
        assertEquals(listOf(Route.Limits(pkg)), leaveBlockEditor(listOf(editor), pkg, askAccess = false))
        val result = leaveBlockEditor(listOf(Route.Home, Route.Limits(), editor), pkg, askAccess = false)
        assertEquals(1, result.count { it is Route.Limits })
    }

    @Test fun aboutAndTalkRoutesRoundTrip() {
        assertEquals(Route.About, Route.decode(Route.About.encode()))
        assertEquals(Route.Talk, Route.decode(Route.Talk.encode()))
        assertEquals("about", Route.About.encode())
        assertEquals("talk", Route.Talk.encode())
        assertEquals(Route.Home, Route.decode("about|x"))
        assertEquals(Route.Home, Route.decode("talk|x"))
    }
}
