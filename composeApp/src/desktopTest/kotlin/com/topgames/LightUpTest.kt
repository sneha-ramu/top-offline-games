package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class LightUpTest {
    /** The rules checked from scratch, without the solver. */
    private fun valid(s: LightUpState, lamps: Set<Int>): Boolean {
        val n = s.n; fun open(x: Int, y: Int) = x in 0 until n && y in 0 until n && s.walls[y * n + x] == LightUp.FLOOR
        val lit = HashSet<Int>()
        for (l in lamps) { if (s.walls[l] != LightUp.FLOOR) return false; lit += l
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { var x = l % n + dx; var y = l / n + dy; while (open(x, y)) { if (y * n + x in lamps) return false; lit += y * n + x; x += dx; y += dy } } }
        if (s.walls.indices.any { s.walls[it] == LightUp.FLOOR && it !in lit }) return false
        for (w in s.walls.indices) if (s.walls[w] in 0..4) { val x = w % n; val y = w / n; val c = listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).count { (a, b) -> open(a, b) && b * n + a in lamps }; if (c != s.walls[w]) return false }
        return true
    }

    @Test fun everyHallHasOneAnswerAndComesQuickly() {
        repeat(3) { LightUp.new(60, it + 1) }
        for (level in listOf(1, 4, 9, 18, 20, 31, 49, 71, 101)) {
            val hard = HashMap<Int, Int>(); val times = (1..4).map { k ->
                val (s, t) = measureTimedValue { LightUp.new(level, levelSeed(level, 173) + k * 7) }
                val lamps = s.answer.indices.filter { s.answer[it] == 1 }.toSet()
                assertTrue(valid(s, lamps), "level $level seed $k breaks a rule"); assertEquals(listOf(lamps), LightUp.answers(LightUp.room(s), 2), "level $level seed $k")
                hard[s.hardest] = (hard[s.hardest] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = LightUp.new(level, levelSeed(level, 173))
            println("    L$level ${s.n}x${s.n} ${LightUp.Grades[s.grade]}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, numbers ${s.walls.count { it in 0..4 }}")
        }
        for (n in listOf(5, 7, 8, 10, 12)) { val (s, t) = measureTimedValue { LightUp.new(1, 77 + n, true, n) }; assertEquals(1, LightUp.answers(LightUp.room(s), 2).size); println("    endless $n: ${t.inWholeMilliseconds} ms") }
        assertEquals(LightUp.new(33, 7), LightUp.new(33, 7))
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..16) + listOf(24, 31, 49, 71, 101)) {
            var s = LightUp.new(level, levelSeed(level, 173)); var steps = 0
            val off = s.answer.indices.first { s.answer[it] == 0 && s.walls[it] == LightUp.FLOOR }; s = LightUp.set(s, mapOf(off to LightUp.LAMP))
            while (!LightUp.won(s)) {
                val h = assertNotNull(LightUp.hint(s), "level $level stuck"); assertTrue(steps++ < 600); assertTrue(h.words.length <= 130, h.words)
                kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1
                if (!h.wrong) for (i in h.at) assertEquals(h.put == LightUp.LAMP, s.answer[i] == 1, "level $level: ${h.words}")
                s = LightUp.follow(s, h)
            }
            assertTrue(LightUp.clashes(s).isEmpty()); assertEquals(0, LightUp.dark(s))
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = LightUp.new(10, 5); val i = a.answer.indexOfFirst { it == 1 }; val r = LightUp.room(a)
        for (fresh in listOf(a, LightUp.new(3, 9))) assertTrue(LightUp.clashes(fresh).isEmpty(), "a fresh board breaks no rule")
        val b = LightUp.set(a, mapOf(i to LightUp.LAMP)); assertEquals(LightUp.LAMP, b.cells[i]); assertEquals(a.cells, LightUp.undo(b).cells); assertEquals(b.cells, LightUp.redo(LightUp.undo(b)).cells)
        assertTrue(r.sees[i].all { it in LightUp.litSquares(b) })
        r.sees[i].firstOrNull()?.let { j -> assertTrue(i in LightUp.clashes(LightUp.set(b, mapOf(j to LightUp.LAMP)))); assertTrue(LightUp.hint(LightUp.set(a, mapOf(j to LightUp.LAMP)))!!.wrong) }
        val wall = a.walls.indexOfFirst { it != LightUp.FLOOR }; assertEquals(a.cells, LightUp.set(a, mapOf(wall to LightUp.LAMP)).cells)
        val solved = a.copy(cells = a.answer.map { if (it == 1) LightUp.LAMP else 0 }); assertTrue(LightUp.won(solved)); assertNull(LightUp.hint(solved)); assertEquals(0, LightUp.dark(solved))
        assertEquals(b, GameSaveJson.decodeFromString(LightUpState.serializer(), GameSaveJson.encodeToString(LightUpState.serializer(), b)))
    }

    private val game = GameCatalog500.byId("akari_light_up") ?: GameCatalog500.byId("sudoku_classic")!!.copy(id = "akari_light_up", title = "Light Up", subtitle = "Light every tile, lamps never meet")
    private fun json(s: LightUpState) = GameSaveJson.encodeToString(LightUpState.serializer(), s)
    private fun StepScreen.cell(n: Int, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Light Up board", w, h); val px = b.width * w; val pad = px * .035f; val u = (px - 2 * pad) / n
        return (b.left + (pad + (i % n + .5f) * u) / w) to (b.top + (pad + (i / n + .5f) * u) / h)
    }
    private fun solvedBut(s0: LightUpState, left: Int): LightUpState { var s = s0; while (s.answer.indices.count { s.answer[it] == 1 && s.cells[it] != LightUp.LAMP } > left) s = LightUp.follow(s, LightUp.hint(s)!!); return s.copy(hints = 0) }

    @Test fun lightUpOnScreen() {
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; val st = LightUp.new(level, levelSeed(level, 173)); StepScreen("light", game, dark, level = level).use { s ->
            s.wait(1400); s.shot("start"); val (x, y) = s.cell(st.n, st.answer.indexOfFirst { it == 1 }); s.tap(x, y); s.wait(700); s.shot("tapped")
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(700); s.shot("hint2") } }
        for ((level, dark) in listOf(17 to false, 60 to true, 120 to false)) { val b = LightUp.new(level, levelSeed(level, 173)); StepScreen("light", game, dark, level = level, save = json(solvedBut(b, b.answer.sum() / 2))).use { s -> s.wait(1400); s.shot("mid$level") } }
        run { val b = LightUp.new(9, levelSeed(9, 173)); val i = b.answer.indexOfFirst { it == 1 }; val t = LightUp.room(b).sees[i].first()
            StepScreen("light", game, false, level = 9, save = json(LightUp.set(b, mapOf(i to LightUp.LAMP, t to LightUp.LAMP)))).use { s -> s.wait(1400); s.shot("clash") } }
        val near = solvedBut(LightUp.new(12, levelSeed(12, 173)), 1); val gap = near.answer.indices.first { near.answer[it] == 1 && near.cells[it] != LightUp.LAMP }
        for (dark in listOf(false, true)) StepScreen("light", game, dark, level = 12, save = json(near)).use { s -> s.wait(1400); val (x, y) = s.cell(near.n, gap); s.tap(x, y); s.wait(700); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(game).currentLevel) } }
        StepScreen("light", game, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1400); val (x, y) = s.cell(near.n, gap); s.tap(x, y); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("light", game, false, 1280, 800, 1f, level = 30).use { it.wait(1400); it.shot("desk") }
        StepScreen("light", game, true, 2340, 1080, 2.75f, level = 50).use { s -> s.wait(1400); s.key(Key.H); s.wait(700); s.shot("side") }
        StepScreen("light", game, false, 720, 1280, 2.1f, level = 102).use { it.wait(1400); it.shot("small") }
        StepScreen("light", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
