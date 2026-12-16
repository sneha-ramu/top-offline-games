package com.topgames.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.topgames.core.SugarPopEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Light / body / deep tone per sweet. Every sweet also has its own outline, so colour is never the only clue. */
internal class SweetTone(val light: Color, val body: Color, val deep: Color)

internal val SweetTones = listOf(
    SweetTone(Color(0xFFFF9DB0), Color(0xFFF2385F), Color(0xFF9E0F38)), // berry heart
    SweetTone(Color(0xFFFFD08A), Color(0xFFFF8A1F), Color(0xFFB84A00)), // orange slice
    SweetTone(Color(0xFFFFF3A6), Color(0xFFFFC91F), Color(0xFFB87A00)), // honey star
    SweetTone(Color(0xFFA9F5BE), Color(0xFF23BF6A), Color(0xFF0A6B3C)), // mint square
    SweetTone(Color(0xFFA8DDFF), Color(0xFF2C8CF4), Color(0xFF0F459E)), // blueberry drop
    SweetTone(Color(0xFFE3BCFF), Color(0xFF9A4DEB), Color(0xFF531B96))  // grape gem
)

private fun sweetPath(type: Int, c: Offset, r: Float): Path = Path().apply {
    when (type) {
        0 -> {
            moveTo(c.x, c.y + r * .94f)
            cubicTo(c.x - r * .62f, c.y + r * .52f, c.x - r * 1.12f, c.y + r * .10f, c.x - r * 1.02f, c.y - r * .38f)
            cubicTo(c.x - r * .92f, c.y - r * .98f, c.x - r * .22f, c.y - r * 1.02f, c.x, c.y - r * .48f)
            cubicTo(c.x + r * .22f, c.y - r * 1.02f, c.x + r * .92f, c.y - r * .98f, c.x + r * 1.02f, c.y - r * .38f)
            cubicTo(c.x + r * 1.12f, c.y + r * .10f, c.x + r * .62f, c.y + r * .52f, c.x, c.y + r * .94f)
            close()
        }
        1 -> addOval(Rect(c, r * .97f))
        2 -> {
            // Plump star: straight edges are replaced by curves through each tip.
            val pts = List(10) { i ->
                val a = (-90.0 + i * 36.0) * PI / 180.0
                val rad = if (i % 2 == 0) r * 1.16f else r * .66f
                Offset(c.x + (rad * cos(a)).toFloat(), c.y + r * .05f + (rad * sin(a)).toFloat())
            }
            fun mid(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            val start = mid(pts[9], pts[0], .62f)
            moveTo(start.x, start.y)
            for (i in 0 until 10) {
                val into = mid(pts[(i + 9) % 10], pts[i], .62f)
                val out = mid(pts[i], pts[(i + 1) % 10], .38f)
                lineTo(into.x, into.y)
                quadraticTo(pts[i].x, pts[i].y, out.x, out.y)
            }
            close()
        }
        3 -> addRoundRect(RoundRect(Rect(c, r * .90f), CornerRadius(r * .36f)))
        4 -> {
            moveTo(c.x, c.y - r * 1.06f)
            cubicTo(c.x + r * .34f, c.y - r * .56f, c.x + r * .94f, c.y - r * .18f, c.x + r * .88f, c.y + r * .34f)
            cubicTo(c.x + r * .80f, c.y + r * 1.16f, c.x - r * .80f, c.y + r * 1.16f, c.x - r * .88f, c.y + r * .34f)
            cubicTo(c.x - r * .94f, c.y - r * .18f, c.x - r * .34f, c.y - r * .56f, c.x, c.y - r * 1.06f)
            close()
        }
        else -> {
            val w = r * .98f
            moveTo(c.x - w * .56f, c.y - r * .82f); lineTo(c.x + w * .56f, c.y - r * .82f)
            lineTo(c.x + w, c.y - r * .22f); lineTo(c.x, c.y + r * .98f); lineTo(c.x - w, c.y - r * .22f)
            close()
        }
    }
}

/** One glazed sweet, [size] px square. Drawn once into a bitmap, then reused every frame. */
internal fun DrawScope.drawSweet(type: Int, special: Int, center: Offset, size: Float) {
    val r = size * .395f
    if (special == SugarPopEngine.RAINBOW) return drawRainbowBall(center, r)
    val tone = SweetTones[type.coerceIn(0, 5)]

    if (special == SugarPopEngine.BOMB) {
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = .95f), tone.light.copy(alpha = .55f), Color.Transparent), center, r * 1.28f),
            r * 1.28f, center
        )
        for (k in 0 until 8) {
            val a = k * PI / 4 + PI / 8
            val tip = Offset(center.x + (cos(a) * r * 1.2f).toFloat(), center.y + (sin(a) * r * 1.2f).toFloat())
            drawCircle(Color.White, r * .10f, tip)
        }
    }
    val rr = if (special == SugarPopEngine.BOMB) r * .86f else r
    val body = sweetPath(type, center, rr)

    drawOval(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = .42f), Color.Transparent), Offset(center.x, center.y + rr * .92f), rr * 1.05f),
        Offset(center.x - rr, center.y + rr * .50f), Size(rr * 2f, rr * .80f)
    )
    // Thick lower edge gives the sweet real height.
    drawPath(sweetPath(type, Offset(center.x, center.y + rr * .10f), rr), tone.deep)
    drawPath(body, Brush.verticalGradient(listOf(tone.light, tone.body, tone.body, tone.deep), center.y - rr * 1.15f, center.y + rr * 1.35f))

    clipPath(body) {
        when (type) {
            1 -> {
                drawCircle(Color(0xFFFFF1D6), rr * .80f, center)
                for (k in 0 until 8) {
                    val a0 = k * PI / 4 + .10; val a1 = (k + 1) * PI / 4 - .10
                    val seg = Path().apply {
                        val inner = rr * .12f; val outer = rr * .72f; val m = (a0 + a1) / 2
                        moveTo(center.x + (cos(m) * inner).toFloat(), center.y + (sin(m) * inner).toFloat())
                        lineTo(center.x + (cos(a0) * outer).toFloat(), center.y + (sin(a0) * outer).toFloat())
                        quadraticTo(
                            center.x + (cos(m) * outer * 1.08f).toFloat(), center.y + (sin(m) * outer * 1.08f).toFloat(),
                            center.x + (cos(a1) * outer).toFloat(), center.y + (sin(a1) * outer).toFloat()
                        )
                        close()
                    }
                    drawPath(seg, Brush.radialGradient(listOf(tone.light, tone.body), center, rr * .8f))
                }
            }
            3 -> {
                drawRoundRect(
                    Brush.verticalGradient(listOf(tone.body, tone.light), center.y - rr * .55f, center.y + rr * .55f),
                    Offset(center.x - rr * .55f, center.y - rr * .55f), Size(rr * 1.1f, rr * 1.1f), CornerRadius(rr * .24f)
                )
            }
            5 -> {
                val top = center.y - rr * .22f
                val w = rr * .98f
                drawPath(Path().apply { moveTo(center.x - w, top); lineTo(center.x - w * .34f, top); lineTo(center.x, center.y + rr * .98f); close() }, tone.deep.copy(alpha = .34f))
                drawPath(Path().apply { moveTo(center.x - w * .34f, top); lineTo(center.x + w * .34f, top); lineTo(center.x, center.y + rr * .98f); close() }, Color.White.copy(alpha = .20f))
                drawPath(Path().apply { moveTo(center.x - w * .34f, top); lineTo(center.x, center.y - rr * .82f); lineTo(center.x + w * .34f, top); close() }, Color.White.copy(alpha = .34f))
                drawLine(Color.White.copy(alpha = .45f), Offset(center.x - w, top), Offset(center.x + w, top), rr * .05f)
            }
        }
        // Light bouncing back up from below, then the glossy glaze on top.
        drawOval(
            Brush.radialGradient(listOf(tone.light.copy(alpha = .75f), Color.Transparent), Offset(center.x, center.y + rr * .86f), rr * .80f),
            Offset(center.x - rr * .8f, center.y + rr * .25f), Size(rr * 1.6f, rr * 1.0f)
        )
        drawOval(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = .80f), Color.White.copy(alpha = .05f)), center.y - rr * .92f, center.y - rr * .02f),
            Offset(center.x - rr * .70f, center.y - rr * .90f), Size(rr * 1.40f, rr * .78f)
        )
        if (special == SugarPopEngine.ROW || special == SugarPopEngine.COL) {
            for (k in -1..1) {
                val o = k * rr * .56f; val w = rr * .24f
                if (special == SugarPopEngine.ROW) {
                    drawRect(Color.White.copy(alpha = .94f), Offset(center.x - rr * 1.2f, center.y + o - w / 2), Size(rr * 2.4f, w))
                } else {
                    drawRect(Color.White.copy(alpha = .94f), Offset(center.x + o - w / 2, center.y - rr * 1.2f), Size(w, rr * 2.4f))
                }
            }
        }
    }
    drawPath(body, tone.deep.copy(alpha = .70f), style = Stroke(rr * .055f, join = StrokeJoin.Round))
    drawCircle(Color.White.copy(alpha = .95f), rr * .085f, Offset(center.x - rr * .42f, center.y - rr * .52f))

    // Little arrowheads say which way a rocket will fire.
    if (special == SugarPopEngine.ROW || special == SugarPopEngine.COL) {
        for (s in intArrayOf(-1, 1)) {
            val horizontal = special == SugarPopEngine.ROW
            val tip = if (horizontal) Offset(center.x + s * r * 1.20f, center.y) else Offset(center.x, center.y + s * r * 1.20f)
            val back = r * .24f; val half = r * .24f
            val arrow = Path().apply {
                moveTo(tip.x, tip.y)
                if (horizontal) { lineTo(tip.x - s * back, tip.y - half); lineTo(tip.x - s * back, tip.y + half) }
                else { lineTo(tip.x - half, tip.y - s * back); lineTo(tip.x + half, tip.y - s * back) }
                close()
            }
            drawPath(arrow, tone.deep, style = Stroke(r * .14f, join = StrokeJoin.Round))
            drawPath(arrow, Color.White)
        }
    }
}

