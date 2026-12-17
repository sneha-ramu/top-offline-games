package com.topgames.ui.games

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
import com.topgames.core.games.DressUp
import com.topgames.core.games.DressWorn
import com.topgames.ui.SafeBrush
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// The clothes for Dress the Bear, drawn to fit any of the sixteen friends from TotKit: they all share one body plan
// (a big round head, a round body, two arms and two feet), so a hat or a coat sits right on every one of them.

/** Where the parts of a friend are, for a friend [s] tall with its middle at [c]. [pose] 1 has the arms up. */
internal class DressGeo(val c: Offset, val s: Float, val pose: Int) {
    val head = c + Offset(0f, -s * .10f); val r = s * .28f
    val body = c + Offset(0f, s * .25f); val bw = s * .23f; val bh = s * .19f
    val neckY = c.y + s * .165f
    fun shoulder(side: Int) = body + Offset(side * bw * .82f, -bh * .35f)
    fun turn(side: Int) = if (pose == 1) side * -140f else side * 18f
    fun hand(side: Int) = shoulder(side) + dressTurn(Offset(0f, s * .165f), turn(side))
    fun foot(side: Int) = body + Offset(side * bw * .5f, bh * .95f)
    fun eye(side: Int) = head + Offset(side * r * .36f, -r * .08f)
    val headOval get() = Path().apply { addOval(Rect(head.x - r, head.y - r * .94f, head.x + r, head.y + r * .94f)) }
}

/** Turns a vector by [deg] degrees, the way a drawing is turned (clockwise on screen). */
internal fun dressTurn(v: Offset, deg: Float): Offset { val a = deg * PI.toFloat() / 180f; return Offset(v.x * cos(a) - v.y * sin(a), v.x * sin(a) + v.y * cos(a)) }

private val DressOwn = listOf(
    Color(0xFFF2D27A), Color(0xFFE8434F), Color(0xFFFFD02E), Color(0xFFFFC93C), Color(0xFF3F8FE0),
    Color(0xFF2A2440), Color(0xFF8A5A3A), Color(0xFFFF6FB0),
    Color(0xFF3FA7E0), Color(0xFFE8434F), Color(0xFFFF8FB0),
    Color(0xFF3F8FE0), Color(0xFFFFD02E), Color(0xFFE8434F), Color(0xFFB98BFF),
    Color(0xFF4CB04A), Color(0xFF9A6A48), Color(0xFFFF8A5A), Color(0xFFE8434F),
    Color(0xFFE8434F), Color(0xFFFF5A7A), Color(0xFFFFB3C9), Color(0xFF3FA7E0),
    Color(0xFFD83A4A), Color(0xFF4CB04A)
)
private val DressTints = listOf(Color(0xFFE8434F), Color(0xFF3FA7E0), Color(0xFF4CB04A), Color(0xFF9B6CF0), Color(0xFFFF7EC4), Color(0xFFFFB13B))
internal fun dressColour(item: Int, colour: Int): Color = if (colour <= 0) DressOwn[item] else DressTints[(colour - 1 + item) % DressTints.size].let { if (it == DressOwn[item]) DressTints[(colour + item) % DressTints.size] else it }

private val DressInk = Color(0xFF2A1830)
private fun edgeOf(c: Color) = lerp(c, DressInk, .5f).copy(alpha = .75f)
private fun light(c: Color, k: Float = .35f) = lerp(c, Color.White, k)
private fun deep(c: Color, k: Float = .25f) = lerp(c, Color.Black, k)

/** A cloth surface: light from the upper left, a darker edge. */
private fun DrawScope.cloth(p: Path, col: Color, from: Offset, reach: Float, edge: Float) {
    drawPath(p, SafeBrush.radialGradient(listOf(light(col, .3f), col, deep(col, .18f)), from, reach.coerceAtLeast(1f)))
    drawPath(p, edgeOf(col), style = Stroke(edge, join = StrokeJoin.Round))
}

/**
 * A friend wearing [worn]. [sprites] keeps the animal as a picture so a full room stays light; [hide] is a slot being
 * dragged away (not drawn). [shiver] wobbles a friend who is cold.
 */
internal fun DrawScope.drawDressFriend(kind: Int, c: Offset, s: Float, worn: List<DressWorn>, pose: Int, t: Float, sprites: MatchSprites? = null, hide: Int = -1, squash: Float = 1f) {
    val g = DressGeo(c, s, pose); val on = worn.filter { it.slot != hide }.associateBy { it.slot }
    on[DressUp.BACK]?.let { drawDressBack(it.item, dressColour(it.item, it.colour), g, t, front = false) }
    if (sprites != null) putTotAnimal(sprites, kind, c, s, pose, squash = squash) else drawTotAnimal(kind, c, s, pose)
    clipPath(g.headOval, ClipOp.Difference) {
        on[DressUp.BODY]?.let { drawDressBody(it.item, dressColour(it.item, it.colour), g, t) }
        on[DressUp.BACK]?.let { drawDressBack(it.item, dressColour(it.item, it.colour), g, t, front = true) }
        on[DressUp.NECK]?.let { drawDressNeck(it.item, dressColour(it.item, it.colour), g) }
    }
    on[DressUp.FEET]?.let { drawDressFeet(it.item, dressColour(it.item, it.colour), g) }
    on[DressUp.HAND]?.let { drawDressHand(it.item, dressColour(it.item, it.colour), g, t, top = false) }
    on[DressUp.EYES]?.let { drawDressEyes(it.item, dressColour(it.item, it.colour), g) }
    on[DressUp.HEAD]?.let { drawDressHead(it.item, dressColour(it.item, it.colour), g) }
    on[DressUp.HAND]?.let { drawDressHand(it.item, dressColour(it.item, it.colour), g, t, top = true) }
}

