package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class BingoHallTest {
    private val k = BingoHall

    @Test fun rules() {
        val card = k.cardFor(3, 0, 0); assertEquals(0, card[k.FREE]); assertEquals(24, card.filter { it > 0 }.toSet().size)
        for (i in 0 until 25) if (i != k.FREE) assertTrue(card[i] in (i % 5) * 15 + 1..(i % 5) * 15 + 15, "column of cell $i")
        val deck = k.deckFor(3, 0); assertEquals((1..75).toList(), deck.sorted())
        assertEquals(12, k.Shapes[0].size); assertEquals(1, k.Shapes[4].size); assertTrue(k.makes(k.ALL, 4)); assertFalse(k.makes(1 shl k.FREE, 0))
        val middleRow = (10..14).fold(0) { m, i -> m or (1 shl i) }; assertTrue(k.makes(middleRow, 0)); assertEquals(0, k.toGo(middleRow, 0)); assertEquals(4, k.toGo(1 shl k.FREE, 1))
        // doneAt agrees with calling the balls one by one.
        for (p in k.Patterns.indices) { val at = k.doneAt(card, deck, p); assertFalse(k.makes(k.calledMask(card, deck, at - 1), p)); assertTrue(k.makes(k.calledMask(card, deck, at), p)) }
        // A round with auto daub: someone always wins, the pot is 95 in 100 of all cards, your share is right.
        var s = k.setCards(k.bet(k.new(1, false, 5), 5), 3); s = k.start(s); assertTrue(s.live); assertEquals(3, s.cards.size); assertEquals(485, s.chips)
        assertEquals((3 + s.rivals.sum()) * 5 * 95 / 100, s.pot); assertEquals(s, k.setPattern(s, 2), "no changes mid round")
        while (s.live) s = k.call(s)
        assertTrue(s.winner != 0); val mine = s.winCards.size; val first = minOf(s.cards.minOf { k.doneAt(it, s.deck, s.pattern) }, s.rivals.indices.minOf { w -> (0 until s.rivals[w]).minOf { k.doneAt(k.rivalCard(s, w, it), s.deck, s.pattern) } })
        assertEquals(first, s.called, "the round ends on the first bingo")
        if (mine > 0) assertTrue(s.won > 0) else assertEquals(0, s.won); assertEquals(485 + s.won, s.chips)
        // By hand: daub only called numbers, claim only a real bingo.
        var h = k.start(k.setAuto(k.new(1, false, 8), false)); assertFalse(k.canClaim(h)); h = k.call(h); val ball = h.deck[0]
        val where = h.cards[0].indexOf(ball); if (where >= 0) { assertTrue(k.canDaub(h, 0, where)); h = k.daub(h, 0, where); assertFalse(k.canDaub(h, 0, where)) }
        val notYet = h.cards[0].indices.first { it != k.FREE && h.cards[0][it] !in h.deck.take(h.called) }; assertFalse(k.canDaub(h, 0, notYet)); assertEquals(h, k.claim(h))
        // Turning auto daub on mid round marks what was missed.
        assertEquals(k.calledMask(h.cards[0], h.deck, h.called), k.setAuto(h, true).daubs[0])
        val broke = k.start(k.new(1, false, 3).copy(chips = 2)); assertEquals(1, broke.loans)
        assertEquals(s, GameSaveJson.decodeFromString(BingoHallState.serializer(), GameSaveJson.encodeToString(BingoHallState.serializer(), s)))
    }

    @Test fun fairHall() {
        for (n in listOf(1, 4)) { var s = k.setCards(k.bet(k.new(1, true, n * 3L), 25), n); var put = 0L; var back = 0L; var wins = 0
            repeat(20000) { s = k.start(s.copy(chips = 1_000_000)); while (s.live) s = k.call(s); put += s.staked; back += s.won; if (s.winner != 2) wins++ }
            println("# $n cards: won ${wins / 200.0} percent of rounds, paid back ${back * 100.0 / put} percent"); assertTrue(kotlin.math.abs(back * 1.0 / put - .95) < .08) }
    }

    @Test fun goalsCanBeReached() {
        for (level in listOf(1, 5, 10, 30)) {
            val r = (1..20).map { seed -> var s = k.setCards(k.new(level, false, seed * 23L), 4); var n = 0
                while (!k.reached(s) && n < 30000) { s = k.bet(s, k.Chips.last { it <= maxOf(1, minOf(100, s.chips / 40)) }); s = k.start(s); while (s.live) s = k.call(s); n++ }
                assertTrue(k.reached(s), "level $level seed $seed"); n to s.loans }
            println("level $level: half there after ${r.map { it.first }.sorted()[10]} rounds, ${r.sumOf { it.second } / 20f} loans")
        }
    }

    private val game = GameCatalog500.byId("bingo_75_hall")!!
    private fun json(s: BingoHallState) = GameSaveJson.encodeToString(BingoHallState.serializer(), s)
    private fun midway(seed: Long, cards: Int, balls: Int, auto: Boolean = true, pattern: Int = 0): BingoHallState { var s = k.start(k.setPattern(k.setAuto(k.setCards(k.new(1, false, seed), cards), auto), pattern)); while (s.live && s.called < balls) { val n = k.call(s); if (!n.live) break; s = n }; return s }
    private fun done(seed: Long, cards: Int, mine: Boolean): BingoHallState { for (i in 0..300) { var s = k.start(k.setCards(k.new(1, false, seed + i), cards)); while (s.live) s = k.call(s); if ((s.winner != 2) == mine) return s }; error("none") }

    @Test fun pictures() {
        GameScreen("bingo", game, false).use { it.wait(900); it.shot("start") }
        GameScreen("bingo", game, false, save = json(midway(4, 2, 18))).use { it.wait(800); it.shot("two"); it.wait(1700); it.shot("call") }
        GameScreen("bingo", game, false, save = json(midway(5, 1, 14, auto = false, pattern = 1))).use { it.wait(800); it.shot("manual") }
        GameScreen("bingo", game, true, save = json(done(8, 4, true))).use { it.wait(1200); it.shot("dark") }
        GameScreen("bingo", game, false, 1280, 800, 1f, endless = true, save = json(midway(9, 4, 25, pattern = 3).copy(endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("bingo", game, true, 2340, 1080, 2.75f, save = json(midway(11, 3, 20))).use { it.wait(900); it.shot("side") }
        GameScreen("bingo", game, false, 720, 1280, 2.1f, save = json(done(12, 2, false))).use { it.wait(1200); it.shot("small") }
        GameScreen("bingo", game, false, guide = true).use { g -> g.wait(2400); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
