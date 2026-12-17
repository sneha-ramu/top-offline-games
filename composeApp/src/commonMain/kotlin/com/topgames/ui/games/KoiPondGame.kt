package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Koi Pond: a garden pond seen from above. Touch the water and real rings spread, cross and fade; koi glide underneath,
// come to a resting finger and dart from a splash; pads bob, petals drift down, rain falls; day, dusk and night with fireflies.

// ==================== COLOURS ====================

/** Everything that changes with the light: the bank, the pond bed, the surface and the air. */
private class KoiPondSky(
    val bankTop: Color, val bankLow: Color, val grass: Color, val deep: Color, val mid: Color, val shallow: Color, val stone: Color,
    val sheenTop: Color, val sheenLow: Color, val sheen: Float, val shade: Color, val light: Float, val fishDim: Float
)

private val KoiPondSkies = listOf(
    KoiPondSky(Color(0xFF7FAE5E), Color(0xFF557F43), Color(0xFF9CCB6E), Color(0xFF175A5E), Color(0xFF2C7F79), Color(0xFF6BAE92), Color(0xFFB4AFA2),
        Color(0xFFE9F7FF), Color(0xFF9ED6E8), .26f, Color(0xFF0B3A44), 1f, 0f),
    KoiPondSky(Color(0xFF6C6E4E), Color(0xFF45503A), Color(0xFF8B8C5C), Color(0xFF26344F), Color(0xFF3F5468), Color(0xFF7E7A72), Color(0xFF9E8F86),
        Color(0xFFFFC796), Color(0xFFB0679A), .34f, Color(0xFF1C1430), .78f, .18f),
    KoiPondSky(Color(0xFF233A36), Color(0xFF142422), Color(0xFF34514A), Color(0xFF0A1630), Color(0xFF132A4A), Color(0xFF2B4561), Color(0xFF515A6E),
        Color(0xFF4A63A8), Color(0xFF0E1838), .42f, Color(0xFF040A1C), .55f, .42f)
)

private class KoiLook(val base: Color, val belly: Color, val patches: List<Color>, val metal: Boolean = false)
private val KoiLooks = listOf(
    KoiLook(Color(0xFFFBF6EE), Color(0xFFEDE4D6), listOf(Color(0xFFE5482F))),
    KoiLook(Color(0xFFF6BC3C), Color(0xFFE19A22), emptyList(), metal = true),
    KoiLook(Color(0xFFFBF6EE), Color(0xFFEAE0D2), listOf(Color(0xFFE0452E), Color(0xFF26201F))),
    KoiLook(Color(0xFF2A2423), Color(0xFF3B3331), listOf(Color(0xFFDB4A2D), Color(0xFFF7F1E6))),
    KoiLook(Color(0xFFF58A2E), Color(0xFFE2701C), listOf(Color(0xFFFFE3B4))),
    KoiLook(Color(0xFF8EA9BD), Color(0xFFE5794A), listOf(Color(0xFFF2EEE8)))
)
/** Half the width of a koi at each point of its spine, as parts of its length: round head, full shoulders, thin tail. */
private val KoiWidths = floatArrayOf(.075f, .125f, .15f, .155f, .14f, .115f, .083f, .052f, .028f)

// ==================== DRAWING ====================

/** The bank, the stones round the edge and the pond bed under the water. Drawn once for each size and light. */
private fun DrawScope.drawKoiPondBack(u: Float, sky: KoiPondSky, night: Boolean) {
    val w = size.width; val h = size.height; val rim = KoiPondWorld.RIM * u
    drawRect(Brush.verticalGradient(listOf(sky.bankTop, sky.bankLow)))
    val r = Random(41)
    repeat((w * h / (u * u) * 2.2f).toInt().coerceAtMost(900)) {
        val x = r.nextFloat() * w; val y = r.nextFloat() * h; val l = u * (.12f + r.nextFloat() * .18f); val lean = (r.nextFloat() - .5f) * u * .14f
        drawLine(lerp(sky.grass, sky.bankLow, r.nextFloat() * .6f), Offset(x, y), Offset(x + lean, y - l), u * .035f, StrokeCap.Round, alpha = .7f)
    }
    val pond = koiPondPath(w, h, u)
    clipPath(pond) {
        drawRect(sky.deep)
        drawRect(SafeBrush.radialGradient(listOf(sky.deep, sky.mid, sky.shallow), Offset(w * .52f, h * .5f), max(w, h) * .62f))
        // Silt and sand patches on the bed.
        repeat(26) { val c = Offset(r.nextFloat() * w, r.nextFloat() * h); val rr = u * (.8f + r.nextFloat() * 1.8f); drawOval(lerp(sky.shallow, Color(0xFFD9C79A), .3f).copy(alpha = .10f + r.nextFloat() * .08f), c - Offset(rr, rr * .6f), Size(rr * 2, rr * 1.2f)) }
        // Pebbles, more of them near the shallow edge.
        repeat(170) {
            val edge = r.nextFloat() < .7f; var x = r.nextFloat() * w; var y = r.nextFloat() * h
            if (edge) { when (r.nextInt(4)) { 0 -> y = rim + r.nextFloat() * u * 1.6f; 1 -> y = h - rim - r.nextFloat() * u * 1.6f; 2 -> x = rim + r.nextFloat() * u * 1.6f; else -> x = w - rim - r.nextFloat() * u * 1.6f } }
            val s = u * (.08f + r.nextFloat() * .2f); val tone = listOf(Color(0xFFB8AD95), Color(0xFF8E8676), Color(0xFFC9BFA8), Color(0xFF6E6A62), Color(0xFFA0866A))[r.nextInt(5)]
            val c = lerp(tone, sky.mid, .45f + (if (edge) 0f else .25f)); val o = Offset(x, y)
            drawOval(Color.Black.copy(alpha = .18f), o - Offset(s * .9f, s * .45f) + Offset(s * .25f, s * .3f), Size(s * 1.9f, s * 1.2f))
            drawOval(SafeBrush.radialGradient(listOf(lerp(c, Color.White, .25f), c, lerp(c, Color.Black, .25f)), o - Offset(s * .3f, s * .3f), s * 1.3f), o - Offset(s, s * .6f), Size(s * 2f, s * 1.25f))
        }
        // Water weed swaying a little on the bed (still in this picture).
        repeat(9) { k ->
            val base = Offset(if (k % 2 == 0) rim + u * (.3f + r.nextFloat()) else w - rim - u * (.3f + r.nextFloat()), rim + r.nextFloat() * (h - 2 * rim))
            val col = lerp(Color(0xFF3E7D4A), sky.mid, .35f)
            repeat(4) { j -> val a = (if (base.x < w / 2) 0f else PI.toFloat()) + (r.nextFloat() - .5f) * 1.4f; val l = u * (.9f + r.nextFloat() * 1.1f)
                val p = Path().apply { moveTo(base.x, base.y); quadraticTo(base.x + cos(a) * l * .5f + sin(a) * u * .3f, base.y + sin(a) * l * .5f, base.x + cos(a) * l, base.y + sin(a) * l) }
                drawPath(p, col.copy(alpha = .55f), style = Stroke(u * (.07f - j * .01f), cap = StrokeCap.Round)) }
        }
        // The edge is shallow and shaded by the stones.
        drawPath(pond, Color.Black.copy(alpha = .22f), style = Stroke(u * 1.0f))
        drawPath(pond, Color.Black.copy(alpha = .18f), style = Stroke(u * .45f))
    }
    // Stones along the edge, each rounded and lit from the upper left.
    val stones = koiPondStones(w, h, u)
    for ((c, s, k) in stones) drawOval(Color.Black.copy(alpha = .28f), c - Offset(s * .95f, s * .62f) + Offset(s * .18f, s * .22f), Size(s * 1.95f, s * 1.32f))
    for ((c, s, k) in stones) {
        val tone = lerp(sky.stone, if (k % 3 == 0) Color(0xFF8C826F) else Color(0xFF9DA0A0), .3f)
        drawOval(SafeBrush.radialGradient(listOf(lerp(tone, Color.White, .35f * sky.light), tone, lerp(tone, Color.Black, .35f)), c - Offset(s * .35f, s * .38f), s * 1.4f), c - Offset(s * .95f, s * .62f), Size(s * 1.9f, s * 1.24f))
        if (k % 4 == 1) drawOval(Color(0xFF5E8A3E).copy(alpha = if (night) .35f else .55f), c - Offset(s * .55f, s * .5f), Size(s * .9f, s * .45f))
        drawOval(Color.White.copy(alpha = .18f * sky.light), c - Offset(s * .55f, s * .48f), Size(s * .7f, s * .28f))
    }
}

