package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class FiveReelTest {
    private val f = FiveReel

    @Test fun rules() {
        assertEquals(20, f.Lines.toSet().size); f.Lines.forEach { l -> assertEquals(5, l.size); assertTrue(l.all { it in 0..2 }) }
        for (s in f.Strips) { assertEquals(30, s.size); assertEquals(1, s.count { it == f.STAR }) }
        assertTrue(f.Strips[0].none { it == f.WILD } && f.Strips[4].none { it == f.WILD })
        val P = f.PLUM; val W = f.WILD; val S = f.STAR; val D = f.DIAMOND
        assertEquals(Triple(P, 3, 10), f.lineWin(listOf(P, P, P, 0, 1))); assertEquals(Triple(P, 4, 30), f.lineWin(listOf(P, W, P, W, 1))); assertEquals(Triple(D, 5, 1000), f.lineWin(listOf(D, W, W, W, D)))
        assertNull(f.lineWin(listOf(P, P, 1, P, P))); assertNull(f.lineWin(listOf(S, S, S, 1, 1))); assertNull(f.lineWin(listOf(P, S, P, P, P)))
        val rtp = f.returnToPlayer; println("# Five Reel Spin pays back ${rtp * 100} in 100"); assertTrue(rtp in .965..0.975, "$rtp")
        // A paid spin takes the bet and adds the win; the same seed gives the same reels.
        val s = f.spin(f.new(1, false, 5)); assertEquals(500 - 20 + s.win, s.chips); assertEquals(f.lines(s.stops, 20).sumOf { it.pay } + f.starPay(f.starCount(s.stops), 20), s.win); assertEquals(s, f.spin(f.new(1, false, 5)))
        val broke = f.spin(f.new(1, false, 3).copy(chips = 7, bet = 100)); assertEquals(1, broke.loans); assertEquals(100, broke.bet)
        // Free spins: ten of them, free, at the bet that won them, every win doubled.
        val trig = (1L..20000L).map { f.new(1, false, it).copy(bet = 40) }.first { f.spin(it).started }; val a = f.spin(trig)
        assertEquals(f.FREE, a.freeLeft); assertEquals(40, a.freeBet); assertTrue(a.stars >= 3); assertEquals(f.starPay(a.stars, 40), a.starPay)
        val b = f.spin(a.copy(bet = 400)); assertTrue(b.wasFree); assertEquals(0, b.staked); assertEquals(a.chips + b.win, b.chips); assertEquals(400, b.bet)
        assertEquals(f.lines(b.stops, 40, 2).sumOf { it.pay } + f.starPay(f.starCount(b.stops), 40, 2), b.win); assertEquals(if (b.started) 19 else 9, b.freeLeft)
        assertFalse(f.reached(a.copy(chips = 99999))); assertEquals(s, GameSaveJson.decodeFromString(FiveReelState.serializer(), GameSaveJson.encodeToString(FiveReelState.serializer(), s)))
        // A long run, free spins and all, returns what the table promises.
        var t = f.new(1, true, 11); var put = 0L; var back = 0L
        repeat(400_000) { val free = t.freeLeft > 0; t = f.spin(t.copy(chips = 1_000_000)); if (!free) put += 20; back += t.win }
        println("# 400000 spins returned ${back * 100.0 / put} in 100"); assertTrue(back * 1.0 / put in .93..1.01)
    }

    /** A player betting a twentieth of the chips reaches every goal; the loans keep the game going. */
    @Test fun goals() {
        for (lv in listOf(1, 10, 40, 80)) {
            val r = (1..40).map { seed -> var s = f.new(lv, false, seed * 37L); var n = 0
                while (!f.reached(s) && n < 30000) { s = f.spin(if (s.freeLeft > 0) s else s.copy(bet = f.Bets.lastOrNull { it <= maxOf(20, s.chips / 20) } ?: 20)); n++ }
                assertTrue(f.reached(s), "level $lv seed $seed"); n to s.loans }
            println("level $lv goal ${f.goal(lv)}: median ${r.map { it.first }.sorted()[20]} spins, loans ${r.sumOf { it.second } / 40f}")
        }
    }

    private val game = GameCatalog500.byId("vegas_5reel_slots")!!
    private fun json(s: FiveReelState) = GameSaveJson.encodeToString(FiveReelState.serializer(), s)
    private fun before(bet: Int = 20, ok: (FiveReelState) -> Boolean): FiveReelState { for (seed in 1L..400000L) { val s0 = f.new(1, false, seed).copy(bet = bet); if (ok(f.spin(s0))) return s0 }; error("none") }

    @Test fun pictures() {
        val spin = .78f to .867f
        GameScreen("five", game, false).use { it.wait(1200); it.shot("start") }
        GameScreen("five", game, false, endless = true, save = json(before(40) { it.lines.size >= 3 && it.stars < 3 }.copy(endless = true))).use { it.tap(spin.first, spin.second); it.wait(600); it.shot("spinning"); it.wait(2600); it.shot("win"); it.wait(1500); it.shot("line") }
        GameScreen("five", game, true, endless = true, save = json(before(40) { it.started }.copy(endless = true))).use { it.tap(spin.first, spin.second); it.wait(2400); it.shot("stars"); it.wait(2600); it.shot("free"); it.wait(2500); it.shot("free2") }
        GameScreen("five", game, false).use { it.tap(.625f, .95f); it.wait(800); it.shot("pays") }
        GameScreen("five", game, false, 1280, 800, 1f, endless = true, save = json(before(100) { it.lines.size >= 2 }.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("five", game, true, 2340, 1080, 2.75f).use { it.wait(900); it.shot("side") }
        GameScreen("five", game, false, 720, 1280, 2.1f).use { it.wait(900); it.shot("small") }
        GameScreen("five", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
