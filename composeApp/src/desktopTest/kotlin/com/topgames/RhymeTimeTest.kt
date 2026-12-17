package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class RhymeTimeTest {
    private val game get() = GameCatalog500.byId("five_letter_guess")!!.copy(id = "rhyme_time_pairs", title = "Rhyme Time", subtitle = "Pair the pictures that rhyme")
    private fun json(s: RhymeState) = GameSaveJson.encodeToString(RhymeState.serializer(), s)

    @Test fun groupsRhymeAndAreUnique() {
        val all = RhymeTime.words; assertEquals(all.size, all.toSet().size, "a word is in two families")
        for (g in RhymeTime.groups) { assertTrue(g.size >= 2); val end = g.first().takeLast(2); for (w in g) assertTrue(w.takeLast(2) == end || w.takeLast(3).drop(1) == end.takeLast(2) || w in setOf("key", "bear", "pear", "chair", "whale", "snail", "pail", "bone", "cone", "phone", "rain", "train", "chain", "rose", "hose", "cake", "snake", "rake", "boat", "goat", "coat", "mouse", "house"), "$w in $g") }
        assertTrue(RhymeTime.groups.size >= 20)
    }

    @Test fun rules() {
        val s = RhymeTime.new(1, 3); assertEquals(6, s.cards.size); assertEquals(3, s.goal)
        for (c in s.cards) assertEquals(1, s.cards.count { it.group == c.group && it.id != c.id }, "every card has exactly one partner")
        val a = s.cards[0]; val b = RhymeTime.partner(s, a.id)!!; val wrong = s.cards.first { it.group != a.group }
        val p = (RhymeTime.tap(s, a.id) as RhymeTime.Tap.Picked).s; assertEquals(a.id, p.picked)
        val m = RhymeTime.tap(p, wrong.id) as RhymeTime.Tap.Miss; assertEquals(1, m.s.misses); assertEquals(-1, m.s.picked)
        val back = (RhymeTime.tap(p, a.id) as RhymeTime.Tap.Picked).s; assertEquals(-1, back.picked)
        val pr = RhymeTime.tap(p, b.id) as RhymeTime.Tap.Pair; assertEquals(1, pr.s.found); assertTrue(RhymeTime.card(pr.s, a.id)!!.gone)
        var t = pr.s; while (!RhymeTime.won(t)) { val c = RhymeTime.live(t).first(); t = (RhymeTime.tap((RhymeTime.tap(t, c.id) as RhymeTime.Tap.Picked).s, RhymeTime.partner(t, c.id)!!.id) as RhymeTime.Tap.Pair).s }
        assertTrue(RhymeTime.over(t)); assertEquals(3, RhymeTime.stars(t.copy(misses = 0)))
        assertTrue(RhymeTime.timeUp(RhymeTime.tick(s, 999f)))
        assertNotNull(RhymeTime.hintPair(s)); assertEquals(1, RhymeTime.hint(s).hints)
        assertEquals(s, GameSaveJson.decodeFromString(RhymeState.serializer(), json(s)))
    }

    @Test fun levelsAndEndless() {
        for (lv in 1..200) { val s = RhymeTime.new(lv, lv); assertEquals(RhymeTime.pairsFor(lv) * 2, s.cards.size); assertTrue(s.left / RhymeTime.pairsFor(lv) >= 3.2f) }
        // A child who needs 4 seconds a pair with a miss now and then still beats level 1 and level 20.
        for (lv in listOf(1, 20)) { var s = RhymeTime.new(lv, 9); val r = Random(lv)
            while (!RhymeTime.over(s)) { s = RhymeTime.tick(s, if (lv == 1) 5f else 2.6f); if (RhymeTime.over(s)) break; val c = RhymeTime.live(s)[r.nextInt(RhymeTime.live(s).size)]; s = (RhymeTime.tap((RhymeTime.tap(s, c.id) as RhymeTime.Tap.Picked).s, RhymeTime.partner(s, c.id)!!.id) as RhymeTime.Tap.Pair).s }
            assertTrue(RhymeTime.won(s), "level $lv lost with ${s.found} pairs") }
        var e = RhymeTime.endless(4); repeat(30) { val c = RhymeTime.live(e).first(); e = RhymeTime.tick(e, 3f); if (!RhymeTime.over(e)) e = (RhymeTime.tap((RhymeTime.tap(e, c.id) as RhymeTime.Tap.Picked).s, RhymeTime.partner(e, c.id)!!.id) as RhymeTime.Tap.Pair).s }
        assertEquals(RhymeTime.EndlessPairs * 2, RhymeTime.live(e).size, "endless keeps the board full"); assertTrue(e.found >= 20)
        var slow = RhymeTime.endless(5); var n = 0; while (!RhymeTime.over(slow) && n++ < 500) { slow = RhymeTime.tick(slow, 8f); if (!RhymeTime.over(slow)) { val c = RhymeTime.live(slow).first(); slow = (RhymeTime.tap((RhymeTime.tap(slow, c.id) as RhymeTime.Tap.Picked).s, RhymeTime.partner(slow, c.id)!!.id) as RhymeTime.Tap.Pair).s } }
        assertTrue(RhymeTime.over(slow), "endless never ends for a slow player")
    }

    /** Taps the card at board index [i] for a board of [n] cards in [cols] columns (portrait 1080x2340 layout measured from a picture). */
    @Test fun rhymeOnScreen() {
        val g = game
        for (dark in listOf(false, true)) {
            val s0 = RhymeTime.new(if (dark) 12 else 2, 5)
            StepScreen("rhyme", g, dark, level = s0.level, save = json(s0)).use { s -> s.wait(700); s.shot("deal"); s.wait(2600); s.shot("start") }
        }
        StepScreen("rhyme", g, false, endless = true, save = json(RhymeTime.endless(7))).use { s -> s.wait(2800); s.shot("endless"); s.tap(.25f, .955f); s.wait(400); s.shot("hint") }
        val nearly = RhymeTime.new(3, 8).let { s -> var t = s; while (t.found < t.goal - 1) { val c = RhymeTime.live(t).first(); t = (RhymeTime.tap((RhymeTime.tap(t, c.id) as RhymeTime.Tap.Picked).s, RhymeTime.partner(t, c.id)!!.id) as RhymeTime.Tap.Pair).s }; t }
        StepScreen("rhyme", g, false, level = 3, save = json(nearly)).use { s -> s.wait(2800); s.shot("nearly") }
        StepScreen("rhyme", g, true, level = 6, save = json(RhymeTime.new(6, 2).copy(left = 3f))).use { s -> s.wait(2800); s.shot("late"); s.wait(2500); s.shot("timeup"); s.wait(2500); s.shot("lost") }
        StepScreen("rhyme", g, false, 1280, 800, 1f, level = 20).use { it.wait(2800); it.shot("desk") }
        StepScreen("rhyme", g, true, 2340, 1080, 2.75f, level = 12).use { it.wait(2800); it.shot("side") }
        StepScreen("rhyme", g, false, 720, 1280, 2.1f, level = 25).use { it.wait(2800); it.shot("small") }
        StepScreen("rhyme", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
