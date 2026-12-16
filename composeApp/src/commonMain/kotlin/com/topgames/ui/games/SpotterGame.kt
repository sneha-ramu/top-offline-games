package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== THE PARTS ====================

private val SpotterTints = listOf(Color(0xFFFF4D5E), Color(0xFFFF9A2E), Color(0xFFFFD23A), Color(0xFF4CC764), Color(0xFF3A9BFF), Color(0xFF9B5CF6), Color(0xFFFF7EB6), Color(0xFF2EC4C4))

private fun DrawScope.drawSpotterThing(t: SpotterThing, box: Rect) {
    val c = Offset(box.left + t.x * box.width, box.top + t.y * box.height); val r = t.s * box.width * .5f
    val tint = SpotterTints[t.tint.mod(SpotterTints.size)]; val dark = lerp(tint, Color.Black, .3f); val light = lerp(tint, Color.White, .45f)
    val ink = Color(0xFF3F1B45)
    scale(if (t.flip) -1f else 1f, 1f, c) {
        when (t.part) {
            Spotter.TREE -> { drawRoundRect(Color(0xFF8A5A32), Offset(c.x - r * .14f, c.y - r * .1f), Size(r * .28f, r * 1.1f), CornerRadius(r * .08f))
                if (t.sub % 2 == 0) { for ((dx, dy, rr) in listOf(Triple(-.38f, -.35f, .5f), Triple(.38f, -.35f, .5f), Triple(0f, -.75f, .58f), Triple(0f, -.3f, .55f))) drawCircle(Color(0xFF3FA05A), r * rr, c + Offset(dx * r, dy * r))
                    drawCircle(Color(0xFF6CCB5F), r * .3f, c + Offset(-r * .2f, -r * .9f)); if (t.sub == 2) for (k in 0 until 5) drawCircle(Color(0xFFFF4D5E), r * .09f, c + Offset(cos(k * 1.3f) * r * .5f, -r * .5f + sin(k * 2.1f) * r * .3f)) }
                else for (k in 0 until 3) { val y = c.y - r * (.2f + .38f * k); drawPath(Path().apply { moveTo(c.x - r * (.8f - .18f * k), y); lineTo(c.x, y - r * .65f); lineTo(c.x + r * (.8f - .18f * k), y); close() }, if (k % 2 == 0) Color(0xFF2E8A4A) else Color(0xFF3FA05A)) } }
            Spotter.BUSH -> { for ((dx, rr) in listOf(-.45f to .5f, .45f to .5f, 0f to .62f)) drawCircle(Color(0xFF3FA05A), r * rr, c + Offset(dx * r, -r * .15f))
                drawCircle(Color(0xFF6CCB5F), r * .25f, c + Offset(-r * .15f, -r * .45f)); for (k in 0 until 4) drawCircle(tint, r * .1f, c + Offset((k - 1.5f) * r * .35f, -r * (.1f + .25f * (k % 2)))) }
            Spotter.FLOWER -> { drawLine(Color(0xFF3FA05A), c, c + Offset(0f, r * .9f), r * .12f, StrokeCap.Round); drawOval(Color(0xFF4CC764), Offset(c.x, c.y + r * .4f), Size(r * .45f, r * .22f))
                val n = listOf(5, 6, 8, 4)[t.sub % 4]; val head = c - Offset(0f, r * .2f)
                if (t.sub % 4 == 3) drawPath(Path().apply { moveTo(head.x - r * .45f, head.y - r * .4f); lineTo(head.x - r * .2f, head.y - r * .1f); lineTo(head.x, head.y - r * .45f); lineTo(head.x + r * .2f, head.y - r * .1f); lineTo(head.x + r * .45f, head.y - r * .4f); quadraticTo(head.x + r * .45f, head.y + r * .35f, head.x, head.y + r * .35f); quadraticTo(head.x - r * .45f, head.y + r * .35f, head.x - r * .45f, head.y - r * .4f); close() }, tint)
                else { for (k in 0 until n) { val a = k * 2f * PI.toFloat() / n; drawCircle(tint, r * .26f, head + Offset(cos(a), sin(a)) * (r * .3f)) }; drawCircle(Color(0xFFFFD23A), r * .2f, head) } }
            Spotter.HOUSE -> { val w = r * 1.5f; val h = r * 1.1f; val base = Offset(c.x - w / 2, c.y - h * .3f)
                drawRect(light, base, Size(w, h)); drawPath(Path().apply { moveTo(base.x - w * .1f, base.y); lineTo(c.x, base.y - h * .7f); lineTo(base.x + w * 1.1f, base.y); close() }, dark)
                drawRoundRect(Color(0xFF8A5A32), Offset(c.x + w * .08f, base.y + h * .45f), Size(w * .25f, h * .55f), CornerRadius(w * .05f))
                drawRect(Color(0xFF9AD8FF), Offset(c.x - w * .36f, base.y + h * .25f), Size(w * .26f, h * .26f)); drawRect(Color.White, Offset(c.x - w * .36f, base.y + h * .25f), Size(w * .26f, h * .26f), style = Stroke(r * .05f))
                drawRect(Color(0xFF8A5A32), Offset(c.x + w * .2f, base.y - h * .55f), Size(w * .12f, h * .3f)) }
            Spotter.CLOUD -> drawPuffCloud(c, r, Color.White.copy(alpha = .95f))
            Spotter.SUN -> { for (k in 0 until 10) { val a = k * .628f; drawLine(Color(0xFFFFC21E), c + Offset(cos(a), sin(a)) * (r * .75f), c + Offset(cos(a), sin(a)) * (r * 1.05f), r * .12f, StrokeCap.Round) }
                drawCircle(Color(0xFFFFD84A), r * .62f, c); drawCircle(Color(0xFFFFF0A0), r * .3f, c - Offset(r * .15f, r * .15f)) }
            Spotter.BIRD -> { drawOval(tint, Offset(c.x - r * .6f, c.y - r * .35f), Size(r * 1.1f, r * .7f)); drawCircle(tint, r * .32f, c + Offset(r * .45f, -r * .25f))
                drawPath(Path().apply { moveTo(c.x - r * .2f, c.y - r * .1f); quadraticTo(c.x - r * .3f, c.y - r * .8f, c.x + r * .2f, c.y - r * .6f); close() }, dark)
                drawPath(Path().apply { moveTo(c.x + r * .72f, c.y - r * .3f); lineTo(c.x + r * .98f, c.y - r * .2f); lineTo(c.x + r * .72f, c.y - r * .1f); close() }, Color(0xFFFF9A2E)); drawCircle(ink, r * .07f, c + Offset(r * .52f, -r * .32f)) }
            Spotter.BUTTERFLY -> { for (sx in listOf(-1f, 1f)) { drawOval(tint, Offset(c.x + (if (sx < 0) -r * .85f else 0f), c.y - r * .7f), Size(r * .85f, r * .75f)); drawOval(light, Offset(c.x + (if (sx < 0) -r * .6f else 0f), c.y), Size(r * .6f, r * .55f)) }
                drawRoundRect(ink, Offset(c.x - r * .08f, c.y - r * .6f), Size(r * .16f, r * 1.2f), CornerRadius(r * .08f)); drawCircle(Color.White, r * .1f, c + Offset(-r * .45f, -r * .35f)) }
            Spotter.ANIMAL -> drawTotAnimal(t.sub, c, r * 2f, 0)
            Spotter.BALLOON -> { drawLine(Color(0xFF6A6A7A), c + Offset(0f, r * .55f), c + Offset(r * .1f, r * 1.2f), r * .04f); drawOval(tint, Offset(c.x - r * .45f, c.y - r * .6f), Size(r * .9f, r * 1.15f))
                drawOval(Color.White.copy(alpha = .45f), Offset(c.x - r * .28f, c.y - r * .45f), Size(r * .2f, r * .3f)) }
            Spotter.KITE -> { drawLine(Color(0xFF6A6A7A), c + Offset(0f, r * .7f), c + Offset(-r * .6f, r * 1.3f), r * .04f)
                drawPath(Path().apply { moveTo(c.x, c.y - r * .8f); lineTo(c.x + r * .55f, c.y); lineTo(c.x, c.y + r * .7f); lineTo(c.x - r * .55f, c.y); close() }, tint)
                drawLine(light, c + Offset(0f, -r * .8f), c + Offset(0f, r * .7f), r * .05f); drawLine(light, c + Offset(-r * .55f, 0f), c + Offset(r * .55f, 0f), r * .05f)
                for (k in 1..3) drawCircle(dark, r * .08f, c + Offset(-r * .2f * k, r * (.7f + .2f * k))) }
            Spotter.FISH -> { drawPath(Path().apply { moveTo(c.x - r * .45f, c.y); lineTo(c.x - r * .9f, c.y - r * .38f); lineTo(c.x - r * .85f, c.y + r * .38f); close() }, dark)
                drawOval(tint, Offset(c.x - r * .6f, c.y - r * .4f), Size(r * 1.3f, r * .8f))
                when (t.sub % 4) { 0 -> for (k in 0..1) drawLine(light, c + Offset(r * (-.2f + .3f * k), -r * .36f), c + Offset(r * (-.2f + .3f * k), r * .36f), r * .1f); 1 -> for (k in 0..2) drawCircle(light, r * .08f, c + Offset(r * (-.25f + .2f * k), r * .1f * (k % 2))); 2 -> drawOval(light, Offset(c.x - r * .3f, c.y), Size(r * .8f, r * .3f)); else -> drawPath(Path().apply { moveTo(c.x - r * .1f, c.y - r * .38f); lineTo(c.x + r * .1f, c.y - r * .7f); lineTo(c.x + r * .3f, c.y - r * .35f); close() }, dark) }
                drawCircle(Color.White, r * .13f, c + Offset(r * .38f, -r * .08f)); drawCircle(ink, r * .07f, c + Offset(r * .41f, -r * .08f)) }
            Spotter.BOAT -> { drawLine(Color(0xFF8A5A32), c + Offset(0f, r * .2f), c + Offset(0f, -r * .9f), r * .07f)
                drawPath(Path().apply { moveTo(c.x + r * .05f, c.y - r * .85f); lineTo(c.x + r * .65f, c.y + r * .05f); lineTo(c.x + r * .05f, c.y + r * .05f); close() }, Color.White)
                drawPath(Path().apply { moveTo(c.x - r * .05f, c.y - r * .6f); lineTo(c.x - r * .5f, c.y + r * .05f); lineTo(c.x - r * .05f, c.y + r * .05f); close() }, light)
                drawPath(Path().apply { moveTo(c.x - r * .9f, c.y + r * .15f); lineTo(c.x + r * .9f, c.y + r * .15f); lineTo(c.x + r * .6f, c.y + r * .55f); lineTo(c.x - r * .6f, c.y + r * .55f); close() }, tint) }
            Spotter.STAR -> { drawPath(toyShapePath(3, c, r * .85f), lerp(tint, Color(0xFFFFD23A), .35f)); drawCircle(Color.White.copy(alpha = .5f), r * .12f, c - Offset(r * .2f, r * .2f)) }
            Spotter.ROCKET -> rotate(25f, c) { drawPath(Path().apply { moveTo(c.x - r * .3f, c.y + r * .5f); lineTo(c.x - r * .6f, c.y + r * .85f); lineTo(c.x - r * .3f, c.y + r * .15f); close() }, tint)
                drawPath(Path().apply { moveTo(c.x + r * .3f, c.y + r * .5f); lineTo(c.x + r * .6f, c.y + r * .85f); lineTo(c.x + r * .3f, c.y + r * .15f); close() }, tint)
                drawOval(Color(0xFFFFB03A), Offset(c.x - r * .18f, c.y + r * .55f), Size(r * .36f, r * .5f))
                drawRoundRect(Color(0xFFF0F2F6), Offset(c.x - r * .3f, c.y - r * .5f), Size(r * .6f, r * 1.15f), CornerRadius(r * .3f))
                drawPath(Path().apply { moveTo(c.x - r * .3f, c.y - r * .3f); quadraticTo(c.x, c.y - r * 1.1f, c.x + r * .3f, c.y - r * .3f); close() }, tint)
                drawCircle(Color(0xFF3A9BFF), r * .15f, c); drawCircle(Color.White, r * .15f, c, style = Stroke(r * .05f)) }
            Spotter.PLANET -> { drawCircle(tint, r * .62f, c); drawCircle(light, r * .2f, c - Offset(r * .2f, r * .22f))
                drawOval(lerp(tint, Color.White, .6f), Offset(c.x - r * .95f, c.y - r * .18f), Size(r * 1.9f, r * .36f), style = Stroke(r * .1f)) }
            Spotter.CAR -> { drawRoundRect(tint, Offset(c.x - r * .85f, c.y - r * .1f), Size(r * 1.7f, r * .55f), CornerRadius(r * .2f))
                drawRoundRect(tint, Offset(c.x - r * .45f, c.y - r * .5f), Size(r * .95f, r * .5f), CornerRadius(r * .2f)); drawRoundRect(Color(0xFF9AD8FF), Offset(c.x - r * .32f, c.y - r * .4f), Size(r * .7f, r * .3f), CornerRadius(r * .1f))
                for (dx in listOf(-.5f, .5f)) { drawCircle(ink, r * .22f, c + Offset(dx * r, r * .45f)); drawCircle(Color(0xFFD0D4DC), r * .1f, c + Offset(dx * r, r * .45f)) }
                drawCircle(Color(0xFFFFE680), r * .08f, c + Offset(r * .78f, r * .05f)) }
            Spotter.BALL -> { drawCircle(tint, r * .55f, c); drawArc(Color.White, -60f, 120f, false, c - Offset(r * .55f, r * .55f), Size(r * 1.1f, r * 1.1f), style = Stroke(r * .12f)); drawLine(Color.White, c - Offset(0f, r * .55f), c + Offset(0f, r * .55f), r * .1f) }
            Spotter.MUSHROOM -> { drawRoundRect(Color(0xFFFFF1DC), Offset(c.x - r * .2f, c.y - r * .1f), Size(r * .4f, r * .7f), CornerRadius(r * .15f))
                drawPath(Path().apply { moveTo(c.x - r * .7f, c.y); quadraticTo(c.x, c.y - r * 1.1f, c.x + r * .7f, c.y); close() }, tint)
                for ((dx, dy) in listOf(-.35f to -.15f, .1f to -.4f, .4f to -.12f)) drawCircle(Color.White, r * .1f, c + Offset(dx * r, dy * r)) }
            Spotter.SHELL -> { val p = Path().apply { moveTo(c.x, c.y + r * .45f); for (k in 0..8) { val a = PI.toFloat() * (1f + k / 8f); lineTo(c.x + cos(a) * r * .7f, c.y + r * .2f + sin(a) * r * .75f) }; close() }
                drawPath(p, light); for (k in 1..7) { val a = PI.toFloat() * (1f + k / 8f); drawLine(tint, Offset(c.x, c.y + r * .45f), Offset(c.x + cos(a) * r * .65f, c.y + r * .2f + sin(a) * r * .7f), r * .06f) } }
            Spotter.WEED -> for (k in 0..2) { val x0 = c.x + (k - 1) * r * .3f; drawPath(Path().apply { moveTo(x0, c.y + r * .8f); cubicTo(x0 - r * .3f, c.y + r * .2f, x0 + r * .3f, c.y - r * .2f, x0, c.y - r * (.6f + .2f * k)) }, if (k == 1) Color(0xFF2E8A4A) else Color(0xFF4CC764), style = Stroke(r * .14f, cap = StrokeCap.Round)) }
            Spotter.BARN -> { val w = r * 1.6f; val h = r * 1.2f; val base = Offset(c.x - w / 2, c.y - h * .3f)
                drawRect(tint, base, Size(w, h)); drawPath(Path().apply { moveTo(base.x - w * .08f, base.y + h * .05f); lineTo(base.x + w * .2f, base.y - h * .5f); lineTo(base.x + w * .8f, base.y - h * .5f); lineTo(base.x + w * 1.08f, base.y + h * .05f); close() }, dark)
                val d = Rect(c.x - w * .2f, base.y + h * .35f, c.x + w * .2f, base.y + h); drawRect(Color.White, d.topLeft, d.size, style = Stroke(r * .07f)); drawLine(Color.White, d.topLeft, d.bottomRight, r * .07f); drawLine(Color.White, d.topRight, d.bottomLeft, r * .07f) }
            Spotter.MOON -> { drawCircle(Color(0xFFFFF2B0), r * .6f, c); drawCircle(Color(0xFF243069), r * .5f, c + Offset(r * .3f, -r * .15f)) }
            Spotter.BUBBLE -> { drawCircle(Color.White.copy(alpha = .25f), r * .4f, c); drawCircle(Color.White.copy(alpha = .8f), r * .4f, c, style = Stroke(r * .06f)); drawCircle(Color.White, r * .09f, c - Offset(r * .15f, r * .15f)) }
            Spotter.UFO -> { drawOval(Color(0xFF9AD8FF).copy(alpha = .85f), Offset(c.x - r * .35f, c.y - r * .55f), Size(r * .7f, r * .7f)); drawOval(tint, Offset(c.x - r * .9f, c.y - r * .2f), Size(r * 1.8f, r * .5f))
                for (k in 0 until 4) drawCircle(Color(0xFFFFE680), r * .07f, c + Offset((k - 1.5f) * r * .4f, r * .05f)) }
            Spotter.LAMP -> { drawCircle(Color(0xFFFFE680).copy(alpha = .25f), r * .7f, c - Offset(0f, r * .7f)); drawRoundRect(Color(0xFF3F3A55), Offset(c.x - r * .06f, c.y - r * .6f), Size(r * .12f, r * 1.5f), CornerRadius(r * .05f))
                drawRoundRect(tint, Offset(c.x - r * .22f, c.y - r * .95f), Size(r * .44f, r * .4f), CornerRadius(r * .1f)); drawRect(Color(0xFFFFF2B0), Offset(c.x - r * .14f, c.y - r * .88f), Size(r * .28f, r * .26f)) }
            else -> drawCircle(tint, r * .5f, c)
        }
    }
}

