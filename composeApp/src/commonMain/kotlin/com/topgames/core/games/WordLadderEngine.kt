package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Word Ladder: climb from one word to another by changing one letter at a time, every step a real word.
// The shortest way, found by a breadth-first search over everyday words, is the par for the puzzle.

@Serializable
data class WordLadderState(
    val start: String,
    val goal: String,
    /** Every word so far, the start first. */
    val rungs: List<String>,
    /** Steps on the shortest way from start to goal. */
    val par: Int,
    val hints: Int = 0,
    val slips: Int = 0,
    val seed: Int = 1,
    val level: Int = 1,
    val endless: Boolean = false,
    val grade: Int = 1,
    val solved: Int = 0,
    val score: Int = 0,
    val settled: Boolean = false,
)

object WordLadder {
    val Grades = listOf("Three letters", "Four letters", "Five letters")

    /** Everyday words of one length and which of them are one letter apart. */
    class Graph(val words: List<String>) {
        val index = words.withIndex().associate { it.value to it.index }
        val next: Array<IntArray>
        init {
            val buckets = HashMap<String, MutableList<Int>>()
            for ((i, w) in words.withIndex()) for (k in w.indices) buckets.getOrPut(w.substring(0, k) + "_" + w.substring(k + 1)) { ArrayList() } += i
            val links = Array(words.size) { HashSet<Int>() }
            for (b in buckets.values) if (b.size > 1) for (a in b) for (c in b) if (a != c) links[a] += c
            next = Array(words.size) { links[it].toIntArray().sortedArray() }
        }
        /** Steps from [from] to every word, -1 where there is no way. */
        fun distances(from: Int): IntArray { val d = IntArray(words.size) { -1 }; d[from] = 0; val q = ArrayDeque<Int>(); q += from; while (q.isNotEmpty()) { val a = q.removeFirst(); for (b in next[a]) if (d[b] < 0) { d[b] = d[a] + 1; q += b } }; return d }
    }

    private val graphs = HashMap<Int, Pair<List<String>, Graph>>()
    /** Everyday words, without most plurals, so the ladder reads naturally. */
    fun graph(n: Int): Graph {
        val all = WordCommon.all(); graphs[n]?.let { if (it.first === all) return it.second }
        val g = Graph(all.filter { it.length == n }.distinct()); graphs[n] = all to g; return g
    }

    fun oneApart(a: String, b: String) = a.length == b.length && a.indices.count { a[it] != b[it] } == 1

    /** Length and shortest steps for a level: three-letter words first, longer ladders later. */
    fun shapeFor(level: Int): Pair<Int, IntRange> = when {
        level <= 8 -> 3 to 3..3
        level <= 20 -> 4 to 3..3
        level <= 45 -> 4 to 4..4
        level <= 80 -> if (level % 2 == 0) 4 to 5..5 else 5 to 4..4
        else -> if (level % 3 == 0) 4 to 5..6 else 5 to 4..5
    }

    fun new(level: Int): WordLadderState { val (n, steps) = shapeFor(level); return make(levelSeed(level, 169), n, steps, level, false, 1) }
    fun endless(grade: Int, seed: Int, solved: Int = 0, score: Int = 0): WordLadderState =
        make(seed, 3 + grade.coerceIn(0, 2), if (grade == 0) 3..4 else 4..5, 1, true, grade).copy(solved = solved, score = score)

    private fun nice(w: String) = !(w.endsWith("s") && !w.endsWith("ss")) && !w.endsWith("ed")

