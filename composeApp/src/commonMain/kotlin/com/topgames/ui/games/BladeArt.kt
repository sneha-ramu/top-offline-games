package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.topgames.core.games.Blade
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// The hero, the creatures and the weapons of Blade Survivor. Feet at the given point; [s] is about the height.

private val BladeInk = Color(0xFF231A2E)

private fun DrawScope.bladeEyes(c: Offset, s: Float, glow: Color? = null, look: Offset = Offset.Zero) {
    for (m in intArrayOf(-1, 1)) { val e = c + Offset(m * s * .40f, 0f)
        if (glow != null) { drawCircle(glow.copy(alpha = .35f), s * .32f, e); drawOval(glow, e - Offset(s * .17f, s * .13f), Size(s * .34f, s * .26f)); drawCircle(Color.White, s * .06f, e - Offset(s * .04f, s * .03f)); continue }
        drawOval(Color.White, e - Offset(s * .22f, s * .27f), Size(s * .44f, s * .54f)); val p = e + look * s * .1f + Offset(0f, s * .04f)
        drawOval(BladeInk, p - Offset(s * .13f, s * .17f), Size(s * .26f, s * .34f)); drawCircle(Color.White, s * .06f, p - Offset(s * .05f, s * .07f)) }
}

/** The hero: a small round ninja with a long red scarf. [walk] counts steps, [left] faces left, [hurt] flashes. */
internal fun DrawScope.drawBladeHero(f: Offset, s: Float, walk: Float, moving: Boolean, left: Boolean, t: Float, hurt: Boolean = false, cheer: Boolean = false) {
    shade(f, s * .30f, s * .09f, .30f)
    withTransform({ if (left) scale(-1f, 1f, f) }) {
        val w = if (moving) wave(walk) else 0f; val bob = if (moving) abs(wave(walk)) * s * .05f else s * .01f * wave(t * .7f); val suit = Color(0xFF3B3F6E); val hip = f - Offset(0f, s * .22f + bob)
        // The scarf streams out behind, longer when running.
        val neck = hip - Offset(0f, s * .34f); val tail = Path().apply { moveTo(neck.x - s * .05f, neck.y); val k = if (moving) 1f else .45f
            cubicTo(neck.x - s * .30f, neck.y + s * .02f + wave(t * 1.6f) * s * .05f, neck.x - s * .45f * k - s * .1f, neck.y - s * .06f + wave(t * 1.6f + .3f) * s * .08f, neck.x - s * .62f * k - s * .12f, neck.y + s * .04f + wave(t * 1.6f + .6f) * s * .1f)
            lineTo(neck.x - s * .58f * k - s * .1f, neck.y + s * .14f + wave(t * 1.6f + .6f) * s * .1f); cubicTo(neck.x - s * .4f * k, neck.y + s * .10f, neck.x - s * .25f, neck.y + s * .12f, neck.x, neck.y + s * .08f); close() }
        drawPath(tail, Brush.horizontalGradient(listOf(Color(0xFFB8233A), Color(0xFFF2485A)), neck.x - s * .7f, neck.x))
        for (m in intArrayOf(-1, 1)) { val foot = f + Offset(m * s * .09f + m * w * s * .09f, -maxOf(0f, m * w) * s * .09f); stick(hip + Offset(m * s * .07f, 0f), foot - Offset(0f, s * .03f), s * .10f, suit.dim(.25f)); drawOval(Color(0xFF231A2E), foot - Offset(s * .07f, s * .05f), Size(s * .16f, s * .075f)) }
        drawRoundRect(Brush.linearGradient(listOf(suit.warm(.25f), suit, suit.dim(.3f)), hip - Offset(s * .2f, s * .36f), hip + Offset(s * .2f, 0f)), hip - Offset(s * .2f, s * .36f), Size(s * .4f, s * .40f), CornerRadius(s * .15f))
        drawRect(Color(0xFFE8B84A), hip - Offset(s * .2f, s * .08f), Size(s * .4f, s * .05f))
        for (m in intArrayOf(-1, 1)) { val sh = hip + Offset(m * s * .18f, -s * .28f); val hand = if (cheer) sh + Offset(m * s * .08f, -s * .2f) else sh + Offset(m * s * .04f - m * w * s * .07f, s * .15f); stick(sh, hand, s * .085f, suit.dim(if (m < 0) .2f else 0f)); drawCircle(Color(0xFFFFD9B8), s * .05f, hand) }
        drawRoundRect(Color(0xFFD23A4D), neck - Offset(s * .17f, s * .03f), Size(s * .34f, s * .08f), CornerRadius(s * .04f))
        val head = hip - Offset(0f, s * .56f); ball(head, s * .22f, suit)
        drawRoundRect(Color(0xFFFFD9B8), head + Offset(-s * .17f, -s * .07f), Size(s * .34f, s * .13f), CornerRadius(s * .06f)); bladeEyes(head + Offset(s * .03f, -s * .005f), s * .12f)
        // Headband with fluttering ends.
        drawRect(Color(0xFFD23A4D), head + Offset(-s * .21f, -s * .15f), Size(s * .42f, s * .05f)); val k = head + Offset(-s * .2f, -s * .13f)
        for (m in 0..1) drawLine(Color(0xFFD23A4D), k, k + Offset(-s * (.16f + m * .05f), s * (.02f + m * .07f) + wave(t * 2f + m * .3f) * s * .03f), s * .04f, StrokeCap.Round)
    }
    if (hurt) drawCircle(Color(0xFFFF5A6A), s * .42f, f - Offset(0f, s * .5f), alpha = .28f)
}

