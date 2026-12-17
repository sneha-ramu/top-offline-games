package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/**
 * Tile Triple: a 3D pile of thick stone tiles. A tile is free when no tile lies on it. Tap a free tile to move it into
 * the tray of seven; three alike in the tray clear away. Clear the pile to win; a full tray with no three alike ends it.
 * Tiles sit on a grid of half steps ([gx], [gy] count halves of a tile) so upper layers can rest across two below.
 * Every pile is made by taking tiles off in a random order that is always legal and giving them kinds in threes along
 * that order, so there is always a way through.
 */
@Serializable data class PileTile(val id: Int, val gx: Int, val gy: Int, val z: Int, val kind: Int)

@Serializable data class TilePileState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val tiles: List<PileTile> = emptyList(), val tray: List<PileTile> = emptyList(), val past: List<Int> = emptyList(),
    val total: Int = 0, val kinds: Int = 3, val undos: Int = 3, val hints: Int = 3, val shuffles: Int = 1, val helps: Int = 0,
    val cleared: Int = 0, val piles: Int = 0, val score: Int = 0, val shape: Int = 0
) {
    val isUsable get() = level >= 1 && total >= 3 && total % 3 == 0 && tray.size <= TilePile.TRAY && tiles.size + tray.size + cleared == total
}

/** What a tap did: the tile, the tray after it went in (before any clear), and the three that clear, if any. */
data class PileTake(val state: TilePileState, val tile: PileTile, val slot: Int, val trio: List<PileTile>, val points: Int)

object TilePile {
    const val TRAY = 7; const val KINDS = 12

    fun covers(a: PileTile, b: PileTile) = b.z == a.z + 1 && abs(a.gx - b.gx) < 2 && abs(a.gy - b.gy) < 2
    fun free(tiles: List<PileTile>, t: PileTile) = tiles.none { covers(t, it) }
    fun freeTiles(tiles: List<PileTile>) = tiles.filter { free(tiles, it) }

    /** Tiles and kinds for a level: a gentle climb, then long piles with all twelve kinds. */
    fun size(n: Int) = (3 * (6 + n * 1.3f).toInt()).coerceAtMost(99)
    fun kindsFor(n: Int) = min(KINDS, 3 + (n + 1) / 2)
    fun endlessSize(piles: Int) = size(6 + piles * 3)

    fun new(level: Int, endless: Boolean, seed: Int): TilePileState {
        val n = if (endless) 6 else level; val s = if (endless) seed else level * 4421 + 13
        return build(n, s, endless, level, 0, 0)
    }
    fun nextPile(s: TilePileState): TilePileState = build(6 + (s.piles + 1) * 3, s.seed + (s.piles + 1) * 7919, true, s.level, s.piles + 1, s.score)

    private fun build(n: Int, seed: Int, endless: Boolean, level: Int, piles: Int, score: Int): TilePileState {
        val r = Random(seed); val count = size(n); val shape = r.nextInt(5)
        val spots = shapeSpots(count, shape, r)
        val kinds = kindsFor(n)
        // Take tiles off in a random legal order, then give kinds in threes along that order (within small windows).
        val left = spots.toMutableList(); val order = ArrayList<PileTile>()
        while (left.isNotEmpty()) { val f = freeTiles(left); val t = f[r.nextInt(f.size)]; order += t; left.remove(t) }
        val window = if (n < 8) 6 else 9
        val kindOf = HashMap<Int, Int>()
        var i = 0; while (i < order.size) { val chunk = order.subList(i, min(order.size, i + window)); val bag = ArrayList<Int>()
            for (k in 0 until chunk.size / 3) { val kind = r.nextInt(kinds); repeat(3) { bag += kind } }
            bag.shuffle(r); chunk.forEachIndexed { j, t -> kindOf[t.id] = bag[j] }; i += window }
        val tiles = spots.map { it.copy(kind = kindOf[it.id] ?: 0) }
        return TilePileState(level, endless, seed, tiles, total = tiles.size, kinds = kinds, piles = piles, score = score, shape = shape)
    }

