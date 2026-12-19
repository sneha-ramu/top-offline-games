package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LAYOUT ====================

private class PizzaLay(val size: Size, val wide: Boolean) {
    val w = size.width; val h = size.height
    /** The shop wall and the customer at the counter. */
    val shop = if (wide) Rect(0f, 0f, w * .34f, h) else Rect(0f, 0f, w, h * .3f)
    val counterY = if (wide) h * .62f else h * .3f
    val animal = if (wide) Offset(w * .17f, h * .48f) else Offset(w * .2f, h * .19f)
    val animalSize = if (wide) min(w * .2f, h * .34f) else min(w * .3f, h * .2f)
    val bubble = if (wide) Rect(w * .025f, h * .035f, w * .315f, h * .3f) else Rect(w * .38f, h * .02f, w * .975f, h * .265f)
    /** The pizza on its board. */
    val centre = if (wide) Offset(w * .56f, h * .5f) else Offset(w * .5f, h * .53f)
    val r = if (wide) min(w * .17f, h * .36f) else min(w * .34f, h * .19f)
    fun unit(p: Offset) = (p - centre) / r
    fun at(x: Float, y: Float) = centre + Offset(x, y) * r
    /** Where the bowls and tools wait. */
    val tray = if (wide) Rect(w * .77f, h * .04f, w * .98f, h * .96f) else Rect(w * .03f, h * .76f, w * .97f, h * .985f)
    fun bowl(k: Int): Offset = if (wide) Offset(tray.left + tray.width * (k % 2 + .5f) / 2f, tray.top + tray.height * (k / 2 + .5f) / 4f)
        else Offset(tray.left + tray.width * (k % 4 + .5f) / 4f, tray.top + tray.height * (k / 4 + .5f) / 2f)
    val bowlR = if (wide) min(tray.width / 4.1f, tray.height / 8.6f) else min(tray.width / 8.3f, tray.height / 3.9f)
    /** The oven, when it is time to bake. */
    val oven = Rect(centre.x - r * 1.45f, centre.y - r * 1.25f, centre.x + r * 1.45f, centre.y + r * 1.2f)
    val toolSpot = if (wide) Offset(tray.center.x, tray.center.y) else Offset(tray.center.x, tray.center.y)
}

// ==================== TOPPINGS ====================

private fun DrawScope.drawPizzaTopping(kind: Int, c: Offset, r: Float, turn: Float = 0f, baked: Float = 0f) {
    rotate(turn, c) {
        val shade = baked * .18f
        fun d(col: Color) = lerp(col, Color(0xFF5A2A10), shade)
        when (kind) {
            0 -> { drawCircle(d(Color(0xFF6E1616)), r * .98f, c + Offset(r * .05f, r * .08f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(d(Color(0xFFC0393A)), d(Color(0xFF8E2024))), c - Offset(r * .3f, r * .3f), r * 1.2f), r * .9f, c)
                for (k in 0 until 5) drawCircle(d(Color(0xFFF5C2A0)).copy(alpha = .8f), r * .1f, c + Offset(cos(k * 1.3f + 1f), sin(k * 1.9f)) * (r * .5f))
                drawOval(Color.White.copy(alpha = .35f), c - Offset(r * .55f, r * .6f), Size(r * .45f, r * .22f)) }
            1 -> { val cap = Path().apply { moveTo(c.x - r * .95f, c.y); cubicTo(c.x - r * .9f, c.y - r * 1.05f, c.x + r * .9f, c.y - r * 1.05f, c.x + r * .95f, c.y); close() }
                drawPath(cap, d(Color(0xFFE8D2B4))); drawPath(cap, d(Color(0xFF9C7A58)), style = Stroke(r * .1f))
                drawRoundRect(d(Color(0xFFF2E2C8)), Offset(c.x - r * .32f, c.y - r * .05f), Size(r * .64f, r * .85f), CornerRadius(r * .2f))
                drawRoundRect(d(Color(0xFF9C7A58)), Offset(c.x - r * .32f, c.y - r * .05f), Size(r * .64f, r * .85f), CornerRadius(r * .2f), style = Stroke(r * .08f)) }
            2 -> { drawCircle(Color(0xFF2A2030), r * .8f, c); drawCircle(Color(0xFF4A3A50), r * .8f, c - Offset(r * .1f, r * .1f), style = Stroke(r * .15f)); drawCircle(Color(0xFFE9C27A), r * .3f, c); drawCircle(Color.White.copy(alpha = .4f), r * .14f, c - Offset(r * .45f, r * .4f)) }
            3 -> { drawArc(d(Color(0xFF2E8A3A)), 200f, 220f, false, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .32f, cap = StrokeCap.Round))
                drawArc(d(Color(0xFF6CCB5F)), 210f, 200f, false, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .14f, cap = StrokeCap.Round)) }
            4 -> { drawCircle(d(Color(0xFFFF5A3C)), r * .95f, c); drawCircle(d(Color(0xFFFF9A7A)), r * .75f, c); drawLine(d(Color(0xFF3FA05A)), c + Offset(-r * .25f, -r * .95f), c + Offset(r * .25f, -r * .78f), r * .16f, StrokeCap.Round)
                for (k in 0 until 6) { val a = k * PI.toFloat() / 3f; drawOval(d(Color(0xFFFFD0A8)), c + Offset(cos(a), sin(a)) * (r * .45f) - Offset(r * .1f, r * .14f), Size(r * .2f, r * .28f)) }
                drawCircle(d(Color(0xFFFFB0A0)), r * .2f, c) }
            5 -> { val p = toyRounded(listOf(c + Offset(-r * .85f, r * .55f), c + Offset(0f, -r * .85f), c + Offset(r * .85f, r * .55f)), .25f)
                drawPath(p, d(Color(0xFFFFD23A))); drawPath(p, d(Color(0xFFE0A800)), style = Stroke(r * .12f)); drawLine(d(Color(0xFFFFF0A0)), c + Offset(-r * .4f, r * .25f), c + Offset(r * .4f, r * .25f), r * .1f, StrokeCap.Round) }
            6 -> { val leaf = Path().apply { moveTo(c.x - r, c.y); quadraticTo(c.x, c.y - r * .9f, c.x + r, c.y); quadraticTo(c.x, c.y + r * .9f, c.x - r, c.y); close() }
                drawPath(leaf, d(Color(0xFF3FA05A))); drawLine(d(Color(0xFF2A7A3E)), c - Offset(r * .85f, 0f), c + Offset(r * .8f, 0f), r * .08f, StrokeCap.Round); drawOval(Color.White.copy(alpha = .3f), c - Offset(r * .4f, r * .4f), Size(r * .5f, r * .2f)) }
            else -> for ((dx, dy) in listOf(-.4f to -.3f, .35f to -.35f, 0f to .1f, -.45f to .4f, .4f to .38f)) { val q = c + Offset(dx * r, dy * r)
                drawRoundRect(d(Color(0xFFFFC21E)), q - Offset(r * .26f, r * .24f), Size(r * .52f, r * .48f), CornerRadius(r * .16f)); drawCircle(Color.White.copy(alpha = .5f), r * .08f, q - Offset(r * .08f, r * .08f)) }
        }
    }
}

