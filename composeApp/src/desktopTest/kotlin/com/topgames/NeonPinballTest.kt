package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.*

class NeonPinballTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "pinball_neon", title = "Neon Pinball", subtitle = "Flip, bump and light up the table")
    private val h = 1f / 120

    /** Flips when a ball comes down over a flipper and launches from the plunger with a random pull. Careless flips at random. */
    private fun play(r: PinRun, secs: Float, careless: Boolean = false, seed: Int = 1): Float {
        val rng = Random(seed); var t = 0f; var hold = floatArrayOf(0f, 0f); var pullFor = -1f; var lastScore = -1; var quiet = 0f
        while (!r.done && !r.over && t < secs) {
            for (side in 0..1) {
                val px = if (side == 0) Pin.LX else Pin.RX
                val want = if (careless) rng.nextFloat() < .01f else r.balls.any { b -> val along = if (side == 0) b.x - px else px - b.x; along in -.2f..1.9f && b.y in Pin.FY - 1.3f..Pin.FY + .9f && b.vy > -1f && hypot(b.vx, b.vy) > 1.2f }
                if (want && hold[side] <= 0f) hold[side] = .18f
                hold[side] -= h; r.press(side, hold[side] > 0f)
            }
            if (r.onPlunger && pullFor < 0f && r.pull == 0f) pullFor = .4f + rng.nextFloat() * .8f
            r.pulling = pullFor > 0f; pullFor -= h
            r.step(h); t += h
            if (r.score != lastScore || r.balls.isEmpty()) { lastScore = r.score; quiet = 0f } else quiet += h
            assertTrue(quiet < 90f, "no points for 90 s: balls ${r.balls.map { "(%.2f, %.2f, v %.2f, %.2f, hold %.2f)".format(it.x, it.y, it.vx, it.vy, it.hold) }} flippers ${r.leftUp}/${r.rightUp} pull ${r.pull}")
            for (b in r.balls) { assertTrue(b.x.isFinite() && b.y.isFinite()); assertTrue(b.x > -1.5f && b.x < Pin.W + 1.5f, "ball flew off the side at ${b.x}") }
            r.events.clear()
        }
        return t
    }

    @Test fun ballRollsBouncesAndDrains() {
        // A ball dropped in the middle with the flippers down falls between them and drains.
        val r = PinRun(Pin.new(1, false, 0).copy(balls = listOf(PinBall(4.625f, 12f)), armed = false, saver = 0f)); var drained = false
        repeat(120 * 6) { r.step(h); if (r.events.any { it.event == PinEvent.DRAIN }) drained = true; r.events.clear() }
        assertTrue(drained, "the ball never drained"); assertEquals(2, r.left)
    }

    @Test fun flipperHitsTheBallUpTheTable() {
        // A ball resting on the raised left flipper's cradle, then dropped and hit as it slides.
        val r = PinRun(Pin.new(1, false, 0).copy(balls = listOf(PinBall(3.6f, 14.6f)), armed = false))
        repeat(20) { r.step(h) }; r.press(0, true); var top = 99f; repeat(120) { r.step(h); r.balls.firstOrNull()?.let { top = minOf(top, it.y) } }
        assertTrue(top < 9f, "the flipped ball only rose to $top")
    }

    @Test fun plungerLaunchesIntoPlay() {
        val r = PinRun(Pin.new(1, false, 0)); r.pulling = true; repeat(120) { r.step(h) }; r.pulling = false; var left = false
        var saving = false
        repeat(120 * 3) { r.step(h); if (r.balls.any { it.x < 8.9f }) left = true; if (r.saver > 0f) saving = true }; assertTrue(left, "a full pull did not get the ball out of the shooter lane")
        assertTrue(saving, "the ball saver did not start")
    }

    @Test fun ballSaverGivesItBack() {
        val r = PinRun(Pin.new(1, false, 0).copy(balls = listOf(PinBall(4.625f, 16.5f, 0f, 5f)), armed = false, saver = 5f)); repeat(120 * 3) { r.step(h) }
        assertEquals(3, r.left); assertTrue(r.onPlunger, "the saved ball is not back on the plunger")
    }

    @Test fun bumpersKickAndScore() { val r = PinRun(Pin.new(1, false, 0).copy(balls = listOf(PinBall(3.3f, 4.4f, 0f, 2f)), armed = false)); repeat(30) { r.step(h) }; assertTrue(r.score >= 100); assertTrue(hypot(r.balls[0].vx, r.balls[0].vy) > 8f) }

    @Test fun bankLightsLockAndScoopStartsMultiball() {
        val t = Pin.table(0); val sc = t.scoop
        val r = PinRun(Pin.new(1, true, 0).copy(table = 0, lockLit = true, balls = listOf(PinBall(sc.x, sc.y - .6f, 0f, 2f)), armed = false))
        var multi = false; repeat(120 * 5) { r.step(h); if (r.events.any { it.event == PinEvent.MULTI }) multi = true; r.events.clear() }
        assertTrue(multi, "the scoop did not start multiball"); assertTrue(r.balls.size >= 2 || r.multi > 0, "no extra balls came out")
    }

    @Test fun rampCarriesTheBallToTheLeftInlane() {
        for (table in 0 until Pin.TABLES) { val tb = Pin.table(table); val (mx, my) = tb.ramp[0]
            val r = PinRun(Pin.new(1, true, 0).copy(table = table, balls = listOf(PinBall(mx, my + 1.2f, 0f, -12f)), armed = false)); var rode = false; var outAt: Float? = null
            repeat(120 * 3) { r.step(h); if (r.events.any { it.event == PinEvent.RAMP }) rode = true; if (r.events.any { it.event == PinEvent.RAMP_OUT }) outAt = r.balls.firstOrNull()?.x; r.events.clear() }
            assertTrue(rode, "table $table: the ball did not go up the ramp"); assertEquals(1, r.ramps); assertTrue(r.score >= 750, "ramp points")
            assertTrue((outAt ?: 9f) < 2f, "table $table: the ball should come off the ramp into the left inlane, at $outAt") }
    }

    @Test fun noBallStaysStuck() {
        for (table in 0 until Pin.TABLES) { val r = PinRun(Pin.new(1, true, 7).copy(table = table)); play(r, 240f, careless = true, seed = table)
            // In four careless minutes the game moves on: balls drain and new ones come, and no ball sits still for long.
            assertTrue(r.ball > 1 || r.over, "table $table: still on ball 1 after careless play") }
    }

    @Test fun everyLevelCanBeReached() {
        val out = ArrayList<String>()
        for (level in listOf(1, 2, 3, 4, 5, 6, 9, 12)) { val r = PinRun(Pin.new(level, false, 0)); val t = play(r, 3600f, seed = level); assertTrue(r.done, "level $level: ${r.score} of ${r.goal} after ${t.toInt()} s"); out += "$level:${t.toInt()}s/ball${r.ball}/extra${r.extra}" }
        println(out.joinToString(" "))
    }

    @Test fun endlessIsThreeBallsAndEnds() {
        for (seed in 1..3) { val r = PinRun(Pin.new(1, true, seed)); val t = play(r, 7200f, seed = seed); println("endless $seed: ${r.score} in ${t.toInt()} s, balls ${r.ball - 1}, over=${r.over}"); assertTrue(r.over) }
    }

    @Test fun saveCarriesOn() { val r = PinRun(Pin.new(3, false, 0)); play(r, 20f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(PinState.serializer(), GameSaveJson.encodeToString(PinState.serializer(), s))); val b = PinRun(s); play(b, 3600f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: PinState) = GameSaveJson.encodeToString(PinState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false, table: Int? = null) = json(PinRun(Pin.new(level, endless, 4).let { if (table != null) it.copy(table = table) else it }).also { play(it, secs) }.toState())
        GameScreen("pin", g, false).use { s -> s.wait(500); s.shot("start"); s.press(.7f, .6f); s.wait(900); s.shot("pull"); s.release(.7f, .6f); s.wait(700); s.shot("launch") }
        GameScreen("pin", g, true, level = 2, save = after(2, 25f)).use { s -> s.tap(.3f, .6f); s.wait(300); s.shot("mid") }
        val multi = PinRun(Pin.new(3, false, 0)).also { play(it, 12f) }.toState().copy(lockLit = true, drops = 5, lanes = 5, mult = 3, balls = listOf(PinBall(4f, 6f, 3f, -4f), PinBall(6f, 9f, -2f, 3f), PinBall(2.5f, 11f, 1f, 1f)), saver = 6f)
        GameScreen("pin", g, false, level = 3, save = json(multi)).use { s -> s.press(.3f, .6f); s.wait(250); s.shot("multi"); s.release(.3f, .6f) }
        val t0 = Pin.table(0); val onRamp = Pin.new(1, false, 0).copy(balls = listOf(PinBall(t0.ramp[0].first, t0.ramp[0].second, 0f, 0f, t0.rampTime * .62f, ramp = 1), PinBall(5.2f, 12.5f, 1f, 2f)), armed = false, ramps = 2, drops = 6)
        GameScreen("pin", g, true, level = 1, save = json(onRamp)).use { s -> s.tap(.3f, .6f); s.wait(150); s.shot("ramp") }
        val last = Pin.new(1, false, 0).let { it.copy(score = it.goal - 50, balls = listOf(PinBall(3.3f, 4.2f, 0f, 3f)), armed = false) }
        GameScreen("pin", g, false, level = 1, save = json(last)).use { s -> s.tap(.5f, .3f); s.wait(500); s.shot("clear"); s.wait(2200); s.shot("result") }
        GameScreen("pin", g, true, endless = true, save = after(1, 30f, true, 1)).use { s -> s.tap(.3f, .6f); s.wait(300); s.shot("endless") }
        GameScreen("pin", g, false, endless = true, save = after(1, 30f, true, 2)).use { s -> s.tap(.3f, .6f); s.wait(300); s.shot("ember") }
        GameScreen("pin", g, false, 1280, 800, 1f, level = 4, save = after(4, 10f)).use { s -> s.tap(.3f, .6f); s.wait(300); s.shot("desk") }
        GameScreen("pin", g, true, 2340, 1080, 2.75f, level = 5, save = after(5, 10f)).use { s -> s.tap(.3f, .6f); s.wait(300); s.shot("side") }
        GameScreen("pin", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 10f)).use { s -> s.tap(.3f, .6f); s.wait(300); s.shot("small") }
        GameScreen("pin", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..5) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
