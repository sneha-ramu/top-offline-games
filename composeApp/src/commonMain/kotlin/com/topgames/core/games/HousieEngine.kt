package com.topgames.core.games

import kotlinx.serialization.Serializable

/** The prizes of a game of Housie, in the order they usually fall. */
enum class HousiePrize(val words: String, val share: Int) { EARLY_FIVE("Early five", 15), TOP_LINE("Top line", 15), MIDDLE_LINE("Middle line", 15), BOTTOM_LINE("Bottom line", 15), FULL_HOUSE("Full house", 40) }

enum class HousieStep { SETUP, CALLING, OVER }

/**
 * Housie (Tambola) with 90 balls. Every ticket is 3 rows by 9 columns: 15 numbers, 5 in each row, at least one in every column,
 * column 1 holding 1-9, column 2 10-19 and so on to 80-90, each column rising from top to bottom.
 * Tickets are kept as 27 cells, row by row, 0 for a blank. The first [people] tickets belong to people at this phone, the rest to computer players.
 */
@Serializable
data class HousieState(
    val level: Int, val endless: Boolean = false, val luck: Long, val people: Int = 1, val players: Int = 3,
    val tickets: List<List<Int>> = emptyList(), val marks: List<Set<Int>> = emptyList(),
    val balls: List<Int> = emptyList(), val called: Int = 0, val step: HousieStep = HousieStep.SETUP,
    /** Who took each prize (-1 not yet), and the chips it paid. */
    val won: List<Int> = List(5) { -1 }, val paid: List<Int> = List(5) { 0 },
    val chips: List<Int> = emptyList(), val price: Int = 20, val auto: Boolean = false,
    val bogeys: List<Int> = emptyList(), val loans: Int = 0, val games: Int = 0, val gamesWon: Int = 0, val start: Int = 500, val tick: Int = 0
)

object Housie {
    const val START = 500
    fun prices() = listOf(10, 20, 50)
    fun opponents(level: Int) = (2 + (level - 1) / 2).coerceAtMost(7)
    fun new(level: Int, endless: Boolean = false, luck: Long) = HousieState(level, endless, luck, players = 1 + if (endless) 4 else opponents(level))
    fun human(s: HousieState, p: Int) = p < s.people

    // ---------- Tickets ----------

    private fun range(col: Int) = when (col) { 0 -> 1..9; 8 -> 80..90; else -> col * 10..col * 10 + 9 }

    /** A valid ticket. */
    fun ticket(r: CardRandom): List<Int> {
        while (true) {
            // How many numbers each column holds: one each, then six more spread out, at most three to a column.
            val count = IntArray(9) { 1 }; var extra = 6
            while (extra > 0) { val c = r.next(9); if (count[c] < 3) { count[c]++; extra-- } }
            // Which rows each column uses, so that every row has exactly five: columns with three first, then two, then one.
            val rows = Array(9) { BooleanArray(3) }; val inRow = IntArray(3); var ok = true
            for (c in (0 until 9).sortedByDescending { count[it] * 100 + r.next(100) }) {
                val pick = (0 until 3).sortedWith(compareBy({ inRow[it] }, { r.next(10) })).take(count[c])
                if (pick.any { inRow[it] >= 5 }) { ok = false; break }
                for (row in pick) { rows[c][row] = true; inRow[row]++ }
            }
            if (!ok || inRow.any { it != 5 }) continue
            val cells = MutableList(27) { 0 }
            for (c in 0 until 9) {
                val pool = range(c).toMutableList(); val nums = MutableList(count[c]) { val i = r.next(pool.size); pool.removeAt(i) }.sorted()
                var k = 0; for (row in 0 until 3) if (rows[c][row]) cells[row * 9 + c] = nums[k++]
            }
            return cells
        }
    }
    fun valid(t: List<Int>): Boolean {
        if (t.size != 27 || t.count { it > 0 } != 15) return false
        for (row in 0 until 3) if ((0 until 9).count { t[row * 9 + it] > 0 } != 5) return false
        for (c in 0 until 9) { val col = (0 until 3).map { t[it * 9 + c] }.filter { it > 0 }; if (col.isEmpty() || col.any { it !in range(c) } || col != col.sorted() || col.toSet().size != col.size) return false }
        return true
    }

    fun seat(s: HousieState, players: Int, people: Int) = if (s.step == HousieStep.CALLING) s else s.copy(players = players.coerceIn(2, 8), people = people.coerceIn(1, players))

