package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MiniGolfTest {
    /** The bot: the best of many putts each time, as a careful player would find. Returns the strokes it took. */
    private fun botPlays(h: GolfHole): Int {
        var x = h.tee.first; var y = h.tee.second; var strokes = 0; var t = 0f
        while (strokes < MiniGolf.most(h.par)) {
            val (a, p) = MiniGolf.bestPutt(h, x, y, t, 72, 9); val run = MiniGolf.putt(h, x, y, a, p, t); strokes++; t += run.path.size * MiniGolf.DT + 2f
            when (run.end) { PuttEnd.CUP -> return strokes; PuttEnd.WATER -> strokes++; else -> { x = run.path.last().first; y = run.path.last().second } }
        }
        return 99
    }

    @Test fun holesAreClosedAndJoined() {
        val all = MiniGolf.Made + (0 until 60).map { MiniGolf.make(it * 17 + 3, (it % 6) / 5f) }
        for (h in all) {
            val far = MiniGolf.distances(h); val tee = (h.tee.first / MiniGolf.CELL).toInt() to (h.tee.second / MiniGolf.CELL).toInt()
            assertTrue(tee in far, "tee not joined to the cup in ${h.name}"); assertTrue(MiniGolf.cellAt(h, h.cup.first, h.cup.second)?.lie in listOf(Lie.GRASS, Lie.POST).take(1), "cup not on grass")
            assertTrue(MiniGolf.cellAt(h, h.tee.first, h.tee.second)?.lie == Lie.GRASS, "tee not on grass"); assertTrue(h.par in 2..5)
            // A hard putt anywhere never leaves the course.
            for (k in 0 until 16) { val run = MiniGolf.putt(h, h.tee.first, h.tee.second, k * .3927f, 1f); for ((px, py) in run.path) assertTrue(px in -.01f..MiniGolf.W + .01f && py in -.01f..MiniGolf.L + .01f, "ball escaped") }
        }
    }

    @Test fun everyHoleIsPuttable() {
        val made = MiniGolf.Made.map { botPlays(it) }; println("@ made holes: ${MiniGolf.Made.map { it.par }} -> $made")
        made.forEachIndexed { i, n -> assertTrue(n <= MiniGolf.Made[i].par + 1, "${MiniGolf.Made[i].name} took $n") }
        var over = 0; val n = 30; var sum = 0
        for (i in 0 until n) { val h = MiniGolf.make(i * 31 + 7, i / (n - 1f)); val k = botPlays(h); sum += k - h.par; assertTrue(k < 99, "generated hole $i was not finished"); if (k > h.par + 1) over++ }
        println("@ generated: $over of $n over par+1, mean ${sum / n.toFloat()} to par"); assertTrue(over <= 3)
    }

    @Test fun cupWaterAndCard() {
        val h = MiniGolf.Made[0]; var s = MiniGolf.new(1, 5, false)
        val (a, p) = MiniGolf.bestPutt(h, s.x, s.y); val run = MiniGolf.putt(h, s.x, s.y, a, p); assertEquals(PuttEnd.CUP, run.end)
        s = MiniGolf.after(s, h, run); assertEquals(1, s.hole); assertEquals(listOf(1), s.cards); assertEquals(0, s.strokes)
        val wet = MiniGolf.Made[5]; var w = MiniGolf.new(1, 5, false).copy(hole = 5, x = wet.tee.first, y = wet.tee.second)
        val splash = MiniGolf.putt(wet, wet.tee.first - .08f, wet.tee.second, -1.5708f, .6f); assertEquals(PuttEnd.WATER, splash.end)
        w = MiniGolf.after(w.copy(x = wet.tee.first - .08f), wet, splash); assertEquals(2, w.strokes); assertEquals(wet.tee.first - .08f, w.x)
        // Fast over the cup does not drop.
        val dx = h.cup.first - h.tee.first; val dy = h.cup.second - h.tee.second; val far = kotlin.math.hypot(dx, dy)
        // Aimed a little off the middle, as most putts are: too fast lips out.
        val fast = MiniGolf.putt(h, h.tee.first, h.tee.second, kotlin.math.atan2(dy, dx) + MiniGolf.CUP * .6f / far, 1f)
        fun off(p: Pair<Float, Float>) = kotlin.math.hypot(p.first - h.cup.first, p.second - h.cup.second)
        val near = fast.path.indexOfFirst { off(it) < MiniGolf.CUP }; assertTrue(near >= 0 && fast.path.drop(near).any { off(it) > MiniGolf.CUP + .01f }, "a fast putt drops on the way past")
        assertEquals(5, MiniGolf.stableford(1, 3)); assertEquals(3, MiniGolf.stableford(2, 3)); assertEquals(0, MiniGolf.stableford(7, 3))
    }

    @Test fun roundsEndAndEndlessGoesOn() {
        var s = MiniGolf.new(4, 9, false); var guard = 0
        while (!s.over && guard++ < 200) { val h = MiniGolf.hole(s.level, s.seed, s.hole, false); val (a, p) = MiniGolf.bestPutt(h, s.x, s.y, 0f, 48, 7); s = MiniGolf.after(s, h, MiniGolf.putt(h, s.x, s.y, a, p)) }
        assertTrue(s.over); assertEquals(9, s.cards.size); println("@ level 4 round: ${s.total} on par ${s.parSoFar}, goal ${MiniGolf.goal(4, s.parSoFar)}")
        var e = MiniGolf.new(1, 9, true); guard = 0
        while (e.hole < 14 && guard++ < 200) { val h = MiniGolf.hole(1, e.seed, e.hole, true); val (a, p) = MiniGolf.bestPutt(h, e.x, e.y, 0f, 48, 7); e = MiniGolf.after(e, h, MiniGolf.putt(h, e.x, e.y, a, p)) }
        assertTrue(!e.over && e.hole >= 14 && e.points > 0 && e.cards.size <= 9)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("mini_golf_9")!!
        fun json(s: GolfState) = GameSaveJson.encodeToString(GolfState.serializer(), s)
        SportScreen("golf", g, false, level = 1).use { v -> v.wait(900); v.shot("start"); v.drag(.5f, .60f, .5f, .78f, 300) { v.shot("pull") }; v.wait(500); v.shot("roll"); v.wait(2500); v.shot("after") }
        val mill = MiniGolf.Made[4]; SportScreen("golf", g, true, level = 1, save = json(MiniGolf.new(1, 3, false).copy(hole = 4, cards = listOf(2, 3, 2, 3), pars = listOf(2, 3, 2, 2), x = mill.tee.first, y = mill.tee.second))).use { v -> v.wait(900); v.shot("mill"); v.tap(.3f, .9f); v.wait(400) }
        val isl = MiniGolf.Made[8]; SportScreen("golf", g, false, level = 1, save = json(MiniGolf.new(1, 3, false).copy(hole = 8, cards = listOf(2, 3, 2, 3, 3, 3, 4, 2), pars = listOf(2, 3, 2, 2, 3, 3, 3, 3), x = isl.tee.first, y = isl.tee.second))).use { v -> v.wait(900); v.shot("island") }
        SportScreen("golf", g, false, level = 7).use { v -> v.wait(900); v.shot("gen") }
        SportScreen("golf", g, false, 1280, 800, 1f, level = 2).use { it.wait(900); it.shot("desk") }
        SportScreen("golf", g, true, 2340, 1080, 2.75f, level = 2).use { it.wait(900); it.shot("side") }
        SportScreen("golf", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("golf", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
