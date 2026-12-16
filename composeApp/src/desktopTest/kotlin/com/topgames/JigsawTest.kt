package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class JigsawTest {
    private val game get() = GameCatalog500.byId("kids_magnetic_jigsaw")!!

    @Test fun piecesFitTogether() {
        for (level in 1..20) for (seed in 1..20) { val s = Jigsaw.new(level, false, seed); assertTrue(s.isUsable); assertTrue(Jigsaw.fits(s), "level $level seed $seed")
            assertEquals(s.size, s.pieces.size); assertTrue(s.size in 4..24) }
        assertEquals(4, Jigsaw.new(1).size); assertEquals(24, Jigsaw.new(12).size)
        val sizes = (1..14).map { Jigsaw.new(it).size }; assertTrue(sizes.zipWithNext().all { (a, b) -> b >= a }, "$sizes")
    }

    @Test fun aBotFinishesEveryPuzzle() {
        for (level in listOf(1, 3, 6, 9, 12, 30)) {
            var s = Jigsaw.new(level, false, level * 7); var moves = 0
            while (!Jigsaw.won(s)) { val (i, text) = Jigsaw.hint(s)!!; assertTrue(text.startsWith("This piece goes")); s = Jigsaw.place(s, i)!!; moves++ }
            assertEquals(s.size, moves); assertNull(Jigsaw.hint(s)); assertEquals(3, Jigsaw.stars(s)); assertNull(Jigsaw.place(s, 0))
        }
    }

    @Test fun hintsGoCornersFirst() {
        val s = Jigsaw.new(5, false, 3); val (first, words) = Jigsaw.hint(s)!!; assertTrue("corner" in words, words)
        assertTrue(first == 0 || first == s.cols - 1 || first == s.size - 1 || first == s.size - s.cols)
    }

    @Test fun snappingIsForgiving() {
        assertTrue(Jigsaw.snaps(.3f, .3f)); assertTrue(Jigsaw.snaps(0f, .49f)); assertFalse(Jigsaw.snaps(.5f, .5f)); assertFalse(Jigsaw.snaps(1f, 0f))
        var s = Jigsaw.new(4, false, 2); s = Jigsaw.drop(s, 2, .3f, -.5f); assertTrue(s.pieces[2].free); assertEquals(-500, s.pieces[2].fy)
        s = Jigsaw.tidy(s); assertFalse(s.pieces[2].free)
    }

    @Test fun endlessAndSaving() {
        var s = Jigsaw.new(1, true, 5, 2); assertTrue(s.size >= 20)
        repeat(4) { k -> while (!Jigsaw.won(s)) s = Jigsaw.place(s, Jigsaw.hint(s)!!.first)!!; val pic = s.picture; s = Jigsaw.next(s, 50 + k); assertNotEquals(pic, s.picture); assertEquals(k + 1, s.done) }
        for (pace in 0..2) assertTrue(Jigsaw.new(1, true, 9, pace).size in when (pace) { 0 -> 4..9; 1 -> 12..16; else -> 20..24 })
        s = Jigsaw.drop(Jigsaw.place(s, 3)!!, 5, .4f, .6f)
        assertEquals(s, GameSaveJson.decodeFromString(JigsawState.serializer(), GameSaveJson.encodeToString(JigsawState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, placed: Int, endless: Boolean = false, pace: Int = 1, picture: Int = -1, loose: Boolean = false): String {
            var s = Jigsaw.new(level, endless, 4, pace, picture); repeat(placed) { s = Jigsaw.place(s, Jigsaw.hint(s)!!.first)!! }
            if (loose) s.pieces.indices.filter { !s.pieces[it].placed }.take(2).forEachIndexed { k, i -> s = Jigsaw.drop(s, i, .2f + k * .5f, -.4f) }
            return GameSaveJson.encodeToString(JigsawState.serializer(), s)
        }
        GameScreen("jigsaw", g, false).use { s -> s.wait(900); s.shot("start"); s.drag(.3f, .78f, .25f, .25f, 500); s.wait(500); s.shot("snap"); s.tap(.17f, .94f); s.wait(700); s.shot("hint") }
        GameScreen("jigsaw4", g, false, level = 4, save = at(4, 4, loose = true)).use { s -> s.wait(300); s.shot("mid") }
        GameScreen("jigsaw8", g, true, level = 8, save = at(8, 9)).use { s -> s.wait(300); s.shot("dark") }
        GameScreen("jigsaw12", g, false, level = 12, save = at(12, 15)).use { s -> s.wait(300); s.shot("big") }
        GameScreen("jigsaw2", g, false, level = 2, save = at(2, 5)).use { s -> s.wait(300); s.shot("last"); s.tap(.17f, .94f); s.wait(500); s.shot("lasthint") }
        GameScreen("jigsaw", g, false, endless = true, save = at(1, 3, true, 0)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("jigsaw", g, false, 1280, 800, 1f, level = 7, save = at(7, 5)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("jigsaw", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 4)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("jigsaw", g, false, 720, 1280, 2.1f, level = 3, save = at(3, 2)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("jigsaw", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "jigsaw_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
