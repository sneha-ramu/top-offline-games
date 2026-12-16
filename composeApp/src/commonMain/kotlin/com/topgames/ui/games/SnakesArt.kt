package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.topgames.core.games.SnakesBoard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// The pictures of Snakes & Ladders: themed boards, snakes with faces, ladders.

/** The colours of one kind of board and what grows on it. */
internal class SnakesTheme(val name: String, val a: Color, val b: Color, val ink: Color, val strip: Color, val strip2: Color, val frame: WoodTone, val small: DrawScope.(c: Offset, r: Float, kind: Int) -> Unit)

private fun DrawScope.flower(c: Offset, r: Float, petal: Color, heart: Color = Color(0xFFFFD23F)) { for (i in 0..4) { val a = i * 2 * PI.toFloat() / 5 - 1.57f; drawCircle(Color.Black, r * .40f, c + Offset(cos(a) * r * .56f, sin(a) * r * .56f + r * .08f), alpha = .10f) }; for (i in 0..4) { val a = i * 2 * PI.toFloat() / 5 - 1.57f; drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(petal, Color.White, .6f), petal), c, r), r * .40f, c + Offset(cos(a) * r * .56f, sin(a) * r * .56f)) }; drawCircle(heart, r * .30f, c); drawCircle(Color.White, r * .10f, c - Offset(r * .08f, r * .08f), alpha = .7f) }
private fun DrawScope.leafShape(c: Offset, r: Float, col: Color, turn: Float) = rotate(turn, c) { val p = Path().apply { moveTo(c.x, c.y - r); quadraticTo(c.x + r * .95f, c.y - r * .1f, c.x, c.y + r); quadraticTo(c.x - r * .95f, c.y - r * .1f, c.x, c.y - r); close() }; drawPath(p, Brush.linearGradient(listOf(lerp(col, Color.White, .35f), col), c - Offset(r * .5f, r), c + Offset(r * .5f, r))); drawLine(Color.White.copy(alpha = .5f), c - Offset(0f, r * .75f), c + Offset(0f, r * .9f), r * .09f, StrokeCap.Round) }

