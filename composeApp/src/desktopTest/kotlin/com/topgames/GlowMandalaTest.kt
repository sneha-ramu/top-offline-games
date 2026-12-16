package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.*

class GlowMandalaTest {

    /** Traces each hinted stretch, but in a random slice of the circle: the mirrors should count it all the same. */
    private fun play(start: GlowState, salt: Int = 1): Pair<GlowState, Int> {
        var s = start; var strokes = 0
        while (!GlowMandala.won(s) && strokes < 80) {
            val (a, b, _) = GlowMandala.hint(s) ?: break
            val turn = ((strokes * 7 + salt) % s.picture.segments) * 2 * Math.PI.toFloat() / s.picture.segments
            val pts = (a..b).map { val x = GlowMandala.ux(s.guide[it]); val y = GlowMandala.uy(s.guide[it]); GlowMandala.pack(x * cos(turn) - y * sin(turn), x * sin(turn) + y * cos(turn)) }
            s = GlowMandala.stroke(s, if (pts.size == 1) pts + pts else pts); strokes++
            if (GlowMandala.patternDone(s)) { s = GlowMandala.advance(s); if (s.endless && s.done >= 3) break }
        }
        return s to strokes
    }

    @Test fun everyPatternIsTraced() {
        val out = ArrayList<String>()
        for (level in (1..30) + listOf(88)) {
            val s0 = GlowMandala.new(level, seed = level); assertTrue(s0.isUsable)
            val (s, n) = play(s0, level); assertTrue(GlowMandala.won(s), "level $level never traced"); out += "$level:${s0.picture.segments}/${s0.pattern}/${s0.guide.size}=$n"
            assertTrue(n <= 10, "level $level took $n strokes")
        }
        println(out.joinToString(" "))
        for (p in 0..2) assertEquals(3, play(GlowMandala.new(1, true, 6, p)).first.done)
        for (seg in GlowMandala.Segments) for (k in GlowMandala.PatternNames.indices) { val s = GlowMandala.lay(GlowMandala.new(1, seed = 2, segments = seg), k)
            assertTrue(s.guide.size >= 4, "pattern $k with $seg slices has ${s.guide.size} dots") }
    }

    @Test fun foldingSeesEveryCopyAsOne() {
        val p = GlowPicture(8, true)
        for ((x, y) in GlowMandala.images(p, .5f, .1f)) { val (r, a) = GlowMandala.fold(p, x, y); val (r0, a0) = GlowMandala.fold(p, .5f, .1f); assertEquals(r0, r, .001f); assertEquals(a0, a, .001f) }
        assertEquals(16, GlowMandala.images(p, .3f, .2f).size)
    }

    @Test fun undoClearAndFade() {
        var s = GlowMandala.new(1, seed = 3); val run = s.guide
        s = GlowMandala.stroke(s, run); assertTrue(GlowMandala.patternDone(s))
        s = GlowMandala.undo(s); assertEquals(0f, GlowMandala.progress(s))
        s = GlowMandala.stroke(s, run, keep = false); assertTrue(s.picture.strokes.isEmpty()); assertTrue(GlowMandala.patternDone(s), "faded lines still count")
        s = GlowMandala.clear(GlowMandala.stroke(s, run)); assertTrue(s.picture.strokes.isEmpty()); assertEquals(0f, GlowMandala.progress(s))
    }

    @Test fun saveCarriesOn() {
        var s = GlowMandala.new(4, seed = 7); s = GlowMandala.stroke(s.copy(brush = 2, colour = 7), s.guide.take(5))
        assertEquals(s, GameSaveJson.decodeFromString(GlowState.serializer(), GameSaveJson.encodeToString(GlowState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("glow_mandala_zen")!!
        fun art(s0: GlowState, n: Int): GlowState { var s = s0; for (k in 0 until n) { val b = k % 4; s = GlowMandala.stroke(s.copy(brush = b, colour = (k * 3) % 8), List(14) { i -> val t = i / 13f; val r = .15f + .7f * t; val a = (k * .21f + t * .3f); GlowMandala.pack(r * cos(a), r * sin(a) * (if (k % 2 == 0) 1f else -.6f)) }) }; return s }
        fun at(level: Int, strokes: Int = 0, endless: Boolean = false, pace: Int = 1, part: Int = 0): String { var s = art(GlowMandala.new(level, endless, 5, pace), strokes); if (part > 0) s = GlowMandala.stroke(s, s.guide.take(part)); return GlowSaveJson(s) }
        GameScreen("mandala", g, false, save = at(1)).use { s -> s.wait(300); s.shot("start")
            s.press(.55f, .40f); s.wait(32); for (k in 1..20) { s.move(.55f + k * .012f, .40f - k * .006f + .01f * sin(k / 2f)); s.wait(24) }; s.shot("drawing"); s.release(.79f, .29f); s.wait(200); s.shot("drawn")
            s.tap(.1f, .94f); s.wait(500); s.shot("hint") }
        GameScreen("mandala3", g, true, level = 3, save = at(3, 9, part = 6)).use { s -> s.wait(300); s.shot("art") }
        GameScreen("mandala6", g, false, level = 6, save = at(6, 14)).use { s -> s.wait(300); s.shot("full") }
        GameScreen("mandala", g, false, endless = true, save = at(1, 5, true, 2)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("mandala", g, false, 1280, 800, 1f, level = 9, save = at(9, 8)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("mandala", g, true, 2340, 1080, 2.75f, level = 5, save = at(5, 8)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("mandala", g, false, 720, 1280, 2.1f, level = 2, save = at(2, 4)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("mandala", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
    }

    private fun GlowSaveJson(s: GlowState) = GameSaveJson.encodeToString(GlowState.serializer(), s)
}
