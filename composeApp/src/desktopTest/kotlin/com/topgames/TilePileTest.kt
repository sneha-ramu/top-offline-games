package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class TilePileTest {
    private val game get() = GameCatalog500.byId("mahjong_3d_triple")!!

    /** Plays by the hint until the pile is gone; true when it clears. */
    private fun solveByHint(s0: TilePileState): Boolean { var s = s0; val way = TilePile.solve(s, 60_000) ?: return false; for (id in way) s = TilePile.take(s, id)!!.state; return TilePile.won(s) }

    @Test fun everyPileIsWholeAndResting() {
        for (level in (1..40) + listOf(80, 200)) { val s = TilePile.new(level, false, 0)
            assertTrue(s.isUsable, "level $level"); assertEquals(0, s.tiles.size % 3); assertEquals(s.tiles.size, s.tiles.map { it.id }.toSet().size)
            for (t in s.tiles) { if (t.z > 0) assertTrue(s.tiles.any { it.z == t.z - 1 && kotlin.math.abs(it.gx - t.gx) < 2 && kotlin.math.abs(it.gy - t.gy) < 2 }, "level $level tile ${t.id} floats")
                assertTrue(s.tiles.none { it !== t && it.z == t.z && kotlin.math.abs(it.gx - t.gx) < 2 && kotlin.math.abs(it.gy - t.gy) < 2 }, "level $level tile ${t.id} overlaps") }
            assertTrue(s.tiles.groupingBy { it.kind }.eachCount().values.all { it % 3 == 0 }, "threes of each kind") }
    }

    @Test fun pilesGrowAndUseMoreSigns() { val a = TilePile.new(1, false, 0); val b = TilePile.new(30, false, 0); assertTrue(b.tiles.size > a.tiles.size * 2); assertTrue(b.kinds > a.kinds); assertTrue(b.tiles.maxOf { it.z } >= 2, "layers") }

    @Test fun everyPileCanBeCleared() { for (level in (1..25) + listOf(60, 120)) assertTrue(solveByHint(TilePile.new(level, false, 0)), "level $level") }

    @Test fun endlessKeepsGoing() { var s = TilePile.new(1, true, 7); repeat(6) { assertTrue(solveByHint(s), "pile ${s.piles}"); s = TilePile.nextPile(s) } }

    @Test fun onlyFreeTilesCanBeTaken() { val s = TilePile.new(10, false, 0); val covered = s.tiles.first { !TilePile.free(s.tiles, it) }; assertNull(TilePile.take(s, covered.id)); val free = s.tiles.first { TilePile.free(s.tiles, it) }; assertNotNull(TilePile.take(s, free.id)) }

    @Test fun threeAlikeClearAndAFullTrayLoses() {
        var s = TilePile.new(12, false, 0); val rng = Random(3); var cleared = false; var k = 0
        while (!TilePile.over(s) && k++ < 400) { val f = TilePile.freeTiles(s.tiles); val pick = f.firstOrNull { c -> s.tray.any { it.kind == c.kind } && k % 3 != 0 } ?: f[rng.nextInt(f.size)]; val t = TilePile.take(s, pick.id)!!; if (t.trio.isNotEmpty()) { cleared = true; assertTrue(t.trio.all { it.kind == t.tile.kind }) }; s = t.state }
        assertTrue(cleared); assertTrue(TilePile.over(s)); if (!TilePile.won(s)) assertEquals(TilePile.TRAY, s.tray.size)
        assertNull(TilePile.take(s, s.tiles.firstOrNull()?.id ?: -1), "nothing after the end")
    }

    @Test fun undoPutsTheTileBack() { val s = TilePile.new(5, false, 0); val f = TilePile.freeTiles(s.tiles).first(); val a = TilePile.take(s, f.id)!!.state; val b = TilePile.undo(a)!!
        assertEquals(s.tiles.toSet(), b.tiles.toSet()); assertTrue(b.tray.isEmpty()); assertEquals(s.undos - 1, b.undos); assertEquals(1, b.helps) }

    @Test fun shuffleKeepsTheKindsAndUsesAHelp() { val s = TilePile.new(15, false, 0); val n = TilePile.shuffle(s, 4)!!; assertEquals(s.tiles.map { it.kind }.sorted(), n.tiles.map { it.kind }.sorted()); assertEquals(0, n.shuffles); assertEquals(1, n.helps); assertNull(TilePile.shuffle(n, 5)) }

    @Test fun starsFollowHelps() { val s = TilePile.new(3, false, 0); assertEquals(3, TilePile.stars(s)); assertEquals(2, TilePile.stars(s.copy(helps = 2))); assertEquals(1, TilePile.stars(s.copy(helps = 3))) }

    @Test fun saveCarriesOn() { val s = TilePile.take(TilePile.new(9, false, 0), TilePile.freeTiles(TilePile.new(9, false, 0).tiles).first().id)!!.state; assertEquals(s, GameSaveJson.decodeFromString(TilePileState.serializer(), GameSaveJson.encodeToString(TilePileState.serializer(), s))) }

    @Test fun playOnScreen() {
        val g = game
        GameScreen("pile", g, false).use { s -> s.wait(1600); s.shot("start"); s.tap(.5f, .42f); s.wait(120); s.shot("flying"); s.wait(500); s.tap(.42f, .48f); s.wait(500); s.tap(.58f, .48f); s.wait(500); s.tap(.5f, .52f); s.wait(900); s.shot("tray")
            s.drag(.3f, .5f, .7f, .55f, 300); s.wait(500); s.shot("turned") }
        for (l in listOf(8, 20, 45)) GameScreen("pile$l", g, l == 20, level = l).use { s -> s.wait(2200); s.shot("start") }
        GameScreen("pile", g, false, level = 6).use { s -> s.wait(1600); s.tap(.37f, .95f); s.wait(500); s.shot("hint") }
        GameScreen("pile", g, true, endless = true).use { s -> s.wait(1800); s.shot("endless") }
        GameScreen("pile", g, false, 1280, 800, 1f, level = 9).use { s -> s.wait(1800); s.shot("desk") }
        GameScreen("pile", g, true, 2340, 1080, 2.75f, level = 10).use { s -> s.wait(1800); s.shot("side") }
        GameScreen("pile", g, false, 720, 1280, 2.1f, level = 11).use { s -> s.wait(1800); s.shot("small") }
        GameScreen("pile", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
