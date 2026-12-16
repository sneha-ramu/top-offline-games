package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Classic Snake on a garden of 12 by 17 squares. The snake really glides: in every square it runs on a straight line or a
 * quarter bend from one side to the other, and [SnakeRun.f] says how far it has come. Up to two turns are remembered.
 * Before anything blocked it waits a moment, so a late turn still counts.
 * Levels: eat enough fruit. A bump only stops the snake until another way is chosen; stars are for bumping seldom. If there is no
 * way out at all the snake lets go of its tail. Endless: it goes on until the first bump; a very long snake sheds its skin.
 */
@Serializable data class SnakeState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val walls: Boolean = true, val cells: List<Int> = emptyList(), val dir: Int = 1, val grow: Int = 0,
    val eaten: Int = 0, val points: Int = 0, val bumps: Int = 0, val sheds: Int = 0, val fruit: Int = -1, val kind: Int = 0, val gold: Int = -1, val goldFor: Int = 0, val moves: Int = 0
) { val isUsable get() = level >= 1 && cells.size >= 2 && cells.all { it in 0 until Snake.CELLS } && cells.toSet().size == cells.size && dir in 0..3 && eaten >= 0 && points >= 0 && (fruit == -1 || fruit in 0 until Snake.CELLS) && (gold == -1 || gold in 0 until Snake.CELLS) }

enum class SnakeEvent { TURN, EAT, GOLD, BUMP, SLIP, SHED, WON, OVER }
enum class SnakeBlock { NONE, STONE, FLOWERS, BUSH, WATER, LOG }

object Snake {
    const val COLS = 12; const val ROWS = 17; const val CELLS = COLS * ROWS; const val SHED_AT = 88; private const val START = ROWS - 3
    /** up, right, down, left */
    val DX = intArrayOf(0, 1, 0, -1); val DY = intArrayOf(-1, 0, 1, 0)
    fun at(x: Int, y: Int) = y * COLS + x
    /** The square next to [c], or -1 behind a wall. */
    fun beside(c: Int, d: Int, walls: Boolean): Int { val x = c % COLS + DX[d]; val y = c / COLS + DY[d]; return if (x in 0 until COLS && y in 0 until ROWS) at(x, y) else if (walls) -1 else at(x.mod(COLS), y.mod(ROWS)) }
    fun goal(level: Int) = min(24, 6 + (level - 1) / 2)
    fun speed(s: SnakeState) = if (s.endless) min(8.4f, 5f + s.eaten * .06f) else min(7.6f, 4.8f + s.level * .05f) + min(.8f, s.eaten * .04f)
    fun stars(bumps: Int) = if (bumps == 0) 3 else if (bumps <= 2) 2 else 1

