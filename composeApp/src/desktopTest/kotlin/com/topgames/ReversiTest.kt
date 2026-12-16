package com.topgames

import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class ReversiTest {
    private fun count(me: Long, you: Long, depth: Int, passed: Boolean = false): Long {
        if (depth == 0) return 1; var m = Reversi.moves(me, you); if (m == 0L) return if (passed) 1 else count(you, me, depth - 1, true)
        var n = 0L; while (m != 0L) { val s = m.countTrailingZeroBits(); m = m and (m - 1); val f = Reversi.flips(me, you, s); n += count(you and f.inv(), me or f or (1L shl s), depth - 1) }; return n
    }
    /** The known numbers of move sequences from the start. */
    @Test fun everyMoveIsCounted() { val b = ReversiBoard(); assertEquals(listOf(4L, 12L, 56L, 244L, 1396L, 8200L, 55092L, 390216L), (1..8).map { count(b.black, b.white, it) }) }

    private fun game(seed: Int, a: (ReversiState, ReversiBoard, Random) -> Int, b: (ReversiState, ReversiBoard, Random) -> Int): Int {
        var s = ReversiState(1, seed = seed); val rng = Random(seed)
        while (true) { val bd = Reversi.board(s.moves); if (bd.over()) return (Reversi.count(bd.black) - Reversi.count(bd.white)).compareTo(0) + 1; val all = Reversi.legal(bd); assertTrue(all.isNotEmpty(), "a side without a move must never be asked"); val m = if (bd.blackMoves) a(s, bd, rng) else b(s, bd, rng); assertTrue(m in all); s = Reversi.play(s, m); assertTrue(s.moves.size <= 60) }
    }
    /** Likes corners and edges, nothing more. */
    private fun learner(b: ReversiBoard, r: Random) = Reversi.legal(b).maxBy { s -> val x = s % 8; val y = s / 8; (if (x in listOf(0, 7) && y in listOf(0, 7)) 50 else if (x in listOf(0, 7) || y in listOf(0, 7)) 8 else 0) + r.nextInt(12) }

    @Test fun levelsRiseGently() {
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..20).sumOf { i -> if (i % 2 == 0) game(i, { _, b, r -> learner(b, r) }, { s, _, _ -> Reversi.think(s, level) }) else 2 - game(i, { s, _, _ -> Reversi.think(s, level) }, { _, b, r -> learner(b, r) }) }; println("a learner takes $pts of 40 points from level $level"); if (level == 1) assertTrue(pts >= 30) }
        for ((low, high) in listOf(1 to 5, 5 to 10, 10 to 16, 16 to 24, 24 to 36)) { val pts = (1..8).sumOf { i -> if (i % 2 == 0) game(i, { s, _, _ -> Reversi.think(s, high) }, { s, _, _ -> Reversi.think(s, low) }) else 2 - game(i, { s, _, _ -> Reversi.think(s, low) }, { s, _, _ -> Reversi.think(s, high) }) }; println("level $high takes $pts of 16 from level $low"); assertTrue(pts >= 8) }
    }
    @Test fun undoGoesBackToYourChoice() {
        var s = ReversiState(1, seed = 5); repeat(7) { s = Reversi.play(s, Reversi.think(s, 1)) }; val u = Reversi.undo(s); assertTrue(u.moves.size < 7); assertEquals(true, Reversi.board(u.moves).blackMoves); assertFalse(Reversi.canUndo(ReversiState(3, listOf(19), black = false)))
        assertEquals(s, GameSaveJson.decodeFromString(ReversiState.serializer(), GameSaveJson.encodeToString(ReversiState.serializer(), s)))
    }
}
