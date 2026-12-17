package com.topgames.ui.games

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.Look
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * THE PARLOUR: what the table games against computer players share (Gin Rummy, Rummy 13, Spades, Hearts, Crazy Eights, Tile Rummy).
 * Built on CardKit.kt (cards, motion, CardRoom) and CasinoKit.kt (feltPath, drawRival, tablePause).
 * 1. `ParlourFelt(ParlourCloth.X, Modifier, shape)`: each game's own cloth and rim, by day and by night, with a faint mark woven in.
 * 2. `parlourSeat(...)`: a computer player at the table: face, name card, a line under it, a ring while it is their turn.
 * 3. `parlourBubble(...)`: what a player says, on a small cream card that pops up.
 * 4. `parlourFan(...)`: where the cards of a hand go along a line, with small gaps between groups.
 * 5. `ParlourPanel { }`: the cream card between rounds, with `ParlourScores` for the running tally.
 */

internal enum class ParlourRim { OAK, ROSEWOOD, LEATHER, IVORY, CORAL, WALNUT }

/** Cloth by day and by night (lit, deep), the rim, and the colour of the fine line inside the rim. */
internal enum class ParlourCloth(val day: Pair<Color, Color>, val night: Pair<Color, Color>, val rim: ParlourRim, val rimDay: Pair<Color, Color>, val rimNight: Pair<Color, Color>, val inlay: Color) {
    /** Gin Rummy: moss green in honey oak. */
    MOSS(Color(0xFF6FA552) to Color(0xFF2A5A2A), Color(0xFF365F2E) to Color(0xFF102611), ParlourRim.OAK, Color(0xFFE7BD82) to Color(0xFFA06A36), Color(0xFF8E6A44) to Color(0xFF3A2414), Color(0xFFF7E7B4)),
    /** Rummy 13: indigo in carved rosewood with gold. */
    INDIGO(Color(0xFF4A68BE) to Color(0xFF1A2766), Color(0xFF2A4282) to Color(0xFF0A1232), ParlourRim.ROSEWOOD, Color(0xFFB4623A) to Color(0xFF5C2410), Color(0xFF7A3A22) to Color(0xFF2A0C06), Color(0xFFFFCB6B)),
    /** Spades: slate blue in black leather with silver. */
    SLATE(Color(0xFF4F7F9C) to Color(0xFF173650), Color(0xFF2A4C62) to Color(0xFF09192A), ParlourRim.LEATHER, Color(0xFF45454F) to Color(0xFF16161C), Color(0xFF34343E) to Color(0xFF0C0C10), Color(0xFFDCE6F2)),
    /** Hearts: dusty rose in ivory lacquer. */
    ROSE(Color(0xFFD9879A) to Color(0xFF8E3A58), Color(0xFF7E3A50) to Color(0xFF2C0E1C), ParlourRim.IVORY, Color(0xFFFBF1E4) to Color(0xFFCDB596), Color(0xFF8A7464) to Color(0xFF3A2C22), Color(0xFFFFE4EA)),
    /** Crazy Eights: peacock blue in coral lacquer. */
    PEACOCK(Color(0xFF27AECB) to Color(0xFF0B5574), Color(0xFF17677E) to Color(0xFF05222F), ParlourRim.CORAL, Color(0xFFF07A5C) to Color(0xFF9A2E1E), Color(0xFFA2412E) to Color(0xFF3E120A), Color(0xFFFFE6A6)),
    /** Tile Rummy: a chestnut leather mat in a walnut table. */
    WALNUT(Color(0xFF9C6A48) to Color(0xFF55321E), Color(0xFF5E3C28) to Color(0xFF22130A), ParlourRim.WALNUT, Color(0xFF8A5A36) to Color(0xFF3E2414), Color(0xFF5A3A22) to Color(0xFF1E1008), Color(0xFFFFD9A0))
}

private val ParlourFibres = HashMap<Int, ImageBitmap>()
private fun parlourFibres(seed: Int, leather: Boolean): ImageBitmap = ParlourFibres.getOrPut(seed * 2 + if (leather) 1 else 0) {
    val rng = Random(seed); val n = 96
    ImageBitmap(n, n).also { b ->
        val c = Canvas(b); val p = Paint()
        if (leather) repeat(900) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .02f + rng.nextFloat() * .05f); val x = rng.nextFloat() * n; val y = rng.nextFloat() * n; c.drawCircle(Offset(x, y), .6f + rng.nextFloat() * 1.6f, p) }
        else repeat(1500) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .025f + rng.nextFloat() * .045f); p.strokeWidth = 1f; val x = rng.nextFloat() * n; val y = rng.nextFloat() * n; val a = rng.nextFloat() * 3.14f; c.drawLine(Offset(x, y), Offset(x + cos(a) * 2.6f, y + sin(a) * 2.6f), p) }
    }
}

