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
import com.topgames.ui.SafeBrush
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The pictures on the Memory Duel cards: three decks of eighteen, each told apart by shape, not by colour alone.
 * Every picture is drawn in a circle of radius r round c, lit from the upper left.
 */

internal val MemoryDuelDeckNames = listOf("Fruit", "Sea", "Sky")
private const val MdPi = PI.toFloat()

/** A shiny ball of colour. */
private fun DrawScope.mdBall(col: Color, c: Offset, r: Float) { if (r <= 0f) return
    drawCircle(SafeBrush.radialGradient(listOf(col.lit(.5f), col, col.lit(-.35f)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c) }
private fun DrawScope.mdShine(c: Offset, r: Float) = drawOval(Color.White.copy(alpha = .55f), c - Offset(r * .55f, r * .6f), Size(r * .45f, r * .28f))
private fun DrawScope.mdPath(col: Color, top: Float, bottom: Float, build: Path.() -> Unit) = drawPath(Path().apply(build), Brush.verticalGradient(listOf(col.lit(.35f), col, col.lit(-.3f)), top, bottom))
private fun DrawScope.mdLeaf(at: Offset, len: Float, angle: Float, col: Color = Color(0xFF3FA34D)) = rotate(angle, at) {
    drawPath(Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + len * .5f, at.y - len * .45f, at.x + len, at.y); quadraticTo(at.x + len * .5f, at.y + len * .45f, at.x, at.y); close() }, Brush.verticalGradient(listOf(col.lit(.3f), col.lit(-.2f)), at.y - len * .3f, at.y + len * .3f))
    drawLine(col.lit(-.35f), at, at + Offset(len * .85f, 0f), len * .05f) }