internal val SnakesThemes = listOf(
    SnakesTheme("Garden", Color(0xFFFFF6D8), Color(0xFFCFE9A5), Color(0xFF4E7A2C), Color(0xFF8CCB5E), Color(0xFF5FA63E), Woods.Oak) { c, r, k -> when (k % 3) { 0 -> flower(c, r, Color(0xFFFF8FA8)); 1 -> flower(c, r * .85f, Color(0xFFB79BF2)); else -> { leafShape(c - Offset(r * .35f, 0f), r * .7f, Color(0xFF6DBB4A), -35f); leafShape(c + Offset(r * .35f, 0f), r * .7f, Color(0xFF5BAA3C), 35f) } } },
    SnakesTheme("Beach", Color(0xFFFFEFC9), Color(0xFFA9E1EA), Color(0xFF2C7787), Color(0xFFF7D894), Color(0xFFE8B965), Woods.Maple) { c, r, k -> when (k % 3) {
        0 -> { val p = Path(); raceStar(p, c, r, 5, .52f); drawPath(p, Color(0xFFFF9A6B)); drawPath(p, Color(0xFFFF9A6B), style = Stroke(r * .3f, join = StrokeJoin.Round)); for (i in 0..4) { val a = i * 2 * PI.toFloat() / 5 - 1.57f; drawCircle(Color.White, r * .08f, c + Offset(cos(a) * r * .5f, sin(a) * r * .5f), alpha = .8f) } }
        1 -> { val p = Path().apply { moveTo(c.x, c.y + r * .7f); quadraticTo(c.x - r * 1.5f, c.y - r * .2f, c.x - r * .55f, c.y - r * .75f); quadraticTo(c.x, c.y - r * 1.1f, c.x + r * .55f, c.y - r * .75f); quadraticTo(c.x + r * 1.5f, c.y - r * .2f, c.x, c.y + r * .7f); close() }; drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFD9E2), Color(0xFFF59AB4)), c.y - r, c.y + r)); for (i in -2..2) drawLine(Color.White.copy(alpha = .7f), c + Offset(0f, r * .55f), c + Offset(i * r * .33f, -r * .62f), r * .07f, StrokeCap.Round) }
        else -> for (i in 0..2) drawArc(Color.White.copy(alpha = .85f), 200f, 140f, false, c + Offset(-r * .95f, -r * .5f + i * r * .5f), Size(r * 1.9f, r * .8f), style = Stroke(r * .13f, cap = StrokeCap.Round)) } },
    SnakesTheme("Jungle", Color(0xFFE6F3B8), Color(0xFF8FD0A0), Color(0xFF1F6A4B), Color(0xFF4FA66E), Color(0xFF2C7F53), Woods.Walnut) { c, r, k -> when (k % 3) { 0 -> for (i in -2..2) leafShape(c + Offset(i * r * .28f, kotlin.math.abs(i) * r * .14f), r * .78f, Color(0xFF3C9C5F), i * 30f); 1 -> flower(c, r, Color(0xFFFFA23E), Color(0xFFE5484D)); else -> { leafShape(c, r, Color(0xFF57B36C), 40f) } } },
    SnakesTheme("Snow", Color(0xFFF4F7FF), Color(0xFFB9D4F4), Color(0xFF47679E), Color(0xFFE9F1FD), Color(0xFFBFD3EF), Woods.Ebony) { c, r, k -> if (k % 3 == 2) { drawCircle(Color.White, r * .62f, c + Offset(0f, r * .35f)); drawCircle(Color.White, r * .42f, c - Offset(0f, r * .42f)); for (d in listOf(-1f, 1f)) drawCircle(Color(0xFF3A3050), r * .06f, c + Offset(d * r * .14f, -r * .48f)); drawLine(Color(0xFFFF8F2B), c - Offset(0f, r * .36f), c + Offset(r * .24f, -r * .32f), r * .10f, StrokeCap.Round); drawLine(Color(0xFFE5484D), c + Offset(-r * .34f, -r * .10f), c + Offset(r * .34f, -r * .10f), r * .14f, StrokeCap.Round) }
        else for (i in 0..2) rotate(i * 60f, c) { val col = if (k % 3 == 0) Color.White else Color(0xFF8FB5E8); drawLine(col, c - Offset(0f, r), c + Offset(0f, r), r * .15f, StrokeCap.Round); for (d in listOf(-1f, 1f)) { drawLine(col, c + Offset(0f, d * r * .62f), c + Offset(r * .28f, d * r * .9f), r * .12f, StrokeCap.Round); drawLine(col, c + Offset(0f, d * r * .62f), c + Offset(-r * .28f, d * r * .9f), r * .12f, StrokeCap.Round) } } },
    SnakesTheme("Candy", Color(0xFFFFF0F3), Color(0xFFFFC4D4), Color(0xFFA6386B), Color(0xFFFF9FBD), Color(0xFFE8709A), Woods.Cherry) { c, r, k -> when (k % 3) {
        0 -> { drawLine(Color.White, c + Offset(0f, r * .2f), c + Offset(0f, r * 1.1f), r * .16f, StrokeCap.Round); val m = c - Offset(0f, r * .25f); drawCircle(Color(0xFFFF6F91), r * .68f, m); for (i in 0..2) drawArc(Color.White, i * 120f, 70f, false, m - Offset(r * .42f, r * .42f), Size(r * .84f, r * .84f), style = Stroke(r * .15f, cap = StrokeCap.Round)); drawCircle(Color.White, r * .12f, m) }
        1 -> { for (d in listOf(-1f, 1f)) { val p = Path().apply { moveTo(c.x + d * r * .4f, c.y); lineTo(c.x + d * r * 1.1f, c.y - r * .45f); lineTo(c.x + d * r * 1.1f, c.y + r * .45f); close() }; drawPath(p, Color(0xFF8ED8C8)) }; drawCircle(Brush.linearGradient(listOf(Color(0xFFD6FFF3), Color(0xFF55C6AE)), c - Offset(r * .5f, r * .5f), c + Offset(r * .5f, r * .5f)), r * .56f, c); drawCircle(Color.White, r * .13f, c - Offset(r * .18f, r * .2f), alpha = .8f) }
        else -> { val p = Path().apply { moveTo(c.x, c.y + r * .8f); cubicTo(c.x - r * 1.5f, c.y - r * .15f, c.x - r * .7f, c.y - r * 1.1f, c.x, c.y - r * .35f); cubicTo(c.x + r * .7f, c.y - r * 1.1f, c.x + r * 1.5f, c.y - r * .15f, c.x, c.y + r * .8f); close() }; drawPath(p, Brush.linearGradient(listOf(Color(0xFFFFB0C4), Color(0xFFE23D6B)), c - Offset(r, r), c + Offset(r, r))) } } }
)

