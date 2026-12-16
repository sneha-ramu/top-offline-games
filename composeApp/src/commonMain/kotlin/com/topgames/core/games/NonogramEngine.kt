package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** One nonogram. [art] holds the finished picture, one word per row, "." for an empty square and a letter for a colour. */
@Serializable
data class NonoState(
    val level: Int, val seed: Int, val endless: Boolean, val name: String, val art: List<String>,
    val cells: List<Int> = List(art.size * art[0].length) { 0 }, val log: GridLog = GridLog(),
    val slips: Int = 0, val hints: Int = 0, val grade: Int = 0, val done: Int = 0, val points: Int = 0
) {
    val w get() = art[0].length
    val h get() = art.size
    fun full(i: Int) = art[i / w][i % w] != '.'
    companion object { const val OPEN = 0; const val FILLED = 1; const val CROSS = 2 }
}

class NonoPicture(val name: String, val art: List<String>)

/** The rules: numbers beside a line tell how long its runs of coloured squares are, in order, with a gap between them. */
object Nono {
    val Grades = listOf("Small", "Medium", "Large", "Huge")
    val pictures: List<NonoPicture> by lazy { NonoPictures.lines().map { l -> val (n, a) = l.split("|"); NonoPicture(n, a.trim().split(" ")) } }

    // ---------- clues ----------
    fun clue(line: List<Boolean>): List<Int> = buildList { var n = 0; for (f in line) if (f) n++ else if (n > 0) { add(n); n = 0 }; if (n > 0) add(n) }
    fun rowClue(s: NonoState, y: Int) = clue(List(s.w) { s.full(y * s.w + it) })
    fun columnClue(s: NonoState, x: Int) = clue(List(s.h) { s.full(it * s.w + x) })
    /** The cells of a line: rows first, then columns. */
    fun line(w: Int, h: Int, n: Int): List<Int> = if (n < h) List(w) { n * w + it } else List(h) { it * w + n - h }

    /**
     * Which numbers of a clue are surely done, counted in from both ends, so they can be ticked off.
     * [known] holds OPEN, FILLED or CROSS.
     */
    fun ticks(known: List<Int>, clue: List<Int>): List<Boolean> {
        if (clue(known.map { it == NonoState.FILLED }) == clue) return clue.map { true }
        val out = BooleanArray(clue.size)
        fun walk(cells: List<Int>, order: List<Int>) {
            var i = 0
            for (k in order) {
                while (i < cells.size && cells[i] == NonoState.CROSS) i++
                var n = 0; while (i < cells.size && cells[i] == NonoState.FILLED) { n++; i++ }
                if (n != clue[k] || i < cells.size && cells[i] == NonoState.OPEN) return
                out[k] = true
            }
        }
        walk(known, clue.indices.toList()); walk(known.reversed(), clue.indices.reversed().toList()); return out.toList()
    }

    // ---------- line logic ----------
    /** What is certain in one line, or null when the clue doesn't fit what is there. */
    fun sure(known: IntArray, clue: List<Int>): IntArray? {
        val n = known.size; val m = clue.size
        // head[k][i]: the first i cells can hold the first k runs. tail likewise for the rest.
        fun table(cells: IntArray, runs: List<Int>): Array<BooleanArray> {
            val t = Array(m + 1) { BooleanArray(n + 1) }; t[0][0] = true
            for (k in 0..m) for (i in 1..n) {
                var ok = cells[i - 1] != NonoState.FILLED && t[k][i - 1]
                if (!ok && k > 0) { val r = runs[k - 1]; val from = i - r; if (from >= 0 && (from until i).none { cells[it] == NonoState.CROSS }) ok = if (from == 0) k == 1 else cells[from - 1] != NonoState.FILLED && t[k - 1][from - 1] }
                t[k][i] = ok
            }
            return t
        }
        val head = table(known, clue); if (!head[m][n]) return null
        val tail = table(known.reversedArray(), clue.reversed())
        val fill = BooleanArray(n); val free = BooleanArray(n)
        for (i in 0 until n) if (known[i] != NonoState.FILLED) for (k in 0..m) if (head[k][i] && tail[m - k][n - 1 - i]) { free[i] = true; break }
        for (k in 0 until m) { val r = clue[k]; for (a in 0..n - r) { val b = a + r
            if ((a until b).any { known[it] == NonoState.CROSS }) continue
            val left = if (a == 0) k == 0 else known[a - 1] != NonoState.FILLED && head[k][a - 1]; if (!left) continue
            val right = if (b == n) k == m - 1 else known[b] != NonoState.FILLED && tail[m - k - 1][n - b - 1]; if (!right) continue
            for (i in a until b) fill[i] = true } }
        return IntArray(n) { if (fill[it] && !free[it]) NonoState.FILLED else if (free[it] && !fill[it]) NonoState.CROSS else NonoState.OPEN }
    }

