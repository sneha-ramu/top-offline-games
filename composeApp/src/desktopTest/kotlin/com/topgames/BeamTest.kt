package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class BeamTest {
    private fun solveByMask(s0: BeamState): BeamState {
        val t = Beam.turnables(s0); val m = t.foldIndexed(0) { k, a, i -> a or (s0.cells[i] shl k) }; val goal = Beam.answers(s0).minBy { (it xor m).countOneBits() }
        var s = s0; for ((k, i) in t.withIndex()) if ((goal shr k and 1) != s.cells[i]) s = Beam.turn(s, i); return s
    }

    @Test fun everyTableCanBeLitAndComesQuickly() {
        repeat(3) { Beam.new(30, it + 1) }
        for (level in listOf(1, 2, 3, 5, 8, 10, 13, 16, 22, 28, 35, 45, 50, 51, 80)) {
            val runs = (0 until 8).map { k -> measureTimedValue { Beam.new(level, levelSeed(level, 89) + k * 13) } }
            for ((s, _) in runs) {
                assertFalse(Beam.solved(s), "level $level starts lit"); val all = Beam.answers(s); assertTrue(all.isNotEmpty())
                assertEquals(s.par, Beam.fewest(s, all)); val end = solveByMask(s); assertTrue(Beam.solved(end)); assertEquals(s.par, end.turns)
                assertTrue(Beam.turnables(s).size <= 13)
            }
            val v = runs.map { it.value }
            println("    L$level: ${v[0].w}x${v[0].h}, par ${v.minOf { it.par }}..${v.maxOf { it.par }}, crystals ${v.map { Beam.crystals(it).size }.average()}, pieces ${v.map { Beam.turnables(it).size }.average()}, answers ${v.map { Beam.answers(it).size }.average()}, colours ${v.flatMap { s -> Beam.crystals(s).map { Beam.colourName(Beam.colour(s.pieces[it])) } }.toSet()}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (g in 0..3) { val runs = (0 until 6).map { k -> measureTimedValue { Beam.new(1, 700 + k, true, g) } }; runs.forEach { assertTrue(Beam.answers(it.value).isNotEmpty()) }
            println("    grade ${Beam.Grades[g]}: par ${runs.map { it.value.par }}, worst ${runs.maxOf { it.duration.inWholeMilliseconds }} ms") }
        assertEquals(Beam.new(40, 7), Beam.new(40, 7))
    }

    @Test fun lightFollowsTheRules() {
        // Lamp shining right, mirror "\" turns it down, crystal below.
        val s = BeamState(1, 0, false, 3, 3, listOf(Beam.piece(Beam.LAMP, Beam.RED, 1), 0, Beam.piece(Beam.MIRROR, turnable = true), 0, 0, 0, 0, 0, Beam.piece(Beam.CRYSTAL, Beam.RED)), listOf(0, 0, 0, 0, 0, 0, 0, 0, 0), 1)
        assertFalse(Beam.solved(s)); val t = Beam.turn(s, 2); assertTrue(Beam.solved(t)); assertEquals(1, t.turns)
        assertSame(s, Beam.turn(s, 0)); assertEquals(s.cells, Beam.undo(t).cells); assertEquals(t.cells, Beam.redo(Beam.undo(t)).cells); assertEquals(s.start, Beam.restart(t).cells)
        // A prism splits white: red left, green on, blue right.
        val p = BeamState(1, 0, false, 3, 3, listOf(0, Beam.piece(Beam.LAMP, Beam.WHITE, 2), 0, 0, Beam.piece(Beam.PRISM), 0, 0, 0, 0), List(9) { 0 }, 1)
        val l = Beam.light(p); assertEquals(Beam.BLUE, l.through[3]); assertEquals(Beam.GREEN, l.through[7]); assertEquals(Beam.RED, l.through[5])
        // A splitter sends light both ways, and colours mix.
        val q = Beam.new(20, 3); assertEquals(q, GameSaveJson.decodeFromString(BeamState.serializer(), GameSaveJson.encodeToString(BeamState.serializer(), q)))
        assertEquals(3, Beam.stars(solveByMask(q)))
    }

    @Test fun hintsLightEveryTable() {
        val kinds = HashMap<String, Int>()
        for (level in (1..30) + listOf(40, 46, 55, 70)) {
            var s = Beam.new(level, levelSeed(level, 89)); var n = 0
            // Turn something wrong first so hints have to cope.
            s = Beam.turn(s, Beam.turnables(s).last())
            while (!Beam.solved(s) && n < 30) { val h = assertNotNull(Beam.hint(s), "level $level"); kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1; assertTrue(h.words.length < 100); s = Beam.follow(s, h); n++ }
            assertTrue(Beam.solved(s), "level $level")
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    private val game = GameCatalog500.byId("laser_mirror_prism") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "laser_mirror_prism", title = "Light Beam", subtitle = "Turn the mirrors and light every crystal")
    private fun json(s: BeamState) = GameSaveJson.encodeToString(BeamState.serializer(), s)
    private fun StepScreen.square(s: BeamState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Light Beam table", w, h); val px = b.width * w; val u = px / (s.w + 2 * .42f)
        return (b.left + (.42f * u + (i % s.w + .5f) * u) / w) to (b.top + (.42f * u + (i / s.w + .5f) * u) / h)
    }

    @Test fun beamOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 46 else 4; val st = Beam.new(level, levelSeed(level, 89)); StepScreen("beam", game, dark, level = level).use { s ->
            s.wait(2200); s.shot("start"); val h = Beam.hint(st)!!; val (x, y) = s.square(st, h.at.first()); s.tap(x, y); s.wait(90); s.shot("turning"); s.wait(900); s.shot("turned")
            s.key(Key.H); s.wait(900); s.shot("hint") } }
        val last = run { var a = Beam.new(9, levelSeed(9, 89)); while (true) { val h = Beam.hint(a)!!; val b = Beam.follow(a, h); if (Beam.solved(b)) break; a = b }; a }
        val i = Beam.hint(last)!!.at.first()
        for (dark in listOf(false, true)) StepScreen("beam", game, dark, level = 9, save = json(last)).use { s ->
            s.wait(2000); val (x, y) = s.square(last, i); s.tap(x, y); s.wait(500); s.shot("lit"); s.wait(900); s.shot("joy"); if (!dark) { s.wait(2400); s.shot("won"); assertEquals(10, s.store.statsFor(game).currentLevel) } }
        StepScreen("beam", game, false, level = 1, endless = true, save = json(last.copy(endless = true, done = 2))).use { s -> s.wait(1600); val (x, y) = s.square(last, i); s.tap(x, y); s.wait(4000); s.until(3000) { false }; s.wait(1800); s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("beam", game, false, 1280, 800, 1f, level = 30).use { it.wait(2200); it.shot("desk") }
        StepScreen("beam", game, true, 2340, 1080, 2.75f, level = 52).use { s -> s.wait(2200); s.key(Key.H); s.wait(900); s.shot("side") }
        StepScreen("beam", game, false, 720, 1280, 2.1f, level = 60).use { it.wait(2200); it.shot("small") }
        StepScreen("beam", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(if (p == 0) 2600 else 1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
