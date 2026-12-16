package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** [power] 1 is the tile 2, 2 is 4, 11 is 2048. */
@Serializable
data class ClayTile(val id: Int, val cell: Int, val power: Int) { val value get() = 1 shl power }

@Serializable
data class ClayPast(val tiles: List<ClayTile>, val score: Int)

@Serializable
data class Tile2048State(
    val level: Int,
    val tiles: List<ClayTile>,
    val side: Int = 4,
    /** The tile to make, and how many of it. 0 in endless. */
    val goal: Int = 0,
    val count: Int = 1,
    val score: Int = 0,
    val moves: Int = 0,
    val nextId: Int = 1,
    val past: List<ClayPast> = emptyList(),
    val undos: Int = 5,
    val breaks: Int = 2,
    val mixes: Int = 1,
    val helps: Int = 0,
    val top: Int = 1,
    val seed: Int = 1,
    val endless: Boolean = false
)

enum class ClayWay(val dx: Int, val dy: Int) { LEFT(-1, 0), RIGHT(1, 0), UP(0, -1), DOWN(0, 1) }

/** What a swipe did: where every old tile went, which met, and what is new. */
class ClayMove(val state: Tile2048State, val to: Map<Int, Int>, val merged: List<ClayTile>, val born: ClayTile?, val points: Int)

object Tile2048 {
    class Plan(val side: Int, val goal: Int, val count: Int, val start: List<Int>)

    fun plan(level: Int): Plan = when (level) {
        1 -> Plan(4, 6, 1, listOf(1, 2)); 2 -> Plan(4, 7, 1, listOf(1, 2)); 3 -> Plan(4, 8, 1, listOf(3, 2)); 4 -> Plan(3, 5, 1, listOf(1, 1)); 5 -> Plan(4, 8, 2, listOf(6, 4))
        6 -> Plan(5, 9, 1, listOf(5, 4, 3)); 7 -> Plan(4, 9, 1, listOf(6, 5)); 8 -> Plan(3, 6, 1, listOf(3, 1)); 9 -> Plan(4, 10, 1, listOf(8, 6, 5)); 10 -> Plan(4, 10, 1, listOf(6, 4))
        else -> when (level % 7) {
            0 -> Plan(3, 6, 1, listOf(2, 1)); 1 -> Plan(4, 10, 1, listOf(8, 7, 3)); 2 -> Plan(5, 11, 1, listOf(9, 7, 5)); 3 -> Plan(4, 9, 2, listOf(8, 4))
            4 -> Plan(4, 11, 1, listOf(10, 8, 4)); 5 -> Plan(5, 10, 2, listOf(8, 8, 4)); else -> Plan(4, 10, 1, listOf(7, 2))
        }
    }

    fun new(level: Int, seed: Int, endless: Boolean = false): Tile2048State {
        val p = if (endless) Plan(4, 0, 1, listOf(1, 1)) else plan(level); val rng = Random(seed * 31L + level); val cells = (0 until p.side * p.side).shuffled(rng)
        val tiles = p.start.mapIndexed { i, v -> ClayTile(i + 1, cells[i], v) }
        return Tile2048State(level, tiles, p.side, p.goal, p.count, nextId = tiles.size + 1, top = p.start.max(), seed = seed, endless = endless)
    }

