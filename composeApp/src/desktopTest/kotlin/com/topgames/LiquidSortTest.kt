package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class LiquidSortTest {
    @Test fun everyPuzzleCanBeSolved() {
        val sizes = ArrayList<String>(); var slowest = 0L
        for (level in 1..120) for (seed in listOf(level * 13, 77)) {
            val t0 = System.nanoTime(); var s = LiquidSort.new(level, seed); slowest = maxOf(slowest, (System.nanoTime() - t0) / 1_000_000)
            assertEquals(s.colours * 4, s.tubes.sumOf { it.size }); assertTrue(s.tubes.flatten().groupingBy { it }.eachCount().values.all { it == 4 })
            for (p in assertNotNull(LiquidSort.solve(s.tubes))) s = assertNotNull(LiquidSort.pour(s, p.from, p.to))
            assertTrue(LiquidSort.won(s), "level $level"); if (seed == 77 && (level <= 20 || level % 10 == 0)) sizes += "$level:${s.colours}/${s.moves}/${LiquidSort.stars(s)}"
        }
        println("level:colours/pours/stars $sizes, slowest puzzle $slowest ms")
    }

    /** Somebody who pours about until stuck, and then takes back one pour after another. */
    @Test fun hintsAndUndoAlwaysHelp() {
        var dead = 0; for (seed in 1..60) {
            val rng = Random(seed); var s = LiquidSort.new(4 + seed % 30, seed)
            repeat(12) { val all = s.tubes.indices.flatMap { a -> s.tubes.indices.filter { LiquidSort.fits(s.tubes, a, it) > 0 }.map { a to it } }; if (all.isNotEmpty() && !LiquidSort.won(s)) all.random(rng).let { (a, b) -> s = LiquidSort.pour(s, a, b)!! } }
            var back = 0; while (LiquidSort.planned(s) == null && !LiquidSort.won(s)) { s = assertNotNull(LiquidSort.undo(s)); back++ }; if (back > 0) dead++
            while (!LiquidSort.won(s)) { s = assertNotNull(LiquidSort.planned(s)); val h = s.plan.first(); s = assertNotNull(LiquidSort.pour(s, h.from, h.to)); assertTrue(s.moves < 250) }
        }
        println("$dead of 60 careless starts had to be taken back")
        val s = LiquidSort.new(8, 3); var x = s; val rng = Random(2); repeat(9) { val a = x.tubes.indices.flatMap { a -> x.tubes.indices.filter { LiquidSort.fits(x.tubes, a, it) > 0 }.map { a to it } }.random(rng); x = LiquidSort.pour(x, a.first, a.second)!! }; repeat(9) { x = LiquidSort.undo(x)!! }; assertEquals(s, x)
        assertEquals(s, GameSaveJson.decodeFromString(LiquidSortState.serializer(), GameSaveJson.encodeToString(LiquidSortState.serializer(), s)))
        val more = LiquidSort.addTube(s)!!; assertNull(LiquidSort.addTube(more)); assertNotNull(LiquidSort.solve(more.tubes))
    }

    @Test fun onScreen() {
        val g = GameCatalog500.byId("liquid_sort")!!
        fun json(s: LiquidSortState) = GameSaveJson.encodeToString(LiquidSortState.serializer(), s)
        for (dark in listOf(false, true)) GameScreen("liquid", g, dark, level = if (dark) 25 else 1).use { s -> s.wait(450); s.shot("enter"); s.wait(1500); s.shot("start") }
        val five = LiquidSortState(5, listOf(listOf(0, 1, 2, 2), listOf(3, 3, 3), listOf(4, 4, 4, 4), listOf(1, 0, 0, 3), listOf(2, 2), listOf(1, 1, 0)), 5, par = 12)
        GameScreen("liquid", g, level = 5, save = json(five)).use { s -> s.wait(1200); s.shot("mid"); s.tap(.32f, .40f); s.wait(90); s.shot("lift"); s.wait(250); s.tap(.50f, .72f); for (i in 1..9) { s.wait(if (i == 1) 240 else 95); s.shot("pour$i") }; s.wait(900); s.shot("after") }
        GameScreen("liquid", g, true, level = 5, save = json(five)).use { s -> s.wait(1200); s.tap(.32f, .72f); s.wait(200); s.tap(.50f, .40f); s.wait(520); s.shot("pour"); s.wait(400); s.shot("cork") }
        GameScreen("liquid", g, false, 1280, 800, 1f, endless = true).use { it.wait(2000); it.shot("desk") }
        GameScreen("liquid", g, true, 2340, 1080, 2.75f, level = 16).use { it.wait(2000); it.shot("side") }
        GameScreen("liquid", g, false, 720, 1280, 2.1f, level = 83).use { it.wait(2000); it.shot("small") }
        GameScreen("liquid", g, false, guide = true).use { s -> s.wait(2300); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .745f); s.wait(if (i == 3) 2200 else 1600); s.shot("guide$i") } }
    }
}
