package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class SlideTileTest {
    private fun run(s0: SlideTileState): SlideTileState { var s = s0; for (g in SlideTile.plan(s.n, s.cells)) s = SlideTile.press(s, g); return s }

    @Test fun everyPuzzleCanBeSolvedAndComesQuickly() {
        for (level in listOf(1, 2, 3, 6, 12, 20, 31, 50, 61, 63, 120)) {
            val runs = (0 until 6).map { k -> measureTimedValue { SlideTile.new(level, levelSeed(level, 79) + k * 23) } }
            for ((s, _) in runs) { assertTrue(SlideTile.canSolve(s.n, s.cells)); assertFalse(SlideTile.solved(s)); val e = run(s); assertTrue(SlideTile.solved(e), "level $level"); assertEquals(s.par, e.moves) }
            println("    L$level ${runs[0].value.n}x${runs[0].value.n} pic ${runs[0].value.picture}: par ${runs.map { it.value.par }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (n in 3..6) repeat(5) { val (s, t) = measureTimedValue { SlideTile.new(1, 900 + n * 10 + it, true, n, 0) }; assertTrue(SlideTile.solved(run(s))); if (it == 0) println("    endless $n: ${t.inWholeMilliseconds} ms par ${s.par}") }
        assertEquals(SlideTile.new(40, 3), SlideTile.new(40, 3))
        // Boards that can't be solved are spotted.
        assertFalse(SlideTile.canSolve(3, listOf(2, 1, 3, 4, 5, 6, 7, 8, 0))); assertFalse(SlideTile.canSolve(4, listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 15, 14, 0)))
    }

    @Test fun hintsFinishThePuzzle() {
        for (level in listOf(1, 5, 9, 15, 40, 63)) {
            var s = SlideTile.new(level, levelSeed(level, 79)); var k = 0
            while (!SlideTile.solved(s)) { val h = assertNotNull(SlideTile.hint(s)); assertTrue(h.words.length <= 80, h.words); assertTrue(SlideTile.line(s, h.at.first()).size == 1); s = SlideTile.follow(s, h); assertTrue(k++ < 3000) }
            println("    L$level hints took ${s.moves} moves, par ${s.par}")
        }
        val s = SlideTile.new(70, 5); println("    a 6x6 hint: " + measureTimedValue { SlideTile.hint(s) }.duration.inWholeMilliseconds + " ms")
    }

    @Test fun rulesUndoAndSaves() {
        val a = SlideTileState(1, 0, false, 3, 0, listOf(1, 2, 3, 4, 5, 6, 0, 7, 8), 2)
        assertEquals(listOf(7, 8), SlideTile.line(a, 8).map { a.cells[it] }); val b = SlideTile.press(a, 8); assertEquals(2, b.moves); assertTrue(SlideTile.solved(b))
        assertEquals(listOf(3), SlideTile.line(a, 3)); assertTrue(SlideTile.line(a, 4).isEmpty())
        assertEquals(a.cells, SlideTile.undo(b).cells); assertEquals(0, SlideTile.undo(b).moves); assertEquals(b, SlideTile.redo(SlideTile.undo(b)).copy(log = b.log))
        assertEquals(b.copy(log = SlideTile.restart(b).log, cells = a.cells, moves = 0), SlideTile.restart(b))
        assertEquals(b, GameSaveJson.decodeFromString(SlideTileState.serializer(), GameSaveJson.encodeToString(SlideTileState.serializer(), b)))
    }

    private fun json(s: SlideTileState) = GameSaveJson.encodeToString(SlideTileState.serializer(), s)
    private fun StepScreen.cell(s: SlideTileState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Slide board", w, h); val u = b.width / (s.n + .44f); return (b.left + (.22f + i % s.n + .5f) * u) to (b.top + (.22f + i / s.n + .5f) * u * w / h) }
    private fun nearly(s0: SlideTileState, left: Int): SlideTileState { var s = s0; val way = SlideTile.plan(s.n, s.cells); for (g in way.dropLast(left)) s = SlideTile.press(s, g); return s.copy(log = GridLog(), moves = s0.par - left) }

    @Test fun tilesOnScreen() {
        val g = GameCatalog500.byId("slide_15")!!
        for (dark in listOf(false, true)) { val level = if (dark) 31 else 12; val st = SlideTile.new(level, levelSeed(level, 79)); StepScreen("slide", g, dark, level = level).use { s ->
            s.wait(1300); s.shot("start"); val gp = SlideTile.gap(st); val far = if (gp % st.n >= 2) gp - 2 else gp + 2; val p = s.cell(st, far); s.tap(p.first, p.second); s.wait(90); s.shot("sliding"); s.wait(500); s.shot("slid")
            s.key(Key.H); s.wait(1200); s.shot("hint"); s.tap(.75f, .965f); s.wait(600) } }
        for ((level, dark) in listOf(1 to false, 13 to false, 61 to true, 63 to false)) StepScreen("slide", g, dark, level = level).use { s -> s.wait(1300); s.shot("lv$level") }
        val pic = nearly(SlideTile.new(13, levelSeed(13, 79)), 1)
        for (dark in listOf(false, true)) StepScreen("slide", g, dark, level = 13, save = json(pic)).use { s ->
            s.wait(1300); s.shot("near"); val i = SlideTile.plan(pic.n, pic.cells).first(); val p = s.cell(pic, i); s.tap(p.first, p.second); s.wait(700); s.shot("win"); s.wait(700); s.shot("win2"); if (!dark) { s.wait(2400); s.shot("won"); assertEquals(14, s.store.statsFor(g).currentLevel) } }
        val drag = SlideTile.new(20, levelSeed(20, 79)); StepScreen("slide", g, false, level = 20).use { s -> s.wait(1300); val gp = SlideTile.gap(drag); val from = if (gp % drag.n > 0) gp - 1 else gp + 1; val a = s.cell(drag, from); val b = s.cell(drag, gp); val mx = (a.first * 3 + b.first) / 4; val my = (a.second * 3 + b.second) / 4; s.press(a.first, a.second); s.move((a.first * 7 + b.first) / 8, (a.second * 7 + b.second) / 8); s.move(mx, my); s.wait(100); s.shot("drag"); s.release(mx, my); s.wait(500); s.shot("dragged") }
        StepScreen("slide", g, false, level = 1, endless = true, save = json(nearly(SlideTile.new(1, 5, true, 4, 2), 1).copy(done = 3))).use { s -> s.wait(1200); s.key(Key.H); s.wait(900); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("slide", g, false, 1280, 800, 1f, level = 40).use { it.wait(1300); it.shot("desk") }
        StepScreen("slide", g, true, 2340, 1080, 2.75f, level = 35).use { s -> s.wait(1300); s.key(Key.H); s.wait(1200); s.shot("side") }
        StepScreen("slide", g, false, 720, 1280, 2.1f, level = 63).use { it.wait(1300); it.shot("small") }
        StepScreen("slide", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
