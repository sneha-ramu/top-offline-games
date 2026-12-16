package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class FlowTest {
    /** A slow and simple second opinion on the counting: tries every way. */
    private fun slowCount(n: Int, ends: Map<Int, Int>): Int {
        val own = IntArray(n * n); ends.forEach { (i, c) -> own[i] = c }; val starts = ends.entries.groupBy { it.value }.mapValues { it.value[0].key to it.value[1].key }; var found = 0
        fun go(c: Int, at: Int) { if (found > 1) return; if (at == starts[c]!!.second) { if (c == starts.size) { if (own.all { it != 0 }) found++ } else go(c + 1, starts[c + 1]!!.first); return }
            for (j in Flow.near(n, at)) if (own[j] == 0) { own[j] = c; go(c, j); own[j] = 0 } else if (j == starts[c]!!.second) go(c, j) }
        go(1, starts[1]!!.first); return found
    }
    @Test fun everyBoardHasOneAnswer() {
        repeat(6) { Flow.new(1, it + 1, size = 8) }
        for (n in 5..10) { val times = (1..15).map { seed -> val (s, t) = measureTimedValue { Flow.new(1, seed, size = n) }
            assertEquals((0 until n * n).toSet(), s.answer.flatten().toSet()); assertEquals(n * n, s.answer.sumOf { it.size }); for (p in s.answer) { assertTrue(p.size >= 3); for ((a, b) in p.zipWithNext()) assertTrue(b in Flow.near(n, a)) }
            assertEquals(1, Flow.count(n, Flow.ends(s.answer))); if (n == 5) assertEquals(1, slowCount(n, Flow.ends(s.answer))); t.inWholeMilliseconds }; println("    $n by $n: ${times.average().toInt()} ms, worst ${times.max()}") }
        assertEquals(2, Flow.count(5, mapOf(0 to 1, 4 to 1, 5 to 2, 24 to 2)).coerceAtMost(2).let { if (it == slowCount(5, mapOf(0 to 1, 4 to 1, 5 to 2, 24 to 2))) 2 else -1 })
    }
    @Test fun hintsLeadHome() {
        for (level in (1..60) + listOf(90, 91, 92)) { var s = Flow.new(level, levelSeed(level, 57)); var n = 0; val before = s; while (!Flow.won(s)) { val h = assertNotNull(Flow.hint(s)); assertFalse(h.wrong); assertTrue(h.words.length <= 110, h.words); s = Flow.follow(s, h); assertTrue(n++ < 200, "level $level") }; assertTrue(s.lines.all { it.isNotEmpty() }); assertEquals(before.answer.map { it.toSet() }, s.lines.map { it.toSet() }) }
    }
    @Test fun drawingUndoAndSaves() {
        val s = Flow.new(1, 3); val a = s.answer[0]; val (c, l0) = Flow.begin(s, a.first())!!; assertEquals(0, c); var l = l0; for (i in a.drop(1)) l = Flow.extend(s, s.lines, l, 0, i); val one = Flow.commit(s, l); assertTrue(one.joined(0)); assertEquals(a, one.lines[0])
        // Crossing a pipe cuts it, and going back mends it.
        val b = s.answer.indices.drop(1).firstNotNullOfOrNull { k -> s.answer[k].withIndex().firstOrNull { (j, v) -> j in 1 until s.answer[k].size - 1 && Flow.near(5, v).any { it in a.drop(1).dropLast(1) } }?.let { k to it.index } }
        if (b != null) { val (k, j) = b; val (_, m0) = Flow.begin(one, s.answer[k].first())!!; var m = m0; for (i in s.answer[k].subList(1, j + 1)) m = Flow.extend(one, one.lines, m, k, i); val cross = Flow.near(5, s.answer[k][j]).first { it in a.drop(1).dropLast(1) }; val cut = Flow.extend(one, one.lines, m, k, cross); assertTrue(cut[0].size < a.size); assertEquals(a, Flow.extend(one, one.lines, cut, k, s.answer[k][j])[0]) }
        assertEquals(s.lines, Flow.undo(one).lines); assertEquals(one.lines, Flow.redo(Flow.undo(one)).lines)
        assertEquals(one, GameSaveJson.decodeFromString(FlowState.serializer(), GameSaveJson.encodeToString(FlowState.serializer(), one)))
    }

    private fun json(s: FlowState) = GameSaveJson.encodeToString(FlowState.serializer(), s)
    private fun at(i: Int, n: Int) = (.0305f + (i % n + .5f) / n * .939f) to (.5125f + ((i / n + .5f) / n - .5f) * .939f * 1080f / 2340f)
    @Test fun flowOnScreen() {
        val g = GameCatalog500.byId("color_flow")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 2; val st = Flow.new(level, levelSeed(level, 57)); StepScreen("flow", g, dark, level = level).use { s -> s.until { s.wait(50); true }; s.wait(1000); s.shot("start")
            s.draw(st.answer[0].map { at(it, st.n) }) { s.shot("draw") }; s.wait(300); s.shot("joined"); s.tap(.70f, .955f); s.wait(700); s.shot("hint") } }
        for (level in listOf(6, 40, 79)) { var mid = Flow.new(level, levelSeed(level, 57)); mid = mid.copy(lines = mid.answer.mapIndexed { c, a -> if (c % 2 == 0) a else if (c % 3 == 0) a.take(3) else emptyList() }); StepScreen("flow", g, level == 40, level = level, save = json(mid)).use { s -> s.wait(1000); s.shot("mid$level") } }
        val near = Flow.new(20, levelSeed(20, 57)).let { it.copy(lines = it.answer.mapIndexed { c, a -> if (c == 1) emptyList() else a }) }
        for (dark in listOf(false, true)) StepScreen("flow", g, dark, level = 20, save = json(near)).use { s -> s.wait(1000); s.draw(near.answer[1].map { at(it, near.n) }); s.wait(700); s.shot("light"); s.wait(500); s.shot("light2"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(21, s.store.statsFor(g).currentLevel) } }
        StepScreen("flow", g, false, level = 20, endless = true, save = json(near.copy(endless = true, done = 2))).use { s -> s.wait(1000); s.draw(near.answer[1].map { at(it, near.n) }); s.wait(3800); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("flow", g, false, 1280, 800, 1f, level = 20, save = json(near)).use { s -> s.wait(900); s.shot("desk") }
        StepScreen("flow", g, true, 2340, 1080, 2.75f, level = 20, save = json(near)).use { s -> s.wait(900); s.shot("side") }
        StepScreen("flow", g, false, 720, 1280, 2.1f, level = 79).use { s -> s.wait(900); s.until(1500) { false }; s.shot("small") }
        StepScreen("flow", g, false, guide = true).use { s -> for (p in 0..2) { s.wait(1500); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
