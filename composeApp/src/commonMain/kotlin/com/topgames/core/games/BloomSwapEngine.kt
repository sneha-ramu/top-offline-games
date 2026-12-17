package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * The swap-three rules shared by Garden Bloom and Room Makeover. Swap two neighbours to line up three or more of a
 * kind. Four in a line makes a line clearer, an L or T makes a burst, five makes a bloom that clears a whole kind.
 *
 * One cell: [tile] 0..5 a kind, [BloomSwap.BLOOM] the five-match special, -1 empty, -2 not part of the board.
 * [cover] holds a tile in place until a match on it pulls the cover away (weeds, ribbons). [block] fills the cell and
 * breaks from a match beside it (stones, boxes). [under] lies beneath the tile and goes when the tile above is matched (soil, dust).
 */
@Serializable
data class BloomCell(val tile: Int = 0, val power: Int = 0, val cover: Int = 0, val under: Int = 0, val block: Int = 0) {
    val hole get() = tile == BloomSwap.HOLE
    /** A tile that can be picked up and swapped. */
    val free get() = !hole && block == 0 && cover == 0 && tile >= 0
    /** Can fall with gravity. */
    val loose get() = !hole && block == 0 && cover == 0
}

/** One goal: [kind] 0..5 collects tiles, [BloomSwap.COVER], [BloomSwap.BLOCK] or [BloomSwap.UNDER] clears that blocker. */
@Serializable
data class BloomGoal(val kind: Int, val need: Int, val got: Int = 0) { val met get() = got >= need }

@Serializable
data class BloomState(
    val w: Int, val h: Int, val cells: List<BloomCell>, val goals: List<BloomGoal>,
    val moves: Int, val movesAtStart: Int, val level: Int, val seed: Int, val endless: Boolean, val colours: Int,
    val score: Int = 0, val roll: Int = 0, val stage: Int = 1, val hints: Int = 0, val swaps: Int = 0, val shuffles: Int = 0
) {
    val isUsable get() = w in 5..10 && h in 5..10 && cells.size == w * h && colours in 3..6
    fun at(i: Int) = cells[i]
}

/** A tile on its way down: from row [from] (negative: above the board) to row [to] in column [col]. */
@Serializable
data class BloomFall(val col: Int, val from: Int, val to: Int)

/** One beat of a move: what vanished, what went off, what was made, and how the rest fell. */
data class BloomStep(
    val before: List<BloomCell>, val cleared: List<Int>, val hit: List<Int>, val fired: List<Pair<Int, Int>>, val made: List<Int>,
    val after: List<BloomCell>, val falls: List<BloomFall>, val points: Int, val cascade: Int
)

data class BloomMove(val state: BloomState, val steps: List<BloomStep>, val ok: Boolean, val shuffled: Boolean = false)

object BloomSwap {
    const val HOLE = -2
    const val BLOOM = 9
    const val ROW = 1; const val COL = 2; const val BURST = 3; const val ALL = 4
    const val COVER = 10; const val BLOCK = 11; const val UNDER = 12

    fun idx(s: BloomState, x: Int, y: Int) = y * s.w + x
    fun near(s: BloomState, a: Int, b: Int): Boolean { val ax = a % s.w; val ay = a / s.w; val bx = b % s.w; val by = b / s.w; return kotlin.math.abs(ax - bx) + kotlin.math.abs(ay - by) == 1 }

    // ==================== LEVELS ====================

