package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.random.Random

/*
 * Memory for two. The cards lie face down in a grid; the player whose turn it is turns two. A pair is theirs and they go
 * again; two that differ stay up for a moment, then turn back and the other player goes. When every pair is found,
 * the one with more pairs wins (equal is a draw). The computer remembers only cards it has seen face up, and how many
 * it keeps in mind grows with the level; it never looks at a face-down card.
 */

@Serializable
data class MemoryDuelState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val deck: Int = 0,
    /** The picture on each card; every picture is on exactly two cards. */
    val cards: List<Int> = emptyList(),
    /** Who took each card: -1 still on the table, 0 the lower player, 1 the upper. */
    val taken: List<Int> = emptyList(),
    /** Cards face up just now that are not taken: none, one, or two that did not match. */
    val up: List<Int> = emptyList(),
    val turn: Int = 0, val pairs: List<Int> = listOf(0, 0),
    /** The computer's memory: cards it saw, oldest first. */
    val known: List<Int> = emptyList(),
    val flips: Int = 0, val won: Int = 0, val lost: Int = 0, val drawn: Int = 0, val seed: Int = 1, val starter: Int = 0
) {
    val over get() = cards.isNotEmpty() && taken.none { it < 0 }
    /** Who won once every pair is found: 0, 1, or 2 for a draw; -1 while playing. */
    val winner get() = if (!over) -1 else if (pairs[0] > pairs[1]) 0 else if (pairs[1] > pairs[0]) 1 else 2
    /** Two different cards are showing and must turn back before anyone goes on. */
    val miss get() = up.size == 2
}

object MemoryDuel {
    const val DECKS = 3
    /** Cards on the table by level: 12 at first, 36 at most. */
    fun count(level: Int) = when { level <= 1 -> 12; level <= 2 -> 16; level <= 4 -> 20; level <= 6 -> 24; level <= 9 -> 30; else -> 36 }
    /** Columns and rows for [n] cards, upright. */
    fun grid(n: Int): Pair<Int, Int> = when (n) { 12 -> 3 to 4; 16 -> 4 to 4; 20 -> 4 to 5; 24 -> 4 to 6; 30 -> 5 to 6; else -> 6 to 6 }
    /** How many cards the computer keeps in mind, and how surely it notices one it sees. */
    fun mind(level: Int) = (3 + (level - 1) * .3f).toInt().coerceAtMost(7)
    fun notice(level: Int) = (.48f + .34f * (1f - exp(-(level - 1) / 8f))).coerceAtMost(.9f)

    fun deal(level: Int, endless: Boolean, two: Boolean, seed: Int, n: Int = count(level), deck: Int = (seed % DECKS + DECKS) % DECKS, starter: Int = 0): MemoryDuelState {
        val rng = Random(seed * 7919 + n); val pics = (0 until 18).shuffled(rng).take(n / 2)
        val cards = (pics + pics).shuffled(rng)
        return MemoryDuelState(level, endless, two, deck, cards, List(n) { -1 }, emptyList(), starter, listOf(0, 0), emptyList(), 0, seed = seed, starter = starter)
    }

    /** Any card still face down may be turned by the player whose turn it is; anything else does nothing. */
    fun canFlip(s: MemoryDuelState, i: Int) = !s.over && !s.miss && i in s.cards.indices && s.taken[i] < 0 && i !in s.up

    /** Turns card [i] up. A pair goes to the player and they go again; a miss stays up until [settle]. */
    fun flip(s: MemoryDuelState, i: Int): MemoryDuelState {
        if (!canFlip(s, i)) return s
        val seen = see(s, i); val up = s.up + i
        if (up.size < 2) return seen.copy(up = up, flips = s.flips + 1)
        val (a, b) = up
        return if (s.cards[a] == s.cards[b]) seen.copy(up = emptyList(), taken = s.taken.mapIndexed { k, t -> if (k == a || k == b) s.turn else t }, pairs = s.pairs.mapIndexed { k, p -> if (k == s.turn) p + 1 else p }, known = seen.known - a - b, flips = s.flips + 1)
        else seen.copy(up = up, flips = s.flips + 1)
    }

    /** The two cards that did not match turn back, and the other player goes. */
    fun settle(s: MemoryDuelState) = if (!s.miss) s else s.copy(up = emptyList(), turn = 1 - s.turn)

    /** The computer sees card [i] turned up: it may notice it, and old memories fade when its mind is full. */
    private fun see(s: MemoryDuelState, i: Int): MemoryDuelState {
        if (s.two) return s
        val rng = Random(s.seed * 31 + s.flips * 977 + i)
        if (rng.nextFloat() > notice(s.level)) return s
        val k = (s.known - i) + i; return s.copy(known = if (k.size > mind(s.level)) k.drop(k.size - mind(s.level)) else k)
    }

    /** The next card the computer turns. It knows only what is in [MemoryDuelState.known] and the cards showing now. */
    fun botPick(s: MemoryDuelState): Int {
        val rng = Random(s.seed * 13 + s.flips * 7 + 5)
        val left = s.cards.indices.filter { s.taken[it] < 0 && it !in s.up }
        if (left.isEmpty()) return -1
        val mem = s.known.filter { s.taken[it] < 0 }
        if (s.up.size == 1) {
            val first = s.up[0]
            // Its pair, if remembered.
            mem.firstOrNull { it != first && s.cards[it] == s.cards[first] }?.let { return it }
            // Otherwise a card it has never seen, if there is one: a known card would surely miss.
            val fresh = left.filter { it !in mem }
            return if (fresh.isNotEmpty()) fresh[rng.nextInt(fresh.size)] else left[rng.nextInt(left.size)]
        }
        // A remembered pair first.
        for (a in mem) for (b in mem) if (a < b && s.cards[a] == s.cards[b]) return a
        val fresh = left.filter { it !in mem }
        return if (fresh.isNotEmpty()) fresh[rng.nextInt(fresh.size)] else left[rng.nextInt(left.size)]
    }

    /** After a board: the tally moves on and a new board is dealt; the loser of this one starts the next. */
    fun next(s: MemoryDuelState): MemoryDuelState {
        val w = s.winner; val starter = if (w == 0) 1 else if (w == 1) 0 else 1 - s.starter
        val n = deal(s.level, s.endless, s.two, s.seed + 1, s.cards.size, (s.deck + 1) % DECKS, starter)
        return n.copy(won = s.won + if (w == 0) 1 else 0, lost = s.lost + if (w == 1) 1 else 0, drawn = s.drawn + if (w == 2) 1 else 0)
    }

    fun stars(s: MemoryDuelState): Int { val d = s.pairs[0] - s.pairs[1]; return if (d >= s.cards.size / 4) 3 else if (d >= 2) 2 else 1 }
}
