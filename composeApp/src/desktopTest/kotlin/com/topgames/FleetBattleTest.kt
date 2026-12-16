package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class FleetBattleTest {
    @Test fun fleetsAndShots() {
        val rng = Random(3)
        repeat(500) {
            val f = FleetBattle.randomFleet(rng); assertTrue(FleetBattle.valid(f))
            val used = f.flatMapIndexed { i, c -> FleetBattle.cells(i, c) }; assertEquals(17, used.size); assertEquals(17, used.toSet().size)
            // Never touching, not even at a corner.
            f.forEachIndexed { i, c -> val mine = FleetBattle.cells(i, c).toSet(); for (x in mine) for (n in FleetBattle.neighbours8(x)) assertTrue(n in mine || n !in used) }
            // Firing everywhere sinks everything, with exactly 17 hits and five sinkings.
            val sea = FleetBattleSea(f); var hits = 0; var sunk = 0
            for (c in (0 until 100).shuffled(rng)) { when (sea.fire(c)) { 2 -> hits++; 3 -> { hits++; sunk++ } } }
            assertEquals(17, hits); assertEquals(5, sunk); assertTrue(sea.allSunk)
        }
        assertFalse(FleetBattle.valid(listOf(0, 2, 40, 60, 80))); assertFalse(FleetBattle.valid(listOf(16, 40, 60, 80, 120)))
    }

    /** Shots needed to sink a fleet, for a level, over the same fleets. */
    private fun shots(level: Int, games: Int, seed: Int): Double {
        var total = 0
        for (g in 0 until games) { val sea = FleetBattleSea(FleetBattle.randomFleet(Random(seed * 1000 + g))); var n = 0; while (!sea.allSunk) { val c = FleetBattle.think(sea, level, g * 997 + n); assertEquals(0, sea.marks[c]); sea.fire(c); n++ }; total += n }
        return total.toDouble() / games
    }
    /** A duel: each fires at the other's fleet in turn, starting in turn; returns games won by [high]. */
    private fun duel(high: Int, low: Int, games: Int): Int {
        var won = 0
        for (g in 0 until games) { val seas = listOf(FleetBattleSea(FleetBattle.randomFleet(Random(g * 2 + 1))), FleetBattleSea(FleetBattle.randomFleet(Random(g * 2 + 2)))); var turn = g % 2; var n = 0
            while (true) { val target = seas[1 - turn]; target.fire(FleetBattle.think(target, if (turn == 0) high else low, g * 7919 + n)); n++; if (target.allSunk) { if (turn == 0) won++; break }; turn = 1 - turn } }
        return won
    }
    @Test fun levelsRiseGently() {
        for (level in listOf(1, 5, 9, 15, 25, 32)) println("level $level needs ${shots(level, 200, 4)} shots on average")
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) { val n = 400; val w = duel(high, low, n); println("level $high wins $w of $n against level $low"); assertTrue(w > n / 2, "level $high against $low") }
    }
    @Test fun huntsAfterAHit() {
        // From level 5 up, after a lone hit the next shot is beside it.
        repeat(100) { g -> val sea = FleetBattleSea(FleetBattle.randomFleet(Random(g))); val c = sea.shipAt.indices.first { sea.shipAt[it] == 0 }; sea.fire(c)
            val next = FleetBattle.think(sea, 12, g); assertTrue(next in FleetBattle.neighbours4(c), "after a hit at $c it fired at $next") }
    }
    @Test fun undoAndSave() {
        var s = FleetBattle.new(1, 5).copy(placing = -1); repeat(9) { s = FleetBattle.fire(s, FleetBattle.think(s, 3)) }
        val u = FleetBattle.undo(s); assertEquals(0, FleetBattle.battle(u).turn); assertTrue(u.shots.size < s.shots.size)
        assertEquals(s, GameSaveJson.decodeFromString(FleetBattleState.serializer(), GameSaveJson.encodeToString(FleetBattleState.serializer(), s)))
    }
}

