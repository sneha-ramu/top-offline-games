package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class CribbagePhase { SETUP, DISCARD, CUT, PEG, SHOW, OVER }

/** One scored bit, for showing a count clearly: what it is, its points and the cards that made it. */
@Serializable
data class CribbageItem(val words: String, val points: Int, val cards: List<Card>)

/**
 * Cribbage for two: you are seat 0, the computer (or a friend on the same phone) seat 1. The dealer owns the crib.
 * [hands] are the cards still held; [kept] the four each kept for the show. [pile] is the run of cards since the count last went back to nothing,
 * [played] / [playedBy] every card pegged this deal. [front] and [back] are each player's two pegs on the board. [news] is the latest thing scored.
 * In the show, [showStep] goes 0 (the other's hand), 1 (the dealer's hand), 2 (the crib), and [claims] holds what each count claimed.
 */
@Serializable
data class CribbageState(
    val level: Int, val endless: Boolean = false, val friends: Boolean = false, val luck: Long, val goal: Int = 121,
    val hands: List<List<Card>> = listOf(emptyList(), emptyList()), val kept: List<List<Card>> = listOf(emptyList(), emptyList()), val thrown: List<Boolean> = listOf(false, false),
    val crib: List<Card> = emptyList(), val starter: Card? = null, val dealer: Int = 1, val phase: CribbagePhase = CribbagePhase.SETUP, val turn: Int = 0,
    val pile: List<Card> = emptyList(), val count: Int = 0, val played: List<Card> = emptyList(), val playedBy: List<Int> = emptyList(),
    val front: List<Int> = listOf(0, 0), val back: List<Int> = listOf(-1, -1), val news: List<CribbageItem> = emptyList(), val newsBy: Int = -1, val newsStep: Int = 0,
    val showStep: Int = 0, val claims: List<Int> = emptyList(), val deal: Int = 0,
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val countForMe: Boolean = false, val showMoves: Boolean = false, val step: Int = 0
)

object Cribbage {
    fun new(level: Int, endless: Boolean = false, luck: Long, friends: Boolean = false) = CribbageState(level, endless, friends, luck)
    fun human(s: CribbageState, p: Int) = p == 0 || s.friends
    fun pone(s: CribbageState) = 1 - s.dealer
    /** Counting value: picture cards count ten, the ace one. */
    fun value(c: Card) = minOf(c.rank, 10)
    fun winner(s: CribbageState) = (0..1).firstOrNull { s.front[it] >= s.goal }
    fun gameOver(s: CribbageState) = s.phase == CribbagePhase.OVER

