package dev.vishnuv.realitycheck.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether [ReelService] is connected in this process now. Android keeps a service in `enabled_accessibility_services`
 * after it crashes or the phone stops it, so the setting alone can read "on" while nothing watches. Android may
 * reconnect it automatically; if it stays disconnected, the UI offers an off/on restart. The app, the widget and
 * the service share one process; this resets with it.
 */
object ServiceLink {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    fun onConnected() {
        _connected.value = true
    }

    fun onDisconnected() {
        _connected.value = false
    }
}
