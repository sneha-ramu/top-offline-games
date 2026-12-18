package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TennisTest {
    private val game get() = GameCatalog500.byId("table_tennis_rally")!!.copy(id = "court_tennis_match", title = "Court Tennis", subtitle = "Swipe to swing on grass, clay and hard courts")

    @Test fun scoring() {
        var s = Tennis.new(1, 5)
        repeat(3) { s = Tennis.point(s, 0) }; assertEquals("40–Love", Tennis.call(s, listOf("You", "Computer")))
        repeat(3) { s = Tennis.point(s, 1) }; assertEquals("Deuce", Tennis.call(s, listOf("You", "Computer")))
        s = Tennis.point(s, 1); assertEquals("Advantage Computer", Tennis.call(s, listOf("You", "Computer")))
        s = Tennis.point(s, 0); assertEquals("Deuce", Tennis.call(s, listOf("You", "Computer")))
        s = Tennis.point(s, 0); s = Tennis.point(s, 0); assertEquals(listOf(1, 0), s.games); assertEquals(1, s.server)
        // To 3-3, then a tie-break to 7, two clear.
        s = s.copy(games = listOf(2, 3)); repeat(4) { s = Tennis.point(s, 0) }; assertEquals(listOf(3, 3), s.games); assertTrue(s.tiebreak)
        val first = s.serving; s = Tennis.point(s, 1); assertEquals(1 - first, s.serving); s = Tennis.point(s, 1); assertEquals(1 - first, s.serving); s = Tennis.point(s, 0); assertEquals(first, s.serving)
        repeat(4) { s = Tennis.point(s, 1) }; assertEquals(-1, s.setWinner); assertEquals(listOf(1, 6), s.points)
        s = Tennis.point(s, 1)
        assertEquals(1, s.setWinner); assertEquals(listOf(3, 4), s.games)
        assertEquals(0, Tennis.new(1, 1).copy(games = listOf(3, 1)).setWinner); assertEquals(-1, Tennis.new(1, 1).copy(games = listOf(3, 2)).setWinner); assertEquals(0, Tennis.new(1, 1).copy(games = listOf(4, 2)).setWinner)
        val n = Tennis.nextSet(s, 9); assertEquals(listOf(0, 1), n.sets); assertEquals(listOf(0, 0), n.games)
        val json = GameSaveJson.encodeToString(TennisState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(TennisState.serializer(), json))
    }

    /** Well-timed serves land in the box nearly always; badly timed ones often miss. */
    @Test fun serves() {
        for (err in listOf(0f, .3f)) {
            var inn = 0; val n = 60
            for (seed in 1..n) {
                val r = TennisRally(seed % 2, seed % 3 == 0, false, TennisSurface.HARD, seed); r.toss(); while (r.tossTiming() < err) r.step(Tennis.DT)
                r.serve((seed % 5 - 2) * .25f, .6f, r.tossTiming()); var k = 0; while (k++ < 600 && r.bounces == 0 && !r.over) r.step(Tennis.DT)
                if (!r.over) inn++
            }
            println("@ serve timing off by $err: $inn of $n in"); if (err == 0f) assertTrue(inn >= n * .85f) else assertTrue(inn < n * .8f)
        }
    }

    /** Strokes go where they are aimed: a clean drive lands deep in the far court, a drop lands short. */
    @Test fun strokes() {
        for (shot in listOf(TennisShot.DRIVE, TennisShot.DROP)) {
            val zs = ArrayList<Float>(); var out = 0
            for (seed in 1..40) {
                val r = TennisRally(1, true, false, TennisSurface.CLAY, seed); r.toss(); while (r.tossTiming() < 0f) r.step(Tennis.DT); r.serve(0f, .5f, 0f)
                r.x = 0f; r.y = 1f; r.z = -11f; r.bounces = 1; r.strike(0, shot, (seed % 3 - 1) * .5f, .7f, 1f)
                var k = 0; while (k++ < 900 && r.bounces == 0 && !r.over) r.step(Tennis.DT); if (r.over) out++ else zs += r.landZ
            }
            println("@ $shot lands z ${zs.minOrNull()}..${zs.maxOrNull()}, lost $out")
            assertTrue(out <= 4, "$shot misses too often")
            if (shot == TennisShot.DRIVE) assertTrue(zs.average() > 7.0) else assertTrue(zs.average() < 4.5)
        }
    }

    private fun gauss(r: Random) = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) * 1.15f

    /** Plays one set: a person (who swipes near the ring with some error) against the computer at [level]. Returns the final state and the longest point in seconds. */
    private fun playSet(level: Int, seed: Int, err: Float = .11f): Pair<TennisState, Float> {
        var s = Tennis.new(level, seed); val rr = Random(seed); var longest = 0f
        while (s.setWinner < 0) {
            val k = Tennis.skill(level); val bot = TennisBot(1, k, rr.nextInt()); val r = TennisRally(s.serving, s.deuce, s.second, Tennis.surface(s), rr.nextInt(), floatArrayOf(6f, bot.speed))
            var steps = 0; var asked = -1; var serveAt = 0f
            while (steps++ < 120 * 240 && !r.over) {
                if (!r.served && r.server == 0) { if (!r.tossed && r.time > .7f) { r.toss(); serveAt = gauss(rr) * err * .7f }; if (r.tossed && r.tossTiming() >= serveAt) r.serve(gauss(rr) * .5f, .55f + gauss(rr) * .2f, r.tossTiming()) }
                if (r.served && r.last == 1 && asked != r.hits && r.meetIn < 1.5f) { asked = r.hits; val at = r.meetAt - TennisReferee.BEST + gauss(rr) * err
                    r.players[0].askAt = -9f; pending = Triple(at, (rr.nextFloat() - .5f) * 1.6f, .3f + rr.nextFloat() * .5f) }
                pending?.let { (at, a, d) -> if (r.time >= at) { r.players[0].ask(at, a, d, TennisShot.DRIVE); pending = null } }
                bot.drive(r); TennisReferee.swing(r, 0); TennisReferee.swing(r, 1); r.step(Tennis.DT)
            }
            pending = null
            assertTrue(r.over, "a point never ended at level $level")
            longest = maxOf(longest, r.time)
            s = if (r.fault) s.copy(second = true) else Tennis.point(s, r.winner)
        }
        return s to longest
    }
    private var pending: Triple<Float, Float, Float>? = null

    @Test fun levelsAreFair() {
        for (level in listOf(1, 3, 6, 12)) {
            var won = 0; val n = 10; var longest = 0f; var games = 0
            for (g in 1..n) { val (s, l) = playSet(level, g * 31 + level); if (s.setWinner == 0) won++; longest = maxOf(longest, l); games += s.games[0] + s.games[1] }
            println("@ level $level: a person wins $won of $n sets, ${games / n} games a set, longest point ${longest}s")
            if (level == 1) assertTrue(won >= 7, "level 1 too hard")
            if (level == 12) assertTrue(won >= 1, "level 12 cannot be won")
        }
    }

    @Test fun botsRally() {
        var hits = 0; var points = 0; var strongWins = 0; val whys = HashMap<TennisWhy, Int>()
        for (seed in 1..60) {
            val a = TennisBot(0, .75f, seed); val b = TennisBot(1, .4f, seed + 3); val r = TennisRally(seed % 2, seed % 2 == 0, false, TennisSurface.entries[seed % 3], seed, floatArrayOf(a.speed, b.speed))
            var k = 0; while (k++ < 120 * 60 && !r.over) { a.drive(r); b.drive(r)
                TennisReferee.swing(r, 0); TennisReferee.swing(r, 1); r.step(Tennis.DT) }
            if (r.fault) continue; points++; hits += r.hits; if (r.winner == 0) strongWins++; whys[r.why] = (whys[r.why] ?: 0) + 1
        }
        println("@ bots: ${hits.toFloat() / points} hits a point, strong wins $strongWins of $points, points end by $whys")
        assertTrue(hits > points * 2.6f, "rallies too short"); assertTrue(strongWins > points / 2)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: TennisState) = GameSaveJson.encodeToString(TennisState.serializer(), s)
        SportScreen("tennis", g, false, level = 1).use { v ->
            v.wait(900); v.shot("start"); v.tap(.5f, .8f); v.wait(380); v.shot("toss"); v.drag(.5f, .8f, .55f, .62f, 120); v.wait(500); v.shot("served")
            v.wait(700); v.drag(.5f, .8f, .4f, .62f, 120); v.wait(300); v.shot("rally"); v.wait(1500); v.shot("later"); v.wait(2500); v.shot("after")
        }
        SportScreen("tennis", g, true, level = 2, save = json(Tennis.new(2, 4).copy(games = listOf(1, 2), points = listOf(2, 1), server = 1))).use { v -> v.wait(2600); v.shot("night"); v.wait(1200); v.shot("night2") }
        SportScreen("tennis", g, false, level = 3, save = json(Tennis.new(3, 4).copy(games = listOf(2, 2), points = listOf(3, 3)))).use { v -> v.wait(2400); v.shot("grass") }
        SportScreen("tennis", g, false, level = 1).use { v -> v.store.setFriends(g.id, true); v.wait(2600); v.shot("two") }
        SportScreen("tennis", g, false, 1280, 800, 1f, level = 4).use { it.wait(2600); it.shot("desk") }
        SportScreen("tennis", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(2600); it.shot("side") }
        SportScreen("tennis", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(1800); it.shot("small") }
        for (i in 0..3) SportScreen("tennis", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2100); v.shot("guide$i") }
    }
}
