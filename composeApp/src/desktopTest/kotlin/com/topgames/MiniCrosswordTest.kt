package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTime

class MiniCrosswordTest {
    init { WordTestFiles.load("minis", "clues", "dictionary") }
    private fun json(s: MiniState) = GameSaveJson.encodeToString(MiniState.serializer(), s)

    @Test fun everyGridIsFairAndClued() {
        val grids = MiniCrossword.grids; println("    grids: ${grids.size}, by kind ${grids.groupingBy { MiniCrossword.gradeOf(it) }.eachCount()}")
        assertTrue(grids.size >= 240, "only ${grids.size} grids")
        assertEquals(grids.size, grids.toSet().size, "a grid is listed twice")
        val t = measureTime { for (g in grids) {
            val all = MiniCrossword.entries(g)
            for (i in 0 until 25) if (g[i] != '#') { assertTrue(all.count { i in it.cells && it.across } == 1 && all.count { i in it.cells && !it.across } == 1, "square $i of $g is not in one across and one down answer") }
            assertEquals(all.size, all.map { it.answer }.toSet().size, "an answer is used twice in $g")
            for (e in all) { assertTrue(e.answer in MiniCrossword.clues, "${e.answer} has no clue"); assertTrue(e.answer in WordBank.words, "${e.answer} is not a word"); assertTrue(e.answer.length in 3..5) }
        } }
        println("    numbering every grid took ${t.inWholeMilliseconds} ms")
        for ((w, c) in MiniCrossword.clues) { assertTrue(c.isNotBlank() && c.length <= 40, "clue for $w: $c"); assertFalse(c.lowercase().split(" ", ",").contains(w), "the clue for $w gives it away") }
    }

    @Test fun typingMovesAlong() {
        val g = MiniCrossword.grids.first(); var s = MiniCrossword.fromPuzzle(0)
        val first = MiniCrossword.entries(g).first(); assertTrue(first.across); assertEquals(first.cells.first(), s.cursor)
        for (ch in first.answer) s = MiniCrossword.type(s, ch)
        assertTrue(first.cells.all { s.typed[it] == g[it] }); assertNotEquals(first, MiniCrossword.entryAt(s), "the cursor moves on to the next answer")
        s = MiniCrossword.tap(s, first.cells[1]); assertEquals(first.cells[1], s.cursor)
        val turned = MiniCrossword.tap(s, first.cells[1]); assertFalse(turned.across, "a second tap turns to down")
        s = MiniCrossword.back(s); assertEquals(' ', s.typed[first.cells[1]])
        s = MiniCrossword.type(s, 'q'); s = MiniCrossword.check(s); if (g[first.cells[1]] != 'q') assertTrue(first.cells[1] in s.wrong)
        s = MiniCrossword.revealAll(s); assertTrue(MiniCrossword.solved(s)); assertTrue(s.given.isNotEmpty()); assertEquals(1, MiniCrossword.stars(s))
        val clean = MiniCrossword.fromPuzzle(0).copy(typed = g, seconds = 80); assertEquals(3, MiniCrossword.stars(clean))
    }

    @Test fun hintsFinishEveryGrid() {
        val r = Random(3)
        repeat(150) {
            var s = MiniCrossword.fromPuzzle(r.nextInt(MiniCrossword.grids.size))
            // Write some wrong letters first, as a player might.
            repeat(4) { val c = (0 until 25).filter { s.grid[it] != '#' }.random(r); s = s.copy(typed = s.typed.substring(0, c) + 'z' + s.typed.substring(c + 1)) }
            var n = 0
            while (!MiniCrossword.solved(s)) { val h = MiniCrossword.hint(s)!!; assertTrue(h.words.endsWith(".") && h.words.length < 120, h.words); s = MiniCrossword.follow(s, h); n++; assertTrue(n < 60) }
        }
    }

    @Test fun levelsRiseGently() {
        val order = MiniCrossword.levelOrder; assertEquals(MiniCrossword.grids.size, order.toSet().size)
        assertTrue((1..30).all { MiniCrossword.gradeOf(MiniCrossword.grids[MiniCrossword.puzzleFor(it)]) == 0 }, "the first levels use short words")
        assertTrue((31..60).any { MiniCrossword.gradeOf(MiniCrossword.grids[MiniCrossword.puzzleFor(it)]) == 1 })
        assertTrue((1..2000).all { MiniCrossword.puzzleFor(it) in MiniCrossword.grids.indices })
        assertEquals(MiniCrossword.daily(20100), MiniCrossword.daily(20100)); assertNotEquals(MiniCrossword.daily(20100).puzzle, MiniCrossword.daily(20101).puzzle)
        repeat(30) { assertEquals(0, MiniCrossword.gradeOf(MiniCrossword.endless(0, it + 1).grid)) }
    }

    @Test fun miniOnScreen() = with(WordTestFiles) {
        val g = GameCatalog500.byId("mini_crossword")!!
        val st = MiniCrossword.new(40); val all = MiniCrossword.entries(st.grid)
        for (dark in listOf(false, true)) StepScreen("mini", g, dark, level = 40, save = json(st)).use { s ->
            s.wait(1200); s.shot("start"); s.typeWord(all[0].answer); s.wait(300); s.shot("typed"); s.key(Key.Spacebar); s.wait(200); s.shot("turned")
        }
        val half = all.take(3).fold(st) { t, e -> e.cells.fold(t) { u, c -> u.copy(typed = u.typed.substring(0, c) + u.grid[c] + u.typed.substring(c + 1)) } }.copy(seconds = 74)
        val wrongCell = all[4].cells[1]; val withWrong = half.copy(typed = half.typed.substring(0, wrongCell) + 'q' + half.typed.substring(wrongCell + 1), cursor = all[4].cells[2], across = all[4].across)
        StepScreen("mini", g, false, level = 40, save = json(withWrong)).use { s -> s.wait(1000); s.shot("mid"); s.tap(.12f, .955f); s.wait(500); s.shot("checked"); s.tap(.5f, .955f); s.wait(700); s.shot("hint"); s.tap(.75f, .955f); s.wait(500); s.shot("hinted") }
        val lastCell = (0 until 25).last { st.grid[it] != '#' }
        val nearly = st.copy(typed = st.grid.substring(0, lastCell) + ' ' + st.grid.substring(lastCell + 1), cursor = lastCell, seconds = 95)
        StepScreen("mini", g, false, level = 40, save = json(nearly)).use { s -> s.wait(1000); s.key(keys.getValue(st.grid[lastCell])); s.wait(700); s.shot("win"); s.wait(2600); s.shot("won"); assertEquals(41, s.store.statsFor(g).currentLevel) }
        StepScreen("mini", g, true, level = 40, save = json(withWrong)).use { s -> s.wait(1000); s.tap(.3f, .955f); s.wait(600); s.shot("reveal") }
        StepScreen("mini", g, false, level = 1, endless = true, save = json(nearly.copy(endless = true, done = 3))).use { s -> s.wait(1000); s.key(keys.getValue(st.grid[lastCell])); s.wait(5200); s.shot("next") }
        StepScreen("mini", g, false, 1280, 800, 1f, level = 40, save = json(half)).use { it.wait(1200); it.shot("desk") }
        StepScreen("mini", g, true, 2340, 1080, 2.75f, level = 40, save = json(half)).use { it.wait(1200); it.shot("side") }
        StepScreen("mini", g, false, 720, 1280, 2.1f, level = 40, save = json(half)).use { it.wait(1200); it.shot("small") }
        StepScreen("mini", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
