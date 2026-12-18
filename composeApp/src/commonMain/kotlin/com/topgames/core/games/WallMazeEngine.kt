package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Quoridor on a 9 by 9 board. Each turn a player moves their pawn one square (jumping a pawn in the way) or places a wall
 * two squares long in the grooves. Walls may not cross or overlap, and every pawn must keep a way to its goal side.
 * Two players start with ten walls each; four players with five. Seats go round: bottom, left, top, right.
 * A move is an Int: a square 0..80 (row * 9 + column) for the pawn, or [WallMaze.wall] for a wall.
 */
@Serializable
data class WallMazeState(
    val level: Int,
    /** Per seat: 1 a person, 2 the computer. Two or four seats. */
    val seats: List<Int> = listOf(1, 2),
    val moves: List<Int> = emptyList(),
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
) { val players get() = seats.size }

object WallMaze {
    const val N = 9
    /** A wall at groove (row, column) 0..7, lying flat (blocking up and down) or standing (blocking left and right). */
    fun wall(r: Int, c: Int, flat: Boolean) = 100 + (if (flat) 0 else 64) + r * 8 + c
    fun isWall(m: Int) = m >= 100
    fun wallRow(m: Int) = (m - 100) % 64 / 8
    fun wallCol(m: Int) = (m - 100) % 8
    fun wallFlat(m: Int) = m - 100 < 64

    class Board(val players: Int) {
        val pawn = IntArray(players); val walls = IntArray(players); val flat = BooleanArray(64); val stand = BooleanArray(64)
        var turn = 0; var count = 0
        fun copy(): Board { val b = Board(players); pawn.copyInto(b.pawn); walls.copyInto(b.walls); flat.copyInto(b.flat); stand.copyInto(b.stand); b.turn = turn; b.count = count; return b }
        /** Is the way from square a to its neighbour in direction d (0 up, 1 right, 2 down, 3 left) open? */
        fun open(a: Int, d: Int): Boolean {
            val r = a / N; val c = a % N
            return when (d) {
                0 -> r > 0 && !(c < 8 && flat[(r - 1) * 8 + c]) && !(c > 0 && flat[(r - 1) * 8 + c - 1])
                2 -> r < 8 && !(c < 8 && flat[r * 8 + c]) && !(c > 0 && flat[r * 8 + c - 1])
                1 -> c < 8 && !(r < 8 && stand[r * 8 + c]) && !(r > 0 && stand[(r - 1) * 8 + c])
                else -> c > 0 && !(r < 8 && stand[r * 8 + c - 1]) && !(r > 0 && stand[(r - 1) * 8 + c - 1])
            }
        }
        fun step(a: Int, d: Int) = when (d) { 0 -> a - N; 1 -> a + 1; 2 -> a + N; else -> a - 1 }
        fun pawnAt(sq: Int): Int { for (i in 0 until players) if (pawn[i] == sq) return i; return -1 }
    }

    /** Start squares and goals: seat 0 bottom aims for the top row, and so on round the board. */
    fun side(players: Int, seat: Int) = if (players == 2) (if (seat == 0) 0 else 2) else seat
    fun startSquare(players: Int, seat: Int) = when (side(players, seat)) { 0 -> 8 * N + 4; 1 -> 4 * N; 2 -> 4; else -> 4 * N + 8 }
    fun atGoal(players: Int, seat: Int, sq: Int) = when (side(players, seat)) { 0 -> sq / N == 0; 1 -> sq % N == 8; 2 -> sq / N == 8; else -> sq % N == 0 }

    fun fresh(players: Int) = Board(players).apply { for (s in 0 until players) { pawn[s] = startSquare(players, s); walls[s] = if (players == 2) 10 else 5 } }
    fun board(s: WallMazeState): Board { val b = fresh(s.players); for (m in s.moves) apply(b, m); return b }
    fun apply(b: Board, m: Int) {
        if (isWall(m)) { val i = (m - 100) % 64; if (wallFlat(m)) b.flat[i] = true else b.stand[i] = true; b.walls[b.turn]-- } else b.pawn[b.turn] = m
        b.turn = (b.turn + 1) % b.players; b.count++
    }

    /** Shortest number of steps for [seat] to its goal, ignoring pawns; -1 if walled in. */
    fun distance(b: Board, seat: Int, dist: IntArray? = null): Int {
        val seen = dist ?: IntArray(N * N); seen.fill(-1); val q = IntArray(N * N); var head = 0; var tail = 0
        val from = b.pawn[seat]; seen[from] = 0; q[tail++] = from
        while (head < tail) { val a = q[head++]; if (atGoal(b.players, seat, a)) return seen[a]
            for (d in 0..3) if (b.open(a, d)) { val n = b.step(a, d); if (seen[n] < 0) { seen[n] = seen[a] + 1; q[tail++] = n } } }
        return -1
    }
    /** One shortest way for [seat], as squares from the pawn to the goal. */
    fun way(b: Board, seat: Int): List<Int> {
        val prev = IntArray(N * N) { -2 }; val q = ArrayDeque<Int>(); val from = b.pawn[seat]; prev[from] = -1; q.add(from); var end = -1
        while (q.isNotEmpty()) { val a = q.removeFirst(); if (atGoal(b.players, seat, a)) { end = a; break }; for (d in 0..3) if (b.open(a, d)) { val n = b.step(a, d); if (prev[n] == -2) { prev[n] = a; q.add(n) } } }
        if (end < 0) return emptyList(); val out = ArrayList<Int>(); var x = end; while (x >= 0) { out += x; x = prev[x] }; return out.reversed()
    }

