package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class WindChimesTest {

    /** Rings the tune by tapping each chime the hint names, letting the chimes swing in between. */
    private fun play(start: ChimeState): Pair<ChimeState, Int> {
        var s = start; val rig = ChimeRig(s.count, s.set, s.seed); rig.breeze = s.breeze; var taps = 0
        while (!Chimes.won(s) && taps < 400) {
            val (i, _) = Chimes.hint(s)!!
            repeat(40) { rig.step(1f / 120f) }
            rig.rings.clear()
            if (rig.tap(i, taps % 2 == 0)) taps++
            for (r in rig.rings) if (r.byHand) s = Chimes.ring(s, r.chime)
            rig.rings.clear()
            if (Chimes.tuneDone(s)) s = Chimes.advance(s)
            if (s.endless && s.done >= 3) break
        }
        return s to taps
    }

    @Test fun everyLevelIsPlayedCalmly() {
        val out = ArrayList<String>()
        for (level in (1..40) + listOf(99, 300)) {
            val s0 = Chimes.new(level, seed = level * 13); assertTrue(s0.isUsable)
            val (s, taps) = play(s0); assertTrue(Chimes.won(s), "level $level never finished"); out += "$level:${s0.count}/${s0.tune.size}x${s0.goal}=$taps"
            assertEquals(s0.goal * 0 + s.done, s0.goal)
        }
        println(out.joinToString(" "))
        for (p in 0..2) { val (s, _) = play(Chimes.new(1, true, 7, p)); assertEquals(3, s.done, "endless pace $p") }
    }

    @Test fun tunesStayGentle() {
        for (seed in 1..200) { val s = Chimes.new(1 + seed % 30, seed % 3 == 0, seed, seed % 3)
            for (k in 1 until s.tune.size) assertTrue(abs(s.tune[k] - s.tune[k - 1]) <= 2, "big leap in ${s.tune}")
            assertTrue(s.tune.all { it in 0 until s.count }) }
        for (n in 4..8) { val notes = (0 until n).map { Chimes.noteOf(it, n) }; assertEquals(notes.sorted(), notes); assertEquals(n, notes.toSet().size, "$n chimes share a note: $notes"); assertEquals(0, notes.first()); assertEquals(7, notes.last()) }
    }

    @Test fun wrongChimesDoNotCount() {
        var s = Chimes.new(3, seed = 4); val want = s.tune[0]; val other = (want + 1) % s.count
        s = Chimes.ring(s, other); assertEquals(0, s.progress)
        s = Chimes.ring(s, want); assertEquals(1, s.progress); assertEquals(2, s.rings)
    }

    @Test fun chimesSwingAndSettle() {
        val rig = ChimeRig(6, 1); rig.breeze = false
        assertTrue(rig.tap(2, true)); repeat(10) { rig.step(1f / 120f) }; assertTrue(rig.chimes[2].angle > 0f)
        rig.rings.clear(); var knocks = 0
        repeat(120 * 6) { rig.step(1f / 120f); knocks += rig.rings.size; rig.rings.clear() }
        println("knocks after one tap: $knocks, stir ${rig.stir}")
        repeat(120 * 40) { rig.step(1f / 120f) }; assertTrue(rig.stir < .05f, "still moving: ${rig.stir}")
        val brushed = ChimeRig(5, 0).also { it.breeze = false }.brush(-.5f, 3f, 6f, 3f, .25f); assertTrue(brushed.size >= 3, "a brush across rang $brushed")
        val wind = ChimeRig(5, 0); var rang = 0; repeat(120 * 30) { wind.step(1f / 120f); rang += wind.rings.count { !it.byHand }; wind.rings.clear() }
        println("breeze rings in 30 s: $rang"); assertTrue(rang in 1..200)
    }

    @Test fun saveCarriesOn() {
        val s = Chimes.ring(Chimes.new(5, seed = 3), Chimes.new(5, seed = 3).tune[0])
        val back = GameSaveJson.decodeFromString(ChimeState.serializer(), GameSaveJson.encodeToString(ChimeState.serializer(), s)); assertEquals(s, back)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("bamboo_chimes_zen")!!
        fun at(level: Int, rung: Int = 0, endless: Boolean = false, set: Int = -1, pace: Int = 1): String { var s = Chimes.new(level, endless, 5, pace, set); repeat(rung) { s = Chimes.ring(s, s.tune[s.progress]) }; return GameSaveJson.encodeToString(ChimeState.serializer(), s) }
        GameScreen("chimes", g, false, save = at(1)).use { s -> s.wait(500); s.shot("start"); s.drag(.08f, .5f, .92f, .52f, 500); s.wait(120); s.shot("brush"); s.wait(700); s.shot("swing"); s.tap(.2f, .94f); s.wait(600); s.shot("hint") }
        GameScreen("chimes", g, true, level = 3, save = at(3, 2)).use { s -> s.wait(400); s.tap(.5f, .55f); s.wait(200); s.shot("night") }
        GameScreen("chimes3", g, false, level = 3, save = at(3, 3, set = 1)).use { s -> s.wait(800); s.shot("metal") }
        GameScreen("chimes", g, false, endless = true, save = at(1, 0, true, 0, 2)).use { s -> s.wait(1500); s.shot("endless") }
        GameScreen("chimes", g, true, endless = true, save = at(1, 3, true, 1, 2)).use { s -> s.wait(900); s.shot("large") }
        GameScreen("chimes", g, false, 1280, 800, 1f, level = 9, save = at(9, 2)).use { s -> s.wait(500); s.shot("desk") }
        GameScreen("chimes", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 1)).use { s -> s.wait(500); s.shot("side") }
        GameScreen("chimes", g, false, 720, 1280, 2.1f, level = 12, save = at(12, 4)).use { s -> s.wait(500); s.shot("small") }
        GameScreen("chimes", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
    }
}