/** The water's outline: a rounded oblong a little inside the board. */
private fun koiPondPath(w: Float, h: Float, u: Float): Path {
    val rim = KoiPondWorld.RIM * u
    return Path().apply { addRoundRect(RoundRect(rim, rim, w - rim, h - rim, CornerRadius(u * 1.9f))) }
}

/** Stones round the pond: place, size and a number for their look. Always the same for the same size. */
private fun koiPondStones(w: Float, h: Float, u: Float): List<Triple<Offset, Float, Int>> {
    val r = Random(7); val out = ArrayList<Triple<Offset, Float, Int>>(); val rim = KoiPondWorld.RIM * u; val cr = u * 1.9f
    val per = 2 * (w + h - 4 * rim); var d = 0f; var k = 0
    while (d < per) {
        val s = u * (.42f + r.nextFloat() * .3f)
        // Walk round the rounded oblong.
        val inner = Rect(rim, rim, w - rim, h - rim); val p = koiPondEdgePoint(inner, cr, d)
        out += Triple(p + Offset((r.nextFloat() - .5f) * u * .2f, (r.nextFloat() - .5f) * u * .2f), s, k++)
        d += s * 1.35f
    }
    return out
}

private fun koiPondEdgePoint(b: Rect, cr: Float, d0: Float): Offset {
    val sw = b.width - 2 * cr; val sh = b.height - 2 * cr; val arc = cr * PI.toFloat() / 2f
    val legs = floatArrayOf(sw, arc, sh, arc, sw, arc, sh, arc); var d = d0 % legs.sum()
    for (i in 0 until 8) {
        if (d <= legs[i]) {
            val t = if (legs[i] > 0f) d / legs[i] else 0f
            return when (i) {
                0 -> Offset(b.left + cr + sw * t, b.top)
                1 -> { val a = -PI.toFloat() / 2 + t * PI.toFloat() / 2; Offset(b.right - cr + cos(a) * cr, b.top + cr + sin(a) * cr) }
                2 -> Offset(b.right, b.top + cr + sh * t)
                3 -> { val a = t * PI.toFloat() / 2; Offset(b.right - cr + cos(a) * cr, b.bottom - cr + sin(a) * cr) }
                4 -> Offset(b.right - cr - sw * t, b.bottom)
                5 -> { val a = PI.toFloat() / 2 + t * PI.toFloat() / 2; Offset(b.left + cr + cos(a) * cr, b.bottom - cr + sin(a) * cr) }
                6 -> Offset(b.left, b.bottom - cr - sh * t)
                else -> { val a = PI.toFloat() + t * PI.toFloat() / 2; Offset(b.left + cr + cos(a) * cr, b.top + cr + sin(a) * cr) }
            }
        }
        d -= legs[i]
    }
    return Offset(b.left, b.top)
}

/** Things above the water at the edges: a cherry branch over the top left, a stone lantern and reeds. */
private fun DrawScope.drawKoiPondFront(u: Float, sky: KoiPondSky, night: Boolean) {
    val w = size.width; val h = size.height
    // The branch's shadow lies on the water first.
    val branch = Path().apply { moveTo(-u * .5f, u * 1.4f); cubicTo(u * 1.6f, u * 1.0f, u * 2.6f, u * 2.4f, u * 4.6f, u * 1.9f); cubicTo(u * 5.4f, u * 1.7f, u * 5.9f, u * 1.2f, u * 6.6f, u * 1.35f) }
    val twig = Path().apply { moveTo(u * 2.2f, u * 1.55f); cubicTo(u * 2.6f, u * .6f, u * 3.3f, u * .4f, u * 3.9f, u * .1f) }
    val twig2 = Path().apply { moveTo(u * 3.6f, u * 2.15f); cubicTo(u * 3.9f, u * 3.0f, u * 4.4f, u * 3.3f, u * 4.9f, u * 3.5f) }
    translate(u * .7f, u * 1.0f) { for (p in listOf(branch, twig, twig2)) drawPath(p, sky.shade.copy(alpha = .22f), style = Stroke(u * .34f, cap = StrokeCap.Round)) }
    val bark = if (night) Color(0xFF2A1E22) else Color(0xFF4A2F28)
    drawPath(branch, bark, style = Stroke(u * .36f, cap = StrokeCap.Round)); drawPath(twig, bark, style = Stroke(u * .2f, cap = StrokeCap.Round)); drawPath(twig2, bark, style = Stroke(u * .18f, cap = StrokeCap.Round))
    drawPath(branch, Color.White.copy(alpha = .12f * sky.light), style = Stroke(u * .08f, cap = StrokeCap.Round))
    val r = Random(17)
    val blossomSpots = listOf(Offset(1.2f, 1.1f), Offset(2.2f, 1.6f), Offset(3.0f, 2.1f), Offset(3.9f, 2.0f), Offset(4.7f, 1.75f), Offset(5.6f, 1.3f), Offset(6.3f, 1.4f),
        Offset(2.6f, .8f), Offset(3.3f, .4f), Offset(3.9f, .2f), Offset(4.1f, 3.0f), Offset(4.7f, 3.4f), Offset(1.7f, 1.4f), Offset(5.1f, 1.5f))
    for (s in blossomSpots) repeat(3) { j ->
        val c = Offset(s.x * u + (r.nextFloat() - .5f) * u * .6f, s.y * u + (r.nextFloat() - .5f) * u * .6f); val fr = u * (.2f + r.nextFloat() * .1f)
        drawKoiBlossom(c, fr, r.nextFloat() * 72f, night, j == 0 && r.nextBoolean())
    }
    // A stone lantern on the bank at the bottom right.
    val lx = w - u * .95f; val ly = h - u * 1.15f; val st = lerp(sky.stone, Color(0xFF8A8478), .3f)
    drawOval(Color.Black.copy(alpha = .3f), Offset(lx - u * .55f, ly + u * .25f), Size(u * 1.5f, u * .6f))
    drawRoundRect(lerp(st, Color.Black, .2f), Offset(lx - u * .16f, ly - u * .2f), Size(u * .32f, u * .6f), CornerRadius(u * .05f))
    drawRoundRect(Brush.verticalGradient(listOf(lerp(st, Color.White, .2f), st), ly - u * 1.05f, ly - u * .2f), Offset(lx - u * .42f, ly - u * 1.0f), Size(u * .84f, u * .78f), CornerRadius(u * .1f))
    drawRoundRect(if (night) Color(0xFFFFD27A) else Color(0xFF4F4A42), Offset(lx - u * .22f, ly - u * .86f), Size(u * .44f, u * .42f), CornerRadius(u * .05f))
    val roof = Path().apply { moveTo(lx - u * .75f, ly - u * .95f); quadraticTo(lx, ly - u * 1.55f, lx + u * .75f, ly - u * .95f); lineTo(lx + u * .55f, ly - u * 1.05f); quadraticTo(lx, ly - u * 1.45f, lx - u * .55f, ly - u * 1.05f); close() }
    drawPath(roof, Brush.verticalGradient(listOf(lerp(st, Color.White, .25f), lerp(st, Color.Black, .25f)), ly - u * 1.5f, ly - u * .95f))
    drawCircle(lerp(st, Color.White, .2f), u * .13f, Offset(lx, ly - u * 1.42f))
    // Reeds at the bottom left corner.
    for (k in 0..8) { val bx = u * (.25f + k * .16f); val top = h - u * (1.5f + abs(sin(k * 2.3f)) * 1.1f); val lean = u * (.3f - k * .07f)
        drawLine(if (night) Color(0xFF2C4A3A) else Color(0xFF4E8B48), Offset(bx, h + u * .1f), Offset(bx + lean, top), u * .1f, StrokeCap.Round)
        if (k % 3 == 1) drawRoundRect(if (night) Color(0xFF3B2A24) else Color(0xFF6B4228), Offset(bx + lean * .92f - u * .07f, top + u * .05f), Size(u * .14f, u * .5f), CornerRadius(u * .07f)) }
}

