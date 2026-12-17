package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class SnapPhase { SETUP, PLAY, OVER }

/**
 * Snap for two to four. The pack is dealt face down as evenly as it goes ([piles], the first card is the top). In turn each player flips
 * their top card onto the middle pile ([centre]). When the card flipped has the same rank as the card under it, the first player to slap
 * their pad takes the whole middle pile to the bottom of theirs. A slap at the wrong moment costs a card, which goes under the middle pile.
 * A player with no cards is out. The last player with cards wins; with a [limit], the player holding most cards when the flips run out wins.
 * The first [people] seats are people at this phone; the others are computer players.
 */
@Serializable
data class SnapState(
    val level: Int, val endless: Boolean = false, val luck: Long, val players: Int = 2, val people: Int = 1,
    val piles: List<List<Card>> = emptyList(), val centre: List<Card> = emptyList(), val turn: Int = 0, val phase: SnapPhase = SnapPhase.SETUP,
    /** True while the two top cards of the middle pile match and nobody has slapped yet. */
    val open: Boolean = false, val flips: Int = 0, val limit: Int = 0, val winner: Int = -1,
    /** The last slap: who, and whether it was right. */
    val slapper: Int = -1, val right: Boolean = false, val took: Int = 0,
    val snaps: List<Int> = emptyList(), val misses: List<Int> = emptyList(), val wins: List<Int> = emptyList(), val draws: Int = 0, val round: Int = 0, val step: Int = 0
)

object Snap {
    fun seats(level: Int) = if (level <= 1) 2 else if (level <= 4) 3 else 4
    /** Flips in a level's match. */
    fun limit(level: Int) = 70 + minOf(level - 1, 10) * 6
    /** Milliseconds between flips: calm at first, brisk later. */
    fun beat(level: Int, endless: Boolean = false) = if (endless) 900 else (1250 - (level - 1) * 45).coerceAtLeast(820)

    fun new(level: Int, endless: Boolean = false, luck: Long) = SnapState(level, endless, luck, players = if (endless) 3 else seats(level))
    fun seat(s: SnapState, players: Int, people: Int) = if (s.phase == SnapPhase.PLAY) s else s.copy(players = players.coerceIn(2, 4), people = people.coerceIn(1, players.coerceIn(2, 4)))
    fun human(s: SnapState, p: Int) = p < s.people

    fun deal(s: SnapState): SnapState {
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits()); val n = s.players
        val fresh = s.wins.size != n
        return s.copy(luck = r.state, piles = List(n) { p -> deck.filterIndexed { i, _ -> i % n == p } }, centre = emptyList(), turn = 0, phase = SnapPhase.PLAY, open = false,
            flips = 0, limit = if (s.endless || s.people > 1) limit(4) else limit(s.level), winner = -1, slapper = -1, right = false, took = 0,
            snaps = List(n) { 0 }, misses = List(n) { 0 }, wins = if (fresh) List(n) { 0 } else s.wins, draws = if (fresh) 0 else s.draws, round = s.round + 1, step = s.step + 1)
    }

    fun inGame(s: SnapState, p: Int) = s.piles[p].isNotEmpty()
    fun matches(centre: List<Card>) = centre.size >= 2 && centre[centre.size - 1].rank == centre[centre.size - 2].rank

    /** The player whose turn it is flips their top card. */
    fun flip(s: SnapState): SnapState {
        if (s.phase != SnapPhase.PLAY || !inGame(s, s.turn)) return s
        val p = s.turn; val c = s.piles[p].first(); val centre = s.centre + c
        val t = s.copy(piles = s.piles.set(p, s.piles[p].drop(1)), centre = centre, open = matches(centre), flips = s.flips + 1, slapper = -1, step = s.step + 1)
        return check(t.copy(turn = next(t, p)))
    }
    /** The next player after [p] who still holds cards. */
    private fun next(s: SnapState, p: Int): Int { for (k in 1..s.players) { val q = (p + k) % s.players; if (s.piles[q].isNotEmpty()) return q }; return p }

    /** Player [p] slaps. Right: they take the middle pile and flip next. Wrong: one of their cards goes under the middle pile. */
    fun slap(s: SnapState, p: Int): SnapState {
        if (s.phase != SnapPhase.PLAY || p !in 0 until s.players) return s
        if (s.open) {
            val r = CardRandom(s.luck); val pile = s.piles[p] + Cards.shuffled(s.centre, r.bits())
            val piles = s.piles.set(p, pile)
            return check(s.copy(luck = r.state, piles = piles, centre = emptyList(), open = false, slapper = p, right = true, took = s.centre.size, turn = p, snaps = s.snaps.set(p, s.snaps[p] + 1), step = s.step + 1))
        }
        if (s.piles[p].isEmpty()) return s
        val burnt = s.piles[p].first()
        val t = s.copy(piles = s.piles.set(p, s.piles[p].drop(1)), centre = listOf(burnt) + s.centre, slapper = p, right = false, took = 1, misses = s.misses.set(p, s.misses[p] + 1), step = s.step + 1)
        return check(if (t.piles[t.turn].isEmpty()) t.copy(turn = next(t, t.turn)) else t)
    }

    private fun check(s: SnapState): SnapState {
        val left = (0 until s.players).filter { s.piles[it].isNotEmpty() }
        val timeUp = s.limit > 0 && s.flips >= s.limit && !s.open
        if (left.size > 1 && !timeUp) return s
        // Every card is someone's: a lone player also gets what lies in the middle.
        val sizes = s.piles.map { it.size }; val most = sizes.max(); val best = (0 until s.players).filter { sizes[it] == most }
        val w = if (left.size == 1) left[0] else if (best.size == 1) best[0] else -1
        val piles = if (left.size == 1 && s.centre.isNotEmpty()) s.piles.set(w, s.piles[w] + s.centre) else s.piles
        return s.copy(piles = piles, centre = if (left.size == 1) emptyList() else s.centre, phase = SnapPhase.OVER, open = false, winner = w,
            wins = if (w >= 0) s.wins.set(w, s.wins[w] + 1) else s.wins, draws = s.draws + if (w < 0) 1 else 0)
    }

    fun youWon(s: SnapState) = s.phase == SnapPhase.OVER && s.winner == 0
    fun stars(s: SnapState): Int { val n = s.piles[0].size; return if (n == 52 || s.misses[0] == 0 && n >= 30) 3 else if (n >= 22) 2 else 1 }

    private fun <T> List<T>.set(i: Int, v: T) = mapIndexed { k, x -> if (k == i) v else x }
}

/**
 * How quick the computer players are. They see only the cards face up in the middle, like everyone else.
 * Each seat has its own speed; stronger levels react sooner and make fewer false slaps.
 */
object SnapBot {
    /** Milliseconds from the matching card landing to the computer's slap. */
    fun reflex(level: Int, seat: Int, endless: Boolean, luck: CardRandom): Int {
        val base = if (endless) 560 else (1150 - (level - 1) * 90).coerceAtLeast(330)
        return base + seat * 45 + luck.next(260) - 80
    }
    /** A weak player sometimes slaps when two cards only look alike (same colour and next to each other). */
    fun fooled(level: Int, endless: Boolean, centre: List<Card>, luck: CardRandom): Boolean {
        if (centre.size < 2) return false
        val a = centre[centre.size - 1]; val b = centre[centre.size - 2]
        val alike = a.red == b.red && kotlin.math.abs(a.rank - b.rank) == 1
        val chance = if (endless) 6 else (22 - level * 2).coerceAtLeast(2)
        return alike && luck.next(100) < chance
    }
}
