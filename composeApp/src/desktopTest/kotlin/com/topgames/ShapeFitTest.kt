package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class ShapeFitTest {
    private fun put(s0: ShapeFitState, way: List<Triple<Int, Int, Int>>): ShapeFitState { var s = s0; for ((p, k, at) in way) s = assertNotNull(ShapeFit.place(s, p, k, at)); return s }

    @Test fun everyShapeCanBeFilledAndComesQuickly() {
        for (level in listOf(1, 3, 8, 15, 30, 36, 50, 90, 140)) {
            val runs = (0 until 8).map { k -> measureTimedValue { ShapeFit.new(level, levelSeed(level, 83) + k * 29) } }
            for ((s, _) in runs) {
                assertEquals(s.board.sum(), s.pieces.sumOf { it.size }); assertFalse(ShapeFit.solved(s)); assertTrue(ShapeFit.solved(put(s, s.pieces.indices.map { Triple(it, s.answer[it], s.answer[s.pieces.size + it]) })), "answer, level $level")
                val way = assertNotNull(ShapeFit.solve(s), "level $level"); assertTrue(ShapeFit.solved(put(s, way)))
            }
            val many = runs.map { val f = IntArray(1); ShapeFit.solve(it.value, 50, f); f[0] }
            println("    L$level ${runs[0].value.w}x${runs[0].value.h} ${runs[0].value.pieces.size} pieces: ways $many, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
        }
        for (g in 0..4) { val (s, t) = measureTimedValue { ShapeFit.new(1, 500 + g, true, g) }; assertNotNull(ShapeFit.solve(s)); println("    grade $g: ${s.pieces.size} pieces ${t.inWholeMilliseconds} ms") }
        assertEquals(ShapeFit.new(30, 3), ShapeFit.new(30, 3))
    }

    @Test fun hintsFinishAndSpotABadPiece() {
        val kinds = HashMap<String, Int>()
        for (level in (1..20) + listOf(40, 60, 100)) {
            var s = ShapeFit.new(level, levelSeed(level, 83)); var k = 0
            while (!ShapeFit.solved(s)) { val h = assertNotNull(ShapeFit.hint(s), "level $level"); assertFalse(h.wrong); assertTrue(h.words.length <= 80, h.words); kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1; s = ShapeFit.follow(s, h); assertTrue(k++ < 20) }
            assertEquals(s.pieces.size, k)
        }
        // A piece put where nothing else can fit gets pointed out, and taking it off leaves a board that can be finished.
        var bad = 0
        for (seed in 1..40) {
            val s = ShapeFit.new(20, seed); val p = 0
            val wrong = (0..3).flatMap { k -> (0 until s.w * s.h).map { k to it } }.mapNotNull { (k, at) -> ShapeFit.place(s, p, k, at) }.firstOrNull { ShapeFit.solve(it) == null } ?: continue
            val h = assertNotNull(ShapeFit.hint(wrong)); assertTrue(h.wrong); assertEquals(setOf(p), h.at); assertNotNull(ShapeFit.solve(ShapeFit.follow(wrong, h))); bad++
        }
        assertTrue(bad > 10)
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = ShapeFit.new(10, 4); val p = 0; val (k, at) = a.answer[p] to a.answer[a.pieces.size + p]
        val b = assertNotNull(ShapeFit.place(a, p, k, at)); assertEquals(at, ShapeFit.spot(b, p)); assertEquals(1, b.moves)
        assertFalse(ShapeFit.fits(b, 1, 0, at)); assertNull(ShapeFit.place(b, (1 until b.pieces.size).first { q -> (0..3).none { kk -> ShapeFit.fits(b, q, kk, at) } }, 0, at))
        assertEquals(-1, ShapeFit.spot(ShapeFit.lift(b, p), p)); assertEquals(a.cells, ShapeFit.undo(b).cells); assertEquals(b.cells, ShapeFit.redo(ShapeFit.undo(b)).cells)
        val r = ShapeFit.rotate(a, 1); assertEquals((ShapeFit.turn(a, 1) + 1) % 4, ShapeFit.turn(r, 1))
        assertEquals(listOf(1 to 0, 0 to 1, 1 to 1), ShapeFit.shape(listOf(0, 1, 17), 1))
        assertEquals(a.start, ShapeFit.restart(b).cells)
        assertEquals(b, GameSaveJson.decodeFromString(ShapeFitState.serializer(), GameSaveJson.encodeToString(ShapeFitState.serializer(), b)))
    }

    private fun json(s: ShapeFitState) = GameSaveJson.encodeToString(ShapeFitState.serializer(), s)

    @Test fun shapesOnScreen() {
        val g = GameCatalog500.byId("tangram_fit")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 8; StepScreen("shape", g, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); s.key(Key.H); s.wait(1200); s.shot("hint"); s.tap(.75f, .965f); s.wait(800); s.shot("hint_done") } }
        for ((level, dark) in listOf(1 to false, 30 to false, 90 to true, 140 to false)) StepScreen("shape", g, dark, level = level).use { s -> s.wait(1400); s.shot("lv$level") }
        val near = ShapeFit.new(6, levelSeed(6, 83)).let { b -> var x = b; for (p in 1 until b.pieces.size) x = ShapeFit.place(x, p, b.answer[p], b.answer[b.pieces.size + p])!!; x.copy(log = GridLog(), moves = b.pieces.size - 1) }
        for (dark in listOf(false, true)) StepScreen("shape", g, dark, level = 6, save = json(near)).use { s ->
            s.wait(1300); s.shot("near"); s.key(Key.H); s.wait(1000); s.tap(.75f, .965f); s.wait(900); s.shot("win"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(7, s.store.statsFor(g).currentLevel) } }
        StepScreen("shape", g, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 2))).use { s -> s.wait(1200); s.key(Key.H); s.wait(900); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("shape", g, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("shape", g, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1400); s.key(Key.H); s.wait(1000); s.shot("side") }
        StepScreen("shape", g, false, 720, 1280, 2.1f, level = 100).use { it.wait(1400); it.shot("small") }
        StepScreen("shape", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
