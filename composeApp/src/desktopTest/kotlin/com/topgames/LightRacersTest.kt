package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LightRacersTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "light_cycles_2p", title = "Light Racers", subtitle = "Trap your rivals behind walls of light")

    @Test fun rules() {
        // Riding straight into the wall puts a racer out, and the other wins.
        val a = LightArena(2, 1); var t = 0f; var crash = -1
        while (a.winner == -2 && t < 20f) { a.step(Light.DT) { e, who -> if (e == LightEvent.CRASH) crash = who }; t += Light.DT; if (a.racers[1].y > 7 && a.racers[1].turns.isEmpty() && a.racers[1].dir == 2) a.turn(1, 1) }
        assertTrue(a.winner >= 0, "someone won"); assertEquals(1 - a.winner, crash)
        // A U-turn is allowed: two quick turns, and the rider heads back down beside its own trail.
        val u = LightArena(2, 1); repeat(30) { u.step(Light.DT) }; u.head(0, 2); assertEquals(2, u.racers[0].turns.size)
        repeat(40) { u.step(Light.DT) }; assertTrue(u.racers[0].alive); assertEquals(2, u.racers[0].dir)
        // Boosts: three a round, faster for a moment.
        val b = LightArena(2, 1); b.boost(0); assertEquals(Light.BOOSTS - 1, b.racers[0].boosts); assertEquals(Light.FAST, b.racers[0].speed); b.boost(0); assertEquals(Light.BOOSTS - 1, b.racers[0].boosts, "one boost at a time")
        // Head-on into the same cell: both are out, a draw.
        val h = LightArena(2, 1); h.racers[0].x = 10; h.racers[0].y = 20; h.racers[0].dir = 1; h.racers[1].x = 12; h.racers[1].y = 20; h.racers[1].dir = 3; h.racers[0].go = .99f; h.racers[1].go = .99f
        h.grid.fill(-1); h.step(Light.DT); assertEquals(-1, h.winner)
        var s = LightState(1, seats = 3); repeat(3) { s = Light.point(s, 0) }; assertEquals(0, s.winner); assertEquals(3, Light.stars(s))
        val n = Light.next(s); assertEquals(1, n.won); assertEquals(0, n.points.sum())
        val save = DuoSave(s, n.copy(two = true, people = 3), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(LightState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(LightState.serializer()), save)))
    }

    /** A plain person: looks a few cells ahead, turns towards the open side, a bit late now and then. */
    private fun person(a: LightArena, rng: Random, cell: IntArray) {
        val r = a.racers[0]; if (!r.alive) return; val here = r.y * Light.N + r.x; if (here == cell[0]) return; cell[0] = here
        val ahead = (1..3).count { a.free(r.x + Light.DX[r.dir] * it, r.y + Light.DY[r.dir] * it) }
        if (ahead >= 3 && rng.nextFloat() > .04f) return
        if (rng.nextFloat() < .12f) return
        val l = (r.dir + 3) % 4; val rr = (r.dir + 1) % 4
        val roomL = a.room(r.x + Light.DX[l], r.y + Light.DY[l], 60); val roomR = a.room(r.x + Light.DX[rr], r.y + Light.DY[rr], 60); val roomS = a.room(r.x + Light.DX[r.dir], r.y + Light.DY[r.dir], 60)
        if (roomS >= maxOf(roomL, roomR) && ahead >= 2) return
        a.turn(0, if (roomL > roomR) -1 else 1)
    }

    private fun match(level: Int, seats: Int, seed: Int): LightState {
        var s = LightState(level, seats = seats, people = 1, seed = seed); val rng = Random(seed)
        while (s.winner < 0 && s.round < 30) {
            val a = LightArena(seats, s.seed * 17 + s.round); val bots = (1 until seats).map { LightBot(it, LightBot.mix(level, 1, seats), seed * 7 + it + s.round * 13) }; val cell = intArrayOf(-1)
            while (a.winner == -2) { person(a, rng, cell); bots.forEach { it.drive(a, Light.DT) }; a.step(Light.DT) }
            s = if (a.winner >= 0) Light.point(s, a.winner) else Light.draw(s)
        }
        return s
    }

    @Test fun levelsAreFair() {
        for (seats in listOf(2, 4)) for (level in listOf(1, 5, 12)) {
            val n = 30; var wins = 0; var rounds = 0
            for (seed in 1..n) { val s = match(level, seats, seed); if (s.winner == 0) wins++; rounds += s.round }
            println("@ $seats riders, level $level: a plain person wins $wins of $n, ${rounds.toFloat() / n} rounds a match")
            if (level == 1) assertTrue(wins > n * (if (seats == 2) 60 else 35) / 100, "level 1 too hard")
            if (level == 12) assertTrue(wins < n * 90 / 100, "level 12 too easy")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(solo: LightState, duo: LightState = LightState(1, true, true, seats = 2, people = 2, seed = 5), two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(LightState.serializer()), DuoSave(solo, duo, two))
        SportScreen("light", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .5f); v.wait(900); v.shot("count"); v.wait(1400)
            v.drag(.5f, .5f, .8f, .5f, 120); v.wait(900); v.shot("mid"); v.drag(.5f, .5f, .5f, .3f, 120); v.wait(400); v.tap(.5f, .95f); v.wait(500); v.shot("boost"); v.wait(2500); v.shot("later")
        }
        SportScreen("light", g, true, level = 7, save = json(LightState(7, seats = 4, people = 1, seed = 3))).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2200); v.drag(.5f, .5f, .2f, .5f, 120); v.wait(1500); v.shot("night") }
        SportScreen("light", g, false, save = json(LightState(1, seats = 2, people = 1, seed = 2), LightState(1, true, true, seats = 4, people = 4, seed = 9), true)).use { v ->
            v.wait(400); v.shot("four0"); v.tap(.5f, .5f); v.wait(2200); v.tap(.1f, .95f); v.tap(.9f, .21f); v.wait(700); v.tap(.6f, .95f); v.tap(.4f, .21f); v.wait(900); v.shot("four") }
        SportScreen("light", g, true, save = json(LightState(1, seats = 2, people = 1, seed = 2), LightState(1, true, true, seats = 2, people = 2, seed = 4), true)).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2400); v.tap(.1f, .95f); v.wait(600); v.tap(.1f, .21f); v.wait(1000); v.shot("two") }
        SportScreen("light", g, false, 1280, 800, 1f, level = 4).use { v -> v.wait(400); v.tap(.7f, .5f); v.wait(2400); v.drag(.7f, .5f, .7f, .3f, 120); v.wait(1200); v.shot("desk") }
        SportScreen("light", g, true, 2340, 1080, 2.75f, level = 8).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2600); v.shot("side") }
        SportScreen("light", g, false, 720, 1280, 2.1f, endless = true).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2600); v.shot("small") }
        for (i in 0..3) SportScreen("light", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
