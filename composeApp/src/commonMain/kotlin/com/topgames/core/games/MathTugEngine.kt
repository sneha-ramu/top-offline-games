package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/*
 * Maths tug of war. Each side answers its own quick sums, at its own level, by tapping one of four answers. A right
 * answer pulls the rope [MathTug.PULL] towards you; a wrong one lets it slip a little and holds you back a moment.
 * Pull the middle flag to your mark ([MathTug.MARK]) to win the pull; two pulls win the match. A child doing
 * "Add to 10" can play fairly against an adult doing "Big sums": each picks their own sums.
 */

enum class MathTugKind(val label: String, val pace: Float) {
    ADD10("Add to 10", 2.6f), ADD20("Add to 20", 3.2f), TAKE("Take away", 3.4f), TIMES("Times tables", 3.6f), MIXED("Mixed", 3.6f), BIG("Big sums", 5.0f)
}

@Serializable
data class MathTugState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false,
    /** Where the flag is: -1 Red's mark, +1 Blue's mark (Blue is player 0). */
    val rope: Float = 0f, val mine: Int = 0, val theirs: Int = 0, val asked: List<Int> = listOf(0, 0), val kinds: List<Int> = listOf(0, 0),
    val right: List<Int> = listOf(0, 0), val wrong: List<Int> = listOf(0, 0), val won: Int = 0, val lost: Int = 0, val seed: Int = 1
) {
    val winner get() = if (mine >= MathTug.WINS) 0 else if (theirs >= MathTug.WINS) 1 else -1
    fun kind(who: Int) = MathTugKind.entries[kinds[who].coerceIn(0, MathTugKind.entries.size - 1)]
}

data class MathTugSum(val text: String, val answer: Int, val choices: List<Int>)

object MathTug {
    const val WINS = 2
    const val PULL = .125f
    const val SLIP = .04f
    const val MARK = 1f
    const val HOLD = .7f
    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)

    /** The [n]th sum for player [who] of the given kind: the same seed always gives the same sums. */
    fun sum(seed: Int, who: Int, n: Int, kind: MathTugKind): MathTugSum {
        val rng = Random(seed * 92821 + who * 7307 + n * 131 + kind.ordinal * 17)
        val k = if (kind == MathTugKind.MIXED) listOf(MathTugKind.ADD20, MathTugKind.TAKE, MathTugKind.TIMES)[rng.nextInt(3)] else kind
        val (text, answer) = when (k) {
            MathTugKind.ADD10 -> { val a = rng.nextInt(0, 10); val b = rng.nextInt(0, 11 - a).coerceAtMost(10 - a); "$a + $b" to a + b }
            MathTugKind.ADD20 -> { val a = rng.nextInt(2, 16); val b = rng.nextInt(2, 21 - a); "$a + $b" to a + b }
            MathTugKind.TAKE -> { val a = rng.nextInt(5, 21); val b = rng.nextInt(1, a); "$a − $b" to a - b }
            MathTugKind.TIMES -> { val a = rng.nextInt(2, 11); val b = rng.nextInt(2, 11); "$a × $b" to a * b }
            MathTugKind.BIG -> when (rng.nextInt(3)) {
                0 -> { val a = rng.nextInt(18, 90); val b = rng.nextInt(12, 99 - a + 12).coerceAtMost(99); "$a + $b" to a + b }
                1 -> { val a = rng.nextInt(40, 100); val b = rng.nextInt(11, a - 5); "$a − $b" to a - b }
                else -> { val a = rng.nextInt(6, 13); val b = rng.nextInt(6, 13); "$a × $b" to a * b }
            }
            MathTugKind.MIXED -> error("mixed picks another kind")
        }
        // Wrong answers that look right: one off, ten off, a swapped digit, a near product.
        val near = mutableSetOf<Int>()
        val ideas = listOf(answer + 1, answer - 1, answer + 2, answer - 2, answer + 10, answer - 10, answer + (if (k == MathTugKind.TIMES || k == MathTugKind.BIG) 5 else 3), (answer % 10) * 10 + answer / 10).filter { it >= 0 && it != answer }.shuffled(rng)
        for (i in ideas) { if (near.size == 3) break; near += i }
        var extra = 3; while (near.size < 3) { near += answer + extra; extra++ }
        val choices = (near.toList() + answer).shuffled(rng)
        return MathTugSum(text, answer, choices)
    }

    /** Player [who] answers [pick] to their current sum. Returns the new state and whether it was right. */
    fun answer(s: MathTugState, who: Int, pick: Int): Pair<MathTugState, Boolean> {
        val q = sum(s.seed, who, s.asked[who], s.kind(who)); val right = pick == q.answer
        val dir = if (who == 0) 1f else -1f
        val rope = (s.rope + if (right) dir * PULL else -dir * SLIP).coerceIn(-MARK, MARK)
        val asked = s.asked.toMutableList().also { it[who]++ }
        val r = s.right.toMutableList().also { if (right) it[who]++ }; val w = s.wrong.toMutableList().also { if (!right) it[who]++ }
        return s.copy(rope = rope, asked = asked, right = r, wrong = w) to right
    }

    /** Who has pulled the flag to their mark, or -1. */
    fun pulled(s: MathTugState) = if (s.rope >= MARK - 1e-4f) 0 else if (s.rope <= -MARK + 1e-4f) 1 else -1

    /** Scores a finished pull and sets the rope back in the middle. */
    fun point(s: MathTugState, by: Int) = s.copy(rope = 0f, mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0)
    fun next(s: MathTugState) = s.copy(rope = 0f, mine = 0, theirs = 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0, right = listOf(0, 0), wrong = listOf(0, 0))
    fun stars(s: MathTugState) = if (s.theirs == 0) 3 else 2
    fun setKind(s: MathTugState, who: Int, kind: Int) = s.copy(kinds = s.kinds.toMutableList().also { it[who] = kind.mod(MathTugKind.entries.size) })

    /** Seconds the computer takes for one sum of [kind]: slow at first, brisk later; and how often it is right. */
    fun botTime(kind: MathTugKind, level: Int, header: Int) = kind.pace * (1.75f - 1.2f * skill(level) - (header - 1) * .12f)
    fun botRight(level: Int, header: Int) = (.80f + .16f * skill(level) + (header - 1) * .03f).coerceIn(.7f, .98f)
    /** How close the pull is, for the picture: 0 in the middle, 1 at a mark. */
    fun strain(s: MathTugState) = abs(s.rope) / MARK
}
