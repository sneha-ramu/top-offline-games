package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class Rummy13Test {
    private val r = Rummy13
    private fun l(s: String) = Cards.list(s)
    private val J = Card(104)

    @Test fun kinds() {
        assertEquals(r.PURE, r.kind(l("4H 5H 6H"), 9)); assertEquals(r.PURE, r.kind(l("QS KS AS"), 9)); assertEquals(r.PURE, r.kind(l("AS 2S 3S 4S"), 9))
        assertEquals(r.BAD, r.kind(l("KS AS 2S"), 9)); assertEquals(r.BAD, r.kind(l("4H 5H"), 9)); assertEquals(r.BAD, r.kind(l("4H 5H 7H"), 9))
        // A card of the wild rank in its own place keeps a sequence pure.
        assertEquals(r.PURE, r.kind(l("8D 9D TD"), 9))
        assertEquals(r.SEQ, r.kind(l("4H 6H") + J, 9)); assertEquals(r.SEQ, r.kind(l("4H 9S 6H"), 9)); assertEquals(r.SEQ, r.kind(l("QH KH") + J, 9)); assertEquals(r.SEQ, r.kind(l("AH 2H") + J, 9))
        assertEquals(r.SET, r.kind(l("7S 7H 7D"), 9)); assertEquals(r.SET, r.kind(l("7S 7H") + J, 9)); assertEquals(r.SET, r.kind(l("7S 7H 7D 7C"), 9))
        assertEquals(r.BAD, r.kind(listOf(Cards.of(7, 0), Cards.of(7, 0, 1), Cards.of(7, 1)), 9), "two of the same suit is no set"); assertEquals(r.BAD, r.kind(l("7S 7H 7D 7C") + J, 9))
        assertEquals(10, r.value(Cards.of("KS"), 9)); assertEquals(10, r.value(Cards.of("AS"), 9)); assertEquals(0, r.value(Cards.of("9S"), 9)); assertEquals(0, r.value(J, 9)); assertEquals(5, r.value(Cards.of("5D"), 9))
    }

    @Test fun shows() {
        val hand = l("AS 2S 3S 7D 8D 9D TD QH QS QC 5C 6C 7C")
        val t = Rummy13.Table(hand, 4); assertTrue(t.valid()); assertEquals(0, t.penalty())
        assertTrue(r.validShow(listOf(l("AS 2S 3S"), l("7D 8D 9D TD"), l("QH QS QC"), l("5C 6C 7C")), 4))
        // Only sets and no pure sequence: everything counts.
        val noPure = l("7S 7H 7D QH QS QC 4C 4D 4H 9S 9D 9C KD"); val n = Rummy13.Table(noPure, 2); assertFalse(n.valid()); assertEquals(80, n.penalty())
        // A pure sequence but no second one: all cards count.
        val onePure = l("AS 2S 3S QH QS QC 4C 4D 4H 9S 9D 9C KD"); assertEquals(minOf(80, onePure.sumOf { r.value(it, 2) }), Rummy13.Table(onePure, 2).penalty())
        // With jokers the best layout is found.
        val jokers = l("AS 2S 3S 7D 9D QH QS 5C 6C 8C KD KH") + J; val jt = Rummy13.Table(jokers, 11); assertFalse(jt.valid()); assertEquals(55, jt.penalty())
        assertTrue(Rummy13.Table(l("AS 2S 3S 7D 8D QH QS QC 5C 6C 7C 9D") + J, 11).valid())
        // The whole table is shared: the hand without one card is read off at once.
        val fourteen = hand + Cards.of("KH"); val ft = Rummy13.Table(fourteen, 4); assertTrue(ft.valid(ft.without(13))); assertFalse(ft.valid(ft.without(0)))
        assertEquals("You need a pure sequence", r.whyNot(listOf(l("7S 7H 7D"), l("QH QS QC")), 4))
    }

    @Test fun turnsAndDeclare() {
        var s = r.deal(r.seat(r.new(1, luck = 5), 3)); assertEquals(3, s.hands.size); assertTrue(s.hands.all { it.size == 13 }); assertEquals(106, (s.hands.flatten() + s.stock + s.pile + listOf(s.wild!!)).toSet().size)
        assertEquals(s.hands[0].toSet(), s.groups.flatten().toSet())
        while (s.turn != 0) s = RummyBot.act(s, .5f, CardRandom(s.step.toLong()))
        val top = s.pile.last(); if (!r.joker(top, r.wildRank(s))) { s = r.draw(s, true); assertEquals(top, s.drawn); assertTrue(s.groups.last() == listOf(top)) } else s = r.draw(s, false)
        assertEquals(14, s.hands[0].size); val c = s.groups.first().first(); s = r.regroup(s, c, s.groups.size, 0); assertEquals(listOf(c), s.groups.last())
        s = r.discard(s, c); assertEquals(13, s.hands[0].size); assertEquals(c, s.pile.last()); assertEquals(s.hands[0].toSet(), s.groups.flatten().toSet())
        // A show with your own layout.
        val win = l("AS 2S 3S 7D 8D 9D TD QH QS QC 5C 6C 7C"); val rest = (0 until 106).map { Card(it) }.filter { it !in win && it != Cards.of("KH") }.shuffled(kotlin.random.Random(3))
        var d = RummyState(1, luck = 1, players = 2, hands = listOf(win + Cards.of("KH"), rest.take(13)), groups = listOf(l("AS 2S 3S"), l("7D 8D 9D TD"), l("QH QS QC"), l("5C 6C 7C"), l("KH")), stock = rest.drop(14), pile = listOf(rest[13]), wild = Cards.of("4H"), phase = RummyPhase.DISCARD, moves = listOf(3, 3), out = listOf(false, false), scores = listOf(0, 0), totals = listOf(0, 0), took = listOf(emptyList(), emptyList()), threw = listOf(emptyList(), emptyList()), deal = 1)
        assertEquals(Cards.of("KH"), r.finishCard(d)); d = r.declare(d, Cards.of("KH")); assertEquals(RummyPhase.OVER, d.phase); assertEquals(0, d.winner); assertEquals(0, d.scores[0]); assertTrue(d.scores[1] in 0..80); assertEquals(d.scores, d.totals)
        // An invalid layout is refused.
        val bad = RummyState(1, luck = 1, players = 2, hands = listOf(win + Cards.of("KH"), rest.take(13)), groups = listOf(l("AS 2S 3S 7D"), l("8D 9D TD"), l("QH QS QC"), l("5C 6C 7C"), l("KH")), stock = rest.drop(14), pile = listOf(rest[13]), wild = Cards.of("4H"), phase = RummyPhase.DISCARD, moves = listOf(3, 3), out = listOf(false, false), scores = listOf(0, 0), totals = listOf(0, 0), took = listOf(emptyList(), emptyList()), threw = listOf(emptyList(), emptyList()), deal = 1)
        assertNull(r.finishCard(bad))
        // A hand that cannot make a show at all is refused, whatever the layout.
        val loose = l("AS 2S 3S 7D 8D 9D TD QH QS 2D 5C 6C 7C"); val rest2 = (0 until 106).map { Card(it) }.filter { it !in loose && it != Cards.of("KH") }
        val nothing = bad.copy(hands = listOf(loose + Cards.of("KH"), rest2.take(13)), groups = listOf(l("AS 2S 3S"), l("7D 8D 9D TD"), l("QH QS 2D"), l("5C 6C 7C"), l("KH")), stock = rest2.drop(14), pile = listOf(rest2[13]))
        assertNull(r.finishCard(nothing)); assertSame(nothing, r.declare(nothing, Cards.of("KH")))
        // Drops: twenty before the first card, forty later.
        var f = r.deal(r.seat(r.new(1, luck = 8), 3)); while (f.turn != 0) f = RummyBot.act(f, .5f, CardRandom(f.step.toLong())); f = r.drop(f); assertTrue(f.out[0]); assertEquals(r.FIRST_DROP, f.scores[0])
    }

    @Test fun computersNeverPeek() {
        val fields = RummyView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet(); assertEquals(setOf("mine", "pile", "wild", "live", "turns", "nextTook", "nextThrew", "drawn", "stock"), fields)
    }

    /** Deals between computers always end with a valid show or with everyone else dropped; no card is lost. */
    @Test fun dealsEnd() {
        var longest = 0
        for (seed in 1..20) for (n in listOf(2, 4, 6)) {
            var s = r.deal(r.seat(r.new(5, true, seed * 7919L + n), n)); var k = 0
            while (s.phase != RummyPhase.OVER) { s = RummyBot.act(s, if (s.turn % 2 == 0) .9f else .3f, CardRandom(s.step * 31L + seed)); assertEquals(106, (s.hands.flatten() + s.stock + s.pile + listOfNotNull(s.wild, s.finish)).toSet().size); assertTrue(++k < 6000, "seed $seed players $n") }
            longest = maxOf(longest, k); if (s.finish != null) assertTrue(Rummy13.Table(s.hands[s.winner], r.wildRank(s)).valid())
        }
        println("# longest deal $longest steps")
    }

    /** Somebody who plays well beats the first levels' computers; stronger computers win more often. */
    @Test fun levels() {
        for (level in listOf(1, 4, 12)) {
            var wins = 0; val n = 16
            for (seed in 1..n) { var s = r.deal(r.seat(r.new(level, false, seed * 104729L), r.seats(level))); var k = 0
                while (!r.matchOver(s) && k++ < 20000) s = if (s.phase == RummyPhase.OVER) r.deal(s) else RummyBot.act(s, if (s.turn == 0) .95f else RummyBot.skill(level), CardRandom(s.step * 17L + seed))
                if (r.youWon(s)) wins++ }
            println("# level $level (${r.seats(level)} players): good player wins $wins of $n"); if (level == 1) assertTrue(wins > n * .55f)
        }
    }

    private val game = GameCatalog500.byId("indian_rummy_13")!!
    private fun json(s: RummyState) = GameSaveJson.encodeToString(RummyState.serializer(), s)
    private fun later(seed: Long, players: Int, level: Int = 1, endless: Boolean = false, test: (RummyState) -> Boolean): RummyState {
        for (q in 0..2000) { var s = r.deal(r.seat(r.new(level, endless, seed + q), players)); var k = 0; while (s.phase != RummyPhase.OVER && k++ < 600) { if (test(s)) return s; s = RummyBot.act(s, .6f, CardRandom(s.step * 13L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(3, 4) { it.step > 20 && it.turn == 0 }; assertEquals(s, GameSaveJson.decodeFromString(RummyState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("rummy", game, false).use { it.wait(900); it.shot("setup"); it.tap(.5f, .60f); it.wait(500); it.shot("deal"); it.wait(2400); it.shot("start") }
        val mid = r.sort(later(5, 4, 4) { it.turn == 0 && it.phase == RummyPhase.DRAW && it.step > 14 })
        GameScreen("rummy", game, false, level = 4, save = json(mid)).use { it.wait(900); it.shot("mid"); it.tap(.7f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("rummy", game, true, level = 4, save = json(r.draw(mid, false))).use { it.wait(1000); it.shot("drew") }
        val six = later(9, 6, 8) { it.turn == 0 && it.phase == RummyPhase.DISCARD && it.step > 20 }
        GameScreen("rummy", game, true, level = 8, save = json(six)).use { it.wait(1000); it.shot("six") }
        val close = later(13, 3, 3) { it.turn == 0 && it.phase == RummyPhase.DISCARD && Rummy13.Table(it.hands[0], r.wildRank(it)).let { t -> (0 until 14).any { i -> t.valid(t.without(i)) } } }
        GameScreen("rummy", game, false, level = 3, save = json(r.sort(close))).use { it.wait(1000); it.shot("ready"); it.tap(.5f, .955f); it.wait(400); it.shot("readyhint"); it.tap(.5f, .955f); it.tap(.5f, .955f) }
        val ended = later(17, 3, 3) { it.turn != 0 && it.phase == RummyPhase.DISCARD && Rummy13.Table(it.hands[it.turn], r.wildRank(it)).let { t -> (0 until 14).any { i -> t.valid(t.without(i)) } } }
        GameScreen("rummy", game, false, level = 3, save = json(ended)).use { it.wait(2600); it.shot("theirshow"); it.wait(2400); it.shot("panel") }
        GameScreen("rummy", game, false, 1280, 800, 1f, endless = true, save = json(later(7, 4, endless = true) { it.turn == 0 && it.phase == RummyPhase.DISCARD })).use { it.wait(900); it.shot("desk") }
        GameScreen("rummy", game, true, 2340, 1080, 2.75f, level = 4, save = json(later(21, 4, 4) { it.turn == 0 && it.phase == RummyPhase.DRAW && it.step > 10 })).use { it.wait(900); it.shot("side") }
        GameScreen("rummy", game, false, 720, 1280, 2.1f, level = 4, save = json(later(11, 4, 4) { it.turn == 0 && it.phase == RummyPhase.DISCARD })).use { it.wait(900); it.shot("small") }
        GameScreen("rummy", game, false, guide = true).use { g -> g.wait(2000); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