/** A wedge of cheese, for the order: crossed out when the customer wants none. */
private fun DrawScope.drawPizzaCheeseIcon(c: Offset, r: Float, no: Boolean) {
    val p = toyRounded(listOf(c + Offset(-r, r * .6f), c + Offset(r, r * .6f), c + Offset(r * .7f, -r * .55f)), .15f)
    drawPath(p, Color(0xFFFFD84A)); drawPath(p, Color(0xFFE0A800), style = Stroke(r * .1f))
    for ((dx, dy) in listOf(-.2f to .2f, .4f to .1f, .45f to -.2f)) drawCircle(Color(0xFFF2B800), r * .13f, c + Offset(dx * r, dy * r))
    if (no) { drawCircle(Color(0xFFE5484D), r * 1.05f, c, style = Stroke(r * .16f)); drawLine(Color(0xFFE5484D), c + Offset(-r * .74f, -r * .74f), c + Offset(r * .74f, r * .74f), r * .16f, StrokeCap.Round) }
}

// ==================== THE PIZZA ====================

private val PizzaDough = Color(0xFFF7DDA8); private val PizzaBaked = Color(0xFFE0A050)

private fun DrawScope.drawPizzaPie(s: PizzaState, c: Offset, r: Float, eat: Float = 0f, pale: Boolean = false, landing: (PizzaTop) -> Float = { 1f }) {
    val roll = if (s.stage == 0) s.roll else 1f; val rr = r * (.55f + .45f * roll); val bake = s.bake
    val dough = lerp(PizzaDough, PizzaBaked, bake)
    // What is left as it is eaten: the slices go one after another.
    val slices = if (s.cuts.isEmpty()) 1 else s.cuts.size * 2
    val gone = if (eat <= 0f) 0f else if (slices > 1) (eat * slices).toInt().toFloat() / slices * 360f else eat * 360f
    val angles = s.cuts.flatMap { listOf(it, it + 180f) }.sorted()
    val keep = Path().apply { addOval(Rect(c, rr * 1.06f)) }
    if (gone > 0f) {
        val start = angles.firstOrNull() ?: 0f
        val bite = Path().apply { moveTo(c.x, c.y); arcTo(Rect(c, rr * 1.2f), start, gone, false); close() }
        keep.op(keep, bite, PathOperation.Difference)
    }
    drawOval(Color.Black.copy(alpha = .2f), c - Offset(rr * 1.02f, rr * .9f) + Offset(rr * .04f, rr * .1f), Size(rr * 2.04f, rr * 2.04f))
    clipPath(keep) {
        // A lumpy ball of dough becomes a flat round base as it is rolled.
        val lump = (1f - roll) * rr * .08f
        val base = Path().apply { for (i in 0..36) { val a = i / 36f * 2f * PI.toFloat(); val d = rr + sin(a * 5f + 1f) * lump; val p = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
        drawPath(base, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(dough, Color.White, .25f), dough, lerp(dough, Color(0xFF8A5020), .25f + .2f * bake)), c - Offset(rr * .3f, rr * .35f), rr * 1.4f))
        if (roll >= 1f) drawCircle(lerp(dough, Color(0xFF8A5020), .18f + .25f * bake).copy(alpha = .5f), rr * .88f, c, style = Stroke(rr * .05f))
        if (bake > .3f) for (k in 0 until 9) { val a = k * .7f; drawCircle(Color(0xFF8A4A18).copy(alpha = .25f * bake), rr * .04f, c + Offset(cos(a), sin(a)) * (rr * .95f)) }
        // Sauce, in soft spoonfuls.
        clipPath(Path().apply { addOval(Rect(c, rr * .87f)) }) {
            val sauce = lerp(Color(0xFFD8352A), Color(0xFFA82418), bake * .6f)
            for (i in s.sauce) { val (x, y) = Pizza.cellXY(i); drawCircle(lerp(sauce, Color.Black, .1f), rr * .17f, c + Offset(x, y) * rr + Offset(0f, rr * .01f)) }
            for (i in s.sauce) { val (x, y) = Pizza.cellXY(i); drawCircle(sauce, rr * .155f, c + Offset(x, y) * rr) }
            for (i in s.sauce) if (i % 3 == 0) { val (x, y) = Pizza.cellXY(i); drawCircle(Color.White.copy(alpha = .18f), rr * .04f, c + Offset(x - .03f, y - .03f) * rr) }
            // Cheese: little grated strands, which melt into golden pools in the oven.
            val cheese = lerp(Color(0xFFFFF0A8), Color(0xFFFFC84A), bake)
            // A soft layer of cheese, with little grated shreds on top until it melts in the oven.
            for (i in s.cheese) { val (x, y) = Pizza.cellXY(i); drawCircle(cheese.copy(alpha = .45f + .5f * bake), rr * .15f, c + Offset(x, y) * rr) }
            for (i in s.cheese) { val (x, y) = Pizza.cellXY(i); val q = c + Offset(x, y) * rr
                if (bake < .5f) for (k in 0..1) { val a = (i * 1.7f + k * 2.6f); val d = Offset(cos(a), sin(a)) * (rr * .045f); val m = q + Offset(cos(i + k * 3f), sin(i * 1.3f + k * 2f)) * (rr * .05f)
                    drawLine(lerp(cheese, Color(0xFFE0B020), .35f).copy(alpha = 1f - 2f * bake), m - d + Offset(0f, rr * .008f), m + d + Offset(0f, rr * .008f), rr * .038f, StrokeCap.Round); drawLine(cheese.copy(alpha = 1f - 2f * bake), m - d, m + d, rr * .03f, StrokeCap.Round) }
                if (bake > 0f) { drawCircle(cheese.copy(alpha = bake.coerceIn(0f, 1f)), rr * .14f, q); if (i % 4 == 0) drawCircle(Color(0xFFE09A30).copy(alpha = .6f * bake), rr * .035f, q + Offset(rr * .04f, rr * .03f)) } }
        }
        // Toppings drop in from above, squash as they land and wobble still; each has a soft shadow on the pizza.
        for (tp in s.tops) { val k = landing(tp); val at = c + Offset(tp.x, tp.y) * rr; val tr = rr * .11f
            val fall = if (k < .3f) { val q = k / .3f; 1f - q * q } else 0f
            val wob = if (k < .3f || k >= 1f) 0f else { val q = (k - .3f) / .7f; kotlin.math.exp(-4f * q) * cos(q * 15f) }
            Rect(at + Offset(tr * .1f, tr * .35f), tr * (1f - .3f * fall)).let { Rect(it.left, it.top + it.height * .25f, it.right, it.bottom - it.height * .25f) }.let { o -> drawOval(Color.Black.copy(alpha = .2f * (1f - fall * .6f)), o.topLeft, o.size) }
            val p = at - Offset(0f, rr * .3f * fall)
            scale(1f + .3f * wob, 1f - .3f * wob, p + Offset(0f, tr)) { drawPizzaTopping(tp.kind, p, tr, tp.turn, bake) } }
        for (a in s.cuts) { val d = Offset(cos(a * PI.toFloat() / 180f), sin(a * PI.toFloat() / 180f)) * (rr * 1.05f)
            drawLine(Color(0xFF8A4A18).copy(alpha = .55f), c - d, c + d, rr * .025f); drawLine(Color.White.copy(alpha = .25f), c - d + Offset(rr * .012f, 0f), c + d + Offset(rr * .012f, 0f), rr * .008f) }
    }
    if (pale) drawOval(Color.White.copy(alpha = .3f), c - Offset(rr, rr), Size(rr * 2, rr * 2))
}

// ==================== THE KITCHEN ====================

