package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SandsTest {
    private val f = Sands

    @Test fun rules() {
        assertEquals(10, f.Lines.toSet().size)
        for (s in f.Strips) { assertEquals(34, s.size); val b = s.indices.filter { s[it] == f.BOOK }; assertEquals(1, b.size) }
        val B = f.BOOK; val X = f.EXPLORER; val L = f.LOTUS
        assertEquals(Triple(X, 2, 10), f.lineWin(listOf(X, X, L, L, L))); assertEquals(Triple(X, 5, 5000), f.lineWin(listOf(X, B, B, X, B)))
        assertNull(f.lineWin(listOf(L, L, X, L, L))); assertNull(f.lineWin(listOf(B, B, B, B, B))); assertEquals(Triple(L, 3, 5), f.lineWin(listOf(B, L, L, X, X)))
        val parts = f.parts(); val rtp = f.returnToPlayer
        println("# Book of Sands: lines ${"%.4f".format(parts[0])}, books ${"%.4f".format(parts[1])}, free spins one in ${"%.0f".format(1 / parts[2])}, a round worth ${"%.1f".format(parts[3])} bets, return ${"%.4f".format(rtp)}")
        assertEquals(.956, rtp, .002)
        // A paid spin takes the bet and adds the win; the same seed gives the same reels.
        val s = f.spin(f.new(1, false, 5)); assertEquals(500 - 10 + s.win, s.chips); assertEquals(f.lines(s.stops, 10).sumOf { it.pay } + f.bookPay(f.bookCount(s.stops), 10), s.win); assertEquals(s, f.spin(f.new(1, false, 5)))
        // Free spins: ten, with one symbol that spreads and pays on every line.
        val trig = (1L..40000L).map { f.new(1, false, it).copy(bet = 20) }.first { f.spin(it).started }; val a = f.spin(trig)
        assertEquals(f.FREE, a.freeLeft); assertEquals(20, a.freeBet); assertTrue(a.special in 0 until f.BOOK)
        var b = a; repeat(10) { if (b.freeLeft > 0) { val before = b; b = f.spin(b); assertEquals(before.chips + b.win, b.chips); assertEquals(a.special, b.special)
            val (reels, pay) = f.spread(b.stops, b.special, 20); assertEquals(reels, b.spread); assertEquals(pay, b.spreadPay)
            if (pay > 0) assertTrue(reels.size >= f.least(b.special)) } }
        assertEquals(s, GameSaveJson.decodeFromString(SandsState.serializer(), GameSaveJson.encodeToString(SandsState.serializer(), s)))
        // A long run returns what the sums promise.
        var t = f.new(1, true, 11); var put = 0L; var back = 0L
        repeat(600_000) { val free = t.freeLeft > 0; t = f.spin(t.copy(chips = 1_000_000)); if (!free) put += 10; back += t.win }
        println("# 600000 spins returned ${back * 100.0 / put} in 100"); assertTrue(back * 1.0 / put in .90..1.02)
    }

    @Test fun goals() {
        for (lv in listOf(1, 10, 40)) {
            val r = (1..30).map { seed -> var s = f.new(lv, false, seed * 37L); var n = 0
                while (!f.reached(s) && n < 40000) { s = f.spin(if (s.freeLeft > 0) s else s.copy(bet = f.Bets.lastOrNull { it <= maxOf(10, s.chips / 20) } ?: 10)); n++ }
                assertTrue(f.reached(s), "level $lv seed $seed"); n to s.loans }
            println("# level $lv goal ${f.goal(lv)}: median ${r.map { it.first }.sorted()[15]} spins, loans ${r.sumOf { it.second } / 30f}")
        }
    }

    private val game = GameCatalog500.byId("vegas_5reel_slots")!!.copy(id = "book_of_sands_slots", title = "Book of Sands", subtitle = "Find the book and let a symbol spread")
    private fun json(s: SandsState) = GameSaveJson.encodeToString(SandsState.serializer(), s)
    private fun before(bet: Int = 10, from: SandsState? = null, ok: (SandsState) -> Boolean): SandsState { for (seed in 1L..400000L) { val s0 = (from?.copy(seed = seed, spins = 0) ?: f.new(1, false, seed)).copy(bet = bet); if (ok(f.spin(s0))) return s0 }; error("none") }

    @Test fun pictures() {
        val spin = .78f to .867f
        GameScreen("sands", game, false).use { it.wait(1200); it.shot("start") }
        GameScreen("sands", game, false, endless = true, save = json(before(20) { it.lines.size >= 2 && it.books < 3 }.copy(endless = true))).use { it.tap(spin.first, spin.second); it.wait(600); it.shot("spinning"); it.wait(2600); it.shot("win") }
        GameScreen("sands", game, true, endless = true, save = json(before(20) { it.started }.copy(endless = true))).use { it.tap(spin.first, spin.second); it.wait(2600); it.shot("books"); it.wait(1500); it.shot("book"); it.wait(3000); it.shot("chosen") }
        val free = before(20, f.new(1, true, 1).copy(freeLeft = 6, freeBet = 20, freeTotal = 10, special = f.FALCON)) { it.spread.size >= 2 }
        GameScreen("sands", game, false, endless = true, save = json(free)).use { it.wait(4300); it.shot("spread"); it.wait(1200); it.shot("spread2") }
        GameScreen("sands", game, false).use { it.tap(.625f, .95f); it.wait(800); it.shot("pays") }
        GameScreen("sands", game, false, 1280, 800, 1f, endless = true, save = json(before(50) { it.lines.size >= 2 }.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("sands", game, true, 2340, 1080, 2.75f).use { it.wait(900); it.shot("side") }
        GameScreen("sands", game, false, 720, 1280, 2.1f).use { it.wait(900); it.shot("small") }
        GameScreen("sands", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
