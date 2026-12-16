package com.topgames.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.topgames.core.GameId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Small drawing kit for covers. Everything is measured from [u], so a cover looks the same at any size. */
internal class CoverKit(val d: DrawScope, val ink: TextMeasurer, val accent: Color) {
    val w = d.size.width; val h = d.size.height; val c = Offset(w / 2, h / 2); val u = minOf(w, h)
    val paper = Color(0xFFFFFBF2); val dark = Color(0xFF3F1B45); val deep = lerp(accent, Color(0xFF2A1233), .45f)

    fun box(x: Float, y: Float, bw: Float, bh: Float, color: Color, r: Float = .22f, drop: Boolean = true) = with(d) {
        val cr = CornerRadius(minOf(bw, bh) * r)
        if (drop) drawRoundRect(Color(0x33200A28), Offset(x, y + u * .022f), Size(bw, bh), cr)
        drawRoundRect(color, Offset(x, y), Size(bw, bh), cr)
    }
    fun word(s: String, at: Offset, px: Float, color: Color) = with(d) {
        val m = ink.measure(s, TextStyle(fontSize = (px / density / fontScale).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }, fontWeight = FontWeight.Black, color = color))
        drawText(m, topLeft = at - Offset(m.size.width / 2f, m.size.height / 2f))
    }
    /** A sheet with a grid of cells, centred. [cell] paints one square given its corner and size. */
    fun grid(cols: Int, rows: Int, size: Float = .78f, sheet: Color = paper, gap: Float = .05f, cell: (c: Int, r: Int, x: Float, y: Float, s: Float) -> Unit) {
        val s = u * size / rows; val x0 = c.x - s * cols / 2; val y0 = c.y - s * rows / 2; val p = s * .14f
        box(x0 - p, y0 - p, s * cols + p * 2, s * rows + p * 2, sheet, .08f)
        for (r in 0 until rows) for (k in 0 until cols) cell(k, r, x0 + k * s + s * gap / 2, y0 + r * s + s * gap / 2, s * (1 - gap))
    }
    fun tiles(text: String, color: (Int) -> Color, size: Float = .30f, y: Float = h / 2, textColor: Color = Color.White) {
        val s = u * size; val step = s * 1.10f; val x0 = c.x - step * text.length / 2
        text.forEachIndexed { i, ch -> box(x0 + i * step + step * .05f, y - s / 2, s, s, color(i)); word("$ch", Offset(x0 + (i + .5f) * step, y), s * .58f, textColor) }
    }
    fun ball(at: Offset, r: Float, color: Color) = with(d) {
        drawCircle(Color(0x33200A28), r, at + Offset(0f, r * .16f)); drawCircle(color, r, at)
        drawCircle(Color.White.copy(alpha = .45f), r * .26f, at + Offset(-r * .32f, -r * .36f))
    }
    fun die(x: Float, y: Float, s: Float, n: Int, turn: Float) = d.rotate(turn, Offset(x + s / 2, y + s / 2)) {
        box(x, y, s, s, paper); val q = s * .26f; val m = Offset(x + s / 2, y + s / 2)
        fun dot(dx: Int, dy: Int) = d.drawCircle(if (n == 1) Look.Berry else dark, s * (if (n == 1) .14f else .09f), m + Offset(dx * q, dy * q))
        if (n % 2 == 1) dot(0, 0)
        if (n > 1) { dot(-1, -1); dot(1, 1) }; if (n > 3) { dot(1, -1); dot(-1, 1) }; if (n == 6) { dot(-1, 0); dot(1, 0) }
    }
}

/** Games whose cover is drawn in this file. */
internal val DrawnCovers = setOf(
        GameId.SUDOKU_CLASSIC, GameId.MINI_SUDOKU_6X6, GameId.FIVE_LETTER_GUESS, GameId.WORD_LINKS_4X4, GameId.FOUR_IN_ROW_BOT, GameId.DOTS_AND_BOXES,
        GameId.MANCALA_KALAH, GameId.ULTIMATE_TTT, GameId.NAVAL_GRID, GameId.BACKGAMMON_CLASSIC, GameId.DOMINOES_DRAW, GameId.NONOGRAM_PICROSS, GameId.MINESWEEPER,
        GameId.UNBLOCK_ESCAPE, GameId.KAKURO_SUMS, GameId.SLITHERLINK_LOOP, GameId.SOKOBAN_CRATES, GameId.LIGHTS_OUT, GameId.PIPE_ROTATE, GameId.SLIDE_15,
        GameId.MINI_CROSSWORD, GameId.WORD_SEARCH, GameId.LETTER_WHEEL, GameId.SPELLING_HIVE, GameId.CRYPTOGRAM_QUOTES, GameId.WORD_RESCUE, GameId.IMPOSTOR_PARTY,
        GameId.MAHJONG_PAIRS, GameId.YATZY_DICE, GameId.BRICK_BREAKER, GameId.CLASSIC_SNAKE, GameId.PEBBLE_RIPPLE_ZEN
)

