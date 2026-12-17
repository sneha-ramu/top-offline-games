package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Count & Feed: a hungry animal asks for a number of treats, shown as dots and a big number. Every treat put in the bowl
 * is counted out loud with a rising note; when the bowl holds just what was asked for, the animal eats. Later levels ask
 * for simple sums: some treats are already in the bowl, and the child adds the rest.
 */
@Serializable
data class CountFeedState(
    val level: Int,
    val endless: Boolean = false,
    /** How big Endless is: 0 small numbers, 1 up to ten with some adding, 2 up to twenty. */
    val pace: Int = 1,
    /** The animal at the table, one of the sixteen friends. */
    val animal: Int = 0,
    /** What it likes to eat. */
    val treat: Int = 0,
    /** For a sum: treats already in the bowl when the animal sits down. 0 when it is plain counting. */
    val first: Int = 0,
    /** How many treats the animal wants in all. */
    val need: Int = 1,
    /** Treats in the bowl now, the first ones included. */
    val inBowl: Int = 0,
    /** Animals fed this level, and how many the level has. */
    val fed: Int = 0,
    val toFeed: Int = 3,
    /** Endless: every animal fed so far. */
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = animal in 0..15 && treat in 0 until CountFeed.TREATS && need in 1..CountFeed.MOST && first in 0 until need &&
        inBowl in first..need && fed in 0..toFeed && toFeed in 1..6 && pace in 0..2 && level >= 1
    val adding get() = first > 0
}

object CountFeed {
    const val TREATS = 8
    const val MOST = 20
    val TreatNames = listOf("carrot", "fish", "bone", "banana", "apple", "strawberry", "cookie", "clover")
    val TreatPlural = listOf("carrots", "fish", "bones", "bananas", "apples", "strawberries", "cookies", "clovers")
    /** What each of the sixteen friends likes best: cat, dog, cow, pig, duck, sheep, frog, lion, elephant, owl, bunny, bear, monkey, penguin, fox, chick. */
    val Likes = listOf(1, 2, 7, 4, 6, 7, 5, 2, 3, 5, 0, 5, 3, 1, 4, 6)

    /** The smallest and largest number a level asks for: tiny at first, up to twenty later. */
    fun range(level: Int): IntRange = when (level) { 1 -> 1..3; 2 -> 1..5; 3 -> 2..6; 4 -> 3..8; 5 -> 4..10; 6 -> 5..12; 7 -> 6..15; else -> 6..MOST }
    /** From level 8 every other friend asks for a sum; the sums grow to twenty. */
    fun sumMost(level: Int) = (10 + (level - 8)).coerceIn(5, MOST)
    fun animalsIn(level: Int) = if (level <= 2) 3 else 4

    private fun pick(r: Random, level: Int, endless: Boolean, pace: Int, index: Int, before: CountFeedState?): Triple<Int, Int, Int> {
        val adding = if (endless) pace > 0 && index % (if (pace == 1) 3 else 2) == 1 else level >= 8 && index % 2 == 1
        var animal: Int; do animal = r.nextInt(16) while (before != null && animal == before.animal)
        var need: Int; var first = 0; var tries = 0
        do {
            if (adding) {
                val most = if (endless) (if (pace == 1) 10 else MOST) else sumMost(level)
                need = r.nextInt(3, most + 1); first = r.nextInt(1, need)
            } else {
                val span = if (endless) listOf(1..5, 1..10, 5..MOST)[pace] else range(level)
                need = r.nextInt(span.first, span.last + 1); first = 0
            }
            tries++
        } while (before != null && need == before.need && tries < 6)
        return Triple(animal, need, first)
    }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0): CountFeedState {
        val r = Random(seed); val (a, n, f) = pick(r, level, endless, pace, 0, null)
        return CountFeedState(level, endless, pace, a, Likes[a], f, n, f, 0, if (endless) 1 else animalsIn(level), done, 0, seed)
    }

    fun full(s: CountFeedState) = s.inBowl >= s.need
    /** One more treat in the bowl. Once the bowl holds what was asked for, the animal eats and nothing more goes in. */
    fun add(s: CountFeedState): CountFeedState = if (full(s)) s else s.copy(inBowl = s.inBowl + 1)
    /** Takes one of the child's treats back out of the bowl. The ones that were there at the start stay. */
    fun take(s: CountFeedState): CountFeedState = if (full(s) || s.inBowl <= s.first) s else s.copy(inBowl = s.inBowl - 1)

    /** The animal has eaten: the next one sits down, or the level is done. */
    fun next(s: CountFeedState, seed: Int): CountFeedState {
        if (!full(s)) return s
        val fed = s.fed + 1
        if (!s.endless && fed >= s.toFeed) return s.copy(fed = fed)
        val r = Random(seed); val idx = if (s.endless) s.done + 1 else fed
        val (a, n, f) = pick(r, s.level, s.endless, s.pace, idx, s)
        return s.copy(animal = a, treat = Likes[a], first = f, need = n, inBowl = f, fed = if (s.endless) 0 else fed, done = s.done + 1, seed = seed)
    }

    fun won(s: CountFeedState) = !s.endless && s.fed >= s.toFeed
    fun progress(s: CountFeedState) = if (s.endless) (s.inBowl.toFloat() / s.need) else ((s.fed + s.inBowl.toFloat() / s.need) / s.toFeed).coerceIn(0f, 1f)
    fun stars(s: CountFeedState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }

    /** The goal in one plain line, for the top card and the start of a level. */
    fun line(s: CountFeedState) = if (s.adding) "${s.first} and ${s.need - s.first} more makes ${s.need}" else "${s.need} ${if (s.need == 1) TreatNames[s.treat] else TreatPlural[s.treat]}, please"
    fun hint(s: CountFeedState): String = when {
        s.adding -> "There are ${s.first} in the bowl. Add ${s.need - s.inBowl} more to make ${s.need}. Count the dots as you go."
        s.inBowl == 0 -> "Drag a ${TreatNames[s.treat]} from the basket into the bowl, or tap the basket. Count them up to ${s.need}."
        else -> "${s.inBowl} in the bowl. ${s.need - s.inBowl} more to make ${s.need}."
    }
}
