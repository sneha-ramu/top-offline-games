package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Star Battle: an [n] by [n] sky cut into n coloured regions. Place [k] stars in every row, every column and every region;
 * two stars never touch, not even at a corner. [answer] lists the star squares. [cells] is the player's sky: 0 open, 1 dot, 2 star.
 */
@Serializable
data class StarBattleState(
    val level: Int, val grade: Int, val n: Int, val k: Int, val endless: Boolean, val regions: List<Int>, val answer: List<Int>,
    val cells: List<Int> = List(n * n) { 0 }, val log: GridLog = GridLog(), val hints: Int = 0, val hardest: Int = 0, val done: Int = 0, val points: Int = 0
) { companion object { const val OPEN = 0; const val DOT = 1; const val STAR = 2 } }

object StarBattle {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    val Names = listOf("rose", "blue", "gold", "green", "violet", "amber", "teal", "coral", "silver", "plum")

    /** Rows, columns and regions, each a group that needs [k] stars. Kind 0 row, 1 column, 2 region. */
    class Sky(val n: Int, val k: Int, val regions: List<Int>) {
        val size = n * n
        val lines: List<IntArray> = (0 until n).map { r -> IntArray(n) { r * n + it } } + (0 until n).map { c -> IntArray(n) { it * n + c } } + (0 until n).map { g -> (0 until size).filter { regions[it] == g }.toIntArray() }
        val linesOf: Array<IntArray> = Array(size) { i -> intArrayOf(i / n, n + i % n, 2 * n + regions[i]) }
        val around: Array<IntArray> = Array(size) { i -> val x = i % n; val y = i / n; buildList { for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && x + dx in 0 until n && y + dy in 0 until n) add((y + dy) * n + x + dx) }.toIntArray() }
        fun kind(l: Int) = l / n
        fun name(l: Int) = when (l / n) { 0 -> "row ${l % n + 1}"; 1 -> "column ${l % n + 1}"; else -> "the ${Names[l % n]} region" }
        fun touch(a: Int, b: Int) = abs(a % n - b % n) <= 1 && abs(a / n - b / n) <= 1
    }

    // ==================== SOLVING ====================
    // s[i]: 0 not known, 1 no star, 2 star.

    /** Most stars that fit in [free] without touching (enough to tell 0, 1 and 2 apart). */
    private fun room(sky: Sky, free: List<Int>, need: Int): Int {
        if (free.isEmpty()) return 0; if (need <= 1) return 1
        for (a in free.indices) for (b in a + 1 until free.size) if (!sky.touch(free[a], free[b])) return 2
        return 1
    }
    private fun lineState(sky: Sky, s: IntArray, l: Int): Pair<Int, List<Int>> { var stars = 0; val free = ArrayList<Int>(); for (i in sky.lines[l]) { if (s[i] == 2) stars++ else if (s[i] == 0) free += i }; return stars to free }

    /** Neighbours of stars and lines that are full, then lines with just enough room. False on a clash. */
    private fun basic(sky: Sky, s: IntArray): Boolean {
        var changed = true
        fun set(i: Int, v: Int): Boolean { if (s[i] == v) return true; if (s[i] != 0) return false; s[i] = v; changed = true; return true }
        while (changed) {
            changed = false
            for (i in 0 until sky.size) if (s[i] == 2) for (j in sky.around[i]) if (!set(j, 1)) return false
            for (l in sky.lines.indices) {
                val (stars, free) = lineState(sky, s, l); val need = sky.k - stars
                if (need < 0) return false
                if (need == 0) { for (i in free) if (!set(i, 1)) return false; continue }
                if (room(sky, free, need) < need) return false
                if (free.size == need) for (i in free) if (!set(i, 2)) return false
                // Two stars wanted in a short run: the end squares of three in a row must both hold one.
                if (need == 2 && free.size == 3 && sky.touch(free[0], free[1]) && sky.touch(free[1], free[2]) && !sky.touch(free[0], free[2])) { if (!set(free[0], 2) || !set(free[2], 2)) return false }
            }
        }
        return true
    }
    /** A square whose star would leave some line without room. */
    private fun ahead(sky: Sky, s: IntArray): Pair<Int, Int>? {
        for (i in 0 until sky.size) if (s[i] == 0) { val t = s.copyOf(); t[i] = 2; for (j in sky.around[i]) if (t[j] == 0) t[j] = 1
            for (l in sky.lines.indices) { val (stars, free) = lineState(sky, t, l); val need = sky.k - stars; if (need < 0 || room(sky, free, need) < need) return i to l } }
        return null
    }
    /** m lines of one kind that lie wholly inside m lines of another: those take all their stars, so the rest of them is empty. */
    private fun groups(sky: Sky, s: IntArray, most: Int): Triple<List<Int>, List<Int>, Set<Int>>? {
        val n = sky.n
        for (a in 0..2) for (b in 0..2) { if (a == b || a != 2 && b != 2) continue
            val open = (0 until n).map { a * n + it }.filter { l -> lineState(sky, s, l).let { sky.k - it.first > 0 } }
            val cover = open.associateWith { l -> sky.lines[l].filter { s[it] == 0 }.map { sky.linesOf[it][b] }.toSet() }
            fun pick(from: Int, taken: List<Int>, union: Set<Int>): Triple<List<Int>, List<Int>, Set<Int>>? {
                if (taken.isNotEmpty() && union.size == taken.size) {
                    val need = taken.sumOf { sky.k - lineState(sky, s, it).first }; val got = union.sumOf { sky.k - lineState(sky, s, it).first }
                    if (need == got) { val inside = taken.flatMap { sky.lines[it].toList() }.toSet(); val out = union.flatMap { sky.lines[it].toList() }.filter { s[it] == 0 && it !in inside }.toSet(); if (out.isNotEmpty()) return Triple(taken, union.toList(), out) }
                }
                if (taken.size >= most) return null
                for (x in from until open.size) { val u = union + cover.getValue(open[x]); if (u.size <= most) pick(x + 1, taken + open[x], u)?.let { return it } }
                return null
            }
            pick(0, emptyList(), emptySet())?.let { return it }
        }
        return null
    }

    /** Solves as far as [skill] allows: 0 counting, 1 one star ahead, 2 groups of lines, 3 a guess ahead. False on a clash. */
    fun settle(sky: Sky, s: IntArray, skill: Int): Boolean {
        while (true) {
            if (!basic(sky, s)) return false
            if (skill >= 1) { val a = ahead(sky, s); if (a != null) { s[a.first] = 1; continue } }
            if (skill >= 2) { val g = groups(sky, s, if (sky.n > 8) 3 else 2); if (g != null) { for (i in g.third) s[i] = 1; continue } }
            if (skill >= 3 && trial(sky, s)) continue
            return true
        }
    }
    private fun trial(sky: Sky, s: IntArray): Boolean {
        for (i in 0 until sky.size) if (s[i] == 0) for (v in listOf(2, 1)) { val t = s.copyOf(); t[i] = v; if (!settle(sky, t, 2)) { s[i] = 3 - v; return true } }
        return false
    }
    fun hardest(sky: Sky): Int { for (k in 0..3) { val s = IntArray(sky.size); if (settle(sky, s, k) && s.all { it != 0 }) return k }; return -1 }

    /** Up to [limit] answers, by plain search row by row. */
    fun answers(sky: Sky, limit: Int = 2): List<Set<Int>> {
        val out = ArrayList<Set<Int>>(); val s = IntArray(sky.size)
        fun go(d: IntArray) {
            if (out.size >= limit || !basic(sky, d)) return
            val l = sky.lines.indices.filter { lineState(sky, d, it).let { (st, f) -> sky.k - st > 0 && f.isNotEmpty() } }.minByOrNull { lineState(sky, d, it).second.size }
            if (l == null) { if (d.all { it != 0 }) out += (0 until sky.size).filter { d[it] == 2 }.toSet(); return }
            val i = lineState(sky, d, l).second.first()
            for (v in listOf(2, 1)) { val e = d.copyOf(); e[i] = v; go(e) }
        }
        go(s); return out
    }

    // ==================== MAKING ====================

    private fun place(n: Int, k: Int, rng: Random): IntArray? {
        // k stars in each row and column, none touching: rows one by one with a little search.
        val cols = IntArray(n); val rows = Array(n) { IntArray(0) }
        fun go(y: Int): Boolean {
            if (y == n) return cols.all { it == k }
            val opts = ArrayList<IntArray>()
            if (k == 1) for (x in 0 until n) opts += intArrayOf(x) else for (a in 0 until n) for (b in a + 2 until n) opts += intArrayOf(a, b)
            opts.shuffle(rng)
            for (o in opts) {
                if (o.any { cols[it] >= k }) continue
                if (y > 0 && o.any { x -> rows[y - 1].any { abs(it - x) <= 1 } }) continue
                // Each column still needs its stars in the rows left, never two in neighbouring rows.
                rows[y] = o; o.forEach { cols[it]++ }
                val rest = n - y - 1
                if ((0 until n).all { c -> k - cols[c] <= (if (c in o) rest / 2 else (rest + 1) / 2) } && go(y + 1)) return true
                o.forEach { cols[it]-- }
            }
            return false
        }
        return if (go(0)) (0 until n).flatMap { y -> rows[y].map { y * n + it } }.toIntArray() else null
    }
    private fun near(n: Int, i: Int) = buildList { val x = i % n; val y = i / n; if (x > 0) add(i - 1); if (x < n - 1) add(i + 1); if (y > 0) add(i - n); if (y < n - 1) add(i + n) }
    private fun joined(n: Int, r: IntArray, c: Int, without: Int = -1): Boolean {
        val all = r.indices.filter { r[it] == c && it != without }; if (all.isEmpty()) return false
        val seen = hashSetOf(all[0]); val todo = ArrayDeque(listOf(all[0])); while (todo.isNotEmpty()) for (j in near(n, todo.removeFirst())) if (j != without && r[j] == c && seen.add(j)) todo.add(j)
        return seen.size == all.size
    }
    /** Regions grown from the stars, k stars to a region. */
    private fun grow(n: Int, k: Int, stars: IntArray, rng: Random): IntArray? {
        val r = IntArray(n * n) { -1 }
        // Pair up close stars when there are two to a region.
        val owner = IntArray(stars.size) { -1 }
        if (k == 1) for (j in stars.indices) owner[j] = j else {
            var id = 0; val left = stars.indices.toMutableList().shuffled(rng).toMutableList()
            while (left.isNotEmpty()) { val a = left.removeAt(0); val b = left.minByOrNull { val p = stars[it]; abs(p % n - stars[a] % n) + abs(p / n - stars[a] / n) + rng.nextFloat() * 2f } ?: return null; left.remove(b); owner[a] = id; owner[b] = id; id++ }
        }
        stars.forEachIndexed { j, i -> r[i] = owner[j] }
        // Join each pair with a short path first, so the patch stays in one piece as it grows.
        if (k > 1) for (id in 0 until stars.size / 2) {
            val two = stars.indices.filter { owner[it] == id }.map { stars[it] }; val from = two[0]; val to = two[1]
            val back = IntArray(n * n) { -2 }; back[from] = -1; val todo = ArrayDeque(listOf(from))
            while (todo.isNotEmpty() && back[to] == -2) { val i = todo.removeFirst(); for (j in near(n, i).shuffled(rng)) if (back[j] == -2 && (r[j] < 0 || j == to)) { back[j] = i; todo += j } }
            if (back[to] == -2) return null
            var c = back[to]; while (c != from) { r[c] = id; c = back[c] }
        }
        val pull = FloatArray(n) { .15f + rng.nextFloat() * rng.nextFloat() }
        var left = r.count { it < 0 }; var guard = 0
        while (left > 0 && guard++ < n * n * 40) {
            val c = (0 until n).let { all -> var t = rng.nextFloat() * all.sumOf { pull[it].toDouble() }.toFloat(); all.firstOrNull { t -= pull[it]; t <= 0f } ?: all.last() }
            val edge = (0 until n * n).filter { r[it] < 0 && near(n, it).any { j -> r[j] == c } }; if (edge.isEmpty()) continue
            r[edge[rng.nextInt(edge.size)]] = c; left--
        }
        if (left > 0) return null
        return if ((0 until n).all { joined(n, r, it) }) r else null
    }

    class Plan(val n: Int, val k: Int, val grade: Int, val skill: Int)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(5, 1, 0, 0)
        level <= 8 -> Plan(6, 1, 0, 1)
        level <= 15 -> Plan(7, 1, 1, 2)
        level <= 24 -> Plan(8, 1, 1, 2)
        level % 5 == 0 && level < 60 -> Plan(9, 1, 2, 3)
        level <= 40 -> Plan(8, 2, 2, 2)
        level <= 65 -> Plan(9, 2, 3, 3)
        else -> Plan(10, 2, 4, 3)
    }
    fun sizePlan(choice: Int) = when (choice) { 0 -> Plan(5, 1, 0, 1); 1 -> Plan(7, 1, 1, 2); 2 -> Plan(9, 1, 2, 3); 3 -> Plan(8, 2, 2, 3); 4 -> Plan(9, 2, 3, 3); else -> Plan(10, 2, 4, 3) }

    fun new(level: Int, seed: Int, endless: Boolean = false, choice: Int = -1, done: Int = 0, points: Int = 0): StarBattleState {
        val p = if (choice >= 0) sizePlan(choice) else plan(level); val rng = Random(seed); val n = p.n; var best: StarBattleState? = null
        for (turn in 0 until 300) {
            val stars = place(n, p.k, rng) ?: continue; val r = grow(n, p.k, stars, rng) ?: continue; val want = stars.toSet()
            // Border squares change region until no second answer is left.
            var ok = false
            for (fix in 0 until 36) {
                val other = answers(Sky(n, p.k, r.toList()), 2).firstOrNull { it != want }
                if (other == null) { ok = true; break }
                val moves = (other - want).flatMap { listOf(it) + near(n, it) }.filter { i -> i !in want && near(n, i).any { r[it] != r[i] } && joined(n, r, r[i], i) }.shuffled(rng)
                val i = moves.firstOrNull() ?: break
                r[i] = near(n, i).map { r[it] }.filter { it != r[i] }.let { it[rng.nextInt(it.size)] }
            }
            if (!ok) continue
            val sky = Sky(n, p.k, r.toList()); val h = hardest(sky); if (h < 0) continue
            val s = StarBattleState(level, p.grade, n, p.k, endless, r.toList(), stars.sorted(), hardest = h, done = done, points = points)
            if (h >= p.skill || turn > 3 && h >= p.skill - 1 || turn > 30) return s
            if (best == null || h > best.hardest) best = s
        }
        return best ?: new(level, seed + 1, endless, choice, done, points)
    }

    // ==================== PLAYING ====================

    fun sky(s: StarBattleState) = Sky(s.n, s.k, s.regions)
    fun stars(s: StarBattleState) = s.cells.indices.filter { s.cells[it] == StarBattleState.STAR }
    fun won(s: StarBattleState) = stars(s).toSet() == s.answer.toSet()
    fun rating(s: StarBattleState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: StarBattleState) = (s.n * s.n * 4 * s.k + s.grade * 60 - s.hints * 12).coerceAtLeast(40)
    /** Squares a star rules out: its neighbours and the rest of every line it fills. */
    fun ruled(s: StarBattleState): Set<Int> {
        val sky = sky(s); val st = stars(s); val out = HashSet<Int>()
        for (i in st) out += sky.around[i].toList()
        for (l in sky.lines.indices) if (sky.lines[l].count { s.cells[it] == StarBattleState.STAR } >= s.k) out += sky.lines[l].filter { s.cells[it] != StarBattleState.STAR }
        return out - st.toSet()
    }
    /** Stars that touch, and lines with too many. */
    fun clashes(s: StarBattleState): Set<Int> {
        val sky = sky(s); val st = stars(s); val out = HashSet<Int>()
        for (a in st) for (b in st) if (a < b && sky.touch(a, b)) { out += a; out += b }
        for (l in sky.lines.indices) { val on = sky.lines[l].filter { s.cells[it] == StarBattleState.STAR }; if (on.size > s.k) out += on }
        return out
    }
    fun set(s: StarBattleState, changes: Map<Int, Int>): StarBattleState { val (c, l) = s.log.move(s.cells, changes); return if (c === s.cells) s else s.copy(cells = c, log = l) }
    fun clear(s: StarBattleState) = set(s, s.cells.indices.filter { s.cells[it] != 0 }.associateWith { 0 })
    fun undo(s: StarBattleState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: StarBattleState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s

    // ==================== HINTS ====================

    private fun said(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " and " + l.last()
    /** Lines of one kind named together: "rows 2 and 3", "the gold and teal regions". */
    private fun group(sky: Sky, ls: List<Int>): String { val n = sky.n; val many = ls.size > 1
        return when (sky.kind(ls[0])) { 0 -> (if (many) "rows " else "row ") + said(ls.map { "${it % n + 1}" }); 1 -> (if (many) "columns " else "column ") + said(ls.map { "${it % n + 1}" }); else -> "the " + said(ls.map { Names[it % n] }) + if (many) " regions" else " region" } }

    fun hint(s: StarBattleState, auto: Boolean = true): LogicHint? {
        if (won(s)) return null
        val sky = sky(s); val want = s.answer.toSet()
        s.cells.indices.firstOrNull { s.cells[it] == StarBattleState.STAR && it !in want }?.let { return LogicHint("This star can't stand here. Take it away first.", setOf(it), put = StarBattleState.OPEN, wrong = true) }
        s.cells.indices.firstOrNull { s.cells[it] == StarBattleState.DOT && it in want }?.let { return LogicHint("This square is dotted as empty, but it holds a star. Clear the dot.", setOf(it), put = StarBattleState.OPEN, wrong = true) }
        val ruled = if (auto) ruled(s) else emptySet()
        val st = IntArray(sky.size) { when { s.cells[it] == StarBattleState.STAR -> 2; s.cells[it] == StarBattleState.DOT || it in ruled -> 1; else -> 0 } }
        return step(sky, st)?.let { LogicHint(it.words, it.at, it.because, if (it.put == 2) StarBattleState.STAR else StarBattleState.DOT) }
            ?: s.answer.firstOrNull { s.cells[it] != StarBattleState.STAR }?.let { LogicHint("This one is hard to see: a star goes here.", setOf(it), put = StarBattleState.STAR) }
    }

    class Step(val skill: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int)

    fun step(sky: Sky, s: IntArray): Step? {
        val k = sky.k
        for (i in 0 until sky.size) if (s[i] == 2) { val open = sky.around[i].filter { s[it] == 0 }; if (open.isNotEmpty()) return Step(0, "Stars never touch, not even at a corner, so the squares around this star stay empty.", open.toSet(), setOf(i), 1) }
        for (l in sky.lines.indices) { val (stars, free) = lineState(sky, s, l); if (stars >= k && free.isNotEmpty()) return Step(0, "${sky.name(l).replaceFirstChar { it.uppercase() }} has ${if (k == 1) "its star" else "both its stars"}, so the rest of it stays empty.", free.toSet(), sky.lines[l].filter { s[it] == 2 }.toSet(), 1) }
        for (l in sky.lines.indices) { val (stars, free) = lineState(sky, s, l); val need = k - stars
            if (need > 0 && free.size == need) return Step(0, if (need == 1) "Only one square of ${sky.name(l)} is still free, so its star goes there." else "Only two squares of ${sky.name(l)} are still free, so both hold a star.", free.toSet(), sky.lines[l].toSet(), 2)
            if (need == 2 && free.size == 3 && sky.touch(free[0], free[1]) && sky.touch(free[1], free[2]) && !sky.touch(free[0], free[2])) return Step(0, "${sky.name(l).replaceFirstChar { it.uppercase() }} needs two stars in three squares in a line, so they go at both ends.", setOf(free[0], free[2]), sky.lines[l].toSet(), 2) }
        ahead(sky, s)?.let { (i, l) ->
            val out = (0 until sky.size).filter { j -> s[j] == 0 && run { val t = s.copyOf(); t[j] = 2; for (q in sky.around[j]) if (t[q] == 0) t[q] = 1; lineState(sky, t, l).let { (st, f) -> k - st < 0 || room(sky, f, k - st) < k - st } } }.toSet()
            return Step(1, "A star ${if (out.size == 1) "here" else "on these squares"} would leave no room for ${if (k == 1) "the star" else "the stars"} of ${sky.name(l)}.", out.ifEmpty { setOf(i) }, sky.lines[l].filter { s[it] == 0 }.toSet(), 1)
        }
        groups(sky, s, if (sky.n > 8) 3 else 2)?.let { (inside, outer, out) ->
            val a = group(sky, inside).replaceFirstChar { it.uppercase() }; val b = group(sky, outer); val them = if (outer.size == 1) "it" else "them"
            return Step(2, "$a can only put stars in $b, and fill $them. So the rest stays empty.", out, inside.flatMap { l -> sky.lines[l].filter { s[it] == 0 } }.toSet(), 1)
        }
        for (i in 0 until sky.size) if (s[i] == 0) for (v in listOf(2, 1)) {
            val t = s.copyOf(); t[i] = v
            if (!settle(sky, t, 2)) {
                val chain = (0 until sky.size).filter { it != i && s[it] == 0 && t[it] == 2 }.take(6).toSet()
                return Step(3, if (v == 2) "Suppose a star stood here: the stars it forces soon clash. So this square stays empty." else "Suppose this square stayed empty: the stars that forces soon clash. So a star goes here.", setOf(i), chain, 3 - v)
            }
        }
        return null
    }

    fun follow(s: StarBattleState, h: LogicHint): StarBattleState = set(s, h.at.associateWith { if (h.wrong) StarBattleState.OPEN else h.put })
}