private fun DrawScope.drawPizzaShop(lay: PizzaLay, dark: Boolean) {
    val w = size.width; val h = size.height; val m = min(w, h)
    // The kitchen wall: glazed tiles with grout and a soft shine, warm light from a lamp, a window behind the customer and a shelf.
    val wall = if (dark) Color(0xFF3D3358) else Color(0xFFFFF4E4); val tile = if (dark) Color(0xFF4A3F6A) else Color(0xFFFFE6CA)
    val sh = lay.shop; val top = lay.counterY
    val wallBottom = if (lay.wide) h else top
    drawRect(wall, Offset.Zero, Size(if (lay.wide) sh.width else w, wallBottom))
    val t = m * .075f
    for (y in 0..(wallBottom / t).toInt()) for (x in 0..((if (lay.wide) sh.width else w) / t).toInt()) {
        val o = Offset(x * t + (if (y % 2 == 0) 0f else t / 2f), y * t)
        drawRoundRect(if ((x + y) % 3 == 0) tile else lerp(wall, tile, .5f), o + Offset(t * .04f, t * .04f), Size(t * .92f, t * .92f), CornerRadius(t * .12f))
        drawRoundRect(Color.White.copy(alpha = if (dark) .04f else .35f), o + Offset(t * .12f, t * .1f), Size(t * .4f, t * .12f), CornerRadius(t * .06f)) }
    // The window, framing the customer: sky, a hill, a cloud, and striped curtains.
    val win = if (lay.wide) Rect(sh.width * .12f, h * .33f, sh.width * .88f, h * .6f) else Rect(w * .03f, h * .045f, w * .36f, top - h * .035f)
    drawRoundRect(Color.Black.copy(alpha = .12f), win.topLeft + Offset(0f, m * .01f), win.size, CornerRadius(m * .04f))
    drawRoundRect(Color.White, win.topLeft - Offset(m * .012f, m * .012f), Size(win.width + m * .024f, win.height + m * .024f), CornerRadius(m * .045f))
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1E1A44), Color(0xFF4A3A7A)) else listOf(Color(0xFF8ED2FF), Color(0xFFD8F1FF)), win.top, win.bottom), win.topLeft, win.size, CornerRadius(m * .04f))
    if (dark) for (k in 0 until 7) drawCircle(Color.White.copy(alpha = .7f), m * .004f, Offset(win.left + win.width * scatter(k, 3), win.top + win.height * .5f * scatter(k, 5)))
    else drawPuffCloud(Offset(win.left + win.width * .7f, win.top + win.height * .25f), win.width * .09f, Color.White)
    drawOval(if (dark) Color(0xFF2E4A52) else Color(0xFF9ED98A), Offset(win.left - win.width * .2f, win.bottom - win.height * .28f), Size(win.width * 1.4f, win.height * .6f))
    for (side in listOf(0, 1)) { val cx = if (side == 0) win.left else win.right; val cw = win.width * .2f
        val cur = Path().apply { moveTo(cx - cw * .1f, win.top - m * .01f); lineTo(cx + (if (side == 0) cw else -cw), win.top - m * .01f); quadraticTo(cx + (if (side == 0) cw * .2f else -cw * .2f), win.center.y, cx + (if (side == 0) cw * .5f else -cw * .5f), win.bottom); lineTo(cx - (if (side == 0) cw * .1f else -cw * .1f), win.bottom); close() }
        drawPath(cur, if (dark) Color(0xFF9A5A8A) else Color(0xFFFF8A8A)); drawPath(cur, Color.White.copy(alpha = .25f), style = Stroke(m * .006f)) }
    drawRoundRect(if (dark) Color(0xFF6A5A8A) else Color(0xFFE0B080), Offset(win.left - m * .02f, win.top - m * .022f), Size(win.width + m * .04f, m * .016f), CornerRadius(m * .008f))
    // A shelf with jars and a little pot of basil (in the wide shop it sits above the window; on phones, it is the top of the window).
    if (lay.wide) { val sy = h * .3f
        drawRoundRect(Color(0xFFB8804A), Offset(sh.width * .08f, sy), Size(sh.width * .84f, h * .012f), CornerRadius(h * .004f))
        for (k in 0 until 4) { val jx = sh.width * (.18f + .2f * k); val jw = sh.width * .1f; val jh = h * (.035f + .01f * (k % 2))
            drawRoundRect(Color.White.copy(alpha = .7f), Offset(jx - jw / 2, sy - jh), Size(jw, jh), CornerRadius(jw * .25f))
            drawRoundRect(listOf(Color(0xFFE5484D), Color(0xFFFFC21E), Color(0xFF6CCB5F), Color(0xFFB07A5A))[k], Offset(jx - jw * .4f, sy - jh * .7f), Size(jw * .8f, jh * .62f), CornerRadius(jw * .2f))
            drawRoundRect(Color(0xFFB8804A), Offset(jx - jw * .45f, sy - jh - h * .008f), Size(jw * .9f, h * .01f), CornerRadius(h * .004f)) } }
    // A hanging lamp, and the warm pool of light it throws.
    val lamp = if (lay.wide) Offset(sh.width * .5f, 0f) else Offset(w * .67f, 0f)
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE9B0).copy(alpha = if (dark) .18f else .35f), Color.Transparent), lamp + Offset(0f, m * .2f), m * .55f), Offset.Zero, Size(if (lay.wide) sh.width else w, wallBottom))
    // The counter: a wooden front with planks under a bright top edge.
    if (lay.wide) {
        drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF6A4A5A) else Color(0xFFD9955A), if (dark) Color(0xFF4A3248) else Color(0xFFB0703E)), top, h), Offset(0f, top), Size(sh.width, h - top))
        for (k in 1 until 6) drawLine(Color.Black.copy(alpha = .1f), Offset(sh.width * k / 6f, top + h * .05f), Offset(sh.width * k / 6f, h), m * .004f)
        drawRect(Color.Black.copy(alpha = .14f), Offset(sh.right, 0f), Size(w * .008f, h))
    } else {
        drawRect(if (dark) Color(0xFF5A4A72) else Color(0xFFFFD9A8), Offset(0f, top - h * .02f), Size(w, h * .03f))
        drawRect(Color.Black.copy(alpha = .14f), Offset(0f, top + h * .01f), Size(w, h * .008f))
    }
    // Bunting along the top of the shop.
    drawToyBunting(0f, if (lay.wide) sh.width else w, if (lay.wide) h * .015f else h * .006f, h * .02f, m * .045f, 0f, if (dark) .35f else 0f)
    // The wooden work top where the pizza is made.
    val work = Rect(if (lay.wide) lay.shop.right else 0f, if (lay.wide) 0f else top + h * .01f, if (lay.wide) w else w, h)
    drawRect(Brush.verticalGradient(listOf(lerp(Color(0xFFC98E58), Color(0xFF2A1830), if (dark) .45f else 0f), lerp(Color(0xFFA06A3E), Color(0xFF2A1830), if (dark) .45f else 0f)), work.top, work.bottom), work.topLeft, work.size)
    for (i in 0 until 12) { val y = work.top + work.height * (i + .5f) / 12f; drawLine(Color.Black.copy(alpha = .07f), Offset(work.left, y), Offset(work.right, y + h * .004f), h * .003f)
        for (k in 0 until 3) { val gx = work.left + work.width * scatter(i * 3 + k, 11); drawLine(Color.Black.copy(alpha = .05f), Offset(gx, y + h * .006f), Offset(gx + work.width * .12f, y + h * .009f), h * .002f) } }
    // A dusting of flour, a towel, and soft shade at the edges of the work top.
    for (k in 0 until 40) drawCircle(Color.White.copy(alpha = .25f + .25f * scatter(k, 7)), m * (.003f + .004f * scatter(k, 9)), Offset(lay.centre.x + (scatter(k, 13) - .5f) * lay.r * 3.2f, lay.centre.y + (scatter(k, 17) - .5f) * lay.r * 2.8f))
    if (!lay.wide) { val tw = Rect(w * .82f, work.top + h * .03f, w * 1.02f, work.top + h * .12f)
        drawRoundRect(Color(0xFFFFFFFF), tw.topLeft, tw.size, CornerRadius(m * .015f))
        for (k in 0 until 3) drawRect(Color(0xFFE5484D).copy(alpha = .8f), Offset(tw.left, tw.top + tw.height * (.2f + .25f * k)), Size(tw.width, tw.height * .08f)) }
    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .16f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .16f)), work.left, work.right), work.topLeft, work.size)
    // A pot of basil and a pepper mill at the back of the work top, so the kitchen has things in it.
    run { val px = if (lay.wide) work.left + work.width * .08f else w * .1f; val py = if (lay.wide) h * .14f else work.top + h * .085f; val pr = m * .045f
        drawToyShadow(Offset(px, py + pr * .9f), pr * 2.4f, pr * .6f, .25f)
        for (k in 0 until 7) { val a = -PI.toFloat() / 2 + (k - 3) * .42f; val tip = Offset(px, py - pr * .2f) + Offset(cos(a), sin(a)) * (pr * 1.25f)
            drawOval(if (k % 2 == 0) Color(0xFF3FA05A) else Color(0xFF6CCB5F), Offset((px + tip.x) / 2 - pr * .28f, (py - pr * .2f + tip.y) / 2 - pr * .22f), Size(pr * .56f, pr * .44f)) }
        drawPath(Path().apply { moveTo(px - pr * .7f, py - pr * .15f); lineTo(px + pr * .7f, py - pr * .15f); lineTo(px + pr * .52f, py + pr * .9f); lineTo(px - pr * .52f, py + pr * .9f); close() },
            Brush.horizontalGradient(listOf(Color(0xFFB0502A), Color(0xFFE88A5A), Color(0xFFC0603A)), px - pr * .7f, px + pr * .7f))
        drawRoundRect(Color(0xFFD9704A), Offset(px - pr * .78f, py - pr * .3f), Size(pr * 1.56f, pr * .3f), CornerRadius(pr * .1f))
        val mx = if (lay.wide) work.left + work.width * .07f else w * .085f; val my = if (lay.wide) h * .84f else work.top + h * .25f
        drawToyShadow(Offset(mx, my + pr * 1.1f), pr * 1.6f, pr * .45f, .25f)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF5A3A22), Color(0xFF9A6A3E), Color(0xFF6A4428)), mx - pr * .35f, mx + pr * .35f), Offset(mx - pr * .35f, my - pr * .9f), Size(pr * .7f, pr * 2f), CornerRadius(pr * .3f))
        drawCircle(Color(0xFFC0C6CC), pr * .16f, Offset(mx, my - pr * 1.02f)); drawLine(Color.White.copy(alpha = .35f), Offset(mx - pr * .18f, my - pr * .7f), Offset(mx - pr * .18f, my + pr * .8f), pr * .08f, StrokeCap.Round) }
    drawRect(Color.White.copy(alpha = if (dark) .06f else .18f), work.topLeft, Size(work.width, h * .006f))
    // A round wooden board under the pizza, with a handle.
    val c = lay.centre; val rb = lay.r * 1.16f
    drawToyShadow(c + Offset(rb * .05f, rb * .12f), rb * 2.2f, rb * 2.1f, .28f)
    drawRoundRect(Color(0xFFB8804A), Offset(c.x + rb * .85f, c.y - rb * .12f), Size(rb * .5f, rb * .24f), CornerRadius(rb * .12f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF0C890), Color(0xFFD9A060), Color(0xFFB8804A)), c - Offset(rb * .3f, rb * .3f), rb * 1.4f), rb, c)
    drawCircle(Color(0xFF8A5A32).copy(alpha = .4f), rb, c, style = Stroke(rb * .02f))
    drawCircle(Color(0xFF8A5A32).copy(alpha = .15f), rb * .7f, c, style = Stroke(rb * .01f))
}

