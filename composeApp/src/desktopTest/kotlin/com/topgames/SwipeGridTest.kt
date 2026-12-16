package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTime

class SwipeGridTest {
    init { WordTestFiles.load("swipe", "dictionary") }
    private fun json(s: SwipeGridState) = GameSaveJson.encodeToString(SwipeGridState.serializer(), s)

    /** Plays by hints alone until the tray is empty. */
    private fun play(start: SwipeGridState): SwipeGridState {
        var s = start; var n = 0
        while (!SwipeGrid.won(s)) { val h = assertNotNull(SwipeGrid.hint(s), "stuck on level ${s.level}"); s = (SwipeGrid.send(s, h.path) as SwipeGrid.Try.Found).state; n++; assertTrue(n <= s.words.size) }
        return s
    }

    @Test fun boardsFillExactlyAndAreSolvable() {
        val themes = SwipeGrid.themes(); println("    ${themes.size} themes, ${themes.sumOf { it.words.size }} words")
        assertTrue(themes.size >= 50)
        val seen = HashSet<String>(); var slowest = 0L
        for (lv in (1..120) + listOf(150, 200, 300, 500)) {
            var s: SwipeGridState? = null; val t = measureTime { s = SwipeGrid.new(lv) }; slowest = maxOf(slowest, t.inWholeMilliseconds); val b = s!!
            assertEquals(SwipeGrid.sizeFor(lv), b.size)
            assertTrue(b.columns.all { it.length == b.size }, "full square")
            assertEquals(b.words.sumOf { it.length }, b.size * b.size, "every letter belongs to a word")
            assertEquals(b.words.joinToString("").toList().sorted(), b.columns.joinToString("").toList().sorted())
            assertTrue(SwipeGrid.solvable(b.columns, b.size, b.words))
            assertTrue(SwipeGrid.won(play(b)))
            seen += b.columns.joinToString("")
        }
        println("    slowest board ${slowest} ms")
        assertTrue(slowest < 600); assertTrue(seen.size >= 120)
        for (g in 0..2) repeat(10) { val e = SwipeGrid.endless(g, 1000 + it); assertEquals(4 + g, e.size); assertTrue(SwipeGrid.won(play(e))) }
    }

    @Test fun rulesTrapBonusAndSave() {
        val s = SwipeGrid.new(20)
        assertTrue(SwipeGrid.send(s, listOf(0, 1)) is SwipeGrid.Try.Refused)
        assertTrue(SwipeGrid.send(s, listOf(0, 2, 4)) is SwipeGrid.Try.Refused)
        val h = SwipeGrid.hint(s)!!; val t = SwipeGrid.send(s, h.path) as SwipeGrid.Try.Found
        assertEquals(s.words[h.index], t.word); assertEquals(s.size * s.size - t.word.length, t.state.columns.sumOf { it.length })
        assertEquals(t.state.columns.map { it.length }, t.state.ids.map { it.size })
        assertEquals(t.state, GameSaveJson.decodeFromString(SwipeGridState.serializer(), json(t.state)))
        // Play freely: a tracing that strands another word is still taken, and says so; Hint then has nothing to offer.
        var stuck = 0; var seen: SwipeGridState? = null
        for (lv in 16..80) { val b = SwipeGrid.new(lv); for (i in b.words.indices) for (p in SwipeGrid.traces(b.columns, b.size, b.words[i])) { val f = SwipeGrid.send(b, p) as SwipeGrid.Try.Found; if (f.stuck) { stuck++; seen = f.state } } }
        println("    stranding tracings in levels 16 to 80: $stuck")
        seen?.let { assertEquals(null, SwipeGrid.hint(it)) }
        // A bonus word is noted once.
        val bonus = SwipeGrid.send(s, h.path.take(3)) { true }
        if (bonus is SwipeGrid.Try.Bonus) assertTrue(SwipeGrid.send(bonus.state, h.path.take(3)) { true } is SwipeGrid.Try.Refused)
    }

    @Test fun swipeOnScreen() {
        val g = GameCatalog500.byId("word_swipe_grid")!!
        for (dark in listOf(false, true)) StepScreen("swipe", g, dark, level = if (dark) 30 else 8).use { s ->
            s.wait(1400); s.shot("start")
            val b = SwipeGrid.new(if (dark) 30 else 8); val h = SwipeGrid.hint(b)!!
            s.draw(h.path.map { swipeCellOnPhone(b.size, it % b.size, it / b.size) }, hold = { s.shot("drag") }); s.wait(150); s.shot("found"); s.wait(800); s.shot("after")
        }
        var near = SwipeGrid.new(5); while (SwipeGrid.left(near).size > 1) near = (SwipeGrid.send(near, SwipeGrid.hint(near)!!.path) as SwipeGrid.Try.Found).state
        StepScreen("swipe", g, false, level = 5, save = json(near)).use { s ->
            s.wait(1200); s.shot("near"); val h = SwipeGrid.hint(near)!!
            s.draw(h.path.map { swipeCellOnPhone(near.size, it % near.size, it / near.size) }); s.wait(600); s.shot("win"); s.wait(2400); s.shot("won")
            assertEquals(6, s.store.statsFor(g).currentLevel)
        }
        StepScreen("swipe", g, false, level = 45).use { s -> s.wait(1200); s.tap(.5f, .955f); s.wait(700); s.shot("hint") }
        StepScreen("swipe", g, false, endless = true).use { it.wait(1200); it.shot("endless") }
        StepScreen("swipe", g, false, 1280, 800, 1f, level = 60).use { it.wait(1400); it.shot("desk") }
        StepScreen("swipe", g, true, 2340, 1080, 2.75f, level = 60).use { it.wait(1400); it.shot("side") }
        StepScreen("swipe", g, false, 720, 1280, 2.1f, level = 60).use { it.wait(1400); it.shot("small") }
        StepScreen("swipe", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}

/** Where cell ([col], [row]) of an [n] by [n] tray is on the upright phone picture, as shares of the screen. Measured from a picture. */
fun swipeCellOnPhone(n: Int, col: Int, row: Int): Pair<Float, Float> { val w = SwipeSpot.width / n; return SwipeSpot.x0 + (col + .5f) * w to SwipeSpot.y0 + (n - row - .5f) * w * SwipeSpot.aspect }
object SwipeSpot { var x0 = .096f; var width = .808f; var y0 = .309f; var aspect = 1080f / 2340f }
