package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class PhaseTenTest {
    private fun n(colour: Int, k: Int) = Card(colour * 12 + k - 1)
    private val wild = Card(96); private val skip = Card(104)
    private fun total(s: PhaseTenState) = s.hands.sumOf { it.size } + s.deck.size + s.pile.size + s.table.sumOf { it.cards.size }

    @Test fun cards() {
        assertEquals(108, PhaseCards.pack().map { it.id }.toSet().size)
        assertEquals(96, PhaseCards.pack().count { PhaseCards.plain(it) }); assertEquals(8, PhaseCards.pack().count { PhaseCards.wild(it) }); assertEquals(4, PhaseCards.pack().count { PhaseCards.skip(it) })
        for (c in 0..3) for (k in 1..12) assertEquals(2, PhaseCards.pack().count { PhaseCards.colour(it) == c && PhaseCards.number(it) == k })
        assertEquals(listOf(5, 10, 25, 15), listOf(n(0, 9), n(1, 12), wild, skip).map { PhaseCards.points(it) })
    }

    @Test fun groups() {
        assertTrue(PhaseTen.fits(PhaseKind.SET, 3, listOf(n(0, 7), n(2, 7), wild)))
        assertFalse(PhaseTen.fits(PhaseKind.SET, 3, listOf(n(0, 7), n(2, 8), wild)))
        assertFalse(PhaseTen.fits(PhaseKind.SET, 2, listOf(wild, Card(97))))   // a group needs a number card
        assertFalse(PhaseTen.fits(PhaseKind.SET, 2, listOf(n(0, 7), skip)))
        assertTrue(PhaseTen.fits(PhaseKind.RUN, 4, listOf(n(0, 3), n(1, 4), wild, n(2, 6))))
        assertTrue(PhaseTen.fits(PhaseKind.RUN, 4, listOf(n(0, 11), n(1, 12), wild, wild)))
        assertFalse(PhaseTen.fits(PhaseKind.RUN, 4, listOf(n(0, 3), n(1, 3), n(2, 4), n(3, 5))))
        assertFalse(PhaseTen.fits(PhaseKind.RUN, 4, listOf(n(0, 3), n(1, 4), n(2, 5), n(3, 8))))
        assertTrue(PhaseTen.fits(PhaseKind.COLOUR, 7, List(6) { n(2, it + 1) } + wild))
        assertEquals(listOf(n(0, 11), n(1, 12), wild, wild) .let { PhaseTen.orderRun(it).second }, 9)
        val (run, low) = PhaseTen.orderRun(listOf(n(2, 6), wild, n(0, 3), n(1, 4))); assertEquals(3, low); assertEquals(listOf(n(0, 3), n(1, 4), wild, n(2, 6)), run)
    }

    private fun play(hand0: List<Card>, phase: Int = 1): PhaseTenState {
        val s = PhaseTen.begin(PhaseTen.new(1, luck = 5)); val others = s.hands[1]
        return s.copy(hands = listOf(hand0, others), turn = 0, step = PhaseStep.PLAY, phase = listOf(phase, 1))
    }

    @Test fun turns() {
        val s = PhaseTen.begin(PhaseTen.new(1, luck = 9)); assertEquals(2, s.players); assertTrue(s.hands.all { it.size == 10 }); assertEquals(108, total(s))
        val d = PhaseTen.draw(s, false); assertEquals(11, d.hands[d.turn].size); assertEquals(PhaseStep.PLAY, d.step)
        // Lay phase 1 (two sets of three), in either order of groups.
        val hand = listOf(n(0, 7), n(1, 7), n(2, 7), n(0, 2), n(3, 2), wild, n(1, 10), skip)
        val t = play(hand)
        val laid = PhaseTen.layPhase(t, 0, listOf(listOf(n(0, 2), n(3, 2), wild), listOf(n(0, 7), n(1, 7), n(2, 7))))!!
        assertTrue(laid.laid[0]); assertEquals(2, laid.table.size); assertEquals(listOf(n(1, 10), skip), laid.hands[0])
        assertNull(PhaseTen.layPhase(t, 0, listOf(listOf(n(0, 7), n(1, 7)), listOf(n(0, 2), n(3, 2), wild))))
        // Hitting: a 7 on the sevens; a 10 fits nowhere.
        val h = PhaseTen.hit(laid.copy(hands = listOf(listOf(n(3, 7), n(1, 10)), laid.hands[1])), 0, n(3, 7), 1)!!; assertEquals(4, h.table[1].cards.size)
        assertNull(PhaseTen.hit(h, 0, n(1, 10), 0))
        // A skip: the next player misses a turn.
        val sk = PhaseTen.discard(laid, 0, skip)!!; assertEquals(0, sk.turn); assertEquals(PhaseStep.DRAW, sk.step); assertEquals(listOf(false, true), sk.passed)
        // Going out ends the hand: the others pay for their cards, a laid phase moves on.
        val out = PhaseTen.discard(laid.copy(hands = listOf(listOf(n(1, 10)), laid.hands[1])), 0, n(1, 10))!!
        assertEquals(PhaseStep.ROUND, out.step); assertEquals(listOf(2, 1), out.phase); assertEquals(0, out.score[0]); assertEquals(laid.hands[1].sumOf { PhaseCards.points(it) }, out.score[1])
        // Runs grow at either end; a wild goes on the top.
        val r = play(listOf(n(0, 3), n(1, 4), n(2, 5), n(3, 6), n(0, 9), n(0, 2), wild, n(1, 12)), 2).let { it.copy(phase = listOf(2, 1)) }
        val rl = PhaseTen.layPhase(r, 0, listOf(listOf(n(0, 3), n(1, 4), n(2, 5), n(3, 6)), listOf(n(0, 9), wild, n(1, 12))))
        assertNull(rl) // 9, 12 and a wild are no set
        val rl2 = PhaseTen.layPhase(r.copy(hands = listOf(listOf(n(0, 3), n(1, 4), n(2, 5), n(3, 6), n(0, 9), n(1, 9), wild, n(0, 2), n(3, 7)), r.hands[1])), 0, listOf(listOf(n(0, 3), n(1, 4), n(2, 5), n(3, 6)), listOf(n(0, 9), n(1, 9), wild)))!!
        val run = rl2.table.indexOfFirst { it.kind == PhaseKind.RUN }
        val lo = PhaseTen.hit(rl2, 0, n(0, 2), run)!!; assertEquals(2, lo.table[run].low); val hi = PhaseTen.hit(lo, 0, n(3, 7), run)!!; assertEquals(7, hi.table[run].high)
        // The discard pile can't give up a skip.
        assertFalse(PhaseTen.canTakePile(s.copy(pile = listOf(skip))))
        // Reaching: what's missing.
        assertEquals(0, PhaseTen.reach(hand, 1).first); assertEquals(1, PhaseTen.reach(listOf(n(0, 7), n(1, 7), n(2, 7), n(0, 2), n(3, 2), n(1, 10)), 1).first)
        assertEquals(0, PhaseTen.reach(List(6) { n(1, it + 3) } + wild, 4).first)
        assertEquals(0, PhaseTen.reach(List(6) { n(3, it * 2 + 1) } + wild, 8).first)
    }

    /** Computer players against each other, all ten phases: games end and the pack stays whole. */
    @Test fun games() {
        var hands = 0; var maxHands = 0
        for (seed in 1L..40L) {
            var s = PhaseTen.begin(PhaseTen.new(10, true, luck = seed).let { PhaseTen.seat(it.copy(people = 0), 2 + (seed % 3).toInt(), 0) }.copy(people = 0)); var k = 0
            while (s.step != PhaseStep.OVER) {
                s = if (s.step == PhaseStep.ROUND) PhaseTen.nextHand(s) else PhaseTenBot.act(s, s.turn, 6)
                assertEquals(108, total(s), "seed $seed"); assertTrue(++k < 60_000, "seed $seed stuck at hand ${s.round}")
            }
            hands += s.round; maxHands = maxOf(maxHands, s.round); assertTrue(s.phase[s.winner] > 10)
        }
        println("# ten-phase games: ${hands / 40} hands on average, at most $maxHands")
        // A level: phases 1 to 3.
        val r = (1L..30L).map { seed -> var s = PhaseTen.begin(PhaseTen.new(1, luck = seed).copy(people = 0)); while (s.step != PhaseStep.OVER) s = if (s.step == PhaseStep.ROUND) PhaseTen.nextHand(s) else PhaseTenBot.act(s, s.turn, 1); s.round }
        println("# level 1: ${r.average()} hands on average")
    }

    private val g = GameCatalog500.byId("crazy_eights_parlor")!!.copy(id = "phase_ten_rummy", title = "Phase Ten", subtitle = "Ten phases, wild cards and skips")
    private fun json(s: PhaseTenState) = GameSaveJson.encodeToString(PhaseTenState.serializer(), s)
    /** Plays the computer for everyone until [test] holds when it's player 0's turn to draw. */
    private fun later(level: Int, seed: Long, players: Int = 0, people: Int = 1, test: (PhaseTenState) -> Boolean): PhaseTenState {
        for (q in 0..400) { var s = PhaseTen.new(level, luck = seed + q); if (players > 0) s = PhaseTen.seat(s, players, people); s = PhaseTen.begin(s); var k = 0
            while (s.step != PhaseStep.OVER && k++ < 4000) { if (s.turn == 0 && s.step == PhaseStep.DRAW && test(s)) return s; s = if (s.step == PhaseStep.ROUND) PhaseTen.nextHand(s) else PhaseTenBot.act(s, s.turn, 5) } }
        error("none")
    }

    @Test fun save() { val s = later(3, 4) { it.table.isNotEmpty() }; assertEquals(s, GameSaveJson.decodeFromString(PhaseTenState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("phase", g, false).use { s -> s.wait(900); s.shot("setup"); Duel2pScreen(s).tapText("Deal"); s.wait(2600); s.shot("start") }
        val mid = later(4, 5) { it.table.size >= 3 && it.round >= 2 }
        GameScreen("phase", g, false, level = 4, save = json(mid)).use { s -> s.wait(900); s.shot("mid"); s.tap(.5f, .5f); s.wait(200); Duel2pScreen(s).tapText("Hint"); s.wait(600); s.shot("hint") }
        GameScreen("phase", g, true, level = 6, save = json(later(6, 7) { it.table.size >= 4 })).use { s -> s.wait(900); s.shot("dark4") }
        GameScreen("phase", g, false, keep = false).use { s -> val d = Duel2pScreen(s); d.friends(json(later(4, 9, 2, 2) { it.round >= 2 })); s.wait(700); s.shot("friends_cover"); d.tapText("Show my cards"); s.wait(900); s.shot("friends") }
        GameScreen("phase", g, false, 1280, 800, 1f, level = 5, save = json(later(5, 6) { it.table.size >= 2 })).use { it.wait(900); it.shot("desk") }
        GameScreen("phase", g, true, 2340, 1080, 2.75f, level = 5, save = json(later(5, 8) { it.table.size >= 2 })).use { it.wait(900); it.shot("side") }
        GameScreen("phase", g, false, 720, 1280, 2.1f, level = 6, save = json(later(6, 10) { it.table.size >= 3 })).use { it.wait(900); it.shot("small") }
        GameScreen("phase", g, false, guide = true).use { s -> s.wait(2400); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2800); s.shot("guide$i") } }
    }
}
