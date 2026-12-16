package com.topgames.ui.games

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Shared parts for the second set of little children's games (Balloon Pop, Dino Dig, Pizza Chef, Spot the Difference,
 * Pop Tray, Domino Cascade). The bigger shared parts (animals, the grown-ups' corner, stars) are in TotKit.kt.
 *
 *   toyShapePath(shape, centre, r)       // eight simple shapes small children know, filling a box of half-size r
 *   drawToySticker(shape, c, r, colour)  // a shape as a thick glossy sticker
 *   drawToyBunting(left, right, y, sag)  // a string of little flags
 */

/** The names of the shapes, in the order [toyShapePath] draws them. */
internal val ToyShapeNames = listOf("circle", "square", "triangle", "star", "heart", "moon", "diamond", "flower")

/** The outline of [shape] filling a box of half-size [r] round [c]. */
internal fun toyShapePath(shape: Int, c: Offset, r: Float): Path = Path().apply {
    fun poly(n: Int, start: Float, rr: Float, inner: Float = 0f) {
        val k = if (inner > 0f) n * 2 else n
        for (i in 0 until k) { val a = start + i * 2f * PI.toFloat() / k; val d = if (inner > 0f && i % 2 == 1) inner else rr; val p = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        close()
    }
    when (shape.mod(ToyShapeNames.size)) {
        0 -> addOval(Rect(c, r * .92f))
        1 -> addRoundRect(RoundRect(Rect(c, r * .8f), CornerRadius(r * .16f)))
        2 -> { val p = toyRounded(listOf(c + Offset(0f, -r * .95f), c + Offset(r * .98f, r * .75f), c + Offset(-r * .98f, r * .75f)), .14f); addPath(p) }
        3 -> { val pts = (0 until 10).map { i -> val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f; val d = if (i % 2 == 0) r else r * .46f; c + Offset(cos(a) * d, sin(a) * d + r * .06f) }; addPath(toyRounded(pts, .12f)) }
        4 -> { moveTo(c.x, c.y + r * .88f); cubicTo(c.x - r * 1.3f, c.y + r * .02f, c.x - r * .72f, c.y - r * 1.1f, c.x, c.y - r * .42f); cubicTo(c.x + r * .72f, c.y - r * 1.1f, c.x + r * 1.3f, c.y + r * .02f, c.x, c.y + r * .88f); close() }
        5 -> { addOval(Rect(c, r * .9f)); op(this, Path().apply { addOval(Rect(c + Offset(r * .45f, -r * .3f), r * .74f)) }, PathOperation.Difference) }
        6 -> addPath(toyRounded(listOf(c + Offset(0f, -r), c + Offset(r * .74f, 0f), c + Offset(0f, r), c + Offset(-r * .74f, 0f)), .12f))
        else -> { for (i in 0 until 5) { val a = -PI.toFloat() / 2f + i * 2f * PI.toFloat() / 5f; addOval(Rect(c + Offset(cos(a), sin(a)) * (r * .5f), r * .45f)) }; addOval(Rect(c, r * .42f)) }
    }
}

/** A closed path through [pts] with each corner rounded off by [k] of the edge. */
internal fun toyRounded(pts: List<Offset>, k: Float = .2f): Path = Path().apply {
    val n = pts.size
    for (i in 0 until n) {
        val p = pts[i]; val a = pts[(i - 1 + n) % n]; val b = pts[(i + 1) % n]
        val s = p + (a - p) * k; val e = p + (b - p) * k
        if (i == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
        quadraticTo(p.x, p.y, e.x, e.y)
    }
    close()
}

/** A shape as a thick glossy sticker: a white edge, the colour, a soft shine from the upper left. */
internal fun DrawScope.drawToySticker(shape: Int, c: Offset, r: Float, colour: Color, edge: Color = Color.White) {
    val p = toyShapePath(shape, c, r)
    drawPath(toyShapePath(shape, c + Offset(r * .05f, r * .1f), r), Color.Black.copy(alpha = .18f))
    drawPath(p, edge, style = Stroke(r * .22f, join = StrokeJoin.Round))
    drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(colour, Color.White, .38f), colour, lerp(colour, Color.Black, .14f)), c - Offset(r * .35f, r * .4f), r * 1.5f))
    drawPath(p, lerp(colour, Color.Black, .3f).copy(alpha = .35f), style = Stroke(r * .05f, join = StrokeJoin.Round))
    drawOval(Color.White.copy(alpha = .5f), c - Offset(r * .5f, r * .55f), Size(r * .4f, r * .18f))
}

/** The bright colours the games share for flags and confetti. */
internal val ToyFlags = listOf(Color(0xFFFF5A6E), Color(0xFFFFC23D), Color(0xFF4CC764), Color(0xFF3E9BF2), Color(0xFF9A63F0), Color(0xFFFF8A3D))

