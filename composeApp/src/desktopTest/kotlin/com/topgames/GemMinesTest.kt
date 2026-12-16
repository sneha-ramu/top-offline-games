package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class GemMinesTest {
    private val k = GemMines

    @Test fun rules() {
        assertEquals(25.0 / 22 * .99, k.times(3, 1), 1e-9); assertEquals(1.0, k.times(5, 0)); assertEquals("1.12", k.label(k.times(3, 1))); assertEquals(.88, k.safe(3, 0), 1e-9)
        // For any number of mines and gems, chance of getting there times the multiplier is exactly 0.99.
        for (m in 1..24) for (g in 1..(25 - m)) { var p = 1.0; for (i in 0 until g) p *= k.safe(m, i); assertEquals(.99, p * k.times(m, g), 1e-9, "m $m g $g") }
        var s = k.bet(k.new(1, false, 3), 25); s = k.setMines(s, 5); assertEquals(5, s.mines); s = k.start(s); assertTrue(s.live); assertEquals(475, s.chips); assertEquals(5, s.bombs.toSet().size)
        assertEquals(s, k.setMines(s, 8), "no changes mid round"); assertFalse(k.canCash(s))
        val safe = (0 until 25).first { it !in s.bombs }; val one = k.dig(s, safe); assertTrue(one.live); assertEquals(listOf(safe), one.open); assertEquals(one, k.dig(one, safe))
        val cashed = k.cashOut(one); assertFalse(cashed.live); assertEquals(475 + cashed.paid, cashed.chips); assertTrue(cashed.paid in (25 * k.times(5, 1)).toInt()..(25 * k.times(5, 1)).toInt() + 1)
        val boom = k.dig(one, s.bombs.first()); assertFalse(boom.live); assertEquals(s.bombs.first(), boom.blast); assertEquals(475, boom.chips)
        // Finding every gem cashes out by itself.
        var all = k.start(k.setMines(k.new(1, false, 9), 24)); all = k.dig(all, (0 until 25).first { it !in all.bombs }); assertFalse(all.live); assertTrue(all.paid in 123..124, "5 x 24.75")
        // Autoplay digs the pattern then cashes out.
        var a = k.new(1, false, 4); for (i in listOf(0, 6, 12)) a = k.togglePattern(a, i); a = k.togglePattern(a, 6); assertEquals(listOf(0, 12), a.pattern)
        val ar = k.auto(a); assertFalse(ar.live); if (ar.blast < 0) assertEquals(500 - 5 + ar.paid, ar.chips) else assertEquals(495, ar.chips)
        val broke = k.start(k.new(1, false, 3).copy(chips = 0)); assertEquals(1, broke.loans); assertTrue(broke.lent)
        assertEquals(one, GameSaveJson.decodeFromString(GemMinesState.serializer(), GameSaveJson.encodeToString(GemMinesState.serializer(), one)))
    }

    @Test fun fairField() {
        val hits = IntArray(25); repeat(50000) { for (b in k.bombsFor(5, it, 3)) hits[b]++ }; for (i in 0 until 25) assertTrue(kotlin.math.abs(hits[i] / 50000.0 - .12) < .01, "cell $i")
        for ((m, g) in listOf(3 to 2, 1 to 10, 8 to 3)) { var s = k.bet(k.new(1, true, m * 7L + g), 100); var put = 0L; var back = 0L
            repeat(100_000) { s = s.copy(chips = 1_000_000); s = k.start(s); var i = 0; while (s.live && s.open.size < g) { s = k.dig(s, i); i++ }; if (s.live) s = k.cashOut(s); put += s.stake; back += s.paid }
            println("# $m mines, cash at $g gems: paid back ${back * 100.0 / put} percent"); assertTrue(kotlin.math.abs(back * 1.0 / put - .99) < .02) }
    }

    @Test fun goalsCanBeReached() {
        for (level in listOf(1, 5, 10, 30)) {
            val r = (1..30).map { seed -> var s = k.new(level, false, seed * 17L); var n = 0
                while (!k.reached(s) && n < 100000) { s = k.bet(s, k.Chips.last { it <= maxOf(5, minOf(100, s.chips / 10)) }); s = k.start(s); var i = 0; while (s.live && s.open.size < 3) { s = k.dig(s, i); i++ }; if (s.live) s = k.cashOut(s); n++ }
                assertTrue(k.reached(s), "level $level seed $seed"); n to s.loans }
            println("level $level: half there after ${r.map { it.first }.sorted()[15]} rounds, ${r.sumOf { it.second } / 30f} loans")
        }
    }

    private val game = GameCatalog500.byId("casino_mines_grid")!!
    private fun json(s: GemMinesState) = GameSaveJson.encodeToString(GemMinesState.serializer(), s)
    private fun digs(seed: Long, n: Int): GemMinesState { var s = k.start(k.bet(k.new(1, false, seed), 25)); var i = 0; while (s.live && s.open.size < n) { if (i !in s.bombs) s = k.dig(s, i); i += 3; if (i >= 25) i -= 24 }; return s }

    @Test fun pictures() {
        GameScreen("mines", game, false).use { it.wait(900); it.shot("start"); it.tap(.82f, .866f); it.wait(500); it.shot("live") }
        GameScreen("mines", game, false, save = json(digs(5, 4))).use { it.wait(800); it.shot("four") }
        val lost = digs(7, 2).let { k.dig(it, it.bombs.first()) }
        GameScreen("mines", game, true, save = json(lost)).use { it.wait(900); it.shot("dark") }
        GameScreen("mines", game, false, 1280, 800, 1f, endless = true, save = json(k.cashOut(digs(9, 5)).copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("mines", game, true, 2340, 1080, 2.75f, save = json(digs(11, 3))).use { it.wait(900); it.shot("side") }
        var pat = k.new(1, false, 3); for (i in listOf(0, 6, 12, 18)) pat = k.togglePattern(pat, i)
        GameScreen("mines", game, false, 720, 1280, 2.1f, save = json(pat)).use { it.wait(900); it.shot("small") }
        GameScreen("mines", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
