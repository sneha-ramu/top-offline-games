package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.topgames.core.games.CubeKind
import com.topgames.core.games.CubeMode
import com.topgames.core.games.CubeThing
import com.topgames.ui.drawGem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/* Everything that glows in Cube Jump. Sizes in cells (u pixels), colours from one hue that wanders as the run goes on. */

internal fun neon(h: Float, s: Float = .95f, l: Float = .62f, a: Float = 1f) = Color.hsl(((h % 360f) + 360f) % 360f, s, l, a)

/** A soft light around a point. */
internal fun DrawScope.glow(c: Offset, r: Float, color: Color, a: Float = .6f) = drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(color.copy(alpha = a), color.copy(alpha = a * .35f), Color.Transparent), c, r), r, c)
/** A line like a glass tube with light in it. */
internal fun DrawScope.tube(p: Path, color: Color, w: Float, power: Float = 1f) {
    drawPath(p, color, style = Stroke(w * 4.2f, join = StrokeJoin.Round, cap = StrokeCap.Round), alpha = .12f * power); drawPath(p, color, style = Stroke(w * 2.2f, join = StrokeJoin.Round, cap = StrokeCap.Round), alpha = .26f * power)
    drawPath(p, lerp(color, Color.White, .35f), style = Stroke(w, join = StrokeJoin.Round, cap = StrokeCap.Round))
}

internal fun DrawScope.drawCubeWorld(hue: Float, dark: Boolean, slide: Float, u: Float, floorY: Float, time: Float, beat: Float, lift: Float) {
    val w = size.width; val h = size.height; val up = if (dark) 0f else .07f
    drawRect(Brush.verticalGradient(listOf(neon(hue - 40, .62f, .11f + up), neon(hue - 12, .66f, .22f + up), neon(hue + 26, .72f, .36f + up)), 0f, floorY))
    // A big soft sun that breathes with the music.
    val sun = Offset(w * .70f, floorY - h * .30f + lift * .15f); glow(sun, w * (.62f + .05f * beat), neon(hue + 48, .9f, .62f), .34f + .10f * beat)
    for (i in 0 until 5) drawCircle(neon(hue + 48, .9f, .72f), w * (.13f + .075f * i + .02f * beat), sun, alpha = .085f - .014f * i)
    for (i in 0 until 46) { val sx = (scatter(i, 3) * w * 1.1f - slide * u * .05f * (.4f + scatter(i, 5))).mod(w * 1.1f) - w * .05f; val sy = scatter(i, 4) * floorY * .8f + lift * .1f; drawCircle(Color.White, u * (.018f + .03f * scatter(i, 6)), Offset(sx, sy), alpha = .25f + .45f * (.5f + .5f * sin(time * 1.7f + i * 2.1f))) }
    // Floating frames, turning slowly.
    for (layer in 0..1) { val k = if (layer == 0) .12f else .24f; val gap = u * (if (layer == 0) 5.2f else 7.4f); val first = floor((slide * u * k - gap) / gap).toInt()
        for (i in first..first + (w / gap).toInt() + 3) { val r = u * (.45f + 1.15f * scatter(i, 20 + layer)); val c = Offset(i * gap + gap * .5f * scatter(i, 22 + layer) - slide * u * k, floorY - h * (.16f + .46f * scatter(i, 24 + layer)) + lift * k)
            rotate(time * (8f + 14f * scatter(i, 26)) * (if (i % 2 == 0) 1 else -1) + i * 33f, c) { val col = neon(hue + 60f * scatter(i, 27) - 20f, .8f, .66f); drawRoundRect(col, c - Offset(r, r), Size(r * 2, r * 2), CornerRadius(r * .34f), alpha = .07f + .05f * layer + .04f * beat); drawRoundRect(col, c - Offset(r, r), Size(r * 2, r * 2), CornerRadius(r * .34f), style = Stroke(u * .05f), alpha = .20f + .12f * layer) } } }
    // Two rows of towers.
    for (layer in 0..1) { val k = if (layer == 0) .22f else .42f; val gap = u * (if (layer == 0) 1.7f else 2.5f); val first = floor((slide * u * k) / gap).toInt() - 1; val col = if (layer == 0) neon(hue + 14, .6f, .26f + up) else neon(hue - 4, .62f, .19f + up)
        for (i in first..first + (w / gap).toInt() + 3) { val tall = u * (if (layer == 0) 1.6f + 3.4f * scatter(i, 31) else .8f + 2.5f * scatter(i, 32)); val x = i * gap - slide * u * k; val ww = gap * (.72f + .26f * scatter(i, 33)); val top = floorY - tall + lift * k
            drawRoundRect(Brush.verticalGradient(listOf(lerp(col, neon(hue + 20, .8f, .6f), .30f), col), top, floorY), Offset(x, top), Size(ww, tall + u), CornerRadius(u * .16f))
            if (layer == 1) for (q in 0 until (tall / (u * .62f)).toInt()) for (s in 0..1) if (scatter(i * 31 + q * 7 + s, 35) > .5f) drawRoundRect(neon(hue + 70, .9f, .78f), Offset(x + ww * (.24f + .34f * s), top + u * (.28f + .62f * q)), Size(ww * .17f, u * .2f), CornerRadius(u * .05f), alpha = .20f + .5f * scatter(i + q * 3 + s, 36) * (.55f + .45f * beat)) } }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, neon(hue + 30, .85f, .60f, .34f)), floorY - u * 2.6f, floorY), Offset(0f, floorY - u * 2.6f), Size(w, u * 2.6f))
}

