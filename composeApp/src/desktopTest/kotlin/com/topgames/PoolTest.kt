package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PoolTest {
    private fun state(balls: Map<Int, Pair<Float, Float>>, turn: Int = 0, plain: Int = -1) = PoolState(3, 5, xs = List(16) { balls[it]?.first ?: 0f }, ys = List(16) { balls[it]?.second ?: 0f }, down = (1..15).filter { it !in balls }, turn = turn, plain = plain, breaking = false, inHand = false)

    @Test fun rackIsTight() {
        val s = Pool.new(1, 7, false, false)
        for (a in 1..15) for (b in a + 1..15) assertTrue(hypot(s.xs[a] - s.xs[b], s.ys[a] - s.ys[b]) > Pool.R * 2 - .0002f, "$a and $b lie inside each other")
        assertTrue(Pool.free(s, s.xs[0], s.ys[0]))
    }

    @Test fun rulesAreRight() {
        val up = -Math.PI.toFloat() / 2
        // Straight pot of an own ball into the corner: same player goes on.
        val d = .7071f; val bx = .20f; val by = .20f
        val pot = state(mapOf(0 to (bx + .3f * d to by + .3f * d), 3 to (bx to by), 8 to (.9f to 1.9f), 12 to (.5f to 1.9f)), plain = 0)
        val aim = (Math.PI + Math.PI / 4).toFloat(); val r = Pool.play(pot, PoolShot(aim, .35f, 0f, -.4f)); assertEquals(PoolNote.POTTED, r.note); assertEquals(0, r.state.turn); assertTrue(3 in r.state.down)
        // The same ball belongs to the other player: wrong ball first, white may be moved.
        val w = Pool.play(pot.copy(plain = 1), PoolShot(aim, .35f, 0f, -.4f)); assertEquals(PoolNote.FOUL_WRONG, w.note); assertEquals(1, w.state.turn); assertTrue(w.state.inHand)
        // Table still open: the first ball decides.
        val o = Pool.play(pot.copy(plain = -1), PoolShot(aim, .35f, 0f, -.4f)); assertEquals(0, o.state.plain)
        // Black too early loses, black at the right time wins.
        val black = state(mapOf(0 to (bx + .3f * d to by + .3f * d), 8 to (bx to by), 3 to (.9f to 1.9f), 12 to (.5f to 1.9f)), plain = 0); assertEquals(1, Pool.play(black, PoolShot(aim, .35f, 0f, -.4f)).state.winner)
        val last = state(mapOf(0 to (bx + .3f * d to by + .3f * d), 8 to (bx to by), 12 to (.5f to 1.9f)), plain = 0); assertEquals(0, Pool.play(last, PoolShot(aim, .35f, 0f, -.4f)).state.winner)
        // Nothing touched.
        assertEquals(PoolNote.FOUL_NOTHING, Pool.play(state(mapOf(0 to (.5f to 1.5f), 1 to (.9f to .4f), 8 to (.9f to .8f)), plain = 0), PoolShot(up, .1f)).note)
    }

    @Test fun framesAlwaysEndAndStrengthCounts() {
        fun frames(ka: Float, kb: Float, n: Int): Int {
            var won = 0
            for (i in 0 until n) {
                var s = Pool.new(1, 100 + i, false, false, first = i % 2); var shots = 0
                while (s.winner < 0 && shots++ < 220) { val idea = Pool.think(s, if (s.turn == 0) ka else kb, Random(i * 1000 + shots)); if (s.inHand) s = Pool.place(s, idea.x, idea.y); s = Pool.play(s, idea.shot).state
                    for (b in 0..15) if (s.up(b)) assertTrue(s.xs[b] in -.01f..Pool.W + .01f && s.ys[b] in -.01f..Pool.L + .01f, "ball $b left the table: ${s.xs[b]} ${s.ys[b]}") }
                assertTrue(s.winner >= 0, "frame $i never ended"); if (s.winner == 0) won++
                if (i < 3) println("@ frame $i: $shots shots, winner ${s.winner}")
            }
            return won
        }
        val strong = frames(.9f, 0f, 14); println("@ strong against weak: $strong of 14"); assertTrue(strong >= 10)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("pool_8_ball")!!
        fun json(s: PoolState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(PoolState.serializer()), DuoSave(if (two) null else s, if (two) s else null, two))
        SportScreen("pool", g, false, level = 3).use { v -> v.wait(800); v.shot("start"); v.drag(.91f, .45f, .91f, .70f, 260) { v.shot("pull") }; v.wait(350); v.shot("break"); v.wait(1200); v.shot("break2"); v.wait(6000); v.shot("after"); v.wait(2500); v.shot("rival") }
        var mid = Pool.new(4, 12, false, false); var n = 0
        while (n++ < 60 && (mid.down.size < 5 || mid.turn != 0 || mid.plain < 0 || mid.winner >= 0)) { if (mid.winner >= 0) mid = Pool.new(4, 40 + n, false, false); val i = Pool.think(mid, .5f); if (mid.inHand) mid = Pool.place(mid, i.x, i.y); mid = Pool.play(mid, i.shot).state }
        SportScreen("pool", g, true, level = 4, save = json(mid)).use { v -> v.wait(700); v.shot("mid"); v.drag(.91f, .30f, .93f, .28f, 300) { v.shot("spin") } }
        SportScreen("pool2", g, false, level = 4, save = json(mid.copy(two = true, endless = true, inHand = true, won = 2, lost = 1), true)).use { v -> v.wait(700); v.shot("two") }
        SportScreen("pool", g, false, 1280, 800, 1f, level = 4, save = json(mid)).use { it.wait(700); it.shot("desk") }
        SportScreen("pool", g, true, 2340, 1080, 2.75f, level = 4, save = json(mid)).use { it.wait(700); it.shot("side") }
        SportScreen("pool", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("pool", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
