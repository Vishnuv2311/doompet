package dev.vishnuv.realitycheck.ui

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
        Route.Welcome,
        Route.Pick,
        Route.Accessibility(true),
        Route.Accessibility(false),
        Route.Record,
    )

    @Test fun roundTrips() {
        for (route in routes) assertEquals(route, Route.decode(route.encode()))
    }

    @Test fun idsWithTheSeparatorAndOtherOddCharacters() {
        for (id in listOf("a|b", "|", "||x", "100%", "=", "sp ace", "é|☃", "make|1|0")) {
            assertEquals(Route.Make(id, true), Route.decode(Route.Make(id, true).encode()))
            assertEquals(Route.Redo(id), Route.decode(Route.Redo(id).encode()))
        }
    }

    @Test fun nullRemakingStaysNull() {
        assertEquals(null, (Route.decode(Route.Make(null, true).encode()) as Route.Make).remaking)
    }

    @Test fun unknownOrMalformedIsHome() {
        for (s in listOf("", "nope", "make", "make|x|1", "make||2", "make||1|extra", "redo", "redo|a|b", "redo|%zz", "scenes|x", "HOME", "accessibility", "accessibility|2", "welcome|x", "record|x")) {
            assertEquals(s, Route.Home, Route.decode(s))
        }
    }
}
