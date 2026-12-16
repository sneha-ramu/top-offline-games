package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class AndarBaharTest {
    private val a = AndarBahar

    @Test fun odds() {
        // The match comes somewhere in the 49 cards, and Andar, dealt first, is a little more likely.
        assertEquals(1.0, (1..49).sumOf { a.chanceAt(it) }, 1e-9)
        assertEquals(.51501, a.chance(a.ANDAR), 1e-4); assertEquals(1.0, a.chance(a.ANDAR) + a.chance(a.BAHAR), 1e-9)
        assertEquals(1.0, (2 until 8).sumOf { a.chance(it) }, 1e-9)
        for (spot in 0 until 8) { val r = a.returns(spot); println("# ${if (spot < 2) a.Names[spot] else a.RangeWords[spot - 2]}: ${"%.4f".format(r)}"); assertTrue(r in .92..0.99, "spot $spot returns $r") }
        // Payouts.
        assertEquals(190, a.back(a.ANDAR, 100, a.ANDAR, 7)); assertEquals(200, a.back(a.BAHAR, 100, a.BAHAR, 8)); assertEquals(0, a.back(a.ANDAR, 100, a.BAHAR, 8))
        assertEquals(35, a.back(2, 10, a.ANDAR, 3)); assertEquals(0, a.back(2, 10, a.ANDAR, 6)); assertEquals(360, a.back(7, 10, a.BAHAR, 40)); assertEquals(100, a.back(6, 10, a.BAHAR, 26))
    }

    @Test fun dealing() {
        var s = a.place(a.place(a.new(1, false, 2), a.ANDAR), 3); assertEquals(listOf(50, 0, 0, 50, 0, 0, 0, 0), s.bets)
        val before = s.chips; s = a.deal(s); assertTrue(s.dealt)
        val j = s.joker!!; assertEquals(j.rank, s.cards.last().rank); assertTrue(s.cards.dropLast(1).none { it.rank == j.rank })
        assertEquals(if (s.cards.size % 2 == 1) a.ANDAR else a.BAHAR, s.winner)
        assertEquals(s.cards.size + 1, (s.cards + j).toSet().size)
        assertEquals(before - 100 + (0 until 8).sumOf { a.back(it, s.last[it], s.winner, s.cards.size) }, s.chips)
        s = a.rebet(s); assertEquals(listOf(50, 0, 0, 50, 0, 0, 0, 0), s.bets); assertFalse(s.dealt)
        // Out of chips, the house lends.
        val broke = a.place(a.new(1, false, 3).copy(chips = 0), a.BAHAR); assertEquals(1, broke.loans); assertEquals(50, broke.bets[1])
        // Many rounds: the sides and the counts come as often as the sums say.
        var t = a.new(1, true, 5); val wins = IntArray(2); val ranges = IntArray(6); val n = 80000
        repeat(n) { t = a.deal(a.place(a.chip(t.copy(chips = 1000), 10), a.ANDAR)); wins[t.winner]++; ranges[a.Ranges.indexOfFirst { t.cards.size in it }]++ }
        assertEquals(a.chance(a.ANDAR), wins[0].toDouble() / n, .008)
        for (k in 0 until 6) assertEquals(a.chance(k + 2), ranges[k].toDouble() / n, .008, "range $k")
        assertEquals(t, GameSaveJson.decodeFromString(AndarBaharState.serializer(), GameSaveJson.encodeToString(AndarBaharState.serializer(), t)))
        // Levels are reached by simply backing a side, with loans if luck runs badly.
        for (lv in listOf(1, 10, 40)) { var g = a.new(lv, false, lv * 7L); var k = 0; while (!a.reached(g) && k < 40000) { g = a.deal(a.place(a.chip(g, 50), k % 2)); k++ }; assertTrue(a.reached(g), "level $lv"); println("# level $lv: $k rounds, ${g.loans} loans") }
    }

    private val game = GameCatalog500.byId("royal_baccarat")!!.copy(id = "andar_bahar", title = "Andar Bahar", subtitle = "Find the match of the middle card")
    private fun json(s: AndarBaharState) = GameSaveJson.encodeToString(AndarBaharState.serializer(), s)
    private fun dealt(winner: Int, least: Int = 1, most: Int = 49, road: Int = 14): AndarBaharState {
        for (seed in 1L..4000L) { var s = a.new(1, false, seed).copy(road = List(road) { ((it * 7 + seed) % 2).toInt() }, counts = List(road) { (it * 5 + 3) % 30 + 1 })
            s = a.deal(a.place(a.place(a.chip(s, 50), winner), 5)); if (s.winner == winner && s.cards.size in least..most) return s }
        error("none")
    }

    @Test fun pictures() {
        GameScreen("ab", game, false).use { it.wait(900); it.shot("start") }
        GameScreen("ab", game, false, save = json(dealt(0, 9, 15))).use { it.wait(1500); it.shot("andar") }
        GameScreen("ab", game, true, save = json(dealt(1, 20, 30))).use { it.wait(1500); it.shot("bahar") }
        GameScreen("ab", game, false, save = json(dealt(1, 36, 49))).use { it.wait(1500); it.shot("long") }
        val ready = a.place(a.place(a.chip(a.new(1, false, 4), 100), a.BAHAR), 4)
        GameScreen("ab", game, false, save = json(ready)).use { it.tap(.8f, .865f); it.wait(1400); it.shot("dealing"); it.wait(9000); it.shot("done") }
        GameScreen("ab", game, false, 1280, 800, 1f, endless = true, save = json(dealt(0, 5, 12).copy(endless = true))).use { it.wait(1500); it.shot("desk") }
        GameScreen("ab", game, true, 2340, 1080, 2.75f, save = json(dealt(1, 10, 20))).use { it.wait(1500); it.shot("side") }
        GameScreen("ab", game, false, 720, 1280, 2.1f, save = json(dealt(0, 12, 22))).use { it.wait(1500); it.shot("small") }
        GameScreen("ab", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