/** One creature. [step] 0..1 for its little dance; [left] faces left. */
internal fun DrawScope.drawBladeFoe(f: Offset, s: Float, kind: Int, step: Float, left: Boolean) {
    val w = wave(step)
    withTransform({ if (left) scale(-1f, 1f, f) }) {
        when (kind) {
            Blade.BAT -> { shade(f, s * .22f, s * .06f, .18f); val c = f - Offset(0f, s * (.62f + .06f * w)); val col = Color(0xFF8A62D0); val flap = wave(step * 2f)
                for (m in intArrayOf(-1, 1)) { val tip = c + Offset(m * s * .50f, -s * (.16f + .22f * flap)); val p = Path().apply { moveTo(c.x + m * s * .1f, c.y - s * .05f); quadraticTo(c.x + m * s * .3f, c.y - s * (.30f + .16f * flap), tip.x, tip.y); quadraticTo(c.x + m * s * .36f, c.y + s * .02f, c.x + m * s * .26f, c.y + s * .12f); quadraticTo(c.x + m * s * .18f, c.y + s * .03f, c.x + m * s * .1f, c.y + s * .08f); close() }; drawPath(p, Brush.verticalGradient(listOf(col.warm(.25f), col.dim(.35f)), c.y - s * .4f, c.y + s * .1f)) }
                egg(c, s * .18f, s * .20f, col); for (m in intArrayOf(-1, 1)) poly(col.dim(.1f), c + Offset(m * s * .05f, -s * .15f), c + Offset(m * s * .12f, -s * .32f), c + Offset(m * s * .15f, -s * .10f)); bladeEyes(c - Offset(0f, s * .03f), s * .11f) }
            Blade.SLIME -> { val hop = abs(sin(step * PI.toFloat())); val sq = 1f + .14f * (1f - hop); val col = Color(0xFF62D07A); shade(f, s * .30f, s * .08f); val c = f - Offset(0f, s * (.22f + .14f * hop)); val rx = s * .32f * sq; val ry = s * .27f / sq
                val p = Path().apply { moveTo(c.x - rx, c.y + ry * .8f); cubicTo(c.x - rx * 1.1f, c.y - ry * .5f, c.x - rx * .5f, c.y - ry * 1.3f, c.x, c.y - ry * 1.25f); cubicTo(c.x + rx * .5f, c.y - ry * 1.3f, c.x + rx * 1.1f, c.y - ry * .5f, c.x + rx, c.y + ry * .8f); quadraticTo(c.x, c.y + ry * 1.05f, c.x - rx, c.y + ry * .8f); close() }
                drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(col.warm(.5f), col, col.dim(.35f)), c - Offset(rx * .4f, ry * .6f), rx * 1.6f)); drawOval(Color.White.copy(alpha = .55f), c - Offset(rx * .55f, ry * .95f), Size(rx * .45f, ry * .35f)); bladeEyes(c + Offset(s * .03f, -ry * .2f), s * .13f) }
            Blade.IMP -> { shade(f, s * .26f, s * .08f); val col = Color(0xFF4A3A78); val c = f - Offset(0f, s * (.36f + .04f * abs(w)))
                for (m in intArrayOf(-1, 1)) { stick(c + Offset(m * s * .1f, s * .2f), f + Offset(m * s * .1f + m * w * s * .06f, -s * .03f), s * .09f, col.dim(.3f)) }
                for (m in intArrayOf(-1, 1)) poly(Color(0xFFE8E0F8), c + Offset(m * s * .12f, -s * .2f), c + Offset(m * s * .26f, -s * .46f), c + Offset(m * s * .22f, -s * .14f))
                egg(c, s * .30f, s * .30f, col); drawOval(col.warm(.2f), c - Offset(s * .2f, s * .26f), Size(s * .2f, s * .12f), alpha = .4f); bladeEyes(c + Offset(s * .03f, -s * .04f), s * .14f, Color(0xFFFFD84A))
                drawArc(Color(0xFFFFD84A), 20f, 140f, false, c + Offset(-s * .08f, s * .07f), Size(s * .18f, s * .09f), style = Stroke(s * .025f, cap = StrokeCap.Round)) }
            Blade.GHOST -> { val c = f - Offset(0f, s * (.5f + .06f * w)); shade(f, s * .22f, s * .06f, .14f); val col = Color(0xFFEEF1FF)
                val p = Path().apply { moveTo(c.x - s * .28f, c.y + s * .25f); cubicTo(c.x - s * .32f, c.y - s * .4f, c.x + s * .32f, c.y - s * .4f, c.x + s * .28f, c.y + s * .25f); for (k in 0..3) { val x0 = c.x + s * .28f - k * s * .14f; quadraticTo(x0 - s * .035f, c.y + s * (.36f + .04f * wave(step + k * .25f)), x0 - s * .14f, c.y + s * .25f) }; close() }
                drawPath(p, Brush.verticalGradient(listOf(col, Color(0xFFBFC6F2)), c.y - s * .4f, c.y + s * .35f), alpha = .9f); bladeEyes(c - Offset(0f, s * .02f), s * .12f); drawOval(BladeInk, c + Offset(-s * .04f, s * .09f), Size(s * .08f, s * .10f)) }
            Blade.GOLEM -> { shade(f, s * .38f, s * .10f); val col = Color(0xFF9C8F86); val c = f - Offset(0f, s * (.42f + .02f * abs(w)))
                for (m in intArrayOf(-1, 1)) { drawRoundRect(col.dim(.3f), Offset(c.x + m * s * .16f - s * .09f, c.y + s * .15f - maxOf(0f, m * w) * s * .05f), Size(s * .18f, s * .28f), CornerRadius(s * .06f)) }
                for (m in intArrayOf(-1, 1)) drawRoundRect(col.dim(.15f), Offset(c.x + m * s * .38f - s * .1f, c.y - s * .14f + m * w * s * .04f), Size(s * .2f, s * .36f), CornerRadius(s * .08f))
                drawRoundRect(Brush.linearGradient(listOf(col.warm(.3f), col, col.dim(.35f)), c - Offset(s * .32f, s * .34f), c + Offset(s * .32f, s * .2f)), c - Offset(s * .32f, s * .34f), Size(s * .64f, s * .56f), CornerRadius(s * .16f))
                for ((x, y) in listOf(-.18f to -.12f, .14f to .06f, .2f to -.24f)) drawLine(col.dim(.45f), c + Offset(x * s, y * s), c + Offset((x + .08f) * s, (y + .06f) * s), s * .02f, StrokeCap.Round)
                drawOval(Color(0xFF6FB86A), c - Offset(s * .3f, s * .40f), Size(s * .3f, s * .1f)); bladeEyes(c - Offset(0f, s * .14f), s * .13f, Color(0xFF7FE8FF)) }
            else -> { shade(f, s * .42f, s * .12f, .3f); val col = Color(0xFF5A2F7A); val c = f - Offset(0f, s * (.42f + .03f * abs(w)))
                val p = Path().apply { moveTo(c.x - s * .42f, c.y + s * .38f); cubicTo(c.x - s * .5f, c.y - s * .3f, c.x - s * .2f, c.y - s * .45f, c.x, c.y - s * .45f); cubicTo(c.x + s * .2f, c.y - s * .45f, c.x + s * .5f, c.y - s * .3f, c.x + s * .42f, c.y + s * .38f); quadraticTo(c.x, c.y + s * .46f, c.x - s * .42f, c.y + s * .38f); close() }
                drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(col.warm(.35f), col, col.dim(.4f)), c - Offset(s * .15f, s * .2f), s * .7f)); bladeEyes(c - Offset(0f, s * .08f), s * .15f, Color(0xFFFF7A5A))
                for (k in -2..2) poly(Color.White, c + Offset(k * s * .07f - s * .03f, s * .14f), c + Offset(k * s * .07f, s * .22f), c + Offset(k * s * .07f + s * .03f, s * .14f))
                val cr = c - Offset(0f, s * .44f); drawPath(Path().apply { val pts = listOf(-.2f to .04f, -.24f to -.18f, -.09f to -.06f, 0f to -.24f, .09f to -.06f, .24f to -.18f, .2f to .04f); moveTo(cr.x + pts[0].first * s, cr.y + pts[0].second * s); for (q in pts.drop(1)) lineTo(cr.x + q.first * s, cr.y + q.second * s); close() }, Color(0xFFFFC94A)); drawCircle(Color(0xFFFF5A7A), s * .04f, cr - Offset(0f, s * .05f)) }
        }
    }
}

