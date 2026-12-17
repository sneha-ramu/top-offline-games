package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * A toy train set on a grid. Each tile keeps which of its four sides have track (north 1, east 2, south 4, west 8);
 * a tile holds at most two, so the track is always straight pieces, curves and ends. Water tiles become bridges and
 * hills become tunnels when track crosses them. Stations wait with an animal each; the level is done when one track
 * joins every station and the train has visited them all.
 */
@Serializable
data class TrainState(
    val level: Int = 1,
    val endless: Boolean = false,
    val cols: Int = 6,
    val rows: Int = 7,
    /** 0 grass, 1 water, 2 hill, 3 flowers. */
    val land: List<Int> = emptyList(),
    val track: List<Int> = emptyList(),
    val stations: List<Int> = emptyList(),
    /** The animal waiting at each station. */
    val riders: List<Int> = emptyList(),
    /** The order the newest pieces were laid in, so a crowded tile lets the oldest side go. */
    val laid: List<Int> = emptyList(),
    val done: Boolean = false,
    val trips: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = cols in 3..14 && rows in 3..14 && land.size == cols * rows && track.size == cols * rows && track.all { it.countOneBits() <= 2 && it in 0..15 } &&
        stations.isNotEmpty() && stations.all { it in 0 until cols * rows } && riders.size == stations.size && level >= 1 && TrainSet.symmetric(this)
}

object TrainSet {
    const val N = 1; const val E = 2; const val S = 4; const val W = 8
    val Dirs = listOf(N, E, S, W)
    fun opposite(d: Int) = when (d) { N -> S; S -> N; E -> W; else -> E }
    fun step(s: TrainState, i: Int, d: Int): Int { val x = i % s.cols; val y = i / s.cols
        return when (d) { N -> if (y > 0) i - s.cols else -1; S -> if (y < s.rows - 1) i + s.cols else -1; E -> if (x < s.cols - 1) i + 1 else -1; else -> if (x > 0) i - 1 else -1 } }
    fun dirTo(s: TrainState, a: Int, b: Int): Int = Dirs.firstOrNull { step(s, a, it) == b } ?: 0
    fun symmetric(s: TrainState) = (0 until s.cols * s.rows).all { i -> Dirs.all { d -> val j = step(s, i, d); (s.track[i] and d == 0) || (j >= 0 && s.track[j] and opposite(d) != 0) } }

    /** Stations per level: two first, then three, then four. */
    fun stationsFor(level: Int) = when { level <= 2 -> 2; level <= 6 -> 3; else -> 4 }

    fun new(level: Int, endless: Boolean, seed: Int, trips: Int = 0): TrainState {
        val r = Random(seed)
        val cols = if (endless) 7 else if (level <= 2) 5 else 6; val rows = if (endless) 8 else if (level <= 2) 6 else 7
        val n = cols * rows; val land = IntArray(n)
        // Set pieces for the first levels, so each teaches one thing.
        val stations: List<Int> = when {
            endless -> listOf(cols + 1, 2 * cols - 2, (rows - 2) * cols + 1, (rows - 1) * cols - 2)
            level == 1 -> listOf(2 * cols + 0, 2 * cols + cols - 1)                    // a straight line across
            level == 2 -> listOf(1 * cols + 1, (rows - 2) * cols + cols - 2)            // one bend
            else -> { val want = stationsFor(level); val picks = ArrayList<Int>(); var guard = 0
                while (picks.size < want && guard++ < 400) { val i = r.nextInt(n); val x = i % cols; val y = i / cols
                    if (picks.all { val px = it % cols; val py = it / cols; abs(px - x) + abs(py - y) >= 3 }) picks += i }
                picks }
        }
        // A river from level 3, hills from level 5, flowers always.
        if (!endless && level >= 3) { val vertical = level % 2 == 1; val at = if (vertical) cols / 2 else rows / 2
            for (k in 0 until (if (vertical) rows else cols)) { val i = if (vertical) k * cols + at else at * cols + k; if (i !in stations) land[i] = 1 } }
        if (endless) for (k in 0 until rows) if (k * cols + 3 !in stations) land[k * cols + 3] = 1
        val hills = if (endless) 3 else if (level >= 5) 1 + (level - 5) / 3 else 0
        repeat(hills.coerceAtMost(4)) { val i = r.nextInt(n); if (land[i] == 0 && i !in stations) land[i] = 2 }
        repeat(n / 6) { val i = r.nextInt(n); if (land[i] == 0 && i !in stations) land[i] = 3 }
        val riders = stations.indices.map { if (it == 0) -1 else listOf(2, 3, 5, 4, 15, 10, 12, 8, 7, 13)[(r.nextInt(10))] }
        return TrainState(level, endless, cols, rows, land.toList(), List(n) { 0 }, stations, riders, emptyList(), trips = trips, seed = seed)
    }

