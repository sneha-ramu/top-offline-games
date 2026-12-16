package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class RouletteTest {
    @Test fun theWheelIsARealEuropeanOne() {
        assertEquals((0..36).toSet(), Roulette.Wheel.toSet()); assertEquals(37, Roulette.Wheel.size)
        // Red and black take turns all the way round; zero sits alone.
        Roulette.Wheel.drop(1).zipWithNext { a, b -> assertNotEquals(a in Roulette.Reds, b in Roulette.Reds, "$a next to $b") }
    }

    @Test fun everyBetKeepsTheSameSmallHouseEdge() {
        for (spot in Roulette.Spots) {
            val back = (0..36).sumOf { n -> if (Roulette.covers(spot, n)) Roulette.pays(spot) + 1 else 0 }
            assertEquals(36, back, "$spot should return 36 of every 37 chips")
        }
    }

    @Test fun betsUndoAgainAndSettle() {
        var s = Roulette.new(1, false)
        s = Roulette.bet(s, "n17", 25); s = Roulette.bet(s, "red", 100); s = Roulette.bet(s, "n17", 25)
        assertEquals(350, s.chips); assertEquals(150, s.staked)
        s = Roulette.undo(s); assertEquals(25, s.bets["n17"]); assertEquals(375, s.chips)
        val hit = Roulette.settle(s, 17); assertEquals(375 + 25 * 36, hit.chips, "17 is black, so red loses"); assertTrue(hit.bets.isEmpty()); assertEquals(listOf(17), hit.history)
        val again = Roulette.again(hit); assertEquals(mapOf("n17" to 25, "red" to 100), again.bets)
        val broke = Roulette.settle(Roulette.bet(Roulette.new(1, true), "n1", 500), 2)
        assertEquals(Roulette.TOP_UP, broke.chips); assertEquals(1, broke.topUps)
        assertSame(s, Roulette.bet(s, "nowhere", 5))
    }

    @Test fun aLevelIsWinnableAndEndlessNeverStops() {
        val rng = Random(4); var wins = 0
        repeat(400) {
            var s = Roulette.new(1, false); var n = 0
            while (!Roulette.won(s) && n++ < 400) s = Roulette.settle(Roulette.bet(s, listOf("red", "black", "low", "odd").random(rng), 100), Roulette.spin(rng))
            if (Roulette.won(s)) wins++
        }
        assertTrue(wins > 360, "a careful player gets there: $wins of 400")
        var e = Roulette.new(1, true); repeat(20_000) { e = Roulette.settle(Roulette.bet(e, Roulette.Spots.random(rng), 100), Roulette.spin(rng)); assertTrue(e.chips >= 5) }
        assertFalse(Roulette.won(e)); assertEquals(60, e.history.size)
    }

    @Test fun theBallNeverJumps() {
        var a = RouletteBall.ahead(0f); var h = RouletteBall.height(0f)
        for (i in 1..2000) { val u = i / 2000f; val b = RouletteBall.ahead(u); val g = RouletteBall.height(u); assertTrue(b <= a && a - b < 12f, "at $u"); assertTrue(abs(g - h) < .04f, "height at $u"); a = b; h = g }
        assertEquals(0f, a); assertEquals(0f, h, .001f)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("european_roulette")!!
        for (dark in listOf(false, true)) GameScreen("roulette", g, dark).use { s ->
            s.shot("start"); s.tap(.50f, .62f); s.tap(.10f, .62f); s.tap(.88f, .45f); s.wait(400); s.shot("bets"); assertTrue(s.store.isSoundOn(g.id))
            s.tap(.88f, .945f); s.wait(1500); s.shot("roll"); s.wait(4700); s.shot("landed"); s.wait(2200); s.shot("after")
        }
        GameScreen("roulette", g, false, 1280, 800, 1f).use { it.wait(300); it.shot("desk") }
        GameScreen("roulette", g, true, 2340, 1080, 2.75f).use { it.wait(300); it.shot("side") }
        GameScreen("roulette", g, false, 720, 1280, 2.1f).use { it.wait(300); it.shot("small") }
        GameScreen("roulette", g, false, guide = true).use { it.wait(1600); it.shot("guide") }
    }
}
