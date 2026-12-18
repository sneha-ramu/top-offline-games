package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BumperTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "bumper_cars_4p", title = "Bumper Cars", subtitle = "Bump your friends off the floating rink")

    @Test fun rules() {
        // A car driven into the rail bounces back and stays on the rink, however long it keeps pushing.
        val r = BumperRink(2, 1); r.cars[1].x = Bumper.RINK - 1f; r.cars[1].y = 0f; r.cars[1].vx = 3f; r.cars[0].x = -2f; r.cars[0].y = 0f
        var t = 0f; while (t < 4f) { r.cars[1].sx = 1f; r.cars[1].sy = 0f; r.step(Bumper.DT); t += Bumper.DT }
        assertTrue(!r.cars[1].out && hypot(r.cars[1].x, r.cars[1].y) < Bumper.RINK, "a car drove off by itself")
        // A car knocked hard just by the rail goes over it into the water; the last one left wins.
        val k0 = BumperRink(2, 1); k0.cars[1].x = Bumper.RINK - 1.7f; k0.cars[1].y = 0f; k0.cars[0].x = Bumper.RINK - 3.4f; k0.cars[0].y = 0f; k0.cars[0].vx = Bumper.TOP; var fell = -1
        t = 0f; while (t < 2f && k0.winner == -2) { k0.cars[0].sx = 1f; k0.step(Bumper.DT) { e, who, _ -> if (e == BumperEvent.FALL) fell = who }; t += Bumper.DT }
        assertEquals(1, fell); assertEquals(0, k0.winner)
        // A soft nudge by the rail is not enough.
        val k1 = BumperRink(2, 1); k1.cars[1].x = Bumper.RINK - 1.7f; k1.cars[1].y = 0f; k1.cars[0].x = Bumper.RINK - 3.2f; k1.cars[0].y = 0f; k1.cars[0].vx = 1.2f
        t = 0f; while (t < 2f) { k1.cars[0].sx = .3f; k1.step(Bumper.DT); t += Bumper.DT }; assertTrue(k1.winner == -2, "a soft nudge pushed a car off")
        // Steering: a resting thumb does nothing, the car gathers speed smoothly to a gentle top speed, grips, and brakes when let go.
        assertEquals(0f to 0f, Bumper.stick(.15f, .05f)); assertTrue(Bumper.stick(1f, 0f).first > .99f); assertTrue(Bumper.stick(.5f, 0f).first in .2f..0.5f)
        val d = BumperRink(2, 1); val car = d.cars[0]; car.x = 0f; car.y = 3.2f; d.cars[1].x = -3.5f; d.cars[1].y = 0f; var most = 0f; var at90 = -1f
        t = 0f; while (t < 1.6f) { car.sx = 0f; car.sy = -1f; d.step(Bumper.DT); t += Bumper.DT; most = maxOf(most, car.speed); if (at90 < 0f && car.speed > Bumper.TOP * .9f) at90 = t; if (car.y < -3f) break }
        println("@ top speed $most, 90% after $at90 s"); assertTrue(most <= Bumper.TOP + .01f && at90 in .2f..1.2f)
        val e0 = BumperRink(2, 1); val c0 = e0.cars[0]; c0.x = 0f; c0.y = 0f; e0.cars[1].x = 0f; e0.cars[1].y = -4.2f; c0.vx = 3f; c0.vy = 0f
        repeat(96) { c0.sx = 0f; c0.sy = 0f; e0.step(Bumper.DT) }; println("@ speed after .8 s of braking ${c0.speed}, slid ${c0.x}"); assertTrue(c0.speed < .4f && c0.x < 1.6f)
        // Sideways slide is gripped away: driving up while sliding right soon goes mostly up.
        val g0 = BumperRink(2, 1); val c1 = g0.cars[0]; c1.x = 0f; c1.y = 2f; g0.cars[1].x = 0f; g0.cars[1].y = -4.2f; c1.vx = 3f
        repeat(72) { c1.sx = 0f; c1.sy = -1f; g0.step(Bumper.DT) }; assertTrue(kotlin.math.abs(c1.vx) < .8f, "still sliding sideways ${c1.vx}")
        // A head-on bump pushes the lighter car back; a heavy car hardly moves.
        fun hit(heavy: Boolean): Float { val k = BumperRink(2, 1); k.cars[0].x = -1.5f; k.cars[0].y = 0f; k.cars[1].x = 0f; k.cars[1].y = 0f; k.cars[0].vx = 4f; if (heavy) k.cars[1].heavy = 9f
            repeat(60) { k.step(Bumper.DT) }; return k.cars[1].x }
        val light = hit(false); val heavy = hit(true); println("@ bumped light ${light}, heavy $heavy"); assertTrue(light > heavy * 1.4f)
        // The rink shrinks late in a round, so even cars that never bump end up in the water.
        val idle = BumperRink(4, 3); var tt = 0f; while (tt < 200f && idle.winner == -2) { for (c in idle.cars) { c.sx = c.x * .3f; c.sy = c.y * .3f }; idle.step(Bumper.DT); tt += Bumper.DT }
        assertTrue(idle.winner != -2, "a round never ended")
        var s = BumperState(1, cars = 3); repeat(3) { s = Bumper.point(s, 0) }; assertEquals(0, s.winner); assertEquals(3, Bumper.stars(s))
        val n = Bumper.next(s); assertEquals(1, n.won); assertEquals(0, n.points.sum())
        val save = DuoSave(s, n.copy(two = true, people = 3), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(BumperState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(BumperState.serializer()), save)))
    }

    /** A plain person: drives at the nearest car, turns back from the rim, sometimes late. */
    private fun person(r: BumperRink, rng: Random, care: Float) {
        val a = r.cars[0]; if (a.out) return
        val near = r.cars.filter { it.seat != 0 && !it.out }.minByOrNull { hypot(it.x - a.x, it.y - a.y) } ?: return
        val myR = hypot(a.x, a.y)
        if (myR > r.rim * care) { a.sx = -a.x / myR; a.sy = -a.y / myR; return }
        val ang = atan2(near.y - a.y, near.x - a.x) + (rng.nextFloat() - .5f) * .8f; a.sx = cos(ang); a.sy = sin(ang)
    }

    private fun match(level: Int, cars: Int, seed: Int): BumperState {
        var s = BumperState(level, cars = cars, seed = seed); val rng = Random(seed)
        while (s.winner < 0 && s.round < 30) {
            val r = BumperRink(cars, s.seed * 31 + s.round); val bots = (1 until cars).map { BumperBot(it, BumperBot.mix(level, 1), seed * 7 + it + s.round * 13) }
            var t = 0f; var care = .72f + rng.nextFloat() * .14f
            while (r.winner == -2 && t < 240f) { if ((t * 2).toInt() % 7 == 0) care = .72f + rng.nextFloat() * .14f; person(r, rng, care); bots.forEach { it.drive(r, Bumper.DT) }; r.step(Bumper.DT); t += Bumper.DT }
            assertTrue(r.winner != -2, "round never ended")
            s = if (r.winner >= 0) Bumper.point(s, r.winner) else Bumper.draw(s)
        }
        return s
    }

    @Test fun levelsAreFair() {
        for (cars in listOf(2, 4)) for (level in listOf(1, 5, 12)) {
            val n = 60; var wins = 0; var rounds = 0
            for (seed in 1..n) { val s = match(level, cars, seed); assertTrue(s.winner >= 0, "match never ended"); rounds += s.round; if (s.winner == 0) wins++ }
            println("@ $cars cars, level $level: a plain driver wins $wins of $n, ${rounds / n.toFloat()} rounds a match")
            if (level == 1) assertTrue(wins > n * (if (cars == 2) 70 else 45) / 100, "level 1 too hard")
            if (level == 12) assertTrue(wins in 1 until n * (if (cars == 2) 85 else 60) / 100, "level 12 not right")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(solo: BumperState, duo: BumperState = BumperState(1, true, true), two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(BumperState.serializer()), DuoSave(solo, duo, two))
        SportScreen("bumper", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .5f); v.wait(900); v.shot("count"); v.wait(1200)
            v.drag(.2f, .75f, .32f, .62f, 900) { v.shot("steer") }; v.wait(1500); v.shot("mid"); v.wait(6000); v.shot("later"); v.wait(9000); v.shot("later2")
        }
        SportScreen("bumper", g, true, level = 6).use { v -> v.tap(.5f, .5f); v.wait(2600); v.drag(.2f, .75f, .35f, .6f, 1200); v.wait(400); v.shot("night") }
        SportScreen("bumper", g, false, save = json(BumperState(1, cars = 4, people = 1), BumperState(1, true, true, cars = 4, people = 4, points = listOf(1, 0, 2, 0), round = 3), true)).use { v -> v.wait(400); v.shot("four0"); v.tap(.5f, .5f); v.wait(2600); v.shot("four") }
        SportScreen("bumper", g, false, save = json(BumperState(1, cars = 4, people = 1), BumperState(1, true, true, cars = 2, people = 2), true)).use { v -> v.tap(.5f, .5f); v.wait(3000); v.shot("two") }
        SportScreen("bumper", g, false, save = json(BumperState(1, cars = 4, people = 1), BumperState(1, true, true, cars = 3, people = 3), true)).use { v -> v.tap(.5f, .5f); v.wait(2200); v.drag(.25f, .8f, .3f, .7f, 600) { v.shot("three") }; v.wait(800) }
        SportScreen("bumper", g, false, 1280, 800, 1f, level = 4).use { it.wait(500); it.tap(.6f, .5f); it.wait(3500); it.shot("desk") }
        SportScreen("bumper", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(500); it.tap(.6f, .5f); it.wait(3500); it.shot("side") }
        SportScreen("bumper", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("bumper", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1800); v.shot("guide$i") }
    }
}
