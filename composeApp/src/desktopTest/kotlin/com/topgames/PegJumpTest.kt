package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTimedValue

class PegJumpTest {
    private val game get() = GameCatalog500.byId("slide_15")!!.copy(id = "peg_solitaire_board", title = "Peg Jump", subtitle = "Jump the pegs until only one is left")

    @Test fun classicBoardsCanBeCleared() {
        for (b in 0..2) {
            val (way, t) = measureTimedValue { PegJump.solve(b, PegJump.classicStart(b), 20_000_000) }
            println("    classic ${PegJump.BoardNames[b]} gap ${PegJump.ClassicGap[b]}: ${if (way == null) "NO" else "${way.size} jumps"} in ${t.inWholeMilliseconds} ms")
            assertNotNull(way, "classic board $b")
        }
    }

    @Test fun everyBoardCanBeClearedAndComesQuickly() {
        for (level in listOf(1, 2, 3, 4, 5, 8, 12, 15, 20, 29, 30, 41, 45, 60, 77, 120)) {
            val runs = (0 until 5).map { k -> measureTimedValue { PegJump.new(level, levelSeed(level, 101) + k * 31) } }
            for ((s, _) in runs) {
                assertFalse(PegJump.won(s)); assertTrue(PegJump.moves(s).isNotEmpty())
                assertEquals(PegJump.pegs(s), s.start.filter { it != 0 }.toSet().size, "every marble has its own number")
                val way = assertNotNull(PegJump.solve(s.board, s.cells, 5_000_000), "level $level")
                var e = s; for (m in way) e = PegJump.jump(e, m); assertTrue(PegJump.won(e))
            }
            println("    L$level ${PegJump.BoardNames[runs[0].value.board]} pegs ${runs.map { PegJump.pegs(it.value) }} classic ${runs[0].value.classic}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms")
        }
        for (size in 0..2) for (b in 0..3) repeat(3) { val s = PegJump.endless(700 + size * 50 + b * 7 + it, size, b, 3, it * 4, 0); assertNotNull(PegJump.solve(s.board, s.cells, 20_000_000), "endless $size $b") }
        assertEquals(PegJump.new(40, 3), PegJump.new(40, 3))
    }

    @Test fun hintsFinishTheBoardAndABadPlayerIsNeverStuck() {
        for (level in listOf(1, 4, 9, 16, 30, 33, 47)) {
            var s = PegJump.new(level, levelSeed(level, 101)); var k = 0
            while (!PegJump.won(s)) { val h = assertNotNull(PegJump.hint(s)); assertFalse(h.wrong, "level $level"); assertTrue(h.words.length <= 90); s = PegJump.jump(s, PegJump.jumpFor(s, h.at.first(), h.put)!!); assertTrue(k++ < 60) }
            assertEquals(1, PegJump.pegs(s)); println("    L$level cleared with hints in $k jumps")
        }
        // A careless player jumps at random; whenever no jump is left there is always undo, and the hint says so.
        val rng = Random(3); var stuckSeen = 0
        repeat(40) { n ->
            var s = PegJump.new(10 + n, levelSeed(10 + n, 101))
            while (true) { val ms = PegJump.moves(s); if (ms.isEmpty()) break; s = PegJump.jump(s, ms[rng.nextInt(ms.size)]) }
            if (!PegJump.won(s)) { stuckSeen++; assertTrue(PegJump.stuck(s)); assertTrue(s.log.canUndo); assertTrue(PegJump.hint(s)!!.wrong); assertEquals(s.start, PegJump.restart(s).cells) }
        }
        println("    random play got stuck $stuckSeen of 40 times; undo and restart were always there")
    }

    @Test fun rulesUndoAndSaves() {
        val sh = PegJump.Shapes[0]; assertEquals(33, sh.size); assertEquals(37, PegJump.Shapes[1].size); assertEquals(15, PegJump.Shapes[2].size)
        assertEquals(76, sh.lines.size); assertEquals(36, PegJump.Shapes[2].lines.size)
        val a = PegJumpState(1, false, 0, 0, List(33) { if (it == 15 || it == 14) it + 1 else 0 })
        val m = assertNotNull(PegJump.jumpFor(a, 15, 13)); assertNull(PegJump.jumpFor(a, 15, 17)); assertNull(PegJump.jumpFor(a, 14, 12))
        val b = PegJump.jump(a, m); assertEquals(16, b.cells[13]); assertEquals(0, b.cells[15]); assertTrue(PegJump.won(b)); assertEquals(listOf(15), PegJump.taken(b))
        assertEquals(a.cells, PegJump.undo(b).cells); assertEquals(emptyList(), PegJump.taken(PegJump.undo(b))); assertEquals(b.cells, PegJump.redo(PegJump.undo(b)).cells)
        assertEquals(a, PegJump.jump(a, PegJumpMove(13, 14, 15))) // a jump the rules don't allow changes nothing
        assertEquals(b, GameSaveJson.decodeFromString(PegJumpState.serializer(), GameSaveJson.encodeToString(PegJumpState.serializer(), b)))
        assertEquals(3, PegJump.stars(b)); assertEquals(2, PegJump.stars(b.copy(hints = 2))); assertEquals(1, PegJump.stars(b.copy(hints = 3)))
    }

