package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.PI
import kotlin.random.Random
import kotlin.test.*

class BubbleCannonTest {
    private val game get() = GameCatalog500.byId("bubble_cannon_pop") ?: GameCatalog500.byId("color_cannon_blast")!!.copy(id = "bubble_cannon_pop", title = "Bubble Cannon", subtitle = "Aim, bounce and pop three of a colour")
    private val angles = (0 until 48).map { BubbleCannonRules.LOW + (PI.toFloat() - 2 * BubbleCannonRules.LOW) * (it + .5f) / 48 }

    private fun lowest(r: BubbleCannonRun): Float { var y = 0f; for (i in r.cells.indices) if (r.cells[i] != 0) y = maxOf(y, r.y(i)); return y }
    private fun worth(a: BubbleCannonRun, b: BubbleCannonRun): Float {
        if (b.won) return 1e7f; if (b.lost) return -1e7f
        var v = (b.popped - a.popped) * 10f - (b.drop - a.drop) * 300f - lowest(b) * 4f - b.left * 2f
        val i = b.landed; if (i >= 0 && b.cells[i] != 0) { val near = IntArray(6); val k = BubbleCannonRules.around(i / BubbleCannonRules.COLS, i % BubbleCannonRules.COLS, b.parity, near); for (j in 0 until k) if (b.cells[near[j]] == b.cells[i]) v += 7f }
        return v
    }
    /** The best of every angle, with and without swapping. */
    private fun smart(r: BubbleCannonRun): Pair<Float, Boolean> {
        var best = -1e9f; var pick = PI.toFloat() / 2 to false
        for (sw in listOf(false, true)) for (a in angles) { val c = BubbleCannonRun(r.toState()); if (sw && !c.swap()) continue; c.fire(a); val v = worth(r, c); if (v > best) { best = v; pick = a to sw } }
        return pick
    }
    private fun play(level: Int, endless: Boolean = false, seed: Int = 1, shots: Int = 600, careless: Boolean = false): BubbleCannonRun {
        var r = BubbleCannonRun(BubbleCannonRules.new(level, endless, seed)); val rng = Random(seed); var n = 0
        while (!r.finished && n++ < shots) {
            val (a, sw) = if (careless) (BubbleCannonRules.LOW + rng.nextFloat() * (PI.toFloat() - 2 * BubbleCannonRules.LOW)) to false else smart(r)
            if (sw) r.swap(); r.fire(a); r.events.clear()
            if (!r.finished) {
                val s = r.toState(); assertTrue(s.isUsable, "level $level shot $n")
                // Only colours still in play are ever loaded.
                assertTrue(s.cells.any { it == s.load } && s.cells.any { it == s.next }, "level $level shot $n loads a colour not in play")
                r = BubbleCannonRun(s)
            }
        }
        return r
    }
    private fun show(r: BubbleCannonRun) { for (row in 0 until 16) println((if ((row + r.parity) % 2 == 1) " " else "") + (0 until BubbleCannonRules.width(row, r.parity)).joinToString(" ") { c -> val v = r.at(row, c); if (v == 0) "." else if (v == BubbleCannonRules.ROCK) "#" else "$v" }) }

