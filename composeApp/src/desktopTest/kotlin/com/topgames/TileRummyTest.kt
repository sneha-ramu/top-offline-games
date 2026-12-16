package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class TileRummyTest {
    /** Tiles by name: R5 is a red five, B, O and K are blue, orange and black, J a joker. A second copy gets a quote, as R5'. */
    private fun t(s: String): List<Int> { var j = 104; return s.split(" ").map { w -> if (w == "J") j++ else { val c = "RBOK".indexOf(w[0]); val n = w.drop(1).trimEnd('\'').toInt(); (if (w.endsWith("'")) 52 else 0) + c * 13 + n - 1 } } }

    @Test fun sets() {
        assertEquals(15, Tiles.value(t("R4 R5 R6"))); assertEquals(27, Tiles.value(t("R9 B9 O9"))); assertEquals(36, Tiles.value(t("R9 B9 O9 K9")))
        assertEquals(-1, Tiles.value(t("R9 R9' B9"))); assertEquals(-1, Tiles.value(t("R4 R5"))); assertEquals(-1, Tiles.value(t("R4 B5 R6"))); assertEquals(-1, Tiles.value(t("R12 R13 R1")))
        assertEquals(15, Tiles.value(t("R4 J R6"))); assertEquals(36, Tiles.value(t("R11 R12 J"))); assertEquals(6, Tiles.value(t("R1 R2 J"))); assertEquals(30, Tiles.value(t("O10 K10 J")))
        assertEquals(t("R4 J R6"), Tiles.sortSet(t("R6 R4 J"))); assertEquals(t("R11 R12 J").toSet(), Tiles.sortSet(t("J R12 R11")).toSet())
    }

    private fun turnWith(rack: List<Int>, table: List<List<Int>>, opened: Boolean): TilesState {
        val used = rack + table.flatten(); val pool = (0 until 106).filter { it !in used }
        return TilesState(1, luck = 1, players = 2, racks = listOf(rack, pool.take(14)), pool = pool.drop(14), table = table, turn = 0, phase = TilesPhase.PLAY, opened = listOf(opened, true),
            startTable = table, startRack = rack, scores = listOf(0, 0), gained = listOf(0, 0), round = 1)
    }

    @Test fun firstSetsAndRearranging() {
        // Under thirty is not enough for the first turn; thirty is.
        var s = turnWith(t("R8 R9 R10 K7 B7 O7 R1"), emptyList(), false)
        for (x in t("R8 R9 R10")) s = Tiles.move(s, x, 0); assertEquals(1, s.table.size); assertTrue(Tiles.problem(s)!!.contains("30"))
        for (x in t("K7 B7 O7")) s = Tiles.move(s, x, 1); assertEquals(2, s.table.size); assertNull(Tiles.problem(s))
        s = Tiles.done(s); assertTrue(s.opened[0]); assertEquals(1, s.turn); assertEquals(t("R1"), s.racks[0])
        // Before your first sets you cannot touch what is on the table.
        val closed = turnWith(t("R8 R10 R11"), listOf(t("R5 R6 R7")), false); assertSame(closed, Tiles.move(closed, t("R5")[0], 1))
        // Once out: break a run to make room. R5 R6 R7 R8 R9 with R7' becomes R5 R6 R7 and R7' R8 R9.
        var o = turnWith(t("R7'"), listOf(t("R5 R6 R7 R8 R9"), t("B2 B3 B4")), true)
        o = Tiles.move(o, t("R8")[0], o.table.size); o = Tiles.move(o, t("R9")[0], 2); o = Tiles.move(o, t("R7'")[0], 2)
        assertNull(Tiles.problem(o), o.table.toString()); o = Tiles.done(o); assertEquals(TilesPhase.OVER, o.phase); assertEquals(0, o.winner); assertTrue(o.gained[0] > 0)
        // Undo puts back the whole turn.
        val u = turnWith(t("R1 R2 R3"), listOf(t("B2 B3 B4")), true); val m = Tiles.move(Tiles.move(u, t("R1")[0], 1), t("B4")[0], 1); assertNotEquals(u.table, m.table); val back = Tiles.undo(m); assertEquals(u.table, back.table); assertEquals(u.racks[0], back.racks[0])
    }

    @Test fun solver() {
        val p = TilesBot.partition(t("R5 R6 R7 R8 R9 R7'"), 5000); assertNotNull(p); assertTrue(p.all { Tiles.valid(it) }); assertEquals(6, p.flatten().size)
        assertNull(TilesBot.partition(t("R5 R6 B9"), 5000))
        val withJoker = TilesBot.partition(t("R5 J R7 B9 O9 K9"), 5000); assertNotNull(withJoker); assertTrue(withJoker.all { Tiles.valid(it) })
        val best = TilesBot.fromRack(t("R1 R2 R3 R4 K7 B7 O7 R7 O13"), 20_000); assertEquals(8, best.flatten().size)
        // A strong computer fits a tile in by breaking a run; a weak one draws.
        val v = TilesView(t("R7'"), listOf(t("R5 R6 R7 R8 R9")), true, listOf(1, 14), 40)
        assertNotNull(TilesBot.turn(v, 1f, CardRandom(1))); assertNull(TilesBot.turn(v, .2f, CardRandom(1)))
    }

    @Test fun computersNeverPeek() {
        val fields = TilesView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet(); assertEquals(setOf("mine", "table", "opened", "counts", "pool"), fields)
    }

    @Test fun roundsEnd() {
        var longest = 0
        for (seed in 1L..30L) for (n in 2..4) { var s = Tiles.deal(Tiles.seat(Tiles.new(5, true, seed * 13 + n), n)); var k = 0
            while (s.phase != TilesPhase.OVER) { s = TilesBot.act(s, .7f, CardRandom(s.step * 3L + seed)); assertEquals(106, (s.racks.flatten() + s.pool + s.table.flatten()).toSet().size); assertTrue(s.table.all { Tiles.valid(it) }); assertTrue(++k < 2000, "seed $seed") }
            longest = maxOf(longest, k) }
        println("# tile rummy: longest round $longest turns")
    }

    @Test fun levels() {
        val n = 16; for (level in listOf(1, 5, 12)) { var w = 0
            for (seed in 1L..n) { var s = Tiles.deal(Tiles.seat(Tiles.new(level, false, seed * 101), Tiles.seats(level))); var k = 0
                while (!Tiles.matchOver(s) && k++ < 5000) s = if (s.phase == TilesPhase.OVER) Tiles.deal(s) else TilesBot.act(s, if (s.turn == 0) 1f else TilesBot.skill(level), CardRandom(s.step * 7L + seed))
                if (Tiles.youWon(s)) w++ }
            println("# level $level (${Tiles.seats(level)} players): a strong player wins $w of $n"); if (level == 1) assertTrue(w > n / 2) }
    }

    private val g = GameCatalog500.byId("tile_rummy_walnut")!!
    private fun json(s: TilesState) = GameSaveJson.encodeToString(TilesState.serializer(), s)
    private fun later(seed: Long, players: Int, test: (TilesState) -> Boolean): TilesState {
        for (q in 0..400) { var s = Tiles.deal(Tiles.seat(Tiles.new(4, false, seed + q), players)); var k = 0; while (s.phase == TilesPhase.PLAY && k++ < 300) { if (test(s)) return s; s = TilesBot.act(s, .7f, CardRandom(s.step * 9L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4, 3) { it.table.size > 3 }; assertEquals(s, GameSaveJson.decodeFromString(TilesState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("tiles", g, false).use { it.wait(900); it.shot("setup"); it.tap(.5f, .58f); it.wait(300); it.shot("deal"); it.wait(2000); it.shot("start") }
        val mid = later(3, 3) { it.turn == 0 && it.table.size >= 4 && it.opened[0] }
        GameScreen("tiles", g, false, level = 4, save = json(mid)).use { it.wait(900); it.shot("mid"); it.tap(.7f, .955f); it.wait(500); it.shot("hint") }
        val wrong = mid.racks[0].first { !Tiles.joker(it) }.let { Tiles.move(Tiles.move(mid, it, mid.table.size), mid.racks[0].last(), mid.table.size) }
        GameScreen("tiles", g, true, level = 4, save = json(wrong)).use { it.wait(900); it.shot("wrong") }
        GameScreen("tiles", g, false, level = 4, save = json(later(5, 4) { it.turn == 0 && it.table.size > 7 })).use { it.wait(900); it.shot("busy") }
        GameScreen("tiles", g, false, 1280, 800, 1f, endless = true, save = json(later(6, 3) { it.turn == 0 && it.table.size >= 3 }.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("tiles", g, true, 2340, 1080, 2.75f, level = 4, save = json(later(7, 2) { it.turn == 0 && it.table.size >= 3 })).use { it.wait(900); it.shot("side") }
        GameScreen("tiles", g, false, 720, 1280, 2.1f, level = 4, save = json(later(8, 4) { it.turn == 0 && it.racks[0].size > 16 })).use { it.wait(900); it.shot("small") }
        GameScreen("tiles", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2200); s.shot("guide$i") } }
    }
}
