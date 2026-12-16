package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class LimboTest {
    private val k = Limbo

    @Test fun rules() {
        assertEquals(.495, k.chance(200), 1e-9); assertEquals(.099, k.chance(1000), 1e-9); assertEquals(10, k.payout(5, 200)); assertEquals("2.00", k.label(200)); assertEquals("12.5", k.label(1250)); assertEquals("1,000", k.label(100000))
        assertEquals("49.5%", k.chanceLabel(200))
        for (t in k.Targets) assertEquals(.99, k.chance(t) * t / 100, .001, "target $t")
        var s = k.new(1, false, 3); assertEquals(200, s.target); s = k.step(s, 1); assertEquals(250, s.target); s = k.step(k.step(s, -1), -1); assertEquals(175, s.target)
        assertEquals(101, k.step(k.setTarget(s, 101), -1).target); assertEquals(s, k.setTarget(s, 333), "only listed targets")
        s = k.bet(s, 25); val r = k.roll(s); assertTrue(r.shown); assertEquals(25, r.staked)
        if (r.result >= s.target) assertEquals(500 - 25 + k.payout(25, s.target), r.chips) else assertEquals(475, r.chips)
        assertEquals(listOf(r.result), r.history); assertEquals(listOf(r.result >= s.target), r.wins)
        val broke = k.roll(k.new(1, false, 3).copy(chips = 0)); assertEquals(1, broke.loans)
        assertEquals(r, GameSaveJson.decodeFromString(LimboState.serializer(), GameSaveJson.encodeToString(LimboState.serializer(), r)))
    }

    @Test fun fairRolls() {
        for (t in listOf(150, 200, 1000)) { var s = k.bet(k.setTarget(k.new(1, true, t.toLong()), t), 100); var put = 0L; var back = 0L; var wins = 0
            repeat(300_000) { s = k.roll(s.copy(chips = 1_000_000)); put += s.staked; back += s.won; if (s.won > 0) wins++ }
            println("# target $t: won ${wins / 3000.0} percent, paid back ${back * 100.0 / put} percent"); assertTrue(kotlin.math.abs(back * 1.0 / put - .99) < .02); assertTrue(kotlin.math.abs(wins / 300_000.0 - k.chance(t)) < .005) }
    }

    @Test fun goalsCanBeReached() {
        for (level in listOf(1, 5, 10, 30)) {
            val r = (1..30).map { seed -> var s = k.new(level, false, seed * 19L); var n = 0
                while (!k.reached(s) && n < 100000) { s = k.roll(k.bet(s, k.Chips.last { it <= maxOf(5, minOf(100, s.chips / 10)) })); n++ }
                assertTrue(k.reached(s), "level $level seed $seed"); n to s.loans }
            println("level $level: half there after ${r.map { it.first }.sorted()[15]} rolls, ${r.sumOf { it.second } / 30f} loans")
        }
    }

    private val game = GameCatalog500.byId("limbo_target_mult")!!
    private fun json(s: LimboState) = GameSaveJson.encodeToString(LimboState.serializer(), s)
    private fun played(seed: Long, n: Int, target: Int = 200): LimboState { var s = k.setTarget(k.bet(k.new(1, false, seed), 25), target); repeat(n) { s = k.roll(s) }; return s }
    private fun win(seed: Long): LimboState { for (i in 0..200) { val s = played(seed + i, 7); if (s.won > 0) return s }; error("none") }
    private fun loss(seed: Long): LimboState { for (i in 0..200) { val s = played(seed + i, 6); if (s.won == 0) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("limbo", game, false).use { it.wait(900); it.shot("start") }
        GameScreen("limbo", game, false, save = json(played(4, 5, 300))).use { it.wait(700); it.tap(.82f, .866f); it.wait(350); it.shot("fly1"); it.wait(500); it.shot("fly2"); it.wait(2600); it.shot("landed") }
        GameScreen("limbo", game, true, save = json(win(8))).use { it.wait(900); it.shot("dark") }
        GameScreen("limbo", game, false, 1280, 800, 1f, endless = true, save = json(loss(9).copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("limbo", game, true, 2340, 1080, 2.75f, save = json(played(11, 9, 1000))).use { it.wait(900); it.shot("side") }
        GameScreen("limbo", game, false, 720, 1280, 2.1f, save = json(win(12))).use { it.wait(900); it.shot("small") }
        GameScreen("limbo", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
