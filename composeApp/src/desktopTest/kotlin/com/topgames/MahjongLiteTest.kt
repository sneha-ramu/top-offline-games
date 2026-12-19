package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class MahjongLiteTest {
    @Test fun canDiscardAfterDealingFromSetup() {
        val game = assertNotNull(GameCatalog500.byId("mahjong_riichi_lite"))
        val setup = json(Mahjong.new(1, luck = 31L))
        SportScreen("mahjongFresh", game, w = 360, h = 760, density = 1f, save = setup).use { screen ->
            val deal = assertNotNull(screen.textCentre("Deal"))
            screen.tap(deal.x / 360f, deal.y / 760f)
            screen.wait(4000)
            screen.shot("dealt")
            screen.tap(.46f, .864f)
            screen.wait(240)
            screen.shot("selected")
            screen.tap(.46f, .864f)
            screen.wait(416)
            screen.shot("discarded")
            screen.store.onAppBackgrounded()
            val save = assertNotNull(screen.store.loadGameJson(screen.store.saveSlotFor(game.id)))
            val hand = GameSaveJson.decodeFromString(MjState.serializer(), save)
            assertEquals(1, hand.pond.first().size)
        }
    }

    /** Tiles by kind, taking the next free copy each time. */
    private fun tiles(vararg kinds: Int): List<Int> { val used = IntArray(34); return kinds.map { k -> k * 4 + used[k]++ } }
    private fun total(s: MjState) = s.hands.sumOf { it.size } + s.wall.size + s.pond.sumOf { it.size } - s.taken.size + s.melds.sumOf { m -> m.sumOf { it.tiles.size } }

    @Test fun shapes() {
        // 123m 456p 789s 555z(white dragons) 11m pair -> complete.
        val win = tiles(0, 1, 2, 12, 13, 14, 24, 25, 26, 31, 31, 31, 4, 4)
        assertTrue(Mahjong.complete(win, emptyList()))
        assertEquals(0, Mahjong.shantenOf(win.dropLast(1), emptyList()))
        assertEquals(listOf(4), Mahjong.waits(win.dropLast(1), emptyList()))
        // Seven pairs.
        val pairs = tiles(0, 0, 3, 3, 9, 9, 14, 14, 20, 20, 27, 27, 33, 33); assertTrue(Mahjong.complete(pairs, emptyList()))
        assertFalse(Mahjong.complete(tiles(0, 0, 0, 0, 9, 9, 14, 14, 20, 20, 27, 27, 33, 33), emptyList()))
        // Waits on both sides of 45.
        assertEquals(listOf(2, 5), Mahjong.waits(tiles(3, 4, 9, 10, 11, 18, 19, 20, 27, 27, 27, 31, 31), emptyList()))
        assertEquals(8, Mahjong.shanten(MjTiles.counts(tiles(0, 3, 6, 9, 12, 15, 18, 21, 24, 27, 28, 29, 30)), 0))
    }

    private fun table(hand: List<Int>, p: Int = 0): MjState {
        val s = Mahjong.begin(Mahjong.new(1, luck = 3)); val rest = MjTiles.all() - hand.toSet()
        return s.copy(hands = List(4) { q -> if (q == p) hand else rest.drop(q * 13).take(13) }, wall = rest.drop(52), turn = p, step = MjStep.TURN, drawn = hand.last(), pond = List(4) { emptyList() })
    }

    @Test fun scoring() {
        val all = tiles(1, 2, 3, 10, 11, 12, 19, 20, 21, 4, 5, 6, 13, 13) // all simples, closed
        val s = table(all)
        val y = Mahjong.yaku(s, 0, all, true).map { it.first }; assertTrue("All simples" in y); assertTrue("Self-drawn" in y)
        assertTrue(Mahjong.canTsumo(s, 0)); val w = Mahjong.tsumo(s, 0)!!; assertEquals(MjStep.ROUND, w.step); assertEquals(0, w.result!!.winner)
        assertEquals(w.scores.sum(), 100000); assertTrue(w.scores[0] > 25000)
        // No yaku, no win: an open hand with terminals and no valued triplet.
        val bare = tiles(0, 1, 2, 10, 11, 12, 19, 20, 21, 4, 5, 6, 8, 8)
        assertTrue(Mahjong.yaku(table(bare).copy(melds = List(4) { q -> if (q == 0) listOf(MjMeld(MjMeldKind.CHI, emptyList(), 3)) else emptyList() }), 0, bare, true).isEmpty())
        // Flushes and dragons.
        val flush = tiles(0, 1, 2, 3, 4, 5, 6, 7, 8, 1, 1, 1, 4, 4); assertTrue(Mahjong.yaku(table(flush), 0, flush, false).any { it.first == "Full flush" && it.second == 6 })
        val dragons = tiles(0, 1, 2, 9, 10, 11, 19, 20, 21, 33, 33, 33, 8, 8); assertTrue(Mahjong.yaku(table(dragons), 0, dragons, false).any { it.first == "Dragon triplet" })
        assertEquals(listOf(1000, 2000, 3900, 7700, 8000, 12000, 16000, 24000), listOf(1, 2, 3, 4, 5, 6, 8, 11).map { Mahjong.basePoints(it) })
        assertEquals(12000, Mahjong.points(5, true))
    }

    @Test fun calls() {
        // Player 1 holds two red dragons: they may pon player 0's red dragon.
        val s0 = Mahjong.begin(Mahjong.new(1, luck = 11))
        val red = (0 until 4).map { 33 * 4 + it }
        val hands = s0.hands.map { h -> h - red.toSet() }.toMutableList(); val spare = (MjTiles.all() - hands.flatten().toSet() - red.toSet()).toMutableList()
        hands[0] = hands[0].dropLast(1) + red[0]; hands[1] = hands[1].take(11) + red[1] + red[2]
        val s = s0.copy(hands = hands.map { it.sortedBy { t -> t } }, turn = 0, step = MjStep.TURN, drawn = red[0], wall = spare.filter { it !in hands.flatten() })
        val d = Mahjong.discard(s, 0, red[0])!!; assertEquals(MjStep.CALL, d.step); assertTrue(1 in d.waiting)
        val opt = Mahjong.options(d, 1).first { it.call == MjCall.PON }
        var t = d; for (q in d.waiting) t = Mahjong.answer(t, q, if (q == 1) opt else null)
        assertEquals(MjStep.TURN, t.step); assertEquals(1, t.turn); assertTrue(t.mustDiscard); assertEquals(MjMeldKind.PON, t.melds[1].first().kind)
        assertTrue(red[0] in t.taken)
        // Riichi: only with a ready closed hand, costs 1000, then only the drawn tile goes.
        val ready = tiles(1, 2, 3, 10, 11, 12, 19, 20, 21, 4, 5, 13, 13, 30)
        val r = table(ready); assertTrue(30 * 4 in Mahjong.riichiTiles(r, 0))
        val rr = Mahjong.discard(r, 0, 30 * 4, riichi = true)!!; assertTrue(rr.riichi[0]); assertEquals(24000, rr.scores[0]); assertEquals(1, rr.sticks)
    }

    @Test fun games() {
        var wins = 0; var draws = 0; var hands = 0
        for (seed in 1L..40L) {
            var s = Mahjong.begin(Mahjong.new(5, luck = seed, people = 1).copy(people = 0)); var k = 0
            while (s.step != MjStep.OVER) {
                s = when (s.step) { MjStep.ROUND -> { if (s.result!!.winner >= 0) wins++ else draws++; hands++; Mahjong.nextHand(s) }; MjStep.CALL -> Mahjong.answer(s, s.waiting.first(), MjBot.answer(s, s.waiting.first())); else -> MjBot.turn(s, s.turn) }
                assertEquals(136, total(s), "seed $seed"); assertTrue(++k < 5000, "seed $seed stuck")
                assertEquals(100000, s.scores.sum() + s.sticks * 1000, "seed $seed points")
            }
            if (s.result!!.winner >= 0) wins++ else draws++; hands++
        }
        println("# mahjong: $hands hands, $wins won, $draws drawn")
        assertTrue(wins > hands / 3)
    }

    private val g = GameCatalog500.byId("crazy_eights_parlor")!!.copy(id = "mahjong_riichi_lite", title = "Mahjong Lite", subtitle = "Four sets and a pair, riichi and calls")
    private fun json(s: MjState) = GameSaveJson.encodeToString(MjState.serializer(), s)
    private fun later(seed: Long, people: Int = 1, test: (MjState) -> Boolean): MjState {
        for (q in 0..300) { var s = Mahjong.begin(Mahjong.new(3, luck = seed + q, people = people)); var k = 0
            while (s.step != MjStep.OVER && k++ < 3000) { if (s.step == MjStep.TURN && s.turn == 0 && test(s)) return s
                s = when (s.step) { MjStep.ROUND -> Mahjong.nextHand(s); MjStep.CALL -> Mahjong.answer(s, s.waiting.first(), MjBot.answer(s, s.waiting.first())); else -> MjBot.turn(s, s.turn) } } }
        error("none")
    }

    @Test fun save() { val s = later(4) { it.pond[0].size > 5 }; assertEquals(s, GameSaveJson.decodeFromString(MjState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("mahjong", g, false).use { s -> s.wait(900); s.shot("setup"); Duel2pScreen(s).tapText("Deal"); s.wait(3000); s.shot("start") }
        val mid = later(5) { it.pond.sumOf { p -> p.size } > 24 && it.melds.any { m -> m.isNotEmpty() } }
        GameScreen("mahjong", g, false, level = 3, save = json(mid)).use { s -> s.wait(900); s.shot("mid"); Duel2pScreen(s).tapText("Hint"); s.wait(500); s.shot("hint") }
        GameScreen("mahjong", g, true, level = 3, save = json(later(7) { it.pond.sumOf { p -> p.size } > 30 })).use { s -> s.wait(900); s.shot("dark") }
        GameScreen("mahjong", g, false, level = 3, save = json(later(8) { Mahjong.riichiTiles(it, 0).isNotEmpty() })).use { s -> s.wait(900); s.shot("riichi_ready") }
        GameScreen("mahjong", g, false, keep = false).use { s -> val d = Duel2pScreen(s); d.friends(json(later(9, 2) { it.pond[0].size > 3 })); s.wait(700); s.shot("friends_cover"); d.tapText("Show my tiles"); s.wait(900); s.shot("friends") }
        GameScreen("mahjong", g, false, 1280, 800, 1f, level = 3, save = json(later(6) { it.pond[0].size > 6 })).use { it.wait(900); it.shot("desk") }
        GameScreen("mahjong", g, true, 2340, 1080, 2.75f, level = 3, save = json(later(10) { it.pond[0].size > 6 })).use { it.wait(900); it.shot("side") }
        GameScreen("mahjong", g, false, 720, 1280, 2.1f, level = 3, save = json(later(12) { it.pond[0].size > 6 })).use { it.wait(900); it.shot("small") }
        GameScreen("mahjong", g, false, guide = true).use { s -> s.wait(2400); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2800); s.shot("guide$i") } }
    }
}