/**
 * A table: shadow, rim of its own material, cloth with fibres (or leather grain), light from the upper left.
 * [mark] draws a faint emblem round a centre with a radius and a colour; it lies at [markAt] (0..1 of the cloth).
 */
@Composable
internal fun ParlourFelt(cloth: ParlourCloth, modifier: Modifier = Modifier, shape: FeltShape = FeltShape.BOX, rim: Dp = 11.dp, markAt: Offset = Offset(.5f, .5f), mark: (DrawScope.(Offset, Float, Color) -> Unit)? = null) {
    val dark = Look.dark
    Spacer(modifier.drawWithCache {
        val w = rim.toPx(); val round = 22.dp.toPx(); val (lit, deep) = if (dark) cloth.night else cloth.day; val (ra, rb) = if (dark) cloth.rimNight else cloth.rimDay
        val outer = Rect(Offset.Zero, size); val inner = Rect(w, w, size.width - w, size.height - w)
        val outerPath = feltPath(shape, outer, round); val innerRound = (round - w * .55f).coerceAtLeast(4f); val innerPath = feltPath(shape, inner, innerRound)
        val clothBrush = com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(lit, Color.White, .07f), lerp(lit, deep, .5f), deep), Offset(size.width * .40f, size.height * .28f), size.maxDimension * .82f)
        val leather = cloth == ParlourCloth.WALNUT
        val fibres = ShaderBrush(ImageShader(parlourFibres(cloth.ordinal + 11, leather), TileMode.Repeated, TileMode.Repeated))
        val fine = 1.dp.toPx(); val rng = Random(cloth.ordinal * 13 + 5); val grain = List(90) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        val markColour = if (dark) Color.White.copy(alpha = .06f) else lerp(deep, Color.Black, .35f).copy(alpha = .16f)
        onDrawBehind {
            for (i in 0..4) withTransform({ translate(0f, i * 1.3f * fine) }) { drawPath(outerPath, Color.Black.copy(alpha = .07f)) }
            when (cloth.rim) {
                ParlourRim.OAK, ParlourRim.ROSEWOOD, ParlourRim.WALNUT -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(lerp(ra, Color.White, .08f), rb, lerp(ra, rb, .3f), rb), Offset.Zero, Offset(size.width, size.height)))
                    clipPath(outerPath) {
                        for ((a, b, c) in grain) { val y = a * size.height; drawLine(Color.Black.copy(alpha = .05f + .10f * c), Offset(0f, y), Offset(size.width, y + (b - .5f) * w * 4), fine * (.8f + c)) }
                        for ((a, b, c) in grain.take(30)) { val x = a * size.width; drawLine(Color.Black.copy(alpha = .04f + .08f * c), Offset(x, 0f), Offset(x + (b - .5f) * w * 4, size.height), fine * (.6f + c)) }
                        if (cloth.rim == ParlourRim.ROSEWOOD) { val mid = feltPath(shape, Rect(w * .5f, w * .5f, size.width - w * .5f, size.height - w * .5f), round - w * .3f); drawPath(mid, cloth.inlay.copy(alpha = .55f), style = Stroke(fine * 1.3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(fine * 2, fine * 5)))) }
                    }
                }
                ParlourRim.LEATHER -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .16f), ra, rb)))
                    val mid = feltPath(shape, Rect(w * .5f, w * .5f, size.width - w * .5f, size.height - w * .5f), round - w * .3f)
                    drawPath(mid, cloth.inlay.copy(alpha = .30f), style = Stroke(fine * 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(fine * 4, fine * 3))))
                    drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = .24f), Color.Transparent), 0f, w * 1.3f), style = Stroke(w * .5f))
                }
                ParlourRim.IVORY, ParlourRim.CORAL -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .14f), ra, rb)))
                    clipPath(outerPath) { drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent, Color.Transparent), Offset.Zero, Offset(size.width * .5f, size.height * .5f))) }
                    val mid = feltPath(shape, Rect(w * .42f, w * .42f, size.width - w * .42f, size.height - w * .42f), round - w * .3f)
                    drawPath(mid, Color.White.copy(alpha = if (dark) .18f else .45f), style = Stroke(fine))
                }
            }
            drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .25f else .5f), Color.Transparent, Color.Black.copy(alpha = .3f))), style = Stroke(fine))
            drawPath(feltPath(shape, inner.inflate(fine), innerRound + fine), Color(0xFF140A06))
            drawPath(innerPath, clothBrush); drawPath(innerPath, fibres)
            clipPath(innerPath) {
                mark?.invoke(this, Offset(inner.left + inner.width * markAt.x, inner.top + inner.height * markAt.y), minOf(inner.width, inner.height) * .26f, markColour)
                for (i in 0..6) drawPath(feltPath(shape, Rect(inner.left + i * fine * .8f, inner.top + i * fine * .9f, inner.right - i * fine * .5f, inner.bottom - i * fine * .5f), innerRound), Color.Black.copy(alpha = .085f - i * .011f), style = Stroke(fine * 1.6f))
            }
            drawPath(feltPath(shape, inner.deflate(6.dp.toPx()), (innerRound - 5.dp.toPx()).coerceAtLeast(3f)), cloth.inlay.copy(alpha = if (dark) .22f else .40f), style = Stroke(fine * 1.2f))
        }
    })
}

