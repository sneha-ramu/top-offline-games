package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Kite Guess: find a hidden word letter by letter. Every letter that is not in the word lets out a length of kite string;
// when the string runs out the kite sails away. Words come from files/words/kite.txt, grouped by topic.
// Two players: one types a secret word (any word in the dictionary), the other guesses it.

@Serializable
data class KiteGuessState(
    /** The hidden word, lower case. */
    val word: String,
    /** Index into [KiteGuess.topics], or -1 for a word with no clue. */
    val topic: Int,
    /** Letters tried, in the order they were tried. */
    val guessed: String = "",
    /** Letters shown without a try: the first letter on early levels, and hints. */
    val given: String = "",
    /** How many letters that are not in the word the string allows. */
    val string: Int = 8,
    val level: Int = 1,
    val endless: Boolean = false,
    val friends: Boolean = false,
    val hints: Int = 0,
    /** Endless: words found in this run, and their points. */
    val solved: Int = 0,
    val points: Int = 0,
    /** The result of this word has been counted. */
    val settled: Boolean = false,
    /** Two players: who sets the word (0 or 1), whether they are still typing it, and what they typed so far. */
    val setter: Int = 0,
    val choosing: Boolean = false,
    val draft: String = "",
    val clue: Int = -1,
    val tally: Tally = Tally(),
    val seed: Int = 1,
)

object KiteGuess {
    class Topic(val name: String, val what: String, val words: List<String>)

    private var cache: Pair<String, List<Topic>>? = null
    /** The topics of kite.txt: "## Name | what the word is", then words. */
    val topics: List<Topic> get() {
        val t = WordBank.text("kite"); cache?.let { if (it.first === t) return it.second }
        val out = ArrayList<Topic>(); var name = ""; var what = ""; val words = ArrayList<String>()
        fun close() { if (name.isNotEmpty() && words.isNotEmpty()) out += Topic(name, what, words.toList()); words.clear() }
        for (line in t.lineSequence()) {
            val l = line.trim(); if (l.isEmpty()) continue
            if (l.startsWith("##")) { close(); val p = l.removePrefix("##").split('|'); name = p[0].trim(); what = p.getOrElse(1) { name }.trim(); continue }
            if (l.startsWith("#")) continue
            words += l.split(' ', '\t').map { it.trim().lowercase() }.filter { w -> w.isNotEmpty() && w.all { it in 'a'..'z' } }
        }
        close(); return out.also { cache = t to it }
    }

    fun topicName(s: KiteGuessState) = topics.getOrNull(s.topic)?.name ?: "Mystery"
    /** "an animal", "a colour", or "a secret word". */
    fun what(s: KiteGuessState) = topics.getOrNull(s.topic)?.what ?: "a secret word"

    fun known(s: KiteGuessState, c: Char) = c in s.guessed || c in s.given
    fun misses(s: KiteGuessState) = s.guessed.count { it !in s.word }
    fun missed(s: KiteGuessState) = s.guessed.filter { it !in s.word }
    fun left(s: KiteGuessState) = (s.string - misses(s)).coerceAtLeast(0)
    fun won(s: KiteGuessState) = s.word.isNotEmpty() && s.word.all { known(s, it) }
    fun lost(s: KiteGuessState) = !won(s) && left(s) <= 0
    fun over(s: KiteGuessState) = !s.choosing && (won(s) || lost(s))
    /** How many different letters are still hidden. */
    fun hidden(s: KiteGuessState) = s.word.toSet().count { !known(s, it) }

    /** Tries letter [c]. A letter already tried, or a finished word, changes nothing. */
    fun guess(s: KiteGuessState, c: Char): KiteGuessState {
        val l = c.lowercaseChar(); if (l !in 'a'..'z' || s.choosing || over(s) || known(s, l)) return s
        return s.copy(guessed = s.guessed + l)
    }

