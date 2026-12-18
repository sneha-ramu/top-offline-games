package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class StarJumpsTest {
    private fun h(x: Int, z: Int) = StarJumps.at(x, -x - z, z)

    @Test fun theStar() {
        assertEquals(121, StarJumps.N); for (k in 0..5) assertEquals(10, StarJumps.Camp[k].size)
        assertEquals(60, StarJumps.Camp.flatten().toSet().size); assertEquals(h(-4, 8), StarJumps.Tip[0])
        for (k in 0..5) assertEquals(StarJumps.Camp[k].map { StarJumps.Holes[it].let { (x, y, z) -> Triple(-x, -y, -z) } }.toSet(), StarJumps.Camp[(k + 3) % 6].map { StarJumps.Holes[it] }.toSet())
        val s = StarJumps.new(1, 3, listOf(1, 2, 2, 2, 2, 2)); val b = StarJumps.board(s); for (seat in 0..5) assertEquals(10, b.cells.count { it == seat + 1 })
    }

    @Test fun stepsAndJumpChains() {
        val cells = IntArray(StarJumps.N)
        cells[h(0, 3)] = 1; cells[h(0, 2)] = 2; cells[h(0, 0)] = 2; cells[h(1, -2)] = 2
        val r = StarJumps.reach(cells, h(0, 3))
        assertEquals(listOf(h(0, 3), h(0, 1)), r[h(0, 1)]); assertEquals(listOf(h(0, 3), h(0, 1), h(0, -1)), r[h(0, -1)])
        assertEquals(listOf(h(0, 3), h(0, 1), h(0, -1), h(2, -3)), r[h(2, -3)], "a chain of three jumps")
        assertEquals(listOf(h(0, 3), h(1, 3)), r[h(1, 3)], "a single step"); assertNull(r[h(0, 2)]); assertNull(r[h(0, 3)])
        // Jumping over two marbles in a row is not allowed.
        cells[h(0, 1)] = 2; assertNull(StarJumps.reach(cells, h(0, 3))[h(0, 0)])
    }

    @Test fun winningAndBlocking() {
        var s = StarJumps.new(1, 3); val b = StarJumps.board(s)
        for (i in StarJumps.Camp[0]) b.cells[i] = 0; for (i in StarJumps.Camp[3]) b.cells[i] = 1
        assertTrue(StarJumps.finished(s, b, 0))
        // The goal full of the rival who never left, plus none of ours: not yet a win.
        val c = StarJumps.board(s); assertFalse(StarJumps.finished(s, c, 0))
        assertEquals(-1, StarJumps.winner(s)); s = StarJumps.play(s, listOf(StarJumps.Tip[0], h(0, 0))); assertEquals(0, s.moves.size, "an impossible move changes nothing")
    }

    @Test fun undoAndSave() {
        var s = StarJumps.new(1, 5, listOf(1, 2, 2)); repeat(7) { s = StarJumps.play(s, StarJumps.think(s, 4)) }
        assertEquals(6, StarJumps.undo(s).moves.size); assertEquals(s, GameSaveJson.decodeFromString(StarState.serializer(), GameSaveJson.encodeToString(StarState.serializer(), s)))
    }

    private fun race(seed: Int, levels: List<Int>): Pair<Int, Int> {
        var s = StarJumps.new(1, seed, List(levels.size) { 2 }); var guard = 0
        while (!StarJumps.over(s) && guard++ < 2000) { val b = StarJumps.board(s); val m = StarJumps.think(s, levels[b.turn]); assertTrue(m.size >= 2, "always a move"); s = StarJumps.play(s, m) }
        return StarJumps.winner(s) to s.moves.size
    }

    @Test fun levelsRise() {
        for ((low, high) in listOf(1 to 3, 3 to 6, 6 to 10, 10 to 16)) {
            var wins = 0; val games = 10; var turns = 0
            for (i in 1..games) { val highFirst = i % 2 == 0; val (w, t) = race(70 + i * 3 + low, if (highFirst) listOf(high, low) else listOf(low, high)); turns += t; if ((w == 0) == highFirst) wins++ }
            println("level $high beats level $low in $wins of $games (${turns / games / 2} turns each)"); assertTrue(wins * 2 > games, "level $high against $low")
        }
        // Six computers always finish.
        val (w, t) = race(9, listOf(8, 8, 8, 8, 8, 8)); println("six players: seat $w won after $t turns"); assertTrue(w >= 0)
        val s = (1..20).fold(StarJumps.new(1, 2)) { st, _ -> StarJumps.play(st, StarJumps.think(st, 8)) }
        for (lv in listOf(1, 8, 16, 24)) { val t0 = System.nanoTime(); StarJumps.think(s, lv); println("level $lv answers in ${(System.nanoTime() - t0) / 1_000_000} ms") }
    }
}

