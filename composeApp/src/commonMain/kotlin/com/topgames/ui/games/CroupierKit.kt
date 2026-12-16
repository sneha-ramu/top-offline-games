package com.topgames.ui.games

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * THE CROUPIER'S ROOM: what Andar Bahar, Three Card Poker, Caribbean Stud, Omaha and Pai Gow Poker share, on top of CasinoKit.kt and CardKit.kt.
 * 1. `CroupierFelt(CroupierCloths.X, Modifier)`: a table with a cloth and rim of its own, light and dark, in its own layer so moving cards never repaint it.
 * 2. `croupierSpot(...)`: a place to bet, with its name, what it pays and the chips on it; `croupierWords` for small words on a dark plate.
 * 3. `CroupierChipBar`: the chips to choose from and the main button, under the table or in the side column.
 * 4. `croupierLotus`, `croupierMandala`: printed ornaments for the cloth.
 */

/** One table's cloth by day and by night (lit, deep), its rim, and the colour of the fine line printed inside the rim. */
internal class CroupierCloth(val day: Pair<Color, Color>, val night: Pair<Color, Color>, val rim: RimKind, val rimDay: Pair<Color, Color>, val rimNight: Pair<Color, Color>, val inlay: Color, val seed: Int)

internal object CroupierCloths {
    /** Andar Bahar: peacock blue in a brass rail. */
    val Peacock = CroupierCloth(Color(0xFF1F86A8) to Color(0xFF0B3D63), Color(0xFF175E7E) to Color(0xFF051C33), RimKind.BRASS, Color(0xFFF6D88E) to Color(0xFFA0712A), Color(0xFFC9A257) to Color(0xFF5A3A12), Color(0xFFFFD98A), 21)
    /** Three Card Poker: royal blue in cream padded leather. */
    val Royal = CroupierCloth(Color(0xFF3E63C9) to Color(0xFF16267A), Color(0xFF26408E) to Color(0xFF0A1138), RimKind.LEATHER, Color(0xFFF1E2C6) to Color(0xFFB79C74), Color(0xFF8C7656) to Color(0xFF3A2C1C), Color(0xFFFFE6A8), 22)
    /** Caribbean Stud: sea green in pale driftwood. */
    val Reef = CroupierCloth(Color(0xFF22B59A) to Color(0xFF0B6A63), Color(0xFF167567) to Color(0xFF062E2C), RimKind.WOOD, Color(0xFFE8CFA0) to Color(0xFFAE8A56), Color(0xFF8C7048) to Color(0xFF3C2C16), Color(0xFFFFF0B8), 23)
    /** Omaha: wine and slate in dark leather. */
    val Claret = CroupierCloth(Color(0xFF9E2F4E) to Color(0xFF4A0F28), Color(0xFF6A1E36) to Color(0xFF240612), RimKind.LEATHER, Color(0xFF5A4636) to Color(0xFF231812), Color(0xFF3E3026) to Color(0xFF140D09), Color(0xFFF2C46A), 24)
    /** Pai Gow Poker: midnight indigo in black lacquer and gold. */
    val Indigo = CroupierCloth(Color(0xFF4B3FA8) to Color(0xFF1C1458), Color(0xFF2F2878) to Color(0xFF0C0828), RimKind.LACQUER, Color(0xFF3A2A2A) to Color(0xFF120A0A), Color(0xFF2A1C1E) to Color(0xFF0A0506), Color(0xFFFFD36A), 25)
}

private val CroupierTiles = HashMap<Int, ImageBitmap>()
private fun croupierTile(seed: Int): ImageBitmap = CroupierTiles.getOrPut(seed) {
    val rng = Random(seed); val n = 96
    ImageBitmap(n, n).also { b -> val c = Canvas(b); val p = Paint(); repeat(1500) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .025f + rng.nextFloat() * .045f); p.strokeWidth = 1f; val x = rng.nextFloat() * n; val y = rng.nextFloat() * n; val a = rng.nextFloat() * 3.14f; c.drawLine(Offset(x, y), Offset(x + cos(a) * 2.6f, y + sin(a) * 2.6f), p) } }
}

/**
 * A table: shadow, rim of its own material, cloth with fibres, light from the upper left. [print] draws what is printed on the cloth
 * (inside the rim, given that area); it is painted once with the table, so keep moving things out of it.
 */
