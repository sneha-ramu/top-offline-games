package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Mini Crossword: a five by five grid. Every answer is a common word with a plain clue.
// Grids are filled ahead of time by tools/words/make_minis.py (files/words/minis.txt); clues live in clues.txt.

@Serializable
data class MiniState(
    val puzzle: Int,
    /** 25 characters, row by row: the answer letter, or '#' for a black square. */
    val grid: String,
    /** What the player has written: a letter, or ' ' for empty. Black squares stay '#'. */
    val typed: String = grid.map { if (it == '#') '#' else ' ' }.joinToString(""),
    val cursor: Int = grid.indexOfFirst { it != '#' },
    val across: Boolean = true,
    /** Cells a check found wrong (cleared again when the player writes there). */
    val wrong: Set<Int> = emptySet(),
    /** Cells given away by Reveal or a hint. */
    val given: Set<Int> = emptySet(),
    val checks: Int = 0,
    val hints: Int = 0,
    val seconds: Int = 0,
    val level: Int = 1,
    val endless: Boolean = false,
    val daily: Boolean = false,
    /** Endless: 0 short words, 1 longer words. */
    val grade: Int = 1,
    val settled: Boolean = false,
    val streak: Int = 0, val done: Int = 0, val points: Int = 0
)

/** One answer in the grid: its number, its direction, its cells, the answer and the clue. */
data class MiniEntry(val number: Int, val across: Boolean, val cells: List<Int>, val answer: String, val clue: String) {
    val label get() = "$number ${if (across) "Across" else "Down"}"
}

/** A hint: one sentence, and the cell it is about. [fix] means the letter there is wrong; otherwise the letter is shown. */
data class MiniHint(val words: String, val cell: Int, val letter: Char, val fix: Boolean)

object MiniCrossword {
    const val SIZE = 5
    val Grades = listOf("Short words", "Longer words")

    private var gridsCache: Pair<String, List<String>>? = null
    private var cluesCache: Pair<String, Map<String, String>>? = null
    val grids: List<String> get() { val t = WordBank.text("minis"); gridsCache?.let { if (it.first === t) return it.second }; return t.lineSequence().map { it.trim() }.filter { it.length == 25 && !it.startsWith("# ") }.toList().also { gridsCache = t to it } }
    val clues: Map<String, String> get() { val t = WordBank.text("clues"); cluesCache?.let { if (it.first === t) return it.second }; return WordBank.lines("clues").mapNotNull { l -> val k = l.indexOf('|'); if (k < 0) null else l.substring(0, k).trim() to l.substring(k + 1).trim() }.toMap().also { cluesCache = t to it } }

    fun blacks(grid: String) = grid.count { it == '#' }
    /** Grids with eight black squares are mostly three-letter words; six black squares bring longer ones. */
    fun gradeOf(grid: String) = if (blacks(grid) >= 8) 0 else 1

    /** All answers, numbered as in a newspaper: across first by number, then down. */
    private val entryCache = HashMap<String, List<MiniEntry>>()
    fun entries(grid: String): List<MiniEntry> = if (!WordBank.has("clues")) build(grid) else synchronized(entryCache) { entryCache.getOrPut(grid) { build(grid) } }
    private fun build(grid: String): List<MiniEntry> {
        val out = ArrayList<MiniEntry>(); var n = 0; val numbers = IntArray(25)
        fun open(i: Int) = i in 0..24 && grid[i] != '#'
        for (i in 0 until 25) {
            if (!open(i)) continue
            val r = i / 5; val c = i % 5
            val startsAcross = (c == 0 || !open(i - 1)) && c + 2 < 5 && open(i + 1) && open(i + 2)
            val startsDown = (r == 0 || !open(i - 5)) && r + 2 < 5 && open(i + 5) && open(i + 10)
            if (startsAcross || startsDown) numbers[i] = ++n
        }
        for (dir in listOf(true, false)) for (i in 0 until 25) {
            if (numbers[i] == 0) continue
            val step = if (dir) 1 else 5; val r = i / 5; val c = i % 5
            val starts = if (dir) (c == 0 || !open(i - 1)) && c + 2 < 5 && open(i + 1) && open(i + 2) else (r == 0 || !open(i - 5)) && r + 2 < 5 && open(i + 5) && open(i + 10)
            if (!starts) continue
            val cells = ArrayList<Int>(); var k = i
            while (open(k) && (dir.not() || k / 5 == r)) { cells += k; k += step; if (dir && k % 5 == 0) break }
            val answer = cells.map { grid[it] }.joinToString("")
            out += MiniEntry(numbers[i], dir, cells, answer, if (WordBank.has("clues")) clues[answer] ?: answer else answer)
        }
        return out
    }
    fun numbers(grid: String): Map<Int, Int> = entries(grid).associate { it.cells.first() to it.number }

