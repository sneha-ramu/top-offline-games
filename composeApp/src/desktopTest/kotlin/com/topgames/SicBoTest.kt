package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SicBoTest {
    private val k = SicBo

    @Test fun rules() {
        assertEquals(1, k.win(k.SMALL, listOf(1, 2, 3))); assertEquals(0, k.win(k.SMALL, listOf(2, 2, 2)), "a triple loses small"); assertEquals(0, k.win(k.BIG, listOf(5, 5, 5)))
        assertEquals(1, k.win(k.BIG, listOf(4, 4, 3))); assertEquals(0, k.win(k.BIG, listOf(4, 3, 3))); assertEquals(1, k.win(k.ODD, listOf(1, 1, 3))); assertEquals(1, k.win(k.EVEN, listOf(1, 1, 4)))
        assertEquals(30, k.win(k.ANY_TRIPLE, listOf(3, 3, 3))); assertEquals(180, k.win(k.TRIPLE + 2, listOf(3, 3, 3))); assertEquals(0, k.win(k.TRIPLE + 1, listOf(3, 3, 3)))
        assertEquals(10, k.win(k.DOUBLE + 4, listOf(5, 5, 2))); assertEquals(10, k.win(k.DOUBLE + 4, listOf(5, 5, 5)))
        assertEquals(60, k.win(k.TOTAL, listOf(1, 1, 2))); assertEquals(6, k.win(k.TOTAL + 6, listOf(3, 3, 4))); assertEquals(60, k.win(k.TOTAL + 13, listOf(6, 6, 5)))
        assertEquals(5, k.win(k.PAIR + k.Pairs.indexOf(2 to 5), listOf(5, 2, 2))); assertEquals(0, k.win(k.PAIR, listOf(1, 3, 3)))
        assertEquals(3, k.win(k.SINGLE + 5, listOf(6, 6, 6))); assertEquals(1, k.win(k.SINGLE, listOf(1, 4, 5)))
        assertEquals(31, k.back(k.TOTAL + 1, 1, listOf(1, 1, 3)), "a total of 5 pays 30 to 1")
        // Every bet gives back less than it takes, and the even-money bets come closest.
        val r = (0 until k.SPOTS).associateWith { k.returns(it) }; for ((spot, v) in r) assertTrue(v < 1.0 && v > .8, "spot $spot returns $v")
        assertEquals(.9722, r.getValue(k.SMALL), .0001); assertEquals(.9213, r.getValue(k.SINGLE), .0001); println("# returns: small ${r[k.SMALL]}, single ${r[k.SINGLE]}, any triple ${r[k.ANY_TRIPLE]}, triple ${r[k.TRIPLE]}, double ${r[k.DOUBLE]}, pair ${r[k.PAIR]}, total 4 ${r[k.TOTAL]}, total 10 ${r[k.TOTAL + 6]}")
        // Betting, shaking, settling.
        var s = k.chip(k.new(1, false, 3), 25); s = k.place(s, k.BIG); s = k.place(s, k.BIG); s = k.chip(s, 5); s = k.place(s, k.TOTAL + 7)
        assertEquals(55, k.onTable(s)); assertTrue(k.canShake(s)); val d = k.shake(s)
        assertEquals(500 - 55 + d.last.indices.sumOf { k.back(it, d.last[it], d.dice) }, d.chips); assertTrue(d.shown); assertEquals(0, k.onTable(d)); assertTrue(k.canRebet(d))
        val again = k.rebet(d); assertEquals(55, k.onTable(again)); assertFalse(again.shown); assertEquals(0, k.onTable(k.clear(again)))
        var big = k.chip(k.new(1, false, 3), 500); repeat(3) { big = k.place(big, k.SMALL) }; assertEquals(500, k.onTable(big), "cannot bet chips you do not have")
        val broke = k.place(k.new(1, false, 3).copy(chips = 0), k.ODD); assertEquals(1, broke.loans); assertEquals(5, k.onTable(broke))
        assertEquals(d, GameSaveJson.decodeFromString(SicBoState.serializer(), GameSaveJson.encodeToString(SicBoState.serializer(), d)))
    }

    @Test fun fairDice() {
        val count = IntArray(7); repeat(60000) { for (f in k.diceFor(77, it)) count[f]++ }; for (f in 1..6) assertTrue(kotlin.math.abs(count[f] / 180000.0 - 1 / 6.0) < .006, "face $f")
        var s = k.new(1, true, 5); var put = 0L; var back = 0L
        repeat(100_000) { s = k.shake(k.place(k.chip(s.copy(chips = 1_000_000), 100), k.BIG)); put += s.staked; back += s.won }
        println("# big paid back ${back * 100.0 / put} percent"); assertTrue(kotlin.math.abs(back * 1.0 / put - .9722) < .01)
    }

    @Test fun goalsCanBeReached() {
        for (level in listOf(1, 5, 10, 30)) {
            val r = (1..30).map { seed -> var s = k.new(level, false, seed * 13L); var n = 0
                while (!k.reached(s) && n < 100000) { val unit = k.Chips.last { it <= maxOf(5, minOf(100, s.chips / 10)) }; s = k.shake(k.place(k.chip(s, unit), if (n % 2 == 0) k.BIG else k.SMALL)); n++ }
                assertTrue(k.reached(s), "level $level seed $seed"); n to s.loans }
            println("level $level: half there after ${r.map { it.first }.sorted()[15]} shakes, ${r.sumOf { it.second } / 30f} loans")
        }
    }

    private val game = GameCatalog500.byId("sic_bo_dice")!!
    private fun json(s: SicBoState) = GameSaveJson.encodeToString(SicBoState.serializer(), s)
    private fun bets(seed: Long): SicBoState { var s = k.chip(k.new(1, false, seed), 25); s = k.place(s, k.BIG); s = k.chip(s, 5); s = k.place(s, k.TOTAL + 7); s = k.place(s, k.DOUBLE + 2); s = k.place(s, k.SINGLE + 3); s = k.place(s, k.PAIR + 4); return s }

    @Test fun pictures() {
        GameScreen("sicbo", game, false).use { it.wait(900); it.shot("start") }
        GameScreen("sicbo", game, false, save = json(bets(5))).use { it.wait(700); it.shot("bets"); it.tap(.82f, .866f); it.wait(500); it.shot("shake1"); it.wait(700); it.shot("shake2"); it.wait(1800); it.shot("result") }
        GameScreen("sicbo", game, true, save = json(k.shake(bets(8)))).use { it.wait(900); it.shot("dark") }
        GameScreen("sicbo", game, false, 1280, 800, 1f, endless = true, save = json(k.shake(bets(9)).copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("sicbo", game, true, 2340, 1080, 2.75f, save = json(bets(11))).use { it.wait(900); it.shot("side") }
        GameScreen("sicbo", game, false, 720, 1280, 2.1f, save = json(k.shake(bets(12)))).use { it.wait(900); it.shot("small") }
        GameScreen("sicbo", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