private val snakeColors = listOf(Color(0xFF4CB85C) to Color(0xFFFFE36B), Color(0xFF8D62D9) to Color(0xFFFFA8D0), Color(0xFFFF8A3D) to Color(0xFFFFF0C2), Color(0xFF2F9BE0) to Color(0xFFB8F0FF), Color(0xFFE9507A) to Color(0xFFFFD7A0), Color(0xFF17A79A) to Color(0xFFD8FF9B), Color(0xFFD9423A) to Color(0xFFFFD23F), Color(0xFFB7A01E) to Color(0xFF5B4A12))

/** One snake lying on the board, its head at [head] and its tail at [tail]. Everything costly is worked out once. */
internal class SnakeShape(val head: Offset, val tail: Offset, val c: Float, val kind: Int) {
    private val long = (tail - head).getDistance(); private val dir = (tail - head) / max(1f, long); private val side = Offset(-dir.y, dir.x)
    private val waves = max(1f, (long / (c * 1.9f)).roundToInt() / 2f + .5f); private val turn = if (kind % 2 == 0) 1f else -1f; private val amp = min(c * .30f, long * .16f)
    val colors = snakeColors[kind % snakeColors.size]
    /** A place on its back, 0 at the head, 1 at the tip of the tail. */
    fun spine(t: Float, wriggle: Float = 0f): Offset { val room = sin(PI.toFloat() * t.coerceIn(0f, 1f)).coerceAtLeast(0f).pow(.55f); return head + dir * (long * t) + side * (sin(t * waves * 2 * PI.toFloat() + wriggle) * amp * room * turn) }
    private fun half(t: Float) = c * (if (t < .06f) .115f + .7f * t else .157f * (1f - .35f * t)) * (if (t > .72f) (1f - (t - .72f) / .28f).pow(.75f).coerceAtLeast(.08f) else 1f)
    private fun across(t: Float, w: Float): Offset { val d = spine(min(1f, t + .01f), w) - spine(max(0f, t - .01f), w); val l = max(.001f, d.getDistance()); return Offset(-d.y / l, d.x / l) }
    private class Body(val skin: Path, val marks: List<Path>, val shine: Path, val belly: Path)
    private fun body(w: Float): Body {
        val n = (long / c * 12).toInt().coerceIn(28, 110); val l = ArrayList<Offset>(); val r = ArrayList<Offset>(); val shine = Path(); val belly = Path()
        for (i in 0..n) { val t = i / n.toFloat(); val p = spine(t, w); val a = across(t, w); val h = half(t); l += p + a * h; r += p - a * h; val lit = a.x * -.5f + a.y * -.86f; val up = a * (lit / (kotlin.math.abs(lit) + .16f) * 1.16f); val q = p + up * (h * .42f); val z = p - up * (h * .62f); if (t in .03f.. .90f) { if (shine.isEmpty) shine.moveTo(q.x, q.y) else shine.lineTo(q.x, q.y); if (belly.isEmpty) belly.moveTo(z.x, z.y) else belly.lineTo(z.x, z.y) } }
        val skin = Path().apply { moveTo(l[0].x, l[0].y); for (p in l.drop(1)) lineTo(p.x, p.y); for (p in r.reversed()) lineTo(p.x, p.y); close() }
        val marks = ArrayList<Path>(); val gap = c * .40f / long; var t = .10f; var k = 0
        while (t < .93f) {
            val p = spine(t, w); val a = across(t, w); val d = Offset(a.y, -a.x); val h = half(t); val m = Path()
            when (kind % 3) {
                0 -> { val z = h * .50f; m.moveTo((p + a * h * .92f + d * z * .5f).x, (p + a * h * .92f + d * z * .5f).y); val q = p + d * z * 1.5f; val e = p - a * h * .92f + d * z * .5f; m.quadraticTo(q.x, q.y, e.x, e.y); val f = p - a * h * .92f - d * z * .5f; m.lineTo(f.x, f.y); val q2 = p + d * z * .5f; val g = p + a * h * .92f - d * z * .5f; m.quadraticTo(q2.x, q2.y, g.x, g.y) }
                1 -> m.addOval(Rect(p + a * (h * .22f * if (k % 2 == 0) 1 else -1), h * .48f))
                else -> { val z = h * .85f; for ((i, q) in listOf(p + d * z, p + a * h * .6f, p - d * z, p - a * h * .6f).withIndex()) if (i == 0) m.moveTo(q.x, q.y) else m.lineTo(q.x, q.y) }
            }
            m.close(); marks += m; t += gap; k++
        }
        return Body(skin, marks, shine, belly)
    }
    private val still by lazy { body(0f) }
    fun draw(d: DrawScope, wriggle: Float = 0f, open: Float = 0f, blink: Boolean = false, happy: Boolean = false) = with(d) {
        val b = if (wriggle == 0f) still else body(wriggle); val (skin, mark) = colors; val edge = lerp(skin, Color(0xFF2A1040), .55f)
        drawPath(Path().apply { addPath(b.skin, Offset(c * .05f, c * .09f)) }, Color(0xFF2A1430).copy(alpha = .26f)); drawPath(b.skin, edge, style = Stroke(c * .055f, join = StrokeJoin.Round)); drawPath(b.skin, skin)
        for (m in b.marks) drawPath(m, mark, alpha = .88f)
        drawPath(b.belly, edge.copy(alpha = .28f), style = Stroke(c * .075f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(b.shine, Color.White.copy(alpha = .42f), style = Stroke(c * .045f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawSnakeHead(head - dir * (c * .06f), c * .30f, skin, (dir.x * 26f).coerceIn(-24f, 24f), open, blink, happy)
    }
}

/** A friendly snake's face that looks at you. [open] 0..1 opens the mouth wide. */
internal fun DrawScope.drawSnakeHead(m: Offset, r: Float, skin: Color, tilt: Float = 0f, open: Float = 0f, blink: Boolean = false, happy: Boolean = false) = rotate(tilt, m) {
    val edge = lerp(skin, Color(0xFF2A1040), .55f); val w = r * (1.06f + .10f * open); val h = r * (.92f + .30f * open)
    drawOval(Color(0xFF2A1430).copy(alpha = .28f), m + Offset(-w + r * .12f, -h + r * .24f), Size(w * 2, h * 2))
    // Tongue.
    if (open < .3f) { val p = Path().apply { moveTo(m.x, m.y + h * .80f); lineTo(m.x, m.y + h * 1.30f); moveTo(m.x, m.y + h * 1.28f); lineTo(m.x - r * .16f, m.y + h * 1.52f); moveTo(m.x, m.y + h * 1.28f); lineTo(m.x + r * .16f, m.y + h * 1.52f) }; drawPath(p, Color(0xFFE5305A), style = Stroke(r * .13f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    drawOval(edge, m - Offset(w + r * .07f, h + r * .07f), Size((w + r * .07f) * 2, (h + r * .07f) * 2)); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(skin, Color.White, .48f), skin, lerp(skin, edge, .35f)), m - Offset(r * .34f, r * .46f), r * 1.75f), m - Offset(w, h), Size(w * 2, h * 2))
    for (d in listOf(-1f, 1f)) { val e = m + Offset(d * r * .44f, -h * .46f); drawCircle(edge, r * .42f, e); drawCircle(Color.White, r * .36f, e)
        if (blink || happy) drawArc(Color(0xFF2B1A2E), if (happy) 200f else 20f, 140f, false, e - Offset(r * .20f, r * .14f), Size(r * .40f, r * .30f), style = Stroke(r * .10f, cap = StrokeCap.Round)) else { drawCircle(Color(0xFF2B1A2E), r * .21f, e + Offset(-d * r * .05f, r * .06f)); drawCircle(Color.White, r * .085f, e + Offset(-d * r * .05f - r * .08f, -r * .03f)) } }
    for (d in listOf(-1f, 1f)) { drawCircle(Color(0xFFFF6F7F).copy(alpha = .45f), r * .18f, m + Offset(d * r * .70f, h * .26f)); drawCircle(edge, r * .045f, m + Offset(d * r * .13f, h * .10f)) }
    if (open > .05f) { val o = Size(r * (.8f + .5f * open), r * (.22f + .78f * open)); val q = m + Offset(-o.width / 2, h * .30f); drawOval(Color(0xFF6E1B33), q, o); drawOval(Color(0xFFFF7A90), q + Offset(o.width * .22f, o.height * .50f), Size(o.width * .56f, o.height * .46f)) }
    else drawArc(edge, 18f, 144f, false, m + Offset(-r * .44f, h * .06f), Size(r * .88f, r * .56f), style = Stroke(r * .10f, cap = StrokeCap.Round))
}

/** A wooden ladder from [a] (its foot) to [b], [c] the size of a square. */
internal fun DrawScope.drawLadder(a0: Offset, b0: Offset, c: Float, wood: Color = Color(0xFFD9963F)) {
    val d = (b0 - a0) / max(1f, (b0 - a0).getDistance()); val a = a0 - d * (c * .20f); val b = b0 + d * (c * .20f); val s = Offset(-d.y, d.x) * (c * .18f); val dark = lerp(wood, Color(0xFF3A1608), .55f); val light = lerp(wood, Color.White, .45f); val l = (b - a).getDistance(); val n = max(2, (l / (c * .40f)).roundToInt())
    val sh = Offset(c * .06f, c * .09f); for (k in listOf(-1f, 1f)) drawLine(Color(0xFF2A1430).copy(alpha = .24f), a + s * k + sh, b + s * k + sh, c * .10f, StrokeCap.Round); for (i in 1 until n) { val p = a + d * (l * i / n); drawLine(Color(0xFF2A1430).copy(alpha = .20f), p - s + sh, p + s + sh, c * .07f) }
    for (i in 1 until n) { val p = a + d * (l * i / n); drawLine(dark, p - s, p + s, c * .098f); drawLine(wood, p - s, p + s, c * .066f); drawLine(light.copy(alpha = .8f), p - s - Offset(0f, c * .016f), p + s - Offset(0f, c * .016f), c * .018f) }
    for (k in listOf(-1f, 1f)) { drawLine(dark, a + s * k, b + s * k, c * .128f, StrokeCap.Round); drawLine(wood, a + s * k, b + s * k, c * .092f, StrokeCap.Round); val o = Offset(-c * .016f, -c * .012f); drawLine(light.copy(alpha = .75f), a + s * k + o, b + s * k + o, c * .022f, StrokeCap.Round); for (i in 1 until n) { val p = a + d * (l * i / n) + s * k; drawCircle(dark, c * .022f, p) } }
}
/** Places of the rungs, foot first, for climbing. */
internal fun rungs(a: Offset, b: Offset, c: Float): List<Offset> { val n = max(2, ((b - a).getDistance() / (c * .5f)).roundToInt()); return (0..n).map { a + (b - a) * (it / n.toFloat()) } }

/** Where everything lies: squares, and a strip of ground below them where everybody starts. */
internal class SnakesSpace(val w: Float, val board: SnakesBoard) {
    val edge = w * .030f; val cell = (w - edge * 2) / board.cols; val strip = cell * STRIP; val h = edge * 2 + cell * board.rows + strip
    fun mid(s: Int, seat: Int = 0): Offset = if (s <= 0) Offset(edge + cell * (.62f + seat * .74f), h - edge - strip * .56f) else Offset(edge + board.x(s) * cell, edge + (board.rows - board.y(s)) * cell)
    val snakes = board.snakes.entries.mapIndexed { i, (h, t) -> h to SnakeShape(mid(h) - Offset(0f, cell * .04f), mid(t) + Offset(0f, cell * .12f), cell, i + board.theme) }.toMap()
    companion object { const val STRIP = .86f; fun ratio(b: SnakesBoard): Float { val c = .94f / b.cols; return 1f / (.06f + c * (b.rows + STRIP)) } }
}

/** Squares, numbers, little things that grow there, the ladders and the frame; the snakes lie on top and are drawn live. */
internal fun DrawScope.drawSnakesBoard(sp: SnakesSpace, ink: TextMeasurer, level: Int) {
    val th = SnakesThemes[sp.board.theme]; val c = sp.cell; val b = sp.board; val rng = Random(level * 31 + 7)
    drawRect(th.strip2, Offset(sp.edge / 2, sp.edge / 2), Size(size.width - sp.edge, size.height - sp.edge))
    val busy = b.ladders.keys + b.ladders.values + b.snakes.keys + b.snakes.values
    for (s in 1..b.last) {
        val m = sp.mid(s); val o = m - Offset(c / 2, c / 2); val light = ((s - 1) / b.cols + (if (((s - 1) / b.cols) % 2 == 0) (s - 1) % b.cols else b.cols - 1 - (s - 1) % b.cols)) % 2 == 0; val col = if (light) th.a else th.b; val v = rng.nextFloat() * .05f
        drawRect(Brush.linearGradient(listOf(lerp(col, Color.White, .30f), lerp(col, Color.Black, v * .6f), lerp(col, th.ink, .10f + v)), o, o + Offset(c, c)), o, Size(c + .6f, c + .6f)); drawRect(Color.White.copy(alpha = .40f), o + Offset(c * .03f, c * .03f), Size(c * .94f, c * .94f), style = Stroke(c * .022f))
        if (s !in busy && s != b.last && rng.nextInt(100) < 26) th.small(this, m + Offset(c * .16f, c * .15f), c * .17f, rng.nextInt(9))
    }
    // Small arrows where the way turns up to the next row.
    for (r in 0 until b.rows - 1) { val m = (sp.mid((r + 1) * b.cols) + sp.mid((r + 1) * b.cols + 1)) / 2f; val p = Path().apply { moveTo(m.x, m.y - c * .13f); lineTo(m.x + c * .13f, m.y + c * .05f); lineTo(m.x - c * .13f, m.y + c * .05f); close() }; drawPath(p, th.ink.copy(alpha = .55f)); drawPath(p, th.ink.copy(alpha = .55f), style = Stroke(c * .04f, join = StrokeJoin.Round)) }
    // The strip of ground in front, with the way onto square 1.
    val top = size.height - sp.edge - sp.strip; drawRect(Brush.verticalGradient(listOf(lerp(th.strip, Color.White, .15f), th.strip, th.strip2), top, size.height - sp.edge), Offset(sp.edge, top), Size(size.width - sp.edge * 2, sp.strip)); drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .22f), Color.Transparent), top, top + c * .14f), Offset(sp.edge, top), Size(size.width - sp.edge * 2, c * .14f))
    for (i in 0..3) { val m = sp.mid(0, i); drawOval(Color.Black.copy(alpha = .16f), m + Offset(-c * .30f, c * .10f), Size(c * .60f, c * .26f)) }
    var x = sp.edge + c * 3.7f; var k = 0; while (x < size.width - sp.edge - c * .4f) { th.small(this, Offset(x, top + sp.strip * (.40f + .22f * (k % 2))), c * (.18f + .04f * (k % 3)), k); x += c * (.62f + rng.nextFloat() * .25f); k++ }
    for ((f, t) in b.ladders) drawLadder(sp.mid(f), sp.mid(t), c)
    // Each number takes the corner of its square that no ladder, snake or arrow covers, the upper left one if it can.
    val things = ArrayList<Pair<Offset, Float>>()
    for ((f, t) in b.ladders) for (i in 0..40) things += (sp.mid(f) + (sp.mid(t) - sp.mid(f)) * (i / 40f)) to c * .22f
    for (shape in sp.snakes.values) for (k in 0..40) things += shape.spine(k / 40f) to c * (if (k == 0) .36f else .19f)
    for (r in 0 until b.rows - 1) things += (sp.mid((r + 1) * b.cols) + sp.mid((r + 1) * b.cols + 1)) / 2f to c * .15f
    for (s in 1..b.last) {
        val t = ink.measure("$s", TextStyle(th.ink, fontSize = (c / density * .225f).sp / fontScale, fontWeight = FontWeight.Black, shadow = Shadow(lerp(th.a, Color.White, .6f), Offset.Zero, c * .10f))); val w = t.size.width / 2f; val h = c * .11f; val m = sp.mid(s); val near = things.filter { (it.first - m).getDistance() < c * 1.3f }
        val spots = listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1).map { (x, y) -> m + Offset(x * (c * .44f - w), y * c * .335f) }
        fun free(o: Offset) = near.minOfOrNull { (p, r) -> Offset(max(0f, kotlin.math.abs(p.x - o.x) - w), max(0f, kotlin.math.abs(p.y - o.y) - h)).getDistance() - r } ?: c
        val o = spots.firstOrNull { free(it) > c * .01f } ?: spots.maxBy { free(it) }; drawText(t, topLeft = o - Offset(w, t.size.height / 2f))
    }
    drawGoal(sp.mid(b.last) + Offset(c * .10f, c * .10f), c * .36f)
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .12f), Color.Transparent, Color.Black.copy(alpha = .06f)), Offset.Zero, Offset(size.width, size.height)), Offset(sp.edge, sp.edge), Size(size.width - sp.edge * 2, size.height - sp.edge * 2))
    drawWoodFrame(Rect(0f, 0f, size.width, size.height), sp.edge, th.frame, sp.edge * 1.3f)
}

