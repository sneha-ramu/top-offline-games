package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.topgames.core.games.LiquidSort
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal val LiquidInks = listOf(0xFFF0384B, 0xFF2F7BF2, 0xFFFFC61F, 0xFF33B55B, 0xFF9A4FE6, 0xFFFF8327, 0xFFFF76B4, 0xFF24C9CE, 0xFF8C5A3A, 0xFFB7DE3A, 0xFF3A3F8F, 0xFFC9D2E6).map { Color(it) }
internal val LiquidNames = listOf("red", "blue", "yellow", "green", "purple", "orange", "pink", "turquoise", "brown", "lime", "navy", "silver")
/** A quiet sign in every colour, so nobody has to tell them apart by colour alone. */
private val LiquidSigns = listOf(
    "M50 86C10 58 14 22 36 22C45 22 50 30 50 36C50 30 55 22 64 22C86 22 90 58 50 86Z", "M50 12C66 38 78 50 78 64C78 80 66 90 50 90C34 90 22 80 22 64C22 50 34 38 50 12Z",
    "M50 10L61 38L91 40L68 59L76 88L50 71L24 88L32 59L9 40L39 38Z", "M50 90C18 74 16 36 50 10C84 36 82 74 50 90Z", "M66 14C34 14 18 34 18 54C18 76 36 90 58 88C40 78 38 36 66 14Z",
    "M50 18A32 32 0 1 0 50 82A32 32 0 1 0 50 18Z", "M50 50C30 10 70 10 50 50C90 30 90 70 50 50C70 90 30 90 50 50C10 70 10 30 50 50Z", "M12 40C26 22 38 22 50 40C62 58 74 58 88 40L88 62C74 80 62 80 50 62C38 44 26 44 12 62Z",
    "M22 22L78 22L78 78L22 78Z", "M50 14L88 80L12 80Z", "M50 10L88 50L50 90L12 50Z", "M38 12L62 12L62 38L88 38L88 62L62 62L62 88L38 88L38 62L12 62L12 38L38 38Z"
)

/**
 * The inside of a tube, in tube widths: the mouth's middle is the origin, the bottom lies downwards.
 * Every level is found by area, so a tilted tube holds exactly as much as an upright one.
 */
internal object LiquidGlass {
    const val HALF = .405f; const val LONG = 3.72f; private const val HEAD = .50f; const val STEP = .5f
    private val shape: List<Offset> = buildList {
        add(Offset(HALF, 0f)); val n = 12; val c = LONG - HALF
        for (i in 0..n) { val a = i * PI.toFloat() / n; add(Offset(HALF * cos(a), c + HALF * sin(a))) }; add(Offset(-HALF, 0f))
    }
    fun points(turn: Float): List<Offset> { val c = cos(turn); val s = sin(turn); return shape.map { Offset(it.x * c - it.y * s, it.x * s + it.y * c) } }
    /** Area of the part of [p] lying lower than [y]. */
    private fun below(p: List<Offset>, y: Float): Float {
        var sum = 0f; var fx = 0f; var fy = 0f; var lx = 0f; var ly = 0f; var any = false
        fun put(x: Float, v: Float) { if (!any) { fx = x; fy = v; any = true } else sum += lx * v - x * ly; lx = x; ly = v }
        for (i in p.indices) { val a = p[i]; val b = p[(i + 1) % p.size]; if (a.y >= y) put(a.x, a.y); if ((a.y >= y) != (b.y >= y)) { val k = (y - a.y) / (b.y - a.y); put(a.x + (b.x - a.x) * k, y) } }
        if (any) sum += lx * fy - fx * ly; return abs(sum) / 2
    }
    private val unit = below(shape, HEAD) / LiquidSort.DEPTH
    /** How high [amount] layers stand in a tube turned like [p]. */
    fun level(p: List<Offset>, amount: Float): Float { var hi = p.minOf { it.y }; var lo = p.maxOf { it.y }; val want = amount * unit; repeat(18) { val m = (hi + lo) / 2; if (below(p, m) > want) hi = m else lo = m }; return (hi + lo) / 2 }
    /** The ends of the surface at height [y]. */
    fun ends(p: List<Offset>, y: Float): Pair<Float, Float> { var l = 99f; var r = -99f; for (i in p.indices) { val a = p[i]; val b = p[(i + 1) % p.size]; if ((a.y >= y) != (b.y >= y)) { val x = a.x + (b.x - a.x) * (y - a.y) / (b.y - a.y); l = minOf(l, x); r = maxOf(r, x) } }; return if (l > r) 0f to 0f else l to r }
    /** The turn at which [amount] layers just reach the lip. */
    private val turns = FloatArray(33) { i -> var a = 0f; var b = 1.75f; repeat(16) { val m = (a + b) / 2; val p = points(m); if (level(p, i / 8f) > p[0].y) a = m else b = m }; (a + b) / 2 }
    fun lip(amount: Float): Float { val k = (amount * 8).coerceIn(0f, 31.99f); val i = k.toInt(); return turns[i] + (turns[i + 1] - turns[i]) * (k - i) }
}

