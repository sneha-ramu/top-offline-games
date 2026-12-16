package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Shade Out (Hitori): a square of numbers. Shade squares so that no number shows twice in a row or column among the white ones.
 * Shaded squares never touch side by side, the white squares stay joined in one piece, and a square is only shaded to take away a
 * repeat: every shaded number has the same number white somewhere in its row or column.
 * [answer] holds 1 for a shaded square. [cells] is the player's board: 0 open, 1 shaded, 2 kept white (a ring).
 */
@Serializable
data class ShadeOutState(
    val level: Int, val grade: Int, val n: Int, val endless: Boolean, val numbers: List<Int>, val answer: List<Int>,
    val cells: List<Int> = List(n * n) { 0 }, val log: GridLog = GridLog(), val hints: Int = 0, val hardest: Int = 0, val done: Int = 0, val points: Int = 0
)

object ShadeOut {
    const val OPEN = 0; const val SHADE = 1; const val KEEP = 2
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    val Skills = listOf("Plain rules", "Short what-ifs", "Long what-ifs")

    /** What never changes on one board: neighbours, same numbers in a line, side-by-side pairs and sandwiches. */
    class Board(val n: Int, val numbers: List<Int>) {
        val size = n * n
        val sides: Array<IntArray> = Array(size) { i -> val x = i % n; val y = i / n; buildList { if (y > 0) add(i - n); if (x > 0) add(i - 1); if (x < n - 1) add(i + 1); if (y < n - 1) add(i + n) }.toIntArray() }
        /** Other squares with the same number in the same row or column. */
        val twins: Array<IntArray> = Array(size) { i -> val x = i % n; val y = i / n; ((0 until n).map { y * n + it } + (0 until n).map { it * n + x }).filter { it != i && numbers[it] == numbers[i] }.distinct().toIntArray() }
        /** [a, b, others in that line with the same number]: two equal numbers side by side. */
        val pairs: List<IntArray> = buildList {
            for (i in 0 until size) { val x = i % n; val y = i / n
                if (x < n - 1 && numbers[i] == numbers[i + 1]) add(intArrayOf(i, i + 1) + (0 until n).map { y * n + it }.filter { it != i && it != i + 1 && numbers[it] == numbers[i] })
                if (y < n - 1 && numbers[i] == numbers[i + n]) add(intArrayOf(i, i + n) + (0 until n).map { it * n + x }.filter { it != i && it != i + n && numbers[it] == numbers[i] })
            }
        }
        /** [middle, a, b]: a square between two equal numbers. */
        val sandwiches: List<IntArray> = buildList {
            for (i in 0 until size) { val x = i % n; val y = i / n
                if (x in 1 until n - 1 && numbers[i - 1] == numbers[i + 1]) add(intArrayOf(i, i - 1, i + 1))
                if (y in 1 until n - 1 && numbers[i - n] == numbers[i + n]) add(intArrayOf(i, i - n, i + n))
            }
        }
        fun row(i: Int) = i / n
        fun col(i: Int) = i % n
    }

    // ==================== SOLVING ====================
    // k[i]: 0 not known yet, 1 shaded, 2 white.

    // A clash says what went wrong, for the hints: 1 shades touch, 2 a number white twice, 3 a shade with nothing to repeat, 4 white cut apart.
    const val TOUCH = 1; const val TWICE = 2; const val LONE = 3; const val CUT = 4

    /** The rules that look at one square and its line, for at most [rounds] sweeps. 0 when fine, else the kind of clash. */
    private fun local(b: Board, k: IntArray, rounds: Int = 999): Int {
        var changed = true; var left = rounds; var why = 0
        fun set(i: Int, v: Int, clash: Int): Boolean { if (k[i] == v) return true; if (k[i] != 0) { why = clash; return false }; k[i] = v; changed = true; return true }
        while (changed && left-- > 0) {
            changed = false
            for (p in b.pairs) for (j in 2 until p.size) if (!set(p[j], 1, TWICE)) return why
            for (s in b.sandwiches) if (!set(s[0], 2, TWICE)) return why
            for (i in 0 until b.size) when (k[i]) {
                1 -> { for (j in b.sides[i]) if (!set(j, 2, TOUCH)) return why; if (b.twins[i].none { k[it] != 1 }) return LONE }
                2 -> for (j in b.twins[i]) if (!set(j, 1, TWICE)) return why
                else -> if (b.twins[i].all { k[it] == 1 }) { if (!set(i, 2, LONE)) return why }
            }
        }
        return 0
    }

