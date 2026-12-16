package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.random.Random

/**
 * One thing on the board. [kind] 0..4 are gems; see [CastleGems] for the rest. [uid] stays the same while it falls.
 * [hp] is how many hits a crate or a stone still takes; for a lantern it is the gem it calls.
 */
@Serializable
data class CastlePiece(val uid: Int, val kind: Int, val hp: Int = 0)

@Serializable
data class CastleGemsState(
    val level: Int,
    val board: List<CastlePiece>,
    val movesLeft: Int = 0,
    val moves: Int = 0,
    /** Kind -> how many are still to collect or break. */
    val goals: Map<Int, Int> = emptyMap(),
    val asked: Map<Int, Int> = goals,
    val kinds: Int = 4,
    val score: Int = 0,
    val undos: Int = 3,
    val hammers: Int = 2,
    val helps: Int = 0,
    val seed: Int = 1,
    val nextUid: Int = 1000,
    val endless: Boolean = false
)

/** A rocket's way across the board, for the picture. [at] is where it starts and [wait] when, in steps. */
data class CastleShot(val at: Int, val row: Boolean, val wait: Int)

data class CastleMove(
    val state: CastleGemsState,
    /** Everything that vanished -> after how many steps from the tap. */
    val gone: Map<Int, Int>,
    /** Crates and stones that were hit but still stand -> steps. */
    val cracked: Map<Int, Int>,
    val shots: List<CastleShot>, val booms: Map<Int, Pair<Int, Int>>, val called: Map<Int, Int>,
    val made: CastlePiece?, val madeAt: Int,
    /** uid -> row it falls from; new ones come from above the board. */
    val from: Map<Int, Int>,
    val points: Int, val mixed: Boolean, val group: Int
)

/** The castle room. Stars from levels pay for one repair after another; a finished room opens the next. */
@Serializable
data class CastleRoomState(val stars: Int = 0, val done: Int = 0, val room: Int = 0)

object CastleGems {
    const val COLS = 8
    const val ROWS = 9
    const val CELLS = COLS * ROWS
    const val ROCKET_ROW = 10
    const val ROCKET_COL = 11
    const val BOMB = 12
    const val LANTERN = 13
    const val CRATE = 20
    const val STONE = 21
    const val STAR_EVERY = 3000
    const val ROOM_STEPS = 12
    private const val LONGEST = 21

    fun isGem(p: CastlePiece) = p.kind < 10
    fun isPower(p: CastlePiece) = p.kind in 10..13
    private fun near(i: Int) = buildList { if (i >= COLS) add(i - COLS); if (i < CELLS - COLS) add(i + COLS); if (i % COLS > 0) add(i - 1); if (i % COLS < COLS - 1) add(i + 1) }

    /** All equal gems joined to this one, nearest first, each with its distance. */
    fun group(board: List<CastlePiece>, i: Int): Map<Int, Int> {
        if (!isGem(board[i])) return emptyMap()
        val out = LinkedHashMap<Int, Int>().apply { put(i, 0) }; val line = ArrayDeque(listOf(i))
        while (line.isNotEmpty()) { val c = line.removeFirst(); for (n in near(c)) if (n !in out && board[n].kind == board[i].kind) { out[n] = out.getValue(c) + 1; line += n } }
        return out
    }
    fun groups(board: List<CastlePiece>): List<Set<Int>> { val seen = HashSet<Int>(); return board.indices.filter { it !in seen && isGem(board[it]) }.map { group(board, it).keys.also(seen::addAll) }.filter { it.size > 1 } }
    fun powerFor(size: Int) = if (size >= 9) LANTERN else if (size >= 7) BOMB else if (size >= 5) ROCKET_ROW else 0
    fun canTap(board: List<CastlePiece>, i: Int) = isPower(board[i]) || group(board, i).size > 1
    private fun playable(board: List<CastlePiece>) = board.any(::isPower) || groups(board).isNotEmpty()

