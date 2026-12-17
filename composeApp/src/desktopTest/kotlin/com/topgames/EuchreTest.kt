package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.test.*

val EuchreEntry: VaultGame get() = GameCatalog500.byId("classic_spades_4p")!!.copy(id = "euchre_trump", title = "Euchre", subtitle = "Order up trumps, mind the bowers, reach ten")

class EuchreTest {
    private fun l(s: String) = Cards.list(s)

    @Test fun bowersAndTricks() {
        val h = 1 // hearts are trumps
        assertTrue(Euchre.isRight(Cards.of("JH"), h)); assertTrue(Euchre.isLeft(Cards.of("JD"), h)); assertEquals(h, Euchre.suitOf(Cards.of("JD"), h))
        // Right beats left beats ace of trumps; any trump beats the ace led.
        assertEquals(1, Euchre.taker(l("AH JH JD 9H"), h)); assertEquals(2, Euchre.taker(l("AC KC JD QC"), h)); assertEquals(0, Euchre.taker(l("AS KS QS 9C"), h))
        // The left bower must follow a trump lead, and cannot follow its own printed suit.
        assertEquals(l("JD"), Euchre.follow(l("JD AD 9C"), l("9H"), h)); assertEquals(l("AD"), Euchre.follow(l("JD AD 9C"), l("KD"), h))
        assertEquals(l("JD AD 9C"), Euchre.follow(l("JD AD 9C"), l("KS"), h))
        // Points.
        assertEquals(1 to 0, Euchre.points(3, false)); assertEquals(2 to 0, Euchre.points(5, false)); assertEquals(4 to 0, Euchre.points(5, true)); assertEquals(0 to 2, Euchre.points(2, true))
    }

    @Test fun orderNameAndAlone() {
        var s = Euchre.deal(Euchre.new(3, luck = 9)); assertEquals(EuchrePhase.ORDER, s.phase); assertEquals(20, s.hands.sumOf { it.size }); assertEquals((s.dealer + 1) % 4, s.turn)
        repeat(4) { s = Euchre.order(s, false) }; assertEquals(EuchrePhase.NAME, s.phase)
        assertSame(s, Euchre.name(s, s.up!!.suit)); repeat(3) { s = Euchre.name(s, null) }; assertTrue(Euchre.mustName(s)); assertSame(s, Euchre.name(s, null), "the dealer must name a suit")
        s = Euchre.name(s, (s.up!!.suit + 1) % 4); assertEquals(EuchrePhase.PLAY, s.phase); assertEquals(s.dealer, s.maker)

        var t = Euchre.deal(Euchre.new(3, luck = 21)); val dealer = t.dealer; t = Euchre.order(t, true)
        assertEquals(EuchrePhase.DISCARD, t.phase); assertEquals(6, t.hands[dealer].size); t = Euchre.discard(t, t.hands[dealer].first()); assertEquals(5, t.hands[dealer].size); assertEquals(EuchrePhase.PLAY, t.phase)

        var a = Euchre.deal(Euchre.new(3, luck = 33)); a = Euchre.order(a, true, alone = true); if (a.phase == EuchrePhase.DISCARD) a = Euchre.discard(a, a.hands[a.dealer].first())
        val out = Euchre.out(a); assertEquals(Euchre.partner(a.maker), out); var k = 0
        while (a.phase == EuchrePhase.PLAY) { assertNotEquals(out, a.turn); a = Euchre.play(a, Euchre.legal(a).first()); assertTrue(++k < 30) }
        assertEquals(15, a.cards.size); assertEquals(5, a.tricks.sum())
    }

