package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * One scratch card: its design, nine symbols (by rank 0..5 on that design), the prize tier won (-1 none) and what it pays,
 * which of the nine spots are uncovered, and the foil scratched so far ([mask], one character per foil square, '1' cleared).
 */
@Serializable
data class ScratchCard(
    val design: Int, val symbols: List<Int>, val tier: Int, val prize: Int, val price: Int,
    val open: List<Boolean> = List(9) { false }, val mask: String = "", val done: Boolean = false
)

/**
 * Scratch Cards: buy a card, scratch the foil off nine spots, and three of one symbol win that symbol's prize. What a card holds is
 * settled the moment it is bought (one draw in 3000 picks the prize); scratching only shows it. The prize is added when the card
 * is fully uncovered. Every design pays back 2900 of every 3000 chips: about 97 in 100.
 */
@Serializable
data class ScratchState(
    val level: Int, val endless: Boolean = false, val seed: Long, val cards: Int = 0,
    val chips: Int = ChanceBank.START, val design: Int = 0, val card: ScratchCard? = null,
    val wins: Int = 0, val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object Scratch {
    val Names = listOf("Lucky Clover", "Cherry Gold", "Gem Rush", "Star Burst")
    val Prices = listOf(10, 25, 50, 100)
    /** Prize tiers, times the price: a symbol's rank on the card is its tier. */
    val Tiers = listOf(1, 2, 5, 10, 20, 100)
    /** How many of every 3000 cards win each tier. */
    val Odds = listOf(600, 300, 100, 50, 20, 3)
    const val GRID = 26

    fun new(level: Int, endless: Boolean, seed: Long) = ScratchState(level, endless, seed)
    fun goal(level: Int) = ChanceBank.goal(level)
    val returnToPlayer: Double get() = Odds.indices.sumOf { Odds[it] * Tiers[it] } / 3000.0
    val winChance: Double get() = Odds.sum() / 3000.0

    fun busy(s: ScratchState) = s.card != null && !s.card.done
    fun pick(s: ScratchState, design: Int) = if (busy(s)) s else s.copy(design = design.mod(Prices.size))

    /** Nine symbols: three of [tier] if it won, and never three of anything else. */
    private fun layout(tier: Int, rng: kotlin.random.Random): List<Int> {
        val cells = ArrayList<Int>()
        if (tier >= 0) repeat(3) { cells += tier }
        val count = IntArray(6); if (tier >= 0) count[tier] = 3
        while (cells.size < 9) { val k = rng.nextInt(6); if (count[k] < 2) { count[k]++; cells += k } }
        return cells.shuffled(rng)
    }

    /** Buys a card of the chosen design (a cheaper one if the chips will not stretch; the house lends if they are gone). */
    fun buy(s0: ScratchState): ScratchState {
        if (busy(s0)) return s0
        var s = s0; if (s.chips < Prices[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val design = if (Prices[s.design] <= s.chips) s.design else Prices.indices.last { Prices[it] <= s.chips }
        val price = Prices[design]; val rng = ChanceBank.rng(s.seed, s.cards)
        var roll = rng.nextInt(3000); var tier = -1
        for (k in Odds.indices) { if (roll < Odds[k]) { tier = k; break }; roll -= Odds[k] }
        val prize = if (tier >= 0) price * Tiers[tier] else 0
        return s.copy(cards = s.cards + 1, design = design, chips = s.chips - price, card = ScratchCard(design, layout(tier, rng), tier, prize, price))
    }

    /** Uncovers spot [i]; the last one finishes the card. */
    fun reveal(s: ScratchState, i: Int): ScratchState {
        val c = s.card ?: return s; if (c.done || i !in 0..8 || c.open[i]) return s
        val opened = c.copy(open = c.open.toMutableList().also { it[i] = true })
        return if (opened.open.all { it }) finish(s.copy(card = opened)) else s.copy(card = opened)
    }

    fun revealAll(s: ScratchState): ScratchState { val c = s.card ?: return s; return if (c.done) s else finish(s.copy(card = c.copy(open = List(9) { true }))) }
    fun scratched(s: ScratchState, mask: String) = s.card?.let { if (it.done) s else s.copy(card = it.copy(mask = mask)) } ?: s

    private fun finish(s: ScratchState): ScratchState {
        val c = s.card!!; val chips = s.chips + c.prize
        return s.copy(card = c.copy(done = true, mask = ""), chips = chips, wins = s.wins + if (c.prize > 0) 1 else 0, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, c.prize))
    }

    /** The three spots that won, or none. */
    fun winners(c: ScratchCard): List<Int> = if (c.tier < 0) emptyList() else c.symbols.indices.filter { c.symbols[it] == c.tier }

    fun reached(s: ScratchState) = !s.endless && !busy(s) && s.chips >= goal(s.level)
    fun stars(s: ScratchState) = ChanceBank.stars(s.loans)
}
