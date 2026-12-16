package com.topgames.core.games

// Shared by all word games. No Compose in here; the matching screen parts are in ui/games/WordKit.kt.
//
// The words live in composeResources/files/words as plain text (see tools/words/make_words.py):
//   dictionary.txt   every word a player may type, 3 to 9 letters plus the longer ones from the lists below
//   answers5.txt     hand-written five-letter answers, easiest group first
// The screen reads a file once with WordFiles(...) and hands it to WordBank.install; rules read it from WordBank.
// Tests can install the same files straight from disk.

/**
 * A sorted set of lower-case words, kept as one long string per length. Small in memory (one byte a letter)
 * and quick to search, even with two hundred thousand words.
 */
class WordSet private constructor(private val packs: Array<String?>) {
    val size: Int = packs.withIndex().sumOf { (n, p) -> if (p == null || n == 0) 0 else p.length / n }

    operator fun contains(word: String): Boolean {
        val n = word.length; val p = packs.getOrNull(n) ?: return false
        var lo = 0; var hi = p.length / n - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1; var c = 0; var k = 0
            while (k < n && c == 0) { c = p[mid * n + k].compareTo(word[k]); k++ }
            if (c == 0) return true
            if (c < 0) lo = mid + 1 else hi = mid - 1
        }
        return false
    }

    /** All words of [n] letters, alphabetical. */
    fun ofLength(n: Int): List<String> { val p = packs.getOrNull(n) ?: return emptyList(); return List(p.length / n) { p.substring(it * n, it * n + n) } }

    companion object {
        fun of(words: Iterable<String>): WordSet {
            val by = words.map { it.lowercase() }.filter { w -> w.isNotEmpty() && w.all { it in 'a'..'z' } }.distinct().groupBy { it.length }
            val most = by.keys.maxOrNull() ?: 0
            return WordSet(Array(most + 1) { n -> by[n]?.sorted()?.joinToString("") })
        }

        /** Reads dictionary.txt: each line is how many letters it shares with the line before (one digit), then the rest. */
        fun parse(text: String): WordSet {
            val packs = HashMap<Int, StringBuilder>(); var prev = ""
            var i = 0; val end = text.length
            while (i < end) {
                var j = text.indexOf('\n', i); if (j < 0) j = end
                if (j > i + 1) {
                    val keep = text[i] - '0'
                    val word = if (keep in 1..9 && keep <= prev.length) prev.substring(0, keep) + text.substring(i + 1, j) else text.substring(i + 1, j)
                    packs.getOrPut(word.length) { StringBuilder() }.append(word); prev = word
                }
                i = j + 1
            }
            val most = packs.keys.maxOrNull() ?: 0
            return WordSet(Array(most + 1) { packs[it]?.toString() })
        }
    }
}

/** The word files, read once and kept for as long as the app runs. */
object WordBank {
    private val texts = HashMap<String, String>()
    private var dict: WordSet? = null

    fun has(name: String): Boolean = synchronized(texts) { name in texts }
    fun install(name: String, text: String) { synchronized(texts) { texts[name] = text; if (name == "dictionary") dict = null } }
    fun text(name: String): String = synchronized(texts) { texts[name] } ?: error("The word file $name is not read yet")

    /** Every word a player may type. */
    val words: WordSet get() = synchronized(texts) { dict ?: WordSet.parse(texts["dictionary"] ?: "").also { dict = it } }
    fun isWord(w: String): Boolean = w.lowercase() in words

    /** The groups of a list file: a line starting with `#` and a number opens the next group; other `#` lines are notes. */
    fun groups(name: String): List<List<String>> {
        val out = ArrayList<MutableList<String>>()
        for (line in text(name).lineSequence()) {
            val t = line.trim(); if (t.isEmpty()) continue
            if (t.startsWith("#")) { if (t.length > 1 && t[1].isDigit()) out += ArrayList<String>(); continue }
            if (out.isEmpty()) out += ArrayList<String>()
            out.last() += t.split(' ', '\t').filter { it.isNotEmpty() }
        }
        return out
    }

    /** The lines of a file that are not notes. */
    fun lines(name: String): List<String> = text(name).lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
}

/** How many of each letter a..z a word has. */
fun wordLetters(word: String): IntArray { val c = IntArray(26); for (ch in word) if (ch in 'a'..'z') c[ch - 'a']++ else if (ch in 'A'..'Z') c[ch - 'A']++; return c }

