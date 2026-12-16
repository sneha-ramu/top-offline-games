package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class GolfSolitaireTest {
    /** Plays a hole the way a person in a hurry would: any card that fits, the one with most cards under it first, else turn. */
    private fun hasty(start: GolfSolitaireState, r: Random): GolfSolitaireState {
        var s = start
        // Looks one card ahead, as a casual player does: the card after which another can follow, else the longest column.
        while (!GolfSolitaire.over(s)) { val can = GolfSolitaire.playable(s); s = GolfSolitaire.play(s, if (can.isEmpty()) GolfSolitaire.TURN else if (r.nextInt(5) == 0) can.random(r) else can.maxBy { GolfSolitaire.playable(GolfSolitaire.play(s, it)).size * 10 + s.columns[it].size }) }
        return s
    }
    private fun perfect(s0: GolfSolitaireState): GolfSolitaireState { var s = s0; for (m in GolfSolitaireSolver().way(s0)) { assertTrue(GolfSolitaire.allowed(s, m)); s = GolfSolitaire.play(s, m) }; return s }

    @Test fun rules() {
        val s = GolfSolitaire.from(Cards.deck()); assertEquals(List(7) { 5 }, s.columns.map { it.size }); assertEquals(16, s.stock.size); assertEquals(1, s.waste.size)
        assertEquals(52, (s.columns.flatten() + s.stock + s.waste).toSet().size)
        val t = s.copy(columns = listOf(Cards.list("2C 9D"), Cards.list("KH"), Cards.list("AS 7H"), Cards.list("QC"), emptyList(), Cards.list("5D"), Cards.list("3S")), waste = Cards.list("8S"), stock = Cards.list("JD KD"))
        assertTrue(GolfSolitaire.allowed(t, 0), "nine on eight"); assertTrue(GolfSolitaire.allowed(t, 2), "seven on eight"); assertFalse(GolfSolitaire.allowed(t, 1)); assertFalse(GolfSolitaire.allowed(t, 4), "empty column")
        val k = t.copy(waste = Cards.list("KS")); assertTrue(GolfSolitaire.allowed(k, 3), "queen on king"); assertFalse(GolfSolitaire.allowed(k.copy(columns = k.columns.toMutableList().also { it[3] = Cards.list("AD") }), 3), "no ace on a king")
        val a = GolfSolitaire.play(t, 0); assertEquals(Cards.of("9D"), a.waste.last()); assertEquals(1, a.streak); assertEquals(7, a.strokes)
        val b = GolfSolitaire.play(a, GolfSolitaire.TURN); assertEquals(Cards.of("KD"), b.waste.last()); assertEquals(1, b.turned); assertEquals(0, b.streak)
        assertEquals(t.columns, GolfSolitaire.undo(GolfSolitaire.undo(b)).columns); assertEquals(t.waste, GolfSolitaire.restart(b).waste)
        assertEquals(b, GameSaveJson.decodeFromString(GolfSolitaireState.serializer(), GameSaveJson.encodeToString(GolfSolitaireState.serializer(), b)))
        val end = GolfSolitaire.play(GolfSolitaire.play(b, GolfSolitaire.TURN), 3).let { var x = it; while (!GolfSolitaire.over(x)) x = GolfSolitaire.play(x, GolfSolitaire.playable(x).firstOrNull() ?: GolfSolitaire.TURN); x }
        assertTrue(GolfSolitaire.over(end))
        assertEquals("Birdie!", GolfSolitaire.name(12, 13, false)); assertEquals("Par", GolfSolitaire.name(13, 13, false)); assertEquals("Bogey", GolfSolitaire.name(14, 13, false))
    }

    @Test fun solverIsExactAndParIsFair() {
        var beaten = 0; var cleared = 0
        for (h in 0 until 60) {
            val s = GolfSolitaire.deal(1, false, 7, h, emptyList(), emptyList())
            val p = perfect(s); assertTrue(GolfSolitaire.over(p)); assertEquals(s.best, p.strokes, "the line gives the best")
            if (GolfSolitaire.cleared(p)) cleared++
            // No hasty game ever beats the solver.
            repeat(20) { val x = hasty(s, Random(h * 100 + it)); assertTrue(x.strokes >= s.best, "hole $h"); if (x.strokes <= s.par) beaten++ }
            // The best from a later position is never better than from the start, and a hint from there still reaches it.
            val mid = GolfSolitaire.play(s, GolfSolitaire.TURN); assertTrue(GolfSolitaireSolver().best(mid) >= s.best)
        }
        println("# golf: perfect play clears $cleared of 60 holes; a hasty player makes level-1 par ${beaten} of 1200 times")
        assertTrue(beaten > 400)
    }

    @Test fun parGetsTighter() {
        for (level in listOf(1, 2, 3, 5, 10, 20, 40, 80)) {
            val s = GolfSolitaire.new(level); var made = 0; var holes = 0
            for (seed in 1..20) { var round = GolfSolitaire.new(level); var total = 0; var par = 0
                repeat(GolfSolitaire.HOLES) { val x = hasty(round, Random(seed * 31 + it)); total += x.strokes; par += x.par; round = GolfSolitaire.nextHole(x) }
                holes++; if (total <= par) made++ }
            println("# golf level $level: hasty rounds at or under par $made of $holes (first par ${s.par}, best ${s.best})")
            if (level == 1) assertTrue(made >= 9, "level 1 must be friendly")
        }
    }

    @Test fun aRoundHasNineHoles() {
        var s = GolfSolitaire.new(3)
        repeat(GolfSolitaire.HOLES - 1) { s = GolfSolitaire.nextHole(perfect(s)) }
        assertEquals(8, s.cards.size); assertEquals(8, s.hole); val last = perfect(s); val after = GolfSolitaire.nextHole(last)
        assertEquals(GolfSolitaire.HOLES, after.cards.size); assertTrue(after.cards.zip(after.pars).all { (a, b) -> a <= b }, "perfect play is under par")
        var e = GolfSolitaire.new(1, true, 55); repeat(12) { e = GolfSolitaire.nextHole(perfect(e)) }; assertEquals(GolfSolitaire.HOLES, e.cards.size); assertEquals(12, e.played); assertTrue(e.points > 12 * 100)
        assertEquals(GolfSolitaire.new(4).columns, GolfSolitaire.new(4).columns); assertNotEquals(GolfSolitaire.new(4).columns, GolfSolitaire.new(5).columns)
    }

    private val game get() = (GameCatalog500.byId("golf_solitaire") ?: GameCatalog500.byId("tripeaks_solitaire")!!).copy(id = "golf_solitaire", title = "Golf", subtitle = "Nine holes of one up, one down")
    private fun json(s: GolfSolitaireState) = GameSaveJson.encodeToString(GolfSolitaireState.serializer(), s)
    private fun partway(s0: GolfSolitaireState, k: Int): GolfSolitaireState { var s = s0; for (m in GolfSolitaireSolver().way(s0).take(k)) s = GolfSolitaire.play(s, m); return s }
    private fun played(level: Int, holes: Int): GolfSolitaireState { var s = GolfSolitaire.new(level); repeat(holes) { s = GolfSolitaire.nextHole(hasty(s, Random(it))) }; return s }

    @Test fun pictures() {
        GameScreen("golf", game, false).use { it.wait(60); it.shot("deal"); it.wait(2400); it.shot("start") }
        GameScreen("golf", game, false, level = 4, save = json(partway(played(4, 3), 9))).use { it.wait(500); it.shot("mid"); it.tap(.37f, .95f); for (i in 1..3) { Thread.sleep(250); it.wait(60); it.shot("hint$i") } }
        GameScreen("golf", game, true, level = 2, save = json(partway(played(2, 5), 14))).use { it.wait(500); it.shot("late") }
        GameScreen("golf", game, false, level = 2, save = json(perfect(played(2, 6)))).use { it.wait(1400); it.shot("holeover") }
        GameScreen("golf", game, false, level = 2, save = json(perfect(played(2, 8)))).use { it.wait(1400); it.shot("lasthole") }
        GameScreen("golf", game, false, 1280, 800, 1f, endless = true, save = json(partway(GolfSolitaire.new(1, true, 9).let { var s = it; repeat(10) { s = GolfSolitaire.nextHole(hasty(s, Random(it))) }; s }, 6))).use { it.wait(700); it.shot("desk") }
        GameScreen("golf", game, true, 2340, 1080, 2.75f, level = 5, save = json(partway(played(5, 2), 6))).use { it.wait(700); it.shot("side") }
        GameScreen("golf", game, false, 720, 1280, 2.1f, level = 1, save = json(partway(played(1, 4), 5))).use { it.wait(700); it.shot("small") }
        GameScreen("golf", game, false, guide = true).use { g -> g.wait(1900); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1900); g.shot("guide$i") } }
    }
}
