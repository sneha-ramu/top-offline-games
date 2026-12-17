package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeachVolleyTest {
    private val game get() = GameCatalog500.byId("sumo_ring_clash_2p")!!.copy(id = "volleyball_beach", title = "Beach Volley", subtitle = "Pass, set and spike on the sand")

    private fun rally(r: BeachVolleyRally, limit: Float = 40f, each: (BeachVolleyRally) -> Unit = {}): List<BeachVolleyEvent> {
        val seen = ArrayList<BeachVolleyEvent>(); var t = 0f
        while (r.winner < 0 && t < limit) { each(r); r.step(BeachVolley.DT) { e, _, _ -> seen += e }; t += BeachVolley.DT }
        return seen
    }

    @Test fun scoring() {
        var s = BeachVolleyState(1)
        repeat(14) { s = BeachVolley.point(s, 0) }; assertEquals(-1, s.winner); repeat(14) { s = BeachVolley.point(s, 1) }; assertEquals(-1, s.winner)
        s = BeachVolley.point(s, 0); s = BeachVolley.point(s, 0); assertEquals(0, s.winner, "16 to 14 should win")
        // The serve passes to the team that won the point, and within a team the players take turns.
        var t = BeachVolleyState(1, server = 0, turn1 = 0); t = BeachVolley.point(t, 1); assertEquals(1, t.server); assertEquals(1, t.turn1)
        t = BeachVolley.point(t, 1); assertEquals(1, t.turn1, "the same player serves again after winning the point")
        val json = GameSaveJson.encodeToString(DuoSave.serializer(BeachVolleyState.serializer()), DuoSave(t, null, false))
        assertEquals(t, GameSaveJson.decodeFromString(DuoSave.serializer(BeachVolleyState.serializer()), json).solo)
    }

    /** Computer against computer: rallies have passes, sets and attacks, and every one ends with a point. */
    @Test fun computersPlay() {
        var touches = 0; var spikes = 0; var long = 0; var ends = 0
        for (seed in 1..60) {
            val r = BeachVolleyRally(seed % 2, 0, seed, floatArrayOf(.8f, .8f), booleanArrayOf(false, false))
            val seen = rally(r); if (r.winner >= 0) ends++
            touches += seen.count { it == BeachVolleyEvent.PASS || it == BeachVolleyEvent.SET }; spikes += seen.count { it == BeachVolleyEvent.SPIKE || it == BeachVolleyEvent.SHOT }
            if (seen.count { it == BeachVolleyEvent.SPIKE || it == BeachVolleyEvent.SHOT } >= 2) long++
        }
        println("@ 60 rallies: $touches passes and sets, $spikes attacks, $long rallies with two or more attacks, $ends ended")
        assertEquals(60, ends); assertTrue(spikes > 40, "too few attacks: $spikes"); assertTrue(long >= 6, "rallies never go on")
    }

    /** A person who taps on time: passes, sets and spikes as the ball comes; also one who never taps, who loses the point. */
    @Test fun personPlays() {
        fun person(r: BeachVolleyRally, late: Float) {
            // Tap when the ball, falling, is near the hands of the one meant to play it.
            if (r.side != 0 || r.winner >= 0) return
            val m = r.receiver ?: return
            if (!r.served) { if (r.time > .3f && r.time < .35f) r.tap(0); if (r.by > 3.2f && r.bvy < 0f) r.tap(0); return }
            when (r.touches) {
                0 -> if (r.bvy < 0f && r.by < BeachVolley.PASS_Y + .1f + late && abs(r.bx - m.x) < 1f) r.tap(0)
                1 -> if (r.bvy < 0f && r.by < BeachVolley.SET_Y + .1f + late && abs(r.bx - m.x) < 1f) r.tap(0)
                2 -> if (!m.air && r.bvy < 0f && r.by < 4.0f && r.by > 3.6f) r.tap(0) else if (m.air && abs(r.by - m.reach()) < .3f) r.tap(0)
            }
        }
        var won = 0; var attacks = 0; val whys = ArrayList<String>()
        for (seed in 1..40) {
            val r = BeachVolleyRally(1, 0, seed, floatArrayOf(.5f, BeachVolley.mix(1, 1)), booleanArrayOf(true, false))
            val seen = ArrayList<Pair<BeachVolleyEvent, Int>>(); var t = 0f
            while (r.winner < 0 && t < 40f) { person(r, 0f); r.step(BeachVolley.DT) { e, team, _ -> seen += e to team }; t += BeachVolley.DT }
            if (r.winner == 0) won++; attacks += seen.count { (it.first == BeachVolleyEvent.SPIKE || it.first == BeachVolleyEvent.SHOT) && it.second == 0 }
            whys += "${if (r.winner == 0) "won" else "lost"}:${r.why}:${r.lastKind}:${r.last}"
        }
        println("@ how rallies ended: " + whys.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.joinToString { "${it.key}=${it.value}" })
        println("@ a person who taps on time at level 1 wins $won of 40 rallies, with $attacks attacks")
        assertTrue(attacks >= 15, "the person hardly ever got to attack: $attacks"); assertTrue(won >= 20, "level 1 too hard: $won")
        // Never tapping: the ball drops on your side.
        val r = BeachVolleyRally(1, 0, 9, floatArrayOf(.5f, .5f), booleanArrayOf(true, false)); rally(r); assertEquals(1, r.winner)
        // Serving: a human serve waits for the tap.
        val s = BeachVolleyRally(0, 0, 3, floatArrayOf(.5f, .5f), booleanArrayOf(true, false)); rally(s, 5f); assertTrue(!s.served, "the serve went without a tap")
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: BeachVolleyState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(BeachVolleyState.serializer()), DuoSave(if (two) BeachVolleyState(1) else s, if (two) s else BeachVolleyState(1, true, true), two))
        SportScreen("volley", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .55f); v.wait(500); v.tap(.5f, .55f); v.wait(500); v.shot("toss"); v.tap(.5f, .55f); v.wait(300); v.shot("serve"); v.wait(1500); v.shot("rally"); v.wait(1500); v.shot("later")
        }
        SportScreen("volley", g, true, level = 6, save = json(BeachVolleyState(6, mine = 9, theirs = 11, server = 1))).use { v -> v.wait(400); v.tap(.5f, .55f); v.wait(2200); v.shot("dusk") }
        SportScreen("volley", g, false, save = json(BeachVolleyState(1, true, true, mine = 3, theirs = 4), true)).use { v -> v.wait(400); v.tap(.3f, .55f); v.wait(1500); v.shot("two") }
        SportScreen("volley", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.tap(.6f, .6f); it.wait(2000); it.shot("desk") }
        SportScreen("volley", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(400); it.tap(.6f, .6f); it.wait(2000); it.shot("side") }
        SportScreen("volley", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("volley", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
