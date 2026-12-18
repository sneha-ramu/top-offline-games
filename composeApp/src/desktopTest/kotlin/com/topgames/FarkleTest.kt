package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class FarkleTest {
    @Test fun scoring() {
        assertEquals(100, Farkle.worth(listOf(1))); assertEquals(50, Farkle.worth(listOf(5))); assertEquals(-1, Farkle.worth(listOf(1, 2)), "a two does not score alone")
        assertEquals(1000, Farkle.worth(listOf(1, 1, 1))); assertEquals(400, Farkle.worth(listOf(4, 4, 4))); assertEquals(800, Farkle.worth(listOf(4, 4, 4, 4))); assertEquals(1600, Farkle.worth(listOf(4, 4, 4, 4, 4)))
        assertEquals(1500, Farkle.worth(listOf(1, 2, 3, 4, 5, 6))); assertEquals(1500, Farkle.worth(listOf(2, 2, 3, 3, 6, 6))); assertEquals(2100, Farkle.worth(listOf(1, 1, 1, 1, 5, 5)))
        assertEquals(1050, Farkle.best(listOf(1, 1, 1, 5, 2, 3))); assertEquals(0, Farkle.best(listOf(2, 3, 4, 6, 6, 2))); assertFalse(Farkle.scores(listOf(2, 3, 4, 6))); assertTrue(Farkle.scores(listOf(2, 2, 3, 3, 4, 4)))
    }

    @Test fun turnFlow() {
        // Throw, set aside a one, throw the other five, bank.
        var s = Farkle.roll(Farkle.new(1, 3)); assertTrue(s.thrown); assertEquals(6, s.dice.count { it in 1..6 })
        var guard = 0; while (s.farkled && guard++ < 50) s = Farkle.roll(Farkle.pass(s).copy(turn = 0))
        val pick = Farkle.think(s, 20) as Farkle.Move.Pick; s = Farkle.chooseAll(s, pick.chosen); assertTrue(Farkle.picked(s) > 0); assertTrue(Farkle.canBank(s))
        val gain = Farkle.picked(s); val banked = Farkle.bank(s); assertEquals(gain, banked.totals[0]); assertEquals(1, banked.turn); assertFalse(banked.thrown)
        // A pick holding a die that does not score cannot be banked or thrown.
        val bad = s.copy(dice = listOf(1, 2, 3, 4, 6, 6), chosen = listOf(true, true, false, false, false, false)); assertEquals(-1, Farkle.picked(bad)); assertFalse(Farkle.canBank(bad)); assertFalse(Farkle.canRoll(bad))
        // Hot dice: all six set aside come back for a fresh throw, and the points stay in the pot.
        val hot = FarkleState(1, dice = listOf(1, 1, 1, 5, 5, 5), aside = List(6) { false }, chosen = List(6) { true }, throws = 1)
        val again = Farkle.roll(hot); assertEquals(1500, again.pot); assertTrue(again.aside.none { it }, "all six thrown again")
        // A farkle loses the turn's points.
        val bust = FarkleState(1, totals = listOf(500, 0), dice = listOf(1, 3, 3, 4, 6, 2), aside = listOf(true, false, false, false, false, false), pot = 600, farkled = true, throws = 2)
        val after = Farkle.pass(bust); assertEquals(500, after.totals[0]); assertEquals(1, after.turn); assertEquals(0, after.pot)
    }

    @Test fun lastRound() {
        // Reaching 10,000 gives everyone else one more turn, then the game ends.
        val s = FarkleState(1, totals = listOf(9900, 4000), dice = listOf(1, 2, 3, 4, 6, 6), chosen = listOf(true, false, false, false, false, false), throws = 1)
        val b = Farkle.bank(s); assertEquals(10000, b.totals[0]); assertEquals(0, b.lastFrom); assertEquals(1, b.turn); assertFalse(b.over)
        val done = Farkle.pass(b.copy(dice = List(6) { 0 })); assertTrue(done.over); assertEquals(0, Farkle.winner(done))
        // On that last turn the computer keeps throwing while it is behind.
        val chasing = FarkleState(1, totals = listOf(10000, 9000), turn = 1, dice = listOf(5, 2, 3, 4, 6, 6), chosen = listOf(true, false, false, false, false, false), lastFrom = 0, throws = 3, pot = 600)
        assertEquals(Farkle.Move.Roll, Farkle.think(chasing, 1))
    }

    @Test fun undoAndSave() {
        var s = Farkle.roll(Farkle.new(1, 8)); var guard = 0
        while ((s.farkled || !s.person) && guard++ < 100) { s = if (s.farkled) Farkle.roll(Farkle.pass(s).let { it.copy(turn = 0) }) else s }
        val pick = (Farkle.think(s, 20) as Farkle.Move.Pick).chosen; s = Farkle.bank(Farkle.chooseAll(s, pick))
        assertTrue(Farkle.canUndo(s)); val u = Farkle.undo(s); assertEquals(0, u.totals[0]); assertEquals(0, u.turn); assertTrue(u.thrown); assertEquals(1, u.helps)
        assertEquals(s, GameSaveJson.decodeFromString(FarkleState.serializer(), GameSaveJson.encodeToString(FarkleState.serializer(), s)))
    }

    private fun game(seed: Int, levels: List<Int>): FarkleState {
        var s = Farkle.new(1, seed, List(levels.size) { 2 }); var guard = 0
        while (!s.over && guard++ < 20000) {
            s = if (s.farkled) Farkle.pass(s) else when (val m = Farkle.think(s, levels[s.turn])) { is Farkle.Move.Pick -> Farkle.chooseAll(s, m.chosen); Farkle.Move.Roll -> Farkle.roll(s); Farkle.Move.Bank -> Farkle.bank(s) }
        }
        assertTrue(s.over, "the game ends"); return s
    }

    @Test fun neverStuck() { for (n in 2..4) repeat(20) { val s = game(50 + it * 3 + n, List(n) { k -> 1 + (k * 5 + it) % 18 }); assertTrue(s.totals.max() >= Farkle.GOAL) } }

    @Test fun levelsRise() {
        val t0 = System.nanoTime()
        for ((low, high) in listOf(1 to 3, 3 to 6, 6 to 10, 10 to 16)) {
            var wins = 0; val games = 1500
            for (i in 1..games) { val highFirst = i % 2 == 0; val s = game(9000 + i * 17 + low, if (highFirst) listOf(high, low) else listOf(low, high)); if (Farkle.winner(s) == (if (highFirst) 0 else 1)) wins++ }
            println("level $high beats level $low in $wins of $games (${wins * 100 / games}%)"); assertTrue(wins * 2 > games, "level $high against $low")
        }
        println("6000 games in ${(System.nanoTime() - t0) / 1_000_000} ms")
    }
}

