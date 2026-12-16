package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Letter Wheel: swipe the letters on a wheel to spell the words of a little crossword.
// Answers come from common.txt (everyday words only); any other real word is a bonus word.

@Serializable
data class WheelSlot(val word: String, val row: Int, val col: Int, val across: Boolean) {
    fun cells(): List<Pair<Int, Int>> = word.indices.map { if (across) row to col + it else row + it to col }
}

@Serializable
data class LetterWheelState(
    /** The letters round the wheel, in the order shown. */
    val letters: String,
    val slots: List<WheelSlot>,
    val rows: Int, val cols: Int,
    val found: List<String> = emptyList(),
    val bonus: List<String> = emptyList(),
    /** Squares a hint has filled, as row * 100 + column. */
    val shown: Set<Int> = emptySet(),
    val hints: Int = 0,
    /** Hints earned from bonus words and not used yet. */
    val spare: Int = 0,
    val level: Int = 1,
    val endless: Boolean = false,
    val daily: Boolean = false,
    /** Endless: wheel size 0..3 (four to seven letters). */
    val grade: Int = 1,
    val settled: Boolean = false,
    val streak: Int = 0, val done: Int = 0, val points: Int = 0
)

data class WheelHint(val words: String, val cell: Int)

object LetterWheel {
    val Grades = listOf("Four letters", "Five letters", "Six letters", "Seven letters")
    const val BONUS_FOR_HINT = 5

    private var cache: Pair<String, List<String>>? = null
    /** Everyday words, three letters and up. */
    val common: List<String> get() { val t = WordBank.text("common"); cache?.let { if (it.first === t) return it.second }; return WordBank.lines("common").filter { it.length in 3..7 && it.all { c -> c in 'a'..'z' } }.also { cache = t to it } }
    private var commonSet: Pair<List<String>, Set<String>>? = null
    fun isCommon(w: String): Boolean { val c = common; commonSet?.let { if (it.first === c) return w in it.second }; val s = c.toHashSet(); commonSet = c to s; return w in s }

    /** Base words for a wheel of [n] letters: the hand list for six and seven, everyday words for four and five. */
    fun bases(n: Int): List<String> = if (n >= 6) WordBank.groups("wheel").flatten().filter { it.length == n } else common.filter { it.length == n && it.toSet().size >= n - 1 }

    data class Plan(val letters: Int, val words: Int)
    fun plan(level: Int) = when {
        level <= 6 -> Plan(4, 3)
        level <= 15 -> Plan(4, 4)
        level <= 30 -> Plan(5, 4)
        level <= 50 -> Plan(5, 5)
        level <= 80 -> Plan(6, 5)
        level <= 120 -> Plan(6, 6)
        level <= 170 -> Plan(7, 6)
        else -> Plan(7, 7)
    }
    fun gradePlan(g: Int) = listOf(Plan(4, 4), Plan(5, 5), Plan(6, 6), Plan(7, 7))[g.coerceIn(0, 3)]

    /** Everyday words that the letters of [base] can spell, longest first. */
    fun answersFor(base: String): List<String> { val have = wordLetters(base); return common.filter { it.length >= 3 && wordFits(it, have) }.sortedByDescending { it.length } }

    /** Builds a puzzle: a base word, its everyday sub-words, laid out as a small crossword. Seeded. */
    fun build(plan: Plan, seed: Int): LetterWheelState {
        val r = Random(seed); val bases = bases(plan.letters).shuffled(r)
        for (base in bases.take(60)) {
            val pool = answersFor(base); if (pool.size < plan.words) continue
            repeat(12) {
                val pick = (listOf(base) + pool.filter { it != base && it.length >= 3 }.shuffled(r).sortedByDescending { it.length }.take(plan.words * 2).shuffled(r)).distinct()
                val laid = layout(pick, plan.words, r)
                if (laid != null && laid.first.size >= plan.words) {
                    val (slots, size) = laid
                    return LetterWheelState(base.toList().shuffled(r).joinToString(""), slots, size.first, size.second)
                }
            }
        }
        error("No wheel for $plan")
    }

