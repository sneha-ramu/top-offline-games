package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class BalloonTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_balloon_pop", title = "Balloon Pop", subtitle = "Pop the balloons the sign shows")

    /** A child who pops every balloon that comes, right or wrong, finishes every level, and soon. */
    @Test fun everyLevelIsFinishedByPoppingWhatComes() {
        for (level in 1..40) for (seed in 1..12) {
            var s = Balloon.new(level, false, seed); assertTrue(s.isUsable, "level $level seed $seed: $s")
            assertTrue(s.targets.toSet().size == s.targets.size && s.targets.all { it in s.pool })
            var n = 0; var gap = 0
            while (!Balloon.won(s)) {
                val (s2, b) = Balloon.release(s); s = s2; n++
                assertEquals(s.kind, b.kind); assertTrue(b.value in s.pool)
                gap = if (Balloon.isTarget(s, b)) 0 else gap + 1; assertTrue(gap <= 2, "the target never waits more than two balloons")
                s = Balloon.pop(s, b)
            }
            assertTrue(n <= Balloon.total(s) * 3, "level $level seed $seed took $n balloons")
            assertNull(Balloon.hint(s)); assertEquals(1f, Balloon.progress(s))
        }
    }

    @Test fun onlyTheSignCounts() {
        var s = Balloon.new(5, false, 3); val t = Balloon.target(s)!!
        val wrong = BalloonRide(s.kind, s.pool.first { it != t }, 0); val right = BalloonRide(s.kind, t, 0)
        s = Balloon.pop(s, wrong); assertEquals(0, s.got); assertEquals(1, s.popped)
        s = Balloon.pop(s, right); assertEquals(1, s.got)
        repeat(s.need - 1) { s = Balloon.pop(s, right) }; assertEquals(1, s.step); assertEquals(0, s.got)
        assertTrue(Balloon.hint(s)!!.isNotBlank())
        // Levels rise gently: colours first, then shapes, numbers and letters, a few more kinds in the sky as they go.
        assertEquals(0, Balloon.new(1).kind); assertEquals(2, Balloon.new(1).pool.size); assertEquals(1, Balloon.new(3).kind); assertEquals(2, Balloon.new(4).kind); assertEquals(3, Balloon.new(8).kind)
        assertTrue(Balloon.speed(Balloon.new(1)) < Balloon.speed(Balloon.new(20)))
        assertTrue((1..60).all { Balloon.speed(Balloon.new(it)) <= .13f && Balloon.crowd(Balloon.new(it)) <= 7 })
    }

    @Test fun endlessAndSaving() {
        for (pace in 0..2) { var s = Balloon.new(1, true, 3, pace)
            repeat(6) { k -> var guard = 0; while (!Balloon.won(s)) { val (s2, b) = Balloon.release(s); s = Balloon.pop(s2, b); assertTrue(guard++ < 40) }; s = Balloon.next(s, 40 + k); assertEquals(k + 1, s.done); assertTrue(s.isUsable) } }
        var s = Balloon.new(9, false, 2); repeat(5) { val (s2, b) = Balloon.release(s); s = Balloon.pop(s2, b) }
        assertEquals(s, GameSaveJson.decodeFromString(BalloonState.serializer(), GameSaveJson.encodeToString(BalloonState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, pops: Int, endless: Boolean = false, pace: Int = 1): String {
            var s = Balloon.new(level, endless, 6, pace); var k = 0
            while (Balloon.poppedRight(s) < pops && k++ < 200) { val (s2, b) = Balloon.release(s); s = if (Balloon.isTarget(s2, b)) Balloon.pop(s2, b) else s2 }
            return GameSaveJson.encodeToString(BalloonState.serializer(), s)
        }
        GameScreen("balloon", g, false).use { s -> s.wait(2500); s.shot("start")
            // Tap across the sky: some taps catch a balloon and pop it.
            for (y in listOf(.55f, .62f, .7f)) for (x in listOf(.2f, .35f, .5f, .65f, .8f)) s.tap(x, y)
            s.wait(120); s.shot("pop"); s.tap(.17f, .94f); s.wait(900); s.shot("hint") }
        GameScreen("balloon3", g, false, level = 3, save = at(3, 4)).use { s -> s.wait(2200); s.shot("shapes") }
        GameScreen("balloon7", g, true, level = 7, save = at(7, 3)).use { s -> s.wait(2200); s.shot("dark") }
        GameScreen("balloon8", g, false, level = 8, save = at(8, 2)).use { s -> s.wait(2200); s.shot("letters") }
        GameScreen("balloon", g, false, endless = true, save = at(1, 1, true, 2)).use { s -> s.wait(2200); s.shot("endless") }
        GameScreen("balloon", g, false, 1280, 800, 1f, level = 11, save = at(11, 2)).use { s -> s.wait(2200); s.shot("desk") }
        GameScreen("balloon", g, true, 2340, 1080, 2.75f, level = 5, save = at(5, 1)).use { s -> s.wait(2200); s.shot("side") }
        GameScreen("balloon", g, false, 720, 1280, 2.1f, level = 2, save = at(2, 1)).use { s -> s.wait(2200); s.shot("small") }
        GameScreen("balloon", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "balloon_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