    /** A level: [look] 0 the garden (weeds and stones), 1 the room (dust and boxes). */
    fun new(level: Int, seed: Int, endless: Boolean, look: Int): BloomState {
        val r = Random(seed * 7919 + level)
        val w = 8; val h = 8; val step = if (endless) 6 else level
        // Five kinds from level 4 on: a sixth kind kills the cascades that make match-3 fun, so later levels get harder by blockers instead.
        val colours = if (step <= 3 && !endless) 4 else 5
        // The board's shape changes from level to level.
        val shape = BooleanArray(w * h) { true }
        when (if (step < 3) 0 else step % 5) {
            1 -> for (y in 0 until h) for (x in 0 until w) if ((x == 0 || x == w - 1) && (y == 0 || y == h - 1)) shape[y * w + x] = false
            2 -> for (y in 3..4) for (x in 3..4) shape[y * w + x] = false
            3 -> for (y in 0 until h) for (x in 0 until w) if ((x < 2 || x > w - 3) && (y < 2)) shape[y * w + x] = false
            4 -> for (y in 0 until h) for (x in 0 until w) if ((x + y < 2) || (w - 1 - x + y < 2)) shape[y * w + x] = false
        }
        val cells = Array(w * h) { i -> if (shape[i]) BloomCell(tile = 0) else BloomCell(tile = HOLE) }
        // Blockers, by level: weeds or dust from level 3, stones or boxes from level 5.
        val goals = ArrayList<BloomGoal>()
        val soft = if (step >= 3) (4 + step * 4 / 5).coerceAtMost(14) else 0
        val hard = if (step >= 5) (2 + step / 4).coerceAtMost(8) else 0
        val free = (0 until w * h).filter { shape[it] }.toMutableList()
        if (soft > 0) {
            val spots = free.filter { it / w >= h / 2 - (step / 8).coerceAtMost(2) }.shuffled(r).take(soft)
            for (i in spots) cells[i] = if (look == 0) cells[i].copy(cover = if (step >= 14 && r.nextInt(4) == 0) 2 else 1) else cells[i].copy(under = if (step >= 14 && r.nextInt(4) == 0) 2 else 1)
            goals += BloomGoal(if (look == 0) COVER else UNDER, spots.size)
        }
        if (hard > 0) {
            val spots = free.filter { cells[it].cover == 0 && cells[it].under == 0 && it / w in 2 until h - 1 }.shuffled(r).take(hard)
            for (i in spots) cells[i] = cells[i].copy(block = if (step >= 10 && r.nextInt(3) == 0) 2 else 1, tile = -1)
            goals += BloomGoal(BLOCK, spots.size)
        }
        // A kind to collect on most levels.
        if (goals.size < 2 || step % 2 == 1) {
            val n = (12 + step * 3 / 2).coerceAtMost(26); val kind = (step + seed) % colours
            goals += BloomGoal(kind, n)
            if (step == 2 || step % 7 == 0) goals += BloomGoal((kind + 2) % colours, n - 4)
        }
        val moves = if (endless) 0 else (22 + goals.sumOf { it.need } / 3 + (if (hard > 0) 4 else 0) + 3 * (goals.size - 1).coerceAtLeast(0)).coerceIn(22, 44)
        var s = BloomState(w, h, cells.toList(), goals.take(3), moves, moves, level, seed, endless, colours)
        s = s.copy(cells = fill(s, r, s.cells.map { if (!it.hole && it.block == 0) it.copy(tile = -1) else it }))
        if (endless) s = s.copy(goals = listOf(BloomGoal(-1, target(1))))
        return if (hint(s) == null) shuffle(s).first else s
    }

    /** Points to reach the next stage of endless play. */
    fun target(stage: Int) = 900 + stage * 500

    /** Fills empty cells so that nothing lines up yet. */
    private fun fill(s: BloomState, r: Random, cells: List<BloomCell>): List<BloomCell> {
        val out = cells.toMutableList()
        for (y in 0 until s.h) for (x in 0 until s.w) {
            val i = y * s.w + x; val c = out[i]; if (c.hole || c.block > 0 || c.tile >= 0) continue
            val bad = HashSet<Int>()
            if (x >= 2 && out[i - 1].tile == out[i - 2].tile && out[i - 1].tile >= 0) bad += out[i - 1].tile
            if (y >= 2 && out[i - s.w].tile == out[i - 2 * s.w].tile && out[i - s.w].tile >= 0) bad += out[i - s.w].tile
            val pick = (0 until s.colours).filter { it !in bad }; out[i] = c.copy(tile = pick[r.nextInt(pick.size)], power = 0)
        }
        return out
    }

    // ==================== MOVES ====================