private fun DrawScope.drawKoiBlossom(c: Offset, r: Float, turn: Float, night: Boolean, bud: Boolean) {
    val petal = if (night) Color(0xFFB98AA6) else Color(0xFFFFC2D6); val deep = if (night) Color(0xFF8A5A7A) else Color(0xFFF08DB0)
    if (bud) { drawCircle(deep, r * .5f, c); drawCircle(Color.White.copy(alpha = .4f), r * .18f, c - Offset(r * .15f, r * .15f)); return }
    rotate(turn, c) {
        for (k in 0 until 5) { val a = k * 72f * PI.toFloat() / 180f; val p = c + Offset(cos(a), sin(a)) * r * .55f
            drawCircle(SafeBrush.radialGradient(listOf(Color.White, petal, deep), c, r * 1.1f), r * .5f, p) }
    }
    drawCircle(Color(0xFFFFE08A), r * .22f, c); drawCircle(Color(0xFFE0803A), r * .1f, c)
}

/** One koi: soft shadow on the bed, the body bending along its spine, fins, patches and a gleam along the back. */
private fun DrawScope.drawKoiFishBody(f: KoiFish, u: Float, sky: KoiPondSky, water: Color, path: Path, shadowOnly: Boolean) {
    val n = KoiPondWorld.SPINE; val s = f.spine
    val k = 1f - f.depth * .12f
    // Build the outline from both sides of the spine.
    val lx = FloatArray(n); val ly = FloatArray(n); val rx = FloatArray(n); val ry = FloatArray(n)
    for (i in 0 until n) {
        val a = if (i == 0) 0 else i - 1; val b = if (i == 0) 1 else i
        var dx = s[a * 2] - s[b * 2]; var dy = s[a * 2 + 1] - s[b * 2 + 1]; val d = hypot(dx, dy).coerceAtLeast(1e-4f); dx /= d; dy /= d
        val wdt = KoiWidths[i] * f.length * (1f + .25f * f.gulp * (if (i < 2) 1f else 0f))
        lx[i] = (s[i * 2] - dy * wdt) * u; ly[i] = (s[i * 2 + 1] + dx * wdt) * u; rx[i] = (s[i * 2] + dy * wdt) * u; ry[i] = (s[i * 2 + 1] - dx * wdt) * u
    }
    val hx = s[0] * u; val hy = s[1] * u; var fx = s[0] - s[2]; var fy = s[1] - s[3]; val fd = hypot(fx, fy).coerceAtLeast(1e-4f); fx /= fd; fy /= fd
    path.rewind(); path.moveTo(hx + fx * KoiWidths[0] * f.length * u * 1.1f, hy + fy * KoiWidths[0] * f.length * u * 1.1f)
    path.quadraticTo(lx[0] + fx * KoiWidths[0] * f.length * u * .6f, ly[0] + fy * KoiWidths[0] * f.length * u * .6f, lx[0], ly[0])
    for (i in 1 until n) path.quadraticTo(lx[i - 1], ly[i - 1], (lx[i - 1] + lx[i]) / 2, (ly[i - 1] + ly[i]) / 2)
    path.lineTo(lx[n - 1], ly[n - 1]); path.lineTo(rx[n - 1], ry[n - 1])
    for (i in n - 1 downTo 1) path.quadraticTo(rx[i], ry[i], (rx[i - 1] + rx[i]) / 2, (ry[i - 1] + ry[i]) / 2)
    path.lineTo(rx[0], ry[0]); path.quadraticTo(rx[0] + fx * KoiWidths[0] * f.length * u * .6f, ry[0] + fy * KoiWidths[0] * f.length * u * .6f, hx + fx * KoiWidths[0] * f.length * u * 1.1f, hy + fy * KoiWidths[0] * f.length * u * 1.1f)
    path.close()
    val mid = Offset(s[8] * u, s[9] * u)
    // Tail fin: two soft lobes that swing with the beat.
    var tx = s[(n - 1) * 2] - s[(n - 2) * 2]; var ty = s[(n - 1) * 2 + 1] - s[(n - 2) * 2 + 1]; val td = hypot(tx, ty).coerceAtLeast(1e-4f); tx /= td; ty /= td
    val tail = Offset(s[(n - 1) * 2] * u, s[(n - 1) * 2 + 1] * u); val swish = sin(f.phase - 6.2f) * .35f; val tl = f.length * .3f * u
    fun lobe(side: Float): Path { val a = atan2(ty, tx) + side * .55f + swish; val b = atan2(ty, tx) + side * .12f + swish
        return Path().apply { moveTo(tail.x - tx * u * .1f, tail.y - ty * u * .1f); quadraticTo(tail.x + cos(a) * tl * .7f, tail.y + sin(a) * tl * .7f, tail.x + cos(a) * tl, tail.y + sin(a) * tl)
            quadraticTo(tail.x + cos(b) * tl * .75f, tail.y + sin(b) * tl * .75f, tail.x + cos(b) * tl * .55f, tail.y + sin(b) * tl * .55f); close() } }
    val look = KoiLooks[f.kind % KoiLooks.size]
    if (shadowOnly) {
        val off = Offset(u * (.16f + (1f - f.depth) * .5f), u * (.22f + (1f - f.depth) * .6f))
        translate(off.x, off.y) { scale(k, k, mid) { drawPath(path, sky.shade, alpha = .20f + f.depth * .14f); drawPath(lobe(1f), sky.shade, alpha = .12f); drawPath(lobe(-1f), sky.shade, alpha = .12f) } }
        return
    }
    scale(k, k, mid) {
        // Pectoral fins under the body edge.
        val p2 = Offset(s[4] * u, s[5] * u); val flap = sin(f.phase * .5f) * 18f; val fa = atan2(fy, fx) * 180f / PI.toFloat()
        for (side in listOf(-1f, 1f)) {
            val edge = Offset(if (side < 0) lx[2] else rx[2], if (side < 0) ly[2] else ry[2]); val c = edge + (edge - p2) * .35f
            rotate(fa + 180f + side * (40f + flap), c) { drawOval(lerp(look.base, Color.White, .35f), Offset(c.x - f.length * u * .11f, c.y - f.length * u * .05f), Size(f.length * u * .22f, f.length * u * .1f), alpha = .55f) }
        }
        for (side in listOf(1f, -1f)) { val lp = lobe(side); drawPath(lp, lerp(look.base, Color.White, .25f), alpha = .6f); drawPath(lp, lerp(look.base, Color.Black, .2f), alpha = .4f, style = Stroke(u * .025f)) }
        // Body: base colour with a lighter back and darker flanks, then patches clipped to it.
        if (look.metal) drawPath(path, Brush.linearGradient(listOf(Color(0xFFFFE9A6), look.base, look.belly, Color(0xFFFFD86A)), Offset(lx[1], ly[1]), Offset(rx[6], ry[6])))
        else drawPath(path, look.base)
        clipPath(path) {
            val r = Random(f.kind * 97 + (f.length * 100).toInt())
            for ((pi, pc) in look.patches.withIndex()) repeat(if (pi == 0) 3 else 4) {
                val i = 1 + r.nextInt(n - 3); val side = (r.nextFloat() - .5f) * 1.4f; val px = s[i * 2]; val py = s[i * 2 + 1]
                val wdt = KoiWidths[i] * f.length; val c = Offset((px + (lx[i] / u - px) * side * .6f) * u, (py + (ly[i] / u - py) * side * .6f) * u)
                val rr = wdt * u * (if (pi == 0) 1.2f + r.nextFloat() * .6f else .35f + r.nextFloat() * .3f)
                drawOval(pc, c - Offset(rr, rr * .85f), Size(rr * 2f, rr * 1.7f))
            }
            if (f.kind == 0 || f.kind == 2) drawCircle(look.patches[0], KoiWidths[1] * f.length * u * 1.05f, Offset(s[2] * u, s[3] * u))
            // Round body: shade the flanks, light the back.
            for (i in 0 until n - 1) { val a = Offset(lx[i], ly[i]); val b = Offset(rx[i], ry[i])
                drawLine(Brush.linearGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent, Color.White.copy(alpha = .10f), Color.Transparent, Color.Black.copy(alpha = .28f)), a, b), a, b, (f.length / (n - 1)) * u * 1.15f) }
        }
        // A gleam along the back and the dorsal ridge.
        val back = Path().apply { moveTo(s[2] * u, s[3] * u); for (i in 3..6) lineTo(s[i * 2] * u, s[i * 2 + 1] * u) }
        drawPath(back, Color.White, alpha = if (look.metal) .34f else .16f, style = Stroke(f.length * u * .05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Eyes on both sides of the head.
        for ((ex, ey) in listOf(lx[1] to ly[1], rx[1] to ry[1])) { val e = Offset(s[2] * u + (ex - s[2] * u) * .72f, s[3] * u + (ey - s[3] * u) * .72f); drawCircle(Color(0xFF1B1414), f.length * u * .022f, e); drawCircle(Color.White, f.length * u * .008f, e - Offset(f.length * u * .006f, f.length * u * .006f)) }
        // Under water things lose a little colour to the water above them.
        drawPath(path, water, alpha = (.08f + f.depth * .42f + sky.fishDim).coerceAtMost(.82f))
    }
}

