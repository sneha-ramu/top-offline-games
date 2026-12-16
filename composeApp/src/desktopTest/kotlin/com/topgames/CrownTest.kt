package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class CrownTest {
    @Test fun everyBoardHasOneAnswerThatCanBeThoughtOut() {
        repeat(4) { Crowns.new(1, it + 1, size = 8) }
        for (n in 5..10) { val hard = mutableMapOf<Int?, Int>(); val times = (1..12).map { seed -> val (s, t) = measureTimedValue { Crowns.new(1, seed, size = n) }; val all = Crowns.answers(n, s.regions.toIntArray(), 3); assertEquals(1, all.size); assertEquals(s.answer, all[0].toList()); val h = Crowns.hardest(s); hard[h] = (hard[h] ?: 0) + 1; t.inWholeMilliseconds }; println("    $n by $n: ${times.average().toInt()} ms, worst ${times.max()}, hardest step $hard") }
    }
    @Test fun hintsLeadHome() {
        for (level in (1..60) + listOf(80, 81, 82, 200)) { val (first, t) = measureTimedValue { Crowns.new(level, levelSeed(level, 73)) }; var s = first; if (level % 10 == 0 || level > 60) println("    L$level ${s.n}: ${t.inWholeMilliseconds} ms, step ${Crowns.hardest(s)}"); var n = 0
            while (!Crowns.won(s)) { val h = assertNotNull(Crowns.hint(s), "level $level stuck"); assertFalse(h.wrong); assertTrue(h.words.length <= 120, h.words); for (i in h.at) assertEquals(h.put == CrownState.CROWN, s.home(i), h.words); s = Crowns.follow(s, h); assertTrue(n++ < 300) } }
    }
    @Test fun marksClashesAndUndo() {
        val s = Crowns.new(3, 9); val bad = s.cells.indices.first { !s.home(it) }; val a = Crowns.set(s, mapOf(bad to CrownState.CROWN)); assertTrue(Crowns.hint(a)!!.wrong); assertEquals(s.cells, Crowns.undo(a).cells); assertEquals(a.cells, Crowns.redo(Crowns.undo(a)).cells)
        val b = Crowns.set(a, mapOf(Crowns.blocks(a, bad).first() to CrownState.CROWN)); assertEquals(2, Crowns.clashes(b).size); val good = s.cells.indices.first { s.home(it) }; assertTrue(Crowns.hint(Crowns.set(s, mapOf(good to CrownState.MARK)))!!.wrong)
        assertEquals(b, GameSaveJson.decodeFromString(CrownState.serializer(), GameSaveJson.encodeToString(CrownState.serializer(), b)))
    }

    private fun json(s: CrownState) = GameSaveJson.encodeToString(CrownState.serializer(), s)
    private fun at(i: Int, n: Int) = (.0305f + (i % n + .5f) / n * .939f) to (.5125f + ((i / n + .5f) / n - .5f) * .939f * 1080f / 2340f)
    private fun solve(start: CrownState, until: Int): CrownState { var s = start; repeat(until) { if (!Crowns.won(s)) s = Crowns.follow(s, Crowns.hint(s)!!) }; return s }
    @Test fun crownsOnScreen() {
        val g = GameCatalog500.byId("crown_queens")!!
        for (dark in listOf(false, true)) { val level = if (dark) 30 else 2; val st = Crowns.new(level, levelSeed(level, 73)); StepScreen("crown", g, dark, level = level).use { s -> s.until(800) { false }; s.wait(1000); s.shot("start"); val home = st.answer[1] + st.n; at(home, st.n).let { (x, y) -> s.tap(x, y) }; s.shot("drop"); s.wait(700); s.shot("placed")
            s.draw(listOf(at(st.n * (st.n - 1), st.n), at(st.n * st.n - 1, st.n))); s.wait(300); s.shot("marks"); s.tap(.70f, .955f); s.wait(700); s.shot("hint"); s.tap(.25f, .965f); s.wait(400)
            val wrong = st.cells.indices.first { i -> !st.home(i) && i !in Crowns.blocks(st, home) && i != home && i / st.n < st.n - 1 }; at(wrong, st.n).let { (x, y) -> s.tap(x, y) }; s.wait(500); s.tap(.70f, .955f); s.wait(600); s.shot("wrong") } }
        for (level in listOf(50, 77)) { val st = Crowns.new(level, levelSeed(level, 73)); StepScreen("crown", g, level == 77, level = level, save = json(solve(st, 9))).use { s -> s.wait(1000); s.shot("mid$level") } }
        val first = Crowns.new(20, levelSeed(20, 73)); val last = first.answer.last() + first.n * (first.n - 1); val near = first.copy(cells = first.cells.indices.map { if (first.home(it) && it != last) 2 else 0 })
        for (dark in listOf(false, true)) StepScreen("crown", g, dark, level = 20, save = json(near)).use { s -> s.wait(1000); at(last, first.n).let { (x, y) -> s.tap(x, y) }; s.wait(900); s.shot("shine"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(21, s.store.statsFor(g).currentLevel) } }
        StepScreen("crown", g, false, level = 20, endless = true, save = json(near.copy(endless = true, done = 2))).use { s -> s.wait(1000); at(last, first.n).let { (x, y) -> s.tap(x, y) }; s.wait(4000); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("crown", g, false, 1280, 800, 1f, level = 50, save = json(solve(Crowns.new(50, levelSeed(50, 73)), 12))).use { s -> s.wait(900); s.shot("desk") }
        StepScreen("crown", g, true, 2340, 1080, 2.75f, level = 20, save = json(near)).use { s -> s.wait(900); s.shot("side") }
        StepScreen("crown", g, false, 720, 1280, 2.1f, level = 77, save = json(solve(Crowns.new(77, levelSeed(77, 73)), 12))).use { s -> s.wait(900); s.shot("small") }
        StepScreen("crown", g, false, guide = true).use { s -> for (p in 0..2) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
