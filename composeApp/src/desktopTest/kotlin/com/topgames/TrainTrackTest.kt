package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.TrainSet
import com.topgames.core.games.TrainState
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.random.Random
import kotlin.test.*

class TrainTrackTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_train_track", title = "Train Builder", subtitle = "Lay track, ride the train")

    /** Lays track along the hint, as a child following the dotted line would. */
    private fun built(s0: TrainState, most: Int = 30): TrainState { var s = s0; var guard = 0
        while (!TrainSet.joined(s) && guard++ < most) { val p = TrainSet.hintPath(s); for (k in 0 until p.size - 1) s = TrainSet.lay(s, p[k], p[k + 1]) }
        return s }

    @Test fun everyRouteCanBeJoinedAndTrackStaysWhole() {
        for (level in 1..30) for (seed in 1..8) {
            val s0 = TrainSet.new(level, false, seed * 31 + level); assertTrue(s0.isUsable, "level $level seed $seed"); assertEquals(TrainSet.stationsFor(level), s0.stations.size)
            assertEquals(s0.stations.size, s0.stations.toSet().size); assertTrue(s0.stations.all { s0.land[it] == 0 || s0.land[it] == 3 }, "stations on dry land")
            val s = built(s0); assertTrue(TrainSet.joined(s), "level $level seed $seed joins"); assertTrue(s.isUsable)
            val r = TrainSet.route(s); assertTrue(r.any { it.first == s.stations[0] })
            // A train resting at one end sets off from there, back the other way.
            val back = TrainSet.route(s, r.last().first); assertEquals(r.last().first, back.first().first); assertEquals(r.first().first, back.last().first)
            // The route really follows the track: each step leaves by a side the next comes in by.
            for (k in 0 until r.size - 1) { val (i, _, out) = r[k]; if (out != 0) { assertEquals(r[k + 1].first, TrainSet.step(s, i, out)); assertEquals(TrainSet.opposite(out), r[k + 1].second) } }
            val done = TrainSet.arrive(s, 5); assertTrue(TrainSet.won(done)); assertEquals(1f, TrainSet.progress(done))
            assertSame(done, TrainSet.lay(done, s.stations[0], s.stations[0] + 1), "a finished level keeps still")
        }
        // Random scribbles never break the track: at most two sides per tile, and both tiles always agree.
        val rnd = Random(3); var s = TrainSet.new(6, false, 9)
        repeat(3000) { val i = rnd.nextInt(s.cols * s.rows); val d = TrainSet.Dirs[rnd.nextInt(4)]; val j = TrainSet.step(s, i, d)
            s = if (rnd.nextInt(10) == 0) TrainSet.lift(s, i) else if (j >= 0) TrainSet.lay(s, i, j) else s
            assertTrue(s.isUsable, "after scribble $it"); TrainSet.route(s) }
        // A loop goes round once and comes home.
        var loop = TrainSet.new(1, true, 4); val c = loop.cols; val ring = listOf(c + 1, c + 2, 2 * c + 2, 2 * c + 1, c + 1)
        for (k in 0 until ring.size - 1) loop = TrainSet.lay(loop, ring[k], ring[k + 1])
        val lr = TrainSet.route(loop); assertEquals(lr.first().first, lr.last().first); assertEquals(5, lr.size)
        // Endless: new riders each trip, never won.
        val e = built(TrainSet.new(1, true, 7)); val e2 = TrainSet.arrive(e, 99); assertFalse(TrainSet.won(e2)); assertEquals(1, e2.trips)
        val back = GameSaveJson.decodeFromString(TrainState.serializer(), GameSaveJson.encodeToString(TrainState.serializer(), e2)); assertEquals(e2, back)
        assertFalse(e2.copy(track = e2.track.mapIndexed { i, v -> if (i == 0) 1 else v }).isUsable, "one-sided track is refused")
    }

    private fun shotAt(s: TrainState, w: Float = 1080f, h: Float = 2340f): (Int) -> Pair<Float, Float> = { i ->
        // The board is the middle of the phone screen; tiles fill it as the game lays them out.
        val bx = 32f; val by = 667f; val bw = 1016f; val bh = 1270f
        val tile = minOf(bw * .94f / s.cols, bh * .9f / s.rows); val gx = bx + bw / 2 - tile * s.cols / 2; val gy = by + bh * .52f - tile * s.rows / 2
        ((gx + (i % s.cols + .5f) * tile) / w) to ((gy + (i / s.cols + .5f) * tile) / h) }

    @Test fun playOnScreen() {
        GameScreen("tt", game, false, level = 1).use { sc ->
            sc.wait(1500); sc.shot("start")
            val s = TrainSet.new(1, false, 1) // level 1 always has the same two stations
            val at = shotAt(s); val a = at(s.stations[0]); val mid = at(s.stations[0] + 2); val b = at(s.stations[1])
            sc.drag(a.first, a.second, mid.first, mid.second, 500, hold = { sc.shot("drawing") }); sc.wait(400); sc.shot("half")
            sc.tap(.62f, .947f); sc.wait(900); sc.shot("hint")
            sc.drag(mid.first, mid.second, b.first, b.second, 500); sc.wait(1600); sc.shot("ride"); sc.wait(2500); sc.shot("aboard"); sc.wait(3000); sc.shot("won")
        }
        fun near(level: Int, seed: Int, endless: Boolean = false): TrainState { var s = TrainSet.new(level, endless, seed); var k = 0
            while (!TrainSet.joined(s) && k++ < (if (endless) 30 else 2)) { val p = TrainSet.hintPath(s); for (j in 0 until p.size - 1) s = TrainSet.lay(s, p[j], p[j + 1]) }
            return s }
        fun open(name: String, dark: Boolean, s: TrainState, w: Int = 1080, h: Int = 2340, d: Float = 2.75f) =
            GameScreen(name, game, dark, w, h, d, level = s.level, endless = s.endless, save = GameSaveJson.encodeToString(TrainState.serializer(), s))
        open("tt3", false, near(3, 11)).use { it.wait(1500); it.shot("river") }
        open("tt5", true, near(5, 12)).use { it.wait(1500); it.shot("hills") }
        open("tt9", false, near(9, 13)).use { it.wait(1500); it.shot("four") }
        open("tt", false, near(1, 14, true)).use { it.wait(1500); it.shot("endless"); it.tap(.5f, .5f); it.wait(100) }
        open("tt", false, near(4, 15), 1280, 800, 1f).use { it.wait(1500); it.shot("desk") }
        open("tt", true, near(6, 16), 2340, 1080).use { it.wait(1500); it.shot("side") }
        open("tt", false, near(3, 17), 720, 1280, 2.1f).use { it.wait(1500); it.shot("small") }
        open("tt", false, near(8, 18), 1600, 2560, 2f).use { it.wait(1500); it.shot("tablet") }
        GameScreen("tt", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(game)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "tt_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
