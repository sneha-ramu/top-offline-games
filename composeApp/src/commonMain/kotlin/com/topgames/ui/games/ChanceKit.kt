package com.topgames.ui.games

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.Look
import com.topgames.ui.LookButton
import com.topgames.ui.LookIcon
import com.topgames.ui.grouped
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * THE CHANCE ROOM: what the machine games share (slots, the prize wheel, the peg drop, the rocket and the scratch cards),
 * on top of CasinoKit.kt and CardKit.kt. Rules for chips, loans and goals are in core/games/ChanceBank.kt.
 *
 * 1. `ChanceSprites(w, h, density, count) { i -> draw symbol i }`: each picture is painted once, sharp and smeared (for spinning).
 * 2. `ChanceReels(lengths)`: reels that wind up, spin, and stop one by one with a bounce on places settled beforehand.
 *    Start with `reels.spin(stops, { i -> seconds }) { i -> sound }` in a coroutine; `slam()` stops them at once. Draw with `drawChanceReel`.
 * 3. Materials: `chanceChrome` (a polished metal frame), `chanceBulbs` (lamps round a sign that chase while something happens),
 *    `chanceLed` (a dark readout with glowing figures), `chanceGlass` (a lit glass panel).
 * 4. `ChanceBetBar`: the bet with minus and plus, and the main button beside it.
 */

// ==================== PICTURES PAINTED ONCE ====================

/** [count] pictures of [w] x [h] pixels, each painted once by [paint]; `smear(i)` is the same picture blurred downwards, for a spinning reel. */
internal class ChanceSprites(val w: Int, val h: Int, private val density: Density, val count: Int, private val paint: DrawScope.(Int) -> Unit) {
    private val sharp = arrayOfNulls<ImageBitmap>(count); private val smeared = arrayOfNulls<ImageBitmap>(count)
    private fun make(draw: DrawScope.() -> Unit): ImageBitmap {
        val b = ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1)); CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat()), draw); return b
    }
    fun sharp(i: Int): ImageBitmap = sharp[i] ?: make { paint(i) }.also { sharp[i] = it }
    fun smear(i: Int): ImageBitmap = smeared[i] ?: run {
        val s = sharp(i)
        make { for (k in -3..3) drawImage(s, IntOffset.Zero, IntSize(s.width, s.height), IntOffset(0, (k * h * .07f).roundToInt()), IntSize(w, h), alpha = .26f - abs(k) * .045f) }
    }.also { smeared[i] = it }
    /** Paints one more picture; false when all are ready. Call once a frame to spread the work. */
    fun warm(): Boolean { for (i in 0 until count) { if (sharp[i] == null) { sharp(i); return true } }; return false }
}

/** Draws [b] filling [r]. */
internal fun DrawScope.chanceImage(b: ImageBitmap, r: Rect, alpha: Float = 1f) =
    drawImage(b, IntOffset.Zero, IntSize(b.width, b.height), IntOffset(r.left.roundToInt(), r.top.roundToInt()), IntSize(r.width.roundToInt(), r.height.roundToInt()), alpha = alpha)

// ==================== REELS ====================

/**
 * Reels of the given strip lengths. A reel's position is counted in places on its strip: the middle row shows place `round(position)`.
 * While spinning the symbols run downwards; when a reel's time comes it lands on its settled place from a little above and bounces.
 */
@Stable
internal class ChanceReels(private val lengths: List<Int>) {
    val n = lengths.size
    private val p = FloatArray(n); private val speed = FloatArray(n); private val stopAt = FloatArray(n); private val since = FloatArray(n)
    private val bases = FloatArray(n); private val target = IntArray(n); private val mode = IntArray(n)   // 0 still, 1 winding up, 2 spinning, 3 landing
    private var clock = 0f
    var frame by mutableLongStateOf(0L); private set
    var spinning by mutableStateOf(false); private set
    /** Places per second at full speed. */
    var top = 26f

