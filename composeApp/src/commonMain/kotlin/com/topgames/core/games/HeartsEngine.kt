package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class HeartsPhase { PASS, PLAY, OVER }

/**
 * Hearts for four, each for themselves. You are seat 0; play goes 0, 1 (left), 2 (across), 3 (right).
 * [seats] and [cards] list the cards played this hand, four to a trick. [taken] counts each seat's points this hand.
 * [got] holds the three cards passed to you, to show them.
 */
@Serializable
data class HeartsState(
    val level: Int, val endless: Boolean = false, val luck: Long, val goal: Int = 100,
    val hands: List<List<Card>> = emptyList(), val seats: List<Int> = emptyList(), val cards: List<Card> = emptyList(), val turn: Int = 0,
    val phase: HeartsPhase = HeartsPhase.PASS, val broken: Boolean = false, val handNo: Int = 0, val got: List<Card> = emptyList(),
    val taken: List<Int> = listOf(0, 0, 0, 0), val scores: List<Int> = listOf(0, 0, 0, 0), val gained: List<Int> = listOf(0, 0, 0, 0), val moon: Int = -1,
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val step: Int = 0
)

object Hearts {
    const val MOON = 26
    val QS = Card(11)
    val TWO_CLUBS = Card(2 * 13 + 1)
    fun points(c: Card) = if (c.suit == 1) 1 else if (c == QS) 13 else 0
    /** 1 left, 3 right, 2 across, 0 hold: the hands go round in that order. */
    fun passBy(handNo: Int) = listOf(1, 3, 2, 0)[(handNo - 1).coerceAtLeast(0) % 4]
    fun passWords(handNo: Int) = listOf("left", "right", "across", "")[(handNo - 1).coerceAtLeast(0) % 4]
    fun goalFor(level: Int) = if (level <= 2) 50 else 100

    fun new(level: Int, endless: Boolean = false, luck: Long) = deal(HeartsState(level, endless, luck, goal = goalFor(level)))

    fun sortHand(h: List<Card>) = h.sortedWith(compareBy({ listOf(2, 3, 0, 1)[it.suit] }, { ParlourTricks.high(it) }))

