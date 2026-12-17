package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** A sum to answer: [text] such as "7 × 8", the [answer], and four [choices] with it among them. */
@Serializable
data class SprintSum(val text: String, val answer: Int, val choices: List<Int>, val kind: Int)

/** A fraction, so that make-24 can divide freely: 7 ÷ 2 stays exact. */
@Serializable
data class SprintNum(val n: Int, val d: Int = 1) {
    val whole get() = d == 1
    override fun toString() = if (d == 1) "$n" else "$n/$d"
    fun value() = n.toDouble() / d
}

/** One make-24 puzzle: the four numbers it began with and the cards left now (null: used up). */
@Serializable
data class SprintPuzzle(val start: List<Int>, val cards: List<SprintNum?>, val history: List<List<SprintNum?>> = emptyList())

@Serializable
data class SprintState(
    val level: Int, val endless: Boolean, val practice: Boolean, val seed: Int,
    val sum: SprintSum? = null, val puzzle: SprintPuzzle? = null,
    val right: Int = 0, val wrong: Int = 0, val streak: Int = 0, val bestStreak: Int = 0, val score: Int = 0,
    /** Seconds played, and the seconds the level gives. In endless, [limit] grows with each right answer. */
    val time: Float = 0f, val limit: Float = 60f,
    val asked: Int = 0, val hints: Int = 0
) { val isUsable get() = level >= 1 && (sum != null || puzzle != null) }

object MathSprint {
    const val ADD_SMALL = 0; const val ADD = 1; const val TAKE = 2; const val MIX = 3; const val MAKE24 = 4
    const val TIMES_EASY = 5; const val TIMES = 6; const val DIVIDE = 7; const val ALL = 8
    private val Plan = listOf(ADD_SMALL, ADD, TAKE, MIX, MAKE24, TIMES_EASY, TIMES, DIVIDE, ALL, MAKE24)
    val Names = listOf("Adding", "Adding", "Taking away", "Adding and taking", "Make 24", "Easy times", "Times tables", "Sharing", "Everything", "Make 24")

    fun kind(level: Int) = Plan[(level - 1) % Plan.size]
    fun tier(level: Int) = (level - 1) / Plan.size
    /** Right answers a level asks for (make-24 rounds: puzzles). */
    fun goal(level: Int) = if (kind(level) == MAKE24) 3 else 12 + (tier(level) * 2).coerceAtMost(6)
    fun limitFor(level: Int) = when { kind(level) == MAKE24 -> 150f; level <= 2 -> 90f; else -> 70f }

    fun new(level: Int, seed: Int, endless: Boolean, practice: Boolean): SprintState {
        val s = SprintState(level, endless, practice, seed, limit = if (endless) 30f else limitFor(level))
        return next(s)
    }

    /** The next thing to answer. Endless climbs through the kinds as answers come right. */
    fun next(s: SprintState): SprintState {
        val r = Random(s.seed * 7_919 + s.asked * 131 + 3)
        val (k, tier) = if (s.endless) { val step = s.right / 8; val ks = listOf(ADD_SMALL, ADD, TAKE, TIMES_EASY, MIX, TIMES, DIVIDE, ALL); ks[step.coerceAtMost(ks.size - 1)] to (step - ks.size + 1).coerceAtLeast(0) } else kind(s.level) to tier(s.level)
        return if (k == MAKE24 && !s.endless) s.copy(puzzle = puzzle(r, tier), sum = null, asked = s.asked + 1) else s.copy(sum = sum(r, if (k == MAKE24) ALL else k, tier), puzzle = null, asked = s.asked + 1)
    }

