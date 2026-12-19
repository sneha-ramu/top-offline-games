package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTime

class WordSearchTest {
    init { WordTestFiles.load("themes") }
    private fun json(s: WordSearchState) = GameSaveJson.encodeToString(WordSearchState.serializer(), s)

    @Test fun everyGridIsFairAndQuick() {
        println("    themes: ${WordSearch.themes.size}")
        assertTrue(WordSearch.themes.size >= 60)
        for (t in WordSearch.themes) assertTrue(t.words.size >= 14 && t.words.toSet().size == t.words.size, t.name)
        var slowest = 0L
        for (lv in listOf(1, 3, 8, 15, 30, 50, 70, 100, 150, 300)) repeat(25) { k ->
            val plan = WordSearch.plan(lv); var s: WordSearchState? = null
            val t = measureTime { s = WordSearch.build(WordSearch.themes[(lv * 7 + k) % WordSearch.themes.size], plan, lv * 1000 + k) }; slowest = maxOf(slowest, t.inWholeMilliseconds)
            val g = s!!
            assertEquals(plan.size * plan.size, g.letters.length); assertTrue(g.words.size >= minOf(plan.count, 3))
            for (w in g.words) {
                assertTrue(w.dir < plan.dirs, "level $lv uses a direction it should not"); assertEquals(1, WordSearch.occurrences(g, w.word), "${w.word} is in the grid more than once")
                assertEquals(w.word, WordSearch.cells(g.size, w).map { g.letters[it] }.joinToString(""))
            }
        }
        println("    slowest grid: $slowest ms"); assertTrue(slowest < 300)
    }

    @Test fun dragsCircleWordsEitherWay() {
        var s = WordSearch.new(30); val w = s.words[0]; val cells = WordSearch.cells(s.size, w)
        assertEquals(cells, WordSearch.line(s.size, cells.first(), cells.last()))
        assertNull(WordSearch.line(s.size, 0, s.size + 2), "a knight's move is not a line")
        assertNull(WordSearch.circle(s, cells.dropLast(1)), "part of a word is not enough")
        s = WordSearch.circle(s, cells.reversed())!!.first; assertEquals(listOf(0), s.found)
        assertNull(WordSearch.circle(s, cells), "a found word is not found twice")
        for (i in s.words.indices.drop(1)) s = WordSearch.circle(s, WordSearch.cells(s.size, s.words[i]))!!.first
        assertTrue(WordSearch.won(s)); assertEquals(3, WordSearch.stars(s))
    }

    @Test fun hintsPointTheWay() {
        val r = Random(9)
        repeat(100) {
            var s = WordSearch.endless(r.nextInt(4), r.nextInt())
            while (!WordSearch.won(s)) {
                val (words, i) = WordSearch.hint(s)!!; assertTrue(words.endsWith(".") && words.contains("row") && words.contains(s.words[i].shown.uppercase()))
                s = WordSearch.point(s, i); s = WordSearch.circle(s, WordSearch.cells(s.size, s.words[i]))!!.first
            }
            assertEquals(1, WordSearch.stars(s))
        }
    }

    @Test fun levelsGrowGently() {
        var last = 0
        for (lv in 1..200) { val p = WordSearch.plan(lv); assertTrue(p.size >= last && p.size <= last + 1 || last == 0); last = p.size }
        assertEquals(8, WordSearch.plan(1).size); assertEquals(2, WordSearch.plan(1).dirs); assertEquals(14, WordSearch.plan(200).size)
        assertEquals(WordSearch.daily(20100), WordSearch.daily(20100)); assertNotEquals(WordSearch.daily(20100).letters, WordSearch.daily(20101).letters)
        assertEquals(WordSearch.themes.size, (1..WordSearch.themes.size).map { WordSearch.themeFor(it) }.toSet().size, "the first levels go through every theme once")
    }

    @Test fun swipeCanEndOnTheReleaseEvent() {
        val game = assertNotNull(GameCatalog500.byId("word_search"))
        val board = WordSearch.new(1)
        val path = WordSearch.cells(board.size, board.words.first())
        StepScreen("wordFastLift", game, w = 360, h = 760, density = 1f, save = json(board)).use { screen ->
            screen.wait(960)
            val area = screen.boardSpot("Word Search,", 360, 760)
            val width = minOf(area.width * 360, area.height * 760 * .9f)
            val step = width * .86f * .94f / board.size
            val centreY = area.center.y + (width / .9f - width) * .5f / 760
            fun x(i: Int) = area.center.x + (i % board.size + .5f - board.size * .5f) * step / 360
            fun y(i: Int) = centreY + (i / board.size + .5f - board.size * .5f) * step / 760
            screen.press(x(path.first()), y(path.first()))
            screen.wait(32)
            // No intervening Move. The lift carries the last letter.
            screen.release(x(path.last()), y(path.last()))
            screen.wait(720)
            val store = screen.store
            store.onAppBackgrounded()
            val save = assertNotNull(store.loadGameJson(store.saveSlotFor(game.id)))
            assertEquals(listOf(0), GameSaveJson.decodeFromString(WordSearchState.serializer(), save).found)
        }
    }

    @Test fun searchOnScreen() {
        val g = GameCatalog500.byId("word_search")!!
        val st = WordSearch.new(30)
        for (dark in listOf(false, true)) StepScreen("search", g, dark, level = 30, save = json(st)).use { s ->
            s.wait(1300); s.shot("start")
        }
        val some = st.copy(found = listOf(0, 2, 4), seconds = 40)
        StepScreen("search", g, false, level = 30, save = json(some)).use { s -> s.wait(1000); s.shot("mid"); s.tap(.17f, .955f); s.wait(600); s.shot("hint"); s.tap(.75f, .955f); s.wait(600); s.shot("hinted") }
        val nearly = st.copy(found = st.words.indices.drop(1).toList(), seconds = 90)
        StepScreen("search", g, true, level = 30, save = json(nearly)).use { s -> s.wait(1000); s.shot("nearly") }
        StepScreen("search", g, false, level = 30, save = json(st.copy(found = st.words.indices.toList(), seconds = 90))).use { s -> s.wait(1200); s.shot("win"); s.wait(2600); s.shot("won"); assertEquals(31, s.store.statsFor(g).currentLevel) }
        StepScreen("search", g, false, level = 1, save = json(WordSearch.new(1))).use { s -> s.wait(1200); s.shot("level1") }
        StepScreen("search", g, false, level = 1, endless = true, save = json(WordSearch.endless(3, 5))).use { s -> s.wait(1200); s.shot("huge") }
        StepScreen("search", g, false, 1280, 800, 1f, level = 30, save = json(some)).use { it.wait(1200); it.shot("desk") }
        StepScreen("search", g, true, 2340, 1080, 2.75f, level = 30, save = json(some)).use { it.wait(1200); it.shot("side") }
        StepScreen("search", g, false, 720, 1280, 2.1f, level = 30, save = json(some)).use { it.wait(1200); it.shot("small") }
        StepScreen("search", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
