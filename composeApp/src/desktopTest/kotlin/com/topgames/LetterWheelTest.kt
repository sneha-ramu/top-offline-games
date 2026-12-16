package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTime

class LetterWheelTest {
    init { WordTestFiles.load("common", "wheel", "dictionary") }
    private fun json(s: LetterWheelState) = GameSaveJson.encodeToString(LetterWheelState.serializer(), s)

    /** Checks a layout is a proper crossword: letters agree where words cross, no word touches another side by side, all joined up. */
    private fun assertCrossword(s: LetterWheelState) {
        val grid = HashMap<Pair<Int, Int>, Char>()
        for (sl in s.slots) for ((k, p) in sl.cells().withIndex()) { val had = grid.put(p, sl.word[k]); assertTrue(had == null || had == sl.word[k], "letters disagree at $p in ${s.slots}"); assertTrue(p.first in 0 until s.rows && p.second in 0 until s.cols) }
        // Every run of two or more letters in a row or column must be one of the words.
        val words = s.slots.map { it.word }.toSet()
        for (r in 0 until s.rows) { var c = 0; while (c < s.cols) { val run = StringBuilder(); while (c < s.cols && grid.containsKey(r to c)) { run.append(grid[r to c]); c++ }; if (run.length >= 2) assertTrue(run.toString() in words, "stray across run $run in ${s.slots}"); c++ } }
        for (c in 0 until s.cols) { var r = 0; while (r < s.rows) { val run = StringBuilder(); while (r < s.rows && grid.containsKey(r to c)) { run.append(grid[r to c]); r++ }; if (run.length >= 2) assertTrue(run.toString() in words, "stray down run $run in ${s.slots}"); r++ } }
        val seen = HashSet<Pair<Int, Int>>(); val todo = ArrayDeque(listOf(grid.keys.first()))
        while (todo.isNotEmpty()) { val p = todo.removeFirst(); if (!seen.add(p)) continue; for (q in listOf(p.first + 1 to p.second, p.first - 1 to p.second, p.first to p.second + 1, p.first to p.second - 1)) if (q in grid) todo += q }
        assertEquals(grid.size, seen.size, "the crossword is in pieces")
    }

    @Test fun wheelsAreFairAndQuick() {
        println("    common words: ${LetterWheel.common.size}, six-letter bases ${LetterWheel.bases(6).size}, seven ${LetterWheel.bases(7).size}")
        var slowest = 0L
        for (lv in listOf(1, 5, 10, 20, 40, 60, 90, 130, 200, 400)) repeat(20) { k ->
            val plan = LetterWheel.plan(lv); var st: LetterWheelState? = null
            val t = measureTime { st = LetterWheel.build(plan, lv * 100 + k) }; slowest = maxOf(slowest, t.inWholeMilliseconds)
            val s = st!!; assertEquals(plan.letters, s.letters.length); assertEquals(plan.words, s.slots.size, "level $lv")
            val have = wordLetters(s.letters)
            for (sl in s.slots) { assertTrue(wordFits(sl.word, have)); assertTrue(LetterWheel.isCommon(sl.word), sl.word); assertTrue(WordBank.isWord(sl.word)) }
            assertTrue(s.slots.any { it.word.length == plan.letters }, "the whole wheel spells one of the answers")
            assertCrossword(s); assertTrue(s.rows <= 10 && s.cols <= 10)
        }
        println("    slowest wheel: $slowest ms"); assertTrue(slowest < 300)
    }