/** The shop counter, the customer behind it and their order in a bubble. */
private fun DrawScope.drawPizzaCustomer(s: PizzaState, lay: PizzaLay, t: Float, cheerK: Float, walk: Float, dark: Boolean) {
    val a = lay.animal + Offset(-walk * lay.size.width * .5f, 0f)
    val blink = (t % 3.7f) > 3.5f
    drawTotAnimal(s.customer, a, lay.animalSize, if (cheerK > 0f) 1 else if (blink) 2 else 0)
    // The counter in front of them.
    val cy = if (lay.wide) lay.counterY else lay.counterY - lay.size.height * .045f
    val cw = if (lay.wide) Rect(0f, cy, lay.shop.width, cy + lay.size.height * .05f) else Rect(0f, cy, lay.size.width * .38f, cy + lay.size.height * .03f)
    drawRoundRect(if (dark) Color(0xFF8A5A9A) else Color(0xFFFF8A5A), cw.topLeft, cw.size, CornerRadius(cw.height * .3f))
    drawRect(Color.White.copy(alpha = .3f), cw.topLeft, Size(cw.width, cw.height * .2f))
    if (walk > .02f || s.stage == 6 && cheerK == 0f) return
    // The order: what they would like, in pictures.
    val b = lay.bubble
    drawRoundRect(Color.Black.copy(alpha = .12f), b.topLeft + Offset(0f, b.height * .04f), b.size, CornerRadius(b.height * .22f))
    drawRoundRect(Color.White, b.topLeft, b.size, CornerRadius(b.height * .22f))
    val tail = if (lay.wide) Path().apply { moveTo(b.center.x - b.width * .05f, b.bottom - 2f); lineTo(b.center.x, b.bottom + b.height * .18f); lineTo(b.center.x + b.width * .08f, b.bottom - 2f); close() }
        else Path().apply { moveTo(b.left + 2f, b.center.y - b.height * .1f); lineTo(b.left - b.width * .08f, b.center.y + b.height * .12f); lineTo(b.left + 2f, b.center.y + b.height * .12f); close() }
    drawPath(tail, Color.White)
    // Every topping they want is a big picture on its own little plate, grouped by kind; cheese (or no cheese) at the end.
    val cells = (0 until Pizza.KINDS).flatMap { k -> List(s.order[k]) { k } } + listOf(-1)
    val inner = Rect(b.left + b.width * .05f, b.top + b.height * .08f, b.right - b.width * .05f, b.bottom - b.height * .08f)
    var cols = 1; var cell = 0f
    for (c in 1..cells.size) { val rws = (cells.size + c - 1) / c; val sz = min(inner.width / c, inner.height / rws); if (sz > cell) { cell = sz; cols = c } }
    val rws = (cells.size + cols - 1) / cols; val ox = inner.left + (inner.width - cell * cols) / 2f; val oy = inner.top + (inner.height - cell * rws) / 2f
    val have = Pizza.counts(s)
    for ((i, k) in cells.withIndex()) {
        val q = Offset(ox + cell * (i % cols + .5f), oy + cell * (i / cols + .5f)); val ir = cell * .36f
        val tint = when (k) { -1 -> Color(0xFFFFF3C4); 0, 4 -> Color(0xFFFFE3DE); 3, 6 -> Color(0xFFE2F4DC); 2 -> Color(0xFFEDE6F2); 5, 7 -> Color(0xFFFFF3C4); else -> Color(0xFFF6EDE2) }
        drawCircle(tint, cell * .46f, q); drawCircle(lerp(tint, Color.Black, .08f), cell * .46f, q, style = Stroke(cell * .025f))
        if (k < 0) drawPizzaCheeseIcon(q, ir * .95f, !s.wantsCheese) else drawPizzaTopping(k, q, ir, (i * 37 % 50 - 25).toFloat())
        // A green tick when there are enough of this kind on the pizza (shown on the last picture of the kind).
        val lastOfKind = k >= 0 && cells.getOrNull(i + 1) != k
        if (lastOfKind && s.stage >= 3 && have[k] == s.order[k]) { val tc = q + Offset(cell * .3f, -cell * .3f); val tr = cell * .15f
            drawCircle(Color.White, tr * 1.2f, tc); drawCircle(Color(0xFF3FA05A), tr, tc)
            drawPath(Path().apply { moveTo(tc.x - tr * .5f, tc.y); lineTo(tc.x - tr * .1f, tc.y + tr * .4f); lineTo(tc.x + tr * .55f, tc.y - tr * .45f) }, Color.White, style = Stroke(tr * .3f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
    if (cheerK > 0f) for (k in 0 until s.served.lastOrNull().let { it ?: 3 }) { val hp = a + Offset((k - 1) * lay.animalSize * .3f, -lay.animalSize * (.55f + .2f * cheerK) - abs(sin(t * 4f + k)) * lay.animalSize * .05f)
        drawPath(toyShapePath(4, hp, lay.animalSize * .1f * cheerK), Color(0xFFFF5A7A)) }
}

private fun DrawScope.drawPizzaBowl(c: Offset, r: Float, kind: Int, dark: Boolean) {
    drawToyShadow(c + Offset(0f, r * .62f), r * 2.3f, r * .6f, .3f)
    val rim = Rect(c.x - r, c.y - r * .35f, c.x + r, c.y + r * .35f)
    val body = Path().apply { moveTo(rim.left, c.y); cubicTo(rim.left, c.y + r * .95f, rim.right, c.y + r * .95f, rim.right, c.y); close() }
    val col = listOf(Color(0xFF7FC8F0), Color(0xFFFFB3C4), Color(0xFFB7E3A0), Color(0xFFFFD27A))[kind % 4]
    drawPath(body, Brush.verticalGradient(listOf(col, lerp(col, Color.Black, .2f)), c.y, c.y + r * .8f))
    drawOval(lerp(col, Color.White, .5f), rim.topLeft, rim.size)
    drawOval(lerp(col, Color.Black, .25f), rim.topLeft + Offset(r * .1f, r * .06f), Size(rim.width - r * .2f, rim.height - r * .12f))
    // Heaped up: a back row, then a front row standing a little proud of the rim.
    for ((dx, dy) in listOf(-.45f to -.12f, .4f to -.14f, 0f to -.24f, -.22f to -.02f, .2f to -.04f)) drawPizzaTopping(kind, c + Offset(dx * r, dy * r - r * .05f), r * .34f, dx * 90f)
    for ((dx, dy) in listOf(-.5f to .06f, 0f to .1f, .5f to .06f)) drawPizzaTopping(kind, c + Offset(dx * r, dy * r - r * .12f), r * .34f, dx * 70f + 20f)
    drawArc(lerp(col, Color.White, .55f), 10f, 160f, false, rim.topLeft, rim.size, style = Stroke(r * .1f))
    drawOval(Color.White.copy(alpha = .45f), Offset(c.x - r * .72f, c.y + r * .2f), Size(r * .34f, r * .16f))
}

private fun DrawScope.drawPizzaPin(c: Offset, r: Float, turn: Float = 0f) {
    rotate(turn, c) {
        for (s in listOf(-1f, 1f)) drawRoundRect(Color(0xFFB8804A), Offset(c.x + s * r * 1.05f - r * .2f, c.y - r * .11f), Size(r * .4f, r * .22f), CornerRadius(r * .1f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF5D4A0), Color(0xFFD9A060), Color(0xFFB07A48)), c.y - r * .18f, c.y + r * .18f), Offset(c.x - r * .85f, c.y - r * .18f), Size(r * 1.7f, r * .36f), CornerRadius(r * .1f))
        drawLine(Color.White.copy(alpha = .5f), c + Offset(-r * .7f, -r * .09f), c + Offset(r * .7f, -r * .09f), r * .05f, StrokeCap.Round)
    }
}

private fun DrawScope.drawPizzaSpoon(c: Offset, r: Float, cheese: Boolean) {
    if (cheese) { // A grater full of cheese.
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFE8ECF2), Color(0xFFA8B0BE)), c.x - r * .5f, c.x + r * .5f), Offset(c.x - r * .5f, c.y - r * .7f), Size(r, r * 1.3f), CornerRadius(r * .15f))
        for (y in 0..3) for (x in 0..2) drawOval(Color(0xFF6A7080), Offset(c.x - r * .35f + x * r * .28f, c.y - r * .5f + y * r * .28f), Size(r * .14f, r * .08f))
        drawRoundRect(Color(0xFF3A8EF0), Offset(c.x - r * .3f, c.y - r * .95f), Size(r * .6f, r * .25f), CornerRadius(r * .12f))
        drawPizzaCheeseIcon(c + Offset(r * .5f, r * .5f), r * .4f, false)
    } else {
        rotate(-35f, c) { drawRoundRect(Color(0xFFB8804A), Offset(c.x - r * .08f, c.y - r * 1.1f), Size(r * .16f, r * 1.1f), CornerRadius(r * .08f))
            drawOval(Color(0xFFB8804A), Offset(c.x - r * .38f, c.y - r * .1f), Size(r * .76f, r * .6f)); drawOval(Color(0xFFD8352A), Offset(c.x - r * .3f, c.y), Size(r * .6f, r * .38f)) }
    }
}

