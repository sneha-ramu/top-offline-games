package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class ShogiTest {
    private fun count(b: ShogiBoard, depth: Int): Long { if (depth == 0) return 1; var n = 0L; for (m in b.legal()) { b.make(m); n += count(b, depth - 1); b.unmake(m) }; return n }

    /** The known numbers of move sequences from the start of shogi. */
    @Test fun everyMoveIsCounted() = assertEquals(listOf(30L, 900L, 25470L, 719731L), (1..4).map { count(ShogiBoard(), it) })

    private fun empty(): ShogiBoard { val b = ShogiBoard(); b.sq.fill(0); b.hand.fill(0); return b }
    private fun put(b: ShogiBoard, vararg p: Pair<Int, Int>): ShogiBoard { for ((s, v) in p) { b.sq[s] = v; if (v and 15 == 8) b.king[v shr 4] = s }; b.key = b.fullKey(); return b }

    @Test fun dropsFollowTheRules() {
        // A pawn in hand may not go into a column that has one of your pawns, nor on the last row.
        val b = put(empty(), 80 to 8, 0 to 8 + 16, 58 to 1); b.hand[1] = 1; b.key = b.fullKey()
        val drops = b.legal().filter { Shogi.from(it) == 82 }.map { Shogi.to(it) }
        assertTrue(drops.none { it % 9 == 4 }, "two pawns in one column"); assertTrue(drops.none { it / 9 == 0 }, "pawn on the last row"); assertTrue(drops.isNotEmpty())
        // A knight in hand may not go on the last two rows.
        val n = put(empty(), 80 to 8, 0 to 8 + 16); n.hand[3] = 1; n.key = n.fullKey(); assertTrue(n.legal().filter { Shogi.from(it) == 84 }.none { Shogi.to(it) / 9 <= 1 })
    }
    @Test fun aPawnDropMayNotMate() {
        // The dark king in the corner, boxed in by its own pieces and a light gold: a dropped pawn in front would mate, so it is not allowed.
        val b = put(empty(), 80 to 8, 0 to 8 + 16, 1 to 2 + 16, 10 to 1 + 16, 19 to 5); b.hand[1] = 1; b.key = b.fullKey()
        assertTrue(b.legal().none { Shogi.from(it) == 82 && Shogi.to(it) == 9 }, "pawn drop mate")
        // With another piece the same square mates and is fine.
        val c = put(empty(), 80 to 8, 0 to 8 + 16, 1 to 2 + 16, 10 to 1 + 16, 19 to 5); c.hand[5] = 1; c.key = c.fullKey()
        val m = c.legal().first { Shogi.from(it) == 86 && Shogi.to(it) == 9 }; c.make(m); assertFalse(c.hasLegal(), "a gold drop mates")
    }
    @Test fun promotionIsOfferedAndSometimesForced() {
        val b = put(empty(), 80 to 8, 8 to 8 + 16, 31 to 4, 9 to 1, 13 to 3 + 16)
        val silver = b.legal().filter { Shogi.from(it) == 31 && Shogi.to(it) == 22 }; assertEquals(2, silver.size, "a silver may choose")
        val pawn = b.legal().filter { Shogi.from(it) == 9 }; assertEquals(1, pawn.size); assertTrue(Shogi.promotes(pawn[0]), "a pawn on the last row must promote")
        b.make(pawn[0]); assertEquals(9, b.sq[0] and 15)
    }
    @Test fun takenPiecesGoToTheHandUnpromoted() {
        val b = put(empty(), 80 to 8, 8 to 8 + 16, 40 to 7, 13 to 15 + 16); b.side = 0; b.key = b.fullKey()
        val m = b.legal().first { Shogi.from(it) == 40 && Shogi.to(it) == 13 && !Shogi.promotes(it) }; b.make(m); assertEquals(1, b.hand[7]); b.unmake(m); assertEquals(0, b.hand[7]); assertEquals(15 + 16, b.sq[13])
    }

    /** 2 the first player wins, 1 a draw, 0 the second wins. Long games are judged by the pieces. */
    private fun game(seed: Int, a: (ShogiState) -> Int, b: (ShogiState) -> Int, cap: Int = 260): Int {
        var s = ShogiState(1, seed = seed)
        while (s.moves.size < cap) { val bd = Shogi.board(s.moves); val e = Shogi.ended(s, bd); if (e != null) return if (e != ShogiEnd.MATE) 1 else if (bd.side == 1) 2 else 0; val m = if (s.moves.size % 2 == 0) a(s) else b(s); assertTrue(m in bd.legal()); s = Shogi.play(s, m) }
        val v = Shogi.board(s.moves).value() * (if (s.moves.size % 2 == 0) 1 else -1); return if (v > 400) 2 else if (v < -400) 0 else 1
    }
    /** Takes what it can, never leaves a piece hanging on purpose, otherwise plays at random. */
    private fun learner(s: ShogiState, r: Random): Int {
        val b = Shogi.board(s.moves); val all = b.legal()
        return all.maxBy { m -> val t = Shogi.to(m); val gain = if (Shogi.from(m) < 81) ShogiBoard.worth[b.sq[t] and 15] else 0; b.make(m); val lost = if (b.attacked(t, b.side)) ShogiBoard.worth[b.sq[t] and 15] else 0; b.unmake(m); gain - lost + r.nextInt(40) }
    }

    @Test fun levelsRiseGently() {
        SearchClock.patience = 2f
        try {
            val n = 6
            for (level in listOf(1, 4)) { val pts = (1..n).sumOf { i -> val r = Random(i); if (i % 2 == 0) game(i, { learner(it, r) }, { Shogi.think(it, level) }) else 2 - game(i, { Shogi.think(it, level) }, { learner(it, r) }) }; println("a learner takes $pts of ${2 * n} points from level $level"); if (level == 1) assertTrue(pts >= 4, "level 1 is beatable") }
            for ((low, high) in listOf(1 to 4, 4 to 9, 9 to 15, 15 to 22)) { val pts = (1..n).sumOf { i -> if (i % 2 == 0) game(i, { Shogi.think(it, high) }, { Shogi.think(it, low) }) else 2 - game(i, { Shogi.think(it, low) }, { Shogi.think(it, high) }) }; println("level $high takes $pts of ${2 * n} from level $low"); assertTrue(pts >= n + 1, "level $high beats level $low") }
        } finally { SearchClock.patience = 1f }
        for (level in listOf(1, 15, 30)) { val t = System.nanoTime(); val s = (1..12).fold(ShogiState(level, seed = 4)) { x, _ -> Shogi.play(x, Shogi.think(x, 3)) }; Shogi.think(s, level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = ShogiState(1, seed = 2); repeat(5) { s = Shogi.play(s, Shogi.think(s, 2)) }; assertEquals(4, Shogi.undo(s).moves.size); assertEquals(3, Shogi.undo(s.copy(first = false)).moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(ShogiState.serializer(), GameSaveJson.encodeToString(ShogiState.serializer(), s)))
        assertEquals(Shogi.board(s.moves).key, Shogi.board(s.moves).fullKey())
    }
}

/** Opens shogi on pretend screens and takes pictures (SHOTS=dir). */
class ShogiScreenTest {
    private val g = GameCatalog500.byId("chess_bot")!!.copy(id = "shogi_board", title = "Shogi", subtitle = "Japanese chess with drops and promotion")
    private fun json(s: ShogiState) = GameSaveJson.encodeToString(ShogiState.serializer(), s)
    private fun GameScreen.hit(s: Int) { val r = duelBoard("Shogi board"); val sp = com.topgames.ui.games.ShogiSpace(r.width, false); val p = sp.mid(s); duelTap(androidx.compose.ui.geometry.Offset(r.left + p.x, r.top + p.y)) }
    private val middle by lazy { (1..40).fold(ShogiState(5, seed = 9)) { x, i -> Shogi.play(x, Shogi.think(x, if (i % 2 == 0) 12 else 3)) } }

    @Test fun start() = GameScreen("shogi", g, level = 1).use { s -> s.wait(300); s.shot("enter"); s.wait(1200); s.shot("start"); s.hit(60); s.wait(300); s.shot("chosen"); s.hit(51); s.wait(120); s.shot("slide"); repeat(50) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("shogi", g, dark, level = 5, save = json(middle)).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle); GameScreen("shogi", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("shogi", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("shogi", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("shogi", g, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1900); s.shot("guide$i") } }
    @Test fun cover() = eastCovers("shogi", g)
}