    private fun make(seed: Int, n: Int, steps: IntRange, level: Int, endless: Boolean, grade: Int): WordLadderState {
        val g = graph(n); val r = Random(seed)
        val starts = g.words.indices.filter { nice(g.words[it]) && g.next[it].size >= 2 }
        for (attempt in 0 until 200) {
            val a = starts[r.nextInt(starts.size)]; val d = g.distances(a)
            val goals = g.words.indices.filter { d[it] in steps && nice(g.words[it]) && g.words[it].indices.all { k -> g.words[it][k] != g.words[a][k] || steps.first > n } }
                .ifEmpty { g.words.indices.filter { d[it] in steps && nice(g.words[it]) } }
            if (goals.isEmpty()) continue
            val b = goals[r.nextInt(goals.size)]
            return WordLadderState(g.words[a], g.words[b], listOf(g.words[a]), d[b], seed = seed, level = level, endless = endless, grade = grade)
        }
        error("No ladder for seed $seed")
    }

    fun current(s: WordLadderState) = s.rungs.last()
    fun won(s: WordLadderState) = current(s) == s.goal
    fun steps(s: WordLadderState) = s.rungs.size - 1

    sealed class Try {
        data class Climbed(val state: WordLadderState) : Try()
        data class Refused(val why: String) : Try()
    }

    /** Puts [word] on the ladder: one letter changed from the top rung, and a real word. */
    fun climb(s: WordLadderState, word: String, isWord: (String) -> Boolean = WordBank::isWord): Try {
        val w = word.lowercase(); val top = current(s)
        if (won(s)) return Try.Refused("Already there")
        if (w.length != top.length) return Try.Refused("Keep to ${top.length} letters")
        if (w == top) return Try.Refused("Change one letter")
        if (!oneApart(w, top)) return Try.Refused("Change just one letter")
        if (!isWord(w) && w != s.goal && w !in graph(top.length).index) return Try.Refused("${w.uppercase()} is not in the word list")
        if (w in s.rungs) return Try.Refused("${w.uppercase()} is already on the ladder")
        return Try.Climbed(s.copy(rungs = s.rungs + w))
    }

    fun undo(s: WordLadderState) = if (s.rungs.size > 1 && !won(s)) s.copy(rungs = s.rungs.dropLast(1)) else s

    /** The shortest way on from the top rung, through everyday words, or through any word when needed. */
    fun way(s: WordLadderState): List<String>? {
        val top = current(s); val g = graph(top.length)
        val from = g.index[top]; val to = g.index[s.goal]
        if (from != null && to != null) {
            val d = g.distances(to); if (d[from] >= 0) { val out = mutableListOf(top); var at: Int = from; while (at != to) { at = g.next[at].first { d[it] == d[at] - 1 }; out += g.words[at] }; return out }
        }
        // The top rung is a rarer word: search the whole dictionary of that length.
        val words = (WordBank.words.ofLength(top.length) + top + s.goal).distinct(); val big = Graph(words)
        val a = big.index.getValue(top); val b = big.index.getValue(s.goal); val d = big.distances(b); if (d[a] < 0) return null
        val out = mutableListOf(top); var at: Int = a; while (at != b) { at = big.next[at].first { d[it] == d[at] - 1 }; out += big.words[at] }; return out
    }

    data class Hint(val words: String, val next: String, val place: Int)

    fun hint(s: WordLadderState): Hint? {
        val w = way(s) ?: return null; if (w.size < 2) return null
        val next = w[1]; val top = current(s); val k = top.indices.first { top[it] != next[it] }
        return Hint("Change the ${wordPlace(k)} letter to ${next[k].uppercase()} to make ${next.uppercase()}.", next, k)
    }

    fun stars(s: WordLadderState) = when { steps(s) <= s.par && s.hints == 0 -> 3; steps(s) <= s.par + 2 -> 2; else -> 1 }
    fun praise(s: WordLadderState) = when { steps(s) < s.par -> "Better than par!"; steps(s) == s.par && s.hints == 0 -> "Perfect climb!"; steps(s) == s.par -> "Made par!"; else -> "You made it!" }
    fun points(s: WordLadderState) = (100 + 40 * s.par - 15 * (steps(s) - s.par).coerceAtLeast(0) - 20 * s.hints).coerceAtLeast(30)
}
