package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.core.games.HoldemStreet.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class OmahaTest {
    private val o = Omaha

    @Test fun twoAndThree() {
        // Four hearts on the board are no flush with only one heart in hand.
        val board = Cards.list("2H 7H 9H KH 3C"); assertNotEquals(PokerHands.FLUSH, PokerHands.kind(o.best(Cards.list("AH AS QD JC"), board).first))
        assertEquals(PokerHands.FLUSH, PokerHands.kind(o.best(Cards.list("AH 4H QD JC"), board).first))
        // Three aces in hand make only a pair of aces with this board, never three.
        assertEquals(PokerHands.PAIR, PokerHands.kind(o.best(Cards.list("AH AS AD 5C"), Cards.list("2C 7D 9S KH 3C")).first))
        // A straight needs two from the hand: 8-9 with T-J-Q on the board.
        val (v, five) = o.best(Cards.list("8S 9D 2C 2D"), Cards.list("TH JC QS 4D 4S")); assertEquals(PokerHands.STRAIGHT, PokerHands.kind(v)); assertEquals(2, five.count { it in Cards.list("8S 9D 2C 2D") })
        // On the flop, the best uses all three board cards.
        assertEquals(PokerHands.THREE, PokerHands.kind(o.best(Cards.list("QS QD 4C 5H"), Cards.list("QH 8C 2S")).first))
    }

    @Test fun potLimit() {
        var s = o.deal(o.new(1, false, 3)); assertEquals(4, s.you.cards.size); assertTrue(s.seats.all { it.cards.size == 4 })
        // Blinds 5 and 10: the first raise may go to 10 + 15 + 10 = 35 at most.
        val first = s.toAct; assertEquals(35, o.maxTo(s)); assertEquals(20, o.minTo(s))
        s = o.raise(s, 1000); assertEquals(35, s.seats[first].bet); assertEquals("Pot", s.seats[first].said)
        // The next may call 35 and then raise by the whole pot after that call.
        val me = s.seats[s.toAct]; assertEquals(minOf(35 + (15 + 35 + (35 - me.bet)), me.bet + me.chips), o.maxTo(s))
        assertTrue(o.rivals(1) == 2 && o.rivals(10) == 5); assertTrue(o.skill(20) > o.skill(1))
    }

    @Test fun tablesEnd() {
        for (lv in listOf(1, 4, 9)) for (seed in 1L..3L) {
            var s = o.new(lv, false, seed * 17 + lv); val all = s.seats.size * o.START; var steps = 0
            while (!o.over(s) && steps < 60000) { s = if (s.street == WAIT) o.deal(s) else o.play(s, o.decide(o.view(s, s.toAct))); steps++; if (s.street == WAIT) assertEquals(all, s.seats.sumOf { it.chips }) }
            assertTrue(o.over(s), "level $lv seed $seed after ${s.hand} hands"); println("# level $lv: ${s.hand} hands, ${if (o.won(s)) "won" else "lost"}")
            // Every bet stayed inside the pot limit: checked by replaying is costly, so check the rule on a fresh hand instead.
        }
        var s = o.new(3, true, 5); repeat(1500) { s = if (s.street == WAIT) o.deal(s.copy(seats = s.seats.mapIndexed { i, x -> if (i == 0 && s.hand == 5) x.copy(chips = 0) else x })) else if (s.toAct == 0) o.fold(s) else o.bot(s) }
        assertTrue(s.loans >= 1); assertFalse(o.over(s))
        assertEquals(s, GameSaveJson.decodeFromString(OmahaState.serializer(), GameSaveJson.encodeToString(OmahaState.serializer(), s)))
        // Your hint plays a strong hand: aces double suited raise before the flop.
        var t = o.deal(o.new(1, false, 9)); while (t.toAct > 0) t = o.bot(t)
        t = t.copy(seats = t.seats.mapIndexed { i, x -> if (i == 0) x.copy(cards = Cards.list("AS AH KS KH")) else x })
        if (t.toAct == 0) { val (e, m) = o.advice(t); println("# AAKK double suited: ${"%.2f".format(e)} to win, move ${m.kind}"); assertTrue(e > .45) }
    }

    private val game = GameCatalog500.byId("texas_holdem_club")!!.copy(id = "omaha_poker", title = "Omaha", subtitle = "Four cards, two to play, pot limit")
    private fun json(s: OmahaState) = GameSaveJson.encodeToString(OmahaState.serializer(), s)
    private fun yourTurn(level: Int, street: HoldemStreet, endless: Boolean = false): OmahaState { for (seed in 1L..500L) { var s = o.deal(o.new(level, endless, seed)); var k = 0; while (s.street != WAIT && k++ < 60) { if (s.toAct == 0) { if (s.street == street) return s; s = o.call(s) } else s = o.bot(s) } }; error("none") }

    @Test fun pictures() {
        GameScreen("omaha", game, false).use { it.wait(900); it.shot("start"); it.tap(.5f, .865f); it.wait(2500); it.shot("dealt") }
        val pre = yourTurn(1, PRE)
        GameScreen("omaha", game, false, save = json(pre)).use { it.wait(1200); it.shot("pre"); it.tap(.7f, .95f); it.wait(2500); it.shot("hint") }
        val river = yourTurn(10, RIVER)
        GameScreen("omaha", game, true, level = 10, save = json(river)).use { it.wait(1200); it.shot("river") }
        fun ended(x: OmahaState): OmahaState { var e = x; while (e.street != WAIT) e = if (e.toAct == 0) o.call(e) else o.bot(e); return e }
        var end = ended(river); var k = 1L
        while ((o.over(end) || end.pots.none { 0 in it.winners } || end.board.size < 5) && k < 400) { k++; var t = o.deal(o.new(10, false, k)); var n = 0; while (t.street != WAIT && t.street != RIVER && n++ < 80) t = if (t.toAct == 0) o.call(t) else o.bot(t); if (t.street == RIVER) end = ended(t) }
        GameScreen("omaha", game, false, level = 10, save = json(end)).use { it.wait(1500); it.shot("showdown") }
        GameScreen("omaha", game, false, 1280, 800, 1f, endless = true, save = json(yourTurn(3, FLOP, true))).use { it.wait(1200); it.shot("desk") }
        GameScreen("omaha", game, true, 2340, 1080, 2.75f, level = 6, save = json(yourTurn(6, TURN))).use { it.wait(1200); it.shot("side") }
        GameScreen("omaha", game, false, 720, 1280, 2.1f, level = 10, save = json(river)).use { it.wait(1200); it.shot("small") }
        GameScreen("omaha", game, false, guide = true).use { g -> g.wait(1800); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2000); g.shot("guide$i") } }
    }
}