private fun DrawScope.mdEyes(c: Offset, r: Float, gap: Float = .35f) { for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * gap, 0f); drawCircle(Color.White, r * .2f, e); drawCircle(Color(0xFF22181A), r * .11f, e + Offset(r * .03f, r * .02f)) } }
private fun mdStar(c: Offset, outer: Float, inner: Float, points: Int = 5, turn: Float = -MdPi / 2) = Path().apply {
    for (i in 0 until points * 2) { val a = turn + i * MdPi / points; val rr = if (i % 2 == 0) outer else inner; val p = c + Offset(cos(a) * rr, sin(a) * rr); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }

/** The picture [pic] (0..17) of deck [deck]. */
internal fun DrawScope.drawMemoryDuelPic(deck: Int, pic: Int, c: Offset, r: Float) {
    when (deck) { 0 -> mdFruit(pic, c, r); 1 -> mdSea(pic, c, r); else -> mdSky(pic, c, r) }
}

private fun DrawScope.mdFruit(pic: Int, c: Offset, r: Float) {
    val brown = Color(0xFF6B4423)
    when (pic) {
        0 -> { drawLine(brown, c + Offset(0f, -r * .45f), c + Offset(r * .08f, -r * .85f), r * .09f, StrokeCap.Round); mdBall(Color(0xFFE0302E), c + Offset(-r * .22f, r * .1f), r * .58f); mdBall(Color(0xFFE0302E), c + Offset(r * .22f, r * .1f), r * .58f); mdShine(c + Offset(-r * .1f, r * .05f), r * .6f); mdLeaf(c + Offset(r * .08f, -r * .7f), r * .5f, -25f) }
        1 -> { mdBall(Color(0xFF9CCB3B), c + Offset(0f, r * .28f), r * .55f); mdBall(Color(0xFF9CCB3B), c + Offset(0f, -r * .22f), r * .36f); mdShine(c + Offset(0f, r * .15f), r * .5f); drawLine(brown, c + Offset(0f, -r * .55f), c + Offset(-r * .1f, -r * .85f), r * .08f, StrokeCap.Round) }
        2 -> { for (s in listOf(-1f, 1f)) { drawLine(Color(0xFF4E7A2A), c + Offset(s * r * .35f, r * .25f), c + Offset(r * .05f, -r * .75f), r * .07f, StrokeCap.Round); mdBall(Color(0xFFC8102E), c + Offset(s * r * .35f, r * .38f), r * .36f); mdShine(c + Offset(s * r * .35f, r * .38f), r * .36f) }; mdLeaf(c + Offset(r * .05f, -r * .75f), r * .45f, 20f) }
        3 -> { val p = Path().apply { moveTo(c.x - r * .8f, c.y - r * .35f); quadraticTo(c.x - r * .1f, c.y + r * 1.05f, c.x + r * .8f, c.y - r * .45f); quadraticTo(c.x - r * .05f, c.y + r * .45f, c.x - r * .8f, c.y - r * .35f); close() }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE36B), Color(0xFFE9B91E)), c.y - r * .4f, c.y + r * .6f)); drawCircle(brown, r * .07f, c + Offset(-r * .8f, -r * .35f)); drawLine(brown, c + Offset(r * .8f, -r * .45f), c + Offset(r * .9f, -r * .6f), r * .09f, StrokeCap.Round) }
        4 -> { drawOval(Brush.verticalGradient(listOf(Color(0xFFFFF27A), Color(0xFFF0C419)), c.y - r * .5f, c.y + r * .5f), c - Offset(r * .72f, r * .5f), Size(r * 1.44f, r))
            for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFF0C419), r * .14f, c + Offset(s * r * .74f, 0f)); mdShine(c, r * .7f) }
        5 -> { mdBall(Color(0xFFF7931E), c + Offset(0f, r * .1f), r * .68f); for (i in 0 until 9) { val p = c + Offset(r * (scatter(i, 3) - .5f) * .9f, r * (scatter(i, 4) - .4f) * .9f); drawCircle(Color.Black.copy(alpha = .1f), r * .03f, p) }; mdShine(c + Offset(0f, r * .1f), r * .68f); mdLeaf(c + Offset(0f, -r * .58f), r * .45f, -30f) }
        6 -> { mdPath(Color(0xFFE5243B), c.y - r * .5f, c.y + r * .8f) { moveTo(c.x - r * .62f, c.y - r * .35f); quadraticTo(c.x, c.y - r * .6f, c.x + r * .62f, c.y - r * .35f); quadraticTo(c.x + r * .6f, c.y + r * .35f, c.x, c.y + r * .82f); quadraticTo(c.x - r * .6f, c.y + r * .35f, c.x - r * .62f, c.y - r * .35f); close() }
            for (i in 0 until 10) { val p = c + Offset((scatter(i, 5) - .5f) * r * .9f, (scatter(i, 6) - .35f) * r * .9f); drawOval(Color(0xFFFFE9A0), p, Size(r * .06f, r * .09f)) }
            for (k in 0 until 5) mdLeaf(c + Offset(0f, -r * .45f), r * .38f, -170f + k * 40f) }
        7 -> { drawLine(brown, c + Offset(0f, -r * .55f), c + Offset(r * .08f, -r * .85f), r * .08f, StrokeCap.Round)
            for ((x, y) in listOf(-.4f to -.35f, 0f to -.35f, .4f to -.35f, -.2f to 0f, .2f to 0f, -.4f to .0f, .4f to 0f, 0f to .33f, -.2f to .33f, .2f to .33f, 0f to .65f)) { mdBall(Color(0xFF7B3FA0), c + Offset(x * r, y * r), r * .21f) } }
        8 -> { val o = c + Offset(0f, -r * .2f); drawArc(Color(0xFF2F8F3A), 0f, 180f, true, o - Offset(r * .85f, r * .85f), Size(r * 1.7f, r * 1.7f)); drawArc(Color(0xFFE8F5C8), 0f, 180f, true, o - Offset(r * .74f, r * .74f), Size(r * 1.48f, r * 1.48f)); drawArc(Color(0xFFF0405A), 0f, 180f, true, o - Offset(r * .66f, r * .66f), Size(r * 1.32f, r * 1.32f))
            for (i in 0 until 6) { val a = .35f + i * .48f; drawOval(Color(0xFF2A1A14), o + Offset(cos(a) * r * .38f, sin(a) * r * .38f) - Offset(r * .04f, r * .06f), Size(r * .08f, r * .12f)) } }
        9 -> { for (k in 0 until 5) mdLeaf(c + Offset(0f, -r * .3f), r * .55f, -150f + k * 30f, Color(0xFF2E8B57)); drawOval(Brush.verticalGradient(listOf(Color(0xFFFFC94A), Color(0xFFD98E1E)), c.y - r * .3f, c.y + r * .85f), c + Offset(-r * .45f, -r * .3f), Size(r * .9f, r * 1.15f))
            clipPath(Path().apply { addOval(Rect(c + Offset(-r * .45f, -r * .3f), Size(r * .9f, r * 1.15f))) }) { for (k in -4..4) { drawLine(Color(0xFF9A5E12), c + Offset(k * r * .22f - r, -r * .4f), c + Offset(k * r * .22f + r, r), r * .035f); drawLine(Color(0xFF9A5E12), c + Offset(k * r * .22f + r, -r * .4f), c + Offset(k * r * .22f - r, r), r * .035f) } } }
        10 -> { for ((x, y) in listOf(-.35f to .2f, .35f to .2f, 0f to -.3f)) { val p = c + Offset(x * r, y * r); mdBall(Color(0xFF3D5BC9), p, r * .4f); drawPath(mdStar(p - Offset(0f, r * .02f), r * .13f, r * .05f), Color(0xFF1E2E6E)) } }
        11 -> { mdBall(Color(0xFFFFA77A), c + Offset(0f, r * .12f), r * .66f); drawArc(Color(0xFFE5654A).copy(alpha = .6f), 250f, 120f, false, c + Offset(-r * .1f, -r * .55f), Size(r * .5f, r * 1.3f), style = Stroke(r * .05f)); mdShine(c + Offset(0f, r * .12f), r * .66f); mdLeaf(c + Offset(0f, -r * .52f), r * .42f, -40f) }
        12 -> { drawCircle(Color(0xFF8A6A3A), r * .8f, c); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFC8E86A), Color(0xFF7DBA2A)), c, r * .74f), r * .72f, c); drawCircle(Color(0xFFF6F8E0), r * .24f, c)
            for (i in 0 until 12) { val a = i * 2 * MdPi / 12; drawOval(Color(0xFF2A1E10), c + Offset(cos(a), sin(a)) * (r * .36f) - Offset(r * .03f, r * .05f), Size(r * .06f, r * .1f)) } }
        13 -> { mdBall(Color(0xFF7A4E2A), c, r * .7f); for (i in 0 until 14) { val a = scatter(i, 8) * 6.28f; val d = scatter(i, 9) * r * .6f; drawLine(Color(0xFFA57A50), c + Offset(cos(a) * d, sin(a) * d), c + Offset(cos(a) * d + r * .1f, sin(a) * d + r * .04f), r * .03f) }
            for (k in 0 until 3) drawCircle(Color(0xFF3A2414), r * .09f, c + Offset((k - 1) * r * .2f, -r * .25f + if (k == 1) r * .15f else 0f)) }
        14 -> { mdPath(Color(0xFF2F6B2A), c.y - r * .8f, c.y + r * .8f) { addOval(Rect(c + Offset(-r * .55f, -r * .15f), Size(r * 1.1f, r * .95f))); addOval(Rect(c + Offset(-r * .35f, -r * .8f), Size(r * .7f, r * .8f))) }
            drawOval(Color(0xFFD9EC8C), c + Offset(-r * .45f, -r * .05f), Size(r * .9f, r * .78f)); drawOval(Color(0xFFD9EC8C), c + Offset(-r * .26f, -r * .66f), Size(r * .52f, r * .7f)); mdBall(Color(0xFF8A5530), c + Offset(0f, r * .3f), r * .26f) }
        15 -> { for (k in 0 until 3) mdLeaf(c + Offset(r * .2f, -r * .5f), r * .45f, -120f + k * 30f); mdPath(Color(0xFFF07F1E), c.y - r * .6f, c.y + r * .8f) { moveTo(c.x - r * .1f, c.y - r * .62f); lineTo(c.x + r * .5f, c.y - r * .4f); quadraticTo(c.x + r * .1f, c.y + r * .3f, c.x - r * .55f, c.y + r * .8f); quadraticTo(c.x - r * .4f, c.y - r * .1f, c.x - r * .1f, c.y - r * .62f); close() }
            for (k in 0 until 4) drawLine(Color(0xFFB0501A), c + Offset(-r * .1f + k * r * .08f - r * .2f, -r * .25f + k * r * .25f), c + Offset(k * r * .08f, -r * .2f + k * r * .25f), r * .03f) }
        16 -> { drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFF4DE), Color(0xFFE6CFA8)), c.x - r * .25f, c.x + r * .25f), c + Offset(-r * .25f, -r * .05f), Size(r * .5f, r * .75f), CornerRadius(r * .2f))
            drawArc(Brush.verticalGradient(listOf(Color(0xFFF2534A), Color(0xFFB81E2A)), c.y - r * .75f, c.y), 180f, 180f, true, c - Offset(r * .8f, r * .75f), Size(r * 1.6f, r * 1.4f))
            for ((x, y) in listOf(-.45f to -.2f, 0f to -.5f, .42f to -.25f, -.15f to -.15f)) drawCircle(Color.White, r * .1f, c + Offset(x * r, y * r)) }
        else -> { for (s in listOf(-1f, 1f)) mdLeaf(c + Offset(0f, r * .75f), r * .7f, -90f + s * 28f, Color(0xFF6BAA3A)); drawOval(Brush.horizontalGradient(listOf(Color(0xFFFFE066), Color(0xFFE8B020)), c.x - r * .35f, c.x + r * .35f), c + Offset(-r * .32f, -r * .8f), Size(r * .64f, r * 1.4f))
            for (i in 0 until 5) for (j in 0 until 8) drawCircle(Color(0xFFF5C02A).lit(-.08f), r * .055f, c + Offset(-r * .2f + i * r * .1f, -r * .65f + j * r * .16f)) }
    }
}

