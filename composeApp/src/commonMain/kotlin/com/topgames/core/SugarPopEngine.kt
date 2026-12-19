package com.topgames.core

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Sugar Pop (#001): pure match-3 rules with no UI, so levels can be bot-tested for fairness. */
@Serializable
data class SugarCandy(val uid: Long, val type: Int, val special: Int = 0)

enum class SugarGoal { SCORE, COLLECT, JELLY }

data class SugarLevel(
    val level: Int,
    val goal: SugarGoal,
    val colors: Int,
    val moves: Int,
    val targetScore: Int = 0,
    val jelly: Set<Int> = emptySet(),
    val orders: Map<Int, Int> = emptyMap()
)

/** Everything needed to continue a level exactly where it was left. */
@Serializable
data class SugarPopState(
    val level: Int,
    val board: List<SugarCandy>,
    val jelly: Set<Int>,
    val ordersLeft: Map<Int, Int>,
    val score: Int = 0,
    val movesLeft: Int,
    val hammers: Int = 2,
    val shuffles: Int = 2,
    val rngSeed: Int,
    val nextUid: Long,
    /** No goal and no move limit: it goes on for as long as the player likes. */
    val endless: Boolean = false
)

/** One beat of the chain reaction: what popped, which blasts fired, and where everything fell to. */
data class SugarStep(
    val before: List<SugarCandy>,
    val popped: Set<Int>,
    val rowBlasts: Set<Int>,
    val colBlasts: Set<Int>,
    val bombs: Set<Int>,
    val created: Set<Int>,
    val points: Int,
    val chain: Int,
    val after: List<SugarCandy>,
    /** uid -> row it fell from (negative = entered from above the board). */
    val fallFrom: Map<Long, Int>,
    val jellyAfter: Set<Int>,
    val ordersAfter: Map<Int, Int>
)

data class SugarMove(val steps: List<SugarStep>, val end: SugarPopState, val reshuffled: Boolean)

object SugarPopEngine {
    const val ROWS = 8
    const val COLS = 7
    const val CELLS = ROWS * COLS

    const val NORMAL = 0
    const val ROW = 1
    const val COL = 2
    const val BOMB = 3
    const val RAINBOW = 4
    private const val RAINBOW_TYPE = 100

    fun rowOf(i: Int) = i / COLS
    fun colOf(i: Int) = i % COLS
    fun idx(r: Int, c: Int) = r * COLS + c
    fun adjacent(a: Int, b: Int): Boolean =
        a in 0 until CELLS && b in 0 until CELLS &&
            kotlin.math.abs(rowOf(a) - rowOf(b)) + kotlin.math.abs(colOf(a) - colOf(b)) == 1

    // ---------- Levels ----------
    fun levelFor(level: Int): SugarLevel {
        val lv = level.coerceAtLeast(1)
        val tier = InfiniteLevelDifficulty.tierFor(lv)
        val colors = if (lv <= 6) 5 else 6
        val ramp = (lv - 1).coerceAtMost(40)
        // Every fifth level is a breather so the climb never feels relentless.
        val breather = if (lv % 5 == 0) 2 else 0
        val moves = when (tier) {
            DifficultyTier.EASY -> 22
            DifficultyTier.MEDIUM -> 22
            DifficultyTier.HARD -> 24
            DifficultyTier.MASTER -> 25
        } + breather
        val rng = Random(lv * 7919 + 13)
        return when (lv % 3) {
            1 -> SugarLevel(
                lv, SugarGoal.SCORE, colors, moves,
                targetScore = roundTo50(if (colors == 5) 2900 + ramp * 330 else 2700 + ramp * 40)
            )
            2 -> {
                val kinds = if (lv < 8) 2 else 3
                val each = if (colors == 5) 22 + ramp * 2 else (if (kinds == 2) 18 else 15) + ramp / 7
                SugarLevel(
                    lv, SugarGoal.COLLECT, colors, moves,
                    orders = (0 until colors).shuffled(rng).take(kinds).associateWith { each }
                )
            }
            else -> {
                val count = (10 + ramp / 3).coerceAtMost(20)
                SugarLevel(lv, SugarGoal.JELLY, colors, moves + if (colors == 5) 5 else 8, jelly = jellyPattern(count, rng))
            }
        }
    }

    /** In endless play every [GIFT_EVERY] points brings a hammer and a shuffle. */
    const val GIFT_EVERY = 5000
    private const val MOST_TOOLS = 9
    private val Endless = SugarLevel(level = 0, goal = SugarGoal.SCORE, colors = 5, moves = 1)

    fun specOf(s: SugarPopState): SugarLevel = if (s.endless) Endless else levelFor(s.level)

    fun newEndless(seed: Int): SugarPopState {
        val (board, uid) = freshBoard(Endless.colors, Random(seed * 131 + 7), 1L)
        return SugarPopState(
            level = Endless.level, board = board, jelly = emptySet(), ordersLeft = emptyMap(),
            movesLeft = Endless.moves, rngSeed = seed * 913 + 17, nextUid = uid, endless = true
        )
    }

    private fun roundTo50(v: Int) = (v / 50) * 50

    /** Left-right symmetric patches away from the hardest-to-reach corners. */
    private fun jellyPattern(count: Int, rng: Random): Set<Int> {
        val out = linkedSetOf<Int>()
        while (out.size < count) {
            val r = 1 + rng.nextInt(ROWS - 2)
            val c = rng.nextInt(COLS / 2 + 1)
            out += idx(r, c)
            out += idx(r, COLS - 1 - c)
        }
        return out
    }

    fun newGame(level: Int, seed: Int = level): SugarPopState {
        val spec = levelFor(level)
        val (board, uid) = freshBoard(spec.colors, Random(seed * 131 + 7), 1L)
        return SugarPopState(
            level = spec.level, board = board, jelly = spec.jelly, ordersLeft = spec.orders,
            movesLeft = spec.moves, rngSeed = seed * 913 + 17, nextUid = uid
        )
    }

    fun isWon(s: SugarPopState): Boolean = !s.endless && when (levelFor(s.level).goal) {
        SugarGoal.SCORE -> s.score >= levelFor(s.level).targetScore
        SugarGoal.COLLECT -> s.ordersLeft.values.all { it <= 0 }
        SugarGoal.JELLY -> s.jelly.isEmpty()
    }

    fun isLost(s: SugarPopState): Boolean = !s.endless && !isWon(s) && s.movesLeft <= 0

    fun progress(s: SugarPopState): Float {
        val spec = levelFor(s.level)
        return when (spec.goal) {
            SugarGoal.SCORE -> s.score.toFloat() / spec.targetScore
            SugarGoal.COLLECT -> 1f - s.ordersLeft.values.sumOf { it.coerceAtLeast(0) }.toFloat() / spec.orders.values.sum()
            SugarGoal.JELLY -> 1f - s.jelly.size.toFloat() / spec.jelly.size
        }.coerceIn(0f, 1f)
    }

    /** 1-3 stars from how many moves were to spare. */
    fun stars(s: SugarPopState): Int {
        val spare = s.movesLeft.toFloat() / levelFor(s.level).moves
        return if (spare >= 0.30f) 3 else if (spare >= 0.12f) 2 else 1
    }

    // ---------- Boards ----------
    private fun freshBoard(colors: Int, rng: Random, firstUid: Long): Pair<List<SugarCandy>, Long> {
        while (true) {
            var uid = firstUid
            val types = IntArray(CELLS)
            for (i in 0 until CELLS) {
                val r = rowOf(i); val c = colOf(i)
                var t = rng.nextInt(colors)
                while ((c >= 2 && types[i - 1] == t && types[i - 2] == t) ||
                    (r >= 2 && types[i - COLS] == t && types[i - 2 * COLS] == t)
                ) t = (t + 1) % colors
                types[i] = t
            }
            val b = types.map { SugarCandy(uid++, it) }
            if (bestMove(b) != null) return b to uid
        }
    }

    /** Rearranges the player's own candies (specials are kept) until a move exists and nothing is pre-matched. */
    fun reshuffle(board: List<SugarCandy>, colors: Int, rng: Random, nextUid: Long): Pair<List<SugarCandy>, Long> {
        repeat(200) {
            val b = board.shuffled(rng)
            if (findMatches(b).hits.isEmpty() && bestMove(b) != null) return b to nextUid
        }
        return freshBoard(colors, rng, nextUid)
    }

    // ---------- Matching ----------
    data class Matches(val hits: Set<Int>, val spawns: Map<Int, Int>)

    private class Group(val cells: MutableSet<Int>, var longest: List<Int>, var longestHorizontal: Boolean, var hasH: Boolean, var hasV: Boolean)

    /** [prefer] = cells the player just swapped, so an earned special appears under their finger. */
    fun findMatches(b: List<SugarCandy>, prefer: List<Int> = emptyList()): Matches {
        val groups = mutableListOf<Group>()
        fun addRun(run: List<Int>, horizontal: Boolean) {
            val touching = groups.filter { g -> run.any { it in g.cells } }
            val merged = Group(run.toMutableSet(), run, horizontal, horizontal, !horizontal)
            for (g in touching) {
                merged.cells += g.cells
                merged.hasH = merged.hasH || g.hasH
                merged.hasV = merged.hasV || g.hasV
                if (g.longest.size > merged.longest.size) {
                    merged.longest = g.longest
                    merged.longestHorizontal = g.longestHorizontal
                }
            }
            groups.removeAll(touching)
            groups += merged
        }
        fun scan(lines: Int, length: Int, horizontal: Boolean, at: (Int, Int) -> Int) {
            for (line in 0 until lines) {
                var s = 0
                while (s < length) {
                    val t = b[at(line, s)].type
                    var e = s + 1
                    while (e < length && t != RAINBOW_TYPE && b[at(line, e)].type == t) e++
                    if (e - s >= 3) addRun((s until e).map { at(line, it) }, horizontal)
                    s = e
                }
            }
        }
        scan(ROWS, COLS, true) { r, c -> idx(r, c) }
        scan(COLS, ROWS, false) { c, r -> idx(r, c) }

        val spawns = mutableMapOf<Int, Int>()
        for (g in groups) {
            val special = when {
                g.longest.size >= 5 -> RAINBOW
                g.hasH && g.hasV -> BOMB
                g.longest.size == 4 -> if (g.longestHorizontal) ROW else COL
                else -> NORMAL
            }
            if (special != NORMAL) {
                val at = prefer.firstOrNull { it in g.cells } ?: g.longest[g.longest.size / 2]
                spawns[at] = special
            }
        }
        return Matches(groups.flatMap { it.cells }.toSet(), spawns)
    }

    // ---------- Blasts ----------
    private class Blast(val hits: MutableSet<Int>) {
        val rows = mutableSetOf<Int>()
        val cols = mutableSetOf<Int>()
        val bombs = mutableSetOf<Int>()
    }

    private fun blastFrom(b: List<SugarCandy>, start: Set<Int>, spent: Set<Int> = emptySet()): Blast {
        val out = Blast(start.toMutableSet())
        val queue = ArrayDeque(start)
        fun hit(i: Int) { if (out.hits.add(i)) queue.add(i) }
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            if (i in spent) continue
            val r = rowOf(i); val c = colOf(i)
            when (b[i].special) {
                ROW -> { out.rows += r; for (cc in 0 until COLS) hit(idx(r, cc)) }
                COL -> { out.cols += c; for (rr in 0 until ROWS) hit(idx(rr, c)) }
                BOMB -> {
                    out.bombs += i
                    for (rr in r - 1..r + 1) for (cc in c - 1..c + 1) {
                        if (rr in 0 until ROWS && cc in 0 until COLS) hit(idx(rr, cc))
                    }
                }
                RAINBOW -> {
                    val common = b.filter { it.type != RAINBOW_TYPE }.groupingBy { it.type }.eachCount().maxByOrNull { it.value }?.key
                    b.forEachIndexed { k, cd -> if (cd.type == common) hit(k) }
                }
            }
        }
        return out
    }

    /** Swapping two specials together (or anything with a rainbow) always fires, match or not. */
    private fun comboBlast(b: MutableList<SugarCandy>, a: Int, z: Int): Blast? {
        val ca = b[a]; val cz = b[z]
        val both = setOf(a, z)
        if (ca.special == RAINBOW && cz.special == RAINBOW) return Blast((0 until CELLS).toMutableSet())
        if (ca.special == RAINBOW || cz.special == RAINBOW) {
            val other = if (ca.special == RAINBOW) cz else ca
            val targets = b.indices.filter { b[it].type == other.type }
            if (other.special != NORMAL) {
                targets.forEachIndexed { n, i ->
                    val sp = if (other.special == BOMB) BOMB else if (n % 2 == 0) ROW else COL
                    if (b[i].special == NORMAL) b[i] = b[i].copy(special = sp)
                }
            }
            val rainbowCell = if (ca.special == RAINBOW) a else z
            return blastFrom(b, both + targets, spent = setOf(rainbowCell))
        }
        if (ca.special == NORMAL || cz.special == NORMAL) return null
        val r = rowOf(z); val c = colOf(z)
        val hits = both.toMutableSet()
        val rows = mutableSetOf<Int>(); val cols = mutableSetOf<Int>()
        when {
            ca.special == BOMB && cz.special == BOMB ->
                for (rr in r - 2..r + 2) for (cc in c - 2..c + 2) if (rr in 0 until ROWS && cc in 0 until COLS) hits += idx(rr, cc)
            ca.special == BOMB || cz.special == BOMB ->
                for (d in -1..1) { if (r + d in 0 until ROWS) rows += r + d; if (c + d in 0 until COLS) cols += c + d }
            else -> { rows += r; cols += c }
        }
        rows.forEach { rr -> for (cc in 0 until COLS) hits += idx(rr, cc) }
        cols.forEach { cc -> for (rr in 0 until ROWS) hits += idx(rr, cc) }
        return blastFrom(b, hits, spent = both).also {
            it.rows += rows; it.cols += cols
            if (ca.special == BOMB && cz.special == BOMB) it.bombs += z
        }
    }

    // ---------- Moves ----------
    fun swapped(b: List<SugarCandy>, a: Int, z: Int): List<SugarCandy> =
        b.toMutableList().also { val t = it[a]; it[a] = it[z]; it[z] = t }

    fun isLegal(b: List<SugarCandy>, a: Int, z: Int): Boolean {
        if (!adjacent(a, z)) return false
        if (b[a].special == RAINBOW || b[z].special == RAINBOW) return true
        if (b[a].special != NORMAL && b[z].special != NORMAL) return true
        return findMatches(swapped(b, a, z)).hits.isNotEmpty()
    }

    /** The whole chain reaction, worked out up front. `end` can be saved before any animation plays. */
    fun play(s: SugarPopState, a: Int, z: Int): SugarMove? {
        if (s.movesLeft <= 0 || isWon(s) || !isLegal(s.board, a, z)) return null
        val b = swapped(s.board, a, z).toMutableList()
        val combo = comboBlast(b, a, z)
        return resolve(if (s.endless) s else s.copy(movesLeft = s.movesLeft - 1), b, combo, prefer = listOf(z, a))
    }

    fun hammer(s: SugarPopState, at: Int): SugarMove? {
        if (s.hammers <= 0 || s.movesLeft <= 0 || isWon(s) || at !in 0 until CELLS) return null
        return resolve(s.copy(hammers = s.hammers - 1), s.board.toMutableList(), blastFrom(s.board, setOf(at)))
    }

    fun useShuffle(s: SugarPopState): SugarPopState {
        if (s.shuffles <= 0) return s
        val (b, uid) = reshuffle(s.board, specOf(s).colors, Random(s.rngSeed), s.nextUid)
        return s.copy(board = b, nextUid = uid, shuffles = s.shuffles - 1, rngSeed = s.rngSeed + 1)
    }

    /** Level-clear treat: spare moves turn into row/column rockets that all launch together. */
    fun finale(s: SugarPopState): SugarMove? {
        if (s.movesLeft <= 0 || s.endless) return null
        val rng = Random(s.rngSeed * 31 + 5)
        val b = s.board.toMutableList()
        val picks = b.indices.filter { b[it].special == NORMAL }.shuffled(rng).take(s.movesLeft.coerceAtMost(7)).toSet()
        picks.forEachIndexed { n, i -> b[i] = b[i].copy(special = if (n % 2 == 0) ROW else COL) }
        return resolve(s, b, blastFrom(b, picks))
    }

    private fun resolve(start: SugarPopState, b: MutableList<SugarCandy>, first: Blast?, prefer: List<Int> = emptyList()): SugarMove {
        val spec = specOf(start)
        val rng = Random(start.rngSeed)
        var uid = start.nextUid
        var score = start.score
        var jelly = start.jelly
        var orders = start.ordersLeft
        val steps = mutableListOf<SugarStep>()
        var pending = first
        var chain = 1
        while (true) {
            val before = b.toList()
            val matches = if (pending == null) findMatches(b, if (chain == 1) prefer else emptyList()) else null
            val blast = pending ?: matches!!.hits.takeIf { it.isNotEmpty() }?.let { blastFrom(b, it) } ?: break
            pending = null
            val spawns = matches?.spawns.orEmpty()

            val collected = blast.hits.groupingBy { before[it].type }.eachCount()
            orders = orders.mapValues { (t, left) -> (left - (collected[t] ?: 0)).coerceAtLeast(0) }
            val jellyHit = jelly.intersect(blast.hits)
            jelly = jelly - jellyHit
            val points = blast.hits.size * 20 * chain + jellyHit.size * 40 + spawns.size * 60
            score += points

            val grid = arrayOfNulls<SugarCandy>(CELLS)
            for (i in 0 until CELLS) if (i !in blast.hits) grid[i] = b[i]
            for ((i, sp) in spawns) grid[i] = SugarCandy(uid++, if (sp == RAINBOW) RAINBOW_TYPE else before[i].type, sp)

            val fall = mutableMapOf<Long, Int>()
            for (c in 0 until COLS) {
                var write = ROWS - 1
                for (r in ROWS - 1 downTo 0) {
                    val cd = grid[idx(r, c)] ?: continue
                    grid[idx(r, c)] = null
                    grid[idx(write, c)] = cd
                    if (write != r) fall[cd.uid] = r
                    write--
                }
                var above = -1
                while (write >= 0) {
                    val cd = SugarCandy(uid++, rng.nextInt(spec.colors))
                    grid[idx(write, c)] = cd
                    fall[cd.uid] = above--
                    write--
                }
            }
            for (i in 0 until CELLS) b[i] = grid[i]!!
            steps += SugarStep(before, blast.hits, blast.rows, blast.cols, blast.bombs, spawns.keys, points, chain, b.toList(), fall, jelly, orders)
            chain++
        }
        var board: List<SugarCandy> = b.toList()
        val dead = bestMove(board) == null
        if (dead) reshuffle(board, spec.colors, rng, uid).let { board = it.first; uid = it.second }
        val gifts = if (start.endless) score / GIFT_EVERY - start.score / GIFT_EVERY else 0
        return SugarMove(
            steps,
            start.copy(
                hammers = if (gifts > 0) (start.hammers + gifts).coerceAtMost(MOST_TOOLS) else start.hammers,
                shuffles = if (gifts > 0) (start.shuffles + gifts).coerceAtMost(MOST_TOOLS) else start.shuffles,
                board = board, jelly = jelly, ordersLeft = orders, score = score, nextUid = uid, rngSeed = start.rngSeed + 1
            ),
            reshuffled = dead
        )
    }

    /** Value progress against the remaining order after swapping, without predicting random refills. */
    fun hint(s: SugarPopState): Pair<Int, Int>? {
        if (isWon(s) || isLost(s)) return null
        if (s.jelly.isEmpty() && s.ordersLeft.isEmpty()) return bestMove(s.board)
        return rankedMove(s.board) { swapped, hits ->
            val collected = s.ordersLeft.entries.sumOf { (type, left) ->
                minOf(left.coerceAtLeast(0), hits.count { swapped[it].type == type })
            }
            hits.size + 12 * (collected + hits.count { it in s.jelly })
        }
    }

    fun bestMove(b: List<SugarCandy>, value: (Set<Int>) -> Int = { it.size }): Pair<Int, Int>? =
        rankedMove(b) { _, hits -> value(hits) }

    private fun rankedMove(b: List<SugarCandy>, value: (List<SugarCandy>, Set<Int>) -> Int): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null
        var bestV = -1
        for (i in 0 until CELLS) for (j in intArrayOf(i + 1, i + COLS)) {
            if (!adjacent(i, j) || !isLegal(b, i, j)) continue
            val sw = swapped(b, i, j).toMutableList()
            val combo = comboBlast(sw, i, j)
            val m = if (combo == null) findMatches(sw) else null
            val hits = combo?.hits ?: blastFrom(sw, m!!.hits).hits
            val v = value(sw, hits) + (m?.spawns?.values?.sumOf { it * 2 } ?: 0)
            if (v > bestV) { bestV = v; best = i to j }
        }
        return best
    }
}
