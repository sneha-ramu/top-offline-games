package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class MemoryGridTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "memory_matrix", title = "Memory Grid", subtitle = "Remember the glowing tiles")
    private fun json(s: GridState) = GameSaveJson.encodeToString(GridState.serializer(), s)

    @Test fun rulesHold() {
        for (n in 3..8) { val all = (0 until n * n).toList(); assertEquals(all.toSet(), all.map { MemoryGrid.turn(it, n) }.toSet()); assertEquals(all, all.map { var c = it; repeat(4) { c = MemoryGrid.turn(c, n) }; c }) }
        assertEquals(2, MemoryGrid.turn(0, 3)); assertEquals(8, MemoryGrid.turn(2, 3))
        for (t in 3..20) assertTrue(t <= MemoryGrid.side(t) * MemoryGrid.side(t) / 2 + 2, "room for $t tiles")
        // A perfect player clears a level; the grid grows on the way.
        var s = MemoryGrid.new(9); var turned = 0
        while (!MemoryGrid.levelDone(s)) { s = MemoryGrid.recall(s); if (s.turned) turned++; for (c in MemoryGrid.targets(s)) s = MemoryGrid.tap(s, c); s = if (MemoryGrid.levelDone(s)) s else MemoryGrid.next(s) }
        assertEquals(MemoryGrid.Rounds, MemoryGrid.cleanCount(s)); assertTrue(MemoryGrid.won(s)); assertEquals(3, MemoryGrid.stars(s)); assertTrue(s.tiles > MemoryGrid.startTiles(9)); assertTrue(turned > 0)
        // Wrong taps are allowed and marked; the third one ends the round; repeated taps do nothing.
        var w = MemoryGrid.recall(MemoryGrid.new(1)); val off = (0 until 9).filter { it !in MemoryGrid.targets(w) }
        w = MemoryGrid.tap(w, off[0]); assertEquals(listOf(off[0]), w.misses); assertSame(w, MemoryGrid.tap(w, off[0]))
        w = MemoryGrid.tap(MemoryGrid.tap(w, off[1]), off[2]); assertEquals(2, w.phase); assertFalse(MemoryGrid.lastClean(w))
        assertEquals(3, MemoryGrid.next(w).tiles, "never fewer than three")
        assertEquals(w, GameSaveJson.decodeFromString(GridState.serializer(), json(w)))
        // Endless keeps growing for a good player and settles for a shakier one.
        var e = MemoryGrid.endless(4); val r = Random(1)
        repeat(60) { e = MemoryGrid.recall(e); val t = MemoryGrid.targets(e); val slip = r.nextInt(100) < e.tiles * 6
            for (c in t) e = MemoryGrid.tap(e, c); if (slip) e = e.copy(results = e.results.dropLast(1) + 0); e = MemoryGrid.next(e) }
        println("    endless player settles near ${e.tiles} tiles, best ${e.bestTiles}")
        assertTrue(e.bestTiles in 6..20)
    }

    @Test fun gridOnScreen() {
        val g = game
        val s1 = MemoryGrid.new(1)
        StepScreen("grid", g, false, level = 1).use { s -> s.wait(900); s.shot("show"); s.wait(2400); s.shot("recall") }
        StepScreen("grid", g, true, level = 1, save = json(s1)).use { s -> s.wait(900); s.shot("show") }
        var mid = MemoryGrid.recall(MemoryGrid.new(6)); val t = MemoryGrid.targets(mid); mid = MemoryGrid.tap(MemoryGrid.tap(mid, t[0]), t[1])
        mid = MemoryGrid.tap(mid, (0 until 25).first { it !in t })
        StepScreen("grid", g, false, level = 6, save = json(mid)).use { s -> s.wait(900); s.shot("mid") }
        StepScreen("grid", g, true, level = 6, save = json(mid)).use { s -> s.wait(900); s.shot("mid") }
        var end = MemoryGrid.recall(MemoryGrid.new(6)); val t2 = MemoryGrid.targets(end); end = MemoryGrid.tap(end, t2[0]); for (c in (0 until 25).filter { it !in t2 }.take(3)) end = MemoryGrid.tap(end, c)
        StepScreen("grid", g, false, level = 6, save = json(end)).use { s -> s.wait(700); s.shot("missed") }
        // A turning round: the pattern shows, then the grid turns.
        var turn = MemoryGrid.new(14); while (!turn.turned) turn = MemoryGrid.deal(turn.copy(round = turn.round + 1))
        StepScreen("grid", g, false, level = 14, save = json(turn)).use { s -> s.wait(1500); s.shot("turnshow"); s.wait(MemoryGrid.showFor(turn.tiles) + 450); s.shot("turning"); s.wait(900); s.shot("turned") }
        // The last round of a level, finished clean.
        var last = MemoryGrid.new(2); while (last.results.size < MemoryGrid.Rounds - 1) { last = MemoryGrid.recall(last); for (c in MemoryGrid.targets(last)) last = MemoryGrid.tap(last, c); last = MemoryGrid.next(last) }
        last = MemoryGrid.recall(last); val lt = MemoryGrid.targets(last); for (c in lt.dropLast(1)) last = MemoryGrid.tap(last, c)
        StepScreen("grid", g, false, level = 2, save = json(last)).use { s -> s.wait(700); s.shot("lastround") }
        StepScreen("grid", g, false, level = 1, endless = true).use { s -> s.wait(1200); s.shot("endless") }
        StepScreen("grid", g, false, 1280, 800, 1f, level = 8).use { it.wait(1200); it.shot("desk") }
        StepScreen("grid", g, true, 2340, 1080, 2.75f, level = 8).use { it.wait(1200); it.shot("side") }
        StepScreen("grid", g, false, 720, 1280, 2.1f, level = 8).use { it.wait(1200); it.shot("small") }
        StepScreen("grid", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
