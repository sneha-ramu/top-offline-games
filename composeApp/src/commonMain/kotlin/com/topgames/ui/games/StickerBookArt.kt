package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.topgames.core.games.StickerBook
import com.topgames.ui.SafeBrush
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// The stickers and the six pages of the sticker book, all drawn in code.

private val SbInk = Color(0xFF2A1830)
private fun DrawScope.sbFace(c: Offset, r: Float, smile: Boolean = true) {
    drawCircle(SbInk, r * .12f, c + Offset(-r * .32f, -r * .1f)); drawCircle(SbInk, r * .12f, c + Offset(r * .32f, -r * .1f))
    drawCircle(Color.White, r * .045f, c + Offset(-r * .35f, -r * .14f)); drawCircle(Color.White, r * .045f, c + Offset(r * .29f, -r * .14f))
    if (smile) drawArc(SbInk, 20f, 140f, false, c + Offset(-r * .22f, -r * .05f), Size(r * .44f, r * .34f), style = Stroke(r * .07f, cap = StrokeCap.Round))
    drawCircle(Color(0xFFFF8FB0).copy(alpha = .55f), r * .1f, c + Offset(-r * .55f, r * .12f)); drawCircle(Color(0xFFFF8FB0).copy(alpha = .55f), r * .1f, c + Offset(r * .55f, r * .12f))
}
private fun DrawScope.sbBall(c: Offset, r: Float, col: Color) = drawCircle(SafeBrush.radialGradient(listOf(lerp(col, Color.White, .4f), col, lerp(col, Color.Black, .15f)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)

/** One sticker's picture, fitting a circle of radius [r] around [c]. Animals come from the toddler kit. */
internal fun DrawScope.drawSbArt(kind: Int, c: Offset, r: Float) {
    if (kind < StickerBook.ANIMALS) { drawTotAnimal(kind, c + Offset(0f, r * .04f), r * 2f, 0); return }
    when (kind - StickerBook.ANIMALS) {
        0 -> { drawRoundRect(Color(0xFF8A5A3A), Offset(c.x - r * .14f, c.y), Size(r * .28f, r * .95f), CornerRadius(r * .06f))
            for ((dx, dy, rr) in listOf(Triple(-.4f, -.2f, .45f), Triple(.4f, -.2f, .45f), Triple(0f, -.55f, .5f), Triple(0f, -.05f, .45f))) sbBall(c + Offset(dx * r, dy * r), rr * r, Color(0xFF4FAE4A))
            for (k in 0 until 4) drawCircle(Color(0xFFE8434F), r * .08f, c + Offset((k - 1.5f) * r * .3f, -r * (.2f + .25f * (k % 2)))) }
        1 -> { drawLine(Color(0xFF3F8A4A), c, c + Offset(0f, r), r * .1f); drawOval(Color(0xFF4FAE4A), Offset(c.x, c.y + r * .45f), Size(r * .4f, r * .2f))
            for (k in 0 until 6) { val a = k * PI.toFloat() / 3; sbBall(c + Offset(cos(a), sin(a)) * (r * .38f) - Offset(0f, r * .2f), r * .28f, Color(0xFFFF6FB0)) }
            sbBall(c - Offset(0f, r * .2f), r * .24f, Color(0xFFFFC93C)) }
        2 -> { for (k in 0 until 12) { val a = k * PI.toFloat() / 6; drawLine(Color(0xFFFFB13B), c + Offset(cos(a), sin(a)) * (r * .6f), c + Offset(cos(a), sin(a)) * (r * .95f), r * .12f, StrokeCap.Round) }
            sbBall(c, r * .58f, Color(0xFFFFD02E)); sbFace(c, r * .58f) }
        3 -> { for ((dx, dy, rr) in listOf(Triple(-.45f, .1f, .38f), Triple(.45f, .1f, .38f), Triple(0f, -.15f, .5f), Triple(0f, .2f, .4f))) drawCircle(Color.White, rr * r, c + Offset(dx * r, dy * r))
            drawRect(Color(0xFFDDEBF8), Offset(c.x - r * .8f, c.y + r * .22f), Size(r * 1.6f, r * .2f)); sbFace(c + Offset(0f, r * .05f), r * .4f) }
        4 -> { val body = Path().apply { addOval(Rect(c.x - r * .7f, c.y - r * .45f, c.x + r * .45f, c.y + r * .45f)) }
            drawPath(Path().apply { moveTo(c.x + r * .35f, c.y); lineTo(c.x + r * .95f, c.y - r * .4f); lineTo(c.x + r * .95f, c.y + r * .4f); close() }, Color(0xFFFF8A3D))
            drawPath(body, Brush.verticalGradient(listOf(Color(0xFFFFB13B), Color(0xFFFF7A2A)), c.y - r * .45f, c.y + r * .45f))
            clipPath(body) { for (k in 0 until 3) drawRect(Color.White.copy(alpha = .8f), Offset(c.x - r * .3f + k * r * .3f, c.y - r), Size(r * .1f, r * 2)) }
            drawCircle(Color.White, r * .14f, c + Offset(-r * .42f, -r * .1f)); drawCircle(SbInk, r * .08f, c + Offset(-r * .44f, -r * .1f)) }
        5 -> { val hull = Path().apply { moveTo(c.x - r * .9f, c.y + r * .15f); lineTo(c.x + r * .9f, c.y + r * .15f); lineTo(c.x + r * .6f, c.y + r * .6f); lineTo(c.x - r * .6f, c.y + r * .6f); close() }
            drawPath(hull, Color(0xFFE8434F)); drawRect(Color.White, Offset(c.x - r * .75f, c.y + r * .25f), Size(r * 1.5f, r * .1f))
            drawLine(Color(0xFF8A5A3A), c + Offset(0f, r * .15f), c - Offset(0f, r * .9f), r * .07f)
            drawPath(Path().apply { moveTo(c.x + r * .05f, c.y - r * .85f); lineTo(c.x + r * .7f, c.y + r * .05f); lineTo(c.x + r * .05f, c.y + r * .05f); close() }, Color.White)
            drawPath(Path().apply { moveTo(c.x - r * .05f, c.y - r * .6f); lineTo(c.x - r * .5f, c.y + r * .05f); lineTo(c.x - r * .05f, c.y + r * .05f); close() }, Color(0xFFFFC93C)) }
        6 -> { val sh = Path().apply { moveTo(c.x, c.y + r * .7f); cubicTo(c.x - r * 1.1f, c.y + r * .2f, c.x - r * .8f, c.y - r * .8f, c.x, c.y - r * .7f); cubicTo(c.x + r * .8f, c.y - r * .8f, c.x + r * 1.1f, c.y + r * .2f, c.x, c.y + r * .7f); close() }
            drawPath(sh, Brush.verticalGradient(listOf(Color(0xFFFFD6E0), Color(0xFFFF9AB8)), c.y - r * .7f, c.y + r * .7f))
            for (k in -2..2) drawLine(Color(0xFFE86A90).copy(alpha = .6f), c + Offset(0f, r * .62f), c + Offset(k * r * .3f, -r * .55f), r * .05f) }
        7 -> { drawPath(dressStar(c, r * .95f), Color(0xFFFF8A3D)); for (k in 0 until 5) { val a = (k * 72f - 90f) * PI.toFloat() / 180f; drawCircle(Color(0xFFFFC07A), r * .07f, c + Offset(cos(a), sin(a)) * (r * .5f)) }; sbFace(c, r * .32f) }
        8 -> { for (k in 0 until 6) { val x = c.x - r * .6f + k * r * .24f; drawPath(Path().apply { moveTo(x - r * .08f, c.y); quadraticTo(x + (if (k % 2 == 0) -r * .2f else r * .2f), c.y + r * .6f, x + r * .05f, c.y + r * .85f); lineTo(x + r * .12f, c.y) }, Color(0xFFB98BFF), style = Stroke(r * .14f, cap = StrokeCap.Round)) }
            sbBall(c - Offset(0f, r * .25f), r * .6f, Color(0xFFB98BFF)); sbFace(c - Offset(0f, r * .22f), r * .5f) }
        9 -> { for (side in listOf(-1, 1)) { drawCircle(Color(0xFFE8434F), r * .22f, c + Offset(side * r * .72f, -r * .45f)); drawLine(Color(0xFFE8434F), c + Offset(side * r * .4f, 0f), c + Offset(side * r * .7f, -r * .3f), r * .1f)
                for (k in 0 until 3) drawLine(Color(0xFFC8303A), c + Offset(side * r * .4f, r * .1f * k), c + Offset(side * r * .85f, r * (.25f + .15f * k)), r * .07f, StrokeCap.Round) }
            drawOval(Color(0xFFE8434F), Offset(c.x - r * .55f, c.y - r * .3f), Size(r * 1.1f, r * .75f)); sbFace(c + Offset(0f, r * .02f), r * .38f) }
        10 -> { rotate(30f, c) {
            drawPath(Path().apply { moveTo(c.x - r * .3f, c.y + r * .5f); lineTo(c.x - r * .55f, c.y + r * .85f); lineTo(c.x - r * .25f, c.y + r * .75f); close() }, Color(0xFFE8434F)); drawPath(Path().apply { moveTo(c.x + r * .3f, c.y + r * .5f); lineTo(c.x + r * .55f, c.y + r * .85f); lineTo(c.x + r * .25f, c.y + r * .75f); close() }, Color(0xFFE8434F))
            drawPath(Path().apply { moveTo(c.x - r * .12f, c.y + r * .75f); quadraticTo(c.x, c.y + r * 1.1f, c.x + r * .12f, c.y + r * .75f); close() }, Color(0xFFFFB13B))
            drawPath(Path().apply { moveTo(c.x, c.y - r * .95f); cubicTo(c.x + r * .5f, c.y - r * .5f, c.x + r * .35f, c.y + r * .5f, c.x + r * .3f, c.y + r * .78f); lineTo(c.x - r * .3f, c.y + r * .78f); cubicTo(c.x - r * .35f, c.y + r * .5f, c.x - r * .5f, c.y - r * .5f, c.x, c.y - r * .95f); close() }, Brush.horizontalGradient(listOf(Color(0xFFDDE4EE), Color.White, Color(0xFFB8C2D0)), c.x - r * .4f, c.x + r * .4f))
            drawCircle(Color(0xFF3FA7E0), r * .17f, c - Offset(0f, r * .2f)); drawCircle(Color.White, r * .17f, c - Offset(0f, r * .2f), style = Stroke(r * .05f)) } }
        11 -> { sbBall(c, r * .58f, Color(0xFF9B6CF0)); drawOval(Color(0xFFFFC93C), Offset(c.x - r * .95f, c.y - r * .12f), Size(r * 1.9f, r * .28f), style = Stroke(r * .1f))
            clipPath(Path().apply { addRect(Rect(c.x - r, c.y - r, c.x + r, c.y)) }) { sbBall(c, r * .58f, Color(0xFF9B6CF0)) }; drawCircle(Color(0xFF7A4ACC), r * .1f, c + Offset(r * .2f, -r * .28f)) }
        12 -> { drawPath(dressStar(c, r * .95f), Color(0xFFFFD02E)); drawPath(dressStar(c, r * .95f), Color(0xFFE8A010), style = Stroke(r * .05f, join = StrokeJoin.Round)); sbFace(c + Offset(0f, r * .08f), r * .3f) }
        13 -> { val moon = Path().apply { addOval(Rect(c.x - r * .85f, c.y - r * .85f, c.x + r * .85f, c.y + r * .85f)) }; val bite = Path().apply { addOval(Rect(c.x - r * .15f, c.y - r * 1.05f, c.x + r * 1.25f, c.y + r * .55f)) }
            val crescent = Path().apply { op(moon, bite, PathOperation.Difference) }
            drawPath(crescent, Brush.horizontalGradient(listOf(Color(0xFFFFF2A8), Color(0xFFFFD84A)), c.x - r, c.x + r * .3f))
            drawCircle(SbInk, r * .08f, c + Offset(-r * .45f, -r * .05f)); drawArc(SbInk, 30f, 120f, false, c + Offset(-r * .62f, r * .05f), Size(r * .3f, r * .25f), style = Stroke(r * .06f, cap = StrokeCap.Round)) }
        14 -> { drawLine(Color(0xFF4CB04A), c + Offset(-r * .25f, -r * .4f), c + Offset(-r * .4f, -r * .85f), r * .07f); drawLine(Color(0xFF4CB04A), c + Offset(r * .25f, -r * .4f), c + Offset(r * .4f, -r * .85f), r * .07f)
            drawCircle(Color(0xFFFFC93C), r * .12f, c + Offset(-r * .4f, -r * .88f)); drawCircle(Color(0xFFFFC93C), r * .12f, c + Offset(r * .4f, -r * .88f))
            drawPath(Path().apply { moveTo(c.x - r * .6f, c.y + r * .8f); cubicTo(c.x - r * .75f, c.y - r * .7f, c.x + r * .75f, c.y - r * .7f, c.x + r * .6f, c.y + r * .8f); close() }, Brush.verticalGradient(listOf(Color(0xFF8FE08A), Color(0xFF4CB04A)), c.y - r * .5f, c.y + r * .8f))
            drawCircle(Color.White, r * .2f, c + Offset(0f, -r * .05f)); drawCircle(SbInk, r * .11f, c + Offset(0f, -r * .05f)); drawArc(SbInk, 20f, 140f, false, c + Offset(-r * .2f, r * .15f), Size(r * .4f, r * .3f), style = Stroke(r * .06f, cap = StrokeCap.Round)) }
        15 -> { drawOval(Color(0xFF9EE6FF).copy(alpha = .9f), Offset(c.x - r * .45f, c.y - r * .6f), Size(r * .9f, r * .8f)); drawTotAnimal(6, c + Offset(0f, -r * .2f), r * .7f, 1)
            drawOval(Brush.verticalGradient(listOf(Color(0xFFDDE4EE), Color(0xFF8A96A8)), c.y - r * .1f, c.y + r * .35f), Offset(c.x - r, c.y - r * .1f), Size(r * 2f, r * .45f))
            for (k in 0 until 5) drawCircle(listOf(Color(0xFFFFD02E), Color(0xFFFF6FB0), Color(0xFF3FA7E0))[k % 3], r * .07f, c + Offset((k - 2) * r * .35f, r * .12f)) }
        16, 17 -> { val bus = kind - StickerBook.ANIMALS == 17; val col = if (bus) Color(0xFFFFC93C) else Color(0xFFE8434F)
            val body = if (bus) Rect(c.x - r * .95f, c.y - r * .55f, c.x + r * .95f, c.y + r * .35f) else Rect(c.x - r * .95f, c.y - r * .1f, c.x + r * .95f, c.y + r * .38f)
            if (!bus) drawRoundRect(col, Offset(c.x - r * .5f, c.y - r * .5f), Size(r, r * .55f), CornerRadius(r * .25f))
            drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .3f), col), body.top, body.bottom), body.topLeft, body.size, CornerRadius(r * .2f))
            if (bus) for (k in 0 until 4) drawRoundRect(Color(0xFFBFE6FF), Offset(body.left + r * .12f + k * r * .44f, body.top + r * .1f), Size(r * .34f, r * .32f), CornerRadius(r * .06f))
            else { drawRoundRect(Color(0xFFBFE6FF), Offset(c.x - r * .4f, c.y - r * .42f), Size(r * .36f, r * .3f), CornerRadius(r * .08f)); drawRoundRect(Color(0xFFBFE6FF), Offset(c.x + r * .04f, c.y - r * .42f), Size(r * .36f, r * .3f), CornerRadius(r * .08f)) }
            for (x in listOf(-.55f, .55f)) { drawCircle(Color(0xFF2A2A34), r * .22f, c + Offset(x * r, r * .4f)); drawCircle(Color(0xFFDDE4EE), r * .1f, c + Offset(x * r, r * .4f)) }
            drawCircle(Color(0xFFFFF2A0), r * .07f, Offset(body.right - r * .06f, body.center.y)) }
        18 -> { drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE6C8), Color(0xFFF2C89A)), c.y - r * .15f, c.y + r * .8f), Offset(c.x - r * .7f, c.y - r * .15f), Size(r * 1.4f, r * .95f))
            drawPath(Path().apply { moveTo(c.x - r * .9f, c.y - r * .1f); lineTo(c.x, c.y - r * .9f); lineTo(c.x + r * .9f, c.y - r * .1f); close() }, Color(0xFFE8434F))
            drawRoundRect(Color(0xFF8A5A3A), Offset(c.x - r * .15f, c.y + r * .3f), Size(r * .3f, r * .5f), CornerRadius(r * .1f))
            for (x in listOf(-.45f, .45f)) { drawRect(Color(0xFFBFE6FF), Offset(c.x + x * r - r * .15f, c.y + r * .05f), Size(r * .3f, r * .25f)); drawLine(Color.White, Offset(c.x + x * r, c.y + r * .05f), Offset(c.x + x * r, c.y + r * .3f), r * .04f) } }
        19 -> { drawPath(Path().apply { moveTo(c.x, c.y + r * .4f); quadraticTo(c.x + r * .2f, c.y + r * .7f, c.x - r * .05f, c.y + r)} , Color(0xFF6A5A70), style = Stroke(r * .04f))
            drawOval(SafeBrush.radialGradient(listOf(Color(0xFFFFA0B8), Color(0xFFFF5A7A)), c - Offset(r * .2f, r * .4f), r), Offset(c.x - r * .5f, c.y - r * .85f), Size(r, r * 1.25f))
            drawOval(Color.White.copy(alpha = .6f), Offset(c.x - r * .3f, c.y - r * .65f), Size(r * .2f, r * .35f)) }
        20 -> { for ((i, col) in listOf(Color(0xFFE8434F), Color(0xFFFFB13B), Color(0xFFFFE27A), Color(0xFF4CB04A), Color(0xFF3FA7E0), Color(0xFF9B6CF0)).withIndex()) { val rr = r * (.95f - i * .12f); drawArc(col, 180f, 180f, false, Offset(c.x - rr, c.y + r * .3f - rr), Size(rr * 2, rr * 2), style = Stroke(r * .12f)) }
            drawCircle(Color.White, r * .22f, c + Offset(-r * .8f, r * .3f)); drawCircle(Color.White, r * .22f, c + Offset(r * .8f, r * .3f)) }
        21 -> { for (side in listOf(-1, 1)) { sbBall(c + Offset(side * r * .45f, -r * .25f), r * .42f, Color(0xFFFF8FB0)); sbBall(c + Offset(side * r * .35f, r * .35f), r * .3f, Color(0xFFFFC93C)) }
            drawRoundRect(SbInk, Offset(c.x - r * .08f, c.y - r * .5f), Size(r * .16f, r), CornerRadius(r * .08f)); drawLine(SbInk, c + Offset(-r * .04f, -r * .5f), c + Offset(-r * .2f, -r * .85f), r * .04f); drawLine(SbInk, c + Offset(r * .04f, -r * .5f), c + Offset(r * .2f, -r * .85f), r * .04f) }
        22 -> { drawRoundRect(Color(0xFFFFF4E0), Offset(c.x - r * .22f, c.y), Size(r * .44f, r * .8f), CornerRadius(r * .15f))
            drawPath(Path().apply { moveTo(c.x - r * .9f, c.y + r * .1f); cubicTo(c.x - r * .9f, c.y - r * .9f, c.x + r * .9f, c.y - r * .9f, c.x + r * .9f, c.y + r * .1f); close() }, Brush.verticalGradient(listOf(Color(0xFFFF6A5A), Color(0xFFD83A3A)), c.y - r * .7f, c.y + r * .1f))
            for ((dx, dy) in listOf(-.45f to -.2f, .1f to -.45f, .5f to -.1f, -.1f to -.05f)) drawCircle(Color.White, r * .1f, c + Offset(dx * r, dy * r)) }
        else -> { sbBall(c + Offset(0f, r * .4f), r * .5f, Color.White); sbBall(c - Offset(0f, r * .3f), r * .36f, Color.White)
            drawCircle(SbInk, r * .05f, c + Offset(-r * .12f, -r * .38f)); drawCircle(SbInk, r * .05f, c + Offset(r * .12f, -r * .38f))
            drawPath(Path().apply { moveTo(c.x, c.y - r * .3f); lineTo(c.x + r * .3f, c.y - r * .25f); lineTo(c.x, c.y - r * .2f); close() }, Color(0xFFFF8A2A))
            drawRect(Color(0xFFE8434F), Offset(c.x - r * .38f, c.y - r * .05f), Size(r * .76f, r * .12f)); drawRect(Color(0xFF2A2440), Offset(c.x - r * .25f, c.y - r * .85f), Size(r * .5f, r * .25f)); drawRect(Color(0xFF2A2440), Offset(c.x - r * .38f, c.y - r * .62f), Size(r * .76f, r * .06f))
            for (k in 0 until 3) drawCircle(SbInk, r * .05f, c + Offset(0f, r * (.25f + .17f * k))) }
    }
}