    /** Taps a gem group or a power. Null when there is nothing to blast. */
    fun tap(s: CastleGemsState, i: Int): CastleMove? {
        val p = s.board.getOrNull(i) ?: return null
        if (isPower(p)) return blast(s, i, emptyMap(), null)
        val g = group(s.board, i); if (g.size < 2) return null
        val power = powerFor(g.size); val rng = Random(s.seed)
        val made = if (power == 0) null else CastlePiece(s.nextUid, if (power == ROCKET_ROW && rng.nextBoolean()) ROCKET_COL else power, if (power == LANTERN) p.kind else 0)
        return blast(s, i, g, made)
    }

    /** The hammer takes out any one thing. */
    fun hammer(s: CastleGemsState, i: Int): CastleMove? = if (s.hammers <= 0) null else blast(s.copy(hammers = s.hammers - 1, helps = s.helps + 1), i, mapOf(i to 0), null, free = true)

    private fun blast(s: CastleGemsState, at: Int, group: Map<Int, Int>, made: CastlePiece?, free: Boolean = false, extra: Map<Int, CastlePiece> = emptyMap()): CastleMove {
        val rng = Random(s.seed); val board = s.board.toMutableList(); for ((i, p) in extra) board[i] = p
        val gone = LinkedHashMap<Int, Int>(); val hits = HashMap<Int, Int>(); val hitAt = HashMap<Int, Int>()
        val shots = ArrayList<CastleShot>(); val booms = LinkedHashMap<Int, Pair<Int, Int>>(); val called = LinkedHashMap<Int, Int>(); val queue = ArrayDeque<Pair<Int, Int>>(); val fired = HashSet<Int>()
        fun strike(i: Int, t: Int) { val p = board[i]; if (p.kind >= CRATE) { hits[i] = (hits[i] ?: 0) + 1; hitAt[i] = minOf(hitAt[i] ?: 99, t) } else if (isPower(p)) { if (fired.add(i)) { queue += i to t; gone[i] = t } } else if (i !in gone || gone.getValue(i) > t) gone[i] = t }
        fun row(i: Int, t: Int) { shots += CastleShot(i, true, t); for (c in 0 until COLS) strike(i / COLS * COLS + c, t + abs(c - i % COLS)) }
        fun col(i: Int, t: Int) { shots += CastleShot(i, false, t); for (r in 0 until ROWS) strike(r * COLS + i % COLS, t + abs(r - i / COLS)) }
        fun ring(i: Int, reach: Int, t: Int) { booms[i] = t to reach; for (r in -reach..reach) for (c in -reach..reach) { val y = i / COLS + r; val x = i % COLS + c; if (y in 0 until ROWS && x in 0 until COLS) strike(y * COLS + x, t + maxOf(abs(r), abs(c)) / 2) } }
        fun lines(i: Int, t: Int) { for (d in -1..1) { val y = i / COLS + d; val x = i % COLS + d; if (y in 0 until ROWS) row(y * COLS + i % COLS, t); if (x in 0 until COLS) col(i / COLS * COLS + x, t) } }
        fun fire(i: Int, t: Int) = when (board[i].kind) {
            ROCKET_ROW -> row(i, t); ROCKET_COL -> col(i, t); BOMB -> ring(i, 1, t)
            else -> board.indices.filter { board[it].kind == board[i].hp }.forEachIndexed { k, c -> called[c] = t + 1 + k / 4; strike(c, t + 3 + k / 4) }
        }
        var mixed = false
        if (extra.isNotEmpty()) extra.keys.sorted().forEachIndexed { k, i -> strike(i, k * 2) }
        else if (isPower(board[at]) && !free) {
            // Two powers side by side join into something bigger.
            val mate = near(at).filter { isPower(board[it]) }.maxByOrNull { board[it].kind }; val a = board[at].kind; val b = mate?.let { board[it].kind } ?: 0
            gone[at] = 0; fired += at
            if (mate == null) fire(at, 0) else {
                mixed = true; gone[mate] = 0; fired += mate; val lo = minOf(a, b); val hi = maxOf(a, b)
                when {
                    hi == LANTERN && lo == LANTERN -> { for (i in board.indices) strike(i, (abs(i / COLS - at / COLS) + abs(i % COLS - at % COLS)) / 2 + 1); booms[at] = 0 to 4 }
                    hi == LANTERN -> { val lamp = if (a == LANTERN) at else mate; board.indices.filter { board[it].kind == board[lamp].hp }.forEachIndexed { k, c -> called[c] = 1 + k / 4; board[c] = CastlePiece(board[c].uid, if (lo == BOMB) BOMB else if (rng.nextBoolean()) ROCKET_ROW else ROCKET_COL); strike(c, 4 + k) } }
                    lo == BOMB -> ring(at, 3, 0)
                    hi == BOMB -> lines(at, 0)
                    else -> { row(at, 0); col(at, 0) }
                }
            }
        } else if (free) strike(at, 0)
        else { gone.putAll(group); for ((i, t) in group) for (n in near(i)) if (board[n].kind >= CRATE && n !in hits) strike(n, t) }
        while (queue.isNotEmpty()) { val (i, t) = queue.removeFirst(); fire(i, t) }

        val cracked = HashMap<Int, Int>(); for ((i, n) in hits) { if (board[i].hp - n <= 0) gone[i] = hitAt.getValue(i) else { board[i] = board[i].copy(hp = board[i].hp - n); cracked[i] = hitAt.getValue(i) } }
        val goals = s.goals.toMutableMap(); for (i in gone.keys) goals[s.board[i].kind]?.let { goals[s.board[i].kind] = (it - 1).coerceAtLeast(0) }
        val points = if (group.size > 1) group.size * group.size * 5 + (gone.size - group.size) * 20 else gone.size * 20 + if (mixed) 100 else 0

        // Everything above a gap falls; new gems come in from the top.
        val next = arrayOfNulls<CastlePiece>(CELLS); val from = HashMap<Int, Int>(); var uid = s.nextUid + 1
        for (c in 0 until COLS) {
            var low = ROWS - 1
            for (r in ROWS - 1 downTo 0) { val i = r * COLS + c; val p = if (made != null && i == at) made else if (i in gone) null else board[i]; if (p != null) { next[low * COLS + c] = p; if (low != r) from[p.uid] = r; low-- } }
            for (k in low downTo 0) { val p = CastlePiece(uid++, rng.nextInt(s.kinds)); next[k * COLS + c] = p; from[p.uid] = k - low - 1 }
        }
        val full = next.map { it!! }; val paid = !free && !s.endless
        val end = s.copy(board = if (playable(full)) full else mix(full, rng), goals = goals, score = s.score + points, movesLeft = if (paid) s.movesLeft - 1 else s.movesLeft, seed = rng.nextInt(1, Int.MAX_VALUE), nextUid = uid)
        return CastleMove(end, gone, cracked, shots, booms, called, made, at, from, points, mixed, group.size)
    }

