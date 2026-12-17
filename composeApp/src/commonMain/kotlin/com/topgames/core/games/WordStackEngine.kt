package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Word Stack: letter blocks drop into a well one at a time. Tap blocks that touch (side by side, above, below or corner to
// corner) to spell a word of three letters or more; the blocks vanish and the ones above fall down. Clear the goal before
// the well is full. Columns are kept bottom first, so falling down is simply taking blocks out of a list.

@Serializable
data class StackBlock(val id: Int, val ch: Char, val gold: Boolean = false)

@Serializable
data class WordStackState(
    /** The well, column by column, each from the bottom up. */
    val cols: List<List<StackBlock>>,
    /** The block that drops next, and the column it drops into. */
    val next: StackBlock,
    val nextCol: Int,
    /** Seconds until [next] drops, and between drops. */
    val wait: Float,
    val pace: Float,
    /** Letters still in the bag; a new shuffled bag follows when it runs out. */
    val bag: String,
    val nextId: Int,
    val seed: Int,
    val goal: Int = 0,
    val words: Int = 0,
    val score: Int = 0,
    val level: Int = 1,
    val endless: Boolean = false,
    val mixes: Int = 2,
    val hints: Int = 3,
    val helped: Int = 0,
    /** The longest word so far, for the result. */
    val longest: String = "",
    val settled: Boolean = false,
)

object WordStack {
    const val COLS = 6
    const val ROWS = 9
    /** A full bag: everyday letters often, hard ones rarely, no Q. */
    private const val Bag = "eeeeeeeeeeeeaaaaaaaaaiiiiiiiioooooooonnnnnnrrrrrrttttttllllsssssuuuudddddgggbbccmmppffhhvwwyykjxz"
    private val Values = mapOf('a' to 1, 'e' to 1, 'i' to 1, 'o' to 1, 'u' to 1, 'l' to 1, 'n' to 1, 's' to 1, 't' to 1, 'r' to 1, 'd' to 2, 'g' to 2, 'b' to 3, 'c' to 3, 'm' to 3, 'p' to 3,
        'f' to 4, 'h' to 4, 'v' to 4, 'w' to 4, 'y' to 4, 'k' to 5, 'j' to 8, 'x' to 8, 'z' to 10)
    fun value(c: Char) = Values[c] ?: 1
    private fun vowel(c: Char) = c in "aeiou"

    fun paceFor(level: Int) = (3.3f - (level - 1) * .065f).coerceAtLeast(1.1f)
    fun goalFor(level: Int) = (4 + (level + 1) / 2).coerceAtMost(16)
    fun rowsFor(level: Int) = (2 + level / 8).coerceAtMost(4)

    private fun draw(s: WordStackState): WordStackState {
        val r = Random(s.seed); var bag = s.bag.ifEmpty { Bag.toList().shuffled(r).joinToString("") }
        // Keep about two vowels in five: when the well runs short of them, the next vowel in the bag comes first.
        val all = s.cols.flatten(); val few = all.size >= 6 && all.count { vowel(it.ch) } * 10 < all.size * 3
        val k = if (few) bag.indexOfFirst { vowel(it) }.coerceAtLeast(0) else 0
        val c = bag[k]; bag = bag.removeRange(k, k + 1)
        val gold = r.nextInt(14) == 0
        val open = (0 until COLS).filter { s.cols[it].size < ROWS }
        val col = if (open.isEmpty()) r.nextInt(COLS) else open.minByOrNull { s.cols[it].size * 3 + r.nextInt(7) }!!.let { low -> if (r.nextInt(3) == 0) open[r.nextInt(open.size)] else low }
        return s.copy(next = StackBlock(s.nextId, c, gold), nextCol = col, bag = bag, nextId = s.nextId + 1, seed = r.nextInt(1, Int.MAX_VALUE))
    }

    private fun start(level: Int, endless: Boolean, seed: Int, rows: Int, pace: Float, goal: Int): WordStackState {
        var s = WordStackState(List(COLS) { emptyList() }, StackBlock(0, 'a'), 0, pace, pace, "", 0, seed, goal = goal, level = level, endless = endless, mixes = if (endless) 3 else 2, hints = 3)
        repeat(rows * COLS) { s = draw(s); s = land(s) }
        s = draw(s)
        return s.copy(wait = pace + 1.2f)
    }
    fun new(level: Int, seed: Int = levelSeed(level, 313)) = start(level, false, seed, rowsFor(level), paceFor(level), goalFor(level))
    fun endless(seed: Int) = start(1, true, seed, 2, 3.0f, 0)

    /** Puts [WordStackState.next] on top of its column (or the lowest open one). */
    private fun land(s: WordStackState): WordStackState {
        val col = if (s.cols[s.nextCol].size < ROWS) s.nextCol else (0 until COLS).filter { s.cols[it].size < ROWS }.minByOrNull { s.cols[it].size } ?: return s
        return s.copy(cols = s.cols.mapIndexed { i, c -> if (i == col) c + s.next else c }, nextCol = col)
    }

    fun full(s: WordStackState) = s.cols.all { it.size >= ROWS }
    fun won(s: WordStackState) = !s.endless && s.words >= s.goal
    fun over(s: WordStackState) = won(s) || full(s)
    fun filled(s: WordStackState) = s.cols.sumOf { it.size } / (COLS * ROWS).toFloat()
    /** The tallest column, 0..1: how close the well is to the top. */
    fun danger(s: WordStackState) = s.cols.maxOf { it.size } / ROWS.toFloat()

    /** Lets [dt] seconds pass. Gives the new state and the block that landed, if one did. */
    fun tick(s: WordStackState, dt: Float): Pair<WordStackState, StackBlock?> {
        if (over(s)) return s to null
        val w = s.wait - dt; if (w > 0f) return s.copy(wait = w) to null
        val landed = s.next; val t = land(s)
        if (t === s) return s.copy(wait = 0f) to null
        val u = draw(t)
        // Endless drops a little faster with every block, so the well fills in the end even for quick spellers.
        val pace = if (s.endless) (s.pace * .996f).coerceAtLeast(.5f) else s.pace
        return u.copy(wait = w + pace, pace = pace) to landed
    }

    /** Column and row of a block, or null when it is gone. */
    fun where(s: WordStackState, id: Int): Pair<Int, Int>? { for ((c, col) in s.cols.withIndex()) { val r = col.indexOfFirst { it.id == id }; if (r >= 0) return c to r }; return null }
    fun block(s: WordStackState, id: Int): StackBlock? = s.cols.firstNotNullOfOrNull { col -> col.firstOrNull { it.id == id } }
    fun touching(s: WordStackState, a: Int, b: Int): Boolean { val p = where(s, a) ?: return false; val q = where(s, b) ?: return false; return a != b && kotlin.math.abs(p.first - q.first) <= 1 && kotlin.math.abs(p.second - q.second) <= 1 }
    /** True when [id] can go on the end of [path]. */
    fun canAdd(s: WordStackState, path: List<Int>, id: Int) = id !in path && where(s, id) != null && (path.isEmpty() || touching(s, path.last(), id))
    fun spell(s: WordStackState, path: List<Int>) = path.mapNotNull { block(s, it)?.ch }.joinToString("")

    fun points(s: WordStackState, path: List<Int>): Int {
        val bs = path.mapNotNull { block(s, it) }; val n = bs.size
        val base = bs.sumOf { value(it.ch) } * 10; val mult = when { n <= 3 -> 1f; n == 4 -> 1.5f; n == 5 -> 2f; n == 6 -> 3f; else -> 4f }
        return (base * mult * (if (bs.any { it.gold }) 2 else 1)).toInt()
    }

    sealed class Try { class Refused(val why: String) : Try(); class Found(val state: WordStackState, val word: String, val points: Int) : Try() }

    fun send(s: WordStackState, path: List<Int>): Try {
        if (over(s)) return Try.Refused("")
        if (path.size < 3) return Try.Refused("Words need three letters or more")
        if (path.zipWithNext().any { (a, b) -> !touching(s, a, b) } || path.toSet().size != path.size) return Try.Refused("The blocks must touch")
        val w = spell(s, path); if (!WordBank.isWord(w)) return Try.Refused("${w.uppercase()} is not in the word list")
        val p = points(s, path); val gone = path.toSet()
        val cols = s.cols.map { c -> c.filter { it.id !in gone } }
        var t = s.copy(cols = cols, words = s.words + 1, score = s.score + p, longest = if (w.length > s.longest.length) w else s.longest)
        if (s.endless) {
            // Endless quickens a little with every word and gives back a mix and a hint now and then.
            t = t.copy(pace = (s.pace * .98f).coerceAtLeast(.5f), mixes = if (t.words % 6 == 0) (t.mixes + 1).coerceAtMost(5) else t.mixes, hints = if (t.words % 4 == 0) (t.hints + 1).coerceAtMost(5) else t.hints)
        }
        // A cleared word gives a short breath before the next block.
        t = t.copy(wait = maxOf(t.wait, .6f))
        return Try.Found(t, w, p)
    }

    /** Stirs every letter in the well into new places; the blocks stay where they are. Tries to leave a word to find. */
    fun mix(s: WordStackState, words: WordPrefixes): WordStackState {
        if (s.mixes <= 0 || over(s)) return s
        var r = Random(s.seed); var best = s
        for (k in 0 until 8) {
            val letters = s.cols.flatten().map { it.ch }.shuffled(r); var i = 0
            val cols = s.cols.map { c -> c.map { it.copy(ch = letters[i++]) } }
            best = s.copy(cols = cols, mixes = s.mixes - 1, seed = r.nextInt(1, Int.MAX_VALUE))
            if (find(best, words).isNotEmpty()) break
            r = Random(best.seed)
        }
        return best
    }

    /** Every everyday word in the well with one path of block ids, best first. */
    fun find(s: WordStackState, words: WordPrefixes): List<Pair<String, List<Int>>> {
        fun cell(c: Int, r: Int) = r * COLS + c
        val at = { cell: Int -> s.cols[cell % COLS].getOrNull(cell / COLS)?.ch }
        val idAt = { cell: Int -> s.cols[cell % COLS][cell / COLS].id }
        return wordGridWords(COLS, ROWS, at, words, 3, 7).map { (w, p) -> w to p.map(idAt) }
            .filter { WordBank.isWord(it.first) }.sortedByDescending { points(s, it.second) * 10 + it.first.length }
    }

    /** A hint: a good word, as a path; uses one hint. */
    fun hint(s: WordStackState, words: WordPrefixes): Pair<WordStackState, List<Int>>? {
        if (s.hints <= 0 || over(s)) return null
        val all = find(s, words); if (all.isEmpty()) return null
        // Not always the very best: a fair, everyday word near the top of the list.
        val pick = all[minOf(all.size - 1, all.size / 4)]
        return s.copy(hints = s.hints - 1, helped = s.helped + 1) to pick.second
    }

    fun stars(s: WordStackState) = when { filled(s) < .45f && s.helped == 0 -> 3; filled(s) < .75f -> 2; else -> 1 }
    fun praise(s: WordStackState) = when { s.longest.length >= 6 -> "What a word!"; filled(s) < .4f -> "Well cleared!"; else -> "Goal reached!" }
}