private fun DrawScope.mdSea(pic: Int, c: Offset, r: Float) {
    when (pic) {
        0 -> { mdPath(Color(0xFFF79A2B), c.y - r * .5f, c.y + r * .5f) { moveTo(c.x + r * .25f, c.y); lineTo(c.x + r * .85f, c.y - r * .45f); lineTo(c.x + r * .8f, c.y + r * .45f); close() }; drawOval(Brush.verticalGradient(listOf(Color(0xFFFFC15A), Color(0xFFE8741E)), c.y - r * .45f, c.y + r * .45f), c + Offset(-r * .8f, -r * .45f), Size(r * 1.25f, r * .9f))
            for (k in 0 until 3) drawLine(Color.White.copy(alpha = .7f), c + Offset(-r * .2f + k * r * .2f, -r * .38f), c + Offset(-r * .2f + k * r * .2f, r * .38f), r * .07f); drawCircle(Color.White, r * .13f, c + Offset(-r * .5f, -r * .1f)); drawCircle(Color(0xFF1A1A22), r * .07f, c + Offset(-r * .52f, -r * .1f)) }
        1 -> { for (s in listOf(-1f, 1f)) { for (k in 0 until 3) drawLine(Color(0xFFC0281E), c + Offset(s * r * .4f, r * .15f + k * r * .15f), c + Offset(s * r * .85f, r * .35f + k * r * .18f), r * .07f, StrokeCap.Round)
                drawLine(Color(0xFFD8392E), c + Offset(s * r * .45f, -r * .1f), c + Offset(s * r * .7f, -r * .5f), r * .1f, StrokeCap.Round); mdBall(Color(0xFFE5483A), c + Offset(s * r * .72f, -r * .62f), r * .2f); drawLine(Color(0xFFFFE6DE), c + Offset(s * r * .72f, -r * .62f), c + Offset(s * r * .9f, -r * .82f), r * .07f, StrokeCap.Round)
                drawLine(Color(0xFFC0281E), c + Offset(s * r * .15f, -r * .2f), c + Offset(s * r * .2f, -r * .45f), r * .05f); drawCircle(Color.White, r * .1f, c + Offset(s * r * .2f, -r * .48f)); drawCircle(Color.Black, r * .05f, c + Offset(s * r * .2f, -r * .48f)) }
            drawOval(Brush.verticalGradient(listOf(Color(0xFFF2604E), Color(0xFFB8261C)), c.y - r * .25f, c.y + r * .45f), c + Offset(-r * .55f, -r * .25f), Size(r * 1.1f, r * .7f)) }
        2 -> { drawPath(mdStar(c + Offset(0f, r * .06f), r * .88f, r * .36f), Brush.verticalGradient(listOf(Color(0xFFFFA16A), Color(0xFFE5583A)), c.y - r * .8f, c.y + r * .8f)); for (i in 0 until 5) { val a = -MdPi / 2 + i * 2 * MdPi / 5; for (k in 1..2) drawCircle(Color(0xFFFFE0C8), r * .05f, c + Offset(0f, r * .06f) + Offset(cos(a), sin(a)) * (r * .25f * k)) } }
        3 -> { for (k in 0 until 7) { val a = 200f + k * 20f; rotate(a + 90f - 270f, c + Offset(0f, r * .55f)) { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFC1CC), Color(0xFFE5788F)), c.y - r * .7f, c.y + r * .55f), c + Offset(-r * .12f, -r * .75f), Size(r * .24f, r * 1.3f), CornerRadius(r * .12f)) } }
            drawRoundRect(Color(0xFFD9607A), c + Offset(-r * .22f, r * .45f), Size(r * .44f, r * .25f), CornerRadius(r * .08f)) }
        4 -> { for (k in 0 until 5) { val x = -r * .5f + k * r * .25f; drawPath(Path().apply { moveTo(c.x + x, c.y); quadraticTo(c.x + x - r * .2f, c.y + r * .45f, c.x + x + r * .05f, c.y + r * .8f) }, Color(0xFF9A4FC0), style = Stroke(r * .14f, cap = StrokeCap.Round)) }
            drawArc(Brush.verticalGradient(listOf(Color(0xFFC98AE8), Color(0xFF8E3FB5)), c.y - r * .8f, c.y + r * .1f), 180f, 180f, true, c - Offset(r * .6f, r * .8f), Size(r * 1.2f, r * 1.6f)); drawRect(Color(0xFF8E3FB5), c + Offset(-r * .6f, -r * .02f), Size(r * 1.2f, r * .12f)); mdEyes(c + Offset(0f, -r * .25f), r) }
        5 -> { for (k in 0 until 5) { val x = -r * .4f + k * r * .2f; drawPath(Path().apply { moveTo(c.x + x, c.y); for (j in 1..4) quadraticTo(c.x + x + (if (j % 2 == 0) r * .1f else -r * .1f), c.y + j * r * .2f - r * .1f, c.x + x, c.y + j * r * .2f) }, Color(0xFFF7A8D8).copy(alpha = .85f), style = Stroke(r * .06f, cap = StrokeCap.Round)) }
            drawArc(Brush.verticalGradient(listOf(Color(0xFFFFD6F0).copy(alpha = .95f), Color(0xFFE070B8).copy(alpha = .9f)), c.y - r * .75f, c.y + r * .05f), 180f, 180f, true, c - Offset(r * .55f, r * .75f), Size(r * 1.1f, r * 1.5f)); mdShine(c - Offset(0f, r * .3f), r * .5f) }
        6 -> { drawLine(Color(0xFF8ED0FF), c + Offset(-r * .3f, -r * .35f), c + Offset(-r * .45f, -r * .8f), r * .07f, StrokeCap.Round); drawLine(Color(0xFF8ED0FF), c + Offset(-r * .3f, -r * .35f), c + Offset(-r * .15f, -r * .8f), r * .07f, StrokeCap.Round)
            mdPath(Color(0xFF3F7FD0), c.y - r * .35f, c.y + r * .5f) { moveTo(c.x - r * .8f, c.y + r * .05f); quadraticTo(c.x - r * .7f, c.y - r * .45f, c.x - r * .1f, c.y - r * .35f); quadraticTo(c.x + r * .5f, c.y - r * .25f, c.x + r * .62f, c.y + r * .1f); lineTo(c.x + r * .9f, c.y - r * .2f); lineTo(c.x + r * .85f, c.y + r * .3f); quadraticTo(c.x + r * .2f, c.y + r * .6f, c.x - r * .5f, c.y + r * .45f); quadraticTo(c.x - r * .85f, c.y + r * .35f, c.x - r * .8f, c.y + r * .05f); close() }
            drawOval(Color(0xFFDDEBFF), c + Offset(-r * .7f, r * .15f), Size(r * 1.1f, r * .28f)); drawCircle(Color.Black, r * .06f, c + Offset(-r * .45f, -r * .05f)) }
        7 -> { for ((x, y) in listOf(-.55f to -.35f, .55f to -.35f, -.55f to .45f, .55f to .45f)) drawOval(Color(0xFF6CB46A), c + Offset(x * r - r * .15f, y * r - r * .1f), Size(r * .3f, r * .22f)); mdBall(Color(0xFF7CC47A), c + Offset(0f, -r * .72f), r * .2f)
            drawOval(Brush.verticalGradient(listOf(Color(0xFF4F8A3A), Color(0xFF2E5E22)), c.y - r * .55f, c.y + r * .6f), c + Offset(-r * .55f, -r * .55f), Size(r * 1.1f, r * 1.15f)); for ((x, y) in listOf(0f to -.25f, -.25f to .1f, .25f to .1f, 0f to .35f)) drawPath(mdStar(c + Offset(x * r, y * r), r * .17f, r * .15f, 6, 0f), Color(0xFF8BB85A)) }
        8 -> { for (i in 0 until 12) { val a = i * 2 * MdPi / 12; drawLine(Color(0xFFD9A21E), c + Offset(cos(a), sin(a)) * (r * .55f), c + Offset(cos(a), sin(a)) * (r * .82f), r * .07f, StrokeCap.Round) }; mdBall(Color(0xFFFFD84A), c, r * .6f); mdEyes(c + Offset(0f, -r * .1f), r * .9f); drawCircle(Color(0xFFE5654A), r * .09f, c + Offset(0f, r * .25f)) }
        9 -> { val g = Color(0xFF5A6478); drawCircle(g, r * .16f, c + Offset(0f, -r * .62f), style = Stroke(r * .08f)); drawLine(g, c + Offset(0f, -r * .45f), c + Offset(0f, r * .72f), r * .14f, StrokeCap.Round); drawLine(g, c + Offset(-r * .35f, -r * .25f), c + Offset(r * .35f, -r * .25f), r * .12f, StrokeCap.Round)
            drawArc(g, 20f, 140f, false, c + Offset(-r * .7f, -r * .05f), Size(r * 1.4f, r * .85f), style = Stroke(r * .14f, cap = StrokeCap.Round)); for (s in listOf(-1f, 1f)) drawPath(Path().apply { val p = c + Offset(s * r * .68f, r * .22f); moveTo(p.x, p.y - r * .16f); lineTo(p.x + s * r * .15f, p.y + r * .05f); lineTo(p.x - s * r * .1f, p.y + r * .05f); close() }, g) }
        10 -> { drawPath(Path().apply { moveTo(c.x - r * .05f, c.y - r * .8f); lineTo(c.x - r * .05f, c.y + r * .25f); lineTo(c.x - r * .7f, c.y + r * .25f); close() }, Color.White); drawPath(Path().apply { moveTo(c.x + r * .05f, c.y - r * .6f); lineTo(c.x + r * .05f, c.y + r * .25f); lineTo(c.x + r * .55f, c.y + r * .25f); close() }, Color(0xFFE5483A))
            drawLine(Color(0xFF6B4423), c + Offset(0f, -r * .85f), c + Offset(0f, r * .3f), r * .06f); mdPath(Color(0xFF9A5A2E), c.y + r * .3f, c.y + r * .65f) { moveTo(c.x - r * .8f, c.y + r * .32f); lineTo(c.x + r * .8f, c.y + r * .32f); lineTo(c.x + r * .55f, c.y + r * .65f); lineTo(c.x - r * .55f, c.y + r * .65f); close() } }
        11 -> { val w0 = r * .25f; val w1 = r * .42f; val top = c.y - r * .5f; val bot = c.y + r * .8f
            val tower = Path().apply { moveTo(c.x - w0, top); lineTo(c.x + w0, top); lineTo(c.x + w1, bot); lineTo(c.x - w1, bot); close() }; drawPath(tower, Color.White)
            clipPath(tower) { for (k in 0 until 3) drawRect(Color(0xFFD8322E), Offset(c.x - r, top + (k * 2 + 1) * (bot - top) / 6f), Size(r * 2, (bot - top) / 6f)) }
            drawRect(Color(0xFF3A3F4A), Offset(c.x - w0, top - r * .3f), Size(w0 * 2, r * .3f)); drawRect(Color(0xFFFFE27A), Offset(c.x - w0 * .65f, top - r * .26f), Size(w0 * 1.3f, r * .22f)); drawPath(Path().apply { moveTo(c.x - w0 * 1.2f, top - r * .3f); lineTo(c.x, top - r * .58f); lineTo(c.x + w0 * 1.2f, top - r * .3f); close() }, Color(0xFFD8322E)) }
        12 -> { drawArc(Brush.verticalGradient(listOf(Color(0xFFB8A6E0), Color(0xFF7E6BB5)), c.y - r * .7f, c.y), 180f, 180f, true, c + Offset(-r * .75f, -r * .7f), Size(r * 1.5f, r * 1.2f)); drawArc(Brush.verticalGradient(listOf(Color(0xFF9C88D0), Color(0xFF5C4A92)), c.y, c.y + r * .6f), 0f, 180f, true, c + Offset(-r * .75f, -r * .35f), Size(r * 1.5f, r * 1.05f))
            drawOval(Color(0xFFF7D2E0), c + Offset(-r * .55f, -r * .05f), Size(r * 1.1f, r * .35f)); mdBall(Color(0xFFF6F2FF), c + Offset(0f, r * .02f), r * .22f) }
        13 -> { val col = Color(0xFFF2708F); fun br(a: Offset, b: Offset) = drawLine(col, a, b, r * .14f, StrokeCap.Round)
            br(c + Offset(0f, r * .8f), c + Offset(0f, -r * .1f)); br(c + Offset(0f, r * .2f), c + Offset(-r * .5f, -r * .3f)); br(c + Offset(-r * .5f, -r * .3f), c + Offset(-r * .55f, -r * .75f)); br(c + Offset(0f, r * .35f), c + Offset(r * .5f, -r * .15f)); br(c + Offset(r * .5f, -r * .15f), c + Offset(r * .45f, -r * .7f)); br(c + Offset(0f, -r * .1f), c + Offset(r * .1f, -r * .65f)); br(c + Offset(-r * .3f, -r * .1f), c + Offset(-r * .78f, -r * .05f))
            for ((x, y) in listOf(-.55f to -.75f, .45f to -.7f, .1f to -.65f, -.78f to -.05f)) drawCircle(col.lit(.3f), r * .1f, c + Offset(x * r, y * r)) }
        14 -> { drawOval(Brush.verticalGradient(listOf(Color(0xFFFFE45A), Color(0xFFF2B81E)), c.y - r * .1f, c.y + r * .65f), c + Offset(-r * .7f, -r * .05f), Size(r * 1.35f, r * .7f)); mdBall(Color(0xFFFFE04A), c + Offset(r * .2f, -r * .35f), r * .36f)
            drawPath(Path().apply { moveTo(c.x + r * .5f, c.y - r * .4f); quadraticTo(c.x + r * .9f, c.y - r * .35f, c.x + r * .5f, c.y - r * .22f); close() }, Color(0xFFF7931E)); drawCircle(Color(0xFF1A1A22), r * .06f, c + Offset(r * .3f, -r * .45f)); drawArc(Color(0xFFE5A01E), 20f, 120f, false, c + Offset(-r * .45f, r * .05f), Size(r * .6f, r * .35f), style = Stroke(r * .06f)) }
        15 -> { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD84A), Color(0xFFE5A01E)), c.y - r * .35f, c.y + r * .35f), c + Offset(-r * .8f, -r * .3f), Size(r * 1.6f, r * .65f), CornerRadius(r * .32f)); drawRoundRect(Color(0xFFE5A01E), c + Offset(-r * .15f, -r * .58f), Size(r * .35f, r * .32f), CornerRadius(r * .08f)); drawLine(Color(0xFF6A6F7A), c + Offset(0f, -r * .58f), c + Offset(0f, -r * .8f), r * .06f)
            for (k in 0 until 3) { val p = c + Offset(-r * .4f + k * r * .4f, 0f); drawCircle(Color(0xFF6A6F7A), r * .14f, p); drawCircle(Color(0xFF8ED0FF), r * .09f, p) } }
        16 -> { val p = Path().apply { moveTo(c.x - r * .85f, c.y + r * .5f); quadraticTo(c.x - r * .7f, c.y - r * .55f, c.x + r * .1f, c.y - r * .65f); quadraticTo(c.x + r * .8f, c.y - r * .65f, c.x + r * .7f, c.y - r * .05f); quadraticTo(c.x + r * .55f, c.y + r * .25f, c.x + r * .2f, c.y + r * .05f); quadraticTo(c.x + r * .35f, c.y - r * .3f, c.x, c.y - r * .2f); quadraticTo(c.x - r * .35f, c.y, c.x - r * .2f, c.y + r * .5f); close() }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFF6CCAF0), Color(0xFF1E6AB8)), c.y - r * .6f, c.y + r * .5f)); drawPath(p, Color.White, style = Stroke(r * .06f)); drawRect(Color(0xFF1E6AB8), c + Offset(-r * .85f, r * .45f), Size(r * 1.7f, r * .25f)) }
        else -> { mdBall(Color(0xFF2A2E3A), c + Offset(0f, r * .1f), r * .62f); drawOval(Color.White, c + Offset(-r * .4f, -r * .15f), Size(r * .8f, r * .85f)); mdEyes(c + Offset(0f, -r * .15f), r * .7f); drawPath(Path().apply { moveTo(c.x - r * .1f, c.y); lineTo(c.x + r * .1f, c.y); lineTo(c.x, c.y + r * .14f); close() }, Color(0xFFF7931E))
            for (s in listOf(-1f, 1f)) drawOval(Color(0xFFF7931E), c + Offset(s * r * .25f - r * .15f, r * .66f), Size(r * .3f, r * .14f)) }
    }
}

