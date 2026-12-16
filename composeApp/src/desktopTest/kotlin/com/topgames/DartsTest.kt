package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DartsTest {
    @Test fun bedsAreRight() {
        for (b in Darts.Beds) { val m = Darts.middle(b); assertEquals(b, Darts.bed(m.x, m.y)) }
        assertEquals(Bed(20, 1), Darts.bed(0f, 130f)); assertEquals(Bed(6, 1), Darts.bed(130f, 0f)); assertEquals(Bed(3, 1), Darts.bed(0f, -130f)); assertEquals(Bed(11, 1), Darts.bed(-130f, 0f)); assertEquals(0, Darts.bed(0f, 175f).points)
    }

    @Test fun finishesAreRight() {
        val none = setOf(169, 168, 166, 165, 163, 162, 159)
        for (n in 2..170) { val w = Darts.out(n, 3); if (n in none) assertNull(w, "$n") else { assertNotNull(w, "no finish for $n"); assertEquals(n, w.sumOf { it.points }); assertEquals(2, w.last().times); assertTrue(w.size <= 3) } }
        println("@ 170 ${Darts.out(170, 3)} 100 ${Darts.out(100, 3)} 61 ${Darts.out(61, 3)} 41 ${Darts.out(41, 3)}")
    }

    @Test fun rulesAreRight() {
        fun at(b: Bed) = Darts.middle(b)
        val s = Darts.new(1, 1, false, false).copy(mine = 40, before = 40)
        assertEquals(DartNote.WON, Darts.land(s, at(Bed(20, 2))).note); assertEquals(0, Darts.land(s, at(Bed(20, 2))).state.winner)
        val bust = Darts.land(Darts.land(s, at(Bed(10, 1))).state, at(Bed(20, 2))); assertEquals(DartNote.BUST, bust.note); assertEquals(40, bust.state.mine); assertTrue(Darts.visitOver(bust.state)); assertEquals(1, Darts.step(bust.state).turn)
        assertEquals(DartNote.BUST, Darts.land(s.copy(mine = 20, before = 20), at(Bed(20, 1))).note) // Zero without a double.
        assertEquals(DartNote.BUST, Darts.land(s.copy(mine = 20, before = 20), at(Bed(19, 1))).note) // One is left.
        var t = Darts.new(1, 1, false, false); repeat(3) { t = Darts.land(t, at(Bed(20, 3))).state }; assertEquals(121, t.mine); assertEquals(180, t.bestVisit); assertTrue(Darts.visitOver(t))
        // Three misses are a visit too.
        var m = Darts.new(1, 1, false, false); repeat(3) { m = Darts.land(m, DartAt(0f, 200f)).state }; assertTrue(Darts.visitOver(m))
        // Bust on the very first dart.
        assertTrue(Darts.visitOver(Darts.land(s.copy(mine = 5, before = 5), at(Bed(20, 1))).state))
    }

    @Test fun computerGetsBetter() {
        val need = ArrayList<Float>()
        for (level in listOf(1, 3, 6, 10, 20, 40)) { var sum = 0; val n = 60; for (i in 0 until n) { val r = Random(i * 7 + level); var s = Darts.new(level, i, false, false, first = 1); var k = 0; while (s.winner < 0 && k++ < 900) { s = Darts.land(s, Darts.think(s, rng = r)).state; if (Darts.visitOver(s)) s = Darts.step(s).copy(turn = 1, before = s.theirs) }; assertTrue(s.winner == 1, "level $level never finished"); sum += k }; need += sum / n.toFloat(); println("level $level needs ${sum / n.toFloat()} darts") }
        assertTrue(need.first() > 40f, "level 1 too strong"); assertTrue(need.last() in 8.5f..14f, "level 40 too weak"); assertTrue(need.zipWithNext().all { (a, b) -> b < a * 1.05f })
        // A person who swipes well at what the game suggests.
        val r = Random(5); var sum = 0; for (i in 0 until 60) { var s = Darts.new(1, i, false, false); var k = 0; while (s.winner < 0 && k++ < 900) { s = Darts.land(s, Darts.scatter(Darts.middle(Darts.wish(s.mine, 3 - s.darts.size)), .16f, r)).state; if (Darts.visitOver(s)) s = Darts.step(s).copy(turn = 0, before = s.mine) }; sum += k }; println("@ a good swipe needs ${sum / 60f} darts")
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("pro_darts")!!
        fun json(s: DartsState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(DartsState.serializer()), DuoSave(if (two) null else s, if (two) s else null, two))
        SportScreen("darts", g, false, level = 2).use { v -> v.wait(500); v.shot("start"); v.drag(.5f, .80f, .5f, .66f, 130) { v.shot("swipe") }; v.wait(90); v.shot("fly"); v.wait(330); v.shot("stick"); v.wait(900); repeat(2) { v.drag(.5f, .80f, .5f, .62f, 130); v.wait(1100) }; v.shot("visit"); v.wait(3200); v.shot("rival") }
        val end = DartsState(5, 4, mine = 72, theirs = 60, before = 90, darts = listOf(Darts.middle(Bed(18, 1))), scored = listOf(18), thrown = 16, bestVisit = 100)
        SportScreen("darts", g, true, level = 5, save = json(end)).use { v -> v.wait(500); v.shot("out"); v.drag(.5f, .45f, .62f, .40f, 200) { v.shot("aim") } }
        SportScreen("darts", g, false, level = 5, save = json(end.copy(mine = 40, before = 40, darts = emptyList(), scored = emptyList()))).use { v -> v.wait(500); repeat(3) { v.drag(.5f, .80f, .5f, .64f, 130); v.wait(900) }; v.shot("double") }
        SportScreen("darts3", g, false, save = json(DartsState(1, 3, true, true, mine = 141, theirs = 85, turn = 1, before = 85, won = 1, lost = 2, thrown = 12), true)).use { it.wait(700); it.shot("two") }
        SportScreen("darts", g, false, 1280, 800, 1f, level = 5, save = json(end)).use { it.wait(700); it.shot("desk") }
        SportScreen("darts", g, true, 2340, 1080, 2.75f, level = 5, save = json(end)).use { it.wait(700); it.shot("side") }
        SportScreen("darts", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("darts", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