/** A round leaf with its notch, veins and bright rim; some carry a water lily. */
private fun DrawScope.drawKoiPad(p: KoiPad, u: Float, sky: KoiPondSky, time: Float) {
    val c = Offset(p.x * u, p.y * u); val r = p.r * u * (1f + p.bob * .05f)
    drawCircle(sky.shade, r * 1.02f, c + Offset(u * .16f, u * .2f), alpha = .28f)
    val notch = p.turn + sin(time * .3f + p.ax * 10f) * 4f
    val leaf = Path().apply { moveTo(c.x, c.y); arcTo(Rect(c, r), notch + 14f, 332f, false); close() }
    val green = lerp(Color(0xFF4E9A3F), Color(0xFF223A35), 1f - sky.light)
    drawPath(leaf, SafeBrush.radialGradient(listOf(lerp(green, Color(0xFFC8E87A), .35f * sky.light), green, lerp(green, Color.Black, .25f)), c - Offset(r * .3f, r * .35f), r * 1.3f))
    for (k in 0 until 9) { val a = (notch + 30f + k * 37f) * PI.toFloat() / 180f; drawLine(lerp(green, Color.White, .3f), c, c + Offset(cos(a), sin(a)) * r * .88f, u * .025f, alpha = .45f) }
    drawPath(leaf, lerp(green, Color.Black, .35f), style = Stroke(u * .04f), alpha = .6f)
    drawArc(Color.White.copy(alpha = .3f * sky.light), 190f, 70f, false, c - Offset(r * .86f, r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(u * .05f, cap = StrokeCap.Round))
    if (p.flower > 0) drawKoiLily(c + Offset(r * .15f, -r * .1f), r * .55f, if (p.flower == 1) Color(0xFFFDF6F2) else Color(0xFFF7B6CB), sky.light)
}

private fun DrawScope.drawKoiLily(c: Offset, r: Float, petal: Color, light: Float) {
    val tint = lerp(petal, Color(0xFF34305A), (1f - light) * .5f)
    for (ring in 0..1) { val n = if (ring == 0) 8 else 6; val rr = r * (if (ring == 0) 1f else .68f)
        for (k in 0 until n) { val a = (k * 360f / n + ring * 22f) * PI.toFloat() / 180f; val tip = c + Offset(cos(a), sin(a)) * rr
            val side = Offset(-sin(a), cos(a)) * rr * .28f
            val pp = Path().apply { moveTo(c.x, c.y); quadraticTo(c.x + (tip.x - c.x) * .5f + side.x, c.y + (tip.y - c.y) * .5f + side.y, tip.x, tip.y); quadraticTo(c.x + (tip.x - c.x) * .5f - side.x, c.y + (tip.y - c.y) * .5f - side.y, c.x, c.y) }
            drawPath(pp, Brush.linearGradient(listOf(lerp(tint, Color.White, .4f), tint, lerp(tint, Color(0xFFE07A9A), .3f)), c, tip))
            drawPath(pp, lerp(tint, Color.Black, .2f), alpha = .3f, style = Stroke(r * .03f)) } }
    drawCircle(Color(0xFFFFD34E), r * .2f, c); drawCircle(Color(0xFFF2A02E), r * .1f, c)
}

/** A floating paper lantern on a little wooden raft: dim paper until a ring reaches it, then a warm glow. */
private fun DrawScope.drawKoiLantern(c: Offset, u: Float, lit: Float, sky: KoiPondSky, flicker: Float, bob: Float) {
    val s = u * (1f + bob * .04f)
    if (lit > 0f) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFC765).copy(alpha = .55f * lit * (1.2f - sky.light * .5f)), Color(0x00FFC765)), c, s * 2.6f), s * 2.6f, c)
    drawRoundRect(sky.shade.copy(alpha = .32f), c + Offset(-s * .45f + u * .15f, -s * .3f + u * .2f), Size(s * .9f, s * .8f), CornerRadius(s * .12f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8A5A34), Color(0xFF5A3820)), c.y - s * .1f, c.y + s * .45f), c + Offset(-s * .5f, -s * .1f), Size(s, s * .55f), CornerRadius(s * .1f))
    drawLine(Color.White.copy(alpha = .2f), c + Offset(-s * .4f, -s * .03f), c + Offset(s * .4f, -s * .03f), s * .05f)
    val paperOff = lerp(Color(0xFFBFB49C), Color(0xFF5E5A66), (1f - sky.light).coerceIn(0f, 1f) * .6f); val paperOn = Color(0xFFFFE09A)
    val body = Rect(c.x - s * .32f, c.y - s * .78f, c.x + s * .32f, c.y + s * .05f)
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(lerp(paperOff, paperOn, lit), Color.Black, .12f), lerp(paperOff, Color.White, .3f).let { lerp(it, Color(0xFFFFF4C8), lit) }, lerp(paperOff, paperOn, lit)), body.left, body.right), body.topLeft, body.size, CornerRadius(s * .06f))
    if (lit > 0f) drawRoundRect(SafeBrush.radialGradient(listOf(Color(0xFFFFF7D6).copy(alpha = .9f * lit * flicker), Color(0x00FFB040)), body.center, s * .5f), body.topLeft, body.size, CornerRadius(s * .06f))
    for (k in 1..2) drawLine(Color(0xFF6B4A2C).copy(alpha = .55f), Offset(body.left, body.top + body.height * k / 3f), Offset(body.right, body.top + body.height * k / 3f), s * .03f)
    drawLine(Color(0xFF6B4A2C).copy(alpha = .55f), Offset(body.center.x, body.top), Offset(body.center.x, body.bottom), s * .03f)
    val roof = Path().apply { moveTo(c.x - s * .5f, body.top + s * .02f); lineTo(c.x - s * .26f, body.top - s * .22f); lineTo(c.x + s * .26f, body.top - s * .22f); lineTo(c.x + s * .5f, body.top + s * .02f); close() }
    drawPath(roof, Brush.verticalGradient(listOf(Color(0xFF4A3426), Color(0xFF2A1C14)), body.top - s * .22f, body.top))
    drawCircle(Color(0xFF2A1C14), s * .07f, Offset(c.x, body.top - s * .26f))
}

