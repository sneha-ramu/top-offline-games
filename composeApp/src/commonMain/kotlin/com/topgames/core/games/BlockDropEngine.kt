package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Block Drop: glass gems fall into a well on a night lake. Move and turn each piece as it falls; a full row shatters
 * and everything above it sinks down. One piece can be kept aside (hold) and the next three are shown.
 * The pieces are our own set: a twig of three, a little nook, the square, the long one, the tee, two steps, two hooks
 * and, later, the arch of five. The first levels use only the five easiest.
 * A level is a number of rows to clear, a little faster each time. If the gems reach the top in a level, the lake washes
 * the well clear down to its bottom rows (costing a star) and play goes on. In Endless the run ends there.
 * The well is [W] wide and [H] tall; the top [HIDDEN] rows are above the rim, where new pieces appear.
 */
@Serializable data class DropState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val board: List<Int> = List(DropRules.W * DropRules.H) { 0 },
    val piece: Int = -1, val rot: Int = 0, val px: Int = 0, val py: Int = 0,
    val hold: Int = -1, val held: Boolean = false,
    val queue: List<Int> = emptyList(), val bagLeft: List<Int> = emptyList(), val bags: Int = 0,
    val lines: Int = 0, val score: Int = 0, val combo: Int = -1, val pieces: Int = 0,
    val fall: Float = 0f, val lock: Float = 0f, val resets: Int = 0, val wait: Float = 0f, val rescues: Int = 0, val time: Float = 0f
) {
    val isUsable get() = level >= 1 && board.size == DropRules.W * DropRules.H && queue.size >= DropRules.SHOW && (endless || lines < DropRules.goal(level))
}

enum class DropEvent { SPAWN, MOVE, TURN, SOFT, LAND, SLAM, CLEAR, HOLD, RESCUE, FASTER, GOAL, OVER, BUMP }
class DropHappening(val event: DropEvent, val count: Int = 0, val rows: List<Int> = emptyList(), val cells: List<Int> = emptyList(), val from: Int = 0)

object DropRules {
    const val W = 10; const val H = 22; const val HIDDEN = 2; const val SHOW = 3
    const val TWIG = 0; const val NOOK = 1; const val SQUARE = 2; const val LONG = 3; const val TEE = 4; const val STEP_S = 5; const val STEP_Z = 6; const val HOOK_L = 7; const val HOOK_J = 8; const val ARCH = 9
    /** The grey gems of sunken rows, in the board as this kind + 1. */
    const val STONE = 10
    /** The box each piece turns in, and its cells when not turned, as (x, y) pairs. */
    private val SHAPES: List<Pair<Int, List<Int>>> = listOf(
        3 to listOf(0, 1, 1, 1, 2, 1), 2 to listOf(0, 0, 0, 1, 1, 1), 2 to listOf(0, 0, 1, 0, 0, 1, 1, 1), 4 to listOf(0, 1, 1, 1, 2, 1, 3, 1),
        3 to listOf(1, 0, 0, 1, 1, 1, 2, 1), 3 to listOf(1, 0, 2, 0, 0, 1, 1, 1), 3 to listOf(0, 0, 1, 0, 1, 1, 2, 1), 3 to listOf(2, 0, 0, 1, 1, 1, 2, 1),
        3 to listOf(0, 0, 0, 1, 1, 1, 2, 1), 3 to listOf(0, 0, 2, 0, 0, 1, 1, 1, 2, 1)
    )
    val NAMES = listOf("Twig", "Nook", "Square", "Long", "Tee", "Step", "Step", "Hook", "Hook", "Arch")
    fun boxOf(kind: Int) = SHAPES[kind].first
    /** The cells of [kind] turned [rot] quarter turns clockwise, as (x, y) pairs in its box. */
    fun cells(kind: Int, rot: Int): List<Int> {
        val (n, base) = SHAPES[kind]; var c = base
        repeat(((rot % 4) + 4) % 4) { c = c.chunked(2).flatMap { (x, y) -> listOf(n - 1 - y, x) } }
        return c
    }
    fun set(level: Int, endless: Boolean, lines: Int): List<Int> = when {
        endless -> if (lines >= 30) (0..9).toList() else (0..8).toList()
        level <= 2 -> listOf(TWIG, NOOK, SQUARE, LONG, TEE)
        level <= 5 -> (0..8).toList()
        else -> (0..9).toList()
    }
    fun goal(level: Int) = min(40, 6 + level * 2)
    /** Cells a second the piece falls by itself. */
    fun speed(level: Int, endless: Boolean, lines: Int) = min(16f, if (endless) .8f + .35f * (lines / 8) else .8f + .35f * (level - 1))
    fun speedStep(s: DropState) = if (s.endless) 1 + s.lines / 8 else s.level
    fun stars(s: DropState) = when (s.rescues) { 0 -> 3; 1 -> 2; else -> 1 }
    const val LOCK = .5f; const val RESETS = 15; const val CLEAR_WAIT = .32f
    private val ROW_POINTS = intArrayOf(0, 100, 300, 500, 800, 1200)

