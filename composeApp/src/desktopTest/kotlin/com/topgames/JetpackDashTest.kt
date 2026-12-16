package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.random.Random
import kotlin.test.*

class JetpackDashTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "jetpack_dash", title = "Jetpack Dash", subtitle = "Hold to fly through the lab")
    private val h = 1f / 120

    /** How far height [y] is from any zapper or missile [dt] seconds from now. */
    private fun clearAt(r: JetRun, y: Float, dt: Float): Float {
        val s = r.state; var worst = 99f; val ax = s.x + r.speed * dt
        for (n in floor((ax - 3f) / JetRules.CHUNK).toInt()..floor((ax + 3f) / JetRules.CHUNK).toInt()) for (t in r.chunk(n)) if (t.kind == JetRules.ZAPPER) { val e = JetRules.ends(t, s.time + dt); worst = min(worst, JetRules.reach(ax, y, e[0], e[1], e[2], e[3])) }
        for (m in s.missiles) { val a = if (m.t + dt < 0f) JetRules.START else JetRules.START - (m.t + dt) * (r.speed + 9f); if (a > -1f && a < 1.2f) worst = min(worst, abs(m.y - y)) else if (m.t < 0f) worst = min(worst, abs(m.y - y) + .4f) }
        return worst
    }

    /** How clear the way to height [y] is: along the climb or drop there, then holding that height a little while. */
    private fun clear(r: JetRun, y: Float): Float {
        val y0 = r.state.y; var worst = 99f
        for (j in 0..10) { val yj = y0 + (y - y0) * j / 10f; worst = min(worst, clearAt(r, yj, abs(yj - y0) / 6.5f + .04f)) }
        val arrive = abs(y - y0) / 6.5f; for (q in 1..8) worst = min(worst, clearAt(r, y, arrive + q * .09f))
        return worst
    }

    /** Picks the safest height a little ahead and flies towards it, as a careful player would. */
    private fun play(r: JetRun, secs: Float, careless: Boolean = false, seed: Int = 1): Float {
        var t = 0f; val rng = Random(seed); var aim = 5f; var think = 0f; var hold = 0f
        while (!r.done && !r.over && t < secs) {
            if (careless) { hold -= h; if (hold <= 0f) { hold = .15f + rng.nextFloat() * .5f; r.holding = !r.holding } }
            else {
                think -= h
                if (think <= 0f) { think = .05f; var best = aim; var score = -99f
                    var y = JetRules.CEIL; while (y <= JetRules.FLOOR) { val c = min(clear(r, y), 1.5f) - abs(y - r.state.y) * .05f; if (c > score) { score = c; best = y }; y += .25f }
                    aim = best }
                val s = r.state; val want = aim - s.y - s.vy * .18f
                r.holding = want < 0f
            }
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelCanBeFlown() {
        val out = ArrayList<String>()
        for (level in (1..20) + listOf(30, 45)) { val r = JetRun(JetRules.new(level, false, 0)); val t = play(r, 600f); assertTrue(r.done, "level $level stuck at ${r.metres} m"); out += "$level:${t.toInt()}s/hit${r.state.fails}/c${r.state.coins}"; assertTrue(r.state.fails <= (if (level <= 6) 3 else 25), "level $level: careful flying hit ${r.state.fails} times") }
        println(out.joinToString(" "))
    }

    @Test fun carelessFlyingStillFinishes() { for (level in listOf(1, 6, 15)) { val r = JetRun(JetRules.new(level, false, 0)); play(r, 900f, careless = true, seed = level); assertTrue(r.done); println("careless level $level: ${r.state.fails} hits") } }

    @Test fun endlessEndsOnAHit() {
        val good = JetRun(JetRules.new(1, true, 3)); play(good, 90f); println("endless careful: ${good.metres} m over=${good.over}"); assertTrue(good.metres > 300, "careful endless only ${good.metres} m")
        for (seed in 1..3) { val r = JetRun(JetRules.new(1, true, seed)); play(r, 900f, careless = true, seed = seed); assertTrue(r.over); println("endless careless $seed: ${r.metres} m") }
    }

    @Test fun shieldAndMachinesTakeAHit() {
        val s = JetRules.new(1, true, 3).copy(x = 100f)
        for (start in listOf(s.copy(shield = true), s.copy(ride = JetRules.SUIT), s.copy(ride = JetRules.MECH))) {
            val r = JetRun(start.copy(missiles = listOf(JetMissile(start.y, 10f, 1)))); r.step(h)
            // A missile just at the runner.
            val m = JetRun(start.copy(missiles = listOf(JetMissile(start.y, JetRules.START / (r.speed + 9f), 1)))); m.step(h)
            assertFalse(m.over, "a hit ended the run despite ${start.shield}/${start.ride}"); assertFalse(m.state.shield); assertEquals(0, m.state.ride)
        }
        val bare = JetRun(s.copy(missiles = listOf(JetMissile(s.y, JetRules.START / (JetRules.speed(100f, 1, true) + 9f), 1)))); bare.step(h); assertTrue(bare.over)
    }

    @Test fun gravitySuitFlips() { val r = JetRun(JetRules.new(1, false, 0).copy(ride = JetRules.SUIT)); r.tap(); repeat(120) { r.step(h) }; assertEquals(JetRules.CEIL, r.state.y, .01f); r.tap(); repeat(120) { r.step(h) }; assertEquals(JetRules.FLOOR, r.state.y, .01f) }

    @Test fun saveCarriesOn() { val r = JetRun(JetRules.new(4, false, 0)); play(r, 12f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(JetState.serializer(), GameSaveJson.encodeToString(JetState.serializer(), s))); val b = JetRun(s); play(b, 600f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: JetState) = GameSaveJson.encodeToString(JetState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(JetRun(JetRules.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("jet", g, false).use { s -> s.wait(400); s.shot("start"); s.drag(.6f, .6f, .6f, .6f, 700) { s.shot("fly") }; s.wait(300); s.shot("fall") }
        GameScreen("jet5", g, true, level = 5, save = after(5, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("play") }
        GameScreen("jet", g, false, level = 8, save = json(JetRules.new(8, false, 0).copy(x = 70f, y = 5f, missiles = listOf(JetMissile(5f, -.8f, 1), JetMissile(3f, .15f, 2)), shield = true, magnet = 4f))).use { s -> s.tap(.5f, .5f); s.wait(100); s.shot("missile") }
        GameScreen("jet", g, true, level = 3, save = json(JetRules.new(3, false, 0).copy(x = 40f, y = 6f, ride = JetRules.MECH))).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("mech") }
        GameScreen("jet", g, false, level = 1, save = json(JetRules.new(1, false, 0).copy(x = JetRules.goal(1) - 2f))).use { s -> s.tap(.5f, .5f); s.wait(900); s.shot("goal"); s.wait(2000); s.shot("result") }
        GameScreen("jet", g, true, endless = true, save = after(1, 30f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("jet", g, false, 1280, 800, 1f, level = 4, save = after(4, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("jet", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("jet", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 8f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("jet", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
