package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class SeaIslandsTest {
    /** The rules checked from scratch, without the solver. [sea] has 1 for sea. */
    private fun valid(w: Int, h: Int, clues: List<Int>, sea: List<Int>): Boolean {
        val n = w * h; fun sides(i: Int) = listOfNotNull(if (i % w > 0) i - 1 else null, if (i % w < w - 1) i + 1 else null, if (i >= w) i - w else null, if (i < n - w) i + w else null)
        for (y in 0 until h - 1) for (x in 0 until w - 1) { val i = y * w + x; if (sea[i] == 1 && sea[i + 1] == 1 && sea[i + w] == 1 && sea[i + w + 1] == 1) return false }
        val seen = BooleanArray(n)
        for (s in 0 until n) if (!seen[s]) { val part = ArrayList<Int>(); val q = ArrayDeque(listOf(s)); seen[s] = true
            while (q.isNotEmpty()) { val c = q.removeFirst(); part += c; for (d in sides(c)) if (!seen[d] && sea[d] == sea[s]) { seen[d] = true; q += d } }
            if (sea[s] == 1) { if (part.size != sea.count { it == 1 }) return false } else { val cl = part.filter { clues[it] > 0 }; if (cl.size != 1 || clues[cl[0]] != part.size) return false } }
        return true
    }
    /** How many maps fit (at most 2), by plain search. */
    private fun answers(s: SeaIslandsState): Int {
        val m = SeaIslands.map(s); var got = 0
        countAnswers(IntArray(m.size) { 3 }, 2, found = { d -> if (valid(s.w, s.h, s.clues, d.map { if (it == 1) 1 else 0 })) got++ }) { d ->
            val k = IntArray(d.size) { if (d[it] == 1) 1 else if (d[it] == 2) 2 else 0 }; if (!SeaIslands.settle(m, k, 1)) false else { for (i in d.indices) d[i] = if (k[i] == 1) 1 else if (k[i] == 2) 2 else 3; true }
        }
        return got
    }

    @Test fun everyMapHasOneAnswerAndComesQuickly() {
        repeat(3) { SeaIslands.new(60, it + 1) }
        for (level in listOf(1, 4, 9, 12, 18, 20, 31, 49, 71, 101)) {
            val hard = HashMap<Int, Int>(); val times = (1..4).map { k ->
                val (s, t) = measureTimedValue { SeaIslands.new(level, levelSeed(level, 157) + k * 7) }
                assertTrue(valid(s.w, s.h, s.clues, s.answer), "level $level seed $k breaks a rule"); assertEquals(1, answers(s), "level $level seed $k")
                hard[s.hardest] = (hard[s.hardest] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = SeaIslands.new(level, levelSeed(level, 157))
            println("    L$level ${s.w}x${s.h} ${SeaIslands.Grades[s.grade]}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, islands ${s.clues.count { it > 0 }}")
        }
        for (n in listOf(5, 7, 8, 9)) { val (s, t) = measureTimedValue { SeaIslands.new(1, 77 + n, true, n) }; assertEquals(1, answers(s)); println("    endless $n: ${s.w}x${s.h} ${t.inWholeMilliseconds} ms") }
        assertEquals(SeaIslands.new(33, 7), SeaIslands.new(33, 7))
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..16) + listOf(24, 31, 49, 71, 101)) {
            var s = SeaIslands.new(level, levelSeed(level, 157)); var steps = 0
            val off = s.answer.indices.first { s.answer[it] == 0 && s.clues[it] == 0 }; s = SeaIslands.set(s, mapOf(off to SeaIslands.SEA))
            while (!SeaIslands.won(s)) {
                val h = assertNotNull(SeaIslands.hint(s), "level $level stuck"); assertTrue(steps++ < 600); assertTrue(h.words.length <= 130, h.words)
                kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1
                if (!h.wrong) for (i in h.at) assertEquals(if (h.put == SeaIslands.SEA) 1 else 0, s.answer[i], "level $level: ${h.words}")
                s = SeaIslands.follow(s, h)
            }
            assertTrue(SeaIslands.clashes(s).isEmpty())
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = SeaIslands.new(10, 5); val i = a.answer.indices.first { a.answer[it] == 1 }; val land = a.answer.indices.first { a.answer[it] == 0 && a.clues[it] == 0 }
        for (fresh in listOf(a, SeaIslands.new(3, 9))) assertTrue(SeaIslands.clashes(fresh).isEmpty(), "a fresh board breaks no rule")
        val b = SeaIslands.set(a, mapOf(i to SeaIslands.SEA)); assertEquals(SeaIslands.SEA, b.cells[i]); assertEquals(a.cells, SeaIslands.undo(b).cells); assertEquals(b.cells, SeaIslands.redo(SeaIslands.undo(b)).cells)
        val clue = a.clues.indexOfFirst { it > 0 }; assertEquals(a.cells, SeaIslands.set(a, mapOf(clue to SeaIslands.SEA)).cells)
        assertTrue(SeaIslands.hint(SeaIslands.set(a, mapOf(land to SeaIslands.SEA)))!!.wrong)
        // A 2 by 2 pool is a broken rule.
        val m = SeaIslands.map(a); val block = m.blocks.first { bl -> bl.none { a.clues[it] > 0 } }; assertTrue(block.all { it in SeaIslands.clashes(SeaIslands.set(a, block.associateWith { SeaIslands.SEA })) })
        val solved = a.copy(cells = a.answer.mapIndexed { k, v -> if (v == 1) SeaIslands.SEA else SeaIslands.OPEN }); assertTrue(SeaIslands.won(solved)); assertNull(SeaIslands.hint(solved)); assertEquals(a.clues.count { it > 0 }, SeaIslands.complete(solved).size)
        assertEquals(b, GameSaveJson.decodeFromString(SeaIslandsState.serializer(), GameSaveJson.encodeToString(SeaIslandsState.serializer(), b)))
    }

    private val game = GameCatalog500.byId("nurikabe_islands") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "nurikabe_islands", title = "Sea Islands", subtitle = "Pour the sea, leave the islands")
    private fun json(s: SeaIslandsState) = GameSaveJson.encodeToString(SeaIslandsState.serializer(), s)
    private fun StepScreen.cell(s: SeaIslandsState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Sea Islands board", w, h); val px = b.width * w; val pad = px * .045f; val u = (px - 2 * pad) / s.w
        return (b.left + (pad + (i % s.w + .5f) * u) / w) to (b.top + (pad + (i / s.w + .5f) * u) / h)
    }
    private fun solvedBut(s0: SeaIslandsState, left: Int): SeaIslandsState { var s = s0; while (s.answer.indices.count { s.answer[it] == 1 && s.cells[it] != SeaIslands.SEA } > left) s = SeaIslands.follow(s, SeaIslands.hint(s)!!); return s.copy(hints = 0) }

    @Test fun seaIslandsOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = SeaIslands.new(level, levelSeed(level, 157)); StepScreen("sea", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val i = st.answer.indices.first { st.answer[it] == 1 }; val (x, y) = s.cell(st, i); s.tap(x, y); s.wait(500); s.shot("tapped")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(700); s.shot("hint2") } }
        for ((level, dark) in listOf(17 to false, 60 to true, 120 to false)) { val b = SeaIslands.new(level, levelSeed(level, 157)); StepScreen("sea", game, dark, level = level, save = json(solvedBut(b, b.answer.count { it == 1 } / 2))).use { s -> s.wait(1400); s.shot("mid$level") } }
        run { val b = SeaIslands.new(9, levelSeed(9, 157)); val block = SeaIslands.map(b).blocks.first { bl -> bl.none { b.clues[it] > 0 } }
            StepScreen("sea", game, false, level = 9, save = json(SeaIslands.set(b, block.associateWith { SeaIslands.SEA }))).use { s -> s.wait(1400); s.shot("clash") } }
        val near = solvedBut(SeaIslands.new(12, levelSeed(12, 157)), 1); val gap = near.answer.indices.first { near.answer[it] == 1 && near.cells[it] != SeaIslands.SEA }
        for (dark in listOf(false, true)) StepScreen("sea", game, dark, level = 12, save = json(near)).use { s -> s.wait(1400); val (x, y) = s.cell(near, gap); s.tap(x, y); s.wait(700); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(game).currentLevel) } }
        StepScreen("sea", game, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1400); val (x, y) = s.cell(near, gap); s.tap(x, y); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("sea", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("sea", game, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1400); s.key(Key.H); s.wait(700); s.shot("side") }
        StepScreen("sea", game, false, 720, 1280, 2.1f, level = 102).use { it.wait(1400); it.shot("small") }
        StepScreen("sea", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
