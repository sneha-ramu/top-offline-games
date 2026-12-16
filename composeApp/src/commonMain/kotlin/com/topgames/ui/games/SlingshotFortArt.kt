package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import com.topgames.core.games.Fort
import com.topgames.core.games.FortCritter
import com.topgames.core.games.FortPiece
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/* The drawings of Slingshot Fortress: places in pixels, m is one metre. Light comes from the upper left. */

internal class FortLand(val skyTop: Color, val skyLow: Color, val far: Color, val near: Color, val turf: Color, val turfDark: Color, val soil: Color, val deep: Color, val sun: Color)
private val FortDays = listOf(
    FortLand(Color(0xFF6CC6F5), Color(0xFFE6F8E4), Color(0xFF9FD3C0), Color(0xFF7CC08A), Color(0xFF8ED85C), Color(0xFF4FA53C), Color(0xFFA9714A), Color(0xFF6B4029), Color(0xFFFFF3C4)),
    FortLand(Color(0xFF7CC7E8), Color(0xFFFFE9C4), Color(0xFFE8B789), Color(0xFFD99A62), Color(0xFFF2CF82), Color(0xFFD39A4A), Color(0xFFC17E46), Color(0xFF7E4A2B), Color(0xFFFFF1B8)),
    FortLand(Color(0xFF8A86E0), Color(0xFFFFC7A6), Color(0xFFC291B8), Color(0xFF9C6E9E), Color(0xFFB7C75C), Color(0xFF7E8F3A), Color(0xFF8E5A4B), Color(0xFF54303A), Color(0xFFFFE0A0)),
    FortLand(Color(0xFF8FC8F0), Color(0xFFF3FAFF), Color(0xFFB9D3EA), Color(0xFF9DBEDC), Color(0xFFFFFFFF), Color(0xFFC3DCF0), Color(0xFF7C8CA6), Color(0xFF46546E), Color(0xFFFFFDF0)))
internal fun fortLand(i: Int, dark: Boolean): FortLand { val d = FortDays[i.mod(FortDays.size)]; if (!dark) return d; val n = Color(0xFF17123C); fun k(c: Color, a: Float) = lerp(c, n, a)
    return FortLand(Color(0xFF15123A), lerp(Color(0xFF4A3A7C), d.skyLow, .16f), k(d.far, .72f), k(d.near, .68f), k(d.turf, .46f), k(d.turfDark, .52f), k(d.soil, .52f), k(d.deep, .50f), Color(0xFFFFF0C2)) }