    /** Lays [words] into a crossword, each new word crossing one already placed. Returns the slots and the grid size. */
    fun layout(words: List<String>, want: Int, r: Random): Pair<List<WheelSlot>, Pair<Int, Int>>? {
        val grid = HashMap<Pair<Int, Int>, Char>(); val slots = ArrayList<WheelSlot>()
        fun fits(w: String, row: Int, col: Int, across: Boolean): Boolean {
            val dr = if (across) 0 else 1; val dc = if (across) 1 else 0
            if (grid.containsKey(row - dr to col - dc) || grid.containsKey(row + dr * w.length to col + dc * w.length)) return false
            var cross = 0
            for (k in w.indices) {
                val p = row + dr * k to col + dc * k; val have = grid[p]
                if (have != null) { if (have != w[k]) return false; cross++; continue }
                // A new square may not touch another word side by side.
                if (grid.containsKey(p.first + dc to p.second + dr) || grid.containsKey(p.first - dc to p.second - dr)) return false
            }
            return slots.isEmpty() || (cross in 1 until w.length)
        }
        fun bounds(extra: List<Pair<Int, Int>> = emptyList()): IntArray { val all = grid.keys + extra; return intArrayOf(all.minOf { it.first }, all.maxOf { it.first }, all.minOf { it.second }, all.maxOf { it.second }) }
        for (w in words) {
            if (slots.size >= want) break
            if (slots.isEmpty()) { slots += WheelSlot(w, 0, 0, true); for (k in w.indices) grid[0 to k] = w[k]; continue }
            val options = ArrayList<WheelSlot>()
            for (s in slots) for ((i, cell) in s.cells().withIndex()) for (k in w.indices) if (w[k] == s.word[i]) {
                val across = !s.across; val row = if (across) cell.first else cell.first - k; val col = if (across) cell.second - k else cell.second
                if (fits(w, row, col, across)) { val b = bounds(WheelSlot(w, row, col, across).cells()); if (b[1] - b[0] < 9 && b[3] - b[2] < 9) options += WheelSlot(w, row, col, across) }
            }
            if (options.isEmpty()) continue
            // Prefer the most compact spot, with a little chance.
            val best = options.minBy { o -> val b = bounds(o.cells()); (b[1] - b[0] + 1) * (b[3] - b[2] + 1) + r.nextInt(6) }
            slots += best; for ((k, p) in best.cells().withIndex()) grid[p] = w[k]
        }
        if (slots.isEmpty()) return null
        val b = bounds()
        return slots.map { it.copy(row = it.row - b[0], col = it.col - b[2]) } to ((b[1] - b[0] + 1) to (b[3] - b[2] + 1))
    }

    fun new(level: Int) = build(plan(level), level * 4567 + 3).copy(level = level)
    fun daily(day: Long) = build(Plan(6, 6), (day * 6007 + 1).toInt()).copy(daily = true)
    fun endless(grade: Int, seed: Int) = build(gradePlan(grade), seed).copy(endless = true, grade = grade)

    fun won(s: LetterWheelState) = s.slots.all { it.word in s.found }

    /** What a swipe spells. */
    sealed class Try {
        data class Answer(val state: LetterWheelState, val word: String) : Try()
        data class Bonus(val state: LetterWheelState, val word: String, val earned: Boolean) : Try()
        data class Again(val word: String) : Try()
        data class No(val word: String) : Try()
    }
    fun send(s: LetterWheelState, word: String, isWord: (String) -> Boolean = WordBank::isWord): Try {
        val w = word.lowercase()
        if (w.length < 3) return Try.No(w)
        if (w in s.found || w in s.bonus) return Try.Again(w)
        if (s.slots.any { it.word == w }) return Try.Answer(s.copy(found = s.found + w), w)
        if (isWord(w)) { val b = s.bonus + w; val earned = b.size % BONUS_FOR_HINT == 0; return Try.Bonus(s.copy(bonus = b, spare = s.spare + if (earned) 1 else 0), w, earned) }
        return Try.No(w)
    }

    fun shuffle(s: LetterWheelState, seed: Int): LetterWheelState { var t = s.letters; val r = Random(seed); repeat(6) { t = t.toList().shuffled(r).joinToString(""); if (t != s.letters) return s.copy(letters = t) }; return s }

    /** Letters on the board: found words, and squares hints have filled. */
    fun board(s: LetterWheelState): Map<Int, Char> {
        val out = HashMap<Int, Char>()
        for (slot in s.slots) for ((k, p) in slot.cells().withIndex()) { val key = p.first * 100 + p.second; if (slot.word in s.found || key in s.shown) out[key] = slot.word[k] }
        return out
    }

    /** One more letter, in the shortest word not found yet, at its first empty square. */
    fun hint(s: LetterWheelState): WheelHint? {
        val shown = board(s)
        val slot = s.slots.filter { it.word !in s.found }.minByOrNull { sl -> sl.word.length * 10 - sl.cells().count { (r, c) -> (r * 100 + c) in shown } } ?: return null
        val k = slot.cells().indexOfFirst { (r, c) -> (r * 100 + c) !in shown }; if (k < 0) return null
        val (r, c) = slot.cells()[k]
        return WheelHint("The ${wordPlace(k)} letter of the ${slot.word.length}-letter word ${if (slot.across) "across" else "down"} is ${slot.word[k].uppercaseChar()}.", r * 100 + c)
    }
    fun take(s: LetterWheelState, h: WheelHint): LetterWheelState {
        var t = s.copy(shown = s.shown + h.cell, hints = s.hints + if (s.spare > 0) 0 else 1, spare = (s.spare - 1).coerceAtLeast(0))
        // A word whose every square is showing counts as found.
        val b = board(t); for (slot in t.slots) if (slot.word !in t.found && slot.cells().all { (r, c) -> (r * 100 + c) in b }) t = t.copy(found = t.found + slot.word)
        return t
    }

    fun stars(s: LetterWheelState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun score(s: LetterWheelState) = (s.slots.sumOf { it.word.length } * 30 + s.bonus.size * 20 - s.hints * 40).coerceAtLeast(60)
    fun praise(s: LetterWheelState) = when { s.hints == 0 && s.bonus.size >= 3 -> "Wordsmith!"; s.hints == 0 -> "Beautifully done!"; else -> "Wheel complete!" }
}
