package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class LoopLineTest {
    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(3) { LoopLine.new(60, it + 1) }
        for (level in listOf(1, 8, 20, 35, 40, 60, 90, 101, 102)) {
            val hard = HashMap<Int, Int>(); val times = (1..8).map { k ->
                val (s, t) = measureTimedValue { LoopLine.new(level, levelSeed(level, 59) + k * 7) }
                assertEquals(1, LoopLine.answers(s), "level $level seed $k")
                val g = LoopLine.grid(s); assertTrue(LoopLine.oneLoop(g, s.answer.toIntArray())); for (c in s.clues.indices) if (s.clues[c] >= 0) assertEquals(s.clues[c], g.ring[c].count { s.answer[it] == 1 })
                val h = LoopLine.hardest(s); hard[h] = (hard[h] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = LoopLine.new(level, levelSeed(level, 59))
            println("    L$level ${s.w}x${s.h}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, clues ${s.clues.count { it >= 0 }}/${s.clues.size}")
        }
        for (n in listOf(5, 7, 8, 10)) { val (s, t) = measureTimedValue { LoopLine.new(1, 77 + n, true, n) }; assertEquals(1, LoopLine.answers(s)); println("    endless $n: ${t.inWholeMilliseconds} ms") }
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..25) + listOf(35, 40, 50, 61, 75, 88, 99, 101, 102)) {
            var s = LoopLine.new(level, levelSeed(level, 59)); var steps = 0
            val off = s.answer.indexOfFirst { it == 0 }; s = LoopLine.mark(s, off, LoopLine.LINE)
            while (!LoopLine.won(s)) {
                val h = assertNotNull(LoopLine.hint(s)); assertTrue(steps++ < 600); assertFalse("hard to see" in h.words, "level $level: ${h.words}"); assertTrue(h.words.length <= 124, h.words)
                kinds[h.words.take(20)] = (kinds[h.words.take(20)] ?: 0) + 1
                if (!h.wrong) for (k in h.at) assertEquals(if (s.answer[k] == 1) LoopLine.LINE else LoopLine.CROSS, h.put, h.words)
                s = LoopLine.follow(s, h)
            }
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = LoopLine.new(10, 5); val k = a.answer.indexOfFirst { it == 1 }
        val b = LoopLine.mark(a, k, LoopLine.LINE); assertEquals(1, LoopLine.lines(b)); assertEquals(a.edges, LoopLine.undo(b).edges); assertEquals(b.edges, LoopLine.redo(LoopLine.undo(b)).edges)
        val full = a.copy(edges = a.answer.map { if (it == 1) LoopLine.LINE else 0 }); assertTrue(LoopLine.won(full)); assertTrue(LoopLine.closed(full)); assertNull(LoopLine.hint(full))
        val g = LoopLine.grid(a); val c = a.clues.indexOfFirst { it in 0..2 }; val over = a.copy(edges = List(a.edges.size) { e -> if (e in g.ring[c]) LoopLine.LINE else 0 }); assertTrue(c in LoopLine.breaks(over).first)
        assertEquals(b, GameSaveJson.decodeFromString(LoopLineState.serializer(), GameSaveJson.encodeToString(LoopLineState.serializer(), b)))
    }

    private fun json(s: LoopLineState) = GameSaveJson.encodeToString(LoopLineState.serializer(), s)
    private fun solved(s0: LoopLineState, left: Int): LoopLineState { var s = s0; while (s.edges.count { it == 0 } > left && !LoopLine.won(s)) s = LoopLine.follow(s, LoopLine.hint(s)!!); return s.copy(hints = 0) }
    private fun near(s0: LoopLineState): LoopLineState { val k = s0.answer.indexOfFirst { it == 1 }; return s0.copy(edges = s0.answer.mapIndexed { e, v -> if (e == k) 0 else if (v == 1) LoopLine.LINE else LoopLine.CROSS }) }

    @Test fun loopOnScreen() {
        val g = GameCatalog500.byId("slitherlink_loop")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; StepScreen("loop", g, dark, level = level).use { s ->
            s.wait(1200); s.shot("start"); s.tap(.5f, .5125f); s.wait(200); s.draw(listOf(.25f to .40f, .40f to .40f, .55f to .40f, .55f to .52f)); s.wait(300); s.shot("drawn")
            s.key(Key.H); s.wait(600); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(600); s.shot("hint2") } }
        for ((level, dark) in listOf(61 to false, 101 to true, 102 to false)) { val b = LoopLine.new(level, levelSeed(level, 59)); StepScreen("loop", g, dark, level = level, save = json(solved(b, b.edges.size / 2))).use { s -> s.wait(1200); s.shot("mid$level") } }
        val nearly = near(LoopLine.new(14, levelSeed(14, 59)))
        for (dark in listOf(false, true)) StepScreen("loop", g, dark, level = 14, save = json(nearly)).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(500); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(15, s.store.statsFor(g).currentLevel) } }
        StepScreen("loop", g, false, level = 1, endless = true, save = json(nearly.copy(endless = true, done = 4))).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("loop", g, false, 1280, 800, 1f, level = 30).use { it.wait(1200); it.shot("desk") }
        StepScreen("loop", g, true, 2340, 1080, 2.75f, level = 50).use { it.wait(1200); it.shot("side") }
        StepScreen("loop", g, false, 720, 1280, 2.1f, level = 102).use { it.wait(1200); it.shot("small") }
        StepScreen("loop", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
