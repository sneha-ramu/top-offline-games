package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FishingTest {
    private val game get() = GameCatalog500.byId("sumo_ring_clash_2p")!!.copy(id = "fishing_cast", title = "Fishing", subtitle = "Cast, strike and reel in")

    /** An angler who casts, strikes on the bite and reels with care: lets go when the line is tight. */
    private fun angle(p: FishingPond, careful: Boolean, limit: Float = 120f, cast: Float = .5f): List<FishingEvent> {
        val seen = ArrayList<FishingEvent>(); var t = 0f
        while (t < limit) {
            when (p.phase) {
                FishingPhase.READY -> p.aim(cast)
                FishingPhase.AIM -> p.cast { _, _ -> }
                FishingPhase.WAIT -> if (p.biting) p.strike { e, _ -> seen += e }
                FishingPhase.HOOKED -> p.reel(if (careful) p.tension < .8f else true)
                FishingPhase.LANDED, FishingPhase.LOST -> p.again()
                else -> {}
            }
            p.step(Fishing.DT) { e, _ -> seen += e }; t += Fishing.DT
        }
        return seen
    }

    @Test fun kindsAndGoals() {
        assertTrue(Fishing.kinds.size >= 24); assertEquals(Fishing.kinds.size, Fishing.kinds.map { it.id }.toSet().size)
        for (spot in FishingSpot.entries) for (time in FishingTime.entries) { val here = Fishing.here(spot, time); assertTrue(here.size >= 4, "only ${here.size} kinds at $spot $time") }
        // Every kind lives somewhere and some time a player can reach.
        for (k in Fishing.kinds) assertTrue(FishingSpot.entries.any { s -> FishingTime.entries.any { t -> k in Fishing.here(s, t) } }, "${k.name} lives nowhere")
        for (level in 1..60) for (dark in listOf(false, true)) { val g = Fishing.goal(level, dark); if (g.kind == FishingGoalKind.KIND) assertTrue(g.fish!! in Fishing.here(Fishing.spot(level), Fishing.time(level, dark))) }
        var s = FishingState(3); s = Fishing.land(s, Fishing.kinds[3], 4.2f, null); s = Fishing.land(s, Fishing.kinds[3], 2f, null)
        assertEquals(2, s.log[3]!!.count); assertEquals(4.2f, s.log[3]!!.best)
        val json = GameSaveJson.encodeToString(FishingState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(FishingState.serializer(), json))
    }

    @Test fun careful_angler_catches_and_a_rough_one_snaps() {
        var careful = 0; var rough = 0; var snaps = 0; val kinds = HashSet<String>()
        for ((i, spot) in FishingSpot.entries.withIndex()) for (time in FishingTime.entries) {
            val a = FishingPond(spot, time, 40 + i); val e = angle(a, true); careful += e.count { it == FishingEvent.LANDED }
            val b = FishingPond(spot, time, 40 + i); val r = angle(b, false); rough += r.count { it == FishingEvent.LANDED }; snaps += r.count { it == FishingEvent.SNAP }
            kinds += a.fish.map { it.kind.name }
        }
        println("@ 12 spots x 2 minutes: careful angler landed $careful, rough one $rough with $snaps snapped lines")
        assertTrue(careful >= 24, "too few fish for a careful angler: $careful"); assertTrue(snaps > 0, "holding on never snaps the line")
    }

    @Test fun strikeTiming() {
        // Striking at nothing, or during a nibble, never hooks; any tap is allowed and the game goes on.
        val p = FishingPond(FishingSpot.LAKE_SHORE, FishingTime.DAY, 5); p.aim(.4f); p.cast { _, _ -> }
        var t = 0f; var hooked = false; var spooked = 0
        while (t < 60f) { if (p.phase == FishingPhase.WAIT && (t * 10).toInt() % 7 == 0) p.strike { e, _ -> if (e == FishingEvent.SPOOK) spooked++ }; if (p.phase == FishingPhase.HOOKED) hooked = true
            if (p.phase == FishingPhase.LANDED || p.phase == FishingPhase.LOST) p.again(); if (p.phase == FishingPhase.READY) { p.aim(.4f); p.cast { _, _ -> } }
            p.step(Fishing.DT); t += Fishing.DT }
        println("@ a jumpy striker: hooked $hooked, spooked $spooked")
        // Reeling in with nothing on brings the float back to cast again.
        val q = FishingPond(FishingSpot.SEA_PIER, FishingTime.NIGHT, 6); q.aim(1f); q.cast { _, _ -> }; repeat(200) { q.step(Fishing.DT) }
        q.reel(true); repeat(60 * 20) { q.step(Fishing.DT) }; assertEquals(FishingPhase.READY, q.phase)
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("fish", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.drag(.5f, .55f, .25f, .75f) { v.wait(300); v.shot("aim") }; v.wait(400); v.shot("cast"); v.wait(4000); v.shot("wait")
        }
        SportScreen("fish", g, true, level = 3).use { v -> v.wait(400); v.drag(.5f, .55f, .2f, .8f); v.wait(5000); v.shot("night") }
        SportScreen("fish", g, false, level = 2).use { v -> v.wait(400); v.drag(.5f, .55f, .3f, .7f); v.wait(5000); v.shot("dusk") }
        SportScreen("fish", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.drag(.6f, .55f, .3f, .7f); it.wait(4000); it.shot("desk") }
        SportScreen("fish", g, true, 2340, 1080, 2.75f, level = 7).use { it.wait(400); it.drag(.6f, .55f, .3f, .7f); it.wait(4000); it.shot("side") }
        SportScreen("fish", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(600); it.shot("small"); it.tap(.25f, .95f); it.wait(800); it.shot("book") }
        for (i in 0..3) SportScreen("fish", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2200); v.shot("guide$i") }
    }
}