    /** Deals six each; the deal passes on. A finished game starts again from nothing, the first dealer chosen by the cut. */
    fun dealNext(s: CribbageState): CribbageState {
        val fresh = s.phase == CribbagePhase.SETUP || gameOver(s)
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits())
        val dealer = if (fresh) r.next(2) else 1 - s.dealer
        val hands = listOf(sortHand(deck.subList(0, 6)), sortHand(deck.subList(6, 12)))
        return s.copy(luck = r.state, hands = hands, kept = listOf(emptyList(), emptyList()), thrown = listOf(false, false), crib = emptyList(), starter = deck[12], dealer = dealer,
            phase = CribbagePhase.DISCARD, turn = 1 - dealer, pile = emptyList(), count = 0, played = emptyList(), playedBy = emptyList(),
            front = if (fresh) listOf(0, 0) else s.front, back = if (fresh) listOf(-1, -1) else s.back, news = emptyList(), newsBy = -1, showStep = 0, claims = emptyList(), deal = if (fresh) 1 else s.deal + 1, step = s.step + 1)
    }
    fun sortHand(h: List<Card>) = h.sortedWith(compareBy({ it.rank }, { it.suit }))

    /** Puts two cards in the dealer's crib. When both have thrown, the cut comes next. */
    fun discard(s: CribbageState, p: Int, two: List<Card>): CribbageState {
        if (s.phase != CribbagePhase.DISCARD || s.thrown[p] || two.size != 2 || two.toSet().size != 2 || !s.hands[p].containsAll(two)) return s
        val hands = s.hands.mapIndexed { i, h -> if (i == p) h - two.toSet() else h }; val thrown = s.thrown.mapIndexed { i, t -> t || i == p }
        val t = s.copy(hands = hands, kept = hands, thrown = thrown, crib = s.crib + two, step = s.step + 1)
        return if (thrown.all { it }) t.copy(phase = CribbagePhase.CUT, turn = pone(t)) else t.copy(turn = 1 - p)
    }

    /** The cut: the starter is turned up. A jack gives the dealer two, "his heels". */
    fun cut(s: CribbageState): CribbageState {
        if (s.phase != CribbagePhase.CUT) return s
        var t = s.copy(phase = CribbagePhase.PEG, turn = pone(s), step = s.step + 1, news = emptyList(), newsBy = -1)
        if (s.starter!!.rank == 11) t = peg(t, s.dealer, listOf(CribbageItem("His heels", 2, listOf(s.starter))))
        return t
    }

    fun canPlay(s: CribbageState, p: Int) = s.hands[p].any { s.count + value(it) <= 31 }
    fun legal(s: CribbageState, p: Int = s.turn): List<Card> = if (s.phase != CribbagePhase.PEG || p != s.turn) emptyList() else s.hands[p].filter { s.count + value(it) <= 31 }

    /** Points for the card just laid on [pile] (which already holds it), as items. */
    fun pegPoints(pile: List<Card>, count: Int): List<CribbageItem> {
        val out = ArrayList<CribbageItem>(); val last = pile.last()
        if (count == 15) out += CribbageItem("Fifteen", 2, pile)
        if (count == 31) out += CribbageItem("Thirty-one", 2, pile)
        var same = 1; while (same < pile.size && pile[pile.size - 1 - same].rank == last.rank) same++
        when (same) { 2 -> out += CribbageItem("Pair", 2, pile.takeLast(2)); 3 -> out += CribbageItem("Three of a kind", 6, pile.takeLast(3)); 4 -> out += CribbageItem("Four of a kind", 12, pile.takeLast(4)) }
        for (n in pile.size downTo 3) { val ranks = pile.takeLast(n).map { it.rank }; if (ranks.toSet().size == n && ranks.max() - ranks.min() == n - 1) { out += CribbageItem("Run of $n", n, pile.takeLast(n)); break } }
        return out
    }

    private fun peg(s: CribbageState, p: Int, items: List<CribbageItem>): CribbageState {
        val pts = items.sumOf { it.points }; if (pts <= 0) return s.copy(news = items, newsBy = p, newsStep = s.step)
        val to = (s.front[p] + pts).coerceAtMost(s.goal)
        val t = s.copy(back = s.back.mapIndexed { i, b -> if (i == p) s.front[p] else b }, front = s.front.mapIndexed { i, f -> if (i == p) to else f }, news = items, newsBy = p, newsStep = s.step)
        return if (to >= s.goal) finish(t) else t
    }
    private fun finish(s: CribbageState): CribbageState {
        val won = winner(s) == 0
        return s.copy(phase = CribbagePhase.OVER, games = s.games + 1, wonGames = s.wonGames + if (won) 1 else 0)
    }

    /** Lays a card in the pegging. The count goes back to nothing at 31, or when neither can go on (the last to play takes one for the go). */
    fun play(s: CribbageState, c: Card): CribbageState {
        val p = s.turn; if (c !in legal(s)) return s
        val pile = s.pile + c; val count = s.count + value(c)
        var t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - c else h }, pile = pile, count = count, played = s.played + c, playedBy = s.playedBy + p, step = s.step + 1)
        t = peg(t, p, pegPoints(pile, count)); if (t.phase == CribbagePhase.OVER) return t
        val o = 1 - p
        if (count == 31) return reset(t, p)
        return when {
            canPlay(t, o) -> t.copy(turn = o)
            canPlay(t, p) -> t.copy(turn = p, news = t.news + CribbageItem(if (t.hands[o].isEmpty()) "No cards left" else "Go", 0, emptyList()))
            else -> { val go = peg(t, p, t.news + CribbageItem(if (t.hands.all { it.isEmpty() }) "Last card" else "Go", 1, emptyList())); if (go.phase == CribbagePhase.OVER) go else reset(go, p) }
        }
    }
    private fun reset(s: CribbageState, last: Int): CribbageState {
        val o = 1 - last
        if (s.hands.all { it.isEmpty() }) return s.copy(phase = CribbagePhase.SHOW, showStep = 0, turn = pone(s), claims = emptyList())
        return s.copy(pile = emptyList(), count = 0, turn = if (s.hands[o].isNotEmpty()) o else last)
    }

    /** Whose cards are counted at each step of the show: the other player's hand, the dealer's hand, the dealer's crib. */
    fun showOwner(s: CribbageState) = if (s.showStep == 0) pone(s) else s.dealer
    fun showCards(s: CribbageState) = if (s.showStep == 2) s.crib else s.kept[showOwner(s)]
    fun showItems(s: CribbageState) = score(showCards(s), s.starter!!, s.showStep == 2)

    /**
     * Counts the hand of the show now on the table. [claim] is what a player counting for themselves said; they peg that much, never more than is there
     * (null: the true count). The count stays on show until [advance].
     */
    fun count(s: CribbageState, claim: Int? = null): CribbageState {
        if (s.phase != CribbagePhase.SHOW || s.showStep > 2 || s.claims.size != s.showStep) return s
        val items = showItems(s); val real = items.sumOf { it.points }; val got = (claim ?: real).coerceIn(0, real)
        val who = showOwner(s); val shown = if (got == real) items else items + CribbageItem("Missed", got - real, emptyList())
        val t = peg(s.copy(step = s.step + 1, claims = s.claims + got), who, if (got == real) items else listOf(CribbageItem("Counted", got, emptyList())))
        return t.copy(news = shown, newsBy = who)
    }
    /** True while a count is on show, before moving on. */
    fun counted(s: CribbageState) = s.phase == CribbagePhase.SHOW && s.claims.size > s.showStep
    fun advance(s: CribbageState) = if (counted(s)) s.copy(showStep = s.showStep + 1, step = s.step + 1, news = emptyList(), newsBy = -1) else s
    fun showDone(s: CribbageState) = s.phase == CribbagePhase.SHOW && s.showStep > 2

    /** Every way four cards and the starter score: fifteens, pairs, runs, flush and his nobs. */
    fun score(hand: List<Card>, starter: Card, crib: Boolean = false): List<CribbageItem> {
        val all = hand + starter; val out = ArrayList<CribbageItem>()
        for (mask in 1 until (1 shl all.size)) { val cs = all.filterIndexed { i, _ -> mask shr i and 1 == 1 }; if (cs.size >= 2 && cs.sumOf { value(it) } == 15) out += CribbageItem("Fifteen", 2, cs) }
        for (i in all.indices) for (j in i + 1 until all.size) if (all[i].rank == all[j].rank) out += CribbageItem("Pair", 2, listOf(all[i], all[j]))
        // Runs: the longest run, counted once for every way of making it.
        for (n in 5 downTo 3) {
            val found = ArrayList<List<Card>>()
            for (mask in 1 until (1 shl all.size)) { val cs = all.filterIndexed { i, _ -> mask shr i and 1 == 1 }; if (cs.size != n) continue; val r = cs.map { it.rank }; if (r.toSet().size == n && r.max() - r.min() == n - 1) found += cs.sortedBy { it.rank } }
            if (found.isNotEmpty()) { found.forEach { out += CribbageItem("Run of $n", n, it) }; break }
        }
        if (hand.size == 4 && hand.all { it.suit == hand[0].suit }) { if (starter.suit == hand[0].suit) out += CribbageItem("Flush", 5, all) else if (!crib) out += CribbageItem("Flush", 4, hand) }
        hand.firstOrNull { it.rank == 11 && it.suit == starter.suit }?.let { out += CribbageItem("His nobs", 1, listOf(it, starter)) }
        return out
    }
    fun points(hand: List<Card>, starter: Card, crib: Boolean = false) = score(hand, starter, crib).sumOf { it.points }

    /** Moves on after the crib is counted: the next deal. */
    fun next(s: CribbageState) = if (showDone(s)) dealNext(s) else s

    fun stars(s: CribbageState): Int { val gap = s.front[0] - s.front[1]; return if (s.front[1] < 91) 3 else if (gap >= 15) 2 else 1 }
    /** A skunk: the loser did not pass 90. */
    fun skunk(s: CribbageState) = gameOver(s) && s.front.min() < 91
}

