package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Brain Riddles: short riddles with a twist and little picture puzzles. Tap an answer, or tap the right thing in the picture.
// A wrong answer is allowed and just costs points; a hint is one sentence; every answer comes with why it is right.
// A level is five riddles. Endless goes on riddle after riddle and keeps the run of answers right at the first try.

@Serializable
data class RiddleState(
    val level: Int = 1,
    val endless: Boolean = false,
    /** Riddles of this level, or the riddles still coming in Endless. */
    val items: List<Int>,
    val at: Int = 0,
    /** Answers already tried and found wrong on the riddle in hand. */
    val wrong: List<Int> = emptyList(),
    val solved: Boolean = false,
    val hinted: Boolean = false,
    val score: Int = 0,
    /** Riddles answered right at the first try. */
    val clean: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    /** Riddles solved in all (Endless). */
    val count: Int = 0,
    /** Points of the last right answer, for the little flying number. */
    val gained: Int = 0,
    /** Riddles seen lately in Endless, so they do not come back soon. */
    val recent: List<Int> = emptyList(),
    val seed: Int = 1,
    val settled: Boolean = false,
)

/** What a picture puzzle shows. The screen draws it; [Riddles.targets] says where the parts that can be tapped are. */
sealed class RiddleArt {
    /** A grid of [cols] by [rows] squares: count every square in it. */
    data class Squares(val cols: Int, val rows: Int) : RiddleArt()
    /** [n] gears in a row, or in a closed ring. The first turns clockwise. */
    data class Gears(val n: Int, val ring: Boolean) : RiddleArt()
    /** Balances with things on them. Each pan: thing and how many. [tilt] -1 left side down, 0 level, 1 right side down. Tap one of [things]. */
    data class Scales(val pans: List<Pan>, val things: List<Int>) : RiddleArt()
    data class Pan(val left: Int, val leftCount: Int, val right: Int, val rightCount: Int, val tilt: Int)
    /** A grid of the same little drawing, one of them different. [kind] the drawing, [odd] its place, [subtle] how small the difference is. */
    data class OddOne(val kind: Int, val cols: Int, val rows: Int, val odd: Int, val subtle: Boolean) : RiddleArt()
    /** Numbers written big and small. */
    data class Numbers(val values: List<Int>, val sizes: List<Float>, val places: List<Pair<Float, Float>>) : RiddleArt()
    /** A triangle cut by [cuts] lines from the top, and maybe one line across. */
    data class Fan(val cuts: Int, val across: Boolean) : RiddleArt()
    /** Three steps of a pattern and a gap; four answers drawn underneath. [kind] the pattern, [steps] the value of each drawing. */
    data class Next(val kind: Int, val shown: List<Int>, val options: List<Int>) : RiddleArt()
}

data class RiddleItem(
    val id: Int, val tier: Int, val question: String, val choices: List<String>, val answer: Int, val hint: String, val explain: String,
    val art: RiddleArt? = null,
    /** True when the answer is tapped in the picture; [choices] then only name the parts for people who cannot see them. */
    val tapArt: Boolean = false,
)

object Riddles {
    const val PerLevel = 5
    private const val Visual = 10000

    private class Written(val tier: Int, val question: String, val choices: List<String>, val hint: String, val explain: String)

    private val written: List<Written> by lazy {
        (RiddleBookEasy + RiddleBookMid + RiddleBookHard).lines().mapNotNull { l ->
            val f = l.split('|'); if (f.size != 5) null else Written(f[0].trim().toInt(), f[1].trim(), f[2].split(';').map { it.trim() }, f[3].trim(), f[4].trim())
        }
    }
    val writtenCount get() = written.size

    /** How many picture puzzles each kind makes. */
    private val kinds = intArrayOf(9, 12, 48, 36, 24, 10, 32)
    val visualCount get() = kinds.sum()
    val all: List<Int> by lazy { written.indices.toList() + kinds.indices.flatMap { k -> (0 until kinds[k]).map { Visual + k * 1000 + it } } }

    fun item(id: Int): RiddleItem = if (id < Visual) writtenItem(id) else visual(id)

