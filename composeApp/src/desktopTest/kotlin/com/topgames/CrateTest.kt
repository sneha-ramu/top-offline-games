package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class CrateTest {
    private fun valid(s: CrateState) {
        assertEquals(s.w * s.h, s.map.size); assertEquals(s.goals.size + 1, s.cells.size); assertEquals(s.cells.size, s.cells.toSet().size)
        for (c in s.cells + s.goals) assertEquals(Crate.FLOOR, s.map[c])
        // The room is closed: no floor at the edge or next to the outside.
        for (i in s.map.indices) if (s.map[i] == Crate.FLOOR) for (d in 0..3) { val e = Crate.next(s, i, d); assertTrue(e >= 0 && s.map[e] != 0, "open room") }
    }
    /** Walks to the push spot of [h] and pushes as often as it says. */
    private fun apply(s0: CrateState, h: LogicHint): CrateState {
        var s = s0; val spot = h.because.first(); var at = s.cells[0]
        for (c in Crate.path(s, spot) ?: emptyList()) { s = Crate.walk(s, Crate.dirTo(s, at, c)); at = c }
        assertEquals(spot, s.cells[0]); repeat(h.strike[0] ?: 1) { val before = s.pushes; s = Crate.walk(s, h.put); assertEquals(before + 1, s.pushes) }
        return s
    }

    @Test fun everyWarehouseIsSolvableInParAndComesQuickly() {
        repeat(3) { Crate.new(60, it + 1) }
        for (level in listOf(1, 3, 8, 15, 30, 40, 55, 80, 101, 102, 150)) {
            val runs = (0 until 6).map { k -> measureTimedValue { Crate.new(level, levelSeed(level, 67) + k * 13) } }
            for ((s, _) in runs) { valid(s); val a = Crate.solve(s, 3_000_000); assertEquals(s.par, assertNotNull(a.pushes, "level $level").size, "level $level"); assertFalse(Crate.solved(s)) }
            println("    L$level: par ${runs.map { it.value.par }}, crates ${runs.first().value.goals.size}, room ${runs.first().value.w}x${runs.first().value.h}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (g in 0..3) { val runs = (0 until 5).map { k -> measureTimedValue { Crate.new(1, 500 + k, true, g) } }; runs.forEach { valid(it.value); assertEquals(it.value.par, Crate.solve(it.value, 3_000_000).pushes!!.size) }
            println("    grade ${Crate.Grades[g]}: par ${runs.map { it.value.par }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}") }
        assertEquals(Crate.new(33, 9), Crate.new(33, 9))
    }

    @Test fun hintsFinishInParAndStuckBoardsSaySo() {
        val kinds = HashMap<String, Int>()
        for (level in (1..24) + listOf(40, 60, 90, 120)) {
            var s = Crate.new(level, levelSeed(level, 67)); var n = 0
            while (!Crate.solved(s)) { val h = assertNotNull(Crate.hint(s), "level $level"); assertFalse(h.wrong); assertTrue(h.words.length <= 80, h.words); kinds[h.words.take(24)] = (kinds[h.words.take(24)] ?: 0) + 1; s = apply(s, h); assertTrue(n++ < 80) }
            assertEquals(Crate.new(level, levelSeed(level, 67)).par, s.pushes, "level $level")
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
        // A crate pushed into a corner away from the spots: the hint says to undo.
        val m = listOf("######", "#....#", "#.kc.#", "#...o#", "######"); val w = 6
        val map = m.joinToString("").map { when (it) { '#' -> Crate.WALL; else -> Crate.FLOOR } }
        var s = CrateState(1, 0, false, w, 5, map, listOf(3 * w + 4), listOf(2 * w + 2, 2 * w + 3), 2)
        assertNotNull(Crate.solve(s).pushes); s = Crate.walk(Crate.walk(Crate.walk(s, 2), 1), 0); assertEquals(1 * w + 3, s.cells[1], "crate pushed to the top wall")
        assertNull(Crate.solve(s).pushes)
        assertTrue(Crate.plainlyStuck(s)); assertTrue(assertNotNull(Crate.hint(s)).wrong); assertFalse(Crate.plainlyStuck(Crate.undo(s)))
    }

    @Test fun rulesUndoAndSaves() {
        val a = Crate.new(20, 3); val p = a.cells[0]
        val d = (0..3).first { Crate.floor(a, Crate.next(a, p, it)) && Crate.crateAt(a, Crate.next(a, p, it)) < 0 }
        val s1 = Crate.walk(a, d); assertEquals(Crate.next(a, p, d), s1.cells[0]); assertEquals(1, s1.steps); assertEquals(0, s1.pushes); assertEquals(a.log, s1.log)
        val wall = (0..3).firstOrNull { !Crate.floor(a, Crate.next(a, p, it)) }; if (wall != null) assertEquals(a.cells, Crate.walk(a, wall).cells)
        // Find a push and take it back.
        val h = Crate.hint(a)!!; var s = a; var at = s.cells[0]; for (c in Crate.path(s, h.because.first())!!) { s = Crate.walk(s, Crate.dirTo(s, at, c)); at = c }
        val pushed = Crate.walk(s, h.put); assertEquals(1, pushed.pushes); assertTrue(pushed.log.canUndo)
        val back = Crate.undo(pushed); assertEquals(s.cells, back.cells); assertEquals(0, back.pushes); assertEquals(pushed.cells, Crate.redo(back).cells)
        assertEquals(a.start, Crate.restart(pushed).cells); assertNull(Crate.path(a, a.cells[1]))
        assertEquals(3, Crate.stars(a.copy(pushes = a.par))); assertEquals(1, Crate.stars(a.copy(pushes = a.par * 3 + 9)))
        assertEquals(pushed, GameSaveJson.decodeFromString(CrateState.serializer(), GameSaveJson.encodeToString(CrateState.serializer(), pushed)))
    }

    private fun json(s: CrateState) = GameSaveJson.encodeToString(CrateState.serializer(), s)
    private fun StepScreen.square(s: CrateState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Crate Pusher warehouse", w, h); val u = b.width / (s.w + .6f); return (b.left + (.3f + i % s.w + .5f) * u) to (b.top + (.3f + i / s.w + .5f) * u * w / h) }
    private fun near(s0: CrateState, left: Int): CrateState { var s = s0; while (Crate.solve(s).pushes!!.size > left) s = apply(s, Crate.hint(s)!!); return s.copy(hints = 0, pushes = s0.par - left) }

    @Test fun cratesOnScreen() {
        val g = GameCatalog500.byId("sokoban_crates")!!
        for (dark in listOf(false, true)) { val level = if (dark) 60 else 14; val st = Crate.new(level, levelSeed(level, 67)); StepScreen("crate", g, dark, level = level).use { s ->
            s.wait(1400); s.shot("start")
            val h = Crate.hint(st)!!; val t = s.square(st, h.because.first()); s.tap(t.first, t.second); s.wait(1600); s.shot("walked")
            val c = s.square(st, h.at.first()); s.tap(c.first, c.second); s.wait(500); s.shot("pushed")
            s.key(Key.H); s.wait(800); s.until(4000) { false }; s.shot("hint"); s.tap(.75f, .965f); s.wait(2200); s.shot("hint_done") } }
        for ((level, dark) in listOf(101 to false, 150 to true)) StepScreen("crate", g, dark, level = level).use { s -> s.wait(1400); s.shot("lv$level") }
        val last = near(Crate.new(9, levelSeed(9, 67)), 1)
        for (dark in listOf(false, true)) StepScreen("crate", g, dark, level = 9, save = json(last)).use { s ->
            s.wait(1300); s.key(Key.H); s.wait(800); s.until(4000) { false }; s.tap(.75f, .965f); s.wait(1500); s.shot("win"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(10, s.store.statsFor(g).currentLevel) } }
        // A stuck crate brings up the offer to undo.
        val corner = Crate.new(30, levelSeed(30, 67)).let { b -> var x = b; var tries = 0; while (!Crate.plainlyStuck(x) && tries++ < 400) { val d = tries % 4; x = Crate.walk(x, d) }; x }
        if (Crate.plainlyStuck(corner)) StepScreen("crate", g, false, level = 30, save = json(corner)).use { s -> s.wait(2200); s.shot("stuck") }
        StepScreen("crate", g, false, level = 1, endless = true, save = json(last.copy(endless = true, done = 2))).use { s -> s.wait(1200); s.key(Key.H); s.wait(800); s.until(4000) { false }; s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("crate", g, false, 1280, 800, 1f, level = 40).use { it.wait(1400); it.shot("desk") }
        StepScreen("crate", g, true, 2340, 1080, 2.75f, level = 70).use { s -> s.wait(1400); s.key(Key.H); s.wait(800); s.until(4000) { false }; s.shot("side") }
        StepScreen("crate", g, false, 720, 1280, 2.1f, level = 102).use { it.wait(1400); it.shot("small") }
        StepScreen("crate", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
