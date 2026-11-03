package dev.vishnuv.realitycheck.data

// Whether the app follows the phone's light or dark setting, or is always one of them
enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun decode(raw: String?): ThemeMode = entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}
