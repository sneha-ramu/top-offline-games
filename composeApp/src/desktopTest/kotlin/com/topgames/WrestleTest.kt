package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WrestleTest {
    private val game get() = GameCatalog500.byId("table_tennis_rally")!!.copy(id = "arm_wrestle_2p", title = "Arm Wrestle", subtitle = "Tap, time and pin")

    /** A person tapping at [rate] a second, hitting the ring [onBeat] of the time, against a computer of [skill]. */
    private fun bout(rate: Float, onBeat: Float, skill: Float, seed: Int): Pair<Int, Float> {
        val b = WrestleBout(1f, seed); val bot = WrestleBot(1, skill, seed); val rng = Random(seed); var next = 1.1f
        while (b.winner < 0 && b.t < 60f) {
            if (b.t >= next) {
                b.tap(0)
                val toClose = (1f - b.beat[0]) * Wrestle.BEAT
                next = if (rng.nextFloat() < onBeat && toClose > 1f / rate * .6f && toClose < 1f / rate * 1.6f) b.t + toClose else b.t + 1f / rate * (.8f + .4f * rng.nextFloat())
            }
            bot.drive(b); b.step(1f / 120f)
        }
        return b.winner to b.t
    }

    @Test fun boutWorks() {
        // Nobody tapping: nothing moves. Taps before the start do nothing.
        val b = WrestleBout(1f); repeat(240) { b.step(1f / 120f) }; assertEquals(0f, b.angle); val early = WrestleBout(2f); assertEquals(0, early.tap(0))
        // A power tap pushes harder than a plain one; tapping tires the arm and a rest brings it back.
        val p = WrestleBout(0f); p.step(.001f); while (p.beat[0] < .95f) p.step(.01f); assertEquals(2, p.tap(0)); val q = WrestleBout(0f); q.step(.3f); assertEquals(1, q.tap(0)); assertTrue(p.push[0] > q.push[0] * 1.5f)
        val tire = WrestleBout(0f); repeat(60) { tire.tap(0); tire.tap(1); tire.step(.07f) }; assertTrue(tire.stamina[0] < .5f); val low = tire.stamina[0]; tire.step(2f); assertTrue(tire.stamina[0] > low + .3f)
        // One side only: a pin.
        val one = WrestleBout(0f); var n = 0; while (one.winner < 0 && n++ < 3000) { if (n % 15 == 0) one.tap(0); one.step(1f / 120f) }; assertEquals(0, one.winner)
        var s = Wrestle.new(1, 3); s = Wrestle.round(s, 0); s = Wrestle.round(s, 0); assertEquals(0, s.winner); s = Wrestle.next(s, 4); assertEquals(1, s.streak); assertEquals(listOf(0, 0), s.rounds)
        val json = GameSaveJson.encodeToString(WrestleState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(WrestleState.serializer(), json))
    }

    @Test fun levelsAreFair() {
        for (level in listOf(1, 3, 6, 10, 20)) {
            val k = Wrestle.skill(level); var kid = 0; var good = 0; var time = 0f; val n = 20
            for (g in 1..n) { val (w, t) = bout(5f, .1f, k, g * 7 + level); if (w == 0) kid++; time += t; if (bout(8f, .5f, k, g * 11 + level).first == 0) good++ }
            println("@ level $level (computer ${WrestleBot(1, k, 1).rate} taps/s): a child at 5 taps/s wins $kid of $n, a quick timer $good of $n, ${time / n} s a round")
            if (level == 1) assertTrue(kid >= 15, "level 1 too hard")
            assertTrue(good >= 4, "level $level cannot be won")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("wrestle", g, false, level = 1).use { v ->
            v.wait(1200); v.shot("start"); v.wait(2200); repeat(20) { v.tap(.5f, .8f) }; v.shot("push"); repeat(60) { v.tap(.5f, .8f) }; v.wait(300); v.shot("pin"); v.wait(2500); v.shot("after")
        }
        SportScreen("wrestle", g, true, level = 6).use { v -> v.wait(4200); repeat(10) { v.tap(.5f, .8f) }; v.shot("night") }
        SportScreen("wrestle", g, false, level = 1).use { v -> v.store.setFriends(g.id, true); v.wait(3800); repeat(6) { v.tap(.5f, .85f); v.tap(.5f, .15f) }; v.shot("two") }
        SportScreen("wrestle", g, false, 1280, 800, 1f, level = 4).use { it.wait(4000); it.shot("desk") }
        SportScreen("wrestle", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(4000); it.shot("side") }
        SportScreen("wrestle", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(4000); it.shot("small") }
        for (i in 0..3) SportScreen("wrestle", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2100); v.shot("guide$i") }
    }
}