/** The ground (or the ceiling when [flip]) with its tiles sliding by. */
internal fun DrawScope.drawCubeFloor(hue: Float, slide: Float, u: Float, y: Float, beat: Float, flip: Boolean = false) {
    val w = size.width; val top = if (flip) 0f else y; val tall = if (flip) y else size.height - y; if (tall <= 0f) return
    val a = neon(hue + 4, .72f, .30f); val b = neon(hue - 18, .70f, .10f)
    drawRect(if (flip) Brush.verticalGradient(listOf(b, a), 0f, y) else Brush.verticalGradient(listOf(a, b), y, y + minOf(tall, u * 6f)), Offset(0f, top), Size(w, tall))
    val gap = u * 2f; var x = -(slide * u).mod(gap); var i = floor(slide / 2f).toInt(); val near = if (flip) y - gap * .95f else y + gap * .05f
    while (x < w) { for (r in 0..(tall / gap).toInt().coerceAtMost(3)) { val q = scatter(i, 41 + r); val oy = if (flip) near - r * gap else near + r * gap; drawRoundRect(neon(hue + 12 * q, .75f, .52f), Offset(x + gap * .05f, oy), Size(gap * .90f, gap * .90f), CornerRadius(u * .22f), alpha = (.05f + .10f * q) * (1f - .24f * r)); drawRoundRect(neon(hue + 12, .8f, .70f), Offset(x + gap * .05f, oy), Size(gap * .90f, gap * .90f), CornerRadius(u * .22f), style = Stroke(u * .03f), alpha = .16f * (1f - .24f * r)) }; x += gap; i++ }
    val line = neon(hue + 34, 1f, .74f); drawRect(Brush.verticalGradient(listOf(Color.Transparent, line.copy(alpha = .42f + .22f * beat), Color.Transparent), y - u * .34f, y + u * .34f), Offset(0f, y - u * .34f), Size(w, u * .68f)); drawRect(lerp(line, Color.White, .55f), Offset(0f, y - u * .035f), Size(w, u * .07f))
}

