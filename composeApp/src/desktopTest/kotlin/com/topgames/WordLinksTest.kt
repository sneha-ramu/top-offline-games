package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class WordLinksTest {
    init { WordTestFiles.load("links") }
    private fun json(s: WordLinksState) = GameSaveJson.encodeToString(WordLinksState.serializer(), s)

    @Test fun puzzlesAreFair() {
        val bank = WordLinks.bank
        println("    puzzles: ${bank.size}")
        assertTrue(bank.size >= 150, "only ${bank.size} puzzles")
        val seenGroups = HashSet<List<String>>()
        for ((i, p) in bank.withIndex()) {
            assertEquals(4, p.groups.size, "puzzle $i")
            val all = p.groups.flatMap { it.second }
            assertEquals(16, all.size, "puzzle $i: ${p.groups}")
            assertEquals(16, all.toSet().size, "puzzle $i has a word twice: $all")
            for ((name, words) in p.groups) {
                assertTrue(name.isNotBlank()); assertEquals(4, words.size, "$name in puzzle $i")
                for (w in words) assertTrue(w.isNotEmpty() && w.length <= 13 && w.all { it in 'a'..'z' || it == ' ' || it == '-' }, "odd word '$w' in puzzle $i")
                assertTrue(seenGroups.add(words.sorted()), "the group $name is used twice")
            }
        }
    }

    @Test fun rulesForPickingAndChecking() {
        var s = WordLinks.fromPuzzle(0, 1)
        val (a, b, c, d) = s.groups.map { it.words }
        assertEquals(16, s.order.size)
        for (w in a) s = WordLinks.pick(s, w)
        assertEquals(4, s.picked.size)
        s = WordLinks.pick(s, b[0]); assertEquals(4, s.picked.size, "never more than four")
        s = WordLinks.pick(s, a[0]); assertEquals(3, s.picked.size, "tapping again drops a word")
        s = WordLinks.pick(s, a[0])
        val found = WordLinks.check(s) as WordLinks.Check.Found
        s = found.state; assertEquals(listOf(0), s.solved); assertEquals(12, s.order.size); assertTrue(s.picked.isEmpty())
        // Three of one group and one more: one away.
        for (w in b.take(3) + c[0]) s = WordLinks.pick(s, w)
        val wrong = WordLinks.check(s) as WordLinks.Check.Wrong; assertTrue(wrong.close); s = wrong.state; assertEquals(1, s.mistakes)
        assertTrue(WordLinks.check(s) is WordLinks.Check.Refused, "the same four is not charged twice"); assertEquals(1, s.mistakes)
        s = WordLinks.clear(s); assertTrue(WordLinks.check(s) is WordLinks.Check.Refused)
        // Two and two is not close.
        for (w in b.take(2) + c.take(2)) s = WordLinks.pick(s, w)
        val far = WordLinks.check(s) as WordLinks.Check.Wrong; assertFalse(far.close); s = WordLinks.clear(far.state)
        for (k in 0 until 2) { for (w in listOf(b[k], c[k], d[k], b[(k + 2) % 4])) s = WordLinks.pick(s, w); s = (WordLinks.check(s) as WordLinks.Check.Wrong).state; s = WordLinks.clear(s) }
        assertTrue(WordLinks.lost(s)); assertEquals(4, s.mistakes)
        assertSame(s, WordLinks.pick(s, b[0]), "no picking after the round is over")
        val shown = WordLinks.reveal(s); assertEquals(4, shown.solved.size); assertTrue(shown.order.isEmpty())
        assertEquals(shown.solved.drop(1), shown.solved.drop(1).sortedBy { shown.groups[it].tier }, "answers are shown easiest first")
    }

    @Test fun hintsAlwaysLeadToAGroup() {
        val r = Random(5)
        repeat(300) {
            var s = WordLinks.fromPuzzle(r.nextInt(WordLinks.bank.size), r.nextInt())
            var steps = 0
            while (!WordLinks.over(s)) {
                val h = WordLinks.hint(s)!!; assertTrue(h.words.isNotBlank() && h.words.endsWith("."), h.words)
                assertTrue(h.mark.all { WordLinks.groupOf(s, it) == h.group }, "a hint marks only words of its group")
                s = WordLinks.take(s, h); steps++
                if (s.picked.size == 4) { val c = WordLinks.check(s); assertTrue(c is WordLinks.Check.Found, "four hinted words make a group"); s = (c as WordLinks.Check.Found).state }
                assertTrue(steps < 20)
            }
            assertTrue(WordLinks.won(s)); assertEquals(1, WordLinks.stars(s))
        }
    }

    @Test fun levelsDailyAndEndless() {
        val n = WordLinks.bank.size
        for (lv in 1..n) assertEquals(lv - 1, WordLinks.puzzleFor(lv))
        val later = (n + 1..n * 3).map { WordLinks.puzzleFor(it) }
        assertTrue(later.all { it in 0 until n }); assertEquals(n, later.take(n).toSet().size, "the second round uses every puzzle once")
        assertNotEquals(WordLinks.daily(20000).puzzle to WordLinks.daily(20000).order, WordLinks.daily(20001).puzzle to WordLinks.daily(20001).order)
        assertEquals(WordLinks.daily(20000), WordLinks.daily(20000))
        repeat(50) { assertTrue(WordLinks.endless(0, it + 1).puzzle < n * 2 / 5); assertTrue(WordLinks.endless(2, it + 1).puzzle >= n * 2 / 5) }
        val s = WordLinks.new(7); assertEquals(6, s.puzzle); assertEquals(7, s.level)
        assertEquals(3, WordLinks.stars(s.copy(solved = listOf(0, 1, 2, 3)))); assertEquals(2, WordLinks.stars(s.copy(mistakes = 2)))
    }

    @Test fun linksOnScreen() {
        val g = GameCatalog500.byId("word_links_4x4")!!
        val st = WordLinks.new(3, 11)
        for (dark in listOf(false, true)) StepScreen("links", g, dark, level = 3, save = json(st)).use { s ->
            s.wait(1300); s.shot("start")
            if (!dark) {
                // Pick a full group by state, then tap through Check with the keyboard.
                val picked = st.copy(picked = st.groups[0].words)
                StepScreen("links", g, false, level = 3, save = json(picked)).use { p -> p.wait(1000); p.shot("picked"); p.key(Key.Enter); p.wait(500); p.shot("landing"); p.wait(900); p.shot("found") }
            }
        }
        val mid = WordLinks.reveal(st).let { st.copy(solved = it.solved.take(2), order = st.order.filter { w -> w !in st.groups[it.solved[0]].words && w !in st.groups[it.solved[1]].words }) }
        val near = mid.copy(picked = st.groups[2].words.take(3) + st.groups[3].words[0], mistakes = 1, tried = emptyList())
        StepScreen("links", g, false, level = 3, save = json(near)).use { s -> s.wait(1000); s.shot("mid"); s.key(Key.Enter); s.wait(650); s.shot("oneaway"); s.wait(800); s.shot("afterwrong") }
        val last = mid.copy(picked = st.groups[2].words, mistakes = 3, tried = emptyList())
        StepScreen("links", g, true, level = 3, save = json(last.copy(picked = st.groups[2].words.take(3) + st.groups[3].words[0]))).use { s -> s.wait(1000); s.key(Key.Enter); s.wait(1500); s.shot("losing"); s.wait(2500); s.shot("lost"); s.wait(1200); s.shot("lostcard") }
        StepScreen("links", g, false, level = 3, save = json(last.copy(mistakes = 1))).use { s -> s.wait(1000); s.key(Key.Enter); s.wait(1500); s.shot("three") }
        val one = mid.copy(solved = listOf(0, 1, 2), order = st.groups[3].words, picked = st.groups[3].words)
        StepScreen("links", g, false, level = 3, save = json(one)).use { s -> s.wait(1000); s.key(Key.Enter); s.wait(1800); s.shot("win"); s.wait(2200); s.shot("won"); assertEquals(4, s.store.statsFor(g).currentLevel) }
        StepScreen("links", g, false, level = 5, save = json(WordLinks.new(5, 3))).use { s -> s.wait(1000); s.tap(.38f, .955f); s.wait(700); s.shot("hint"); s.tap(.75f, .955f); s.wait(600); s.shot("hinted") }
        StepScreen("links", g, false, level = 1, endless = true, save = json(one.copy(endless = true, streak = 2, done = 4))).use { s -> s.wait(1000); s.key(Key.Enter); s.wait(5200); s.shot("next") }
        StepScreen("links", g, false, 1280, 800, 1f, level = 3, save = json(mid)).use { it.wait(1200); it.shot("desk") }
        StepScreen("links", g, true, 2340, 1080, 2.75f, level = 3, save = json(mid)).use { it.wait(1200); it.shot("side") }
        StepScreen("links", g, false, 720, 1280, 2.1f, level = 3, save = json(st)).use { it.wait(1200); it.shot("small") }
        StepScreen("links", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
