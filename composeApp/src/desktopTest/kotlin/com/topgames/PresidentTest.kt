package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.test.*

val PresidentEntry: VaultGame get() = GameCatalog500.byId("classic_spades_4p")!!.copy(id = "president_scum", title = "President", subtitle = "Shed your cards first and rule the table")

class PresidentTest {
    private fun l(s: String) = Cards.list(s)
    private fun withPile(pile: List<List<Card>>, hand: String) = President.deal(President.new(3, luck = 1)).let { s -> s.copy(phase = PresidentPhase.PLAY, turn = 0, pile = pile, pileBy = pile.map { 1 }, lastBy = if (pile.isEmpty()) -1 else 1, hands = listOf(l(hand)) + s.hands.drop(1)) }

    @Test fun beatingThePile() {
        assertTrue(President.power(Cards.of("2C")) > President.power(Cards.of("AS"))); assertTrue(President.power(Cards.of("AS")) > President.power(Cards.of("KS")))
        val s = withPile(listOf(l("9C 9D")), "TH TS 4C 2H 9H")
        assertNull(President.why(s, l("TH TS"))); assertEquals("Play a pair", President.why(s, l("2H"))); assertNotNull(President.why(s, l("TH 4C"))); assertNotNull(President.why(s, l("9H")))
        assertEquals(setOf(Cards.of("TH"), Cards.of("TS")), President.playable(s))
        val lead = withPile(emptyList(), "TH TS 4C"); assertNull(President.why(lead, l("TH TS"))); assertNull(President.why(lead, l("4C"))); assertSame(lead, President.pass(lead), "the leader may not pass")
    }

    @Test fun passingClearsThePile() {
        var s = President.deal(President.new(3, luck = 7)); val first = s.turn; assertTrue(Cards.of("3C") in s.hands[first])
        s = President.play(s, listOf(s.hands[first].first())); repeat(3) { s = President.pass(s) }
        assertTrue(s.pile.isEmpty()); assertEquals(first, s.turn); assertEquals(1, s.cleared)
    }

    @Test fun titlesAndSwaps() {
        var s = President.deal(President.new(3, luck = 11)); var k = 0
        while (s.phase != PresidentPhase.OVER) { s = PresidentBot.act(s, .7f, CardRandom(k.toLong())); assertTrue(++k < 2000) }
        assertEquals(setOf(0, 1, 2, 3), s.titles.toSet()); assertEquals(6, s.totals.sum())
        val scum = s.titles.indexOf(3); val pres = s.titles.indexOf(0)
        val t = President.deal(s); assertEquals(PresidentPhase.SWAP, t.phase); assertEquals(11, t.hands[scum].size); assertEquals(15, t.hands[pres].size); assertEquals(2, t.owe[pres])
        // The Scum's two best went over.
        assertTrue(t.given[scum].all { c -> t.hands[scum].all { President.power(it) <= President.power(c) } })
        var u = President.giveBack(t, pres, t.hands[pres].take(2)); u = President.giveBack(u, u.titles.indexOf(1), u.hands[u.titles.indexOf(1)].take(1))
        assertEquals(PresidentPhase.PLAY, u.phase); assertTrue(u.hands.all { it.size == 13 }); assertEquals(scum, u.turn)
    }

    @Test fun computersNeverPeek() {
        val fields = PresidentView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "pile", "lastBy", "counts", "gone", "titles", "plays", "owe"), fields)
    }

    private fun game(seed: Long, mine: Float, theirs: Float): PresidentState {
        var s = President.deal(President.new(4, false, seed)); var k = 0
        while (!President.gameOver(s)) { s = if (s.phase == PresidentPhase.OVER) President.deal(s) else PresidentBot.act(s, if (s.turn == 0) mine else theirs, CardRandom(s.step * 13L + seed)); assertTrue(++k < 6000)
            assertEquals(52, s.hands.sumOf { it.size } + Cards.deck().count { c -> s.hands.none { c in it } }) }
        return s
    }

    @Test fun gamesEndAndSkillCounts() {
        val n = 40
        val good = (1L..n).count { President.youWon(game(it * 5, .95f, .15f)) }; println("# president: a good player beats level 1 in $good of $n")
        assertTrue(good > n * .33f, "a good player should clearly beat chance, about one in four")
    }

    private val g = PresidentEntry
    private fun json(s: PresidentState) = GameSaveJson.encodeToString(PresidentState.serializer(), s)
    private fun later(seed: Long, test: (PresidentState) -> Boolean): PresidentState {
        for (q in 0..300) { var s = President.deal(President.new(4, false, seed + q)); var k = 0
            while (!President.gameOver(s) && k++ < 400) { if (test(s)) return s; s = if (s.phase == PresidentPhase.OVER) President.deal(s) else PresidentBot.act(s, .7f, CardRandom(s.step * 3L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.phase == PresidentPhase.PLAY && it.pile.size == 2 }; assertEquals(s, GameSaveJson.decodeFromString(PresidentState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("president", g, false).use { it.wait(900); it.shot("setup"); it.duelTapText("Deal"); it.wait(500); it.shot("deal"); it.wait(2600); it.shot("lead") }
        val beat = later(3) { it.phase == PresidentPhase.PLAY && it.turn == 0 && it.pile.size >= 2 && President.top(it)!!.size == 2 && President.plays(it, 0).isNotEmpty() }
        GameScreen("president", g, false, level = 4, save = json(beat)).use { it.wait(1200); it.shot("beat"); it.tap(.13f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("president", g, true, level = 4, save = json(beat.copy(showMoves = true))).use { it.wait(1200); it.shot("moves_dark") }
        GameScreen("president", g, false, level = 4, save = json(later(5) { it.phase == PresidentPhase.SWAP && it.turn == 0 })).use { it.wait(1200); it.shot("swap") }
        GameScreen("president", g, false, level = 4, save = json(later(6) { it.phase == PresidentPhase.OVER && it.round < it.rounds })).use { it.wait(2600); it.shot("panel") }
        GameScreen("president", g, false, 1280, 800, 1f, endless = true, save = json(beat.copy(endless = true, level = 1))).use { it.wait(1200); it.shot("desk") }
        GameScreen("president", g, true, 2340, 1080, 2.75f, level = 4, save = json(beat)).use { it.wait(1200); it.shot("side") }
        GameScreen("president", g, false, 720, 1280, 2.1f, level = 4, save = json(beat)).use { it.wait(1200); it.shot("small") }
        GameScreen("president", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2400); s.shot("guide$i") } }
    }

    @Test fun friends() = GameScreen("president", g, false).use { s ->
        s.store.setFriends(g.id, true); s.wait(900); s.duelTapText("Deal"); s.wait(3400); s.shot("friends_pass")
        runCatching { s.duelTapText("Show my cards") }; s.wait(900); s.shot("friends_hand")
    }
}