internal fun DrawScope.drawFortSky(l: FortLand, dark: Boolean, m: Float, groundY: Float, time: Float, path: Path) {
    val w = size.width; val h = size.height; drawRect(Brush.verticalGradient(listOf(l.skyTop, l.skyLow), 0f, groundY)); val sun = Offset(w * .20f, h * .17f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(l.sun.copy(alpha = .65f), Color.Transparent), sun, w * .42f), w * .42f, sun); drawCircle(l.sun, w * .062f, sun); if (dark) { drawCircle(lerp(l.skyTop, l.sun, .08f), w * .054f, sun + Offset(w * .026f, -w * .012f)); for (i in 0 until 40) drawCircle(Color.White, m * (.02f + .03f * scatter(i, 3)), Offset(scatter(i, 1) * w, scatter(i, 2) * groundY * .75f), alpha = .3f + .5f * (.5f + .5f * sin(time * 1.4f + i * 2f))) }
    for (i in 0..3) { val r = min(m * 1.1f, w * .075f) * (.75f + .45f * scatter(i, 5)); drawPuffCloud(Offset((((.79f + i * .37f + (if (i == 2) .05f else 0f)) + time * .006f * (1 + i % 2)) % 1.3f - .15f) * w, h * (.10f + .10f * i)), r, Color.White.copy(alpha = if (dark) .13f else .82f)) }
    // Far mountains with pale tops, and a few birds on their way.
    val pale = lerp(l.far, l.skyLow, if (dark) .30f else .55f); drawRidge(120f, groundY, h * .46f, lerp(pale, Color.White, if (dark) .06f else .35f), lerp(pale, l.skyLow, .5f), path, 60) { val x = it / w * 2.6f + .35f; val a = kotlin.math.abs((x % 1f) - .5f) * 2f; .34f + .52f * (1f - a) * (if (x.toInt() % 2 == 0) 1f else .72f) + .03f * sin(it / w * 41f) }
    if (!dark) for (i in 0..4) { val q = ((time * .012f + i * .05f + .3f) % 1.3f) - .15f; val c = Offset(w * q, h * (.30f + .03f * kotlin.math.abs(i - 2)) + m * .1f * sin(time + i)); val a = m * .20f; val f = a * (.35f + .35f * sin(time * 5f + i * 1.7f)); path.rewind(); path.moveTo(c.x - a, c.y - f); path.quadraticTo(c.x - a * .4f, c.y - f * .9f, c.x, c.y); path.quadraticTo(c.x + a * .4f, c.y - f * .9f, c.x + a, c.y - f); drawPath(path, Color(0xFF4A4A72), style = Stroke(m * .05f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .55f) }
    drawRidge(40f, groundY, h * .26f, l.far, lerp(l.far, l.skyLow, .45f), path) { .42f + .30f * sin(it / w * 5.1f) + .20f * sin(it / w * 9.7f + 1f) }
    drawRidge(300f, groundY, h * .13f, l.near, lerp(l.near, l.turf, .4f), path) { .46f + .30f * sin(it / w * 6.3f + 2f) + .16f * sin(it / w * 15f) }
    for (i in 0..8) { val x = w * (i + .6f * scatter(i, 11)) / 8f; val r = m * (.28f + .30f * scatter(i, 12)); val c = lerp(l.near, l.turfDark, .55f); drawCircle(c, r, Offset(x, groundY - r * .5f)); drawCircle(c, r * .8f, Offset(x + r, groundY - r * .3f)); drawCircle(lerp(c, Color.White, .12f), r * .6f, Offset(x - r * .2f, groundY - r * .75f)) }
}

internal fun DrawScope.drawFortGround(l: FortLand, m: Float, y: Float, path: Path) {
    val w = size.width; drawRect(Brush.verticalGradient(listOf(l.soil, l.deep), y, size.height), Offset(0f, y), Size(w, size.height - y))
    for (i in 0..1) { path.rewind(); val d = y + m * (.95f + 1.1f * i); path.moveTo(0f, d); var x = 0f; while (x <= w) { path.lineTo(x, d + sin(x / m * 1.1f + i * 2) * m * .12f); x += m * .4f }; drawPath(path, lerp(l.soil, Color.White, .16f), style = Stroke(m * .20f, join = StrokeJoin.Round), alpha = .35f) }
    for (i in 0 until 16) { val o = Offset(w * scatter(i, 21), y + m * (.6f + 2.4f * scatter(i, 22))); val r = m * (.06f + .10f * scatter(i, 23)); drawOval(lerp(l.deep, Color.Black, .25f), o - Offset(r * 1.25f, r * .6f), Size(r * 2.5f, r * 1.6f)); drawOval(lerp(l.soil, Color.White, .3f), o - Offset(r * 1.2f, r * .8f), Size(r * 2.3f, r * 1.4f)) }
    path.rewind(); path.moveTo(0f, y); path.lineTo(w, y); var x = w; while (x > 0) { path.lineTo(x, y + m * (.30f + .07f * sin(x / m * 7f) + .05f * sin(x / m * 16f))); x -= m * .14f }; path.lineTo(0f, y + m * .3f); path.close(); drawPath(path, Brush.verticalGradient(listOf(l.turf, l.turfDark), y, y + m * .36f)); drawRect(lerp(l.turf, Color.White, .4f), Offset(0f, y), Size(w, m * .07f))
    for (i in 0 until (w / m * 2.2f).toInt()) if (scatter(i, 31) > .4f) { val o = Offset((i + scatter(i, 32)) * m / 2.2f, y + m * .03f); drawLine(if (i % 2 == 0) l.turf else l.turfDark, o, o - Offset(m * .05f * (scatter(i, 33) - .5f), m * (.10f + .12f * scatter(i, 34))), m * .05f, StrokeCap.Round) }
}