    /** Swaps two neighbours. Null when they cannot move; ok = false when nothing would line up (they swap back). */
    fun swap(s: BloomState, a: Int, b: Int): BloomMove? {
        if (done(s) || lost(s)) return null
        if (a !in s.cells.indices || b !in s.cells.indices || !near(s, a, b)) return null
        val ca = s.cells[a]; val cb = s.cells[b]; if (!ca.free || !cb.free) return null
        val cells = s.cells.toMutableList(); cells[a] = cb; cells[b] = ca
        val r = Random(s.seed * 1_000_003 + s.roll * 7 + 1)
        val forced = LinkedHashSet<Int>(); val fired = ArrayList<Pair<Int, Int>>()
        val pa = ca.power; val pb = cb.power
        when {
            ca.tile == BLOOM && cb.tile == BLOOM -> { forced += cells.indices.filter { !cells[it].hole }; fired += b to ALL }
            ca.tile == BLOOM || cb.tile == BLOOM -> {
                val bloomAt = if (ca.tile == BLOOM) b else a; val other = if (ca.tile == BLOOM) cb else ca; val kind = other.tile
                forced += bloomAt; fired += bloomAt to ALL
                for (i in cells.indices) if (cells[i].tile == kind && cells[i].block == 0) { forced += i; if (other.power in ROW..BURST) cells[i] = cells[i].copy(power = if (other.power == BURST) BURST else if (r.nextBoolean()) ROW else COL) }
            }
            pa in ROW..BURST && pb in ROW..BURST -> {
                val at = b; val x = at % s.w; val y = at / s.w
                val wide = if (pa == BURST && pb == BURST) 2 else if (pa == BURST || pb == BURST) 1 else 0
                cells[a] = cells[a].copy(power = 0); cells[b] = cells[b].copy(power = 0); forced += a; forced += b
                for (d in -wide..wide) { for (xx in 0 until s.w) if (y + d in 0 until s.h) forced += (y + d) * s.w + xx; for (yy in 0 until s.h) if (x + d in 0 until s.w) forced += yy * s.w + x + d }
                if (pa == BURST && pb == BURST) for (yy in y - 2..y + 2) for (xx in x - 2..x + 2) if (xx in 0 until s.w && yy in 0 until s.h) forced += yy * s.w + xx
                fired += at to (if (wide > 0) BURST else ROW)
            }
            else -> if (runs(s.w, s.h, cells).isEmpty()) return BloomMove(s, emptyList(), false)
        }
        return play(s.copy(swaps = s.swaps + 1, moves = if (s.endless) s.moves + 1 else s.moves - 1), cells, setOf(a, b), forced, fired, r)
    }

    /** A run of three or more of a kind, in a row or a column. */
    private class Run(val cells: List<Int>, val across: Boolean, val kind: Int)

    private fun runs(w: Int, h: Int, cells: List<BloomCell>): List<Run> {
        val out = ArrayList<Run>()
        fun kind(i: Int) = cells[i].let { if (it.hole || it.block > 0 || it.tile !in 0..5) -1 else it.tile }
        for (y in 0 until h) { var x = 0; while (x < w) { val k = kind(y * w + x); var e = x + 1; while (e < w && k >= 0 && kind(y * w + e) == k) e++; if (k >= 0 && e - x >= 3) out += Run((x until e).map { y * w + it }, true, k); x = e } }
        for (x in 0 until w) { var y = 0; while (y < h) { val k = kind(y * w + x); var e = y + 1; while (e < h && k >= 0 && kind(e * w + x) == k) e++; if (k >= 0 && e - y >= 3) out += Run((y until e).map { it * w + x }, false, k); y = e } }
        return out
    }

