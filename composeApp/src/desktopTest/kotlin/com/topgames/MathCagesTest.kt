package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class MathCagesTest {
    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(4) { MathCages.new(60, it + 1) }
        for (level in listOf(1, 4, 8, 12, 20, 30, 40, 55, 70, 90, 101, 102)) {
            val hard = HashMap<Int, Int>(); val times = (1..10).map { k ->
                val (s, t) = measureTimedValue { MathCages.new(level, levelSeed(level, 41) + k * 7) }
                assertEquals(1, MathCages.answers(s), "level $level seed $k")
                for (u in 0 until s.n) { assertEquals((1..s.n).toSet(), (0 until s.n).map { s.answer[u * s.n + it] }.toSet()); assertEquals((1..s.n).toSet(), (0 until s.n).map { s.answer[it * s.n + u] }.toSet()) }
                for (k2 in s.ops.indices) { val cs = MathCages.members(s, k2); assertTrue(cs.size in 1..4); assertTrue(s.ops[k2] != MathCages.ONE || cs.size == 1) }
                val h = MathCages.hardest(s); hard[h] = (hard[h] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = MathCages.new(level, levelSeed(level, 41)); val sizes = s.ops.indices.map { MathCages.members(s, it).size }
            println("    L$level ${s.n}x${s.n}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, cages ${sizes.groupingBy { it }.eachCount().toSortedMap()}, signs ${s.ops.groupingBy { MathCages.sign(it).ifEmpty { "1" } }.eachCount()}")
        }
        for (n in 4..9) { val (s, t) = measureTimedValue { MathCages.new(1, 99 + n, true, n) }; assertEquals(n, s.n); assertEquals(1, MathCages.answers(s)); println("    endless $n: ${t.inWholeMilliseconds} ms") }
    }

    /** Plays level after level only by doing what the hints say. Every hint must be true and the board must get full. */
    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..40) + listOf(50, 61, 75, 88, 99, 101, 102, 300)) {
            var s = MathCages.new(level, levelSeed(level, 41)); var steps = 0
            if (level % 2 == 0) s = MathCages.allNotes(s)
            while (!MathCages.won(s)) {
                val h = assertNotNull(MathCages.hint(s)); assertTrue(steps++ < 500, "stuck at level $level"); assertFalse("hard to see" in h.words, "level $level: ${h.words}"); assertTrue(h.words.length <= 124, h.words)
                kinds[h.words.take(18)] = (kinds[h.words.take(18)] ?: 0) + 1
                if (h.put != 0) assertEquals(s.answer[h.at.first()], h.put, h.words) else for ((i, m) in h.strike) assertEquals(0, m and (1 shl (s.answer[i] - 1)), "level $level strikes the answer: ${h.words}")
                s = MathCages.follow(s, h, true)
                for (i in s.cells.indices) if (level % 2 == 0 && MathCages.value(s.cells[i]) == 0) assertTrue(MathCages.notes(s.cells[i]) and (1 shl (s.answer[i] - 1)) != 0)
            }
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = MathCages.new(20, 5); val i = 0; val v = a.answer[i]; val mate = (1 until a.n).first { MathCages.value(a.cells[it]) == 0 }
        val b = MathCages.note(a, mate, v); val c = MathCages.put(b, i, v, true)
        assertEquals(0, MathCages.notes(c.cells[mate])); assertEquals(b.cells, MathCages.undo(c).cells); assertEquals(c.cells, MathCages.redo(MathCages.undo(c)).cells)
        val w = MathCages.put(a, i, v % a.n + 1, true); assertEquals(1, w.slips); assertTrue(assertNotNull(MathCages.hint(w)).wrong); assertEquals(a.cells, MathCages.follow(w, MathCages.hint(w)!!, true).cells)
        val two = MathCages.put(MathCages.put(a, 0, 1, true), 1, 1, true); assertEquals(setOf(0, 1), MathCages.clashes(two))
        val full = a.copy(cells = a.answer); assertTrue(MathCages.won(full)); for (k in a.ops.indices) assertEquals(1, MathCages.cageDone(full, k))
        assertEquals(c, GameSaveJson.decodeFromString(MathCagesState.serializer(), GameSaveJson.encodeToString(MathCagesState.serializer(), c)))
    }

    private fun cell(i: Int, n: Int) = (.0305f + (i % n + .5f) / n * .939f) to (.5125f + ((i / n + .5f) / n - .5f) * .939f * 1080f / 2340f)
    private fun StepScreen.tapCell(i: Int, n: Int) = cell(i, n).let { (x, y) -> tap(x, y) }
    private fun StepScreen.key(v: Int, n: Int) = tap(.0305f + .939f * (v - .5f) / n, .868f)
    private fun json(s: MathCagesState) = GameSaveJson.encodeToString(MathCagesState.serializer(), s)
    private fun solved(s0: MathCagesState, open: Int): MathCagesState { var s = s0; while (s.cells.count { MathCages.value(it) == 0 } > open) s = MathCages.follow(s, MathCages.hint(s)!!, true); return s.copy(hints = 0, slips = 0) }

    @Test fun cagesOnScreen() {
        val g = GameCatalog500.byId("calcudoku_math_grid")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 2; val st = MathCages.new(level, levelSeed(level, 41)); StepScreen("cage", g, dark, level = level).use { s ->
            s.wait(1200); s.shot("start"); val i = st.cells.size / 2 + st.n / 2
            s.tapCell(i, st.n); s.wait(300); s.shot("picked"); s.key(st.answer[i], st.n); s.wait(60); s.shot("put"); s.wait(400)
            val j = (0 until st.n * st.n).first { it / st.n != i / st.n && it % st.n != i % st.n && st.answer[it] != st.answer[i] && it / st.n == (i / st.n + 1) % st.n }
            s.tapCell(j, st.n); s.key(st.answer[i], st.n); s.wait(500); s.shot("wrong"); s.tap(.72f, .95f); s.wait(600); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.tap(.72f, .95f); s.wait(600); s.shot("hint2") } }
        for ((level, dark) in listOf(60 to false, 101 to true, 102 to false)) StepScreen("cage", g, dark, level = level, save = json(MathCages.allNotes(solved(MathCages.new(level, levelSeed(level, 41)), MathCages.new(level, levelSeed(level, 41)).n * 4)))).use { s -> s.wait(1200); s.tapCell(10, MathCages.new(level, levelSeed(level, 41)).n); s.wait(300); s.shot("mid$level") }
        val near = solved(MathCages.new(14, levelSeed(14, 41)), 1); val z = near.cells.indexOfFirst { MathCages.value(it) == 0 }
        for (dark in listOf(false, true)) StepScreen("cage", g, dark, level = 14, save = json(near)).use { s -> s.wait(1100); s.tapCell(z, near.n); s.wait(100); s.key(near.answer[z], near.n); s.wait(380); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(15, s.store.statsFor(g).currentLevel) } }
        StepScreen("cage", g, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1100); s.tapCell(z, near.n); s.wait(100); s.key(near.answer[z], near.n); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("cage", g, false, 1280, 800, 1f, level = 30).use { it.wait(1200); it.tap(.62f, .55f); it.wait(300); it.shot("desk") }
        StepScreen("cage", g, true, 2340, 1080, 2.75f, level = 50).use { it.wait(1200); it.shot("side") }
        StepScreen("cage", g, false, 720, 1280, 2.1f, level = 102).use { it.wait(1200); it.tap(.6f, .42f); it.wait(300); it.shot("small") }
        StepScreen("cage", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