/** One piece on its own, filling the card [box], for the drawers. */
internal fun DrawScope.drawDressIcon(item: Int, colour: Int, box: Rect, t: Float = 0f) {
    val slot = DressUp.Items[item].slot; val m = min(box.width, box.height)
    val s = m * when (slot) { DressUp.HEAD -> 1.3f; DressUp.EYES -> 2.4f; DressUp.NECK -> 1.95f; DressUp.BODY -> 1.6f; DressUp.FEET -> 2.1f; DressUp.HAND -> when (item) { 19 -> .8f; 20 -> 1.55f; 21 -> 3.2f; else -> 1.75f }; else -> 1.45f }
    val probe = DressGeo(Offset.Zero, s, 0)
    val anchor = when (slot) {
        DressUp.HEAD -> probe.head + Offset(0f, -probe.r * .85f); DressUp.EYES -> probe.head + Offset(0f, -probe.r * .08f); DressUp.NECK -> Offset(0f, probe.neckY + s * .04f)
        DressUp.BODY -> probe.body + Offset(0f, probe.bh * .05f); DressUp.FEET -> probe.foot(1).copy(x = 0f) + Offset(0f, -s * .03f)
        DressUp.HAND -> when (item) { 19 -> Offset(probe.hand(1).x - s * .1f, probe.head.y - probe.r * .9f); 20 -> probe.hand(1) + Offset(s * .06f, -s * .26f); 22 -> Offset(0f, probe.hand(1).y); else -> probe.hand(1) + Offset(0f, -s * .1f) }
        else -> probe.body
    }
    val g = DressGeo(box.center - anchor, s, 0); val col = dressColour(item, colour)
    clipRect(box.left, box.top, box.right, box.bottom) {
        when (slot) {
            DressUp.HEAD -> drawDressHead(item, col, g); DressUp.EYES -> drawDressEyes(item, col, g); DressUp.NECK -> drawDressNeck(item, col, g, icon = true)
            DressUp.BODY -> drawDressBody(item, col, g, t); DressUp.FEET -> drawDressFeet(item, col, g)
            DressUp.HAND -> { drawDressHand(item, col, g, t, false); drawDressHand(item, col, g, t, true) }
            else -> { drawDressBack(item, col, g, t, false); drawDressBack(item, col, g, t, true) }
        }
    }
}

// ==================== HATS ====================

private fun DrawScope.drawDressHead(item: Int, col: Color, g: DressGeo) {
    val h = g.head; val r = g.r; val e = r * .045f
    when (item) {
        0 -> { // a straw sun hat with a ribbon and a flower
            val brimY = h.y - r * .62f
            val brim = Path().apply { addOval(Rect(h.x - r * 1.38f, brimY - r * .28f, h.x + r * 1.38f, brimY + r * .3f)) }
            cloth(brim, Color(0xFFF2D27A), Offset(h.x - r * .5f, brimY - r * .3f), r * 1.8f, e)
            clipPath(brim) { for (k in -8..8) drawLine(Color(0xFFC9A250).copy(alpha = .45f), Offset(h.x + k * r * .17f, brimY - r * .3f), Offset(h.x + k * r * .2f + r * .1f, brimY + r * .3f), e * .8f) }
            val crown = Path().apply { moveTo(h.x - r * .66f, brimY); cubicTo(h.x - r * .7f, brimY - r * .75f, h.x + r * .7f, brimY - r * .75f, h.x + r * .66f, brimY); close() }
            cloth(crown, Color(0xFFF6DC8A), Offset(h.x - r * .3f, brimY - r * .6f), r, e)
            clipPath(crown) { for (k in 0 until 4) drawLine(Color(0xFFC9A250).copy(alpha = .4f), Offset(h.x - r, brimY - r * (.12f + k * .14f)), Offset(h.x + r, brimY - r * (.1f + k * .14f)), e * .8f) }
            drawRoundRect(col, Offset(h.x - r * .67f, brimY - r * .22f), Size(r * 1.34f, r * .2f), CornerRadius(r * .05f))
            drawRoundRect(light(col, .4f), Offset(h.x - r * .6f, brimY - r * .21f), Size(r * .8f, r * .05f), CornerRadius(r * .03f))
            for (k in 0 until 5) { val a = k * 1.2566f; drawCircle(Color.White, r * .085f, Offset(h.x + r * .45f + cos(a) * r * .09f, brimY - r * .12f + sin(a) * r * .09f)) }
            drawCircle(Color(0xFFFFC93C), r * .06f, Offset(h.x + r * .45f, brimY - r * .12f))
        }
        1 -> { // a woolly bobble hat
            val base = h.y - r * .36f
            val dome = Path().apply { moveTo(h.x - r * .98f, base); cubicTo(h.x - r * 1.0f, h.y - r * 1.5f, h.x + r * 1.0f, h.y - r * 1.5f, h.x + r * .98f, base); close() }
            cloth(dome, col, Offset(h.x - r * .4f, h.y - r * 1.1f), r * 1.6f, e)
            clipPath(dome) { drawRect(light(col, .75f), Offset(h.x - r, h.y - r * .95f), Size(r * 2, r * .16f)); for (k in -6..6) drawLine(deep(col, .15f).copy(alpha = .5f), Offset(h.x + k * r * .15f, base), Offset(h.x + k * r * .1f, h.y - r * 1.4f), e) }
            val band = Rect(h.x - r * 1.02f, base - r * .2f, h.x + r * 1.02f, base + r * .14f)
            drawRoundRect(deep(col, .08f), band.topLeft, band.size, CornerRadius(r * .14f)); drawRoundRect(edgeOf(col), band.topLeft, band.size, CornerRadius(r * .14f), style = Stroke(e))
            for (k in 0 until 14) { val x = band.left + (k + .5f) * band.width / 14f; drawLine(deep(col, .3f).copy(alpha = .45f), Offset(x, band.top + r * .04f), Offset(x, band.bottom - r * .04f), e) }
            val pom = Offset(h.x, h.y - r * 1.38f)
            for (k in 0 until 8) { val a = k * .785f; drawCircle(Color(0xFFF2EEF6), r * .14f, pom + Offset(cos(a), sin(a)) * (r * .12f)) }
            drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFE6E0EE)), pom - Offset(r * .06f, r * .06f), r * .25f), r * .17f, pom)
        }
        2 -> { // a yellow rain hat with a wide brim that dips at the back
            val base = h.y - r * .45f
            val brim = Path().apply { moveTo(h.x - r * 1.3f, base + r * .25f); quadraticTo(h.x, base - r * .25f, h.x + r * 1.3f, base + r * .25f); quadraticTo(h.x + r * 1.1f, base + r * .45f, h.x + r * .8f, base + r * .2f); quadraticTo(h.x, base, h.x - r * .8f, base + r * .2f); quadraticTo(h.x - r * 1.1f, base + r * .45f, h.x - r * 1.3f, base + r * .25f); close() }
            cloth(brim, deep(col, .06f), Offset(h.x - r * .5f, base), r * 1.6f, e)
            val dome = Path().apply { moveTo(h.x - r * .85f, base + r * .08f); cubicTo(h.x - r * .9f, h.y - r * 1.45f, h.x + r * .9f, h.y - r * 1.45f, h.x + r * .85f, base + r * .08f); quadraticTo(h.x, base - r * .12f, h.x - r * .85f, base + r * .08f); close() }
            cloth(dome, col, Offset(h.x - r * .35f, h.y - r * 1.1f), r * 1.4f, e)
            for (k in -1..1) drawLine(edgeOf(col), Offset(h.x + k * r * .35f, base - r * .02f), Offset(h.x + k * r * .25f, h.y - r * 1.2f), e * .8f)
            drawArc(Color.White.copy(alpha = .6f), 200f, 50f, false, Offset(h.x - r * .7f, h.y - r * 1.25f), Size(r * 1.1f, r * 1.2f), style = Stroke(r * .07f, cap = StrokeCap.Round))
        }
        3 -> { // a gold crown with jewels
            val base = h.y - r * .62f; val top = h.y - r * 1.32f
            val crown = Path().apply { moveTo(h.x - r * .72f, base); lineTo(h.x - r * .8f, top + r * .2f); lineTo(h.x - r * .45f, base - r * .32f); lineTo(h.x - r * .2f, top); lineTo(h.x, base - r * .35f); lineTo(h.x + r * .2f, top); lineTo(h.x + r * .45f, base - r * .32f); lineTo(h.x + r * .8f, top + r * .2f); lineTo(h.x + r * .72f, base); close() }
            drawPath(crown, Brush.verticalGradient(listOf(Color(0xFFFFF2A0), col, deep(col, .25f)), top, base)); drawPath(crown, Color(0xFF9A6A10), style = Stroke(e, join = StrokeJoin.Round))
            drawRoundRect(Brush.verticalGradient(listOf(light(col, .2f), deep(col, .2f)), base - r * .16f, base + r * .06f), Offset(h.x - r * .76f, base - r * .16f), Size(r * 1.52f, r * .22f), CornerRadius(r * .06f))
            for ((k, gem) in listOf(Color(0xFFE8434F), Color(0xFF3FA7E0), Color(0xFF4CB04A)).withIndex()) { val p = Offset(h.x + (k - 1) * r * .45f, base - r * .05f); drawCircle(gem, r * .075f, p); drawCircle(Color.White.copy(alpha = .7f), r * .025f, p - Offset(r * .025f, r * .025f)) }
            for (x in listOf(-.8f, -.2f, .2f, .8f)) drawCircle(Color(0xFFFFF8D0), r * .055f, Offset(h.x + x * r, top + (if (abs(x) > .5f) r * .2f else 0f)))
        }
        else -> { // a cap with a peak at the front
            val base = h.y - r * .42f
            val dome = Path().apply { moveTo(h.x - r * .95f, base); cubicTo(h.x - r * .98f, h.y - r * 1.42f, h.x + r * .98f, h.y - r * 1.42f, h.x + r * .95f, base); close() }
            cloth(dome, col, Offset(h.x - r * .4f, h.y - r * 1.1f), r * 1.5f, e)
            drawLine(edgeOf(col), Offset(h.x, base), Offset(h.x, h.y - r * 1.17f), e); drawCircle(deep(col, .2f), r * .07f, Offset(h.x, h.y - r * 1.17f))
            val peak = Path().apply { moveTo(h.x - r * .85f, base); quadraticTo(h.x, base - r * .08f, h.x + r * .85f, base); quadraticTo(h.x + r * .6f, base + r * .32f, h.x, base + r * .34f); quadraticTo(h.x - r * .6f, base + r * .32f, h.x - r * .85f, base); close() }
            cloth(peak, deep(col, .12f), Offset(h.x - r * .3f, base), r, e)
            drawCircle(Color.White, r * .16f, Offset(h.x - r * .4f, h.y - r * .8f)); drawPath(dressStar(Offset(h.x - r * .4f, h.y - r * .8f), r * .12f), Color(0xFFFFC93C))
        }
    }
}

