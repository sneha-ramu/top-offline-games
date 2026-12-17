package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class GoFishPhase { SETUP, PLAY, OVER }

/** One question at the table, which everyone heard: [by] asked [to] for [rank] and got [got] cards; else went fishing, and [lucky] if the catch was that rank. [book] is a rank put down after it, or 0. */
@Serializable
data class GoFishAsk(val by: Int, val to: Int, val rank: Int, val got: Int, val fished: Boolean, val lucky: Boolean, val book: Int = 0)

/**
 * Go Fish for two to four players. Seven cards each for two players, five for more; the rest is the ocean. On your turn ask another player for a rank
 * you hold: they hand over every card of it and you ask again. If they have none, "go fish": take a card from the ocean, and if it is the rank you asked for,
 * ask again. Four of a rank make a book, put down at once. A player with no cards takes one from the ocean. When all thirteen books are down, most books wins.
 */
@Serializable
data class GoFishState(
    val level: Int, val endless: Boolean = false, val friends: Boolean = false, val players: Int = 2, val luck: Long,
    val hands: List<List<Card>> = emptyList(), val ocean: List<Card> = emptyList(), val books: List<List<Int>> = emptyList(), val turn: Int = 0,
    val phase: GoFishPhase = GoFishPhase.SETUP, val log: List<GoFishAsk> = emptyList(), val caught: Card? = null,
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val step: Int = 0
)

object GoFish {
    fun human(s: GoFishState, p: Int) = p == 0 || s.friends
    fun playersFor(level: Int) = when { level <= 2 -> 2; level <= 5 -> 3; else -> 4 }
    fun new(level: Int, endless: Boolean = false, luck: Long, friends: Boolean = false, players: Int = playersFor(level)) = GoFishState(level, endless, friends, players.coerceIn(2, 4), luck)
    fun sortHand(h: List<Card>) = h.sortedWith(compareBy({ if (it.rank == 1) 14 else it.rank }, { it.suit }))
    fun rankName(rank: Int, n: Int = 2) = when (rank) { 1 -> if (n == 1) "ace" else "aces"; 11 -> if (n == 1) "jack" else "jacks"; 12 -> if (n == 1) "queen" else "queens"; 13 -> if (n == 1) "king" else "kings"; 6 -> if (n == 1) "6" else "6s"; else -> if (n == 1) "$rank" else "${rank}s" }

    fun deal(s: GoFishState, players: Int = s.players): GoFishState {
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits()); val n = players.coerceIn(2, 4); val each = if (n == 2) 7 else 5
        val hands = List(n) { p -> sortHand(deck.subList(p * each, p * each + each)) }
        var t = s.copy(luck = r.state, players = n, hands = hands, ocean = deck.drop(n * each), books = List(n) { emptyList() }, turn = if (s.friends || s.games > 0) r.next(n) else 0,
            phase = GoFishPhase.PLAY, log = emptyList(), caught = null, step = s.step + 1)
        for (p in 0 until n) t = booksFor(t, p).first
        return t
    }

    /** Puts down any book of four in [p]'s hand: returns the new state and the rank put down, or 0. */
    private fun booksFor(s: GoFishState, p: Int): Pair<GoFishState, Int> {
        val full = s.hands[p].groupBy { it.rank }.filter { it.value.size == 4 }.keys.firstOrNull() ?: return s to 0
        val t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h.filter { it.rank != full } else h }, books = s.books.mapIndexed { i, b -> if (i == p) b + full else b })
        return t to full
    }
    fun bookCount(s: GoFishState) = s.books.sumOf { it.size }
    fun canAsk(s: GoFishState, to: Int, rank: Int) = s.phase == GoFishPhase.PLAY && to != s.turn && to in 0 until s.players && s.hands[to].isNotEmpty() && s.hands[s.turn].any { it.rank == rank }
    /** Why this question can't be asked, in plain words, or null. */
    fun why(s: GoFishState, to: Int, rank: Int) = when { s.hands[s.turn].none { it.rank == rank } -> "You can only ask for a rank you hold"; s.hands[to].isEmpty() -> "They have no cards"; else -> null }
    fun targets(s: GoFishState) = (0 until s.players).filter { it != s.turn && s.hands[it].isNotEmpty() }

    fun ask(s: GoFishState, to: Int, rank: Int): GoFishState {
        if (!canAsk(s, to, rank)) return s
        val p = s.turn; val given = s.hands[to].filter { it.rank == rank }
        if (given.isNotEmpty()) {
            var t = s.copy(hands = s.hands.mapIndexed { i, h -> when (i) { p -> sortHand(h + given); to -> h - given.toSet(); else -> h } }, caught = null, step = s.step + 1)
            val (u, book) = booksFor(t, p); t = u
            t = t.copy(log = s.log + GoFishAsk(p, to, rank, given.size, false, false, book))
            return carryOn(t, p, again = true)
        }
        if (s.ocean.isEmpty()) return carryOn(s.copy(log = s.log + GoFishAsk(p, to, rank, 0, false, false), caught = null, step = s.step + 1), p, again = false)
        val c = s.ocean.first(); var t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) sortHand(h + c) else h }, ocean = s.ocean.drop(1), caught = c, step = s.step + 1)
        val (u, book) = booksFor(t, p); t = u
        val lucky = c.rank == rank
        t = t.copy(log = s.log + GoFishAsk(p, to, rank, 0, true, lucky, book))
        return carryOn(t, p, again = lucky)
    }
    /** Ends the game when all books are down; otherwise the same player goes again or the next one with cards does. Empty hands take one from the ocean. */
    private fun carryOn(s: GoFishState, p: Int, again: Boolean): GoFishState {
        if (bookCount(s) >= 13) { val t = s.copy(phase = GoFishPhase.OVER); return t.copy(games = t.games + 1, wonGames = t.wonGames + if (youWon(t)) 1 else 0) }
        var t = s; var q = if (again) p else (p + 1) % s.players
        repeat(s.players + 1) {
            if (t.hands[q].isEmpty() && t.ocean.isNotEmpty()) { val c = t.ocean.first(); t = t.copy(hands = t.hands.mapIndexed { i, h -> if (i == q) listOf(c) else h }, ocean = t.ocean.drop(1)) }
            if (t.hands[q].isNotEmpty() && (0 until t.players).any { it != q && t.hands[it].isNotEmpty() }) return t.copy(turn = q)
            q = (q + 1) % t.players
        }
        // Nobody else holds cards and the ocean is empty: what is left can only be books in one hand, so put them down.
        var u = t; for (x in 0 until t.players) { while (true) { val (v, b) = booksFor(u, x); if (b == 0) break; u = v } }
        return u.copy(phase = GoFishPhase.OVER, games = u.games + 1, wonGames = u.wonGames + if (youWon(u.copy(phase = GoFishPhase.OVER))) 1 else 0)
    }
    fun gameOver(s: GoFishState) = s.phase == GoFishPhase.OVER
    fun leader(s: GoFishState) = (0 until s.players).maxBy { s.books[it].size }
    fun youWon(s: GoFishState) = (1 until s.players).all { s.books[it].size <= s.books[0].size }
    fun stars(s: GoFishState): Int { val gap = s.books[0].size - (1 until s.players).maxOf { s.books[it].size }; return when { gap >= 3 -> 3; gap >= 1 -> 2; else -> 1 } }
}

