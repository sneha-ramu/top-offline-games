package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CurlingTest {
    private val game get() = GameCatalog500.byId("table_tennis_rally")!!.copy(id = "curling_stones", title = "Curling", subtitle = "Slide, sweep and score in the house")

    @Test fun scoringAndEnds() {
        val stones = listOf(CurlStone(0, .1f, Curling.TEE), CurlStone(0, -.5f, Curling.TEE + .3f), CurlStone(1, .9f, Curling.TEE), CurlStone(0, 1.5f, Curling.TEE + .8f), CurlStone(1, 0f, Curling.TEE + 3f))
        assertEquals(0 to 2, Curling.count(stones))
        assertEquals(-1 to 0, Curling.count(listOf(CurlStone(0, 0f, Curling.TEE - 3f))))
        var s = Curling.new(1, 3); assertEquals(1, s.thrower, "without the hammer throws first"); assertEquals(listOf(4, 4), s.left)
        repeat(7) { s = Curling.settle(s, s.stones) }; assertEquals(0, s.thrower); assertEquals(listOf(1, 0), s.left)
        s = Curling.settle(s, stones); assertEquals(2, s.end); assertEquals(listOf(2, 0), s.score); assertEquals(1, s.hammer, "the side that scored loses the hammer"); assertTrue(s.stones.isEmpty())
        // A blank end keeps the hammer; a drawn match gets an extra end.
        repeat(8) { s = Curling.settle(s, emptyList()) }; assertEquals(1, s.hammer); assertEquals(3, s.end); assertEquals(0, s.winner)
        val tie = Curling.new(1, 3).copy(end = 2, score = listOf(1, 0), thrown = 7); val t2 = Curling.settle(tie, listOf(CurlStone(1, 0f, Curling.TEE))); assertEquals(3, t2.ends); assertEquals(-1, t2.winner)
        val json = GameSaveJson.encodeToString(CurlingState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(CurlingState.serializer(), json))
    }

    @Test fun stonesSlideAndCurl() {
        for (curl in listOf(-1, 1)) {
            val sim = CurlSim(emptyList()); sim.throwStone(0, Curling.weightFor(Curling.TEE), 0f, curl); sim.run()
            val r = sim.result().single(); println("@ draw weight, curl $curl: stops at x ${r.x}, z ${r.z}")
            assertTrue(abs(r.z - Curling.TEE) < 1.2f); assertTrue(r.x * curl in .6f..1.5f)
        }
        // Sweeping carries it further and straighter.
        val a = CurlSim(emptyList()).apply { throwStone(0, .4f, 0f, 1); run() }.bodies[0]; val b = CurlSim(emptyList()).apply { throwStone(0, .4f, 0f, 1); run(sweep = 1f) }.bodies[0]
        println("@ swept ${b.z - a.z} m further, ${a.x - b.x} m straighter"); assertTrue(b.z > a.z + 2f); assertTrue(b.x < a.x)
        // Too light: taken off. Too heavy: out the back.
        assertTrue(CurlSim(emptyList()).apply { throwStone(0, .05f, 0f, 1); run() }.result().isEmpty())
        assertTrue(CurlSim(emptyList()).apply { throwStone(0, 1f, 0f, 1); run() }.result().isEmpty())
        // A hit knocks a stone out of the house.
        val hit = CurlSim(listOf(CurlStone(1, .9f, Curling.TEE))); hit.throwStone(0, 1f, .9f - .25f, 1); hit.run()
        println("@ takeout leaves ${hit.result()}"); assertTrue(hit.hits > 0); assertTrue(hit.result().none { it.team == 1 && Curling.inHouse(it) })
    }

    @Test fun botsPlay() {
        // A strong computer beats a weak one; nothing gets stuck.
        var strong = 0
        for (g in 1..6) {
            var s = Curling.new(1, g).copy(ends = 2)
            val a = CurlBot(0, .3f, g); val b = CurlBot(1, .95f, g + 9)
            var n = 0
            while (s.winner < 0 && n++ < 80) { val bot = if (s.thrower == 0) a else b; val t = bot.plan(s); val sim = CurlSim(s.stones); sim.throwStone(s.thrower, t.weight, t.broom, t.curl); sim.run(); assertTrue(!sim.stuck); s = Curling.settle(s, sim.result()) }
            println("@ match $g: weak ${s.score[0]}, strong ${s.score[1]}"); if (s.winner == 1) strong++
        }
        assertTrue(strong >= 4)
    }

    /** A careful player who aims at the button with draw weight, a little off each time, against the level's computer. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 4, 10, 20)) {
            var won = 0; val n = 6
            for (g in 1..n) {
                var s = Curling.new(level, g); val rng = Random(g * 13 + level); var k = 0
                while (s.winner < 0 && k++ < 80) {
                    val sim = CurlSim(s.stones)
                    if (s.thrower == 0) sim.throwStone(0, Curling.weightFor(Curling.TEE) + (rng.nextFloat() - .5f) * .06f, -.9f + (rng.nextFloat() - .5f) * .5f, 1)
                    else { val t = CurlBot(1, Curling.skill(level), rng.nextInt()).plan(s); sim.throwStone(1, t.weight, t.broom, t.curl) }
                    sim.run(); s = Curling.settle(s, sim.result())
                }
                if (s.winner == 0) won++
            }
            println("@ level $level: a careful drawer wins $won of $n")
            if (level == 1) assertTrue(won >= 4, "level 1 too hard")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: CurlingState) = GameSaveJson.encodeToString(CurlingState.serializer(), s)
        val mid = Curling.new(1, 4).copy(hammer = 1, thrown = 4, stones = listOf(CurlStone(0, .3f, Curling.TEE + .2f), CurlStone(1, -.8f, Curling.TEE - .5f), CurlStone(1, .2f, Curling.TEE - 4f), CurlStone(0, 1.1f, Curling.TEE + 1f)))
        SportScreen("curling", g, false, level = 1, save = json(mid)).use { v ->
            v.wait(1500); v.shot("start"); v.tap(.35f, .3f); v.wait(300); v.shot("broom")
            v.drag(.5f, .7f, .5f, .79f, 500) { v.shot("pull") }; v.wait(1200); v.shot("slide")
            v.press(.5f, .5f); v.wait(1500); v.shot("sweep"); v.release(.5f, .5f); v.wait(4500); v.shot("house"); v.wait(4000); v.shot("after")
        }
        SportScreen("curling", g, true, level = 3).use { v -> v.wait(9000); v.shot("night") }
        SportScreen("curling", g, false, level = 1).use { v -> v.store.setFriends(g.id, true); v.wait(1600); v.shot("two") }
        SportScreen("curling", g, false, 1280, 800, 1f, level = 4, save = json(mid.copy(level = 4))).use { it.wait(1600); it.shot("desk") }
        SportScreen("curling", g, true, 2340, 1080, 2.75f, level = 5, save = json(mid.copy(level = 5))).use { it.wait(1600); it.shot("side") }
        SportScreen("curling", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(1600); it.shot("small") }
        for (i in 0..3) SportScreen("curling", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2100); v.shot("guide$i") }
    }
}