    /** Squares the pawn of the side to move may go to, jumps included. */
    fun steps(b: Board): List<Int> {
        val me = b.turn; val a = b.pawn[me]; val out = ArrayList<Int>(6)
        for (d in 0..3) {
            if (!b.open(a, d)) continue; val n = b.step(a, d)
            if (b.pawnAt(n) < 0) { out += n; continue }
            if (b.open(n, d) && b.pawnAt(b.step(n, d)) < 0) { out += b.step(n, d); continue }
            for (side in listOf((d + 1) % 4, (d + 3) % 4)) if (b.open(n, side)) { val m = b.step(n, side); if (b.pawnAt(m) < 0 && m != a && m !in out) out += m }
        }
        return out
    }
    /** Whether a wall fits: in the grooves, not over or across another, and every pawn still has a way. */
    fun wallFits(b: Board, m: Int, checkWays: Boolean = true): Boolean {
        if (b.walls[b.turn] <= 0) return false
        val r = wallRow(m); val c = wallCol(m); val i = r * 8 + c
        if (b.flat[i] || b.stand[i]) return false
        if (wallFlat(m)) { if ((c > 0 && b.flat[i - 1]) || (c < 7 && b.flat[i + 1])) return false }
        else { if ((r > 0 && b.stand[i - 8]) || (r < 7 && b.stand[i + 8])) return false }
        if (!checkWays) return true
        if (wallFlat(m)) b.flat[i] = true else b.stand[i] = true
        var ok = true; for (s in 0 until b.players) if (distance(b, s) < 0) { ok = false; break }
        if (wallFlat(m)) b.flat[i] = false else b.stand[i] = false
        return ok
    }
    fun allWalls(): List<Int> = (0 until 64).flatMap { listOf(100 + it, 164 + it) }
    fun moves(b: Board): List<Int> = steps(b) + (if (b.walls[b.turn] > 0) allWalls().filter { wallFits(b, it) } else emptyList())

    fun winner(s: WallMazeState, b: Board = board(s)): Int {
        for (i in 0 until s.players) if (atGoal(s.players, i, b.pawn[i])) return i
        if (b.count >= 200 * s.players) return (0 until s.players).minBy { distance(b, it) }
        return -1
    }
    fun over(s: WallMazeState) = winner(s) >= 0
    fun legal(s: WallMazeState, m: Int): Boolean { val b = board(s); if (winner(s, b) >= 0) return false; return if (isWall(m)) m in 100..227 && wallFits(b, m) else m in steps(b) }
    fun play(s: WallMazeState, m: Int) = if (legal(s, m)) s.copy(moves = s.moves + m) else s
    fun person(s: WallMazeState, b: Board = board(s)) = s.seats[b.turn] == 1
    fun canUndo(s: WallMazeState) = !over(s) && lastPerson(s) >= 0
    fun undo(s: WallMazeState): WallMazeState { val n = lastPerson(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1) }
    private fun lastPerson(s: WallMazeState): Int { var last = -1; for (i in s.moves.indices) if (s.seats[i % s.players] == 1) last = i; return last }