private fun DrawScope.mdSky(pic: Int, c: Offset, r: Float) {
    when (pic) {
        0 -> { for (i in 0 until 12) { val a = i * 2 * MdPi / 12; drawLine(Color(0xFFFFB020), c + Offset(cos(a), sin(a)) * (r * .55f), c + Offset(cos(a), sin(a)) * (r * (if (i % 2 == 0) .9f else .75f)), r * .1f, StrokeCap.Round) }; mdBall(Color(0xFFFFD23F), c, r * .5f) }
        1 -> { drawPath(Path().apply { addOval(Rect(c, r * .7f)) }.let { a -> Path().apply { op(a, Path().apply { addOval(Rect(c + Offset(r * .35f, -r * .2f), r * .6f)) }, PathOperation.Difference) } }, Brush.verticalGradient(listOf(Color(0xFFFFF4B0), Color(0xFFF2C94A)), c.y - r * .7f, c.y + r * .7f)); drawCircle(Color(0xFFE0B030), r * .08f, c + Offset(-r * .35f, r * .2f)) }
        2 -> { drawPath(mdStar(c + Offset(0f, r * .06f), r * .85f, r * .38f), Brush.verticalGradient(listOf(Color(0xFFFFE66B), Color(0xFFF2A51F)), c.y - r * .8f, c.y + r * .8f)); mdShine(c, r * .4f) }
        3 -> { drawArc(Color(0xFFE6C48A), 180f, 180f, false, c - Offset(r * .9f, r * .28f), Size(r * 1.8f, r * .56f), style = Stroke(r * .1f)); mdBall(Color(0xFFE07A3A), c, r * .5f); drawLine(Color(0xFFB0502A).copy(alpha = .5f), c + Offset(-r * .45f, r * .1f), c + Offset(r * .45f, -r * .05f), r * .06f); drawArc(Color(0xFFF2D49A), 0f, 180f, false, c - Offset(r * .9f, r * .28f), Size(r * 1.8f, r * .56f), style = Stroke(r * .1f)) }
        4 -> { drawPath(Path().apply { moveTo(c.x - r * .15f, c.y + r * .45f); lineTo(c.x, c.y + r * .9f); lineTo(c.x + r * .15f, c.y + r * .45f); close() }, Color(0xFFFF8A3A)); for (s in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(c.x + s * r * .2f, c.y + r * .1f); lineTo(c.x + s * r * .5f, c.y + r * .55f); lineTo(c.x + s * r * .2f, c.y + r * .45f); close() }, Color(0xFFD8322E))
            mdPath(Color(0xFFEEF2F8), c.y - r * .8f, c.y + r * .5f) { moveTo(c.x, c.y - r * .85f); quadraticTo(c.x + r * .35f, c.y - r * .4f, c.x + r * .25f, c.y + r * .5f); lineTo(c.x - r * .25f, c.y + r * .5f); quadraticTo(c.x - r * .35f, c.y - r * .4f, c.x, c.y - r * .85f); close() }
            drawPath(Path().apply { moveTo(c.x, c.y - r * .85f); quadraticTo(c.x + r * .2f, c.y - r * .6f, c.x + r * .26f, c.y - r * .45f); lineTo(c.x - r * .26f, c.y - r * .45f); quadraticTo(c.x - r * .2f, c.y - r * .6f, c.x, c.y - r * .85f); close() }, Color(0xFFD8322E)); drawCircle(Color(0xFF4A90D9), r * .13f, c + Offset(0f, -r * .1f)); drawCircle(Color.White, r * .13f, c + Offset(0f, -r * .1f), style = Stroke(r * .04f)) }
        5 -> { drawPuffCloud(c + Offset(0f, r * .1f), r * .42f, Color.White); drawPuffCloud(c + Offset(0f, r * .1f), r * .42f, Color(0xFFE8F0FA).copy(alpha = .4f)) }
        6 -> { val cols = listOf(Color(0xFFE5483A), Color(0xFFF7931E), Color(0xFFFFD23F), Color(0xFF4CB35A), Color(0xFF3F7FD0), Color(0xFF8E4FC0)); cols.forEachIndexed { i, col -> val rr = r * (.85f - i * .1f); drawArc(col, 180f, 180f, false, c + Offset(-rr, -rr + r * .35f), Size(rr * 2, rr * 2), style = Stroke(r * .1f)) }
            drawPuffCloud(c + Offset(-r * .62f, r * .35f), r * .16f, Color.White); drawPuffCloud(c + Offset(r * .62f, r * .35f), r * .16f, Color.White) }
        7 -> { drawPath(Path().apply { moveTo(c.x + r * .3f, c.y - r * .5f); lineTo(c.x - r * .85f, c.y + r * .7f); lineTo(c.x + r * .5f, c.y - r * .15f); close() }, Brush.linearGradient(listOf(Color(0xFF8ED0FF).copy(alpha = .1f), Color(0xFFBFE6FF)), c + Offset(-r * .8f, r * .7f), c + Offset(r * .4f, -r * .3f))); mdBall(Color(0xFFBFE6FF), c + Offset(r * .42f, -r * .38f), r * .3f) }
        8 -> drawPath(Path().apply { moveTo(c.x + r * .2f, c.y - r * .85f); lineTo(c.x - r * .5f, c.y + r * .1f); lineTo(c.x - r * .02f, c.y + r * .1f); lineTo(c.x - r * .22f, c.y + r * .85f); lineTo(c.x + r * .52f, c.y - r * .15f); lineTo(c.x + r * .05f, c.y - r * .15f); close() }, Brush.verticalGradient(listOf(Color(0xFFFFF08A), Color(0xFFF2A51F)), c.y - r * .8f, c.y + r * .8f))
        9 -> { drawLine(Color(0xFF5A4030), c + Offset(0f, -r * .2f), c + Offset(0f, r * .6f), r * .07f); drawArc(Color(0xFF5A4030), 0f, 180f, false, c + Offset(-r * .2f, r * .45f), Size(r * .2f, r * .3f), style = Stroke(r * .07f, cap = StrokeCap.Round))
            mdPath(Color(0xFFE5483A), c.y - r * .8f, c.y) { moveTo(c.x - r * .85f, c.y - r * .05f); quadraticTo(c.x - r * .8f, c.y - r * .85f, c.x, c.y - r * .85f); quadraticTo(c.x + r * .8f, c.y - r * .85f, c.x + r * .85f, c.y - r * .05f); for (k in 0 until 4) { val x1 = c.x + r * .85f - (k + 1) * r * .425f; quadraticTo(x1 + r * .21f, c.y - r * .25f, x1, c.y - r * .05f) }; close() } }
        10 -> { drawPath(Path().apply { moveTo(c.x, c.y + r * .3f); quadraticTo(c.x - r * .3f, c.y + r * .6f, c.x + r * .1f, c.y + r * .7f); quadraticTo(c.x + r * .4f, c.y + r * .8f, c.x + r * .2f, c.y + r * .95f) }, Color(0xFF6B4423), style = Stroke(r * .04f))
            for ((k, col) in listOf(Color(0xFFE5483A), Color(0xFFFFD23F), Color(0xFF3F7FD0), Color(0xFF4CB35A)).withIndex()) { val q = listOf(Offset(0f, -.85f), Offset(.55f, -.25f), Offset(0f, .3f), Offset(-.55f, -.25f)); drawPath(Path().apply { moveTo(c.x, c.y - r * .25f); val a = q[k]; val b = q[(k + 1) % 4]; lineTo(c.x + a.x * r, c.y + a.y * r); lineTo(c.x + b.x * r, c.y + b.y * r); close() }, col) } }
        11 -> { drawPath(Path().apply { moveTo(c.x, c.y + r * .35f); quadraticTo(c.x + r * .15f, c.y + r * .6f, c.x - r * .05f, c.y + r * .9f) }, Color(0xFF6A6F7A), style = Stroke(r * .04f)); drawOval(SafeBrush.radialGradient(listOf(Color(0xFFFF7A6A), Color(0xFFE5243B), Color(0xFF9A1020)), c - Offset(r * .2f, r * .45f), r * 1f), c + Offset(-r * .48f, -r * .8f), Size(r * .96f, r * 1.15f)); drawPath(Path().apply { moveTo(c.x - r * .08f, c.y + r * .42f); lineTo(c.x + r * .08f, c.y + r * .42f); lineTo(c.x, c.y + r * .3f); close() }, Color(0xFF9A1020)); mdShine(c - Offset(0f, r * .3f), r * .45f) }
        12 -> { val g = Color(0xFFEEF2F8); mdPath(Color(0xFFEEF2F8), c.y - r * .8f, c.y + r * .8f) { addRoundRect(androidx.compose.ui.geometry.RoundRect(c.x - r * .12f, c.y - r * .85f, c.x + r * .12f, c.y + r * .7f, CornerRadius(r * .12f))) }
            for (s in listOf(-1f, 1f)) { drawPath(Path().apply { moveTo(c.x, c.y - r * .25f); lineTo(c.x + s * r * .9f, c.y + r * .15f); lineTo(c.x + s * r * .9f, c.y + r * .3f); lineTo(c.x, c.y + r * .1f); close() }, g.lit(-.1f)); drawPath(Path().apply { moveTo(c.x, c.y + r * .45f); lineTo(c.x + s * r * .35f, c.y + r * .68f); lineTo(c.x, c.y + r * .62f); close() }, g.lit(-.1f)) }
            drawRoundRect(Color(0xFF3F7FD0), c + Offset(-r * .07f, -r * .7f), Size(r * .14f, r * .25f), CornerRadius(r * .07f)) }
        13 -> { drawPath(Path().apply { moveTo(c.x + r * .4f, c.y + r * .05f); lineTo(c.x + r * .85f, c.y - r * .15f); lineTo(c.x + r * .45f, c.y + r * .35f); close() }, Color(0xFF2E6AC0)); mdBall(Color(0xFF4A90E2), c + Offset(-r * .05f, r * .1f), r * .55f); drawOval(Color(0xFFDDEBFF), c + Offset(-r * .45f, r * .05f), Size(r * .6f, r * .45f))
            drawArc(Color(0xFF2E6AC0), 200f, 140f, true, c + Offset(-r * .1f, -r * .15f), Size(r * .6f, r * .55f)); drawCircle(Color.White, r * .12f, c + Offset(-r * .2f, -r * .15f)); drawCircle(Color.Black, r * .06f, c + Offset(-r * .23f, -r * .15f)); drawPath(Path().apply { moveTo(c.x - r * .6f, c.y - r * .05f); lineTo(c.x - r * .85f, c.y + r * .02f); lineTo(c.x - r * .58f, c.y + r * .1f); close() }, Color(0xFFF7931E)) }
        14 -> { val col = Color(0xFF7FC8F0); for (i in 0 until 6) { val a = i * MdPi / 3; val e = c + Offset(cos(a), sin(a)) * (r * .8f); drawLine(col, c, e, r * .09f, StrokeCap.Round)
                for (s in listOf(-1f, 1f)) { val m = c + Offset(cos(a), sin(a)) * (r * .5f); drawLine(col, m, m + Offset(cos(a + s * .7f), sin(a + s * .7f)) * (r * .25f), r * .07f, StrokeCap.Round) } }; drawCircle(Color.White, r * .12f, c) }
        15 -> { val p = Path().apply { moveTo(c.x, c.y - r * .85f); quadraticTo(c.x + r * .55f, c.y - r * .05f, c.x + r * .5f, c.y + r * .3f); quadraticTo(c.x + r * .45f, c.y + r * .78f, c.x, c.y + r * .78f); quadraticTo(c.x - r * .45f, c.y + r * .78f, c.x - r * .5f, c.y + r * .3f); quadraticTo(c.x - r * .55f, c.y - r * .05f, c.x, c.y - r * .85f); close() }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFF8ED0FF), Color(0xFF2E7AD0)), c.y - r * .8f, c.y + r * .8f)); mdShine(c + Offset(0f, r * .4f), r * .5f) }
        16 -> { drawPath(Path().apply { moveTo(c.x - r * .3f, c.y + r * .2f); lineTo(c.x - r * .5f, c.y + r * .85f); lineTo(c.x + r * .5f, c.y + r * .85f); lineTo(c.x + r * .3f, c.y + r * .2f); close() }, Color(0xFFFFF4A0).copy(alpha = .45f)); drawArc(Brush.verticalGradient(listOf(Color(0xFFDFF6FF), Color(0xFF8ED0FF)), c.y - r * .5f, c.y), 180f, 180f, true, c + Offset(-r * .35f, -r * .5f), Size(r * .7f, r * .75f))
            drawOval(Brush.verticalGradient(listOf(Color(0xFFC8D0DC), Color(0xFF6A7488)), c.y - r * .15f, c.y + r * .3f), c + Offset(-r * .85f, -r * .15f), Size(r * 1.7f, r * .45f)); for (k in 0 until 5) drawCircle(listOf(Color(0xFFFFD23F), Color(0xFF4CB35A), Color(0xFFE5483A))[k % 3], r * .06f, c + Offset(-r * .56f + k * r * .28f, r * .08f)) }
        else -> { val bal = Rect(c + Offset(-r * .6f, -r * .85f), Size(r * 1.2f, r * 1.15f)); val outline = Path().apply { addOval(bal) }
            clipPath(outline) { for (k in 0 until 6) drawRect(if (k % 2 == 0) Color(0xFFE5483A) else Color(0xFFFFD23F), Offset(bal.left + k * bal.width / 6, bal.top), Size(bal.width / 6 + 1f, bal.height)); drawRect(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .3f), Color.Black.copy(alpha = .25f)), bal.center - Offset(r * .25f, r * .3f), r), bal.topLeft, bal.size) }
            for (s in listOf(-1f, 1f)) drawLine(Color(0xFF6B4423), c + Offset(s * r * .4f, r * .2f), c + Offset(s * r * .2f, r * .55f), r * .03f); drawRoundRect(Color(0xFF9A5A2E), c + Offset(-r * .22f, r * .55f), Size(r * .44f, r * .3f), CornerRadius(r * .05f)) }
    }
}

