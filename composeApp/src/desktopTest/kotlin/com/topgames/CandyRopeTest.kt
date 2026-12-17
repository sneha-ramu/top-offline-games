package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.hypot
import kotlin.test.*

class CandyRopeTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "candy_rope", title = "Candy Rope", subtitle = "Cut the ropes, feed the little one")

    @Test fun everyLevelCanBeFedWithThreeStars() {
        val kinds = HashMap<String, Int>()
        for (level in (1..60) + listOf(90, 200, 500)) { val lv = CandyRope.level(CandyRope.new(level, false, 0)); assertTrue(CandyRope.sure(lv), "level $level")
            assertEquals(3, lv.stars.size); assertTrue(lv.pins.isNotEmpty())
            if (lv.bubbles.isNotEmpty()) kinds.merge("bubble", 1, Int::plus); if (lv.cushions.isNotEmpty()) kinds.merge("cushion", 1, Int::plus); if (lv.spikes.isNotEmpty()) kinds.merge("spikes", 1, Int::plus); kinds.merge("ropes${lv.pins.size}", 1, Int::plus) }
        println("candy kinds: $kinds")
        assertTrue((kinds["bubble"] ?: 0) > 3 && (kinds["cushion"] ?: 0) > 2 && (kinds["spikes"] ?: 0) > 10, "$kinds")
    }

    @Test fun levelsAreNotAllTheSame() { val seen = (1..30).map { CandyRope.level(CandyRope.new(it, false, 0)).let { l -> (l.candyX * 10).toInt() to (l.mouthX * 10).toInt() } }.toSet(); assertTrue(seen.size > 20) }

    @Test fun endlessKeepsGoing() { for (fed in 0 until 12) { val lv = CandyRope.level(CandyRopeState(1, true, 77, fed)); assertTrue(CandyRope.sure(lv), "endless $fed") } }

    @Test fun aSwipeCutsOnlyTheRopesItCrosses() {
        val lv = CandyRope.level(CandyRope.new(3, false, 0)); val r = CandyRun(lv); repeat(30) { r.step(1f / CandyRope.HZ) }
        assertEquals(0, r.swipe(.1f, 14.5f, .2f, 14.6f))
        val l = r.ropes[0]; val mx = (l.xs[0] + l.xs[1]) / 2; val my = (l.ys[0] + l.ys[1]) / 2
        assertEquals(1, r.swipe(mx - .3f, my - .3f, mx + .3f, my + .3f)); assertTrue(r.ropes[0].cut >= 0); assertEquals(lv.pins.size - 1, r.attached)
    }

    @Test fun cuttingEverythingAtOnceIsAllowed() {
        // The player may cut every rope in any order; the run always ends (fed, lost or broken), never hangs.
        for (level in listOf(1, 4, 8, 12, 20)) { val r = CandyRun(CandyRope.level(CandyRope.new(level, false, 0))); for (i in r.ropes.indices) r.cut(i, 0); var k = 0; while (!r.over && k++ < CandyRope.HZ * 30) r.step(1f / CandyRope.HZ)
            assertTrue(r.over || r.inBubble >= 0, "level $level") }
    }

    @Test fun spikesBreakTheSweet() {
        val lv = RopeLevel(5f, 3f, listOf(RopePin(5f, 1f, 2f)), 5f, 13f, listOf(1f to 1f, 1f to 2f, 1f to 3f), spikes = listOf(RopeSpikes(4f, 7f, 6f, 7f)))
        val r = CandyRun(lv); r.cut(0, 0); var k = 0; while (!r.over && k++ < 2000) r.step(1f / CandyRope.HZ); assertTrue(r.broken)
    }

    @Test fun aBubbleLiftsAndPopDrops() {
        val lv = RopeLevel(5f, 6f, listOf(RopePin(5f, 4f, 2f)), 5f, 13f, listOf(1f to 1f, 1f to 2f, 1f to 3f), bubbles = listOf(5f to 7.5f))
        val r = CandyRun(lv); r.cut(0, 0); var k = 0; while (r.inBubble < 0 && k++ < 400) r.step(1f / CandyRope.HZ); assertTrue(r.inBubble >= 0)
        val y = r.cy; repeat(120) { r.step(1f / CandyRope.HZ) }; assertTrue(r.cy < y, "rises"); assertTrue(r.pop()); repeat(240) { r.step(1f / CandyRope.HZ) }; assertTrue(r.cy > y || r.over)
    }

    @Test fun hintFollowsThePlan() { val lv = CandyRope.level(CandyRope.new(5, false, 0)); val r = CandyRun(lv); val a = r.nextPlan()!!; assertEquals(lv.plan.first(), a); if (a.kind == 0) { r.cut(a.index, 0); assertNotEquals(a, r.nextPlan()) } }

    @Test fun saveCarriesOn() { val s = CandyRopeState(9, false, 5, 0, 1); assertEquals(s, GameSaveJson.decodeFromString(CandyRopeState.serializer(), GameSaveJson.encodeToString(CandyRopeState.serializer(), s))) }

    @Test fun playOnScreen() {
        val g = game; val box = floatArrayOf(.016f, .222f, .984f, .893f)
        fun at(s: GameScreen, x: Float, y: Float): Pair<Float, Float> { val sw = 1080f; val sh = 2340f; val bw = (box[2] - box[0]) * sw; val bh = (box[3] - box[1]) * sh; val u = minOf(bw / CandyRope.W, bh / CandyRope.H); val ox = box[0] * sw + (bw - u * CandyRope.W) / 2; val oy = box[1] * sh + (bh - u * CandyRope.H) / 2; return (ox + x * u) / sw to (oy + y * u) / sh }
        fun cutFirst(s: GameScreen, lv: RopeLevel) { val p = lv.pins[lv.plan.first().index]; val mx = (p.x + lv.candyX) / 2; val my = (p.y + lv.candyY) / 2; val a = at(s, mx - .8f, my - .4f); val b = at(s, mx + .8f, my + .4f); s.drag(a.first, a.second, b.first, b.second, 120) }
        GameScreen("candy", g, false).use { s -> s.wait(700); s.shot("start"); cutFirst(s, CandyRope.level(CandyRope.new(1, false, 0))); s.wait(350); s.shot("falling"); s.wait(900); s.shot("eaten"); s.wait(1500); s.shot("won") }
        for (l in listOf(4, 7, 14)) GameScreen("candy$l", g, l == 7, level = l).use { s -> s.wait(700); s.shot("start") }
        GameScreen("candy", g, false, level = 6).use { s -> s.wait(500); s.tap(.62f, .95f); s.wait(500); s.shot("hint") }
        GameScreen("candy", g, true, endless = true).use { s -> s.wait(700); s.shot("endless") }
        GameScreen("candy", g, false, 1280, 800, 1f, level = 9).use { s -> s.wait(600); s.shot("desk") }
        GameScreen("candy", g, true, 2340, 1080, 2.75f, level = 10).use { s -> s.wait(600); s.shot("side") }
        GameScreen("candy", g, false, 720, 1280, 2.1f, level = 11).use { s -> s.wait(600); s.shot("small") }
        GameScreen("candy", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