    /** Solves by looking at one line at a time. Reaching the end proves there is exactly one answer and nobody has to guess. */
    fun lineSolves(art: List<String>): Boolean {
        val h = art.size; val w = art[0].length; val cells = IntArray(w * h); val lines = List(w + h) { line(w, h, it) }; val clues = lines.map { l -> clue(l.map { art[it / w][it % w] != '.' }) }
        val todo = BooleanArray(w + h) { true }; var open = w * h
        while (true) {
            val n = todo.indices.firstOrNull { todo[it] } ?: break; todo[n] = false; val l = lines[n]; val got = sure(IntArray(l.size) { cells[l[it]] }, clues[n]) ?: return false
            for (k in l.indices) if (got[k] != cells[l[k]]) { cells[l[k]] = got[k]; open--; todo[if (n < h) h + k else k] = true }
        }
        return open == 0
    }

    // ---------- puzzles ----------
    private val Ornaments = listOf("Quilt patch", "Frosty tile", "Ice pattern", "Woven patch", "Winter rug", "Stained glass", "Knitted square", "Lace tile")
    private val Sets = listOf("bcw", "vpy", "rot", "dgl", "nbc", "ryo", "pvw", "gyd")
    private fun side(grade: Int, rng: Random) = when (grade) { 0 -> rng.nextInt(6, 9); 1 -> 10; 2 -> 12; else -> 15 }

    /** A pattern the same on both sides, in three matching colours, that can be solved line by line. */
    fun ornament(grade: Int, rng: Random): NonoPicture {
        val n = side(grade, rng); val half = (n + 1) / 2; val set = Sets.random(rng); val both = rng.nextBoolean()
        repeat(600) {
            var g = Array(n) { BooleanArray(half) { rng.nextFloat() < .56f } }
            fun at(y: Int, x: Int): Boolean { val c = if (x >= half) n - 1 - x else x; val r = if (both && y >= half) n - 1 - y else y; return r in 0 until n && c in 0 until half && g[r][c] }
            repeat(if (n > 10) 2 else 1) { g = Array(n) { y -> BooleanArray(half) { x -> var c = 0; for (a in -1..1) for (b in -1..1) if (at(y + a, x + b)) c++; if (c == 4 || c == 5) at(y, x) else c > 4 } } }
            val fill = List(n) { y -> List(n) { x -> at(y, x) } }; val count = fill.sumOf { r -> r.count { it } }
            if (count !in n * n * 42 / 100..n * n * 74 / 100 || fill.any { r -> r.none { it } } || (0 until n).any { x -> fill.none { it[x] } }) return@repeat
            val m = (n - 1) / 2f; val art = List(n) { y -> List(n) { x -> if (!fill[y][x]) '.' else { val d = (abs(x - m) + abs(y - m)).toInt(); set[(d / 2) % 3] } }.joinToString("") }
            if (lineSolves(art)) return NonoPicture(Ornaments[rng.nextInt(Ornaments.size)], art)
        }
        return pictures.filter { maxOf(it.art.size, it.art[0].length) <= n }.random(rng)
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = 1, done: Int = 0, points: Int = 0): NonoState {
        val rng = Random(seed); val p = if (!endless) (pictures.getOrNull(level - 1) ?: if (level % 3 == 0) mirrored(pictures.filter { it.art.size >= 10 }.random(rng)) else ornament(1 + level % 3, rng))
        else { val fit = pictures.filter { val n = maxOf(it.art.size, it.art[0].length); when (grade) { 0 -> n <= 8; 1 -> n in 9..10; 2 -> n in 11..13; else -> n > 13 } }; if (rng.nextInt(5) < 2) fit.random(rng).let { if (rng.nextBoolean()) mirrored(it) else it } else ornament(grade, rng) }
        return NonoState(level, seed, endless, p.name, p.art, grade = grade, done = done, points = points)
    }
    private fun mirrored(p: NonoPicture) = NonoPicture(p.name, p.art.map { it.reversed() })

