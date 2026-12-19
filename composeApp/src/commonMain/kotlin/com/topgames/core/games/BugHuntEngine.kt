package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.random.Random

/** Something in the garden a bug can hide under: a leaf, stone, flower, log or flower pot. */
@Serializable
data class BugCover(val kind: Int, val x: Float, val y: Float, val size: Float, val turn: Float, val bug: Int = -1, val lifted: Boolean = false)

@Serializable
data class BugHuntState(
    val level: Int = 1,
    val endless: Boolean = false,
    val covers: List<BugCover> = emptyList(),
    /** How many of each bug the bug book asks for (by bug kind). */
    val want: List<Int> = List(BugHunt.BUGS) { 0 },
    val found: List<Int> = List(BugHunt.BUGS) { 0 },
    val gardens: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = level >= 1 && covers.isNotEmpty() && covers.size <= 24 && want.size == BugHunt.BUGS && found.size == BugHunt.BUGS && want.sum() > 0 &&
        covers.all { it.kind in 0 until BugHunt.COVERS && it.bug in -1 until BugHunt.BUGS && it.x in 0f..1f && it.y in 0f..1f } &&
        (0 until BugHunt.BUGS).all { k -> covers.count { it.bug == k && !it.lifted } + found[k] >= want[k] }
}

object BugHunt {
    const val BUGS = 10
    const val COVERS = 5
    val BugNames = listOf("ladybird", "bee", "butterfly", "snail", "caterpillar", "ant", "beetle", "grasshopper", "dragonfly", "worm")
    val CoverNames = listOf("leaf", "stone", "flower", "log", "flower pot")
    /** Bugs that open over the levels: the first ones are the easiest to tell apart. */
    private val Order = listOf(0, 3, 1, 4, 2, 6, 5, 7, 9, 8)

    fun kindsFor(level: Int) = (1 + level / 2).coerceIn(1, 4)
    fun needFor(level: Int) = (2 + level).coerceAtMost(12)
    fun coversFor(level: Int) = (8 + 2 * level).coerceAtMost(20)

    fun new(level: Int, endless: Boolean, seed: Int, gardens: Int = 0): BugHuntState {
        val r = Random(seed); val lv = if (endless) 4 + (gardens % 6) else level
        val pool = Order.take((3 + lv).coerceIn(3, BUGS)).shuffled(r)
        val kinds = pool.take(kindsFor(lv)); val need = needFor(lv)
        val want = IntArray(BUGS); for (k in 0 until need) want[kinds[k % kinds.size]]++
        val n = coversFor(lv)
        // Spread the covers over a jittered grid so none sits on another.
        val cols = 4; val rows = (n + cols - 1) / cols
        val cells = (0 until cols * rows).shuffled(r).take(n)
        val spots = cells.map { c -> val cx = (c % cols + .5f) / cols; val cy = (c / cols + .5f) / rows
            (.06f + .88f * (cx + (r.nextFloat() - .5f) * .22f / cols)) to
                (.055f + .89f * (cy + (r.nextFloat() - .5f) * .16f / rows)) }
        // Bugs: what the book wants, plus one or two friends who just say hello.
        val bugs = ArrayList<Int>(); for (k in 0 until BUGS) repeat(want[k]) { bugs += k }
        repeat(r.nextInt(1, 3)) { bugs += pool.getOrElse(kinds.size + it) { pool[0] } }
        val order = (0 until n).shuffled(r)
        val covers = spots.mapIndexed { i, (x, y) -> BugCover(r.nextInt(COVERS), x, y, .8f + r.nextFloat() * .35f, (r.nextFloat() - .5f) * 50f, bug = -1) }.toMutableList()
        // At least one real stone belongs in every new garden. Keep the
        // random stream and each bug’s cover index unchanged.
        if (covers.none { it.kind == 1 }) {
            val i = order.first()
            covers[i] = covers[i].copy(kind = 1)
        }
        for ((k, b) in bugs.withIndex()) if (k < n) covers[order[k]] = covers[order[k]].copy(bug = b)
        return BugHuntState(level, endless, covers, want.toList(), List(BUGS) { 0 }, gardens, 0, seed)
    }

    /** Lifts a cover. A bug under it is found and goes into the book. */
    fun lift(s: BugHuntState, i: Int): BugHuntState {
        val c = s.covers.getOrNull(i) ?: return s; if (c.lifted) return s
        val found = if (c.bug >= 0) s.found.mapIndexed { k, v -> if (k == c.bug) v + 1 else v } else s.found
        return s.copy(covers = s.covers.mapIndexed { k, v -> if (k == i) v.copy(lifted = true) else v }, found = found)
    }
    /** Puts a lifted cover back down (the bug under it has already gone into the book). */
    fun lower(s: BugHuntState, i: Int): BugHuntState {
        val c = s.covers.getOrNull(i) ?: return s; if (!c.lifted) return s
        return s.copy(covers = s.covers.mapIndexed { k, v -> if (k == i) v.copy(lifted = false, bug = -1) else v })
    }
    fun cover(s: BugHuntState, x: Float, y: Float, r: Float): Int = s.covers.indices.reversed().filter { !s.covers[it].lifted }.minByOrNull { hypot(s.covers[it].x - x, s.covers[it].y - y) }
        ?.takeIf { hypot(s.covers[it].x - x, s.covers[it].y - y) < r * s.covers[it].size } ?: -1

    fun got(s: BugHuntState, k: Int) = minOf(s.found[k], s.want[k])
    fun done(s: BugHuntState) = (0 until BUGS).all { s.found[it] >= s.want[it] }
    fun progress(s: BugHuntState) = (0 until BUGS).sumOf { got(s, it) } / s.want.sum().toFloat()
    fun won(s: BugHuntState) = !s.endless && done(s)
    fun stars(s: BugHuntState) = if (s.hints == 0) 3 else if (s.hints <= 2) 2 else 1
    /** A cover hiding a bug the book still wants. */
    fun hint(s: BugHuntState): Int = s.covers.indices.firstOrNull { !s.covers[it].lifted && s.covers[it].bug >= 0 && s.found[s.covers[it].bug] < s.want[s.covers[it].bug] } ?: -1
    fun nextGarden(s: BugHuntState, seed: Int) = new(s.level, true, seed, s.gardens + 1).copy(hints = s.hints)
    fun wanted(s: BugHuntState) = (0 until BUGS).filter { s.want[it] > 0 }
}
