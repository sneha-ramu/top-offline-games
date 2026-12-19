package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import kotlin.time.measureTimedValue

class GardenTest {
    /** Plays only by certain steps. Reaching the end proves the garden needs no guess. */
    private fun solve(start: GardenState, first: Int, until: Int = 9999): GardenState {
        var s = Garden.plant(start, first); s = Garden.tap(s, first).state; var n = 0
        while (!Garden.won(s) && n < until) { val h = assertNotNull(Garden.hint(s)); assertFalse("hard to see" in h.words, "level ${s.level}: a guess would be needed"); assertTrue(h.words.length <= 124, h.words); for (i in h.at) assertEquals(h.put == 2, i in s.bulbs, h.words); s = Garden.follow(s, h).state; assertTrue(n++ < 900); assertEquals(0, s.slips) }
        return s
    }

    @Test fun everyGardenCanBeThoughtOut() {
        repeat(12) { Garden.make(10, 14, 22, 40, 2, it + 1) }
        for (level in (1..40) + listOf(45, 55, 70, 80, 120, 400)) { val p = Garden.plan(level); val s = Garden.new(level, levelSeed(level, 25)); val first = level * 37 % (p.w * p.h)
            val (made, t) = measureTimedValue { Garden.plant(s, first) }; assertEquals(p.count, made.bulbs.toSet().size); assertTrue(first !in made.bulbs && Garden.number(made, first) == 0); if (level % 8 == 0 || level > 40) println("    L$level ${p.w}x${p.h} ${p.count} bulbs: ${t.inWholeMilliseconds} ms"); solve(s, first) }
        for (grade in 0..3) { var worst = 0L; var sum = 0L; for (seed in 1..15) { val s = Garden.new(1, seed, true, grade, lying = seed % 2 == 0); val (_, t) = measureTimedValue { Garden.plant(s, seed * 5) }; worst = maxOf(worst, t.inWholeMilliseconds); sum += t.inWholeMilliseconds; solve(s, seed * 5) }; println("    ${Garden.Grades[grade]}: ${sum / 15} ms, worst $worst") }
    }

    @Test fun beginnerGardenLeavesAChoiceAfterTheOpeningFlood() {
        val empty = Garden.new(1, 1193)
        val centre = empty.w * (empty.h / 2) + empty.w / 2
        val planted = Garden.plant(empty, centre)
        assertEquals(planted, Garden.plant(empty, centre))
        assertEquals(planted, Garden.plant(planted, 0))
        assertEquals(0, Garden.number(planted, centre))
        val first = Garden.tap(planted, centre)
        assertNull(first.slip)
        assertFalse(Garden.won(first.state))
        assertTrue(Garden.won(solve(empty, centre)))
    }

    @Test fun tapsMarksAndMistakes() {
        val s = GardenState(1, 0, false, 4, 4, 2, 1, listOf(0, 3)); val a = Garden.tap(s, 12); assertTrue(a.opened.size > 8); assertNull(a.slip)
        val m = Garden.mark(a.state, 0); assertEquals(GardenState.MARKED, m.cells[0]); assertTrue(Garden.tap(m, 0).opened.isEmpty(), "a marked square is safe from taps")
        val b = Garden.tap(s, 3); assertEquals(3, b.slip); assertEquals(1, b.state.slips); assertEquals(GardenState.SLIP, b.state.cells[3])
        val one = Garden.tap(s, 1).state; val marked = Garden.mark(one, 0); val chord = Garden.tap(marked, 1); assertTrue(chord.opened.isNotEmpty() && chord.slip == null); val wrong = Garden.mark(one, 4); assertEquals(0, Garden.tap(wrong, 1).slip); assertTrue(Garden.hint(wrong)!!.wrong)
        assertEquals(b.state, GameSaveJson.decodeFromString(GardenState.serializer(), GameSaveJson.encodeToString(GardenState.serializer(), b.state)))
    }

    @Test fun gardenOnScreen() {
        val g = GameCatalog500.byId("minesweeper")!!; fun json(s: GardenState) = GameSaveJson.encodeToString(GardenState.serializer(), s)
        for (dark in listOf(false, true)) StepScreen("garden", g, dark, level = if (dark) 16 else 2).use { s -> s.wait(900); s.shot("start"); s.tap(.5f, .5f); s.wait(160); s.shot("opening"); s.wait(1100); s.shot("open"); s.tap(.28f, .955f); s.wait(600); s.shot("hint") }
        val mid = solve(Garden.new(20, 77), 60, 26)
        for (dark in listOf(false, true)) StepScreen("garden", g, dark, level = 20, save = json(mid)).use { s -> s.wait(900); s.shot("mid"); if (!dark) { s.press(.5f, .45f); s.wait(420); s.release(.5f, .45f); s.wait(300); s.shot("held") } }
        var n = 0; var near = mid; while (!Garden.won(near)) { n++; val h = Garden.hint(near)!!; val t = Garden.follow(near, h).state; if (Garden.won(t)) break; near = t }
        StepScreen("garden", g, false, level = 20, save = json(near)).use { s -> s.wait(900); s.tap(.28f, .955f); s.wait(600); s.tap(.75f, .965f); s.wait(900); s.shot("bloom"); s.wait(700); s.shot("bloom2"); s.wait(1800); s.shot("won"); assertEquals(21, s.store.statsFor(g).currentLevel) }
        StepScreen("garden", g, true, level = 20, save = json(near)).use { s -> s.wait(900); s.tap(.28f, .955f); s.wait(600); s.tap(.75f, .965f); s.wait(1600); s.shot("bloom2") }
        val slip = mid.copy(cells = mid.cells.toMutableList().also { c -> mid.bulbs.first { b -> c[b] == 0 }.let { c[it] = GardenState.SLIP } }); StepScreen("garden", g, false, level = 20, save = json(slip)).use { s -> s.wait(900); s.shot("slip") }
        StepScreen("garden", g, false, level = 80, save = json(solve(Garden.new(80, 5), 180, 30))).use { s -> s.wait(900); s.shot("huge"); s.draw(listOf(.6f to .6f, .3f to .4f)); s.wait(200); s.shot("moved"); s.tap(.5f, .955f); s.wait(300); s.shot("whole") }
        StepScreen("garden", g, false, 1280, 800, 1f, endless = true).use { s -> s.wait(900); s.tap(.62f, .55f); s.wait(1400); s.shot("desk") }
        StepScreen("garden", g, true, 2340, 1080, 2.75f, level = 16).use { s -> s.wait(900); s.tap(.65f, .55f); s.wait(1400); s.shot("side") }
        StepScreen("garden", g, false, 720, 1280, 2.1f, level = 12).use { s -> s.wait(900); s.tap(.5f, .5f); s.wait(1400); s.shot("small"); s.tap(.88f, .2f); s.wait(500); s.shot("options") }
        StepScreen("garden", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
