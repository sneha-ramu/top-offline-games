package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.WordTestFiles.typeWord
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class KiteGuessTest {
    init { WordTestFiles.load("kite", "dictionary") }
    private val game get() = GameCatalog500.byId("five_letter_guess")!!.copy(id = "kite_letter_guess", title = "Kite Guess", subtitle = "Find the word before the string runs out")
    private fun json(s: KiteGuessState) = GameSaveJson.encodeToString(KiteGuessState.serializer(), s)

    @Test fun topicsAreCleanAndKnown() {
        val ts = KiteGuess.topics
        println("    topics: ${ts.size}, words ${ts.sumOf { it.words.size }}: ${ts.joinToString { "${it.name} ${it.words.size}" }}")
        assertTrue(ts.size >= 15)
        for (t in ts) {
            assertTrue(t.words.size >= 15, t.name); assertTrue(t.what.isNotBlank() && t.what.first().isLowerCase(), t.what)
            assertEquals(t.words.size, t.words.toSet().size, "a word is listed twice in ${t.name}")
            for (w in t.words) { assertTrue(w.length in 3..KiteGuess.Longest, w); assertTrue(WordBank.isWord(w), "$w is not in the dictionary") }
        }
    }

    @Test fun levelsStartEasyAndKeepGoing() {
        for (lv in 1..400) {
            val s = KiteGuess.new(lv, lv * 7 + 1)
            assertTrue(s.word.length in KiteGuess.lengthsFor(lv), "level $lv: ${s.word}"); assertTrue(s.string >= 6)
            assertEquals(lv <= 3, s.given.isNotEmpty()); assertFalse(KiteGuess.over(s))
        }
        assertTrue(KiteGuess.stringFor(1) > KiteGuess.stringFor(60)); assertTrue(KiteGuess.lengthsFor(1).last < KiteGuess.lengthsFor(60).last)
        val words = (1..40).map { KiteGuess.new(5, it).word }.toSet(); assertTrue(words.size >= 25, "retries repeat words: ${words.size}")
        repeat(30) { val e = KiteGuess.endless(it, 0, it + 3); assertTrue(e.endless); assertEquals(7, e.string) }
    }

    @Test fun lettersSlipsAndHints() {
        var s = KiteGuessState("banana", 0, string = 3)
        s = KiteGuess.guess(s, 'a'); assertEquals(0, KiteGuess.misses(s)); assertSame(s, KiteGuess.guess(s, 'a'), "a tried letter counts twice")
        s = KiteGuess.guess(s, 'z'); assertEquals(1, KiteGuess.misses(s)); assertEquals(2, KiteGuess.left(s)); assertEquals("z", KiteGuess.missed(s))
        assertEquals('n', KiteGuess.hintLetter(s)); val h = KiteGuess.useHint(s); assertEquals(1, h.hints); assertTrue(KiteGuess.known(h, 'n')); assertEquals(1, KiteGuess.misses(h))
        assertNull(KiteGuess.hintLetter(h), "a hint gave the last letter away")
        assertTrue(KiteGuess.won(KiteGuess.guess(h, 'b')))
        val lost = KiteGuess.guess(KiteGuess.guess(s, 'q'), 'x'); assertTrue(KiteGuess.lost(lost)); assertSame(lost, KiteGuess.guess(lost, 'b'), "a lost word still takes letters")
        assertEquals(s, GameSaveJson.decodeFromString(KiteGuessState.serializer(), json(s)))
    }

    @Test fun twoPlayersTakeTurns() {
        var s = KiteGuess.choose(0, Tally())
        for (c in "zq") s = KiteGuess.type(s, c)
        assertNotNull(KiteGuess.refuse("zqx")); assertNull(KiteGuess.refuse("lemon"))
        assertNotNull(KiteGuess.refuse("zq")); assertSame(s, KiteGuess.hide(s), "a word that is not real was hidden")
        s = KiteGuess.back(KiteGuess.back(s)); for (c in "lemon") s = KiteGuess.type(s, c); s = s.copy(clue = 1)
        s = KiteGuess.hide(s); assertEquals("lemon", s.word); assertEquals(1, s.topic); assertFalse(s.choosing)
        for (c in "lemon") s = KiteGuess.guess(s, c); assertTrue(KiteGuess.won(s))
        s = KiteGuess.settle(s); assertEquals(Tally(0, 1, 0, 0), s.tally, "the guesser (player 2) should score"); assertSame(s, KiteGuess.settle(s))
        var t = KiteGuess.choose(1, s.tally); for (c in "cat") t = KiteGuess.type(t, c); t = KiteGuess.hide(t)
        for (c in "zqxjvwk") t = KiteGuess.guess(t, c); assertTrue(KiteGuess.lost(t)); t = KiteGuess.settle(t)
        assertEquals(2, t.tally.they, "the setter (player 2) should score when the kite flies away"); assertEquals(0, t.tally.you)
    }

    /** Guesses like a person: common letters first, then letters that fit the pattern among the words of the topic. */
    private fun play(start: KiteGuessState, smart: Boolean, rng: Random): KiteGuessState {
        var s = start; val order = "etaoinshrdlucmfwypvbgkqjxz"
        while (!KiteGuess.over(s)) {
            val pool = if (smart) KiteGuess.topics[s.topic].words.filter { w -> w.length == s.word.length && w.indices.all { i -> val c = w[i]; if (KiteGuess.known(s, s.word[i])) c == s.word[i] else !KiteGuess.known(s, c) } } else emptyList()
            val c = if (pool.isNotEmpty() && rng.nextFloat() < .8f) pool.flatMap { it.toSet() }.filter { !KiteGuess.known(s, it) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: order.first { !KiteGuess.known(s, it) }
                else order.filter { !KiteGuess.known(s, it) }.let { it[minOf(it.length - 1, rng.nextInt(3))] }
            s = KiteGuess.guess(s, c)
        }
        return s
    }

    @Test fun botsFindTheWords() {
        for ((lv, need) in listOf(1 to .85f, 8 to .7f, 30 to .45f, 80 to .4f)) {
            val r = Random(lv); val n = 120
            val smart = (1..n).count { KiteGuess.won(play(KiteGuess.new(lv, it * 13), true, r)) } / n.toFloat()
            val plain = (1..n).count { KiteGuess.won(play(KiteGuess.new(lv, it * 13), false, r)) } / n.toFloat()
            println("    level $lv: a thinking player wins ${(smart * 100).toInt()}%, a letters-only player ${(plain * 100).toInt()}%")
            assertTrue(smart >= need, "level $lv too hard: $smart")
        }
    }

    @Test fun kiteOnScreen() {
        val g = game
        for (dark in listOf(false, true)) {
            val start = KiteGuess.new(if (dark) 12 else 2, 5)
            StepScreen("kite", g, dark, level = start.level, save = json(start)).use { s ->
                s.wait(900); s.shot("start"); s.wait(2600)
                val hit = start.word.first { !KiteGuess.known(start, it) }; s.typeWord(hit.toString()); s.wait(140); s.shot("flip"); s.wait(500)
                val miss = "zqxjvwkyfbpg".first { it !in start.word }; s.typeWord(miss.toString()); s.wait(380); s.shot("miss"); s.wait(900)
                s.shot("after")
            }
        }
        // One letter from the end: type it and the level is won.
        val near = KiteGuess.new(6, 9).let { b -> var s = b; for (c in b.word.toSet().drop(1)) s = KiteGuess.guess(s, c); KiteGuess.guess(s, 'z'.takeIf { it !in b.word } ?: 'q') }
        StepScreen("kite", g, false, level = 6, save = json(near)).use { s ->
            s.wait(1200); s.typeWord(near.word.first { !KiteGuess.known(near, it) }.toString()); s.wait(900); s.shot("win"); s.wait(2600); s.shot("won")
            assertEquals(7, s.store.statsFor(g).currentLevel)
        }
        // One slip from losing.
        val edge = KiteGuess.new(9, 4).let { b -> var s = b; for (c in "zqxjvwkyfbpg".filter { it !in b.word }.take(b.string - 1)) s = KiteGuess.guess(s, c); s }
        StepScreen("kite", g, true, level = 9, save = json(edge)).use { s ->
            s.wait(1200); s.shot("edge"); s.typeWord("zqxjvwkyfbpgm".first { it !in edge.word && !KiteGuess.known(edge, it) }.toString()); s.wait(1300); s.shot("away"); s.wait(3000); s.shot("lost")
        }
        StepScreen("kite", g, false, endless = true, save = json(KiteGuess.endless(4, 820, 11))).use { s -> s.wait(1200); s.shot("endless"); s.tap(.18f, .955f); s.wait(600); s.shot("hint") }
        // Two players: switch, set a word, hand over and guess.
        StepScreen("kite", g, false, level = 3).use { s ->
            s.wait(1200); s.tap(.83f, .955f); s.wait(1200); s.shot("friends"); s.key(Key.Enter); s.wait(600)
            s.typeWord("lemon"); s.wait(300); s.shot("typed"); s.key(Key.Enter); s.wait(900); s.shot("handover"); s.key(Key.Enter); s.wait(900)
            s.typeWord("eaz"); s.wait(900); s.shot("guessing")
        }
        StepScreen("kite", g, false, 1280, 800, 1f, level = 20).use { it.wait(1400); it.shot("desk") }
        StepScreen("kite", g, true, 2340, 1080, 2.75f, level = 20).use { it.wait(1400); it.shot("side") }
        StepScreen("kite", g, false, 720, 1280, 2.1f, level = 40).use { it.wait(1400); it.shot("small") }
        StepScreen("kite", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