private fun DrawScope.drawRainbowBall(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .75f), Color.Transparent), c, r * 1.28f), r * 1.28f, c)
    drawCircle(Color.Black.copy(alpha = .32f), r * .96f, Offset(c.x, c.y + r * .14f))
    drawCircle(Brush.sweepGradient(SweetTones.map { it.body } + SweetTones[0].body, c), r, c)
    for (k in 0 until 6) {
        val a = k * PI / 3
        drawLine(
            Color.White.copy(alpha = .55f),
            Offset(c.x + (cos(a) * r * .34f).toFloat(), c.y + (sin(a) * r * .34f).toFloat()),
            Offset(c.x + (cos(a) * r * .93f).toFloat(), c.y + (sin(a) * r * .93f).toFloat()),
            r * .06f, StrokeCap.Round
        )
    }
    drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .38f)), Offset(c.x - r * .2f, c.y - r * .25f), r * 1.35f), r, c)
    drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFE9F3)), c, r * .34f), r * .32f, c)
    drawOval(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .04f)), c.y - r * .92f, c.y - r * .05f),
        Offset(c.x - r * .62f, c.y - r * .90f), Size(r * 1.24f, r * .74f)
    )
    drawCircle(Color.White.copy(alpha = .9f), r, c, style = Stroke(r * .06f))
}