    // ---------- moves ----------
    /**
     * Paints [at] with [value]. With [check], squares that can't be coloured are crossed instead and counted as slips (second part of the answer).
     * With [tidy], a finished line gets its last crosses by itself.
     */
    fun paint(s: NonoState, at: List<Int>, value: Int, check: Boolean, tidy: Boolean): Pair<NonoState, Set<Int>> {
        val wrong = mutableSetOf<Int>(); val set = mutableMapOf<Int, Int>()
        for (i in at) { if (value == NonoState.FILLED && check && !s.full(i)) { wrong += i; set[i] = NonoState.CROSS } else if (value == NonoState.CROSS && check && s.full(i)) { wrong += i; set[i] = NonoState.FILLED } else set[i] = value }
        if (tidy && value == NonoState.FILLED) { val now = s.cells.toMutableList(); set.forEach { (i, v) -> now[i] = v }; for (n in set.keys.flatMap { listOf(it / s.w, s.h + it % s.w) }.toSet()) { val l = line(s.w, s.h, n); if (clue(l.map { now[it] == NonoState.FILLED }) == clue(l.map { s.full(it) })) for (i in l) if (now[i] == NonoState.OPEN) set[i] = NonoState.CROSS } }
        val (cells, log) = s.log.move(s.cells, set); return s.copy(cells = cells, log = log, slips = s.slips + wrong.size) to wrong
    }
    fun undo(s: NonoState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: NonoState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    /** Won when every line fits its numbers, whatever the crosses say. */
    fun won(s: NonoState) = s.cells.indices.all { (s.cells[it] == NonoState.FILLED) == s.full(it) }
    fun left(s: NonoState) = s.cells.indices.count { s.full(it) && s.cells[it] != NonoState.FILLED }
    fun stars(s: NonoState) = when (s.slips * 2 + s.hints) { in 0..1 -> 3; in 2..5 -> 2; else -> 1 }
    fun score(s: NonoState) = (s.w * s.h * 5 + 100 - s.slips * 15 - s.hints * 20).coerceAtLeast(60)

    // ---------- hints ----------
    private fun List<Int>.said() = if (size < 2) joinToString() else dropLast(1).joinToString(", ") + " and " + last()
    fun hint(s: NonoState): LogicHint? {
        val bad = s.cells.indices.filter { s.cells[it] == NonoState.FILLED && !s.full(it) || s.cells[it] == NonoState.CROSS && s.full(it) }.toSet()
        if (bad.isNotEmpty()) return LogicHint(if (bad.size == 1) "This square can't be right. Take it back first." else "These ${bad.size} squares can't be right. Take them back first.", bad, wrong = true)
        var best: LogicHint? = null; var rank = Int.MAX_VALUE
        for (n in 0 until s.w + s.h) {
            val l = line(s.w, s.h, n); val now = IntArray(l.size) { s.cells[l[it]] }; if (now.none { it == NonoState.OPEN }) continue
            val c = clue(l.map { s.full(it) }); val got = sure(now, c) ?: continue; val fill = l.indices.filter { now[it] == NonoState.OPEN && got[it] == NonoState.FILLED }; val free = l.indices.filter { now[it] == NonoState.OPEN && got[it] == NonoState.CROSS }; if (fill.isEmpty() && free.isEmpty()) continue
            val where = if (n < s.h) "row ${n + 1}" else "column ${n - s.h + 1}"; val start = if (n < s.h) "Row ${n + 1}" else "Column ${n - s.h + 1}"; val need = c.sum() + c.size - 1; val fresh = now.all { it == NonoState.OPEN }; val paint = fill.isNotEmpty()
            val (r, words) = when {
                c.isEmpty() -> 0 to "$start has a 0, so nothing in it is coloured."
                now.count { it == NonoState.FILLED } == c.sum() -> 1 to "$start has all its coloured squares, so the rest stay empty."
                fill.size + now.count { it == NonoState.FILLED } == c.sum() && need == l.size && c.size > 1 -> 2 to "${c.said()} with a gap between them fill the whole of $where."
                c.size == 1 && c[0] == l.size -> 2 to "$start is ${c[0]} squares long and needs ${c[0]}, so all of it is coloured."
                fill.size + free.size == now.count { it == NonoState.OPEN } && paint -> 3 to "In $where there is only one way left to place ${c.said()}."
                c.size == 1 && fresh -> 4 to "Slide the ${c[0]} along $where. These squares are coloured wherever it stops."
                paint -> 5 to "However you place ${c.said()} in $where, these squares are always coloured."
                else -> 7 to "However you place ${c.said()} in $where, these squares always stay empty."
            }
            val rankNow = r * 100 - minOf(99, if (paint) fill.size * 3 else free.size)
            if (rankNow < rank) { rank = rankNow; best = LogicHint(words, (if (paint) fill else free).map { l[it] }.toSet(), l.toSet(), put = if (paint) NonoState.FILLED else NonoState.CROSS) }
        }
        return best
    }
    fun follow(s: NonoState, h: LogicHint, tidy: Boolean = true): NonoState = if (h.wrong) { val (c, l) = s.log.move(s.cells, h.at.associateWith { NonoState.OPEN }); s.copy(cells = c, log = l) } else paint(s, h.at.toList(), h.put, false, tidy).first
}
