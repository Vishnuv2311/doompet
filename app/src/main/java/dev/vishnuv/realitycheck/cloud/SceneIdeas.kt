package dev.vishnuv.realitycheck.cloud

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.builder.enoughWords
import dev.vishnuv.realitycheck.util.str
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.tasks.await

// An idea for someone who doesn't know what to make: what its chip says, and what it puts in the words field
data class SceneIdea(val label: String, val words: String)

private const val MAX_LABEL = 60
private const val MAX_WORDS = 500

// config/sceneIdeas, which the server rewrites every day. Untrusted: a bad entry is dropped.
fun parseSceneIdeas(data: Map<String, Any?>?): List<SceneIdea> =
    (data?.get("ideas") as? List<*>).orEmpty().mapNotNull { raw ->
        val idea = raw as? Map<*, *> ?: return@mapNotNull null
        val label = (idea["label"] as? String)?.trim().orEmpty()
        val words = (idea["words"] as? String)?.trim().orEmpty()
        SceneIdea(label, words).takeIf { label.isNotEmpty() && label.length <= MAX_LABEL && words.length <= MAX_WORDS && enoughWords(words) }
    }.distinct()

// Deals ideas in a random order, each once before any repeats, so "More ideas" keeps showing new ones
class IdeaDeck(private val ideas: List<SceneIdea>, private val random: Random = Random.Default) {
    private val left = ArrayDeque(ideas.shuffled(random))

    fun next(count: Int): List<SceneIdea> {
        val hand = mutableListOf<SceneIdea>()
        repeat(minOf(count, ideas.size)) {
            // Starting over mustn't put one idea on screen twice
            if (left.isEmpty()) left.addAll(ideas.filterNot { it in hand }.shuffled(random))
            hand += left.removeFirst()
        }
        return hand
    }
}

// What's offered until the server's ideas have come, or if they never do
fun builtInIdeas(): List<SceneIdea> = listOf(
    SceneIdea(str(R.string.our_ai_tab_a_snowman_snowballs), str(R.string.our_ai_tab_a_snowman_kids_throw_snowballs)),
    SceneIdea(str(R.string.our_ai_tab_a_birthday_cake_forks), str(R.string.our_ai_tab_a_birthday_cake_forks_stab)),
    SceneIdea(str(R.string.our_ai_tab_a_sandcastle_waves), str(R.string.our_ai_tab_a_sandcastle_waves_crash_into)),
    SceneIdea(str(R.string.our_ai_tab_a_jelly_spoons), str(R.string.our_ai_tab_a_jelly_spoons_dig_into)),
)

@Singleton
class SceneIdeas @Inject constructor() {
    // What this phone last read, at once; empty the first time
    suspend fun cached(): List<SceneIdea> = read(Source.CACHE)

    // Empty when offline
    suspend fun fresh(): List<SceneIdea> = read(Source.SERVER)

    private suspend fun read(source: Source): List<SceneIdea> = try {
        parseSceneIdeas(FirebaseFirestore.getInstance().collection("config").document("sceneIdeas").get(source).await().data)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}
