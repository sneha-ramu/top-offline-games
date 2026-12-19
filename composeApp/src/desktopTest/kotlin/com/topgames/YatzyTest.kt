package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class YatzyTest {
    @Test fun boxesAreWorthWhatTheSheetSays() {
        fun w(b: Int, vararg d: Int) = Yatzy.worth(b, d.toList())
        assertEquals(9, w(2, 3, 3, 3, 1, 2)); assertEquals(0, w(5, 1, 2, 3, 4, 5))
        assertEquals(12, w(Yatzy.PAIR, 6, 6, 5, 5, 1)); assertEquals(22, w(Yatzy.TWO_PAIRS, 6, 6, 5, 5, 1)); assertEquals(0, w(Yatzy.TWO_PAIRS, 4, 4, 4, 4, 1)); assertEquals(16, w(Yatzy.TWO_PAIRS, 3, 3, 3, 5, 5))
        assertEquals(9, w(Yatzy.THREE, 3, 3, 3, 3, 2)); assertEquals(12, w(Yatzy.FOUR, 3, 3, 3, 3, 3)); assertEquals(0, w(Yatzy.FOUR, 3, 3, 3, 2, 2))
        assertEquals(15, w(Yatzy.SMALL, 5, 4, 3, 2, 1)); assertEquals(0, w(Yatzy.SMALL, 2, 3, 4, 5, 6)); assertEquals(20, w(Yatzy.LARGE, 6, 4, 5, 2, 3))
        assertEquals(19, w(Yatzy.HOUSE, 5, 5, 3, 3, 3)); assertEquals(0, w(Yatzy.HOUSE, 5, 5, 5, 5, 5)); assertEquals(0, w(Yatzy.HOUSE, 5, 5, 3, 3, 1))
        assertEquals(17, w(Yatzy.CHANCE, 1, 2, 3, 5, 6)); assertEquals(50, w(Yatzy.YATZY, 2, 2, 2, 2, 2)); assertEquals(0, w(Yatzy.YATZY, 2, 2, 2, 2, 1))
        val sheet = listOf(3, 6, 9, 12, 15, 18) + List(9) { 0 }; assertEquals(63, Yatzy.upper(sheet)); assertEquals(50, Yatzy.bonus(sheet)); assertEquals(113, Yatzy.total(sheet))
        assertFalse(Yatzy.bonusOpen(listOf(0, 0, 0, 0, 0, -1) + List(9) { -1 })); assertTrue(Yatzy.bonusOpen(List(15) { -1 }))
    }

    @Test fun aTurnGoesThrowHoldThrowWrite() {
        var s = Yatzy.new(1, 77, listOf(1, 2)); assertFalse(Yatzy.canHold(s)); assertFalse(Yatzy.open(s, 0))
        s = Yatzy.roll(s); assertEquals(1, s.rolls); assertTrue(s.dice.all { it in 1..6 })
        val first = s.dice; s = Yatzy.hold(s, 0); s = Yatzy.hold(s, 3); s = Yatzy.roll(s)
        assertEquals(first[0], s.dice[0]); assertEquals(first[3], s.dice[3]); assertEquals(2, s.rolls)
        s = Yatzy.roll(s); assertEquals(3, s.rolls); assertFalse(Yatzy.canRoll(s)); assertEquals(s, Yatzy.roll(s))
        val worth = Yatzy.worth(Yatzy.CHANCE, s.dice); val before = s
        s = Yatzy.score(s, Yatzy.CHANCE); assertEquals(worth, s.sheets[0][Yatzy.CHANCE]); assertEquals(1, s.turn); assertEquals(0, s.rolls)
        assertTrue(Yatzy.canUndo(s)); val back = Yatzy.undo(s); assertEquals(before.copy(helps = 1, back = null), back.copy(back = null))
        // The computer's turn does not take undo away; a person throwing again does.
        repeat(3) { if (Yatzy.canRoll(s)) s = Yatzy.roll(s) }; s = Yatzy.score(s, Yatzy.CHANCE); assertTrue(Yatzy.canUndo(s)); s = Yatzy.roll(s); assertFalse(Yatzy.canUndo(s))
        // All held: no throw.
        var t = Yatzy.roll(Yatzy.new(1, 3)); for (i in 0..4) t = Yatzy.hold(t, i); assertFalse(Yatzy.canRoll(t))
    }

    private fun playOut(seats: List<Int>, strengths: List<Int>, seed: Int): YatzyState {
        var s = Yatzy.new(1, seed, seats); var steps = 0
        while (!s.over) {
            steps++; assertTrue(steps < 400, "the game never got stuck")
            s = when (val m = Yatzy.think(s, strengths[s.turn])) {
                is Yatzy.Move.Roll -> { assertTrue(Yatzy.canRoll(s)); Yatzy.roll(s) }
                is Yatzy.Move.Keep -> { assertTrue(Yatzy.canHold(s)); Yatzy.roll(Yatzy.holdAll(s, m.held)).also { r -> for (i in 0..4) if (m.held[i]) assertEquals(s.dice[i], r.dice[i]) } }
                is Yatzy.Move.Fill -> { assertTrue(Yatzy.open(s, m.box), "box ${m.box} is free"); Yatzy.score(s, m.box) }
            }
        }
        return s
    }

    /** Games always end with full sheets, and better computers score more and beat weaker ones. */
    @Test fun computersGrowStronger() {
        val means = listOf(1, 3, 6, 10, 16).associateWith { lv -> (1..120).map { Yatzy.total(playOut(listOf(2), listOf(lv), it * 3 + lv).sheets[0]) }.average() }
        for ((lv, m) in means) println("level $lv scores ${"%.1f".format(m)} on average")
        assertTrue(means[16]!! >= 205, "the best computer plays well (${means[16]})"); assertTrue(means[1]!! < means[6]!!)
        for ((low, high) in listOf(1 to 3, 3 to 6, 6 to 10, 10 to 16)) {
            var wins = 0; var games = 0
            for (i in 1..240) { val s = playOut(listOf(2, 2), if (i % 2 == 0) listOf(low, high) else listOf(high, low), 5000 + i * 11 + low); val w = Yatzy.winner(s); if (w >= 0) { games++; if ((w == 1) == (i % 2 == 0)) wins++ } }
            println("level $high beats level $low in $wins of $games"); assertTrue(wins * 2 > games, "level $high against $low")
        }
        val s = playOut(listOf(2, 2, 2, 2), listOf(4, 8, 12, 16), 9); assertTrue(s.over && s.sheets.size == 4)
    }

    @Test fun hintsAreTheBestComputer() {
        var s = Yatzy.roll(Yatzy.new(1, 101)); val h = Yatzy.hint(s); assertTrue(h is Yatzy.Move.Keep || h is Yatzy.Move.Fill)
        // Five alike on an empty sheet: write the Yatzy.
        s = s.copy(dice = listOf(4, 4, 4, 4, 4), rolls = 1); assertTrue((Yatzy.hint(s) as Yatzy.Move.Fill).box == Yatzy.YATZY)
        // A large straight with throws left: keep it.
        s = s.copy(dice = listOf(2, 3, 4, 5, 6), rolls = 1); assertEquals(Yatzy.LARGE, (Yatzy.hint(s) as Yatzy.Move.Fill).box)
    }

    @Test fun savesAndFinishes() {
        val s = playOut(listOf(1, 2), listOf(9, 9), 4); assertTrue(s.over); val w = Yatzy.winner(s); if (w >= 0) assertEquals(1, s.wins[w])
        val mid = Yatzy.roll(Yatzy.new(3, 8)); assertEquals(mid, GameSaveJson.decodeFromString(YatzyState.serializer(), GameSaveJson.encodeToString(YatzyState.serializer(), mid)))
        val n = Yatzy.next(s.copy(strength = 5), true, 2); assertEquals(7, n.strength); assertTrue(n.sheets.all { sh -> sh.all { it < 0 } })
    }
}

