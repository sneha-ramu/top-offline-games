package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * One piece. Loose pieces wait in their [slot] of the tray, or where they were put down ([fx], [fy]: 0..1000 of the tray;
 * a little outside it when dropped over the picture). [placed] pieces sit in the picture.
 */
@Serializable
data class JigsawPiece(val slot: Int, val fx: Int = NONE, val fy: Int = NONE, val placed: Boolean = false) {
    val free get() = fx != NONE
    companion object { const val NONE = -99_999 }
}

@Serializable
data class JigsawState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val picture: Int = 0,
    val cols: Int = 2,
    val rows: Int = 2,
    /** Which way each inside edge bulges: across the pieces' right edges first, then their bottom edges; '1' out, '0' in. */
    val tabs: String = "",
    val pieces: List<JigsawPiece> = emptyList(),
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val size get() = cols * rows
    val isUsable get() = cols in 2..8 && rows in 2..6 && pieces.size == size && tabs.length == Jigsaw.tabCount(cols, rows) && picture in 0 until Jigsaw.PICTURES && pieces.map { it.slot }.toSet().size == size
}

object Jigsaw {
    const val PICTURES = 10
    val PictureNames = listOf("the farm", "under the sea", "space", "the garden", "the train", "the jungle", "the castle", "the snow", "the beach", "the pond")
    /** Sizes of puzzle from small to big: 4 pieces up to 24. */
    val Grids = listOf(2 to 2, 3 to 2, 3 to 3, 4 to 3, 4 to 4, 5 to 4, 6 to 4)
    /** How far from home a piece may be dropped and still snap in, in piece sizes. Small hands are forgiven a lot. */
    const val SNAP = .5f
    /** Within this many piece sizes a dragged piece starts to feel the pull of its home. */
    const val PULL = 1.0f

    fun tabCount(cols: Int, rows: Int) = (cols - 1) * rows + cols * (rows - 1)

