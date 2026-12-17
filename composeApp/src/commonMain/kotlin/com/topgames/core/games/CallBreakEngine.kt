package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class CallBreakPhase { SETUP, BID, PLAY, OVER }

/**
 * Call Break for four, each for themselves. Seat 0 is you (at the foot); play goes 0, 1, 2, 3 round the table. Spades are always trumps.
 * [bids] holds 0 until a seat has called. [seats] and [cards] list every card played this round, four to a trick.
 * Scores are kept in tenths: a call of 3 made with 5 tricks scores 32 (3.2).
 * With [friends], seats 0 until [people] are people passing the phone; the rest are computers.
 */
@Serializable
data class CallBreakState(
    val level: Int, val endless: Boolean = false, val friends: Boolean = false, val people: Int = 1, val luck: Long, val rounds: Int = 5,
    val hands: List<List<Card>> = emptyList(), val bids: List<Int> = listOf(0, 0, 0, 0), val won: List<Int> = listOf(0, 0, 0, 0),
    val seats: List<Int> = emptyList(), val cards: List<Card> = emptyList(), val turn: Int = 0, val dealer: Int = 3,
    val phase: CallBreakPhase = CallBreakPhase.SETUP, val round: Int = 0, val totals: List<Int> = listOf(0, 0, 0, 0), val history: List<List<Int>> = emptyList(),
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val showMoves: Boolean = false, val step: Int = 0
)

object CallBreak {
    const val MAX_CALL = 8; const val TRUMP = 0

    fun new(level: Int, endless: Boolean = false, luck: Long, friends: Boolean = false, people: Int = 1) = CallBreakState(level, endless, friends, if (friends) people.coerceIn(2, 4) else 1, luck)
    fun human(s: CallBreakState, p: Int) = p == 0 || s.friends && p < s.people

    /** Deals a new round; a finished game starts again from nothing. */
    fun deal(s: CallBreakState): CallBreakState {
        val fresh = s.phase == CallBreakPhase.SETUP || gameOver(s)
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits()); val dealer = (s.dealer + 1) % 4
        val hands = List(4) { p -> sortHand(deck.subList(p * 13, p * 13 + 13)) }
        return s.copy(luck = r.state, hands = hands, bids = listOf(0, 0, 0, 0), won = listOf(0, 0, 0, 0), seats = emptyList(), cards = emptyList(), dealer = dealer,
            turn = (dealer + 1) % 4, phase = CallBreakPhase.BID, round = if (fresh) 1 else s.round + 1, totals = if (fresh) listOf(0, 0, 0, 0) else s.totals,
            history = if (fresh) emptyList() else s.history, step = s.step + 1)
    }
    /** Spades first, then hearts, clubs and diamonds, so black and red take turns; high cards to the left. */
    fun sortHand(h: List<Card>) = h.sortedWith(compareBy({ it.suit }, { -ParlourTricks.high(it) }))

    fun call(s: CallBreakState, n: Int): CallBreakState {
        if (s.phase != CallBreakPhase.BID || n !in 1..MAX_CALL) return s
        val bids = s.bids.mapIndexed { i, b -> if (i == s.turn) n else b }; val done = bids.all { it > 0 }
        return s.copy(bids = bids, turn = if (done) (s.dealer + 1) % 4 else (s.turn + 1) % 4, phase = if (done) CallBreakPhase.PLAY else CallBreakPhase.BID, step = s.step + 1)
    }

    fun trick(s: CallBreakState) = s.cards.takeLast(s.cards.size % 4)
    fun trickSeats(s: CallBreakState) = s.seats.takeLast(s.cards.size % 4)
    fun lastTrick(s: CallBreakState): Triple<List<Card>, List<Int>, Int>? {
        if (s.cards.size < 4) return null; val n = s.cards.size - s.cards.size % 4; val cs = s.cards.subList(n - 4, n); val ss = s.seats.subList(n - 4, n)
        return Triple(cs, ss, ss[ParlourTricks.taker(cs, TRUMP)])
    }

    /**
     * The real rules: follow suit, and when following, beat the best card of that suit if you can (unless a spade has already taken over).
     * With none of the suit, you must play a spade, and beat a spade already played if you can; if you cannot beat it, any card will do.
     */
    fun allowed(hand: List<Card>, trick: List<Card>): List<Card> {
        if (trick.isEmpty()) return hand
        val led = trick[0].suit; val best = trick[ParlourTricks.taker(trick, TRUMP)]; val H = ParlourTricks::high
        val same = hand.filter { it.suit == led }
        if (same.isNotEmpty()) { if (best.suit != led) return same; return same.filter { H(it) > H(best) }.ifEmpty { same } }
        val spades = hand.filter { it.suit == TRUMP }
        if (spades.isEmpty()) return hand
        if (best.suit != TRUMP) return spades
        return spades.filter { H(it) > H(best) }.ifEmpty { hand }
    }
    fun legal(s: CallBreakState, p: Int = s.turn): List<Card> = if (s.phase != CallBreakPhase.PLAY || p != s.turn) emptyList() else allowed(s.hands[p], trick(s))
    /** Why a card may not be played now, in a few plain words; null when it may. */
    fun why(s: CallBreakState, c: Card): String? {
        if (c in legal(s)) return null
        val t = trick(s); if (t.isEmpty()) return null
        val led = t[0].suit; val hand = s.hands[s.turn]; val best = t[ParlourTricks.taker(t, TRUMP)]
        return when {
            hand.any { it.suit == led } && c.suit != led -> "Follow ${Cards.SuitWords[led]}"
            hand.any { it.suit == led } -> "Play higher if you can"
            c.suit != TRUMP -> "Trump with a spade"
            best.suit == TRUMP -> "Play a higher spade"
            else -> "Trump with a spade"
        }
    }

    fun play(s: CallBreakState, c: Card): CallBreakState {
        if (c !in legal(s)) return s
        val p = s.turn; val cards = s.cards + c; val seats = s.seats + p
        var t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - c else h }, cards = cards, seats = seats, turn = (p + 1) % 4, step = s.step + 1)
        if (cards.size % 4 == 0) {
            val last = cards.takeLast(4); val who = seats.takeLast(4)[ParlourTricks.taker(last, TRUMP)]
            t = t.copy(won = t.won.mapIndexed { i, w -> if (i == who) w + 1 else w }, turn = who)
            if (cards.size == 52) t = score(t)
        }
        return t
    }

    /** Tenths for one seat: the call made scores the call and a tenth for each extra trick; a call missed loses the call. */
    fun points(bid: Int, won: Int) = if (won >= bid) bid * 10 + (won - bid) else -bid * 10

    private fun score(s: CallBreakState): CallBreakState {
        val got = (0..3).map { points(s.bids[it], s.won[it]) }
        val t = s.copy(phase = CallBreakPhase.OVER, totals = s.totals.mapIndexed { i, v -> v + got[i] }, history = s.history + listOf(got))
        return if (gameOver(t)) t.copy(games = t.games + 1, wonGames = t.wonGames + if (youWon(t)) 1 else 0) else t
    }

    fun gameOver(s: CallBreakState) = s.phase == CallBreakPhase.OVER && s.round >= s.rounds
    /** The seats in order of their totals, best first. */
    fun ranking(s: CallBreakState) = (0..3).sortedByDescending { s.totals[it] }
    fun leader(s: CallBreakState) = ranking(s).first()
    /** You win when nobody has more than you. */
    fun youWon(s: CallBreakState) = s.totals.withIndex().none { (i, v) -> i != 0 && v > s.totals[0] }
    fun stars(s: CallBreakState): Int { val gap = s.totals[0] - (1..3).maxOf { s.totals[it] }; return if (gap >= 60) 3 else if (gap >= 20) 2 else 1 }
}