/** The back of a card: each deck has its own pattern, so a board looks of a piece. */
internal fun DrawScope.drawMemoryDuelBack(deck: Int, r: Rect, rad: Float) {
    val base = listOf(Color(0xFFC0392B), Color(0xFF1F4E8C), Color(0xFF5B3A8E))[deck]
    drawRoundRect(Brush.verticalGradient(listOf(base.lit(.15f), base.lit(-.15f)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(rad))
    val inner = Rect(r.left + r.width * .08f, r.top + r.width * .08f, r.right - r.width * .08f, r.bottom - r.width * .08f)
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(inner, CornerRadius(rad * .6f))) }) {
        val u = inner.width / 5f
        when (deck) {
            0 -> { var x = inner.left; var i = 0; while (x < inner.right) { if (i % 2 == 0) drawRect(Color.White.copy(alpha = .22f), Offset(x, inner.top), Size(u / 2, inner.height)); x += u / 2; i++ }
                var y = inner.top; i = 0; while (y < inner.bottom) { if (i % 2 == 0) drawRect(Color.White.copy(alpha = .22f), Offset(inner.left, y), Size(inner.width, u / 2)); y += u / 2; i++ } }
            1 -> { var y = inner.top + u * .4f; var row = 0; while (y < inner.bottom + u) { var x = inner.left - u + (row % 2) * u * .5f; while (x < inner.right + u) { drawArc(Color.White.copy(alpha = .3f), 180f, 180f, false, Offset(x, y - u * .3f), Size(u, u * .6f), style = Stroke(u * .1f)); x += u }; y += u * .45f; row++ } }
            else -> { for (i in 0 until 26) { val p = Offset(inner.left + inner.width * scatter(i, 41), inner.top + inner.height * scatter(i, 42)); drawPath(mdStar(p, u * (.12f + .14f * scatter(i, 43)), u * .05f), Color(0xFFFFE9A0).copy(alpha = .75f)) }
                drawArc(Color(0xFFFFE9A0).copy(alpha = .8f), 30f, 200f, false, inner.center - Offset(u * .8f, u * .8f), Size(u * 1.6f, u * 1.6f), style = Stroke(u * .25f)) }
        }
    }
    drawRoundRect(Color(0xFFFFF2D6), inner.topLeft, inner.size, CornerRadius(rad * .6f), style = Stroke(r.width * .035f))
    drawRoundRect(Color.White.copy(alpha = .25f), r.topLeft, Size(r.width, r.height * .45f), CornerRadius(rad))
}