/** A gem on the ground: blue small, green middling, purple big. */
internal fun DrawScope.drawBladeGem(c: Offset, s: Float, worth: Int, t: Float) {
    val col = if (worth >= 5) Color(0xFFC07AF0) else if (worth >= 2) Color(0xFF5ED88A) else Color(0xFF6FC8FF); val k = s * (if (worth >= 5) 1.35f else if (worth >= 2) 1.15f else 1f); val b = c - Offset(0f, s * .3f + s * .08f * wave(t * .9f + c.x * .01f))
    shade(c, k * .2f, k * .07f, .2f); poly(col.dim(.3f), b - Offset(0f, k * .3f), b + Offset(k * .2f, 0f), b + Offset(0f, k * .3f), b - Offset(k * .2f, 0f)); poly(col.warm(.3f), b - Offset(0f, k * .3f), b + Offset(0f, 0f), b - Offset(k * .2f, 0f)); poly(col, b - Offset(0f, k * .3f), b + Offset(k * .2f, 0f), b)
    drawCircle(Color.White, k * .05f, b - Offset(k * .06f, k * .12f), .85f)
}

/** Pictures for the nine things the hero can carry. */
internal fun DrawScope.drawBladeIcon(c: Offset, s: Float, kind: Int) {
    when (kind) {
        Blade.SPIN -> for (k in 0..2) withTransform({ rotate(k * 120f, c) }) { val p = Path().apply { moveTo(c.x, c.y - s * .08f); quadraticTo(c.x + s * .34f, c.y - s * .34f, c.x + s * .06f, c.y - s * .46f); quadraticTo(c.x + s * .14f, c.y - s * .26f, c.x - s * .04f, c.y - s * .06f); close() }; drawPath(p, Brush.linearGradient(listOf(Color.White, Color(0xFF9AA8C8)), c, c - Offset(0f, s * .46f))) }.also { ball(c, s * .1f, Color(0xFFE8B84A)) }
        Blade.KNIFE -> withTransform({ rotate(-45f, c) }) { poly(Brush.horizontalGradient(listOf(Color.White, Color(0xFF9AA8C8)), c.x - s * .08f, c.x + s * .08f), c - Offset(0f, s * .42f), c + Offset(s * .09f, -s * .05f), c + Offset(-s * .09f, -s * .05f)); drawRoundRect(Color(0xFFE8B84A), c + Offset(-s * .16f, -s * .06f), Size(s * .32f, s * .07f), CornerRadius(s * .03f)); drawRoundRect(Color(0xFF7A3E2A), c + Offset(-s * .05f, 0f), Size(s * .1f, s * .3f), CornerRadius(s * .04f)) }
        Blade.AURA -> { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0A0).copy(alpha = .1f), Color(0xFFFFC94A).copy(alpha = .8f), Color.Transparent), c, s * .45f), s * .45f, c); drawCircle(Color(0xFFFFC94A), s * .34f, c, style = Stroke(s * .06f)); ball(c, s * .12f, Color(0xFFFFE27A)) }
        Blade.BOLT -> poly(Brush.verticalGradient(listOf(Color(0xFFFFF7B0), Color(0xFFFFC94A)), c.y - s * .45f, c.y + s * .45f), c + Offset(s * .06f, -s * .46f), c + Offset(-s * .22f, s * .06f), c + Offset(-s * .02f, s * .06f), c + Offset(-s * .1f, s * .46f), c + Offset(s * .22f, -s * .08f), c + Offset(s * .02f, -s * .08f))
        Blade.BOMB -> { ball(c + Offset(0f, s * .06f), s * .30f, Color(0xFF3A3448)); drawLine(Color(0xFF9A6A40), c + Offset(s * .14f, -s * .2f), c + Offset(s * .26f, -s * .36f), s * .05f, StrokeCap.Round); star(c + Offset(s * .3f, -s * .4f), s * .12f, Color(0xFFFFB25E)) }
        Blade.BOOTS -> { drawRoundRect(Color(0xFF7A4A2A), c + Offset(-s * .12f, -s * .38f), Size(s * .24f, s * .5f), CornerRadius(s * .08f)); drawRoundRect(Color(0xFF8A5A30), c + Offset(-s * .12f, s * .02f), Size(s * .44f, s * .2f), CornerRadius(s * .1f)); for (k in 0..2) drawLine(Color.White, c + Offset(-s * .4f, -s * .2f + k * s * .15f), c + Offset(-s * .2f, -s * .2f + k * s * .15f), s * .04f, StrokeCap.Round, alpha = .8f) }
        Blade.HEART -> { val p = Path().apply { moveTo(c.x, c.y + s * .36f); cubicTo(c.x - s * .5f, c.y, c.x - s * .3f, c.y - s * .45f, c.x, c.y - s * .18f); cubicTo(c.x + s * .3f, c.y - s * .45f, c.x + s * .5f, c.y, c.x, c.y + s * .36f); close() }; drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF9AA8), Color(0xFFE0455A)), c - Offset(s * .12f, s * .12f), s * .5f)) }
        Blade.MAGNET -> { drawArc(Color(0xFFE0455A), 180f, 180f, false, c - Offset(s * .28f, s * .30f), Size(s * .56f, s * .56f), style = Stroke(s * .16f)); for (m in intArrayOf(-1, 1)) { drawRect(Color(0xFFE0455A), Offset(c.x + m * s * .28f - s * .08f, c.y - s * .02f), Size(s * .16f, s * .16f)); drawRect(Color(0xFFDCD6E2), Offset(c.x + m * s * .28f - s * .08f, c.y + s * .14f), Size(s * .16f, s * .12f)) } }
        Blade.SHIELD -> { val p = Path().apply { moveTo(c.x - s * .3f, c.y - s * .34f); lineTo(c.x + s * .3f, c.y - s * .34f); lineTo(c.x + s * .3f, c.y); quadraticTo(c.x + s * .25f, c.y + s * .3f, c.x, c.y + s * .42f); quadraticTo(c.x - s * .25f, c.y + s * .3f, c.x - s * .3f, c.y); close() }; drawPath(p, Brush.linearGradient(listOf(Color(0xFF8FB8FF), Color(0xFF3A62C8)), c - Offset(s * .3f, s * .3f), c + Offset(s * .3f, s * .4f))); drawPath(p, Color(0xFFE8B84A), style = Stroke(s * .05f)) }
        else -> { val p = Path().apply { moveTo(c.x, c.y + s * .3f); cubicTo(c.x - s * .4f, c.y, c.x - s * .25f, c.y - s * .36f, c.x, c.y - s * .14f); cubicTo(c.x + s * .25f, c.y - s * .36f, c.x + s * .4f, c.y, c.x, c.y + s * .3f); close() }; drawPath(p, Color(0xFF6BD86B)); drawLine(Color.White, c - Offset(s * .1f, 0f), c + Offset(s * .1f, 0f), s * .05f); drawLine(Color.White, c - Offset(0f, s * .1f), c + Offset(0f, s * .1f), s * .05f) }
    }
}