    private fun json(s: PegJumpState) = GameSaveJson.encodeToString(PegJumpState.serializer(), s)
    /** A hole's middle as fractions of the screen. */
    private fun StepScreen.hole(s: PegJumpState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Peg board", w, h); val px = b.width * w; val tri = s.board == 2; val u = if (tri) px / 9.8f else px / 9.4f
        val sh = PegJump.Shapes[s.board]; val k = if (tri) 1.12f else 1f; val cx = px / 2; val cy = if (tri) px / 2 + u * 1.25f else px / 2
        return (b.left + (cx + sh.x[i] * u * k) / w) to (b.top + (cy + sh.y[i] * u * k) / h)
    }
    private fun nearly(s0: PegJumpState, left: Int): PegJumpState { var s = s0; val way = PegJump.solve(s.board, s.cells)!!; for (m in way.dropLast(left)) s = PegJump.jump(s, m); return s.copy(log = GridLog()) }

    @Test fun pegsOnScreen() {
        val g = game
        for (dark in listOf(false, true)) { val level = if (dark) 22 else 9; val st = PegJump.new(level, levelSeed(level, 101)); StepScreen("peg", g, dark, level = level).use { s ->
            s.wait(900); s.shot("banner"); s.wait(4000); s.shot("start")
            val m = PegJump.solve(st.board, st.cells)!!.first(); val a = s.hole(st, m.from); val b = s.hole(st, m.to)
            s.tap(a.first, a.second); s.wait(300); s.shot("picked"); s.tap(b.first, b.second); s.wait(150); s.shot("jumping"); s.wait(900); s.shot("jumped")
            s.key(Key.H); s.wait(1300); s.shot("hint"); s.tap(.75f, .965f); s.wait(900); s.shot("followed") } }
        for ((level, dark) in listOf(1 to false, 5 to false, 15 to true, 30 to false, 45 to true)) StepScreen("peg", g, dark, level = level).use { s -> s.wait(5000); s.shot("lv$level") }
        // Dragging a marble half way, then the win.
        val near = nearly(PegJump.new(12, levelSeed(12, 101)), 1)
        for (dark in listOf(false, true)) StepScreen("peg", g, dark, level = 12, save = json(near)).use { s ->
            s.wait(4800); s.shot("near"); val m = PegJump.moves(near).first { PegJump.won(PegJump.jump(near, it)) }; val a = s.hole(near, m.from); val b = s.hole(near, m.to)
            s.press(a.first, a.second); s.wait(60); s.move((a.first * 3 + b.first) / 4, (a.second * 3 + b.second) / 4); s.wait(60); s.move((a.first + b.first) / 2, (a.second + b.second) / 2); s.wait(100); s.shot("drag")
            s.move(b.first, b.second); s.wait(40); s.release(b.first, b.second); s.wait(200); s.shot("land"); s.wait(800); s.shot("win"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(g).currentLevel) } }
        // Stuck: no jumps left.
        val stuck = run { val rng = Random(9); var t: PegJumpState; do { t = PegJump.new(20, levelSeed(20, 101)); var x = t; while (true) { val ms = PegJump.moves(x); if (ms.isEmpty()) break; x = PegJump.jump(x, ms[rng.nextInt(ms.size)]) }; t = x } while (PegJump.won(t)); t }
        StepScreen("peg", g, false, level = 20, save = json(stuck)).use { s -> s.wait(5200); s.shot("stuck"); s.key(Key.H); s.wait(1200); s.shot("stuckhint") }
        StepScreen("peg", g, false, level = 1, endless = true, save = json(nearly(PegJump.endless(5, 1, 1, 2, 3, 40), 1))).use { s ->
            s.wait(4500); s.shot("endless"); s.key(Key.H); s.wait(1000); s.tap(.75f, .965f); s.wait(4800); s.shot("next"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("peg", g, false, 1280, 800, 1f, level = 30).use { it.wait(4800); it.shot("desk") }
        StepScreen("peg", g, true, 2340, 1080, 2.75f, level = 33).use { s -> s.wait(4800); s.key(Key.H); s.wait(1300); s.shot("side") }
        StepScreen("peg", g, false, 720, 1280, 2.1f, level = 27).use { it.wait(4800); it.shot("small") }
        StepScreen("peg", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