/** What a computer may use: its own cards, how many each holds, the ocean's size, the books, and every question asked aloud. */
class GoFishView(val seat: Int, val mine: List<Card>, val counts: List<Int>, val ocean: Int, val books: List<List<Int>>, val log: List<GoFishAsk>)

object GoFishBot {
    fun view(s: GoFishState, p: Int = s.turn) = GoFishView(p, s.hands[p], s.hands.map { it.size }, s.ocean.size, s.books, s.log)
    fun skill(level: Int) = if (level <= 1) .15f else ((level - 1f) / (level + 3f)).coerceIn(.2f, .95f)

    /** Who is known to hold each rank, from what was said aloud. A better player remembers further back. */
    fun memory(v: GoFishView, skill: Float): Map<Int, Int> {
        val reach = (2 + skill * 26).toInt(); val known = HashMap<Int, Int>()
        for (a in v.log.takeLast(reach)) {
            // Someone said no: what we thought they held is wrong.
            if (a.got == 0 && known[a.rank] == a.to) known.remove(a.rank)
            // Whoever asks holds the rank, and holds more of it if they were given some.
            known[a.rank] = a.by
            if (a.book != 0) known.remove(a.book)
        }
        return known.filter { (_, who) -> who != v.seat && v.counts[who] > 0 }
    }
    fun choose(v: GoFishView, skill: Float, luck: CardRandom): Pair<Int, Int> {
        val others = v.counts.indices.filter { it != v.seat && v.counts[it] > 0 }; val ranks = v.mine.groupBy { it.rank }
        if (luck.next(100) < ((1 - skill) * 30).toInt()) return others[luck.next(others.size)] to v.mine[luck.next(v.mine.size)].rank
        val known = memory(v, skill)
        ranks.keys.sortedByDescending { ranks[it]!!.size }.firstOrNull { it in known }?.let { return known[it]!! to it }
        val rank = ranks.maxBy { it.value.size * 10 + luck.next(10) }.key
        // Not the player who was just asked for it and said no.
        val no = v.log.takeLast(4).filter { it.rank == rank && it.got == 0 }.map { it.to }.toSet()
        val pick = others.filter { it !in no }.ifEmpty { others }
        return pick[luck.next(pick.size)] to rank
    }
    fun act(s: GoFishState, skill: Float, luck: CardRandom): GoFishState { val (to, rank) = choose(view(s), skill, luck); return GoFish.ask(s, to, rank) }
}
