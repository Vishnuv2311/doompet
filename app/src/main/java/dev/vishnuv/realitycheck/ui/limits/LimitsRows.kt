package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.data.AppLimit
import dev.vishnuv.realitycheck.limits.InstalledApp

// One row per installed app that can be limited. [used] is null without usage access. A limit for an app
// that's no longer installed gets no row; its table row stays.
fun rowsOf(
    installed: List<InstalledApp>,
    used: Map<String, Long>?,
    limits: List<AppLimit>,
    exempt: Set<String>,
): List<AppRow> {
    val minutes = limits.associate { it.packageName to it.minutes }
    return installed
        .filter { it.packageName !in exempt }
        .map { AppRow(it.packageName, it.label, used?.let { u -> u[it.packageName] ?: 0L }, minutes[it.packageName]) }
}
