package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** One tile. [x] and [y] are its upper left corner, where a tile is [ThreeTiles.S] wide; [z] is its layer. */
@Serializable
data class ThreeTile(val id: Int, val x: Int, val y: Int, val z: Int, val kind: Int)

@Serializable
data class ThreeTilesState(
    val level: Int,
    val board: List<ThreeTile>,
    /** What lies in the rack, equal ones side by side. */
    val rack: List<ThreeTile> = emptyList(),
    /** Ids in the rack, oldest first, for Undo. */
    val order: List<Int> = emptyList(),
    val wide: Int = 48,
    val high: Int = 56,
    val total: Int = board.size,
    val shape: Int = 0,
    val score: Int = 0,
    val run: Int = 0,
    val undos: Int = 5,
    val magnets: Int = 3,
    val shuffles: Int = 2,
    val helps: Int = 0,
    val pile: Int = 1,
    val seed: Int = 1,
    val endless: Boolean = false
)

/** What one tap did. [popped] are the three that vanish, [points] what they brought. */
data class ThreePick(val state: ThreeTilesState, val tile: ThreeTile, val slot: Int, val popped: List<ThreeTile>, val points: Int)

object ThreeTiles {
    const val S = 8
    const val SLOTS = 7
    const val KINDS = 24

    /** Ground plans, one tile per letter, at most 6 wide and 7 high. All are the same left and right. */
    private val Plans = listOf(
        "######/######/######/######/######/######",            // table
        "..##../.####./######/######/.####./..##..",            // diamond
        ".#..#./######/######/######/.####./..##..",            // heart
        "######/##..##/#....#/#....#/##..##/######",            // ring
        "..##../..##../######/######/..##../..##..",            // cross
        "#....#/##..##/######/######/##..##/#....#",            // butterfly
        "..##../.####./######/..##../..##../.####.",            // tree
        "##..##/##..##/......./######/######/##..##/##..##",     // four towers and a bridge
        "######/.####./..##../..##../.####./######",            // hourglass
        ".####./######/##..##/##..##/######/.####.",            // wreath
        "##..##/######/.####./.####./######/##..##",            // star
        "..##../.####./.####./######/######/#.##.#",            // rocket
        "######/#....#/#.##.#/#.##.#/#....#/######",            // eye
        "#.##.#/######/.####./######/#.##.#/..##..",            // beetle
        ".####./.####./..##../######/######/..##../.####.",     // lamp
        ".#..#./.####./######/######/..##../######",            // water lily
        "#....#/##..##/######/.####./..##../..##..",            // tulip
        "..##../..##../.####./.####./######/######",            // mountain
        "#.##.#/#.##.#/######/######/#.##.#/#.##.#",            // three pillars
        "######/######/..##../..##../..##../######"             // table with a foot
    ).map { p -> p.split("/").flatMapIndexed { r, row -> row.mapIndexedNotNull { c, ch -> if (ch == '#') c to r else null } } }
    val shapes get() = Plans.size * 3

    private fun over(a: ThreeTile, b: ThreeTile) = a.z > b.z && abs(a.x - b.x) < S && abs(a.y - b.y) < S
    fun isFree(board: List<ThreeTile>, t: ThreeTile) = board.none { over(it, t) }
    fun free(board: List<ThreeTile>) = board.filter { isFree(board, it) }

