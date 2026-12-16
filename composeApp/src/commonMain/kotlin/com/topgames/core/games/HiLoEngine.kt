package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.floor

enum class HiLoPhase { BET, RUN, LOST, CASHED }

/**
 * Higher or lower, from one pack: [shoe] says which shuffle, [next] how far it is used. When the pack runs out a new one is shuffled
 * without the card on the table ([kept]). A run starts with [stake] chips; every right guess multiplies the [pot] by what that guess paid.
 * [ladder] holds the multiplier reached after each right guess of this run.
 */
@Serializable
data class HiLoState(
    val level: Int, val endless: Boolean = false, val seed: Long, val shoe: Int = 0, val next: Int = 0, val kept: Card? = null,
    val chips: Int = HiLo.START, val stake: Int = 25, val phase: HiLoPhase = HiLoPhase.BET, val card: Card? = null, val drawn: Card? = null, val guess: Int = 0,
    val streak: Int = 0, val mult: Double = 1.0, val pot: Int = 0, val skips: Int = 0, val ladder: List<Double> = emptyList(), val trail: List<Card> = emptyList(),
    val runs: Int = 0, val loans: Int = 0, val hints: Int = 0, val best: Int = HiLo.START, val bestStreak: Int = 0, val goalMet: Boolean = false
)

object HiLo {
    const val START = 500; const val LOAN = 500; const val SKIPS = 2
    /** Of what a right guess would be fair to pay, 97 parts in 100 are paid. */
    const val RETURN = .97
    val Stakes = listOf(5, 25, 100, 500)

    /** Right guesses in a row to reach: 3 at first, slowly more, never ending. */
    fun goal(level: Int) = 3 + floor(kotlin.math.sqrt((level - 1).toDouble()) * .9).toInt()
    fun new(level: Int, endless: Boolean = false, seed: Long) = HiLoState(level, endless, seed)

    fun high(c: Card) = if (c.rank == 1) 14 else c.rank
    private fun pack(s: HiLoState) = Cards.shuffled(Cards.deck().filter { it != s.kept }, s.seed * 31 + s.shoe * 7919L)
    /** The cards still to come, in their order. */
    fun left(s: HiLoState): List<Card> = pack(s).drop(s.next)
    /** Takes the next card, shuffling a new pack when this one is used up. */
    private fun take(s: HiLoState): Pair<Card, HiLoState> {
        val t = if (left(s).isEmpty()) s.copy(shoe = s.shoe + 1, next = 0, kept = s.card) else s
        return pack(t)[t.next] to t.copy(next = t.next + 1)
    }

    /** How many of the cards left are higher, the same and lower than the one on the table. */
    fun counts(s: HiLoState): Triple<Int, Int, Int> { val c = s.card ?: return Triple(0, 0, 0); val l = left(s).ifEmpty { Cards.deck().filter { it != c } }; val h = high(c); return Triple(l.count { high(it) > h }, l.count { high(it) == h }, l.count { high(it) < h }) }
    /** Chance that guess [way] (1 higher, -1 lower) is right. Equal ranks lose. */
    fun chance(s: HiLoState, way: Int): Double { val (hi, same, lo) = counts(s); val all = hi + same + lo; return if (all == 0) 0.0 else (if (way > 0) hi else lo).toDouble() / all }
    /** What a right guess multiplies the pot by, in hundredths, rounded down. */
    fun pays(s: HiLoState, way: Int): Double { val p = chance(s, way); return if (p <= 0.0 || p >= 1.0) 0.0 else floor(RETURN / p * 100) / 100 }
    fun canGuess(s: HiLoState, way: Int) = s.phase == HiLoPhase.RUN && pays(s, way) > 1.0

    fun canStart(s: HiLoState) = s.phase != HiLoPhase.RUN
    fun stake(s: HiLoState, chip: Int) = if (!canStart(s) || chip !in Stakes) s else s.copy(stake = chip)
    fun start(s0: HiLoState): HiLoState {
        if (!canStart(s0)) return s0
        var s = if (s0.chips < Stakes[0]) s0.copy(chips = s0.chips + LOAN, loans = s0.loans + 1) else s0
        val stake = Stakes.lastOrNull { it <= minOf(s.stake, s.chips) } ?: Stakes[0]
        val (c, t) = take(s.copy(card = null)); s = t
        return s.copy(chips = s.chips - stake, stake = stake, phase = HiLoPhase.RUN, card = c, drawn = null, guess = 0, streak = 0, mult = 1.0, pot = stake, skips = 0, ladder = emptyList(), trail = listOf(c), runs = s.runs + 1)
    }
    fun guess(s: HiLoState, way: Int): HiLoState {
        if (!canGuess(s, way)) return s
        val m = pays(s, way); val (c, t) = take(s); val before = high(s.card!!); val right = if (way > 0) high(c) > before else high(c) < before
        if (!right) return t.copy(phase = HiLoPhase.LOST, drawn = c, guess = way, pot = 0, trail = (s.trail + c).takeLast(12))
        val mult = s.mult * m; val pot = floor(s.stake * mult + 1e-9).toInt(); val streak = s.streak + 1
        val r = t.copy(card = c, drawn = c, guess = way, streak = streak, mult = mult, pot = pot, ladder = s.ladder + mult, trail = (s.trail + c).takeLast(12), bestStreak = maxOf(s.bestStreak, streak))
        return if (!s.endless && streak >= goal(s.level)) cash(r).copy(goalMet = true) else r
    }
    /** Two skips a run, and always one when neither guess could win. */
    fun canSkip(s: HiLoState) = s.phase == HiLoPhase.RUN && (s.skips < SKIPS || !canGuess(s, 1) && !canGuess(s, -1))
    /** A new card in place of this one, for nothing. Two per run. */
    fun skip(s: HiLoState): HiLoState { if (!canSkip(s)) return s; val (c, t) = take(s); return t.copy(card = c, drawn = null, skips = if (s.skips < SKIPS) s.skips + 1 else s.skips, trail = (s.trail + c).takeLast(12)) }
    fun canCash(s: HiLoState) = s.phase == HiLoPhase.RUN && s.streak > 0
    fun cash(s: HiLoState): HiLoState { if (!canCash(s)) return s; val chips = s.chips + s.pot; return s.copy(chips = chips, phase = HiLoPhase.CASHED, best = maxOf(s.best, chips)) }

    fun reached(s: HiLoState) = !s.endless && s.goalMet
    fun stars(s: HiLoState) = if (s.runs <= 3 && s.loans == 0) 3 else if (s.loans == 0) 2 else 1
    /** The likelier way, for the hint: 1 higher, -1 lower. */
    fun advice(s: HiLoState) = if (chance(s, 1) >= chance(s, -1)) 1 else -1
}
