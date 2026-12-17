package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class EuchrePhase { SETUP, ORDER, NAME, DISCARD, PLAY, OVER }

/**
 * Euchre for four in two teams: you (seat 0) and your partner (seat 2) against seats 1 and 3. Play goes 0, 1, 2, 3.
 * The pack is the 24 cards from nine to ace. [up] is the card turned up on the kitty. In [EuchrePhase.ORDER] players may order it up as trumps;
 * in [EuchrePhase.NAME] they may name another suit, and the dealer must name one if everyone passes ("stick the dealer").
 * [maker] chose trumps; [alone] says the maker plays without a partner, whose seat then sits out.
 * With [friends], seats 0 until [people] are people passing the phone.
 */
@Serializable
data class EuchreState(
    val level: Int, val endless: Boolean = false, val friends: Boolean = false, val people: Int = 1, val luck: Long, val goal: Int = 10,
    val hands: List<List<Card>> = emptyList(), val kitty: List<Card> = emptyList(), val up: Card? = null, val dealer: Int = 3, val turn: Int = 0,
    val phase: EuchrePhase = EuchrePhase.SETUP, val passes: Int = 0, val trump: Int = -1, val maker: Int = -1, val alone: Boolean = false,
    val seats: List<Int> = emptyList(), val cards: List<Card> = emptyList(), val tricks: List<Int> = listOf(0, 0),
    val scores: List<Int> = listOf(0, 0), val gained: List<Int> = listOf(0, 0), val said: String = "", val handNo: Int = 0,
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val showMoves: Boolean = false, val step: Int = 0
)

object Euchre {
    val Ranks = listOf(9, 10, 11, 12, 13, 1)
    fun pack() = (0..3).flatMap { s -> Ranks.map { Cards.of(it, s) } }
    fun team(seat: Int) = seat % 2
    fun partner(seat: Int) = (seat + 2) % 4
    fun human(s: EuchreState, p: Int) = p == 0 || s.friends && p < s.people
    /** The other suit of the same colour: its jack is the left bower. */
    fun twin(suit: Int) = suit xor 2

    fun new(level: Int, endless: Boolean = false, luck: Long, friends: Boolean = false, people: Int = 1) = EuchreState(level, endless, friends, if (friends) people.coerceIn(2, 4) else 1, luck, goal = if (!friends && !endless && level <= 2) 5 else 10)

    /** The suit a card belongs to once trumps are known: the left bower joins the trumps. */
    fun suitOf(c: Card, trump: Int) = if (trump >= 0 && c.rank == 11 && c.suit == twin(trump)) trump else c.suit
    fun isRight(c: Card, trump: Int) = c.rank == 11 && c.suit == trump
    fun isLeft(c: Card, trump: Int) = c.rank == 11 && c.suit == twin(trump)
    private fun high(c: Card) = if (c.rank == 1) 14 else c.rank
    /** How strong a card is in a trick: trumps above all (right bower, left bower, ace ... nine), then the suit led. */
    fun power(c: Card, trump: Int, led: Int): Int = when {
        isRight(c, trump) -> 100; isLeft(c, trump) -> 99; suitOf(c, trump) == trump -> 80 + high(c); c.suit == led -> high(c); else -> 0
    }
    fun taker(trick: List<Card>, trump: Int): Int { val led = suitOf(trick[0], trump); return trick.indices.maxBy { power(trick[it], trump, led) } }

    fun sortHand(h: List<Card>, trump: Int = -1): List<Card> {
        val order = if (trump < 0) listOf(0, 1, 2, 3) else listOf(trump, (trump + 1) % 4, twin(trump), (trump + 3) % 4)
        return h.sortedWith(compareBy({ order.indexOf(suitOf(it, trump)) }, { -power(it, trump, suitOf(it, trump)) }))
    }

    /** Deals five each; the next card is turned up. A finished game starts again from nothing. */
    fun deal(s: EuchreState): EuchreState {
        val fresh = s.phase == EuchrePhase.SETUP || gameOver(s)
        val r = CardRandom(s.luck); val deck = Cards.shuffled(pack(), r.bits()); val dealer = (s.dealer + 1) % 4
        val hands = List(4) { p -> sortHand(deck.subList(p * 5, p * 5 + 5)) }
        return s.copy(luck = r.state, hands = hands, kitty = deck.subList(20, 24), up = deck[20], dealer = dealer, turn = (dealer + 1) % 4, phase = EuchrePhase.ORDER, passes = 0,
            trump = -1, maker = -1, alone = false, seats = emptyList(), cards = emptyList(), tricks = listOf(0, 0), scores = if (fresh) listOf(0, 0) else s.scores, gained = listOf(0, 0),
            said = "", handNo = if (fresh) 1 else s.handNo + 1, step = s.step + 1)
    }

