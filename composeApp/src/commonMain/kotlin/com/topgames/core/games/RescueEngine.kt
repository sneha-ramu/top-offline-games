package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Word Rescue: letter blocks stand in a well, with little friends stuck among them. Trace a word through touching
// letters to clear its blocks; everything above falls down. A friend that reaches the floor is rescued.
// After each word a few new blocks fall in, and the next ones are shown above the well, so nothing is a surprise.
// Long words clear more than falls in. The well only fills up if words keep being too short.
// Cells for the grid search: cell = row * COLS + col, row 0 at the floor.

@Serializable
data class RescueDrop(val col: Int, val letter: Char)

@Serializable
data class RescueState(
    /** Each column from the floor up: a letter a..z, or '*' for a friend. */
    val columns: List<String>,
    /** A lasting number for every block, the same shape as [columns], so the screen can follow each one. */
    val ids: List<List<Int>>,
    val nextId: Int,
    /** What falls in after the next word. */
    val coming: List<RescueDrop>,
    val seed: Int,
    val turn: Int = 0,
    /** Friends to rescue to win a level; 0 in Endless. */
    val goal: Int = 0,
    val rescued: Int = 0,
    val score: Int = 0,
    val words: Int = 0,
    val cleared: Int = 0,
    val longest: String = "",
    val mixes: Int = 3,
    val hints: Int = 0,
    val level: Int = 1,
    val endless: Boolean = false,
    val grade: Int = 1,
    /** The well is full: the round is over. */
    val over: Boolean = false,
    val settled: Boolean = false,
    /** The letters were mixed by themselves because no word was left. */
    val mixedAlone: Boolean = false
)

object Rescue {
    const val COLS = 7
    const val ROWS = 10
    const val FRIEND = '*'
    val Grades = listOf("Calm", "Steady", "Brisk", "Wild")

    /** English letter weights, a little kinder than real text: no Q, and few J, X and Z. */
    private const val CONSONANTS = "ttttttnnnnnnsssssrrrrrhhhhllllldddcccmmmpppggbbffwwyykvjxz"
    private const val VOWELS = "eeeeeeeaaaaaooooiiiiuu"

    fun at(s: RescueState, cell: Int): Char? { val c = cell % COLS; val r = cell / COLS; val ch = s.columns.getOrNull(c)?.getOrNull(r) ?: return null; return if (ch == FRIEND) null else ch }
    fun isFriend(s: RescueState, cell: Int) = s.columns.getOrNull(cell % COLS)?.getOrNull(cell / COLS) == FRIEND
    fun idAt(s: RescueState, cell: Int): Int? = s.ids.getOrNull(cell % COLS)?.getOrNull(cell / COLS)
    fun highest(s: RescueState) = s.columns.maxOf { it.length }
    fun friends(s: RescueState) = s.columns.sumOf { c -> c.count { it == FRIEND } }

    /** How many blocks fall in after a word: two at first, then three, then four now and then. */
    fun dropsFor(s: RescueState): Int = if (s.endless) when (s.grade) { 0 -> 3; 1 -> if (s.turn % 3 == 2) 4 else 3; 2 -> 4; else -> if (s.turn % 2 == 1) 5 else 4 }
        else when { s.level <= 4 -> 2; s.level <= 14 -> 3; s.level <= 35 -> if (s.turn % 3 == 2) 4 else 3; s.level <= 70 -> if (s.turn % 2 == 1) 4 else 3; else -> 4 }

    private fun letter(r: Random, vowelShare: Float): Char = if (r.nextFloat() < (.42f - (vowelShare - .38f)).coerceIn(.25f, .6f)) VOWELS[r.nextInt(VOWELS.length)] else CONSONANTS[r.nextInt(CONSONANTS.length)]
    private fun vowelShare(cols: List<String>): Float { val all = cols.joinToString("").filter { it != FRIEND }; return if (all.isEmpty()) .4f else all.count { it in "aeiou" } / all.length.toFloat() }

    /** The blocks that fall after the next word, into the lowest columns. In Endless a friend comes now and then. */
    fun plan(s: RescueState): List<RescueDrop> {
        val r = Random(s.seed + s.turn * 7919 + 3); val heights = s.columns.map { it.length }.toMutableList(); val out = ArrayList<RescueDrop>()
        val share = vowelShare(s.columns); val n = dropsFor(s)
        val friendNow = s.endless && s.turn % 7 == 6 && friends(s) < 2
        for (k in 0 until n) {
            val low = heights.min(); val choice = heights.indices.filter { heights[it] <= low + 1 }
            val c = choice[r.nextInt(choice.size)]
            val ch = if (friendNow && k == 0 && heights[c] >= 2) FRIEND else letter(r, share)
            out += RescueDrop(c, ch); heights[c]++
        }
        return out
    }

