package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class GoTest {
    private fun p(x: Int, y: Int, n: Int = 9) = y * n + x
    private fun raw(black: List<Pair<Int, Int>>, white: List<Pair<Int, Int>>, turn: Int) = GoBoard(9).apply { for ((x, y) in black) cells[p(x, y)] = 1; for ((x, y) in white) cells[p(x, y)] = 2; this.turn = turn }

    @Test fun capturesKoAndSuicide() {
        // A white stone with three black neighbours is taken by the fourth; the hole left is then suicide for white.
        val b = raw(listOf(3 to 3, 5 to 3, 4 to 2), listOf(4 to 3), 1)
        assertTrue(b.play(p(4, 4))); assertEquals(0, b.cells[p(4, 3)]); assertEquals(1, b.caught[1]); assertEquals(-1, b.ko)
        assertFalse(b.legal(p(4, 3)), "no suicide"); assertFalse(b.play(p(4, 3))); assertEquals(2, b.turn)
        // Ko: black takes one stone; white may not take straight back, but may after a move elsewhere.
        val k = raw(listOf(3 to 4, 4 to 3, 4 to 5), listOf(6 to 4, 5 to 3, 5 to 5, 4 to 4), 1)
        assertTrue(k.play(p(5, 4))); assertEquals(0, k.cells[p(4, 4)]); assertEquals(p(4, 4), k.ko)
        assertFalse(k.legal(p(4, 4)), "white cannot take back the ko at once"); k.play(p(0, 0)); k.play(p(8, 8)); assertTrue(k.legal(p(4, 4)), "after a move elsewhere it can")
        // The same through the saved game: moves are replayed exactly.
        var s = GoState(5, 9); for (m in listOf(p(3, 3), p(4, 3), p(5, 3), p(0, 8), p(4, 2))) s = Go.play(s, m)
        s = Go.play(s, p(8, 0)); s = Go.play(s, p(4, 4)); val after = Go.board(s); assertEquals(0, after.cells[p(4, 3)]); assertEquals(1, after.caught[1])
        assertEquals(s, Go.play(s, p(4, 3)), "an illegal point changes nothing")
    }

    @Test fun countsArea() {
        // Black owns the left four columns, white the right four; the middle column is shared.
        val n = 9; val raw = GoState(5, n, komi = 6.5f)
        val black = (0 until n).map { 3 to it }; val white = (0 until n).map { 5 to it }
        var s = raw; for (i in 0 until n) { s = Go.play(s, p(black[i].first, black[i].second)); s = Go.play(s, p(white[i].first, white[i].second)) }
        val c = Go.count(s); assertEquals(36f, c.black); assertEquals(36f + 6.5f, c.white); assertEquals(2, c.winner)
        // A lone black stone deep in white's area is dead: marked, it counts for white.
        s = Go.play(s, p(7, 4)); s = Go.play(s, Go.PASS); s = Go.play(s, Go.PASS); assertTrue(s.marking); assertTrue(p(7, 4) in s.dead, "the lone stone is guessed dead")
        assertEquals(36f + 6.5f, Go.count(s).white); val alive = Go.toggleDead(s, p(7, 4)); assertFalse(p(7, 4) in alive.dead)
    }

    @Test fun quickGamesEnd() {
        val rng = Random(3); repeat(200) { val b = GoBoard(if (it % 2 == 0) 9 else 13); GoPlayout.run(b, rng, it % 3 != 0); assertTrue(b.passes >= 2 || b.count >= b.size * 3) }
        val t = System.nanoTime(); repeat(1000) { GoPlayout.run(GoBoard(9), rng, true) }; println("a quick game on 9x9 takes ${(System.nanoTime() - t) / 1000 / 1000} µs")
    }

    private fun game(seed: Int, black: Int, white: Int, n: Int = 9): Int {
        var s = Go.new(1, seed, n); var guard = 0
        while (!s.marking && !s.done) {
            guard++; if (guard > n * n * 3) break
            val who = Go.toMove(s); val m = Go.think(s, if (who == 1) black else white)
            if (m == -2) return 3 - who
            assertTrue(m == Go.PASS || Go.board(s).legal(m)); s = Go.play(s, m)
        }
        if (!s.marking) s = s.copy(dead = Go.guessDead(s))
        return Go.count(s).winner
    }

    @Test fun levelsRise() {
        SearchClock.patience = 3f
        for ((low, high, games) in listOf(Triple(1, 3, 6), Triple(3, 6, 6), Triple(6, 10, 6), Triple(10, 16, 6))) {
            var wins = 0
            for (i in 1..games) { val highBlack = i % 2 == 0; val w = game(100 + i * 7 + low, if (highBlack) high else low, if (highBlack) low else high); if ((w == 1) == highBlack) wins++ }
            println("level $high beats level $low in $wins of $games"); assertTrue(wins * 2 > games, "level $high against $low")
        }
        val mid = Go.new(1, 3).let { var s = it; repeat(16) { s = Go.play(s, Go.think(s, 4)) }; s }
        for (lv in listOf(1, 8, 16, 24)) { val t = System.nanoTime(); Go.think(mid, lv); println("level $lv answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
        val big = Go.new(1, 3, 13); val t = System.nanoTime(); Go.think(big, 16); println("13x13 level 16 answers in ${(System.nanoTime() - t) / 1_000_000} ms")
    }

    @Test fun handicapUndoAndSave() {
        val s = Go.new(1, 5, 9, 3); val b = Go.board(s); assertEquals(3, b.cells.count { it == 1 }); assertEquals(2, b.turn); assertEquals(.5f, s.komi)
        var t = Go.new(1, 5); repeat(5) { t = Go.play(t, Go.think(t, 2)) }; assertEquals(4, Go.undo(t).moves.size)
        assertEquals(t, GameSaveJson.decodeFromString(GoState.serializer(), GameSaveJson.encodeToString(GoState.serializer(), t)))
        // A settled board: when white passes, black (ahead) passes back so the game ends.
        var e = GoState(5, 9, komi = 0f); for (y in 0 until 9) { e = Go.play(e, p(4, y)); e = Go.play(e, p(5, y)) }
        for (m in listOf(p(1, 1), p(7, 1), p(1, 3), p(7, 3), p(1, 5), p(7, 5), p(1, 7), p(7, 7), p(2, 2), Go.PASS)) e = Go.play(e, m)
        assertEquals(1, Go.toMove(e)); assertEquals(Go.PASS, Go.think(e, 12))
        val ended = Go.play(e, Go.PASS); assertTrue(ended.marking); assertEquals(1, Go.count(ended).winner)
    }
}

/** Opens Go on pretend screens and takes pictures (SHOTS=dir). */
class GoScreenTest {
    private val g = GameCatalog500.byId("gomoku_five_stones")!!.copy(id = "go_9x9", title = "Go", subtitle = "Surround more of the board")
    private fun json(s: GoState) = GameSaveJson.encodeToString(GoState.serializer(), s)
    private fun GameScreen.point(p: Int, n: Int = 9): Offset { val r = duelBoard("Go board"); val sp = com.topgames.ui.games.GoSpace(r.width, n); val m = sp.exact(p); return Offset(r.left + m.x, r.top + m.y) }
    private fun playTo(n: Int, size: Int = 9, seed: Int = 4): GoState { var s = Go.new(5, seed, size); repeat(n) { if (!s.marking) s = Go.play(s, Go.think(s, 6).let { if (it == -2) Go.PASS else it }) }; return s }
    private val middle by lazy { playTo(34) }

    @Test fun start() = GameScreen("go", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.duelTap(s.point(40 - 10)); s.wait(100); s.shot("placing"); s.wait(500); s.shot("placed"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("go", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(800); s.shot("middle") } }
    @Test fun big() = GameScreen("go", g, level = 5, save = json(playTo(60, 13).copy(level = 5))).use { s -> s.wait(800); s.shot("big") }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("go", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(700); it.shot("desk") }
        GameScreen("go", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(700); it.shot("side") }; GameScreen("go", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(700); it.shot("small") }
    }
    @Test fun guide() = GameScreen("go", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun countAndWin() {
        // A finished game where black (you) is well ahead: both pass, the count shows, you win the level.
        var e = GoState(1, 9, komi = 6.5f); for (y in 0 until 9) { e = Go.play(e, y * 9 + 5); e = Go.play(e, y * 9 + 7) }
        for (m in listOf(10, 17, 28, 35, 46, 53, 64, 71)) e = Go.play(e, m)
        GameScreen("go", g, level = 1, save = json(e)).use { s -> s.wait(600); s.duelTapText("Pass"); s.wait(4000); s.shot("counting"); s.duelTapText("Count"); s.wait(800); s.shot("counted"); s.wait(4000); assertEquals(2, s.store.statsFor(g).currentLevel) }
    }
    @Test fun clumsyFinger() {
        for ((n, wide) in listOf(false, true).withIndex()) GameScreen("go", g, dark = n == 1, w = if (wide) 1100 else 400, h = if (wide) 700 else 860, density = 1f, level = 1).use { s ->
            val r = Random(9 + n); repeat(140) { val x = r.nextFloat() * .94f + .03f; val y = r.nextFloat() * .8f + .16f; if (r.nextInt(3) == 0) s.drag(x, y, r.nextFloat() * .9f + .05f, r.nextFloat() * .78f + .18f, 120) else s.tap(x, y); s.wait(40) }
            s.wait(1500); s.shot("clumsy")
        }
    }
}
