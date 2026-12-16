package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class CrazyEightsTest {
    private fun l(s: String) = Cards.list(s)

    @Test fun rules() {
        var s = Eights.deal(Eights.seat(Eights.new(1, luck = 4), 3)); assertEquals(3, s.hands.size); assertTrue(s.hands.all { it.size == 5 }); assertNotEquals(8, Eights.top(s).rank); assertEquals(52, (s.hands.flatten() + s.stock + s.pile).toSet().size)
        assertEquals(7, Eights.deal(Eights.seat(Eights.new(1, luck = 4), 2)).hands[0].size)
        // Matching: suit, rank, or an eight.
        val t = s.copy(hands = listOf(l("7C 2H 8D KS"), s.hands[1], s.hands[2]), pile = listOf(Cards.of("7H")), suit = 1, turn = 0)
        assertEquals(l("7C 2H 8D").toSet(), Eights.playable(t).toSet()); assertSame(t, Eights.play(t, Cards.of("KS")))
        // An eight asks for a suit, and that suit is matched next.
        var e = Eights.play(t, Cards.of("8D")); assertEquals(EightsPhase.SUIT, e.phase); assertEquals(0, e.turn); e = Eights.call(e, 0); assertEquals(0, e.suit); assertEquals(1, e.turn)
        val after = e.copy(hands = listOf(e.hands[0], l("8S 2C"), e.hands[2])); assertEquals(listOf(Cards.of("8S")), Eights.playable(after))
        // Nothing fits: draw one at a time, and the suit drawn on is remembered.
        val stuck = t.copy(hands = listOf(l("KS 3D"), s.hands[1], s.hands[2])); assertTrue(Eights.mayDraw(stuck)); val d = Eights.draw(stuck); assertEquals(3, d.hands[0].size); assertEquals(0, d.turn); assertTrue(1 in d.lacks[0])
        // Going out scores what the others hold.
        val last = t.copy(hands = listOf(l("2H"), l("8S KD"), l("AC 5C"))); val o = Eights.play(last, Cards.of("2H")); assertEquals(EightsPhase.OVER, o.phase); assertEquals(0, o.winner); assertEquals(50 + 10 + 1 + 5, o.gained[0])
    }

    @Test fun computersNeverPeek() {
        val fields = EightsView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet(); assertEquals(setOf("seat", "mine", "top", "suit", "counts", "lacks", "played"), fields)
    }

    @Test fun roundsEnd() {
        for (seed in 1L..80L) for (n in 2..4) { var s = Eights.deal(Eights.seat(Eights.new(5, true, seed * 7 + n), n)); var k = 0
            while (s.phase != EightsPhase.OVER) { s = EightsBot.act(s, .6f, CardRandom(s.step * 3L + seed)); assertEquals(52, (s.hands.flatten() + s.stock + s.pile).toSet().size); assertTrue(++k < 3000, "seed $seed") } }
    }

    private fun match(level: Int, seed: Long, me: Float, them: Float): EightsState {
        var s = Eights.deal(Eights.seat(Eights.new(level, false, seed), Eights.seats(level))); var k = 0
        while (!Eights.matchOver(s)) { s = if (s.phase == EightsPhase.OVER) Eights.deal(s) else EightsBot.act(s, if (s.turn == 0) me else them, CardRandom(s.step * 5L + seed)); assertTrue(++k < 50_000) }
        return s
    }

    @Test fun levels() {
        val n = 40; for (level in listOf(1, 4, 12)) { val w = (1L..n).count { Eights.youWon(match(level, it * 211L, .95f, EightsBot.skill(level))) }; println("# level $level (${Eights.seats(level)} players): a good player wins $w of $n"); if (level == 1) assertTrue(w > n * .55f) }
    }

    private val g = GameCatalog500.byId("crazy_eights_parlor")!!
    private fun json(s: EightsState) = GameSaveJson.encodeToString(EightsState.serializer(), s)
    private fun later(seed: Long, players: Int, test: (EightsState) -> Boolean): EightsState {
        for (q in 0..800) { var s = Eights.deal(Eights.seat(Eights.new(4, false, seed + q), players)); var k = 0; while (s.phase != EightsPhase.OVER && k++ < 400) { if (test(s)) return s; s = EightsBot.act(s, .6f, CardRandom(s.step * 9L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4, 3) { it.step > 12 }; assertEquals(s, GameSaveJson.decodeFromString(EightsState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("eights", g, false).use { it.wait(900); it.shot("setup"); it.tap(.5f, .58f); it.wait(500); it.shot("deal"); it.wait(2200); it.shot("start") }
        GameScreen("eights", g, false, level = 4, save = json(later(3, 3) { it.turn == 0 && it.phase == EightsPhase.PLAY && Eights.playable(it).size >= 2 && it.step > 6 })).use { it.wait(900); it.shot("play"); it.tap(.62f, .955f); it.wait(500); it.shot("hint") }
        val eight = later(5, 4) { it.turn == 0 && it.phase == EightsPhase.PLAY && it.hands[0].any { c -> c.rank == 8 } }
        GameScreen("eights", g, true, level = 4, save = json(Eights.play(eight, eight.hands[0].first { it.rank == 8 }).let { if (it.phase == EightsPhase.SUIT) it else eight })).use { it.wait(1200); it.shot("wheel") }
        GameScreen("eights", g, false, level = 4, save = json(later(7, 2) { it.turn == 0 && it.phase == EightsPhase.PLAY && Eights.playable(it).isEmpty() })).use { it.wait(900); it.shot("draw") }
        GameScreen("eights", g, false, level = 4, save = json(later(9, 3) { it.turn != 0 && it.phase == EightsPhase.PLAY && it.hands[it.turn].size == 1 && Eights.playable(it).isNotEmpty() })).use { it.wait(3600); it.shot("panel") }
        GameScreen("eights", g, false, 1280, 800, 1f, endless = true, save = json(later(6, 4) { it.turn == 0 && it.phase == EightsPhase.PLAY && it.step > 8 }.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("eights", g, true, 2340, 1080, 2.75f, level = 4, save = json(later(8, 3) { it.turn == 0 && it.phase == EightsPhase.PLAY && it.step > 8 })).use { it.wait(900); it.shot("side") }
        GameScreen("eights", g, false, 720, 1280, 2.1f, level = 4, save = json(later(10, 4) { it.turn == 0 && it.phase == EightsPhase.PLAY && it.hands[0].size > 7 })).use { it.wait(900); it.shot("small") }
        GameScreen("eights", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2200); s.shot("guide$i") } }
    }
}
