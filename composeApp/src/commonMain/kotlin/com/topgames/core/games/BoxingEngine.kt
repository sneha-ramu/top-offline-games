package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/*
 * Boxing, seen side on. Boxer 0 stands on the left and faces right (+x), boxer 1 on the right and faces left.
 * x is in metres along the ring, 0 in the middle. Each boxer can jab, hook, uppercut, block (held) and slip (a quick
 * lean out of the way). Punches land at the end of their wind-up if the other is in reach:
 *   a block soaks up most of a jab or a hook but an uppercut splits the guard; a slip makes a jab or a hook miss and
 *   leaves the puncher open, but an uppercut catches a boxer who ducks; a punch that lands while the other is winding up
 *   is a counter, stops that punch and hurts more. Tired arms hit softer.
 * At no health a boxer goes down and the referee counts: up before ten and the fight goes on; three knock-downs or a full
 * count is a knock-out. Otherwise three rounds are scored by the judges, ten points to nine for the round's busier hitter.
 */

@Serializable
data class BoxingCorner(val health: Float = 100f, val stamina: Float = 100f, val downs: Int = 0, val landed: Int = 0, val thrown: Int = 0, val dealt: Float = 0f, val roundDowns: Int = 0)

@Serializable
data class BoxingState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false,
    val round: Int = 1, val clock: Float = Boxing.ROUND,
    val a: BoxingCorner = BoxingCorner(), val b: BoxingCorner = BoxingCorner(),
    /** Judges' points for each finished round. */
    val cardA: List<Int> = emptyList(), val cardB: List<Int> = emptyList(),
    /** -1 while the fight goes on; 0 or 1 the winner; 2 a draw. */
    val result: Int = -1, val how: String = "",
    /** Fights won and lost so far (endless and two players). */
    val won: Int = 0, val lost: Int = 0, val fights: Int = 0, val seed: Int = 1
) {
    val roundsA get() = cardA.indices.count { cardA[it] > cardB[it] }
    val roundsB get() = cardB.indices.count { cardB[it] > cardA[it] }
}

enum class BoxingPunch(val windup: Float, val recover: Float, val power: Float, val cost: Float, val reach: Float) {
    JAB(.12f, .17f, 5f, 4.5f, 1.18f), HOOK(.24f, .27f, 10f, 9f, 1.02f), UPPER(.30f, .34f, 14f, 12f, .98f)
}

enum class BoxingAct { GUARD, PUNCH, BLOCK, SLIP, HURT, DOWN, RISE, OUT, WIN }
enum class BoxingEvent { THROW, LAND, BLOCKED, SLIPPED, WHIFF, COUNTER, DOWN, COUNT, RISE, KO, BELL }

object Boxing {
    const val DT = 1f / 120f
    const val ROUND = 60f
    const val ROUNDS = 3
    const val GAP = .92f
    const val CLOSEST = .74f
    const val EDGE = 2.55f
    const val SLIP = .50f
    const val COUNT_STEP = .85f
    /** How sharp the computer is, 0 to 1: slow and easy to read at first, quick to answer late on. */
    fun skill(level: Int) = .62f * (1f - exp(-(level - 1) / 16f))
    fun mix(level: Int, header: Int) = min(1f, max(0f, skill(level) + (header - 1) * .12f))
    /** The computer's power next to yours: a touch stronger as the levels go on. */
    fun power(level: Int) = .85f + min(.2f, (level - 1) * .008f)
    fun stars(s: BoxingState) = when { s.how == "KO" && s.a.downs == 0 -> 3; s.a.downs == 0 -> 2; else -> 1 }
    /** The next fight after one has ended, keeping the tally. */
    fun next(s: BoxingState) = BoxingState(s.level, s.endless, s.two, won = s.won + if (s.result == 0) 1 else 0, lost = s.lost + if (s.result == 1) 1 else 0, fights = s.fights + 1, seed = s.seed * 31 + 7)
    /** Judges' points for a round: ten for the busier hitter, nine for the other, one off for each knock-down. */
    fun card(dealtA: Float, dealtB: Float, downsA: Int, downsB: Int): Pair<Int, Int> {
        val close = abs(dealtA - dealtB) < 3f
        var a = if (close || dealtA > dealtB) 10 else 9; var b = if (close || dealtB > dealtA) 10 else 9
        a -= downsA; b -= downsB; return a to b
    }
}

