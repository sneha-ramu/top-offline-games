package com.topgames

import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class FourRowTest {
    private fun count(b: FourRowBoard, depth: Int): Long { if (depth == 0) return 1; if (b.won()) return 0; return FourRow.legal(b).sumOf { c -> val x = b.copy(); x.play(c); count(x, depth - 1) } }

    /** Nothing can end before the seventh disc, so every sequence counts until then. */
    @Test fun everyMoveIsCounted() = assertEquals((1..6).map { var p = 1L; repeat(it) { p *= 7 }; p }, (1..6).map { count(FourRowBoard(), it) })

    /** The quick bit tricks agree with a plain look at the grid on many random frames. */
    @Test fun foursAreFound() {
        val rng = Random(4)
        repeat(3000) {
            val b = FourRowBoard(); val grid = Array(7) { IntArray(6) }; var who = 1
            while (!b.over()) {
                val all = FourRow.legal(b); val c = all[rng.nextInt(all.size)]
                // Before the move: does the side to move have a four waiting in this column?
                val r = b.height(c); grid[c][r] = who; val plain = fourAt(grid, c, r, who); grid[c][r] = 0
                assertEquals(plain, b.winsAt(c), "column $c")
                grid[c][r] = who; b.play(c); assertEquals(plain, b.won()); who = 3 - who
            }
        }
    }
    private fun fourAt(g: Array<IntArray>, c: Int, r: Int, who: Int): Boolean {
        for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) { var n = 1; for (s in listOf(1, -1)) { var x = c + dx * s; var y = r + dy * s; while (x in 0..6 && y in 0..5 && g[x][y] == who) { n++; x += dx * s; y += dy * s } }; if (n >= 4) return true }
        return false
    }

    @Test fun seesWinsThreatsAndTraps() {
        // Red has three at the bottom with both ends open: any level above the first takes the win.
        val s = FourRowState(10, moves = listOf(1, 1, 2, 2, 3, 3)); assertTrue(FourRow.think(s, 10) in listOf(0, 4))
        // Gold must stop red's three.
        val t = FourRowState(10, moves = listOf(1, 6, 2, 6, 3)); assertTrue(FourRow.think(t, 10) in listOf(0, 4))
        // Two open in the bottom row: red makes three with both ends free and wins by force.
        val u = FourRowState(14, moves = listOf(2, 2, 3, 3)); val m = FourRow.think(u, 14); assertTrue(m in listOf(1, 4), "got $m")
        assertEquals(listOf(1 to 0, 2 to 0, 3 to 0, 4 to 0), FourRow.line(listOf(1, 1, 2, 2, 3, 3, 4)).sortedBy { it.first })
    }

    private fun game(seed: Int, a: (FourRowState, FourRowBoard, Random) -> Int, b: (FourRowState, FourRowBoard, Random) -> Int): Int {
        var s = FourRowState(1, seed = seed); val rng = Random(seed)
        while (true) { val bd = FourRow.board(s.moves); if (bd.won()) return if (bd.redMoves) 0 else 2; if (bd.full()) return 1; val m = if (bd.redMoves) a(s, bd, rng) else b(s, bd, rng); assertTrue(bd.canPlay(m)); s = FourRow.play(s, m) }
    }
    /** Takes a win, stops a four, and otherwise likes the middle. */
    private fun learner(b: FourRowBoard, r: Random): Int { val all = FourRow.legal(b); return all.firstOrNull { b.winsAt(it) } ?: all.firstOrNull { b.loses(it) } ?: all.maxBy { 4 - kotlin.math.abs(it - 3) + r.nextInt(5) } }

    @Test fun levelsRiseGently() {
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..20).sumOf { i -> if (i % 2 == 0) game(i, { _, b, r -> learner(b, r) }, { s, _, _ -> FourRow.think(s, level) }) else 2 - game(i, { s, _, _ -> FourRow.think(s, level) }, { _, b, r -> learner(b, r) }) }; println("a learner takes $pts of 40 points from level $level"); if (level == 1) assertTrue(pts >= 28) }
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) {
            val n = if (low < 19) 10 else 6
            val pts = (1..n).sumOf { i -> if (i % 2 == 0) game(i, { s, _, _ -> FourRow.think(s, high) }, { s, _, _ -> FourRow.think(s, low) }) else 2 - game(i, { s, _, _ -> FourRow.think(s, low) }, { s, _, _ -> FourRow.think(s, high) }) }
            println("level $high takes $pts of ${n * 2} from level $low"); assertTrue(pts > n, "level $high against $low")
        }
        for (level in listOf(1, 20, 40)) { val t = System.nanoTime(); FourRow.think(FourRowState(level, moves = listOf(3, 3, 2), seed = 3), level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = FourRowState(1, seed = 5); repeat(7) { s = FourRow.play(s, FourRow.think(s, 1)) }; val u = FourRow.undo(s); assertEquals(6, u.moves.size); assertEquals(5, FourRow.undo(s.copy(red = false)).moves.size)
        assertFalse(FourRow.canUndo(FourRowState(3, listOf(3), red = false)))
        assertEquals(s, GameSaveJson.decodeFromString(FourRowState.serializer(), GameSaveJson.encodeToString(FourRowState.serializer(), s)))
    }
}
