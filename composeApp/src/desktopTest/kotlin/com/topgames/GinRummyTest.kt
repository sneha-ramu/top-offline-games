package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class GinRummyTest {
    private val g = Gin
    private fun l(s: String) = Cards.list(s)
    /** A table where you hold [mine] and it is your turn to throw a card away. */
    private fun at(mine: String, theirs: String, top: String = "2D", phase: GinPhase = GinPhase.DISCARD): GinState {
        val a = l(mine); val b = l(theirs); val p = l(top); val rest = Cards.deck().filter { it !in a && it !in b && it !in p }
        return GinState(1, luck = 5, hands = listOf(a, b), pile = p, stock = rest, turn = 0, phase = phase)
    }

    @Test fun melds() {
        assertTrue(g.isRun(l("4H 5H 6H"))); assertFalse(g.isRun(l("QS KS AS"))); assertTrue(g.isRun(l("AS 2S 3S"))); assertTrue(g.isSet(l("7S 7H 7D 7C"))); assertFalse(g.isMeld(l("7S 7H")))
        val b = g.best(l("AS 2S 3S 7D 7H 7C JH QH KH 4C")); assertEquals(4, b.count); assertEquals(3, b.melds.size); assertEquals(l("4C"), b.dead)
        // A card in a set and a run at once goes where it saves most.
        val c = g.best(l("5H 6H 7H 7S 7D 2C 9C KD QS 3D")); assertEquals(g.count(l("5H 6H 2C 9C KD QS 3D")), c.count); assertTrue(g.isSet(c.melds.single()))
        assertEquals(0, g.deadwood(l("AS 2S 3S 4S 9D 9H 9C JH QH KH")))
        // Four of a kind may give one away to a run.
        val d = g.best(l("8S 8H 8D 8C 9C TC")); assertEquals(0, d.count)
        assertEquals(10, g.value(Cards.of("KS"))); assertEquals(1, g.value(Cards.of("AH")))
    }

    @Test fun drawThrowAndKnock() {
        var s = at("AS 2S 3S 7D 7H 7C JH QH KH 4C", "2C 5D 8S 9S TD JD QC KC 3H 6H", "9H", GinPhase.DRAW)
        s = g.draw(s, true); assertEquals(GinPhase.DISCARD, s.phase); assertEquals(Cards.of("9H"), s.drawn); assertEquals(l("9H"), s.took[0])
        assertFalse(g.mayDiscard(s, Cards.of("9H")), "the card just taken from the pile can't go back")
        assertTrue(g.mayKnock(s, Cards.of("4C")))
        assertEquals(Cards.of("9H"), g.knockCard(s.copy(fromPile = false)))
        // Knock with the 9: 4 points against the other player's deadwood.
        val k = g.knock(s, Cards.of("4C")); assertEquals(GinPhase.OVER, k.phase); val show = k.show!!; assertEquals(0, show.knocker)
        assertEquals(9, show.count[0]); assertTrue(show.winner == 0 && show.kind == 0); assertEquals(show.count[1] - 9, show.gained); assertEquals(show.gained, k.points[0])
        // Gin: no deadwood at all.
        val gin = g.knock(at("AS 2S 3S 4S 7D 7H 7C JH QH KH 4C", "2C 5D 8S 9S TD JD QC KC 3H 6H"), Cards.of("4C")); assertEquals(1, gin.show!!.kind); assertEquals(Gin.GIN_BONUS + gin.show!!.count[1], gin.show!!.gained)
        // Undercut: the defender has less deadwood than the knocker.
        val under = g.knock(at("AS 2S 3S 7D 7H 7C 9H TH JH 4C 5D", "8S 8H 8D 2D 3D 4D TC JC QC AH"), Cards.of("5D"))
        assertEquals(2, under.show!!.kind); assertEquals(1, under.show!!.winner); assertEquals(Gin.UNDERCUT + under.show!!.count[0] - under.show!!.count[1], under.show!!.gained)
        // Layoff: the defender's jack of spades goes on the knocker's run.
        val lay = g.knock(at("8S 9S TS 4H 4D 4C AC 2C 3C 5H KD", "JS 2D 7C 9D QH QC 6H 3S 5C KH"), Cards.of("KD")); assertTrue(Cards.of("JS") in lay.show!!.laid); assertTrue(lay.show!!.melds[0].any { Cards.of("JS") in it })
        // No knock over ten points.
        assertFalse(g.mayKnock(at("AS 2S 3S 7D 7H JC JH QH KH 4C 9D", "2C"), Cards.of("9D")))
    }

    @Test fun stockRunsOut() {
        var s = at("AS 3S 5S 7D 9H JC KH 2C 4C 6C 8C", "2D 4D 6D 8D TD QD 3H 5H 7H 9S"); s = s.copy(stock = s.stock.take(2))
        val d = g.discard(s, Cards.of("KH")); assertEquals(GinPhase.OVER, d.phase); assertEquals(3, d.show!!.kind); assertEquals(listOf(0, 0), d.points)
    }

    @Test fun computerNeverPeeks() {
        val fields = GinView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet(); assertEquals(setOf("mine", "pile", "stock", "theyTook", "theyThrew", "drawn", "fromPile"), fields)
        val s = g.new(3, luck = 9); val v = GinBot.view(s, 1); assertEquals(s.hands[1], v.mine); assertEquals(s.stock.size, v.stock)
    }

    /** Whole games between two computers always end, and no card is ever lost or doubled. */
    @Test fun gamesEnd() {
        var hands = 0; var dead = 0
        for (seed in 1..150) {
            var s = g.new(1, false, seed * 7919L); var n = 0
            while (!g.gameOver(s)) {
                s = if (s.phase == GinPhase.OVER) g.deal(s) else GinBot.act(s, if (s.turn == 0) .9f else .3f, CardRandom(s.step * 31L + seed))
                assertEquals(52, (s.hands.flatten() + s.stock + s.pile).toSet().size); assertTrue(++n < 4000, "seed $seed")
                if (s.phase == GinPhase.OVER) { hands++; if (s.show!!.kind == 3) dead++ }
            }
        }
        println("# $hands hands, $dead with no winner"); assertTrue(dead * 3 < hands)
    }

    /** Somebody who follows the hints wins the first levels easily; later computers are stronger but can be beaten. */
    @Test fun levels() {
        val rates = HashMap<Int, Int>()
        for (level in listOf(1, 3, 8, 20)) {
            val wins = (1..120).count { seed -> var s = g.new(level, false, seed * 104729L + level); var n = 0
                while (!g.gameOver(s) && n++ < 3000) s = if (s.phase == GinPhase.OVER) g.deal(s) else GinBot.act(s, if (s.turn == 0) 1f else GinBot.skill(level), CardRandom(s.step * 17L + seed))
                g.youWon(s) }
            rates[level] = wins; println("# level $level: hint player wins $wins of 120")
        }
        assertTrue(rates[1]!! > 85); assertTrue(rates[20]!! > 35); assertTrue(rates[1]!! > rates[20]!!)
    }

    private val game = GameCatalog500.byId("gin_rummy_classic")!!
    private fun json(s: GinState) = GameSaveJson.encodeToString(GinState.serializer(), s)
    private fun later(seed: Long, level: Int = 1, endless: Boolean = false, test: (GinState) -> Boolean): GinState {
        for (q in 0..3000) { var s = g.new(level, endless, seed + q); var n = 0; while (s.phase != GinPhase.OVER && n++ < 400) { if (test(s)) return s; s = GinBot.act(s, .7f, CardRandom(s.step * 13L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(3) { it.step > 12 && it.turn == 0 }; assertEquals(s, GameSaveJson.decodeFromString(GinState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("gin", game, false).use { it.wait(400); it.shot("deal"); it.wait(2200); it.shot("start") }
        val mid = later(5) { it.turn == 0 && it.phase == GinPhase.DRAW && it.step > 10 && g.best(it.hands[0]).melds.size >= 2 }
        GameScreen("gin", game, false, save = json(mid)).use { it.wait(900); it.shot("mid"); it.tap(.62f, .44f); it.wait(900); it.shot("drew"); it.tap(.38f, .955f); it.wait(600); it.shot("hint") }
        val knock = later(40) { it.turn == 0 && it.phase == GinPhase.DISCARD && g.knockCard(it) != null }
        GameScreen("gin", game, true, save = json(knock)).use { it.wait(900); it.shot("canknock"); it.tap(.38f, .955f); it.wait(400); it.shot("knockhint"); it.tap(.16f, .955f); it.wait(1400); it.shot("knocked"); it.wait(2200); it.shot("panel") }
        GameScreen("gin", game, false, 1280, 800, 1f, endless = true, save = json(later(7, endless = true) { it.turn == 0 && it.phase == GinPhase.DISCARD && it.step > 10 })).use { it.wait(900); it.shot("desk") }
        GameScreen("gin", game, true, 2340, 1080, 2.75f, save = json(later(9) { it.turn == 0 && it.phase == GinPhase.DRAW && it.step > 10 })).use { it.wait(900); it.shot("side") }
        GameScreen("gin", game, false, 720, 1280, 2.1f, save = json(later(11) { it.turn == 0 && it.phase == GinPhase.DISCARD })).use { it.wait(900); it.shot("small") }
        GameScreen("gin", game, false, guide = true).use { gs -> gs.wait(2000); gs.shot("guide1"); for (i in 2..4) { gs.tap(.65f, .755f); gs.wait(2200); gs.shot("guide$i") } }
    }
}