    fun gridFor(level: Int): Pair<Int, Int> = when (level) {
        1 -> Grids[0]; 2, 3 -> Grids[1]; 4, 5 -> Grids[2]; 6, 7 -> Grids[3]; 8, 9 -> Grids[4]; 10, 11 -> Grids[5]; else -> Grids[6]
    }
    fun gridForPace(pace: Int, rng: Random) = when (pace) { 0 -> Grids[rng.nextInt(0, 3)]; 1 -> Grids[rng.nextInt(3, 5)]; else -> Grids[rng.nextInt(5, 7)] }
    fun pictureFor(level: Int) = (level - 1).mod(PICTURES)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, picture: Int = -1, done: Int = 0): JigsawState {
        val rng = Random(seed); val (c, r) = if (endless) gridForPace(pace, rng) else gridFor(level)
        val pic = if (picture in 0 until PICTURES) picture else if (endless) rng.nextInt(PICTURES) else pictureFor(level)
        val tabs = String(CharArray(tabCount(c, r)) { if (rng.nextBoolean()) '1' else '0' })
        val slots = (0 until c * r).shuffled(rng)
        return JigsawState(level, endless, pace, pic, c, r, tabs, slots.map { JigsawPiece(it) }, done, 0, seed)
    }

    /** Edge bulges of piece [i]: top, right, bottom, left; 1 out, -1 in, 0 a straight border. */
    fun edges(s: JigsawState, i: Int): IntArray {
        val c = i % s.cols; val r = i / s.cols; val across = (s.cols - 1) * s.rows
        fun right(cc: Int, rr: Int) = if (s.tabs[rr * (s.cols - 1) + cc] == '1') 1 else -1
        fun bottom(cc: Int, rr: Int) = if (s.tabs[across + rr * s.cols + cc] == '1') 1 else -1
        return intArrayOf(if (r == 0) 0 else -bottom(c, r - 1), if (c == s.cols - 1) 0 else right(c, r), if (r == s.rows - 1) 0 else bottom(c, r), if (c == 0) 0 else -right(c - 1, r))
    }

    fun placedCount(s: JigsawState) = s.pieces.count { it.placed }
    fun won(s: JigsawState) = s.pieces.all { it.placed }
    fun progress(s: JigsawState) = placedCount(s) / s.size.toFloat()

    /** Where the tray keeps slot [slot] when it is laid out in [cols] columns: 0..1 across and down. */
    fun trayGrid(n: Int, aspect: Float): Pair<Int, Int> { val cols = ceil(sqrt(n * aspect.coerceIn(.2f, 8f))).toInt().coerceIn(1, n); return cols to ceil(n / cols.toFloat()).toInt() }

    /** Puts piece [i] home. Returns null when it was already there. */
    fun place(s: JigsawState, i: Int): JigsawState? {
        val p = s.pieces.getOrNull(i) ?: return null; if (p.placed) return null
        return s.copy(pieces = s.pieces.toMutableList().also { it[i] = p.copy(placed = true, fx = JigsawPiece.NONE, fy = JigsawPiece.NONE) })
    }

    /** Puts piece [i] down loose at [x], [y] (0..1 of the tray, a little outside allowed). */
    fun drop(s: JigsawState, i: Int, x: Float, y: Float): JigsawState {
        val p = s.pieces.getOrNull(i) ?: return s; if (p.placed) return s
        return s.copy(pieces = s.pieces.toMutableList().also { it[i] = p.copy(fx = (x.coerceIn(-3f, 3f) * 1000).toInt(), fy = (y.coerceIn(-3f, 3f) * 1000).toInt()) })
    }

    /** Whether a piece let go at ([dx], [dy]) piece sizes from its home snaps in. */
    fun snaps(dx: Float, dy: Float) = hypot(dx, dy) <= SNAP

    /** Every loose piece back in its own place in the tray. */
    fun tidy(s: JigsawState) = s.copy(pieces = s.pieces.map { if (it.placed) it else it.copy(fx = JigsawPiece.NONE, fy = JigsawPiece.NONE) })

    /** The piece to try next and a sentence about it: corners first, then the border, then pieces next to ones already in. */
    fun hint(s: JigsawState): Pair<Int, String>? {
        val loose = s.pieces.indices.filter { !s.pieces[it].placed }; if (loose.isEmpty()) return null
        fun corner(i: Int) = (i % s.cols == 0 || i % s.cols == s.cols - 1) && (i / s.cols == 0 || i / s.cols == s.rows - 1)
        fun border(i: Int) = i % s.cols == 0 || i % s.cols == s.cols - 1 || i / s.cols == 0 || i / s.cols == s.rows - 1
        fun touches(i: Int) = listOf(i - s.cols, i + s.cols, if (i % s.cols > 0) i - 1 else -1, if (i % s.cols < s.cols - 1) i + 1 else -1).any { it in s.pieces.indices && s.pieces[it].placed }
        val pick = loose.firstOrNull { corner(it) } ?: loose.firstOrNull { border(it) && touches(it) } ?: loose.firstOrNull { border(it) } ?: loose.firstOrNull { touches(it) } ?: loose.first()
        return pick to "This piece goes ${whereWords(s, pick)}. Drag it to the glowing spot."
    }

    fun whereWords(s: JigsawState, i: Int): String {
        val c = i % s.cols; val r = i / s.cols
        val v = when { r == 0 -> "top"; r == s.rows - 1 -> "bottom"; else -> "" }
        val h = when { c == 0 -> "left"; c == s.cols - 1 -> "right"; else -> "" }
        return when {
            v.isNotEmpty() && h.isNotEmpty() -> "in the $v $h corner"
            v.isNotEmpty() -> "along the $v edge"
            h.isNotEmpty() -> "along the $h edge"
            else -> "in the middle"
        }
    }

    fun stars(s: JigsawState) = if (s.hints == 0) 3 else if (s.hints <= s.size / 3) 2 else 1

    /** Endless: the next puzzle, a new picture and new cuts. */
    fun next(s: JigsawState, seed: Int): JigsawState {
        var n = new(s.level, true, seed, s.pace, done = s.done + 1); var k = 0
        while (n.picture == s.picture && k < 5) { k++; n = new(s.level, true, seed + k * 7919, s.pace, done = s.done + 1) }
        return n
    }

    /** Checks that every inside edge has a bulge on one side and a hole on the other. */
    fun fits(s: JigsawState): Boolean = s.pieces.indices.all { i ->
        val e = edges(s, i); val c = i % s.cols; val r = i / s.cols
        (c == s.cols - 1 || e[1] == -edges(s, i + 1)[3]) && (r == s.rows - 1 || e[2] == -edges(s, i + s.cols)[0]) &&
            (r == 0) == (e[0] == 0) && (c == 0) == (e[3] == 0) && (c == s.cols - 1) == (e[1] == 0) && (r == s.rows - 1) == (e[2] == 0) && e.all { abs(it) <= 1 }
    }
}
