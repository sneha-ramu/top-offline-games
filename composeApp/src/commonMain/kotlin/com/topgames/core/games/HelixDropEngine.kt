package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.random.Random

/**
 * Helix Drop: a ball bounces on its own at the front of a tower of rings. Turning the tower brings a gap under it, and it
 * drops to the next ring. Red slices burst the ball; fall through three rings or more without a bounce and the ball is on
 * fire, smashing the next ring it meets, red or not. A level ends on the round plate at the bottom.
 * Heights are in ring spaces, downwards; ring i lies at height i. Angles are degrees on the tower, the ball always being at
 * the front (90 on screen); a ring's own slice under the ball is (90 - turn - its spin) on that ring.
 * A burst ball in a level starts again just above the ring it burst on: it only costs a star. Endless goes on until a burst.
 */
@Serializable data class HelixState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val y: Float = -.7f, val vy: Float = 0f, val turn: Float = 0f, val time: Float = 0f,
    /** Rings passed in this fall, and rings passed in all. */
    val streak: Int = 0, val passed: Int = 0,
    val smashed: List<Int> = emptyList(), val fails: Int = 0, val points: Int = 0, val bounces: Int = 0
) { val isUsable get() = level >= 1 && y.isFinite() && vy.isFinite() && turn.isFinite() && time.isFinite() && y > -2f && (endless || y < HelixRules.rings(level) + 1f) }

enum class HelixEvent { BOUNCE, PASS, FIRE, SMASH, BURST, WON, OVER }
class HelixHappening(val event: HelixEvent, val ring: Int = 0, val at: Float = 0f, val count: Int = 0)

/** One ring: 12 slices of 30 degrees, 0 plate, 1 gap, 2 red; and how fast it turns on its own. */
class HelixRing(val slices: IntArray, val spin: Float, val goal: Boolean = false)

object HelixRules {
    const val SLICES = 12; const val ARC = 30f; const val G = 30f; const val BOUNCE = 6.4f; const val BALL = .13f; const val FIRE = 3; const val MOST_FALL = 14f
    fun rings(level: Int) = min(50, 16 + level + level / 4)
    private fun hard(level: Int, endless: Boolean, i: Int) = if (endless) 1f + i / 9f else level + i * 4f / rings(level)

    /** A ring's gaps alone, and the dice that go on to place its red. */
    private fun gaps(level: Int, endless: Boolean, seed: Int, i: Int): Pair<IntArray, Random> {
        val r = Random(seed * 7919L + i * 104729L + 13)
        val d = hard(level, endless, i)
        val s = IntArray(SLICES)
        if (i == 0) { s[(r.nextInt(3) + 6) % SLICES] = 1; s[(s.indexOf(1) + 1) % SLICES] = 1; return s to r }
        // Gaps: one wide one early, narrower and sometimes split later.
        val wide = when { d < 4 -> 3; d < 10 -> 2 + r.nextInt(2); else -> 1 + r.nextInt(2) }
        val g0 = r.nextInt(SLICES); for (k in 0 until wide) s[(g0 + k) % SLICES] = 1
        if (d >= 6 && r.nextFloat() < .35f) s[(g0 + 5 + r.nextInt(3)) % SLICES] = 1
        return s to r
    }

    fun ring(level: Int, endless: Boolean, seed: Int, i: Int): HelixRing {
        if (!endless && i >= rings(level)) return HelixRing(IntArray(SLICES), 0f, goal = true)
        val (s, r) = gaps(level, endless, seed, i)
        if (i == 0) return HelixRing(s, 0f)
        val d = hard(level, endless, i)
        // Red never sits right under the gaps of the ring above, so dropping through a gap is never a trap.
        val above = gaps(level, endless, seed, i - 1).first
        fun under(k: Int) = (-1..1).any { above[(k + it + SLICES) % SLICES] == 1 }
        // Red slices, never taking the last plates.
        val reds = when { d < 2 -> 0; d < 5 -> r.nextInt(2); d < 10 -> 1 + r.nextInt(2); d < 18 -> 2 + r.nextInt(2); else -> 2 + r.nextInt(3) }
        var placed = 0; var guard = 0
        while (placed < reds && guard++ < 40) { val k = r.nextInt(SLICES); if (s[k] == 0 && !under(k) && s.count { it == 0 } > 3) { s[k] = 2; placed++; val n = (k + 1) % SLICES; if (d >= 12 && placed < reds && s[n] == 0 && !under(n) && r.nextBoolean()) { s[n] = 2; placed++ } } }
        val spin = if (d >= 7 && r.nextFloat() < min(.4f, (d - 5) * .03f)) (if (r.nextBoolean()) 1f else -1f) * (18f + min(30f, d)) else 0f
        return HelixRing(s, spin)
    }

    /** The slice of [ring] under the ball, as a place on that ring, 0..360. */
    fun local(ring: HelixRing, turn: Float, time: Float) = ((90f - turn - ring.spin * time) % 360f + 360f) % 360f

