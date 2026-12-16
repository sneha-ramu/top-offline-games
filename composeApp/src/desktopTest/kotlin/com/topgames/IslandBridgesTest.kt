package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class IslandBridgesTest {
    @Test fun everyBoardHasOneAnswerAndComesQuickly() {
        repeat(3) { IslandBridges.new(60, it + 1) }
        for (level in listOf(1, 8, 20, 35, 40, 60, 90, 101, 102)) {
            val hard = HashMap<Int, Int>(); val times = (1..8).map { k ->
                val (s, t) = measureTimedValue { IslandBridges.new(level, levelSeed(level, 61) + k * 7) }
                assertEquals(1, IslandBridges.answers(s), "level $level seed $k")
                assertTrue(IslandBridges.won(s.copy(bridges = s.answer)), "level $level answer breaks a rule"); assertTrue(s.need.all { it in 1..8 })
                val h = IslandBridges.hardest(s); hard[h] = (hard[h] ?: 0) + 1; t.inWholeMilliseconds
            }
            val s = IslandBridges.new(level, levelSeed(level, 61))
            println("    L$level ${s.w}x${s.h}: ${times.average().toInt()} ms, worst ${times.max()}, hardest $hard, islands ${s.islands.size}, doubles ${s.answer.count { it == 2 }}")
        }
        for (n in listOf(6, 8, 10, 11)) { val (s, t) = measureTimedValue { IslandBridges.new(1, 77 + n, true, n) }; assertEquals(1, IslandBridges.answers(s)); println("    endless $n: ${t.inWholeMilliseconds} ms") }
    }

    @Test fun hintsAlwaysLeadHome() {
        val kinds = HashMap<String, Int>()
        for (level in (1..25) + listOf(35, 40, 50, 61, 75, 88, 99, 101, 102)) {
            var s = IslandBridges.new(level, levelSeed(level, 61)); var steps = 0
            val off = s.answer.indexOfFirst { it == 0 }; if (off >= 0 && !IslandBridges.blocked(s, off)) s = IslandBridges.set(s, off, 1)
            while (!IslandBridges.won(s)) {
                val h = assertNotNull(IslandBridges.hint(s), "level $level stuck"); assertTrue(steps++ < 400); assertTrue(h.words.length <= 124, h.words)
                kinds[h.words.take(20)] = (kinds[h.words.take(20)] ?: 0) + 1
                val p = h.at.first(); if (!h.wrong) { assertTrue(h.put <= s.answer[p] && h.put > s.bridges[p], "level $level: ${h.words}") }
                s = IslandBridges.follow(s, h)
            }
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    @Test fun rulesUndoAndSaves() {
        val a = IslandBridges.new(10, 5); val p = a.answer.indexOfFirst { it > 0 }
        val b = IslandBridges.cycle(a, p); assertEquals(1, b.bridges[p]); assertEquals(2, IslandBridges.cycle(b, p).bridges[p]); assertEquals(0, IslandBridges.cycle(IslandBridges.cycle(b, p), p).bridges[p])
        assertEquals(a.bridges, IslandBridges.undo(b).bridges); assertEquals(b.bridges, IslandBridges.redo(IslandBridges.undo(b)).bridges)
        val m = IslandBridges.map(a); m.pairs.indices.firstOrNull { m.crossing[it].isNotEmpty() }?.let { q -> val c = IslandBridges.set(a, q, 1); assertSame(c, IslandBridges.set(c, m.crossing[q][0], 1)) }
        assertTrue(IslandBridges.won(a.copy(bridges = a.answer))); assertNull(IslandBridges.hint(a.copy(bridges = a.answer)))
        assertEquals(b, GameSaveJson.decodeFromString(IslandBridgesState.serializer(), GameSaveJson.encodeToString(IslandBridgesState.serializer(), b)))
    }

    private fun json(s: IslandBridgesState) = GameSaveJson.encodeToString(IslandBridgesState.serializer(), s)
    private fun built(s0: IslandBridgesState, left: Int): IslandBridgesState { var s = s0; while (s.answer.indices.count { s.bridges[it] != s.answer[it] } > left) s = IslandBridges.follow(s, IslandBridges.hint(s)!!); return s.copy(hints = 0) }

    @Test fun islesOnScreen() {
        val g = GameCatalog500.byId("island_bridges_hashi")!!
        for (dark in listOf(false, true)) { val level = if (dark) 40 else 3; StepScreen("isle", g, dark, level = level).use { s ->
            s.wait(1200); s.shot("start"); s.key(Key.H); s.wait(600); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(500); s.shot("built"); s.key(Key.H); s.wait(600); s.shot("hint2") } }
        for ((level, dark) in listOf(61 to false, 101 to true, 102 to false)) { val b = IslandBridges.new(level, levelSeed(level, 61)); StepScreen("isle", g, dark, level = level, save = json(built(b, b.answer.size / 2))).use { s -> s.wait(1200); s.shot("mid$level") } }
        val near = built(IslandBridges.new(14, levelSeed(14, 61)), 1)
        for (dark in listOf(false, true)) StepScreen("isle", g, dark, level = 14, save = json(near)).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(500); s.shot("wave"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(15, s.store.statsFor(g).currentLevel) } }
        StepScreen("isle", g, false, level = 1, endless = true, save = json(near.copy(endless = true, done = 4))).use { s -> s.wait(1100); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(5200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("isle", g, false, 1280, 800, 1f, level = 30).use { it.wait(1200); it.shot("desk") }
        StepScreen("isle", g, true, 2340, 1080, 2.75f, level = 50).use { it.wait(1200); it.shot("side") }
        StepScreen("isle", g, false, 720, 1280, 2.1f, level = 102).use { it.wait(1200); it.shot("small") }
        StepScreen("isle", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
