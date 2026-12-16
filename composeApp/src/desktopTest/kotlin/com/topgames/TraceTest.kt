package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.hypot
import kotlin.test.*

class TraceTest {
    private val game get() = GameCatalog500.byId("kids_abc_123_trace")!!

    @Test fun everyLetterAndNumberCanBeTraced() {
        assertEquals(36, TraceBook.Glyphs.size); assertEquals(36, TraceBook.Glyphs.map { it.char }.toSet().size)
        for ((i, g) in TraceBook.Glyphs.withIndex()) {
            for (sm in g.samples) { assertTrue(sm.size >= 8, "${g.char} has a tiny stroke"); for (k in 0 until sm.size / 2) assertTrue(sm[k * 2] in 5f..95f && sm[k * 2 + 1] in 5f..96f, "${g.char} leaves the box") }
            for (pace in 0..2) { var s = TraceBook.new(1, false, 1, pace).copy(glyph = i); while (!TraceBook.finished(s)) s = TraceBook.traceStroke(s); assertEquals(1f, TraceBook.progress(s)) }
        }
    }

    @Test fun theFingerMustFollowThePath() {
        var s = TraceBook.new(1) // A
        assertFalse(TraceBook.canStart(s, 50f, 90f), "starting at the wrong end does nothing"); assertTrue(TraceBook.canStart(s, 50f, 12f))
        // Jumping straight to the end of the line does not count.
        assertEquals(s, TraceBook.follow(s, 18f, 90f).first)
        // Wobbling a little to the side still draws.
        s = TraceBook.follow(s, 48f, 17f).first; assertTrue(s.along > 0)
        val before = s.along; s = TraceBook.follow(s, 50f, 10f).first; assertEquals(before, s.along, "never backwards")
        s = TraceBook.traceStroke(s); assertEquals(1, s.stroke); assertEquals(0, s.along)
        // Far off the path nothing happens, however wide the pace.
        assertEquals(s, TraceBook.follow(s.copy(pace = 0), 90f, 50f).first.copy(pace = 1))
    }

    @Test fun strokesStartWhereChildrenAreTaught() {
        fun start(c: Char, k: Int = 0) = TraceBook.Glyphs.first { it.char == c }.strokes[k].let { it[0] to it[1] }
        assertTrue(start('L').second < 20f, "L starts at the top"); assertTrue(start('O').second < 15f, "O starts at the top"); assertTrue(start('C').first > 70f, "C starts on the right")
        assertTrue(start('1').second < 30f); assertTrue(start('7').first < 30f)
        for (g in TraceBook.Glyphs) for (sm in g.samples) for (k in 1 until sm.size / 2) assertTrue(hypot(sm[k * 2] - sm[k * 2 - 2], sm[k * 2 + 1] - sm[k * 2 - 1]) < TraceBook.STEP * 1.6f, "${g.char} has a gap")
    }

    @Test fun levelsAndEndless() {
        assertEquals('A', TraceBook.Glyphs[TraceBook.new(1).glyph].char); assertEquals('Z', TraceBook.Glyphs[TraceBook.new(26).glyph].char); assertEquals('1', TraceBook.Glyphs[TraceBook.new(27).glyph].char); assertEquals('A', TraceBook.Glyphs[TraceBook.new(37).glyph].char)
        var s = TraceBook.new(1, true, 3, 0); val seen = ArrayList<Int>()
        repeat(12) { k -> seen += s.glyph; while (!TraceBook.finished(s)) s = TraceBook.traceStroke(s); s = TraceBook.next(s, 77 + k); assertEquals(k + 1, s.done) }
        assertTrue(seen.windowed(4).all { it.toSet().size == 4 }, "no letter twice in a row of four: $seen")
        s = TraceBook.follow(s, TraceBook.pen(s)!!.first + 1f, TraceBook.pen(s)!!.second).first
        assertEquals(s, GameSaveJson.decodeFromString(TraceState.serializer(), GameSaveJson.encodeToString(TraceState.serializer(), s)))
        assertTrue(TraceBook.hint(TraceBook.new(1))!!.contains("green dot"))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, strokes: Int, along: Int = 0, endless: Boolean = false, pace: Int = 1): String {
            var s = TraceBook.new(level, endless, 4, pace); repeat(strokes) { if (!TraceBook.finished(s)) s = TraceBook.traceStroke(s) }; s = s.copy(along = along)
            return GameSaveJson.encodeToString(TraceState.serializer(), s)
        }
        GameScreen("trace", g, false).use { s -> s.wait(900); s.shot("start"); s.tap(.17f, .94f); s.wait(1200); s.shot("demo") }
        GameScreen("trace2", g, false, level = 2, save = at(2, 1, 40)).use { s -> s.wait(300); s.shot("mid") }
        GameScreen("trace5", g, true, level = 5, save = at(5, 2)).use { s -> s.wait(300); s.shot("dark") }
        GameScreen("trace12", g, false, level = 12, save = at(12, 0, 30)).use { s -> s.wait(300); s.shot("letterL") }
        GameScreen("trace30", g, false, level = 30, save = at(30, 0)).use { s -> s.wait(300); s.shot("number") }
        GameScreen("trace", g, false, endless = true, save = at(1, 0, 0, true, 0)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("trace", g, false, 1280, 800, 1f, level = 15, save = at(15, 1, 30)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("trace", g, true, 2340, 1080, 2.75f, level = 19, save = at(19, 0, 50)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("trace", g, false, 720, 1280, 2.1f, level = 8, save = at(8, 1)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("trace", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "trace_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
