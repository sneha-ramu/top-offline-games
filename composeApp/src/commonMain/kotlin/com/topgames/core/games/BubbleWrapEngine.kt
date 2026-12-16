package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** What a level of Bubble Wrap asks for. */
enum class WrapGoal { POP, SHAPE, ROWS, SWEEP, CLEAR }

/**
 * One sheet of bubble wrap and how far the goal is. Bubbles lie in rows, every other row shifted by half a bubble.
 * [popped] and [shape] hold one character per bubble, row by row: '1' popped / part of the printed picture.
 */
@Serializable
data class WrapState(
    val level: Int,
    val endless: Boolean = false,
    /** Endless only: 0 small sheets, 1 middle, 2 large. */
    val pace: Int = 1,
    val cols: Int,
    val rows: Int,
    val popped: String,
    val shape: String = "",
    val shapeKind: Int = -1,
    val tint: Int = 0,
    val goal: WrapGoal = WrapGoal.POP,
    val target: Int = 0,
    val progress: Int = 0,
    /** Sheets finished. In Endless this is the count shown at the top. */
    val sheets: Int = 0,
    /** Whole rows finished on earlier sheets (for the rows goal). */
    val rowBank: Int = 0,
    val total: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val size get() = cols * rows
    val isUsable get() = cols in 3..12 && rows in 3..16 && popped.length == size && (shape.isEmpty() || shape.length == size)
}

/** A hint: the bubbles to show and one plain sentence. */
data class WrapHint(val cells: List<Int>, val text: String)

object BubbleWrap {
    val ShapeNames = listOf("heart", "star", "flower", "moon", "diamond", "ring", "cross", "tree")
    val TintNames = listOf("Clear", "Rose", "Mint", "Lilac", "Honey", "Sky")

    /** Sheet size for a level: from 5 × 7 up to 8 × 11, growing slowly. */
    fun sizeFor(level: Int): Pair<Int, Int> { val c = 5 + minOf(3, (level - 1) / 4); return c to (c * 1.36f + .5f).toInt() }
    fun sizeForPace(pace: Int): Pair<Int, Int> = when (pace) { 0 -> 5 to 7; 1 -> 6 to 8; else -> 8 to 11 }

