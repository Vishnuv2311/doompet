package dev.vishnuv.realitycheck.ui.navigation

sealed class Screen(val route: String) {
    object Onboarding : Screen("onboarding")
    object AppList : Screen("app_list")
    object Stats : Screen("stats")
    object DoomScroll : Screen("doom_scroll")
    object Settings : Screen("settings")
    object Config : Screen("config/{packageName}") {
        fun createRoute(packageName: String) = "config/$packageName"
    }
    object OverlayEditor : Screen("overlay_editor/{packageName}?imageUri={imageUri}") {
        fun createRoute(packageName: String, imageUri: String? = null): String {
            return if (imageUri != null) {
                "overlay_editor/$packageName?imageUri=${android.net.Uri.encode(imageUri)}"
            } else {
                "overlay_editor/$packageName"
            }
        }
    }
}
