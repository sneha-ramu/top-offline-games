package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class VideoPokerPhase { BET, HOLD, PAID, DOUBLE, DOUBLED }

/**
 * Video poker on one machine: Jacks or Better, or Deuces Wild when [wild]. A fresh pack is shuffled for every hand from [seed] and [hands],
 * so a saved hand draws the same cards. [bet] is [coins] times [coin] chips. [win] is what the last hand or double paid, stake included.
 */
@Serializable
data class VideoPokerState(
    val level: Int, val endless: Boolean = false, val seed: Long, val wild: Boolean = false, val chips: Int = VideoPoker.START, val coins: Int = 5, val coin: Int = 5,
    val phase: VideoPokerPhase = VideoPokerPhase.BET, val hand: List<Card> = emptyList(), val held: Int = 0, val kind: Int = 0, val win: Int = 0, val stake: Int = 0,
    val dealer: Card? = null, val picks: List<Card> = emptyList(), val picked: Int = -1, val doubles: Int = 0,
    val hands: Int = 0, val wins: Int = 0, val loans: Int = 0, val hints: Int = 0, val best: Int = VideoPoker.START, val history: List<Int> = emptyList()
) { val bet get() = coins * coin }

object VideoPoker {
    const val START = 500; const val LOAN = 500
    val Coins = listOf(5, 25, 100)

    /** What each hand pays per coin; the royal flush pays 800 per coin when five coins are in. */
    val JacksPays = listOf(0, 1, 2, 3, 4, 6, 9, 25, 50, 250)
    val JacksWords = listOf("", "Jacks or better", "Two pair", "Three of a kind", "Straight", "Flush", "Full house", "Four of a kind", "Straight flush", "Royal flush")
    val WildPays = listOf(0, 1, 2, 2, 3, 5, 9, 15, 25, 200, 250)
    val WildWords = listOf("", "Three of a kind", "Straight", "Flush", "Full house", "Four of a kind", "Straight flush", "Five of a kind", "Wild royal flush", "Four twos", "Royal flush")
    fun pays(wild: Boolean) = if (wild) WildPays else JacksPays
    fun words(wild: Boolean) = if (wild) WildWords else JacksWords
    /** Chips for a hand of [kind] at [coins] coins of one chip. */
    fun pay(wild: Boolean, kind: Int, coins: Int): Int { val p = pays(wild); return if (kind == p.lastIndex && coins == 5) 4000 else p[kind] * coins }

