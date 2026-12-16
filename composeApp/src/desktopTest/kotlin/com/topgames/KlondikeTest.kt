package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class KlondikeTest {
    private fun k(level: Int) = Klondike.new(level)

    @Test fun rules() {
        val s = KlondikeState(1, stock = Cards.list("2S 3S 4S 5S"), waste = Cards.list("9H"), homes = listOf(1, 0, 0, 0), columns = listOf(Cards.list("KD QS"), Cards.list("5C TC"), emptyList(), Cards.list("4D 2S"), Cards.list("JH"), Cards.list("KS"), emptyList()), hidden = listOf(0, 1, 0, 1, 0, 0, 0))
        assertTrue(Klondike.allowed(s, KlondikeMove(Klondike.WASTE, 1, Klondike.COLUMN + 1)), "red nine on black ten"); assertTrue(Klondike.allowed(s, KlondikeMove(Klondike.COLUMN + 3, 1, Klondike.HOME)), "two on ace")
        assertTrue(Klondike.allowed(s, KlondikeMove(Klondike.COLUMN, 2, Klondike.COLUMN + 2)), "king to a space"); assertFalse(Klondike.allowed(s, KlondikeMove(Klondike.COLUMN + 4, 1, Klondike.COLUMN + 2)), "jack to a space")
        assertFalse(Klondike.allowed(s, KlondikeMove(Klondike.COLUMN + 1, 2, Klondike.COLUMN + 2)), "face-down card"); assertTrue(Klondike.allowed(s, KlondikeMove(Klondike.COLUMN + 4, 1, Klondike.COLUMN)), "red jack on black queen")
        val t = Klondike.play(s, KlondikeMove(Klondike.COLUMN + 3, 1, Klondike.HOME)); assertEquals(0, t.hidden[3], "the card under it turns over"); assertEquals(2, t.homes[0])
        assertEquals(s.copy(moves = 2, undos = 1), Klondike.undo(t))
        var d = s; repeat(4) { d = Klondike.play(d, Klondike.turn) }; assertEquals("2S", d.waste.last().toString()); d = Klondike.play(d, Klondike.turn); assertEquals(s.stock.size + 1, d.stock.size); assertTrue(d.waste.isEmpty())
        val three = Klondike.play(s.copy(draw = 3), Klondike.turn); assertEquals("9H 5S 4S 3S", three.waste.joinToString(" "))
        assertEquals(d, GameSaveJson.decodeFromString(KlondikeState.serializer(), GameSaveJson.encodeToString(KlondikeState.serializer(), d)))
        val back = Klondike.restart(d); assertEquals(s.columns, back.columns); assertEquals(s.stock, back.stock)
    }

    @Test fun everyDealCanBeWon() {
        // Plays the solver's answer through the real rules, for levels and for endless deals.
        val deals = (1..60).map { Klondike.new(it) } + listOf(75, 120, 333, 1000, 4321).map { Klondike.new(it) } + (1..25).flatMap { listOf(Klondike.new(1, true, 1, it * 977), Klondike.new(1, true, 3, it * 977)) }
        deals.parallelStream().forEach { s ->
            val solver = KlondikeSolver(s.draw, 200_000); assertEquals(KlondikeSolver.Answer.WON, solver.solve(s), "level ${s.level} deal ${s.deal}")
            var now = s; for (m in solver.solution) { assertTrue(Klondike.allowed(now, m), "$m"); now = Klondike.play(now, m) }; assertTrue(Klondike.won(now))
            var u = now; while (u.past.isNotEmpty()) u = Klondike.undo(u); assertEquals(s.columns, u.columns)
        }
        assertEquals(60, (1..60).map { Klondike.new(it).columns }.toSet().size)
    }

    @Test fun levelsStartEasy() {
        for (level in listOf(1, 2, 3, 5, 8, 10, 15, 20, 30, 45, 60, 90)) { val n = (1..40).count { CardDealsMaker.hasty(k(level), Random(it)) }; println("level $level turn ${k(level).draw}: a hasty player wins $n of 40"); if (level < 6) assertTrue(n >= 30) }
    }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..12) {
            var s = Klondike.new(1, true, if (deal % 3 == 0) 3 else 1, deal * 31); val r = Random(deal); var asked = 0; var line = emptyList<KlondikeMove>()
            // Play badly for a while, then only follow hints.
            repeat(40) { val m = KlondikeHints.guess(s); s = Klondike.play(s, if (m == null || r.nextInt(3) == 0) Klondike.turn else m) }
            while (!Klondike.won(s) && asked++ < 500) { if (line.isNotEmpty()) { s = Klondike.play(s, line.first()); line = line.drop(1); continue }; val t = System.nanoTime(); val h = KlondikeHints.help(s); line = h.line.drop(1); val ms = (System.nanoTime() - t) / 1_000_000; if (ms > 700) println("# hint took $ms ms"); s = if (h.move != null) Klondike.play(s, h.move!!) else { var b = s; repeat(h.back) { b = Klondike.undo(b) }; b } }
            assertTrue(Klondike.won(s), "deal $deal after $asked hints")
        }
    }

    private val game = GameCatalog500.byId("klondike_solitaire")!!
    private fun json(s: KlondikeState) = GameSaveJson.encodeToString(KlondikeState.serializer(), s)
    private fun later(level: Int, part: Float, endless: Boolean = false, draw: Int = 1): KlondikeState { var s = if (endless) Klondike.new(level, true, draw, 77) else Klondike.new(level); val k = KlondikeSolver(s.draw, 200_000); k.solve(s); for (m in k.solution.take((k.solution.size * part).toInt())) s = Klondike.play(s, m); return s }

    @Test fun pictures() {
        GameScreen("klon", game, false).use { it.wait(50); it.shot("deal"); it.wait(700); it.shot("deal2"); it.wait(1600); it.shot("start"); it.tap(.9f, .24f); it.shot("turn"); it.wait(500); it.shot("turned") }
        GameScreen("klon", game, false, level = 12, save = json(later(12, .5f))).use { it.wait(500); it.shot("mid"); it.drag(.37f, .50f, .56f, .42f, 200) { it.shot("drag") } ; it.wait(600); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(250); it.wait(50); it.shot("hint$i") } }
        GameScreen("klon", game, true, level = 3, save = json(later(3, .75f))).use { it.wait(500); it.shot("late") }
        GameScreen("klon", game, true, level = 3, save = json(later(3, .999f))).use { it.wait(200); it.shot("nearwin") }
        GameScreen("klon", game, false, level = 3, save = json(later(3, 1f))).use { it.wait(900); it.shot("win1"); it.wait(500); it.shot("win2"); it.wait(2600); it.shot("win3") }
        GameScreen("klon", game, false, 1280, 800, 1f, endless = true, save = json(later(1, .4f, true, 3))).use { it.wait(700); it.shot("desk") }
        GameScreen("klon", game, true, 2340, 1080, 2.75f, level = 5, save = json(later(5, .5f))).use { it.wait(700); it.shot("side") }
        GameScreen("klon", game, false, 720, 1280, 2.1f, endless = true, save = json(later(1, .6f, true, 3))).use { it.wait(700); it.shot("small") }
        GameScreen("klon", game, false, guide = true).use { g -> g.wait(1900); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1900); g.shot("guide$i") } }
    }
}