/** A lotus bud on its pad: shut, half open after one ring, a full flower after two. */
private fun DrawScope.drawKoiLotus(c: Offset, u: Float, open: Float, sky: KoiPondSky, bob: Float, time: Float) {
    val s = u * (1f + bob * .05f)
    drawCircle(sky.shade, s * .78f, c + Offset(u * .14f, u * .18f), alpha = .25f)
    val green = lerp(Color(0xFF4E9A3F), Color(0xFF223A35), 1f - sky.light)
    val leaf = Path().apply { moveTo(c.x, c.y); arcTo(Rect(c, s * .78f), 62f, 330f, false); close() }
    drawCircle(sky.shade, s * .8f, c + Offset(u * .14f, u * .18f), alpha = .26f)
    drawPath(leaf, SafeBrush.radialGradient(listOf(lerp(green, Color(0xFFC8E87A), .35f * sky.light), green, lerp(green, Color.Black, .25f)), c - Offset(s * .22f, s * .25f), s * 1.05f))
    for (k in 0 until 8) { val a = (92f + k * 40f) * PI.toFloat() / 180f; drawLine(lerp(green, Color.White, .3f), c, c + Offset(cos(a), sin(a)) * s * .7f, u * .022f, alpha = .4f) }
    drawPath(leaf, lerp(green, Color.Black, .35f), style = Stroke(u * .035f), alpha = .6f)
    if (open > .5f) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFB3CF).copy(alpha = .45f * (open - .5f) * 2f), Color(0x00FFB3CF)), c, s * 1.8f), s * 1.8f, c)
    val pink = lerp(Color(0xFFF58CB0), Color(0xFF6A4A78), (1f - sky.light) * .45f); val pale = lerp(Color(0xFFFFE3EC), Color(0xFF8A7AA0), (1f - sky.light) * .4f)
    val petals = 5 + (open * 6).toInt().coerceAtMost(6); val spread = .25f + open * .75f
    for (ring in 0..1) {
        val n = if (ring == 0) petals else (petals - 2).coerceAtLeast(3); val len = s * (if (ring == 0) .62f else .46f) * (.75f + .25f * open)
        for (k in 0 until n) {
            val a0 = -PI.toFloat() / 2 + (k - (n - 1) / 2f) * (2.2f * spread / n) * (if (ring == 0) 1f else .8f) + ring * .2f
            val a = if (open >= 1.9f) k * 2 * PI.toFloat() / n + ring * .4f + sin(time * .5f) * .02f else a0
            val tip = c + Offset(cos(a), sin(a)) * len; val side = Offset(-sin(a), cos(a)) * len * .32f
            val pp = Path().apply { moveTo(c.x, c.y); quadraticTo(c.x + (tip.x - c.x) * .55f + side.x, c.y + (tip.y - c.y) * .55f + side.y, tip.x, tip.y); quadraticTo(c.x + (tip.x - c.x) * .55f - side.x, c.y + (tip.y - c.y) * .55f - side.y, c.x, c.y) }
            drawPath(pp, Brush.linearGradient(listOf(pale, pink), c, tip)); drawPath(pp, lerp(pink, Color.Black, .25f), alpha = .3f, style = Stroke(s * .025f))
        }
    }
    if (open >= 1.9f) { drawCircle(Color(0xFFFFD84E), s * .16f, c); for (k in 0 until 6) { val a = k * 1.05f; drawCircle(Color(0xFFB98A20), s * .025f, c + Offset(cos(a), sin(a)) * s * .08f) } }
}

/** The light of the sky on the water: a sheen by day, a warm glow at dusk, the moon at night. Lies over the fish. */
private fun DrawScope.drawKoiPondSurface(world: KoiPondWorld, u: Float, sky: KoiPondSky, night: Boolean, dusk: Boolean) {
    val w = size.width; val h = size.height
    drawRect(Brush.linearGradient(listOf(sky.sheenTop.copy(alpha = sky.sheen), sky.sheenLow.copy(alpha = sky.sheen * .35f), Color.Transparent), Offset(0f, 0f), Offset(w * .8f, h)))
    if (night || dusk) {
        val mc = Offset(w * .7f, h * .22f); val mr = u * (if (night) .7f else 1.1f); val col = if (night) Color(0xFFF2F0DC) else Color(0xFFFFC27A)
        drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .28f), Color.Transparent), mc, mr * 3.5f), mr * 3.5f, mc)
        // The moon or the low sun broken into strips by the ripples.
        drawCircle(col.copy(alpha = .16f), mr * .95f, mc)
        for (j in -6..6) { val fr = j / 7f; val y = mc.y + j * mr * .27f; val wob = world.heightAt(mc.x / u, y / u) * u * 1.4f + sin(j * 2.3f + world.time * .9f) * mr * .16f
            val half = mr * (1f - fr * fr) * (.75f + .3f * sin(world.time * 1.1f + j * 1.7f))
            drawRoundRect(col.copy(alpha = .40f * (1f - fr * fr)), Offset(mc.x - half + wob, y - mr * .045f), Size(half * 2, mr * .09f), CornerRadius(mr * .045f)) }
    } else {
        // Glints of sun that twinkle where the water moves.
        val gc = Offset(w * .3f, h * .2f)
        for (k in 0 until 14) { val a = k * 2.39f; val d = u * (.3f + (k % 5) * .35f); val p = gc + Offset(cos(a) * d * 1.6f, sin(a) * d)
            val sp = (abs(world.heightAt(p.x / u, p.y / u)) * 3f + .35f + .3f * sin(world.time * 2.2f + k)).coerceIn(0f, 1f)
            drawCircle(Color.White.copy(alpha = .55f * sp), u * (.05f + .03f * sp), p) }
    }
}

