package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class SorterTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_shape_sorter", title = "Shape Sorter", subtitle = "Drop the shapes into the toy truck")

    @Test fun everyTruckCanBeFilled() {
        for (level in 1..30) for (seed in 1..15) {
            var s = Sorter.new(level, false, seed); assertTrue(s.isUsable, "level $level seed $seed: $s"); assertEquals(s.holes.size, s.holes.toSet().size, "no two holes the same")
            // Every block has exactly one kind of hole; a block never fits a hole of another shape.
            for (b in s.blocks.indices) for (h in s.holes.indices) if (s.blocks[b].shape != s.holes[h].shape) assertFalse(Sorter.fits(s, b, h))
            var n = 0; while (!Sorter.won(s)) { val (b, _) = Sorter.hint(s)!!; val h = Sorter.homeOf(s, b); assertTrue(h >= 0); s = Sorter.put(s, b, h)!!; n++ }
            assertEquals(s.holes.size, n); assertNull(Sorter.hint(s))
        }
        assertEquals(2, Sorter.new(1).holes.size); assertFalse(Sorter.new(3).colours); assertTrue(Sorter.new(6).colours)
        assertTrue(Sorter.new(8, false, 3).holes.any { !it.big }, "sizes come in at level 8")
    }

    @Test fun coloursMatterOnlyWhenAsked() {
        val s = Sorter.new(7, false, 5); assertTrue(s.colours)
        for (b in s.blocks.indices) { val good = s.holes.indices.filter { Sorter.fits(s, b, it) }; assertEquals(1, good.size); assertEquals(s.blocks[b], s.holes[good[0]]) }
        assertNull(Sorter.put(s, 0, s.holes.indices.first { !Sorter.fits(s, 0, it) }))
        assertTrue(Sorter.hintFor(s, 0).second.contains(Sorter.ColourNames[s.blocks[0].colour]))
    }

    @Test fun endlessAndSaving() {
        for (pace in 0..2) { var s = Sorter.new(1, true, 3, pace)
            repeat(5) { k -> assertTrue(s.holes.size in when (pace) { 0 -> 2..3; 1 -> 3..4; else -> 5..6 }); while (!Sorter.won(s)) { val b = Sorter.hint(s)!!.first; s = Sorter.put(s, b, Sorter.homeOf(s, b))!! }; s = Sorter.next(s, 40 + k); assertEquals(k + 1, s.done) } }
        var s = Sorter.new(9, false, 2); s = Sorter.put(s, 0, Sorter.homeOf(s, 0))!!
        assertEquals(s, GameSaveJson.decodeFromString(SorterState.serializer(), GameSaveJson.encodeToString(SorterState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, filled: Int, endless: Boolean = false, pace: Int = 1): String {
            var s = Sorter.new(level, endless, 6, pace); repeat(filled) { val b = Sorter.hint(s)!!.first; s = Sorter.put(s, b, Sorter.homeOf(s, b))!! }
            return GameSaveJson.encodeToString(SorterState.serializer(), s)
        }
        GameScreen("sorter", g, false).use { s -> s.wait(1200); s.shot("start"); s.tap(.17f, .94f); s.wait(900); s.shot("hint") }
        GameScreen("sorter4", g, false, level = 4, save = at(4, 2)).use { s -> s.wait(300); s.shot("mid") }
        GameScreen("sorter7", g, true, level = 7, save = at(7, 1)).use { s -> s.wait(300); s.shot("dark") }
        GameScreen("sorter8", g, false, level = 8, save = at(8, 1)).use { s -> s.wait(300); s.shot("sizes") }
        GameScreen("sorter12", g, false, level = 12, save = at(12, 3)).use { s -> s.wait(300); s.shot("six") }
        GameScreen("sorter", g, false, endless = true, save = at(1, 1, true, 2)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("sorter", g, false, 1280, 800, 1f, level = 9, save = at(9, 2)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("sorter", g, true, 2340, 1080, 2.75f, level = 5, save = at(5, 1)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("sorter", g, false, 720, 1280, 2.1f, level = 3, save = at(3, 1)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("sorter", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "sorter_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
