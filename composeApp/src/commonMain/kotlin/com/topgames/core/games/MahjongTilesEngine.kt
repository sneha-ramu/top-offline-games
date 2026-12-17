package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Mahjong Tiles: a layered heap of tiles; take away two alike that are both free. A tile is free when nothing lies on it
 * and its left or right side is open. Places are in half tiles: a tile at (x, y, z) covers x..x+2 and y..y+2 on layer z.
 * Tile kinds: 0..8 circles, 9..17 bamboo, 18..26 numbers, 27..30 winds, 31..33 dragons (four of each), 34..37 flowers and 38..41 seasons
 * (one of each; any flower goes with any flower, any season with any season).
 */
@Serializable
data class MahjongState(
    val level: Int,
    val layout: Int,
    /** The kind on each place of the layout, for every deal so far: the first, then one more after each shuffle. */
    val deals: List<List<Int>>,
    /** Pairs taken (a * 256 + b), or -1 for a shuffle. */
    val steps: List<Int> = emptyList(),
    val helps: Int = 0,
    val seed: Int = 1,
    val endless: Boolean = false,
    /** Two players take turns, a point for each pair. */
    val friend: Boolean = false,
    val points: List<Int> = listOf(0, 0),
    val turn: Int = 0
)

class MahjongSpot(val x: Int, val y: Int, val z: Int)

object MahjongTiles {
    fun group(kind: Int) = when { kind >= 38 -> 38; kind >= 34 -> 34; else -> kind }
    fun alike(a: Int, b: Int) = group(a) == group(b)

    // ==================== LAYOUTS ====================

    private fun build(name: String, add: MutableList<MahjongSpot>.() -> Unit) = name to buildList(add)
    private fun MutableList<MahjongSpot>.block(x0: Int, y0: Int, cols: Int, rows: Int, z: Int) { for (r in 0 until rows) for (c in 0 until cols) add(MahjongSpot(x0 + c * 2, y0 + r * 2, z)) }
    private fun MutableList<MahjongSpot>.row(x0: Int, y: Int, n: Int, z: Int) { for (c in 0 until n) add(MahjongSpot(x0 + c * 2, y, z)) }

    val Layouts: List<Pair<String, List<MahjongSpot>>> = listOf(
        build("Little pagoda") { block(0, 0, 6, 4, 0); block(2, 2, 4, 2, 1); row(4, 3, 2, 2); add(MahjongSpot(-2, 3, 0)); add(MahjongSpot(12, 3, 0)) },
        build("Tea cup") { row(2, 0, 6, 0); row(0, 2, 8, 0); row(0, 4, 8, 0); row(0, 6, 8, 0); row(2, 8, 6, 0); block(2, 2, 6, 3, 1); block(4, 3, 4, 2, 2); row(5, 4, 2, 3); add(MahjongSpot(-2, 4, 0)); add(MahjongSpot(16, 4, 0)) },
        build("Garden") { block(0, 0, 8, 5, 0); block(2, 1, 6, 3, 1); block(4, 2, 4, 2, 2); row(6, 3, 2, 3); add(MahjongSpot(-2, 4, 0)); add(MahjongSpot(16, 4, 0)); add(MahjongSpot(-2, 0, 0)); add(MahjongSpot(16, 8, 0)) },
        build("Fan") { row(0, 0, 10, 0); row(2, 2, 8, 0); row(4, 4, 6, 0); row(2, 6, 8, 0); row(0, 8, 10, 0); row(2, 0, 8, 1); row(4, 2, 6, 1); row(4, 6, 6, 1); row(2, 8, 8, 1); row(6, 4, 4, 1); row(4, 0, 6, 2); row(6, 8, 4, 2); row(6, 4, 4, 2); row(8, 4, 2, 3) },
        build("Bridge") { row(0, 0, 14, 0); row(0, 2, 14, 0); row(0, 6, 14, 0); row(0, 8, 14, 0); row(4, 4, 6, 0); row(2, 0, 12, 1); row(2, 8, 12, 1); row(4, 2, 10, 1); row(4, 6, 10, 1); row(6, 0, 8, 2); row(6, 8, 8, 2); row(10, 4, 2, 1); row(10, 4, 2, 2) },
        build("Turtle") {
            row(0, 0, 12, 0); row(4, 2, 8, 0); row(2, 4, 10, 0); row(0, 6, 12, 0); row(0, 8, 12, 0); row(2, 10, 10, 0); row(4, 12, 8, 0); row(0, 14, 12, 0)
            add(MahjongSpot(-2, 7, 0)); add(MahjongSpot(24, 7, 0)); add(MahjongSpot(26, 7, 0))
            block(6, 2, 6, 6, 1); block(8, 4, 4, 4, 2); block(10, 6, 2, 2, 3); add(MahjongSpot(11, 7, 4))
        }
    )

