package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Colour Clash: sixty-second sprints of quick cards. Name the ink, not the word; do a quick sum; spot the odd one out.
 * [left] is the time left in milliseconds. [combo] 0..3 means the points are multiplied by 1..4.
 */
@Serializable
data class ClashState(
    val level: Int = 1,
    val endless: Boolean = false,
    val seed: Int = 1,
    val index: Int = 0,
    val left: Int = Clash.Sprint,
    val score: Int = 0,
    val combo: Int = 0,
    val toward: Int = 0,
    val run: Int = 0,
    val bestRun: Int = 0,
    val right: Int = 0,
    val missed: Int = 0,
    val lastWrong: Int = -1,
    val settled: Boolean = false,
)

/** One answer button: a paint colour (with its name), a number, or a drawn shape in a colour. */
data class ClashOption(val colour: Int = -1, val number: Int? = null, val shape: Int = -1, val turn: Int = 0)

/**
 * One card. [kind] 0 ink (tap the colour the word is painted in), 1 word (tap the colour the word names),
 * 2 sum, 3 odd one out. [word] and [ink] are colour numbers for kinds 0 and 1; [sum] is the question for kind 2.
 */
data class ClashCard(val kind: Int, val word: Int, val ink: Int, val sum: String, val options: List<ClashOption>, val answer: Int)

object Clash {
    const val Sprint = 60_000
    val Names = listOf("Red", "Blue", "Green", "Yellow", "Purple", "Orange")

    /** The points a sprint at [level] needs. It climbs slowly and levels off. */
    fun target(level: Int) = 150 + minOf(level - 1, 29) * 30 + maxOf(0, level - 30) * 10

    /** What a level brings: how many colours, and which kinds of card may come. */
    fun colours(level: Int, endless: Boolean = false) = if (endless || level >= 6) 6 else 4
    fun kinds(level: Int, endless: Boolean = false): List<Int> = when {
        endless -> listOf(0, 0, 1, 2, 3)
        level <= 1 -> listOf(0)
        level == 2 -> listOf(0, 0, 2)
        level <= 4 -> listOf(0, 0, 2, 3)
        level <= 7 -> listOf(0, 0, 0, 2, 3)
        else -> listOf(0, 0, 1, 2, 3)
    }

    fun new(level: Int) = ClashState(level = level, seed = levelSeed(level, 811))
    fun endless(seed: Int) = ClashState(endless = true, seed = seed)

    /** The card at [s.index]. The same seed and index always give the same card. */
    fun card(s: ClashState): ClashCard = card(s.level, s.endless, s.seed, s.index)

    fun card(level: Int, endless: Boolean, seed: Int, index: Int): ClashCard {
        val r = Random(seed * 7919 + index * 104729 + 13)
        val n = colours(level, endless); val kind = kinds(level, endless).let { it[r.nextInt(it.size)] }
        return when (kind) {
            0, 1 -> {
                val word = r.nextInt(n); var ink = r.nextInt(n - 1); if (ink >= word) ink++
                // Four buttons, always holding both the word's colour and the ink's, so the trap is there to fall into.
                val others = (0 until n).filter { it != word && it != ink }.shuffled(r).take(2)
                val opts = (listOf(word, ink) + others).shuffled(r)
                ClashCard(kind, word, ink, "", opts.map { ClashOption(colour = it) }, opts.indexOf(if (kind == 0) ink else word))
            }
            2 -> sum(level, endless, r)
            else -> odd(level, endless, r)
        }
    }

    private fun sum(level: Int, endless: Boolean, r: Random): ClashCard {
        val hard = endless || level >= 5; val pick = r.nextInt(if (hard) 3 else 2)
        val (q, a) = when (pick) {
            0 -> { val x = 2 + r.nextInt(if (hard) 18 else 9); val y = 2 + r.nextInt(if (hard) 18 else 9); "$x + $y" to x + y }
            1 -> { val y = 2 + r.nextInt(9); val a = 2 + r.nextInt(if (hard) 15 else 9); "${a + y} − $y" to a }
            else -> { val x = 2 + r.nextInt(8); val y = 2 + r.nextInt(8); "$x × $y" to x * y }
        }
        val near = listOf(a + 1, a - 1, a + 2, a - 2, a + 10, a - 10).filter { it >= 0 && it != a }.distinct().shuffled(r).take(3)
        val opts = (listOf(a) + near).shuffled(r)
        return ClashCard(2, -1, -1, q, opts.map { ClashOption(number = it) }, opts.indexOf(a))
    }

    private fun odd(level: Int, endless: Boolean, r: Random): ClashCard {
        val n = colours(level, endless); val shape = r.nextInt(5); val colour = r.nextInt(n)
        val subtle = (endless || level >= 7) && r.nextBoolean()
        val oddOne = when {
            subtle && shape != 0 -> ClashOption(colour = colour, shape = shape, turn = 1)
            r.nextBoolean() -> { var o = r.nextInt(5); if (o == shape) o = (o + 1) % 5; ClashOption(colour = colour, shape = o) }
            else -> { var c = r.nextInt(n); if (c == colour) c = (c + 1) % n; ClashOption(colour = c, shape = shape) }
        }
        val at = r.nextInt(4)
        return ClashCard(3, -1, -1, "", List(4) { if (it == at) oddOne else ClashOption(colour = colour, shape = shape) }, at)
    }

    /** Points for a right card: ten, times the combo. */
    fun points(s: ClashState) = 10 * (s.combo + 1)

    fun over(s: ClashState) = !s.endless && s.left <= 0

    /** Any button may be tapped. A right one scores and builds the combo; a wrong one only steps the combo down by one. Either way a new card comes. */
    fun tap(s: ClashState, choice: Int): ClashState {
        if (s.settled || over(s)) return s
        val c = card(s)
        return if (choice == c.answer) {
            val toward = s.toward + 1; val up = toward >= 4 && s.combo < 3
            s.copy(index = s.index + 1, score = s.score + points(s), combo = if (up) s.combo + 1 else s.combo, toward = if (toward >= 4) 0 else toward, run = s.run + 1, bestRun = maxOf(s.bestRun, s.run + 1), right = s.right + 1, lastWrong = -1)
        } else s.copy(index = s.index + 1, combo = maxOf(0, s.combo - 1), toward = 0, run = 0, missed = s.missed + 1, lastWrong = choice)
    }

    fun tick(s: ClashState, ms: Int): ClashState = if (s.endless || s.settled) s else s.copy(left = maxOf(0, s.left - ms))

    fun won(s: ClashState) = s.score >= target(s.level)
    fun stars(s: ClashState) = when { s.score >= target(s.level) * 3 / 2 -> 3; s.score >= target(s.level) * 5 / 4 -> 2; else -> 1 }
    fun praise(s: ClashState) = when (stars(s)) { 3 -> "Lightning fast!"; 2 -> "Sharp eyes!"; else -> "Sprint won!" }
}
