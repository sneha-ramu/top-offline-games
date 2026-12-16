package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class HighwayNitroTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "highway_nitro", title = "Highway Nitro", subtitle = "Weave through traffic, burn nitro")
    private val h = 1f / 120

    /** Picks the lane with the most room ahead and slides to it; brakes when boxed in. Careless steers at random. */
    private fun play(r: NitroRun, secs: Float, careless: Boolean = false, seed: Int = 1): Float {
        val rng = Random(seed); var t = 0f; var wander = 0f
        while (!r.done && !r.over && t < secs) {
            val s = r.state
            if (careless) { wander -= h; if (wander <= 0f) { wander = .5f + rng.nextFloat() * 2f; r.slide((rng.nextFloat() - .5f) * 6f) }; r.boosting = rng.nextFloat() < .3f }
            else {
                fun room(x: Float) = s.cars.filter { abs(it.x - x) < (Nitro.SIZE[it.kind].first + Nitro.CAR_W) / 2 + .3f && it.y > s.y - 6f }.minOfOrNull { it.y - Nitro.SIZE[it.kind].second / 2 - s.y } ?: 999f
                val here = (0 until s.lanes).minByOrNull { abs(Nitro.laneX(it) - s.x) }!!
                val reach = (0 until s.lanes).filter { l -> val lo = minOf(here, l); val hi = maxOf(here, l); (lo..hi).all { it == here || room(Nitro.laneX(it)) > 7f } }
                val best = reach.maxByOrNull { room(Nitro.laneX(it)) - abs(it - here) * 3f } ?: here
                r.slide((Nitro.laneX(best) - s.aim).coerceIn(-.5f, .5f))
                r.braking = room(s.x) < 9f; r.boosting = s.nitro > .5f && room(s.x) > 60f
            }
            r.step(h); t += h; r.events.clear()
            assertTrue(r.state.x in 0f..Nitro.width(r.state.lanes), "the car left the road")
        }
        return t
    }

    @Test fun everyLevelCanBeFinished() {
        val out = ArrayList<String>()
        for (level in (1..10) + listOf(15, 25, 40)) { val r = NitroRun(Nitro.new(level, false, 0)); val t = play(r, 900f); assertTrue(r.done, "level $level: ${r.state.y.toInt()} of ${r.state.goal.toInt()} m after ${t.toInt()} s"); out += "$level:${t.toInt()}s/bump${r.state.crashes}/close${r.state.close}/coins${r.state.got}"
            if (level <= 3) assertTrue(r.state.crashes <= 2, "level $level: careful driving crashed ${r.state.crashes} times") }
        println(out.joinToString(" "))
    }

    @Test fun carelessDrivingStillReachesTheFinish() { for (level in listOf(1, 6, 20)) { val r = NitroRun(Nitro.new(level, false, 0)); play(r, 1200f, careless = true, seed = level); assertTrue(r.done, "level $level careless: stuck at ${r.state.y}"); println("careless $level: bumps ${r.state.crashes}") } }

    @Test fun trafficNeverRamsFromBehind() {
        // Crawl along braking in one lane: nothing behind should run into the car.
        val r = NitroRun(Nitro.new(5, false, 0)); var hits = 0
        repeat(120 * 60) { r.braking = true; val was = r.state; val behind = was.cars.filter { it.y < was.y }.map { it.id }.toSet(); r.step(h)
            if (r.state.crashes > was.crashes) { val s = r.state; val hit = s.cars.minByOrNull { abs(it.x - s.x) + abs(it.y - s.y) }; if (hit != null && hit.id in behind) hits++ }; r.events.clear() }
        assertEquals(0, hits, "a car came from behind")
    }

    @Test fun closePassScoresAndFillsNitro() {
        val s = Nitro.new(2, false, 0).let { it.copy(speed = 30f, nitro = 0f, cars = listOf(NitroCar(1, it.x + Nitro.CAR_W + .3f, it.y + 6f, 10f, 1, 0)), nextCar = 1e9f) }
        val r = NitroRun(s); var close = false; repeat(120 * 2) { r.step(h); if (r.events.any { it.event == NitroEvent.CLOSE }) close = true; r.events.clear() }
        assertTrue(close, "no close pass"); assertTrue(r.state.nitro > .1f)
    }

    @Test fun nitroIsFasterAndRunsOut() { val r = NitroRun(Nitro.new(1, false, 0).copy(nitro = 1f, nextCar = 1e9f)); r.boosting = true; repeat(120 * 3) { r.step(h) }; assertTrue(r.state.speed > Nitro.TOP + 5f); repeat(120 * 5) { r.step(h) }; assertTrue(r.state.nitro < .06f); assertFalse(r.boostOn); assertTrue(r.state.speed < Nitro.BOOST) }

    @Test fun endlessGoesOnAndEnds() {
        val good = NitroRun(Nitro.new(1, true, 5)); play(good, 300f); println("endless careful: ${good.state.y.toInt()} m, ${good.state.score} points, hearts ${good.state.hearts}, over=${good.over}"); assertTrue(good.state.y > 3000f)
        val bad = NitroRun(Nitro.new(1, true, 6)); play(bad, 3000f, careless = true, seed = 3); assertTrue(bad.over, "careless driving never ended")
    }

    @Test fun saveCarriesOn() { val r = NitroRun(Nitro.new(4, false, 0)); play(r, 15f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(NitroState.serializer(), GameSaveJson.encodeToString(NitroState.serializer(), s))); val b = NitroRun(s); play(b, 900f); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: NitroState) = GameSaveJson.encodeToString(NitroState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(NitroRun(Nitro.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("nitro", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.5f, .5f, .3f, .5f); s.wait(1500); s.shot("play") }
        GameScreen("nitro", g, false, level = 3, save = after(3, 25f)).use { s -> s.tap(.5f, .5f); s.press(.85f, .95f); s.wait(700); s.shot("rain"); s.release(.85f, .95f) }
        GameScreen("nitro", g, true, level = 4, save = after(4, 20f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("fog") }
        val night = NitroRun(Nitro.new(1, true, 9)).also { play(it, 75f) }.toState()
        GameScreen("nitro", g, true, endless = true, save = json(night)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("night") }
        val last = Nitro.new(2, false, 0).let { it.copy(y = it.goal - 40f) }
        GameScreen("nitro", g, false, level = 2, save = json(last)).use { s -> s.tap(.5f, .5f); s.wait(1500); s.shot("finish"); s.wait(2200); s.shot("result") }
        GameScreen("nitro", g, false, 1280, 800, 1f, level = 6, save = after(6, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("nitro", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("nitro", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("nitro", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
