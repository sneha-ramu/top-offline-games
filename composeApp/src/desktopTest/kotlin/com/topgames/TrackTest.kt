package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrackTest {
    private val game get() = GameCatalog500.byId("table_tennis_rally")!!.copy(id = "track_field_meet", title = "Track Meet", subtitle = "Sprint, hurdles, long jump and javelin")

    /** Plays one go: taps at [rate] per second, swapping feet, with the presses an athlete would make. */
    private fun go(e: TrackEvent, rate: Float, seed: Int, holdFor: Float = .36f, early: Float = .3f): TrackRun {
        val r = TrackRun(e, 1f); val rng = Random(seed); var next = 1.02f; var foot = 0; var pressAt = -1f; var steps = 0
        while (!r.finished && steps++ < 120 * 40) {
            if (r.t >= next) { r.tap(foot); foot = 1 - foot; next += 1f / rate * (.85f + .3f * rng.nextFloat()) }
            when (e) {
                TrackEvent.HURDLES -> if (!r.air && Athletics.Hurdles.any { h -> h - r.x in (r.v * .13f)..(r.v * .13f + .25f) }) r.press()
                TrackEvent.LONG_JUMP -> { if (pressAt < 0f && r.x > Athletics.BOARD - r.v * holdFor - early) { r.press(); pressAt = r.t }; if (pressAt > 0f && r.holding && r.t - pressAt >= holdFor) r.release() }
                TrackEvent.JAVELIN -> { if (pressAt < 0f && r.x > Athletics.LINE - r.v * holdFor - early) { r.press(); pressAt = r.t }; if (pressAt > 0f && r.holding && r.t - pressAt >= holdFor) r.release() }
                else -> {}
            }
            r.step(1f / 120f)
        }
        assertTrue(r.finished, "$e never finished")
        return r
    }

    @Test fun eventsWork() {
        for (rate in listOf(4f, 6f, 9f)) println("@ 100 m at $rate taps/s: ${go(TrackEvent.SPRINT, rate, 1).mark}")
        val slow = go(TrackEvent.SPRINT, 4f, 1).mark!!; val fast = go(TrackEvent.SPRINT, 8f, 1).mark!!
        assertTrue(fast < slow); assertTrue(fast in 9.8f..13.5f); assertTrue(slow < 17f)
        // Same foot again and again is slower than swapping.
        val same = TrackRun(TrackEvent.SPRINT, 1f).also { r -> var next = 1.02f; while (!r.finished && r.t < 40f) { if (r.t >= next) { r.tap(0); next += 1f / 8f }; r.step(1f / 120f) } }
        println("@ one foot only: ${same.mark}"); assertTrue(same.mark!! > fast + 2f)
        // False start.
        val fs = TrackRun(TrackEvent.SPRINT, 2f); fs.step(.5f); assertTrue(!fs.tap(0)); assertTrue(fs.falseStart)
        // Hurdles: jumping in time clears them all; never jumping knocks them down and is slower.
        val clean = go(TrackEvent.HURDLES, 7f, 2); println("@ hurdles clean: ${clean.mark}, knocked ${clean.down.count { it }}")
        val sloppy = TrackRun(TrackEvent.HURDLES, 1f).also { r -> var next = 1.02f; var f = 0; while (!r.finished && r.t < 60f) { if (r.t >= next) { r.tap(f); f = 1 - f; next += 1f / 7f }; r.step(1f / 120f) } }
        println("@ hurdles never jumping: ${sloppy.mark}, knocked ${sloppy.down.count { it }}")
        assertTrue(clean.down.count { it } <= 2); assertTrue(sloppy.down.all { it }); assertTrue(sloppy.mark!! > clean.mark!! + 3f)
        // Long jump: a low angle near 21 degrees goes furthest; past the board is a foul.
        for (hold in listOf(.15f, .36f, .8f)) println("@ long jump holding $hold s: ${go(TrackEvent.LONG_JUMP, 7f, 3, hold).mark}")
        assertTrue(go(TrackEvent.LONG_JUMP, 7f, 3, .36f).mark!! > go(TrackEvent.LONG_JUMP, 7f, 3, .9f).mark!!)
        assertEquals(-1f, go(TrackEvent.LONG_JUMP, 7f, 3, .36f, early = -1f).mark)
        // Javelin: about 38 degrees is best.
        for (hold in listOf(.4f, .72f, 1.2f)) println("@ javelin holding $hold s: ${go(TrackEvent.JAVELIN, 7f, 4, hold).mark}")
        assertTrue(go(TrackEvent.JAVELIN, 7f, 4, .72f).mark!! > go(TrackEvent.JAVELIN, 7f, 4, .3f).mark!!)
    }

    @Test fun meetFlows() {
        var s = Athletics.new(1, 5); assertEquals(TrackEvent.SPRINT, s.event); s = Athletics.mark(s, 12.3f); assertTrue(s.done); assertEquals(12.3f, s.records[0])
        s = Athletics.next(s, 6); assertEquals(1, s.round)
        var lj = Athletics.new(3, 5); assertEquals(TrackEvent.LONG_JUMP, lj.event); lj = Athletics.mark(lj, -1f); lj = Athletics.mark(lj, 5.1f); assertTrue(!lj.done); lj = Athletics.mark(lj, 4.9f); assertTrue(lj.done); assertEquals(5.1f, lj.best(0))
        var two = Athletics.new(1, 5, two = true); two = Athletics.mark(two, 12f); assertEquals(1, two.turn); two = Athletics.mark(two, 11.5f); assertTrue(two.done); two = Athletics.next(two, 7); assertEquals(listOf(0, 1), two.wins)
        assertEquals(1, Athletics.place(TrackEvent.SPRINT, 10f, listOf(11f, 12f, 13f))); assertEquals(4, Athletics.place(TrackEvent.SPRINT, 14f, listOf(11f, 12f, 13f))); assertEquals(4, Athletics.place(TrackEvent.SPRINT, null, listOf(11f, 12f, 13f)))
        val json = GameSaveJson.encodeToString(TrackState.serializer(), lj); assertEquals(lj, GameSaveJson.decodeFromString(TrackState.serializer(), json))
    }

    /** A child tapping 5 times a second wins a medal on the first levels; a quick, steady tapper still can later on. */
    @Test fun levelsAreFair() {
        for (level in 1..16) {
            val s = Athletics.new(level, 3); val e = s.event; val rivals = Athletics.rivals(e, level, 3)
            val kid = go(e, 5.5f, level, if (e == TrackEvent.JAVELIN) .72f else .36f).mark; val pro = go(e, 9f, level, if (e == TrackEvent.JAVELIN) .72f else .36f).mark
            println("@ level $level ${e.title}: rivals $rivals, a child ${kid} (place ${Athletics.place(e, kid, rivals)}), quick ${pro} (place ${Athletics.place(e, pro, rivals)})")
            if (level <= 4) assertTrue(Athletics.place(e, kid, rivals) <= 3, "level $level too hard")
            assertTrue(Athletics.place(e, pro, rivals) <= 3, "level $level cannot be won")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: TrackState) = GameSaveJson.encodeToString(TrackState.serializer(), s)
        SportScreen("track", g, false, level = 1).use { v ->
            v.wait(1400); v.shot("start"); v.wait(2200)
            repeat(14) { v.tap(.1f, .9f); v.tap(.9f, .9f) }; v.shot("run"); repeat(40) { v.tap(.1f, .9f); v.tap(.9f, .9f) }; v.wait(800); v.shot("finish"); v.wait(2500); v.shot("after")
        }
        SportScreen("track", g, false, level = 2).use { v -> v.wait(4000); repeat(16) { v.tap(.1f, .9f); v.wait(60); v.tap(.9f, .9f); v.wait(60) }; v.shot("hurdles") }
        SportScreen("track", g, true, level = 3).use { v -> v.wait(1200); repeat(16) { v.tap(.1f, .9f); v.wait(55); v.tap(.9f, .9f); v.wait(55) }; v.shot("longjump_night") }
        SportScreen("track", g, false, level = 4).use { v -> v.wait(1200); repeat(22) { v.tap(.1f, .9f); v.wait(55); v.tap(.9f, .9f); v.wait(55) }; v.press(.5f, .9f); v.wait(500); v.shot("javelin_hold"); v.release(.5f, .9f); v.wait(1200); v.shot("javelin_fly") }
        SportScreen("track", g, false, level = 1).use { v -> v.store.setFriends(g.id, true); v.wait(1600); v.shot("two") }
        SportScreen("track", g, false, 1280, 800, 1f, level = 2).use { it.wait(3600); it.shot("desk") }
        SportScreen("track", g, true, 2340, 1080, 2.75f, level = 1).use { it.wait(1600); it.shot("side") }
        SportScreen("track", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(1600); it.shot("small") }
        for (i in 0..3) SportScreen("track", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2100); v.shot("guide$i") }
    }
}
