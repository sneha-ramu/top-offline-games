package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Colour Grab. A grid of [ColourGrab.W] x [ColourGrab.H] cells; each of two to four painters owns a corner. Each painter's
 * nozzle swings to and fro over the board from their corner; a tap fires a blob of paint along it. The blob flies over
 * the painter's own colour and splats on the first cell that is not theirs, painting a round patch (over anyone's
 * paint, but never on another painter's home). Then:
 *   - paint cut off from its own home dries to grey;
 *   - any ground the painter has closed in (that cannot reach the board's edge without crossing their paint) becomes theirs.
 * A round lasts [ColourGrab.ROUND] seconds; most cells wins. The board is saved after every splat.
 */

@Serializable
data class ColourGrabState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val seats: Int = 4, val people: Int = 2,
    /** Owner of each cell, row by row: -1 nobody, 0..3 a painter. */
    val cells: List<Int> = emptyList(), val time: Float = 0f,
    val won: List<Int> = listOf(0, 0, 0, 0), val rounds: Int = 0, val seed: Int = 1
) {
    val over get() = time >= ColourGrab.ROUND
    fun count(p: Int) = cells.count { it == p }
    /** The painter with the most ground, or -1 if the lead is shared. */
    val leader: Int get() { val c = (0 until seats).map { count(it) }; val top = c.maxOrNull() ?: 0; return if (c.count { it == top } == 1) c.indexOf(top) else -1 }
}

data class ColourGrabSplat(val x: Int, val y: Int, val painted: Int, val taken: Int, val closed: Int, val dried: Int)

object ColourGrab {
    const val W = 13
    const val H = 19
    const val ROUND = 60f
    const val RADIUS = 1.75f
    /** Fastest a painter may fire, in seconds between blobs. */
    const val COOL = .16f
    /** How long the nozzle takes to swing across and back. */
    const val SWEEP = 2.6f
    fun skill(level: Int) = 1f - exp(-(level - 1) / 8f)

    /** Corners: 0 lower left, 1 upper right, 2 lower right, 3 upper left. */
    fun corner(p: Int): Pair<Int, Int> = when (p) { 0 -> 0 to H - 1; 1 -> W - 1 to 0; 2 -> W - 1 to H - 1; else -> 0 to 0 }
    fun home(p: Int): List<Pair<Int, Int>> { val (cx, cy) = corner(p); val dx = if (cx == 0) 1 else -1; val dy = if (cy == 0) 1 else -1; return listOf(cx to cy, cx + dx to cy, cx to cy + dy, cx + dx to cy + dy) }
    fun isHome(x: Int, y: Int, seats: Int): Int = (0 until seats).firstOrNull { p -> home(p).any { it.first == x && it.second == y } } ?: -1

    fun start(level: Int, endless: Boolean, two: Boolean, seats: Int, people: Int, seed: Int, won: List<Int> = listOf(0, 0, 0, 0), rounds: Int = 0): ColourGrabState {
        val cells = MutableList(W * H) { -1 }
        for (p in 0 until seats) for ((x, y) in home(p)) cells[y * W + x] = p
        return ColourGrabState(level, endless, two, seats, people, cells, 0f, won, rounds, seed)
    }

    /** The nozzle's direction for painter [p] at time [t]: it swings across the quarter that faces the board. */
    fun aim(p: Int, t: Float): Float {
        val (cx, cy) = corner(p); val base = atan2(if (cy == 0) 1f else -1f, if (cx == 0) 1f else -1f)
        val phase = ((t / SWEEP + p * .37f) % 1f); val k = if (phase < .5f) phase * 2 else 2 - phase * 2
        val s = k * k * (3 - 2 * k)
        return base + (s - .5f) * (PI.toFloat() / 2 * .92f)
    }
    /** The middle of the painter's corner cell, in cells. */
    fun origin(p: Int): Pair<Float, Float> { val (cx, cy) = corner(p); return cx + .5f to cy + .5f }

    /** Where a blob fired along [angle] by [p] lands: the first cell on its way that is not theirs, or the last cell on the board. */
    fun landing(s: ColourGrabState, p: Int, angle: Float): Pair<Int, Int> {
        val (ox, oy) = origin(p); val dx = cos(angle); val dy = sin(angle); var last = corner(p); var d = .5f
        while (d < W + H) {
            val x = (ox + dx * d).toInt(); val y = (oy + dy * d).toInt(); val fx = ox + dx * d; val fy = oy + dy * d
            if (fx < 0f || fy < 0f || x >= W || y >= H) return last
            last = x to y; if (s.cells[y * W + x] != p) return last
            d += .25f
        }
        return last
    }

    /** Painter [p] fires along [angle]. Returns the new board and what happened. */
    fun fire(s: ColourGrabState, p: Int, angle: Float): Pair<ColourGrabState, ColourGrabSplat> {
        val (lx, ly) = landing(s, p, angle); val cells = s.cells.toMutableList(); var painted = 0; var taken = 0
        val r = RADIUS; val ri = r.toInt() + 1
        for (y in ly - ri..ly + ri) for (x in lx - ri..lx + ri) {
            if (x !in 0 until W || y !in 0 until H || hypot((x - lx).toFloat(), (y - ly).toFloat()) > r) continue
            val h = isHome(x, y, s.seats); if (h >= 0 && h != p) continue
            val was = cells[y * W + x]; if (was == p) continue
            if (was >= 0) taken++ else painted++; cells[y * W + x] = p
        }
        val dried = dry(cells, s.seats); val closed = close(cells, p, s.seats)
        return s.copy(cells = cells) to ColourGrabSplat(lx, ly, painted, taken, closed, dried)
    }

