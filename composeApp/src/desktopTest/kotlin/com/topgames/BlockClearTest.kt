package com.topgames

import com.topgames.core.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class BlockClearTest {
    /** A careful but simple player: clears when it can, otherwise keeps the board open. */
    private fun play(s: BlockClearState): BlockLanding? {
        var best: BlockLanding? = null; var top = Int.MIN_VALUE
        s.tray.forEachIndexed { slot, p -> if (p != null) for (at in BlockClear.places(s.board, p.shape)) {
            val hit = BlockClear.place(s, slot, at / 8, at % 8)!!; val b = hit.state.board
            var holes = 0; for (i in 0 until 64) if (b[i] == 0) { val open = listOf(i - 8, i + 8, if (i % 8 > 0) i - 1 else -1, if (i % 8 < 7) i + 1 else -1).count { it in 0..63 && b[it] == 0 }; if (open == 0) holes += 4; if (open == 1) holes += 1 }
            val v = hit.cleared.size * 3 + hit.gems.values.sum() * 4 - holes * 2 - b.count { it != 0 } + (if (BlockClear.fitsAnywhere(b, 12)) 6 else 0)
            if (v > top) { top = v; best = hit }
        } }
        return best
    }

    @Test fun everyDealCanBeLaid() {
        var s = BlockClear.new(1, 9, true); var deals = 0
        repeat(700) {
            if (s.tray.all { it != null }) { deals++; assertTrue(BlockClear.allFit(s.board, s.tray.map { it!!.shape }), "deal $deals") }
            s = play(s)?.state ?: BlockClear.new(1, it, true)
        }
        assertTrue(deals > 150)
    }

    @Test fun levelsCanBeWon() {
        for (level in listOf(1, 2, 3, 4, 7, 10, 15, 20, 30, 45, 60)) {
            val wins = (1..12).count { seed -> var s = BlockClear.new(level, seed, false); var n = 0; while (!BlockClear.won(s) && n++ < 600) { s = play(s)?.state ?: if (s.swaps > 0) BlockClear.swap(s) else break }; BlockClear.won(s) }
            println("level $level won $wins of 12"); assertTrue(wins >= 8, "level $level won only $wins of 12")
        }
    }

    @Test fun linesGemsAndUndoNumbersAddUp() {
        val row = List(64) { if (it in 8..14) 13 else 0 }
        val s = BlockClearState(1, row, listOf(BlockPiece(0, 2, mapOf(0 to 2)), BlockPiece(0, 1), null), goal = mapOf(1 to 9, 2 to 1))
        val hit = assertNotNull(BlockClear.place(s, 0, 1, 7))
        assertEquals((8..15).toSet(), hit.cleared); assertEquals(mapOf(1 to 7, 2 to 1), hit.gems); assertEquals(mapOf(1 to 2, 2 to 0), hit.state.goal)
        assertTrue(hit.swept); assertEquals(1 + 10 + 300, hit.points); assertNull(BlockClear.place(s, 0, 1, 3), "taken cell")
        assertEquals(s, GameSaveJson.decodeFromString(BlockClearState.serializer(), GameSaveJson.encodeToString(BlockClearState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("block_clear")!!
        for (dark in listOf(false, true)) GameScreen("block", g, dark, level = if (dark) 9 else 2).use { s ->
            s.wait(700); s.shot("start"); s.drag(.5f, .80f, .5f, .55f) { s.shot("drag") }; s.wait(500); s.shot("laid")
            for (x in listOf(.18f, .82f, .5f, .18f, .82f)) { s.drag(x, .80f, x, .62f, 160); s.wait(200) }; s.shot("later")
        }
        // One move from a clear, to see it burst.
        val near = BlockClearState(5, List(64) { if (it / 8 in 5..6 && it % 8 != 4) (it % 7 + 1) + (if (it % 3 == 0) 10 else 0) else 0 }, listOf(null, BlockPiece(2, 5), BlockPiece(12, 3)), goal = mapOf(1 to 9, 2 to 4), score = 420, combo = 2)
        GameScreen("block", g, false, level = 5, save = GameSaveJson.encodeToString(BlockClearState.serializer(), near)).use { s ->
            s.wait(700); s.shot("near"); s.drag(.5f, .80f, .555f, .705f, 200) { s.shot("aim") }; s.wait(60); s.shot("burst"); s.wait(240); s.shot("burst2")
        }
        GameScreen("block", g, false, 1280, 800, 1f, endless = true).use { it.wait(700); it.shot("desk") }
        GameScreen("block", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(700); it.shot("side") }
        GameScreen("block", g, false, 720, 1280, 2.1f, level = 9).use { it.wait(700); it.shot("small") }
        GameScreen("block", g, false, guide = true).use { it.wait(1900); it.shot("guide") }
    }
}
