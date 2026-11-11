package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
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
)

// The baby, then the old pets and the car (unlisted), then the frame scenes in the owner's order
private val BUILT_IN_ORDER = listOf(
    SceneChoice.BABY, SceneChoice.CAT, SceneChoice.DOG, SceneChoice.BUNNY, SceneChoice.PANDA, SceneChoice.CAR,
    SceneChoice.WET_CAT, SceneChoice.DUCKLING, SceneChoice.STUNG_DOG, SceneChoice.BRAIN,
)

// The app lists five scenes, and the rest are in the market (owner's decision, 2026-11-10). These stay only for
// whoever already uses one, and the cat is still the fallback.
private val UNLISTED = setOf(SceneChoice.CAT, SceneChoice.DOG, SceneChoice.BUNNY, SceneChoice.PANDA, SceneChoice.CAR)

private fun frames(n: Int) = if (n == 1) "1 frame" else "$n frames"

// The user's scenes first (packs, then test scenes), then the built-in ones. An unlisted built-in shows, in its old
// place, while it is in use or is [keep] (the one in use when the row opened, so picking another doesn't move the row)
fun sceneCards(
    current: SceneRef,
    packs: List<InstalledPack>,
    packFrames: Map<String, FrameRange>,
    labScenes: List<LabScene>,
    facts: Map<String, SceneFacts>,
    keep: SceneRef? = null,
): List<SceneCard> {
    val yours = packs.map { pack ->
        val ref = SceneRef.Installed(pack.localId)
        val range = packFrames[pack.localId]
        val style = facts[pack.localId]?.style
        val kind = when {
            range == null -> str(R.string.builder_your_scene)
            style != null -> "${style.label} · ${frames(range.frames)}"
            else -> frames(range.frames)
        }
        SceneCard(ref, pack.manifest.name, kind, SceneGroup.YOURS, ref == current)
    } + labScenes.map { lab ->
        val ref = SceneRef.Lab(lab.id)
        SceneCard(ref, lab.name, str(R.string.scene_cards_test_scene, frames(lab.range.frames)), SceneGroup.YOURS, ref == current)
    }
    val builtIn = BUILT_IN_ORDER.filter { it !in UNLISTED || it.ref == current || it.ref == keep }.map { choice ->
        SceneCard(choice.ref, choice.label, str(R.string.scene_carousel_built_in), SceneGroup.BUILT_IN, choice.ref == current)
    }
    return yours + builtIn
}

// The picked scene is a pack the screens' list doesn't hold yet: it was installed somewhere that doesn't list packs
// (the market's Use it)
fun pickedPackMissing(picked: SceneRef, packs: List<InstalledPack>): Boolean =
    picked is SceneRef.Installed && packs.none { it.localId == picked.localId }

// The carousel opens on the scene just looked at on its page, else on the scene in use
fun startPage(cards: List<SceneCard>, focus: SceneRef? = null): Int =
    cards.indexOfFirst { it.ref == focus }.takeIf { it >= 0 } ?: cards.indexOfFirst { it.inUse }.coerceAtLeast(0)

enum class CardTap { OPEN, SLIDE }

// A tap never changes the scene in use: the centred card opens its page, any other comes to the centre
fun cardTap(page: Int, centred: Int): CardTap = if (page == centred) CardTap.OPEN else CardTap.SLIDE

// Whether Use this scene and Try and change go one above the other: side by side, each label needs about 380 dp of
// screen at normal font size, and a button's label doesn't wrap
fun stackSceneButtons(widthDp: Float, fontScale: Float): Boolean = widthDp / fontScale < 380f

// Where each of n evenly spaced stages starts, as a fraction of the daily limit (SceneLogic's stageFor)
fun evenStages(n: Int): List<Float> = if (n <= 1) listOf(0f) else List(n) { it / (n - 1).toFloat() }

// Which stage a count is in, given where the stages start
fun stageIndex(starts: List<Float>, count: Int, limit: Int): Int {
    val l = limit.coerceAtLeast(1)
    if (starts.isEmpty()) return 0
    if (count >= l) return starts.lastIndex
    val f = count.toFloat() / l
    return starts.indexOfLast { it <= f }.coerceAtLeast(0)
}

// What "Use this scene" can take back
data class PickUndo(val previous: SceneRef, val picked: SceneRef)

fun pickUndo(before: SceneRef?, picked: SceneRef): PickUndo? =
    before?.takeIf { it != picked }?.let { PickUndo(it, picked) }

// The scene's detail screen says more: where it came from
fun detailKind(card: SceneCard, facts: SceneFacts?): String =
    if (facts?.ourAi == true) str(R.string.scene_cards_made_with_our_ai, card.kind) else card.kind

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
    return DeleteCopy(str(R.string.scene_cards_delete, name), str(R.string.scene_cards_this_can_t_be_undone, lost, remake, market))
}