/** Pre-drawn sweets for one cell size, so a full board costs 56 bitmap copies a frame instead of ~600 paths. */
internal class SweetSprites(private val px: Int) {
    private val cache = HashMap<Int, ImageBitmap>()

    private fun sprite(type: Int, special: Int): ImageBitmap {
        val key = if (special == SugarPopEngine.RAINBOW) -1 else type * 10 + special
        return cache.getOrPut(key) {
            ImageBitmap(px, px).also { bmp ->
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(px.toFloat(), px.toFloat())) {
                    drawSweet(type, special, Offset(px / 2f, px / 2f), px.toFloat())
                }
            }
        }
    }

    fun DrawScope.draw(type: Int, special: Int, center: Offset, cell: Float, sx: Float = 1f, sy: Float = sx, alpha: Float = 1f) {
        val w = (cell * sx).roundToInt(); val h = (cell * sy).roundToInt()
        if (w < 2 || h < 2 || alpha <= .01f) return
        drawImage(
            sprite(type, special),
            dstOffset = IntOffset((center.x - w / 2f).roundToInt(), (center.y - h / 2f).roundToInt()),
            dstSize = IntSize(w, h), alpha = alpha.coerceIn(0f, 1f)
        )
    }
}

/** Frosted sugar covering a cell. Its rim stays visible around the sweet that sits on it. */
internal fun DrawScope.drawFrost(topLeft: Offset, cell: Float, alpha: Float = 1f) {
    val inset = cell * .03f
    val at = Offset(topLeft.x + inset, topLeft.y + inset); val s = cell - inset * 2
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFC9F3FF), Color(0xFF3FB4F0), Color(0xFF9BE4FF)), at, Offset(at.x + s, at.y + s)), at, Size(s, s), CornerRadius(cell * .20f), alpha = alpha * .74f)
    drawRoundRect(Color.White, at, Size(s, s), CornerRadius(cell * .20f), alpha = alpha * .95f, style = Stroke(cell * .045f))
    for ((fx, fy) in listOf(.14f to .14f, .86f to .14f, .14f to .86f, .86f to .86f)) {
        val p = Offset(topLeft.x + cell * fx, topLeft.y + cell * fy); val q = cell * .075f
        for (k in 0 until 3) {
            val a = k * PI / 3
            val d = Offset((cos(a) * q).toFloat(), (sin(a) * q).toFloat())
            drawLine(Color.White.copy(alpha = alpha), p - d, p + d, cell * .022f, StrokeCap.Round)
        }
    }
}

