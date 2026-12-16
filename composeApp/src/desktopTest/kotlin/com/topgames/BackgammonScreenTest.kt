package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.BackSpace
import androidx.compose.ui.geometry.Offset
import kotlin.test.*

/** Opens backgammon on pretend screens and takes pictures (SHOTS=dir). */
class BackgammonScreenTest {
    private val g = GameCatalog500.byId("backgammon_classic")!!
    private fun json(s: BackState) = GameSaveJson.encodeToString(BackState.serializer(), s)
    private val sp = BackSpace(1014f, 1014f / .96f)
    private fun spot(p: Offset) = (33 + p.x) / 1080f to (1167 - sp.h / 2 + p.y) / 2340f
    private fun GameScreen.hit(s: BackState, p: Int, n: Int = s.men[0][p].coerceAtLeast(1)) { val (x, y) = spot(sp.man(0, p, n - 1, n)); tap(x, y) }
    private fun men(vararg p: Pair<Int, Int>) = List(26) { i -> p.filter { it.first == i }.sumOf { it.second } }
    private fun at(me: List<Int>, you: List<Int>, vararg dice: Int, level: Int = 1) = BackState(level, listOf(me, you), dice = dice.toList(), thrown = if (dice.isEmpty()) emptyList() else listOf(dice[0], dice.last()), turns = 9)
    private val middle = at(men(24 to 1, 20 to 2, 13 to 3, 8 to 3, 6 to 4, 5 to 2), men(25 to 1, 18 to 2, 13 to 4, 8 to 2, 6 to 4, 4 to 2), 4, 3)
    private val homeRun = at(men(0 to 13, 2 to 2), men(0 to 9, 1 to 3, 4 to 3), 5, 3)

    @Test fun start() = GameScreen("backgammon", g, level = 1).use { s -> s.wait(700); s.shot("opening"); s.wait(2000); s.shot("start") }
    @Test fun moves() { val st = at(Backgammon.Start, Backgammon.Start, 3, 1); GameScreen("backgammon", g, level = 1, save = json(st)).use { s -> s.wait(600); s.shot("turn"); s.hit(st, 8); s.wait(300); s.shot("chosen"); val (x, y) = spot(sp.man(0, 5, 0, 1)); s.tap(x, y); s.wait(150); s.shot("moving"); s.wait(700); s.shot("after"); val (a, b) = spot(sp.man(0, 6, 4, 5)); val (c, d) = spot(sp.man(0, 5, 1, 2)); s.drag(a, b, c, d) { s.shot("drag") }; s.wait(800); s.shot("done") } }
    @Test fun hit() { val st = at(men(24 to 2, 13 to 5, 8 to 3, 6 to 5), men(20 to 1, 24 to 1, 13 to 5, 8 to 3, 6 to 5), 3, 1); GameScreen("backgammon", g, level = 1, save = json(st)).use { s -> s.wait(500); s.hit(st, 8); s.wait(250); val (x, y) = spot(sp.man(0, 5, 0, 1)); s.tap(x, y); s.wait(480); s.shot("hit"); s.wait(800); s.shot("bar") } }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("backgammon", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(500); s.shot("middle"); if (!dark) { s.tap(.38f, .948f); repeat(30) { s.wait(64); Thread.sleep(40) }; s.shot("hint") } } }
    @Test fun bearingOffWins() = GameScreen("backgammon", g, level = 1, save = json(homeRun)).use { s -> s.wait(500); s.shot("home"); repeat(2) { s.hit(homeRun, 2, 2 - it); s.wait(300); val (x, y) = spot(sp.man(0, 0, 4, 15)); s.tap(x, y); s.wait(900) }; s.shot("off"); s.wait(4000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    @Test fun computerPlays() = GameScreen("backgammon", g, level = 3, save = json(BackState(3, turn = 1, turns = 3, seed = 4))).use { s -> s.wait(1200); s.shot("rolls"); repeat(90) { s.wait(64); Thread.sleep(6) }; s.shot("yours") }
    @Test fun cube() = GameScreen("backgammon", g, endless = true, save = json(middle.copy(dice = emptyList(), thrown = emptyList(), cube = 2, owner = 0, endless = true, strength = 6))).use { s -> s.wait(600); s.shot("double") }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("backgammon", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(500); it.shot("desk") }
        GameScreen("backgammon", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(500); it.shot("side") }; GameScreen("backgammon", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("backgammon", g, guide = true).use { s -> s.wait(1300); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1700); s.shot("guide$i") } }
    /** Two players by touch: throw, move man after man, end the turn. The round must go on without sticking. */
    @Test fun twoPlayers() = GameScreen("backgammon", g).use { s ->
        s.tap(.62f, .948f); s.wait(3200)
        fun now() = GameSaveJson.decodeFromString(BackState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("backgammon_classic__friends"))!!);
        var t = 0
        while (now().turns < 12 && now().winner < 0) {
            val n = now(); val me = n.turn; if (n.offered) break; val legal = Backgammon.legal(n)
            if (n.thrown.isEmpty()) s.tap(.5f, .35f) else if (legal.isNotEmpty()) { val st = legal[(t * 7) % legal.size]; val c = n.men[me][st.from]; val (x, y) = spot(sp.man(me, st.from, c - 1, c)); val k = n.men[me][st.to]; val (p, q) = spot(sp.man(me, st.to, k, k + 1)); s.drag(x, y, p, q); s.wait(900); assertNotEquals(n.men, now().men, "the drag $st did not move a man") }
            else { val a = spot(sp.dice(1 - me, 0)); val b = spot(sp.dice(1 - me, 1)); s.tap((a.first + b.first) / 2, a.second) }
            s.wait(1300); t++; assertTrue(t < 140, "the round stands still at turn ${n.turns}")
        }
        s.shot("friends")
    }
}
