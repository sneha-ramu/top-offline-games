package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.hypot
import kotlin.test.*

class SpotterTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_spot_difference", title = "Spot the Difference", subtitle = "Find what changed between two pictures")

    @Test fun everyPictureIsFair() {
        val looks = HashSet<String>()
        for (level in 1..25) for (seed in 1..40) {
            val t0 = System.nanoTime(); val s = Spotter.new(level, false, seed); val ms = (System.nanoTime() - t0) / 1e6
            assertTrue(ms < 150, "making a picture took $ms ms"); assertTrue(s.isUsable)
            assertEquals(Spotter.count(level, false, 1), s.diffs.size)
            // Differences never overlap, so each tap means just one of them.
            for (a in s.diffs.indices) for (b in a + 1 until s.diffs.size) assertTrue(hypot(s.diffs[a].x - s.diffs[b].x, s.diffs[a].y - s.diffs[b].y) > s.diffs[a].r + s.diffs[b].r, "level $level seed $seed")
            // Each difference really is a change between the pictures, and nothing else changed.
            val l = s.left.toSet(); val r = s.right.toSet(); val changed = (l - r) + (r - l)
            for (d in s.diffs) assertTrue(changed.any { hypot(it.x - d.x, it.y - d.y) < .002f }, "difference at ${d.x},${d.y} shows nothing")
            for (c in changed) assertTrue(s.diffs.any { hypot(c.x - it.x, c.y - it.y) < .002f }, "a change with no circle")
            looks += s.left.joinToString { "${it.part}" }
            // Tapping each difference finds it.
            // A tap well away from every difference finds nothing and costs nothing.
            val away = (0..99).map { (it % 10) / 9f to (it / 10) / 9f }.first { (x, y) -> s.diffs.all { hypot(it.x - x, it.y - y) > it.r + .06f } }
            val (p0, none) = Spotter.tap(s, away.first, away.second); assertNull(none); var p = p0
            for ((i, d) in s.diffs.withIndex()) { val (s2, hit) = Spotter.tap(p, d.x + d.r * .7f, d.y); assertEquals(i, hit); p = s2 }
            assertTrue(Spotter.won(p)); assertNull(Spotter.hint(p)); assertEquals(3, Spotter.stars(p))
        }
        assertTrue(looks.size > 900, "hundreds of different pictures (${looks.size})")
        assertEquals(3, Spotter.new(1).diffs.size); assertEquals(7, Spotter.new(20).diffs.size)
    }

    @Test fun tappingTwiceAndHints() {
        var s = Spotter.new(4, false, 6); val d = s.diffs[2]
        s = Spotter.tap(s, d.x, d.y).first; val (again, hit) = Spotter.tap(s, d.x, d.y); assertNull(hit); assertEquals(1, again.found.size)
        val h = Spotter.hintDiff(again)!!; assertTrue(h !in again.found); assertTrue(Spotter.hint(again)!!.startsWith("Look"))
    }

    @Test fun endlessAndSaving() {
        for (pace in 0..2) { var s = Spotter.new(1, true, 3, pace); assertEquals(listOf(3, 5, 7)[pace], s.diffs.size)
            repeat(8) { k -> for (d in s.diffs) s = Spotter.tap(s, d.x, d.y).first; assertTrue(Spotter.won(s)); s = Spotter.next(s, 90 + k); assertEquals(k + 1, s.done); assertTrue(s.isUsable) } }
        val themes = (1..60).map { Spotter.new(1, true, it).theme }.toSet(); assertEquals(Spotter.THEMES, themes.size)
        val s = Spotter.tap(Spotter.new(7, false, 2), Spotter.new(7, false, 2).diffs[0].x, Spotter.new(7, false, 2).diffs[0].y).first
        assertEquals(s, GameSaveJson.decodeFromString(SpotterState.serializer(), GameSaveJson.encodeToString(SpotterState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, found: Int, endless: Boolean = false, pace: Int = 1, seed: Int = 5): String {
            var s = Spotter.new(level, endless, seed, pace); for (d in s.diffs.take(found)) s = Spotter.tap(s, d.x, d.y).first
            return GameSaveJson.encodeToString(SpotterState.serializer(), s)
        }
        GameScreen("spot", g, false, save = at(1, 0)).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .3f); s.wait(100); s.shot("tap"); s.tap(.17f, .94f); s.wait(900); s.shot("hint") }
        for (lv in 2..5) GameScreen("spot$lv", g, lv == 5, level = lv, save = at(lv, lv - 2)).use { s -> s.wait(800); s.shot("found") }
        GameScreen("spot", g, false, endless = true, save = at(1, 2, true, 2, 9)).use { s -> s.wait(800); s.shot("endless") }
        GameScreen("spot", g, false, 1280, 800, 1f, level = 6, save = at(6, 3)).use { s -> s.wait(800); s.shot("desk") }
        GameScreen("spot", g, true, 2340, 1080, 2.75f, level = 9, save = at(9, 2)).use { s -> s.wait(800); s.shot("side") }
        GameScreen("spot", g, false, 720, 1280, 2.1f, level = 3, save = at(3, 1)).use { s -> s.wait(800); s.shot("small") }
        GameScreen("spot", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "spot_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