    /** Squares not shaded must stay one piece. Returns null when they are already cut apart, else the open squares that hold them together. */
    fun cuts(b: Board, k: IntArray): List<Int>? {
        val start = (0 until b.size).firstOrNull { k[it] != 1 } ?: return emptyList()
        val order = IntArray(b.size) { -1 }; val low = IntArray(b.size); var t = 0; val out = ArrayList<Int>(); var seen = 0
        fun go(u: Int, parent: Int) {
            order[u] = t; low[u] = t; t++; seen++; var kids = 0; var cut = false
            for (v in b.sides[u]) { if (k[v] == 1) continue
                if (order[v] < 0) { kids++; go(v, u); low[u] = minOf(low[u], low[v]); if (parent >= 0 && low[v] >= order[u]) cut = true }
                else if (v != parent) low[u] = minOf(low[u], order[v])
            }
            if (parent < 0 && kids > 1) cut = true
            if (cut && k[u] == 0) out += u
        }
        go(start, -1)
        return if (seen == (0 until b.size).count { k[it] != 1 }) out else null
    }

    /** The line rules and keeping the white joined, until nothing changes. 0 when fine, else the kind of clash. */
    private fun plain(b: Board, k: IntArray): Int {
        while (true) { val w = local(b, k); if (w != 0) return w; val c = cuts(b, k) ?: return CUT; if (c.isEmpty()) return 0; for (i in c) k[i] = 2 }
    }
    /** What a guess leads to: with [short] only two sweeps of the line rules, then a look at the white. 0 when no clash shows. */
    private fun guess(b: Board, k: IntArray, i: Int, v: Int, short: Boolean): Pair<Int, IntArray> {
        val t = k.copyOf(); t[i] = v
        if (!short) return plain(b, t) to t
        val w = local(b, t, 2); if (w != 0) return w to t
        return (if (cuts(b, t) == null) CUT else 0) to t
    }

    /**
     * Solves as far as [skill] allows: 0 line rules and keeping the white joined, 1 also short guesses that clash within two steps,
     * 2 also guesses followed all the way. False on a clash.
     */
    fun settle(b: Board, k: IntArray, skill: Int): Boolean {
        while (true) {
            if (plain(b, k) != 0) return false
            if (skill >= 1 && trial(b, k, true)) continue
            if (skill >= 2 && trial(b, k, false)) continue
            return true
        }
    }
    /** One sweep of guesses: every square that can't be shaded, or can't stay white, without a clash soon after. */
    private fun trial(b: Board, k: IntArray, short: Boolean): Boolean {
        var any = false
        for (i in 0 until b.size) if (k[i] == 0) for (v in 1..2) if (guess(b, k, i, v, short).first != 0) { k[i] = 3 - v; any = true; if (local(b, k) != 0) return true; break }
        return any
    }
    /** The hardest skill this board needs from the start, or -1 if the rules alone can't finish it. */
    fun hardest(b: Board): Int { for (s in 0..2) { val k = IntArray(b.size); if (settle(b, k, s) && k.all { it != 0 }) return s }; return -1 }

    // ==================== MAKING ====================

