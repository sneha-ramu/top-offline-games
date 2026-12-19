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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.topgames.core.games.Hill
import com.topgames.core.games.HillRoad
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

// Pictures for Hill Buggy: the lands, the cars, the driver. Cars are drawn in metres, so every number here is a real size.

internal class HillInk(val sky: List<Color>, val orb: Color, val far: Color, val farFoot: Color, val mid: Color, val midFoot: Color, val turf: Color, val turfDark: Color, val soil: Color, val deep: Color, val band: Color, val cloud: Color, val leaf: Color)

private fun c(v: Long) = Color(0xFF000000 or v)
private val DayLands = listOf(
    HillInk(listOf(c(0x58B7EE), c(0xA5DCF7), c(0xEAF7EC)), c(0xFFF4BE), c(0x9CCFC0), c(0xC7E7CF), c(0x6DB975), c(0x9AD48B), c(0x8EDB4B), c(0x4FA836), c(0xA8693B), c(0x6A3B22), c(0xC88A52), Color.White, c(0x49A447)),
    HillInk(listOf(c(0x55BFE6), c(0xAEE3EC), c(0xFFF0CC)), c(0xFFF6CF), c(0xE7A673), c(0xF6D3A2), c(0xDE8A50), c(0xF1B87C), c(0xFCD986), c(0xE5AC55), c(0xD99A52), c(0x9A5C30), c(0xEDB56E), Color.White, c(0x57A25B)),
    HillInk(listOf(c(0x7DB9DC), c(0xF5DDB4), c(0xFFEFD0)), c(0xFFF2C4), c(0xD89A79), c(0xF0C79C), c(0xC5713F), c(0xE7A45E), c(0xC9C14A), c(0x93902F), c(0x8A553A), c(0x56301F), c(0xAE7550), c(0xFFF8EA), c(0xE8812F)),
    HillInk(listOf(c(0x6FB2E6), c(0xBFE0F6), c(0xF3FAFF)), c(0xFFFDEB), c(0x9DBFDF), c(0xD8EAF7), c(0x7FA9CC), c(0xC3DDEF), c(0xFFFFFF), c(0xC5DFF2), c(0x7C8FA8), c(0x47566E), c(0xA0B4CB), Color.White, c(0x3F7F72)),
    HillInk(listOf(c(0x232457), c(0x4A3F86), c(0x9A76A8)), c(0xFFF5DC), c(0x8A86B4), c(0xA9A3CB), c(0x6D6898), c(0x8F89B8), c(0xE4E0F0), c(0xB4AFCB), c(0x8C86A8), c(0x565072), c(0xA8A2C2), c(0xB9A8E0), c(0x7FD6C8))
)
private val NightLands = listOf(
    HillInk(listOf(c(0x12173F), c(0x2C3270), c(0x6C5A96)), c(0xF6F1D8), c(0x343F70), c(0x4C5488), c(0x1F4A50), c(0x2F6560), c(0x4E9B58), c(0x2A6A44), c(0x5B3A3C), c(0x2F1D2A), c(0x7C5248), c(0x7C84BC), c(0x2B6E49)),
    HillInk(listOf(c(0x1A1440), c(0x5B2F62), c(0xC36B62)), c(0xFFEBC6), c(0x6A3A5E), c(0x8C4D68), c(0x4D2A4E), c(0x6E3B5A), c(0xD29A68), c(0xA16A50), c(0x7E4A44), c(0x432233), c(0x9F6352), c(0xA86F8C), c(0x3F7660)),
    HillInk(listOf(c(0x1C1338), c(0x55294F), c(0xB0584A)), c(0xFFE4B6), c(0x5F3150), c(0x7E4455), c(0x4A2338), c(0x6F3642), c(0x8E7A38), c(0x5F5128), c(0x54302E), c(0x2E181E), c(0x744440), c(0x95617C), c(0xB4602E)),
    HillInk(listOf(c(0x0B1738), c(0x1F3F72), c(0x5C8DB4)), c(0xF1F8FF), c(0x2F5684), c(0x4C77A2), c(0x24446E), c(0x3A628C), c(0xCFE3F5), c(0x8FB2D4), c(0x43577C), c(0x23314F), c(0x5F77A0), c(0x7FA4CC), c(0x2A5C62)),
    HillInk(listOf(c(0x07071E), c(0x17143F), c(0x3D2A66)), c(0xFFF5DC), c(0x3A3664), c(0x4C4778), c(0x2C2950), c(0x403B68), c(0xBDB8D2), c(0x8781A4), c(0x5E587C), c(0x2F2A48), c(0x76709A), c(0x51467F), c(0x57B5AB))
)
internal fun hillInk(land: Int, dark: Boolean) = (if (dark) NightLands else DayLands)[land]

// ==================== THE LAND ====================

private fun smooth(x: Float, salt: Int): Float { val i = floor(x).toInt(); val f = x - i; val u = f * f * (3 - 2 * f); return scatter(i, salt) * (1 - u) + scatter(i + 1, salt) * u }

