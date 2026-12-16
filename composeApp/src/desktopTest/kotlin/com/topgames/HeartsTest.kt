package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class HeartsTest {
    private fun l(s: String) = Cards.list(s)

    @Test fun passingAndLeading() {
        assertEquals(Hearts.QS, Cards.of("QS")); assertEquals(Hearts.TWO_CLUBS, Cards.of("2C")); assertEquals(listOf(1, 3, 2, 0, 1), (1..5).map { Hearts.passBy(it) })
        var s = Hearts.new(4, luck = 3); assertEquals(HeartsPhase.PASS, s.phase)
        val mine = s.hands[0].take(3); val left = s.hands[1]; s = HeartsBot.passAll(s, mine, .8f, CardRandom(1))
        assertEquals(HeartsPhase.PLAY, s.phase); assertTrue(s.hands[1].containsAll(mine)); assertTrue(s.hands.all { it.size == 13 }); assertEquals(52, s.hands.flatten().toSet().size)
        assertTrue(left.none { it in mine } && s.got.size == 3 && s.hands[0].containsAll(s.got))
        // The two of clubs leads, and the first trick carries no points.
        assertEquals(listOf(Hearts.TWO_CLUBS), Hearts.legal(s)); s = Hearts.play(s, Hearts.TWO_CLUBS)
        while (s.cards.size < 4) { val lg = Hearts.legal(s); val h = s.hands[s.turn]; if (h.none { it.suit == 2 } && h.any { Hearts.points(it) == 0 }) assertTrue(lg.all { Hearts.points(it) == 0 }); s = Hearts.play(s, lg.first()) }
        // Hearts cannot be led until broken.
        if (!s.broken && s.hands[s.turn].any { it.suit != 1 }) assertTrue(Hearts.legal(s).none { it.suit == 1 })
    }

    @Test fun moonAndScores() {
        // Hand four keeps its cards.
        var k = Hearts.new(4, luck = 5); repeat(3) { k = HeartsBot.passAll(k, k.hands[0].take(3), .5f, CardRandom(2)); while (k.phase == HeartsPhase.PLAY) k = HeartsBot.act(k, .5f, CardRandom(k.step.toLong())); k = Hearts.deal(k) }
        assertEquals(4, k.handNo); assertEquals(HeartsPhase.PLAY, k.phase)
        var total = 0; var moons = 0
        for (seed in 1L..60L) { var s = Hearts.new(6, luck = seed); s = HeartsBot.passAll(s, HeartsBot.pass(s.hands[0], .8f, CardRandom(seed)), .8f, CardRandom(seed))
            while (s.phase == HeartsPhase.PLAY) s = HeartsBot.act(s, .8f, CardRandom(s.step * 13L + seed))
            assertEquals(26, s.taken.sum()); if (s.moon >= 0) { moons++; assertEquals(78, s.gained.sum()); assertEquals(0, s.gained[s.moon]) } else assertEquals(s.taken, s.gained); total++ }
        println("# hearts: $moons moons in $total hands")
    }

    @Test fun computersNeverPeek() {
        val fields = HeartsView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "played", "trick", "trickSeats", "voids", "broken", "legal", "taken", "first"), fields)
    }

    private fun game(level: Int, seed: Long, me: Float, them: Float): HeartsState {
        var s = Hearts.new(level, false, seed); var k = 0
        while (!Hearts.gameOver(s)) {
            s = when (s.phase) { HeartsPhase.OVER -> Hearts.deal(s); HeartsPhase.PASS -> HeartsBot.passAll(s, HeartsBot.pass(s.hands[0], me, CardRandom(s.step.toLong())), them, CardRandom(s.step * 3L))
                else -> HeartsBot.act(s, if (s.turn == 0) me else them, CardRandom(s.step * 7L + seed)) }
            assertTrue(++k < 30_000)
        }
        return s
    }

    @Test fun levels() {
        val n = 60; for (level in listOf(1, 4, 12)) { val w = (1L..n).count { Hearts.youWon(game(level, it * 389L, .95f, HeartsBot.skill(level))) }; println("# level $level: a careful player wins $w of $n"); if (level == 1) assertTrue(w > n * .3f) }
    }

    private val g = GameCatalog500.byId("hearts_moonshot_4p")!!
    private fun json(s: HeartsState) = GameSaveJson.encodeToString(HeartsState.serializer(), s)
    private fun later(seed: Long, test: (HeartsState) -> Boolean): HeartsState {
        for (q in 0..500) { var s = Hearts.new(4, false, seed + q); if (test(s)) return s; s = HeartsBot.passAll(s, HeartsBot.pass(s.hands[0], .7f, CardRandom(q.toLong())), .7f, CardRandom(q.toLong())); var k = 0
            while (s.phase == HeartsPhase.PLAY && k++ < 80) { if (test(s)) return s; s = HeartsBot.act(s, .7f, CardRandom(s.step * 5L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.cards.size == 21 }; assertEquals(s, GameSaveJson.decodeFromString(HeartsState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("hearts", g, false).use { it.wait(600); it.shot("deal"); it.wait(2400); it.shot("pass"); it.tap(.17f, .955f); it.wait(400); it.shot("passhint") }
        GameScreen("hearts", g, false, level = 4, save = json(later(3) { it.phase == HeartsPhase.PLAY && it.turn == 0 && it.cards.size % 4 == 2 && it.cards.size > 16 })).use { it.wait(900); it.shot("play"); it.tap(.17f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("hearts", g, true, level = 4, save = json(later(8) { it.phase == HeartsPhase.PLAY && it.turn == 0 && it.cards.size > 28 && it.cards.size % 4 == 0 })).use { it.wait(900); it.shot("lead") }
        GameScreen("hearts", g, false, level = 4, save = json(later(5) { it.cards.size == 51 && it.turn != 0 })).use { it.wait(4400); it.shot("panel") }
        GameScreen("hearts", g, false, 1280, 800, 1f, endless = true, save = json(later(6) { it.phase == HeartsPhase.PLAY && it.turn == 0 && it.cards.size == 14 }.copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("hearts", g, true, 2340, 1080, 2.75f, level = 4, save = json(later(7) { it.phase == HeartsPhase.PLAY && it.turn == 0 && it.cards.size == 22 })).use { it.wait(900); it.shot("side") }
        GameScreen("hearts", g, false, 720, 1280, 2.1f, level = 4, save = json(later(9) { it.phase == HeartsPhase.PASS })).use { it.wait(900); it.shot("small") }
        GameScreen("hearts", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2200); s.shot("guide$i") } }
    }
}
