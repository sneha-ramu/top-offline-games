package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import com.topgames.ui.games.drawCubeThing
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class CubeJumpTest {
    // A section may contain many more obstacle IDs than the three one-based gem shapes.
    @Test fun everyGemIdRenders() = sheet("cube_gems", 480, 180) {
        val path = Path()
        for (id in 0 until 24) {
            val gem = CubeThing(CubeKind.GEM, id.toFloat(), 0f, .38f, id = id)
            val centre = Offset(30f + 60f * (id % 8), 30f + 60f * (id / 8))
            drawCubeThing(gem, centre, 48f, 180f, .5f, 0f, 0f, path)
        }
    }

    /** Plays the way the bot found when it made the parts, through the real rules. */
    private fun play(run: CubeRun, parts: Int): Boolean {
        var lastN = -1; var i = 0; var was = false; val first = run.n
        while (!run.done && run.n < first + parts) {
            if (run.n != lastN) { lastN = run.n; i = 0; was = false }
            i++; val way = run.now.way; val on = way.getOrElse(i) { false }
            if (run.mode == CubeMode.SHIP) run.step(on) else { if (on) run.press(); run.step(false) }
            was = on; if (run.downFor >= 0f) return false
            run.events.clear()
        }
        return true
    }

    @Test fun everyLevelCanBeWon() {
        val modes = IntArray(3); var most = 0L
        for (level in (1..40) + listOf(60, 99, 250)) {
            val t = System.currentTimeMillis(); val run = CubeRun(Cube.new(level, false, 0)); for (i in 0 until run.total) modes[run.part(i)!!.mode.ordinal]++; most = maxOf(most, (System.currentTimeMillis() - t) / run.total)
            assertTrue(play(run, 99), "level $level: bumped in part ${run.n} at ${run.x}, ${run.mode}"); assertTrue(run.done)
        }
        println("plain parts: ${(1..40).sumOf { l -> val s = Cube.new(l, false, 0); (0 until Cube.parts(l)).count { Cube.part(s, it).length == 24 } }}"); println("levels won. parts by kind: ${modes.toList()}, slowest part took $most ms to make")
        assertTrue(modes.all { it > 10 })
    }

    @Test fun endlessGoesOn() { for (seed in 1..6) { val run = CubeRun(Cube.new(1, true, seed * 991)); assertTrue(play(run, 60), "seed $seed part ${run.n} ${run.mode} ${run.x}"); println("endless $seed: ${run.metres} m") } }

    @Test fun everyPartHasRoomForSlowFingers() {
        // Each tap may come up to 25 ms early or late (all by the same amount) and most parts are still passed.
        var ok = 0; var all = 0
        for (level in listOf(1, 3, 6, 10)) for (late in listOf(-3, 3)) { val s = Cube.new(level, false, 0); for (n in 0 until Cube.parts(level)) { val p = Cube.part(s, n); if (p.mode != CubeMode.CUBE) continue
            val b = Cube.start(p.mode); var dead = false; for (i in 1 until p.way.size) { val on = p.way.getOrElse(i - late) { false }; Cube.step(b, p.mode, i * Cube.DX, on, false, Cube.near(p, i * Cube.DX)); if (b.dead) { dead = true; break } }; all++; if (!dead) ok++ } }
        println("taps 25 ms off: $ok of $all parts still passed"); assertTrue(ok > all * .6)
    }

    @Test fun aBumpGoesBackToTheFlag() {
        val run = CubeRun(Cube.new(1, false, 0)); var t = 0; while (run.downFor < 0f && t++ < 9999) run.step(false); assertEquals(1, run.bumps); repeat(120) { run.step(false) }; assertTrue(run.downFor < 0f); assertTrue(run.x < 3f); assertFalse(run.over)
        val s = run.toState(); assertEquals(s, GameSaveJson.decodeFromString(CubeState.serializer(), GameSaveJson.encodeToString(CubeState.serializer(), s)))
        val e = CubeRun(Cube.new(1, true, 5)); t = 0; while (!e.over && t++ < 9999) e.step(false); assertTrue(e.over)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("neon_cube_jump")!!
        fun at(level: Int, part: Int, endless: Boolean = false) = GameSaveJson.encodeToString(CubeState.serializer(), Cube.new(level, endless, 77).copy(part = part))
        GameScreen("cube", g, false).use { s -> s.shot("start"); s.tap(.5f, .5f); s.wait(1300); s.tap(.5f, .5f); s.wait(60); s.shot("jump"); s.wait(700); s.shot("bump") }
        GameScreen("cube", g, true, level = 14, save = at(14, 1)).use { s -> s.tap(.5f, .5f); s.wait(1150); s.shot("hard") }
        for ((n, l) in listOf(2 to 2, 2 to 5, 2 to 8, 5 to 8).withIndex()) GameScreen("cube${n}", g, false, level = l.second, save = at(l.second, l.first)).use { s -> s.press(.5f, .5f); s.wait(420); s.release(.5f, .5f); s.wait(350); s.press(.5f, .5f); s.wait(300); s.shot("part"); s.release(.5f, .5f) }
        GameScreen("cube", g, false, 1280, 800, 1f, endless = true, level = 12, save = at(12, 4, true)).use { s -> s.tap(.6f, .5f); s.wait(1000); s.shot("desk") }
        GameScreen("cube", g, true, 2340, 1080, 2.75f, level = 5).use { s -> s.tap(.6f, .5f); s.wait(1300); s.shot("side") }
        GameScreen("cube", g, false, 720, 1280, 2.1f, level = 9, save = at(9, 1)).use { s -> s.tap(.5f, .5f); s.wait(1000); s.shot("small") }
        GameScreen("cube", g, false, guide = true).use { s -> s.wait(1100); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1300); s.shot("guide$i") } }
    }
}
