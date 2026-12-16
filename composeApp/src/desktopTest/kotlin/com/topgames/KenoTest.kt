package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class KenoTest {
    private val k = Keno

    @Test fun rules() {
        // Every pay table returns between 93 and 96 in a hundred, as the board says.
        for (n in 1..10) { val r = k.returns(n) * 100; println("# $n picks return $r percent"); assertTrue(r in 93.0..96.0, "$n picks: $r") }
        assertEquals(1.0, (0..10).sumOf { k.chance(10, it) }, 1e-9)
        assertEquals(19, k.pay(1, 1, 5)); assertEquals(0, k.pay(1, 0, 5)); assertEquals(500, k.pay(5, 5, 1)); assertEquals(15, k.pay(10, 0, 5)); assertEquals("9.5", k.times(2, 2)); assertEquals("100000", k.times(10, 10))
        // Picking: up to ten, toggling, quick pick gives distinct numbers.
        var s = k.new(1, false, 4); for (n in 1..12) s = k.toggle(s, n); assertEquals(10, s.picks.size); s = k.toggle(s, 3); assertEquals(9, s.picks.size); assertFalse(3 in s.picks)
        val q = k.quick(s, 7); assertEquals(7, q.picks.toSet().size); assertTrue(q.picks.all { it in 1..80 }); assertNotEquals(q.picks, k.quick(q, 7).picks)
        // A draw: 20 distinct balls, hits counted, chips settled.
        s = k.bet(k.quick(k.new(1, false, 9), 5), 25); val d = k.draw(s)
        assertEquals(20, d.drawn.toSet().size); assertEquals(s.picks.count { it in d.drawn }, d.hits); assertEquals(500 - 25 + k.settle(5, d.hits, 25, d.seed, d.draws - 1), d.chips); assertTrue(d.won - k.pay(5, d.hits, 25) in 0..1); assertTrue(d.shown)
        assertFalse(k.toggle(d, 80).shown, "changing the picks clears the last draw")
        val broke = k.draw(k.quick(k.new(1, false, 9), 3).copy(chips = 0)); assertEquals(1, broke.loans); assertTrue(broke.lent)
        assertEquals(d, GameSaveJson.decodeFromString(KenoState.serializer(), GameSaveJson.encodeToString(KenoState.serializer(), d)))
    }

    /** The balls are fair: every number comes up a quarter of the time, and paid chips match the table. */
    @Test fun fairBalls() {
        val count = IntArray(81); repeat(40000) { for (b in k.balls(33, it)) count[b]++ }
        for (n in 1..80) assertTrue(kotlin.math.abs(count[n] / 40000.0 - .25) < .012, "ball $n")
        for (spots in listOf(1, 4, 8)) { var s = k.bet(k.quick(k.new(1, true, spots * 11L), spots), 100); var put = 0L; var back = 0L
            repeat(200_000) { s = k.draw(s.copy(chips = 1_000_000)); put += s.staked; back += s.won }
            println("# $spots picks paid back ${back * 100.0 / put} percent, table says ${k.returns(spots) * 100}"); if (spots == 1) assertTrue(kotlin.math.abs(back * 1.0 / put - k.returns(1)) < .01) }
    }

    @Test fun goalsCanBeReached() {
        for (level in listOf(1, 5, 10, 30)) {
            val r = (1..30).map { seed -> var s = k.bet(k.quick(k.new(level, false, seed * 31L), 4), 10); var n = 0; while (!k.reached(s) && n < 50000) { s = k.draw(s); n++ }; assertTrue(k.reached(s)); n to s.loans }
            println("level $level: half there after ${r.map { it.first }.sorted()[15]} draws, ${r.sumOf { it.second } / 30f} loans")
        }
    }

    private val game = GameCatalog500.byId("keno_80_draw")!!
    private fun json(s: KenoState) = GameSaveJson.encodeToString(KenoState.serializer(), s)
    private fun won(spots: Int, hits: Int): KenoState { for (seed in 1L..5000L) { val s = k.draw(k.bet(k.quick(k.new(1, false, seed), spots), 25)); if (s.hits == hits) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("keno", game, false).use { it.wait(900); it.shot("start") }
        val picked = k.bet(k.quick(k.new(1, false, 7), 6), 25)
        GameScreen("keno", game, false, save = json(picked)).use { it.wait(700); it.shot("picked"); it.tap(.82f, .866f); it.wait(1200); it.shot("draw1"); it.wait(1300); it.shot("draw2"); it.wait(2400); it.shot("drawn") }
        GameScreen("keno", game, true, save = json(won(6, 4))).use { it.wait(900); it.shot("dark") }
        GameScreen("keno", game, false, 1280, 800, 1f, endless = true, save = json(won(8, 5).copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("keno", game, true, 2340, 1080, 2.75f, save = json(won(5, 3))).use { it.wait(900); it.shot("side") }
        GameScreen("keno", game, false, 720, 1280, 2.1f, save = json(won(3, 2))).use { it.wait(900); it.shot("small") }
        GameScreen("keno", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
