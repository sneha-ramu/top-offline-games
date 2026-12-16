package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTime

class RescueTest {
    init { WordTestFiles.load("common", "dictionary") }
    private fun json(s: RescueState) = GameSaveJson.encodeToString(RescueState.serializer(), s)

    /** A bot that only does what the hint says. Returns the state at the end and how many words it made. */
    private fun play(start: RescueState, most: Int = 400): RescueState {
        var s = start; var n = 0
        while (!Rescue.won(s) && !s.over && n < most) {
            val h = assertNotNull(Rescue.hint(s), "no word in the well at turn $n of level ${s.level}")
            val t = Rescue.send(s, h.path); assertTrue(t is Rescue.Try.Cleared, "the hint's word was refused: ${h.words}")
            s = t.after; n++
            for (c in s.columns) assertTrue(c.length <= Rescue.ROWS || s.over)
            assertEquals(s.columns.map { it.length }, s.ids.map { it.size })
        }
        return s
    }

    @Test fun levelsAreWonByTheBot() {
        val t = measureTime { for (lv in 1..200) { val s = Rescue.new(lv); assertTrue(Rescue.words(s).isNotEmpty()); assertEquals(Rescue.goalFor(lv), Rescue.friends(s)) } }
        println("    200 wells made in $t")
        var turns = 0; val lost = ArrayList<Int>()
        for (lv in (1..30) + listOf(45, 60, 80, 100, 150, 220)) {
            val end = play(Rescue.new(lv)); turns += end.words
            if (!Rescue.won(end)) lost += lv
            if (lv <= 20) assertTrue(Rescue.won(end), "level $lv lost after ${end.words} words")
        }
        println("    bot: ${turns} words in all, lost levels $lost")
        assertTrue(lost.size <= 2)
    }

    @Test fun endlessGoesOnAndEndsOnlyWhenFull() {
        for (grade in 0..3) {
            var s = Rescue.endless(grade, 99 + grade); var n = 0; var saved = 0
            while (!s.over && n < 120) { val h = Rescue.hint(s)!!; s = (Rescue.send(s, h.path) as Rescue.Try.Cleared).after; n++ }
            saved = s.rescued
            println("    endless ${Rescue.Grades[grade]}: ${n} words, ${s.score} points, $saved rescued, ${if (s.over) "full" else "still going"}")
            if (grade <= 1) assertTrue(n >= 60, "calm Endless should last")
        }
        // Short words only: the well fills up in the end and says so.
        var s = Rescue.endless(3, 5); var n = 0
        while (!s.over && n < 300) { val w = Rescue.words(s).entries.minBy { it.key.length }; s = (Rescue.send(s, w.value) as Rescue.Try.Cleared).after; n++ }
        assertTrue(s.over, "short words should fill a wild well")
        assertTrue(Rescue.send(s, listOf(0, 1, 2)) is Rescue.Try.Refused)
    }

    @Test fun rulesFallsAndSaves() {
        val s = Rescue.new(3); val (w, p) = Rescue.words(s).entries.first().toPair()
        assertEquals("Three letters or more", (Rescue.send(s, p.take(2)) as Rescue.Try.Refused).why)
        assertTrue(Rescue.send(s, listOf(0, 2, 4)) is Rescue.Try.Refused)
        val t = Rescue.send(s, p) as Rescue.Try.Cleared
        assertEquals(w, t.word); assertEquals(s.columns.sumOf { it.length } - w.length - t.saved, t.state.columns.sumOf { it.length })
        assertEquals(t.state.columns.sumOf { it.length } + s.coming.size - t.savedAfter, t.after.columns.sumOf { it.length })
        assertEquals(s.score + Rescue.pointsFor(w) + 100 * (t.saved + t.savedAfter), t.after.score)
        assertEquals(t.after, GameSaveJson.decodeFromString(RescueState.serializer(), json(t.after)))
        assertEquals(Rescue.plan(s), s.coming, "the blocks shown are the blocks that fall")
        val m = Rescue.useMix(s, 3); assertEquals(s.mixes - 1, m.mixes); assertEquals(s.columns.map { c -> c.map { it == Rescue.FRIEND } }, m.columns.map { c -> c.map { it == Rescue.FRIEND } })
        assertEquals(s.columns.joinToString("").toList().sorted(), m.columns.joinToString("").toList().sorted())
    }

    /** Places in the upright phone picture: the middle of cell (col, row). */
    private fun cell(col: Int, row: Int): Pair<Float, Float> = rescueCellOnPhone(col, row)

    @Test fun rescueOnScreen() {
        val g = GameCatalog500.byId("word_rescue")!!
        for (dark in listOf(false, true)) StepScreen("rescue", g, dark, level = if (dark) 25 else 2).use { s ->
            s.wait(1400); s.shot("start")
            val st = Rescue.new(if (dark) 25 else 2); val h = Rescue.hint(st)!!
            s.draw(h.path.map { cell(it % Rescue.COLS, it / Rescue.COLS) }, hold = { s.shot("drag") }); s.wait(120); s.shot("clear"); s.wait(900); s.shot("after")
        }
        // One word from the goal: the bot plays until one hint is left.
        var near = Rescue.new(6); while (true) { val h = Rescue.hint(near)!!; val t = Rescue.send(near, h.path) as Rescue.Try.Cleared; if (Rescue.won(t.after)) break; near = t.after }
        StepScreen("rescue", g, false, level = 6, save = json(near)).use { s -> s.wait(1200); s.shot("near"); val h = Rescue.hint(near)!!; s.draw(h.path.map { cell(it % Rescue.COLS, it / Rescue.COLS) }); s.wait(500); s.shot("saved"); s.wait(2600); s.shot("won"); assertEquals(7, s.store.statsFor(g).currentLevel) }
        StepScreen("rescue", g, false, level = 12).use { s -> s.wait(1200); s.tap(.17f, .962f); s.wait(700); s.shot("hint"); s.tap(.75f, .962f); s.wait(1400); s.shot("hinted") }
        var full = Rescue.endless(2, 8); while (Rescue.room(full) > 1 && !full.over) { val w = Rescue.words(full).entries.minBy { it.key.length }; full = (Rescue.send(full, w.value) as Rescue.Try.Cleared).after }
        StepScreen("rescue", g, false, endless = true, save = json(full)).use { s -> s.wait(1200); s.shot("danger") }
        StepScreen("rescue", g, false, 1280, 800, 1f, level = 40).use { it.wait(1400); it.shot("desk") }
        StepScreen("rescue", g, true, 2340, 1080, 2.75f, level = 40).use { it.wait(1400); it.shot("side") }
        StepScreen("rescue", g, false, 720, 1280, 2.1f, level = 40).use { it.wait(1400); it.shot("small") }
        StepScreen("rescue", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}

/** Where cell ([col], [row]) of the well is on the upright 1080 by 2340 phone picture, as shares of the screen. Measured from a picture. */
fun rescueCellOnPhone(col: Int, row: Int): Pair<Float, Float> = RescueSpot.x0 + col * RescueSpot.dx to RescueSpot.y0 - row * RescueSpot.dy
object RescueSpot { var x0 = .173f; var dx = .108f; var y0 = .767f; var dy = .05f }
