package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class CaribStudTest {
    private val c = CaribStud

    @Test fun rules() {
        assertTrue(c.qualifies(Cards.list("AS KD 7C 4H 2S"))); assertFalse(c.qualifies(Cards.list("AS QD JC 9H 2S"))); assertTrue(c.qualifies(Cards.list("2S 2D 7C 4H 9S")))
        // A hand: ante, then a raise of twice the ante.
        var s = c.place(c.new(1, false, 4)); assertEquals(25, s.ante); s = c.deal(s); assertEquals(CaribStudPhase.DECIDE, s.phase); assertEquals(475, s.chips)
        val f = c.fold(s); assertEquals(475, f.chips); assertEquals(25, f.staked); assertEquals(0, f.won)
        val r = c.raise(s); assertEquals(75, r.staked); assertEquals(425 + r.won, r.chips)
        val mine = PokerHands.value(r.you); val theirs = PokerHands.value(r.dealer)
        val want = when { !c.qualifies(r.dealer) -> 100; mine > theirs -> 50 + 50 * (1 + c.Pays[PokerHands.kind(mine)]); mine == theirs -> 75; else -> 0 }
        assertEquals(want, r.won)
        // Three times the ante must be in hand.
        assertEquals(5, c.place(c.new(1, false, 4).copy(chips = 40)).ante); assertEquals(1, c.place(c.new(1, false, 4).copy(chips = 3)).loans)
        assertEquals(r, GameSaveJson.decodeFromString(CaribStudState.serializer(), GameSaveJson.encodeToString(CaribStudState.serializer(), r)))
    }

    @Test fun returns() {
        // Raising with a pair or better: the house keeps about five in a hundred of each ante.
        var s = c.new(1, true, 7); var net = 0L; val n = 200000; var raised = 0
        repeat(n) { s = c.deal(c.open(s).copy(chips = 10_000, ante = 10)); assertEquals(CaribStudPhase.DECIDE, s.phase); s = if (c.simple(s.you, s.dealer[0])) { raised++; c.raise(s) } else c.fold(s); net += s.won - s.staked }
        val per = net.toDouble() / n / 10; println("# simple rule: ${"%.4f".format(per)} per ante, raised ${raised * 100 / n} in 100"); assertEquals(-.055, per, .02)
        // The exact advice agrees with obvious cases.
        assertTrue(c.advice(Cards.list("AS AD 7C 4H 2S"), Cards.of("9H")).raise); assertFalse(c.advice(Cards.list("9S 7D 5C 4H 2S"), Cards.of("KH")).raise)
        val a = c.advice(Cards.list("AS KD 7C 4H 2S"), Cards.of("7H")); println("# ace king pairing the open card: raise=${a.raise} beat=${a.beat} nogame=${a.noGame} ev=${"%.3f".format(a.perAnte)}")
        for (lv in listOf(1, 10, 40)) { var g = c.new(lv, false, lv * 3L); var k = 0
            while (!c.reached(g) && k < 40000) { g = c.place(c.chip(c.open(g), 25)); if (!c.canDeal(g)) g = c.place(c.chip(c.clear(g), 5)); g = c.deal(g); g = if (c.simple(g.you, g.dealer[0])) c.raise(g) else c.fold(g); k++ }
            assertTrue(c.reached(g), "level $lv"); println("# level $lv: $k hands, ${g.loans} loans") }
    }

    private val game = GameCatalog500.byId("royal_baccarat")!!.copy(id = "caribbean_stud", title = "Caribbean Stud", subtitle = "Five cards, raise or fold, big hands pay big")
    private fun json(s: CaribStudState) = GameSaveJson.encodeToString(CaribStudState.serializer(), s)
    private fun hand(test: (CaribStudState) -> Boolean, raise: Boolean? = true): CaribStudState {
        for (seed in 1L..20000L) { var s = c.deal(c.place(c.new(1, false, seed))); if (raise == true) s = c.raise(s) else if (raise == false) s = c.fold(s); if (test(s)) return s }
        error("none")
    }

    @Test fun pictures() {
        GameScreen("cs", game, false).use { it.wait(900); it.shot("start"); it.tap(.8f, .865f); it.wait(2000); it.shot("dealt") }
        GameScreen("cs", game, false, save = json(hand({ PokerHands.kind(PokerHands.value(it.you)) == PokerHands.PAIR }, null))).use { it.wait(1200); it.shot("decide"); it.tap(.625f, .95f); it.wait(4000); it.shot("hint") }
        GameScreen("cs", game, false, level = 10, save = json(hand({ it.result > 0 && it.qualifies && PokerHands.kind(PokerHands.value(it.you)) >= PokerHands.TWO_PAIR }).copy(level = 10))).use { it.wait(2200); it.shot("win") }
        GameScreen("cs", game, true, save = json(hand({ !it.qualifies }))).use { it.wait(1800); it.shot("nogame") }
        GameScreen("cs", game, false, 1280, 800, 1f, endless = true, save = json(hand({ it.result < 0 }).copy(endless = true))).use { it.wait(1500); it.shot("desk") }
        GameScreen("cs", game, true, 2340, 1080, 2.75f, save = json(hand({ it.result > 0 }))).use { it.wait(1500); it.shot("side") }
        GameScreen("cs", game, false, 720, 1280, 2.1f, save = json(hand({ true }, null))).use { it.wait(1500); it.shot("small") }
        GameScreen("cs", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
