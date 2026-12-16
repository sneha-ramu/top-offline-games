package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class SquishTest {
    private val game get() = GameCatalog500.byId("silicone_pop_it_3d")!!

    @Test fun trayShapesHaveBubbles() {
        for (shape in 0 until Squish.SHAPES) for (across in 5..9) { val b = Squish.layout(shape, across); assertTrue(b.size in 6..80, "shape $shape across $across has ${b.size}")
            for (i in b.indices) for (j in i + 1 until b.size) assertTrue(kotlin.math.hypot(b[i].x - b[j].x, b[i].y - b[j].y) > 1.6f / across, "bubbles overlap") }
    }

    @Test fun everyLevelIsFinishedByPopping() {
        for (level in 1..30) for (seed in 1..8) {
            var s = Squish.new(level, false, seed); assertTrue(s.isUsable); var flips = 0
            while (!Squish.won(s)) {
                val i = s.down.indexOfFirst { !it }
                s = if (i >= 0) Squish.press(s, i) else { flips++; Squish.flip(s) }
                assertTrue(flips < 6)
            }
            if (s.marks.isEmpty()) assertEquals(s.need - 1, flips) else assertEquals(0, flips)
            assertNull(Squish.hint(s)); assertEquals(1f, Squish.progress(s))
        }
        // Pressing a bubble twice does nothing more, and every bubble can be found by touch.
        val s = Squish.new(4, false, 2); val p = Squish.press(s, 3); assertSame(p, Squish.press(p, 3))
        for ((i, b) in s.bubbles.withIndex()) assertEquals(i, Squish.at(s, b.x, b.y))
        assertNull(Squish.at(s, 1.4f, 1.4f))
    }

    @Test fun flipAnyTime() {
        var s = Squish.new(5, false, 3); s = Squish.press(Squish.press(s, 0), 1)
        val f = Squish.flip(s); assertEquals(s.down.map { !it }, f.down); assertEquals(1, f.flips)
        assertTrue(Squish.hint(Squish.new(1))!!.contains("stick up"))
    }

    @Test fun endlessAndSaving() {
        for (pace in 0..2) { var s = Squish.new(1, true, 6, pace); val first = s.shape; var shapes = 1
            repeat(8) { k -> s.bubbles.indices.forEach { s = Squish.press(s, it) }; assertEquals(k + 1, s.done); val before = s.seed; s = Squish.flip(s); if (s.seed != before) shapes++ ; assertFalse(Squish.won(s)) }
            assertTrue(shapes >= 3, "new trays keep coming ($shapes, first $first)") }
        val s = Squish.press(Squish.new(6, false, 2), 4)
        assertEquals(s, GameSaveJson.decodeFromString(SquishState.serializer(), GameSaveJson.encodeToString(SquishState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, pressed: Int, endless: Boolean = false, pace: Int = 1, flip: Boolean = false): String {
            var s = Squish.new(level, endless, 7, pace); repeat(pressed) { s = Squish.press(s, (it * 7) % s.bubbles.size) }; if (flip) s = Squish.flip(s)
            return GameSaveJson.encodeToString(SquishState.serializer(), s)
        }
        GameScreen("squish", g, false).use { s -> s.wait(400); s.shot("start"); s.drag(.2f, .42f, .8f, .45f, 500); s.tap(.5f, .55f); s.wait(60); s.shot("popped"); s.tap(.5f, .94f); s.wait(900); s.shot("hint") }
        GameScreen("squish2", g, false, level = 2, save = at(2, 12)).use { s -> s.wait(400); s.shot("half"); s.tap(.17f, .94f); s.wait(120); s.wait(200); s.shot("turning"); s.wait(600); s.shot("turned") }
        GameScreen("squish3", g, false, level = 3, save = at(3, 4)).use { s -> s.wait(400); s.shot("stars") }
        for (lv in listOf(4, 5, 6, 7, 8)) GameScreen("squish$lv", g, lv % 2 == 0, level = lv, save = at(lv, lv * 3)).use { s -> s.wait(400); s.shot("tray") }
        GameScreen("squish", g, false, endless = true, save = at(1, 10, true, 2)).use { s -> s.wait(400); s.shot("endless") }
        GameScreen("squish", g, false, 1280, 800, 1f, level = 4, save = at(4, 9)).use { s -> s.wait(400); s.shot("desk") }
        GameScreen("squish", g, true, 2340, 1080, 2.75f, level = 9, save = at(9, 20)).use { s -> s.wait(400); s.shot("side") }
        GameScreen("squish", g, false, 720, 1280, 2.1f, level = 3, save = at(3, 3)).use { s -> s.wait(400); s.shot("small") }
        GameScreen("squish", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "squish_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
