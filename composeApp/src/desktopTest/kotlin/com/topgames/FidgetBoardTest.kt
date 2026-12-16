package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class FidgetBoardTest {

    /** Follows the hint each time, as a player reading the lamps would. */
    private fun play(start: FidgetState): Pair<FidgetState, Int> {
        var s = start; var moves = 0
        while (!FidgetBoard.won(s) && moves < 200) {
            val (i, words) = FidgetBoard.hint(s)!!; assertTrue(words.endsWith("."))
            s = FidgetBoard.set(s, i, s.target[i]); moves++
            if (FidgetBoard.patternDone(s)) { s = FidgetBoard.advance(s); if (s.endless && s.done >= 4) break }
        }
        return s to moves
    }

    @Test fun everyLevelIsSetCalmly() {
        val out = ArrayList<String>()
        for (level in (1..40) + listOf(150)) {
            val s0 = FidgetBoard.new(level, seed = level * 3); assertTrue(s0.isUsable); assertFalse(FidgetBoard.patternDone(s0), "level $level starts done")
            val (s, moves) = play(s0); assertTrue(FidgetBoard.won(s), "level $level never done"); out += "$level:${FidgetBoard.BoardNames[s0.board]}/${FidgetBoard.needed(s0)}x${s0.goal}=$moves"
        }
        println(out.joinToString(" "))
        for (p in 0..2) { val (s, _) = play(FidgetBoard.new(1, true, 8, p)); assertEquals(4, s.done) }
    }

    @Test fun controlsWrapAndPatternsAreNew() {
        var s = FidgetBoard.new(1, seed = 2, board = 2)
        val dial = FidgetBoard.kinds(2).indexOf(FidgetKind.DIAL); repeat(9) { s = FidgetBoard.flip(s, dial) }; assertEquals(1, s.values[dial])
        val spinner = FidgetBoard.kinds(2).indexOf(FidgetKind.SPINNER); val before = s.values; s = FidgetBoard.set(s, spinner, 3); assertEquals(before, s.values)
        for (seed in 1..300) { val t = FidgetBoard.new(1 + seed % 20, seed % 2 == 0, seed, seed % 3, seed % 3); assertTrue(t.isUsable); assertFalse(FidgetBoard.patternDone(t))
            assertTrue(t.target.indices.all { t.target[it] < 0 || FidgetBoard.kinds(t.board)[it].places > 0 }) }
    }

    @Test fun saveCarriesOn() {
        val s = FidgetBoard.flip(FidgetBoard.new(5, seed = 4), 0)
        assertEquals(s, GameSaveJson.decodeFromString(FidgetState.serializer(), GameSaveJson.encodeToString(FidgetState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("fidget_switches_zen")!!
        fun at(level: Int, board: Int = -1, endless: Boolean = false, pace: Int = 1, set: (FidgetState) -> FidgetState = { it }): String = GameSaveJson.encodeToString(FidgetState.serializer(), set(FidgetBoard.new(level, endless, 5, pace, board)))
        // Plates: two across, four down; x .3 / .7 and y in four bands of the board.
        GameScreen("fidget", g, false, save = at(1)).use { s -> s.wait(300); s.shot("start"); s.tap(.3f, .33f); s.wait(200); s.shot("toggle"); s.drag(.62f, .52f, .82f, .48f, 300); s.wait(200); s.shot("dial")
            s.tap(.2f, .94f); s.wait(500); s.shot("hint") }
        GameScreen("fidget", g, true, level = 4, save = at(4) { FidgetBoard.flip(FidgetBoard.flip(it, 0), 5) }).use { s -> s.wait(300); s.shot("pastel") }
        GameScreen("fidget", g, false, level = 7, save = at(7) { FidgetBoard.set(FidgetBoard.set(it, 0, 3), 2, 2) }).use { s -> s.wait(300); s.shot("studio") }
        GameScreen("fidget", g, true, level = 1, save = at(1, 2)).use { s -> s.wait(300); s.shot("studiodark") }
        GameScreen("fidget", g, false, endless = true, save = at(1, 0, true, 2)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("fidget", g, false, 1280, 800, 1f, level = 9, save = at(9)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("fidget", g, true, 2340, 1080, 2.75f, level = 6, save = at(6)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("fidget", g, false, 720, 1280, 2.1f, level = 3, save = at(3)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("fidget", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
    }
}