/** Draws one thing. [o] is the place of its lower left corner, or its middle when it is round. */
internal fun DrawScope.drawCubeThing(t: CubeThing, o: Offset, u: Float, hue: Float, time: Float, beat: Float, near: Float, path: Path) {
    when (t.kind) {
        CubeKind.BLOCK -> {
            val w = t.w * u; val h = t.h * u; val tl = Offset(o.x, o.y - h); val col = neon(hue + 34, 1f, .68f); val round = CornerRadius(u * .16f)
            drawRoundRect(col, tl - Offset(u * .10f, u * .10f), Size(w + u * .20f, h + u * .20f), CornerRadius(u * .26f), alpha = .13f + .07f * beat)
            drawRoundRect(Brush.verticalGradient(listOf(neon(hue + 22, .78f, .40f), neon(hue - 6, .74f, .17f)), tl.y, tl.y + maxOf(h, u * 2.4f)), tl, Size(w, h), round)
            for (i in 0 until t.w.toInt().coerceAtLeast(1)) for (j in 0..(t.h - .5f).toInt()) { val c = tl + Offset((i + .5f) * u, (j + .5f) * u); if (c.y + u * .3f > tl.y + h) continue; drawRoundRect(neon(hue + 40, .9f, .70f), c - Offset(u * .28f, u * .28f), Size(u * .56f, u * .56f), CornerRadius(u * .12f), alpha = .10f + .07f * ((i + j) % 2)); drawRoundRect(Color.White, c - Offset(u * .28f, u * .28f), Size(u * .56f, u * .56f), CornerRadius(u * .12f), style = Stroke(u * .025f), alpha = .14f) }
            drawRoundRect(col, tl, Size(w, h), round, style = Stroke(u * .075f)); drawRoundRect(Color.White, tl + Offset(u * .05f, -u * .02f), Size(w - u * .10f, u * .09f), CornerRadius(u * .05f), alpha = .88f)
        }
        CubeKind.SPIKE, CubeKind.LOW, CubeKind.HANG -> {
            val down = t.kind == CubeKind.HANG; val h = u * (if (t.kind == CubeKind.LOW) .52f else .98f); val base = if (down) o.y - u * t.h else o.y; val s = if (down) 1f else -1f; val col = neon(hue + 172, 1f, .68f)
            glow(Offset(o.x + u * .5f, base + s * h * .3f), u * .85f, col, .20f + .10f * beat)
            path.rewind(); path.moveTo(o.x + u * .07f, base); path.lineTo(o.x + u * .5f, base + s * h); path.lineTo(o.x + u * .93f, base); path.close()
            drawPath(path, Brush.verticalGradient(listOf(lerp(col, Color.White, .75f), neon(hue + 176, .9f, .46f), neon(hue + 184, .85f, .22f)), base + s * h, base)); drawPath(path, lerp(col, Color.White, .45f), style = Stroke(u * .06f, join = StrokeJoin.Round))
            path.rewind(); path.moveTo(o.x + u * .30f, base + s * h * .16f); path.lineTo(o.x + u * .47f, base + s * h * .66f); path.lineTo(o.x + u * .46f, base + s * h * .16f); path.close(); drawPath(path, Color.White, alpha = .34f)
        }
        CubeKind.SAW -> {
            val r = t.w * u; val col = neon(hue + 172, 1f, .66f); glow(o, r * 1.9f, col, .34f)
            rotate(time * 210f, o) { path.rewind(); val n = 10; for (i in 0 until n) { val a = i * 2 * PI.toFloat() / n; val b = a + .40f; val c = Offset(cos(a) * r * .78f, sin(a) * r * .78f); val d = Offset(cos(b) * r * 1.08f, sin(b) * r * 1.08f); if (i == 0) path.moveTo(o.x + c.x, o.y + c.y) else path.lineTo(o.x + c.x, o.y + c.y); path.lineTo(o.x + d.x, o.y + d.y) }; path.close()
                drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(neon(hue + 176, .5f, .30f), neon(hue + 172, .9f, .54f)), o, r)); drawPath(path, lerp(col, Color.White, .5f), style = Stroke(u * .06f, join = StrokeJoin.Round)); for (i in 0..2) { val a = i * 2.094f; drawCircle(neon(hue + 176, .7f, .18f), r * .13f, o + Offset(cos(a) * r * .46f, sin(a) * r * .46f)) } }
            drawCircle(neon(hue + 176, .5f, .14f), r * .30f, o); drawCircle(lerp(col, Color.White, .4f), r * .30f, o, style = Stroke(u * .05f))
        }
        CubeKind.ORB -> {
            val r = t.w * u * (1f + .10f * beat + .12f * near); val col = Color(0xFFFFD84A); glow(o, r * (2f + near * .5f), col, .40f + .35f * near); drawCircle(Color(0xFF4A3208), r * .98f, o, alpha = .35f)
            drawCircle(col, r * .86f, o, style = Stroke(u * .13f)); drawCircle(Color.White, r * .86f, o, style = Stroke(u * .045f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, col, Color(0xFFFF9F1C)), o - Offset(r * .14f, r * .16f), r * .62f), r * .50f, o)
            drawCircle(col, r * (.9f + .7f * ((time * .9f) % 1f)), o, style = Stroke(u * .04f), alpha = 1f - (time * .9f) % 1f)
        }
        CubeKind.PAD -> {
            val c = o + Offset(u * .5f, 0f); val col = Color(0xFFFF7FD0); glow(c, u * 1.1f, col, .45f); val p = u * .10f * (.5f + .5f * sin(time * 7f))
            drawRoundRect(neon(hue, .5f, .20f), o + Offset(u * .10f, -u * .12f), Size(u * .80f, u * .12f), CornerRadius(u * .04f)); for (i in -1..1) drawLine(Color(0xFFE6E9FF), c + Offset(i * u * .2f - u * .07f, -u * .10f), c + Offset(i * u * .2f + u * .07f, -u * .24f - p), u * .05f, StrokeCap.Round)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD6F0), col, Color(0xFFC23C92)), o.y - u * .40f - p, o.y - u * .20f - p), Offset(o.x, o.y - u * .38f - p), Size(u, u * .18f), CornerRadius(u * .09f))
            for (i in 0..1) { val q = (time * 1.4f + i * .5f) % 1f; path.rewind(); path.moveTo(c.x - u * .22f, o.y - u * (.65f + q)); path.lineTo(c.x, o.y - u * (.87f + q)); path.lineTo(c.x + u * .22f, o.y - u * (.65f + q)); drawPath(path, Color(0xFFFFD6F0), style = Stroke(u * .07f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .7f * (1f - q)) }
        }
        CubeKind.GEM -> { val b = o + Offset(0f, sin(time * 3f + t.x) * u * .07f); glow(b, u * .8f, Color(0xFF8CF5FF), .40f); drawGem(1 + t.id.mod(3), b, u * t.w) }
        CubeKind.GATE -> { }
    }
}

