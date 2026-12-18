package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class TableTourTest {
    private val game get() = GameCatalog500.byId("table_tennis_rally")!!.copy(id = "table_tennis_tour", title = "Table Tennis Tour", subtitle = "Four venues, four rivals, one world tour")
    private fun json(s: TourState) = GameSaveJson.encodeToString(TourState.serializer(), s)

    @Test fun scoringIsReal() {
        var s = TableTour.new(1, 1, false)
        assertEquals(0, s.server); s = TableTour.point(s, 0, 3, false); assertEquals(0, s.server); s = TableTour.point(s, 1, 3, false); assertEquals(1, s.server)
        s = s.copy(me = 10, them = 10); assertEquals(0, s.server); assertEquals(1, s.copy(me = 11).server, "one serve each from ten all")
        assertEquals(-1, s.copy(me = 11, them = 10).winner); assertEquals(0, s.copy(me = 12, them = 10).winner); assertEquals(1, TourState(1, 1, me = 4, them = 11).winner)
        // The tour: two matches a venue, then round and round.
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3, 0, 1, 2, 3), (1..12).map { TableTour.venueOf(it, false, 0) })
        assertTrue(TableTour.skill(1, false, 0, 0) < TableTour.skill(8, false, 0, 0)); assertTrue(TableTour.skill(40, false, 0, 0) <= .97f)
        assertEquals(s, GameSaveJson.decodeFromString(TourState.serializer(), json(s)))
    }

    /** Plays a ball out until something happens, with nobody hitting it. */
    private fun fly(r: TourRally): Int { var e = 0; var n = 0; while (r.winner < 0 && !r.let && n++ < 4000) { val x = r.step(1f / 240f); if (x != 0) e = x; if (r.canHit(1 - r.last)) return -2 }; return e }

    @Test fun strokesLandWhereTheyShould() {
        val rng = Random(3); var inside = 0; var serves = 0
        // A middling stroke from the right place lands in, and the other side can then play it.
        repeat(200) {
            val r = TourRally(1); r.waiting = false; r.serving = false; r.last = 1; r.bounces[0] = 1
            val b = r.ball; b.x = (rng.nextFloat() - .5f) * .8f; b.y = TableTour.TOP + .22f; b.z = -TableTour.MEET
            TableTour.play(b, TourStroke(.55f, (rng.nextFloat() - .5f), .6f), 0, rng); r.struck(0)
            if (fly(r) == -2) inside++
        }
        println("good strokes that landed in: $inside / 200"); assertTrue(inside > 175)
        // Serves: first bounce on your own half, then on the other.
        repeat(200) {
            val r = TourRally(0); val b = r.ball; b.y = TableTour.TOP + .2f
            TableTour.serve(b, 0, (rng.nextFloat() - .5f) * .9f, .5f + .7f * rng.nextFloat(), -TableTour.HL * .5f, (rng.nextFloat() - .5f)); r.struck(0)
            if (fly(r) == -2) serves++
        }
        println("serves in: $serves / 200"); assertTrue(serves > 170)
        // A serve asked for beyond the far end flies long: it is worked out honestly, not pulled back onto the table.
        var longServes = 0
        repeat(100) { val r = TourRally(0); val b = r.ball; b.y = TableTour.TOP + .2f
            TableTour.serve(b, 0, (rng.nextFloat() - .5f) * .6f, 1.55f + .2f * rng.nextFloat(), -TableTour.HL * .5f, 0f, 0f, rng); r.struck(0); fly(r); if (r.winner == 1) longServes++ }
        println("serves hit too long, lost: $longServes / 100"); assertTrue(longServes > 85)
        // A badly timed serve wobbles: some still land, some do not.
        var wobbly = 0
        repeat(100) { val r = TourRally(0); val b = r.ball; b.y = TableTour.TOP + .2f
            TableTour.serve(b, 0, 0f, .9f, -TableTour.HL * .5f, 0f, 1f, rng); r.struck(0); if (fly(r) != -2) wobbly++ }
        println("badly timed serves lost: $wobbly / 100"); assertTrue(wobbly in 10..95)
        // Wild strokes go wrong by themselves: far to the side is wide, far too hard is long.
        var wide = 0; var long = 0
        repeat(100) {
            for (k in 0..1) { val r = TourRally(1); r.waiting = false; r.serving = false; r.last = 1; r.bounces[0] = 1; val b = r.ball; b.y = TableTour.TOP + .2f; b.z = -TableTour.MEET
                TableTour.play(b, if (k == 0) TourStroke(.55f, 1.7f, .5f) else TourStroke(1.2f, 0f, -.2f), 0, rng); r.struck(0); fly(r); if (r.winner == 1) { if (k == 0) wide++ else long++ } }
        }
        println("wild strokes lost: wide $wide / 100, long $long / 100"); assertTrue(wide > 60 && long > 50)
    }

    @Test fun rivalsAreFairButBeatable() {
        // A steady player who plays a fair stroke every time, against each rival on the tour and later.
        for (level in listOf(1, 4, 8, 20)) {
            var mine = 0; var theirs = 0; val rng = Random(level)
            repeat(400) { i ->
                val s = TourState(level, 1, me = 0, them = 0); val r = TourRally(1); r.waiting = false; r.serving = false; r.last = 1; r.bounces[0] = 1
                val b = r.ball; b.x = 0f; b.y = TableTour.TOP + .25f; b.z = -TableTour.MEET
                var n = 0
                while (r.winner < 0 && !r.let && n++ < 400) {
                    val who = 1 - r.last; if (who == 0) TableTour.play(b, TourStroke(.45f + .3f * rng.nextFloat(), (rng.nextFloat() - .5f) * 1.2f, if (rng.nextBoolean()) .6f else -.6f, late = (rng.nextFloat() - .5f) * .12f), 0, rng)
                    else { val (_, st) = TableTour.rival(b, s, 8f, .5f, rng); TableTour.play(b, st, 1, rng) }
                    r.struck(who); var guard = 0; while (r.winner < 0 && !r.let && !r.canHit(1 - r.last) && guard++ < 3000) r.step(1f / 240f)
                    // Meet it where a player would: once it is past the bounce and near the end.
                    while (r.winner < 0 && r.canHit(1 - r.last) && abs(b.z) < TableTour.MEET - .05f && guard++ < 3000) r.step(1f / 240f)
                }
                if (r.winner == 0) mine++ else if (r.winner == 1) theirs++
            }
            println("level $level (${TableTour.Venues[TableTour.venueOf(level, false, 0)].rival}): you $mine, rival $theirs")
            assertTrue(mine + theirs > 300); if (level == 1) assertTrue(mine > theirs, "the first rival should be beatable")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("tour", g, false, level = 1).use { v -> v.wait(900); v.shot("map"); v.tap(.5f, .86f); v.wait(1200); v.shot("serve"); v.wait(300); v.drag(.5f, .80f, .52f, .58f, 160); v.wait(500); v.shot("served"); v.wait(900); v.shot("rally"); v.drag(.5f, .82f, .46f, .60f, 150); v.wait(700); v.shot("rally2"); v.wait(2500); v.shot("later") }
        val mid = TourState(3, 5, me = 4, them = 3)
        SportScreen("tour", g, true, level = 3, save = json(mid)).use { v -> v.wait(700); v.tap(.5f, .86f); v.wait(1800); v.shot("hall") }
        SportScreen("tour", g, false, level = 5, save = json(mid.copy(level = 5))).use { v -> v.wait(700); v.tap(.5f, .86f); v.wait(1800); v.shot("park") }
        SportScreen("tour", g, true, level = 7, save = json(mid.copy(level = 7))).use { v -> v.wait(700); v.tap(.5f, .86f); v.wait(1800); v.shot("arena") }
        SportScreen("tour", g, false, 1280, 800, 1f, level = 7, save = json(mid.copy(level = 7))).use { v -> v.wait(700); v.shot("desk_map"); v.tap(.62f, .9f); v.wait(1500); v.shot("desk") }
        SportScreen("tour", g, false, 2340, 1080, 2.75f, level = 5, save = json(mid.copy(level = 5))).use { v -> v.wait(700); v.tap(.62f, .9f); v.wait(1500); v.shot("side") }
        SportScreen("tour", g, false, 720, 1280, 2.1f, level = 2).use { v -> v.wait(900); v.shot("small_map") }
        for (i in 0..4) SportScreen("tour", g, i == 1 || i == 3, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