private fun Path.outline(p: FortPiece, c: Offset, m: Float, inset: Float = 0f) { rewind(); if (p.form == 1) { val k = 1f - inset; moveTo(c.x, c.y - p.h * 2 / 3 * m * k); lineTo(c.x + p.w / 2 * m * k, c.y + p.h / 3 * m * k); lineTo(c.x - p.w / 2 * m * k, c.y + p.h / 3 * m * k); close() } else { val w = p.w * m * (1 - inset); val h = p.h * m * (1 - inset); addRoundRect(androidx.compose.ui.geometry.RoundRect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2, CornerRadius(m * .06f))) } }

/** One piece of the fort. [crack] 0 whole, near 1 about to go. */
internal fun DrawScope.drawFortPiece(p: FortPiece, c: Offset, m: Float, degrees: Float, crack: Float, seed: Int, path: Path) = rotate(degrees, c) {
    val w = p.w * m; val h = p.h * m; val top = if (p.form == 1) p.h * 2 / 3 * m else h / 2; val low = if (p.form == 1) p.h / 3 * m else h / 2; path.outline(p, c, m)
    when (p.kind) {
        Fort.WOOD -> {
            drawPath(path, Brush.linearGradient(listOf(Color(0xFFF0BC74), Color(0xFFD08F45), Color(0xFFA8682C)), c - Offset(w / 2, top), c + Offset(w / 2, low)))
            clipPath(path) { val long = w > h; val n = ((if (long) h else w) / (m * .085f)).toInt().coerceIn(2, 8); for (i in 0..n) { val k = (i + .5f * scatter(i + seed, 1)) / n; val a = if (long) Offset(c.x - w / 2, c.y - top + (top + low) * k) else Offset(c.x - w / 2 + w * k, c.y - top); val b = if (long) a + Offset(w, m * .03f * sin(i * 2f)) else a + Offset(m * .03f * sin(i * 2f), top + low); drawLine(Color(0xFF8A5220), a, b, m * .016f, alpha = .42f) }
                if (p.form == 0) { val k = Offset(c.x + w * (.28f - .56f * scatter(seed, 2)), c.y + h * (.28f - .56f * scatter(seed, 3))); drawOval(Color(0xFF8A5220), k - Offset(m * .07f, m * .05f), Size(m * .14f, m * .10f), alpha = .75f); drawOval(Color(0xFF8A5220), k - Offset(m * .11f, m * .08f), Size(m * .22f, m * .16f), style = Stroke(m * .015f), alpha = .5f) } }
            drawPath(path, Color(0xFF7A4316), style = Stroke(m * .045f, join = StrokeJoin.Round)); if (p.form == 0) { for (s in listOf(-1f, 1f)) { val o = if (w > h) Offset(c.x + s * (w / 2 - m * .12f), c.y) else Offset(c.x, c.y + s * (h / 2 - m * .12f)); drawCircle(Color(0xFF6B4A30), m * .036f, o); drawCircle(Color(0xFFE8D6C0), m * .014f, o - Offset(m * .01f, m * .01f)) } }
        }
        Fort.GLASS -> {
            drawPath(path, Brush.linearGradient(listOf(Color(0xE6E9FCFF), Color(0x99A6E6F7), Color(0xB36FC7E6)), c - Offset(w / 2, top), c + Offset(w / 2, low)))
            clipPath(path) { for (k in listOf(-.30f to .16f, .06f to .07f)) { val q = Path(); val x = c.x + w * k.first; val s = min(w, h) * 1.1f; q.moveTo(x, c.y - top); q.lineTo(x + max(w, h) * k.second, c.y - top); q.lineTo(x + max(w, h) * k.second - s, c.y + low); q.lineTo(x - s, c.y + low); q.close(); drawPath(q, Color.White, alpha = .42f) } }
            drawPath(path, Color(0xFF4FA9CC), style = Stroke(m * .04f, join = StrokeJoin.Round)); path.outline(p, c, m, min(.2f, .10f / min(p.w, p.h) * .5f)); drawPath(path, Color.White, style = Stroke(m * .022f, join = StrokeJoin.Round), alpha = .75f)
        }
        Fort.STONE, Fort.ROCK -> {
            val rock = p.kind == Fort.ROCK; drawPath(path, Brush.linearGradient(if (rock) listOf(Color(0xFFB49B86), Color(0xFF8A7260), Color(0xFF5E4B40)) else listOf(Color(0xFFD9DCE6), Color(0xFFA8AEBF), Color(0xFF767D92)), c - Offset(w / 2, top), c + Offset(w / 2, low)))
            clipPath(path) { if (rock) { val rows = max(1, (p.h / .4f).toInt()); val rh = h / rows; for (r in 0 until rows) { drawLine(Color(0xFF4B3A31), Offset(c.x - w / 2, c.y - h / 2 + r * rh), Offset(c.x + w / 2, c.y - h / 2 + r * rh), m * .04f, alpha = .55f); val n = max(2, (p.w / .7f).toInt()); for (i in 0 until n) { val x = c.x - w / 2 + w * (i + (if (r % 2 == 0) .5f else 0f)) / n; drawLine(Color(0xFF4B3A31), Offset(x, c.y - h / 2 + r * rh), Offset(x, c.y - h / 2 + (r + 1) * rh), m * .04f, alpha = .55f); drawLine(Color.White, Offset(x + m * .06f, c.y - h / 2 + r * rh + m * .05f), Offset(x + w / n - m * .08f, c.y - h / 2 + r * rh + m * .05f), m * .03f, alpha = .22f) } } }
                else { for (i in 0 until 9) drawCircle(if (i % 2 == 0) Color(0xFF6B7288) else Color.White, m * (.018f + .025f * scatter(i + seed, 7)), c + Offset(w * (scatter(i + seed, 5) - .5f), (top + low) * (scatter(i + seed, 6)) - top), alpha = .45f) } }
            drawPath(path, if (rock) Color(0xFF40312A) else Color(0xFF535A70), style = Stroke(m * .045f, join = StrokeJoin.Round)); if (p.form == 0 && !rock) { drawLine(Color.White, c + Offset(-w / 2 + m * .07f, -h / 2 + m * .055f), c + Offset(w / 2 - m * .07f, -h / 2 + m * .055f), m * .035f, StrokeCap.Round, alpha = .75f); drawLine(Color(0xFF4D5468), c + Offset(-w / 2 + m * .07f, h / 2 - m * .05f), c + Offset(w / 2 - m * .07f, h / 2 - m * .05f), m * .035f, StrokeCap.Round, alpha = .35f) }
        }
    }
    if (crack > .12f && p.kind != Fort.ROCK) { val ink = if (p.kind == Fort.GLASS) Color.White else Color(0xFF2E1B16); path.outline(p, c, m); clipPath(path) { val n = 1 + (crack * 4).toInt(); for (i in 0 until n) { val q = Path(); var o = c + Offset(w * (scatter(seed + i, 41) - .5f) * .6f, (low - top) / 2 + (top + low) * (scatter(seed + i, 42) - .5f) * .6f); var a = scatter(seed + i, 43) * 6.28f; q.moveTo(o.x, o.y); for (k in 0..3) { a += (scatter(seed + i * 5 + k, 44) - .5f) * 1.5f; val l = m * (.10f + .20f * crack); o += Offset(cos(a) * l, sin(a) * l); q.lineTo(o.x, o.y) }; drawPath(q, ink, style = Stroke(m * .032f, join = StrokeJoin.Round, cap = StrokeCap.Round), alpha = .75f) } } }
}

