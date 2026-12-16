package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoonTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "quick_draw_2p", title = "Quick Draw", subtitle = "Wait for the bell, then draw first")

    /** The bell comes at a hidden time; the false alarms never sit right on it; early taps lose. */
    @Test fun roundsAndRules() {
        for (n in 0 until 300) { val r = Noon.round(7, n); assertTrue(r.bell in Noon.MIN..Noon.MAX); assertTrue(r.cues.all { it.at < r.bell - .3f && it.at > .5f }) }
        val r = NoonRound(3f, emptyList())
        assertNull(Noon.judge(r, listOf(null, null)))
        assertEquals(NoonVerdict(1, NoonEnd.EARLY, listOf(-1f, null)), Noon.judge(r, listOf(2f, null)))
        val v = Noon.judge(r, listOf(3.3f, 3.25f))!!; assertEquals(1, v.winner); assertEquals(NoonEnd.DRAW, v.end)
        assertEquals(0, Noon.judge(r, listOf(3.2f, null))!!.winner)
        var s = NoonState(1); repeat(3) { s = Noon.score(s, NoonVerdict(0, NoonEnd.DRAW, listOf(.3f - it * .01f, .5f))) }
        assertEquals(0, s.winner); assertEquals(.28f, s.best, 1e-5f); assertEquals(3, Noon.stars(s))
        val save = DuoSave(s, Noon.next(s), false); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(NoonState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(NoonState.serializer()), save)))
    }

    /** A plain person draws in about 0.3 s and jumps the gun one round in twenty-five. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 5, 12)) {
            var wins = 0; val n = 300
            for (seed in 1..n) {
                var s = NoonState(level, seed = seed); val rng = Random(seed); var k = 0
                while (s.winner < 0) { val r = Noon.round(seed, k); val me = if (rng.nextFloat() < .04f) r.cues.firstOrNull()?.at ?: (r.bell - .2f) else r.bell + .32f + (rng.nextFloat() - .5f) * .16f
                    s = Noon.score(s, Noon.judge(r, listOf(me, Noon.botTime(r, level, 1, seed, k)))!!); k++ }
                if (s.winner == 0) wins++
            }
            println("@ level $level: a plain person wins $wins of $n duels (computer draws in about ${Noon.botDraw(level, 1)} s)")
            if (level == 1) assertTrue(wins > n * 7 / 10, "level 1 too hard"); if (level == 12) assertTrue(wins < n / 2, "late levels too easy")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("noon", g, false, level = 1).use { v ->
            v.wait(600); v.shot("start"); v.tap(.5f, .85f); v.wait(500); v.shot("steady"); v.wait(2200); v.shot("waiting"); v.wait(1600); v.shot("waiting2")
            v.wait(3400); v.shot("after"); v.wait(2500); v.shot("next")
        }
        // Drawing too soon.
        SportScreen("noon", g, true, level = 2).use { v -> v.tap(.5f, .85f); v.wait(1800); v.tap(.5f, .85f); v.wait(400); v.shot("early") }
        SportScreen("noon", g, false, save = GameSaveJson.encodeToString(DuoSave.serializer(NoonState.serializer()), DuoSave(NoonState(1), NoonState(1, true, true, mine = 1), true))).use { v -> v.tap(.5f, .85f); v.wait(1600); v.shot("two") }
        SportScreen("noon", g, false, 1280, 800, 1f, level = 4).use { it.wait(800); it.shot("desk") }
        SportScreen("noon", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(800); it.shot("side") }
        SportScreen("noon", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("noon", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2200); v.shot("guide$i") }
    }
}