    private fun writtenItem(id: Int): RiddleItem {
        val w = written[id.coerceIn(0, written.lastIndex)]; val order = w.choices.indices.shuffled(Random(id * 31 + 7))
        return RiddleItem(id, w.tier, w.question, order.map { w.choices[it] }, order.indexOf(0), w.hint, w.explain)
    }

    // ==================== ORDER ====================

    private fun tierOf(id: Int) = item(id).tier
    /** Every riddle once, gentle ones first, mixed within each tier the same way every time. */
    private val textOrder: List<Int> by lazy { written.indices.groupBy { written[it].tier }.toSortedMap().values.flatMapIndexed { k, l -> l.shuffled(Random(40 + k)) } }
    private val artOrder: List<Int> by lazy { all.filter { it >= Visual }.groupBy { tierOf(it) }.toSortedMap().values.flatMapIndexed { k, l -> l.shuffled(Random(80 + k)) } }

    /** Five riddles: written, picture, written, picture, written. After every riddle has had its turn, the rounds come again mixed anew. */
    fun levelItems(level: Int): List<Int> {
        val l = (level - 1).coerceAtLeast(0); val t = textOrder; val a = artOrder
        val tRound = l * 3 / t.size; val aRound = l * 2 / a.size
        fun text(k: Int): Int { val p = l * 3 + k; return if (tRound == 0) t[p % t.size] else t.shuffled(Random(tRound * 7 + 1))[p % t.size] }
        fun art(k: Int): Int { val p = l * 2 + k; return if (aRound == 0) a[p % a.size] else a.shuffled(Random(aRound * 7 + 3))[p % a.size] }
        return listOf(text(0), art(0), text(1), art(1), text(2))
    }

    fun new(level: Int) = RiddleState(level = level, items = levelItems(level), seed = levelSeed(level, 409))
    fun endless(seed: Int, recent: List<Int> = emptyList()): RiddleState { val r = Random(seed); return RiddleState(endless = true, items = listOf(pickFresh(r, recent)), seed = seed, recent = recent) }

    private fun pickFresh(r: Random, recent: List<Int>): Int { val pool = all; var id = pool[r.nextInt(pool.size)]; var k = 0; while (id in recent && k++ < 40) id = pool[r.nextInt(pool.size)]; return id }

    fun current(s: RiddleState): RiddleItem = item(s.items[s.at.coerceIn(0, s.items.lastIndex)])

    // ==================== PLAY ====================

    /** Points for a right answer: 100 at the first try, less after each wrong one, halved after a hint; a run of clean answers adds a little. */
    fun points(wrong: Int, hinted: Boolean, streak: Int): Int { val base = when (wrong) { 0 -> 100; 1 -> 50; 2 -> 30; else -> 20 }; val run = if (wrong == 0) minOf(streak, 5) * 10 else 0; return (if (hinted) base / 2 else base) + run }

    sealed class Answer {
        data class Right(val state: RiddleState, val points: Int) : Answer()
        data class Wrong(val state: RiddleState) : Answer()
        /** Tapped an answer already found wrong, or the riddle is already solved. Nothing changes. */
        object Same : Answer()
    }

    fun answer(s: RiddleState, choice: Int): Answer {
        if (s.solved || choice in s.wrong) return Answer.Same
        val it = current(s)
        if (choice != it.answer) return Answer.Wrong(s.copy(wrong = s.wrong + choice, streak = 0))
        val clean = s.wrong.isEmpty() && !s.hinted; val streak = if (clean) s.streak + 1 else 0
        val pts = points(s.wrong.size, s.hinted, s.streak)
        return Answer.Right(s.copy(solved = true, score = s.score + pts, clean = s.clean + if (clean) 1 else 0, streak = streak, bestStreak = maxOf(s.bestStreak, streak), count = s.count + 1, gained = pts), pts)
    }

    fun hint(s: RiddleState): RiddleState = if (s.solved) s else s.copy(hinted = true)

    /** True when the last riddle of a level is solved. */
    fun levelDone(s: RiddleState) = !s.endless && s.solved && s.at >= s.items.lastIndex