private fun DrawScope.eye(c: Offset, r: Float, look: Offset, open: Float = 1f, ink: Color = Color(0xFF2B1740)) { if (open < .2f) { drawLine(ink, c - Offset(r, 0f), c + Offset(r, 0f), r * .35f, StrokeCap.Round); return }; drawOval(ink, c - Offset(r * 1.10f, r * 1.22f * open), Size(r * 2.2f, r * 2.44f * open)); drawOval(Color.White, c - Offset(r, r * 1.12f * open), Size(r * 2, r * 2.24f * open)); val p = c + look * (r * .38f); drawCircle(ink, r * .52f, p); drawCircle(Color.White, r * .2f, p - Offset(r * .18f, r * .2f)) }
private fun DrawScope.dizzy(c: Offset, r: Float) { for (s in listOf(-1f, 1f)) drawLine(Color(0xFF2B1740), c + Offset(-r, -s * r), c + Offset(r, s * r), r * .42f, StrokeCap.Round) }

/** The grumpy ones in the fort. mood: 0 grumpy, 1 frightened. */
internal fun DrawScope.drawFortImp(c: Offset, r: Float, degrees: Float, mood: Int, time: Float, look: Offset, seed: Int, path: Path) = rotate(degrees, c) {
    val breathe = 1f + .02f * sin(time * 3f + seed); val body = listOf(Color(0xFFC08BFF), Color(0xFFFF8FC0), Color(0xFF8EC7FF))[seed.mod(3)]; val dark = listOf(Color(0xFF6A35B8), Color(0xFFB8336F), Color(0xFF2E66B8))[seed.mod(3)]
    for (s in listOf(-1f, 1f)) { path.rewind(); path.moveTo(c.x + s * r * .34f, c.y - r * .80f); path.quadraticTo(c.x + s * r * .62f, c.y - r * 1.42f, c.x + s * r * .98f, c.y - r * 1.16f); path.quadraticTo(c.x + s * r * .86f, c.y - r * .86f, c.x + s * r * .74f, c.y - r * .56f); path.close(); drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFF2D6), Color(0xFFE0A860)), c.y - r * 1.3f, c.y - r * .6f)); drawPath(path, Color(0xFF7A4A1E), style = Stroke(r * .07f, join = StrokeJoin.Round)) }
    scale(2f - breathe, breathe, c + Offset(0f, r)) {
        path.rewind(); path.moveTo(c.x - r * .72f, c.y + r * .92f); path.cubicTo(c.x - r * 1.18f, c.y + r * .7f, c.x - r * 1.08f, c.y - r * .95f, c.x, c.y - r * .95f); path.cubicTo(c.x + r * 1.08f, c.y - r * .95f, c.x + r * 1.18f, c.y + r * .7f, c.x + r * .72f, c.y + r * .92f); path.close()
        drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(body, Color.White, .45f), body, dark), c - Offset(r * .4f, r * .5f), r * 1.9f)); drawPath(path, lerp(dark, Color.Black, .35f), style = Stroke(r * .075f, join = StrokeJoin.Round)); drawOval(Color.White, c - Offset(r * .66f, r * .78f), Size(r * .5f, r * .28f), alpha = .5f)
        drawOval(lerp(body, Color.White, .55f), c + Offset(-r * .5f, r * .18f), Size(r * 1.0f, r * .68f), alpha = .6f)
    }
    val blink = if ((time + seed * .7f) % 3.6f > 3.45f) .1f else 1f
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .36f, -r * .18f); eye(e, r * (if (mood == 1) .26f else .22f), look, blink, lerp(dark, Color.Black, .6f)); if (mood == 0) drawLine(lerp(dark, Color.Black, .5f), e + Offset(-s * r * .24f, -r * .16f), e + Offset(s * r * .26f, -r * .36f), r * .13f, StrokeCap.Round) else drawLine(lerp(dark, Color.Black, .5f), e + Offset(-s * r * .20f, -r * .46f), e + Offset(s * r * .22f, -r * .36f), r * .10f, StrokeCap.Round) }
    if (mood == 0) { drawArc(Color(0xFF3A1236), 200f, 140f, false, c + Offset(-r * .26f, r * .24f), Size(r * .52f, r * .32f), style = Stroke(r * .09f, cap = StrokeCap.Round)); path.rewind(); path.moveTo(c.x + r * .05f, c.y + r * .25f); path.lineTo(c.x + r * .13f, c.y + r * .42f); path.lineTo(c.x + r * .21f, c.y + r * .28f); path.close(); drawPath(path, Color.White) } else { drawOval(Color(0xFF3A1236), c + Offset(-r * .19f, r * .18f), Size(r * .38f, r * .42f)); drawOval(Color(0xFFFF7A90), c + Offset(-r * .12f, r * .40f), Size(r * .24f, r * .18f)) }
}