    /** What grows in the garden of a level: always the same on both sides, one open space, no blind ends. */
    fun garden(s: SnakeState): Array<SnakeBlock> {
        if (s.endless || s.level == 1) return Array(CELLS) { SnakeBlock.NONE }
        for (go in 0 until 60) { val g = plant(Random(s.level * 6151L + go * 97L), s.level); if (good(g)) return g }
        return Array(CELLS) { SnakeBlock.NONE }
    }
    private fun plant(r: Random, level: Int): Array<SnakeBlock> {
        val g = Array(CELLS) { SnakeBlock.NONE }; val room = min(34, 4 + level * 2); var used = 0; val kinds = SnakeBlock.entries.drop(1).shuffled(r); val whole = r.nextBoolean(); var go = 0
        fun put(cells: List<Pair<Int, Int>>, k: SnakeBlock): Boolean { val all = cells.flatMap { (x, y) -> if (whole) listOf(x to y, COLS - 1 - x to ROWS - 1 - y) else listOf(x to y, COLS - 1 - x to y) }.distinct()
            if (all.any { (x, y) -> x !in 0 until COLS || y !in 0 until ROWS || y in START - 1..START && x < 8 || g[at(x, y)] != SnakeBlock.NONE }) return false; if (used + all.size > room) return false; for ((x, y) in all) g[at(x, y)] = k; used += all.size; return true }
        while (used < room - 1 && go++ < 40) { val k = kinds[min(kinds.lastIndex, go % 3)]; val x = 1 + r.nextInt(5); val y = 1 + r.nextInt(ROWS - 2)
            val shape = when (k) {
                SnakeBlock.WATER -> if (level > 5) listOf(x to y, x + 1 to y, x to y + 1, x + 1 to y + 1) + (if (r.nextBoolean()) listOf(x + 2 to y, x + 2 to y + 1) else emptyList()) else listOf(x to y, x + 1 to y, x to y + 1, x + 1 to y + 1)
                SnakeBlock.LOG -> List(2 + r.nextInt(3)) { x + it to y }
                SnakeBlock.BUSH -> if (r.nextBoolean()) List(2 + r.nextInt(min(4, 1 + level / 4))) { x to y + it } else listOf(x to y, x + 1 to y, x to y + 1)
                SnakeBlock.FLOWERS -> if (r.nextBoolean()) listOf(x to y, x + 1 to y) else listOf(x to y, x to y + 1)
                else -> listOf(x to y) }
            put(shape, k) }
        return g
    }
    fun good(g: Array<SnakeBlock>): Boolean {
        val free = g.indices.filter { g[it] == SnakeBlock.NONE }; if (free.any { c -> (0..3).count { d -> beside(c, d, true).let { it >= 0 && g[it] == SnakeBlock.NONE } } < 2 }) return false
        val seen = HashSet<Int>(); val todo = ArrayDeque<Int>(); todo += free.first(); seen += free.first(); while (todo.isNotEmpty()) { val c = todo.removeFirst(); for (d in 0..3) { val n = beside(c, d, true); if (n >= 0 && g[n] == SnakeBlock.NONE && seen.add(n)) todo += n } }
        return seen.size == free.size
    }
    fun new(level: Int, endless: Boolean, seed: Int, walls: Boolean): SnakeState { val y = START; return SnakeState(level, endless, if (endless) seed else level * 271 + 3, walls, listOf(at(4, y), at(3, y), at(2, y), at(1, y)), 1).let { s -> val r = SnakeRun(s); r.toState() } }
}

class SnakeRun(val start: SnakeState) {
    class Happening(val event: SnakeEvent, val cell: Int, val kind: Int = 0)
    val garden = Snake.garden(start); val cells = ArrayDeque(start.cells); val events = ArrayList<Happening>()
    /** Where the snake leaves the square it is in. */
    var dir = start.dir; private set
    var f = .5f; private set
    var grow = start.grow; private set
    /** The end of the tail rests while the snake grows. */
    var still = false; private set
    var walls = start.walls
    var eaten = start.eaten; private set
    var points = start.points; private set
    var bumps = start.bumps; private set
    var sheds = start.sheds; private set
    var fruit = start.fruit; private set
    var kind = start.kind; private set
    var gold = start.gold; private set
    var goldFor = start.goldFor; private set
    var moves = start.moves; private set
    /** It has bumped and waits for another way. */
    var dizzy = false; private set
    var done = false; private set
    var over = false; private set
    private val turns = ArrayDeque<Int>(); private var hold = -.7f
    /** Where the head was before a late turn, so the picture can glide there instead of jumping. */
    var slipX = 0f; private set
    var slipY = 0f; private set
    var bends = 0; private set
    /** False while it waits in front of something. */
    var moving = false; private set

    val goal get() = Snake.goal(start.level)
    val speed get() = Snake.speed(start.copy(eaten = eaten))
    private fun rng(salt: Int) = Random(start.seed * 131L + eaten * 7919L + salt + sheds * 31L)
    init { for (c in cells) garden[c] = SnakeBlock.NONE; if (fruit < 0) drop() }

    fun blocked(c: Int) = c < 0 || garden[c] != SnakeBlock.NONE || cells.indexOf(c).let { i -> i >= 0 && !(i == cells.size - 1 && grow == 0) }
    private fun from() = entry(0)
    /** The side of square [i] the snake came in by, as the direction it was moving. */
    fun entry(i: Int): Int { if (i >= cells.size - 1) return exit(i); val a = cells[i + 1]; val b = cells[i]; return (0..3).firstOrNull { Snake.beside(a, it, false) == b } ?: dir }
    fun exit(i: Int): Int = if (i == 0) dir else { val a = cells[i]; val b = cells[i - 1]; (0..3).firstOrNull { Snake.beside(a, it, false) == b } ?: dir }

