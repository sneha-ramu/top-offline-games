package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class TangramTest {
    private val game get() = GameCatalog500.byId("slide_15")!!.copy(id = "tangram_shapes", title = "Tangram", subtitle = "Lay seven pieces into the shadow")

    private fun solve(s: TangramState): TangramState { var x = s; for ((p, part) in Tangram.answer(s)) { val q = Tangram.poseFor(Tangram.Kind[p], part); x = Tangram.move(x, p, q[0] / 1000f, q[1] / 1000f, q[2], q[3] == 1) }; return x }
    private fun box(s: TangramState) = Tangram.target(s).flatMap { it.pts }

    @Test fun everyPictureAndShapeCanBeMade() {
        for (f in 0 until Tangram.Pictures) for (m in listOf(false, true)) {
            val s = Tangram.new(1, 3, figure = f, mirror = m); assertFalse(Tangram.solved(s), Tangram.Figures[f].name)
            val done = solve(s); assertTrue(Tangram.solved(done), "${Tangram.Figures[f].name} $m"); assertEquals(s.use.size, Tangram.placed(done))
            val b = box(s); assertTrue(b.all { it.first in .4f..Tangram.W - .4f && it.second in .4f..Tangram.TRAY - .3f }, "${Tangram.Figures[f].name} fits the card: $b")
        }
        for (seed in 1..40) {
            val s = Tangram.new(1, seed, figure = -1); assertEquals(28, s.shape.size); assertTrue(Tangram.solved(solve(s)), "made-up $seed")
            assertTrue(box(s).all { it.first in .4f..Tangram.W - .4f && it.second in .4f..Tangram.TRAY - .3f }, "made-up $seed fits")
        }
        for (level in 1..60) { val s = Tangram.new(level, levelSeed(level, 131)); assertTrue(Tangram.solved(solve(s)), "level $level") }
        println("    plan: " + (1..20).joinToString { l -> Tangram.plan(l).let { (f, m) -> if (f < 0) "made" else Tangram.Figures[f].name + if (m) " (m)" else "" } })
    }

    @Test fun piecesStartInTheTrayApart() {
        for (level in 1..40) {
            val s = Tangram.new(level, levelSeed(level, 131))
            val all = s.use.map { Tangram.corners(s, it) }
            for (c in all) assertTrue(c.all { it.second > Tangram.TRAY && it.second < Tangram.H - .2f && it.first > .2f && it.first < Tangram.W - .2f }, "level $level tray $c")
            for (i in all.indices) for (j in i + 1 until all.size) {
                val a = all[i]; val b = all[j]
                assertTrue(a.maxOf { it.first } <= b.minOf { it.first } + .01f || b.maxOf { it.first } <= a.minOf { it.first } + .01f || a.maxOf { it.second } <= b.minOf { it.second } + .01f || b.maxOf { it.second } <= a.minOf { it.second } + .01f, "level $level pieces $i $j apart")
            }
        }
    }

    @Test fun hintsFinishEvenAfterAMess() {
        val rng = Random(7)
        for (level in listOf(1, 3, 4, 5, 9, 12, 15, 22)) {
            var s = Tangram.new(level, levelSeed(level, 131))
            // Throw some pieces onto the card any old way first.
            repeat(5) { val p = s.use[rng.nextInt(s.use.size)]; s = Tangram.move(s, p, 2f + rng.nextFloat() * 6f, 1.5f + rng.nextFloat() * 5f, rng.nextInt(8), rng.nextBoolean()) }
            var k = 0
            while (!Tangram.solved(s)) { val h = assertNotNull(Tangram.hint(s)); assertFalse(h.wrong); val p = h.at.first(); val q = Tangram.poseFor(Tangram.Kind[p], Tangram.target(s)[h.put]); s = Tangram.move(s, p, q[0] / 1000f, q[1] / 1000f, q[2], q[3] == 1); assertTrue(k++ <= 7, "level $level") }
            assertNull(Tangram.hint(s))
        }
    }

    @Test fun snapUndoAndSaves() {
        val s = Tangram.new(4, 1); val (p, part) = Tangram.answer(s).entries.first(); val q = Tangram.poseFor(Tangram.Kind[p], part)
        val (x, y) = Tangram.snap(s, p, q[0] / 1000f + .2f, q[1] / 1000f - .15f, q[2], q[3] == 1)
        assertEquals(q[0] / 1000f, x, .01f); assertEquals(q[1] / 1000f, y, .01f)
        val far = Tangram.snap(s, p, 5.03f, 6.61f, q[2], q[3] == 1); assertTrue(far.first in 4.5f..5.5f)
        val a = Tangram.move(s, p, x, y, q[2], q[3] == 1); assertTrue(Tangram.inPlace(a, p))
        val b = Tangram.move(a, p, x, y, (q[2] + 1) % 8, q[3] == 1); assertFalse(Tangram.inPlace(b, p))
        assertEquals(a.cells, Tangram.undo(b).cells); assertEquals(b.cells, Tangram.redo(Tangram.undo(b)).cells); assertEquals(s.start, Tangram.restart(b).cells)
        assertEquals(b, GameSaveJson.decodeFromString(TangramState.serializer(), GameSaveJson.encodeToString(TangramState.serializer(), b)))
    }

    private fun json(s: TangramState) = GameSaveJson.encodeToString(TangramState.serializer(), s)
    private fun StepScreen.spotOf(x: Float, y: Float, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Tangram table", w, h); return (b.left + b.width * x / Tangram.W) to (b.top + b.height * y / Tangram.H) }
    private fun StepScreen.drag(from: Pair<Float, Float>, to: Pair<Float, Float>, shot: String? = null) {
        press(from.first, from.second); wait(40)
        for (k in 1..6) { move(from.first + (to.first - from.first) * k / 6f, from.second + (to.second - from.second) * k / 6f); wait(30) }
        if (shot != null) shot(shot); wait(160); release(to.first, to.second)
    }

    @Test fun piecesOnScreen() {
        val g = game
        for (dark in listOf(false, true)) { val level = if (dark) 7 else 4; StepScreen("tangram", g, dark, level = level).use { s ->
            val st = Tangram.new(level, levelSeed(level, 131))
            s.wait(900); s.shot("banner"); s.wait(4000); s.shot("start")
            // Drag a big triangle onto its place in the shadow, then tap a piece to turn it.
            val (p, part) = Tangram.answer(st).entries.first { Tangram.Kind[it.key] == 0 }; val q = Tangram.poseFor(0, part); val from = Tangram.pose(st, p)
            s.drag(s.spotOf(from[0] / 1000f, from[1] / 1000f), s.spotOf(q[0] / 1000f + .15f, q[1] / 1000f + .1f), "dragging"); s.wait(500); s.shot("dropped")
            val sq = st.use.first { Tangram.Kind[it] == 3 }; val sp = Tangram.pose(st, sq); val t = s.spotOf(sp[0] / 1000f, sp[1] / 1000f); s.tap(t.first, t.second); s.wait(120); s.shot("turning"); s.wait(600)
            s.key(Key.H); s.wait(700); s.shot("hint"); s.tap(.75f, .965f); s.wait(800); s.shot("followed") } }
        for ((level, dark) in listOf(1 to false, 2 to false, 3 to true, 6 to false, 8 to true, 9 to false, 10 to false, 12 to true)) StepScreen("tangram", g, dark, level = level).use { s -> s.wait(5000); s.shot("lv$level") }
        for (dark in listOf(false, true)) {
            val st = Tangram.new(9, levelSeed(9, 131)); var near = st; val ans = Tangram.answer(st).entries.toList()
            for ((p, part) in ans.dropLast(1)) { val q = Tangram.poseFor(Tangram.Kind[p], part); near = Tangram.move(near, p, q[0] / 1000f, q[1] / 1000f, q[2], q[3] == 1) }
            StepScreen("tangram", g, dark, level = 9, save = json(near)).use { s ->
                s.wait(4800); s.shot("near"); val (p, part) = ans.last(); val q = Tangram.poseFor(Tangram.Kind[p], part); val f = Tangram.pose(near, p)
                s.drag(s.spotOf(f[0] / 1000f, f[1] / 1000f), s.spotOf(q[0] / 1000f, q[1] / 1000f)); s.wait(300); s.shot("win"); s.wait(900); s.shot("win2")
                if (!dark) { s.wait(2600); s.shot("won"); assertEquals(10, s.store.statsFor(g).currentLevel) } }
        }
        StepScreen("tangram", g, false, level = 1, endless = true, save = json(Tangram.new(1, 4, true, -1))).use { s ->
            s.wait(4500); s.shot("endless"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("tangram", g, false, 1280, 800, 1f, level = 11).use { it.wait(4800); it.shot("desk") }
        StepScreen("tangram", g, true, 2340, 1080, 2.75f, level = 13).use { s -> s.wait(4800); s.key(Key.H); s.wait(700); s.shot("side") }
        StepScreen("tangram", g, false, 720, 1280, 2.1f, level = 5).use { it.wait(4800); it.shot("small") }
        StepScreen("tangram", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
