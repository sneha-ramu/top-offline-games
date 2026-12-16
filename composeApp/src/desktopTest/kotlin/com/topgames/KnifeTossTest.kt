package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class KnifeTossTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "knife_toss", title = "Knife Toss", subtitle = "Throw knives into the spinning log")
    private val h = 1f / KnifeRules.HZ

    /** Throws whenever the place the knife will meet is clear by a little more than a blade ([careless]: at odd moments instead). */
    private fun play(r: KnifeRun, secs: Float, careless: Boolean = false, seed: Int = 1, logs: Int = 1000): Float {
        var t = 0f; val rng = Random(seed); var wait = .4f
        while (!r.done && !r.over && t < secs && r.state.logs < logs) {
            if (r.flying < 0f) { if (careless) { wait -= h; if (wait <= 0f) { wait = .25f + rng.nextFloat() * .6f; r.throwKnife() } }
                else if (r.state.stuck.none { KnifeRules.far(it, r.target()) < KnifeRules.GAP + 2.5f } && t > .15f) r.throwKnife() }
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..40) + listOf(55, 75, 100, 150)) { val r = KnifeRun(KnifeRules.new(level, false, 0)); val t = play(r, 300f); assertTrue(r.done, "level $level: ${r.state.left} knives left after ${t}s"); assertEquals(0, r.state.fails, "level $level"); out += "$level:${t.toInt()}s" }
        println(out.joinToString(" "))
    }

    @Test fun carelessThrowsStillFinishEarlyLevels() { for (level in listOf(1, 2, 3, 4, 6)) { val r = KnifeRun(KnifeRules.new(level, false, 0)); play(r, 3000f, careless = true, seed = level); assertTrue(r.done, "level $level never cleared, ${r.state.fails} tries"); println("careless level $level: ${r.state.fails} failed tries") } }

    @Test fun endlessGoesOnUntilAMistake() {
        val good = KnifeRun(KnifeRules.new(1, true, 5)); play(good, 2000f, logs = 25); assertFalse(good.over, "a careful player lost at log ${good.stage}"); assertEquals(26, good.stage); println("careful: ${good.state.points} points, ${good.state.coins} coins")
        for (seed in 1..3) { val r = KnifeRun(KnifeRules.new(1, true, seed)); play(r, 4000f, careless = true, seed = seed); assertTrue(r.over, "careless seed $seed never missed"); println("endless careless $seed: log ${r.stage}, ${r.state.points} points") }
    }

    @Test fun knifeOnKnifeEndsTheTry() {
        val s = KnifeRules.new(4, false, 0); val r = KnifeRun(s); val bad = r.target()
        val hit = KnifeRun(s.copy(stuck = s.stuck + bad)); assertTrue(hit.throwKnife()); assertTrue(hit.events.any { it.event == KnifeEvent.HIT }); assertEquals(1, hit.state.fails); assertEquals(KnifeRules.knives(4), hit.state.left); assertEquals(KnifeRules.ready(4), hit.state.stuck.size)
        val e = KnifeRules.new(1, true, 3).let { it.copy(stuck = it.stuck + KnifeRun(it).target()) }; val over = KnifeRun(e); over.throwKnife(); assertTrue(over.over)
    }

    @Test fun applesBringCoinsAndBossesBurst() {
        val s = KnifeRules.new(5, false, 0); assertTrue(KnifeRules.boss(5)); assertTrue(s.apples.isNotEmpty())
        val r = KnifeRun(s.copy(stuck = emptyList(), apples = listOf(KnifeRun(s).target()), left = 1)); r.throwKnife()
        assertEquals(2, r.state.coins); assertTrue(r.done); assertEquals(1, r.events.first { it.event == KnifeEvent.CLEAR }.count)
        assertTrue(KnifeRules.speed(5, 0, 1f) != KnifeRules.speed(5, 0, 2f), "a boss changes speed")
        var turns = 0; var last = 0f; for (i in 0 until 1200) { val v = KnifeRules.speed(6, 0, i / 120f); if (v * last < 0f) turns++; if (v != 0f) last = v }; assertTrue(turns >= 1, "a swinging log changes direction")
    }

    @Test fun saveCarriesOn() { val r = KnifeRun(KnifeRules.new(12, false, 0)); play(r, 2f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(KnifeState.serializer(), GameSaveJson.encodeToString(KnifeState.serializer(), s))); val b = KnifeRun(s); play(b, 300f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: KnifeState) = GameSaveJson.encodeToString(KnifeState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(KnifeRun(KnifeRules.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("knife", g, false).use { s -> s.wait(400); s.shot("start"); s.tap(.5f, .5f); s.wait(300); s.tap(.5f, .5f); s.wait(40); s.shot("throw"); s.wait(400); s.tap(.5f, .5f); s.wait(500); s.shot("stuck") }
        GameScreen("knife7", g, true, level = 7, save = after(7, 3.2f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("play") }
        // The last knife of a boss log, and of a plain one: they burst.
        val boss = KnifeRules.new(10, false, 0).let { it.copy(stuck = List(9) { i -> 100f + i * 18f }, apples = emptyList(), left = 1) }
        GameScreen("knifeboss", g, false, level = 10, save = json(boss)).use { s -> s.tap(.5f, .5f); s.wait(700); s.shot("boss"); s.tap(.5f, .5f); s.wait(200); s.shot("burst1"); s.wait(350); s.shot("burst2"); s.wait(2200); s.shot("result") }
        GameScreen("knife", g, true, endless = true, save = after(1, 30f, true)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("endless") }
        GameScreen("knife", g, false, 1280, 800, 1f, level = 5, save = after(5, 3f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("desk") }
        GameScreen("knife", g, true, 2340, 1080, 2.75f, level = 12, save = after(12, 3f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("side") }
        GameScreen("knife", g, false, 720, 1280, 2.1f, level = 3, save = after(3, 2f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("small") }
        GameScreen("knife", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
