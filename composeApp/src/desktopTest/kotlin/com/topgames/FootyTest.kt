package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FootyTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "finger_soccer_2p", title = "Finger Football", subtitle = "Flick the caps, score on the table")

    /** A flick straight at the ball sends it on; the aim line says exactly where the piece first touches. */
    @Test fun flicksFeelRight() {
        val s = Footy.new(1, 1, false, false, false)
        val t = Footy.table(s); val me = t.discs[0]; me.put(.5f, Footy.L / 2 + .3f)
        val a = atan2(Footy.L / 2 - me.y, 0f); val seen = t.look(me, 0f, -1f)!!
        assertTrue(seen.disc === t.discs[Footy.BALL_PIECE], "the aim line should meet the ball")
        Footy.flick(t, FootyShot(0, a, .7f)); var firstAt: Float? = null
        var time = 0f; while (time < 6f && !t.still && Footy.scorer(t) < 0) { t.step(Footy.DT) { w, p, q, _ -> if (w == Touch.DISC && firstAt == null && (q === t.discs[Footy.BALL_PIECE] || p === t.discs[Footy.BALL_PIECE])) firstAt = me.y }; time += Footy.DT }
        println("@ meets at ${firstAt}, aim said ${seen.y}; ball ends at ${t.discs[6].y}")
        assertTrue(kotlin.math.abs(firstAt!! - seen.y) < .01f, "aim line and touch differ")
        assertTrue(t.discs[Footy.BALL_PIECE].y < Footy.L / 2 - .3f, "the ball barely moved")
        // Power grows the speed smoothly.
        assertTrue(Footy.speed(1f) > Footy.speed(.5f) * 1.6f && Footy.speed(.1f) > 0f)
    }

    /** Goals count only over the line, then the side that let it in kicks off; the match ends at three. */
    @Test fun goalsAndKickOff() {
        var s = Footy.new(1, 1, false, false, false)
        val t = Footy.table(s); t.discs[3].put(.2f, .11f); t.discs[6].put(.5f, .2f); t.discs[6].vy = -2.5f
        assertEquals(0, Footy.settle(t)); s = Footy.after(s, t, 0, 1)
        assertEquals(1, s.mine); assertEquals(1, s.turn); assertEquals(Footy.startY(1), s.ys)
        val wide = Footy.table(s); wide.discs[6].put(.1f, .2f); wide.discs[6].vy = -2.5f
        assertEquals(-1, Footy.settle(wide), "a ball beside the goal is no goal")
        s = s.copy(mine = 2); s = Footy.after(s, Footy.table(s).also { it.discs[6].put(.5f, -.05f) }, 0, 1); assertEquals(0, s.winner); assertEquals(3, Footy.stars(s))
        val n = Footy.next(s); assertEquals(1, n.won); assertEquals(0, n.mine); assertEquals(1, n.turn)
        val save = DuoSave(s, n.copy(two = true, rush = true), true); val json = GameSaveJson.encodeToString(DuoSave.serializer(FootyState.serializer()), save)
        assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(FootyState.serializer()), json))
    }

    /** The screen plays a flick step by step; the kept result is the very same. */
    @Test fun screenMatchesRules() {
        val s = Footy.new(3, 5, false, false, false); val shot = FootyShot(1, -1.3f, .8f)
        val r = Footy.play(s, shot); val t = Footy.table(s); Footy.flick(t, shot); val g = Footy.settle(t)
        assertEquals(r.goal, g); for (i in 0..6) { assertEquals(r.state.xs[i], t.discs[i].x); assertEquals(r.state.ys[i], t.discs[i].y) }
        assertEquals(1, r.state.turn)
    }

    /** A plain person (aims through the ball at the goal, a bit shakily) against the computer: easy early, closer later, always ends. */
    @Test fun levelsAreFair() {
        fun person(s: FootyState, rng: Random): FootyShot = Footy.snap(s.xs, s.ys, 0, .45f, rng)
        for (level in listOf(1, 6, 14)) {
            var wins = 0; val n = 14; var flicks = 0
            for (seed in 1..n) {
                var s = Footy.new(level, seed, false, false, false, kick = seed % 2); val rng = Random(seed * 11)
                while (s.winner < 0 && s.flicks < 400) { val shot = if (s.turn == 0) person(s, rng) else Footy.think(s, 1, Footy.skill(level)); s = Footy.play(s, shot).state }
                assertTrue(s.winner >= 0, "a match never ended"); flicks += s.flicks; if (s.winner == 0) wins++
            }
            println("@ level $level: a plain person wins $wins of $n, ${flicks / n} flicks a match")
            if (level == 1) assertTrue(wins >= n * 6 / 10, "level 1 too hard"); if (level == 14) assertTrue(wins < n, "late levels too easy")
        }
    }

    /** Rush: two quick computers flicking at will score and finish. */
    @Test fun rushEnds() {
        var s = Footy.new(1, 9, true, true, true); val t = Footy.table(s); val ready = floatArrayOf(.3f, .5f); val rng = Random(4); var time = 0f
        while (s.winner < 0 && time < 600f) {
            for (team in 0..1) { ready[team] -= Footy.DT; if (ready[team] <= 0f) { Footy.flick(t, Footy.snap(t.discs.map { it.x }, t.discs.map { it.y }, team, .6f, rng)); ready[team] = Footy.READY + rng.nextFloat() } }
            t.step(Footy.DT); time += Footy.DT
            val g = Footy.scorer(t); if (g >= 0) { s = Footy.after(s, t, g, 1 - g); val fresh = Footy.table(s); for (i in 0..6) t.discs[i].put(fresh.discs[i].x, fresh.discs[i].y) }
        }
        println("@ rush ends ${s.mine}-${s.theirs} after ${time.toInt()} s"); assertTrue(s.winner >= 0)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: FootyState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(FootyState.serializer()), DuoSave(if (two) Footy.new(1, 1, false, false, false) else s, if (two) s else Footy.new(1, 2, true, true, false), two))
        FootyScreens.run(g, ::json)
    }
}

