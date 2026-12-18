package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTimedValue

class CubeTwistTest {
    private val game get() = GameCatalog500.byId("slide_15")!!.copy(id = "cube_twist_3d", title = "Cube Twist", subtitle = "Turn the layers until each side is one colour")

    @Test fun turnsAreRealCubeTurns() {
        for (n in 2..4) {
            val sh = CubeTwist.shape(n); assertEquals(6 * n * n, sh.slots.size)
            val solved = CubeTwist.solvedCells(n); assertTrue(CubeTwist.solved(n, solved))
            for (code in 0 until 3 * n * 2) {
                // Each perm moves stickers one to one; four quarter turns, or a turn and its opposite, change nothing.
                assertEquals(sh.slots.size, sh.perms[code].toSet().size)
                var c = solved; repeat(4) { c = CubeTwist.apply(n, c, code) }; assertEquals(solved, c)
                assertEquals(solved, CubeTwist.apply(n, CubeTwist.apply(n, solved, code), CubeTwist.inverse(code)))
                val (axis, layer, _) = CubeTwist.split(n, code); val once = CubeTwist.apply(n, solved, code)
                // A middle layer of a 3 by 3 or 4 by 4 leaves four sides mixed; an outer layer leaves its own side whole.
                assertFalse(CubeTwist.solved(n, once)); if (layer == 0 || layer == n - 1) { val f = CubeTwist.Normals.indexOfFirst { it[axis] == (if (layer == 0) -1 else 1) }; val per = n * n; assertTrue((0 until per).all { once[f * per + it] == f }) }
            }
            // A clean turn of the whole cube (every layer of one axis the same way) leaves every side one colour.
            var c = solved; for (l in 0 until n) c = CubeTwist.apply(n, c, CubeTwist.code(n, 1, l, 1)); assertTrue(CubeTwist.solved(n, c)); assertNotEquals(solved, c)
        }
    }

    @Test fun levelsMixGentlyAndHintsAlwaysFinish() {
        for (level in listOf(1, 2, 3, 4, 5, 6, 7, 10, 15, 20, 24, 25, 26, 40, 48, 77)) {
            val (s, t) = measureTimedValue { CubeTwist.new(level, levelSeed(level, 127)) }
            assertFalse(CubeTwist.solved(s)); var x = s; var k = 0; var hintMs = 0L
            while (!CubeTwist.solved(x)) { val (h, ht) = measureTimedValue { CubeTwist.hint(x) }; hintMs = maxOf(hintMs, ht.inWholeMilliseconds); x = CubeTwist.twist(x, assertNotNull(h).put); assertTrue(k++ < 200, "level $level") }
            if (s.scramble.size <= 3) assertEquals(s.scramble.size, k, "a short mix is undone in as many turns at level $level")
            println("    L$level ${s.n}x${s.n} mixed ${s.scramble.size}: hints solved it in $k turns, slowest hint $hintMs ms, made in ${t.inWholeMilliseconds} ms")
        }
        // A player who wanders off for a while is still brought home by the hints.
        val rng = Random(2)
        for (n in 2..4) repeat(4) { var s = CubeTwist.endless(50 + n * 10 + it, n - 2, 0, 0); repeat(15) { s = CubeTwist.twist(s, rng.nextInt(3 * n * 2)) }; if (it % 2 == 0) { s = CubeTwist.undo(s); s = CubeTwist.undo(s); s = CubeTwist.redo(s) }
            var k = 0; while (!CubeTwist.solved(s)) { s = CubeTwist.twist(s, CubeTwist.hint(s)!!.put); assertTrue(k++ < 200) } }
    }

