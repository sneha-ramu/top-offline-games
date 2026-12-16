package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.floor
import kotlin.math.min
import kotlin.random.Random

/**
 * Ball Smash: a stack of plates turns round a pole. Hold and the ball smashes down through them, one plate at a time; let
 * go and it bounces where it is. Dark plates cannot be broken: meet one while holding and the ball bounces off with a
 * crack (in a level that costs a star and nothing else; in Endless it ends the run). Smash enough plates without letting
 * go and the fever bar fills: for a few seconds the ball is white hot and breaks dark plates too.
 * Plate i's slices are [SLICES] of 45 degrees; the one under the ball is (90 - the plate's turn) on that plate.
 */
@Serializable data class SmashState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    /** The top whole plate. */
    val top: Int = 0, val time: Float = 0f, val wait: Float = 0f,
    val heat: Float = 0f, val fever: Float = 0f, val run: Int = 0,
    val fails: Int = 0, val points: Int = 0
) { val isUsable get() = level >= 1 && top >= 0 && (endless || top <= SmashRules.plates(level)) && time.isFinite() && heat in 0f..1f && fever >= 0f }

enum class SmashEvent { SMASH, DARK, FEVER, COOL, WON, OVER }
class SmashHappening(val event: SmashEvent, val plate: Int = 0, val at: Float = 0f, val count: Int = 0)

/** One plate: 0 coloured, 1 dark, for each slice; its turn is offset + way * spin * time. */
class SmashPlate(val slices: IntArray, val offset: Float, val way: Float, val goal: Boolean = false)

object SmashRules {
    const val SLICES = 8; const val ARC = 45f; const val GAP = .072f; const val HEAT = 14f; const val FEVER = 3.2f
    fun plates(level: Int) = min(150, 36 + level * 3)
    fun spin(level: Int, endless: Boolean, top: Int) = if (endless) min(210f, 95f + top * .35f) else min(200f, 85f + level * 5f)
    private fun hard(level: Int, endless: Boolean, i: Int) = if (endless) 1f + i / 25f else level + i * 3f / plates(level)
    /** Twist between plates, a shape for the stack: straight, a slow spiral or a fast one. */
    fun twist(level: Int, seed: Int) = listOf(0f, 7f, -7f, 15f, -12f)[(seed + level) % 5]

    fun plate(level: Int, endless: Boolean, seed: Int, i: Int): SmashPlate {
        if (!endless && i >= plates(level)) return SmashPlate(IntArray(SLICES), 0f, 1f, goal = true)
        val r = Random(seed * 6151L + (i / 4) * 92821L + 7); val d = hard(level, endless, i)
        val s = IntArray(SLICES)
        // Plates come in runs of four that share their dark pattern, so a gap can be learned and used.
        val dark = when { i < 3 -> 0; d < 2 -> if (r.nextFloat() < .4f) 1 else 0; d < 5 -> 1 + r.nextInt(2); d < 10 -> 2 + r.nextInt(2); d < 20 -> 3 + r.nextInt(2); else -> 4 + r.nextInt(2) }
        val start = r.nextInt(SLICES); val split = d >= 6 && r.nextBoolean()
        for (k in 0 until dark) s[(start + if (split && k >= dark / 2) k + 2 else k) % SLICES] = 1
        // Every so often a plate with no dark at all, a breather.
        if (i % 13 == 6 || i % 4 != 0 && r.nextFloat() < .08f) s.fill(0)
        val way = if (d >= 12 && (i / 4) % 4 == 3) -1f else 1f
        return SmashPlate(s, i * twist(level, seed), way)
    }

    fun turnOf(p: SmashPlate, spin: Float, time: Float) = p.offset + p.way * spin * time
    /** What the ball meets: dark only when its middle is well inside a dark slice, so grazing an edge is forgiven. */
    fun under(p: SmashPlate, spin: Float, time: Float): Int {
        val at = ((90f - turnOf(p, spin, time)) % 360f + 360f) % 360f; val k = floor(at / ARC).toInt().coerceIn(0, SLICES - 1)
        if (p.slices[k] == 0) return 0
        val into = at - k * ARC; if (into >= 5f && ARC - into >= 5f) return 1
        return p.slices[if (into < 5f) (k + SLICES - 1) % SLICES else (k + 1) % SLICES]
    }

    fun new(level: Int, endless: Boolean, seed: Int) = SmashState(level, endless, if (endless) seed else level * 53 + 11)
}

class SmashRun(start: SmashState) {
    var state = start; private set
    val events = ArrayList<SmashHappening>()
    var done = false; private set
    var over = false; private set
    var holding = false
    private val cache = HashMap<Int, SmashPlate>()
    fun plate(i: Int) = cache.getOrPut(i) { SmashRules.plate(state.level, state.endless, state.seed, i) }.also { if (cache.size > 120) cache.keys.filter { it < i - 4 }.forEach(cache::remove) }
    val spin get() = SmashRules.spin(state.level, state.endless, state.top)
    val hot get() = state.fever > 0f
    /** Would the ball meet dark if it struck right now? */
    fun darkNow() = !plate(state.top).goal && SmashRules.under(plate(state.top), spin, state.time) == 1

    fun step(dt: Float) {
        if (done || over) return
        var s = state.copy(time = state.time + dt)
        if (s.fever > 0f) { val f = s.fever - dt; s = s.copy(fever = maxOf(0f, f), heat = maxOf(0f, f / SmashRules.FEVER)); if (f <= 0f) events += SmashHappening(SmashEvent.COOL) }
        if (!holding) { state = s.copy(wait = 0f, run = 0, heat = if (s.fever > 0f) s.heat else maxOf(0f, s.heat - dt * .35f)); return }
        var wait = s.wait - dt
        while (wait <= 0f && !done && !over) {
            wait += SmashRules.GAP
            val p = plate(s.top)
            if (p.goal) { s = s.copy(points = s.points + 10); done = true; events += SmashHappening(SmashEvent.WON, s.top, count = s.points); break }
            val dark = SmashRules.under(p, spin, s.time) == 1
            if (dark && s.fever <= 0f) {
                events += SmashHappening(SmashEvent.DARK, s.top)
                holding = false
                if (s.endless) { over = true; events += SmashHappening(SmashEvent.OVER, s.top, count = s.points) }
                else s = s.copy(fails = s.fails + 1, heat = 0f)
                s = s.copy(wait = 0f, run = 0); state = s; return
            }
            val run = s.run + 1; val gain = s.fever <= 0f
            var heat = if (gain) min(1f, s.heat + 1f / SmashRules.HEAT) else s.heat
            var fever = s.fever
            events += SmashHappening(SmashEvent.SMASH, s.top, count = run)
            if (gain && heat >= 1f) { fever = SmashRules.FEVER; heat = 1f; events += SmashHappening(SmashEvent.FEVER, s.top) }
            s = s.copy(top = s.top + 1, run = run, heat = heat, fever = fever, points = s.points + if (s.fever > 0f) 2 else 1)
        }
        state = s.copy(wait = wait)
    }

    fun toState() = state
}