/** Draws the pieces for [game] on its cover. False when the game still uses its older picture. */
internal fun DrawScope.drawGamePieces(game: GameId, accent: Color, ink: TextMeasurer): Boolean {
    with(CoverKit(this, ink, accent)) {
        val good = Color(0xFF2FA866); val near = Color(0xFFF2B233); val no = Color(0xFF8B7A92)
        when (game) {
            GameId.SUDOKU_CLASSIC, GameId.MINI_SUDOKU_6X6 -> {
                val n = if (game == GameId.SUDOKU_CLASSIC) "5 3 7 2 8" else "4 1 6 3 2"
                val given = n.split(' ')
                grid(3, 3, .80f) { k, r, x, y, s ->
                    val i = r * 3 + k
                    if (i == 4) box(x, y, s, s, accent, .12f, false) else box(x, y, s, s, accent.copy(alpha = .13f), .12f, false)
                    val t = when (i) { 0 -> given[0]; 2 -> given[1]; 4 -> "9"; 5 -> given[2]; 6 -> given[3]; 7 -> given[4]; else -> null }
                    if (t != null) word(t, Offset(x + s / 2, y + s / 2), s * .66f, if (i == 4) Color.White else dark)
                }
            }
            GameId.FIVE_LETTER_GUESS -> { tiles("PLANT", { listOf(no, near, good, no, no)[it] }, .24f, h * .34f); tiles("HEART", { good }, .24f, h * .66f) }
            GameId.WORD_LINKS_4X4 -> {
                val cs = listOf(Color(0xFFF6C945), Color(0xFF6DBE6B), Color(0xFF5AA9E6), Color(0xFFB07CD8)); val bw = u * 1.16f; val bh = u * .165f
                listOf("SUN  MOON  STAR", "OAK  ELM  FIR", "RED  TAN  TEAL", "JAZZ  ROCK  POP").forEachIndexed { i, t ->
                    val y = h * .12f + i * u * .195f; box(c.x - bw / 2, y, bw, bh, cs[i], .34f); word(t, Offset(c.x, y + bh / 2), bh * .56f, dark)
                }
            }
            GameId.FOUR_IN_ROW_BOT -> grid(6, 4, .80f, Color(0xFF2F62D6), .20f) { k, r, x, y, s ->
                val red = (k to r) in setOf(0 to 3, 1 to 2, 2 to 1, 3 to 0, 4 to 3); val gold = (k to r) in setOf(1 to 3, 2 to 3, 2 to 2, 3 to 3, 3 to 2, 3 to 1)
                drawCircle(if (red) Color(0xFFF0455F) else if (gold) Color(0xFFFFC93C) else Color(0xFF1B3F97), s / 2, Offset(x + s / 2, y + s / 2))
            }
            GameId.DOTS_AND_BOXES -> {
                val s = u * .27f; val x0 = c.x - s * 1.5f; val y0 = c.y - s * 1.15f
                box(x0 - s * .4f, y0 - s * .4f, s * 3.8f, s * 3.1f, paper, .1f)
                drawRect(Color(0x66F0455F), Offset(x0, y0), Size(s, s)); drawRect(Color(0x665AA9E6), Offset(x0 + s, y0 + s), Size(s, s))
                fun ln(a: Int, b: Int, e: Int, f: Int, col: Color) = drawLine(col, Offset(x0 + a * s, y0 + b * s), Offset(x0 + e * s, y0 + f * s), s * .12f, StrokeCap.Round)
                val red = Color(0xFFE23A55); val blue = Color(0xFF2F7FD0)
                ln(0, 0, 1, 0, red); ln(0, 0, 0, 1, blue); ln(1, 0, 1, 1, red); ln(0, 1, 1, 1, red); ln(1, 1, 2, 1, blue); ln(2, 1, 2, 2, red); ln(1, 2, 2, 2, blue); ln(1, 1, 1, 2, blue); ln(2, 0, 3, 0, red)
                for (r in 0..2) for (k in 0..3) drawCircle(dark, s * .10f, Offset(x0 + k * s, y0 + r * s))
            }
            GameId.MANCALA_KALAH -> {
                val bw = u * 1.5f; val bh = u * .62f; box(c.x - bw / 2, c.y - bh / 2, bw, bh, Color(0xFFB8733A), .45f); val cols = SweetTones.map { it.body }
                for (r in 0..1) for (k in 0..4) {
                    val p = Offset(c.x + (k - 2) * u * .235f, c.y + (r - .5f) * u * .28f); drawCircle(Color(0xFF7A4420), u * .105f, p)
                    for (i in 0 until (k * 2 + r) % 4 + 1) { val a = i * 1.9f + k; ball(p + Offset(cos(a), sin(a)) * (u * .042f), u * .034f, cols[(i + k + r) % 6]) }
                }
            }
            GameId.ULTIMATE_TTT -> grid(3, 3, .80f) { k, r, x, y, s ->
                box(x, y, s, s, accent.copy(alpha = .14f), .14f, false); val m = Offset(x + s / 2, y + s / 2); val q = s * .26f
                when ("XO.OX.X.O"[r * 3 + k].let { if (r == 2 && k == 2) 'X' else it }) {
                    'X' -> { drawLine(Look.Berry, m - Offset(q, q), m + Offset(q, q), s * .15f, StrokeCap.Round); drawLine(Look.Berry, m + Offset(-q, q), m + Offset(q, -q), s * .15f, StrokeCap.Round) }
                    'O' -> drawCircle(Color(0xFF2F7FD0), q * 1.05f, m, style = Stroke(s * .15f))
                }
            }
            GameId.NAVAL_GRID -> {
                grid(6, 4, .84f, Color(0xFF7CC4EE), .10f) { k, r, x, y, s -> box(x, y, s, s, Color(0xFF4DA3DC), .18f, false); if ((k to r) in setOf(0 to 0, 5 to 1, 1 to 3)) drawCircle(Color.White, s * .18f, Offset(x + s / 2, y + s / 2)) }
                val s = u * .21f; box(c.x - s * 1.9f, c.y - s * .88f, s * 3.8f, s * .76f, Color(0xFF596579), .5f); box(c.x - s * .5f, c.y - s * 1.1f, s * .9f, s * .6f, Color(0xFF7C8AA0), .3f)
                for (k in 0..1) ball(Offset(c.x + (k - .5f) * s * 2.5f, c.y - s * .5f), s * .2f, Color(0xFFF0455F))
            }
            GameId.BACKGAMMON_CLASSIC -> {
                val bw = u * 1.5f; val bh = u * .80f; val x0 = c.x - bw / 2; val y0 = c.y - bh / 2; box(x0, y0, bw, bh, Color(0xFF8A4B22), .10f); val t = bw / 10
                drawRect(Color(0xFFF1DDB8), Offset(x0 + t * .5f, y0 + t * .5f), Size(bw - t, bh - t))
                for (k in 0 until 9) for (up in 0..1) { val x = x0 + t * (.5f + k); drawPath(Path().apply { val b = if (up == 0) y0 + t * .5f else y0 + bh - t * .5f; moveTo(x, b); lineTo(x + t, b); lineTo(x + t / 2, if (up == 0) c.y - t * .7f else c.y + t * .7f); close() }, if ((k + up) % 2 == 0) Color(0xFFB5472F) else Color(0xFF4E8A5F)) }
                for (i in 0..2) { ball(Offset(x0 + t * 2, y0 + t * (1.05f + i * .95f)), t * .46f, Color(0xFFFFF8E8)); ball(Offset(x0 + t * 8, y0 + bh - t * (1.05f + i * .95f)), t * .46f, dark) }
            }
            GameId.DOMINOES_DRAW -> for ((i, p) in listOf(Triple(-.46f, -12f, 5 to 3), Triple(0f, 0f, 6 to 6), Triple(.46f, 12f, 4 to 1)).withIndex()) {
                val s = u * .36f; val m = Offset(c.x + p.first * u, c.y + (if (i == 1) -.03f else .04f) * u)
                rotate(p.second, m) { box(m.x - s / 2, m.y - s, s, s * 2, paper, .18f); drawLine(dark.copy(alpha = .5f), m - Offset(s * .36f, 0f), m + Offset(s * .36f, 0f), s * .05f, StrokeCap.Round) }
                rotate(p.second, m) { pips(p.third.first, m - Offset(0f, s / 2), s, dark); pips(p.third.second, m + Offset(0f, s / 2), s, dark) }
            }
            GameId.NONOGRAM_PICROSS -> { val art = listOf(".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."); grid(7, 6, .84f) { k, r, x, y, s -> box(x, y, s, s, if (art[r][k] == '#') accent else accent.copy(alpha = .12f), .14f, false) } }
            GameId.MINESWEEPER -> grid(5, 4, .82f, Color(0xFFB9C6D6), .10f) { k, r, x, y, s ->
                val i = r * 5 + k; val open = i in setOf(6, 7, 8, 11, 12, 13, 2); box(x, y, s, s, if (open) paper else Color(0xFF7F95B2), .16f, false); val m = Offset(x + s / 2, y + s / 2)
                when (i) {
                    6, 13 -> word("1", m, s * .66f, Color(0xFF2F7FD0)); 8, 11 -> word("2", m, s * .66f, Color(0xFF2FA866)); 2 -> word("3", m, s * .66f, Look.Berry)
                    3, 10 -> { drawLine(dark, m + Offset(-s * .12f, s * .28f), m + Offset(-s * .12f, -s * .3f), s * .09f, StrokeCap.Round); drawPath(Path().apply { moveTo(m.x - s * .12f, m.y - s * .32f); lineTo(m.x + s * .3f, m.y - s * .14f); lineTo(m.x - s * .12f, m.y + s * .05f); close() }, Color(0xFFF0455F)) }
                }
            }
            GameId.UNBLOCK_ESCAPE -> {
                val s = u * .19f; val x0 = c.x - s * 2.5f; val y0 = c.y - s * 2; box(x0 - s * .3f, y0 - s * .3f, s * 5.6f, s * 4.6f, Color(0xFF8A5A34), .08f); drawRect(Color(0xFFE9CFA6), Offset(x0, y0), Size(s * 5.3f, s * 4))
                fun b(k: Float, r: Float, bw: Float, bh: Float, col: Color) = box(x0 + k * s + s * .05f, y0 + r * s + s * .05f, s * bw - s * .1f, s * bh - s * .1f, col, .22f)
                b(0f, 1f, 2f, 1f, Color(0xFFE23A55)); b(2f, 0f, 1f, 2f, Color(0xFFC98A4B)); b(3f, 1f, 1f, 3f, Color(0xFFB97A3E)); b(0f, 2f, 1f, 2f, Color(0xFFC98A4B)); b(1f, 3f, 2f, 1f, Color(0xFFB97A3E)); b(0f, 0f, 2f, 1f, Color(0xFFD9A163))
            }
            GameId.KAKURO_SUMS -> grid(4, 4, .84f, deep, .07f) { k, r, x, y, s ->
                val clue = mapOf(1 to "16", 2 to "7", 4 to "11", 8 to "9", 3 to "", 0 to "")[r * 4 + k]
                box(x, y, s, s, if (clue != null) deep else paper, .1f, false); val m = Offset(x + s / 2, y + s / 2)
                if (clue != null) word(clue, m, s * .50f, Color.White) else mapOf(5 to "9", 6 to "2", 9 to "7", 10 to "1", 15 to "4")[r * 4 + k]?.let { word(it, m, s * .64f, accent) }
            }
            GameId.SLITHERLINK_LOOP -> {
                val s = u * .24f; val o = Offset(c.x - s * 2, c.y - s * 1.5f); box(o.x - s * .35f, o.y - s * .35f, s * 4.7f, s * 3.7f, paper, .09f)
                drawPath(Path().apply { listOf(0 to 0, 2 to 0, 2 to 1, 4 to 1, 4 to 3, 1 to 3, 1 to 2, 0 to 2).forEachIndexed { i, (a, b) -> val p = o + Offset(a * s, b * s); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }, accent, style = Stroke(s * .15f, join = StrokeJoin.Round))
                for (r in 0..3) for (k in 0..4) drawCircle(dark, s * .07f, o + Offset(k * s, r * s))
                for ((k, r, t) in listOf(Triple(0, 0, "3"), Triple(2, 1, "2"), Triple(3, 2, "2"), Triple(1, 1, "1"), Triple(3, 0, "1"))) word(t, o + Offset((k + .5f) * s, (r + .5f) * s), s * .5f, dark)
            }
            GameId.SOKOBAN_CRATES -> {
                val s = u * .36f; val g = c.y + s * .75f; fun crate(x: Float, y: Float) { box(x, y, s, s, Color(0xFFD79A52), .10f); val q = s * .09f; for (k in 0..1) { drawRect(Color(0xFFA86A2C), Offset(x + q, y + q + k * (s - q * 3)), Size(s - q * 2, q)); drawRect(Color(0xFFA86A2C), Offset(x + q + k * (s - q * 3), y + q), Size(q, s - q * 2)) }; drawLine(Color(0xFFA86A2C), Offset(x + q, y + s - q), Offset(x + s - q, y + q), q) }
                crate(c.x - s * 1.15f, g - s); crate(c.x - s * .05f, g - s); crate(c.x - s * .6f, g - s * 2.02f); drawCircle(Look.Berry, s * .13f, Offset(c.x + s * 1.45f, g - s * .16f))
            }
            GameId.LIGHTS_OUT -> grid(4, 3, .82f, dark, .14f) { k, r, x, y, s -> val on = (r * 4 + k) in setOf(1, 4, 5, 6, 9); box(x, y, s, s, if (on) Color(0xFFFFD64A) else Color(0xFF5B3B66), .24f, false); if (on) drawCircle(Color.White.copy(alpha = .55f), s * .22f, Offset(x + s / 2, y + s / 2)) }
            GameId.PIPE_ROTATE -> {
                val s = u * .28f; val o = Offset(c.x - s * 2, c.y - s * 1.5f); box(o.x - s * .1f, o.y - s * .1f, s * 4.2f, s * 3.2f, deep, .08f)
                val p = Path().apply { moveTo(o.x, o.y + s * .5f); lineTo(o.x + s * 1.2f, o.y + s * .5f); quadraticTo(o.x + s * 1.5f, o.y + s * .5f, o.x + s * 1.5f, o.y + s * .8f); lineTo(o.x + s * 1.5f, o.y + s * 2.2f); quadraticTo(o.x + s * 1.5f, o.y + s * 2.5f, o.x + s * 1.8f, o.y + s * 2.5f); lineTo(o.x + s * 2.2f, o.y + s * 2.5f); quadraticTo(o.x + s * 2.5f, o.y + s * 2.5f, o.x + s * 2.5f, o.y + s * 2.2f); lineTo(o.x + s * 2.5f, o.y + s * 1.8f); quadraticTo(o.x + s * 2.5f, o.y + s * 1.5f, o.x + s * 2.8f, o.y + s * 1.5f); lineTo(o.x + s * 4, o.y + s * 1.5f) }
                drawPath(p, Color(0xFFDDE6EE), style = Stroke(s * .46f)); drawPath(p, Color(0xFF3DB2F2), style = Stroke(s * .26f))
            }
            GameId.SLIDE_15 -> grid(4, 3, .84f, Color(0xFF8A5A34), .07f) { k, r, x, y, s -> val n = r * 4 + k + 1; if (n != 11) { box(x, y, s, s, Color(0xFFF3DDB5), .18f, false); word("${if (n == 12) 11 else n}", Offset(x + s / 2, y + s / 2), s * .52f, Color(0xFF6B3F1D)) } }
            GameId.MINI_CROSSWORD -> { val t = listOf("CAKE", "A#E#", "T#Y#"); grid(4, 3, .84f, dark, .06f) { k, r, x, y, s -> val ch = t[r][k]; box(x, y, s, s, if (ch == '#') dark else paper, .08f, false); if (ch != '#') word("$ch", Offset(x + s / 2, y + s / 2), s * .58f, if (r == 0) accent else dark) } }
            GameId.WORD_SEARCH -> {
                val t = listOf("RBIRDS", "TAKEMN", "OLIVES", "PSTARE"); val s = u * .82f / 4; val x0 = c.x - s * 3; val y0 = c.y - s * 2; box(x0 - s * .2f, y0 - s * .2f, s * 6.4f, s * 4.4f, paper, .09f)
                drawLine(accent.copy(alpha = .45f), Offset(x0 + s * 1.5f, y0 + s * .5f), Offset(x0 + s * 4.5f, y0 + s * .5f), s * .86f, StrokeCap.Round); drawLine(near.copy(alpha = .6f), Offset(x0 + s * 1.5f, y0 + s * 3.5f), Offset(x0 + s * 4.5f, y0 + s * 3.5f), s * .86f, StrokeCap.Round)
                for (r in 0..3) for (k in 0..5) word("${t[r][k]}", Offset(x0 + (k + .5f) * s, y0 + (r + .5f) * s), s * .56f, dark)
            }
            GameId.LETTER_WHEEL -> {
                val r = u * .42f; drawCircle(Color(0x33200A28), r, c + Offset(0f, u * .02f)); drawCircle(paper, r, c)
                val at = List(5) { i -> val a = -PI / 2 + i * 2 * PI / 5; c + Offset((cos(a) * r * .66f).toFloat(), (sin(a) * r * .66f).toFloat()) }
                for ((a, b) in listOf(0 to 2, 2 to 4)) drawLine(accent, at[a], at[b], u * .055f, StrokeCap.Round)
                "SUNRE".forEachIndexed { i, ch -> val on = i in setOf(0, 2, 4); drawCircle(if (on) accent else accent.copy(alpha = .16f), u * .105f, at[i]); word("$ch", at[i], u * .13f, if (on) Color.White else dark) }
            }
            GameId.SPELLING_HIVE -> {
                val r = u * .165f; fun hex(p: Offset, col: Color, t: String, tc: Color) { drawPath(Path().apply { for (i in 0..5) { val a = i * PI / 3; val q = p + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat()); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }, col); word(t, p, r * .95f, tc) }
                "ELNOTR".forEachIndexed { i, ch -> val a = PI / 6 + i * PI / 3; hex(c + Offset((cos(a) * r * 1.84f).toFloat(), (sin(a) * r * 1.84f).toFloat()), paper, "$ch", dark) }; hex(c, Color(0xFFFFC93C), "A", dark)
            }
            GameId.CRYPTOGRAM_QUOTES -> { tiles("GOOD", { paper }, .28f, h * .34f, dark); tiles("XQQM", { deep }, .28f, h * .68f) }
            GameId.WORD_RESCUE -> { tiles("S_VE", { if (it == 1) accent else paper }, .32f, h * .42f, dark); drawCircle(Color(0xFFF0455F), u * .12f, Offset(c.x, h * .80f), style = Stroke(u * .075f)); for (i in 0..3) { val a = PI / 4 + i * PI / 2; drawLine(paper, Offset(c.x + (cos(a) * u * .09f).toFloat(), h * .80f + (sin(a) * u * .09f).toFloat()), Offset(c.x + (cos(a) * u * .15f).toFloat(), h * .80f + (sin(a) * u * .15f).toFloat()), u * .05f) } }
            GameId.IMPOSTOR_PARTY -> for ((i, dx) in listOf(-.44f, .44f, 0f).withIndex()) {
                val p = Offset(c.x + dx * u, c.y + (if (i == 2) .02f else .06f) * u); val r = u * (if (i == 2) .25f else .20f)
                ball(p, r, listOf(Color(0xFFFFC93C), Color(0xFF6DBE6B), Color(0xFF8E5BD6))[i]); if (i == 2) box(p.x - r * .78f, p.y - r * .38f, r * 1.56f, r * .56f, dark, .5f, false)
                for (s in intArrayOf(-1, 1)) drawCircle(if (i == 2) Color.White else dark, r * .12f, p + Offset(s * r * .36f, -r * .10f)); drawArc(dark, 20f, 140f, false, p + Offset(-r * .3f, r * .12f), Size(r * .6f, r * .4f), style = Stroke(r * .11f, cap = StrokeCap.Round))
            }
            GameId.MAHJONG_PAIRS -> {
                val tw = u * .28f; val th = u * .38f; fun tile(x: Float, y: Float, what: Int) {
                    box(x + tw * .07f, y + tw * .10f, tw, th, Color(0xFF3F9A6B), .16f); box(x, y, tw, th, paper, .16f, false); val m = Offset(x + tw / 2, y + th / 2)
                    when (what) { 0 -> for (a in 0..2) drawCircle(listOf(Look.Berry, Color(0xFF2F7FD0), Color(0xFF2FA866))[a], tw * .13f, m + Offset(0f, (a - 1) * th * .27f)); 1 -> for (a in -1..1) box(m.x + a * tw * .25f - tw * .07f, y + th * .18f, tw * .14f, th * .64f, Color(0xFF2FA866), .5f, false); else -> { for (a in 0..5) { val q = a * PI / 3; drawCircle(Color(0xFFF0719A), tw * .15f, m + Offset((cos(q) * tw * .2f).toFloat(), (sin(q) * tw * .2f).toFloat())) }; drawCircle(Color(0xFFFFC93C), tw * .12f, m) } }
                }
                for (k in 0..3) tile(c.x - tw * 2.1f + k * tw * 1.06f, c.y + th * .06f, (k + 1) % 3); for (k in 0..1) tile(c.x - tw * 1.05f + k * tw * 1.06f, c.y - th * .98f, if (k == 0) 2 else 0)
            }
            GameId.YATZY_DICE -> { val s = u * .33f; die(c.x - s * 1.55f, c.y - s * .15f, s, 5, -9f); die(c.x + s * .55f, c.y - s * .05f, s, 3, 10f); die(c.x - s * .5f, c.y - s * .95f, s, 6, 4f); die(c.x - s * .48f, c.y + s * .22f, s, 1, -3f) }
            GameId.BRICK_BREAKER -> {
                val bw = u * .30f; val bh = u * .12f; val cols = SweetTones.map { it.body }
                for (r in 0..2) for (k in 0..4) if (!(r == 2 && k in 2..3)) box(c.x + (k - 2.5f) * bw * 1.05f, h * .12f + r * bh * 1.18f, bw, bh, cols[(r * 2 + k) % 6], .3f)
                ball(Offset(c.x + u * .12f, h * .62f), u * .06f, Color.White); box(c.x - u * .12f, h * .80f, u * .46f, u * .09f, dark, .5f)
            }
            GameId.CLASSIC_SNAKE -> {
                val s = u * .15f; val p = listOf(-3 to 1, -2 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1, 1 to 0).map { (a, b) -> c + Offset(a * s + s * .4f, b * s + s * .2f) }
                val path = Path().apply { p.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
                drawPath(path, Color(0xFF1F7A48), style = Stroke(s * .98f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, Color(0xFF4CC97C), style = Stroke(s * .78f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                for (k in intArrayOf(-1, 1)) { drawCircle(Color.White, s * .20f, p.last() + Offset(k * s * .22f, s * .06f)); drawCircle(dark, s * .10f, p.last() + Offset(k * s * .22f, s * .11f)) }; ball(c + Offset(s * 2.9f, s * .9f), s * .46f, Color(0xFFF0455F))
            }
            GameId.PEBBLE_RIPPLE_ZEN -> { for (i in 4 downTo 1) drawOval(Color.White.copy(alpha = .75f - i * .13f), Offset(c.x - u * .17f * i, c.y + u * .12f - u * .065f * i), Size(u * .34f * i, u * .13f * i), style = Stroke(u * .022f)); for ((i, t) in listOf(.34f, .26f, .18f).withIndex()) box(c.x - u * t / 2, c.y + u * (.02f - i * .115f), u * t, u * .12f, listOf(Color(0xFF6F7C8C), Color(0xFF93A0AE), Color(0xFFB9C3CC))[i], .5f) }
            else -> return false
        }
    }
    return true
}

private fun DrawScope.pips(n: Int, m: Offset, s: Float, color: Color) {
    val q = s * .25f; fun dot(x: Int, y: Int) = drawCircle(color, s * .085f, m + Offset(x * q, y * q))
    if (n % 2 == 1) dot(0, 0); if (n > 1) { dot(-1, -1); dot(1, 1) }; if (n > 3) { dot(1, -1); dot(-1, 1) }; if (n == 6) { dot(-1, 0); dot(1, 0) }
}
