package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class DragonTigerTest {
    private val d = DragonTiger

    @Test fun rules() {
        assertEquals(d.DRAGON, d.winner(Cards.of("KH"), Cards.of("QS"))); assertEquals(d.TIGER, d.winner(Cards.of("AH"), Cards.of("2S"))); assertEquals(d.TIE, d.winner(Cards.of("7H"), Cards.of("7C")))
        assertEquals(d.DRAGON, d.winner(Cards.of("2D"), Cards.of("AC"))) // aces are low
        assertEquals(200, d.back(d.DRAGON, 100, d.DRAGON)); assertEquals(0, d.back(d.TIGER, 100, d.DRAGON)); assertEquals(900, d.back(d.TIE, 100, d.TIE)); assertEquals(50, d.back(d.DRAGON, 100, d.TIE)); assertEquals(0, d.back(d.TIE, 100, d.TIGER))
    }

    @Test fun playing() {
        var s = d.place(d.place(d.new(1, false, 2), d.DRAGON), d.TIE); assertEquals(listOf(25, 0, 25), s.bets)
        val before = s.chips; s = d.deal(s); assertTrue(s.dealt); assertNotNull(s.dragon); assertEquals(before - 50 + (0..2).sumOf { d.back(it, s.last[it], s.winner) }, s.chips)
        assertEquals(d.winner(s.dragon!!, s.tiger!!), s.winner); s = d.rebet(s); assertEquals(listOf(25, 0, 25), s.bets)
        val broke = d.place(d.new(1, false, 3).copy(chips = 0), d.TIGER); assertEquals(1, broke.loans)
        var t = d.new(1, true, 5); var shoes = 0; val count = IntArray(3)
        repeat(60000) { t = d.deal(d.place(t.copy(chips = 1000), d.DRAGON)); if (t.shuffled) shoes++; count[t.winner]++ }
        assertTrue(shoes > 100); val tie = count[2] * 100.0 / 60000; println("# ties $tie percent"); assertTrue(tie in 6.8..8.2) // about 7.5 in a hundred
        assertEquals(t, GameSaveJson.decodeFromString(DragonTigerState.serializer(), GameSaveJson.encodeToString(DragonTigerState.serializer(), t)))
        for (lv in listOf(1, 10, 30)) { var g = d.new(lv, false, lv * 3L); var n = 0; while (!d.reached(g) && n < 20000) { g = d.deal(d.place(g, if (n % 2 == 0) d.DRAGON else d.TIGER)); n++ }; assertTrue(d.reached(g)); println("level $lv: $n rounds, ${g.loans} loans") }
    }

    private val game = GameCatalog500.byId("dragon_tiger_duel")!!
    private fun json(s: DragonTigerState) = GameSaveJson.encodeToString(DragonTigerState.serializer(), s)
    private fun dealt(w: Int): DragonTigerState { for (seed in 1L..3000L) { val s = d.deal(d.place(d.new(1, false, seed).copy(road = List(29) { (it * 7 + seed.toInt()) % 3 }), w)); if (s.winner == w) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("dt", game, false).use { it.wait(900); it.shot("start") }
        GameScreen("dt", game, false, save = json(dealt(0))).use { it.wait(1500); it.shot("dragon") }
        GameScreen("dt", game, true, save = json(dealt(1))).use { it.wait(1500); it.shot("tiger") }
        GameScreen("dt", game, false, save = json(dealt(2).let { it.copy(chips = it.chips - 250) })).use { it.wait(1500); it.shot("tie") }
        val ready = d.place(d.new(1, false, 4).copy(road = List(20) { (it * 5) % 3 }), d.TIGER)
        GameScreen("dt", game, false, save = json(ready)).use { it.tap(.8f, .865f); it.wait(500); it.shot("dealing"); it.wait(1800); it.shot("done") }
        GameScreen("dt", game, false, 1280, 800, 1f, endless = true, save = json(dealt(0).copy(endless = true))).use { it.wait(1500); it.shot("desk") }
        GameScreen("dt", game, true, 2340, 1080, 2.75f, save = json(dealt(1))).use { it.wait(1500); it.shot("side") }
        GameScreen("dt", game, false, 720, 1280, 2.1f, save = json(dealt(0))).use { it.wait(1500); it.shot("small") }
        GameScreen("dt", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
