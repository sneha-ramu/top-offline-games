package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Spelling Hive: seven letters in a honeycomb. Make words of four letters or more that use the centre letter.
// A word that uses all seven letters is a pangram. The answer list is everyday words only (common.txt);
// any other real word still scores, as a bonus.

@Serializable
data class SpellingHiveState(
    val centre: Char,
    /** The six outer letters, in the order shown round the centre. */
    val outer: String,
    val answers: List<String>,
    val found: List<String> = emptyList(),
    val bonus: List<String> = emptyList(),
    val typed: String = "",
    val hints: Int = 0,
    /** Letters a hint has lit: the start of the word it is about. */
    val clue: String = "",
    val level: Int = 1,
    val endless: Boolean = false,
    val daily: Boolean = false,
    /** The result is written down (a level's goal reached, or today's hive played to the goal). */
    val settled: Boolean = false,
    val streak: Int = 0, val done: Int = 0, val points: Int = 0
)

object SpellingHive {
    val Ranks = listOf("Beginner" to 0, "Good start" to 2, "Moving up" to 5, "Good" to 8, "Solid" to 15, "Nice" to 25, "Great" to 40, "Amazing" to 50, "Genius" to 70)

    data class Puzzle(val letters: String, val centre: Char)

    private var wordCache: Pair<String, List<String>>? = null
    /** Everyday words of four to nine letters. */
    val words: List<String> get() { val t = WordBank.text("common"); wordCache?.let { if (it.first === t) return it.second }; return WordBank.lines("common").filter { it.length in 4..9 && it.all { c -> c in 'a'..'z' } }.also { wordCache = t to it } }
    private var cache: Pair<List<String>, List<Puzzle>>? = null
    /** Every fair hive: seven letters from an everyday pangram, no S, and at least fifteen everyday answers. Easiest first. */
    val puzzles: List<Puzzle> get() {
        val common = words; cache?.let { if (it.first === common) return it.second }
        val words = common.filter { 's' !in it }
        val sets = words.filter { it.toSet().size == 7 }.map { it.toSet().sorted().joinToString("") }.distinct()
        val out = ArrayList<Pair<Puzzle, Int>>()
        for (set in sets) { val fit = words.filter { w -> w.all { it in set } }; for (c in set) { val n = fit.count { c in it }; if (n >= 15) out += Puzzle(set, c) to n } }
        // Gentle first: hives with many short everyday words.
        return out.sortedWith(compareByDescending<Pair<Puzzle, Int>> { it.second }.thenBy { it.first.letters + it.first.centre }).map { it.first }.also { cache = common to it }
    }

    fun answersFor(p: Puzzle): List<String> = words.filter { w -> p.centre in w && w.all { it in p.letters } }.sorted()

    fun make(p: Puzzle, seed: Int): SpellingHiveState = SpellingHiveState(p.centre, p.letters.filter { it != p.centre }.toList().shuffled(Random(seed)).joinToString(""), answersFor(p))

    /** Levels walk the list in a fixed, gently mixed order: easier hives come up more often early on. */
    fun puzzleFor(level: Int): Int { val n = puzzles.size; val k = level - 1; val band = minOf(n, 40 + k * 2); return Random(k * 7349 + 17).nextInt(band) }
    fun new(level: Int) = make(puzzles[puzzleFor(level)], level).copy(level = level)
    fun daily(day: Long): SpellingHiveState { val r = Random(day * 2861 + 5); return make(puzzles[r.nextInt(puzzles.size)], r.nextInt()).copy(daily = true) }
    fun endless(seed: Int, avoid: String = ""): SpellingHiveState { val r = Random(seed); var p = puzzles[r.nextInt(puzzles.size)]; if (p.letters + p.centre == avoid) p = puzzles[(puzzles.indexOf(p) + 1) % puzzles.size]; return make(p, r.nextInt()).copy(endless = true) }
    fun key(s: SpellingHiveState) = (s.outer + s.centre).toList().sorted().joinToString("") + s.centre