/** A sticker as it looks in a sticker book: the picture with a white cut edge and a soft shadow. */
internal fun DrawScope.drawSbSticker(kind: Int, c: Offset, r: Float) {
    val edge = r * .09f; val box = Rect(c.x - r * 1.4f, c.y - r * 1.4f, c.x + r * 1.4f, c.y + r * 1.5f)
    drawContext.canvas.saveLayer(box, Paint())
    for (k in 0 until 8) { val a = k * PI.toFloat() / 4; translate(cos(a) * edge, sin(a) * edge + edge * .9f) { drawSbArt(kind, c, r) } }
    drawRect(Color.Black.copy(alpha = .22f), box.topLeft, box.size, blendMode = BlendMode.SrcIn)
    drawContext.canvas.restore()
    drawContext.canvas.saveLayer(box, Paint())
    for (k in 0 until 8) { val a = k * PI.toFloat() / 4; translate(cos(a) * edge, sin(a) * edge) { drawSbArt(kind, c, r) } }
    drawRect(Color.White, box.topLeft, box.size, blendMode = BlendMode.SrcIn)
    drawContext.canvas.restore()
    drawSbArt(kind, c, r)
}

// ==================== THE PAGES ====================

internal fun DrawScope.drawSbScene(scene: Int, box: Rect, dark: Boolean) {
    val w = box.width; val h = box.height; val m = min(w, h)
    fun at(x: Float, y: Float) = Offset(box.left + x * w, box.top + y * h)
    fun hill(y0: Float, amp: Float, col: Color, phase: Float = 0f) { val p = Path().apply { moveTo(box.left, box.bottom); lineTo(box.left, box.top + y0 * h); for (i in 0..20) { val x = i / 20f; lineTo(box.left + x * w, box.top + (y0 + amp * sin(x * 5f + phase)) * h) }; lineTo(box.right, box.bottom); close() }; drawPath(p, col) }
    fun sky(a: Color, b: Color, to: Float = .7f) = drawRect(Brush.verticalGradient(listOf(a, b), box.top, box.top + h * to), box.topLeft, Size(w, h * to))
    val night = dark
    when (scene) {
        0 -> { sky(if (night) Color(0xFF2A2860) else Color(0xFF8ED6FF), if (night) Color(0xFF5A4A8A) else Color(0xFFDDF4FF))
            hill(.5f, .04f, if (night) Color(0xFF3A6A4A) else Color(0xFF9ED67A), 1f); hill(.6f, .03f, if (night) Color(0xFF2E5A3E) else Color(0xFF7CC45A), 3f)
            // A red barn and a fence.
            val barn = Rect(box.left + w * .62f, box.top + h * .3f, box.left + w * .92f, box.top + h * .6f)
            drawRect(Color(0xFFC8303A), barn.topLeft, barn.size); drawPath(Path().apply { moveTo(barn.left - w * .02f, barn.top); lineTo(barn.center.x, barn.top - h * .12f); lineTo(barn.right + w * .02f, barn.top); close() }, Color(0xFF8A2A2A))
            drawRect(Color.White, Offset(barn.center.x - w * .05f, barn.bottom - h * .14f), Size(w * .1f, h * .14f)); drawLine(Color.White, Offset(barn.center.x - w * .05f, barn.bottom - h * .14f), Offset(barn.center.x + w * .05f, barn.bottom), m * .008f); drawLine(Color.White, Offset(barn.center.x + w * .05f, barn.bottom - h * .14f), Offset(barn.center.x - w * .05f, barn.bottom), m * .008f)
            for (k in 0 until 12) { val x = box.left + w * (.02f + k * .05f); drawRect(Color(0xFFF7EDE0), Offset(x, box.top + h * .55f), Size(w * .018f, h * .1f)) }
            drawRect(Color(0xFFF7EDE0), at(0f, .575f), Size(w * .6f, h * .015f)); drawRect(Color(0xFFF7EDE0), at(0f, .615f), Size(w * .6f, h * .015f))
            drawRect(if (night) Color(0xFF2E5A3E) else Color(0xFF6AB84A), at(0f, .66f), Size(w, h * .34f))
            for (k in 0 until 40) drawLine(if (night) Color(0xFF4A7A5A) else Color(0xFF8ED66A), at(scatter(k, 3), .7f + .28f * scatter(k, 5)), at(scatter(k, 3) + .005f, .68f + .28f * scatter(k, 5)), m * .006f) }
        1 -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF5AC8F0), Color(0xFF2A7AC8), Color(0xFF1A4A8A)), box.top, box.bottom), box.topLeft, box.size)
            for (k in 0 until 5) { val x = w * (.1f + .2f * k); drawPath(Path().apply { moveTo(box.left + x, box.top); lineTo(box.left + x + w * .08f, box.top); lineTo(box.left + x + w * .2f, box.bottom * .8f); lineTo(box.left + x + w * .05f, box.bottom * .8f); close() }, Color.White.copy(alpha = .07f)) }
            hill(.82f, .02f, Color(0xFFF2D8A0)); for (k in 0 until 6) { val x = box.left + w * (.06f + .18f * k); val hh = h * (.2f + .1f * scatter(k, 7))
                drawPath(Path().apply { moveTo(x, box.top + h * .86f); quadraticTo(x - w * .04f, box.top + h * .86f - hh / 2, x + w * .01f, box.top + h * .86f - hh) }, Color(0xFF3FA05A), style = Stroke(m * .025f, cap = StrokeCap.Round)) }
            for (k in 0 until 12) drawCircle(Color.White.copy(alpha = .35f), m * (.008f + .01f * scatter(k, 9)), at(scatter(k, 11), .1f + .7f * scatter(k, 13)), style = Stroke(m * .003f)) }
        2 -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF0E0A2A), Color(0xFF2A1E5A), Color(0xFF4A2E7A)), box.top, box.bottom), box.topLeft, box.size)
            for (k in 0 until 60) drawCircle(Color.White.copy(alpha = .4f + .6f * scatter(k, 17)), m * (.003f + .005f * scatter(k, 19)), at(scatter(k, 21), scatter(k, 23) * .8f))
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF8FB0).copy(alpha = .35f), Color.Transparent), at(.8f, .2f), m * .3f), m * .3f, at(.8f, .2f))
            val ground = Path().apply { addOval(Rect(box.left - w * .3f, box.top + h * .72f, box.right + w * .3f, box.top + h * 1.6f)) }
            drawPath(ground, Brush.verticalGradient(listOf(Color(0xFFB8A8D8), Color(0xFF8A7AB0)), box.top + h * .72f, box.bottom))
            for (k in 0 until 7) drawOval(Color(0xFF7A6AA0), Offset(box.left + w * scatter(k, 25), box.top + h * (.8f + .15f * scatter(k, 27))), Size(m * .08f, m * .03f)) }
        3 -> { sky(if (night) Color(0xFF2A2860) else Color(0xFFA8DCFF), if (night) Color(0xFF5A4A8A) else Color(0xFFE8F6FF))
            for (k in 0 until 7) { val x = box.left + w * (k / 7f); val bh = h * (.25f + .2f * scatter(k, 31)); val col = listOf(Color(0xFFFFB3A0), Color(0xFFB0D0FF), Color(0xFFFFE08A), Color(0xFFC8B0FF))[k % 4]
                drawRect(if (night) col.dim(.4f) else col, Offset(x, box.top + h * .68f - bh), Size(w / 7f - w * .01f, bh))
                for (r in 0 until (bh / (h * .07f)).toInt()) for (cc in 0 until 2) drawRect(if (night) Color(0xFFFFE27A) else Color.White.copy(alpha = .8f), Offset(x + w * .02f + cc * w * .055f, box.top + h * .68f - bh + h * .03f + r * h * .07f), Size(w * .03f, h * .035f)) }
            drawRect(Color(0xFF6A6A78), at(0f, .68f), Size(w, h * .2f)); for (k in 0 until 6) drawRect(Color.White, at(.03f + k * .17f, .775f), Size(w * .09f, h * .014f))
            drawRect(Color(0xFFDDD6CC), at(0f, .88f), Size(w, h * .12f)) }
        4 -> { sky(Color(0xFF9EE6C8), Color(0xFFDFF8E8), 1f)
            hill(.55f, .05f, Color(0xFF4FAE4A), 2f); drawPath(Path().apply { moveTo(box.left, box.top + h * .8f); cubicTo(box.left + w * .3f, box.top + h * .7f, box.left + w * .6f, box.top + h * .95f, box.right, box.top + h * .78f); lineTo(box.right, box.top + h * .9f); cubicTo(box.left + w * .6f, box.bottom, box.left + w * .3f, box.top + h * .82f, box.left, box.top + h * .9f); close() }, Color(0xFF5AC8F0))
            for (k in 0 until 6) { val c = at(if (k < 3) .02f else .98f, .1f + .15f * (k % 3)); val dir = if (k < 3) 1f else -1f
                drawPath(Path().apply { moveTo(c.x, c.y); quadraticTo(c.x + dir * w * .18f, c.y - h * .08f, c.x + dir * w * .3f, c.y + h * .05f); quadraticTo(c.x + dir * w * .15f, c.y + h * .06f, c.x, c.y); close() }, if (k % 2 == 0) Color(0xFF2E8A3E) else Color(0xFF3FA05A)) }
            for (k in 0 until 3) drawPath(Path().apply { moveTo(box.left + w * (.25f + .25f * k), box.top); quadraticTo(box.left + w * (.2f + .25f * k), box.top + h * .2f, box.left + w * (.27f + .25f * k), box.top + h * (.25f + .05f * k)) }, Color(0xFF3F8A3A), style = Stroke(m * .012f, cap = StrokeCap.Round)) }
        else -> { sky(if (night) Color(0xFF1E2A5A) else Color(0xFFB8D8F5), if (night) Color(0xFF4A5A8A) else Color(0xFFF2F8FF), .8f)
            hill(.5f, .05f, Color(0xFFE8F0FA), 1f); hill(.65f, .04f, Color.White, 2.5f)
            for (k in 0 until 5) { val c = at(.1f + .2f * k, .45f + .1f * (k % 2)); val s = m * (.1f + .04f * (k % 2))
                for (j in 0 until 3) drawPath(Path().apply { moveTo(c.x, c.y - s * (1.2f - j * .3f)); lineTo(c.x + s * (.35f + .15f * j), c.y - s * (.6f - j * .3f)); lineTo(c.x - s * (.35f + .15f * j), c.y - s * (.6f - j * .3f)); close() }, Color(0xFF2E6A4A))
                drawRect(Color(0xFF6A4A3A), Offset(c.x - s * .06f, c.y - s * .05f), Size(s * .12f, s * .15f)); drawCircle(Color.White, s * .12f, c - Offset(0f, s * 1.1f)) }
            for (k in 0 until 30) drawCircle(Color.White.copy(alpha = .8f), m * (.004f + .005f * scatter(k, 41)), at(scatter(k, 43), scatter(k, 45) * .6f)) }
    }
    if (dark && scene != 2) drawRect(Color(0xFF140A2E).copy(alpha = .12f), box.topLeft, box.size)
}