/** One drawing of a tube. [mouth] is the middle of its opening, [turn] its tilt in radians (clockwise), [sway] the slope of the surface. */
internal class LiquidLook(val mouth: Offset, val w: Float, val turn: Float = 0f, val sway: Float = 0f, val ripple: Float = 0f, val time: Float = 0f, val signs: Boolean = true)

internal fun DrawScope.drawLiquidTube(look: LiquidLook, stuff: List<Pair<Int, Float>>, glow: Float = 0f, cork: Float = 0f, dark: Boolean = false, between: (DrawScope.(Float) -> Unit)? = null) {
    val w = look.w; val m = look.mouth; val deg = look.turn * 180f / PI.toFloat(); val g = LiquidGlass
    val body = Path().apply { glassShape(m, w, .0f) }
    if (glow > .01f) rotate(deg, m) { for (k in 3 downTo 1) drawPath(body, Color(0xFFFFF0A0).copy(alpha = .20f * glow), style = Stroke(w * .13f * k, join = StrokeJoin.Round)) }
    rotate(deg, m) {
        drawPath(body, Brush.horizontalGradient(if (dark) listOf(Color(0x55DCEBFF), Color(0x22DCEBFF), Color(0x44DCEBFF)) else listOf(Color(0x99FFFFFF), Color(0x55F2FAFF), Color(0x88FFFFFF)), m.x - w / 2, m.x + w / 2))
        drawOval(Color.White.copy(alpha = if (dark) .16f else .40f), m + Offset(-w * .46f, -w * .10f), Size(w * .92f, w * .20f))
    }
    var surface = m.y + LiquidGlass.LONG * w
    if (stuff.isNotEmpty()) {
        val p = g.points(look.turn); val clip = Path().apply { p.forEachIndexed { i, o -> val q = m + o * w; if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
        // Equal neighbours are one body of liquid.
        val groups = ArrayList<Pair<Int, Float>>(); for ((c, a) in stuff) if (a > .004f) { if (groups.isNotEmpty() && groups.last().first == c) groups[groups.lastIndex] = c to groups.last().second + a else groups += c to a }
        var total = groups.sumOf { it.second.toDouble() }.toFloat(); val floor = m.y + p.maxOf { it.y } * w + w
        clipPath(clip) {
            for (i in groups.indices.reversed()) {
                val ink = LiquidInks[groups[i].first]; val y = g.level(p, total); val (a, b) = g.ends(p, y); val l = m.x + a * w; val r = m.x + b * w; val yy = m.y + y * w; val wide = (r - l).coerceAtLeast(1f); val top = i == groups.lastIndex
                val e = minOf(wide * .12f, w * .115f); val slope = tan(look.sway * if (top) 1f else .4f).coerceIn(-.5f, .5f)
                fun line(x: Float, arc: Float): Float { val u = ((x - l) / wide * 2 - 1).coerceIn(-1f, 1f); return yy + slope * (x - (l + r) / 2) + (if (top) sin(u * 7f + look.time * 17f) * look.ripple * w * .035f else 0f) + arc * e * sqrt(1 - u * u) }
                // Whatever lies lower than the surface is full, right up to the glass: the clip cuts it to shape.
                val fill = Path().apply { moveTo(l - w * 5f, floor); lineTo(l - w * 5f, line(l, 0f)); for (k in 0..12) { val x = l + wide * k / 12; lineTo(x, line(x, if (top) 0f else 1f)) }; lineTo(r + w * 5f, line(r, 0f)); lineTo(r + w * 5f, floor); close() }
                drawPath(fill, Brush.verticalGradient(listOf(lerp(ink, Color.White, .16f), ink, lerp(ink, Color.Black, .12f)), yy, yy + groups[i].second * w * .9f + w * .2f))
                if (!top) { val edge = Path().apply { for (k in 0..12) { val x = l + wide * k / 12; if (k == 0) moveTo(x, line(x, 1f)) else lineTo(x, line(x, 1f)) } }; drawPath(edge, Color.White.copy(alpha = .30f), style = Stroke(w * .022f)) }
                if (top) { surface = yy; rotate(look.sway * 57f, Offset((l + r) / 2, yy)) { drawOval(Brush.verticalGradient(listOf(lerp(ink, Color.White, .30f), lerp(ink, Color.White, .58f)), yy - e, yy + e), Offset(l, yy - e), Size(wide, e * 2)); drawOval(Color.White.copy(alpha = .55f), Offset(l, yy - e), Size(wide, e * 2), style = Stroke(w * .022f)) } }
                total -= groups[i].second
            }
        }
        between?.invoke(this, surface)
        val seen = 1f - abs(look.turn) * 3f
        if (look.signs && seen > 0f) { var from = 0f; for ((c, a) in stuff) { if (a > .9f) { val y = (g.level(p, from) + g.level(p, from + a)) / 2; val c0 = m + Offset(0f, y * w + w * .07f); sheet(c0 + Offset(0f, w * .012f), w * .30f) { drawPath(MatchInk.path(LiquidSigns[c]), lerp(LiquidInks[c], Color.Black, .45f).copy(alpha = .45f * seen)) }; sheet(c0, w * .30f) { drawPath(MatchInk.path(LiquidSigns[c]), Color.White.copy(alpha = (if (c == 11) .85f else .50f) * seen)) } }; from += a } }
    } else between?.invoke(this, surface)
    rotate(deg, m) { drawGlassFront(m, w, dark)
        if (cork > .01f) { val c = m + Offset(0f, -(1f - cork) * w * 1.3f); val a = cork.coerceIn(0f, 1f)
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFEBC48F), Color(0xFFC08A52), Color(0xFF8A5A30)), c.x - w * .38f, c.x + w * .38f), c + Offset(-w * .36f, -w * .30f), Size(w * .72f, w * .52f), CornerRadius(w * .09f), alpha = a); drawOval(Color(0xFFF6DDB4), c + Offset(-w * .36f, -w * .38f), Size(w * .72f, w * .19f), alpha = a); drawOval(Color(0xFF9A6A3C), c + Offset(-w * .36f, -w * .38f), Size(w * .72f, w * .19f), alpha = a * .5f, style = Stroke(w * .02f)); for ((x, y) in listOf(-.2f to -.12f, .12f to -.05f, -.05f to .06f, .22f to -.18f)) drawCircle(Color(0x668A5A30), w * .03f, c + Offset(x * w, y * w), alpha = a) }
    }
}

