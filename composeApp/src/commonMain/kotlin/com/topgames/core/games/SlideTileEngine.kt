package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Slide Puzzle of [n] by [n]. [cells] holds the tile on each square: 1 to n*n-1, and 0 for the gap. Home for tile t is square t-1; the gap's
 * home is the last square. [picture] is 0 for numbers or the picture drawn on the tiles. [par] is how many tile moves our own careful way takes
 * from [start]; a good player can beat it. [moves] counts tiles moved.
 */
@Serializable
data class SlideTileState(
    val level: Int, val grade: Int, val endless: Boolean, val n: Int, val picture: Int, val start: List<Int>, val par: Int,
    val cells: List<Int> = start, val moves: Int = 0, val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object SlideTile {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    const val Pictures = 4
    fun gap(s: SlideTileState) = s.cells.indexOf(0)
    fun solved(s: SlideTileState) = s.cells.indices.all { s.cells[it] == (it + 1) % (s.n * s.n) }
    fun home(n: Int, t: Int) = if (t == 0) n * n - 1 else t - 1
    fun placed(s: SlideTileState) = s.cells.indices.count { s.cells[it] != 0 && s.cells[it] == it + 1 }
    fun stars(s: SlideTileState) = when { s.moves <= s.par -> 3; s.moves <= s.par * 3 / 2 + 4 -> 2; else -> 1 }
    fun score(s: SlideTileState) = (s.n * s.n * 8 + s.par / 2 + 20 - ((s.moves - s.par).coerceAtLeast(0) / 2) - s.hints * 6).coerceAtLeast(20)

    /** The tiles that slide when square [i] is pressed: every tile between it and the gap, nearest the gap first. Empty when [i] isn't in line with the gap. */
    fun line(s: SlideTileState, i: Int): List<Int> {
        val g = gap(s); val n = s.n; if (i == g || i !in s.cells.indices) return emptyList()
        return when {
            i / n == g / n -> if (i < g) (g - 1 downTo i).toList() else (g + 1..i).toList()
            i % n == g % n -> if (i < g) (g - n downTo i step n).toList() else (g + n..i step n).toList()
            else -> emptyList()
        }
    }
    /** Slides the tiles between [i] and the gap one square towards the gap. */
    fun press(s: SlideTileState, i: Int): SlideTileState {
        val run = line(s, i); if (run.isEmpty()) return s
        val g = gap(s); val change = HashMap<Int, Int>(); var to = g
        for (k in run) { change[to] = s.cells[k]; to = k }; change[i] = 0
        val (c, l) = s.log.move(s.cells, change); return s.copy(cells = c, log = l, moves = s.moves + run.size)
    }
    fun undo(s: SlideTileState): SlideTileState { val (c, l) = s.log.undo(s.cells) ?: return s; return s.copy(cells = c, log = l, moves = s.moves - moved(s.cells, c)) }
    fun redo(s: SlideTileState): SlideTileState { val (c, l) = s.log.redo(s.cells) ?: return s; return s.copy(cells = c, log = l, moves = s.moves + moved(s.cells, c)) }
    private fun moved(a: List<Int>, b: List<Int>) = a.indices.count { a[it] != b[it] } - 1
    fun restart(s: SlideTileState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, moves = 0) }

    /** True when the tiles can be put back in order: the classic count of pairs out of order, with the gap's row on even boards. */
    fun canSolve(n: Int, cells: List<Int>): Boolean {
        var inv = 0; val t = cells.filter { it != 0 }; for (a in t.indices) for (b in a + 1 until t.size) if (t[a] > t[b]) inv++
        return if (n % 2 == 1) inv % 2 == 0 else (inv + (n - 1 - cells.indexOf(0) / n)) % 2 == 0
    }

    // ==================== OUR OWN WAY ====================

    /**
     * Puts the tiles back the way people learn it: the top rows one by one, the last two tiles of each row together; then the two bottom rows
     * column by column, two tiles at a time; then the last corner. Each stage is a small search that moves only the gap. Returns the squares the
     * gap goes to, one after another.
     */
    fun plan(n: Int, cells: List<Int>): List<Int> {
        val b = cells.toIntArray(); val locked = BooleanArray(n * n); val way = ArrayList<Int>()
        fun stage(tiles: List<Int>, homes: List<Int>) {
            if (tiles.indices.all { b[homes[it]] == tiles[it] }) { homes.forEach { locked[it] = true }; return }
            val steps = search(n, b, locked, tiles, homes) ?: error("stuck")
            for (g in steps) { val at = b.indexOf(0); b[at] = b[g]; b[g] = 0; way += g }
            homes.forEach { locked[it] = true }
        }
        for (r in 0 until n - 2) { for (c in 0 until n - 2) stage(listOf(r * n + c + 1), listOf(r * n + c)); stage(listOf(r * n + n - 1, r * n + n), listOf(r * n + n - 2, r * n + n - 1)) }
        for (c in 0 until n - 2) stage(listOf((n - 2) * n + c + 1, (n - 1) * n + c + 1), listOf((n - 2) * n + c, (n - 1) * n + c))
        val last = listOf((n - 2) * n + n - 2, (n - 2) * n + n - 1, (n - 1) * n + n - 2); stage(last.map { it + 1 }, last)
        return way
    }
    /** Fewest gap moves that bring [tiles] to [homes] without touching [locked] squares; the other tiles don't matter here. */
    private fun search(n: Int, b: IntArray, locked: BooleanArray, tiles: List<Int>, homes: List<Int>): List<Int>? {
        val size = n * n; val k = tiles.size
        fun pack(g: Int, p: IntArray): Int { var x = g; for (q in p) x = x * size + q; return x }
        val startP = IntArray(k) { b.indexOf(tiles[it]) }; val start = pack(b.indexOf(0), startP)
        val goalP = homes.toIntArray()
        val back = HashMap<Int, Int>(); back[start] = -1; val q = ArrayDeque<Int>(); q += start
        while (q.isNotEmpty()) {
            val cur = q.removeFirst(); var x = cur; val p = IntArray(k); for (j in k - 1 downTo 0) { p[j] = x % size; x /= size }; val g = x
            if (p.contentEquals(goalP)) {
                val out = ArrayList<Int>(); var c = cur
                while (back[c] != -1) { var y = c; repeat(k) { y /= size }; out += y; c = back[c]!! }
                return out.reversed()
            }
            for (d in 0..3) {
                val e = when (d) { 0 -> if (g >= n) g - n else -1; 1 -> if (g % n < n - 1) g + 1 else -1; 2 -> if (g < size - n) g + n else -1; else -> if (g % n > 0) g - 1 else -1 }
                if (e < 0 || locked[e]) continue
                val np = p.copyOf(); for (j in 0 until k) if (np[j] == e) np[j] = g
                val key = pack(e, np); if (key !in back) { back[key] = cur; q += key }
            }
        }
        return null
    }

    // ==================== MAKING ====================

    class Plan(val n: Int, val grade: Int, val walk: Int)
    /** Small boards first; [walk] above 0 makes a gentle board that is only that many random gap moves from done. */
    fun plan(level: Int): Plan = when {
        level == 1 -> Plan(3, 0, 6)
        level == 2 -> Plan(3, 0, 12)
        level <= 4 -> Plan(3, 0, 24)
        level <= 10 -> Plan(3, 1, 0)
        level <= 14 -> Plan(4, 1, 40)
        level <= 30 -> Plan(4, 2, 0)
        level % 4 == 0 && level < 80 -> Plan(4, 2, 0)
        level <= 60 -> Plan(5, 3, 0)
        level % 3 == 0 -> Plan(6, 4, 0)
        else -> Plan(5, 3, 0)
    }
    fun pictureFor(level: Int) = if (level < 3) 0 else if (level % 2 == 1) 1 + (level / 2) % Pictures else 0

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, picture: Int = -1, done: Int = 0, points: Int = 0): SlideTileState {
        val p = if (size > 0) Plan(size, (size - 2).coerceAtMost(4), 0) else plan(level); val n = p.n; val rng = Random(seed)
        val solvedCells = List(n * n) { (it + 1) % (n * n) }
        var cells: List<Int>
        while (true) {
            if (p.walk > 0) {
                val b = solvedCells.toIntArray(); var g = n * n - 1; var last = -1
                repeat(p.walk) { val opts = listOf(g - n, g + 1, g + n, g - 1).filterIndexed { d, e -> e in 0 until n * n && (d % 2 == 0 || e / n == g / n) && e != last }; val e = opts[rng.nextInt(opts.size)]; b[g] = b[e]; b[e] = 0; last = g; g = e }
                cells = b.toList()
            } else {
                cells = solvedCells.shuffled(rng)
                if (!canSolve(n, cells)) { val m = cells.toMutableList(); val a = m.indexOfFirst { it != 0 }; val c = m.indexOfLast { it != 0 }; val t = m[a]; m[a] = m[c]; m[c] = t; cells = m }
            }
            // Never start with most tiles already home.
            if (cells.indices.count { cells[it] != 0 && cells[it] == it + 1 } <= n * n / 3 && cells != solvedCells) break
        }
        val pic = if (picture >= 0) picture else pictureFor(level)
        return SlideTileState(level, p.grade, endless, n, pic, cells, plan(n, cells).size, done = done, points = points)
    }

    // ==================== HINTS ====================

    /** The next tile to slide on our own way, with the tile it is working on and that tile's home square. */
    fun hint(s: SlideTileState): LogicHint? {
        if (solved(s)) return null
        val n = s.n; val way = plan(n, s.cells); if (way.isEmpty()) return null
        val square = way[0]; val tile = s.cells[square]
        // Which tile is this stage working on? The first tile, in our order, not yet home.
        val order = buildList { for (r in 0 until n - 2) for (c in 0 until n) add(r * n + c + 1); for (c in 0 until n - 2) { add((n - 2) * n + c + 1); add((n - 1) * n + c + 1) }; add((n - 2) * n + n - 1); add((n - 2) * n + n); add((n - 1) * n + n - 1) }
        val aim = order.first { s.cells[home(n, it)] != it }
        val aimAt = s.cells.indexOf(aim)
        val row = (aim - 1) / n; val col = (aim - 1) % n
        val words = when {
            tile == aim -> "Slide $aim one step closer to its home."
            row < n - 2 && col >= n - 2 -> "${row * n + n - 1} and ${row * n + n} finish row ${row + 1} together. Bring them in as a pair."
            row < n - 2 -> "Row ${row + 1} first. Bring the gap round to $aim so it can slide home."
            aim == n * n - 1 || aim == (n - 2) * n + n - 1 || aim == (n - 2) * n + n -> "Only the last corner is left. Circle its tiles into order."
            else -> "Now the bottom rows, a column at a time. Bring the gap round to $aim."
        }
        return LogicHint(words, setOf(square), setOf(aimAt, home(n, aim)), aim)
    }
    fun follow(s: SlideTileState, h: LogicHint) = press(s, h.at.first())
}
