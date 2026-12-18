package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.max
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTime

class WordBloomTest {
    init { WordTestFiles.load("common", "dictionary") }
    private val game get() = GameCatalog500.byId("letter_wheel")!!.copy(id = "word_bloom_garden", title = "Word Bloom", subtitle = "Trace the petals, grow the garden")
    private fun json(s: WordBloomState) = GameSaveJson.encodeToString(WordBloomState.serializer(), s)

    @Test fun flowersAreFair() {
        var slowest = 0L
        for (level in listOf(1, 2, 5, 6, 12, 16, 30, 80, 200)) for (seed in listOf(1, 7, 99)) {
            lateinit var s: WordBloomState
            val ms = measureTime { s = WordBloom.make(level, seed + level * 7, false, WordCommon.all(), WordCommon.prefixes()) }.inWholeMilliseconds; slowest = max(slowest, ms)
            assertEquals(WordBloom.petals(level, false, 0), s.size)
            assertTrue(s.targets.size >= 3, "level $level has only ${s.targets}")
            assertEquals(s.size + 1, s.targets.maxOf { it.length }, "the long word is there: ${s.targets}")
            // Every garden word can be traced on the flower, and is an everyday word.
            for (w in s.targets) { assertNotNull(WordBloom.trace(w, s.ring, s.heart), "$w cannot be traced on ${s.ring}/${s.heart}"); assertTrue(w in WordCommon.all()) }
            // Turning the flower keeps every word traceable.
            var t = s; repeat(5) { t = WordBloom.spin(t, Random(it)); for (w in s.targets) assertNotNull(WordBloom.trace(w, t.ring, t.heart), "$w lost after a turn") }
            if (seed == 1) println("level $level: ${s.ring.uppercase()} / ${s.heart.uppercaseChar()} -> ${s.targets}")
        }
        println("slowest flower $slowest ms"); assertTrue(slowest < 1500)
        for (g in listOf(0, 5, 20)) { val s = WordBloom.make(1, 4 + g, true, WordCommon.all(), WordCommon.prefixes(), g); assertTrue(s.endless && s.targets.size >= 3) }
    }

    @Test fun wordsCountRight() {
        val s = WordBloom.make(3, 11, false, WordCommon.all(), WordCommon.prefixes())
        val w = s.targets.first()
        val (a, r) = WordBloom.submit(s, w) { WordBank.isWord(it) }; assertEquals(BloomResult.GARDEN, r); assertTrue(w in a.found)
        assertEquals(BloomResult.AGAIN, WordBloom.submit(a, w) { WordBank.isWord(it) }.second)
        assertEquals(BloomResult.NOT_A_WORD, WordBloom.submit(a, "qzxv") { WordBank.isWord(it) }.second)
        assertEquals(BloomResult.SHORT, WordBloom.submit(a, "at") { WordBank.isWord(it) }.second)
        // A real word that is not a garden word is a bonus and earns a seed.
        val extra = WordBloom.traceable(s.ring, s.heart, WordPrefixes(WordBank.words.ofLength(3) + WordBank.words.ofLength(4) + WordBank.words.ofLength(5))).keys.firstOrNull { it !in s.targets }
        if (extra != null) { val (b, rb) = WordBloom.submit(a, extra) { WordBank.isWord(it) }; assertEquals(BloomResult.BONUS, rb); assertEquals(a.seeds + 1, b.seeds) }
        // Hints show letters until a word is whole, and then it counts.
        var h = s; var guard = 0; while (!h.done && guard++ < 200) h = WordBloom.hint(h).first
        assertTrue(h.done, "hints always lead to the end"); assertEquals(1, WordBloom.stars(h))
        assertEquals(s, GameSaveJson.decodeFromString(WordBloomState.serializer(), json(s)))
        // Touching: the ring wraps round; the heart touches all.
        assertTrue(WordBloom.touching(0, 5, 6)); assertTrue(WordBloom.touching(6, 3, 6)); assertFalse(WordBloom.touching(0, 2, 6))
    }

    @Test fun playOnScreen() {
        val g = game
        val s = WordBloom.make(2, 2 * 7 + 3, false, WordCommon.all(), WordCommon.prefixes())
        GameScreen("bloom", g, false, level = 2).use { v -> v.wait(1500); v.shot("start") }
        val some = s.copy(found = s.targets.take(2), bonus = listOf("bonus"), seeds = 4, shown = s.shown.mapIndexed { i, x -> if (i == s.targets.size - 1) 1 else x })
        GameScreen("bloom", g, true, level = 2, save = json(some)).use { v -> v.wait(1500); v.shot("dark") }
        GameScreen("bloom", g, false, level = 2, save = json(some)).use { v -> v.wait(900); v.shot("some") }
        GameScreen("bloom", g, false, 1280, 800, 1f, level = 2, save = json(some)).use { it.wait(1200); it.shot("desk") }
        GameScreen("bloom", g, false, 2340, 1080, 2.75f, level = 2, save = json(some)).use { it.wait(1200); it.shot("side") }
        GameScreen("bloom", g, false, 720, 1280, 2.1f, level = 16).use { it.wait(1500); it.shot("small") }
        for (i in 0..2) GameScreen("bloom", g, i == 2, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
