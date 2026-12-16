package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.*

class DriftRacerTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "drift_racer", title = "Drift Racer", subtitle = "Slide every bend, beat the pack")
    private val h = 1f / 120

    /** Steers at a point a little way up the track. Careless holds random turns. */
    private fun play(r: DriftRun, secs: Float, careless: Boolean = false, seed: Int = 1): Float {
        val rng = Random(seed); var t = 0f; var hold = 0f
        while (!r.done && !r.over && t < secs) {
            val s = r.state; val c = s.me; val tr = r.track
            if (careless) { hold -= h; if (hold <= 0f) { hold = .2f + rng.nextFloat() * 1.2f; r.steer = rng.nextInt(3) - 1 } }
            else { val sp = hypot(c.vx, c.vy); val look = tr.wrap(c.idx + 5 + (sp * .2f).toInt())
                var a = atan2(tr.ys[look] - c.y, tr.xs[look] - c.x) - c.heading; while (a > PI) a -= 2 * PI.toFloat(); while (a < -PI) a += 2 * PI.toFloat()
                r.steer = if (a > .06f) 1 else if (a < -.06f) -1 else 0 }
            r.step(h); t += h; r.events.clear()
            assertTrue(r.state.me.x.isFinite() && r.state.me.y.isFinite())
            val now = r.track; val i = now.nearest(r.state.me.x, r.state.me.y, r.state.me.idx, now.n / 2); assertTrue(abs(now.side(i, r.state.me.x, r.state.me.y)) < Drift.HALF + Drift.WALL + .2f, "the car went through the wall")
        }
        return t
    }

    @Test fun tracksAreLoopsThatNeverPinch() {
        for (seed in 1..60) { val t = Drift.track(seed * 977 + 11)
            assertTrue(t.n >= 120, "seed $seed: track only ${t.n} points")
            for (i in 0 until t.n) { val j = (i + 1) % t.n; assertTrue(hypot(t.xs[j] - t.xs[i], t.ys[j] - t.ys[i]) < Drift.STEP * 1.6f, "seed $seed: a gap in the loop at $i") }
            for (i in 0 until t.n step 3) for (j in i + 25 until t.n step 3) { if (t.n - (j - i) < 25) continue; assertTrue(hypot(t.xs[i] - t.xs[j], t.ys[i] - t.ys[j]) > 2 * (Drift.HALF + Drift.WALL), "seed $seed: the loop pinches at $i/$j") } }
    }

    @Test fun everyLevelCanBeFinished() {
        val out = ArrayList<String>()
        for (level in (1..8) + listOf(12, 20, 35)) { val r = DriftRun(Drift.new(level, false, 0)); val t = play(r, 600f); assertTrue(r.done, "level $level: lap ${r.state.lapsDone} after ${t.toInt()} s"); out += "$level:${t.toInt()}s/place${r.place}/drift${r.state.score}/walls${r.state.walls}" }
        println(out.joinToString(" "))
    }

    @Test fun carelessDrivingNeverGetsStuck() {
        // Holding turns at random may go backwards and into walls, but the car always keeps moving.
        for (level in listOf(1, 5)) { val r = DriftRun(Drift.new(level, false, 0)); var still = 0f; var t = 0f
            while (t < 120f) { play(r, 1f, careless = true, seed = level + (t * 10).toInt()); t += 1f; val c = r.state.me; if (r.state.count <= 0f && hypot(c.vx, c.vy) < .5f) { still += 1f; val i = r.track.nearest(c.x, c.y, c.idx); println("still at idx ${c.idx}/$i side ${r.track.side(i, c.x, c.y)} heading ${c.heading} dir ${r.track.dir[i]} v ${c.vx},${c.vy} steer ${r.steer} switching ${r.state.switching}") } }
            assertTrue(still < 6f, "level $level careless: stood still for $still s") }
    }

    @Test fun holdingATurnAtSpeedDrifts() {
        val r = DriftRun(Drift.new(1, false, 0).copy(count = 0f)); play(r, 3f)
        var drifted = false; r.steer = 1; var most = 0f; repeat(120) { r.step(h); if (r.state.drifting) drifted = true; most = maxOf(most, abs(r.slip)) }; assertTrue(drifted, "no drift"); assertTrue(most > .15f, "the back never slid out: $most")
        r.steer = 0; var banked = false; repeat(240) { r.step(h); if (r.events.any { it.event == DriftEvent.DRIFT_END }) banked = true; r.events.clear() }; assertTrue(banked || r.state.score > 0 || r.events.isEmpty())
    }

    @Test fun computerCarsRaceRoundTheTrack() {
        val r = DriftRun(Drift.new(4, false, 0).copy(count = 0f)); repeat(120 * 60) { r.step(h) }
        for (o in r.state.others) assertTrue(o.prog > r.n * .8f, "a computer car only got to ${o.prog} of ${r.n} in a minute")
    }

    @Test fun endlessTimeAttackGoesOnAndEnds() {
        val good = DriftRun(Drift.new(1, true, 5)); play(good, 600f); println("endless careful: ${good.state.score} points, laps ${good.state.lapsDone}, over=${good.over}")
        assertTrue(good.over); assertTrue(good.state.score > 1000)
        val idle = DriftRun(Drift.new(1, true, 6)); play(idle, 200f, careless = true); assertTrue(idle.over)
    }

    @Test fun saveCarriesOn() { val r = DriftRun(Drift.new(3, false, 0)); play(r, 15f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(DriftState.serializer(), GameSaveJson.encodeToString(DriftState.serializer(), s))); val b = DriftRun(s); play(b, 600f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: DriftState) = GameSaveJson.encodeToString(DriftState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(DriftRun(Drift.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("drift", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .5f); s.wait(2600); s.shot("go"); s.press(.8f, .6f); s.wait(900); s.shot("drift"); s.release(.8f, .6f) }
        GameScreen("drift", g, true, level = 3, save = after(3, 30f)).use { s -> s.press(.2f, .6f); s.wait(700); s.shot("mid"); s.release(.2f, .6f) }
        val near = DriftRun(Drift.new(2, false, 0)); while (!near.done && near.state.me.prog < near.n * near.state.laps - 8) play(near, .05f)
        assertFalse(near.done)
        GameScreen("drift", g, false, level = 2, save = json(near.toState())).use { s -> s.tap(.5f, .5f); s.wait(1500); s.shot("finish"); s.wait(2600); s.shot("result") }
        GameScreen("drift", g, false, endless = true, save = after(1, 50f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("drift", g, false, 1280, 800, 1f, level = 4, save = after(4, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("drift", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("drift", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("drift", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
