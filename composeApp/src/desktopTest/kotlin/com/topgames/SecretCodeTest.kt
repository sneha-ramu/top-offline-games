package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.WordTestFiles.typeWord
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SecretCodeTest {
    init { WordTestFiles.load("proverbs") }
    private val game get() = GameCatalog500.byId("five_letter_guess")!!.copy(id = "cipher_quotes", title = "Secret Code", subtitle = "Crack the sayings written in symbols")
    private fun json(s: SecretCodeState) = GameSaveJson.encodeToString(SecretCodeState.serializer(), s)
    /** The letters to type, in the order the game moves through the symbols, to solve it. */
    private fun answer(s0: SecretCodeState): String { var s = s0; val sb = StringBuilder(); var n = 0
        while (!SecretCode.solved(s) && n++ < 40) { val c = SecretCode.letterOf(s, s.picked); sb.append(c.lowercaseChar()); s = SecretCode.put(s, c) }
        return sb.toString() }

    @Test fun sayingsAreClean() {
        val all = SecretCode.sayings; println("    ${all.size} sayings, ${SecretCode.letters(all.first())}..${SecretCode.letters(all.last())} letters")
        assertTrue(all.size >= 150)
        for (t in all) { assertTrue(t.all { it in 'A'..'Z' || it in " ,.'!?" }, t); assertTrue(SecretCode.letters(t) in 8..60, t); assertFalse("  " in t, t) }
    }

    @Test fun rulesPlayFreely() {
        val s = SecretCode.new(1, 4)
        assertTrue((0 until 26).none { s.key[it] == it }); assertEquals(26, s.key.toSet().size)
        val distinct = s.text.filter { it in 'A'..'Z' }.toSet().size; assertEquals(SecretCode.givenFor(1, distinct), s.given.length)
        assertTrue(s.picked >= 0 && !SecretCode.fixed(s, s.picked))
        // Any letter can go on any open symbol; putting it elsewhere moves it.
        val a = SecretCode.put(s, 'Q'); assertEquals('Q', SecretCode.mark(a, s.picked)); val b = SecretCode.put(a.copy(picked = a.picked), 'Q')
        assertEquals(1, b.marks.count { it == 'Q' }, "a letter sits on two symbols")
        // Given letters stay.
        val g = s.used().first { SecretCode.fixed(s, it) }
        assertEquals(SecretCode.mark(s, g), SecretCode.mark(SecretCode.put(s.copy(picked = g), 'Z'), g))
        // Check finds wrong letters; clear takes one off.
        val wrong = SecretCode.wrong(a); assertEquals(if (SecretCode.letterOf(s, s.picked) == 'Q') 0 else 1, wrong.size)
        assertNull(SecretCode.mark(SecretCode.clear(a, s.picked), s.picked))
        // Hints alone always finish it.
        var h = s; var n = 0; while (!SecretCode.solved(h) && n++ < 30) h = SecretCode.hint(h); assertTrue(SecretCode.solved(h)); assertEquals(1, SecretCode.stars(h))
        // Typing the right letters in the game's own order solves it.
        var t = s; for (c in answer(s)) t = SecretCode.put(t, c.uppercaseChar()); assertTrue(SecretCode.solved(t)); assertEquals(3, SecretCode.stars(t))
        assertEquals(s, GameSaveJson.decodeFromString(SecretCodeState.serializer(), json(s)))
    }
    private fun SecretCodeState.used() = SecretCode.used(this)

    @Test fun levelsGrow() {
        fun avg(lv: Int) = (1..30).map { SecretCode.letters(SecretCode.new(lv, it).text) }.average()
        println("    letters: level 1 ${avg(1)}, level 10 ${avg(10)}, level 40 ${avg(40)}")
        assertTrue(avg(1) < avg(10) && avg(10) < avg(40) + 1)
        for (lv in 1..300) { val s = SecretCode.new(lv, lv); assertTrue(s.given.isNotEmpty()); assertFalse(SecretCode.solved(s)) }
        val e = SecretCode.endless(3, 400, 9, ""); assertTrue(e.endless); assertEquals(3, e.solved)
        val done = SecretCode.settle(SecretCode.hint(e).let { var x = it; while (!SecretCode.solved(x)) x = SecretCode.hint(x); x })
        assertEquals(4, done.solved); assertTrue(done.points > 400)
        assertEquals(listOf("LOOK BEFORE", "YOU LEAP."), SecretCode.lines("LOOK BEFORE YOU LEAP.", 12))
    }

    @Test fun codeOnScreen() {
        val g = game
        for (dark in listOf(false, true)) {
            val start = SecretCode.new(if (dark) 14 else 2, 5)
            StepScreen("code", g, dark, level = start.level, save = json(start)).use { s ->
                s.wait(900); s.shot("start"); val ans = answer(start)
                s.typeWord(ans.take(2)); s.wait(300); s.shot("typed")
                s.typeWord(if (ans[2] == 'q') "z" else "q"); s.wait(200); s.tap(.375f, .955f); s.wait(500); s.shot("check"); s.wait(3600)
                s.tap(.125f, .955f); s.wait(600); s.shot("hint")
            }
        }
        val near = SecretCode.new(5, 3).let { s -> var t = s; val a = answer(s); for (c in a.dropLast(1)) t = SecretCode.put(t, c.uppercaseChar()); t }
        StepScreen("code", g, false, level = 5, save = json(near)).use { s ->
            s.wait(900); s.typeWord(SecretCode.letterOf(near, near.picked).lowercase()); s.wait(700); s.shot("win"); s.wait(2600); s.shot("won")
            assertEquals(6, s.store.statsFor(g).currentLevel)
        }
        val e = SecretCode.endless(2, 300, 4)
        StepScreen("code", g, true, endless = true, save = json(e)).use { s ->
            s.wait(900); s.shot("endless"); s.typeWord(answer(e)); s.wait(1800); s.shot("wipe"); s.wait(1500); s.shot("next")
        }
        StepScreen("code", g, false, 1280, 800, 1f, level = 20).use { it.wait(1200); it.shot("desk") }
        StepScreen("code", g, true, 2340, 1080, 2.75f, level = 20).use { it.wait(1200); it.shot("side") }
        StepScreen("code", g, false, 720, 1280, 2.1f, level = 40).use { it.wait(1200); it.shot("small") }
        StepScreen("code", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