/** The ring the cube flies through when it becomes something else. */
internal fun DrawScope.drawCubeGate(c: Offset, u: Float, mode: CubeMode, time: Float, front: Boolean) {
    val col = when (mode) { CubeMode.CUBE -> Color(0xFF6BFF9E); CubeMode.SHIP -> Color(0xFFFF8AD8); CubeMode.BALL -> Color(0xFFFFA84D) }; val w = u * 1.05f; val h = u * 2.1f
    if (!front) { glow(c, u * 2.8f, col, .42f); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .50f), col.copy(alpha = .40f), col.copy(alpha = .12f)), c, h), c - Offset(w, h), Size(w * 2, h * 2)); for (i in 0..2) { val q = (time * .7f + i / 3f) % 1f; drawOval(Color.White, c - Offset(w * (1 - q), h * (1 - q)), Size(w * 2 * (1 - q), h * 2 * (1 - q)), style = Stroke(u * .05f), alpha = q * .7f) } }
    val from = if (front) 90f else -90f; drawArc(col, from, 180f, false, c - Offset(w, h), Size(w * 2, h * 2), style = Stroke(u * .30f, cap = StrokeCap.Round)); drawArc(Color.White, from + 6, 168f, false, c - Offset(w, h), Size(w * 2, h * 2), style = Stroke(u * .09f, cap = StrokeCap.Round))
}

/** A post with a little light flag: the place where you carry on. */
internal fun DrawScope.drawCubeFlag(o: Offset, u: Float, up: Float, time: Float, path: Path) {
    val col = if (up > 0f) Color(0xFF7CFFB2) else Color(0xFFB9B4E6); drawLine(Color.White.copy(alpha = .85f), o, o - Offset(0f, u * 1.9f), u * .08f, StrokeCap.Round); if (up > 0f) glow(o - Offset(0f, u * 1.6f), u * 1.4f, col, .35f * up); drawCircle(col, u * .13f, o - Offset(0f, u * 1.95f))
    val y = o.y - u * (.55f + 1.28f * up); path.rewind(); path.moveTo(o.x, y); val s = sin(time * 5f) * u * .05f; path.quadraticTo(o.x + u * .45f, y - s * 2, o.x + u * .92f, y + u * .28f + s); path.quadraticTo(o.x + u * .4f, y + u * .42f + s, o.x, y + u * .58f); path.close(); drawPath(path, Brush.horizontalGradient(listOf(lerp(col, Color.White, .4f), col), o.x, o.x + u)); drawPath(path, Color.White, style = Stroke(u * .03f, join = StrokeJoin.Round), alpha = .6f)
}

