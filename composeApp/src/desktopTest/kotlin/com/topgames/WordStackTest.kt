package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.WordTestFiles.typeWord
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class WordStackTest {
    init { WordTestFiles.load("common", "dictionary") }
    private val game get() = GameCatalog500.byId("five_letter_guess")!!.copy(id = "word_stack_fall", title = "Word Stack", subtitle = "Spell words before the well fills")
    private fun json(s: WordStackState) = GameSaveJson.encodeToString(WordStackState.serializer(), s)
    private fun col(id0: Int, s: String) = s.mapIndexed { i, c -> StackBlock(id0 + i, c) }
    /** A well with the given columns (bottom first); letters are unique so typing picks the block we mean. */
    private fun well(vararg cols: String, goal: Int = 6, words: Int = 0, wait: Float = 3f, level: Int = 2, endless: Boolean = false) =
        WordStackState(cols.mapIndexed { i, c -> col(i * 20, c) }, StackBlock(500, 'e'), 5, wait, 3f, "", 501, 77, goal = goal, words = words, level = level, endless = endless)

    @Test fun rules() {
        val s = well("c", "a", "t", "", "", "")
        val path = listOf(0, 20, 40)
        assertTrue(WordStack.touching(s, 0, 20)); assertFalse(WordStack.touching(s, 0, 40))
        val f = WordStack.send(s, path) as WordStack.Try.Found
        assertEquals("cat", f.word); assertEquals(1, f.state.words); assertTrue(f.state.cols.all { it.isEmpty() }); assertEquals((3 + 1 + 1) * 10, f.points)
        assertTrue(WordStack.send(s, listOf(0, 20)) is WordStack.Try.Refused)
        assertTrue(WordStack.send(s, listOf(0, 40, 20)) is WordStack.Try.Refused, "blocks that do not touch made a word")
        assertTrue(WordStack.send(well("t", "a", "c"), listOf(40, 20, 0)) is WordStack.Try.Found, "corner and side neighbours should both count")
        // Blocks above a cleared word fall down.
        val t = well("cx", "ay", "tz", "", "", ""); val g = (WordStack.send(t, listOf(0, 20, 40)) as WordStack.Try.Found).state
        assertEquals(listOf('x', 'y', 'z'), g.cols.take(3).map { it.single().ch })
        // The clock drops a block, and a full well ends the game.
        val (u, landed) = WordStack.tick(s, 3.1f); assertNotNull(landed); assertEquals(s.cols.sumOf { it.size } + 1, u.cols.sumOf { it.size }); assertEquals(500, u.cols[5].last().id)
        var full = WordStack.new(30, 5); var guard = 0
        while (!WordStack.over(full) && guard++ < 200) full = WordStack.tick(full, full.wait + .01f).first
        assertTrue(WordStack.full(full)); assertEquals(WordStack.COLS * WordStack.ROWS, full.cols.sumOf { it.size })
        assertEquals(s, GameSaveJson.decodeFromString(WordStackState.serializer(), json(s)))
    }

    @Test fun levelsRampAndWellsAreFair() {
        assertTrue(WordStack.paceFor(1) > WordStack.paceFor(30)); assertTrue(WordStack.goalFor(1) < WordStack.goalFor(30)); assertTrue(WordStack.paceFor(500) >= 1.1f)
        for (lv in listOf(1, 5, 20, 60, 300)) repeat(20) { seed ->
            val s = WordStack.new(lv, seed * 11 + 3); val all = s.cols.flatten()
            assertEquals(WordStack.rowsFor(lv) * WordStack.COLS, all.size); assertEquals(all.size, all.map { it.id }.toSet().size)
            assertTrue(WordStack.find(s, WordCommon.prefixes()).isNotEmpty() || s.mixes > 0, "level $lv seed $seed starts with no word and no mix")
            val vowels = all.count { it.ch in "aeiou" }; assertTrue(vowels * 5 >= all.size, "level $lv has too few vowels: ${all.joinToString("") { it.ch.toString() }}")
        }
    }

    @Test fun mixAndHint() {
        val s = WordStack.new(4, 9); val m = WordStack.mix(s, WordCommon.prefixes())
        assertEquals(s.mixes - 1, m.mixes); assertEquals(s.cols.map { it.size }, m.cols.map { it.size }); assertEquals(s.cols.flatten().map { it.ch }.sorted(), m.cols.flatten().map { it.ch }.sorted())
        val (h, path) = WordStack.hint(s, WordCommon.prefixes())!!; assertEquals(s.hints - 1, h.hints)
        assertTrue(WordStack.send(h, path) is WordStack.Try.Found, "a hint must be a word that plays")
    }

    /** Plays like a person who needs [think] seconds to spot a word and picks an everyday one. */
    private fun play(start: WordStackState, think: Float, rng: Random): WordStackState {
        var s = start; var n = 0
        while (!WordStack.over(s) && n++ < 2000) {
            var left = think; while (left > 0f && !WordStack.over(s)) { s = WordStack.tick(s, minOf(.1f, left)).first; left -= .1f }  // the screen ticks every frame
            if (WordStack.over(s)) break
            val all = WordStack.find(s, WordCommon.prefixes())
            if (all.isEmpty()) { if (s.mixes > 0) s = WordStack.mix(s, WordCommon.prefixes()); continue }
            val pick = all[rng.nextInt(minOf(all.size, 6))]
            s = (WordStack.send(s, pick.second) as WordStack.Try.Found).state
        }
        return s
    }

    @Test fun botsCanWin() {
        for ((lv, think, need) in listOf(Triple(1, 6f, .9f), Triple(10, 5f, .6f), Triple(30, 4.5f, .35f))) {
            val r = Random(lv); val n = 30
            val won = (1..n).count { WordStack.won(play(WordStack.new(lv, it * 17), think, r)) } / n.toFloat()
            println("    level $lv, a player who needs ${think}s a word wins ${(won * 100).toInt()}%")
            assertTrue(won >= need, "level $lv too hard: $won")
        }
        val e = play(WordStack.endless(4), 3f, Random(2)); println("    endless: ${e.words} words, ${e.score} points before the well filled")
        assertTrue(WordStack.full(e) && e.words >= 15)
    }

    @Test fun stackOnScreen() {
        val g = game
        for (dark in listOf(false, true)) {
            val start = WordStack.new(if (dark) 12 else 2, 5)
            StepScreen("stack", g, dark, level = start.level, save = json(start)).use { s ->
                s.wait(900); s.shot("card"); s.key(Key.Enter); s.wait(1400); s.shot("play"); s.wait(start.pace.toInt() * 1000 + 600); s.shot("dropped")
            }
        }
        // Spell CAT with the keys, then play it.
        val w = well("cq", "ah", "tj", "ok", "um", "", goal = 6, words = 2)
        StepScreen("stack", g, false, level = 2, save = json(w)).use { s ->
            s.wait(900); s.key(Key.Enter); s.wait(800); s.typeWord("cat"); s.wait(200); s.shot("picked"); s.key(Key.Enter); s.wait(160); s.shot("pop"); s.wait(900); s.shot("fallen")
        }
        // The last word of the goal wins the level.
        StepScreen("stack", g, false, level = 3, save = json(well("dz", "o", "g", "", "", "", goal = 5, words = 4, level = 3))).use { s ->
            s.wait(900); s.key(Key.Enter); s.wait(600); s.typeWord("dog"); s.key(Key.Enter); s.wait(700); s.shot("win"); s.wait(2600); s.shot("won")
            assertEquals(4, s.store.statsFor(g).currentLevel)
        }
        // A nearly full well: the next block fills it.
        val cons = "bcdfghjklmnpqrstvwxz"
        val nearly = well("", "", "", "", "", "", wait = .3f, level = 7).copy(cols = (0 until WordStack.COLS).map { c -> List(if (c == 5) WordStack.ROWS - 1 else WordStack.ROWS) { r -> StackBlock(c * 20 + r, cons[(c * 7 + r * 3) % cons.length]) } })
        StepScreen("stack", g, true, level = 7, save = json(nearly)).use { s -> s.wait(900); s.key(Key.Enter); s.wait(600); s.shot("nearly"); s.wait(1200); s.shot("full"); s.wait(2400); s.shot("lost") }
        StepScreen("stack", g, false, endless = true, save = json(WordStack.endless(3))).use { s -> s.wait(900); s.key(Key.Enter); s.wait(1200); s.shot("endless"); s.tap(.375f, .955f); s.wait(500); s.shot("hint") }
        StepScreen("stack", g, false, 1280, 800, 1f, level = 20).use { it.wait(1200); it.key(Key.Enter); it.wait(1500); it.shot("desk") }
        StepScreen("stack", g, true, 2340, 1080, 2.75f, level = 20).use { it.wait(1200); it.key(Key.Enter); it.wait(1500); it.shot("side") }
        StepScreen("stack", g, false, 720, 1280, 2.1f, level = 40).use { it.wait(1200); it.key(Key.Enter); it.wait(1500); it.shot("small") }
        StepScreen("stack", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