    fun entryAt(s: MiniState, cell: Int = s.cursor, across: Boolean = s.across): MiniEntry? = entries(s.grid).firstOrNull { it.across == across && cell in it.cells } ?: entries(s.grid).firstOrNull { cell in it.cells }

    /** The order levels go through the grids: thirty short-word grids first, then short and longer ones in turn. */
    val levelOrder: List<Int> get() {
        val short = grids.indices.filter { gradeOf(grids[it]) == 0 }; val long = grids.indices.filter { gradeOf(grids[it]) == 1 }
        val out = ArrayList(short.take(30)); val a = short.drop(30); val b = long
        for (k in 0 until maxOf(a.size, b.size)) { if (k < b.size) out += b[k]; if (k < a.size) out += a[k] }
        return out
    }
    fun puzzleFor(level: Int): Int { val order = levelOrder; val size = order.size; val n = level - 1; if (n < size) return order[n]; return order[(0 until size).shuffled(Random(n / size * 7919 + 5))[n % size]] }

    fun fromPuzzle(i: Int, level: Int = 1, endless: Boolean = false, daily: Boolean = false, grade: Int = 1) = MiniState(i, grids[i], level = level, endless = endless, daily = daily, grade = grade)
    fun new(level: Int) = fromPuzzle(puzzleFor(level), level)
    fun daily(day: Long): MiniState { val r = Random(day * 7727 + 11); return fromPuzzle(r.nextInt(grids.size), daily = true) }
    fun endless(grade: Int, seed: Int, avoid: Int = -1): MiniState {
        val all = grids.indices.filter { gradeOf(grids[it]) == grade }.ifEmpty { grids.indices.toList() }
        val r = Random(seed); var pick = all.random(r); if (pick == avoid && all.size > 1) pick = all[(all.indexOf(pick) + 1) % all.size]
        return fromPuzzle(pick, endless = true, grade = grade)
    }

    fun solved(s: MiniState) = s.grid.indices.all { s.grid[it] == '#' || s.typed[it] == s.grid[it] }
    fun full(s: MiniState) = s.typed.none { it == ' ' }

    private fun put(s: MiniState, cell: Int, ch: Char) = s.copy(typed = s.typed.substring(0, cell) + ch + s.typed.substring(cell + 1), wrong = s.wrong - cell)

    /** Writes a letter at the cursor and moves on to the next empty square of the answer, or the next answer. */
    fun type(s: MiniState, ch: Char): MiniState {
        if (solved(s) || s.grid[s.cursor] == '#') return s
        if (s.cursor in s.given) return advance(s)
        val t = put(s, s.cursor, ch.lowercaseChar())
        return advance(t)
    }
    private fun advance(s: MiniState): MiniState {
        val e = entryAt(s) ?: return s
        val at = e.cells.indexOf(s.cursor)
        val after = e.cells.drop(at + 1).firstOrNull { s.typed[it] == ' ' } ?: e.cells.take(at).firstOrNull { s.typed[it] == ' ' }
        if (after != null) return s.copy(cursor = after)
        if (at + 1 < e.cells.size) return s.copy(cursor = e.cells[at + 1])
        return nextEntry(s, 1, true)
    }

    /** Clears the cursor square, or steps back and clears the one before. */
    fun back(s: MiniState): MiniState {
        if (solved(s)) return s
        if (s.typed[s.cursor] != ' ' && s.cursor !in s.given) return put(s, s.cursor, ' ')
        val e = entryAt(s) ?: return s; val at = e.cells.indexOf(s.cursor)
        if (at <= 0) return s
        val prev = e.cells[at - 1]
        return if (prev in s.given) s.copy(cursor = prev) else put(s.copy(cursor = prev), prev, ' ')
    }

