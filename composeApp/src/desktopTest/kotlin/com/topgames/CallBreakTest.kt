package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.test.*

val CallBreakEntry: VaultGame get() = GameCatalog500.byId("classic_spades_4p")!!.copy(id = "call_break", title = "Call Break", subtitle = "Call your tricks; spades always trump")

class CallBreakTest {
    private fun l(s: String) = Cards.list(s)

    @Test fun followBeatAndTrump() {
        // Follow suit, and go higher than the best card of the suit when you can.
        assertEquals(l("KH AH").toSet(), CallBreak.allowed(l("4H KH AH 2S 9C"), l("QH")).toSet())
        // Nothing higher: any card of the suit.
        assertEquals(l("4H 3H").toSet(), CallBreak.allowed(l("4H 3H 2S 9C"), l("QH")).toSet())
        // Someone has trumped: any card of the suit led will do.
        assertEquals(l("4H KH").toSet(), CallBreak.allowed(l("4H KH 9C AS"), l("QH 5S")).toSet())
        // None of the suit: a spade is a must.
        assertEquals(l("2S 9S").toSet(), CallBreak.allowed(l("2S 9S 9C 4D"), l("QH")).toSet())
        // A spade already played: beat it if you can.
        assertEquals(l("9S").toSet(), CallBreak.allowed(l("2S 9S 9C 4D"), l("QH 5S")).toSet())
        // Cannot beat it: any card.
        assertEquals(l("2S 3S 9C 4D").toSet(), CallBreak.allowed(l("2S 3S 9C 4D"), l("QH 5S")).toSet())
        // No spades and none of the suit: anything.
        assertEquals(l("9C 4D").toSet(), CallBreak.allowed(l("9C 4D"), l("QH")).toSet())
        // Leading: any card, spades too.
        assertEquals(4, CallBreak.allowed(l("2S 3S 9C 4D"), emptyList()).size)
        assertEquals(3, ParlourTricks.taker(l("QH AH KH 2S"), 0)); assertEquals(1, ParlourTricks.taker(l("QH AH KH 2C"), 0))
    }

    @Test fun dealCallAndPlay() {
        var s = CallBreak.deal(CallBreak.new(2, luck = 9)); assertEquals(CallBreakPhase.BID, s.phase); assertEquals(52, s.hands.flatten().toSet().size); assertEquals(1, s.round)
        assertSame(s, CallBreak.call(s, 0)); assertSame(s, CallBreak.call(s, 9))
        while (s.phase == CallBreakPhase.BID) s = CallBreak.call(s, 2); assertEquals(CallBreakPhase.PLAY, s.phase); assertEquals((s.dealer + 1) % 4, s.turn)
        val lead = s.hands[s.turn].first(); s = CallBreak.play(s, lead); val p = s.turn
        val wrong = s.hands[p].firstOrNull { it !in CallBreak.legal(s) }
        if (wrong != null) { assertSame(s, CallBreak.play(s, wrong)); assertNotNull(CallBreak.why(s, wrong)) }
        CallBreak.legal(s).forEach { assertNull(CallBreak.why(s, it)) }
    }

    @Test fun scoring() {
        assertEquals(32, CallBreak.points(3, 5)); assertEquals(30, CallBreak.points(3, 3)); assertEquals(-30, CallBreak.points(3, 2)); assertEquals(-80, CallBreak.points(8, 0))
        assertEquals("3.2", com.topgames.ui.games.loungeTenths(32)); assertEquals("-3", com.topgames.ui.games.loungeTenths(-30)); assertEquals("0.1", com.topgames.ui.games.loungeTenths(1))
    }

