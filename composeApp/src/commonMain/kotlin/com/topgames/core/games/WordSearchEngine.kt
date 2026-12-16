package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Word Search: themed words hidden in a square of letters. Drag along a line to circle one.
// Themes are hand-written in files/words/themes.txt. Small grids hide words left to right and downwards only;
// bigger ones add diagonals, then backwards words.

@Serializable
data class SearchWord(val word: String, val shown: String, val start: Int, val dir: Int)

@Serializable
data class WordSearchState(
    val theme: String,
    val size: Int,
    /** size * size letters, row by row, lower case. */
    val letters: String,
    val words: List<SearchWord>,
    /** Indexes into [words] in the order found. */
    val found: List<Int> = emptyList(),
    val hints: Int = 0,
    /** Words a hint pointed at (their first letter glows). */
    val pointed: List<Int> = emptyList(),
    val seconds: Int = 0,
    val level: Int = 1,
    val endless: Boolean = false,
    val daily: Boolean = false,
    /** Endless: grid size choice 0..3. */
    val grade: Int = 1,
    val settled: Boolean = false,
    val streak: Int = 0, val done: Int = 0, val points: Int = 0
)

object WordSearch {
    /** The eight directions as (row step, column step): right, down, down-right, up-right, then the backwards four. */
    val Dirs = listOf(0 to 1, 1 to 0, 1 to 1, -1 to 1, 0 to -1, -1 to 0, -1 to -1, 1 to -1)
    val DirNames = listOf("to the right", "down", "down and to the right", "up and to the right", "to the left", "up", "up and to the left", "down and to the left")
    val Grades = listOf("Small 8×8", "Medium 10×10", "Large 12×12", "Huge 14×14")
    val GradeSizes = listOf(8, 10, 12, 14)

    data class Theme(val name: String, val words: List<String>)

