package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class ColourMatchTest {
    private val n = ColourMatch
    private fun at(mine: List<Card>, top: Card, others: Int = 5) = ColourMatch.new(1, luck = 3).let { s -> val used = mine + top; val rest = (0 until 108).map { Card(it) }.filter { it !in used }; s.copy(hands = listOf(mine) + (0..2).map { p -> rest.subList(p * others, (p + 1) * others) }, deck = rest.drop(others * 3), heap = listOf(top), colour = n.colour(top), turn = 0) }
    /** One turn of whoever is on: computers of the given skill, with calls. */
    private fun step(s0: ColourState, skill: (Int) -> Float, level: Int = 50): ColourState {
        val luck = CardRandom(s0.luck * 31 + s0.step); var s = s0; if (s.owes >= 0) return if (ColourBot.calls(level, luck)) n.call(s, s.owes) else n.forgot(s)
        val (c, k) = ColourBot.choose(ColourBot.view(s), skill(s.turn), luck); return if (c != null) n.play(s, c, if (n.colour(c) < 0) k else -1) else if (s.phase == ColourPhase.DREW) n.keep(s) else n.draw(s)
    }

    @Test fun rules() {
        val all = List(108) { Card(it) }; assertEquals(76, all.count { n.sign(it) == ColourSign.NUMBER }); for (k in 0..3) { assertEquals(listOf(1) + List(9) { 2 }, (0..9).map { v -> all.count { n.colour(it) == k && n.sign(it) == ColourSign.NUMBER && n.number(it) == v } }); for (g in listOf(ColourSign.SKIP, ColourSign.TURN, ColourSign.TWO)) assertEquals(2, all.count { n.colour(it) == k && n.sign(it) == g }) }
        assertEquals(4, all.count { n.sign(it) == ColourSign.CHOOSE }); assertEquals(4, all.count { n.sign(it) == ColourSign.FOUR }); for (k in 0..3) for (v in 0..9) { assertEquals(v, n.number(n.of(k, v))); assertEquals(k, n.colour(n.of(k, v))) }
        val mine = listOf(n.of(0, 3), n.of(1, 7), n.of(2, 4), n.of(3, ColourSign.SKIP), n.of(0, ColourSign.CHOOSE)); val s = at(mine, n.of(0, 7)); assertEquals(setOf(mine[0], mine[1], mine[4]), n.playable(s).toSet())
        val a = n.play(s, mine[0]); assertEquals(1, a.turn); assertEquals(mine[0], a.heap.last()); assertEquals(4, a.hands[0].size)
        val skip = n.play(at(listOf(n.of(0, ColourSign.SKIP), n.of(1, 1), n.of(1, 2)), n.of(0, 7)), n.of(0, ColourSign.SKIP)); assertEquals(2, skip.turn); val turn = n.play(at(listOf(n.of(0, ColourSign.TURN), n.of(1, 1), n.of(1, 2)), n.of(0, 7)), n.of(0, ColourSign.TURN)); assertEquals(3, turn.turn); assertEquals(-1, turn.way)
        val two = n.play(at(listOf(n.of(0, ColourSign.TWO), n.of(1, 1), n.of(1, 2)), n.of(0, 7)), n.of(0, ColourSign.TWO)); assertEquals(2, two.turn); assertEquals(7, two.hands[1].size)
        val pick = n.play(s, mine[4]); assertEquals(ColourPhase.CHOOSE, pick.phase); val done = n.choose(pick, 2); assertEquals(2, done.colour); assertEquals(1, done.turn); val four = n.play(at(listOf(Card(104), n.of(1, 1), n.of(1, 2)), n.of(0, 7)), Card(104), 3); assertEquals(9, four.hands[1].size); assertEquals(2, four.turn); assertEquals(3, four.colour)
        // Last card: call before or after, else two more.
        val last = at(listOf(n.of(0, 3), n.of(1, 7)), n.of(0, 7)); assertTrue(n.mayCall(last, 0)); val owes = n.play(last, n.of(0, 3)); assertEquals(0, owes.owes); assertEquals(-1, n.call(owes, 0).owes); assertEquals(3, n.forgot(owes).hands[0].size); assertEquals(-1, n.play(n.call(last, 0), n.of(0, 3)).owes)
        val out = n.play(at(listOf(n.of(0, 3)), n.of(0, 7)), n.of(0, 3)); assertEquals(ColourPhase.OVER, out.phase); assertEquals(0, out.winner); assertEquals(out.hands.sumOf { h -> h.sumOf { n.worth(it) } }, out.points[0]); assertEquals(50, n.worth(Card(100))); assertEquals(20, n.worth(n.of(1, ColourSign.TWO)))
        val draw = n.draw(at(listOf(n.of(1, 1)), n.of(0, 7))); assertEquals(2, draw.hands[0].size); assertTrue(draw.lacks[0] and 1 == 1); val next = n.round(out); assertEquals(0, next.turn); assertEquals(2, next.round); assertEquals(out.points, next.points)
        assertEquals(four, GameSaveJson.decodeFromString(ColourState.serializer(), GameSaveJson.encodeToString(ColourState.serializer(), four)))
    }

    /** The computer players are given a view without the other hands, so they cannot look. */
    @Test fun computersNeverPeek() { val fields = ColourView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet(); assertEquals(setOf("mine", "can", "colour", "counts", "lacks", "next", "before", "opposite"), fields); val s = n.new(1, luck = 8); val v = ColourBot.view(s); assertEquals(s.hands[s.turn], v.mine); assertEquals(listOf(7, 7, 7, 7), v.counts) }

    @Test fun roundsAlwaysEnd() {
        var longest = 0; for (seed in 1..3000) { var s = n.new(1, true, seed * 7919L); var i = 0; while (s.phase != ColourPhase.OVER) { s = step(s, { .7f }); assertEquals(108, (s.hands.flatten() + s.deck + s.heap).toSet().size); assertTrue(++i < 3000, "seed $seed") }; longest = maxOf(longest, i); assertEquals(0, s.hands[s.winner].size) }; println("# longest round $longest steps")
    }

    /** The hints play well, and the others grow stronger from level to level. */
    @Test fun computersGrowStronger() {
        for (level in listOf(1, 3, 6, 10, 20, 50)) {
            fun wins(me: Float) = (1..1500).count { seed -> var s = n.new(level, luck = seed * 104729L); while (!n.matchOver(s)) s = if (s.phase == ColourPhase.OVER) n.round(s) else step(s, { if (it == 0) me else ColourBot.skill(level) }, if (s.owes == 0) 99 else level); s.winner == 0 } / 15f
            println("level $level first to ${n.goal(level)}: somebody careful wins ${wins(1f)} percent, somebody careless ${wins(.0f)} percent")
        }
        assertTrue(ColourBot.skill(50) > ColourBot.skill(1))
    }

    private val game = GameCatalog500.byId("color_match_4p_classic")!!
    private fun json(s: ColourState) = GameSaveJson.encodeToString(ColourState.serializer(), s)
    private fun later(seed: Long, test: (ColourState) -> Boolean, level: Int = 1, endless: Boolean = false): ColourState { for (q in 0..4000) { var s = n.new(level, endless, seed + q); while (s.phase != ColourPhase.OVER) { if (test(s)) return s.copy(events = emptyList()); s = step(s, { .5f }) } }; error("none") }

    @Test fun pictures() {
        GameScreen("colm", game, false).use { it.wait(700); it.shot("deal"); it.wait(2600); it.shot("start") }
        val mid = later(5, { it.turn == 0 && it.phase == ColourPhase.PLAY && it.step > 24 && it.hands[0].size in 6..8 && n.playable(it).size >= 2 }); GameScreen("colm", game, false, save = json(mid)).use { it.wait(900); it.shot("mid"); it.tap(.62f, .95f); it.wait(500); it.shot("hint") }
        val many = later(50, { it.turn == 0 && it.phase == ColourPhase.PLAY && it.hands[0].size >= 14 }); GameScreen("colm", game, true, save = json(many)).use { it.wait(900); it.shot("many") }
        val choose = later(90, { it.turn == 0 && it.phase == ColourPhase.PLAY && n.playable(it).any { c -> n.colour(c) < 0 } }); GameScreen("colm", game, false, save = json(n.play(choose, n.playable(choose).first { n.colour(it) < 0 }))).use { it.wait(1100); it.shot("choose") }
        val last = later(200, { it.turn == 0 && it.phase == ColourPhase.PLAY && it.hands[0].size == 2 && n.playable(it).isNotEmpty() }); GameScreen("colm", game, true, save = json(last)).use { it.wait(900); it.shot("last"); it.tap(.12f, .95f); it.wait(64); it.shot("call") }
        val out = later(300, { it.turn == 0 && it.phase == ColourPhase.PLAY && it.hands[0].size == 1 && n.playable(it).isNotEmpty() && n.colour(it.hands[0][0]) >= 0 }, 12); GameScreen("colm", game, false, level = 12, save = json(n.play(out, out.hands[0][0]))).use { it.wait(1200); it.shot("out"); it.wait(2400); it.shot("panel") }
        val bot = later(40, { it.turn == 1 && it.phase == ColourPhase.PLAY && it.hands[2].size == 2 && it.way == 1 }); GameScreen("colm", game, false, save = json(bot)).use { for (i in 1..12) { it.wait(64); it.shot("bots$i") } }
        GameScreen("colm", game, false, 1280, 800, 1f, endless = true, save = json(later(7, { it.turn == 0 && it.phase == ColourPhase.PLAY && it.step > 20 }, endless = true))).use { it.wait(900); it.shot("desk") }
        GameScreen("colm", game, true, 2340, 1080, 2.75f, save = json(later(9, { it.turn == 0 && it.phase == ColourPhase.PLAY && it.step > 20 }))).use { it.wait(900); it.shot("side") }
        GameScreen("colm", game, false, 720, 1280, 2.1f, endless = true, save = json(later(11, { it.turn == 0 && it.phase == ColourPhase.PLAY && it.hands[0].size >= 9 }, endless = true))).use { it.wait(900); it.shot("small") }
        GameScreen("colm", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1500); g.shot("guide$i") } }
    }
}
