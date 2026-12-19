package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.test.*

val OldMaidEntry: VaultGame get() = GameCatalog500.byId("gin_rummy_classic")!!.copy(id = "old_maid_match", title = "Old Maid", subtitle = "Match the pairs, dodge the lonely queen")

class OldMaidTest {
    @Test fun firstDrawWorksAfterDeal() {
        val game = assertNotNull(GameCatalog500.byId("old_maid_match"))
        val setup = GameSaveJson.encodeToString(OldMaidState.serializer(), OldMaid.new(1, luck = 37L))
        SportScreen("firstDraw", game, w = 360, h = 760, density = 1f, save = setup).use { screen ->
            val deal = assertNotNull(screen.textCentre("Deal"))
            screen.tap(deal.x / 360f, deal.y / 760f)
            screen.wait(3600)
            // The pointer handler was created while the deal panel still covered the fan.
            screen.tap(.5f, .49f)
            screen.wait(400)
            screen.store.onAppBackgrounded()
            val json = assertNotNull(screen.store.loadGameJson(screen.store.saveSlotFor(game.id)))
            assertEquals(1, GameSaveJson.decodeFromString(OldMaidState.serializer(), json).draws)
        }
    }

    @Test fun dealAndPairs() {
        for (n in 2..4) {
            val s = OldMaid.deal(OldMaid.new(1, luck = n * 3L), n); assertEquals(n, s.hands.size); assertEquals(51, s.hands.sumOf { it.size } + s.down.size)
            for (h in s.hands) assertTrue(h.groupBy { it.rank }.values.all { it.size == 1 }, "no pairs are left in a hand")
            assertEquals(0, s.down.size % 2)
        }
        val (kept, down) = OldMaid.pairsOut(Cards.list("7H 7S 7D QH 2C")); assertEquals(Cards.list("7D QH 2C").toSet(), kept.toSet()); assertEquals(2, down.size)
    }

    @Test fun gamesEndWithALonelyQueen() {
        repeat(60) { seed ->
            var s = OldMaid.deal(OldMaid.new(1, luck = seed.toLong()), 2 + seed % 3); var k = 0
            while (!OldMaid.gameOver(s)) { val from = OldMaid.source(s); val before = s.hands[from].size; s = OldMaidBot.act(s, CardRandom(seed * 31L + k)); assertEquals(before - 1, s.hands[from].size); assertTrue(++k < 2000) }
            assertTrue(s.loser >= 0); assertEquals(listOf(12), s.hands[s.loser].map { it.rank }); assertEquals(s.players - 1, s.safe.size); assertEquals(50, s.down.size)
        }
    }

    @Test fun drawingFromTheNextPlayer() {
        var s = OldMaid.deal(OldMaid.new(5, luck = 9), 3); val p = s.turn; val from = OldMaid.source(s); val c = s.hands[from][0]
        s = OldMaid.draw(s, 0); assertEquals(c, s.lastCard); assertTrue(c !in s.hands[from]); assertTrue(c in s.hands[p] || c in s.down)
        val over = s.copy(phase = OldMaidPhase.OVER); assertSame(over, OldMaid.draw(over, 0), "nothing after the end")
    }

    @Test fun computersNeverPeek() {
        val fields = OldMaidView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "counts", "from"), fields)
    }

    private val g = OldMaidEntry
    private fun json(s: OldMaidState) = GameSaveJson.encodeToString(OldMaidState.serializer(), s)
    private fun later(seed: Long, players: Int, test: (OldMaidState) -> Boolean): OldMaidState {
        for (q in 0..300) { var s = OldMaid.deal(OldMaid.new(3, false, seed + q, players = players), players); var k = 0
            while (!OldMaid.gameOver(s) && k++ < 400) { if (test(s)) return s; s = OldMaidBot.act(s, CardRandom(s.step * 3L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4, 3) { it.draws == 5 }; assertEquals(s, GameSaveJson.decodeFromString(OldMaidState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("oldmaid", g, false).use { it.wait(900); it.shot("setup"); it.duelTapText("Deal"); it.wait(500); it.shot("deal"); it.wait(2600); it.shot("draw") }
        val three = later(3, 3) { it.turn == 0 && it.draws > 4 && it.hands[OldMaid.source(it)].size > 4 }.copy(level = 4)
        GameScreen("oldmaid", g, false, level = 4, save = json(three)).use { it.wait(1200); it.shot("three"); it.tap(.13f, .955f); it.wait(500); it.shot("hint") }
        GameScreen("oldmaid", g, true, level = 4, save = json(three)).use { it.wait(1200); it.shot("three") }
        val four = later(5, 4) { it.turn == 0 && it.draws > 2 }.copy(level = 7)
        GameScreen("oldmaid", g, false, level = 7, save = json(four)).use { it.wait(1200); it.shot("four") }
        GameScreen("oldmaid", g, false, endless = true, save = json(later(6, 2) { it.turn == 0 && it.hands[0].size <= 2 && it.hands[1].size <= 2 }.copy(endless = true, level = 1))).use { it.wait(1200); it.shot("end_near"); it.tap(.5f, .485f); it.wait(4500); it.shot("end") }
        GameScreen("oldmaid", g, false, 1280, 800, 1f, level = 4, save = json(three)).use { it.wait(1200); it.shot("desk") }
        GameScreen("oldmaid", g, true, 2340, 1080, 2.75f, level = 4, save = json(three)).use { it.wait(1200); it.shot("side") }
        GameScreen("oldmaid", g, false, 720, 1280, 2.1f, level = 4, save = json(three)).use { it.wait(1200); it.shot("small") }
        GameScreen("oldmaid", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2400); s.shot("guide$i") } }
    }

    @Test fun friends() = GameScreen("oldmaid", g, false).use { s ->
        s.store.setFriends(g.id, true); s.wait(900); s.duelTapText("Deal"); s.wait(3000); s.shot("friends_pass")
        runCatching { s.duelTapText("Show my cards") }; s.wait(900); s.shot("friends_hand")
    }
}