    private var cache: Pair<String, List<Theme>>? = null
    val themes: List<Theme> get() {
        val t = WordBank.text("themes"); cache?.let { if (it.first === t) return it.second }
        return WordBank.lines("themes").mapNotNull { l -> val k = l.indexOf(':'); if (k < 0) null else Theme(l.substring(0, k).trim(), l.substring(k + 1).split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }) }.also { cache = t to it }
    }

    /** How a level is built: grid size, number of words, and how many directions are allowed (2, 4 or 8). */
    data class Plan(val size: Int, val count: Int, val dirs: Int)
    fun plan(level: Int): Plan = when {
        level <= 5 -> Plan(8, 6, 2)
        level <= 12 -> Plan(8, 7, 4)
        level <= 22 -> Plan(9, 8, 4)
        level <= 35 -> Plan(10, 9, 8)
        level <= 55 -> Plan(11, 10, 8)
        level <= 80 -> Plan(12, 11, 8)
        level <= 120 -> Plan(13, 12, 8)
        else -> Plan(14, 13, 8)
    }
    fun gradePlan(grade: Int) = when (grade) { 0 -> Plan(8, 7, 4); 1 -> Plan(10, 9, 8); 2 -> Plan(12, 11, 8); else -> Plan(14, 13, 8) }

    /** Common letters fill the gaps, so the grid reads like English without spelling much by accident. */
    private const val FILL = "eeeeeeeeaaaaaaaarrrrrriiiiiioooooottttttnnnnnnsssssllllllcccccuuuudddpppmmmhhhggbbffyywkv"

    fun cellOf(size: Int, r: Int, c: Int) = r * size + c
    fun cells(size: Int, w: SearchWord): List<Int> { val (dr, dc) = Dirs[w.dir]; val r0 = w.start / size; val c0 = w.start % size; return w.word.indices.map { cellOf(size, r0 + dr * it, c0 + dc * it) } }

    /** Builds a grid for [theme]: picks [plan.count] words that fit and places them, longest first. Seeded, so the same seed gives the same grid. */
    fun build(theme: Theme, plan: Plan, seed: Int): WordSearchState {
        val r = Random(seed); val n = plan.size
        repeat(40) { attempt ->
            val pool = theme.words.map { it to it.replace(" ", "").replace("-", "") }.filter { it.second.length in 3..n && it.second.all { ch -> ch in 'a'..'z' } }.shuffled(r).take(plan.count).sortedByDescending { it.second.length }
            val grid = CharArray(n * n) { ' ' }; val placed = ArrayList<SearchWord>()
            var ok = true
            for ((shown, w) in pool) {
                var put = false
                for (t in 0 until 300) {
                    val d = r.nextInt(plan.dirs); val (dr, dc) = Dirs[d]
                    val r0 = r.nextInt(n); val c0 = r.nextInt(n); val r1 = r0 + dr * (w.length - 1); val c1 = c0 + dc * (w.length - 1)
                    if (r1 !in 0 until n || c1 !in 0 until n) continue
                    val cs = w.indices.map { cellOf(n, r0 + dr * it, c0 + dc * it) }
                    // Sharing a letter is fine; laying a word inside another one is not.
                    if (cs.withIndex().any { (k, c) -> grid[c] != ' ' && grid[c] != w[k] }) continue
                    if (placed.any { p -> cells(n, p).containsAll(cs) || cs.containsAll(cells(n, p)) }) continue
                    for ((k, c) in cs.withIndex()) grid[c] = w[k]
                    placed += SearchWord(w, shown, cs[0], d); put = true; break
                }
                if (!put) { ok = false; break }
            }
            if (!ok || placed.size < minOf(plan.count, 3)) return@repeat
            for (i in grid.indices) if (grid[i] == ' ') grid[i] = FILL[r.nextInt(FILL.length)]
            val s = WordSearchState(theme.name, n, String(grid), placed)
            // Every word must be there exactly once, in any direction, or a player could circle the wrong copy.
            if (placed.all { p -> occurrences(s, p.word) == 1 }) return s
        }
        error("Could not build a grid for ${theme.name} at size $n")
    }

    fun occurrences(s: WordSearchState, w: String): Int {
        var count = 0; val n = s.size
        for (start in 0 until n * n) for ((dr, dc) in Dirs) {
            val r0 = start / n; val c0 = start % n; val r1 = r0 + dr * (w.length - 1); val c1 = c0 + dc * (w.length - 1)
            if (r1 !in 0 until n || c1 !in 0 until n) continue
            if (w.indices.all { s.letters[cellOf(n, r0 + dr * it, c0 + dc * it)] == w[it] }) count++
        }
        return if (w == w.reversed()) count / 2 else count
    }

    fun themeFor(level: Int): Int { val n = themes.size; val k = level - 1; return if (k < n) (k * 37) % n else (0 until n).shuffled(Random(k / n * 131 + 7))[k % n] }
    fun new(level: Int): WordSearchState = build(themes[themeFor(level)], plan(level), level * 7919 + 1).copy(level = level)
    fun daily(day: Long): WordSearchState { val r = Random(day * 3571 + 9); return build(themes[r.nextInt(themes.size)], Plan(11, 10, 8), r.nextInt()).copy(daily = true) }
    fun endless(grade: Int, seed: Int, avoid: String = ""): WordSearchState {
        val r = Random(seed); var t = themes[r.nextInt(themes.size)]; if (t.name == avoid) t = themes[(themes.indexOf(t) + 1) % themes.size]
        return build(t, gradePlan(grade), r.nextInt()).copy(endless = true, grade = grade)
    }

    /** The cells from [a] to [b] when they lie on one of the eight lines, else null. */
    fun line(size: Int, a: Int, b: Int): List<Int>? {
        val r0 = a / size; val c0 = a % size; val r1 = b / size; val c1 = b % size; val dr = r1 - r0; val dc = c1 - c0
        if (!(dr == 0 || dc == 0 || kotlin.math.abs(dr) == kotlin.math.abs(dc))) return null
        val len = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc)); val sr = dr.coerceIn(-1, 1); val sc = dc.coerceIn(-1, 1)
        return (0..len).map { cellOf(size, r0 + sr * it, c0 + sc * it) }
    }

    /** Circles the word on [path] (either way round), if it is one not found yet. */
    fun circle(s: WordSearchState, path: List<Int>): Pair<WordSearchState, Int>? {
        if (path.size < 3) return null
        val i = s.words.indices.firstOrNull { it !in s.found && cells(s.size, s.words[it]).let { c -> c == path || c == path.reversed() } } ?: return null
        return s.copy(found = s.found + i, pointed = s.pointed - i) to i
    }

    fun won(s: WordSearchState) = s.found.size == s.words.size

    /** One plain sentence about a word still hidden, the shortest first, with its first letter shown on the board. */
    fun hint(s: WordSearchState): Pair<String, Int>? {
        val left = s.words.indices.filter { it !in s.found }.ifEmpty { return null }
        val i = left.firstOrNull { it in s.pointed } ?: left.minBy { s.words[it].word.length }
        val w = s.words[i]; val r = w.start / s.size + 1; val c = w.start % s.size + 1
        return "${w.shown.uppercase()} starts at the glowing ${w.word[0].uppercaseChar()} in row $r, column $c, and runs ${DirNames[w.dir]}." to i
    }
    fun point(s: WordSearchState, i: Int) = s.copy(pointed = (s.pointed + i).distinct(), hints = s.hints + 1)

    fun stars(s: WordSearchState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun score(s: WordSearchState) = (s.words.size * 100 + s.size * 30 - s.hints * 80 - s.seconds / 3).coerceAtLeast(100)
    fun praise(s: WordSearchState) = when { s.hints == 0 && s.seconds < s.words.size * 12 -> "Eagle eyes!"; s.hints == 0 -> "Every word found!"; else -> "All found!" }
}
