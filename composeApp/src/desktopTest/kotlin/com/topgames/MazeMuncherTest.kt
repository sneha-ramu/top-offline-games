package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.round
import kotlin.random.Random
import kotlin.test.*

class MazeMuncherTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "maze_muncher", title = "Maze Muncher", subtitle = "Eat every dot, dodge the puffs")
    private val h = 1f / 120

    /** Steps from square [x], [y] to every square, walking as the muncher walks. */
    private fun steps(r: MunchRun, x: Int, y: Int): IntArray {
        val out = IntArray(Munch.COLS * Munch.ROWS) { 999 }; val q = ArrayDeque<Int>(); val s = y * Munch.COLS + x.mod(Munch.COLS); out[s] = 0; q += s
        while (q.isNotEmpty()) { val c = q.removeFirst(); val cx = c % Munch.COLS; val cy = c / Munch.COLS
            for (d in 0..3) if (r.open(cx, cy, d)) { val nx = (cx + Munch.DX[d]).mod(Munch.COLS); val ny = cy + Munch.DY[d]; val n = ny * Munch.COLS + nx; if (out[n] > out[c] + 1) { out[n] = out[c] + 1; q += n } } }
        return out
    }

    /** Heads for the nearest dot, keeps away from puffs that hunt and goes after blue ones, as a careful player would. */
    private fun play(r: MunchRun, secs: Float, careless: Boolean = false, seed: Int = 1): Float {
        var t = 0f; val rng = Random(seed); var think = 0f; var hold = 0f; var fed = 0f; var left = r.left
        while (!r.done && !r.over && t < secs) {
            if (careless) { hold -= h; if (hold <= 0f) { hold = .3f + rng.nextFloat() * .8f; r.steer(rng.nextInt(4)) } }
            else { think -= h; if (r.left != left) { left = r.left; fed = t }; if (think <= 0f) { think = .04f; r.steer(choose(r, t - fed > 12f)) } }
            r.step(h); t += h
            assertTrue(r.me.x.isFinite() && r.me.y in 0f..(Munch.ROWS - 1f), "muncher left the maze at ${r.me.x}, ${r.me.y}")
            if (abs(r.me.x - round(r.me.x)) < .01f && abs(r.me.y - round(r.me.y)) < .01f) assertFalse(r.wall(round(r.me.x).toInt(), round(r.me.y).toInt()), "muncher inside a wall")
            for (g in r.ghosts) if (g.mode == Munch.ROAM && abs(g.x - round(g.x)) < .01f && abs(g.y - round(g.y)) < .01f) assertFalse(r.wall(round(g.x).toInt(), round(g.y).toInt()), "puff inside a wall")
            r.events.clear()
        }
        return t
    }

    /** [brave]: no dot for a long while, so only a puff right next to it counts. */
    private fun choose(r: MunchRun, brave: Boolean = false): Int {
        val cx = round(r.me.x).toInt().mod(Munch.COLS); val cy = round(r.me.y).toInt()
        val hunters = r.ghosts.filter { (it.mode == Munch.ROAM || it.mode == Munch.LEAVE) && !it.blue }.map { if (it.mode == Munch.LEAVE) steps(r, Munch.MID, Munch.DOOR_Y) else steps(r, round(it.x).toInt(), round(it.y).toInt()) }
        val blue = r.ghosts.filter { it.mode == Munch.ROAM && it.blue }.map { steps(r, round(it.x).toInt(), round(it.y).toInt()) }
        var best = r.me.dir; var top = -1e9f
        for (d in 0..3) { if (!r.open(cx, cy, d)) continue
            val nx = (cx + Munch.DX[d]).mod(Munch.COLS); val ny = cy + Munch.DY[d]; val n = ny * Munch.COLS + nx; val from = steps(r, nx, ny)
            var food = 999; for (i in from.indices) if (r.dots[i] != ' ' && from[i] < food) food = from[i]
            var score = -food * 2f
            for (g in hunters) { val q = g[n]; if (q <= 1) score -= 1000f else if (q <= 4 && !brave) score -= 300f / q }
            if (r.scared > 1.2f) for (g in blue) { val q = g[n]; if (q < 8) score += 60f / (1 + q) }
            if (d == (r.me.dir + 2) % 4) score -= 1f
            if (score > top) { top = score; best = d } }
        return best
    }

    @Test fun mazesAreJoinedMirroredAndHaveNoDeadEnds() {
        val seeds = (1..120).map { Munch.mazeSeed(MunchState(level = it, endless = false)) } + (1..60).map { Munch.mazeSeed(MunchState(endless = true, seed = it * 31, maze = it)) }
        for (seed in seeds) {
            val w = Munch.walls(seed)
            for (y in 0 until Munch.ROWS) for (x in 0 until Munch.COLS) assertEquals(w[y * Munch.COLS + x], w[y * Munch.COLS + Munch.COLS - 1 - x], "maze $seed is not mirrored")
            // Use this maze's walls for walking.
            val walk = object { fun open(x: Int, y: Int, d: Int): Boolean { val nx = x + Munch.DX[d]; val ny = y + Munch.DY[d]; val xx = if (ny == Munch.TUNNEL) nx.mod(Munch.COLS) else nx; return xx in 0 until Munch.COLS && ny in 0 until Munch.ROWS && !w[ny * Munch.COLS + xx] } }
            val seen = BooleanArray(w.size); val q = ArrayDeque<Int>(); q += Munch.START_Y * Munch.COLS + Munch.START_X; seen[q.first()] = true
            while (q.isNotEmpty()) { val c = q.removeFirst(); for (d in 0..3) if (walk.open(c % Munch.COLS, c / Munch.COLS, d)) { val n = (c / Munch.COLS + Munch.DY[d]) * Munch.COLS + (c % Munch.COLS + Munch.DX[d]).mod(Munch.COLS); if (!seen[n]) { seen[n] = true; q += n } } }
            var dots = 0
            for (y in 0 until Munch.ROWS) for (x in 0 until Munch.COLS) { val i = y * Munch.COLS + x; if (w[i] || Munch.inDen(x, y)) continue
                assertTrue(seen[i], "maze $seed: square $x,$y cannot be reached")
                assertTrue((0..3).count { walk.open(x, y, it) } >= 2, "maze $seed: dead end at $x,$y")
                if (Munch.dots(seed)[i] != ' ') dots++ }
            assertTrue(dots in 90..190, "maze $seed has $dots dots"); assertEquals(4, Munch.dots(seed).count { it == 'o' })
        }
    }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..10) + listOf(15, 25, 40)) { val r = MunchRun(Munch.new(level, false, 0)); val t = play(r, 900f); assertTrue(r.done, "level $level stuck with ${r.left} dots after ${t.toInt()} s"); out += "$level:${t.toInt()}s/caught${r.caught}/${r.score}"
            if (level <= 3) assertTrue(r.caught <= 3, "level $level: careful play was caught ${r.caught} times") }
        println(out.joinToString(" "))
    }

    @Test fun carelessPlayNeverGetsStuck() { for (level in listOf(1, 8)) { val r = MunchRun(Munch.new(level, false, 0)); play(r, 240f, careless = true, seed = level); println("careless level $level: ${r.left} dots left, caught ${r.caught}"); assertTrue(r.left < r.total) } }

    @Test fun endlessGoesOnAndEnds() {
        val good = MunchRun(Munch.new(1, true, 5)); play(good, 400f); println("endless careful: maze ${good.maze}, ${good.score} points, over=${good.over}"); assertTrue(good.maze >= 2 || good.score > 1500)
        for (seed in 1..2) { val r = MunchRun(Munch.new(1, true, seed)); play(r, 1500f, careless = true, seed = seed); assertTrue(r.over, "careless endless never ended"); println("endless careless $seed: ${r.score}") }
    }

    @Test fun berryTurnsPuffsBlueAndTheyCanBeEaten() {
        val s = Munch.new(1, false, 0); val r = MunchRun(s)
        // Walk to a berry square by putting the muncher next to one.
        val i = s.dots.indexOf('o'); val bx = i % Munch.COLS; val by = i / Munch.COLS; val d = (0..3).first { r.open(bx, by, it) }
        val r2 = MunchRun(s.copy(x = (bx + Munch.DX[d]).toFloat(), y = (by + Munch.DY[d]).toFloat(), dir = (d + 2) % 4, want = (d + 2) % 4))
        repeat(40) { r2.step(h) }
        assertTrue(r2.scared > 0f && r2.ghosts.any { it.blue }, "a berry did not scare the puffs")
        val g = r2.ghosts.first { it.mode == Munch.ROAM && it.blue }
        val r3 = MunchRun(r2.toState().copy(ghosts = r2.toState().ghosts.map { if (it.x == g.x && it.y == g.y) it.copy(x = r2.me.x, y = r2.me.y) else it }))
        val before = r3.score; r3.step(h); assertTrue(r3.score >= before + 200, "eating a blue puff gave ${r3.score - before}"); assertTrue(r3.ghosts.any { it.mode == Munch.EYES })
    }

    @Test fun turnsWaitForTheCornerAndBackIsAtOnce() {
        val r = MunchRun(Munch.new(1, false, 0)); repeat(60) { r.step(h) }
        val dir = r.me.dir; r.steer((dir + 2) % 4); assertEquals((dir + 2) % 4, r.me.dir)
        // A turn up from the start row waits until there is a way up.
        val r2 = MunchRun(Munch.new(2, false, 0)); r2.steer(0); var turned = false
        repeat(600) { r2.step(h); if (r2.me.dir == 0) turned = true }
        assertTrue(turned, "the muncher never took the turn it was asked for")
    }

    @Test fun caughtCostsAStarNotTheLevel() {
        val s = Munch.new(1, false, 0); val g = s.ghosts.first()
        val r = MunchRun(s.copy(x = g.x + .3f, y = g.y, dir = 3, want = 3)); r.step(h)
        assertEquals(1, r.caught); assertFalse(r.over); repeat(400) { r.step(h) }; assertEquals(Munch.START_X.toFloat(), r.me.x, 1.5f)
        val e = MunchRun(Munch.new(1, true, 3).let { it.copy(lives = 1, x = it.ghosts[0].x + .3f, y = it.ghosts[0].y) }); e.step(h); repeat(300) { e.step(h) }; assertTrue(e.over)
    }

    @Test fun saveCarriesOn() { val r = MunchRun(Munch.new(4, false, 0)); play(r, 20f); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(MunchState.serializer(), GameSaveJson.encodeToString(MunchState.serializer(), s))); val b = MunchRun(s); assertEquals(r.left, b.left); play(b, 900f); assertTrue(b.done) }

    @Test fun aFastSwipeCanFinishOnRelease() {
        val maze = assertNotNull(GameCatalog500.byId("maze_muncher"))
        SportScreen("mazeFlick", maze, w = 360, h = 760, density = 1f).use { screen ->
            screen.wait(640)
            // A short flick can have down and up samples without an intervening move event.
            screen.press(.35f, .52f)
            screen.wait(32)
            screen.release(.64f, .52f)
            screen.wait(160)
            screen.store.onAppBackgrounded()
            val save = assertNotNull(screen.store.loadGameJson(screen.store.saveSlotFor(maze.id)))
            assertEquals(1, GameSaveJson.decodeFromString(MunchState.serializer(), save).want)
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: MunchState) = GameSaveJson.encodeToString(MunchState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(MunchRun(Munch.new(level, endless, 4)).also { play(it, secs) }.toState())
        GameScreen("munch", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.5f, .6f, .3f, .6f, 200); s.wait(1500); s.shot("play") }
        GameScreen("munch", g, true, level = 3, save = after(3, 40f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("mid") }
        val blue = MunchRun(Munch.new(5, false, 0)).also { play(it, 30f) }.toState().let { st -> st.copy(scared = 5f, fruit = 6f, ghosts = st.ghosts.mapIndexed { i, q -> if (i < 3) q.copy(blue = true, mode = Munch.ROAM) else q.copy(mode = Munch.EYES) }) }
        GameScreen("munch", g, false, level = 5, save = json(blue)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("blue") }
        val last = Munch.new(2, false, 0).let { st -> val r = MunchRun(st); val d = (0..3).first { r.open(Munch.START_X, Munch.START_Y, it) }; val i = (Munch.START_Y + Munch.DY[d]) * Munch.COLS + Munch.START_X + Munch.DX[d]
            st.copy(dir = d, want = d, dots = st.dots.mapIndexed { k, c -> if (k == i) '.' else if (c == '.' || c == 'o') ' ' else c }.joinToString("")) }
        GameScreen("munch", g, false, level = 2, save = json(last)).use { s -> s.tap(.5f, .5f); s.wait(700); s.shot("clear"); s.wait(2200); s.shot("result") }
        GameScreen("munch", g, true, endless = true, save = after(1, 30f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("munch", g, false, 1280, 800, 1f, level = 4, save = after(4, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("munch", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 10f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("munch", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 8f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("munch", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
