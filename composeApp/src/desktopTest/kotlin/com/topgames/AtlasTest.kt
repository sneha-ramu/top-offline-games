package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class AtlasTest {
    private val game get() = GameCatalog500.byId("world_atlas_trivia")!!
    private fun json(s: AtlasState) = GameSaveJson.encodeToString(AtlasState.serializer(), s)

    @Test fun everyQuestionIsWellMade() {
        println("    ${Atlas.size} questions")
        assertTrue(Atlas.size >= 600)
        val texts = HashSet<String>(); val perTopic = IntArray(4); val perTier = IntArray(4)
        for (id in 0 until Atlas.size) {
            val q = Atlas.question(id); perTopic[q.topic]++; perTier[q.tier]++
            assertEquals(4, q.choices.size, q.text); assertEquals(4, q.choices.toSet().size, "same answer twice: ${q.text} ${q.choices}")
            assertTrue(q.answer in 0..3); assertTrue(q.choices.all { it.isNotBlank() && it.length <= 40 }, q.text)
            assertTrue(texts.add(q.text), "asked twice: ${q.text}")
            assertTrue(q.fact.length in 10..200, q.fact); assertFalse("AI" in q.text.split(' ') || " -- " in q.text)
            q.spot?.let { (la, lo) -> assertTrue(la in -60f..80f && lo in -180f..180f) }
        }
        println("    by topic ${perTopic.toList()}, by tier ${perTier.drop(1)}")
        assertTrue(perTopic.all { it >= 90 }); assertTrue(perTier.drop(1).all { it >= 120 })
    }

    @Test fun roundsAreFairAndFresh() {
        val seen = HashSet<Int>(); var repeats = 0
        for (l in 1..30) {
            val ids = Atlas.levelItems(l); assertEquals(10, ids.size); assertEquals(10, ids.toSet().size, "level $l asks one twice")
            for (id in ids) if (!seen.add(id)) repeats++
            assertNotEquals(ids, Atlas.levelItems(l, 1), "a retry brings new questions")
        }
        println("    repeats over the first 30 levels: $repeats")
        assertTrue(repeats < 15)
        val easy = Atlas.levelItems(1).map { Atlas.question(it).tier }; assertTrue(easy.count { it == 1 } >= 7)
        // Play a round: right, wrong, then the fifty-fifty; then the review and the result.
        var s = Atlas.new(4)
        for (i in 0 until 10) {
            val q = Atlas.current(s)
            if (i == 2) { s = Atlas.cutTwo(s); assertEquals(2, s.cut.size); assertFalse(q.answer in s.cut); assertSame(s, Atlas.choose(s, s.cut[0])) }
            s = Atlas.choose(s, if (i == 5 || i == 6) (q.answer + 1) % 4 else q.answer)
            assertSame(s, Atlas.choose(s, q.answer), "a second answer does nothing")
            s = Atlas.next(s)
        }
        assertTrue(s.reviewing); assertEquals(8, Atlas.right(s)); assertEquals(2, Atlas.missed(s).size); assertTrue(Atlas.won(s)); assertEquals(2, Atlas.stars(s))
        assertEquals(s, GameSaveJson.decodeFromString(AtlasState.serializer(), json(s)))
        // Endless keeps going, keeps to a chosen topic and grows harder.
        var e = Atlas.endless(9, 1); val tiers = ArrayList<Int>(); val ids = ArrayList<Int>()
        repeat(150) { val q = Atlas.current(e); assertEquals(1, q.topic); tiers += q.tier; ids += q.id; e = Atlas.next(Atlas.choose(e, q.answer)) }
        assertEquals(150, e.bestStreak); assertTrue(ids.toSet().size >= 85, "endless repeats too soon")
        assertTrue(tiers.takeLast(50).average() > tiers.take(20).average())
    }

    @Test fun atlasOnScreen() {
        for (dark in listOf(false, true)) StepScreen("atlas", game, dark, level = if (dark) 18 else 1).use { s ->
            s.wait(1400); s.shot("start")
            val st = Atlas.new(if (dark) 18 else 1); val q = Atlas.current(st)
            val keys = listOf(Key.One, Key.Two, Key.Three, Key.Four)
            s.key(keys[if (dark) (q.answer + 1) % 4 else q.answer]); s.wait(350); s.shot("picked"); s.wait(1600); s.shot("fact")
            s.key(Key.Enter); s.wait(900); s.key(Key.H); s.wait(500); s.shot("fifty")
        }
        // A capital question shows the place once answered.
        val cap = (0 until Atlas.size).first { Atlas.question(it).spot != null && Atlas.question(it).text.startsWith("What is the capital of Japan") }
        val capState = AtlasState(level = 2, items = listOf(cap) + Atlas.levelItems(2).take(9))
        StepScreen("atlas", game, false, level = 2, save = json(capState)).use { s -> s.wait(900); s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[Atlas.question(cap).answer]); s.wait(2600); s.shot("pin") }
        // The review at the end of a round, and finishing it.
        var r = Atlas.new(3); for (i in 0 until 10) { val q = Atlas.current(r); r = Atlas.choose(r, if (i % 3 == 0) (q.answer + 1) % 4 else q.answer); if (i < 9) r = Atlas.next(r) }
        StepScreen("atlas", game, false, level = 3, save = json(r)).use { s ->
            s.wait(900); s.key(Key.Enter); s.wait(900); s.shot("review"); s.key(Key.Enter); s.wait(2500); s.shot("won")
            assertEquals(4, s.store.statsFor(game).currentLevel)
        }
        StepScreen("atlas", game, false, level = 1, endless = true).use { s -> s.wait(1200); s.shot("endless") }
        StepScreen("atlas", game, false, 1280, 800, 1f, level = 6).use { it.wait(1400); it.shot("desk") }
        StepScreen("atlas", game, true, 2340, 1080, 2.75f, level = 6).use { it.wait(1400); it.shot("side") }
        StepScreen("atlas", game, false, 720, 1280, 2.1f, level = 6).use { it.wait(1400); it.shot("small") }
        StepScreen("atlas", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
