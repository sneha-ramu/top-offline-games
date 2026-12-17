package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.sign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkateParkTest {
    private val game get() = GameCatalog500.byId("sumo_ring_clash_2p")!!.copy(id = "skateboard_tricks", title = "Skate Park", subtitle = "Pump, flip and grind for big combos")

    /** A skater who pumps at the steep part and does one trick early in each air. */
    private fun pipeRider(r: SkateSession, trick: Pair<Float, Float>? = -1f to 0f, seen: MutableList<SkateEvent>) {
        val (_, _, a) = Skate.pipe(r.s)
        if (!r.air && r.v * sign(r.s) < 0f && abs(a) > 1.0f) r.tap { e, _ -> seen += e }
        if (trick != null && r.air && r.trick == null && r.vy > 0f && r.y > Skate.LIP_H + .05f) r.swipe(trick.first, trick.second) { e, _ -> seen += e }
    }
    private fun ride(r: SkateSession, secs: Float, act: (SkateSession, MutableList<SkateEvent>) -> Unit): List<SkateEvent> {
        val seen = ArrayList<SkateEvent>(); var t = 0f
        while (t < secs && !r.over) { act(r, seen); r.step(Skate.DT) { e, _ -> seen += e }; t += Skate.DT }
        return seen
    }

    @Test fun halfpipe() {
        val lazy = SkateSession(SkateMode.PIPE, 1, true, 1); ride(lazy, 20f) { _, _ -> }
        val pumper = SkateSession(SkateMode.PIPE, 1, true, 1); val seen = ride(pumper, 30f) { r, s -> pipeRider(r, null, s) }
        println("@ pipe: lazy best air ${lazy.bestAir}, pumper best air ${pumper.bestAir}, ${seen.count { it == SkateEvent.LIP }} airs")
        assertTrue(pumper.bestAir > 1.2f, "pumping should give real air: ${pumper.bestAir}"); assertTrue(lazy.bestAir < pumper.bestAir)
        val tricky = SkateSession(SkateMode.PIPE, 1, false, 1); val t = ride(tricky, 70f) { r, s -> pipeRider(r, if ((r.time * 2).toInt() % 2 == 0) -1f to 0f else 0f to -1f, s) }
        println("@ pipe tricks: score ${tricky.score}, combo best ${tricky.bestCombo}, bails ${t.count { it == SkateEvent.BAIL }}, landed ${tricky.landed}")
        assertTrue(tricky.score > 2500 + 700 && SkateTrick.KICKFLIP in tricky.landed && tricky.over)
        // A trick started just before landing bails, and the ride goes on.
        val late = SkateSession(SkateMode.PIPE, 1, true, 1); var bails = 0
        ride(late, 25f) { r, s -> pipeRider(r, null, s); if (r.air && r.trick == null && r.vy < 0f && r.y < Skate.LIP_H + .15f) r.swipe(-1f, 0f) { e, _ -> if (e == SkateEvent.BAIL) bails++ } }
        assertTrue(late.time > 24f)
    }

    @Test fun street() {
        // Ollie just before each thing in the way; never stuck, and grinds happen.
        val r = SkateSession(SkateMode.STREET, 2, false, 3); val seen = ride(r, 70f) { s, list ->
            val next = s.things.firstOrNull { it.x + it.len > s.x }
            if (next != null && !s.air && s.grind == null && next.x - s.x in 1.5f..1.9f && next.kind != SkateThingKind.STAIRS && next.kind != SkateThingKind.KICKER) s.tap { e, _ -> list += e }
            if (s.air && s.trick == null && s.vy > 3f && next?.kind == SkateThingKind.CONE) s.swipe(1f, 0f) { e, _ -> list += e }
        }
        println("@ street: x ${r.x} score ${r.score} grinds ${seen.count { it == SkateEvent.GRIND_ON }} bails ${seen.count { it == SkateEvent.BAIL }} best grind ${r.grindBest}")
        assertTrue(r.x > 150f && r.over); assertTrue(seen.count { it == SkateEvent.GRIND_ON } >= 2)
        // Doing nothing: bails on the cones and boxes, but always gets up and rolls on.
        val idle = SkateSession(SkateMode.STREET, 2, true, 3); val e2 = ride(idle, 40f) { _, _ -> }
        assertTrue(idle.x > 60f, "a skater who does nothing got stuck at ${idle.x}"); assertTrue(e2.contains(SkateEvent.BAIL))
    }

    @Test fun eightTricks() {
        // Each of the eight swipe directions gives its own trick, and every one can be landed in the halfpipe.
        val ways = listOf(1f to 0f, 1f to -1f, 0f to -1f, -1f to -1f, -1f to 0f, -1f to 1f, 0f to 1f, 1f to 1f)
        val got = ways.map { (dx, dy) -> SkateTrick.of(dx, dy) }
        assertEquals(8, got.toSet().size, "eight directions, eight tricks: $got")
        assertEquals(SkateTrick.GRAB, SkateTrick.of(.1f, -1f)); assertEquals(SkateTrick.KICKFLIP, SkateTrick.of(-1f, .2f)); assertEquals(SkateTrick.TRE, SkateTrick.of(.8f, .7f))
        val r = SkateSession(SkateMode.PIPE, 1, true, 4); var n = 0
        ride(r, 90f) { s, seen -> pipeRider(s, null, seen); if (s.air && s.trick == null && s.vy > 0f && s.y > Skate.LIP_H + .05f) { val (dx, dy) = ways[n % 8]; n++; s.swipe(dx, dy) { e, _ -> seen += e } } }
        println("@ eight tricks: landed ${r.landed}, score ${r.score}")
        assertTrue(r.landed.containsAll(SkateTrick.airTricks), "not every trick could be landed: ${r.landed}")
    }

    @Test fun goalsAndSave() {
        for (level in 1..40) { val g = Skate.goal(level); assertTrue(g.text().isNotBlank()) }
        val s = SkateState(5, true, 3, 12000, 4, true); val json = GameSaveJson.encodeToString(SkateState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(SkateState.serializer(), json))
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("skate", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .5f); v.wait(1200); v.tap(.5f, .5f); v.wait(400); v.shot("ride"); v.wait(900); v.drag(.5f, .5f, .3f, .5f, 120); v.wait(150); v.shot("trick"); v.wait(2000); v.shot("later")
        }
        SportScreen("skate", g, false, level = 2).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(1800); v.shot("street"); v.tap(.5f, .5f); v.wait(300); v.shot("ollie") }
        SportScreen("skate", g, true, level = 1).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2500); v.shot("night") }
        SportScreen("skate", g, true, level = 4).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2500); v.shot("nightstreet") }
        SportScreen("skate", g, false, 1280, 800, 1f, level = 3).use { it.wait(400); it.tap(.6f, .6f); it.wait(2500); it.shot("desk") }
        SportScreen("skate", g, true, 2340, 1080, 2.75f, level = 2).use { it.wait(400); it.tap(.6f, .6f); it.wait(2500); it.shot("side") }
        SportScreen("skate", g, true, 2340, 1080, 2.75f, level = 1).use { it.wait(400); it.tap(.6f, .6f); it.wait(3000); it.shot("sidepipe") }
        SportScreen("skate", g, false, 640, 1136, 2f, level = 1).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2600); v.shot("smallpipe") }
        SportScreen("skate", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(400); it.tap(.5f, .6f); it.wait(2000); it.shot("small") }
        for (i in 0..3) SportScreen("skate", g, i == 3, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
