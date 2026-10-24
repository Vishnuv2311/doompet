package dev.vishnuv.realitycheck.ui.navigation

sealed class Screen(val route: String) {
    object AppList : Screen("app_list")
    object DoomScroll : Screen("doom_scroll")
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