    /** Deals the next hand; a game that is over starts again. A hand without passing starts straight away. */
    fun deal(s: HeartsState): HeartsState {
        val fresh = s.handNo == 0 || gameOver(s)
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits()); val no = if (fresh) 1 else s.handNo + 1
        val hands = List(4) { p -> sortHand(deck.subList(p * 13, p * 13 + 13)) }
        val t = s.copy(luck = r.state, hands = hands, seats = emptyList(), cards = emptyList(), broken = false, handNo = no, got = emptyList(), taken = listOf(0, 0, 0, 0),
            scores = if (fresh) listOf(0, 0, 0, 0) else s.scores, gained = listOf(0, 0, 0, 0), moon = -1, phase = HeartsPhase.PASS, turn = 0, step = s.step + 1)
        return if (passBy(no) == 0) begin(t) else t
    }
    private fun begin(s: HeartsState) = s.copy(phase = HeartsPhase.PLAY, turn = s.hands.indexOfFirst { TWO_CLUBS in it })

    /** Everyone passes three cards at once: yours are [mine], the computers choose their own. */
    fun pass(s: HeartsState, picks: List<List<Card>>): HeartsState {
        if (s.phase != HeartsPhase.PASS || picks.size != 4 || picks.indices.any { p -> picks[p].size != 3 || !s.hands[p].containsAll(picks[p]) || picks[p].toSet().size != 3 }) return s
        val by = passBy(s.handNo)
        val hands = List(4) { p -> val from = (p - by + 4) % 4; sortHand(s.hands[p] - picks[p].toSet() + picks[from]) }
        return begin(s.copy(hands = hands, got = picks[(0 - by + 4) % 4], step = s.step + 1))
    }

    fun trick(s: HeartsState) = s.cards.takeLast(s.cards.size % 4)
    fun trickSeats(s: HeartsState) = s.seats.takeLast(s.cards.size % 4)
    fun lastTrick(s: HeartsState): Triple<List<Card>, List<Int>, Int>? {
        if (s.cards.size < 4) return null; val n = s.cards.size - s.cards.size % 4; val cs = s.cards.subList(n - 4, n); val ss = s.seats.subList(n - 4, n)
        return Triple(cs, ss, ss[ParlourTricks.taker(cs)])
    }

    fun legal(s: HeartsState, p: Int = s.turn): List<Card> {
        if (s.phase != HeartsPhase.PLAY || p != s.turn) return emptyList()
        val hand = s.hands[p]; val t = trick(s); val first = s.cards.size < 4
        if (s.cards.isEmpty()) return listOf(TWO_CLUBS).filter { it in hand }.ifEmpty { hand }
        if (t.isNotEmpty()) {
            val follow = hand.filter { it.suit == t[0].suit }; if (follow.isNotEmpty()) return follow
            // No points on the first trick, unless there is nothing else.
            return if (first) hand.filter { points(it) == 0 }.ifEmpty { hand.filter { it != QS }.ifEmpty { hand } } else hand
        }
        return if (s.broken) hand else hand.filter { it.suit != 1 }.ifEmpty { hand }
    }

    fun play(s: HeartsState, c: Card): HeartsState {
        if (c !in legal(s)) return s
        val p = s.turn; val cards = s.cards + c; val seats = s.seats + p
        var t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - c else h }, cards = cards, seats = seats, broken = s.broken || c.suit == 1, turn = (p + 1) % 4, step = s.step + 1)
        if (cards.size % 4 == 0) {
            val last = cards.takeLast(4); val who = seats.takeLast(4)[ParlourTricks.taker(last)]
            t = t.copy(taken = t.taken.mapIndexed { i, v -> if (i == who) v + last.sumOf { points(it) } else v }, turn = who)
            if (cards.size == 52) t = score(t)
        }
        return t
    }

    private fun score(s: HeartsState): HeartsState {
        val moon = s.taken.indexOfFirst { it == MOON }
        val gained = if (moon >= 0) List(4) { if (it == moon) 0 else MOON } else s.taken
        val t = s.copy(phase = HeartsPhase.OVER, gained = gained, moon = moon, scores = s.scores.mapIndexed { i, v -> v + gained[i] })
        return if (gameOver(t)) t.copy(games = t.games + 1, wonGames = t.wonGames + if (youWon(t)) 1 else 0) else t
    }
    fun gameOver(s: HeartsState) = s.phase == HeartsPhase.OVER && s.scores.any { it >= s.goal }
    fun youWon(s: HeartsState) = s.scores[0] <= s.scores.drop(1).min()
    fun place(s: HeartsState) = 1 + s.scores.drop(1).count { it < s.scores[0] }
    fun stars(s: HeartsState): Int { val gap = s.scores.drop(1).min() - s.scores[0]; return if (gap >= s.goal / 3) 3 else if (gap >= s.goal / 10) 2 else 1 }
}

/** What a computer player may know: its own cards, what was played and by whom, the points taken so far. */
class HeartsView(val seat: Int, val mine: List<Card>, val played: List<Card>, val trick: List<Card>, val trickSeats: List<Int>, val voids: List<Set<Int>>, val broken: Boolean, val legal: List<Card>, val taken: List<Int>, val first: Boolean)

object HeartsBot {
    private val H = ParlourTricks::high
    fun view(s: HeartsState, p: Int = s.turn) = HeartsView(p, s.hands[p], s.cards, Hearts.trick(s), Hearts.trickSeats(s), ParlourTricks.voids(s.seats, s.cards), s.broken, Hearts.legal(s, p), s.taken, s.cards.size < 4)
    fun skill(level: Int) = if (level <= 1) .15f else ((level - 1f) / (level + 4f)).coerceIn(.2f, .96f)

