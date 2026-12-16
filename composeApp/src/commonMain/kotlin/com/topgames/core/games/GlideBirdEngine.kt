package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Glide Bird: a round little bird flies on by itself; a tap gives one soft flap and it glides down again. It passes
 * through gaps between stone pillars. The world is 16 high, y grows down, x is the distance flown.
 * Gaps are made so they can always be reached: the step from one gap to the next is never more than the bird can climb
 * or sink in the time between them (the test flies every course with a bot to prove it).
 * Levels: a course of gates with a flag every five; a bump only takes the bird back to the last flag, and the level ends
 * at the nest. Endless: gates for ever, a bump ends the flight, the number of gates is the score.
 */
@Serializable data class GlideState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    /** Gates behind the bird. */
    val passed: Int = 0,
    /** Gates behind the last flag: where a bump sends the bird back to. */
    val flag: Int = 0,
    val bumps: Int = 0, val berries: Int = 0, val points: Int = 0,
    /** Berries before this one are eaten. */
    val eaten: Int = 0
) { val isUsable get() = level >= 1 && passed >= 0 && flag in 0..passed && bumps >= 0 && points >= 0 && eaten >= 0 }

class GlideGate(val i: Int, val x: Float, val mid: Float, val gap: Float, val flag: Boolean, val berry: Float?) {
    val top get() = mid - gap / 2
    val bottom get() = mid + gap / 2
}

enum class GlideEvent { FLAP, GATE, FLAG, BERRY, BUMP, BACK, WON, OVER }

object Glide {
    const val H = 16f; const val GROUND = 14.4f; const val R = .56f; const val HIT = .40f; const val W = 2.1f; const val FIRST = 9f
    const val G = 24f; const val FLAP = -8.0f; const val FALL = 8.6f; const val EVERY = 5; const val HZ = 120

    /** 0 at the start, 1 at the hardest; levels climb slowly, Endless climbs with every gate. */
    fun tough(s: GlideState, i: Int) = if (s.endless) min(1f, i / 80f) else min(1f, (s.level - 1) / 40f)
    fun gates(s: GlideState) = if (s.endless) Int.MAX_VALUE else 8 + min(s.level, 32)
    fun gap(t: Float) = 5.9f - 1.85f * t
    fun spacing(t: Float) = 7.8f - 1.6f * t
    fun speed(s: GlideState, i: Int) = 3.4f + 1.3f * tough(s, i)
    /** How far one gap may sit above or below the last. */
    fun shift(t: Float) = 1.5f + 1.5f * t
    fun stars(bumps: Int) = if (bumps == 0) 3 else if (bumps <= 2) 2 else 1
    /** Landscapes take turns: meadow, blossom, autumn, snow. */
    fun land(s: GlideState, passed: Int) = if (s.endless) (passed / 15 + s.seed) % 4 else (s.level - 1) % 4
    fun new(level: Int, endless: Boolean, seed: Int) = GlideState(level, endless, if (endless) seed else level * 977 + 13)

    /** Adds gates to [into] until it holds [upTo] of them. Always the same course for the same state. */
    fun course(s: GlideState, upTo: Int, into: ArrayList<GlideGate>) {
        val last = min(upTo, gates(s))
        while (into.size < last) {
            val i = into.size; val t = tough(s, i); val gap = gap(t); val r = Random(s.seed * 7919L + i * 104729L)
            val lo = 1.25f + gap / 2; val hi = GROUND - 1.35f - gap / 2
            val prev = into.lastOrNull()
            val mid = if (prev == null) (lo + hi) / 2 + .6f else {
                // Lean towards the middle when near an edge, so the course keeps swinging.
                val room = shift(t); val pull = ((lo + hi) / 2 - prev.mid) / (hi - lo); val k = (r.nextFloat() * 2 - 1 + pull * 1.2f).coerceIn(-1f, 1f)
                (prev.mid + k * room).coerceIn(lo, hi)
            }
            val x = if (prev == null) FIRST else prev.x + spacing(t)
            val berry = if (i > 0 && r.nextFloat() < .6f) (mid + (prev?.mid ?: mid)) / 2 + (r.nextFloat() - .5f) * .8f else null
            into += GlideGate(i, x, mid, gap, (i + 1) % EVERY == 0, berry)
        }
    }
    /** Where a berry hangs: halfway to its gate from the one before. */
    fun berryX(g: GlideGate, prev: GlideGate?) = if (prev == null) g.x - 3f else (prev.x + W + g.x) / 2
}