    private fun build(columns: List<String>, seed: Int, goal: Int, level: Int, endless: Boolean, grade: Int): RescueState {
        var id = 0; val ids = columns.map { col -> col.map { id++ } }
        val s = RescueState(columns, ids, id, emptyList(), seed, goal = goal, level = level, endless = endless, grade = grade, mixes = if (endless) 3 else 3)
        return ensureWord(s.copy(coming = plan(s)), Random(seed + 11)).copy(mixedAlone = false)
    }

    /** A level: how high the blocks start and how many friends wait in them. */
    fun startHeight(level: Int) = ramp(4, 7, (level - 1) / 60f)
    fun goalFor(level: Int) = when { level <= 3 -> 1; level <= 12 -> 2; level <= 30 -> 3; else -> 4 }

    fun new(level: Int): RescueState = make(levelSeed(level, 163), startHeight(level), goalFor(level), level, false, 1)
    fun endless(grade: Int, seed: Int): RescueState = make(seed, 5, 0, 1, true, grade)

    private fun make(seed: Int, height: Int, friends: Int, level: Int, endless: Boolean, grade: Int): RescueState {
        val r = Random(seed); val cols = MutableList(COLS) { StringBuilder() }; var share = .4f
        for (c in 0 until COLS) { val h = (height + r.nextInt(-1, 2)).coerceIn(2, ROWS - 3); repeat(h) { cols[c].append(letter(r, share)); share = vowelShare(cols.map { it.toString() }) } }
        // Friends sit on a block or two, never in the same column, so each needs a word or two to bring down.
        val spots = (0 until COLS).shuffled(r).take(friends.coerceAtMost(COLS))
        for ((k, c) in spots.withIndex()) { val row = (1 + k % 3 + r.nextInt(2)).coerceAtMost(cols[c].length - 1).coerceAtLeast(1); cols[c].insert(row, FRIEND) }
        return build(cols.map { it.toString() }, seed, friends, level, endless, grade)
    }

    // ==================== WORDS ====================

    /** Every everyday word in the well now, each with a path. */
    fun words(s: RescueState): Map<String, List<Int>> = wordGridWords(COLS, ROWS + 2, { at(s, it) }, WordCommon.prefixes(), 3, 9)

    /** Mixes the letters while no everyday word can be traced. Friends stay where they are. */
    private fun ensureWord(s: RescueState, r: Random): RescueState {
        var t = s; var tries = 0
        while (words(t).isEmpty() && tries < 60) {
            val letters = t.columns.sumOf { c -> c.count { it != FRIEND } }
            // Too few letters to spell with: a few fresh blocks drop into the lowest columns. Otherwise the letters are stirred.
            t = if (letters < 9 || tries % 5 == 4) topUp(t, r) else mix(t, r).copy(mixedAlone = true, mixes = t.mixes)
            tries++
        }
        return t
    }

    private fun topUp(s: RescueState, r: Random): RescueState {
        val cols = s.columns.toMutableList(); val ids = s.ids.map { it.toMutableList() }.toMutableList(); var id = s.nextId
        for (c in cols.indices.sortedBy { cols[it].length }.take(3)) if (cols[c].length < ROWS) { cols[c] = cols[c] + letter(r, vowelShare(cols)); ids[c] += id++ }
        return s.copy(columns = cols, ids = ids, nextId = id, mixedAlone = true)
    }

    fun mix(s: RescueState, r: Random): RescueState {
        val letters = s.columns.joinToString("").filter { it != FRIEND }.toList().shuffled(r).iterator()
        return s.copy(columns = s.columns.map { col -> col.map { if (it == FRIEND) FRIEND else letters.next() }.joinToString("") }, mixes = (s.mixes - 1).coerceAtLeast(0))
    }
    fun useMix(s: RescueState, seed: Int): RescueState { if (s.mixes <= 0 || s.over) return s; return ensureWord(mix(s, Random(seed)), Random(seed + 1)).copy(mixedAlone = false) }

    fun isPath(path: List<Int>): Boolean = path.size == path.toSet().size && path.zipWithNext().all { (a, b) -> wordGridTouching(a, b, COLS) }
    fun spell(s: RescueState, path: List<Int>): String = path.joinToString("") { (at(s, it) ?: '?').toString() }

    fun pointsFor(word: String): Int {
        val base = when (word.length) { 3 -> 30; 4 -> 60; 5 -> 100; 6 -> 150; 7 -> 220; 8 -> 300; else -> 300 + (word.length - 8) * 100 }
        return base + word.count { it in "jkvxzwy" } * 10
    }

    sealed class Try {
        /** [state] is after the word, before the new blocks; [after] has them. */
        data class Cleared(val state: RescueState, val after: RescueState, val word: String, val points: Int, val saved: Int, val savedAfter: Int) : Try()
        data class Refused(val why: String) : Try()
    }

