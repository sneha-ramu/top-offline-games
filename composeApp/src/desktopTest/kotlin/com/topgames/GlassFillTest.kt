package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class GlassFillTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "water_fill_draw", title = "Fill the Glass", subtitle = "Draw a line, fill the glass to the mark")
    private fun play(lv: GlassLevel, seed: Int, line: List<Pair<Float, Float>>? = null): GlassRun { val r = GlassRun(lv, seed); if (line == null) r.drawKnown() else { line.forEach { r.draw(it.first, it.second) }; r.finish() }; var n = 0; while (!r.over && n++ < GlassFill.HZ * 25) r.step(1f / GlassFill.HZ); assertTrue(r.over, "never ended"); return r }

    @Test fun aFullGlassDoesNotWaitForSpiltDrops() {
        for (glass in GlassFill.made.take(2)) for (seed in listOf(7, 36, 99)) {
            val run = GlassRun(glass, seed)
            run.drawKnown()
            val dt = 1f / GlassFill.HZ
            var fullFor = 0f
            while (!run.over && run.clock < 15f) {
                run.step(dt)
                fullFor = if (run.count == glass.drops && run.inGlass >= glass.cup.need) fullFor + dt else 0f
                assertTrue(fullFor < 1f, "Glass stays full with no result for $fullFor s")
            }
            assertTrue(run.won)
            assertEquals(1, run.events.count { it.event == GlassEvent.DONE })
        }
    }

    @Test fun everyMadeGlassFillsWithItsLine() {
        val bad = ArrayList<String>()
        for ((i, lv) in GlassFill.made.withIndex()) for (seed in listOf(5, 36, 99)) { val r = play(lv, seed); val line = "glass ${i + 1} ${lv.name}, spill $seed: ${r.inGlass}/${lv.cup.need} of ${lv.drops}, line ${lv.known.joinToString { "(%.2f, %.2f)".format(it.first, it.second) }}"; println(line); if (!r.won) bad += line }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test fun everyLevelFillsWithItsLine() {
        val names = HashMap<String, Int>(); val bad = ArrayList<String>()
        for (level in (1..70) + listOf(150, 400)) { val lv = GlassFill.level(GlassFill.new(level, false, 0)); names.merge(lv.name, 1, Int::plus); val r = play(lv, 3); if (!r.won) bad += "level $level ${lv.name}: ${r.inGlass} of ${lv.cup.need}" }
        println("glasses: $names"); assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test fun withoutALineTheGlassStaysEmpty() { for (lv in GlassFill.made) { val r = play(lv, 9, listOf(.4f to 14.6f, .6f to 14.6f)); assertFalse(r.won, lv.name) } }

    @Test fun inkRunsOut() { val r = GlassRun(GlassFill.made[0], 1); var x = .5f; var y = 3f; var dir = 1; while (r.inkLeft > 0f && y < 13f) { if (!r.draw(x, y)) break; x += dir * .5f; if (x > 9.5f || x < .5f) { dir = -dir; y += .5f } }; assertTrue(r.length <= r.inkMax + .01f) }

    @Test fun shortLinesEarnStars() { val lv = GlassFill.made[0]; assertEquals(3, GlassFill.stars(GlassFill.length(lv.known), lv)); assertEquals(1, GlassFill.stars(GlassFill.ink(lv), lv)) }

    @Test fun endlessGivesNewGlasses() { val seen = (0 until 10).map { GlassFill.level(GlassFillState(1, true, 42, filled = it)) }; assertTrue(seen.map { it.tapX to it.cup.x }.toSet().size > 6) }

    @Test fun saveCarriesOn() { val s = GlassFillState(7, false, 5, 0, 2); assertEquals(s, GameSaveJson.decodeFromString(GlassFillState.serializer(), GameSaveJson.encodeToString(GlassFillState.serializer(), s))) }

    @Test fun playOnScreen() {
        val g = game
        fun drawKnown(s: GameScreen, lv: GlassLevel, box: FloatArray) { val pts = lv.known.map { (x, y) -> (box[0] + x / GlassFill.W * (box[2] - box[0])) to (box[1] + y / GlassFill.H * (box[3] - box[1])) }
            s.press(pts[0].first, pts[0].second); s.wait(32); for ((a, b) in pts.zipWithNext()) for (k in 1..6) { s.move(a.first + (b.first - a.first) * k / 6, a.second + (b.second - a.second) * k / 6); s.wait(16) }; s.release(pts.last().first, pts.last().second); s.wait(64) }
        val box = floatArrayOf(.016f, .222f, .984f, .893f)
        GameScreen("glass", g, false).use { s -> s.wait(600); s.shot("start"); drawKnown(s, GlassFill.made[0], box); s.wait(1200); s.shot("pour"); s.wait(2000); s.shot("filling"); s.wait(5000); s.shot("full") }
        for (l in listOf(3, 5, 12)) GameScreen("glass$l", g, l == 5, level = l).use { s -> s.wait(600); s.shot("start"); drawKnown(s, GlassFill.level(GlassFill.new(l, false, 0)), box); s.wait(3500); s.shot("pour") }
        GameScreen("glass", g, false, level = 2).use { s -> s.wait(400); s.drag(.2f, .3f, .3f, .32f, 200); s.wait(9000); s.shot("short") }
        GameScreen("glass", g, true, endless = true).use { s -> s.wait(600); s.shot("endless") }
        GameScreen("glass", g, false, 1280, 800, 1f, level = 4).use { s -> s.wait(600); s.shot("desk") }
        GameScreen("glass", g, true, 2340, 1080, 2.75f, level = 7).use { s -> s.wait(600); s.shot("side") }
        GameScreen("glass", g, false, 720, 1280, 2.1f, level = 8).use { s -> s.wait(600); s.shot("small") }
        GameScreen("glass", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