    /** Lays a piece of track between neighbouring tiles [a] and [b]. A tile already holding two pieces lets its oldest go. */
    fun lay(s: TrainState, a: Int, b: Int): TrainState {
        val d = dirTo(s, a, b); if (d == 0 || s.done) return s
        if (s.track[a] and d != 0) return s
        val t = s.track.toIntArray(); val laid = s.laid.toMutableList()
        fun make(room: Int, keep: Int) {
            if (t[room].countOneBits() < 2) return
            // Drop the side laid longest ago (not the one we keep).
            val sides = Dirs.filter { t[room] and it != 0 && it != keep }
            val old = sides.minByOrNull { side -> val key = edgeKey(s, room, side); laid.indexOf(key).let { if (it < 0) -1 else it } } ?: return
            val other = step(s, room, old); t[room] = t[room] and old.inv() and 15; if (other >= 0) t[other] = t[other] and opposite(old).inv() and 15
            laid.remove(edgeKey(s, room, old))
        }
        make(a, d); make(b, opposite(d))
        t[a] = t[a] or d; t[b] = t[b] or opposite(d); laid += edgeKey(s, a, d)
        return s.copy(track = t.toList(), laid = laid.takeLast(200))
    }
    /** Lifts every piece on tile [i]. */
    fun lift(s: TrainState, i: Int): TrainState {
        if (s.done || i !in s.track.indices || s.track[i] == 0) return s
        val t = s.track.toIntArray()
        for (d in Dirs) if (t[i] and d != 0) { val j = step(s, i, d); if (j >= 0) t[j] = t[j] and opposite(d).inv() and 15 }
        t[i] = 0
        return s.copy(track = t.toList(), laid = s.laid.filter { k -> val (x, d) = unKey(k); x != i && step(s, x, d) != i })
    }
    private fun edgeKey(s: TrainState, i: Int, d: Int): Int { val j = step(s, i, d); return if (d == N || d == W) edgeKey(s, j, opposite(d)) else i * 16 + d }
    private fun unKey(k: Int) = (k / 16) to (k % 16)

    /**
     * The way the train goes: from one end of the track joined to the first station to the other end, or once round
     * from the first station if the track is a loop. A train standing at one end ([near]) sets off from there, so it
     * shuttles back and forth like a toy train. Each step is a tile with the side it comes in by and the side it
     * leaves by (0 at an end).
     */
    fun route(s: TrainState, near: Int = -1): List<Triple<Int, Int, Int>> {
        val start = s.stations[0]; val ends = Dirs.filter { s.track[start] and it != 0 }
        if (ends.isEmpty()) return listOf(Triple(start, 0, 0))
        val n = s.cols * s.rows
        fun walk(from: Int, firstOut: Int): List<Triple<Int, Int, Int>> {
            val out = ArrayList<Triple<Int, Int, Int>>(); var i = from; var outD = firstOut; var inD = 0
            while (out.size <= n) {
                out += Triple(i, inD, outD); if (outD == 0) break
                val j = step(s, i, outD); if (j < 0) break
                inD = opposite(outD); i = j; outD = Dirs.firstOrNull { s.track[i] and it != 0 && it != inD } ?: 0
                if (i == from) { out += Triple(i, inD, 0); break }
            }
            return out
        }
        val one = walk(start, ends[0])
        if (one.size > 1 && one.last().first == start) return one
        val line = if (ends.size == 1) one else { val a = one.last().first; walk(a, Dirs.first { s.track[a] and it != 0 }) }
        return if (near >= 0 && near != line.first().first && near == line.last().first) line.reversed().map { (i, a, b) -> Triple(i, b, a) } else line
    }
    /** Every station the train can reach. */
    fun reached(s: TrainState): Set<Int> { val tiles = route(s).map { it.first }.toSet(); return s.stations.filter { it in tiles }.toSet() }
    fun joined(s: TrainState) = reached(s).size == s.stations.size
    fun progress(s: TrainState) = if (s.done) 1f else (reached(s).size - 1).coerceAtLeast(0) / (s.stations.size - 1f)
    fun pieces(s: TrainState) = s.track.count { it != 0 }

    /** The trip is over. In levels that wins; in endless the riders change and the next trip can start. */
    fun arrive(s: TrainState, seed: Int): TrainState {
        if (!joined(s)) return s
        if (!s.endless) return s.copy(done = true, trips = s.trips + 1)
        val r = Random(seed)
        return s.copy(trips = s.trips + 1, riders = s.stations.indices.map { if (it == 0) -1 else listOf(2, 3, 5, 4, 15, 10, 12, 8, 7, 13, 0, 1, 6, 9, 11, 14)[r.nextInt(16)] })
    }
    fun won(s: TrainState) = !s.endless && s.done
    fun stars(s: TrainState) = if (s.hints == 0) 3 else if (s.hints <= 2) 2 else 1
    fun clear(s: TrainState) = s.copy(track = List(s.cols * s.rows) { 0 }, laid = emptyList(), done = false)

    /** A way to join the stations, for the hint: a path from the end of the track (or the first station) to the nearest station not yet joined. */
    fun hintPath(s: TrainState): List<Int> {
        val got = reached(s); val todo = s.stations.filter { it !in got }; if (todo.isEmpty()) return emptyList()
        val tiles = route(s).map { it.first }
        val from = tiles.lastOrNull { s.track[it].countOneBits() <= 1 } ?: s.stations[0]
        // The shortest way round that does not cut through track already laid.
        val prev = IntArray(s.cols * s.rows) { -2 }; prev[from] = -1; val queue = ArrayDeque(listOf(from)); var found = -1
        while (queue.isNotEmpty() && found < 0) { val i = queue.removeFirst()
            for (d in Dirs) { val j = step(s, i, d); if (j < 0 || prev[j] != -2) continue
                val goal = j in todo; if (!goal && s.track[j] != 0) continue
                prev[j] = i; if (goal) { found = j; break }; queue.addLast(j) } }
        if (found >= 0) { val path = ArrayList<Int>(); var i = found; while (i >= 0) { path += i; i = prev[i] }; return path.reversed() }
        val goal = todo.minBy { abs(it % s.cols - from % s.cols) + abs(it / s.cols - from / s.cols) }
        val path = arrayListOf(from); var i = from
        while (i != goal && path.size < 40) { val dx = goal % s.cols - i % s.cols; val dy = goal / s.cols - i / s.cols
            i = if (abs(dx) >= abs(dy) && dx != 0) i + (if (dx > 0) 1 else -1) else i + (if (dy > 0) s.cols else -s.cols); path += i }
        return path
    }
}
