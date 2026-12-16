package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.core.games.HiLoPhase.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class HiLoTest {
    private val h = HiLo

    @Test fun oddsAndPays() {
        val s = h.start(h.new(1, false, 7))
        val (hi, same, lo) = h.counts(s); assertEquals(51, hi + same + lo); assertEquals(3, same)
        val c = h.high(s.card!!); assertEquals((14 - c) * 4, hi); assertEquals((c - 2) * 4, lo)
        assertEquals(hi / 51.0, h.chance(s, 1), 1e-9)
        // What a guess pays: 97 parts in 100 of fair, rounded down to hundredths, and always more than one when it can win.
        for (way in listOf(1, -1)) { val p = h.chance(s, way); if (p > 0) { val m = h.pays(s, way); assertTrue(m <= .97 / p + 1e-9 && m > .97 / p - .01, "$m"); if (h.canGuess(s, way)) assertTrue(m > 1.0) } }
        // An ace can only go lower; a two only higher.
        val ace = (1L..400L).map { h.start(h.new(1, false, it)) }.first { it.card!!.rank == 1 }; assertFalse(h.canGuess(ace, 1)); assertTrue(h.canGuess(ace, -1))
        val two = (1L..400L).map { h.start(h.new(1, false, it)) }.first { it.card!!.rank == 2 }; assertFalse(h.canGuess(two, -1)); assertEquals(0.0, h.pays(two, -1))
    }

    @Test fun guessesFollowTheRules() {
        var right = 0; var wrong = 0
        for (seed in 1L..300L) {
            var s = h.start(h.new(30, true, seed)); val stake = s.stake; assertEquals(h.START - stake, s.chips)
            repeat(6) {
                if (s.phase != RUN) return@repeat
                val way = h.advice(s); val before = h.high(s.card!!); val m = h.pays(s, way); val pot = s.pot; val next = h.left(s).first()
                val t = h.guess(s, way)
                val ok = if (way > 0) h.high(next) > before else h.high(next) < before
                if (ok) { right++; assertEquals(RUN, t.phase); assertEquals(next, t.card); assertEquals(s.streak + 1, t.streak); assertTrue(t.pot >= pot && t.pot.toDouble() <= stake * s.mult * m + 1e-6); assertEquals(t.ladder.size, t.streak) }
                else { wrong++; assertEquals(LOST, t.phase); assertEquals(0, t.pot); assertEquals(s.chips, t.chips) }
                s = t
            }
        }
        assertTrue(right > 0 && wrong > 0)
        // Equal ranks lose.
        val tie = (1L..5000L).asSequence().map { h.start(h.new(1, true, it)) }.first { h.high(h.left(it).first()) == h.high(it.card!!) }
        assertEquals(LOST, h.guess(tie, 1).phase.let { if (h.canGuess(tie, 1)) it else LOST }); assertEquals(LOST, h.guess(tie, -1).phase.let { if (h.canGuess(tie, -1)) it else LOST })
    }

    @Test fun cashSkipLoanAndPack() {
        var s = h.start(h.new(50, true, 3)); assertFalse(h.canCash(s))
        repeat(2) { s = h.skip(s) }; assertEquals(2, s.skips); assertFalse(h.canSkip(s)); assertSame(s, h.skip(s))
        // A run that wins one guess can be cashed in.
        val won = (1L..500L).asSequence().map { h.start(h.new(50, true, it)) }.map { h.guess(it, h.advice(it)) }.first { it.phase == RUN }
        val cashed = h.cash(won); assertEquals(CASHED, cashed.phase); assertEquals(won.chips + won.pot, cashed.chips); assertTrue(h.canStart(cashed))
        // Broke: the house lends more. Poor: the stake shrinks to what is there.
        val broke = h.start(h.new(1, false, 9).copy(chips = 0, phase = LOST)); assertEquals(1, broke.loans); assertEquals(RUN, broke.phase)
        val poor = h.start(h.new(1, false, 9).copy(chips = 30, stake = 100)); assertEquals(25, poor.stake); assertEquals(5, poor.chips)
        // Through many packs: every pack holds each card once, and the card on the table is never dealt again straight away.
        var t = h.start(h.new(1, true, 11)); val seen = mutableListOf(t.card!!)
        repeat(200) { t = h.skip(t.copy(skips = 0)); seen += t.card!! }
        for (i in 1 until seen.size) assertNotEquals(seen[i - 1], seen[i])
        assertEquals(52, seen.take(52).toSet().size)
        assertTrue(t.shoe >= 3)
        // Saved and loaded, the same card comes next.
        val back = GameSaveJson.decodeFromString(HiLoState.serializer(), GameSaveJson.encodeToString(HiLoState.serializer(), t)); assertEquals(h.left(t), h.left(back))
    }

    @Test fun levelsCanBeWon() {
        for (lv in 1..200) assertTrue(h.goal(lv + 1) >= h.goal(lv)); assertEquals(3, h.goal(1)); assertTrue(h.goal(100) in 10..13)
        // A player who takes the likelier way reaches the goal, and the run cashes itself in.
        for (lv in listOf(1, 5, 20, 60)) {
            var s = h.new(lv, false, lv * 17L); var runs = 0
            while (!h.reached(s) && runs < 5000) { s = h.start(s); runs++; while (s.phase == RUN) s = if (h.canGuess(s, h.advice(s))) h.guess(s, h.advice(s)) else h.skip(s).let { if (it === s) h.cash(s).let { c -> if (c === s) s.copy(phase = LOST) else c } else it } }
            assertTrue(h.reached(s), "level $lv"); assertEquals(CASHED, s.phase); assertEquals(h.goal(lv), s.streak)
            println("level $lv goal ${h.goal(lv)}: reached after $runs runs, loans ${s.loans}")
        }
        // Over many runs the game returns a little under what is staked.
        var s = h.new(1, true, 5); var staked = 0L; var back = 0L
        repeat(60000) { s = h.start(s.copy(chips = 10000)); staked += s.stake; var g = 0; while (s.phase == RUN && g < 2) { if (h.canGuess(s, h.advice(s))) { s = h.guess(s, h.advice(s)); g++ } else s = h.skip(s.copy(skips = 0)) }; if (s.phase == RUN) { back += s.pot; s = h.cash(s) } }
        val ret = back * 100.0 / staked; println("# two guesses then take: back $ret percent"); assertTrue(ret in 90.0..99.5, "$ret")
    }

    private val game = GameCatalog500.byId("hilo_card_streak")!!
    private fun json(s: HiLoState) = GameSaveJson.encodeToString(HiLoState.serializer(), s)
    private fun streak(n: Int, level: Int = 1, endless: Boolean = false): HiLoState { for (seed in 1L..20000L) { var s = h.start(h.new(level, endless, seed)); repeat(n) { if (s.phase == RUN && h.canGuess(s, h.advice(s))) s = h.guess(s, h.advice(s)) }; if (s.phase == RUN && s.streak == n) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("hilo", game, false).use { it.wait(900); it.shot("start") }
        val two = streak(2, level = 5)
        GameScreen("hilo", game, false, level = 5, save = json(two)).use { it.wait(900); it.shot("run"); it.tap(.13f, .95f); it.wait(300); it.shot("hint") }
        GameScreen("hilo", game, true, level = 5, save = json(two)).use { it.wait(900); it.shot("dark"); it.tap(.27f, .865f); it.wait(1400); it.shot("guessed") }
        val lost = (1L..2000L).asSequence().map { h.start(h.new(1, false, it)) }.map { h.guess(it, h.advice(it)) }.first { it.phase == LOST }
        GameScreen("hilo", game, false, save = json(lost)).use { it.wait(1200); it.shot("lost") }
        GameScreen("hilo", game, false, 1280, 800, 1f, endless = true, save = json(streak(4, endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("hilo", game, true, 2340, 1080, 2.75f, level = 5, save = json(two)).use { it.wait(900); it.shot("side") }
        GameScreen("hilo", game, false, 720, 1280, 2.1f, level = 5, save = json(two)).use { it.wait(900); it.shot("small") }
        GameScreen("hilo", game, false, guide = true).use { g -> g.wait(1800); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1800); g.shot("guide$i") } }
    }
}