    /** Places [count] tiles in layers: a wide base, smaller layers resting on it. Every upper tile rests on a tile below. */
    private fun shapeSpots(count: Int, shape: Int, r: Random): List<PileTile> {
        val out = ArrayList<PileTile>(); var id = 0
        val taken = HashSet<Triple<Int, Int, Int>>()
        fun fits(gx: Int, gy: Int, z: Int) = out.none { it.z == z && abs(it.gx - gx) < 2 && abs(it.gy - gy) < 2 }
        fun rests(gx: Int, gy: Int, z: Int) = z == 0 || out.any { it.z == z - 1 && abs(it.gx - gx) < 2 && abs(it.gy - gy) < 2 }
        // The base: a shape on whole steps around the middle.
        val base = (count * .36f).toInt().coerceIn(6, 36); val radius = when (shape) { 0 -> 2.2f; 1 -> 2.6f; 2 -> 3.0f; 3 -> 2.4f; else -> 2.8f }
        val ring = ArrayList<Pair<Int, Int>>()
        for (y in -5..5) for (x in -5..5) { val fx = x.toFloat(); val fy = y.toFloat(); val inside = when (shape) {
            0 -> abs(fx) + abs(fy) <= radius + base / 12f                       // diamond
            1 -> fx * fx + fy * fy <= (radius + base / 14f) * (radius + base / 14f) // round
            2 -> abs(fx) <= 1.2f + base / 16f || abs(fy) <= .6f + base / 24f        // cross
            3 -> abs(fx) <= 1.5f + base / 18f && abs(fy) <= 1.5f + base / 18f       // square
            else -> fx * fx + fy * fy <= (radius + base / 14f) * (radius + base / 14f) && fx * fx + fy * fy >= 1.2f // ring
        }; if (inside) ring += x to y }
        val ringKey = ring.associateWith { (x, y) -> x * x + y * y + r.nextFloat() }; ring.sortBy { ringKey[it] }
        for ((x, y) in ring.take(base)) { out += PileTile(id++, x * 2, y * 2, 0, 0) }
        // Upper layers: try spots over the pile, nearer the middle first, on half steps for upper layers.
        var z = 1
        while (out.size < count && z < 12) {
            val below = out.filter { it.z == z - 1 }; if (below.isEmpty()) break
            val cands = HashSet<Pair<Int, Int>>(); for (b in below) for (dx in -1..1) for (dy in -1..1) cands += (b.gx + dx) to (b.gy + dy)
            val list = cands.filter { (gx, gy) -> rests(gx, gy, z) }.shuffled(r).map { it to (it.first * it.first + it.second * it.second + r.nextInt(6)) }.sortedBy { it.second }.map { it.first }
            var placed = 0
            for ((gx, gy) in list) { if (out.size >= count) break; if (placed > below.size) break
                if (fits(gx, gy, z) && taken.add(Triple(gx, gy, z))) {
                    // Upper tiles prefer to rest on two or more below, like a real pile.
                    val under = below.count { abs(it.gx - gx) < 2 && abs(it.gy - gy) < 2 }; if (under < 2 && z > 0 && r.nextFloat() < .7f) continue
                    out += PileTile(id++, gx, gy, z, 0); placed++ } }
            if (placed == 0) break; z++
        }
        // Anything still missing goes around the base.
        var extra = 0
        while (out.size < count) { val a = extra * 2.399f; val rr = 3.4f + extra * .35f; val gx = (kotlin.math.cos(a) * rr).toInt() * 2; val gy = (kotlin.math.sin(a) * rr).toInt() * 2; extra++
            if (fits(gx, gy, 0)) out += PileTile(id++, gx, gy, 0, 0); if (extra > 400) break }
        // Keep a whole number of threes.
        while (out.size % 3 != 0) { val top = out.filter { t -> out.none { covers(t, it) } }.maxBy { it.z }; out.remove(top) }
        return out
    }

