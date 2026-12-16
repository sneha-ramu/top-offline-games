package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.*

class FruitSliceTest {
    /** Cuts fruit near the top of its flight with a short swipe, keeping clear of bombs. [greedy] also lines up several at once. */
    private fun slicer(r: SliceRun, careful: Boolean = true, greedy: Boolean = false) {
        val ready = r.pieces.filter { it.fruit != SliceFruit.BOMB && it.vy > -1.5f && it.y < r.h - 1f }
        val bombs = r.pieces.filter { it.fruit == SliceFruit.BOMB }
        if (greedy && ready.size >= 3) { val row = ready.sortedBy { it.x }; val a = row.first(); val b = row.last(); if (!careful || bombs.none { segDist(it.x, it.y, a.x, a.y, b.x, b.y) < it.fruit.r + .6f }) { r.beginStroke(); for (i in 1 until row.size) r.swipe(row[i - 1].x, row[i - 1].y, row[i].x, row[i].y); r.finishStroke(); return } }
        for (p in ready.take(1)) { if (careful && bombs.any { hypot(it.x - p.x, it.y - p.y) < 2.2f }) continue; r.beginStroke(); r.swipe(p.x - .7f, p.y - .2f, p.x + .7f, p.y + .2f); r.endStroke() }
        if (!careful) for (b in bombs) if (b.vy > 0f) r.swipe(b.x - .5f, b.y, b.x + .5f, b.y)
    }
    private fun segDist(px: Float, py: Float, x0: Float, y0: Float, x1: Float, y1: Float): Float { val dx = x1 - x0; val dy = y1 - y0; val l = dx * dx + dy * dy; val k = if (l < 1e-6f) 0f else (((px - x0) * dx + (py - y0) * dy) / l).coerceIn(0f, 1f); return hypot(x0 + dx * k - px, y0 + dy * k - py) }
    private fun play(r: SliceRun, secs: Int, careful: Boolean = true, every: Int = 6): Float { var t = 0f; var n = 0
        while (!r.done && t < secs) { if (n++ % every == 0) slicer(r, careful, greedy = true); r.step(1f / Slice.HZ); t += 1f / Slice.HZ; for (p in r.pieces) assertTrue(p.x.isFinite() && p.y < r.h + 3f); r.events.clear() }
        return t }

    @Test fun everyLevelCanBeFinished() {
        val out = ArrayList<String>()
        for (level in (1..60) + listOf(90, 150)) for (h in listOf(17.8f, 10f)) { val r = SliceRun(Slice.new(level, false, 0)); r.h = h; r.w = if (h < 12f) 17f else 10f; val t = play(r, 900); assertTrue(r.done, "level $level ($h high): ${r.progress} of ${r.need} after ${t.toInt()} s"); if (h > 12f) out += "$level:${Slice.goal(level).first.name.lowercase()} ${r.need}/${t.toInt()}s/b${r.bombs}/m${r.missed}/*${Slice.stars(r.toState())}" }
        println(out.joinToString(" "))
    }

    /** Someone who cuts everything, bombs too, still finishes: a bomb only costs a star. */
    @Test fun bombsNeverStopALevel() { for (level in listOf(2, 7, 14, 26, 40)) { val r = SliceRun(Slice.new(level, false, 0)); play(r, 1500, careful = false); assertTrue(r.done, "level $level"); println("level $level cutting bombs too: ${r.bombs} bombs, ${Slice.stars(r.toState())} stars") } }

    @Test fun earlyLevelsAreGentle() { for (level in 1..3) { val r = SliceRun(Slice.new(level, false, 0)); play(r, 600); assertEquals(0, r.bombs); assertEquals(3, Slice.stars(r.toState()), "level $level: ${r.missed} missed") } }

    @Test fun zenHasNoBombsAndNoEnd() { val r = SliceRun(Slice.new(1, true, 77)); var seen = 0; var t = 0f; while (t < 600f) { if ((t * 120).toInt() % 6 == 0) slicer(r); r.step(1f / Slice.HZ); t += 1f / Slice.HZ; seen += r.pieces.count { it.fruit == SliceFruit.BOMB }; r.events.clear() }; assertEquals(0, seen); assertFalse(r.done); println("zen: ${r.wave} waves, ${r.sliced} cut, ${r.points} points, ${r.combos} combos") }