/** The rings themselves: a bright crest lit from the upper left and a soft shade behind it, two or three to a ring. */
private fun DrawScope.drawKoiRipples(world: KoiPondWorld, u: Float, sky: KoiPondSky) {
    for (r in world.ripples) {
        val a = r.power * exp(-r.age * .55f); if (a < .025f) continue
        val front = KoiPondWorld.SPEED * r.age; val c = Offset(r.x * u, r.y * u); val fadeIn = (r.age * 7f).coerceAtMost(1f)
        for (k in 0..2) {
            val rr = front - k * KoiPondWorld.WAVE * .9f; if (rr <= .04f) continue
            val ak = a * (1f - k * .33f) * fadeIn / kotlin.math.sqrt(1f + rr * .35f); val sw = u * (.06f + .045f * r.age) * (1f + .4f * r.power)
            val box = Offset(rr * u, rr * u)
            drawCircle(sky.shade, rr * u + KoiPondWorld.WAVE * u * .3f, c + Offset(u * .04f, u * .06f), alpha = (ak * .34f).coerceAtMost(.32f), style = Stroke(sw * 1.4f))
            drawCircle(Brush.linearGradient(listOf(Color.White.copy(alpha = (ak * .95f).coerceAtMost(.85f)), Color.White.copy(alpha = (ak * .25f).coerceAtMost(.3f))), c - box, c + box), rr * u, c - Offset(u * .02f, u * .03f), style = Stroke(sw))
        }
        if (r.age < .22f && r.power > .3f) { val k = r.age / .22f; drawCircle(Color.White.copy(alpha = (1f - k) * .45f * r.power), u * (.12f + k * .35f), c) }
    }
}

/** Everything of one moment of the pond, from the bed up to the fireflies. [back] and [front] are the cached still parts. */
private fun DrawScope.drawKoiPondScene(world: KoiPondWorld, targets: List<KoiPondTarget>, glow: FloatArray, skyIndex: Int, back: ImageBitmap?, front: ImageBitmap?, path: Path, finger: Offset?) {
    val u = size.width / world.w; val sky = KoiPondSkies[skyIndex]; val night = skyIndex == 2; val dusk = skyIndex == 1; val t = world.time
    if (back != null) drawImage(back) else drawKoiPondBack(u, sky, night)
    val pond = koiPondPath(size.width, size.height, u)
    clipPath(pond) {
        if (!night) for (k in 0 until 12) { val x = (sin(t * .11f + k * 1.7f) * .5f + .5f) * size.width; val y = (cos(t * .07f + k * 2.3f) * .5f + .5f) * size.height; val rr = u * (1.2f + (k % 3) * .5f)
            drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .09f * sky.light), Color.Transparent), Offset(x, y), rr), rr, Offset(x, y)) }
        val water = lerp(sky.mid, sky.deep, .4f)
        for (f in world.koi) drawKoiFishBody(f, u, sky, water, path, true)
        for (f in world.koi.sortedByDescending { it.depth }) drawKoiFishBody(f, u, sky, water, path, false)
        drawKoiPondSurface(world, u, sky, night, dusk)
        drawKoiRipples(world, u, sky)
        for (p in world.pellets) { val c = Offset(p.x * u, p.y * u); val s = u * .1f
            drawCircle(sky.shade, s, c + Offset(u * .05f, u * .07f), alpha = .3f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFE8B070), Color(0xFF9A5A26)), c - Offset(s * .3f, s * .3f), s * 1.2f), s, c); drawCircle(Color.White, s * .3f, c - Offset(s * .35f, s * .35f), alpha = .5f) }
        for (p in world.petals) if (p.z <= 0f) drawKoiPetal(Offset(p.x * u, p.y * u), u * .2f, p.turn, p.tint, sky, true, (1f - (p.age - 28f) / 6f).coerceIn(0f, 1f))
        for (p in world.pads) drawKoiPad(p, u, sky, t)
        for ((i, tg) in targets.withIndex()) {
            val c = Offset(tg.x * size.width, tg.y * size.height); val bob = world.heightAt(c.x / u, c.y / u)
            val wobble = Offset(0f, bob * u * .15f)
            if (tg.lotus) drawKoiLotus(c + wobble, u, glow.getOrElse(i) { tg.stage.toFloat() }, sky, bob, t)
            else drawKoiLantern(c + wobble, u, glow.getOrElse(i) { if (tg.woken) 1f else 0f }, sky, .85f + .15f * sin(t * 9f + i * 2f) * sin(t * 5.3f + i), bob)
        }
        for (d in world.spray) { val c = Offset(d.x * u, d.y * u); drawCircle(sky.shade, u * .05f, c + Offset(d.z * u * .4f, d.z * u * .6f), alpha = .25f); drawCircle(Color.White, u * .055f, c - Offset(0f, d.z * u * .2f), alpha = .8f) }
        if (finger != null) { drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), finger, u * 1.4f), u * 1.4f, finger); drawCircle(Color.White.copy(alpha = .5f), u * .38f, finger, style = Stroke(u * .05f)) }
    }
    for (p in world.petals) if (p.z > 0f) {
        val c = Offset(p.x * u, p.y * u); drawKoiPetal(c + Offset(p.z * u * 1.1f, p.z * u * 1.6f), u * .2f, p.turn, p.tint, sky, false, .22f)
        drawKoiPetal(c, u * (.2f + p.z * .12f), p.turn, p.tint, sky, false, 1f)
    }
    if (world.rain) { val r = Random(3); for (k in 0 until 46) { val x0 = r.nextFloat(); val sp = .8f + r.nextFloat() * .5f; val ph = ((t * sp * 1.6f + r.nextFloat()) % 1f)
        val p = Offset((x0 + ph * .08f) * size.width, ph * size.height * 1.1f - size.height * .05f); drawLine(Color.White.copy(alpha = .28f), p, p + Offset(u * .25f, u * .9f), u * .035f, StrokeCap.Round) } }
    if (front != null) drawImage(front) else drawKoiPondFront(u, sky, night)
    if (night || dusk) {
        val lc = Offset(size.width - u * .95f, size.height - u * 1.8f)
        if (night) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFC861).copy(alpha = .45f + .08f * sin(t * 7f)), Color.Transparent), lc, u * 2.2f), u * 2.2f, lc)
        val many = if (night) world.flies.size else 5
        for (k in 0 until many) { val f = world.flies[k]; val c = Offset(f.x * u, f.y * u); val a = f.glow
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xCCF4FF9A).copy(alpha = .8f * a), Color.Transparent), c, u * .55f), u * .55f, c)
            drawCircle(Color(0xFFFBFFD0), u * .06f, c, alpha = .4f + .6f * a) }
    }
}

private fun DrawScope.drawKoiPetal(c: Offset, r: Float, turn: Float, tint: Int, sky: KoiPondSky, floating: Boolean, alpha: Float) {
    if (alpha <= .01f) return
    val col = lerp(listOf(Color(0xFFFFC7D9), Color(0xFFFFDCE6), Color(0xFFF7A9C4))[tint % 3], Color(0xFF3A3360), (1f - sky.light) * .45f)
    rotate(turn, c) {
        if (floating) drawOval(sky.shade, Offset(c.x - r * .5f + r * .2f, c.y - r + r * .25f), Size(r, r * 2f), alpha = .25f * alpha)
        val p = Path().apply { moveTo(c.x, c.y + r); cubicTo(c.x - r * .9f, c.y + r * .2f, c.x - r * .5f, c.y - r * .9f, c.x - r * .12f, c.y - r); lineTo(c.x, c.y - r * .72f); lineTo(c.x + r * .12f, c.y - r); cubicTo(c.x + r * .5f, c.y - r * .9f, c.x + r * .9f, c.y + r * .2f, c.x, c.y + r); close() }
        drawPath(p, Brush.verticalGradient(listOf(lerp(col, Color.White, .4f), col), c.y - r, c.y + r), alpha = alpha)
        drawLine(lerp(col, Color(0xFFD0587E), .5f), Offset(c.x, c.y + r * .8f), Offset(c.x, c.y - r * .3f), r * .08f, alpha = alpha * .5f)
    }
}