    /** On to the next riddle. Endless brings a fresh one. */
    fun next(s: RiddleState): RiddleState {
        if (!s.solved) return s
        if (!s.endless) return if (s.at >= s.items.lastIndex) s else s.copy(at = s.at + 1, wrong = emptyList(), solved = false, hinted = false, gained = 0)
        val recent = (s.recent + s.items[s.at]).takeLast(120); val r = Random(s.seed * 31 + s.count * 7919)
        return s.copy(items = listOf(pickFresh(r, recent)), at = 0, wrong = emptyList(), solved = false, hinted = false, gained = 0, recent = recent)
    }

    fun stars(s: RiddleState) = when { s.clean >= PerLevel -> 3; s.clean >= 3 -> 2; else -> 1 }
    fun praise(s: RiddleState) = when (stars(s)) { 3 -> "Sharp as a tack!"; 2 -> "Clever thinking!"; else -> "Riddles solved!" }

    // ==================== PICTURE PUZZLES ====================

    private val thingNames = listOf("red ball", "blue cube", "yellow cone", "green pear")
    private val kindNames = listOf("arrow", "clock", "leaf", "fish", "key", "moon")

    private fun visual(id: Int): RiddleItem {
        val k = (id - Visual) / 1000; val v = (id - Visual) % 1000; val r = Random(id * 7 + 13)
        return when (k) {
            0 -> squares(id, v)
            1 -> gears(id, v)
            2 -> scales(id, v, r)
            3 -> oddOne(id, v, r)
            4 -> numbers(id, v, r)
            5 -> fan(id, v)
            else -> nextOne(id, v, r)
        }
    }

    /** All squares in a grid of c by r: every size from 1 up to the shorter side. */
    fun squareCount(c: Int, r: Int) = (1..minOf(c, r)).sumOf { (c - it + 1) * (r - it + 1) }

    private fun numberChoices(right: Int, near: List<Int>, seed: Int): Pair<List<String>, Int> {
        val opts = (listOf(right) + near.filter { it != right && it > 0 }.distinct()).take(4).toMutableList()
        var add = right + 1; while (opts.size < 4) { if (add !in opts) opts += add; add++ }
        val order = opts.shuffled(Random(seed)); return order.map { "$it" } to order.indexOf(right)
    }

    private fun squares(id: Int, v: Int): RiddleItem {
        val (c, rows) = listOf(2 to 2, 2 to 3, 3 to 3, 2 to 4, 2 to 5, 3 to 4, 4 to 4, 3 to 5, 4 to 5)[v % 9]
        val n = squareCount(c, rows); val (ch, a) = numberChoices(n, listOf(c * rows, n - 2, n + 3, n + 1), id)
        val sizes = (1..minOf(c, rows)).joinToString(" + ") { "${(c - it + 1) * (rows - it + 1)}" }
        return RiddleItem(id, if (c * rows <= 6) 1 else if (c * rows <= 12) 2 else 3, "How many squares can you find in this grid?", ch, a,
            "Count the bigger squares made of several small ones too.", "Small and big together: $sizes = $n.", RiddleArt.Squares(c, rows))
    }

    private fun gears(id: Int, v: Int): RiddleItem {
        if (v < 7) {
            val n = v + 2; val same = n % 2 == 1
            val ch = listOf("Clockwise", "Anticlockwise", "It cannot turn")
            return RiddleItem(id, if (n <= 4) 1 else 2, "The first gear turns clockwise. Which way does the last gear turn?", ch, if (same) 0 else 1,
                "Each gear turns the other way from the one it touches.", "Turns swap at every gear, so with $n gears the last turns ${if (same) "clockwise" else "anticlockwise"}.", RiddleArt.Gears(n, false))
        }
        val n = v - 7 + 3; val jam = n % 2 == 1
        val ch = listOf("Yes", "No, they jam", "Only the top one", "Only very slowly")
        return RiddleItem(id, if (jam) 3 else 2, "These $n gears touch in a closed ring. Can they turn?", ch, if (jam) 1 else 0,
            "Go round the ring swapping clockwise and anticlockwise.", if (jam) "With an odd number in a ring, the last gear would have to turn both ways at once, so they jam." else "With an even number in a ring the turns swap all the way round and fit, so they can turn.", RiddleArt.Gears(n, true))
    }

