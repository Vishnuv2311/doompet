package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.ui.Route
import dev.vishnuv.realitycheck.ui.decode
import dev.vishnuv.realitycheck.ui.encode
import org.junit.Assert.assertEquals
import org.junit.Test

class MakeItMineTest {
    @Test fun `each way opens Make from the listing`() {
        assertEquals(Route.Make(fromListing = "L1"), MakeItMineWay.OUR_AI.route("L1"))
        assertEquals(Route.Make(fromListing = "L1", pickPhoto = true), MakeItMineWay.OUR_AI_PHOTO.route("L1"))
        assertEquals(Route.Make(yourAi = true, fromListing = "L1"), MakeItMineWay.YOUR_AI.route("L1"))
    }

    @Test fun `asking for the photo happens once, so a restored stack doesn't ask again`() {
        val route = MakeItMineWay.OUR_AI_PHOTO.route("L1")
        assertEquals(Route.Make(fromListing = "L1"), Route.decode(route.encode()))
    }
}
