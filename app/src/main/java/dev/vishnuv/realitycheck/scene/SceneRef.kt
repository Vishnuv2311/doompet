package dev.vishnuv.realitycheck.scene

// The picked scene as stored in settings: a built-in scene's name, or "pack:<local id>"
sealed interface SceneRef {
    fun encode(): String

    data class BuiltIn(val name: String) : SceneRef {
        override fun encode() = name
    }

    data class Installed(val localId: String) : SceneRef {
        override fun encode() = PACK + localId
    }

    companion object {
        val DEFAULT: SceneRef = BuiltIn("CAT")
        private const val PACK = "pack:"
        private val LOCAL_ID = Regex("""[A-Za-z0-9-]{8,64}""")
        private val NAME = Regex("""[A-Z_]{1,32}""")

        fun decode(value: String?): SceneRef = when {
            value == null -> DEFAULT
            value.startsWith(PACK) -> value.removePrefix(PACK).takeIf(LOCAL_ID::matches)?.let(::Installed) ?: DEFAULT
            NAME.matches(value) -> BuiltIn(value)
            else -> DEFAULT
        }
    }
}
