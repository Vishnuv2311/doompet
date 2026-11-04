package dev.vishnuv.realitycheck.cloud

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class SceneReportTest {
    // functions/src/reports.ts refuses anything else
    @Test fun reasonsMatchTheServer() = assertEquals(
        listOf("sexual", "violent", "hate", "real_person", "copied", "other"),
        ReportReason.entries.map { it.wire },
    )

    @Test fun sentWhenTheServerTakesIt() = runTest {
        var sent: ReportReason? = null
        assertEquals(ReportState.Sent, sendReport(ReportReason.HATE) { sent = it })
        assertEquals(ReportReason.HATE, sent)
    }

    @Test fun failureGoesBackToTheReasons() = runTest {
        assertEquals(ReportState.Choosing(failed = true), sendReport(ReportReason.OTHER) { error("offline") })
    }

    // No kotlin-test here, so assertFailsWith by hand
    @Test fun cancellingIsNotAFailure() = runTest {
        try {
            sendReport(ReportReason.OTHER) { throw CancellationException() }
            fail("Expected a CancellationException")
        } catch (_: CancellationException) {
        }
    }
}
