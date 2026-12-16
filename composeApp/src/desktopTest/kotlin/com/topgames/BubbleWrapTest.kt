package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class BubbleWrapTest {
    /** Pops along the hint, one swipe per hint, the way a calm player would. Returns the number of swipes. */
    private fun play(start: WrapState, limit: Int = 4000): Pair<WrapState, Int> {
        var s = start; var swipes = 0
        while (!BubbleWrap.won(s) && swipes < limit) {
            val h = BubbleWrap.hint(s); assertTrue(h.cells.isNotEmpty(), "no hint at ${s.progress}/${s.target} ${s.goal}"); assertTrue(h.text.length in 10..90)
            var n = 0; for (i in h.cells) { BubbleWrap.pop(s, i, n + 1)?.let { s = it; n++ }; if (BubbleWrap.won(s)) break }
            if (n == 0) s = BubbleWrap.fresh(s)
            swipes++
        }
        return s to swipes
    }

    @Test fun everyLevelIsWonCalmly() {
        val out = ArrayList<String>()
        for (level in (1..60) + listOf(99, 250)) {
            val s0 = BubbleWrap.new(level, false, level); assertTrue(s0.isUsable); assertTrue(s0.target > 0, "level $level has no goal")
            if (s0.goal == WrapGoal.SHAPE) assertTrue(s0.target >= 6, "level $level: the picture has only ${s0.target} bubbles")
            val (s, swipes) = play(s0); assertTrue(BubbleWrap.won(s), "level $level never finished"); out += "$level:${s0.goal.name.lowercase()}${s0.target}/${s0.cols}x${s0.rows}/$swipes"
            if (level <= 5) assertTrue(swipes <= 12, "level $level took $swipes swipes")
        }
        println(out.joinToString(" "))
    }

    @Test fun popsOneAtATimeAndSheetsTurnOver() {
        var s = BubbleWrap.new(1, false, 3); assertEquals(WrapGoal.POP, s.goal)
        assertNull(BubbleWrap.pop(s, -1)); s = BubbleWrap.pop(s, 0)!!; assertNull(BubbleWrap.pop(s, 0), "a flat bubble cannot pop again"); assertEquals(1, s.total)
        // Popping a whole sheet lays a fresh one at once and counts it.
        var e = BubbleWrap.new(1, true, 4, 0); repeat(e.size) { e = BubbleWrap.pop(e, it)!! }
        assertEquals(1, e.sheets); assertEquals(e.size, BubbleWrap.left(e)); assertEquals(35, e.total); assertFalse(BubbleWrap.won(e), "Endless never ends")
        repeat(3 * 35) { e = BubbleWrap.pop(e, it % 35)!! }; assertEquals(4, e.sheets); assertTrue(e.shape.isNotEmpty() || e.sheets % 3 != 2)
    }

    @Test fun picturesReadOnEverySheet() {
        for (kind in BubbleWrap.ShapeNames.indices) for ((c, r) in listOf(5 to 7, 6 to 8, 7 to 9, 8 to 11)) {
            val m = BubbleWrap.shapeMask(c, r, kind); val n = m.count { it == '1' }; assertTrue(n >= 6 && n < c * r * .8f, "${BubbleWrap.ShapeNames[kind]} on $c x $r has $n bubbles")
            if (c == 8) { println(BubbleWrap.ShapeNames[kind]); m.chunked(c).forEachIndexed { i, row -> println((if (i % 2 == 1) " " else "") + row.map { if (it == '1') "o " else ". " }.joinToString("")) } }
        }
    }

    @Test fun oneSwipeCountsForTheSweepGoal() {
        var s = BubbleWrap.new(4, false, 1); assertEquals(WrapGoal.SWEEP, s.goal)
        for (k in 1..s.target - 1) s = BubbleWrap.pop(s, k - 1, k)!!; assertFalse(BubbleWrap.won(s))
        s = BubbleWrap.pop(s, 20, 1)!!; assertEquals(s.target - 1, s.progress, "a new swipe starts again from one")
        s = BubbleWrap.pop(s, s.target - 1, s.target)!!; assertTrue(BubbleWrap.won(s))
    }

    @Test fun saveCarriesOn() {
        var s = BubbleWrap.new(3, false, 9); repeat(11) { s = BubbleWrap.pop(s, it * 2)!! }
        assertEquals(s, GameSaveJson.decodeFromString(WrapState.serializer(), GameSaveJson.encodeToString(WrapState.serializer(), s)))
        assertTrue(play(s).first.let { BubbleWrap.won(it) })
    }

    @Test fun calmGamesAreOnTheList() {
        val ids = GameCatalog500.uniqueGames.map { it.id }.toSet()
        for (id in listOf("bubble_wrap_zen", "bamboo_chimes_zen", "newton_cradle_3d", "kinetic_sand_studio", "fidget_switches_zen", "glow_mandala_zen")) assertTrue(id in ids, "$id is not on the list")
        println("hidden twins: " + listOf("newton_cradle_zen", "zen_sand_garden").map { it to (it in ids) })
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("bubble_wrap_zen")!!
        fun at(level: Int, pops: Int, endless: Boolean = false, pace: Int = 1): String { var s = BubbleWrap.new(level, endless, 5, pace); var k = 0; while (k < pops) { s = BubbleWrap.pop(s, (k * 7) % s.size) ?: BubbleWrap.pop(s, (0 until s.size).first { !BubbleWrap.isPopped(s, it) })!!; k++ }; return GameSaveJson.encodeToString(WrapState.serializer(), s) }
        GameScreen("wrap", g, false).use { s -> s.shot("start"); s.tap(.3f, .4f); s.wait(80); s.shot("pop"); s.drag(.1f, .5f, .9f, .52f, 400); s.wait(500); s.shot("swipe")
            s.tap(.2f, .94f); s.wait(600); s.shot("hint") }
        GameScreen("wrap2", g, true, level = 2, save = at(2, 9)).use { s -> s.drag(.15f, .45f, .85f, .47f, 300); s.wait(400); s.shot("shape") }
        GameScreen("wrap7", g, false, level = 7, save = at(7, 30)).use { s -> s.wait(300); s.shot("play") }
        GameScreen("wrap", g, false, endless = true, save = at(1, 33, true, 0)).use { s -> s.shot("endless"); for (k in 0..8) s.drag(.05f, .35f + k * .055f, .95f, .35f + k * .055f, 160); s.wait(200); s.shot("turn"); s.wait(900); s.shot("fresh") }
        GameScreen("wrap", g, true, endless = true, save = at(1, 60, true, 2)).use { s -> s.wait(300); s.shot("large") }
        GameScreen("wrap", g, false, 1280, 800, 1f, level = 9, save = at(9, 20)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("wrap", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 14)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("wrap", g, false, 720, 1280, 2.1f, level = 12, save = at(12, 25)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("wrap", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
    }
}
