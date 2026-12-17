package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class OldMaidPhase { SETUP, PLAY, OVER }

/**
 * Old Maid for two to four players. The queen of clubs is taken out, so of the three queens left one can never be paired: she is the Old Maid.
 * All cards are dealt; pairs of the same rank are put down. In turn each player draws a hidden card from the next player who still holds cards.
 * Players with no cards are safe; whoever is left holding the Old Maid at the end loses. [safe] lists players in the order they went out.
 * [lastFrom], [lastCard] and [lastPair] describe the last draw, for the table to show it.
 */
@Serializable
data class OldMaidState(
    val level: Int, val endless: Boolean = false, val friends: Boolean = false, val players: Int = 2, val luck: Long,
    val hands: List<List<Card>> = emptyList(), val down: List<Card> = emptyList(), val turn: Int = 0, val phase: OldMaidPhase = OldMaidPhase.SETUP,
    val safe: List<Int> = emptyList(), val loser: Int = -1, val lastFrom: Int = -1, val lastCard: Card? = null, val lastPair: Boolean = false, val draws: Int = 0,
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val step: Int = 0
)

object OldMaid {
    private val Gone = Cards.of("QC")
    fun human(s: OldMaidState, p: Int) = p == 0 || s.friends
    fun pack() = Cards.deck() - Gone
    fun playersFor(level: Int) = when { level <= 2 -> 2; level <= 5 -> 3; else -> 4 }
    fun new(level: Int, endless: Boolean = false, luck: Long, friends: Boolean = false, players: Int = playersFor(level)) = OldMaidState(level, endless, friends, players.coerceIn(2, 4), luck)

    fun sortHand(h: List<Card>) = h.sortedWith(compareBy({ if (it.rank == 1) 14 else it.rank }, { it.suit }))
    /** Takes every pair out of a hand: returns what is kept and what goes down. */
    fun pairsOut(h: List<Card>): Pair<List<Card>, List<Card>> {
        val down = h.groupBy { it.rank }.values.flatMap { g -> g.take(g.size - g.size % 2) }.toSet()
        return h.filter { it !in down } to h.filter { it in down }
    }

    fun deal(s: OldMaidState, players: Int = s.players): OldMaidState {
        val r = CardRandom(s.luck); val deck = Cards.shuffled(pack(), r.bits()); val n = players.coerceIn(2, 4)
        val start = List(n) { p -> deck.filterIndexed { i, _ -> i % n == p } }
        val kept = start.map { pairsOut(it) }
        val t = s.copy(luck = r.state, players = n, hands = kept.map { sortHand(it.first) }, down = kept.flatMap { it.second }, turn = r.next(n).let { if (s.games == 0 && !s.friends) 0 else it }, phase = OldMaidPhase.PLAY,
            safe = emptyList(), loser = -1, lastFrom = -1, lastCard = null, lastPair = false, draws = 0, step = s.step + 1)
        return settle(t, t.turn)
    }

    fun next(s: OldMaidState, p: Int): Int { var q = (p + 1) % s.players; repeat(s.players) { if (s.hands[q].isNotEmpty() && q != p) return q; q = (q + 1) % s.players }; return p }
    /** Whose cards the player on turn draws from. */
    fun source(s: OldMaidState, p: Int = s.turn) = next(s, p)

    /** The player on turn draws the card at [index] of the source's hand. */
    fun draw(s: OldMaidState, index: Int): OldMaidState {
        if (s.phase != OldMaidPhase.PLAY) return s
        val p = s.turn; val from = source(s); if (from == p || index !in s.hands[from].indices) return s
        val c = s.hands[from][index]; val mate = s.hands[p].firstOrNull { it.rank == c.rank }
        val hands = s.hands.mapIndexed { i, h -> when (i) { from -> h - c; p -> if (mate != null) h - mate else sortHand(h + c); else -> h } }
        val t = s.copy(hands = hands, down = if (mate != null) s.down + mate + c else s.down, lastFrom = from, lastCard = c, lastPair = mate != null, draws = s.draws + 1, step = s.step + 1)
        return settle(t, p)
    }
    /** Marks players who have run out of cards as safe, ends the game when one hand is left, else passes the turn on from [after]. */
    private fun settle(s: OldMaidState, after: Int): OldMaidState {
        val safe = s.safe + (0 until s.players).filter { s.hands[it].isEmpty() && it !in s.safe }
        val left = (0 until s.players).filter { s.hands[it].isNotEmpty() }
        if (left.size <= 1) {
            val loser = left.firstOrNull() ?: -1
            val t = s.copy(safe = safe, loser = loser, phase = OldMaidPhase.OVER)
            return t.copy(games = t.games + 1, wonGames = t.wonGames + if (loser != 0) 1 else 0)
        }
        val t = s.copy(safe = safe)
        val turn = if (s.lastFrom < 0) (if (t.hands[after].isNotEmpty()) after else next(t, after)) else next(t, after)
        return t.copy(turn = turn)
    }
    fun gameOver(s: OldMaidState) = s.phase == OldMaidPhase.OVER
    fun youWon(s: OldMaidState) = gameOver(s) && s.loser != 0
    fun stars(s: OldMaidState) = when (s.safe.indexOf(0)) { 0 -> 3; in 1 until s.players / 2 + 1 -> 2; else -> 1 }
}

/** A computer sees only its own cards and how many the others hold. It picks a card it cannot see, so any choice is fair. */
class OldMaidView(val seat: Int, val mine: List<Card>, val counts: List<Int>, val from: Int)

object OldMaidBot {
    fun view(s: OldMaidState, p: Int = s.turn) = OldMaidView(p, s.hands[p], s.hands.map { it.size }, OldMaid.source(s, p))
    fun pick(v: OldMaidView, luck: CardRandom) = luck.next(v.counts[v.from].coerceAtLeast(1))
    fun act(s: OldMaidState, luck: CardRandom) = OldMaid.draw(s, pick(view(s), luck))
}
