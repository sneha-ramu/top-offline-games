package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Bingo Hall, 75 balls. You buy 1 to 4 [cards]; three hall players buy [rivals] cards each. The caller draws from [deck];
 * [called] balls are out. [daubs] holds a 25-bit mask per card (bit 12, the free middle, always set).
 * The first card to make the [pattern] wins the pot; cards that make it on the same ball share it.
 */
@Serializable
data class BingoHallState(
    val level: Int, val endless: Boolean = false, val seed: Long, val rounds: Int = 0, val chips: Int = BingoHall.START, val bet: Int = 5,
    val want: Int = 2, val pattern: Int = 0, val auto: Boolean = true,
    val live: Boolean = false, val cards: List<List<Int>> = emptyList(), val daubs: List<Int> = emptyList(), val rivals: List<Int> = emptyList(),
    val deck: List<Int> = emptyList(), val called: Int = 0, val hallAt: List<List<Int>> = emptyList(), val mineAt: List<Int> = emptyList(), val staked: Int = 0, val pot: Int = 0,
    /** 0 nobody yet, 1 you, 2 the hall, 3 shared. */
    val winner: Int = 0, val winners: List<String> = emptyList(), val won: Int = 0, val winCards: List<Int> = emptyList(),
    val loans: Int = 0, val lent: Boolean = false, val best: Int = BingoHall.START, val bingos: Int = 0
)

object BingoHall {
    const val START = 500; const val LOAN = 500; const val FREE = 12; const val ALL = (1 shl 25) - 1
    /** Of every chip paid for cards, 95 go into the pot. */
    const val POT_SHARE = 95
    val Chips = listOf(1, 5, 25, 100)
    val Names = listOf("Maggie", "Raj", "Tom")
    val Patterns = listOf("Line", "Corners", "Letter X", "Frame", "Full house")
    private val rows = (0..4).map { r -> (0..4).map { r * 5 + it } }
    private val cols = (0..4).map { c -> (0..4).map { it * 5 + c } }
    private val d1 = (0..4).map { it * 6 }; private val d2 = (0..4).map { it * 4 + 4 }
    /** Every set of cells that makes a pattern, as bit masks. */
    val Shapes: List<List<Int>> = listOf(
        rows + cols + listOf(d1, d2), listOf(listOf(0, 4, 20, 24)), listOf((d1 + d2).distinct()),
        listOf((0 until 25).filter { it / 5 == 0 || it / 5 == 4 || it % 5 == 0 || it % 5 == 4 }), listOf((0 until 25).toList())
    ).map { sets -> sets.map { set -> set.fold(0) { m, i -> m or (1 shl i) } } }

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = BingoHallState(level, endless, seed)
    fun letter(n: Int) = "BINGO"[((n - 1) / 15).coerceIn(0, 4)]

    private fun rng(seed: Long, round: Int, salt: Int) = CardRandom(seed * 1_000_003L + round * 7919L + salt * 104_729L)
    /** A card: each column takes five different numbers from its fifteen; the middle is free (0). */
    fun cardFor(seed: Long, round: Int, salt: Int): List<Int> {
        val r = rng(seed, round, salt); val card = MutableList(25) { 0 }
        for (c in 0..4) { val pool = (c * 15 + 1..c * 15 + 15).toMutableList(); for (row in 0..4) { val n = pool.removeAt(r.next(pool.size)); card[row * 5 + c] = n } }
        card[FREE] = 0; return card
    }
    fun deckFor(seed: Long, round: Int): List<Int> { val r = rng(seed, round, 7); val d = (1..75).toMutableList(); for (i in 74 downTo 1) { val j = r.next(i + 1); val t = d[i]; d[i] = d[j]; d[j] = t }; return d }
    fun rivalCard(s: BingoHallState, who: Int, k: Int) = cardFor(s.seed, s.rounds, 100 + who * 10 + k)

    /** The mask of a card's cells whose numbers are among the first [n] balls. */
    fun calledMask(card: List<Int>, deck: List<Int>, n: Int): Int { val out = deck.take(n).toHashSet(); var m = 1 shl FREE; card.forEachIndexed { i, v -> if (v in out) m = m or (1 shl i) }; return m }
    fun makes(mask: Int, pattern: Int) = Shapes[pattern].any { mask and it == it }
    /** The fewest numbers a card still needs for the pattern. */
    fun toGo(mask: Int, pattern: Int) = Shapes[pattern].minOf { (it and mask.inv()).countOneBits() }
    /** The ball (1-based count) on which [card] first makes the pattern. */
    fun doneAt(card: List<Int>, deck: List<Int>, pattern: Int): Int { val pos = IntArray(76); deck.forEachIndexed { i, n -> pos[n] = i + 1 }
        return Shapes[pattern].minOf { set -> (0 until 25).filter { set shr it and 1 == 1 }.maxOf { if (it == FREE) 0 else pos[card[it]] } } }

