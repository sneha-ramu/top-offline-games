package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.*

class HoleGobbleTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "hole_gobble", title = "Hole Gobble", subtitle = "Swallow the town, grow ever bigger")
    private val h = 1f / 120

    /** Steers like a player: to the best bite near the hole (size for distance), thinking a few times a second. */
    private fun play(r: HoleRun, secs: Float, careless: Boolean = false, seed: Int = 1): Float {
        var t = 0f; val rng = Random(seed); var think = 0f; var tx = 0f; var ty = 0f
        while (!r.done && !r.timeUp && t < secs) {
            think -= h
            if (think <= 0f) { think = .25f; val me = r.state.me
                if (careless) { if (rng.nextFloat() < .3f) { tx = rng.nextFloat() * HoleRules.W; ty = rng.nextFloat() * HoleRules.H } }
                else { var best = -1; var score = 0f
                    for ((i, th) in r.things.withIndex()) { if (r.isGone(i) || th.size > me.r * HoleRules.FIT) continue; val d = hypot(th.x - me.x, th.y - me.y); val v = th.size * th.size / (d + .6f); if (v > score) { score = v; best = i } }
                    if (best >= 0) { tx = r.things[best].x; ty = r.things[best].y } } }
            val dx = tx - r.state.me.x; val dy = ty - r.state.me.y; val d = hypot(dx, dy)
            if (d > .05f) { r.dirX = dx / d; r.dirY = dy / d } else { r.dirX = 0f; r.dirY = 0f }
            r.step(h); t += h; r.events.clear()
        }
        return t
    }

    @Test fun everyLevelCanBeWon() {
        val out = ArrayList<String>()
        for (level in (1..16) + listOf(20, 30, 50)) { val r = HoleRun(HoleRules.new(level, false, 0)); val t = play(r, 200f); assertTrue(r.done, "level $level: ${(r.share * 100).toInt()}% of ${(HoleRules.goal(level) * 100).toInt()}% when time ran out"); out += "$level:${t.toInt()}s/${r.stars()}*" }
        println(out.joinToString(" "))
    }

    @Test fun aWanderingHoleGrowsButMayRunOutOfTime() { for (level in listOf(1, 5)) { val r = HoleRun(HoleRules.new(level, false, 0)); play(r, 200f, careless = true, seed = level); assertTrue(r.done || r.timeUp); assertTrue(r.state.me.r > HoleRules.START * 1.5f, "never grew"); println("careless level $level: ${(r.share * 100).toInt()}% done=${r.done}") } }

    @Test fun townIsFullAndFair() {
        for (seed in listOf(3, 71, 500)) { val things = HoleRules.town(seed, 1)
            assertTrue(things.size in 250..900, "${things.size} things"); assertTrue(things.count { it.kind.size <= HoleRules.START * HoleRules.FIT } > 80, "too few first bites")
            assertTrue(things.any { it.kind == HoleKind.TOWER || it.kind == HoleKind.BLOCK }); println("town $seed: ${things.size} things, ${things.groupBy { it.kind }.mapValues { it.value.size }}") }
    }

    @Test fun endlessBuildsTheNextTown() { val r = HoleRun(HoleRules.new(1, true, 7)); var towns = 0; var t = 0f
        while (t < 400f && towns < 1) { play(r, 5f); r.events.clear(); t += 5f; if (r.state.town > 1) towns++ }
        assertEquals(2, r.state.town, "endless never moved on"); assertTrue(r.state.me.r < 1.2f, "the hole should start small again") }

    @Test fun biggerHoleSwallowsRival() {
        val s = HoleRules.new(6, false, 0); val rv = s.rivals.first()
        val r = HoleRun(s.copy(me = HoleBody(rv.x + .2f, rv.y, 2f))); r.step(h)
        assertTrue(r.events.any { it.event == HoleEvent.SWALLOW }); assertTrue(r.state.rivals.first().r < 1f)
    }

    @Test fun saveCarriesOn() { val r = HoleRun(HoleRules.new(5, false, 0)); play(r, 10f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(HoleState.serializer(), GameSaveJson.encodeToString(HoleState.serializer(), s))); val b = HoleRun(s); assertEquals(r.share, b.share, .0001f); play(b, 200f); assertTrue(b.done) }

    @Test fun centredStickStopsBeforeFingerLifts() {
        SportScreen("hole-centre", game, w = 360, h = 760, density = 1f).use { screen ->
            fun position(): Float {
                screen.store.onAppBackgrounded()
                val saved = assertNotNull(screen.store.loadGameJson(screen.store.saveSlotFor(game.id)))
                screen.store.onAppForegrounded()
                return GameSaveJson.decodeFromString(HoleState.serializer(), saved).me.x
            }
            val start = position()
            screen.press(.5f, .5f)
            screen.wait(64)
            screen.move(.7f, .5f)
            screen.wait(448)
            screen.move(.5f, .5f)
            screen.wait(128)
            val centred = position()
            assertTrue(centred > start)
            screen.wait(576)
            assertEquals(centred, position(), .01f)
            screen.release(.5f, .5f)
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: HoleState) = GameSaveJson.encodeToString(HoleState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(HoleRun(HoleRules.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("hole", g, false).use { s -> s.wait(400); s.shot("start"); s.drag(.5f, .7f, .62f, .6f, 900) { s.shot("steer") }; s.wait(300); s.shot("after") }
        GameScreen("hole", g, false, level = 3, save = after(3, 30f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("mid") }
        GameScreen("hole6", g, true, level = 6, save = after(6, 50f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("rivals") }
        GameScreen("hole", g, false, level = 2, save = json(HoleRun(HoleRules.new(2, false, 0)).also { play(it, 200f) }.toState().let { it.copy(gone = it.gone.dropLast(1), by = it.by.dropLast(1)) })).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("win"); s.wait(2000); s.shot("result") }
        GameScreen("hole", g, true, endless = true, save = after(1, 40f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("hole", g, false, 1280, 800, 1f, level = 4, save = after(4, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("hole", g, true, 2340, 1080, 2.75f, level = 8, save = after(8, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("hole", g, false, 720, 1280, 2.1f, level = 1, save = after(1, 15f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("hole", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
