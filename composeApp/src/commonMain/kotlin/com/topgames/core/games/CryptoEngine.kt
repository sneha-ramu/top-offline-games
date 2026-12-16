package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Cryptogram: an old saying with every letter swapped for another. Fill in a letter once and it appears everywhere
// that code letter stands. Sayings are hand-written in files/words/sayings.txt (saying|source).
//
// Letters are kept as numbers 0..25. `key[p]` is the code letter shown for plain letter p; `guess[c]` is what the
// player wrote for code letter c (1..26, 0 for nothing), kept as a list so the shared GridLog gives undo and redo.

@Serializable
data class CryptoState(
    val text: String,
    val source: String,
    /** For each plain letter a..z, the code letter shown in its place, as 'A'..'Z'. */
    val key: String,
    /** For each code letter A..Z, the player's letter 1..26, or 0. */
    val guess: List<Int>,
    /** Code letters whose answer was given at the start; they cannot change. */
    val given: String = "",
    val log: GridLog = GridLog(),
    /** The picked place in [text], or -1. */
    val at: Int = -1,
    val hints: Int = 0,
    val slips: Int = 0,
    val id: Int = 0,
    val level: Int = 1,
    val endless: Boolean = false,
    /** Endless: how hard, 0..3. */
    val grade: Int = 1,
    val settled: Boolean = false,
    val done: Int = 0, val points: Int = 0, val streak: Int = 0
)

/** The next step: write [plain] (0..25) for code letter [code]. [at] are the places to fill, [because] the places that show why. */
data class CryptoHint(val words: String, val code: Int, val plain: Int, val at: Set<Int>, val because: Set<Int> = emptySet(), val wrong: Boolean = false)

object Crypto {
    val Grades = listOf("Gentle", "Steady", "Tricky", "Expert")

    class Saying(val text: String, val source: String) { val letters = text.count { it.isLetter() } }

    private var cache: Pair<String, List<Saying>>? = null
    val sayings: List<Saying> get() {
        val t = WordBank.text("sayings"); cache?.let { if (it.first === t) return it.second }
        return WordBank.lines("sayings").mapNotNull { l -> val k = l.indexOf('|'); if (k < 0) null else Saying(l.substring(0, k).trim(), l.substring(k + 1).trim()) }.also { cache = t to it }
    }

    /** Sayings by length: short ones first. Each level band draws from its own group. */
    private val Bands = listOf(0..20, 21..25, 26..30, 31..37, 38..99)
    fun band(b: Int): List<Int> = sayings.indices.filter { sayings[it].letters in Bands[b] }

    fun isLetter(c: Char) = c in 'a'..'z' || c in 'A'..'Z'
    fun plainOf(c: Char) = c.lowercaseChar() - 'a'
    /** The code letter (0..25) shown at place [i], or -1 for a space or a mark. */
    fun codeAt(s: CryptoState, i: Int): Int { val c = s.text[i]; return if (isLetter(c)) s.key[plainOf(c)] - 'A' else -1 }
    fun answerOf(s: CryptoState, code: Int): Int = s.key.indexOf('A' + code)
    fun isGiven(s: CryptoState, code: Int) = ('A' + code) in s.given
    /** Code letters that appear in the saying. */
    fun codes(s: CryptoState): Set<Int> = s.text.indices.map { codeAt(s, it) }.filter { it >= 0 }.toSet()
    fun placesOf(s: CryptoState, code: Int): Set<Int> = s.text.indices.filter { codeAt(s, it) == code }.toSet()

    /** A shuffled alphabet where no letter stands for itself. */
    fun makeKey(r: Random): String {
        while (true) { val k = ('A'..'Z').shuffled(r); if (k.indices.none { k[it] == 'A' + it }) return k.joinToString("") }
    }

