package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The jigsaw pictures, drawn in code on a 133 × 100 sheet (four by three). [t] is time in seconds, so a finished
 * picture can come alive: the sun turns, clouds drift, water ripples and the animals cheer.
 */

private class JigsawPen(val d: DrawScope, val u: Float) {
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    fun s(w: Float, h: Float) = Size(w * u, h * u)
}

private fun DrawScope.jigsawSky(top: Color, low: Color, until: Float = 1f) = drawRect(Brush.verticalGradient(listOf(top, low), 0f, size.height * until))

private fun DrawScope.jigsawSun(c: Offset, r: Float, t: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x66FFF3B0), Color.Transparent), c, r * 2.4f), r * 2.4f, c)
    rotate(t * 20f, c) { for (k in 0 until 12) { val a = k * 30f * PI.toFloat() / 180f; drawLine(Color(0xFFFFC93C), c + Offset(cos(a) * r * 1.25f, sin(a) * r * 1.25f), c + Offset(cos(a) * r * 1.65f, sin(a) * r * 1.65f), r * .16f, StrokeCap.Round) } }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4A8), Color(0xFFFFD23F), Color(0xFFFFA92E)), c - Offset(r * .3f, r * .3f), r * 1.3f), r, c)
}

private fun DrawScope.jigsawHill(top: Float, dip: Float, phase: Float, color: Color) {
    val w = size.width; val h = size.height
    val p = Path().apply { moveTo(0f, h); lineTo(0f, h * top)
        for (k in 0..24) { val x = w * k / 24f; lineTo(x, h * (top - dip * sin(k / 24f * PI.toFloat() * 1.4f + phase))) }
        lineTo(w, h); close() }
    drawPath(p, Brush.verticalGradient(listOf(lerp(color, Color.White, .18f), color, lerp(color, Color.Black, .12f)), h * (top - dip), h))
}

private fun DrawScope.jigsawTree(base: Offset, h: Float, leaf: Color = Color(0xFF4CB35A)) {
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFA0703F), Color(0xFF6E4524)), base.x - h * .07f, base.x + h * .07f), base - Offset(h * .07f, h * .5f), Size(h * .14f, h * .5f), CornerRadius(h * .04f))
    for ((x, y, r) in listOf(Triple(-.18f, -.62f, .24f), Triple(.18f, -.62f, .24f), Triple(0f, -.8f, .28f), Triple(0f, -.55f, .22f)))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(leaf, Color.White, .3f), leaf, lerp(leaf, Color.Black, .25f)), base + Offset((x - .1f) * h, (y - .1f) * h), r * h * 1.3f), r * h, base + Offset(x * h, y * h))
    for (k in 0 until 4) drawCircle(Color(0xFFFF5A6E), h * .035f, base + Offset((k - 1.5f) * h * .14f, -h * (.6f + .1f * (k % 2))))
}

private fun DrawScope.jigsawFlower(c: Offset, r: Float, petal: Color) {
    drawLine(Color(0xFF3E9A48), c, c + Offset(0f, r * 3f), r * .3f, StrokeCap.Round)
    for (k in 0 until 5) { val a = (k * 72f - 90f) * PI.toFloat() / 180f; drawCircle(petal, r * .62f, c + Offset(cos(a) * r * .7f, sin(a) * r * .7f)) }
    drawCircle(Color(0xFFFFD84A), r * .5f, c)
}

private fun DrawScope.jigsawFish(c: Offset, r: Float, body: Color, stripe: Color, flip: Boolean, t: Float) {
    val dir = if (flip) -1f else 1f; val wag = sin(t * 6f) * .15f
    val tail = Path().apply { moveTo(c.x - dir * r * .8f, c.y); lineTo(c.x - dir * r * (1.5f), c.y - r * (.55f + wag)); lineTo(c.x - dir * r * 1.5f, c.y + r * (.55f - wag)); close() }
    drawPath(tail, lerp(body, Color.Black, .1f))
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(body, Color.White, .4f), body, lerp(body, Color.Black, .2f)), c - Offset(r * .3f, r * .3f), r * 1.3f), c - Offset(r, r * .62f), Size(r * 2, r * 1.24f))
    drawOval(stripe.copy(alpha = .9f), c + Offset(-r * .13f - dir * r * .12f, -r * .56f), Size(r * .26f, r * 1.12f))
    drawCircle(Color.White, r * .2f, c + Offset(dir * r * .5f, -r * .12f)); drawCircle(Color(0xFF2A1830), r * .11f, c + Offset(dir * r * .54f, -r * .12f))
}

