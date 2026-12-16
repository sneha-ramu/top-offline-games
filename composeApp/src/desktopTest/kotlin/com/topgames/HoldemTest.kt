package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.core.games.HoldemStreet.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class HoldemTest {
    private val h = Holdem
    private fun chips(s: HoldemState) = s.seats.sumOf { it.chips } + s.pot

    @Test fun blindsAndOrder() {
        val s = h.deal(h.new(1, false, 4)); assertEquals(4, s.seats.size); assertEquals(PRE, s.street)
        val n = s.seats.size; val sb = (s.button + 1) % n; val bb = (s.button + 2) % n
        assertEquals(5, s.seats[sb].bet); assertEquals(10, s.seats[bb].bet); assertEquals((s.button + 3) % n, s.toAct); assertEquals(10, s.current)
        assertTrue(s.seats.all { it.cards.size == 2 }); assertEquals(8, s.seats.flatMap { it.cards }.toSet().size)
        assertEquals(n * h.START, chips(s))
        // Everyone calls round to the big blind, who may still raise; then the flop comes and the first player left of the button speaks.
        var t = s; repeat(n - 1) { t = h.call(t) }; assertEquals(bb, t.toAct); assertTrue(h.canCheck(t)); assertTrue(h.canRaise(t))
        t = h.check(t); assertEquals(FLOP, t.street); assertEquals(3, t.board.size); assertEquals(sb, t.toAct); assertEquals(0, t.current)
        assertTrue(t.board.none { c -> t.seats.any { c in it.cards } })
        // Heads up the button posts the small blind and speaks first before the flop.
        val two = h.deal(HoldemState(1, false, 9, listOf(HoldemSeat(-1, 500), HoldemSeat(0, 500)), button = 1))
        assertEquals(0, two.button); assertEquals(5, two.seats[0].bet); assertEquals(0, two.toAct)
    }

    @Test fun raisesAndFolds() {
        var s = h.deal(h.new(1, false, 4)); val first = s.toAct
        assertEquals(20, h.minTo(s)); s = h.raise(s, 15); assertEquals(20, s.seats[first].bet) // a raise is at least the size of the last
        assertEquals(30, h.minTo(s)); s = h.raise(s, 60); assertEquals(60, s.current); assertEquals(40, s.minRaise); assertEquals(100, h.minTo(s))
        // All fold to the raiser: the pot is theirs at once, without showing.
        val raiser = s.seats.indexOfFirst { it.bet == 60 }; while (s.street != WAIT) s = h.fold(s)
        assertEquals(1, s.pots.size); assertEquals(listOf(raiser), s.pots[0].winners); assertFalse(s.pots[0].shown); assertEquals(4 * h.START, s.seats.sumOf { it.chips })
        assertEquals(h.START + 5 + 10 + 20, s.seats[raiser].chips)
    }

    @Test fun shortAllInDoesNotReopen() {
        // A bets 100; B has only 120 and goes all in, a raise of 20, less than a full raise; A may only call or fold.
        val seats = listOf(HoldemSeat(-1, 1000), HoldemSeat(0, 130), HoldemSeat(1, 1000))
        var s = h.deal(HoldemState(1, false, 3, seats, button = 1)) // the button moves to 2: 0 small, 1 big, 2 first
        s = h.call(s); s = h.call(s); s = h.check(s); assertEquals(FLOP, s.street); assertEquals(0, s.toAct)
        s = h.raise(s, 100); assertEquals(1, s.toAct); s = h.allIn(s); assertEquals(120, s.current)
        assertEquals(2, s.toAct); assertTrue(h.canRaise(s)) // the third player has not acted: a raise is open
        s = h.call(s); assertEquals(0, s.toAct); assertFalse(h.canRaise(s)); s = h.call(s)
        assertEquals(TURN, s.street)
    }

    @Test fun sidePots() {
        // Three all in for different amounts: the short stack can win only the main pot.
        val seats = listOf(HoldemSeat(-1, 100), HoldemSeat(0, 300), HoldemSeat(1, 600))
        for (seed in 1L..60L) {
            var s = h.deal(HoldemState(1, false, seed, seats, button = 2)); while (s.street != WAIT) s = h.allIn(s)
            assertEquals(1000, s.seats.sumOf { it.chips }); assertEquals(5, s.board.size)
            val v = s.seats.map { PokerHands.best(it.cards + s.board).first }
            val total = s.pots.sumOf { it.amount }; assertEquals(700, total) // 300 of the big stack is never matched and comes back
            val main = s.pots.first(); assertTrue(main.amount == 300 || s.pots.size == 1, "main ${main.amount}") // pots won by the same players are shown as one; assertTrue(main.winners.all { v[it] == v.max() })
            if (v[0] > v[1] && v[0] > v[2]) assertEquals(300, s.seats[0].chips)
            if (v[2] > v[0] && v[2] > v[1]) assertEquals(1000, s.seats[2].chips)
            assertTrue(s.seats[2].chips >= 300)
            assertTrue(s.pots.all { it.shown }); assertTrue(s.seats.all { it.chips >= 0 })
        }
        // A split pot gives the odd chip to the first winner left of the button.
        val tie = HoldemState(1, false, 1, listOf(HoldemSeat(-1, 0, Cards.list("2C 3D"), bet = 51, total = 51, acted = true), HoldemSeat(0, 0, Cards.list("2H 3S"), bet = 51, total = 51, acted = true), HoldemSeat(1, 0, Cards.list("4C 5D"), total = 51, folded = true)), button = 0, street = RIVER, board = Cards.list("AS KS QS JD 9H"))
        val done = h.fold(tie.copy(toAct = 2, seats = tie.seats.mapIndexed { i, x -> if (i == 2) x.copy(folded = false, chips = 10) else x }, current = 51))
        assertEquals(listOf(0, 1), done.pots[0].winners.sorted()); assertEquals(153, done.seats[0].chips + done.seats[1].chips); assertEquals(77, done.seats[1].chips)
    }

    @Test fun computersSeeOnlyTheirOwnCards() {
        // The view has no field that could hold another player's cards or the deck.
        val fields = HoldemView::class.java.declaredFields.map { it.name }.filter { !it.startsWith("$") }.toSet()
        assertEquals(setOf("cards", "board", "pot", "toCall", "chips", "bet", "current", "minRaise", "big", "rivals", "street", "style", "skill", "canRaise", "luck"), fields)
        // Changing another player's cards does not change a computer's decision.
        var same = 0
        for (seed in 1L..40L) { val s = h.deal(h.new(6, false, seed)); val i = s.toAct; if (i <= 0) continue
            val swapped = s.copy(seats = s.seats.mapIndexed { k, x -> if (k != i && k > 0) x.copy(cards = x.cards.reversed()) else x })
            assertEquals(h.decide(h.view(s, i)), h.decide(h.view(swapped, i))); same++ }
        assertTrue(same > 10)
        // Strength makes sense: aces beat seven-two.
        assertTrue(h.strength(Cards.list("AS AH"), emptyList(), 1, 1, 600) > .78); assertTrue(h.strength(Cards.list("7S 2H"), emptyList(), 1, 1, 600) < .42)
    }

    @Test fun tournamentsEnd() {
        // Computer players fill every seat, including yours: each tournament finishes, chips are never made or lost.
        for (lv in listOf(1, 4, 9)) for (seed in 1L..4L) {
            var s = h.new(lv, false, seed * 13 + lv); val all = s.seats.size * h.START; var steps = 0
            while (!h.over(s) && steps < 60000) { s = if (s.street == WAIT) h.deal(s) else h.play(s, h.decide(h.view(s, s.toAct))); steps++; if (s.street == WAIT) assertEquals(all, s.seats.sumOf { it.chips }) }
            assertTrue(h.over(s), "level $lv seed $seed after ${s.hand} hands"); println("level $lv: ${s.hand} hands, ${if (h.won(s)) "won" else "lost"}")
        }
        // A cash table never ends: a new player takes an empty seat and the house lends you chips.
        var s = h.new(3, true, 5); repeat(3000) { s = if (s.street == WAIT) h.deal(s.copy(seats = s.seats.mapIndexed { i, x -> if (i == 0 && s.hand == 5) x.copy(chips = 0) else x })) else if (s.toAct == 0) h.fold(s) else h.bot(s) }
        assertTrue(s.loans >= 1); assertTrue(s.seats.drop(1).all { !it.out || it.chips <= 0 }); assertFalse(h.over(s))
        val back = GameSaveJson.decodeFromString(HoldemState.serializer(), GameSaveJson.encodeToString(HoldemState.serializer(), s)); assertEquals(s, back)
    }

    @Test fun styles() {
        // Careful Rosa folds more than bold Max.
        fun folds(style: Int): Int = (1L..300L).count { seed -> val s = h.deal(h.new(1, false, seed)); val i = s.toAct; if (i <= 0) false else h.decide(h.view(s, i).let { v -> HoldemView(v.cards, v.board, v.pot, v.toCall, v.chips, v.bet, v.current, v.minRaise, v.big, v.rivals, v.street, style, 6, v.canRaise, v.luck) }).kind == 0 }
        val careful = folds(0); val bold = folds(1); println("folds: careful $careful, bold $bold"); assertTrue(careful > bold)
    }

    private val game = GameCatalog500.byId("texas_holdem_club")!!
    private fun json(s: HoldemState) = GameSaveJson.encodeToString(HoldemState.serializer(), s)
    private fun yourTurn(level: Int, street: HoldemStreet, endless: Boolean = false): HoldemState { for (seed in 1L..500L) { var s = h.deal(h.new(level, endless, seed)); var k = 0; while (s.street != WAIT && k++ < 60) { if (s.toAct == 0) { if (s.street == street) return s; s = h.call(s) } else s = h.bot(s) } }; error("none") }

    @Test fun pictures() {
        GameScreen("holdem", game, false).use { it.wait(900); it.shot("start") }
        val pre = yourTurn(1, PRE)
        GameScreen("holdem", game, false, save = json(pre)).use { it.wait(1200); it.shot("pre"); it.tap(.63f, .95f); it.wait(900); it.shot("hint") }
        val river = yourTurn(6, RIVER)
        GameScreen("holdem", game, true, level = 6, save = json(river)).use { it.wait(1200); it.shot("river") }
        var end = river; while (end.street != WAIT) end = if (end.toAct == 0) h.call(end) else h.bot(end)
        GameScreen("holdem", game, false, level = 6, save = json(end)).use { it.wait(1500); it.shot("showdown") }
        GameScreen("holdem", game, false, 1280, 800, 1f, endless = true, save = json(yourTurn(3, FLOP, true))).use { it.wait(1200); it.shot("desk") }
        GameScreen("holdem", game, true, 2340, 1080, 2.75f, level = 6, save = json(river)).use { it.wait(1200); it.shot("side") }
        GameScreen("holdem", game, false, 720, 1280, 2.1f, level = 6, save = json(river)).use { it.wait(1200); it.shot("small") }
        GameScreen("holdem", game, false, guide = true).use { g -> g.wait(1800); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2000); g.shot("guide$i") } }
    }
}