/** What a computer player may know: its own cards, the calls, the tricks taken, what has been played and who has shown a void. */
class CallBreakView(val seat: Int, val mine: List<Card>, val bids: List<Int>, val won: List<Int>, val played: List<Card>, val trick: List<Card>, val trickSeats: List<Int>, val voids: List<Set<Int>>, val legal: List<Card>)

object CallBreakBot {
    fun view(s: CallBreakState, p: Int = s.turn) = CallBreakView(p, s.hands[p], s.bids, s.won, s.cards, CallBreak.trick(s), CallBreak.trickSeats(s), ParlourTricks.voids(s.seats, s.cards), CallBreak.legal(s, p))
    /** Level 1 is a beginner; the computers grow steadily sharper and never quite perfect. */
    fun skill(level: Int) = if (level <= 1) .12f else ((level - 1f) / (level + 3f)).coerceIn(.2f, .95f)
    private val H = ParlourTricks::high

    /** Tricks a hand should take, counted the way a careful player does. */
    fun count(hand: List<Card>): Float {
        var t = 0f; val bySuit = hand.groupBy { it.suit }; val spades = bySuit[0]?.size ?: 0
        for ((suit, cs) in bySuit) {
            val n = cs.size; val hs = cs.map { H(it) }.toSet()
            if (suit == 0) { if (14 in hs) t += 1f; if (13 in hs) t += if (n >= 2) .9f else .5f; if (12 in hs) t += if (n >= 3) .75f else .3f; if (11 in hs && n >= 4) t += .4f; t += maxOf(0, n - 4) * .9f }
            else { if (14 in hs) t += if (n <= 4) .95f else if (n <= 6) .7f else .4f; if (13 in hs) t += if (n in 2..4) .7f else if (n == 1) .1f else .35f; if (12 in hs && n == 3) t += .25f }
        }
        for (suit in 1..3) { val n = bySuit[suit]?.size ?: 0; if (spades >= 2) { if (n == 0) t += .8f else if (n == 1) t += .4f } }
        return t
    }