class BoxingFighter(val side: Int, var x: Float, var health: Float = 100f, var stamina: Float = 100f, var downs: Int = 0) {
    val facing get() = if (side == 0) 1f else -1f
    var act = BoxingAct.GUARD; var t = 0f; var punch = BoxingPunch.JAB; var struck = false; var extra = 0f; var vx = 0f
    var landed = 0; var thrown = 0; var dealt = 0f; var roundDowns = 0
    /** For the picture: how hard the last hit was (0..1) and how far the head snapped. */
    var shock = 0f; var lastHit = BoxingPunch.JAB; var rise = 0f; var riseAt = 99
    /** What the player or the computer asks for this step. A move is used once; the guard is held. */
    var want: BoxingPunch? = null; var slip = false; var guard = false
    val standing get() = act != BoxingAct.DOWN && act != BoxingAct.RISE && act != BoxingAct.OUT
    val slipping get() = act == BoxingAct.SLIP && t in .04f..(Boxing.SLIP - .08f)
    val winding get() = act == BoxingAct.PUNCH && !struck
    val busy get() = act == BoxingAct.HURT || act == BoxingAct.DOWN || act == BoxingAct.RISE || act == BoxingAct.OUT || act == BoxingAct.WIN ||
        act == BoxingAct.PUNCH && (!struck || t < punch.windup + punch.recover * .55f + extra) || act == BoxingAct.SLIP && t < Boxing.SLIP * .7f
    fun go(a: BoxingAct) { act = a; t = 0f; struck = false; extra = 0f }
}

/** One fight in motion. Not saved as it moves: [save] turns it into a [BoxingState] at any moment, [BoxingFight.from] back. */
class BoxingFight(val level: Int, val powers: FloatArray = floatArrayOf(1f, 1f), seed: Int = 1) {
    val f = arrayOf(BoxingFighter(0, -1.1f), BoxingFighter(1, 1.1f))
    var round = 1; var clock = Boxing.ROUND; var time = 0f
    val cardA = ArrayList<Int>(); val cardB = ArrayList<Int>()
    var result = -1; var how = ""
    /** Someone is on the floor: the count in seconds, and who. */
    var counting = -1; var countT = 0f; var lastCount = 0
    /** The round's bell went and the fighters wait for the next one. */
    var between = false
    private val rng = Random(seed)
    val over get() = result >= 0

    fun save(base: BoxingState) = base.copy(round = round, clock = clock, result = result, how = how, cardA = cardA.toList(), cardB = cardB.toList(),
        a = f[0].let { BoxingCorner(if (it.standing) it.health else max(it.health, 25f), it.stamina, it.downs, it.landed, it.thrown, it.dealt, it.roundDowns) },
        b = f[1].let { BoxingCorner(if (it.standing) it.health else max(it.health, 25f), it.stamina, it.downs, it.landed, it.thrown, it.dealt, it.roundDowns) })

    /** Starts the next round after the bell: the corners give back breath and a little health. */
    fun nextRound() {
        if (!between || over) return
        between = false; round++; clock = Boxing.ROUND
        for (b in f) { b.stamina = 100f; b.health = min(100f, b.health + 18f); b.dealt = 0f; b.roundDowns = 0; b.go(BoxingAct.GUARD); b.x = if (b.side == 0) -1.1f else 1.1f; b.vx = 0f }
    }

    /** A tap from a boxer on the floor: enough of them, quickly, and he gets up. */
    fun tapRise(who: Int) { val b = f[who]; if (b.act == BoxingAct.DOWN && b.downs < 3) b.rise += 1f }
    fun riseNeed(who: Int) = 9f + 6f * (f[who].downs - 1)