private fun DrawScope.drawPizzaOven(lay: PizzaLay, s: PizzaState, t: Float, door: Float, dark: Boolean) {
    val o = lay.oven; val c = Offset(o.center.x, o.top + o.height * .58f)
    // A round brick oven with a glowing mouth.
    val dome = Path().apply { moveTo(o.left, o.bottom); lineTo(o.left, c.y); cubicTo(o.left, o.top - o.height * .1f, o.right, o.top - o.height * .1f, o.right, c.y); lineTo(o.right, o.bottom); close() }
    drawToyShadow(Offset(o.center.x, o.bottom), o.width * 1.05f, o.height * .1f, .3f)
    drawPath(dome, Brush.verticalGradient(listOf(Color(0xFFE07A52), Color(0xFFB8503A)), o.top, o.bottom))
    clipPath(dome) { val bh = o.height * .09f
        for (row in 0 until 13) for (k in 0 until 9) { val x = o.left + (k + (row % 2) * .5f) * o.width / 8f; val y = o.top + row * bh
            drawRoundRect(Color(0xFF8A3A2A).copy(alpha = .35f), Offset(x - o.width / 16f, y), Size(o.width / 8f - o.width * .01f, bh - o.height * .012f), CornerRadius(bh * .2f), style = Stroke(o.height * .006f)) } }
    drawPath(dome, Color(0xFF6A2A1E).copy(alpha = .5f), style = Stroke(o.width * .01f))
    // The mouth: warm fire light inside, the pizza baking on the stone.
    val m = Rect(c.x - o.width * .32f, c.y - o.height * .2f, c.x + o.width * .32f, c.y + o.height * .3f)
    val mouth = Path().apply { moveTo(m.left, m.bottom); lineTo(m.left, m.center.y); cubicTo(m.left, m.top - m.height * .2f, m.right, m.top - m.height * .2f, m.right, m.center.y); lineTo(m.right, m.bottom); close() }
    val flick = .8f + .2f * sin(t * 9f) * sin(t * 5.3f)
    drawPath(mouth, Brush.verticalGradient(listOf(Color(0xFF2A1010), if (s.inOven) lerp(Color(0xFF6A2010), Color(0xFFFF8A3D), flick * .7f) else Color(0xFF4A1A10)), m.top, m.bottom))
    if (s.inOven) {
        for (k in 0 until 4) { val fx = m.left + m.width * (.2f + .2f * k); val fh = m.height * (.25f + .12f * sin(t * 7f + k * 2f)); drawOval(Color(0xFFFFB03A).copy(alpha = .55f), Offset(fx - m.width * .06f, m.bottom - fh - m.height * .3f), Size(m.width * .12f, fh)) }
        drawPizzaPie(s, Offset(m.center.x, m.bottom - m.height * .2f), m.width * .3f)
    }
    drawPath(mouth, Color(0xFF3A1A10), style = Stroke(o.width * .02f))
    // The timer: a round dial whose hand goes once round; a bell rings at the top.
    val tc = Offset(o.center.x, o.top + o.height * .12f); val tr = o.width * .13f
    drawCircle(Color.Black.copy(alpha = .2f), tr, tc + Offset(0f, tr * .1f)); drawCircle(Color(0xFFFFF6E9), tr, tc); drawCircle(Color(0xFFE5484D), tr, tc, style = Stroke(tr * .14f))
    drawArc(Color(0xFFFFC93C), -90f, 360f * s.bake, true, tc - Offset(tr * .78f, tr * .78f), Size(tr * 1.56f, tr * 1.56f))
    for (k in 0 until 12) { val a = k * 30f * PI.toFloat() / 180f; drawLine(Color(0xFF7A3E8E).copy(alpha = .5f), tc + Offset(cos(a), sin(a)) * (tr * .7f), tc + Offset(cos(a), sin(a)) * (tr * .82f), tr * .05f) }
    val ha = (-90f + 360f * s.bake) * PI.toFloat() / 180f; drawLine(Color(0xFF3F1B45), tc, tc + Offset(cos(ha), sin(ha)) * (tr * .7f), tr * .1f, StrokeCap.Round); drawCircle(Color(0xFF3F1B45), tr * .12f, tc)
    if (door > 0f) drawRect(Color(0xFFFFE0A0).copy(alpha = .3f * door), o.topLeft, o.size)
}

