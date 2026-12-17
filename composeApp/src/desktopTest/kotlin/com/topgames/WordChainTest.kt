package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.WordTestFiles.typeWord
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class WordChainTest {
    init { WordTestFiles.load("common", "dictionary") }
    private val game get() = GameCatalog500.byId("five_letter_guess")!!.copy(id = "word_chain_link", title = "Word Chain", subtitle = "Each word starts with the last letter")
    private fun json(s: WordChainState) = GameSaveJson.encodeToString(WordChainState.serializer(), s)
    private fun chain(vararg w: String, turn: Int = 0, left: Float = 20f, level: Int = 2, mode: Int = WordChain.LEVELS) =
        WordChainState(w.mapIndexed { i, x -> ChainLink(x, if (i == 0) -1 else (i + 1) % 2) }, turn, left, 20f, level = level, mode = mode, seed = 5)

    @Test fun rules() {
        val s = chain("apple")
        assertEquals('e', WordChain.need(s))
        assertNotNull(WordChain.refuse(s, "tree")); assertNotNull(WordChain.refuse(s, "ex")); assertNotNull(WordChain.refuse(s, "eqzzk")); assertNull(WordChain.refuse(s, "eagle"))
        val t = WordChain.play(s, "eagle"); assertEquals(1, t.turn); assertEquals('e', WordChain.need(t)); assertNotNull(WordChain.refuse(t, "eagle"), "a word came twice")
        assertEquals(WordChain.turnFor(2, 2), t.left); assertEquals(50, t.score)
        // Typing fills in the needed letter first.
        var d = WordChain.type(s, 'a'); assertEquals("ea", d.draft); d = WordChain.type(s, 'e'); assertEquals("e", d.draft); assertEquals("", WordChain.back(d).draft)
        // Time running out breaks the chain for whoever's turn it is.
        val late = WordChain.tick(t, 30f); assertTrue(WordChain.over(late)); assertEquals(1, late.loser); assertTrue(WordChain.youWon(late))
        assertTrue(WordChain.over(WordChain.giveUp(s))); assertEquals(0, WordChain.giveUp(s).loser)
        // Endless winds the clock back up, never past its start.
        val e = WordChain.play(chain("apple", left = 10f, mode = WordChain.ENDLESS), "elephant"); assertEquals(0, e.turn); assertTrue(e.left > 10f && e.left <= WordChain.EndlessStart)
        // Two players: the loser's rival scores.
        val f = WordChain.settle(WordChain.tick(chain("apple", turn = 1, mode = WordChain.FRIENDS), 99f)); assertEquals(Tally(1, 0, 0, 1), f.tally)
        val h = WordChain.hint(s); assertTrue(h.draft.startsWith("e") && WordChain.refuse(s, h.draft) == null); assertEquals(1, h.hints)
        assertEquals(s, GameSaveJson.decodeFromString(WordChainState.serializer(), json(s)))
    }

    @Test fun everyLetterHasWords() {
        val by = WordChain.byStart()
        for (c in 'a'..'z') if (c !in "qxz") assertTrue((by[c]?.size ?: 0) >= 8, "few words start with $c: ${by[c]?.size}")
        for (lv in 1..60) assertTrue(WordChain.turnFor(lv, 1) >= 10f && WordChain.turnFor(lv, 80) >= 7.5f)
    }

    /** A person who knows [vocab] of the everyday words and needs [think] seconds. Plays the level against the computer. */
    private fun match(level: Int, vocab: Float, think: Float, seed: Int): WordChainState {
        val r = Random(seed); var s = WordChain.new(level, seed); var n = 0
        while (!WordChain.over(s) && n++ < 400) {
            if (s.turn == 0) {
                val pool = WordChain.byStart()[WordChain.need(s)].orEmpty().filter { !WordChain.used(s, it) && r.nextFloat() < vocab }
                val t = think * (.6f + r.nextFloat() * .9f)  // some words come quickly, some slowly
                s = if (pool.isEmpty() || t >= s.left) WordChain.tick(s, 99f) else WordChain.play(WordChain.tick(s, t), pool[r.nextInt(pool.size)])
            } else s = WordChain.computerWord(s, r)?.let { WordChain.play(WordChain.tick(s, 2f), it) } ?: WordChain.giveUp(s)
        }
        return s
    }

    @Test fun computerGrowsStronger() {
        val rates = listOf(1, 8, 20, 40).map { lv -> lv to (1..120).count { WordChain.youWon(match(lv, .5f, 6f, it)) } / 120f }
        for ((lv, w) in rates) println("    level $lv: a player who knows half the words wins ${(w * 100).toInt()}%")
        assertTrue(rates[0].second >= .75f); assertTrue(rates.last().second >= .25f, "late levels are too hard"); assertTrue(rates[0].second > rates.last().second)
    }

    @Test fun chainOnScreen() {
        val g = game
        for (dark in listOf(false, true)) {
            val s0 = chain("apple", "eagle", "earth", left = 18f, level = if (dark) 14 else 3)
            StepScreen("chain", g, dark, level = s0.level, save = json(s0)).use { s ->
                s.wait(600); s.shot("start"); s.wait(2400); s.typeWord("horse"); s.wait(200); s.shot("typed"); s.key(Key.Enter); s.wait(300); s.shot("linked"); s.wait(2600); s.shot("computer")
            }
        }
        // A word that is not allowed shakes; the clock ends the level when it runs out.
        StepScreen("chain", g, false, level = 4, save = json(chain("apple", "eagle", left = 6f, level = 4))).use { s ->
            s.wait(2600); s.typeWord("eagle"); s.key(Key.Enter); s.wait(150); s.shot("refused"); s.wait(4200); s.shot("broke"); s.wait(2600); s.shot("lost")
        }
        // The computer stuck on its last loop: the level is won.
        StepScreen("chain", g, false, level = 2, save = json(chain("apple", "eagle", "earth", turn = 1, left = .6f, level = 2))).use { s ->
            s.wait(2600); s.shot("win"); s.wait(2600); s.shot("won"); assertEquals(3, s.store.statsFor(g).currentLevel)
        }
        StepScreen("chain", g, false, endless = true, save = json(chain("apple", "eagle", left = 22f, mode = WordChain.ENDLESS))).use { s -> s.wait(2600); s.tap(.25f, .955f); s.wait(400); s.shot("endless") }
        // Two players: switch on, play a word each.
        StepScreen("chain", g, true, level = 3).use { s ->
            s.wait(900); s.tap(.75f, .955f); s.wait(2800); s.shot("friends")
        }
        StepScreen("chain", g, false, 1280, 800, 1f, level = 20, save = json(chain("apple", "eagle", "earth", "hat", "tree", level = 20))).use { it.wait(2600); it.shot("desk") }
        StepScreen("chain", g, true, 2340, 1080, 2.75f, level = 20, save = json(chain("apple", "eagle", "earth", "hat", level = 20))).use { it.wait(2600); it.shot("side") }
        StepScreen("chain", g, false, 720, 1280, 2.1f, level = 40, save = json(chain("apple", "eagle", "earth", "hat", "tree", "elephant", level = 40))).use { it.wait(2600); it.shot("small") }
        StepScreen("chain", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
