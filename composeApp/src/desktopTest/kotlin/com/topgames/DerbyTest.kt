package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DerbyTest {
    /** Perfect timing goes a long way, poor timing does not; pitches land where they are meant to. */
    @Test fun swingsAreTrue() {
        for (lv in listOf(1, 5, 12)) for (power in listOf(false, true)) {
            val s = DerbyState(lv, 4); val b = (0..40).map { Derby.pitch(s, it) }.first { it.inZone && it.kind == DerbyPitch.FASTBALL }
            val w = Derby.window(s, power)
            for (k in listOf(-.9f, -.5f, 0f, .5f, .9f)) { val h = Derby.swing(s, b, k * w, power, Random(1)); println("@ lv $lv power $power k $k: ${h?.result} ${h?.feet} ft exit ${h?.exit} launch ${h?.launch} spray ${h?.spray}") }
            val best = Derby.swing(s, b, 0f, power, Random(1))!!; if (power) assertEquals(DerbyResult.HOME_RUN, best.result, "a perfect big swing at level $lv is not a home run")
            assertNull(Derby.swing(s, b, w * 1.05f, power), "a swing outside the window touches the ball")
            assertTrue(best.feet in 330..520, "odd distance ${best.feet}")
        }
        // Early pulls to the left (negative x for a right-handed batter facing +z means... the ball goes to x<0), late goes the other way.
        val s = DerbyState(3, 9); val b = (0..40).map { Derby.pitch(s, it) }.first { it.inZone }; val w = Derby.window(s, false)
        val early = Derby.swing(s, b, -.6f * w, false, Random(2))!!; val late = Derby.swing(s, b, .6f * w, false, Random(2))!!
        assertTrue(early.spray < late.spray, "early and late go the same way")
        // Pitches arrive over the plate near where they aim, and wild ones are marked.
        for (i in 0 until 200) { val p = Derby.pitch(DerbyState(8, 2), i); val e = p.at(p.time); assertTrue(abs(e.z - Derby.PLATE) < .02f); if (p.inZone) assertTrue(abs(e.x) < .3f && e.y in .4f..1.15f, "zone pitch out of zone: $e") }
        // Fence: 100 m down the lines, 122 m to centre.
        assertTrue(abs(Derby.fence(0f) - 122f) < .5f); assertTrue(abs(Derby.fence(.785f) - 100f) < 6f)
    }

    @Test fun countsAndEnds() {
        var s = DerbyState(1, 5); val need = Derby.need(1)
        s = Derby.after(s, null, false); assertEquals(0, s.outs); assertEquals(1, s.pitch)
        s = Derby.after(s, null, true); assertEquals(1, s.outs)
        val b = (0..40).map { Derby.pitch(s, it) }.first { it.inZone && it.kind == DerbyPitch.FASTBALL }
        val hr = Derby.swing(s, b, 0f, true, Random(1))!!; assertTrue(hr.homer)
        repeat(need) { s = Derby.after(s, hr) }; assertTrue(s.over && Derby.won(s)); assertEquals(3, Derby.stars(s))
        var lose = DerbyState(1, 5); repeat(Derby.OUTS) { lose = Derby.after(lose, null) }; assertTrue(lose.over && !Derby.won(lose))
        var e = DerbyState(1, 5, endless = true); e = Derby.after(e, hr); e = Derby.after(e, hr); repeat(Derby.OUTS) { e = Derby.after(e, null) }
        assertTrue(!e.over); assertEquals(1, e.derbies); assertEquals(0, e.outs); assertEquals(0, e.homers); assertEquals(2, e.best)
        val json = GameSaveJson.encodeToString(DerbyState.serializer(), e); assertEquals(e, GameSaveJson.decodeFromString(DerbyState.serializer(), json))
    }

    /** A person: lets most wild pitches go, taps with some error in timing, swings big half the time. */
    @Test fun levelsAreFair() {
        val rates = ArrayList<Int>()
        for (level in listOf(1, 3, 6, 10, 15, 22)) {
            var won = 0; val n = 160; var hrs = 0; var swings = 0
            for (i in 0 until n) {
                var s = DerbyState(level, i * 13 + 1); val r = Random(i * 7 + level)
                while (!s.over) {
                    val b = Derby.pitch(s); val read = r.nextFloat() < .8f
                    if (!b.inZone && read) { s = Derby.after(s, null, false); continue }
                    val g = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) / .5f
                    val sigma = .040f + if (b.kind == DerbyPitch.FASTBALL) 0f else .012f
                    val power = r.nextBoolean(); val h = Derby.swing(s, b, g * sigma, power, r); swings++; if (h?.homer == true) hrs++
                    s = Derby.after(s, h)
                    if (s.pitch > 400) break
                }
                if (Derby.won(s)) won++
            }
            rates += won; println("@ level $level need ${Derby.need(level)}: won $won of $n, home run rate ${hrs * 100 / swings.coerceAtLeast(1)}%")
        }
        assertTrue(rates[0] >= 120, "level 1 too hard"); assertTrue(rates.last() in 8..130, "late levels badly tuned")
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("baseball_homerun_derby")!!
        fun json(s: DerbyState) = GameSaveJson.encodeToString(DerbyState.serializer(), s)
        val seed = (1..400).first { val b = Derby.pitch(DerbyState(1, it)); b.inZone && b.kind == DerbyPitch.FASTBALL }
        val b = Derby.pitch(DerbyState(1, seed)); val tap = 1300 + 1150 + (b.timeAt(Derby.MEET) * 1000).toInt() - 50
        println("@ seed $seed tap at $tap ms")
        SportScreen("derby", g, false, level = 1, save = json(DerbyState(1, seed))).use { v -> v.wait(900); v.shot("start"); v.wait(1000); v.shot("windup"); v.wait(tap - 2500 - 50); v.tap(.5f, .7f); v.wait(40); v.shot("contact"); v.wait(600); v.shot("flight"); v.wait(900); v.shot("deep"); v.wait(900); v.shot("land"); v.wait(1500); v.shot("after") }
        val s2 = DerbyState(6, seed, outs = 4, homers = 3, longest = 431, log = listOf(1, 0, 1, 0, 0, 1, 0))
        SportScreen("derby", g, true, level = 6, save = json(s2)).use { v -> v.wait(2400); v.shot("pitch") }
        SportScreen("derby", g, false, 1280, 800, 1f, level = 4).use { it.wait(2500); it.shot("desk") }
        SportScreen("derby", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(2500); it.shot("side") }
        SportScreen("derby", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("derby", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2300); v.shot("guide$i") }
    }
}
