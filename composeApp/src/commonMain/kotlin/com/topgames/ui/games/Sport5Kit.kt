package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.games.V3
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Parts shared by the fifth batch of sports games (tennis, golf, curling, track, arm wrestling, hockey).
 * 1. Stadium   An outdoor ground by day (blue sky, drifting clouds, sunlit stands) or by night (floodlights, stars).
 *              Same idea as Arena in SportKit, which is night only.
 * 2. Intro     The one-line goal that slides in over the scene at the start of every level.
 */

/** Stands round a ground, by day or night. [bays] go round clockwise seen from above; [lamps] are the feet of the light masts. */
internal class Sport5Stadium(private val bays: List<Bay>, private val lamps: List<V3>, private val tint: List<Color>, private val words: List<String>, private val ink: TextMeasurer, private val lampHeight: Float = 34f, private val tall: Float = 1f) {
    private val crowdDay = listOf(false, true).map { up -> crowd(up, false) }
    private val crowdNight = listOf(false, true).map { up -> crowd(up, true) }
    private val boards = boardPicture()
    private val glow = bake(256, 256) { drawRect(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .10f to Color(0xEEFFFFFF), .26f to Color(0x66DCE8FF), .55f to Color(0x1EB9CCFF), 1f to Color.Transparent, center = center, radius = 128f)) }
    private val flash = Random(9)
    private val outs = bays.indices.map { i -> val b = bays[i]; val p = bays[(i + bays.size - 1) % bays.size]; if (abs(p.bx - b.ax) + abs(p.bz - b.az) > .1f) V3(-b.nx, 0f, -b.nz) else { val x = -(b.nx + p.nx); val z = -(b.nz + p.nz); val k = 2f / (x * x + z * z).coerceAtLeast(.2f); V3(x * k, 0f, z * k) } }
    private val path = Path()

    private fun crowd(up: Boolean, night: Boolean) = bake(960, 220) {
        val rng = Random(3)
        drawRect(if (night) Color(0xFF1B2138) else Color(0xFF6F7C99)); val rows = 8; val rh = size.height / rows; val sw = size.width / 60f
        for (r in 0 until rows) {
            val y = r * rh; drawRect(if (night) Color(0xFF39415F) else Color(0xFFB9C2D6), Offset(0f, y + rh * .80f), Size(size.width, rh * .20f)); drawRect(if (night) Color(0xFF4B5577) else Color(0xFFE4E9F2), Offset(0f, y + rh * .80f), Size(size.width, rh * .05f))
            for (i in 0 until 60) {
                val g = rng.nextFloat(); val pick = rng.nextFloat(); val x = (i + .5f) * sw + (rng.nextFloat() - .5f) * sw * .24f
                if (i % 20 == 0) { drawRect(if (night) Color(0xFF59648A) else Color(0xFFD5DBE7), Offset(i * sw + sw * .1f, y), Size(sw * .8f, rh)); continue }
                if (g < .05f) continue
                val col = if (pick < .32f) tint[0] else if (pick < .52f) tint[1 % tint.size] else Crowd[(pick * 997).toInt() % Crowd.size]
                val face = Faces[(g * 991).toInt() % Faces.size]; val hop = if (up) rh * (.06f + .14f * rng.nextFloat()) else 0f; val cy = y + rh * .40f - hop; val k = .9f + .2f * rng.nextFloat()
                drawRoundRect(col.lit(-.10f), Offset(x - sw * .33f * k, cy), Size(sw * .66f * k, rh * .62f), CornerRadius(sw * .24f)); drawRoundRect(col.lit(.14f), Offset(x - sw * .33f * k, cy), Size(sw * .34f * k, rh * .30f), CornerRadius(sw * .2f))
                if (up && pick > .25f) for (s in listOf(-1f, 1f)) drawLine(face, Offset(x + s * sw * .28f, cy + rh * .10f), Offset(x + s * sw * (.34f + .12f * g), cy - rh * (.28f + .16f * g)), sw * .15f, StrokeCap.Round)
                drawCircle(Color(0xFF241A18), sw * .25f * k, Offset(x, cy - rh * .10f)); drawCircle(face, sw * .21f * k, Offset(x, cy - rh * .06f))
                if (!night && g > .55f && g < .62f) drawArc(Color(0xFFF7F2E4), 180f, 180f, true, Offset(x - sw * .32f, cy - rh * .36f), Size(sw * .64f, rh * .34f))
                if (g > .92f) drawRect(tint[(i + r) % tint.size].lit(.2f), Offset(x + sw * .2f, cy - rh * .5f), Size(sw * .9f, rh * .30f))
            }
        }
        drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF0A1026).copy(alpha = .62f), Color(0xFF0A1026).copy(alpha = .16f), Color(0xFF0A1026).copy(alpha = .05f)) else listOf(Color(0xFF2A3350).copy(alpha = .45f), Color(0xFF2A3350).copy(alpha = .08f), Color.Transparent)))
    }
    private fun boardPicture() = bake(2640, 64) {
        val each = 2400f / words.size
        (words + words.first()).forEachIndexed { at, t ->
            val i = at % words.size
            val col = listOf(Color(0xFF16307A), Color(0xFF0E6A58), Color(0xFFB3223E), Color(0xFF6B2C91))[i % 4]
            drawRect(Brush.horizontalGradient(listOf(col.lit(-.25f), col.lit(.12f), col.lit(-.25f)), at * each, (at + 1) * each), Offset(at * each, 0f), Size(each, size.height))
            val m = ink.measure(t, TextStyle(Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)); val k = min(1f, each * .86f / m.size.width) * min(1f, 50f / m.size.height)
            withTransform({ translate(at * each + each / 2 - m.size.width * k / 2, size.height / 2 - m.size.height * k / 2); scale(k, k, Offset.Zero) }) { drawText(m) }
        }
        drawRect(Color.White.copy(alpha = .30f), size = Size(size.width, 4f)); drawRect(Color.Black.copy(alpha = .35f), Offset(0f, size.height - 6f), Size(size.width, 6f))
    }

    private fun DrawScope.slice(img: ImageBitmap, sx: Int, sw: Int, bl: Offset, br: Offset, tl: Offset) {
        if (br.x <= bl.x + .2f) return
        val h = img.height.toFloat(); val m = Matrix(); val over = 1f + 1.2f / (br.x - bl.x)
        m.values[Matrix.ScaleX] = (br.x - bl.x) * over / sw; m.values[Matrix.SkewY] = (br.y - bl.y) * over / sw
        m.values[Matrix.SkewX] = (bl.x - tl.x) / h; m.values[Matrix.ScaleY] = (bl.y - tl.y) / h; m.values[Matrix.TranslateX] = tl.x; m.values[Matrix.TranslateY] = tl.y
        withTransform({ transform(m) }) { drawImage(img, IntOffset(sx, 0), IntSize(sw, img.height), IntOffset.Zero, IntSize(sw, img.height), filterQuality = FilterQuality.Low) }
    }

    /** The sky alone: by day blue with drifting clouds, by night deep blue with stars. */
    fun sky(d: DrawScope, cam: SportCamera, time: Float, night: Boolean) = d.sport5Sky(cam, time, if (night) Sport5Sky.NIGHT else Sport5Sky.DAY)

    /** Light masts, stands, boards; [joy] 0..1 makes people jump and cameras flash. */
    fun draw(d: DrawScope, cam: SportCamera, time: Float, joy: Float, night: Boolean) = with(d) {
        for (l in lamps) { val foot = l.copy(y = 0f); val top = l.copy(y = lampHeight); if (cam.far(top) < 8f) continue
            val p = cam.at(top); if (p.x < -cam.w || p.x > cam.w * 2) continue
            val s = cam.scale(top); drawLine(if (night) Color(0xFF2B3558) else Color(0xFF8E98AE), cam.at(foot), p, s * .9f); drawLine(if (night) Color(0xFF4A588A) else Color(0xFFC9D0DD), cam.at(foot) - Offset(s * .25f, 0f), p - Offset(s * .25f, 0f), s * .2f)
            val w = s * 6.4f; val h = s * 4.2f; drawRoundRect(if (night) Color(0xFF232B47) else Color(0xFF59627A), p - Offset(w / 2, h), Size(w, h), CornerRadius(s * .4f))
            for (r in 0 until 4) for (q in 0 until 6) { val o = p + Offset((q - 2.5f) * w / 6.4f, -h + (r + .5f) * h / 4); drawCircle(if (night) Color(0xFFBFD2FF) else Color(0xFFD9DEE8), s * .46f, o); if (night) drawCircle(Color.White, s * .34f, o) }
            if (night) { val g = s * 30f; drawImage(glow, dstOffset = IntOffset((p.x - g / 2).toInt(), (p.y - h / 2 - g / 2).toInt()), dstSize = IntSize(g.toInt(), g.toInt()), alpha = .85f, blendMode = BlendMode.Plus) }
        }
        val people = if (night) crowdNight else crowdDay
        val beat = (time * (if (joy > .1f) 7f else 1.1f)).toInt(); val boardSlide = (time * 26f).toInt(); val rounds = (bays.size / 10).coerceAtLeast(1)
        val t = tall
        bays.forEachIndexed { i, b ->
            val a0 = V3(b.ax, 0f, b.az); val b0 = V3(b.bx, 0f, b.bz); if (cam.far(a0) < 1f || cam.far(b0) < 1f) return@forEachIndexed
            val pa = cam.at(a0); val pb = cam.at(b0); if (pb.x < -4f || pa.x > cam.w + 4f || pb.x <= pa.x) return@forEachIndexed
            val oa = outs[i]; val ob = outs[(i + 1) % bays.size].let { o -> if (abs(bays[(i + 1) % bays.size].ax - b.bx) + abs(bays[(i + 1) % bays.size].az - b.bz) > .1f) V3(-b.nx, 0f, -b.nz) else o }
            fun q(p: V3, out: Float, y: Float): Offset { val o = if (p === a0) oa else ob; return cam.at(V3(p.x + o.x * out, y, p.z + o.z * out)) }
            fun band(out0: Float, y0: Float, out1: Float, y1: Float, col: Color) { path.rewind(); val a = q(a0, out0, y0); val c = q(b0, out0, y0); val e = q(b0, out1, y1); val f = q(a0, out1, y1); path.moveTo(a.x, a.y); path.lineTo(c.x + 1.2f, c.y); path.lineTo(e.x + 1.2f, e.y); path.lineTo(f.x, f.y); path.close(); drawPath(path, col) }
            val third = 240; val tile = i * 240 % 960; val tile2 = (i * 240 + 480) % 960
            val jump = joy > .1f && (beat + i * 7) % 3 != 0 || (beat * 5 + i * 11) % 17 == 0
            band(19f * t, 20f * t, 19f * t, 26f * t, if (night) Color(0xFF10172F) else Color(0xFF9AA6BD)); band(19f * t, 26f * t, 9f * t, 27.5f * t, if (night) Color(0xFF1D2745) else Color(0xFFE8ECF3)); band(9f * t, 27.5f * t, 9f * t, 28.6f * t, if (night) Color(0xFF6E80BE) else Color(0xFFFFFFFF)); band(9f * t, 27.2f * t, 9f * t, 27.5f * t, if (night) Color(0xFFDCE7FF) else Color(0xFFB8C2D4))
            slice(people[if (jump) 1 else 0], tile2, third, q(a0, 10f * t, 12.4f * t), q(b0, 10f * t, 12.4f * t), q(a0, 19f * t, 22f * t))
            band(9.6f * t, 10.6f * t, 9.6f * t, 12.6f * t, if (night) Color(0xFF202B4F) else Color(0xFF7E8AA6)); band(9.6f * t, 12.3f * t, 9.6f * t, 12.7f * t, if (night) Color(0xFF8FA5E6) else Color(0xFFF4F6FA))
            slice(people[if (jump) 0 else if ((beat + i) % 9 == 0) 1 else 0].let { if (joy > .1f && (beat + i) % 2 == 0) people[1] else it }, tile, third, q(a0, 1.2f, 1.7f), q(b0, 1.2f, 1.7f), q(a0, 9.8f * t, 10.8f * t))
            band(.8f, 1.0f, .8f, 1.9f, if (night) Color(0xFF2A3560) else Color(0xFF5B6886))
            val sx = (2400 * rounds * i / bays.size + boardSlide) % 2400; slice(boards, sx, (2400 * rounds * (i + 1) / bays.size - 2400 * rounds * i / bays.size).coerceAtMost(240), q(a0, 0f, 0f), q(b0, 0f, 0f), q(a0, 0f, 1.25f))
        }
        if (joy > .05f) repeat(if (joy > .5f) 3 else 1) { val b = bays[flash.nextInt(bays.size)]; val k = flash.nextFloat(); val tt = flash.nextFloat(); val y = (if (flash.nextBoolean()) 2f + 8f * tt else 13f + 8f * tt) * t; val p = V3(b.ax + (b.bx - b.ax) * k - b.nx * 5f, y, b.az + (b.bz - b.az) * k - b.nz * 5f); if (cam.far(p) > 5f) { val o = cam.at(p); val r = cam.scale(p) * 3f; drawImage(glow, dstOffset = IntOffset((o.x - r).toInt(), (o.y - r).toInt()), dstSize = IntSize((2 * r).toInt().coerceAtLeast(1), (2 * r).toInt().coerceAtLeast(1)), alpha = if (night) 1f else .5f, blendMode = BlendMode.Plus) } }
    }
    private companion object {
        val Crowd = listOf(Color(0xFFE8E4DA), Color(0xFFF0B63C), Color(0xFF3F6FD1), Color(0xFFD44B4B), Color(0xFF3B9B68), Color(0xFF7A4FB0), Color(0xFF30384F), Color(0xFFE9814A))
        val Faces = listOf(Color(0xFFF0C39B), Color(0xFFC98B5E), Color(0xFF9A6440), Color(0xFF6F4530), Color(0xFFE0AB80))
    }
}