/** The picture behind the things: sky and grass, the sea, space, a farm or a starry night. */
private fun DrawScope.drawSpotterBack(theme: Int, box: Rect, seed: Int) {
    val w = box.width; val h = box.height; val l = box.left; val t = box.top
    fun hills(y: Float, c1: Color, c2: Color) {
        drawPath(Path().apply { moveTo(l, t + h * y); cubicTo(l + w * .3f, t + h * (y - .08f), l + w * .6f, t + h * (y + .04f), l + w, t + h * (y - .05f)); lineTo(l + w, t + h); lineTo(l, t + h); close() }, Brush.verticalGradient(listOf(c1, c2), t + h * y, t + h))
    }
    when (theme) {
        1 -> { drawRect(Brush.verticalGradient(listOf(Color(0xFFBDE7FF), Color(0xFFE6F6FF)), t, t + h * .24f), Offset(l, t), Size(w, h * .24f))
            drawRect(Brush.verticalGradient(listOf(Color(0xFF3AB6E8), Color(0xFF1C78C8), Color(0xFF155AA8)), t + h * .24f, t + h), Offset(l, t + h * .24f), Size(w, h * .76f))
            for (k in 0 until 9) drawArc(Color.White.copy(alpha = .6f), 200f, 140f, false, Offset(l + w * k / 8f - w * .05f, t + h * .22f), Size(w * .12f, h * .05f), style = Stroke(h * .008f))
            for (k in 0 until 4) drawLine(Color.White.copy(alpha = .08f), Offset(l + w * (.1f + .25f * k), t + h * .25f), Offset(l + w * (.02f + .25f * k), t + h * .9f), w * .05f)
            drawPath(Path().apply { moveTo(l, t + h * .86f); cubicTo(l + w * .3f, t + h * .82f, l + w * .7f, t + h * .9f, l + w, t + h * .84f); lineTo(l + w, t + h); lineTo(l, t + h); close() }, Color(0xFFFFE0A0)) }
        2 -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF14123A), Color(0xFF2B1D5C), Color(0xFF3D2470)), t, t + h), box.topLeft, box.size)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB04DFF).copy(alpha = .25f), Color.Transparent), Offset(l + w * .7f, t + h * .6f), w * .35f), w * .35f, Offset(l + w * .7f, t + h * .6f))
            for (k in 0 until 50) drawCircle(Color.White.copy(alpha = .4f + .5f * scatter(k, seed + 3)), w * (.002f + .004f * scatter(k, seed + 4)), Offset(l + w * scatter(k, seed + 1), t + h * scatter(k, seed + 2))) }
        4 -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF1B2155), Color(0xFF34407A), Color(0xFF52508A)), t, t + h * .6f), box.topLeft, Size(w, h * .6f))
            for (k in 0 until 30) drawCircle(Color.White.copy(alpha = .5f + .4f * scatter(k, seed + 7)), w * .003f, Offset(l + w * scatter(k, seed + 5), t + h * .5f * scatter(k, seed + 6)))
            hills(.52f, Color(0xFF2E5A4A), Color(0xFF1E3A34)) }
        else -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF7CC8FF), Color(0xFFD6F0FF)), t, t + h * .6f), box.topLeft, Size(w, h * .6f))
            drawPath(Path().apply { moveTo(l, t + h * .5f); cubicTo(l + w * .25f, t + h * .36f, l + w * .45f, t + h * .42f, l + w * .65f, t + h * .48f); cubicTo(l + w * .8f, t + h * .4f, l + w * .9f, t + h * .42f, l + w, t + h * .46f); lineTo(l + w, t + h * .6f); lineTo(l, t + h * .6f); close() }, Color(0xFFA8DC90))
            hills(.52f, Color(0xFF7FD06A), Color(0xFF4FA850))
            if (theme == 3) { for (k in 0 until 9) { val x = l + w * k / 8f; drawLine(Color(0xFFFFF1DC), Offset(x, t + h * .5f), Offset(x, t + h * .58f), w * .01f) }
                drawLine(Color(0xFFFFF1DC), Offset(l, t + h * .52f), Offset(l + w, t + h * .52f), w * .008f); drawLine(Color(0xFFFFF1DC), Offset(l, t + h * .555f), Offset(l + w, t + h * .555f), w * .008f)
                drawPath(Path().apply { moveTo(l + w * .42f, t + h); quadraticTo(l + w * .5f, t + h * .75f, l + w * .48f, t + h * .58f); lineTo(l + w * .52f, t + h * .58f); quadraticTo(l + w * .56f, t + h * .75f, l + w * .62f, t + h); close() }, Color(0xFFE8C48A)) }
            for (k in 0 until 40) { val x = l + w * scatter(k, seed + 11); val y = t + h * (.62f + .36f * scatter(k, seed + 12)); drawLine(Color(0xFF3F9A48), Offset(x, y), Offset(x + w * .006f, y - h * .02f), w * .004f, StrokeCap.Round) } }
    }
}

