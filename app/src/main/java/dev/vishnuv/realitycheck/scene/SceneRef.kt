package dev.vishnuv.realitycheck.scene

// The picked scene as stored in settings: a built-in scene's name, "pack:<local id>", or "lab:<id>" for a
// frame test scene (debug and profile builds only)
sealed interface SceneRef {
    fun encode(): String

    data class BuiltIn(val name: String) : SceneRef {
        override fun encode() = name
    }

    data class Installed(val localId: String) : SceneRef {
        override fun encode() = PACK + localId
    }

    data class Lab(val id: String) : SceneRef {
        override fun encode() = LAB + id
    }

    companion object {
        // The baby (SceneChoice.DEFAULT). Users from before it keep the cat: SettingsRepository.keepOldDefault
        val DEFAULT: SceneRef = BuiltIn("BABY")
        private const val PACK = "pack:"
        private const val LAB = "lab:"
        private val LAB_ID = Regex("""[a-z]{1,32}""")
        private val LOCAL_ID = Regex("""[A-Za-z0-9-]{8,64}""")
        private val NAME = Regex("""[A-Z_]{1,32}""")

        fun decode(value: String?): SceneRef = when {
            value == null -> DEFAULT
            value.startsWith(PACK) -> value.removePrefix(PACK).takeIf(LOCAL_ID::matches)?.let(::Installed) ?: DEFAULT
            value.startsWith(LAB) -> value.removePrefix(LAB).takeIf(LAB_ID::matches)?.let(::Lab) ?: DEFAULT
            NAME.matches(value) -> BuiltIn(value)
            else -> DEFAULT
        }
    }
}
