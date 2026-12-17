package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.floor

enum class DiceHiLoStep { BET, RUN, LOST, CASHED }

/**
 * Dice Hi-Lo: two dice make a total from 2 to 12. Guess whether the next roll is higher or lower; the same total loses.
 * Each right guess multiplies the pot by what that guess pays (98.5% of fair odds); cash out at any time.
 * Play chips only. Several people can take turns, each with their own chips: [seat] is whose turn it is.
 */
@Serializable
data class DiceHiLoState(
    val level: Int, val endless: Boolean = false, val seed: Long, val rolls: Int = 0,
    val people: Int = 1, val seat: Int = 0, val chipsBy: List<Int> = listOf(ChanceBank.START), val loansBy: List<Int> = listOf(0),
    val stake: Int = 25, val step: DiceHiLoStep = DiceHiLoStep.BET, val dice: List<Int> = listOf(3, 4), val before: Int = 0, val guess: Int = 0,
    val streak: Int = 0, val mult: Double = 1.0, val pot: Int = 0, val trail: List<Int> = emptyList(),
    val runs: Int = 0, val best: Int = ChanceBank.START, val bestStreak: Int = 0, val goalMet: Boolean = false, val turnsBy: List<Int> = listOf(0)
) { val total get() = dice.sum(); val chips get() = chipsBy[seat]; val loans get() = loansBy[seat] }

object DiceHiLo {
    const val RETURN = .985
    val Stakes = listOf(5, 25, 100, 500)
    /** The 36 ways two dice fall, by total. */
    val Ways = (2..12).associateWith { t -> 6 - kotlin.math.abs(t - 7) }
    fun ways(total: Int, way: Int) = (if (way > 0) (total + 1..12) else (2 until total)).sumOf { Ways[it]!! }
    fun chance(total: Int, way: Int) = ways(total, way) / 36.0
    /** What a right guess multiplies the pot by: 98.5% of fair odds, rounded down to hundredths (worked in whole numbers), never less than 1.01. 0 = impossible. */
    fun pays(total: Int, way: Int): Double { val w = ways(total, way); return if (w <= 0) 0.0 else maxOf(101, (985 * 36 / w + 5) / 10) / 100.0 }

    fun goal(level: Int) = ChanceBank.goal(level)
    fun new(level: Int, endless: Boolean = false, seed: Long, people: Int = 1) = DiceHiLoState(level, endless, seed, people = people, chipsBy = List(people) { ChanceBank.START }, loansBy = List(people) { 0 }, turnsBy = List(people) { 0 })
    private fun roll(s: DiceHiLoState): Pair<List<Int>, DiceHiLoState> { val r = ChanceBank.rng(s.seed, s.rolls); return listOf(1 + r.nextInt(6), 1 + r.nextInt(6)) to s.copy(rolls = s.rolls + 1) }

    fun canStart(s: DiceHiLoState) = s.step != DiceHiLoStep.RUN
    fun stake(s: DiceHiLoState, chip: Int) = if (!canStart(s) || chip !in Stakes) s else s.copy(stake = chip)
    /** Pays the stake (the house lends 500 when you are short) and rolls the first total. */
    fun start(s0: DiceHiLoState): DiceHiLoState {
        if (!canStart(s0)) return s0
        var s = s0; if (s.chips < Stakes[0]) s = s.copy(chipsBy = s.chipsBy.put(s.seat, s.chips + ChanceBank.LOAN), loansBy = s.loansBy.put(s.seat, s.loans + 1))
        val stake = Stakes.lastOrNull { it <= minOf(s.stake, s.chips) } ?: Stakes[0]
        val (d, t) = roll(s)
        return t.copy(stake = stake, chipsBy = t.chipsBy.put(t.seat, t.chips - stake), step = DiceHiLoStep.RUN, dice = d, before = 0, guess = 0, streak = 0, mult = 1.0, pot = stake, trail = listOf(d.sum()), runs = s.runs + 1, turnsBy = t.turnsBy.put(t.seat, t.turnsBy[t.seat] + 1))
    }
    fun canGuess(s: DiceHiLoState, way: Int) = s.step == DiceHiLoStep.RUN && pays(s.total, way) > 0.0
    /** Rolls again. Right: the pot grows. Wrong or the same total: the pot is lost. */
    fun guess(s: DiceHiLoState, way: Int): DiceHiLoState {
        if (!canGuess(s, way)) return s
        val m = pays(s.total, way); val (d, t) = roll(s); val now = d.sum(); val right = if (way > 0) now > s.total else now < s.total
        val base = t.copy(dice = d, before = s.total, guess = way, trail = (s.trail + now).takeLast(14))
        if (!right) return settle(base.copy(step = DiceHiLoStep.LOST, streak = 0, pot = 0))
        val mult = s.mult * m; val streak = s.streak + 1
        return base.copy(mult = mult, pot = floor(s.stake * mult + 1e-9).toInt(), streak = streak, bestStreak = maxOf(s.bestStreak, streak))
    }
    fun canCash(s: DiceHiLoState) = s.step == DiceHiLoStep.RUN && s.streak > 0
    fun cash(s: DiceHiLoState): DiceHiLoState = if (!canCash(s)) s else settle(s.copy(chipsBy = s.chipsBy.put(s.seat, s.chips + s.pot), step = DiceHiLoStep.CASHED))
    private fun settle(s: DiceHiLoState): DiceHiLoState { val best = maxOf(s.best, s.chipsBy[0]); return s.copy(best = best, goalMet = s.goalMet || !s.endless && s.people == 1 && s.chipsBy[0] >= goal(s.level)) }
    /** After a run ends, the next person takes the dice. */
    fun pass(s: DiceHiLoState) = if (s.step == DiceHiLoStep.RUN || s.people <= 1) s else s.copy(seat = (s.seat + 1) % s.people)

    fun reached(s: DiceHiLoState) = !s.endless && s.goalMet
    fun stars(s: DiceHiLoState) = if (s.runs <= 6 && s.loans == 0) 3 else if (s.loans == 0) 2 else 1

    private fun <T> List<T>.put(i: Int, v: T) = mapIndexed { k, x -> if (k == i) v else x }
}