/** Sky and far hills. [at] is how far the picture has moved, in metres; [lift] lets far things sink a little when you climb. */
internal fun DrawScope.drawHillSky(land: Int, dark: Boolean, at: Float, m: Float, time: Float, lift: Float, horizon: Float, path: Path) {
    val k = hillInk(land, dark); val w = size.width; val h = size.height; val u = minOf(w, h)
    drawRect(Brush.verticalGradient(listOf(k.sky[0], k.sky[1], k.sky[2]), 0f, horizon * 1.05f))
    val moon = land == 4
    if (dark || moon) for (i in 0 until 46) { val b = scatter(i, 5); drawCircle(Color.White, u * (.0014f + .0024f * b), Offset(w * scatter(i, 1), horizon * .9f * scatter(i, 2)), alpha = .35f + .5f * abs(sin(time * (.6f + b) + i))) }
    val orb = Offset(w * .76f, horizon * .26f)
    if (moon) { // Home, far away.
        val r = u * .105f; drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(c(0x6FC6FF).copy(alpha = .40f), Color.Transparent), orb, r * 2f), r * 2f, orb)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(c(0x8FDBFF), c(0x2F7FD0), c(0x14357C)), orb - Offset(r * .4f, r * .4f), r * 1.8f), r, orb)
        path.rewind(); path.addOval(Rect(orb, r)); clipPath(path) { for ((x, y, q) in listOf(Triple(-.4f, -.35f, .42f), Triple(-.1f, .05f, .30f), Triple(.45f, .45f, .40f), Triple(.35f, -.55f, .22f))) drawOval(c(0x63B86A), orb + Offset((x - q) * r, (y - q * .6f) * r), Size(q * 2 * r, q * 1.3f * r)); drawOval(Color.White.copy(alpha = .75f), orb + Offset(-r, -r * .18f), Size(r * 1.3f, r * .16f)); drawCircle(Color.Black.copy(alpha = .28f), r * 1.1f, orb + Offset(r * .75f, r * .6f)) }
    } else {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(k.orb.copy(alpha = if (dark) .35f else .75f), Color.Transparent), orb, u * .34f), u * .34f, orb); drawCircle(k.orb, u * .062f, orb)
        if (dark) drawCircle(k.sky[0].copy(alpha = .9f), u * .054f, orb + Offset(u * .026f, -u * .014f))
        for (i in 0..4) { val span = w * 1.5f; val x = ((scatter(i, 7) * span - at * m * .02f - time * u * .006f).mod(span)) - w * .25f; drawPuffCloud(Offset(x, horizon * (.10f + .42f * scatter(i, 8))), u * (.045f + .035f * scatter(i, 9)), k.cloud.copy(alpha = (if (dark) .22f else .80f) * (.6f + .4f * scatter(i, 10)))) }
    }
    val unit = u * .10f
    // Far range.
    val base1 = horizon + lift * .10f; val tall1 = horizon * .44f
    drawRidge(at * m * .05f, base1, tall1, k.far, k.farFoot, path, 44) { x -> val q = x / unit; when (land) {
        1 -> { val v = smooth(q * .32f, 3); val mesa = ((v - .45f) * 7f).coerceIn(0f, 1f); .18f + .55f * mesa + .05f * smooth(q * 1.7f, 4) }
        3 -> .12f + .80f * abs(((q * .30f + .6f * smooth(q * .3f, 2)).mod(1f)) * 2 - 1).let { 1 - it } * (.55f + .45f * smooth(q * .28f, 8)) + .06f * smooth(q * 2.3f, 9)
        4 -> .10f + .35f * smooth(q * .5f, 3) + .06f * smooth(q * 2f, 5)
        else -> .20f + .52f * smooth(q * .36f, 3) + .10f * smooth(q * 1.1f, 4)
    } }
    // Nearer hills with a row of trees or rocks on them.
    val slide = at * m * .16f; val base2 = horizon + lift * .25f + horizon * .10f; val tall2 = horizon * .30f
    val low = { x: Float -> val q = x / unit; .16f + .55f * smooth(q * .42f + 9f, 6) + .05f * smooth(q * 1.6f, 7) }
    drawRidge(slide, base2, tall2, k.mid, k.midFoot, path, 44, low)
    val gap = unit * .62f
    for (i in floor((slide - unit) / gap).toInt()..floor((slide + w + unit) / gap).toInt()) {
        val v = scatter(i, 14); if (v < .42f) continue
        val x = i * gap + scatter(i, 15) * gap * .7f; val p = Offset(x - slide, base2 - tall2 * low(x) + unit * .05f); val s = unit * (.22f + .24f * v); val col = lerp(k.mid, k.leaf, .45f)
        when (land) {
            3 -> { path.rewind(); path.moveTo(p.x, p.y - s * 2.1f); path.lineTo(p.x + s * .62f, p.y); path.lineTo(p.x - s * .62f, p.y); path.close(); drawPath(path, col) }
            1 -> drawRoundRect(col, p + Offset(-s * .14f, -s * 1.3f), Size(s * .28f, s * 1.4f), CornerRadius(s * .14f))
            4 -> drawOval(lerp(k.mid, Color.Black, .12f), p + Offset(-s, -s * .10f), Size(s * 2f, s * .5f))
            else -> { drawRect(lerp(col, Color.Black, .25f), p + Offset(-s * .07f, -s * .6f), Size(s * .14f, s * .7f)); drawOval(col, p + Offset(-s * .55f, -s * 1.65f), Size(s * 1.1f, s * 1.25f)); drawOval(lerp(col, Color.White, .12f), p + Offset(-s * .42f, -s * 1.55f), Size(s * .6f, s * .6f)) }
        }
    }
}

