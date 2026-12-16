package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTime

class AnagramTilesTest {
    init { WordTestFiles.load("common", "dictionary") }
    private fun json(s: AnagramTilesState) = GameSaveJson.encodeToString(AnagramTilesState.serializer(), s)
    private fun spell(s: AnagramTilesState, w: String) = AnagramTiles.placesFor(s.rack, w)

    @Test fun racksAreFairAndVaried() {
        val t = measureTime { for (lv in 1..200) AnagramTiles.new(lv) }; println("    200 racks in $t")
        val bases = HashSet<String>()
        for (lv in 1..200) {
            val s = AnagramTiles.new(lv); bases += s.base
            assertEquals(AnagramTiles.tilesFor(lv), s.rack.length); assertNotEquals(s.base, s.rack)
            val all = AnagramTiles.answers(s.rack); assertTrue(s.base in all); assertTrue(s.goal <= all.size * 55 / 100 + 1, "goal $lv")
            assertTrue(s.goal in 3..14)
        }
        println("    ${bases.size} different long words in 200 levels; level 1 ${AnagramTiles.new(1).base}, goal ${AnagramTiles.new(1).goal}; level 100 goal ${AnagramTiles.new(100).goal}")
        assertTrue(bases.size >= 120)
    }

    @Test fun wordsScoreAndHintsLead() {
        var s = AnagramTiles.new(7)
        assertTrue(AnagramTiles.send(s, listOf(0, 1)) is AnagramTiles.Try.Refused)
        val word = AnagramTiles.answers(s.rack).last(); val t = AnagramTiles.send(s, spell(s, word)) as AnagramTiles.Try.Found
        assertEquals(AnagramTiles.points(word, s.base), t.points); s = t.state
        assertTrue(AnagramTiles.send(s, spell(s, word)) is AnagramTiles.Try.Refused, "no twice")
        val all = AnagramTiles.send(s, spell(s, s.base)) as AnagramTiles.Try.Found; assertTrue(all.all); assertTrue(all.points >= 50)
        assertEquals(all.state, GameSaveJson.decodeFromString(AnagramTilesState.serializer(), json(all.state)))
        // A bot that only follows hints reaches the goal on every level tried.
        for (lv in listOf(1, 5, 20, 40, 80, 150)) {
            var b = AnagramTiles.new(lv); var last: AnagramTiles.Hint? = null; var n = 0
            while (!AnagramTiles.won(b)) { val h = AnagramTiles.hint(b, last)!!; assertTrue(h.words.length < 80); last = h; b = (AnagramTiles.send(b, spell(b, h.word)) as AnagramTiles.Try.Found).state; n++ }
            assertTrue(n == b.goal)
        }
        val e = AnagramTiles.endless(2, 5); assertEquals(8, e.rack.length)
    }

    @Test fun anagramOnScreen() {
        val g = GameCatalog500.byId("anagram_tile_sprint")!!
        for (dark in listOf(false, true)) StepScreen("anagram", g, dark, level = if (dark) 30 else 2).use { s ->
            s.wait(1300); s.shot("start")
            val b = AnagramTiles.new(if (dark) 30 else 2); val w = AnagramTiles.answers(b.rack).first { it.length == 3 }
            with(WordTestFiles) { s.typeWord(w) }
            s.wait(500); s.shot("picked"); s.key(androidx.compose.ui.input.key.Key.Enter); s.wait(300); s.shot("played"); s.wait(900)
        }
        // One word from the goal, with a few found.
        var near = AnagramTiles.new(4); for (w in AnagramTiles.answers(near.rack).filter { it != near.base }.take(near.goal - 1)) near = (AnagramTiles.send(near, spell(near, w)) as AnagramTiles.Try.Found).state
        StepScreen("anagram", g, false, level = 4, save = json(near)).use { s ->
            s.wait(1200); s.shot("near")
            with(WordTestFiles) { s.typeWord(near.base) }
            s.wait(400); s.shot("long"); s.key(androidx.compose.ui.input.key.Key.Enter); s.wait(500); s.shot("win"); s.wait(2600); s.shot("won")
            assertEquals(5, s.store.statsFor(g).currentLevel)
        }
        StepScreen("anagram", g, false, level = 20).use { s -> s.wait(1200); s.tap(.62f, .955f); s.wait(700); s.shot("hint") }
        StepScreen("anagram", g, false, 1280, 800, 1f, level = 70).use { it.wait(1400); it.shot("desk") }
        StepScreen("anagram", g, true, 2340, 1080, 2.75f, level = 70).use { it.wait(1400); it.shot("side") }
        StepScreen("anagram", g, false, 720, 1280, 2.1f, level = 70).use { it.wait(1400); it.shot("small") }
        StepScreen("anagram", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
