package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class WarPhase { SETUP, FLIP, WAR, SHOWN, OVER }

/**
 * War for two. Each player holds a face-down pile ([piles], the first card is the top). In turn of a battle both turn their top card
 * face up into the middle ([pots]); the higher rank (ace high) takes every card in the middle to the bottom of their pile.
 * Equal cards start a war: each puts three cards face down and one face up, and the higher of those takes the lot.
 * A player who cannot finish a war plays their last card face up; a player with no card left has lost.
 * [placed] tells who has put their cards down in this step. With a [limit], the player holding more cards when the flips run out wins.
 */
@Serializable
data class WarState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val luck: Long,
    val piles: List<List<Card>> = listOf(emptyList(), emptyList()), val pots: List<List<Card>> = listOf(emptyList(), emptyList()),
    /** How many cards of each pot lie face down (counted from its start, war by war). */
    val down: List<List<Int>> = listOf(emptyList(), emptyList()),
    val placed: List<Boolean> = listOf(false, false), val phase: WarPhase = WarPhase.SETUP, val taker: Int = -1, val wars: Int = 0,
    val flips: Int = 0, val limit: Int = 0, val winner: Int = -1, val battlesWon: List<Int> = listOf(0, 0), val warsWon: List<Int> = listOf(0, 0),
    val bestRun: Int = 0, val run: Int = 0, val matches: List<Int> = listOf(0, 0), val draws: Int = 0, val step: Int = 0
)

object War {
    /** Flips in a level's battle: a quick fight at first, a little longer later. Endless plays until one side holds every card. */
    fun limit(level: Int) = 26 + minOf(level - 1, 12) * 4

    fun new(level: Int, endless: Boolean = false, two: Boolean = false, luck: Long) = WarState(level, endless, two, luck)

    /** Shuffles and deals 26 each. A finished battle starts again, keeping the tally. */
    fun deal(s: WarState): WarState {
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits())
        return s.copy(luck = r.state, piles = listOf(deck.take(26), deck.drop(26)), pots = listOf(emptyList(), emptyList()), down = listOf(emptyList(), emptyList()),
            placed = listOf(false, false), phase = WarPhase.FLIP, taker = -1, wars = 0, flips = 0, limit = if (s.endless) 0 else limit(s.level), winner = -1,
            battlesWon = listOf(0, 0), warsWon = listOf(0, 0), run = 0, step = s.step + 1)
    }

    fun high(c: Card) = if (c.rank == 1) 14 else c.rank
    /** The card each player shows now, if any. */
    fun shown(s: WarState, p: Int): Card? = s.pots[p].lastOrNull()?.takeIf { s.pots[p].size > (s.down[p].lastOrNull() ?: 0) }
    fun count(s: WarState, p: Int) = s.piles[p].size
    fun canPlay(s: WarState, p: Int) = (s.phase == WarPhase.FLIP || s.phase == WarPhase.WAR) && !s.placed[p] && s.piles[p].isNotEmpty()

    /**
     * Player [p] puts their cards down: one face up in a plain battle; in a war three face down (fewer when short, always keeping one) and one face up.
     * When both have played, the step is decided.
     */
    fun play(s: WarState, p: Int): WarState {
        if (!canPlay(s, p)) return s
        val pile = s.piles[p]; val war = s.phase == WarPhase.WAR
        val hidden = if (war) minOf(3, pile.size - 1) else 0
        val put = pile.take(hidden + 1)
        val downs = s.down[p].let { if (war) it + (s.pots[p].size + hidden) else it }
        var t = s.copy(piles = s.piles.set(p, pile.drop(hidden + 1)), pots = s.pots.set(p, s.pots[p] + put), down = s.down.set(p, downs), placed = s.placed.set(p, true), step = s.step + 1)
        if (t.placed.all { it }) t = decide(t)
        return t
    }

    /** Both play at once (the player against the computer, or the quick flip). */
    fun playBoth(s: WarState): WarState = play(play(s, 0), 1)

    private fun decide(s: WarState): WarState {
        val a = high(shown(s, 0)!!); val b = high(shown(s, 1)!!)
        val flips = if (s.phase == WarPhase.FLIP) s.flips + 1 else s.flips
        if (a != b) return s.copy(phase = WarPhase.SHOWN, taker = if (a > b) 0 else 1, flips = flips)
        // A tie: war, unless someone has nothing left to fight with.
        val out = (0..1).filter { s.piles[it].isEmpty() }
        return when {
            out.size == 2 -> s.copy(phase = WarPhase.SHOWN, taker = -2, flips = flips)
            out.size == 1 -> s.copy(phase = WarPhase.SHOWN, taker = 1 - out[0], flips = flips)
            else -> s.copy(phase = WarPhase.WAR, placed = listOf(false, false), wars = s.wars + 1, flips = flips)
        }
    }

    /** The cards in the middle go to the bottom of the taker's pile, in a random order, so no battle repeats for ever. */
    fun collect(s: WarState): WarState {
        if (s.phase != WarPhase.SHOWN) return s
        val r = CardRandom(s.luck)
        var piles = s.piles
        if (s.taker >= 0) piles = piles.set(s.taker, piles[s.taker] + Cards.shuffled(s.pots[0] + s.pots[1], r.bits()))
        else piles = listOf(piles[0] + s.pots[0], piles[1] + s.pots[1]) // both ran out in the same war: everyone takes back their own
        val wasWar = s.wars > 0
        val run = if (s.taker == 0) s.run + 1 else 0
        var t = s.copy(luck = r.state, piles = piles, pots = listOf(emptyList(), emptyList()), down = listOf(emptyList(), emptyList()), placed = listOf(false, false),
            phase = WarPhase.FLIP, wars = 0, battlesWon = if (s.taker >= 0) s.battlesWon.set(s.taker, s.battlesWon[s.taker] + 1) else s.battlesWon,
            warsWon = if (wasWar && s.taker >= 0) s.warsWon.set(s.taker, s.warsWon[s.taker] + 1) else s.warsWon, run = run, bestRun = maxOf(s.bestRun, run), taker = -1, step = s.step + 1)
        val empty = (0..1).filter { t.piles[it].isEmpty() }
        val timeUp = t.limit > 0 && t.flips >= t.limit
        if (empty.isNotEmpty() || timeUp) {
            val w = when { empty.size == 1 -> 1 - empty[0]; t.piles[0].size > t.piles[1].size -> 0; t.piles[1].size > t.piles[0].size -> 1; else -> -1 }
            t = t.copy(phase = WarPhase.OVER, winner = w, matches = if (w >= 0) t.matches.set(w, t.matches[w] + 1) else t.matches, draws = t.draws + if (w < 0) 1 else 0)
        }
        return t
    }

    fun youWon(s: WarState) = s.phase == WarPhase.OVER && s.winner == 0
    /** Three stars for a clear win, two for a good one, one for a close one. */
    fun stars(s: WarState): Int { val n = s.piles[0].size; return if (n == 52 || n >= 40) 3 else if (n >= 32) 2 else 1 }

    private fun <T> List<T>.set(i: Int, v: T) = mapIndexed { k, x -> if (k == i) v else x }
}