    /** First round: order the turned-up card's suit as trumps, or pass. */
    fun order(s: EuchreState, yes: Boolean, alone: Boolean = false): EuchreState {
        if (s.phase != EuchrePhase.ORDER) return s
        if (!yes) { val passes = s.passes + 1; return if (passes >= 4) s.copy(phase = EuchrePhase.NAME, passes = 0, turn = (s.dealer + 1) % 4, said = "Pass", step = s.step + 1) else s.copy(passes = passes, turn = (s.turn + 1) % 4, said = "Pass", step = s.step + 1) }
        val trump = s.up!!.suit; val maker = s.turn
        // The dealer takes the card up and throws one away.
        val hands = s.hands.mapIndexed { i, h -> if (i == s.dealer) sortHand(h + s.up, trump) else sortHand(h, trump) }
        val t = s.copy(hands = hands, trump = trump, maker = maker, alone = alone, said = if (maker == s.dealer) "I'll pick it up" else "Order it up", step = s.step + 1)
        return if (alone && partner(maker) == s.dealer) startPlay(t.copy(hands = s.hands.map { sortHand(it, trump) })) else t.copy(phase = EuchrePhase.DISCARD, turn = s.dealer)
    }
    /** The dealer, holding six, puts one face down. */
    fun discard(s: EuchreState, c: Card): EuchreState {
        if (s.phase != EuchrePhase.DISCARD || c !in s.hands[s.dealer]) return s
        return startPlay(s.copy(hands = s.hands.mapIndexed { i, h -> if (i == s.dealer) h - c else h }, step = s.step + 1))
    }
    /** Second round: name any suit but the one turned down, or pass. The dealer may not pass. */
    fun name(s: EuchreState, suit: Int?, alone: Boolean = false): EuchreState {
        if (s.phase != EuchrePhase.NAME) return s
        if (suit == null) { if (s.turn == s.dealer) return s; return s.copy(passes = s.passes + 1, turn = (s.turn + 1) % 4, said = "Pass", step = s.step + 1) }
        if (suit == s.up!!.suit || suit !in 0..3) return s
        return startPlay(s.copy(trump = suit, maker = s.turn, alone = alone, hands = s.hands.map { sortHand(it, suit) }, said = Cards.SuitWords[suit].replaceFirstChar { it.uppercase() }, step = s.step + 1))
    }
    fun mustName(s: EuchreState) = s.phase == EuchrePhase.NAME && s.turn == s.dealer

    /** Who sits out: the maker's partner when the maker goes alone. */
    fun out(s: EuchreState) = if (s.alone && s.maker >= 0) partner(s.maker) else -1
    fun active(s: EuchreState) = (0..3).filter { it != out(s) }
    private fun nextActive(s: EuchreState, p: Int): Int { var q = (p + 1) % 4; while (q == out(s)) q = (q + 1) % 4; return q }
    private fun startPlay(s: EuchreState) = s.copy(phase = EuchrePhase.PLAY, turn = nextActive(s, s.dealer), seats = emptyList(), cards = emptyList())

    fun perTrick(s: EuchreState) = if (s.alone) 3 else 4
    fun trick(s: EuchreState) = s.cards.takeLast(s.cards.size % perTrick(s))
    fun trickSeats(s: EuchreState) = s.seats.takeLast(s.cards.size % perTrick(s))
    fun lastTrick(s: EuchreState): Triple<List<Card>, List<Int>, Int>? {
        val n0 = perTrick(s); if (s.cards.size < n0) return null; val n = s.cards.size - s.cards.size % n0; val cs = s.cards.subList(n - n0, n); val ss = s.seats.subList(n - n0, n)
        return Triple(cs, ss, ss[taker(cs, s.trump)])
    }
    fun trickDone(s: EuchreState) = s.cards.isNotEmpty() && s.cards.size % perTrick(s) == 0