    private fun scales(id: Int, v: Int, r: Random): RiddleItem {
        val pattern = v % 4; val heavy = (v / 4) % 2 == 0
        val perm = listOf(0, 1, 2, 3).shuffled(Random(v * 17 + 5))
        val pans: List<RiddleArt.Pan>; val things: List<Int>; val order: List<Int>; val why: String
        fun name(t: Int) = thingNames[t]
        when (pattern) {
            0 -> { val (a, b, c) = perm; pans = listOf(RiddleArt.Pan(a, 1, b, 1, -1), RiddleArt.Pan(c, 1, b, 1, 1)); order = listOf(a, b, c); things = listOf(a, b, c).sorted()
                why = "The ${name(a)} beats the ${name(b)}, and the ${name(b)} beats the ${name(c)}." }
            1 -> { val (a, b, c) = perm; pans = listOf(RiddleArt.Pan(a, 1, b, 2, 0), RiddleArt.Pan(b, 1, c, 2, 0)); order = listOf(a, b, c); things = listOf(a, b, c).sorted()
                why = "One ${name(a)} weighs as much as two of the ${name(b)}s, and one ${name(b)} as much as two ${name(c)}s." }
            2 -> { val (a, b, c) = perm; pans = listOf(RiddleArt.Pan(b, 1, a, 1, 1), RiddleArt.Pan(b, 1, c, 3, 0)); order = listOf(a, b, c); things = listOf(a, b, c).sorted()
                why = "The ${name(a)} beats the ${name(b)}, and one ${name(b)} weighs as much as three ${name(c)}s." }
            else -> { val (a, b, c, d) = perm; pans = listOf(RiddleArt.Pan(a, 1, b, 1, -1), RiddleArt.Pan(c, 1, b, 1, 1), RiddleArt.Pan(d, 1, c, 1, 1)); order = listOf(a, b, c, d); things = listOf(a, b, c, d).sorted()
                why = "Follow the scales: ${name(a)}, then ${name(b)}, then ${name(c)}, then ${name(d)}, heaviest to lightest." }
        }
        val pick = if (heavy) order.first() else order.last()
        return RiddleItem(id, if (pattern == 0) 1 else if (pattern == 3) 3 else 2, if (heavy) "Which is the heaviest? Tap it." else "Which is the lightest? Tap it.",
            things.map { name(it) }, things.indexOf(pick), "A pan that sinks holds the heavier side; a level beam means equal weight.",
            "$why So the ${name(pick)} is the ${if (heavy) "heaviest" else "lightest"}.", RiddleArt.Scales(pans, things), tapArt = true)
    }

    private fun oddOne(id: Int, v: Int, r: Random): RiddleItem {
        val kind = v % 6; val size = (v / 6) % 3; val subtle = v >= 18; val cols = 3 + size; val rows = 3 + size
        val odd = r.nextInt(cols * rows); val what = kindNames[kind]
        val diff = when (kind) { 0 -> "points a little the other way"; 1 -> "shows a different time"; 2 -> "has its stalk on the other side"; 3 -> "swims the other way"; 4 -> "has different teeth"; else -> "faces the other way" }
        return RiddleItem(id, when { size == 0 && !subtle -> 1; size == 2 && subtle -> 3; else -> 2 }, "One $what is not like the others. Tap it.",
            List(cols * rows) { "$what ${it + 1}" }, odd, "Look at one detail at a time, row by row.", "That $what $diff.", RiddleArt.OddOne(kind, cols, rows, odd, subtle), tapArt = true)
    }

    private fun numbers(id: Int, v: Int, r: Random): RiddleItem {
        val n = 4 + v % 3; val askBig = v % 2 == 0
        val values = (2..98).shuffled(r).take(n).sorted()
        // The trick: the biggest number is written smallest, and the other way round.
        val sizes = values.indices.map { i -> .55f + .45f * (n - 1 - i) / (n - 1f) + r.nextFloat() * .06f }
        val spots = listOf(.24f to .30f, .72f to .26f, .50f to .55f, .22f to .76f, .76f to .74f, .50f to .88f).shuffled(r).take(n)
        val shown = values.indices.shuffled(r)
        val vals = shown.map { values[it] }; val szs = shown.map { sizes[it] }
        val pick = if (askBig) vals.indexOf(values.last()) else vals.indexOf(values.first())
        return RiddleItem(id, 1 + v % 2, if (askBig) "Tap the biggest number." else "Tap the smallest number.", vals.map { "$it" }, pick,
            "Biggest means the largest value, not the largest writing.", "${vals[pick]} is the ${if (askBig) "largest" else "smallest"} value, however ${if (askBig) "small" else "big"} it is written.", RiddleArt.Numbers(vals, szs, spots), tapArt = true)
    }

