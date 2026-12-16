package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class FiveStonesTest {
    private fun plainFive(c: IntArray, who: Int): Boolean {
        for (y in 0 until 15) for (x in 0 until 15) for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) {
            if ((0..4).all { k -> val xx = x + dx * k; val yy = y + dy * k; xx in 0 until 15 && yy in 0 until 15 && c[yy * 15 + xx] == who }) return true }
        return false
    }

    /** Fives are found exactly as a slow plain check finds them, through thousands of random games, and undo puts everything back. */
    @Test fun fivesAreFound() {
        val rng = Random(4)
        repeat(1500) {
            val b = FiveStonesBoard(); val order = (0 until 225).shuffled(rng)
            for (p in order) { val who = b.turn; b.play(p); assertEquals(plainFive(b.cells, who), b.winner == who, "game $it"); if (b.over()) break }
            if (b.winner != 0) { val line = FiveStones.line(b); assertTrue(line.size >= 5 && line.all { b.cells[it] == b.winner }) }
            while (b.count > 0) b.undo(); assertTrue(b.cells.all { it == 0 } && b.winner == 0)
        }
    }

    private fun at(x: Int, y: Int) = y * 15 + x
    private fun board(black: List<Pair<Int, Int>>, white: List<Pair<Int, Int>>): FiveStonesState {
        // Builds a game with these stones, black first, padding with far-away stones when the counts differ.
        val bs = black.map { at(it.first, it.second) }.toMutableList(); val ws = white.map { at(it.first, it.second) }.toMutableList()
        val pads = mutableListOf(at(0, 14), at(14, 0), at(0, 0), at(14, 14), at(0, 7), at(14, 7))
        while (ws.size < bs.size) ws += pads.removeAt(0)
        val moves = ArrayList<Int>(); for (i in bs.indices) { moves += bs[i]; if (i < ws.size) moves += ws[i] }
        return FiveStonesState(20, moves = moves, black = true, seed = 3)
    }

    @Test fun readsShapes() {
        val c = IntArray(225); val out = IntArray(4)
        for (x in 5..7) c[at(x, 7)] = 1; FiveStones.shapesAt(c, at(8, 7), 1, out); assertEquals(FiveStones.FOUR_OPEN, out[0])
        c[at(4, 7)] = 2; FiveStones.shapesAt(c, at(8, 7), 1, out); assertEquals(FiveStones.FOUR, out[0])
        val d = IntArray(225); d[at(6, 7)] = 1; d[at(7, 7)] = 1; FiveStones.shapesAt(d, at(8, 7), 1, out); assertEquals(FiveStones.THREE, out[0])
        d[at(9, 7)] = 1; d[at(10, 7)] = 1; FiveStones.shapesAt(d, at(8, 7), 1, out); assertEquals(FiveStones.FIVE, out[0])
        val e = IntArray(225); e[at(6, 7)] = 1; e[at(8, 7)] = 1; FiveStones.shapesAt(e, at(7, 7), 1, out); assertEquals(FiveStones.THREE, out[0])
    }

    @Test fun takesBlocksAndForks() {
        // Black to move with four in a row: it finishes it.
        val win = board(listOf(3 to 3, 4 to 3, 5 to 3, 6 to 3), listOf(3 to 5, 4 to 6, 9 to 9, 10 to 10))
        assertTrue(FiveStones.think(win, 6) in listOf(at(2, 3), at(7, 3)))
        // White has an open three; black (with nothing better) blocks one end.
        val block = board(listOf(2 to 2, 12 to 12, 2 to 12), listOf(6 to 7, 7 to 7, 8 to 7))
        val m = FiveStones.think(block, 12); assertTrue(m in listOf(at(5, 7), at(9, 7), at(4, 7), at(10, 7)), "blocked at ${m % 15},${m / 15}")
        // A four-three fork wins at once for a strong computer.
        val fork = board(listOf(5 to 5, 6 to 5, 7 to 5, 8 to 6, 8 to 7), listOf(4 to 5, 1 to 1, 13 to 1, 1 to 13, 13 to 13))
        assertTrue(FiveStones.vcf(FiveStones.board(fork.moves), 8, SearchClock(3000)) >= 0)
        val f = FiveStones.think(fork, 25); val b = FiveStones.board(fork.moves); b.play(f); val o = IntArray(4); FiveStones.shapesAt(b.cells.also { it[f] = 0 }, f, 1, o); b.cells[f] = 1
        assertTrue(o.any { it >= FiveStones.FOUR }, "a strong computer starts its winning run of fours")
    }

    private fun game(seed: Int, a: (FiveStonesState) -> Int, b: (FiveStonesState) -> Int): Int {
        // Each pair of games (seeds 2k and 2k + 1) starts from the same few stones, so the strong side meets every opening from both colours.
        val o = Random(seed / 2); var s = FiveStonesState(1, seed = seed, moves = listOf(112, 112 + listOf(-16, -15, -14, -1, 1, 14, 15, 16)[o.nextInt(8)]))
        s = s.copy(moves = s.moves + generateSequence { 112 + (o.nextInt(5) - 2) * 15 + o.nextInt(5) - 2 }.first { it !in s.moves })
        while (true) { val bd = FiveStones.board(s.moves); if (bd.over()) return when (bd.winner) { 1 -> 2; 2 -> 0; else -> 1 }; val m = if (bd.turn == 1) a(s) else b(s); assertEquals(0, bd.cells[m]); s = FiveStones.play(s, m) }
    }
    /** Completes fives and blocks fours, otherwise plays next to its own stones. */
    private fun learner(s: FiveStonesState, r: Random): Int {
        val b = FiveStones.board(s.moves); val me = b.turn; val all = FiveStones.candidates(b, .6f)
        all.firstOrNull { FiveStones.worthAt(b.cells, it.first, me) >= 1_000_000 }?.let { return it.first }
        all.firstOrNull { FiveStones.worthAt(b.cells, it.first, 3 - me) >= 1_000_000 }?.let { return it.first }
        return all.take(6).random(r).first
    }

    @Test fun levelsRiseGently() {
        SearchClock.patience = 3f // a busy test computer must not blur the levels
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..20).sumOf { i -> val r = Random(i); if (i % 2 == 0) game(i, { learner(it, r) }, { FiveStones.think(it, level) }) else 2 - game(i, { FiveStones.think(it, level) }, { learner(it, r) }) }; println("a learner takes $pts of 40 points from level $level"); if (level == 1) assertTrue(pts >= 26) }
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) {
            val n = if (low < 13) 10 else 8
            val pts = (1..n).sumOf { i -> if (i % 2 == 0) game(i, { FiveStones.think(it, high) }, { FiveStones.think(it, low) }) else 2 - game(i, { FiveStones.think(it, low) }, { FiveStones.think(it, high) }) }
            println("level $high takes $pts of ${n * 2} from level $low"); assertTrue(pts > n, "level $high against $low")
        }
        val mid = board(listOf(7 to 7, 8 to 8, 6 to 8), listOf(8 to 7, 6 to 6, 9 to 9))
        for (level in listOf(1, 20, 40)) { val t = System.nanoTime(); FiveStones.think(mid.copy(seed = 9), level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = FiveStones.new(1, 5); repeat(9) { s = FiveStones.play(s, FiveStones.think(s, 1)) }; assertEquals(8, FiveStones.undo(s).moves.size); assertEquals(7, FiveStones.undo(s.copy(black = false)).moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(FiveStonesState.serializer(), GameSaveJson.encodeToString(FiveStonesState.serializer(), s)))
    }
}

