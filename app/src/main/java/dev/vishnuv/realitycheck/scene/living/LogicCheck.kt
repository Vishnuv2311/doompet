package dev.vishnuv.realitycheck.scene.living

// Code rules that catch what a model gets wrong about the physical world, run on every recipe (from the
// server and from imported packs). Ported from the lab's logicGuard. Each fix is reported, so the builder
// can say what was changed and why.

enum class Fix {
    NO_FACE_CANT_SLEEP, ASLEEP_STAYS_STILL, NO_FACE_NO_TEARS, NO_FACE_NO_SWEAT, NO_FACE_NO_BREATH,
    NO_FACE_PANT_TO_SAG, NO_FACE_FAINT_TO_STILL, LOCAL_DAMAGE_NO_TINT, FLIES_OFF_CANT_STAY, BOUNCES_TO_PILE,
    SWALLOW_NEEDS_TARGET, DROP_LANDS_ON_TOP, NOT_UPSIDE_DOWN, LYING_SLUMPS,
}

data class Checked(val recipe: Recipe, val fixes: List<Fix>)

// said: the user's own words, the only thing that may ask for an upside-down ending.
// body: the victim's art; without it the rules that need its shape are skipped.
fun checkLogic(recipe: Recipe, said: String, body: BodyShape?): Checked {
    var r = recipe
    val fixes = mutableListOf<Fix>()
    val faceless = r.being == Being.OBJECT && !r.face

    if (faceless && r.sleep.start == Start.ASLEEP) {
        r = r.copy(sleep = r.sleep.copy(start = Start.AWAKE)); fixes += Fix.NO_FACE_CANT_SLEEP
    }
    if (r.sleep.start == Start.ASLEEP && r.idle.move !in STILL_ASLEEP) {
        r = r.copy(idle = r.idle.copy(move = IdleMove.BREATHE)); fixes += Fix.ASLEEP_STAYS_STILL
    }
    if (faceless) {
        if (r.hurt.effect == Effect.TEARS) { r = r.copy(hurt = r.hurt.copy(effect = Effect.NONE)); fixes += Fix.NO_FACE_NO_TEARS }
        if (r.hurt.effect == Effect.SWEAT || r.idle.effect == Effect.SWEAT) {
            r = r.copy(
                hurt = if (r.hurt.effect == Effect.SWEAT) r.hurt.copy(effect = Effect.NONE) else r.hurt,
                idle = if (r.idle.effect == Effect.SWEAT) r.idle.copy(effect = Effect.NONE) else r.idle,
            )
            fixes += Fix.NO_FACE_NO_SWEAT
        }
        if (r.idle.move == IdleMove.BREATHE || r.idle.move == IdleMove.TALK) { r = r.copy(idle = r.idle.copy(move = IdleMove.NONE)); fixes += Fix.NO_FACE_NO_BREATH }
        if (r.hurt.move == HurtMove.PANT) { r = r.copy(hurt = r.hurt.copy(move = HurtMove.SAG)); fixes += Fix.NO_FACE_PANT_TO_SAG }
        if (r.dead == DeadMove.FAINT) { r = r.copy(dead = DeadMove.STILL); fixes += Fix.NO_FACE_FAINT_TO_STILL }
    }

    // Upside down only on request; a wide picture slumps, because tipping it over stands it on end
    val wide = body != null && endAspect(body, r.perReel) >= LYING_ASPECT
    if (r.being == Being.CREATURE && r.finale.transition == Ending.FLIP && !UPSIDE_DOWN.containsMatchIn(said)) {
        r = r.copy(finale = r.finale.copy(transition = if (wide) Ending.SLUMP else Ending.TIP_OVER)); fixes += Fix.NOT_UPSIDE_DOWN
    } else if (r.finale.transition == Ending.TIP_OVER && wide) {
        r = r.copy(finale = r.finale.copy(transition = Ending.SLUMP)); fixes += Fix.LYING_SLUMPS
    }

    // Hits land in spots, so only whole-body causes change the whole body's colour
    if (r.damage.kind != DamageKind.NONE &&
        (r.perReel.colour == Colour.BRUISE || (r.perReel.colour == Colour.SOOT && r.damage.kind != DamageKind.SCORCH))
    ) {
        r = r.copy(perReel = r.perReel.copy(colour = Colour.NONE)); fixes += Fix.LOCAL_DAMAGE_NO_TINT
    }

    val then = resolvedThen(r)
    if (r.thrown.staysIsThrown && r.stays.mode in ON_BODY && (then == Then.FLY_OFF || then == Then.RETRACT)) {
        r = r.copy(stays = r.stays.copy(mode = StaysMode.NONE)); fixes += Fix.FLIES_OFF_CANT_STAY
    }
    if (r.thrown.staysIsThrown && r.stays.mode in STUCK && then == Then.BOUNCE) {
        r = r.copy(stays = r.stays.copy(mode = StaysMode.PILE)); fixes += Fix.BOUNCES_TO_PILE
    }
    if (then == Then.SWALLOW && r.thrown.target == null) {
        r = r.copy(thrown = r.thrown.copy(then = Then.AUTO)); fixes += Fix.SWALLOW_NEEDS_TARGET
    }

    // A dropped thing lands on the first part of the body under it
    if (body != null && r.thrown.arrives == Arrives.DROP && r.thrown.target == null && r.damage.where.isNotEmpty()) {
        var moved = false
        val where = r.damage.where.map { p ->
            val top = body.topAt(p.x)
            if (top == null || p.y <= top + DROP_SLACK) p else Pt(p.x, top + DROP_INSET).also { moved = true }
        }
        if (moved) { r = r.copy(damage = r.damage.copy(where = where)); fixes += Fix.DROP_LANDS_ON_TOP }
    }
    return Checked(r, fixes)
}

