package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Secret Code: an old saying is written in chalk symbols, one symbol for each letter. Tap a symbol and pick the letter
// you think it stands for; every copy of that symbol shows it. Any letter can go anywhere and change at any time.

@Serializable
data class SecretCodeState(
    /** The saying, in capitals with its spaces and marks. */
    val text: String,
    /** For each letter A..Z, the symbol (0..25) that stands for it. */
    val key: List<Int>,
    /** For each symbol, the letter the player has put on it, or ' '. */
    val marks: String = " ".repeat(26),
    /** Letters shown from the start or by a hint: they are fixed. */
    val given: String = "",
    val picked: Int = -1,
    val level: Int = 1,
    val endless: Boolean = false,
    val hints: Int = 0,
    val checks: Int = 0,
    val solved: Int = 0,
    val points: Int = 0,
    val settled: Boolean = false,
    val seed: Int = 1,
)

object SecretCode {
    /** Every saying, shortest first. */
    val sayings: List<String> by lazy {
        WordBank.lines("proverbs").map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.uppercase() }.distinct().sortedBy { letters(it) }
    }
    fun letters(t: String) = t.count { it in 'A'..'Z' }
    fun symbolOf(s: SecretCodeState, c: Char) = s.key[c - 'A']
    fun letterOf(s: SecretCodeState, sym: Int) = 'A' + s.key.indexOf(sym)
    /** The symbols used in the saying, most used first. */
    fun used(s: SecretCodeState): List<Int> = s.text.filter { it in 'A'..'Z' }.groupingBy { symbolOf(s, it) }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    fun mark(s: SecretCodeState, sym: Int): Char? = s.marks[sym].takeIf { it != ' ' }
    fun fixed(s: SecretCodeState, sym: Int) = letterOf(s, sym) in s.given
    fun right(s: SecretCodeState, sym: Int) = mark(s, sym) == letterOf(s, sym)
    fun solved(s: SecretCodeState) = used(s).all { right(s, it) }
    fun open(s: SecretCodeState) = used(s).count { !right(s, it) }
    /** How many symbols are filled in, right or not. */
    fun filled(s: SecretCodeState) = used(s).count { mark(s, it) != null }

    /** Fewer letters shown as the levels go on, longer sayings; after level 40 every saying can come up. */
    fun givenFor(level: Int, distinct: Int) = when {
        level <= 2 -> (distinct * .45f).toInt()
        level <= 5 -> (distinct * .35f).toInt()
        level <= 10 -> (distinct * .25f).toInt()
        level <= 20 -> 3
        level <= 35 -> 2
        else -> 1
    }.coerceIn(1, distinct - 1)
    fun windowFor(level: Int): IntRange {
        val n = sayings.size; val end = (n * (.22f + level * .03f)).toInt().coerceIn(12, n)
        val start = (end - n / 3).coerceAtLeast(0).let { if (level > 12) (it / 2) else it.coerceAtMost(n / 5) }
        return start until end
    }

    private fun build(text: String, level: Int, endless: Boolean, seed: Int, give: Int, solved: Int = 0, points: Int = 0): SecretCodeState {
        val r = Random(seed)
        // A key where no letter keeps its own place, so the alphabet order never gives a symbol away.
        var key: List<Int>; do { key = (0 until 26).shuffled(r) } while ((0 until 26).any { key[it] == it })
        var s = SecretCodeState(text, key, level = level, endless = endless, seed = seed, solved = solved, points = points)
        // Show the letters seen least: the common ones are the fun to find.
        val order = used(s).reversed().shuffled(r).sortedBy { sym -> s.text.count { it == letterOf(s, sym) } }
        for (sym in order.take(give)) s = reveal(s, sym)
        return s.copy(picked = firstOpen(s, -1))
    }
    fun new(level: Int, seed: Int = levelSeed(level, 521)): SecretCodeState {
        val r = Random(seed); val w = windowFor(level); val text = sayings[w.first + r.nextInt(w.last - w.first + 1)]
        return build(text, level, false, r.nextInt(1, Int.MAX_VALUE), givenFor(level, text.filter { it in 'A'..'Z' }.toSet().size))
    }
    fun endless(solved: Int, points: Int, seed: Int, avoid: String = ""): SecretCodeState {
        val r = Random(seed); val lv = 4 + solved * 3; val w = windowFor(lv)
        var text: String; do { text = sayings[w.first + r.nextInt(w.last - w.first + 1)] } while (text == avoid && w.last > w.first)
        return build(text, lv, true, r.nextInt(1, Int.MAX_VALUE), givenFor(lv, text.filter { it in 'A'..'Z' }.toSet().size), solved, points)
    }

    private fun reveal(s: SecretCodeState, sym: Int): SecretCodeState {
        val c = letterOf(s, sym)
        // A letter can stand on one symbol only: take it off any other.
        val marks = s.marks.toCharArray(); for (i in marks.indices) if (marks[i] == c) marks[i] = ' '; marks[sym] = c
        return s.copy(marks = marks.concatToString(), given = if (c in s.given) s.given else s.given + c)
    }

    fun pick(s: SecretCodeState, sym: Int) = if (over(s) || sym !in used(s)) s else s.copy(picked = sym)
    /** The next symbol to fill after [from], in reading order, skipping fixed ones; -1 if none. */
    fun firstOpen(s: SecretCodeState, from: Int): Int {
        val order = s.text.filter { it in 'A'..'Z' }.map { symbolOf(s, it) }.distinct()
        val k = order.indexOf(from)
        val after = (if (k < 0) order else order.drop(k + 1) + order.take(k + 1))
        return after.firstOrNull { !fixed(s, it) && mark(s, it) == null } ?: after.firstOrNull { !fixed(s, it) && !right(s, it) && it != from } ?: -1
    }

    /** Puts [c] on the picked symbol. If another symbol had that letter, it gives it up. Fixed symbols stay. */
    fun put(s: SecretCodeState, c: Char): SecretCodeState {
        val sym = s.picked; if (over(s) || sym < 0 || fixed(s, sym)) return s
        val other = s.marks.indexOf(c).takeIf { it >= 0 && it != sym }
        if (other != null && fixed(s, other)) return s
        val marks = s.marks.toCharArray(); if (other != null) marks[other] = ' '; marks[sym] = c
        val t = s.copy(marks = marks.concatToString())
        return t.copy(picked = if (solved(t)) -1 else firstOpen(t, sym).let { if (it < 0) sym else it })
    }
    /** The letter on [sym] taken off (the picked one when -1). */
    fun clear(s: SecretCodeState, sym: Int = s.picked): SecretCodeState {
        if (over(s) || sym < 0 || fixed(s, sym) || mark(s, sym) == null) return s
        val marks = s.marks.toCharArray(); marks[sym] = ' '; return s.copy(marks = marks.concatToString(), picked = sym)
    }
    /** The symbol holding letter [c], if one does. */
    fun holder(s: SecretCodeState, c: Char) = s.marks.indexOf(c).takeIf { it >= 0 }

    /** A hint fixes the picked symbol (or the most used open one) for good. */
    fun hintSymbol(s: SecretCodeState): Int? {
        if (over(s)) return null
        val open = used(s).filter { !fixed(s, it) && !right(s, it) }; if (open.isEmpty()) return null
        return if (s.picked in open) s.picked else open.first()
    }
    fun hint(s: SecretCodeState): SecretCodeState {
        val sym = hintSymbol(s) ?: return s
        val t = reveal(s, sym).copy(hints = s.hints + 1); return t.copy(picked = if (solved(t)) -1 else firstOpen(t, sym))
    }
    /** Symbols that carry a wrong letter. Looking costs a check. */
    fun wrong(s: SecretCodeState) = used(s).filter { mark(s, it) != null && !right(s, it) }
    fun check(s: SecretCodeState) = if (over(s)) s else s.copy(checks = s.checks + 1)

    fun over(s: SecretCodeState) = solved(s)

    fun score(s: SecretCodeState) = (letters(s.text) * 8 + s.text.filter { it in 'A'..'Z' }.toSet().size * 10 - s.hints * 30 - s.checks * 10).coerceAtLeast(20)
    fun stars(s: SecretCodeState) = when { s.hints == 0 && s.checks == 0 -> 3; s.hints <= 1 && s.checks <= 2 -> 2; else -> 1 }
    fun praise(s: SecretCodeState) = when (stars(s)) { 3 -> "Code cracked!"; 2 -> "Well decoded!"; else -> "Message found!" }
    fun settle(s: SecretCodeState) = if (s.settled || !solved(s)) s else s.copy(settled = true, solved = if (s.endless) s.solved + 1 else s.solved, points = if (s.endless) s.points + score(s) else s.points)

    /** Breaks the saying into lines of at most [width] characters, never splitting a word. */
    fun lines(text: String, width: Int): List<String> {
        val out = ArrayList<String>(); var line = ""
        for (w in text.split(' ').filter { it.isNotEmpty() }) {
            line = if (line.isEmpty()) w else if (line.length + 1 + w.length <= width) "$line $w" else { out += line; w }
        }
        if (line.isNotEmpty()) out += line
        return out
    }
}