    /** Settles a move: clears, fires specials, lets tiles fall and fill, again and again until all is still. */
    private fun play(start: BloomState, first: MutableList<BloomCell>, swapped: Set<Int>, forced0: Set<Int>, fired0: List<Pair<Int, Int>>, r: Random): BloomMove {
        var s = start; var cells = first; val steps = ArrayList<BloomStep>(); var forced: Set<Int> = forced0; var firedFirst = fired0; var cascade = 0
        val goals = s.goals.toMutableList(); var score = s.score
        fun count(kind: Int) { for (g in goals.indices) if (goals[g].kind == kind) goals[g] = goals[g].copy(got = goals[g].got + 1) }
        while (cascade < 40) {
            val rs = runs(s.w, s.h, cells)
            if (rs.isEmpty() && forced.isEmpty()) break
            val before = cells.toList(); val clear = LinkedHashSet<Int>(); val make = HashMap<Int, BloomCell>(); val matched = HashSet<Int>()
            // Where runs cross (an L or a T): a burst.
            val across = rs.filter { it.across }; val down = rs.filter { !it.across }
            val used = HashSet<Run>()
            for (a in across) for (d in down) if (a.kind == d.kind && a !in used && d !in used) {
                val x = a.cells.intersect(d.cells.toSet()).firstOrNull() ?: continue
                used += a; used += d; matched += a.cells; matched += d.cells
                make[x] = BloomCell(tile = a.kind, power = if (a.cells.size >= 5 || d.cells.size >= 5) 0 else BURST).let { if (a.cells.size >= 5 || d.cells.size >= 5) it.copy(tile = BLOOM) else it }
            }
            for (run in rs) {
                matched += run.cells; if (run in used) continue
                val pivot = run.cells.firstOrNull { it in swapped } ?: run.cells[run.cells.size / 2]
                when {
                    run.cells.size >= 5 -> make[pivot] = BloomCell(tile = BLOOM)
                    run.cells.size == 4 -> make[pivot] = BloomCell(tile = run.kind, power = if (run.across) ROW else COL)
                }
            }
            clear += matched; clear += forced
            // Specials caught in the clear go off, and may set off others.
            val fired = ArrayList(firedFirst); val queue = ArrayDeque(clear.toList()); val seen = HashSet<Int>()
            while (queue.isNotEmpty()) {
                val i = queue.removeFirst(); if (!seen.add(i)) continue; val c = cells[i]; if (c.block > 0 || c.cover > 0) continue
                val p = if (c.tile == BLOOM) ALL else c.power; if (p == 0 || (i in make && c.power == 0 && c.tile != BLOOM)) continue
                if (fired.none { it.first == i }) fired += i to p
                val x = i % s.w; val y = i / s.w
                val hits = when (p) {
                    ROW -> (0 until s.w).map { y * s.w + it }
                    COL -> (0 until s.h).map { it * s.w + x }
                    BURST -> (y - 1..y + 1).flatMap { yy -> (x - 1..x + 1).map { xx -> xx to yy } }.filter { (xx, yy) -> xx in 0 until s.w && yy in 0 until s.h }.map { (xx, yy) -> yy * s.w + xx }
                    else -> { val kinds = cells.filter { it.tile in 0..5 && it.loose }.groupingBy { it.tile }.eachCount(); val k = kinds.maxByOrNull { it.value }?.key ?: 0; cells.indices.filter { cells[it].tile == k } }
                }
                for (hI in hits) if (!cells[hI].hole && clear.add(hI)) queue += hI else if (!cells[hI].hole) queue += hI
            }
            // Blocks beside a match take a knock.
            val knocked = HashSet<Int>()
            for (i in matched) { val x = i % s.w; val y = i / s.w
                for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { val xx = x + dx; val yy = y + dy; if (xx in 0 until s.w && yy in 0 until s.h) { val n = yy * s.w + xx; if (cells[n].block > 0) knocked += n } } }
            val hit = ArrayList<Int>(); val gone = ArrayList<Int>(); var pts = 0
            for (i in clear + knocked) {
                val c = cells[i]; if (c.hole) continue
                when {
                    c.block > 0 -> { if (i in knocked || i in clear) { cells[i] = c.copy(block = c.block - 1); hit += i; pts += 20; if (c.block == 1) count(BLOCK) } }
                    c.cover > 0 -> { cells[i] = c.copy(cover = c.cover - 1); hit += i; pts += 20; if (c.cover == 1) count(COVER) }
                    c.tile >= 0 -> {
                        if (c.tile in 0..5) count(c.tile)
                        var under = c.under; if (under > 0) { under--; hit += i; pts += 20; if (under == 0) count(UNDER) }
                        cells[i] = BloomCell(tile = -1, under = under); gone += i; pts += 10 * (cascade + 1)
                    }
                }
            }
            val made = ArrayList<Int>()
            for ((i, c) in make) if (cells[i].tile == -1 && cells[i].block == 0) { cells[i] = c.copy(under = cells[i].under); made += i; pts += 30 }
            score += pts
            // Gravity: loose tiles fall past anything fixed; new tiles drop in from the top.
            val falls = ArrayList<BloomFall>()
            for (x in 0 until s.w) {
                val slots = (s.h - 1 downTo 0).filter { y -> cells[y * s.w + x].loose }
                val tiles = slots.filter { y -> cells[y * s.w + x].tile >= 0 }.map { y -> y to cells[y * s.w + x] }
                val keepUnder = slots.associateWith { y -> cells[y * s.w + x].under }
                for ((k, slot) in slots.withIndex()) {
                    if (k < tiles.size) { val (fromY, c) = tiles[k]; cells[slot * s.w + x] = c.copy(under = keepUnder[slot] ?: 0); if (fromY != slot) falls += BloomFall(x, fromY, slot) }
                    else { val spawn = k - tiles.size; cells[slot * s.w + x] = BloomCell(tile = r.nextInt(s.colours), under = keepUnder[slot] ?: 0); falls += BloomFall(x, -1 - spawn, slot) }
                }
            }
            steps += BloomStep(before, gone, hit, fired.toList(), made, cells.toList(), falls, pts, cascade)
            forced = emptySet(); firedFirst = emptyList(); cascade++
        }
        s = s.copy(cells = cells.toList(), goals = goals, score = score, roll = s.roll + 1)
        // Endless: each stage reached brings a few new blockers to clear.
        if (s.endless && goals.firstOrNull()?.kind == -1) {
            s = s.copy(goals = listOf(BloomGoal(-1, target(s.stage), score)))
            if (score >= target(s.stage)) s = s.copy(stage = s.stage + 1, goals = listOf(BloomGoal(-1, target(s.stage + 1), score)))
        }
        var shuffled = false
        if (!done(s) && hint(s) == null) { s = shuffle(s).first; shuffled = true }
        return BloomMove(s, steps, true, shuffled)
    }

