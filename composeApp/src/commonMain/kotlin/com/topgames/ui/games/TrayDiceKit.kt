package com.topgames.ui.games

import com.topgames.ui.SafeBrush
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Dice thrown into a felt tray with a wooden rim, for the dice games of the board family (Yatzy, Farkle).
//
//   TrayDiceSpace(w, h, n)        where the felt, the rail for kept dice, each die's place and size are
//   TrayDiceShow(n)               the throw in motion: which dice tumble, how far they are, how far each kept die has slid
//   drawTrayDiceArt(space, felt)  the tray itself; draw it once with boardPicture
//   drawTrayDice(space, show, faces, ...)   the dice, lying, tumbling or kept on the rail

/** The tray: a wooden rim, the felt, and along the bottom a rail where kept dice stand in a row. */
internal class TrayDiceSpace(val w: Float, val h: Float, val n: Int) {
    val rim = min(w, h) * .075f
    val felt = Rect(rim, rim, w - rim, h - rim)
    val s = min(felt.height * .25f, felt.width / (n * 1.42f))
    val rail = Rect(felt.left + s * .18f, felt.bottom - s * 1.42f, felt.right - s * .18f, felt.bottom - s * .14f)
    val free = Rect(felt.left + s * .78f, felt.top + s * .74f, felt.right - s * .78f, rail.top - s * .58f)
    fun slot(i: Int) = Offset(rail.left + rail.width * (i + .5f) / n, rail.center.y + s * .02f)
    /** Where each die comes to rest after throw number [no]: spread over the felt, never touching. */
    fun spots(no: Int): List<Offset> {
        val rng = Random(no * 7919 + 17); val out = ArrayList<Offset>()
        repeat(n) { i ->
            var best = Offset(free.left + free.width * (i + .5f) / n, free.center.y); var room = -1f
            repeat(40) { val p = Offset(free.left + rng.nextFloat() * free.width, free.top + rng.nextFloat() * free.height); val d = out.minOfOrNull { (it - p).getDistance() } ?: 1e9f; if (d > room) { room = d; best = p } }
            out += best
        }
        return out
    }
}

/** A throw on its way. Kept dice slide to the rail with a spring; thrown ones tumble in from the side. */
@Stable
internal class TrayDiceShow(val n: Int) {
    val k = Animatable(1f)
    var rolling by mutableStateOf(emptySet<Int>()); private set
    var no by mutableStateOf(0); private set
    val kept = List(n) { Animatable(1f) }
    private val yawSeed get() = no * 13
    fun yaw(i: Int) = ((yawSeed + i * 37) % 23 - 11) * .09f
    /** Shows throw [throwNo] at rest (after a saved game opens). */
    fun settle(throwNo: Int) { no = throwNo }
    suspend fun throwDice(which: Set<Int>, throwNo: Int, ms: Int = 950, onLand: (Int) -> Unit = {}) {
        no = throwNo; rolling = which; for (i in which) kept[i].snapTo(0f)
        try {
            k.snapTo(0f)
            var landed = 0
            k.animateTo(1f, tween(ms, easing = LinearEasing)) { if (landed == 0 && value > .34f) { landed = 1; onLand(0) } else if (landed == 1 && value > .66f) { landed = 2; onLand(1) } }
        } finally { rolling = emptySet() }
    }
    suspend fun slide(i: Int, on: Boolean) = kept[i].animateTo(if (on) 1f else 0f, spring(dampingRatio = .72f, stiffness = 520f))
}

private fun trayTurn(x: Float, y: Float, z: Float, a: Float): FloatArray { val c = cos(a); val s = sin(a); val k = 1 - c; return floatArrayOf(c + x * x * k, x * y * k - z * s, x * z * k + y * s, y * x * k + z * s, c + y * y * k, y * z * k - x * s, z * x * k - y * s, z * y * k + x * s, c + z * z * k) }
private fun trayMul(a: FloatArray, b: FloatArray) = FloatArray(9) { i -> val r = i / 3 * 3; val c = i % 3; a[r] * b[c] + a[r + 1] * b[c + 3] + a[r + 2] * b[c + 6] }

/** Where die [i] is now, how it is turned and how high it is. */
internal fun TrayDiceSpace.diePose(show: TrayDiceShow, i: Int, face: Int): Pair<Offset, DieLook> {
    val spot = spots(show.no)[i]; val rest = restingDie(face.coerceIn(1, 6), show.yaw(i))
    if (i in show.rolling) {
        val t = show.k.value; if (t >= 1f) return spot to rest
        val start = Offset(w + s * (1.2f + i * .35f), h * (.30f + .13f * i))
        val ease = 1f - (1f - t) * (1f - t) * (1f - t * .3f)
        val at = start + (spot - start) * ease
        val out = 1f - ease; val way = (start - spot); val l = way.getDistance().coerceAtLeast(1f)
        val roll = trayMul(trayTurn(way.y / l, 0f, -way.x / l, (7.2f + i * 1.1f) * out * 1.6f), trayTurn(0f, 1f, 0f, out * (2.2f - i * .8f)))
        val hop = when { t < .34f -> { val a = t / .34f; 1.2f * (1 - a * a) + .2f }; t < .66f -> { val a = (t - .34f) / .32f; .55f * 4 * a * (1 - a) }; t < .86f -> { val a = (t - .66f) / .20f; .16f * 4 * a * (1 - a) }; else -> 0f }
        return at to DieLook(trayMul(roll, rest.turn), hop)
    }
    val q = show.kept[i].value; val slot = slot(i)
    val at = spot + (slot - spot) * q
    return at to DieLook(rest.turn, sin(q.coerceIn(0f, 1f) * PI.toFloat()) * .45f)
}

