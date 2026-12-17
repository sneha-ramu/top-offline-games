package com.topgames.core

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A block waiting below the board. [gems] holds, for some of its cells, the gem inside (1..3). */
@Serializable
data class BlockPiece(val shape: Int, val color: Int, val gems: Map<Int, Int> = emptyMap())

/** [board] cells: 0 empty, otherwise colour 1..7 plus ten times the gem inside (0..3). */
@Serializable
data class BlockClearState(
    val level: Int,
    val board: List<Int>,
    val tray: List<BlockPiece?>,
    val score: Int = 0,
    val combo: Int = 0,
    /** Blocks laid since the last cleared line; the combo lives through two of them. */
    val quiet: Int = 0,
    val goal: Map<Int, Int> = emptyMap(),
    val target: Int = 0,
    val undos: Int = 3,
    val swaps: Int = 2,
    val helps: Int = 0,
    val seed: Int = 1,
    val endless: Boolean = false
)

data class BlockLanding(val state: BlockClearState, val rows: List<Int>, val cols: List<Int>, val cleared: Set<Int>, val gems: Map<Int, Int>, val points: Int, val swept: Boolean)

object BlockClear {
    const val N = 8
    const val GIFT_EVERY = 1500

    /** Each shape as (row, column) cells. */
    val Shapes: List<List<Pair<Int, Int>>> = listOf(
        "#", "##", "#/#", "###", "#/#/#", "####", "#/#/#/#", "#####", "#/#/#/#/#",
        "##/##", "###/###", "##/##/##", "###/###/###",
        "#./##", ".#/##", "##/#.", "##/.#",
        "#../#../###", "..#/..#/###", "###/#../#..", "###/..#/..#",
        "#./#./##", ".#/.#/##", "##/#./#.", "##/.#/.#", "###/#..", "###/..#", "#../###", "..#/###",
        ".##/##.", "##./.##", "#./##/.#", ".#/##/#.",
        "###/.#.", ".#./###", "#./##/#.", ".#/##/.#", "#./.#", ".#/#."
    ).map { s -> s.split("/").flatMapIndexed { r, row -> row.mapIndexedNotNull { c, ch -> if (ch == '#') r to c else null } } }

    /**
     * Each shape given a quarter turn clockwise: the shape it becomes, and for each of its cells the cell it lands on there
     * (so a gem stays in its block). The list of shapes holds every turn of every shape.
     */
    private val quarter: List<Pair<Int, List<Int>>> = Shapes.map { cells ->
        val tall = cells.maxOf { it.first } + 1
        val moved = cells.map { (r, c) -> c to tall - 1 - r }
        val to = Shapes.indexOfFirst { it.toSet() == moved.toSet() }
        check(to >= 0) { "a turned shape is missing" }
        to to moved.map { Shapes[to].indexOf(it) }
    }

    /** The shape after a quarter turn clockwise. */
    fun turned(shape: Int) = quarter[shape].first

    /** Every way the shape can lie, starting with itself. */
    fun turnsOf(shape: Int): List<Int> = generateSequence(shape) { turned(it) }.take(4).distinct().toList()

    /** The block turned a quarter clockwise, its gems still in the same blocks. */
    fun turn(p: BlockPiece): BlockPiece { val (to, cell) = quarter[p.shape]; return p.copy(shape = to, gems = p.gems.mapKeys { (i, _) -> cell[i] }) }

    /** Turning is free and as often as you like: it is not a help and costs no stars. */
    fun turn(s: BlockClearState, slot: Int): BlockClearState = s.tray.getOrNull(slot)?.let { p -> s.copy(tray = s.tray.toMutableList().also { it[slot] = turn(p) }) } ?: s

    /** Does the block fit somewhere, turned any way? */
    fun fitsAnyTurn(board: List<Int>, shape: Int) = turnsOf(shape).any { fitsAnywhere(board, it) }

    /** How often a shape turns up. Friendly sizes more, the single and the big square less. */
    private val weight = Shapes.map { when (it.size) { 1 -> 2; 2 -> 6; 3 -> 9; 4 -> 9; 5 -> 6; 6 -> 6; else -> 4 } }
    private val heavy = weight.sum()

    fun fits(board: List<Int>, shape: Int, r: Int, c: Int) = Shapes[shape].all { (y, x) -> r + y in 0 until N && c + x in 0 until N && board[(r + y) * N + c + x] == 0 }
    fun places(board: List<Int>, shape: Int): List<Int> = (0 until N * N).filter { fits(board, shape, it / N, it % N) }
    fun fitsAnywhere(board: List<Int>, shape: Int) = (0 until N * N).any { fits(board, shape, it / N, it % N) }

    private fun fullLines(board: List<Int>): Pair<List<Int>, List<Int>> =
        (0 until N).filter { r -> (0 until N).all { board[r * N + it] != 0 } } to (0 until N).filter { c -> (0 until N).all { board[it * N + c] != 0 } }

    /** The lines a block would finish if dropped here, for the glow under your finger. */
    fun wouldClear(board: List<Int>, p: BlockPiece, r: Int, c: Int): Set<Int> = fullLines(lay(board, p, r, c)).let { (rows, cols) -> cellsOf(rows, cols) }

    private fun cellsOf(rows: List<Int>, cols: List<Int>) = buildSet { rows.forEach { r -> repeat(N) { add(r * N + it) } }; cols.forEach { c -> repeat(N) { add(it * N + c) } } }
    private fun lay(board: List<Int>, p: BlockPiece, r: Int, c: Int) = board.toMutableList().also { b -> Shapes[p.shape].forEachIndexed { i, (y, x) -> b[(r + y) * N + c + x] = p.color + 10 * (p.gems[i] ?: 0) } }