@Composable
internal fun CroupierFelt(cloth: CroupierCloth, modifier: Modifier = Modifier, shape: FeltShape = FeltShape.BOX, rim: Dp = 11.dp, print: DrawScope.(Rect) -> Unit = {}) {
    val dark = Look.dark
    Spacer(modifier.graphicsLayer { }.drawWithCache {
        val w = rim.toPx(); val round = 22.dp.toPx(); val (lit, deep) = if (dark) cloth.night else cloth.day; val (ra, rb) = if (dark) cloth.rimNight else cloth.rimDay
        val outer = Rect(Offset.Zero, size); val inner = Rect(w, w, size.width - w, size.height - w)
        val outerPath = feltPath(shape, outer, round); val innerPath = feltPath(shape, inner, (round - w * .55f).coerceAtLeast(4f))
        val glow = com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(lit, Color.White, .08f), lerp(lit, deep, .5f), deep), Offset(size.width * .40f, size.height * .30f), size.maxDimension * .80f)
        val felt = ShaderBrush(ImageShader(croupierTile(cloth.seed), TileMode.Repeated, TileMode.Repeated))
        val fine = 1.dp.toPx(); val rng = Random(cloth.seed * 7 + 1)
        val grain = List(70) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        onDrawBehind {
            for (i in 0..4) withTransform({ translate(0f, i * 1.3f * fine) }) { drawPath(outerPath, Color.Black.copy(alpha = .07f)) }
            when (cloth.rim) {
                RimKind.WOOD -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(ra, rb, lerp(ra, rb, .35f), rb), Offset.Zero, Offset(size.width, size.height)))
                    clipPath(outerPath) { for ((a, b, c) in grain) { val y = a * size.height; drawLine(Color.Black.copy(alpha = .05f + .09f * c), Offset(0f, y), Offset(size.width, y + (b - .5f) * w * 3), fine * (1f + c)) } }
                }
                RimKind.LACQUER -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .10f), ra, rb)))
                    clipPath(outerPath) { drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .18f), Color.Transparent, Color.Transparent), Offset.Zero, Offset(size.width * .5f, size.height * .5f))) }
                    drawPath(feltPath(shape, Rect(w * .5f, w * .5f, size.width - w * .5f, size.height - w * .5f), round - w * .3f), cloth.inlay.copy(alpha = .55f), style = Stroke(fine * 1.2f))
                }
                RimKind.LEATHER -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .14f), ra, rb)))
                    val mid = feltPath(shape, Rect(w * .5f, w * .5f, size.width - w * .5f, size.height - w * .5f), round - w * .3f)
                    drawPath(mid, (if (ra.luminanceish() > .5f) Color(0xFF6A4A2A) else Color.White).copy(alpha = .22f), style = Stroke(fine * 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(fine * 4, fine * 3))))
                    drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), 0f, w * 1.2f), style = Stroke(w * .5f))
                }
                RimKind.BRASS -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(lerp(ra, Color.White, .3f), rb, ra, lerp(rb, Color.Black, .2f), ra), Offset.Zero, Offset(size.width * .6f, size.height)))
                    val mid = feltPath(shape, Rect(w * .45f, w * .45f, size.width - w * .45f, size.height - w * .45f), round - w * .3f)
                    drawPath(mid, Color.White.copy(alpha = .35f), style = Stroke(fine * 1.4f))
                }
            }
            drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .25f else .5f), Color.Transparent, Color.Black.copy(alpha = .3f))), style = Stroke(fine))
            drawPath(feltPath(shape, inner.inflate(fine), round - w * .55f + fine), Color(0xFF140A06))
            drawPath(innerPath, glow); drawPath(innerPath, felt)
            clipPath(innerPath) {
                print(inner)
                for (i in 0..6) drawPath(feltPath(shape, Rect(inner.left + i * fine * .8f, inner.top + i * fine * .9f, inner.right - i * fine * .5f, inner.bottom - i * fine * .5f), round - w * .55f), Color.Black.copy(alpha = .085f - i * .011f), style = Stroke(fine * 1.6f))
            }
            drawPath(feltPath(shape, inner.deflate(6.dp.toPx()), (round - w * .55f - 5.dp.toPx()).coerceAtLeast(3f)), cloth.inlay.copy(alpha = if (dark) .22f else .38f), style = Stroke(fine * 1.2f))
        }
    })
}

private fun Color.luminanceish() = red * .3f + green * .59f + blue * .11f

/**
 * A place to bet: a soft panel of [colour] with a gold edge, its [title] and what it [pays], and [amount] in chips.
 * [lit] 0..1 lights it as the winner; [dim] shades a spot that lost.
 */
