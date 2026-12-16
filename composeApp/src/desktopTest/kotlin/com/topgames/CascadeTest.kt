package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.*

class CascadeTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "domino_cascade", title = "Domino Cascade", subtitle = "Build domino runs and ring the bells")

    /** Builds like a child: a line from the end of the chain to each bell, going round blocks, with stairs for a gong. */
    private fun solve(start: CascadeState): CascadeState {
        var s = start
        for ((b, bell) in s.bells.withIndex()) {
            // Carry the line on from its end (past the bells already reached).
            val e = s.pieces.last(); var x = e.x; var y = e.y; var a = e.a
            val target = if (bell.big) 3.6f else if (b < s.bells.lastIndex) .62f else .75f
            var guard = 0
            // Walk towards the bell a step at a time, bending round anything in the way.
            while (hypot(bell.x - x, bell.y - y) > target && guard++ < 200) {
                var want = atan2(bell.y - y, bell.x - x)
                for (blk in s.blocks + s.bells.filterIndexed { i, _ -> i > b }.map { CascadeBlock(it.x, it.y, .35f) }) { val bx = blk.x - x; val by = blk.y - y; val d = hypot(bx, by); if (d < blk.r + 1.6f) { val side = if (cos(want) * by - sin(want) * bx > 0) -1f else 1f; want = atan2(by, bx) + side * 1.5f } }
                var turn = want - a; while (turn > Math.PI) turn -= (2 * Math.PI).toFloat(); while (turn < -Math.PI) turn += (2 * Math.PI).toFloat()
                a += turn.coerceIn(-.45f, .45f)
                // Where a domino will not fit, bend a little either way like a child would.
                for (bend in listOf(0f, .3f, -.3f, .55f, -.55f)) { val aa = a + bend; val nx = x + cos(aa) * Cascade.STEP; val ny = y + sin(aa) * Cascade.STEP
                    if (Cascade.fits(s, nx, ny)) { a = aa; break } }
                x += cos(a) * Cascade.STEP; y += sin(a) * Cascade.STEP
                s = Cascade.place(s, x, y, a)
            }
            if (bell.big) { val aa = atan2(bell.y - y, bell.x - x); s = Cascade.stairs(s, x + cos(aa) * Cascade.STEP, y + sin(aa) * Cascade.STEP, aa) }
        }
        return s
    }

    @Test fun lineRingsBellAndChainRuns() {
        var s = CascadeState(1, pieces = listOf(CascadePiece(1.5f, 4.5f, 0f, given = true)), bells = listOf(CascadeBell(7f, 4.5f)), rung = listOf(false))
        s = Cascade.line(s, 2f, 4.5f, 6.3f, 4.5f)
        val (rung, fell) = Cascade.simulate(s); assertEquals(listOf(true), rung); assertEquals(s.pieces.size, fell, "every domino fell")
        // A gap too wide stops the chain: allowed, just no bell.
        val gap = s.copy(pieces = s.pieces.filterIndexed { i, _ -> i != 5 && i != 6 })
        val (r2, f2) = Cascade.simulate(gap); assertEquals(listOf(false), r2); assertTrue(f2 < gap.pieces.size)
        // Curves work too.
        var c = CascadeState(1, pieces = listOf(CascadePiece(1.5f, 7f, 0f, given = true)), bells = listOf(CascadeBell(8f, 1f)), rung = listOf(false)); var a = 0f; var x = 1.5f; var y = 7f
        repeat(16) { a -= .1f; x += cos(a) * Cascade.STEP; y += sin(a) * Cascade.STEP; c = Cascade.place(c, x, y, a) }
        assertEquals(c.pieces.size, Cascade.simulate(c).second, "a curve falls all the way round")
    }

    @Test fun splitsAndStairs() {
        var s = CascadeState(1, pieces = listOf(CascadePiece(1.5f, 4.5f, 0f, given = true)), bells = listOf(CascadeBell(5.6f, 2.4f), CascadeBell(5.6f, 6.6f)), rung = listOf(false, false))
        s = Cascade.split(s, 2f, 4.5f, 0f); assertEquals(11, s.pieces.size)
        assertEquals(s.pieces.size, Cascade.simulate(s).second, "both branches fall")
        var g = CascadeState(1, pieces = listOf(CascadePiece(1.5f, 4.5f, 0f, given = true)), bells = listOf(CascadeBell(6.1f, 4.5f, big = true)), rung = listOf(false))
        val small = Cascade.line(g, 2f, 4.5f, 5.4f, 4.5f); assertEquals(listOf(false), Cascade.simulate(small).first, "a small domino does not ring the gong")
        g = Cascade.stairs(g, 2f, 4.5f, 0f); assertEquals(5, g.pieces.size)
        val (rung, fell) = Cascade.simulate(g); assertEquals(5, fell, "each stair knocks the bigger one"); assertEquals(listOf(true), rung)
        // A domino far too big is not pushed over by a small one.
        val tooBig = CascadeState(1, pieces = listOf(CascadePiece(1.5f, 4.5f, 0f, given = true), CascadePiece(2.05f, 4.5f, 0f, 2.5f)))
        assertEquals(1, Cascade.simulate(tooBig).second)
    }

    @Test fun everyTableCanBeFinished() {
        var solved = 0; var total = 0; val misses = ArrayList<String>()
        for (level in 1..24) for (seed in 1..10) {
            val s0 = Cascade.new(level, false, seed); assertTrue(s0.isUsable); total++
            assertTrue(Cascade.start(s0) >= 0 && s0.pieces[Cascade.start(s0)].given)
            val s = solve(s0); var rung = s.rung
            for (i in s.pieces.indices) { if (rung.all { it }) break; rung = Cascade.simulate(s.copy(rung = rung), i).first.zip(rung) { a, b -> a || b } }
            if (rung.all { it }) solved++ else misses += (" level=$level seed=$seed bells=${s.bells.size} big=${s.bells.any { it.big }} blocks=${s.blocks.size} rung=$rung pieces=${s.pieces.size}")
        }
        System.getenv("SHOTS")?.let { java.io.File(it, "cascade_misses.txt").writeText("solved $solved of $total\n" + misses.joinToString("\n")) }
        assertTrue(solved >= total * 3 / 4, "a simple builder (it walks straight and only bends a little round toys) rings every bell on most tables ($solved of $total)")
        assertEquals(1, Cascade.new(1, false, 3).bells.size); assertTrue(Cascade.new(1, false, 3).pieces.size > 2, "the first table is half built")
        assertTrue((5..24).any { lv -> Cascade.new(lv, false, 2).bells.any { it.big } })
    }

    @Test fun buildingRules() {
        var s = Cascade.new(3, false, 4); val n = s.pieces.size
        val bell = s.bells[0]; assertSame(s, Cascade.place(s, bell.x, bell.y, 0f), "not on a bell")
        val (fx, fy) = (1..80).map { (it % 9) + .5f to (it / 9) + .5f }.first { Cascade.fits(s, it.first, it.second) }
        s = Cascade.place(s, fx, fy, 0f); assertEquals(n + 1, s.pieces.size); assertSame(s, Cascade.place(s, fx + .05f, fy, 0f), "not on another domino")
        s = Cascade.erase(s, fx, fy); assertEquals(n, s.pieces.size)
        val g = s.pieces[Cascade.start(s)]; assertEquals(n, Cascade.erase(s, g.x, g.y).pieces.size, "the table's own dominoes stay")
        var full = s; repeat(400) { full = Cascade.place(full, .5f + (it % 22) * .5f, .5f + (it / 22) * .55f, 0f) }; assertTrue(full.pieces.size <= Cascade.MAX)
        assertNotNull(Cascade.hint(s))
    }

    @Test fun endlessFreeAndSaving() {
        for (pace in 0..2) { var s = Cascade.new(1, true, 8, pace); repeat(5) { k -> assertTrue(s.isUsable); s = Cascade.next(s, 50 + k); assertEquals(k + 1, s.done) } }
        val free = Cascade.new(1, true, 3, free = true); assertTrue(free.free && free.bells.isEmpty()); assertFalse(Cascade.won(free)); assertNull(Cascade.hintTarget(free))
        val s = Cascade.line(Cascade.new(4, false, 2), 2f, 2f, 5f, 3f)
        assertEquals(s, GameSaveJson.decodeFromString(CascadeState.serializer(), GameSaveJson.encodeToString(CascadeState.serializer(), s)))
        // Time: one frame of a long chain is quick.
        var big = CascadeState(1, pieces = listOf(CascadePiece(.6f, .6f, 0f, given = true)))
        for (row in 0 until 10) big = Cascade.line(big, .6f, .6f + row * .8f, 8.4f, .6f + row * .8f)
        val fall = Cascade.stand(big); for (i in big.pieces.indices step 9) Cascade.tip(fall, i)
        val t0 = System.nanoTime(); repeat(60) { Cascade.step(big, fall, 1f / 120f) }; val ms = (System.nanoTime() - t0) / 1e6 / 60
        assertTrue(ms < 4, "a step with ${big.pieces.size} dominoes took $ms ms")
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, built: Boolean, endless: Boolean = false, pace: Int = 1, free: Boolean = false): String {
            var s = Cascade.new(level, endless, 6, pace, free = free); if (built) s = solve(s)
            if (free) { s = Cascade.line(s, 2f, 4.5f, 7.5f, 2f); s = Cascade.split(s, 1.5f, 6.8f, 0f); s = Cascade.stairs(s, 5f, 7.6f, 0f) }
            return GameSaveJson.encodeToString(CascadeState.serializer(), s)
        }
        GameScreen("cascade", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.8f, .55f, .7f, .6f, 600); s.wait(100); s.shot("drawn"); s.tap(.62f, .94f); s.wait(900); s.shot("hint") }
        GameScreen("cascade3", g, false, level = 3, save = at(3, true)).use { s -> s.wait(500); s.shot("built"); s.tap(.12f, .94f); s.wait(700); s.shot("falling"); s.wait(2500); s.shot("fallen") }
        GameScreen("cascade5", g, false, level = 5, save = at(5, true)).use { s -> s.wait(500); s.shot("gong") }
        GameScreen("cascade4", g, true, level = 4, save = at(4, true)).use { s -> s.wait(500); s.shot("dark") }
        GameScreen("cascade", g, false, endless = true, save = at(1, false, true, 2)).use { s -> s.wait(500); s.shot("endless") }
        GameScreen("cascade", g, false, endless = true, save = at(1, false, true, 1, true)).use { s -> s.wait(500); s.shot("free") }
        GameScreen("cascade", g, false, 1280, 800, 1f, level = 6, save = at(6, true)).use { s -> s.wait(500); s.shot("desk") }
        GameScreen("cascade", g, true, 2340, 1080, 2.75f, level = 7, save = at(7, true)).use { s -> s.wait(500); s.shot("side") }
        GameScreen("cascade", g, false, 720, 1280, 2.1f, level = 2, save = at(2, false)).use { s -> s.wait(500); s.shot("small") }
        GameScreen("cascade", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "cascade_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
