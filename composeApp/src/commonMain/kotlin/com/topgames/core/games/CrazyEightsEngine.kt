package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class EightsPhase { SETUP, PLAY, SUIT, OVER }

/**
 * Crazy Eights for two to four. You are player 0; the others follow in turn.
 * [suit] is the suit to match: the top card's, or the one called with an eight. [drew] counts cards drawn this turn.
 * [lacks] holds, for each player, suits they were seen to draw on: everybody at the table saw that.
 */
@Serializable
data class EightsState(
    val level: Int, val endless: Boolean = false, val luck: Long, val players: Int = 2, val goal: Int = 100,
    val hands: List<List<Card>> = emptyList(), val stock: List<Card> = emptyList(), val pile: List<Card> = emptyList(), val suit: Int = 0,
    val turn: Int = 0, val phase: EightsPhase = EightsPhase.SETUP, val drew: Int = 0, val passes: Int = 0, val lacks: List<List<Int>> = emptyList(),
    val scores: List<Int> = emptyList(), val gained: List<Int> = emptyList(), val winner: Int = -1, val dealer: Int = 0, val round: Int = 0,
    val roundsWon: Int = 0, val hints: Int = 0, val step: Int = 0, val shuffles: Int = 0
)

object Eights {
    fun points(c: Card) = when { c.rank == 8 -> 50; c.rank >= 11 -> 10; c.rank == 1 -> 1; else -> c.rank }
    /** How often the pile may become the stock again in one round. */
    const val SHUFFLES = 3
    fun handSize(players: Int) = if (players == 2) 7 else 5
    fun seats(level: Int) = if (level <= 1) 2 else if (level <= 4) 3 else 4

    fun new(level: Int, endless: Boolean = false, luck: Long) = EightsState(level, endless, luck, players = seats(level))
    fun seat(s: EightsState, players: Int) = if (s.phase != EightsPhase.SETUP) s else s.copy(players = players.coerceIn(2, 4))

    /** Deals a round; a finished match starts again. */
    fun deal(s: EightsState): EightsState {
        val n = s.players; val fresh = s.phase == EightsPhase.SETUP || matchOver(s) || s.scores.size != n
        val r = CardRandom(s.luck); var deck = Cards.shuffled(Cards.deck(), r.bits()); val k = handSize(n)
        val hands = List(n) { p -> sortHand(deck.subList(p * k, p * k + k)) }; deck = deck.drop(n * k)
        // An eight is never the first card: it goes back into the middle of the stock.
        val start = deck.indexOfFirst { it.rank != 8 }; val top = deck[start]; val stock = deck.take(start) + deck.drop(start + 1)
        val dealer = if (fresh) n - 1 else (s.dealer + 1) % n
        return s.copy(luck = r.state, hands = hands, stock = stock, pile = listOf(top), suit = top.suit, turn = (dealer + 1) % n, phase = EightsPhase.PLAY, drew = 0, passes = 0, shuffles = 0,
            lacks = List(n) { emptyList() }, scores = if (fresh) List(n) { 0 } else s.scores, gained = List(n) { 0 }, winner = -1, dealer = dealer, round = if (fresh) 1 else s.round + 1, step = s.step + 1)
    }
    fun sortHand(h: List<Card>) = h.sortedWith(compareBy({ if (it.rank == 8) 9 else listOf(0, 1, 2, 3)[it.suit] }, { if (it.rank == 1) 1 else it.rank }))

    fun top(s: EightsState) = s.pile.last()
    fun fits(s: EightsState, c: Card) = c.rank == 8 || c.suit == s.suit || c.rank == top(s).rank && top(s).rank != 8
    fun playable(s: EightsState, p: Int = s.turn) = if (s.phase != EightsPhase.PLAY || p != s.turn) emptyList() else s.hands[p].filter { fits(s, it) }
    /** You draw only when nothing fits; with nothing left to draw, you pass. */
    fun mayDraw(s: EightsState) = s.phase == EightsPhase.PLAY && playable(s).isEmpty() && (s.stock.isNotEmpty() || s.pile.size > 1)
    fun mustPass(s: EightsState) = s.phase == EightsPhase.PLAY && playable(s).isEmpty() && s.stock.isEmpty() && s.pile.size <= 1

    fun draw(s: EightsState): EightsState {
        if (!mayDraw(s)) return s
        var t = s
        if (t.stock.isEmpty()) {
            // Eights can chase each other round the table for ever; after the stock has been rebuilt three times the round is blocked and the lowest hand wins.
            if (t.shuffles >= SHUFFLES) return end(t, (0 until t.players).minBy { p -> t.hands[p].sumOf { points(it) } })
            val r = CardRandom(t.luck); t = t.copy(stock = Cards.shuffled(t.pile.dropLast(1), r.bits()), pile = t.pile.takeLast(1), luck = r.state, shuffles = t.shuffles + 1)
        }
        val p = t.turn; val c = t.stock.last()
        val lacks = if (t.drew == 0) t.lacks.mapIndexed { i, l -> if (i == p && t.suit !in l) l + t.suit else l } else t.lacks
        return t.copy(hands = t.hands.mapIndexed { i, h -> if (i == p) sortHand(h + c) else h }, stock = t.stock.dropLast(1), drew = t.drew + 1, lacks = lacks, step = t.step + 1)
    }
    fun pass(s: EightsState): EightsState {
        if (!mustPass(s)) return s
        val t = s.copy(turn = (s.turn + 1) % s.players, drew = 0, passes = s.passes + 1, step = s.step + 1)
        return if (t.passes >= s.players) end(t, (0 until s.players).minBy { p -> s.hands[p].sumOf { points(it) } }) else t
    }

