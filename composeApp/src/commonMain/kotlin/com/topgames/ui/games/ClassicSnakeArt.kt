package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.topgames.core.games.Snake
import com.topgames.core.games.SnakeBlock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ==================== THE GARDEN ====================

internal class SnakeLand(val lawn: Color, val lawn2: Color, val blade: Color, val hedge: Color, val hedgeDark: Color, val petal: List<Color>, val leaf: Color)
private val SnakeDays = listOf(
    SnakeLand(Color(0xFFA9DD6E), Color(0xFF9BD361), Color(0xFF7BBB48), Color(0xFF5DB055), Color(0xFF2F7E42), listOf(Color(0xFFFFFFFF), Color(0xFFFFE066), Color(0xFFFF9CC2)), Color(0xFF4FA64A)),
    SnakeLand(Color(0xFFF2DDA0), Color(0xFFEBD391), Color(0xFFD3B566), Color(0xFFE39A45), Color(0xFFAE5F2A), listOf(Color(0xFFFF8A4C), Color(0xFFFFC23C), Color(0xFFE8574E)), Color(0xFFB9812F)),
    SnakeLand(Color(0xFF9FE0C4), Color(0xFF8FD6B7), Color(0xFF5FB495), Color(0xFF3FA58C), Color(0xFF1F6E68), listOf(Color(0xFFD9B8FF), Color(0xFFFFFFFF), Color(0xFFFFB3D6)), Color(0xFF2E9277)),
    SnakeLand(Color(0xFFCFE3F7), Color(0xFFC1D8F0), Color(0xFF98B7DA), Color(0xFF7FB3C9), Color(0xFF40708F), listOf(Color(0xFFFFFFFF), Color(0xFF9CCBFF), Color(0xFFE6D4FF)), Color(0xFF5C93A8)),
    SnakeLand(Color(0xFFF5C9D4), Color(0xFFEFBCCA), Color(0xFFD893A8), Color(0xFFE28BA9), Color(0xFFA84F78), listOf(Color(0xFFFFFFFF), Color(0xFFFF7FB0), Color(0xFFFFE08A)), Color(0xFF6FA85E)))
internal fun snakeLand(i: Int, dark: Boolean): SnakeLand { val d = SnakeDays[i.mod(SnakeDays.size)]; if (!dark) return d; val n = Color(0xFF14183F); fun k(c: Color, a: Float = .62f) = lerp(c, n, a)
    return SnakeLand(k(d.lawn), k(d.lawn2, .68f), k(d.blade, .58f), k(d.hedge, .52f), k(d.hedgeDark, .66f), d.petal.map { k(it, .22f) }, k(d.leaf, .5f)) }