// ==================== SCREEN ====================

@Composable
internal fun KoiPondGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { KoiPondBoard(game, state, store, endless) }
}

/** The light of a target as it wakes, eased: lanterns 0..1, lotus 0..2. */
private class KoiPondGlows { var values = FloatArray(0) }

@Composable
private fun KoiPondBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<KoiPondState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !KoiPond.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: KoiPond.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    val skyIndex = KoiPond.skyOf(now, dark)
    val world = remember(session) { KoiPondWorld(KoiPondWorld.SHORT, KoiPondWorld.SHORT / .72f, now.koi, now.seed) }
    val clock = rememberWorldClock(session); val sparks = remember(session) { Sparks() }; val voice = remember(session) { CalmVoice(store, 60_000_000L) }
    val glows = remember(session) { KoiPondGlows() }; val vr = remember(session) { Random(now.seed) }
    var finger by remember(session) { mutableStateOf<Offset?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var unit by remember { mutableStateOf(1f) }
    fun shout(s: String) { scope.launch { cheer = s; delay(1400); if (cheer == s) cheer = null } }

    world.rain = now.rain; world.targets = now.targets; world.gatherTask = now.task == 2 && !finished; world.petalsFall = skyIndex != 2
    if (world.koi.size != now.koi) world.setKoi(now.koi)
    if (glows.values.size != now.targets.size) glows.values = FloatArray(now.targets.size) { now.targets[it].stage.toFloat() }

    // The pond's own sounds: rain while it falls, a bird now and then by day, crickets at night.
    LaunchedEffect(now.rain, session) { while (now.rain) { store.playClip("pond_rain.wav", 0, .55f); delay(1550) } }
    LaunchedEffect(skyIndex, session) { delay(2500); while (true) { if (skyIndex == 2) store.playClip("pond_cricket.wav", 0, .5f) else if (skyIndex == 0) store.playClip("pond_bird.wav", vr.nextInt(-2, 3), .45f); delay(5000L + vr.nextLong(7000)) } }

    fun finishLevel() {
        if (finished || endless || !KoiPond.won(now)) return
        finished = true; shout("Pond at peace!"); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val s = now
        scope.launch { delay(900); store.playClip("calm_win.wav", 0, .7f); delay(700); store.recordVaultWin(game, KoiPond.score(s), "Level $level done!", KoiPond.stars(s)) }
    }
    fun hear() {
        for (e in world.events) {
            val at = Offset(e.x * unit, e.y * unit)
            when (e) {
                is KoiPondEvent.Bite -> {
                    voice.play(voice.pick("pond_gulp", 3, vr), vr.nextInt(-1, 2), .7f, force = true)
                    if (!finished) { val before = now.done; now = KoiPond.fed(now); if (endless) store.updateVaultBestScore(game, now.moments)
                        if (now.task == 0 && now.done > before) { sparks.burst(at, Color(0xFFFFC46B), unit, 6, .6f); sparks.say("${now.done}/${now.goal}", at - Offset(0f, unit), Color(0xFFFFF2C4)) } }
                }
                is KoiPondEvent.Woke -> if (!finished) {
                    now = KoiPond.rock(now, e.index); if (endless) store.updateVaultBestScore(game, now.moments)
                    if (e.lotus) { store.playClip(if (e.full) "pond_bloom.wav" else "pond_lotus_${1 + vr.nextInt(4)}.wav", 0, .7f); sparks.burst(at, Color(0xFFFFB3CF), unit, if (e.full) 12 else 5, .7f) }
                    else { store.playClip("pond_lantern_${1 + e.index % 4}.wav", 0, .7f); sparks.burst(at, Color(0xFFFFD27A), unit, 12, .8f) }
                    if (e.full) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (!endless) sparks.say("${now.done}/${now.goal}", at - Offset(0f, unit * 1.3f), Color(0xFFFFF2C4)) }
                    if (endless && now.targets.all { it.woken }) scope.launch { delay(2600); now = KoiPond.refill(now); glows.values = FloatArray(now.targets.size); shout("New lanterns and buds") }
                }
                is KoiPondEvent.Gathered -> if (!finished) {
                    now = KoiPond.gathered(now); store.playClip("pond_gather.wav", 0, .75f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    sparks.burst(at, Color(0xFFFFE6A0), unit, 14, .8f); if (!endless && now.task == 2) { sparks.say("${now.done}/${now.goal}", at - Offset(0f, unit * 1.5f), Color(0xFFFFF2C4)); if (!KoiPond.won(now)) shout("Lift your finger, then gather again") }
                }
                is KoiPondEvent.Splash -> voice.play(voice.pick("pond_splash", 2, vr), vr.nextInt(-2, 2), .45f)
                is KoiPondEvent.Rise -> voice.play(voice.pick("pond_drop", 4, vr), 5, .18f)
                is KoiPondEvent.Petal -> voice.play("pond_petal.wav", vr.nextInt(-3, 4), .5f)
            }
        }
        world.events.clear()
        finishLevel()
    }
    WorldLoop(clock, running = true, calm = true) { dt ->
        world.step(dt)
        for ((i, tg) in now.targets.withIndex()) if (i < glows.values.size) glows.values[i] += (tg.stage.toFloat() - glows.values[i]) * (dt * 3f).coerceAtMost(1f)
        if (world.events.isNotEmpty()) hear()
    }

    val title = if (endless) "Free play  ·  ${KoiPond.SkyNames[skyIndex]}" else "Level $level  ·  ${KoiPond.Tasks[now.task]}"
    val value = if (endless) "${now.moments} calm moments" else when (now.task) { 0 -> "${now.done} of ${now.goal} fed"; 1 -> "${now.done} of ${now.goal} lit"; 2 -> "${now.done} of ${now.goal} gathered"; else -> "${now.done} of ${now.goal} open" }
    GameTable(
        ratio = { wide -> if (wide) 1.38f else .72f },
        top = { m, _ -> GoalCard(m, title, value, if (endless) null else now.done / now.goal.toFloat().coerceAtLeast(1f), if (endless) "${now.koi}" else "${(now.goal - now.done).coerceAtLeast(0)}", if (endless) "koi" else "to go") },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Grain, "Food", active = now.food) { store.playTap(); now = now.copy(food = !now.food) } },
                { ToolTile(it, Icons.Rounded.Umbrella, "Rain", active = now.rain) { store.playTap(); now = now.copy(rain = !now.rain) } },
                { ToolTile(it, when (skyIndex) { 0 -> Icons.Rounded.WbSunny; 1 -> Icons.Rounded.WbTwilight; else -> Icons.Rounded.NightsStay }, KoiPond.SkyNames[skyIndex]) { store.playTap(); now = now.copy(skyPick = (skyIndex + 1) % 3) } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { wide ->
        val sky = KoiPondSkies[skyIndex]; val night = skyIndex == 2
        Box(Modifier.fillMaxSize().calmBoard().onSizeChanged { val nw = if (it.width >= it.height) KoiPondWorld.SHORT * it.width / it.height.toFloat() else KoiPondWorld.SHORT
            val nh = if (it.width >= it.height) KoiPondWorld.SHORT else KoiPondWorld.SHORT * it.height / it.width.toFloat(); world.resize(nw, nh); unit = it.width / nw }) {
            val path = remember { Path() }
            Canvas(Modifier.fillMaxSize().drawWithCache {
                val u = size.width / world.w
                fun bake(paint: DrawScope.() -> Unit): ImageBitmap { val img = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)); CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(img), size) { paint() }; return img }
                val back = bake { drawKoiPondBack(u, sky, night) }; val front = bake { drawKoiPondFront(u, sky, night) }
                onDrawBehind { clock.frame; drawKoiPondScene(world, now.targets, glows.values, skyIndex, back, front, path, finger) }
            }.semantics { contentDescription = "A koi pond with ${now.koi} koi. Tap the water to make ripples, hold a finger in it and the koi come to you." }
                .pointerInput(session) {
                    awaitPointerEventScope {
                        var lastWake = Offset.Zero
                        while (true) {
                            val e = awaitPointerEvent(); val u = size.width / world.w
                            val ch = e.changes.firstOrNull() ?: continue
                            val p = Offset(ch.position.x / u, ch.position.y / u)
                            if (ch.pressed && !ch.previousPressed) {
                                world.tap(p.x, p.y, now.food); now = now.copy(ripples = now.ripples + 1); lastWake = p
                                voice.play(if (now.food) voice.pick("pond_food", 2, vr) else voice.pick("pond_drop", 4, vr), vr.nextInt(-2, 3), if (now.food) .6f else .7f, force = true)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                world.finger = p.x to p.y; world.fingerHeld = 0f; finger = ch.position
                            } else if (ch.pressed) {
                                val moved = (p - lastWake).getDistance()
                                if (moved > .7f) { lastWake = p; if (ch.positionChange().getDistance() > u * .08f) { world.wake(p.x, p.y); voice.play(voice.pick("pond_drop", 4, vr), 3, .3f) } }
                                world.finger = p.x to p.y; if (moved > .7f) world.fingerHeld = (world.fingerHeld).coerceAtMost(.3f); finger = ch.position
                            } else { world.finger = null; finger = null }
                            ch.consume()
                        }
                    }
                }) {}
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            if (!finished) Calm3Banner(if (endless) "free" else level, if (endless) "Free play" else "Level $level  ·  ${KoiPond.Tasks[now.task]}",
                if (endless) "Tap, hold and play. Nothing to finish here." else KoiPond.Steps[now.task], when (now.task) { 0 -> Icons.Rounded.Grain; 1 -> Icons.Rounded.Lightbulb; 2 -> Icons.Rounded.PanTool; 3 -> Icons.Rounded.LocalFlorist; else -> Icons.Rounded.Spa })
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A pond that the guide pictures play forward, so they show the real water and fish. Starts again when a page loops. */
private class KoiPondDemo(val page: Int, val ratio: Float) {
    var world = make(); var last = 0f; val path = Path(); var fired = 0
    fun make() = KoiPondWorld.sized(ratio, if (page == 3) 5 else 4, 5 + page).also { it.petalsFall = page != 2; it.gatherTask = page == 3; repeat(30) { _ -> it.step(1f / 30f) } }
    fun to(t: Float, script: List<Pair<Float, KoiPondWorld.() -> Unit>>) {
        if (t < last) { world = make(); last = 0f; fired = 0 }
        while (last < t) { val dt = min(1f / 30f, t - last); last += dt; while (fired < script.size && script[fired].first <= last) { script[fired].second(world); fired++ }; world.step(dt); world.events.clear() }
    }
}
private val KoiPondDemos = HashMap<Int, KoiPondDemo>()
private fun DrawScope.koiPondDemo(page: Int, t: Float, sky: Int, targets: List<KoiPondTarget> = emptyList(), finger: Offset? = null, script: List<Pair<Float, KoiPondWorld.() -> Unit>>) {
    val ratio = size.width / size.height
    val d = KoiPondDemos[page]?.takeIf { abs(it.ratio - ratio) < .01f } ?: KoiPondDemo(page, ratio).also { KoiPondDemos[page] = it }
    d.world.targets = targets; d.to(t, script)
    val u = size.width / d.world.w
    drawKoiPondScene(d.world, targets, FloatArray(targets.size) { targets[it].stage.toFloat() }, sky, null, null, d.path, finger?.let { Offset(it.x * u, it.y * u) })
}

