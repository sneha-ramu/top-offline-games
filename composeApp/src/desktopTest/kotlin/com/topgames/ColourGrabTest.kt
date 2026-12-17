package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.PI
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ColourGrabTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "colour_territory_4p", title = "Colour Grab", subtitle = "Paint the most of the canvas in a minute")
    private val W = ColourGrab.W

    @Test fun rules() {
        val s0 = ColourGrab.start(1, false, false, 4, 1, 5)
        for (p in 0..3) assertEquals(4, s0.count(p), "each painter starts with a home of four")
        // A shot from the lower left lands on the first cell that is not its own and paints a patch there.
        val (s1, sp) = ColourGrab.fire(s0, 0, -PI.toFloat() / 4)
        assertTrue(sp.painted > 3); assertTrue(s1.count(0) > 4)
        // Homes can never be painted over.
        var s = s0; repeat(40) { s = ColourGrab.fire(s, 0, ColourGrab.aim(0, it * .31f)).first }
        for (p in 1..3) for ((x, y) in ColourGrab.home(p)) assertEquals(p, s.cells[y * W + x])
        // A closed loop takes what is inside it.
        val ring = s0.cells.toMutableList(); for (y in 10..14) for (x in 3..7) if (x == 3 || x == 7 || y == 10 || y == 14) ring[y * W + x] = 0
        for (y in 14 until ColourGrab.H) ring[y * W + 3] = 0
        ring[(ColourGrab.H - 1) * W + 2] = 0
        ring[14 * W + 7] = -1
        val ringed = s0.copy(cells = ring)
        val closed = ColourGrab.fire(ringed, 0, ColourGrab.aim(0, 0f)).first
        // The ring is joined to home, so none of it dries; the shot only adds.
        assertTrue(closed.count(0) >= ringed.count(0), "joined paint kept")
        // Paint cut off from its home dries away.
        val cut = s0.cells.toMutableList(); cut[5 * W + 6] = 1; cut[6 * W + 6] = 1
        val dried = ColourGrab.fire(s0.copy(cells = cut), 2, -PI.toFloat() * .75f).first
        assertTrue(dried.cells[5 * W + 6] != 1 && dried.cells[6 * W + 6] != 1, "loose paint dried")
        // A round ends after a minute; the next round counts the win.
        var t = s1; repeat(70) { t = ColourGrab.tick(t, 1f) }; assertTrue(t.over)
        val n = ColourGrab.next(t); assertEquals(1, n.rounds); assertEquals(1, n.won.sum()); assertTrue(!n.over)
        val save = DuoSave(s1, n.copy(two = true, people = 3), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(ColourGrabState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(ColourGrabState.serializer()), save)))
    }

    /** A plain person taps about twice a second, aiming roughly where there is ground to take. */
    private fun round(level: Int, seats: Int, seed: Int): ColourGrabState {
        var s = ColourGrab.start(level, false, false, seats, 1, seed); val rng = Random(seed)
        val bots = (1 until seats).map { ColourGrabBot(it, ColourGrabBot.mix(level, 1), seed * 3 + it) }
        var t = 0f; var next = .5f; val dt = 1f / 30f
        while (t < ColourGrab.ROUND) {
            t += dt
            for ((i, b) in bots.withIndex()) if (b.step(s, t, dt)) s = ColourGrab.fire(s, i + 1, ColourGrab.aim(i + 1, t)).first
            if (t >= next) { next = t + .35f + rng.nextFloat() * .4f
                // Fires when the nozzle points somewhere it would gain, a little better than at random.
                if (ColourGrab.gain(s, 0, ColourGrab.aim(0, t)) > 2f || rng.nextFloat() < .3f) s = ColourGrab.fire(s, 0, ColourGrab.aim(0, t)).first }
        }
        return ColourGrab.tick(s, ColourGrab.ROUND)
    }

    @Test fun levelsAreFair() {
        for (seats in listOf(2, 4)) for (level in listOf(1, 6, 14)) {
            val n = 30; var wins = 0; var share = 0f
            for (seed in 1..n) { val s = round(level, seats, seed); if (s.leader == 0) wins++; share += s.count(0) / (W * ColourGrab.H).toFloat() }
            println("@ $seats painters, level $level: a plain person wins $wins of $n, keeps ${(share / n * 100).toInt()}% of the canvas")
            if (level == 1) assertTrue(wins > n * (if (seats == 2) 60 else 35) / 100, "level 1 too hard")
            if (level == 14) assertTrue(wins < n * 90 / 100, "level 14 too easy")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(solo: ColourGrabState, duo: ColourGrabState = ColourGrab.start(1, true, true, 4, 2, 9), two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(ColourGrabState.serializer()), DuoSave(solo, duo, two))
        SportScreen("colour", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .5f); v.wait(1000); v.shot("count"); v.wait(1200)
            repeat(10) { v.tap(.25f, .86f); v.wait(420) }; v.shot("mid"); repeat(16) { v.tap(.25f, .86f); v.wait(500) }; v.shot("later")
        }
        SportScreen("colour", g, true, level = 7).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2400); repeat(20) { v.tap(.25f, .86f); v.wait(380) }; v.shot("night") }
        SportScreen("colour", g, false, save = json(ColourGrab.start(1, false, false, 4, 1, 3), ColourGrab.start(1, true, true, 4, 4, 9), true)).use { v ->
            v.wait(400); v.shot("four0"); v.tap(.5f, .5f); v.wait(2200); repeat(14) { v.tap(.25f, .86f); v.tap(.75f, .29f); v.tap(.75f, .86f); v.tap(.25f, .29f); v.wait(400) }; v.shot("four") }
        SportScreen("colour", g, false, save = json(ColourGrab.start(1, false, false, 4, 1, 3), ColourGrab.start(1, true, true, 2, 2, 9), true)).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2200); repeat(12) { v.tap(.25f, .86f); v.tap(.75f, .29f); v.wait(450) }; v.shot("two") }
        SportScreen("colour", g, false, 1280, 800, 1f, level = 4).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2200); repeat(12) { v.tap(.7f, .5f); v.wait(400) }; v.shot("desk") }
        SportScreen("colour", g, true, 2340, 1080, 2.75f, level = 8).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2200); repeat(12) { v.tap(.06f, .8f); v.wait(420) }; v.shot("side") }
        SportScreen("colour", g, false, 720, 1280, 2.1f, endless = true).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2400); repeat(8) { v.tap(.25f, .86f); v.wait(420) }; v.shot("small") }
        for (i in 0..3) SportScreen("colour", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