/** A thing standing beside the road, chosen by its number. [p] is the foot of it, [m] pixels a metre. */
internal fun DrawScope.drawHillThing(land: Int, k: HillInk, i: Int, p: Offset, m: Float, time: Float, path: Path) {
    val v = scatter(i, 31); val s = m * (.8f + .5f * scatter(i, 32)); val sway = sin(time * 1.1f + i) * 1.6f
    fun shade(w: Float) = drawOval(Color.Black.copy(alpha = .13f), p + Offset(-w / 2, -w * .07f), Size(w, w * .16f))
    fun tree(leaf: Color, round: Boolean) = rotate(sway, p) {
        val trunk = c(0x7A4B2C); drawRoundRect(Brush.horizontalGradient(listOf(lerp(trunk, Color.White, .18f), trunk, lerp(trunk, Color.Black, .3f)), p.x - s * .16f, p.x + s * .16f), p + Offset(-s * .13f, -s * 1.5f), Size(s * .26f, s * 1.55f), CornerRadius(s * .08f))
        for ((x, y, r) in if (round) RoundCrown else TallCrown) { val q = p + Offset(x * s, y * s); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(leaf, Color.White, .30f), leaf, lerp(leaf, Color.Black, .26f)), q - Offset(r * s * .4f, r * s * .5f), r * s * 1.6f), r * s, q) }
    }
    fun pine(snow: Boolean) = rotate(sway * .5f, p) {
        drawRect(c(0x5D3F30), p + Offset(-s * .10f, -s * .5f), Size(s * .20f, s * .5f))
        for (j in 0..2) { val y = p.y - s * (.35f + j * .72f); val hw = s * (.85f - j * .20f); val t = s * 1.15f
            fun tri(q: Float, dy: Float) { path.rewind(); path.moveTo(p.x, y - t); path.quadraticTo(p.x + hw * q * .45f, y - t * .35f, p.x + hw * q, y - dy); path.quadraticTo(p.x, y + s * .10f - dy, p.x - hw * q, y - dy); path.quadraticTo(p.x - hw * q * .45f, y - t * .35f, p.x, y - t); path.close() }
            tri(1f, 0f); drawPath(path, Brush.horizontalGradient(listOf(lerp(k.leaf, Color.White, .22f), k.leaf, lerp(k.leaf, Color.Black, .25f)), p.x - hw, p.x + hw)); if (snow) { tri(.66f, t * .34f); drawPath(path, Color.White.copy(alpha = .92f)) } }
    }
    when (land) {
        0 -> when { v < .30f -> { shade(s * 1.8f); tree(k.leaf, true) }; v < .48f -> { shade(s * 1.4f); tree(lerp(k.leaf, c(0x9ED94A), .4f), false) }
            v < .66f -> { for ((x, r) in listOf(-.42f to .34f, .38f to .30f, 0f to .44f)) { val q = p + Offset(x * s, -r * s * .7f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(k.leaf, Color.White, .28f), lerp(k.leaf, Color.Black, .16f)), q - Offset(s * .12f, s * .16f), r * s * 1.5f), r * s, q) } ; if (v > .56f) for (j in 0..4) drawCircle(c(0xFF6B81), s * .055f, p + Offset((j - 2) * s * .17f, -s * (.30f + .22f * scatter(i * 5 + j, 3)))) }
            else -> for (j in 0..2) { val q = p + Offset((j - 1) * s * .30f, 0f); val top = q + Offset(sway * s * .012f, -s * (.34f + .12f * scatter(i + j, 4))); drawLine(k.turfDark, q, top, s * .04f, StrokeCap.Round); val col = listOf(c(0xFFD84D), c(0xFF7DA0), Color.White, c(0xB488F0))[(scatter(i + j, 5) * 4).toInt().coerceIn(0, 3)]; for (a in 0..4) drawCircle(col, s * .065f, top + Offset(cos(a * 1.2566f) * s * .075f, sin(a * 1.2566f) * s * .075f)); drawCircle(c(0xFFB020), s * .05f, top) } }
        1 -> when { v < .45f -> { shade(s * 1.3f); val g = Brush.horizontalGradient(listOf(lerp(k.leaf, Color.White, .30f), k.leaf, lerp(k.leaf, Color.Black, .28f)), p.x - s * .22f, p.x + s * .22f)
                fun arm(q: Float, y: Float, up: Float) { path.rewind(); path.moveTo(p.x, p.y - s * y); path.lineTo(p.x + q * s * .48f, p.y - s * y); path.lineTo(p.x + q * s * .48f, p.y - s * (y + up)); drawPath(path, k.leaf, style = Stroke(s * .24f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, lerp(k.leaf, Color.White, .2f), style = Stroke(s * .07f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                arm(-1f, .75f, .55f); if (v < .25f) arm(1f, 1.0f, .45f); drawRoundRect(g, p + Offset(-s * .19f, -s * 1.8f), Size(s * .38f, s * 1.85f), CornerRadius(s * .19f)); for (j in -1..1) drawLine(lerp(k.leaf, Color.Black, .22f), p + Offset(j * s * .09f, -s * 1.6f), p + Offset(j * s * .09f, -s * .1f), s * .018f); if (v < .2f) for (a in 0..4) drawCircle(c(0xFF7DA0), s * .07f, p + Offset(cos(a * 1.2566f) * s * .08f, -s * 1.84f + sin(a * 1.2566f) * s * .06f)) }
            v < .75f -> stone(p, s * .7f, lerp(k.soil, Color.White, .12f), i, path); else -> for (j in -2..2) drawLine(c(0xB9A04C), p, p + Offset(j * s * .14f + sway * .01f * s, -s * (.42f - abs(j) * .05f)), s * .035f, StrokeCap.Round) }
        2 -> when { v < .38f -> { shade(s * 1.8f); tree(listOf(c(0xEE8A2E), c(0xD9512C), c(0xF2B53A))[(scatter(i, 6) * 3).toInt().coerceIn(0, 2)].let { lerp(it, k.sky[0], if (k.cloud == Color.White || k.cloud == c(0xFFF8EA)) 0f else .35f) }, v < .2f) }
            v < .55f -> { drawRoundRect(c(0xF7EBD6), p + Offset(-s * .09f, -s * .32f), Size(s * .18f, s * .34f), CornerRadius(s * .07f)); path.rewind(); path.moveTo(p.x - s * .30f, p.y - s * .26f); path.quadraticTo(p.x - s * .28f, p.y - s * .62f, p.x, p.y - s * .62f); path.quadraticTo(p.x + s * .28f, p.y - s * .62f, p.x + s * .30f, p.y - s * .26f); path.quadraticTo(p.x, p.y - s * .16f, p.x - s * .30f, p.y - s * .26f); path.close(); drawPath(path, Brush.verticalGradient(listOf(c(0xF2604A), c(0xB92F2E)), p.y - s * .62f, p.y - s * .2f)); for ((x, y, r) in listOf(Triple(-.13f, -.42f, .05f), Triple(.06f, -.50f, .045f), Triple(.16f, -.36f, .04f))) drawCircle(Color.White, r * s, p + Offset(x * s, y * s)) }
            v < .70f -> { for (j in intArrayOf(-2, 2, -1, 1, 0)) drawOval(Brush.verticalGradient(listOf(c(0xFFB04A), c(0xDB6A1E)), p.y - s * .44f, p.y), p + Offset(j * s * .11f - s * .16f, -s * .44f), Size(s * .32f, s * .46f)); drawLine(c(0x5E7A32), p + Offset(0f, -s * .42f), p + Offset(s * .05f, -s * .56f), s * .07f, StrokeCap.Round) }
            else -> for (j in -2..2) drawLine(lerp(k.turf, c(0xC98A35), .5f), p, p + Offset(j * s * .12f + sway * .012f * s, -s * (.40f - abs(j) * .05f)), s * .035f, StrokeCap.Round) }
        3 -> when { v < .52f -> { shade(s * 1.5f); pine(true) }
            v < .64f -> { val y = p.y; for ((r, up) in listOf(.34f to .26f, .25f to .70f, .18f to 1.04f)) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, c(0xC4DDF2)), Offset(p.x - r * s * .3f, y - up * s - r * s * .3f), r * s * 1.7f), r * s, Offset(p.x, y - up * s)); for (q in intArrayOf(-1, 1)) drawCircle(c(0x2A3350), s * .026f, Offset(p.x + q * s * .065f, y - s * 1.08f)); path.rewind(); path.moveTo(p.x, y - s * 1.03f); path.lineTo(p.x - s * .20f, y - s * .99f); path.lineTo(p.x, y - s * .97f); path.close(); drawPath(path, c(0xF5862E)); drawLine(c(0xE04358), Offset(p.x - s * .16f, y - s * .89f), Offset(p.x + s * .16f, y - s * .89f), s * .085f, StrokeCap.Round); drawLine(c(0xE04358), Offset(p.x + s * .12f, y - s * .89f), Offset(p.x + s * .19f, y - s * .66f), s * .07f, StrokeCap.Round) }
            else -> stone(p, s * .6f, c(0xA9BDD2), i, path, snow = true) }
        else -> when { v < .55f -> stone(p, s * (.4f + .5f * v), k.turfDark, i, path); v < .72f -> { drawOval(lerp(k.turfDark, Color.Black, .22f), p + Offset(-s * .7f, -s * .10f), Size(s * 1.4f, s * .26f)); drawOval(k.turf, p + Offset(-s * .7f, -s * .13f), Size(s * 1.4f, s * .26f), style = Stroke(s * .05f)) }
            v < .80f -> { drawLine(c(0xE8E8F4), p, p + Offset(0f, -s * 1.5f), s * .05f, StrokeCap.Round); path.rewind(); path.moveTo(p.x, p.y - s * 1.5f); path.lineTo(p.x + s * .8f, p.y - s * 1.42f); path.lineTo(p.x + s * .8f, p.y - s * .98f); path.lineTo(p.x, p.y - s * 1.02f); path.close(); drawPath(path, Brush.horizontalGradient(listOf(c(0xFF8A5C), c(0xFFC24F)), p.x, p.x + s * .8f)); drawCircle(Color.White, s * .10f, p + Offset(s * .4f, -s * 1.23f)) }
            else -> for (j in -1..1) { val q = p + Offset(j * s * .26f, 0f); val hh = s * (.55f - .18f * abs(j)); path.rewind(); path.moveTo(q.x - s * .11f, q.y); path.lineTo(q.x - s * .09f, q.y - hh * .7f); path.lineTo(q.x, q.y - hh); path.lineTo(q.x + s * .10f, q.y - hh * .65f); path.lineTo(q.x + s * .11f, q.y); path.close(); drawPath(path, Brush.horizontalGradient(listOf(lerp(k.leaf, Color.White, .6f), k.leaf), q.x - s * .1f, q.x + s * .1f)) } }
    }
}
private val RoundCrown = listOf(Triple(-.52f, -1.65f, .50f), Triple(.52f, -1.62f, .48f), Triple(0f, -2.15f, .62f), Triple(0f, -1.6f, .55f))
private val TallCrown = listOf(Triple(0f, -1.45f, .48f), Triple(0f, -2.0f, .46f), Triple(0f, -2.5f, .34f))