    class Plan(val n: Int, val grade: Int, val skill: Int, val shade: Float)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(5, 0, 1, .55f)
        level <= 8 -> Plan(6, 0, 1, .55f)
        level <= 16 -> Plan(7, 1, 1, .6f)
        level % 6 == 0 && level < 60 -> Plan(6, 2, 2, .6f)
        level <= 30 -> Plan(8, 2, 2, .6f)
        level <= 48 -> Plan(9, 2, 2, .65f)
        level <= 70 -> Plan(10, 3, 2, .65f)
        level <= 100 -> Plan(11, 3, 2, .7f)
        else -> Plan(12, 4, 2, .7f)
    }
    fun sizePlan(n: Int) = when { n <= 5 -> Plan(5, 0, 1, .55f); n <= 7 -> Plan(7, 1, 2, .6f); n <= 9 -> Plan(9, 2, 2, .65f); n <= 10 -> Plan(10, 3, 2, .65f); else -> Plan(12, 4, 2, .7f) }

    /** Shaded squares scattered so that none touch and the white stays joined. */
    private fun pattern(n: Int, rng: Random, chance: Float): BooleanArray {
        val b = Board(n, List(n * n) { it }); val shade = BooleanArray(n * n); val k = IntArray(n * n)
        for (i in (0 until n * n).shuffled(rng)) {
            if (rng.nextFloat() > chance || b.sides[i].any { shade[it] }) continue
            k[i] = 1; if (cuts(b, k) == null) { k[i] = 0; continue }; shade[i] = true
        }
        return shade
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): ShadeOutState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed); val n = p.n
        var best: ShadeOutState? = null
        for (turn in 0 until 400) {
            val shade = pattern(n, rng, p.shade); val latin = Latin.fill(n, rng); val nums = latin.copyOf()
            // A shaded square takes the number of a white one in its row or column, so it is a repeat to take away.
            fun pick(i: Int) { val x = i % n; val y = i / n; val pool = ((0 until n).map { y * n + it } + (0 until n).map { it * n + x }).filter { !shade[it] }.map { latin[it] }; if (pool.isNotEmpty()) nums[i] = pool[rng.nextInt(pool.size)] }
            for (i in 0 until n * n) if (shade[i]) pick(i)
            if ((0 until n * n).any { shade[it] && nums[it] == latin[it] }) continue
            for (fix in 0 until 30) {
                val b = Board(n, nums.toList()); val k = IntArray(n * n)
                if (!settle(b, k, p.skill)) break
                val open = (0 until n * n).filter { k[it] == 0 }
                if (open.isEmpty()) {
                    val h = hardest(b); val s = ShadeOutState(level, p.grade, n, endless, nums.toList(), List(n * n) { if (shade[it]) 1 else 0 }, hardest = h, done = done, points = points)
                    if (h >= p.skill) return s
                    if (best == null || h > best.hardest) best = s; break
                }
                // Still open somewhere: give a shaded square near the open part another number.
                val near = open.flatMap { listOf(it) + b.sides[it].toList() }.filter { shade[it] }.ifEmpty { (0 until n * n).filter { shade[it] } }
                pick(near[rng.nextInt(near.size)])
            }
            if (best != null && turn >= 5) return best!!
        }
        return best ?: new(level, seed + 1, endless, size, done, points)
    }

    // ==================== PLAYING ====================

    fun board(s: ShadeOutState) = Board(s.n, s.numbers)
    fun won(s: ShadeOutState) = s.cells.indices.all { (s.cells[it] == SHADE) == (s.answer[it] == 1) }
    fun stars(s: ShadeOutState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: ShadeOutState) = (s.n * s.n * 4 + s.grade * 60 - s.hints * 12).coerceAtLeast(40)
    /** Numbers still showing twice in a line among the squares not shaded, counted in pairs. */
    fun repeats(s: ShadeOutState): Int { val b = board(s); var r = 0; for (i in 0 until b.size) if (s.cells[i] != SHADE) for (j in b.twins[i]) if (j > i && s.cells[j] != SHADE) r++; return r }
    /** Plain mistakes anyone can see: shaded squares touching, rings on the same number in a line, and white cut apart. */
    fun clashes(s: ShadeOutState): Set<Int> {
        val b = board(s); val out = HashSet<Int>()
        for (i in 0 until b.size) {
            if (s.cells[i] == SHADE) { for (j in b.sides[i]) if (s.cells[j] == SHADE) { out += i; out += j }; if (b.twins[i].all { s.cells[it] == SHADE }) out += i }
            if (s.cells[i] == KEEP) for (j in b.twins[i]) if (s.cells[j] == KEEP) { out += i; out += j }
        }
        val k = IntArray(b.size) { if (s.cells[it] == SHADE) 1 else 0 }
        if (cuts(b, k) == null) for (i in 0 until b.size) if (s.cells[i] == SHADE && b.sides[i].isNotEmpty()) { k[i] = 0; if (cuts(b, k) != null) out += i; k[i] = 1 }
        return out
    }

    private fun ShadeOutState.play(changes: Map<Int, Int>): ShadeOutState = log.move(cells, changes).let { (c, l) -> if (c === cells) this else copy(cells = c, log = l) }
    fun set(s: ShadeOutState, changes: Map<Int, Int>) = s.play(changes)
    fun clear(s: ShadeOutState) = s.play(s.cells.indices.filter { s.cells[it] != OPEN }.associateWith { OPEN })
    fun undo(s: ShadeOutState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: ShadeOutState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s

    // ==================== HINTS ====================

    private fun where(b: Board, a: Int, c: Int) = if (b.row(a) == b.row(c)) "row" else "column"

    /** The easiest next step with its reason. [LogicHint.put] is SHADE or KEEP for every square in [LogicHint.at]. */
    fun hint(s: ShadeOutState): LogicHint? {
        if (won(s)) return null
        val b = board(s)
        s.cells.indices.firstOrNull { s.cells[it] == SHADE && s.answer[it] == 0 }?.let { return LogicHint("This ${s.numbers[it]} should stay white. Take the shade away.", setOf(it), put = OPEN, wrong = true) }
        s.cells.indices.firstOrNull { s.cells[it] == KEEP && s.answer[it] == 1 }?.let { return LogicHint("This ${s.numbers[it]} has to be shaded. Take the ring away.", setOf(it), put = OPEN, wrong = true) }
        val k = IntArray(b.size) { when (s.cells[it]) { SHADE -> 1; KEEP -> 2; else -> 0 } }
        return step(b, k)?.let { LogicHint(it.words, it.at, it.because, if (it.put == 1) SHADE else KEEP) }
            ?: s.cells.indices.firstOrNull { (s.cells[it] == SHADE) != (s.answer[it] == 1) && s.answer[it] == 1 }?.let { LogicHint("This one is hard to see: this ${s.numbers[it]} is shaded.", setOf(it), put = SHADE) }
    }

    class Step(val skill: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int)

    /** The first step a person would see, easiest kind first. */
    fun step(b: Board, k: IntArray): Step? {
        val num = b.numbers
        for (p in b.pairs) { val open = (2 until p.size).map { p[it] }.filter { k[it] == 0 }; if (open.isNotEmpty())
            return Step(0, "Two ${num[p[0]]}s side by side: one is shaded, so the other ${num[p[0]]} in this ${where(b, p[0], p[1])} must be shaded.", open.toSet(), setOf(p[0], p[1]), 1) }
        for (w in b.sandwiches) if (k[w[0]] == 0)
            return Step(0, "Shading the square between two ${num[w[1]]}s would leave both of them white. So it stays white.", setOf(w[0]), setOf(w[1], w[2]), 2)
        for (i in 0 until b.size) if (k[i] == 2) { val open = b.twins[i].filter { k[it] == 0 }; if (open.isNotEmpty())
            return Step(0, "This ${num[i]} stays white, so the other ${num[i]} in its ${where(b, i, open[0])} must be shaded.", open.toSet(), setOf(i), 1) }
        for (i in 0 until b.size) if (k[i] == 1) { val open = b.sides[i].filter { k[it] == 0 }; if (open.isNotEmpty())
            return Step(0, "Shaded squares never touch, so the squares beside this one stay white.", open.toSet(), setOf(i), 2) }
        val lonely = (0 until b.size).filter { k[it] == 0 && b.twins[it].all { j -> k[j] == 1 } }
        if (lonely.isNotEmpty()) return Step(0, if (lonely.size == 1) "No other white ${num[lonely[0]]} is left in this row or column, so there is nothing to shade it for." else "These numbers have no white twin left in their row or column, so they stay white.", lonely.toSet(), lonely.flatMap { b.twins[it].toList() }.toSet(), 2)
        cuts(b, k)?.firstOrNull()?.let { c -> return Step(0, "Shading this ${num[c]} would cut the white squares into two parts, so it stays white.", setOf(c), b.sides[c].filter { k[it] == 1 }.toSet(), 2) }
        for (short in listOf(true, false)) for (i in 0 until b.size) if (k[i] == 0) for (v in 1..2) {
            val (w, t) = guess(b, k, i, v, short); if (w == 0) continue
            val chain = (0 until b.size).filter { it != i && k[it] == 0 && t[it] != 0 }.sortedBy { kotlin.math.abs(b.row(it) - b.row(i)) + kotlin.math.abs(b.col(it) - b.col(i)) }.take(6).toSet()
            val why = when (w) { TOUCH -> "two shaded squares would end up touching"; TWICE -> "one number would be left white twice in a line"; LONE -> "a shaded number would have no white twin left"; else -> "the white squares would be cut apart" }
            return Step(if (short) 1 else 2, if (v == 1) "If this ${num[i]} were shaded, $why. So it stays white." else "If this ${num[i]} stayed white, $why. So it must be shaded.", setOf(i), chain, 3 - v)
        }
        return null
    }

    fun follow(s: ShadeOutState, h: LogicHint): ShadeOutState = s.play(h.at.associateWith { if (h.wrong) OPEN else h.put })
}
