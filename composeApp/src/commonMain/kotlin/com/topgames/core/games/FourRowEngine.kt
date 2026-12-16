package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A round of Four in a Row as the columns played, 0 (left) to 6. Red moves first. */
@Serializable
data class FourRowState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** True when the player at the bottom has red, which moves first. */
    val red: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/**
 * The frame as two sets of bits: each column is 7 bits, the lowest at the bottom, the 7th always empty.
 * [me] holds the discs of the side to move, [mask] every disc.
 */
class FourRowBoard(var me: Long = 0L, var mask: Long = 0L, var moves: Int = 0) {
    val redMoves get() = moves % 2 == 0
    fun copy() = FourRowBoard(me, mask, moves)
    fun canPlay(col: Int) = mask and FourRow.top(col) == 0L
    fun height(col: Int) = (mask and FourRow.column(col)).countOneBits()
    /** True if the side to move would make four by playing here. */
    fun winsAt(col: Int) = canPlay(col) && FourRow.winning(me, mask) and FourRow.possible(mask) and FourRow.column(col) != 0L
    /** True if the other side would make four here, if it were its turn. */
    fun loses(col: Int) = canPlay(col) && FourRow.winning(me xor mask, mask) and FourRow.possible(mask) and FourRow.column(col) != 0L
    fun play(col: Int) { me = me xor mask; mask = mask or (mask + FourRow.bottom(col)); moves++ }
    /** Discs of red and gold. */
    val reds get() = if (redMoves) me else me xor mask
    val golds get() = if (redMoves) me xor mask else me
    /** Did the side that just moved make four? */
    fun won() = FourRow.four(me xor mask)
    fun full() = moves >= 42
    fun over() = won() || full()
}

object FourRow {
    const val COLS = 7; const val ROWS = 6
    private const val BOTTOM = 0x40810204081L                      // the lowest bit of every column
    private const val BOARD = BOTTOM * 63L                          // every place a disc can be
    private val order = intArrayOf(3, 2, 4, 1, 5, 0, 6)
    fun bottom(col: Int) = 1L shl (col * 7)
    fun top(col: Int) = 1L shl (col * 7 + 5)
    fun column(col: Int) = 63L shl (col * 7)
    fun bit(col: Int, row: Int) = 1L shl (col * 7 + row)
    fun possible(mask: Long) = (mask + BOTTOM) and BOARD

    fun four(p: Long): Boolean {
        var m = p and (p ushr 7); if (m and (m ushr 14) != 0L) return true
        m = p and (p ushr 6); if (m and (m ushr 12) != 0L) return true
        m = p and (p ushr 8); if (m and (m ushr 16) != 0L) return true
        m = p and (p ushr 1); return m and (m ushr 2) != 0L
    }

    /** Every empty place where [p] would make four. */
    fun winning(p: Long, mask: Long): Long {
        var r = (p shl 1) and (p shl 2) and (p shl 3)
        for (d in intArrayOf(7, 6, 8)) {
            var q = (p shl d) and (p shl 2 * d); r = r or (q and (p shl 3 * d)); r = r or (q and (p ushr d))
            q = (p ushr d) and (p ushr 2 * d); r = r or (q and (p shl d)); r = r or (q and (p ushr 3 * d))
        }
        return r and (BOARD xor mask)
    }

    fun board(moves: List<Int>) = FourRowBoard().also { b -> for (m in moves) b.play(m) }
    fun legal(b: FourRowBoard) = (0 until COLS).filter { b.canPlay(it) }
    /** Where the disc dropped in [col] comes to rest, 0 at the bottom. */
    fun landing(b: FourRowBoard, col: Int) = b.height(col)

