package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class BusJamTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "bus_jam_escape", title = "Bus Jam", subtitle = "Drive them out in the right order")

    /** Plays with the hint every time, as a careful player would. */
    private fun solve(s0: BusJamState, limit: Int = 400): BusJamState {
        var s = s0; var n = 0
        while (!BusJamRules.done(s) && n++ < limit) { val id = BusJamRules.hint(s) ?: break; val out = ArrayList<BusJamHappening>(); s = BusJamRules.tap(s, id, out); if (s.endless && out.any { it.event == BusJamEvent.ROUND }) break }
        return s
    }
    private fun careless(s0: BusJamState, seed: Int): BusJamState {
        var s = s0; val rng = Random(seed); var n = 0
        while (!BusJamRules.done(s) && n++ < 2000) { val id = rng.nextInt(s.cars.size); s = BusJamRules.tap(s, id, ArrayList())
            if (!BusJamRules.done(s)) { val c = GameSaveJson.encodeToString(BusJamState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(BusJamState.serializer(), c)); assertTrue(s.isUsable) } }
        return s
    }
    private fun show(s: BusJamState) { for (y in 0 until s.h) println((0 until s.w).joinToString(" ") { x -> s.cars.firstOrNull { s.place[it.id] == 0 && it.covers(x, y) }?.let { c -> "${"^>v<"[c.dir]}${c.colour}" } ?: " ." }) }

    @Test fun levelsAreFullAndSolvable() {
        val out = ArrayList<String>()
        for (level in (1..14) + listOf(18, 24, 30, 45)) { val s = BusJamRules.new(level, false, 0); val sp = BusJamRules.spec(level)
            assertTrue(s.isUsable, "level $level"); assertTrue(s.cars.size >= sp.cars - 2, "level $level has only ${s.cars.size} of ${sp.cars} vehicles")
            val end = solve(s); if (end.served < end.queue.size) show(s); assertEquals(end.queue.size, end.served, "level $level not solved"); out += "$level:${s.cars.size}v/${s.w}x${s.h}" }
        println(out.joinToString(" ")); show(BusJamRules.new(8, false, 0))
    }

    @Test fun carelessPlayAlwaysEnds() { var wins = 0
        for (level in listOf(1, 3, 6, 10, 20)) for (seed in 1..4) { val s = careless(BusJamRules.new(level, false, 0), seed); assertTrue(BusJamRules.done(s), "level $level seed $seed did not end"); if (s.served == s.queue.size) wins++ }
        println("careless wins: $wins of 20") }

    @Test fun firstLevelsForgiveRandomPlay() { var wins = 0; for (seed in 1..20) if (careless(BusJamRules.new(1, false, 0), seed).let { it.served == it.queue.size }) wins++; println("level 1 random wins $wins of 20"); assertTrue(wins >= 8, "level 1 too hard: $wins of 20") }

    @Test fun blockedVehiclesStay() {
        val cars = listOf(BusJamCar(0, 1, 0, 0, 2, 1), BusJamCar(1, 2, 3, 1, 2, 0))
        // Car 0 faces right along row 0; car 1 stands across column 3 rows 0..1 facing up.
        val s = BusJamState(1, false, 1, 1, 5, 4, cars, listOf(0, 0), listOf(-1, -1), listOf(0, 0), List(5) { -1 }, List(4) { 1 } + List(4) { 2 }, 0)
        val out = ArrayList<BusJamHappening>(); val n = BusJamRules.tap(s, 0, out)
        assertSame(s, n); assertEquals(BusJamEvent.BUMP, out.single().event); assertEquals(1, out.single().count); assertEquals(1, out.single().at)
        val m = BusJamRules.tap(s, 1, ArrayList()); assertEquals(1, m.place[1]); assertEquals(0, m.served, "blue does not take the red queue")
        val k = BusJamRules.tap(m, 0, ArrayList()); assertEquals(2, k.place[0], "red filled and left"); assertEquals(8, k.served); assertEquals(2, k.place[1])
    }

    @Test fun fullBaysLose() {
        val cars = (0 until 5).map { BusJamCar(it, it + 1, it, 0, 2, 2) } + BusJamCar(5, 6, 5, 2, 2, 0)
        var s = BusJamState(1, false, 1, 1, 6, 6, cars, List(6) { 0 }, List(6) { -1 }, List(6) { 0 }, List(5) { -1 }, List(4) { 6 } + (1..5).flatMap { c -> List(4) { c } }, 0)
        for (i in 0 until 5) s = BusJamRules.tap(s, i, ArrayList())
        assertTrue(BusJamRules.stuck(s)); assertFalse(s.isUsable)
    }

    @Test fun endlessGoesOn() {
        var s = BusJamRules.new(1, true, 5)
        repeat(3) { val end = solve(s); assertEquals(end.queue.size, end.served, "round ${s.round}"); s = BusJamRules.nextRound(end) }
        assertEquals(4, s.round); assertTrue(s.points > 0)
        val c = careless(BusJamRules.new(1, true, 9), 3); assertTrue(BusJamRules.done(c))
    }

    @Test fun playOnScreen() {
        val g = game
        fun save(s: BusJamState) = GameSaveJson.encodeToString(BusJamState.serializer(), s)
        var mid = BusJamRules.new(6, false, 0); repeat(3) { mid = BusJamRules.tap(mid, BusJamRules.hint(mid)!!, ArrayList()) }
        GameScreen("bus", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.35f, .62f); s.wait(250); s.shot("go"); s.tap(.6f, .7f); s.wait(700); s.shot("board"); s.wait(1500); s.shot("later") }
        GameScreen("bus6", g, false, level = 6, save = save(mid)).use { s -> s.wait(300); s.shot("mid"); s.tap(.38f, .8f); s.wait(450); s.shot("tap"); s.tap(.38f, .96f); s.wait(600); s.shot("hint") }
        GameScreen("bus12", g, true, level = 12).use { s -> s.wait(400); s.shot("night"); s.tap(.5f, .66f); s.wait(500); s.shot("tap") }
        GameScreen("bus", g, true, endless = true).use { s -> s.wait(400); s.shot("endless") }
        GameScreen("bus", g, false, 1280, 800, 1f, level = 9).use { s -> s.wait(400); s.shot("desk") }
        GameScreen("bus", g, true, 2340, 1080, 2.75f, level = 5).use { s -> s.wait(400); s.shot("side") }
        GameScreen("bus", g, false, 720, 1280, 2.1f, level = 3).use { s -> s.wait(400); s.shot("small") }
        // One vehicle left: it drives out, fills and leaves, and the car park is clear.
        val one = BusJamState(4, false, 1, 1, 3, 3, listOf(BusJamCar(0, 2, 1, 2, 3, 0)), listOf(0), listOf(-1), listOf(0), List(5) { -1 }, List(6) { 2 }, 0)
        GameScreen("buswin", g, false, level = 4, save = save(one)).use { s -> s.wait(300); s.tap(.5f, .66f); s.wait(600); s.shot("drive"); s.wait(900); s.shot("board"); s.wait(1200); s.shot("leave"); s.wait(2600); s.shot("result") }
        // Four bays taken by the wrong colours: the last free bay fills and nobody can get on.
        val bayCars = (0 until 4).map { BusJamCar(it + 2, listOf(2, 4, 5, 6)[it], 0, 0, 2, 0) }
        val cars = listOf(BusJamCar(0, 3, 1, 2, 3, 0), BusJamCar(1, 1, 0, 0, 2, 2)) + bayCars
        val lose = BusJamState(4, false, 1, 1, 3, 3, cars, listOf(0, 0, 1, 1, 1, 1), listOf(-1, -1, 0, 1, 2, 3), List(6) { 0 }, listOf(2, 3, 4, 5, -1), List(4) { 1 } + List(6) { 3 } + listOf(2, 4, 5, 6).flatMap { c -> List(4) { c } }, 0)
        GameScreen("buslose", g, true, level = 4, save = save(lose)).use { s -> s.wait(300); s.shot("before"); s.tap(.5f, .66f); s.wait(1400); s.shot("lost"); s.wait(2600); s.shot("result") }
        GameScreen("bus", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