/** Everything that stands still: lawn, hedge or open border, stones, beds, water. Drawn once, not every frame. */
internal fun DrawScope.drawSnakeGarden(garden: Array<SnakeBlock>, walls: Boolean, l: SnakeLand, dark: Boolean, u: Float, o: Offset, seed: Int) {
    val w = Snake.COLS * u; val h = Snake.ROWS * u; val path = Path()
    drawRect(l.hedgeDark)
    drawRect(l.lawn, o, Size(w, h))
    for (y in 0 until Snake.ROWS) for (x in 0 until Snake.COLS) if ((x + y) % 2 == 0) drawRoundRect(l.lawn2, o + Offset(x * u, y * u), Size(u, u), CornerRadius(u * .22f))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .10f else .28f), Color.Transparent), o + Offset(w * .28f, h * .18f), w * .95f), o, Size(w, h)); drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, l.hedgeDark.copy(alpha = .22f)), o + Offset(w / 2, h / 2), h * .68f), o, Size(w, h))
    // Grass tufts and small flowers.
    for (i in 0 until 46) { val c = o + Offset(w * scatter(i + seed * 50, 1), h * scatter(i + seed * 50, 2)); val s = u * (.10f + .07f * scatter(i, 3)); if (i % 4 != 0) for (q in -1..1) drawLine(l.blade, c, c + Offset(q * s * .75f, -s * (1.3f - abs(q) * .3f)), u * .035f, StrokeCap.Round, alpha = .75f) else drawSnakeFlower(c, s * .95f, l.petal[i % 3]) }
    // Water first, as one soft pool for squares that touch.
    path.rewind(); fun wet(x: Int, y: Int) = x in 0 until Snake.COLS && y in 0 until Snake.ROWS && garden[Snake.at(x, y)] == SnakeBlock.WATER
    for (y in 0 until Snake.ROWS) for (x in 0 until Snake.COLS) if (wet(x, y)) { val p = o + Offset(x * u, y * u); val e = u * .05f; val r = u * .42f; path.addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(p.x + (if (wet(x - 1, y)) 0f else e), p.y + (if (wet(x, y - 1)) 0f else e), p.x + u - (if (wet(x + 1, y)) 0f else e), p.y + u - (if (wet(x, y + 1)) 0f else e)), corner(!wet(x - 1, y) && !wet(x, y - 1), r), corner(!wet(x + 1, y) && !wet(x, y - 1), r), corner(!wet(x + 1, y) && !wet(x, y + 1), r), corner(!wet(x - 1, y) && !wet(x, y + 1), r))) }
    if (!path.isEmpty) { drawPath(path, Color(0xFF8D7C66).let { if (dark) lerp(it, Color.Black, .5f) else it }, style = Stroke(u * .20f, join = StrokeJoin.Round)); drawPath(path, Color(0xFFD9CBB0).let { if (dark) lerp(it, Color(0xFF14183F), .55f) else it }, style = Stroke(u * .11f, join = StrokeJoin.Round)); drawPath(path, Brush.linearGradient(if (dark) listOf(Color(0xFF2E6FA8), Color(0xFF173F78)) else listOf(Color(0xFF8BE3F7), Color(0xFF3FA4E0)), o, o + Offset(w, h))) }
    for (y in 0 until Snake.ROWS) for (x in 0 until Snake.COLS) { val c = o + Offset((x + .5f) * u, (y + .5f) * u); val i = Snake.at(x, y); when (garden[i]) {
        SnakeBlock.WATER -> { for (q in 0..1) { val s = c + Offset((scatter(i, 5 + q) - .5f) * u * .4f, (q - .5f) * u * .45f); drawLine(Color.White, s - Offset(u * .12f, 0f), s + Offset(u * .12f, 0f), u * .035f, StrokeCap.Round, alpha = .5f) }; if (scatter(i, 9) < .45f) { val p = c + Offset(u * .08f, u * .05f); drawArc(Color(0xFF3E9E57).let { if (dark) lerp(it, Color.Black, .4f) else it }, 30f, 310f, true, p - Offset(u * .25f, u * .18f), Size(u * .50f, u * .36f)); drawSnakeFlower(p - Offset(u * .05f, u * .06f), u * .13f, Color(0xFFFFC4E1)) } }
        SnakeBlock.STONE -> drawSnakeStone(c, u, i, dark, l, path)
        SnakeBlock.FLOWERS -> { drawOval(Color.Black, c + Offset(-u * .42f, -u * .26f), Size(u * .9f, u * .76f), alpha = .16f); drawRoundRect(Color(0xFF8A5A3A).let { if (dark) lerp(it, Color.Black, .45f) else it }, c - Offset(u * .44f, u * .40f), Size(u * .88f, u * .84f), CornerRadius(u * .26f)); drawRoundRect(Color(0xFF6E432A).let { if (dark) lerp(it, Color.Black, .45f) else it }, c - Offset(u * .37f, u * .33f), Size(u * .74f, u * .70f), CornerRadius(u * .20f))
            for (q in 0..4) { val p = c + Offset(listOf(-.22f, .20f, 0f, -.18f, .23f)[q] * u, listOf(-.18f, -.20f, .02f, .22f, .20f)[q] * u); for (k in listOf(-1f, 1f)) drawOval(l.leaf, p + Offset(k * u * .11f - u * .09f, u * .04f), Size(u * .18f, u * .11f)); drawSnakeFlower(p - Offset(0f, u * .03f), u * .145f, l.petal[(q + i) % 3]) } }
        SnakeBlock.BUSH -> drawSnakeBush(c, u, l, i)
        SnakeBlock.LOG -> { val left = x > 0 && garden[i - 1] == SnakeBlock.LOG; val right = x < Snake.COLS - 1 && garden[i + 1] == SnakeBlock.LOG; val a = c.x - u * (if (left) .5f else .40f); val b = c.x + u * (if (right) .5f else .40f); fun k(q: Color) = if (dark) lerp(q, Color(0xFF14183F), .5f) else q
            drawRect(Color.Black, Offset(a, c.y + u * .26f), Size(b - a, u * .16f), alpha = .16f); drawRoundRect(Brush.verticalGradient(listOf(k(Color(0xFFC08A58)), k(Color(0xFF94613A)), k(Color(0xFF6A4026))), c.y - u * .34f, c.y + u * .34f), Offset(a, c.y - u * .34f), Size(b - a, u * .68f), CornerRadius(if (left && right) 0f else u * .06f)); for (q in 0..2) { val yy = c.y + u * (-.16f + .17f * q); drawLine(k(Color(0xFF5A351F)), Offset(a + u * (.08f + .2f * scatter(i, q)), yy), Offset(a + u * (.45f + .4f * scatter(i, q + 4)), yy), u * .03f, StrokeCap.Round, alpha = .55f) }
            if (!right) { drawOval(k(Color(0xFF7C4C2C)), Offset(b - u * .15f, c.y - u * .34f), Size(u * .30f, u * .68f)); drawOval(k(Color(0xFFF0CD98)), Offset(b - u * .115f, c.y - u * .28f), Size(u * .23f, u * .56f)); drawOval(k(Color(0xFFCB9A62)), Offset(b - u * .06f, c.y - u * .15f), Size(u * .12f, u * .30f), style = Stroke(u * .03f)) }
            if (!left) drawOval(k(Color(0xFF7C4C2C)), Offset(a - u * .10f, c.y - u * .33f), Size(u * .2f, u * .66f)); if (scatter(i, 12) < .5f) { drawOval(l.leaf, Offset(c.x - u * .22f, c.y - u * .42f), Size(u * .36f, u * .16f)); drawOval(lerp(l.leaf, Color.White, .25f), Offset(c.x - u * .16f, c.y - u * .42f), Size(u * .2f, u * .08f)) } }
        else -> {} } }
    // The border: a hedge you cannot pass, or low stones with gaps that lead round to the other side.
    if (walls) { val r = u * .40f; val nx = (w / (u * .62f)).toInt(); val ny = (h / (u * .62f)).toInt(); fun puff(c: Offset, i: Int) { val q = r * (.88f + .24f * scatter(i, 7)); drawCircle(l.hedgeDark, q * 1.06f, c + Offset(0f, u * .08f)) }
        fun top(c: Offset, i: Int) { val q = r * (.88f + .24f * scatter(i, 7)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(l.hedge, Color.White, .30f), l.hedge, lerp(l.hedge, l.hedgeDark, .55f)), c - Offset(q * .35f, q * .42f), q * 1.5f), q, c); if (i % 5 == 0) drawSnakeFlower(c - Offset(q * .1f, q * .1f), u * .12f, l.petal[(i / 5) % 3]) }
        val ring = ArrayList<Offset>(); for (i in 0..nx) { ring += Offset(o.x + w * i / nx, o.y - u * .30f); ring += Offset(o.x + w * i / nx, o.y + h + u * .30f) }; for (i in 0..ny) { ring += Offset(o.x - u * .30f, o.y + h * i / ny); ring += Offset(o.x + w + u * .30f, o.y + h * i / ny) }; drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .20f), Color.Transparent), o.y, o.y + u * .42f), o, Size(w, u * .42f)); drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .16f), Color.Transparent), o.x, o.x + u * .34f), o, Size(u * .34f, h)); ring.forEachIndexed { i, c -> puff(c, i) }; ring.forEachIndexed { i, c -> top(c, i) } }
    else { drawRect(lerp(l.lawn2, l.hedgeDark, .35f), Offset.Zero, Size(size.width, o.y)); drawRect(lerp(l.lawn2, l.hedgeDark, .35f), Offset(0f, o.y + h), Size(size.width, size.height - o.y - h)); drawRect(lerp(l.lawn2, l.hedgeDark, .35f), Offset(0f, o.y), Size(o.x, h)); drawRect(lerp(l.lawn2, l.hedgeDark, .35f), Offset(o.x + w, o.y), Size(size.width - o.x - w, h))
        val pale = lerp(l.lawn, Color.White, if (dark) .35f else .72f); drawRect(pale, o, Size(w, h), style = Stroke(u * .07f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .26f, u * .24f))))
        for (x in 1 until Snake.COLS step 2) for (s in listOf(-1f, 1f)) arrow(Offset(o.x + (x + .5f) * u, if (s < 0) o.y - u * .30f else o.y + h + u * .30f), Offset(0f, s), u * .15f, pale, path); for (y in 1 until Snake.ROWS step 2) for (s in listOf(-1f, 1f)) arrow(Offset(if (s < 0) o.x - u * .30f else o.x + w + u * .30f, o.y + (y + .5f) * u), Offset(s, 0f), u * .15f, pale, path) }
}
private fun corner(round: Boolean, r: Float) = if (round) CornerRadius(r) else CornerRadius.Zero
private fun DrawScope.arrow(c: Offset, d: Offset, r: Float, color: Color, path: Path) { val n = Offset(-d.y, d.x); path.rewind(); (c - d * r * .5f + n * r).let { path.moveTo(it.x, it.y) }; (c + d * r * .6f).let { path.lineTo(it.x, it.y) }; (c - d * r * .5f - n * r).let { path.lineTo(it.x, it.y) }; drawPath(path, color, style = Stroke(r * .5f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .8f) }
internal fun DrawScope.drawSnakeFlower(c: Offset, r: Float, petal: Color) { for (i in 0..4) { val a = i * 2f * PI.toFloat() / 5f - .3f; drawCircle(petal, r * .52f, c + Offset(cos(a), sin(a)) * (r * .60f)) }; drawCircle(if (petal.red > .9f && petal.green > .8f && petal.blue < .7f) Color(0xFFE8853A) else Color(0xFFFFCB3D), r * .42f, c) }
private fun DrawScope.drawSnakeStone(c: Offset, u: Float, i: Int, dark: Boolean, l: SnakeLand, path: Path) {
    fun k(q: Color) = if (dark) lerp(q, Color(0xFF14183F), .48f) else q
    drawOval(Color.Black, c + Offset(-u * .40f, u * .02f), Size(u * .92f, u * .44f), alpha = .18f); path.rewind(); for (q in 0..7) { val a = q * PI.toFloat() / 4f; val r = u * (.40f + .06f * scatter(i, q)); val p = c + Offset(cos(a) * r, sin(a) * r * .86f); val b = a + PI.toFloat() / 8f; val m = c + Offset(cos(b) * u * .47f, sin(b) * u * .41f); if (q == 0) path.moveTo(p.x, p.y); val n = (q + 1) % 8; val e = c + Offset(cos(n * PI.toFloat() / 4f) * u * (.40f + .06f * scatter(i, n)), sin(n * PI.toFloat() / 4f) * u * (.40f + .06f * scatter(i, n)) * .86f); path.quadraticTo(m.x, m.y, e.x, e.y) }
    drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(k(Color(0xFFF4F1F6)), k(Color(0xFFBDB8C9)), k(Color(0xFF7F7A93))), c - Offset(u * .16f, u * .20f), u * .72f)); drawOval(Color.White, c + Offset(-u * .26f, -u * .30f), Size(u * .28f, u * .14f), alpha = if (dark) .25f else .65f); drawOval(l.leaf, c + Offset(u * .02f, u * .12f), Size(u * .30f, u * .16f), alpha = .8f); drawOval(lerp(l.leaf, Color.White, .3f), c + Offset(u * .06f, u * .12f), Size(u * .16f, u * .07f), alpha = .8f)
}
internal fun DrawScope.drawSnakeRock(c: Offset, u: Float, l: SnakeLand, path: Path) = drawSnakeStone(c, u, 5, false, l, path)
private fun DrawScope.drawSnakeBush(c: Offset, u: Float, l: SnakeLand, i: Int) { drawOval(Color.Black, c + Offset(-u * .42f, u * .02f), Size(u * .94f, u * .46f), alpha = .18f); for ((x, y, r) in listOf(Triple(-.20f, .10f, .27f), Triple(.20f, .12f, .26f), Triple(0f, -.13f, .31f))) { val p = c + Offset(x * u, y * u); drawCircle(l.hedgeDark, r * u * 1.07f, p + Offset(0f, u * .03f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(l.hedge, Color.White, .36f), l.hedge, lerp(l.hedge, l.hedgeDark, .6f)), p - Offset(r * u * .35f, r * u * .42f), r * u * 1.5f), r * u, p) }; for (q in 0..2) drawCircle(l.petal[(q + i) % 3], u * .052f, c + Offset((scatter(i, q + 20) - .5f) * u * .6f, (scatter(i, q + 30) - .6f) * u * .5f)) }

