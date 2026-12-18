package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.NineSave
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.measureTime

class NineBallTest {
    private val game get() = GameCatalog500.byId("pool_8_ball")!!.copy(id = "uk_9ball_pool", title = "9-Ball Pool", subtitle = "Lowest ball first, sink the nine to win")

    private fun state(balls: Map<Int, Pair<Float, Float>>, mode: Int = 1, turn: Int = 0) =
        NineState(3, 5, mode, xs = List(10) { balls[it]?.first ?: 0f }, ys = List(10) { balls[it]?.second ?: 0f }, down = (1..9).filter { it !in balls }, turn = turn, breaking = false, inHand = false)

    private val d = .7071f; private val bx = .20f; private val by = .20f
    private val aim = (Math.PI + Math.PI / 4).toFloat()
    private val white = bx + .3f * d to by + .3f * d

    @Test fun rackIsADiamond() {
        val s = NineBall.rack(1, 7, 1, 1, 0)
        for (a in 1..9) for (b in a + 1..9) assertTrue(hypot(s.xs[a] - s.xs[b], s.ys[a] - s.ys[b]) > NineBall.R * 2 - .0002f, "$a and $b lie inside each other")
        assertEquals(NineBall.FootY, s.ys[1], .001f, "the 1 sits on the foot spot")
        assertEquals(NineBall.W / 2, s.xs[9], .001f); assertTrue(s.ys[9] < s.ys[1] - NineBall.R * 3, "the 9 in the middle")
        assertEquals(1, (1..9).count { s.ys[it] > s.ys[1] - .001f }, "only the 1 at the front")
        assertTrue(s.breaking && s.inHand)
    }

    @Test fun rulesAreRight() {
        // The lowest ball potted: the same player goes on.
        val pot = state(mapOf(0 to white, 3 to (bx to by), 5 to (.9f to 1.9f), 9 to (.5f to 1.9f)))
        val r = NineBall.play(pot, NineShot(aim, .35f, 0f, -.4f)); assertEquals(NineNote.POTTED, r.note); assertEquals(0, r.state.turn); assertFalse(r.state.up(3))
        // A higher ball first is a foul, even if it goes down: the other player may put the white anywhere.
        val wrong = state(mapOf(0 to white, 5 to (bx to by), 3 to (.9f to 1.9f), 9 to (.5f to 1.9f)))
        val w = NineBall.play(wrong, NineShot(aim, .35f, 0f, -.4f)); assertEquals(NineNote.FOUL_WRONG, w.note); assertEquals(1, w.state.turn); assertTrue(w.state.inHand); assertEquals(listOf(1, 0), w.state.fouls)
        // The 9 potted fairly wins at once, even with other balls still up.
        assertEquals(0, NineBall.play(state(mapOf(0 to white, 9 to (bx to by))), NineShot(aim, .35f, 0f, -.4f)).state.winner)
        // The 9 potted with a foul comes back to the foot spot.
        val foulNine = state(mapOf(0 to white, 9 to (bx to by), 2 to (.9f to 1.9f)))
        val f = NineBall.play(foulNine, NineShot(aim, .35f, 0f, -.4f)); assertTrue(f.nineSpotted); assertTrue(f.state.up(9)); assertEquals(-1, f.state.winner); assertEquals(NineBall.FootY, f.state.ys[9], .02f)
        // Nothing touched is a foul; three in a row lose the rack.
        val miss = state(mapOf(0 to (.5f to 1.5f), 1 to (.9f to .4f), 9 to (.9f to .8f)))
        val up = -Math.PI.toFloat() / 2
        assertEquals(NineNote.FOUL_NOTHING, NineBall.play(miss, NineShot(up + 1.2f, .1f)).note)
        val third = NineBall.play(miss.copy(fouls = listOf(2, 0)), NineShot(up + 1.2f, .1f)); assertEquals(NineNote.THREE_FOULS, third.note); assertEquals(1, third.state.winner)
        // A push-out needs no touch at all, and the other player may hand it back.
        val push = NineBall.play(miss.copy(pushChance = true), NineShot(up + 1.2f, .1f), push = true); assertEquals(NineNote.PUSH, push.note); assertTrue(push.state.pushed); assertEquals(1, push.state.turn); assertFalse(push.state.inHand)
        val back = NineBall.pass(push.state); assertEquals(0, back.turn); assertFalse(back.pushed); assertFalse(back.pushChance)
        // Push only counts on the shot after the break.
        assertEquals(NineNote.FOUL_NOTHING, NineBall.play(miss, NineShot(up + 1.2f, .1f), push = true).note)
        // Saving and loading keeps every detail.
        assertEquals(push.state, GameSaveJson.decodeFromString(NineState.serializer(), GameSaveJson.encodeToString(NineState.serializer(), push.state)))
    }