// ==================== PLAYERS ====================

/**
 * A computer player: [face] picks one of the casino faces. A soft ring of light while it is their turn ([active] 0..1).
 * The name card sits under the face, with [line] (such as a bid or a number of cards) beneath the name.
 */
internal fun DrawScope.parlourSeat(face: Int, c: Offset, r: Float, name: String, line: String?, ink: TextMeasurer, mood: Float = 0f, think: Float = 0f, active: Float = 0f, shut: Boolean = false, accent: Color = Color(0xFFFFD45E), dealer: Boolean = false) {
    if (active > .01f) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(accent.copy(alpha = .55f * active), Color.Transparent), c, r * 1.9f), r * 1.9f, c); drawCircle(accent.copy(alpha = active), r * 1.16f, c, style = Stroke(r * .11f)) }
    drawRival(face, c, r, mood, think, shut)
    val dp = 1.dp.toPx(); val style = TextStyle(Look.Ink, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)
    val top = ink.measure(name, style); val low = line?.let { ink.measure(it, style.copy(color = Look.Plum, fontWeight = FontWeight.Bold)) }
    val w = maxOf(top.size.width, low?.size?.width ?: 0) + 16 * dp; val h = top.size.height + (low?.size?.height ?: 0) + 4 * dp
    val t = Offset(c.x, c.y + r * 1.72f + h / 2 - 2 * dp)
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(t.x - w / 2, t.y - h / 2 + 2 * dp), Size(w, h), CornerRadius(10 * dp))
    drawRoundRect(if (active > .5f) lerp(Look.Cream, accent, .55f) else Look.Cream, Offset(t.x - w / 2, t.y - h / 2), Size(w, h), CornerRadius(10 * dp))
    drawText(top, topLeft = Offset(t.x - top.size.width / 2f, t.y - h / 2 + 2 * dp)); low?.let { drawText(it, topLeft = Offset(t.x - it.size.width / 2f, t.y - h / 2 + 2 * dp + top.size.height)) }
    if (dealer) { val d = Offset(c.x + r * .95f, c.y + r * .62f); val k = r * .30f; drawCircle(Color.Black.copy(alpha = .25f), k, d + Offset(0f, dp * 1.5f)); drawCircle(Color(0xFFFFFBF0), k, d); drawCircle(Color(0xFFB07A1E), k, d, style = Stroke(dp * 1.4f)); val m = ink.measure("D", style.copy(color = Color(0xFF3F1B45), fontSize = (11.dp.toPx() / density).sp / fontScale)); drawText(m, topLeft = d - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

/** The height a seat takes below its face's centre, for laying out. */
internal fun parlourSeatFoot(r: Float, dp: Float) = r * 1.72f + 38 * dp

/** What a player says: a cream card with a tail towards [from]. [k] 0..1 pops it in. */
internal fun DrawScope.parlourBubble(text: String, at: Offset, from: Offset, k: Float, ink: TextMeasurer, colour: Color = Color(0xFFFFFBF2)) {
    if (k <= .01f) return
    val dp = 1.dp.toPx(); val m = ink.measure(text, TextStyle(Color(0xFF2B1D24), fontSize = (14.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black))
    val w = m.size.width + 18 * dp; val h = m.size.height + 9 * dp
    val c = Offset(at.x.fitIn(w / 2 + 4 * dp, size.width - w / 2 - 4 * dp), at.y.fitIn(h / 2 + 4 * dp, size.height - h / 2 - 4 * dp))
    withTransform({ scale(.5f + .5f * k, .5f + .5f * k, c) }) {
        val tip = c + (from - c).let { d -> val l = d.getDistance().coerceAtLeast(1f); d / l * minOf(l, h * .95f) }
        val side = (tip - c).let { Offset(-it.y, it.x) }.let { it / it.getDistance().coerceAtLeast(1f) } * (h * .22f)
        val tail = Path().apply { moveTo(c.x + side.x, c.y + side.y); lineTo(tip.x, tip.y); lineTo(c.x - side.x, c.y - side.y); close() }
        drawRoundRect(Color.Black.copy(alpha = .22f * k), Offset(c.x - w / 2, c.y - h / 2 + 2.5f * dp), Size(w, h), CornerRadius(h / 2))
        drawPath(tail, colour.copy(alpha = k)); drawRoundRect(colour.copy(alpha = k), Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(h / 2))
        drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = k)
    }
}

/** A word or two on a small pill, centred on [c]. */
internal fun DrawScope.parlourPill(text: String, c: Offset, ink: TextMeasurer, fill: Color = Look.Cream, words: Color = Look.Ink, cap: Float = 13f) {
    val dp = 1.dp.toPx(); val m = ink.measure(text, TextStyle(words, fontSize = (cap.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black))
    val w = m.size.width + 16 * dp; val h = m.size.height + 6 * dp
    drawRoundRect(Color.Black.copy(alpha = .22f), Offset(c.x - w / 2, c.y - h / 2 + 2 * dp), Size(w, h), CornerRadius(h / 2))
    drawRoundRect(fill, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(h / 2)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
}

// ==================== HANDS ====================

/**
 * Left edges for [n] cards [cw] wide laid along [left]..[right], centred, overlapping as much as they must but never more than [most] of a card apart.
 * [breaks] holds the indices that start a new group: a small gap of [gap] cards is left before them.
 */
internal fun parlourFan(n: Int, cw: Float, left: Float, right: Float, most: Float = .62f, breaks: Set<Int> = emptySet(), gap: Float = .26f): List<Float> {
    if (n == 0) return emptyList()
    val gaps = breaks.count { it in 1 until n }; val room = right - left - cw
    val step = if (n == 1) 0f else minOf(cw * most, (room - gaps * cw * gap).coerceAtLeast(cw * .12f * (n - 1)) / (n - 1))
    val g = if (gaps == 0) 0f else minOf(cw * gap, ((room - step * (n - 1)) / gaps).coerceAtLeast(0f))
    val total = step * (n - 1) + g * gaps + cw; var x = (left + right) / 2 - total / 2
    return List(n) { i -> if (i > 0) { x += step; if (i in breaks) x += g }; x }
}

/** Places of [n] face-down cards of a computer's hand in a small fan round [c], each [w] wide. */
internal fun parlourBacks(n: Int, c: Offset, w: Float, spread: Float): List<Pair<Offset, Float>> = List(n) { i ->
    val q = if (n == 1) 0f else i / (n - 1f) - .5f
    Offset(c.x - w / 2 + q * spread, c.y - w * CARD_RATIO / 2 + q * q * w * .5f) to q * 26f * (spread / (w * 3f)).coerceAtMost(1f)
}

// ==================== FOUR AT A TABLE ====================

/** Four seats round a table: you at the foot, then left, across and right, with the trick in the middle. */
internal class ParlourFourPlan(val size: Size, d: Density, val wide: Boolean) {
    val dp = d.density; val edge = 18 * dp; val cw: Int; val ch: Float; val r: Float; val seats: List<Offset>; val mid: Offset; val handY: Float; val small = .42f
    init {
        val w = size.width; val h = size.height
        cw = (if (wide) minOf(h * .22f / CARD_RATIO, (w - 2 * edge) / 9f) else minOf((w - 2 * edge) / 5.2f, h * .15f / CARD_RATIO)).coerceAtMost(110 * dp).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
        r = minOf(if (wide) h * .07f else w * .075f, 30 * dp); handY = h - edge - ch
        val top = edge + r * 1.1f
        mid = if (wide) Offset(w / 2, h * .40f) else Offset(w / 2, h * .42f)
        val sideY = if (wide) mid.y - r * .4f else mid.y - ch * 1.15f
        seats = listOf(Offset(w / 2, handY), Offset(edge + r * 1.4f, sideY), Offset(w / 2, top), Offset(w - edge - r * 1.4f, sideY))
    }
    /** Where the card of [seat] lies in the trick: a little towards that seat. */
    fun inTrick(seat: Int): Offset = mid + when (seat) { 0 -> Offset(0f, ch * .40f); 1 -> Offset(-cw * .78f, 0f); 2 -> Offset(0f, -ch * .40f); else -> Offset(cw * .78f, 0f) } - Offset(cw / 2f, ch / 2)
    /** Where tricks a seat has taken are stacked. */
    fun taken(seat: Int): Offset = when (seat) { 0 -> Offset(edge + cw * .1f, handY - ch * .55f); 1 -> seats[1] + Offset(r * .2f, r * 2.9f); 2 -> seats[2] + Offset(r * 2.6f, -r * .4f); else -> seats[3] + Offset(-r * .2f, r * 2.9f) }.let { if (seat == 0) it else it - Offset(cw / 2f, ch / 2) }
    fun hand(n: Int) = parlourFan(n, cw.toFloat(), edge, size.width - edge, .62f)
    /** How wide the fan of backs for [seat] holding [n] cards is spread: kept small so it never leaves the table. */
    fun backSpread(seat: Int, n: Int) = cw * minOf(if (seat == 2) 1.7f else 1.05f, .1f * n + .15f)
    /** Centre of the fan of backs for [seat]: above the side faces, left of the face across. */
    fun backsAt(seat: Int, n: Int): Offset {
        val half = backSpread(seat, n) / 2 + cw * small * .6f
        return when (seat) {
            1 -> Offset(maxOf(seats[1].x, edge * .6f + half), seats[1].y - r * 1.75f)
            2 -> Offset(maxOf(seats[2].x - r * 1.25f - half, edge * .6f + half), seats[2].y + r * .3f)
            else -> Offset(minOf(seats[3].x, size.width - edge * .6f - half), seats[3].y - r * 1.75f)
        }
    }
}

/** Where your own little score card goes: beside your hand when there is room, else above the line of words at [y]. */
internal fun parlourMinePillAt(p: ParlourFourPlan, n: Int, y: Float): Offset? {
    val left = p.hand(n).firstOrNull() ?: p.edge
    return when {
        left - p.edge > 136 * p.dp -> Offset(left - 70 * p.dp, p.handY + p.ch * .5f)
        // A short wide screen has no free corner: the caller folds the words into its line instead.
        p.wide -> null
        else -> Offset(p.size.width - p.edge - 60 * p.dp, y - 50 * p.dp)
    }
}

// ==================== BETWEEN ROUNDS ====================

/** The cream card between rounds: a title, a line, what the game puts in, and its buttons. */
@Composable
internal fun ParlourPanel(title: String, line: String? = null, width: Dp = 300.dp, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 14.dp) {
        Column(Modifier.width(width).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            if (line != null) Text(line, fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
            content()
        }
    }

/** A small table of numbers: one row per line, the first column for names. The [mark]ed row is shown bold on a light band. */
@Composable
internal fun ParlourScores(head: List<String>, rows: List<List<String>>, mark: Int = -1) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val cell: @Composable RowScope.(String, Int, Boolean, Boolean) -> Unit = { t, i, bold, soft -> Text(t, Modifier.weight(if (i == 0) 1.5f else 1f), fontSize = if (soft) 13.sp else 14.sp, lineHeight = 18.sp, fontWeight = if (bold) FontWeight.Black else FontWeight.Bold, color = if (soft) Look.InkSoft else Look.Ink, textAlign = if (i == 0) TextAlign.Start else TextAlign.End, maxLines = 1) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) { head.forEachIndexed { i, t -> cell(t, i, false, true) } }
    rows.forEachIndexed { r, row ->
        Surface(color = if (r == mark) Look.CreamDeep else Color.Transparent, shape = RoundedCornerShape(10.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)) { row.forEachIndexed { i, t -> cell(t, i, r == mark || i == row.lastIndex, false) } }
        }
    }
}

/** Ease 0..1 between [a] and [b] seconds, for the guides' moving pictures. */
internal fun parlourEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
internal fun parlourHump(k: Float) = sin(k * kotlin.math.PI.toFloat())


/** coerceIn that never throws: when the bubble is wider than the table, it sits in the middle. */
private fun Float.fitIn(lo: Float, hi: Float): Float = if (lo <= hi) coerceIn(lo, hi) else (lo + hi) / 2f
