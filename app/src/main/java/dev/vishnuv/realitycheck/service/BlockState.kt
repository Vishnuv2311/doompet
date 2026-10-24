package dev.vishnuv.realitycheck.service

import kotlinx.coroutines.flow.MutableStateFlow

// Package currently covered by the App Limits block overlay; Doom Scroll stays out of its way
object BlockState {
    val blockedPackage = MutableStateFlow<String?>(null)
}
