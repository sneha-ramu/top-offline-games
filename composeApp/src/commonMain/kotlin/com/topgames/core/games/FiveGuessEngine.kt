package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Five-Letter Guess: find the hidden five-letter word in six tries. Each try colours its letters:
// right place, in the word but somewhere else, or not in the word at all.

@Serializable
data class FiveGuessState(
    val answer: String,
    val guesses: List<String> = emptyList(),
    val typed: String = "",
    val level: Int = 1,
    val endless: Boolean = false,
    val daily: Boolean = false,
    /** Found letters must be used in every later try. */
    val hard: Boolean = false,
    /** Which words Endless draws from: 0 easy, 1 everyday, 2 all. */
    val grade: Int = 0,
    /** Places a hint has shown, with their letters. */
    val shown: Map<Int, Char> = emptyMap(),
    val hints: Int = 0,
    /** The result has been written down; a finished daily word stays on show. */
    val settled: Boolean = false,
    /** Endless tally: words found in a row, words played and points. */
    val streak: Int = 0, val done: Int = 0, val points: Int = 0
)

/** What a hint says: [words] is one plain sentence about the letter [letter] at [place]. [wrong] means a typed letter should go. */
data class FiveHint(val words: String, val place: Int, val letter: Char, val wrong: Boolean = false)

object FiveGuess {
    const val TRIES = 6
    const val LONG = 5
    const val RIGHT = 2
    const val ELSEWHERE = 1
    const val ABSENT = 0
    val Grades = listOf("Easy words", "Everyday words", "All words")

    /** The hand-written answers, easiest group first. */
    val tiers: List<List<String>> get() = WordBank.groups("answers5")

    /** The colours of one try: [RIGHT], [ELSEWHERE] or [ABSENT] for each letter. A letter is only marked as often as the answer has it. */
    fun marks(guess: String, answer: String): IntArray {
        val out = IntArray(LONG); val left = IntArray(26)
        for (i in 0 until LONG) if (guess[i] == answer[i]) out[i] = RIGHT else left[answer[i] - 'a']++
        for (i in 0 until LONG) if (out[i] != RIGHT && left[guess[i] - 'a'] > 0) { out[i] = ELSEWHERE; left[guess[i] - 'a']-- }
        return out
    }

    private fun pool(tiers: List<List<String>>, upTo: Int): List<String> = tiers.take(upTo + 1).flatten()

    /** The same level always hides the same word. [attempt] gives a new word after a lost try at the same level. */
    fun answerFor(level: Int, attempt: Int = 0, tiers: List<List<String>> = this.tiers): String {
        val t = when { level <= 25 -> 0; level <= 90 -> if (level % 3 == 0) 0 else 1; else -> listOf(1, 0, 1, 2, 1, 1, 2, 0, 1, 2)[level % 10] }
        val list = tiers[t.coerceAtMost(tiers.size - 1)]
        val order = list.shuffled(Random(4111 + t * 17))
        return order[(level * 7 + attempt * 389 + t) % order.size]
    }

    fun new(level: Int, attempt: Int = 0, hard: Boolean = false): FiveGuessState = FiveGuessState(answerFor(level, attempt), level = level, hard = hard)
    fun daily(day: Long, hard: Boolean = false): FiveGuessState { val all = pool(tiers, 1).shuffled(Random(9203)); return FiveGuessState(all[(day % all.size).toInt().let { if (it < 0) it + all.size else it }], daily = true, hard = hard) }
    fun endless(grade: Int, seed: Int, hard: Boolean = false, avoid: String = ""): FiveGuessState {
        val all = pool(tiers, grade.coerceIn(0, 2)); val r = Random(seed); var w = all[r.nextInt(all.size)]; if (w == avoid) w = all[r.nextInt(all.size)]
        return FiveGuessState(w, endless = true, grade = grade, hard = hard)
    }

    fun won(s: FiveGuessState) = s.guesses.lastOrNull() == s.answer
    fun lost(s: FiveGuessState) = !won(s) && s.guesses.size >= TRIES
    fun over(s: FiveGuessState) = won(s) || lost(s)

    fun type(s: FiveGuessState, ch: Char): FiveGuessState {
        val c = ch.lowercaseChar(); if (over(s) || s.typed.length >= LONG || c !in 'a'..'z') return s
        return s.copy(typed = s.typed + c)
    }
    fun back(s: FiveGuessState): FiveGuessState = if (over(s) || s.typed.isEmpty()) s else s.copy(typed = s.typed.dropLast(1))

    sealed class Try {
        class Taken(val state: FiveGuessState) : Try()
        class Refused(val why: String) : Try()
    }

    /** Sends the typed word. It must be five letters, a real word and, in hard mode, use what has been found. */
    fun send(s: FiveGuessState, isWord: (String) -> Boolean = WordBank::isWord): Try {
        if (over(s)) return Try.Refused("")
        val w = s.typed
        if (w.length < LONG) return Try.Refused(if (w.isEmpty()) "Type a five-letter word" else "Five letters, please")
        if (w != s.answer && !isWord(w)) return Try.Refused("Not in the word list")
        if (s.hard) hardRule(s, w)?.let { return Try.Refused(it) }
        return Try.Taken(s.copy(guesses = s.guesses + w, typed = ""))
    }

    /** Why [w] breaks hard mode, or null. */
    fun hardRule(s: FiveGuessState, w: String): String? {
        for (g in s.guesses) {
            val m = marks(g, s.answer)
            for (i in 0 until LONG) if (m[i] == RIGHT && w[i] != g[i]) return "Keep the ${g[i].uppercaseChar()} in the ${wordPlace(i)} place"
            val need = IntArray(26); for (i in 0 until LONG) if (m[i] != ABSENT) need[g[i] - 'a']++
            val have = wordLetters(w); for (k in 0 until 26) if (have[k] < need[k]) return "Use the ${'A' + k} you found"
        }
        return null
    }