/** Opens Five Stones on pretend screens and takes pictures (SHOTS=dir). */
class FiveStonesScreenTest {
    private val g = GameCatalog500.byId("gomoku_five_stones")!!
    private fun json(s: FiveStonesState) = GameSaveJson.encodeToString(FiveStonesState.serializer(), s)
    private fun GameScreen.point(p: Int): Offset { val r = duelBoard("Five Stones board"); val side = r.width; val edge = side * .035f; val front = side * .03f; val gg = (side - edge * 2 - front) / 15f; val m = edge + gg * .5f; return Offset(r.left + m + p % 15 * gg, r.top + m + p / 15 * gg) }
    private fun play(n: Int, seed: Int, a: Int, b: Int): FiveStonesState { var s = FiveStonesState(1, seed = seed); repeat(n) { val bd = FiveStones.board(s.moves); if (bd.over()) return s; s = FiveStones.play(s, FiveStones.think(s, if (bd.turn == 1) a else b)) }; return s }
    private val middle by lazy { (1..40).map { play(30, it, 12, 12) }.first { !FiveStones.board(it.moves).over() } }
    private fun winsNow(s: FiveStonesState): Int? { val b = FiveStones.board(s.moves); return (0 until 225).firstOrNull { p -> b.cells[p] == 0 && run { b.play(p); val w = b.winner != 0; b.undo(); w } } }
    private val winning by lazy { for (seed in 1..200) { var s = FiveStonesState(1, seed = seed); while (true) { val b = FiveStones.board(s.moves); if (b.over()) break; if (b.turn == 1 && winsNow(s) != null) return@lazy s; s = FiveStones.play(s, FiveStones.think(s, if (b.turn == 1) 14 else 2)) } }; error("none") }

    @Test fun start() = GameScreen("fivestones", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.duelTap(s.point(112 - 16)); s.wait(90); s.shot("placing"); s.wait(500); s.shot("placed"); repeat(30) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("fivestones", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("fivestones", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("fivestones", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("fivestones", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("fivestones", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2400); s.shot("guide$i") } }
    @Test fun winTheLevel() = GameScreen("fivestones", g, level = 1, save = json(winning.copy(level = 1))).use { s -> s.wait(500); s.duelTap(s.point(winsNow(winning)!!)); s.wait(450); s.shot("five"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    @Test fun twoPlayers() = GameScreen("fivestones", g).use { s ->
        s.tap(.62f, .948f); s.wait(1800); var moves = emptyList<Int>(); val rng = Random(2)
        fun now() = GameSaveJson.decodeFromString(FiveStonesState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("gomoku_five_stones__friends"))!!).moves
        for (i in 0 until 12) { val b = FiveStones.board(moves); val m = FiveStones.candidates(b).take(8).map { it.first }.filter { p -> b.play(p); val ok = b.winner == 0; b.undo(); ok }.random(rng); s.duelTap(s.point(m)); s.wait(700); moves = moves + m; assertEquals(moves, now(), "move ${i + 1}") }
        s.shot("friends"); s.tap(.14f, .948f); s.wait(400); assertEquals(moves.size - 1, now().size)
    }
}
