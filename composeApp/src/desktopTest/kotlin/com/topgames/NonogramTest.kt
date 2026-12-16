package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTimedValue

class NonogramTest {
    @Test fun everyPictureCanBeSolvedLineByLine() {
        val names = Nono.pictures.map { it.name }; assertTrue(names.size >= 60); assertEquals(names.size, names.toSet().size)
        for (p in Nono.pictures) { assertEquals(1, p.art.map { it.length }.toSet().size, p.name); assertTrue(p.art.joinToString("").all { it in ".roygdlbcnpvwksemt" }, p.name); assertTrue(p.art[0].length <= 15 && p.art.size <= 15); assertTrue(Nono.lineSolves(p.art), p.name) }
        repeat(5) { Nono.ornament(3, Random(it)) }
        for (g in 0..3) { val times = (1..30).map { seed -> val (p, t) = measureTimedValue { Nono.ornament(g, Random(seed)) }; assertTrue(Nono.lineSolves(p.art)); if (seed < 3) println(p.name + "\n" + p.art.joinToString("\n")); t.inWholeMilliseconds }; println("    ${Nono.Grades[g]}: ${times.average().toInt()} ms, worst ${times.max()}") }
    }

    private fun solve(start: NonoState, until: Int = 999): NonoState { var s = start; var n = 0; while (!Nono.won(s) && n++ < until) { val h = assertNotNull(Nono.hint(s), "level ${s.level} stuck"); assertTrue(h.words.length <= 110, h.words); for (i in h.at) assertEquals(h.put == NonoState.FILLED, s.full(i), h.words); s = Nono.follow(s, h) }; return s }

    @Test fun hintsLeadHomeAndMistakesAreGentle() {
        for (level in 1..110) assertTrue(Nono.won(solve(Nono.new(level, levelSeed(level, 41))))); for (g in 0..3) for (seed in 1..8) assertTrue(Nono.won(solve(Nono.new(1, seed, true, g))))
        val s = Nono.new(1, 5); val empty = s.cells.indices.first { !s.full(it) }; val (a, wrong) = Nono.paint(s, listOf(empty), NonoState.FILLED, true, true); assertEquals(setOf(empty), wrong); assertEquals(NonoState.CROSS, a.cells[empty]); assertEquals(1, a.slips)
        val (b, none) = Nono.paint(s, listOf(empty), NonoState.FILLED, false, false); assertTrue(none.isEmpty()); assertTrue(Nono.hint(b)!!.wrong); assertEquals(s.cells, Nono.undo(b).cells); assertEquals(b.cells, Nono.redo(Nono.undo(b)).cells)
        assertEquals(listOf(true, false, false), Nono.ticks(listOf(2, 1, 2, 0, 0, 1, 1, 0), listOf(1, 1, 2))); assertEquals(listOf(false, false, true), Nono.ticks(listOf(0, 1, 0, 0, 0, 2, 1, 1), listOf(1, 1, 2)))
        assertEquals(b, GameSaveJson.decodeFromString(NonoState.serializer(), GameSaveJson.encodeToString(NonoState.serializer(), b)))
    }

    private fun json(s: NonoState) = GameSaveJson.encodeToString(NonoState.serializer(), s)
    @Test fun nonogramOnScreen() {
        val g = GameCatalog500.byId("nonogram_picross")!!
        for (dark in listOf(false, true)) StepScreen("nono", g, dark, level = if (dark) 30 else 3).use { s -> s.wait(1000); s.shot("start"); s.draw(listOf(.55f to .55f, .75f to .55f)) { s.shot("drag") }; s.wait(500); s.shot("after"); s.tap(if (dark) .44f else .62f, .955f); s.wait(700); s.shot("hint") }
        for ((k, level) in listOf(25, 58, 70).withIndex()) { val half = solve(Nono.new(level, 1), listOf(12, 7, 8)[k]); StepScreen("nono", g, k == 1, level = level, save = json(half)).use { s -> s.wait(1000); s.shot("mid$level"); if (level > 60) { s.tap(.66f, .955f); s.wait(300); s.shot("near"); s.press(.6f, .6f); s.wait(500); s.shot("held"); s.release(.6f, .6f) } } }
        for (level in listOf(20, 68)) { var near = Nono.new(level, 1); while (true) { val t = Nono.follow(near, Nono.hint(near)!!); if (Nono.won(t)) break; near = t }
            for (dark in listOf(false, true)) StepScreen("nono", g, dark, level = level, save = json(near)).use { s -> s.wait(900); s.tap(.44f, .955f); s.wait(600); s.tap(.75f, .965f); s.wait(1000); s.shot("turn$level"); s.wait(1600); s.shot("bloom$level"); if (!dark) { s.wait(2000); s.shot("won$level"); assertEquals(level + 1, s.store.statsFor(g).currentLevel) } } }
        StepScreen("nono", g, false, level = 45, endless = true, options = """{"grade":2}""").use { s -> s.until { false == s.store.state.value.toString().isEmpty() }; s.wait(1500); s.shot("endless"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("nono", g, false, 1280, 800, 1f, level = 60, save = json(solve(Nono.new(60, 1), 14))).use { s -> s.wait(900); s.shot("desk") }
        StepScreen("nono", g, true, 2340, 1080, 2.75f, level = 33).use { s -> s.wait(900); s.shot("side") }
        StepScreen("nono", g, false, 720, 1280, 2.1f, level = 72, save = json(solve(Nono.new(72, 1), 9))).use { s -> s.wait(900); s.shot("small") }
    }
    @Test fun nonogramGuide() { val g = GameCatalog500.byId("nonogram_picross")!!; StepScreen("nono", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } } }
}
