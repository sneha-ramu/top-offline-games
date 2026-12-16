package com.topgames.core.games

import kotlinx.serialization.Serializable

/** One winning line: which of the 20 lines, the symbol, how many in a row from the left, and the chips it paid. */
@Serializable
data class FiveReelLine(val line: Int, val symbol: Int, val count: Int, val pay: Int)

/**
 * Five Reel Spin: five reels, three rows and 20 lines that always play. Lines pay from the left reel; a wild stands in for any
 * symbol but the bonus star. Three or more bonus stars anywhere pay by themselves and start ten free spins where every win counts
 * double. Every stop of every reel is equally likely, so the return is exactly what the strips and the pay table say.
 * The spin's result is settled in the state the moment it starts.
 */
@Serializable
data class FiveReelState(
    val level: Int, val endless: Boolean = false, val seed: Long, val spins: Int = 0,
    val chips: Int = ChanceBank.START, val bet: Int = 20, val stops: List<Int> = listOf(1, 8, 4, 12, 16),
    val lines: List<FiveReelLine> = emptyList(), val stars: Int = 0, val starPay: Int = 0, val win: Int = 0, val staked: Int = 0,
    val freeLeft: Int = 0, val freeBet: Int = 0, val freeWon: Int = 0, val freeTotal: Int = 0, val wasFree: Boolean = false, val started: Boolean = false,
    val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object FiveReel {
    const val CHERRY = 0; const val LEMON = 1; const val PLUM = 2; const val MELON = 3; const val EMERALD = 4; const val SAPPHIRE = 5; const val RUBY = 6; const val DIAMOND = 7; const val WILD = 8; const val STAR = 9
    val Names = listOf("cherry", "lemon", "plum", "melon", "emerald", "sapphire", "ruby", "diamond", "wild", "bonus star")
    const val FREE = 10; const val DOUBLE = 2
    val Bets = listOf(20, 40, 60, 100, 200, 400)

    val Strips: List<List<Int>> = listOf(
        listOf(2, 0, 5, 0, 1, 9, 0, 4, 0, 1, 5, 2, 0, 3, 1, 3, 7, 1, 6, 4, 2, 1, 2, 1, 3, 2, 1, 3, 4, 0),
        listOf(8, 3, 1, 2, 0, 9, 1, 2, 0, 4, 5, 3, 1, 5, 0, 8, 7, 2, 1, 3, 0, 6, 2, 0, 2, 1, 0, 4, 1, 3),
        listOf(1, 2, 0, 1, 5, 9, 0, 1, 7, 0, 2, 6, 3, 1, 8, 3, 2, 3, 5, 4, 0, 1, 3, 0, 2, 8, 1, 4, 0, 2),
        listOf(0, 1, 3, 4, 9, 0, 4, 1, 5, 3, 0, 2, 6, 0, 8, 1, 3, 7, 8, 5, 2, 1, 2, 3, 2, 1, 0, 1, 0, 2),
        listOf(5, 2, 1, 0, 6, 1, 2, 3, 0, 1, 0, 2, 0, 4, 3, 2, 9, 1, 0, 4, 0, 1, 3, 5, 3, 1, 7, 4, 1, 2)
    )

    /** The 20 lines: the row (0 top .. 2 bottom) on each reel. */
    val Lines: List<List<Int>> = listOf(
        listOf(1, 1, 1, 1, 1), listOf(0, 0, 0, 0, 0), listOf(2, 2, 2, 2, 2), listOf(0, 1, 2, 1, 0), listOf(2, 1, 0, 1, 2),
        listOf(0, 0, 1, 2, 2), listOf(2, 2, 1, 0, 0), listOf(1, 0, 0, 0, 1), listOf(1, 2, 2, 2, 1), listOf(1, 0, 1, 2, 1),
        listOf(1, 2, 1, 0, 1), listOf(0, 1, 0, 1, 0), listOf(2, 1, 2, 1, 2), listOf(0, 1, 1, 1, 0), listOf(2, 1, 1, 1, 2),
        listOf(1, 1, 0, 1, 1), listOf(1, 1, 2, 1, 1), listOf(0, 2, 0, 2, 0), listOf(2, 0, 2, 0, 2), listOf(0, 2, 2, 2, 0)
    )

    /** What three, four and five in a row pay, for each chip on one line (a twentieth of the bet). */
    val Pays: List<List<Int>> = listOf(
        listOf(5, 25, 75), listOf(5, 20, 75), listOf(10, 30, 100), listOf(15, 40, 125),
        listOf(20, 60, 200), listOf(25, 75, 250), listOf(40, 125, 500), listOf(50, 250, 1000)
    )
    /** Bonus stars anywhere pay these times the whole bet: three, four, five. */
    val StarPays = listOf(2, 10, 50)

    fun new(level: Int, endless: Boolean, seed: Long) = FiveReelState(level, endless, seed)
    fun goal(level: Int) = ChanceBank.goal(level)

    /** The symbol on [reel] at [row] for these stops. */
    fun at(stops: List<Int>, reel: Int, row: Int) = Strips[reel][(stops[reel] + row - 1).mod(Strips[reel].size)]
    fun grid(stops: List<Int>) = List(5) { r -> List(3) { at(stops, r, it) } }

    /** What five symbols in a line pay per line chip, and the symbol and count, or null. */
    fun lineWin(t: List<Int>): Triple<Int, Int, Int>? {
        val x = t.firstOrNull { it != WILD } ?: return null
        if (x == STAR) return null
        var run = 0; for (y in t) if (y == x || y == WILD) run++ else break
        if (run < 3 || t[0] == STAR) return null
        return Triple(x, run, Pays[x][run - 3])
    }

    /** Every line that wins for [stops], each paying [bet]/20 per line chip, times [k]. */
    fun lines(stops: List<Int>, bet: Int, k: Int = 1): List<FiveReelLine> = Lines.mapIndexedNotNull { i, rows ->
        lineWin(List(5) { r -> at(stops, r, rows[r]) })?.let { (sym, n, pay) -> FiveReelLine(i, sym, n, pay * bet * k / 20) }
    }
    fun starCount(stops: List<Int>) = (0..4).sumOf { r -> (0..2).count { at(stops, r, it) == STAR } }
    fun starPay(n: Int, bet: Int, k: Int = 1) = if (n >= 3) StarPays[minOf(n, 5) - 3] * bet * k else 0

    /** Exactly what the machine pays back for each chip bet, free spins included. */
    val returnToPlayer: Double by lazy {
        val freq = Strips.map { s -> DoubleArray(10) { k -> s.count { it == k } / s.size.toDouble() } }
        var line = 0.0
        val t = IntArray(5)
        fun walk(r: Int, p: Double) {
            if (p == 0.0) return
            if (r == 5) { lineWin(t.toList())?.let { line += p * it.third }; return }
            for (k in 0 until 10) { t[r] = k; walk(r + 1, p * freq[r][k]) }
        }
        walk(0, 1.0)
        // Stars: each reel shows its one star in three of its stops.
        var dist = DoubleArray(6).also { it[0] = 1.0 }
        for (s in Strips) { val q = 3.0 * s.count { it == STAR } / s.size; val nd = DoubleArray(6); for (k in 0..5) { nd[k] += dist[k] * (1 - q); if (k < 5) nd[k + 1] += dist[k] * q }; dist = nd }
        val star = (3..5).sumOf { dist[it] * StarPays[it - 3] }; val trigger = (3..5).sumOf { dist[it] }
        val free = FREE * DOUBLE * (line + star) / (1 - FREE * trigger)
        line + star + trigger * free
    }

    fun raise(s: FiveReelState) = s.copy(bet = Bets.firstOrNull { it > s.bet && it <= maxOf(s.chips, Bets[0]) } ?: s.bet)
    fun lower(s: FiveReelState) = s.copy(bet = Bets.lastOrNull { it < s.bet } ?: s.bet)
    private fun fit(bet: Int, chips: Int) = if (bet <= chips) bet else Bets.lastOrNull { it <= chips } ?: Bets[0]

    /** True while free spins are waiting. */
    fun free(s: FiveReelState) = s.freeLeft > 0

    /**
     * One spin. Paid spins take the bet (the house lends first if the chips have run out); free spins use the bet that
     * started them, cost nothing and pay double. Three or more stars give ten more free spins.
     */
    fun spin(s0: FiveReelState): FiveReelState {
        var s = s0
        val isFree = s.freeLeft > 0
        if (!isFree && s.chips < Bets[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val bet = if (isFree) s.freeBet else fit(s.bet, s.chips); val k = if (isFree) DOUBLE else 1
        val rng = ChanceBank.rng(s.seed, s.spins)
        val stops = Strips.map { rng.nextInt(it.size) }
        val lines = lines(stops, bet, k); val n = starCount(stops); val sp = starPay(n, bet, k); val win = lines.sumOf { it.pay } + sp
        val chips = s.chips - (if (isFree) 0 else bet) + win; val got = n >= 3
        return s.copy(
            spins = s.spins + 1, bet = if (isFree) s.bet else bet, stops = stops, lines = lines, stars = n, starPay = sp, win = win, staked = if (isFree) 0 else bet, chips = chips,
            freeLeft = (if (isFree) s.freeLeft - 1 else 0) + (if (got) FREE else 0), freeBet = if (got && !isFree) bet else s.freeBet,
            freeWon = if (isFree) s.freeWon + win else 0, freeTotal = if (got) (if (isFree) s.freeTotal + FREE else FREE) else if (isFree) s.freeTotal else 0,
            wasFree = isFree, started = got, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, win)
        )
    }

    fun reached(s: FiveReelState) = !s.endless && s.freeLeft == 0 && s.chips >= goal(s.level)
    fun stars(s: FiveReelState) = ChanceBank.stars(s.loans)
}