    /** Builds layer on layer from a ground plan until there are enough tiles, then takes the last ones off evenly. */
    private fun build(shape: Int, want: Int): List<ThreeTile> {
        val plan = Plans[shape % Plans.size]; val way = shape / Plans.size
        val out = ArrayList<ThreeTile>(); var id = 0
        var floor = plan.map { (c, r) -> c * S to r * S }; var z = 0
        // Small piles do not need the whole plan: thin the ground out to its middle first.
        if (want < floor.size) floor = floor.sortedWith(compareBy({ (x, y) -> maxOf(abs(x - 20), abs(y - 20)) }, { it.second }, { abs(it.first - 20) })).take(want)
        while (out.size < want && z < 9) {
            floor.forEach { (x, y) -> out += ThreeTile(id++, x, y, z, 0) }
            val here = floor.toSet(); val half = S / 2; z++
            val up = when ((way + if (way == 2) z else 0) % 3) {
                // A roof: each tile sits on the corner of four.
                0 -> here.flatMap { (x, y) -> listOf(x + half to y + half, x - half to y - half, x + half to y - half, x - half to y + half) }.distinct().filter { (x, y) -> listOf(-half to -half, half to -half, -half to half, half to half).count { (a, b) -> x + a to y + b in here } >= 3 }
                // Bricks: each tile sits on two neighbours.
                1 -> if (z % 2 == 1) here.flatMap { (x, y) -> listOf(x + half to y, x - half to y) }.distinct().filter { (x, y) -> x - half to y in here && x + half to y in here }
                    else here.flatMap { (x, y) -> listOf(x to y + half, x to y - half) }.distinct().filter { (x, y) -> x to y - half in here && x to y + half in here }
                else -> here.filter { (x, y) -> listOf(x + S to y, x - S to y, x to y + S, x to y - S).count { it in here } >= 2 }
            }
            floor = if (up.isEmpty() || z > 5) here.filter { (x, y) -> (x / half + y / half) % 2 == 0 }.ifEmpty { here.toList() } else up
            if (way == 2 && z >= 3) floor = floor.filter { (x, _) -> abs(x - 20) > 2 }.ifEmpty { floor }
        }
        // Take pairs off the top layer, from the outside in, so left and right stay equal.
        val spare = out.size - want
        return if (spare <= 0) out else {
            val last = out.filter { it.z == out.last().z }.sortedWith(compareBy({ -abs(it.x - 20) }, { it.y }, { it.x }))
            val gone = last.take(spare).map { it.id }.toSet(); out.filter { it.id !in gone }
        }
    }

    /** Two fans of tiles at the foot of the pile: only the end one can be taken. */
    private fun fans(each: Int, top: Int, firstId: Int): List<ThreeTile> = (0 until each).flatMap { i -> listOf(ThreeTile(firstId + i * 2, i * 2, top, i, 0), ThreeTile(firstId + i * 2 + 1, 5 * S - i * 2, top, i, 0)) }

    /**
     * Gives every tile its picture so that the pile can surely be cleared: it plays one whole game in its head, never
     * holding more than [limit] tiles, and lays the pictures in that order. The answer is in the order of that game.
     */
    private fun paint(tiles: List<ThreeTile>, rack: List<ThreeTile>, kinds: List<Int>, limit: Int, rng: Random): List<ThreeTile>? {
        val left = tiles.toMutableList(); val stock = kinds.toMutableList(); val held = rack.groupingBy { it.kind }.eachCount().toMutableMap(); val done = ArrayList<ThreeTile>()
        while (left.isNotEmpty()) {
            val t = free(left).random(rng); left -= t
            fun fits(k: Int): Boolean {
                val n = held[k] ?: 0; if (n == 2) return true
                val size = held.values.sum() + 1; val most = maxOf(n + 1, held.values.maxOrNull() ?: 0)
                return size + (2 - most) <= limit
            }
            val ok = stock.distinct().filter(::fits); if (ok.isEmpty()) return null
            val (known, fresh) = ok.partition { (held[it] ?: 0) > 0 }
            val k = if (fresh.isNotEmpty() && (known.isEmpty() || rng.nextFloat() < .56f)) fresh.random(rng) else known.random(rng)
            stock.remove(k); done += t.copy(kind = k)
            if ((held[k] ?: 0) == 2) held.remove(k) else held[k] = (held[k] ?: 0) + 1
        }
        return done
    }

    /** How much a deal leaves to choose from: different pictures among the free tiles, at first and while layers come off. */
    private fun choice(tiles: List<ThreeTile>): Float {
        val first = free(tiles); val kinds = first.map { it.kind }.distinct().size; val crowd = first.groupingBy { it.kind }.eachCount().values.max()
        var left = tiles; var sum = 0f; var n = 0; while (left.size > 8 && n < 8) { val open = free(left); sum += open.map { it.kind }.distinct().size; n++; left = left - open.filterIndexed { i, _ -> i % 2 == n % 2 }.ifEmpty { open }.toSet() }
        return kinds * 2f - (crowd - 2).coerceAtLeast(0) + if (n > 0) sum / n else 0f
    }

