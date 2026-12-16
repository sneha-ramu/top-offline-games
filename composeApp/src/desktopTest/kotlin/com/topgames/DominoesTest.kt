package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class DominoesTest {
    @Test fun dealAndRules() {
        for (n in 2..4) {
            val r = DominoesRound(n, 7, -1); val per = if (n == 2) 7 else 5
            assertTrue(r.hands.all { it.size == per }); assertEquals(28 - per * n, r.yard.size)
            assertEquals((0 until 28).toSet(), (r.hands.flatten() + r.yard).toSet())
            // The highest double (or heaviest tile) opens.
            val best = r.hands.flatten().maxBy { val (a, b) = Dominoes.pair(it); if (a == b) 100 + a else a + b }; assertTrue(best in r.hands[r.turn])
        }
    }

    /** Thousands of random rounds: every tile is somewhere exactly once, the line always matches, and the points are right. */
    @Test fun roundsStayTrue() {
        val rng = Random(8)
        repeat(2500) { g ->
            val n = 2 + g % 3; val r = DominoesRound(n, g + 1, -1); var steps = 0
            while (!r.over) {
                val all = r.legal(); assertTrue(all.isNotEmpty())
                if (all[0] < Dominoes.DRAW) assertTrue(all.all { it < Dominoes.DRAW }) else assertEquals(1, all.size)
                r.play(all.random(rng)); steps++; assertTrue(steps < 400)
                val line = (r.left.reversed().map { it.tile } + listOf(r.first).filter { it >= 0 } + r.right.map { it.tile })
                assertEquals(28, line.size + r.hands.sumOf { it.size } + r.yard.size); assertEquals(28, (line + r.hands.flatten() + r.yard).toSet().size)
                // Neighbours touch with the same number.
                var e = if (r.first >= 0) Dominoes.pair(r.first).second else -1; for (pl in r.right) { assertEquals(e, pl.inner); e = pl.outer }
                e = if (r.first >= 0) Dominoes.pair(r.first).first else -1; for (pl in r.left) { assertEquals(e, pl.inner); e = pl.outer }
            }
            if (r.winner >= 0) assertEquals((0 until n).filter { it != r.winner }.sumOf { r.pips(it) }, r.points)
            if (!r.blocked) assertTrue(r.hands[r.winner].isEmpty())
        }
    }

    /** Plays [rounds] rounds, each deal twice with the seats swapped so luck evens out, between a strong side and a weak side (each seat its own strength) and returns the strong side's share of points. */
    private fun share(players: Int, strong: Int, weak: Int, rounds: Int, seed: Int): Pair<Int, Int> {
        var a = 0; var b = 0
        for (i in 0 until rounds) {
            val r = DominoesRound(players, seed * 1000 + i / 2, -1); val swap = i % 2 == 1; var n = 0
            while (!r.over && n++ < 400) { val p = r.turn; val lvl = if ((p % 2 == 0) != swap) strong else weak; r.play(Dominoes.think(r, lvl, seed + i * 31 + n)) }
            if (r.winner >= 0) { if ((r.winner % 2 == 0) != swap) a += r.points else b += r.points }
        }
        return a to b
    }
    @Test fun levelsRiseGently() {
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) {
            val n = if (high <= 13) 160 else if (high <= 19) 120 else 80
            val (a, b) = share(2, high, low, n, low); println("level $high takes $a points to $b from level $low over $n rounds"); assertTrue(a > b, "level $high against $low")
        }
        val r = DominoesRound(4, 3, -1); for (level in listOf(1, 20, 40)) { val t = System.nanoTime(); Dominoes.think(r, level, 1); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = Dominoes.new(1, 5, 3); var n = 0
        while (n < 12 && !Dominoes.round(s).over) { s = Dominoes.play(s, Dominoes.think(s, 1)); n++ }
        if (Dominoes.canUndo(s)) { val u = Dominoes.undo(s); assertEquals(0, Dominoes.round(u).turn); assertTrue(u.moves.size < s.moves.size) }
        assertEquals(s, GameSaveJson.decodeFromString(DominoesState.serializer(), GameSaveJson.encodeToString(DominoesState.serializer(), s)))
        // Scores go to the winner of the round.
        var t = Dominoes.new(1, 9, 2); while (!Dominoes.round(t).over) t = Dominoes.play(t, Dominoes.think(t, 10))
        val r = Dominoes.round(t); val next = Dominoes.nextRound(t, 77); if (r.winner >= 0) assertEquals(r.points, next.scores[r.winner]); assertEquals(2, next.round); assertTrue(next.moves.isEmpty())
    }
}

