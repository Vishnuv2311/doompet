package dev.vishnuv.realitycheck.remote

/**
 * config/app in Firestore: what the server can tell every installed copy of the app (docs/remote-config.md).
 *
 * [minVersion]: a versionCode below it can't carry on (a server change broke it, or it has a bad bug). The app
 * shows only "Update DoomPet" until it is updated. 0 means no floor.
 * [nudgeVersion]: a versionCode below it is asked once, gently, to update when Play has one ready. 0 means never.
 * [repoUrl]: where the About screen's "Read the code" card goes; only a https://github.com/ address with a path.
 */
data class AppConfig(
    val minVersion: Int = 0,
    val nudgeVersion: Int = 0,
    val repoUrl: String = DEFAULT_REPO_URL,
) {
    fun mustUpdate(versionCode: Int) = versionCode < minVersion

    fun shouldNudge(versionCode: Int) = versionCode < nudgeVersion

    companion object {
        // A bad value counts as 0, so a typo on the server can never lock everyone out by accident
        // beyond what the number itself says
        fun parse(doc: Map<String, Any?>?): AppConfig = AppConfig(
            minVersion = doc?.get("minVersion").asVersion(),
            nudgeVersion = doc?.get("nudgeVersion").asVersion(),
            repoUrl = (doc?.get("repoUrl") as? String)?.takeIf(::isGithubAddress) ?: DEFAULT_REPO_URL,
        )

        const val DEFAULT_REPO_URL = "https://github.com/Vishnuv2311/RealityCheck"

        private const val GITHUB = "https://github.com/"

        private fun isGithubAddress(s: String) = s.startsWith(GITHUB) && s.length > GITHUB.length

        private fun Any?.asVersion(): Int = when (this) {
            is Long -> this
            is Int -> toLong()
            is Double -> if (this % 1.0 == 0.0) toLong() else 0L
            else -> 0L
        }.takeIf { it in 0..MAX_VERSION }?.toInt() ?: 0

        // Play's own ceiling for a versionCode
        private const val MAX_VERSION = 2_100_000_000L
    }
}