    /** No two alike side by side: the gems change places until some are. */
    private fun mix(board: List<CastlePiece>, rng: Random): List<CastlePiece> {
        val spots = board.indices.filter { isGem(board[it]) }; var go = 0
        while (true) {
            val next = board.toMutableList(); val gems = spots.map { board[it] }.shuffled(rng); spots.forEachIndexed { k, i -> next[i] = gems[k] }
            if (playable(next)) return next
            if (go++ > 40) { val i = spots.firstOrNull { a -> near(a).any { it in spots } } ?: spots.first(); val n = near(i).firstOrNull { it in spots } ?: i; next[n] = next[n].copy(kind = next[i].kind); if (n == i) next[i] = CastlePiece(next[i].uid, BOMB); return next }
        }
    }

    /** Moves that were not needed light up as rockets and fire together. */
    fun finale(s: CastleGemsState): CastleMove? {
        if (s.endless || s.movesLeft <= 0) return null
        val rng = Random(s.seed); val spots = s.board.indices.filter { isGem(s.board[it]) }.shuffled(rng).take(s.movesLeft.coerceAtMost(7)); if (spots.isEmpty()) return null
        return blast(s, spots.first(), emptyMap(), null, free = true, extra = spots.associateWith { s.board[it].copy(kind = if (rng.nextBoolean()) ROCKET_ROW else ROCKET_COL) }).let { m -> val bonus = m.points + s.movesLeft * 50; m.copy(points = bonus, state = m.state.copy(score = s.score + bonus, movesLeft = s.movesLeft)) }
    }