    /** A tap on a square: the cursor goes there; a second tap on it turns the direction. */
    fun tap(s: MiniState, cell: Int): MiniState {
        if (cell !in 0..24 || s.grid[cell] == '#') return s
        if (cell == s.cursor) { val other = entries(s.grid).any { it.across != s.across && cell in it.cells }; return if (other) s.copy(across = !s.across) else s }
        val keep = entries(s.grid).any { it.across == s.across && cell in it.cells }
        return s.copy(cursor = cell, across = if (keep) s.across else !s.across)
    }

    /** Moves to the next (or previous) answer, to its first empty square. */
    fun nextEntry(s: MiniState, step: Int, skipFull: Boolean = false): MiniState {
        val all = entries(s.grid); val now = entryAt(s) ?: return s; var i = all.indexOf(now)
        repeat(all.size) {
            i = (i + step + all.size) % all.size; val e = all[i]
            if (!skipFull || e.cells.any { s.typed[it] == ' ' }) return s.copy(cursor = e.cells.firstOrNull { s.typed[it] == ' ' } ?: e.cells.first(), across = e.across)
        }
        return s
    }
    fun select(s: MiniState, e: MiniEntry) = s.copy(cursor = e.cells.firstOrNull { s.typed[it] == ' ' } ?: e.cells.first(), across = e.across)

    /** Marks every filled square that is wrong. */
    fun check(s: MiniState): MiniState = s.copy(wrong = s.grid.indices.filter { s.grid[it] != '#' && s.typed[it] != ' ' && s.typed[it] != s.grid[it] }.toSet(), checks = s.checks + 1)
    fun revealCell(s: MiniState, cell: Int = s.cursor) = if (s.grid[cell] == '#') s else put(s, cell, s.grid[cell]).let { it.copy(given = it.given + cell) }
    fun revealEntry(s: MiniState) = (entryAt(s)?.cells ?: emptyList()).fold(s) { t, c -> if (t.typed[c] == t.grid[c]) t else revealCell(t, c) }
    fun revealAll(s: MiniState) = s.grid.indices.fold(s) { t, c -> if (t.grid[c] == '#' || t.typed[c] == t.grid[c]) t else revealCell(t, c) }

    /**
     * The next small step. A wrong letter comes first. Otherwise the answer nearest to done gets its next letter,
     * so one hint always helps finish something.
     */
    fun hint(s: MiniState): MiniHint? {
        if (solved(s)) return null
        val all = entries(s.grid)
        val bad = s.grid.indices.firstOrNull { s.grid[it] != '#' && s.typed[it] != ' ' && s.typed[it] != s.grid[it] }
        if (bad != null) { val e = all.first { bad in it.cells }; return MiniHint("The ${wordPlace(e.cells.indexOf(bad))} letter of ${e.label} is not right.", bad, s.grid[bad], true) }
        val e = all.filter { it.cells.any { c -> s.typed[c] == ' ' } }.minWith(compareBy<MiniEntry>({ it.cells.count { c -> s.typed[c] == ' ' } }, { if (it == entryAt(s)) 0 else 1 }))
        val cell = e.cells.first { s.typed[it] == ' ' }
        return MiniHint("${e.label}, “${e.clue}”: the ${wordPlace(e.cells.indexOf(cell))} letter is ${s.grid[cell].uppercaseChar()}.", cell, s.grid[cell], false)
    }
    fun follow(s: MiniState, h: MiniHint): MiniState { val e = entries(s.grid).first { h.cell in it.cells }; val t = if (h.fix) put(s, h.cell, ' ') else revealCell(s, h.cell); return t.copy(cursor = h.cell, across = e.across, hints = s.hints + 1) }

    fun helped(s: MiniState) = s.given.size + s.checks
    fun stars(s: MiniState) = when { helped(s) == 0 && s.hints == 0 && s.seconds <= 150 -> 3; s.given.size <= 2 && s.seconds <= 360 -> 2; else -> 1 }
    fun score(s: MiniState) = (1200 - s.seconds * 2 - s.given.size * 60 - s.checks * 40).coerceAtLeast(100)
    fun clock(sec: Int) = "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    fun praise(s: MiniState) = when { helped(s) == 0 && s.seconds < 60 -> "Lightning quick!"; helped(s) == 0 -> "Solved clean!"; else -> "Grid complete!" }
}
