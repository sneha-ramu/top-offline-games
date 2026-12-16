package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Sum Cross board of [w] by [h] squares; the top row and the left column are always clue squares.
 * [answer] is 0 on clue and blank squares and 1..9 on the squares to fill. [down] and [across] hold the sum written in a clue
 * square for the run below it and to its right (0 when there is none). [cells] keep a number in the low four bits and notes above.
 */
@Serializable
data class SumCrossState(
    val level: Int, val grade: Int, val w: Int, val h: Int, val endless: Boolean,
    val answer: List<Int>, val down: List<Int>, val across: List<Int>,
    val cells: List<Int> = List(w * h) { 0 }, val ruled: List<Int> = List(w * h) { 0 },
    val log: GridLog = GridLog(), val slips: Int = 0, val hints: Int = 0, val done: Int = 0, val points: Int = 0
) {
    fun open(i: Int) = answer[i] != 0
}

object SumCross {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    /** A run of squares between clue squares, the sum it must make and the clue square that tells it. */
    class Run(val cells: IntArray, val sum: Int, val across: Boolean, val clue: Int)

    /** All runs of a board; the sums come from [answer]. */
    fun runs(w: Int, h: Int, answer: List<Int>): List<Run> {
        val out = ArrayList<Run>()
        for (i in answer.indices) {
            if (answer[i] != 0) continue
            val x = i % w; val y = i / w
            if (x + 1 < w && answer[i + 1] != 0) { val cs = ArrayList<Int>(); var j = i + 1; while (j % w != 0 && answer[j] != 0) { cs += j; j++ }; out += Run(cs.toIntArray(), cs.sumOf { answer[it] }, true, i) }
            if (y + 1 < h && answer[i + w] != 0) { val cs = ArrayList<Int>(); var j = i + w; while (j < answer.size && answer[j] != 0) { cs += j; j += w }; out += Run(cs.toIntArray(), cs.sumOf { answer[it] }, false, i) }
        }
        return out
    }
    fun runs(s: SumCrossState) = runs(s.w, s.h, s.answer)
    /** For each square, the runs it lies in: across first, then down. */
    fun runsOf(size: Int, runs: List<Run>): Array<IntArray> { val a = Array(size) { IntArray(2) { -1 } }; runs.forEachIndexed { k, r -> for (i in r.cells) a[i][if (r.across) 0 else 1] = k }; return a }

    private val combos: Array<Array<IntArray>> = Array(10) { len -> Array(46) { sum -> (1 until 512).filter { it.countOneBits() == len && bitsOf(it).sumOf { b -> b + 1 } == sum }.toIntArray() } }
    /** The sets of different numbers 1..9 that make [sum] in [len] squares, as bits (bit 0 is the number 1). */
    fun combos(len: Int, sum: Int): IntArray = if (len in 1..9 && sum in 0..45) combos[len][sum] else IntArray(0)

    // ==================== MAKING ====================