    @Test fun computersNeverPeek() {
        val fields = CallBreakView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "bids", "won", "played", "trick", "trickSeats", "voids", "legal"), fields)
    }

    private fun game(level: Int, seed: Long, mine: Float, theirs: Float): CallBreakState {
        var s = CallBreak.deal(CallBreak.new(level, false, seed)); var k = 0
        while (!CallBreak.gameOver(s)) { s = if (s.phase == CallBreakPhase.OVER) CallBreak.deal(s) else CallBreakBot.act(s, if (s.turn == 0) mine else theirs, CardRandom(s.step * 7L + seed)); assertTrue(++k < 5_000) }
        return s
    }

    @Test fun gamesEndAndCallsAreMade() {
        var made = 0; var calls = 0
        for (seed in 1L..40L) { var s = CallBreak.deal(CallBreak.new(5, false, seed)); var k = 0
            while (!CallBreak.gameOver(s)) {
                if (s.phase == CallBreakPhase.OVER) { for (p in 0..3) { calls++; if (s.won[p] >= s.bids[p]) made++ }; s = CallBreak.deal(s) } else s = CallBreakBot.act(s, .75f, CardRandom(s.step * 3L + seed))
                assertEquals(52, (s.hands.flatten() + s.cards).toSet().size); assertTrue(++k < 5_000)
            }
            assertEquals(5, s.history.size); assertEquals(s.totals, (0..3).map { p -> s.history.sumOf { it[p] } })
        }
        println("# call break: $made of $calls calls made")
        assertTrue(made > calls * .5f, "careful computers should make most calls")
    }

    @Test fun levels() {
        val n = 40; for (level in listOf(1, 4, 12)) { val w = (1L..n).count { CallBreak.youWon(game(level, it * 977L, .95f, CallBreakBot.skill(level))) }; println("# level $level: a good player wins $w of $n"); if (level == 1) assertTrue(w > n * .4f, "level 1 should be clearly easier than chance (one in four)") else assertTrue(w > 2) }
    }

    private val g = CallBreakEntry
    private fun json(s: CallBreakState) = GameSaveJson.encodeToString(CallBreakState.serializer(), s)
    private fun later(seed: Long, friends: Boolean = false, test: (CallBreakState) -> Boolean): CallBreakState {
        for (q in 0..500) { var s = CallBreak.deal(CallBreak.new(4, false, seed + q, friends, 3)); var k = 0; while (s.phase != CallBreakPhase.OVER && k++ < 300) { if (test(s)) return s; s = CallBreakBot.act(s, .7f, CardRandom(s.step * 5L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.cards.size == 17 }; assertEquals(s, GameSaveJson.decodeFromString(CallBreakState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("callbreak", g, false).use { it.wait(900); it.shot("setup"); it.duelTapText("Deal"); it.wait(600); it.shot("deal"); it.wait(2600); it.shot("bid") }
        val play = later(3) { it.phase == CallBreakPhase.PLAY && it.turn == 0 && it.cards.size % 4 == 2 && it.cards.size > 12 }
        GameScreen("callbreak", g, false, level = 4, save = json(play)).use { it.wait(900); it.shot("play"); it.tap(.13f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("callbreak", g, false, level = 4, save = json(play.copy(showMoves = true))).use { it.wait(900); it.shot("moves") }
        GameScreen("callbreak", g, true, level = 4, save = json(later(8) { it.phase == CallBreakPhase.PLAY && it.turn == 0 && it.cards.size == 24 })).use { it.wait(900); it.shot("lead") }
        val end = later(5) { it.cards.size == 51 && it.turn != 0 }
        GameScreen("callbreak", g, false, level = 4, save = json(end)).use { it.wait(4200); it.shot("panel") }
        GameScreen("callbreak", g, false, 1280, 800, 1f, endless = true, save = json(later(6) { it.phase == CallBreakPhase.PLAY && it.turn == 0 && it.cards.size == 6 }.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("callbreak", g, true, 2340, 1080, 2.75f, level = 4, save = json(later(7) { it.phase == CallBreakPhase.PLAY && it.turn == 0 && it.cards.size == 10 })).use { it.wait(900); it.shot("side") }
        GameScreen("callbreak", g, false, 720, 1280, 2.1f, level = 4, save = json(later(9) { it.phase == CallBreakPhase.BID && it.turn == 0 })).use { it.wait(900); it.shot("small") }
        GameScreen("callbreak", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2200); s.shot("guide$i") } }
    }

    @Test fun friends() = GameScreen("callbreak", g, false).use { s ->
        s.store.setFriends(g.id, true); s.wait(900); s.shot("friends_setup"); s.duelTapText("Deal"); s.wait(3600); s.shot("friends_pass")
        runCatching { s.duelTapText("Show my cards") }; s.wait(900); s.shot("friends_hand")
    }
}