internal fun DrawScope.croupierSpot(r: Rect, title: String, pays: String, colour: Color, amount: Int, ink: TextMeasurer, dp: Float, lit: Float = 0f, dim: Float = 0f, gold: Color = Color(0xFFFFD98A), titleCap: Float = 16f, chipsRight: Boolean = false) {
    val round = CornerRadius(minOf(r.height, r.width) * .26f)
    if (lit > .01f) drawRoundRect(gold.copy(alpha = .45f * lit), r.topLeft - Offset(5 * dp, 5 * dp), Size(r.width + 10 * dp, r.height + 10 * dp), CornerRadius(round.x + 5 * dp))
    drawRoundRect(Color.Black.copy(alpha = .22f), r.topLeft + Offset(0f, 2 * dp), r.size, round)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(colour, Color.White, .10f).copy(alpha = .78f), lerp(colour, Color.Black, .35f).copy(alpha = .78f)), r.top, r.bottom), r.topLeft, r.size, round)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .20f), Color.Transparent), r.top, r.top + r.height * .45f), r.topLeft + Offset(2 * dp, 2 * dp), Size(r.width - 4 * dp, r.height * .45f), round)
    drawRoundRect(lerp(gold, Color.White, .3f * lit), r.topLeft, r.size, round, style = Stroke((1.6f + 1.4f * lit) * dp))
    val cap = minOf(titleCap * dp, r.height * .30f, r.width * .2f).coerceAtLeast(10 * dp)
    val small = (12.5f * dp).coerceAtMost(r.height * .26f).coerceAtLeast(9.5f * dp)
    val hasPays = pays.isNotEmpty()
    val tx = if (chipsRight && amount > 0) r.left + (r.width - r.height * .7f) / 2 else r.center.x
    clothWords(title, Offset(tx, r.top + r.height * (if (hasPays) .36f else .5f)), cap, Color.White, ink, spacing = .5f * dp)
    if (hasPays) clothWords(pays, Offset(tx, r.top + r.height * .68f), small, gold, ink, FontWeight.Bold)
    if (amount > 0) {
        val cr = minOf(r.height * .26f, r.width * .17f, 17 * dp)
        val at = if (chipsRight) Offset(r.right - r.height * .36f - cr * .2f, r.center.y + cr * .55f) else Offset(r.right - cr * 1.35f, r.bottom - cr * 1.05f)
        drawChipPile(at, cr, amount, ink, 5)
    }
    if (dim > .01f) drawRoundRect(Color.Black.copy(alpha = .40f * dim), r.topLeft, r.size, round)
}

/** Small words on a dark round plate, centred on [c]; [cap] high. Returns the plate's width. */
internal fun DrawScope.croupierWords(text: String, c: Offset, cap: Float, ink: TextMeasurer, colour: Color = Color.White, plate: Color = Color.Black.copy(alpha = .42f)): Float {
    val m = ink.measure(text, TextStyle(colour, fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black))
    val w = m.size.width + cap * 1.1f; val h = m.size.height + cap * .35f
    drawRoundRect(plate, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(h / 2))
    drawText(m, topLeft = Offset(c.x - m.size.width / 2f, c.y - m.size.height / 2f)); return w
}

/** A lotus of [n] gold petals round [c], [r] across: printed on the cloth or lit behind a card. */
internal fun DrawScope.croupierLotus(c: Offset, r: Float, colour: Color, n: Int = 12, fill: Boolean = false, line: Float = r * .03f) {
    for (k in 0 until n) withTransform({ rotate(k * 360f / n, c) }) {
        val petal = Path().apply { moveTo(c.x, c.y - r * .38f); cubicTo(c.x + r * .26f, c.y - r * .55f, c.x + r * .16f, c.y - r * .9f, c.x, c.y - r); cubicTo(c.x - r * .16f, c.y - r * .9f, c.x - r * .26f, c.y - r * .55f, c.x, c.y - r * .38f); close() }
        if (fill) drawPath(petal, colour) else drawPath(petal, colour, style = Stroke(line, cap = StrokeCap.Round))
    }
    drawCircle(colour, r * .30f, c, style = Stroke(line)); drawCircle(colour, r * .22f, c, style = Stroke(line * .8f))
}

/** Rings of dots and petals, a quiet ornament for the middle of a cloth. */
internal fun DrawScope.croupierMandala(c: Offset, r: Float, colour: Color) {
    val line = r * .016f
    drawCircle(colour, r, c, style = Stroke(line)); drawCircle(colour, r * .94f, c, style = Stroke(line * .7f))
    for (k in 0 until 36) { val a = k * 10f * PI.toFloat() / 180f; drawCircle(colour, r * .018f, c + Offset(cos(a), sin(a)) * (r * .97f)) }
    croupierLotus(c, r * .86f, colour, 16, line = line)
    croupierLotus(c, r * .5f, colour, 8, line = line)
}

/** The chips to choose from and the main button: in one row under the table, or stacked in the side column. */
@Composable
internal fun CroupierChipBar(values: List<Int>, chip: Int, ink: TextMeasurer, wide: Boolean, main: String, quiet: Boolean, pick: (Int) -> Unit, onMain: () -> Unit) =
    Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(values, chip, { true }, ink, t, if (wide) 44.dp else 48.dp) { pick(it) } }
        val go: @Composable (Modifier) -> Unit = { t -> LookButton(main, t, quiet = quiet, height = 50.dp) { onMain() } }
        if (wide) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
        else Row(Modifier.fillMaxWidth().height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(132.dp)) }
    }

