package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class SudokuTest {
    @Test fun everyPuzzleHasOneAnswerAndComesQuickly() {
        for (size in listOf(Sudoku.Nine, Sudoku.Six)) {
            repeat(5) { for (g in 0..3) Sudoku.make(size, it + 900, g, Sudoku.cluesFor(size, g)) }
            for (grade in 0..if (size.n == 9) 4 else 3) {
                var worst = 0L; var sum = 0L; val hard = HashMap<Int, Int>(); var clues = 0
                for (seed in 1..40) {
                    val (p, t) = measureTimedValue { Sudoku.make(size, seed * 77, grade, Sudoku.cluesFor(size, grade)) }
                    worst = maxOf(worst, t.inWholeMilliseconds); sum += t.inWholeMilliseconds; hard[p.hardest] = (hard[p.hardest] ?: 0) + 1; clues += p.given.count { it != 0 }
                    assertEquals(1, Sudoku.answers(size, p.given.toList()), "grade $grade seed $seed")
                }
                println("    S${size.n} ${Sudoku.Grades[grade]}: ${sum / 40} ms, worst $worst ms, clues ${clues / 40}, hardest step $hard")
            }
        }
    }

    /** Plays level after level only by doing what the hints say. Every hint must be true and the grid must get full. */
    @Test fun hintsAlwaysLeadHome() {
        for (size in listOf(Sudoku.Nine, Sudoku.Six)) for (level in (1..40) + listOf(50, 61, 75, 99, 300)) {
            var s = Sudoku.new(size, level, levelSeed(level, size.n)); var steps = 0
            if (level % 2 == 0) s = Sudoku.allNotes(s)
            while (!Sudoku.won(s)) {
                val h = assertNotNull(Sudoku.hint(s)); assertTrue(steps++ < 400, "stuck at level $level"); assertFalse("hard to see" in h.words, "level $level"); assertTrue(h.words.length <= 124, h.words)
                if (h.put != 0) assertEquals(s.answer[h.at.first()], h.put) else for ((i, m) in h.strike) assertEquals(0, m and (1 shl (s.answer[i] - 1)), "level $level strikes the answer: ${h.words}")
                s = Sudoku.follow(s, h, true)
                for (i in s.cells.indices) if (level % 2 == 0 && Sudoku.value(s.cells[i]) == 0) assertTrue(Sudoku.notes(s.cells[i]) and (1 shl (s.answer[i] - 1)) != 0)
            }
        }
    }

    @Test fun undoRedoNotesAndSaves() {
        val a = Sudoku.new(Sudoku.Nine, 3, 5); val i = a.cells.indexOf(0); val v = a.answer[i]
        val mate = Sudoku.Nine.peers[i].first { a.cells[it] == 0 }
        val b = Sudoku.note(a, mate, v); val c = Sudoku.put(b, i, v, true)
        assertEquals(0, Sudoku.notes(c.cells[mate]), "the note is tidied away"); assertEquals(b.cells, Sudoku.undo(c).cells); assertEquals(c.cells, Sudoku.redo(Sudoku.undo(c)).cells); assertEquals(a.cells, Sudoku.undo(Sudoku.undo(c)).cells)
        assertTrue(Sudoku.notes(Sudoku.put(b, i, v, false).cells[mate]) != 0)
        val w = Sudoku.put(a, i, v % 9 + 1, true); assertEquals(1, w.slips); assertTrue(assertNotNull(Sudoku.hint(w)).wrong); assertEquals(a.cells, Sudoku.follow(w, Sudoku.hint(w)!!, true).cells)
        assertEquals(c, GameSaveJson.decodeFromString(SudokuState.serializer(), GameSaveJson.encodeToString(SudokuState.serializer(), c)))
        val given = a.given.indexOfFirst { it != 0 }; assertSame(a, Sudoku.put(a, given, 1, true))
    }

    /** Where cell ([c], [r]) of an n by n board is on the upright phone screen, and where a number key is. */
    private fun cell(c: Int, r: Int, n: Int) = (.0305f + (c + .5f) / n * .939f) to (.5125f + ((r + .5f) / n - .5f) * .939f * 1080f / 2340f)
    private fun StepScreen.tapCell(i: Int, n: Int) = cell(i % n, i / n, n).let { (x, y) -> tap(x, y) }
    private fun StepScreen.key(v: Int, n: Int) = tap(.0305f + .939f * (v - .5f) / n, .868f)
    private fun json(s: SudokuState) = GameSaveJson.encodeToString(SudokuState.serializer(), s)
    private fun nearlyDone(size: SudokuSize, level: Int, salt: Int, open: Int = 1): SudokuState { var near = Sudoku.new(size, level, levelSeed(level, salt)); while (near.cells.count { Sudoku.value(it) == 0 } > open) near = Sudoku.follow(near, Sudoku.hint(near)!!, true); return near.copy(slips = 0, hints = 0) }

    private fun phone(name: String, id: String, size: SudokuSize, salt: Int, tag: String = "", options: String? = null) {
        val g = GameCatalog500.byId(id)!!; val n = size.n
        fun open(dark: Boolean, level: Int, save: SudokuState? = null, endless: Boolean = false) = StepScreen(name + tag, g, dark, level = level, endless = endless, save = save?.let { json(it) }, options = options)
        for (dark in listOf(false, true)) open(dark, if (dark) 20 else 3).use { s ->
            s.wait(1200); s.shot("start"); val st = Sudoku.new(size, if (dark) 20 else 3, levelSeed(if (dark) 20 else 3, salt)); val i = st.cells.indices.filter { st.cells[it] == 0 }.let { it[it.size / 2] }
            s.tapCell(i, n); s.wait(300); s.shot("picked"); s.key(st.answer[i], n); s.wait(60); s.shot("put"); s.wait(400)
            s.key(st.answer[i] % n + 1, n); s.wait(500); s.shot("wrong"); s.tap(.72f, .95f); s.wait(600); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.tap(.72f, .95f); s.wait(600); s.shot("hint2")
        }
        open(false, 45, Sudoku.allNotes(Sudoku.new(size, 45, levelSeed(45, salt)))).use { s -> s.wait(1200); s.key(2, n); s.wait(300); s.shot("notes") }
        val near = nearlyDone(size, 7, salt); val z = near.cells.indexOfFirst { Sudoku.value(it) == 0 }
        open(false, 7, near).use { s -> s.wait(1100); s.tapCell(z, n); s.wait(100); s.key(near.answer[z], n); s.wait(380); s.shot("wave"); if (options == null) { s.wait(2600); s.shot("won"); assertEquals(8, s.store.statsFor(g).currentLevel) } }
        if (options != null) return
        open(false, 1, near.copy(endless = true, done = 4), true).use { s -> s.wait(1100); s.tapCell(z, n); s.wait(100); s.key(near.answer[z], n); s.wait(5200); s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen(name, g, false, 1280, 800, 1f, level = 8).use { it.wait(1200); it.tap(.62f, .55f); it.wait(300); it.shot("desk") }
        StepScreen(name, g, true, 2340, 1080, 2.75f, level = 8).use { it.wait(1200); it.shot("side") }
        StepScreen(name, g, false, 720, 1280, 2.1f, level = 12).use { it.wait(1200); it.tap(.6f, .42f); it.wait(300); it.shot("small") }
    }
    private fun guides(name: String, id: String, pages: Int) { val g = GameCatalog500.byId(id)!!; StepScreen(name, g, false, guide = true).use { s -> for (p in 0 until pages) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } } }

    @Test fun classicOnScreen() = phone("sudo", "sudoku_classic", Sudoku.Nine, 23)
    @Test fun guidesOnScreen() { guides("sudo", "sudoku_classic", 4); guides("mini", "mini_sudoku_6x6", 3) }
    @Test fun miniOnScreen() { phone("mini", "mini_sudoku_6x6", Sudoku.Six, 31); phone("mini", "mini_sudoku_6x6", Sudoku.Six, 31, "pic", """{"pictures":1}""") }
}
