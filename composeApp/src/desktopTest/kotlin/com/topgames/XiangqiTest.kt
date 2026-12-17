package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class XiangqiTest {
    private fun count(b: XiangqiBoard, depth: Int): Long { if (depth == 0) return 1; var n = 0L; for (m in b.legal()) { b.make(m); n += count(b, depth - 1); b.unmake(m) }; return n }

    /** The known numbers of move sequences from the start of xiangqi. */
    @Test fun everyMoveIsCounted() = assertEquals(listOf(44L, 1920L, 79666L, 3290240L), (1..4).map { count(XiangqiBoard(), it) })

    private fun empty(): XiangqiBoard { val b = XiangqiBoard(); b.sq.fill(0); return b }
    private fun put(b: XiangqiBoard, vararg p: Pair<Int, Int>): XiangqiBoard { for ((s, v) in p) { b.sq[s] = v; if (v and 7 == 7) b.general[v shr 3] = s }; b.key = b.fullKey(); return b }

    @Test fun generalsMayNotFace() {
        // Red general on e1 (85), black on d10 (3): stepping left would face the black general.
        val b = put(empty(), 85 to 7, 3 to 7 + 8); assertTrue(b.legal().none { Xiangqi.to(it) == 84 }, "facing generals")
        val c = put(empty(), 85 to 7, 3 to 7 + 8, 30 to 1 + 8); assertTrue(c.legal().any { Xiangqi.to(it) == 84 }, "a piece between makes it fine")
    }
    @Test fun cannonsJumpToTake() {
        val b = put(empty(), 85 to 7, 3 to 7 + 8, 72 to 2, 45 to 1, 18 to 3 + 8)
        val moves = b.legal().filter { Xiangqi.from(it) == 72 }.map { Xiangqi.to(it) }
        assertTrue(18 in moves, "takes over the screen"); assertTrue(45 !in moves && 27 !in moves, "cannot take or pass without a screen"); assertTrue(54 in moves && 63 in moves)
    }
    @Test fun horsesAndElephantsCanBeBlocked() {
        val b = put(empty(), 85 to 7, 3 to 7 + 8, 64 to 4, 55 to 1); val h = b.legal().filter { Xiangqi.from(it) == 64 }.map { Xiangqi.to(it) }
        assertTrue(45 !in h && 47 !in h, "the leg is blocked"); assertTrue(83 in h)
        val e = put(empty(), 85 to 7, 3 to 7 + 8, 83 to 5, 75 to 1); val em = e.legal().filter { Xiangqi.from(it) == 83 }.map { Xiangqi.to(it) }
        assertTrue(67 !in em, "the eye is blocked"); assertTrue(63 in em)
        val river = put(empty(), 85 to 7, 3 to 7 + 8, 47 to 5); assertTrue(river.legal().filter { Xiangqi.from(it) == 47 }.all { Xiangqi.to(it) / 9 >= 5 }, "elephants stay home")
    }
    @Test fun soldiersTurnAfterTheRiver() {
        val b = put(empty(), 85 to 7, 3 to 7 + 8, 58 to 1, 31 to 1); val m = b.legal()
        assertEquals(listOf(49), m.filter { Xiangqi.from(it) == 58 }.map { Xiangqi.to(it) }); assertEquals(setOf(22, 30, 32), m.filter { Xiangqi.from(it) == 31 }.map { Xiangqi.to(it) }.toSet())
    }

    private fun game(seed: Int, a: (XiangqiState) -> Int, b: (XiangqiState) -> Int, cap: Int = 240): Int {
        var s = XiangqiState(1, seed = seed)
        while (s.moves.size < cap) { val bd = Xiangqi.board(s.moves); val e = Xiangqi.ended(s, bd); if (e != null) return if (e != XiangqiEnd.MATE) 1 else if (bd.side == 1) 2 else 0; val m = if (s.moves.size % 2 == 0) a(s) else b(s); assertTrue(m in bd.legal()); s = Xiangqi.play(s, m) }
        val v = Xiangqi.board(s.moves).value() * (if (s.moves.size % 2 == 0) 1 else -1); return if (v > 350) 2 else if (v < -350) 0 else 1
    }
    private fun learner(s: XiangqiState, r: Random): Int { val b = Xiangqi.board(s.moves); return b.legal().maxBy { m -> val t = Xiangqi.to(m); val gain = XiangqiBoard.worth[b.sq[t] and 7]; b.make(m); val lost = if (b.attacked(t, b.side)) XiangqiBoard.worth[b.sq[t] and 7] else 0; b.unmake(m); gain - lost + r.nextInt(40) } }

    @Test fun levelsRiseGently() {
        SearchClock.patience = 2f
        try {
            val n = 6
            for (level in listOf(1, 4)) { val pts = (1..n).sumOf { i -> val r = Random(i); if (i % 2 == 0) game(i, { learner(it, r) }, { Xiangqi.think(it, level) }) else 2 - game(i, { Xiangqi.think(it, level) }, { learner(it, r) }) }; println("a learner takes $pts of ${2 * n} points from level $level"); if (level == 1) assertTrue(pts >= 4, "level 1 is beatable") }
            for ((low, high) in listOf(1 to 4, 4 to 9, 9 to 15, 15 to 22)) { val pts = (1..n).sumOf { i -> if (i % 2 == 0) game(i, { Xiangqi.think(it, high) }, { Xiangqi.think(it, low) }) else 2 - game(i, { Xiangqi.think(it, low) }, { Xiangqi.think(it, high) }) }; println("level $high takes $pts of ${2 * n} from level $low"); assertTrue(pts >= n + 1, "level $high beats level $low") }
        } finally { SearchClock.patience = 1f }
        for (level in listOf(1, 15, 30)) { val t = System.nanoTime(); val s = (1..12).fold(XiangqiState(level, seed = 4)) { x, _ -> Xiangqi.play(x, Xiangqi.think(x, 3)) }; Xiangqi.think(s, level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = XiangqiState(1, seed = 2); repeat(5) { s = Xiangqi.play(s, Xiangqi.think(s, 2)) }; assertEquals(4, Xiangqi.undo(s).moves.size); assertEquals(3, Xiangqi.undo(s.copy(red = false)).moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(XiangqiState.serializer(), GameSaveJson.encodeToString(XiangqiState.serializer(), s)))
        assertEquals(Xiangqi.board(s.moves).key, Xiangqi.board(s.moves).fullKey())
    }
}

class XiangqiScreenTest {
    private val g = GameCatalog500.byId("chess_bot")!!.copy(id = "xiangqi_board", title = "Xiangqi", subtitle = "Chinese chess across the river")
    private fun json(s: XiangqiState) = GameSaveJson.encodeToString(XiangqiState.serializer(), s)
    private fun GameScreen.hit(s: Int) { val r = duelBoard("Xiangqi board"); val sp = com.topgames.ui.games.XiangqiSpace(r.width, false); val p = sp.mid(s); duelTap(androidx.compose.ui.geometry.Offset(r.left + p.x, r.top + p.y)) }
    private val middle by lazy { (1..36).fold(XiangqiState(5, seed = 9)) { x, i -> Xiangqi.play(x, Xiangqi.think(x, if (i % 2 == 0) 12 else 3)) } }

    @Test fun start() = GameScreen("xiangqi", g, level = 1).use { s -> s.wait(300); s.shot("enter"); s.wait(1200); s.shot("start"); s.hit(64); s.wait(300); s.shot("chosen"); s.hit(67); s.wait(120); s.shot("slide"); repeat(50) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("xiangqi", g, dark, level = 5, save = json(middle)).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle); GameScreen("xiangqi", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("xiangqi", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("xiangqi", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("xiangqi", g, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1900); s.shot("guide$i") } }
    @Test fun cover() = eastCovers("xiangqi", g)
}
