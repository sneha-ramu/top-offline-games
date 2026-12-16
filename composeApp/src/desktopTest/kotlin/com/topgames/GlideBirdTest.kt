package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class GlideBirdTest {
    /** Flaps whenever the bird sinks below a little under the middle of the next gap. A hand cannot tap more than ten times a second. */
    private var lastFlap = 0f
    private fun bot(r: GlideRun, t: Float, aim: Float = .7f) {
        val target = (r.next?.mid ?: (r.nestY - 1.2f)) + aim
        if (t - lastFlap > .1f && r.vy > 0f && r.y > target) { r.flap(); lastFlap = t }
    }
    private fun fly(r: GlideRun, secs: Int, aim: Float = .7f): Float { var t = 0f; lastFlap = -1f
        while (!r.done && !r.over && t < secs) { if (r.down < 0f) bot(r, t, aim); r.step(1f / Glide.HZ); t += 1f / Glide.HZ; assertTrue(r.y.isFinite() && r.y > 0f && r.y < Glide.H); r.events.clear() }
        return t }

    @Test fun everyCourseCanBeFlown() {
        val out = ArrayList<String>()
        for (level in (1..70) + listOf(100, 200)) { val r = GlideRun(Glide.new(level, false, 0)); val t = fly(r, 900); assertTrue(r.done, "level $level: stuck at gate ${r.passed} of ${r.total} after ${t.toInt()} s, ${r.bumps} bumps"); assertEquals(0, r.bumps, "level $level bumped"); out += "$level:${r.total}g/${t.toInt()}s/${r.berries}b" }
        println("level:gates/seconds/berries " + out.joinToString(" "))
    }

    /** Also a careless flier gets through every early level: the gaps are wide. */
    @Test fun earlyLevelsForgiveSloppyFlying() { for (level in 1..8) for (aim in listOf(-.3f, 1.4f)) { val r = GlideRun(Glide.new(level, false, 0)); fly(r, 900, aim); assertTrue(r.done && r.bumps == 0, "level $level aim $aim: ${r.bumps} bumps") } }

    @Test fun endlessGoesFarForAGoodFlier() { for (seed in 1..8) { val r = GlideRun(Glide.new(1, true, seed * 31)); fly(r, 400); println("endless seed $seed: ${r.passed} gates, ${r.berries} berries, over=${r.over}"); assertTrue(r.passed >= 120, "seed $seed only ${r.passed}") } }

    @Test fun gapsAreFair() {
        for (s in (1..80).map { Glide.new(it, false, 0) } + (1..10).map { Glide.new(1, true, it * 7) }) {
            val r = GlideRun(s); val n = if (s.endless) 400 else r.total
            for (i in 0 until n) { val g = r.gate(i)!!; val t = Glide.tough(s, i)
                assertTrue(g.gap >= 4f, "gap ${g.gap}"); assertTrue(g.top >= 1.24f && g.bottom <= Glide.GROUND - 1.34f, "gate $i of $s out of room: ${g.top}..${g.bottom}")
                val p = r.gate(i - 1) ?: continue; assertTrue(abs(g.mid - p.mid) <= Glide.shift(t) + .001f, "gate $i jumps"); assertTrue(g.x - p.x >= 6f) }
        }
    }

    @Test fun aBumpGoesBackToTheFlag() {
        val r = GlideRun(Glide.new(3, false, 0)); var t = 0f; lastFlap = -1f
        while (r.passed < 7) { bot(r, t); r.step(1f / Glide.HZ); t += 1f / Glide.HZ }
        assertEquals(5, r.flag); var n = 0; while (r.down < 0f && n++ < 2000) r.step(1f / Glide.HZ)
        assertEquals(1, r.bumps); assertEquals(5, r.toState().passed, "a save in the middle of the tumble starts at the flag")
        r.events.clear(); n = 0; while (r.down >= 0f && n++ < 2000) r.step(1f / Glide.HZ)
        assertTrue(GlideEvent.BACK in r.events); assertEquals(5, r.passed); assertTrue(r.x > r.gate(4)!!.x + Glide.W && r.x < r.gate(5)!!.x - 3f, "between gates"); assertFalse(r.done)
        lastFlap = -1f; fly(r, 900); assertTrue(r.done); assertEquals(1, r.bumps); assertEquals(2, Glide.stars(r.bumps))
    }

    @Test fun endlessEndsAtABump() { val r = GlideRun(Glide.new(1, true, 5)); var n = 0; while (!r.over && n++ < 120 * 30) r.step(1f / Glide.HZ); assertTrue(r.over); assertTrue(GlideEvent.OVER in r.events); r.flap(); assertFalse(GlideEvent.FLAP in r.events.takeLast(1)) }

    @Test fun saveCarriesOnSafely() {
        val r = GlideRun(Glide.new(9, false, 0)); fly(r, 20); val s = r.toState(); assertTrue(s.isUsable)
        assertEquals(s, GameSaveJson.decodeFromString(GlideState.serializer(), GameSaveJson.encodeToString(GlideState.serializer(), s)))
        val b = GlideRun(s); assertEquals(r.passed, b.passed); assertEquals(r.berries, b.berries); lastFlap = -1f; fly(b, 900); assertTrue(b.done && b.bumps == 0)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("flappy_glide")!!
        fun after(level: Int, secs: Int, endless: Boolean = false, seed: Int = 9): String { val r = GlideRun(Glide.new(level, endless, seed)); fly(r, secs); return GameSaveJson.encodeToString(GlideState.serializer(), r.toState()) }
        fun end(level: Int): String { val s = Glide.new(level, false, 0); return GameSaveJson.encodeToString(GlideState.serializer(), s.copy(passed = Glide.gates(s) - 1, flag = Glide.gates(s) - 1, berries = 12, points = 400)) }
        GameScreen("glide", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .5f); s.wait(300); s.tap(.5f, .5f); s.wait(250); s.shot("flap"); repeat(5) { s.tap(.5f, .5f); s.wait(620) }; s.shot("play") }
        for ((l, secs) in listOf(2 to 14, 6 to 24, 11 to 30, 15 to 12)) GameScreen("glide$l", g, l == 6 || l == 15, level = l, save = after(l, secs)).use { s -> s.tap(.5f, .5f); s.wait(260); s.shot("play") }
        GameScreen("glide", g, false, level = 4, save = end(4)).use { s -> repeat(4) { s.tap(.5f, .5f); s.wait(600) }; s.wait(150); s.shot("nest"); s.wait(3000); s.shot("won") }
        GameScreen("glide", g, true, level = 3, save = end(3)).use { s -> repeat(4) { s.tap(.5f, .5f); s.wait(600) }; s.wait(150); s.shot("nest"); s.wait(3000); s.shot("won") }
        GameScreen("glide", g, false, level = 5, save = after(5, 12)).use { s -> s.tap(.5f, .5f); s.wait(2000); s.shot("bump") }
        GameScreen("glide", g, false, endless = true, save = after(1, 90, true)).use { s -> s.tap(.5f, .5f); s.wait(200); s.shot("endless") }
        GameScreen("glide", g, true, endless = true, save = after(1, 50, true, 4)).use { s -> s.tap(.5f, .5f); s.wait(200); s.shot("endless") }
        GameScreen("glide", g, false, 1280, 800, 1f, level = 13, save = after(13, 20)).use { s -> s.tap(.7f, .5f); s.wait(250); s.shot("desk") }
        GameScreen("glide", g, true, 2340, 1080, 2.75f, level = 20, save = after(20, 20)).use { s -> s.tap(.7f, .5f); s.wait(250); s.shot("side") }
        GameScreen("glide", g, false, 720, 1280, 2.1f, level = 7, save = after(7, 12)).use { s -> s.tap(.5f, .5f); s.wait(250); s.shot("small") }
        GameScreen("glide", g, false, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1300); s.shot("guide$i") } }
        GameScreen("glide", g, true, guide = true).use { s -> s.wait(1400); s.shot("guide1") }
    }
}