// ==================== SCREEN ====================

@Composable
internal fun PizzaGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PizzaBoard(game, state, store, endless) }
}

private class PizzaHeld(val kind: Int, var at: Offset, val turn: Float)

@Composable
private fun PizzaBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PizzaState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Pizza.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: Pizza.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val sprites = remember(session) { MatchSprites() }
    var frame by remember(session) { mutableLongStateOf(0L) }; val start = remember(session) { calmNanos() }
    var held by remember(session) { mutableStateOf<PizzaHeld?>(null) }; var tool by remember(session) { mutableStateOf<Offset?>(null) }
    var swipe by remember(session) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    val eat = remember(session) { Animatable(0f) }; val cheerK = remember(session) { Animatable(0f) }; val walk = remember(session) { Animatable(if (saved == null) 1f else 0f) }
    val toOven = remember(session) { Animatable(if (now.stage == 4) 1f else 0f) }; val slide = remember(session) { Animatable(0f) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var eating by remember(session) { mutableStateOf(false) }
    val rng = remember(session) { Random(calmNanos().toInt()) }; val voice = remember(session) { CalmVoice(store, 90_000_000L) }
    var lastTick by remember(session) { mutableIntStateOf(-1) }; var board by remember(session) { mutableStateOf(Size.Zero) }
    val landed = remember(session) { HashMap<PizzaTop, Long>() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }

    LaunchedEffect(session) {
        walk.animateTo(0f, tween(700, easing = FastOutSlowInEasing)); store.playClip("pizza_bell.wav", 0, .5f)
        var last = withFrameNanos { it }
        while (true) {
            val t = withFrameNanos { it }; val dt = ((t - last) / 1e9f).coerceIn(0f, .05f); last = t; frame = t
            if (now.stage == 4 && now.inOven) {
                val s2 = Pizza.baking(now, dt); now = s2
                val sec = (s2.bake * Pizza.BAKE_SECONDS).toInt(); if (sec != lastTick && s2.inOven) { lastTick = sec; store.playClip("pizza_tick.wav", 0, .35f) }
                if (!s2.inOven) { store.playClip("pizza_ding.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout(listOf("Ding!", "Just right!", "Smells yummy!")[s2.seed % 3]); scope.launch { toOven.animateTo(.0f, tween(500)) } }
            }
        }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null } }

    /** The customer eats, smiles and says thank you; then the next one comes in. */
    fun serveIt(lay: PizzaLay) {
        if (eating) return; eating = true; val s = now
        scope.launch {
            slide.snapTo(0f); slide.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
            val bites = if (s.cuts.isEmpty()) 3 else s.cuts.size * 2
            for (k in 1..bites) { store.playClip("pizza_munch_${1 + k % 2}.wav", rng.nextInt(-1, 2), .6f); eat.animateTo(k / bites.toFloat(), tween((1100 / bites).coerceAtLeast(160))); delay(80) }
            val happy = Pizza.happiness(s); store.playClip(totAnimalVoice(s.customer), 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            cheerK.animateTo(1f, tween(300)); shout(listOf("Yum!", "Thank you!", "Delicious!")[happy - 1])
            sparks.totConfetti(lay.animal, lay.animalSize * .15f, happy + 1); store.playClip(if (happy == 3) "tot_yay.wav" else "tot_star.wav", 0, .55f)
            delay(1200)
            val s2 = Pizza.serve(s, Random.nextInt(1, 1_000_000))
            if (Pizza.won(s2)) { now = s2; finished = true; delay(300); store.recordVaultWin(game, s2.served.sum() * 10, "Pizza party!", Pizza.stars(s2)); return@launch }
            if (endless) store.updateVaultBestScore(game, s2.done)
            walk.animateTo(-1f, tween(500)); now = s2; eat.snapTo(0f); slide.snapTo(0f); cheerK.snapTo(0f); toOven.snapTo(0f); lastTick = -1
            walk.snapTo(1f); walk.animateTo(0f, tween(650, easing = FastOutSlowInEasing)); store.playClip("pizza_bell.wav", 0, .5f); eating = false
        }
    }

    GameTable(
        ratio = { wide -> if (wide) 1.6f else .74f },
        top = { m, _ ->
            val line = listOf("Roll the dough", "Spread the sauce", "Add the cheese", "Add the toppings", "Bake it", "Slice it", "Serve it")[now.stage]
            if (endless) GoalCard(m, "Endless  ·  Customer ${now.done + 1}", line, Pizza.progress(now), "${now.done}", "served")
            else GoalCard(m, "Level $level  ·  Pizza ${(now.served.size + 1).coerceAtMost(now.need)} of ${now.need}", line, Pizza.progress(now), "${now.need}", "pizzas")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = hint == null && now.stage < 6) { store.playTap(); hint = Pizza.hint(now); if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp).onSizeChanged { board = Size(it.width.toFloat(), it.height.toFloat()) }) {
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize()) { val img = sprites.get("shop$dark$wide", size.width.toInt(), size.height.toInt()) { drawPizzaShop(PizzaLay(size, wide), dark) }; putSprite(img, center, size.width, size.height) }
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A pizza kitchen. " + (Pizza.hint(now) ?: "The customer is eating.") }
                    .pointerInput(session, wide) {
                        awaitPointerEventScope {
                            var last: Offset? = null; var down: Offset? = null
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                val lay = PizzaLay(Size(size.width.toFloat(), size.height.toFloat()), wide); val s = now; val p = ch.position
                                if (eating || walk.value != 0f) { ch.consume(); continue }
                                if (ch.changedToDown()) {
                                    last = p; down = p
                                    when (s.stage) {
                                        3 -> {
                                            val b = (0 until Pizza.KINDS).firstOrNull { (lay.bowl(it) - p).getDistance() < lay.bowlR * 1.15f }
                                            if (b != null) { held = PizzaHeld(b, p, rng.nextFloat() * 360f); store.playClip("tot_pick.wav", rng.nextInt(-1, 2), .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                            else { val u = lay.unit(p); val i = s.tops.indices.reversed().firstOrNull { val tp = s.tops[it]; hypot(tp.x - u.x, tp.y - u.y) < .16f }
                                                if (i != null) { held = PizzaHeld(s.tops[i].kind, p, s.tops[i].turn); now = Pizza.lift(s, i); store.playClip("tot_pick.wav", 2, .5f) } }
                                        }
                                        4 -> if (lay.oven.contains(p)) {
                                            val s2 = Pizza.oven(s); if (s2 != s) { now = s2; store.playClip("pizza_oven.wav", if (s2.inOven) 0 else 2, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); lastTick = -1 } }
                                        else -> Unit
                                    }
                                    if (s.stage in 0..2 && (p - lay.centre).getDistance() < lay.r * 1.3f) tool = p
                                    ch.consume()
                                } else if (ch.pressed) {
                                    val a = last ?: p
                                    when (s.stage) {
                                        0 -> { tool = p; val d = (p - a).getDistance(); if (d > 0f && (p - lay.centre).getDistance() < lay.r * 1.4f) { val s2 = Pizza.rollBy(s, d / (lay.r * 9f)); now = s2; voice.play("pizza_roll.wav", rng.nextInt(-1, 2), .45f)
                                            if (s2.stage == 1) { store.playClip("tot_star.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Nice and flat!"); sparks.burst(lay.centre, Color(0xFFFFF1D0), lay.r * .2f, 12, .7f); tool = null } } }
                                        1, 2 -> { tool = p; val cells = HashSet<Int>(); val steps = ((p - a).getDistance() / (lay.r * .05f)).toInt().coerceIn(1, 20)
                                            for (k in 0..steps) { val u = lay.unit(a + (p - a) * (k / steps.toFloat())); for (i in Pizza.inside) { val (x, y) = Pizza.cellXY(i); if (hypot(x - u.x, y - u.y) < .24f) cells += i } }
                                            val s2 = Pizza.spread(s, cells); if (s2.sauce.size + s2.cheese.size > s.sauce.size + s.cheese.size) { now = s2; voice.play(if (s.stage == 1) voice.pick("pizza_sauce", 3, rng) else "pizza_cheese.wav", rng.nextInt(-1, 2), .45f)
                                                if (s.stage == 2 && rng.nextInt(3) == 0) sparks.burst(p, Color(0xFFFFE680), lay.r * .06f, 3, .3f) } }
                                        3 -> held?.let { it.at = p }
                                        5 -> swipe = (down ?: p) to p
                                        else -> Unit
                                    }
                                    last = p; ch.consume()
                                } else {
                                    when (s.stage) {
                                        3 -> held?.let { h -> val u = lay.unit(p); val s2 = Pizza.drop(now, h.kind, u.x, u.y, h.turn)
                                            if (s2 !== now) { now = s2; landed[s2.tops.last()] = frame; scope.launch { delay(120); sparks.burst(p, Color(0xFFFFF1D6), lay.r * .06f, 5, .35f) }; store.playClip("pizza_plop_${1 + rng.nextInt(3)}.wav", rng.nextInt(-1, 2), .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (Pizza.counts(s2)[h.kind] == s2.order[h.kind] && s2.order[h.kind] > 0) sparks.burst(p, Color(0xFF6CCB5F), lay.r * .1f, 6, .5f) }
                                            else store.playClip("tot_pat.wav", 0, .5f)
                                            held = null }
                                        5 -> { val sw = swipe; swipe = null
                                            if (sw != null) { val (a, b) = sw; val len = (b - a).getDistance(); val d = b - a; val n = Offset(-d.y, d.x) / len.coerceAtLeast(1f)
                                                val off = abs((lay.centre - a).x * n.x + (lay.centre - a).y * n.y)
                                                if (len > lay.r * .8f && off < lay.r * .45f) { val s2 = Pizza.cut(s, atan2(d.y, d.x) * 180f / PI.toFloat()); if (s2 !== s) { now = s2; store.playClip("pizza_cut.wav", rng.nextInt(-1, 2), .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } } } }
                                        else -> Unit
                                    }
                                    tool = null; last = null; down = null; ch.consume()
                                }
                            }
                        }
                    }
            ) {
                val tn = frame; val t = (tn - start).coerceAtLeast(0L) / 1e9f; val s = now; val lay = PizzaLay(size, wide); val dk = Look.dark
                drawPizzaCustomer(s, lay, t, cheerK.value, walk.value, dk)
                // The pizza: on its board, sliding into the oven, or across to the customer.
                val ov = toOven.value
                if (s.stage == 4 || ov > 0f) drawPizzaOven(lay, s, t, 0f, dk)
                if (!(s.stage == 4 && s.inOven)) {
                    val slideTo = lay.animal + Offset(lay.animalSize * .3f, lay.animalSize * .35f); val sk = slide.value
                    val c = lay.centre + (slideTo - lay.centre) * sk; val r = lay.r * (1f - .55f * sk)
                    drawPizzaPie(s, c, r, eat.value, landing = { tp -> landed[tp]?.let { ((tn - it) / 4.5e8f).coerceIn(0f, 1f) } ?: 1f })
                }
                // Tools at work under the finger.
                tool?.let { f -> when (s.stage) { 0 -> drawPizzaPin(f, lay.r * .7f, sin(t * 6f) * 4f); 1 -> drawPizzaSpoon(f + Offset(lay.r * .1f, -lay.r * .05f), lay.r * .28f, false); 2 -> drawPizzaSpoon(f + Offset(lay.r * .1f, -lay.r * .25f), lay.r * .28f, true); else -> Unit } }
                // The bowls of toppings, or the tool for this step.
                when (s.stage) {
                    3 -> for (k in 0 until Pizza.KINDS) drawPizzaBowl(lay.bowl(k), lay.bowlR, k, dk)
                    0 -> if (tool == null) drawPizzaPin(lay.centre + Offset(0f, lay.r * (.75f + .05f * sin(t * 3f))), lay.r * .7f, 0f)
                    1, 2 -> if (tool == null) drawPizzaSpoon(lay.toolSpot, lay.r * .4f, s.stage == 2)
                    5 -> { val sp = lay.toolSpot; val rr = lay.r * .32f // A pizza wheel.
                        drawRoundRect(Color(0xFFE5484D), Offset(sp.x - rr * .12f, sp.y - rr * 1.6f), Size(rr * .24f, rr * 1.1f), CornerRadius(rr * .12f))
                        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF0F2F6), Color(0xFF9AA0AE)), sp - Offset(rr * .2f, rr * .2f), rr), rr * .6f, sp); drawCircle(Color(0xFF6A7080), rr * .15f, sp) }
                    else -> Unit
                }
                held?.let { h -> val hp = h.at + Offset(0f, -lay.r * .12f); Rect(h.at + Offset(lay.r * .03f, lay.r * .06f), lay.r * .12f).let { Rect(it.left, it.top + it.height * .3f, it.right, it.bottom - it.height * .3f) }.let { o -> drawOval(Color.Black.copy(alpha = .18f), o.topLeft, o.size) }; scale(1.08f + .04f * sin(t * 9f), 1.08f + .04f * sin(t * 9f), hp) { drawPizzaTopping(h.kind, hp, lay.r * .15f, h.turn) } }
                swipe?.let { (a, b) -> drawLine(Color.White.copy(alpha = .7f), a, b, lay.r * .03f, StrokeCap.Round); drawCircle(Color(0xFFE5484D), lay.r * .08f, b) }
                if (hint != null) when (s.stage) {
                    0, 1, 2 -> { val k = (t % 1.6f) / 1.6f; drawFinger(lay.centre + Offset(sin(k * 2f * PI.toFloat()) * lay.r * .5f, lay.r * .1f), lay.r * .5f, 1f, true) }
                    3 -> { val c = Pizza.counts(s); val kk = (0 until Pizza.KINDS).firstOrNull { c[it] < s.order[it] }
                        if (kk != null) { val k = (t % 2f) / 2f; val e = calmEase(k, .15f, .75f); val from = lay.bowl(kk); val to = lay.centre + Offset(lay.r * .3f, 0f); drawFinger(from + (to - from) * e + Offset(0f, lay.r * .1f), lay.r * .45f, 1f - calmEase(k, .85f, 1f), e > 0f && e < 1f) } }
                    4 -> if (!s.inOven && s.bake == 0f) drawFinger(lay.oven.center + Offset(0f, lay.oven.height * .15f), lay.r * .5f, 1f, (t % 1f) > .5f)
                    5 -> { val k = (t % 1.6f) / 1.6f; val e = calmEase(k, .1f, .7f); val a = lay.centre + Offset(-lay.r * 1.1f, -lay.r * .3f); val b = lay.centre + Offset(lay.r * 1.1f, lay.r * .3f); drawFinger(a + (b - a) * e, lay.r * .5f, 1f - calmEase(k, .8f, 1f), true) }
                    else -> Unit
                }
            }
            // The big green arrow to the next step.
            if (Pizza.canGoOn(now) && !eating && now.stage in 1..5) {
                TotPictureButton("Next step", Modifier.align(if (wide) Alignment.BottomCenter else Alignment.CenterEnd).padding(if (wide) 12.dp else 8.dp).size(70.dp), onClick = {
                    val s = now; val s2 = Pizza.goOn(s); if (s2 === s) return@TotPictureButton
                    now = s2; store.playClip("tot_page.wav", 0, .5f); hint = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (s2.stage == 4) scope.launch { toOven.animateTo(1f, tween(400)) }
                }) { val c = center; val r = size.minDimension * .36f
                    drawCircle(Color(0xFF4CC764), r * 1.25f, c); drawPath(toyRounded(listOf(c + Offset(-r * .45f, -r * .7f), c + Offset(r * .75f, 0f), c + Offset(-r * .45f, r * .7f)), .25f), Color.White) }
            }
            if (now.stage == 6 && !eating && board != Size.Zero) LaunchedEffect(now.seed, now.served.size) { delay(250); serveIt(PizzaLay(board, wide)) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { ToyCheer(cheer) }
            CalmHintCard(hint, false) { hint = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = Pizza.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); grown = false; hint = null; scope.launch { toOven.snapTo(0f) } }, onClose = { grown = false })
}

