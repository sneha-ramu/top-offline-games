package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class MillTest {
    private val c = Mill::code
    private fun moving(light: List<Int>, dark: List<Int>, turn: Int = 1) = MillBoard().apply { for (p in light) cells[p] = 1; for (p in dark) cells[p] = 2; hand[1] = 0; hand[2] = 0; onBoard[1] = light.size; onBoard[2] = dark.size; this.turn = turn }

    @Test fun boardShape() {
        assertEquals(16, Mill.Lines.size); assertEquals(32, Mill.Near.sumOf { it.size } / 2, "32 lines between points")
        assertEquals(setOf(1, 7), Mill.Near[0].toSet()); assertEquals(setOf(0, 2, 9), Mill.Near[1].toSet()); assertEquals(setOf(8, 10, 1, 17), Mill.Near[9].toSet())
    }

    @Test fun millsTakeAndRules() {
        // Light builds 0-1-2 while placing and must take a dark piece.
        var st = listOf(c(-1, 0, -1), c(-1, 8, -1), c(-1, 1, -1), c(-1, 16, -1)).fold(MillState(5)) { s, m -> Mill.play(s, m) }
        val b = Mill.board(st); assertEquals(4, st.moves.size); assertTrue(Mill.closes(b, -1, 2)); assertTrue(Mill.moves(b).none { it == c(-1, 2, -1) }, "closing a mill must take")
        st = Mill.play(st, c(-1, 2, 8)); val after = Mill.board(st); assertEquals(0, after.cells[8]); assertEquals(1, after.onBoard[2]); assertEquals(7, after.hand[2]); assertEquals(6, after.hand[1])
        // A piece in a mill is safe while others are free; when all are in mills any may go.
        assertEquals(listOf(12), Mill.takeable(moving(listOf(9, 17), listOf(0, 1, 2, 12)).cells, 2))
        assertEquals(listOf(0, 1, 2), Mill.takeable(moving(listOf(9, 17), listOf(0, 1, 2)).cells, 2))
        // Moving: one step along a line; with three pieces a side flies.
        val slide = moving(listOf(9, 3, 13, 20), listOf(5, 6, 7, 23)); assertEquals(setOf(8, 10, 1, 17), Mill.targets(slide, 9).toSet())
        val fly = moving(listOf(9, 3, 13), listOf(5, 6, 7, 23)); assertEquals(17, Mill.targets(fly, 9).size, "three pieces fly anywhere")
        // Two pieces left loses; a side with no move loses.
        assertEquals(2, Mill.result(moving(listOf(0, 5), listOf(10, 11, 12))))
        assertEquals(2, Mill.result(moving(listOf(0, 2, 4, 6), listOf(1, 3, 5, 7))))
        assertEquals(0, Mill.result(moving(listOf(0, 2, 4, 6, 9), listOf(1, 3, 5, 7))))
    }

    @Test fun undoAndSave() {
        var st = Mill.new(1, 4); repeat(6) { st = Mill.play(st, Mill.think(st, 3)) }
        assertEquals(4, Mill.undo(st).moves.size); assertTrue(Mill.canUndo(st))
        assertEquals(st, GameSaveJson.decodeFromString(MillState.serializer(), GameSaveJson.encodeToString(MillState.serializer(), st)))
        assertSame(st, Mill.play(st, c(-1, Mill.to(st.moves[0]), -1)), "an occupied point changes nothing")
    }

    private fun game(seed: Int, light: Int, dark: Int): Int {
        var st = Mill.new(1, seed); var guard = 0
        while (!Mill.over(st) && guard++ < 500) { val m = Mill.think(st, if (Mill.board(st).turn == 1) light else dark); assertTrue(m in Mill.moves(Mill.board(st))); st = Mill.play(st, m) }
        return Mill.result(st).let { if (it == 0) 3 else it }
    }

    @Test fun levelsRise() {
        SearchClock.patience = 2f
        for ((low, high, games) in listOf(Triple(1, 3, 10), Triple(3, 6, 10), Triple(6, 10, 8), Triple(10, 16, 6))) {
            var wins = 0; var losses = 0
            for (i in 1..games) { val highLight = i % 2 == 0; val r = game(400 + i * 13 + low, if (highLight) high else low, if (highLight) low else high); if (r != 3) { if ((r == 1) == highLight) wins++ else losses++ } }
            println("level $high against level $low: $wins wins, $losses losses, ${games - wins - losses} draws"); assertTrue(wins > losses, "level $high against $low")
        }
        val mid = (1..10).fold(Mill.new(1, 9)) { st, _ -> Mill.play(st, Mill.think(st, 5)) }
        for (lv in listOf(1, 8, 16, 24)) { val t = System.nanoTime(); Mill.think(mid, lv); println("level $lv answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
}

/** Opens Mill on pretend screens and takes pictures (SHOTS=dir). */
class MillScreenTest {
    private val g = GameCatalog500.byId("gomoku_five_stones")!!.copy(id = "nine_mens_morris", title = "Mill", subtitle = "Three in a row takes a piece")
    private fun json(s: MillState) = GameSaveJson.encodeToString(MillState.serializer(), s)
    private fun GameScreen.point(p: Int): Offset { val r = duelBoard("Mill board"); val m = com.topgames.ui.games.MillSpace(r.width).at(p); return Offset(r.left + m.x, r.top + m.y) }
    private val middle by lazy { (1..22).fold(Mill.new(5, 7)) { st, _ -> Mill.play(st, Mill.think(st, 6)) } }

    @Test fun start() = GameScreen("mill", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.duelTap(s.point(9)); s.wait(120); s.shot("placing"); s.wait(500); s.shot("placed"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("mill", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(800); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("mill", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(700); it.shot("desk") }
        GameScreen("mill", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(700); it.shot("side") }; GameScreen("mill", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(700); it.shot("small") }
    }
    @Test fun guide() = GameScreen("mill", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun takeAPiece() {
        val st = listOf(Mill.code(-1, 0), Mill.code(-1, 8), Mill.code(-1, 1), Mill.code(-1, 16)).fold(MillState(1)) { s, m -> Mill.play(s, m) }
        GameScreen("mill", g, level = 1, save = json(st)).use { s -> s.wait(700); s.duelTap(s.point(2)); s.wait(500); s.shot("take_a_piece"); s.duelTap(s.point(8)); s.wait(300); s.shot("taking"); s.wait(1200); s.shot("taken") }
    }
    @Test fun winTheLevel() {
        // A strong light against a beginner, stopped where light's next turn takes dark down to two.
        var st = Mill.new(1, 11); var win = -1
        for (i in 0 until 400) { val b = Mill.board(st); if (Mill.result(b) != 0) break
            if (b.turn == 1) { val m = Mill.moves(b).firstOrNull { Mill.take(it) >= 0 && b.left(2) == 3 }; if (m != null) { win = m; break } }
            st = Mill.play(st, Mill.think(st, if (b.turn == 1) 12 else 1)) }
        assertTrue(win >= 0, "found a winning turn")
        GameScreen("mill", g, level = 1, save = json(st)).use { s -> s.wait(800); s.shot("last_turn")
            if (Mill.from(win) >= 0) { s.duelTap(s.point(Mill.from(win))); s.wait(250) }
            s.duelTap(s.point(Mill.to(win))); s.wait(400); s.duelTap(s.point(Mill.take(win))); s.wait(1200); s.shot("won"); s.wait(3000); assertEquals(2, s.store.statsFor(g).currentLevel)
        }
    }

    @Test fun clumsyFinger() {
        for ((n, wide) in listOf(false, true).withIndex()) GameScreen("mill", g, dark = n == 1, w = if (wide) 1100 else 400, h = if (wide) 700 else 860, density = 1f, level = 1).use { s ->
            val r = kotlin.random.Random(19 + n); repeat(140) { val x = r.nextFloat() * .94f + .03f; val y = r.nextFloat() * .8f + .16f; if (r.nextInt(3) == 0) s.drag(x, y, r.nextFloat() * .9f + .05f, r.nextFloat() * .78f + .18f, 120) else s.tap(x, y); s.wait(40) }
            s.wait(1500); s.shot("clumsy")
        }
    }
}