/** A string of little triangle flags from [left] to [right] at height [y], sagging by [sag]; [wave] makes them flutter. */
internal fun DrawScope.drawToyBunting(left: Float, right: Float, y: Float, sag: Float, flag: Float, wave: Float = 0f, dim: Float = 0f) {
    val n = ((right - left) / (flag * 1.25f)).toInt().coerceAtLeast(2)
    fun at(u: Float) = Offset(left + (right - left) * u, y + sag * 4f * u * (1f - u))
    val line = Path().apply { val a = at(0f); moveTo(a.x, a.y); for (i in 1..24) { val p = at(i / 24f); lineTo(p.x, p.y) } }
    drawPath(line, Color(0xFF6B4A3A).copy(alpha = .75f), style = Stroke(flag * .06f))
    for (i in 0 until n) {
        val u0 = (i + .15f) / n; val u1 = (i + .85f) / n; val a = at(u0); val b = at(u1); val mid = (a + b) / 2f
        val sway = sin(wave + i * 1.3f) * flag * .12f
        val tip = mid + Offset(sway, flag * 1.05f)
        val col = lerp(ToyFlags[i % ToyFlags.size], Color(0xFF1A1030), dim)
        val p = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(tip.x, tip.y); close() }
        drawPath(p, Brush.verticalGradient(listOf(lerp(col, Color.White, .22f), col, lerp(col, Color.Black, .12f)), a.y, tip.y))
        drawLine(Color.White.copy(alpha = .35f), a + (b - a) * .15f, a + (b - a) * .55f, flag * .06f, StrokeCap.Round)
    }
}

/** A soft round shadow on the ground under something [w] wide. */
internal fun DrawScope.drawToyShadow(c: Offset, w: Float, h: Float, alpha: Float = .22f) {
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = alpha), Color.Transparent), c, (w / 2f).coerceAtLeast(1f)), c - Offset(w / 2f, h / 2f), Size(w, h))
}

/** The big praise banner for the toy box games: a sunny ribbon that springs in with a wobble, white words with a dark outline, and two little stars. */
@androidx.compose.runtime.Composable
internal fun ToyCheer(text: String?) {
    val k by androidx.compose.animation.core.animateFloatAsState(if (text != null) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = .42f, stiffness = 380f))
    var words by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    if (text != null) words = text
    if (k < .02f) return
    val wob = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(text) { if (text != null) { wob.snapTo(1f); wob.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = .3f, stiffness = 200f)) } }
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.graphicsLayer { scaleX = .3f + .7f * k; scaleY = .3f + .7f * k; alpha = k.coerceIn(0f, 1f); rotationZ = -4f + 8f * wob.value }
            .drawBehind {
                val w = size.width; val h = size.height; val r = h / 2f
                // Ribbon tails behind the badge.
                for (side in listOf(-1f, 1f)) { val x0 = if (side < 0) r * .3f else w - r * .3f; val x1 = x0 + side * h * .62f
                    drawPath(Path().apply { moveTo(x0, h * .32f); lineTo(x1, h * .32f); lineTo(x1 - side * h * .2f, h * .66f); lineTo(x1, h); lineTo(x0, h); close() }, Color(0xFFE0663A)) }
                drawRoundRect(Color.Black.copy(alpha = .22f), Offset(0f, h * .1f), Size(w, h), CornerRadius(r))
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD45A), Color(0xFFFF9A3C)), 0f, h), Offset.Zero, Size(w, h), CornerRadius(r))
                drawRoundRect(Color.White.copy(alpha = .35f), Offset(r * .4f, h * .1f), Size(w - r * .8f, h * .3f), CornerRadius(r * .3f))
                drawRoundRect(Color.White, Offset.Zero, Size(w, h), CornerRadius(r), style = Stroke(h * .07f))
                for ((i, x) in listOf(r * .62f, w - r * .62f).withIndex()) { val c = Offset(x, h / 2f); val s = h * .2f * (1f + .25f * wob.value)
                    drawPath(toyShapePath(3, c, s), Color.White); drawPath(toyShapePath(3, c, s * .62f), if (i == 0) Color(0xFFFF6B8A) else Color(0xFF5AB8FF)) }
            }.padding(horizontal = 46.dp, vertical = 10.dp)
    ) {
        val style = androidx.compose.ui.text.TextStyle(fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
        androidx.compose.material3.Text(words, style = style.copy(color = Color(0xFF7A3410), drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 9f, join = StrokeJoin.Round)), maxLines = 1)
        androidx.compose.material3.Text(words, style = style.copy(color = Color.White), maxLines = 1)
    }
}