    fun follow(hand: List<Card>, trick: List<Card>, trump: Int): List<Card> { if (trick.isEmpty()) return hand; val led = suitOf(trick[0], trump); return hand.filter { suitOf(it, trump) == led }.ifEmpty { hand } }
    fun legal(s: EuchreState, p: Int = s.turn) = if (s.phase != EuchrePhase.PLAY || p != s.turn) emptyList() else follow(s.hands[p], trick(s), s.trump)

    fun play(s: EuchreState, c: Card): EuchreState {
        if (c !in legal(s)) return s
        val p = s.turn; val cards = s.cards + c; val seats = s.seats + p; val n = perTrick(s)
        var t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - c else h }, cards = cards, seats = seats, turn = nextActive(s, p), step = s.step + 1)
        if (cards.size % n == 0) {
            val who = seats.takeLast(n)[taker(cards.takeLast(n), s.trump)]
            t = t.copy(tricks = t.tricks.mapIndexed { i, k -> if (i == team(who)) k + 1 else k }, turn = who)
            if (cards.size == n * 5) t = score(t)
        }
        return t
    }

    /** Points for a hand: makers 1 for three or four tricks, 2 for all five (4 alone); euchred makers give the others 2. */
    fun points(makerTricks: Int, alone: Boolean): Pair<Int, Int> = when { makerTricks == 5 -> (if (alone) 4 else 2) to 0; makerTricks >= 3 -> 1 to 0; else -> 0 to 2 }
    private fun score(s: EuchreState): EuchreState {
        val mt = team(s.maker); val (forMakers, forOthers) = points(s.tricks[mt], s.alone)
        val gained = List(2) { if (it == mt) forMakers else forOthers }
        val t = s.copy(phase = EuchrePhase.OVER, gained = gained, scores = s.scores.mapIndexed { i, v -> v + gained[i] })
        return if (gameOver(t)) t.copy(games = t.games + 1, wonGames = t.wonGames + if (youWon(t)) 1 else 0) else t
    }
    fun gameOver(s: EuchreState) = s.phase == EuchrePhase.OVER && s.scores.any { it >= s.goal }
    fun youWon(s: EuchreState) = s.scores[0] > s.scores[1]
    fun stars(s: EuchreState) = when { s.scores[1] == 0 -> 3; s.scores[0] - s.scores[1] >= s.goal / 2 -> 2; else -> 1 }
}

/** What a computer player may know: its own cards, the turned-up card, trumps and the maker, and what has been played. */
class EuchreView(val seat: Int, val mine: List<Card>, val up: Card?, val dealer: Int, val trump: Int, val maker: Int, val alone: Boolean, val played: List<Card>, val trick: List<Card>, val trickSeats: List<Int>, val tricks: List<Int>, val legal: List<Card>, val scores: List<Int>)

object EuchreBot {
    fun view(s: EuchreState, p: Int = s.turn) = EuchreView(p, s.hands[p], s.up, s.dealer, s.trump, s.maker, s.alone, s.cards, Euchre.trick(s), Euchre.trickSeats(s), s.tricks, Euchre.legal(s, p), s.scores)
    fun skill(level: Int) = if (level <= 1) .15f else ((level - 1f) / (level + 3f)).coerceIn(.2f, .95f)
    private fun high(c: Card) = if (c.rank == 1) 14 else c.rank

    /** How good a hand would be with [trump] as trumps. */
    fun strength(hand: List<Card>, trump: Int): Float {
        var v = 0f; val trumps = hand.filter { Euchre.suitOf(it, trump) == trump }
        for (c in trumps) v += when { Euchre.isRight(c, trump) -> 3.2f; Euchre.isLeft(c, trump) -> 2.7f; c.rank == 1 -> 2.1f; c.rank == 13 -> 1.7f; c.rank == 12 -> 1.4f; else -> 1.1f }
        for (c in hand) if (Euchre.suitOf(c, trump) != trump && c.rank == 1) v += 1.1f
        val sides = (0..3).filter { it != trump }.count { s -> hand.none { Euchre.suitOf(it, trump) == s } }
        if (trumps.size >= 2) v += sides * .6f
        return v
    }

