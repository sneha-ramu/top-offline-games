package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class PaiGowTest {
    private val p = PaiGow
    private fun c(s: String) = s.split(" ").map { if (it == "JK") p.JOKER else Cards.of(it) }

    @Test fun joker() {
        assertEquals(PokerHands.PAIR, p.kind(p.five(c("JK AS 9D 7C 4H"))))   // an ace
        assertEquals(PokerHands.STRAIGHT, p.kind(p.five(c("JK 9S TD JC QH"))))  // fills the straight
        assertEquals(PokerHands.FLUSH, p.kind(p.five(c("JK 2H 7H 9H QH"))))     // fills the flush
        assertEquals(p.FIVE_ACES, p.kind(p.five(c("JK AS AH AD AC"))))
        assertTrue(p.five(c("JK AS AH AD AC")) > PokerHands.value(Cards.list("TS JS QS KS AS")))
        assertEquals(PokerHands.PAIR, p.kind(p.two(c("JK AD")))); assertEquals(p.two(Cards.list("AS KD")), p.two(c("JK KD")))
        assertEquals("Ace, king", p.twoName(p.two(Cards.list("KD AS")))); assertEquals("Pair of nines", p.twoName(p.two(Cards.list("9D 9S"))))
    }

    @Test fun setting() {
        val h = p.sorted(c("AS KD 9H 9C 7S 4D 2C"))
        // The two-card hand must be lower.
        assertFalse(p.valid(h, listOf(2, 3))); assertTrue(p.valid(h, listOf(0, 1)))
        // House way: one pair stays high, the two best singles go low.
        assertEquals(setOf(Cards.of("AS"), Cards.of("KD")), p.houseWay(h).map { h[it] }.toSet())
        // Two pair with aces: split.
        val two = p.sorted(c("AS AD 9H 9C 7S 4D 2C")); assertEquals(setOf(Cards.of("9H"), Cards.of("9C")), p.houseWay(two).map { two[it] }.toSet())
        // Three pair: the best pair goes low.
        val three = p.sorted(c("KS KD 9H 9C 4S 4D 2C")); assertEquals(setOf(Cards.of("KS"), Cards.of("KD")), p.houseWay(three).map { three[it] }.toSet())
        // Every house way is a legal setting.
        val pack = Cards.deck() + p.JOKER
        for (seed in 1L..3000L) { val seven = p.sorted(Cards.shuffled(pack, seed).take(7)); assertTrue(p.valid(seven, p.houseWay(seven)), "$seven") }
    }

    @Test fun returns() {
        // Both sides set the house way: about 2.5 in 100 to the house, and many pushes.
        var s = p.new(1, true, 11); var net = 0L; var win = 0; var push = 0; val n = 60000
        repeat(n) { s = p.deal(p.open(s).copy(chips = 10_000, bet = 20)); s = p.play(p.house(s)); net += s.won - s.staked; if (s.won > s.staked) win++ else if (s.won == s.staked) push++ }
        val per = net.toDouble() / n / 20; println("# house way: ${"%.4f".format(per)} a chip, won ${win * 100 / n} in 100, pushed ${push * 100 / n} in 100")
        assertEquals(-.028, per, .015); assertTrue(push * 100 / n in 35..48)
        assertEquals(s, GameSaveJson.decodeFromString(PaiGowState.serializer(), GameSaveJson.encodeToString(PaiGowState.serializer(), s)))
        // A round: 19 to 20 on a win.
        assertEquals(1, p.place(p.new(1, false, 2).copy(chips = 0)).loans)
        for (lv in listOf(1, 10, 40)) { var g = p.new(lv, false, lv * 7L); var k = 0
            while (!p.reached(g) && k < 60000) { g = p.place(p.chip(p.open(g), 100)); g = p.play(p.house(p.deal(g))); k++ }
            assertTrue(p.reached(g), "level $lv"); println("# level $lv: $k hands, ${g.loans} loans") }
    }

    private val game = GameCatalog500.byId("royal_baccarat")!!.copy(id = "pai_gow_poker", title = "Pai Gow Poker", subtitle = "Set seven cards into two hands that both beat the dealer")
    private fun json(s: PaiGowState) = GameSaveJson.encodeToString(PaiGowState.serializer(), s)
    private fun hand(test: (PaiGowState) -> Boolean, play: Boolean = true): PaiGowState {
        for (seed in 1L..20000L) { var s = p.deal(p.place(p.new(1, false, seed))); if (play) s = p.play(p.house(s)); if (test(s)) return s }
        error("none")
    }

    @Test fun pictures() {
        GameScreen("pg", game, false).use { it.wait(900); it.shot("start"); it.tap(.8f, .865f); it.wait(2400); it.shot("dealt") }
        val joker = hand({ p.JOKER in it.you }, false)
        GameScreen("pg", game, false, save = json(joker)).use { it.wait(1200); it.shot("choose"); it.tap(.27f, .865f); it.wait(1400); it.shot("houseway") }
        GameScreen("pg", game, false, save = json(joker.copy(low = listOf(5, 6)))).use { it.wait(1200); it.shot("bad") }
        GameScreen("pg", game, false, save = json(hand({ it.won > it.staked }))).use { it.wait(2200); it.shot("win") }
        GameScreen("pg", game, true, save = json(hand({ it.won == it.staked }))).use { it.wait(1800); it.shot("push") }
        GameScreen("pg", game, false, 1280, 800, 1f, endless = true, save = json(hand({ it.won == 0 }).copy(endless = true))).use { it.wait(1500); it.shot("desk") }
        GameScreen("pg", game, true, 2340, 1080, 2.75f, save = json(joker)).use { it.wait(1500); it.shot("side") }
        GameScreen("pg", game, false, 720, 1280, 2.1f, save = json(hand({ true }))).use { it.wait(1500); it.shot("small") }
        GameScreen("pg", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
