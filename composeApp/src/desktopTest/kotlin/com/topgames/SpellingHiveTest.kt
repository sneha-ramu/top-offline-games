package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTime

class SpellingHiveTest {
    init { WordTestFiles.load("common", "dictionary") }
    private fun json(s: SpellingHiveState) = GameSaveJson.encodeToString(SpellingHiveState.serializer(), s)
    private fun typed(s: SpellingHiveState, w: String) = w.fold(s) { a, c -> SpellingHive.type(a, c) }

    @Test fun hivesAreFair() {
        val t = measureTime { SpellingHive.puzzles }
        val ps = SpellingHive.puzzles
        println("    hives: ${ps.size} (built in $t)")
        assertTrue(ps.size >= 150)
        for (p in ps) {
            assertEquals(7, p.letters.length); assertEquals(7, p.letters.toSet().size); assertFalse('s' in p.letters)
            val a = SpellingHive.answersFor(p)
            assertTrue(a.size >= 15, "${p.letters}/${p.centre}: ${a.size}")
            assertTrue(a.any { w -> p.letters.all { it in w } }, "${p.letters} has no pangram")
            for (w in a) { assertTrue(WordBank.isWord(w), w); assertTrue(p.centre in w) }
        }
        val sizes = ps.map { SpellingHive.answersFor(it).size }.sorted()
        println("    answers per hive: min ${sizes.first()}, median ${sizes[sizes.size / 2]}, max ${sizes.last()}")
    }

    @Test fun rulesAndScoring() {
        val s = SpellingHive.new(1); val pan = s.answers.first { SpellingHive.isPangram(s, it) }
        assertEquals("Four letters or more", (SpellingHive.send(typed(s, "${s.centre}${s.outer[0]}")) as SpellingHive.Try.Refused).why)
        val noCentre = SpellingHive.send(typed(s, s.outer.take(4))); assertTrue(noCentre is SpellingHive.Try.Refused)
        val f = SpellingHive.send(typed(s, pan)) as SpellingHive.Try.Found
        assertTrue(f.pangram); assertEquals(pan.length + 7, f.points); assertEquals(pan.length + 7, SpellingHive.score(f.state))
        assertEquals("Already found", (SpellingHive.send(typed(f.state, pan)) as SpellingHive.Try.Refused).why)
        val four = s.answers.firstOrNull { it.length == 4 }; if (four != null) assertEquals(1, SpellingHive.pointsOf(s, four))
        assertEquals(0, SpellingHive.rank(s))
        val all = s.answers.fold(s) { a, w -> (SpellingHive.send(typed(a, w)) as SpellingHive.Try.Found).state }
        assertEquals(SpellingHive.Ranks.size - 1, SpellingHive.rank(all)); assertTrue(SpellingHive.reached(all))
    }

    @Test fun hintsLeadToWords() {
        for (lv in listOf(1, 30, 90)) {
            var s = SpellingHive.new(lv); var n = 0
            while (true) {
                val h = SpellingHive.hint(s) ?: break; n++; assertTrue(n < 200)
                assertTrue(h.first.endsWith(".")); s = SpellingHive.take(s, h.second)
                val w = s.answers.first { it !in s.found && it.startsWith(h.second) }
                s = (SpellingHive.send(typed(s.copy(typed = ""), w)) as SpellingHive.Try.Found).state
            }
            assertEquals(s.answers.size, s.found.size)
        }
    }

    @Test fun levelsDailyEndless() {
        assertEquals(SpellingHive.daily(20200), SpellingHive.daily(20200))
        assertNotEquals(SpellingHive.key(SpellingHive.daily(20200)), SpellingHive.key(SpellingHive.daily(20201)))
        assertEquals(5, SpellingHive.goal(SpellingHive.new(3)))
        assertEquals(6, SpellingHive.goal(SpellingHive.endless(5)))
    }

    @Test fun hiveOnScreen() = with(WordTestFiles) {
        val g = GameCatalog500.byId("spelling_hive")!!
        val st = SpellingHive.new(12); val pan = st.answers.first { SpellingHive.isPangram(st, it) }
        for (dark in listOf(false, true)) StepScreen("hive", g, dark, level = 12, save = json(st)).use { s ->
            s.wait(1200); s.shot("start")
            val w = st.answers.first { !SpellingHive.isPangram(st, it) }
            s.typeWord(w); s.wait(150); s.shot("typing"); s.key(Key.Enter); s.wait(250); s.shot("found")
            s.typeWord(st.outer.take(4)); s.key(Key.Enter); s.wait(150); s.shot("nocentre"); s.wait(700)
            s.typeWord(pan); s.key(Key.Enter); s.wait(400); s.shot("pangram")
        }
        // Almost at the goal: one more word reaches it.
        fun nearGoal(from: SpellingHiveState): Pair<SpellingHiveState, String> {
            var near = from; val order = from.answers.sortedBy { it.length }
            for (w in order) { val t = (SpellingHive.send(typed(near, w)) as SpellingHive.Try.Found).state; if (SpellingHive.reached(t)) return near to w; near = t }
            error("never reached")
        }
        val (near, last) = nearGoal(st); val (nearEndless, lastEndless) = nearGoal(st.copy(endless = true, level = 1))
        StepScreen("hive", g, false, level = 12, save = json(near)).use { s -> s.wait(1000); s.shot("mid"); s.tap(.37f, .955f); s.wait(600); s.shot("hint"); s.tap(.75f, .955f); s.wait(500); s.shot("hinted") }
        StepScreen("hive", g, false, level = 12, save = json(near)).use { s -> s.wait(1000); s.typeWord(last); s.key(Key.Enter); s.wait(900); s.shot("win"); s.wait(2600); s.shot("won"); assertEquals(13, s.store.statsFor(g).currentLevel) }
        StepScreen("hive", g, false, level = 1, endless = true, save = json(nearEndless)).use { s -> s.wait(1000); s.typeWord(lastEndless); s.key(Key.Enter); s.wait(5000); s.shot("next") }
        StepScreen("hive", g, false, 1280, 800, 1f, level = 12, save = json(near)).use { it.wait(1200); it.shot("desk") }
        StepScreen("hive", g, true, 2340, 1080, 2.75f, level = 12, save = json(near)).use { it.wait(1200); it.shot("side") }
        StepScreen("hive", g, false, 720, 1280, 2.1f, level = 12, save = json(near)).use { it.wait(1200); it.shot("small") }
        StepScreen("hive", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