/** Opens Dominoes on pretend screens and takes pictures (SHOTS=dir). */
class DominoesScreenTest {
    private val g = GameCatalog500.byId("dominoes_draw")!!
    private fun json(s: DominoesState) = GameSaveJson.encodeToString(DominoesState.serializer(), s)
    private fun play(s0: DominoesState, n: Int): DominoesState { var s = s0; var k = 0; while (k < n && !Dominoes.round(s).over) { s = Dominoes.play(s, Dominoes.think(s, 8)); k++ }; return s }
    private fun middleOf(players: Int) = (1..60).map { play(Dominoes.new(5, it, players), 14) }.first { val r = Dominoes.round(it); !r.over && r.turn == 0 && r.legal().any { m -> m < Dominoes.DRAW } && r.count >= 6 }

    @Test fun start() = GameScreen("dominoes", g, level = 1).use { s -> s.wait(1500); s.shot("start"); repeat(60) { s.wait(64); Thread.sleep(10) }; s.shot("later") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("dominoes", g, dark, level = 5, save = json(middleOf(2))).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun four() = GameScreen("dominoes", g, level = 5, save = json(middleOf(4))).use { s -> s.wait(700); s.shot("four") }
    @Test fun three() = GameScreen("dominoes", g, level = 5, save = json(middleOf(3))).use { s -> s.wait(700); s.shot("three") }
    @Test fun sizes() {
        val save = json(middleOf(3)); GameScreen("dominoes", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("dominoes", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("dominoes", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("dominoes", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }

    /** The person's tile on screen, from the same layout the table uses. */
    private fun GameScreen.handTile(st: DominoesState, t: Int): Offset {
        val r = duelBoard("Dominoes table"); val w = r.width; val h = r.height; val e = minOf(w, h) * .03f
        val zoneTop = h - e - minOf(h * .21f, w * .26f); val zoneH = minOf(h * .21f, w * .26f); val hand = Dominoes.round(st).hands[0]; val n = hand.size
        val sz = minOf(zoneH * .40f, ((w - 2 * e) * .96f) / (n * 1.12f)); val span = sz * 1.12f * n; val i = hand.indexOf(t)
        return Offset(r.left + w / 2 - span / 2 + sz * 1.12f * (i + .5f), r.top + zoneTop + zoneH / 2 + sz * .1f)
    }
    @Test fun playATile() {
        // A position where my only plays use one tile at one end, so a single touch plays it.
        val st = (1..200).map { play(Dominoes.new(5, it, 2), 6) }.first { val r = Dominoes.round(it); !r.over && r.turn == 0 && r.legal().size == 1 && r.legal()[0] < Dominoes.DRAW }
        GameScreen("dominoes", g, level = 5, save = json(st)).use { s ->
            s.wait(600); s.shot("before"); val m = Dominoes.round(st).legal()[0]; s.duelTap(s.handTile(st, m / 2)); s.wait(200); s.shot("flying"); s.wait(800)
            val saved = GameSaveJson.decodeFromString(DominoesState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("dominoes_draw"))!!)
            assertEquals(st.moves + m, saved.moves.take(st.moves.size + 1)); s.shot("played")
        }
    }
    @Test fun winTheLevel() {
        // One round left: I lead the match and have a single tile, which fits.
        val st = (1..400).asSequence().map { var s = Dominoes.new(1, it, 2).copy(scores = listOf(48, 10, 0, 0), target = 50); var k = 0
            while (k++ < 80) { val r = Dominoes.round(s); if (r.over) break; if (r.turn == 0 && r.hands[0].size == 1 && r.legal()[0] < Dominoes.DRAW) return@map s; s = Dominoes.play(s, Dominoes.think(s, if (r.turn == 0) 14 else 1)) }; null }.filterNotNull().first()
        GameScreen("dominoes", g, level = 1, save = json(st)).use { s ->
            s.wait(500); val m = Dominoes.round(st).legal()[0]; s.duelTap(s.handTile(st, m / 2)); s.wait(3200); s.shot("round")
            s.duelTapText("Finish"); s.wait(200)
            s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel)
        }
    }
    @Test fun twoPlayers() = GameScreen("dominoes", g).use { s -> s.tap(.62f, .948f); s.wait(1800); s.shot("pass"); runCatching { s.duelTapText("Show my tiles") }; s.wait(600); s.shot("friends") }
}