    /** Plays [c]; an eight waits for its suit ([EightsPhase.SUIT]) unless it was the last card. */
    fun play(s: EightsState, c: Card): EightsState {
        if (s.phase != EightsPhase.PLAY || c !in s.hands[s.turn] || !fits(s, c)) return s
        val p = s.turn; val hand = s.hands[p] - c
        val t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) hand else h }, pile = s.pile + c, suit = c.suit, drew = 0, passes = 0,
            lacks = if (c.rank == 8) s.lacks else s.lacks.mapIndexed { i, l -> if (i == p) l - c.suit else l }, step = s.step + 1)
        if (hand.isEmpty()) return end(t, p)
        return if (c.rank == 8) t.copy(phase = EightsPhase.SUIT) else t.copy(turn = (p + 1) % s.players)
    }
    fun call(s: EightsState, suit: Int): EightsState {
        if (s.phase != EightsPhase.SUIT || suit !in 0..3) return s
        return s.copy(suit = suit, phase = EightsPhase.PLAY, turn = (s.turn + 1) % s.players, step = s.step + 1)
    }

    private fun end(s: EightsState, winner: Int): EightsState {
        val pts = (0 until s.players).sumOf { p -> if (p == winner) 0 else s.hands[p].sumOf { points(it) } }
        val gained = List(s.players) { if (it == winner) pts else 0 }
        return s.copy(phase = EightsPhase.OVER, winner = winner, gained = gained, scores = s.scores.mapIndexed { i, v -> v + gained[i] }, roundsWon = s.roundsWon + if (winner == 0) 1 else 0, step = s.step + 1)
    }
    fun matchOver(s: EightsState) = !s.endless && s.phase == EightsPhase.OVER && s.scores.any { it >= s.goal }
    fun youWon(s: EightsState) = s.scores[0] >= s.scores.max()
    fun stars(s: EightsState): Int { val gap = s.scores[0] - s.scores.drop(1).max(); return if (gap >= 80) 3 else if (gap >= 30) 2 else 1 }
}

/** What a computer player may know: its own cards, the pile, the suit to match, how many cards each holds, and suits seen drawn on. */
class EightsView(val seat: Int, val mine: List<Card>, val top: Card, val suit: Int, val counts: List<Int>, val lacks: List<List<Int>>, val played: List<Card>)

object EightsBot {
    fun view(s: EightsState, p: Int = s.turn) = EightsView(p, s.hands[p], Eights.top(s), s.suit, s.hands.map { it.size }, s.lacks, s.pile)
    fun skill(level: Int) = if (level <= 1) .15f else ((level - 1f) / (level + 4f)).coerceIn(.2f, .96f)

    private fun fits(v: EightsView, c: Card) = c.rank == 8 || c.suit == v.suit || c.rank == v.top.rank && v.top.rank != 8

    fun choose(v: EightsView, skill: Float, luck: CardRandom): Card? {
        val ok = v.mine.filter { fits(v, it) }; if (ok.isEmpty()) return null
        if (skill < .3f && luck.next(100) < 50) return ok[luck.next(ok.size)]
        val next = (v.seat + 1) % v.counts.size; val danger = v.counts.any { it <= 2 }
        val plain = ok.filter { it.rank != 8 }
        if (plain.isEmpty()) return ok.first()
        return plain.maxBy { c ->
            var score = v.mine.count { it.suit == c.suit && it != c } * 10 + Eights.points(c) * (if (skill > .5f) 2 else 0)
            if (skill > .5f && c.suit in v.lacks[next]) score += 25
            // Changing suit by rank helps when we hold more of the new suit.
            if (c.suit != v.suit) score += (v.mine.count { it.suit == c.suit } - v.mine.count { it.suit == v.suit }) * 6
            if (danger && skill > .6f) score += Eights.points(c)
            score + luck.next(1 + ((1 - skill) * 30).toInt())
        }
    }

    /** The suit to call: the one held most, and one the next player was seen to lack. */
    fun callSuit(v: EightsView, skill: Float, luck: CardRandom): Int {
        val next = (v.seat + 1) % v.counts.size
        return (0..3).maxBy { s -> v.mine.count { it.suit == s && it.rank != 8 } * 10 + (if (skill > .5f && s in v.lacks[next]) 8 else 0) + luck.next(if (skill < .3f) 30 else 3) }
    }

    fun act(s: EightsState, skill: Float, luck: CardRandom): EightsState = when (s.phase) {
        EightsPhase.SUIT -> Eights.call(s, callSuit(view(s), skill, luck))
        EightsPhase.PLAY -> { val c = choose(view(s), skill, luck); when { c != null -> Eights.play(s, c); Eights.mayDraw(s) -> Eights.draw(s); else -> Eights.pass(s) } }
        else -> s
    }
}
