package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Word Links: sixteen words hide four groups of four. Pick four that share something and press Check.
// Four wrong checks and the round is over. The puzzles are hand-written in files/words/links.txt.

@Serializable
data class LinksGroup(val name: String, val words: List<String>, val tier: Int)

@Serializable
data class WordLinksState(
    /** Which puzzle of the file this is. */
    val puzzle: Int,
    val groups: List<LinksGroup>,
    /** The words still on the board, in the order they are shown. */
    val order: List<String>,
    val picked: List<String> = emptyList(),
    /** Groups found, by index into [groups], in the order they were found. */
    val solved: List<Int> = emptyList(),
    val mistakes: Int = 0,
    /** Every wrong four, sorted, so the same four is never charged twice. */
    val tried: List<List<String>> = emptyList(),
    /** Words a hint has marked, with the group they belong to. */
    val marked: List<String> = emptyList(),
    val hints: Int = 0,
    val level: Int = 1,
    val endless: Boolean = false,
    val daily: Boolean = false,
    /** Endless: 0 gentle, 1 mixed, 2 tricky. */
    val grade: Int = 1,
    /** The result has been written down. */
    val settled: Boolean = false,
    val streak: Int = 0, val done: Int = 0, val points: Int = 0
)

/** A hint: one plain sentence, and the words it marks on the board. */
data class LinksHint(val words: String, val mark: List<String>, val group: Int)

object WordLinks {
    const val MISTAKES = 4
    val Grades = listOf("Gentle", "Mixed", "Tricky")

    /** One puzzle as written: four group names, each with four words, easiest first. */
    data class Puzzle(val groups: List<Pair<String, List<String>>>)

    /** Reads links.txt: puzzles split by blank lines, each line `Name: word, word, word, word`. */
    fun parse(text: String): List<Puzzle> = text.split(Regex("\\n\\s*\\n")).mapNotNull { block ->
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        if (lines.size != 4) return@mapNotNull null
        Puzzle(lines.map { l -> val k = l.indexOf(':'); l.substring(0, k).trim() to l.substring(k + 1).split(',').map { it.trim().lowercase() } })
    }

    private var cache: Pair<String, List<Puzzle>>? = null
    /** Every puzzle in the bundled file. */
    val bank: List<Puzzle> get() { val t = WordBank.text("links"); cache?.let { if (it.first === t) return it.second }; return parse(t).also { cache = t to it } }

    /** The puzzle for a level: the file in order, then a gentle mix of all of it, never the same twice in a row. */
    fun puzzleFor(level: Int, size: Int = bank.size): Int {
        val n = level - 1
        if (n < size) return n
        val round = n / size; val order = (0 until size).shuffled(Random(round * 7919 + 13))
        return order[n % size]
    }

    fun fromPuzzle(index: Int, seed: Int, level: Int = 1, endless: Boolean = false, daily: Boolean = false, grade: Int = 1): WordLinksState {
        val p = bank[index]
        val groups = p.groups.mapIndexed { i, (name, words) -> LinksGroup(name, words, i) }
        val order = groups.flatMap { it.words }.shuffled(Random(seed))
        return WordLinksState(index, groups, order, level = level, endless = endless, daily = daily, grade = grade)
    }

    fun new(level: Int, seed: Int = level * 31 + 7): WordLinksState = fromPuzzle(puzzleFor(level), seed, level)

    fun daily(day: Long): WordLinksState { val r = Random(day * 104729 + 3); return fromPuzzle(r.nextInt(bank.size), r.nextInt(), daily = true) }

    /** Endless: gentle puzzles come from the first part of the file, tricky ones from the last. */
    fun endless(grade: Int, seed: Int, avoid: Int = -1): WordLinksState {
        val n = bank.size; val range = when (grade) { 0 -> 0 until (n * 2 / 5); 2 -> (n * 2 / 5) until n; else -> 0 until n }
        val r = Random(seed); var pick = range.random(r); if (pick == avoid && range.count() > 1) pick = if (pick + 1 in range) pick + 1 else range.first
        return fromPuzzle(pick, r.nextInt(), endless = true, grade = grade)
    }

    fun won(s: WordLinksState) = s.solved.size == 4 && s.mistakes < MISTAKES
    fun lost(s: WordLinksState) = s.mistakes >= MISTAKES
    fun over(s: WordLinksState) = won(s) || lost(s)

