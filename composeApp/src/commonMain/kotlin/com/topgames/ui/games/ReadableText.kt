package com.topgames.ui.games

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Words that stay easy to read on any picture: grass, felt, wood, sky, a busy board, by day and by night.
// White words get a deep rounded rim and a soft shadow under them. The rim is made of copies of the words laid around a
// small circle, not a Stroke text style, because a stroked text style does not show on every phone.

/** The deep ink round light words. */
internal val ReadableInk = Color(0xFF23114A)

/** A soft dark shadow for light Compose [Text] that sits on a picture: `style = TextStyle(shadow = ReadableShadow)`. */
internal val ReadableShadow = Shadow(Color(0xE023114A), Offset(0f, 2.5f), 7f)

/** The same as [ReadableShadow], merged into a style. */
internal fun TextStyle.readable() = copy(shadow = ReadableShadow)

/** White, cream, pale gold: colours that vanish on a bright picture and need a rim. */
internal fun Color.isPale() = this != Color.Unspecified && luminance() > .52f

private val Ring8 = Array(8) { val a = it * PI.toFloat() / 4f; Offset(cos(a), sin(a)) }
private val Ring12 = Array(12) { val a = it * PI.toFloat() / 6f; Offset(cos(a), sin(a)) }

/** How tall the letters of [m] are, in pixels. */
private fun DrawScope.fontPx(m: TextLayoutResult): Float {
    val f = m.layoutInput.style.fontSize
    return if (f.isSpecified && f.isSp) f.toPx() else m.size.height / m.lineCount.coerceAtLeast(1) * .78f
}

/** Only the shadow and the dark rim of [m], for words whose fill is drawn by someone else (a Compose [Text]). */
internal fun DrawScope.drawReadableRim(m: TextLayoutResult, topLeft: Offset, rim: Color = ReadableInk, alpha: Float = 1f, thick: Float = 1f) {
    val font = fontPx(m); val r = (font * .105f * thick).coerceAtLeast(.8f.dp.toPx())
    // A soft shadow below, then the rim all the way round.
    drawText(m, rim.copy(alpha = .55f), topLeft + Offset(0f, font * .11f), alpha = alpha, shadow = Shadow(rim.copy(alpha = .75f), Offset.Zero, font * .16f))
    for (d in if (font < 15.dp.toPx()) Ring8 else Ring12) drawText(m, rim, topLeft + d * r, alpha = alpha, shadow = Shadow.None)
}

/**
 * Draws measured words with a dark rounded rim (about a fifth of the letter size) and a soft drop shadow, then the fill on top.
 * [color] or [brush] is the fill; leave both out to keep the colour the words were measured with.
 */
internal fun DrawScope.drawReadable(m: TextLayoutResult, topLeft: Offset, color: Color = Color.Unspecified, alpha: Float = 1f, brush: Brush? = null, rim: Color = ReadableInk, thick: Float = 1f) {
    if (alpha <= .004f) return
    // Fading words go through one layer, so the many rim copies fade as one and never look darker than the fill.
    val layer = alpha < .99f
    if (layer) {
        val font = fontPx(m); val pad = font * .5f
        drawIntoCanvas { it.saveLayer(Rect(topLeft.x - pad, topLeft.y - pad, topLeft.x + m.size.width + pad, topLeft.y + m.size.height + pad * 1.6f), Paint().apply { this.alpha = alpha }) }
    }
    drawReadableRim(m, topLeft, rim, thick = thick)
    if (brush != null) drawText(m, brush, topLeft, shadow = Shadow.None) else drawText(m, color, topLeft, shadow = Shadow.None)
    if (layer) drawIntoCanvas { it.restore() }
}

/** Draws [m] with a rim when its colour (or [color]) is pale, and plainly when it is dark. For shared helpers that get any colour. */
internal fun DrawScope.drawWords(m: TextLayoutResult, topLeft: Offset, color: Color = Color.Unspecified, alpha: Float = 1f) {
    val fill = if (color != Color.Unspecified) color else m.layoutInput.style.color
    // See-through pale words (printed into cloth) become solid with a rim, fading as one so they stay easy to read.
    if (fill.isPale()) drawReadable(m, topLeft, fill.copy(alpha = 1f), alpha * fill.alpha.coerceAtLeast(.85f)) else drawText(m, color, topLeft, alpha = alpha)
}

/** Measures and draws readable words with their middle at [c]. [px] is the letter size in pixels, so the player's text size cannot break the picture. */
internal fun DrawScope.readableText(ink: TextMeasurer, text: String, c: Offset, px: Float, color: Color = Color.White, weight: FontWeight = FontWeight.Black, alpha: Float = 1f, rim: Color = ReadableInk) {
    if (px < 1f) return
    val m = ink.measure(text, TextStyle(color, fontSize = (px / density / fontScale).sp, fontWeight = weight), softWrap = false, maxLines = 1)
    drawReadable(m, c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = alpha, rim = rim)
}

/** A Compose [Text] for light words that sit on a picture: the same dark rim and soft shadow as [drawReadable]. */
@Composable
internal fun ReadableText(
    text: String, modifier: Modifier = Modifier, color: Color = Color.White, fontSize: TextUnit = 16.sp, fontWeight: FontWeight = FontWeight.Black,
    lineHeight: TextUnit = TextUnit.Unspecified, textAlign: TextAlign? = null, maxLines: Int = 1, rim: Color = ReadableInk
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text, modifier.drawBehind { layout?.let { drawReadableRim(it, Offset.Zero, rim) } }, color = color, fontSize = fontSize, fontWeight = fontWeight,
        lineHeight = lineHeight, textAlign = textAlign, maxLines = maxLines, softWrap = maxLines > 1, onTextLayout = { layout = it }
    )
}