    @Test fun shapesLookRight() { for (level in 1..12) { val r = BubbleCannonRun(BubbleCannonRules.new(level, false, 0)); println("level $level ${BubbleCannonRules.shapeNames[BubbleCannonRules.shapeOf(level)]}: ${r.left} bubbles"); show(r); assertTrue(r.left > 20, "level $level is nearly empty") } }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..14) + listOf(18, 21, 25, 30, 37, 50)) { val r = play(level); if (!r.won) show(r); assertTrue(r.won, "level $level not cleared after ${r.shots} shots, lost ${r.lost}, ${r.left} left"); out += "$level:${r.shots}s/d${r.drop}" }
        println(out.joinToString(" "))
    }

    @Test fun earlyLevelsAreEasy() { for (level in 1..4) { val r = play(level); assertTrue(r.won, "level $level"); assertTrue(r.drop <= 1, "level $level dock came down ${r.drop} times"); assertTrue(r.shots < 60, "level $level took ${r.shots} shots") } }

    /** Someone who fires anywhere always reaches a clear end: a win or the bubbles reaching the line. */
    @Test fun carelessAimAlwaysEnds() { for (level in listOf(1, 3, 6, 12)) { val r = play(level, careless = true, shots = 3000); assertTrue(r.finished, "level $level never ended"); println("careless level $level: ${r.shots} shots, won ${r.won}") } }

    @Test fun endlessEndsOnlyByMistakes() {
        for (seed in 1..3) { val r = play(1, true, seed, shots = 3000, careless = true); assertTrue(r.lost, "careless seed $seed never ended"); println("endless careless $seed: ${r.shots} shots, ${r.points} points") }
        val good = play(1, true, 7, shots = 150); assertFalse(good.lost, "a careful player lost after ${good.shots} shots"); println("endless careful: ${good.points} points after ${good.shots} shots")
    }

    @Test fun popsAndFalls() {
        val cells = MutableList(BubbleCannonRules.COLS * BubbleCannonRules.ROWS) { 0 }
        fun put(r: Int, c: Int, v: Int) { cells[r * BubbleCannonRules.COLS + c] = v }
        // A blue bubble under the dock, two red hanging from it, and a green one hanging only from the reds.
        put(0, 4, 4); put(1, 3, 1); put(1, 4, 1); put(2, 4, 3); put(0, 0, 2)
        val s = BubbleCannonState(9, false, 1, cells, load = 1, next = 1, total = 5)
        val probe = BubbleCannonRun(s); val near = setOf(1 * 10 + 2, 1 * 10 + 5, 2 * 10 + 3, 2 * 10 + 5)
        val a = (0 until 400).map { BubbleCannonRules.LOW + (PI.toFloat() - 2 * BubbleCannonRules.LOW) * it / 400 }.first { probe.trace(it) { _, _ -> } in near }
        val r = BubbleCannonRun(s); r.fire(a)
        assertEquals(3, r.events.count { it.event == BubbleCannonEvent.POP }, "three reds pop"); assertEquals(1, r.events.count { it.event == BubbleCannonEvent.FALL }, "the green one falls")
        assertEquals(4, r.at(0, 4)); assertEquals(0, r.at(2, 4))
    }

    @Test fun missesBringTheDockDown() {
        val cells = MutableList(BubbleCannonRules.COLS * BubbleCannonRules.ROWS) { 0 }; for (c in 0 until 10) cells[c] = 1 + c % 2
        var r = BubbleCannonRun(BubbleCannonState(5, false, 1, cells, load = 1, next = 2, total = 10)); val every = r.every
        // Bubbles fired at the far left wall land on their own far from a match.
        repeat(every) { r.fire(PI.toFloat() - BubbleCannonRules.LOW); r.events.clear(); r = BubbleCannonRun(r.toState()) }
        assertTrue(r.drop >= 1 || r.lost, "the dock stayed up after $every misses")
    }

    @Test fun shotsBankOffTheWalls() { val r = BubbleCannonRun(BubbleCannonRules.new(3, false, 0)); var n = 0; r.trace(.3f) { _, _ -> n++ }; assertTrue(n >= 3, "no bounce: $n points") }

    @Test fun saveCarriesOn() { val r = play(9, shots = 8); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(BubbleCannonState.serializer(), GameSaveJson.encodeToString(BubbleCannonState.serializer(), s))); assertTrue(play(9).won) }

    @Test fun playOnScreen() {
        val g = game
        fun after(level: Int, shots: Int, endless: Boolean = false) = GameSaveJson.encodeToString(BubbleCannonState.serializer(), play(level, endless, 4, shots).toState())
        GameScreen("bubble", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.5f, .62f, .3f, .4f, 400) { s.shot("aim") }; s.wait(150); s.shot("fly"); s.wait(500); s.shot("land") }
        GameScreen("bubble2", g, false, level = 2).use { s -> s.wait(300); s.drag(.5f, .62f, .78f, .5f, 300) { s.shot("aim") }; s.wait(1200); s.shot("after") }
        GameScreen("bubble8", g, true, level = 8, save = after(8, 6)).use { s -> s.tap(.5f, .5f); s.drag(.5f, .62f, .85f, .55f, 300) { s.shot("aim") }; s.wait(900); s.shot("after") }
        GameScreen("bubble12", g, false, level = 12, save = after(12, 10)).use { s -> s.drag(.5f, .62f, .2f, .5f, 300) { s.shot("aim") }; s.wait(200); s.shot("fly") }
        GameScreen("bubble", g, true, endless = true, save = after(1, 30, true)).use { s -> s.wait(400); s.shot("endless") }
        GameScreen("bubble", g, false, 1280, 800, 1f, level = 5, save = after(5, 4)).use { s -> s.drag(.5f, .6f, .6f, .3f, 300) { s.shot("desk") } }
        GameScreen("bubble", g, true, 2340, 1080, 2.75f, level = 7, save = after(7, 6)).use { s -> s.drag(.5f, .6f, .45f, .3f, 300) { s.shot("side") } }
        GameScreen("bubble", g, false, 720, 1280, 2.1f, level = 3, save = after(3, 3)).use { s -> s.wait(400); s.shot("small") }
        // One straight shot pops the two reds under the dock: everything else falls and the lagoon is clear.
        val cells = MutableList(BubbleCannonRules.COLS * BubbleCannonRules.ROWS) { 0 }
        fun put(r: Int, c: Int, v: Int) { cells[r * BubbleCannonRules.COLS + c] = v }
        put(0, 4, 1); put(0, 5, 1); put(1, 3, 2); put(1, 5, 2); put(2, 3, 3); put(2, 6, 3); put(2, 2, 4); put(3, 2, 4); put(3, 6, 5); put(4, 6, 5); put(4, 7, 6)
        val win = GameSaveJson.encodeToString(BubbleCannonState.serializer(), BubbleCannonState(4, false, 3, cells, load = 1, next = 2, total = 11))
        GameScreen("bubblewin", g, false, level = 4, save = win).use { s -> s.drag(.5f, .62f, .5f, .3f, 300) { s.shot("aim") }; s.wait(300); s.shot("pop"); s.wait(400); s.shot("fall"); s.wait(2600); s.shot("result") }
        // Bubbles one row from the line: a miss brings the dock down and the level is lost.
        val low = MutableList(BubbleCannonRules.COLS * BubbleCannonRules.ROWS) { 0 }; for (r in 0 until 6) for (c in 0 until BubbleCannonRules.width(r, 0)) low[r * BubbleCannonRules.COLS + c] = 1 + (r * 3 + c) % 4
        val lose = GameSaveJson.encodeToString(BubbleCannonState.serializer(), BubbleCannonState(4, false, 3, low, drop = 9, misses = 6, load = 1, next = 2, total = 40))
        GameScreen("bubblelose", g, true, level = 4, save = lose).use { s -> s.drag(.5f, .62f, .9f, .62f, 300) { s.shot("aim") }; s.wait(900); s.shot("lost"); s.wait(2600); s.shot("result") }
        GameScreen("bubble", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