    /** Three cards to pass: the queen of spades and her guards if spades are short, high hearts, then high cards of a suit to empty. */
    fun pass(hand: List<Card>, skill: Float, luck: CardRandom): List<Card> {
        if (skill < .25f) return hand.sortedByDescending { H(it) * 10 + luck.next(40) }.take(3)
        val spades = hand.filter { it.suit == 0 }; val lowSpades = spades.count { H(it) < 12 }
        val score = hand.associateWith { c ->
            var v = H(c).toFloat()
            if (c == Hearts.QS) v += if (lowSpades >= 4 && skill > .6f) -20f else 30f
            if (c.suit == 0 && H(c) > 12) v += if (lowSpades >= 4 && skill > .6f) -12f else 14f
            if (c.suit == 1) v += 4f
            if (c.suit == 2 && c.rank == 2) v -= 30f
            val n = hand.count { it.suit == c.suit }; if (c.suit != 0 && n <= 3 && skill > .45f) v += 6f
            v
        }
        return hand.sortedByDescending { score[it]!! }.take(3)
    }

    fun play(v: HeartsView, skill: Float, luck: CardRandom): Card {
        val legal = v.legal; if (legal.size == 1) return legal[0]
        if (luck.next(100) < ((1 - skill) * 40).toInt()) return legal[luck.next(legal.size)]
        val t = v.trick; val qsOut = Hearts.QS !in v.played && Hearts.QS !in v.mine
        // Somebody is running away with every point: take one heart to stop the moon.
        val shooter = (0..3).firstOrNull { p -> p != v.seat && v.taken[p] >= 14 && v.taken.withIndex().all { (i, x) -> i == p || x == 0 } }
        if (t.isEmpty()) {
            val safe = legal.filter { it != Hearts.QS && !(it.suit == 0 && H(it) > 12 && qsOut) }.ifEmpty { legal }
            // Flush the queen out with low spades when it is still hidden.
            if (skill > .55f && qsOut && v.mine.none { it.suit == 0 && H(it) >= 12 }) safe.filter { it.suit == 0 }.minByOrNull { H(it) }?.let { return it }
            val by = safe.groupBy { it.suit }; val best = by.minBy { (suit, cs) -> cs.minOf { H(it) } * 3 + (if (suit == 1) 6 else 0) - (if (skill > .5f) v.voids.count { it.contains(suit) } * -4 else 0) }
            return best.value.minBy { H(it) }
        }
        val led = t[0].suit; val winAt = ParlourTricks.taker(t); val best = t[winAt]; val pts = t.sumOf { Hearts.points(it) }
        val follow = legal.filter { it.suit == led }
        if (follow.isNotEmpty()) {
            val under = follow.filter { H(it) < H(best) }; val last = t.size == 3
            if (shooter != null && skill > .7f && v.trickSeats[winAt] == shooter && pts > 0) follow.filter { H(it) > H(best) }.minByOrNull { H(it) }?.let { return it }
            // The queen goes under a higher spade.
            if (led == 0 && Hearts.QS in follow && H(best) > 12) return Hearts.QS
            if (under.isNotEmpty()) return under.maxBy { H(it) + if (it == Hearts.QS) -40 else 0 }
            if (last && pts == 0) return follow.filter { it != Hearts.QS }.maxByOrNull { H(it) } ?: follow.maxBy { H(it) }
            if (v.first) return follow.maxBy { H(it) }
            return follow.filter { it != Hearts.QS }.minByOrNull { H(it) } ?: follow.minBy { H(it) }
        }
        // Void in the suit led: throw the worst card.
        if (shooter != null && skill > .7f && v.trickSeats[winAt] != shooter) legal.filter { it.suit != 1 }.maxByOrNull { H(it) }?.let { return it }
        return legal.maxBy { c -> when { c == Hearts.QS -> 100; c.suit == 0 && H(c) > 12 && qsOut -> 60 + H(c); c.suit == 1 -> 30 + H(c); else -> H(c) + (if (skill > .5f) (8 - legal.count { it.suit == c.suit }) else 0) } }
    }

    fun act(s: HeartsState, skill: Float, luck: CardRandom): HeartsState = if (s.phase == HeartsPhase.PLAY) Hearts.play(s, play(view(s), skill, luck)) else s
    /** The computers' passes together with yours. */
    fun passAll(s: HeartsState, mine: List<Card>, skill: Float, luck: CardRandom) = Hearts.pass(s, listOf(mine) + (1..3).map { pass(s.hands[it], skill, luck) })
}
