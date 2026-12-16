package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class CrayonTest {
    private val game get() = GameCatalog500.byId("kids_travel_coloring")!!

    /** A small child with a paint pot: follows the hint, picks a colour and taps the place the hint points at. */
    private fun play(start: CrayonState, limit: Int = 60): Pair<CrayonState, Int> {
        var s = start; var taps = 0
        while (!CrayonBook.won(s) && taps < limit) {
            val (r, text) = CrayonBook.hint(s)!!; assertTrue(text.length in 12..90, text)
            val (x, y) = CrayonBook.spot(s.pic.page, r); assertEquals(r, CrayonBook.regionAt(s.pic.page, x, y), "the hint points at ${CrayonBook.Pages[s.pic.page].regions[r].name} on ${CrayonBook.Pages[s.pic.page].name}")
            s = CrayonBook.fill(s.copy(colour = (taps * 5) % 14), r); taps++
        }
        return s to taps
    }

    @Test fun everyPageCanBeFinished() {
        val out = ArrayList<String>()
        for ((i, p) in CrayonBook.Pages.withIndex()) {
            assertTrue(p.regions.size in 5..18, "${p.name} has ${p.regions.size} parts")
            for ((j, r) in p.regions.withIndex()) {
                assertTrue(r.area > 4f, "${p.name}: ${r.name} is too small to tap (${r.area})")
                val (x, y) = CrayonBook.spot(i, j); assertEquals(j, CrayonBook.regionAt(i, x, y), "${p.name}: ${r.name} cannot be reached")
            }
            val (s, taps) = play(CrayonBook.new(1).copy(pic = CrayonBook.blank(i)))
            assertTrue(CrayonBook.won(s)); assertEquals(p.regions.size, taps); out += "${p.name}:${p.regions.size}"
        }
        println(out.joinToString(" ")); println("order " + CrayonBook.Order.map { CrayonBook.Pages[it].name })
    }

    @Test fun levelsGrowGently() {
        val sizes = (1..CrayonBook.Pages.size).map { CrayonBook.Pages[CrayonBook.pageFor(it)].regions.size }
        assertTrue(sizes.zipWithNext().all { (a, b) -> b >= a }, "levels go from few parts to many: $sizes")
        assertTrue(sizes.first() <= 7); assertEquals(CrayonBook.pageFor(1), CrayonBook.pageFor(1 + CrayonBook.Pages.size), "the book starts again")
        for (pace in 0..2) assertTrue(CrayonBook.pagesFor(pace).size >= 5)
        for (level in listOf(1, 5, 14, 99, 500)) { val s = CrayonBook.new(level, false, level); assertTrue(s.isUsable); assertTrue(play(s).first.let(CrayonBook::won)) }
    }

    @Test fun crayonColoursAPartWhenItIsMostlyCovered() {
        var s = CrayonBook.new(1); val page = s.pic.page; val sky = 0; assertFalse(CrayonBook.coloured(s.pic, sky))
        // Scribble back and forth over the sky the way a child would.
        for (row in 0 until 16) { val y = 3f + row * 4.4f; val pts = (0..24).map { k -> CrayonBook.pack(if (row % 2 == 0) k * 4f else 100f - k * 4f, y) }; s = CrayonBook.mark(s, sky, pts) }
        assertTrue(CrayonBook.cover(s.pic, sky) >= .4f, "cover ${CrayonBook.cover(s.pic, sky)}"); assertTrue(CrayonBook.coloured(s.pic, sky))
        // A small dab does not count yet.
        val one = CrayonBook.mark(CrayonBook.new(1), 1, listOf(CrayonBook.pack(50f, 90f))); assertFalse(CrayonBook.coloured(one.pic, 1))
        assertEquals(page, s.pic.page)
    }

    @Test fun undoPutsEverythingBack() {
        var s = CrayonBook.new(3, false, 4); val start = s.pic
        s = CrayonBook.fill(s.copy(colour = 2), 0); s = CrayonBook.fill(s.copy(colour = 5), 0); s = CrayonBook.mark(s, 1, listOf(CrayonBook.pack(10f, 90f), CrayonBook.pack(20f, 92f)))
        s = CrayonBook.stick(s, 40f, 40f, 3); assertEquals(1, s.pic.stickers.size)
        s = CrayonBook.undo(s); assertTrue(s.pic.stickers.isEmpty()); s = CrayonBook.undo(s); assertTrue(s.pic.marks.isEmpty())
        s = CrayonBook.undo(s); assertEquals(2, s.pic.fills[0]); s = CrayonBook.undo(s); assertEquals(start.fills, s.pic.fills); assertEquals(s, CrayonBook.undo(s))
        assertSame(s, CrayonBook.fill(s, 99)); assertNull(CrayonBook.regionAt(s.pic.page, -1f, 50f))
    }

    @Test fun regionsFollowTheLines() {
        // The car: the hub sits on the wheel, the wheel on the road, the window on the roof.
        val car = CrayonBook.Pages.indexOfFirst { it.name == "car" }; val names = CrayonBook.Pages[car].regions.map { it.name }
        assertEquals("a hub", names[CrayonBook.regionAt(car, 30f, 66f)!!]); assertEquals("a wheel", names[CrayonBook.regionAt(car, 30f, 73f)!!])
        assertEquals("the road", names[CrayonBook.regionAt(car, 50f, 90f)!!]); assertEquals("a window", names[CrayonBook.regionAt(car, 42f, 38f)!!])
        // A stripe only where it is on the fish.
        val fish = CrayonBook.Pages.indexOfFirst { it.name == "fish" }; val fn = CrayonBook.Pages[fish].regions.map { it.name }
        assertEquals("a stripe", fn[CrayonBook.regionAt(fish, 39f, 50f)!!]); assertEquals("the water", fn[CrayonBook.regionAt(fish, 39f, 25f)!!])
    }

    @Test fun endlessGoesOnAndSaves() {
        var s = CrayonBook.new(1, true, 7, 2); assertTrue(s.pic.page in CrayonBook.pagesFor(2))
        repeat(5) { k -> s = play(s).first; assertTrue(CrayonBook.won(s)); val before = s.pic.page; s = CrayonBook.next(s, 100 + k); assertNotEquals(before, s.pic.page); assertEquals(k + 1, s.done); assertFalse(CrayonBook.won(s)) }
        s = CrayonBook.mark(CrayonBook.fill(s, 2), 0, listOf(CrayonBook.pack(5f, 5f), CrayonBook.pack(9f, 7f))); s = CrayonBook.stick(s, 30f, 30f, 5)
        assertEquals(s, GameSaveJson.decodeFromString(CrayonState.serializer(), GameSaveJson.encodeToString(CrayonState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, parts: Int, endless: Boolean = false, pace: Int = 1, tool: Int = 0, stickers: Int = 0, scribble: Boolean = false): String {
            var s = CrayonBook.new(level, endless, 5, pace).copy(tool = tool); val look = CrayonBook.Pages[s.pic.page].look
            for (r in 0 until parts.coerceAtMost(s.pic.fills.size)) s = CrayonBook.fill(s, r, look[r])
            if (scribble) for (row in 0 until 5) s = CrayonBook.mark(s.copy(colour = 9), s.pic.fills.size - 1, (0..30).map { k -> val (x, y) = CrayonBook.spot(s.pic.page, s.pic.fills.size - 1); CrayonBook.pack(x - 8f + k * .5f, y - 4f + row * 2f + kotlin.math.sin(k * .9f) * 1.5f) })
            repeat(stickers) { k -> s = CrayonBook.stick(s, 15f + k * 22f, 12f + (k % 2) * 8f, k * 3 % 12, k * 7 - 10) }
            return GameSaveJson.encodeToString(CrayonState.serializer(), s)
        }
        GameScreen("crayon", g, false).use { s -> s.shot("start"); s.tap(.5f, .3f); s.wait(120); s.shot("fill"); s.wait(500); s.shot("filled"); s.tap(.2f, .94f); s.wait(600); s.shot("hint") }
        GameScreen("crayon5", g, false, level = 5, save = at(5, 5, tool = 1, scribble = true)).use { s -> s.drag(.3f, .25f, .6f, .3f, 500); s.drag(.6f, .3f, .3f, .34f, 500); s.wait(200); s.shot("crayon") }
        GameScreen("crayon10", g, true, level = 10, save = at(10, 9, stickers = 4)).use { s -> s.wait(300); s.shot("dark") }
        GameScreen("crayon12", g, false, level = 12, save = at(12, 10, tool = 2, stickers = 3)).use { s -> s.wait(300); s.shot("stickers") }
        // The last part of the balloons page, found on screen from where the paper sits (about 9% to 87% across, 26% to 64% down).
        val two = CrayonBook.new(2); val last = two.pic.fills.size - 1; val (lx, ly) = CrayonBook.spot(two.pic.page, last)
        GameScreen("crayon2", g, false, level = 2, save = at(2, last)).use { s -> s.wait(300); s.tap(.087f + .783f * lx / 100f, .26f + .378f * ly / 100f); s.wait(500); s.shot("win"); s.wait(2400); s.shot("result") }
        GameScreen("crayon", g, false, endless = true, save = at(1, 99, true, 2, stickers = 2)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("crayon", g, false, 1280, 800, 1f, level = 7, save = at(7, 4)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("crayon", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 5, tool = 2)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("crayon", g, false, 720, 1280, 2.1f, level = 3, save = at(3, 3)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("crayon", g, false, level = 4, save = at(4, 2)).use { s -> s.press(.86f, .94f); s.wait(1400); s.release(.86f, .94f); s.wait(400); s.shot("grownups") }
        GameScreen("crayon", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "crayon_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
