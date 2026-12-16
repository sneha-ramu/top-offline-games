package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class GlacierTest {
    private fun playBest(s0: GlacierState): GlacierState { var s = s0; var n = 0; while (!Glacier.won(s) && n < 60) { s = Glacier.follow(s, Glacier.hint(s)!!); n++ }; return s }

    @Test fun everyLakeCanBeSolvedAndNeverTraps() {
        repeat(3) { Glacier.new(30, it + 1) }
        for (level in listOf(1, 2, 3, 5, 8, 10, 14, 18, 25, 30, 40, 45, 50, 80)) {
            val runs = (0 until 10).map { k -> measureTimedValue { Glacier.new(level, levelSeed(level, 97) + k * 13) } }
            for ((s, _) in runs) {
                val far = Glacier.distances(s.w, s.h, s.map); assertEquals(s.par, far[s.start])
                for (p in Glacier.reachable(s.w, s.h, s.map, s.start)) assertTrue(far[p] >= 0 || s.map[p] == Glacier.FISH, "level $level: stuck at $p")
                val end = playBest(s); assertTrue(Glacier.won(end)); assertEquals(s.par, end.moves); assertEquals(3, Glacier.stars(end))
            }
            val v = runs.map { it.value }
            println("    L$level: ${v[0].w}x${v[0].h} ${Glacier.Grades[v[0].grade]}, par ${v.minOf { it.par }}..${v.maxOf { it.par }} (avg ${"%.1f".format(v.map { it.par }.average())}), snow ${v.sumOf { s -> s.map.count { it == Glacier.SNOW } }}, holes ${v.sumOf { s -> s.map.count { it == Glacier.HOLE } }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (g in 0..3) { val runs = (0 until 6).map { k -> measureTimedValue { Glacier.new(1, 500 + k, true, g) } }; println("    grade ${Glacier.Grades[g]}: par ${runs.map { it.value.par }}, worst ${runs.maxOf { it.duration.inWholeMilliseconds }} ms") }
        assertEquals(Glacier.new(40, 7), Glacier.new(40, 7))
    }

    @Test fun slidingRules() {
        // P . # / . * . / o . f
        val s = GlacierState(1, 0, false, 3, 3, listOf(0, 0, 1, 0, 2, 0, 3, 0, 4), 0, 2)
        assertEquals(1, Glacier.slide(s, 1).end); assertEquals(Glacier.BY_ROCK, Glacier.slide(s, 1).why)
        assertEquals(Glacier.SPLASH, Glacier.slide(s, 2).how); assertEquals(Glacier.NOT_AT_ALL, Glacier.slide(s, 0).why)
        val sp = Glacier.move(s, 2); assertEquals(0, Glacier.at(sp)); assertEquals(0, sp.moves); assertEquals(1, sp.splashes)
        val a = Glacier.move(s, 1); assertEquals(1, Glacier.at(a)); val b = Glacier.move(a, 2); assertEquals(4, Glacier.at(b)); assertEquals(Glacier.BY_SNOW, Glacier.slide(a, 2).why)
        val c = Glacier.move(b, 1); assertEquals(5, Glacier.at(c)); val d = Glacier.move(c, 2); assertTrue(Glacier.won(d)); assertSame(d, Glacier.move(d, 3))
        assertEquals(c.cells, Glacier.undo(d).cells); assertEquals(d.cells, Glacier.redo(Glacier.undo(d)).cells); assertEquals(listOf(0), Glacier.restart(d).cells)
        val q = Glacier.new(12, 3); assertEquals(q, GameSaveJson.decodeFromString(GlacierState.serializer(), GameSaveJson.encodeToString(GlacierState.serializer(), q)))
    }

    @Test fun hintsFromAnywhere() {
        val kinds = HashMap<String, Int>()
        for (level in (1..30) + listOf(45, 60)) {
            var s = Glacier.new(level, levelSeed(level, 97))
            // Wander first so hints must work from anywhere the penguin can get to.
            for (d in listOf(1, 2, 3, 0, 2)) s = Glacier.move(s, d)
            if (Glacier.won(s)) continue
            var n = 0; while (!Glacier.won(s) && n < 40) { val h = assertNotNull(Glacier.hint(s)); kinds[h.words.take(18)] = (kinds[h.words.take(18)] ?: 0) + 1; s = Glacier.follow(s, h); n++ }
            assertTrue(Glacier.won(s), "level $level")
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    private val game = GameCatalog500.byId("glacier_ice_slide") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "glacier_ice_slide", title = "Ice Slide", subtitle = "Slide the penguin to the fish")
    private fun json(s: GlacierState) = GameSaveJson.encodeToString(GlacierState.serializer(), s)
    private fun StepScreen.square(s: GlacierState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Ice lake", w, h); val u = b.width * w / (s.w + 1f)
        return (b.left + (.5f * u + (i % s.w + .5f) * u) / w) to (b.top + (.5f * u + (i / s.w + .5f) * u) / h)
    }
    private fun StepScreen.swipe(s: GlacierState, d: Int) { val (x, y) = square(s, Glacier.at(s)); val dx = listOf(0f, .12f, 0f, -.12f)[d]; val dy = listOf(-.05f, 0f, .05f, 0f)[d]; press(x, y); wait(30); move(x + dx / 2, y + dy / 2); wait(30); move(x + dx, y + dy); wait(30); release(x + dx, y + dy); wait(40) }

    @Test fun glacierOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 30 else 6; val st = Glacier.new(level, levelSeed(level, 97)); StepScreen("ice", game, dark, level = level).use { s ->
            s.wait(1600); s.shot("start"); val d = Glacier.hint(st)!!.put; s.swipe(st, d); s.wait(150); s.shot("sliding"); s.wait(900); s.shot("stopped")
            s.key(Key.H); s.wait(900); s.shot("hint") } }
        // A splash: find a lake with a hole next to a slide.
        run { var lv = 10; var st = Glacier.new(lv, levelSeed(lv, 97)); var d = (0..3).firstOrNull { Glacier.slide(st, it).how == Glacier.SPLASH }
            while (d == null && lv < 60) { lv++; st = Glacier.new(lv, levelSeed(lv, 97)); d = (0..3).firstOrNull { Glacier.slide(st, it).how == Glacier.SPLASH } }
            if (d != null) StepScreen("ice", game, false, level = lv).use { s -> s.wait(1600); s.key(listOf(Key.DirectionUp, Key.DirectionRight, Key.DirectionDown, Key.DirectionLeft)[d]); s.wait(Glacier.slide(st, d).path.size * 75 + 200); s.shot("splash"); s.wait(700); s.shot("back") } }
        val last = run { var a = Glacier.new(5, levelSeed(5, 97)); while (true) { val b = Glacier.follow(a, Glacier.hint(a)!!); if (Glacier.won(b)) break; a = b }; a }
        val dd = Glacier.hint(last)!!.put
        for (dark in listOf(false, true)) StepScreen("ice", game, dark, level = 5, save = json(last)).use { s ->
            s.wait(1600); s.swipe(last, dd); s.wait(900); s.shot("caught"); s.wait(700); s.shot("joy"); if (!dark) { s.wait(2400); s.shot("won"); assertEquals(6, s.store.statsFor(game).currentLevel) } }
        StepScreen("ice", game, false, level = 1, endless = true, save = json(last.copy(endless = true, done = 3))).use { s -> s.wait(1500); s.swipe(last, dd); s.wait(4000); s.until(3000) { false }; s.wait(1500); s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("ice", game, false, 1280, 800, 1f, level = 40).use { it.wait(1600); it.shot("desk") }
        StepScreen("ice", game, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1600); s.key(Key.H); s.wait(900); s.shot("side") }
        StepScreen("ice", game, false, 720, 1280, 2.1f, level = 45).use { it.wait(1600); it.shot("small") }
        StepScreen("ice", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(if (p == 0) 1500 else 2300); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