    /** Moves a free tile into the tray, next to others of its kind. Clears three alike. Null when the tile is not free or the game is over. */
    fun take(s: TilePileState, id: Int): PileTake? {
        if (over(s)) return null
        val t = s.tiles.firstOrNull { it.id == id } ?: return null; if (!free(s.tiles, t)) return null
        val tray = s.tray.toMutableList(); val last = tray.indexOfLast { it.kind == t.kind }; val slot = if (last >= 0) last + 1 else tray.size; tray.add(slot, t)
        val alike = tray.filter { it.kind == t.kind }
        val trio = if (alike.size >= 3) alike.take(3) else emptyList()
        val after = if (trio.isNotEmpty()) tray.filter { it !in trio } else tray
        val points = if (trio.isNotEmpty()) 30 + 5 * (s.cleared / 3) else 0
        val st = s.copy(tiles = s.tiles - t, tray = after, past = if (trio.isEmpty()) s.past + t.id else s.past.filter { p -> trio.none { it.id == p } }, cleared = s.cleared + trio.size, score = s.score + points)
        return PileTake(st, t, slot, trio, points)
    }

    /** Puts the newest tile still in the tray back where it was. */
    fun undo(s: TilePileState): TilePileState? {
        if (s.undos <= 0) return null; val id = s.past.lastOrNull() ?: return null; val t = s.tray.firstOrNull { it.id == id } ?: return null
        return s.copy(tiles = s.tiles + t, tray = s.tray - t, past = s.past.dropLast(1), undos = s.undos - 1, helps = s.helps + 1)
    }

    /** Deals the kinds left on the pile out again, keeping a sure way through when one can be found. */
    fun shuffle(s: TilePileState, seed: Int): TilePileState? {
        if (s.shuffles <= 0 || s.tiles.size < 2) return null
        val r = Random(seed); val kinds = s.tiles.map { it.kind }.toMutableList()
        var best: List<PileTile>? = null
        repeat(30) { kinds.shuffle(r); val t = s.tiles.mapIndexed { i, x -> x.copy(kind = kinds[i]) }; if (best == null) best = t; if (solvable(s.copy(tiles = t), 4000)) { best = t; return s.copy(tiles = t, shuffles = s.shuffles - 1, helps = s.helps + 1) } }
        return s.copy(tiles = best!!, shuffles = s.shuffles - 1, helps = s.helps + 1)
    }

    fun won(s: TilePileState) = s.tiles.isEmpty() && s.tray.isEmpty()
    fun lost(s: TilePileState) = s.tray.size >= TRAY
    fun over(s: TilePileState) = won(s) || lost(s)

    /** A good free tile for Hint: one that finishes three in the tray, else one whose kind can make three soonest. */
    fun hint(s: TilePileState): Int? {
        val free = freeTiles(s.tiles); if (free.isEmpty()) return null
        solve(s, 6000)?.firstOrNull()?.let { return it }
        val inTray = s.tray.groupingBy { it.kind }.eachCount()
        return free.maxByOrNull { (inTray[it.kind] ?: 0) * 10 + free.count { o -> o.kind == it.kind } }?.id
    }

    /** True when some order of taps clears the pile (searched up to [budget] steps). */
    fun solvable(s: TilePileState, budget: Int = 20000) = won(s) || solve(s, budget) != null

    /** A whole way through as tile ids, found by a depth-first search that tries tiles finishing a set first. */
    fun solve(s: TilePileState, budget: Int = 20000): List<Int>? {
        var left = budget; val seen = HashSet<String>(); val path = ArrayList<Int>()
        fun go(st: TilePileState): Boolean {
            if (won(st)) return true; if (lost(st) || left-- <= 0) return false
            val key = st.tiles.map { it.id }.sorted().joinToString(",") + "|" + st.tray.map { it.kind }.sorted().joinToString(","); if (!seen.add(key)) return false
            val inTray = st.tray.groupingBy { it.kind }.eachCount()
            val free = freeTiles(st.tiles).sortedByDescending { (inTray[it.kind] ?: 0) * 4 + it.z }
            for (t in free) { val n = take(st, t.id) ?: continue; path += t.id; if (go(n.state)) return true; path.removeAt(path.size - 1); if (left <= 0) return false }
            return false
        }
        return if (go(s) && path.isNotEmpty()) path else null
    }

    fun stars(s: TilePileState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
}