/** Which die lies under [o], forgiving a near miss. */
internal fun TrayDiceSpace.dieAt(show: TrayDiceShow, faces: List<Int>, o: Offset): Int? =
    (0 until n).minByOrNull { (diePose(show, it, faces[it]).first - o).getDistance() }?.takeIf { (diePose(show, it, faces[it]).first - o).getDistance() < s * 1.0f }

/** The tray: walnut rim, deep felt with a soft light, and the stitched rail for kept dice. [felt] is the cloth colour. */
internal fun DrawScope.drawTrayDiceArt(sp: TrayDiceSpace, felt: Color, label: String? = null) {
    val o = Rect(0f, 0f, sp.w, sp.h); val r = sp.rim
    val cloth = sp.felt
    drawRect(SafeBrush.radialGradient(listOf(lerp(felt, Color.White, .16f), felt, lerp(felt, Color.Black, .38f)), Offset(cloth.left + cloth.width * .38f, cloth.top + cloth.height * .3f), max(cloth.width, cloth.height) * .78f), cloth.topLeft, cloth.size)
    // The nap of the cloth: many tiny light and dark specks.
    val rng = Random(5); clipRect(cloth.left, cloth.top, cloth.right, cloth.bottom) {
        repeat(((cloth.width * cloth.height) / (r * r * .05f)).toInt().coerceAtMost(2600)) { val p = Offset(cloth.left + rng.nextFloat() * cloth.width, cloth.top + rng.nextFloat() * cloth.height); drawCircle(if (rng.nextBoolean()) Color.White else Color.Black, r * (.025f + rng.nextFloat() * .03f), p, alpha = .05f + rng.nextFloat() * .05f) }
    }
    // The rail: a lower strip with a stitched seam round it.
    val rail = sp.rail; val rr = CornerRadius(sp.s * .3f)
    drawRoundRect(Color.Black.copy(alpha = .20f), rail.topLeft, rail.size, rr)
    drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent), rail.top, rail.top + sp.s * .3f), rail.topLeft, rail.size, rr)
    drawRoundRect(Color.White.copy(alpha = .10f), rail.topLeft + Offset(0f, sp.s * .03f), rail.size, rr, style = Stroke(sp.s * .03f))
    val seam = Rect(rail.left + sp.s * .09f, rail.top + sp.s * .09f, rail.right - sp.s * .09f, rail.bottom - sp.s * .09f)
    drawRoundRect(lerp(felt, Color(0xFFFFE7B0), .55f).copy(alpha = .55f), seam.topLeft, seam.size, CornerRadius(sp.s * .22f), style = Stroke(sp.s * .025f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(sp.s * .09f, sp.s * .07f))))
    for (i in 0 until sp.n) { val c = sp.slot(i); drawOval(Color.Black.copy(alpha = .13f), c - Offset(sp.s * .46f, sp.s * .18f - sp.s * .32f), Size(sp.s * .92f, sp.s * .36f)) }
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), cloth.top, cloth.top + r * .9f), cloth.topLeft, Size(cloth.width, r * .9f))
    drawWoodFrame(o, r, Woods.Walnut, r * .9f, brass = true)
}

/**
 * The dice. [kept] marks the dice on the rail; [locked] ones are set aside for good this turn and look a little sunk.
 * [glow] rings the dice a hint points at; [dim] fades dice that are not thrown yet.
 */
internal fun DrawScope.drawTrayDice(sp: TrayDiceSpace, show: TrayDiceShow, faces: List<Int>, glow: Set<Int> = emptySet(), pulse: Float = 0f, dim: Float = 0f,
                                    locked: Set<Int> = emptySet(), mark: Set<Int> = emptySet(), body: Color = Color(0xFFFFFBF2), pip: Color = Color(0xFF22202C)) {
    val poses = (0 until sp.n).map { sp.diePose(show, it, faces[it]) }
    for (i in (0 until sp.n).sortedBy { poses[it].first.y - poses[it].second.lift * sp.s }) {
        val (at, look) = poses[i]
        if (i in glow) { val g = sp.s * (.95f + .10f * pulse); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF3B0).copy(alpha = .95f), Color(0xFFFFC93C).copy(alpha = .55f), Color.Transparent), at, g), g, at) }
        if (i in mark) drawCircle(Color(0xFFFFE27A), sp.s * .80f, at + Offset(0f, sp.s * .06f), style = Stroke(sp.s * .07f), alpha = .9f)
        val a = if (i in locked) .82f else 1f - dim * .5f
        drawDie(at, sp.s, look, if (i in locked) lerp(body, Color(0xFFB9AE98), .35f) else body, pip, a)
    }
}

/** Light words on the felt, ringed in a dark outline so they read on any cloth and in any light. */
internal fun DrawScope.drawTrayLabel(ink: TextMeasurer, text: String, at: Offset, px: Float, alpha: Float, heavy: Boolean = true) {
    val style = TextStyle(fontSize = (px / density / fontScale).sp, fontWeight = if (heavy) FontWeight.Black else FontWeight.Bold)
    val dark = ink.measure(text, style.copy(color = Color(0xFF1E0A10).copy(alpha = (.7f * alpha / .78f).coerceAtMost(.85f))))
    val light = ink.measure(text, style.copy(color = Color.White.copy(alpha = (alpha + .15f).coerceAtMost(1f))))
    val tl = Offset(at.x - light.size.width / 2f, at.y - light.size.height / 2f); val o = px * .07f
    for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; drawText(dark, topLeft = tl + Offset(cos(a) * o, sin(a) * o)) }
    drawText(light, topLeft = tl)
}