/** What the computer may know: its own cards, the starter once cut, the pegging so far, and whose crib it is. */
class CribbageView(val seat: Int, val mine: List<Card>, val dealer: Int, val starter: Card?, val pile: List<Card>, val count: Int, val played: List<Card>, val legal: List<Card>, val front: List<Int>, val goal: Int)

object CribbageBot {
    fun view(s: CribbageState, p: Int = s.turn) = CribbageView(p, s.hands[p], s.dealer, if (s.phase == CribbagePhase.DISCARD || s.phase == CribbagePhase.CUT) null else s.starter, s.pile, s.count, s.played, Cribbage.legal(s, p), s.front, s.goal)
    fun skill(level: Int) = if (level <= 1) .1f else ((level - 1f) / (level + 3f)).coerceIn(.2f, .95f)

    /** A rough worth of two cards in a crib: fives, fifteens, pairs and near runs. */
    private fun cribWorth(two: List<Card>): Float {
        val (a, b) = two; var w = 0f
        if (Cribbage.value(a) + Cribbage.value(b) == 15) w += 2f; if (a.rank == b.rank) w += 2f; if (kotlin.math.abs(a.rank - b.rank) in 1..2) w += .8f
        w += two.count { it.rank == 5 } * 1.2f; return w + 3.5f
    }