private object FootyScreens {
    /** Where a place on the pitch is on a 1080 x 2340 phone, as parts of the screen; found from the pictures. */
    fun spot(x: Float, y: Float, top: Float = .145f, bottom: Float = .905f): Pair<Float, Float> {
        val h = bottom - top; val u = h / (Footy.L + 2 * (.085f + Footy.DEPTH)); val o = top + (.085f + Footy.DEPTH) * u
        val w = u * 2340f / 1080f; return (.5f + (x - .5f) * w) to (o + y * u)
    }
    fun run(g: VaultGame, json: (FootyState, Boolean) -> String) {
        SportScreen("footy", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start")
            val (x, y) = spot(.27f, Footy.L - .53f); v.drag(x, y, x + .02f, y + .09f, 400) { v.shot("aim") }; v.wait(350); v.shot("flick"); v.wait(2500); v.shot("after"); v.wait(4000); v.shot("reply")
        }
        val near = Footy.new(2, 3, false, false, false).let { it.copy(mine = 2, theirs = 1, xs = it.xs.toMutableList().also { x -> x[6] = .5f; x[1] = .5f; x[3] = .2f }, ys = it.ys.toMutableList().also { y -> y[6] = .3f; y[1] = .45f }) }
        SportScreen("footy", g, false, level = 2, save = json(near, false)).use { v -> v.wait(500); val (x, y) = spot(.5f, .45f); v.drag(x, y, x, y + .07f, 300); v.wait(700); v.shot("goal"); v.wait(900); v.shot("goal2") }
        SportScreen("footy", g, true, level = 5).use { v -> v.wait(500); val (x, y) = spot(.73f, Footy.L - .53f); v.drag(x, y, x - .02f, y + .08f, 300) { v.shot("night") } }
        SportScreen("footy", g, false, save = json(Footy.new(1, 4, true, true, true), true)).use { v -> v.wait(500); v.tap(.5f, .5f); v.wait(400); val (x, y) = spot(.27f, Footy.L - .53f); val (a, b) = spot(.73f, .53f); v.drag(x, y, x, y + .08f, 250); v.drag(a, b, a, b - .08f, 250); v.wait(300); v.shot("rush") }
        SportScreen("footy", g, false, 1280, 800, 1f, level = 4).use { it.wait(600); it.shot("desk") }
        SportScreen("footy", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(600); it.shot("side") }
        SportScreen("footy", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("footy", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2400); v.shot("guide$i") }
    }
}
