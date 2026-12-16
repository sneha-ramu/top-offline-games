package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class ClockPatienceTest {
    private fun end(s0: ClockPatienceState): ClockPatienceState { var s = s0; while (!ClockPatience.over(s)) s = ClockPatience.place(s); return s }

    @Test fun rules() {
        val s = ClockPatience.from(Cards.deck()); assertEquals(13, s.piles.size); assertEquals(List(12) { 4 } + 3, s.piles.map { it.size }); assertNotNull(s.hand); assertEquals(ClockPatience.KINGS, s.from)
        assertEquals(52, (s.piles.flatten() + s.hand!!).toSet().size)
        val c = s.hand!!; val t = ClockPatience.place(s); assertEquals(listOf(c), t.placed[ClockPatience.home(c)]); assertEquals(ClockPatience.home(c), t.from, "the next card comes from the pile just tucked under")
        assertEquals(0, ClockPatience.home(Cards.of("AS"))); assertEquals(11, ClockPatience.home(Cards.of("QH"))); assertEquals(ClockPatience.KINGS, ClockPatience.home(Cards.of("KD")))
        assertEquals(t, GameSaveJson.decodeFromString(ClockPatienceState.serializer(), GameSaveJson.encodeToString(ClockPatienceState.serializer(), t)))
    }

    /** Every game ends on the fourth king, every placed card sits under its own hour, and about one deal in thirteen goes all the way. */
    @Test fun theClockAlwaysStopsOnAKing() {
        var full = 0; var sum = 0
        for (seed in 1..3000) {
            val e = end(ClockPatience.from(Cards.shuffled(Cards.deck(), seed.toLong()))); assertEquals(4, e.kings, "seed $seed")
            e.placed.forEachIndexed { p, cards -> assertTrue(cards.all { ClockPatience.home(it) == p }) }
            if (ClockPatience.full(e)) full++; sum += e.up
        }
        println("# clock: $full of 3000 full clocks; ${sum / 3000} cards on average")
        assertTrue(full in 150..330)
    }

    @Test fun levelsReachTheirGoal() {
        for (level in (1..60) + listOf(100, 500, 2000)) { val s = ClockPatience.new(level); assertEquals(ClockPatience.goalFor(level), s.goal); val e = end(s); assertTrue(e.up >= s.goal, "level $level"); assertEquals(s, ClockPatience.new(level)) }
        val fulls = (1..200).count { ClockPatience.full(end(ClockPatience.new(it + 40))) }; println("# clock: $fulls of 200 goal-40 levels are full clocks"); assertTrue(fulls in 10..120)
        assertEquals(14, ClockPatience.goalFor(1)); assertEquals(40, ClockPatience.goalFor(80))
    }

    private val game get() = (GameCatalog500.byId("clock_solitaire") ?: GameCatalog500.byId("tripeaks_solitaire")!!).copy(id = "clock_solitaire", title = "Clock Patience", subtitle = "Round the hours before the fourth king")
    private fun json(s: ClockPatienceState) = GameSaveJson.encodeToString(ClockPatienceState.serializer(), s)
    private fun after(s0: ClockPatienceState, n: Int): ClockPatienceState { var s = s0; repeat(n) { if (!ClockPatience.over(s)) s = ClockPatience.place(s) }; return s }
    private fun fullDeal(): ClockPatienceState = (1..400).map { ClockPatience.new(30, false, it + 40) }.first { ClockPatience.full(end(it)) }

    @Test fun pictures() {
        GameScreen("clk", game, false).use { it.wait(60); it.shot("deal"); it.wait(2400); it.shot("start"); it.tap(.5f, .5f); it.wait(500); it.shot("placed") }
        GameScreen("clk", game, false, level = 6, save = json(after(ClockPatience.new(6), 20))).use { it.wait(700); it.shot("mid"); it.tap(.37f, .95f); it.wait(400); it.shot("hour") }
        GameScreen("clk", game, true, level = 30, save = json(after(fullDeal(), 47))).use { it.wait(700); it.shot("late") }
        GameScreen("clk", game, false, level = 30, save = json(after(fullDeal(), 51))).use { it.wait(400); it.tap(.5f, .5f); it.wait(1300); it.shot("full1"); it.wait(900); it.shot("full2") }
        GameScreen("clk", game, false, 1280, 800, 1f, endless = true, save = json(after(ClockPatience.new(1, true, 9), 26))).use { it.wait(700); it.shot("desk") }
        GameScreen("clk", game, true, 2340, 1080, 2.75f, level = 5, save = json(after(ClockPatience.new(5), 12))).use { it.wait(700); it.shot("side") }
        GameScreen("clk", game, false, 720, 1280, 2.1f, level = 2, save = json(after(ClockPatience.new(2), 9))).use { it.wait(700); it.shot("small") }
        GameScreen("clk", game, false, guide = true).use { g -> g.wait(1900); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1900); g.shot("guide$i") } }
    }
}