    class Plan(val w: Int, val h: Int, val grade: Int, val longest: Int, val blocks: Float, val skill: Int)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(4, 4, 0, 3, 0f, 0)
        level <= 8 -> Plan(5, 5, 0, 3, .12f, 0)
        level <= 15 -> Plan(6, 6, 1, 4, .16f, 0)
        level % 5 == 0 && level < 80 -> Plan(6, 6, 1, 4, .16f, 0)
        level <= 30 -> Plan(7, 7, 1, 4, .18f, 0)
        level <= 50 -> Plan(8, 8, 2, 5, .20f, 1)
        level <= 75 -> Plan(9, 9, 3, 6, .20f, 1)
        level % 5 == 0 -> Plan(7, 7, 2, 5, .18f, 1)
        else -> Plan(10, 10, 4, 7, .22f, 1)
    }
    fun sizePlan(n: Int) = Plan(n, n, (n - 5).coerceIn(0, 4), when { n <= 5 -> 3; n <= 7 -> 4; n <= 8 -> 5; else -> 6 }, if (n <= 4) 0f else .14f + n * .007f, if (n >= 8) 1 else 0)

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): SumCrossState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed)
        var made: IntArray? = null
        while (made == null) made = make(p, rng)
        val a = made.toList(); val down = MutableList(a.size) { 0 }; val across = MutableList(a.size) { 0 }
        for (r in runs(p.w, p.h, a)) if (r.across) across[r.clue] = r.sum else down[r.clue] = r.sum
        return SumCrossState(level, p.grade, p.w, p.h, endless, a, down, across, done = done, points = points)
    }

    /** Which squares are to fill: blanks placed in pairs that mirror each other, then runs of one square or too long ones mended. */
    /** The best of several tries: about the planned share of squares, without big dead patches. */
    private fun layout(p: Plan, rng: Random): BooleanArray? {
        val inside = (p.w - 1) * (p.h - 1); val want = inside * (1f - p.blocks); var best: BooleanArray? = null; var bestScore = Float.MAX_VALUE
        repeat(24) {
            val o = layoutOnce(p, rng) ?: return@repeat
            var dead = 0; for (i in o.indices) { val x = i % p.w; val y = i / p.w; if (x == 0 || y == 0 || o[i]) continue; val n = listOf(i - 1, i + 1, i - p.w, i + p.w).count { j -> j in o.indices && (j % p.w == x || j / p.w == y) && (j % p.w == 0 || j / p.w == 0 || !o[j]) }; if (n >= 3) dead++ }
            val score = kotlin.math.abs(o.count { it } - want) + dead * 2.5f
            if (score < bestScore) { bestScore = score; best = o }
        }
        return best
    }
    private fun layoutOnce(p: Plan, rng: Random): BooleanArray? {
        val w = p.w; val h = p.h; val open = BooleanArray(w * h) { it % w != 0 && it / w != 0 }
        fun twin(i: Int) = (h - i / w) * w + (w - i % w)
        fun shut(i: Int) { open[i] = false; open[twin(i)] = false }
        val inside = (w - 1) * (h - 1)
        repeat((inside * p.blocks / 2).toInt()) { val i = (1 + rng.nextInt(h - 1)) * w + 1 + rng.nextInt(w - 1); shut(i) }
        fun runAt(i: Int, step: Int, @Suppress("UNUSED_PARAMETER") edge: (Int) -> Boolean): List<Int> { var a = i; while (a - step >= 0 && open[a - step]) a -= step; val out = ArrayList<Int>(); var b = a; while (b < open.size && open[b]) { out += b; b += step }; return out }
        for (pass in 0 until 40) {
            var changed = false
            for (i in open.indices) {
                if (!open[i]) continue
                val row = runAt(i, 1) { it % w == 1 }; val col = runAt(i, w) { it / w == 1 }
                if (row.size < 2 || col.size < 2) {
                    // A lone square first tries to join a closed neighbour in its line; only if none fits is it closed.
                    val near = (if (row.size < 2) listOf(i - 1, i + 1) else emptyList()) + (if (col.size < 2) listOf(i - w, i + w) else emptyList())
                    val j = near.filter { it in open.indices && !open[it] && it % w != 0 && it / w != 0 && twin(it) != i }.shuffled(rng).firstOrNull()
                    if (j != null && pass < 25 && rng.nextInt(4) != 0) { open[j] = true; open[twin(j)] = true } else shut(i)
                    changed = true; continue
                }
                for (run in listOf(row, col)) if (run.size > p.longest) {
                    // Cut the run where both parts keep at least two squares.
                    val cut = (2 until run.size - 2).shuffled(rng).firstOrNull() ?: 0
                    shut(run[cut]); changed = true; break
                }
            }
            if (!changed) break
        }
        val all = open.indices.filter { open[it] }; if (all.size < inside * .5f) return null
        val seen = hashSetOf(all[0]); val todo = ArrayDeque(listOf(all[0]))
        while (todo.isNotEmpty()) { val i = todo.removeFirst(); for (j in listOf(i - 1, i + 1, i - w, i + w)) if (j in open.indices && open[j] && (j / w == i / w || j % w == i % w) && seen.add(j)) todo += j }
        if (seen.size != all.size) return null
        for (i in all) { val row = runAt(i, 1) { it % w == 1 }; val col = runAt(i, w) { it / w == 1 }; if (row.size !in 2..p.longest || col.size !in 2..p.longest) return null }
        return open
    }

    /** Any filling with no number twice in a run. */
    private fun fill(w: Int, open: BooleanArray, rng: Random): IntArray? {
        val a = IntArray(open.size); val runs = runs(w, open.size / w, open.map { if (it) 1 else 0 }); val of = runsOf(open.size, runs)
        val order = open.indices.filter { open[it] }; var budget = 20000
        fun go(k: Int): Boolean {
            if (k == order.size) return true
            if (--budget < 0) return false
            val i = order[k]; var used = 0; for (r in of[i]) if (r >= 0) for (j in runs[r].cells) if (a[j] != 0) used = used or (1 shl (a[j] - 1))
            for (d in (1..9).shuffled(rng)) if (used shr (d - 1) and 1 == 0) { a[i] = d; if (go(k + 1)) return true }
            a[i] = 0; return false
        }
        return if (go(0)) a else null
    }

    /** Sums that only one set of numbers can make, for each length. */
    private fun single(len: Int) = (0..45).filter { combos(len, it).size == 1 }

    private fun make(p: Plan, rng: Random): IntArray? {
        val open = layout(p, rng) ?: return null
        val a = fill(p.w, open, rng) ?: return null
        for (fix in 0 until 60) {
            val runs = runs(p.w, p.h, a.toList()); val net = Net(a.size, runs)
            val d = settle(net, 0) ?: return null
            val stuck = d.indices.filter { d[it].countOneBits() > 1 }
            if (stuck.isEmpty()) return a
            if (p.skill >= 1 && stuck.size <= 16 && settle(net, 1)?.all { it.countOneBits() <= 1 } == true) return a
            // Where the sums leave room, a few runs get numbers that only one set can make.
            val picked = HashSet<Int>()
            for (i in stuck.shuffled(rng)) { if (picked.size >= 1 + stuck.size / 8) break; val mine = net.runsOf[i].filter { it >= 0 }; if (mine.any { it in picked }) continue; picked += mine.maxByOrNull { k -> runs[k].cells.count { d[it].countOneBits() > 1 } * 10 - runs[k].cells.size }!! }
            for (k in picked) if (!refill(runs[k], net, a, rng)) return null
        }
        return null
    }

    /** New numbers for [run]: a set that only one sum can mean if that fits, else any other numbers that fit. */
    private fun refill(run: Run, net: Net, a: IntArray, rng: Random): Boolean {
        val cs = run.cells; val ban = IntArray(cs.size) { k -> var m = 0; for (r in net.runsOf[cs[k]]) if (r >= 0 && net.runs[r] !== run && net.runs[r].cells !== cs) for (j in net.runs[r].cells) if (j !in cs) m = m or (1 shl (a[j] - 1)); m }
        fun place(set: Int): IntArray? {
            val v = IntArray(cs.size)
            fun go(k: Int, used: Int): Boolean { if (k == cs.size) return true; for (b in bitsOf(set and used.inv() and ban[k].inv()).shuffled(rng)) { v[k] = b + 1; if (go(k + 1, used or (1 shl b))) return true }; return false }
            return if (go(0, 0)) v else null
        }
        val now = cs.fold(0) { m, i -> m or (1 shl (a[i] - 1)) }
        for (sum in single(cs.size).shuffled(rng)) { val set = combos(cs.size, sum)[0]; if (set == now) continue; place(set)?.let { v -> for (k in cs.indices) a[cs[k]] = v[k]; return true } }
        for (set in (1 until 512).filter { it.countOneBits() == cs.size && it != now }.shuffled(rng).take(40)) place(set)?.let { v -> for (k in cs.indices) a[cs[k]] = v[k]; return true }
        return false
    }

    // ==================== SOLVING ====================

    internal class Net(size: Int, val runs: List<Run>) { val runsOf = runsOf(size, runs) }

    /** What each square of a run may still hold so that the run makes its sum with different numbers; null when it can't. */
    internal fun support(cs: IntArray, sum: Int, d: IntArray): IntArray? {
        val len = cs.size; val memo = ByteArray((len + 1) * 512); val sup = IntArray(len)
        fun good(j: Int, used: Int, acc: Int): Boolean {
            if (j == len) return acc == sum
            val key = j * 512 + used; if (memo[key].toInt() != 0) return memo[key].toInt() == 1
            var ok = false; var m = d[cs[j]] and used.inv() and 511
            while (m != 0) { val b = m and -m; m -= b; val dig = b.countTrailingZeroBits() + 1; if (acc + dig > sum) break; if (good(j + 1, used or b, acc + dig)) { ok = true; sup[j] = sup[j] or b } }
            memo[key] = if (ok) 1 else 2; return ok
        }
        return if (good(0, 0, 0)) sup else null
    }

    /** Narrows every run until nothing changes. False when a run can't be made. */
    internal fun narrow(net: Net, d: IntArray): Boolean {
        val todo = ArrayDeque(net.runs.indices.toList()); val queued = BooleanArray(net.runs.size) { true }
        while (todo.isNotEmpty()) {
            val k = todo.removeFirst(); queued[k] = false; val r = net.runs[k]
            val sup = support(r.cells, r.sum, d) ?: return false
            for (j in r.cells.indices) { val i = r.cells[j]; if (sup[j] != d[i]) { d[i] = sup[j]; if (d[i] == 0) return false; for (o in net.runsOf[i]) if (o >= 0 && !queued[o]) { queued[o] = true; todo += o } } }
        }
        return true
    }

    /** What each square may hold once the sums (and, at skill 1, trying numbers) have done all they can. Null on a contradiction. */
    private fun settle(net: Net, skill: Int): IntArray? {
        val d = IntArray(net.runsOf.size) { if (net.runsOf[it][0] >= 0) 511 else 0 }
        while (true) { if (!narrow(net, d)) return null; if (skill < 1 || d.none { it.countOneBits() > 1 } || trial(net, d) == null) return d }
    }
    /** Hardest step needed (0 sums only, 1 trying a number to a dead end), or -1 when the solver can't finish. */
    private fun solve(net: Net, skill: Int): Pair<Int, Int> {
        if (settle(net, 0)?.all { it.countOneBits() <= 1 } == true) return 0 to -1
        return if (skill >= 1 && settle(net, 1)?.all { it.countOneBits() <= 1 } == true) 1 to -1 else -1 to -1
    }
    private fun trial(net: Net, d: IntArray): Pair<Int, Int>? {
        for (i in d.indices) {
            if (d[i].countOneBits() != 2) continue
            for (b in bitsOf(d[i])) { val t = d.copyOf(); t[i] = 1 shl b; if (!narrow(net, t)) { d[i] = d[i] and (1 shl b).inv(); return i to b + 1 } }
        }
        return null
    }

    /** For tests: how many fillings the sums allow (at most 2). */
    fun answers(s: SumCrossState): Int { val net = Net(s.answer.size, runs(s)); return countAnswers(IntArray(s.answer.size) { if (s.open(it)) 511 else 1 }, 2) { d -> val e = IntArray(d.size) { if (s.open(it)) d[it] else 0 }; val ok = narrow(net, e); for (i in d.indices) if (s.open(i)) d[i] = e[i]; ok } }
    /** For tests: the hardest step the solver needs. */
    fun hardest(s: SumCrossState) = solve(Net(s.answer.size, runs(s)), 1).first

    // ==================== PLAYING ====================

    fun value(cell: Int) = cell and 15
    fun notes(cell: Int) = cell shr 4
    fun toFill(s: SumCrossState) = s.answer.count { it != 0 }
    fun filled(s: SumCrossState) = s.cells.indices.count { s.open(it) && value(s.cells[it]) != 0 }
    fun won(s: SumCrossState) = s.cells.indices.all { !s.open(it) || value(s.cells[it]) == s.answer[it] }
    fun full(s: SumCrossState) = s.cells.indices.all { !s.open(it) || value(s.cells[it]) != 0 }
    fun wrong(s: SumCrossState, i: Int) = s.open(i) && value(s.cells[i]).let { it != 0 && it != s.answer[i] }
    fun stars(s: SumCrossState) = when { s.hints + s.slips <= 1 -> 3; s.hints + s.slips <= 5 -> 2; else -> 1 }
    fun score(s: SumCrossState) = (toFill(s) * 6 + s.grade * 60 + 40 - (s.hints + s.slips) * 10).coerceAtLeast(50)

    /** Squares whose number is twice in one of their runs. */
    fun clashes(s: SumCrossState, runs: List<Run> = runs(s)): Set<Int> = buildSet { for (r in runs) for (i in r.cells) { val v = value(s.cells[i]); if (v != 0 && r.cells.any { it != i && value(s.cells[it]) == v }) add(i) } }
    /** 1 when a run is full and makes its sum with different numbers, -1 when full and it doesn't, 0 while it has room. */
    fun runDone(s: SumCrossState, r: Run): Int { val v = r.cells.map { value(s.cells[it]) }; if (v.any { it == 0 }) return 0; return if (v.sum() == r.sum && v.toSet().size == v.size) 1 else -1 }

    private fun SumCrossState.play(changes: Map<Int, Int>): SumCrossState = log.move(cells, changes).let { (c, l) -> copy(cells = c, log = l) }
    private fun mates(s: SumCrossState, i: Int, runs: List<Run>) = runs.filter { i in it.cells }.flatMap { it.cells.toList() }.filter { it != i }

    fun put(s: SumCrossState, i: Int, v: Int, tidy: Boolean, runs: List<Run> = runs(s)): SumCrossState {
        if (!s.open(i)) return s
        if (value(s.cells[i]) == v) return s.play(mapOf(i to 0))
        val bit = 1 shl (v + 3); val changes = HashMap<Int, Int>(); changes[i] = v
        if (tidy) for (q in mates(s, i, runs)) if (value(s.cells[q]) == 0 && s.cells[q] and bit != 0) changes[q] = s.cells[q] and bit.inv()
        return s.play(changes).let { if (v != s.answer[i]) it.copy(slips = it.slips + 1) else it }
    }
    fun note(s: SumCrossState, i: Int, v: Int): SumCrossState = if (!s.open(i) || value(s.cells[i]) != 0) s else s.play(mapOf(i to (s.cells[i] xor (1 shl (v + 3)))))
    fun wipe(s: SumCrossState, i: Int): SumCrossState = if (!s.open(i)) s else s.play(mapOf(i to 0))
    fun undo(s: SumCrossState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: SumCrossState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s

    /** What each square may hold given the numbers written in its runs and what hints ruled out. Filled squares hold their number. */
    private fun open(s: SumCrossState, runs: List<Run>): IntArray {
        val d = IntArray(s.cells.size) { i -> if (!s.open(i)) 0 else value(s.cells[i]).let { v -> if (v != 0) 1 shl (v - 1) else 511 and s.ruled[i].inv() } }
        for (r in runs) { var used = 0; for (i in r.cells) value(s.cells[i]).let { if (it != 0) used = used or (1 shl (it - 1)) }; for (i in r.cells) if (value(s.cells[i]) == 0) d[i] = d[i] and used.inv() }
        return d
    }
    /** Every note that still fits its two runs, in one step. */
    fun allNotes(s: SumCrossState): SumCrossState {
        val runs = runs(s); val d = open(s, runs)
        for (r in runs) support(r.cells, r.sum, d)?.let { sup -> for (j in r.cells.indices) d[r.cells[j]] = d[r.cells[j]] and sup[j] }
        return s.play(d.indices.filter { s.open(it) && value(s.cells[it]) == 0 }.associateWith { d[it] shl 4 })
    }

    private fun said(list: List<Int>) = if (list.size < 2) list.joinToString() else list.dropLast(1).joinToString(", ") + " and " + list.last()
    fun runName(r: Run) = "${r.sum} in ${r.cells.size}"
    private fun way(r: Run) = if (r.across) "across" else "down"

    /** The easiest next step and why it is right. Null only when the board is full and right. */
    fun hint(s: SumCrossState): LogicHint? {
        val runs = runs(s); val of = runsOf(s.cells.size, runs)
        s.cells.indices.firstOrNull { wrong(s, it) }?.let { return LogicHint("The ${value(s.cells[it])} here is not right. Take it out and look again.", setOf(it), wrong = true) }
        if (full(s)) return null
        val v = IntArray(s.cells.size) { if (s.open(it)) value(s.cells[it]) else 0 }
        for (r in runs) { val free = r.cells.filter { v[it] == 0 }; if (free.size == 1) { val i = free[0]; val got = r.cells.sumOf { v[it] }; return LogicHint("This ${way(r)} run must make ${r.sum}, and the others already make $got. So this square is ${s.answer[i]}.", setOf(i), r.cells.toSet() - i + r.clue, s.answer[i]) } }
        val d = open(s, runs)
        for (i in d.indices) if (v[i] == 0 && s.open(i) && d[i].countOneBits() == 1) { val n = d[i].countTrailingZeroBits() + 1; return LogicHint("Only $n is left for this square. Its runs already use or rule out the others.", setOf(i), mates(s, i, runs).filter { v[it] != 0 }.toSet(), n) }
        val sup = runs.map { r -> support(r.cells, r.sum, d) ?: IntArray(r.cells.size) { 511 } }
        fun from(k: Int, i: Int) = sup[k][runs[k].cells.indexOf(i)]
        // A square that one run alone settles.
        for (k in runs.indices) for ((j, i) in runs[k].cells.withIndex()) if (v[i] == 0 && sup[k][j].countOneBits() == 1 && d[i] != sup[k][j]) {
            val n = sup[k][j].countTrailingZeroBits() + 1; val r = runs[k]
            val sets = combos(r.cells.size, r.sum).filter { c -> r.cells.all { q -> v[q] == 0 || c shr (v[q] - 1) and 1 != 0 } }
            val words = if (sets.size == 1 && r.cells.all { v[it] == 0 }) "Only ${said(bitsOf(sets[0]).map { it + 1 })} make ${runName(r)}, and the crossing runs leave $n for this square." else "To make ${runName(r)} ${way(r)} with what is there, this square can only be $n."
            return LogicHint(words, setOf(i), r.cells.toSet() - i + r.clue, n)
        }
        // A square where its two runs agree on only one number.
        for (i in s.cells.indices) {
            if (v[i] == 0 && of[i].all { it >= 0 }) {
                val a = from(of[i][0], i); val b = from(of[i][1], i); val both = a and b and d[i]
                if (both.countOneBits() == 1) { val n = both.countTrailingZeroBits() + 1; val ra = runs[of[i][0]]; val rb = runs[of[i][1]]
                    return LogicHint("Across ${runName(ra)} allows ${said(bitsOf(a and d[i]).map { it + 1 })} here, down ${runName(rb)} allows ${said(bitsOf(b and d[i]).map { it + 1 })}. Only $n fits both.", setOf(i), (ra.cells.toSet() + rb.cells.toSet() + ra.clue + rb.clue) - i, n) }
            }
        }
        // A number a run must have that only one square can take.
        for ((k, r) in runs.withIndex()) {
            val sets = combos(r.cells.size, r.sum).filter { c -> r.cells.all { q -> d[q] and c != 0 } && r.cells.all { q -> v[q] == 0 || c shr (v[q] - 1) and 1 != 0 } }; if (sets.isEmpty()) continue
            val need = sets.fold(511) { m, c -> m and c }
            for (b in bitsOf(need)) { if (r.cells.any { v[it] == b + 1 }) continue; val at = r.cells.filterIndexed { j, q -> v[q] == 0 && sup[k][j] shr b and 1 != 0 }; if (at.size == 1) return LogicHint("Every way to make ${runName(r)} uses ${b + 1}, and only this square of the run can take it.", setOf(at[0]), r.cells.toSet() - at[0] + r.clue, b + 1) }
        }
        // Numbers a run rules out.
        for ((k, r) in runs.withIndex()) {
            val strike = r.cells.withIndex().filter { (j, q) -> v[q] == 0 && d[q] and sup[k][j].inv() != 0 }.associate { (j, q) -> q to (d[q] and sup[k][j].inv()) }
            if (strike.isNotEmpty()) { val gone = bitsOf(strike.values.fold(0) { m, x -> m or x }).map { it + 1 }; return LogicHint("No way to make ${runName(r)} ${way(r)} puts ${said(gone)} ${if (strike.size == 1) "in this square" else "in these squares"}, so ${if (gone.size == 1) "it is" else "they are"} ruled out.", strike.keys, r.cells.toSet() - strike.keys + r.clue, strike = strike) }
        }
        // Trying a number that leads nowhere.
        val net = Net(s.cells.size, runs); val work = d.copyOf()
        for (i in work.indices) if (v[i] == 0 && work[i].countOneBits() == 2) for (b in bitsOf(work[i])) {
            val t = work.copyOf(); t[i] = 1 shl b
            if (!narrow(net, t)) { val n = bitsOf(work[i]).first { it != b } + 1; return LogicHint("If this square were ${b + 1}, a run nearby could no longer make its sum. So it must be $n.", setOf(i), mates(s, i, runs).toSet(), n) }
        }
        val i = s.cells.indices.first { s.open(it) && v[it] == 0 }; return LogicHint("This one is hard to see. The answer here is ${s.answer[i]}.", setOf(i), put = s.answer[i])
    }

    fun follow(s: SumCrossState, h: LogicHint, tidy: Boolean): SumCrossState = when {
        h.wrong -> s.play(h.at.associateWith { 0 })
        h.put != 0 -> put(s, h.at.first(), h.put, tidy)
        else -> s.copy(ruled = s.ruled.mapIndexed { i, m -> m or (h.strike[i] ?: 0) }).play(h.strike.filterKeys { value(s.cells[it]) == 0 && notes(s.cells[it]) != 0 }.mapValues { (i, m) -> s.cells[i] and (m shl 4).inv() })
    }
}