private fun DrawScope.stone(p: Offset, s: Float, col: Color, i: Int, path: Path, snow: Boolean = false) {
    fun top(k: Float) { path.rewind(); path.moveTo(p.x - s * .6f, p.y + s * .08f); path.lineTo(p.x - s * .52f, p.y - s * .36f * k); path.lineTo(p.x - s * (.10f + .15f * scatter(i, 41)), p.y - s * .66f * k); path.lineTo(p.x + s * .34f, p.y - s * .50f * k); path.lineTo(p.x + s * .60f, p.y + s * .08f); path.close() }
    top(1f); drawPath(path, Brush.linearGradient(listOf(lerp(col, Color.White, .32f), col, lerp(col, Color.Black, .30f)), p + Offset(-s * .5f, -s * .6f), p + Offset(s * .5f, 0f)))
    if (snow) drawLine(Color.White, p + Offset(-s * .42f, -s * .40f), p + Offset(s * .28f, -s * .50f), s * .20f, StrokeCap.Round)
}

// ==================== THE CAR ====================

/** How the car looks this moment. Angles in degrees. */
internal class CarPose(val backY: Float = 0f, val frontY: Float = 0f, val backTurn: Float = 0f, val frontTurn: Float = 0f, val bobX: Float = 0f, val bobY: Float = 0f, val face: Int = 0, val time: Float = 0f, val push: Float = 0f, val night: Boolean = false)

private val CarPaint = listOf(c(0xF2503B), c(0x2E9E8F), c(0x2F7DEB), c(0x9A4FE0), c(0xF4F1EA))
private val Trim = listOf(c(0xFFC23D), c(0xF3E3C0), c(0xFFFFFF), c(0xFFB62E), c(0xF0A63A))
private val Tin = Brush.linearGradient(listOf(c(0xF5F8FB), c(0xAEB9C6), c(0x6E7988)), Offset(-.2f, -.2f), Offset(.2f, .2f))
internal val HillDriver = CarPaint

