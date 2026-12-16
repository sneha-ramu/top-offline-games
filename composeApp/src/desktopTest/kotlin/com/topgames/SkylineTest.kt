package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class SkylineTest {
    @Test fun everyCityIsSolvedByPlainSteps() {
        assertEquals(3, Skyline.seen(listOf(1, 3, 2, 4))); assertEquals(1, Skyline.seen(listOf(4, 1, 2, 3)))
        repeat(2) { Skyline.new(30, it + 1) }
        for (level in listOf(1, 3, 4, 7, 10, 14, 15, 22, 23, 30, 40, 41, 50, 77)) {
            val runs = (0 until 5).map { k -> measureTimedValue { Skyline.new(level, levelSeed(level, 107) + k * 13) } }
            for ((s, _) in runs) { val n = s.base.n; val all = Skyline.clueAll(n, s.base.answer.toIntArray())
                assertTrue(Latin.lines(n).all { l -> l.map { s.base.answer[it] }.toSet() == (1..n).toSet() })
                assertTrue(s.clues.indices.all { s.clues[it] == 0 || s.clues[it] == all[it] })
                val v = IntArray(n * n) { s.base.given[it] }
                assertTrue(Latin.solve(n, v) { a, b -> Skyline.step(n, s.clues, a, b, s.grade + 1) } >= 0, "level $level"); assertEquals(s.base.answer, v.toList())
            }
            val v = runs.map { it.value }
            println("    L$level ${v[0].base.n}x${v[0].base.n} ${Skyline.Grades[v[0].grade]}: clues ${v.map { s -> s.clues.count { it != 0 } }}, givens ${v.map { s -> s.base.given.count { it != 0 } }}, hardest ${v.map { Skyline.Skills[it.hardest] }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (g in 0..3) { val runs = (0 until 4).map { k -> measureTimedValue { Skyline.new(1, 900 + k, true, g) } }; println("    grade ${Skyline.Grades[g]}: ${runs.map { "${it.value.base.n}x${it.value.base.n}" }}, worst ${runs.maxOf { it.duration.inWholeMilliseconds }} ms") }
        assertEquals(Skyline.new(33, 7), Skyline.new(33, 7))
    }

    @Test fun cluesHintsAndSaves() {
        val s = Skyline.new(12, 3); assertEquals(s, GameSaveJson.decodeFromString(SkylineState.serializer(), GameSaveJson.encodeToString(SkylineState.serializer(), s)))
        val n = s.base.n; val i = (0 until n * n).first { s.base.given[it] == 0 }
        val bad = s.copy(base = Latin.put(s.base, i, (1..n).first { it != s.base.answer[i] }, false)); assertTrue(Skyline.hint(bad)!!.wrong); assertEquals(s.base.cells, Latin.undo(bad.base).cells)
        val solved = s.copy(base = s.base.copy(cells = s.base.answer)); assertTrue(Skyline.broken(solved).isEmpty()); assertEquals(s.clues.count { it != 0 }, Skyline.happy(solved).size)
        val notes = Skyline.allNotes(s); assertTrue((0 until n * n).all { s.base.given[it] != 0 || Latin.notes(notes.base.cells[it]) and (1 shl (s.base.answer[it] - 1)) != 0 })
        val kinds = HashMap<String, Int>()
        for (level in listOf(1, 6, 12, 20, 33, 44, 47)) { var k = Skyline.new(level, levelSeed(level, 107)); var c = 0
            while (!Skyline.won(k) && c < 900) { val h = assertNotNull(Skyline.hint(k)); kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1; k = k.copy(base = Latin.follow(k.base, h, true)); c++ }
            assertTrue(Skyline.won(k), "level $level") }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.take(12).joinToString { "${it.key}… ${it.value}" })
    }

    private val game = GameCatalog500.byId("skyscrapers") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "skyscrapers", title = "Skyline", subtitle = "Build the city so the signs see true")
    private fun json(s: SkylineState) = GameSaveJson.encodeToString(SkylineState.serializer(), s)
    private fun StepScreen.cell(n: Int, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Skyline city", w, h); val px = b.width * w; val u = px / (n + 2 * (.95f + .12f)); val o = u * (.95f + .12f)
        return (b.left + (o + (i % n + .5f) * u) / w) to (b.top + (o + (i / n + .5f) * u) / h)
    }
    private val keys = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

    @Test fun skylineOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 23 else 5; val st = Skyline.new(level, levelSeed(level, 107)); StepScreen("sky", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val i = (0 until st.base.n * st.base.n).first { st.base.given[it] == 0 }; val (x, y) = s.cell(st.base.n, i); s.tap(x, y); s.wait(300); s.shot("picked")
            s.key(Key.H); s.wait(900); s.shot("hint") } }
        run { var k = Skyline.new(15, levelSeed(15, 107)); repeat(14) { k = k.copy(base = Latin.follow(k.base, Skyline.hint(k)!!, true)) }; k = Skyline.allNotes(k); val n = k.base.n
            val i = (0 until n * n).first { Latin.value(k.base.cells[it]) == 0 }; val j = (0 until n * n).last { Latin.value(k.base.cells[it]) == 0 }
            k = k.copy(base = Latin.put(k.base, j, (1..n).first { it != k.base.answer[j] }, false))
            for (dark in listOf(false, true)) StepScreen("sky", game, dark, level = 15, save = json(k)).use { s -> s.wait(1400); val (x, y) = s.cell(n, i); s.tap(x, y); s.wait(400); s.shot("mid") } }
        val last = run { var k = Skyline.new(5, levelSeed(5, 107)); while (true) { val nx = k.copy(base = Latin.follow(k.base, Skyline.hint(k)!!, true)); if (Skyline.won(nx)) break; k = nx }; k }
        val gap = last.base.cells.indices.first { Latin.value(last.base.cells[it]) == 0 }
        StepScreen("sky", game, false, level = 5, save = json(last)).use { s -> s.wait(1400); val (x, y) = s.cell(last.base.n, gap); s.tap(x, y); s.wait(200); s.key(keys[last.base.answer[gap] - 1]); s.wait(700); s.shot("solved"); s.wait(2600); s.shot("won"); assertEquals(6, s.store.statsFor(game).currentLevel) }
        StepScreen("sky", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("sky", game, true, 2340, 1080, 2.75f, level = 44).use { s -> s.wait(1400); s.key(Key.H); s.wait(900); s.shot("side") }
        StepScreen("sky", game, false, 720, 1280, 2.1f, level = 41).use { it.wait(1400); it.shot("small") }
        StepScreen("sky", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1800); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