/** Opens Fleet Battle on pretend screens and takes pictures (SHOTS=dir). */
class FleetBattleScreenTest {
    private val g = GameCatalog500.byId("naval_grid")!!
    private fun json(s: FleetBattleState) = GameSaveJson.encodeToString(FleetBattleState.serializer(), s)
    /** A square of the big sea on screen. */
    private fun GameScreen.square(c: Int): Offset {
        val r = duelBoard("Fleet Battle sea"); val w = r.width; val h = r.height; val wide = w > h * 1.1f
        val bigLeft: Float; val bigTop: Float; val side: Float
        if (wide) { side = minOf(h, w / 1.45f); bigLeft = (w - side * 1.45f) / 2; bigTop = (h - side) / 2 } else { side = minOf(w, h / 1.32f); bigLeft = (w - side) / 2; bigTop = (h - side * 1.32f) / 2 + side * .32f }
        val pad = side * .07f; val cell = (side - pad - side * .02f) / 10f
        return Offset(r.left + bigLeft + pad + (c % 10 + .5f) * cell, r.top + bigTop + pad + (c / 10 + .5f) * cell)
    }
    private val middle by lazy { var s = FleetBattle.new(5, 11).copy(placing = -1); repeat(36) { val b = FleetBattle.battle(s); if (b.winner < 0) s = FleetBattle.fire(s, FleetBattle.think(s, if (b.turn == 0) 9 else 7)) }; if (FleetBattle.battle(s).turn != 0) s = FleetBattle.fire(s, FleetBattle.think(s, 7)); s }

    @Test fun placing() = GameScreen("fleet", g, level = 1).use { s -> s.wait(1500); s.shot("place")
        val st = GameSaveJson.decodeFromString(FleetBattleState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("naval_grid"))!!)
        val first = FleetBattle.cells(4, st.fleets[0][4]).first(); s.duelTap(s.square(first)); s.wait(300); s.shot("turned")
        val after = GameSaveJson.decodeFromString(FleetBattleState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("naval_grid"))!!); println("destroyer ${st.fleets[0][4]} -> ${after.fleets[0][4]}")
        s.duelTapText("Battle!"); s.wait(600); s.shot("battle")
        val c = (0 until 100).first { it !in FleetBattle.cells(0, after.fleets[1][0]) }; s.duelTap(s.square(c)); s.wait(250); s.shot("aim"); s.wait(700); s.shot("splash"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply")
        val end = GameSaveJson.decodeFromString(FleetBattleState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("naval_grid"))!!); assertTrue(end.placing < 0); assertTrue(c in end.shots)
    }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("fleet", g, dark, level = 5, save = json(middle)).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle); GameScreen("fleet", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("fleet", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("fleet", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("fleet", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun winTheLevel() {
        // One ship square left to find on the computer's sea, and it is my turn.
        var st = FleetBattle.new(1, 21).copy(placing = -1, first = 0); val enemy = st.fleets[1].flatMapIndexed { i, c -> FleetBattle.cells(i, c) }
        val mine = st.fleets[0].flatMapIndexed { i, c -> FleetBattle.cells(i, c) }.toSet(); val water = (0 until 100).filter { it !in mine }.iterator()
        for (c in enemy.dropLast(1)) { st = FleetBattle.fire(st, c); st = FleetBattle.fire(st, water.next()) }
        GameScreen("fleet", g, level = 1, save = json(st)).use { s -> s.wait(600); s.duelTap(s.square(enemy.last())); s.wait(1400); s.shot("sunk"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    }
    @Test fun twoPlayers() = GameScreen("fleet", g).use { s -> s.tap(.62f, .948f); s.wait(1800); s.shot("friends1"); s.duelTapText("Done"); s.wait(500); s.shot("pass"); s.duelTapText("Ready"); s.wait(500); s.shot("friends2") }
}
