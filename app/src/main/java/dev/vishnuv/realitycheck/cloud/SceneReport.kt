package dev.vishnuv.realitycheck.cloud

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import kotlin.coroutines.cancellation.CancellationException

// Reporting a scene Our AI made, which Play requires of an app that makes AI content. The server only records it;
// see docs/scene-reports.md. wire is what functions/src/reports.ts accepts.
enum class ReportReason(val wire: String, val label: String) {
    SEXUAL("sexual", str(R.string.scene_report_sexual_content)),
    VIOLENT("violent", str(R.string.scene_report_far_too_violent_or_gory)),
    HATE("hate", str(R.string.scene_report_hate_or_bullying)),
    REAL_PERSON("real_person", str(R.string.scene_report_shows_a_real_person_or)),
    COPIED("copied", str(R.string.scene_report_copied_from_someone_else)),
    OTHER("other", str(R.string.scene_report_something_else)),
}

sealed interface ReportState {
    data class Choosing(val failed: Boolean = false) : ReportState
    data class Sending(val reason: ReportReason) : ReportState
    data object Sent : ReportState
}

val REPORT_FAILED: String get() = str(R.string.scene_report_couldn_t_send_it_check)

suspend fun sendReport(reason: ReportReason, send: suspend (ReportReason) -> Unit): ReportState =
    try {
        send(reason)
        ReportState.Sent
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        ReportState.Choosing(failed = true)
    }