    fun goalFor(level: Int): Pair<WrapGoal, Int> = when (level % 5) {
        1 -> WrapGoal.POP to minOf(220, 22 + level * 6)
        2 -> WrapGoal.SHAPE to 0
        3 -> WrapGoal.ROWS to minOf(9, 2 + level / 4)
        4 -> WrapGoal.SWEEP to minOf(16, 5 + level / 3)
        else -> WrapGoal.CLEAR to minOf(3, 1 + level / 12)
    }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1): WrapState {
        val rng = Random(seed * 31 + level)
        val (c, r) = if (endless) sizeForPace(pace) else sizeFor(level)
        val (goal, target) = if (endless) WrapGoal.POP to 0 else goalFor(level)
        val base = WrapState(level, endless, pace, c, r, "0".repeat(c * r), tint = rng.nextInt(TintNames.size), goal = goal, target = target, seed = rng.nextInt(1, Int.MAX_VALUE))
        return if (goal == WrapGoal.SHAPE) printShape(base, (level / 5) % ShapeNames.size) else base
    }

    /** Prints one of the pictures on the sheet; its bubbles are tinted and the goal is to pop them all. */
    fun printShape(s: WrapState, kind: Int): WrapState {
        val mask = shapeMask(s.cols, s.rows, kind)
        return s.copy(shape = mask, shapeKind = kind, target = if (s.goal == WrapGoal.SHAPE) mask.count { it == '1' } else s.target)
    }

    /** Where each bubble sits, in bubble widths: odd rows are shifted half a bubble to the right. */
    fun at(s: WrapState, i: Int): Pair<Float, Float> { val r = i / s.cols; val c = i % s.cols; return (c + .5f + if (r % 2 == 1) .5f else 0f) to (r * .87f + .5f) }

    fun shapeMask(cols: Int, rows: Int, kind: Int): String {
        val w = cols + .5f; val h = (rows - 1) * .87f + 1f; val half = minOf(w, h) / 2f * .97f
        val sb = StringBuilder()
        for (i in 0 until cols * rows) {
            val r = i / cols; val c = i % cols
            val x = (c + .5f + (if (r % 2 == 1) .5f else 0f) - w / 2) / half; val y = -(r * .87f + .5f - h / 2) / half
            sb.append(if (inside(kind, x, y)) '1' else '0')
        }
        val m = sb.toString()
        // Small sheets may cut a picture too thin: fall back to a plain diamond, which always reads.
        return if (m.count { it == '1' } >= 6) m else shapeMask(cols, rows, 4).takeIf { kind != 4 } ?: m
    }

    private fun inside(kind: Int, x: Float, y: Float): Boolean {
        val rr = sqrt(x * x + y * y); val a = atan2(y, x)
        return when (kind) {
            0 -> { val yy = y + .15f; val q = x * x + yy * yy - .55f; q * q * q - x * x * yy * yy * yy * 1.1f <= 0f }
            1 -> rr < .42f + .48f * ((cos(5 * (a - 1.5708f)) + 1f) / 2f).pow(2.2f)
            2 -> rr < .5f + .38f * abs(cos(2.5f * (a - 1.5708f))) && rr > .0f
            3 -> rr < .85f && sqrt((x - .42f) * (x - .42f) + (y - .18f) * (y - .18f)) > .62f
            4 -> abs(x) + abs(y) * .85f < .82f
            5 -> rr < .88f && rr > .45f
            6 -> (abs(x) < .3f && abs(y) < .88f) || (abs(y) < .3f && abs(x) < .88f)
            else -> (y > -.55f && abs(x) < (.9f - (y + .55f) * .6f) && y < .9f && ((y + .55f) % .5f < .42f || abs(x) < .25f)) || (abs(x) < .16f && y <= -.55f && y > -.95f)
        }
    }

    fun isPopped(s: WrapState, i: Int) = s.popped[i] == '1'
    fun left(s: WrapState) = s.popped.count { it == '0' }
    fun fullRows(s: WrapState) = (0 until s.rows).count { r -> (0 until s.cols).all { s.popped[r * s.cols + it] == '1' } }

    /**
     * Pops bubble [i]; [inStroke] counts the bubbles popped by this one swipe so far, this one included. Returns null when
     * it was already flat. A full sheet is swapped for a fresh one at once (unless the picture is done), so the result is
     * settled before anything moves on the screen.
     */
    fun pop(s: WrapState, i: Int, inStroke: Int = 1): WrapState? {
        if (i !in 0 until s.size || s.popped[i] == '1') return null
        val p = StringBuilder(s.popped).also { it.setCharAt(i, '1') }.toString()
        var n = s.copy(popped = p, total = s.total + 1)
        n = when (n.goal) {
            WrapGoal.POP -> n.copy(progress = if (n.endless) n.total else n.progress + 1)
            WrapGoal.SHAPE -> if (n.shape.getOrNull(i) == '1') n.copy(progress = n.progress + 1) else n
            WrapGoal.ROWS -> n.copy(progress = n.rowBank + fullRows(n))
            WrapGoal.SWEEP -> n.copy(progress = maxOf(n.progress, inStroke))
            WrapGoal.CLEAR -> n
        }
        if (left(n) == 0 && !won(n)) n = sheetDone(n)
        return n
    }

    /** The sheet is full: count it and lay a fresh one. */
    private fun sheetDone(s: WrapState): WrapState {
        val rows = if (s.goal == WrapGoal.ROWS) s.rowBank + fullRows(s) else s.rowBank
        val n = s.copy(sheets = s.sheets + 1, rowBank = rows, progress = if (s.goal == WrapGoal.CLEAR) s.progress + 1 else s.progress)
        return if (won(n)) n else fresh(n, keepCount = true)
    }

    /** A new sheet in another colour. Endless prints a picture on every third sheet just for fun. */
    fun fresh(s: WrapState, keepCount: Boolean = false): WrapState {
        val rng = Random(s.seed); var tint = rng.nextInt(TintNames.size - 1); if (tint >= s.tint) tint++
        val rows = if (s.goal == WrapGoal.ROWS) s.rowBank + (if (keepCount) 0 else fullRows(s)) else s.rowBank
        var n = s.copy(popped = "0".repeat(s.size), tint = tint, seed = rng.nextInt(1, Int.MAX_VALUE), rowBank = rows, shape = "", shapeKind = -1,
            progress = if (s.goal == WrapGoal.ROWS) rows else s.progress)
        if (s.endless && (n.sheets % 3 == 2)) n = printShape(n, n.sheets / 3 % ShapeNames.size)
        if (s.goal == WrapGoal.SHAPE) n = printShape(n, s.shapeKind.coerceAtLeast(0)).copy(progress = 0)
        return n
    }

    fun won(s: WrapState) = !s.endless && s.target > 0 && s.progress >= s.target
    fun stars(s: WrapState) = (3 - s.hints).coerceIn(1, 3)

    fun goalText(s: WrapState): String = when (s.goal) {
        WrapGoal.POP -> "Pop ${s.target} bubbles"
        WrapGoal.SHAPE -> "Pop the ${ShapeNames[s.shapeKind.coerceIn(0, ShapeNames.lastIndex)]}"
        WrapGoal.ROWS -> "Finish ${s.target} whole rows"
        WrapGoal.SWEEP -> "Pop ${s.target} in one swipe"
        WrapGoal.CLEAR -> if (s.target == 1) "Pop the whole sheet" else "Pop ${s.target} whole sheets"
    }

    /** The next sensible step, shown on the sheet. */
    fun hint(s: WrapState): WrapHint {
        fun row(r: Int) = (0 until s.cols).map { r * s.cols + it }.filter { s.popped[it] == '0' }
        val rows = (0 until s.rows).map { row(it) }
        return when (s.goal) {
            WrapGoal.SHAPE -> { val c = (0 until s.size).filter { s.shape.getOrNull(it) == '1' && s.popped[it] == '0' }; WrapHint(c, "Pop the tinted bubbles to finish the ${ShapeNames[s.shapeKind.coerceIn(0, ShapeNames.lastIndex)]}.") }
            WrapGoal.ROWS -> { val r = rows.withIndex().filter { it.value.isNotEmpty() }.minBy { it.value.size }; WrapHint(r.value, if (r.value.size == 1) "Pop the last bubble in this row to finish it." else "Finish this row: only ${r.value.size} bubbles are left in it.") }
            WrapGoal.SWEEP -> { val r = rows.withIndex().maxBy { it.value.size }; val two = r.value + (rows.getOrNull(r.index + 1) ?: emptyList()).reversed()
                WrapHint(two.take(s.target.coerceAtLeast(2)), "Keep your finger down and zigzag across these rows in one swipe.") }
            WrapGoal.CLEAR -> { val c = (0 until s.size).filter { s.popped[it] == '0' }; WrapHint(c, if (c.size <= s.cols) "Only ${c.size} left: pop them to finish this sheet." else "Swipe along the rows to clear the sheet quickly.") }
            WrapGoal.POP -> { val r = rows.withIndex().maxBy { it.value.size }; WrapHint(r.value, "Swipe along this row to pop it in one go.") }
        }.let { if (it.cells.isEmpty()) WrapHint((0 until s.size).filter { i -> s.popped[i] == '0' }.take(s.cols), "Swipe across the sheet to pop more bubbles.") else it }
    }

    /** A gentle little difference between bubbles, so the sheet looks blown, not stamped: size and pitch, -1..1. */
    fun wobble(s: WrapState, i: Int): Float { var h = (s.seed xor (i * 668265263)) * 374761393; h = h xor (h ushr 13); return ((h and 0xFFFF) / 65535f) * 2f - 1f }
}
