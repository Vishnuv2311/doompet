package dev.vishnuv.realitycheck.cloud

import kotlin.coroutines.cancellation.CancellationException

// Reporting a scene Our AI made, which Play requires of an app that makes AI content. The server only records it;
// see docs/scene-reports.md. wire is what functions/src/reports.ts accepts.
enum class ReportReason(val wire: String, val label: String) {
    SEXUAL("sexual", "Sexual content"),
    VIOLENT("violent", "Far too violent or gory"),
    HATE("hate", "Hate or bullying"),
    REAL_PERSON("real_person", "Shows a real person or a child"),
    COPIED("copied", "Copied from someone else"),
    OTHER("other", "Something else"),
}

sealed interface ReportState {
    data class Choosing(val failed: Boolean = false) : ReportState
    data class Sending(val reason: ReportReason) : ReportState
    data object Sent : ReportState
}

const val REPORT_FAILED = "Couldn't send it. Check the connection and try again."

suspend fun sendReport(reason: ReportReason, send: suspend (ReportReason) -> Unit): ReportState =
    try {
        send(reason)
        ReportState.Sent
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        ReportState.Choosing(failed = true)
    }
