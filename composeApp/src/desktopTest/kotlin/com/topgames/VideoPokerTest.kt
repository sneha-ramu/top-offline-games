package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class VideoPokerTest {
    private val v = VideoPoker
    private fun jacks(t: String) = v.kindOf(false, Cards.list(t))
    private fun deuces(t: String) = v.kindOf(true, Cards.list(t))
    private fun hand(t: String) = PokerHands.value(Cards.list(t))

    @Test fun everyPokerHand() {
        val p = PokerHands
        for ((cards, kind) in listOf("AS KS QS JS TS" to p.ROYAL, "9H 8H 7H 6H 5H" to p.STRAIGHT_FLUSH, "5D 4D 3D 2D AD" to p.STRAIGHT_FLUSH, "QC QD QH QS 3C" to p.FOUR, "KS KD KH 4S 4C" to p.FULL, "2H 9H JH 4H KH" to p.FLUSH,
            "AS KD QH JC TS" to p.STRAIGHT, "5C 4D 3H 2S AS" to p.STRAIGHT, "7S 7D 7H KC 2D" to p.THREE, "9S 9D 4H 4C AS" to p.TWO_PAIR, "JS JD 4H 8C AS" to p.PAIR, "AS JD 4H 8C 2S" to p.HIGH, "QS KS AS 2S 3D" to p.HIGH))
            assertEquals(kind, p.kind(hand(cards)), cards)
        // Ties are broken by the right cards, and the wheel is the lowest straight.
        assertTrue(hand("AS AD KH 4C 3S") > hand("AS AD QH JC TS")); assertTrue(hand("KS KD 2H 2C AS") > hand("KS KD 2H 2C QS")); assertTrue(hand("6S 5D 4H 3C 2S") > hand("5C 4D 3H 2S AS"))
        assertTrue(hand("3S 3D 3H 2C 2S") > hand("2S 2D 2H AC AS")); assertEquals(hand("AS KD QH JC 9S"), hand("AH KC QD JS 9H")); assertTrue(hand("2H 3H 4H 5H 7H") < hand("2S 2D 2H 3C 3S")); assertTrue(hand("2H 3H 4H 5H 7H") > hand("AS KD QH JC TS"))
        assertEquals("Kings full of fours", p.name(hand("KS KD KH 4S 4C"))); assertEquals("Pair of jacks", p.name(hand("JS JD 4H 8C AS"))); assertEquals("Ace high", p.name(hand("AS JD 4H 8C 2S")))
        // The best five of seven.
        val (best, five) = p.best(Cards.list("AS KS 2D QS JS 9C TS")); assertEquals(p.ROYAL, p.kind(best)); assertEquals(Cards.list("AS KS QS JS TS").toSet(), five.toSet())
        assertEquals(p.FULL, p.kind(p.best(Cards.list("4S 4D 4H 9C 9D 2S 2D")).first)); assertEquals(p.kind(p.best(Cards.list("4S 4D 9H 9C 2S 2D AS")).first), p.TWO_PAIR); assertEquals(14 shl 8, p.best(Cards.list("4S 4D 9H 9C 2S 2D AS")).first and (15 shl 8))
    }

    @Test fun jacksOrBetter() {
        for ((cards, kind) in listOf("AS KS QS JS TS" to 9, "9H 8H 7H 6H 5H" to 8, "5D 4D 3D 2D AD" to 8, "QC QD QH QS 3C" to 7, "KS KD KH 4S 4C" to 6, "2H 9H JH 4H KH" to 5, "AS KD QH JC TS" to 4, "5C 4D 3H 2S AS" to 4,
            "7S 7D 7H KC 2D" to 3, "9S 9D 4H 4C AS" to 2, "JS JD 4H 8C AS" to 1, "AS AD 4H 8C 2S" to 1, "TS TD 4H 8C AS" to 0, "QS KS AS 2S 3D" to 0, "KS AS 2D 3H 4C" to 0))
            assertEquals(kind, jacks(cards), cards)
        assertEquals(4000, v.pay(false, 9, 5)); assertEquals(1000, v.pay(false, 9, 4)); assertEquals(45, v.pay(false, 6, 5)); assertEquals(1, v.pay(false, 1, 1))
    }

    @Test fun deucesWild() {
        for ((cards, kind) in listOf("AS KS QS JS TS" to 10, "2S 2D 2H 2C 9S" to 9, "AS 2S QS JS TS" to 8, "AH 2S 2D JH TH" to 8, "7S 7D 2H 2C 7C" to 7, "9H 8H 2H 6H 5H" to 6, "AD 2D 3D 4D 5D" to 6, "QC QD 2H QS 3C" to 5,
            "KS KD KH 4S 4C" to 4, "KS KD 4H 4S 2C" to 4, "3H 9H JH 2S KH" to 3, "AS KD 2H JC TS" to 2, "AS 3D 4H 5C 2S" to 2, "7S 7D 2H KC 3D" to 1, "9S 9D 4H 4C AS" to 0, "JS JD 4H 8C AS" to 0, "2S 5D 9H JC KS" to 0))
            assertEquals(kind, deuces(cards), cards)
        assertEquals(4000, v.pay(true, 10, 5)); assertEquals(1000, v.pay(true, 9, 5)); assertEquals(125, v.pay(true, 8, 5))
    }

    /** The hint weighs every possible draw. Four to a royal: one card in 47 makes it. */
    @Test fun bestHoldByValue() {
        val h = Cards.list("AS KS QS JS 2D"); val values = v.values(false, h, 5)
        assertEquals(872.0 / 47 / 5 * 5, values[0b01111] * 1.0, 1e-9); assertEquals(0b01111, v.bestHold(false, h))
        assertEquals(0b11111, v.bestHold(false, Cards.list("9H 8H 7H 6H 5H")), "never break a straight flush")
        assertEquals(0b00011, v.bestHold(false, Cards.list("JS JD 4H 8C 3S")), "keep the high pair")
        assertEquals(0b11110, v.bestHold(false, Cards.list("2C TS JS QS KS")), "four to a royal")
        assertEquals(0b11110, v.bestHold(false, Cards.list("9C TS JS QS KS")), "a straight is given up for four to a royal")
        val start = System.nanoTime(); v.values(true, Cards.list("3C 7D 9H JS KD")); println("# every draw weighed in ${(System.nanoTime() - start) / 1_000_000} ms")
        assertEquals(0b00001, v.bestHold(true, Cards.list("2C 7D 9H JS KD")) and 1, "always keep a two in Deuces Wild")
    }

    @Test fun playing() {
        var s = v.new(1, seed = 5); assertEquals(25, s.bet); s = v.deal(s); assertEquals(475, s.chips); assertEquals(5, s.hand.size); assertEquals(VideoPokerPhase.HOLD, s.phase)
        s = v.hold(v.hold(s, 0), 3); assertEquals(0b01001, s.held); val kept = listOf(s.hand[0], s.hand[3]); val d = v.draw(s); assertEquals(kept, listOf(d.hand[0], d.hand[3])); assertEquals(5, d.hand.toSet().size); assertTrue((d.hand - kept.toSet()).none { it in s.hand })
        assertEquals(475 + d.win, d.chips); assertEquals(v.pay(false, d.kind, 5) * 5, d.win)
        assertEquals(d, GameSaveJson.decodeFromString(VideoPokerState.serializer(), GameSaveJson.encodeToString(VideoPokerState.serializer(), d)))
        // Leaving and coming back draws the very same cards.
        assertEquals(d.hand, v.draw(GameSaveJson.decodeFromString(VideoPokerState.serializer(), GameSaveJson.encodeToString(VideoPokerState.serializer(), s))).hand)
        // Double or nothing.
        val won = d.copy(win = 50, chips = 580, phase = VideoPokerPhase.PAID); val dbl = v.double(won); assertEquals(530, dbl.chips); assertEquals(50, dbl.stake); assertEquals(4, dbl.picks.size)
        for (i in 0..3) { val r = v.pick(dbl, i); val a = PokerHands.high(dbl.picks[i]); val b = PokerHands.high(dbl.dealer!!); assertEquals(530 + if (a > b) 100 else if (a == b) 50 else 0, r.chips) }
        // Out of chips: the house lends more. A bet too large shrinks to what is there.
        val broke = v.deal(s.copy(chips = 0, phase = VideoPokerPhase.PAID)); assertEquals(1, broke.loans); assertEquals(475, broke.chips)
        val poor = v.deal(s.copy(chips = 12, phase = VideoPokerPhase.PAID)); assertEquals(10, poor.stake); assertEquals(2, poor.chips)
        assertTrue((1..200).all { v.goal(it + 1) >= v.goal(it) && v.goal(it) > v.START })
    }

    /** Simple play (hold pairs, high cards, four to a flush): the machine pays back most of what goes in, and goals are reached. */
    private fun simple(s: VideoPokerState): Int {
        val h = s.hand; val ranks = h.groupBy { it.rank }; val suits = h.groupBy { it.suit }
        if (v.kindOf(s.wild, h) >= 4) return 31
        if (s.wild) return h.indices.filter { h[it].rank == 2 || ranks[h[it].rank]!!.size >= 2 }.sumOf { 1 shl it }
        ranks.values.filter { it.size >= 2 }.takeIf { it.isNotEmpty() }?.let { g -> return g.flatten().sumOf { 1 shl h.indexOf(it) } }
        suits.values.firstOrNull { it.size == 4 }?.let { g -> return g.sumOf { 1 shl h.indexOf(it) } }
        return h.indices.filter { PokerHands.high(h[it]) >= 11 }.take(2).sumOf { 1 shl it }
    }

    @Test fun fairAndReachable() {
        for (wild in listOf(false, true)) {
            var s = v.new(1, true, 3).copy(wild = wild); var put = 0L; var back = 0L
            repeat(200_000) { s = v.deal(s.copy(chips = 100_000, coins = 5, coin = 5)); put += s.stake; s = v.draw(v.holdOnly(s, simple(s))); back += s.win }
            println("# ${if (wild) "deuces" else "jacks"}: simple play gets back ${back * 100.0 / put} percent"); assertTrue(back * 100.0 / put in 85.0..101.0)
        }
        for (level in listOf(1, 5, 10, 25)) { val r = (1..40).map { seed -> var s = v.new(level, seed = seed * 7L); while (!v.reached(s) && s.hands < 5000) { s = v.draw(v.holdOnly(v.deal(s), simple(v.deal(s)))) }; s }
            println("level $level goal ${v.goal(level)}: half there after ${r.map { it.hands }.sorted()[20]} hands, loans ${r.sumOf { it.loans } / 40f}"); assertTrue(r.all { v.reached(it) }) }
    }

    private val game = GameCatalog500.byId("royal_video_poker")!!
    private fun json(s: VideoPokerState) = GameSaveJson.encodeToString(VideoPokerState.serializer(), s)
    private fun find(level: Int = 1, endless: Boolean = false, wild: Boolean = false, test: (VideoPokerState) -> Boolean): VideoPokerState { for (seed in 1L..200000L) { val s = v.deal(v.new(level, endless, seed).copy(wild = wild)); if (test(s)) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("vpoker", game, false).use { it.wait(900); it.shot("bet") }
        val dealt = find { it.kind == 0 && v.bestHold(false, it.hand) == 0b00011 }
        GameScreen("vpoker", game, false, save = json(dealt)).use { it.wait(900); it.shot("dealt"); it.tap(.20f, .40f); it.tap(.35f, .40f); it.wait(300); it.shot("held") }
        val four = find { val d = v.draw(v.holdOnly(it, v.bestHold(false, it.hand))); d.kind >= 7 }
        GameScreen("vpoker", game, false, save = json(four)).use { it.wait(900); it.tap(.13f, .95f); it.wait(700); it.shot("hint") }
        GameScreen("vpoker", game, false, save = json(v.draw(v.holdOnly(four, v.bestHold(false, four.hand))))).use { for (i in 1..4) { it.wait(350); it.shot("big$i") } }
        val pair = find { val d = v.draw(v.holdOnly(it, v.bestHold(false, it.hand))); d.kind in 1..3 }
        val won = v.draw(v.holdOnly(pair, v.bestHold(false, pair.hand)))
        GameScreen("vpoker", game, true, save = json(won)).use { it.wait(1600); it.shot("won") }
        GameScreen("vpoker", game, true, save = json(v.double(won))).use { it.wait(900); it.shot("double"); it.tap(.5f, .5f); it.wait(1400); it.shot("doubled") }
        val wild = find(wild = true) { it.hand.any { c -> c.rank == 2 } }
        GameScreen("vpoker", game, false, 1280, 800, 1f, endless = true, save = json(wild.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("vpoker", game, true, 2340, 1080, 2.75f, level = 5, save = json(find(5) { it.kind > 0 })).use { it.wait(900); it.shot("side") }
        GameScreen("vpoker", game, false, 720, 1280, 2.1f, save = json(dealt)).use { it.wait(900); it.shot("small") }
        GameScreen("vpoker", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1800); g.shot("guide$i") } }
    }
}
