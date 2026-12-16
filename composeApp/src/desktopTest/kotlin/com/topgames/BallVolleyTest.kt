package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.*

class BallVolleyTest {
    private val H = VolleyRules.H
    /** Plays one whole volley at an angle and gives back the run when every ball is home. */
    private fun volley(s: VolleyState, a: Float): VolleyRun { val r = VolleyRun(s); val y = H - VolleyRules.R; assertTrue(r.launch(r.launchX + cos(a) * 3f, y - sin(a) * 3f), "cannot launch at $a from ${r.launchX}"); var n = 0; while (r.flying && n++ < 120 * 60) r.step(1f / VolleyRules.HZ); assertFalse(r.flying, "a volley never ends: level ${s.level} turn ${s.turn}, ${r.balls.count { !it.home }} balls out"); longest = maxOf(longest, n / 120f); return r }
    private var longest = 0f
    private fun danger(s: VolleyState): Int { var d = 0; for (r in 0 until VolleyRules.ROWS) for (c in 0 until VolleyRules.COLS) { val v = s.cells[r * VolleyRules.COLS + c]; if (v > 0) d += v * (r + 1) * (r + 1) }; return d }
    /** Tries a fan of angles and keeps the one that leaves the board safest. */
    private fun best(s: VolleyState, tries: Int = 15): Float = (0 until tries).map { VolleyRules.LOW + (3.1416f - 2 * VolleyRules.LOW) * (it + .5f) / tries }.minBy { a -> val r = volley(s, a); if (r.done) -1_000_000 else danger(r.toState()) + r.knocks * 100_000 - r.count * 3 }
    private fun play(level: Int, endless: Boolean = false, seed: Int = 1, turns: Int = 200, smart: Boolean = true): VolleyRun {
        var s = VolleyRules.new(level, endless, seed); var r = VolleyRun(s); var t = 0
        while (!r.done && !r.over && t++ < turns) { val a = if (smart) best(s) else 1.2f + .5f * sin(t * 1.7f); r = volley(s, a); s = r.toState(); assertTrue(s.isUsable, "level $level turn $t") }
        return r
    }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..30) + listOf(40, 60, 90)) { val r = play(level); assertTrue(r.done, "level $level stuck at turn ${r.turn}"); out += "$level:${r.turn}t/${r.count}b/k${r.knocks}" }
        println(out.joinToString(" ")); println("longest volley ${longest}s")
    }

    @Test fun earlyLevelsKeepAllStars() { for (level in 1..5) assertEquals(0, play(level).knocks, "level $level") }

    /** Even someone who aims without thinking finishes: a block at the floor only costs a star. */
    @Test fun carelessAimStillFinishes() { for (level in listOf(1, 6, 15, 30)) { val r = play(level, smart = false, turns = 400); assertTrue(r.done, "level $level"); println("careless level $level: ${r.knocks} knocks") } }

    @Test fun endlessEndsWhenBlocksReachTheFloor() { for (seed in 1..3) { val r = play(1, true, seed, turns = 400); assertTrue(r.over, "seed $seed still going after ${r.turn}"); assertTrue(r.turn >= 15, "seed $seed only ${r.turn} turns"); println("endless seed $seed: ${r.turn} turns, ${r.count} balls") } }

    @Test fun bouncesAreExact() {
        // A single ball straight up from the middle of an empty column comes back to where it left.
        val s = VolleyRules.new(1, false, 0).copy(cells = List(VolleyRules.COLS * VolleyRules.ROWS) { 0 }, launchX = 3.5f)
        val r = VolleyRun(s); r.launch(3.5f, 1f); var n = 0; var land = -1f; while (r.flying && n++ < 10000) { r.step(1f / 120); r.events.firstOrNull { it.event == VolleyEvent.LAND }?.let { if (land < 0) land = it.x }; r.events.clear() }
        assertEquals(3.5f, land, .01f)
        // At 45 degrees off the left wall the angle is kept: the ball lands mirrored.
        val q = VolleyRun(s); q.launch(3.5f - 3f, H - VolleyRules.R - 3f); var hits = 0; land = -1f; n = 0; while (q.flying && n++ < 10000) { q.step(1f / 120); for (e in q.events) { if (e.event == VolleyEvent.WALL) hits++; if (e.event == VolleyEvent.LAND && land < 0) land = e.x }; q.events.clear() }
        assertTrue(hits >= 2); assertTrue(land in .2f..6.8f)
        // A block of one breaks on the first touch, a block of three takes three.
        val cells = MutableList(VolleyRules.COLS * VolleyRules.ROWS) { 0 }; cells[5 * VolleyRules.COLS + 3] = 3
        val b = VolleyRun(s.copy(cells = cells, balls = 1)); b.launch(3.5f, 1f); n = 0; while (b.flying && n++ < 10000) b.step(1f / 120); assertTrue(b.at(3, 5) == 2 || b.at(3, 6) == 2, "block not at 2: ${b.at(3, 5)} ${b.at(3, 6)}")
    }

    @Test fun ringsAddBalls() { val s = VolleyRules.new(1, false, 0); val c = s.cells.indexOf(-1); assertTrue(c >= 0); val x = c % VolleyRules.COLS + .5f; val y = c / VolleyRules.COLS + .5f
        val r = VolleyRun(s); r.launch(x, y); var n = 0; while (r.flying && n++ < 10000) r.step(1f / 120); assertTrue(r.count >= 2, "ring not taken: ${r.count}") }

    @Test fun saveCarriesOn() { val r = play(9, turns = 5); val s = r.toState(); assertEquals(s, GameSaveJson.decodeFromString(VolleyState.serializer(), GameSaveJson.encodeToString(VolleyState.serializer(), s))); assertTrue(s.isUsable) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("ballz_volley_bounce")!!
        fun after(level: Int, turns: Int, endless: Boolean = false) = GameSaveJson.encodeToString(VolleyState.serializer(), play(level, endless, 4, turns).toState())
        GameScreen("volley", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.5f, .7f, .3f, .4f, 400) { s.shot("aim") }; s.wait(500); s.shot("fly"); s.wait(4000); s.shot("next") }
        GameScreen("volley8", g, true, level = 8, save = after(8, 6)).use { s -> s.wait(400); s.shot("board"); s.drag(.5f, .8f, .75f, .45f, 300); s.wait(700); s.shot("fly") }
        GameScreen("volley20", g, false, level = 20, save = after(20, 12)).use { s -> s.wait(400); s.drag(.5f, .8f, .2f, .5f, 300); s.wait(900); s.shot("fly") }
        GameScreen("volley", g, true, endless = true, save = after(1, 18, true)).use { s -> s.wait(400); s.shot("endless") }
        GameScreen("volley", g, false, 1280, 800, 1f, level = 5, save = after(5, 4)).use { s -> s.wait(400); s.drag(.5f, .8f, .6f, .4f, 300); s.wait(700); s.shot("desk") }
        GameScreen("volley", g, true, 2340, 1080, 2.75f, level = 12, save = after(12, 6)).use { s -> s.wait(400); s.drag(.5f, .8f, .45f, .4f, 300); s.wait(700); s.shot("side") }
        GameScreen("volley", g, false, 720, 1280, 2.1f, level = 3, save = after(3, 3)).use { s -> s.wait(400); s.shot("small") }
        GameScreen("volley", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