/** Opens Yatzy on pretend screens and takes pictures (SHOTS=dir). */
class YatzyScreenTest {
    private val g = GameCatalog500.byId("yatzy_dice")!!
    private fun json(s: YatzyState) = GameSaveJson.encodeToString(YatzyState.serializer(), s)
    private fun mid(level: Int): YatzyState {
        var s = Yatzy.new(level, 12, listOf(1, 2)); var n = 0
        while (n < 14) { s = when (val m = Yatzy.think(s, 12)) { is Yatzy.Move.Roll -> Yatzy.roll(s); is Yatzy.Move.Keep -> Yatzy.roll(Yatzy.holdAll(s, m.held)); is Yatzy.Move.Fill -> { n++; Yatzy.score(s, m.box) } } }
        s = Yatzy.roll(s); return Yatzy.hold(Yatzy.hold(s, 1), 3)
    }

    @Test fun firstTrayTapRollsAndNextTapOnlyHolds() = GameScreen("yatzy", g, level = 1).use { s ->
        fun saved() = GameSaveJson.decodeFromString(
            YatzyState.serializer(), assertNotNull(s.store.loadGameJson(s.store.saveSlotFor(g.id)))
        )
        s.wait(1200)
        val tray = s.duelBoard("Dice tray")
        s.duelTap(tray.center)
        s.wait(1800)
        val rolled = saved()
        assertEquals(1, rolled.rolls)
        assertTrue(rolled.dice.all { it in 1..6 })
        s.duelTap(tray.center)
        s.wait(500)
        assertEquals(1, saved().rolls)
        assertEquals(rolled.dice, saved().dice)
    }

