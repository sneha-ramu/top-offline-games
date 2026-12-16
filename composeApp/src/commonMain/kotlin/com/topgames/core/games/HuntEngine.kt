package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** An exact fraction, so 8 ÷ 3 × 3 is 8 and never 7.999. Always kept in lowest terms with a positive bottom. */
@Serializable
data class HuntFrac(val n: Long, val d: Long = 1) {
    val whole get() = d == 1L
    override fun toString() = if (d == 1L) "$n" else "$n/$d"
    companion object {
        private fun gcd(a: Long, b: Long): Long { var x = kotlin.math.abs(a); var y = kotlin.math.abs(b); while (y != 0L) { val t = x % y; x = y; y = t }; return if (x == 0L) 1 else x }
        fun of(n: Long, d: Long): HuntFrac { val s = if (d < 0) -1 else 1; val g = gcd(n, d); return HuntFrac(s * n / g, s * d / g) }
    }
    operator fun plus(o: HuntFrac) = of(n * o.d + o.n * d, d * o.d)
    operator fun minus(o: HuntFrac) = of(n * o.d - o.n * d, d * o.d)
    operator fun times(o: HuntFrac) = of(n * o.n, d * o.d)
    operator fun div(o: HuntFrac): HuntFrac? = if (o.n == 0L) null else of(n * o.d, d * o.n)
}

/**
 * Number Hunt. [mode] 0: a grid of numbers or letters to tap in order as fast as you can. 1: Make 24 with four cards.
 * Grid: [cells] holds the order number (1..N) of each cell; [found] how many are tapped so far.
 * Make 24: [deal] the four cards, [nums] the numbers still in play, [past] earlier [nums] for undo.
 */
@Serializable
data class HuntState(
    val level: Int = 1,
    val endless: Boolean = false,
    val mode: Int = 0,
    val seed: Int = 1,
    val round: Int = 0,
    val size: Int = 3,
    val letters: Boolean = false,
    val reverse: Boolean = false,
    val cells: List<Int> = emptyList(),
    val found: Int = 0,
    val misses: Int = 0,
    val elapsed: Int = 0,
    val deal: List<Int> = emptyList(),
    val nums: List<HuntFrac> = emptyList(),
    val past: List<List<HuntFrac>> = emptyList(),
    val hinted: Boolean = false,
    val solved: Int = 0,
    val score: Int = 0,
    val best: Int = 0,
    val settled: Boolean = false,
)

/** One step of a Make 24 answer: [a] [op] [b] makes [result]. op 0 +, 1 −, 2 ×, 3 ÷. */
data class HuntStep(val a: HuntFrac, val op: Int, val b: HuntFrac, val result: HuntFrac)

object Hunt {
    const val Deals = 3
    val OpSigns = listOf("+", "−", "×", "÷")
    val Target = HuntFrac(24)

    /** Every third level is Make 24; the rest are grids that grow from 3 by 3 to 7 by 7, with letters and counting down mixed in. */
    fun isMake24(level: Int) = level % 3 == 0
    fun gridFor(level: Int): Triple<Int, Boolean, Boolean> {
        val k = level - level / 3   // the number of grid levels so far, counting this one
        val size = when { k <= 1 -> 3; k <= 3 -> 4; k <= 6 -> 5; k <= 10 -> 6; else -> 7 }
        val letters = k % 4 == 3 && size <= 5
        val reverse = k >= 4 && k % 4 == 0
        return Triple(size, letters, reverse)
    }

    fun new(level: Int): HuntState {
        val seed = levelSeed(level, 727)
        if (isMake24(level)) return dealNext(HuntState(level = level, mode = 1, seed = seed))
        val (n, l, r) = gridFor(level); return gridState(HuntState(level = level, seed = seed), n, l, r)
    }
    fun endless(seed: Int, mode: Int): HuntState = if (mode == 1) dealNext(HuntState(endless = true, mode = 1, seed = seed)) else gridState(HuntState(endless = true, seed = seed), 5, false, false)

    // ==================== GRID ====================

    private fun gridState(s: HuntState, n: Int, letters: Boolean, reverse: Boolean): HuntState {
        val cells = (1..n * n).shuffled(Random(s.seed * 31 + s.round * 977 + n)).toList()
        return s.copy(size = n, letters = letters, reverse = reverse, cells = cells, found = 0, misses = 0, elapsed = 0)
    }
    fun total(s: HuntState) = s.size * s.size
    /** The order number wanted next (1..N), counting down when [HuntState.reverse]. */
    fun wanted(s: HuntState) = if (s.reverse) total(s) - s.found else s.found + 1
    /** What a cell shows: its number, or a letter (A is 1). */
    fun label(s: HuntState, order: Int) = if (s.letters) ('A' + order - 1).toString() else "$order"
    fun gridDone(s: HuntState) = s.mode == 0 && s.cells.isNotEmpty() && s.found >= total(s)

    /** Any cell may be tapped. The wanted one counts; any other is a miss, which adds a second to the time for stars. */
    fun tapCell(s: HuntState, cell: Int): HuntState {
        if (s.mode != 0 || gridDone(s) || s.settled || cell !in s.cells.indices) return s
        return if (s.cells[cell] == wanted(s)) s.copy(found = s.found + 1) else s.copy(misses = s.misses + 1)
    }
    fun tick(s: HuntState, ms: Int) = if (s.mode == 0 && !gridDone(s) && !s.settled) s.copy(elapsed = s.elapsed + ms) else s

