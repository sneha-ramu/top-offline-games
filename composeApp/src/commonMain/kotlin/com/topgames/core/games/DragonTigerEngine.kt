package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Dragon Tiger from an eight-pack shoe: one card to the Dragon, one to the Tiger, the higher wins (aces low, kings high).
 * [bets] are on Dragon, Tiger and Tie. A tie pays eight to one, and Dragon and Tiger bets get half back.
 */
@Serializable
data class DragonTigerState(
    val level: Int, val endless: Boolean = false, val seed: Long, val shoe: Int = 0, val next: Int = 0,
    val chips: Int = DragonTiger.START, val chip: Int = 25, val bets: List<Int> = listOf(0, 0, 0), val last: List<Int> = listOf(0, 0, 0),
    val dealt: Boolean = false, val dragon: Card? = null, val tiger: Card? = null, val winner: Int = -1, val won: Int = 0, val staked: Int = 0,
    val road: List<Int> = emptyList(), val hands: Int = 0, val loans: Int = 0, val best: Int = DragonTiger.START, val shuffled: Boolean = false
)

object DragonTiger {
    const val START = 500; const val LOAN = 500; const val PACKS = 8
    const val DRAGON = 0; const val TIGER = 1; const val TIE = 2
    val Chips = listOf(5, 25, 100, 500)
    val Names = listOf("Dragon", "Tiger", "Tie")

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = DragonTigerState(level, endless, seed)

    fun winner(d: Card, t: Card) = if (d.rank > t.rank) DRAGON else if (t.rank > d.rank) TIGER else TIE
    /** What a bet brings back in all, stake included. */
    fun back(spot: Int, amount: Int, winner: Int) = when {
        amount == 0 -> 0
        winner == TIE -> if (spot == TIE) amount * 9 else amount / 2
        spot == winner -> amount * 2
        else -> 0
    }

    private fun shoe(s: DragonTigerState) = Cards.shuffled(Cards.deck(PACKS), s.seed * 37 + s.shoe * 7919L)
    fun left(s: DragonTigerState) = PACKS * 52 - 16 - s.next

    fun chip(s: DragonTigerState, v: Int) = if (v !in Chips) s else s.copy(chip = v)
    private fun open(s: DragonTigerState) = if (s.dealt) s.copy(dealt = false, dragon = null, tiger = null, winner = -1, won = 0, staked = 0, shuffled = false) else s
    fun place(s0: DragonTigerState, spot: Int): DragonTigerState {
        var s = open(s0); if (spot !in 0..2) return s
        if (s.chips < Chips[0] && s.bets.sum() == 0) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1)
        val room = s.chips - s.bets.sum(); val add = Chips.lastOrNull { it <= minOf(s.chip, room) } ?: return s
        return s.copy(bets = s.bets.mapIndexed { i, b -> if (i == spot) b + add else b })
    }
    fun clear(s: DragonTigerState) = open(s).copy(bets = listOf(0, 0, 0))
    fun canRebet(s: DragonTigerState) = s.last.sum() > 0 && open(s).bets.sum() == 0
    fun rebet(s0: DragonTigerState): DragonTigerState { var s = open(s0); if (!canRebet(s0)) return s; if (s.chips < s.last.sum() && s.chips < Chips[0]) s = s.copy(chips = s.chips + LOAN, loans = s.loans + 1); return if (s.chips >= s.last.sum()) s.copy(bets = s.last) else s }
    fun canDeal(s: DragonTigerState) = !s.dealt && s.bets.sum() in 1..s.chips

    fun deal(s0: DragonTigerState): DragonTigerState {
        if (!canDeal(s0)) return s0
        var s = s0; var fresh = false
        if (left(s) < 2) { s = s.copy(shoe = s.shoe + 1, next = 0); fresh = true }
        val two = shoe(s).drop(s.next).take(2); val w = winner(two[0], two[1])
        val staked = s.bets.sum(); val back = (0..2).sumOf { back(it, s.bets[it], w) }; val chips = s.chips - staked + back
        return s.copy(next = s.next + 2, dealt = true, dragon = two[0], tiger = two[1], winner = w, won = back, staked = staked, chips = chips, last = s.bets, bets = listOf(0, 0, 0),
            road = (s.road + w).takeLast(72), hands = s.hands + 1, best = maxOf(s.best, chips), shuffled = fresh)
    }

    fun reached(s: DragonTigerState) = !s.endless && s.dealt && s.chips >= goal(s.level)
    fun stars(s: DragonTigerState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }
}