    /** Every layout has an even number of tiles. */
    fun spots(layout: Int) = Layouts[layout].second

    // ==================== FREE TILES ====================

    /** Which places are free, given which are still there. */
    fun free(layout: Int, on: BooleanArray): BooleanArray {
        val sp = spots(layout); val out = BooleanArray(sp.size)
        for (i in sp.indices) {
            if (!on[i]) continue; val a = sp[i]; var top = false; var left = false; var right = false
            for (j in sp.indices) {
                if (!on[j] || j == i) continue; val b = sp[j]
                if (b.z == a.z + 1 && abs(b.x - a.x) < 2 && abs(b.y - a.y) < 2) { top = true; break }
                if (b.z == a.z && abs(b.y - a.y) < 2) { if (b.x == a.x - 2) left = true; if (b.x == a.x + 2) right = true }
            }
            out[i] = !top && (!left || !right)
        }
        return out
    }
    fun on(s: MahjongState): BooleanArray { val n = spots(s.layout).size; val on = BooleanArray(n) { true }; for (st in s.steps) if (st >= 0) { on[st / 256] = false; on[st % 256] = false }; return on }
    fun kinds(s: MahjongState) = s.deals.last()
    /** Free pairs that go together. */
    fun pairs(s: MahjongState, on: BooleanArray = on(s)): List<Pair<Int, Int>> {
        val f = free(s.layout, on); val k = kinds(s); val out = ArrayList<Pair<Int, Int>>()
        val idx = f.indices.filter { f[it] }; for (i in idx.indices) for (j in i + 1 until idx.size) if (alike(k[idx[i]], k[idx[j]])) out += idx[i] to idx[j]
        return out
    }
    fun left(s: MahjongState) = on(s).count { it }
    fun cleared(s: MahjongState) = left(s) == 0
    fun stuck(s: MahjongState) = !cleared(s) && pairs(s).isEmpty()

    // ==================== DEALING ====================

