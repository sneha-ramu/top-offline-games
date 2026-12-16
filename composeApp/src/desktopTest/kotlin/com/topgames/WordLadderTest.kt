package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTime

/** The game entry for Word Ladder, made here because it is not in the catalogue yet. */
val WordLadderEntry: VaultGame get() = GameCatalog500.byId("word_search")!!.copy(id = "word_ladder_bridge", title = "Word Ladder", subtitle = "Change one letter at a time")

class WordLadderTest {
    init { WordTestFiles.load("common", "dictionary") }
    private fun json(s: WordLadderState) = GameSaveJson.encodeToString(WordLadderState.serializer(), s)

    @Test fun laddersHaveTrueParAndAreQuick() {
        var slowest = 0L; val pairs = HashSet<String>()
        for (lv in (1..120) + listOf(150, 200, 300)) {
            var s: WordLadderState? = null; val t = measureTime { s = WordLadder.new(lv) }; slowest = maxOf(slowest, t.inWholeMilliseconds); val l = s!!
            val (n, steps) = WordLadder.shapeFor(lv); assertEquals(n, l.start.length); assertTrue(l.par in steps, "level $lv par ${l.par}")
            // Par is the true shortest way: the hint path has exactly par steps.
            val way = WordLadder.way(l)!!; assertEquals(l.par + 1, way.size); assertEquals(l.goal, way.last())
            assertTrue(way.zipWithNext().all { (a, b) -> WordLadder.oneApart(a, b) })
            pairs += l.start + l.goal
        }
        println("    slowest ladder ${slowest} ms; level 1 ${WordLadder.new(1).let { "${it.start} to ${it.goal}, par ${it.par}" }}; level 60 ${WordLadder.new(60).let { "${it.start} to ${it.goal}, par ${it.par}" }}")
        assertTrue(slowest < 400); assertTrue(pairs.size >= 115)
    }

    @Test fun climbingRulesHintsAndUndo() {
        var s = WordLadder.new(12); val top = s.start
        assertTrue(WordLadder.climb(s, top) is WordLadder.Try.Refused)
        assertTrue(WordLadder.climb(s, top.reversed().let { if (it == top) "zzzz".take(top.length) else it }) is WordLadder.Try.Refused)
        assertTrue(WordLadder.climb(s, "q" + top.drop(1)) is WordLadder.Try.Refused || WordBank.isWord("q" + top.drop(1)))
        // Hints alone reach the goal in exactly par steps.
        var n = 0; while (!WordLadder.won(s)) { val h = WordLadder.hint(s)!!; assertTrue(h.words.length < 80); s = (WordLadder.climb(s, h.next) as WordLadder.Try.Climbed).state; n++ }
        assertEquals(s.par, n); assertEquals(3, WordLadder.stars(s), "made par")
        // A detour through a rarer word still gets a hint home.
        var d = WordLadder.new(30); val other = WordBank.words.ofLength(d.start.length).first { WordLadder.oneApart(it, d.start) && it !in WordLadder.graph(d.start.length).index }
        d = (WordLadder.climb(d, other) as WordLadder.Try.Climbed).state; assertNotNull(WordLadder.hint(d)); assertEquals(d.rungs.dropLast(1), WordLadder.undo(d).rungs)
        assertEquals(d, GameSaveJson.decodeFromString(WordLadderState.serializer(), json(d)))
        for (g in 0..2) assertEquals(3 + g, WordLadder.endless(g, 7).start.length)
    }

    @Test fun ladderOnScreen() {
        val g = WordLadderEntry
        for (dark in listOf(false, true)) StepScreen("ladder", g, dark, level = if (dark) 25 else 3).use { s ->
            s.wait(1300); s.shot("start")
            val l = WordLadder.new(if (dark) 25 else 3); val h = WordLadder.hint(l)!!
            repeat(h.place) { s.key(androidx.compose.ui.input.key.Key.DirectionRight) }
            with(WordTestFiles) { s.typeWord(h.next[h.place].toString()) }; s.wait(150); s.shot("climb"); s.wait(600); s.shot("climbed")
            with(WordTestFiles) { s.typeWord("q") }; s.wait(120); s.shot("wrong"); s.wait(800)
        }
        var near = WordLadder.new(5); while (WordLadder.steps(near) < near.par - 1) near = (WordLadder.climb(near, WordLadder.hint(near)!!.next) as WordLadder.Try.Climbed).state
        StepScreen("ladder", g, false, level = 5, save = json(near)).use { s ->
            s.wait(1200); s.shot("near"); val h = WordLadder.hint(near)!!
            repeat(h.place) { s.key(androidx.compose.ui.input.key.Key.DirectionRight) }
            with(WordTestFiles) { s.typeWord(h.next[h.place].toString()) }; s.wait(500); s.shot("win"); s.wait(2600); s.shot("won")
            assertEquals(6, s.store.statsFor(g).currentLevel)
        }
        StepScreen("ladder", g, false, level = 50).use { s -> s.wait(1200); s.tap(.5f, .955f); s.wait(700); s.shot("hint") }
        var long = WordLadder.new(70); repeat(9) { val o = WordBank.words.ofLength(long.start.length).firstOrNull { w -> WordLadder.oneApart(w, WordLadder.current(long)) && w !in long.rungs && w != long.goal }; if (o != null) long = (WordLadder.climb(long, o) as WordLadder.Try.Climbed).state }
        StepScreen("ladder", g, false, level = 70, save = json(long)).use { s -> s.wait(1200); s.shot("long") }
        StepScreen("ladder", g, false, 1280, 800, 1f, level = 70).use { it.wait(1400); it.shot("desk") }
        StepScreen("ladder", g, true, 2340, 1080, 2.75f, level = 70).use { it.wait(1400); it.shot("side") }
        StepScreen("ladder", g, false, 720, 1280, 2.1f, level = 70).use { it.wait(1400); it.shot("small") }
        StepScreen("ladder", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