/** Chips fly from [from] to [to] in a short stream; [first] is told when the first one lands. */
internal fun croupierStream(sparks: Sparks, from: Offset, to: Offset, amount: Int, r: Float, ink: TextMeasurer, wait: Float = 0f, n: Int = 4, first: () -> Unit = {}) {
    val chips = casinoStack(amount).take(n).ifEmpty { listOf(5) }
    chips.forEachIndexed { k, c -> sparks.fly(from, to, .45f, wait + k * .06f, if (to.y > from.y) .12f else -.12f, { if (k == 0) first() }) { q, _ -> drawChip(q, r, c, ink) } }
}

/** The smoothstep of [t] between [a] and [b], for guides and covers. */
internal fun croupierEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/**
 * A betting circle printed on the cloth, [r] across, with its [title] under it and [amount] in chips on it.
 * [diamond] prints it as a diamond instead (side bets). [lit] glows it as paid; [dim] shades it as lost; [ready] rings it as a place to tap.
 */
internal fun DrawScope.croupierCircle(c: Offset, r: Float, title: String, amount: Int, ink: TextMeasurer, dp: Float, gold: Color = Color(0xFFFFE6A8), diamond: Boolean = false, lit: Float = 0f, dim: Float = 0f, ready: Boolean = false, words: Float = 12.5f) {
    if (lit > .01f) drawWinGlow(c, r * 2.1f, lit)
    val line = 2.2f * dp
    val shape = Path().apply { if (diamond) { moveTo(c.x, c.y - r * 1.12f); lineTo(c.x + r * 1.12f, c.y); lineTo(c.x, c.y + r * 1.12f); lineTo(c.x - r * 1.12f, c.y); close() } else addOval(Rect(c, r)) }
    drawPath(shape, Color.Black.copy(alpha = .16f))
    drawPath(shape, lerp(gold, Color.White, .4f * lit).copy(alpha = if (ready) .95f else .7f), style = Stroke(line + 1.4f * dp * lit))
    val inner = Path().apply { if (diamond) { moveTo(c.x, c.y - r * .9f); lineTo(c.x + r * .9f, c.y); lineTo(c.x, c.y + r * .9f); lineTo(c.x - r * .9f, c.y); close() } else addOval(Rect(c, r * .84f)) }
    drawPath(inner, gold.copy(alpha = .35f), style = Stroke(dp))
    if (amount > 0) drawChipPile(c + Offset(0f, r * .3f), minOf(r * .52f, 19 * dp), amount, ink, 6)
    else clothWords(title.take(1), c, r * .6f, gold.copy(alpha = .32f), ink)
    clothWords(title, Offset(c.x, c.y + r * (if (diamond) 1.12f else 1f) + 11 * dp), words * dp, gold.copy(alpha = .92f), ink)
    if (dim > .01f) drawPath(shape, Color.Black.copy(alpha = .35f * dim))
}

/** The rows of a pay table printed on the cloth: a title, then each kind with what it pays, inside [r]. */
internal fun DrawScope.croupierPays(r: Rect, title: String, rows: List<Pair<String, String>>, ink: TextMeasurer, dp: Float, gold: Color = Color(0xFFFFE6A8), lit: Int = -1) {
    if (r.height < 70 * dp || r.width < 90 * dp) return
    val cap = minOf(r.height / (rows.size + 1.6f) * .62f, r.width * .074f, 13.5f * dp).coerceAtLeast(9 * dp); val step = cap * 1.55f
    drawRoundRect(Color.Black.copy(alpha = .16f), r.topLeft, r.size, CornerRadius(10 * dp)); drawRoundRect(gold.copy(alpha = .35f), r.topLeft, r.size, CornerRadius(10 * dp), style = Stroke(dp))
    val top = r.top + (r.height - step * (rows.size + 1)) / 2 + step / 2
    clothWords(title, Offset(r.center.x, top), cap * 1.02f, gold, ink)
    rows.forEachIndexed { i, (a, b) -> val y = top + step * (i + 1); val on = i == lit
        if (on) drawRoundRect(gold.copy(alpha = .3f), Offset(r.left + 4 * dp, y - step / 2), Size(r.width - 8 * dp, step), CornerRadius(step / 2))
        sideWords(a, Offset(r.left + 9 * dp, y), cap, Color.White.copy(alpha = if (on) 1f else .82f), ink); sideWords(b, Offset(r.right - 9 * dp, y), cap, gold.copy(alpha = if (on) 1f else .85f), ink, right = true, weight = FontWeight.Black) }
}
