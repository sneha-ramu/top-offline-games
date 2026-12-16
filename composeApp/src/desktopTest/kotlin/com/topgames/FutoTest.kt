package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class FutoTest {
    @Test fun everyGridIsSolvedByPlainSteps() {
        repeat(2) { Futo.new(30, it + 1) }
        for (level in listOf(1, 3, 4, 8, 9, 14, 15, 20, 25, 30, 40, 41, 42, 60)) {
            val runs = (0 until 5).map { k -> measureTimedValue { Futo.new(level, levelSeed(level, 103) + k * 13) } }
            for ((s, _) in runs) { val n = s.base.n
                assertTrue(Latin.lines(n).all { l -> l.map { s.base.answer[it] }.toSet() == (1..n).toSet() })
                for ((a, b) in Futo.pairsOf(n, s.signs)) assertTrue(s.base.answer[a] < s.base.answer[b], "level $level sign $a<$b")
                assertTrue((0 until n * n).all { s.base.given[it] == 0 || s.base.given[it] == s.base.answer[it] })
                val v = IntArray(n * n) { s.base.given[it] }; val pairs = Futo.pairsOf(n, s.signs)
                assertTrue(Latin.solve(n, v) { a, b -> Futo.step(n, pairs, a, b, s.grade + 1) } >= 0, "level $level"); assertEquals(s.base.answer, v.toList())
            }
            val v = runs.map { it.value }
            println("    L$level ${v[0].base.n}x${v[0].base.n} ${Futo.Grades[v[0].grade]}: givens ${v.map { s -> s.base.given.count { it != 0 } }}, signs ${v.map { Futo.pairsOf(it.base.n, it.signs).size }}, hardest ${v.map { Futo.Skills[it.hardest] }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (g in 0..3) { val runs = (0 until 4).map { k -> measureTimedValue { Futo.new(1, 900 + k, true, g) } }; println("    grade ${Futo.Grades[g]}: ${runs.map { "${it.value.base.n}x${it.value.base.n}" }}, worst ${runs.maxOf { it.duration.inWholeMilliseconds }} ms") }
        assertEquals(Futo.new(33, 7), Futo.new(33, 7))
    }

    @Test fun signsHintsAndSaves() {
        val s = Futo.new(12, 3); assertEquals(s, GameSaveJson.decodeFromString(FutoState.serializer(), GameSaveJson.encodeToString(FutoState.serializer(), s)))
        val n = s.base.n; val (a, b) = Futo.pairsOf(n, s.signs).first { (a, b) -> s.base.given[a] == 0 && s.base.given[b] == 0 }
        var t = s.copy(base = Latin.put(Latin.put(s.base, a, n, false), b, 1, false)); assertTrue((a to b) in Futo.broken(t)); assertTrue(Futo.hint(t)!!.wrong)
        t = s.copy(base = Latin.undo(Latin.undo(t.base))); assertEquals(s.base.cells, t.base.cells)
        val notes = Futo.allNotes(s); assertTrue((0 until n * n).all { s.base.given[it] != 0 || Latin.notes(notes.base.cells[it]) and (1 shl (s.base.answer[it] - 1)) != 0 })
        val kinds = HashMap<String, Int>()
        for (level in listOf(1, 6, 12, 20, 33, 44, 47)) { var k = Futo.new(level, levelSeed(level, 103)); var c = 0
            while (!Futo.won(k) && c < 900) { val h = assertNotNull(Futo.hint(k)); kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1; k = k.copy(base = Latin.follow(k.base, h, true)); c++ }
            assertTrue(Futo.won(k), "level $level") }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.take(12).joinToString { "${it.key}… ${it.value}" })
    }

    private val game = GameCatalog500.byId("futoshiki") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "futoshiki", title = "Greater Than", subtitle = "Fill the grid and follow the signs")
    private fun json(s: FutoState) = GameSaveJson.encodeToString(FutoState.serializer(), s)
    private fun StepScreen.cell(n: Int, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Greater Than board", w, h); val px = b.width * w; val rim = px * .055f; val u = (px - 2 * rim) / (n + (n - 1) * .42f); val gp = u * .42f
        return (b.left + (rim + (i % n) * (u + gp) + u / 2) / w) to (b.top + (rim + (i / n) * (u + gp) + u / 2) / h)
    }
    private val keys = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

    @Test fun futoOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 20 else 4; val st = Futo.new(level, levelSeed(level, 103)); StepScreen("futo", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val i = (0 until st.base.n * st.base.n).first { st.base.given[it] == 0 }; val (x, y) = s.cell(st.base.n, i); s.tap(x, y); s.wait(300); s.shot("picked")
            s.key(Key.H); s.wait(900); s.shot("hint") } }
        run { var k = Futo.new(14, levelSeed(14, 103)); repeat(12) { k = k.copy(base = Latin.follow(k.base, Futo.hint(k)!!, true)) }; k = Futo.allNotes(k); val n = k.base.n
            val i = (0 until n * n).first { Latin.value(k.base.cells[it]) == 0 }; val j = (0 until n * n).last { Latin.value(k.base.cells[it]) == 0 }
            k = k.copy(base = Latin.put(k.base, j, (1..n).first { it != k.base.answer[j] }, false))
            for (dark in listOf(false, true)) StepScreen("futo", game, dark, level = 14, save = json(k)).use { s -> s.wait(1400); val (x, y) = s.cell(n, i); s.tap(x, y); s.wait(400); s.shot("mid") } }
        val last = run { var k = Futo.new(5, levelSeed(5, 103)); while (true) { val nx = k.copy(base = Latin.follow(k.base, Futo.hint(k)!!, true)); if (Futo.won(nx)) break; k = nx }; k }
        val gap = last.base.cells.indices.first { Latin.value(last.base.cells[it]) == 0 }
        StepScreen("futo", game, false, level = 5, save = json(last)).use { s -> s.wait(1400); val (x, y) = s.cell(last.base.n, gap); s.tap(x, y); s.wait(200); s.key(keys[last.base.answer[gap] - 1]); s.wait(700); s.shot("solved"); s.wait(2600); s.shot("won"); assertEquals(6, s.store.statsFor(game).currentLevel) }
        StepScreen("futo", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("futo", game, true, 2340, 1080, 2.75f, level = 44).use { s -> s.wait(1400); s.key(Key.H); s.wait(900); s.shot("side") }
        StepScreen("futo", game, false, 720, 1280, 2.1f, level = 41).use { it.wait(1400); it.shot("small") }
        StepScreen("futo", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1800); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
