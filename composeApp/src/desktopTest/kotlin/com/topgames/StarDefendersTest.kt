package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class StarDefendersTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "star_defenders", title = "Star Defenders", subtitle = "Hold the line against the marching swarm")
    private val h = 1f / 120

    /** Slides under the lowest invader of the nearest column and fires; steps aside from a bomb coming down on it. */
    private fun play(r: DefRun, secs: Float, idle: Boolean = false): Float {
        var t = 0f
        while (!r.done && !r.over && t < secs) {
            if (!idle) {
                val danger = r.bombs.firstOrNull { abs(it.x - r.x) < .6f && it.y > Def.GUN_Y - 3f }
                val open = (0 until r.cols).filter { c -> (0 until r.rows).any { r.aliveAt(it, c) } }
                val aim = r.ufo?.x?.takeIf { it in .5f..Def.W - .5f } ?: open.map { r.alienX(it) }.minByOrNull { abs(it - r.x) } ?: r.x
                val goal = if (danger != null) (if (danger.x > r.x) r.x - 1f else r.x + 1f) else aim
                r.moving = if (goal > r.x + .05f) 1 else if (goal < r.x - .05f) -1 else 0
                r.firing = abs(aim - r.x) < .3f
            }
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..12) + listOf(20, 35)) { val r = DefRun(Def.new(level, false, 0)); val t = play(r, 900f); assertTrue(r.done, "level $level: ${r.left} left after ${t.toInt()} s"); out += "$level:${t.toInt()}s/hit${r.fails}"
            if (level <= 3) assertTrue(r.fails <= 3, "level $level: careful play was hit ${r.fails} times") }
        println(out.joinToString(" "))
    }

    @Test fun formationMarchesDropsAndSpeedsUp() {
        val r = DefRun(Def.new(1, false, 0)); val y0 = r.fy; val first = Def.tickFor(r.d, r.all, r.all)
        repeat(120 * 30) { r.step(h); r.events.clear() }
        assertTrue(r.fy > y0, "the formation never dropped"); assertTrue(Def.tickFor(r.d, 1, r.all) < first / 4f, "one invader left is not much quicker")
    }

    @Test fun shieldsCrumbleBitByBit() {
        val r = DefRun(Def.new(1, false, 0)); val x = Def.shieldX(1); r.slide(x - r.x); val full = r.shields[1].count { it }
        r.fire(); repeat(60) { r.step(h) }; val once = r.shields[1].count { it }; assertTrue(once in 1 until full, "one shot took $full -> $once")
        repeat(20) { r.fire(); repeat(40) { r.step(h) } }; assertTrue(r.shields[1].count { it } < once)
    }

    @Test fun onlyOneShotAtATime() { val r = DefRun(Def.new(1, false, 0)); r.fire(); r.step(h); val s = r.shot; assertNotNull(s); r.fire(); assertEquals(s, r.shot) }

    @Test fun mysteryShipComes() { val r = DefRun(Def.new(3, false, 0).copy(ufoIn = .1f)); var came = false; repeat(240) { r.step(h); if (r.events.any { it.event == DefEvent.UFO }) came = true; r.events.clear() }; assertTrue(came && r.ufo != null) }

    @Test fun landingCostsAStarNotTheLevel() {
        val s = Def.new(2, false, 0).let { it.copy(fy = Def.GUN_Y - .4f - (it.rows - 1) * Def.SY, tick = 0f) }
        val r = DefRun(s); repeat(10) { r.step(h) }; assertEquals(1, r.fails); assertFalse(r.over); assertTrue(r.fy < s.fy, "not pushed back up"); repeat(600) { r.step(h) }; assertFalse(r.over); assertFalse(r.done)
    }

    @Test fun endlessGoesOnAndEnds() {
        val good = DefRun(Def.new(1, true, 5)); play(good, 400f); println("endless careful: wave ${good.wave}, ${good.score} points, over=${good.over}"); assertTrue(good.wave >= 3)
        val idle = DefRun(Def.new(1, true, 6)); play(idle, 2000f, idle = true); assertTrue(idle.over, "a cannon that never fires never lost")
    }

    @Test fun saveCarriesOn() { val r = DefRun(Def.new(5, false, 0)); play(r, 15f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(DefState.serializer(), GameSaveJson.encodeToString(DefState.serializer(), s))); val b = DefRun(s); play(b, 900f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: DefState) = GameSaveJson.encodeToString(DefState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(DefRun(Def.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("def", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.5f, .8f, .3f, .8f); s.wait(900); s.shot("play") }
        GameScreen("def", g, true, level = 6, save = after(6, 20f)).use { s -> s.tap(.5f, .7f); s.wait(500); s.shot("mid") }
        val ufo = DefRun(Def.new(4, false, 0)).also { play(it, 12f) }.toState().copy(ufo = DefUfo(3f, 2.2f, 150))
        GameScreen("def", g, false, level = 4, save = json(ufo)).use { s -> s.tap(.5f, .7f); s.wait(200); s.shot("ufo") }
        val last = Def.new(2, false, 0).let { st -> st.copy(alive = "0".repeat(st.rows * st.cols - 1) + "1", x = st.fx + (st.cols - 1) * Def.SX) }
        GameScreen("def", g, false, level = 2, save = json(last)).use { s -> s.press(.5f, .9f); s.wait(700); s.release(.5f, .9f); s.wait(200); s.shot("clear"); s.wait(2200); s.shot("result") }
        GameScreen("def", g, true, endless = true, save = after(1, 60f, true)).use { s -> s.tap(.5f, .7f); s.wait(300); s.shot("endless") }
        GameScreen("def", g, false, 1280, 800, 1f, level = 4, save = after(4, 10f)).use { s -> s.tap(.5f, .7f); s.wait(300); s.shot("desk") }
        GameScreen("def", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 10f)).use { s -> s.tap(.5f, .7f); s.wait(300); s.shot("side") }
        GameScreen("def", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 10f)).use { s -> s.tap(.5f, .7f); s.wait(300); s.shot("small") }
        GameScreen("def", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