    fun order(v: EuchreView, skill: Float, luck: CardRandom): Pair<Boolean, Boolean> {
        val up = v.up!!; val trump = up.suit
        val hand = if (v.seat == v.dealer) v.mine + up - v.mine.minBy { if (Euchre.suitOf(it, trump) == trump) 50 + high(it) else high(it) } else v.mine
        var str = strength(hand, trump)
        // Giving the dealer a trump helps the dealer's team.
        if (v.seat != v.dealer) str += if (Euchre.team(v.seat) == Euchre.team(v.dealer)) .8f else -.9f
        val noise = if (skill < .6f) (luck.next(5) - 1) * 1.3f * (1 - skill) else 0f
        val yes = str + noise >= 7.2f
        return yes to (yes && skill > .4f && str >= 11.5f && hand.count { Euchre.suitOf(it, trump) == trump } >= 4)
    }
    fun name(v: EuchreView, skill: Float, luck: CardRandom, must: Boolean): Pair<Int?, Boolean> {
        val banned = v.up!!.suit; val best = (0..3).filter { it != banned }.maxBy { strength(v.mine, it) }; val str = strength(v.mine, best)
        val noise = if (skill < .6f) (luck.next(5) - 1) * 1.3f * (1 - skill) else 0f
        if (must || str + noise >= 7.0f) return best to (skill > .4f && str >= 11.5f && v.mine.count { Euchre.suitOf(it, best) == best } >= 4)
        return null to false
    }
    fun discard(v: EuchreView): Card {
        val t = v.trump; val side = v.mine.filter { Euchre.suitOf(it, t) != t && it.rank != 1 }
        if (side.isEmpty()) return v.mine.minBy { Euchre.power(it, t, Euchre.suitOf(it, t)) }
        // Throw from the shortest side suit, to be able to trump it.
        val by = side.groupBy { it.suit }; return by.minBy { it.value.size * 20 + it.value.minOf { c -> high(c) } }.value.minBy { high(it) }
    }

    fun play(v: EuchreView, skill: Float, luck: CardRandom): Card {
        val legal = v.legal; if (legal.size == 1) return legal[0]
        if (luck.next(100) < ((1 - skill) * 45).toInt()) return legal[luck.next(legal.size)]
        val t = v.trump; val me = v.seat; val mate = Euchre.partner(me); val trick = v.trick
        fun pw(c: Card, led: Int) = Euchre.power(c, t, led)
        val makers = Euchre.team(v.maker) == Euchre.team(me)
        if (trick.isEmpty()) {
            val trumps = legal.filter { Euchre.suitOf(it, t) == t }
            // Makers pull trumps with the top ones; everyone cashes off-suit aces.
            if (makers && trumps.isNotEmpty() && (trumps.size >= 2 || v.alone)) return trumps.maxBy { pw(it, t) }
            legal.firstOrNull { Euchre.suitOf(it, t) != t && it.rank == 1 }?.let { return it }
            val side = legal.filter { Euchre.suitOf(it, t) != t }
            return (side.ifEmpty { legal }).minBy { pw(it, Euchre.suitOf(it, t)) + if (Euchre.suitOf(it, t) == t) 50 else 0 }
        }
        val led = Euchre.suitOf(trick[0], t); val at = trick.indices.maxBy { pw(trick[it], led) }; val bestSeat = v.trickSeats[at]; val best = pw(trick[at], led)
        val winning = legal.filter { pw(it, led) > best }
        val last = trick.size == (if (v.alone) 2 else 3)
        if (bestSeat == mate && (last || best >= 99 || skill > .5f && best >= 14 && led != t)) return legal.minBy { pw(it, led) + if (Euchre.suitOf(it, t) == t) 30 else 0 }
        if (winning.isEmpty()) return legal.minBy { pw(it, led) + if (Euchre.suitOf(it, t) == t) 30 else 0 }
        return if (last || skill < .5f) winning.minBy { pw(it, led) } else winning.maxBy { pw(it, led) }.takeIf { pw(it, led) >= 99 || !winning.any { c -> Euchre.suitOf(c, t) == t } } ?: winning.minBy { pw(it, led) }
    }

    fun act(s: EuchreState, skill: Float, luck: CardRandom): EuchreState = when (s.phase) {
        EuchrePhase.ORDER -> { val (yes, alone) = order(view(s), skill, luck); Euchre.order(s, yes, alone) }
        EuchrePhase.NAME -> { val (suit, alone) = name(view(s), skill, luck, Euchre.mustName(s)); Euchre.name(s, suit, alone) }
        EuchrePhase.DISCARD -> Euchre.discard(s, discard(view(s, s.dealer)))
        EuchrePhase.PLAY -> Euchre.play(s, play(view(s), skill, luck))
        else -> s
    }
}
