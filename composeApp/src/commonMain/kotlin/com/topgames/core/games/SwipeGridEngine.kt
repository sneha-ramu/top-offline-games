package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Word Swipe: a square of letters that are all used by a short list of themed words. Swipe through touching letters
// to find a word; its letters leave and the letters above drop down. Every letter belongs to exactly one word.
// The generator builds each board backwards by tucking words into the columns, so a full solution always exists,
// Any listed word may be taken, even one that leaves the rest stuck; Undo goes back.

@Serializable
data class SwipeGridState(
    val size: Int,
    val theme: String,
    /** The words to find, in the order they are listed. */
    val words: List<String>,
    /** Columns from the bottom up. */
    val columns: List<String>,
    val ids: List<List<Int>>,
    val found: List<Int> = emptyList(),
    /** 0 shows the words, 1 their first letters and lengths, 2 lengths only. */
    val show: Int = 0,
    val hints: Int = 0,
    val slips: Int = 0,
    val bonus: List<String> = emptyList(),
    val seed: Int = 1,
    val level: Int = 1,
    val endless: Boolean = false,
    val grade: Int = 1,
    val solved: Int = 0,
    val score: Int = 0,
    val settled: Boolean = false,
)

object SwipeGrid {
    val Grades = listOf("Small", "Medium", "Large")

    data class Theme(val name: String, val words: List<String>)

