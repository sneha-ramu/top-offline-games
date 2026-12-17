package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Lucky 777: a classic machine with three reels and one line across the middle. Each reel is a strip of 28 places, every place
 * a real symbol (no blanks, so the window is always full), and every place is equally likely, so the return is exactly what the
 * strips say. [stops] are the places on the line. The result of a spin is settled in the state the moment it starts.
 * [reels] is the strip set the stops belong to; a save from older strips is carried on with its chips and a fresh window.
 */
@Serializable
data class LuckySlotsState(
    val level: Int, val endless: Boolean = false, val seed: Long, val spins: Int = 0,
    val chips: Int = ChanceBank.START, val bet: Int = 10, val stops: List<Int> = listOf(21, 25, 13),
    val win: Int = 0, val row: Int = -1, val staked: Int = 0, val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0,
    val reels: Int = 0
)

object LuckySlots {
    const val LEMON = 0; const val CHERRY = 1; const val BELL = 2; const val BAR = 3; const val BAR3 = 4; const val STAR = 5; const val SEVEN = 6; const val PLUM = 7
    const val SYMBOLS = 8
    val Names = listOf("lemon", "cherry", "bell", "bar", "triple bar", "star", "seven", "plum")
    /** The strip set in use: saves made with other strips are brought up to date by [current]. */
    const val REELS = 2

    /** Sevens, stars and triple bars never sit next to each other, and no symbol follows itself. */
    val Strips: List<List<Int>> = listOf(
        listOf(0, 5, 7, 3, 0, 2, 0, 7, 3, 0, 4, 0, 2, 4, 2, 0, 4, 0, 7, 0, 7, 6, 1, 7, 3, 5, 7, 1),
        listOf(0, 2, 7, 1, 0, 7, 6, 0, 1, 2, 1, 3, 0, 4, 0, 4, 7, 3, 0, 7, 3, 7, 2, 0, 2, 5, 0, 7),
        listOf(7, 1, 0, 2, 7, 2, 0, 4, 7, 0, 2, 7, 0, 6, 7, 0, 3, 0, 4, 0, 5, 3, 0, 7, 4, 1, 3, 1)
    )

    /** One row of the pay table: three pictures (null where any symbol will do) and what it pays for each chip bet. */
    class Pay(val words: String, val pays: Int, val icons: List<Int?>)
    val Table = listOf(
        Pay("Three sevens", 300, listOf(SEVEN, SEVEN, SEVEN)),
        Pay("Three stars", 100, listOf(STAR, STAR, STAR)),
        Pay("Three triple bars", 50, listOf(BAR3, BAR3, BAR3)),
        Pay("Three cherries", 40, listOf(CHERRY, CHERRY, CHERRY)),
        Pay("Three bars", 25, listOf(BAR, BAR, BAR)),
        Pay("Three bells", 15, listOf(BELL, BELL, BELL)),
        Pay("Three plums", 10, listOf(PLUM, PLUM, PLUM)),
        Pay("Three lemons", 5, listOf(LEMON, LEMON, LEMON)),
        Pay("Two cherries", 5, listOf(CHERRY, CHERRY, null)),
        Pay("One cherry", 2, listOf(CHERRY, null, null))
    )
    private val ThreeRow = mapOf(SEVEN to 0, STAR to 1, BAR3 to 2, CHERRY to 3, BAR to 4, BELL to 5, PLUM to 6, LEMON to 7)

    fun new(level: Int, endless: Boolean, seed: Long) = LuckySlotsState(level, endless, seed, reels = REELS)
    fun goal(level: Int) = ChanceBank.goal(level)

    /** A save from older strips keeps its chips, bet and records; the window starts fresh. */
    fun current(s: LuckySlotsState) = if (s.reels == REELS) s else s.copy(reels = REELS, stops = LuckySlotsState(0, seed = 0).stops, win = 0, row = -1)

    fun line(stops: List<Int>) = stops.mapIndexed { i, p -> Strips[i][p.mod(Strips[i].size)] }
    /** The symbol [row] places below the line (−1 above it) on reel [i]. */
    fun at(stops: List<Int>, i: Int, row: Int) = Strips[i][(stops[i] + row).mod(Strips[i].size)]

    /** Which row of the pay table three symbols win, or -1. Cherries pay wherever they stand on the line. */
    fun row(a: Int, b: Int, c: Int): Int {
        if (a == b && b == c) return ThreeRow.getValue(a)
        return when (listOf(a, b, c).count { it == CHERRY }) { 2 -> 8; 1 -> 9; else -> -1 }
    }
    fun pays(stops: List<Int>): Pair<Int, Int> { val (a, b, c) = line(stops); val r = row(a, b, c); return r to if (r < 0) 0 else Table[r].pays }

    /** The first two reels show the same top symbol on the line: the last reel is worth watching, so it turns a little longer. */
    fun tease(stops: List<Int>): Boolean { val (a, b) = line(stops); return a == b && a in listOf(SEVEN, STAR, BAR3) }

    /** Exactly what the machine pays back for each chip bet, over every way the reels can stop. */
    val returnToPlayer: Double by lazy {
        var sum = 0L
        for (a in Strips[0]) for (b in Strips[1]) for (c in Strips[2]) { val r = row(a, b, c); if (r >= 0) sum += Table[r].pays }
        sum.toDouble() / (Strips[0].size * Strips[1].size * Strips[2].size)
    }
    /** How often a spin wins anything. */
    val hitRate: Double by lazy {
        var n = 0L
        for (a in Strips[0]) for (b in Strips[1]) for (c in Strips[2]) if (row(a, b, c) >= 0) n++
        n.toDouble() / (Strips[0].size * Strips[1].size * Strips[2].size)
    }

    fun raise(s: LuckySlotsState) = s.copy(bet = ChanceBank.raise(s.bet, s.chips))
    fun lower(s: LuckySlotsState) = s.copy(bet = ChanceBank.lower(s.bet))
    fun most(s: LuckySlotsState) = s.copy(bet = ChanceBank.fit(ChanceBank.Bets.last(), maxOf(s.chips, ChanceBank.Bets[0])))

    /** True if this spin needs a loan first. */
    fun needsLoan(s: LuckySlotsState) = s.chips < ChanceBank.Bets[0]

    /** Spins: the house lends first if the chips have run out, the bet comes off, and what the line pays goes on. */
    fun spin(s0: LuckySlotsState): LuckySlotsState {
        var s = current(s0)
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
