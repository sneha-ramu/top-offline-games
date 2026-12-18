package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class BlockDropTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "block_drop_fall", title = "Block Drop", subtitle = "Fill rows of glass gems")
    private val h = 1f / 120
    private val W = DropRules.W

    /** How good a board looks to a careful player: low, flat, few covered gaps, rows cleared. */
    private fun rate(b: List<Int>, cleared: Int): Float {
        val heights = IntArray(W) { x -> (0 until DropRules.H).firstOrNull { b[it * W + x] != 0 }?.let { DropRules.H - it } ?: 0 }
        var holes = 0; for (x in 0 until W) { var roof = false; for (y in 0 until DropRules.H) { if (b[y * W + x] != 0) roof = true else if (roof) holes++ } }
        var bump = 0; for (x in 0 until W - 1) bump += kotlin.math.abs(heights[x] - heights[x + 1])
        return cleared * 7.6f - heights.sum() * .51f - holes * 3.6f - bump * .18f - heights.max() * .3f
    }

    private fun placeAll(b: List<Int>, kind: Int): List<Triple<Int, Int, Float>> {
        val out = ArrayList<Triple<Int, Int, Float>>()
        for (rot in 0 until 4) for (px in -3 until W) {
            if (!DropRules.fits(b, kind, rot, px, 0)) continue
            var y = 0; while (DropRules.fits(b, kind, rot, px, y + 1)) y++
            val nb = b.toMutableList(); for ((x, yy) in DropRules.cells(kind, rot).chunked(2)) nb[(y + yy) * W + px + x] = kind + 1
            val full = (0 until DropRules.H).filter { r -> (0 until W).all { nb[r * W + it] != 0 } }
            val kept = (0 until DropRules.H).filter { it !in full }; val fb = MutableList(W * DropRules.H) { 0 }; var ny = DropRules.H - 1
            for (r in kept.reversed()) { for (x in 0 until W) fb[ny * W + x] = nb[r * W + x]; ny-- }
            out += Triple(rot, px, rate(fb, full.size))
        }
        return out
    }

    /** Plays like a person: picks a place (now and then a worse one when [sloppy]), turns, slides over, then drops or lets it fall. */
    private fun play(r: DropRun, secs: Float, sloppy: Float = 0f, seed: Int = 1, slam: Boolean = true): Float {
        val rng = Random(seed); var t = 0f; var plan: Pair<Int, Int>? = null; var pieceNo = -1; var think = 0f
        while (!r.done && !r.over && t < secs) {
            r.step(h); t += h
            val s = r.state
            if (s.piece >= 0 && s.pieces != pieceNo) { pieceNo = s.pieces; think = .15f
                val opts = placeAll(s.board, s.piece).sortedByDescending { it.third }
                val pick = if (rng.nextFloat() < sloppy && opts.size > 3) opts[rng.nextInt(3)] else opts.firstOrNull()
                plan = pick?.let { it.first to it.second } }
            think -= h
            val p = plan
            if (p != null && s.piece >= 0 && think <= 0f) {
                if (s.rot != p.first) { if (!r.turn(1)) plan = s.rot to p.second; think = .06f }
                else if (s.px < p.second) { if (!r.move(1)) plan = s.rot to s.px; think = .05f }
                else if (s.px > p.second) { if (!r.move(-1)) plan = s.rot to s.px; think = .05f }
                else { if (slam) r.slam() else r.soft(); think = .04f }
            }
            r.events.clear()
        }
        return t
    }

    @Test fun shapesTurnBack() { for (k in 0..9) { assertEquals(DropRules.cells(k, 0).chunked(2).toSet(), DropRules.cells(k, 4).chunked(2).toSet()); assertEquals(if (k == DropRules.SQUARE) 4 else DropRules.cells(k, 0).size / 2, DropRules.cells(k, 1).size / 2) } }

    @Test fun everyLevelIsCleared() {
        val out = ArrayList<String>()
        for (level in (1..20) + listOf(30, 45)) { val r = DropRun(DropRules.new(level, false, 0)); val t = play(r, 1500f); assertTrue(r.done, "level $level not done (${r.state.lines} rows)")
            out += "$level:${t.toInt()}s/wash${r.state.rescues}"; if (level <= 8) assertEquals(0, r.state.rescues, "level $level: a careful player should never need the wash") }
        println(out.joinToString(" "))
    }

    @Test fun aSloppyPlayerStillFinishes() {
        for (level in listOf(1, 4, 9, 16)) { val r = DropRun(DropRules.new(level, false, 0)); play(r, 3000f, sloppy = .5f, seed = level, slam = level % 2 == 0)
            assertTrue(r.done, "level $level: a sloppy player got stuck at ${r.state.lines} rows"); println("sloppy level $level: ${r.state.lines} rows, ${r.state.rescues} washes") }
    }

    @Test fun theWashSavesALevelButEndsEndless() {
        val idle = DropRun(DropRules.new(2, false, 0)); var t = 0f; while (idle.state.rescues == 0 && t < 400f) { idle.step(h); t += h; idle.events.clear() }
        assertEquals(1, idle.state.rescues, "doing nothing fills the well"); assertFalse(idle.done); repeat(200) { idle.step(h) }; assertTrue(idle.state.piece >= 0, "play goes on after the wash")
        val e = DropRun(DropRules.new(1, true, 5)); t = 0f; while (!e.over && t < 600f) { e.step(h); t += h; e.events.clear() }; assertTrue(e.over)
        val good = DropRun(DropRules.new(1, true, 5)); play(good, 400f); println("endless careful: ${good.state.lines} rows, ${good.state.score} points, over=${good.over}"); assertTrue(good.state.lines > 60)
    }

    @Test fun holdSwapsOncePerPiece() {
        val r = DropRun(DropRules.new(4, false, 0)); val first = r.state.piece; r.keep(); assertEquals(first, r.state.hold); val second = r.state.piece; r.keep(); assertEquals(second, r.state.piece, "only one hold per piece")
        r.slam(); repeat(120) { r.step(h) }; r.keep(); assertEquals(first, r.state.piece)
    }

    @Test fun sunkenRowsAndTurnsNearWalls() {
        val s = DropRules.new(3, false, 0); assertTrue(s.board.count { it == DropRules.STONE + 1 } > 5)
        val r = DropRun(s.copy(piece = DropRules.LONG, rot = 1, px = -2)); assertTrue(r.turn(1), "turning by the wall nudges the piece in")
    }

    @Test fun saveCarriesOn() {
        val r = DropRun(DropRules.new(5, false, 0)); play(r, 8f); val s = r.toState(); assertTrue(s.isUsable, "lines ${s.lines}")
        assertEquals(s, GameSaveJson.decodeFromString(DropState.serializer(), GameSaveJson.encodeToString(DropState.serializer(), s)))
        val b = DropRun(s); play(b, 1500f); assertTrue(b.done)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: DropState) = GameSaveJson.encodeToString(DropState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false, sloppy: Float = .35f) = json(DropRun(DropRules.new(level, endless, 4)).also { play(it, secs, sloppy, 3) }.toState())
        GameScreen("drop", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .5f); s.wait(1500); s.drag(.5f, .45f, .3f, .45f, 300); s.wait(200); s.tap(.5f, .5f); s.wait(300); s.shot("moved"); s.drag(.4f, .4f, .4f, .7f, 90); s.wait(150); s.shot("slam") }
        GameScreen("drop", g, false, level = 6, save = after(6, 60f)).use { s -> s.wait(300); s.shot("mid"); s.tap(.5f, .5f); s.wait(500); s.shot("mid_run") }
        GameScreen("drop", g, true, level = 6, save = after(6, 60f)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("mid") }
        // A piece about to finish two rows, to see them shatter.
        val two = DropRules.new(2, false, 4).let { st -> val b = st.board.toMutableList(); for (y in DropRules.H - 2 until DropRules.H) for (x in 0 until DropRules.W) if (x != 4) b[y * DropRules.W + x] = (x + y) % 9 + 1
            for (x in 0 until 6) b[(DropRules.H - 3) * DropRules.W + x] = x % 5 + 1; st.copy(board = b, piece = DropRules.LONG, rot = 1, px = 2, py = 8) }
        GameScreen("drop", g, false, level = 2, save = json(two)).use { s -> s.tap(.5f, .5f); s.wait(100); s.drag(.5f, .4f, .5f, .75f, 80); s.wait(90); s.shot("clear"); s.wait(400); s.shot("cleared") }
        GameScreen("drop", g, false, endless = true, save = after(1, 120f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("drop", g, true, endless = true, save = after(1, 160f, true, .7f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless_high") }
        GameScreen("drop", g, false, level = 1, save = json(two.copy(level = 1, lines = DropRules.goal(1) - 2))).use { s -> s.tap(.5f, .5f); s.wait(100); s.drag(.5f, .4f, .5f, .75f, 80); s.wait(1200); s.shot("goal"); s.wait(1500); s.shot("result") }
        GameScreen("drop", g, false, 1280, 800, 1f, level = 4, save = after(4, 40f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("drop", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 40f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("side") }
        GameScreen("drop", g, false, 720, 1280, 2.1f, level = 3, save = after(3, 20f)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("small") }
        GameScreen("drop", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