    @Test fun computersNeverPeek() {
        val fields = EuchreView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "up", "dealer", "trump", "maker", "alone", "played", "trick", "trickSeats", "tricks", "legal", "scores"), fields)
    }

    private fun game(seed: Long, mine: Float, theirs: Float): EuchreState {
        var s = Euchre.deal(Euchre.new(5, false, seed)); var k = 0; var hands = 0
        while (!Euchre.gameOver(s)) {
            s = if (s.phase == EuchrePhase.OVER) { hands++; Euchre.deal(s) } else EuchreBot.act(s, if (Euchre.team(s.turn) == 0) mine else theirs, CardRandom(s.step * 13L + seed))
            assertTrue(++k < 5000); val all = s.hands.flatten() + s.cards; assertEquals(all.size, all.toSet().size); assertTrue(all.size <= 21)
        }
        assertTrue(hands < 60); return s
    }

    @Test fun gamesEndAndSkillCounts() {
        val n = 40
        val good = (1L..n).count { Euchre.youWon(game(it * 7, .95f, .15f)) }; println("# euchre: a good team beats level 1 in $good of $n")
        assertTrue(good > n * .6f)
    }

    private val g = EuchreEntry
    private fun json(s: EuchreState) = GameSaveJson.encodeToString(EuchreState.serializer(), s)
    private fun later(seed: Long, test: (EuchreState) -> Boolean): EuchreState {
        for (q in 0..300) { var s = Euchre.deal(Euchre.new(4, false, seed + q)).copy(scores = listOf(4, 6)); var k = 0
            while (!Euchre.gameOver(s) && k++ < 200) { if (test(s)) return s; s = if (s.phase == EuchrePhase.OVER) Euchre.deal(s) else EuchreBot.act(s, .7f, CardRandom(s.step * 3L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.phase == EuchrePhase.PLAY && it.cards.size == 6 }; assertEquals(s, GameSaveJson.decodeFromString(EuchreState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("euchre", g, false).use { it.wait(900); it.shot("setup"); it.duelTapText("Deal"); it.wait(400); it.shot("deal"); it.wait(2600); it.shot("order") }
        GameScreen("euchre", g, false, level = 4, save = json(later(3) { it.phase == EuchrePhase.ORDER && it.turn == 0 })).use { it.wait(1200); it.shot("order_pad"); it.tap(.13f, .955f); it.wait(500); it.shot("order_hint") }
        GameScreen("euchre", g, false, level = 4, save = json(later(5) { it.phase == EuchrePhase.NAME && it.turn == 0 })).use { it.wait(1200); it.shot("name_pad") }
        val play = later(6) { it.phase == EuchrePhase.PLAY && it.turn == 0 && Euchre.trick(it).size == 2 }
        GameScreen("euchre", g, false, level = 4, save = json(play)).use { it.wait(1200); it.shot("play"); it.tap(.13f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("euchre", g, true, level = 4, save = json(play.copy(showMoves = true))).use { it.wait(1200); it.shot("moves_dark") }
        GameScreen("euchre", g, false, level = 4, save = json(later(8) { it.phase == EuchrePhase.PLAY && it.alone && it.turn == 0 })).use { it.wait(1200); it.shot("alone") }
        GameScreen("euchre", g, false, level = 4, save = json(later(9) { it.phase == EuchrePhase.OVER })).use { it.wait(1400); it.shot("panel") }
        GameScreen("euchre", g, false, 1280, 800, 1f, endless = true, save = json(play.copy(endless = true, level = 1))).use { it.wait(1200); it.shot("desk") }
        GameScreen("euchre", g, true, 2340, 1080, 2.75f, level = 4, save = json(play)).use { it.wait(1200); it.shot("side") }
        GameScreen("euchre", g, false, 720, 1280, 2.1f, level = 4, save = json(play)).use { it.wait(1200); it.shot("small") }
        GameScreen("euchre", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2400); s.shot("guide$i") } }
    }

    @Test fun friends() = GameScreen("euchre", g, false).use { s ->
        s.store.setFriends(g.id, true); s.wait(900); s.duelTapText("Deal"); s.wait(3200); s.shot("friends_pass")
        runCatching { s.duelTapText("Show my cards") }; s.wait(900); s.shot("friends_hand")
    }
}