// ==================== FRUIT ====================

/** Five kinds of fruit, [kind] 5 is the golden apple. */
internal fun DrawScope.drawSnakeFruit(kind: Int, c: Offset, u: Float, time: Float, path: Path) {
    val s = u * (1f + .05f * sin(time * 3.4f)); drawOval(Color.Black, c + Offset(-u * .30f, u * .24f), Size(u * .64f, u * .20f), alpha = .20f); val lift = u * (.04f + .035f * sin(time * 3.4f)); val o = c - Offset(0f, lift); val r = s * .37f
    fun stalk(x: Float = 0f) = drawLine(Color(0xFF6B4226), o + Offset(x, -r * .62f), o + Offset(x + r * .16f, -r * 1.28f), r * .17f, StrokeCap.Round)
    fun leaf(x: Float = .1f, y: Float = -.95f) { path.rewind(); val a = o + Offset(r * x, r * y); path.moveTo(a.x, a.y); path.quadraticTo(a.x + r * .35f, a.y - r * .55f, a.x + r * .95f, a.y - r * .28f); path.quadraticTo(a.x + r * .6f, a.y + r * .22f, a.x, a.y); drawPath(path, Brush.linearGradient(listOf(Color(0xFF8FDC62), Color(0xFF3C9A48)), a - Offset(0f, r * .5f), a + Offset(r, r * .2f))) }
    fun shine(x: Float = -.42f, y: Float = -.40f) { rotate(-30f, o + Offset(r * x, r * y)) { drawOval(Color.White, o + Offset(r * x - r * .22f, r * y - r * .13f), Size(r * .44f, r * .28f), alpha = .85f) } }
    when (kind) {
        0, 5 -> { val a = if (kind == 0) listOf(Color(0xFFFF8A7A), Color(0xFFEF3B45), Color(0xFFA81632)) else listOf(Color(0xFFFFF6BE), Color(0xFFFFC62E), Color(0xFFD07F0E)); if (kind == 5) { glow(o, r * 2.3f, Color(0xFFFFE27A), .55f) }; stalk(); path.rewind(); path.moveTo(o.x, o.y - r * .66f); path.cubicTo(o.x + r * .55f, o.y - r * 1.12f, o.x + r * 1.22f, o.y - r * .62f, o.x + r * 1.04f, o.y + r * .16f); path.cubicTo(o.x + r * .90f, o.y + r * .86f, o.x + r * .42f, o.y + r * 1.12f, o.x, o.y + r * .88f); path.cubicTo(o.x - r * .42f, o.y + r * 1.12f, o.x - r * .90f, o.y + r * .86f, o.x - r * 1.04f, o.y + r * .16f); path.cubicTo(o.x - r * 1.22f, o.y - r * .62f, o.x - r * .55f, o.y - r * 1.12f, o.x, o.y - r * .66f); path.close(); drawPath(path, com.topgames.ui.SafeBrush.radialGradient(a, o - Offset(r * .36f, r * .36f), r * 1.75f)); drawOval(a[2], o + Offset(-r * .28f, -r * .74f), Size(r * .56f, r * .20f), alpha = .55f); leaf(); shine(); if (kind == 5) for (i in 0..2) { val t = (time * .8f + i * .33f) % 1f; val q = o + Offset(cos(i * 2.4f + 1f), sin(i * 2.4f + 1f)) * (r * 1.35f); drawFortShard(9, q, r * .34f * sin(t * PI.toFloat()), time * 40f, sin(t * PI.toFloat()), path) } }
        1 -> { stalk(); path.rewind(); path.moveTo(o.x, o.y - r * .98f); path.cubicTo(o.x + r * .56f, o.y - r * .98f, o.x + r * .42f, o.y - r * .28f, o.x + r * .78f, o.y + r * .12f); path.cubicTo(o.x + r * 1.22f, o.y + r * .70f, o.x + r * .6f, o.y + r * 1.10f, o.x, o.y + r * 1.06f); path.cubicTo(o.x - r * .6f, o.y + r * 1.10f, o.x - r * 1.22f, o.y + r * .70f, o.x - r * .78f, o.y + r * .12f); path.cubicTo(o.x - r * .42f, o.y - r * .28f, o.x - r * .56f, o.y - r * .98f, o.x, o.y - r * .98f); path.close(); drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF3FF9E), Color(0xFFB9DB3E), Color(0xFF6F9A1E)), o - Offset(r * .3f, r * .1f), r * 1.7f)); leaf(.05f, -1.1f); shine(-.40f, .12f) }
        2 -> { path.rewind(); path.moveTo(o.x - r * .02f, o.y + r * 1.12f); path.cubicTo(o.x + r * .75f, o.y + r * .66f, o.x + r * 1.28f, o.y - r * .42f, o.x + r * .72f, o.y - r * .68f); path.cubicTo(o.x + r * .3f, o.y - r * .84f, o.x - r * .3f, o.y - r * .84f, o.x - r * .72f, o.y - r * .68f); path.cubicTo(o.x - r * 1.28f, o.y - r * .42f, o.x - r * .75f, o.y + r * .66f, o.x - r * .02f, o.y + r * 1.12f); path.close(); drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF97A0), Color(0xFFF2405A), Color(0xFFB0143C)), o - Offset(r * .3f, r * .3f), r * 1.7f)); for ((x, y) in listOf(-.5f to -.25f, 0f to -.32f, .5f to -.25f, -.26f to .12f, .28f to .12f, 0f to .52f)) drawOval(Color(0xFFFFE9A0), o + Offset(r * x - r * .06f, r * y - r * .09f), Size(r * .12f, r * .19f)); for (i in -2..2) { val a = i * .55f; val p = o + Offset(0f, -r * .72f); drawOval(Color(0xFF4FB04E), p + Offset(sin(a) * r * .46f - r * .20f, -cos(a) * r * .16f - r * .10f), Size(r * .42f, r * .28f)) }; drawLine(Color(0xFF3C8E40), o + Offset(0f, -r * .78f), o + Offset(r * .1f, -r * 1.22f), r * .15f, StrokeCap.Round) }
        3 -> { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFDD8E), Color(0xFFFF9C2E), Color(0xFFD9650F)), o - Offset(r * .3f, r * .35f), r * 1.6f), r, o); for (i in 0..8) drawCircle(Color(0xFFD9650F), r * .04f, o + Offset(cos(i * 2.4f), sin(i * 2.4f)) * (r * (.25f + .07f * i)), alpha = .5f); drawCircle(Color(0xFF5F8E32), r * .12f, o - Offset(0f, r * .86f)); leaf(); shine() }
        else -> { stalk(); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD7A6FF), Color(0xFF8A4BD6), Color(0xFF4B1F92)), o - Offset(r * .3f, r * .35f), r * 1.7f), o - Offset(r * .86f, r * .92f), Size(r * 1.72f, r * 1.96f)); drawArc(Color(0xFF4B1F92), -80f, 150f, false, o - Offset(r * .25f, r * .8f), Size(r * .55f, r * 1.6f), style = Stroke(r * .08f, cap = StrokeCap.Round), alpha = .5f); leaf(); shine() }
    }
}
internal val SnakeJuice = listOf(Color(0xFFFF5A5A), Color(0xFFC8E650), Color(0xFFFF5673), Color(0xFFFFA63C), Color(0xFFA866F2), Color(0xFFFFD45E))