    fun make(id: Int, seed: Int, givens: Int): CryptoState {
        val say = sayings[id]; val r = Random(seed); val key = makeKey(r)
        val plain = say.text.filter { isLetter(it) }.map { plainOf(it) }.distinct()
        // Help with the letters that appear most, so the first steps are not guesses.
        val pick = plain.map { p -> p to say.text.count { isLetter(it) && plainOf(it) == p } * 10 + r.nextInt(25) }.sortedByDescending { it.second }.map { it.first }.take(givens.coerceIn(0, plain.size - 2))
        val guess = MutableList(26) { 0 }; for (p in pick) guess[key[p] - 'A'] = p + 1
        val s = CryptoState(say.text, say.source, key, guess, pick.map { key[it] }.joinToString(""), id = id)
        return s.copy(at = next(s, -1))
    }

    /** How many letters a level gives away, as a share of the different letters. Rises gently harder. */
    fun shareFor(level: Int): Float = when { level <= 3 -> .45f; level <= 10 -> .38f; level <= 25 -> .30f; level <= 45 -> .22f; level <= 80 -> .15f; else -> .10f }
    fun bandFor(level: Int): Int = when { level <= 8 -> 0; level <= 22 -> 1; level <= 45 -> 2; level <= 80 -> 3; else -> if (level % 3 == 0) 3 else 4 }

    fun new(level: Int): CryptoState {
        val b = bandFor(level); val pool = band(b).shuffled(Random(b * 977 + 13)); val start = listOf(1, 9, 23, 46, 81)[b]
        val id = pool[((level - start).coerceAtLeast(0)) % pool.size]
        val distinct = sayings[id].text.filter { isLetter(it) }.lowercase().toSet().size
        return make(id, levelSeed(level, 162), maxOf(1, (distinct * shareFor(level) + .5f).toInt())).copy(level = level)
    }

    fun endless(grade: Int, seed: Int, avoid: Int = -1): CryptoState {
        val r = Random(seed); val bands = when (grade) { 0 -> listOf(0, 1); 1 -> listOf(1, 2, 3); 2 -> listOf(3, 4); else -> listOf(2, 3, 4) }
        val pool = bands.flatMap { band(it) }.filter { it != avoid }; val id = pool[r.nextInt(pool.size)]
        val distinct = sayings[id].text.filter { isLetter(it) }.lowercase().toSet().size
        val share = listOf(.38f, .24f, .14f, 0f)[grade.coerceIn(0, 3)]
        return make(id, r.nextInt(), maxOf(1, (distinct * share + .5f).toInt())).copy(endless = true, grade = grade)
    }

    // ==================== MOVES ====================

    /** Writes [plain] (0..25) for [code]. The same letter written elsewhere moves here. Nothing changes for a given letter. */
    fun put(s: CryptoState, code: Int, plain: Int): CryptoState {
        if (code !in 0..25 || isGiven(s, code)) return s
        val changes = HashMap<Int, Int>()
        for (c in 0..25) if (c != code && s.guess[c] == plain + 1 && !isGiven(s, c)) changes[c] = 0
        if (s.guess.withIndex().any { (c, g) -> c != code && g == plain + 1 && isGiven(s, c) }) return s
        changes[code] = plain + 1
        val (cells, log) = s.log.move(s.guess, changes)
        if (cells == s.guess) return s
        val slip = if (answerOf(s, code) != plain) 1 else 0
        val t = s.copy(guess = cells, log = log, slips = s.slips + slip)
        return t.copy(at = if (s.at >= 0) next(t, s.at) else s.at)
    }
    fun clear(s: CryptoState, code: Int): CryptoState {
        if (code !in 0..25 || isGiven(s, code) || s.guess[code] == 0) return s
        val (cells, log) = s.log.move(s.guess, mapOf(code to 0)); return s.copy(guess = cells, log = log)
    }
    fun undo(s: CryptoState) = s.log.undo(s.guess)?.let { (c, l) -> s.copy(guess = c, log = l) } ?: s
    fun redo(s: CryptoState) = s.log.redo(s.guess)?.let { (c, l) -> s.copy(guess = c, log = l) } ?: s