    fun position(i: Int) = p[i]
    /** 0 still .. 1 a blur. */
    fun blur(i: Int) = (abs(speed[i]) / top).coerceIn(0f, 1f)
    fun still(i: Int) = mode[i] == 0
    fun place(stops: List<Int>) { for (i in 0 until n) { p[i] = stops[i].toFloat(); speed[i] = 0f; mode[i] = 0 }; frame++ }

    /** Stops every reel still running, one quickly after the other. */
    fun slam() { var k = 0; for (i in 0 until n) if (mode[i] == 1 || mode[i] == 2) { stopAt[i] = minOf(stopAt[i], maxOf(clock, .14f) + .07f * k++) } }

    private fun backEase(u: Float): Float { val c1 = 2.1f; val c3 = c1 + 1; val x = u - 1; return 1 + c3 * x * x * x + c1 * x * x }
    private fun backSlope(u: Float): Float { val c1 = 2.1f; val c3 = c1 + 1; val x = u - 1; return 3 * c3 * x * x + 2 * c1 * x }

    /** Spins to [stops]; reel i lands [stopTime](i) seconds after the start. [landed] is told as each reel comes to rest. */
    suspend fun spin(stops: List<Int>, stopTime: (Int) -> Float, landed: (Int) -> Unit) {
        clock = 0f; for (i in 0 until n) { bases[i] = p[i]; target[i] = stops[i]; stopAt[i] = stopTime(i); since[i] = 0f; mode[i] = 1 }
        spinning = true
        val fall = 1.7f
        var last = withFrameNanos { it }
        while (mode.any { it != 0 }) withFrameNanos { now ->
            val dt = ((now - last) / 1e9f).coerceIn(0f, .05f); last = now; clock += dt
            for (i in 0 until n) {
                val len = lengths[i].toFloat(); since[i] += dt
                when (mode[i]) {
                    // A little lift before the fall, as a real reel winds up.
                    1 -> { val k = (since[i] / .13f).coerceAtMost(1f); p[i] = (bases[i] + .24f * sin(PI.toFloat() * k)).mod(len); speed[i] = 0f; if (k >= 1f) { mode[i] = 2; since[i] = 0f } }
                    2 -> { val v = top * (since[i] / .12f).coerceIn(.35f, 1f); p[i] = (p[i] - v * dt).mod(len); speed[i] = v
                        if (clock >= stopAt[i]) { mode[i] = 3; since[i] = 0f } }
                    3 -> { val d = 4.9f * fall / top; val u = (since[i] / d).coerceAtMost(1f); p[i] = (target[i] + fall * (1f - backEase(u))).mod(len); speed[i] = fall * backSlope(u) / d
                        if (u >= 1f) { p[i] = target[i].toFloat(); speed[i] = 0f; mode[i] = 0; landed(i) } }
                }
            }
            frame = now
        }
        spinning = false; frame++
    }
}

/**
 * One reel in [window], [rows] places high, showing [strip] at the reel's position: the pictures, then the curve of the drum.
 * [lit] tells which row (0 at the top) is part of a win, to light its place; [dim] darkens the others.
 */