internal val KoiPondCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val side = min(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2)
    val clip = Path().apply { addOval(Rect(c, side / 2)) }
    drawCircle(Color.Black.copy(alpha = .25f), side / 2, c + Offset(side * .02f, side * .03f))
    clipPath(clip) {
        inset(c.x - side / 2, c.y - side / 2, size.width - c.x - side / 2, size.height - c.y - side / 2) {
            koiPondDemo(9, 2.4f, if (Look.dark) 2 else 0, listOf(KoiPondTarget(.68f, .64f, 1), KoiPondTarget(.32f, .68f, 2, true)), null,
                listOf(koiPondAt(.2f) { tap(w * .5f, h * .45f, false) }, koiPondAt(1.4f) { tap(w * .35f, h * .3f, false) }))
        }
    }
    drawCircle(Color(0xFF8C8477), side / 2, c, style = Stroke(side * .045f)); drawCircle(Color.White.copy(alpha = .35f), side / 2 - side * .012f, c, style = Stroke(side * .01f))
}

private fun koiPondAt(t: Float, act: KoiPondWorld.() -> Unit): Pair<Float, KoiPondWorld.() -> Unit> = t to act

internal val KoiPondGuide = pausing(listOf(
    GuidePage("Touch the water", "Each touch sends rings across the pond. Where rings meet they add up and cancel, like real water.", 4f) { t, _ ->
        koiPondDemo(0, t, if (Look.dark) 1 else 0, script = listOf(koiPondAt(.3f) { tap(w * .35f, h * .4f, false) }, koiPondAt(.9f) { tap(w * .66f, h * .6f, false) }, koiPondAt(2.2f) { tap(w * .5f, h * .3f, false) }))
        val u = size.width / (KoiPondDemos[0]?.world?.w ?: 10f)
        val k = (t % 4f); val at = when { k < .9f -> Offset(.35f, .4f); k < 2.2f -> Offset(.66f, .6f); else -> Offset(.5f, .3f) }
        drawFinger(Offset(at.x * size.width, at.y * size.height), u * 1.4f, (1f - calmEase(k, 3.0f, 3.6f)), k % 1.2f < .3f)
    },
    GuidePage("Feed the koi", "Switch on Food and tap the water. Pellets float down and the koi come up to eat them.", 4f) { t, _ ->
        koiPondDemo(1, t, if (Look.dark) 1 else 0, script = listOf(koiPondAt(.2f) { tap(w * .5f, h * .5f, true) }, koiPondAt(1.6f) { tap(w * .3f, h * .35f, true) }))
    },
    GuidePage("Light the lanterns", "A ring that reaches a lantern lights it. Two rings open a lotus bud into a flower.", 4f) { t, _ ->
        val lit = t % 4f > 1.0f; val open = if (t % 4f > 2.6f) 2 else if (t % 4f > 1.6f) 1 else 0
        koiPondDemo(2, t, 2, listOf(KoiPondTarget(.62f, .4f, if (lit) 1 else 0), KoiPondTarget(.35f, .66f, open, true)),
            script = listOf(koiPondAt(.3f) { tap(w * .5f, h * .45f, false) }, koiPondAt(1.4f) { tap(w * .42f, h * .62f, false) }))
    },
    GuidePage("Hold to gather", "Rest a finger in the water and keep still. The koi swim up and circle round it.", 4f) { t, _ ->
        val f = Offset(5f, 6f)
        koiPondDemo(3, t, if (Look.dark) 2 else 1, finger = f, script = listOf(koiPondAt(.05f) { finger = f.x to f.y; fingerHeld = 1f }))
        val u = size.width / (KoiPondDemos[3]?.world?.w ?: 10f)
        drawFinger(Offset(f.x * u, f.y * u), u * 1.4f, 1f, true)
    }
))