    /** How many tiles, different pictures and how tangled, for one level. Every fifth level is a breather. */
    private class Plan(level: Int) {
        val calm = level > 5 && level % 5 == 0
        private val l = minOf(if (calm) level * 2 / 3 else level, 30)
        val tiles = ((15 + l * 4) / 3 * 3).coerceAtMost(105)
        val kinds = (3 + l * 2 / 5).coerceAtMost(12).coerceAtMost((tiles / 3 * 2 / 3).coerceAtLeast(3))
        val limit = (3 + l / 12).coerceAtMost(5)
        val fan = if (level >= 6 && level % 3 == 0) (2 + l / 8).coerceAtMost(5) else 0
    }

    fun new(level: Int, seed: Int, endless: Boolean): ThreeTilesState = dealt(level, seed, endless).first
    /** The same pile together with one order of taking that clears it. */
    internal fun dealt(level: Int, seed: Int, endless: Boolean) = pile(ThreeTilesState(level, emptyList(), seed = seed, endless = endless), if (endless) 4 else level)

    /** Lays a new pile for the next round. Score and tools stay as they are. */
    private fun pile(s: ThreeTilesState, hard: Int): Pair<ThreeTilesState, List<Int>> {
        val rng = Random(s.seed * 31 + hard * 7 + s.pile); val p = Plan(hard)
        val shape = if (hard == 1 && !s.endless) 1 else if (s.endless) rng.nextInt(shapes) else (hard * 7 + s.seed % 5 * 0) % shapes
        // Narrow towers leave only a tile or two to take. Then the next shape that spreads its top wider is used.
        val open = when { p.tiles < 24 -> 5; p.tiles < 45 -> 6; else -> 7 }
        val tried = (0 until shapes).asSequence().map { (shape + it * 7) % shapes }.map { it to build(it, p.tiles - p.fan * 2) }
        val (used, first) = tried.firstOrNull { free(it.second).size + (if (p.fan > 0) 2 else 0) >= open } ?: (shape to build(shape, p.tiles - p.fan * 2)); var body = first
        val low = body.minOf { it.y }; val lefts = body.minOf { it.x }
        val deep = body.maxOf { it.y } - low + S; val across = body.maxOf { it.x } - lefts + S
        val broad = if (p.fan > 0) 6 * S else across
        body = body.map { it.copy(x = it.x - lefts + (broad - across) / 2, y = it.y - low) }
        val all = body + fans(p.fan, deep + S / 2, body.size)
        val tiles = all.drop(all.size % 3).mapIndexed { i, t -> t.copy(id = i) }
        val pictures = (0 until KINDS).shuffled(rng).take(p.kinds); val kinds = List(tiles.size / 3) { pictures[it % pictures.size] }.flatMap { listOf(it, it, it) }
        // Of several sound deals the one that offers the most different pictures, at the start and on the way.
        var painted: List<ThreeTile> = emptyList(); var best = -1f; var found = 0
        while (found < 8) { val deal = paint(tiles, emptyList(), kinds, p.limit, rng) ?: continue; found++; val c = choice(deal); if (c > best) { best = c; painted = deal } }
        return s.copy(board = painted.sortedBy { it.id }, rack = emptyList(), order = emptyList(), wide = broad, high = deep + if (p.fan > 0) S * 3 / 2 else 0, total = painted.size, shape = used, seed = rng.nextInt(1, Int.MAX_VALUE)) to painted.map { it.id }
    }

    /** Endless: the pile is gone, here comes the next, with one more of each tool. */
    fun next(s: ThreeTilesState) = pile(s.copy(pile = s.pile + 1, undos = (s.undos + 1).coerceAtMost(9), magnets = (s.magnets + 1).coerceAtMost(5), shuffles = (s.shuffles + 1).coerceAtMost(5)), (4 + s.pile).coerceAtMost(26)).first

