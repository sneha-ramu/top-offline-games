package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BadmintonTest {
    @Test fun scoring() {
        var s = BadmintonState(1, short = true); repeat(11) { s = Badminton.point(s, 0) }; assertEquals(0, s.winner); assertEquals(0, s.server)
        assertEquals(-1, BadmintonState(1, mine = 21, theirs = 20).winner); assertEquals(0, BadmintonState(1, mine = 22, theirs = 20).winner); assertEquals(1, BadmintonState(1, mine = 29, theirs = 30).winner)
        val save = DuoSave(BadmintonState(3, short = true, mine = 4), BadmintonState(1, true, true, theirs = 7), true)
        val json = GameSaveJson.encodeToString(DuoSave.serializer(BadmintonState.serializer()), save); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(BadmintonState.serializer()), json))
    }

    /** The shuttle slows hard: a smash at 30 m/s is under 12 m/s a metre or so later; clears go deep, drops land short. */
    @Test fun shuttleFlies() {
        var x = 0f; var vx = 30f; var vy = 0f; var y = 2.5f; var t = 0f
        while (x < 4f) { val v = kotlin.math.hypot(vx, vy); vx -= Badminton.DRAG * v * vx * Badminton.DT; vy -= (Badminton.G + Badminton.DRAG * v * vy) * Badminton.DT; x += vx * Badminton.DT; y += vy * Badminton.DT; t += Badminton.DT }
        println("@ smash after 4 m: ${kotlin.math.hypot(vx, vy)} m/s, ${t}s"); assertTrue(kotlin.math.hypot(vx, vy) < 14f)
        for (shot in listOf(BadmintonShot.CLEAR, BadmintonShot.DROP, BadmintonShot.SMASH, BadmintonShot.LIFT)) {
            val lands = ArrayList<Float>(); var net = 0
            for (seed in 1..30) {
                val r = BadmintonRally(1, seed); r.serve(true); r.x = -4f; r.y = if (shot == BadmintonShot.SMASH) 2.9f else 2.3f; r.last = 1
                r.strike(0, shot, 1f); var k = 0; while (k++ < 2000 && r.winner < 0) r.step(Badminton.DT)
                if (r.why == BadmintonWhy.NET) net++ else lands += r.landX
            }
            println("@ $shot lands ${lands.minOrNull()}..${lands.maxOrNull()}, net $net")
            assertTrue(net <= 3, "$shot hits the net")
            when (shot) { BadmintonShot.CLEAR -> assertTrue(lands.average() > 4.5); BadmintonShot.DROP -> assertTrue(lands.average() < 2.6); else -> {} }
        }
    }

    @Test fun botsRally() {
        for ((a, b) in listOf(.3f to .3f, .9f to .1f)) {
            var wins = 0; var hits = 0; val n = 50
            for (seed in 1..n) {
                val p = BadmintonBot(0, a, seed); val q = BadmintonBot(1, b, seed + 9); val r = BadmintonRally(seed % 2, seed, floatArrayOf(p.speed, q.speed)); var k = 0
                while (k++ < 120 * 120 && r.winner < 0) { p.drive(r); q.drive(r); r.step(Badminton.DT) }
                if (r.winner == 0) wins++; hits += r.hits
            }
            println("@ bot $a vs $b: first wins $wins of $n, ${hits.toFloat() / n} hits a rally")
            assertTrue(hits > n * 3, "rallies are too short"); if (a > b) assertTrue(wins > n * .6f)
        }
    }

    /** A person who picks a shot with some sense most of the time, against each level, short games. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 4, 8, 14)) {
            var won = 0; val n = 14
            for (gn in 1..n) {
                var s = BadmintonState(level, short = true); val rr = Random(gn)
                while (s.winner < 0) {
                    val bot = BadmintonBot(1, Badminton.skill(level), gn * 7 + s.mine * 3 + s.theirs); val r = BadmintonRally(s.server, gn * 1000 + s.mine * 31 + s.theirs, floatArrayOf(3.6f, bot.speed)); var k = 0
                    var decided = false; var pending: BadmintonShot? = null; var askAt = 0f
                    while (k++ < 120 * 120 && r.winner < 0) {
                        val me = r.players[0]
                        if (!r.served && r.server == 0 && r.time > .8f) r.serve(rr.nextFloat() < .6f)
                        // A person: usually swipes as the ring closes, sometimes too early, sometimes not at all.
                        if (r.last == 1 && r.served && me.queued == null && r.meetIn < 1f && !decided) { decided = true; val roll = rr.nextFloat()
                            if (roll > .12f) { val shot = when { r.y > 3f && r.vy < 0f -> BadmintonShot.SMASH; abs(r.players[1].x) > 4f -> BadmintonShot.DROP; else -> BadmintonShot.CLEAR }; askAt = if (roll < .35f) r.time else r.time + (1f - .45f).coerceAtLeast(0f) * rr.nextFloat() + (r.meetIn - .5f).coerceAtLeast(0f); pending = shot } }
                        if (r.last == 0) decided = false
                        pending?.let { if (r.time >= askAt) { me.ask(it, r.time); pending = null } }
                        if (me.queued == BadmintonShot.SMASH && r.y in 3.0f..4.3f && r.vy < 0f && abs(r.x - me.x) < 1.2f) r.jump(0)
                        val q = r.reach(0); if (q != null && (me.queued != null || !r.goingOut) && (r.y < 2.75f + me.jump || r.vy > 0f && r.y < 1.2f)) { pending = null; r.strike(0, me.queued ?: BadmintonShot.LIFT, q * r.timing(0)) }
                        bot.drive(r); r.step(Badminton.DT)
                    }
                    s = Badminton.point(s, if (r.winner < 0) 1 else r.winner)
                }
                if (s.winner == 0) won++
            }
            println("@ level $level: a person wins $won of $n short games")
            if (level == 1) assertTrue(won >= 10, "level 1 too hard")
        }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("badminton_smash")!!
        fun json(s: BadmintonState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(BadmintonState.serializer()), DuoSave(if (two) BadmintonState(1, short = true) else s, if (two) s else BadmintonState(1, true, true), two))
        SportScreen("badminton", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .5f); v.wait(500); v.shot("serve")
            v.drag(.4f, .6f, .4f, .45f, 150); v.wait(700); v.shot("served"); v.wait(600); v.drag(.4f, .6f, .4f, .45f, 150); v.wait(500); v.shot("rally"); v.wait(1200); v.shot("later")
        }
        SportScreen("badminton", g, true, level = 7, save = json(BadmintonState(7, short = true, mine = 6, theirs = 5))).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2400); v.shot("night") }
        SportScreen("badminton", g, false, save = json(BadmintonState(1, true, true, mine = 8, theirs = 9, won = 1, server = 1), true)).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2000); v.shot("two") }
        SportScreen("badminton", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.tap(.4f, .5f); it.wait(2500); it.shot("desk") }
        SportScreen("badminton", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(400); it.tap(.4f, .5f); it.wait(2500); it.shot("side") }
        SportScreen("badminton", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("badminton", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1800); v.shot("guide$i") }
    }
}
