package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.*

class SkyHopperTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "sky_hopper_jump", title = "Sky Hopper", subtitle = "Bounce up the clouds")
    private val h = 1f / 120

    /** Steers like a player: going up, towards the highest platform it can still reach; coming down, towards the best one below. */
    private fun play(r: HopRun, secs: Float, wobble: Float = 0f, seed: Int = 1): Float {
        val rng = Random(seed); var t = 0f; var think = 0f; var miss = 0f
        while (!r.done && !r.over && t < secs) {
            think -= h
            if (think <= 0f) { think = .05f; val s = r.state; r.ensure(s.y + 30f)
                val apex = s.y + max(0f, s.vy) * max(0f, s.vy) / (2 * HopRules.G)
                val pick = r.plats.filter { !r.isBroken(it.id) && it.y <= apex - .15f && it.y >= s.y - 7f && (s.vy > 0f || it.y <= s.y) }.maxByOrNull { it.y - (if (it.kind == HopRules.TWIG) .6f else 0f) }
                if (pick != null) { val drop = max(0f, (if (s.vy > 0f) apex else s.y) - pick.y); val eta = (if (s.vy > 0f) s.vy / HopRules.G else 0f) + sqrt(2 * drop / HopRules.G)
                    if (rng.nextFloat() < wobble * .05f) miss = (rng.nextFloat() - .5f) * 6f
                    r.aim = HopRules.wrap(pick.xAt(s.time + eta) + miss); miss *= .8f } }
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelIsClimbed() {
        val out = ArrayList<String>()
        for (level in (1..20) + listOf(30, 45)) { val r = HopRun(HopRules.new(level, false, 0)); val t = play(r, 900f); assertTrue(r.done, "level $level stuck at ${r.state.top.toInt()} m")
            out += "$level:${t.toInt()}s/fall${r.state.fails}/*${r.state.stars}"; if (level <= 8) assertTrue(r.state.fails <= 1, "level $level: careful play fell ${r.state.fails} times") }
        println(out.joinToString(" "))
    }

    @Test fun nobodyIsStuck() {
        // Not steering at all still gets there, lifted by the wind after each fall.
        val idle = HopRun(HopRules.new(1, false, 0)); var t = 0f; while (!idle.done && t < 900f) { idle.step(h); t += h; idle.events.clear() }
        assertTrue(idle.done, "an idle player got stuck at ${idle.state.top} m"); println("idle level 1: ${t.toInt()} s, ${idle.state.fails} lifts")
        for (level in listOf(3, 12)) { val r = HopRun(HopRules.new(level, false, 0)); play(r, 1500f, wobble = 1f, seed = level); assertTrue(r.done); println("wobbly level $level: ${r.state.fails} falls") }
    }

    @Test fun everyPlatformIsInReach() {
        for ((level, endless) in listOf(1 to false, 10 to false, 40 to false, 1 to true)) { val r = HopRun(HopRules.new(level, endless, 7)); r.ensure(if (endless) 1500f else HopRules.goal(level) + 10f)
            var lastSolid = 0f; for (p in r.plats) { if (p.kind != HopRules.TWIG) { assertTrue(p.y - lastSolid < HopRules.reach * .99f, "level $level gap ${p.y - lastSolid} at ${p.y}"); lastSolid = p.y } } }
    }

    @Test fun sameSkyWhateverTheSteps() {
        val a = HopRun(HopRules.new(5, false, 0)); a.ensure(300f); val b = HopRun(HopRules.new(5, false, 0)); for (k in 1..30) b.ensure(k * 10f)
        val n = minOf(a.plats.size, b.plats.size); for (i in 0 until n) { assertEquals(a.plats[i].x, b.plats[i].x); assertEquals(a.plats[i].y, b.plats[i].y) }
    }

    @Test fun endlessEndsAtTheFirstFall() {
        val good = HopRun(HopRules.new(1, true, 3)); play(good, 150f); println("endless careful: ${good.state.top.toInt()} m, over=${good.over}"); assertTrue(good.state.top > 300f)
        // Dropped where nothing is below: the run ends at once, with no wind to lift you.
        val probe = HopRun(HopRules.new(1, true, 3)); probe.ensure(130f)
        val x = (0 until 20).map { it * .5f }.first { x -> probe.plats.none { p -> p.y in 93.5f..100.5f && abs(HopRules.toward(p.x, x)) < p.w / 2 + p.range + .6f } }
        val drop = HopRun(HopRules.new(1, true, 3).copy(x = x, y = 100f, vy = 0f, top = 100f, cam = 100f - HopRules.BELOW)); var t = 0f
        while (!drop.over && t < 5f) { drop.step(h); t += h }; assertTrue(drop.over, "a fall in endless ends the run")
        // In a level, a hopper left alone on one cloud is breezed on and never bounces there for ever.
        val idle = HopRun(HopRules.new(2, false, 0)); t = 0f; while (!idle.done && t < 600f) { idle.step(h); t += h; idle.events.clear() }; assertTrue(idle.done, "idle stuck at ${idle.state.top}")
    }

    @Test fun springsAndTwigs() {
        val r = HopRun(HopRules.new(1, false, 0)); r.ensure(50f)
        val spring = HopPlat(999, 5f, 4f, 2f, HopRules.CLOUD, true, false, false); r.plats.add(0, spring)
        val s = HopRun(HopRules.new(1, false, 0).copy(y = 4.2f, vy = -2f, x = 5f, cam = 0f)); s.plats.add(spring); s.plats.add(HopPlat(1000, 9f, 900f, 1f, 0, false, false, false))
        repeat(10) { s.step(h) }; assertTrue(s.state.vy > HopRules.JUMP + 2f, "a spring throws higher")
        val tw = HopRun(HopRules.new(1, false, 0).copy(y = 4.2f, vy = -2f, x = 5f, cam = 0f)); tw.plats.add(HopPlat(5, 5f, 4f, 1.5f, HopRules.TWIG, false, false, false)); tw.plats.add(HopPlat(6, 9f, 900f, 1f, 0, false, false, false))
        repeat(10) { tw.step(h) }; assertTrue(tw.isBroken(5)); assertTrue(tw.state.vy > 0f)
    }

    @Test fun saveCarriesOn() {
        val r = HopRun(HopRules.new(6, false, 0)); play(r, 15f); val s = r.toState(); assertTrue(s.isUsable)
        assertEquals(s, GameSaveJson.decodeFromString(SkyHopState.serializer(), GameSaveJson.encodeToString(SkyHopState.serializer(), s)))
        val b = HopRun(s); play(b, 900f); assertTrue(b.done)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: SkyHopState) = GameSaveJson.encodeToString(SkyHopState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(HopRun(HopRules.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("hop", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .5f); s.wait(700); s.shot("bounce"); s.drag(.5f, .6f, .2f, .6f, 500) { s.shot("steer") } }
        GameScreen("hop", g, false, level = 5, save = after(5, 25f)).use { s -> s.wait(300); s.shot("mid"); s.tap(.5f, .5f); s.wait(500); s.shot("mid_run") }
        GameScreen("hop", g, true, level = 5, save = after(5, 25f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("mid") }
        GameScreen("hop", g, false, level = 12, save = after(12, 60f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("high") }
        GameScreen("hop", g, false, endless = true, save = after(1, 60f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("hop", g, true, endless = true, save = after(1, 100f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("hop", g, false, level = 1, save = json(HopRules.new(1, false, 4).copy(y = HopRules.goal(1) - 3f, top = HopRules.goal(1) - 3f, cam = HopRules.goal(1) - 7.5f, vy = 12f))).use { s -> s.tap(.5f, .5f); s.wait(600); s.shot("goal"); s.wait(2200); s.shot("result") }
        GameScreen("hop", g, false, level = 3, save = json(HopRules.new(3, false, 4).copy(y = 30f, top = 40f, cam = 35.5f, vy = -6f))).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("rescue") }
        GameScreen("hop", g, false, 1280, 800, 1f, level = 4, save = after(4, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("hop", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 30f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("hop", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("hop", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
