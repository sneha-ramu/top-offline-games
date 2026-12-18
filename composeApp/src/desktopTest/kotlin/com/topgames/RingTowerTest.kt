package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class RingTowerTest {
    private val game get() = GameCatalog500.byId("slide_15")!!.copy(id = "tower_of_hanoi", title = "Ring Tower", subtitle = "Move the rings across, small on big")

    /** Counts the fewest moves by trying every position, to check the quick count. */
    private fun search(start: List<Int>, goal: Int): Int {
        val seen = HashMap<List<Int>, Int>(); val q = ArrayDeque<List<Int>>(); seen[start] = 0; q += start
        while (q.isNotEmpty()) { val c = q.removeFirst(); if (c.all { it == goal }) return seen[c]!!
            for (a in 0..2) for (b in 0..2) { val s = RingTowerState(1, false, c.size, goal, c, 0); if (RingTower.canMove(s, a, b)) { val d = RingTower.move(s, a, b).cells; if (d !in seen) { seen[d] = seen[c]!! + 1; q += d } } } }
        error("none")
    }

    @Test fun fewestMovesAreRightAndHintsFollowThem() {
        val rng = Random(4)
        repeat(60) { val n = 3 + rng.nextInt(4); val c = List(n) { rng.nextInt(3) }; val g = rng.nextInt(3); assertEquals(search(c, g), RingTower.fewest(c, g), "$c to $g") }
        for (n in 3..10) assertEquals((1 shl n) - 1, RingTower.fewest(List(n) { 0 }, 2))
        for (level in listOf(1, 2, 3, 4, 6, 7, 8, 10, 13, 18, 22, 25, 31, 40, 46, 52, 99)) {
            var s = RingTower.new(level, levelSeed(level, 113)); assertFalse(RingTower.won(s)); var k = 0
            while (!RingTower.won(s)) { val h = assertNotNull(RingTower.hint(s)); assertTrue(h.words.length <= 80, h.words); assertTrue(RingTower.canMove(s, h.at.first(), h.put)); s = RingTower.move(s, h.at.first(), h.put); assertTrue(k++ < 1100) }
            assertEquals(s.best, s.moves, "level $level"); println("    L$level ${s.n} rings, goal ${RingTower.PostNames[s.goal]}, fewest ${s.best}")
        }
        repeat(10) { val s = RingTower.endless(300 + it, 0, it * 2, 0); assertTrue(s.n in 4..8); assertFalse(RingTower.won(s)) }
    }

    @Test fun aWanderingPlayerCanAlwaysFinish() {
        val rng = Random(8)
        repeat(30) { var s = RingTower.new(5 + it, levelSeed(5 + it, 113)); repeat(40) { val a = rng.nextInt(3); val b = rng.nextInt(3); s = RingTower.move(s, a, b) }
            // Whatever happened, the tower can still be finished from here, and the hint knows how.
            var k = 0; while (!RingTower.won(s)) { val h = RingTower.hint(s)!!; s = RingTower.move(s, h.at.first(), h.put); assertTrue(k++ < 2100) } }
    }

    @Test fun rulesUndoAndSaves() {
        val a = RingTower.new(1, 5); assertEquals(listOf(0, 0, 0), a.cells); assertEquals(7, a.best)
        assertFalse(RingTower.canMove(a, 1, 2)); assertTrue(RingTower.canMove(a, 0, 2))
        val b = RingTower.move(a, 0, 2); assertEquals(listOf(2, 0, 0), b.cells); assertEquals(1, b.moves)
        assertFalse(RingTower.canMove(b, 0, 2), "a bigger ring never goes on a smaller one"); assertEquals(b, RingTower.move(b, 0, 2))
        assertEquals(a.cells, RingTower.undo(b).cells); assertEquals(0, RingTower.undo(b).moves); assertEquals(b.cells, RingTower.redo(RingTower.undo(b)).cells)
        assertEquals(a.cells, RingTower.restart(b).cells)
        assertEquals(b, GameSaveJson.decodeFromString(RingTowerState.serializer(), GameSaveJson.encodeToString(RingTowerState.serializer(), b)))
        assertEquals(3, RingTower.stars(a.copy(moves = 7))); assertEquals(2, RingTower.stars(a.copy(moves = 10))); assertEquals(1, RingTower.stars(a.copy(moves = 20)))
    }

    private fun json(s: RingTowerState) = GameSaveJson.encodeToString(RingTowerState.serializer(), s)
    private fun StepScreen.post(p: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Ring posts", w, h); return (b.left + b.width * (.18f + p * .32f)) to (b.top + b.height * .6f) }
    private fun nearly(s0: RingTowerState, left: Int): RingTowerState { var s = s0; while (RingTower.fewest(s.cells, s.goal) > left) { val (a, b) = RingTower.nextMove(s.cells, s.goal)!!; s = RingTower.move(s, a, b) }; return s.copy(log = GridLog()) }

    @Test fun ringsOnScreen() {
        val g = game
        for (dark in listOf(false, true)) { val level = if (dark) 16 else 3; val st = RingTower.new(level, levelSeed(level, 113)); StepScreen("ring", g, dark, level = level).use { s ->
            s.wait(900); s.shot("banner"); s.wait(4000); s.shot("start")
            val (a, b) = RingTower.nextMove(st.cells, st.goal)!!; val pa = s.post(a); val pb = s.post(b)
            s.tap(pa.first, pa.second); s.wait(300); s.shot("lifted"); s.tap(pb.first, pb.second); s.wait(200); s.shot("moving"); s.wait(900); s.shot("moved")
            s.key(Key.H); s.wait(1000); s.shot("hint"); s.tap(.75f, .965f); s.wait(1200); s.shot("followed") } }
        for ((level, dark) in listOf(1 to false, 7 to false, 28 to true, 46 to false)) StepScreen("ring", g, dark, level = level).use { s -> s.wait(5000); s.shot("lv$level") }
        // A big ring refused on a small one, then the win.
        StepScreen("ring", g, false, level = 2, save = json(RingTower.move(RingTower.new(2, 9), 0, 1))).use { s -> s.wait(4800); val a = s.post(0); val b = s.post(1); s.tap(a.first, a.second); s.wait(300); s.tap(b.first, b.second); s.wait(120); s.shot("refused") }
        val near = nearly(RingTower.new(11, levelSeed(11, 113)), 1)
        for (dark in listOf(false, true)) StepScreen("ring", g, dark, level = 11, save = json(near)).use { s ->
            s.wait(4800); s.shot("near"); val (a, b) = RingTower.nextMove(near.cells, near.goal)!!; val pa = s.post(a); val pb = s.post(b)
            s.press(pa.first, pa.second); s.wait(80); s.move((pa.first + pb.first) / 2, pa.second - .1f); s.wait(80); s.shot("drag"); s.move(pb.first, pb.second - .05f); s.wait(60); s.release(pb.first, pb.second - .05f)
            s.wait(500); s.shot("land"); s.wait(700); s.shot("win"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(12, s.store.statsFor(g).currentLevel) } }
        StepScreen("ring", g, false, level = 1, endless = true, save = json(nearly(RingTower.endless(5, 6, 2, 30), 1))).use { s ->
            s.wait(4500); s.shot("endless"); s.key(Key.H); s.wait(800); s.tap(.75f, .965f); s.wait(5000); s.shot("next"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("ring", g, false, 1280, 800, 1f, level = 30).use { it.wait(4800); it.shot("desk") }
        StepScreen("ring", g, true, 2340, 1080, 2.75f, level = 33).use { s -> s.wait(4800); s.key(Key.H); s.wait(1000); s.shot("side") }
        StepScreen("ring", g, false, 720, 1280, 2.1f, level = 50).use { it.wait(4800); it.shot("small") }
        StepScreen("ring", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