private fun DrawScope.drawSpotterPicture(s: SpotterState, things: List<SpotterThing>, box: Rect, corner: Float) {
    val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(box, CornerRadius(corner))) }
    drawRoundRect(Color.Black.copy(alpha = .18f), box.topLeft + Offset(0f, corner * .25f), box.size, CornerRadius(corner))
    clipPath(clip) { drawSpotterBack(s.theme, box, s.seed); for (t in things) drawSpotterThing(t, box) }
    drawRoundRect(Color.White, box.topLeft, box.size, CornerRadius(corner), style = Stroke(corner * .35f))
}

// ==================== LAYOUT ====================

private class SpotterLay(size: Size, val wide: Boolean) {
    private val gap = if (wide) size.width * .025f else size.height * .03f
    val a: Rect; val b: Rect
    init {
        if (wide) { val w = (size.width - gap) / 2f; val h = min(size.height, w * .75f); val y = (size.height - h) / 2f; a = Rect(0f, y, w, y + h); b = Rect(w + gap, y, size.width, y + h) }
        else { val h = (size.height - gap) / 2f; val w = min(size.width, h / .75f); val x = (size.width - w) / 2f; a = Rect(x, 0f, x + w, h); b = Rect(x, h + gap, x + w, size.height) }
    }
    val corner = a.width * .04f
    fun unit(p: Offset): Offset? = listOf(a, b).firstOrNull { it.contains(p) }?.let { Offset((p.x - it.left) / it.width, (p.y - it.top) / it.height) }
    fun at(box: Rect, x: Float, y: Float) = Offset(box.left + x * box.width, box.top + y * box.height)
}

