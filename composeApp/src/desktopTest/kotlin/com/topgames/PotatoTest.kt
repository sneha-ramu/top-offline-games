package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PotatoTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "hot_potato_4p", title = "Hot Potato", subtitle = "Pass the fizzing bomb before it pops")

    @Test fun rules() {
        assertEquals(1, Potato.target(2, 0, true)); assertEquals(0, Potato.target(2, 1, false))
        assertEquals(1, Potato.target(4, 0, true)); assertEquals(3, Potato.target(4, 0, false)); assertEquals(0, Potato.target(3, 2, true))
        for (n in 0 until 200) { val r = Potato.round(PotatoState(1, seed = n, round = n % 5)); assertTrue(r.fuse in Potato.SHORT..Potato.LONG && r.starter in 0..3) }
        var s = PotatoState(1, seats = 3)
        s = Potato.boom(s, 0); assertEquals(listOf(0, 1, 1, 0), s.points)
        for (on in listOf(0, 1, 2, 0)) s = Potato.boom(s, on)
        assertEquals(listOf(2, 4, 4, 0), s.points); assertEquals(5, s.round)
        assertEquals(-1, s.winner, "a tie for the lead plays on"); s = Potato.boom(s, 2); assertEquals(1, s.winner)
        val save = DuoSave(s, Potato.next(s).copy(two = true), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(PotatoState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(PotatoState.serializer()), save)))
    }

    /** A plain person throws on within about 0.6 s against three computer pals; every match ends. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 5, 12)) {
            var wins = 0; val n = 300; var rounds = 0
            for (seed in 1..n) {
                var s = PotatoState(level, seats = 4, seed = seed); val rng = Random(seed)
                while (s.winner < 0 && s.round < 40) {
                    val r = Potato.round(s); var t = 0f; var holder = r.starter
                    while (true) { val hold = if (holder == 0) .35f + rng.nextFloat() * .5f else Potato.botHold(level, 1, rng); if (t + hold >= r.fuse) break; t += hold + Potato.FLIGHT; holder = Potato.target(4, holder, rng.nextBoolean()); if (t >= r.fuse) break }
                    s = Potato.boom(s, holder)
                }
                rounds += s.round; assertTrue(s.winner >= 0); if (s.winner == 0) wins++
            }
            println("@ level $level: a plain person wins $wins of $n matches of four, ${rounds / n.toFloat()} rounds a match")
            if (level == 1) assertTrue(wins > n * 35 / 100, "level 1 too hard"); if (level == 12) assertTrue(wins < n * 45 / 100, "late levels too easy")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("potato", g, false, level = 1).use { v ->
            v.wait(600); v.shot("start"); v.tap(.5f, .5f); v.wait(700); v.shot("lit"); v.tap(.3f, .86f); v.wait(200); v.shot("flying"); v.wait(2500); v.shot("mid")
            v.wait(9000); v.shot("later"); v.wait(6000); v.shot("later2")
        }
        SportScreen("potato", g, true, level = 3).use { v -> v.tap(.5f, .5f); v.wait(1200); v.shot("night") }
        SportScreen("potato", g, false, save = GameSaveJson.encodeToString(DuoSave.serializer(PotatoState.serializer()), DuoSave(PotatoState(1), PotatoState(1, true, true, seats = 3, points = listOf(1, 2, 0, 0), round = 2), true))).use { v -> v.tap(.5f, .5f); v.wait(1000); v.shot("three") }
        SportScreen("potato", g, false, save = GameSaveJson.encodeToString(DuoSave.serializer(PotatoState.serializer()), DuoSave(PotatoState(1), PotatoState(1, true, true, seats = 2), true))).use { v -> v.tap(.5f, .5f); v.wait(1000); v.shot("two") }
        SportScreen("potato", g, false, 1280, 800, 1f, level = 4).use { it.wait(800); it.shot("desk") }
        SportScreen("potato", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(800); it.shot("side") }
        SportScreen("potato", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (n in 0..3) SportScreen("potato", g, n == 1, guide = true).use { v -> repeat(n) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$n") }
    }
}