    /** What a sensible player would tap: something that helps the goal or digs towards it, else the biggest group. */
    fun advice(s: CastleGemsState): Int {
        val want = s.goals.filterValues { it > 0 }; var best = -1; var top = -1.0; val b = s.board
        fun goal(i: Int) = b[i].kind in want
            fun block(i: Int) = b[i].kind >= CRATE && b[i].kind in want
        val blocks = b.indices.filter(::block)
        b.forEachIndexed { i, p -> if (isPower(p)) {
            val reach = when (p.kind) { ROCKET_ROW -> b.indices.filter { it / COLS == i / COLS }; ROCKET_COL -> b.indices.filter { it % COLS == i % COLS }; BOMB -> b.indices.filter { abs(it / COLS - i / COLS) <= 1 && abs(it % COLS - i % COLS) <= 1 }; else -> b.indices.filter { b[it].kind == p.hp } }
            val v = 3.0 + reach.count(::block) * 7 + reach.count { goal(it) && !block(it) } * 2.2 + if (near(i).any { isPower(b[it]) }) 25 else 0; if (v > top) { top = v; best = i } } }
        for (g in groups(b)) { val k = b[g.first()].kind
            val broken = g.flatMap(::near).distinct().count(::block)
            // Clearing close above or beside a crate brings new gems to it.
            val close = if (blocks.isEmpty()) 0.0 else g.count { i -> blocks.any { abs(it / COLS - i / COLS) + abs(it % COLS - i % COLS) <= 2 } } * .9
            val v = g.size * .8 + (if (k in want) g.size * 2.2 else 0.0) + broken * 7 + close + when { g.size >= 9 -> 10.0; g.size >= 7 -> 7.0; g.size >= 5 -> 5.0; else -> 0.0 }
            if (v > top) { top = v; best = g.minBy { i -> blocks.minOfOrNull { abs(it / COLS - i / COLS) + abs(it % COLS - i % COLS) } ?: -i } } }
        return best
    }