internal fun DrawScope.drawChanceReel(reels: ChanceReels, i: Int, strip: List<Int>, window: Rect, rows: Int, sprites: ChanceSprites, drum: Color, lit: (Int) -> Boolean = { false }, dim: Float = 0f, glow: Color = Color(0xFFFFD45E)) {
    val cell = window.height / rows; val pos = reels.position(i); val b = reels.blur(i); val len = strip.size
    clipRect(window.left, window.top, window.right, window.bottom) {
        drawRect(Brush.verticalGradient(listOf(lerp(drum, Color.Black, .18f), drum, drum, lerp(drum, Color.Black, .18f)), window.top, window.bottom), window.topLeft, window.size)
        val first = floor(pos).toInt() - rows / 2 - 1
        for (k in 0..rows + 2) {
            val idx = first + k; val cy = window.center.y + (idx - pos) * cell; val r = Rect(window.center.x - cell * .5f, cy - cell * .5f, window.center.x + cell * .5f, cy + cell * .5f)
            if (r.bottom < window.top || r.top > window.bottom) continue
            val sym = strip[idx.mod(len)]; val row = (idx - pos).roundToInt() + rows / 2
            val on = b < .05f && row in 0 until rows && lit(row)
            if (on) drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(glow.copy(alpha = .75f), glow.copy(alpha = .22f), Color.Transparent), r.center, cell * .62f), Offset(window.left + 2f, r.top + 2f), Size(window.width - 4f, cell - 4f), CornerRadius(cell * .14f))
            val fit = Rect(r.center.x - minOf(window.width, cell) * .5f, r.top, r.center.x + minOf(window.width, cell) * .5f, r.bottom)
            // Moving fast, the picture is drawn several times along its path: a soft blur with no hard edges.
            if (b > .02f) { val spread = cell * .62f * b; for (j in 0..6) chanceImage(sprites.sharp(sym), fit.translate(0f, (j / 6f - .5f) * spread), (b * .26f).coerceAtMost(.26f)) }
            if (b < .98f) chanceImage(sprites.sharp(sym), fit, 1f - b)
            if (dim > 0f && b < .05f && row in 0 until rows && !lit(row)) drawRect(Color.Black.copy(alpha = dim), Offset(window.left, r.top), Size(window.width, cell))
            if (on) drawRoundRect(glow, Offset(window.left + 3f, r.top + 3f), Size(window.width - 6f, cell - 6f), CornerRadius(cell * .14f), style = Stroke(cell * .045f))
        }
        // The drum curves away at the top and the bottom; a soft band of light runs across its upper half.
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .55f), .22f to Color.Black.copy(alpha = .06f), .5f to Color.Transparent, .78f to Color.Black.copy(alpha = .06f), 1f to Color.Black.copy(alpha = .6f), startY = window.top, endY = window.bottom), window.topLeft, window.size)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .20f), Color.Transparent), window.top + window.height * .12f, window.top + window.height * .40f), window.topLeft, window.size)
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .22f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .22f)), window.left, window.right), window.topLeft, window.size)
    }
}

// ==================== MATERIALS ====================

/** A polished metal frame [width] wide round the rounded box ([radius] at the outside). Light comes from the upper left. */
internal fun DrawScope.chanceChrome(box: Rect, radius: Float, width: Float, tint: Color = Color(0xFFE9EEF4)) {
    val outer = Path().apply { addRoundRect(RoundRect(box, CornerRadius(radius))) }
    val inner = Path().apply { addRoundRect(RoundRect(box.deflate(width), CornerRadius((radius - width).coerceAtLeast(2f)))) }
    val ring = Path().apply { fillType = PathFillType.EvenOdd; addPath(outer); addPath(inner) }
    drawPath(ring, Brush.linearGradient(listOf(Color.White, lerp(tint, Color(0xFF59616C), .55f), tint, lerp(tint, Color(0xFF3E444C), .55f), lerp(tint, Color.White, .5f), lerp(tint, Color(0xFF59616C), .4f)), box.topLeft, Offset(box.right, box.bottom)))
    drawPath(outer, Color.White.copy(alpha = .55f), style = Stroke(1.2f))
    drawPath(inner, Color.Black.copy(alpha = .45f), style = Stroke(1.6f))
    // A long gleam along the top edge.
    drawPath(ring, Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent), box.top, box.top + width * 1.4f))
}

