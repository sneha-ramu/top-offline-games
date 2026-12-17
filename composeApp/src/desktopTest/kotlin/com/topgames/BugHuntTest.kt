package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.BugHunt
import com.topgames.core.games.BugHuntState
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.*

class BugHuntTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_bug_hunt", title = "Bug Hunt", subtitle = "Find friendly bugs in the garden")

    @Test fun everyGardenHasItsBugsAndAnyOrderFinishes() {
        for (level in 1..30) for (seed in 1..10) {
            val s0 = BugHunt.new(level, false, seed * 7 + level); assertTrue(s0.isUsable, "level $level seed $seed")
            assertEquals(BugHunt.needFor(level), s0.want.sum()); assertEquals(BugHunt.coversFor(level), s0.covers.size); assertEquals(BugHunt.kindsFor(level), BugHunt.wanted(s0).size)
            for (a in s0.covers.indices) for (b in a + 1 until s0.covers.size) assertTrue(hypot(s0.covers[a].x - s0.covers[b].x, (s0.covers[a].y - s0.covers[b].y) * 1.2f) > .07f, "covers $a and $b overlap at level $level seed $seed")
            // Lift, put back and lift again in a random order: always finishes, never goes backwards.
            val r = Random(seed); var s = s0; var guard = 0; var best = 0f
            while (!BugHunt.done(s) && guard++ < 500) { val i = r.nextInt(s.covers.size); s = if (s.covers[i].lifted && r.nextInt(3) == 0) BugHunt.lower(s, i) else BugHunt.lift(s, i)
                assertTrue(s.isUsable); assertTrue(BugHunt.progress(s) >= best); best = BugHunt.progress(s) }
            assertTrue(BugHunt.done(s), "level $level seed $seed finishes"); assertTrue(BugHunt.won(s))
            // The hint always points at a wanted bug while one is left.
            var h = s0; var steps = 0; while (!BugHunt.done(h) && steps++ < 30) { val i = BugHunt.hint(h); assertTrue(i >= 0); h = BugHunt.lift(h, i) }; assertTrue(BugHunt.done(h)); assertEquals(-1, BugHunt.hint(h))
        }
        var e = BugHunt.new(1, true, 3); repeat(12) { var k = 0; while (!BugHunt.done(e) && k < 30) { e = BugHunt.lift(e, BugHunt.hint(e)); k++ }; assertFalse(BugHunt.won(e)); e = BugHunt.nextGarden(e, it + 5); assertTrue(e.isUsable) }
        assertEquals(12, e.gardens)
        val back = GameSaveJson.decodeFromString(BugHuntState.serializer(), GameSaveJson.encodeToString(BugHuntState.serializer(), e)); assertEquals(e, back)
        assertSame(e, BugHunt.lower(e, 0)); assertFalse(e.copy(covers = emptyList()).isUsable)
    }

    /** Where a cover sits on a 1080 x 2340 phone. */
    private fun spot(x: Float, y: Float) = ((32f + 1016f * (.02f + .96f * x)) / 1080f) to ((667f + 1270f * (.175f + .81f * y)) / 2340f)

    @Test fun playOnScreen() {
        val s0 = BugHunt.new(2, false, 77)
        val json = GameSaveJson.encodeToString(BugHuntState.serializer(), s0)
        GameScreen("bh", game, false, level = 2, save = json).use { sc ->
            sc.wait(1500); sc.shot("start")
            val bugs = s0.covers.indices.filter { s0.covers[it].bug >= 0 && s0.want[s0.covers[it].bug] > 0 }; val empty = s0.covers.indices.first { s0.covers[it].bug < 0 }
            val a = spot(s0.covers[bugs[0]].x, s0.covers[bugs[0]].y); sc.tap(a.first, a.second); sc.wait(350); sc.shot("lifted"); sc.wait(600); sc.shot("flying"); sc.wait(900); sc.shot("inbook")
            val b = spot(s0.covers[empty].x, s0.covers[empty].y); sc.tap(b.first, b.second); sc.wait(600); sc.shot("empty")
            // The magnifying glass lies at (.87, .09) of the garden.
            val g = spot(.87f, .09f); val to = spot(s0.covers[bugs[1]].x, s0.covers[bugs[1]].y); sc.drag(g.first, g.second, to.first, to.second, 600, hold = { sc.shot("lens") }); sc.wait(400); sc.shot("lensdown")
            sc.tap(.5f, .947f); sc.wait(800); sc.shot("hint")
            for (i in bugs.drop(1)) { val p = spot(s0.covers[i].x, s0.covers[i].y); sc.tap(p.first, p.second); sc.wait(250) }
            sc.wait(1600); sc.shot("done"); sc.wait(2500); sc.shot("won")
        }
        fun half(level: Int, seed: Int, endless: Boolean = false): BugHuntState { var s = BugHunt.new(level, endless, seed); repeat(s.want.sum() / 2) { s = BugHunt.lift(s, BugHunt.hint(s)) }; s.covers.indices.filter { it % 4 == 1 }.forEach { s = BugHunt.lift(s, it) }; return s }
        fun open(name: String, dark: Boolean, s: BugHuntState, w: Int = 1080, h: Int = 2340, d: Float = 2.75f) =
            GameScreen(name, game, dark, w, h, d, level = s.level, endless = s.endless, save = GameSaveJson.encodeToString(BugHuntState.serializer(), s))
        open("bh5", false, half(5, 31)).use { it.wait(1500); it.shot("five") }
        open("bh8", true, half(8, 32)).use { it.wait(1500); it.shot("night") }
        open("bh", false, half(1, 33, true)).use { it.wait(1500); it.shot("endless") }
        open("bh", false, half(4, 34), 1280, 800, 1f).use { it.wait(1500); it.shot("desk") }
        open("bh", true, half(6, 35), 2340, 1080).use { it.wait(1500); it.shot("side") }
        open("bh", false, half(3, 36), 720, 1280, 2.1f).use { it.wait(1500); it.shot("small") }
        open("bh", false, half(9, 37), 1600, 2560, 2f).use { it.wait(1500); it.shot("tablet") }
        GameScreen("bh", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(game)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "bh_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