// ==================== THE SNAKE ====================

internal class SnakeSkin(val name: String, val light: Color, val base: Color, val deep: Color, val mark: Color, val kind: Int, val openAt: Int)
internal val SnakeSkins = listOf(
    SnakeSkin("Meadow", Color(0xFF9DF0A0), Color(0xFF37B85F), Color(0xFF16703F), Color(0xFFFFE56B), 0, 1),
    SnakeSkin("Coral", Color(0xFFFFC0A8), Color(0xFFF2694E), Color(0xFFA62E2E), Color(0xFFFFF3DC), 1, 3),
    SnakeSkin("Ocean", Color(0xFFA9E6FF), Color(0xFF2F8FE6), Color(0xFF17499C), Color(0xFFBDF8FF), 2, 6),
    SnakeSkin("Bumblebee", Color(0xFFFFF0A6), Color(0xFFFFC22E), Color(0xFFB87408), Color(0xFF3A2A3E), 1, 10),
    SnakeSkin("Violet", Color(0xFFE3C4FF), Color(0xFF9A5BE8), Color(0xFF552599), Color(0xFFFFB3E0), 0, 15),
    SnakeSkin("Candy", Color(0xFFFFFFFF), Color(0xFFFF8DBB), Color(0xFFC03C79), Color(0xFFFFFFFF), 1, 21),
    SnakeSkin("Night", Color(0xFF9FA4E8), Color(0xFF434A9E), Color(0xFF1E2158), Color(0xFFFFE27A), 2, 28))