    fun sum(r: Random, kind: Int, tier: Int): SprintSum {
        val k = if (kind == ALL) listOf(ADD, TAKE, TIMES, DIVIDE)[r.nextInt(4)] else if (kind == MIX) listOf(ADD, TAKE)[r.nextInt(2)] else kind
        val (text, ans) = when (k) {
            ADD_SMALL -> { val a = r.nextInt(1, 10 + tier * 10); val b = r.nextInt(1, 10 + tier * 10); "$a + $b" to a + b }
            ADD -> { val top = if (kind == MIX || kind == ALL) 50 + tier * 50 else 20 + tier * 30; val a = r.nextInt(4, top); val b = r.nextInt(3, top); "$a + $b" to a + b }
            TAKE -> { val top = if (kind == MIX || kind == ALL) 60 + tier * 50 else 20 + tier * 30; val a = r.nextInt(8, top); val b = r.nextInt(1, a); "$a − $b" to a - b }
            TIMES_EASY -> { val a = (listOf(2, 5, 10) + if (tier > 0) listOf(3, 4) else emptyList())[r.nextInt(if (tier > 0) 5 else 3)]; val b = r.nextInt(1, 11 + tier * 2); if (r.nextBoolean()) "$a × $b" to a * b else "$b × $a" to a * b }
            TIMES -> { val a = r.nextInt(2, 11 + tier * 2); val b = r.nextInt(2, 11 + tier * 2); "$a × $b" to a * b }
            else -> { val b = r.nextInt(2, 11 + tier); val q = r.nextInt(1, 11 + tier); "${b * q} ÷ $b" to q }
        }
        return SprintSum(text, ans, choices(r, ans, k), k)
    }

    /** Three wrong answers that look right: one off, ten off, a near times-table neighbour. */
    private fun choices(r: Random, ans: Int, k: Int): List<Int> {
        val near = when (k) { TIMES, TIMES_EASY -> listOf(ans + 1, ans - 1, ans + 2, ans - 2, ans + 10, ans - 10, ans + 5, ans - 5, ans + (ans / 10).coerceAtLeast(2), ans - (ans / 10).coerceAtLeast(2))
            DIVIDE -> listOf(ans + 1, ans - 1, ans + 2, ans - 2, ans + 3)
            else -> listOf(ans + 1, ans - 1, ans + 10, ans - 10, ans + 2, ans - 2, ans + 11, ans - 9) }
        val pool = near.filter { it >= 0 && it != ans }.distinct().shuffled(r).take(3).toMutableList()
        var extra = 3; while (pool.size < 3) { val v = ans + extra++; if (v != ans && v !in pool) pool += v }
        return (pool + ans).shuffled(r)
    }

    // ==================== ANSWERING ====================

    fun multiplier(streak: Int) = when { streak >= 10 -> 4; streak >= 6 -> 3; streak >= 3 -> 2; else -> 1 }

    /** Answers the sum with [pick]. Right: points and the next sum. Wrong: the streak resets and the clock loses seconds. */
    fun answer(s: SprintState, pick: Int, quick: Float): SprintState {
        val q = s.sum ?: return s
        return if (pick == q.answer) {
            val streak = s.streak + 1; val pts = 10 * multiplier(streak) + (if (quick < 2.5f) 5 else 0)
            next(s.copy(right = s.right + 1, streak = streak, bestStreak = maxOf(s.bestStreak, streak), score = s.score + pts, limit = if (s.endless) s.limit + 3f else s.limit))
        } else s.copy(wrong = s.wrong + 1, streak = 0, time = if (s.practice) s.time else s.time + (if (s.endless) 3f else 2f))
    }

    // ==================== MAKE 24 ====================

    fun puzzle(r: Random, tier: Int): SprintPuzzle {
        val top = if (tier == 0) 9 else 13
        while (true) { val p = List(4) { r.nextInt(1, top + 1) }; val sol = solve(p.map { SprintNum(it) }, whole = tier == 0); if (sol != null) return SprintPuzzle(p, p.map { SprintNum(it) }) }
    }

