package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import androidx.compose.ui.input.key.Key
import kotlin.test.*
import kotlin.time.measureTimedValue

class SumCrossTest {
    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(4) { SumCross.new(60, it + 1) }
        for (level in listOf(1, 4, 9, 18, 35, 60, 81, 101)) {
            val hard = HashMap<Int, Int>(); val times = (1..10).map { k ->
                val (s, t) = measureTimedValue { SumCross.new(level, levelSeed(level, 43) + k * 7) }
                assertEquals(1, SumCross.answers(s), "level $level seed $k")
                for (r in SumCross.runs(s)) { assertTrue(r.cells.size >= 2); assertEquals(r.cells.size, r.cells.map { s.answer[it] }.toSet().size); assertEquals(r.sum, if (r.across) s.across[r.clue] else s.down[r.clue]) }
                for (i in s.answer.indices) if (i % s.w == 0 || i / s.w == 0) assertEquals(0, s.answer[i])
                val h = SumCross.hardest(s); hard[h] = (hard[h] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = SumCross.new(level, levelSeed(level, 43))
            println("    L$level ${s.w}x${s.h}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, squares ${SumCross.toFill(s)}, runs ${SumCross.runs(s).groupingBy { it.cells.size }.eachCount().toSortedMap()}")
            if (level == 18) for (y in 0 until s.h) println("      " + (0 until s.w).joinToString(" ") { x -> val i = y * s.w + x; if (s.open(i)) " ${s.answer[i]}  " else "${s.down[i].toString().padStart(2)}\\${s.across[i].toString().padEnd(2)}" })
        }
        for (n in 4..10) { val (s, t) = measureTimedValue { SumCross.new(1, 99 + n, true, n) }; assertEquals(1, SumCross.answers(s)); println("    endless $n: ${t.inWholeMilliseconds} ms") }
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..40) + listOf(50, 61, 75, 88, 99, 101, 102, 300)) {
            var s = SumCross.new(level, levelSeed(level, 43)); var steps = 0
            if (level % 2 == 0) s = SumCross.allNotes(s)
            while (!SumCross.won(s)) {
                val h = assertNotNull(SumCross.hint(s)); assertTrue(steps++ < 600, "stuck at level $level"); assertFalse("hard to see" in h.words, "level $level: ${h.words}"); assertTrue(h.words.length <= 124, h.words)
                kinds[h.words.take(16)] = (kinds[h.words.take(16)] ?: 0) + 1
                if (h.put != 0) assertEquals(s.answer[h.at.first()], h.put, h.words) else for ((i, m) in h.strike) assertEquals(0, m and (1 shl (s.answer[i] - 1)), "level $level strikes the answer: ${h.words}")
                s = SumCross.follow(s, h, true)
                for (i in s.cells.indices) if (level % 2 == 0 && s.open(i) && SumCross.value(s.cells[i]) == 0) assertTrue(SumCross.notes(s.cells[i]) and (1 shl (s.answer[i] - 1)) != 0)
            }
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = SumCross.new(20, 5); val r = SumCross.runs(a).first(); val i = r.cells[0]; val v = a.answer[i]; val mate = r.cells[1]
        val b = SumCross.note(a, mate, v); val c = SumCross.put(b, i, v, true)
        assertEquals(0, SumCross.notes(c.cells[mate])); assertEquals(b.cells, SumCross.undo(c).cells); assertEquals(c.cells, SumCross.redo(SumCross.undo(c)).cells)
        val w = SumCross.put(a, i, v % 9 + 1, true); assertEquals(1, w.slips); assertTrue(assertNotNull(SumCross.hint(w)).wrong)
        val two = SumCross.put(SumCross.put(a, i, 5, true), mate, 5, true); assertEquals(setOf(i, mate), SumCross.clashes(two))
        assertSame(a, SumCross.put(a, 0, 3, true))
        val full = a.copy(cells = a.answer); assertTrue(SumCross.won(full)); for (q in SumCross.runs(a)) assertEquals(1, SumCross.runDone(full, q))
        assertEquals(listOf(3), SumCross.combos(2, 3).map { it }); assertEquals(1, SumCross.combos(9, 45).size)
        assertEquals(c, GameSaveJson.decodeFromString(SumCrossState.serializer(), GameSaveJson.encodeToString(SumCrossState.serializer(), c)))
    }

    private val digits = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
    private fun json(s: SumCrossState) = GameSaveJson.encodeToString(SumCrossState.serializer(), s)
    private fun solved(s0: SumCrossState, open: Int): SumCrossState { var s = s0; while (s.cells.indices.count { s.open(it) && SumCross.value(s.cells[it]) == 0 } > open) s = SumCross.follow(s, SumCross.hint(s)!!, true); return s.copy(hints = 0, slips = 0) }

    @Test fun sumsOnScreen() {
        val g = GameCatalog500.byId("kakuro_sums")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 4; val st = SumCross.new(level, levelSeed(level, 43)); StepScreen("sum", g, dark, level = level).use { s ->
            s.wait(1200); s.shot("start"); val f = st.answer.indices.first { st.open(it) }
            s.key(Key.DirectionRight); s.wait(300); s.shot("picked"); s.key(digits[st.answer[f]]); s.wait(60); s.shot("put"); s.wait(400)
            s.key(Key.DirectionRight); s.key(digits[st.answer[f]]); s.wait(500); s.shot("wrong"); s.key(Key.H); s.wait(600); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(600); s.shot("hint2") } }
        for ((level, dark) in listOf(18 to false, 101 to true, 60 to false)) { val b = SumCross.new(level, levelSeed(level, 43)); StepScreen("sum", g, dark, level = level, save = json(SumCross.allNotes(solved(b, SumCross.toFill(b) * 2 / 3)))).use { s -> s.wait(1200); s.key(Key.DirectionRight); s.key(Key.DirectionDown); s.wait(300); s.shot("mid$level") } }
        val near = solved(SumCross.new(14, levelSeed(14, 43)), 1); val z = near.cells.indices.first { near.open(it) && SumCross.value(near.cells[it]) == 0 }
        for (dark in listOf(false, true)) StepScreen("sum", g, dark, level = 14, save = json(near.copy(cells = near.cells.mapIndexed { i, c -> if (i == z) 0 else c }))).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(380); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(15, s.store.statsFor(g).currentLevel) } }
        StepScreen("sum", g, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("sum", g, false, 1280, 800, 1f, level = 30).use { it.wait(1200); it.key(Key.DirectionRight); it.wait(300); it.shot("desk") }
        StepScreen("sum", g, true, 2340, 1080, 2.75f, level = 50).use { it.wait(1200); it.key(Key.DirectionRight); it.wait(300); it.shot("side") }
        StepScreen("sum", g, false, 720, 1280, 2.1f, level = 101).use { it.wait(1200); it.key(Key.DirectionRight); it.wait(300); it.shot("small") }
        StepScreen("sum", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