// ==================== GLASSES ====================

private fun DrawScope.drawDressEyes(item: Int, col: Color, g: DressGeo) {
    val r = g.r; val l = g.eye(-1); val rt = g.eye(1); val e = r * .05f
    // The arms of the glasses go back towards the ears.
    for (side in listOf(-1, 1)) drawLine(deep(col, .2f), g.eye(side) + Offset(side * r * .2f, -r * .04f), g.head + Offset(side * r * .9f, -r * .18f), e * 1.1f, StrokeCap.Round)
    when (item) {
        5 -> { // sunglasses
            for (p in listOf(l, rt)) { val box = Rect(p.x - r * .24f, p.y - r * .17f, p.x + r * .24f, p.y + r * .17f)
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF4A4060), Color(0xFF14101E)), box.top, box.bottom), box.topLeft, box.size, CornerRadius(r * .12f))
                drawRoundRect(col, box.topLeft, box.size, CornerRadius(r * .12f), style = Stroke(e * 1.2f))
                drawLine(Color.White.copy(alpha = .55f), Offset(box.left + r * .08f, box.top + r * .12f), Offset(box.left + r * .2f, box.top + r * .04f), e * 1.2f, StrokeCap.Round) }
            drawLine(col, l + Offset(r * .24f, -r * .05f), rt - Offset(r * .24f, r * .05f), e * 1.2f, StrokeCap.Round)
        }
        6 -> { // round glasses
            for (p in listOf(l, rt)) { drawCircle(Color(0xFFDDF0FF).copy(alpha = .35f), r * .2f, p); drawCircle(col, r * .2f, p, style = Stroke(e)); drawArc(Color.White.copy(alpha = .8f), 200f, 50f, false, p - Offset(r * .14f, r * .14f), Size(r * .28f, r * .28f), style = Stroke(e * .8f, cap = StrokeCap.Round)) }
            drawArc(col, 200f, 140f, false, Offset((l.x + rt.x) / 2 - r * .12f, l.y - r * .08f), Size(r * .24f, r * .16f), style = Stroke(e))
        }
        else -> { // star glasses
            for (p in listOf(l, rt)) { val star = dressStar(p, r * .3f); drawPath(star, col); drawPath(star, deep(col, .3f), style = Stroke(e * .7f, join = StrokeJoin.Round))
                drawCircle(Color(0xFFFFE0F0).copy(alpha = .5f), r * .13f, p); drawCircle(Color.White.copy(alpha = .8f), r * .04f, p + Offset(-r * .08f, -r * .1f)) }
            drawLine(col, l + Offset(r * .2f, 0f), rt - Offset(r * .2f, 0f), e * 1.2f, StrokeCap.Round)
        }
    }
}

