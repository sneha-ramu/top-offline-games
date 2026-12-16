package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class ShadeOutTest {
    /** The rules checked from scratch, without the solver. */
    private fun valid(n: Int, nums: List<Int>, shade: List<Int>): Boolean {
        val white = (0 until n * n).filter { shade[it] == 0 }.toSet()
        for (r in 0 until n) for (a in 0 until n) for (b in a + 1 until n) { if (r * n + a in white && r * n + b in white && nums[r * n + a] == nums[r * n + b]) return false; if (a * n + r in white && b * n + r in white && nums[a * n + r] == nums[b * n + r]) return false }
        for (i in 0 until n * n) if (shade[i] == 1) { if (i % n < n - 1 && shade[i + 1] == 1 || i / n < n - 1 && shade[i + n] == 1) return false
            if ((0 until n).none { j -> (i / n * n + j).let { it != i && it in white && nums[it] == nums[i] } || (j * n + i % n).let { it != i && it in white && nums[it] == nums[i] } }) return false }
        val seen = HashSet<Int>(); val todo = ArrayDeque(listOf(white.first())); seen += white.first()
        while (todo.isNotEmpty()) { val c = todo.removeFirst(); for (d in listOf(c - n, c + n, if (c % n > 0) c - 1 else -1, if (c % n < n - 1) c + 1 else -1)) if (d in white && seen.add(d)) todo += d }
        return seen.size == white.size
    }
    /** How many shadings fit (at most 2), by plain search. */
    private fun answers(s: ShadeOutState): Int {
        val b = ShadeOut.board(s); var got = 0
        countAnswers(IntArray(s.n * s.n) { 3 }, 2, found = { d -> if (valid(s.n, s.numbers, d.map { if (it == 1) 1 else 0 })) got++ }) { d ->
            val k = IntArray(d.size) { if (d[it] == 1) 1 else if (d[it] == 2) 2 else 0 }; if (!ShadeOut.settle(b, k, 1)) false else { for (i in d.indices) d[i] = if (k[i] == 1) 1 else if (k[i] == 2) 2 else 3; true }
        }
        return got
    }

    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(3) { ShadeOut.new(60, it + 1) }
        for (level in listOf(1, 4, 9, 12, 17, 18, 31, 49, 71, 101, 140)) {
            val hard = HashMap<Int, Int>(); val times = (1..4).map { k ->
                val (s, t) = measureTimedValue { ShadeOut.new(level, levelSeed(level, 151) + k * 7) }
                assertTrue(valid(s.n, s.numbers, s.answer), "level $level seed $k breaks a rule"); assertEquals(1, answers(s), "level $level seed $k")
                assertEquals(s.hardest, ShadeOut.hardest(ShadeOut.board(s))); hard[s.hardest] = (hard[s.hardest] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = ShadeOut.new(level, levelSeed(level, 151))
            println("    L$level ${s.n}x${s.n} ${ShadeOut.Grades[s.grade]}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, shaded ${s.answer.count { it == 1 }}")
        }
        for (n in listOf(5, 7, 9, 10, 12)) { val (s, t) = measureTimedValue { ShadeOut.new(1, 77 + n, true, n) }; assertEquals(1, answers(s)); println("    endless $n: ${t.inWholeMilliseconds} ms") }
        assertEquals(ShadeOut.new(33, 7), ShadeOut.new(33, 7))
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..20) + listOf(24, 31, 40, 49, 55, 71, 90, 101, 130)) {
            var s = ShadeOut.new(level, levelSeed(level, 151)); var steps = 0
            val off = s.answer.indexOfFirst { it == 0 }; s = ShadeOut.set(s, mapOf(off to ShadeOut.SHADE))
            while (!ShadeOut.won(s)) {
                val h = assertNotNull(ShadeOut.hint(s), "level $level stuck"); assertTrue(steps++ < 600); assertTrue(h.words.length <= 130, h.words)
                kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1
                if (!h.wrong) for (i in h.at) assertEquals(if (h.put == ShadeOut.SHADE) 1 else 0, s.answer[i], "level $level: ${h.words}")
                s = ShadeOut.follow(s, h)
            }
            assertTrue(ShadeOut.clashes(s).isEmpty()); assertEquals(0, ShadeOut.repeats(s))
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = ShadeOut.new(10, 5); val i = a.answer.indexOfFirst { it == 1 }; val w = a.answer.indexOfFirst { it == 0 }
        for (fresh in listOf(a, ShadeOut.new(3, 9))) assertTrue(ShadeOut.clashes(fresh).isEmpty(), "a fresh board breaks no rule")
        val b = ShadeOut.set(a, mapOf(i to ShadeOut.SHADE)); assertEquals(ShadeOut.SHADE, b.cells[i]); assertEquals(a.cells, ShadeOut.undo(b).cells); assertEquals(b.cells, ShadeOut.redo(ShadeOut.undo(b)).cells)
        val side = ShadeOut.board(a).sides[i].first(); assertTrue(i in ShadeOut.clashes(ShadeOut.set(b, mapOf(side to ShadeOut.SHADE))))
        assertTrue(ShadeOut.hint(ShadeOut.set(a, mapOf(w to ShadeOut.SHADE)))!!.wrong)
        val solved = a.copy(cells = a.answer); assertTrue(ShadeOut.won(solved)); assertNull(ShadeOut.hint(solved)); assertEquals(0, ShadeOut.repeats(solved))
        assertEquals(b, GameSaveJson.decodeFromString(ShadeOutState.serializer(), GameSaveJson.encodeToString(ShadeOutState.serializer(), b)))
    }

    private val game = GameCatalog500.byId("hitori_shade") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "hitori_shade", title = "Shade Out", subtitle = "Shade the repeats, keep the white joined")
    private fun json(s: ShadeOutState) = GameSaveJson.encodeToString(ShadeOutState.serializer(), s)
    private fun StepScreen.cell(n: Int, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Shade Out board", w, h); val px = b.width * w; val pad = px * .035f; val u = (px - 2 * pad) / n
        return (b.left + (pad + (i % n + .5f) * u) / w) to (b.top + (pad + (i / n + .5f) * u) / h)
    }
    private fun solvedBut(s0: ShadeOutState, left: Int): ShadeOutState { var s = s0; while (s.answer.indices.count { (s.cells[it] == ShadeOut.SHADE) != (s.answer[it] == 1) } > left) s = ShadeOut.follow(s, ShadeOut.hint(s)!!); return s.copy(hints = 0) }

    @Test fun shadeOutOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = ShadeOut.new(level, levelSeed(level, 151)); StepScreen("shade", game, dark, level = level).use { s ->
            s.wait(1200); s.shot("start"); val i = st.answer.indexOfFirst { it == 1 }; val (x, y) = s.cell(st.n, i); s.tap(x, y); s.wait(500); s.shot("tapped")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(700); s.shot("hint2") } }
        for ((level, dark) in listOf(17 to false, 71 to true, 120 to false)) { val b = ShadeOut.new(level, levelSeed(level, 151)); StepScreen("shade", game, dark, level = level, save = json(solvedBut(b, b.answer.count { it == 1 } / 2))).use { s -> s.wait(1200); s.shot("mid$level") } }
        run { val b = ShadeOut.new(9, levelSeed(9, 151)); val i = b.answer.indexOfFirst { it == 1 }; val bad = b.answer.indices.first { j -> b.answer[j] == 0 && ShadeOut.board(b).sides[i].contains(j) }
            StepScreen("shade", game, false, level = 9, save = json(ShadeOut.set(b, mapOf(i to ShadeOut.SHADE, bad to ShadeOut.SHADE)))).use { s -> s.wait(1200); s.shot("clash") } }
        val near = solvedBut(ShadeOut.new(12, levelSeed(12, 151)), 1); val gap = near.answer.indices.first { (near.cells[it] == ShadeOut.SHADE) != (near.answer[it] == 1) }
        for (dark in listOf(false, true)) StepScreen("shade", game, dark, level = 12, save = json(near)).use { s -> s.wait(1200); val (x, y) = s.cell(near.n, gap); s.tap(x, y); s.wait(700); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(game).currentLevel) } }
        StepScreen("shade", game, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1200); val (x, y) = s.cell(near.n, gap); s.tap(x, y); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("shade", game, false, 1280, 800, 1f, level = 30).use { it.wait(1200); it.shot("desk") }
        StepScreen("shade", game, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1200); s.key(Key.H); s.wait(700); s.shot("side") }
        StepScreen("shade", game, false, 720, 1280, 2.1f, level = 102).use { it.wait(1200); it.shot("small") }
        StepScreen("shade", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
