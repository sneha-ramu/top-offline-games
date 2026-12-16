package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class TentsTreesTest {
    /** The rules checked from scratch, without the solver. */
    private fun valid(s: TentsTreesState, tents: Set<Int>): Boolean {
        val w = s.w; val h = s.h
        for (a in tents) for (b in tents) if (a != b && kotlin.math.abs(a % w - b % w) <= 1 && kotlin.math.abs(a / w - b / w) <= 1) return false
        if (tents.any { s.trees[it] == 1 }) return false
        for (r in 0 until h) if (tents.count { it / w == r } != s.rows[r]) return false
        for (c in 0 until w) if (tents.count { it % w == c } != s.cols[c]) return false
        return TentsTrees.matched(TentsTrees.camp(s), tents)
    }

    @Test fun everyCampHasOneAnswerAndComesQuickly() {
        repeat(3) { TentsTrees.new(60, it + 1) }
        for (level in listOf(1, 4, 9, 18, 20, 31, 49, 71, 101)) {
            val hard = HashMap<Int, Int>(); val times = (1..4).map { k ->
                val (s, t) = measureTimedValue { TentsTrees.new(level, levelSeed(level, 167) + k * 7) }
                val tents = s.answer.indices.filter { s.answer[it] == 1 }.toSet()
                assertTrue(valid(s, tents), "level $level seed $k breaks a rule"); assertEquals(1, TentsTrees.answers(TentsTrees.camp(s), 2).size, "level $level seed $k")
                hard[s.hardest] = (hard[s.hardest] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = TentsTrees.new(level, levelSeed(level, 167))
            println("    L$level ${s.w}x${s.h} ${TentsTrees.Grades[s.grade]}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, trees ${s.trees.sum()}")
        }
        for (n in listOf(5, 7, 8, 10, 12)) { val (s, t) = measureTimedValue { TentsTrees.new(1, 77 + n, true, n) }; assertEquals(1, TentsTrees.answers(TentsTrees.camp(s), 2).size); println("    endless $n: ${t.inWholeMilliseconds} ms") }
        assertEquals(TentsTrees.new(33, 7), TentsTrees.new(33, 7))
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..16) + listOf(24, 31, 49, 71, 101)) {
            var s = TentsTrees.new(level, levelSeed(level, 167)); var steps = 0
            val off = s.answer.indices.first { s.answer[it] == 0 && s.trees[it] == 0 }; s = TentsTrees.set(s, mapOf(off to TentsTrees.TENT))
            while (!TentsTrees.won(s)) {
                val h = assertNotNull(TentsTrees.hint(s), "level $level stuck"); assertTrue(steps++ < 600); assertTrue(h.words.length <= 130, h.words)
                kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1
                if (!h.wrong) for (i in h.at) assertEquals(h.put == TentsTrees.TENT, s.answer[i] == 1, "level $level: ${h.words}")
                s = TentsTrees.follow(s, h)
            }
            assertTrue(TentsTrees.clashes(s).isEmpty()); assertEquals(s.trees.sum(), TentsTrees.housed(s).size)
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = TentsTrees.new(10, 5); val i = a.answer.indexOfFirst { it == 1 }; val c = TentsTrees.camp(a)
        for (fresh in listOf(a, TentsTrees.new(3, 9))) assertTrue(TentsTrees.clashes(fresh).isEmpty(), "a fresh board breaks no rule")
        val b = TentsTrees.set(a, mapOf(i to TentsTrees.TENT)); assertEquals(TentsTrees.TENT, b.cells[i]); assertEquals(a.cells, TentsTrees.undo(b).cells); assertEquals(b.cells, TentsTrees.redo(TentsTrees.undo(b)).cells)
        val touch = c.around[i].first { a.trees[it] == 0 }; assertTrue(i in TentsTrees.clashes(TentsTrees.set(b, mapOf(touch to TentsTrees.TENT)))); assertTrue(touch in TentsTrees.ruled(b))
        val tree = a.trees.indexOfFirst { it == 1 }; assertEquals(a.cells, TentsTrees.set(a, mapOf(tree to TentsTrees.TENT)).cells)
        assertTrue(TentsTrees.hint(TentsTrees.set(a, mapOf(touch to TentsTrees.TENT)))!!.wrong)
        val solved = a.copy(cells = a.answer.map { if (it == 1) TentsTrees.TENT else 0 }); assertTrue(TentsTrees.won(solved)); assertNull(TentsTrees.hint(solved)); assertEquals(a.trees.sum(), TentsTrees.housed(solved).size)
        assertEquals(b, GameSaveJson.decodeFromString(TentsTreesState.serializer(), GameSaveJson.encodeToString(TentsTreesState.serializer(), b)))
    }

    private val game = GameCatalog500.byId("tents_trees") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "tents_trees", title = "Tents & Trees", subtitle = "A tent beside every tree")
    private fun json(s: TentsTreesState) = GameSaveJson.encodeToString(TentsTreesState.serializer(), s)
    private fun StepScreen.cell(s: TentsTreesState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Tents and Trees board", w, h); val px = b.width * w; val pad = px * .035f; val u = (px - 2 * pad) / (s.w + 1)
        return (b.left + (pad + (i % s.w + 1.5f) * u) / w) to (b.top + (pad + (i / s.w + 1.5f) * u) / h)
    }
    private fun solvedBut(s0: TentsTreesState, left: Int): TentsTreesState { var s = s0; while (s.answer.indices.count { s.answer[it] == 1 && s.cells[it] != TentsTrees.TENT } > left) s = TentsTrees.follow(s, TentsTrees.hint(s)!!); return s.copy(hints = 0) }

    @Test fun tentsTreesOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = TentsTrees.new(level, levelSeed(level, 167)); StepScreen("tents", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val (x, y) = s.cell(st, st.answer.indexOfFirst { it == 1 }); s.tap(x, y); s.wait(500); s.shot("tapped")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(700); s.shot("hint2") } }
        for ((level, dark) in listOf(17 to false, 60 to true, 120 to false)) { val b = TentsTrees.new(level, levelSeed(level, 167)); StepScreen("tents", game, dark, level = level, save = json(solvedBut(b, b.answer.sum() / 2))).use { s -> s.wait(1400); s.shot("mid$level") } }
        run { val b = TentsTrees.new(9, levelSeed(9, 167)); val i = b.answer.indexOfFirst { it == 1 }; val t = TentsTrees.camp(b).around[i].first { b.trees[it] == 0 }
            StepScreen("tents", game, false, level = 9, save = json(TentsTrees.set(b, mapOf(i to TentsTrees.TENT, t to TentsTrees.TENT)))).use { s -> s.wait(1400); s.shot("clash") } }
        val near = solvedBut(TentsTrees.new(12, levelSeed(12, 167)), 1); val gap = near.answer.indices.first { near.answer[it] == 1 && near.cells[it] != TentsTrees.TENT }
        for (dark in listOf(false, true)) StepScreen("tents", game, dark, level = 12, save = json(near)).use { s -> s.wait(1400); val (x, y) = s.cell(near, gap); s.tap(x, y); s.wait(700); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(game).currentLevel) } }
        StepScreen("tents", game, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1400); val (x, y) = s.cell(near, gap); s.tap(x, y); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("tents", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("tents", game, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1400); s.key(Key.H); s.wait(700); s.shot("side") }
        StepScreen("tents", game, false, 720, 1280, 2.1f, level = 102).use { it.wait(1400); it.shot("small") }
        StepScreen("tents", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