    /** Remembers a turn. Turning straight back is not possible. */
    fun turn(d: Int) {
        if (done || over) return; val last = turns.lastOrNull() ?: dir
        if (dizzy) { val back = (from() + 2) % 4; if (d == back || blocked(Snake.beside(cells[0], d, walls))) return; dizzy = false; hold = 0f; bend(d); events += Happening(SnakeEvent.TURN, cells[0]); return }
        if (d == last || d == (last + 2) % 4 || turns.size >= 2) return
        // Still early in this square: turn here and now.
        if (turns.isEmpty() && (f < .36f || hold > 0f) && d != (from() + 2) % 4 && !blocked(Snake.beside(cells[0], d, walls))) { bend(d); events += Happening(SnakeEvent.TURN, cells[0]); return }
        turns += d; events += Happening(SnakeEvent.TURN, cells[0])
    }
    private fun bend(d: Int) { val x = px(0, f); val y = py(0, f); dir = d; hold = 0f; slipX = x - px(0, f); slipY = y - py(0, f); bends++ }

    /** Place on the way through square [i], [t] from 0 (coming in) to 1 (going out), measured from the middle of the square. */
    fun px(i: Int, t: Float): Float { val a = entry(i); val b = exit(i); return -Snake.DX[a] * .5f * (1 - t) * (1 - t) + Snake.DX[b] * .5f * t * t }
    fun py(i: Int, t: Float): Float { val a = entry(i); val b = exit(i); return -Snake.DY[a] * .5f * (1 - t) * (1 - t) + Snake.DY[b] * .5f * t * t }

    fun step(dt: Float) {
        moving = false; if (done || over || dizzy) return
        val was = f; val next = Snake.beside(cells[0], dir, walls)
        if (f >= .5f && blocked(next)) {
            // The last moment: take a remembered turn, or wait a little for one.
            val t = turns.firstOrNull(); if (t != null && t != (from() + 2) % 4 && !blocked(Snake.beside(cells[0], t, walls))) { turns.removeFirst(); bend(t); return }
            hold += dt; if (hold > .34f) bump(next); return
        }
        moving = true; f += dt * speed; hold = 0f; if (was < .5f && f >= .5f && blocked(next)) f = .5f
        if (f > .22f) bite()
        if (f >= 1f) move(next)
    }

    private fun bite() {
        val h = cells[0]
        if (h == fruit) { eaten++; points += 10; grow += 2; events += Happening(SnakeEvent.EAT, h, kind); fruit = -1; if (!start.endless && eaten >= goal) { done = true; events += Happening(SnakeEvent.WON, h); return }; drop(); if (eaten % 5 == 0 && gold < 0) { gold = place(5, fruit); goldFor = 45 } }
        if (h == gold) { points += 40; gold = -1; events += Happening(SnakeEvent.GOLD, h) }
    }

    private fun move(next: Int) {
        f -= 1f; moves++; cells.addFirst(next); if (grow > 0) { grow--; still = true } else { cells.removeLast(); still = false }
        if (gold >= 0 && --goldFor <= 0) gold = -1
        if (start.endless && cells.size >= Snake.SHED_AT) { while (cells.size > 8) cells.removeLast(); grow = 0; still = false; sheds++; points += 200; events += Happening(SnakeEvent.SHED, cells[0]) }
        val t = turns.removeFirstOrNull() ?: return; dir = t
    }