/** Where [count] lamps sit, evenly round the rounded box [box]. */
internal fun chanceLampPlaces(box: Rect, radius: Float, count: Int): List<Offset> {
    val r = radius.coerceAtMost(minOf(box.width, box.height) / 2); val straightW = box.width - 2 * r; val straightH = box.height - 2 * r; val arc = PI.toFloat() * r / 2
    val total = 2 * straightW + 2 * straightH + 4 * arc
    return List(count) { k ->
        var d = total * k / count
        fun corner(c: Offset, a0: Float, d: Float) = c + Offset(cos(a0 + d / r), sin(a0 + d / r)) * r
        val tl = Offset(box.left + r, box.top + r); val tr = Offset(box.right - r, box.top + r); val br = Offset(box.right - r, box.bottom - r); val bl = Offset(box.left + r, box.bottom - r)
        when {
            d < straightW -> Offset(box.left + r + d, box.top)
            (d - straightW).also { d = it } < arc -> corner(tr, -PI.toFloat() / 2, d)
            (d - arc).also { d = it } < straightH -> Offset(box.right, box.top + r + d)
            (d - straightH).also { d = it } < arc -> corner(br, 0f, d)
            (d - arc).also { d = it } < straightW -> Offset(box.right - r - d, box.bottom)
            (d - straightW).also { d = it } < arc -> corner(bl, PI.toFloat() / 2, d)
            (d - arc).also { d = it } < straightH -> Offset(box.left, box.bottom - r - d)
            else -> corner(tl, PI.toFloat(), d - straightH)
        }
    }
}

/** One lamp of radius [r]: lit with a halo, or dark glass. */
internal fun DrawScope.chanceLamp(c: Offset, r: Float, lit: Float, colour: Color = Color(0xFFFFD86A)) {
    if (lit > .02f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(colour.copy(alpha = .55f * lit), colour.copy(alpha = .16f * lit), Color.Transparent), c, r * 3.2f), r * 3.2f, c)
    drawCircle(Color.Black.copy(alpha = .35f), r * 1.18f, c + Offset(0f, r * .12f))
    val body = lerp(lerp(colour, Color(0xFF5A3A20), .62f), lerp(colour, Color.White, .55f), lit)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(body, Color.White, .5f), body, lerp(body, Color.Black, .25f)), c - Offset(r * .3f, r * .35f), r * 1.4f), r, c)
    drawCircle(Color.White.copy(alpha = .55f + .35f * lit), r * .28f, c - Offset(r * .32f, r * .32f))
}

/** Lamps round [box]. While [chase] runs they race round; otherwise every other one glows softly. [t] is time in seconds. */
internal fun DrawScope.chanceBulbs(box: Rect, radius: Float, count: Int, r: Float, t: Float, chase: Boolean, colour: Color = Color(0xFFFFD86A)) {
    val step = floor(t * 9f).toInt()
    chanceLampPlaces(box, radius, count).forEachIndexed { i, c -> val lit = if (chase) (if ((i + step) % 3 == 0) 1f else .12f) else if (i % 2 == 0) .85f else .25f; chanceLamp(c, r, lit, colour) }
}

/** A dark glass readout: a small [label] and a glowing [value]. */
internal fun DrawScope.chanceLed(box: Rect, label: String, value: String, ink: TextMeasurer, colour: Color = Color(0xFFFFB238), dp: Float) {
    drawRoundRect(Color.Black.copy(alpha = .5f), box.topLeft + Offset(0f, dp), box.size, CornerRadius(8 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1A1016), Color(0xFF07040A)), box.top, box.bottom), box.topLeft, box.size, CornerRadius(8 * dp))
    drawRoundRect(Color.White.copy(alpha = .14f), box.topLeft, box.size, CornerRadius(8 * dp), style = Stroke(dp))
    val small = (box.height * .24f).coerceIn(9.5f * dp, 13f * dp)
    clothWords(label, Offset(box.center.x, box.top + box.height * .26f), small, colour.copy(alpha = .62f), ink, FontWeight.Bold)
    val big = (box.height * .44f).coerceAtMost(26 * dp)
    val m = ink.measure(value, TextStyle(colour, fontSize = (big / density).sp / fontScale, fontWeight = FontWeight.Black, shadow = Shadow(colour.copy(alpha = .9f), Offset.Zero, 9 * dp)))
    val w = m.size.width.toFloat(); val k = if (w > box.width * .9f) box.width * .9f / w else 1f
    val at = Offset(box.center.x - w * k / 2, box.top + box.height * .64f - m.size.height * k / 2)
    if (k < 1f) { val s = k; drawContext.transform.scale(s, s, at); drawText(m, topLeft = at); drawContext.transform.scale(1 / s, 1 / s, at) } else drawText(m, topLeft = at)
}

