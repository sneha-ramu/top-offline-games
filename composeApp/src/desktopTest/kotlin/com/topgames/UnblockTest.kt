package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class UnblockTest {
    private fun valid(s: UnblockState) {
        val n = s.size; val seen = BooleanArray(n * n)
        for ((k, b) in Unblock.blocks(s).withIndex()) for (q in b.squares(s.cells[k], n)) { assertFalse(seen[q], "blocks overlap"); seen[q] = true }
        assertEquals(UnblockBlock(2, false, s.exitRow), Unblock.blocks(s)[0])
    }

    @Test fun everyBoardIsFreeableInParMovesAndComesQuickly() {
        repeat(3) { Unblock.new(80, it + 1) }
        var lastPar = 0.0
        for (level in listOf(1, 2, 5, 10, 20, 35, 50, 75, 100, 150, 200, 260)) {
            val runs = (0 until 8).map { k -> measureTimedValue { Unblock.new(level, levelSeed(level, 61) + k * 11) } }
            for ((s, _) in runs) { valid(s); val (par, _) = assertNotNull(Unblock.solve(s)); assertEquals(s.par, par, "level $level"); assertTrue(par >= 2) }
            val pars = runs.map { it.value.par }; val avg = pars.average()
            println("    L$level: par ${pars.min()}..${pars.max()} (avg ${"%.1f".format(avg)}), blocks ${runs.map { it.value.shapes.size }.average()}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}")
            if (level != 35) assertTrue(avg >= lastPar - 2.5, "levels should rise gently"); lastPar = avg
        }
        for (g in 0..3) { val runs = (0 until 6).map { k -> measureTimedValue { Unblock.new(1, 900 + k, true, g) } }; runs.forEach { valid(it.value); assertEquals(it.value.par, Unblock.solve(it.value)!!.first) }
            println("    grade ${Unblock.Grades[g]}: par ${runs.map { it.value.par }}, ${runs.map { it.duration.inWholeMilliseconds }.average().toInt()} ms, worst ${runs.maxOf { it.duration.inWholeMilliseconds }}") }
        assertEquals(Unblock.new(40, 7), Unblock.new(40, 7))
    }

    @Test fun hintsFreeTheRedBlockInParMoves() {
        val kinds = HashMap<String, Int>()
        for (level in (1..30) + listOf(50, 80, 120, 200)) {
            var s = Unblock.new(level, levelSeed(level, 61)); var steps = 0
            // Wander first, so hints must find their way back.
            val k = (1 until s.shapes.size).firstOrNull { Unblock.range(s, it).count() > 1 }
            if (k != null) s = Unblock.slide(s, k, Unblock.range(s, k).first { it != s.cells[k] })
            val need = Unblock.solve(s)!!.first
            while (!Unblock.solved(s)) {
                val h = assertNotNull(Unblock.hint(s)); assertTrue(h.words.length <= 80, h.words); kinds[h.words.take(22)] = (kinds[h.words.take(22)] ?: 0) + 1
                s = Unblock.follow(s, h); steps++; assertTrue(steps <= need)
            }
            assertEquals(need, steps)
        }
        println("    hints: " + kinds.entries.sortedByDescending { it.value }.joinToString { "${it.key}… ${it.value}" })
    }

    private fun json(s: UnblockState) = GameSaveJson.encodeToString(UnblockState.serializer(), s)
    /** The middle of square (x, y) of the tray, as fractions of a 1080 by 2340 screen. */
    private fun StepScreen.square(x: Float, y: Float, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Unblock board", w, h); val u = b.width / 6.92f; return (b.left + (.46f + x + .5f) * u) to (b.top + (.46f + y + .5f) * u * w / h) }
    private fun near(s0: UnblockState, left: Int): UnblockState { var s = s0; while (Unblock.solve(s)!!.first > left) s = Unblock.follow(s, Unblock.hint(s)!!); return s.copy(hints = 0) }

    @Test fun unblockOnScreen() {
        val g = GameCatalog500.byId("unblock_escape")!!
        for (dark in listOf(false, true)) { val level = if (dark) 90 else 12; val st = Unblock.new(level, levelSeed(level, 61)); StepScreen("unblock", g, dark, level = level).use { s ->
            s.wait(1400); s.shot("start")
            val h = Unblock.hint(st)!!; val k = h.at.first(); val b = Unblock.blocks(st)[k]
            fun sq(p: Float) = if (b.upright) s.square(b.lane.toFloat(), p) else s.square(p, b.lane.toFloat())
            val a = sq(st.cells[k].toFloat()); val z = sq(h.put.toFloat()); s.press(a.first, a.second); s.wait(60)
            for (i in 1..6) { s.move(a.first + (z.first - a.first) * i / 6, a.second + (z.second - a.second) * i / 6); s.wait(30) }
            s.shot("drag"); s.release(z.first, z.second); s.wait(500); s.shot("moved")
            assertEquals(1, Unblock.solve(st)!!.first - Unblock.solve(Unblock.slide(st, k, h.put))!!.first)
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(600); s.shot("hint_done") } }
        for ((level, dark) in listOf(150 to false, 230 to true)) StepScreen("unblock", g, dark, level = level).use { s -> s.wait(1400); s.shot("lv$level") }
        val last = near(Unblock.new(9, levelSeed(9, 61)), 1)
        for (dark in listOf(false, true)) StepScreen("unblock", g, dark, level = 9, save = json(last)).use { s ->
            s.wait(1300); val a = s.square(last.cells[0].toFloat(), 2f); val z = s.square(4f, 2f)
            s.press(a.first, a.second); s.wait(40); for (i in 1..5) { s.move(a.first + (z.first - a.first) * i / 5, a.second); s.wait(30) }; s.release(z.first, z.second)
            s.wait(330); s.shot("glide"); s.wait(700); s.shot("free"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(10, s.store.statsFor(g).currentLevel) } }
        StepScreen("unblock", g, false, level = 1, endless = true, save = json(last.copy(endless = true, done = 3))).use { s -> s.wait(1200); s.key(Key.H); s.wait(400); s.tap(.75f, .965f); s.wait(4200); s.until(3000) { false }; s.shot("next"); s.tap(.91f, .143f); s.wait(500); s.shot("options") }
        StepScreen("unblock", g, false, 1280, 800, 1f, level = 40).use { it.wait(1400); it.shot("desk") }
        StepScreen("unblock", g, true, 2340, 1080, 2.75f, level = 60).use { s -> s.wait(1400); s.key(Key.H); s.wait(600); s.shot("side") }
        StepScreen("unblock", g, false, 720, 1280, 2.1f, level = 70).use { it.wait(1400); it.shot("small") }
        StepScreen("unblock", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }

    @Test fun rulesUndoAndSaves() {
        val a = Unblock.new(30, 5); val k = (0 until a.shapes.size).first { Unblock.range(a, it).count() > 1 }; val r = Unblock.range(a, k)
        val to = r.first { it != a.cells[k] }; val s1 = Unblock.slide(a, k, to); assertEquals(1, s1.moves); assertEquals(to, s1.cells[k])
        assertSame(s1, Unblock.slide(s1, k, r.last + 1)); assertSame(s1, Unblock.slide(s1, k, s1.cells[k]))
        // Keys move a block one square at a time, but it stays one move.
        val other = r.firstOrNull { it != to && it != a.cells[k] }
        if (other != null) { val s2 = Unblock.slide(s1, k, other, join = true); assertEquals(1, s2.moves); assertEquals(a.cells, Unblock.undo(s2).cells) }
        val back = Unblock.undo(s1); assertEquals(a.cells, back.cells); assertEquals(0, back.moves); assertEquals(s1.cells, Unblock.redo(back).cells)
        assertEquals(a.start, Unblock.restart(s1).cells); assertEquals(0, Unblock.restart(s1).moves)
        val done = a.copy(cells = a.cells.toMutableList().also { it[0] = 4 }); assertTrue(Unblock.solved(done)); assertNull(Unblock.hint(done))
        assertEquals(3, Unblock.stars(a.copy(moves = a.par))); assertEquals(1, Unblock.stars(a.copy(moves = a.par * 3 + 5)))
        assertEquals(s1, GameSaveJson.decodeFromString(UnblockState.serializer(), GameSaveJson.encodeToString(UnblockState.serializer(), s1)))
    }
}

/** Where a board labelled [label] lies on a StepScreen of [w] by [h] pixels, as fractions of the screen. */
internal fun StepScreen.boardSpot(label: String, w: Int, h: Int): androidx.compose.ui.geometry.Rect {
    val f = StepScreen::class.java.getDeclaredField("scene").also { it.isAccessible = true }
    val r = (f.get(this) as androidx.compose.ui.ImageComposeScene).semanticsOwnersCompat(label)
    return androidx.compose.ui.geometry.Rect(r.left / w, r.top / h, r.right / w, r.bottom / h)
}
