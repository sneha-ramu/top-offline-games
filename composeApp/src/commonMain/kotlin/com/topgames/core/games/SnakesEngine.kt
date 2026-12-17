package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** A board: squares 1..cols*rows going to and fro from the bottom left, with ladders (foot to top) and snakes (head to tail). */
class SnakesBoard(val cols: Int, val rows: Int, val ladders: Map<Int, Int>, val snakes: Map<Int, Int>, val theme: Int) {
    val last = cols * rows
    /** Middle of a square in squares from the bottom left; 0 is the place beside square 1 where everyone starts. */
    fun x(s: Int): Float { if (s <= 0) return -.5f; val r = (s - 1) / cols; val c = (s - 1) % cols; return (if (r % 2 == 0) c else cols - 1 - c) + .5f }
    fun y(s: Int): Float = if (s <= 0) .5f else (s - 1) / cols + .5f
}

/**
 * A round of Snakes & Ladders. Everything on the board is luck, but a flute is yours to use: play it when you land on a snake and you may stay.
 * [at] is each seat's square, 0 before the first throw.
 */
@Serializable
data class SnakesState(
    val level: Int,
    /** Which board; the same number always makes the same one. */
    val board: Int,
    /** For each of the four seats: 0 nobody, 1 a person, 2 the computer. */
    val seats: List<Int>,
    val at: List<Int> = listOf(0, 0, 0, 0),
    val flutes: List<Int>,
    val turn: Int = 0,
    val seed: Int = 1,
    /** True while the player to move stands on a snake's head and may play a flute. */
    val choosing: Boolean = false,
    /** The throw just made, kept because a six throws again after a choice. */
    val die: Int = 0,
    val winner: Int = -1,
    val turns: Int = 0,
    val wins: List<Int> = listOf(0, 0, 0, 0),
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** One throw shown in steps: the squares hopped over, then a ladder or a snake from [from] to [to], or a choice to make. */
class SnakesStep(val state: SnakesState, val seat: Int, val hops: List<Int>, val from: Int, val to: Int, val kind: Kind) { enum class Kind { NONE, LADDER, SNAKE, CHOICE, WON } }

object Snakes {
    const val THEMES = 5
    private val made = LinkedHashMap<Int, SnakesBoard>()
    /** Boards grow from 36 to 100 squares over the first levels; higher numbers have more and longer snakes. */
    fun board(n: Int): SnakesBoard = made[n] ?: build(n).also { if (made.size > 8) made.remove(made.keys.first()); made[n] = it }

    private fun build(n: Int): SnakesBoard {
        val cols = when { n <= 1 -> 6; n <= 3 -> 7; n <= 5 -> 8; n <= 8 -> 9; else -> 10 }; val rows = cols; val last = cols * rows
        val climbs = when (cols) { 6 -> 3; 7 -> 4; 8 -> 5; 9 -> 6; else -> 6 + n % 3 }; val bites = when (cols) { 6 -> 2; 7 -> 3; 8 -> 4; 9 -> 5; else -> (6 + (n - 9) / 4).coerceAtMost(8) }
        val rng = Random(n * 7717 + 5); var best: SnakesBoard? = null; var most = -1f
        repeat(90) {
            val used = HashSet<Int>(); val lines = ArrayList<FloatArray>(); val b = SnakesBoard(cols, rows, emptyMap(), emptyMap(), 0); val up = LinkedHashMap<Int, Int>(); val down = LinkedHashMap<Int, Int>()
            fun free(a: Int, z: Int, wide: Float): Boolean {
                if (a in used || z in used) return false
                val l = floatArrayOf(b.x(a), b.y(a), b.x(z), b.y(z)); if (lines.any { apart(it, l) < wide }) return false
                lines += l; used += a; used += z; return true
            }
            // Long ones first, they need the room. Snakes start all over the board, ladders start low.
            var tries = 0; val longSnake = (rows * .42f + n * .04f).coerceAtMost(rows * .75f)
            while (down.size < bites && tries++ < 400) { val head = rng.nextInt(cols + 2, last); val row = (head - 1) / cols; val drop = 1 + rng.nextInt(maxOf(1, minOf(row, if (down.size < 2) longSnake.toInt() else (rows * .4f).toInt()))); val tr = row - drop; if (tr < 0) continue; val tail = tr * cols + 1 + rng.nextInt(cols); if (abs(b.x(head) - b.x(tail)) > drop + 1.6f || tail == 1) continue; if (head - tail < cols || hypot(b.x(head) - b.x(tail), b.y(head) - b.y(tail)) < 1.7f) continue; if (free(head, tail, 1.02f)) down[head] = tail }
            tries = 0
            while (up.size < climbs && tries++ < 400) { val foot = rng.nextInt(2, last - cols); val row = (foot - 1) / cols; val rise = 1 + rng.nextInt(maxOf(1, minOf(rows - 1 - row, if (up.isEmpty()) (rows * .6f).toInt() else (rows * .42f).toInt()))); val tr = row + rise; if (tr >= rows) continue; val top = tr * cols + 1 + rng.nextInt(cols); if (top >= last || abs(b.x(foot) - b.x(top)) > rise * .8f + .6f) continue; if (top - foot < cols || hypot(b.x(foot) - b.x(top), b.y(foot) - b.y(top)) < 1.7f) continue; if (free(foot, top, .95f)) up[foot] = top }
            // Never two snakes' heads side by side right under the finish.
            if (down.keys.count { it > last - 6 } > 1) return@repeat
            var near = 9f; for (i in lines.indices) for (j in 0 until i) near = minOf(near, apart(lines[i], lines[j]))
            val v = (up.size + down.size) * 3f + near; if (v > most) { most = v; best = SnakesBoard(cols, rows, up, down, (n - 1) % THEMES) }
        }
        return best!!
    }
    /** The shortest way between two straight lines. */
    private fun apart(a: FloatArray, b: FloatArray): Float {
        fun side(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) = (qx - px) * (ry - py) - (qy - py) * (rx - px)
        if (side(a[0], a[1], a[2], a[3], b[0], b[1]) * side(a[0], a[1], a[2], a[3], b[2], b[3]) < 0 && side(b[0], b[1], b[2], b[3], a[0], a[1]) * side(b[0], b[1], b[2], b[3], a[2], a[3]) < 0) return 0f
        fun to(px: Float, py: Float, l: FloatArray): Float { val dx = l[2] - l[0]; val dy = l[3] - l[1]; val t = (((px - l[0]) * dx + (py - l[1]) * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-4f)).coerceIn(0f, 1f); return hypot(px - l[0] - dx * t, py - l[1] - dy * t) }
        return minOf(minOf(to(a[0], a[1], b), to(a[2], a[3], b)), minOf(to(b[0], b[1], a), to(b[2], b[3], a)))
    }

    fun rivals(level: Int) = when { level <= 2 -> listOf(1, 0, 2, 0); level % 4 == 0 -> listOf(1, 2, 2, 2); level % 2 == 1 -> listOf(1, 2, 2, 0); else -> listOf(1, 0, 2, 0) }
    /** Flutes at the start: yours get fewer, the computer's more. Everyone sees them on the cards. */
    fun yourFlutes(level: Int) = when { level <= 4 -> 3; level <= 12 -> 2; else -> 1 }
    fun computerFlutes(level: Int) = when { level <= 3 -> 0; level <= 12 -> 1; else -> 2 }

    fun new(level: Int, board: Int, seed: Int, seats: List<Int>, endless: Boolean = false, friend: Boolean = false, wins: List<Int> = listOf(0, 0, 0, 0)): SnakesState {
        val on = seats.indices.filter { seats[it] > 0 }; val first = FairDice.pick(seed, on.size)
        val flutes = seats.map { if (it == 0) 0 else if (friend) 2 else if (it == 1) yourFlutes(level) else computerFlutes(level) }
        return SnakesState(level, board, seats, flutes = flutes, turn = if (!friend && !endless && level <= 3) on.first() else on[first.face], seed = first.next, endless = endless, friend = friend, wins = wins)
    }

    fun throwDie(s: SnakesState): Pair<Int, SnakesState> { val r = FairDice.roll(s.seed); return r.face to s.copy(die = r.face, seed = r.next) }

    /**
     * Walks the number in [SnakesState.die], by the rules played at home in India: a pawn needs a six to come onto
     * the board (it lands on square 1 and throws again), and the last square needs the exact number; a throw that
     * would go past it leaves the pawn where it is.
     */
    fun walk(s: SnakesState): SnakesStep {
        val b = board(s.board); val seat = s.turn; val hops = ArrayList<Int>(); var p = s.at[seat]; hops += p
        if ((p == 0 && s.die != 6) || (p > 0 && p + s.die > b.last)) return SnakesStep(after(s), seat, hops, p, p, SnakesStep.Kind.NONE)
        if (p == 0) { p = 1; hops += p } else repeat(s.die) { p += 1; hops += p }
        fun put(q: Int) = s.copy(at = s.at.mapIndexed { i, v -> if (i == seat) q else v })
        if (p == b.last) return SnakesStep(put(p).copy(winner = seat, wins = s.wins.mapIndexed { i, w -> if (i == seat) w + 1 else w }), seat, hops, p, p, SnakesStep.Kind.WON)
        b.ladders[p]?.let { return SnakesStep(after(put(it)), seat, hops, p, it, SnakesStep.Kind.LADDER) }
        b.snakes[p]?.let { return if (s.flutes[seat] > 0) SnakesStep(put(p).copy(choosing = true), seat, hops, p, p, SnakesStep.Kind.CHOICE) else SnakesStep(after(put(it)), seat, hops, p, it, SnakesStep.Kind.SNAKE) }
        return SnakesStep(after(put(p)), seat, hops, p, p, SnakesStep.Kind.NONE)
    }
    /** On a snake's head: play a flute and stay, or slide down and keep it. */
    fun choose(s: SnakesState, play: Boolean): SnakesStep {
        val seat = s.turn; val p = s.at[seat]; val to = if (play) p else board(s.board).snakes.getValue(p)
        val n = s.copy(choosing = false, at = s.at.mapIndexed { i, v -> if (i == seat) to else v }, flutes = s.flutes.mapIndexed { i, f -> if (i == seat && play) f - 1 else f })
        return SnakesStep(after(n), seat, listOf(p), p, to, if (play) SnakesStep.Kind.NONE else SnakesStep.Kind.SNAKE)
    }
    private fun after(s: SnakesState): SnakesState { if (s.die == 6) return s.copy(die = 0); var t = s.turn; do t = (t + 1) % 4 while (s.seats[t] == 0); return s.copy(turn = t, die = 0, turns = s.turns + 1) }

    /** The computer plays a flute when the way down is long, sooner when it has plenty. */
    fun wantsFlute(s: SnakesState): Boolean { val b = board(s.board); val p = s.at[s.turn]; val drop = p - b.snakes.getValue(p); return drop >= b.cols * (if (s.flutes[s.turn] >= 2) 1.2f else 2f) || p > b.last * .8f }
    fun stars(s: SnakesState): Int { val you = s.seats.indexOf(1); val left = s.flutes[you]; return if (left > 0) 3 else 2 }
    fun score(s: SnakesState): Int { val b = board(s.board); return 100 + s.seats.indices.filter { s.seats[it] == 2 }.sumOf { b.last - s.at[it] } + s.level * 10 }
}
