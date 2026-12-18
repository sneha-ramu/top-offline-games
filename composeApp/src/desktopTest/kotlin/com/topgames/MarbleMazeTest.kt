package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class MarbleMazeTest {
    private val game get() = GameCatalog500.byId("slide_15")!!.copy(id = "marble_maze_tilt", title = "Marble Maze", subtitle = "Tilt the tray and roll the marble home")

    private fun reach(s: MarbleMazeState): Int { val seen = HashSet<Int>(); val q = ArrayDeque(listOf(s.start)); seen += s.start; while (q.isNotEmpty()) { val c = q.removeFirst(); for (o in MarbleMaze.next(s, c)) if (seen.add(o)) q.addLast(o) }; return seen.size }

    @Test fun mazesAreWholeAndHolesNeverShutTheWay() {
        val all = (1..60).map { MarbleMaze.new(it, levelSeed(it, 149)) } + (0..3).flatMap { k -> (0..5).map { MarbleMaze.endless(900 + k * 10 + it, k, it, 0) } }
        for (s in all) {
            assertEquals(s.cols * s.rows, reach(s), "every cell can be reached, level ${s.level}")
            assertTrue(MarbleMaze.path(s, s.start).isNotEmpty(), "a way round the holes, level ${s.level}")
            assertTrue(s.start !in s.holes && s.goal !in s.holes && s.goal >= s.cols * (s.rows - 1) && s.start < s.cols)
        }
        println("    plan: " + (1..24).joinToString { l -> MarbleMaze.plan(l).let { (c, r, h) -> "${c}x$r/$h" } })
        println("    holes made: " + (1..24).joinToString { l -> MarbleMaze.new(l, levelSeed(l, 149)).holes.size.toString() })
    }

    /** Rolls the marble along the hint's way with a steady hand; returns seconds taken and falls. */
    private fun drive(first: MarbleMazeState, most: Float = 240f): Pair<Float, Int> {
        var s = first; val seg = MarbleMaze.segments(s); val b = MarbleMaze.ball(s); var t = 0f; val dt = 1 / 60f
        while (t < most) {
            val way = MarbleMaze.path(s, MarbleMaze.cellOf(s, b.x, b.y)).ifEmpty { MarbleMaze.path(s, MarbleMaze.cellOf(s, b.x, b.y), false) }
            val target = way.getOrElse(1) { s.goal }
            val (tx, ty) = MarbleMaze.steer(s, b, target)
            val e = MarbleMaze.step(s, seg, b, tx * .8f, ty * .8f, dt); t += dt
            if (e.home) return t to s.falls
            if (e.hole >= 0) { s = MarbleMaze.fell(s); b.x = s.x; b.y = s.y; b.vx = 0f; b.vy = 0f }
        }
        return -1f to s.falls
    }

    @Test fun aSteadyHandRollsHome() {
        for (level in listOf(1, 2, 3, 5, 8, 12, 17, 25, 40)) {
            val s = MarbleMaze.new(level, levelSeed(level, 149)); val (t, falls) = drive(s)
            println("    L$level ${s.cols}x${s.rows} holes ${s.holes.size}: home in ${"%.1f".format(t)} s, falls $falls")
            assertTrue(t > 0f, "level $level reached the cup")
        }
    }

    @Test fun wallsAlwaysHold() {
        val rng = Random(3)
        for (level in listOf(4, 20, 50)) {
            val s = MarbleMaze.new(level, levelSeed(level, 149)).copy(holes = emptyList(), nudge = emptyList()); val seg = MarbleMaze.segments(s); val b = MarbleMaze.ball(s)
            var cell = MarbleMaze.cellOf(s, b.x, b.y); var tx = 0f; var ty = 0f
            repeat(60 * 90) { k ->
                if (k % 40 == 0) { tx = rng.nextFloat() * 2 - 1; ty = rng.nextFloat() * 2 - 1 }
                MarbleMaze.step(s, seg, b, tx, ty, 1 / 60f)
                assertTrue(b.x in 0f..s.cols.toFloat() && b.y in 0f..s.rows.toFloat(), "inside the tray")
                val now = MarbleMaze.cellOf(s, b.x, b.y)
                if (now != cell) { assertTrue(now in MarbleMaze.next(s, cell), "level $level: rolled from $cell to $now through a wall"); cell = now }
            }
        }
    }

    @Test fun fallsHintsAndSaves() {
        val s = MarbleMaze.new(9, 4); assertTrue(s.holes.isNotEmpty())
        val f = MarbleMaze.fell(s.copy(x = 2f, y = 3f)); assertEquals(1, f.falls); assertEquals(MarbleMaze.cx(s, s.start), f.x)
        val h = assertNotNull(MarbleMaze.hint(s)); assertTrue(s.goal in h.at)
        // Rolling straight into a hole drops the marble.
        val (hx, hy) = MarbleMaze.holeAt(s, 0); val b = MarbleBall(hx, hy - .2f, 0f, .5f)
        assertTrue(MarbleMaze.step(s, MarbleMaze.segments(s), b, 0f, 0f, .2f).hole == 0)
        assertEquals(s, GameSaveJson.decodeFromString(MarbleMazeState.serializer(), GameSaveJson.encodeToString(MarbleMazeState.serializer(), s)))
    }

    private fun json(s: MarbleMazeState) = GameSaveJson.encodeToString(MarbleMazeState.serializer(), s)
    private fun StepScreen.spotOf(s: MarbleMazeState, x: Float, y: Float, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Marble maze", w, h); val k = b.width / (s.cols + 1.1f); return (b.left + k * (.55f + x)) to (b.top + k * w / h * (.55f + y)) }
    /** The marble set just short of a spot in [cell], rolling into it from the open side next door. */
    private fun rollInto(s: MarbleMazeState, cell: Int, x: Float, y: Float): MarbleMazeState {
        val o = MarbleMaze.next(s, cell).first(); val dx = MarbleMaze.cx(s, o) - MarbleMaze.cx(s, cell); val dy = MarbleMaze.cy(s, o) - MarbleMaze.cy(s, cell)
        return s.copy(x = x + dx * .55f, y = y + dy * .55f, vx = -dx * 1.6f, vy = -dy * 1.6f, seconds = 21)
    }

    @Test fun marbleOnScreen() {
        val g = game
        for (dark in listOf(false, true)) { val level = if (dark) 11 else 6; StepScreen("marble", g, dark, level = level).use { s ->
            val st = MarbleMaze.new(level, levelSeed(level, 149))
            s.wait(900); s.shot("banner"); s.wait(4000); s.shot("start")
            val c = s.spotOf(st, st.cols / 2f, st.rows / 2f); s.press(c.first, c.second); s.wait(40)
            for (k in 1..5) { s.move(c.first + .03f * k, c.second + .01f * k); s.wait(40) }; s.wait(500); s.shot("tilting"); s.wait(500); s.release(c.first + .15f, c.second + .05f); s.wait(600); s.shot("rolled")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(400); s.shot("trail") } }
        for ((level, dark) in listOf(1 to false, 4 to false, 15 to true, 24 to false, 40 to true)) StepScreen("marble", g, dark, level = level).use { s -> s.wait(5000); s.shot("lv$level") }
        val holed = MarbleMaze.new(9, levelSeed(9, 149)); val (hx, hy) = MarbleMaze.holeAt(holed, 0)
        StepScreen("marble", g, false, level = 9, save = json(rollInto(holed, holed.holes[0], hx, hy))).use { s -> s.wait(4600); s.shot("falling"); s.wait(250); s.shot("falling2"); s.wait(1200); s.shot("back") }
        for (dark in listOf(false, true)) {
            val st = MarbleMaze.new(7, levelSeed(7, 149))
            StepScreen("marble", g, dark, level = 7, save = json(rollInto(st, st.goal, MarbleMaze.cx(st, st.goal), MarbleMaze.cy(st, st.goal)))).use { s ->
                s.wait(4600); s.shot("win"); s.wait(900); s.shot("win2"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(8, s.store.statsFor(g).currentLevel) } }
        }
        StepScreen("marble", g, false, level = 1, endless = true).use { s -> s.wait(4500); s.shot("endless"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("marble", g, false, 1280, 800, 1f, level = 13).use { it.wait(4800); it.shot("desk") }
        StepScreen("marble", g, true, 2340, 1080, 2.75f, level = 14).use { s -> s.wait(4800); s.shot("side") }
        StepScreen("marble", g, false, 720, 1280, 2.1f, level = 20).use { it.wait(4800); it.shot("small") }
        StepScreen("marble", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
