package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TankTest {
    /** Every cell can be reached, and the starting rows are open. */
    @Test fun mazesAreWhole() {
        for (seed in 1..200) {
            val m = TankMaze(seed, .3f); val d = m.distances(3, 4)
            for (y in 0 until TankMaze.ROWS) for (x in 0 until TankMaze.COLS) assertTrue(d[y][x] < 999, "cell $x,$y cut off in maze $seed")
            for (x in 0 until TankMaze.COLS - 1) { assertTrue(m.open(x, 0, 1, 0)); assertTrue(m.open(x, TankMaze.ROWS - 1, 1, 0)) }
        }
    }

    /** Shells keep their speed when they bounce, never leave the yard and burn out; tanks stay inside the walls. */
    @Test fun shellsBounce() {
        for (seed in 1..40) {
            val w = TankWorld(TankMaze(seed, .3f), seed); var bounces = 0
            w.tanks[0].fire = true; w.tanks[0].heading = -1.1f
            var t = 0f
            while (t < Tank.LIFE + 1f) {
                w.tanks[0].wantX = kotlin.math.sin(t * 2f); w.tanks[0].wantY = kotlin.math.cos(t * 1.3f)
                w.step(Tank.DT) { e, _, _, _ -> if (e == TankEvent.BOUNCE) bounces++ }
                for (s in w.shells) { assertTrue(s.x in 0f..TankMaze.COLS.toFloat() && s.y in 0f..TankMaze.ROWS.toFloat(), "shell left the yard"); assertTrue(kotlin.math.abs(hypot(s.vx, s.vy) - Tank.SHELL_SPEED) < .01f) }
                for (k in w.tanks) assertTrue(k.x in 0f..TankMaze.COLS.toFloat() && k.y in 0f..TankMaze.ROWS.toFloat())
                t += Tank.DT
            }
            assertTrue(w.shells.isEmpty() || w.hit >= 0, "shells never burn out"); if (w.hit < 0) assertTrue(bounces > 0)
        }
        // Your own shell hits you after a bounce.
        val w = TankWorld(TankMaze(3, 0f), 3); val me = w.tanks[0]; me.x = 3.5f; me.y = TankMaze.ROWS - .5f; me.heading = PI.toFloat() / 2; me.fire = true
        var t = 0f; while (t < 2f && w.hit < 0) { w.step(Tank.DT); t += Tank.DT }; assertEquals(0, w.hit)
    }

    @Test fun scoring() {
        var s = TankState(1); repeat(Tank.POINTS) { s = Tank.point(s, 0) }; assertEquals(0, s.winner); assertEquals(3, Tank.stars(s))
        s = Tank.point(Tank.point(TankState(1), -1), 1); assertEquals(0, s.mine); assertEquals(1, s.theirs); assertEquals(2, s.round)
        var e = TankState(1, endless = true); repeat(Tank.POINTS) { e = Tank.point(e, 1) }; e = Tank.next(e); assertEquals(1, e.lost); assertEquals(0, e.theirs)
        val save = DuoSave(e, TankState(1, true, true, mine = 2), true); val json = GameSaveJson.encodeToString(DuoSave.serializer(TankState.serializer()), save)
        assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(TankState.serializer()), json))
    }

    /** Computer against computer: the stronger one should win more, and a round should not last for ever. */
    @Test fun botsPlay() {
        for ((a, b) in listOf(.2f to .2f, .9f to .2f, .6f to .6f)) {
            var wins = 0; var draws = 0; var rounds = 0; var time = 0f
            for (seed in 1..24) {
                val w = TankWorld(TankMaze(seed, .3f), seed); val p = TankBot(0, a, seed); val q = TankBot(1, b, seed + 99)
                var t = 0f; while (t < 60f && (w.hit < 0 || w.time - w.hitAt < .9f)) { p.drive(w, Tank.DT); q.drive(w, Tank.DT); w.step(Tank.DT); t += Tank.DT }
                rounds++; time += t; if (w.hit == 1 && w.hit2 < 0) wins++; if (w.hit < 0) draws++
            }
            println("@ bot $a vs $b: first won $wins of $rounds, no hit in $draws, average ${time / rounds} s")
            assertTrue(draws <= 6, "rounds drag on")
            if (a > b) assertTrue(wins >= 13, "a strong computer does not beat a weak one")
        }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("tank_ricochet_2p")!!
        fun json(s: TankState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(TankState.serializer()), DuoSave(if (two) TankState(1) else s, if (two) s else TankState(1, true, true), two))
        SportScreen("tank", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start")
            v.drag(.4f, .5f, .4f, .44f, 900) { v.shot("drive") }
            v.tap(.5f, .5f); v.wait(300); v.shot("fire"); v.wait(1200); v.shot("bounce"); v.wait(3000); v.shot("later")
        }
        SportScreen("tank", g, true, level = 7, save = json(TankState(7, mine = 3, theirs = 2, round = 5))).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2600); v.shot("night") }
        SportScreen("tank", g, false, save = json(TankState(1, true, true, mine = 1, theirs = 2, round = 3, won = 2, lost = 1), true)).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(1800); v.shot("two") }
        SportScreen("tank", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.tap(.1f, .5f); it.wait(1800); it.shot("desk") }
        SportScreen("tank", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(400); it.tap(.1f, .5f); it.wait(1800); it.shot("side") }
        SportScreen("tank", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("tank", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