    private var cache: Pair<String, List<Theme>>? = null
    fun themes(): List<Theme> {
        val text = WordBank.text("swipe"); cache?.let { if (it.first === text) return it.second }
        val list = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && ':' in it }.map { l ->
            val (n, rest) = l.split(':', limit = 2); Theme(n.trim(), rest.split(',').map { it.trim().lowercase() }.filter { w -> w.length in 3..8 && w.all { it in 'a'..'z' } }.distinct())
        }.filter { it.words.size >= 8 }
        cache = text to list; return list
    }

    fun sizeFor(level: Int) = when { level <= 3 -> 3; level <= 15 -> 4; level <= 50 -> 5; else -> if (level % 4 == 0) 5 else 6 }
    fun showFor(level: Int) = when { level <= 12 -> 0; level <= 40 -> 1; else -> if (level % 3 == 0) 1 else 2 }

    fun at(s: SwipeGridState, cell: Int): Char? = s.columns.getOrNull(cell % s.size)?.getOrNull(cell / s.size)

    fun new(level: Int): SwipeGridState = make(levelSeed(level, 165), sizeFor(level), showFor(level), level, false, 1)
    fun endless(grade: Int, seed: Int, solved: Int = 0, score: Int = 0): SwipeGridState =
        make(seed, 4 + grade.coerceIn(0, 2), if (grade == 0) 0 else if (grade == 1) 1 else 2, 1, true, grade).copy(solved = solved, score = score)

    private fun make(seed: Int, size: Int, show: Int, level: Int, endless: Boolean, grade: Int): SwipeGridState {
        val all = themes(); val r = Random(seed)
        for (attempt in 0 until 400) {
            val theme = all[(r.nextInt(all.size) + attempt) % all.size]
            val pick = choose(theme.words, size, r) ?: continue
            val cols = build(pick, size, r) ?: continue
            var id = 0
            return SwipeGridState(size, theme.name, pick.sortedWith(compareBy({ it.length }, { it })), cols, cols.map { c -> c.map { id++ } }, show = show, seed = seed, level = level, endless = endless, grade = grade)
        }
        error("No board for seed $seed")
    }

    /** Words whose letters add up to fill the square exactly, from 3 to about 6 words. */
    private fun choose(words: List<String>, size: Int, r: Random): List<String>? {
        val goal = size * size; val most = (size * size + 3) / 3; val least = if (size <= 3) 2 else (goal + 6) / 7
        val pool = words.filter { it.length <= maxOf(size + 2, 4) && it.length <= goal }.shuffled(r)
        var steps = 0
        fun go(i: Int, left: Int, got: List<String>): List<String>? {
            if (++steps > 30000) return null
            if (left == 0) return if (got.size in least..most) got else null
            if (i >= pool.size || got.size >= most) return null
            val w = pool[i]
            if (w.length <= left && got.none { it == w }) go(i + 1, left - w.length, got + w)?.let { return it }
            return go(i + 1, left, got)
        }
        return go(0, goal, emptyList())
    }

    /** Tucks the words in one by one, the last word to be found first, each along a path of touching cells. */
    private fun build(words: List<String>, size: Int, r: Random): List<String>? {
        var cols = List(size) { "" }
        for (w in words.shuffled(r)) cols = tuck(cols, w, size, r) ?: return null
        return cols.takeIf { c -> c.all { it.length == size } }
    }

    private fun tuck(cols: List<String>, w: String, size: Int, r: Random): List<String>? {
        val h = cols.map { it.length }; val path = ArrayList<Int>(); val used = HashSet<Int>(); val per = IntArray(size); var tries = 0
        // Cells near the bottom first, so columns grow evenly.
        fun ok(cell: Int): Boolean { val c = cell % size; val row = cell / size; return h[c] + per[c] + 1 <= size && row <= h[c] + per[c] + (w.length - path.size - 1).coerceAtMost(size) }
        fun valid(): Boolean = (0 until size).all { c -> val rows = path.filter { it % size == c }.map { it / size }; rows.all { it < h[c] + rows.size } }
        fun go(): Boolean {
            if (++tries > 4000) return false
            if (path.size == w.length) return valid()
            val last = path.lastOrNull()
            val next = (if (last == null) (0 until size * size).toList() else wordGridAround(last, size, size)).filter { it !in used && ok(it) }
                .map { it to (it / size) - h[it % size] + r.nextFloat() * 1.5f }.sortedBy { it.second }.map { it.first }
            for (cell in next) {
                path += cell; used += cell; per[cell % size]++
                if (go()) return true
                path.removeAt(path.size - 1); used -= cell; per[cell % size]--
            }
            return false
        }
        if (!go()) return null
        return cols.mapIndexed { c, col ->
            val mine = path.withIndex().filter { it.value % size == c }.associate { it.value / size to w[it.index] }
            if (mine.isEmpty()) col else { val out = StringBuilder(); var k = 0; for (row in 0 until col.length + mine.size) { val ch = mine[row]; if (ch != null) out.append(ch) else out.append(col[k++]) }; out.toString() }
        }
    }

    // ==================== PLAY ====================

    fun left(s: SwipeGridState) = s.words.indices.filter { it !in s.found }
    fun won(s: SwipeGridState) = s.found.size == s.words.size

    /** The columns once the cells of [path] are taken out and the letters above drop. */
    fun take(cols: List<String>, size: Int, path: Collection<Int>): List<String> = cols.mapIndexed { c, col -> col.filterIndexed { row, _ -> (row * size + c) !in path } }

    private fun cellOf(cols: List<String>, size: Int, cell: Int): Char? = cols.getOrNull(cell % size)?.getOrNull(cell / size)

    /** Every way to trace [w] in the columns. */
    fun traces(cols: List<String>, size: Int, w: String, most: Int = 60): List<List<Int>> {
        val out = ArrayList<List<Int>>(); val path = ArrayList<Int>()
        fun go(i: Int) {
            if (out.size >= most) return
            if (i == w.length) { out += path.toList(); return }
            val from = if (path.isEmpty()) (0 until size * size).toList() else wordGridAround(path.last(), size, size)
            for (cell in from) if (cell !in path && cellOf(cols, size, cell) == w[i]) { path += cell; go(i + 1); path.removeAt(path.size - 1) }
        }
        go(0); return out
    }

    /** Whether the [words] can all still be found, in some order, from [cols]. */
    fun solvable(cols: List<String>, size: Int, words: List<String>, memo: HashMap<String, Boolean> = HashMap()): Boolean {
        if (words.isEmpty()) return cols.all { it.isEmpty() }
        val key = cols.joinToString("/") + "|" + words.sorted().joinToString(","); memo[key]?.let { return it }
        var ok = false
        for (w in words.distinct().sortedByDescending { it.length }) {
            for (p in traces(cols, size, w)) { if (solvable(take(cols, size, p.toSet()), size, words - w, memo)) { ok = true; break } }
            if (ok) break
        }
        memo[key] = ok; return ok
    }

    sealed class Try {
        /** [stuck] is true when the words left can no longer all be traced: the player may take it, and Undo goes back. */
        data class Found(val state: SwipeGridState, val index: Int, val word: String, val points: Int, val stuck: Boolean) : Try()
        data class Bonus(val state: SwipeGridState, val word: String) : Try()
        data class Refused(val why: String) : Try()
    }

    fun spell(s: SwipeGridState, path: List<Int>) = path.joinToString("") { (at(s, it) ?: '?').toString() }

    fun send(s: SwipeGridState, path: List<Int>, isWord: (String) -> Boolean = WordBank::isWord): Try {
        if (won(s)) return Try.Refused("All found")
        if (path.size < 3) return Try.Refused("Three letters or more")
        if (path.size != path.toSet().size || path.any { at(s, it) == null } || path.zipWithNext().any { (a, b) -> !wordGridTouching(a, b, s.size) }) return Try.Refused("Letters must touch")
        val w = spell(s, path)
        val index = left(s).firstOrNull { s.words[it] == w }
        if (index == null) {
            return if (isWord(w) && w !in s.bonus && s.words.none { it == w }) Try.Bonus(s.copy(bonus = s.bonus + w, score = s.score + 5 * w.length), w)
            else if (w in s.bonus) Try.Refused("${w.uppercase()} is already a bonus word") else if (s.words.any { it == w }) Try.Refused("Already found") else Try.Refused("${w.uppercase()} is not on the list")
        }
        val cols = take(s.columns, s.size, path.toSet()); val rest = left(s).filter { it != index }.map { s.words[it] }
        val stuck = !solvable(cols, s.size, rest)
        val ids = s.ids.mapIndexed { c, col -> col.filterIndexed { row, _ -> (row * s.size + c) !in path } }
        val pts = 10 * w.length
        return Try.Found(s.copy(columns = cols, ids = ids, found = s.found + index, score = s.score + pts), index, w, pts, stuck)
    }

    data class Hint(val words: String, val index: Int, val path: List<Int>)

    /** A word that can be taken now with the rest still findable, and where it is. */
    fun hint(s: SwipeGridState): Hint? {
        val memo = HashMap<String, Boolean>(); val rest = left(s)
        for (i in rest.sortedByDescending { s.words[it].length }) {
            val w = s.words[i]
            for (p in traces(s.columns, s.size, w)) if (solvable(take(s.columns, s.size, p.toSet()), s.size, rest.filter { it != i }.map { s.words[it] }, memo))
                return Hint("${w.uppercase()} is here. Start at the glowing ${w[0].uppercase()} and follow the trail.", i, p)
        }
        return null
    }

    fun stars(s: SwipeGridState) = when { s.hints == 0 && s.slips <= 2 -> 3; s.hints <= 1 -> 2; else -> 1 }
    fun praise(s: SwipeGridState) = when { s.hints == 0 && s.slips == 0 -> "Flawless!"; s.hints == 0 -> "All found!"; else -> "Board cleared!" }
}
