package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import org.junit.Test

class ShopTest {
    // The same vector is checked on the server (functions/src/test/tags.test.ts)
    @Test fun `account tag matches the server`() {
        assertEquals("904be4aa3b30ce5a080d479ef800c14229f363525c8954cfc92f94a0ceb94d6a", Shop.accountTag("abc"))
    }

    @Test fun `packs match the server's products`() {
        assertEquals(mapOf("credits_5" to 5, "credits_15" to 15, "credits_40" to 40), Shop.PRODUCTS)
    }
}