    /** Clears the word on [path]: blocks fall, friends on the floor are rescued, then the shown blocks fall in. */
    fun send(s: RescueState, path: List<Int>, isWord: (String) -> Boolean = WordBank::isWord): Try {
        if (s.over) return Try.Refused("The well is full")
        if (path.size < 3) return Try.Refused("Three letters or more")
        if (!isPath(path) || path.any { at(s, it) == null }) return Try.Refused("Letters must touch")
        val w = spell(s, path)
        if (!isWord(w) && w !in WordCommon.all()) return Try.Refused("Not in the word list")
        val gone = path.toSet()
        var t = s.copy(
            columns = s.columns.mapIndexed { c, col -> col.filterIndexed { r, _ -> (r * COLS + c) !in gone } },
            ids = s.ids.mapIndexed { c, col -> col.filterIndexed { r, _ -> (r * COLS + c) !in gone } },
            score = s.score + pointsFor(w), words = s.words + 1, cleared = s.cleared + w.length, longest = if (w.length > s.longest.length) w else s.longest,
            mixes = s.mixes + if (w.length >= 6) 1 else 0, mixedAlone = false
        )
        val (a, saved) = rescueFloor(t); t = a
        // The blocks that were shown fall in.
        val cols = t.columns.toMutableList(); val ids = t.ids.map { it.toMutableList() }.toMutableList(); var id = t.nextId
        for (d in t.coming) { cols[d.col] = cols[d.col] + d.letter; ids[d.col] += id++ }
        var u = t.copy(columns = cols, ids = ids, nextId = id, turn = t.turn + 1)
        val (b, savedAfter) = rescueFloor(u); u = b
        u = if (u.columns.any { it.length > ROWS }) u.copy(over = true, coming = emptyList()) else ensureWord(u.copy(coming = plan(u)), Random(u.seed + u.turn * 31))
        return Try.Cleared(t.copy(coming = emptyList()), u, w, pointsFor(w), saved, savedAfter)
    }

    private fun rescueFloor(s: RescueState): Pair<RescueState, Int> {
        var cols = s.columns; var ids = s.ids; var n = 0
        while (cols.any { it.firstOrNull() == FRIEND }) {
            val c = cols.indexOfFirst { it.firstOrNull() == FRIEND }
            cols = cols.toMutableList().also { it[c] = it[c].drop(1) }; ids = ids.toMutableList().also { it[c] = it[c].drop(1) }; n++
        }
        return s.copy(columns = cols, ids = ids, rescued = s.rescued + n, score = s.score + n * 100) to n
    }

    fun won(s: RescueState) = !s.endless && s.rescued >= s.goal && s.goal > 0
    /** Rows left before the well is full, after the shown blocks fall. */
    fun room(s: RescueState): Int { val h = s.columns.map { it.length }.toMutableList(); for (d in s.coming) h[d.col]++; return ROWS - h.max() }

    // ==================== HINTS ====================

    /** How much a word helps: blocks under friends count most, then length. */
    private fun worth(s: RescueState, path: List<Int>): Int {
        var under = 0
        for (c in 0 until COLS) { val f = s.columns[c].indexOf(FRIEND); if (f < 0) continue; under += path.count { it % COLS == c && it / COLS < f } * (if (f - path.count { it % COLS == c && it / COLS < f } == 0) 40 else 12) }
        return under + path.size * 10
    }

    data class Hint(val words: String, val path: List<Int>)

    /** The best everyday word to make now, in one plain sentence, with its path. */
    fun hint(s: RescueState): Hint? {
        if (s.over) return null
        val all = words(s); if (all.isEmpty()) return null
        val (w, p) = all.entries.maxByOrNull { (w, p) -> worth(s, p) * 100 + (w.hashCode() and 63) }!!.toPair()
        val start = at(s, p[0])!!.uppercaseChar(); val word = w.uppercase()
        val freed = (0 until COLS).count { c -> val f = s.columns[c].indexOf(FRIEND); f >= 0 && f == p.count { it % COLS == c && it / COLS < f } && f > 0 }
        val under = (0 until COLS).sumOf { c -> val f = s.columns[c].indexOf(FRIEND); if (f < 0) 0 else p.count { it % COLS == c && it / COLS < f } }
        val text = when {
            freed > 0 -> "$word brings ${if (freed == 1) "a friend" else "$freed friends"} down to the floor. Start at the glowing $start."
            under > 0 -> "$word clears ${blocks(under)} under a friend. Start at the glowing $start."
            else -> "$word clears ${blocks(w.length)}. Start at the glowing $start."
        }
        return Hint(text, p)
    }
    private fun blocks(n: Int) = if (n == 1) "one block" else "${listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine").getOrElse(n) { "$n" }} blocks"

    fun stars(s: RescueState) = when { s.hints == 0 && room(s) >= 4 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun praise(s: RescueState) = when { s.goal == 1 -> "Friend rescued!"; s.hints == 0 -> "Everyone is safe!"; else -> "All rescued!" }
}