// ==================== COVER AND GUIDE ====================

private val PizzaDemo = PizzaState(1, customer = 0, order = listOf(3, 0, 0, 0, 0, 0, 2, 0), stage = 3, roll = 1f,
    sauce = Pizza.inside.toList(), cheese = Pizza.inside.filter { it % 2 == 0 }, tops = listOf(PizzaTop(0, -.4f, -.3f), PizzaTop(0, .35f, -.2f), PizzaTop(6, 0f, .4f, 40f)))

private fun DrawScope.pizzaDemo(s: PizzaState, t: Float, tool: Offset? = null, held: Pair<Int, Offset>? = null, oven: Boolean = false) {
    val lay = PizzaLay(size, false); drawPizzaShop(lay, false); drawPizzaCustomer(s, lay, t, 0f, 0f, false)
    if (oven) drawPizzaOven(lay, s, t, 0f, false)
    if (!(oven && s.inOven)) drawPizzaPie(s, lay.centre, lay.r)
    if (s.stage == 3) for (k in 0 until Pizza.KINDS) drawPizzaBowl(lay.bowl(k), lay.bowlR, k, false)
    tool?.let { if (s.stage == 0) drawPizzaPin(it, lay.r * .7f) else drawPizzaSpoon(it, lay.r * .28f, s.stage == 2) }
    held?.let { (k, p) -> drawPizzaTopping(k, p, lay.r * .14f) }
}