    /** The next open letter after place [from], going round; or [from] when every letter is written. */
    fun next(s: CryptoState, from: Int): Int {
        val n = s.text.length
        for (k in 1..n) { val i = ((from + k) % n + n) % n; val c = codeAt(s, i); if (c >= 0 && s.guess[c] == 0) return i }
        return if (from in s.text.indices && codeAt(s, from) >= 0) from else s.text.indices.firstOrNull { codeAt(s, it) >= 0 && !isGiven(s, codeAt(s, it)) } ?: -1
    }
    /** The letter place next to [from] in reading order, [by] steps on, skipping spaces and marks. */
    fun step(s: CryptoState, from: Int, by: Int): Int {
        var i = from; val n = s.text.length
        repeat(n) { i = ((i + by) % n + n) % n; if (codeAt(s, i) >= 0) return i }
        return from
    }

    fun wrongCodes(s: CryptoState): Set<Int> = codes(s).filter { s.guess[it] != 0 && s.guess[it] != answerOf(s, it) + 1 }.toSet()
    fun full(s: CryptoState) = codes(s).all { s.guess[it] != 0 }
    fun won(s: CryptoState) = codes(s).all { s.guess[it] == answerOf(s, it) + 1 }
    /** How many of the different letters are right, 0..1. */
    fun progress(s: CryptoState): Float { val cs = codes(s); return cs.count { s.guess[it] == answerOf(s, it) + 1 } / cs.size.coerceAtLeast(1).toFloat() }

    // ==================== HINTS ====================

    private fun words(s: CryptoState): List<IntRange> {
        val out = ArrayList<IntRange>(); var i = 0; val t = s.text
        while (i < t.length) { if (!isLetter(t[i])) { i++; continue }; var j = i; while (j + 1 < t.length && (isLetter(t[j + 1]) || (t[j + 1] == '\'' && j + 2 < t.length && isLetter(t[j + 2])))) j++; out += i..j; i = j + 1 }
        return out
    }
    private fun lettersOf(s: CryptoState, w: IntRange) = w.filter { codeAt(s, it) >= 0 }
    private fun right(s: CryptoState, code: Int) = s.guess[code] == answerOf(s, code) + 1
    private fun pattern(s: CryptoState, w: IntRange, missing: Int) = w.joinToString("") { i -> val c = codeAt(s, i); if (c < 0) s.text[i].toString() else if (c == missing) "_" else s.text[i].uppercase() }

