package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SandGardenTest {

    /** Rakes along each hinted run, the way a calm player follows the dots. Returns the strokes it needed. */
    private fun play(start: SandState, tool: Int = SandGarden.RAKE): Pair<SandState, Int> {
        var s = start; var strokes = 0
        while (!SandGarden.won(s) && strokes < 80) {
            val (a, b, words) = SandGarden.hint(s) ?: break
            assertTrue(words.isNotBlank())
            val run = sandAlong(s, a, b); val pts = if (run.size == 1) listOf(run[0], run[0] + 1) else run
            s = SandGarden.stroke(s, tool, pts); strokes++
            if (SandGarden.patternDone(s)) { s = SandGarden.advance(s); if (s.endless && s.done >= 3) break }
        }
        return s to strokes
    }

    @Test fun everyPatternIsRaked() {
        val out = ArrayList<String>()
        for (level in (1..30) + listOf(77, 200)) {
            val s0 = SandGarden.new(level, seed = level); assertTrue(s0.isUsable)
            val (s, n) = play(s0); assertTrue(SandGarden.won(s), "level $level (${SandGarden.PatternNames[s0.pattern]}) never done"); out += "$level:${s0.pattern}/${s0.guide.size}=$n"
            assertTrue(n <= 12, "level $level took $n strokes")
        }
        println(out.joinToString(" "))
        for (p in 0..2) assertEquals(3, play(SandGarden.new(1, true, 9, p)).first.done)
        assertTrue(SandGarden.PatternNames.indices.all { k -> SandGarden.lay(SandGarden.new(1, seed = 4), k).guide.all { SandGarden.ux(it) in 0f..1f && SandGarden.uy(it) in 0f..SandGarden.H } })
    }

    @Test fun brushDoesNotCountAndUndoTakesBack() {
        var s = SandGarden.new(1, seed = 2); val run = sandAlong(s, 0, s.guide.size - 1)
        s = SandGarden.stroke(s, SandGarden.BRUSH, run); assertEquals(0f, SandGarden.progress(s))
        s = SandGarden.stroke(s, SandGarden.RAKE, run); assertTrue(SandGarden.patternDone(s))
        s = SandGarden.undo(s); assertEquals(0f, SandGarden.progress(s)); assertEquals(1, s.garden.strokes.size)
        s = SandGarden.smooth(s); assertTrue(s.garden.strokes.isEmpty())
    }

    @Test fun stonesDoNotPile() {
        var s = SandGarden.new(1, seed = 3)
        s = SandGarden.placeStone(s, .3f, .3f, 0); s = SandGarden.placeStone(s, .31f, .31f, 1); assertEquals(1, s.garden.stones.size)
        s = SandGarden.placeStone(s, .7f, .7f, 1); assertEquals(2, s.garden.stones.size)
        assertEquals(1, SandGarden.thingAt(s.garden.stones, .7f, .71f))
        val ring = SandGarden.new(4, seed = 5); assertEquals(3, ring.pattern); assertEquals(1, ring.garden.stones.size, "a ring pattern sets its stone")
    }

    @Test fun saveAndGalleryKeepEverything() {
        var s = SandGarden.new(2, seed = 6); s = SandGarden.stroke(s, 0, sandAlong(s, 0, 10)); s = SandGarden.placeMoss(s, .2f, .2f, 1)
        assertEquals(s, GameSaveJson.decodeFromString(SandState.serializer(), GameSaveJson.encodeToString(SandState.serializer(), s)))
        val opened = SandGarden.open(SandGarden.smooth(s), s.garden); assertEquals(s.covered, opened.covered)
        // A long game stays small enough to save quickly.
        var big = SandGarden.new(1, true, 1); repeat(500) { k -> big = SandGarden.stroke(big, k % 3, List(60) { i -> SandGarden.pack(i / 60f, (k % 50) / 40f) }) }
        val json = GameSaveJson.encodeToString(SandState.serializer(), big); println("save size after 500 strokes: ${json.length / 1024} KB"); assertTrue(json.length < 400_000)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("kinetic_sand_studio")!!
        fun at(level: Int, part: Float = 0f, endless: Boolean = false, pace: Int = 1, extra: (SandState) -> SandState = { it }): String {
            var s = SandGarden.new(level, endless, 5, pace); if (part > 0f) s = SandGarden.stroke(s, 0, sandAlong(s, 0, (s.guide.size * part).toInt().coerceAtLeast(1)))
            return GameSaveJson.encodeToString(SandState.serializer(), extra(s))
        }
        GameScreen("sand", g, false, save = at(1)).use { s -> s.wait(300); s.shot("start")
            s.press(.15f, .40f); s.wait(32); for (k in 1..24) { s.move(.15f + k * .028f, .40f + .03f * kotlin.math.sin(k / 3f)); s.wait(24) }; s.shot("raking"); s.release(.82f, .41f); s.wait(200); s.shot("raked")
            s.tap(.2f, .94f); s.wait(500); s.shot("hint") }
        GameScreen("sand4", g, false, level = 4, save = at(4, .55f) { SandGarden.placeMoss(SandGarden.placeStone(it, .2f, .25f, 1), .8f, 1.05f, 0) }).use { s -> s.wait(300); s.shot("ring") }
        GameScreen("sand6", g, true, level = 6, save = at(6, .4f) { SandGarden.placeMoss(it, .15f, .2f, 2) }).use { s -> s.wait(300); s.shot("spiral") }
        GameScreen("sand", g, false, endless = true, save = at(1, .3f, true, 2)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("sand", g, false, 1280, 800, 1f, level = 9, save = at(9, .5f)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("sand", g, true, 2340, 1080, 2.75f, level = 7, save = at(7, .5f)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("sand", g, false, 720, 1280, 2.1f, level = 3, save = at(3, .7f)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("sand", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
    }
}
