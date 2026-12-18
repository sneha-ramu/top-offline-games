package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.games.DuoSave
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class SnowballFightTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "snowball_fight_2p", title = "Snowball Fight", subtitle = "Topple their snowmen")
    private val h = 1f / 120

    /** A person on the left: aims at a standing snowman, off by [error], and waits [pause] between throws. */
    private class Player(val error: Float, val pause: Float, seed: Int) { val rng = Random(seed); var wait = .5f
        fun think(r: SnowRun, dt: Float) { wait -= dt; if (wait > 0f || !r.ready(0)) return; wait = pause * (.7f + rng.nextFloat() * .6f)
            val t = (3 until 6).filter { r.state.hp[it] > 0 }.minOrNull() ?: return; val a = 50f + rng.nextFloat() * 15f
            val p = SnowBot.aim(r.state, 0, SnowRules.spotX(t), 1f, a) ?: return
            r.throwBall(0, a + (rng.nextFloat() - .5f) * error * 40f, (p + (rng.nextFloat() - .5f) * 2f * error).coerceIn(.15f, 1f)) } }

    private fun match(level: Int, me: Player, endless: Boolean = false, won: Int = 0, seed: Int = 1, secs: Float = 400f): SnowRun {
        val s = SnowRules.start(level, endless, false, seed).copy(won = won); val r = SnowRun(s)
        val bot = SnowBot(SnowRules.botError(level, endless, won), SnowRules.botPause(level, endless, won), seed); var t = 0f
        while (r.state.winner < 0 && t < secs) { me.think(r, h); bot.think(r, h)?.let { (a, p) -> r.throwBall(1, a, p) }; r.step(h); t += h; r.events.clear() }
        return r
    }

    @Test fun aGoodPlayerBeatsEveryLevel() {
        val out = ArrayList<String>()
        for (level in (1..15) + listOf(25, 40)) { var wins = 0; for (k in 0 until 5) { val r = match(level, Player(.05f, 1.1f, k * 7 + level), seed = k + 1); if (r.state.winner == 0) wins++; assertTrue(r.state.winner >= 0, "level $level never ended") }
            out += "$level:$wins/5"; assertTrue(wins >= 3, "level $level: a good player won only $wins of 5") }
        println(out.joinToString(" "))
    }

    @Test fun aBeginnerCanWinTheFirstLevels() {
        for (level in 1..3) { var wins = 0; for (k in 0 until 6) if (match(level, Player(.12f, 1.8f, k * 13), seed = k + 1).state.winner == 0) wins++
            println("beginner level $level: $wins/6"); assertTrue(wins >= 3) }
    }

    @Test fun theComputerWinsIfYouDoNothing() {
        val r = match(1, Player(0f, 9999f, 1)); assertEquals(1, r.state.winner); println("idle loses after ${r.state.time.toInt()} s")
    }

    @Test fun snowmenTakeThreeHitsAndWallsGrowBack() {
        val r = SnowRun(SnowRules.start(5, false, false, 3).copy(wind = 0f))
        val (hx, hy) = SnowRules.hand(0); assertTrue(hx < SnowRules.wallX(0).start)
        r.balls += SnowBall(0, SnowRules.spotX(5), 2.6f, 0f, -2f); repeat(60) { r.step(h) }; assertEquals(2, r.state.hp[5])
        r.balls += SnowBall(0, SnowRules.spotX(5), 2.2f, 0f, -2f); repeat(60) { r.step(h) }; assertEquals(1, r.state.hp[5])
        r.balls += SnowBall(0, SnowRules.spotX(5), 1.6f, 0f, -2f); repeat(60) { r.step(h) }; assertEquals(0, r.state.hp[5])
        val w = r.state.wall[1]; val wx = SnowRules.wallX(1); r.balls += SnowBall(0, wx.start - .5f, .5f, 8f, 0f); repeat(30) { r.step(h) }; assertEquals(w - 1, r.state.wall[1])
        repeat((SnowRules.REGROW * 120).toInt() + 10) { r.step(h) }; assertEquals(w, r.state.wall[1]); assertTrue(hy > 1f)
    }

    @Test fun throwsNeedAReloadAndNeverHitPeople() {
        val r = SnowRun(SnowRules.start(1, false, true, 3)); assertTrue(r.throwBall(0, 50f, .8f)); assertFalse(r.throwBall(0, 50f, .8f))
        repeat((SnowRules.RELOAD * 120).toInt() + 2) { r.step(h) }; assertTrue(r.ready(0))
        // A flat throw straight at the other child's spot flies past them and into the wall or snow.
        val r2 = SnowRun(SnowRules.start(1, false, true, 3)); r2.throwBall(1, 6f, .5f); var t = 0f; while (r2.balls.isNotEmpty() && t < 5f) { r2.step(h); t += h }
        assertTrue(r2.state.hp.all { it == SnowRules.HP })
    }

    @Test fun endlessGetsHarder() {
        var wonRounds = 0; var s = SnowRules.start(1, true, false, 5)
        for (round in 0 until 8) { val r = match(1, Player(.05f, 1.1f, round), endless = true, won = s.won, seed = s.seed); if (r.state.winner != 0) break; wonRounds++; s = SnowRules.next(r.state, round + 99) }
        println("endless: a good player won $wonRounds rounds"); assertTrue(wonRounds >= 3)
        assertTrue(SnowRules.botError(1, true, 10) < SnowRules.botError(1, true, 0)); assertTrue(SnowRules.maxWall(1, true, 6) > SnowRules.maxWall(1, true, 0))
    }

    @Test fun saveCarriesOn() {
        val r = match(4, Player(.05f, 1.1f, 2), secs = 5f); val s = r.toState(); assertTrue(s.isUsable)
        val d = DuoSave(s, SnowRules.start(1, false, true, 9), false)
        val json = GameSaveJson.encodeToString(DuoSave.serializer(SnowState.serializer()), d); assertEquals(d, GameSaveJson.decodeFromString(DuoSave.serializer(SnowState.serializer()), json))
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(solo: SnowState?, duo: SnowState?, two: Boolean) = GameSaveJson.encodeToString(DuoSave.serializer(SnowState.serializer()), DuoSave(solo, duo, two))
        val mid = SnowRules.start(6, false, false, 4).copy(hp = listOf(3, 2, 3, 1, 3, 0), wall = listOf(3, 2))
        GameScreen("snow", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.4f, .55f, .25f, .7f, 400) { s.shot("aim") }; s.wait(300); s.shot("thrown"); s.wait(2500); s.shot("later") }
        GameScreen("snow", g, false, level = 6, save = json(mid, null, false)).use { s -> s.drag(.4f, .55f, .2f, .72f, 300); s.wait(600); s.shot("mid") }
        GameScreen("snow", g, true, level = 6, save = json(mid, null, false)).use { s -> s.drag(.4f, .55f, .2f, .72f, 300); s.wait(600); s.shot("mid") }
        GameScreen("snow", g, false, save = json(null, SnowRules.start(1, false, true, 4).copy(wins = listOf(2, 1), round = 3, hp = listOf(3, 1, 2, 3, 3, 2)), true)).use { s -> s.drag(.3f, .55f, .15f, .7f, 300); s.wait(400); s.shot("two") }
        GameScreen("snow", g, true, save = json(null, SnowRules.start(1, false, true, 4).copy(wins = listOf(2, 1), round = 3), true)).use { s -> s.tap(.7f, .5f); s.wait(400); s.shot("two") }
        GameScreen("snow", g, false, endless = true, save = json(SnowRules.start(1, true, false, 4, won = 4, round = 4), null, false)).use { s -> s.tap(.5f, .5f); s.wait(500); s.shot("endless") }
        GameScreen("snow", g, false, level = 2, save = json(SnowRules.start(2, false, false, 4).copy(hp = listOf(3, 3, 3, 0, 0, 1)), null, false)).use { s ->
            s.tap(.5f, .5f); s.wait(100); repeat(6) { s.drag(.4f, .55f, .26f, .68f, 200); s.wait(900) }; s.shot("win"); s.wait(2600); s.shot("result") }
        GameScreen("snow", g, false, 1280, 800, 1f, level = 5, save = json(mid, null, false)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("desk") }
        GameScreen("snow", g, true, 2340, 1080, 2.75f, level = 5, save = json(mid, null, false)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("side") }
        GameScreen("snow", g, false, 720, 1280, 2.1f, level = 2).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("small") }
        GameScreen("snow", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
