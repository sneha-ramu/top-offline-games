package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class LetterTilesTest {
    init { WordTestFiles.load("common", "dictionary") }
    private val game get() = GameCatalog500.byId("five_letter_guess")!!.copy(id = "letter_tiles_duel", title = "Letter Tiles", subtitle = "A crossword tile game for two")
    private fun json(s: LetterTilesState) = GameSaveJson.encodeToString(LetterTilesState.serializer(), s)
    private val N = LetterTiles.N
    private fun lay(s: LetterTilesState, word: String, start: Int, across: Boolean): LetterTilesState {
        var t = s.copy(racks = s.racks.mapIndexed { i, r -> if (i == s.turn) (word.filter { true } + r).take(maxOf(7, word.length)) else r })
        var k = 0; for ((i, ch) in word.withIndex()) { val c = start + i * (if (across) 1 else N); if (t.board[c] == ' ') { t = LetterTiles.put(t, t.racks[t.turn].indexOf(ch), c); k++ } }
        return t
    }

    @Test fun interruptedComputerPlacementCannotStrandTheTurn() {
        val start = LetterTiles.new(2, LetterTiles.LEVELS, 7).copy(turn = 1)
        val partial = LetterTiles.put(start, 0, LetterTiles.Centre)
        val restored = LetterTiles.resumeTurn(partial)
        assertTrue(restored.trial.isEmpty())
        assertEquals(start.racks[1].toList().sorted(), restored.racks[1].toList().sorted())
        val passed = LetterTiles.finishComputerMove(partial)
        assertEquals(0, passed.turn)
        assertEquals(restored.racks, passed.racks)
        assertEquals(start.board, passed.board)
        val valid = lay(start, "cat", LetterTiles.Centre - 1, true)
        assertEquals(LetterTiles.play(valid), LetterTiles.finishComputerMove(valid))
        val human = LetterTiles.put(start.copy(turn = 0), 0, LetterTiles.Centre)
        assertSame(human, LetterTiles.resumeTurn(human))
        val friend = partial.copy(mode = LetterTiles.FRIENDS)
        assertSame(friend, LetterTiles.resumeTurn(friend))
    }

    @Test fun boardAndBag() {
        val s = LetterTiles.new(1, 0, 3); assertEquals(7, s.racks[0].length); assertEquals(7, s.racks[1].length); assertEquals(LetterTiles.bagSize - 14, s.bag.length)
        println("    bag of ${LetterTiles.bagSize} tiles")
        assertEquals('*', LetterTiles.bonus(LetterTiles.Centre))
        for (c in 0 until N * N) { val r = LetterTiles.row(c); val q = LetterTiles.col(c); assertEquals(LetterTiles.bonus(c), LetterTiles.bonus(r * N + (N - 1 - q))); assertEquals(LetterTiles.bonus(c), LetterTiles.bonus((N - 1 - r) * N + q)) }
        assertEquals(s, GameSaveJson.decodeFromString(LetterTilesState.serializer(), json(s)))
    }

    @Test fun rulesAndScores() {
        val s0 = LetterTiles.new(1, 0, 3).copy(racks = listOf("catsxyz", "doglmno"))
        // The first word must cover the star.
        var t = lay(s0, "cat", 0, true); assertTrue(LetterTiles.check(t) is LetterTiles.Check.No)
        t = lay(s0, "cat", LetterTiles.Centre - 1, true)
        val c = LetterTiles.check(t) as LetterTiles.Check.Yes; assertEquals((3 + 1 + 1) * 2, c.score, "the star doubles the word")
        t = LetterTiles.play(t); assertEquals(10, t.scores[0]); assertEquals(1, t.turn); assertEquals(7, t.racks[0].length)
        // Tiles not touching the word are refused; a joined word plays.
        var u = t.copy(racks = listOf(t.racks[0], "dogsxyz")); u = lay(u, "dog", 0, true); assertTrue(LetterTiles.check(u) is LetterTiles.Check.No)
        u = LetterTiles.recall(u); assertEquals(7, u.racks[1].length)
        u = lay(u.copy(racks = listOf(u.racks[0], "oesxyzq")), "toe", LetterTiles.Centre + 1, false)   // TOE down from the T of CAT
        val v = LetterTiles.check(u); assertTrue(v is LetterTiles.Check.Yes, (v as? LetterTiles.Check.No)?.why)
        // Not in one line, a gap, a made-up word: all refused with a reason.
        assertTrue(LetterTiles.check(t, listOf(TilePlace(0, 'a'), TilePlace(N + 1, 'b'))) is LetterTiles.Check.No)
        assertTrue(LetterTiles.check(t, listOf(TilePlace(LetterTiles.Centre + 1 + N * 2, 'q'), TilePlace(LetterTiles.Centre + 1 + N, 'z'))) is LetterTiles.Check.No)
        // Tiles go back to the rack.
        val back = LetterTiles.take(lay(t.copy(racks = listOf(t.racks[0], "abcdefg")), "ab", 0, true), 0); assertEquals(6, back.racks[1].length)
        // Four quiet turns end the game.
        var q = LetterTiles.new(1, 0, 4); repeat(4) { q = LetterTiles.pass(q) }; assertTrue(q.over); assertTrue(q.scores.all { it < 0 })
    }

    @Test fun computerPlaysWholeGames() {
        var wins = 0; var longest = 0L
        for (g in 1..4) {
            var s = LetterTiles.new(if (g % 2 == 0) 25 else 3, 0, g * 31); val r = Random(g); var turns = 0
            while (!s.over && turns++ < 200) {
                val t0 = System.currentTimeMillis()
                val mv = if (s.turn == 0) LetterTiles.moves(s, s.racks[0], WordCommon.all().filter { it.length in 3..9 }).let { if (it.isEmpty()) null else it[minOf(it.size - 1, it.size / 3)] } else LetterTiles.computerMove(s, r)
                longest = maxOf(longest, System.currentTimeMillis() - t0)
                s = if (mv == null) (if (LetterTiles.canSwap(s)) LetterTiles.swap(s, r.nextInt()) else LetterTiles.pass(s)) else LetterTiles.play(LetterTiles.lay(s, mv))
            }
            assertTrue(s.over, "game $g never ended"); if (LetterTiles.winner(s) == 0) wins++
            println("    game $g (computer level ${s.level}): you ${s.scores[0]}, computer ${s.scores[1]} after $turns turns")
        }
        println("    slowest move search ${longest} ms"); assertTrue(longest < 4000)
    }

    @Test fun tilesOnScreen() {
        val g = game
        for (dark in listOf(false, true)) StepScreen("tiles", g, dark, level = 3, save = json(LetterTiles.new(3, 0, 7))).use { s -> s.wait(900); s.shot("start"); s.wait(3200) }
        // Lay CAT across the star with taps: rack tile, then square.
        val s0 = LetterTiles.new(2, 0, 7).copy(racks = listOf("catsoen", "doglmno"))
        StepScreen("tiles", g, false, level = 2, save = json(s0)).use { s ->
            s.wait(3600); s.shot("ready")
            s.tap(.5f, .9f); s.wait(200); s.shot("pickedtile")
            s.key(Key.Backspace)
        }
        val laid = lay(s0, "cats", LetterTiles.Centre - 1, true)
        StepScreen("tiles", g, false, level = 2, save = json(laid)).use { s -> s.wait(3600); s.shot("laid"); s.key(Key.Enter); s.wait(400); s.shot("played"); s.wait(6000); s.shot("computer") }
        val mid = run { var t = LetterTiles.new(9, 0, 12); val r = Random(3); repeat(10) { val m = LetterTiles.computerMove(t, r); t = if (m == null) LetterTiles.pass(t) else LetterTiles.play(LetterTiles.lay(t, m)) }; t }
        StepScreen("tiles", g, true, level = 9, save = json(mid)).use { s -> s.wait(1500); s.shot("mid"); s.tap(.7f, .955f); s.wait(2500); s.shot("hint") }
        StepScreen("tiles", g, false, level = 3).use { s -> s.wait(900); s.tap(.92f, .955f); s.wait(1200); s.shot("friends"); s.key(Key.Enter); s.wait(400) }
        StepScreen("tiles", g, false, 1280, 800, 1f, level = 9, save = json(mid)).use { it.wait(1500); it.shot("desk") }
        StepScreen("tiles", g, true, 2340, 1080, 2.75f, level = 9, save = json(mid)).use { it.wait(1500); it.shot("side") }
        StepScreen("tiles", g, false, 720, 1280, 2.1f, level = 9, save = json(mid)).use { it.wait(1500); it.shot("small") }
        StepScreen("tiles", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