// ==================== THE CUBE ====================

/** The cubes to pick from: body, edge and what they wear. */
internal class CubeSkin(val name: String, val a: Color, val b: Color, val openAt: Int, val wear: Int)
internal val CubeSkins = listOf(
    CubeSkin("Sunny", Color(0xFFFFE45C), Color(0xFFFF9A2E), 1, 0), CubeSkin("Minty", Color(0xFF7CFFCB), Color(0xFF12B886), 3, 1), CubeSkin("Berry", Color(0xFFFF9AD5), Color(0xFFE0408F), 5, 2), CubeSkin("Sky", Color(0xFF9BE7FF), Color(0xFF2F8BF0), 8, 3),
    CubeSkin("Grape", Color(0xFFD9B3FF), Color(0xFF8548E0), 12, 4), CubeSkin("Coral", Color(0xFFFFB59B), Color(0xFFF0503C), 16, 5), CubeSkin("Snow", Color(0xFFFFFFFF), Color(0xFFB7C6E8), 21, 1), CubeSkin("Gold", Color(0xFFFFF3B0), Color(0xFFD99A14), 27, 6))

private fun DrawScope.cubeFace(c: Offset, r: Float, mood: Int, time: Float, look: Offset) {
    val ink = Color(0xFF2B1740); val blink = (time % 3.4f) > 3.25f
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .36f, -r * .12f)
        if (mood == 2) { val k = r * .13f; drawLine(ink, e + Offset(-k, -k), e + Offset(k, k), r * .10f, StrokeCap.Round); drawLine(ink, e + Offset(-k, k), e + Offset(k, -k), r * .10f, StrokeCap.Round) }
        else if (blink) drawLine(ink, e - Offset(r * .15f, 0f), e + Offset(r * .15f, 0f), r * .09f, StrokeCap.Round)
        else { drawOval(Color.White, e - Offset(r * .23f, r * .28f), Size(r * .46f, r * .56f)); drawOval(ink.copy(alpha = .35f), e - Offset(r * .23f, r * .28f), Size(r * .46f, r * .56f), style = Stroke(r * .035f)); val p = e + Offset(look.x * r * .08f, look.y * r * .11f); drawCircle(ink, r * .145f, p); drawCircle(Color.White, r * .055f, p - Offset(r * .05f, r * .06f)) } }
    if (mood == 1) { drawOval(Color(0xFF7A1F3D), c + Offset(-r * .16f, r * .24f), Size(r * .32f, r * .34f)); drawOval(Color(0xFFFF7A90), c + Offset(-r * .10f, r * .41f), Size(r * .20f, r * .15f)) } else if (mood == 2) drawArc(ink, 200f, 140f, false, c + Offset(-r * .20f, r * .32f), Size(r * .40f, r * .28f), style = Stroke(r * .08f, cap = StrokeCap.Round)) else drawArc(ink, 15f, 150f, false, c + Offset(-r * .24f, r * .12f), Size(r * .48f, r * .34f), style = Stroke(r * .085f, cap = StrokeCap.Round))
    for (s in listOf(-1f, 1f)) drawOval(Color(0xFFFF6B8A), c + Offset(s * r * .66f - r * .13f, r * .12f), Size(r * .26f, r * .16f), alpha = .45f)
}