    /** Chips to reach. Starts gently and never ends. */
    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean = false, seed: Long) = VideoPokerState(level, endless, seed)

    private fun pack(s: VideoPokerState, extra: Int = 0) = Cards.shuffled(Cards.deck(), s.seed * 31 + s.hands * 7919L + extra * 104729L)

    // ---------- the hand, as fast numbers ----------
    private fun r(id: Int) = id % 13 + 1
    private fun su(id: Int) = id % 52 / 13

    /** Which line of the pay table five cards make; 0 is nothing. [count] is scratch room of 15. */
    fun kindOf(wild: Boolean, a: Int, b: Int, c: Int, d: Int, e: Int, count: IntArray = IntArray(15)): Int {
        count.fill(0)
        var twos = 0; var suit = -1; var flush = true; var hi = 0
        for (k in 0..4) {
            val id = when (k) { 0 -> a; 1 -> b; 2 -> c; 3 -> d; else -> e }
            val rank = r(id); val h = if (rank == 1) 14 else rank
            if (wild && rank == 2) { twos++; continue }
            count[h]++; hi = hi or (1 shl h)
            val s = su(id); if (suit < 0) suit = s else if (s != suit) flush = false
        }
        var most = 0; var pairs = 0; var distinct = 0; var highPair = false
        for (h in 2..14) { val n = count[h]; if (n > 0) distinct++; if (n > most) most = n; if (n == 2) { pairs++; if (h >= 11) highPair = true } }
        val natural = 5 - twos
        // Do the natural cards fit inside five ranks in a row? The ace may stand below the two as well.
        var straight = false
        if (distinct == natural) { val lo = if (hi and (1 shl 14) != 0) hi xor (1 shl 14) or 2 else hi; for (low in 1..10) { val outside = (31 shl low).inv(); if (hi and outside == 0 || lo and outside == 0) { straight = true; break } } }
        val royalRanks = hi and (31 shl 10).inv() == 0
        if (!wild) return when {
            straight && flush && royalRanks -> 9; straight && flush -> 8; most == 4 -> 7; most == 3 && pairs == 1 -> 6; flush -> 5; straight -> 4; most == 3 -> 3; pairs == 2 -> 2; highPair -> 1; else -> 0
        }
        return when {
            twos == 0 && flush && straight && royalRanks -> 10
            twos == 4 -> 9
            flush && distinct == natural && royalRanks -> 8
            most + twos >= 5 -> 7
            flush && straight -> 6
            most + twos >= 4 -> 5
            (twos == 0 && most == 3 && pairs == 1) || (twos == 1 && pairs == 2) -> 4
            flush -> 3
            straight -> 2
            most + twos >= 3 -> 1
            else -> 0
        }
    }
    fun kindOf(wild: Boolean, cards: List<Card>) = kindOf(wild, cards[0].id, cards[1].id, cards[2].id, cards[3].id, cards[4].id)

    // ---------- playing ----------
    fun canDeal(s: VideoPokerState) = s.phase == VideoPokerPhase.BET || s.phase == VideoPokerPhase.PAID || s.phase == VideoPokerPhase.DOUBLED
    /** One more coin, back to one after five. */
    fun more(s: VideoPokerState) = if (!canDeal(s)) s else s.copy(coins = if (s.coins >= 5) 1 else s.coins + 1).let { fit(it) }
    fun coins(s: VideoPokerState, n: Int) = if (!canDeal(s)) s else s.copy(coins = n.coerceIn(1, 5))
    fun coin(s: VideoPokerState, value: Int) = if (!canDeal(s) || value !in Coins) s else s.copy(coin = value)
    fun wild(s: VideoPokerState, on: Boolean) = if (!canDeal(s)) s else s.copy(wild = on, phase = VideoPokerPhase.BET, hand = emptyList(), held = 0, kind = 0, win = 0)
    /** Lowers the bet until the chips cover it; lends chips when there are not enough for the smallest bet. */
    private fun fit(s0: VideoPokerState): VideoPokerState {
        var s = s0; if (s.chips < Coins[0]) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1)
        while (s.bet > s.chips) s = if (s.coins > 1) s.copy(coins = s.coins - 1) else s.copy(coin = Coins[(Coins.indexOf(s.coin) - 1).coerceAtLeast(0)], coins = 5)
        return s
    }
    fun deal(s0: VideoPokerState): VideoPokerState {
        if (!canDeal(s0)) return s0
        val s = fit(s0); val hand = pack(s).take(5)
        return s.copy(chips = s.chips - s.bet, stake = s.bet, hand = hand, held = 0, phase = VideoPokerPhase.HOLD, kind = kindOf(s.wild, hand), win = 0, dealer = null, picks = emptyList(), picked = -1, doubles = 0, hands = s.hands + 1)
    }
    fun hold(s: VideoPokerState, i: Int) = if (s.phase != VideoPokerPhase.HOLD || i !in 0..4) s else s.copy(held = s.held xor (1 shl i))
    fun holdOnly(s: VideoPokerState, mask: Int) = if (s.phase != VideoPokerPhase.HOLD) s else s.copy(held = mask and 31)
    fun draw(s: VideoPokerState): VideoPokerState {
        if (s.phase != VideoPokerPhase.HOLD) return s
        val pack = pack(s.copy(hands = s.hands - 1)); var next = 5
        val hand = s.hand.mapIndexed { i, c -> if (s.held and (1 shl i) != 0) c else pack[next++] }
        val kind = kindOf(s.wild, hand); val win = pay(s.wild, kind, s.coins) * s.coin; val chips = s.chips + win
        return s.copy(hand = hand, kind = kind, win = win, chips = chips, phase = VideoPokerPhase.PAID, wins = s.wins + if (win > 0) 1 else 0, best = maxOf(s.best, chips), history = (listOf(kind) + s.history).take(30))
    }

    /** Double or nothing: a card lies open, choose one of four closed cards; higher doubles, the same rank gives the stake back. */
    fun canDouble(s: VideoPokerState) = (s.phase == VideoPokerPhase.PAID || s.phase == VideoPokerPhase.DOUBLED) && s.win > 0 && s.doubles < 5 && !reached(s)
    fun double(s: VideoPokerState): VideoPokerState {
        if (!canDouble(s)) return s
        val p = pack(s, 1 + s.doubles); return s.copy(chips = s.chips - s.win, stake = s.win, dealer = p[0], picks = p.subList(1, 5), picked = -1, phase = VideoPokerPhase.DOUBLE)
    }
    fun pick(s: VideoPokerState, i: Int): VideoPokerState {
        if (s.phase != VideoPokerPhase.DOUBLE || i !in 0..3) return s
        val mine = PokerHands.high(s.picks[i]); val theirs = PokerHands.high(s.dealer!!)
        val win = if (mine > theirs) s.stake * 2 else if (mine == theirs) s.stake else 0; val chips = s.chips + win
        return s.copy(picked = i, win = win, chips = chips, phase = VideoPokerPhase.DOUBLED, doubles = s.doubles + 1, best = maxOf(s.best, chips))
    }
    /** Keeps what was won and lays the bet out again. */
    fun collect(s: VideoPokerState) = if (s.phase == VideoPokerPhase.PAID || s.phase == VideoPokerPhase.DOUBLED) fit(s.copy(phase = VideoPokerPhase.BET, win = 0, dealer = null, picks = emptyList(), picked = -1)) else s

    fun reached(s: VideoPokerState) = !s.endless && s.phase != VideoPokerPhase.HOLD && s.phase != VideoPokerPhase.DOUBLE && s.chips >= goal(s.level)
    fun stars(s: VideoPokerState) = if (s.loans == 0) 3 else if (s.loans == 1) 2 else 1

    // ---------- the best hold, by expected value ----------

    /** For each of the 32 ways to hold cards, what the hand pays on average in coins; the royal counts 800 when [coins] is five. */
    fun values(wild: Boolean, hand: List<Card>, coins: Int = 5): DoubleArray {
        val pays = IntArray(pays(wild).size) { pay(wild, it, coins) }
        val inHand = hand.map { it.face }.toSet(); val rest = (0 until 52).filter { it !in inHand }.toIntArray(); val n = rest.size
        val count = IntArray(15); val out = DoubleArray(32); val c = IntArray(5); val ids = hand.map { it.face }
        for (mask in 0 until 32) {
            val keep = IntArray(5); var kept = 0
            for (i in 0..4) if (mask and (1 shl i) != 0) keep[kept++] = ids[i]
            val k = 5 - kept; for (i in 0 until kept) c[i] = keep[i]
            var total = 0L; var ways = 0L
            fun add() { total += pays[kindOf(wild, c[0], c[1], c[2], c[3], c[4], count)]; ways++ }
            when (k) {
                0 -> add()
                1 -> for (a in 0 until n) { c[4] = rest[a]; add() }
                2 -> for (a in 0 until n) { c[3] = rest[a]; for (b in a + 1 until n) { c[4] = rest[b]; add() } }
                3 -> for (a in 0 until n) { c[2] = rest[a]; for (b in a + 1 until n) { c[3] = rest[b]; for (d in b + 1 until n) { c[4] = rest[d]; add() } } }
                4 -> for (a in 0 until n) { c[1] = rest[a]; for (b in a + 1 until n) { c[2] = rest[b]; for (d in b + 1 until n) { c[3] = rest[d]; for (e in d + 1 until n) { c[4] = rest[e]; add() } } } }
                else -> for (a in 0 until n) { c[0] = rest[a]; for (b in a + 1 until n) { c[1] = rest[b]; for (d in b + 1 until n) { c[2] = rest[d]; for (e in d + 1 until n) { c[3] = rest[e]; for (f in e + 1 until n) { c[4] = rest[f]; add() } } } } }
            }
            out[mask] = total.toDouble() / ways / coins
        }
        return out
    }
    /** The cards to hold for the most on average. Of equal choices, the one that keeps more cards. */
    fun bestHold(wild: Boolean, hand: List<Card>, coins: Int = 5): Int { val v = values(wild, hand, coins); return (0 until 32).maxWith(compareBy<Int>({ v[it] }, { it.countOneBits() })) }
}
