package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Knife Toss: a round wooden log spins; a tap throws a knife straight up into its lowest point, where it sticks and turns
 * with the log. A knife that meets one already stuck bounces off and the try ends. Apples on the rim are sliced for coins.
 * Throw every knife of the log and it bursts; every fifth log is a big boss log that shatters into splinters.
 * Angles are in degrees. A knife stuck at angle a (measured on the log) is seen at a + the log's turn, clockwise from the
 * right, so the knife being thrown always meets the log at 90.
 * Levels: one log each, the boss on every fifth. A failed try simply starts the log again and only costs a star.
 * Endless: log after log, a little faster each time, until a knife meets a knife.
 */
@Serializable data class KnifeState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    /** Which log this is: the level, or how far an Endless run has come. */
    val stage: Int = 1,
    val time: Float = 0f, val angle: Float = 0f,
    /** Knives in the log, as angles on the log, the ones it came with first. */
    val stuck: List<Float> = emptyList(), val apples: List<Float> = emptyList(),
    val left: Int = 0, val fails: Int = 0, val points: Int = 0, val coins: Int = 0, val logs: Int = 0
) { val isUsable get() = level >= 1 && stage >= 1 && left in 1..KnifeRules.MOST && stuck.size < 40 && fails >= 0 && angle.isFinite() && time.isFinite() }

enum class KnifeEvent { THROW, STICK, APPLE, HIT, CLEAR, NEXT, WON, OVER }
class KnifeHappening(val event: KnifeEvent, val at: Float = 0f, val count: Int = 0)

object KnifeRules {
    const val GAP = 8.5f; const val APPLE = 12.5f; const val FLIGHT = .085f; const val HZ = 120; const val MOST = 14
    fun boss(stage: Int) = stage % 5 == 0
    fun knives(stage: Int) = if (boss(stage)) min(11, 8 + stage / 15) else min(10, 5 + stage / 4)
    /** Knives the log starts with. */
    fun ready(stage: Int) = if (stage < 3) 0 else min(3, 1 + (stage - 3) / 6)
    fun stars(fails: Int) = if (fails == 0) 3 else if (fails <= 2) 2 else 1
    private fun base(stage: Int) = 95f + 5.5f * min(stage, 30) + if (stage > 30) min(40f, (stage - 30) * .8f) else 0f

    /** How fast the log turns at time [t], degrees a second; below nought it turns the other way. */
    fun speed(stage: Int, seed: Int, t: Float): Float {
        val w = base(stage); val dir = if ((seed + stage) % 2 == 0) 1f else -1f
        val kind = if (boss(stage)) 4 else if (stage <= 2) 0 else (stage + seed) % 4
        return when (kind) {
            0 -> w * dir
            1 -> w * dir * (1f + .55f * sin(t * 1.3f))                                   // surges
            2 -> w * 1.25f * sin(t * .85f + .6f)                                        // swings one way, then back
            3 -> w * dir * (.2f + 1.25f * ((sin(t * 1.7f) + .25f) * 3f).coerceIn(0f, 1f)) // stops and goes
            else -> w * (dir * .45f + 1.05f * sin(t * 1.15f))                         // the boss: all of it at once
        }
    }

    fun log(level: Int, endless: Boolean, seed: Int, stage: Int, carry: KnifeState? = null): KnifeState {
        val rng = Random(seed * 977L + stage * 31L)
        val stuck = ArrayList<Float>()
        repeat(ready(stage)) { var a: Float; var guard = 0; do { a = rng.nextFloat() * 360f; guard++ } while (guard < 50 && stuck.any { far(it, a) < 40f }); stuck += a }
        val apples = ArrayList<Float>()
        if (stage >= 2) repeat(if (boss(stage)) 2 else 1 + rng.nextInt(2)) { var a: Float; var guard = 0; do { a = rng.nextFloat() * 360f; guard++ } while (guard < 50 && (stuck.any { far(it, a) < 24f } || apples.any { far(it, a) < 30f })); apples += a }
        val base = carry ?: KnifeState(level, endless, seed)
        return base.copy(stage = stage, time = 0f, angle = rng.nextFloat() * 360f, stuck = stuck, apples = apples, left = knives(stage))
    }

