package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.test.*

val CribbageEntry: VaultGame get() = GameCatalog500.byId("gin_rummy_classic")!!.copy(id = "cribbage_board", title = "Cribbage", subtitle = "Fifteen two, peg round the board to 121")

class CribbageTest {
    private fun l(s: String) = Cards.list(s)
    private fun pts(hand: String, starter: String, crib: Boolean = false) = Cribbage.points(l(hand), Cards.of(starter), crib)

    @Test fun handCounts() {
        // The perfect hand: three fives and the jack of the starter's suit with the fourth five.
        assertEquals(29, pts("5H 5C 5D JS", "5S"))
        assertEquals(0, pts("2H 4C 6D 8S", "KD"))
        // 5 5 6 4 with a jack: four fifteens, a pair and a double run of three make 16.
        assertEquals(16, pts("5H 5C 6S 4D", "JC"))
        // A flush of four in the hand scores four, five with the starter; in the crib only five counts.
        assertEquals(4, pts("2H 4H 8H QH", "3C") - pts("2H 4C 8H QH", "3C")); assertEquals(0, pts("2H 4H 8H QH", "3C", true) - pts("2H 4C 8H QH", "3C", true))
        assertEquals(5, pts("2H 4H 8H QH", "3H", true) - pts("2H 4C 8H QH", "3H", true))
        // His nobs: the jack of the starter's suit.
        assertEquals(1, pts("JH 2C 4D 8S", "QH") - pts("JS 2C 4D 8S", "QH"))
        // A double run of three with a pair and two fifteens: 12.
        assertEquals(12, pts("7H 7C 8D 9S", "KC"))
    }

    @Test fun pegging() {
        fun p(cs: String, count: Int) = Cribbage.pegPoints(l(cs), count).sumOf { it.points }
        assertEquals(2, p("7H 8C", 15)); assertEquals(2, p("7H 7C", 14)); assertEquals(6, p("7H 7C 7D", 21)); assertEquals(12, p("2H 2C 2D 2S", 8))
        assertEquals(3, p("4H 6C 5D", 15) - 2); assertEquals(4, p("3H 5C 4D 6S", 18)); assertEquals(0, p("3H 5C 4D 4S", 16) - 2)
    }

    @Test fun aDealPlaysThrough() {
        var s = Cribbage.dealNext(Cribbage.new(3, luck = 5)); assertEquals(CribbagePhase.DISCARD, s.phase); assertEquals(6, s.hands[0].size)
        assertSame(s, Cribbage.discard(s, 0, s.hands[0].take(1)))
        s = Cribbage.discard(s, 0, s.hands[0].take(2)); s = Cribbage.discard(s, 1, s.hands[1].take(2)); assertEquals(CribbagePhase.CUT, s.phase); assertEquals(4, s.crib.size)
        s = Cribbage.cut(s); assertEquals(CribbagePhase.PEG, s.phase); assertEquals(Cribbage.pone(s), s.turn)
        var k = 0; while (s.phase == CribbagePhase.PEG) { val c = Cribbage.legal(s).first(); s = Cribbage.play(s, c); assertTrue(s.count <= 31); assertTrue(++k < 20) }
        assertEquals(CribbagePhase.SHOW, s.phase); assertEquals(8, s.played.size)
        repeat(3) { s = Cribbage.advance(Cribbage.count(s)) }; assertTrue(Cribbage.showDone(s))
        val before = s.front; s = Cribbage.next(s); assertEquals(1 - (s.dealer), Cribbage.pone(s)); assertEquals(before, s.front)
    }

    @Test fun claimingLessPegsLess() {
        var s = Cribbage.dealNext(Cribbage.new(3, luck = 77)); s = Cribbage.discard(s, 0, s.hands[0].take(2)); s = Cribbage.discard(s, 1, s.hands[1].take(2)); s = Cribbage.cut(s)
        while (s.phase == CribbagePhase.PEG) s = Cribbage.play(s, Cribbage.legal(s).first())
        if (s.phase != CribbagePhase.SHOW) return
        val real = Cribbage.showItems(s).sumOf { it.points }; val who = Cribbage.showOwner(s); val f = s.front[who]
        val over = Cribbage.count(s, 99); assertEquals(minOf(121, f + real), over.front[who])
        if (real > 0) { val under = Cribbage.count(s, 0); assertEquals(f, under.front[who]) }
    }

