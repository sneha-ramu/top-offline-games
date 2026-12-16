package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Sun & Moon board of [n] by [n]. Squares hold 0 (empty), [SunMoon.SUN] or [SunMoon.MOON].
 * [given] squares are printed and can't change. [right] and [below] hold the sign between a square and the one to its right or below:
 * 0 none, [SunMoon.SAME] (=) or [SunMoon.OTHER] (×).
 */
@Serializable
data class SunMoonState(
    val level: Int, val grade: Int, val n: Int, val endless: Boolean,
    val answer: List<Int>, val given: List<Boolean>, val right: List<Int>, val below: List<Int>,
    val cells: List<Int> = answer.indices.map { if (given[it]) answer[it] else 0 },
    val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object SunMoon {
    const val SUN = 1; const val MOON = 2; const val SAME = 1; const val OTHER = 2
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    fun name(v: Int) = if (v == SUN) "sun" else "moon"
    fun other(v: Int) = 3 - v

    // ==================== LINES ====================

    private val lineCache = HashMap<Int, IntArray>()
    /** Every way to fill a line of [n]: half suns, never three alike in a row. Bit k set = sun at k. */
    fun lines(n: Int): IntArray = lineCache.getOrPut(n) { (0 until (1 shl n)).filter { m -> m.countOneBits() == n / 2 && (0 until n - 2).none { k -> val t = (m shr k) and 7; t == 0 || t == 7 } }.toIntArray() }

    /** The squares of row [r] (k < n) or column [k - n]. */
    fun line(n: Int, k: Int): IntArray = if (k < n) IntArray(n) { k * n + it } else IntArray(n) { it * n + (k - n) }
    /** Signs inside line [k] as two masks: bit j means a sign between place j and j + 1. */
    private fun signMasks(n: Int, k: Int, right: List<Int>, below: List<Int>): Pair<Int, Int> {
        val cs = line(n, k); var same = 0; var diff = 0
        for (j in 0 until n - 1) { val s = if (k < n) right[cs[j]] else below[cs[j]]; if (s == SAME) same = same or (1 shl j) else if (s == OTHER) diff = diff or (1 shl j) }
        return same to diff
    }

    /** The fillings of line [k] that fit what is known. */
    private fun fits(n: Int, cs: IntArray, v: IntArray, same: Int, diff: Int): List<Int> {
        var known = 0; var suns = 0
        for (j in 0 until n) when (v[cs[j]]) { SUN -> { known = known or (1 shl j); suns = suns or (1 shl j) }; MOON -> known = known or (1 shl j) }
        return lines(n).filter { m -> m and known == suns && ((m xor (m shr 1)) and same) == 0 && ((m xor (m shr 1)) and diff) == diff }
    }

    // ==================== SOLVING ====================

    /** A board to solve: size and signs. */
    class Puzzle(val n: Int, val right: List<Int>, val below: List<Int>) {
        val masks = Array(2 * n) { signMasks(n, it, right, below) }
        val lineCells = Array(2 * n) { line(n, it) }
    }

    /** Simple steps only: pairs, gaps, signs and counts. False on a contradiction. */
    private fun simple(p: Puzzle, v: IntArray): Boolean {
        val n = p.n; var changed = true
        fun set(i: Int, x: Int): Boolean { if (v[i] == x) return true; if (v[i] != 0) return false; v[i] = x; changed = true; return true }
        while (changed) {
            changed = false
            for (k in 0 until 2 * n) {
                val cs = p.lineCells[k]; val (same, diff) = p.masks[k]
                for (j in 0 until n) {
                    val a = v[cs[j]]
                    if (j + 1 < n) { val b = v[cs[j + 1]]
                        if (same shr j and 1 == 1) { if (a != 0 && !set(cs[j + 1], a)) return false; if (b != 0 && !set(cs[j], b)) return false }
                        if (diff shr j and 1 == 1) { if (a != 0 && !set(cs[j + 1], other(a))) return false; if (b != 0 && !set(cs[j], other(b))) return false }
                        if (a != 0 && a == b) { if (j > 0 && !set(cs[j - 1], other(a))) return false; if (j + 2 < n && !set(cs[j + 2], other(a))) return false }
                    }
                    if (j + 2 < n && a != 0 && a == v[cs[j + 2]] && !set(cs[j + 1], other(a))) return false
                }
                for (x in listOf(SUN, MOON)) { val c = cs.count { v[it] == x }; if (c > n / 2) return false; if (c == n / 2) for (i in cs) if (v[i] == 0) set(i, other(x)) }
            }
        }
        return true
    }
    /** Every line filled every way it can be; what all ways agree on is written. Lines are rechecked only when a square in them changes. False on a contradiction. */
    private fun full(p: Puzzle, v: IntArray): Boolean {
        val n = p.n; val all = lines(n); val queued = BooleanArray(2 * n) { true }; val todo = ArrayDeque((0 until 2 * n).toList())
        while (todo.isNotEmpty()) {
            val k = todo.removeFirst(); queued[k] = false; val cs = p.lineCells[k]; val same = p.masks[k].first; val diff = p.masks[k].second
            var known = 0; var suns = 0; var open = 0
            for (j in 0 until n) when (v[cs[j]]) { SUN -> { known = known or (1 shl j); suns = suns or (1 shl j) }; MOON -> known = known or (1 shl j); else -> open = open or (1 shl j) }
            var allSun = -1; var allMoon = -1; var any = false
            for (m in all) { if (m and known != suns) continue; val x = m xor (m shr 1); if (x and same != 0 || x and diff != diff) continue; any = true; allSun = allSun and m; allMoon = allMoon and m.inv() }
            if (!any) return false
            if (open == 0) continue
            for (j in 0 until n) if (open shr j and 1 == 1) {
                val x = if (allSun shr j and 1 == 1) SUN else if (allMoon shr j and 1 == 1) MOON else continue
                val i = cs[j]; v[i] = x; val other = if (k < n) n + i % n else i / n
                if (!queued[other]) { queued[other] = true; todo += other }
            }
        }
        return true
    }
    /** One square tried each way; the way that breaks the rules is ruled out. */
    private fun trial(p: Puzzle, v: IntArray): Boolean {
        val n = p.n; val open = IntArray(2 * n) { k -> p.lineCells[k].count { v[it] == 0 } }
        for (i in v.indices.filter { v[it] == 0 }.sortedBy { minOf(open[it / n], open[n + it % n]) }) for (x in listOf(SUN, MOON)) { val t = v.copyOf(); t[i] = x; if (!full(p, t)) { v[i] = other(x); return true } }
        return false
    }
    /** Solves as far as [skill] allows (0 simple, 1 whole lines, 2 trying a square). The result has 0 where it got stuck; null on a contradiction. */
    fun settle(p: Puzzle, start: IntArray, skill: Int): IntArray? {
        val v = start.copyOf()
        if (skill == 0) return if (simple(p, v)) v else null
        while (true) { if (!full(p, v)) return null; if (skill < 2 || v.none { it == 0 } || !trial(p, v)) return v }
    }
    /** The easiest skill that solves it, or -1. */
    fun skill(p: Puzzle, start: IntArray): Int { for (k in 0..2) if (settle(p, start, k)?.none { it == 0 } == true) return k; return -1 }

    /** For tests: how many answers a board has (at most 2). */
    fun answers(s: SunMoonState): Int {
        val p = Puzzle(s.n, s.right, s.below)
        return countAnswers(IntArray(s.n * s.n) { if (s.given[it]) s.answer[it] else 3 }, 2) { d ->
            val v = IntArray(d.size) { if (d[it] == 1) SUN else if (d[it] == 2) MOON else 0 }; if (d.any { it == 0 }) return@countAnswers false
            val ok = full(p, v); if (ok) for (i in d.indices) d[i] = if (v[i] == 0) 3 else v[i]; ok
        }
    }
    fun hardest(s: SunMoonState) = skill(Puzzle(s.n, s.right, s.below), IntArray(s.n * s.n) { if (s.given[it]) s.answer[it] else 0 })

    // ==================== MAKING ====================

    class Plan(val n: Int, val grade: Int, val skill: Int, val signShare: Float)
    fun plan(level: Int): Plan = when {
        level <= 5 -> Plan(6, 0, 0, .35f)
        level <= 14 -> Plan(6, 1, 0, .5f)
        level <= 26 -> Plan(8, 1, 0, .5f)
        level % 5 == 0 && level < 90 -> Plan(6, 2, 1, .55f)
        level <= 45 -> Plan(8, 2, 1, .55f)
        level <= 70 -> Plan(10, 3, 1, .55f)
        level <= 100 -> Plan(10, 4, 2, .6f)
        level % 2 == 0 -> Plan(12, 4, 2, .6f)
        else -> Plan(12, 3, 1, .6f)
    }
    fun sizePlan(n: Int) = when (n) { 6 -> Plan(6, 1, 0, .5f); 8 -> Plan(8, 2, 1, .55f); 10 -> Plan(10, 3, 1, .55f); else -> Plan(12, 4, 2, .6f) }

    /** A random full board that keeps the rules. */
    private fun fill(n: Int, rng: Random): IntArray {
        val rows = lines(n); val pick = IntArray(n); val half = n / 2
        fun ok(r: Int, m: Int): Boolean {
            for (c in 0 until n) {
                val bit = m shr c and 1; var suns = bit; for (q in 0 until r) suns += pick[q] shr c and 1
                if (suns > half || (r + 1 - suns) > half) return false
                if (r >= 2 && (pick[r - 1] shr c and 1) == bit && (pick[r - 2] shr c and 1) == bit) return false
            }
            return true
        }
        fun go(r: Int): Boolean { if (r == n) return true; for (m in rows.toList().shuffled(rng)) if (ok(r, m)) { pick[r] = m; if (go(r + 1)) return true }; return false }
        go(0)
        return IntArray(n * n) { if (pick[it / n] shr (it % n) and 1 == 1) SUN else MOON }
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): SunMoonState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed); val n = p.n
        var best: SunMoonState? = null; var bestSkill = -1
        for (turn in 0 until 6) {
            val s = make(p, rng, level, endless) ?: continue
            val k = hardest(s); if (k > bestSkill && k <= p.skill) { best = s; bestSkill = k }
            if (k == p.skill) break
        }
        return (best ?: make(Plan(n, p.grade, 2, p.signShare), rng, level, endless)!!).copy(done = done, points = points)
    }

    /** Clues are added where the solver is stuck until it finishes, then every clue it can do without is taken away. */
    private fun make(p: Plan, rng: Random, level: Int, endless: Boolean): SunMoonState? {
        val n = p.n; val a = fill(n, rng)
        val given = BooleanArray(n * n); val right = IntArray(n * n); val below = IntArray(n * n)
        fun sign(i: Int, j: Int) = if (a[i] == a[j]) SAME else OTHER
        fun puzzle() = Puzzle(n, right.toList(), below.toList())
        fun start() = IntArray(n * n) { if (given[it]) a[it] else 0 }
        fun solves(skill: Int = p.skill) = settle(puzzle(), start(), skill)
        // Add (with the quicker solver), then take away (with the full one).
        var guard = 0
        while (true) {
            val got = solves(minOf(p.skill, 1)) ?: return null
            val open = got.indices.filter { got[it] == 0 }; if (open.isEmpty()) break
            if (guard++ > n * n * 2) return null
            val i = open.random(rng)
            if (rng.nextFloat() < p.signShare) {
                val ways = buildList { if (i % n + 1 < n && right[i] == 0) add(i to 0); if (i % n > 0 && right[i - 1] == 0) add(i - 1 to 0); if (i / n + 1 < n && below[i] == 0) add(i to 1); if (i / n > 0 && below[i - n] == 0) add(i - n to 1) }
                if (ways.isNotEmpty()) { val (c, d) = ways.random(rng); if (d == 0) right[c] = sign(c, c + 1) else below[c] = sign(c, c + n); continue }
            }
            given[i] = true
        }
        // Take away.
        val clues = (given.indices.filter { given[it] }.map { it to 2 } + right.indices.filter { right[it] != 0 }.map { it to 0 } + below.indices.filter { below[it] != 0 }.map { it to 1 }).shuffled(rng)
        for ((i, kind) in clues) {
            val keep = when (kind) { 2 -> { given[i] = false; true }; 0 -> { val o = right[i]; right[i] = 0; o != 0 }; else -> { val o = below[i]; below[i] = 0; o != 0 } }
            if (!keep) continue
            if (solves()?.none { it == 0 } != true) when (kind) { 2 -> given[i] = true; 0 -> right[i] = sign(i, i + 1); else -> below[i] = sign(i, i + n) }
        }
        return SunMoonState(level, p.grade, n, endless, a.toList(), given.toList(), right.toList(), below.toList())
    }

    // ==================== PLAYING ====================

    fun filled(s: SunMoonState) = s.cells.count { it != 0 }
    fun won(s: SunMoonState) = s.cells == s.answer
    fun stars(s: SunMoonState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: SunMoonState) = (s.n * s.n * 3 + s.grade * 60 + 40 - s.hints * 12).coerceAtLeast(40)

    private fun SunMoonState.play(changes: Map<Int, Int>): SunMoonState = log.move(cells, changes).let { (c, l) -> copy(cells = c, log = l) }
    /** Empty, sun, moon, empty again. */
    fun cycle(s: SunMoonState, i: Int): SunMoonState = if (s.given[i]) s else s.play(mapOf(i to (s.cells[i] + 1) % 3))
    fun set(s: SunMoonState, i: Int, v: Int): SunMoonState = if (s.given[i] || s.cells[i] == v) s else s.play(mapOf(i to v))
    fun undo(s: SunMoonState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: SunMoonState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun clear(s: SunMoonState) = s.play(s.cells.indices.filter { !s.given[it] && s.cells[it] != 0 }.associateWith { 0 })

    /** Squares that break a rule as the board stands: three alike, too many in a line, or a sign not kept. */
    fun breaks(s: SunMoonState): Set<Int> = buildSet {
        val n = s.n; val v = s.cells
        for (k in 0 until 2 * n) {
            val cs = line(n, k)
            for (j in 0 until n - 2) if (v[cs[j]] != 0 && v[cs[j]] == v[cs[j + 1]] && v[cs[j]] == v[cs[j + 2]]) { add(cs[j]); add(cs[j + 1]); add(cs[j + 2]) }
            for (x in listOf(SUN, MOON)) if (cs.count { v[it] == x } > n / 2) cs.filter { v[it] == x }.forEach { add(it) }
        }
        for (i in v.indices) {
            if (i % n + 1 < n && s.right[i] != 0 && v[i] != 0 && v[i + 1] != 0 && (v[i] == v[i + 1]) != (s.right[i] == SAME)) { add(i); add(i + 1) }
            if (i / n + 1 < n && s.below[i] != 0 && v[i] != 0 && v[i + n] != 0 && (v[i] == v[i + n]) != (s.below[i] == SAME)) { add(i); add(i + n) }
        }
    }
    /** Lines that are full and keep every rule. */
    fun goodLines(s: SunMoonState): Set<Int> { val bad = breaks(s); return (0 until 2 * s.n).filter { k -> line(s.n, k).all { s.cells[it] != 0 && it !in bad } }.toSet() }

    private fun lineWord(n: Int, k: Int) = if (k < n) "row" else "column"

    /** The easiest next step and why. [LogicHint.put] is the sun or moon to write; [LogicHint.because] the squares that prove it. */
    fun hint(s: SunMoonState): LogicHint? {
        val n = s.n; val v = s.cells.toIntArray()
        s.cells.indices.firstOrNull { v[it] != 0 && v[it] != s.answer[it] }?.let { return LogicHint("This ${name(v[it])} can't stay: the rules need a ${name(s.answer[it])} here. Change it.", setOf(it), wrong = true) }
        if (won(s)) return null
        fun say(i: Int, x: Int, words: String, because: Set<Int>) = LogicHint(words, setOf(i), because, x)
        // Signs.
        for (i in v.indices) {
            for ((j, sg) in listOf((i + 1) to (if (i % n + 1 < n) s.right[i] else 0), (i + n) to (if (i / n + 1 < n) s.below[i] else 0))) {
                if (sg == 0) continue
                val (known, free) = when { v[i] != 0 && v[j] == 0 -> i to j; v[j] != 0 && v[i] == 0 -> j to i; else -> continue }
                val x = if (sg == SAME) v[known] else other(v[known])
                return say(free, x, if (sg == SAME) "The = sign means these two match, so this is a ${name(x)} too." else "The × sign means these two differ, so this is a ${name(x)}.", setOf(known))
            }
        }
        for (k in 0 until 2 * n) {
            val cs = line(n, k); val w = lineWord(n, k)
            for (j in 0 until n - 1) {
                val a = v[cs[j]]; if (a == 0 || v[cs[j + 1]] != a) continue
                if (j > 0 && v[cs[j - 1]] == 0) return say(cs[j - 1], other(a), "Two ${name(a)}s side by side: the squares next to them must be ${name(other(a))}s.", setOf(cs[j], cs[j + 1]))
                if (j + 2 < n && v[cs[j + 2]] == 0) return say(cs[j + 2], other(a), "Two ${name(a)}s side by side: the squares next to them must be ${name(other(a))}s.", setOf(cs[j], cs[j + 1]))
            }
            for (j in 0 until n - 2) { val a = v[cs[j]]; if (a != 0 && v[cs[j + 2]] == a && v[cs[j + 1]] == 0) return say(cs[j + 1], other(a), "A square between two ${name(a)}s must be a ${name(other(a))}, or there would be three in a row.", setOf(cs[j], cs[j + 2])) }
            for (x in listOf(SUN, MOON)) if (cs.count { v[it] == x } == n / 2) cs.firstOrNull { v[it] == 0 }?.let { i -> return say(i, other(x), "This $w already has ${n / 2} ${name(x)}s, its half. The rest are ${name(other(x))}s.", cs.filter { v[it] == x }.toSet()) }
        }
        // Whole lines.
        val p = Puzzle(n, s.right, s.below)
        for (k in 0 until 2 * n) {
            val cs = p.lineCells[k]; if (cs.all { v[it] != 0 }) continue
            val ways = fits(n, cs, v, p.masks[k].first, p.masks[k].second); if (ways.isEmpty()) continue
            val allSun = ways.fold(-1) { m, w -> m and w }; val allMoon = ways.fold(-1) { m, w -> m and w.inv() }
            for (j in 0 until n) if (v[cs[j]] == 0 && (allSun or allMoon) shr j and 1 == 1) {
                val x = if (allSun shr j and 1 == 1) SUN else MOON; val w = lineWord(n, k); val left = n / 2 - cs.count { v[it] == x }
                return say(cs[j], x, "Count this $w: it needs $left more ${name(x)}${if (left == 1) "" else "s"}, and every way to place them that keeps the rules uses this square.", cs.filter { it != cs[j] }.toSet())
            }
        }
        // Trying a square.
        for (i in v.indices) if (v[i] == 0) for (x in listOf(SUN, MOON)) { val t = v.copyOf(); t[i] = x; if (!full(p, t)) return say(i, other(x), "If this were a ${name(x)}, a row or column nearby could not be finished. So it is a ${name(other(x))}.", emptySet()) }
        val i = v.indices.first { v[it] == 0 }; return say(i, s.answer[i], "This one is hard to see. It is a ${name(s.answer[i])}.", emptySet())
    }
    fun follow(s: SunMoonState, h: LogicHint): SunMoonState = if (h.wrong) s.play(h.at.associateWith { 0 }) else set(s, h.at.first(), h.put)
}