/** A curved blade spinning round the hero. */
internal fun DrawScope.drawBladeSpinner(c: Offset, s: Float, angle: Float) {
    withTransform({ rotate(angle, c) }) { drawArc(Color.White.copy(alpha = .18f), 200f, 110f, false, c - Offset(s * .9f, s * .9f), Size(s * 1.8f, s * 1.8f), style = Stroke(s * .3f, cap = StrokeCap.Round))
        val p = Path().apply { moveTo(c.x - s * .1f, c.y); quadraticTo(c.x - s * .1f, c.y - s * .55f, c.x + s * .45f, c.y - s * .45f); quadraticTo(c.x + s * .1f, c.y - s * .3f, c.x + s * .1f, c.y); close() }
        drawPath(p, Brush.linearGradient(listOf(Color.White, Color(0xFFAAB6D8), Color(0xFF6A78A0)), c - Offset(0f, s * .5f), c)); drawCircle(Color(0xFFE8B84A), s * .1f, c) }
}

/** A lantern on a post, for the edges of the field; lit at night. */
internal fun DrawScope.drawBladeLantern(f: Offset, s: Float, t: Float) {
    shade(f, s * .16f, s * .05f, .25f); stick(f, f - Offset(0f, s * .7f), s * .06f, Color(0xFF5B3A28)); val c = f - Offset(0f, s * .82f); val sway = wave(t * .4f + f.x * .01f) * 4f
    withTransform({ rotate(sway, c - Offset(0f, s * .1f)) }) { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFC266), Color(0xFFE85A3A)), c.y - s * .16f, c.y + s * .16f), c - Offset(s * .13f, s * .16f), Size(s * .26f, s * .32f), CornerRadius(s * .1f)); drawRect(Color(0xFF3B2230), c - Offset(s * .1f, s * .19f), Size(s * .2f, s * .04f)); drawRect(Color(0xFF3B2230), c + Offset(-s * .1f, s * .15f), Size(s * .2f, s * .04f))
        for (k in -1..1) drawLine(Color(0xFFB8233A), c + Offset(k * s * .07f, -s * .15f), c + Offset(k * s * .07f, s * .15f), s * .012f, alpha = .6f) }
}
