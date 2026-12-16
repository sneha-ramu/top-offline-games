package com.topgames.core.games

import kotlinx.serialization.Serializable

/** One winning line: which of the 10 lines, the symbol, how many from the left, and the chips it paid. */
@Serializable
data class SandsLine(val line: Int, val symbol: Int, val count: Int, val pay: Int)

/**
 * Book of Sands: five reels, three rows and 10 lines in a desert temple. The book stands in for every symbol on a line and, three or
 * more anywhere, pays by itself and opens ten free spins with one chosen symbol. In free spins that symbol spreads to fill each reel it
 * lands on and, on enough reels, pays on every line as well. Every stop is equally likely, so the return is exactly what the strips and
 * the pay table make it, and [returnToPlayer] works it out. The spin's result is settled in the state the moment it starts.
 */
@Serializable
data class SandsState(
    val level: Int, val endless: Boolean = false, val seed: Long, val spins: Int = 0,
    val chips: Int = ChanceBank.START, val bet: Int = 10, val stops: List<Int> = listOf(3, 12, 20, 6, 15),
    val lines: List<SandsLine> = emptyList(), val books: Int = 0, val bookPay: Int = 0, val win: Int = 0, val staked: Int = 0,
    val special: Int = -1, val spread: List<Int> = emptyList(), val spreadPay: Int = 0,
    val freeLeft: Int = 0, val freeBet: Int = 0, val freeWon: Int = 0, val freeTotal: Int = 0, val wasFree: Boolean = false, val started: Boolean = false,
    val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object Sands {
    const val PAPYRUS = 0; const val LOTUS = 1; const val ANKH = 2; const val JAR = 3; const val SCARAB = 4; const val CAT = 5; const val FALCON = 6; const val MASK = 7; const val EXPLORER = 8; const val BOOK = 9
    val Names = listOf("papyrus", "lotus", "ankh", "jar", "scarab", "cat", "falcon", "mask", "explorer", "book")
    val Plural = listOf("papyrus reeds", "lotus flowers", "ankhs", "jars", "scarabs", "cats", "falcons", "golden masks", "explorers", "books")
    const val FREE = 10
    val Bets = listOf(10, 20, 50, 100, 200, 500)
    const val LINES = 10

    val Strips: List<List<Int>> = listOf(
        listOf(7, 3, 1, 6, 5, 4, 7, 2, 1, 2, 8, 1, 7, 1, 4, 2, 4, 0, 6, 3, 0, 6, 1, 0, 3, 2, 0, 9, 5, 2, 4, 5, 0, 3),
        listOf(1, 0, 6, 0, 4, 3, 4, 2, 5, 1, 0, 2, 4, 3, 2, 3, 7, 7, 4, 5, 7, 9, 1, 8, 0, 2, 2, 0, 6, 1, 5, 6, 1, 3),
        listOf(5, 3, 1, 2, 3, 9, 5, 0, 4, 0, 0, 4, 1, 6, 4, 6, 0, 2, 7, 7, 7, 2, 2, 0, 3, 3, 5, 4, 1, 1, 8, 6, 2, 1),
        listOf(4, 4, 2, 0, 0, 3, 1, 0, 3, 0, 6, 0, 8, 2, 9, 2, 1, 6, 7, 2, 1, 5, 1, 5, 6, 5, 3, 3, 2, 1, 7, 4, 0, 4),
        listOf(3, 1, 0, 2, 0, 5, 5, 4, 4, 1, 0, 0, 0, 6, 8, 4, 3, 2, 2, 2, 7, 9, 4, 6, 6, 2, 1, 3, 3, 5, 1, 0, 7, 1)
    )
    /** The 10 lines: the row (0 top .. 2 bottom) on each reel. */
    val Lines: List<List<Int>> = FiveReel.Lines.take(LINES)

    /** What two, three, four and five in a row pay for each chip on one line (a tenth of the bet); 0 where nothing is paid. */
    val Pays: List<List<Int>> = listOf(
        listOf(0, 5, 25, 100), listOf(0, 5, 25, 100), listOf(0, 5, 25, 100), listOf(0, 5, 40, 150), listOf(0, 5, 40, 150),
        listOf(0, 30, 100, 750), listOf(0, 30, 100, 750), listOf(5, 40, 400, 2000), listOf(10, 100, 1000, 5000)
    )
    /** Books anywhere pay these times the whole bet: three, four, five. */
    val BookPays = listOf(2, 20, 200)
    /** The fewest in a row (or, spreading, reels) that pay. */
    fun least(sym: Int) = if (Pays[sym][0] > 0) 2 else 3

    fun new(level: Int, endless: Boolean, seed: Long) = SandsState(level, endless, seed)
    fun goal(level: Int) = ChanceBank.goal(level)

    fun at(stops: List<Int>, reel: Int, row: Int) = Strips[reel][(stops[reel] + row - 1).mod(Strips[reel].size)]
    fun shows(stops: List<Int>, reel: Int, sym: Int) = (0..2).any { at(stops, reel, it) == sym }

    /** Symbol, count and pay per line chip for five symbols in a line, or null. A line of books pays only as books. */
    fun lineWin(t: List<Int>): Triple<Int, Int, Int>? {
        val x = t.firstOrNull { it != BOOK } ?: return null
        var run = 0; for (y in t) if (y == x || y == BOOK) run++ else break
        if (run < 2) return null
        val pay = Pays[x][run - 2]; return if (pay > 0) Triple(x, run, pay) else null
    }
    fun lines(stops: List<Int>, bet: Int): List<SandsLine> = Lines.mapIndexedNotNull { i, rows ->
        lineWin(List(5) { r -> at(stops, r, rows[r]) })?.let { (sym, n, pay) -> SandsLine(i, sym, n, pay * bet / LINES) }
    }
    fun bookCount(stops: List<Int>) = (0..4).sumOf { r -> (0..2).count { at(stops, r, it) == BOOK } }
    fun bookPay(n: Int, bet: Int) = if (n >= 3) BookPays[minOf(n, 5) - 3] * bet else 0
    /** In free spins: the reels the chosen symbol fills, and what it pays across all ten lines (nothing on too few reels). */
    fun spread(stops: List<Int>, sym: Int, bet: Int): Pair<List<Int>, Int> {
        if (sym !in 0 until BOOK) return emptyList<Int>() to 0
        val reels = (0..4).filter { shows(stops, it, sym) }
        return if (reels.size < least(sym)) emptyList<Int>() to 0 else reels to Pays[sym][reels.size - 2] * bet
    }

    /** Exactly what the machine pays back for each chip bet, free spins included (about 95.6 in 100). */
    val returnToPlayer: Double by lazy { parts().let { it[0] + it[1] + it[2] * it[3] } }
    /** Lines, books, the chance of free spins on a spin, and the worth of a round of free spins, each for one chip of bet. */
    fun parts(): DoubleArray {
        val freq = Strips.map { s -> DoubleArray(10) { k -> s.count { it == k } / s.size.toDouble() } }
        var line = 0.0; val t = IntArray(5)
        fun walk(r: Int, p: Double) {
            if (p == 0.0) return
            if (r == 5) { lineWin(t.toList())?.let { line += p * it.third }; return }
            for (k in 0 until 10) { t[r] = k; walk(r + 1, p * freq[r][k]) }
        }
        walk(0, 1.0)
        fun count(q: List<Double>): DoubleArray { var d = DoubleArray(6).also { it[0] = 1.0 }; for (x in q) { val nd = DoubleArray(6); for (k in 0..5) { nd[k] += d[k] * (1 - x); if (k < 5) nd[k + 1] += d[k] * x }; d = nd }; return d }
        // Books never sit closer than three apart, so a reel shows at most one.
        val books = count(Strips.map { s -> 3.0 * s.count { it == BOOK } / s.size })
        val book = (3..5).sumOf { books[it] * BookPays[it - 3] }; val trigger = (3..5).sumOf { books[it] }
        var spread = 0.0
        for (sym in 0 until BOOK) { val d = count(Strips.map { s -> s.indices.count { st -> (-1..1).any { s[(st + it).mod(s.size)] == sym } } / s.size.toDouble() }); spread += (least(sym)..5).sumOf { d[it] * Pays[sym][it - 2] } / BOOK }
        val round = FREE * (line + book + spread) / (1 - FREE * trigger)
        return doubleArrayOf(line, book, trigger, round)
    }

    fun raise(s: SandsState) = s.copy(bet = Bets.firstOrNull { it > s.bet && it <= maxOf(s.chips, Bets[0]) } ?: s.bet)
    fun lower(s: SandsState) = s.copy(bet = Bets.lastOrNull { it < s.bet } ?: s.bet)
    private fun fit(bet: Int, chips: Int) = if (bet <= chips) bet else Bets.lastOrNull { it <= chips } ?: Bets[0]

    /**
     * One spin. Paid spins take the bet (the house lends first if the chips have run out); free spins use the bet that started them.
     * Three or more books start ten free spins with a chosen symbol, or add ten more with the same one.
     */
    fun spin(s0: SandsState): SandsState {
        var s = s0; val isFree = s.freeLeft > 0
        if (!isFree && s.chips < Bets[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val bet = if (isFree) s.freeBet else fit(s.bet, s.chips)
        val rng = ChanceBank.rng(s.seed, s.spins)
        val stops = Strips.map { rng.nextInt(it.size) }
        val lines = lines(stops, bet); val n = bookCount(stops); val bp = bookPay(n, bet); val got = n >= 3
        val special = if (isFree) s.special else if (got) rng.nextInt(BOOK) else -1
        val (fill, sp) = if (isFree) spread(stops, special, bet) else emptyList<Int>() to 0
        val win = lines.sumOf { it.pay } + bp + sp; val chips = s.chips - (if (isFree) 0 else bet) + win
        return s.copy(
            spins = s.spins + 1, bet = if (isFree) s.bet else bet, stops = stops, lines = lines, books = n, bookPay = bp, win = win, staked = if (isFree) 0 else bet, chips = chips,
            special = special, spread = fill, spreadPay = sp,
            freeLeft = (if (isFree) s.freeLeft - 1 else 0) + (if (got) FREE else 0), freeBet = if (got && !isFree) bet else s.freeBet,
            freeWon = if (isFree) s.freeWon + win else 0, freeTotal = if (got) (if (isFree) s.freeTotal + FREE else FREE) else if (isFree) s.freeTotal else 0,
            wasFree = isFree, started = got, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, win)
        )
    }

    fun reached(s: SandsState) = !s.endless && s.freeLeft == 0 && s.chips >= goal(s.level)
    fun stars(s: SandsState) = ChanceBank.stars(s.loans)
}