private fun DrawScope.cubeBody(c: Offset, r: Float, k: CubeSkin, round: Boolean, path: Path) {
    val tl = c - Offset(r, r); val full = Size(r * 2, r * 2); val cr = CornerRadius(if (round) r else r * .30f)
    glow(c, r * 2.5f, k.a, .42f); drawRoundRect(lerp(k.b, Color.Black, .35f), tl, full, cr); drawRoundRect(Brush.linearGradient(listOf(lerp(k.a, Color.White, .35f), k.a, k.b), tl, tl + Offset(r * 2, r * 2)), tl + Offset(r * .07f, r * .07f), Size(r * 1.86f, r * 1.86f), CornerRadius(if (round) r else r * .25f))
    if (!round) { drawRoundRect(Color.White, tl + Offset(r * .20f, r * .14f), Size(r * 1.2f, r * .20f), CornerRadius(r * .1f), alpha = .55f); drawRoundRect(k.b, tl + Offset(r * .07f, r * .07f), Size(r * 1.86f, r * 1.86f), CornerRadius(r * .25f), style = Stroke(r * .05f), alpha = .6f) } else drawOval(Color.White, tl + Offset(r * .42f, r * .16f), Size(r * .8f, r * .36f), alpha = .5f)
}

private fun DrawScope.cubeHat(c: Offset, r: Float, wear: Int, time: Float, path: Path) { val top = c - Offset(0f, r * .97f); when (wear) {
    1 -> { drawLine(Color(0xFF2E9E5B), top, top - Offset(0f, r * .34f), r * .09f, StrokeCap.Round); for (s in listOf(-1f, 1f)) { path.rewind(); path.moveTo(top.x, top.y - r * .32f); path.quadraticTo(top.x + s * r * .1f, top.y - r * .78f, top.x + s * r * .56f, top.y - r * .66f); path.quadraticTo(top.x + s * r * .42f, top.y - r * .28f, top.x, top.y - r * .32f); path.close(); drawPath(path, if (s < 0) Color(0xFF6EE08E) else Color(0xFF3FBF6E)) } }
    2 -> for (s in listOf(-1f, 1f)) { path.rewind(); path.moveTo(top.x, top.y); path.lineTo(top.x + s * r * .52f, top.y - r * .36f); path.quadraticTo(top.x + s * r * .66f, top.y, top.x + s * r * .50f, top.y + r * .26f); path.close(); drawPath(path, Brush.horizontalGradient(listOf(Color(0xFF7A3FD0), Color(0xFFC79BFF)), top.x, top.x + s * r * .6f)); drawCircle(Color(0xFFFFE08A), r * .13f, top) }
    3 -> { drawArc(Color(0xFF33407A), 190f, 160f, false, c - Offset(r * .92f, r * 1.14f), Size(r * 1.84f, r * 1.5f), style = Stroke(r * .13f, cap = StrokeCap.Round)); for (s in listOf(-1f, 1f)) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF9AB0), Color(0xFFE0407A)), c.y - r * .5f, c.y + r * .2f), c + Offset(s * r * .98f - r * .15f, -r * .46f), Size(r * .30f, r * .62f), CornerRadius(r * .14f)) }
    4 -> { path.rewind(); path.moveTo(top.x - r * .44f, top.y + r * .04f); path.lineTo(top.x + r * .06f, top.y - r * .92f); path.lineTo(top.x + r * .44f, top.y + r * .04f); path.close(); drawPath(path, Brush.linearGradient(listOf(Color(0xFF8FE3FF), Color(0xFF3B63E0)), top - Offset(r * .4f, r), top + Offset(r * .4f, 0f))); for (i in 0..2) drawCircle(Color(0xFFFFE45C), r * .065f, top + Offset(r * (-.14f + .15f * i), -r * (.16f + .22f * (i % 2)))); drawCircle(Color.White, r * .13f, top + Offset(r * .06f, -r * .92f)) }
    5 -> { drawRoundRect(Color(0xFF2B3A8C), c - Offset(r * 1.02f, r * .80f), Size(r * 2.04f, r * .30f), CornerRadius(r * .08f)); for (i in 0..1) { path.rewind(); val s = sin(time * 9f + i) * r * .08f; path.moveTo(c.x - r * 1.0f, c.y - r * .68f); path.lineTo(c.x - r * 1.62f, c.y - r * (.86f - .34f * i) + s); path.lineTo(c.x - r * 1.48f, c.y - r * (.58f - .34f * i) + s); path.close(); drawPath(path, Color(0xFF3F54C4)) } }
    6 -> { path.rewind(); path.moveTo(top.x - r * .56f, top.y + r * .06f); path.lineTo(top.x - r * .66f, top.y - r * .62f); path.lineTo(top.x - r * .28f, top.y - r * .28f); path.lineTo(top.x, top.y - r * .78f); path.lineTo(top.x + r * .28f, top.y - r * .28f); path.lineTo(top.x + r * .66f, top.y - r * .62f); path.lineTo(top.x + r * .56f, top.y + r * .06f); path.close(); drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFF0A0), Color(0xFFF0A818)), top.y - r * .8f, top.y)); drawPath(path, Color(0xFF9A5B00), style = Stroke(r * .05f, join = StrokeJoin.Round), alpha = .6f); drawCircle(Color(0xFFFF4D6D), r * .12f, top - Offset(0f, r * .22f)) }
} }

