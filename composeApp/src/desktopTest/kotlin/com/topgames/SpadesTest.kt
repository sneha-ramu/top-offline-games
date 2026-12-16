package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SpadesTest {
    private fun l(s: String) = Cards.list(s)

    @Test fun tricksAndFollowing() {
        assertEquals(1, ParlourTricks.taker(l("4H AH 2S 3H").take(2), 0)); assertEquals(2, ParlourTricks.taker(l("4H AH 2S 3H"), 0)); assertEquals(1, ParlourTricks.taker(l("4H KH 2D QH"), 0))
        var s = Spades.deal(Spades.choose(Spades.new(3, luck = 9), true)); assertEquals(250, s.goal); assertEquals(SpadesPhase.BID, s.phase); assertEquals(52, s.hands.flatten().toSet().size)
        while (s.phase == SpadesPhase.BID) s = Spades.bid(s, 3); assertEquals(SpadesPhase.PLAY, s.phase); assertEquals((s.dealer + 1) % 4, s.turn)
        // Spades may not be led before they are broken, unless that is all you hold.
        assertTrue(Spades.legal(s).none { it.suit == 0 } || s.hands[s.turn].all { it.suit == 0 })
        val lead = Spades.legal(s).first(); s = Spades.play(s, lead); val p = s.turn; val follow = Spades.legal(s)
        if (s.hands[p].any { it.suit == lead.suit }) assertTrue(follow.all { it.suit == lead.suit }) else assertEquals(s.hands[p].toSet(), follow.toSet())
        val before = s; assertSame(before, Spades.play(before, before.hands[(p + 1) % 4].first()))
    }

    @Test fun scoring() {
        // Bid 4 and 3, took 5 and 3: 70 points and one bag.
        assertEquals(71 to 1, Spades.teamScore(listOf(4, 2, 3, 2), listOf(5, 2, 3, 3), 0, 0))
        // Set: 7 bid, 6 taken.
        assertEquals(-70 to 0, Spades.teamScore(listOf(4, 2, 3, 2), listOf(3, 4, 3, 3), 0, 0))
        // Nil made and partner made 4 of 4.
        assertEquals(140 to 0, Spades.teamScore(listOf(0, 3, 4, 3), listOf(0, 5, 4, 4), 0, 0))
        // Nil broken: the nil player's tricks are bags.
        assertEquals(-60 to 4, Spades.teamScore(listOf(0, 3, 4, 3), listOf(2, 3, 4, 4), 0, 2))
        // The tenth bag costs a hundred.
        assertEquals(30 + 2 - 100 to 1, Spades.teamScore(listOf(1, 3, 2, 3), listOf(2, 3, 3, 5), 0, 9))
    }

    @Test fun computersNeverPeek() {
        val fields = SpadesView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "bids", "won", "played", "trick", "trickSeats", "voids", "broken", "legal", "bags", "scores", "goal"), fields)
    }

    private fun game(level: Int, seed: Long, mine: Float, theirs: Float): SpadesState {
        var s = Spades.deal(Spades.new(level, false, seed)); var k = 0
        while (!Spades.gameOver(s)) { s = if (s.phase == SpadesPhase.OVER) Spades.deal(s) else SpadesBot.act(s, if (s.turn % 2 == 0) mine else theirs, CardRandom(s.step * 7L + seed)); assertTrue(++k < 40_000) }
        return s
    }

    @Test fun gamesEnd() {
        var nils = 0; var sets = 0; var hands = 0
        for (seed in 1L..40L) { var s = Spades.deal(Spades.new(5, false, seed)); var k = 0
            while (!Spades.gameOver(s)) { if (s.phase == SpadesPhase.OVER) { hands++; if (s.gained.any { it < 0 }) sets++; s = Spades.deal(s) } else { s = SpadesBot.act(s, .7f, CardRandom(s.step * 3L + seed)); if (s.phase == SpadesPhase.PLAY && s.cards.isEmpty()) nils += s.bids.count { it == 0 } }
                assertEquals(52, (s.hands.flatten() + s.cards).toSet().size); assertTrue(++k < 40_000) }
        }
        println("# spades: $hands hands, $sets with a team set, $nils nil bids")
        assertTrue(sets < hands * .6f, "bids should be made more often than not")
    }

    @Test fun levels() {
        val n = 30; for (level in listOf(1, 4, 12)) { val w = (1L..n).count { Spades.youWon(game(level, it * 977L, .95f, SpadesBot.skill(level))) }; println("# level $level: a good team wins $w of $n"); if (level == 1) assertTrue(w > n * .6f) }
        val even = (1L..n).count { Spades.youWon(game(8, it * 31L, .9f, .9f)) }; println("# equal teams: $even of $n")
    }

    private val g = GameCatalog500.byId("classic_spades_4p")!!
    private fun json(s: SpadesState) = GameSaveJson.encodeToString(SpadesState.serializer(), s)
    private fun later(seed: Long, test: (SpadesState) -> Boolean): SpadesState {
        for (q in 0..500) { var s = Spades.deal(Spades.new(4, false, seed + q)); var k = 0; while (s.phase != SpadesPhase.OVER && k++ < 300) { if (test(s)) return s; s = SpadesBot.act(s, .7f, CardRandom(s.step * 5L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.cards.size == 17 }; assertEquals(s, GameSaveJson.decodeFromString(SpadesState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("spades", g, false).use { it.wait(900); it.shot("setup"); it.tap(.5f, .58f); it.wait(600); it.shot("deal"); it.wait(2600); it.shot("bid") }
        val play = later(3) { it.phase == SpadesPhase.PLAY && it.turn == 0 && it.cards.size % 4 == 2 && it.cards.size > 12 }
        GameScreen("spades", g, false, level = 4, save = json(play)).use { it.wait(900); it.shot("play"); it.tap(.17f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("spades", g, true, level = 4, save = json(later(8) { it.phase == SpadesPhase.PLAY && it.turn == 0 && it.cards.size == 24 })).use { it.wait(900); it.shot("lead") }
        val end = later(5) { it.cards.size == 51 && it.turn != 0 }
        GameScreen("spades", g, false, level = 4, save = json(end)).use { it.wait(4200); it.shot("panel") }
        GameScreen("spades", g, false, 1280, 800, 1f, endless = true, save = json(later(6) { it.phase == SpadesPhase.PLAY && it.turn == 0 && it.cards.size == 6 }.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("spades", g, true, 2340, 1080, 2.75f, level = 4, save = json(later(7) { it.phase == SpadesPhase.PLAY && it.turn == 0 && it.cards.size == 10 })).use { it.wait(900); it.shot("side") }
        GameScreen("spades", g, false, 720, 1280, 2.1f, level = 4, save = json(later(9) { it.phase == SpadesPhase.BID && it.turn == 0 })).use { it.wait(900); it.shot("small") }
        GameScreen("spades", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2200); s.shot("guide$i") } }
    }
}
