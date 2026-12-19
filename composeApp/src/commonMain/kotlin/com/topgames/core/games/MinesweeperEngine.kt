package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** [cells]: 0 covered, 1 open, 2 marked, 3 dug up by mistake (counts as marked). [bulbs] is empty until the first square is opened. */
@Serializable
data class GardenState(
    val level: Int, val grade: Int, val endless: Boolean, val w: Int, val h: Int, val count: Int, val seed: Int,
    val bulbs: List<Int> = emptyList(), val cells: List<Int> = List(w * h) { COVERED },
    val slips: Int = 0, val hints: Int = 0, val done: Int = 0, val points: Int = 0
) { companion object { const val COVERED = 0; const val OPEN = 1; const val MARKED = 2; const val SLIP = 3 } }

/** What one tap did: the squares that opened (nearest first), and the bulb that was dug up, if any. */
class GardenTap(val state: GardenState, val opened: List<Int>, val slip: Int? = null)

/** Minesweeper in a garden: flower bulbs sleep under the grass. Every garden can be finished by thinking alone. */
object Garden {
    val Grades = listOf("Small", "Medium", "Large", "Huge")

    /** Width, height, bulbs and how clever the thinking may have to be (1 one number, 2 two numbers together, 3 trying out). */
    class Plan(val w: Int, val h: Int, val count: Int, val depth: Int, val grade: Int)
    fun plan(level: Int): Plan {
        fun p(w: Int, h: Int, share: Float, depth: Int, grade: Int) = Plan(w, h, (w * h * share + .5f).toInt(), depth, grade)
        val rest = level > 12 && level % 6 == 0
        return when {
            level <= 3 -> p(6, 8, .10f + .01f * level, 1, 0)
            level <= 7 -> p(7, 10, .125f + .004f * (level - 4), 1, 0)
            rest -> p(8, 11, .14f, 1, 0)
            level <= 14 -> p(8, 11, .14f + .003f * (level - 8), 2, 0)
            level <= 23 -> p(9, 13, .15f + .002f * (level - 15), 2, 1)
            level <= 35 -> p(10, 14, .155f + .002f * (level - 24), 2, 1)
            level <= 50 -> p(12, 17, .165f + .001f * (level - 36), 3, 2)
            level <= 75 -> p(14, 20, .17f + .001f * (level - 51), 3, 2)
            else -> p(16, 22, (.18f + .0004f * (level - 76)).coerceAtMost(.20f), 3, 3)
        }
    }
    fun planFor(grade: Int) = when (grade) { 0 -> Plan(8, 11, 13, 2, 0); 1 -> Plan(10, 14, 24, 2, 1); 2 -> Plan(13, 18, 42, 3, 2); else -> Plan(16, 22, 68, 3, 3) }

