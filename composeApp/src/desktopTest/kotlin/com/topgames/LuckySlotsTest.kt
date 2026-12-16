package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class LuckySlotsTest {
    private val l = LuckySlots

    @Test fun rules() {
        val S = l.STAR; val V = l.SEVEN; val C = l.CHERRY; val B = l.BAR; val T = l.BAR3; val L = l.BELL
        assertEquals(0, l.row(V, V, V)); assertEquals(1, l.row(S, S, S)); assertEquals(2, l.row(T, T, T)); assertEquals(3, l.row(C, C, C)); assertEquals(4, l.row(B, B, B)); assertEquals(5, l.row(L, L, L))
        assertEquals(6, l.row(B, T, B)); assertEquals(6, l.row(T, T, B)); assertEquals(7, l.row(C, 0, C)); assertEquals(8, l.row(0, 0, C)); assertEquals(-1, l.row(V, V, S)); assertEquals(-1, l.row(0, 0, 0))
        for (s in l.Strips) { assertEquals(28, s.size); assertEquals(listOf(12, 3, 4, 4, 2, 2, 1), (0..6).map { k -> s.count { it == k } }) }
        val rtp = l.returnToPlayer; println("# Lucky 777 pays back ${rtp * 100} in 100"); assertTrue(rtp in .955..0.965, "$rtp")
        // Spinning: the bet comes off, the win goes on, the same seed gives the same reels.
        val s = l.spin(l.new(1, false, 4).copy(bet = 25)); assertEquals(500 - 25 + s.win, s.chips); assertEquals(l.pays(s.stops).second * 25, s.win); assertEquals(s, l.spin(l.new(1, false, 4).copy(bet = 25)))
        val broke = l.spin(l.new(1, false, 3).copy(chips = 2, bet = 100)); assertEquals(1, broke.loans); assertEquals(100, broke.bet); assertEquals(502 - 100 + broke.win, broke.chips)
        assertEquals(5, l.lower(l.new(1, false, 1).copy(bet = 10)).bet); assertEquals(25, l.raise(l.new(1, false, 1).copy(bet = 10)).bet); assertEquals(10, l.raise(l.new(1, false, 1).copy(bet = 10, chips = 20)).bet); assertEquals(500, l.most(l.new(1, false, 1)).bet)
        assertEquals(s, GameSaveJson.decodeFromString(LuckySlotsState.serializer(), GameSaveJson.encodeToString(LuckySlotsState.serializer(), s)))
        // A long run returns what the strips promise.
        var t = l.new(1, true, 9).copy(bet = 10); var put = 0L; var back = 0L
        repeat(300_000) { t = l.spin(t.copy(chips = 1_000_000)); put += 10; back += t.win }
        println("# 300000 spins returned ${back * 100.0 / put} in 100"); assertTrue(back * 1.0 / put in .93..0.99)
    }

    /** A player betting a little each time reaches every goal; the loans keep the game going. */
    @Test fun goals() {
        for (lv in listOf(1, 5, 10, 30, 80)) {
            val r = (1..40).map { seed -> var s = l.new(lv, false, seed * 31L); var n = 0; while (!l.reached(s) && n < 30000) { s = l.spin(s.copy(bet = ChanceBank.fit(maxOf(5, s.chips / 20 / 5 * 5), s.chips))); n++ }; assertTrue(l.reached(s), "level $lv seed $seed"); n to s.loans }
            println("level $lv goal ${l.goal(lv)}: median ${r.map { it.first }.sorted()[20]} spins, loans ${r.sumOf { it.second } / 40f}")
        }
    }

    private val game = GameCatalog500.byId("royal_777_slots")!!
    private fun json(s: LuckySlotsState) = GameSaveJson.encodeToString(LuckySlotsState.serializer(), s)
    /** A state one spin before the wanted row: spinning it gives that row. */
    private fun before(row: Int, level: Int = 1): LuckySlotsState { for (seed in 1L..400000L) { val s0 = l.new(level, false, seed).copy(bet = 25); if (l.spin(s0).row == row) return s0 }; error("none") }

    @Test fun pictures() {
        GameScreen("lucky", game, false).use { it.wait(1200); it.shot("start") }
        GameScreen("lucky", game, false, save = json(before(3))).use { it.tap(.78f, .867f); it.wait(500); it.shot("spinning"); it.wait(2200); it.shot("win"); it.wait(900); it.shot("win2") }
        GameScreen("lucky", game, true, save = json(before(0))).use { it.tap(.78f, .867f); it.wait(2600); it.shot("jackpot"); it.wait(1200); it.shot("jackpot2") }
        GameScreen("lucky", game, false, save = json(before(8))).use { it.tap(.78f, .867f); it.wait(2800); it.shot("cherry") }
        GameScreen("lucky", game, false, 1280, 800, 1f, endless = true, save = json(before(6).copy(endless = true))).use { it.wait(900); it.shot("desk"); it.tap(.5f, .9f); it.wait(2600); it.shot("desk2") }
        GameScreen("lucky", game, true, 2340, 1080, 2.75f, save = json(before(5))).use { it.wait(900); it.shot("side") }
        GameScreen("lucky", game, false, 720, 1280, 2.1f, save = json(before(4))).use { it.wait(900); it.shot("small") }
        GameScreen("lucky", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2000); g.shot("guide$i") } }
    }
}