// ==================== NECK ====================

private fun DrawScope.drawDressNeck(item: Int, col: Color, g: DressGeo, icon: Boolean = false) {
    val r = g.r; val s = g.s; val y = g.neckY; val x = g.body.x; val e = s * .006f
    when (item) {
        8 -> { // a striped scarf with a tail and a fringe
            val band = Rect(x - g.bw * .95f, y - s * .045f, x + g.bw * .95f, y + s * .04f)
            val bp = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(band, CornerRadius(s * .04f))) }
            cloth(bp, col, band.topLeft, band.width, e); clipPath(bp) { var k = band.left; var i = 0; while (k < band.right) { if (i % 2 == 0) drawRect(Color.White.copy(alpha = .8f), Offset(k, band.top), Size(s * .03f, band.height)); k += s * .03f; i++ } }
            val tail = Path().apply { moveTo(x - g.bw * .45f, y); lineTo(x - g.bw * .15f, y + s * .02f); lineTo(x - g.bw * .2f, y + s * .2f); lineTo(x - g.bw * .55f, y + s * .19f); close() }
            cloth(tail, deep(col, .05f), Offset(x - g.bw * .5f, y), s * .2f, e)
            clipPath(tail) { for (k in 0 until 4) drawRect(Color.White.copy(alpha = .8f), Offset(x - g.bw * .6f, y + s * (.035f + k * .045f)), Size(g.bw * .5f, s * .022f)) }
            for (k in 0 until 5) { val fx = x - g.bw * .53f + k * g.bw * .085f; drawLine(deep(col, .1f), Offset(fx, y + s * .19f), Offset(fx - s * .004f, y + s * .225f), e * 1.4f, StrokeCap.Round) }
        }
        9 -> { // a bow tie
            val c = Offset(x, y + s * .01f); val w = s * .085f; val h = s * .05f
            for (side in listOf(-1f, 1f)) { val wing = Path().apply { moveTo(c.x, c.y); lineTo(c.x + side * w, c.y - h); quadraticTo(c.x + side * w * 1.15f, c.y, c.x + side * w, c.y + h); close() }; cloth(wing, col, c + Offset(side * w * .3f - w * .3f, -h), w * 1.2f, e)
                drawLine(deep(col, .25f).copy(alpha = .5f), c + Offset(side * w * .3f, -h * .3f), c + Offset(side * w * .75f, -h * .55f), e) }
            for (k in 0 until 3) drawCircle(Color.White.copy(alpha = .85f), s * .007f, c + Offset((k - 1) * w * .5f + (if (k == 1) 0f else 0f), (if (k == 1) h * .5f else -h * .1f)))
            drawRoundRect(deep(col, .15f), c - Offset(s * .018f, h * .55f), Size(s * .036f, h * 1.1f), CornerRadius(s * .012f))
        }
        else -> { // a garland of flowers
            val n = 9
            for (k in 0 until n) { val a = PI.toFloat() * (k / (n - 1f)); val p = Offset(x - cos(a) * g.bw * .95f, y - s * .01f + sin(a) * s * .05f)
                val fc = if (k % 2 == 0) col else Color(0xFFFFF0A0)
                for (pp in 0 until 5) { val b = pp * 1.2566f + k; drawCircle(fc, s * .017f, p + Offset(cos(b), sin(b)) * (s * .016f)) }
                drawCircle(Color(0xFFFFB13B), s * .011f, p); if (k % 3 == 1) drawOval(Color(0xFF4CB04A), Offset(p.x + s * .015f, p.y + s * .005f), Size(s * .03f, s * .014f)) }
        }
    }
    if (icon) Unit
}

// ==================== TOPS ====================