/** True when [word] can be spelled with the letters in [have] (each letter used at most as often as it is there). */
fun wordFits(word: String, have: IntArray): Boolean { val c = IntArray(26); for (ch in word) { val k = ch.lowercaseChar() - 'a'; if (k !in 0..25 || ++c[k] > have[k]) return false }; return true }

/** The plain name of a place in a word: "first", "second" ... */
fun wordPlace(i: Int): String = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth").getOrElse(i) { "${i + 1}th" }

// ==================== GRIDS OF LETTERS ====================
// For games where words are traced through neighbouring letters (Word Rescue, Word Swipe). A grid has `cols` columns;
// cell = row * cols + col. Neighbours are the eight cells around, so diagonals count too.

/** Every word of a list and every start of one, for searching a grid of letters quickly. */
class WordPrefixes(words: Iterable<String>) {
    private val whole = HashSet<String>(); private val starts = HashSet<String>()
    init { for (w in words) { whole += w; for (k in 1..w.length) starts += w.substring(0, k) } }
    fun isWord(w: String) = w in whole
    fun canGrow(p: String) = p in starts
}

fun wordGridTouching(a: Int, b: Int, cols: Int): Boolean = a != b && kotlin.math.abs(a % cols - b % cols) <= 1 && kotlin.math.abs(a / cols - b / cols) <= 1

/** The cells around [cell] that lie inside a grid of [cols] by [rows]. */
fun wordGridAround(cell: Int, cols: Int, rows: Int): List<Int> {
    val c = cell % cols; val r = cell / cols; val out = ArrayList<Int>(8)
    for (dr in -1..1) for (dc in -1..1) { if (dr == 0 && dc == 0) continue; val nr = r + dr; val nc = c + dc; if (nr in 0 until rows && nc in 0 until cols) out += nr * cols + nc }
    return out
}

/**
 * Every word of [words] that can be traced through the grid, each with one path. [at] gives a cell's letter, or null
 * for an empty cell or one that is not a letter. Words of [minLength] to [maxLength] letters.
 */
fun wordGridWords(cols: Int, rows: Int, at: (Int) -> Char?, words: WordPrefixes, minLength: Int = 3, maxLength: Int = 9): Map<String, List<Int>> {
    val out = HashMap<String, List<Int>>(); val used = BooleanArray(cols * rows); val path = IntArray(maxLength); val sb = StringBuilder()
    fun go(cell: Int, depth: Int) {
        val ch = at(cell) ?: return; sb.append(ch); used[cell] = true; path[depth] = cell
        val w = sb.toString()
        if (words.canGrow(w)) {
            if (depth + 1 >= minLength && words.isWord(w) && w !in out) out[w] = path.copyOf(depth + 1).toList()
            if (depth + 1 < maxLength) for (n in wordGridAround(cell, cols, rows)) if (!used[n]) go(n, depth + 1)
        }
        used[cell] = false; sb.setLength(sb.length - 1)
    }
    for (c in 0 until cols * rows) go(c, 0)
    return out
}

/** One path that spells [word] in the grid, or null when it is not there. */
fun wordGridTrace(word: String, cols: Int, rows: Int, at: (Int) -> Char?): List<Int>? {
    if (word.isEmpty()) return null
    val used = BooleanArray(cols * rows); val path = ArrayList<Int>()
    fun go(cell: Int, k: Int): Boolean {
        if (at(cell) != word[k]) return false
        used[cell] = true; path += cell
        if (k == word.lastIndex) return true
        for (n in wordGridAround(cell, cols, rows)) if (!used[n] && go(n, k + 1)) return true
        used[cell] = false; path.removeAt(path.lastIndex); return false
    }
    for (c in 0 until cols * rows) if (go(c, 0)) return path
    return null
}

/** Everyday words a casual player knows (common.txt), [from] to [to] letters, read once. */
object WordCommon {
    private var cache: Pair<String, List<String>>? = null
    fun all(): List<String> { val t = WordBank.text("common"); cache?.let { if (it.first === t) return it.second }; return WordBank.lines("common").filter { w -> w.all { it in 'a'..'z' } }.also { cache = t to it } }
    private var prefixCache: Pair<List<String>, WordPrefixes>? = null
    /** Prefixes of every everyday word, for grid searches. */
    fun prefixes(): WordPrefixes { val a = all(); prefixCache?.let { if (it.first === a) return it.second }; return WordPrefixes(a).also { prefixCache = a to it } }
}
