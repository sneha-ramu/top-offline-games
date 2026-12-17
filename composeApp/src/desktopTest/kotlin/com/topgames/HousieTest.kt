package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class HousieTest {
    @Test fun tickets() {
        val r = CardRandom(42)
        repeat(2000) { val t = Housie.ticket(r); assertTrue(Housie.valid(t), t.toString()) }
        assertFalse(Housie.valid(List(27) { 0 }))
    }

    @Test fun rules() {
        var s = Housie.deal(Housie.new(1, luck = 7)); assertEquals(3, s.players); assertEquals(90, s.balls.toSet().size); assertEquals(List(3) { 480 }, s.chips)
        // Marks only on called numbers.
        val cell = s.tickets[0].indexOfFirst { it > 0 }; assertNull(Housie.daub(s, 0, cell))
        // A bogey costs the ticket price.
        val b = Housie.claim(s, 0); assertEquals(460, b.chips[0]); assertEquals(1, b.bogeys[0])
        // Call every number on your ticket's top row: the line and early five are yours.
        val top = (0 until 9).map { s.tickets[0][it] }.filter { it > 0 }
        s = s.copy(balls = top + (s.balls - top.toSet())); repeat(5) { s = Housie.call(s) }
        for (i in 0 until 9) if (s.tickets[0][i] > 0) s = Housie.daub(s, 0, i)!!
        assertEquals(listOf(HousiePrize.EARLY_FIVE, HousiePrize.TOP_LINE), Housie.claimable(s, 0))
        val c = Housie.claim(s, 0); assertEquals(0, c.won[0]); assertEquals(0, c.won[1]); assertEquals(480 + Housie.prize(s, HousiePrize.EARLY_FIVE) + Housie.prize(s, HousiePrize.TOP_LINE), c.chips[0])
        assertEquals(Housie.pool(s), HousiePrize.entries.sumOf { Housie.prize(s, it) })
        // Computer tickets are marked as numbers come.
        assertTrue(c.marks[1].all { c.tickets[1][it] in Housie.calledSet(c) })
    }

    /** Whole games where everyone claims at once: every prize is paid, and the chips only move between players. */
    @Test fun games() {
        var yours = 0
        for (seed in 1L..300L) {
            var s = Housie.deal(Housie.new(3, luck = seed).copy(auto = true)); val before = s.chips.sum() + Housie.pool(s)
            while (s.step == HousieStep.CALLING) { s = Housie.call(s); for (p in 0 until s.players) if (Housie.claimable(s, p).isNotEmpty()) s = Housie.claim(s, p); if (s.called >= 90) s = Housie.finish(s) }
            assertTrue(s.won.all { it >= 0 }, "seed $seed"); assertEquals(before, s.chips.sum()); if (Housie.youWon(s.copy(level = 1))) yours++
        }
        println("# housie, all equally quick against 3: you win a prize in $yours of 300")
    }

    private val g = GameCatalog500.byId("crazy_eights_parlor")!!.copy(id = "housie_tambola", title = "Housie", subtitle = "Ninety balls, tickets and a full house")
    private fun json(s: HousieState) = GameSaveJson.encodeToString(HousieState.serializer(), s)
    private fun later(level: Int, seed: Long, calls: Int, players: Int = 0, people: Int = 1): HousieState {
        var s = Housie.new(level, luck = seed); if (players > 0) s = Housie.seat(s, players, people); s = Housie.deal(s.copy(auto = true))
        repeat(calls) { s = Housie.call(s); for (p in 0 until s.players) if (p > 0 && Housie.claimable(s, p).isNotEmpty()) s = Housie.claim(s, p) }
        return s.copy(auto = false)
    }

    @Test fun save() { val s = later(3, 4, 30); assertEquals(s, GameSaveJson.decodeFromString(HousieState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("housie", g, false).use { s -> s.wait(900); s.shot("setup"); Duel2pScreen(s).tapText("Buy tickets"); s.wait(1700); s.shot("first"); s.wait(4000); s.shot("calling") }
        GameScreen("housie", g, false, level = 3, save = json(later(3, 5, 28))).use { s -> s.wait(500); Duel2pScreen(s).tapText("Go on"); s.wait(1200); s.shot("mid"); Duel2pScreen(s).tapText("Hint"); s.wait(400); s.shot("hint") }
        GameScreen("housie", g, true, level = 5, save = json(later(5, 7, 50))).use { s -> s.wait(700); s.shot("dark") }
        GameScreen("housie", g, false, keep = false).use { s -> val d = Duel2pScreen(s); d.friends(json(later(3, 9, 25, 5, 3))); s.wait(700); s.shot("friends3") }
        GameScreen("housie", g, false, 1280, 800, 1f, level = 3, save = json(later(3, 6, 30))).use { it.wait(700); it.shot("desk") }
        GameScreen("housie", g, true, 2340, 1080, 2.75f, level = 3, save = json(later(3, 8, 30))).use { it.wait(700); it.shot("side") }
        GameScreen("housie", g, false, 720, 1280, 2.1f, level = 3, save = json(later(3, 10, 30))).use { it.wait(700); it.shot("small") }
        GameScreen("housie", g, false, guide = true).use { s -> s.wait(2400); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2800); s.shot("guide$i") } }
    }
}
