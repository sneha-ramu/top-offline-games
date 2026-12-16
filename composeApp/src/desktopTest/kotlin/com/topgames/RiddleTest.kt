package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class RiddleTest {
    private val game get() = GameCatalog500.byId("tricky_brain_riddles")!!
    private fun json(s: RiddleState) = GameSaveJson.encodeToString(RiddleState.serializer(), s)

    @Test fun everyRiddleIsWellMade() {
        println("    ${Riddles.writtenCount} written riddles and ${Riddles.visualCount} picture puzzles")
        assertTrue(Riddles.writtenCount >= 180); assertTrue(Riddles.writtenCount + Riddles.visualCount >= 330)
        val questions = HashSet<String>()
        for (id in Riddles.all) {
            val it = Riddles.item(id)
            assertTrue(it.choices.size >= 2, "choices $id"); assertTrue(it.answer in it.choices.indices, "answer $id")
            assertEquals(it.choices.size, it.choices.toSet().size, "same answer twice in $id: ${it.choices}")
            assertTrue(it.hint.length in 10..110, "hint $id: ${it.hint}"); assertTrue(it.explain.length in 10..240, "explain $id")
            assertTrue(it.question.length in 8..200, "question $id"); assertTrue(it.tier in 1..3)
            for (w in listOf(it.question, it.hint, it.explain) + it.choices) { assertFalse('$' in w || '|' in w || ";" in w && id < 10000, "odd mark in $id: $w"); assertFalse(" -- " in w || "AI" in w.split(' '), "words $id") }
            if (id < 10000) assertTrue(questions.add(it.question), "the same riddle twice: ${it.question}")
        }
        // The picture puzzles count right.
        assertEquals(14, Riddles.squareCount(3, 3)); assertEquals(30, Riddles.squareCount(4, 4)); assertEquals(20, Riddles.squareCount(3, 4)); assertEquals(204, Riddles.squareCount(8, 8))
        for (id in Riddles.all.filter { it >= 10000 }) {
            val it = Riddles.item(id); val art = it.art!!
            when (art) {
                is RiddleArt.Squares -> assertEquals("${Riddles.squareCount(art.cols, art.rows)}", it.choices[it.answer])
                is RiddleArt.Gears -> if (!art.ring) assertEquals(if (art.n % 2 == 1) "Clockwise" else "Anticlockwise", it.choices[it.answer]) else assertEquals(art.n % 2 == 1, it.choices[it.answer].startsWith("No"))
                is RiddleArt.Scales -> { assertEquals(art.things.size, it.choices.size); checkScales(art, it) }
                is RiddleArt.OddOne -> assertEquals(art.odd, it.answer)
                is RiddleArt.Numbers -> { val v = art.values; assertEquals(if (it.question.contains("biggest")) v.max() else v.min(), v[it.answer]) }
                is RiddleArt.Fan -> { val seg = art.cuts + 1; assertEquals("${seg * (seg + 1) / 2 * if (art.across) 2 else 1}", it.choices[it.answer]) }
                is RiddleArt.Next -> assertEquals(4, art.options.size)
            }
        }
    }

    /** Works out the order of weights from the drawn scales alone, as a player would, and checks the answer. */
    private fun checkScales(art: RiddleArt.Scales, it: RiddleItem) {
        val n = 4; val weight = DoubleArray(n) { 0.0 }
        // Try every order of weights 1..20 for the things shown and keep the ones that agree with every scale.
        val things = art.things; val fits = ArrayList<Map<Int, Int>>()
        fun go(i: Int, m: Map<Int, Int>) {
            if (i == things.size) { if (art.pans.all { p -> val l = m.getValue(p.left) * p.leftCount; val r = m.getValue(p.right) * p.rightCount; when (p.tilt) { -1 -> l > r; 1 -> r > l; else -> l == r } }) fits += m; return }
            for (w in 1..12) go(i + 1, m + (things[i] to w))
        }
        go(0, emptyMap())
        assertTrue(fits.isNotEmpty(), "scales can be true")
        val heavy = it.question.contains("heaviest"); val pick = things[it.answer]
        for (m in fits) { val best = if (heavy) m.maxByOrNull { it.value }!! else m.minByOrNull { it.value }!!; assertEquals(m.getValue(pick), best.value, "scales ${it.id} disagree") }
        weight.size
    }

    @Test fun levelsRiseGentlyAndPlayThrough() {
        fun tierAt(l: Int) = Riddles.levelItems(l).map { Riddles.item(it).tier }.average()
        val early = (1..8).map(::tierAt).average(); val late = (40..50).map(::tierAt).average()
        println("    average tier: levels 1-8 $early, levels 40-50 $late")
        assertTrue(early < 1.4 && late > early + .5)
        for (l in 1..300) { val ids = Riddles.levelItems(l); assertEquals(5, ids.toSet().size, "level $l repeats a riddle") }
        // A player who tries answers in order always gets through a level.
        var s = Riddles.new(3); var taps = 0
        while (!Riddles.levelDone(s)) {
            if (s.solved) { s = Riddles.next(s); continue }
            for (c in Riddles.current(s).choices.indices) { taps++; when (val a = Riddles.answer(s, c)) { is Riddles.Answer.Right -> { s = a.state; break }; is Riddles.Answer.Wrong -> s = a.state; else -> {} } }
        }
        assertTrue(s.score > 0); assertTrue(Riddles.stars(s) in 1..3); println("    level 3 by trying in order: $taps taps, ${s.score} points")
        assertEquals(s, GameSaveJson.decodeFromString(RiddleState.serializer(), json(s)))
        // A wrong answer twice costs nothing more; the right one at once earns 100.
        val f = Riddles.new(1); val wrong = (Riddles.current(f).answer + 1) % Riddles.current(f).choices.size
        val w1 = (Riddles.answer(f, wrong) as Riddles.Answer.Wrong).state; assertSame(Riddles.Answer.Same, Riddles.answer(w1, wrong))
        assertEquals(100, (Riddles.answer(f, Riddles.current(f).answer) as Riddles.Answer.Right).points)
        // Endless never stops and does not repeat soon.
        var e = Riddles.endless(5); val seen = ArrayList<Int>()
        repeat(80) { seen += e.items[0]; e = (Riddles.answer(e, Riddles.current(e).answer) as Riddles.Answer.Right).state; e = Riddles.next(e) }
        assertTrue(seen.toSet().size >= 76, "endless repeats: ${seen.size - seen.toSet().size}")
    }

    @Test fun riddleOnScreen() {
        val g = game
        for (dark in listOf(false, true)) StepScreen("riddle", g, dark, level = if (dark) 20 else 1).use { s ->
            s.wait(1200); s.shot("start")
            val st = Riddles.new(if (dark) 20 else 1); val it = Riddles.current(st)
            val wrong = (it.answer + 1) % it.choices.size
            s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[wrong]); s.wait(500); s.shot("wrong")
            s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[it.answer]); s.wait(250); s.shot("right"); s.wait(900); s.shot("why")
            s.key(Key.Enter); s.wait(900); s.shot("picture")
        }
        // Each kind of picture puzzle, with its hint shown, and solved.
        val kinds = listOf(10000 + 2, 11000 + 3, 12000 + 5, 13000 + 20, 14000 + 1, 15000 + 7, 16000 + 2, 16000 + 6, 16000 + 3)
        for ((k, id) in kinds.withIndex()) {
            val st = RiddleState(level = 4, items = listOf(id, 0, 1, 2, 3), hinted = k % 2 == 0)
            StepScreen("riddle", game, k % 3 == 2, level = 4, save = json(st)).use { s -> s.wait(1100); s.shot("art$k") }
        }
        val solvedGears = RiddleState(level = 4, items = listOf(11000 + 9, 0, 1, 2, 3)).let { (Riddles.answer(it, Riddles.current(it).answer) as Riddles.Answer.Right).state }
        StepScreen("riddle", game, false, level = 4, save = json(solvedGears)).use { s -> s.wait(1600); s.shot("gearsdone") }
        // The last riddle of a level: finishing moves on a level.
        val last = Riddles.new(2).let { var x = it; while (x.at < 4) { x = (Riddles.answer(x, Riddles.current(x).answer) as Riddles.Answer.Right).state; x = Riddles.next(x) }; x }
        StepScreen("riddle", game, false, level = 2, save = json(last)).use { s ->
            s.wait(900); s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[Riddles.current(last).answer.coerceAtMost(3)]); s.wait(1200); s.shot("last"); s.key(Key.Enter); s.wait(2500); s.shot("won")
            assertEquals(3, s.store.statsFor(game).currentLevel)
        }
        StepScreen("riddle", game, false, level = 1, endless = true).use { s -> s.wait(1200); s.key(Key.H); s.wait(600); s.shot("endless") }
        StepScreen("riddle", game, false, 1280, 800, 1f, level = 6).use { it.wait(1400); it.shot("desk") }
        StepScreen("riddle", game, true, 2340, 1080, 2.75f, level = 6).use { it.wait(1400); it.shot("side") }
        StepScreen("riddle", game, false, 720, 1280, 2.1f, level = 6).use { it.wait(1400); it.shot("small") }
        StepScreen("riddle", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
