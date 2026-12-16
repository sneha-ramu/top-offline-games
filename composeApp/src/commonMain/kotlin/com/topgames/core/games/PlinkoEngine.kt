package com.topgames.core.games

import kotlinx.serialization.Serializable

/** One ball dropped: its number, the path it took (bit r set = right at row r), where it landed, its multiplier in tenths and its pay. */
@Serializable
data class PlinkoBall(val id: Int, val rows: Int, val risk: Int, val path: Int, val slot: Int, val tenths: Int, val bet: Int, val pay: Int)

/**
 * Plinko Drop: a ball falls through rows of pegs, going left or right at each with even chance, and lands in a slot at the bottom
 * that pays the bet times its number. Middle slots are likely and pay little; the edges are rare and pay a lot. Risk spreads the
 * numbers further apart; more rows give longer odds and bigger edges. Every table pays back about 97 in 100.
 * The path is settled in the state the moment the ball is dropped; the screen only shows it falling.
 */
@Serializable
data class PlinkoState(
    val level: Int, val endless: Boolean = false, val seed: Long, val drops: Int = 0,
    val chips: Int = ChanceBank.START, val bet: Int = 10, val risk: Int = 1, val rows: Int = 12,
    val recent: List<PlinkoBall> = emptyList(), val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0
)

object Plinko {
    val Risks = listOf("Low", "Medium", "High")
    val RowChoices = listOf(8, 10, 12, 14, 16)
    val Bets = listOf(5, 10, 25, 50, 100, 250)
    /** Slot multipliers in tenths, by risk then rows (8 to 16), edge to edge. */
    val Tables: List<List<List<Int>>> = listOf(
        listOf(
            listOf(56, 25, 13, 8, 5, 8, 13, 25, 56),
            listOf(63, 32, 17, 9, 6, 6, 9, 17, 32, 63),
            listOf(70, 38, 22, 12, 7, 5, 7, 12, 22, 38, 70),
            listOf(79, 44, 24, 14, 9, 6, 6, 9, 14, 24, 44, 79),
            listOf(88, 51, 30, 18, 11, 7, 5, 7, 11, 18, 30, 51, 88),
            listOf(99, 58, 34, 22, 13, 8, 6, 6, 8, 13, 22, 34, 58, 99),
            listOf(110, 66, 40, 25, 16, 10, 7, 5, 7, 10, 16, 25, 40, 66, 110),
            listOf(120, 75, 47, 29, 18, 12, 8, 6, 6, 8, 12, 18, 29, 47, 75, 120),
            listOf(140, 86, 54, 34, 21, 14, 10, 7, 5, 7, 10, 14, 21, 34, 54, 86, 140),
        ),
        listOf(
            listOf(130, 40, 14, 6, 2, 6, 14, 40, 130),
            listOf(180, 56, 20, 7, 4, 4, 7, 20, 56, 180),
            listOf(240, 78, 27, 11, 5, 3, 5, 11, 27, 78, 240),
            listOf(340, 110, 38, 15, 6, 4, 4, 6, 15, 38, 110, 340),
            listOf(470, 150, 54, 21, 9, 5, 2, 5, 9, 21, 54, 150, 470),
            listOf(650, 210, 74, 29, 13, 6, 3, 3, 6, 13, 29, 74, 210, 650),
            listOf(900, 290, 110, 40, 17, 8, 4, 3, 4, 8, 17, 40, 110, 290, 900),
            listOf(1250, 410, 140, 55, 23, 10, 5, 4, 4, 5, 10, 23, 55, 140, 410, 1250),
            listOf(1700, 560, 200, 75, 32, 14, 7, 4, 3, 4, 7, 14, 32, 75, 200, 560, 1700),
        ),
        listOf(
            listOf(290, 48, 10, 4, 2, 4, 10, 48, 290),
            listOf(440, 76, 17, 6, 2, 2, 6, 17, 76, 440),
            listOf(700, 120, 27, 8, 3, 2, 3, 8, 27, 120, 700),
            listOf(1100, 190, 42, 13, 4, 2, 2, 4, 13, 42, 190, 1100),
            listOf(1650, 300, 66, 18, 6, 3, 2, 3, 6, 18, 66, 300, 1650),
            listOf(2600, 470, 100, 28, 9, 4, 2, 2, 4, 9, 28, 100, 470, 2600),
            listOf(4000, 730, 160, 42, 13, 5, 3, 2, 3, 5, 13, 42, 160, 730, 4000),
            listOf(6250, 1150, 250, 63, 20, 7, 4, 2, 2, 4, 7, 20, 63, 250, 1150, 6250),
            listOf(9650, 1800, 380, 97, 29, 11, 4, 3, 2, 3, 4, 11, 29, 97, 380, 1800, 9650),
        )
    )

    fun new(level: Int, endless: Boolean, seed: Long) = PlinkoState(level, endless, seed)
    fun goal(level: Int) = ChanceBank.goal(level)
    fun table(risk: Int, rows: Int) = Tables[risk][rows - 8]
    fun label(tenths: Int) = if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"

    private fun choose(n: Int, k: Int): Double { var r = 1.0; for (i in 1..k) r = r * (n - k + i) / i; return r }
    /** Exactly what a table pays back for each chip bet. */
    fun returnToPlayer(risk: Int, rows: Int): Double = table(risk, rows).withIndex().sumOf { (k, m) -> choose(rows, k) / (1 shl rows) * m / 10.0 }
    /** How likely each slot is, edge to edge. */
    fun chance(rows: Int, k: Int) = choose(rows, k) / (1 shl rows)

    fun raise(s: PlinkoState) = s.copy(bet = Bets.firstOrNull { it > s.bet && it <= maxOf(s.chips, Bets[0]) } ?: s.bet)
    fun lower(s: PlinkoState) = s.copy(bet = Bets.lastOrNull { it < s.bet } ?: s.bet)
    fun withRisk(s: PlinkoState, risk: Int) = s.copy(risk = risk.coerceIn(0, 2))
    fun withRows(s: PlinkoState, rows: Int) = s.copy(rows = rows.coerceIn(8, 16))
    private fun fit(bet: Int, chips: Int) = if (bet <= chips) bet else Bets.lastOrNull { it <= chips } ?: Bets[0]

    /** Drops one ball; the house lends first if the chips have run out. Keeps the last 30 balls for the screen. */
    fun drop(s0: PlinkoState): PlinkoState {
        var s = s0; if (s.chips < Bets[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val bet = fit(s.bet, s.chips); val rng = ChanceBank.rng(s.seed, s.drops)
        var path = 0; for (r in 0 until s.rows) if (rng.nextBoolean()) path = path or (1 shl r)
        val slot = path.countOneBits(); val tenths = table(s.risk, s.rows)[slot]; val pay = bet * tenths / 10
        val chips = s.chips - bet + pay
        val ball = PlinkoBall(s.drops, s.rows, s.risk, path, slot, tenths, bet, pay)
        return s.copy(drops = s.drops + 1, bet = bet, chips = chips, recent = (s.recent + ball).takeLast(30), best = maxOf(s.best, chips), biggest = maxOf(s.biggest, pay))
    }

    fun reached(s: PlinkoState) = !s.endless && s.chips >= goal(s.level)
    fun stars(s: PlinkoState) = ChanceBank.stars(s.loans)
}