    fun new(level: Int, endless: Boolean, seed: Int) = if (endless) log(1, true, seed, 1) else log(level, false, level * 131 + 7, level)

    /** The shortest way round between two angles, 0..180. */
    fun far(a: Float, b: Float): Float { val d = ((a - b) % 360f + 360f) % 360f; return min(d, 360f - d) }
}

class KnifeRun(val start: KnifeState) {
    var state = start; private set
    val events = ArrayList<KnifeHappening>()
    /** The knife on its way, and how long it has flown. */
    var flying = -1f; private set
    var done = false; private set
    var over = false; private set
    val stage get() = state.stage
    val boss get() = KnifeRules.boss(state.stage)

    fun step(dt: Float) {
        val s = state
        state = s.copy(time = s.time + dt, angle = ((s.angle + KnifeRules.speed(s.stage, s.seed, s.time) * dt) % 360f + 360f) % 360f)
        if (flying >= 0f) { flying += dt; if (flying >= KnifeRules.FLIGHT) flying = -1f }
    }

    /** Where the log will have turned to when a knife thrown now arrives. */
    fun angleAtImpact(): Float { var a = state.angle; var t = state.time; val h = 1f / KnifeRules.HZ; var left = KnifeRules.FLIGHT; while (left > 0f) { val d = min(h, left); a += KnifeRules.speed(state.stage, state.seed, t) * d; t += d; left -= d }; return (a % 360f + 360f) % 360f }

    /** The place on the log a knife thrown now would meet: the lowest point, seen from the log. */
    fun target() = ((90f - angleAtImpact()) % 360f + 360f) % 360f

    /** Would a knife thrown now meet another knife? */
    fun blocked() = state.stuck.any { KnifeRules.far(it, target()) < KnifeRules.GAP }

    /** Throws a knife. What it does is settled at once; the screen shows it fly. */
    fun throwKnife(): Boolean {
        if (done || over || flying >= 0f) return false
        val s = state; val at = target(); flying = 0f
        events += KnifeHappening(KnifeEvent.THROW, at, s.left)
        if (s.stuck.any { KnifeRules.far(it, at) < KnifeRules.GAP }) {
            events += KnifeHappening(KnifeEvent.HIT, at)
            if (s.endless) { over = true; events += KnifeHappening(KnifeEvent.OVER, count = s.points) }
            else { state = KnifeRules.log(s.level, false, s.seed, s.stage, s).copy(fails = s.fails + 1, points = s.points, coins = s.coins) }
            return true
        }
        var apples = s.apples; var coins = s.coins; var points = s.points + 1
        s.apples.firstOrNull { KnifeRules.far(it, at) < KnifeRules.APPLE }?.let { a -> apples = s.apples - a; coins += if (boss) 2 else 1; points += 2; events += KnifeHappening(KnifeEvent.APPLE, a, if (boss) 2 else 1) }
        events += KnifeHappening(KnifeEvent.STICK, at, s.stuck.size)
        val left = s.left - 1
        if (left > 0) { state = s.copy(stuck = s.stuck + at, apples = apples, left = left, coins = coins, points = points); return true }
        // The last knife: the log bursts.
        val cleared = s.copy(stuck = s.stuck + at, apples = apples, left = 0, coins = coins, points = points + if (boss) 10 else 3, logs = s.logs + 1)
        events += KnifeHappening(KnifeEvent.CLEAR, at, if (boss) 1 else 0)
        if (s.endless) { state = KnifeRules.log(1, true, s.seed, s.stage + 1, cleared); events += KnifeHappening(KnifeEvent.NEXT, count = s.stage + 1) }
        else { state = cleared.copy(left = 1); done = true; events += KnifeHappening(KnifeEvent.WON, count = cleared.points) }
        return true
    }

    fun toState() = state
}
