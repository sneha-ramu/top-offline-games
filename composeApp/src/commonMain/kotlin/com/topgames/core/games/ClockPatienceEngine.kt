package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Clock Patience: thirteen piles of four face-down cards, twelve round a clock face (pile h holds the hour h, ace at one o'clock up to the queen
 * at twelve) and the kings' pile in the middle. The [hand] card was just turned up from pile [from]; it goes face up under the pile of its
 * hour ([placed]), and the top card of that pile is turned next. The clock stops when the fourth king comes up; it is beaten when every card
 * has been turned. A level asks for [goal] cards; its deal is chosen so the goal can be reached, and a full clock is luck.
 */
@Serializable
data class ClockPatienceState(
    val level: Int, val endless: Boolean = false, val deal: Int = 0, val goal: Int = 0,
    val piles: List<List<Card>>, val placed: List<List<Card>> = List(13) { emptyList() }, val hand: Card? = null, val from: Int = ClockPatience.KINGS,
    val misses: Int = 0, val clocks: Int = 0, val games: Int = 0, val total: Int = 0
) {
    val up: Int get() = placed.sumOf { it.size }
    val kings: Int get() = placed[ClockPatience.KINGS].size
}

object ClockPatience {
    const val KINGS = 12

    /** The pile a card belongs to: ace at one o'clock (pile 0) up to queen at twelve (pile 11); kings in the middle. */
    fun home(c: Card) = c.rank - 1
    /** Cards to turn for a level: a gentle start, rising to forty. */
    fun goalFor(level: Int) = minOf(40, 14 + 2 * (level - 1))

    fun new(level: Int, endless: Boolean = false, deal: Int = level, clocks: Int = 0, games: Int = 0, total: Int = 0): ClockPatienceState {
        val goal = if (endless) 0 else goalFor(level)
        var k = 0
        while (true) {
            val s = from(Cards.shuffled(Cards.deck(), deal * 7919L + k * 104729L + 23), level, endless, deal, goal)
            if (result(s) >= goal || k > 4000) return s.copy(clocks = clocks, games = games, total = total)
            k++
        }
    }
    /** Dealt round the clock one card at a time, the kings' pile last in each round, then the first card of the middle pile turned. */
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, deal: Int = 0, goal: Int = 0): ClockPatienceState {
        val piles = List(13) { p -> (0 until 4).map { r -> pack[r * 13 + p] } }
        return ClockPatienceState(level, endless, deal, goal, piles.mapIndexed { i, p -> if (i == KINGS) p.dropLast(1) else p }, hand = piles[KINGS].last(), from = KINGS)
    }

    fun over(s: ClockPatienceState) = s.hand == null
    fun full(s: ClockPatienceState) = s.up == 52
    /** Puts the hand card under its hour and turns the next card from that pile. */
    fun place(s: ClockPatienceState): ClockPatienceState {
        val c = s.hand ?: return s; val h = home(c); val placed = s.placed.toMutableList(); placed[h] = placed[h] + c
        if (h == KINGS && placed[KINGS].size == 4) return s.copy(placed = placed, hand = null, from = h)
        // The pile of the card's hour always has a card left (only the middle pile can run out first), but be safe.
        val next = if (s.piles[h].isNotEmpty()) h else s.piles.indexOfFirst { it.isNotEmpty() }
        if (next < 0) return s.copy(placed = placed, hand = null, from = h)
        val piles = s.piles.toMutableList(); val turned = piles[next].last(); piles[next] = piles[next].dropLast(1)
        return s.copy(placed = placed, piles = piles, hand = turned, from = next)
    }
    /** How many cards a deal turns up, played to the end. */
    fun result(s: ClockPatienceState): Int { var x = s; while (!over(x)) x = place(x); return x.up }
    fun points(s: ClockPatienceState) = s.up * 10 + if (full(s)) 520 else 0
    fun stars(s: ClockPatienceState) = if (full(s)) 3 else if (s.up >= s.goal + 6 && s.misses == 0) 2 else 1
    fun hourWords(p: Int) = if (p == KINGS) "the middle" else "${p + 1} o'clock"
}
