package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTimedValue

class OneLineTest {
    private val game get() = GameCatalog500.byId("slide_15")!!.copy(id = "one_line_draw", title = "One Line", subtitle = "Draw the whole picture in one stroke")

    private fun play(s: OneLineState, way: List<Int>): OneLineState { var x = s; for (d in way) { assertTrue(OneLine.canGo(x, d), "step to $d"); x = OneLine.go(x, d) }; return x }

    @Test fun everyDrawingCanBeDrawn() {
        val all = OneLine.Pictures + (1..90).map { OneLine.new(it, levelSeed(it, 163)) } + (0..3).flatMap { k -> (0..6).map { OneLine.endless(500 + k * 20 + it, k, it, 0) } }
        var slow = 0L
        for (s in all) {
            val (way, t) = measureTimedValue { OneLine.finish(s) }; slow = maxOf(slow, t.inWholeMilliseconds)
            assertNotNull(way, "level ${s.level} ${s.name}"); assertTrue(OneLine.solved(play(s, way)), "level ${s.level} ${s.name}")
            val spots = s.xs.indices.map { s.xs[it] to s.ys[it] }; assertEquals(spots.size, spots.toSet().size, "dots apart")
            assertTrue(s.a.indices.none { s.a[it] == s.b[it] })
        }
        println("    slowest answer ${slow} ms; plan: " + (1..40 step 3).joinToString { l -> OneLine.new(l, levelSeed(l, 163)).let { "L$l ${it.xs.size}d/${it.times.sum()}l/${it.times.count { t -> t > 1 }}x2/${it.way.count { w -> w == 1 }}>" } })
    }

    @Test fun rulesUndoAndSaves() {
        val s = OneLine.Pictures[0]
        assertTrue(OneLine.canGo(s, 2)); val a = OneLine.go(s, 0); assertFalse(OneLine.canGo(a, 0)); val b = OneLine.go(a, 1); assertEquals(listOf(0, 1), b.path)
        assertFalse(OneLine.canGo(b, 0), "a line is drawn once"); val c = OneLine.go(OneLine.go(b, 2), 0); assertTrue(OneLine.solved(c))
        assertEquals(b, OneLine.undo(OneLine.go(b, 2)).copy(ahead = emptyList())); assertEquals(listOf(0, 1, 2), OneLine.redo(OneLine.undo(OneLine.go(b, 2))).path)
        // Double and one-way lines.
        val d = OneLine.new(40, 7); assertTrue(d.times.any { it == 2 } && d.way.any { it == 1 })
        val one = d.a.indices.first { d.way[it] == 1 }; val back = OneLine.go(OneLine.restart(d), d.b[one]); assertFalse(OneLine.canGo(back, d.a[one]), "one way only")
        val dbl = d.a.indices.first { d.times[it] == 2 }; var e = OneLine.go(OneLine.go(OneLine.restart(d), d.a[dbl]), d.b[dbl]); if (d.way[dbl] == 0) { assertTrue(OneLine.canGo(e, d.a[dbl]), "a double line goes twice"); e = OneLine.go(e, d.a[dbl]); assertFalse(OneLine.canGo(e, d.b[dbl])) }
        assertEquals(c, GameSaveJson.decodeFromString(OneLineState.serializer(), GameSaveJson.encodeToString(OneLineState.serializer(), c)))
    }

    @Test fun hintsFinishAndAWrongTurnIsOwnedUp() {
        val rng = Random(5); var wrong = 0
        for (level in listOf(2, 4, 6, 9, 12, 18, 25, 33, 47, 60)) {
            var s = OneLine.new(level, levelSeed(level, 163))
            // Wander until stuck, then let the hints lead back and on.
            while (OneLine.ways(s).isNotEmpty() && !OneLine.solved(s)) s = OneLine.go(s, OneLine.ways(s).let { it[rng.nextInt(it.size)] })
            var k = 0
            while (!OneLine.solved(s)) {
                val h = assertNotNull(OneLine.hint(s)); assertTrue(h.words.length <= 90)
                s = if (h.wrong) { wrong++; OneLine.undo(s) } else { if (s.path.isEmpty()) s = OneLine.go(s, h.at.first()); OneLine.go(s, h.put) }
                assertTrue(k++ < 400, "level $level")
            }
        }
        println("    wrong-way hints owned up $wrong times")
    }