/** The ones that fly. mood: 0 waiting, 1 pulled back, 2 flying, 3 dizzy. */
internal fun DrawScope.drawFortCritter(kind: FortCritter, c: Offset, r: Float, degrees: Float, mood: Int, time: Float, look: Offset, path: Path, stretch: Float = 1f) = rotate(degrees, c) { scale(stretch, 2f - stretch, c) {
    val (a, b) = when (kind) { FortCritter.PIP -> Color(0xFFFF9166) to Color(0xFFDE3F35); FortCritter.TRIO -> Color(0xFF7FD3FF) to Color(0xFF2374D8); FortCritter.BOOM -> Color(0xFFA7E36E) to Color(0xFF3E9443) }; val line = lerp(b, Color.Black, .45f)
    when (kind) {
        FortCritter.PIP -> { for ((i, q) in listOf(-34f, -4f, 26f).withIndex()) rotate(q - 10f + sin(time * 4f + i) * 3f, c) { path.rewind(); path.moveTo(c.x - r * .18f, c.y - r * .80f); path.quadraticTo(c.x - r * .20f, c.y - r * 1.5f, c.x + r * .06f, c.y - r * 1.62f); path.quadraticTo(c.x + r * .26f, c.y - r * 1.2f, c.x + r * .18f, c.y - r * .80f); path.close(); drawPath(path, lerp(a, Color(0xFFFFD35C), .5f)); drawPath(path, line, style = Stroke(r * .07f, join = StrokeJoin.Round)) } }
        FortCritter.TRIO -> for (s in listOf(-1f, 1f)) { path.rewind(); path.moveTo(c.x + s * r * .25f, c.y - r * .86f); path.quadraticTo(c.x + s * r * .3f, c.y - r * 1.55f, c.x + s * r * .95f, c.y - r * 1.35f); path.quadraticTo(c.x + s * r * .95f, c.y - r * .9f, c.x + s * r * .72f, c.y - r * .62f); path.close(); drawPath(path, b); drawPath(path, line, style = Stroke(r * .07f, join = StrokeJoin.Round)) }
        FortCritter.BOOM -> { drawLine(line, c - Offset(0f, r * .9f), c - Offset(-r * .1f, r * 1.35f), r * .12f, StrokeCap.Round); for (s in listOf(-1f, 1f)) { path.rewind(); val o = c - Offset(-r * .1f, r * 1.3f); path.moveTo(o.x, o.y); path.quadraticTo(o.x + s * r * .25f, o.y - r * .42f, o.x + s * r * .72f, o.y - r * .22f); path.quadraticTo(o.x + s * r * .42f, o.y + r * .18f, o.x, o.y); path.close(); drawPath(path, Color(0xFF5BC75A)); drawPath(path, line, style = Stroke(r * .05f, join = StrokeJoin.Round)) } }
    }
    val tail = sin(time * 8f) * r * .06f; path.rewind(); path.moveTo(c.x - r * .86f, c.y + r * .1f); path.lineTo(c.x - r * 1.42f, c.y - r * .10f + tail); path.lineTo(c.x - r * 1.30f, c.y + r * .22f + tail); path.lineTo(c.x - r * 1.40f, c.y + r * .52f + tail); path.lineTo(c.x - r * .74f, c.y + r * .46f); path.close(); drawPath(path, b); drawPath(path, line, style = Stroke(r * .06f, join = StrokeJoin.Round))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(a, Color.White, .5f), a, b), c - Offset(r * .38f, r * .42f), r * 1.75f), r, c); clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) { drawOval(Color(0xFFFFF3DE), c + Offset(-r * .40f, r * .22f), Size(r * 1.3f, r * 1.2f), alpha = .92f) }
    drawCircle(line, r, c, style = Stroke(r * .08f)); drawOval(Color.White, c - Offset(r * .70f, r * .76f), Size(r * .5f, r * .28f), alpha = .6f)
    path.rewind(); val flap = if (mood == 2) -.35f else .12f; path.moveTo(c.x - r * .55f, c.y + r * .06f); path.quadraticTo(c.x - r * .75f, c.y + r * (.1f + flap * 1.6f), c.x - r * .98f, c.y + r * (.30f + flap * 2)); path.quadraticTo(c.x - r * .5f, c.y + r * .62f, c.x - r * .18f, c.y + r * .28f); path.close(); drawPath(path, b); drawPath(path, line, style = Stroke(r * .055f, join = StrokeJoin.Round))
    val blink = mood == 0 && (time + kind.ordinal) % 3.1f > 2.95f
    for (s in listOf(0f, 1f)) { val e = c + Offset(r * (.10f + .46f * s), -r * .20f); if (mood == 3) dizzy(e, r * .14f) else eye(e, r * (if (mood == 1) .27f else .23f), look, if (blink) .1f else 1f); if (kind == FortCritter.BOOM && mood != 3) drawLine(line, e + Offset(-r * .22f, -r * (if (s == 0f) .36f else .28f)), e + Offset(r * .20f, -r * (if (s == 0f) .28f else .38f)), r * .12f, StrokeCap.Round) }
    path.rewind(); path.moveTo(c.x + r * .22f, c.y + r * .08f); path.quadraticTo(c.x + r * .6f, c.y - r * .08f, c.x + r * 1.14f, c.y + r * .20f); path.quadraticTo(c.x + r * .7f, c.y + r * .42f, c.x + r * .26f, c.y + r * .30f); path.close()
    if (mood == 2 || mood == 1) { val q = Path(); q.moveTo(c.x + r * .30f, c.y + r * .26f); q.quadraticTo(c.x + r * .7f, c.y + r * .36f, c.x + r * .92f, c.y + r * .36f); q.quadraticTo(c.x + r * .66f, c.y + r * .64f, c.x + r * .32f, c.y + r * .46f); q.close(); drawPath(q, Color(0xFFE08A1E)); drawPath(q, Color(0xFF7A4A10), style = Stroke(r * .05f, join = StrokeJoin.Round)) }
    drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFE07A), Color(0xFFF29A1F)), c.y, c.y + r * .4f)); drawPath(path, Color(0xFF7A4A10), style = Stroke(r * .055f, join = StrokeJoin.Round))
} }