internal val PizzaCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height) * .9f; val o = Offset((size.width - s) / 2f, (size.height - s) / 2f)
    clipRect(o.x, o.y, o.x + s, o.y + s) { translate(o.x, o.y) {
        val r = s * .36f; val c = Offset(s * .5f, s * .56f)
        drawToyShadow(c + Offset(0f, r * .15f), r * 2.4f, r * 2.2f, .3f)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF0C890), Color(0xFFB8804A)), c - Offset(r * .3f, r * .3f), r * 1.5f), r * 1.12f, c)
        drawPizzaPie(PizzaDemo.copy(bake = 1f, cuts = listOf(0f, 60f, 120f), tops = PizzaDemo.tops + listOf(PizzaTop(1, .2f, .3f), PizzaTop(2, -.5f, .2f, 0f), PizzaTop(0, .5f, .35f), PizzaTop(3, -.1f, -.55f))), c, r)
        drawTotAnimal(14, Offset(s * .17f, s * .22f), s * .3f, 1)
    } }
}

internal val PizzaGuide = arcadeGuide(
    GuidePage("Roll and spread", "Rub the rolling pin over the dough, then spread the sauce and the cheese.", 3f) { t, _ ->
        val lay = PizzaLay(size, false); val k = (t % 3f) / 3f
        if (k < .5f) pizzaDemo(PizzaDemo.copy(stage = 0, roll = k * 2f, sauce = emptyList(), cheese = emptyList(), tops = emptyList()), t, lay.centre + Offset(0f, sin(t * 8f) * lay.r * .4f))
        else pizzaDemo(PizzaDemo.copy(stage = 1, sauce = Pizza.inside.filter { Pizza.cellXY(it).second < (k - .5f) * 4f - 1f }, cheese = emptyList(), tops = emptyList()), t, lay.centre + Offset(sin(t * 8f) * lay.r * .5f, ((k - .5f) * 4f - 1f) * lay.r * .8f))
    },
    GuidePage("Look at the order", "The animal shows what it would like. Drag those toppings from the bowls onto the pizza.", 3f) { t, _ ->
        val lay = PizzaLay(size, false); val e = calmEase(t, .3f, 2f); val from = lay.bowl(0); val to = lay.at(.1f, .2f); val p = from + (to - from) * e
        pizzaDemo(PizzaDemo, t, held = 0 to p); drawFinger(p + Offset(0f, lay.r * .1f), lay.r * .45f, 1f, true)
    },
    GuidePage("Bake it", "Tap the oven. When the bell rings the pizza is ready. Out early is fine too.", 3f) { t, _ ->
        pizzaDemo(PizzaDemo.copy(stage = 4, inOven = t < 2.4f, bake = calmEase(t, 0f, 2.4f)), t, oven = true)
    },
    GuidePage("Slice and serve", "Swipe across to cut slices, press the green arrow, and watch them eat. Yum!", 3f) { t, _ ->
        val lay = PizzaLay(size, false); val n = (t / .7f).toInt().coerceAtMost(3)
        pizzaDemo(PizzaDemo.copy(stage = 5, bake = 1f, cuts = listOf(0f, 60f, 120f).take(n)), t)
        if (n < 3) { val k = (t % .7f) / .7f; val a = (n * 60f) * PI.toFloat() / 180f; val d = Offset(cos(a), sin(a)) * (lay.r * 1.1f); drawFinger(lay.centre - d + d * 2f * k, lay.r * .45f, 1f, true) }
    }
)
