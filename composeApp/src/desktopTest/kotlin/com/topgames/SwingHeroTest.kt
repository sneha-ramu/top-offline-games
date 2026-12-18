package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.*

class SwingHeroTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "swing_hero_rope", title = "Swing Hero", subtitle = "Swing, let go, fly")
    private val h = 1f / 120

    /** Plays like a person: grabs the next hook when falling, lets go when swinging up past the bottom, with some slop. */
    private fun play(r: SwingRun, secs: Float, slop: Float = 0f, seed: Int = 1): Float {
        val rng = Random(seed); var t = 0f; var lag = 0f
        while (!r.done && !r.over && t < secs) {
            val s = r.state
            if (lag > 0f) lag -= h
            else if (s.hook < 0) { if ((s.vy < 1f || s.y < 5f) && r.target() != null) { r.grab(); lag = rng.nextFloat() * slop } }
            else { val hk = r.hookAt(s.hook)!!; val hx = hk.xAt(s.time)
                // Let go when past the hook and rising, at a good angle.
                if (s.x > hx + 1.2f && s.vy > 3f && (s.vy > 6f || s.y > hk.y - 3.5f)) { r.release(); lag = rng.nextFloat() * slop } }
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelIsSwung() {
        val out = ArrayList<String>()
        for (level in (1..16) + listOf(25, 40)) { val r = SwingRun(SwingRules.new(level, false, 0)); val t = play(r, 600f)
            assertTrue(r.done, "level $level stuck at ${r.state.x.toInt()} m"); out += "$level:${t.toInt()}s/b${r.state.fails}/*${r.state.stars}"
            if (level <= 6) assertTrue(r.state.fails <= 2, "level $level: careful play bounced ${r.state.fails} times") }
        println(out.joinToString(" "))
    }

    @Test fun nobodyIsStuck() {
        // Never touching the screen still moves on: the awnings keep bouncing you forward.
        val idle = SwingRun(SwingRules.new(1, false, 0)); var t = 0f; while (!idle.done && t < 600f) { idle.step(h); t += h; idle.events.clear() }
        assertTrue(idle.done, "idle stuck at ${idle.state.x}"); println("idle level 1: ${t.toInt()} s")
        // Holding all the time: grabs every hook it can, and lets go only when a new hold starts.
        val clumsy = SwingRun(SwingRules.new(4, false, 0)); play(clumsy, 900f, slop = .4f, seed = 9); assertTrue(clumsy.done); println("sloppy level 4: ${clumsy.state.fails} bounces")
    }

    @Test fun hooksAreAlwaysInReach() {
        for ((level, endless) in listOf(1 to false, 12 to false, 40 to false, 1 to true)) { val r = SwingRun(SwingRules.new(level, endless, 5))
            val hooks = (0..40).flatMap { r.chunk(it) }.filter { it.kind == SwingRules.HOOK }
            for ((a, b) in hooks.zipWithNext()) assertTrue(b.x - a.x + a.range + b.range < SwingRules.MAX + .05f, "level $level gap ${b.x - a.x} (+${a.range + b.range} sliding) at ${a.x}") }
    }

    @Test fun ropeHoldsLength() {
        val r = SwingRun(SwingRules.new(1, false, 0).copy(x = 6f, y = 8f, vx = 6f, vy = 0f)); r.grab(); assertTrue(r.state.hook >= 0)
        val hk = r.hookAt(r.state.hook)!!; repeat(120) { r.step(h); assertTrue(hypot(r.state.x - hk.x, r.state.y - hk.y) <= r.state.rope + .01f) }
        r.release(); assertEquals(-1, r.state.hook)
    }

    @Test fun endlessEndsAtTheGround() {
        val good = SwingRun(SwingRules.new(1, true, 3)); play(good, 120f); println("endless careful: ${good.state.x.toInt()} m over=${good.over}"); assertTrue(good.state.x > 400f)
        val idle = SwingRun(SwingRules.new(1, true, 3)); var t = 0f; while (!idle.over && t < 20f) { idle.step(h); t += h }; assertTrue(idle.over)
    }

    @Test fun saveCarriesOn() {
        val r = SwingRun(SwingRules.new(5, false, 0)); play(r, 12f); val s = r.toState(); assertTrue(s.isUsable)
        assertEquals(s, GameSaveJson.decodeFromString(SwingState.serializer(), GameSaveJson.encodeToString(SwingState.serializer(), s)))
        val b = SwingRun(s); play(b, 600f); assertTrue(b.done)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: SwingState) = GameSaveJson.encodeToString(SwingState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false, hold: Boolean = true): String { val r = SwingRun(SwingRules.new(level, endless, 4)); play(r, secs)
            if (hold && r.state.hook < 0) { var k = 0; while (r.target() == null && k++ < 400) r.step(h); r.grab() }; r.events.clear(); return json(r.toState()) }
        GameScreen("swing", g, false).use { s -> s.wait(500); s.shot("start"); s.press(.5f, .5f); s.wait(900); s.shot("hold"); s.release(.5f, .5f); s.wait(500); s.shot("fly") }
        GameScreen("swing", g, false, level = 3, save = after(3, 14f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("city") }
        GameScreen("swing", g, false, level = 4, save = after(4, 14f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("jungle") }
        GameScreen("swing", g, true, level = 3, save = after(3, 14f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("city") }
        GameScreen("swing", g, true, level = 4, save = after(4, 14f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("jungle") }
        GameScreen("swing", g, false, endless = true, save = after(1, 30f, true)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("swing", g, false, level = 1, save = json(SwingRules.new(1, false, 4).copy(x = SwingRules.goal(1) - 9f, y = 9f, vx = 12f, vy = 4f))).use { s -> s.tap(.5f, .5f); s.wait(900); s.shot("goal"); s.wait(2200); s.shot("result") }
        GameScreen("swing", g, false, level = 2, save = json(SwingRules.new(2, false, 4).copy(x = 40f, y = 2.5f, vx = 6f, vy = -8f))).use { s -> s.tap(.5f, .5f); s.wait(350); s.shot("bounce") }
        GameScreen("swing", g, false, 1280, 800, 1f, level = 5, save = after(5, 16f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("swing", g, true, 2340, 1080, 2.75f, level = 6, save = after(6, 16f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("swing", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 10f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("swing", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
