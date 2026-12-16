package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HoopTest {
    @Test fun flightIsTrue() {
        for (lv in listOf(1, 5, 12, 25)) for (spot in 0..5) {
            val s = HoopState(lv, 3, spot = spot); val f = Hoop.fly(s, HoopThrow(0f, 1f), 0f)
            if (Hoop.swing(s) == 0f) assertTrue(f.made >= 0, "a perfect throw at level $lv spot $spot misses: ${f.end}")
            assertTrue(Hoop.fly(s, HoopThrow(0f, .82f), 0f).made < 0, "a weak throw goes in at level $lv"); assertTrue(Hoop.fly(s, HoopThrow(1.2f + Hoop.swing(s), 1f), 0f).made < 0, "a wide throw goes in")
            for (p in f.samples) assertTrue(p.y >= Hoop.BALL - .001f && p.z < 30f, "the ball leaves the court")
        }
        assertEquals(HoopEnd.SWISH, Hoop.fly(HoopState(1, 3), HoopThrow(0f, 1f), 0f).end)
        // A little long hits the back of the rim or the board and can still drop.
        val ends = (0..12).map { Hoop.fly(HoopState(1, 3), HoopThrow(0f, 1f + it * .01f), 0f).end }; println("@ long: $ends"); assertTrue(ends.any { it == HoopEnd.IN || it == HoopEnd.BANK } && ends.any { it == HoopEnd.RIM_OUT })
    }

    @Test fun scoringAndFire() {
        var s = HoopState(1, 3); val good = Hoop.fly(s, HoopThrow(0f, 1f), 0f)
        repeat(3) { s = Hoop.after(s, good) }; assertEquals(9, s.score); assertTrue(s.fire); s = Hoop.after(s, good); assertEquals(15, s.score)
        s = Hoop.after(s, Hoop.fly(s, HoopThrow(2f, 1f), 0f)); assertEquals(0, s.streak); assertTrue(!s.fire); assertEquals(15, s.score)
        var e = HoopState(1, 3, endless = true); e = Hoop.after(e, Hoop.fly(e, HoopThrow(0f, 1f), 0f)); assertEquals(3, e.score); e = Hoop.after(e, Hoop.fly(e, HoopThrow(3f, 1f), 0f)); assertEquals(0, e.score); assertEquals(3, e.best)
    }

    /** A person: aims with some error and judges the strength with some error; the screen forgives small misses the same way. */
    @Test fun levelsAreFair() {
        val rates = ArrayList<Int>()
        for (level in listOf(1, 3, 6, 10, 16, 25)) {
            var won = 0; val n = 120
            for (i in 0 until n) {
                var s = HoopState(level, i * 13 + 1); val r = Random(i * 31 + level); var clock = 0f; var t = 0f
                fun g() = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) / .5f
                while (clock < Hoop.ROUND) {
                    val lead = Hoop.rim(s, t + Hoop.airTime(s)).x - Hoop.base(s).x
                    var aim = lead + g() * .16f + (Hoop.rim(s, t).x - Hoop.base(s).x - lead) * .25f * r.nextFloat(); var power = 1f + g() * .04f
                    val snap = (.16f - .005f * level).coerceAtLeast(.08f); if (abs(aim - lead) < snap) aim = lead + (aim - lead) * .35f
                    val tol = (.10f - .003f * level).coerceAtLeast(.05f); if (abs(power - 1f) < tol) power = 1f + (power - 1f) * .2f
                    val f = Hoop.fly(s, HoopThrow(aim, power), t); s = Hoop.after(s, f); val took = 1.1f + (if (f.made >= 0) f.made else f.samples.size / 2) * Hoop.DT; clock += took; t += took
                }
                if (s.score >= s.goal) won++
            }
            rates += won; println("@ level $level (goal ${Hoop.goal(level)}): won $won of $n")
        }
        assertTrue(rates[0] >= 110, "level 1 too hard"); assertTrue(rates.last() >= 9, "late levels cannot be won"); assertTrue(rates.last() <= 110, "late levels too easy")
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("basketball_swipe")!!
        fun json(s: HoopState) = GameSaveJson.encodeToString(HoopState.serializer(), s)
        SportScreen("hoop", g, false, level = 1).use { v -> v.wait(700); v.shot("start"); v.drag(.5f, .82f, .5f, .52f, 220) { v.shot("swipe") }; v.wait(250); v.shot("fly1"); v.wait(350); v.shot("fly2"); v.wait(250); v.shot("net"); v.wait(200); v.shot("net2"); v.wait(1200); v.shot("again") }
        SportScreen("hoop", g, true, level = 8, save = json(HoopState(8, 5, score = 21, streak = 3, left = 17f, shots = 9, makes = 7, spot = 3))).use { v -> v.wait(700); v.shot("fire"); v.drag(.5f, .82f, .52f, .49f, 200); v.wait(500); v.shot("firefly"); v.wait(500); v.shot("fireend") }
        SportScreen("hoop", g, false, 1280, 800, 1f, level = 4).use { it.wait(700); it.shot("desk") }
        SportScreen("hoop", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(700); it.shot("side") }
        SportScreen("hoop", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("hoop", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