    @Test fun undoRedoAndSaves() {
        val a = CubeTwist.new(4, 9); val c1 = CubeTwist.code(3, 0, 0, 1); val c2 = CubeTwist.code(3, 2, 2, -1)
        val b = CubeTwist.twist(CubeTwist.twist(a, c1), c2); assertEquals(listOf(c1, c2), b.twists)
        val u = CubeTwist.undo(b); assertEquals(listOf(c1), u.twists); assertEquals(CubeTwist.twist(a, c1).cells, u.cells); assertEquals(b.cells, CubeTwist.redo(u).cells)
        assertEquals(a.cells, CubeTwist.twist(CubeTwist.twist(a, c1), CubeTwist.inverse(c1)).cells); assertTrue(CubeTwist.twist(CubeTwist.twist(a, c1), CubeTwist.inverse(c1)).twists.isEmpty())
        assertEquals(a.start, CubeTwist.restart(b).cells)
        assertEquals(b, GameSaveJson.decodeFromString(CubeTwistState.serializer(), GameSaveJson.encodeToString(CubeTwistState.serializer(), b)))
    }

    private fun json(s: CubeTwistState) = GameSaveJson.encodeToString(CubeTwistState.serializer(), s)
    private fun StepScreen.spot(fx: Float, fy: Float, w: Int = 1080, h: Int = 2340): Pair<Float, Float> { val b = boardSpot("Colour cube", w, h); return (b.left + b.width * fx) to (b.top + b.height * fy) }

    @Test fun cubeOnScreen() {
        val g = game
        for (dark in listOf(false, true)) { val level = if (dark) 13 else 5; StepScreen("cube", g, dark, level = level).use { s ->
            s.wait(900); s.shot("banner"); s.wait(4000); s.shot("start")
            // Swipe across the front side's top row, then drag beside the cube to look round.
            val a = s.spot(.56f, .5f); val b = s.spot(.36f, .53f); s.press(a.first, a.second); s.wait(30); s.move((a.first * 2 + b.first) / 3, (a.second * 2 + b.second) / 3); s.wait(40); s.move((a.first + b.first * 2) / 3, (a.second + b.second * 2) / 3); s.wait(60); s.shot("turning")
            s.move(b.first, b.second); s.wait(40); s.release(b.first, b.second); s.wait(100); s.shot("settling"); s.wait(700); s.shot("turned")
            val c = s.spot(.06f, .2f); s.press(c.first, c.second); s.wait(30); s.move(c.first + .12f, c.second + .02f); s.wait(40); s.move(c.first + .25f, c.second + .03f); s.wait(40); s.release(c.first + .25f, c.second + .03f); s.wait(200); s.shot("looked")
            s.key(Key.U); s.wait(700); s.key(Key.H); s.wait(1100); s.shot("hint"); s.tap(.75f, .965f); s.wait(900); s.shot("followed") } }
        for ((level, dark) in listOf(1 to false, 8 to false, 24 to true, 28 to false)) StepScreen("cube", g, dark, level = level).use { s -> s.wait(5000); s.shot("lv$level") }
        val one = CubeTwist.new(4, levelSeed(4, 127))
        for (dark in listOf(false, true)) StepScreen("cube", g, dark, level = 4, save = json(one.copy(seconds = 33))).use { s ->
            s.wait(4800); s.shot("near"); s.key(Key.H); s.wait(1000); s.tap(.75f, .965f); s.wait(350); s.shot("win"); s.wait(800); s.shot("win2"); if (!dark) { s.wait(2600); s.shot("won"); assertEquals(5, s.store.statsFor(g).currentLevel) } }
        StepScreen("cube", g, false, level = 7).use { s -> s.wait(4800); s.key(Key.M); s.wait(700); s.shot("method") }
        StepScreen("cube", g, false, level = 1, endless = true, save = json(CubeTwist.new(1, 3, true, 3, 1, 2, 60))).use { s ->
            s.wait(4500); s.shot("endless"); s.key(Key.H); s.wait(900); s.tap(.75f, .965f); s.wait(5000); s.shot("next"); s.tap(.91f, .143f); s.wait(600); s.shot("options") }
        StepScreen("cube", g, false, 1280, 800, 1f, level = 30).use { it.wait(4800); it.shot("desk") }
        StepScreen("cube", g, true, 2340, 1080, 2.75f, level = 33).use { s -> s.wait(4800); s.key(Key.H); s.wait(1100); s.shot("side") }
        StepScreen("cube", g, false, 720, 1280, 2.1f, level = 20).use { it.wait(4800); it.shot("small") }
        StepScreen("cube", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
