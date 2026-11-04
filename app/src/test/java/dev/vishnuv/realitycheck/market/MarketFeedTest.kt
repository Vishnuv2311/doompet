package dev.vishnuv.realitycheck.market

import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.FirebaseFunctionsException.Code
import com.google.firebase.storage.StorageException
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class MarketFeedTest {
    private fun listing(id: String) = Listing(
        id, "n", "", KitStyle.CLAY, 10, 1, listOf(0f), listOf("s"), "p", 1, "abc", "0123456789abcdef", emptyList(), 0, 0,
    )

    private val a = listOf(listing("a"))
    private val b = listOf(listing("b"), listing("c"))

    @Test
    fun `the first list arrives`() {
        assertEquals(MarketFeed.Ready(a, offline = false), nextFeed(MarketFeed.Loading, Result.success(a)))
    }

    @Test
    fun `a failure keeps the loaded list and says offline`() {
        val next = nextFeed(MarketFeed.Ready(a, offline = false), Result.failure(IOException()))
        assertEquals(MarketFeed.Ready(a, offline = true), next)
    }

    @Test
    fun `a failure with nothing loaded is an empty offline list`() {
        assertEquals(MarketFeed.Ready(emptyList(), offline = true), nextFeed(MarketFeed.Loading, Result.failure(IOException())))
    }

    @Test
    fun `a list after a failure is online again and replaces the old one`() {
        val next = nextFeed(MarketFeed.Ready(a, offline = true), Result.success(b))
        assertEquals(MarketFeed.Ready(b, offline = false), next)
    }

    @Test
    fun `two failures in a row keep the list`() {
        val once = nextFeed(MarketFeed.Ready(a, offline = false), Result.failure(IOException()))
        assertEquals(MarketFeed.Ready(a, offline = true), nextFeed(once, Result.failure(IOException())))
    }

    // The library keeps its constructors internal to Kotlin; the compiled class has a public one
    private fun functions(code: Code): FirebaseFunctionsException =
        FirebaseFunctionsException::class.java
            .getConstructor(String::class.java, Code::class.java, Any::class.java)
            .newInstance("x", code, null)
    private fun storage(http: Int) = StorageException.fromExceptionAndHttpCode(IOException("x"), http)!!

    @Test
    fun `a missing file or listing is gone`() {
        assertEquals(MarketError.Gone, marketError(storage(404)))
        assertEquals(MarketError.Gone, marketError(functions(Code.NOT_FOUND)))
    }

    @Test
    fun `a rejected pack is broken`() {
        assertEquals(MarketError.Broken, marketError(PackRejected("bad entry name")))
    }

    @Test
    fun `being signed out is its own answer`() {
        assertEquals(MarketError.SignedOut, marketError(functions(Code.UNAUTHENTICATED)))
        assertEquals(MarketError.SignedOut, marketError(SignedOutException()))
    }

    @Test
    fun `the server's refusals are refused`() {
        for (code in listOf(Code.FAILED_PRECONDITION, Code.RESOURCE_EXHAUSTED, Code.ALREADY_EXISTS, Code.INVALID_ARGUMENT, Code.PERMISSION_DENIED)) {
            assertEquals("for $code", MarketError.Refused, marketError(functions(code)))
        }
    }

    @Test
    fun `anything else is offline`() {
        assertEquals(MarketError.Offline, marketError(IOException()))
        assertEquals(MarketError.Offline, marketError(functions(Code.UNAVAILABLE)))
        assertEquals(MarketError.Offline, marketError(functions(Code.DEADLINE_EXCEEDED)))
        assertEquals(MarketError.Offline, marketError(storage(503)))
        assertEquals(MarketError.Offline, marketError(IllegalStateException()))
    }

    @Test
    fun `an error wrapped in another is still found`() {
        assertEquals(MarketError.Gone, marketError(RuntimeException("wrapped", functions(Code.NOT_FOUND))))
    }

    @Test
    fun `report reasons go over the wire as the server names them`() {
        assertEquals(
            listOf("sexual", "violent", "hate", "real_person", "copied", "other"),
            MarketReportReason.entries.map { it.wire },
        )
    }
}