    /** [lying] turns the garden on its side for wide screens. */
    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = 1, lying: Boolean = false, done: Int = 0, points: Int = 0): GardenState {
        val p = if (endless) planFor(grade) else plan(level)
        return GardenState(level, p.grade, endless, if (lying) p.h else p.w, if (lying) p.w else p.h, p.count, seed, done = done, points = points)
    }

    fun around(w: Int, h: Int, i: Int): IntArray { val x = i % w; val y = i / w; val out = IntArray(8); var n = 0; for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && x + dx in 0 until w && y + dy in 0 until h) out[n++] = (y + dy) * w + x + dx; return out.copyOf(n) }
    fun number(s: GardenState, i: Int): Int = around(s.w, s.h, i).count { it in s.bulbs }
    fun marked(s: GardenState) = s.cells.count { it >= GardenState.MARKED }
    fun won(s: GardenState) = s.bulbs.isNotEmpty() && s.cells.count { it == GardenState.OPEN } == s.w * s.h - s.count
    fun stars(s: GardenState) = (3 - s.slips * 1 - s.hints / 3).coerceIn(1, 3)
    fun score(s: GardenState) = (s.count * 10 - s.slips * 20 - s.hints * 5).coerceAtLeast(20)

    // ==================== PLAYING ====================

    /** Hides the bulbs so that the first square and all around it are free. Takes a moment on a big garden. */
    fun plant(s: GardenState, first: Int): GardenState {
        if (s.bulbs.isNotEmpty()) return s
        val depth = if (s.endless) planFor(s.grade).depth else plan(s.level).depth
        fun deal(seed: Int) = s.copy(bulbs = make(s.w, s.h, s.count, first, depth, seed).toList())
        val original = deal(s.seed)
        // Sparse beginner gardens can flood all the way to a win on the first tap.
        // Keep ordinary seeds and all saved games intact. Bound the extra work to small gardens.
        if (s.w * s.h > 70 || !won(tap(original, first).state)) return original
        for (attempt in 1..8) {
            val next = deal(s.seed + attempt)
            if (!won(tap(next, first).state)) return next
        }
        return original
    }

    /** Opens a covered square; on an open number it opens the rest once enough is marked around it. */
    fun tap(s: GardenState, i: Int): GardenTap {
        if (s.bulbs.isEmpty()) return GardenTap(s, emptyList())
        return when (s.cells[i]) {
            GardenState.COVERED -> open(s, listOf(i), i)
            GardenState.OPEN -> { val near = around(s.w, s.h, i); val free = near.filter { s.cells[it] == GardenState.COVERED }; if (free.isNotEmpty() && near.count { s.cells[it] >= GardenState.MARKED } == number(s, i)) open(s, free, i) else GardenTap(s, emptyList()) }
            else -> GardenTap(s, emptyList())
        }
    }
    private fun open(s: GardenState, start: List<Int>, from: Int): GardenTap {
        val bulbs = s.bulbs.toHashSet(); val cells = s.cells.toMutableList(); val out = ArrayList<Int>(); var slip: Int? = null; val queue = ArrayDeque<Int>()
        for (i in start) if (i in bulbs) { if (slip == null) slip = i; cells[i] = GardenState.SLIP } else queue += i
        while (queue.isNotEmpty()) { val i = queue.removeFirst(); if (cells[i] == GardenState.OPEN || cells[i] == GardenState.SLIP) continue; cells[i] = GardenState.OPEN; out += i; val near = around(s.w, s.h, i); if (near.none { it in bulbs }) near.forEach { if (cells[it] == GardenState.COVERED || cells[it] == GardenState.MARKED) queue += it } }
        fun far(i: Int) = maxOf(kotlin.math.abs(i % s.w - from % s.w), kotlin.math.abs(i / s.w - from / s.w))
        return GardenTap(s.copy(cells = cells, slips = s.slips + if (slip != null) 1 else 0), out.sortedBy { far(it) }, slip)
    }
    /** Puts a marker on a covered square or takes it away. On an open number whose covered squares must all hold bulbs, it marks them all. */
    fun mark(s: GardenState, i: Int): GardenState = when (s.cells[i]) {
        GardenState.COVERED -> s.copy(cells = s.cells.toMutableList().also { it[i] = GardenState.MARKED })
        GardenState.MARKED -> s.copy(cells = s.cells.toMutableList().also { it[i] = GardenState.COVERED })
        GardenState.OPEN -> { val near = around(s.w, s.h, i); val covered = near.filter { s.cells[it] != GardenState.OPEN }; if (s.bulbs.isNotEmpty() && covered.size == number(s, i) && covered.any { s.cells[it] == GardenState.COVERED }) s.copy(cells = s.cells.toMutableList().also { c -> covered.forEach { if (c[it] == GardenState.COVERED) c[it] = GardenState.MARKED } }) else s }
        else -> s
    }

    // ==================== THINKING ====================

    private const val UNKNOWN = 0; private const val FREE = 1; private const val BULB = 2

    /** One certain step: squares that are free or hold a bulb, and the open numbers that prove it. */
    class Step(val free: List<Int>, val bulbs: List<Int>, val because: List<Int>, val depth: Int)

    private class Mind(val w: Int, val h: Int, val total: Int, val known: IntArray, val number: IntArray, val near: Array<IntArray>) {
        /** The easiest certain step, or null. [depth] as in [Plan]. */
        fun step(depth: Int): Step? {
            for (i in known.indices) if (known[i] == FREE) one(i)?.let { return it }
            if (depth >= 2) { two()?.let { return it }; count()?.let { return it } }
            if (depth >= 3) trial()?.let { return it }
            return null
        }
        fun one(i: Int): Step? {
            var u = 0; var m = 0; for (j in near[i]) when (known[j]) { UNKNOWN -> u++; BULB -> m++ }
            if (u == 0) return null
            if (number[i] == m) return Step(near[i].filter { known[it] == UNKNOWN }, emptyList(), listOf(i), 1)
            if (number[i] - m == u) return Step(emptyList(), near[i].filter { known[it] == UNKNOWN }, listOf(i), 1)
            return null
        }
        fun two(): Step? {
            val edge = known.indices.filter { known[it] == FREE && near[it].any { j -> known[j] == UNKNOWN } }; val set = HashMap<Int, IntArray>(); val left = HashMap<Int, Int>()
            for (i in edge) { set[i] = near[i].filter { known[it] == UNKNOWN }.toIntArray(); left[i] = number[i] - near[i].count { known[it] == BULB } }
            for (b in edge) for (dy in -2..2) for (dx in -2..2) {
                val x = b % w + dx; val y = b / w + dy; if (x !in 0 until w || y !in 0 until h) continue; val a = y * w + x; if (a == b) continue; val sa = set[a] ?: continue; val sb = set.getValue(b)
                var both = 0; for (c in sb) if (c in sa) both++; if (both == 0 || both == sb.size) continue
                val onlyB = sb.size - both; val onlyA = sa.size - both; val na = left.getValue(a); val nb = left.getValue(b)
                val most = minOf(both, na); val least = maxOf(0, na - onlyA)
                if (nb - most == onlyB) return Step(emptyList(), sb.filter { it !in sa }, listOf(b, a), 2)
                if (nb - least == 0) return Step(sb.filter { it !in sa }, emptyList(), listOf(b, a), 2)
            }
            return null
        }
        fun count(): Step? {
            val unknown = known.indices.filter { known[it] == UNKNOWN }; if (unknown.isEmpty()) return null; val left = total - known.count { it == BULB }
            return if (left == 0) Step(unknown, emptyList(), emptyList(), 2) else if (left == unknown.size) Step(emptyList(), unknown, emptyList(), 2) else null
        }
        /** Supposes a bulb (or none) in one square and follows the numbers; if they can't come out right, the opposite is certain. */
        fun trial(): Step? {
            for (i in known.indices) if (known[i] == UNKNOWN && near[i].any { known[it] == FREE }) for (guess in intArrayOf(BULB, FREE)) {
                val k = known.copyOf(); k[i] = guess; val bad = breaks(k, i) ?: continue
                val proof = (near[i].filter { known[it] == FREE } + bad).distinct()
                return if (guess == BULB) Step(listOf(i), emptyList(), proof, 3) else Step(emptyList(), listOf(i), proof, 3)
            }
            return null
        }
        private fun breaks(k: IntArray, from: Int): Int? {
            val queue = ArrayDeque<Int>(); queue += from; var looks = 0
            while (queue.isNotEmpty() && looks++ < 40) { val c = queue.removeFirst()
                for (i in near[c]) if (known[i] == FREE) {
                    var u = 0; var m = 0; for (j in near[i]) when (k[j]) { UNKNOWN -> u++; BULB -> m++ }
                    if (m > number[i] || m + u < number[i]) return i
                    if (u > 0) { val to = if (m == number[i]) FREE else if (m + u == number[i]) BULB else continue; for (j in near[i]) if (k[j] == UNKNOWN) { k[j] = to; queue += j } }
                }
            }
            return null
        }
    }

    /** Thinks from [first] as far as it can; gives the squares it knows at the end. */
    private fun think(w: Int, h: Int, bulb: BooleanArray, count: Int, first: Int, depth: Int, near: Array<IntArray>): IntArray {
        val number = IntArray(w * h) { i -> near[i].count { bulb[it] } }; val known = IntArray(w * h); val mind = Mind(w, h, count, known, number, near); val queue = ArrayDeque<Int>()
        fun free(i: Int) { val q = ArrayDeque<Int>(); q += i; while (q.isNotEmpty()) { val c = q.removeFirst(); if (known[c] != UNKNOWN) continue; known[c] = FREE; queue += c; for (j in near[c]) { if (number[c] == 0) q += j; if (known[j] == FREE) queue += j } } }
        fun bulb(i: Int) { known[i] = BULB; for (j in near[i]) if (known[j] == FREE) queue += j }
        free(first)
        while (true) {
            while (queue.isNotEmpty()) { val s = mind.one(queue.removeFirst()) ?: continue; s.free.forEach { free(it) }; s.bulbs.forEach { bulb(it) } }
            if (known.none { it == UNKNOWN }) return known
            val s = mind.step(depth) ?: return known; s.free.forEach { free(it) }; s.bulbs.forEach { bulb(it) }
        }
    }

    /** Plants bulbs at random, then moves the ones that would force a guess until thinking alone opens everything. */
    fun make(w: Int, h: Int, count: Int, first: Int, depth: Int, seed: Int): IntArray {
        val rng = Random(seed * 31L + first); val near = Array(w * h) { around(w, h, it) }; val quiet = (near[first].toList() + first).toSet(); val room = (0 until w * h).filter { it !in quiet }
        while (true) {
            val bulb = BooleanArray(w * h); room.shuffled(rng).take(count).forEach { bulb[it] = true }
            for (turn in 0 until 60) {
                val known = think(w, h, bulb, count, first, depth, near); val dark = known.indices.filter { known[it] == UNKNOWN }
                if (dark.isEmpty()) return (0 until w * h).filter { bulb[it] }.toIntArray()
                // Carry a bulb from the edge of the unknown part to somewhere else, so the numbers there say something new.
                val edge = dark.filter { i -> near[i].any { known[it] == FREE } }; val from = edge.filter { bulb[it] }.ifEmpty { dark.filter { bulb[it] } }.randomOrNull(rng) ?: break
                val far = room.filter { !bulb[it] && known[it] == UNKNOWN && it !in edge }.ifEmpty { room.filter { !bulb[it] && it !in edge } }; val to = far.randomOrNull(rng) ?: break
                bulb[from] = false; bulb[to] = true
            }
        }
    }

    /** The next certain step in words. A wrong marker is pointed out first. */
    fun hint(s: GardenState): LogicHint? {
        if (s.bulbs.isEmpty()) return LogicHint("Open any square to begin. The first one is always free.", setOf(s.w * (s.h / 2) + s.w / 2))
        s.cells.indices.firstOrNull { s.cells[it] == GardenState.MARKED && it !in s.bulbs }?.let { return LogicHint("No bulb can be here. Take this marker away and count again.", setOf(it), wrong = true) }
        if (won(s)) return null
        val near = Array(s.w * s.h) { around(s.w, s.h, it) }; val number = IntArray(s.w * s.h) { if (s.cells[it] == GardenState.OPEN) number(s, it) else 0 }
        // Markers on the board are right at this point, so the player's own thinking counts as known.
        val mind = Mind(s.w, s.h, s.count, IntArray(s.w * s.h) { when (s.cells[it]) { GardenState.OPEN -> FREE; GardenState.COVERED -> UNKNOWN; else -> BULB } }, number, near)
        val k = mind.step(3) ?: return s.cells.indices.first { s.cells[it] == GardenState.COVERED && it !in s.bulbs }.let { LogicHint("This one is hard to see. The square here is free.", setOf(it), put = 1) }
        val free = k.free.isNotEmpty(); val n = k.because.firstOrNull()?.let { number[it] } ?: 0; val many = k.free.size + k.bulbs.size > 1
        val words = when {
            k.depth == 1 && free -> "All bulbs around this $n are marked, so ${if (many) "its other squares are" else "its last square is"} free."
            k.depth == 1 -> "This $n has just enough covered squares left, so ${if (many) "each of them hides" else "this one hides"} a bulb."
            k.because.isEmpty() -> if (free) "Every bulb is marked, so all other squares are free." else "As many squares are left as bulbs, so each one hides a bulb."
            k.depth == 2 -> "Look at this $n and the ${number[k.because[1]]} together. They share squares, so ${if (many) "these" else "this one"} ${if (free) "must be free." else if (many) "must hide bulbs." else "must hide a bulb."}"
            free -> "Suppose a bulb were here. The numbers around it could not come out right, so it is free."
            else -> "Suppose this square were free. The numbers around it could not come out right, so it hides a bulb."
        }
        return LogicHint(words, (k.free + k.bulbs).toSet(), k.because.toSet(), put = if (free) 1 else 2)
    }
    /** Does what the hint says. */
    fun follow(s: GardenState, h: LogicHint): GardenTap = when {
        h.wrong -> GardenTap(s.copy(cells = s.cells.mapIndexed { i, c -> if (i in h.at) GardenState.COVERED else c }), emptyList())
        h.put == 1 -> open(s, h.at.filter { s.cells[it] == GardenState.COVERED }, h.at.first())
        h.put == 2 -> GardenTap(s.copy(cells = s.cells.mapIndexed { i, c -> if (i in h.at && c == GardenState.COVERED) GardenState.MARKED else c }), emptyList())
        else -> GardenTap(s, emptyList())
    }
}