    fun bet(s: BingoHallState, v: Int) = if (s.live || v !in Chips) s else s.copy(bet = v)
    fun setCards(s: BingoHallState, n: Int) = if (s.live || n !in 1..4) s else s.copy(want = n)
    fun setPattern(s: BingoHallState, p: Int) = if (s.live || p !in Patterns.indices) s else s.copy(pattern = p)
    fun setAuto(s: BingoHallState, on: Boolean): BingoHallState { var n = s.copy(auto = on); if (on && s.live) n = n.copy(daubs = n.cards.map { calledMask(it, n.deck, n.called) }); return n }
    fun price(s: BingoHallState) = s.bet * s.want

    /** Buys the cards (fewer if chips are short; the house lends when not even one can be paid) and seats the hall. */
    fun start(s0: BingoHallState): BingoHallState {
        if (s0.live) return s0
        var s = s0.copy(lent = false, rounds = s0.rounds + 1); if (s.chips < s.bet) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1, lent = true)
        val n = minOf(s.want, s.chips / s.bet).coerceAtLeast(1); val r = rng(s.seed, s.rounds, 3); val rivals = Names.map { 1 + r.next(4) }
        val cards = List(n) { cardFor(s.seed, s.rounds, it) }; val pot = (n + rivals.sum()) * s.bet * POT_SHARE / 100; val deck = deckFor(s.seed, s.rounds)
        val seated = s.copy(rivals = rivals); val hallAt = rivals.mapIndexed { who, c -> List(c) { doneAt(rivalCard(seated, who, it), deck, s.pattern) } }
        return s.copy(live = true, cards = cards, daubs = List(n) { 1 shl FREE }, rivals = rivals, deck = deck, called = 0, staked = n * s.bet, chips = s.chips - n * s.bet,
            hallAt = hallAt, mineAt = cards.map { doneAt(it, deck, s.pattern) },
            pot = pot, winner = 0, winners = emptyList(), won = 0, winCards = emptyList())
    }

    /** The cards each hall player has made the pattern with, on exactly ball [n]. */
    private fun hallOn(s: BingoHallState, n: Int) = s.hallAt.map { cards -> cards.count { it == n } }
    /** Your cards whose daubs make the pattern. */
    fun claimable(s: BingoHallState) = s.cards.indices.filter { makes(s.daubs[it], s.pattern) }
    fun canClaim(s: BingoHallState) = s.live && claimable(s).isNotEmpty()

    private fun settle(s: BingoHallState, mine: List<Int>, hall: List<Int>): BingoHallState {
        val total = mine.size + hall.sum(); val share = if (total == 0) 0 else s.pot * mine.size / total; val chips = s.chips + share
        val names = hall.mapIndexedNotNull { i, k -> if (k > 0) Names[i] else null }
        return s.copy(live = false, winner = when { mine.isNotEmpty() && names.isNotEmpty() -> 3; mine.isNotEmpty() -> 1; else -> 2 }, winners = names, won = share, winCards = mine,
            chips = chips, best = maxOf(s.best, chips), bingos = s.bingos + if (mine.isNotEmpty()) 1 else 0)
    }

    /** The caller draws the next ball. With auto daub on, your cards are marked and a bingo is called for you at once. A hall bingo ends the round. */
    fun call(s0: BingoHallState): BingoHallState {
        if (!s0.live || s0.called >= s0.deck.size) return s0
        var s = s0.copy(called = s0.called + 1)
        if (s.auto) s = s.copy(daubs = s.cards.map { calledMask(it, s.deck, s.called) })
        val hall = hallOn(s, s.called)
        if (s.auto && claimable(s).isNotEmpty()) return settle(s, claimable(s), hall)
        if (hall.sum() > 0) {
            // A card of yours made it on this very ball too: you share, daubed or not.
            val mine = s.cards.indices.filter { s.mineAt[it] == s.called }
            return settle(s, mine, hall)
        }
        return s
    }
    fun canDaub(s: BingoHallState, card: Int, cell: Int) = s.live && card in s.cards.indices && cell in 0..24 && cell != FREE && s.cards[card][cell] in s.deck.take(s.called) && s.daubs[card] shr cell and 1 == 0
    fun daub(s: BingoHallState, card: Int, cell: Int) = if (!canDaub(s, card, cell)) s else s.copy(daubs = s.daubs.mapIndexed { i, m -> if (i == card) m or (1 shl cell) else m })
    /** You call bingo: the hall shares only if one of theirs made it on the same ball. */
    fun claim(s: BingoHallState): BingoHallState = if (!canClaim(s)) s else settle(s, claimable(s), hallOn(s, s.called))
    fun hallToGo(s: BingoHallState, who: Int): Int = (0 until s.rivals.getOrElse(who) { 0 }).minOfOrNull { toGo(calledMask(rivalCard(s, who, it), s.deck, s.called), s.pattern) } ?: 99

    fun reached(s: BingoHallState) = !s.endless && !s.live && s.winner != 0 && s.chips >= goal(s.level)
    fun stars(s: BingoHallState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
}
