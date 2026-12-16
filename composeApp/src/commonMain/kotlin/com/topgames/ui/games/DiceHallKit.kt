package com.topgames.ui.games

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.Look
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * THE CHANCE HALL: what the dice, ball and number games (Craps, Keno, Sic Bo, Gem Mines, Limbo, Bingo Hall) share, on top of CasinoKit.kt.
 * 1. `ChanceFelt(ChanceCloth(...), Modifier)`: a table with a cloth and rim of its own colours, light and dark. `chanceInner(size, rim)` is the cloth inside.
 * 2. `chanceWords(...)`: words printed into the cloth, in a plain or a serif face.
 * 3. `drawChanceBall(...)`: a glossy numbered lottery ball with a white band, for Keno and Bingo.
 */

/** What a rim is made of. */
internal enum class ChanceRim { WALNUT, LEATHER, BRASS, CHROME }

/** Cloth by day and by night (lit, deep), and the rim's material and colours. [print] is the colour of words in the cloth. */
internal class ChanceCloth(
    val day: Pair<Color, Color>, val night: Pair<Color, Color>, val rim: ChanceRim, val rimDay: Pair<Color, Color>, val rimNight: Pair<Color, Color>,
    val inlay: Color, val seed: Int
)

private val ChanceFibres = HashMap<Int, ImageBitmap>()
private fun chanceFibre(seed: Int): ImageBitmap = ChanceFibres.getOrPut(seed) {
    val rng = Random(seed); val n = 96
    ImageBitmap(n, n).also { b -> val c = Canvas(b); val p = Paint(); repeat(1600) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .022f + rng.nextFloat() * .045f); p.strokeWidth = 1f; val x = rng.nextFloat() * n; val y = rng.nextFloat() * n; val a = rng.nextFloat() * 3.14f; c.drawLine(Offset(x, y), Offset(x + cos(a) * 2.6f, y + sin(a) * 2.6f), p) } }
}

/** The cloth inside a table of [size] with a rim [rim] pixels wide. */
internal fun chanceInner(size: Size, rim: Float) = Rect(rim, rim, size.width - rim, size.height - rim)

/** A table: soft shadow, rim of its own material, cloth with fibres lit from the upper left, a thin inlay line. */
@Composable
internal fun ChanceFelt(cloth: ChanceCloth, modifier: Modifier = Modifier, rim: Dp = 12.dp, round: Dp = 22.dp) {
    val dark = Look.dark
    Spacer(modifier.drawWithCache {
        val w = rim.toPx(); val rr = round.toPx(); val (lit, deep) = if (dark) cloth.night else cloth.day; val (ra, rb) = if (dark) cloth.rimNight else cloth.rimDay
        val outer = Rect(Offset.Zero, size); val inner = chanceInner(size, w)
        val outerPath = Path().apply { addRoundRect(RoundRect(outer, CornerRadius(rr))) }; val ir = (rr - w * .55f).coerceAtLeast(4f)
        val innerPath = Path().apply { addRoundRect(RoundRect(inner, CornerRadius(ir))) }
        val clothBrush = com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(lit, Color.White, .07f), lerp(lit, deep, .5f), deep), Offset(size.width * .38f, size.height * .26f), size.maxDimension * .85f)
        val fibre = ShaderBrush(ImageShader(chanceFibre(cloth.seed), TileMode.Repeated, TileMode.Repeated))
        val fine = 1.dp.toPx(); val rng = Random(cloth.seed * 7 + 1); val grain = List(80) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        onDrawBehind {
            for (i in 0..5) withTransform({ translate(0f, i * 1.4f * fine) }) { drawPath(outerPath, Color.Black.copy(alpha = .06f)) }
            when (cloth.rim) {
                ChanceRim.WALNUT -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(ra, rb, lerp(ra, rb, .35f), rb), Offset.Zero, Offset(size.width, size.height)))
                    clipPath(outerPath) { for ((a, b, c) in grain) { val y = a * size.height; drawLine(Color.Black.copy(alpha = .05f + .09f * c), Offset(0f, y), Offset(size.width, y + (b - .5f) * w * 3), fine * (1f + c)) } }
                    drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), 0f, w * 1.4f), style = Stroke(w * .45f))
                }
                ChanceRim.LEATHER -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .16f), ra, rb)))
                    val mid = Path().apply { addRoundRect(RoundRect(outer.deflate(w * .5f), CornerRadius(rr - w * .3f))) }
                    drawPath(mid, Color.White.copy(alpha = .18f), style = Stroke(fine * 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(fine * 4, fine * 3))))
                    drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = .24f), Color.Transparent), 0f, w * 1.2f), style = Stroke(w * .5f))
                }
                ChanceRim.BRASS -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(lerp(ra, Color.White, .32f), rb, ra, lerp(rb, Color.Black, .2f), ra), Offset.Zero, Offset(size.width * .6f, size.height)))
                    drawPath(Path().apply { addRoundRect(RoundRect(outer.deflate(w * .45f), CornerRadius(rr - w * .3f))) }, Color.White.copy(alpha = .35f), style = Stroke(fine * 1.4f))
                }
                ChanceRim.CHROME -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(lerp(ra, Color.White, .5f), rb, lerp(ra, Color.White, .2f), lerp(rb, Color.Black, .25f), ra), Offset.Zero, Offset(size.width * .4f, size.height)))
                    drawPath(Path().apply { addRoundRect(RoundRect(outer.deflate(w * .3f), CornerRadius(rr - w * .2f))) }, Color.White.copy(alpha = .45f), style = Stroke(fine))
                    drawPath(Path().apply { addRoundRect(RoundRect(outer.deflate(w * .7f), CornerRadius(rr - w * .5f))) }, Color.Black.copy(alpha = .25f), style = Stroke(fine))
                }
            }
            drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .25f else .5f), Color.Transparent, Color.Black.copy(alpha = .3f))), style = Stroke(fine))
            drawPath(Path().apply { addRoundRect(RoundRect(inner.inflate(fine), CornerRadius(ir + fine))) }, Color(0xFF120A06))
            drawPath(innerPath, clothBrush); drawPath(innerPath, fibre)
            clipPath(innerPath) {
                for (i in 0..6) drawRoundRect(Color.Black.copy(alpha = .09f - i * .012f), Offset(inner.left + i * fine * .8f, inner.top + i * fine * .9f), Size(inner.width - i * fine * 1.3f, inner.height - i * fine * 1.4f), CornerRadius(ir), style = Stroke(fine * 1.6f))
            }
            drawRoundRect(cloth.inlay.copy(alpha = if (dark) .24f else .40f), inner.topLeft + Offset(6.dp.toPx(), 6.dp.toPx()), Size(inner.width - 12.dp.toPx(), inner.height - 12.dp.toPx()), CornerRadius((ir - 5.dp.toPx()).coerceAtLeast(3f)), style = Stroke(fine * 1.2f))
        }
    })
}

