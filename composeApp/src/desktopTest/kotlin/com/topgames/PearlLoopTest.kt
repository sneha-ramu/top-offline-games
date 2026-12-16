package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class PearlLoopTest {
    /** The rules checked from scratch: one loop, through every pearl, each pearl's rule kept. */
    private fun valid(s: PearlLoopState, edges: Set<Int>): Boolean {
        val b = PearlLoop.board(s); fun on(i: Int, d: Int) = i >= 0 && b.out[i][d].let { it >= 0 && it in edges }
        fun straight(i: Int) = (on(i, 0) && on(i, 2)) || (on(i, 1) && on(i, 3))
        fun turn(i: Int) = (0 until 4).count { on(i, it) } == 2 && !straight(i)
        for (i in 0 until b.size) if ((0 until 4).count { on(i, it) } !in setOf(0, 2)) return false
        for (i in b.pearlCells) { val ds = (0 until 4).filter { on(i, it) }; if (ds.size != 2) return false
            if (s.pearls[i] == PearlLoop.BLACK && !(turn(i) && ds.all { straight(b.step(i, it)) })) return false
            if (s.pearls[i] == PearlLoop.WHITE && !(straight(i) && ds.any { turn(b.step(i, it)) })) return false }
        // One piece: walk it.
        val start = edges.first(); val seen = HashSet<Int>(); var cur = b.ends[start][0]; var prev = -1
        while (true) { val nx = (0 until 4).map { b.out[cur][it] }.filter { it in edges }.map { e -> b.ends[e].first { it != cur } }.first { it != prev }; prev = cur; cur = nx; seen += cur; if (cur == b.ends[start][0] || seen.size > b.size) break }
        return seen.size == edges.flatMap { b.ends[it].toList() }.toSet().size
    }

    @Test fun everyTrayHasOneAnswerAndComesQuickly() {
        repeat(3) { PearlLoop.new(60, it + 1) }
        for (level in listOf(1, 4, 9, 18, 20, 31, 49, 71, 101)) {
            val hard = HashMap<Int, Int>(); val times = (1..4).map { k ->
                val (s, t) = measureTimedValue { PearlLoop.new(level, levelSeed(level, 191) + k * 7) }
                val loop = s.answer.indices.filter { s.answer[it] == 1 }.toSet()
                assertTrue(valid(s, loop), "level $level seed $k breaks a rule"); assertEquals(listOf(loop), PearlLoop.answers(PearlLoop.board(s), 2), "level $level seed $k")
                hard[s.hardest] = (hard[s.hardest] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = PearlLoop.new(level, levelSeed(level, 191))
            println("    L$level ${s.n}x${s.n} ${PearlLoop.Grades[s.grade]}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, pearls ${s.pearls.count { it != 0 }}")
        }
        for (n in listOf(6, 7, 8, 10)) { val (s, t) = measureTimedValue { PearlLoop.new(1, 77 + n, true, n) }; assertEquals(n, s.n); assertEquals(1, PearlLoop.answers(PearlLoop.board(s), 2).size); println("    endless $n: ${t.inWholeMilliseconds} ms") }
        assertEquals(PearlLoop.new(33, 7), PearlLoop.new(33, 7))
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..16) + listOf(24, 31, 49, 71, 101)) {
            var s = PearlLoop.new(level, levelSeed(level, 191)); var steps = 0
            val off = s.answer.indices.first { s.answer[it] == 0 }; s = PearlLoop.set(s, mapOf(off to PearlLoop.LINE))
            while (!PearlLoop.won(s)) {
                val h = assertNotNull(PearlLoop.hint(s), "level $level stuck"); assertTrue(steps++ < 900); assertTrue(h.words.length <= 130, h.words)
                kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1
                if (!h.wrong) for (e in h.at) assertEquals(h.put == PearlLoop.LINE, s.answer[e] == 1, "level $level: ${h.words}")
                s = PearlLoop.follow(s, h)
            }
            assertTrue(PearlLoop.clashes(s).isEmpty()); assertTrue(PearlLoop.closedNow(s)); assertEquals(s.pearls.count { it != 0 }, PearlLoop.happy(s).size)
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = PearlLoop.new(10, 5); val e = a.answer.indexOfFirst { it == 1 }
        for (fresh in listOf(a, PearlLoop.new(3, 9))) assertTrue(PearlLoop.clashes(fresh).isEmpty(), "a fresh board breaks no rule")
        val b = PearlLoop.set(a, mapOf(e to PearlLoop.LINE)); assertEquals(PearlLoop.LINE, b.lines[e]); assertEquals(a.lines, PearlLoop.undo(b).lines); assertEquals(b.lines, PearlLoop.redo(PearlLoop.undo(b)).lines)
        val wrong = a.answer.indexOfFirst { it == 0 }; assertTrue(PearlLoop.hint(PearlLoop.set(a, mapOf(wrong to PearlLoop.LINE)))!!.wrong)
        assertTrue(PearlLoop.hint(PearlLoop.set(a, mapOf(e to PearlLoop.CROSS)))!!.wrong)
        // A square with three lines is a clash.
        val bo = PearlLoop.board(a); val sq = (0 until bo.size).first { i -> bo.out[i].count { it >= 0 } == 4 }
        assertTrue(sq in PearlLoop.clashes(PearlLoop.set(a, bo.out[sq].take(3).associateWith { PearlLoop.LINE })))
        val solved = a.copy(lines = a.answer.map { if (it == 1) PearlLoop.LINE else 0 }); assertTrue(PearlLoop.won(solved)); assertNull(PearlLoop.hint(solved)); assertTrue(PearlLoop.closedNow(solved))
        assertEquals(b, GameSaveJson.decodeFromString(PearlLoopState.serializer(), GameSaveJson.encodeToString(PearlLoopState.serializer(), b)))
    }

    private val game = GameCatalog500.byId("masyu_pearls") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "masyu_pearls", title = "Pearl Loop", subtitle = "Thread one loop through every pearl")
    private fun json(s: PearlLoopState) = GameSaveJson.encodeToString(PearlLoopState.serializer(), s)
    private fun StepScreen.cell(n: Int, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Pearl Loop board", w, h); val px = b.width * w; val pad = px * .045f; val u = (px - 2 * pad) / n
        return (b.left + (pad + (i % n + .5f) * u) / w) to (b.top + (pad + (i / n + .5f) * u) / h)
    }
    private fun StepScreen.edge(s: PearlLoopState, e: Int): Pair<Float, Float> { val (p, q) = PearlLoop.board(s).ends[e]; val a = cell(s.n, p); val b = cell(s.n, q); return (a.first + b.first) / 2 to (a.second + b.second) / 2 }
    private fun solvedBut(s0: PearlLoopState, left: Int): PearlLoopState { var s = s0; while (s.answer.indices.count { s.answer[it] == 1 && s.lines[it] != PearlLoop.LINE } > left) s = PearlLoop.follow(s, PearlLoop.hint(s)!!); return s.copy(hints = 0) }

    @Test fun pearlLoopOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = PearlLoop.new(level, levelSeed(level, 191)); StepScreen("pearl", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val (x, y) = s.edge(st, st.answer.indexOfFirst { it == 1 }); s.tap(x, y); s.wait(700); s.shot("tapped")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(700); s.shot("hint2") } }
        for ((level, dark) in listOf(17 to false, 60 to true, 120 to false)) { val b = PearlLoop.new(level, levelSeed(level, 191)); StepScreen("pearl", game, dark, level = level, save = json(solvedBut(b, b.answer.sum() / 2))).use { s -> s.wait(1400); s.shot("mid$level") } }
        run { val b = PearlLoop.new(9, levelSeed(9, 191)); val bo = PearlLoop.board(b); val sq = (0 until bo.size).first { i -> bo.out[i].count { it >= 0 } == 4 }
            StepScreen("pearl", game, false, level = 9, save = json(PearlLoop.set(b, bo.out[sq].take(3).associateWith { PearlLoop.LINE }))).use { s -> s.wait(1400); s.shot("clash") } }
        val whole = PearlLoop.new(12, levelSeed(12, 191)); val gap = whole.answer.indexOfFirst { it == 1 }
        val near = whole.copy(lines = whole.answer.mapIndexed { e, v -> if (v == 1 && e != gap) PearlLoop.LINE else PearlLoop.OPEN })
        for (dark in listOf(false, true)) StepScreen("pearl", game, dark, level = 12, save = json(near)).use { s -> s.wait(1400); val (x, y) = s.edge(near, gap); s.tap(x, y); s.wait(900); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(game).currentLevel) } }
        StepScreen("pearl", game, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1400); val (x, y) = s.edge(near, gap); s.tap(x, y); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("pearl", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("pearl", game, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1400); s.key(Key.H); s.wait(700); s.shot("side") }
        StepScreen("pearl", game, false, 720, 1280, 2.1f, level = 102).use { it.wait(1400); it.shot("small") }
        StepScreen("pearl", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
