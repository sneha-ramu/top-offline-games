package com.topgames

import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class ChessTest {
    private fun count(b: ChessBoard, depth: Int): Long { if (depth == 0) return 1; val buf = IntArray(256); val n = b.moves(buf, 0); var sum = 0L; for (i in 0 until n) if (b.make(buf[i])) { sum += count(b, depth - 1); b.back() }; return sum }
    private fun at(fen: String) = ChessBoard().also { it.setUp(fen) }
    private fun line(text: String) = text.split(" ").map { m -> (m[0] - 'a') + (m[1] - '1') * 8 + ((m[2] - 'a') + (m[3] - '1') * 8) * 64 }

    @Test fun everyMoveIsCounted() {
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        assertEquals(listOf(20L, 400L, 8902L, 197281L), (1..4).map { count(ChessBoard(), it) }); assertEquals(197281L, count(at(start), 4))
        val busy = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        assertEquals(listOf(48L, 2039L, 97862L), (1..3).map { count(at(busy), it) })
        assertEquals(listOf(14L, 191L, 2812L, 43238L, 674624L), (1..5).map { count(at("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"), it) })
        assertEquals(listOf(6L, 264L, 9467L, 422333L), (1..4).map { count(at("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"), it) })
        assertEquals(listOf(44L, 1486L, 62379L), (1..3).map { count(at("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"), it) })
    }

    @Test fun takingBackRestoresEverything() {
        val b = ChessBoard(); val rng = Random(4); val keys = ArrayList<Long>(); val values = ArrayList<Int>()
        repeat(300) { val l = ChessMind.legal(b); if (l.isEmpty()) return@repeat; keys += b.key; values += b.value(); b.make(l[rng.nextInt(l.size)]) }
        for (i in keys.indices.reversed()) { b.back(); assertEquals(keys[i], b.key); assertEquals(values[i], b.value()) }
        assertEquals(Chess.squares(ChessBoard()), Chess.squares(b))
    }

    @Test fun gamesEndTheRightWay() {
        assertEquals(ChessEnd.MATE, Chess.ended(Chess.board(line("f2f3 e7e5 g2g4 d8h4"))))
        assertEquals(ChessEnd.STALEMATE, Chess.ended(at("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")))
        for (f in listOf("8/8/4k3/8/8/3K4/8/8 w - - 0 1", "8/8/4k3/8/8/3KN3/8/8 w - - 0 1", "8/8/4kb2/8/8/3KB3/8/8 w - - 0 1")) assertEquals(ChessEnd.MATERIAL, Chess.ended(at(f)), f)
        assertNull(Chess.ended(at("8/8/4k1b1/8/8/3KB3/8/8 w - - 0 1")), "bishops on different colours can still mate")
        assertNull(Chess.ended(at("8/8/4k3/8/8/3KP3/8/8 w - - 0 1"))); assertEquals(ChessEnd.FIFTY, Chess.ended(at("8/8/4k3/8/8/3KR3/8/8 w - - 100 90")))
        val shuffle = "g1f3 g8f6 f3g1 f6g8 g1f3 g8f6 f3g1 f6g8"; assertEquals(ChessEnd.REPETITION, Chess.ended(Chess.board(line(shuffle)))); assertNull(Chess.ended(Chess.board(line(shuffle).dropLast(1))))
        // A pawn that stepped two squares with nobody next to it changes nothing for the repetition rule.
        assertEquals(ChessEnd.REPETITION, Chess.ended(Chess.board(line("e2e4 b8c6 g1f3 c6b8 f3g1 b8c6 g1f3 c6b8 f3g1"))))
    }

    @Test fun bookLinesAreLegal() = ChessBook.allLines.forEach { l -> l.indices.forEach { i -> assertTrue(l[i] in Chess.legal(Chess.board(l.take(i))), "${l.take(i + 1).map { Chess.squareName(it % 64) + Chess.squareName(it / 64) }}") } }

    @Test fun findsMatesAndWinsPieces() {
        fun best(fen: String, ms: Int = 900): String { val b = at(fen); val m = ChessMind(b, SearchClock(ms)).also { it.limit = ms.toLong() }.best(30); return "abcdefgh"[m and 7].toString() + ((m shr 4 and 7) + 1) + "abcdefgh"[(m shr 7) and 7] + ((m shr 11 and 7) + 1) }
        assertEquals("h5f7", best("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"))
        assertEquals("a1a8", best("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1"))
        assertEquals("d1d8", best("3r2k1/5ppp/8/8/8/8/5PPP/3RR1K1 w - - 0 1"))
        // A well-known mate in three moves.
        assertEquals("g3g6", best("2rr3k/pp3pp1/1nnqbN1p/3pN3/2pP4/2P3Q1/PPB4P/R4RK1 w - - 0 1", 4000))
        val b = ChessBoard(); val mind = ChessMind(b, SearchClock(1000)).also { it.limit = 100000 }; mind.best(40); println("search: ${mind.nodes} places in 1 s, depth ${mind.depthDone}")
    }

    /** Takes what hangs, otherwise moves at random: a person who has just learned the rules. */
    private fun learner(b: ChessBoard, rng: Random): Int { val l = ChessMind.legal(b); val good = ChessMind(b, SearchClock(400)).all(2, true); return if (rng.nextFloat() < .25f) l[rng.nextInt(l.size)] else good.maxBy { it.second + rng.nextInt(90) }.first }
    private fun flat(m: Int) = ((m and 127) shr 4) * 8 + (m and 7) + ((((m shr 7) and 127) shr 4) * 8 + ((m shr 7) and 7)) * 64 + (m shr 14) * 4096
    /** 2 the first player wins, 1 a draw, 0 the second wins. */
    private fun game(seed: Int, a: (ChessState, ChessBoard, Random) -> Int, b: (ChessState, ChessBoard, Random) -> Int): Int {
        var s = ChessState(1, seed = seed); val rng = Random(seed)
        while (s.moves.size < 240) { val bd = Chess.board(s.moves); val e = Chess.ended(bd); if (e != null) return if (e != ChessEnd.MATE) 1 else if (s.moves.size % 2 == 1) 2 else 0; val m = if (s.moves.size % 2 == 0) a(s, bd, rng) else b(s, bd, rng); assertTrue(m in Chess.legal(bd)); s = Chess.play(s, m) }
        val v = Chess.board(s.moves).value() * (if (s.moves.size % 2 == 0) 1 else -1); return if (v > 250) 2 else if (v < -250) 0 else 1
    }

    @Test fun levelsRiseGently() {
        val n = 10
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..n).sumOf { i -> if (i % 2 == 0) game(i, { _, b, r -> flat(learner(b, r)) }, { s, _, _ -> Chess.think(s, level) }) else 2 - game(i, { s, _, _ -> Chess.think(s, level) }, { _, b, r -> flat(learner(b, r)) }) }; println("a learner takes $pts of ${2 * n} points from level $level"); if (level == 1) assertTrue(pts >= 15) }
        for ((low, high) in listOf(1 to 5, 5 to 10, 10 to 16, 16 to 24, 24 to 34)) { val pts = (1..6).sumOf { i -> if (i % 2 == 0) game(i, { s, _, _ -> Chess.think(s, high) }, { s, _, _ -> Chess.think(s, low) }) else 2 - game(i, { s, _, _ -> Chess.think(s, low) }, { s, _, _ -> Chess.think(s, high) }) }; println("level $high takes $pts of 12 from level $low"); assertTrue(pts >= 7) }
        for (level in listOf(1, 15, 30, 60)) { val t = System.nanoTime(); repeat(3) { Chess.think(ChessState(level, line("e2e4 a7a6 d2d4 b7b5 g1f3 c8b7 f1d3"), seed = it)) }; println("level $level answers in ${(System.nanoTime() - t) / 3_000_000} ms") }
    }

    @Test fun undoTakesBackAWholeTurn() {
        val s = ChessState(1, line("e2e4 e7e5 g1f3")); assertEquals(line("e2e4 e7e5"), Chess.undo(s).moves); assertEquals(emptyList(), Chess.undo(s.copy(moves = line("e2e4 e7e5"))).moves)
        val black = ChessState(3, line("e2e4 e7e5 g1f3"), white = false); assertEquals(line("e2e4"), Chess.undo(black).moves); assertFalse(Chess.canUndo(black.copy(moves = line("e2e4"))))
        assertEquals(s, GameSaveJson.decodeFromString(ChessState.serializer(), GameSaveJson.encodeToString(ChessState.serializer(), s)))
    }
}
