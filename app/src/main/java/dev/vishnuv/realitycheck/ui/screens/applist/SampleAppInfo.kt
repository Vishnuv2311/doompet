package dev.vishnuv.realitycheck.ui.screens.applist

import dev.vishnuv.realitycheck.data.model.AppInfo

val sampleAppInfo = listOf(
    AppInfo(
        name = "App 1",
        packageName = "com.app1",
        usageTimeMillis = 1000 * 60 * 60,
        limitMinutes = 60,
        isTrackingEnabled = true
    ),
    AppInfo(
        name = "App 2",
        packageName = "com.app2",
        usageTimeMillis = 1000 * 60 * 30,
        limitMinutes = null,
        isTrackingEnabled = false
    ),
    AppInfo(
        name = "App 3",
        packageName = "com.app3",
        usageTimeMillis = 1000 * 60 * 120,
        limitMinutes = 90,
        isTrackingEnabled = true
    ),
)