    @Test fun start() = GameScreen("yatzy", g, level = 1).use { s ->
        s.wait(1200); s.shot("start"); s.duelTapText("Roll"); s.wait(420); s.shot("tumbling"); s.wait(1200); s.shot("thrown")
        val t = s.duelBoard("Dice tray"); s.duelTap(t.center); s.wait(500); s.shot("held")
    }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("yatzy", g, dark, level = 4, save = json(mid(4))).use { s -> s.wait(900); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(mid(4)); GameScreen("yatzy", g, false, 1280, 800, 1f, level = 4, save = save).use { it.wait(900); it.shot("desk") }
        GameScreen("yatzy", g, true, 2340, 1080, 2.75f, level = 4, save = save).use { it.wait(900); it.shot("side") }; GameScreen("yatzy", g, false, 720, 1280, 2.1f, level = 4, save = save).use { it.wait(900); it.shot("small") }
    }
    @Test fun guide() = GameScreen("yatzy", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun winTheLevel() {
        // One box left for each; your last throw is a Yatzy.
        val full = List(15) { if (it == Yatzy.YATZY) -1 else listOf(3, 6, 9, 12, 15, 18, 10, 14, 12, 8, 15, 20, 18, 22, 0)[it] }
        val save = YatzyState(1, listOf(1, 2), listOf(full, full.mapIndexed { i, v -> if (i == Yatzy.YATZY) 0 else v }), 0, listOf(5, 5, 5, 5, 5), List(5) { false }, 1, 9, 30)
        GameScreen("yatzy", g, level = 1, save = json(save)).use { s -> s.wait(600); s.duelTap(s.duelBoard("Yatzy: would").center); s.wait(300); s.shot("chosen"); s.duelTap(s.duelBoard("Yatzy: would").center); s.wait(500); s.shot("scored"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    }
    @Test fun players() = GameScreen("yatzy", g).use { s ->
        s.tap(.62f, .948f); s.wait(1400); s.shot("players_ask"); s.duelTapText("Start"); s.wait(800)
        s.duelTapText("Roll"); s.wait(1600); s.shot("players")
    }
}