    @Test fun computersNeverPeek() {
        val fields = CribbageView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "dealer", "starter", "pile", "count", "played", "legal", "front", "goal"), fields)
        val s = Cribbage.dealNext(Cribbage.new(3, luck = 5)); assertNull(CribbageBot.view(s, 1).starter, "the starter is hidden until the cut")
    }

    private fun game(seed: Long, mine: Float, theirs: Float): CribbageState {
        var s = Cribbage.dealNext(Cribbage.new(3, false, seed)); var k = 0
        while (!Cribbage.gameOver(s)) {
            s = when {
                Cribbage.showDone(s) -> Cribbage.next(s)
                s.phase == CribbagePhase.DISCARD -> { val p = (0..1).first { !s.thrown[it] }; Cribbage.discard(s, p, CribbageBot.discard(CribbageBot.view(s, p), if (p == 0) mine else theirs, CardRandom(s.step * 7L + seed))) }
                s.phase == CribbagePhase.SHOW -> if (Cribbage.counted(s)) Cribbage.advance(s) else Cribbage.count(s)
                else -> CribbageBot.act(s, if (s.turn == 0) mine else theirs, CardRandom(s.step * 7L + seed))
            }
            assertTrue(++k < 6_000); if (s.starter != null) assertEquals(52, (s.hands.flatten() + s.crib + s.played + s.starter + Cards.deck().filter { it !in s.hands.flatten() && it !in s.crib && it !in s.played && it != s.starter }).toSet().size)
        }
        return s
    }

    @Test fun gamesEndAndSkillCounts() {
        val n = 30
        val good = (1L..n).count { Cribbage.winner(game(it * 31, .95f, .1f)) == 0 }; println("# cribbage: a good player beats level 1 in $good of $n")
        val even = (1L..n).count { Cribbage.winner(game(it * 17, .8f, .8f)) == 0 }; println("# cribbage: equal players $even of $n")
        assertTrue(good > n * .6f)
    }

    private val g = CribbageEntry
    private fun json(s: CribbageState) = GameSaveJson.encodeToString(CribbageState.serializer(), s)
    private fun later(seed: Long, test: (CribbageState) -> Boolean): CribbageState {
        for (q in 0..300) { var s = Cribbage.dealNext(Cribbage.new(4, false, seed + q)).copy(front = listOf(38, 47), back = listOf(31, 40)); var k = 0
            while (!Cribbage.gameOver(s) && k++ < 200) {
                if (test(s)) return s
                s = when { Cribbage.showDone(s) -> Cribbage.next(s); s.phase == CribbagePhase.DISCARD -> { val p = (0..1).first { !s.thrown[it] }; Cribbage.discard(s, p, CribbageBot.discard(CribbageBot.view(s, p), .7f, CardRandom(q.toLong()))) }
                    s.phase == CribbagePhase.SHOW -> if (Cribbage.counted(s)) Cribbage.advance(s) else Cribbage.count(s); else -> CribbageBot.act(s, .7f, CardRandom(s.step * 5L + q)) }
            } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.phase == CribbagePhase.PEG && it.pile.size == 2 }; assertEquals(s, GameSaveJson.decodeFromString(CribbageState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("cribbage", g, false).use { it.wait(900); it.shot("setup"); it.duelTapText("Deal"); it.wait(700); it.shot("deal"); it.wait(2200); it.shot("discard") }
        val peg = later(3) { it.phase == CribbagePhase.PEG && it.turn == 0 && it.pile.size == 3 }
        GameScreen("cribbage", g, false, level = 4, save = json(peg)).use { it.wait(1200); it.shot("peg"); it.tap(.13f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("cribbage", g, true, level = 4, save = json(later(8) { it.phase == CribbagePhase.PEG && it.turn == 0 && it.pile.size == 2 })).use { it.wait(1200); it.shot("peg") }
        GameScreen("cribbage", g, false, level = 4, save = json(later(5) { it.phase == CribbagePhase.SHOW && it.showStep == 0 && !Cribbage.counted(it) && Cribbage.showOwner(it) == 0 })).use { it.wait(1200); it.shot("count"); runCatching { it.duelTapText("Count for me from now on") }; it.wait(1600); it.shot("counting"); it.wait(3000); it.shot("counted") }
        GameScreen("cribbage", g, false, 1280, 800, 1f, endless = true, save = json(later(6) { it.phase == CribbagePhase.PEG && it.turn == 0 && it.pile.size == 1 }.copy(endless = true))).use { it.wait(1200); it.shot("desk") }
        GameScreen("cribbage", g, true, 2340, 1080, 2.75f, level = 4, save = json(later(7) { it.phase == CribbagePhase.DISCARD })).use { it.wait(1200); it.shot("side") }
        GameScreen("cribbage", g, false, 720, 1280, 2.1f, level = 4, save = json(later(9) { it.phase == CribbagePhase.PEG && it.turn == 0 })).use { it.wait(1200); it.shot("small") }
        GameScreen("cribbage", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2200); s.shot("guide$i") } }
    }

    @Test fun friends() = GameScreen("cribbage", g, false).use { s ->
        s.store.setFriends(g.id, true); s.wait(900); s.duelTapText("Deal"); s.wait(2600); s.shot("friends_pass")
        runCatching { s.duelTapText("Show my cards") }; s.wait(900); s.shot("friends_hand")
    }
}