    fun new(level: Int, endless: Boolean, seed: Int): DropState {
        val sd = if (endless) seed else level * 6007 + 11
        val board = MutableList(W * H) { 0 }
        // Some levels start with sunken rows to clear: grey gems with one gap each.
        val sunk = if (!endless && level >= 3 && level % 3 == 0) min(7, 1 + level / 4) else 0
        val r = Random(sd * 17L + 3)
        for (k in 0 until sunk) { val y = H - 1 - k; val gap = r.nextInt(W); for (x in 0 until W) if (x != gap && !(k > 0 && r.nextFloat() < .12f)) board[y * W + x] = STONE + 1 }
        var s = DropState(level, endless, sd, board)
        s = refill(s)
        return spawn(s).first
    }

    fun points(rows: Int, s: DropState) = ROW_POINTS[min(rows, 5)] * (if (s.endless) 1 + s.lines / 10 else s.level) + max(0, s.combo) * 50 * (if (s.endless) 1 else s.level)

    /** Keeps at least [SHOW] + 1 pieces waiting, from a shuffled bag of the set in play. */
    fun refill(s0: DropState): DropState {
        var s = s0
        while (s.queue.size < SHOW + 1) {
            if (s.bagLeft.isEmpty()) s = s.copy(bagLeft = set(s.level, s.endless, s.lines).shuffled(Random(s.seed * 31L + s.bags * 977L)), bags = s.bags + 1)
            s = s.copy(queue = s.queue + s.bagLeft.first(), bagLeft = s.bagLeft.drop(1))
        }
        return s
    }

    fun fits(board: List<Int>, kind: Int, rot: Int, px: Int, py: Int): Boolean {
        for ((x, y) in cells(kind, rot).chunked(2)) { val bx = px + x; val by = py + y
            if (bx < 0 || bx >= W || by >= H) return false
            if (by >= 0 && board[by * W + bx] != 0) return false }
        return true
    }

    /** The next piece comes in at the top. Returns false as second when it has no room (the gems reached the top). */
    fun spawn(s0: DropState, kind: Int? = null): Pair<DropState, Boolean> {
        var s = refill(s0)
        val k = kind ?: s.queue.first()
        if (kind == null) s = refill(s.copy(queue = s.queue.drop(1)))
        val n = boxOf(k); val px = (W - n) / 2; val py = 1
        s = s.copy(piece = k, rot = 0, px = px, py = py, fall = 0f, lock = 0f, resets = 0, pieces = s.pieces + 1)
        return s to fits(s.board, k, 0, px, py)
    }
}

class DropRun(start: DropState) {
    var state = start; private set
    val events = ArrayList<DropHappening>()
    var done = false; private set
    var over = false; private set
    val goal get() = DropRules.goal(state.level)
    private val busy get() = done || over || state.piece < 0 || state.wait > 0f

    private fun fits(rot: Int = state.rot, px: Int = state.px, py: Int = state.py) = DropRules.fits(state.board, state.piece, rot, px, py)
    private val grounded get() = !fits(py = state.py + 1)
    private fun touched() { if (grounded && state.resets < DropRules.RESETS) state = state.copy(lock = 0f, resets = state.resets + 1) }

    fun ghostY(): Int { if (state.piece < 0) return state.py; var y = state.py; while (DropRules.fits(state.board, state.piece, state.rot, state.px, y + 1)) y++; return y }

    fun move(dx: Int): Boolean {
        if (busy || dx == 0) return false
        if (!fits(px = state.px + dx)) { events += DropHappening(DropEvent.BUMP); return false }
        state = state.copy(px = state.px + dx); events += DropHappening(DropEvent.MOVE); touched(); return true
    }

    /** Turns a quarter, nudging sideways or up a little when the wall or the stack is in the way. */
    fun turn(dir: Int = 1): Boolean {
        if (busy || state.piece == DropRules.SQUARE) return false
        val r = ((state.rot + dir) % 4 + 4) % 4
        for ((dx, dy) in listOf(0 to 0, -1 to 0, 1 to 0, 0 to -1, -2 to 0, 2 to 0, -1 to -1, 1 to -1, 0 to -2)) {
            if (fits(r, state.px + dx, state.py + dy)) { state = state.copy(rot = r, px = state.px + dx, py = state.py + dy); events += DropHappening(DropEvent.TURN, r); touched(); return true }
        }
        events += DropHappening(DropEvent.BUMP); return false
    }

    /** One row down by the player's hand: a point a row. */
    fun soft(): Boolean {
        if (busy || !fits(py = state.py + 1)) return false
        state = state.copy(py = state.py + 1, fall = 0f, score = state.score + 1); events += DropHappening(DropEvent.SOFT); return true
    }