    @Test fun breakRules() {
        // A soft break that reaches no cushion with four balls is a foul.
        val s = NineBall.rack(1, 3, 2, 1, 0)
        val soft = NineBall.play(s, NineShot(-Math.PI.toFloat() / 2, .12f)); assertTrue(soft.note in setOf(NineNote.FOUL_BREAK, NineNote.FOUL_NOTHING), "${soft.note}"); assertTrue(soft.state.inHand); assertTrue(soft.state.pushChance)
        val hard = NineBall.play(s, NineShot(-Math.PI.toFloat() / 2, .98f)); assertTrue(hard.note in setOf(NineNote.BREAK, NineNote.WON), "${hard.note}"); assertTrue(hard.state.pushChance || hard.state.winner >= 0)
    }

    @Test fun ladderCanAlwaysBeRunOut() {
        var slowest = 0L
        for (level in listOf(1, 2, 4, 7, 10, 15, 21, 30, 60)) repeat(4) { k ->
            var s: NineState? = null; val t = measureTime { s = NineBall.ladder(level, 100 + k) }; slowest = maxOf(slowest, t.inWholeMilliseconds)
            assertEquals(NineBall.ladderBalls(level), s!!.left, "level $level")
            assertNotNull(NineBall.runOut(s!!), "level $level seed $k cannot be run out")
        }
        println("@ slowest ladder rung: $slowest ms")
        for (c in listOf(0, 5, 14)) assertNotNull(NineBall.runOut(NineBall.ladder(1, 9 + c, endless = true, cleared = c)))
    }

    @Test fun racksEndAndStrengthCounts() {
        fun racks(a: Float, b: Float, n: Int): Int {
            var won = 0
            for (i in 0 until n) {
                var s = NineBall.rack(1, 200 + i, 1, 1, i % 2); var shots = 0
                while (s.winner < 0 && shots++ < 200) {
                    if (s.pushed) s = if (NineBall.takesPush(s)) NineBall.accept(s) else NineBall.pass(s)
                    val idea = NineBall.think(s, if (s.turn == 0) a else b, Random(i * 1000 + shots)); if (s.inHand) s = NineBall.place(s, idea.x, idea.y); s = NineBall.play(s, idea.shot).state
                    for (q in 0..9) if (s.up(q)) assertTrue(s.xs[q] in -.01f..NineBall.W + .01f && s.ys[q] in -.01f..NineBall.L + .01f, "ball $q left the table")
                }
                assertTrue(s.winner >= 0, "rack $i never ended"); if (s.winner == 0) won++
            }
            return won
        }
        val strong = racks(.93f, .04f, 12); println("@ pro against rookie: $strong of 12"); assertTrue(strong >= 9)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: NineSave) = GameSaveJson.encodeToString(NineSave.serializer(), s)
        SportScreen("nine", g, false, level = 3).use { v -> v.wait(2500); v.shot("start"); v.tap(.22f, .955f); v.wait(900); v.shot("hint"); v.drag(.91f, .45f, .91f, .66f, 260) { v.shot("pull") }; v.wait(400); v.shot("roll"); v.wait(5000); v.shot("after") }
        val rack = NineBall.rack(1, 12, 1, 2, 0)
        SportScreen("nine", g, false, level = 3, save = json(NineSave(null, rack, null, 1))).use { v -> v.wait(300); v.shot("rack"); v.wait(900); v.shot("racked"); v.drag(.91f, .45f, .91f, .70f, 260); v.wait(1200); v.shot("break"); v.wait(7000); v.shot("broken"); v.wait(4000); v.shot("rival") }
        var mid = NineBall.rack(1, 30, 2, 1, 0); var n = 0
        while (n++ < 40 && (mid.left > 6 || mid.breaking)) { if (mid.pushed) mid = NineBall.accept(mid); val i = NineBall.think(mid, .6f); if (mid.inHand) mid = NineBall.place(mid, i.x, i.y); mid = NineBall.play(mid, i.shot).state; if (mid.winner >= 0) mid = NineBall.rack(1, 50 + n, 2, 1, 0) }
        val two = mid.copy(fouls = listOf(1, 0), won = 2, lost = 1)
        SportScreen("nine", g, true, level = 4, save = json(NineSave(null, null, two, 2))).use { v -> v.wait(800); v.shot("two") }
        SportScreen("nine", g, false, level = 4, save = json(NineSave(null, null, two.copy(pushed = true, turn = 1), 2))).use { v -> v.wait(800); v.shot("push") }
        SportScreen("nine", g, false, 1280, 800, 1f, level = 4, save = json(NineSave(null, mid.copy(mode = 1), null, 1))).use { it.wait(800); it.shot("desk") }
        SportScreen("nine", g, true, 2340, 1080, 2.75f, level = 4, save = json(NineSave(null, mid.copy(mode = 1), null, 1))).use { it.wait(800); it.shot("side") }
        SportScreen("nine", g, false, 720, 1280, 2.1f, level = 12).use { it.wait(2500); it.shot("small") }
        SportScreen("nine", g, true, endless = true).use { it.wait(2500); it.shot("endless") }
        for (i in 0..3) SportScreen("nine", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1800); v.shot("guide$i") }
    }

}
