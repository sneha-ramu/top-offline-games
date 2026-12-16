package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class RocketCashTest {
    private val r = RocketCash

    @Test fun rules() {
        assertEquals(100, r.crashFor(1.0)); assertEquals(194, r.crashFor(.5)); assertEquals(r.MOST, r.crashFor(1e-9)); assertEquals(100, r.at(0f)); assertTrue(r.at(5f) in 199..200)
        assertEquals("2.05×", r.label(205))
        // Launch takes the bet; cashing out pays bet × multiplier once; past the crash it cannot.
        val s = r.launch(r.new(1, false, 3)); assertTrue(s.flying); assertEquals(475, s.chips); assertEquals(s, r.launch(s))
        val c = r.cashOut(s, minOf(150, s.crash)); assertEquals(25 * minOf(150, s.crash) / 100, c.win); assertEquals(475 + c.win, c.chips); assertEquals(c, r.cashOut(c, 120))
        assertEquals(s, r.cashOut(s, s.crash + 1))
        val e = r.away(c); assertFalse(e.flying); assertEquals(listOf(s.crash), e.history); assertEquals(c.chips, e.chips)
        val lost = r.away(s); assertEquals(475, lost.chips); assertEquals(0, lost.win)
        // An auto target cashes out on the way up; if the rocket never gets there, nothing is paid.
        val high = (1L..5000L).map { r.launch(r.new(1, false, it).copy(target = 200)) }.first { it.crash >= 300 }
        val auto = r.climb(high, 210); assertEquals(200, auto.cashed); assertEquals(50, auto.win)
        val low = (1L..5000L).map { r.launch(r.new(1, false, it).copy(target = 200)) }.first { it.crash < 200 }
        assertEquals(0, r.away(r.climb(low, 500)).cashed)
        val broke = r.launch(r.new(1, false, 2).copy(chips = 3, bet = 100)); assertEquals(1, broke.loans); assertEquals(100, broke.bet)
        assertEquals(s, GameSaveJson.decodeFromString(RocketCashState.serializer(), GameSaveJson.encodeToString(RocketCashState.serializer(), s)))
        // Whatever the target, a long run returns about 97 in 100.
        for (target in listOf(110, 150, 200, 500, 1000)) {
            var t = r.new(1, true, 31).copy(bet = 10, target = target); var back = 0L; val n = 300_000
            repeat(n) { t = r.away(r.launch(t.copy(chips = 1_000_000))); back += t.win }
            println("# target ${r.label(target)}: 300000 flights returned ${back * 100.0 / (10L * n)} in 100"); assertTrue(back * 1.0 / (10L * n) in (if (target >= 500) .9..1.04 else .95..0.99))
        }
    }

    @Test fun goals() {
        for (lv in listOf(1, 10, 40, 80)) {
            val res = (1..40).map { seed -> var s = r.new(lv, false, seed * 47L).copy(target = 500); var n = 0
                while (!r.reached(s) && n < 30000) { s = r.away(r.launch(s.copy(bet = r.Bets.lastOrNull { it <= maxOf(5, s.chips / 10) } ?: 5))); n++ }
                assertTrue(r.reached(s), "level $lv seed $seed"); n to s.loans }
            println("level $lv goal ${r.goal(lv)}: median ${res.map { it.first }.sorted()[20]} flights, loans ${res.sumOf { it.second } / 40f}")
        }
    }

    private val game = GameCatalog500.byId("lucky_crash_rocket")!!
    private fun json(s: RocketCashState) = GameSaveJson.encodeToString(RocketCashState.serializer(), s)
    private fun seedFor(ok: (Int) -> Boolean): RocketCashState { var h = r.new(1, true, 9); repeat(6) { h = r.away(r.launch(h)) }; for (seed in 1L..20000L) { val s = h.copy(seed = seed, rounds = 0); if (ok(r.launch(s).crash)) return s }; error("none") }

    @Test fun pictures() {
        val go = .78f to .867f
        GameScreen("rocket", game, false).use { it.wait(1200); it.shot("start") }
        GameScreen("rocket", game, false, endless = true, save = json(seedFor { it in 300..330 })).use { g -> g.tap(go.first, go.second); g.wait(4200); g.shot("flying"); g.tap(go.first, go.second); g.wait(700); g.shot("cashed"); g.wait(4800); g.shot("away") }
        GameScreen("rocket", game, true, endless = true, save = json(seedFor { it in 150..170 }.copy(target = 200))).use { g -> g.tap(go.first, go.second); g.wait(4200); g.shot("lost") }
        GameScreen("rocket", game, true, endless = true, save = json(seedFor { it > 800 }.copy(target = 300))).use { g -> g.tap(go.first, go.second); g.wait(9000); g.shot("auto") }
        GameScreen("rocket", game, false, 1280, 800, 1f, endless = true, save = json(seedFor { it > 500 })).use { g -> g.wait(900); g.shot("desk") }
        GameScreen("rocket", game, true, 2340, 1080, 2.75f).use { it.wait(900); it.shot("side") }
        GameScreen("rocket", game, false, 720, 1280, 2.1f, endless = true, save = json(seedFor { it > 500 })).use { it.wait(900); it.shot("small") }
        GameScreen("rocket", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2400); g.shot("guide$i") } }
    }
}
