package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class BridgeCarTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "bridge_draw_car", title = "Bridge Builder", subtitle = "Draw a bridge, get the car to the flag")
    private fun drive(lv: BridgeLevel, line: List<Pair<Float, Float>>? = null): BridgeRun { val r = BridgeRun(lv); if (line == null) r.drawKnown() else { line.forEach { r.draw(it.first, it.second) }; r.finish() }; var n = 0; while (!r.over && n++ < BridgeCar.HZ * 40) r.step(1f / BridgeCar.HZ); assertTrue(r.over, "never ended"); return r }

    @Test fun everyMadeGapIsCrossedWithItsBeam() { for ((i, lv) in BridgeCar.made.withIndex()) { val r = drive(lv); assertTrue(r.won, "gap ${i + 1} ${lv.name}: ${r.fail} at ${r.cx[0]},${r.cy[0]} clock ${r.clock}") } }

    @Test fun everyLevelIsCrossed() {
        val names = HashMap<String, Int>()
        for (level in (1..60) + listOf(120, 400)) { val lv = BridgeCar.level(BridgeCar.new(level, false, 0)); names.merge(lv.name, 1, Int::plus); assertTrue(drive(lv).won, "level $level ${lv.name}") }
        println("gaps: $names"); assertTrue(names.size > 6)
    }

    @Test fun withoutABridgeTheCarFalls() { for (lv in BridgeCar.made.take(4)) { val r = drive(lv, listOf(.4f to .4f, .6f to .4f)); assertFalse(r.won, lv.name); assertEquals(BridgeEvent.FALL, r.fail, lv.name) } }

    @Test fun cannotDrawThroughTheGround() {
        val lv = BridgeCar.made[0]; val r = BridgeRun(lv); assertTrue(r.draw(3f, 7f)); assertFalse(r.draw(6f, 10f), "would cut through the cliff corner")
        val q = BridgeRun(lv); assertTrue(q.draw(4f, 9.5f)); assertTrue(q.ink[0].second <= 8.6f - BridgeCar.LINE, "a point in the ground is lifted onto it")
    }

    @Test fun inkRunsOut() { val r = BridgeRun(BridgeCar.made[0]); var x = 3f; var y = 1f; var dir = 1; while (r.inkLeft > 0f && y < 7f) { if (!r.draw(x, y)) break; x += dir * .4f; if (x > 11f || x < 3f) { dir = -dir; y += .4f } }; assertTrue(r.length <= r.inkMax + .01f) }

    @Test fun shortBeamsEarnStars() { val lv = BridgeCar.made[1]; assertEquals(3, BridgeCar.stars(BridgeCar.length(lv.known), lv)); assertEquals(1, BridgeCar.stars(BridgeCar.ink(lv), lv)) }

    @Test fun endlessGivesNewGaps() { val seen = (0 until 10).map { BridgeCar.level(BridgeCarState(1, true, 42, crossed = it)) }; assertTrue(seen.map { it.known.first() }.toSet().size > 6); for (lv in seen) assertTrue(drive(lv).won) }

    @Test fun saveCarriesOn() { val s = BridgeCarState(7, false, 5, 0, 2); assertEquals(s, GameSaveJson.decodeFromString(BridgeCarState.serializer(), GameSaveJson.encodeToString(BridgeCarState.serializer(), s))) }

    @Test fun playOnScreen() {
        val g = game; val box = floatArrayOf(.039f, .222f, .965f, .893f)
        fun at(x: Float, y: Float): Pair<Float, Float> { val sw = 1080f; val sh = 2340f; val bw = (box[2] - box[0]) * sw; val bh = (box[3] - box[1]) * sh; val u = minOf(bw / BridgeCar.W, bh / BridgeCar.H); val ox = box[0] * sw + (bw - u * BridgeCar.W) / 2; val oy = box[1] * sh + (bh - u * BridgeCar.H) / 2; return (ox + x * u) / sw to (oy + y * u) / sh }
        fun drawKnown(s: GameScreen, lv: BridgeLevel) { val pts = lv.known.map { at(it.first, it.second) }
            s.press(pts[0].first, pts[0].second); s.wait(32); for ((a, b) in pts.zipWithNext()) for (k in 1..8) { s.move(a.first + (b.first - a.first) * k / 8, a.second + (b.second - a.second) * k / 8); s.wait(16) }; s.release(pts.last().first, pts.last().second); s.wait(64) }
        GameScreen("bridge", g, false).use { s -> s.wait(700); s.shot("start"); drawKnown(s, BridgeCar.made[0]); s.wait(500); s.shot("beam"); s.wait(1500); s.shot("driving"); s.wait(2500); s.shot("across") }
        for (l in listOf(3, 6, 15)) GameScreen("bridge$l", g, l == 6, level = l).use { s -> s.wait(700); s.shot("start"); drawKnown(s, BridgeCar.level(BridgeCar.new(l, false, 0))); s.wait(2600); s.shot("drive") }
        GameScreen("bridge", g, false, level = 2).use { s -> s.wait(500); val a = at(3f, 3f); val b = at(4f, 3f); s.drag(a.first, a.second, b.first, b.second, 200); s.wait(3500); s.shot("fall") }
        GameScreen("bridge", g, false, level = 4).use { s -> s.wait(500); s.tap(.5f, .95f); s.wait(400); s.shot("hint") }
        GameScreen("bridge", g, true, endless = true).use { s -> s.wait(700); s.shot("endless") }
        GameScreen("bridge", g, false, 1280, 800, 1f, level = 5).use { s -> s.wait(600); s.shot("desk") }
        GameScreen("bridge", g, true, 2340, 1080, 2.75f, level = 7).use { s -> s.wait(600); s.shot("side") }
        GameScreen("bridge", g, false, 720, 1280, 2.1f, level = 8).use { s -> s.wait(600); s.shot("small") }
        GameScreen("bridge", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
