package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Anagram Tiles: a rack of letter tiles hides one long word and many short ones. Tap tiles to build words.
// No clock: each level asks for a number of words, and finding the word that uses every tile is the big prize.

@Serializable
data class AnagramTilesState(
    /** The tiles as they sit on the rack, in shuffled order. */
    val rack: String,
    /** The word that uses every tile. */
    val base: String,
    val found: List<String> = emptyList(),
    val goal: Int = 6,
    val score: Int = 0,
    val hints: Int = 0,
    val slips: Int = 0,
    val seed: Int = 1,
    val level: Int = 1,
    val endless: Boolean = false,
    val grade: Int = 1,
    /** Racks finished in Endless. */
    val racks: Int = 0,
    val settled: Boolean = false,
)

object AnagramTiles {
    val Grades = listOf("Six tiles", "Seven tiles", "Eight tiles")
    /** Points on each tile, as in the classic tile games. */
    private val Values = intArrayOf(1, 3, 3, 2, 1, 4, 2, 4, 1, 8, 5, 1, 3, 1, 1, 3, 10, 1, 1, 1, 1, 4, 4, 8, 4, 10)
    fun value(ch: Char) = Values.getOrElse(ch.lowercaseChar() - 'a') { 0 }

    fun tilesFor(level: Int) = when { level <= 15 -> 6; level <= 60 -> 7; else -> if (level % 3 == 0) 8 else 7 }
    /** Words to find: gentle at first, never more than about half of the common words on the rack. */
    fun goalFor(level: Int, answers: Int) = minOf(ramp(4, 14, (level - 1) / 80f), maxOf(3, answers * 55 / 100))

    /** The common words that can be made from the rack, three letters or more, longest first. */
    fun answers(rack: String): List<String> { val have = wordLetters(rack); return WordCommon.all().filter { it.length in 3..rack.length && wordFits(it, have) }.sortedWith(compareBy({ -it.length }, { it })) }

    private val bases = HashMap<Int, Pair<List<String>, List<String>>>()
    /** Long common words with plenty of shorter words inside. */
    private fun basesOf(n: Int): List<String> {
        val all = WordCommon.all(); bases[n]?.let { if (it.first === all) return it.second }
        val list = all.filter { it.length == n && it.toSet().size >= n - 2 }.filter { answers(it).size >= (if (n == 6) 8 else 12) }
        bases[n] = all to list; return list
    }

    fun new(level: Int): AnagramTilesState = make(levelSeed(level, 166), tilesFor(level), level, false, 1, emptyList())
    fun endless(grade: Int, seed: Int, racks: Int = 0, score: Int = 0, avoid: List<String> = emptyList()) = make(seed, 6 + grade.coerceIn(0, 2), 1, true, grade, avoid).copy(racks = racks, score = score)

    private fun make(seed: Int, n: Int, level: Int, endless: Boolean, grade: Int, avoid: List<String>): AnagramTilesState {
        val r = Random(seed); val list = basesOf(n).ifEmpty { basesOf(7) }
        var base = list[r.nextInt(list.size)]; var k = 0
        while (base in avoid && k++ < 20) base = list[r.nextInt(list.size)]
        val rack = shuffle(base, r); val goal = if (endless) minOf(4 + grade * 2, answers(base).size * 55 / 100).coerceAtLeast(3) else goalFor(level, answers(base).size)
        return AnagramTilesState(rack, base, goal = goal, seed = seed, level = level, endless = endless, grade = grade)
    }

    /** Mixes the tiles so the long word is never sitting there in order. */
    fun shuffle(letters: String, r: Random): String {
        var out = letters
        repeat(20) { out = letters.toList().shuffled(r).joinToString(""); if (out != letters && !WordBank.isWord(out)) return out }
        return out
    }

    fun points(w: String, base: String): Int = (w.sumOf { value(it) } * (2 + (w.length - 3)) / 2) + if (w.length == base.length) 50 else 0

    sealed class Try {
        data class Found(val state: AnagramTilesState, val word: String, val points: Int, val all: Boolean) : Try()
        data class Refused(val why: String) : Try()
    }

    /** A word made from the tiles at [picked] (places on the rack). Any dictionary word counts, the common ones and the rarer ones. */
    fun send(s: AnagramTilesState, picked: List<Int>, isWord: (String) -> Boolean = WordBank::isWord): Try {
        if (picked.size != picked.toSet().size || picked.any { it !in s.rack.indices }) return Try.Refused("Tap tiles to make a word")
        val w = picked.joinToString("") { s.rack[it].toString() }
        if (w.length < 3) return Try.Refused("Three letters or more")
        if (w in s.found) return Try.Refused("${w.uppercase()} is already found")
        if (!isWord(w) && w !in answers(s.rack)) return Try.Refused("${w.uppercase()} is not in the word list")
        val pts = points(w, s.base)
        return Try.Found(s.copy(found = s.found + w, score = s.score + pts), w, pts, w.length == s.rack.length)
    }

    fun won(s: AnagramTilesState) = s.found.size >= s.goal
    fun longest(s: AnagramTilesState) = s.found.maxByOrNull { it.length }
    fun gotAll(s: AnagramTilesState) = s.found.any { it.length == s.rack.length }

    data class Hint(val words: String, val word: String, val show: Int)

    /** A word still to find. The first hint on a word shows its first letter; the next shows two. */
    fun hint(s: AnagramTilesState, last: Hint? = null): Hint? {
        val left = answers(s.rack).filter { it !in s.found }
        val w = (if (last != null && last.word in left) last.word else left.filter { it.length <= 5 }.minByOrNull { it.length * 10 + (it.hashCode() and 7) } ?: left.lastOrNull()) ?: return null
        val show = if (last?.word == w) minOf(last.show + 1, w.length - 1) else 1
        val shown = w.take(show).uppercase()
        return Hint("Try a word of ${w.length} letters that starts with $shown.", w, show)
    }

    /** Places on the rack that spell the start of [word], for lighting up tiles. */
    fun placesFor(rack: String, word: String): List<Int> { val used = HashSet<Int>(); return word.map { ch -> rack.indices.first { it !in used && rack[it] == ch }.also { used += it } } }

    fun stars(s: AnagramTilesState) = when { gotAll(s) && s.hints == 0 -> 3; gotAll(s) || s.hints == 0 -> 2; else -> 1 }
    fun praise(s: AnagramTilesState) = when { gotAll(s) && s.hints == 0 -> "Rack master!"; gotAll(s) -> "Long word found!"; else -> "Goal reached!" }
}
