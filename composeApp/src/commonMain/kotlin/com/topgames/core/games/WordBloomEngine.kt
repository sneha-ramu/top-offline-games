package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/*
 * Word Bloom: letters sit on the petals of a flower and on its heart. A word is traced from petal to petal: a petal touches
 * the petals beside it, and the heart touches every petal. Each letter is used once in a word. The garden words (everyday
 * words) make the flower bloom and grow in the garden bed; any other real word is a bonus and earns a seed.
 */

@Serializable
data class WordBloomState(
    val level: Int, val seed: Int, val endless: Boolean = false, val daily: Boolean = false,
    /** Letters round the ring, clockwise from the top, and the heart's letter. */
    val ring: String, val heart: Char,
    val targets: List<String>, val found: List<String> = emptyList(), val bonus: List<String> = emptyList(),
    /** Letters shown by hints, for each target. */
    val shown: List<Int> = emptyList(), val hints: Int = 0,
    /** Flowers grown so far (endless: in a row), for the garden. */
    val grown: Int = 0, val seeds: Int = 0
) {
    val done get() = targets.all { it in found }
    val size get() = ring.length
    fun letter(i: Int) = if (i == ring.length) heart else ring[i]
}

enum class BloomResult { GARDEN, BONUS, AGAIN, NOT_A_WORD, SHORT }

object WordBloom {
    fun petals(level: Int, endless: Boolean, grown: Int) = if (endless) (if (grown < 4) 6 else if (grown < 12) 7 else 8) else if (level <= 5) 6 else if (level <= 15) 7 else 8
    fun targetCount(level: Int, endless: Boolean, grown: Int, petals: Int) = (if (endless) 4 + grown / 3 else 3 + level / 3).coerceIn(3, 4 + petals)

    /** Petal [a] and petal [b] touch; index [n] is the heart. */
    fun touching(a: Int, b: Int, n: Int) = a != b && (a == n || b == n || (a - b + n) % n == 1 || (b - a + n) % n == 1)

    /** All the ways to trace words: each word once, with one path for it. */
    fun traceable(ring: String, heart: Char, words: WordPrefixes, min: Int = 3): Map<String, List<Int>> {
        val n = ring.length; val out = HashMap<String, List<Int>>(); val used = BooleanArray(n + 1); val path = ArrayList<Int>(); val sb = StringBuilder()
        fun letter(i: Int) = if (i == n) heart else ring[i]
        fun go(i: Int) {
            used[i] = true; path += i; sb.append(letter(i)); val w = sb.toString()
            if (w.length >= min && words.isWord(w) && w !in out) out[w] = path.toList()
            if (words.canGrow(w)) for (j in 0..n) if (!used[j] && touching(i, j, n)) go(j)
            used[i] = false; path.removeAt(path.size - 1); sb.setLength(sb.length - 1)
        }
        for (i in 0..n) go(i)
        return out
    }

    /** A path for [word] on this flower, or null. */
    fun trace(word: String, ring: String, heart: Char): List<Int>? {
        val n = ring.length; val used = BooleanArray(n + 1); val path = ArrayList<Int>()
        fun letter(i: Int) = if (i == n) heart else ring[i]
        fun go(i: Int, k: Int): Boolean {
            if (letter(i) != word[k]) return false; used[i] = true; path += i
            if (k == word.length - 1) return true
            for (j in 0..n) if (!used[j] && touching(i, j, n) && go(j, k + 1)) return true
            used[i] = false; path.removeAt(path.size - 1); return false
        }
        for (i in 0..n) if (go(i, 0)) return path
        return null
    }

