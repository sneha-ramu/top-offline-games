package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class SunMoonTest {
    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(3) { SunMoon.new(60, it + 1) }
        for (level in listOf(1, 8, 20, 35, 40, 60, 90, 101, 102)) {
            val hard = HashMap<Int, Int>(); val times = (1..8).map { k ->
                val (s, t) = measureTimedValue { SunMoon.new(level, levelSeed(level, 47) + k * 7) }
                assertEquals(1, SunMoon.answers(s), "level $level seed $k")
                val n = s.n; for (q in 0 until 2 * n) { val cs = SunMoon.line(n, q); assertEquals(n / 2, cs.count { s.answer[it] == SunMoon.SUN }); for (j in 0 until n - 2) assertFalse(s.answer[cs[j]] == s.answer[cs[j + 1]] && s.answer[cs[j]] == s.answer[cs[j + 2]]) }
                for (i in s.answer.indices) { if (s.right[i] != 0) assertEquals(s.right[i] == SunMoon.SAME, s.answer[i] == s.answer[i + 1]); if (s.below[i] != 0) assertEquals(s.below[i] == SunMoon.SAME, s.answer[i] == s.answer[i + n]) }
                val h = SunMoon.hardest(s); hard[h] = (hard[h] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = SunMoon.new(level, levelSeed(level, 47))
            println("    L$level ${s.n}x${s.n}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, givens ${s.given.count { it }}, signs ${s.right.count { it != 0 } + s.below.count { it != 0 }}")
        }
        for (n in listOf(6, 8, 10, 12)) { val (s, t) = measureTimedValue { SunMoon.new(1, 77 + n, true, n) }; assertEquals(1, SunMoon.answers(s)); println("    endless $n: ${t.inWholeMilliseconds} ms") }
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..30) + listOf(35, 40, 50, 61, 75, 88, 99, 101, 102, 300)) {
            var s = SunMoon.new(level, levelSeed(level, 47)); var steps = 0
            while (!SunMoon.won(s)) {
                val h = assertNotNull(SunMoon.hint(s)); assertTrue(steps++ < 400); assertFalse("hard to see" in h.words, "level $level: ${h.words}"); assertTrue(h.words.length <= 124, h.words)
                kinds[h.words.take(18)] = (kinds[h.words.take(18)] ?: 0) + 1
                assertEquals(s.answer[h.at.first()], h.put, h.words); s = SunMoon.follow(s, h)
            }
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = SunMoon.new(10, 5); val i = a.given.indexOfFirst { !it }; val j = a.given.indexOfFirst { it }
        val b = SunMoon.cycle(a, i); assertEquals(SunMoon.SUN, b.cells[i]); assertEquals(SunMoon.MOON, SunMoon.cycle(b, i).cells[i]); assertEquals(0, SunMoon.cycle(SunMoon.cycle(b, i), i).cells[i])
        assertSame(a, SunMoon.cycle(a, j)); assertEquals(a.cells, SunMoon.undo(b).cells); assertEquals(b.cells, SunMoon.redo(SunMoon.undo(b)).cells)
        val w = SunMoon.set(a, i, SunMoon.other(a.answer[i])); assertTrue(assertNotNull(SunMoon.hint(w)).wrong)
        val n = a.n; val three = a.copy(cells = a.cells.mapIndexed { k, c -> if (k < 3) SunMoon.SUN else c }, given = List(n * n) { false }, right = List(n * n) { 0 }, below = List(n * n) { 0 })
        assertTrue(setOf(0, 1, 2).all { it in SunMoon.breaks(three) })
        assertTrue(SunMoon.won(a.copy(cells = a.answer))); assertEquals(2 * n, SunMoon.goodLines(a.copy(cells = a.answer)).size)
        assertEquals(b, GameSaveJson.decodeFromString(SunMoonState.serializer(), GameSaveJson.encodeToString(SunMoonState.serializer(), b)))
        assertEquals(14, SunMoon.lines(6).size)
    }

    private fun json(s: SunMoonState) = GameSaveJson.encodeToString(SunMoonState.serializer(), s)
    private fun solved(s0: SunMoonState, open: Int): SunMoonState { var s = s0; while (s.cells.count { it == 0 } > open) s = SunMoon.follow(s, SunMoon.hint(s)!!); return s.copy(hints = 0) }
    private fun StepScreen.tapCell(i: Int, n: Int) = tap(.0305f + (i % n + .5f) / n * .939f, .5125f + ((i / n + .5f) / n - .5f) * .939f * 1080f / 2340f)

    @Test fun skyOnScreen() {
        val g = GameCatalog500.byId("sun_moon_binary")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = SunMoon.new(level, levelSeed(level, 47)); val n = st.n; StepScreen("sky", g, dark, level = level).use { s ->
            s.wait(1200); s.shot("start"); val free = st.given.indices.filter { !st.given[it] }
            s.tapCell(free[0], n); s.wait(80); s.shot("tap"); s.wait(400); s.tapCell(free[1], n); s.tapCell(free[1], n); s.wait(400)
            val row = (0 until n).first { r -> (0 until 3).all { !st.given[r * n + it] } }
            for (c in 0 until 3) s.tapCell(row * n + c, n)
            s.wait(500); s.shot("broken"); s.key(Key.H); s.wait(600); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(600); s.shot("hint2") } }
        for ((level, dark) in listOf(61 to false, 101 to true, 102 to false)) { val b = SunMoon.new(level, levelSeed(level, 47)); StepScreen("sky", g, dark, level = level, save = json(solved(b, b.n * b.n / 3))).use { s -> s.wait(1200); s.shot("mid$level") } }
        val near = solved(SunMoon.new(14, levelSeed(14, 47)), 1)
        for (dark in listOf(false, true)) StepScreen("sky", g, dark, level = 14, save = json(near)).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(500); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(15, s.store.statsFor(g).currentLevel) } }
        StepScreen("sky", g, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("sky", g, false, 1280, 800, 1f, level = 30).use { it.wait(1200); it.shot("desk") }
        StepScreen("sky", g, true, 2340, 1080, 2.75f, level = 50).use { it.wait(1200); it.shot("side") }
        StepScreen("sky", g, false, 720, 1280, 2.1f, level = 102).use { it.wait(1200); it.shot("small") }
        StepScreen("sky", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
