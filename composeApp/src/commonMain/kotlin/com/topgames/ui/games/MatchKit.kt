package com.topgames.ui.games

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.topgames.ui.GameTable
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Parts shared by the matching and merging games: pictures kept ready, wood, small drawings from path strings.

/** 0 before [a], 1 after [b], a soft curve between. For guide pictures and covers. */
internal fun matchEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
internal fun matchMix(a: Offset, b: Offset, t: Float) = a + (b - a) * t
internal fun matchMix(a: Float, b: Float, t: Float) = a + (b - a) * t
/** Up and back once. */
internal fun matchBump(t: Float) = sin(t.coerceIn(0f, 1f) * PI.toFloat())

/** A [GameTable] whose upright board takes all the height there is: its shape lies between [slim] and [stout] (width by height). */
@Composable
internal fun MatchTable(
    slim: Float, stout: Float, wide: Float,
    top: @Composable (modifier: Modifier, wide: Boolean) -> Unit, tools: @Composable (modifier: Modifier, wide: Boolean) -> Unit, board: @Composable BoxScope.(wide: Boolean) -> Unit
) = BoxWithConstraints {
    val upright = ((minOf(maxWidth, 620.dp) - 24.dp) / (maxHeight - 200.dp).coerceAtLeast(120.dp)).coerceIn(slim, stout)
    GameTable(ratio = { if (it) wide else upright }, top = top, tools = tools, board = board)
}

/** Draws each picture once into a bitmap and then only copies it, so a full board stays light on a cheap phone. */
internal class MatchSprites {
    private val kept = HashMap<String, ImageBitmap>()
    fun get(name: String, w: Int, h: Int = w, paint: DrawScope.() -> Unit): ImageBitmap = kept.getOrPut("$name/$w/$h") {
        if (kept.size > 260) kept.clear()
        ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1)).also { CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(w.toFloat(), h.toFloat()), paint) }
    }
}

/** Puts a kept picture with its middle at [c]. */
internal fun DrawScope.putSprite(img: ImageBitmap, c: Offset, w: Float, h: Float, alpha: Float = 1f, tint: androidx.compose.ui.graphics.ColorFilter? = null) {
    val iw = w.roundToInt(); val ih = h.roundToInt(); if (iw < 1 || ih < 1 || alpha <= .004f) return
    withTransform({ translate(c.x - w / 2, c.y - h / 2) }) { drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset.Zero, IntSize(iw, ih), alpha.coerceIn(0f, 1f), colorFilter = tint, filterQuality = FilterQuality.Medium) }
}

/** Words inside a drawing, [px] tall whatever text size the phone is set to. */
internal fun DrawScope.matchText(ink: TextMeasurer, text: String, c: Offset, px: Float, color: Color, alpha: Float = 1f, weight: FontWeight = FontWeight.Black, shadow: Color? = null) {
    val m = ink.measure(text, TextStyle(color, fontSize = px.toSp(), fontWeight = weight, shadow = shadow?.let { Shadow(it, Offset(0f, px * .05f), px * .10f) }), softWrap = false, maxLines = 1, density = this)
    drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = alpha)
}

/**
 * Small pictures written as path strings on a 100 × 100 sheet. Light always comes from the upper left.
 * Paths are read once and kept.
 */
internal object MatchInk {
    private val read = HashMap<String, Path>()
    fun path(d: String): Path = read.getOrPut(d) { PathParser().parsePathString(d).toPath() }
}

/** The 100 × 100 sheet laid over a square of side [s] round [c]. */
internal inline fun DrawScope.sheet(c: Offset, s: Float, turn: Float = 0f, crossinline paint: DrawScope.() -> Unit) =
    withTransform({ translate(c.x - s / 2, c.y - s / 2); if (turn != 0f) rotate(turn, Offset(s / 2, s / 2)); scale(s / 100f, s / 100f, Offset.Zero) }) { paint() }