    /** One plain sentence about the next letter a person could work out, or how to put a wrong one right. */
    fun hint(s: CryptoState): CryptoHint? {
        if (won(s)) return null
        wrongCodes(s).minByOrNull { c -> s.text.indices.first { codeAt(s, it) == c } }?.let { c ->
            return CryptoHint("The ${('A' + s.guess[c] - 1)} you wrote for ${('A' + c)} is not right. Take it out and think again.", c, -1, placesOf(s, c), wrong = true)
        }
        val ws = words(s); val open = { c: Int -> s.guess[c] == 0 }
        // A word with all its letters but one.
        ws.filter { w -> val cs = lettersOf(s, w).map { codeAt(s, it) }; cs.size >= 3 && cs.toSet().count(open) == 1 && cs.count { right(s, it) } >= 2 }
            .maxByOrNull { w -> lettersOf(s, w).size }?.let { w ->
                val c = lettersOf(s, w).map { codeAt(s, it) }.first(open); val p = answerOf(s, c)
                return CryptoHint("Only one letter is missing from ${pattern(s, w, c)}. It is ${'A' + p}, so every ${'A' + c} is ${'A' + p}.", c, p, placesOf(s, c), w.toSet())
            }
        // A word of one letter.
        ws.firstOrNull { w -> w.first == w.last && open(codeAt(s, w.first)) && s.text[w.first].lowercaseChar() in "ai" }?.let { w ->
            val c = codeAt(s, w.first); val p = answerOf(s, c)
            return CryptoHint("A word of just one letter is nearly always A or I. Here it is ${'A' + p}.", c, p, placesOf(s, c), setOf(w.first))
        }
        // The letter after an apostrophe.
        for (w in ws) { val k = w.firstOrNull { s.text[it] == '\'' } ?: continue; if (k != w.last - 1) continue
            val c = codeAt(s, w.last); if (!open(c)) continue; val p = answerOf(s, c)
            return CryptoHint("One letter after an apostrophe is usually S, T, D or M. Here it is ${'A' + p}.", c, p, placesOf(s, c), w.toSet())
        }
        // THE and AND.
        for (target in listOf("the", "and")) {
            val w = ws.firstOrNull { w -> s.text.substring(w.first, w.last + 1).lowercase() == target && lettersOf(s, w).any { open(codeAt(s, it)) } } ?: continue
            val c = lettersOf(s, w).map { codeAt(s, it) }.first(open); val p = answerOf(s, c)
            val times = ws.count { s.text.substring(it.first, it.last + 1).lowercase() == target }
            val why = if (times > 1) "This three-letter word comes $times times: it is ${target.uppercase()}." else "${target.uppercase()} is one of the commonest three-letter words, and this one is ${target.uppercase()}."
            return CryptoHint("$why So ${'A' + c} is ${'A' + p}.", c, p, placesOf(s, c), w.toSet())
        }
        // The letter seen most often, when it is seen often enough to stand out.
        val often = codes(s).filter(open).maxByOrNull { placesOf(s, it).size * 30 - s.text.indexOfFirst { ch -> isLetter(ch) && s.key[plainOf(ch)] - 'A' == it } }
        if (often != null && placesOf(s, often).size >= 4) {
            val p = answerOf(s, often); val n = placesOf(s, often).size
            return CryptoHint("${'A' + often} is the most used letter still open, $n times. Common letters are E, T, A and O. Here it is ${'A' + p}.", often, p, placesOf(s, often))
        }
        // The word with most of its letters known: read it.
        val w = ws.filter { w -> lettersOf(s, w).any { open(codeAt(s, it)) } }.maxByOrNull { w -> val l = lettersOf(s, w); l.count { right(s, codeAt(s, it)) } * 100 / l.size * 10 + l.size } ?: return null
        val c = lettersOf(s, w).map { codeAt(s, it) }.first(open); val p = answerOf(s, c)
        val known = lettersOf(s, w).count { right(s, codeAt(s, it)) }
        val shown = w.joinToString("") { i -> val k = codeAt(s, i); if (k < 0) s.text[i].toString() else if (right(s, k)) s.text[i].uppercase() else "_" }
        val word = s.text.substring(w.first, w.last + 1).uppercase()
        return if (known > 0) CryptoHint("$shown can only be $word, so ${'A' + c} is ${'A' + p}.", c, p, placesOf(s, c), w.toSet())
            else CryptoHint("Start with a short word: this one is $word, so ${'A' + c} is ${'A' + p}.", c, p, placesOf(s, c), w.toSet())
    }

    fun follow(s: CryptoState, h: CryptoHint): CryptoState =
        if (h.wrong) clear(s, h.code).copy(hints = s.hints + 1)
        else put(s, h.code, h.plain).let { if (it.slips > s.slips) it.copy(slips = s.slips) else it }.copy(hints = s.hints + 1)

    // ==================== RESULT ====================

    fun stars(s: CryptoState) = when { s.hints == 0 && s.slips <= 1 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun score(s: CryptoState) = (s.text.count { isLetter(it) } * 12 - s.hints * 40 - s.slips * 8).coerceAtLeast(60)
    fun praise(s: CryptoState) = when { s.hints == 0 && s.slips == 0 -> "Code cracked!"; s.hints == 0 -> "Well read!"; else -> "Saying solved!" }
}