    private fun bump(next: Int) {
        hold = 0f; turns.clear(); bumps++; events += Happening(SnakeEvent.BUMP, if (next < 0) cells[0] else next)
        if (start.endless) { over = true; events += Happening(SnakeEvent.OVER, cells[0]); return }
        dizzy = true; val back = (from() + 2) % 4; var slipped = false
        while (cells.size > 3 && (0..3).none { it != back && !blocked(Snake.beside(cells[0], it, walls)) }) { cells.removeLast(); slipped = true }
        // Boxed in by the garden itself: turn round on the spot.
        if ((0..3).none { it != back && !blocked(Snake.beside(cells[0], it, walls)) }) { val h = cells.reversed(); cells.clear(); cells.addAll(h); dir = exitOfTurned(); grow = 0; still = false; f = .5f }
        if (slipped) { grow = 0; still = false; events += Happening(SnakeEvent.SLIP, cells.last()) }
    }
    private fun exitOfTurned(): Int = (0..3).firstOrNull { !blocked(Snake.beside(cells[0], it, walls)) } ?: dir

    private fun drop() { val r = rng(1); kind = r.nextInt(5); fruit = place(2, -1) }
    /** A free square the head can reach, not right in front of it and not squeezed in. */
    private fun place(salt: Int, not: Int): Int {
        val r = rng(salt); val far = HashMap<Int, Int>(); val todo = ArrayDeque<Int>(); todo += cells[0]; far[cells[0]] = 0; val body = cells.toHashSet()
        while (todo.isNotEmpty()) { val c = todo.removeFirst(); for (d in 0..3) { val n = Snake.beside(c, d, walls); if (n >= 0 && n !in far && garden[n] == SnakeBlock.NONE && n !in body) { far[n] = far[c]!! + 1; todo += n } } }
        val can = far.filter { (c, d) -> d > 0 && c != not && c != fruit }; val nice = can.filter { (c, d) -> d > 3 && (0..3).count { q -> Snake.beside(c, q, true).let { it >= 0 && garden[it] == SnakeBlock.NONE } } >= 3 }
        return (nice.keys.sorted().randomOrNull(r) ?: can.keys.sorted().randomOrNull(r)) ?: (0 until Snake.CELLS).filter { garden[it] == SnakeBlock.NONE && it !in body && it != not }.randomOrNull(r) ?: -1
    }

    fun toState() = start.copy(walls = walls, cells = cells.toList(), dir = dir, grow = grow, eaten = eaten, points = points, bumps = bumps, sheds = sheds, fruit = fruit, kind = kind, gold = gold, goldFor = goldFor, moves = moves)
}

/** Finds a way to the fruit that leaves the way to its own tail, or plenty of room, open. For the tests. */
object SnakeBot {
    fun choose(r: SnakeRun): Int {
        val back = (r.entry(0) + 2) % 4; val ways = (0..3).filter { it != back && !r.blocked(Snake.beside(r.cells[0], it, r.walls)) }; if (ways.isEmpty()) return -1
        val body = r.cells.toHashSet().also { it.remove(r.cells.last()) }; fun free(c: Int) = c >= 0 && r.garden[c] == SnakeBlock.NONE && c !in body
        fun reach(from: Int, skip: Int = -1): Map<Int, Int> { val m = HashMap<Int, Int>(); val q = ArrayDeque<Int>(); q += from; m[from] = 0; while (q.isNotEmpty()) { val c = q.removeFirst(); for (d in 0..3) { val n = Snake.beside(c, d, r.walls); if (n !in m && n != skip && free(n)) { m[n] = m[c]!! + 1; q += n } } }; return m }
        val tail = r.cells.last(); val want = if (r.gold >= 0) r.gold else r.fruit; val seen = ways.associateWith { reach(Snake.beside(r.cells[0], it, r.walls)) }
        // Never round and round for ever: from time to time it goes straight for the fruit when there is room to get out again.
        if (r.moves % 300 > 180) ways.filter { want in seen[it]!! && seen[it]!!.size > r.cells.size }.minByOrNull { seen[it]!![want]!! }?.let { return it }
        val safe = ways.filter { tail in seen[it]!! || seen[it]!!.size > r.cells.size * 2 }; if (safe.isNotEmpty()) { val long = r.cells.size > 45; val to = safe.filter { want in seen[it]!! }; if (to.isNotEmpty() && (!long || r.moves % 3 != 0)) return to.minBy { seen[it]!![want]!! }; return safe.maxBy { seen[it]!![tail] ?: 0 } }
        return ways.maxBy { seen[it]!!.size }
    }
}
