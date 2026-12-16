package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class StarBattleTest {
    /** The rules checked from scratch, without the solver. */
    private fun valid(s: StarBattleState, st: Set<Int>): Boolean {
        val n = s.n
        for (a in st) for (b in st) if (a != b && kotlin.math.abs(a % n - b % n) <= 1 && kotlin.math.abs(a / n - b / n) <= 1) return false
        for (l in 0 until n) if (st.count { it / n == l } != s.k || st.count { it % n == l } != s.k || st.count { s.regions[it] == l } != s.k) return false
        // Every region is one joined patch.
        for (r in 0 until n) { val cells = s.regions.indices.filter { s.regions[it] == r }.toSet(); val seen = hashSetOf(cells.first()); val todo = ArrayDeque(listOf(cells.first()))
            while (todo.isNotEmpty()) { val c = todo.removeFirst(); for (d in listOf(c - n, c + n, if (c % n > 0) c - 1 else -1, if (c % n < n - 1) c + 1 else -1)) if (d in cells && seen.add(d)) todo += d }
            if (seen.size != cells.size) return false }
        return true
    }

    @Test fun everyQuiltHasOneAnswerAndComesQuickly() {
        repeat(3) { StarBattle.new(60, it + 1) }
        for (level in listOf(1, 4, 9, 16, 25, 30, 41, 66, 100)) {
            val hard = HashMap<Int, Int>(); val times = (1..4).map { k ->
                val (s, t) = measureTimedValue { StarBattle.new(level, levelSeed(level, 163) + k * 7) }
                assertTrue(valid(s, s.answer.toSet()), "level $level seed $k breaks a rule"); assertEquals(1, StarBattle.answers(StarBattle.sky(s), 2).size, "level $level seed $k")
                hard[s.hardest] = (hard[s.hardest] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = StarBattle.new(level, levelSeed(level, 163))
            println("    L$level ${s.n}x${s.n} k${s.k} ${StarBattle.Grades[s.grade]}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard")
        }
        for (c in 0..5) { val (s, t) = measureTimedValue { StarBattle.new(1, 77 + c, true, c) }; assertEquals(1, StarBattle.answers(StarBattle.sky(s), 2).size); println("    endless $c: ${s.n}x${s.n} k${s.k} ${t.inWholeMilliseconds} ms") }
        assertEquals(StarBattle.new(33, 7), StarBattle.new(33, 7))
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..20) + listOf(25, 31, 41, 55, 66, 100)) for (auto in listOf(true, false)) {
            var s = StarBattle.new(level, levelSeed(level, 163)); var steps = 0
            val off = s.cells.indices.first { it !in s.answer }; s = StarBattle.set(s, mapOf(off to StarBattleState.STAR))
            while (!StarBattle.won(s)) {
                val h = assertNotNull(StarBattle.hint(s, auto), "level $level stuck"); assertTrue(steps++ < 600); assertTrue(h.words.length <= 130, h.words)
                kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1
                if (!h.wrong) for (i in h.at) assertEquals(h.put == StarBattleState.STAR, i in s.answer, "level $level: ${h.words}")
                s = StarBattle.follow(s, h)
            }
            assertTrue(StarBattle.clashes(s).isEmpty())
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = StarBattle.new(10, 5); val i = a.answer.first(); val n = a.n
        for (fresh in listOf(a, StarBattle.new(3, 9))) assertTrue(StarBattle.clashes(fresh).isEmpty(), "a fresh board breaks no rule")
        val b = StarBattle.set(a, mapOf(i to StarBattleState.STAR)); assertEquals(StarBattleState.STAR, b.cells[i]); assertEquals(a.cells, StarBattle.undo(b).cells); assertEquals(b.cells, StarBattle.redo(StarBattle.undo(b)).cells)
        val touch = (if (i % n < n - 1) i + 1 else i - 1); assertTrue(i in StarBattle.clashes(StarBattle.set(b, mapOf(touch to StarBattleState.STAR))))
        assertTrue(touch in StarBattle.ruled(b))
        assertTrue(StarBattle.hint(StarBattle.set(a, mapOf(touch to StarBattleState.STAR)))!!.wrong)
        val solved = a.copy(cells = a.cells.indices.map { if (it in a.answer) StarBattleState.STAR else 0 }); assertTrue(StarBattle.won(solved)); assertNull(StarBattle.hint(solved))
        assertEquals(b, GameSaveJson.decodeFromString(StarBattleState.serializer(), GameSaveJson.encodeToString(StarBattleState.serializer(), b)))
    }

    private val game = GameCatalog500.byId("star_battle") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "star_battle", title = "Star Battle", subtitle = "A star in every row, column and patch")
    private fun json(s: StarBattleState) = GameSaveJson.encodeToString(StarBattleState.serializer(), s)
    private fun StepScreen.cell(n: Int, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Star Battle board", w, h); val px = b.width * w; val pad = px * .04f; val u = (px - 2 * pad) / n
        return (b.left + (pad + (i % n + .5f) * u) / w) to (b.top + (pad + (i / n + .5f) * u) / h)
    }
    private fun solvedBut(s0: StarBattleState, left: Int): StarBattleState { var s = s0; while (s.answer.count { s.cells[it] != StarBattleState.STAR } > left) s = StarBattle.follow(s, StarBattle.hint(s)!!); return s.copy(hints = 0) }

    @Test fun starBattleOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = StarBattle.new(level, levelSeed(level, 163)); StepScreen("star", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val (x, y) = s.cell(st.n, st.answer.first()); s.tap(x, y); s.wait(500); s.shot("tapped")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(700); s.shot("hint2") } }
        for ((level, dark) in listOf(17 to false, 60 to true, 120 to false)) { val b = StarBattle.new(level, levelSeed(level, 163)); StepScreen("star", game, dark, level = level, save = json(solvedBut(b, b.answer.size / 2))).use { s -> s.wait(1400); s.shot("mid$level") } }
        run { val b = StarBattle.new(9, levelSeed(9, 163)); val i = b.answer.first(); val t = StarBattle.sky(b).around[i].first()
            StepScreen("star", game, false, level = 9, save = json(StarBattle.set(b, mapOf(i to StarBattleState.STAR, t to StarBattleState.STAR)))).use { s -> s.wait(1400); s.shot("clash") } }
        val near = solvedBut(StarBattle.new(12, levelSeed(12, 163)), 1); val gap = near.answer.first { near.cells[it] != StarBattleState.STAR }
        for (dark in listOf(false, true)) StepScreen("star", game, dark, level = 12, save = json(near)).use { s -> s.wait(1400); val (x, y) = s.cell(near.n, gap); s.tap(x, y); s.wait(700); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(game).currentLevel) } }
        StepScreen("star", game, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1400); val (x, y) = s.cell(near.n, gap); s.tap(x, y); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("star", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("star", game, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1400); s.key(Key.H); s.wait(700); s.shot("side") }
        StepScreen("star", game, false, 720, 1280, 2.1f, level = 102).use { it.wait(1400); it.shot("small") }
        StepScreen("star", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