/** A lit glass panel: deep colour, a bright top and a thin bright edge. */
internal fun DrawScope.chanceGlass(box: Rect, radius: Float, deep: Color, lit: Color, dp: Float) {
    drawRoundRect(Brush.verticalGradient(listOf(lit, deep, lerp(deep, Color.Black, .3f)), box.top, box.bottom), box.topLeft, box.size, CornerRadius(radius))
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent, Color.Transparent), box.topLeft, box.topLeft + Offset(box.width * .45f, box.height * .9f)), box.topLeft, box.size, CornerRadius(radius))
    drawRoundRect(Color.White.copy(alpha = .28f), box.topLeft, box.size, CornerRadius(radius), style = Stroke(dp))
}

/** Words in gold with a dark outline and a soft glow, centred on [c], [cap] high. */
internal fun DrawScope.chanceSign(text: String, c: Offset, cap: Float, ink: TextMeasurer, fill: Brush, glow: Color, outline: Color = Color(0xFF3A1206)) {
    val style = TextStyle(fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black)
    val m = ink.measure(text, style.copy(color = glow, shadow = Shadow(glow, Offset.Zero, cap * .5f)))
    val at = c - Offset(m.size.width / 2f, m.size.height / 2f)
    drawText(m, topLeft = at)
    val o = ink.measure(text, style.copy(color = outline))
    for ((dx, dy) in listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f, 0f to 1.8f)) drawText(o, topLeft = at + Offset(dx, dy) * (cap * .06f))
    drawText(ink.measure(text, style), topLeft = at, brush = fill)
}

// ==================== THE BET ====================

/** The bet with minus and plus, and the main button. Upright in one row; in the side column stacked. */
@Composable
internal fun ChanceBetBar(bet: Int, canDown: Boolean, canUp: Boolean, onDown: () -> Unit, onUp: () -> Unit, main: String, mainQuiet: Boolean, onMain: () -> Unit, wide: Boolean, modifier: Modifier = Modifier, label: String = "Bet") =
    Surface(modifier, shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        val stepper: @Composable (Modifier) -> Unit = { m ->
            Row(m.semantics(mergeDescendants = false) { contentDescription = "$label ${bet}" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                LookIcon(Icons.Rounded.Remove, "Lower the bet", on = canDown, size = 44.dp) { if (canDown) onDown() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, fontSize = 12.sp, lineHeight = 14.sp, color = Look.InkSoft, maxLines = 1, softWrap = false)
                    Text(grouped(bet), fontSize = 20.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                }
                LookIcon(Icons.Rounded.Add, "Raise the bet", on = canUp, size = 44.dp) { if (canUp) onUp() }
            }
        }
        if (wide) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { stepper(Modifier.fillMaxWidth()); LookButton(main, Modifier.fillMaxWidth(), quiet = mainQuiet, height = 52.dp) { onMain() } }
        else Row(Modifier.height(66.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            stepper(Modifier.weight(1f)); LookButton(main, Modifier.width(134.dp), quiet = mainQuiet, height = 52.dp) { onMain() }
        }
    }

/** A clock in seconds that runs only while [running]; otherwise it keeps its last value. */
@Composable
internal fun rememberChanceClock(running: Boolean): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) { if (!running) return@LaunchedEffect; var last = withFrameNanos { it }; while (true) withFrameNanos { now -> t.floatValue += ((now - last) / 1e9f).coerceIn(0f, .05f); last = now } }
    return t
}