/** Draws car [kind] with its middle at [at], [m] pixels a metre, turned by [angle] degrees. */
internal fun DrawScope.drawHillCar(kind: Int, at: Offset, m: Float, angle: Float, pose: CarPose, path: Path = Path()) = withTransform({ translate(at.x, at.y); rotate(angle, Offset.Zero); scale(m, m, Offset.Zero) }) {
    val s = Hill.Cars[kind]; val paint = CarPaint[kind]; val trim = Trim[kind]; val steel = c(0x4A4658)
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, col: Color) = drawLine(col, Offset(x0, y0), Offset(x1, y1), w, StrokeCap.Round)
    fun poly(brush: Brush, vararg p: Float) { path.rewind(); path.moveTo(p[0], p[1]); for (i in 2 until p.size step 2) path.lineTo(p[i], p[i + 1]); path.close(); drawPath(path, brush); drawPath(path, brush, style = Stroke(.07f, join = StrokeJoin.Round)) }
    fun body(brush: Brush, build: Path.() -> Unit) { path.rewind(); path.build(); path.close(); drawPath(path, brush) }
    val down = { col: Color, a: Float, b: Float -> Brush.verticalGradient(listOf(lerp(col, Color.White, .34f), col, lerp(col, Color.Black, .24f)), a, b) }
    // Arms and springs to the wheels, behind everything.
    for ((x, y, d) in listOf(Triple(-s.back, pose.backY, -1), Triple(s.front, pose.frontY, 1))) {
        val wy = s.hang + y; line(x - d * .62f, .10f, x, wy, .085f, steel)
        val tx = x - d * .12f; val ty = -.22f; val n = 7; line(tx, ty, x, wy, .05f, c(0x9AA4B2))
        path.rewind(); for (i in 0..n) { val k = .12f + .76f * i / n; val q = (if (i % 2 == 0) -1 else 1) * .085f; val px = tx + (x - tx) * k + q; val py = ty + (wy - ty) * k; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        drawPath(path, c(0xFFD24A), style = Stroke(.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    // ---- Behind the driver.
    when (kind) {
        0 -> { line(-.62f, -.40f, -.50f, -1.22f, .075f, steel); line(-.50f, -1.22f, -1.02f, -.34f, .065f, steel); drawRoundRect(Tin, Offset(-1.18f, -.52f), Size(.46f, .34f), CornerRadius(.07f)); for (i in 0..2) line(-1.12f + i * .14f, -.48f, -1.12f + i * .14f, -.24f, .03f, steel); line(-1.14f, -.30f, -1.42f, -.46f, .09f, c(0x8A93A2)) }
        1 -> { drawRoundRect(c(0x2B2735), Offset(-1.42f, -.72f), Size(.20f, .74f), CornerRadius(.09f)); line(-.74f, -.40f, -.74f, -1.36f, .08f, steel); line(-.74f, -1.36f, .18f, -1.40f, .07f, steel) }
        2 -> { line(-1.12f, -.30f, -1.22f, -.80f, .06f, steel); poly(down(trim, -.98f, -.78f), -1.44f, -.94f, -1.02f, -.84f, -1.02f, -.76f, -1.44f, -.84f) }
        3 -> { line(-.62f, -.40f, -.56f, -1.34f, .10f, steel); for (i in 0..2) { drawCircle(c(0xFFF2B8), .075f, Offset(-.60f + i * .17f, -1.42f)); drawCircle(steel, .075f, Offset(-.60f + i * .17f, -1.42f), style = Stroke(.03f)) } }
        4 -> { line(-.86f, -.40f, -.86f, -1.26f, .05f, c(0xB9BECB)); withTransform({ translate(-.86f, -1.30f); rotate(sin(pose.time * .7f) * 14f - 24f, Offset.Zero) }) { path.rewind(); path.moveTo(-.34f, -.12f); path.quadraticTo(0f, .22f, .34f, -.12f); path.close(); drawPath(path, down(Color.White, -.15f, .10f)); line(0f, -.05f, 0f, -.28f, .03f, c(0xB9BECB)); drawCircle(c(0xFF5D5D), .045f, Offset(0f, -.30f)) } }
    }
    // ---- The driver: seat, body, arm, head.
    val hx = s.headX + pose.bobX; val hy = s.headY + pose.bobY
    drawRoundRect(c(0x2E2A3A), Offset(s.headX - .36f, s.headY + .28f), Size(.20f, .62f), CornerRadius(.08f))
    val suit = if (kind == 4) c(0xF0F3F8) else trim.let { if (kind == 1) c(0xE0683C) else if (kind == 2) c(0xF04E5C) else it }
    body(Brush.horizontalGradient(listOf(lerp(suit, Color.White, .25f), suit, lerp(suit, Color.Black, .22f)), s.headX - .25f, s.headX + .28f)) { moveTo(s.headX - .24f, -.28f); quadraticTo(hx - .30f, hy + .20f, hx, hy + .20f); quadraticTo(hx + .26f, hy + .22f, s.headX + .24f, -.28f) }
    drawHillDriver(hx, hy, kind, pose, path)
    val up = pose.face == 1; val sx = hx + .03f; val sy = hy + .38f; val wx = s.headX + .52f; val wy = s.headY + .60f
    // Anchor the hands to the wheel even as the helmet bobs over a crest.
    line(wx + .02f, wy - .13f, wx + .10f, wy + .13f, .06f, c(0x24202E))
    line(wx + .06f, wy, wx + .27f, wy + .14f, .055f, steel)
    val topGrip = Offset(wx + .03f, wy - .09f)
    line(sx - .04f, sy + .02f, topGrip.x, topGrip.y, .10f, lerp(suit, Color.Black, .32f))
    drawCircle(c(0xECB784), .065f, topGrip)
    if (!up) {
        val elbow = Offset(sx + .13f, sy + .22f)
        val grip = Offset(wx + .08f, wy + .07f)
        val sleeve = lerp(suit, Color.Black, .10f)
        drawLine(sleeve, Offset(sx, sy), elbow, .14f, StrokeCap.Round)
        drawLine(sleeve, elbow, grip, .115f, StrokeCap.Round)
        drawCircle(c(0xFFD9B5), .075f, grip)
    }
    else { val w = sin(pose.time * 14f) * .05f; path.rewind(); path.moveTo(sx, sy); path.quadraticTo(sx + .28f, sy - .02f, sx + .40f + w, sy - .50f); drawPath(path, lerp(suit, Color.Black, .10f), style = Stroke(.135f, cap = StrokeCap.Round)); drawCircle(c(0xFFD9B5), .08f, Offset(sx + .40f + w, sy - .54f)) }
    // ---- The car in front of him.
    when (kind) {
        0 -> {
            body(down(paint, -.56f, .24f)) { moveTo(-1.16f, -.26f); lineTo(-.60f, -.34f); quadraticTo(-.40f, -.10f, .10f, -.14f); quadraticTo(.36f, -.20f, .48f, -.52f); quadraticTo(.98f, -.48f, 1.26f, -.20f); quadraticTo(1.36f, -.02f, 1.20f, .10f); quadraticTo(.9f, .24f, .5f, .24f); lineTo(-.9f, .24f); quadraticTo(-1.2f, .2f, -1.16f, -.26f) }
            path.rewind(); path.moveTo(.50f, -.46f); path.quadraticTo(.92f, -.42f, 1.16f, -.22f); drawPath(path, Color.White.copy(alpha = .55f), style = Stroke(.05f, cap = StrokeCap.Round))
            poly(SolidColor(trim), -.92f, .02f, .62f, .02f, .80f, .08f, -.92f, .10f); line(.46f, -.50f, .34f, -.86f, .05f, steel); line(.34f, -.86f, .46f, -.50f, .03f, c(0xCFE9F7)); line(-.62f, .30f, .62f, .30f, .08f, steel)
        }
        1 -> {
            body(down(paint, -.62f, .26f)) { moveTo(-1.24f, -.46f); lineTo(-.46f, -.46f); lineTo(-.40f, -.16f); lineTo(.26f, -.16f); lineTo(.34f, -.52f); lineTo(1.14f, -.48f); quadraticTo(1.26f, -.46f, 1.26f, -.30f); lineTo(1.26f, .10f); quadraticTo(1.26f, .24f, 1.12f, .24f); lineTo(-1.12f, .24f); quadraticTo(-1.24f, .24f, -1.24f, .10f) }
            line(.38f, -.49f, 1.10f, -.45f, .05f, Color.White.copy(alpha = .5f)); line(-1.16f, -.42f, -.54f, -.42f, .05f, Color.White.copy(alpha = .4f)); poly(Brush.linearGradient(listOf(c(0xE8F8FF).copy(alpha = .75f), c(0x9FD6F2).copy(alpha = .45f)), Offset(.2f, -1.2f), Offset(.4f, -.5f)), .30f, -.56f, .16f, -1.14f, .22f, -1.14f, .40f, -.56f); line(.34f, -.54f, .18f, -1.18f, .05f, steel)
            drawRoundRect(steel, Offset(1.14f, -.02f), Size(.22f, .20f), CornerRadius(.05f)); line(-.36f, .12f, .28f, .12f, .04f, lerp(paint, Color.Black, .35f)); drawRoundRect(trim, Offset(.50f, -.28f), Size(.52f, .09f), CornerRadius(.04f))
        }
        2 -> {
            body(down(paint, -.48f, .24f)) { moveTo(-1.30f, -.30f); quadraticTo(-.90f, -.44f, -.56f, -.34f); lineTo(-.44f, -.06f); lineTo(.12f, -.06f); quadraticTo(.22f, -.40f, .44f, -.38f); quadraticTo(1.02f, -.28f, 1.52f, .06f); quadraticTo(1.58f, .18f, 1.40f, .20f); lineTo(-1.20f, .22f); quadraticTo(-1.36f, .10f, -1.30f, -.30f) }
            path.rewind(); path.moveTo(.46f, -.32f); path.quadraticTo(1.0f, -.22f, 1.40f, .04f); drawPath(path, Color.White.copy(alpha = .6f), style = Stroke(.05f, cap = StrokeCap.Round)); poly(SolidColor(trim), -1.18f, .0f, .90f, .0f, 1.30f, .10f, -1.18f, .10f); poly(Brush.linearGradient(listOf(c(0xE8F8FF).copy(alpha = .8f), c(0x9FD6F2).copy(alpha = .5f)), Offset(.1f, -.8f), Offset(.4f, -.3f)), .24f, -.42f, .12f, -.70f, .17f, -.70f, .42f, -.40f)
            drawCircle(Color.White, .17f, Offset(.62f, -.10f)); drawCircle(c(0xF04E5C), .17f, Offset(.62f, -.10f), style = Stroke(.04f)); poly(SolidColor(c(0xF04E5C)), .60f, -.18f, .66f, -.18f, .64f, -.02f, .58f, -.02f)
        }
        3 -> {
            body(down(paint, -.66f, .26f)) { moveTo(-1.30f, -.52f); lineTo(-.52f, -.48f); lineTo(-.44f, -.14f); lineTo(.26f, -.14f); lineTo(.36f, -.62f); lineTo(1.02f, -.58f); quadraticTo(1.32f, -.54f, 1.34f, -.26f); lineTo(1.30f, .12f); lineTo(.62f, .12f); quadraticTo(.30f, .26f, 0f, .26f); quadraticTo(-.34f, .26f, -.60f, .12f); lineTo(-1.30f, .12f); quadraticTo(-1.40f, -.2f, -1.30f, -.52f) }
            body(Brush.verticalGradient(listOf(c(0xFFE05C), c(0xFF8A1F)), -.4f, .1f)) { moveTo(1.26f, -.30f); lineTo(.70f, -.36f); lineTo(.82f, -.26f); lineTo(.30f, -.24f); lineTo(.60f, -.16f); lineTo(.16f, -.06f); lineTo(.80f, -.06f); lineTo(.70f, .02f); lineTo(1.28f, .02f) }
            line(.40f, -.58f, 1.02f, -.54f, .05f, Color.White.copy(alpha = .5f)); line(.36f, -.62f, .24f, -1.06f, .05f, steel); line(-1.2f, .22f, 1.2f, .22f, .09f, steel); for (i in 0..1) line(-1.22f - i * .03f, -.60f, -1.22f - i * .03f, -1.0f, .07f, c(0xB7C0CC))
        }
        4 -> {
            body(down(paint, -.46f, .24f)) { moveTo(-1.22f, -.40f); lineTo(1.10f, -.40f); quadraticTo(1.30f, -.34f, 1.30f, -.10f); quadraticTo(1.24f, .16f, 1.0f, .22f); lineTo(-1.04f, .22f); quadraticTo(-1.30f, .12f, -1.22f, -.40f) }
            drawRoundRect(Brush.linearGradient(listOf(c(0xFFD98A), c(0xE09A34), c(0xFFE3A0)), Offset(-1f, -.2f), Offset(.9f, .2f)), Offset(-1.06f, -.12f), Size(2.14f, .16f), CornerRadius(.05f)); poly(Brush.linearGradient(listOf(c(0x2C4C9C), c(0x5B8AE0), c(0x24407F)), Offset(-1.3f, -.8f), Offset(-.7f, -.4f)), .74f, -.62f, 1.40f, -.78f, 1.46f, -.72f, .80f, -.56f); line(1.06f, -.42f, 1.08f, -.66f, .04f, c(0xB9BECB)); for (i in 1..2) line(.74f + i * .22f, -.62f - i * .053f, .80f + i * .22f, -.56f - i * .053f, .018f, Color.White.copy(alpha = .6f))
        }
    }
    val lx = listOf(1.20f, 1.18f, 1.36f, 1.24f, 1.20f)[kind]; val ly = listOf(-.20f, -.30f, -.02f, -.32f, -.24f)[kind]
    if (pose.night) { path.rewind(); path.moveTo(lx, ly - .04f); path.lineTo(lx + 4.6f, ly - .55f); path.lineTo(lx + 4.6f, ly + 1.25f); path.lineTo(lx, ly + .08f); path.close(); drawPath(path, Brush.horizontalGradient(listOf(c(0xFFF3B8).copy(alpha = .42f), Color.Transparent), lx, lx + 4.4f)) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, c(0xFFE890), c(0xE8B33C)), Offset(lx - .03f, ly - .03f), .13f), .105f, Offset(lx, ly)); drawCircle(c(0x8A93A2), .105f, Offset(lx, ly), style = Stroke(.03f))
    drawRoundRect(c(0xFF4B4B), Offset(-1.27f, ly.coerceIn(-.3f, -.05f)), Size(.07f, .14f), CornerRadius(.03f))
    // ---- Wheels.
    wheel(Offset(-s.back, s.hang + pose.backY), s.wheelBack, pose.backTurn - angle, angle, kind); wheel(Offset(s.front, s.hang + pose.frontY), s.wheelFront, pose.frontTurn - angle, angle, kind)
}

private fun DrawScope.wheel(o: Offset, r: Float, turn: Float, car: Float, kind: Int) {
    val rim = r * (if (kind == 3) .50f else .58f); val knobs = if (kind == 3) 14 else 18; val tyre = if (kind == 4) c(0x9AA0B0) else c(0x2A2633)
    rotate(turn, o) {
        for (i in 0 until knobs) { val a = i * 2 * PI.toFloat() / knobs; val t = r * (if (kind == 3) .20f else .13f); rotate(i * 360f / knobs, o) { drawRoundRect(lerp(tyre, Color.Black, .25f), o + Offset(r - t, -r * .085f), Size(t, r * .17f), CornerRadius(r * .04f)) }; if (a < 0) break }
        drawCircle(tyre, r * .945f, o); drawCircle(lerp(tyre, Color.White, .16f), r * .80f, o, style = Stroke(r * .045f))
        if (kind == 4) { for (i in 0 until 12) rotate(i * 30f, o) { drawLine(c(0xD5DAE4), o, o + Offset(r * .88f, 0f), r * .045f) }; for (q in listOf(.35f, .6f)) drawCircle(c(0xD5DAE4), r * q, o, style = Stroke(r * .04f)) }
        else {
            drawCircle(c(0x55505F), rim, o)
            val spokes = intArrayOf(5, 6, 10, 5, 0)[kind]
            for (i in 0 until spokes) rotate(i * 360f / spokes, o) { drawLine(c(0xE3E8EF), o, o + Offset(rim * .92f, 0f), rim * (if (kind == 2) .16f else .30f), StrokeCap.Round) }
            drawCircle(if (kind == 2) c(0xE3E8EF) else Trim[kind], rim, o, style = Stroke(rim * .17f))
        }
        drawCircle(c(0x8A93A2), rim * .27f, o); drawCircle(c(0x55505F), rim * .12f, o)
    }
    // Light stays where the sun is, however the wheel turns.
    rotate(-car, o) { drawArc(Color.White.copy(alpha = .28f), 195f, 78f, false, o - Offset(r * .87f, r * .87f), Size(r * 1.74f, r * 1.74f), style = Stroke(r * .10f, cap = StrokeCap.Round)); drawArc(Color.Black.copy(alpha = .25f), 20f, 130f, false, o - Offset(r * .9f, r * .9f), Size(r * 1.8f, r * 1.8f), style = Stroke(r * .10f)) }
}

/** Head, helmet, scarf. face: 0 happy, 1 flying, 2 bumped, 3 working hard. */
private fun DrawScope.drawHillDriver(x: Float, y: Float, kind: Int, p: CarPose, path: Path) {
    val o = Offset(x, y); val r = .27f; val lid = listOf(c(0x2F7DEB), c(0xFFC23D), c(0xFFFFFF), c(0xFF6F91), c(0xFFFFFF))[kind]; val scarf = listOf(c(0xFFC23D), c(0xE0483C), c(0xF04E5C), c(0x44C5B0), c(0xF0A63A))[kind]
    val wind = .35f + (p.push * .5f).coerceIn(0f, 1f)
    for (j in 0..1) { path.rewind(); path.moveTo(x - .08f, y + .24f); val w = sin(p.time * (9f + 3 * j) + j) * .07f; val w2 = sin(p.time * (9f + 3 * j) - 1.2f + j) * .12f; path.quadraticTo(x - .26f * wind - .12f, y + .22f + w + j * .06f, x - .62f * wind - .16f, y + .24f + w2 + j * .10f - .10f * wind); drawPath(path, lerp(scarf, Color.Black, j * .18f), style = Stroke(.11f, cap = StrokeCap.Round)) }
    if (kind != 4) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(c(0xFFE7CC), c(0xF6BF95), c(0xDB9468)), o + Offset(-.02f, -.06f), r * 1.5f), r, o)
    else { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(c(0xFFE7CC), c(0xF6BF95)), o, r), r * .92f, o) }
    drawLine(scarf, Offset(x - .12f, y + .25f), Offset(x + .12f, y + .25f), .11f, StrokeCap.Round)
    // Face looks ahead.
    val ink = c(0x35223A)
    if (p.face == 2) for (q in floatArrayOf(.03f, .17f)) { val e = Offset(x + q, y - .01f); drawLine(ink, e + Offset(-.035f, -.035f), e + Offset(.035f, .035f), .026f, StrokeCap.Round); drawLine(ink, e + Offset(.035f, -.035f), e + Offset(-.035f, .035f), .026f, StrokeCap.Round) }
    else { val shut = (p.time % 3.1f) < .10f; for (q in floatArrayOf(.04f, .18f)) { val e = Offset(x + q, y - .015f); if (shut) drawLine(ink, e - Offset(.04f, 0f), e + Offset(.04f, 0f), .024f, StrokeCap.Round) else { drawOval(Color.White, e - Offset(.052f, .062f), Size(.104f, .124f)); drawCircle(ink, .036f, e + Offset(.016f, .004f)); drawCircle(Color.White, .012f, e + Offset(.004f, -.012f)) } } }
    drawCircle(c(0xFF8F7A).copy(alpha = .45f), .045f, Offset(x + .02f, y + .10f))
    when (p.face) {
        1, 4 -> drawOval(c(0x8E2B3C), Offset(x + .07f, y + .06f), Size(.11f, .12f))
        2 -> drawOval(c(0x8E2B3C), Offset(x + .08f, y + .09f), Size(.07f, .06f))
        3 -> drawLine(ink, Offset(x + .07f, y + .115f), Offset(x + .17f, y + .105f), .026f, StrokeCap.Round)
        else -> { path.rewind(); path.moveTo(x + .05f, y + .08f); path.quadraticTo(x + .12f, y + .17f, x + .19f, y + .075f); drawPath(path, ink, style = Stroke(.026f, cap = StrokeCap.Round)) }
    }
    if (kind == 4) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .12f), c(0x9ADCF6).copy(alpha = .42f)), o, r * 1.35f), r * 1.32f, o); drawCircle(Color.White, r * 1.32f, o, style = Stroke(.045f)); drawArc(Color.White.copy(alpha = .8f), 195f, 60f, false, o - Offset(r * 1.1f, r * 1.1f), Size(r * 2.2f, r * 2.2f), style = Stroke(.05f, cap = StrokeCap.Round)) }
    else {
        path.rewind(); path.moveTo(x + r * .98f, y - r * .30f); path.cubicTo(x + r * .80f, y - r * 1.45f, x - r * 1.22f, y - r * 1.45f, x - r * 1.10f, y + r * .10f); path.quadraticTo(x - r * 1.0f, y + r * .75f, x - r * .55f, y + r * .70f); path.quadraticTo(x - r * .62f, y - r * .10f, x - r * .05f, y - r * .32f); path.close()
        drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(lid, Color.White, .55f), lid, lerp(lid, Color.Black, .28f)), Offset(x - .12f, y - .24f), .46f)); drawLine(lerp(lid, Color.Black, .35f), Offset(x - r * .05f, y - r * .34f), Offset(x + r * 1.08f, y - r * .30f), .05f, StrokeCap.Round)
        path.rewind(); path.moveTo(x + .02f, y - r * 1.18f); path.quadraticTo(x - r * .5f, y - r * 1.1f, x - r * .92f, y - r * .40f); drawPath(path, if (kind == 2) c(0xF04E5C) else Color.White.copy(alpha = .85f), style = Stroke(.06f, cap = StrokeCap.Round))
    }
}

