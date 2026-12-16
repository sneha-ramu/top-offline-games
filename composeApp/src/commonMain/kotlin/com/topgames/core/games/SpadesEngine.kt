package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class SpadesPhase { SETUP, BID, PLAY, OVER }

/**
 * Spades for four: you (seat 0, south) and your partner (seat 2, north) against seats 1 (west) and 3 (east). Play goes 0, 1, 2, 3.
 * [bids] holds -1 until a seat has bid; 0 is nil. [seats] and [cards] list every card played this hand, four to a trick.
 */
@Serializable
data class SpadesState(
    val level: Int, val endless: Boolean = false, val luck: Long, val goal: Int = 500,
    val hands: List<List<Card>> = emptyList(), val bids: List<Int> = listOf(-1, -1, -1, -1), val won: List<Int> = listOf(0, 0, 0, 0),
    val seats: List<Int> = emptyList(), val cards: List<Card> = emptyList(), val turn: Int = 0, val dealer: Int = 3, val broken: Boolean = false,
    val phase: SpadesPhase = SpadesPhase.SETUP, val scores: List<Int> = listOf(0, 0), val bags: List<Int> = listOf(0, 0),
    val gained: List<Int> = listOf(0, 0), val lastBags: List<Int> = listOf(0, 0), val handNo: Int = 0,
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val step: Int = 0
)

object Spades {
    const val BAG_LIMIT = 10; const val BAG_COST = 100; const val NIL = 100
    fun team(seat: Int) = seat % 2
    fun goalFor(short: Boolean) = if (short) 250 else 500

    fun new(level: Int, endless: Boolean = false, luck: Long) = SpadesState(level, endless, luck, goal = if (level <= 2) 250 else 500)
    fun choose(s: SpadesState, short: Boolean) = if (s.phase != SpadesPhase.SETUP) s else s.copy(goal = goalFor(short))

    /** Deals a new hand; a game that is over starts again from nothing. */
    fun deal(s: SpadesState): SpadesState {
        val fresh = s.phase == SpadesPhase.SETUP || gameOver(s)
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits()); val dealer = (s.dealer + 1) % 4
        val hands = List(4) { p -> deck.subList(p * 13, p * 13 + 13).sortedWith(compareBy({ suitOrder(it.suit) }, { -ParlourTricks.high(it) })) }
        return s.copy(luck = r.state, hands = hands, bids = listOf(-1, -1, -1, -1), won = listOf(0, 0, 0, 0), seats = emptyList(), cards = emptyList(), dealer = dealer,
            turn = (dealer + 1) % 4, broken = false, phase = SpadesPhase.BID, scores = if (fresh) listOf(0, 0) else s.scores, bags = if (fresh) listOf(0, 0) else s.bags,
            gained = listOf(0, 0), lastBags = listOf(0, 0), handNo = if (fresh) 1 else s.handNo + 1, step = s.step + 1)
    }
    /** Spades first, then hearts, clubs, diamonds: black and red take turns in your hand. */
    fun suitOrder(suit: Int) = when (suit) { 0 -> 0; 1 -> 1; 2 -> 2; else -> 3 }

    fun bid(s: SpadesState, n: Int): SpadesState {
        if (s.phase != SpadesPhase.BID || n !in 0..13) return s
        val bids = s.bids.mapIndexed { i, b -> if (i == s.turn) n else b }; val done = bids.all { it >= 0 }
        return s.copy(bids = bids, turn = if (done) (s.dealer + 1) % 4 else (s.turn + 1) % 4, phase = if (done) SpadesPhase.PLAY else SpadesPhase.BID, step = s.step + 1)
    }

    /** The cards of the trick on the table, in play order (empty between tricks). */
    fun trick(s: SpadesState) = s.cards.takeLast(s.cards.size % 4)
    fun trickSeats(s: SpadesState) = s.seats.takeLast(s.cards.size % 4)
    /** The last finished trick, its seats, and who took it. */
    fun lastTrick(s: SpadesState): Triple<List<Card>, List<Int>, Int>? {
        if (s.cards.size < 4) return null; val n = s.cards.size - s.cards.size % 4; val cs = s.cards.subList(n - 4, n); val ss = s.seats.subList(n - 4, n)
        return Triple(cs, ss, ss[ParlourTricks.taker(cs, 0)])
    }

    fun legal(s: SpadesState, p: Int = s.turn): List<Card> {
        if (s.phase != SpadesPhase.PLAY || p != s.turn) return emptyList()
        val hand = s.hands[p]; val t = trick(s)
        if (t.isNotEmpty()) return ParlourTricks.follow(hand, t[0].suit)
        return if (s.broken) hand else hand.filter { it.suit != 0 }.ifEmpty { hand }
    }

    fun play(s: SpadesState, c: Card): SpadesState {
        if (c !in legal(s)) return s
        val p = s.turn; val cards = s.cards + c; val seats = s.seats + p; val broken = s.broken || c.suit == 0
        var t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - c else h }, cards = cards, seats = seats, broken = broken, turn = (p + 1) % 4, step = s.step + 1)
        if (cards.size % 4 == 0) {
            val last = cards.takeLast(4); val who = seats.takeLast(4)[ParlourTricks.taker(last, 0)]
            t = t.copy(won = t.won.mapIndexed { i, w -> if (i == who) w + 1 else w }, turn = who)
            if (cards.size == 52) t = score(t)
        }
        return t
    }

    /** What a hand earns a team: the bid made or set, nil bids, and bags. Returns points and new bags. */
    fun teamScore(bids: List<Int>, won: List<Int>, team: Int, bagsBefore: Int): Pair<Int, Int> {
        val a = team; val b = team + 2; var pts = 0; var bags = 0; var bid = 0; var took = 0
        for (p in listOf(a, b)) { if (bids[p] == 0) { pts += if (won[p] == 0) NIL else -NIL; bags += won[p] } else { bid += bids[p]; took += won[p] } }
        if (bid > 0) { if (took >= bid) { pts += bid * 10 + (took - bid); bags += took - bid } else pts -= bid * 10 } else bags += took
        var all = bagsBefore + bags; while (all >= BAG_LIMIT) { all -= BAG_LIMIT; pts -= BAG_COST }
        return pts to all
    }

    private fun score(s: SpadesState): SpadesState {
        val r = (0..1).map { teamScore(s.bids, s.won, it, s.bags[it]) }
        val scores = s.scores.mapIndexed { i, v -> v + r[i].first }
        val t = s.copy(phase = SpadesPhase.OVER, scores = scores, gained = r.map { it.first }, lastBags = r.mapIndexed { i, x -> x.second - s.bags[i] }, bags = r.map { it.second })
        return if (gameOver(t)) t.copy(games = t.games + 1, wonGames = t.wonGames + if (youWon(t)) 1 else 0) else t
    }

    /** A game ends when a team reaches the goal, or falls as far below nothing as half the goal. */
    fun gameOver(s: SpadesState) = s.phase == SpadesPhase.OVER && (s.scores.any { it >= s.goal } || s.scores.any { it <= -s.goal / 2 }) && s.scores[0] != s.scores[1]
    fun youWon(s: SpadesState) = s.scores[0] > s.scores[1]
    fun stars(s: SpadesState): Int { val gap = s.scores[0] - s.scores[1]; return if (gap >= s.goal / 3) 3 else if (gap >= s.goal / 8) 2 else 1 }
}