/** The golden cup on the last square. */
internal fun DrawScope.drawGoal(c: Offset, r: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFE27A).copy(alpha = .7f), Color.Transparent), c, r * 1.25f), r * 1.25f, c)
    val gold = Brush.linearGradient(listOf(Color(0xFFFFF3C0), Color(0xFFF2B93B), Color(0xFFB9771B)), c - Offset(r, r), c + Offset(r, r)); val dark = Color(0xFF8A5512)
    for (d in listOf(-1f, 1f)) { drawArc(dark, 0f, 360f, false, Offset(c.x + d * r * .50f - r * .26f, c.y - r * .58f), Size(r * .52f, r * .56f), style = Stroke(r * .20f)); drawArc(Color(0xFFF2B93B), 0f, 360f, false, Offset(c.x + d * r * .50f - r * .26f, c.y - r * .58f), Size(r * .52f, r * .56f), style = Stroke(r * .10f)) }
    fun cup() = Path().apply { moveTo(c.x - r * .56f, c.y - r * .74f); lineTo(c.x + r * .56f, c.y - r * .74f); quadraticTo(c.x + r * .52f, c.y + r * .12f, c.x + r * .10f, c.y + r * .22f); lineTo(c.x + r * .10f, c.y + r * .48f); lineTo(c.x + r * .40f, c.y + r * .74f); lineTo(c.x - r * .40f, c.y + r * .74f); lineTo(c.x - r * .10f, c.y + r * .48f); lineTo(c.x - r * .10f, c.y + r * .22f); quadraticTo(c.x - r * .52f, c.y + r * .12f, c.x - r * .56f, c.y - r * .74f); close() }
    drawPath(cup(), dark, style = Stroke(r * .13f, join = StrokeJoin.Round)); drawPath(cup(), gold); val s = Path(); raceStar(s, c - Offset(0f, r * .34f), r * .24f, 5, .5f); drawPath(s, Color.White.copy(alpha = .9f)); drawLine(Color.White.copy(alpha = .6f), c + Offset(-r * .42f, -r * .62f), c + Offset(-r * .34f, -r * .14f), r * .08f, StrokeCap.Round)
}