    /** The letter a hint shows: the hidden letter that stands most often in the word, the first one on a tie. Never the last one. */
    fun hintLetter(s: KiteGuessState): Char? {
        if (s.choosing || over(s) || hidden(s) <= 1) return null
        return s.word.filter { !known(s, it) }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<Char, Int>> { it.value }.thenBy { s.word.indexOf(it.key) }).first().key
    }
    fun useHint(s: KiteGuessState): KiteGuessState { val c = hintLetter(s) ?: return s; return s.copy(given = s.given + c, hints = s.hints + 1) }

    // ==================== LEVELS ====================

    /** String: generous at first, a little shorter later; it never drops below six. */
    fun stringFor(level: Int) = when { level <= 4 -> 8; level <= 14 -> 7; else -> 6 }
    fun lengthsFor(level: Int): IntRange = when { level <= 2 -> 3..4; level <= 5 -> 4..5; level <= 10 -> 4..6; level <= 18 -> 5..7; level <= 32 -> 6..8; else -> 6..10 }

    private fun pick(rng: Random, lengths: IntRange, avoid: String = ""): Pair<Int, String> {
        val all = topics.withIndex().flatMap { (i, t) -> t.words.filter { it.length in lengths && it != avoid }.map { i to it } }.distinctBy { it.second }
        return all[rng.nextInt(all.size)]
    }

    /** Level [level]; [seed] picks the word, so a retry after a lost kite gets a new one. */
    fun new(level: Int, seed: Int = levelSeed(level, 71)): KiteGuessState {
        val r = Random(seed); val (topic, word) = pick(r, lengthsFor(level))
        return KiteGuessState(word, topic, given = if (level <= 3) word.take(1) else "", string = stringFor(level), level = level, seed = seed)
    }

    /** The next word of an Endless run: longer words as the run grows. */
    fun endless(solved: Int, points: Int, seed: Int, avoid: String = ""): KiteGuessState {
        val lengths = when { solved < 3 -> 4..5; solved < 7 -> 5..7; solved < 14 -> 6..8; else -> 6..10 }
        val (topic, word) = pick(Random(seed), lengths, avoid)
        return KiteGuessState(word, topic, string = 7, endless = true, solved = solved, points = points, seed = seed)
    }

    // ==================== TWO PLAYERS ====================

    /** A round where [setter] types a word for the other player. */
    fun choose(setter: Int, tally: Tally, clue: Int = -1) = KiteGuessState("", -1, friends = true, setter = setter, choosing = true, clue = clue, tally = tally, string = 7)
    fun type(s: KiteGuessState, c: Char): KiteGuessState { val l = c.lowercaseChar(); return if (!s.choosing || l !in 'a'..'z' || s.draft.length >= Longest) s else s.copy(draft = s.draft + l) }
    fun back(s: KiteGuessState) = if (s.choosing && s.draft.isNotEmpty()) s.copy(draft = s.draft.dropLast(1)) else s
    const val Longest = 10
    /** Why a typed word cannot be used, or null when it can. */
    fun refuse(word: String): String? = when {
        word.length < 3 -> "Use at least three letters"
        word.length > Longest -> "Use at most $Longest letters"
        !WordBank.isWord(word) -> "That word is not in the word list"
        else -> null
    }
    /** The typed word becomes the hidden word. */
    fun hide(s: KiteGuessState): KiteGuessState = if (!s.choosing || refuse(s.draft) != null) s else s.copy(word = s.draft, topic = s.clue, choosing = false, draft = "", guessed = "", given = "", hints = 0, settled = false)
    /** Counts the round once it is over: the guesser scores for a found word, the setter for a kite that flew away. */
    fun settle(s: KiteGuessState): KiteGuessState {
        if (s.settled || !over(s)) return s
        if (!s.friends) return s.copy(settled = true)
        val guesser = 1 - s.setter; val point = if (won(s)) guesser else s.setter
        return s.copy(settled = true, tally = if (point == 0) s.tally.youWon() else s.tally.theyWon())
    }

    // ==================== RESULT ====================

    fun score(s: KiteGuessState) = (s.word.length * 15 + left(s) * 20 - s.hints * 30).coerceAtLeast(20)
    fun stars(s: KiteGuessState) = when { s.hints == 0 && misses(s) <= 1 -> 3; s.hints <= 1 && misses(s) <= s.string / 2 -> 2; else -> 1 }
    fun praise(s: KiteGuessState) = when { misses(s) == 0 && s.hints == 0 -> "Not one slip!"; left(s) <= 1 -> "Just in time!"; else -> "Word found!" }
}
