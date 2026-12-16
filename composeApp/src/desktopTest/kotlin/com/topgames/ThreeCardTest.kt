package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class ThreeCardTest {
    private val t = ThreeCard
    private fun v(h: String) = t.value(Cards.list(h))

    @Test fun ranks() {
        for ((h, k) in listOf("QH KH AH" to t.STRAIGHT_FLUSH, "AD 2D 3D" to t.STRAIGHT_FLUSH, "7S 7H 7D" to t.TRIPS, "9D TS JH" to t.STRAIGHT, "AS 2H 3C" to t.STRAIGHT, "2H 7H KH" to t.FLUSH, "8S 8C 3D" to t.PAIR, "AS KD 9C" to t.HIGH, "QS KH 2C" to t.HIGH))
            assertEquals(k, t.kind(v(h)), h)
        // Straights beat flushes with three cards; ace, two, three is the lowest straight, ace, king, queen the highest.
        val order = listOf("4C 5C 6C", "2S 2H 2D", "AS KH QD", "KS QH JD", "AS 2H 3D", "AH 7H 4H", "AS AH KD", "2S 2H AD", "AS KH JD")
        for (i in 0 until order.lastIndex) assertTrue(v(order[i]) > v(order[i + 1]), "${order[i]} > ${order[i + 1]}")
        assertEquals(v("AS KD 9C"), v("AH KC 9D")); assertTrue(v("9S 9D AC") > v("9H 9C KD"))
        assertEquals("Pair of eights", t.name(v("8S 8C 3D"))); assertEquals("Queen high", t.name(v("QS 9H 2C"))); assertEquals("Straight to the three", t.name(v("AS 2H 3C")))
        // Every hand of three, counted by kind.
        val d = Cards.deck(); val count = IntArray(6); for (a in 0 until 52) for (b in a + 1 until 52) for (c in b + 1 until 52) count[t.kind(t.value(listOf(d[a], d[b], d[c])))]++
        assertEquals(listOf(16440, 3744, 1096, 720, 52, 48), count.toList())
        // The dealer qualifies with queen high; the rule of thumb plays queen, six, four.
        assertTrue(t.qualifies(Cards.list("QS 3H 2C"))); assertFalse(t.qualifies(Cards.list("JS TH 8C"))); assertTrue(t.qualifies(Cards.list("2S 2H 3C")))
        assertTrue(t.shouldPlay(Cards.list("QS 6H 4C"))); assertFalse(t.shouldPlay(Cards.list("QS 6H 3C"))); assertTrue(t.shouldPlay(Cards.list("QS 7H 2C")))
    }

    @Test fun payingAndReturns() {
        println("# pair plus returns ${"%.4f".format(t.pairPlusReturn)}"); assertEquals(.9768, t.pairPlusReturn, .001)
        // Many hands with the rule of thumb: the ante and play together return what the guide says.
        var s = t.new(1, true, 9); var staked = 0L; var back = 0L; var pairStaked = 0L; var pairBack = 0L
        repeat(300000) {
            s = t.open(s).copy(chips = 10_000, ante = 10, pair = 10); s = t.deal(s); assertEquals(ThreeCardPhase.DECIDE, s.phase); s = if (t.shouldPlay(s.you)) t.play(s) else t.fold(s)
            staked += s.lastAnte * (if (s.played) 2 else 1); back += s.anteBack + s.playBack + s.bonusBack; pairStaked += s.lastPair; pairBack += s.pairBack
            assertEquals(s.won, s.anteBack + s.playBack + s.bonusBack + s.pairBack)
        }
        val perAnte = (back - staked).toDouble() / 300000 / 10; println("# ante and play: ${"%.4f".format(perAnte)} for each chip of ante")
        assertEquals(-.034, perAnte, .012); assertEquals(t.pairPlusReturn, pairBack.toDouble() / pairStaked, .02)
        // A hand: the ante goes up, then the play bet; folding keeps the pair plus.
        var h = t.place(t.place(t.new(1, false, 3), false), true); assertEquals(25, h.ante); assertEquals(25, h.pair)
        h = t.deal(h); assertEquals(ThreeCardPhase.DECIDE, h.phase); assertEquals(450, h.chips)
        val f = t.fold(h); assertEquals(0, f.anteBack); assertEquals(f.pairBack, if (t.kind(t.value(f.you)) >= t.PAIR) 25 * (1 + t.PairPlus[t.kind(t.value(f.you))]) else 0)
        val p = t.play(h); assertEquals(425 + p.won, p.chips)
        // Pair plus alone settles at once.
        val alone = t.deal(t.place(t.new(1, false, 4), true)); assertEquals(ThreeCardPhase.PAID, alone.phase)
        // Loans and keeping enough back to play.
        assertEquals(1, t.place(t.new(1, false, 5).copy(chips = 0), false).loans)
        val tight = t.place(t.new(1, false, 5).copy(chips = 40), false); assertEquals(5, tight.ante) // 25 would need 50 to play
        assertEquals(p, GameSaveJson.decodeFromString(ThreeCardState.serializer(), GameSaveJson.encodeToString(ThreeCardState.serializer(), p)))
        for (lv in listOf(1, 10, 40)) { var g = t.new(lv, false, lv * 5L); var n = 0
            while (!t.reached(g) && n < 40000) { g = t.place(t.chip(t.open(g), 25), false); if (!t.canDeal(g)) g = t.clear(g).let { t.place(t.chip(it, 5), false) }; g = t.deal(g); g = if (t.shouldPlay(g.you)) t.play(g) else t.fold(g); n++ }
            assertTrue(t.reached(g), "level $lv"); println("# level $lv: $n hands, ${g.loans} loans") }
    }

    private val game = GameCatalog500.byId("royal_baccarat")!!.copy(id = "three_card_poker", title = "Three Card Poker", subtitle = "Ante, pair plus and the dealer's queen")
    private fun json(s: ThreeCardState) = GameSaveJson.encodeToString(ThreeCardState.serializer(), s)
    private fun hand(test: (ThreeCardState) -> Boolean, play: Boolean? = true): ThreeCardState {
        for (seed in 1L..6000L) { var s = t.deal(t.place(t.place(t.new(1, false, seed).copy(lastAnte = 25), false), true)); if (play == true) s = t.play(s) else if (play == false) s = t.fold(s); if (test(s)) return s }
        error("none")
    }

    @Test fun pictures() {
        GameScreen("tcp", game, false).use { it.wait(900); it.shot("start"); it.tap(.8f, .865f); it.wait(1800); it.shot("dealt") }
        GameScreen("tcp", game, false, save = json(hand({ t.kind(t.value(it.you)) == t.PAIR }, null))).use { it.wait(1200); it.shot("decide") }
        GameScreen("tcp", game, false, level = 10, save = json(hand({ it.result > 0 && it.qualifies && t.kind(t.value(it.you)) >= t.STRAIGHT }).copy(level = 10))).use { it.wait(2200); it.shot("win") }
        GameScreen("tcp", game, true, save = json(hand({ !it.qualifies }))).use { it.wait(1800); it.shot("noqualify") }
        GameScreen("tcp", game, false, 1280, 800, 1f, endless = true, save = json(hand({ it.result < 0 }).copy(endless = true))).use { it.wait(1500); it.shot("desk") }
        GameScreen("tcp", game, true, 2340, 1080, 2.75f, save = json(hand({ it.result > 0 }))).use { it.wait(1500); it.shot("side") }
        GameScreen("tcp", game, false, 720, 1280, 2.1f, level = 10, save = json(hand({ true }, null).let { t.play(it) }.copy(level = 10))).use { it.wait(1500); it.shot("small") }
        GameScreen("tcp", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
