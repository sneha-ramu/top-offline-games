package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class TripeaksTest {
    private fun way(s: TripeaksState): List<Int> { val k = TripeaksSolver(2_000_000); assertTrue(k.solve(s), "level ${s.level} deal ${s.deal} cannot be won without the wild card"); return k.moves }
    private fun solved(s: TripeaksState, part: Float): TripeaksState { val w = way(s); var n = s; for (m in w.take((w.size * part).toInt())) n = Tripeaks.play(n, m); return n }
    /** Plays what fits, else turns a card, like somebody in a hurry. Wild card when nothing else is left. */
    private fun hasty(s0: TripeaksState, r: Random): Boolean { var s = s0; while (!Tripeaks.won(s)) { val fit = (0..27).filter { Tripeaks.allowed(s, it) }; s = Tripeaks.play(s, if (fit.isNotEmpty()) fit[r.nextInt(fit.size)] else if (Tripeaks.allowed(s, Tripeaks.TURN)) Tripeaks.TURN else if (Tripeaks.allowed(s, Tripeaks.WILD)) Tripeaks.WILD else return false) }; return true }

    @Test fun rules() {
        val k = Cards.of(13, 0); val a = Cards.of(1, 1); val q = Cards.of(12, 2); val two = Cards.of(2, 0); assertTrue(Tripeaks.fits(k, a), "king and ace"); assertTrue(Tripeaks.fits(k, q)); assertFalse(Tripeaks.fits(k, two)); assertFalse(Tripeaks.fits(k, k)); assertTrue(Tripeaks.fits(Card(Tripeaks.WILD_ID), two))
        val s = Tripeaks.new(1); assertEquals(28, s.left); assertEquals(52, (s.peaks + s.stock + s.waste).toSet().size); assertEquals((18..27).toList(), (0..27).filter { Tripeaks.open(s, it) }, "only the bottom row lies free")
        var t = s; var streak = 0; for (m in way(s)) { val b = t; t = Tripeaks.play(t, m); if (m >= 0) { streak++; assertTrue(t.score > b.score); assertEquals(streak, t.streak) } else { streak = 0; assertEquals(0, t.streak) }; assertEquals(b.copy(undos = b.undos + 1), Tripeaks.undo(t), "undo gives everything back") }
        assertTrue(Tripeaks.won(t)); assertTrue(t.longest >= 2); assertEquals(t, GameSaveJson.decodeFromString(TripeaksState.serializer(), GameSaveJson.encodeToString(TripeaksState.serializer(), t)))
        var e = s.copy(wilds = 0, waste = s.stock + s.waste, stock = emptyList()); while (!Tripeaks.stuck(e)) e = Tripeaks.play(e, ((0..27) + Tripeaks.WILD).first { Tripeaks.allowed(e, it) }); val more = Tripeaks.play(e, Tripeaks.EXTRA); assertEquals(5, more.stock.size); assertEquals(1, more.extras)
    }

    @Test fun everyDealCanBeWon() {
        val deals = (1..400).map { Tripeaks.new(it) } + (1..40).map { Tripeaks.new(1, true, it * 613) }
        deals.parallelStream().forEach { s -> var n = s; for (m in way(s)) { assertTrue(Tripeaks.allowed(n, m), "level ${s.level}: $m"); n = Tripeaks.play(n, m) }; assertTrue(Tripeaks.won(n)) }
    }

    @Test fun levelsStartEasy() { for (level in listOf(1, 2, 3, 5, 8, 12, 20, 40, 80)) { val n = (1..60).count { hasty(Tripeaks.new(level), Random(it)) }; println("level $level: a hasty player wins $n of 60"); if (level < 4) assertTrue(n >= 30) } }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..20) {
            var s = Tripeaks.new(1, true, deal * 31); var asked = 0; val r = Random(deal); repeat(10) { val fit = (-1..27).filter { Tripeaks.allowed(s, it) }; s = Tripeaks.play(s, fit[r.nextInt(fit.size)]) }
            var line = emptyList<Int>(); while (!Tripeaks.won(s) && asked++ < 200) {
                if (line.isEmpty()) { val h = TripeaksHints.help(s); if (h.line.isEmpty()) { assertTrue(h.back > 0 || Tripeaks.stuck(s), "deal $deal"); if (h.back > 0) repeat(h.back) { s = Tripeaks.undo(s) } else s = Tripeaks.play(s, Tripeaks.EXTRA); continue }; line = h.line }
                assertTrue(Tripeaks.allowed(s, line.first())); s = Tripeaks.play(s, line.first()); line = line.drop(1)
            }
            assertTrue(Tripeaks.won(s), "deal $deal after $asked hints")
        }
    }

    private val game = GameCatalog500.byId("tripeaks_solitaire")!!
    private fun json(s: TripeaksState) = GameSaveJson.encodeToString(TripeaksState.serializer(), s)

    @Test fun pictures() {
        GameScreen("peak", game, false).use { it.wait(500); it.shot("deal"); it.wait(2600); it.shot("start") }
        GameScreen("peak", game, false, level = 5, save = json(solved(Tripeaks.new(5), .5f))).use { it.wait(800); it.shot("mid"); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(250); it.wait(50); it.shot("hint$i") } }
        GameScreen("peak", game, true, level = 8, save = json(solved(Tripeaks.new(8), .8f))).use { it.wait(800); it.shot("late") }
        var e = Tripeaks.new(4).let { it.copy(wilds = 0, waste = it.stock + it.waste, stock = emptyList()) }; while (!Tripeaks.stuck(e)) e = Tripeaks.play(e, ((0..27) + Tripeaks.WILD).first { Tripeaks.allowed(e, it) }); GameScreen("peak", game, false, level = 4, save = json(e)).use { it.wait(2200); it.shot("stuck") }
        GameScreen("peak", game, true, level = 3, save = json(solved(Tripeaks.new(3), 1f))).use { it.wait(900); it.shot("win1"); it.wait(900); it.shot("win2") }
        GameScreen("peak", game, false, 1280, 800, 1f, endless = true, save = json(solved(Tripeaks.new(1, true, 5), .4f))).use { it.wait(800); it.shot("desk") }
        GameScreen("peak", game, true, 2340, 1080, 2.75f, level = 5, save = json(solved(Tripeaks.new(5), .4f))).use { it.wait(800); it.shot("side") }
        GameScreen("peak", game, false, 720, 1280, 2.1f, endless = true, save = json(solved(Tripeaks.new(1, true, 9), .3f))).use { it.wait(800); it.shot("small") }
        GameScreen("peak", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1500); g.shot("guide$i") } }
    }
}
