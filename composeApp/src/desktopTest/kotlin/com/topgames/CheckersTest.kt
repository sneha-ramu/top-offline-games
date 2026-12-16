package com.topgames

import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class CheckersTest {
    private fun count(b: CheckersBoard, depth: Int): Long { if (depth == 0) return 1; return b.moves().sumOf { m -> val c = b.copy(); c.play(m); count(c, depth - 1) } }

    /** The known numbers of move sequences from the start of English draughts. */
    @Test fun everyMoveIsCounted() = assertEquals(listOf(7L, 49L, 302L, 1469L, 7361L, 36768L, 179740L), (1..7).map { count(CheckersBoard(), it) })

    private fun set(vararg p: Pair<Int, Int>, dark: Boolean = true) = CheckersBoard(IntArray(32).also { a -> for ((s, v) in p) a[s] = v }, dark)

    @Test fun jumpsAreForcedAndGoOn() {
        // A dark man at 9 with light men at 13 and 22: both must be jumped in one move.
        val a = CheckersBoard.step; val one = a[9 * 4 + 1]; val land = a[one * 4 + 1]; val two = a[land * 4 + 0]; val land2 = a[two * 4 + 0]
        val b = set(9 to 1, 0 to 1, one to 3, two to 3); val all = b.moves(); assertEquals(1, all.size); assertEquals(listOf(9, land, land2), all[0].path.toList()); assertEquals(2, all[0].taken.size)
        b.play(all[0]); assertEquals(0, b.sq[one] + b.sq[two]); assertTrue(b.moves().isEmpty(), "light has nothing left and loses")
    }
    @Test fun aNewKingStopsJumping() {
        val st = CheckersBoard.step; val from = 21; val over = st[from * 4 + 1]; val top = st[over * 4 + 1]; assertTrue(top >= 28)
        val next = st[top * 4 + 3]; val b = set(from to 1, over to 3, next to 3); val m = b.moves().single { it.taken.isNotEmpty() && it.path.last() == top }; assertEquals(2, m.path.size); b.play(m); assertEquals(2, b.sq[top])
    }
    @Test fun kingsGoBothWays() { val b = set(13 to 2, 30 to 3); assertEquals(4, b.moves().size); assertEquals(2, set(13 to 1, 30 to 3).moves().size); assertEquals(2, set(17 to 3, 1 to 1, dark = false).moves().size) }

    private fun game(seed: Int, a: (CheckersState, CheckersBoard, Random) -> List<Int>, b: (CheckersState, CheckersBoard, Random) -> List<Int>): Int {
        var s = CheckersState(1, seed = seed); val rng = Random(seed)
        while (true) { val bd = Checkers.board(s.moves); val e = Checkers.ended(s, bd); if (e != null) return if (e != CheckersEnd.WON) 1 else if (s.moves.size % 2 == 1) 2 else 0; val m = if (s.moves.size % 2 == 0) a(s, bd, rng) else b(s, bd, rng); assertTrue(bd.moves().any { it.path.toList() == m }); s = Checkers.play(s, m); assertTrue(s.moves.size < 900) }
    }
    /** Sees only whether its move loses a piece at once. */
    private fun learner(b: CheckersBoard, r: Random): List<Int> = b.moves().maxBy { m -> val c = b.copy(); c.play(m); val back = c.moves().maxOfOrNull { it.taken.size } ?: 9; m.taken.size * 10 - back * 8 + r.nextInt(9) }.path.toList()

    @Test fun levelsRiseGently() {
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..20).sumOf { i -> if (i % 2 == 0) game(i, { _, b, r -> learner(b, r) }, { s, _, _ -> Checkers.think(s, level) }) else 2 - game(i, { s, _, _ -> Checkers.think(s, level) }, { _, b, r -> learner(b, r) }) }; println("a learner takes $pts of 40 points from level $level"); if (level == 1) assertTrue(pts >= 26) }
        for ((low, high) in listOf(1 to 5, 5 to 10, 10 to 16, 16 to 24, 24 to 34)) { val n = if (low < 16) 8 else 4; val pts = (1..n).sumOf { i -> if (i % 2 == 0) game(i, { s, _, _ -> Checkers.think(s, high) }, { s, _, _ -> Checkers.think(s, low) }) else 2 - game(i, { s, _, _ -> Checkers.think(s, low) }, { s, _, _ -> Checkers.think(s, high) }) }; println("level $high takes $pts of ${n * 2} from level $low"); assertTrue(pts >= n) }
        for (level in listOf(1, 20, 60)) { val t = System.nanoTime(); Checkers.think(CheckersState(level, seed = 3).let { s -> (1..9).fold(s) { x, _ -> Checkers.play(x, Checkers.think(x, 3)) } }, level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = CheckersState(1, seed = 2); repeat(5) { s = Checkers.play(s, Checkers.think(s, 1)) }; assertEquals(4, Checkers.undo(s).moves.size); assertEquals(3, Checkers.undo(s.copy(dark = false)).moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(CheckersState.serializer(), GameSaveJson.encodeToString(CheckersState.serializer(), s)))
    }
}
