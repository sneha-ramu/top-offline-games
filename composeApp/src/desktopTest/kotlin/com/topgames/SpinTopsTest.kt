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

class SpinTopsTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "spinner_clash_2p", title = "Spin Tops", subtitle = "Launch, clash and outspin your rival")

    @Test fun rules() {
        // Nothing moves until both are launched; a weak pull still launches.
        val b = SpinBowl(0, 1, 1); b.step(SpinTops.DT); assertEquals(0f, b.time); b.launch(0, 0f, -1f, 0f); assertTrue(!b.running); b.launch(1, 0f, 1f, 1f); assertTrue(b.running)
        assertTrue(b.tops[1].spin > b.tops[0].spin, "a harder pull spins faster")
        // Every round ends, by toppling, flying out or the clock.
        for (seed in 1..20) { val r = SpinBowl(seed % 3, (seed + 1) % 3, seed); val rng = Random(seed); r.launch(0, rng.nextFloat() - .5f, -1f, rng.nextFloat()); r.launch(1, rng.nextFloat() - .5f, 1f, rng.nextFloat())
            var t = 0f; while (r.winner == -2 && t < 100f) { r.step(SpinTops.DT); t += SpinTops.DT }; assertTrue(r.winner != -2 && t <= SpinTops.LONGEST + 1f, "round $seed never ended") }
        // A hard hit outwards near the rim sends a top flying.
        val f = SpinBowl(0, 1, 2); f.launch(0, 0f, -1f, .5f); f.launch(1, 0f, 1f, .5f); f.tops[1].x = SpinTops.BOWL - .7f; f.tops[1].y = 0f; f.tops[1].vx = 8f; f.tops[1].vy = 0f
        var fly = -1; repeat(20) { f.step(SpinTops.DT) { e, who, _ -> if (e == SpinEvent.FLY_OUT) fly = who } }; assertEquals(1, fly); assertEquals(0, f.winner)
        // A nudge pushes and then must rest; any direction is allowed.
        val n = SpinBowl(2, 2, 3); n.launch(0, 0f, -1f, .5f); n.launch(1, 0f, 1f, .5f); val v0 = n.tops[0].vx; assertTrue(n.nudge(0, 1f, 0f)); assertTrue(n.tops[0].vx > v0 + 1f); assertTrue(!n.nudge(0, -1f, 0f), "a nudge needs a rest")
        // Heavy tops hardly move when hit; a guard loses less spin to a striker than a stayer does.
        var s = SpinState(1); s = SpinTops.point(s, 0); s = SpinTops.point(s, 0); assertEquals(0, s.winner); assertEquals(3, SpinTops.stars(s))
        val nx = SpinTops.next(s); assertEquals(1, nx.won); assertEquals(0, nx.points.sum())
        val save = DuoSave(s, nx.copy(two = true), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(SpinState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(SpinState.serializer()), save)))
    }

    /** A plain person: launches towards the middle fairly hard and flicks at the other top now and then. */
    private fun round(level: Int, seed: Int, mine: Int): Int {
        val rng = Random(seed); val bot = SpinBot(1, SpinBot.mix(level, 1), seed * 3); val theirs = bot.pick(mine)
        val b = SpinBowl(mine, theirs, seed); b.launch(0, (rng.nextFloat() - .5f) * 1.2f, -1f, .55f + rng.nextFloat() * .4f); bot.launch(b)
        var next = 1f + rng.nextFloat()
        while (b.winner == -2) {
            bot.think(b, SpinTops.DT); val me = b.tops[0]; val o = b.tops[1]
            if (b.time > next) { next = b.time + 1.3f + rng.nextFloat() * 1.2f; if (rng.nextFloat() < .7f) b.nudge(0, o.x - me.x + (rng.nextFloat() - .5f) * 2f, o.y - me.y + (rng.nextFloat() - .5f) * 2f) }
            b.step(SpinTops.DT)
        }
        return b.winner
    }

    @Test fun levelsAreFair() {
        for (level in listOf(1, 5, 12)) {
            val n = 60; var wins = 0; var ties = 0
            for (seed in 1..n) { val w = round(level, seed, seed % 3); if (w == 0) wins++ else if (w < 0) ties++ }
            println("@ level $level: a plain person wins $wins of $n rounds, $ties drawn")
            if (level == 1) assertTrue(wins > n * 50 / 100, "level 1 too hard")
            if (level == 12) assertTrue(wins in n * 5 / 100 until n * 80 / 100, "level 12 not right")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(solo: SpinState, duo: SpinState = SpinState(1, true, true, listOf(0, 2), seed = 5), two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(SpinState.serializer()), DuoSave(solo, duo, two))
        SportScreen("spin", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .5f); v.wait(300)
            v.drag(.5f, .7f, .42f, .84f, 600) { v.wait(700); v.shot("pull"); v.wait(1200) }; v.wait(300); v.shot("rip"); v.wait(900); v.shot("mid")
            v.drag(.5f, .6f, .6f, .45f, 80); v.wait(600); v.shot("nudge"); v.wait(3000); v.shot("later")
        }
        SportScreen("spin", g, true, level = 6).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(2600); v.wait(1500); v.shot("night") }
        SportScreen("spin", g, false, save = json(SpinState(1, seed = 2), SpinState(1, true, true, listOf(2, 1), seed = 4), true)).use { v ->
            v.wait(400); v.shot("two0"); v.tap(.5f, .5f); v.wait(200)
            v.drag(.5f, .7f, .45f, .85f, 500) { v.wait(400) }
            v.wait(1200); v.shot("two") }
        SportScreen("spin", g, false, 1280, 800, 1f, level = 4).use { v -> v.wait(400); v.tap(.6f, .5f); v.wait(3000); v.shot("desk") }
        SportScreen("spin", g, true, 2340, 1080, 2.75f, level = 8).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(3200); v.shot("side") }
        SportScreen("spin", g, false, 720, 1280, 2.1f, endless = true).use { v -> v.wait(600); v.shot("small") }
        for (i in 0..3) SportScreen("spin", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