/** Opens Farkle on pretend screens and takes pictures (SHOTS=dir). */
class FarkleScreenTest {
    private val g = GameCatalog500.byId("gomoku_five_stones")!!.copy(id = "farkle_10k_dice", title = "Farkle", subtitle = "Push your luck to 10,000")
    private fun json(s: FarkleState) = GameSaveJson.encodeToString(FarkleState.serializer(), s)
    private fun GameScreen.die(i: Int, throws: Int): Offset { val r = duelBoard("Dice tray"); val sp = com.topgames.ui.games.TrayDiceSpace(r.width, r.height, 6); val p = sp.spots(throws)[i]; return Offset(r.left + p.x, r.top + p.y) }
    private val middle by lazy { FarkleState(5, totals = listOf(3450, 4100), dice = listOf(1, 5, 3, 5, 2, 6), aside = listOf(false, false, false, false, false, false), pot = 0, throws = 9, seed = 77) }

    @Test fun start() = GameScreen("farkle", g, level = 1).use { s ->
        s.wait(1500); s.shot("start"); s.duelTap(s.duelBoard("Roll").center); s.wait(300); s.shot("tumbling"); s.wait(1400); s.shot("thrown")
        s.duelTapText("Hint"); s.wait(400); s.shot("hint")
    }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("farkle", g, dark, level = 5, save = json(middle)).use { s -> s.wait(800); s.shot("middle"); if (!dark) { s.duelTap(s.die(0, 9)); s.wait(200); s.duelTap(s.die(1, 9)); s.wait(600); s.shot("picked") } } }
    @Test fun sizes() {
        val save = json(middle); GameScreen("farkle", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(700); it.shot("desk") }
        GameScreen("farkle", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(700); it.shot("side") }; GameScreen("farkle", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(700); it.shot("small") }
    }
    @Test fun guide() = GameScreen("farkle", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun hotDiceAndBust() {
        val hot = FarkleState(3, totals = listOf(1200, 900), dice = listOf(1, 1, 1, 5, 5, 5), throws = 4, seed = 5)
        GameScreen("farkle", g, level = 3, save = json(hot)).use { s -> s.wait(700); for (i in 0..5) { s.duelTap(s.die(i, 4)); s.wait(120) }; s.wait(500); s.shot("all_six"); s.duelTap(s.duelBoard("Roll").center); s.wait(300); s.shot("hot_dice"); s.wait(1600); s.shot("after_hot") }
        // Find a seed whose next throw of two dice scores nothing.
        val seed = (1..500).first { k -> val t = Farkle.roll(FarkleState(3, totals = listOf(1200, 900), dice = listOf(1, 5, 5, 1, 2, 3), aside = listOf(true, true, true, false, false, false), chosen = listOf(false, false, false, true, false, false), pot = 200, throws = 6, seed = k)); t.farkled }
        val bust = FarkleState(3, totals = listOf(1200, 900), dice = listOf(1, 5, 5, 1, 2, 3), aside = listOf(true, true, true, false, false, false), pot = 200, throws = 6, seed = seed)
        GameScreen("farkle", g, level = 3, save = json(bust)).use { s -> s.wait(700); s.duelTap(s.die(3, 6)); s.wait(300); s.duelTap(s.duelBoard("Roll").center); s.wait(1250); s.shot("farkle"); s.wait(1800); s.shot("passed") }
    }
    @Test fun players() = GameScreen("farkle", g, level = 3).use { s ->
        s.wait(900); s.duelTapText("Players"); s.wait(900); s.shot("players"); s.duelTapText("Nobody"); s.wait(200); s.duelTapText("Start"); s.wait(900); s.shot("three")
    }
    @Test fun winTheLevel() {
        val st = FarkleState(1, totals = listOf(9950, 2000), dice = listOf(1, 2, 3, 4, 6, 6), throws = 12, seed = 31)
        // Check by the rules that the computer's last turn cannot catch up from here.
        var check = Farkle.bank(Farkle.choose(st, 0)); var guard = 0
        while (!check.over && guard++ < 500) check = if (check.farkled) Farkle.pass(check) else when (val m = Farkle.think(check, 1)) { is Farkle.Move.Pick -> Farkle.chooseAll(check, m.chosen); Farkle.Move.Roll -> Farkle.roll(check); Farkle.Move.Bank -> Farkle.bank(check) }
        assertEquals(0, Farkle.winner(check))
        GameScreen("farkle", g, level = 1, save = json(st)).use { s -> s.wait(800); s.duelTap(s.die(0, 12)); s.wait(400); s.shot("last_pick"); s.duelTap(s.duelBoard("Bank").center); s.wait(1200); s.shot("banked"); repeat(320) { s.wait(64); Thread.sleep(6) }; s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    }
    @Test fun clumsyFinger() {
        for ((n, wide) in listOf(false, true).withIndex()) GameScreen("farkle", g, dark = n == 1, w = if (wide) 1100 else 400, h = if (wide) 700 else 860, density = 1f, level = 1).use { s ->
            val r = kotlin.random.Random(39 + n); repeat(140) { val x = r.nextFloat() * .94f + .03f; val y = r.nextFloat() * .8f + .16f; if (r.nextInt(3) == 0) s.drag(x, y, r.nextFloat() * .9f + .05f, r.nextFloat() * .78f + .18f, 120) else s.tap(x, y); s.wait(40) }
            s.wait(1500); s.shot("clumsy")
        }
    }
}
