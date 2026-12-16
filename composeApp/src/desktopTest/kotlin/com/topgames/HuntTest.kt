package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class HuntTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "number_grid_sprint", title = "Number Hunt", subtitle = "Find the numbers in order. Make 24")
    private fun json(s: HuntState) = GameSaveJson.encodeToString(HuntState.serializer(), s)
    private fun f(n: Int) = HuntFrac(n.toLong())

    @Test fun fractionsAndSolver() {
        assertEquals(f(8), (f(8) / f(3))!! * f(3)); assertEquals(HuntFrac(1, 3), (f(1) / f(3))); assertNull(f(5) / f(0)); assertEquals(HuntFrac(-1, 2), f(1) / f(-2))
        // The classic hard ones need fractions.
        assertNotNull(Hunt.solve(listOf(3, 3, 8, 8).map(::f))); assertNotNull(Hunt.solve(listOf(1, 5, 5, 5).map(::f)))
        assertNull(Hunt.solve(listOf(1, 1, 1, 1).map(::f))); assertNull(Hunt.solve(listOf(1, 1, 1, 2).map(::f)))
        // Every step of every answer is real arithmetic that ends at 24.
        for (seed in 1..300) for (level in listOf(3, 12)) {
            val d = Hunt.dealFor(seed, 0, level, false); assertEquals(4, d.size); assertTrue(d.all { it in 1..(if (level < 9) 9 else 13) })
            var nums = d.map(::f); val sol = Hunt.solve(nums)!!
            for (st in sol) { assertEquals(st.result, Hunt.apply(st.a, st.op, st.b)); val i = nums.indexOf(st.a); var rest = nums.toMutableList(); rest.removeAt(i); val j = rest.indexOf(st.b); assertTrue(j >= 0); rest.removeAt(j); nums = rest + st.result }
            assertEquals(listOf(Hunt.Target), nums)
        }
    }

    private fun play(start: HuntState): HuntState { var s = start; for (st in Hunt.solve(s.nums)!!) { val i = s.nums.indexOf(st.a); val j = s.nums.withIndex().first { (k, v) -> k != i && v == st.b }.index; s = Hunt.join(s, i, st.op, j)!! }; return s }

    @Test fun levelsPlayThrough() {
        assertTrue(Hunt.isMake24(3) && !Hunt.isMake24(4))
        val sizes = (1..40).filter { !Hunt.isMake24(it) }.map { Hunt.gridFor(it) }
        assertEquals(3, sizes.first().first); assertEquals(7, sizes.last().first); assertTrue(sizes.any { it.second } && sizes.any { it.third })
        assertTrue(sizes.zipWithNext().all { (a, b) -> b.first >= a.first })
        assertTrue(sizes.none { it.second && it.first > 5 }, "letters only up to 25")
        // A grid: any cell may be tapped, misses count, the order is kept, counting down works.
        for (level in listOf(1, 5, 7, 11, 20)) {
            var s = Hunt.new(level); if (s.mode != 0) continue; val r = Random(level)
            while (!Hunt.gridDone(s)) { s = Hunt.tick(s, 900); if (r.nextInt(8) == 0) s = Hunt.tapCell(s, s.cells.indexOfFirst { it != Hunt.wanted(s) }); s = Hunt.tapCell(s, s.cells.indexOf(Hunt.wanted(s))) }
            assertTrue(Hunt.levelDone(s)); assertTrue(Hunt.gridScore(s) > 0); println("    level $level: ${s.size}x${s.size}${if (s.letters) " letters" else ""}${if (s.reverse) " down" else ""}, ${s.misses} misses, stars ${Hunt.gridStars(s)}")
        }
        // Make 24: join, undo, start over, nought refused, hint, three deals.
        var m = Hunt.new(3); assertEquals(1, m.mode)
        val z = m.copy(nums = listOf(f(3), HuntFrac(0), f(8), f(1))); assertNull(Hunt.join(z, 0, 3, 1))
        val bad = Hunt.join(Hunt.join(Hunt.join(m, 0, 0, 1)!!, 0, 0, 1)!!, 0, 0, 1)!!
        if (!Hunt.made24(bad)) { assertTrue(Hunt.stuck(bad)); assertEquals(m.nums, Hunt.restart(bad).nums); assertEquals(2, Hunt.undo(bad).nums.size) }
        repeat(3) { assertNotNull(Hunt.hint(m)); m = play(Hunt.useHint(m)); assertTrue(Hunt.made24(m)); m = Hunt.afterDeal(m) }
        assertTrue(Hunt.levelDone(m)); assertEquals(150, m.score)
        assertEquals(m, GameSaveJson.decodeFromString(HuntState.serializer(), json(m)))
        var e = Hunt.endless(4, 1); repeat(20) { e = Hunt.afterDeal(play(e)) }
        assertEquals(20, e.solved); assertFalse(Hunt.levelDone(e))
    }

    @Test fun huntOnScreen() {
        val g = game
        for (dark in listOf(false, true)) StepScreen("hunt", g, dark, level = if (dark) 11 else 1).use { s -> s.wait(1200); s.shot("start") }
        var mid = Hunt.new(5); repeat(9) { mid = Hunt.tapCell(mid, mid.cells.indexOf(Hunt.wanted(mid))) }; mid = mid.copy(elapsed = 8300, misses = 1)
        StepScreen("hunt", g, false, level = 5, save = json(mid)).use { s -> s.wait(900); s.shot("mid") }
        val letters = (1..40).first { !Hunt.isMake24(it) && Hunt.gridFor(it).second }; val down = (1..40).first { !Hunt.isMake24(it) && Hunt.gridFor(it).third }
        StepScreen("hunt", g, true, level = letters).use { s -> s.wait(1200); s.shot("letters") }
        StepScreen("hunt", g, false, level = down).use { s -> s.wait(1200); s.shot("down") }
        StepScreen("hunt", g, false, level = 29).use { s -> s.wait(1200); s.shot("seven") }
        var last = Hunt.new(2); repeat(Hunt.total(last) - 1) { last = Hunt.tapCell(last, last.cells.indexOf(Hunt.wanted(last))) }; last = last.copy(elapsed = 14000)
        StepScreen("hunt", g, false, level = 2, save = json(last)).use { s -> s.wait(600); s.shot("lastone") }
        // Make 24 by keys: pick a card, a sign, a card.
        StepScreen("hunt", g, false, level = 3).use { s ->
            s.wait(1200); s.shot("cards"); var st = Hunt.new(3); val sol = Hunt.solve(st.nums)!!
            val step = sol[0]; val i = st.nums.indexOf(step.a); val j = st.nums.withIndex().first { (k, v) -> k != i && v == step.b }.index
            s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[i]); s.wait(200); s.shot("picked")
            s.key(listOf(Key.Plus, Key.Minus, Key.X, Key.Slash)[step.op]); s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[j]); s.wait(500); s.shot("joined")
            s.key(Key.H); s.wait(400); s.shot("hint")
        }
        StepScreen("hunt", g, true, level = 3).use { s -> s.wait(1200); s.shot("cards") }
        StepScreen("hunt", g, false, level = 1, endless = true, options = """{"mode":1}""").use { s -> s.wait(1200); s.shot("endless24") }
        StepScreen("hunt", g, false, 1280, 800, 1f, level = 6).use { it.wait(1200); it.shot("desk") }
        StepScreen("hunt", g, true, 2340, 1080, 2.75f, level = 6).use { it.wait(1200); it.shot("side") }
        StepScreen("hunt", g, false, 720, 1280, 2.1f, level = 6).use { it.wait(1200); it.shot("small") }
        StepScreen("hunt", g, false, 2340, 1080, 2.75f, level = 9).use { it.wait(1200); it.shot("side24") }
        StepScreen("hunt", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
