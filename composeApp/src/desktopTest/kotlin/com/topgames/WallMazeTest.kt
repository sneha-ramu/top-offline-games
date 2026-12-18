package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class WallMazeTest {
    private fun sq(r: Int, c: Int) = r * 9 + c

    @Test fun stepsAndJumps() {
        val b = WallMaze.fresh(2); assertEquals(sq(8, 4), b.pawn[0]); assertEquals(sq(0, 4), b.pawn[1]); assertEquals(8, WallMaze.distance(b, 0)); assertEquals(10, b.walls[0])
        assertEquals(setOf(sq(7, 4), sq(8, 3), sq(8, 5)), WallMaze.steps(b).toSet())
        // Face to face: jump straight over.
        b.pawn[0] = sq(4, 4); b.pawn[1] = sq(3, 4); assertTrue(sq(2, 4) in WallMaze.steps(b)); assertFalse(sq(3, 4) in WallMaze.steps(b))
        // A wall behind the other pawn: step to either side of it instead.
        b.flat[2 * 8 + 4] = true; val s = WallMaze.steps(b).toSet(); assertFalse(sq(2, 4) in s); assertTrue(sq(3, 3) in s && sq(3, 5) in s)
        // A wall in front stops a step.
        val c = WallMaze.fresh(2); c.flat[7 * 8 + 4] = true; assertFalse(sq(7, 4) in WallMaze.steps(c)); assertEquals(9, WallMaze.distance(c, 0))
    }

    @Test fun wallsMustFitAndLeaveAWay() {
        val b = WallMaze.fresh(2); b.pawn[0] = sq(8, 8); b.flat[7 * 8 + 7] = true
        assertFalse(WallMaze.wallFits(b, WallMaze.wall(7, 6, true)), "walls cannot overlap")
        assertFalse(WallMaze.wallFits(b, WallMaze.wall(7, 7, false)), "walls cannot cross")
        val seal = WallMaze.wall(7, 6, false)
        assertTrue(WallMaze.wallFits(b, seal, checkWays = false)); assertFalse(WallMaze.wallFits(b, seal), "a wall that shuts a pawn in is refused")
        assertTrue(WallMaze.wallFits(b, WallMaze.wall(5, 6, false)))
        b.walls[0] = 0; assertFalse(WallMaze.wallFits(b, WallMaze.wall(5, 6, false)), "no walls left")
        // In the state: a refused move changes nothing, a good one counts a wall.
        var st = WallMaze.new(1, 3); st = WallMaze.play(st, WallMaze.wall(3, 3, true)); assertEquals(9, WallMaze.board(st).walls[0]); assertSame(st, WallMaze.play(st, WallMaze.wall(3, 3, true)))
    }

    @Test fun fourPlayers() {
        val b = WallMaze.fresh(4); assertEquals(listOf(sq(8, 4), sq(4, 0), sq(0, 4), sq(4, 8)), b.pawn.toList()); assertEquals(5, b.walls[1])
        assertTrue(WallMaze.atGoal(4, 1, sq(2, 8))); assertTrue(WallMaze.atGoal(4, 3, sq(6, 0)))
        var st = WallMaze.new(1, 5, listOf(1, 2, 2, 2)); var guard = 0
        while (!WallMaze.over(st) && guard++ < 1000) { val m = WallMaze.think(st, 6); assertTrue(WallMaze.legal(st, m), "a legal move"); st = WallMaze.play(st, m) }
        assertTrue(WallMaze.over(st), "four computers finish")
    }

    @Test fun undoAndSave() {
        var st = WallMaze.new(1, 4); repeat(5) { st = WallMaze.play(st, WallMaze.think(st, 4)) }
        assertTrue(WallMaze.canUndo(st)); assertEquals(4, WallMaze.undo(st).moves.size)
        assertEquals(st, GameSaveJson.decodeFromString(WallMazeState.serializer(), GameSaveJson.encodeToString(WallMazeState.serializer(), st)))
    }

    private fun game(seed: Int, first: Int, second: Int): Int {
        var st = WallMaze.new(1, seed, listOf(2, 2)); var guard = 0
        while (!WallMaze.over(st) && guard++ < 600) { val b = WallMaze.board(st); val m = WallMaze.think(st, if (b.turn == 0) first else second); assertTrue(WallMaze.legal(st, m)); st = WallMaze.play(st, m) }
        return WallMaze.winner(st)
    }

    @Test fun levelsRise() {
        SearchClock.patience = 1.5f
        for ((low, high, games) in listOf(Triple(1, 3, 10), Triple(3, 6, 10), Triple(6, 10, 8), Triple(10, 16, 6))) {
            var wins = 0
            for (i in 1..games) { val highFirst = i % 2 == 0; val w = game(700 + i * 11 + low, if (highFirst) high else low, if (highFirst) low else high); if ((w == 0) == highFirst) wins++ }
            println("level $high beats level $low in $wins of $games"); assertTrue(wins * 2 > games, "level $high against $low")
        }
        val mid = (1..12).fold(WallMaze.new(1, 9)) { st, _ -> WallMaze.play(st, WallMaze.think(st, 6)) }
        for (lv in listOf(1, 8, 16, 24)) { val t = System.nanoTime(); WallMaze.think(mid, lv); println("level $lv answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
}

/** Opens Wall Maze on pretend screens and takes pictures (SHOTS=dir). */
class WallMazeScreenTest {
    private val g = GameCatalog500.byId("gomoku_five_stones")!!.copy(id = "quoridor_walls", title = "Wall Maze", subtitle = "Race across, wall your rival in")
    private fun json(s: WallMazeState) = GameSaveJson.encodeToString(WallMazeState.serializer(), s)
    private fun GameScreen.square(q: Int): Offset { val r = duelBoard("Wall board"); val c = com.topgames.ui.games.WallMazeSpace(r.width).centre(q); return Offset(r.left + c.x, r.top + c.y) }
    private fun GameScreen.groove(m: Int): Offset {
        val r = duelBoard("Wall board"); val sp = com.topgames.ui.games.WallMazeSpace(r.width); val c = sp.cross(WallMaze.wallRow(m), WallMaze.wallCol(m))
        val o = if (WallMaze.wallFlat(m)) Offset(-sp.pitch * .3f, 0f) else Offset(0f, -sp.pitch * .3f); return Offset(r.left + c.x + o.x, r.top + c.y + o.y)
    }
    private val middle by lazy { (1..14).fold(WallMaze.new(5, 7)) { st, _ -> WallMaze.play(st, WallMaze.think(st, 7)) } }

    @Test fun start() = GameScreen("wallmaze", g, level = 1).use { s ->
        s.wait(1500); s.shot("start"); s.duelTap(s.square(7 * 9 + 4)); s.wait(150); s.shot("stepping"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply")
        val w = WallMaze.wall(2, 3, true); s.duelTap(s.groove(w)); s.wait(300); s.shot("ghost"); s.duelTap(s.groove(w)); s.wait(150); s.shot("setting"); s.wait(500); s.shot("set")
    }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("wallmaze", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(800); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("wallmaze", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(700); it.shot("desk") }
        GameScreen("wallmaze", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(700); it.shot("side") }; GameScreen("wallmaze", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(700); it.shot("small") }
    }
    @Test fun guide() = GameScreen("wallmaze", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun fourPlayers() = GameScreen("wallmaze", g, level = 3).use { s ->
        s.wait(900); s.tap(.62f, .948f); s.wait(900); s.shot("players"); s.duelTapText("4 players"); s.wait(300); s.duelTapText("Start"); s.wait(900); s.shot("four"); repeat(60) { s.wait(64); Thread.sleep(8) }; s.shot("four_later")
    }
    @Test fun winTheLevel() {
        // A strong player against a beginner, stopped where the player's next step reaches the far side.
        var st = WallMaze.new(1, 21); var win = -1
        for (i in 0 until 400) { val b = WallMaze.board(st); if (WallMaze.over(st)) break
            if (b.turn == 0) { val m = WallMaze.steps(b).firstOrNull { WallMaze.atGoal(2, 0, it) }; if (m != null) { win = m; break } }
            st = WallMaze.play(st, WallMaze.think(st, if (b.turn == 0) 14 else 1)) }
        assertTrue(win >= 0, "found a winning step")
        GameScreen("wallmaze", g, level = 1, save = json(st)).use { s -> s.wait(800); s.shot("last_step"); s.duelTap(s.square(win)); s.wait(1400); s.shot("won"); s.wait(3000); assertEquals(2, s.store.statsFor(g).currentLevel) }
    }
    @Test fun clumsyFinger() {
        for ((n, wide) in listOf(false, true).withIndex()) GameScreen("wallmaze", g, dark = n == 1, w = if (wide) 1100 else 400, h = if (wide) 700 else 860, density = 1f, level = 1).use { s ->
            val r = kotlin.random.Random(29 + n); repeat(140) { val x = r.nextFloat() * .94f + .03f; val y = r.nextFloat() * .8f + .16f; if (r.nextInt(3) == 0) s.drag(x, y, r.nextFloat() * .9f + .05f, r.nextFloat() * .78f + .18f, 120) else s.tap(x, y); s.wait(40) }
            s.wait(1500); s.shot("clumsy")
        }
    }
}
