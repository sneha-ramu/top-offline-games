package com.topgames

import com.topgames.core.*
import com.topgames.core.SugarPopEngine as E
import kotlin.random.Random
import kotlin.test.*

class SugarPopEngineTest {
    private fun board(vararg rows: String): List<SugarCandy> =
        rows.joinToString("").mapIndexed { i, ch -> SugarCandy(i + 1L, ch - '0') }

    private fun stateOf(b: List<SugarCandy>) = E.newGame(1).copy(board = b, nextUid = 1000)

    private val quiet = arrayOf("0123401", "1234012", "2340123", "3401234", "4012340", "0123401", "1234012", "2340123")

    @Test fun hintsFollowTheOrderAndStopWhenDone() {
        var game = E.newGame(2, 2)
        while (!E.isWon(game) && !E.isLost(game)) {
            val (a, b) = assertNotNull(E.hint(game))
            game = assertNotNull(E.play(game, a, b)).end
        }
        assertTrue(E.isWon(game))
        assertNull(E.hint(game))
        assertNull(E.hint(E.newGame(2).copy(movesLeft = 0)))
    }

    @Test fun newBoardsAreNeverPreMatchedAndAlwaysPlayable() {
        for (lv in 1..60) {
            val s = E.newGame(lv)
            assertEquals(E.CELLS, s.board.size)
            assertTrue(E.findMatches(s.board).hits.isEmpty(), "level $lv starts matched")
            assertNotNull(E.bestMove(s.board), "level $lv has no move")
            assertFalse(E.isWon(s)); assertFalse(E.isLost(s))
        }
    }

    @Test fun fourInARowMakesARocketUnderThePlayersFinger() {
        val b = board(*quiet).toMutableList()
        for (c in listOf(0, 1, 3)) b[E.idx(3, c)] = b[E.idx(3, c)].copy(type = 5)
        b[E.idx(4, 2)] = b[E.idx(4, 2)].copy(type = 5)
        val sw = E.swapped(b, E.idx(4, 2), E.idx(3, 2))
        val m = E.findMatches(sw, prefer = listOf(E.idx(3, 2)))
        assertEquals(E.ROW, m.spawns[E.idx(3, 2)])
    }

    @Test fun fiveMakesRainbowAndCornerMakesBomb() {
        val five = board(*quiet).toMutableList()
        for (c in 0..4) five[E.idx(3, c)] = five[E.idx(3, c)].copy(type = 5)
        assertEquals(listOf(E.RAINBOW), E.findMatches(five).spawns.values.toList())
        val corner = board(*quiet).toMutableList()
        for (c in 0..2) corner[E.idx(3, c)] = corner[E.idx(3, c)].copy(type = 5)
        for (r in 3..5) corner[E.idx(r, 0)] = corner[E.idx(r, 0)].copy(type = 5)
        assertEquals(listOf(E.BOMB), E.findMatches(corner).spawns.values.toList())
    }

    @Test fun rainbowClearsEveryCandyOfThatColour() {
        val b = board(*quiet).toMutableList()
        b[0] = SugarCandy(900, 100, E.RAINBOW)
        val target = b[1].type
        val expected = b.indices.filter { b[it].type == target }.toSet() + 0 + 1
        val move = assertNotNull(E.play(stateOf(b), 0, 1))
        val popped = move.steps.first().popped
        // After the swap the rainbow sits at 1 and the colour at 0.
        assertTrue(popped.containsAll(expected))
        assertEquals(expected.size, popped.size)
    }

    @Test fun illegalSwapChangesNothing() {
        val s = stateOf(board(*quiet))
        val bad = (0 until E.CELLS - 1).first { E.adjacent(it, it + 1) && !E.isLegal(s.board, it, it + 1) }
        assertNull(E.play(s, bad, bad + 1))
        assertNull(E.play(s, 0, 9))
    }