    fun letters(s: SpellingHiveState) = s.outer + s.centre
    fun isPangram(s: SpellingHiveState, w: String) = letters(s).all { it in w }
    fun pointsOf(s: SpellingHiveState, w: String) = (if (w.length == 4) 1 else w.length) + if (isPangram(s, w)) 7 else 0
    fun most(s: SpellingHiveState) = s.answers.sumOf { pointsOf(s, it) }
    fun score(s: SpellingHiveState) = (s.found + s.bonus).sumOf { pointsOf(s, it) }
    fun rank(s: SpellingHiveState): Int { val pct = score(s) * 100 / most(s).coerceAtLeast(1); return Ranks.indexOfLast { pct >= it.second } }
    fun need(s: SpellingHiveState, rank: Int) = (most(s) * Ranks[rank].second + 99) / 100
    /** The rank a level asks for: Nice early on, then Great, then Amazing. Today's hive and Endless ask for Great. */
    fun goal(s: SpellingHiveState) = when { s.daily || s.endless -> 6; s.level <= 20 -> 5; s.level <= 60 -> 6; else -> 7 }
    fun reached(s: SpellingHiveState) = rank(s) >= goal(s)

    fun type(s: SpellingHiveState, c: Char): SpellingHiveState = if (s.typed.length >= 19) s else s.copy(typed = s.typed + c.lowercaseChar())
    fun back(s: SpellingHiveState) = s.copy(typed = s.typed.dropLast(1))
    fun shuffle(s: SpellingHiveState, seed: Int): SpellingHiveState { var o = s.outer; val r = Random(seed); repeat(5) { o = s.outer.toList().shuffled(r).joinToString(""); if (o != s.outer) return s.copy(outer = o) }; return s }

    sealed class Try {
        data class Found(val state: SpellingHiveState, val word: String, val points: Int, val pangram: Boolean, val bonus: Boolean) : Try()
        data class Refused(val why: String) : Try()
    }
    fun send(s: SpellingHiveState, isWord: (String) -> Boolean = WordBank::isWord): Try {
        val w = s.typed
        return when {
            w.length < 4 -> Try.Refused("Four letters or more")
            w.any { it !in letters(s) } -> Try.Refused("Only the hive's letters")
            s.centre !in w -> Try.Refused("Use the centre letter ${s.centre.uppercaseChar()}")
            w in s.found || w in s.bonus -> Try.Refused("Already found")
            w in s.answers -> Try.Found(s.copy(found = s.found + w, typed = "", clue = if (s.clue.isNotEmpty() && w.startsWith(s.clue)) "" else s.clue), w, pointsOf(s, w), isPangram(s, w), false)
            isWord(w) -> Try.Found(s.copy(bonus = s.bonus + w, typed = ""), w, pointsOf(s, w), isPangram(s, w), true)
            else -> Try.Refused("Not in the word list")
        }
    }

    /** A word not found yet: a pangram first if none is found, else the shortest. Says how it starts and how long it is. */
    fun hint(s: SpellingHiveState): Pair<String, String>? {
        val left = s.answers.filter { it !in s.found }.ifEmpty { return null }
        val pan = left.filter { isPangram(s, it) }
        val w = if (pan.isNotEmpty() && s.found.none { isPangram(s, it) }) pan.first() else left.sortedWith(compareBy({ it.length }, { it })).let { l -> l.firstOrNull { it.take(2) != s.clue } ?: l.first() }
        val start = w.take(2)
        val what = if (isPangram(s, w)) "pangram" else "word"
        return "A ${w.length}-letter $what starts with ${start.uppercase()}, one of ${left.size} everyday word${if (left.size == 1) "" else "s"} still to find." to start
    }
    fun take(s: SpellingHiveState, start: String) = s.copy(clue = start, hints = s.hints + 1, typed = start)

    fun stars(s: SpellingHiveState) = when { s.hints == 0 && rank(s) >= goal(s) + 1 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun praise(s: SpellingHiveState) = "${Ranks[rank(s)].first}!"
}