private fun DrawScope.drawDressBody(item: Int, col: Color, g: DressGeo, t: Float) {
    val b = g.body; val bw = g.bw; val bh = g.bh; val s = g.s; val e = s * .006f
    val long = item == 12 || item == 13
    val y0 = b.y - bh * 1.02f; val y1 = b.y + bh * (if (item == 12) 1.05f else .88f)
    val topW = bw * .98f; val botW = bw * (if (item == 12) 1.16f else 1.08f)
    val coat = Path().apply {
        moveTo(b.x - topW, y0 + bh * .35f); quadraticTo(b.x - topW, y0, b.x, y0); quadraticTo(b.x + topW, y0, b.x + topW, y0 + bh * .35f)
        lineTo(b.x + botW, y1 - bh * .18f); quadraticTo(b.x + botW, y1, b.x + botW * .8f, y1); lineTo(b.x - botW * .8f, y1); quadraticTo(b.x - botW, y1, b.x - botW, y1 - bh * .18f); close()
    }
    if (item == 14) { // a party dress: a little top and a springy tulle skirt
        val waist = b.y + bh * .05f
        val skirt = Path().apply { moveTo(b.x - bw * .85f, waist); lineTo(b.x + bw * .85f, waist)
            val n = 8; for (k in 0..n) { val xx = b.x + bw * 1.45f - k * bw * 2.9f / n; val yy = b.y + bh * .95f + (if (k % 2 == 0) bh * .08f else -bh * .02f); lineTo(xx, yy) }; close() }
        drawPath(skirt, Brush.verticalGradient(listOf(light(col, .45f), col), waist, b.y + bh)); drawPath(skirt, edgeOf(col), style = Stroke(e, join = StrokeJoin.Round))
        clipPath(skirt) { for (k in -4..4) drawLine(light(col, .6f).copy(alpha = .6f), Offset(b.x + k * bw * .1f, waist), Offset(b.x + k * bw * .32f, b.y + bh), e) }
        for (k in 0 until 7) { val p = Offset(b.x + (scatter(k, 3) - .5f) * bw * 2.2f, waist + bh * (.2f + .6f * scatter(k, 5))); val tw = .5f + .5f * sin(t * 4f + k)
            drawPath(dressStar(p, s * .012f * (.6f + .4f * tw)), Color.White.copy(alpha = .9f)) }
        val top = Path().apply { moveTo(b.x - bw * .8f, y0 + bh * .45f); quadraticTo(b.x, y0 + bh * .1f, b.x + bw * .8f, y0 + bh * .45f); lineTo(b.x + bw * .85f, waist + bh * .05f); lineTo(b.x - bw * .85f, waist + bh * .05f); close() }
        cloth(top, col, Offset(b.x - bw * .4f, y0), bw * 1.5f, e)
        drawRoundRect(deep(col, .2f), Offset(b.x - bw * .88f, waist - bh * .05f), Size(bw * 1.76f, bh * .16f), CornerRadius(bh * .08f))
        for (side in listOf(-1, 1)) { val bow = Offset(b.x + side * bw * .2f, waist + bh * .03f); drawCircle(light(col, .5f), s * .016f, bow) }
        return
    }
    cloth(coat, col, Offset(b.x - bw * .5f, y0), bw * 2f, e)
    clipPath(coat) {
        when (item) {
            11 -> { var y = y0 + bh * .1f; while (y < y1) { drawRect(Color.White.copy(alpha = .9f), Offset(b.x - botW, y), Size(botW * 2, bh * .13f)); y += bh * .3f } }
            12 -> { drawLine(deep(col, .25f), Offset(b.x, y0 + bh * .1f), Offset(b.x, y1), e * 1.2f)
                for (k in 0 until 3) { val ty = y0 + bh * (.55f + k * .45f); drawRoundRect(Color(0xFF8A5A2A), Offset(b.x - s * .02f, ty - s * .007f), Size(s * .04f, s * .014f), CornerRadius(s * .007f)) }
                for (side in listOf(-1, 1)) { val pk = Rect(b.x + side * bw * .55f - bw * .22f, b.y + bh * .35f, b.x + side * bw * .55f + bw * .22f, b.y + bh * .6f); drawRoundRect(deep(col, .1f), pk.topLeft, pk.size, CornerRadius(s * .01f)); drawRoundRect(edgeOf(col), pk.topLeft, pk.size, CornerRadius(s * .01f), style = Stroke(e * .8f)) }
                drawArc(Color.White.copy(alpha = .45f), 190f, 60f, false, Offset(b.x - bw * .9f, y0 + bh * .1f), Size(bw * 1.2f, bh * 1.6f), style = Stroke(s * .012f, cap = StrokeCap.Round)) }
            13 -> { for (k in 1 until 5) { val y = y0 + (y1 - y0) * k / 5f; drawLine(deep(col, .22f).copy(alpha = .6f), Offset(b.x - botW, y), Offset(b.x + botW, y + s * .004f), e * 1.2f)
                    drawLine(light(col, .4f).copy(alpha = .5f), Offset(b.x - botW, y - (y1 - y0) / 10f), Offset(b.x + botW, y - (y1 - y0) / 10f), s * .01f, StrokeCap.Round) }
                drawLine(Color(0xFFDDDDE6), Offset(b.x, y0 + bh * .2f), Offset(b.x, y1), e * 1.5f) }
            else -> Unit
        }
    }
    if (item == 13) for (k in 0 until 9) { val a = PI.toFloat() * k / 8f; drawCircle(Color(0xFFF4F0EA), s * .022f, Offset(b.x - cos(a) * bw * .78f, y0 + bh * .18f + sin(a) * bh * .12f)) }
    // Sleeves over the arms, turned with them.
    for (side in listOf(-1, 1)) { val sh = g.shoulder(side)
        rotate(g.turn(side), sh) {
            val ry = if (long) s * .105f else s * .055f; val cy = sh.y + (if (long) s * .075f else s * .035f)
            val sl = Path().apply { addOval(Rect(sh.x - s * .062f, cy - ry, sh.x + s * .062f, cy + ry)) }
            cloth(sl, col, Offset(sh.x - s * .03f, cy - ry), ry * 1.6f, e)
            if (item == 11) clipPath(sl) { drawRect(Color.White.copy(alpha = .9f), Offset(sh.x - s * .07f, cy - ry * .2f), Size(s * .14f, ry * .35f)) }
            if (long) drawRoundRect(if (item == 13) Color(0xFFF4F0EA) else deep(col, .12f), Offset(sh.x - s * .06f, cy + ry - s * .03f), Size(s * .12f, s * .03f), CornerRadius(s * .015f))
        } }
}

// ==================== SHOES ====================

private fun DrawScope.drawDressFeet(item: Int, col: Color, g: DressGeo) {
    val s = g.s; val e = s * .006f
    for (side in listOf(-1, 1)) { val f = g.foot(side)
        when (item) {
            15, 16 -> { // wellies, or snow boots with a fluffy top
                val shaft = Rect(f.x - s * .062f, f.y - s * .1f, f.x + s * .062f, f.y)
                val boot = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(shaft, CornerRadius(s * .02f))); addOval(Rect(f.x - s * .095f + side * s * .012f, f.y - s * .045f, f.x + s * .095f + side * s * .012f, f.y + s * .052f)) }
                cloth(boot, col, Offset(f.x - s * .05f, shaft.top), s * .16f, e)
                drawRoundRect(deep(col, .3f), Offset(f.x - s * .098f + side * s * .012f, f.y + s * .025f), Size(s * .196f, s * .028f), CornerRadius(s * .014f))
                if (item == 15) { drawRoundRect(light(col, .3f), Offset(shaft.left - s * .006f, shaft.top - s * .008f), Size(shaft.width + s * .012f, s * .022f), CornerRadius(s * .01f)); drawLine(Color.White.copy(alpha = .55f), Offset(shaft.left + s * .02f, shaft.top + s * .02f), Offset(shaft.left + s * .02f, shaft.bottom - s * .01f), s * .012f, StrokeCap.Round) }
                else for (k in 0 until 5) drawCircle(Color(0xFFF7F3EC), s * .022f, Offset(shaft.left + k * shaft.width / 4f, shaft.top + (if (k % 2 == 0) 0f else s * .006f)))
            }
            17 -> { // sandals: a sole and two straps with a flower
                drawOval(deep(col, .35f), Offset(f.x - s * .095f, f.y + s * .02f), Size(s * .19f, s * .04f))
                for (k in 0 until 2) drawRoundRect(col, Offset(f.x - s * .08f + k * s * .045f, f.y - s * .045f), Size(s * .03f, s * .085f), CornerRadius(s * .015f))
                drawRoundRect(col, Offset(f.x - s * .085f, f.y - s * .005f), Size(s * .17f, s * .025f), CornerRadius(s * .012f))
                for (pp in 0 until 5) { val a = pp * 1.2566f; drawCircle(Color.White, s * .01f, Offset(f.x + side * s * .03f, f.y - s * .03f) + Offset(cos(a), sin(a)) * (s * .011f)) }
                drawCircle(Color(0xFFFFC93C), s * .008f, Offset(f.x + side * s * .03f, f.y - s * .03f))
            }
            else -> { // trainers
                val shoe = Path().apply { addOval(Rect(f.x - s * .1f + side * s * .01f, f.y - s * .05f, f.x + s * .1f + side * s * .01f, f.y + s * .045f)) }
                cloth(shoe, col, Offset(f.x - s * .05f, f.y - s * .05f), s * .16f, e)
                drawRoundRect(Color.White, Offset(f.x - s * .1f + side * s * .01f, f.y + s * .02f), Size(s * .2f, s * .03f), CornerRadius(s * .015f))
                for (k in 0 until 3) drawLine(Color.White, Offset(f.x - s * .03f + k * s * .02f, f.y - s * .04f), Offset(f.x - s * .02f + k * s * .02f, f.y - s * .015f), e * 1.5f, StrokeCap.Round)
                drawPath(dressStar(Offset(f.x + side * s * .055f, f.y - s * .005f), s * .018f), Color.White)
            }
        }
    }
}

