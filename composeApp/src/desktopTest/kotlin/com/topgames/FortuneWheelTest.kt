package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class FortuneWheelTest {
    private val w = FortuneWheel

    @Test fun rules() {
        assertEquals(24, w.Wedges.size); assertEquals(2, w.Wedges.count { it == w.BONUS }); assertEquals(12, w.Wedges.count { it == 0 })
        val rtp = w.returnToPlayer; println("# Fortune Wheel pays back ${rtp * 100} in 100"); assertTrue(rtp in .96..0.97, "$rtp")
        // A paid spin: the bet comes off, the wedge pays; the same seed lands the same.
        val s = w.spin(w.new(1, false, 7)); assertEquals(25, s.staked); assertEquals(s, w.spin(w.new(1, false, 7)))
        if (!w.waiting(s)) assertEquals(500 - 25 + 25 * w.Wedges[s.wedge] / 10, s.chips)
        // A bonus wedge waits for a chest; nothing else can happen until one is opened.
        val bonus = (1L..5000L).map { w.spin(w.new(1, false, it).copy(bet = 50)) }.first { w.waiting(it) }
        assertEquals(w.BONUS, w.Wedges[bonus.wedge]); assertEquals(w.Chests.sorted(), bonus.chests.sorted()); assertEquals(bonus, w.spin(bonus)); assertEquals(bonus, w.freeSpin(bonus, 9))
        val opened = w.pick(bonus, bonus.chests.indexOf(10)); assertEquals(500, opened.win); assertEquals(bonus.chips + 500, opened.chips); assertFalse(w.waiting(opened)); assertEquals(opened, w.pick(opened, 0))
        // The daily spin is free, once a day; a zero still pays a little.
        val f = w.freeSpin(w.new(1, false, 3), 100); assertTrue(f.free); assertEquals(0, f.staked); assertEquals(100, f.freeDay); assertEquals(f, w.freeSpin(f, 100)); if (!w.waiting(f)) assertTrue(w.freeReady(f, 101))
        if (!w.waiting(f)) { assertTrue(f.win >= w.FREE_LEAST); assertEquals(500 + f.win, f.chips) }
        val broke = w.spin(w.new(1, false, 2).copy(chips = 3, bet = 100)); assertEquals(1, broke.loans); assertEquals(100, broke.bet)
        assertEquals(s, GameSaveJson.decodeFromString(FortuneWheelState.serializer(), GameSaveJson.encodeToString(FortuneWheelState.serializer(), s)))
        // A long run returns what the wheel promises.
        var t = w.new(1, true, 13).copy(bet = 10); var put = 0L; var back = 0L
        repeat(300_000) { t = w.spin(t.copy(chips = 1_000_000)); if (w.waiting(t)) t = w.pick(t, it % 3); put += 10; back += t.win }
        println("# 300000 spins returned ${back * 100.0 / put} in 100"); assertTrue(back * 1.0 / put in .94..0.99)
    }

    @Test fun goals() {
        for (lv in listOf(1, 10, 40, 80)) {
            val r = (1..40).map { seed -> var s = w.new(lv, false, seed * 41L); var n = 0
                while (!w.reached(s) && n < 30000) { s = if (w.waiting(s)) w.pick(s, n % 3) else w.spin(s.copy(bet = w.Bets.lastOrNull { it <= maxOf(10, s.chips / 10) } ?: 10)); n++ }
                assertTrue(w.reached(s), "level $lv seed $seed"); n to s.loans }
            println("level $lv goal ${w.goal(lv)}: median ${r.map { it.first }.sorted()[20]} spins, loans ${r.sumOf { it.second } / 40f}")
        }
    }

    private val game = GameCatalog500.byId("mega_fortune_wheel")!!
    private fun json(s: FortuneWheelState) = GameSaveJson.encodeToString(FortuneWheelState.serializer(), s)
    private fun before(bet: Int = 25, ok: (FortuneWheelState) -> Boolean): FortuneWheelState { for (seed in 1L..100000L) { val s0 = w.new(1, false, seed).copy(bet = bet, freeDay = currentEpochDay()); if (ok(w.spin(s0))) return s0 }; error("none") }

    @Test fun pictures() {
        val spin = .78f to .867f
        GameScreen("wheel", game, false).use { it.wait(1200); it.shot("start") }
        GameScreen("wheel", game, false, save = json(before { w.Wedges[it.wedge] == 30 })).use { it.tap(spin.first, spin.second); it.wait(700); it.shot("spinning"); it.wait(4200); it.shot("win") }
        GameScreen("wheel", game, true, save = json(before(50) { w.waiting(it) })).use { it.tap(spin.first, spin.second); it.wait(5000); it.shot("bonus"); it.tap(.5f, .455f); it.wait(1600); it.shot("chest") }
        GameScreen("wheel", game, true, 2340, 1080, 2.75f).use { it.wait(900); it.shot("side") }
        GameScreen("wheel", game, false, 1280, 800, 1f, endless = true).use { it.wait(900); it.shot("desk") }
        GameScreen("wheel", game, false, 720, 1280, 2.1f, save = json(before { w.Wedges[it.wedge] == 0 })).use { it.wait(900); it.shot("small") }
        GameScreen("wheel", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
