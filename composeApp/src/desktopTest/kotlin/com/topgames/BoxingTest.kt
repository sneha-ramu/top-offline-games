package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoxingTest {
    private val game get() = GameCatalog500.byId("sumo_ring_clash_2p")!!.copy(id = "boxing_knockout", title = "Boxing", subtitle = "Jab, hook and slip to a knock-out")

    private fun run(g: BoxingFight, seconds: Float, each: (Float) -> Unit = {}): List<Pair<BoxingEvent, Int>> {
        val seen = ArrayList<Pair<BoxingEvent, Int>>(); var t = 0f
        while (t < seconds) { each(t); g.step(Boxing.DT) { e, who, _ -> seen += e to who }; t += Boxing.DT }
        return seen
    }

    /** A jab lands on a boxer who stands there; the same jab into a block does little; a slip makes it miss. */
    @Test fun punchesAndDefence() {
        fun one(defend: (BoxingFighter) -> Unit, punch: BoxingPunch = BoxingPunch.JAB): Float {
            val g = BoxingFight(1); run(g, .6f); g.f[0].want = punch; run(g, .6f) { defend(g.f[1]) }; return 100f - g.f[1].health
        }
        val open = one({}); val blocked = one({ it.guard = true }); val slipped = one({ if (it.act == BoxingAct.GUARD) it.slip = true })
        val upper = one({}, BoxingPunch.UPPER); val upperBlocked = one({ it.guard = true }, BoxingPunch.UPPER)
        println("@ jab $open, blocked $blocked, slipped $slipped, upper $upper, upper into a block $upperBlocked")
        assertTrue(open > 4f, "a jab does nothing"); assertTrue(blocked < open * .5f, "a block does not help"); assertEquals(0f, slipped, "a slip does not make a jab miss")
        assertTrue(upperBlocked > upper * .5f, "an uppercut should split the guard")
        // A counter: a jab into an uppercut's wind-up lands first and stops it.
        val g = BoxingFight(1); run(g, .6f); g.f[1].want = BoxingPunch.UPPER; run(g, .1f); g.f[0].want = BoxingPunch.JAB
        val seen = run(g, .8f); assertTrue(seen.any { it.first == BoxingEvent.COUNTER && it.second == 0 }, "no counter in $seen"); assertEquals(100f, g.f[0].health, "the stopped uppercut still landed")
    }

    @Test fun knockDownsAndRounds() {
        // At no health the boxer goes down; tapping gets him up; the third time is a knock-out decided at once.
        val g = BoxingFight(1); run(g, .5f); g.f[1].health = 3f; g.f[0].want = BoxingPunch.HOOK
        var seen = run(g, 1f); assertTrue(seen.any { it.first == BoxingEvent.DOWN }, "no knock-down"); assertEquals(1, g.counting)
        run(g, 2f) { g.tapRise(1); g.tapRise(1) }; assertTrue(g.f[1].standing, "tapping did not get him up"); run(g, 1f); assertEquals(-1, g.counting)
        g.f[1].downs = 2; g.f[1].health = 2f; run(g, .3f); g.f[0].want = BoxingPunch.JAB; run(g, .8f)
        assertEquals(0, g.result, "a third knock-down should end it"); assertEquals("KO", g.how)
        seen = run(g, 10f); assertTrue(seen.any { it.first == BoxingEvent.KO }, "the count did not reach ten"); assertEquals(BoxingAct.OUT, g.f[1].act)
        // Rounds end with the bell and are scored; after three the judges decide.
        val r = BoxingFight(1); r.clock = .05f; run(r, .2f); assertTrue(r.between); assertEquals(1, r.cardA.size); r.nextRound(); assertEquals(2, r.round)
        r.clock = .05f; run(r, .2f); r.nextRound(); r.f[0].dealt = 30f; r.clock = .05f; run(r, .2f)
        assertEquals(0, r.result, "the busier boxer should win the last round on points"); assertEquals("Points", r.how)
        assertEquals(10 to 9, Boxing.card(20f, 5f, 0, 0)); assertEquals(9 to 9, Boxing.card(20f, 5f, 1, 0))
        // Saved and loaded in the middle of a round.
        val s = BoxingFight(3).also { run(it, 1f); it.f[0].health = 61f; it.clock = 33f }.save(BoxingState(3, seed = 5))
        val back = BoxingFight.from(GameSaveJson.decodeFromString(DuoSave.serializer(BoxingState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(BoxingState.serializer()), DuoSave(s))).solo!!, floatArrayOf(1f, 1f), booleanArrayOf(false, true))
        assertEquals(61f, back.f[0].health); assertTrue(abs(back.clock - 33f) < .01f)
    }

    /** A plain person against the computer: punches when close, sometimes slips a punch it sees. Early levels are won, later ones still can be. */
    @Test fun botsBox() {
        fun fight(level: Int, seed: Int): Int {
            val g = BoxingFight(level, floatArrayOf(1f, Boxing.power(level)), seed); g.bots[1] = true; val bot = BoxingBot(1, Boxing.mix(level, 1), seed); val r = kotlin.random.Random(seed * 7)
            var t = 0f; var next = .5f; var seenAt = -1f
            while (!g.over && t < 400f) {
                val me = g.f[0]; val them = g.f[1]
                if (g.between) { g.nextRound() }
                if (g.counting == 0) { if (r.nextFloat() < .5f) g.tapRise(0) }
                else if (g.counting < 0) {
                    if (them.winding) { if (seenAt < 0f) seenAt = t } else seenAt = -1f
                    if (seenAt >= 0f && t - seenAt > .3f && them.punch != BoxingPunch.JAB && r.nextFloat() < .05f) { me.slip = true; seenAt = 99f }
                    if (t > next && abs(them.x - me.x) < 1.1f) { me.want = listOf(BoxingPunch.JAB, BoxingPunch.JAB, BoxingPunch.HOOK, BoxingPunch.UPPER)[r.nextInt(4)]; next = t + .35f + r.nextFloat() * .9f }
                }
                bot.drive(g, Boxing.DT); g.step(Boxing.DT); t += Boxing.DT
            }
            return g.result
        }
        for (level in listOf(1, 3, 8, 16)) {
            val n = 24; val r = (1..n).map { fight(level, it) }; val wins = r.count { it == 0 }
            println("@ level $level: a plain person wins $wins of $n, loses ${r.count { it == 1 }}, draws ${r.count { it == 2 }}, unfinished ${r.count { it < 0 }}")
            assertEquals(0, r.count { it < 0 }, "a fight never ended")
            if (level == 1) assertTrue(wins >= 18, "level 1 too hard: $wins of $n")
            if (level == 16) assertTrue(wins >= 1, "level 16 cannot be won")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: BoxingState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(BoxingState.serializer()), DuoSave(if (two) BoxingState(1) else s, if (two) s else BoxingState(1, true, true), two))
        SportScreen("boxing", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .55f); v.wait(1400); v.shot("bell"); v.wait(600)
            repeat(3) { v.tap(.5f, .55f); v.wait(260) }; v.shot("jab"); v.drag(.4f, .55f, .7f, .55f, 120); v.wait(150); v.shot("hook")
            v.drag(.5f, .6f, .5f, .45f, 100); v.wait(200); v.shot("upper"); v.wait(2500); v.shot("later")
        }
        SportScreen("boxing", g, false, level = 5, save = json(BoxingState(5, b = BoxingCorner(health = 4f), seed = 3))).use { v -> v.wait(400); v.tap(.5f, .55f); v.wait(1500); repeat(4) { v.tap(.5f, .55f); v.wait(200) }; v.wait(300); v.shot("down"); v.wait(1800); v.shot("count") }
        SportScreen("boxing", g, true, level = 9, save = json(BoxingState(9, round = 2, clock = 41f, a = BoxingCorner(health = 70f, stamina = 60f), b = BoxingCorner(health = 45f, downs = 1), cardA = listOf(10), cardB = listOf(9)))).use { v -> v.wait(400); v.tap(.5f, .55f); v.wait(1500); v.press(.5f, .55f); v.wait(400); v.shot("night"); v.release(.5f, .55f) }
        SportScreen("boxing", g, false, save = json(BoxingState(1, true, true, won = 1), true)).use { v -> v.wait(400); v.tap(.5f, .55f); v.wait(1500); v.tap(.2f, .6f); v.tap(.8f, .6f); v.wait(100); v.shot("two") }
        SportScreen("boxing", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.tap(.6f, .6f); it.wait(1800); it.shot("desk") }
        SportScreen("boxing", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(400); it.tap(.6f, .6f); it.wait(1800); it.shot("side") }
        SportScreen("boxing", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("boxing", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