    @Test fun swipesAndBonusWords() {
        var s = LetterWheel.new(40); val target = s.slots.first().word
        assertTrue(LetterWheel.send(s, "zz") is LetterWheel.Try.No)
        s = (LetterWheel.send(s, target) as LetterWheel.Try.Answer).state; assertTrue(target in s.found)
        assertTrue(LetterWheel.send(s, target) is LetterWheel.Try.Again)
        val have = wordLetters(s.letters)
        val extra = WordBank.words.let { ws -> (3..s.letters.length).flatMap { ws.ofLength(it) }.filter { w -> wordFits(w, have) && s.slots.none { it.word == w } } }
        println("    bonus words possible at level 40: ${extra.size}")
        for ((i, w) in extra.take(LetterWheel.BONUS_FOR_HINT).withIndex()) { val b = LetterWheel.send(s, w) as LetterWheel.Try.Bonus; s = b.state; assertEquals(i == LetterWheel.BONUS_FOR_HINT - 1, b.earned) }
        if (extra.size >= LetterWheel.BONUS_FOR_HINT) assertEquals(1, s.spare)
        val shuffled = LetterWheel.shuffle(s, 3); assertEquals(s.letters.toList().sorted(), shuffled.letters.toList().sorted())
    }

    @Test fun hintsFinishEveryWheel() {
        val r = Random(4)
        repeat(120) {
            var s = LetterWheel.endless(r.nextInt(4), r.nextInt()); var n = 0
            while (!LetterWheel.won(s)) { val h = LetterWheel.hint(s)!!; assertTrue(h.words.endsWith(".")); s = LetterWheel.take(s, h); n++; assertTrue(n < 60) }
        }
    }

    @Test fun levelsRiseGently() {
        assertEquals(4, LetterWheel.plan(1).letters); assertEquals(7, LetterWheel.plan(300).letters)
        for (lv in 2..300) { val a = LetterWheel.plan(lv - 1); val b = LetterWheel.plan(lv); assertTrue(b.letters >= a.letters && b.letters - a.letters <= 1 && b.words - a.words <= 1) }
        assertEquals(LetterWheel.daily(20100), LetterWheel.daily(20100))
    }

    @Test fun wheelOnScreen() = with(WordTestFiles) {
        val g = GameCatalog500.byId("letter_wheel")!!
        val st = LetterWheel.new(45)
        for (dark in listOf(false, true)) StepScreen("wheel", g, dark, level = 45, save = json(st)).use { s ->
            s.wait(1300); s.shot("start"); s.typeWord(st.slots[0].word.take(3)); s.wait(200); s.shot("spelling"); s.key(Key.Escape)
            s.typeWord(st.slots[0].word); s.key(Key.Enter); s.wait(300); s.shot("landing"); s.wait(500); s.shot("found")
        }
        val mid = st.copy(found = st.slots.take(st.slots.size - 1).map { it.word }, bonus = listOf("x", "y", "z", "w"), level = 45)
        StepScreen("wheel", g, false, level = 45, save = json(mid)).use { s -> s.wait(1000); s.shot("mid"); s.tap(.13f, .955f); s.wait(600); s.shot("hint"); s.tap(.75f, .955f); s.wait(600); s.shot("hinted") }
        StepScreen("wheel", g, false, level = 45, save = json(mid)).use { s -> s.wait(1000); s.typeWord(st.slots.last().word); s.key(Key.Enter); s.wait(900); s.shot("win"); s.wait(2600); s.shot("won"); assertEquals(46, s.store.statsFor(g).currentLevel) }
        for ((i, lv) in listOf(1, 15, 75, 130, 180).withIndex()) StepScreen("wheel", g, i % 2 == 1, level = lv, save = json(LetterWheel.new(lv))).use { s -> s.wait(1200); s.shot("scene$lv") }
        StepScreen("wheel", g, false, level = 1, endless = true, save = json(mid.copy(endless = true, level = 1))).use { s -> s.wait(1000); s.typeWord(st.slots.last().word); s.key(Key.Enter); s.wait(5200); s.shot("next") }
        StepScreen("wheel", g, false, 1280, 800, 1f, level = 45, save = json(mid)).use { it.wait(1200); it.shot("desk") }
        StepScreen("wheel", g, true, 2340, 1080, 2.75f, level = 45, save = json(mid)).use { it.wait(1200); it.shot("side") }
        StepScreen("wheel", g, false, 720, 1280, 2.1f, level = 45, save = json(mid)).use { it.wait(1200); it.shot("small") }
        StepScreen("wheel", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