    /** The time a grid is aimed at: about a second and a quarter for each cell, a little more for letters and counting down. */
    fun aim(s: HuntState) = (total(s) * (1250 + (if (s.letters) 250 else 0) + (if (s.reverse) 250 else 0)))
    fun gridTime(s: HuntState) = s.elapsed + s.misses * 1000
    fun gridStars(s: HuntState) = when { gridTime(s) <= aim(s) * 4 / 5 -> 3; gridTime(s) <= aim(s) * 6 / 5 -> 2; else -> 1 }
    fun gridScore(s: HuntState) = maxOf(total(s) * 10, total(s) * 10 + (aim(s) * 3 / 2 - gridTime(s)) / 20)

    /** In Endless the next grid comes straight away, a size picked from four to six. */
    fun nextGrid(s: HuntState): HuntState { val n = 4 + Random(s.seed + s.round * 13).nextInt(3); val r = Random(s.seed * 3 + s.round); return gridState(s.copy(round = s.round + 1, solved = s.solved + 1), n, r.nextInt(4) == 0 && n <= 5, r.nextInt(4) == 1) }

    // ==================== MAKE 24 ====================

    /** All ways to reach 24 from [nums], as a list of steps, or null when there is none. */
    /** A way to 24, keeping to whole numbers that are not below nought when there is such a way, so hints stay friendly. */
    fun solve(nums: List<HuntFrac>): List<HuntStep>? = solveWith(nums, true) ?: solveWith(nums, false)
    private fun solveWith(nums: List<HuntFrac>, plain: Boolean): List<HuntStep>? {
        if (nums.size == 1) return if (nums[0] == Target) emptyList() else null
        for (i in nums.indices) for (j in nums.indices) {
            if (i == j) continue
            val a = nums[i]; val b = nums[j]; val rest = nums.filterIndexed { k, _ -> k != i && k != j }
            for (op in 0..3) {
                if ((op == 0 || op == 2) && i > j) continue   // a + b and b + a are the same
                val r = apply(a, op, b) ?: continue
                if (plain && (!r.whole || r.n < 0)) continue
                val more = solveWith(rest + r, plain) ?: continue
                return listOf(HuntStep(a, op, b, r)) + more
            }
        }
        return null
    }
    fun apply(a: HuntFrac, op: Int, b: HuntFrac): HuntFrac? = when (op) { 0 -> a + b; 1 -> a - b; 2 -> a * b; else -> a / b }

    /** Early deals use cards up to 9 and can be done without fractions; later ones use the whole pack, ace to king. */
    fun dealFor(seed: Int, round: Int, level: Int, endless: Boolean): List<Int> {
        val r = Random(seed * 7919 + round * 104729); val top = if (!endless && level < 9) 9 else 13
        while (true) {
            val d = List(4) { 1 + r.nextInt(top) }
            val sol = solve(d.map { HuntFrac(it.toLong()) }) ?: continue
            if (top == 9 && sol.any { !it.result.whole || it.result.n < 0 }) continue
            return d.sorted()
        }
    }
    private fun dealNext(s: HuntState): HuntState { val d = dealFor(s.seed, s.round, s.level, s.endless); return s.copy(deal = d, nums = d.map { HuntFrac(it.toLong()) }, past = emptyList(), hinted = false) }

    /** Joins two numbers with a sign. Any join is allowed except dividing by nought, which has no answer. */
    fun join(s: HuntState, i: Int, op: Int, j: Int): HuntState? {
        if (s.mode != 1 || s.settled || i == j || i !in s.nums.indices || j !in s.nums.indices || made24(s)) return null
        val r = apply(s.nums[i], op, s.nums[j]) ?: return null
        val rest = s.nums.filterIndexed { k, _ -> k != i && k != j }.toMutableList(); rest.add(minOf(i, j).coerceAtMost(rest.size), r)
        return s.copy(nums = rest, past = s.past + listOf(s.nums))
    }
    fun undo(s: HuntState) = if (s.past.isEmpty() || made24(s)) s else s.copy(nums = s.past.last(), past = s.past.dropLast(1))
    fun restart(s: HuntState) = if (s.past.isEmpty() || made24(s)) s else s.copy(nums = s.past.first(), past = emptyList())
    fun made24(s: HuntState) = s.mode == 1 && s.nums.size == 1 && s.nums[0] == Target
    fun stuck(s: HuntState) = s.mode == 1 && s.nums.size == 1 && s.nums[0] != Target

    /** The hint: the first step of an answer from the numbers in play now, or null when they cannot make 24 any more. */
    fun hint(s: HuntState): HuntStep? = solve(s.nums)?.firstOrNull()
    fun useHint(s: HuntState) = s.copy(hinted = true)

    fun dealPoints(s: HuntState) = if (s.hinted) 50 else 100
    /** After 24 is made: the next deal, or the level is done after three. */
    fun afterDeal(s: HuntState): HuntState {
        val got = s.copy(solved = s.solved + 1, score = s.score + dealPoints(s), best = maxOf(s.best, s.solved + 1))
        return if (!s.endless && got.solved >= Deals) got else dealNext(got.copy(round = s.round + 1))
    }
    fun levelDone(s: HuntState) = !s.endless && ((s.mode == 1 && s.solved >= Deals) || gridDone(s))
}