    /** Where a new tile goes: right after its like, otherwise at the end. */
    fun slotFor(rack: List<ThreeTile>, kind: Int) = rack.indexOfLast { it.kind == kind }.let { if (it >= 0) it + 1 else rack.size }

    fun pick(s: ThreeTilesState, id: Int): ThreePick? {
        val t = s.board.firstOrNull { it.id == id } ?: return null
        if (s.rack.size >= SLOTS || !isFree(s.board, t)) return null
        val slot = slotFor(s.rack, t.kind); val rack = s.rack.toMutableList().also { it.add(slot, t) }
        val same = rack.filter { it.kind == t.kind }
        if (same.size < 3) return ThreePick(s.copy(board = s.board - t, rack = rack, order = s.order + t.id, run = if (same.size == 1) 0 else s.run), t, slot, emptyList(), 0)
        return pop(s, rack, s.board - t, same, t, slot)
    }

    private fun pop(s: ThreeTilesState, rack: List<ThreeTile>, board: List<ThreeTile>, same: List<ThreeTile>, t: ThreeTile, slot: Int): ThreePick {
        val keep = rack - same.toSet(); val ids = same.map { it.id }.toSet()
        // An empty rack is worth more, and so is one trio right after another.
        val points = 30 + (SLOTS - keep.size - 1) * 5 + s.run.coerceAtMost(5) * 10
        return ThreePick(s.copy(board = board, rack = keep, order = s.order.filter { it !in ids }, score = s.score + points, run = s.run + 1), t, slot, same, points)
    }

    fun undo(s: ThreeTilesState): ThreeTilesState {
        val id = s.order.lastOrNull(); if (id == null || s.undos <= 0) return s
        return s.copy(board = (s.board + s.rack.first { it.id == id }).sortedBy { it.id }, rack = s.rack.filter { it.id != id }, order = s.order.dropLast(1), undos = s.undos - 1, helps = s.helps + 1, run = 0)
    }

    /** Pulls out the tiles that finish a trio, even from under the pile. Starts with what the rack holds most of. */
    fun magnet(s: ThreeTilesState): ThreePick? {
        if (s.magnets <= 0 || s.board.isEmpty()) return null
        val open = free(s.board).groupingBy { it.kind }.eachCount(); val held = s.rack.groupingBy { it.kind }.eachCount()
        val kind = s.board.map { it.kind }.distinct().maxBy { (held[it] ?: 0) * 100 + (open[it] ?: 0) * 5 - s.board.count { t -> t.kind == it } * .01 }
        val need = 3 - (held[kind] ?: 0)
        val pulled = s.board.filter { it.kind == kind }.sortedWith(compareByDescending<ThreeTile> { isFree(s.board, it) }.thenByDescending { it.z }).take(need)
        val rack = s.rack.toMutableList(); val slot = slotFor(rack, kind); rack.addAll(slot, pulled)
        return pop(s.copy(magnets = s.magnets - 1, helps = s.helps + 1), rack, s.board - pulled.toSet(), rack.filter { it.kind == kind }, pulled.last(), slot)
    }

    /** New pictures on the tiles left, again so that the pile can be cleared from here. Null when no order could help. */
    fun shuffle(s: ThreeTilesState): ThreeTilesState? {
        if (s.shuffles <= 0 || s.board.size < 2) return null
        val rng = Random(s.seed); var next: List<ThreeTile>? = null
        for (go in 0 until 60) { next = paint(s.board, s.rack, s.board.map { it.kind }, 6, rng); if (next != null) break }
        return next?.let { deal -> s.copy(board = deal.sortedBy { it.id }, shuffles = s.shuffles - 1, helps = s.helps + 1, run = 0, seed = rng.nextInt(1, Int.MAX_VALUE)) }
    }

    fun won(s: ThreeTilesState) = s.board.isEmpty() && s.rack.isEmpty()
    fun full(s: ThreeTilesState) = s.rack.size >= SLOTS
    fun lost(s: ThreeTilesState) = full(s) && s.undos <= 0 && s.magnets <= 0
    fun stars(s: ThreeTilesState) = when { s.helps <= 1 -> 3; s.helps <= 4 -> 2; else -> 1 }
}
