package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class NumberPathTest {
    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(3) { NumberPath.new(60, it + 1) }
        for (level in listOf(1, 8, 20, 35, 40, 60, 90, 101, 102)) {
            val times = (1..8).map { k ->
                val (s, t) = measureTimedValue { NumberPath.new(level, levelSeed(level, 53) + k * 7) }
                assertEquals(1, NumberPath.answers(s), "level $level seed $k")
                val n = s.n; assertEquals((0 until n * n).toSet(), s.answer.toSet()); for (q in 0 until n * n - 1) assertTrue(s.answer[q + 1] in NumberPath.ways(s, s.answer[q]), "level $level path crosses a wall")
                assertEquals(1, s.marks[s.answer.first()]); assertEquals(s.marks.max(), s.marks[s.answer.last()]); assertEquals((1..s.marks.max()).toList(), s.answer.map { s.marks[it] }.filter { it > 0 })
                t.inWholeMilliseconds
            }
            val s = NumberPath.new(level, levelSeed(level, 53))
            println("    L$level ${s.n}x${s.n}: ${times.average().toInt()} ms, worst ${times.max()}, numbers ${s.marks.max()}, walls ${s.right.count { it } + s.below.count { it }}")
        }
        for (n in 5..8) { val (s, t) = measureTimedValue { NumberPath.new(1, 77 + n, true, n) }; assertEquals(1, NumberPath.answers(s)); println("    endless $n: ${t.inWholeMilliseconds} ms") }
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..25) + listOf(35, 40, 50, 61, 75, 88, 99, 101, 102)) {
            var s = NumberPath.new(level, levelSeed(level, 53)); var steps = 0
            // Wander off the answer first, to see the hint bring the path back.
            val wrong = NumberPath.ways(s, s.answer[0]).firstOrNull { it != s.answer[1] && s.marks[it] == 0 }; if (wrong != null) s = NumberPath.reach(s, wrong)
            while (!NumberPath.won(s)) {
                val h = assertNotNull(NumberPath.hint(s)); assertTrue(steps++ < 200); assertTrue(h.words.length <= 124, h.words)
                kinds[h.words.take(20)] = (kinds[h.words.take(20)] ?: 0) + 1
                if (!h.wrong) assertEquals(s.answer[NumberPath.trail(s).size], h.at.first())
                s = NumberPath.follow(s, h)
            }
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = NumberPath.new(10, 5); val s1 = NumberPath.reach(a, a.answer[1]); assertEquals(2, NumberPath.trail(s1).size)
        val s2 = NumberPath.reach(s1, a.answer[2]); assertEquals(s1.cells, NumberPath.reach(s2, a.answer[1]).cells); assertEquals(s1.cells, NumberPath.undo(s2).cells); assertEquals(s2.cells, NumberPath.redo(NumberPath.undo(s2)).cells)
        assertEquals(s1.cells, NumberPath.back(s2).cells)
        val far = (0 until a.n * a.n).first { it !in NumberPath.ways(a, a.answer[0]) && it != a.answer[0] }; assertSame(a, NumberPath.reach(a, far))
        val done = a.copy(cells = List(a.n * a.n) { a.answer.indexOf(it) + 1 }); assertTrue(NumberPath.won(done)); assertNull(NumberPath.hint(done))
        assertEquals(s2, GameSaveJson.decodeFromString(NumberPathState.serializer(), GameSaveJson.encodeToString(NumberPathState.serializer(), s2)))
    }

    private fun json(s: NumberPathState) = GameSaveJson.encodeToString(NumberPathState.serializer(), s)
    private fun walked(s0: NumberPathState, left: Int): NumberPathState { var s = s0; while (NumberPath.trail(s).size < s.n * s.n - left) s = NumberPath.follow(s, NumberPath.hint(s)!!); return s.copy(hints = 0) }
    private fun StepScreen.at(i: Int, n: Int) = (.0305f + (i % n + .5f) / n * .939f) to (.5125f + ((i / n + .5f) / n - .5f) * .939f * 1080f / 2340f)

    @Test fun pathOnScreen() {
        val g = GameCatalog500.byId("path_zip")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = NumberPath.new(level, levelSeed(level, 53)); val n = st.n; StepScreen("path", g, dark, level = level).use { s ->
            s.wait(1200); s.shot("start")
            val pts = st.answer.take(n + 2).map { s.at(it, n) }; s.draw(pts); s.wait(400); s.shot("drawn")
            val p = s.at(st.answer[n + 1], n); val q = s.at(st.answer[n - 1], n); s.press(p.first, p.second); s.wait(50); s.move(s.at(st.answer[n], n).first, s.at(st.answer[n], n).second); s.wait(50); s.move(q.first, q.second); s.wait(50); s.release(q.first, q.second); s.wait(300); s.shot("back")
            s.key(Key.H); s.wait(600); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(600); s.shot("hint2") } }
        for ((level, dark) in listOf(61 to false, 101 to true, 102 to false)) { val b = NumberPath.new(level, levelSeed(level, 53)); StepScreen("path", g, dark, level = level, save = json(walked(b, b.n * b.n / 2))).use { s -> s.wait(1200); s.shot("mid$level") } }
        val near = walked(NumberPath.new(14, levelSeed(14, 53)), 1)
        for (dark in listOf(false, true)) StepScreen("path", g, dark, level = 14, save = json(near)).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(500); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(15, s.store.statsFor(g).currentLevel) } }
        StepScreen("path", g, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("path", g, false, 1280, 800, 1f, level = 30).use { it.wait(1200); it.shot("desk") }
        StepScreen("path", g, true, 2340, 1080, 2.75f, level = 50).use { it.wait(1200); it.shot("side") }
        StepScreen("path", g, false, 720, 1280, 2.1f, level = 102).use { it.wait(1200); it.shot("small") }
        StepScreen("path", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