    private fun json(s: OneLineState) = GameSaveJson.encodeToString(OneLineState.serializer(), s)
    private fun StepScreen.dot(s: OneLineState, i: Int, w: Int = 1080, h: Int = 2340): Pair<Float, Float> {
        val b = boardSpot("Drawing board", w, h); val bw = b.width * w; val bh = b.height * h
        val x0 = s.xs.min() / 10f; val x1 = s.xs.max() / 10f; val y0 = s.ys.min() / 10f; val y1 = s.ys.max() / 10f
        val u = minOf(bw / (x1 - x0 + 1.3f), bh / (y1 - y0 + 1.3f)).coerceAtMost(bw * .34f)
        val px = bw / 2 - (x0 + x1) / 2 * u + s.xs[i] / 10f * u; val py = bh / 2 - (y0 + y1) / 2 * u + s.ys[i] / 10f * u
        return (b.left + px / w) to (b.top + py / h)
    }
    private fun StepScreen.stroke(s: OneLineState, way: List<Int>, shotAt: Int = -1, name: String = "") {
        val p0 = dot(s, way[0]); press(p0.first, p0.second); wait(40)
        for (k in 1 until way.size) { val a = dot(s, way[k - 1]); val b = dot(s, way[k]); for (j in 1..4) { move(a.first + (b.first - a.first) * j / 4f, a.second + (b.second - a.second) * j / 4f); wait(30) }; if (k == shotAt) { wait(150); shot(name) } }
        val e = dot(s, way.last()); release(e.first, e.second)
    }

    @Test fun drawingOnScreen() {
        val g = game
        for (dark in listOf(false, true)) { val level = if (dark) 16 else 4; StepScreen("oneline", g, dark, level = level).use { s ->
            val st = OneLine.new(level, levelSeed(level, 163)); val way = OneLine.finish(st)!!
            s.wait(900); s.shot("banner"); s.wait(4000); s.shot("start")
            s.stroke(st, way.take(4), 3, "drawing"); s.wait(400); s.shot("drawn")
            // Slide back along the last line to take it away, then carry on after lifting.
            val a = s.dot(st, way[3]); val b = s.dot(st, way[2]); s.press(a.first, a.second); s.wait(40); for (j in 1..4) { s.move(a.first + (b.first - a.first) * j / 4f, a.second + (b.second - a.second) * j / 4f); s.wait(30) }; s.release(b.first, b.second); s.wait(300); s.shot("backed")
            s.key(Key.H); s.wait(900); s.shot("hint"); s.tap(.75f, .965f); s.wait(500); s.shot("followed") } }
        for ((level, dark) in listOf(1 to false, 3 to false, 5 to true, 8 to false, 14 to false, 22 to true, 30 to false, 45 to false)) StepScreen("oneline", g, dark, level = level).use { s -> s.wait(5000); s.shot("lv$level") }
        for (dark in listOf(false, true)) {
            val st = OneLine.new(5, 1); val way = OneLine.finish(st)!!
            StepScreen("oneline", g, dark, level = 5, save = json(st.copy(path = way.dropLast(1)))).use { s ->
                s.wait(4600); s.shot("near"); s.stroke(st, way.takeLast(2)); s.wait(300); s.shot("win"); s.wait(800); s.shot("win2"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(6, s.store.statsFor(g).currentLevel) } }
        }
        run {
            val st = OneLine.new(12, levelSeed(12, 163)); var x = st; val rng = Random(1); while (OneLine.ways(x).isNotEmpty() && !OneLine.solved(x)) x = OneLine.go(x, OneLine.ways(x).let { it[rng.nextInt(it.size)] })
            if (!OneLine.solved(x)) StepScreen("oneline", g, false, level = 12, save = json(x)).use { s -> s.wait(5000); s.shot("stuck"); s.key(Key.H); s.wait(900); s.shot("stuckhint") }
        }
        StepScreen("oneline", g, false, level = 1, endless = true).use { s -> s.wait(4500); s.shot("endless"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("oneline", g, false, 1280, 800, 1f, level = 19).use { it.wait(4800); it.shot("desk") }
        StepScreen("oneline", g, true, 2340, 1080, 2.75f, level = 27).use { s -> s.wait(4800); s.key(Key.H); s.wait(900); s.shot("side") }
        StepScreen("oneline", g, false, 720, 1280, 2.1f, level = 9).use { it.wait(4800); it.shot("small") }
        StepScreen("oneline", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