/** Words printed into the cloth, centred on [c]; [cap] is the size in pixels. */
internal fun DrawScope.chanceWords(text: String, c: Offset, cap: Float, color: Color, ink: TextMeasurer, weight: FontWeight = FontWeight.Black, serif: Boolean = false, italic: Boolean = false, spacing: Float = 0f, alpha: Float = 1f) {
    val m = ink.measure(text, TextStyle(color, fontSize = (cap / density).sp / fontScale, fontWeight = weight, fontFamily = if (serif) FontFamily.Serif else FontFamily.Default, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, letterSpacing = (spacing / density).sp / fontScale))
    drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = alpha)
}

/** How wide [text] would be at [cap] pixels. */
internal fun DrawScope.chanceWidth(text: String, cap: Float, ink: TextMeasurer, weight: FontWeight = FontWeight.Black, serif: Boolean = false): Float =
    ink.measure(text, TextStyle(fontSize = (cap / density).sp / fontScale, fontWeight = weight, fontFamily = if (serif) FontFamily.Serif else FontFamily.Default)).size.width.toFloat()

/** A glossy lottery ball of [colour] with a white middle and its number. [spin] 0..1 turns the band a little, as if rolling. */
internal fun DrawScope.drawChanceBall(c: Offset, r: Float, colour: Color, number: Int, ink: TextMeasurer, spin: Float = 0f, alpha: Float = 1f, shadow: Boolean = true) {
    if (shadow) drawOval(Color.Black.copy(alpha = .26f * alpha), Offset(c.x - r * .9f, c.y + r * .72f), Size(r * 1.9f, r * .5f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(colour, Color.White, .45f), colour, lerp(colour, Color.Black, .35f)), c - Offset(r * .35f, r * .4f), r * 1.55f), r, c, alpha = alpha)
    val off = (spin - .5f) * r * .5f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFF2ECE4)), c + Offset(off - r * .1f, -r * .12f), r * .7f), r * .58f, c + Offset(off, 0f), alpha = alpha)
    chanceWords("$number", c + Offset(off, r * .02f), r * (if (number >= 10) .62f else .72f), Color(0xFF231A26), ink, alpha = alpha)
    drawCircle(Color.White.copy(alpha = .55f * alpha), r * .2f, c - Offset(r * .45f, r * .5f))
    drawCircle(Color.White.copy(alpha = .9f * alpha), r * .08f, c - Offset(r * .5f, r * .55f))
}

/** The largest size up to [cap] at which [text] fits in [width] pixels. */
internal fun DrawScope.chanceFit(text: String, cap: Float, width: Float, ink: TextMeasurer, weight: FontWeight = FontWeight.Black, serif: Boolean = false): Float {
    val w = chanceWidth(text, cap, ink, weight, serif); return if (w <= width) cap else cap * width / w
}