    /**
     * Deals kinds to the [places] still on so the heap can always be cleared: takes away two free places at a time from the full heap and
     * gives them a pair; played backwards that is a way to clear it. [pairsOf] are the pairs to give out.
     */
    private fun solvable(layout: Int, onStart: BooleanArray, pairsOf: List<Pair<Int, Int>>, rng: Random): IntArray? {
        val n = onStart.size
        repeat(60) {
            val on = onStart.copyOf(); val out = IntArray(n) { -1 }; val bag = pairsOf.shuffled(rng).toMutableList(); var ok = true
            while (on.any { it }) {
                val f = free(layout, on); val idx = f.indices.filter { f[it] }
                if (idx.size < 2) { ok = false; break }
                // Prefer taking from high up and from the ends, so lower tiles are not left alone and blocked.
                val a = idx.maxBy { spots(layout)[it].z * 10 + rng.nextInt(12) }; val rest = idx.filter { it != a }; val b = rest[rng.nextInt(rest.size)]
                val (ka, kb) = bag.removeAt(bag.size - 1); out[a] = ka; out[b] = kb; on[a] = false; on[b] = false
            }
            if (ok) return out
        }
        return null
    }
    /** Pairs of kinds for a heap of [n] tiles: fewer kinds on small heaps, so they are kind to beginners. */
    private fun kindPairs(n: Int, rng: Random): List<Pair<Int, Int>> {
        val want = n / 2; val groups = (0..33).shuffled(rng).toMutableList(); val out = ArrayList<Pair<Int, Int>>()
        if (want >= 60) { out += 34 to 35; out += 36 to 37; out += 38 to 39; out += 40 to 41 }
        else if (want >= 30) { out += 34 to 36; out += 38 to 40 }
        while (out.size < want) { val g = groups.removeAt(0); out += g to g; if (out.size < want && want > 26) out += g to g }
        return out.take(want)
    }
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false): MahjongState {
        val layout = if (endless || friend) Random(seed).nextInt(2, Layouts.size) else layoutFor(level); val rng = Random(seed)
        val n = spots(layout).size; val deal = solvable(layout, BooleanArray(n) { true }, kindPairs(n, rng), rng)!!
        return MahjongState(level, layout, listOf(deal.toList()), seed = seed, endless = endless, friend = friend)
    }
    fun layoutFor(level: Int) = when { level <= 2 -> 0; level <= 4 -> 1; level <= 7 -> 2; level <= 10 -> 3; level <= 14 -> 4; else -> listOf(5, 4, 5, 3, 5, 2)[(level - 15) % 6] }

    /** Shuffles what is left so it can still be cleared. */
    fun shuffle(s: MahjongState): MahjongState {
        val on = on(s); val k = kinds(s); val rng = Random(s.seed * 31 + s.steps.size)
        val byGroup = on.indices.filter { on[it] }.groupBy { group(k[it]) }.values.flatMap { list -> list.map { k[it] }.chunked(2).map { it[0] to it[1] } }
        val deal = solvable(s.layout, on, byGroup, rng) ?: return s
        val next = k.toMutableList(); for (i in next.indices) if (on[i]) next[i] = deal[i]
        return s.copy(deals = s.deals + listOf(next), steps = s.steps + -1)
    }

    fun take(s: MahjongState, a: Int, b: Int): MahjongState {
        val pts = if (s.friend) s.points.mapIndexed { i, p -> if (i == s.turn) p + 1 else p } else s.points
        return s.copy(steps = s.steps + (minOf(a, b) * 256 + maxOf(a, b)), points = pts, turn = if (s.friend) 1 - s.turn else s.turn)
    }
    fun canUndo(s: MahjongState) = !s.friend && s.steps.isNotEmpty()
    fun undo(s: MahjongState): MahjongState {
        if (s.steps.isEmpty()) return s; val last = s.steps.last()
        return s.copy(steps = s.steps.dropLast(1), deals = if (last < 0) s.deals.dropLast(1) else s.deals, helps = s.helps + 1)
    }

    /** A pair to take that still lets the heap be cleared, found by trying it out a few times. */
    fun hint(s: MahjongState, tries: Int = 24): Pair<Int, Int>? {
        val all = pairs(s); if (all.isEmpty()) return null
        val rng = Random(s.steps.size * 7 + 3)
        for (p in all.sortedBy { (a, b) -> -(spots(s.layout)[a].z + spots(s.layout)[b].z) }) {
            repeat(tries / all.size.coerceAtMost(tries) + 1) {
                var t = take(s, p.first, p.second); var guard = 0
                while (!cleared(t) && guard++ < 100) { val q = pairs(t); if (q.isEmpty()) break; val (a, b) = q[rng.nextInt(q.size)]; t = take(t, a, b) }
                if (cleared(t)) return p
            }
        }
        return all.first()
    }
    /** The computer friend in a race: takes the pair a hint would. */
    fun stars(s: MahjongState) = when { s.helps == 0 && s.deals.size == 1 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: MahjongState) = 100 + spots(s.layout).size * 4 - s.helps.coerceAtMost(10) * 12 - (s.deals.size - 1) * 20
}