/** What a computer player may know: its own cards, the bids, what has been played and who has shown a void. */
class SpadesView(val seat: Int, val mine: List<Card>, val bids: List<Int>, val won: List<Int>, val played: List<Card>, val trick: List<Card>, val trickSeats: List<Int>, val voids: List<Set<Int>>, val broken: Boolean, val legal: List<Card>, val bags: Int, val scores: List<Int>, val goal: Int)

object SpadesBot {
    fun view(s: SpadesState, p: Int = s.turn) = SpadesView(p, s.hands[p], s.bids, s.won, s.cards, Spades.trick(s), Spades.trickSeats(s), ParlourTricks.voids(s.seats, s.cards), s.broken, Spades.legal(s, p), s.bags[Spades.team(p)], s.scores, s.goal)
    fun skill(level: Int) = if (level <= 1) .15f else ((level - 1f) / (level + 4f)).coerceIn(.2f, .96f)
    private val H = ParlourTricks::high

    /** Tricks a hand should take, counted the way a careful player does. */
    fun count(hand: List<Card>): Float {
        var t = 0f; val bySuit = hand.groupBy { it.suit }
        for ((suit, cs) in bySuit) {
            val n = cs.size; val hs = cs.map { H(it) }.toSet()
            if (suit == 0) { t += cs.count { H(it) >= 12 } * .9f; t += maxOf(0, n - 3) * .85f; if (n <= 3 && 11 in hs) t += .3f }
            else { if (14 in hs) t += if (n <= 5) .95f else .6f; if (13 in hs) t += if (n in 2..4) .75f else if (n == 1) .1f else .4f; if (12 in hs && n in 3..4) t += .3f }
        }
        val spades = bySuit[0]?.size ?: 0
        for (suit in 1..3) { val n = bySuit[suit]?.size ?: 0; if (spades >= 2) { if (n == 0) t += .9f else if (n == 1) t += .5f } }
        return t
    }
    fun nilGood(hand: List<Card>) = hand.none { it.suit == 0 && H(it) >= 11 } && hand.count { it.suit == 0 } <= 3 && hand.none { H(it) == 14 } && hand.count { H(it) >= 12 } <= 1 && hand.groupBy { it.suit }.values.all { cs -> cs.size >= 3 || cs.all { H(it) <= 9 } }

    fun bid(v: SpadesView, skill: Float, luck: CardRandom): Int {
        val c = count(v.mine); val partner = v.bids[(v.seat + 2) % 4]
        if (skill > .35f && nilGood(v.mine) && c < 1.6f && partner != 0) return 0
        var b = (c + (if (skill < .4f) (luck.next(3) - 1) * .8f else 0f)).let { kotlin.math.round(it).toInt() }
        // A good partner leaves room: when the table already bids most of the thirteen, trim.
        val others = v.bids.filter { it > 0 }.sum(); if (skill > .5f && others + b > 13) b = maxOf(1, 13 - others)
        return b.coerceIn(1, 13)
    }

