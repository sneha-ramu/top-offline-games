package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class PaperPlaneTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "paper_plane_glide", title = "Paper Plane", subtitle = "Glide through the house")
    private val h = 1f / 120

    /** Flies like a person: aims for a height that clears what is coming, climbing in warm air, with some slop. */
    private fun play(r: PlaneRun, secs: Float, slop: Float = 0f, seed: Int = 1): Float {
        val rng = Random(seed); var t = 0f; var late = 0f; var want = false
        while (!r.done && !r.over && t < secs) {
            val s = r.state
            var aim = 7f
            for (th in r.near(s.x, 7f)) { if (th.x1 < s.x - .5f || th.x0 > s.x + 6f) continue
                when (th.kind) {
                    PlaneRules.FLOOR_THING -> aim = maxOf(aim, th.y1 + 1.4f)
                    PlaneRules.CAT -> aim = maxOf(aim, th.y1 + th.reach + 1.3f)
                    PlaneRules.HANG -> aim = minOf(aim, th.y0 - 1.2f)
                    PlaneRules.FAN -> aim = maxOf(aim, 8f)
                    PlaneRules.SHELF -> if (s.y > th.y1 - .2f) aim = maxOf(aim, th.y1 + 1.2f) else aim = minOf(aim, th.y0 - 1.1f)
                } }
            val warm = r.near(s.x, 1f).any { it.kind == PlaneRules.VENT && s.x in it.x0..it.x1 }
            val now = if (warm) s.y < 10f else s.y < aim && s.speed > 5.5f
            if (now != want) { if (late <= 0f) late = rng.nextFloat() * slop; late -= h; if (late <= 0f) want = now }
            r.lift = want
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelIsFlown() {
        val out = ArrayList<String>()
        for (level in (1..16) + listOf(25, 40)) { val r = PlaneRun(PlaneRules.new(level, false, 0)); val t = play(r, 900f)
            assertTrue(r.done, "level $level stuck at ${r.state.x.toInt()} m"); out += "$level:${t.toInt()}s/b${r.state.fails}/*${r.state.stars}"
            if (level <= 5) assertTrue(r.state.fails <= 2, "level $level: careful play bumped ${r.state.fails} times") }
        println(out.joinToString(" "))
    }

    @Test fun nobodyIsStuck() {
        val idle = PlaneRun(PlaneRules.new(3, false, 0)); var t = 0f; while (!idle.done && t < 900f) { idle.step(h); t += h; idle.events.clear() }
        assertTrue(idle.done, "idle stuck at ${idle.state.x}"); println("idle level 3: ${t.toInt()} s, ${idle.state.fails} bumps")
        val held = PlaneRun(PlaneRules.new(8, false, 0)); held.lift = true; t = 0f; while (!held.done && t < 1500f) { held.lift = true; held.step(h); t += h; held.events.clear() }
        assertTrue(held.done, "always holding stuck at ${held.state.x}"); println("always holding level 8: ${t.toInt()} s")
        val sloppy = PlaneRun(PlaneRules.new(10, false, 0)); play(sloppy, 1500f, slop = .35f, seed = 4); assertTrue(sloppy.done); println("sloppy level 10: ${sloppy.state.fails} bumps")
    }

    @Test fun climbingCostsSpeed() {
        val r = PlaneRun(PlaneRules.new(1, false, 0).copy(y = 6f)); r.lift = true; repeat(60) { r.step(h) }
        assertTrue(r.state.speed < 7.5f && r.state.y > 6f); val y = r.state.y; r.lift = false; repeat(120) { r.step(h) }; assertTrue(r.state.y < y + .5f)
    }

    @Test fun gapsStayOpen() {
        for ((level, endless) in listOf(1 to false, 20 to false, 1 to true)) { val r = PlaneRun(PlaneRules.new(level, endless, 7))
            for (n in 0..40) { val things = r.chunk(n)
                for (a in things) for (b in things) if (a !== b && a.kind != PlaneRules.STAR && b.kind != PlaneRules.STAR && a.kind != PlaneRules.VENT && b.kind != PlaneRules.VENT)
                    assertFalse(a.x1 > b.x0 - .5f && a.x0 < b.x1 + .5f && a.id < b.id, "level $level chunk $n things too close") } }
    }

    @Test fun endlessHasThreeSheets() {
        val far = (3..6).map { seed -> val good = PlaneRun(PlaneRules.new(1, true, seed)); play(good, 300f); good.state.far.toInt() }
        println("endless careful: $far m"); assertTrue(far.average() > 400, "careful play should glide far: $far"); assertTrue(far.min() > 120, "no run should end almost at once: $far")
        val idle = PlaneRun(PlaneRules.new(1, true, 3)); var t = 0f; while (!idle.over && t < 120f) { idle.step(h); t += h }; assertTrue(idle.over); assertEquals(0, idle.state.sheets)
    }

    @Test fun saveCarriesOn() {
        val r = PlaneRun(PlaneRules.new(5, false, 0)); play(r, 15f); val s = r.toState(); assertTrue(s.isUsable)
        assertEquals(s, GameSaveJson.decodeFromString(PlaneState.serializer(), GameSaveJson.encodeToString(PlaneState.serializer(), s)))
        val b = PlaneRun(s); play(b, 900f); assertTrue(b.done)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: PlaneState) = GameSaveJson.encodeToString(PlaneState.serializer(), s)
        fun at(level: Int, x: Float, endless: Boolean = false): String { val r = PlaneRun(PlaneRules.new(level, endless, 4)); var t = 0f; while (r.state.x < x && !r.done && t < 600f) { play(r, .5f); t += .5f }; r.events.clear(); return json(r.toState()) }
        GameScreen("plane", g, false).use { s -> s.wait(500); s.shot("start"); s.press(.5f, .5f); s.wait(700); s.shot("climb"); s.release(.5f, .5f); s.wait(600); s.shot("glide") }
        for (dark in listOf(false, true)) {
            GameScreen("plane", g, dark, level = 8, save = at(8, 40f)).use { s -> s.press(.5f, .5f); s.wait(250); s.shot("living") }
            GameScreen("plane", g, dark, level = 8, save = at(8, 125f)).use { s -> s.press(.5f, .5f); s.wait(250); s.shot("kitchen") }
            GameScreen("plane", g, dark, level = 8, save = at(8, 205f)).use { s -> s.press(.5f, .5f); s.wait(250); s.shot("garden") }
        }
        GameScreen("plane", g, false, endless = true, save = at(1, 70f, true)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("plane", g, false, level = 1, save = json(PlaneRules.new(1, false, 4).copy(x = PlaneRules.goal(1) - 8f, y = 6f, check = 120f))).use { s -> s.tap(.5f, .5f); s.wait(900); s.shot("goal"); s.wait(2200); s.shot("result") }
        GameScreen("plane", g, false, level = 2, save = json(PlaneRules.new(2, false, 4).copy(x = 50f, y = .6f, pitch = -.2f, check = 30f))).use { s -> s.tap(.5f, .5f); s.wait(200); s.shot("bump"); s.wait(500); s.shot("refold") }
        GameScreen("plane", g, false, 1280, 800, 1f, level = 5, save = at(5, 70f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("plane", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 100f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("plane", g, false, 720, 1280, 2.1f, level = 2, save = at(2, 40f)).use { s -> s.press(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("plane", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
