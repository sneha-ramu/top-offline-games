package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BowlingTest {
    @Test fun tenPinScoring() {
        assertEquals(300, Bowling.total(List(12) { 10 })); assertTrue(Bowling.done(List(12) { 10 }))
        assertEquals(0, Bowling.total(List(20) { 0 })); assertTrue(Bowling.done(List(20) { 0 }))
        assertEquals(150, Bowling.total(List(21) { 5 })); assertTrue(Bowling.done(List(21) { 5 }))
        assertEquals(90, Bowling.total(List(10) { listOf(9, 0) }.flatten()))
        // Strike, then 3 and 4: 17 + 7.
        assertEquals(24, Bowling.total(listOf(10, 3, 4)))
        // Spare then 5: 15 + 5 so far, the second frame not closed yet counts nothing.
        assertEquals(15, Bowling.total(listOf(7, 3, 5)))
        // The total of a strike waits for its two balls.
        assertEquals(0, Bowling.total(listOf(10, 3))); assertEquals(null, Bowling.frames(listOf(10, 3))[0].total)
        // Tenth frame: strike, strike, 7 = 27; spare and one more; open closes after two.
        val nine = List(18) { 0 }
        assertEquals(27, Bowling.total(nine + listOf(10, 10, 7))); assertTrue(!Bowling.done(nine + listOf(10, 10)))
        assertEquals(18, Bowling.total(nine + listOf(6, 4, 8))); assertTrue(!Bowling.done(nine + listOf(6, 4)))
        assertTrue(Bowling.done(nine + listOf(6, 3))); assertEquals(9, Bowling.total(nine + listOf(6, 3)))
        // A known game: 167.
        assertEquals(167, Bowling.total(listOf(10, 7, 3, 9, 0, 10, 0, 8, 8, 2, 0, 6, 10, 10, 10, 8, 1)))
        assertEquals(listOf("X"), Bowling.marks(Bowling.frames(listOf(10))[0], false)); assertEquals(listOf("7", "/"), Bowling.marks(Bowling.frames(listOf(7, 3))[0], false)); assertEquals(listOf("-", "8"), Bowling.marks(Bowling.frames(listOf(0, 8))[0], false))
        assertEquals(listOf("X", "X", "7"), Bowling.marks(Bowling.frames(nine + listOf(10, 10, 7))[9], true)); assertEquals(listOf("6", "/", "X"), Bowling.marks(Bowling.frames(nine + listOf(6, 4, 10))[9], true))
        assertEquals(listOf("X", "3", "/"), Bowling.marks(Bowling.frames(nine + listOf(10, 3, 7))[9], true))
        assertTrue(Bowling.freshRack(listOf(10))); assertTrue(!Bowling.freshRack(listOf(3))); assertTrue(Bowling.freshRack(listOf(3, 4))); assertTrue(Bowling.freshRack(nine + listOf(10))); assertTrue(!Bowling.freshRack(nine + listOf(10, 4)))
    }

    @Test fun pinsBehave() {
        val all = List(10) { true }
        val gutter = Bowling.roll(all, BowlThrow(.45f, .03f, 7.5f, 0f)); assertTrue(gutter.gutter); assertEquals(0, gutter.fell.size)
        val plan = Bowling.plan(all); val r = Bowling.roll(all, plan); println("@ plan $plan -> ${r.fell.size} pins")
        assertTrue(r.fell.size >= 9, "the best throw only gets ${r.fell.size}")
        // Pocket hits strike often, but not always; a straight head-on hit leaves pins more often.
        var strikes = 0; val rng = Random(3)
        repeat(60) { val t = plan.copy(angle = plan.angle + (rng.nextFloat() - .5f) * .006f, x = plan.x + (rng.nextFloat() - .5f) * .04f); if (Bowling.roll(all, t).fell.size == 10) strikes++ }
        println("@ near the pocket: $strikes of 60 strikes"); assertTrue(strikes in 12..57)
        // The 10 pin alone can be picked up.
        val ten = List(10) { it == 9 }; assertEquals(listOf(9), Bowling.roll(ten, Bowling.plan(ten)).fell)
    }

    @Test fun gamesFlow() {
        for (two in listOf(false, true)) {
            var s = Bowling.new(2, 4, false, two); var n = 0
            while (!s.over && n++ < 60) s = Bowling.play(s, Bowling.think(s, if (s.turn == 0) .9f else .4f)).state
            assertTrue(s.over, "game stuck"); assertTrue(Bowling.done(s.rolls[0]) && Bowling.done(s.rolls[1])); println("@ two=$two: ${s.score(0)} to ${s.score(1)} in $n balls")
        }
        var e = Bowling.new(1, 4, true, false); var n = 0; while (!e.over && n++ < 30) e = Bowling.play(e, Bowling.think(e, .8f)).state
        assertTrue(e.over && e.players == 1 && e.winner == 0)
        var c = Bowling.new(3, 4, false, false); assertTrue(c.challenge); n = 0; while (!c.over && n++ < 10) c = Bowling.play(c, Bowling.think(c, 1f)).state
        assertTrue(c.over); println("@ challenge: cleared ${c.cleared} of ${c.rack}")
    }

    @Test fun strengthCounts() {
        var wins = 0; val games = 8
        for (i in 0 until games) { var s = Bowling.new(5, 100 + i, false, false); var n = 0; while (!s.over && n++ < 60) s = Bowling.play(s, Bowling.think(s, if (s.turn == 0) .95f else .15f, Random(i * 99 + n))).state; if (s.winner == 0) wins++; println("@ ${s.score(0)} vs ${s.score(1)}") }
        assertTrue(wins >= 6, "strong won only $wins of $games")
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("alley_strike_bowling")!!
        fun json(s: BowlState) = GameSaveJson.encodeToString(DuoSave.serializer(BowlState.serializer()), DuoSave(if (s.two) null else s, if (s.two) s else null, s.two))
        SportScreen("bowl", g, false, level = 1).use { v -> v.wait(900); v.shot("start"); v.drag(.5f, .86f, .47f, .55f, 260) { v.shot("swipe") }; v.wait(700); v.shot("roll"); v.wait(1100); v.shot("pins"); v.wait(700); v.shot("crash"); v.wait(2500); v.shot("after"); v.wait(6000); v.shot("rival") }
        var mid = Bowling.new(4, 7, false, false); val rng = Random(2); repeat(11) { mid = Bowling.play(mid, Bowling.think(mid, .7f, rng)).state }
        SportScreen("bowl", g, true, level = 4, save = json(mid)).use { v -> v.wait(900); v.shot("mid") }
        SportScreen("bowl", g, false, level = 3).use { v -> v.wait(900); v.shot("spare") }
        SportScreen("bowl", g, false, 1280, 800, 1f, level = 2).use { it.wait(900); it.shot("desk") }
        SportScreen("bowl", g, true, 2340, 1080, 2.75f, level = 2).use { it.wait(900); it.shot("side") }
        SportScreen("bowl", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("bowl", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
