package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

/*
 * Track Meet. Four events: the 100 m and the 110 m hurdles are run by tapping left, right, left, right, the faster and the
 * more evenly the quicker; the hurdles also need a jump just before each hurdle. In the long jump and the javelin you run up
 * the same way, then hold to raise the angle as you near the line and let go before it to jump or throw.
 * Metres along the track are x; the finish of both races is at x = 100 (the hurdles start ten metres further back).
 */

enum class TrackEvent(val title: String, val run: Boolean, val unit: String) {
    SPRINT("100 m", true, "s"), HURDLES("110 m hurdles", true, "s"), LONG_JUMP("Long jump", false, "m"), JAVELIN("Javelin", false, "m")
}

@Serializable
data class TrackState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val seed: Int = 1,
    val round: Int = 0, val turn: Int = 0, val marks: List<List<Float>> = listOf(emptyList(), emptyList()),
    val records: List<Float> = listOf(0f, 0f, 0f, 0f), val medals: List<Int> = listOf(0, 0, 0), val wins: List<Int> = listOf(0, 0)
) {
    /** Levels go through the events in turn; endless and two players likewise, round by round. */
    val event get() = TrackEvent.entries[((if (endless || two) round else level - 1)).mod(4)]
    val tries get() = if (event.run) 1 else 3
    val done get() = marks[0].size >= tries && (!two || marks[1].size >= tries)
    /** Best mark: the lowest time or the longest distance; null with no fair mark. A foul is -1. */
    fun best(who: Int): Float? { val ok = marks[who].filter { it > 0f }; return if (ok.isEmpty()) null else if (event.run) ok.min() else ok.max() }
}

object Athletics {
    const val FINISH = 100f
    const val BOARD = 40f
    const val LINE = 30f
    const val G = 9.81f
    val Hurdles = FloatArray(10) { -10f + 13.72f + 9.14f * it }
    val RivalNames = listOf("Ada", "Ben", "Cleo", "Dev", "Esme", "Femi", "Gus", "Hana", "Ivo", "Juno", "Kai", "Lena")

    fun new(level: Int, seed: Int, endless: Boolean = false, two: Boolean = false) = TrackState(level, endless, two, seed)
    fun strength(s: TrackState) = s.level + if (s.endless) s.round else 0
    fun k(strength: Int) = 1f - exp(-(strength - 1) / 10f)

    /** The three rivals' marks for an event, best first, made from the level so they are the same each try. */
    fun rivals(event: TrackEvent, strength: Int, seed: Int): List<Float> {
        val k = k(strength); val r = Random(seed * 31 + strength * 7 + event.ordinal)
        fun n() = (r.nextFloat() - .5f) * .2f
        return when (event) {
            TrackEvent.SPRINT -> listOf(0f, .45f, .95f).map { lerp(14.6f, 10.5f, k) + it + n() }
            TrackEvent.HURDLES -> listOf(0f, .6f, 1.2f).map { lerp(18.4f, 13.7f, k) + it + n() }
            TrackEvent.LONG_JUMP -> listOf(0f, -.30f, -.65f).map { lerp(4.2f, 6.8f, k) + it + n() }
            TrackEvent.JAVELIN -> listOf(0f, -4f, -9f).map { lerp(46f, 76f, k) + it + n() * 10f }
        }.sortedBy { if (event.run) it else -it }
    }
    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

    /** 1 for gold, 2 silver, 3 bronze, 4 for no medal. */
    fun place(event: TrackEvent, mark: Float?, rivals: List<Float>): Int {
        if (mark == null) return 4
        return 1 + rivals.count { if (event.run) it < mark else it > mark }
    }

    fun better(event: TrackEvent, a: Float, b: Float) = if (event.run) a < b else a > b

    /** A mark is added for whoever had the turn; the next turn follows. */
    fun mark(s: TrackState, m: Float): TrackState {
        val who = s.turn; val marks = s.marks.mapIndexed { i, l -> if (i == who) l + m else l }
        var records = s.records
        if (who == 0 && m > 0f) { val e = s.event.ordinal; val old = records[e]; if (old == 0f || better(s.event, m, old)) records = records.mapIndexed { i, v -> if (i == e) m else v } }
        val n = s.copy(marks = marks, records = records)
        val next = if (!s.two) 0 else if (s.event.run) (if (marks[0].isEmpty()) 0 else 1) else (if (marks[0].size > marks[1].size) 1 else 0)
        return n.copy(turn = next)
    }

