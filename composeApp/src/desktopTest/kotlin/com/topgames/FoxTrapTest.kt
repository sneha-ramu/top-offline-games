package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class FoxTrapTest {
    private fun playPlan(s0: FoxTrapState): FoxTrapState { var s = s0; val plan = FoxTrap.solve(s0)!!; for (c in plan) s = FoxTrap.place(s, c); return s }

    @Test fun everyMeadowCanBeWonAndComesQuickly() {
        repeat(3) { FoxTrap.new(30, it + 1) }
        var last = 0.0
        for (level in listOf(1, 2, 3, 5, 8, 10, 12, 18, 22, 25, 33, 40, 41, 60, 90)) {
            val runs = (0 until 8).map { k -> measureTimedValue { FoxTrap.new(level, levelSeed(level, 83) + k * 13) } }
            for ((s, _) in runs) { val end = playPlan(s); assertEquals(FoxTrap.TRAPPED, FoxTrap.status(end), "level $level"); assertTrue(s.par >= 2); assertEquals(s.par, FoxTrap.fences(end)) }
            val pars = runs.map { it.value.par }
            println("    L$level: ${FoxTrap.Brains[runs[0].value.brain]}, par ${pars.min()}..${pars.max()} (avg ${"%.1f".format(pars.average())}), rocks ${runs.map { r -> r.value.start.take(121).count { it == 1 } }.average()}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
            last = pars.average()
        }
        for (g in 0..3) { val runs = (0 until 6).map { k -> measureTimedValue { FoxTrap.new(1, 900 + k, true, g) } }; runs.forEach { assertEquals(FoxTrap.TRAPPED, FoxTrap.status(playPlan(it.value))) }
            println("    grade ${FoxTrap.Grades[g]}: par ${runs.map { it.value.par }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}") }
        assertEquals(FoxTrap.new(40, 7), FoxTrap.new(40, 7))
    }

    /** A bot that only follows hints traps every fox; after a bad fence the hint says to undo, and following that gets back on track. */
    @Test fun hintsTrapTheFox() {
        val kinds = HashMap<String, Int>(); var won = 0
        for (level in (1..24) + listOf(30, 45, 70)) {
            var s = FoxTrap.new(level, levelSeed(level, 83)); var steps = 0
            // A careless first fence far from the fox, so hints must cope.
            val far = (0 until 121).first { FoxTrap.free(s, it) && it / 11 == 0 }; s = FoxTrap.place(s, far)
            while (FoxTrap.status(s) != FoxTrap.TRAPPED && steps < 40) {
                val h = assertNotNull(FoxTrap.hint(s), "level $level"); assertTrue(h.words.length <= 100, h.words); kinds[h.words.take(24)] = (kinds[h.words.take(24)] ?: 0) + 1
                s = FoxTrap.follow(s, h); steps++
            }
            assertEquals(FoxTrap.TRAPPED, FoxTrap.status(s), "level $level"); won++
        }
        println("    won $won; hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = FoxTrap.new(12, 5); val m = FoxTrap.meadow(a); val fox = FoxTrap.fox(a)
        assertSame(a, FoxTrap.place(a, fox)); val rock = (0 until 121).firstOrNull { a.cells[it] == FoxTrap.ROCK }; if (rock != null) assertSame(a, FoxTrap.place(a, rock))
        val spot = (0 until 121).first { FoxTrap.free(a, it) && it !in m.near[fox] }
        val b = FoxTrap.place(a, spot); assertEquals(FoxTrap.FENCE, b.cells[spot]); assertEquals(1, FoxTrap.turn(b)); assertTrue(FoxTrap.fox(b) in m.near[fox] || a.brain == 0)
        assertEquals(a.cells, FoxTrap.undo(b).cells); assertEquals(b.cells, FoxTrap.redo(FoxTrap.undo(b)).cells); assertEquals(a.start, FoxTrap.restart(b).cells)
        // A fox that reaches the edge gets away, and undo brings it back.
        var s = a; while (FoxTrap.status(s) == FoxTrap.PLAYING) { val c = (0 until 121).first { FoxTrap.free(s, it) && it / 11 == 10 && it % 11 > 3 }; s = FoxTrap.place(s, c) }
        if (FoxTrap.status(s) == FoxTrap.AWAY) { assertTrue(m.edge[FoxTrap.fox(s)]); assertTrue(FoxTrap.hint(s)!!.wrong); assertEquals(FoxTrap.PLAYING, FoxTrap.status(FoxTrap.undo(s))) }
        assertEquals(3, FoxTrap.stars(a)); assertEquals(b, GameSaveJson.decodeFromString(FoxTrapState.serializer(), GameSaveJson.encodeToString(FoxTrapState.serializer(), b)))
    }

    private fun json(s: FoxTrapState) = GameSaveJson.encodeToString(FoxTrapState.serializer(), s)
    /** Where hex [i] is on the screen, as fractions. */
    private fun StepScreen.hex(i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Fox meadow", w, h); val px = b.width * w; val r = px / ((11 + .5f) * 1.7320508f + 2 * .62f)
        val x = i % 11; val y = i / 11; val cx = .62f * r + 1.7320508f * r * (x + .5f + if (y % 2 == 1) .5f else 0f); val cy = .62f * r + r + y * 1.5f * r
        return (b.left + cx / w) to (b.top + cy / h)
    }
    private fun near(s0: FoxTrapState, left: Int): FoxTrapState { var s = s0; val plan = FoxTrap.solve(s0)!!; for (c in plan.dropLast(left)) s = FoxTrap.place(s, c); return s }

    @Test fun foxOnScreen() {
        val g = GameCatalog500.byId("trap_path_hex_fox")!!
        for (dark in listOf(false, true)) { val level = if (dark) 30 else 3; val st = FoxTrap.new(level, levelSeed(level, 83)); StepScreen("fox", g, dark, level = level).use { s ->
            s.wait(1400); s.shot("start")
            val c = FoxTrap.solve(st)!!.first(); val (x, y) = s.hex(c); s.tap(x, y); s.wait(120); s.shot("drop"); s.wait(500); s.shot("hopped")
            s.key(Key.H); s.wait(900); s.shot("hint"); s.tap(.75f, .965f); s.wait(800); s.shot("hint_done") } }
        val last = near(FoxTrap.new(6, levelSeed(6, 83)), 1); val c = FoxTrap.solve(last)!!.first()
        for (dark in listOf(false, true)) StepScreen("fox", g, dark, level = 6, save = json(last)).use { s ->
            s.wait(1300); val (x, y) = s.hex(c); s.tap(x, y); s.wait(700); s.shot("trapped"); s.wait(800); s.shot("joy"); if (!dark) { s.wait(2400); s.shot("won"); assertEquals(7, s.store.statsFor(g).currentLevel) } }
        // Running away: fence far off until the fox reaches the edge.
        run { var a = FoxTrap.new(20, levelSeed(20, 83)); while (FoxTrap.status(a) == FoxTrap.PLAYING) { val nx = FoxTrap.place(a, (0 until 121).first { FoxTrap.free(a, it) && it / 11 == 10 }); if (FoxTrap.status(nx) == FoxTrap.AWAY) break; a = nx }
            val spot = (0 until 121).first { FoxTrap.free(a, it) && it / 11 == 10 }
            StepScreen("fox", g, false, level = 20, save = json(a)).use { s -> s.wait(1200); val (x, y) = s.hex(spot); s.tap(x, y); s.wait(520); s.shot("dash"); s.wait(900); s.shot("away") } }
        StepScreen("fox", g, false, level = 1, endless = true, save = json(last.copy(endless = true, done = 3))).use { s -> s.wait(1200); val (x, y) = s.hex(c); s.tap(x, y); s.wait(4500); s.until(3000) { false }; s.wait(1200); s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("fox", g, false, 1280, 800, 1f, level = 40).use { it.wait(1400); it.shot("desk") }
        StepScreen("fox", g, true, 2340, 1080, 2.75f, level = 60).use { s -> s.wait(1400); s.key(Key.H); s.wait(900); s.shot("side") }
        StepScreen("fox", g, false, 720, 1280, 2.1f, level = 70).use { it.wait(1400); it.shot("small") }
        StepScreen("fox", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