    /** Straight down and set at once: two points a row. */
    fun slam() {
        if (busy) return
        val g = ghostY(); val n = g - state.py
        val from = state.py
        state = state.copy(py = g, score = state.score + n * 2)
        events += DropHappening(DropEvent.SLAM, n, cells = landing(), from = from)
        lockDown()
    }

    fun keep() {
        if (busy || state.held) return
        val was = state.hold; val now = state.piece
        val (s, ok) = DropRules.spawn(state.copy(hold = now, held = true), if (was >= 0) was else null)
        state = s.copy(held = true, pieces = s.pieces - 1)
        events += DropHappening(DropEvent.HOLD, now)
        if (!ok) topOut()
    }

    fun step(dt: Float) {
        if (done || over) return
        state = state.copy(time = state.time + dt)
        if (state.wait > 0f) {
            val w = state.wait - dt
            if (w > 0f) { state = state.copy(wait = w); return }
            state = state.copy(wait = 0f); next(); return
        }
        if (state.piece < 0) { next(); return }
        val g = DropRules.speed(state.level, state.endless, state.lines)
        if (grounded) {
            val l = state.lock + dt
            if (l >= DropRules.LOCK || state.resets >= DropRules.RESETS && l >= DropRules.LOCK * .3f) { lockDown(); return }
            state = state.copy(lock = l, fall = 0f)
        } else {
            var f = state.fall + dt * g
            while (f >= 1f) { f -= 1f; if (fits(py = state.py + 1)) state = state.copy(py = state.py + 1) else { f = 0f; break } }
            state = state.copy(fall = f, lock = 0f)
        }
    }

    private fun next() {
        val (s, ok) = DropRules.spawn(state.copy(held = false))
        state = s; events += DropHappening(DropEvent.SPAWN, s.piece)
        if (!ok) topOut()
    }

    /** The board cells the piece covers now. */
    private fun landing() = DropRules.cells(state.piece, state.rot).chunked(2).map { (x, y) -> (state.py + y) * DropRules.W + state.px + x }

    private fun lockDown() {
        val s = state; val b = s.board.toMutableList(); var above = false
        for ((x, y) in DropRules.cells(s.piece, s.rot).chunked(2)) { val bx = s.px + x; val by = s.py + y; if (by < DropRules.HIDDEN) above = true; if (by >= 0) b[by * DropRules.W + bx] = s.piece + 1 }
        events += DropHappening(DropEvent.LAND, s.piece, cells = landing())
        val full = (0 until DropRules.H).filter { y -> (0 until DropRules.W).all { x -> b[y * DropRules.W + x] != 0 } }
        if (full.isEmpty()) {
            state = s.copy(board = b, piece = -1, combo = -1)
            if (above) { topOut(); return }
            next(); return
        }
        val cells = full.flatMap { y -> (0 until DropRules.W).map { x -> b[y * DropRules.W + x] } }
        val kept = (0 until DropRules.H).filter { it !in full }
        val nb = MutableList(DropRules.W * DropRules.H) { 0 }
        var ny = DropRules.H - 1
        for (y in kept.reversed()) { for (x in 0 until DropRules.W) nb[ny * DropRules.W + x] = b[y * DropRules.W + x]; ny-- }
        val combo = s.combo + 1
        val before = DropRules.speedStep(s)
        var ns = s.copy(board = nb, piece = -1, combo = combo, lines = s.lines + full.size, wait = DropRules.CLEAR_WAIT)
        ns = ns.copy(score = ns.score + DropRules.points(full.size, ns.copy(lines = s.lines)))
        state = ns
        events += DropHappening(DropEvent.CLEAR, full.size, full, cells, combo)
        if (s.endless && DropRules.speedStep(ns) > before) events += DropHappening(DropEvent.FASTER, DropRules.speedStep(ns))
        if (!s.endless && ns.lines >= goal) { done = true; events += DropHappening(DropEvent.GOAL, ns.score) }
    }

    /** The gems reached the top: the end of an Endless run, or in a level the lake washes the well clear but for its bottom rows. */
    private fun topOut() {
        val s = state
        if (s.endless) { over = true; state = s.copy(piece = -1); events += DropHappening(DropEvent.OVER, s.score); return }
        val keep = 3; val b = s.board.toMutableList()
        val gone = ArrayList<Int>()
        for (y in 0 until DropRules.H - keep) for (x in 0 until DropRules.W) { if (b[y * DropRules.W + x] != 0) { gone += y * DropRules.W + x; gone += b[y * DropRules.W + x] }; b[y * DropRules.W + x] = 0 }
        state = s.copy(board = b, piece = -1, rescues = s.rescues + 1, wait = .7f, combo = -1, held = false)
        events += DropHappening(DropEvent.RESCUE, s.rescues + 1, cells = gone)
    }

    fun toState() = state
}
