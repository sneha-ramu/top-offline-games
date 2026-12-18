package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Cube Twist: a colour cube of [n] by [n] by [n] (2, 3 or 4). Every side starts mixed; turn layers until each side is one colour.
 * [cells] holds the colour (0..5) of every sticker, in the fixed order of [CubeTwist.Slots]. A twist is one number: see [CubeTwist.code].
 * [scramble] is how the cube was mixed, [twists] the player's turns since then (undone turns leave it), [ahead] the turns that redo can bring back.
 */
@Serializable
data class CubeTwistState(
    val level: Int, val endless: Boolean, val n: Int, val scramble: List<Int>, val start: List<Int>,
    val cells: List<Int> = start, val twists: List<Int> = emptyList(), val ahead: List<Int> = emptyList(),
    val seconds: Int = 0, val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object CubeTwist {
    /** White, yellow, green, blue, orange, red: the sides that look +y, -y, +z, -z, -x, +x. */
    val Normals = listOf(intArrayOf(0, 1, 0), intArrayOf(0, -1, 0), intArrayOf(0, 0, 1), intArrayOf(0, 0, -1), intArrayOf(-1, 0, 0), intArrayOf(1, 0, 0))

    /** One sticker: the little cube it sits on (coordinates -(n-1)..n-1 in steps of 2) and the side it faces (an index into [Normals]). */
    class Slot(val x: Int, val y: Int, val z: Int, val face: Int) { fun at(a: Int) = when (a) { 0 -> x; 1 -> y; else -> z } }

    class Shape(val n: Int) {
        val slots: List<Slot>
        private val index = HashMap<Long, Int>()
        /** For every twist code, where every sticker goes. */
        val perms: Array<IntArray>
        init {
            val out = ArrayList<Slot>(); val e = n - 1
            for (f in 0..5) { val nv = Normals[f]; for (a in 0 until n) for (b in 0 until n) {
                val u = -e + 2 * a; val v = -e + 2 * b
                val p = when { nv[0] != 0 -> intArrayOf(nv[0] * e, u, v); nv[1] != 0 -> intArrayOf(u, nv[1] * e, v); else -> intArrayOf(u, v, nv[2] * e) }
                out += Slot(p[0], p[1], p[2], f) } }
            slots = out; slots.forEachIndexed { i, s -> index[key(s.x, s.y, s.z, s.face)] = i }
            perms = Array(3 * n * 2) { code ->
                val (axis, layer, dir) = split(n, code); val c = -e + 2 * layer
                IntArray(slots.size) { i -> val s = slots[i]; if (s.at(axis) != c) i else { val (q, f) = turn(intArrayOf(s.x, s.y, s.z), s.face, axis, dir); index.getValue(key(q[0], q[1], q[2], f)) } }
            }
        }
        /** The sticker on the little cube at x, y, z facing side [f], or -1. */
        fun slotOf(x: Int, y: Int, z: Int, f: Int): Int = index[key(x, y, z, f)] ?: -1
        private fun key(x: Int, y: Int, z: Int, f: Int) = ((x + 8L) * 32 + (y + 8)) * 32 * 8 + (z + 8) * 8 + f
    }

    private val shapes = HashMap<Int, Shape>()
    fun shape(n: Int): Shape = shapes.getOrPut(n) { Shape(n) }

    /** A twist turns layer [layer] (0 at the negative end) about [axis] (0 x, 1 y, 2 z) a quarter turn: [dir] 1 is anticlockwise looking from the + end. */
    fun code(n: Int, axis: Int, layer: Int, dir: Int) = (axis * n + layer) * 2 + (if (dir > 0) 0 else 1)
    fun split(n: Int, code: Int): Triple<Int, Int, Int> = Triple(code / 2 / n, code / 2 % n, if (code % 2 == 0) 1 else -1)
    fun inverse(code: Int) = code xor 1

    /** Turns a point and a side a quarter turn about [axis]. */
    fun turn(p: IntArray, face: Int, axis: Int, dir: Int): Pair<IntArray, Int> {
        fun rot(v: IntArray): IntArray = when (axis) {
            0 -> if (dir > 0) intArrayOf(v[0], -v[2], v[1]) else intArrayOf(v[0], v[2], -v[1])
            1 -> if (dir > 0) intArrayOf(v[2], v[1], -v[0]) else intArrayOf(-v[2], v[1], v[0])
            else -> if (dir > 0) intArrayOf(-v[1], v[0], v[2]) else intArrayOf(v[1], -v[0], v[2])
        }
        val nv = rot(Normals[face]); val f = Normals.indexOfFirst { it.contentEquals(nv) }
        return rot(p) to f
    }

    fun apply(n: Int, cells: List<Int>, code: Int): List<Int> { val p = shape(n).perms[code]; val out = IntArray(cells.size); for (i in cells.indices) out[p[i]] = cells[i]; return out.toList() }
    fun solvedCells(n: Int) = shape(n).slots.map { it.face }
    /** Every side is one colour, whichever way round the cube is held. */
    fun solved(n: Int, cells: List<Int>): Boolean { val per = n * n; for (f in 0..5) { val c = cells[f * per]; for (k in 1 until per) if (cells[f * per + k] != c) return false }; return true }
    fun solved(s: CubeTwistState) = solved(s.n, s.cells)
    /** How many stickers already match the colour most common on their side: a gentle measure of how close the cube is. */
    fun closeness(s: CubeTwistState): Float {
        val per = s.n * s.n; var good = 0
        for (f in 0..5) { val counts = IntArray(6); for (k in 0 until per) counts[s.cells[f * per + k]]++; good += counts.max() }
        return ((good / (per * 6f) - .4f) / .6f).coerceIn(0f, 1f)
    }

    fun twist(s: CubeTwistState, code: Int): CubeTwistState {
        val t = if (s.twists.isNotEmpty() && s.twists.last() == inverse(code)) s.twists.dropLast(1) else s.twists + code
        return s.copy(cells = apply(s.n, s.cells, code), twists = t, ahead = emptyList())
    }
    fun undo(s: CubeTwistState): CubeTwistState { val c = s.twists.lastOrNull() ?: return s; return s.copy(cells = apply(s.n, s.cells, inverse(c)), twists = s.twists.dropLast(1), ahead = s.ahead + c) }
    fun redo(s: CubeTwistState): CubeTwistState { val c = s.ahead.lastOrNull() ?: return s; return s.copy(cells = apply(s.n, s.cells, c), twists = s.twists + c, ahead = s.ahead.dropLast(1)) }
    fun restart(s: CubeTwistState) = s.copy(cells = s.start, twists = emptyList(), ahead = emptyList())
    /** The last turn the player made, so the screen can show undo turning it back. */
    fun lastTwist(s: CubeTwistState) = s.twists.lastOrNull()

    fun stars(s: CubeTwistState) = when { s.hints == 0 -> 3; s.hints <= 3 -> 2; else -> 1 }
    fun score(s: CubeTwistState) = (s.n * 30 + s.scramble.size * 6 - s.hints * 5).coerceAtLeast(20)

    // ==================== MAKING ====================

    class Plan(val n: Int, val twists: Int)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(2, level)
        level <= 6 -> Plan(3, level - 3)
        level <= 9 -> Plan(2, level - 3)
        level <= 14 -> Plan(3, level - 6)
        level <= 17 -> Plan(2, 11)
        level <= 22 -> Plan(3, level - 9)
        level % 4 == 0 -> Plan(4, (3 + (level - 23) / 6).coerceAtMost(30))
        level % 4 == 1 -> Plan(2, 14)
        else -> Plan(3, (13 + (level - 23) / 3).coerceAtMost(25))
    }

    /** [k] random turns, never one that cancels or repeats the layer just turned, so the cube really is that far from done. */
    fun mix(n: Int, k: Int, rng: Random): List<Int> {
        val out = ArrayList<Int>(); var lastAxis = -1; var lastLayer = -1
        while (out.size < k) {
            val axis = rng.nextInt(3); val layer = rng.nextInt(n)
            // On small mixes keep to different layers of different axes in a row, so no two turns undo each other.
            if (axis == lastAxis && (layer == lastLayer || k <= 6)) continue
            // Middle layers of a 3 by 3 are left out of short mixes: they are hard to see.
            if (k <= 4 && n == 3 && layer == 1) continue
            out += code(n, axis, layer, if (rng.nextBoolean()) 1 else -1); lastAxis = axis; lastLayer = layer
        }
        return out
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, n: Int = 0, twists: Int = 0, done: Int = 0, points: Int = 0): CubeTwistState {
        val p = if (n > 0) Plan(n, twists) else plan(level); val rng = Random(seed)
        while (true) {
            val m = mix(p.n, p.twists, rng); var c = solvedCells(p.n); for (x in m) c = apply(p.n, c, x)
            if (!solved(p.n, c)) return CubeTwistState(level, endless, p.n, m, c, done = done, points = points)
        }
    }
    /** Endless: a full mix of the chosen size; [size] 0 for 2 by 2, 1 for 3 by 3, 2 for 4 by 4. */
    fun endless(seed: Int, size: Int, done: Int, points: Int) = (size.coerceIn(0, 2) + 2).let { n -> new(1, seed, true, n, when (n) { 2 -> 14; 3 -> 22; else -> 34 }, done, points) }

    // ==================== HINTS ====================

    /** The way back: every turn so far, the mix first, taken back in reverse order, with turns that cancel left out. */
    fun wayBack(s: CubeTwistState): List<Int> {
        val all = ArrayList<Int>(); for (c in s.scramble + s.twists) { if (all.isNotEmpty() && all.last() == inverse(c)) all.removeAt(all.size - 1) else all += c }
        // Four quarter turns of the same layer are no turn at all.
        var k = 0; while (k + 3 < all.size) { if (all[k] == all[k + 1] && all[k] == all[k + 2] && all[k] == all[k + 3]) { repeat(4) { all.removeAt(k) }; k = (k - 3).coerceAtLeast(0) } else k++ }
        return all.reversed().map { inverse(it) }
    }

    /** A short way to done, if there is one of at most [depth] turns. Turns of one axis are tried in one order only, as they don't touch each other. */
    fun short(n: Int, cells: List<Int>, depth: Int): List<Int>? {
        if (solved(n, cells)) return emptyList()
        val moves = 3 * n * 2
        for (lim in 1..depth) {
            val path = IntArray(lim)
            fun go(c: List<Int>, d: Int, last: Int): Boolean {
                if (d == lim) return solved(n, c)
                for (m in 0 until moves) { if (last >= 0 && (m == inverse(last) || (m / 2 / n == last / 2 / n && m / 2 < last / 2))) continue; path[d] = m; if (go(apply(n, c, m), d + 1, m)) return true }
                return false
            }
            if (go(cells, 0, -1)) return path.toList()
        }
        return null
    }

    /** The next turn to make: the end of a short way when there is one, otherwise the next turn back along the way the cube came. */
    fun hint(s: CubeTwistState): LogicHint? {
        if (solved(s)) return null
        val quick = short(s.n, s.cells, if (s.n == 4) 2 else 3)
        val next = quick?.firstOrNull() ?: wayBack(s).firstOrNull() ?: return null
        val left = quick?.size ?: wayBack(s).size
        val words = if (left == 1) "One turn left: turn the glowing layer the way it rocks." else "Turn the glowing layer the way it rocks. $left turns to go this way."
        return LogicHint(words, setOf(next), put = next)
    }
}