// What the thrown thing does after it lands, as the renderer plays it (the lab's afterOf): an explicit then
// as asked; AUTO from what stays and how it arrives
enum class Outcome { BOUNCE, SWALLOW, FLY_OFF, RETRACT, VANISH, TO_RESIDUE, FLASH }

fun outcomeOf(r: Recipe): Outcome = when (r.thrown.then) {
    Then.BOUNCE -> Outcome.BOUNCE
    Then.SWALLOW -> Outcome.SWALLOW
    Then.FLY_OFF -> Outcome.FLY_OFF
    Then.RETRACT -> Outcome.RETRACT
    Then.VANISH -> Outcome.VANISH
    Then.AUTO -> when {
        r.thrown.staysIsThrown && r.stays.mode == StaysMode.PILE -> Outcome.TO_RESIDUE
        r.thrown.staysIsThrown && r.stays.mode in ON_BODY -> Outcome.VANISH
        else -> when (r.thrown.arrives) {
            Arrives.THROW_ARC, Arrives.SHOOT, Arrives.DROP -> Outcome.BOUNCE
            Arrives.SLIDE_IN -> Outcome.VANISH
            Arrives.FLY_IN -> Outcome.FLY_OFF
            Arrives.PUNCH_IN -> Outcome.RETRACT
            Arrives.ZAP -> Outcome.FLASH
        }
    }
}

// The same with AUTO resolved to a Then, for the rules above
private fun resolvedThen(r: Recipe): Then {
    if (r.thrown.then != Then.AUTO) return r.thrown.then
    if (r.thrown.staysIsThrown && r.stays.mode in ON_BODY) return Then.VANISH
    return when (r.thrown.arrives) {
        Arrives.SLIDE_IN, Arrives.ZAP -> Then.VANISH
        Arrives.FLY_IN -> Then.FLY_OFF
        Arrives.PUNCH_IN -> Then.RETRACT
        else -> Then.BOUNCE
    }
}

private val STILL_ASLEEP = setOf(IdleMove.BREATHE, IdleMove.FLOAT, IdleMove.NONE)
private val ON_BODY = setOf(StaysMode.STICK, StaysMode.ANCHOR, StaysMode.STACK_TOP, StaysMode.STACK_SIDE)
private val STUCK = setOf(StaysMode.STICK, StaysMode.ANCHOR, StaysMode.STACK_TOP)
private val UPSIDE_DOWN = Regex("upside|belly[- ]?up|on (its|his|her|their) back|legs (up|in the air)|flip", RegexOption.IGNORE_CASE)
private const val DROP_SLACK = 0.12f
private const val DROP_INSET = 0.05f