internal enum class Sport5Sky { DAY, DUSK, NIGHT }
private val Sport5Stars = Random(4).let { r -> List(60) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
private val Sport5Clouds = Random(8).let { r -> List(7) { Triple(r.nextFloat(), r.nextFloat(), .6f + r.nextFloat() * .8f) } }

/** A sky above the horizon of [cam]: blue with drifting clouds and the sun's glow, a warm evening, or night with stars. */
internal fun DrawScope.sport5Sky(cam: SportCamera, time: Float, kind: Sport5Sky) {
    val hz = cam.horizon
    val stops = when (kind) {
        Sport5Sky.NIGHT -> arrayOf(0f to Color(0xFF050A22), .55f to Color(0xFF12204C), 1f to Color(0xFF3A4C86))
        Sport5Sky.DUSK -> arrayOf(0f to Color(0xFF26285E), .5f to Color(0xFF8A4F86), .82f to Color(0xFFE88A5C), 1f to Color(0xFFFFC27A))
        Sport5Sky.DAY -> arrayOf(0f to Color(0xFF3E8DDB), .6f to Color(0xFF8CC4EE), 1f to Color(0xFFDCEFFA))
    }
    drawRect(Brush.verticalGradient(*stops, startY = hz - cam.lens * .75f, endY = hz), size = Size(cam.w, hz.coerceIn(0f, cam.h) + 2f))
    if (kind == Sport5Sky.NIGHT) { for ((a, b, k) in Sport5Stars) { val x = ((a * 8f - cam.yaw * 1.273f).mod(8f) - 4f) * cam.lens * .35f + cam.w / 2; val y = hz - cam.lens * (.38f + b * .7f); if (x in 0f..cam.w && y in 0f..hz) drawCircle(Color.White.copy(alpha = .25f + .5f * k), cam.h * .0011f * (1 + k), Offset(x, y)) }; return }
    val sunX = ((.82f - cam.yaw * .25f).mod(2f) - .5f) * cam.w; val sun = Offset(sunX, hz - cam.lens * (if (kind == Sport5Sky.DUSK) .10f else .55f))
    val glowR = cam.lens * (if (kind == Sport5Sky.DUSK) .45f else .28f)
    if (glowR > 1f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (kind == Sport5Sky.DUSK) Color(0xFFFFE2A0) else Color(0xFFFFF7D6)).copy(alpha = .85f), Color(0xFFFFF0B0).copy(alpha = .22f), Color.Transparent), sun, glowR), glowR, sun)
    if (kind == Sport5Sky.DUSK) drawCircle(Color(0xFFFFF1C8), cam.lens * .035f, sun)
    val tone = if (kind == Sport5Sky.DUSK) Color(0xFFFFD6C2).copy(alpha = .7f) else Color.White.copy(alpha = .82f)
    for ((a, b, k) in Sport5Clouds) { val span = cam.w * 1.6f; val x = ((a * span + time * cam.w * .006f * k - cam.yaw * cam.lens * .4f).mod(span)) - cam.w * .3f; val y = hz - cam.lens * (.16f + b * .42f); if (y > -cam.lens * .1f) drawPuffCloud(Offset(x, y), cam.lens * .035f * k, tone) }
}