    private fun lowest(cs: List<Card>) = cs.minWith(compareBy({ if (it.suit == 0) 1 else 0 }, { H(it) }))
    private fun highestUnder(cs: List<Card>, beat: Card?, trump: Boolean): Card? = cs.filter { beat == null || !(if (it.suit == beat.suit) H(it) > H(beat) else trump && it.suit == 0) }.maxByOrNull { H(it) }

    fun play(v: SpadesView, skill: Float, luck: CardRandom): Card {
        val legal = v.legal; if (legal.size == 1) return legal[0]
        if (luck.next(100) < ((1 - skill) * 22).toInt()) return legal[luck.next(legal.size)]
        val me = v.seat; val mate = (me + 2) % 4; val nil = v.bids[me] == 0; val mateNil = v.bids[mate] == 0
        val team = Spades.team(me); val need = (if (v.bids[me] > 0) v.bids[me] else 0) + (if (v.bids[mate] > 0) v.bids[mate] else 0); val have = (if (!nil) v.won[me] else 0) + (if (!mateNil) v.won[mate] else 0)
        val made = have >= need; val duck = made && skill > .55f && v.bags >= 5
        val t = v.trick; val played = v.played
        if (t.isEmpty()) {
            // Leading.
            if (nil) return legal.minBy { H(it) + if (it.suit == 0) 20 else 0 }
            val winners = legal.filter { c -> H(c) >= ParlourTricks.topLeft(c.suit, played, v.mine - c).let { if (it == 0) 0 else it } && (c.suit == 0 || (0..3).none { p -> p != me && p != mate && c.suit in v.voids[p] }) }
            if (!duck && winners.isNotEmpty() && skill > .3f) return winners.maxBy { H(it) + if (it.suit == 0) -5 else 0 }
            // Short suits make ruffs later; lead from the longest side suit, low.
            val side = legal.filter { it.suit != 0 }; val pool = side.ifEmpty { legal }
            if (mateNil && skill > .5f) return pool.maxBy { H(it) }
            val bySuit = pool.groupBy { it.suit }; val suit = bySuit.maxBy { it.value.size * 10 - it.value.maxOf { c -> H(c) } }.key
            return bySuit[suit]!!.minBy { H(it) }
        }
        val led = t[0].suit; val winAt = ParlourTricks.taker(t, 0); val best = t[winAt]; val bestSeat = v.trickSeats[winAt]
        val last = t.size == 3; val mateWins = bestSeat == mate
        fun beats(c: Card) = if (c.suit == best.suit) H(c) > H(best) else c.suit == 0
        val winning = legal.filter { beats(it) }
        if (nil) return highestUnder(legal, best, true) ?: legal.minBy { H(it) }
        // Make an opponent who bid nil take a trick: stay under them.
        if (skill > .6f && v.bids[bestSeat] == 0 && Spades.team(bestSeat) != team) { highestUnder(legal, best, true)?.let { return it } }
        if (mateNil && bestSeat == mate) { if (winning.isNotEmpty()) return winning.minBy { H(it) + if (it.suit == 0) 20 else 0 } }
        val mateSure = mateWins && (last || H(best) >= ParlourTricks.topLeft(best.suit, played, v.mine) && best.suit == led || best.suit == 0 && led != 0 && skill > .4f)
        if (mateSure || duck) return highestUnder(legal, best, true)?.takeIf { duck } ?: throwaway(legal, led)
        if (winning.isEmpty()) return throwaway(legal, led)
        if (last) return winning.minBy { H(it) + if (it.suit == 0 && led != 0) 20 else 0 }
        // Second or third to play: win with a card nobody can top, else ruff or play low.
        val sure = winning.filter { it.suit == led && H(it) >= ParlourTricks.topLeft(led, played + t, v.mine - it) }
        if (sure.isNotEmpty()) return sure.minBy { H(it) }
        if (led != 0 && winning.all { it.suit == 0 }) return if (!made || skill < .5f) winning.minBy { H(it) } else throwaway(legal, led)
        return if (t.size == 2 && skill > .4f) winning.maxBy { H(it) } else throwaway(legal, led)
    }
    /** The cheapest card: follow low, or throw the lowest card of the shortest side suit. */
    private fun throwaway(legal: List<Card>, led: Int): Card {
        if (legal.any { it.suit == led }) return legal.filter { it.suit == led }.minBy { H(it) }
        val side = legal.filter { it.suit != 0 }; if (side.isEmpty()) return legal.minBy { H(it) }
        val by = side.groupBy { it.suit }; return by.minBy { it.value.size * 20 + it.value.minOf { c -> H(c) } }.value.minBy { H(it) }
    }

    fun act(s: SpadesState, skill: Float, luck: CardRandom): SpadesState = when (s.phase) {
        SpadesPhase.BID -> Spades.bid(s, bid(view(s), skill, luck))
        SpadesPhase.PLAY -> Spades.play(s, play(view(s), skill, luck))
        else -> s
    }
}