/** The wooden fork. The far arm is drawn first, then the critter, then the near arm. [o] is its foot. */
internal fun DrawScope.drawFortSling(o: Offset, m: Float, front: Boolean, path: Path) {
    val w = m * .24f; fun arm(x: Float, light: Boolean) { path.rewind(); path.moveTo(o.x, o.y - m * .95f); path.quadraticTo(o.x + x * .35f, o.y - m * 1.25f, o.x + x, o.y - m * 2.12f); drawPath(path, Color(0xFF5E3212), style = Stroke(w + m * .07f, cap = StrokeCap.Round)); drawPath(path, Brush.horizontalGradient(if (light) listOf(Color(0xFFD99A58), Color(0xFF9A5B26)) else listOf(Color(0xFFA5672F), Color(0xFF7A4318)), o.x + min(0f, x) - w, o.x + max(0f, x) + w), style = Stroke(w, cap = StrokeCap.Round)); drawLine(Color(0xFFE8556A), o + Offset(x - w * .62f, -m * 1.98f), o + Offset(x + w * .62f, -m * 1.98f), m * .13f, StrokeCap.Round) }
    if (!front) arm(m * .34f, false) else { arm(-m * .30f, true); drawLine(Color(0xFF5E3212), o + Offset(0f, m * .08f), o - Offset(0f, m * .95f), w * 1.15f + m * .07f, StrokeCap.Round); drawLine(Brush.horizontalGradient(listOf(Color(0xFFD99A58), Color(0xFF8E5222)), o.x - w * .6f, o.x + w * .6f), o + Offset(0f, m * .08f), o - Offset(0f, m * .97f), w * 1.15f, StrokeCap.Round); for (i in 0..2) drawLine(Color(0xFFF2D7A8), o + Offset(-w * .58f, -m * (.72f + .08f * i)), o + Offset(w * .58f, -m * (.70f + .08f * i)), m * .035f, StrokeCap.Round) }
}
internal fun DrawScope.drawFortBand(from: Offset, to: Offset, m: Float, back: Boolean) { val d = (to - from).getDistance() / m; val w = m * (.17f - .04f * min(2f, d) / 2f); drawLine(Color(0xFF4A1620), from, to, w + m * .05f, StrokeCap.Round); drawLine(if (back) Color(0xFF9E2F42) else Color(0xFFD94A5E), from, to, w, StrokeCap.Round) }