/** Dusk over sugar hills: the calm backdrop behind the board. */
internal fun DrawScope.drawSugarHills() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3A2A63), Color(0xFF7D4A86), Color(0xFFD9798C), Color(0xFFF7B489))))
    for ((x, y, s) in listOf(Triple(.12f, .07f, .5f), Triple(.82f, .05f, .7f), Triple(.55f, .12f, .4f), Triple(.30f, .16f, .6f), Triple(.93f, .19f, .5f), Triple(.06f, .24f, .6f))) {
        drawCircle(Color.White.copy(alpha = .60f), minOf(w, h) * .0026f * (1 + s), Offset(w * x, h * y))
    }
    fun hill(top: Float, dip: Float, a: Color, b: Color) {
        val p = Path().apply {
            moveTo(0f, h * top)
            cubicTo(w * .28f, h * (top - dip), w * .42f, h * (top + dip * .7f), w * .62f, h * (top - dip * .1f))
            cubicTo(w * .78f, h * (top - dip * .8f), w * .92f, h * (top - dip * .2f), w, h * (top + dip * .25f))
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(p, Brush.verticalGradient(listOf(a, b), h * (top - dip), h))
    }
    hill(.80f, .07f, Color(0xFFE58CA4), Color(0xFFB05A8A))
    hill(.89f, .05f, Color(0xFFB7659A), Color(0xFF6C3A7C))
}
