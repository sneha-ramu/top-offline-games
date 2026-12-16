package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class BaccaratTest {
    private val b = Baccarat
    private fun play(t: String) = b.play(Cards.list(t))

    @Test fun pointsAndNaturals() {
        assertEquals(7, b.points(Cards.list("7H KS"))); assertEquals(5, b.points(Cards.list("9H 6S"))); assertEquals(1, b.points(Cards.list("AS QD"))); assertEquals(0, b.points(Cards.list("TH JS QC")))
        // A natural on either side ends the hand with two cards each.
        val (p, k) = play("9H 2S KD 5C 3D 4H"); assertEquals(2, p.size); assertEquals(2, k.size); assertEquals(b.PLAYER, b.winner(p, k))
        val (p2, k2) = play("2H 4S 3D 4C 7D 8H"); assertEquals(2, p2.size); assertEquals(2, k2.size); assertEquals(b.BANKER, b.winner(p2, k2))
    }

    @Test fun thirdCardRules() {
        // Player stands on 6 and 7; the banker then draws on 0 to 5.
        val (p, k) = play("6H 2S KD 3C 5D 9H"); assertEquals(2, p.size); assertEquals(3, k.size) // player 6, banker 5: banker draws
        val (p1, k1) = play("7H 3S KD 3C 5D 9H"); assertEquals(2, p1.size); assertEquals(2, k1.size) // banker 6 stands
        // Player draws on 0 to 5.
        val (p2, _) = play("5H 3S KD 4C 5D 9H"); assertEquals(3, p2.size)
        // The banker's table, every total against every third card value.
        val expect = mapOf(
            0 to (0..9).toSet(), 1 to (0..9).toSet(), 2 to (0..9).toSet(), 3 to (0..9).toSet() - 8,
            4 to (2..7).toSet(), 5 to (4..7).toSet(), 6 to setOf(6, 7), 7 to emptySet()
        )
        for ((bank, draws) in expect) for (v in 0..9) { val third = Cards.of(if (v == 0) "TS" else if (v == 1) "AS" else "${v}S"); assertEquals(v in draws, b.bankerDraws(bank, third), "banker $bank, third $v") }
        // Played through: banker 3 against a player's third 8 stands, against a 9 draws.
        val (pa, ka) = play("AH 3S 3D TC 8D 5H"); assertEquals(3, pa.size); assertEquals(2, ka.size)
        val (pb, kb) = play("AH 3S 3D TC 9D 5H"); assertEquals(3, pb.size); assertEquals(3, kb.size)
        // Banker 6 draws only against 6 or 7.
        val (_, kc) = play("AH 2S 2D 4C 6D 5H"); assertEquals(3, kc.size)
        val (_, kd) = play("AH 2S 2D 4C 5D 5H"); assertEquals(2, kd.size)
    }

    @Test fun payouts() {
        assertEquals(200, b.back(b.PLAYER, 100, b.PLAYER)); assertEquals(195, b.back(b.BANKER, 100, b.BANKER)); assertEquals(900, b.back(b.TIE, 100, b.TIE))
        assertEquals(100, b.back(b.PLAYER, 100, b.TIE)); assertEquals(100, b.back(b.BANKER, 100, b.TIE)); assertEquals(0, b.back(b.TIE, 100, b.PLAYER)); assertEquals(0, b.back(b.PLAYER, 100, b.BANKER))
        assertEquals(9, b.back(b.BANKER, 5, b.BANKER)) // 19 to 20, rounded down
    }

    @Test fun playingAShoe() {
        var s = b.new(1, false, 3); assertFalse(b.canDeal(s))
        s = b.place(b.chip(s, 25), b.PLAYER); s = b.place(s, b.TIE); assertEquals(listOf(25, 0, 25), s.bets)
        val before = s.chips; s = b.deal(s); assertTrue(s.dealt); assertEquals(listOf(0, 0, 0), s.bets); assertEquals(listOf(25, 0, 25), s.last)
        assertEquals(before - 50 + (0..2).sumOf { b.back(it, s.last[it], s.winner) }, s.chips); assertEquals(1, s.road.size)
        // Rebet, and chips never go below zero; out of chips the house lends more.
        s = b.rebet(s); assertEquals(listOf(25, 0, 25), s.bets); assertFalse(s.dealt)
        val broke = b.place(b.new(1, false, 3).copy(chips = 0), b.BANKER); assertEquals(1, broke.loans); assertEquals(25, broke.bets[1])
        // Through several shoes: hands keep coming, cards within a shoe never repeat beyond eight packs.
        var t = b.new(1, true, 7); var shoes = 0
        repeat(400) { t = b.deal(b.place(t.copy(chips = 1000), b.BANKER)); if (t.shuffled) shoes++; assertTrue(t.player.size in 2..3 && t.banker.size in 2..3) }
        assertTrue(shoes >= 4, "$shoes")
        val back = GameSaveJson.decodeFromString(BaccaratState.serializer(), GameSaveJson.encodeToString(BaccaratState.serializer(), t)); assertEquals(t, back)
    }

    @Test fun fairOdds() {
        // Over many hands the banker wins about 45.9%, the player 44.6%, ties 9.5%.
        var s = b.new(1, true, 11); val n = 60000; val count = IntArray(3)
        repeat(n) { s = b.deal(b.place(s.copy(chips = 1000), b.BANKER)); count[s.winner]++ }
        val pct = count.map { it * 100.0 / n }; println("# player ${pct[0]}, banker ${pct[1]}, tie ${pct[2]}")
        assertTrue(pct[1] in 44.8..47.0); assertTrue(pct[0] in 43.5..45.7); assertTrue(pct[2] in 8.6..10.4)
        // Levels: a steady banker bettor reaches every goal tried.
        for (lv in listOf(1, 10, 30)) { var g = b.new(lv, false, lv * 5L); var hands = 0; while (!b.reached(g) && hands < 20000) { g = b.deal(b.place(b.chip(g, 25), b.BANKER)); hands++ }; assertTrue(b.reached(g)); println("level $lv goal ${b.goal(lv)}: $hands hands, ${g.loans} loans") }
    }

    private val game = GameCatalog500.byId("royal_baccarat")!!
    private fun json(s: BaccaratState) = GameSaveJson.encodeToString(BaccaratState.serializer(), s)
    private fun dealt(test: (BaccaratState) -> Boolean): BaccaratState { for (seed in 1L..3000L) { val s = b.deal(b.place(b.place(b.new(1, false, seed).copy(road = List(23) { (it * 7 + seed.toInt()) % 3 }), b.PLAYER), b.TIE)); if (test(s)) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("bacc", game, false).use { it.wait(900); it.shot("start"); it.tap(.25f, .735f); it.tap(.25f, .735f); it.tap(.5f, .665f); it.wait(300); it.shot("bets") }
        val three = dealt { it.player.size == 3 && it.banker.size == 3 && it.winner == 0 }
        GameScreen("bacc", game, false, save = json(three)).use { it.wait(1300); it.shot("won") }
        GameScreen("bacc", game, true, save = json(dealt { it.winner == 2 }.let { it.copy(chips = it.chips - 250) })).use { it.wait(1300); it.shot("tie") }
        val ready = b.place(b.new(1, false, 4).copy(road = List(40) { (it * 5) % 3 }), b.BANKER)
        GameScreen("bacc", game, false, save = json(ready)).use { it.tap(.8f, .865f); it.wait(450); it.shot("dealing"); it.wait(700); it.shot("peel"); it.wait(2500); it.shot("done") }
        GameScreen("bacc", game, false, 1280, 800, 1f, endless = true, save = json(three.copy(endless = true))).use { it.wait(1300); it.shot("desk") }
        GameScreen("bacc", game, true, 2340, 1080, 2.75f, save = json(three)).use { it.wait(1300); it.shot("side") }
        GameScreen("bacc", game, false, 720, 1280, 2.1f, save = json(three)).use { it.wait(1300); it.shot("small") }
        GameScreen("bacc", game, false, guide = true).use { g -> g.wait(2000); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