    /** Paint that cannot reach its own home through its own colour dries to grey. */
    private fun dry(cells: MutableList<Int>, seats: Int): Int {
        var n = 0
        for (q in 0 until seats) { val seen = BooleanArray(W * H); val stack = ArrayDeque<Int>()
            for ((x, y) in home(q)) { val i = y * W + x; if (!seen[i]) { seen[i] = true; stack.add(i) } }
            while (stack.isNotEmpty()) { val i = stack.removeLast(); val x = i % W; val y = i / W
                for ((nx, ny) in listOf(x + 1 to y, x - 1 to y, x to y + 1, x to y - 1)) { if (nx !in 0 until W || ny !in 0 until H) continue; val j = ny * W + nx; if (!seen[j] && cells[j] == q) { seen[j] = true; stack.add(j) } } }
            for (i in cells.indices) if (cells[i] == q && !seen[i]) { cells[i] = -1; n++ } }
        return n
    }

    /** Ground that cannot reach the edge without crossing [p]'s paint, and holds no other home, becomes [p]'s. */
    private fun close(cells: MutableList<Int>, p: Int, seats: Int): Int {
        val out = BooleanArray(W * H); val stack = ArrayDeque<Int>()
        for (x in 0 until W) for (y in listOf(0, H - 1)) { val i = y * W + x; if (cells[i] != p && !out[i]) { out[i] = true; stack.add(i) } }
        for (y in 0 until H) for (x in listOf(0, W - 1)) { val i = y * W + x; if (cells[i] != p && !out[i]) { out[i] = true; stack.add(i) } }
        while (stack.isNotEmpty()) { val i = stack.removeLast(); val x = i % W; val y = i / W
            for ((nx, ny) in listOf(x + 1 to y, x - 1 to y, x to y + 1, x to y - 1)) { if (nx !in 0 until W || ny !in 0 until H) continue; val j = ny * W + nx; if (!out[j] && cells[j] != p) { out[j] = true; stack.add(j) } } }
        var n = 0
        // Each closed pocket, unless another painter's home is in it.
        val done = BooleanArray(W * H)
        for (i0 in cells.indices) { if (out[i0] || cells[i0] == p || done[i0]) continue
            val pocket = ArrayList<Int>(); val st = ArrayDeque<Int>(); st.add(i0); done[i0] = true
            while (st.isNotEmpty()) { val i = st.removeLast(); pocket += i; val x = i % W; val y = i / W
                for ((nx, ny) in listOf(x + 1 to y, x - 1 to y, x to y + 1, x to y - 1)) { if (nx !in 0 until W || ny !in 0 until H) continue; val j = ny * W + nx; if (!done[j] && !out[j] && cells[j] != p) { done[j] = true; st.add(j) } } }
            if (pocket.none { val h = isHome(it % W, it / W, seats); h >= 0 && h != p }) for (i in pocket) { cells[i] = p; n++ }
        }
        return n
    }

    /** Time moves on; at the end the round's leader gets a win. */
    fun tick(s: ColourGrabState, dt: Float) = s.copy(time = min(ROUND, s.time + dt))
    fun next(s: ColourGrabState): ColourGrabState { val l = s.leader; return start(s.level, s.endless, s.two, s.seats, s.people, s.seed + 1, s.won.mapIndexed { i, w -> if (i == l) w + 1 else w }, s.rounds + 1) }
    fun stars(s: ColourGrabState): Int { val me = s.count(0); val second = (1 until s.seats).maxOf { s.count(it) }; return if (me >= second * 2) 3 else if (me >= second * 1.3f) 2 else 1 }

    /** How much painter [p] would gain by firing along [angle] now: new ground, ground taken from others counts double. */
    fun gain(s: ColourGrabState, p: Int, angle: Float): Float { val (n, sp) = fire(s, p, angle); return (n.count(p) - s.count(p)) + sp.taken * .8f }
}

/** A computer painter: it watches its nozzle swing and fires when it points somewhere worth painting. A wiser one fires
 * more often and waits for better shots; a plain one fires slower and sometimes at nothing much. */
class ColourGrabBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var look = 0f; private var cool = 0f
    /** True when the bot fires this step. */
    fun step(s: ColourGrabState, t: Float, dt: Float): Boolean {
        look -= dt; cool -= dt
        if (cool > 0f || look > 0f) return false
        look = .06f + .1f * (1f - k)
        val g = ColourGrab.gain(s, me, ColourGrab.aim(me, t))
        val fire = g >= 1.5f + 2.6f * k || rng.nextFloat() < .04f * (1f - k)
        if (fire) cool = .32f + .6f * (1f - k) + rng.nextFloat() * .2f
        return fire
    }
    companion object { fun mix(level: Int, header: Int) = (ColourGrab.skill(level) + (header - 1) * .12f).coerceIn(0f, 1f) }
}

/** An angle folded into -pi..pi. */
fun colourGrabAngle(a: Float): Float { var x = a; val tau = (2 * PI).toFloat(); while (x > PI) x -= tau; while (x < -PI) x += tau; return x }