    fun groupOf(s: WordLinksState, word: String): Int = s.groups.indexOfFirst { word in it.words }

    /** Picks or drops a word. Never more than four. */
    fun pick(s: WordLinksState, word: String): WordLinksState = when {
        over(s) || word !in s.order -> s
        word in s.picked -> s.copy(picked = s.picked - word)
        s.picked.size >= 4 -> s
        else -> s.copy(picked = s.picked + word)
    }
    fun clear(s: WordLinksState) = s.copy(picked = emptyList())
    fun shuffle(s: WordLinksState, seed: Int) = s.copy(order = s.order.shuffled(Random(seed)))

    sealed class Check {
        data class Found(val state: WordLinksState, val group: Int) : Check()
        /** A wrong four. [close] means three of them share a group. */
        data class Wrong(val state: WordLinksState, val close: Boolean) : Check()
        data class Refused(val why: String) : Check()
    }

    fun check(s: WordLinksState): Check {
        if (over(s)) return Check.Refused("")
        if (s.picked.size != 4) return Check.Refused("Pick four words")
        val key = s.picked.sorted()
        if (key in s.tried) return Check.Refused("You tried those four already")
        val counts = s.picked.groupingBy { groupOf(s, it) }.eachCount()
        val g = counts.entries.firstOrNull { it.value == 4 }?.key
        if (g != null) {
            val words = s.groups[g].words
            return Check.Found(s.copy(solved = s.solved + g, order = s.order.filter { it !in words }, picked = emptyList(), marked = s.marked.filter { it !in words }), g)
        }
        val close = counts.values.any { it == 3 }
        return Check.Wrong(s.copy(mistakes = s.mistakes + 1, tried = s.tried + listOf(key)), close)
    }

    /** After a loss the groups left are laid out, easiest first, so the player sees the answers. */
    fun reveal(s: WordLinksState): WordLinksState = left(s).fold(s) { t, g -> showGroup(t, g) }
    /** The groups not found yet, easiest first. */
    fun left(s: WordLinksState): List<Int> = s.groups.indices.filter { it !in s.solved }.sortedBy { s.groups[it].tier }
    /** Lays one group out as found (used to show the answers after a loss). */
    fun showGroup(s: WordLinksState, g: Int): WordLinksState { val words = s.groups[g].words; return s.copy(solved = s.solved + g, order = s.order.filter { it !in words }, picked = emptyList()) }

    /**
     * The next small step: the easiest group not found yet. The first hint names it and marks one word,
     * each later hint on it marks one more, up to three, so the player still makes the last pick.
     */
    fun hint(s: WordLinksState): LinksHint? {
        if (over(s)) return null
        val g = s.groups.indices.filter { it !in s.solved }.minByOrNull { s.groups[it].tier } ?: return null
        val group = s.groups[g]; val have = s.marked.filter { it in group.words }
        if (have.size >= 3) {
            val last = group.words.first { it !in have }
            return LinksHint("The last word for ${group.name.lowercase()} is ${last.uppercase()}.", have + last, g)
        }
        val next = group.words.first { it !in have }
        val words = if (have.isEmpty()) "One group is ${quoteName(group.name)}. ${next.uppercase()} is in it." else "${next.uppercase()} also belongs to ${quoteName(group.name)}."
        return LinksHint(words, have + next, g)
    }
    private fun quoteName(n: String) = "“" + n.trimEnd(':') + "”"

    /** Takes a hint: marks its words and counts it. Picks the marked words so the player can see them. */
    fun take(s: WordLinksState, h: LinksHint): WordLinksState = s.copy(marked = (s.marked + h.mark).distinct(), hints = s.hints + 1, picked = h.mark.filter { it in s.order }.take(4))

    fun stars(s: WordLinksState): Int = when { s.mistakes == 0 && s.hints == 0 -> 3; s.mistakes + s.hints <= 2 -> 2; else -> 1 }
    fun score(s: WordLinksState): Int = (1000 - s.mistakes * 150 - s.hints * 120).coerceAtLeast(150)
    fun praise(s: WordLinksState): String = when { s.mistakes == 0 && s.hints == 0 -> "Perfect links!"; s.mistakes <= 1 -> "Nicely linked!"; s.mistakes == 3 -> "Phew, just in time!"; else -> "All four found!" }
}
