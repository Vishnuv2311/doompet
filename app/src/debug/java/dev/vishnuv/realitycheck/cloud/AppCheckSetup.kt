package dev.vishnuv.realitycheck.cloud

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

// Debug builds aren't from Play, so they use the debug provider. Its token is printed to logcat on first
// use ("DebugAppCheckProvider"); add it in Firebase console > App Check > Manage debug tokens.
object AppCheckSetup {
    fun install() = FirebaseAppCheck.getInstance().installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
}
