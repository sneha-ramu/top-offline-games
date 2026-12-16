package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import java.io.File
import kotlin.test.*
import kotlin.time.measureTimedValue

/** Reads the word files straight from the project, as the app would from its resources. */
object WordTestFiles {
    fun load(vararg names: String) {
        for (n in names) if (!WordBank.has(n)) {
            val f = listOf("src/commonMain/composeResources/files/words/$n.txt", "composeApp/src/commonMain/composeResources/files/words/$n.txt").map(::File).first { it.exists() }
            WordBank.install(n, f.readText())
        }
    }
    val keys: Map<Char, Key> = mapOf('a' to Key.A, 'b' to Key.B, 'c' to Key.C, 'd' to Key.D, 'e' to Key.E, 'f' to Key.F, 'g' to Key.G, 'h' to Key.H, 'i' to Key.I, 'j' to Key.J, 'k' to Key.K, 'l' to Key.L, 'm' to Key.M,
        'n' to Key.N, 'o' to Key.O, 'p' to Key.P, 'q' to Key.Q, 'r' to Key.R, 's' to Key.S, 't' to Key.T, 'u' to Key.U, 'v' to Key.V, 'w' to Key.W, 'x' to Key.X, 'y' to Key.Y, 'z' to Key.Z)
    fun StepScreen.typeWord(w: String) { for (c in w) key(keys.getValue(c)) }
}

class FiveGuessTest {
    init { WordTestFiles.load("dictionary", "answers5") }

    @Test fun wordsAreFairAndKnown() {
        val (set, t) = measureTimedValue { WordSet.parse(WordBank.text("dictionary")) }
        println("    dictionary: ${set.size} words, read in ${t.inWholeMilliseconds} ms")
        val all = FiveGuess.tiers.flatten(); assertEquals(all.size, all.toSet().size, "an answer is listed twice")
        println("    answers: ${FiveGuess.tiers.map { it.size }}")
        for (w in all) { assertTrue(w.length == 5 && w.all { it in 'a'..'z' }, w); assertTrue(w in set, "$w is not in the dictionary") }
        for (w in listOf("tears", "cakes", "plays", "baked", "house", "crane", "email")) assertTrue(w in set, w)
        for (w in listOf("xqzzv", "aaaaa", "fucks")) assertFalse(w in set, w)
        assertTrue(set.ofLength(5).size > 9000)
    }

    @Test fun coloursCountEachLetterOnce() {
        fun m(g: String, a: String) = FiveGuess.marks(g, a).joinToString("")
        assertEquals("22222", m("crane", "crane"))
        assertEquals("10000", m("speed", "abyss"))
        assertEquals("12000", m("eerie", "level"))
        assertEquals("20100", m("lolly", "level"))
        assertEquals("00222", m("geese", "these"))
        val two = FiveGuess.marks("emcee", "crane"); assertEquals(listOf(0, 0, 1, 0, 2), two.toList())
    }

    @Test fun rulesForTyping() {
        var s = FiveGuess.new(1); val a = s.answer
        for (c in "zzzzzz") s = FiveGuess.type(s, c); assertEquals("zzzzz", s.typed)
        assertTrue(FiveGuess.send(s) is FiveGuess.Try.Refused)
        s = FiveGuess.back(s); assertTrue(FiveGuess.send(s) is FiveGuess.Try.Refused)
        s = s.copy(typed = a); val t = FiveGuess.send(s); assertTrue(t is FiveGuess.Try.Taken); assertTrue(FiveGuess.won(t.state))
        assertEquals(t.state, GameSaveJson.decodeFromString(FiveGuessState.serializer(), GameSaveJson.encodeToString(FiveGuessState.serializer(), t.state)))
        // Hard mode: a found letter must be used again.
        val h = FiveGuessState("smart", guesses = listOf("plant"), hard = true)
        assertNotNull(FiveGuess.hardRule(h, "clown")); assertNull(FiveGuess.hardRule(h, "start")); assertTrue(FiveGuess.send(h.copy(typed = "chops")) is FiveGuess.Try.Refused)
        assertEquals("Keep the A in the third place", FiveGuess.hardRule(h, "atoms"))
    }

    /** A careful player: always tries a word that still fits everything seen so far. Early levels must be won easily. */
    @Test fun aCarefulPlayerWins() {
        val answers = FiveGuess.tiers.flatten()
        for (range in listOf(1..40, 41..120, 121..400)) {
            var won = 0; var tries = 0; var n = 0
            for (level in range) {
                var s = FiveGuess.new(level); val r = kotlin.random.Random(level)
                while (!FiveGuess.over(s)) { val k = FiveGuess.known(s); val fit = answers.filter { FiveGuess.fits(k, it) && it !in s.guesses }; s = (FiveGuess.send(s.copy(typed = fit[r.nextInt(fit.size)])) as FiveGuess.Try.Taken).state }
                n++; if (FiveGuess.won(s)) { won++; tries += s.guesses.size }
            }
            println("    levels $range: won $won of $n, ${"%.2f".format(tries / won.toFloat())} tries on average")
            assertTrue(won >= n * .9f, "too hard at $range")
        }
    }

