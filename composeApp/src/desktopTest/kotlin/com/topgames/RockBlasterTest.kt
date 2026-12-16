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

class RockBlasterTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "rock_blaster", title = "Rock Blaster", subtitle = "Break the rocks, dodge the saucers")
    private val h = 1f / 120

    /** Turns to the nearest rock, leading it, and fires when lined up; backs off with thrust when a rock comes too close. */
    private fun play(r: RockRun, secs: Float, idle: Boolean = false): Float {
        var t = 0f
        while (!r.done && !r.over && t < secs) {
            val s = r.state
            if (!idle) {
                val target = s.saucer?.let { RockBody(it.x, it.y, it.vx, it.vy, 1, -1) } ?: s.rocks.minByOrNull { hypot(RockRules.gap(s.x, it.x, RockRules.W), RockRules.gap(s.y, it.y, RockRules.H)) }
                if (target != null) {
                    var dx = RockRules.gap(s.x, target.x, RockRules.W); var dy = RockRules.gap(s.y, target.y, RockRules.H); val lead = hypot(dx, dy) / RockRules.SHOT; dx += target.vx * lead; dy += target.vy * lead
                    var diff = atan2(dx, -dy) - s.angle; while (diff > PI) diff -= 2 * PI.toFloat(); while (diff < -PI) diff += 2 * PI.toFloat()
                    r.turning = if (diff > .05f) 1 else if (diff < -.05f) -1 else 0; r.firing = abs(diff) < .18f
                    val near = s.rocks.any { hypot(RockRules.gap(s.x, it.x, RockRules.W), RockRules.gap(s.y, it.y, RockRules.H)) < RockRules.radius(it.size) + 1.1f }
                    r.thrusting = near && abs(diff) > 2f
                }
            }
            r.step(h); t += h
            for (q in r.state.rocks) assertTrue(q.x in 0f..RockRules.W && q.y in 0f..RockRules.H, "rock left the field")
            r.events.clear()
        }
        return t
    }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..12) + listOf(20, 35)) { val r = RockRun(RockRules.new(level, false, 0)); val t = play(r, 600f); assertTrue(r.done, "level $level: ${r.state.rocks.size} rocks left after ${t.toInt()} s"); out += "$level:${t.toInt()}s/hit${r.state.fails}"
            if (level <= 3) assertTrue(r.state.fails <= 3, "level $level: careful play was hit ${r.state.fails} times") }
        println(out.joinToString(" "))
    }

    @Test fun rocksSplitInTwoAndSmallOnesTurnToDust() {
        val s = RockRules.new(1, false, 0).copy(rocks = listOf(RockBody(5f, 3f, 0f, 0f, 3, 1)), nextId = 2, safe = 99f)
        val r = RockRun(s); r.fire(); repeat(60) { r.step(h) }
        assertEquals(listOf(2, 2), r.state.rocks.map { it.size }, "a big rock did not split in two")
        val small = RockRun(s.copy(rocks = listOf(RockBody(5f, 3f, 0f, 0f, 1, 1)))); small.fire(); repeat(60) { small.step(h) }; assertTrue(small.done)
    }

    @Test fun everythingWrapsRound() { val r = RockRun(RockRules.new(1, false, 0).copy(x = .05f, y = 7f, vx = -3f, vy = 0f, safe = 99f, rocks = listOf(RockBody(9f, 1f, 0f, 0f, 3, 1)))); repeat(10) { r.step(h) }; assertTrue(r.state.x > RockRules.W - .5f, "the ship did not come back on the other side") }

    @Test fun hyperspaceMovesTheShip() { val r = RockRun(RockRules.new(1, false, 0)); val x = r.state.x; val y = r.state.y; r.hyperspace(); repeat(120) { r.step(h) }; assertTrue(r.alive); assertTrue(abs(r.state.x - x) + abs(r.state.y - y) > .01f) }

    @Test fun saucersComeAndShoot() {
        val r = RockRun(RockRules.new(8, false, 0).copy(saucerIn = .1f, safe = 99f)); var came = false; var shot = false
        repeat(120 * 6) { r.step(h); if (r.events.any { it.event == RockEvent.SAUCER }) came = true; if (r.events.any { it.event == RockEvent.SAUCER_SHOT }) shot = true; r.events.clear() }
        assertTrue(came && shot, "came=$came shot=$shot")
    }

    @Test fun hitCostsAStarNotTheLevel() {
        val s = RockRules.new(2, false, 0).copy(safe = 0f, rocks = listOf(RockBody(RockRules.W / 2, RockRules.H / 2, 0f, 0f, 3, 1)))
        val r = RockRun(s); r.step(h); assertEquals(1, r.state.fails); assertFalse(r.over); repeat(400) { r.step(h) }; assertTrue(r.alive)
    }

    @Test fun endlessGoesOnAndEnds() {
        val good = RockRun(RockRules.new(1, true, 5)); play(good, 300f); println("endless careful: wave ${good.state.wave}, ${good.state.score} points, over=${good.over}"); assertTrue(good.state.wave >= 3)
        val idle = RockRun(RockRules.new(1, true, 6)); play(idle, 1500f, idle = true); assertTrue(idle.over, "a ship that never fires was never hit")
    }

    @Test fun saveCarriesOn() { val r = RockRun(RockRules.new(5, false, 0)); play(r, 10f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(RockState.serializer(), GameSaveJson.encodeToString(RockState.serializer(), s))); val b = RockRun(s); play(b, 600f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: RockState) = GameSaveJson.encodeToString(RockState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(RockRun(RockRules.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("rock", g, false).use { s -> s.wait(500); s.shot("start"); s.press(.9f, .88f); s.press(.33f, .88f); s.wait(900); s.shot("play"); s.release(.9f, .88f); s.release(.33f, .88f); s.wait(500); s.shot("later") }
        GameScreen("rock", g, true, level = 6, save = after(6, 6f)).use { s -> s.tap(.5f, .4f); s.press(.7f, .88f); s.wait(500); s.shot("mid"); s.release(.7f, .88f) }
        val saucer = RockRun(RockRules.new(9, false, 0)).also { play(it, 8f) }.toState().copy(saucer = RockSaucer(4f, 4f, 1.8f, 0f, false), shots = listOf(RockShot(5f, 6f, -2f, 4f, 1f, true)), safe = 1.5f)
        GameScreen("rock", g, false, level = 9, save = json(saucer)).use { s -> s.tap(.5f, .4f); s.wait(200); s.shot("saucer") }
        val last = RockRules.new(2, false, 0).let { it.copy(rocks = listOf(RockBody(it.x, it.y - 2f, 0f, 0f, 1, 1))) }
        GameScreen("rock", g, false, level = 2, save = json(last)).use { s -> s.press(.9f, .88f); s.wait(500); s.release(.9f, .88f); s.wait(300); s.shot("clear"); s.wait(2200); s.shot("result") }
        GameScreen("rock", g, true, endless = true, save = after(1, 40f, true)).use { s -> s.tap(.5f, .4f); s.wait(300); s.shot("endless") }
        GameScreen("rock", g, false, 1280, 800, 1f, level = 4, save = after(4, 5f)).use { s -> s.tap(.5f, .4f); s.wait(300); s.shot("desk") }
        GameScreen("rock", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 5f)).use { s -> s.tap(.5f, .4f); s.wait(300); s.shot("side") }
        GameScreen("rock", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 5f)).use { s -> s.tap(.5f, .4f); s.wait(300); s.shot("small") }
        GameScreen("rock", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
