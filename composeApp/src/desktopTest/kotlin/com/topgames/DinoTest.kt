package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.ui.games.drawDinoAlive
import com.topgames.ui.games.drawDinoBones

class DinoTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_dino_dig", title = "Dino Dig", subtitle = "Dig up bones and build a dinosaur")

    /** Digs like a child: brushes the pit row by row and taps every rock, then puts the bones in place. */
    private fun dig(start: DinoState): Pair<DinoState, Int> {
        var s = start; var moves = 0
        while (s.stage == 0) {
            val c = Dino.hintCell(s) ?: error("no hint while digging")
            s = if (s.rock[c] > 0) Dino.hammer(s, c) else Dino.brush(s, listOf(c)); moves++
            assertTrue(moves < 2000, "stuck digging")
        }
        return s to moves
    }

    @Test fun everyDigCanBeFinished() {
        for (level in 1..30) for (seed in 1..20) {
            val s0 = Dino.new(level, false, seed); assertTrue(s0.isUsable, "level $level seed $seed: $s0")
            // No two bones touch, so each is dug up on its own.
            val cells = s0.bones.map { it.cells(Dino.COLS).toSet() }
            for (a in cells.indices) for (b in a + 1 until cells.size) assertTrue(cells[a].intersect(cells[b]).isEmpty())
            var (s, _) = dig(s0); assertEquals(1, s.stage); assertTrue(s.found.all { it })
            // The wrong bone never fits; the right one always does.
            for (b in s.bones.indices) for (slot in s.bones.indices) if (b != slot) assertNull(Dino.place(s, b, slot))
            while (!Dino.won(s)) { val (b, _) = Dino.hint(s)!!; s = Dino.place(s, b, b)!! }
            assertNull(Dino.hint(s)); assertEquals(1f, Dino.progress(s))
        }
        assertEquals(3, Dino.new(1).bones.size); assertTrue(Dino.new(1).rock.all { it == 0 }, "no rock at first"); assertTrue(Dino.new(9, false, 4).rock.any { it > 0 })
        // Early digs are quick; later ones take a little longer but are never long.
        assertTrue(dig(Dino.new(1, false, 3)).second < dig(Dino.new(12, false, 3)).second)
        assertTrue(dig(Dino.new(30, false, 3)).second < 400)
    }

    @Test fun anyToolAnywhere() {
        var s = Dino.new(9, false, 4); val rockCell = s.rock.indexOfFirst { it > 0 }
        val same = Dino.brush(s, listOf(rockCell)); assertEquals(s.rock, same.rock, "the brush does not break rock")
        s = Dino.hammer(s, rockCell); assertTrue(s.rock[rockCell] < Dino.HARD)
        val sandCell = s.sand.indices.first { s.rock[it] == 0 && (it - 1 !in s.rock.indices || s.rock.getOrElse(it - 1) { 0 } == 0) && s.rock.getOrElse(it + 1) { 0 } == 0 && s.rock.getOrElse(it - Dino.COLS) { 0 } == 0 && s.rock.getOrElse(it + Dino.COLS) { 0 } == 0 }
        val before = s.sand[sandCell]; s = Dino.hammer(s, sandCell); assertEquals(before - 1, s.sand[sandCell], "the hammer knocks sand too")
        assertNotNull(Dino.hint(s))
    }

    @Test fun endlessAndSaving() {
        for (pace in 0..2) { var s = Dino.new(1, true, 3, pace)
            repeat(5) { k -> assertTrue(s.isUsable); var d = dig(s).first; while (!Dino.won(d)) d = Dino.place(d, Dino.hint(d)!!.first, Dino.hint(d)!!.first)!!; s = Dino.next(d, 40 + k); assertEquals(k + 1, s.done) } }
        var s = Dino.new(6, false, 2); repeat(30) { s = Dino.brush(s, listOf(it)) }
        assertEquals(s, GameSaveJson.decodeFromString(DinoState.serializer(), GameSaveJson.encodeToString(DinoState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, digSteps: Int, placed: Int = 0, endless: Boolean = false, pace: Int = 1): String {
            var s = Dino.new(level, endless, 6, pace); var k = 0
            while (s.stage == 0 && k < digSteps) { val c = Dino.hintCell(s)!!; s = if (s.rock[c] > 0) Dino.hammer(s, c) else Dino.brush(s, listOf(c)); k++ }
            if (digSteps >= 9999) { while (s.stage == 0) { val c = Dino.hintCell(s)!!; s = if (s.rock[c] > 0) Dino.hammer(s, c) else Dino.brush(s, listOf(c)) }; repeat(placed.coerceAtMost(s.bones.size - 1)) { val b = Dino.hint(s)!!.first; s = Dino.place(s, b, b)!! } }
            return GameSaveJson.encodeToString(DinoState.serializer(), s)
        }
        GameScreen("dino", g, false).use { s -> s.wait(600); s.shot("start")
            s.drag(.2f, .35f, .8f, .4f, 500); s.drag(.8f, .45f, .2f, .5f, 500); s.drag(.2f, .55f, .8f, .6f, 500); s.wait(200); s.shot("brushed")
            s.tap(.17f, .94f); s.wait(900); s.shot("hint") }
        GameScreen("dino5", g, false, level = 5, save = at(5, 40)).use { s -> s.wait(400); s.shot("rock"); s.tap(.62f, .79f); s.wait(100); s.tap(.5f, .5f); s.wait(200); s.shot("hammer") }
        GameScreen("dino3", g, false, level = 3, save = at(3, 9999, 2)).use { s -> s.wait(400); s.shot("build"); s.tap(.17f, .94f); s.wait(1200); s.shot("buildhint") }
        GameScreen("dino2", g, true, level = 2, save = at(2, 9999, 3)).use { s -> s.wait(400); s.shot("darkbuild") }
        for (kind in listOf(1, 3, 6, 7)) GameScreen("dino${kind + 1}", g, false, level = kind + 1, save = at(kind + 1, 9999, 6)).use { s -> s.wait(400); s.shot("almost") }
        GameScreen("dino", g, false, endless = true, save = at(1, 9999, 6, true, 2)).use { s -> s.wait(400); s.shot("endless") }
        GameScreen("dino", g, false, 1280, 800, 1f, level = 4, save = at(4, 30)).use { s -> s.wait(400); s.shot("desk") }
        GameScreen("dino", g, true, 2340, 1080, 2.75f, level = 4, save = at(4, 9999, 3)).use { s -> s.wait(400); s.shot("side") }
        GameScreen("dino", g, false, 720, 1280, 2.1f, level = 3, save = at(3, 20)).use { s -> s.wait(400); s.shot("small") }
        GameScreen("dino", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        // Every kind alive and as bones, for a close look at the art.
        val art = androidx.compose.ui.ImageComposeScene(1600, 1000, Density(1f)) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color(0xFFF6E8D2))
                for (k in 0 until 8) { val o = Offset((k % 4) * 400f, (k / 4) * 500f)
                    drawDinoAlive(k, o + Offset(10f, 0f), 380f, k % 3 == 1, if (k % 4 == 0) .8f else 0f)
                    drawDinoBones(k, o + Offset(10f, 230f), 380f, (0..6).toList()) }
            }
        }
        File(dir, "dino_art.png").writeBytes(art.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes); art.close()
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "dino_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