    /** The places of every line of four or more through the last disc, as (column, row). Empty if the last move did not win. */
    fun line(moves: List<Int>): List<Pair<Int, Int>> {
        if (moves.isEmpty()) return emptyList()
        val b = board(moves); if (!b.won()) return emptyList()
        val mine = b.me xor b.mask; val c = moves.last(); val r = b.height(c) - 1; val out = LinkedHashSet<Pair<Int, Int>>()
        fun has(x: Int, y: Int) = x in 0 until COLS && y in 0 until ROWS && mine and bit(x, y) != 0L
        for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) {
            val run = ArrayList<Pair<Int, Int>>(); var x = c; var y = r
            while (has(x - dx, y - dy)) { x -= dx; y -= dy }
            while (has(x, y)) { run += x to y; x += dx; y += dy }
            if (run.size >= 4) out += run
        }
        return out.toList()
    }

    // ==================== THE COMPUTER ====================

    private const val WIN = 10_000
    private val windows: LongArray = run {
        val w = ArrayList<Long>()
        for (c in 0 until COLS) for (r in 0 until ROWS) for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) {
            val ex = c + dx * 3; val ey = r + dy * 3; if (ex !in 0 until COLS || ey !in 0 until ROWS) continue
            var m = 0L; for (i in 0..3) m = m or bit(c + dx * i, r + dy * i); w += m
        }
        w.toLongArray()
    }
    private val oddRows = BOTTOM * 0b10101L                           // rows 1, 3 and 5 counted from the bottom
    private val centre = column(3); private val nearCentre = column(2) or column(4)
    private fun n(x: Long) = x.countOneBits()

    /** How good the place is for the side to move, without looking ahead: threats (the right rows count most), open lines and the middle. */
    fun value(me: Long, mask: Long, moves: Int): Int {
        val you = me xor mask; val mine = winning(me, mask); val theirs = winning(you, mask)
        // The first player wants threats on odd rows, the second on even rows.
        val good = if (moves % 2 == 0) oddRows else oddRows.inv()
        var v = 34 * n(mine and good) + 18 * n(mine and good.inv()) - 34 * n(theirs and good.inv()) - 18 * n(theirs and good)
        // Two threats one above the other cannot both be stopped.
        v += 60 * n(mine and (mine ushr 1)) - 60 * n(theirs and (theirs ushr 1))
        for (w in windows) { val a = n(me and w); val b = n(you and w); if (b == 0) v += when (a) { 1 -> 1; 2 -> 5; else -> 0 } else if (a == 0) v -= when (b) { 1 -> 1; 2 -> 5; else -> 0 } }
        v += 4 * (n(me and centre) - n(you and centre)) + 2 * (n(me and nearCentre) - n(you and nearCentre))
        return v
    }

    private class Mind(private val clock: SearchClock, private val wobble: Float, private val rng: Random) {
        private val size = 1 shl 18; private val keys = LongArray(size); private val data = IntArray(size); private var nodes = 0; var out = false
        fun look(me: Long, mask: Long, moves: Int, depth: Int, alpha0: Int, beta0: Int): Int {
            if (nodes++ and 2047 == 0 && clock.late()) out = true
            if (out) return 0
            val can = possible(mask)
            if (winning(me, mask) and can != 0L) return WIN - moves - 1
            if (moves >= 41) return 0
            val you = me xor mask; val theirs = winning(you, mask); var play = can; val forced = can and theirs
            if (forced != 0L) { if (forced and (forced - 1) != 0L) return -(WIN - moves - 2); play = forced }
            play = play and (theirs ushr 1).inv()
            if (play == 0L) return -(WIN - moves - 2)
            if (depth <= 0) return value(me, mask, moves) + if (wobble > 0f) ((rng.nextFloat() - .5f) * wobble).toInt() else 0
            var alpha = alpha0; var beta = beta0
            val most = WIN - moves - 3; if (beta > most) { beta = most; if (alpha >= beta) return beta }
            val key = me + mask; val slot = ((key * -0x61c8864680b583ebL) ushr 46).toInt() and (size - 1); var first = -1
            if (keys[slot] == key) {
                val d = data[slot]; first = d and 7; val deep = (d shr 3) and 63; val kind = (d shr 9) and 3; val v = (d shr 11) - 20000
                if (deep >= depth) when (kind) { 0 -> return v; 1 -> if (v >= beta) return v else if (v > alpha) alpha = v; 2 -> if (v <= alpha) return v else if (v < beta) beta = v }
                if (alpha >= beta) return v
            }
            // Moves that make the most new threats first, the middle before the edges.
            val cols = IntArray(7); val score = IntArray(7); var count = 0
            for (c in order) { val mv = play and column(c); if (mv == 0L) continue; var s = n(winning(me or mv, mask)) * 8 + (3 - kotlin.math.abs(c - 3)); if (c == first) s += 1000; var i = count++; while (i > 0 && score[i - 1] < s) { cols[i] = cols[i - 1]; score[i] = score[i - 1]; i-- }; cols[i] = c; score[i] = s }
            var best = -WIN * 2; var top = cols[0]; val a0 = alpha
            for (i in 0 until count) {
                val mv = play and column(cols[i])
                val v = -look(you, mask or mv, moves + 1, depth - 1, -beta, -alpha); if (out) return 0
                if (v > best) { best = v; top = cols[i]; if (v > alpha) { alpha = v; if (alpha >= beta) break } }
            }
            val kind = if (best >= beta) 1 else if (best <= a0) 2 else 0
            keys[slot] = key; data[slot] = top or (depth.coerceIn(0, 63) shl 3) or (kind shl 9) or ((best + 20000) shl 11)
            return best
        }
    }

    class Plan(val missWin: Float, val blind: Float, val careless: Float, val depth: Int, val wobble: Float, val ms: Int)
    fun plan(level: Int) = Plan(
        missWin = rise(level, 1 to .60f, 3 to .30f, 6 to .08f, 8 to 0f),
        blind = rise(level, 1 to .85f, 3 to .55f, 6 to .25f, 9 to .06f, 11 to 0f),
        careless = rise(level, 1 to .80f, 3 to .50f, 6 to .24f, 9 to .08f, 12 to 0f),
        depth = when { level <= 3 -> 1; level <= 6 -> 2; level <= 9 -> 3; level <= 12 -> 4; level <= 15 -> 6; level <= 19 -> 8; level <= 24 -> 10; level <= 29 -> 14; else -> 42 },
        wobble = rise(level, 1 to 60f, 8 to 40f, 14 to 18f, 20 to 6f, 25 to 0f),
        ms = rise(level, 1 to 150f, 15 to 350f, 25 to 600f, 30 to 900f).toInt()
    )

    /** The computer's column. A beginner misses wins and threats now and then; at the top it searches as deep as time allows and plays out the end perfectly. */
    fun think(s: FourRowState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s.moves); val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        val all = legal(b); if (all.size <= 1) return all.firstOrNull() ?: -1
        all.firstOrNull { b.winsAt(it) }?.let { if (rng.nextFloat() >= p.missWin) return it }
        all.firstOrNull { b.loses(it) }?.let { if (rng.nextFloat() >= p.blind) return it }
        if (rng.nextFloat() < p.careless) { val pool = all.flatMap { c -> List(4 - kotlin.math.abs(c - 3)) { c } }; return pool[rng.nextInt(pool.size)] }
        if (s.moves.isEmpty() && strength >= 20) return 3
        return best(b, p.depth, p.ms, p.wobble, rng, stop)
    }

    private fun best(b: FourRowBoard, depth: Int, ms: Int, wobble: Float, rng: Random, stop: () -> Boolean): Int {
        val clock = SearchClock(ms, stop); val mind = Mind(clock, wobble, rng)
        var list = order.filter { b.canPlay(it) }; var best = list[0]
        val most = minOf(depth, 42 - b.moves)
        for (d in 1..most) {
            val scores = ArrayList<Pair<Int, Int>>()
            var alpha = -WIN * 2
            for (c in list) {
                val c2 = b.copy(); if (c2.winsAt(c)) { scores += c to WIN; alpha = WIN; continue }
                c2.play(c); val v = -mind.look(c2.me, c2.mask, c2.moves, d - 1, -WIN * 2, -alpha + 1); if (mind.out) break
                scores += c to v; if (v > alpha) alpha = v
            }
            // An unfinished round still began with the best move so far, so its best is worth taking.
            if (scores.isNotEmpty()) best = scores.maxBy { it.second }.first
            if (mind.out) break
            list = scores.sortedByDescending { it.second }.map { it.first }
            // A sure result needs no deeper look.
            if (scores.all { kotlin.math.abs(it.second) > WIN - 100 } || scores.maxOf { it.second } > WIN - 100) break
        }
        return best
    }
    fun hint(s: FourRowState, stop: () -> Boolean = { false }): Int { val b = board(s.moves); return legal(b).firstOrNull { b.winsAt(it) } ?: best(b, 42, 600, 0f, Random(1), stop) }

    fun play(s: FourRowState, col: Int) = s.copy(moves = s.moves + col)
    /** Back to the player's last own choice. */
    fun undo(s: FourRowState): FourRowState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val n = lastOwn(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun canUndo(s: FourRowState) = if (s.friend) s.moves.isNotEmpty() else lastOwn(s) >= 0
    private fun lastOwn(s: FourRowState): Int { var last = -1; s.moves.indices.forEach { i -> if ((i % 2 == 0) == s.red) last = i }; return last }

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = FourRowState(level, red = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: FourRowState, youWon: Boolean?, seed: Int) = FourRowState(s.level, red = if (s.friend) true else !s.red, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: FourRowState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: FourRowState, level: Int = s.level) = 100 + level * 40 + (42 - s.moves.size) * 4 - s.helps.coerceAtMost(8) * 15
}
