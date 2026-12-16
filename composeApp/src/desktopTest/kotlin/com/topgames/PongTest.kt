package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PongTest {
    @Test fun scoringAndServe() {
        var s = PongState(1); assertEquals(0, s.server); s = Pong.point(s, 0); assertEquals(0, s.server); s = Pong.point(s, 1); assertEquals(1, s.server)
        s = PongState(1, mine = 10, theirs = 10); assertEquals(0, s.server); assertEquals(1, s.copy(mine = 11).server); assertEquals(-1, s.copy(mine = 11).winner); assertEquals(0, s.copy(mine = 12).winner)
        assertEquals(1, PongState(1, mine = 3, theirs = 11).winner)
        val e = Pong.next(PongState(1, endless = true, mine = 11, theirs = 4)); assertEquals(1, e.won); assertEquals(0, e.mine); assertEquals(1, e.server)
        val save = DuoSave(e, PongState(1, true, true, mine = 2), true); val json = GameSaveJson.encodeToString(DuoSave.serializer(PongState.serializer()), save)
        assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(PongState.serializer()), json))
    }

    /** A clean central stroke lands on the other half; a wild swing goes long; a serve bounces once each side. */
    @Test fun shotsLand() {
        for (power in listOf(0f, 3f, 6f, 9f)) {
            var good = 0
            for (seed in 1..40) {
                val r = PongRally(1, seed); r.serving = false; r.tossed = true; r.last = 1; r.bounces = intArrayOf(1, 0); r.x = 0f; r.y = 1.5f; r.z = .25f
                r.strike(0, (seed % 5 - 2) * .4f, -power, 1f); var t = 0f; while (t < 3f && r.winner < 0 && r.bounces[1] == 0) { r.step(Pong.DT); t += Pong.DT }
                if (r.winner < 0 && r.bounces[1] == 1) good++
            }
            println("@ swing $power m/s: $good of 40 land"); assertTrue(good >= 34, "clean strokes at $power m/s miss")
        }
        var long = 0; for (seed in 1..40) { val r = PongRally(1, seed); r.serving = false; r.tossed = true; r.last = 1; r.bounces = intArrayOf(1, 0); r.y = 1.5f; r.z = .25f; r.strike(0, 0f, -16f, .4f); var t = 0f; while (t < 3f && r.winner < 0) { r.step(Pong.DT); t += Pong.DT }; if (r.winner == 1) long++ }
        println("@ wild swings lost: $long of 40"); assertTrue(long >= 15, "a wild swing is safe")
        var served = 0; for (seed in 1..30) { val r = PongRally(0, seed); r.serve(.5f, (seed % 3 - 1) * .5f); var t = 0f; while (t < 3f && r.winner < 0 && r.bounces[1] == 0) { r.step(Pong.DT); t += Pong.DT }; if (r.winner < 0 && r.bounces[0] == 1 && r.bounces[1] == 1) served++ }
        println("@ serves in: $served of 30"); assertTrue(served >= 27)
    }

    /** Computer against computer: rallies happen, and a strong one beats a weak one. */
    @Test fun botsRally() {
        for ((a, b) in listOf(.2f to .2f, .9f to .1f)) {
            var wins = 0; var hits = 0; val n = 60
            for (seed in 1..n) {
                val r = PongRally(seed % 2, seed); val p = PongBot(0, a, seed); val q = PongBot(1, b, seed + 50); var t = 0f
                while (t < 30f && r.winner < 0) { p.drive(r, Pong.DT); q.drive(r, Pong.DT); r.step(Pong.DT); t += Pong.DT }
                if (r.winner == 0) wins++; hits += r.hits
            }
            println("@ bot $a vs $b: first wins $wins of $n, ${hits.toFloat() / n} hits a point")
            assertTrue(hits >= n * 2, "no rallies"); if (a > b) assertTrue(wins > n * .6f)
        }
    }

    /** A person who gets the paddle near the ball most of the time and swings with some pace, against each level. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 4, 8, 14)) {
            var won = 0; val n = 12
            for (g in 1..n) {
                var s = PongState(level, seed = g); val rr = Random(g)
                while (s.winner < 0) {
                    val r = PongRally(s.server, g * 100 + s.points); val bot = PongBot(1, Pong.skill(level), g + s.points); var t = 0f; var slip = rr.nextFloat() < .22f
                    while (t < 30f && r.winner < 0) {
                        val me = r.paddles[0]
                        if (r.serving && !r.tossed && r.server == 0 && t > .6f) r.serve(.3f + .5f * rr.nextFloat(), rr.nextFloat() - .5f)
                        if (r.last == 1 && r.bounces[0] >= 1 && !slip) { me.x += (r.x - me.x) * .25f; me.y += (r.y - me.y) * .25f }
                        if (r.last == 0) slip = rr.nextFloat() < .18f
                        r.reach(0)?.let { q -> r.strike(0, (rr.nextFloat() - .5f) * 3f, -(2f + rr.nextFloat() * 6f), q) }
                        bot.drive(r, Pong.DT); r.step(Pong.DT); t += Pong.DT
                    }
                    s = Pong.point(s, if (r.winner < 0) 1 else r.winner)
                }
                if (s.winner == 0) won++
            }
            println("@ level $level: a person wins $won of $n games")
            if (level == 1) assertTrue(won >= 9, "level 1 too hard")
        }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("table_tennis_rally")!!
        fun json(s: PongState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(PongState.serializer()), DuoSave(if (two) PongState(1) else s, if (two) s else PongState(1, true, true), two))
        SportScreen("pong", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .7f); v.wait(600); v.shot("serve")
            v.drag(.5f, .75f, .5f, .62f, 160); v.wait(500); v.shot("served"); v.wait(700); v.shot("rally"); v.wait(2500); v.shot("later")
        }
        SportScreen("pong", g, true, level = 7, save = json(PongState(7, mine = 6, theirs = 5))).use { v -> v.wait(400); v.tap(.5f, .7f); v.wait(2600); v.shot("night") }
        SportScreen("pong", g, false, save = json(PongState(1, true, true, mine = 3, theirs = 4, won = 1), true)).use { v -> v.wait(400); v.tap(.5f, .7f); v.wait(1500); v.shot("two") }
        SportScreen("pong", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.tap(.3f, .5f); it.wait(2500); it.shot("desk") }
        SportScreen("pong", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(400); it.tap(.3f, .5f); it.wait(2500); it.shot("side") }
        SportScreen("pong", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("pong", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1600); v.shot("guide$i") }
    }
}