    /** Buys a ticket for everyone and shuffles the balls. The house lends when you run short. */
    fun deal(s: HousieState): HousieState {
        val r = CardRandom(s.luck); var chips = if (s.chips.size == s.players) s.chips else List(s.players) { START }; var loans = s.loans
        chips = chips.mapIndexed { p, c -> if (c < s.price) { if (p == 0) loans++; c + ChanceBank.LOAN } else c }
        val start = chips[0]
        chips = chips.map { it - s.price }
        val tickets = List(s.players) { ticket(r) }; val balls = Cards.shuffled((1..90).map { Card(it) }, r.bits()).map { it.id }
        return s.copy(luck = r.state, tickets = tickets, marks = List(s.players) { emptySet() }, balls = balls, called = 0, step = HousieStep.CALLING,
            won = List(5) { -1 }, paid = List(5) { 0 }, chips = chips, bogeys = List(s.players) { 0 }, loans = loans, start = start, tick = s.tick + 1)
    }
    fun pool(s: HousieState) = s.price * s.players
    fun prize(s: HousieState, k: HousiePrize) = pool(s) * k.share / 100 + if (k == HousiePrize.FULL_HOUSE) pool(s) - HousiePrize.entries.sumOf { pool(s) * it.share / 100 } else 0
    fun calledSet(s: HousieState) = s.balls.take(s.called).toSet()
    fun last(s: HousieState) = if (s.called == 0) 0 else s.balls[s.called - 1]

    /** The next ball. With auto daub on, people's tickets are marked by themselves; computer players always mark theirs. */
    fun call(s: HousieState): HousieState {
        if (s.step != HousieStep.CALLING || s.called >= 90) return s
        val n = s.balls[s.called]
        val marks = s.marks.mapIndexed { p, m -> if (!human(s, p) || s.auto) { val i = s.tickets[p].indexOf(n); if (i >= 0) m + i else m } else m }
        return s.copy(called = s.called + 1, marks = marks, tick = s.tick + 1)
    }
    /** Marks a cell. Only a number already called can be marked; marking again takes it off. */
    fun daub(s: HousieState, p: Int, cell: Int): HousieState? {
        if (s.step != HousieStep.CALLING || cell !in 0 until 27) return null
        val n = s.tickets[p][cell]; if (n == 0) return null
        if (cell in s.marks[p]) return s.copy(marks = s.marks.put(p, s.marks[p] - cell), tick = s.tick + 1)
        if (n !in calledSet(s)) return null
        return s.copy(marks = s.marks.put(p, s.marks[p] + cell), tick = s.tick + 1)
    }

    /** Whether ticket [p]'s marks make prize [k] (marks always stand on called numbers). */
    fun has(s: HousieState, p: Int, k: HousiePrize): Boolean {
        val m = s.marks[p]; val t = s.tickets[p]
        fun line(row: Int) = (0 until 9).all { t[row * 9 + it] == 0 || row * 9 + it in m }
        return when (k) { HousiePrize.EARLY_FIVE -> m.size >= 5; HousiePrize.TOP_LINE -> line(0); HousiePrize.MIDDLE_LINE -> line(1); HousiePrize.BOTTOM_LINE -> line(2); HousiePrize.FULL_HOUSE -> m.size == 15 }
    }
    /** Prizes still open that ticket [p] could claim now. */
    fun claimable(s: HousieState, p: Int) = HousiePrize.entries.filter { s.won[it.ordinal] < 0 && has(s, p, it) }

    /** Player [p] calls out. Every open prize their ticket makes is theirs; a claim with none is a bogey and costs the ticket price. */
    fun claim(s: HousieState, p: Int): HousieState {
        if (s.step != HousieStep.CALLING) return s
        val got = claimable(s, p)
        if (got.isEmpty()) return s.copy(chips = s.chips.put(p, s.chips[p] - s.price), bogeys = s.bogeys.put(p, s.bogeys[p] + 1), tick = s.tick + 1)
        var won = s.won; var paid = s.paid; var chips = s.chips
        for (k in got) { won = won.put(k.ordinal, p); paid = paid.put(k.ordinal, prize(s, k)); chips = chips.put(p, chips[p] + prize(s, k)) }
        val t = s.copy(won = won, paid = paid, chips = chips, tick = s.tick + 1)
        return if (won[HousiePrize.FULL_HOUSE.ordinal] >= 0) t.copy(step = HousieStep.OVER, games = s.games + 1, gamesWon = s.gamesWon + if (chips[0] > s.start) 1 else 0) else t
    }
    /** All balls called and the full house never claimed: whoever holds it now is paid; otherwise the game simply ends. */
    fun finish(s: HousieState): HousieState = if (s.step == HousieStep.CALLING && s.called >= 90) s.copy(step = HousieStep.OVER, games = s.games + 1, gamesWon = s.gamesWon + if (s.chips[0] > s.start) 1 else 0) else s

    /** Prizes you need to win a level: one at first, more as the hall fills with computer players. */
    fun need(level: Int) = if (level <= 4) 1 else if (level <= 10) 2 else 3
    fun mine(s: HousieState) = s.won.count { it == 0 }
    fun youWon(s: HousieState) = s.step == HousieStep.OVER && mine(s) >= need(s.level)
    fun stars(s: HousieState) = (mine(s) - need(s.level)).let { if (it >= 2) 3 else if (it == 1) 2 else 1 }

    /** How long a computer player takes to call out, in milliseconds. */
    fun reaction(level: Int, endless: Boolean, p: Int, r: CardRandom) = (if (endless) 1500 else (2600 - level * 120).coerceAtLeast(1100)) + p * 170 + r.next(900)

    private fun <T> List<T>.put(i: Int, v: T) = mapIndexed { k, x -> if (k == i) v else x }
}