    /**
     * A new flower. A long everyday word is laid round it (part on the ring, one letter on the heart, the rest on round),
     * so there is always one long word to find; the other garden words are the everyday words that can be traced.
     */
    fun make(level: Int, seed: Int, endless: Boolean, common: List<String>, garden: WordPrefixes, grown: Int = 0, seeds: Int = 0, daily: Boolean = false): WordBloomState {
        val n = petals(level, endless, grown); val want = targetCount(level, endless, grown, n); val rng = Random(seed * 7919 + level * 31 + grown)
        val longs = common.filter { it.length == n + 1 && it.all { c -> c in 'a'..'z' } }
        var best: WordBloomState? = null; var bestCount = -1
        for (attempt in 0 until 80) {
            val word = longs[rng.nextInt(longs.size)]; val k = 1 + rng.nextInt(n - 1); val start = rng.nextInt(n); val ring = CharArray(n)
            // word[0 until k] round from start, word[k] on the heart, then the rest round on.
            for (i in 0 until k) ring[(start + i) % n] = word[i]
            for (i in k + 1..n) ring[(start + i - 1) % n] = word[i]
            val r = String(ring); val heart = word[k]
            val all = traceable(r, heart, garden).keys.filter { it.length <= n + 1 }
            if (all.size < want) { if (all.size > bestCount) { bestCount = all.size; best = build(level, seed, endless, r, heart, word, all, want, rng, grown, seeds, daily) }; continue }
            return build(level, seed, endless, r, heart, word, all, want, rng, grown, seeds, daily)
        }
        return best!!
    }

    private fun build(level: Int, seed: Int, endless: Boolean, ring: String, heart: Char, long: String, all: List<String>, want: Int, rng: Random, grown: Int, seeds: Int, daily: Boolean): WordBloomState {
        // The long word, then a spread of lengths, longer ones first, a little shuffled.
        val rest = all.filter { it != long }.shuffled(rng).sortedByDescending { it.length + rng.nextFloat() * 1.5f }
        val pick = (listOf(long) + rest).distinct().take(want).sortedWith(compareBy({ it.length }, { it }))
        return WordBloomState(level, seed, endless, daily, ring, heart, pick, shown = List(pick.size) { 0 }, grown = grown, seeds = seeds)
    }

    /** A traced word: a garden word, a bonus word, one found before, or not a word. */
    fun submit(s: WordBloomState, word: String, isWord: (String) -> Boolean): Pair<WordBloomState, BloomResult> {
        val w = word.lowercase()
        if (w.length < 3) return s to BloomResult.SHORT
        if (w in s.found || w in s.bonus) return s to BloomResult.AGAIN
        if (w in s.targets) return s.copy(found = s.found + w) to BloomResult.GARDEN
        if (isWord(w)) return s.copy(bonus = s.bonus + w, seeds = s.seeds + 1) to BloomResult.BONUS
        return s to BloomResult.NOT_A_WORD
    }

    /** Shows one more letter of a garden word not found yet (the shortest first). A word shown in full counts as found. */
    fun hint(s: WordBloomState): Pair<WordBloomState, Int> {
        val i = s.targets.indices.filter { s.targets[it] !in s.found }.minByOrNull { s.targets[it].length * 10 + s.shown.getOrElse(it) { 0 } } ?: return s to -1
        val shown = s.shown.toMutableList().also { while (it.size < s.targets.size) it += 0 }; shown[i] = (shown[i] + 1).coerceAtMost(s.targets[i].length)
        val full = shown[i] >= s.targets[i].length
        return s.copy(shown = shown, hints = s.hints + 1, found = if (full) s.found + s.targets[i] else s.found) to i
    }

    /** Turns the flower round and maybe over: every word can still be traced, the letters just look new. */
    fun spin(s: WordBloomState, rng: Random): WordBloomState {
        val n = s.size; val k = 1 + rng.nextInt(n - 1); var r = String(CharArray(n) { s.ring[(it + k) % n] })
        if (rng.nextBoolean()) r = r.reversed()
        return s.copy(ring = r)
    }

    fun stars(s: WordBloomState) = if (s.hints == 0) 3 else if (s.hints <= 2) 2 else 1
    fun score(s: WordBloomState) = s.found.sumOf { it.length * 10 } + s.bonus.size * 15 + (3 - s.hints).coerceAtLeast(0) * 40
}
