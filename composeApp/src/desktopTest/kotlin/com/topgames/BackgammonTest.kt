package com.topgames

import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class BackgammonTest {
    private fun men(vararg p: Pair<Int, Int>) = List(26) { i -> p.filter { it.first == i }.sumOf { it.second } }
    private fun at(me: List<Int>, you: List<Int>, vararg dice: Int) = BackState(1, listOf(me, you), dice = dice.toList(), thrown = listOf(dice[0], dice.last()))

    @Test fun startAndCounts() { val s = BackState(1); assertEquals(167, Backgammon.pips(s, 0)); assertEquals(15, s.men[0].sum()); val w = Backgammon.ways(s.copy(dice = listOf(6, 5), thrown = listOf(6, 5)), 24); assertEquals(setOf(18, 13), w.keys); assertEquals(2, w.getValue(13).size) }
    @Test fun blockedPointsHitsAndTheBar() {
        val s = at(men(24 to 1, 6 to 14), men(6 to 2, 2 to 1, 8 to 12), 5, 1)
        // Their 6 point is my 19, their single man on 2 is my 23.
        val l = Backgammon.legal(s); assertTrue(l.none { it.from == 24 && it.to == 19 }); val hit = l.first { it.from == 24 && it.to == 23 }; val n = Backgammon.step(s, hit); assertEquals(1, n.men[1][25]); assertEquals(0, n.men[1][2])
        val bar = at(men(25 to 1, 6 to 14), men(6 to 2, 5 to 2, 8 to 11), 6, 5); assertTrue(Backgammon.legal(bar).isEmpty(), "both entry points are closed"); assertTrue(Backgammon.done(bar))
        val one = at(men(25 to 1, 6 to 14), men(6 to 2, 8 to 13), 6, 4); assertEquals(setOf(BackStep(25, 21, 4)), Backgammon.legal(one).toSet())
    }
    @Test fun bothNumbersMustBePlayedIfPossible() {
        // With 6 and 1 the single man can go 6 first and is then stuck on a closed point, or 1 and then 6. Only the second order uses both.
        val s = at(men(14 to 1, 0 to 14), men(17 to 2, 0 to 13), 6, 1); assertEquals(setOf(BackStep(14, 13, 1)), Backgammon.legal(s).toSet())
        // Either number can be played but not both (the point after both is closed): the larger one it is.
        val t = at(men(12 to 1, 0 to 14), men(20 to 2, 0 to 13), 4, 3); assertEquals(setOf(BackStep(12, 8, 4)), Backgammon.legal(t).toSet())
        // Doubles: as many of the four as possible.
        val d = at(men(13 to 1, 0 to 14), men(16 to 2, 0 to 13), 2, 2, 2, 2); assertEquals(setOf(BackStep(13, 11, 2)), Backgammon.legal(d).toSet()); val d2 = Backgammon.step(d, BackStep(13, 11, 2)); assertTrue(Backgammon.done(d2), "the way on is closed after one step")
    }
    @Test fun bearingOff() {
        val s = at(men(6 to 1, 4 to 2, 0 to 12), men(1 to 15), 5, 3); val l = Backgammon.legal(s); assertTrue(l.none { it.to == 0 }, "a man on 6 is behind, so 5 may not bear off from 4")
        val t = at(men(4 to 2, 0 to 13), men(1 to 15), 6, 5); var n = Backgammon.step(t, Backgammon.legal(t).first()); assertEquals(14, n.men[0][0]); n = Backgammon.step(n, Backgammon.legal(n).first()); assertEquals(0, n.winner); assertEquals(2, n.kind); assertEquals(2, n.tally.you)
        val out = at(men(7 to 1, 1 to 14), men(1 to 15), 1, 1, 1, 1); assertTrue(Backgammon.legal(out).none { it.to == 0 })
    }
    @Test fun undoAndCube() {
        var s = Backgammon.new(1, 7, cube = true); if (s.turn == 1) s = s.copy(turn = 0); val a = Backgammon.step(s, Backgammon.legal(s).first()); assertEquals(s.men, Backgammon.undo(a).men); assertEquals(s.dice, Backgammon.undo(a).dice); assertEquals(0, Backgammon.undo(a).helps)
        var n = a; while (!Backgammon.done(n)) n = Backgammon.step(n, Backgammon.legal(n).first()); n = Backgammon.finish(n); assertEquals(1, n.turn); assertTrue(Backgammon.canDouble(n)); val o = Backgammon.double(n); val k = Backgammon.answer(o, true); assertEquals(2, k.cube); assertEquals(0, k.owner); assertFalse(Backgammon.canDouble(k)); val no = Backgammon.answer(o, false); assertEquals(1, no.winner); assertEquals(1, no.tally.they)
        assertEquals(n, GameSaveJson.decodeFromString(BackState.serializer(), GameSaveJson.encodeToString(BackState.serializer(), n)))
    }
    private fun play(seed: Int, a: Int, b: Int): BackState {
        var s = Backgammon.new(1, seed); var n = 0
        while (s.winner < 0) {
            assertTrue(n++ < 2000, "never ends"); if (s.thrown.isEmpty()) s = Backgammon.roll(s); val steps = Backgammon.think(s, if (s.turn == 0) a else b)
            for (st in steps) { assertTrue(st in Backgammon.legal(s), "$st not in ${Backgammon.legal(s)} with ${s.dice}"); s = Backgammon.step(s, st) }
            assertEquals(15, s.men[0].sum()); assertEquals(15, s.men[1].sum()); if (s.winner < 0) { assertTrue(Backgammon.done(s), "numbers left over: ${s.dice} ${Backgammon.legal(s)}"); s = Backgammon.finish(s) }
        }
        return s
    }
    @Test fun levelsRiseGently() {
        for ((lo, hi) in listOf(1 to 5, 5 to 11, 11 to 20)) { val n = 120; val w = (1..n).count { if (it % 2 == 0) play(it, hi, lo).winner == 0 else play(it, lo, hi).winner == 1 }; println("level $hi wins $w of $n against level $lo"); assertTrue(w > n / 2) }
        for (level in listOf(1, 4, 10)) { val w = (1..100).count { play(it, 12, level).winner == 0 }; println("a fair player (12) wins $w of 100 against level $level") }
        val n = 24; val w = (1..n).count { if (it % 2 == 0) play(it, 30, 14).winner == 0 else play(it, 14, 30).winner == 1 }; println("level 30 wins $w of $n against level 14")
        val t = System.nanoTime(); repeat(5) { Backgammon.think(Backgammon.new(40, it + 3), 40) }; println("level 40 answers in ${(System.nanoTime() - t) / 5_000_000} ms")
        // Is the guess of the winning chance any good?
        val buckets = Array(5) { IntArray(2) }; for (i in 1..150) { var s = Backgammon.new(1, i * 31); val seen = ArrayList<Pair<Float, Int>>(); while (s.winner < 0) { if (s.thrown.isEmpty()) { seen += Backgammon.chance(s) to s.turn; s = Backgammon.roll(s) }; for (st in Backgammon.think(s, 14)) s = Backgammon.step(s, st); if (s.winner < 0) s = Backgammon.finish(s) }; for ((c, side) in seen) { val b = (c * 5).toInt().coerceIn(0, 4); buckets[b][0]++; if (side == s.winner) buckets[b][1]++ } }
        println("chance guess: " + buckets.mapIndexed { i, b -> "${i * 20}-${i * 20 + 20}%: ${if (b[0] > 0) b[1] * 100 / b[0] else 0}% of ${b[0]}" })
    }
}