private fun Path.glassShape(m: Offset, w: Float, grow: Float) {
    val a = w * (.475f + grow); val low = m.y + LiquidGlass.LONG * w + w * .07f; moveTo(m.x - a, m.y); lineTo(m.x - a, low - a); cubicTo(m.x - a, low + a * .18f - a * .02f, m.x - a * .56f, low, m.x, low); cubicTo(m.x + a * .56f, low, m.x + a, low + a * .16f, m.x + a, low - a); lineTo(m.x + a, m.y); close()
}

private fun DrawScope.drawGlassFront(m: Offset, w: Float, dark: Boolean) {
    val long = LiquidGlass.LONG * w; val body = Path().apply { glassShape(m, w, 0f) }; val edge = if (dark) Color(0xFFDCE9FF) else Color(0xFF6F93B8)
    clipPath(body) {
        // The glass bends away at both sides.
        drawRect(Brush.horizontalGradient(0f to Color(0x550A2240), .16f to Color(0x10FFFFFF), .5f to Color.Transparent, .80f to Color(0x100A2240), 1f to Color(0x700A2240), startX = m.x - w * .475f, endX = m.x + w * .475f), m + Offset(-w / 2, 0f), Size(w, long + w * .1f))
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .42f), Color.White.copy(alpha = .08f)), m.y + w * .25f, m.y + long * .86f), m + Offset(-w * .33f, w * .30f), Size(w * .105f, long * .70f), CornerRadius(w * .06f))
        drawRoundRect(Color.White.copy(alpha = .34f), m + Offset(-w * .18f, w * .42f), Size(w * .04f, long * .30f), CornerRadius(w * .03f)); drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .45f), Color.Transparent), m.y + long * .3f, m.y + long * .95f), m + Offset(w * .335f, long * .3f), Size(w * .045f, long * .62f), CornerRadius(w * .03f))
        drawArc(Color.White.copy(alpha = .50f), 40f, 75f, false, m + Offset(-w * .36f, long - w * .74f), Size(w * .72f, w * .72f), style = Stroke(w * .045f, cap = StrokeCap.Round))
    }
    drawPath(body, edge.copy(alpha = .75f), style = Stroke(w * .035f)); drawPath(body, Color.White.copy(alpha = .55f), style = Stroke(w * .016f))
    // A thick lip.
    drawRoundRect(edge.copy(alpha = .85f), m + Offset(-w * .56f, -w * .105f), Size(w * 1.12f, w * .22f), CornerRadius(w * .11f)); drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFD5E6F7), Color(0xFFA9C4DF)), m.y - w * .09f, m.y + w * .10f), m + Offset(-w * .54f, -w * .085f), Size(w * 1.08f, w * .18f), CornerRadius(w * .09f)); drawRoundRect(Color.White.copy(alpha = .9f), m + Offset(-w * .42f, -w * .055f), Size(w * .42f, w * .045f), CornerRadius(w * .03f))
}