// ==================== HANDS ====================

private fun DrawScope.drawDressHand(item: Int, col: Color, g: DressGeo, t: Float, top: Boolean) {
    val s = g.s; val r = g.r; val hnd = g.hand(1); val e = s * .006f
    when (item) {
        19 -> { // an umbrella: the stick now, the canopy over everything last
            val tip = Offset(hnd.x - s * .1f, g.head.y - r * 1.75f)
            if (!top) { drawLine(Color(0xFF5A4060), hnd, tip, s * .014f, StrokeCap.Round)
                drawArc(Color(0xFF8A5A2A), 0f, 180f, false, Offset(hnd.x - s * .045f, hnd.y - s * .02f), Size(s * .045f, s * .05f), style = Stroke(s * .016f, cap = StrokeCap.Round)) }
            else {
                val w = s * .58f; val c = tip + Offset(0f, s * .05f)
                val dome = Path().apply { moveTo(c.x - w, c.y + s * .2f); cubicTo(c.x - w, c.y - s * .12f, c.x + w, c.y - s * .12f, c.x + w, c.y + s * .2f)
                    val n = 6; for (k in n downTo 1) { val x1 = c.x - w + (k - 1) * 2 * w / n; val xm = c.x - w + (k - .5f) * 2 * w / n; quadraticTo(xm, c.y + s * .13f, x1, c.y + s * .2f) }; close() }
                drawPath(dome, col)
                clipPath(dome) { for (k in 0 until 6) if (k % 2 == 1) { val x0 = c.x - w + k * 2 * w / 6; drawPath(Path().apply { moveTo(c.x, c.y - s * .1f); lineTo(x0, c.y + s * .25f); lineTo(x0 + 2 * w / 6, c.y + s * .25f); close() }, light(col, .55f)) }
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent, Color.Black.copy(alpha = .18f)), c.y - s * .1f, c.y + s * .22f), Offset(c.x - w, c.y - s * .1f), Size(w * 2, s * .32f)) }
                drawPath(dome, edgeOf(col), style = Stroke(e, join = StrokeJoin.Round))
                drawCircle(Color(0xFF5A4060), s * .014f, c - Offset(0f, s * .085f))
            }
        }
        20 -> if (top) { // a balloon on a string, bobbing
            val bob = sin(t * 1.7f) * s * .02f; val bc = hnd + Offset(s * .1f, -s * .42f + bob)
            drawPath(Path().apply { moveTo(hnd.x, hnd.y); quadraticTo(hnd.x + s * .12f, hnd.y - s * .15f, bc.x, bc.y + s * .12f) }, Color(0xFF6A5A70), style = Stroke(s * .005f))
            drawOval(SafeBrush.radialGradient(listOf(light(col, .5f), col, deep(col, .2f)), bc - Offset(s * .04f, s * .05f), s * .14f), Offset(bc.x - s * .085f, bc.y - s * .11f), Size(s * .17f, s * .22f))
            drawPath(Path().apply { moveTo(bc.x - s * .015f, bc.y + s * .12f); lineTo(bc.x + s * .015f, bc.y + s * .12f); lineTo(bc.x, bc.y + s * .1f); close() }, deep(col, .1f))
            drawOval(Color.White.copy(alpha = .6f), Offset(bc.x - s * .055f, bc.y - s * .08f), Size(s * .03f, s * .05f))
        }
        21 -> if (top) { // an ice cream in a cone
            val cone = Path().apply { moveTo(hnd.x - s * .045f, hnd.y - s * .07f); lineTo(hnd.x + s * .045f, hnd.y - s * .07f); lineTo(hnd.x, hnd.y + s * .04f); close() }
            drawPath(cone, Brush.verticalGradient(listOf(Color(0xFFF2C27A), Color(0xFFC98A3E)), hnd.y - s * .07f, hnd.y + s * .04f)); clipPath(cone) { for (k in -3..3) { drawLine(Color(0xFF9A6A2A).copy(alpha = .5f), Offset(hnd.x + k * s * .02f - s * .05f, hnd.y - s * .08f), Offset(hnd.x + k * s * .02f + s * .05f, hnd.y + s * .04f), e); drawLine(Color(0xFF9A6A2A).copy(alpha = .5f), Offset(hnd.x + k * s * .02f + s * .05f, hnd.y - s * .08f), Offset(hnd.x + k * s * .02f - s * .05f, hnd.y + s * .04f), e) } }
            for ((k, sc) in listOf(col, Color(0xFF9EE6C8)).withIndex()) { val p = Offset(hnd.x + (k - .5f) * s * .01f, hnd.y - s * (.09f + k * .055f)); drawCircle(SafeBrush.radialGradient(listOf(light(sc, .4f), sc), p - Offset(s * .015f, s * .015f), s * .06f), s * .045f, p); drawCircle(Color.White.copy(alpha = .55f), s * .01f, p - Offset(s * .018f, s * .018f)) }
            drawCircle(Color(0xFFE8343A), s * .014f, Offset(hnd.x + s * .005f, hnd.y - s * .2f))
        }
        else -> if (top) for (side in listOf(-1, 1)) { // mittens on both paws
            val hp = g.hand(side)
            rotate(g.turn(side), hp) {
                val m = Path().apply { addOval(Rect(hp.x - s * .05f, hp.y - s * .06f, hp.x + s * .05f, hp.y + s * .05f)); addOval(Rect(hp.x - side * s * .07f - s * .022f, hp.y - s * .045f, hp.x - side * s * .07f + s * .022f, hp.y - s * .005f)) }
                cloth(m, col, hp - Offset(s * .03f, s * .05f), s * .1f, e)
                drawRoundRect(Color.White, Offset(hp.x - s * .052f, hp.y - s * .075f), Size(s * .104f, s * .025f), CornerRadius(s * .012f))
                drawCircle(Color.White.copy(alpha = .8f), s * .01f, hp + Offset(0f, s * .01f))
            }
        }
    }
}

