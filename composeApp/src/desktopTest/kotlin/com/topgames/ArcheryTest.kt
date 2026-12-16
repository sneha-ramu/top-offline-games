package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArcheryTest {
    @Test fun ringsAndFlight() {
        assertEquals(10, Archery.ring(0f, 0f)); assertEquals(1, Archery.ring(.60f, 0f)); assertEquals(0, Archery.ring(.62f, 0f)); assertEquals(6, Archery.ring(0f, -.25f))
        val s = ArcheryState(1, 3); val dead = Archery.land(s, 0f, 0f, 1f, 0f); assertEquals(10, dead.score)
        // A short draw drops low, more so far away.
        val near = Archery.land(s, 0f, 0f, .5f, 0f).y; val far = Archery.land(ArcheryState(12, 3), 0f, 0f, .5f, 0f).y; assertTrue(near < 0f && far < near * 3)
        // The wind pushes the arrow its way.
        val windy = ArcheryState(6, 5); val w = Archery.wind(windy); assertTrue(w != 0f); val h = Archery.land(windy, 0f, 0f, 1f, 0f); assertTrue(h.x * w > 0f)
        // Endless: an end over the cut goes on, under it starts again.
        var e = ArcheryState(1, 3, endless = true); repeat(3) { e = Archery.shoot(e, ArrowHit(0f, 0f, 9, 0f)) }; assertEquals(1, e.end); assertEquals(27, e.run)
        repeat(3) { e = Archery.shoot(e, ArrowHit(0f, 0f, 2, 0f)) }; assertEquals(0, e.end); assertEquals(0, e.run); assertEquals(33, e.best)
        var lv = ArcheryState(2, 3); repeat(6) { lv = Archery.shoot(lv, ArrowHit(0f, 0f, 8, 0f)) }; assertTrue(lv.over); assertEquals(48, lv.total)
    }

    /** A careful player: aims off for the wind with some error, shoots at full draw within three seconds, sometimes a little early. */
    @Test fun levelsAreFair() {
        val rates = ArrayList<Int>()
        for (level in listOf(1, 3, 6, 10, 15, 25)) {
            var won = 0; val n = 150
            for (i in 0 until n) {
                var s = ArcheryState(level, i * 7 + 1); val r = Random(i * 13 + level); var t = 0f
                fun g() = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) / .5f
                while (!s.over) {
                    val d = Archery.distance(s); val w = Archery.wind(s); val tf = Archery.flight(d, 1f); val held = 1.5f + r.nextFloat() * 2f
                    val lead = Archery.targetX(s, t + tf) - Archery.targetX(s, t)
                    val aimX = -w * tf * .12f * (.75f + .5f * r.nextFloat()) + lead * (.7f + .5f * r.nextFloat()) + g() * (.03f + d * .0012f); val aimY = g() * (.03f + d * .0012f)
                    val (sx, sy) = Archery.swayAt(s, held, t + r.nextFloat() * 9f)
                    val h = Archery.land(s, aimX + sx, aimY + sy, if (r.nextFloat() < .1f) .85f else 1f, t); s = Archery.shoot(s, h); t += 4f + r.nextFloat() * 3f
                }
                if (s.total >= Archery.goal(level)) won++
            }
            rates += won; println("@ level $level (${Archery.distance(ArcheryState(level, 1)).toInt()} m, goal ${Archery.goal(level)}): won $won of $n")
        }
        assertTrue(rates[0] >= 125, "level 1 too hard"); assertTrue(rates.last() in 15..135, "late levels badly tuned")
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("archery_wind_master")!!
        fun json(s: ArcheryState) = GameSaveJson.encodeToString(ArcheryState.serializer(), s)
        SportScreen("archery", g, false, level = 1).use { v -> v.wait(900); v.shot("start"); v.drag(.6f, .7f, .62f, .69f, 1400) { v.shot("draw") }; v.wait(150); v.shot("fly"); v.wait(900); v.shot("hit") }
        SportScreen("archery", g, true, level = 9, save = json(ArcheryState(9, 4, hits = listOf(ArrowHit(.05f, .02f, 10, 0f), ArrowHit(-.15f, .1f, 8, 0f)), total = 18))).use { v -> v.wait(900); v.shot("far"); v.drag(.5f, .7f, .5f, .69f, 1300) { v.shot("fardraw") }; v.wait(700); v.shot("arrowcam"); v.wait(1100); v.shot("farhit") }
        SportScreen("archery", g, false, 1280, 800, 1f, level = 4).use { it.wait(900); it.shot("desk") }
        SportScreen("archery", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(900); it.shot("side") }
        SportScreen("archery", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("archery", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