internal fun DrawScope.drawFortShard(kind: Int, c: Offset, r: Float, turn: Float, alpha: Float, path: Path) = rotate(turn, c) { when (kind) {
    Fort.WOOD + 1 -> { drawRoundRect(Color(0xFF7A4316), c - Offset(r * 1.5f, r * .42f), Size(r * 3f, r * .84f), CornerRadius(r * .15f), alpha = alpha); drawRoundRect(Color(0xFFE0A558), c - Offset(r * 1.38f, r * .30f), Size(r * 2.76f, r * .56f), CornerRadius(r * .12f), alpha = alpha) }
    Fort.GLASS + 1 -> { path.rewind(); path.moveTo(c.x - r, c.y + r * .6f); path.lineTo(c.x + r * .2f, c.y - r); path.lineTo(c.x + r, c.y + r * .5f); path.close(); drawPath(path, Color(0xFFBFF0FB), alpha = alpha * .85f); drawPath(path, Color.White, style = Stroke(r * .18f), alpha = alpha) }
    Fort.STONE + 1 -> { path.rewind(); path.moveTo(c.x - r, c.y + r * .3f); path.lineTo(c.x - r * .4f, c.y - r * .8f); path.lineTo(c.x + r * .7f, c.y - r * .6f); path.lineTo(c.x + r, c.y + r * .5f); path.lineTo(c.x, c.y + r * .9f); path.close(); drawPath(path, Color(0xFFB4BACB), alpha = alpha); drawPath(path, Color(0xFF535A70), style = Stroke(r * .16f, join = StrokeJoin.Round), alpha = alpha) }
    9 -> { path.rewind(); for (i in 0 until 10) { val a = i * .6283f - 1.57f; val q = if (i % 2 == 0) r * 1.5f else r * .66f; if (i == 0) path.moveTo(c.x + cos(a) * q, c.y + sin(a) * q) else path.lineTo(c.x + cos(a) * q, c.y + sin(a) * q) }; path.close(); drawPath(path, Color(0xFFFFD84A), alpha = alpha); drawPath(path, Color(0xFFC98A12), style = Stroke(r * .16f, join = StrokeJoin.Round), alpha = alpha) }
} }
