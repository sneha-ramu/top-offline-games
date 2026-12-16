package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Lucky 777: a classic machine with three reels and one line across the middle. Each reel is a strip of 28 places
 * (symbols with blanks between them) and every place is equally likely, so the return is exactly what the strips say.
 * [stops] are the places on the line. The result of a spin is settled in the state the moment it starts.
 */
@Serializable
data class LuckySlotsState(
    val level: Int, val endless: Boolean = false, val seed: Long, val spins: Int = 0,
    val chips: Int = ChanceBank.START, val bet: Int = 10, val stops: List<Int> = listOf(26, 10, 10),
    val win: Int = 0, val row: Int = -1, val staked: Int = 0, val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object LuckySlots {
    const val BLANK = 0; const val CHERRY = 1; const val BELL = 2; const val BAR = 3; const val BAR3 = 4; const val STAR = 5; const val SEVEN = 6
    val Names = listOf("blank", "cherry", "bell", "bar", "triple bar", "star", "seven")

    val Strips: List<List<Int>> = listOf(
        listOf(3, 0, 3, 2, 0, 4, 5, 3, 2, 0, 1, 0, 5, 0, 2, 0, 3, 0, 1, 0, 4, 0, 2, 0, 1, 0, 6, 0),
        listOf(1, 0, 5, 0, 3, 5, 1, 0, 1, 0, 3, 0, 3, 2, 0, 2, 0, 6, 0, 4, 0, 4, 0, 3, 0, 2, 0, 2),
        listOf(4, 2, 0, 3, 5, 0, 2, 0, 1, 0, 6, 0, 4, 0, 1, 3, 0, 1, 3, 0, 2, 0, 5, 0, 2, 0, 3, 0)
    )

    /** One row of the pay table: three pictures (or a rule) and what it pays for each chip bet. */
    class Pay(val words: String, val pays: Int, val icons: List<Int>)
    val Table = listOf(
        Pay("Three sevens", 250, listOf(SEVEN, SEVEN, SEVEN)),
        Pay("Three stars", 100, listOf(STAR, STAR, STAR)),
        Pay("Three triple bars", 50, listOf(BAR3, BAR3, BAR3)),
        Pay("Three cherries", 25, listOf(CHERRY, CHERRY, CHERRY)),
        Pay("Three bars", 25, listOf(BAR, BAR, BAR)),
        Pay("Three bells", 20, listOf(BELL, BELL, BELL)),
        Pay("Any three bars", 10, listOf(BAR, BAR3, BAR)),
        Pay("Two cherries", 5, listOf(CHERRY, CHERRY)),
        Pay("One cherry", 2, listOf(CHERRY))
    )

    fun new(level: Int, endless: Boolean, seed: Long) = LuckySlotsState(level, endless, seed)
    fun goal(level: Int) = ChanceBank.goal(level)

    fun line(stops: List<Int>) = stops.mapIndexed { i, p -> Strips[i][p.mod(Strips[i].size)] }

    /** Which row of the pay table three symbols win, or -1. */
    fun row(a: Int, b: Int, c: Int): Int {
        val t = listOf(a, b, c)
        if (a == b && b == c) when (a) { SEVEN -> return 0; STAR -> return 1; BAR3 -> return 2; CHERRY -> return 3; BAR -> return 4; BELL -> return 5 }
        if (t.all { it == BAR || it == BAR3 }) return 6
        return when (t.count { it == CHERRY }) { 2 -> 7; 1 -> 8; else -> -1 }
    }
    fun pays(stops: List<Int>): Pair<Int, Int> { val (a, b, c) = line(stops); val r = row(a, b, c); return r to if (r < 0) 0 else Table[r].pays }

    /** Exactly what the machine pays back for each chip bet, over every way the reels can stop. */
    val returnToPlayer: Double by lazy {
        var sum = 0L
        for (a in Strips[0]) for (b in Strips[1]) for (c in Strips[2]) { val r = row(a, b, c); if (r >= 0) sum += Table[r].pays }
        sum.toDouble() / (Strips[0].size * Strips[1].size * Strips[2].size)
    }

    fun raise(s: LuckySlotsState) = s.copy(bet = ChanceBank.raise(s.bet, s.chips))
    fun lower(s: LuckySlotsState) = s.copy(bet = ChanceBank.lower(s.bet))
    fun most(s: LuckySlotsState) = s.copy(bet = ChanceBank.fit(ChanceBank.Bets.last(), maxOf(s.chips, ChanceBank.Bets[0])))

    /** True if this spin needs a loan first. */
    fun needsLoan(s: LuckySlotsState) = s.chips < ChanceBank.Bets[0]

    /** Spins: the house lends first if the chips have run out, the bet comes off, and what the line pays goes on. */
    fun spin(s0: LuckySlotsState): LuckySlotsState {
        var s = s0
        if (needsLoan(s)) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val bet = ChanceBank.fit(s.bet, s.chips)
        val rng = ChanceBank.rng(s.seed, s.spins)
        val stops = Strips.map { rng.nextInt(it.size) }
        val (r, k) = pays(stops); val win = k * bet; val chips = s.chips - bet + win
        return s.copy(spins = s.spins + 1, bet = bet, stops = stops, win = win, row = r, staked = bet, chips = chips, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, win))
    }

    fun reached(s: LuckySlotsState) = !s.endless && s.chips >= goal(s.level)
    fun stars(s: LuckySlotsState) = ChanceBank.stars(s.loans)
}