/** A shape with its own light: pale at the upper left, deep at the lower right. */
internal fun DrawScope.solid(d: String, light: Color, deep: Color, edge: Color? = null, line: Float = 2.4f) = solid(MatchInk.path(d), light, deep, edge, line)
internal fun DrawScope.solid(p: Path, light: Color, deep: Color, edge: Color? = null, line: Float = 2.4f) {
    val b = p.getBounds()
    drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(light, lerp(light, deep, .45f), deep), Offset(b.left + b.width * .32f, b.top + b.height * .26f), maxOf(b.width, b.height, 1f) * .86f))
    if (edge != null) drawPath(p, edge, style = Stroke(line, join = StrokeJoin.Round, cap = StrokeCap.Round))
}
internal fun DrawScope.flat(d: String, color: Color) = drawPath(MatchInk.path(d), color)
internal fun DrawScope.line(d: String, color: Color, w: Float = 3f) = drawPath(MatchInk.path(d), color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
internal fun DrawScope.shine(x: Float, y: Float, w: Float, h: Float, a: Float = .55f, turn: Float = -28f) =
    withTransform({ rotate(turn, Offset(x, y)) }) { drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = a), Color.White.copy(alpha = a * .25f)), y - h / 2, y + h / 2), Offset(x - w / 2, y - h / 2), Size(w, h)) }

internal class MatchWood(val light: Color, val body: Color, val deep: Color) {
    companion object {
        val Walnut = MatchWood(Color(0xFFC08A5C), Color(0xFF96623B), Color(0xFF5E3820))
        val Maple = MatchWood(Color(0xFFF1CF9D), Color(0xFFDCAB6E), Color(0xFFA87440))
        val Cherry = MatchWood(Color(0xFFD9906A), Color(0xFFB7663F), Color(0xFF743820))
    }
}

/** A planed board with grain, a lit upper edge and a dark foot. */
internal fun DrawScope.drawWood(at: Offset, area: Size, radius: Float, wood: MatchWood, seed: Int = 3, upright: Boolean = false, foot: Float = radius * .30f) {
    val r = CornerRadius(radius); val whole = Path().apply { addRoundRect(RoundRect(Rect(at, area), r)) }
    drawRoundRect(lerp(wood.deep, Color.Black, .25f), at + Offset(0f, foot), area, r)
    drawPath(whole, if (upright) Brush.horizontalGradient(listOf(wood.light, wood.body, lerp(wood.body, wood.deep, .35f)), at.x, at.x + area.width) else Brush.verticalGradient(listOf(wood.light, wood.body, lerp(wood.body, wood.deep, .35f)), at.y, at.y + area.height))
    clipPath(whole) {
        val rng = Random(seed); val long = if (upright) area.height else area.width; val across = if (upright) area.width else area.height; val n = (across / (radius * .24f).coerceAtLeast(3f)).toInt().coerceIn(5, 40)
        for (i in 0 until n) {
            val y = across * (i + rng.nextFloat()) / n; val sway = across * .05f * (rng.nextFloat() - .5f); val dark = rng.nextFloat()
            fun q(x: Float, v: Float) = if (upright) at + Offset(v, x) else at + Offset(x, v)
            val p = Path().apply { val a = q(0f, y); moveTo(a.x, a.y); val b = q(long * .3f, y + sway * 2); val c = q(long * .65f, y - sway * 2); val d = q(long, y + sway); cubicTo(b.x, b.y, c.x, c.y, d.x, d.y) }
            drawPath(p, if (dark > .25f) wood.deep.copy(alpha = .10f + .14f * dark) else Color.White.copy(alpha = .16f), style = Stroke((radius * (.02f + .05f * rng.nextFloat())).coerceAtLeast(.8f)))
        }
    }
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .50f), Color.Transparent, wood.deep.copy(alpha = .55f)), at.y, at.y + area.height), at, area, r, style = Stroke((radius * .08f).coerceAtLeast(1.2f)))
}

/** A place cut into wood: dark at the top where the edge throws its shadow, light at the foot. */
internal fun DrawScope.drawHollow(at: Offset, area: Size, radius: Float, wood: MatchWood, depth: Float = .42f) {
    val r = CornerRadius(radius)
    drawRoundRect(Color.White.copy(alpha = .28f), at + Offset(0f, radius * .12f), area, r)
    drawRoundRect(lerp(wood.deep, Color.Black, depth * .55f), at, area, r)
    drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = depth), Color.Black.copy(alpha = depth * .22f), Color.Transparent), at.y, at.y + area.height * .62f), at, area, r)
}