/** The falling liquid between a lip and a surface. [head] and [tail] are the lower and upper end, 0 at the lip and 1 at the surface. */
internal fun DrawScope.drawStream(from: Offset, to: Offset, ink: Color, w: Float, head: Float, tail: Float, time: Float) {
    if (head <= tail) return
    fun at(k: Float): Offset { val bend = 1f - (1f - k.coerceIn(0f, .22f) / .22f).let { it * it }; return Offset(from.x + (to.x - from.x) * bend, from.y + (to.y - from.y) * k) }
    val n = 16; val left = ArrayList<Offset>(); val right = ArrayList<Offset>()
    for (i in 0..n) { val k = tail + (head - tail) * i / n; val c = at(k); val r = w * (.105f - .035f * k + .008f * sin(k * 22f - time * 30f)) * minOf(1f, (k - tail) * 14f + .35f, (head - k) * 14f + .5f); left += c - Offset(r, 0f); right += c + Offset(r, 0f) }
    val p = Path().apply { moveTo(left[0].x, left[0].y); left.drop(1).forEach { lineTo(it.x, it.y) }; right.reversed().forEach { lineTo(it.x, it.y) }; close() }
    drawPath(p, ink, style = Stroke(w * .04f, join = StrokeJoin.Round, cap = StrokeCap.Round)); drawPath(p, Brush.horizontalGradient(listOf(lerp(ink, Color.White, .35f), ink, lerp(ink, Color.Black, .12f)), to.x - w * .12f, to.x + w * .12f))
    val s = Path().apply { for (i in 1 until n) { val q = left[i] + Offset(w * .05f, 0f); if (i == 1) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }; drawPath(s, Color.White.copy(alpha = .60f), style = Stroke(w * .030f, cap = StrokeCap.Round))
}

/** The shelf a row of tubes stands in. [y] is where the glass ends. */
internal fun DrawScope.drawTubeShelf(l: Float, r: Float, y: Float, w: Float, tubes: List<Float>) {
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55081830), Color.Transparent), Offset((l + r) / 2, y + w * .52f), (r - l) / 2), Offset(l, y + w * .38f), Size(r - l, w * .30f))
    val top = Path().apply { moveTo(l + w * .22f, y - w * .30f); lineTo(r - w * .22f, y - w * .30f); lineTo(r, y + w * .04f); lineTo(l, y + w * .04f); close() }
    drawPath(top, Brush.verticalGradient(listOf(Color(0xFFE3B27C), Color(0xFFF7D6A6)), y - w * .30f, y + w * .04f))
    for (x in tubes) { drawOval(Color(0xFF6B4224), Offset(x - w * .56f, y - w * .27f), Size(w * 1.12f, w * .27f)); drawOval(Color(0xFF3E2413), Offset(x - w * .51f, y - w * .24f), Size(w * 1.02f, w * .21f)) }
    drawWood(Offset(l, y + w * .02f), Size(r - l, w * .34f), w * .11f, MatchWood.Maple, 7, foot = w * .05f)
}
