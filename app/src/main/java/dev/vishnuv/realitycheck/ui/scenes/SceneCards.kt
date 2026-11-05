package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.cloud.canRedo
import dev.vishnuv.realitycheck.market.LISTED_DELETE_COPY
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.KitStyle

// What the phone knows about an installed scene beyond its pack: whether Our AI made it here, in what style, what
// it cost, and whether a remake is running. Only a scene this phone made has any.
data class SceneFacts(
    val localId: String,
    val ourAi: Boolean,
    val style: KitStyle?,
    val paid: Int?,
    val canFix: Boolean,
    val remakeRunning: Boolean,
)

// linked: the scene has a job here. A linked scene whose job couldn't be read is still Our AI's, with no style or price.
fun sceneFacts(localId: String, job: SceneJob?, linked: Boolean, remakeRunning: Boolean, nowMillis: Long): SceneFacts =
    SceneFacts(
        localId = localId,
        ourAi = linked,
        style = if (linked) job?.let { j -> KitStyle.entries.firstOrNull { it.name == j.style } } else null,
        paid = if (linked) job?.price else null,
        canFix = canRedo(job, localId.takeIf { linked }, nowMillis),
        remakeRunning = remakeRunning,
    )

enum class SceneGroup { YOURS, BUILT_IN }

data class SceneCard(
    val ref: SceneRef,
    val name: String,
    // The line under the name
    val kind: String,
    val group: SceneGroup,
    val inUse: Boolean,
    // Has a detail screen (Frames shown, share, delete); the built-in scenes have none
    val hasOptions: Boolean,
)

private val BUILT_IN_ORDER = listOf(SceneChoice.BABY, SceneChoice.CAT, SceneChoice.DOG, SceneChoice.BUNNY, SceneChoice.PANDA, SceneChoice.CAR)

private fun frames(n: Int) = if (n == 1) "1 frame" else "$n frames"

// The user's scenes first (packs, then test scenes), then the built-in ones
fun sceneCards(
    current: SceneRef,
    packs: List<InstalledPack>,
    packFrames: Map<String, FrameRange>,
    labScenes: List<LabScene>,
    facts: Map<String, SceneFacts>,
): List<SceneCard> {
    val yours = packs.map { pack ->
        val ref = SceneRef.Installed(pack.localId)
        val range = packFrames[pack.localId]
        val style = facts[pack.localId]?.style
        val kind = when {
            range == null -> "Your scene"
            style != null -> "${style.label} · ${frames(range.frames)}"
            else -> frames(range.frames)
        }
        SceneCard(ref, pack.manifest.name, kind, SceneGroup.YOURS, ref == current, hasOptions = true)
    } + labScenes.map { lab ->
        val ref = SceneRef.Lab(lab.id)
        SceneCard(ref, lab.name, "Test scene · ${frames(lab.range.frames)}", SceneGroup.YOURS, ref == current, hasOptions = true)
    }
    val builtIn = BUILT_IN_ORDER.map { choice ->
        SceneCard(choice.ref, choice.label, "Built in", SceneGroup.BUILT_IN, choice.ref == current, hasOptions = false)
    }
    return yours + builtIn
}

// The carousel opens on the scene in use
fun startPage(cards: List<SceneCard>): Int = cards.indexOfFirst { it.inUse }.coerceAtLeast(0)

// The scene's detail screen says more: where it came from
fun detailKind(card: SceneCard, facts: SceneFacts?): String =
    if (facts?.ourAi == true) "${card.kind} · made with Our AI" else card.kind

data class DeleteCopy(val title: String, val text: String)

// listed: the scene has a live listing, which the delete takes out of the market first
fun deleteCopy(name: String, facts: SceneFacts?, listed: Boolean = false): DeleteCopy {
    val lost = when {
        facts?.ourAi != true -> ""
        facts.paid == null -> ", and the credits it cost don't come back"
        facts.paid == 1 -> ", and the 1 credit it cost doesn't come back"
        else -> ", and the ${facts.paid} credits it cost don't come back"
    }
    val remake = if (facts?.remakeRunning == true) " The remake still being made for it won't arrive, and its credits don't come back either." else ""
    val market = if (listed) " $LISTED_DELETE_COPY" else ""
    return DeleteCopy("Delete $name?", "This can't be undone$lost.$remake$market")
}
