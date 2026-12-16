package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class BallSmashTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "stack_smash", title = "Ball Smash", subtitle = "Hold to smash down, let go before black")
    private val h = 1f / 120

    /** Will the next [n] strikes from now all land on colour? Looks ahead the way a player watches the plate come round. */
    private fun safe(r: SmashRun, n: Int, react: Float): Boolean {
        val s = r.state; val base = if (r.holding) maxOf(h, s.wait) else h
        for (q in 0 until n) { val p = r.plate(s.top + q); if (p.goal) return true
            for (late in listOf(0f, react)) if (SmashRules.under(p, r.spin, s.time + base + q * SmashRules.GAP + late) == 1 && s.fever <= .2f) return false }
        return true
    }

    /** Holds while the next few strikes are safe, judged a reaction time ahead; [careless] holds and lets go at random. */
    private fun play(r: SmashRun, secs: Float, careless: Boolean = false, seed: Int = 1, react: Float = .12f): Float {
        var t = 0f; val rng = Random(seed); var hold = 0f
        while (!r.done && !r.over && t < secs) {
            if (careless) { if (hold <= 0f) { hold = .1f + rng.nextFloat() * .7f; r.holding = !r.holding }; hold -= h }
            else r.holding = safe(r, 1, react)
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelCanBeSmashed() {
        val out = ArrayList<String>()
        for (level in (1..30) + listOf(40, 60, 90)) { val r = SmashRun(SmashRules.new(level, false, 0)); val t = play(r, 600f); assertTrue(r.done, "level $level stuck at plate ${r.state.top}, ${r.state.fails} cracks"); assertEquals(0, r.state.fails, "level $level"); out += "$level:${t.toInt()}s" }
        println(out.joinToString(" "))
        // Every plate leaves at least three of its eight slices to smash.
        for (level in listOf(1, 10, 30, 90)) for (i in 0 until SmashRules.plates(level)) assertTrue(SmashRules.plate(level, false, level * 53 + 11, i).slices.count { it == 0 } >= 3, "level $level plate $i")
    }

    @Test fun carelessHoldingStillFinishes() { for (level in listOf(1, 4, 9, 20)) { val r = SmashRun(SmashRules.new(level, false, 0)); play(r, 4000f, careless = true, seed = level); assertTrue(r.done, "level $level stuck at ${r.state.top}"); println("careless level $level: ${r.state.fails} cracks") } }

    @Test fun endlessEndsOnlyOnDark() {
        val good = SmashRun(SmashRules.new(1, true, 5)); play(good, 120f); assertFalse(good.over, "careful endless cracked at ${good.state.top}"); assertTrue(good.state.top > 300); println("endless careful: ${good.state.top} plates")
        for (seed in 1..3) { val r = SmashRun(SmashRules.new(1, true, seed)); play(r, 2000f, careless = true, seed = seed); assertTrue(r.over); println("endless careless $seed: ${r.state.top} plates") }
    }

    @Test fun feverBreaksDark() {
        val r = SmashRun(SmashRules.new(12, false, 0)); r.holding = true
        var fever = false; var t = 0f
        // Hold through safe plates until the bar fills.
        while (!fever && t < 60f) { r.holding = safe(r, 2, .02f) || r.hot; r.step(h); t += h; if (r.events.any { it.event == SmashEvent.FEVER }) fever = true; r.events.clear() }
        assertTrue(fever, "the bar never filled"); assertTrue(r.hot)
        val before = r.state.fails; r.holding = true; repeat(120) { r.step(h); r.events.clear() }
        assertEquals(before, r.state.fails, "a white hot ball cracked")
    }

    @Test fun saveCarriesOn() { val r = SmashRun(SmashRules.new(7, false, 0)); play(r, 3f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(SmashState.serializer(), GameSaveJson.encodeToString(SmashState.serializer(), s))); val b = SmashRun(s); play(b, 600f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: SmashState) = GameSaveJson.encodeToString(SmashState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(SmashRun(SmashRules.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("smash", g, false).use { s -> s.wait(400); s.shot("start"); s.tap(.5f, .5f); s.drag(.5f, .7f, .5f, .7f, 600) { s.shot("hold") }; s.wait(500); s.shot("after") }
        GameScreen("smash8", g, true, level = 8, save = after(8, 3f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("play") }
        GameScreen("smash", g, false, level = 12, save = json(SmashRules.new(12, false, 0).copy(top = 20, heat = 1f, fever = 3f))).use { s -> s.tap(.5f, .5f); s.wait(200); s.shot("fever") }
        GameScreen("smash", g, false, level = 2, save = json(SmashRules.new(2, false, 0).copy(top = SmashRules.plates(2) - 3))).use { s -> s.tap(.5f, .5f); s.drag(.5f, .7f, .5f, .7f, 700) { s.shot("goal") }; s.wait(2000); s.shot("result") }
        GameScreen("smash", g, true, endless = true, save = after(1, 15f, true)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("endless") }
        GameScreen("smash", g, false, 1280, 800, 1f, level = 5, save = after(5, 3f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("desk") }
        GameScreen("smash", g, true, 2340, 1080, 2.75f, level = 10, save = after(10, 3f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("side") }
        GameScreen("smash", g, false, 720, 1280, 2.1f, level = 3, save = after(3, 2f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("small") }
        GameScreen("smash", g, false, guide = true).use { s -> s.wait(1200); s.shot("guide1"); for (i in 2..3) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
