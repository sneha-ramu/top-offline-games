package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.PI
import kotlin.random.Random
import kotlin.test.*

class ColourCannonTest {
    private val angles = (0 until 40).map { CannonRules.LOW + (PI.toFloat() - 2 * CannonRules.LOW) * (it + .5f) / 40 }

    private fun lowest(r: CannonRun): Float { var y = 0f; for (i in r.cells.indices) if (r.cells[i] != 0) y = maxOf(y, r.y(i)); return y }
    private fun worth(a: CannonRun, b: CannonRun): Float {
        if (b.done) return 1e7f
        var v = (b.popped - a.popped) * 10f + (b.freed - a.freed) * 400f - (b.knocks - a.knocks) * 8000f - lowest(b) * 3f
        val i = b.landed; if (i >= 0 && b.cells[i] != 0) { val near = IntArray(6); val k = CannonRules.around(i / CannonRules.COLS, i % CannonRules.COLS, b.parity, near); for (j in 0 until k) if (b.cells[near[j]] != 0 && (b.cells[near[j]] and 15) == (b.cells[i] and 15)) v += 6f }
        return v
    }
    /** The best of every angle, with and without swapping. */
    private fun smart(r: CannonRun): Pair<Float, Boolean> {
        var best = -1e9f; var pick = PI.toFloat() / 2 to false
        for (sw in listOf(false, true)) for (a in angles) { val c = CannonRun(r.toState()); if (sw && !c.swap()) continue; c.fire(a); val v = worth(r, c); if (v > best) { best = v; pick = a to sw } }
        return pick
    }
    private fun play(level: Int, endless: Boolean = false, seed: Int = 1, shots: Int = 600, careless: Boolean = false, rainbows: IntArray? = null): CannonRun {
        var r = CannonRun(CannonRules.new(level, endless, seed)); val rng = Random(seed); var n = 0
        while (!r.done && !r.over && n++ < shots) {
            val (a, sw) = if (careless) (CannonRules.LOW + rng.nextFloat() * (PI.toFloat() - 2 * CannonRules.LOW)) to false else smart(r)
            if (sw) r.swap(); r.fire(a); rainbows?.let { it[0] += r.events.count { e -> e.event == CannonEvent.RAINBOW } }; r.events.clear()
            if (!r.done && !r.over) { val s = r.toState(); assertTrue(s.isUsable, "level $level shot $n"); r = CannonRun(s) }
        }
        return r
    }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..14) + listOf(18, 22, 30, 45, 70)) { val r = play(level); assertTrue(r.done, "level $level stuck after ${r.shots} shots, ${r.freed} of ${r.goal} stars"); out += "$level:${r.shots}s/k${r.knocks}" }
        println(out.joinToString(" "))
    }

    @Test fun earlyLevelsKeepAllStars() { for (level in 1..6) { val r = play(level); assertEquals(0, r.knocks, "level $level"); assertTrue(r.shots < 60, "level $level took ${r.shots} shots") } }

    /** Someone who fires anywhere still finishes: reaching the line only costs a star. */
    @Test fun carelessAimStillFinishes() { for (level in listOf(1, 5, 12, 25)) { val r = play(level, careless = true, shots = 3000); if (!r.done) { println("drop ${r.drop} knocks ${r.knocks} shots ${r.shots} count ${r.count}"); for (row in 0 until CannonRules.ROWS) println((0 until CannonRules.COLS).joinToString("") { c -> val v = r.at(row, c); if (v == 0) "." else if (v and 16 != 0) "*" else "$v" }) }; assertTrue(r.done, "level $level: ${r.freed} of ${r.goal}"); println("careless level $level: ${r.shots} shots, ${r.knocks} knocks") } }

    @Test fun endlessEndsOnlyByMistakes() {
        for (seed in 1..3) { val r = play(1, true, seed, shots = 3000, careless = true); assertTrue(r.over, "careless seed $seed never ended"); println("endless careless $seed: ${r.shots} shots, ${r.points} points") }
        val good = play(1, true, 7, shots = 160); assertFalse(good.over, "a careful player lost after ${good.shots} shots"); println("endless careful: ${good.points} points after ${good.shots} shots")
    }

    @Test fun rainbowComesAfterAStreak() { val n = IntArray(1); play(1, true, 3, shots = 80, rainbows = n); assertTrue(n[0] > 0, "no rainbow ball in 80 shots") }

    @Test fun popsAndFalls() {
        val cells = MutableList(CannonRules.COLS * CannonRules.ROWS) { 0 }
        fun put(r: Int, c: Int, v: Int) { cells[r * CannonRules.COLS + c] = v }
        // A blue ball under the rail, two red hanging from it, and a green one hanging only from the reds.
        put(0, 4, 4); put(1, 3, 1); put(1, 4, 1); put(2, 4, 3); put(0, 0, 2)
        val s = CannonState(9, false, 1, cells, goal = 5, load = 1, next = 1)
        val probe = CannonRun(s); val near = setOf(1 * 9 + 2, 1 * 9 + 5, 2 * 9 + 3, 2 * 9 + 5)
        val a = (0 until 400).map { CannonRules.LOW + (PI.toFloat() - 2 * CannonRules.LOW) * it / 400 }.first { probe.trace(it) { _, _ -> } in near }
        val r = CannonRun(s); r.fire(a)
        assertEquals(3, r.events.count { it.event == CannonEvent.POP }, "three reds pop"); assertEquals(1, r.events.count { it.event == CannonEvent.FALL }, "the green one falls")
        assertEquals(4, r.at(0, 4)); assertEquals(0, r.at(2, 4))
    }

    @Test fun shotsBankOffTheWalls() { val r = CannonRun(CannonRules.new(3, false, 0)); var n = 0; r.trace(.3f) { _, _ -> n++ }; assertTrue(n >= 3, "no bounce: $n points") }

    @Test fun saveCarriesOn() { val r = play(9, shots = 8); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(CannonState.serializer(), GameSaveJson.encodeToString(CannonState.serializer(), s))); assertTrue(play(9).done) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("color_cannon_blast")!!
        fun after(level: Int, shots: Int, endless: Boolean = false) = GameSaveJson.encodeToString(CannonState.serializer(), play(level, endless, 4, shots).toState())
        GameScreen("cannon", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.5f, .55f, .3f, .4f, 400) { s.shot("aim") }; s.wait(200); s.shot("fly"); s.wait(500); s.shot("pop") }
        GameScreen("cannon8", g, true, level = 8, save = after(8, 6)).use { s -> s.tap(.5f, .5f); s.drag(.5f, .55f, .8f, .45f, 300) { s.shot("aim") }; s.wait(900); s.shot("after") }
        GameScreen("cannon20", g, false, level = 20, save = after(20, 10)).use { s -> s.drag(.5f, .55f, .2f, .5f, 300) { s.shot("aim") }; s.wait(240); s.shot("fly") }
        GameScreen("cannon", g, true, endless = true, save = after(1, 30, true)).use { s -> s.wait(400); s.shot("endless") }
        GameScreen("cannon", g, false, 1280, 800, 1f, level = 5, save = after(5, 4)).use { s -> s.drag(.5f, .6f, .6f, .3f, 300) { s.shot("desk") } }
        GameScreen("cannon", g, true, 2340, 1080, 2.75f, level = 12, save = after(12, 6)).use { s -> s.drag(.5f, .6f, .45f, .3f, 300) { s.shot("side") } }
        GameScreen("cannon", g, false, 720, 1280, 2.1f, level = 3, save = after(3, 3)).use { s -> s.wait(400); s.shot("small") }
        // One straight shot frees the last star: the whole cluster drops for the win.
        val cells = MutableList(CannonRules.COLS * CannonRules.ROWS) { 0 }; val fill = listOf(2, 3, 4, 5, 2, 4, 3, 5, 2)
        for (r in 0 until 6) for (c in 0 until CannonRules.width(r, 0)) if (c < 3 || c > 5 || r == 0) cells[r * CannonRules.COLS + c] = fill[(r * 3 + c) % 9]
        cells[3] = 1; cells[4] = 1 or CannonRules.STAR; cells[5] = 3
        val win = GameSaveJson.encodeToString(CannonState.serializer(), CannonState(4, false, 3, cells, goal = 3, freed = 2, load = 1, next = 2))
        GameScreen("cannonwin", g, false, level = 4, save = win).use { s -> s.drag(.5f, .55f, .5f, .3f, 300) { s.shot("aim") }; s.wait(450); s.shot("pop"); s.wait(500); s.shot("fall"); s.wait(2600); s.shot("result") }
        GameScreen("cannon", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
