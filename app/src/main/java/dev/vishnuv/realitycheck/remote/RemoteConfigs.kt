package dev.vishnuv.realitycheck.remote

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.reel.DetectorConfig
import dev.vishnuv.realitycheck.stats.Stats
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The two Firestore documents the server uses to steer apps already installed: config/app (the update floor)
 * and config/detectors (view ids and labels). Each is cached as JSON in filesDir/remote, so the last answer
 * holds offline and from the first moment after a restart. Refreshed by DailyCheck and when the app opens,
 * at most every [MIN_REFRESH_MS]. A failed refresh keeps what was cached.
 */
@Singleton
class RemoteConfigs @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir = File(context.filesDir, "remote")

    private val _app = MutableStateFlow(AppConfig.parse(cached(APP)))
    val app: StateFlow<AppConfig> = _app

    private val _detectors = MutableStateFlow(DetectorConfig.parse(cached(DETECTORS)))
    val detectors: StateFlow<DetectorConfig> = _detectors

    @Volatile private var lastRead = 0L // the last refresh that read both documents
    @Volatile private var lastTry = 0L

    /** Fetches both documents from the server. [force] skips the spacing; the daily job uses it. */
    suspend fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!refreshDue(now, lastRead, lastTry, force, blocked = _app.value.mustUpdate(BuildConfig.VERSION_CODE))) return
        lastTry = now
        val app = fetch(APP)?.also { _app.value = AppConfig.parse(it) }
        val detectors = fetch(DETECTORS)?.also { _detectors.value = DetectorConfig.parse(it) }
        // Only a full read waits the long spacing: the service's process can live for days, and an offline
        // open shouldn't keep it on stale view ids for 6 h
        if (app != null && detectors != null) lastRead = now
    }

    // A missing document is an answer too (no floor, built-in detectors): cached as empty
    private suspend fun fetch(name: String): Map<String, Any?>? = try {
        val snap = withTimeout(FETCH_TIMEOUT_MS) {
            FirebaseFirestore.getInstance().collection("config").document(name).get(Source.SERVER).await()
        }
        val data = snap.data ?: emptyMap()
        withContext(Dispatchers.IO) { save(name, data) }
        data
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Offline is normal; anything else is worth seeing
        if (e !is com.google.firebase.firestore.FirebaseFirestoreException || e.code != com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE) {
            Stats.error("remote config not read", e)
        }
        null
    }

    private fun cached(name: String): Map<String, Any?>? = try {
        File(dir, "$name.json").takeIf { it.exists() && it.length() < MAX_FILE }?.readText()
            ?.let { (fromJson(Json.parseToJsonElement(it)) as? Map<*, *>)?.mapKeys { (k, _) -> k.toString() } }
    } catch (e: Exception) {
        null
    }

    private fun save(name: String, data: Map<String, Any?>) {
        dir.mkdirs()
        val tmp = File(dir, "$name.json.tmp")
        tmp.writeText(toJson(data).toString())
        tmp.renameTo(File(dir, "$name.json"))
    }

    private companion object {
        const val APP = "app"
        const val DETECTORS = "detectors"
        const val FETCH_TIMEOUT_MS = 15_000L
        const val MAX_FILE = 64 * 1024L
    }
}

internal const val MIN_REFRESH_MS = 6 * 60 * 60 * 1000L
internal const val RETRY_AFTER_MS = 5 * 60 * 1000L
internal const val BLOCKED_REFRESH_MS = 60 * 1000L

// Spaced from the last full read, and a failed try is retried after a few minutes (not on every open). [blocked]: the
// update screen shows (below config/app's floor), so a floor set by mistake and corrected is read within a minute, not 6 h.
internal fun refreshDue(now: Long, lastRead: Long, lastTry: Long, force: Boolean, blocked: Boolean = false): Boolean =
    force || (blocked && now - lastTry >= BLOCKED_REFRESH_MS) || (now - lastRead >= MIN_REFRESH_MS && now - lastTry >= RETRY_AFTER_MS)

// Firestore values (strings, numbers, booleans, lists, maps) to JSON and back; anything else is dropped
internal fun toJson(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
    is List<*> -> JsonArray(v.map(::toJson))
    else -> JsonNull
}

internal fun fromJson(e: JsonElement): Any? = when (e) {
    is JsonNull -> null
    is JsonObject -> e.mapValues { (_, x) -> fromJson(x) }
    is JsonArray -> e.map(::fromJson)
    is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.longOrNull ?: e.doubleOrNull
}
