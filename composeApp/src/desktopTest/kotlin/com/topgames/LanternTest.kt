package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class LanternTest {
    /** Tries every set of taps on a small board: the true fewest. */
    private fun brute(n: Int, cells: List<Int>): Int {
        val m = n * n; var best = 99
        for (pick in 0 until (1 shl m)) { val b = cells.toIntArray(); for (t in 0 until m) if (pick and (1 shl t) != 0) for (j in Lantern.cross(n, t)) b[j] = 1 - b[j]; if (b.all { it == 0 }) best = minOf(best, pick.countOneBits()) }
        return best
    }

    @Test fun everyBoardCanBeSolvedAndParIsTheFewest() {
        for (seed in 1..40) { val n = if (seed % 2 == 0) 3 else 4; val s = Lantern.new(1, seed, size = n); assertEquals(brute(n, s.cells), s.par, "seed $seed"); assertEquals(s.par, Lantern.solve(n, s.cells)!!.size) }
        var last = 0.0
        for (level in listOf(1, 3, 8, 20, 40, 60, 100, 121, 122, 200)) {
            val runs = (0 until 8).map { k -> measureTimedValue { Lantern.new(level, levelSeed(level, 71) + k * 17) } }
            for ((s, _) in runs) { assertFalse(Lantern.solved(s)); val way = assertNotNull(Lantern.solve(s.n, s.cells)); assertEquals(s.par, way.size); var b = s; for (t in way) b = Lantern.tap(b, t); assertTrue(Lantern.solved(b)) }
            val avg = runs.map { it.value.par }.average(); println("    L$level ${runs[0].value.n}x${runs[0].value.n}: par ${runs.map { it.value.par }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
            assertTrue(avg >= last - 3); last = avg
        }
        for (n in 3..7) { val s = Lantern.new(1, 300 + n, true, n); assertEquals(n, s.n); assertNotNull(Lantern.solve(n, s.cells)) }
        assertEquals(Lantern.new(50, 3), Lantern.new(50, 3))
    }

    @Test fun hintsFinishInParAndAnyBoardStaysSolvable() {
        val kinds = HashMap<String, Int>()
        for (level in (1..30) + listOf(50, 80, 121, 122)) {
            var s = Lantern.new(level, levelSeed(level, 71)); val first = s.par; var k = 0
            while (!Lantern.solved(s)) { val h = assertNotNull(Lantern.hint(s)); assertTrue(h.words.length <= 80, h.words); kinds[h.words.take(18)] = (kinds[h.words.take(18)] ?: 0) + 1; s = Lantern.tap(s, h.at.first()); assertTrue(k++ < 60) }
            assertEquals(first, s.taps, "level $level")
        }
        // Wild taps never make a board that can't be solved.
        var s = Lantern.new(90, 5); val rnd = kotlin.random.Random(3); repeat(200) { s = Lantern.tap(s, rnd.nextInt(s.n * s.n)); assertNotNull(Lantern.solve(s.n, s.cells)) }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = Lantern.new(20, 4); val s1 = Lantern.tap(a, 0); assertEquals(1, s1.taps); assertEquals(Lantern.cross(a.n, 0).toSet(), a.cells.indices.filter { a.cells[it] != s1.cells[it] }.toSet())
        assertEquals(a.cells, Lantern.tap(s1, 0).cells); assertEquals(a.cells, Lantern.undo(s1).cells); assertEquals(s1.cells, Lantern.redo(Lantern.undo(s1)).cells)
        assertEquals(a.start, Lantern.restart(s1).cells); assertEquals(0, Lantern.restart(s1).taps)
        assertEquals(setOf(12, 7, 17, 11, 13), Lantern.cross(5, 12).toSet()); assertEquals(setOf(0, 1, 5), Lantern.cross(5, 0).toSet())
        assertEquals(s1, GameSaveJson.decodeFromString(LanternState.serializer(), GameSaveJson.encodeToString(LanternState.serializer(), s1)))
    }

    private fun json(s: LanternState) = GameSaveJson.encodeToString(LanternState.serializer(), s)
    private fun StepScreen.cell(s: LanternState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Lantern board", w, h); val u = b.width / (s.n + .68f); return (b.left + (.34f + i % s.n + .5f) * u) to (b.top + (.34f + i / s.n + .5f) * u * w / h) }

    @Test fun lanternsOnScreen() {
        val g = GameCatalog500.byId("lights_out")!!
        for (dark in listOf(false, true)) { val level = if (dark) 60 else 9; val st = Lantern.new(level, levelSeed(level, 71)); StepScreen("lantern", g, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val t = Lantern.hint(st)!!.at.first(); val p = s.cell(st, t); s.tap(p.first, p.second); s.wait(140); s.shot("tap"); s.wait(500); s.shot("tapped")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(600) } }
        for ((level, dark) in listOf(122 to false, 121 to true)) StepScreen("lantern", g, dark, level = level).use { s -> s.wait(1400); s.shot("lv$level") }
        val one = Lantern.new(5, levelSeed(5, 71)).let { b -> var x = b; val way = Lantern.solve(x.n, x.cells)!!; for (t in way.drop(1)) x = Lantern.tap(x, t); x.copy(taps = b.par - 1) }
        for (dark in listOf(false, true)) StepScreen("lantern", g, dark, level = 5, save = json(one)).use { s ->
            s.wait(1300); val t = Lantern.solve(one.n, one.cells)!!.first(); val p = s.cell(one, t); s.tap(p.first, p.second); s.wait(900); s.shot("win"); s.wait(800); s.shot("win2"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(6, s.store.statsFor(g).currentLevel) } }
        StepScreen("lantern", g, false, level = 1, endless = true, save = json(one.copy(endless = true, done = 4))).use { s -> s.wait(1200); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("lantern", g, false, 1280, 800, 1f, level = 40).use { it.wait(1400); it.shot("desk") }
        StepScreen("lantern", g, true, 2340, 1080, 2.75f, level = 70).use { s -> s.wait(1400); s.key(Key.H); s.wait(600); s.shot("side") }
        StepScreen("lantern", g, false, 720, 1280, 2.1f, level = 130).use { it.wait(1400); it.shot("small") }
        StepScreen("lantern", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