// ==================== CAPES AND BAGS ====================

private fun DrawScope.drawDressBack(item: Int, col: Color, g: DressGeo, t: Float, front: Boolean) {
    val b = g.body; val s = g.s; val e = s * .006f
    if (item == 23) {
        if (!front) { val sway = sin(t * 1.4f) * s * .015f
            val cape = Path().apply { moveTo(b.x - g.bw * .7f, g.neckY); lineTo(b.x + g.bw * .7f, g.neckY); quadraticTo(b.x + g.bw * 1.25f + sway, b.y + g.bh * .2f, b.x + g.bw * 1.22f + sway, b.y + g.bh * .85f); quadraticTo(b.x, b.y + g.bh * 1.05f, b.x - g.bw * 1.22f + sway, b.y + g.bh * .85f); quadraticTo(b.x - g.bw * 1.25f + sway, b.y + g.bh * .2f, b.x - g.bw * .7f, g.neckY); close() }
            drawPath(cape, Brush.horizontalGradient(listOf(deep(col, .3f), col, light(col, .15f), col, deep(col, .3f)), b.x - g.bw * 1.3f, b.x + g.bw * 1.3f)); drawPath(cape, edgeOf(col), style = Stroke(e))
            drawPath(dressStar(b + Offset(g.bw * 1.0f, g.bh * .45f), s * .028f), Color(0xFFFFD84A)) }
        else { drawCircle(Color(0xFFFFC93C), s * .022f, Offset(b.x, g.neckY + s * .015f)); drawCircle(Color(0xFFFFF2A0), s * .009f, Offset(b.x - s * .006f, g.neckY + s * .01f)) }
    } else {
        if (!front) { val pack = Rect(b.x - g.bw * 1.15f, b.y - g.bh * .8f, b.x + g.bw * 1.15f, b.y + g.bh * .75f)
            drawRoundRect(SafeBrush.radialGradient(listOf(light(col, .2f), col, deep(col, .2f)), pack.topLeft, pack.width), pack.topLeft, pack.size, CornerRadius(s * .05f)); drawRoundRect(edgeOf(col), pack.topLeft, pack.size, CornerRadius(s * .05f), style = Stroke(e)) }
        else for (side in listOf(-1, 1)) { drawLine(deep(col, .2f), g.shoulder(side) + Offset(-side * g.bw * .25f, -g.bh * .25f), g.shoulder(side) + Offset(-side * g.bw * .1f, g.bh * 1.1f), s * .025f, StrokeCap.Round)
            drawRoundRect(Color(0xFFFFC93C), g.shoulder(side) + Offset(-side * g.bw * .18f - s * .012f, g.bh * .45f), Size(s * .024f, s * .018f), CornerRadius(s * .004f)) }
    }
}