/**
 * The goal of the level, sliding in near the top of the scene and fading after a few seconds. [age] is seconds since the level began.
 * Light words with a dark rim, so it reads on grass, ice, sky or crowd.
 */
internal fun DrawScope.sport5Intro(ink: TextMeasurer, text: String, age: Float, top: Float = .12f, long: Float = 3.6f) {
    if (age < 0f || age > long || text.isEmpty()) return
    val k = glide(age, 0f, .35f); val a = k * (1f - glide(age, long - .5f, long))
    val px = min(size.width * .052f, 17.dp.toPx()).coerceAtLeast(13.dp.toPx() * .9f)
    val m = ink.measure(text, TextStyle(Color.White, fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    val fit = min(1f, size.width * .92f / m.size.width.coerceAtLeast(1))
    val c = Offset(size.width / 2, size.height * top - (1f - k) * 18.dp.toPx())
    // A soft dark band behind the words, so they never fight a busy picture.
    val w = m.size.width * fit + 28.dp.toPx(); val h = m.size.height * fit + 12.dp.toPx()
    drawRoundRect(Color(0xFF120A24).copy(alpha = .42f * a), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2))
    withTransform({ scale(fit, fit, c) }) { drawReadable(m, c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = a) }
}

/** A gentle wobble 0..1 for things that breathe: flags, banners, the crowd. */
internal fun sport5Sway(t: Float, i: Int) = .5f + .5f * sin(t * (1.3f + scatter(i, 5) * .8f) + scatter(i, 9) * 6.28f)

/** The length of a vector on the ground. */
internal fun sport5Flat(x: Float, z: Float) = sqrt(x * x + z * z)
