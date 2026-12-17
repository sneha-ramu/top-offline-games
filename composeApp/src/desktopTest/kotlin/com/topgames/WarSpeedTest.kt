package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class WarSpeedTest {
    private fun l(s: String) = Cards.list(s)
    private fun total(s: WarState) = s.piles.sumOf { it.size } + s.pots.sumOf { it.size }

    @Test fun rules() {
        val s = War.deal(War.new(1, luck = 3)); assertEquals(26, s.piles[0].size); assertEquals(26, s.piles[1].size); assertEquals(52, (s.piles.flatten()).toSet().size); assertEquals(War.limit(1), s.limit)
        // The higher card takes both; aces are high.
        val t = s.copy(piles = listOf(l("AS 2H 3H"), l("KD 4C 5C")))
        val a = War.playBoth(t); assertEquals(WarPhase.SHOWN, a.phase); assertEquals(0, a.taker); assertEquals(1, a.flips)
        val b = War.collect(a); assertEquals(4, b.piles[0].size); assertEquals(2, b.piles[1].size); assertEquals(l("2H 3H"), b.piles[0].take(2)); assertEquals(setOf(Cards.of("AS"), Cards.of("KD")), b.piles[0].drop(2).toSet())
        // Each player may play on their own; nothing happens until both have.
        val one = War.play(t, 1); assertEquals(WarPhase.FLIP, one.phase); assertSame(one, War.play(one, 1)); assertEquals(WarPhase.SHOWN, War.play(one, 0).phase)
        // Equal cards: war, three down and one up.
        val w = War.playBoth(t.copy(piles = listOf(l("7S 2C 3C 4C QH 9S"), l("7D 5D 6D 8D 3S 9C"))))
        assertEquals(WarPhase.WAR, w.phase); assertEquals(1, w.wars)
        val w2 = War.playBoth(w); assertEquals(WarPhase.SHOWN, w2.phase); assertEquals(0, w2.taker); assertEquals(5, w2.pots[0].size); assertEquals(listOf(4), w2.down[0]); assertEquals(Cards.of("QH"), War.shown(w2, 0))
        val w3 = War.collect(w2); assertEquals(11, w3.piles[0].size); assertEquals(1, w3.piles[1].size); assertEquals(listOf(1, 0), w3.warsWon)
        // Short of cards in a war: the last card is played face up.
        val short = War.playBoth(War.playBoth(t.copy(piles = listOf(l("7S 2C 3C 4C QH"), l("7D 5D")))))
        assertEquals(WarPhase.SHOWN, short.phase); assertEquals(2, short.pots[1].size); assertEquals(Cards.of("5D"), War.shown(short, 1)); assertEquals(0, short.taker)
        val end = War.collect(short); assertEquals(WarPhase.OVER, end.phase); assertEquals(0, end.winner); assertEquals(1, end.matches[0])
        // No card left after a tie: the other player wins.
        val out = War.playBoth(t.copy(piles = listOf(l("7S 4C"), l("7D")))); assertEquals(WarPhase.SHOWN, out.phase); assertEquals(0, out.taker)
        // When the flips run out, the larger pile wins.
        val last = War.collect(War.playBoth(s.copy(flips = s.limit - 1, piles = listOf(l("AS 2H 3H 4H"), l("KD 4C"))))); assertEquals(WarPhase.OVER, last.phase); assertEquals(0, last.winner)
    }

    @Test fun battlesEnd() {
        var won = 0; var flips = 0
        for (seed in 1L..300L) {
            var s = War.deal(War.new(1 + (seed % 5).toInt(), luck = seed)); var k = 0
            while (s.phase != WarPhase.OVER) { s = if (s.phase == WarPhase.SHOWN) War.collect(s) else War.playBoth(s); assertEquals(52, total(s)); assertTrue(++k < 5000) }
            if (War.youWon(s)) won++; flips += s.flips
        }
        println("# levels: you win $won of 300 battles, ${flips / 300} flips each"); assertTrue(won in 110..190)
        // Endless plays to the last card.
        val lengths = (1L..60L).map { seed -> var s = War.deal(War.new(1, true, luck = seed)); var k = 0
            while (s.phase != WarPhase.OVER) { s = if (s.phase == WarPhase.SHOWN) War.collect(s) else War.playBoth(s); assertTrue(++k < 40_000, "seed $seed") }
            assertTrue(s.piles.any { it.size == 52 }); s.flips }
        println("# endless: median ${lengths.sorted()[30]} flips to take every card")
    }

    private val g = GameCatalog500.byId("crazy_eights_parlor")!!.copy(id = "war_speed_flip", title = "War", subtitle = "Flip, clash and win every card")
    private fun json(s: WarState) = GameSaveJson.encodeToString(WarState.serializer(), s)
    private fun later(seed: Long, endless: Boolean = false, two: Boolean = false, test: (WarState) -> Boolean): WarState {
        for (q in 0..2000) { var s = War.deal(War.new(3, endless, two, luck = seed + q)); var k = 0; while (s.phase != WarPhase.OVER && k++ < 3000) { if (test(s)) return s; s = if (s.phase == WarPhase.SHOWN) War.collect(s) else War.playBoth(s) } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.wars > 0 }; assertEquals(s, GameSaveJson.decodeFromString(WarState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("war", g, false).use { s -> s.wait(900); s.shot("setup"); Duel2pScreen(s).tapText("Deal"); s.wait(400); s.shot("deal"); s.wait(2400); s.shot("start"); s.tap(.5f, .6f); s.wait(500); s.shot("flip"); s.wait(1400); s.shot("taken") }
        GameScreen("war", g, false, level = 3, save = json(later(5) { it.phase == WarPhase.WAR && it.flips > 6 })).use { s -> s.wait(900); s.shot("war"); s.tap(.5f, .6f); s.wait(1300); s.shot("warcards") }
        GameScreen("war", g, true, level = 3, save = json(later(7) { it.phase == WarPhase.SHOWN && it.pots[0].size >= 5 && it.taker == 0 })).use { s -> s.wait(500); s.shot("warwon"); s.wait(1800); s.shot("warwon2") }
        GameScreen("war", g, false, endless = true, save = json(later(9, true) { it.phase == WarPhase.SHOWN && it.piles[1].isEmpty() && it.taker == 0 })).use { s -> s.wait(4200); s.shot("over") }
        GameScreen("war", g, false, level = 3, save = json(later(11) { it.flips > 12 && it.phase == WarPhase.FLIP })).use { s -> s.wait(700); Duel2pScreen(s).tapText("Quick flip"); s.wait(2500); s.shot("quick") }
        GameScreen("war", g, false, keep = false).use { s -> val d = Duel2pScreen(s); d.friends(json(later(13, two = true) { it.flips > 5 && it.phase == WarPhase.FLIP })); s.wait(600); s.shot("two"); s.tap(.5f, .3f); s.wait(500); s.shot("two_one"); s.tap(.5f, .7f); s.wait(700); s.shot("two_both") }
        GameScreen("war", g, false, 1280, 800, 1f, endless = true, save = json(later(6, true) { it.phase == WarPhase.SHOWN && it.wars > 0 })).use { it.wait(600); it.shot("desk") }
        GameScreen("war", g, true, 2340, 1080, 2.75f, level = 3, save = json(later(8) { it.phase == WarPhase.SHOWN && it.flips > 8 })).use { it.wait(600); it.shot("side") }
        GameScreen("war", g, false, 720, 1280, 2.1f, level = 3, save = json(later(10) { it.phase == WarPhase.WAR })).use { it.wait(900); it.shot("small") }
        GameScreen("war", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2600); s.shot("guide$i") } }
    }
}