    private fun fan(id: Int, v: Int): RiddleItem {
        val cuts = 1 + v % 5; val across = v >= 5; val seg = cuts + 1
        val one = seg * (seg + 1) / 2; val n = if (across) one * 2 else one
        val (ch, a) = numberChoices(n, listOf(seg, seg + cuts, n - 1, n + 2, n - 3), id)
        return RiddleItem(id, if (!across && cuts <= 2) 1 else if (across && cuts >= 3) 3 else 2, "How many triangles are in this picture?", ch, a,
            "Triangles can be made of several small parts put together.",
            if (across) "Each row of the fan holds $one triangles: $one with the bottom edge and $one with the line across, $n in all." else "Any two of the ${seg + 1} lines from the top make a triangle: $n in all.", RiddleArt.Fan(cuts, across))
    }

    /** Pattern kinds: 0 shapes gain a side, 1 an arrow turns, 2 a clock hand moves, 3 a circle fills, 4 dots double. */
    private fun nextOne(id: Int, v: Int, r: Random): RiddleItem {
        val kind = v % 5; val start = v / 5
        val (shown, right, near, words) = when (kind) {
            0 -> { val s = 3 + start % 3; Quad(listOf(s, s + 1, s + 2), s + 3, listOf(s + 2, s + 4, s + 1), "Each shape has one more side than the one before.") }
            1 -> { val step = if (start % 2 == 0) 1 else 2; val a = start % 8; Quad(listOf(a, (a + step) % 8, (a + 2 * step) % 8), (a + 3 * step) % 8, listOf((a + 2 * step) % 8, (a + 4 * step) % 8, (a + 3 * step + 4) % 8), "The arrow turns ${if (step == 1) "an eighth" else "a quarter"} of the way round each time.") }
            2 -> { val step = 1 + start % 3; val a = start % 12; Quad(listOf(a, (a + step) % 12, (a + 2 * step) % 12), (a + 3 * step) % 12, listOf((a + 2 * step) % 12, (a + 4 * step) % 12, (a + 3 * step + 6) % 12), "The hand moves $step hour${if (step > 1) "s" else ""} each time.") }
            3 -> { val a = start % 2; Quad(listOf(a, a + 1, a + 2), a + 3, listOf(a + 2, (a + 4) % 5, a + 1), "One more quarter is filled each time.") }
            else -> { val a = 1 + start % 2; Quad(listOf(a, a * 2, a * 4), a * 8, listOf(a * 6, a * 4 + 1, a * 5), "The number of dots doubles each time.") }
        }
        val opts = (listOf(right) + near.filter { it != right }.distinct()).take(4).toMutableList(); var x = right + 1; while (opts.size < 4) { if (x !in opts) opts += x; x++ }
        val order = opts.shuffled(Random(id)); val names = order.map { optionName(kind, it) }
        return RiddleItem(id, if (kind == 0 || kind == 4) 1 else 2, "What comes next? Tap it.", names, order.indexOf(right), "Look at what changes from each picture to the next.", words, RiddleArt.Next(kind, shown, order), tapArt = true)
    }
    private data class Quad(val a: List<Int>, val b: Int, val c: List<Int>, val d: String)

    private fun optionName(kind: Int, v: Int) = when (kind) {
        0 -> "shape with $v sides"; 1 -> "arrow ${listOf("up", "up right", "right", "down right", "down", "down left", "left", "up left")[v % 8]}"
        2 -> "hand at ${if (v == 0) 12 else v}"; 3 -> "${v.coerceIn(0, 4)} quarters filled"; else -> "$v dots"
    }
}