class GlideRun(val start: GlideState) {
    val gates = ArrayList<GlideGate>()
    val events = ArrayList<GlideEvent>()
    var x = 0f; private set
    var y = 0f; private set
    var vy = 0f; private set
    var px = 0f; private set
    var py = 0f; private set
    var passed = start.passed; private set
    var flag = start.flag; private set
    var bumps = start.bumps; private set
    var berries = start.berries; private set
    var points = start.points; private set
    var eaten = start.eaten; private set
    /** Seconds since the bump, while the bird tumbles; -1 while flying. */
    var down = -1f; private set
    var done = false; private set
    var over = false; private set
    /** Seconds since the last flap, for the wing. */
    var since = 9f; private set
    val total = Glide.gates(start)

    init { place(passed) }

    fun gate(i: Int): GlideGate? { if (i < 0 || i >= total) return null; Glide.course(start, i + 1, gates); return gates[i] }
    val next get() = gate(passed)
    val speed get() = Glide.speed(start, passed)
    /** Where the nest stands at the end of a level. */
    val nestX get() = if (start.endless) Float.MAX_VALUE else gate(total - 1)!!.x + Glide.W + 4.2f
    val nestY get() = if (start.endless) 0f else (gate(total - 1)!!.mid + 1.2f).coerceAtMost(Glide.GROUND - 3.5f)
    val progress get() = if (start.endless) 0f else passed / total.toFloat()

    /** Puts the bird safely between two gates: just after [n] gates, at the height of the last gap. */
    private fun place(n: Int) {
        val g = gate(n - 1); x = if (g == null) 0f else g.x + Glide.W + .7f; y = g?.mid ?: (gate(0)!!.mid - .3f); vy = 0f; px = x; py = y; down = -1f; passed = n
    }

    fun flap() { if (done || over || down >= 0f || (!start.endless && passed >= total)) return; vy = Glide.FLAP; since = 0f; events += GlideEvent.FLAP }

    fun step(dt: Float) {
        px = x; py = y
        if (done) return
        if (down >= 0f) {
            down += dt; vy = min(Glide.FALL * 1.4f, vy + Glide.G * dt); y = min(Glide.GROUND - Glide.R * .8f, y + vy * dt)
            if (down > 1.0f && !start.endless) { place(flag); events += GlideEvent.BACK }
            return
        }
        if (over) return
        // Past the last gate the bird glides home to the nest by itself.
        if (!start.endless && passed >= total) { since += dt; vy += ((nestY - y) * 2.2f - vy) * min(1f, dt * 5f); y += vy * dt; x += speed * dt; if (x >= nestX) { done = true; events += GlideEvent.WON }; return }
        since += dt; vy = min(Glide.FALL, vy + Glide.G * dt); y += vy * dt; x += speed * dt
        if (y < Glide.R) { y = Glide.R; vy = max(vy, 0f) }
        if (y + Glide.HIT > Glide.GROUND) { bump(); return }
        for (i in passed - 1..passed) { val g = gate(i) ?: continue; if (hits(g)) { bump(); return } }
        // The berry hangs before the next gate.
        val g = next
        if (g != null && g.i >= eaten && g.berry != null && hypot(Glide.berryX(g, gate(g.i - 1)) - x, g.berry - y) < .95f) { eaten = g.i + 1; berries++; points += 5; events += GlideEvent.BERRY }
        if (g != null && x - Glide.HIT > g.x + Glide.W) {
            passed++; points += 10; events += GlideEvent.GATE
            if (g.flag) { flag = passed; points += 20; events += GlideEvent.FLAG }
        }
        if (!start.endless && passed >= total && x >= nestX) { done = true; events += GlideEvent.WON }
    }

    /** The bird is round and the pillars have round corners, so it slides past an edge it only grazes. */
    private fun hits(g: GlideGate): Boolean {
        if (x + Glide.HIT < g.x || x - Glide.HIT > g.x + Glide.W) return false
        val cx = x.coerceIn(g.x, g.x + Glide.W)
        fun near(top: Float, bottom: Float) = y.coerceIn(top, bottom).let { cy -> hypot(x - cx, y - cy) < Glide.HIT }
        return near(-9f, g.top) || near(g.bottom, Glide.GROUND + 5f)
    }

    private fun bump() {
        bumps++; down = 0f; vy = -4f; events += GlideEvent.BUMP
        if (start.endless) { over = true; events += GlideEvent.OVER }
    }

    fun toState() = start.copy(passed = if (down >= 0f) flag else passed, flag = flag, bumps = bumps, berries = berries, points = points, eaten = eaten)
}