    /** The meet moves on to the next event: medals and wins counted. */
    fun next(s: TrackState, seed: Int): TrackState {
        var n = s
        if (s.two) { val a = s.best(0); val b = s.best(1); val w = when { a == null && b == null -> -1; b == null -> 0; a == null -> 1; a == b -> -1; better(s.event, a, b) -> 0; else -> 1 }
            n = n.copy(wins = n.wins.mapIndexed { i, v -> v + if (i == w) 1 else 0 }) }
        else { val p = place(s.event, s.best(0), rivals(s.event, strength(s), s.seed)); if (p <= 3) n = n.copy(medals = n.medals.mapIndexed { i, v -> v + if (i == p - 1) 1 else 0 }) }
        return n.copy(round = s.round + 1, seed = seed, marks = listOf(emptyList(), emptyList()), turn = 0)
    }
    fun stars(place: Int) = when (place) { 1 -> 3; 2 -> 2; else -> 1 }
    fun show(event: TrackEvent, m: Float?): String = when { m == null -> "–"; m < 0f -> "Foul"; event.run -> ((m * 100).toInt() / 100f).let { "${it}".let { t -> if (t.substringAfter('.').length < 2) "${t}0" else t } } + " s"; else -> ((m * 100).toInt() / 100f).let { "${it}".let { t -> if (t.substringAfter('.').length < 2) "${t}0" else t } } + " m" }

    /** Where a rival who finishes in [time] seconds is after [t] seconds: a quick start, then even. */
    fun rivalX(event: TrackEvent, time: Float, t: Float): Float {
        val start = if (event == TrackEvent.HURDLES) -10f else 0f; val len = FINISH - start
        if (t <= 0f) return start
        // Speed builds over the first 1.8 seconds: distance = v (t - 0.9) after that.
        val v = len / (time - .9f)
        val d = if (t < 1.8f) v * t * t / 3.6f else v * (t - .9f)
        return start + d
    }
}

/**
 * One go at one event, played second by second. [tap] is a step with the left (0) or right (1) foot; [press] and [release]
 * work the jump or the throw. [clapAt] is when the clapper sounds: a step before that is a false start.
 */
class TrackRun(val event: TrackEvent, val clapAt: Float) {
    var t = 0f; var x = if (event == TrackEvent.HURDLES) -10f else 0f; var v = 0f; var y = 0f; var vy = 0f
    var air = false; var airT = 0f; var lastFoot = -1; var lastTap = -9f
    var falseStart = false; var finished = false; var finishTime = 0f; var mark: Float? = null; var foul = false
    var steps = 0; var phase = 0f
    // Field events: holding raises the angle.
    var holding = false; var angle = 0f; var plantX = 0f; var thrown = false
    // The javelin in flight: start, length and time.
    var jx = 0f; var jLen = 0f; var jT = 0f; var jFly = 0f; var jAngle = 0f
    val down = BooleanArray(Athletics.Hurdles.size); var hit = -1; var lastHit = -9f
    val top = when (event) { TrackEvent.SPRINT -> 12.4f; TrackEvent.HURDLES -> 11.4f; TrackEvent.LONG_JUMP -> 11.8f; TrackEvent.JAVELIN -> 10.2f }
    var events = 0

    fun tap(foot: Int): Boolean {
        if (finished) return true
        if (t < clapAt) { falseStart = true; return false }
        if (air || thrown || holding && event != TrackEvent.JAVELIN || event == TrackEvent.LONG_JUMP && plantX != 0f) return true
        if (t - lastTap < .055f) return true
        // A knocked hurdle costs a stumble: steps do nothing for a moment.
        if (t - lastHit < .3f) return true
        val k = if (foot == lastFoot) .35f else 1f
        v += 2.5f * (1f - v / top).coerceAtLeast(0f) * k
        lastFoot = foot; lastTap = t; steps++
        return true
    }

    fun press() {
        if (finished || t < clapAt) return
        when (event) {
            TrackEvent.HURDLES -> if (!air) { air = true; airT = 0f; vy = 2.4f; v *= .985f }
            TrackEvent.LONG_JUMP -> if (!air && !holding && plantX == 0f) { holding = true; plantX = x; angle = 6f }
            TrackEvent.JAVELIN -> if (!holding && !thrown) { holding = true; plantX = x; angle = 8f }
            else -> {}
        }
    }