/** Draws the player with its middle at [c]. [squash] 1 is normal, below is flat. mood: 0 happy, 1 flying, 2 bumped. */
internal fun DrawScope.drawCubeHero(skin: CubeSkin, mode: CubeMode, c: Offset, u: Float, turn: Float, squash: Float, mood: Int, time: Float, push: Boolean, path: Path) {
    val r = u * .5f
    when (mode) {
        CubeMode.CUBE -> scale(2f - squash, squash, c + Offset(0f, r)) { rotate(turn, c) { cubeBody(c, r, skin, false, path) }; rotate(13f * sin(turn * 3.1416f / 180f), c) { cubeHat(c, r, skin.wear, time, path); cubeFace(c, r, mood, time, Offset(.8f, if (mood == 1) -.5f else 0f)) } }
        CubeMode.BALL -> { rotate(turn, c) { cubeBody(c, r * 1.02f, skin, true, path); for (i in 0..3) rotate(90f * i, c) { drawArc(skin.b, -18f, 36f, false, c - Offset(r * .86f, r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * .13f, cap = StrokeCap.Round), alpha = .8f) } }; cubeFace(c, r * .82f, mood, time, Offset(.8f, 0f)) }
        CubeMode.SHIP -> rotate(turn, c) {
            val flick = (if (push) 1f else .45f) * (1f + .25f * sin(time * 46f)); val b = c + Offset(-r * 1.15f, r * .42f); glow(b - Offset(r * .5f * flick, 0f), r * 1.6f * flick, Color(0xFFFF9A3D), .6f)
            for ((k, q) in listOf(1.5f to Color(0xFFFF7A2E), 1f to Color(0xFFFFD35C), .5f to Color.White)) { path.rewind(); path.moveTo(b.x, b.y - r * .26f * k); path.quadraticTo(b.x - r * .9f * k * flick, b.y - r * .1f, b.x - r * 1.25f * k * flick, b.y); path.quadraticTo(b.x - r * .9f * k * flick, b.y + r * .1f, b.x, b.y + r * .26f * k); path.close(); drawPath(path, q, alpha = .9f) }
            translate(0f, -r * .34f) { scale(.66f, .66f, c) { cubeBody(c, r, skin, false, path); cubeHat(c, r, skin.wear, time, path); cubeFace(c, r, mood, time, Offset(.9f, 0f)) } }
            path.rewind(); path.moveTo(c.x - r * 1.20f, c.y + r * .02f); path.quadraticTo(c.x, c.y + r * .34f, c.x + r * 1.42f, c.y + r * .10f); path.quadraticTo(c.x + r * 1.0f, c.y + r * .92f, c.x - r * .1f, c.y + r * .92f); path.quadraticTo(c.x - r * 1.05f, c.y + r * .92f, c.x - r * 1.20f, c.y + r * .02f); path.close()
            drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC9D3FF), Color(0xFF6C78D8)), c.y, c.y + r)); drawPath(path, Color(0xFF3A3F8F), style = Stroke(r * .06f, join = StrokeJoin.Round), alpha = .6f); drawRoundRect(skin.b, c + Offset(-r * .95f, r * .42f), Size(r * 1.95f, r * .16f), CornerRadius(r * .08f))
            path.rewind(); path.moveTo(c.x - r * 1.16f, c.y + r * .08f); path.lineTo(c.x - r * 1.52f, c.y - r * .46f); path.lineTo(c.x - r * .62f, c.y + r * .20f); path.close(); drawPath(path, skin.a); drawPath(path, skin.b, style = Stroke(r * .06f, join = StrokeJoin.Round))
        }
    }
}