// ==================== COINS, FUEL, FLAGS ====================

internal fun DrawScope.drawHillCoin(o: Offset, r: Float, turn: Float) {
    val k = abs(cos(turn)).coerceAtLeast(.12f); val w = r * k
    drawOval(c(0xB9780F), o + Offset(-w - r * .06f, -r), Size(w * 2 + r * .12f, r * 2.06f))
    drawOval(Brush.linearGradient(listOf(c(0xFFF3A8), c(0xFFC933), c(0xF09D14)), o + Offset(-w, -r), o + Offset(w, r)), o + Offset(-w, -r), Size(w * 2, r * 2))
    drawOval(c(0xC98412), o + Offset(-w * .70f, -r * .70f), Size(w * 1.40f, r * 1.40f), style = Stroke(r * .11f))
    if (k > .35f) drawLine(Color.White.copy(alpha = .85f), o + Offset(-w * .30f, -r * .28f), o + Offset(-w * .30f, r * .20f), r * .16f, StrokeCap.Round)
}
internal fun DrawScope.drawHillGem(o: Offset, r: Float, path: Path) {
    fun p(vararg v: Float, col: Color) { path.rewind(); path.moveTo(o.x + v[0] * r, o.y + v[1] * r); for (i in 2 until v.size step 2) path.lineTo(o.x + v[i] * r, o.y + v[i + 1] * r); path.close(); drawPath(path, col) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(c(0x7CF1FF).copy(alpha = .5f), Color.Transparent), o, r * 2f), r * 2f, o)
    p(-.62f, -.72f, .62f, -.72f, 1.05f, -.18f, 0f, 1.1f, -1.05f, -.18f, col = c(0x1FA7D8)); p(-.62f, -.72f, -.35f, -.18f, -1.05f, -.18f, col = c(0x8EEBFF)); p(-.62f, -.72f, .62f, -.72f, .35f, -.18f, -.35f, -.18f, col = c(0xC8F8FF)); p(.62f, -.72f, 1.05f, -.18f, .35f, -.18f, col = c(0x45C6EC)); p(-1.05f, -.18f, -.35f, -.18f, 0f, 1.1f, col = c(0x4FD0F2)); p(-.35f, -.18f, .35f, -.18f, 0f, 1.1f, col = c(0x2EB7E4)); p(.35f, -.18f, 1.05f, -.18f, 0f, 1.1f, col = c(0x1583B8))
}
/** [o] is the foot of the can, [s] its height. */
internal fun DrawScope.drawHillCan(o: Offset, s: Float, path: Path) {
    val w = s * .80f; val red = c(0xE8413C); drawOval(Color.Black.copy(alpha = .18f), o + Offset(-w * .6f, -s * .05f), Size(w * 1.2f, s * .14f))
    path.rewind(); path.moveTo(o.x - w * .24f, o.y - s * .84f); path.lineTo(o.x - w * .24f, o.y - s * .98f); path.lineTo(o.x + w * .22f, o.y - s * .98f); path.lineTo(o.x + w * .22f, o.y - s * .84f); drawPath(path, lerp(red, Color.Black, .25f), style = Stroke(s * .085f, join = StrokeJoin.Round, cap = StrokeCap.Round))
    drawRoundRect(c(0x35303F), o + Offset(w * .30f, -s * .97f), Size(w * .16f, s * .2f), CornerRadius(s * .03f))
    path.rewind(); path.moveTo(o.x - w * .5f, o.y - s * .06f); path.lineTo(o.x - w * .5f, o.y - s * .84f); path.lineTo(o.x + w * .26f, o.y - s * .84f); path.lineTo(o.x + w * .5f, o.y - s * .66f); path.lineTo(o.x + w * .5f, o.y - s * .06f); path.close()
    val b = Brush.horizontalGradient(listOf(lerp(red, Color.White, .36f), red, lerp(red, Color.Black, .28f)), o.x - w * .5f, o.x + w * .5f); drawPath(path, b); drawPath(path, b, style = Stroke(s * .08f, join = StrokeJoin.Round))
    for (q in intArrayOf(-1, 1)) drawLine(Color.White.copy(alpha = .9f), o + Offset(-w * .24f * q, -s * .60f), o + Offset(w * .24f * q, -s * .22f), s * .085f, StrokeCap.Round)
}
/** A checkpoint flag. [up] 0 lies folded, 1 flies. */
internal fun DrawScope.drawHillFlag(o: Offset, m: Float, up: Float, time: Float, path: Path, col: Color = Color(0xFFFF5D6C)) {
    val h = m * 2.3f; drawOval(Color.Black.copy(alpha = .16f), o + Offset(-m * .3f, -m * .05f), Size(m * .6f, m * .14f)); drawLine(c(0x6C5040), o, o - Offset(0f, h), m * .10f, StrokeCap.Round); drawLine(c(0xFFF1DA), o - Offset(m * .02f, m * .1f), o - Offset(m * .02f, h), m * .045f, StrokeCap.Round); drawCircle(c(0xFFC93C), m * .09f, o - Offset(0f, h + m * .03f))
    val y = o.y - h * (.46f + .50f * up); val wv = { k: Float -> sin(time * 5f - k * 4f) * m * .07f * k * up }; val len = m * (.35f + .75f * up)
    path.rewind(); path.moveTo(o.x + m * .04f, y); path.cubicTo(o.x + len * .35f, y - m * .08f + wv(.4f), o.x + len * .65f, y + m * .10f + wv(.7f), o.x + len, y + wv(1f)); path.lineTo(o.x + len * .8f, y + m * .30f + wv(.9f)); path.lineTo(o.x + len, y + m * .62f + wv(1f)); path.cubicTo(o.x + len * .65f, y + m * .72f + wv(.7f), o.x + len * .35f, y + m * .54f + wv(.4f), o.x + m * .04f, y + m * .62f); path.close()
    drawPath(path, Brush.horizontalGradient(listOf(lerp(col, Color.White, .25f), col, lerp(col, Color.Black, .12f)), o.x, o.x + len), alpha = .35f + .65f * up)
}
/** The end of a level: two posts and a chequered banner. */
internal fun DrawScope.drawHillFinish(o: Offset, m: Float, time: Float) {
    val w = m * 3.6f; val h = m * 4.1f
    for (x in floatArrayOf(-w / 2, w / 2)) { drawRoundRect(Brush.horizontalGradient(listOf(c(0xFFF6E4), c(0xE0BE92), c(0xA87B50)), o.x + x - m * .12f, o.x + x + m * .12f), o + Offset(x - m * .12f, -h), Size(m * .24f, h + m * .3f), CornerRadius(m * .08f)); drawCircle(c(0xFFC93C), m * .20f, o + Offset(x, -h - m * .08f)) }
    val rows = 3; val cols = 14; val s = w / cols
    for (r in 0 until rows) for (k in 0 until cols) { val dy = sin(k * .5f + time * 2.4f) * m * .05f + sin(k / (cols - 1f) * PI.toFloat()) * m * .16f; drawRect(if ((r + k) % 2 == 0) c(0x2E2436) else Color.White, o + Offset(-w / 2 + k * s, -h + m * .18f + r * s + dy), Size(s + .6f, s + .6f)) }
}
/** Two metal pedals with rubber ribs. */
internal fun DrawScope.drawHillPedal(gas: Boolean, down: Float) {
    val w = size.width; val h = size.height; val k = 1f - .06f * down; val col = if (gas) c(0x4CB85A) else c(0xE2574C)
    scale(k, k, Offset(w / 2, h)) {
        drawRoundRect(Color.Black.copy(alpha = .30f), Offset(w * .04f, h * .07f), Size(w * .92f, h * .93f), CornerRadius(w * .22f))
        drawRoundRect(Brush.verticalGradient(listOf(c(0xF1F4F8), c(0xAEB7C4), c(0x7C8797))), Offset(w * .04f, h * .02f * (1 + down)), Size(w * .92f, h * .93f), CornerRadius(w * .22f))
        drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.Black, .10f + .12f * down), lerp(col, Color.White, .10f))), Offset(w * .13f, h * .07f + h * .02f * down), Size(w * .74f, h * .83f), CornerRadius(w * .16f))
        for (i in 0..3) { val y = h * (.19f + i * .105f) + h * .02f * down; drawLine(lerp(col, Color.Black, .34f), Offset(w * .27f, y + h * .014f), Offset(w * .73f, y + h * .014f), h * .042f, StrokeCap.Round); drawLine(lerp(col, Color.White, .38f), Offset(w * .27f, y), Offset(w * .73f, y), h * .032f, StrokeCap.Round) }
    }
}
internal fun hillWheelDegrees(a: Float) = a * 180f / PI.toFloat()
internal val HillCoinInk = Color(0xFFFFC933)
internal fun hillThingsIn(a: Float, b: Float) = floor(a / 3.1f).toInt()..floor(b / 3.1f).toInt()
internal fun hillThingX(i: Int) = i * 3.1f + scatter(i, 30) * 2.2f
internal fun hillThingHere(i: Int, road: HillRoad) = scatter(i, 33) < .74f && max(0f, hillThingX(i)) == hillThingX(i) && (road.goal == null || abs(hillThingX(i) - road.goal) > 4f)