    /** The best thing known about each letter so far: [RIGHT] beats [ELSEWHERE] beats [ABSENT]. Unknown letters are missing. */
    fun keys(s: FiveGuessState): Map<Char, Int> {
        val out = HashMap<Char, Int>()
        for (g in s.guesses) { val m = marks(g, s.answer); for (i in 0 until LONG) out[g[i]] = maxOf(out[g[i]] ?: -1, m[i]) }
        return out
    }

    /** What is known: letters fixed in a place, letters that must be in the word, places a letter can't be, letters not there. */
    class Known(val fixed: Array<Char?>, val least: IntArray, val most: IntArray, val not: Array<MutableSet<Char>>)
    fun known(s: FiveGuessState): Known {
        val fixed = arrayOfNulls<Char>(LONG); val least = IntArray(26); val most = IntArray(26) { LONG }; val not = Array(LONG) { mutableSetOf<Char>() }
        for (g in s.guesses) {
            val m = marks(g, s.answer); val here = IntArray(26); val off = BooleanArray(26)
            for (i in 0 until LONG) { val k = g[i] - 'a'; if (m[i] == RIGHT) fixed[i] = g[i] else not[i] += g[i]; if (m[i] != ABSENT) here[k]++ else off[k] = true }
            for (k in 0 until 26) { least[k] = maxOf(least[k], here[k]); if (off[k]) most[k] = here[k] }
        }
        return Known(fixed, least, most, not)
    }

    /** True when [w] could still be the answer after all the tries so far. */
    fun fits(k: Known, w: String): Boolean {
        val c = wordLetters(w)
        for (i in 0 until LONG) { val f = k.fixed[i]; if (f != null && w[i] != f) return false; if (w[i] in k.not[i]) return false }
        for (x in 0 until 26) if (c[x] < k.least[x] || c[x] > k.most[x]) return false
        return true
    }

    /** How many of the answers could still be the hidden word. */
    fun stillPossible(s: FiveGuessState): Int { val k = known(s); return tiers.sumOf { t -> t.count { fits(k, it) } } }

    /**
     * The next step in one sentence. A typed letter that can't be right comes first, then a found letter that has only one
     * place left, and otherwise one more letter of the answer is shown.
     */
    fun hint(s: FiveGuessState): FiveHint? {
        if (over(s)) return null
        val k = known(s)
        for ((i, c) in s.typed.withIndex()) {
            val x = c - 'a'
            if (k.most[x] == 0) return FiveHint("There is no ${c.uppercaseChar()} in the word, so try another letter there.", i, c, true)
            val f = k.fixed[i]; if (f != null && f != c) return FiveHint("The ${wordPlace(i)} letter is already known: it is ${f.uppercaseChar()}.", i, f, true)
            if (c in k.not[i]) return FiveHint("${c.uppercaseChar()} is in the word, but not in the ${wordPlace(i)} place.", i, c, true)
        }
        for (x in 0 until 26) {
            val c = 'a' + x; if (k.least[x] == 0) continue
            val placed = (0 until LONG).count { k.fixed[it] == c }; if (placed >= k.least[x]) continue
            val room = (0 until LONG).filter { k.fixed[it] == null && c !in k.not[it] }
            if (room.size == 1 && s.shown[room[0]] == null) return FiveHint("${c.uppercaseChar()} is in the word, and the ${wordPlace(room[0])} place is the only one left for it.", room[0], c)
        }
        val open = (0 until LONG).filter { k.fixed[it] == null && s.shown[it] == null }
        val i = open.firstOrNull() ?: (0 until LONG).firstOrNull { s.typed.getOrNull(it) != s.answer[it] } ?: return null
        val c = s.answer[i]
        val words = if (s.guesses.isEmpty() && s.shown.isEmpty()) "The word starts with ${c.uppercaseChar()}." else if (k.least[c - 'a'] > 0 && (0 until LONG).none { k.fixed[it] == c }) "The ${c.uppercaseChar()} you found goes in the ${wordPlace(i)} place." else if (k.least[c - 'a'] > 0) "The word has a second ${c.uppercaseChar()}, in the ${wordPlace(i)} place." else "The ${wordPlace(i)} letter is ${c.uppercaseChar()}."
        return FiveHint(if (i == 0 && s.guesses.isEmpty()) words else words, i, c)
    }

    /** Takes the hint: remembers the shown letter, and puts the letter into the typed word where it belongs. */
    fun follow(s: FiveGuessState, h: FiveHint): FiveGuessState {
        if (h.wrong) return s.copy(typed = s.typed.take(h.place))
        val typed = if (h.place <= s.typed.length) s.typed.take(h.place) + h.letter + s.typed.drop(h.place + 1) else s.typed
        return s.copy(shown = s.shown + (h.place to h.letter), typed = typed.take(LONG))
    }
    fun asked(s: FiveGuessState): FiveGuessState = s.copy(hints = s.hints + 1)

    fun score(s: FiveGuessState): Int = if (!won(s)) 0 else ((TRIES + 1 - s.guesses.size) * 100 - s.hints * 40).coerceAtLeast(60)
    fun stars(s: FiveGuessState): Int = when { s.guesses.size <= 3 && s.hints == 0 -> 3; s.guesses.size <= 5 -> 2; else -> 1 }
    fun praise(tries: Int): String = listOf("Genius!", "Magnificent!", "Splendid!", "Great!", "Nicely done!", "Phew!").getOrElse(tries - 1) { "Found it!" }
}