    /** The two cards to throw: for each choice, the average the four kept would score over every possible starter, give or take the crib. */
    fun choices(v: CribbageView): List<Pair<List<Card>, Float>> {
        val h = v.mine; val out = ArrayList<Pair<List<Card>, Float>>()
        val rest = Cards.deck().filter { it !in h }
        for (i in h.indices) for (j in i + 1 until h.size) {
            val two = listOf(h[i], h[j]); val keep = h - two.toSet()
            val avg = rest.sumOf { Cribbage.points(keep, it) }.toFloat() / rest.size
            out += two to avg + if (v.dealer == v.seat) cribWorth(two) * .9f else -cribWorth(two) * .9f
        }
        return out.sortedByDescending { it.second }
    }
    fun discard(v: CribbageView, skill: Float, luck: CardRandom): List<Card> {
        val cs = choices(v)
        if (luck.next(100) < ((1 - skill) * 55).toInt()) return cs[luck.next(minOf(cs.size, 2 + ((1 - skill) * 12).toInt()))].first
        return cs[0].first
    }

    fun peg(v: CribbageView, skill: Float, luck: CardRandom): Card {
        val legal = v.legal; if (legal.size == 1) return legal[0]
        if (luck.next(100) < ((1 - skill) * 40).toInt()) return legal[luck.next(legal.size)]
        fun worth(c: Card): Float {
            val pile = v.pile + c; val count = v.count + Cribbage.value(c); var w = Cribbage.pegPoints(pile, count).sumOf { it.points } * 10f
            // Leaving 5 or 21 lets a ten make 15 or 31; a card that could be paired back may cost six.
            if (count == 5 || count == 21) w -= 6f
            if (count < 15 && count + 10 >= 15 && skill > .5f) w -= 1.5f
            if (v.mine.count { it.rank == c.rank } >= 2 && skill > .6f) w += 2f else if (v.pile.isEmpty() || count <= 21) w -= .6f
            if (v.pile.isEmpty()) { if (c.rank == 5) w -= 8f; if (c.rank < 5) w += 3f; if (Cribbage.value(c) == 10) w -= 1f }
            // Keep low cards for the end of a count.
            w -= (10 - Cribbage.value(c)) * .15f * (if (count > 21) -1 else 1)
            return w
        }
        return legal.maxBy { worth(it) }
    }

    /** What the computer does when it is its turn. */
    fun act(s: CribbageState, skill: Float, luck: CardRandom): CribbageState = when (s.phase) {
        CribbagePhase.DISCARD -> { val p = (0..1).first { !s.thrown[it] && !Cribbage.human(s, it) }; Cribbage.discard(s, p, discard(view(s, p), skill, luck)) }
        CribbagePhase.CUT -> Cribbage.cut(s)
        CribbagePhase.PEG -> Cribbage.play(s, peg(view(s), skill, luck))
        CribbagePhase.SHOW -> if (Cribbage.counted(s)) Cribbage.advance(s) else Cribbage.count(s)
        else -> s
    }
}
