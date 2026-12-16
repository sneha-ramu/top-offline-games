package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class HelixDropTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "helix_drop", title = "Helix Drop", subtitle = "Turn the tower, drop through the gaps")
    private val h = 1f / 120

    /** Shortest turn (degrees) that puts the place [want] on the ring under the ball. */
    private fun need(r: HelixRun, ring: HelixRing, want: Float): Float { val now = HelixRules.local(ring, r.state.turn, r.state.time); return ((now - want + 540f) % 360f) - 180f }

    /** Turns the tower no faster than a hand would (360 degrees a second) towards a gap in the next ring, never over red. */
    private fun play(r: HelixRun, secs: Float, careless: Boolean = false, seed: Int = 1): Float {
        var t = 0f; val rng = Random(seed); var drift = 0f
        while (!r.done && !r.over && t < secs) {
            if (careless) { if (rng.nextFloat() < .01f) drift = (rng.nextFloat() - .5f) * 500f; r.turn(drift * h) }
            else {
                val ring = r.ring(r.below); val d = r.below - (r.state.y + HelixRules.BALL); val vy = r.state.vy
                val land = (-vy + kotlin.math.sqrt(maxOf(0f, vy * vy + 2 * HelixRules.G * d))) / HelixRules.G
                val reach = 360f * land * .9f
                // Head for the gap that can be reached soonest, going round whichever way, and stop short over a plate when red is in the way.
                val now = HelixRules.local(ring, r.state.turn, r.state.time + land); var bestTurn = 0f; var bestLeft = 1e9f
                for (k in 0 until HelixRules.SLICES) if (ring.slices[k] == 1) for (dir in listOf(-1f, 1f)) {
                    val c = (k + .5f) * HelixRules.ARC; val far = ((dir * (now - c)) % 360f + 360f) % 360f; var m = 0f; var q = 0f
                    while (q <= minOf(far, reach) + .01f) { if ((-1..1).none { e -> ring.slices[(((now - dir * q + e * 8f) % 360f + 360f) % 360f / HelixRules.ARC).toInt() % HelixRules.SLICES] == 2 }) m = q; q += 3f }
                    if (far - m < bestLeft) { bestLeft = far - m; bestTurn = dir * m }
                }
                val cur = HelixRules.local(ring, r.state.turn, r.state.time)
                r.turn(((cur - (now - bestTurn) + 540f + (now - cur)) % 360f - 180f).coerceIn(-360f * h, 360f * h))
            }
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelCanBeDropped() {
        val out = ArrayList<String>()
        for (level in (1..30) + listOf(40, 55, 80, 120)) {
            val r = HelixRun(HelixRules.new(level, false, 0)); val t = play(r, 600f)
            assertTrue(r.done, "level $level stuck at ring ${r.below}, ${r.state.fails} bursts")
            out += "$level:${t.toInt()}s/f${r.state.fails}"
            // Every ring has a way through.
            for (i in 0 until HelixRules.rings(level)) assertTrue(r.ring(i).slices.count { it == 1 } >= 1, "level $level ring $i has no gap")
        }
        println(out.joinToString(" "))
    }

    @Test fun carelessTurningStillFinishes() { for (level in listOf(1, 3, 8, 15)) { val r = HelixRun(HelixRules.new(level, false, 0)); play(r, 6000f, careless = true, seed = level); assertTrue(r.done, "level $level stuck at ring ${r.below}"); println("careless level $level: ${r.state.fails} bursts") } }

    @Test fun endlessGoesOnUntilRed() {
        val good = HelixRun(HelixRules.new(1, true, 9)); play(good, 90f); assertTrue(good.state.passed > 80, "careful endless only got ${good.state.passed} rings"); println("endless careful: ${good.state.passed} rings, ${good.state.points} points")
        for (seed in 1..3) { val r = HelixRun(HelixRules.new(1, true, seed)); play(r, 3000f, careless = true, seed = seed); assertTrue(r.over, "careless endless never burst"); println("endless careless $seed: ${r.state.passed} rings") }
    }

    @Test fun fireSmashesRed() {
        val s = HelixRules.new(10, false, 0)
        // Find a ring with red, aim the ball over red after a long fall.
        val r = HelixRun(s); val i = (5 until 30).first { r.ring(it).slices.contains(2) }; val ring = r.ring(i); val red = ring.slices.indexOf(2)
        val st = s.copy(y = i - .5f, vy = 8f, streak = 3, time = 0f).let { it.copy(turn = 90f - (red + .5f) * HelixRules.ARC - ring.spin * .02f) }
        val run = HelixRun(st); var smashed = false; repeat(60) { run.step(h); if (run.events.any { it.event == HelixEvent.SMASH }) smashed = true; run.events.clear() }
        assertTrue(smashed); assertEquals(0, run.state.fails); assertTrue(run.smashed(i))
        val run2 = HelixRun(st.copy(streak = 0)); var burst = false; repeat(60) { run2.step(h); if (run2.events.any { it.event == HelixEvent.BURST }) burst = true; run2.events.clear() }
        assertTrue(burst); assertEquals(1, run2.state.fails); assertFalse(run2.over)
    }

    @Test fun saveCarriesOn() { val r = HelixRun(HelixRules.new(6, false, 0)); play(r, 5f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(HelixState.serializer(), GameSaveJson.encodeToString(HelixState.serializer(), s))); val b = HelixRun(s); play(b, 600f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: HelixState) = GameSaveJson.encodeToString(HelixState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(HelixRun(HelixRules.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("helix", g, false).use { s -> s.wait(400); s.shot("start"); s.drag(.3f, .6f, .7f, .6f, 400); s.wait(500); s.shot("turned"); s.drag(.7f, .6f, .2f, .6f, 900); s.wait(600); s.shot("drop") }
        GameScreen("helix9", g, true, level = 9, save = after(9, 6f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("play") }
        GameScreen("helix", g, false, level = 3, save = json(HelixRules.new(3, false, 0).let { val r = HelixRun(it); it.copy(y = HelixRules.rings(3) - 1.6f, passed = HelixRules.rings(3) - 2, turn = 90f - 15f - r.ring(HelixRules.rings(3) - 1).slices.indexOf(1) * 30f) })).use { s -> s.tap(.5f, .5f); s.wait(900); s.shot("goal"); s.wait(2000); s.shot("result") }
        GameScreen("helix", g, true, endless = true, save = after(1, 20f, true)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("endless") }
        GameScreen("helix", g, false, 1280, 800, 1f, level = 5, save = after(5, 4f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("desk") }
        GameScreen("helix", g, true, 2340, 1080, 2.75f, level = 12, save = after(12, 4f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("side") }
        GameScreen("helix", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 3f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("small") }
        GameScreen("helix", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
