package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class LuckySlotsTest {
    private val l = LuckySlots

    @Test fun rules() {
        val S = l.STAR; val V = l.SEVEN; val C = l.CHERRY; val B = l.BAR; val T = l.BAR3; val L = l.BELL; val M = l.LEMON; val P = l.PLUM
        assertEquals(0, l.row(V, V, V)); assertEquals(1, l.row(S, S, S)); assertEquals(2, l.row(T, T, T)); assertEquals(3, l.row(C, C, C)); assertEquals(4, l.row(B, B, B)); assertEquals(5, l.row(L, L, L))
        assertEquals(6, l.row(P, P, P)); assertEquals(7, l.row(M, M, M)); assertEquals(8, l.row(C, M, C)); assertEquals(9, l.row(M, P, C)); assertEquals(-1, l.row(V, V, S)); assertEquals(-1, l.row(B, T, B)); assertEquals(-1, l.row(M, M, P))
        // Ten rows, so the table fills its grid evenly.
        assertEquals(10, l.Table.size); assertTrue(l.Table.zipWithNext().all { (a, b) -> a.pays >= b.pays })
        // Every place on every strip is a real symbol: no blanks, so all three rows of every reel always show one. No symbol follows itself.
        for (s in l.Strips) {
            assertEquals(28, s.size); assertTrue(s.all { it in 0 until l.SYMBOLS }); assertTrue(s.indices.all { s[it] != s[(it + 1) % s.size] })
            assertTrue(s.indices.none { s[it] in listOf(V, S, T) && s[(it + 1) % s.size] in listOf(V, S, T) })
        }
        assertEquals(listOf(listOf(8, 2, 3, 3, 3, 2, 1, 6), listOf(8, 3, 4, 3, 2, 1, 1, 6), listOf(8, 3, 3, 3, 3, 1, 1, 6)), l.Strips.map { s -> (0 until l.SYMBOLS).map { k -> s.count { it == k } } })
        val rtp = l.returnToPlayer; println("# Lucky 777 pays back ${rtp * 100} in 100, a win on ${l.hitRate * 100} in 100 spins"); assertTrue(rtp in .955..0.961, "$rtp")
        // Spinning: the bet comes off, the win goes on, the same seed gives the same reels.
        val s = l.spin(l.new(1, false, 4).copy(bet = 25)); assertEquals(500 - 25 + s.win, s.chips); assertEquals(l.pays(s.stops).second * 25, s.win); assertEquals(s, l.spin(l.new(1, false, 4).copy(bet = 25)))
        assertEquals(l.REELS, s.reels); assertEquals(l.line(s.stops), (0..2).map { l.at(s.stops, it, 0) })
        val broke = l.spin(l.new(1, false, 3).copy(chips = 2, bet = 100)); assertEquals(1, broke.loans); assertEquals(100, broke.bet); assertEquals(502 - 100 + broke.win, broke.chips)
        assertEquals(5, l.lower(l.new(1, false, 1).copy(bet = 10)).bet); assertEquals(25, l.raise(l.new(1, false, 1).copy(bet = 10)).bet); assertEquals(10, l.raise(l.new(1, false, 1).copy(bet = 10, chips = 20)).bet); assertEquals(500, l.most(l.new(1, false, 1)).bet)
        assertEquals(s, GameSaveJson.decodeFromString(LuckySlotsState.serializer(), GameSaveJson.encodeToString(LuckySlotsState.serializer(), s)))
        // A save from the old strips (no "reels" in it) keeps its chips and starts the window fresh.
        val old = GameSaveJson.decodeFromString(LuckySlotsState.serializer(), """{"level":3,"seed":5,"spins":40,"chips":812,"bet":25,"stops":[26,10,10],"win":50,"row":4}""")
        val now = l.current(old); assertEquals(812, now.chips); assertEquals(40, now.spins); assertEquals(0, now.win); assertEquals(-1, now.row); assertEquals(l.REELS, now.reels)
        // The last reel turns longer only when the first two show the same top symbol.
        assertTrue(l.tease(listOf(l.Strips[0].indexOf(V), l.Strips[1].indexOf(V), 0))); assertFalse(l.tease(listOf(l.Strips[0].indexOf(M), l.Strips[1].indexOf(M), 0)))
        // A long run returns what the strips promise.
        var t = l.new(1, true, 9).copy(bet = 10); var put = 0L; var back = 0L; var hits = 0
        repeat(2_000_000) { t = l.spin(t.copy(chips = 1_000_000)); put += 10; back += t.win; if (t.win > 0) hits++ }
        println("# 2000000 spins returned ${back * 100.0 / put} in 100, won on ${hits * 100.0 / 2_000_000} in 100"); assertTrue(back * 1.0 / put in .94..0.975)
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
    private fun before(row: Int, level: Int = 1, tease: Boolean = false): LuckySlotsState { for (seed in 1L..900000L) { val s0 = l.new(level, false, seed).copy(bet = 25); val s1 = l.spin(s0); if (s1.row == row && (!tease || l.tease(s1.stops))) return s0 }; error("none") }

    @Test fun pictures() {
        val spin = .78f to .867f
        for (dark in listOf(false, true)) GameScreen("lucky", game, dark).use { it.wait(1200); it.shot("start") }
        GameScreen("lucky", game, false, save = json(before(9))).use { it.tap(spin.first, spin.second); it.wait(300); it.shot("spinning"); it.wait(2300); it.shot("win"); it.wait(900); it.shot("win2") }
        GameScreen("lucky", game, true, save = json(before(0))).use { it.tap(spin.first, spin.second); it.wait(2700); it.shot("jackpot"); it.wait(700); it.shot("jackpot2"); it.wait(2400); it.shot("jackpot3") }
        GameScreen("lucky", game, false, save = json(before(4, tease = false))).use { it.tap(spin.first, spin.second); it.wait(2600); it.shot("bars") }
        GameScreen("lucky", game, false, save = json(before(-1, tease = true))).use { it.tap(spin.first, spin.second); it.wait(2000); it.shot("tease"); it.wait(1800); it.shot("tease2") }
        GameScreen("lucky", game, true, save = json(before(8))).use { it.tap(spin.first, spin.second); it.wait(2600); it.shot("cherry") }
        GameScreen("lucky", game, false).use { it.tap(.62f, .95f); it.wait(700); it.shot("pays") }
        for (dark in listOf(false, true)) {
            GameScreen("lucky", game, dark, 1280, 800, 1f, endless = true, save = json(before(6).copy(endless = true))).use { it.wait(900); it.shot("desk"); it.tap(.15f, .62f); it.wait(2600); it.shot("desk2") }
            GameScreen("lucky", game, dark, 2340, 1080, 2.75f, save = json(before(5))).use { it.wait(900); it.shot("side") }
            GameScreen("lucky", game, dark, 720, 1280, 2.1f, save = json(before(4))).use { it.wait(900); it.shot("small"); it.tap(.78f, .80f); it.wait(2600); it.shot("small2") }
            GameScreen("lucky", game, dark, 1600, 2560, 2f, save = json(before(3))).use { it.wait(900); it.shot("tablet") }
        }
        GameScreen("lucky", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2000); g.shot("guide$i") } }
    }
}