    fun new(level: Int, seed: Int, seats: List<Int> = listOf(1, 2), endless: Boolean = false, friend: Boolean = false, strength: Int = level) = WallMazeState(level, seats, seed = seed, endless = endless, friend = friend, strength = strength)
    fun next(s: WallMazeState, youWon: Boolean?, seed: Int) = new(s.level, seed, s.seats, s.endless, s.friend, when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength }).copy(tally = s.tally)
    fun stars(s: WallMazeState): Int { val b = board(s); val gap = (1 until s.players).minOf { distance(b, it) }; return when { s.helps == 0 && gap >= 3 -> 3; s.helps <= 2 -> 2; else -> 1 } }
    fun score(s: WallMazeState, level: Int = s.level): Int { val b = board(s); val gap = (1 until s.players).minOf { distance(b, it) }; return 200 + level * 40 + gap.coerceAtMost(12) * 15 + b.walls[0] * 10 - s.helps.coerceAtMost(8) * 15 }

    // ==================== THE COMPUTER ====================

    class Plan(val depth: Int, val noise: Float, val wallTaste: Float, val careless: Float)
    fun plan(level: Int) = Plan(
        depth = when { level <= 3 -> 1; level <= 9 -> 2; else -> 3 },
        noise = rise(level, 1 to 2.5f, 3 to 1.2f, 6 to .5f, 10 to .15f, 14 to 0f),
        wallTaste = rise(level, 1 to .2f, 4 to .7f, 8 to 1f),
        careless = rise(level, 1 to .35f, 3 to .15f, 6 to .05f, 9 to 0f)
    )

    /** For [me]: how much further the closest rival has to go than I do, with walls in hand worth a little. */
    private fun judge(b: Board, me: Int): Float {
        val mine = distance(b, me); if (mine == 0) return 1000f
        var rival = 99; var rivalWalls = 0; for (s in 0 until b.players) if (s != me) { val d = distance(b, s); if (d == 0) return -1000f; if (d < rival) { rival = d; rivalWalls = b.walls[s] } }
        // Whose turn it is matters: the side to move is half a step ahead.
        val tempo = if (b.turn == me) .5f else -.5f
        return (rival - mine) + tempo + (b.walls[me] - rivalWalls) * .18f
    }
    /** Walls worth trying: those that cut a rival's shortest way, and a few beside my own pawn. */
    private fun candidateWalls(b: Board, me: Int): List<Int> {
        if (b.walls[b.turn] <= 0) return emptyList()
        val out = LinkedHashSet<Int>()
        for (s in 0 until b.players) { if (s == me && b.players > 2) continue
            val w = way(b, s); val take = if (s == me) 2 else 6
            for (k in 0 until minOf(take, w.size - 1)) { val a = w[k]; val n = w[k + 1]; val r = minOf(a / N, n / N); val c = minOf(a % N, n % N)
                if (a / N != n / N) { for (cc in listOf(c - 1, c)) if (cc in 0..7 && r in 0..7) out += wall(r, cc, true) } else { for (rr in listOf(r - 1, r)) if (rr in 0..7 && c in 0..7) out += wall(rr, c, false) } } }
        return out.filter { wallFits(b, it) }
    }
    private fun search(b: Board, me: Int, depth: Int, alpha0: Float, beta: Float): Float {
        val w = winnerOf(b); if (w >= 0) return if (w == me) 1000f + depth else -1000f - depth
        if (depth == 0) return judge(b, me)
        val mover = b.turn; val maxing = mover == me
        var alpha = alpha0; var best = if (maxing) Float.NEGATIVE_INFINITY else Float.POSITIVE_INFINITY; var betaNow = beta
        val list = steps(b).sortedBy { distanceAfter(b, mover, it) } + candidateWalls(b, mover)
        for (m in list) { val c = b.copy(); apply(c, m); val v = search(c, me, depth - 1, alpha, betaNow)
            if (maxing) { if (v > best) best = v; if (v > alpha) alpha = v } else { if (v < best) best = v; if (v < betaNow) betaNow = v }
            if (alpha >= betaNow) break }
        return best
    }
    private fun winnerOf(b: Board): Int { for (i in 0 until b.players) if (atGoal(b.players, i, b.pawn[i])) return i; return -1 }
    private fun distanceAfter(b: Board, seat: Int, sq: Int): Int { val keep = b.pawn[seat]; b.pawn[seat] = sq; val d = distance(b, seat); b.pawn[seat] = keep; return d }

    /** The computer's move for the seat to play. */
    fun think(s: WallMazeState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s); val me = b.turn; val p = plan(strength); val rng = Random(s.seed * 6271 + s.moves.size * 17)
        val st = steps(b); if (st.isEmpty() && b.walls[me] == 0) return -1
        // A pawn one step from home just goes.
        st.firstOrNull { atGoal(b.players, me, it) }?.let { return it }
        val bestStep = st.minByOrNull { distanceAfter(b, me, it) }
        if (rng.nextFloat() < p.careless) return if (bestStep != null && (rng.nextFloat() < .7f || b.walls[me] == 0)) bestStep else candidateWalls(b, me).randomOrNull(rng) ?: bestStep ?: -1
        val depth = if (b.players > 2) 1 else p.depth
        val list = st.sortedBy { distanceAfter(b, me, it) } + candidateWalls(b, me).let { w -> if (p.wallTaste < 1f) w.filter { rng.nextFloat() < p.wallTaste } else w }
        val clock = SearchClock(1500, stop); var best = bestStep ?: list.first(); var bv = Float.NEGATIVE_INFINITY
        for (m in list) {
            if (clock.late()) break
            val c = b.copy(); apply(c, m)
            var v = search(c, me, depth - 1, bv - p.noise - .01f, Float.POSITIVE_INFINITY) + (rng.nextFloat() - .5f) * 2 * p.noise
            // Keep a wall or two for later unless it really helps now.
            if (isWall(m)) v -= .25f + (if (b.walls[me] <= 2) .4f else 0f)
            if (v > bv) { bv = v; best = m }
        }
        return best
    }
    fun hint(s: WallMazeState, stop: () -> Boolean = { false }) = think(s.copy(seed = 1), 16, stop)
}
