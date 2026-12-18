package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Ring Tower: move a stack of rings from post to post, one ring at a time, never a bigger ring on a smaller one.
 * [cells] holds the post (0, 1 or 2) of every ring, smallest ring first. [goal] is the post the whole tower must end on.
 * [best] is the fewest moves from [start], so the player can see how close they came.
 */
@Serializable
data class RingTowerState(
    val level: Int, val endless: Boolean, val n: Int, val goal: Int, val start: List<Int>, val best: Int,
    val cells: List<Int> = start, val moves: Int = 0, val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object RingTower {
    val PostNames = listOf("left", "middle", "right")

    /** The smallest ring on [post], or -1 when it is empty. */
    fun top(cells: List<Int>, post: Int): Int = cells.indexOfFirst { it == post }
    fun top(s: RingTowerState, post: Int) = top(s.cells, post)
    /** The rings on [post], biggest (bottom) first. */
    fun stack(s: RingTowerState, post: Int): List<Int> = s.cells.indices.filter { s.cells[it] == post }.reversed()
    fun canMove(s: RingTowerState, from: Int, to: Int): Boolean { if (from == to) return false; val r = top(s, from); if (r < 0) return false; val t = top(s, to); return t < 0 || t > r }
    fun won(s: RingTowerState) = s.cells.all { it == s.goal }

    fun move(s: RingTowerState, from: Int, to: Int): RingTowerState {
        if (!canMove(s, from, to)) return s
        val r = top(s, from); val (c, l) = s.log.move(s.cells, mapOf(r to to)); return s.copy(cells = c, log = l, moves = s.moves + 1)
    }
    fun undo(s: RingTowerState): RingTowerState { val (c, l) = s.log.undo(s.cells) ?: return s; return s.copy(cells = c, log = l, moves = s.moves - 1) }
    fun redo(s: RingTowerState): RingTowerState { val (c, l) = s.log.redo(s.cells) ?: return s; return s.copy(cells = c, log = l, moves = s.moves + 1) }
    fun restart(s: RingTowerState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, moves = 0) }

    fun stars(s: RingTowerState) = when { s.moves <= s.best -> 3; s.moves <= s.best + s.best / 4 + 2 -> 2; else -> 1 }
    fun score(s: RingTowerState) = (s.n * 15 + s.best / 3 - (s.moves - s.best).coerceAtLeast(0) / 2 - s.hints * 8).coerceAtLeast(15)

    // ==================== THE FEWEST MOVES ====================

    /** Fewest moves that bring every ring to post [t]. Works from any legal position: the biggest ring that is out of place decides. */
    fun fewest(cells: List<Int>, t: Int): Int {
        var target = t; var sum = 0L
        for (k in cells.indices.reversed()) {
            if (cells[k] == target) continue
            sum += 1L shl k; target = 3 - cells[k] - target
        }
        return sum.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
    /** The first move on the shortest way to [t], as (from, to), or null when the tower is already there. */
    fun nextMove(cells: List<Int>, t: Int): Pair<Int, Int>? {
        var target = t; var want: Pair<Int, Int>? = null
        for (k in cells.indices.reversed()) {
            if (cells[k] == target) continue
            // Ring k must go to `target`; everything smaller has to be out of the way first, on the third post.
            want = cells[k] to target; target = 3 - cells[k] - target
        }
        return want
    }

    // ==================== MAKING ====================

    class Plan(val n: Int, val scattered: Boolean, val goal: Int)
    fun plan(level: Int): Plan {
        val n = when { level <= 2 -> 3; level <= 5 -> 4; level <= 9 -> 5; level <= 14 -> 6; level <= 20 -> 7; level <= 30 -> 8; level <= 45 -> 9; else -> 10 }
        // From level 4 every third level starts with the rings spread over the posts, and some towers go to the middle post.
        val scattered = level >= 4 && level % 3 == 1
        val goal = if (level >= 6 && level % 5 == 3) 1 else 2
        return Plan(if (scattered) (n + 1).coerceAtMost(10) else if (level > 30 && level % 3 == 2) (n - 2).coerceAtLeast(7) else n, scattered, goal)
    }

    /** Rings spread over the posts in a legal way (every ring may sit on any post: the bigger ones are always below), not already at the goal. */
    private fun scatter(n: Int, goal: Int, rng: Random): List<Int> {
        while (true) {
            val c = List(n) { rng.nextInt(3) }
            // A good spread: something on every post, the biggest ring away from the goal and a fair way to go.
            if ((0..2).all { p -> p in c } && c[n - 1] != goal && fewest(c, goal) >= (1 shl (n - 1)) / 2) return c
        }
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, rings: Int = 0, scattered: Boolean? = null, goal: Int = -1, done: Int = 0, points: Int = 0): RingTowerState {
        val p = plan(level); val rng = Random(seed)
        val n = if (rings > 0) rings.coerceIn(3, 10) else p.n; val sc = scattered ?: p.scattered; val g = if (goal in 0..2) goal else p.goal
        val start = if (sc) scatter(n, g, rng) else List(n) { if (g == 0) 2 else 0 }
        return RingTowerState(level, endless, n, g, start, fewest(start, g), done = done, points = points)
    }

    /** Endless: each tower a new start; [rings] 0 means a size that grows gently with the towers done. */
    fun endless(seed: Int, rings: Int, done: Int, points: Int): RingTowerState {
        val rng = Random(seed); val n = if (rings in 3..10) rings else (4 + done / 3).coerceAtMost(8)
        return new(1, seed, true, n, rng.nextInt(3) == 0, if (rng.nextInt(4) == 0) 1 else 2, done, points)
    }

    // ==================== HINTS ====================

    fun hint(s: RingTowerState): LogicHint? {
        val (from, to) = nextMove(s.cells, s.goal) ?: return null
        val r = top(s, from)
        val words = when {
            r == s.n - 1 -> "The way is clear. Move the biggest ring to the ${PostNames[to]} post."
            r == 0 -> "Move the smallest ring to the ${PostNames[to]} post."
            else -> "Move this ring to the ${PostNames[to]} post."
        }
        return LogicHint(words, setOf(from), setOf(to), to)
    }
}