/** A wooden flute that keeps snakes still. */
internal fun DrawScope.drawFlute(c: Offset, r: Float, notes: Boolean = false, alpha: Float = 1f) {
    rotate(-32f, c) { val h = r * .34f; drawRoundRect(Color.Black.copy(alpha = .2f * alpha), Offset(c.x - r, c.y - h / 2 + r * .12f), Size(r * 2, h), CornerRadius(h / 2)); drawRoundRect(Color(0xFF7A3F16), Offset(c.x - r * 1.03f, c.y - h / 2 - r * .03f), Size(r * 2.06f, h + r * .06f), CornerRadius(h / 2), alpha = alpha); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD59A), Color(0xFFD98F45), Color(0xFF9C5A22)), c.y - h / 2, c.y + h / 2), Offset(c.x - r, c.y - h / 2), Size(r * 2, h), CornerRadius(h / 2), alpha = alpha)
        for (i in 0..3) drawCircle(Color(0xFF4A200A), r * .075f, Offset(c.x - r * .18f + i * r * .28f, c.y - h * .04f), alpha = alpha); drawRect(Color(0xFFE8C15A), Offset(c.x - r * .62f, c.y - h / 2), Size(r * .12f, h), alpha = alpha) }
    if (notes) for ((x, y) in listOf(.62f to -.82f, 1.05f to -.40f)) { val p = c + Offset(x * r, y * r); drawCircle(Color(0xFF7A3E8E), r * .12f, p, alpha = alpha); drawLine(Color(0xFF7A3E8E), p + Offset(r * .10f, 0f), p + Offset(r * .10f, -r * .42f), r * .06f, StrokeCap.Round, alpha = alpha); drawLine(Color(0xFF7A3E8E), p + Offset(r * .10f, -r * .42f), p + Offset(r * .30f, -r * .30f), r * .08f, StrokeCap.Round, alpha = alpha) }
}
