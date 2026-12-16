package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class TeenPattiTest {
    private val t = TeenPatti
    private fun v(h: String) = t.value(Cards.list(h))

    @Test fun ranks() {
        for ((h, k) in listOf("QS QH QD" to t.TRAIL, "4C 5C 6C" to t.PURE, "QH KH AH" to t.PURE, "AD 2D 3D" to t.PURE, "9D TS JH" to t.SEQUENCE, "AS 2H 3C" to t.SEQUENCE, "2H 7H KH" to t.COLOUR, "8S 8C 3D" to t.PAIR, "AS KD 9C" to t.HIGH, "AS KD JC" to t.HIGH, "QS KH 2C" to t.HIGH))
            assertEquals(k, t.kind(v(h)), h)
        // The order of the kinds.
        val order = listOf("2S 2H 2D", "2C 3C 4C", "AS KH QD", "AH 7H 4H", "AS AH KD", "AS KH JD")
        for (i in 0 until order.lastIndex) assertTrue(v(order[i]) > v(order[i + 1]), "${order[i]} > ${order[i + 1]}")
        // Within the kinds: trail of aces tops; A-K-Q then A-2-3 then K-Q-J; down to 4-3-2.
        assertTrue(v("AS AH AD") > v("KS KH KD")); assertTrue(v("3S 3H 3D") > v("2S 2H 2D"))
        assertTrue(v("AS KH QD") > v("AS 2H 3D")); assertTrue(v("AS 2H 3D") > v("KS QH JD")); assertTrue(v("4S 3H 2D") < v("5S 4H 3D"))
        assertTrue(v("AH KH QH") > v("AH 2H 3H")); assertTrue(v("AH 2H 3H") > v("KH QH JH"))
        assertTrue(v("AH 9H 4H") > v("AH 9H 3H")); assertTrue(v("KH QH 5H") < v("AH 3H 2H"))
        assertTrue(v("9S 9D AC") > v("9H 9C KD")); assertTrue(v("TS TD 2C") > v("9H 9C AD")); assertEquals(v("AS KD 9C"), v("AH KC 9D"))
        assertEquals("Trail of queens", t.name(v("QS QH QD"))); assertEquals("Pair of eights", t.name(v("8S 8C 3D"))); assertEquals("Pure sequence", t.name(v("4C 5C 6C")))
        // Over all hands of three, the kinds are as rare as they should be.
        val deck = Cards.deck(); val count = IntArray(6); for (a in 0 until 52) for (b in a + 1 until 52) for (c in b + 1 until 52) count[t.kind(t.value(listOf(deck[a], deck[b], deck[c])))]++
        assertEquals(listOf(16440, 3744, 1096, 720, 48, 52), count.toList())
    }

    @Test fun chaalAndShow() {
        var s = t.deal(t.new(1, false, 3)); assertEquals(3, s.seats.size); assertTrue(s.playing); assertEquals(t.BOOT * 3, s.pot); assertTrue(s.seats.all { it.cards.size == 3 && it.put == t.BOOT })
        assertEquals(9, s.seats.flatMap { it.cards }.toSet().size)
        val first = s.toAct; assertEquals(t.BOOT, t.chaal(s)); s = t.call(s); assertEquals(t.BOOT * 4, s.pot); assertEquals((first + 1) % 3, s.toAct)
        // Seen players pay twice the stake; a raise doubles the stake.
        s = t.see(s, s.toAct); assertEquals(t.BOOT * 2, t.chaal(s)); s = t.raise(s); assertEquals(t.BOOT * 2, s.stake); assertEquals(t.BOOT * 4 + t.BOOT * 4, s.pot)
        // Down to two: a show, and the better hand takes the pot.
        while (t.live(s) > 2) s = t.pack(s)
        assertTrue(t.canShow(s)); val pot = s.pot + t.chaal(s); val i = s.toAct; val j = s.seats.indices.first { it != i && s.seats[it].live }
        val done = t.show(s); assertFalse(done.playing); val w = if (t.value(s.seats[i].cards) > t.value(s.seats[j].cards)) i else j; assertEquals(w, done.winner); assertEquals(s.seats[w].chips + pot - if (w == i) t.chaal(s) else 0, done.seats[w].chips)
        // Everyone packs: the last player wins without showing.
        var f = t.deal(t.new(1, false, 9)); while (f.playing) f = t.pack(f); assertEquals("fold", f.how); assertTrue(f.shown.isEmpty())
    }

    @Test fun sideShow() {
        // Find a deal where you and the player before you have both seen, with three in.
        for (seed in 1L..400L) {
            var s = t.deal(t.new(3, false, seed)); var guard = 0
            while (s.playing && s.toAct != 0 && guard++ < 50) s = t.bot(s)
            if (!s.playing || s.toAct != 0) continue
            s = t.see(s); val before = s.seats.indices.let { idx -> (1..s.seats.size).map { (0 - it + s.seats.size * 2) % s.seats.size }.first { s.seats[it].live } }
            if (!s.seats[before].seen || t.live(s) < 3) continue
            assertTrue(t.canSide(s)); val after = t.side(s); assertEquals(after.pot, s.pot + t.chaal(s))
            val lost = if (t.value(s.seats[0].cards) > t.value(s.seats[before].cards)) before else 0
            if (after.shown.isNotEmpty()) assertTrue(after.seats[lost].folded) else assertEquals("No side show", after.seats[before].said)
            return
        }
        fail("no side show found")
    }

    @Test fun computersAndLimits() {
        val fields = TeenView::class.java.declaredFields.map { it.name }.filter { !it.startsWith("$") }.toSet()
        assertEquals(setOf("cards", "seen", "stake", "pot", "live", "seenOthers", "style", "skill", "round", "canShow", "canSide", "luck"), fields)
        // A blind computer's view holds no cards at all.
        val s = t.deal(t.new(6, false, 5)); assertTrue(t.view(s, 1).cards.isEmpty())
        // Whole hands with computers in every seat always end, within the pot limit, and chips add up.
        var g = t.new(6, true, 7); var hands = 0
        repeat(400) {
            g = t.deal(g); val total = g.seats.sumOf { it.chips } + g.pot; var steps = 0
            while (g.playing && steps++ < 500) { g = if (g.ask >= 0) t.answer(g, steps % 2 == 0) else if (g.toAct == 0) t.play(g, t.decide(t.view(g, 0)).let { if (it == 5) 1 else it }).let { if (!g.you.seen) t.see(it) else it } else t.bot(g) }
            assertFalse(g.playing, "hand $it did not end"); assertEquals(total, g.seats.sumOf { it.chips }); assertTrue(g.pot <= t.POT_LIMIT + t.MAX_STAKE * 2 * g.seats.size); hands++
        }
        assertEquals(400, hands)
        assertEquals(g, GameSaveJson.decodeFromString(TeenState.serializer(), GameSaveJson.encodeToString(TeenState.serializer(), g)))
        // Levels: a player who sees and follows the hint reaches the goal.
        for (lv in listOf(1, 8)) { var p = t.new(lv, false, lv * 11L); var n = 0
            while (!t.reached(p) && n < 3000) { p = t.deal(p); n++; var k = 0; while (p.playing && k++ < 400) p = when { p.ask >= 0 -> t.answer(p, true); p.toAct == 0 -> { if (!p.you.seen) p = t.see(p); val m = t.advice(p).second; t.play(p, m) }; else -> t.bot(p) } }
            assertTrue(t.reached(p), "level $lv"); println("level $lv goal ${t.goal(lv)}: $n hands, ${p.loans} loans") }
    }

    private val game = GameCatalog500.byId("teen_patti_classic")!!
    private fun json(s: TeenState) = GameSaveJson.encodeToString(TeenState.serializer(), s)
    private fun yourTurn(level: Int, seen: Boolean): TeenState { for (seed in 1L..500L) { var s = t.deal(t.new(level, false, seed)); var k = 0; while (s.playing && s.toAct != 0 && k++ < 60) s = t.bot(s); if (s.playing && s.toAct == 0 && t.live(s) >= 3) return if (seen) t.see(s) else s }; error("none") }

    @Test fun pictures() {
        GameScreen("teen", game, false).use { it.wait(900); it.shot("start") }
        val blind = yourTurn(3, false)
        GameScreen("teen", game, false, level = 3, save = json(blind)).use { it.wait(1200); it.shot("blind"); it.tap(.13f, .95f); it.wait(700); it.shot("seen"); it.tap(.63f, .95f); it.wait(900); it.shot("hint") }
        var end = yourTurn(6, true); while (end.playing) end = if (end.toAct == 0) (if (t.canShow(end)) t.show(end) else t.call(end)) else if (end.ask >= 0) t.answer(end, true) else t.bot(end)
        GameScreen("teen", game, true, level = 6, save = json(end)).use { it.wait(1500); it.shot("result") }
        GameScreen("teen", game, false, 1280, 800, 1f, endless = true, save = json(yourTurn(3, true).copy(endless = true))).use { it.wait(1200); it.shot("desk") }
        GameScreen("teen", game, true, 2340, 1080, 2.75f, level = 6, save = json(yourTurn(6, true))).use { it.wait(1200); it.shot("side") }
        GameScreen("teen", game, false, 720, 1280, 2.1f, level = 6, save = json(yourTurn(6, true))).use { it.wait(1200); it.shot("small") }
        GameScreen("teen", game, false, guide = true).use { g -> g.wait(2200); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