    fun place(s: BlockClearState, slot: Int, r: Int, c: Int): BlockLanding? {
        val p = s.tray.getOrNull(slot) ?: return null
        if (!fits(s.board, p.shape, r, c)) return null
        val laid = lay(s.board, p, r, c); val (rows, cols) = fullLines(laid); val gone = cellsOf(rows, cols); val n = rows.size + cols.size
        val gems = gone.map { laid[it] / 10 }.filter { it > 0 }.groupingBy { it }.eachCount()
        val board = laid.mapIndexed { i, v -> if (i in gone) 0 else v }
        val swept = n > 0 && board.all { it == 0 }
        val combo = if (n > 0) s.combo + n else if (s.quiet >= 2) 0 else s.combo
        val points = Shapes[p.shape].size + (if (n > 0) 10 * n * (n + 1) / 2 * (1 + (combo - n).coerceAtMost(9)) else 0) + if (swept) 300 else 0
        val score = s.score + points; val gifts = if (s.endless) score / GIFT_EVERY - s.score / GIFT_EVERY else 0
        val goal = s.goal.mapValues { (k, left) -> (left - (gems[k] ?: 0)).coerceAtLeast(0) }
        var next = s.copy(board = board, tray = s.tray.toMutableList().also { it[slot] = null }, score = score, combo = combo, quiet = if (n > 0) 0 else s.quiet + 1, goal = goal, undos = (s.undos + gifts).coerceAtMost(5), swaps = (s.swaps + gifts).coerceAtMost(5))
        if (next.tray.all { it == null }) next = deal(next)
        return BlockLanding(next, rows, cols, gone, gems, points, swept)
    }

    /** Three new blocks that can always all be laid, in some order. You only get stuck by how you lay them. */
    fun deal(s: BlockClearState): BlockClearState {
        val rng = Random(s.seed)
        fun pick(small: Boolean): Int { while (true) { var k = rng.nextInt(heavy); val i = weight.indexOfFirst { w -> k -= w; k < 0 }; if (!small || Shapes[i].size <= 3) return i } }
        var tray = listOf(0, 0, 0)
        for (turn in 0 until 60) { val t = List(3) { pick(small = turn > 24 && it > 0 || turn > 42) }; if (allFit(s.board, t)) { tray = t; break } }
        val want = s.goal.filterValues { it > 0 }.keys.toList()
        val colors = (1..7).shuffled(rng)
        return s.copy(seed = rng.nextInt(1, Int.MAX_VALUE), tray = tray.mapIndexed { i, shape ->
            val gems = if (want.isNotEmpty() && rng.nextFloat() < .62f) List(1 + rng.nextInt(2)) { rng.nextInt(Shapes[shape].size) to want.random(rng) }.toMap() else emptyMap()
            BlockPiece(shape, colors[i], gems)
        })
    }

    /** Can these blocks all be laid one after the other, clearing lines on the way? */
    fun allFit(board: List<Int>, shapes: List<Int>): Boolean {
        if (shapes.isEmpty()) return true
        var looks = 0
        fun go(b: List<Int>, left: List<Int>): Boolean {
            if (left.isEmpty()) return true
            for (shape in left.distinct()) for (at in places(b, shape)) {
                if (looks++ > 900) return false
                val laid = lay(b, BlockPiece(shape, 1), at / N, at % N); val (rows, cols) = fullLines(laid); val gone = cellsOf(rows, cols)
                if (go(if (gone.isEmpty()) laid else laid.mapIndexed { i, v -> if (i in gone) 0 else v }, left - shape)) return true
            }
            return false
        }
        return go(board, shapes.sortedByDescending { Shapes[it].size })
    }

    fun new(level: Int, seed: Int, endless: Boolean): BlockClearState {
        val rng = Random(seed * 31 + level); val empty = List(N * N) { 0 }
        if (endless) return deal(BlockClearState(level, empty, emptyList(), seed = seed, endless = true))
        val points = level % 4 == 3
        val kinds = if (points) 0 else (1 + (level - 1) / 4).coerceAtMost(3)
        val each = (5 + level / 3).coerceAtMost(14)
        val goal = (1..3).shuffled(rng).take(kinds).sorted().associateWith { if (kinds == 1) each + 2 else each }
        // A mirrored pattern to start from, a little fuller as levels go up, never a finished line.
        val board = empty.toMutableList(); val start = if (level == 1) 0 else (3 + level / 2).coerceAtMost(11)
        repeat(start) { val r = rng.nextInt(1, N); val c = rng.nextInt(N / 2); val color = 1 + rng.nextInt(7); for (x in listOf(c, N - 1 - c)) if (board[r * N + x] == 0) board[r * N + x] = color + 10 * (if (goal.isNotEmpty() && rng.nextFloat() < .35f) goal.keys.random(rng) else 0) }
        val (rows, cols) = fullLines(board); rows.forEach { board[it * N + rng.nextInt(N)] = 0 }; cols.forEach { board[rng.nextInt(N) * N + it] = 0 }
        return deal(BlockClearState(level, board, emptyList(), goal = goal, target = if (points) (250 + level * 40).coerceAtMost(2500) else 0, seed = rng.nextInt(1, Int.MAX_VALUE)))
    }

    fun swap(s: BlockClearState) = if (s.swaps <= 0) s else deal(s.copy(swaps = s.swaps - 1, helps = s.helps + 1))
    fun won(s: BlockClearState) = !s.endless && (if (s.target > 0) s.score >= s.target else s.goal.values.all { it == 0 })
    /** Stuck only when no block fits anywhere, however it is turned. */
    fun stuck(s: BlockClearState) = s.tray.filterNotNull().none { fitsAnyTurn(s.board, it.shape) }
    fun stars(s: BlockClearState) = (3 - s.helps).coerceIn(1, 3)
}