    /** A swap that would line something up, or null if there is none. */
    fun hint(s: BloomState): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null; var bestScore = -1
        for (i in s.cells.indices) for (j in listOf(i + 1, i + s.w)) {
            if (j >= s.cells.size || (j == i + 1 && j % s.w == 0)) continue
            val a = s.cells[i]; val b = s.cells[j]; if (!a.free || !b.free) continue
            if (a.tile == BLOOM || b.tile == BLOOM || (a.power in ROW..BURST && b.power in ROW..BURST)) return i to j
            val c = s.cells.toMutableList(); c[i] = b; c[j] = a
            val rs = runs(s.w, s.h, c); if (rs.isEmpty()) continue
            val v = rs.sumOf { it.cells.size }; if (v > bestScore) { bestScore = v; best = i to j }
        }
        return best
    }

    /** Every swap that lines something up. */
    fun allMoves(s: BloomState): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (i in s.cells.indices) for (j in listOf(i + 1, i + s.w)) {
            if (j >= s.cells.size || (j == i + 1 && j % s.w == 0)) continue
            val a = s.cells[i]; val b = s.cells[j]; if (!a.free || !b.free) continue
            if (a.tile == BLOOM || b.tile == BLOOM || (a.power in ROW..BURST && b.power in ROW..BURST)) { out += i to j; continue }
            val c = s.cells.toMutableList(); c[i] = b; c[j] = a; if (runs(s.w, s.h, c).isNotEmpty()) out += i to j
        }
        return out
    }

    /** Mixes up the loose tiles until there is a move and nothing lines up by itself. */
    fun shuffle(s: BloomState): Pair<BloomState, Boolean> {
        val r = Random(s.seed * 31 + s.roll * 17 + 5)
        val spots = s.cells.indices.filter { s.cells[it].free }
        repeat(60) {
            val tiles = spots.map { s.cells[it] }.shuffled(r); val c = s.cells.toMutableList()
            for ((k, i) in spots.withIndex()) c[i] = tiles[k].copy(under = s.cells[i].under)
            val t = s.copy(cells = c, roll = s.roll + 1, shuffles = s.shuffles + 1)
            if (runs(s.w, s.h, c).isEmpty() && hint(t) != null) return t to true
        }
        // Rare: deal fresh kinds onto the loose spots.
        repeat(60) { k -> val r2 = Random(s.seed + k * 101 + s.roll)
            val c = s.cells.toMutableList(); for (i in spots) c[i] = c[i].copy(tile = -1, power = 0)
            val t = s.copy(cells = fill(s, r2, c), roll = s.roll + 1, shuffles = s.shuffles + 1); if (hint(t) != null) return t to true }
        return s to false
    }

    fun done(s: BloomState) = !s.endless && s.goals.all { it.met }
    fun lost(s: BloomState) = !s.endless && !done(s) && s.moves <= 0
    /** Three stars with a good number of moves to spare, two with a few, one for getting there. */
    fun stars(s: BloomState): Int { val left = s.moves.toFloat() / s.movesAtStart; return (when { left >= .3f -> 3; left >= .12f -> 2; else -> 1 } - if (s.hints >= 3) 1 else 0).coerceAtLeast(1) }
    fun left(s: BloomState, g: BloomGoal) = (g.need - g.got).coerceAtLeast(0)
}
