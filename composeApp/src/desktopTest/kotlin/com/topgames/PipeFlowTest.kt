package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class PipeFlowTest {
    private fun solvedState(s: PipeFlowState) = s.copy(cells = List(s.cells.size) { 0 })

    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(3) { PipeFlow.new(60, it + 1) }
        for (level in listOf(1, 4, 12, 25, 40, 61, 63, 91, 92, 150)) {
            val runs = (0 until 6).map { k -> measureTimedValue { PipeFlow.new(level, levelSeed(level, 73) + k * 19) } }
            for ((s, _) in runs) {
                assertEquals(1, PipeFlow.count(s.n, s.wrap, s.answer, 2), "level $level"); assertTrue(PipeFlow.solved(solvedState(s))); assertFalse(PipeFlow.solved(s))
                assertTrue(s.answer.all { it.countOneBits() in 1..3 }); assertEquals(s.par, s.cells.indices.sumOf { PipeFlow.need(s, it) })
            }
            println("    L$level ${runs[0].value.n}x${runs[0].value.n}${if (runs[0].value.wrap) " wrap" else ""}: par ${runs.map { it.value.par }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (n in 4..9) for (w in listOf(false, true)) { val (s, t) = measureTimedValue { PipeFlow.new(1, 400 + n, true, n, w) }; assertEquals(1, PipeFlow.count(n, w, s.answer, 2)); println("    endless $n${if (w) " wrap" else ""}: ${t.inWholeMilliseconds} ms") }
        assertEquals(PipeFlow.new(30, 3), PipeFlow.new(30, 3))
    }

    @Test fun hintsFinishTheBoardInPar() {
        val kinds = HashMap<String, Int>()
        for (level in (1..25) + listOf(40, 61, 63, 91, 92)) {
            var s = PipeFlow.new(level, levelSeed(level, 73)); var k = 0
            while (!PipeFlow.solved(s)) { val h = assertNotNull(PipeFlow.hint(s), "level $level"); assertFalse(h.wrong); assertTrue(h.words.length <= 80, h.words); kinds[h.words.take(20)] = (kinds[h.words.take(20)] ?: 0) + 1; s = PipeFlow.follow(s, h); assertTrue(k++ < 200) }
            assertEquals(s.par, s.taps, "level $level")
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoLocksAndSaves() {
        val a = PipeFlow.new(20, 4); val i = (0 until a.n * a.n).first { PipeFlow.period(a.answer[it]) == 4 }
        val s1 = PipeFlow.tap(a, i); assertEquals((a.cells[i] + 1) % 4, s1.cells[i]); assertEquals(PipeFlow.turn(PipeFlow.pipe(a, i), 1), PipeFlow.pipe(s1, i))
        assertEquals(a.cells, PipeFlow.undo(s1).cells); assertEquals(s1.cells, PipeFlow.redo(PipeFlow.undo(s1)).cells)
        val locked = PipeFlow.lock(a, i); assertSame(locked, PipeFlow.tap(locked, i)); assertEquals(0, PipeFlow.restart(locked).locks[i])
        assertEquals(6, PipeFlow.turn(3, 1)); assertEquals(9, PipeFlow.turn(3, 3)); assertEquals(2, PipeFlow.period(5))
        val wet = PipeFlow.flow(solvedState(a)); assertTrue(wet.all { it >= 0 }); assertEquals(0, wet[a.source])
        assertEquals(s1, GameSaveJson.decodeFromString(PipeFlowState.serializer(), GameSaveJson.encodeToString(PipeFlowState.serializer(), s1)))
    }

    private fun json(s: PipeFlowState) = GameSaveJson.encodeToString(PipeFlowState.serializer(), s)
    private fun StepScreen.cell(s: PipeFlowState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Pipe board", w, h); val u = b.width / (s.n + .52f); return (b.left + (.26f + i % s.n + .5f) * u) to (b.top + (.26f + i / s.n + .5f) * u * w / h) }
    private fun near(s0: PipeFlowState, left: Int): PipeFlowState { var s = s0; while (s.cells.indices.count { PipeFlow.need(s, it) != 0 } > left) s = PipeFlow.follow(s, PipeFlow.hint(s)!!); return s.copy(hints = 0) }

    @Test fun pipesOnScreen() {
        val g = GameCatalog500.byId("pipe_rotate")!!
        for (dark in listOf(false, true)) { val level = if (dark) 50 else 10; val st = near(PipeFlow.new(level, levelSeed(level, 73)), 12); StepScreen("pipe", g, dark, level = level, save = json(st)).use { s ->
            s.wait(1600); s.shot("start"); val h = PipeFlow.hint(st)!!; val p = s.cell(st, h.at.first()); s.tap(p.first, p.second); s.wait(120); s.shot("turning"); s.wait(700); s.shot("turned")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(900); s.shot("hint_done") } }
        for ((level, dark) in listOf(1 to false, 63 to false, 91 to true, 150 to false)) StepScreen("pipe", g, dark, level = level).use { s -> s.wait(1600); s.shot("lv$level") }
        val last = near(PipeFlow.new(7, levelSeed(7, 73)), 1)
        for (dark in listOf(false, true)) StepScreen("pipe", g, dark, level = 7, save = json(last)).use { s ->
            s.wait(1400); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(1200); s.shot("win"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(8, s.store.statsFor(g).currentLevel) } }
        StepScreen("pipe", g, false, level = 1, endless = true, save = json(last.copy(endless = true, done = 2))).use { s -> s.wait(1200); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("pipe", g, false, 1280, 800, 1f, level = 40).use { it.wait(1600); it.shot("desk") }
        StepScreen("pipe", g, true, 2340, 1080, 2.75f, level = 70).use { s -> s.wait(1600); s.key(Key.H); s.wait(600); s.shot("side") }
        StepScreen("pipe", g, false, 720, 1280, 2.1f, level = 151).use { it.wait(1600); it.shot("small") }
        StepScreen("pipe", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