    fun combine(a: SprintNum, b: SprintNum, op: Int): SprintNum? = when (op) {
        0 -> norm(a.n * b.d + b.n * a.d, a.d * b.d)
        1 -> norm(a.n * b.d - b.n * a.d, a.d * b.d)
        2 -> norm(a.n * b.n, a.d * b.d)
        else -> if (b.n == 0) null else norm(a.n * b.d, a.d * b.n)
    }

    private fun norm(n: Int, d: Int): SprintNum { var g = gcd(abs(n), abs(d)); if (g == 0) g = 1; val sign = if (d < 0) -1 else 1; return SprintNum(sign * n / g, sign * d / g) }
    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    /** Joins card [a] onto card [b] with [op]; a is used up and b holds the answer. */
    fun join(p: SprintPuzzle, a: Int, op: Int, b: Int): SprintPuzzle? {
        if (a == b) return null; val x = p.cards.getOrNull(a) ?: return null; val y = p.cards.getOrNull(b) ?: return null
        val z = combine(x, y, op) ?: return null
        return p.copy(cards = p.cards.mapIndexed { i, c -> when (i) { a -> null; b -> z; else -> c } }, history = p.history + listOf(p.cards))
    }
    fun undo(p: SprintPuzzle) = if (p.history.isEmpty()) p else p.copy(cards = p.history.last(), history = p.history.dropLast(1))
    fun solved(p: SprintPuzzle) = p.cards.filterNotNull().let { it.size == 1 && it[0].n == 24 && it[0].d == 1 }
    fun stuck(p: SprintPuzzle) = p.cards.filterNotNull().let { it.size == 1 && !(it[0].n == 24 && it[0].d == 1) }

    /** One way to reach 24: the steps (a, op, b) as values, or null if there is none. */
    fun solve(cards: List<SprintNum>, whole: Boolean = false): List<Triple<SprintNum, Int, SprintNum>>? {
        if (cards.size == 1) return if (cards[0].n == 24 && cards[0].d == 1) emptyList() else null
        for (i in cards.indices) for (j in cards.indices) { if (i == j) continue
            for (op in 0..3) { if ((op == 0 || op == 2) && i > j) continue
                val z = combine(cards[i], cards[j], op) ?: continue
                if (whole && (!z.whole || z.n < 0)) continue
                val rest = cards.filterIndexed { k, _ -> k != i && k != j } + z
                solve(rest, whole)?.let { return listOf(Triple(cards[i], op, cards[j])) + it } } }
        return null
    }

    /** The first step of a way to 24 from where the puzzle is now: which two cards and which sign. */
    fun hint(p: SprintPuzzle): Triple<Int, Int, Int>? {
        val live = p.cards.withIndex().filter { it.value != null }
        val sol = solve(live.map { it.value!! }) ?: return null; if (sol.isEmpty()) return null
        val (a, op, b) = sol[0]; val ia = live.first { it.value == a }.index; val ib = live.first { it.value == b && it.index != ia }.index
        return Triple(ia, op, ib)
    }

    /** A make-24 puzzle solved: points, and the next one. */
    fun solvedPuzzle(s: SprintState): SprintState { val streak = s.streak + 1; return next(s.copy(right = s.right + 1, streak = streak, bestStreak = maxOf(s.bestStreak, streak), score = s.score + 40 * multiplier(streak))) }

    // ==================== THE END ====================

    fun done(s: SprintState) = !s.endless && s.right >= goal(s.level)
    fun lost(s: SprintState) = !done(s) && !s.practice && s.time >= s.limit
    fun left(s: SprintState) = (s.limit - s.time).coerceAtLeast(0f)
    fun stars(s: SprintState): Int {
        val base = if (s.practice) (when { s.wrong <= 1 -> 3; s.wrong <= 4 -> 2; else -> 1 }) else { val k = left(s) / s.limit; when { k >= .35f -> 3; k >= .12f -> 2; else -> 1 } }
        return (base - if (s.wrong >= 6 || s.hints >= 3) 1 else 0).coerceAtLeast(1)
    }
}