    fun release() {
        if (!holding) return
        holding = false
        when (event) {
            TrackEvent.LONG_JUMP -> {
                // Taking off past the end of the board is a foul.
                if (x > Athletics.BOARD) foul = true
                val a = angle * PI.toFloat() / 180f; val vx = v * cos(a); vy = min(v * sin(a), 3.7f); v = vx; air = true; airT = 0f; y = 0f
            }
            TrackEvent.JAVELIN -> {
                if (x > Athletics.LINE) foul = true
                val s = 18f + 1.25f * v; val a = angle.coerceIn(0f, 76f)
                jLen = s * s / Athletics.G * .82f * sin(PI.toFloat() * a / 76f); jx = x + .6f; jT = 0f; jFly = .9f + jLen / 34f; jAngle = angle; thrown = true
            }
            else -> {}
        }
    }

    fun step(dt: Float) {
        t += dt
        if (finished) { v = max(0f, v - 6f * dt); x += v * dt; phase += v * dt / 4.4f; return }
        if (t < clapAt) return
        if (holding) angle = min(angle + 42f * dt, 70f)
        // Legs tire without steps.
        val drag = if (air || holding && event == TrackEvent.LONG_JUMP) .12f else if (thrown || event == TrackEvent.LONG_JUMP && plantX != 0f && !holding) 2.5f else .55f
        v = max(0f, v - drag * v * dt - (if (v < 1.2f && !air) .4f * dt else 0f))
        val x0 = x
        x += v * dt; if (!air) phase += v * dt / 4.4f
        when (event) {
            TrackEvent.SPRINT -> if (x >= Athletics.FINISH) finish(x0, dt)
            TrackEvent.HURDLES -> {
                if (air) { airT += dt; y = max(0f, vy * airT - 4.9f * airT * airT); if (airT > .1f && y <= 0f) { air = false; y = 0f } }
                for (i in Athletics.Hurdles.indices) { val h = Athletics.Hurdles[i]
                    if (!down[i] && x0 < h && x >= h) { val clear = air && airT in .08f..(2 * vy / 9.81f - .06f); if (!clear) { down[i] = true; v *= .4f; hit = i; lastHit = t; events++ } } }
                if (x >= Athletics.FINISH) finish(x0, dt)
            }
            TrackEvent.LONG_JUMP -> {
                if (air) { airT += dt; y = vy * airT - 4.9f * airT * airT
                    if (airT > .15f && y <= 0f) { y = 0f; air = false; val land = x + .9f; mark = if (foul) -1f else land - Athletics.BOARD; finished = true; finishTime = t; v = 1.5f } }
                // Past the end of the board without jumping: a foul.
                else if (x > Athletics.BOARD + 2.5f) { foul = true; mark = -1f; finished = true; finishTime = t; holding = false }
                else if (holding && angle >= 70f) release()
            }
            TrackEvent.JAVELIN -> {
                if (thrown) { jT += dt; v = max(0f, v - 5f * dt); if (jT >= jFly && mark == null) { mark = if (foul) -1f else jx + jLen - Athletics.LINE; finished = true; finishTime = t } }
                else if (x > Athletics.LINE + 3f) { foul = true; mark = -1f; finished = true; finishTime = t; thrown = false; holding = false }
                else if (holding && angle >= 70f) release()
            }
        }
    }

    private fun finish(x0: Float, dt: Float) { val k = ((Athletics.FINISH - x0) / (x - x0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f); finishTime = t - dt + dt * k; mark = finishTime - clapAt; finished = true }

    /** The javelin's place in flight: x, height and its tilt in degrees. */
    fun javelin(): Triple<Float, Float, Float> {
        val u = (jT / jFly).coerceIn(0f, 1f); val h = jLen * tan(jAngle * PI.toFloat() / 180f) / 4f
        val px = jx + jLen * u; val py = 1.9f * (1f - u) + 4f * h * u * (1f - u)
        val slope = (4f * h * (1f - 2f * u) - 1.9f) / jLen.coerceAtLeast(1f)
        return Triple(px, py, (kotlin.math.atan(slope) * 180f / PI.toFloat()))
    }
}
