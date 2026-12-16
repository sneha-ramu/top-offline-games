package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class Club21Test {
    private fun hand(t: String) = Cards.list(t)
    private fun at(mine: String, house: String, bet: Int = 100, chips: Int = 400) = Club21State(1, seed = 5, next = 10, chips = chips, phase = Club21Phase.PLAY, hands = listOf(Club21Hand(hand(mine), bet)), dealer = hand(house), lastBet = bet)
    private fun finish(s: Club21State): Club21State { var t = s; while (Club21.mustDraw(t)) t = Club21.draw(t); return Club21.settle(t) }

    @Test fun rules() {
        assertEquals(21 to true, Club21.total(hand("AS KD"))); assertEquals(12 to true, Club21.total(hand("AS AD"))); assertEquals(16 to false, Club21.total(hand("AS 5D KC"))); assertEquals(24 to false, Club21.total(hand("KS 7D 7C")))
        // Blackjack pays three to two, an ordinary 21 pays one to one, equal hands give the stake back.
        assertEquals(250, finish(at("AS KD", "9S 8S").copy(phase = Club21Phase.HOUSE)).hands[0].back); assertEquals(100, finish(at("AS KD", "AH KH").copy(phase = Club21Phase.HOUSE)).hands[0].back); assertEquals(200, finish(at("KS 7D 4C", "9S 8S").copy(phase = Club21Phase.HOUSE)).hands[0].back)
        assertEquals(100, finish(at("KS 7D", "9S 8S").copy(phase = Club21Phase.HOUSE)).hands[0].back); assertEquals(0, finish(at("KS 6D", "9S 8S").copy(phase = Club21Phase.HOUSE)).hands[0].back); assertEquals(0, finish(at("KS 7D 4C", "AH KH").copy(phase = Club21Phase.HOUSE)).hands[0].back, "21 loses to blackjack")
        // The dealer draws under 17 and stands on every 17, soft ones too.
        assertTrue(Club21.mustDraw(at("KS 9D", "9S 7S").copy(phase = Club21Phase.HOUSE))); assertFalse(Club21.mustDraw(at("KS 9D", "AS 6S").copy(phase = Club21Phase.HOUSE))); assertFalse(Club21.mustDraw(at("KS 9D 8C", "9S 4S").copy(phase = Club21Phase.HOUSE)), "no need when the player is over")
        val d = Club21.double(at("6S 5D", "6S 9S")); assertEquals(200, d.hands[0].bet); assertEquals(300, d.chips); assertEquals(3, d.hands[0].cards.size); assertEquals(Club21Phase.HOUSE, d.phase); assertFalse(Club21.canDouble(at("6S 5D", "6S 9S", chips = 50)))
        val p = Club21.split(at("8S 8D", "6S 9S")); assertEquals(2, p.hands.size); assertEquals(300, p.chips); assertTrue(p.hands.all { it.bet == 100 && it.cards.size == 2 && it.split }); val ace = Club21.split(at("AS AD", "6S 9S")); assertEquals(Club21Phase.HOUSE, ace.phase, "split aces get one card each"); assertFalse(Club21.natural(ace.hands[0])); assertFalse(Club21.canSplit(at("8S 9D", "6S 9S")))
        val i = at("KS 9D", "AS KS").copy(phase = Club21Phase.INSURE); val yes = finish(Club21.insure(i, true)); assertEquals(0, Club21.net(yes), "insurance makes up for the lost stake"); assertEquals(500, yes.chips); assertEquals(-100, Club21.net(finish(Club21.insure(i, false))))
        val broke = at("KS 6D", "9S 8S", chips = 0).copy(phase = Club21Phase.HOUSE); val again = Club21.again(finish(broke)); assertEquals(500, again.chips); assertEquals(1, again.loans); assertEquals(Club21Phase.BET, again.phase); assertTrue(again.bet in 5..500); assertEquals(again.bet, again.chipsDown.sum())
        assertEquals(listOf(500, 100, 25, 5, 5), Club21.stack(635)); assertTrue((1..200).all { Club21.goal(it + 1) >= Club21.goal(it) && Club21.goal(it) > Club21.START })
        val s = Club21.deal(Club21.put(Club21.put(Club21.new(1, seed = 9), 100), 25)); assertEquals(375, s.chips); assertEquals(s, GameSaveJson.decodeFromString(Club21State.serializer(), GameSaveJson.encodeToString(Club21State.serializer(), s)))
    }

    /** The whole shoe is fair: a player who follows the hints comes out about level, as in a real casino. */
    @Test fun fairShoe() {
        var won = 0L; var put = 0L; var naturals = 0; var rounds = 0; var dealerBust = 0; var s = Club21.new(1, true, 77)
        repeat(400_000) {
            s = s.copy(chips = 100_000, bet = 10, chipsDown = listOf(5, 5), phase = Club21Phase.BET, hands = emptyList(), dealer = emptyList(), history = emptyList()); s = Club21.deal(s); if (s.phase == Club21Phase.INSURE) s = Club21.insure(s, false)
            rounds++; if (Club21.natural(s.hands[0])) naturals++
            while (s.phase == Club21Phase.PLAY) s = when (Club21.advice(s)!!) { Club21.Move.HIT -> Club21.hit(s); Club21.Move.STAND -> Club21.stand(s); Club21.Move.DOUBLE -> Club21.double(s); Club21.Move.SPLIT -> Club21.split(s) }
            s = finish(s); assertEquals(Club21Phase.PAID, s.phase); won += Club21.net(s); put += 10; if (Club21.total(s.dealer).first > 21) dealerBust++; assertEquals(100_000 + Club21.net(s), s.chips)
        }
        val edge = won * 100.0 / put; println("# hints win $edge percent of the stake, blackjack ${naturals * 100.0 / rounds} percent, dealer over 21 ${dealerBust * 100.0 / rounds} percent"); assertTrue(edge in -2.0..2.0, "$edge"); assertTrue(naturals * 100.0 / rounds in 4.5..5.0)
    }

    /** How long does it take to reach the goals, betting fifty chips or a tenth? */
    @Test fun goalsCanBeReached() {
        for (level in listOf(1, 3, 6, 10, 20, 40)) { val r = (1..60).map { seed -> var s = Club21.new(level, seed = seed * 9973L); while (!Club21.reached(s) && s.rounds < 3000) { s = Club21.again(s); val bet = minOf(s.chips / 5 * 5, maxOf(50, s.chips / 10 / 5 * 5)); s = Club21.deal(s.copy(bet = bet)); if (s.phase == Club21Phase.INSURE) s = Club21.insure(s, false); while (s.phase == Club21Phase.PLAY) s = when (Club21.advice(s)!!) { Club21.Move.HIT -> Club21.hit(s); Club21.Move.STAND -> Club21.stand(s); Club21.Move.DOUBLE -> Club21.double(s); Club21.Move.SPLIT -> Club21.split(s) }; s = finish(s) }; s }
            println("level $level goal ${Club21.goal(level)}: half are there after ${r.map { it.rounds }.sorted()[30]} rounds, loans ${r.sumOf { it.loans } / 60f}"); assertTrue(r.all { Club21.reached(it) }) }
    }

    private val game = GameCatalog500.byId("club_21_blackjack")!!
    private fun json(s: Club21State) = GameSaveJson.encodeToString(Club21State.serializer(), s)
    private fun find(test: (Club21State) -> Boolean, bet: List<Int> = listOf(100, 25, 25), level: Int = 1, endless: Boolean = false): Club21State { for (seed in 1L..20000L) { var s = Club21.new(level, endless, seed); for (c in bet) s = Club21.put(s, c); s = Club21.deal(s); if (test(s)) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("club", game, false).use { it.wait(1200); it.shot("bet"); it.tap(.275f, .87f); it.wait(500); it.shot("bet2") }
        GameScreen("club", game, false, save = json(find({ it.phase == Club21Phase.PLAY && Club21.total(it.hands[0].cards).first == 15 }))).use { it.wait(900); it.shot("play"); it.tap(.37f, .95f); it.wait(500); it.shot("hint") }
        val pair = find({ Club21.canSplit(it) && Club21.worth(it.hands[0].cards[0]) == 8 }); GameScreen("club", game, true, save = json(Club21.split(pair))).use { it.wait(900); it.shot("split") }
        GameScreen("club", game, false, save = json(find({ it.phase == Club21Phase.INSURE }))).use { it.wait(900); it.shot("insure") }
        GameScreen("club", game, false, level = 20, save = json(find({ Club21.natural(it.hands[0]) && it.phase == Club21Phase.HOUSE }, level = 20))).use { for (i in 1..5) { it.wait(450); it.shot("black$i") } }
        GameScreen("club", game, true, level = 20, save = json(Club21.stand(find({ it.phase == Club21Phase.PLAY && Club21.total(it.hands[0].cards).first == 20 && Club21.total(it.dealer).first == 13 }, level = 20)))).use { for (i in 1..6) { it.wait(500); it.shot("house$i") } }
        GameScreen("club", game, false, 1280, 800, 1f, endless = true, save = json(find({ it.phase == Club21Phase.PLAY }, endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("club", game, true, 2340, 1080, 2.75f, level = 5, save = json(find({ it.phase == Club21Phase.PLAY }, level = 5))).use { it.wait(900); it.shot("side") }
        GameScreen("club", game, false, 720, 1280, 2.1f, endless = true, save = json(find({ it.phase == Club21Phase.PLAY }, endless = true))).use { it.wait(900); it.shot("small") }
        GameScreen("club", game, false, 720, 1280, 2.1f).use { it.wait(1200); it.shot("smallbet") }
        GameScreen("club", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1500); g.shot("guide$i") } }
    }
}