private class SpotterRing(val at: Offset, val born: Long)

/** A found difference circled on a picture, drawn round like a felt pen. */
private fun DrawScope.drawSpotterCircle(c: Offset, r: Float, k: Float, glow: Float) {
    if (glow > 0f) drawCircle(Color(0xFFFFE680).copy(alpha = .4f * glow), r * (1.1f + .3f * glow), c)
    val sweep = 380f * k
    drawArc(Color.White, -120f, sweep, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .2f, cap = StrokeCap.Round))
    drawArc(Color(0xFFFF4D5E), -120f, sweep, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .11f, cap = StrokeCap.Round))
}

// ==================== SCREEN ====================

@Composable
internal fun SpotterGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SpotterBoard(game, state, store, endless) }
}

@Composable
private fun SpotterBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SpotterState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved?.let { if (Spotter.won(it)) Spotter.next(it, Random.nextInt(1, 1_000_000)) else it } ?: Spotter.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var frame by remember(session) { mutableLongStateOf(0L) }
    val drawn = remember(session) { mutableMapOf<Int, Long>() }; val rings = remember(session) { mutableListOf<SpotterRing>() }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var hintAt by remember(session) { mutableStateOf<Int?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var grown by remember(session) { mutableStateOf(false) }
    val fade = remember(session) { Animatable(1f) }; val rng = remember(session) { Random(calmNanos().toInt()) }
    LaunchedEffect(session) { while (true) frame = withFrameNanos { it } }
    // Only the picture on show is kept, so a long endless run does not fill the memory.
    val sprites = remember(session, now.seed, now.done) { MatchSprites() }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; hintAt = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }

    fun tapAt(p: Offset, lay: SpotterLay) {
        val u = lay.unit(p) ?: return; if (Spotter.won(now) || fade.value < 1f) return
        val (s2, i) = Spotter.tap(now, u.x, u.y); now = s2
        if (i == null) { rings += SpotterRing(p, calmNanos()); store.playClip("spot_tap.wav", rng.nextInt(-1, 2), .4f); return }
        drawn[i] = calmNanos(); if (hintAt == i) { hint = null; hintAt = null }
        val d = s2.diffs[i]; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        store.playClip("spot_found_${1 + (s2.found.size - 1) % 3}.wav", s2.found.size - 1, .6f)
        for (box in listOf(lay.a, lay.b)) sparks.burst(lay.at(box, d.x, d.y), TotRainbow[s2.found.size % TotRainbow.size], box.width * .03f, 7, .8f)
        if (Spotter.won(s2)) {
            store.playClip("tot_tada.wav", 0, .6f); shout(listOf("You found them all!", "Super eyes!", "Well spotted!")[s2.seed.mod(3)])
            sparks.totConfetti(Offset(lay.a.right, lay.a.bottom), lay.a.width * .06f, 4)
            scope.launch {
                delay(1400)
                if (!endless) { finished = true; store.recordVaultWin(game, 100 + s2.diffs.size * 20, "All ${s2.diffs.size} found!", Spotter.stars(s2)) }
                else { store.updateVaultBestScore(game, s2.done + 1); fade.animateTo(0f, tween(260)); store.playClip("spot_swoosh.wav", 0, .45f)
                    now = Spotter.next(s2, Random.nextInt(1, 1_000_000)); drawn.clear(); rings.clear(); fade.animateTo(1f, tween(320)) }
            }
        } else shout(listOf("Yes!", "Found one!", "Good looking!", "There it is!")[rng.nextInt(4)])
    }

    GameTable(
        ratio = { wide -> if (wide) 2.4f else .64f },
        top = { m, _ ->
            val left = now.diffs.size - now.found.size
            GoalCard(m, if (endless) "Endless  ·  Picture ${now.done + 1}" else "Level $level  ·  Find the differences", "${now.found.size} of ${now.diffs.size} found", Spotter.progress(now), "$left", "to find")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !Spotter.won(now)) { store.playTap(); hint = Spotter.hint(now); hintAt = Spotter.hintDiff(now); if (hint != null) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            val s = now
            Canvas(Modifier.fillMaxSize()) {
                val lay = SpotterLay(size, wide)
                val img = sprites.get("p${s.seed}.${s.done}.${s.theme}.$wide.${size.width.toInt()}", size.width.toInt(), size.height.toInt()) {
                    val l2 = SpotterLay(size, wide); drawSpotterPicture(s, s.left, l2.a, l2.corner); drawSpotterPicture(s, s.right, l2.b, l2.corner) }
                putSprite(img, center, size.width, size.height, fade.value)
                if (Look.dark) drawRect(Color(0xFF1A1030).copy(alpha = .12f))
            }
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "Two pictures. ${s.found.size} of ${s.diffs.size} differences found. Tap anything that is not the same." }
                    .pointerInput(session, wide) { detectTapGestures { p -> tapAt(p, SpotterLay(Size(size.width.toFloat(), size.height.toFloat()), wide)) } }
            ) {
                val tn = frame; val lay = SpotterLay(size, wide); val t = tn / 1e9f; val cur = now
                for (i in cur.found) { val d = cur.diffs[i]; val born = drawn[i]; val k = if (born == null) 1f else ((tn - born) / 3.5e8f).coerceIn(0f, 1f)
                    val glow = if (born == null) 0f else (1f - (tn - born) / 9e8f).coerceIn(0f, 1f)
                    for (box in listOf(lay.a, lay.b)) drawSpotterCircle(lay.at(box, d.x, d.y), d.r * box.width * .9f + box.width * .015f, k * fade.value, glow) }
                rings.removeAll { tn - it.born > 450_000_000L }
                for (r in rings) { val k = ((tn - r.born) / 4.5e8f).coerceIn(0f, 1f); drawCircle(Color.White.copy(alpha = .6f * (1f - k)), lay.a.width * (.02f + .04f * k), r.at, style = Stroke(lay.a.width * .008f)) }
                hintAt?.let { i -> if (i !in cur.found) { val d = cur.diffs[i]; val pulse = .5f + .5f * sin(t * 5f)
                    for (box in listOf(lay.a, lay.b)) { val c = lay.at(box, d.x, d.y); val rr = box.width * (d.r * 2.2f + .04f)
                        drawCircle(Color(0xFFFFE680).copy(alpha = .18f + .12f * pulse), rr, c); drawCircle(Color(0xFFFFC93C), rr, c, style = Stroke(box.width * .008f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(box.width * .025f, box.width * .018f), t * 40f))) } } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { ToyCheer(cheer) }
            CalmHintCard(hint, false) { hint = null; hintAt = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = Spotter.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); drawn.clear(); grown = false; hint = null; hintAt = null }, onClose = { grown = false })
}

