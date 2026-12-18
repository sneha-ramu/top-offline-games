package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GolfTest {
    private val game get() = GameCatalog500.byId("table_tennis_rally")!!.copy(id = "fairway_golf_18", title = "Fairway Golf", subtitle = "Pick a club, pull to swing, sink the putt")

    /** Every hole is playable: a clean tee, a green round the cup, and no water on either. */
    @Test fun holesAreSound() {
        for (seed in 1..300) {
            val h = Golf.make(seed * 97 + 3, seed, 3 + seed % 20)
            assertEquals(GolfLie.TEE, h.lie(0f, 0f), "tee of $seed")
            assertEquals(GolfLie.GREEN, h.lie(h.cup.first, h.cup.second), "cup of $seed")
            assertEquals(GolfLie.GREEN, h.lie(h.green.first, h.green.second), "green of $seed")
            assertTrue(h.cupDistance in 120f..560f, "length of $seed: ${h.cupDistance}")
            // Somewhere on the way there is fairway to land on.
            if (h.par > 3) assertTrue((1..40).any { val (x, z) = h.spineAt(h.length * it / 40f); h.lie(x, z) == GolfLie.FAIRWAY }, "fairway of $seed")
        }
        val s = Golf.new(4, 9); val json = GameSaveJson.encodeToString(FairwayState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(FairwayState.serializer(), json))
    }

    @Test fun clubsFlyTheirLength() {
        val h = run { FairwayHole(5, 1, 4, listOf(0f to 0f, 0f to 600f), 0f, 40f, 0f to 600f, 15f to 15f, 0f to 600f, 0f to 0f, emptyList(), emptyList(), emptyList(), 0f to 0f) }
        for (club in 0 until Golf.PUTTER) {
            val carries = (1..20).map { val s = Golf.new(1, 1).copy(club = club, aim = 0f); val (_, sh) = Golf.shoot(s, h, 1f, 0f, Random(it)); sh.carry }
            val total = (1..20).map { val s = Golf.new(1, 1).copy(club = club, aim = 0f); val (n, _) = Golf.shoot(s, h, 1f, 0f, Random(it)); n.ball(0).second }
            println("@ ${Golf.Clubs[club].name}: carry ${carries.average().toInt()} m, ends at ${total.average().toInt()} m")
            assertTrue(abs(carries.average() - Golf.Clubs[club].carry) < Golf.Clubs[club].carry * .06f)
            assertTrue(total.average() > carries.average())
        }
        // Wind across pushes the ball sideways; a pull to the side bends it.
        val windy = FairwayHole(1, 1, 4, listOf(0f to 0f, 0f to 600f), 0f, 40f, 0f to 600f, 15f to 15f, 0f to 600f, 0f to 0f, emptyList(), emptyList(), emptyList(), 6f to 0f)
        val (w, _) = Golf.shoot(Golf.new(1, 1).copy(club = 3, aim = 0f), windy, 1f, 0f, Random(3)); println("@ 6 m/s cross wind moves a 7 iron ${w.ball(0).first} m"); assertTrue(w.ball(0).first > 4f)
        val (b, _) = Golf.shoot(Golf.new(1, 1).copy(club = 3, aim = 0f), h, 1f, -1f, Random(3)); assertTrue(b.ball(0).first < -8f)
    }

    /** A careful player: the club the caddie hands over, aimed at the flag or down the middle, power for the distance. */
    private fun play(start: FairwayState, h: FairwayHole, rng: Random, err: Float): FairwayState {
        var s = start; var n = 0
        while (!s.done && n++ < 40) {
            val who = s.turn; val (bx, bz) = s.ball(who); val dist = hypot(h.cup.first - bx, h.cup.second - bz)
            val power = if (s.club == Golf.PUTTER) ((dist + .6f) / 24f) * (1f + (rng.nextFloat() - .5f) * err) else (dist / Golf.carryOf(s.club, s.lie(who), 1f)).coerceAtMost(1f) * (1f + (rng.nextFloat() - .5f) * err * .5f)
            val aim = if (s.club == Golf.PUTTER) atan2(h.cup.first - bx, h.cup.second - bz) else s.aim
            s = Golf.shoot(s.copy(aim = aim + (rng.nextFloat() - .5f) * err * .08f), h, power, 0f, rng).first
        }
        return s
    }

    @Test fun levelsAreFair() {
        var allPars = 0; var allHoles = 0
        for (level in listOf(1, 2, 3, 5, 8, 12, 20, 30)) {
            val s0 = Golf.new(level, 1); val h = Golf.hole(s0); var pass = 0; var sum = 0; val n = 30
            for (g in 1..n) { val s = play(s0, h, Random(g * 7 + level), .25f); if (s.holed[0] && s.strokes[0] <= Golf.target(level, h.par)) pass++; sum += s.strokes[0]; if (s.strokes[0] <= h.par) allPars++; allHoles++ }
            println("@ level $level (par ${h.par}, ${h.cupDistance.toInt()} m, wind ${hypot(h.wind.first, h.wind.second)}, water ${h.water.size}): a careful player passes $pass of $n, ${sum.toFloat() / n} strokes")
            if (level <= 3) assertTrue(pass >= n * .7f, "level $level too hard")
            assertTrue(pass >= n * .2f, "level $level hardly passable")
        }
        println("@ pars or better $allPars of $allHoles")
    }

    @Test fun twoPlayersTakeTurns() {
        var s = Golf.new(1, 5, two = true); val h = Golf.hole(s); val rng = Random(2)
        assertEquals(0, s.turn); s = Golf.shoot(s, h, .9f, 0f, rng).first; assertEquals(1, s.turn, "the ball still on the tee plays next")
        s = play(s, h, rng, .2f); assertTrue(s.done)
        val n = Golf.nextHole(s, 77); assertEquals(2, n.hole); assertEquals(listOf(0, 0), n.strokes); assertEquals(1, n.wins.sum() + n.ties)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: FairwayState) = GameSaveJson.encodeToString(FairwayState.serializer(), s)
        SportScreen("golf", g, false, level = 1).use { v ->
            v.wait(1200); v.shot("start"); v.tap(.42f, .30f); v.wait(400); v.shot("aimed")
            v.drag(.86f, .80f, .84f, .93f, 500) { v.shot("pull") }; v.wait(1500); v.shot("flight"); v.wait(4500); v.shot("landed")
        }
        // On the green, close to the hole.
        val h = Golf.hole(Golf.new(3, 1)); val near = Golf.new(3, 1).let { it.copy(balls = listOf(h.cup.first - 3f, h.cup.second - 4f, 0f, 0f), lies = listOf(GolfLie.GREEN.ordinal, 0), strokes = listOf(2, 0)) }.let { Golf.aimDefault(it, h) }
        SportScreen("golf", g, false, level = 3, save = json(near)).use { v -> v.wait(1600); v.shot("green") }
        SportScreen("golf", g, true, level = 2).use { v -> v.wait(1600); v.shot("night") }
        SportScreen("golf", g, false, level = 1).use { v -> v.store.setFriends(g.id, true); v.wait(1600); v.shot("two") }
        SportScreen("golf", g, false, 1280, 800, 1f, level = 4).use { it.wait(1600); it.shot("desk") }
        SportScreen("golf", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(1600); it.shot("side") }
        SportScreen("golf", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(1600); it.shot("small") }
        for (i in 0..3) SportScreen("golf", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2100); v.shot("guide$i") }
    }
}
