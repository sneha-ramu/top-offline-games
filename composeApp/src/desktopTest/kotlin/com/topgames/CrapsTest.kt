package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class CrapsTest {
    private val c = Craps
    /** A state whose next roll shows [a] and [b]. */
    private fun with(s: CrapsState, a: Int, b: Int): CrapsState { for (seed in 1L..200000L) if (c.diceFor(seed, s.rolls) == listOf(a, b)) return s.copy(seed = seed); error("no seed") }
    private fun table(point: Int = 0, chips: Int = 1000) = c.new(1, false, 1).copy(point = point, chips = chips)

    @Test fun rules() {
        // Come-out: 7 and 11 win the pass line, 2 3 12 lose it; don't pass the other way, 12 stands off.
        var s = c.roll(with(table().copy(pass = 10, dont = 10), 3, 4)); assertEquals(0, s.point); assertEquals(1000 + 10, s.chips); assertEquals(10, s.pass); assertEquals(0, s.dont)
        s = c.roll(with(table().copy(pass = 10, dont = 10), 1, 2)); assertEquals(0, s.pass); assertEquals(10, s.dont); assertEquals(1010, s.chips)
        s = c.roll(with(table().copy(pass = 10, dont = 10), 6, 6)); assertEquals(0, s.pass); assertEquals(10, s.dont); assertEquals(1000, s.chips, "12 stands off for don't pass")
        s = c.roll(with(table().copy(pass = 10), 2, 4)); assertEquals(6, s.point)
        // Point made: pass wins 1 to 1, odds pay true, the puck goes off.
        s = c.roll(with(table(6).copy(pass = 10, odds = 50), 4, 2)); assertEquals(0, s.point); assertEquals(1000 + 10 + 50 + 60, s.chips); assertEquals(0, s.odds); assertEquals(1, s.pointsMade)
        s = c.roll(with(table(4).copy(pass = 10, odds = 30), 2, 2)); assertEquals(1000 + 10 + 30 + 60, s.chips)
        s = c.roll(with(table(9).copy(pass = 10, odds = 40), 4, 5)); assertEquals(1000 + 10 + 40 + 60, s.chips)
        // Seven out: pass and odds lose, don't pass wins, place bets lose.
        s = c.roll(with(table(8).copy(pass = 10, odds = 20, dont = 5, place = listOf(5, 0, 6, 0, 0, 0)), 3, 4)); assertEquals(0, s.point); assertEquals(1000 + 5, s.chips); assertEquals(0, c.onTable(s) - s.dont); assertEquals(c.lost(s), 10 + 20 + 5 + 6)
        // Place bets pay and stay up; they are off on the come-out.
        s = c.roll(with(table(5).copy(place = listOf(10, 0, 12, 0, 0, 0)), 3, 3)); assertEquals(1000 + 14, s.chips); assertEquals(12, s.place[2])
        s = c.roll(with(table(5).copy(place = listOf(10, 0, 0, 0, 0, 0)), 2, 2)); assertEquals(1000 + 18, s.chips)
        s = c.roll(with(table(0).copy(place = listOf(10, 0, 0, 0, 0, 0)), 3, 4)); assertEquals(10, s.place[0], "place bets are off on the come-out")
        // Field: 2 double, 12 triple, 5 6 7 8 lose.
        assertEquals(1020, c.roll(with(table().copy(field = 10), 1, 1)).chips); assertEquals(1030, c.roll(with(table().copy(field = 10), 6, 6)).chips); assertEquals(1010, c.roll(with(table().copy(field = 10), 4, 5)).chips)
        assertEquals(0, c.roll(with(table().copy(field = 10), 2, 3)).field)
        // Come: travels to its number, then wins there; 7 or 11 wins at once.
        s = c.roll(with(table(6).copy(pass = 5, come = 10), 4, 4)); assertEquals(10, s.comes[3]); assertEquals(0, s.come); assertEquals(CrapsNews(c.COME, 10, 0, c.COMES + 3), s.news.first { it.spot == c.COME })
        s = c.roll(with(s, 5, 3)); assertEquals(0, s.comes[3]); assertEquals(1000 + 20, s.chips)
        assertEquals(1010, c.roll(with(table(6).copy(come = 10), 5, 6)).chips)
        // Betting limits.
        assertNotNull(c.refusal(table(6), c.PASS)); assertNotNull(c.refusal(table(0), c.COME)); assertNotNull(c.refusal(table(6), c.ODDS)); assertNull(c.refusal(table(6).copy(pass = 10), c.ODDS))
        var b = c.chip(table(6).copy(pass = 10), 100); b = c.bet(b, c.ODDS); assertEquals(50, b.odds, "odds are capped at five times on six"); assertEquals(b, c.bet(b, c.ODDS))
        assertFalse(c.canTake(table(6).copy(pass = 10), c.PASS)); assertTrue(c.canTake(table(0).copy(pass = 10), c.PASS))
        val cl = c.clear(table(6).copy(pass = 10, field = 5, place = listOf(5, 0, 0, 0, 0, 0))); assertEquals(10, cl.pass); assertEquals(1010, cl.chips)
        // The house lends chips when nothing is left.
        val broke = c.roll(with(table(0, chips = 0).copy(pass = 5), 1, 1)); assertEquals(500, broke.chips); assertEquals(1, broke.loans); assertTrue(broke.lent)
        assertEquals("Seven out", c.call(listOf(3, 4), 6)); assertEquals("Yo, eleven, a winner", c.call(listOf(5, 6), 0)); assertEquals("Hard eight, point made", c.call(listOf(4, 4), 8)); assertEquals("Six is the point", c.call(listOf(2, 4), 0))
        assertTrue((1..200).all { c.goal(it + 1) >= c.goal(it) && c.goal(it) > c.START })
        val j = c.roll(c.bet(c.new(3, false, 9), c.PASS)); assertEquals(j, GameSaveJson.decodeFromString(CrapsState.serializer(), GameSaveJson.encodeToString(CrapsState.serializer(), j)))
    }

    /** The dice are fair and the pass line loses about 1.4 in a hundred, as in a real casino; odds pay with no edge. */
    @Test fun fairDice() {
        val count = IntArray(13); repeat(60000) { val d = c.diceFor(77, it); count[d.sum()]++ }
        for (t in 2..12) { val want = (6 - kotlin.math.abs(t - 7)) / 36.0; assertTrue(kotlin.math.abs(count[t] / 60000.0 - want) < .006, "total $t") }
        var s = c.new(1, true, 5); var put = 0L; var net = 0L; var oddsPut = 0L; var oddsNet = 0L
        repeat(300_000) {
            s = s.copy(chips = 1_000_000); if (s.point == 0 && s.pass == 0) s = c.bet(c.chip(s, 5), c.PASS)
            if (s.point != 0 && s.odds == 0) s = c.bet(c.chip(s, 25), c.ODDS)
            val before = c.wealth(s); s = c.roll(s); val d = c.wealth(s) - before
            for (n in s.news) { if (n.spot == c.PASS && (n.paid > 0 || n.to < 0)) { put += n.stake; net += if (n.paid > 0) n.paid.toLong() else -n.stake.toLong() }; if (n.spot == c.ODDS) { oddsPut += n.stake; oddsNet += if (n.paid > 0) (n.paid - n.stake).toLong() else -n.stake.toLong() } }
            assertTrue(d >= -1000)
        }
        val edge = net * 100.0 / put; val oddsEdge = oddsNet * 100.0 / oddsPut; println("# pass line returns $edge percent, odds $oddsEdge percent"); assertTrue(edge in -2.6..-0.3, "$edge"); assertTrue(oddsEdge in -2.0..2.0, "$oddsEdge")
    }

    /** A careful player (pass line with odds, a place bet on 6 and 8) reaches every goal; early levels quickly. */
    @Test fun goalsCanBeReached() {
        for (level in listOf(1, 5, 10, 30, 80)) {
            val r = (1..40).map { seed -> var s = c.new(level, false, seed * 7919L); var n = 0
                while (!c.reached(s) && n < 100000) { n++
                    val unit = c.Chips.last { it <= maxOf(5, minOf(100, s.chips / 10)) }; s = c.chip(s, unit)
                    if (s.point == 0 && s.pass == 0) s = c.bet(s, c.PASS)
                    if (s.point != 0 && s.odds == 0) s = c.bet(s, c.ODDS)
                    s = c.roll(s) }
                assertTrue(c.reached(s), "level $level seed $seed"); n to s.loans }
            println("level $level goal ${c.goal(level)}: half there after ${r.map { it.first }.sorted()[20]} rolls, ${r.sumOf { it.second } / 40f} loans")
        }
    }

    private val game = GameCatalog500.byId("classic_craps_dice")!!
    private fun json(s: CrapsState) = GameSaveJson.encodeToString(CrapsState.serializer(), s)
    private fun busy(point: Int) = c.new(1, false, 3).copy(point = point, chips = 340, pass = 25, odds = 50, field = 10, come = 5, place = listOf(0, 10, 12, 0, 0, 25), comes = listOf(5, 0, 0, 0, 25, 0), history = listOf(6, 3, 8, 11, 7, 4, 9, 6, 2, 10), rolls = 10, dice = listOf(2, 4))

    @Test fun pictures() {
        GameScreen("craps", game, false).use { it.wait(900); it.shot("start"); it.tap(.25f, .79f); it.wait(300); it.shot("bet") }
        GameScreen("craps", game, false, save = json(busy(6))).use { it.wait(900); it.shot("point") }
        val made = with(busy(6), 3, 3); GameScreen("craps", game, false, save = json(made)).use { it.tap(.82f, .866f); it.wait(300); it.shot("throw1"); it.wait(250); it.shot("throw2"); it.wait(300); it.shot("throw3"); it.wait(900); it.shot("made"); it.wait(700); it.shot("made2") }
        val out = with(busy(8), 4, 3); GameScreen("craps", game, true, save = json(out)).use { it.drag(.5f, .3f, .5f, .18f, 120); it.wait(1700); it.shot("sevenout"); it.wait(1500); it.shot("after") }
        GameScreen("craps", game, true, save = json(busy(5))).use { it.wait(900); it.shot("dark") }
        GameScreen("craps", game, false, 1280, 800, 1f, endless = true, save = json(busy(9).copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("craps", game, true, 2340, 1080, 2.75f, save = json(busy(4))).use { it.wait(900); it.shot("side") }
        GameScreen("craps", game, false, 720, 1280, 2.1f, save = json(busy(10))).use { it.wait(900); it.shot("small") }
        GameScreen("craps", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