/** The middle line of a body, sampled evenly: x, y and the way it points, from the head to the end of the tail. */
internal class SnakeLine { var n = 0; val x = FloatArray(MOST); val y = FloatArray(MOST); internal val at = FloatArray(MOST); internal val wide = FloatArray(MOST); internal val nx = FloatArray(MOST); internal val ny = FloatArray(MOST)
    fun clear() { n = 0 }
    fun add(px: Float, py: Float) { if (n > 0 && hypot(px - x[n - 1], py - y[n - 1]) < .045f) return; if (n < MOST) { x[n] = px; y[n] = py; n++ } }
    fun angle(i: Int): Float { val a = max(0, i - 1); val b = min(n - 1, i + 1); return atan2(y[a] - y[b], x[a] - x[b]) }
    private companion object { const val MOST = 1600 } }
internal class SnakeLook(val mood: Int = 0, val mouth: Float = 0f, val tongue: Float = 0f, val blink: Boolean = false, val eye: Offset = Offset.Zero, val time: Float = 0f)

/** Draws the whole snake along [s]. Units of the line are squares of size [u] from [o]. [lumps] are swallowed fruits, as a distance from the head. */
internal fun DrawScope.drawSnake(s: SnakeLine, skin: SnakeSkin, u: Float, o: Offset, look: SnakeLook, lumps: List<Float>, path: Path, scales: Path, shadow: Boolean = true) {
    if (s.n < 2) return; val w = .37f
    s.at[0] = 0f; for (i in 1 until s.n) s.at[i] = s.at[i - 1] + hypot(s.x[i] - s.x[i - 1], s.y[i] - s.y[i - 1]); val all = s.at[s.n - 1]; val thin = min(2.6f, all * .5f)
    for (i in 0 until s.n) { val d = s.at[i]; val left = all - d; var q = w; if (left < thin) q *= .16f + .84f * sin(left / thin * PI.toFloat() / 2); if (d < .7f) q *= .80f + .20f * (d / .7f); for (l in lumps) { val e = abs(d - l); if (e < .75f) q += .13f * (.5f + .5f * cos(e / .75f * PI.toFloat())) }; s.wide[i] = q; val a = s.angle(i); s.nx[i] = -sin(a); s.ny[i] = cos(a) }
    fun p(i: Int) = Offset(o.x + s.x[i] * u, o.y + s.y[i] * u)
    // Both sides of the body as one outline, so the paint has no seams.
    fun outline(extra: Float, dx: Float, dy: Float, part: Float) { path.rewind()
        for (i in 0 until s.n) { val q = (s.wide[i] * part + extra) * u; val x = o.x + s.x[i] * u - s.nx[i] * q + dx; val y = o.y + s.y[i] * u - s.ny[i] * q + dy; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        for (i in s.n - 1 downTo 0) { val q = (s.wide[i] * part + extra) * u; path.lineTo(o.x + s.x[i] * u + s.nx[i] * q + dx, o.y + s.y[i] * u + s.ny[i] * q + dy) }; path.close() }
    if (shadow) { outline(0f, u * .05f, u * .13f, 1f); drawPath(path, Color.Black, alpha = .20f) }
    outline(.035f, 0f, 0f, 1f); drawPath(path, skin.deep); outline(0f, 0f, 0f, 1f); drawPath(path, skin.base)
    outline(0f, u * .05f, u * .07f, .74f); drawPath(path, lerp(skin.base, skin.deep, .38f)); outline(0f, -u * .02f, -u * .03f, .78f); drawPath(path, skin.base); outline(0f, -u * .045f, -u * .07f, .42f); drawPath(path, skin.light, alpha = .50f)
    // Scales: a fine net, and a pattern along the back.
    scales.rewind(); path.rewind(); var next = .55f; var k = 0
    for (i in 1 until s.n) { val d = s.at[i]; if (d < next || all - d < .25f) continue; next += .19f; k++; val c = p(i); val q = s.wide[i] * u; val nx = s.nx[i]; val ny = s.ny[i]; val fx = ny; val fy = -nx
        for (j in if (k % 2 == 0) SnakeRowA else SnakeRowB) { val x = c.x + nx * q * j; val y = c.y + ny * q * j; val g = q * .24f; scales.moveTo(x + nx * g + fx * g * .5f, y + ny * g + fy * g * .5f); scales.quadraticTo(x - fx * g * 1.25f, y - fy * g * 1.25f, x - nx * g + fx * g * .5f, y - ny * g + fy * g * .5f) }
        when (skin.kind) { 0 -> if (k % 4 == 0) { val g = q * .50f; path.moveTo(c.x + fx * g * 1.25f, c.y + fy * g * 1.25f); path.lineTo(c.x + nx * g, c.y + ny * g); path.lineTo(c.x - fx * g * 1.25f, c.y - fy * g * 1.25f); path.lineTo(c.x - nx * g, c.y - ny * g); path.close() }
            1 -> if (k % 5 < 2) { val g = q * .93f; val b = .12f * u; path.moveTo(c.x + nx * g + fx * b, c.y + ny * g + fy * b); path.lineTo(c.x - nx * g + fx * b, c.y - ny * g + fy * b); path.lineTo(c.x - nx * g - fx * b, c.y - ny * g - fy * b); path.lineTo(c.x + nx * g - fx * b, c.y + ny * g - fy * b); path.close() }
            else -> if (k % 3 == 0) { val m = if (k % 6 == 0) .34f else -.34f; path.addOval(Rect(Offset(c.x + nx * q * m, c.y + ny * q * m), q * .23f)) } } }
    drawPath(path, skin.mark, alpha = if (skin.kind == 1) .80f else .88f); drawPath(scales, skin.deep, style = Stroke(u * .022f, cap = StrokeCap.Round), alpha = .42f)
    drawSnakeHead(p(0), u, s.angle(min(2, s.n - 1)) * 180f / PI.toFloat(), skin, look, path)
}
private val SnakeRowA = floatArrayOf(-.62f, 0f, .62f); private val SnakeRowB = floatArrayOf(-.82f, -.31f, .31f, .82f)

/** mood: 0 calm, 1 happy, 2 dizzy. The head looks to the right before turning by [degrees]. */
internal fun DrawScope.drawSnakeHead(c: Offset, u: Float, degrees: Float, skin: SnakeSkin, look: SnakeLook, path: Path) = rotate(degrees, c) {
    val r = u * .47f; val open = look.mouth
    if (look.tongue > 0f && open < .3f) { val l = r * (1.0f + .95f * look.tongue); val wag = r * .12f * sin(look.time * 26f); val a = c + Offset(r * .8f, 0f); val b = c + Offset(l, wag); drawLine(Color(0xFFE23B5A), a, b, r * .13f, StrokeCap.Round); for (s in listOf(-1f, 1f)) drawLine(Color(0xFFE23B5A), b, b + Offset(r * .24f, s * r * .18f + wag * .4f), r * .09f, StrokeCap.Round) }
    fun shape(g: Float, dx: Float = 0f, dy: Float = 0f) { val a = r * g; val x = c.x + dx; val y = c.y + dy; path.rewind(); path.moveTo(x - a * .95f, y); path.cubicTo(x - a * .95f, y - a * .86f, x - a * .20f, y - a * 1.10f, x + a * .30f, y - a * .86f); path.cubicTo(x + a * .80f, y - a * .70f, x + a * 1.16f, y - a * .46f, x + a * 1.16f, y); path.cubicTo(x + a * 1.16f, y + a * .46f, x + a * .80f, y + a * .70f, x + a * .30f, y + a * .86f); path.cubicTo(x - a * .20f, y + a * 1.10f, x - a * .95f, y + a * .86f, x - a * .95f, y); path.close() }
    val t = -degrees * PI.toFloat() / 180f; val light = Offset(-.34f, -.42f).let { Offset(it.x * cos(t) - it.y * sin(t), it.x * sin(t) + it.y * cos(t)) } * r
    shape(1.08f); drawPath(path, skin.deep); shape(1f); drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(skin.light, skin.base, lerp(skin.base, skin.deep, .45f)), c + light, r * 1.9f))
    if (open > .05f) { val m = c + Offset(r * .86f, 0f); drawOval(Color(0xFF5E1426), m - Offset(r * .34f, r * .52f * open), Size(r * .68f, r * 1.04f * open)); drawOval(Color(0xFFFF7B92), m - Offset(r * .20f, r * .26f * open), Size(r * .36f, r * .52f * open)) } else { for (s in listOf(-1f, 1f)) drawCircle(skin.deep, r * .065f, c + Offset(r * .98f, s * r * .17f)); drawArc(skin.deep, if (look.mood == 2) 120f else -62f, if (look.mood == 2) 120f else 124f, false, c + Offset(r * (if (look.mood == 2) .78f else .30f), -r * .46f), Size(r * .62f, r * .92f), style = Stroke(r * .075f, cap = StrokeCap.Round), alpha = .7f) }
    if (skin.kind == 0) { path.rewind(); path.moveTo(c.x - r * .10f, c.y); path.lineTo(c.x - r * .42f, c.y - r * .22f); path.lineTo(c.x - r * .76f, c.y); path.lineTo(c.x - r * .42f, c.y + r * .22f); path.close(); drawPath(path, skin.mark, alpha = .88f) }
    for (s in listOf(-1f, 1f)) { drawOval(Color(0xFFFF6B7A), c + Offset(r * .42f, s * r * .66f - r * .11f), Size(r * .30f, r * .22f), alpha = .45f); val e = c + Offset(r * .16f, s * r * .52f); val q = r * .36f
        if (look.mood == 2) { drawCircle(skin.deep, q * 1.12f, e); drawCircle(Color.White, q, e); path.rewind(); for (i in 0..22) { val a = i * .55f + look.time * 5f * s; val z = q * .78f * i / 22f; val v = e + Offset(cos(a), sin(a)) * z; if (i == 0) path.moveTo(v.x, v.y) else path.lineTo(v.x, v.y) }; drawPath(path, Color(0xFF3B2550), style = Stroke(q * .17f, cap = StrokeCap.Round)) }
        else if (look.blink) drawArc(Color(0xFF2B1A3A), 90f, 180f, false, e - Offset(q * .3f, q * .7f), Size(q * .9f, q * 1.4f), style = Stroke(q * .28f, cap = StrokeCap.Round))
        else { drawCircle(skin.deep, q * 1.14f, e); drawCircle(Color.White, q, e); val d = Offset(look.eye.x * cos(t) - look.eye.y * sin(t), look.eye.x * sin(t) + look.eye.y * cos(t)) * (q * .36f); drawCircle(Color(0xFF2B1A3A), q * (if (look.mood == 1) .68f else .58f), e + d); drawCircle(Color.White, q * .21f, e + d + light / r * (q * .42f)) } }
}
