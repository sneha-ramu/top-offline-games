package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.hypot
import kotlin.test.*

class DoggyGuardTest {
    private fun playKnown(sh: DoggyShape, seed: Int): DoggyRun { val r = DoggyRun(sh, seed); r.drawKnown(); var n = 0; while (!r.over && n++ < 120 * 20) r.step(1f / Doggy.HZ); assertTrue(r.over); return r }

    @Test fun everyMadeShapeIsSafeWithItsLine() {
        for ((i, sh) in Doggy.made.withIndex()) for (seed in 0 until 8) { val r = playKnown(sh, seed * 31 + 5); assertTrue(r.safe, "shape ${i + 1} ${sh.name}, flight $seed: stung at ${r.stungAt}, line rests at ${r.cx},${r.cy} angle ${r.angle}") }
    }

    @Test fun everyLevelIsSafeWithItsLine() {
        val names = HashMap<String, Int>()
        for (level in (1..120) + listOf(200, 500)) { val sh = Doggy.shape(Doggy.new(level, false, 0)); names.merge(sh.name, 1, Int::plus); for (seed in listOf(3, 77, 1234)) assertTrue(playKnown(sh, seed).safe, "level $level ${sh.name} flight $seed") }
        println("shapes: $names")
    }

    /** With no line at all the bees reach the puppy, so every shape needs a line. */
    @Test fun withoutALineThePuppyIsStung() { for (sh in Doggy.made) { val r = DoggyRun(sh, 9); r.draw(.3f, .3f); r.draw(.9f, .3f); r.finish(); var n = 0; while (!r.over && n++ < 120 * 20) r.step(1f / Doggy.HZ); assertFalse(r.safe, sh.name) } }

    @Test fun theLineFallsAndRests() {
        val sh = Doggy.made[0]; val r = DoggyRun(sh, 1); for (x in 30..70) r.draw(x / 10f, 5f); r.finish(); val y0 = r.cy; var n = 0; while (!r.resting && n++ < 120 * 8) r.step(1f / Doggy.HZ)
        assertTrue(r.resting, "never settles"); assertTrue(r.cy > y0 + 5f, "did not fall: ${r.cy}"); assertTrue(r.cy < Doggy.GROUND, "fell through: ${r.cy}")
    }

    @Test fun noLineThroughBlocks() { val sh = Doggy.made[3]; val r = DoggyRun(sh, 1); assertTrue(r.draw(1f, 10f)); assertFalse(r.draw(1f, 12.5f), "drew into the ground block"); assertFalse(r.draw(sh.dogX, sh.dogY)) }

    @Test fun inkRunsOut() { val r = DoggyRun(Doggy.made[0], 1); var x = .5f; var y = 1f; var dir = 1; while (r.inkLeft > 0f && y < 10f) { if (!r.draw(x, y)) break; x += dir * .5f; if (x > 9.5f || x < .5f) { dir = -dir; y += .5f } }; assertTrue(r.length <= Doggy.INK + .01f) }

    @Test fun shortLinesEarnStars() { val sh = Doggy.made[0]; assertEquals(3, Doggy.stars(Doggy.length(sh.known), sh)); assertEquals(1, Doggy.stars(Doggy.INK, sh)) }

    @Test fun endlessGivesNewShapes() { val seen = (0 until 12).map { Doggy.shape(DoggyState(1, true, 42, saved = it)) }; assertTrue(seen.map { it.dogX to it.blocks.size }.toSet().size > 6) }

    @Test fun saveCarriesOn() { val s = DoggyState(7, false, 5, 0, 2); assertEquals(s, GameSaveJson.decodeFromString(DoggyState.serializer(), GameSaveJson.encodeToString(DoggyState.serializer(), s))) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("save_the_doggy_bees")!!
        // Draws the known line on screen: the field fills the board, so map field points to the screen through the board's box.
        fun drawKnown(s: GameScreen, sh: DoggyShape, box: FloatArray) { val p = sh.known; val pts = p.map { (x, y) -> (box[0] + x / Doggy.W * (box[2] - box[0])) to (box[1] + y / Doggy.H * (box[3] - box[1])) }
            s.press(pts[0].first, pts[0].second); s.wait(32); for (q in pts.drop(1)) { s.move(q.first, q.second); s.wait(16) }; s.release(pts.last().first, pts.last().second); s.wait(64) }
        val box = floatArrayOf(.016f, .222f, .984f, .893f)
        GameScreen("doggy", g, false).use { s -> s.wait(500); s.shot("start"); drawKnown(s, Doggy.made[0], box); s.wait(300); s.shot("fall"); s.wait(2500); s.shot("bees"); s.wait(8000); s.shot("safe") }
        for (l in listOf(4, 6, 12)) GameScreen("doggy$l", g, l == 6, level = l).use { s -> s.wait(500); s.shot("start"); drawKnown(s, Doggy.shape(Doggy.new(l, false, 0)), box); s.wait(3000); s.shot("bees") }
        GameScreen("doggy30", g, true, level = 30).use { s -> s.wait(500); s.shot("start") }
        GameScreen("doggy", g, false, level = 2).use { s -> s.wait(400); s.drag(.2f, .3f, .5f, .32f, 200); s.wait(4000); s.shot("stung") }
        GameScreen("doggy", g, true, endless = true).use { s -> s.wait(500); s.shot("endless") }
        GameScreen("doggy", g, false, 1280, 800, 1f, level = 5).use { s -> s.wait(500); s.shot("desk") }
        GameScreen("doggy", g, true, 2340, 1080, 2.75f, level = 3).use { s -> s.wait(500); s.shot("side") }
        GameScreen("doggy", g, false, 720, 1280, 2.1f, level = 7).use { s -> s.wait(500); s.shot("small") }
        GameScreen("doggy", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