internal fun dressStar(c: Offset, r: Float): Path = Path().apply {
    for (i in 0 until 10) { val a = (i * 36f - 90f) * PI.toFloat() / 180f; val d = if (i % 2 == 0) r else r * .45f; val p = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}

// ==================== OUTSIDE ====================

/**
 * The weather outside, filling [box]: sunny meadow, rain with puddles, a snowy hill, a windy autumn park or a starry night.
 * Used for the window and for the photo booth's pictures.
 */
internal fun DrawScope.drawDressOutside(weather: Int, box: Rect, t: Float, alpha: Float = 1f) {
    if (alpha <= .01f) return
    val w = box.width; val h = box.height; val m = min(w, h)
    fun a(c: Color) = c.copy(alpha = c.alpha * alpha)
    val sky = when (weather) { 0 -> listOf(Color(0xFF6CC4F5), Color(0xFFCDEEFF)); 1 -> listOf(Color(0xFF8A9AB8), Color(0xFFC2CCDC)); 2 -> listOf(Color(0xFFAEC6E0), Color(0xFFE8F0F8)); 3 -> listOf(Color(0xFFFFC08A), Color(0xFFFFE8C2)); else -> listOf(Color(0xFF14123A), Color(0xFF3A2E6E)) }
    drawRect(Brush.verticalGradient(sky.map { a(it) }, box.top, box.bottom), box.topLeft, box.size)
    val ground = box.top + h * .7f
    when (weather) {
        0 -> { val sun = Offset(box.left + w * .78f, box.top + h * .24f); rotate(t * 12f, sun) { for (k in 0 until 10) { val an = k * 36f * PI.toFloat() / 180f; drawLine(a(Color(0xFFFFE27A)), sun + Offset(cos(an), sin(an)) * (m * .16f), sun + Offset(cos(an), sin(an)) * (m * .24f), m * .025f, StrokeCap.Round) } }
            drawCircle(SafeBrush.radialGradient(listOf(a(Color(0xFFFFF6B0)), a(Color(0xFFFFC93C))), sun, m * .14f), m * .13f, sun)
            drawPuffCloud(Offset(box.left + w * (.25f + .05f * sin(t * .3f)), box.top + h * .22f), m * .08f, a(Color.White)) }
        1 -> { for (k in 0 until 3) drawPuffCloud(Offset(box.left + w * (.2f + .32f * k) + sin(t * .4f + k) * w * .02f, box.top + h * (.14f + .06f * (k % 2))), m * .11f, a(Color(0xFF9AA6BE))) }
        2 -> drawPuffCloud(Offset(box.left + w * .3f, box.top + h * .18f), m * .1f, a(Color(0xFFF2F6FB)))
        3 -> { for (k in 0 until 2) { val x = box.left + ((t * .06f + k * .5f) % 1.2f - .1f) * w; drawPuffCloud(Offset(x, box.top + h * (.18f + .1f * k)), m * .07f, a(Color.White.copy(alpha = .9f))) } }
        else -> { for (k in 0 until 18) { val tw = .5f + .5f * sin(t * 2.5f + k * 1.3f); drawCircle(a(Color.White.copy(alpha = .4f + .6f * tw)), m * (.008f + .006f * scatter(k, 2)), Offset(box.left + w * scatter(k, 5), box.top + h * .6f * scatter(k, 7))) }
            val moon = Offset(box.left + w * .78f, box.top + h * .22f); drawCircle(SafeBrush.radialGradient(listOf(a(Color(0xFFFFF6D0).copy(alpha = .5f)), Color.Transparent), moon, m * .3f), m * .3f, moon)
            drawCircle(a(Color(0xFFFFF2C0)), m * .1f, moon); drawCircle(a(Color(0xFF2A2458)), m * .085f, moon + Offset(m * .045f, -m * .03f)) }
    }
    // The hill and what is on it.
    val hillCol = when (weather) { 0 -> Color(0xFF7CCB62); 1 -> Color(0xFF5E9A5A); 2 -> Color(0xFFF7FAFF); 3 -> Color(0xFFC9A24A); else -> Color(0xFF2C4A4A) }
    val hill = Path().apply { moveTo(box.left, box.bottom); lineTo(box.left, ground); cubicTo(box.left + w * .3f, ground - h * .12f, box.left + w * .6f, ground + h * .02f, box.right, ground - h * .08f); lineTo(box.right, box.bottom); close() }
    drawPath(hill, Brush.verticalGradient(listOf(a(lerp(hillCol, Color.White, .15f)), a(lerp(hillCol, Color.Black, .12f))), ground - h * .12f, box.bottom))
    // A round tree on the hill (bare-ish and orange in the wind, snowy in winter).
    val tree = Offset(box.left + w * .2f, ground - h * .02f); val tr = m * .12f; val lean = if (weather == 3) 8f + 5f * sin(t * 2.2f) else 0f
    rotate(lean, tree) {
        drawRect(a(Color(0xFF7A4A2A)), Offset(tree.x - tr * .12f, tree.y - tr * 1.2f), Size(tr * .24f, tr * 1.25f))
        val leaf = when (weather) { 0 -> Color(0xFF4FAE4A); 1 -> Color(0xFF3F8A4A); 2 -> Color(0xFFFFFFFF); 3 -> Color(0xFFE8803A); else -> Color(0xFF2E5A4A) }
        for ((dx, dy) in listOf(-.5f to -1.5f, .45f to -1.55f, 0f to -2.0f)) drawCircle(a(leaf), tr * .7f, tree + Offset(dx * tr, dy * tr))
        if (weather == 0) for (k in 0 until 4) drawCircle(a(Color(0xFFE8343A)), tr * .1f, tree + Offset((scatter(k, 9) - .5f) * tr * 1.4f, -tr * (1.3f + .6f * scatter(k, 11))))
    }
    when (weather) {
        0 -> for (k in 0 until 6) { val p = Offset(box.left + w * (.4f + .1f * k), ground + h * (.08f + .05f * (k % 2))); for (pp in 0 until 5) { val an = pp * 1.2566f; drawCircle(a(listOf(Color(0xFFFF8FB0), Color.White, Color(0xFFFFE27A))[k % 3]), m * .012f, p + Offset(cos(an), sin(an)) * (m * .012f)) } }
        1 -> { for (k in 0 until 2) { val p = Offset(box.left + w * (.5f + .25f * k), ground + h * (.15f + .05f * k)); drawOval(a(Color(0xFF8AB4D8)), Offset(p.x - m * .1f, p.y - m * .02f), Size(m * .2f, m * .04f))
                val rip = (t * .8f + k * .5f) % 1f; drawOval(a(Color.White.copy(alpha = (1f - rip) * .6f)), Offset(p.x - m * .1f * rip, p.y - m * .02f * rip), Size(m * .2f * rip + .1f, m * .04f * rip + .1f), style = Stroke(m * .004f)) }
            for (k in 0 until 40) { val x = box.left + w * scatter(k, 13); val y = box.top + ((t * 1.4f + scatter(k, 17)) % 1f) * h; drawLine(a(Color(0xFFDDE8F5).copy(alpha = .8f)), Offset(x, y), Offset(x - m * .012f, y + m * .05f), m * .005f, StrokeCap.Round) } }
        2 -> { val sm = Offset(box.left + w * .72f, ground + h * .02f); drawCircle(a(Color.White), m * .08f, sm); drawCircle(a(Color.White), m * .055f, sm - Offset(0f, m * .11f))
                drawCircle(a(Color(0xFF2A1830)), m * .008f, sm + Offset(-m * .018f, -m * .12f)); drawCircle(a(Color(0xFF2A1830)), m * .008f, sm + Offset(m * .018f, -m * .12f)); drawPath(Path().apply { moveTo(sm.x, sm.y - m * .105f); lineTo(sm.x + m * .05f, sm.y - m * .1f); lineTo(sm.x, sm.y - m * .095f); close() }, a(Color(0xFFFF8A2A)))
                for (k in 0 until 34) { val x = box.left + w * scatter(k, 19) + sin(t + k) * m * .02f; val y = box.top + ((t * .18f + scatter(k, 23)) % 1f) * h; drawCircle(a(Color.White), m * (.006f + .006f * scatter(k, 29)), Offset(x, y)) } }
        3 -> for (k in 0 until 10) { val x = box.left + ((t * .35f + scatter(k, 31)) % 1.2f - .1f) * w; val y = box.top + h * (.3f + .5f * scatter(k, 37)) + sin(t * 3f + k) * h * .05f
            rotate(t * 200f + k * 40f, Offset(x, y)) { drawOval(a(listOf(Color(0xFFE8803A), Color(0xFFD9503A), Color(0xFFFFC93C))[k % 3]), Offset(x - m * .02f, y - m * .01f), Size(m * .04f, m * .02f)) } }
        else -> { for (k in 0 until 5) { val p = Offset(box.left + w * (.35f + .12f * k), ground - h * (.02f - .01f * (k % 2))); val glow = .6f + .4f * sin(t * 3f + k)
                drawCircle(SafeBrush.radialGradient(listOf(a(Color(0xFFFFD27A).copy(alpha = .6f * glow)), Color.Transparent), p, m * .06f), m * .06f, p); drawCircle(a(listOf(Color(0xFFFF8FB0), Color(0xFFFFE27A), Color(0xFF9EE6FF))[k % 3]), m * .016f, p) } }
    }
}