    @Test fun aSwipeCutsWhatItCrosses() {
        val r = SliceRun(Slice.new(4, false, 0)); while (r.pieces.isEmpty()) r.step(1f / Slice.HZ); val p = r.pieces[0]
        r.beginStroke(); r.swipe(p.x - 2f, p.y + p.fruit.r + .3f, p.x + 2f, p.y + p.fruit.r + .3f); assertTrue(r.pieces.contains(p), "a swipe that passes under the fruit leaves it")
        r.swipe(p.x - 2f, p.y, p.x + 2f, p.y); assertFalse(r.pieces.contains(p)); assertEquals(1, r.sliced); assertEquals(2, r.halves.size)
    }

    @Test fun threeInOneSwipeIsACombo() {
        val r = SliceRun(Slice.new(5, false, 0)); var n = 0; while (r.combos == 0 && n++ < 120 * 120) { slicer(r, greedy = true); r.step(1f / Slice.HZ) }
        assertTrue(r.combos >= 1, "no combo made")
    }

    @Test fun saveCarriesOn() {
        val r = SliceRun(Slice.new(8, false, 0)); play(r, 25); val s = r.toState(); assertTrue(s.isUsable)
        assertEquals(s, GameSaveJson.decodeFromString(SliceState.serializer(), GameSaveJson.encodeToString(SliceState.serializer(), s)))
        val b = SliceRun(s); assertEquals(r.progress, b.progress); play(b, 900); assertTrue(b.done)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("fruit_slice")!!
        fun after(level: Int, secs: Int, endless: Boolean = false): String { val r = SliceRun(Slice.new(level, endless, 9)); play(r, secs); return GameSaveJson.encodeToString(SliceState.serializer(), r.toState()) }
        // One long zigzag stroke down the board, so whatever is in the air gets cut.
        fun swipeAt(s: GameScreen, y: Float) { s.press(.08f, .27f); s.wait(16); var k = 0; var yy = .27f; while (yy < .78f) { val x = if (k % 2 == 0) .92f else .08f; for (i in 1..6) { s.move(if (k % 2 == 0) .08f + .84f * i / 6 else .92f - .84f * i / 6, yy + .05f * i / 6); s.wait(10) }; yy += .05f; k++ }; s.release(.5f, .8f) }
        GameScreen("slice", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .5f); s.wait(1700); s.shot("toss"); swipeAt(s, .42f); s.wait(60); s.shot("cut"); s.wait(1400); swipeAt(s, .38f); s.wait(80); s.shot("cut2") }
        for ((l, secs) in listOf(3 to 10, 5 to 14, 9 to 20)) GameScreen("slice$l", g, l == 5, level = l, save = after(l, secs)).use { s -> s.tap(.5f, .5f); s.wait(1900); swipeAt(s, .4f); s.wait(70); s.shot("play") }
        GameScreen("slice", g, true, endless = true, save = after(1, 40, true)).use { s -> s.tap(.5f, .5f); s.wait(1600); swipeAt(s, .36f); s.wait(70); s.shot("zen") }
        GameScreen("slice", g, false, 1280, 800, 1f, level = 13, save = after(13, 20)).use { s -> s.tap(.7f, .5f); s.wait(1700); s.drag(.35f, .45f, .95f, .4f, 140); s.wait(70); s.shot("desk") }
        GameScreen("slice", g, true, 2340, 1080, 2.75f, level = 20, save = after(20, 20)).use { s -> s.tap(.7f, .5f); s.wait(1700); s.drag(.3f, .45f, .95f, .4f, 140); s.wait(70); s.shot("side") }
        GameScreen("slice", g, false, 720, 1280, 2.1f, level = 7, save = after(7, 12)).use { s -> s.tap(.5f, .5f); s.wait(1800); swipeAt(s, .4f); s.wait(70); s.shot("small") }
        GameScreen("slice", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