    /** Only hints and nothing else: every hint is true and the word is always found. */
    @Test fun hintsAlwaysTellTheTruth() {
        for (level in (1..80) + listOf(150, 151, 300, 999)) {
            var s = FiveGuess.new(level); var asks = 0
            s = (FiveGuess.send(s.copy(typed = "crane")) as? FiveGuess.Try.Taken)?.state ?: s
            while (!FiveGuess.over(s)) {
                val h = assertNotNull(FiveGuess.hint(s), "level $level"); assertTrue(h.words.length <= 110, h.words); assertTrue(asks++ < 20, "level $level loops")
                if (!h.wrong) assertEquals(s.answer[h.place], h.letter, h.words)
                s = FiveGuess.follow(FiveGuess.asked(s), h)
                if (!h.wrong && s.shown.size + (0 until 5).count { i -> s.guesses.any { it[i] == s.answer[i] } && i !in s.shown } >= 5 || s.shown.size == 5) {
                    val w = (0 until 5).map { s.shown[it] ?: s.answer[it] }.joinToString(""); s = (FiveGuess.send(s.copy(typed = w)) as FiveGuess.Try.Taken).state
                }
            }
            assertTrue(FiveGuess.won(s), "level $level")
        }
        // A typed letter known to be absent is pointed out first.
        val s = FiveGuessState("smart", guesses = listOf("plonk"), typed = "sl")
        val h = FiveGuess.hint(s)!!; assertTrue(h.wrong); assertEquals(1, h.place); assertEquals("s", FiveGuess.follow(s, h).typed)
    }

    @Test fun levelsChangeWordsAndRiseGently() {
        val early = (1..25).map { FiveGuess.answerFor(it) }; assertTrue(early.toSet().size >= 24); assertTrue(early.all { it in FiveGuess.tiers[0] })
        assertNotEquals(FiveGuess.answerFor(7, 0), FiveGuess.answerFor(7, 1))
        val late = (300..400).map { FiveGuess.answerFor(it) }; assertTrue(late.any { it in FiveGuess.tiers[2] } && late.any { it in FiveGuess.tiers[0] })
        assertEquals(FiveGuess.daily(20000).answer, FiveGuess.daily(20000).answer); assertNotEquals(FiveGuess.daily(20000).answer, FiveGuess.daily(20001).answer)
    }

    private fun json(s: FiveGuessState) = GameSaveJson.encodeToString(FiveGuessState.serializer(), s)

    @Test fun fiveOnScreen() = with(WordTestFiles) {
        val g = GameCatalog500.byId("five_letter_guess")!!
        for (dark in listOf(false, true)) {
            val level = if (dark) 30 else 3; val st = FiveGuess.new(level)
            StepScreen("five", g, dark, level = level).use { s ->
                s.wait(1200); s.shot("start"); s.typeWord("plan"); s.wait(200); s.shot("typing"); s.typeWord("t"); s.key(Key.Enter); s.wait(700); s.shot("flipping"); s.wait(1600); s.shot("tried")
                s.typeWord("xqzzv"); s.key(Key.Enter); s.wait(250); s.shot("notword"); repeat(5) { s.key(Key.Backspace) }
                s.typeWord("cr"); s.wait(800)
            }
        }
        val mid = FiveGuessState("smart", guesses = listOf("plant", "stair"), level = 9)
        StepScreen("five", g, false, level = 9, save = json(mid)).use { s -> s.wait(1000); s.typeWord("smart"); s.key(Key.Enter); s.wait(1700); s.shot("lastflip"); s.wait(900); s.shot("win"); s.wait(2600); s.shot("won"); assertEquals(10, s.store.statsFor(g).currentLevel) }
        val lost = FiveGuessState("smart", guesses = listOf("plant", "stair", "start", "scarf", "swart"), level = 4)
        StepScreen("five", g, true, level = 4, save = json(lost)).use { s -> s.wait(1000); s.typeWord("smalt"); s.key(Key.Enter); s.wait(2600); s.shot("lost"); s.wait(1500); s.shot("lostcard") }
        StepScreen("five", g, false, level = 12, save = json(FiveGuessState(FiveGuess.answerFor(12), guesses = listOf("crane"), level = 12))).use { s -> s.wait(1000); s.shot("beforehint"); s.tap(.12f, .955f); s.wait(700); s.shot("hint"); s.tap(.75f, .955f); s.wait(600); s.shot("hinted"); s.tap(.87f, .955f); s.wait(600); s.shot("stats") }
        StepScreen("five", g, false, level = 1, endless = true, save = json(FiveGuessState("smart", guesses = listOf("plant", "stair"), endless = true, grade = 1, streak = 3, done = 5))).use { s -> s.wait(1000); s.typeWord("smart"); s.key(Key.Enter); s.wait(5200); s.shot("next") }
        StepScreen("five", g, false, 1280, 800, 1f, level = 8, save = json(FiveGuessState(FiveGuess.answerFor(8), guesses = listOf("crane", "sloth"), level = 8, typed = "pi"))).use { it.wait(1200); it.shot("desk") }
        StepScreen("five", g, true, 2340, 1080, 2.75f, level = 8, save = json(FiveGuessState(FiveGuess.answerFor(8), guesses = listOf("crane", "sloth"), level = 8))).use { it.wait(1200); it.shot("side") }
        StepScreen("five", g, false, 720, 1280, 2.1f, level = 8, save = json(FiveGuessState(FiveGuess.answerFor(8), guesses = listOf("crane", "sloth"), level = 8))).use { it.wait(1200); it.shot("small") }
        StepScreen("five", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2300); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