    fun new(level: Int, seed: Int, endless: Boolean): CastleGemsState {
        val rng = Random(seed * 37 + level)
        if (endless) { val b = List(CELLS) { CastlePiece(it, rng.nextInt(5)) }; return CastleGemsState(level, if (playable(b)) b else mix(b, rng), kinds = 5, seed = rng.nextInt(1, Int.MAX_VALUE), endless = true) }
        val kinds = if (level <= 3) 3 + level / 3 else if (level <= 6) 4 else 5
        val board = MutableList(CELLS) { CastlePiece(it, rng.nextInt(kinds)) }
        // Crates from level 3, stones from level 6, in patterns that are the same on both sides.
        val theme = level % 6
        fun put(r: Int, c: Int, kind: Int, hp: Int) { for (x in listOf(c, COLS - 1 - c)) board[r * COLS + x] = board[r * COLS + x].copy(kind = kind, hp = hp) }
        val tough = if (level >= 12 && level % 2 == 0) 2 else 1
        if (level >= 3) when (theme) {
            3 -> { for (c in 0..3) put(ROWS - 1, c, CRATE, tough); if (level > 8) for (c in 1..2) put(ROWS - 2, c, CRATE, 1) }
            4 -> for (r in 3..6) { put(r, 0, CRATE, tough); if (level > 8) put(r, 1, CRATE, 1) }
            5 -> for ((r, c) in listOf(4 to 3, 5 to 3, 6 to 2, 6 to 3, 3 to 3)) put(r, c, CRATE, tough)
            0 -> { for (c in 1..2) put(5, c, STONE, 2); for (c in 2..3) put(8, c, CRATE, tough) }
            1 -> if (level >= 7) for ((r, c) in listOf(8 to 0, 7 to 0, 8 to 1, 8 to 3, 7 to 3)) put(r, c, STONE, 2)
            else -> if (level >= 8) { for ((r, c) in listOf(2 to 1, 5 to 1, 4 to 3)) put(r, c, STONE, if (level > 14) 3 else 2); put(8, 2, CRATE, tough); put(8, 3, CRATE, tough) }
        }
        val goals = LinkedHashMap<Int, Int>(); for (k in listOf(CRATE, STONE)) board.count { it.kind == k }.let { if (it > 0) goals[k] = it }
        val gems = if (goals.isEmpty()) (if (level < 3) 1 else 2) else if (level % 4 == 0 && goals.size == 1) 1 else if (goals.size == 1) (level / 5).coerceIn(0, 2) else 0
        for (k in (0 until kinds).shuffled(rng).take(gems)) goals[k] = ((if (gems == 1) 18 else 14) + level / 2).coerceAtMost(45)
        var s = CastleGemsState(level, board, goals = goals, kinds = kinds, seed = rng.nextInt(1, Int.MAX_VALUE), movesLeft = 99)
        if (!playable(s.board)) s = s.copy(board = mix(s.board, rng))
        // The computer plays the level a few times; you get what it needed and a good deal more. A level that takes
        // too long is made lighter until it is a pleasure again.
        fun needed(x: CastleGemsState) = List(4) { k -> var g = x.copy(seed = x.seed / 2 + k * 991); var n = 0; while (!won(g) && n < 34) { g = tap(g, advice(g))!!.state; n++ }; n }.sorted()[2]
        var n = needed(s); var go = 0
        while (n > LONGEST && go++ < 12) {
            val b = s.board.toMutableList(); val hard = b.indices.filter { b[it].hp > 1 && b[it].kind >= CRATE }; val low = b.indices.filter { b[it].kind >= CRATE && it % COLS < COLS / 2 }
            if (hard.isNotEmpty()) for (i in hard) b[i] = b[i].copy(hp = b[i].hp - 1) else if (low.size > 2) { val i = low.random(rng); for (c in listOf(i, i / COLS * COLS + COLS - 1 - i % COLS)) b[c] = b[c].copy(kind = rng.nextInt(kinds), hp = 0) }
            val left = LinkedHashMap<Int, Int>(); for ((k, v) in s.goals) left[k] = if (k >= CRATE) b.count { it.kind == k } else (v * 4 / 5).coerceAtLeast(10)
            s = s.copy(board = if (playable(b)) b else mix(b, rng), goals = left.filterValues { it > 0 }); n = needed(s)
        }
        val moves = (ceil(n * (if (level < 6) 2.0 else if (level < 12) 1.6 else 1.45)) + 3).toInt().coerceAtLeast(if (level < 6) 14 else 11)
        return s.copy(movesLeft = moves, moves = moves, asked = s.goals)
    }

    fun won(s: CastleGemsState) = !s.endless && s.goals.values.all { it == 0 }
    fun lost(s: CastleGemsState) = !s.endless && !won(s) && s.movesLeft <= 0
    fun stars(s: CastleGemsState): Int { val part = s.movesLeft / s.moves.coerceAtLeast(1).toFloat(); return ((if (part >= .24f) 3 else if (part >= .08f) 2 else 1) - (if (s.helps >= 3) 1 else 0)).coerceAtLeast(1) }

    fun price(done: Int) = if (done < 2) 1 else if (done % ROOM_STEPS < 7) 2 else 3
    fun restore(r: CastleRoomState): CastleRoomState? = price(r.done).let { if (r.stars < it || roomReady(r)) null else r.copy(stars = r.stars - it, done = r.done + 1) }
    /** All twelve repairs of this room are done. */
    fun roomReady(r: CastleRoomState) = r.done >= (r.room + 1) * ROOM_STEPS
}
