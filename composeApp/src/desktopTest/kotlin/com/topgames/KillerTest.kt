package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class KillerTest {
    @Test fun everyPuzzleIsSolvedByPlainSteps() {
        repeat(2) { Killer.new(20, it + 1) }
        for (level in listOf(1, 2, 3, 4, 7, 10, 11, 14, 20, 25, 26, 30, 50)) {
            val runs = (0 until 5).map { k -> measureTimedValue { Killer.new(level, levelSeed(level, 101) + k * 13) } }
            for ((s, _) in runs) {
                val cagesOf = Killer.cageCells(s.cages)
                for ((k, cells) in cagesOf.withIndex()) { assertEquals(s.sums[k], cells.sumOf { s.base.answer[it] }); assertEquals(cells.size, cells.map { s.base.answer[it] }.toSet().size); assertTrue(cells.size in 1..6) }
                // Plain steps alone reach the one answer, so it is the only one.
                val v = IntArray(81) { s.base.given[it] }; val h = Killer.solve(cagesOf, s.sums, v, s.grade + 1); assertTrue(h >= 0, "level $level"); assertEquals(s.base.answer, v.toList())
            }
            val v = runs.map { it.value }
            println("    L$level ${Killer.Grades[v[0].grade]}: givens ${v.map { s -> s.base.given.count { it != 0 } }}, cages ${v.map { Killer.cageCells(it.cages).size }}, hardest ${v.map { Killer.Skills[it.hardest] }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        assertEquals(Killer.new(40, 7), Killer.new(40, 7))
    }

    @Test fun cagesAndHints() {
        assertEquals(listOf(0b11), Killer.combos(2, 3)); assertEquals(2, Killer.combos(2, 5).size); assertEquals(listOf(0b111111111), Killer.combos(9, 45))
        val s = Killer.new(12, 3); assertEquals(s, GameSaveJson.decodeFromString(KillerState.serializer(), GameSaveJson.encodeToString(KillerState.serializer(), s)))
        val i = (0 until 81).first { s.base.given[it] == 0 }; val wrong = (1..9).first { it != s.base.answer[i] }
        val bad = Killer.put(s, i, wrong, true); assertTrue(Killer.hint(bad)!!.wrong); assertEquals(1, bad.base.slips)
        assertEquals(s.base.cells, Killer.undo(bad).base.cells)
        val notes = Killer.allNotes(s); assertTrue((0 until 81).all { s.base.given[it] != 0 || Sudoku.notes(notes.base.cells[it]) and (1 shl (s.base.answer[it] - 1)) != 0 })
        assertTrue(Killer.helper(s, s.cages[i]).any { it.second })
        val kinds = HashMap<String, Int>()
        for (level in listOf(1, 5, 12, 20, 27, 40)) { var k = Killer.new(level, levelSeed(level, 101)); var n = 0
            while (!Killer.won(k) && n < 900) { val h = assertNotNull(Killer.hint(k)); assertFalse(h.words.startsWith("This one is hard"), "level $level: ${h.words}"); kinds[h.words.take(20)] = (kinds[h.words.take(20)] ?: 0) + 1; k = Killer.follow(k, h, true); n++ }
            assertTrue(Killer.won(k), "level $level") }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.take(14).joinToString { "${it.key}… ${it.value}" })
    }

    private val game = GameCatalog500.byId("killer_sudoku") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "killer_sudoku", title = "Killer Sudoku", subtitle = "Sudoku with cages that add up")
    private fun json(s: KillerState) = GameSaveJson.encodeToString(KillerState.serializer(), s)
    private fun StepScreen.cell(i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Killer Sudoku board", w, h); val px = b.width * w; val rim = px * .045f; val u = (px - 2 * rim) / 9; return (b.left + (rim + (i % 9 + .5f) * u) / w) to (b.top + (rim + (i / 9 + .5f) * u) / h * w / w) }

    @Test fun killerOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 26 else 3; val st = Killer.new(level, levelSeed(level, 101)); StepScreen("killer", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val i = (0 until 81).first { st.base.given[it] == 0 }; val (x, y) = s.cell(i); s.tap(x, y); s.wait(300); s.shot("picked")
            s.key(Key.H); s.wait(900); s.shot("hint") } }
        // Half way, with notes, a mistake shown, and the helper on a cage.
        run { var k = Killer.new(14, levelSeed(14, 101)); repeat(30) { val h = Killer.hint(k)!!; k = Killer.follow(k, h, true) }; k = Killer.allNotes(k)
            val i = (0 until 81).first { Sudoku.value(k.base.cells[it]) == 0 }; val j = (0 until 81).last { Sudoku.value(k.base.cells[it]) == 0 }
            k = Killer.put(k, j, (1..9).first { it != k.base.answer[j] }, false)
            StepScreen("killer", game, false, level = 14, save = json(k)).use { s -> s.wait(1400); val (x, y) = s.cell(i); s.tap(x, y); s.wait(400); s.shot("mid") }
            StepScreen("killer", game, true, level = 14, save = json(k)).use { s -> s.wait(1400); val (x, y) = s.cell(i); s.tap(x, y); s.wait(400); s.shot("mid") } }
        val last = run { var k = Killer.new(5, levelSeed(5, 101)); while (true) { val h = Killer.hint(k)!!; val n = Killer.follow(k, h, true); if (Killer.won(n)) break; k = n }; k }
        val gap = (0 until 81).first { Sudoku.value(last.base.cells[it]) == 0 }
        StepScreen("killer", game, false, level = 5, save = json(last)).use { s -> s.wait(1400); val (x, y) = s.cell(gap); s.tap(x, y); s.wait(200); s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)[last.base.answer[gap] - 1]); s.wait(700); s.shot("solved"); s.wait(2600); s.shot("won"); assertEquals(6, s.store.statsFor(game).currentLevel) }
        StepScreen("killer", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("killer", game, true, 2340, 1080, 2.75f, level = 20).use { s -> s.wait(1400); s.key(Key.H); s.wait(900); s.shot("side") }
        StepScreen("killer", game, false, 720, 1280, 2.1f, level = 8).use { it.wait(1400); it.shot("small") }
        StepScreen("killer", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1800); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
