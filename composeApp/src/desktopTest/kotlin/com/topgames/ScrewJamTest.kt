package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class ScrewJamTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "screw_pin_jam", title = "Screw Jam", subtitle = "Unscrew every plate into the right box")

    private fun solve(s0: ScrewJamState): ScrewJamState {
        var s = s0; var n = 0
        while (!ScrewJamRules.done(s) && n++ < 300) { val id = ScrewJamRules.hint(s) ?: break; s = ScrewJamRules.tap(s, id, ArrayList()) }
        return s
    }
    private fun careless(s0: ScrewJamState, seed: Int): ScrewJamState {
        var s = s0; val rng = Random(seed); var n = 0
        while (!ScrewJamRules.done(s) && n++ < 3000) { s = ScrewJamRules.tap(s, rng.nextInt(s.screws.size), ArrayList())
            if (!ScrewJamRules.done(s)) { val c = GameSaveJson.encodeToString(ScrewJamState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(ScrewJamState.serializer(), c)); assertTrue(s.isUsable) } }
        return s
    }

    @Test fun levelsAreSolvable() {
        val out = ArrayList<String>()
        for (level in (1..15) + listOf(20, 28, 40, 60)) { val s = ScrewJamRules.new(level, false, 0); val sp = ScrewJamRules.spec(level)
            assertTrue(s.isUsable, "level $level"); assertEquals(sp.plates, s.plates.size); assertEquals(0, s.screws.size % 3)
            for (c in 1..6) assertEquals(0, s.screws.count { it.colour == c } % 3, "level $level colour $c")
            assertTrue(s.screws.any { ScrewJamRules.free(s, it.id) })
            val end = solve(s); assertTrue(ScrewJamRules.clear(end), "level $level not solved, spare ${end.spare.size}")
            out += "$level:${s.plates.size}p/${s.screws.size}s/L${s.plates.maxOf { it.layer }}" }
        println(out.joinToString(" "))
    }

    @Test fun carelessPlayAlwaysEnds() { var wins = 0
        for (level in listOf(1, 3, 6, 10, 20)) for (seed in 1..4) { val s = careless(ScrewJamRules.new(level, false, 0), seed); assertTrue(ScrewJamRules.done(s), "level $level seed $seed did not end"); if (ScrewJamRules.clear(s)) wins++ }
        println("careless wins: $wins of 20"); assertTrue(wins <= 15, "random tapping should not clear most boards") }

    @Test fun firstLevelForgivesRandomPlay() { var wins = 0; for (seed in 1..20) if (ScrewJamRules.clear(careless(ScrewJamRules.new(1, false, 0), seed))) wins++; println("level 1 random wins $wins of 20"); assertTrue(wins >= 8, "level 1 too hard: $wins") }

    @Test fun platesBlockAndFall() {
        val plates = listOf(ScrewJamPlate(0, 1, 0f, 0f, 4f, 1f, false, 0), ScrewJamPlate(1, 2, 3f, 0f, 1f, 3f, false, 1))
        val screws = listOf(ScrewJamScrew(0, 0, .5f, .5f, 1), ScrewJamScrew(1, 0, 3.5f, .5f, 1), ScrewJamScrew(2, 1, 3.5f, 2.5f, 1))
        var s = ScrewJamState(plates = plates, screws = screws, at = List(3) { 0 }, boxes = listOf(1), open = listOf(0, -1), fill = listOf(0, 0), next = 1)
        val out = ArrayList<ScrewJamHappening>(); val n = ScrewJamRules.tap(s, 1, out)
        assertSame(s, n); assertEquals(ScrewJamEvent.BLOCKED, out.single().event); assertEquals(1, out.single().plate)
        out.clear(); s = ScrewJamRules.tap(s, 2, out); assertTrue(out.any { it.event == ScrewJamEvent.FALL && it.plate == 1 }); assertTrue(s.gone(1))
        s = ScrewJamRules.tap(s, 1, ArrayList()); out.clear(); s = ScrewJamRules.tap(s, 0, out)
        assertTrue(out.any { it.event == ScrewJamEvent.CLOSE }); assertTrue(out.any { it.event == ScrewJamEvent.WON }); assertTrue(ScrewJamRules.clear(s))
    }

    @Test fun spareSlotsFeedNewBoxes() {
        val plates = listOf(ScrewJamPlate(0, 1, 0f, 0f, 8f, 1f, false, 0), ScrewJamPlate(1, 1, 0f, 2f, 8f, 1f, false, 0))
        val screws = (0 until 6).map { ScrewJamScrew(it, 0, .5f + it, .5f, if (it < 3) 2 else 1) } + (0 until 3).map { ScrewJamScrew(6 + it, 1, .5f + it, 2.5f, 3) }
        var s = ScrewJamState(plates = plates, screws = screws, at = List(9) { 0 }, boxes = listOf(1, 3, 2), open = listOf(0, 1), fill = listOf(0, 0), next = 2, cap = 5)
        s = ScrewJamRules.tap(s, 0, ArrayList()); assertEquals(listOf(0), s.spare, "blue waits: the red and green boxes are open")
        val out = ArrayList<ScrewJamHappening>()
        for (id in 3..5) s = ScrewJamRules.tap(s, id, out)
        assertTrue(out.any { it.event == ScrewJamEvent.CLOSE }); assertTrue(out.any { it.event == ScrewJamEvent.ARRIVE }); assertTrue(out.any { it.event == ScrewJamEvent.HOP && it.screw == 0 }); assertTrue(s.spare.isEmpty())
    }

    @Test fun fullSparesLose() {
        val plates = listOf(ScrewJamPlate(0, 1, 0f, 0f, 8f, 1f, false, 0), ScrewJamPlate(1, 1, 0f, 2f, 8f, 1f, false, 0))
        val screws = (0 until 6).map { ScrewJamScrew(it, 0, .5f + it, .5f, 2 + it / 3) } + (0 until 3).map { ScrewJamScrew(6 + it, 1, .5f + it, 2.5f, 1) }
        var s = ScrewJamState(plates = plates, screws = screws, at = List(9) { 0 }, boxes = listOf(1, 4, 2, 3), open = listOf(0, 1), fill = listOf(0, 0), next = 2, cap = 3)
        val out = ArrayList<ScrewJamHappening>(); for (id in 0..2) s = ScrewJamRules.tap(s, id, out)
        assertEquals(3, s.spare.size); assertFalse(out.any { it.event == ScrewJamEvent.LOST }, "a red screw can still go in")
        s = s.copy(at = s.at.mapIndexed { i, a -> if (i >= 6) 2 else a }); assertTrue(ScrewJamRules.stuck(s))
    }

    @Test fun endlessGoesOn() {
        var s = ScrewJamRules.new(1, true, 5)
        repeat(3) { val end = solve(s); assertTrue(ScrewJamRules.clear(end), "round ${s.round}"); s = ScrewJamRules.nextRound(end) }
        assertEquals(4, s.round); assertTrue(s.points > 0)
    }

    @Test fun playOnScreen() {
        val g = game
        fun save(s: ScrewJamState) = GameSaveJson.encodeToString(ScrewJamState.serializer(), s)
        var mid = ScrewJamRules.new(6, false, 0); repeat(7) { mid = ScrewJamRules.tap(mid, ScrewJamRules.hint(mid)!!, ArrayList()) }
        GameScreen("screw", g, false).use { s -> s.wait(500); s.shot("start") }
        GameScreen("screw6", g, false, level = 6, save = save(mid)).use { s -> s.wait(300); s.shot("mid"); s.tap(.38f, .94f); s.wait(500); s.shot("hint") }
        GameScreen("screw12", g, true, level = 12).use { s -> s.wait(400); s.shot("night") }
        GameScreen("screw", g, true, endless = true).use { s -> s.wait(400); s.shot("endless") }
        GameScreen("screw", g, false, 1280, 800, 1f, level = 9).use { s -> s.wait(400); s.shot("desk") }
        GameScreen("screw", g, true, 2340, 1080, 2.75f, level = 5).use { s -> s.wait(400); s.shot("side") }
        GameScreen("screw", g, false, 720, 1280, 2.1f, level = 3).use { s -> s.wait(400); s.shot("small") }
        GameScreen("screw", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