/** Opens Star Jumps on pretend screens and takes pictures (SHOTS=dir). */
class StarJumpsScreenTest {
    private val g = GameCatalog500.byId("gomoku_five_stones")!!.copy(id = "chinese_checkers", title = "Star Jumps", subtitle = "Hop your marbles across the star")
    private fun json(s: StarState) = GameSaveJson.encodeToString(StarState.serializer(), s)
    private fun GameScreen.hole(i: Int): Offset { val r = duelBoard("Star board"); val m = com.topgames.ui.games.StarSpace(r.width).at(i); return Offset(r.left + m.x, r.top + m.y) }
    private val middle by lazy { (1..24).fold(StarJumps.new(5, 7, listOf(1, 2, 2))) { st, _ -> StarJumps.play(st, StarJumps.think(st, 6)) } }

    @Test fun start() = GameScreen("star", g, level = 1).use { s ->
        s.wait(1500); s.shot("start"); val w = StarJumps.think(StarJumps.new(1, 1), 20); s.duelTap(s.hole(w.first())); s.wait(500); s.shot("picked")
        s.duelTap(s.hole(w.last())); s.wait(150); s.shot("hopping"); s.wait(600); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply")
    }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("star", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(800); s.shot("middle") } }
    @Test fun six() = GameScreen("star", g, level = 5, save = json((1..30).fold(StarJumps.new(5, 7, listOf(1, 2, 2, 2, 2, 2))) { st, _ -> StarJumps.play(st, StarJumps.think(st, 6)) })).use { s -> s.wait(900); s.shot("six") }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("star", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(700); it.shot("desk") }
        GameScreen("star", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(700); it.shot("side") }; GameScreen("star", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(700); it.shot("small") }
    }
    @Test fun guide() = GameScreen("star", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun players() = GameScreen("star", g, level = 1).use { s -> s.wait(800); s.tap(.62f, .948f); s.wait(900); s.shot("players"); s.duelTapText("4"); s.wait(300); s.duelTapText("Start"); s.wait(1200); s.shot("four") }
    @Test fun winTheLevel() {
        // Nine marbles home, the tenth one step away.
        var s = StarJumps.new(1, 3); var guard = 0
        while (!StarJumps.over(s) && guard++ < 600) { val b = StarJumps.board(s)
            if (b.turn == 0 && StarJumps.moves(s, b).any { finishes(b, it) }) break
            s = StarJumps.play(s, StarJumps.think(s, if (b.turn == 0) 14 else 1)) }
        assertFalse(StarJumps.over(s)); val b = StarJumps.board(s); assertEquals(0, b.turn)
        val fin = StarJumps.moves(s, b).first { finishes(b, it) }
        GameScreen("star", g, level = 1, save = json(s)).use { sc -> sc.wait(800); sc.shot("last_turn"); sc.duelTap(sc.hole(fin.first())); sc.wait(300); sc.duelTap(sc.hole(fin.last())); sc.wait(2500); sc.shot("won"); sc.wait(2000); assertEquals(2, sc.store.statsFor(g).currentLevel) }
    }
    private fun finishes(b: StarJumps.Board, way: List<Int>): Boolean { val c = b.cells.copyOf(); c[way.first()] = 0; c[way.last()] = 1; val gl = StarJumps.Camp[3]; return gl.all { c[it] != 0 } && gl.any { c[it] == 1 } }
    @Test fun clumsyFinger() {
        for ((n, wide) in listOf(false, true).withIndex()) GameScreen("star", g, dark = n == 1, w = if (wide) 1100 else 400, h = if (wide) 700 else 860, density = 1f, level = 1).use { s ->
            val r = Random(19 + n); repeat(140) { val x = r.nextFloat() * .94f + .03f; val y = r.nextFloat() * .8f + .16f; if (r.nextInt(3) == 0) s.drag(x, y, r.nextFloat() * .9f + .05f, r.nextFloat() * .78f + .18f, 120) else s.tap(x, y); s.wait(40) }
            s.wait(1500); s.shot("clumsy")
        }
    }
}