    /** What the ball meets: a slice only counts as gap or red when the ball's middle is well inside it. */
    fun meets(ring: HelixRing, at: Float): Int {
        val k = floor(at / ARC).toInt().coerceIn(0, SLICES - 1); val inside = min(at - k * ARC, (k + 1) * ARC - at)
        val t = ring.slices[k]
        if (t == 0) return 0
        if (inside >= 4f) return t
        // Near an edge the kinder neighbour wins: a plate to rest on, else the gap.
        val n = ring.slices[if (at - k * ARC < ARC / 2) (k + SLICES - 1) % SLICES else (k + 1) % SLICES]
        return if (n == 0) 0 else if (t == 1 || n == 1) 1 else 2
    }

    fun new(level: Int, endless: Boolean, seed: Int): HelixState {
        val s = if (endless) seed else level * 37 + 5
        val r0 = ring(level, endless, s, 0); val plate = (0 until SLICES).first { r0.slices[it] == 0 && r0.slices[(it + 1) % SLICES] == 0 }
        return HelixState(level, endless, s, turn = 90f - (plate + 1) * ARC)
    }
}

class HelixRun(start: HelixState) {
    var state = start; private set
    val events = ArrayList<HelixHappening>()
    var done = false; private set
    var over = false; private set
    private val cache = HashMap<Int, HelixRing>()
    fun ring(i: Int) = cache.getOrPut(i) { HelixRules.ring(state.level, state.endless, state.seed, i) }.also { if (cache.size > 80) cache.keys.filter { it < i - 8 }.forEach(cache::remove) }
    /** The ring the ball will meet next. */
    val below get() = floor(state.y + HelixRules.BALL).toInt() + 1
    val fire get() = state.streak >= HelixRules.FIRE
    fun smashed(i: Int) = i in state.smashed

    fun turn(by: Float) { if (!done && !over) state = state.copy(turn = ((state.turn + by) % 360f + 360f) % 360f) }

    fun step(dt: Float) {
        if (done || over) return
        val s = state; val vy = min(HelixRules.MOST_FALL, s.vy + HelixRules.G * dt); val y = s.y + vy * dt; val time = s.time + dt
        val foot0 = s.y + HelixRules.BALL; val foot1 = y + HelixRules.BALL
        var i = floor(foot0).toInt() + 1
        if (foot0 == floor(foot0)) i = floor(foot0).toInt() // resting exactly on a ring
        while (i.toFloat() <= foot1) {
            if (i < 0 || smashed(i)) { i++; continue }
            val r = ring(i); val at = HelixRules.local(r, s.turn, time)
            val what = if (r.goal) 0 else HelixRules.meets(r, at)
            if (what == 1 && vy > 0f) { pass(i, at); i++; continue }
            // A landing.
            val st = state
            if (r.goal) { state = st.copy(y = i - HelixRules.BALL, vy = 0f, time = time, points = st.points + 5 + 2 * st.streak); done = true; events += HelixHappening(HelixEvent.WON, i, at, state.points); return }
            if (st.streak >= HelixRules.FIRE) {
                events += HelixHappening(HelixEvent.SMASH, i, at, st.streak)
                state = st.copy(y = i - HelixRules.BALL, vy = -HelixRules.BOUNCE, time = time, streak = 0, passed = st.passed + 1, smashed = (st.smashed + i).filter { it > i - 6 }, points = st.points + 3 + st.streak, bounces = st.bounces + 1)
                return
            }
            if (what == 2) {
                events += HelixHappening(HelixEvent.BURST, i, at)
                if (st.endless) { over = true; state = st.copy(y = i - HelixRules.BALL, vy = 0f, time = time); events += HelixHappening(HelixEvent.OVER, i, count = st.points); return }
                // Start again just above this ring, over its nearest plate.
                val k = (0 until HelixRules.SLICES).filter { r.slices[it] == 0 }.minByOrNull { k -> abs(((k + .5f) * HelixRules.ARC - at + 540f) % 360f - 180f) } ?: 0
                val shift = at - (k + .5f) * HelixRules.ARC
                state = st.copy(y = i - .75f, vy = -2f, time = time, turn = ((st.turn + shift) % 360f + 360f) % 360f, streak = 0, fails = st.fails + 1)
                return
            }
            events += HelixHappening(HelixEvent.BOUNCE, i, at, st.bounces)
            state = st.copy(y = i - HelixRules.BALL, vy = -HelixRules.BOUNCE, time = time, streak = 0, bounces = st.bounces + 1)
            return
        }
        state = state.copy(y = y, vy = vy, time = time)
    }

    private fun pass(i: Int, at: Float) {
        val s = state; val streak = s.streak + 1
        state = s.copy(streak = streak, passed = s.passed + 1, points = s.points + streak)
        events += HelixHappening(HelixEvent.PASS, i, at, streak)
        if (streak == HelixRules.FIRE) events += HelixHappening(HelixEvent.FIRE, i)
    }

    fun toState() = state
}
