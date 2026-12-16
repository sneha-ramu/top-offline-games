package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.*

class ClassicSnakeTest {
    private fun play(r: SnakeRun, secs: Int) { var t = 0; var seen = -1; while (!r.done && !r.over && t++ < secs * 120) { if (r.dizzy || r.moves != seen && r.f < .3f) { seen = r.moves; val d = SnakeBot.choose(r); if (d >= 0) r.turn(d) }; r.step(1f / 120f); assertEquals(r.cells.size, r.cells.toSet().size, "the snake lies on itself"); assertTrue(r.cells.all { r.garden[it] == SnakeBlock.NONE }) } }

    @Test fun gardensAreOpenAndWinnable() {
        val out = ArrayList<String>(); for (level in 1..60) for (walls in listOf(true, false)) { val s = Snake.new(level, false, 0, walls); assertTrue(s.isUsable); val g = Snake.garden(s); assertTrue(Snake.good(g)); val n = g.count { it != SnakeBlock.NONE }; if (level > 1) assertTrue(n >= 4, "level $level is empty")
            val r = SnakeRun(s); play(r, 900); assertTrue(r.done, "level $level walls $walls: ${r.eaten} of ${r.goal}, fruit ${r.fruit}, snake ${r.cells.toList()}, garden ${g.indices.filter { g[it] != SnakeBlock.NONE }}"); if (walls) out += "$level:$n/${r.goal}/${r.bumps}" }; println("level:blocks/fruit/bumps " + out.joinToString(" ")) }

    @Test fun endlessIsLong() { val all = List(8) { i -> val r = SnakeRun(Snake.new(1, true, 100 + i, i % 2 == 0)); play(r, 3600); r }; println("endless: " + all.joinToString { "${it.points}p ${it.eaten} fruit ${it.sheds} skins ${if (it.over) "over" else "still going"}" }); assertTrue(all.any { it.sheds > 0 }) }

    /** A player who turns wildly is never stuck in a level. */
    @Test fun aWildSnakeGetsOutAgain() { for (level in listOf(3, 9, 22, 41)) { val r = SnakeRun(Snake.new(level, false, 0, true)); val rng = kotlin.random.Random(level); var t = 0; var moved = 0; var last = r.moves; while (!r.done && t++ < 120 * 240) { if (rng.nextInt(14) == 0) r.turn(rng.nextInt(4)); r.step(1f / 120f); if (r.moves != last) { last = r.moves; moved = t }; assertTrue(t - moved < 120 * 12, "level $level stuck at ${r.cells.toList()}") }; println("level $level wild: ${r.eaten} fruit, ${r.bumps} bumps, ${r.cells.size} long") } }

    @Test fun theHeadGlides() { val r = SnakeRun(Snake.new(12, false, 0, false)); var x = 0f; var y = 0f; var first = true; var t = 0; var far = 0f; var seen = -1
        while (!r.done && t++ < 120 * 60) { if (r.moves != seen) { seen = r.moves; val d = SnakeBot.choose(r); if (d >= 0) r.turn(d) }; r.step(1f / 120f); val c = r.cells[0]; val nx = c % Snake.COLS + r.px(0, r.f); val ny = c / Snake.COLS + r.py(0, r.f); if (!first) { val d = hypot(nx - x, ny - y); if (d < 5f) far = maxOf(far, d) }; first = false; x = nx; y = ny }; println("longest hop of the head in one step: $far squares"); assertTrue(far < .15f) }

    @Test fun savesAndSwitchesWalls() { val r = SnakeRun(Snake.new(6, false, 0, false)); play(r, 14); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(SnakeState.serializer(), GameSaveJson.encodeToString(SnakeState.serializer(), s))); val b = SnakeRun(s); assertEquals(r.cells.toList(), b.cells.toList()); b.walls = true; play(b, 900); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("classic_snake")!!
        fun after(level: Int, secs: Int, endless: Boolean = false, walls: Boolean = true): String { val r = SnakeRun(Snake.new(level, endless, 9, walls)); play(r, secs); return GameSaveJson.encodeToString(SnakeState.serializer(), r.toState()) }
        GameScreen("snake", g, false).use { s -> s.shot("start"); s.tap(.5f, .5f); s.wait(700); s.drag(.5f, .6f, .5f, .4f, 120); s.wait(900); s.shot("play"); s.wait(4500); s.shot("bump") }
        for ((l, secs) in listOf(4 to 6, 9 to 16, 17 to 24, 28 to 30, 45 to 40)) GameScreen("snake$l", g, l == 9, level = l, save = after(l, secs)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("play") }
        GameScreen("snake", g, false, endless = true, save = after(1, 140, true)).use { s -> s.tap(.5f, .5f); s.wait(350); s.shot("long") }
        GameScreen("snake", g, true, endless = true, save = after(1, 70, true, false)).use { s -> s.tap(.13f, .945f); s.wait(200); s.tap(.5f, .5f); s.wait(350); s.shot("open") }
        GameScreen("snake", g, false, 1280, 800, 1f, level = 13, save = after(13, 20)).use { s -> s.tap(.7f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("snake", g, true, 2340, 1080, 2.75f, level = 20, save = after(20, 20)).use { s -> s.tap(.7f, .5f); s.wait(300); s.shot("side") }
        GameScreen("snake", g, false, 720, 1280, 2.1f, level = 7, save = after(7, 12)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("snake", g, false, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1300); s.shot("guide$i") } }
    }
}
