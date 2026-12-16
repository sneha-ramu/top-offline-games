package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.WordTestFiles.typeWord
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTime

class CryptoTest {
    init { WordTestFiles.load("sayings") }
    private fun json(s: CryptoState) = GameSaveJson.encodeToString(CryptoState.serializer(), s)

    @Test fun sayingsAreManyShortAndClean() {
        val all = Crypto.sayings
        println("    sayings: ${all.size}, bands ${(0..4).map { Crypto.band(it).size }}, longest ${all.maxOf { it.letters }} letters")
        assertTrue(all.size >= 300)
        assertEquals(all.size, all.map { it.text.lowercase() }.toSet().size, "a saying is listed twice")
        for (s in all) { assertTrue(s.letters in 8..75, s.text); assertTrue(s.source.isNotBlank(), s.text); assertTrue(s.text.all { it.isLetter() || it in " ,.;:'!?" }, s.text) }
        for (b in 0..4) assertTrue(Crypto.band(b).size >= 20, "band $b")
    }

    @Test fun puzzlesAreFairAndQuick() {
        val t = measureTime { for (lv in 1..300) { val s = Crypto.new(lv)
            assertTrue((0..25).none { s.key[it] == 'A' + it }, "a letter stands for itself")
            assertEquals(26, s.key.toSet().size)
            val distinct = Crypto.codes(s).size; assertTrue(s.given.length in 1 until distinct - 1, "level $lv gives ${s.given.length} of $distinct")
            for (c in s.given) assertEquals(Crypto.answerOf(s, c - 'A') + 1, s.guess[c - 'A'])
            assertFalse(Crypto.won(s)); assertTrue(s.at >= 0 && s.guess[Crypto.codeAt(s, s.at)] == 0)
        } }
        println("    300 levels made in $t")
        val ids = (1..60).map { Crypto.new(it).id }; assertTrue(ids.toSet().size >= 55, "levels repeat too soon")
        val early = (1..6).map { Crypto.sayings[Crypto.new(it).id].letters }; val late = (90..100).map { Crypto.sayings[Crypto.new(it).id].letters }
        assertTrue(early.average() < late.average())
        assertTrue(Crypto.new(2).given.length.toFloat() / Crypto.codes(Crypto.new(2)).size > Crypto.new(120).given.length.toFloat() / Crypto.codes(Crypto.new(120)).size)
        for (g in 0..3) repeat(20) { val e = Crypto.endless(g, it * 31 + 7); assertTrue(e.endless); assertFalse(Crypto.won(e)) }
    }

    /** Plays only by what the hints say. Every hint must be true and lead to the whole saying. */
    @Test fun hintsAlwaysLeadHome() {
        var kinds = HashMap<String, Int>()
        for (lv in (1..40) + listOf(60, 99, 150, 260)) {
            var s = Crypto.new(lv); var n = 0
            while (!Crypto.won(s)) {
                val h = assertNotNull(Crypto.hint(s), "no hint at level $lv"); assertTrue(n++ < 30, "stuck at level $lv")
                assertTrue(h.words.length <= 130, h.words); assertTrue(h.words.endsWith("."), h.words)
                if (!h.wrong) assertEquals(Crypto.answerOf(s, h.code), h.plain, "level $lv: ${h.words}")
                kinds[h.words.substringBefore(' ')] = (kinds[h.words.substringBefore(' ')] ?: 0) + 1
                s = Crypto.follow(s, h)
            }
        }
        println("    hint openings: $kinds")
    }

    @Test fun lettersMoveUndoAndWrong() {
        val s = Crypto.new(5); val a = Crypto.codes(s).first { s.guess[it] == 0 }; val b = Crypto.codes(s).first { s.guess[it] == 0 && it != a }
        val p = Crypto.answerOf(s, a)
        val one = Crypto.put(s, a, p); assertEquals(p + 1, one.guess[a]); assertEquals(0, one.slips)
        val moved = Crypto.put(one, b, p); assertEquals(0, moved.guess[a], "the letter moves"); assertEquals(p + 1, moved.guess[b]); assertEquals(1, moved.slips)
        assertTrue(Crypto.hint(moved)!!.wrong); val fixed = Crypto.follow(moved, Crypto.hint(moved)!!); assertEquals(0, fixed.guess[b])
        assertEquals(one.guess, Crypto.undo(moved).guess); assertEquals(moved.guess, Crypto.redo(Crypto.undo(moved)).guess)
        val given = s.given.first() - 'A'; assertSame(s, Crypto.put(s, given, 3))
        val g2 = Crypto.answerOf(s, given); assertEquals(s.guess, Crypto.put(s, a, g2).guess, "a given letter cannot be used twice")
        assertEquals(moved, GameSaveJson.decodeFromString(CryptoState.serializer(), json(moved)))
    }

    private fun nearlyDone(level: Int, endless: Boolean = false): CryptoState {
        var s = if (endless) Crypto.endless(1, 77) else Crypto.new(level)
        while (Crypto.codes(s).count { s.guess[it] == 0 } > 1) s = Crypto.follow(s, Crypto.hint(s)!!)
        val last = Crypto.codes(s).first { s.guess[it] == 0 }
        return s.copy(hints = 0, slips = 0, at = s.text.indices.first { Crypto.codeAt(s, it) == last })
    }
    private fun lastLetter(s: CryptoState) = 'a' + Crypto.answerOf(s, Crypto.codeAt(s, s.at))

    @Test fun cryptoOnScreen() = with(WordTestFiles) {
        val g = GameCatalog500.byId("cryptogram_quotes")!!
        for (dark in listOf(false, true)) StepScreen("crypto", g, dark, level = if (dark) 30 else 3).use { s ->
            s.wait(1400); s.shot("start")
            val st = Crypto.new(if (dark) 30 else 3); val code = Crypto.codeAt(st, st.at)
            s.typeWord(('a' + Crypto.answerOf(st, code)).toString()); s.wait(90); s.shot("typed"); s.wait(400)
            s.typeWord(('a' + (Crypto.answerOf(st, Crypto.codeAt(st, Crypto.next(st, st.at))) + 3) % 26).toString()); s.wait(400); s.shot("wrong")
        }
        val near = nearlyDone(9)
        StepScreen("crypto", g, false, level = 9, save = json(near)).use { s -> s.wait(1200); s.shot("near"); s.typeWord(lastLetter(near).toString()); s.wait(1300); s.shot("win"); s.wait(2600); s.shot("won"); assertEquals(10, s.store.statsFor(g).currentLevel) }
        val nearE = nearlyDone(1, true).copy(done = 3)
        StepScreen("crypto", g, false, endless = true, save = json(nearE)).use { s -> s.wait(1200); s.typeWord(lastLetter(nearE).toString()); s.wait(6000); s.shot("next") }
        StepScreen("crypto", g, false, level = 14).use { s -> s.wait(1200); s.tap(.6f, .962f); s.wait(700); s.shot("hint"); s.tap(.75f, .962f); s.wait(600); s.shot("hinted"); s.tap(.91f, .142f); s.wait(500); s.shot("options") }
        StepScreen("crypto", g, false, 1280, 800, 1f, level = 50).use { it.wait(1400); it.shot("desk") }
        StepScreen("crypto", g, true, 2340, 1080, 2.75f, level = 50).use { it.wait(1400); it.shot("side") }
        StepScreen("crypto", g, false, 720, 1280, 2.1f, level = 90).use { it.wait(1400); it.shot("small") }
        StepScreen("crypto", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2400); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