    @Test fun movesKeepTheBoardWholeAndReplayIdentically() {
        var s = E.newGame(9)
        repeat(20) {
            val (a, z) = E.bestMove(s.board) ?: return
            val m1 = E.play(s, a, z) ?: return
            assertEquals(m1.end, E.play(s, a, z)!!.end, "same save must always continue the same way")
            assertEquals(E.CELLS, m1.end.board.map { it.uid }.distinct().size)
            assertTrue(E.findMatches(m1.end.board).hits.isEmpty())
            assertEquals(s.movesLeft - 1, m1.end.movesLeft)
            s = m1.end
        }
    }

    @Test fun shuffleKeepsThePlayersCandies() {
        val s = E.newGame(4)
        val b = s.board.toMutableList().also { it[10] = it[10].copy(special = E.BOMB) }
        val after = E.useShuffle(s.copy(board = b))
        assertEquals(b.map { it.uid }.toSet(), after.board.map { it.uid }.toSet())
        assertEquals(1, after.board.count { it.special == E.BOMB })
        assertEquals(s.shuffles - 1, after.shuffles)
    }

    /** Casual player: usually sees the best move, sometimes just any legal one. No boosters used. */
    private fun casualWins(level: Int, seed: Int): Boolean {
        val rng = Random(seed * 37 + level)
        var s = E.newGame(level, seed = level * 1000 + seed)
        while (!E.isWon(s) && !E.isLost(s)) {
            val pick = if (rng.nextFloat() < 0.55f) {
                E.bestMove(s.board) { hits ->
                    hits.size + hits.count { it in s.jelly } * 2 + hits.count { (s.ordersLeft[s.board[it].type] ?: 0) > 0 }
                }
            } else {
                val legal = buildList {
                    for (i in 0 until E.CELLS) for (j in intArrayOf(i + 1, i + E.COLS)) if (E.isLegal(s.board, i, j)) add(i to j)
                }
                legal[rng.nextInt(legal.size)]
            }!!
            s = E.play(s, pick.first, pick.second)!!.end
        }
        return E.isWon(s)
    }

    @Test fun levelsAreFairForACasualPlayer() {
        val n = 60
        val rates = (1..30).associateWith { lv -> (0 until n).count { casualWins(lv, it) } * 100 / n }
        println("SUGAR_RATES " + rates.entries.joinToString(" ") { (lv, r) -> "$lv${E.levelFor(lv).goal.name.first()}:$r" })
        (1..3).forEach { assertTrue(rates.getValue(it) >= 80, "level $it should welcome beginners: ${rates[it]}%") }
        (4..30).forEach { assertTrue(rates.getValue(it) in 30..97, "level $it unfair or trivial: ${rates[it]}%") }
    }

    @Test fun levelsStayFairHoweverFarYouGet() {
        val n = 40
        val rates = ((31..60) + (101..106) + (501..506) + (9_996..10_001)).associateWith { lv -> (0 until n).count { casualWins(lv, it) } * 100 / n }
        println("SUGAR_FAR_RATES " + rates.entries.joinToString(" ") { (lv, r) -> "$lv${E.levelFor(lv).goal.name.first()}:$r" })
        rates.forEach { (lv, r) -> assertTrue(r in 25..99, "level $lv unfair or trivial: $r%") }
    }

    @Test fun endlessNeverStopsAndKeepsGivingGifts() {
        var s = E.newEndless(7)
        repeat(3000) { n ->
            val (a, z) = assertNotNull(E.bestMove(s.board), "stuck after $n moves")
            val next = assertNotNull(E.play(s, a, z)).end
            assertTrue(next.score > s.score)
            if (next.score / E.GIFT_EVERY > s.score / E.GIFT_EVERY) assertTrue(next.hammers > s.hammers || next.hammers == 9)
            assertFalse(E.isWon(next)); assertFalse(E.isLost(next))
            s = next
        }
        println("SUGAR_ENDLESS points per move ${s.score / 3000}")
        assertNotNull(E.hammer(s, 10)); assertNull(E.finale(s))
    }
}
