package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.ui.Look
import kotlin.math.min

/*
 * Parts shared by the quick party games for one phone and two (or more) people: Finger Football, Thumb War,
 * Hand Slap, Quick Draw, Maths Tug and Hot Potato. Sports parts proper are in SportKit.kt.
 *
 *   PartyWins(n)                  gold dots for matches won, under a name in a DuoCard
 *   PartyTools(...)               the Computer / Two players pills with any small tiles beside them
 *   drawPartyPad(...)             a big glossy button drawn on the board, turned to face its player
 */

/** Gold dots: matches won so far, at most ten shown. */
@Composable
internal fun PartyWins(n: Int) = Canvas(Modifier.fillMaxWidth().height(8.dp)) {
    val r = size.height / 2
    for (i in 0 until min(n, 10)) drawCircle(Color(0xFFE9A91E), r * .9f, Offset(r + i * r * 2.6f, r))
    if (n == 0) drawCircle(Look.InkSoft.copy(alpha = .25f), r * .7f, Offset(r, r))
}

/** The mode pills and up to two small tiles; in a side column they stack. */
@Composable
internal fun PartyTools(modifier: Modifier, wide: Boolean, options: List<String>, selected: Int, onSelect: (Int) -> Unit, vararg tiles: @Composable (Modifier) -> Unit, short: List<String>? = null) {
    // On a narrow phone the pills take their short words rather than being cut off.
    val pills: @Composable () -> Unit = { BoxWithConstraints { com.topgames.ui.B5ModePills(if (short != null && maxWidth < 112.dp * options.size) short else options, selected, onSelect) } }
    if (wide) Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pills(); if (tiles.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { tiles.forEach { it(Modifier.weight(1f)) } }
    } else Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { pills() }; tiles.forEach { it(Modifier.width(if (tiles.size > 1) 66.dp else 92.dp)) }
    }
}

/**
 * A big button drawn on the board for one player. [turn] is how far to turn its words (0, 90, 180, -90) so the
 * player holding that side reads them. [press] 0..1 sinks it, [glow] 0..1 lights its rim, [fill] 0..1 shows a bar inside.
 */
internal fun DrawScope.drawPartyPad(r: Rect, colour: Color, ink: TextMeasurer, label: String, sub: String, turn: Float, press: Float = 0f, glow: Float = 0f, fill: Float = 0f, dim: Boolean = false) {
    val m = 6.dp.toPx(); val b = Rect(r.left + m, r.top + m, r.right - m, r.bottom - m); val rad = CornerRadius(min(24.dp.toPx(), min(b.width, b.height) * .45f))
    val col = if (dim) lerpColour(colour, Color(0xFF59606E), .65f) else colour
    val sink = press * 3.dp.toPx(); val top = b.topLeft + Offset(0f, sink)
    drawRoundRect(Color.Black.copy(alpha = .28f), b.topLeft + Offset(0f, 5.dp.toPx()), b.size, rad)
    drawRoundRect(Brush.verticalGradient(listOf(col.lit(.30f), col, col.lit(-.25f)), top.y, top.y + b.height), top, b.size, rad)
    if (fill > 0f) drawRoundRect(Color.White.copy(alpha = .24f), top, Size(b.width * fill.coerceIn(0f, 1f), b.height), rad)
    drawRoundRect(Color.White.copy(alpha = .18f), top + Offset(b.width * .04f, b.height * .06f), Size(b.width * .92f, b.height * .32f), CornerRadius(rad.x * .8f))
    drawRoundRect(Color.White.copy(alpha = .35f + .55f * glow), top, b.size, rad, style = Stroke((1.5f + 2.5f * glow) * density))
    val mid = Offset(top.x + b.width / 2, top.y + b.height / 2)
    rotate(turn, mid) {
        val two = sub.isNotEmpty(); val big = if (turn == 90f || turn == -90f) min(22f, b.height / density * .14f) else 22f
        boardWords(ink, label, mid - Offset(0f, if (two) 8.dp.toPx() else 0f), big, Color.White.copy(alpha = if (dim) .7f else 1f), shadow = true)
        if (two) boardWords(ink, sub, mid + Offset(0f, 13.dp.toPx()), 12f, Color.White.copy(alpha = .8f))
    }
}

private fun lerpColour(a: Color, b: Color, k: Float) = androidx.compose.ui.graphics.lerp(a, b, k)
