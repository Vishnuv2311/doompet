package dev.vishnuv.realitycheck.scene.living

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// A living scene's recipe: the data the renderer plays, chosen per victim by the AI and checked by code.
// Ported from the Motion Lab (tools/motion-lab/template.html, BASE and fromAi). Points are fractions of
// the widget square, y down.

// How recipes are read and written: an unknown key is an error, not something to skip silently
val livingJson = Json { ignoreUnknownKeys = false; encodeDefaults = false }

@Serializable
data class Pt(val x: Float, val y: Float)

enum class Being { CREATURE, OBJECT }
enum class Start { AWAKE, ASLEEP }
enum class ThrowAction { NONE, THROW, SHOOT, DROP, FLICK, SWING }
enum class Facing { LEFT, RIGHT, UP_RIGHT, UP_LEFT, FRONT }
enum class Tip { UP, DOWN, LEFT, RIGHT, UP_RIGHT, UP_LEFT, DOWN_RIGHT, DOWN_LEFT }
enum class Arrives { THROW_ARC, SHOOT, DROP, SLIDE_IN, FLY_IN, PUNCH_IN, ZAP }
enum class Then { AUTO, BOUNCE, SWALLOW, FLY_OFF, RETRACT, VANISH }
enum class Burst { NONE, DUST, SPARKS, FEATHERS, STARS, SWEAT }
enum class DamageKind { NONE, STING, BUMP, BRUISE, SCRATCH, DENT, CRACK, SCORCH, SPLAT, WET, STAIN, HOLE }
enum class StaysMode { NONE, STICK, ANCHOR, STACK_TOP, STACK_SIDE, PILE, SCATTER }
enum class IdleMove { NONE, VIBRATE, BREATHE, BOB, FLOAT, TALK, WAG, LOOK, NOD }
enum class HurtMove { NONE, PANT, WOBBLE, SHIVER, SAG, SPUTTER }
enum class DeadMove { STILL, ROCK, TWITCH, FAINT, SPUTTER }
enum class Effect { NONE, EXHAUST, WISP, SWEAT, GLOW, DIZZY, SMOKE, STEAM, TEARS }
enum class BodyChange { NONE, SINK, INFLATE, SHRINK, TILT }
enum class Colour { NONE, SOOT, GREY, BRUISE }
enum class Ending { TIP_OVER, SLUMP, COLLAPSE, FLATTEN, POP, BURY, FLIP }
enum class After { NONE, FLAME, STARS, SMOKE, FLAG, SPARK, TOMBSTONE, GHOST }

@Serializable
data class SleepSpec(val start: Start = Start.AWAKE, val dozesOff: Boolean = true, val zzzFrom: Pt? = null)

// Who or what sends the thrown thing, shown at the edge of the screen doing it
@Serializable
data class ThrowerSpec(val action: ThrowAction, val faces: Facing = Facing.FRONT, val size: Float = 0.45f)

// staysIsThrown: what stays after a hit is the thrown thing itself (arrows sticking), not something else
@Serializable
data class ThrownSpec(
    val arrives: Arrives = Arrives.THROW_ARC,
    val spin: Boolean = true,
    val pointFirst: Boolean = false,
    val tip: Tip = Tip.UP,
    val size: Float = 0.2f,
    val target: Pt? = null,
    val then: Then = Then.AUTO,
    val staysIsThrown: Boolean = false,
)

@Serializable
data class ImpactSpec(
    val burst: Burst = Burst.DUST,
    val afraid: Boolean = true,
    val hitStop: Boolean = true,
    val flash: Boolean = true,
    val shake: Boolean = true,
    val squash: Boolean = true,
)

// kind sets how marks behave (swell, redness, how they add up); the look is the scene's mark image
@Serializable
data class DamageSpec(
    val kind: DamageKind = DamageKind.NONE,
    val where: List<Pt> = emptyList(),
    val color: String? = null,
    val size: Float = 0.18f,
    val swells: Boolean = false,
    val redness: Boolean = false,
)

@Serializable
data class StaysSpec(val mode: StaysMode = StaysMode.NONE, val at: Pt? = null, val size: Float = 0.2f, val cap: Int = 24)

@Serializable
data class IdleSpec(val move: IdleMove = IdleMove.NONE, val speed: Float = 1f, val effect: Effect = Effect.NONE, val at: Pt? = null)

@Serializable
data class HurtSpec(val from: Float = 0.5f, val move: HurtMove = HurtMove.NONE, val effect: Effect = Effect.NONE, val at: Pt? = null)

@Serializable
data class PerReelSpec(
    val body: BodyChange = BodyChange.NONE,
    val amount: Float = 0.5f,
    val at: Pt? = null,
    val colour: Colour = Colour.NONE,
    val smokeFrom: Pt? = null,
)

@Serializable
data class FinaleSpec(val transition: Ending = Ending.COLLAPSE, val then: After = After.NONE, val at: Pt = Pt(0.5f, 0.4f))

@Serializable
data class Recipe(
    val being: Being = Being.OBJECT,
    // It has a face (eyes): only then can it sleep, cry, sweat or breathe
    val face: Boolean = false,
    val sleep: SleepSpec = SleepSpec(),
    val thrower: ThrowerSpec? = null,
    val thrown: ThrownSpec = ThrownSpec(),
    val impact: ImpactSpec = ImpactSpec(),
    val damage: DamageSpec = DamageSpec(),
    val stays: StaysSpec = StaysSpec(),
    val idle: IdleSpec = IdleSpec(),
    val hurt: HurtSpec = HurtSpec(),
    val dead: DeadMove = DeadMove.STILL,
    val perReel: PerReelSpec = PerReelSpec(),
    val finale: FinaleSpec = FinaleSpec(),
    // What the primitives can't show; listed for the user, nothing is made for them
    val needsFrames: List<String> = emptyList(),
)

// Keeps every number in the range the renderer was tested with, whatever the AI or a pack wrote
fun Recipe.clamped(): Recipe = copy(
    sleep = sleep.copy(zzzFrom = sleep.zzzFrom?.clamped()),
    thrower = thrower?.let { it.copy(size = it.size.coerceIn(0.25f, 0.7f)) },
    thrown = thrown.copy(size = thrown.size.coerceIn(0.12f, 0.35f), target = thrown.target?.clamped()),
    damage = damage.copy(size = damage.size.coerceIn(0.1f, 0.3f), where = damage.where.take(MAX_DAMAGE_POINTS).map { it.clamped() }),
    stays = stays.copy(size = stays.size.coerceIn(0.1f, 0.4f), cap = stays.cap.coerceIn(1, 24), at = stays.at?.clamped()),
    idle = idle.copy(speed = idle.speed.coerceIn(0.5f, 2f), at = idle.at?.clamped()),
    hurt = hurt.copy(from = hurt.from.coerceIn(0.3f, 0.8f), at = hurt.at?.clamped()),
    perReel = perReel.copy(amount = perReel.amount.coerceIn(0.2f, 1f), at = perReel.at?.clamped(), smokeFrom = perReel.smokeFrom?.clamped()),
    finale = finale.copy(at = finale.at.clamped()),
)

private fun Pt.clamped() = Pt(x.coerceIn(POINT_MIN, POINT_MAX), y.coerceIn(POINT_MIN, POINT_MAX))

private const val MAX_DAMAGE_POINTS = 4
// Points may sit a little outside the square: a flag or tombstone beside the victim
private const val POINT_MIN = -0.3f
private const val POINT_MAX = 1.4f