// ==================== COVER AND GUIDE ====================

private val SpotterDemo by lazy { Spotter.new(1, false, 41) }

private fun DrawScope.spotterDemo(found: Int, k: Float = 1f): SpotterLay {
    val lay = SpotterLay(size.copy(height = size.height * .98f), false); val s = SpotterDemo
    drawSpotterPicture(s, s.left, lay.a, lay.corner); drawSpotterPicture(s, s.right, lay.b, lay.corner)
    for (i in 0 until found) { val d = s.diffs[i]; for (box in listOf(lay.a, lay.b)) drawSpotterCircle(lay.at(box, d.x, d.y), d.r * box.width * .9f + box.width * .015f, if (i == found - 1) k else 1f, 0f) }
    return lay
}

internal val SpotterCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = SpotterDemo; val h = size.height * .8f; val w = h / .75f * .9f; val y = (size.height - h * .9f) / 2f
    val a = Rect(size.width / 2f - w - w * .04f, y, size.width / 2f - w * .04f, y + h * .9f); val b = Rect(size.width / 2f + w * .04f, y, size.width / 2f + w + w * .04f, y + h * .9f)
    drawSpotterPicture(s, s.left, a, w * .05f); drawSpotterPicture(s, s.right, b, w * .05f)
    for (i in 0..1) { val d = s.diffs[i]; for (box in listOf(a, b)) drawSpotterCircle(Offset(box.left + d.x * box.width, box.top + d.y * box.height), d.r * box.width + box.width * .02f, 1f, 0f) }
    // A big magnifying glass.
    val c = Offset(b.right - w * .1f, b.bottom - h * .1f); val r = h * .2f
    rotate(40f, c) { drawRoundRect(Color(0xFF8A5A32), Offset(c.x - r * .15f, c.y + r * .9f), Size(r * .3f, r * 1.1f), CornerRadius(r * .12f)) }
    drawCircle(Color(0xFF9AD8FF).copy(alpha = .35f), r, c); drawCircle(Color(0xFFFFC93C), r, c, style = Stroke(r * .2f)); drawCircle(Color.White.copy(alpha = .6f), r * .25f, c - Offset(r * .35f, r * .35f))
}

internal val SpotterGuide = arcadeGuide(
    GuidePage("Two pictures", "The two pictures look the same, but some little things are not.", 3f) { _, _ -> spotterDemo(0) },
    GuidePage("Tap what is different", "Tap a thing that changed, on either picture. A circle goes round it on both.", 3f) { t, _ ->
        val d = SpotterDemo.diffs[0]; val k = calmEase(t, 1.1f, 1.5f)
        val lay = spotterDemo(if (t > 1.1f) 1 else 0, k); val p = lay.at(lay.b, d.x, d.y); drawFinger(p + Offset(0f, lay.a.width * .02f), lay.a.width * .13f, 1f - calmEase(t, 2.3f, 2.8f), t in .8f..1.3f)
    },
    GuidePage("Take your time", "There is no clock. Tap anywhere you like; only the changes count.", 3f) { t, _ -> spotterDemo(1 + (t / 1.4f).toInt().coerceAtMost(1), calmEase(t % 1.4f, 0f, .4f)) },
    GuidePage("Find them all", "When every change is circled, a new picture comes. Stuck? Tap Hint.", 3f) { t, _ -> spotterDemo(SpotterDemo.diffs.size, calmEase(t, 0f, .5f)) }
)