    fun won(s: Tile2048State) = !s.endless && s.tiles.count { it.power >= s.goal } >= s.count
    fun stuck(s: Tile2048State) = ClayWay.entries.none { slide(s, it) != null }
    fun lost(s: Tile2048State) = stuck(s) && !won(s) && (s.undos <= 0 || s.past.isEmpty()) && s.breaks <= 0 && s.mixes <= 0
    fun stars(s: Tile2048State) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }

    private class Slide(val to: Map<Int, Int>, val tiles: List<ClayTile>, val merged: List<ClayTile>, val nextId: Int)
    private fun slide(s: Tile2048State, way: ClayWay): Slide? {
        val n = s.side; val at = arrayOfNulls<ClayTile>(n * n); s.tiles.forEach { at[it.cell] = it }
        val to = HashMap<Int, Int>(); val out = ArrayList<ClayTile>(); val merged = ArrayList<ClayTile>(); var id = s.nextId; var changed = false
        for (lane in 0 until n) {
            // Cells from the wall the tiles run towards.
            val cells = (0 until n).map { k -> when (way) { ClayWay.LEFT -> lane * n + k; ClayWay.RIGHT -> lane * n + n - 1 - k; ClayWay.UP -> k * n + lane; ClayWay.DOWN -> (n - 1 - k) * n + lane } }
            var place = 0; var wait: ClayTile? = null
            for (c in cells) {
                val t = at[c] ?: continue; val w = wait
                if (w != null && w.power == t.power) { val cell = cells[place - 1]; to[t.id] = cell; val m = ClayTile(id++, cell, t.power + 1); out.removeAll { it.id == w.id }; out += m; merged += m; wait = null; changed = true }
                else { val cell = cells[place++]; to[t.id] = cell; if (cell != t.cell) changed = true; val m = t.copy(cell = cell); out += m; wait = m }
            }
        }
        return if (changed) Slide(to, out, merged, id) else null
    }

    fun move(s: Tile2048State, way: ClayWay): ClayMove? {
        val d = slide(s, way) ?: return null; val rng = Random(s.seed * 1_000_003L + s.moves * 7919L + s.nextId * 31L + s.undos)
        val free = (0 until s.side * s.side) - d.tiles.map { it.cell }.toSet(); val born = ClayTile(d.nextId, free.random(rng), if (rng.nextInt(10) == 0) 2 else 1); val points = d.merged.sumOf { it.value }
        val tiles = d.tiles + born
        return ClayMove(s.copy(tiles = tiles, score = s.score + points, moves = s.moves + 1, nextId = d.nextId + 1, past = (s.past + ClayPast(s.tiles, s.score)).takeLast(8), top = maxOf(s.top, tiles.maxOf { it.power })), d.to, d.merged, born, points)
    }

    fun undo(s: Tile2048State): Tile2048State? { val p = s.past.lastOrNull() ?: return null; if (s.undos <= 0) return null; return s.copy(tiles = p.tiles, score = p.score, past = s.past.dropLast(1), undos = s.undos - 1, helps = s.helps + 1) }
    /** Takes one tile off the board. The last two stay. */
    fun smash(s: Tile2048State, cell: Int): Tile2048State? { val t = s.tiles.firstOrNull { it.cell == cell } ?: return null; if (s.breaks <= 0 || s.tiles.size <= 2) return null; return s.copy(tiles = s.tiles - t, breaks = s.breaks - 1, helps = s.helps + 1, past = emptyList()) }
    /** Lays the tiles out afresh, large ones along one edge, so there is always room to go on. */
    fun mix(s: Tile2048State): Tile2048State? {
        if (s.mixes <= 0) return null; val n = s.side; val snake = (0 until n * n).map { i -> val r = i / n; r * n + if (r % 2 == 0) i % n else n - 1 - i % n }
        return s.copy(tiles = s.tiles.sortedByDescending { it.power }.mapIndexed { i, t -> t.copy(cell = snake[i]) }, mixes = s.mixes - 1, helps = s.helps + 1, past = emptyList())
    }

    /** A steady way to play: keep order, keep room. Used to test the levels. */
    fun advice(s: Tile2048State, deep: Int = 1): ClayWay? {
        val n = s.side
        fun worth(t: List<ClayTile>): Double { val g = IntArray(n * n); t.forEach { g[it.cell] = it.power }; var order = 0.0; var rough = 0.0; var i = 0; while (i < n * n) { val r = i / n; val c = r * n + if (r % 2 == 0) i % n else n - 1 - i % n; order += (1 shl g[c]).toDouble() * (if (g[c] == 0) 0.0 else 1.0) * POWERS[i]; if (i % n < n - 1) rough += kotlin.math.abs(g[i] - g[i + 1]); if (i < n * n - n) rough += kotlin.math.abs(g[i] - g[i + n]); i++ }; return order + (n * n - t.size) * 18.0 * (1 shl (s.top - 4).coerceAtLeast(0)).toDouble() * .12 - rough * (1 shl (s.top - 5).coerceAtLeast(0)).toDouble() * .25 }
        fun look(x: Tile2048State, d: Int): Double = ClayWay.entries.maxOf { w -> val m = slide(x, w); if (m == null) -1e9 else { val rest = (0 until n * n) - m.tiles.map { it.cell }.toSet(); if (d == 0 || rest.isEmpty()) worth(m.tiles) else { val some = if (rest.size > 4) rest.filterIndexed { i, _ -> i % (rest.size / 3) == 0 } else rest; some.sumOf { c -> look(x.copy(tiles = m.tiles + ClayTile(-1 - c, c, 1), nextId = m.nextId), d - 1) } / some.size } } }
        return ClayWay.entries.mapNotNull { w -> slide(s, w)?.let { m -> val rest = (0 until n * n) - m.tiles.map { it.cell }.toSet(); w to (if (deep == 0) worth(m.tiles) else rest.sumOf { c -> look(s.copy(tiles = m.tiles + ClayTile(-1, c, 1), nextId = m.nextId), deep - 1) } / rest.size) } }.maxByOrNull { it.second }?.first
    }
    private val POWERS = DoubleArray(36) { i -> var v = 1.0; repeat(i) { v *= .62 }; v }
}