private fun DrawScope.jigsawBubbles(x: Float, y: Float, u: Float, t: Float) {
    for (k in 0 until 5) { val yy = y - ((t * 12f + k * 9f) % 45f) * u; drawCircle(Color.White.copy(alpha = .55f), (1.2f + k % 3) * u, Offset(x + sin(t * 2 + k) * 2 * u + k * 1.5f * u, yy), style = Stroke(u * .45f)) }
}

private fun DrawScope.jigsawCloud(c: Offset, r: Float, t: Float) = drawPuffCloud(c + Offset(sin(t * .4f) * r * .6f, 0f), r, Color.White.copy(alpha = .92f))

/** One of the ten pictures. [cheer] makes the animals cheer. */
internal fun DrawScope.drawJigsawPicture(pic: Int, t: Float = 0f, cheer: Boolean = false) {
    val u = size.height / 100f; val w = size.width; val h = size.height; val pen = JigsawPen(this, u)
    val pose = if (cheer) 1 else 0
    fun hop(k: Int) = if (cheer) -kotlin.math.abs(sin(t * 6f + k)) * 4f * u else 0f
    clipRect(0f, 0f, w, h) {
        when (pic.mod(10)) {
            0 -> { // The farm.
                jigsawSky(Color(0xFF7FCBF2), Color(0xFFDDF3FB)); jigsawSun(pen.p(112f, 18f), 9f * u, t); jigsawCloud(pen.p(30f, 16f), 7f * u, t); jigsawCloud(pen.p(78f, 10f), 5f * u, t + 3f)
                jigsawHill(.62f, .06f, 0f, Color(0xFF9ED67A)); jigsawHill(.74f, .04f, 2f, Color(0xFF6DBE5C))
                // The barn.
                val b = pen.p(10f, 36f); val bw = 36f * u; val bh = 34f * u
                drawRect(Brush.horizontalGradient(listOf(Color(0xFFE0483E), Color(0xFFB02E2A)), b.x, b.x + bw), b + Offset(0f, bh * .3f), Size(bw, bh * .7f))
                drawPath(Path().apply { moveTo(b.x - bw * .08f, b.y + bh * .32f); lineTo(b.x + bw / 2, b.y - bh * .1f); lineTo(b.x + bw * 1.08f, b.y + bh * .32f); close() }, Color(0xFF8E2A2A))
                drawRect(Color.White, b + Offset(bw * .33f, bh * .55f), Size(bw * .34f, bh * .45f)); drawRect(Color(0xFFB02E2A), b + Offset(bw * .37f, bh * .6f), Size(bw * .26f, bh * .4f))
                drawLine(Color.White, b + Offset(bw * .37f, bh * .6f), b + Offset(bw * .63f, bh), u * 1.2f); drawLine(Color.White, b + Offset(bw * .63f, bh * .6f), b + Offset(bw * .37f, bh), u * 1.2f)
                drawCircle(Color.White, bw * .09f, b + Offset(bw * .5f, bh * .3f)); drawCircle(Color(0xFFFFD84A), bw * .065f, b + Offset(bw * .5f, bh * .3f))
                // The fence.
                for (k in 0 until 12) drawRoundRect(Color(0xFFFFF4E0), pen.p(52f + k * 7f, 64f), pen.s(3f, 13f), CornerRadius(u))
                drawRect(Color(0xFFF2E2C4), pen.p(50f, 67f), pen.s(84f, 2.2f)); drawRect(Color(0xFFF2E2C4), pen.p(50f, 73f), pen.s(84f, 2.2f))
                drawTotAnimal(2, pen.p(76f, 66f + hop(0) / u), 30f * u, pose); drawTotAnimal(3, pen.p(106f, 76f + hop(1) / u), 22f * u, pose); drawTotAnimal(15, pen.p(56f, 88f + hop(2) / u), 12f * u, pose)
                for ((x, c) in listOf(8f to Color(0xFFFF7EC4), 22f to Color(0xFFFFFFFF), 124f to Color(0xFFFF9A3C), 38f to Color(0xFF8E5CE6))) jigsawFlower(pen.p(x, 86f), 2.4f * u, c)
            }
            1 -> { // Under the sea.
                jigsawSky(Color(0xFF4FD0E6), Color(0xFF1C5FA8))
                for (k in 0 until 5) { val x = (15f + k * 28f) * u; drawPath(Path().apply { moveTo(x, 0f); lineTo(x + 10 * u, 0f); lineTo(x - 6 * u, h); lineTo(x - 18 * u, h); close() }, Color.White.copy(alpha = .07f)) }
                jigsawHill(.86f, .03f, 1f, Color(0xFFF2D58A))
                for ((x, c) in listOf(16f to Color(0xFFFF7E9A), 110f to Color(0xFFFF9A3C))) { val base = pen.p(x, 88f)
                    for (k in -2..2) drawLine(c, base, base + Offset(k * 5f * u, -(14f + (2 - kotlin.math.abs(k)) * 5f) * u), 3.2f * u, StrokeCap.Round)
                    for (k in -2..2) drawCircle(lerp(c, Color.White, .3f), 2.4f * u, base + Offset(k * 5f * u, -(14f + (2 - kotlin.math.abs(k)) * 5f) * u)) }
                for (x in listOf(36f, 42f, 95f)) { val p = Path().apply { moveTo(x * u, h); var y = 88f; while (y > 50f) { quadraticTo((x + 4 * sin(t + y)) * u, (y - 4) * u, x * u, (y - 8) * u); y -= 8 } }
                    drawPath(p, Color(0xFF2FA85A), style = Stroke(2.2f * u, cap = StrokeCap.Round)) }
                drawPath(Path().apply { val c = pen.p(70f, 90f); for (k in 0 until 10) { val a = (k * 36f - 90f) * PI.toFloat() / 180f; val d = (if (k % 2 == 0) 6f else 2.6f) * u; val q = c + Offset(cos(a) * d, sin(a) * d); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }, Color(0xFFFF8A3A))
                jigsawFish(pen.p(36f + sin(t * .5f) * 4f, 30f), 9f * u, Color(0xFFFFB23D), Color.White, false, t)
                jigsawFish(pen.p(96f - sin(t * .5f) * 4f, 44f), 8f * u, Color(0xFFFF6FA3), Color(0xFFFFE14D), true, t + 1f)
                jigsawFish(pen.p(66f, 64f), 6f * u, Color(0xFF8E7CF0), Color(0xFF5CE0D0), false, t + 2f)
                jigsawFish(pen.p(116f, 20f), 5f * u, Color(0xFF5CE07A), Color.White, true, t + 3f)
                jigsawBubbles(22f * u, 80f * u, u, t); jigsawBubbles(104f * u, 70f * u, u, t + 2f)
            }
            2 -> { // Space.
                jigsawSky(Color(0xFF1A1446), Color(0xFF3A2A7A))
                val r = kotlin.random.Random(4); repeat(60) { val sp = Offset(r.nextFloat() * w, r.nextFloat() * h); drawCircle(Color.White.copy(alpha = .4f + .6f * ((sin(t * 3 + it) + 1) / 2)), (.3f + r.nextFloat() * .6f) * u, sp) }
                val pl = pen.p(30f, 30f); drawOval(Color(0xFFFFC27A), pl - Offset(26f * u, 4f * u), pen.s(52f, 8f), style = Stroke(2.2f * u))
                drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF9AC8), Color(0xFFD9488A), Color(0xFF7A2A6A)), pl - Offset(5 * u, 5 * u), 22f * u), 15f * u, pl)
                drawArc(Color(0xFFFFC27A), 0f, 180f, false, pl - Offset(26f * u, 4f * u), pen.s(52f, 8f), style = Stroke(2.2f * u))
                val mo = pen.p(112f, 76f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF7D6), Color(0xFFE8D58A)), mo - Offset(3 * u, 3 * u), 14f * u), 10f * u, mo)
                for ((x, y, rr) in listOf(Triple(108f, 72f, 1.8f), Triple(116f, 80f, 1.2f), Triple(113f, 70f, 1f))) drawCircle(Color(0xFFD6BE70), rr * u, pen.p(x, y))
                drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF8FE1FF), Color(0xFF2F7FD0)), pen.p(104f, 18f), 8f * u), 6f * u, pen.p(106f, 20f))
                // The rocket, flying up and to the right.
                rotate(32f, pen.p(68f, 56f)) {
                    val c = pen.p(68f, 56f + sin(t * 2f))
                    val fl = 1f + .2f * sin(t * 20f)
                    drawPath(Path().apply { moveTo(c.x - 5 * u, c.y + 18 * u); quadraticTo(c.x, c.y + (30 * fl) * u, c.x + 5 * u, c.y + 18 * u); close() }, Color(0xFFFFB23D))
                    drawPath(Path().apply { moveTo(c.x - 3 * u, c.y + 18 * u); quadraticTo(c.x, c.y + (25 * fl) * u, c.x + 3 * u, c.y + 18 * u); close() }, Color(0xFFFFF08A))
                    for (sd in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(c.x + sd * 6 * u, c.y + 6 * u); lineTo(c.x + sd * 13 * u, c.y + 20 * u); lineTo(c.x + sd * 6 * u, c.y + 17 * u); close() }, Color(0xFFE0483E))
                    drawPath(Path().apply { moveTo(c.x, c.y - 22 * u); cubicTo(c.x + 10 * u, c.y - 12 * u, c.x + 8 * u, c.y + 10 * u, c.x + 7 * u, c.y + 19 * u); lineTo(c.x - 7 * u, c.y + 19 * u); cubicTo(c.x - 8 * u, c.y + 10 * u, c.x - 10 * u, c.y - 12 * u, c.x, c.y - 22 * u); close() },
                        Brush.horizontalGradient(listOf(Color.White, Color(0xFFC9D3E6)), c.x - 8 * u, c.x + 8 * u))
                    drawPath(Path().apply { moveTo(c.x, c.y - 22 * u); cubicTo(c.x + 6 * u, c.y - 17 * u, c.x + 8 * u, c.y - 13 * u, c.x + 8.5f * u, c.y - 10 * u); lineTo(c.x - 8.5f * u, c.y - 10 * u); cubicTo(c.x - 8 * u, c.y - 13 * u, c.x - 6 * u, c.y - 17 * u, c.x, c.y - 22 * u); close() }, Color(0xFFE0483E))
                    drawCircle(Color(0xFF3A7BEA), 4.2f * u, c + Offset(0f, -2 * u)); drawCircle(Color(0xFF9EE0FF), 3f * u, c + Offset(0f, -2 * u)); drawCircle(Color.White, 1f * u, c + Offset(-1.2f * u, -3.2f * u))
                }
            }
            3 -> { // The garden.
                jigsawSky(Color(0xFF9EDCF7), Color(0xFFF2FBFF)); jigsawSun(pen.p(20f, 16f), 8f * u, t); jigsawCloud(pen.p(80f, 14f), 6f * u, t)
                jigsawHill(.58f, .03f, 1f, Color(0xFF3E9A48))
                for (k in 0 until 16) drawRoundRect(Color(0xFFFFFAF0), pen.p(2f + k * 8.4f, 50f), pen.s(4.6f, 16f), CornerRadius(2f * u))
                drawRect(Color(0xFFF0E6D2), pen.p(0f, 55f), pen.s(133f, 2f)); drawRect(Color(0xFF7CCB62), pen.p(0f, 64f), pen.s(133f, 36f))
                jigsawTree(pen.p(116f, 74f), 44f * u)
                for ((k, x) in listOf(8f, 20f, 32f, 92f, 104f, 60f, 74f).withIndex()) jigsawFlower(pen.p(x, 74f + (k % 2) * 8f), 3f * u, TotRainbow[k % TotRainbow.size])
                drawTotAnimal(10, pen.p(54f, 76f + hop(0) / u), 30f * u, pose)
                for ((x, y, c) in listOf(Triple(30f, 40f, Color(0xFFFF7EC4)), Triple(86f, 34f, Color(0xFF8E5CE6)))) { val f = sin(t * 9f + x) * .5f + .5f; val bc = pen.p(x + sin(t + x) * 3f, y + cos(t * 1.3f) * 2f)
                    for (sd in listOf(-1f, 1f)) drawOval(c, bc + Offset(if (sd < 0) -5f * u * (.5f + .5f * f) else 0f, -3.5f * u), pen.s(5f * (.5f + .5f * f), 7f)); drawOval(Color(0xFF3A2A2A), bc - Offset(.8f * u, 3f * u), pen.s(1.6f, 6f)) }
            }
            4 -> { // The train.
                jigsawSky(Color(0xFF8ED3F5), Color(0xFFE8F7FD)); jigsawCloud(pen.p(24f, 14f), 6f * u, t); jigsawCloud(pen.p(100f, 20f), 7f * u, t + 2f)
                drawPath(Path().apply { moveTo(40f * u, 62f * u); lineTo(70f * u, 22f * u); lineTo(100f * u, 62f * u); close() }, Brush.verticalGradient(listOf(Color(0xFFB9A7E8), Color(0xFF8A78C8)), 22f * u, 62f * u))
                drawPath(Path().apply { moveTo(62f * u, 32f * u); lineTo(70f * u, 22f * u); lineTo(78f * u, 32f * u); lineTo(73f * u, 30f * u); lineTo(70f * u, 33f * u); lineTo(66f * u, 30f * u); close() }, Color.White)
                jigsawHill(.62f, .05f, .5f, Color(0xFF8FD16E)); jigsawHill(.82f, .02f, 2f, Color(0xFF5FB75A))
                drawRect(Color(0xFF8A5A3A), pen.p(0f, 79f), pen.s(133f, 2.4f)); for (k in 0 until 20) drawRect(Color(0xFF6E4524), pen.p(k * 7f, 80f), pen.s(3.5f, 4f))
                val roll = if (cheer) (t * 8f) % 133f else 0f
                translate(roll * u) {
                    val cars = listOf(Color(0xFFFFB23D), Color(0xFF5CC8FF), Color(0xFF8E5CE6))
                    for ((k, cc) in cars.withIndex()) { val x = 10f + k * 30f; drawRoundRect(cc, pen.p(x, 58f), pen.s(26f, 17f), CornerRadius(3f * u)); drawRoundRect(Color.White.copy(alpha = .85f), pen.p(x + 3f, 61f), pen.s(20f, 7f), CornerRadius(2f * u))
                        drawTotAnimal(listOf(0, 1, 5)[k], pen.p(x + 13f, 63f + hop(k) / u), 10f * u, pose); drawRoundRect(lerp(cc, Color.Black, .15f), pen.p(x, 68f), pen.s(26f, 7f), CornerRadius(2f * u)) }
                    val e = 100f; drawRoundRect(Color(0xFFE0483E), pen.p(e, 54f), pen.s(14f, 21f), CornerRadius(2f * u)); drawRoundRect(Color(0xFF3A7BEA), pen.p(e + 10f, 60f), pen.s(20f, 15f), CornerRadius(5f * u))
                    drawRect(Color(0xFF3A3340), pen.p(e + 22f, 50f), pen.s(5f, 10f)); drawRoundRect(Color(0xFF9EE0FF), pen.p(e + 3f, 57f), pen.s(8f, 7f), CornerRadius(u))
                    for (k in 0 until 3) { val pf = ((t * .8f + k * .33f) % 1f); drawCircle(Color.White.copy(alpha = .9f * (1f - pf)), (3f + pf * 6f) * u, pen.p(e + 24f - pf * 10f, 46f - pf * 26f)) }
                    for (x in listOf(16f, 30f, 46f, 60f, 76f, 90f, 106f, 124f)) { drawCircle(Color(0xFF3A3340), 3.6f * u, pen.p(x, 77f)); drawCircle(Color(0xFFBFC6D2), 1.4f * u, pen.p(x, 77f)) }
                }
            }
            5 -> { // The jungle.
                jigsawSky(Color(0xFFBDF0C9), Color(0xFF7ED39A))
                for ((x, y, r) in listOf(Triple(10f, 20f, 22f), Triple(40f, 8f, 20f), Triple(90f, 12f, 24f), Triple(124f, 26f, 22f))) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF5CC86A), Color(0xFF2F8A45)), pen.p(x, y), r * u), r * u, pen.p(x, y))
                drawPath(Path().apply { moveTo(0f, 74f * u); quadraticTo(60f * u, 66f * u, 133f * u, 80f * u); lineTo(133f * u, 92f * u); quadraticTo(70f * u, 80f * u, 0f, 88f * u); close() }, Brush.verticalGradient(listOf(Color(0xFF6FD3F0), Color(0xFF3A9AD8)), 66f * u, 92f * u))
                for (k in 0 until 4) drawLine(Color.White.copy(alpha = .5f), pen.p(10f + k * 30f + (t * 5f) % 10f, 80f - k % 2 * 2f), pen.p(18f + k * 30f + (t * 5f) % 10f, 80f - k % 2 * 2f), .9f * u, StrokeCap.Round)
                drawRect(Color(0xFF7CC85A), pen.p(0f, 88f), pen.s(133f, 12f))
                drawLine(Color(0xFF8A5A3A), pen.p(80f, 0f), pen.p(80f, 30f), 1.2f * u); drawLine(Color(0xFF7A4A2A), pen.p(60f, 30f), pen.p(133f, 26f), 3.6f * u, StrokeCap.Round)
                for (k in 0 until 6) { val leaf = pen.p(14f + k * 22f, 46f + (k % 3) * 6f); rotate(k * 40f, leaf) { drawOval(Color(0xFF3FAE58), leaf - Offset(6f * u, 2.5f * u), pen.s(12f, 5f)) } }
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB9B0A8), Color(0xFF8A8078)), 62f * u, 76f * u), pen.p(14f, 62f), pen.s(34f, 14f), CornerRadius(7f * u))
                drawTotAnimal(7, pen.p(31f, 50f + hop(0) / u), 30f * u, pose)
                rotate(if (cheer) sin(t * 4f) * 10f else 6f, pen.p(100f, 28f)) { drawLine(Color(0xFFA0683F), pen.p(100f, 28f), pen.p(100f, 36f), 1.6f * u, StrokeCap.Round); drawTotAnimal(12, pen.p(100f, 48f), 24f * u, pose) }
                drawTotAnimal(4, pen.p(70f, 78f + sin(t * 2f) * .6f), 12f * u, pose)
            }
            6 -> { // The castle.
                jigsawSky(Color(0xFFFFC9E3), Color(0xFFFFF0D6))
                val rc = pen.p(66f, 96f); for ((k, c) in TotRainbow.withIndex()) drawArc(c.copy(alpha = .85f), 180f, 180f, false, rc - Offset((80f - k * 4.5f) * u, (80f - k * 4.5f) * u), pen.s((80f - k * 4.5f) * 2, (80f - k * 4.5f) * 2), style = Stroke(4.6f * u))
                jigsawCloud(pen.p(14f, 74f), 8f * u, t); jigsawCloud(pen.p(120f, 70f), 8f * u, t + 1f)
                jigsawHill(.82f, .05f, 1f, Color(0xFF7CCB62))
                val stone = Brush.horizontalGradient(listOf(Color(0xFFE8E0F2), Color(0xFFB8AECF)), 40f * u, 96f * u)
                for ((x, wd, top) in listOf(Triple(36f, 14f, 36f), Triple(83f, 14f, 36f), Triple(56f, 21f, 24f))) {
                    drawRect(stone, pen.p(x, top), pen.s(wd, 82f - top))
                    drawPath(Path().apply { moveTo((x - 2f) * u, top * u); lineTo((x + wd / 2) * u, (top - 16f) * u); lineTo((x + wd + 2f) * u, top * u); close() }, if (wd > 15f) Color(0xFFE0483E) else Color(0xFF8E5CE6))
                    val fx = (x + wd / 2) * u; val fy = (top - 16f) * u; drawLine(Color(0xFF5A4A6A), Offset(fx, fy), Offset(fx, fy - 7f * u), .6f * u)
                    drawPath(Path().apply { moveTo(fx, fy - 7f * u); quadraticTo(fx + 4f * u, fy - (6f + sin(t * 5f + x)) * u, fx + 7f * u, fy - 5.5f * u); lineTo(fx, fy - 4f * u); close() }, Color(0xFFFFD84A))
                    drawRoundRect(Color(0xFF5A4A8A), pen.p(x + wd / 2 - 2f, top + 10f), pen.s(4f, 6f), CornerRadius(2f * u))
                }
                drawRect(stone, pen.p(40f, 52f), pen.s(56f, 30f)); for (k in 0 until 7) drawRect(stone, pen.p(40f + k * 8.3f, 48f), pen.s(4.5f, 5f))
                drawPath(Path().apply { moveTo(61f * u, 82f * u); lineTo(61f * u, 70f * u); quadraticTo(68f * u, 62f * u, 75f * u, 70f * u); lineTo(75f * u, 82f * u); close() }, Color(0xFF8A5A3A))
                val bal = pen.p(18f + sin(t * .7f) * 3f, 30f - sin(t) * 2f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE07A), Color(0xFFFF9A3C)), bal - Offset(3 * u, 3 * u), 12f * u), 9f * u, bal)
                drawLine(Color(0xFF8A5A3A), bal + Offset(-4f * u, 8f * u), bal + Offset(-2f * u, 14f * u), .5f * u); drawLine(Color(0xFF8A5A3A), bal + Offset(4f * u, 8f * u), bal + Offset(2f * u, 14f * u), .5f * u)
                drawRoundRect(Color(0xFFA0683F), bal + Offset(-3f * u, 13.5f * u), pen.s(6f, 4f), CornerRadius(u))
            }
            7 -> { // The snow.
                jigsawSky(Color(0xFFBFE4F7), Color(0xFFF2FAFF))
                jigsawHill(.6f, .06f, 0f, Color(0xFFF4F8FF)); jigsawHill(.76f, .04f, 1.6f, Color(0xFFE6F0FB))
                for ((x, hh) in listOf(10f to 30f, 22f to 24f, 120f to 32f)) { val b = pen.p(x, 64f)
                    for (k in 0..2) drawPath(Path().apply { val y = b.y - (8f + k * 7f) * u * hh / 30f; moveTo(b.x - (10f - k * 2.5f) * u, y + 8f * u); lineTo(b.x, y - 6f * u); lineTo(b.x + (10f - k * 2.5f) * u, y + 8f * u); close() }, Color(0xFF3E8A5A))
                    drawCircle(Color.White, 2.4f * u, b - Offset(0f, (26f * hh / 30f) * u)) }
                val ig = pen.p(98f, 78f); drawArc(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFD6E6F6)), ig - Offset(6f * u, 10f * u), 26f * u), 180f, 180f, true, ig - Offset(18f * u, 18f * u), pen.s(36f, 36f))
                for (k in 1..3) drawArc(Color(0xFFB8CCE4), 180f, 180f, false, ig - Offset(18f * u * k / 3.5f, 18f * u * k / 3.5f), pen.s(36f * k / 3.5f, 36f * k / 3.5f), style = Stroke(.5f * u))
                drawArc(Color(0xFF6A88B0), 180f, 180f, true, ig - Offset(5f * u, 7f * u), pen.s(10f, 14f))
                val sm = pen.p(40f, 78f); drawCircle(Color.White, 9f * u, sm); drawCircle(Color.White, 6.5f * u, sm - Offset(0f, 13f * u)); drawCircle(Color(0xFF2A1830), .8f * u, sm - Offset(2f * u, 14f * u)); drawCircle(Color(0xFF2A1830), .8f * u, sm - Offset(-2f * u, 14f * u))
                drawPath(Path().apply { moveTo(sm.x, sm.y - 12.5f * u); lineTo(sm.x + 6f * u, sm.y - 11.6f * u); lineTo(sm.x, sm.y - 10.8f * u); close() }, Color(0xFFFF8A3A)); drawRect(Color(0xFFE0483E), sm - Offset(6f * u, 8.5f * u), pen.s(12f, 2.4f))
                drawTotAnimal(13, pen.p(66f, 82f + hop(0) / u), 22f * u, pose); drawTotAnimal(13, pen.p(78f, 88f + hop(1) / u), 13f * u, pose)
                val r = kotlin.random.Random(8); repeat(30) { val x = r.nextFloat() * w; val y = ((r.nextFloat() * h + t * 8f * u) % h); drawCircle(Color.White, (.5f + r.nextFloat() * .8f) * u, Offset(x + sin(t + it) * u, y)) }
            }
            8 -> { // The beach.
                jigsawSky(Color(0xFF74C7F2), Color(0xFFD8F1FB), .6f); jigsawSun(pen.p(104f, 18f), 9f * u, t); jigsawCloud(pen.p(30f, 14f), 6f * u, t)
                drawRect(Brush.verticalGradient(listOf(Color(0xFF3FA6E0), Color(0xFF2F7FC8)), 52f * u, 70f * u), pen.p(0f, 52f), pen.s(133f, 20f))
                for (k in 0 until 6) drawArc(Color.White.copy(alpha = .6f), 200f, 140f, false, pen.p((k * 24f + t * 3f) % 140f - 6f, 56f + (k % 2) * 6f), pen.s(10f, 4f), style = Stroke(.8f * u, cap = StrokeCap.Round))
                val bt = pen.p(46f + sin(t * .5f) * 3f, 54f); drawPath(Path().apply { moveTo(bt.x - 12f * u, bt.y); lineTo(bt.x + 12f * u, bt.y); lineTo(bt.x + 8f * u, bt.y + 5f * u); lineTo(bt.x - 8f * u, bt.y + 5f * u); close() }, Color(0xFFE0483E))
                drawLine(Color(0xFF8A5A3A), bt, bt - Offset(0f, 18f * u), .8f * u); drawPath(Path().apply { moveTo(bt.x + 1f * u, bt.y - 17f * u); lineTo(bt.x + 11f * u, bt.y - 2f * u); lineTo(bt.x + 1f * u, bt.y - 2f * u); close() }, Color.White)
                drawPath(Path().apply { moveTo(0f, 68f * u); quadraticTo(66f * u, 62f * u, 133f * u, 70f * u); lineTo(133f * u, h); lineTo(0f, h); close() }, Brush.verticalGradient(listOf(Color(0xFFFFE6A8), Color(0xFFF2C978)), 62f * u, h))
                val um = pen.p(24f, 62f); drawLine(Color(0xFF8A5A3A), um, um + Offset(4f * u, 30f * u), 1f * u)
                for (k in 0 until 4) drawArc(if (k % 2 == 0) Color(0xFFFF5A6E) else Color.White, 180f + k * 45f, 45f, true, um - Offset(20f * u, 12f * u), pen.s(40f, 24f))
                val sc = pen.p(96f, 86f); drawRect(Color(0xFFE8B868), sc - Offset(10f * u, 8f * u), pen.s(20f, 8f)); drawRect(Color(0xFFE8B868), sc - Offset(5f * u, 16f * u), pen.s(10f, 8f)); for (k in 0 until 3) drawRect(Color(0xFFE8B868), sc + Offset((-10f + k * 8f) * u, -10f * u), pen.s(4f, 2f))
                drawLine(Color(0xFF5A4A6A), sc - Offset(0f, 16f * u), sc - Offset(0f, 23f * u), .5f * u); drawPath(Path().apply { moveTo(sc.x, sc.y - 23f * u); lineTo(sc.x + 5f * u, sc.y - 21.5f * u); lineTo(sc.x, sc.y - 20f * u); close() }, Color(0xFFFF5A6E))
                val ball = pen.p(64f, 88f + if (cheer) -kotlin.math.abs(sin(t * 5f)) * 6f else 0f); for (k in 0 until 6) drawArc(TotRainbow[k], k * 60f + t * 40f, 60f, true, ball - Offset(5f * u, 5f * u), pen.s(10f, 10f)); drawCircle(Color.White, 1.5f * u, ball)
                drawTotAnimal(4, pen.p(118f, 76f + hop(0) / u), 14f * u, pose)
            }
            else -> { // The pond.
                jigsawSky(Color(0xFFA8DDF5), Color(0xFFEFFAFF)); jigsawCloud(pen.p(96f, 14f), 7f * u, t); jigsawSun(pen.p(20f, 14f), 7f * u, t)
                jigsawHill(.5f, .04f, 0f, Color(0xFF7CC85A)); drawRect(Color(0xFF6DBE5C), pen.p(0f, 50f), pen.s(133f, 50f))
                jigsawTree(pen.p(12f, 56f), 40f * u); jigsawTree(pen.p(122f, 54f), 34f * u, Color(0xFF3FA65A))
                val pc = pen.p(66f, 74f); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7FD6F2), Color(0xFF3A9AD8)), pc - Offset(10f * u, 6f * u), 50f * u), pc - Offset(52f * u, 18f * u), pen.s(104f, 36f))
                for (k in 0 until 4) drawOval(Color.White.copy(alpha = .35f), pc + Offset((-36f + k * 20f + sin(t + k) * 2f) * u, (-6f + (k % 2) * 8f) * u), pen.s(10f, 1.4f))
                for ((x, y) in listOf(40f to 70f, 92f to 80f, 70f to 86f)) drawArc(Color(0xFF4CB35A), 30f, 300f, true, pen.p(x - 7f, y - 3.5f), pen.s(14f, 7f))
                for (x in listOf(20f, 24f, 110f, 114f)) { drawLine(Color(0xFF3E8A48), pen.p(x, 76f), pen.p(x + 1f, 56f), 1f * u); drawRoundRect(Color(0xFF8A5A3A), pen.p(x - .6f, 56f), pen.s(2.4f, 7f), CornerRadius(u)) }
                drawTotAnimal(6, pen.p(40f, 64f + hop(0) / u), 14f * u, pose); drawTotAnimal(4, pen.p(84f + sin(t * .6f) * 4f, 72f), 16f * u, pose)
                val df = pen.p(100f + sin(t) * 6f, 40f + cos(t * 1.4f) * 3f); drawOval(Color(0xFF3A7BEA), df - Offset(4f * u, .8f * u), pen.s(8f, 1.6f)); drawOval(Color.White.copy(alpha = .7f), df - Offset(2f * u, 3f * u), pen.s(3f, 2.4f)); drawOval(Color.White.copy(alpha = .7f), df - Offset(-.5f * u, 3f * u), pen.s(3f, 2.4f))
            }
        }
    }
}