    fun call(v: CallBreakView, skill: Float, luck: CardRandom): Int {
        val c = count(v.mine)
        // Beginners are hopeful and often call a trick or two too many; careful players call close to what the hand is worth, since the count leans cautious.
        val noise = (luck.next(5) - 1) * (1f - skill) * .8f
        val shade = .3f * skill
        return kotlin.math.round(c + noise + shade).toInt().coerceIn(1, CallBreak.MAX_CALL)
    }

    fun play(v: CallBreakView, skill: Float, luck: CardRandom): Card {
        val legal = v.legal; if (legal.size == 1) return legal[0]
        if (luck.next(100) < ((1 - skill) * 40).toInt()) return legal[luck.next(legal.size)]
        val me = v.seat; val need = v.bids[me] - v.won[me]; val t = v.trick; val played = v.played
        val others = (0..3).filter { it != me }
        if (t.isEmpty()) {
            // A card nobody can top, in a suit nobody can trump: lead it.
            val sure = legal.filter { c -> H(c) >= ParlourTricks.topLeft(c.suit, played, v.mine - c) && (c.suit == 0 || others.none { p -> c.suit in v.voids[p] && 0 !in v.voids[p] }) }
            if (sure.isNotEmpty() && (need > 0 || skill > .6f)) return sure.maxBy { H(it) + if (it.suit == 0) -6 else 0 }
            // Pull trumps when holding most of them.
            val spades = legal.filter { it.suit == 0 }; val spadesOut = 13 - played.count { it.suit == 0 } - v.mine.count { it.suit == 0 }
            if (skill > .55f && spades.size >= 4 && spadesOut in 1..spades.size) return spades.maxBy { H(it) }
            // Empty a short suit to trump later, or lead low from the longest side suit.
            val side = legal.filter { it.suit != 0 }; val pool = side.ifEmpty { legal }; val bySuit = pool.groupBy { it.suit }
            if (skill > .5f && spades.isNotEmpty()) bySuit.values.firstOrNull { it.size == 1 && H(it[0]) < 12 }?.let { return it[0] }
            val suit = bySuit.maxBy { it.value.size * 10 - it.value.maxOf { c -> H(c) } }.key
            return bySuit[suit]!!.minBy { H(it) }
        }
        val led = t[0].suit; val winAt = ParlourTricks.taker(t, 0); val best = t[winAt]; val last = t.size == 3
        fun beats(c: Card) = if (c.suit == best.suit) H(c) > H(best) else c.suit == 0
        val winning = legal.filter { beats(it) }
        if (winning.isEmpty()) return throwaway(legal, led)
        // Wanting no more tricks and the call made: a strong player still takes tricks from the others, but cheaply.
        if (last) return winning.minBy { H(it) + if (it.suit == 0 && led != 0) 20 else 0 }
        val behind = (t.size + 1 until 4).map { (v.trickSeats[0] + it) % 4 }
        val safe = winning.filter { c ->
            if (c.suit == led) H(c) >= ParlourTricks.topLeft(led, played + t, v.mine - c) && (led == 0 || behind.none { p -> led in v.voids[p] && 0 !in v.voids[p] })
            else H(c) >= ParlourTricks.topLeft(0, played + t, v.mine - c)
        }
        if (safe.isNotEmpty()) return safe.minBy { H(it) }
        // Trumping a side suit: low spade, unless a careful player saves trumps once the call is made.
        if (led != 0 && winning.all { it.suit == 0 }) return if (need > 0 || skill < .5f) winning.minBy { H(it) } else if (legal.any { it.suit != 0 }) throwaway(legal, led) else winning.minBy { H(it) }
        // Forced to go higher anyway: play the cheapest card that does it, or the best if a skilled player smells a win.
        return if (skill > .5f && need > 0) winning.maxBy { H(it) } else winning.minBy { H(it) }
    }
    /** The cheapest card: follow low, or throw the lowest card of the shortest side suit, keeping spades. */
    private fun throwaway(legal: List<Card>, led: Int): Card {
        if (legal.any { it.suit == led }) return legal.filter { it.suit == led }.minBy { H(it) }
        val side = legal.filter { it.suit != 0 }; if (side.isEmpty()) return legal.minBy { H(it) }
        val by = side.groupBy { it.suit }; return by.minBy { it.value.size * 20 + it.value.minOf { c -> H(c) } }.value.minBy { H(it) }
    }

    fun act(s: CallBreakState, skill: Float, luck: CardRandom): CallBreakState = when (s.phase) {
        CallBreakPhase.BID -> CallBreak.call(s, call(view(s), skill, luck))
        CallBreakPhase.PLAY -> CallBreak.play(s, play(view(s), skill, luck))
        else -> s
    }
}
