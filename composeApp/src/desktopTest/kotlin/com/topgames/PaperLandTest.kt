package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class PaperLandTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "paper_territory", title = "Paper Land", subtitle = "Loop out, come home, claim the paper")
    private fun alone(): PaperRun { val r = PaperRun(1, 5); for (m in r.movers.drop(1)) for (i in r.own.indices) if (r.own[i] == m.id) r.own[i] = 0; r.movers.subList(1, r.movers.size).clear(); return r }
    /** Turns the player and lets it walk [n] squares. */
    private fun go(r: PaperRun, d: Int, n: Int) { r.steer(d); var moved = 0; var x = r.player.x; var y = r.player.y; var k = 0
        while (moved < n && !r.over && k++ < 2000) { r.step(1f / PaperLand.HZ); if (r.player.x != x || r.player.y != y) { moved++; x = r.player.x; y = r.player.y } } }

    @Test fun everyoneStartsWithAHome() { val r = PaperRun(10, 3); assertEquals(1 + PaperLand.rivals(10), r.movers.size); for (m in r.movers) assertEquals(9, r.count(m.id), "mover ${m.id}") }

    @Test fun aLoopClaimsTheInside() {
        val r = alone(); val before = r.count(1)
        go(r, 3, 4); assertEquals(3, r.player.trail.size); go(r, 0, 3); go(r, 1, 4); go(r, 2, 2)
        assertTrue(r.player.alive); assertTrue(r.player.trail.isEmpty(), "home again"); val after = r.count(1)
        assertTrue(after >= before + 15, "claimed ${after - before}"); assertEquals(0, r.trail.count { it != 0 })
    }

    @Test fun yourOwnTrailKnocksYouOut() { val r = alone(); go(r, 3, 4); go(r, 0, 1); go(r, 1, 1); go(r, 2, 2); assertFalse(r.player.alive); assertTrue(r.over); assertFalse(r.won) }

    @Test fun turningStraightBackOutsideIsNotAMove() { val r = alone(); go(r, 3, 3); r.steer(1); go(r, 3, 1); assertTrue(r.player.alive) }

    @Test fun theEdgeTurnsYouAlong() { val r = alone(); go(r, 0, 30); assertTrue(r.player.alive); assertTrue(r.player.x == PaperLand.W - 1 || r.player.y != PaperLand.H - 7) }

    @Test fun cuttingATrailKnocksTheRivalOut() {
        val r = PaperRun(1, 5); val rival = r.movers[1]; rival.speed = 0f
        // Put a rival trail just in front of the player.
        val c = r.cell(r.player.x, r.player.y - 3); r.trail[c] = rival.id; rival.trail += c
        go(r, 3, 3); assertFalse(rival.alive); assertTrue(r.player.alive); assertEquals(1, r.player.knocks); assertEquals(0, r.count(rival.id))
        var k = 0; while (!rival.alive && k++ < PaperLand.HZ * 5) r.step(1f / PaperLand.HZ); assertTrue(rival.alive, "comes back on a fresh home")
    }

    @Test fun reachingTheGoalWins() { val r = alone(); for (i in r.own.indices) if (i % 3 != 0) r.own[i] = 1; r.step(1f / PaperLand.HZ); assertTrue(r.over && r.won && r.reached) }

    @Test fun timeRunsOutAndTheBiggestWins() { val r = alone(); var k = 0; while (!r.over && k++ < PaperLand.HZ * 200) { if (k % 40 == 0) r.steer(listOf(0, 1, 2, 3)[k / 40 % 4]); r.step(1f / PaperLand.HZ) }; assertTrue(r.over) }

    @Test fun roundsAlwaysEndAndRivalsPlay() {
        var rivalClaims = 0; var selfKnocks = 0; var rivalKnocks = 0
        for (strength in listOf(1, 3, 6, 10, 18, 30)) for (seed in 1..3) {
            val r = PaperRun(strength, seed); val rng = Random(seed); var k = 0
            while (!r.over && k++ < PaperLand.HZ * 120) { if (k % 25 == 0) r.steer(rng.nextInt(4)); r.step(1f / PaperLand.HZ)
                for (e in r.events) { if (e.event == PaperEvent.CLAIM && e.who != 1) rivalClaims++; if (e.event == PaperEvent.KNOCK && e.by == e.who) selfKnocks++; if (e.event == PaperEvent.KNOCK) rivalKnocks++ }; r.events.clear() }
            assertTrue(r.over, "strength $strength seed $seed") }
        println("paper: rival claims $rivalClaims, rival self-knocks $selfKnocks, rival knocks $rivalKnocks")
        assertTrue(rivalClaims > 15); assertTrue(selfKnocks * 6 < rivalClaims, "rivals rarely run into their own trail")
    }

    @Test fun rivalsAloneGrowTheirLand() { val r = PaperRun(8, 9); r.player.speed = 0f; repeat(PaperLand.HZ * 30) { r.step(1f / PaperLand.HZ) }; assertTrue(r.movers.drop(1).sumOf { r.count(it.id) } > 60, "rivals claimed ${r.movers.drop(1).map { r.count(it.id) }}") }

    @Test fun saveCarriesOn() { val s = PaperLandState(4, true, 9, 3, 1); assertEquals(s, GameSaveJson.decodeFromString(PaperLandState.serializer(), GameSaveJson.encodeToString(PaperLandState.serializer(), s))) }

    @Test fun playOnScreen() {
        val g = game
        GameScreen("paper", g, false).use { s -> s.wait(700); s.shot("start")
            s.drag(.5f, .6f, .5f, .5f, 100); s.wait(700); s.shot("out"); s.drag(.4f, .5f, .55f, .5f, 100); s.wait(500); s.drag(.5f, .4f, .5f, .55f, 100); s.wait(700); s.drag(.6f, .5f, .45f, .5f, 100); s.wait(900); s.shot("claimed"); s.wait(6000); s.shot("later") }
        for (l in listOf(5, 12)) GameScreen("paper$l", g, l == 12, level = l).use { s -> s.wait(700); s.drag(.5f, .6f, .5f, .5f, 100); s.wait(4000); s.shot("play") }
        GameScreen("paper", g, true, endless = true).use { s -> s.wait(700); s.shot("endless") }
        GameScreen("paper", g, false, 1280, 800, 1f, level = 3).use { s -> s.wait(600); s.shot("desk") }
        GameScreen("paper", g, true, 2340, 1080, 2.75f, level = 7).use { s -> s.wait(600); s.shot("side") }
        GameScreen("paper", g, false, 720, 1280, 2.1f, level = 8).use { s -> s.wait(600); s.shot("small") }
        GameScreen("paper", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
