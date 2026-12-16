package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class FreecellTest {
    private fun way(s: FreecellState): List<FreecellMove> { val k = FreecellSolver(); if (k.solve(s)) return k.moves; val b = FreecellSolver(400_000); assertTrue(b.solve(s), "level ${s.level} deal ${s.deal}"); return b.moves }
    private fun solved(s: FreecellState, part: Float): FreecellState { val w = way(s); var n = s; for (m in w.take((w.size * part).toInt())) n = Freecell.play(n, m); return n }
    private fun col(t: String) = if (t.isEmpty()) emptyList() else Cards.list(t)

    @Test fun rules() {
        val s = FreecellState(1, columns = listOf(col("KS QH JS TH 9S"), col("KD"), col("QD"), col("AS"), col("2H"), col("3C"), col("4C"), col("5C")))
        assertEquals(5, Freecell.run(s, 0)); assertEquals(5, Freecell.most(s, 9), "four free cells carry five cards")
        val full = s.copy(cells = listOf(Cards.list("6C")[0], Cards.list("7C")[0], null, null)); assertEquals(3, Freecell.most(full, 9)); val gap = full.copy(columns = full.columns.toMutableList().also { it[7] = emptyList() })
        assertEquals(6, Freecell.most(gap, 9), "one empty column doubles it"); assertEquals(3, Freecell.most(gap, 15), "but not when the cards go into that column")
        assertTrue(Freecell.allowed(gap, FreecellMove(8, 3, 15))); assertFalse(Freecell.allowed(gap, FreecellMove(8, 4, 15)), "too many for the room left")
        assertTrue(Freecell.allowed(s, FreecellMove(8, 3, 10)), "JS onto QD"); assertFalse(Freecell.allowed(s, FreecellMove(8, 2, 10))); assertFalse(Freecell.allowed(s, FreecellMove(8, 6, 10)))
        val home = (4..7).first { Freecell.allowed(s, FreecellMove(11, 1, it)) }; val t = Freecell.play(s, FreecellMove(11, 1, home)); assertEquals(1, t.home); assertTrue(t.columns[3].isEmpty()); assertFalse(Freecell.allowed(t, FreecellMove(12, 1, home)), "2H is not the next spade")
        val b = Freecell.undo(t); assertEquals(s.columns, b.columns); assertEquals(0, b.home); assertEquals(t, GameSaveJson.decodeFromString(FreecellState.serializer(), GameSaveJson.encodeToString(FreecellState.serializer(), t)))
        for (d in 1..40) { val p = Freecell.new(d); assertEquals(52, p.columns.flatten().toSet().size); assertEquals(listOf(7, 7, 7, 7, 6, 6, 6, 6), p.columns.map { it.size }) }
    }

    @Test fun everyDealCanBeWon() {
        val deals = (1..400).map { Freecell.new(it) } + (1..40).map { Freecell.new(1, true, it * 613) }
        deals.parallelStream().forEach { s -> var n = s; for (m in way(s)) { assertTrue(Freecell.allowed(n, m), "level ${s.level}: $m"); n = Freecell.play(n, m) }; assertTrue(Freecell.won(n)) }
    }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..6) {
            var s = Freecell.new(1, true, deal * 31); var asked = 0; var line = emptyList<FreecellMove>(); var slow = 0L; val r = kotlin.random.Random(deal)
            repeat(14) { val all = (0..15).flatMap { a -> (8..15).map { b -> FreecellMove(a, 1, b) } + (0..3).map { b -> FreecellMove(a, 1, b) } }.filter { it.from != it.to && it.from !in 4..7 && Freecell.allowed(s, it) }; if (all.isNotEmpty()) s = Freecell.play(s, all[r.nextInt(all.size)]) }
            while (!Freecell.won(s) && asked++ < 600) {
                if (line.isEmpty()) { val t = System.nanoTime(); val h = FreecellHints.help(s); slow = maxOf(slow, (System.nanoTime() - t) / 1_000_000); if (h.move == null) { assertTrue(h.back > 0, "deal $deal: no way on and no way back"); repeat(h.back) { s = Freecell.undo(s) }; continue }; line = h.line.ifEmpty { listOf(h.move!!) } }
                assertTrue(Freecell.allowed(s, line.first())); s = Freecell.play(s, line.first()); line = line.drop(1)
            }
            println("# deal $deal: $asked hints, slowest $slow ms"); assertTrue(Freecell.won(s), "deal $deal")
        }
    }

    private val game = GameCatalog500.byId("freecell_solitaire")!!
    private fun json(s: FreecellState) = GameSaveJson.encodeToString(FreecellState.serializer(), s)

    @Test fun pictures() {
        GameScreen("free", game, false).use { it.wait(500); it.shot("deal"); it.wait(2600); it.shot("start") }
        GameScreen("free", game, false, level = 5, save = json(solved(Freecell.new(5), .5f))).use { it.wait(800); it.shot("mid"); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(250); it.wait(50); it.shot("hint$i") } }
        GameScreen("free", game, true, level = 8, save = json(solved(Freecell.new(8), .7f))).use { it.wait(800); it.shot("late") }
        GameScreen("free", game, true, level = 3, save = json(solved(Freecell.new(3), 1f))).use { it.wait(2700); it.shot("win1"); it.wait(700); it.shot("win2") }
        GameScreen("free", game, false, 1280, 800, 1f, endless = true, save = json(solved(Freecell.new(1, true, 5), .4f))).use { it.wait(800); it.shot("desk") }
        GameScreen("free", game, true, 2340, 1080, 2.75f, level = 5, save = json(solved(Freecell.new(5), .4f))).use { it.wait(800); it.shot("side") }
        GameScreen("free", game, false, 720, 1280, 2.1f, endless = true, save = json(solved(Freecell.new(1, true, 9), .3f))).use { it.wait(800); it.shot("small") }
        GameScreen("free", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1500); g.shot("guide$i") } }
    }
}