    fun step(dt: Float, on: (BoxingEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt
        for (b in f) { b.shock = max(0f, b.shock - dt * 2.5f) }
        if (over) {
            for (b in f) { b.t += dt; b.want = null; b.slip = false; b.guard = false }
            // A third knock-down is decided at once; the count still runs to ten for everyone to see.
            if (counting >= 0) { countT += dt; val n = min(10, (countT / Boxing.COUNT_STEP).toInt() + 1); if (n != lastCount) { lastCount = n; on(BoxingEvent.COUNT, counting, n.toFloat()) }
                if (countT >= 10 * Boxing.COUNT_STEP) { f[counting].go(BoxingAct.OUT); f[1 - counting].go(BoxingAct.WIN); on(BoxingEvent.KO, counting, 0f); counting = -1 } }
            settle(dt); return
        }
        if (between) { for (b in f) { b.t += dt; b.want = null; b.slip = false; b.guard = false; b.stamina = min(100f, b.stamina + 30f * dt) }; settle(dt); return }
        // The count.
        if (counting >= 0) {
            val d = f[counting]; countT += dt; val n = min(10, (countT / Boxing.COUNT_STEP).toInt() + 1)
            if (n != lastCount) { lastCount = n; on(BoxingEvent.COUNT, counting, n.toFloat()) }
            d.t += dt; d.rise = max(0f, d.rise - dt * 1.1f)
            if (d.act == BoxingAct.DOWN) {
                val up = if (d.riseAt < 99) n >= d.riseAt else d.rise >= riseNeed(counting)
                if (up && d.downs < 3 && n < 10) { d.go(BoxingAct.RISE); on(BoxingEvent.RISE, counting, 0f) }
                else if (n >= 10 && countT >= 10 * Boxing.COUNT_STEP) { d.go(BoxingAct.OUT); f[1 - counting].go(BoxingAct.WIN); result = 1 - counting; how = "KO"; on(BoxingEvent.KO, counting, 0f); counting = -1 }
            } else if (d.act == BoxingAct.RISE && d.t > .9f) {
                d.go(BoxingAct.GUARD); d.health = max(22f, 48f - 9f * d.downs); d.stamina = max(d.stamina, 55f); d.rise = 0f
                f[1 - counting].go(BoxingAct.GUARD); counting = -1; countT = 0f; lastCount = 0; return
            }
            for (b in f) if (b !== d) { b.t += dt; b.want = null; b.slip = false; b.guard = false; b.stamina = min(100f, b.stamina + 14f * dt) }
            // The one standing walks to a neutral corner.
            val o = f[1 - counting.coerceAtLeast(0)]; if (counting >= 0) { val goal = if (o.side == 0) -2.1f else 2.1f; o.x += (goal - o.x) * min(1f, dt * 2.2f) }
            settle(dt); return
        }
        clock = max(0f, clock - dt)
        for (b in f) act(b, f[1 - b.side], dt, on)
        settle(dt)
        if (clock <= 0f && counting < 0 && !over) endRound(on)
    }

    private fun act(b: BoxingFighter, o: BoxingFighter, dt: Float, on: (BoxingEvent, Int, Float) -> Unit) {
        b.t += dt
        when (b.act) {
            BoxingAct.PUNCH -> {
                if (!b.struck && b.t >= b.punch.windup) { b.struck = true; strike(b, o, on) }
                if (b.struck && b.t >= b.punch.windup + b.punch.recover + b.extra) b.go(BoxingAct.GUARD)
            }
            BoxingAct.SLIP -> if (b.t >= Boxing.SLIP) b.go(BoxingAct.GUARD)
            BoxingAct.HURT -> if (b.t >= b.extra) b.go(BoxingAct.GUARD)
            BoxingAct.BLOCK -> if (!b.guard) b.go(BoxingAct.GUARD)
            else -> {}
        }
        // A new move: from the guard, from a block, or near the end of a punch, so that punches run into each other.
        val free = b.act == BoxingAct.GUARD || b.act == BoxingAct.BLOCK || b.act == BoxingAct.PUNCH && b.struck && b.t >= b.punch.windup + b.punch.recover * .55f + b.extra
        val ask = b.want
        if (ask != null && free) {
            b.want = null; b.punch = ask; b.go(BoxingAct.PUNCH); b.thrown++
            b.stamina = max(0f, b.stamina - ask.cost); on(BoxingEvent.THROW, b.side, ask.ordinal.toFloat())
        } else if (b.slip && (free || b.act == BoxingAct.SLIP && b.t > Boxing.SLIP * .8f)) {
            b.slip = false; b.go(BoxingAct.SLIP); b.stamina = max(0f, b.stamina - 5f); b.vx -= b.facing * .9f
        } else if (b.guard && b.act == BoxingAct.GUARD) b.go(BoxingAct.BLOCK)
        if (b.act == BoxingAct.HURT || b.act == BoxingAct.DOWN) { b.want = null }
        b.slip = false
        // Breath comes back while not punching; slower with the guard up.
        val back = when (b.act) { BoxingAct.PUNCH -> 4f; BoxingAct.BLOCK -> 7f; BoxingAct.HURT -> 3f; else -> 13f }
        b.stamina = min(100f, b.stamina + back * dt)
    }

    private fun strike(b: BoxingFighter, o: BoxingFighter, on: (BoxingEvent, Int, Float) -> Unit) {
        val p = b.punch; val gap = abs(o.x - b.x)
        if (gap > p.reach + .06f || !o.standing || o.act == BoxingAct.WIN) { b.extra = .06f; on(BoxingEvent.WHIFF, b.side, p.ordinal.toFloat()); return }
        val tired = .42f + .58f * (b.stamina + p.cost).coerceAtMost(100f) / 100f
        var k = 1f; var event = BoxingEvent.LAND
        when {
            o.slipping && p != BoxingPunch.UPPER -> { b.extra = .30f; on(BoxingEvent.SLIPPED, b.side, p.ordinal.toFloat()); return }
            o.slipping -> k = 1.25f
            o.act == BoxingAct.BLOCK -> { k = when (p) { BoxingPunch.JAB -> .12f; BoxingPunch.HOOK -> .3f; BoxingPunch.UPPER -> .62f }; event = if (p == BoxingPunch.UPPER) BoxingEvent.LAND else BoxingEvent.BLOCKED }
            o.winding -> { k = 1.35f; event = BoxingEvent.COUNTER }
            o.act == BoxingAct.HURT -> k = .85f
        }
        val dmg = p.power * tired * k * powers[b.side]
        if (event == BoxingEvent.BLOCKED) {
            o.stamina = max(0f, o.stamina - dmg * 1.2f - 1f); o.vx += b.facing * .5f; o.health = max(0f, o.health - dmg * .5f)
            o.shock = .25f; b.dealt += dmg * .5f; on(BoxingEvent.BLOCKED, b.side, dmg); return
        }
        o.health = max(0f, o.health - dmg); b.landed++; b.dealt += dmg
        o.lastHit = p; o.shock = (dmg / 14f).coerceIn(.25f, 1.2f); o.vx += b.facing * (.6f + dmg * .09f)
        val wasWinding = o.winding; o.go(BoxingAct.HURT); o.extra = .18f + .24f * o.shock.coerceAtMost(1f); o.want = null
        on(if (wasWinding) BoxingEvent.COUNTER else BoxingEvent.LAND, b.side, dmg)
        if (o.health <= 0f) knockDown(o, on)
    }

    private fun knockDown(o: BoxingFighter, on: (BoxingEvent, Int, Float) -> Unit) {
        o.downs++; o.roundDowns++; o.go(BoxingAct.DOWN); o.rise = 0f; o.vx += -o.facing * 1.4f
        counting = o.side; countT = 0f; lastCount = 0
        o.riseAt = if (bots[o.side]) (if (o.downs >= 3) 99 else 3 + 2 * o.downs + rng.nextInt(0, 3)).coerceAtMost(9) else 99
        // The third time he stays down: the fight is decided now, so leaving during the count changes nothing.
        if (o.downs >= 3) { o.riseAt = 99; result = 1 - o.side; how = "KO" }
        on(BoxingEvent.DOWN, o.side, o.downs.toFloat())
    }

    /** Which boxers the computer plays: they get up by themselves when they can. */
    val bots = BooleanArray(2)

    private fun endRound(on: (BoxingEvent, Int, Float) -> Unit) {
        val (pa, pb) = Boxing.card(f[0].dealt, f[1].dealt, f[0].roundDowns, f[1].roundDowns)
        cardA += pa; cardB += pb; on(BoxingEvent.BELL, 0, round.toFloat())
        for (b in f) { b.want = null; b.guard = false; if (b.standing) b.go(BoxingAct.GUARD) }
        if (round >= Boxing.ROUNDS) {
            val ta = cardA.sum(); val tb = cardB.sum()
            result = when { ta > tb -> 0; tb > ta -> 1; f[0].landed > f[1].landed -> 0; f[1].landed > f[0].landed -> 1; else -> 2 }; how = "Points"
            if (result < 2) f[result].go(BoxingAct.WIN)
        } else between = true
    }

    /** Feet: walk in to fighting distance, get pushed back by blows, stay inside the ropes. */
    private fun settle(dt: Float) {
        val a = f[0]; val b = f[1]
        for (s in f) {
            val o = f[1 - s.side]; val gap = (o.x - s.x) * s.facing
            val canWalk = s.standing && s.act != BoxingAct.HURT && s.act != BoxingAct.WIN && counting < 0 && !between && !over
            if (canWalk) { val want = gap - Boxing.GAP; val speed = if (s.act == BoxingAct.SLIP) .3f else 1.25f; s.x += s.facing * want.coerceIn(-speed * dt * .6f, speed * dt) }
            if (between && s.standing) { val goal = if (s.side == 0) -2.15f else 2.15f; s.x += (goal - s.x) * min(1f, dt * 1.6f) }
            s.x += s.vx * dt; s.vx *= exp(-6f * dt)
            s.x = s.x.coerceIn(-Boxing.EDGE, Boxing.EDGE)
        }
        val gap = b.x - a.x; if (gap < Boxing.CLOSEST && a.standing && b.standing) { val push = (Boxing.CLOSEST - gap) / 2; a.x -= push; b.x += push }
    }

    companion object {
        fun from(s: BoxingState, powers: FloatArray, bots: BooleanArray): BoxingFight = BoxingFight(s.level, powers, s.seed + s.round * 13).also { g ->
            g.round = s.round; g.clock = s.clock; g.result = s.result; g.how = s.how; g.cardA += s.cardA; g.cardB += s.cardB; bots.copyInto(g.bots)
            for ((i, c) in listOf(s.a, s.b).withIndex()) { val b = g.f[i]; b.health = c.health; b.stamina = c.stamina; b.downs = c.downs; b.landed = c.landed; b.thrown = c.thrown; b.dealt = c.dealt; b.roundDowns = c.roundDowns }
            if (s.result in 0..1) { g.f[s.result].go(BoxingAct.WIN); g.f[1 - s.result].go(if (s.how == "KO") BoxingAct.OUT else BoxingAct.GUARD) }
            if (s.clock <= 0f && s.result < 0) g.between = true
        }
    }
}

/**
 * The computer in the other corner. It sees a punch coming only after its reaction time; a sharp one picks the right answer
 * (slip a jab or a hook, jab into a slow uppercut, block when tired) and punishes a miss with a hook.
 */
class BoxingBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var wait = 1.0f; private var seen = -1f; private var plan = ArrayDeque<BoxingPunch>(); private var holdFor = 0f
    private var answered = false
    private fun pause() = (1.25f - .75f * k) * (.6f + rng.nextFloat() * .8f)
    fun drive(g: BoxingFight, dt: Float) {
        val b = g.f[me]; val o = g.f[1 - me]
        b.guard = false
        if (g.over || g.between || g.counting >= 0 || !b.standing) { plan.clear(); return }
        wait -= dt
        if (holdFor > 0f) { holdFor -= dt; b.guard = true; if (holdFor > 0f) return }
        val gap = abs(o.x - b.x)
        // A punch on its way.
        if (o.winding) { if (seen < 0f) { seen = g.time; answered = false } } else seen = -1f
        val react = .42f - .30f * k
        if (seen >= 0f && !answered && g.time - seen >= react && b.act != BoxingAct.HURT) {
            answered = true
            val left = o.punch.windup - o.t
            if (left > 0f && rng.nextFloat() < .35f + .6f * k) {
                val right = rng.nextFloat() < .45f + .5f * k
                when {
                    o.punch == BoxingPunch.UPPER && right && left > BoxingPunch.JAB.windup + .01f && gap < BoxingPunch.JAB.reach -> { b.want = BoxingPunch.JAB; return }
                    o.punch == BoxingPunch.UPPER -> { b.guard = true; holdFor = .35f; return }
                    right -> { b.slip = true; plan.clear(); if (rng.nextFloat() < k) { plan.addLast(BoxingPunch.HOOK); wait = .32f } ; return }
                    else -> { b.guard = true; holdFor = .3f; return }
                }
            }
        }
        // The other missed and is open: punish it.
        if (o.act == BoxingAct.PUNCH && o.struck && o.extra > .2f && !b.busy && rng.nextFloat() < .02f + .25f * k && gap < 1.05f) { b.want = BoxingPunch.HOOK; wait = .5f; return }
        if (plan.isNotEmpty()) { if (wait <= 0f && !b.busy) { b.want = plan.removeFirst(); wait = if (plan.isEmpty()) pause() else .06f + .16f * (1f - k) }; return }
        if (b.busy || wait > 0f || gap > 1.15f) return
        if (b.stamina < 22f && rng.nextFloat() < .5f) { b.guard = true; holdFor = .5f + rng.nextFloat() * .5f; wait = .4f; return }
        if (rng.nextFloat() < .25f * (1f - k)) { wait = .4f + rng.nextFloat() * .5f; return }
        // A short combination.
        val r = rng.nextFloat()
        plan.addAll(when {
            r < .30f -> listOf(BoxingPunch.JAB)
            r < .52f -> listOf(BoxingPunch.JAB, BoxingPunch.JAB)
            r < .70f -> listOf(BoxingPunch.JAB, BoxingPunch.HOOK)
            r < .84f -> listOf(BoxingPunch.HOOK)
            r < .94f -> listOf(BoxingPunch.JAB, BoxingPunch.UPPER)
            else -> listOf(BoxingPunch.UPPER)
        })
        b.want = plan.removeFirst(); wait = if (plan.isEmpty()) pause() else .06f + .16f * (1f - k)
    }
}
