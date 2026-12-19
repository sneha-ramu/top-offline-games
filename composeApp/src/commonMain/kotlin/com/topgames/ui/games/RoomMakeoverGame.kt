package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.BloomSwap
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Room Makeover: swap buttons, ribbons, paint pots and cushions to line up three. Each level won earns a star, and a
// star lets you choose one of three styles for the next part of the room: the wallpaper, the rug, the sofa, the lamp,
// the curtains, the picture. A finished room makes way for the next.

/** Stars to spend and every style chosen so far, six to a room, kept between levels. */
@Serializable
data class RoomKeep(
    val stars: Int = 0,
    val picks: List<Int> = emptyList(),
    val shelfLevel: Long = 1,
    val shelves: List<List<Int>> = emptyList()
)

internal object RoomParts {
    const val PER = 6
    val Names = listOf("wallpaper", "rug", "sofa", "lamp", "curtains", "picture")
    val Rooms = listOf("Living Room", "Bedroom", "Reading Nook")
    fun seat(room: Int) = listOf("sofa", "bed", "armchair")[room % 3]
    fun name(room: Int, part: Int) = if (part == 2) seat(room) else Names[part]
    fun roomName(room: Int) = Rooms[room % 3] + if (room >= 3) " ${room / 3 + 1}" else ""
    val Styles = listOf(listOf("Soft stripes", "Polka dots", "Garden trellis"), listOf("Round and cosy", "Bold stripes", "Fringed diamonds"), listOf("Mustard curves", "Buttoned velvet", "Blush cushions"),
        listOf("Drum shade", "Golden globe", "Tripod cone"), listOf("Linen", "Flowers", "Velvet"), listOf("Countryside", "Gallery wall", "Round mirror"))
}

private val RoomColours = listOf(Color(0xFFE0485A), Color(0xFFFF7AA8), Color(0xFF3E8FE0), Color(0xFFFFC21F), Color(0xFF4CB04A), Color(0xFFFF8A2A))

// ==================== THE PIECES ====================

private fun DrawScope.roomShadow(c: Offset, s: Float) = drawOval(Color.Black.copy(alpha = .18f), Offset(c.x - s * .34f, c.y + s * .3f), Size(s * .68f, s * .13f))
private fun roomGlow(cols: List<Color>, at: Offset, r: Float) = com.topgames.ui.SafeBrush.radialGradient(cols, at, r)

internal fun DrawScope.drawRoomTile(kind: Int, c: Offset, s: Float) {
    val ink = Color(0xFF2A1830).copy(alpha = .5f); val edge = s * .025f
    roomShadow(c, s)
    when (kind) {
        0 -> { // A sewing button: a domed rim, a dished middle, four holes.
            drawCircle(roomGlow(listOf(Color(0xFFFF9A9A), Color(0xFFE0485A), Color(0xFF8E1A2A)), c - Offset(s * .14f, s * .16f), s * .55f), s * .4f, c)
            drawCircle(ink, s * .4f, c, style = Stroke(edge))
            drawCircle(Brush.linearGradient(listOf(Color(0xFFA82536), Color(0xFFE85A6A)), c - Offset(s * .2f, s * .2f), c + Offset(s * .2f, s * .2f)), s * .27f, c)
            drawCircle(Color(0xFFFFB0B8).copy(alpha = .6f), s * .27f, c, style = Stroke(s * .02f))
            for ((dx, dy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) { val h = c + Offset(dx * s * .085f, dy * s * .085f); drawCircle(Color(0xFF5A0E1C), s * .052f, h); drawCircle(Color(0xFFFF9AA6).copy(alpha = .7f), s * .052f, h + Offset(s * .012f, s * .014f), style = Stroke(s * .012f)) }
            drawArc(Color.White.copy(alpha = .55f), 200f, 70f, false, Offset(c.x - s * .33f, c.y - s * .33f), Size(s * .66f, s * .66f), style = Stroke(s * .05f, cap = StrokeCap.Round))
        }
        1 -> { // A ribbon bow.
            val col = Color(0xFFFF7AA8)
            for (d in listOf(-1f, 1f)) { val tail = Path().apply { moveTo(c.x, c.y); lineTo(c.x + d * s * .26f, c.y + s * .4f); lineTo(c.x + d * s * .14f, c.y + s * .34f); lineTo(c.x + d * s * .06f, c.y + s * .42f); close() }; drawPath(tail, col.dim(.15f))
                val loop = Path().apply { moveTo(c.x, c.y); cubicTo(c.x + d * s * .2f, c.y - s * .42f, c.x + d * s * .5f, c.y - s * .2f, c.x + d * s * .44f, c.y + s * .02f); cubicTo(c.x + d * s * .4f, c.y + s * .2f, c.x + d * s * .15f, c.y + s * .12f, c.x, c.y); close() }
                drawPath(loop, Brush.linearGradient(listOf(Color(0xFFFFC2DA), col, Color(0xFFD94A86)), c + Offset(d * s * .1f, -s * .3f), c + Offset(d * s * .45f, s * .1f))); drawPath(loop, ink, style = Stroke(edge, join = StrokeJoin.Round)) }
            drawRoundRect(Color(0xFFD94A86), Offset(c.x - s * .08f, c.y - s * .09f), Size(s * .16f, s * .18f), CornerRadius(s * .05f)); drawOval(Color.White.copy(alpha = .5f), Offset(c.x - s * .34f, c.y - s * .2f), Size(s * .12f, s * .07f))
        }
        2 -> { // A pot of blue paint with a drip down its label.
            val body = Rect(c.x - s * .34f, c.y - s * .2f, c.x + s * .34f, c.y + s * .4f)
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFF2F5FA), Color(0xFFC4CEDC), Color(0xFF8A96A8)), body.left, body.right), body.topLeft, body.size, CornerRadius(s * .07f))
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF6CB4FF), Color(0xFF3E8FE0), Color(0xFF2A62A8)), body.left, body.right), Offset(body.left, body.top + s * .12f), Size(body.width, s * .3f))
            drawRangeStarShape(Offset(c.x, body.top + s * .27f), s * .1f, Color.White)
            drawRoundRect(ink, body.topLeft, body.size, CornerRadius(s * .07f), style = Stroke(edge))
            drawOval(Color(0xFF7A869A), Offset(body.left - s * .03f, body.top - s * .09f), Size(body.width + s * .06f, s * .18f))
            drawOval(Brush.verticalGradient(listOf(Color(0xFF9ED4FF), Color(0xFF2F6FB8)), body.top - s * .07f, body.top + s * .07f), Offset(body.left + s * .03f, body.top - s * .07f), Size(body.width - s * .06f, s * .14f))
            val drip = Path().apply { moveTo(c.x + s * .1f, body.top); lineTo(c.x + s * .22f, body.top); lineTo(c.x + s * .21f, body.top + s * .1f); quadraticTo(c.x + s * .16f, body.top + s * .2f, c.x + s * .12f, body.top + s * .1f); close() }; drawPath(drip, Color(0xFF3E8FE0))
            drawArc(Color(0xFF5A6478), 200f, 140f, false, Offset(body.left + s * .04f, body.top - s * .4f), Size(body.width - s * .08f, s * .66f), style = Stroke(s * .04f, cap = StrokeCap.Round))
            drawLine(Color.White.copy(alpha = .7f), Offset(body.left + s * .09f, body.top + s * .05f), Offset(body.left + s * .09f, body.bottom - s * .07f), s * .045f, StrokeCap.Round)
        }
        3 -> { // A plump, tufted cushion with piping, a little askew.
            rotate(-8f, c) {
                val p = Path().apply { moveTo(c.x - s * .4f, c.y - s * .36f); quadraticTo(c.x, c.y - s * .26f, c.x + s * .4f, c.y - s * .36f); quadraticTo(c.x + s * .3f, c.y, c.x + s * .4f, c.y + s * .36f); quadraticTo(c.x, c.y + s * .26f, c.x - s * .4f, c.y + s * .36f); quadraticTo(c.x - s * .3f, c.y, c.x - s * .4f, c.y - s * .36f); close() }
                drawPath(p, roomGlow(listOf(Color(0xFFFFF4B0), Color(0xFFFFC21F), Color(0xFFC77E00)), c - Offset(s * .1f, s * .12f), s * .5f))
                for ((dx, dy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) drawLine(Color(0xFFB06E00).copy(alpha = .55f), c + Offset(dx * s * .3f, dy * s * .27f), c + Offset(dx * s * .05f, dy * s * .05f), s * .03f, StrokeCap.Round)
                drawPath(p, Color(0xFFFFF0C0), style = Stroke(s * .05f, join = StrokeJoin.Round)); drawPath(p, ink, style = Stroke(edge, join = StrokeJoin.Round))
                for ((dx, dy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) { val q = c + Offset(dx * s * .4f, dy * s * .36f); drawCircle(Color(0xFFE0485A), s * .05f, q); drawCircle(Color.White.copy(alpha = .5f), s * .02f, q - Offset(s * .015f, s * .015f)) }
                drawCircle(Color(0xFF9A5A00), s * .07f, c); drawCircle(Color(0xFFFFD86A), s * .045f, c - Offset(s * .01f, s * .01f))
                drawOval(Color.White.copy(alpha = .55f), Offset(c.x - s * .28f, c.y - s * .26f), Size(s * .18f, s * .08f))
            }
        }
        4 -> { // A ball of green wool.
            drawCircle(roomGlow(listOf(Color(0xFFB4EA78), Color(0xFF4CB04A), Color(0xFF2F7A2E)), c - Offset(s * .12f, s * .14f), s * .5f), s * .36f, c)
            for (k in 0 until 6) rotate(k * 30f - 40f, c) { drawArc(Color(0xFF2F7A2E).copy(alpha = .6f), 200f, 140f, false, Offset(c.x - s * .32f, c.y - s * .2f), Size(s * .64f, s * .4f), style = Stroke(s * .025f)) }
            drawCircle(ink, s * .36f, c, style = Stroke(edge))
            val tail = Path().apply { moveTo(c.x + s * .3f, c.y + s * .18f); quadraticTo(c.x + s * .5f, c.y + s * .3f, c.x + s * .38f, c.y + s * .42f) }; drawPath(tail, Color(0xFF4CB04A), style = Stroke(s * .04f, cap = StrokeCap.Round))
            drawOval(Color.White.copy(alpha = .45f), Offset(c.x - s * .24f, c.y - s * .26f), Size(s * .15f, s * .09f))
        }
        5 -> { // A teacup on its saucer.
            drawOval(Color(0xFFE9DCC8), Offset(c.x - s * .4f, c.y + s * .18f), Size(s * .8f, s * .18f)); drawOval(ink, Offset(c.x - s * .4f, c.y + s * .18f), Size(s * .8f, s * .18f), style = Stroke(edge))
            drawCircle(Color(0xFFFF8A2A), s * .12f, c + Offset(s * .3f, -s * .02f), style = Stroke(s * .06f))
            val cup = Path().apply { moveTo(c.x - s * .32f, c.y - s * .22f); lineTo(c.x + s * .32f, c.y - s * .22f); quadraticTo(c.x + s * .3f, c.y + s * .24f, c.x, c.y + s * .26f); quadraticTo(c.x - s * .3f, c.y + s * .24f, c.x - s * .32f, c.y - s * .22f); close() }
            drawPath(cup, Brush.horizontalGradient(listOf(Color(0xFFFFC08A), Color(0xFFFF8A2A), Color(0xFFD45A10)), c.x - s * .32f, c.x + s * .32f)); drawPath(cup, ink, style = Stroke(edge, join = StrokeJoin.Round))
            drawOval(Color(0xFF8A4A1A), Offset(c.x - s * .28f, c.y - s * .27f), Size(s * .56f, s * .1f)); for (k in 0..2) drawCircle(Color.White, s * .04f, c + Offset((k - 1) * s * .14f, s * .02f))
            drawLine(Color.White.copy(alpha = .55f), c + Offset(-s * .22f, -s * .12f), c + Offset(-s * .16f, s * .12f), s * .04f, StrokeCap.Round)
        }
        else -> { // The palette: clears a whole kind.
            val p = Path().apply { addOval(Rect(c - Offset(s * .44f, s * .34f), Size(s * .88f, s * .68f))) }
            drawPath(p, Brush.linearGradient(listOf(Color(0xFFF7E2C4), Color(0xFFD9A873)), c - Offset(s * .4f, s * .3f), c + Offset(s * .4f, s * .3f))); drawPath(p, ink, style = Stroke(edge))
            drawCircle(Color(0xFFB98058), s * .08f, c + Offset(s * .18f, s * .12f))
            for (k in 0 until 6) { val a = (200f + k * 32f) * PI.toFloat() / 180f; drawCircle(RoomColours[k], s * .09f, c + Offset(cos(a) * s * .28f, sin(a) * s * .2f) + Offset(0f, s * .02f)) }
            drawOval(Color.White.copy(alpha = .5f), Offset(c.x - s * .3f, c.y - s * .26f), Size(s * .16f, s * .08f))
        }
    }
}

private fun DrawScope.drawRoomPower(power: Int, c: Offset, s: Float, t: Float) {
    val glow = .6f + .4f * sin(t * 4f)
    when (power) {
        BloomSwap.ROW, BloomSwap.COL -> rotate(if (power == BloomSwap.COL) 90f else 0f, c) {
            drawLine(Color.White.copy(alpha = .7f * glow), c - Offset(s * .36f, 0f), c + Offset(s * .36f, 0f), s * .04f, StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * .06f, s * .05f)))
            for (d in listOf(-1f, 1f)) { val tip = c + Offset(d * s * .5f, 0f); val arrow = Path().apply { moveTo(tip.x, tip.y); lineTo(tip.x - d * s * .16f, tip.y - s * .12f); lineTo(tip.x - d * s * .16f, tip.y + s * .12f); close() }
                drawPath(arrow, Color(0xFF3A2A5A), style = Stroke(s * .06f, join = StrokeJoin.Round)); drawPath(arrow, Color.White.copy(alpha = glow)) }
        }
        BloomSwap.BURST -> { drawCircle(Color(0xFFFFF3B8).copy(alpha = .45f * glow), s * .5f, c, style = Stroke(s * .05f)); for (k in 0 until 6) { val a = t * 1.6f + k * 1.047f; drawRangeStarShape(c + Offset(cos(a), sin(a)) * s * .45f, s * .07f, Color(0xFFFFE08A)) } }
    }
}

private fun DrawScope.drawRoomGround(r: Rect, odd: Boolean, under: Int, dark: Boolean) {
    val base = if (odd) Color(0xFFE8C9A0) else Color(0xFFDDB98C)
    drawRect(base.dim(if (dark) .35f else 0f), r.topLeft, r.size); drawLine(Color(0xFFB98A5A).copy(alpha = .35f), r.topLeft + Offset(0f, r.height * .5f), r.topLeft + Offset(r.width, r.height * .5f), r.width * .015f)
    if (under > 0) {
        // Dust: a grey film over the boards and soft fluffy clumps, thicker for two layers.
        val rr = Random((r.left * 3 + r.top * 5).toInt()); val thick = under >= 2
        drawRect(Color(0xFF8E8698).copy(alpha = if (thick) .55f else .35f), r.topLeft, r.size)
        repeat(if (thick) 4 else 3) {
            val c = r.topLeft + Offset(r.width * (.22f + .56f * rr.nextFloat()), r.height * (.22f + .56f * rr.nextFloat())); val q = r.width * (.11f + .05f * rr.nextFloat())
            for (k in 0 until 6) { val a = k * 1.047f + rr.nextFloat(); drawCircle(Color(0xFFD8D2DE).copy(alpha = .9f), q * .7f, c + Offset(kotlin.math.cos(a), sin(a)) * q * .6f) }
            drawCircle(Color(0xFFBEB6C6), q * .8f, c); drawCircle(Color(0xFF6E667A).copy(alpha = .5f), q * 1.15f, c, style = Stroke(r.width * .015f))
        }
        repeat(5) { val p = r.topLeft + Offset(r.width * (.1f + .8f * rr.nextFloat()), r.height * (.1f + .8f * rr.nextFloat())); drawLine(Color(0xFF6E667A).copy(alpha = .45f), p, p + Offset(r.width * .1f, -r.height * .04f), r.width * .018f, StrokeCap.Round) }
    }
}

private fun DrawScope.drawRoomTape(layers: Int, c: Offset, s: Float, t: Float) {
    for (k in 0 until layers + 1) rotate(if (k % 2 == 0) 35f else -35f, c) { drawRect(Color(0xFFD9B46A).copy(alpha = .9f), Offset(c.x - s * .5f, c.y - s * .08f), Size(s, s * .16f)); drawLine(Color.White.copy(alpha = .3f), Offset(c.x - s * .5f, c.y - s * .05f), Offset(c.x + s * .5f, c.y - s * .05f), s * .02f) }
}

private fun DrawScope.drawRoomBox(hp: Int, c: Offset, s: Float, seed: Int) {
    roomShadow(c, s)
    val r = Rect(c.x - s * .4f, c.y - s * .32f, c.x + s * .4f, c.y + s * .38f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE0B57A), Color(0xFFC08A4E), Color(0xFF9A6A3A)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(s * .05f))
    drawRoundRect(Color(0xFF6E4A28).copy(alpha = .6f), r.topLeft, r.size, CornerRadius(s * .05f), style = Stroke(s * .025f))
    if (hp >= 2) { drawRect(Color(0xFFD9C08A), Offset(c.x - s * .08f, r.top), Size(s * .16f, r.height)); drawLine(Color(0xFF9A6A3A).copy(alpha = .5f), Offset(r.left, r.top + s * .02f), Offset(r.right, r.top + s * .02f), s * .02f)
        drawRoundRect(Color.White.copy(alpha = .85f), Offset(c.x + s * .12f, c.y + s * .06f), Size(s * .2f, s * .14f), CornerRadius(s * .02f)); drawLine(Color(0xFF6A6A7A), Offset(c.x + s * .15f, c.y + s * .11f), Offset(c.x + s * .28f, c.y + s * .11f), s * .015f) }
    else { for (d in listOf(-1f, 1f)) { val flap = Path().apply { moveTo(c.x + d * s * .4f, r.top); lineTo(c.x + d * s * .52f, r.top - s * .18f); lineTo(c.x + d * s * .08f, r.top - s * .2f); lineTo(c.x, r.top); close() }; drawPath(flap, Color(0xFFD9A86A)); drawPath(flap, Color(0xFF6E4A28).copy(alpha = .5f), style = Stroke(s * .02f)) }
        drawRect(Color(0xFF5A3A1E).copy(alpha = .5f), Offset(r.left + s * .04f, r.top), Size(r.width - s * .08f, s * .08f)) }
    drawLine(Color.White.copy(alpha = .3f), Offset(r.left + s * .06f, r.top + s * .1f), Offset(r.left + s * .06f, r.bottom - s * .08f), s * .03f, StrokeCap.Round)
}

private fun DrawScope.drawRoomFrame(r: Rect, cell: Float, dark: Boolean) {
    val pad = cell * .3f; val outer = Rect(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad)
    drawRoundRect(Color.Black.copy(alpha = .2f), outer.topLeft + Offset(0f, cell * .12f), outer.size, CornerRadius(cell * .3f))
    // A rug: a deep border with a woven pattern, tassels at the ends.
    for (x in 0..((outer.width / (cell * .2f)).toInt())) for (side in listOf(outer.top - cell * .12f, outer.bottom + cell * .02f)) drawLine(Color(0xFFF7E2C4).dim(if (dark) .3f else 0f), Offset(outer.left + x * cell * .2f + cell * .1f, side), Offset(outer.left + x * cell * .2f + cell * .1f, side + cell * .12f), cell * .04f, StrokeCap.Round)
    drawRoundRect(Color(0xFF8A3A5A).dim(if (dark) .3f else 0f), outer.topLeft, outer.size, CornerRadius(cell * .2f))
    drawRoundRect(Color(0xFFF2C14A).dim(if (dark) .3f else 0f), outer.topLeft + Offset(cell * .08f, cell * .08f), Size(outer.width - cell * .16f, outer.height - cell * .16f), CornerRadius(cell * .16f), style = Stroke(cell * .04f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * .1f, cell * .08f))))
}

/** Behind the board: a wall and floor waiting for a makeover, a sunbeam from a window. */
private fun DrawScope.drawRoomBackdrop(t: Float, dark: Boolean) {
    val w = size.width; val h = size.height; val k = if (dark) .45f else 0f
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF4E6EE), Color(0xFFE6D3E0)).map { it.dim(k) }, 0f, h * .62f), Offset.Zero, Size(w, h * .62f))
    for (x in 0..14) drawRect(Color.White.copy(alpha = if (dark) .03f else .18f), Offset(w * x / 14f, 0f), Size(w / 28f, h * .62f))
    drawRect(Color.White.dim(k), Offset(0f, h * .6f), Size(w, h * .025f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFFD9A873), Color(0xFFB98058)).map { it.dim(k) }, h * .62f, h), Offset(0f, h * .62f), Size(w, h * .38f))
    for (i in 0..8) drawLine(Color(0xFF8A5634).copy(alpha = .25f), Offset(0f, h * (.62f + i * .045f)), Offset(w, h * (.62f + i * .045f)), w * .002f)
    if (!dark) { val beam = Path().apply { moveTo(w * .7f, 0f); lineTo(w * .9f, 0f); lineTo(w * .6f, h); lineTo(w * .3f, h); close() }; drawPath(beam, Color(0xFFFFF6D0).copy(alpha = .14f + .03f * sin(t * .8f))) }
    repeat(6) { val f = ((t * .04f + it * .17f) % 1f); drawCircle(Color.White.copy(alpha = .35f * sin(f * PI.toFloat())), w * .004f, Offset(w * (.55f + .2f * sin(it * 2f + t * .2f)), h * f)) }
}

internal val RoomSkin = BloomSkin(
    "room", tile = { k, c, s -> drawRoomTile(k, c, s) }, power = { p, c, s, t -> drawRoomPower(p, c, s, t) },
    ground = { r, odd, under, dark -> drawRoomGround(r, odd, under, dark) }, cover = { n, c, s, t -> drawRoomTape(n, c, s, t) },
    block = { hp, c, s, seed -> drawRoomBox(hp, c, s, seed) }, frame = { r, cell, dark -> drawRoomFrame(r, cell, dark) },
    colours = RoomColours, popClip = { k -> "room_pop.wav" to (k * 2).coerceAtMost(10) }, blastClip = "room_swish.wav", hitClip = "room_box.wav",
    swapClip = "tot_pick.wav", bumpClip = "tot_unflip.wav", landClip = "garden_land.wav"
)

private val RoomWords = BloomWords(listOf("buttons", "ribbons", "paint pots", "cushions", "wool balls", "teacups"), "taped tiles", "boxes", "dust", "Room looking lovely!", "Out of moves", "The boxes won this round. Have another go!")

// ==================== THE ROOM ====================

/**
 * A room: [picks] holds the style chosen for each part so far (missing or -1: still tired and plain). The part at
 * [fresh] arrives as [reveal] goes 0..1.
 */
internal fun DrawScope.drawRoomScene(room: Int, picks: List<Int>, fresh: Int, reveal: Float, t: Float, dark: Boolean) {
    val w = size.width; val h = size.height; val u = w / 12f; val v = room % 3; val night = if (dark) .4f else 0f
    fun st(i: Int) = picks.getOrNull(i) ?: -1
    fun k(i: Int) = if (i == fresh) soft(reveal) else 1f
    val floorY = h * .68f
    // The wall.
    val wall = st(0)
    val wallCols = listOf(listOf(Color(0xFFE4EED8), Color(0xFFF9F3E6)), listOf(Color(0xFFFBE0E6), Color(0xFFFFFFFF)), listOf(Color(0xFF2E3A66), Color(0xFFE6C36A)))
    drawRect(Color(0xFFC8C2BA).dim(night), Offset.Zero, Size(w, floorY))
    if (wall < 0) { val rr = Random(room); repeat(8) { val p = Offset(w * rr.nextFloat(), floorY * rr.nextFloat()); drawOval(Color(0xFFB0A89E).dim(night), Offset(p.x, p.y), Size(u * (.6f + rr.nextFloat()), u * .4f)) }; drawLine(Color(0xFF9A928A), Offset(w * .3f, 0f), Offset(w * .32f, floorY * .3f), u * .03f) }
    else { val a = k(0); val (c1, c2) = wallCols[(wall + v) % 3]
        drawRect(c1.dim(night).copy(alpha = a), Offset.Zero, Size(w, floorY))
        when (wall) {
            0 -> for (x in 0..23) if (x % 2 == 0) drawRect(c2.dim(night).copy(alpha = a), Offset(x * w / 24f, 0f), Size(w / 24f, floorY))
            1 -> for (y in 0..9) for (x in 0..14) drawCircle(c2.dim(night).copy(alpha = a * .9f), u * .1f, Offset((x + (y % 2) * .5f) * w / 14f, (y + .5f) * floorY / 9f))
            else -> for (y in 0..7) for (x in 0..12) { val p = Offset((x + (y % 2) * .5f) * w / 12f, (y + .5f) * floorY / 7f); val d = Path().apply { moveTo(p.x, p.y - u * .3f); lineTo(p.x + u * .22f, p.y); lineTo(p.x, p.y + u * .3f); lineTo(p.x - u * .22f, p.y); close() }; drawPath(d, c2.dim(night).copy(alpha = a * .8f), style = Stroke(u * .04f)) }
        } }
    drawRect(Color.White.dim(night), Offset(0f, floorY - u * .3f), Size(w, u * .3f))
    // The window, with its curtains.
    val win = Rect(w * .62f, h * .1f, w * .9f, h * .46f)
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF141A44), Color(0xFF3A3A78)) else listOf(Color(0xFF9FD6F7), Color(0xFFE9F8FF)), win.top, win.bottom), win.topLeft, win.size)
    if (dark) drawCircle(Color(0xFFF4F0DC), u * .3f, Offset(win.left + win.width * .7f, win.top + win.height * .3f)) else drawPuffCloud(Offset(win.left + win.width * .4f, win.top + win.height * .35f), u * .3f, Color.White)
    drawRect(Color.White.dim(night), win.topLeft, win.size, style = Stroke(u * .14f)); drawLine(Color.White.dim(night), Offset(win.center.x, win.top), Offset(win.center.x, win.bottom), u * .08f); drawLine(Color.White.dim(night), Offset(win.left, win.center.y), Offset(win.right, win.center.y), u * .08f)
    val cur = st(4)
    if (cur >= 0) { val a = k(4); val col = listOf(Color(0xFFEDE3D0), Color(0xFFFFB3C8), listOf(Color(0xFF6A2A5A), Color(0xFF2A4A6A), Color(0xFF2E6A4A))[v])[cur].dim(night).copy(alpha = a)
        drawLine(Color(0xFFB98A3A).copy(alpha = a), Offset(win.left - u * .6f, win.top - u * .3f), Offset(win.right + u * .6f, win.top - u * .3f), u * .1f, StrokeCap.Round)
        for (side in listOf(-1f, 1f)) { val x0 = if (side < 0) win.left - u * .55f else win.right - u * .35f; val drop = (win.height + u * .9f) * (.3f + .7f * a)
            val p = Path().apply { moveTo(x0, win.top - u * .3f); lineTo(x0 + u * .9f, win.top - u * .3f); quadraticTo(x0 + u * .9f + side * u * .1f, win.top + drop * .6f, x0 + (if (cur == 2) u * .45f else u * .9f), win.top + drop); lineTo(x0, win.top + drop); close() }
            drawPath(p, Brush.horizontalGradient(listOf(col.warm(.2f), col, col.dim(.15f)), x0, x0 + u * .9f))
            if (cur == 1) for (j in 0..4) drawCircle(Color.White.copy(alpha = .8f * a), u * .08f, Offset(x0 + u * (.25f + (j % 2) * .4f), win.top + u * .3f + j * drop / 5f))
            if (cur == 2) drawCircle(Color(0xFFE6C36A).copy(alpha = a), u * .12f, Offset(x0 + u * .5f, win.top + drop * .62f)) } }
    // The picture on the wall.
    val pic = st(5); val pc = Offset(w * .3f, h * .22f)
    if (pic < 0) drawCircle(Color(0xFF7A7068), u * .06f, pc - Offset(0f, u * .5f))
    else withTransform({ scale(.6f + .4f * k(5), .6f + .4f * k(5), pc) }) { val a = k(5)
        when (pic) {
            0 -> { drawRect(Color(0xFFB98A3A).copy(alpha = a), pc - Offset(u * 1.3f, u * .85f), Size(u * 2.6f, u * 1.7f)); drawRect(Brush.verticalGradient(listOf(Color(0xFF9FD6F7), Color(0xFFE9F8FF))), pc - Offset(u * 1.15f, u * .7f), Size(u * 2.3f, u * 1.4f), alpha = a); drawCircle(Color(0xFF6FAE5A).copy(alpha = a), u * .9f, pc + Offset(-u * .5f, u * .9f)); drawCircle(Color(0xFF4F9A3E).copy(alpha = a), u * .8f, pc + Offset(u * .6f, u * 1.0f)); drawCircle(Color(0xFFFFD84A).copy(alpha = a), u * .18f, pc + Offset(u * .6f, -u * .35f)) }
            1 -> for ((i, o) in listOf(Offset(-u * .9f, -u * .3f), Offset(u * .1f, -u * .45f), Offset(u * .9f, u * .1f), Offset(-u * .2f, u * .5f)).withIndex()) { val s2 = u * (.5f + .1f * (i % 2)); drawRect(Color(0xFF2A1830).copy(alpha = a), pc + o - Offset(s2, s2), Size(s2 * 2, s2 * 2)); drawRect(RoomColours[(i * 2 + v) % 6].copy(alpha = a), pc + o - Offset(s2 * .75f, s2 * .75f), Size(s2 * 1.5f, s2 * 1.5f)) }
            else -> { drawCircle(Color(0xFFE6C36A).copy(alpha = a), u * 1.05f, pc); drawCircle(Brush.linearGradient(listOf(Color(0xFFE9F6FF), Color(0xFF9FC6DE)), pc - Offset(u, u), pc + Offset(u, u)), u * .88f, pc, alpha = a); drawLine(Color.White.copy(alpha = .7f * a), pc + Offset(-u * .4f, -u * .2f), pc + Offset(-u * .1f, -u * .5f), u * .1f, StrokeCap.Round) }
        } }
    // The floor and its rug.
    drawRect(Brush.verticalGradient(listOf(Color(0xFFC89466), Color(0xFF9A6A3A)).map { it.dim(night) }, floorY, h), Offset(0f, floorY), Size(w, h - floorY))
    for (i in 0..6) drawLine(Color(0xFF6E4428).copy(alpha = .3f), Offset(0f, floorY + i * (h - floorY) / 6f), Offset(w, floorY + i * (h - floorY) / 6f), u * .02f)
    val rug = st(1); val rc = Offset(w * .45f, h * .86f)
    if (rug >= 0) withTransform({ scale(.5f + .5f * k(1), .5f + .5f * k(1), rc) }) { val a = k(1); val cols = listOf(Color(0xFF5AB8A0), Color(0xFFE0485A), Color(0xFF6A4AB8)).map { it.dim(night).copy(alpha = a) }
        when (rug) {
            0 -> { drawOval(cols[v], Offset(rc.x - u * 3.6f, rc.y - u * .9f), Size(u * 7.2f, u * 1.8f)); for (j in 1..3) drawOval(Color.White.copy(alpha = .4f * a), Offset(rc.x - u * (3.6f - j * .7f), rc.y - u * (.9f - j * .18f)), Size(u * (7.2f - j * 1.4f), u * (1.8f - j * .36f)), style = Stroke(u * .06f)) }
            1 -> { drawRect(Color.White.copy(alpha = a), Offset(rc.x - u * 3.5f, rc.y - u * .8f), Size(u * 7f, u * 1.6f)); for (j in 0..6) drawRect(cols[(v + j) % 3], Offset(rc.x - u * 3.5f + j * u, rc.y - u * .8f), Size(u * .5f, u * 1.6f)) }
            else -> { drawRect(cols[(v + 1) % 3], Offset(rc.x - u * 3.5f, rc.y - u * .8f), Size(u * 7f, u * 1.6f)); for (j in 0..5) { val p = Offset(rc.x - u * 2.9f + j * u * 1.15f, rc.y); val d = Path().apply { moveTo(p.x, p.y - u * .55f); lineTo(p.x + u * .45f, p.y); lineTo(p.x, p.y + u * .55f); lineTo(p.x - u * .45f, p.y); close() }; drawPath(d, Color(0xFFF2C14A).copy(alpha = a)) }
                for (j in 0..14) for (side in listOf(-1f, 1f)) drawLine(Color(0xFFF7E2C4).copy(alpha = a), Offset(rc.x + side * u * 3.5f, rc.y - u * .75f + j * u * .1f), Offset(rc.x + side * u * 3.75f, rc.y - u * .75f + j * u * .1f), u * .03f) }
        } }
    else { val rr = Random(3); repeat(5) { val p = Offset(w * (.2f + .6f * rr.nextFloat()), h * (.75f + .2f * rr.nextFloat())); drawCircle(Color(0xFFB8B2C0).copy(alpha = .6f), u * .25f, p) } }
    // The seat: a sofa, a bed or an armchair.
    val seat = st(2); val sc = Offset(w * .36f, h * .7f)
    if (seat < 0) { drawRoundRect(Color(0xFF8A8078).dim(night), sc + Offset(-u * 2.6f, -u * 2.2f), Size(u * 5.2f, u * 1.6f), CornerRadius(u * .3f)); drawRoundRect(Color(0xFF7A7068).dim(night), sc + Offset(-u * 2.9f, -u * 1.0f), Size(u * 5.8f, u * 1.2f), CornerRadius(u * .3f)); drawRoundRect(Color(0xFFB0A89E), sc + Offset(-u * .5f, -u * .9f), Size(u * 1.2f, u * .6f), CornerRadius(u * .1f)) }
    else withTransform({ translate(0f, (1f - k(2)) * u * 1.5f) }) { val a = k(2); val col = listOf(Color(0xFFE8A92E), Color(0xFF2E6A5A), Color(0xFFF2A4B8))[seat].dim(night).copy(alpha = a); val deep = col.dim(.25f)
        when (v) {
            1 -> { drawRoundRect(deep, sc + Offset(-u * 3.1f, -u * 2.6f), Size(u * .5f, u * 2.9f), CornerRadius(u * .2f)); drawRoundRect(Color.White.dim(night).copy(alpha = a), sc + Offset(-u * 2.7f, -u * 1.3f), Size(u * 5.6f, u * .7f), CornerRadius(u * .25f)); drawRoundRect(col, sc + Offset(-u * 1.6f, -u * 1.2f), Size(u * 4.6f, u * 1.0f), CornerRadius(u * .25f)); drawRoundRect(Color.White.copy(alpha = a), sc + Offset(-u * 2.6f, -u * 1.75f), Size(u * 1.2f, u * .6f), CornerRadius(u * .3f)); if (seat == 1) for (j in 0..3) drawCircle(deep, u * .07f, sc + Offset(-u * 1f + j * u * 1f, -u * .7f)) }
            else -> { val wide = if (v == 2) .55f else 1f
                drawRoundRect(deep, sc + Offset(-u * 2.6f * wide, -u * 2.3f), Size(u * 5.2f * wide, u * 1.6f), CornerRadius(u * (if (seat == 0) .8f else .3f)))
                drawRoundRect(col, sc + Offset(-u * 2.9f * wide, -u * 1.1f), Size(u * 5.8f * wide, u * 1.1f), CornerRadius(u * .35f))
                for (d in listOf(-1f, 1f)) drawRoundRect(deep, sc + Offset(d * u * 2.9f * wide - (if (d < 0) 0f else u * .6f), -u * 1.7f), Size(u * .6f, u * 1.7f), CornerRadius(u * .3f))
                if (seat == 1) for (j in 0..4) drawCircle(deep.dim(.2f), u * .06f, sc + Offset((j - 2) * u * .9f * wide, -u * 1.6f))
                if (seat == 2) for (j in 0..1) drawRoundRect(Color(0xFFFFF0F4).copy(alpha = a), sc + Offset(-u * 1.8f * wide + j * u * 2.4f * wide, -u * 1.9f), Size(u * 1.1f, u * .8f), CornerRadius(u * .3f))
                for (d in listOf(-1f, 1f)) drawRect(Color(0xFF6E4428).copy(alpha = a), sc + Offset(d * u * 2.5f * wide - u * .08f, 0f), Size(u * .16f, u * .4f)) }
        }
        drawLine(Color.White.copy(alpha = .3f * a), sc + Offset(-u * 2.4f, -u * 1.0f), sc + Offset(-u * .5f, -u * 1.0f), u * .08f, StrokeCap.Round) }
    // The lamp, with its glow at night.
    val lamp = st(3); val lc = Offset(w * .84f, h * .8f)
    if (lamp < 0) { drawLine(Color(0xFF3A3530), Offset(lc.x, 0f), Offset(lc.x, h * .2f), u * .03f); drawCircle(Color(0xFFFFF6C8).copy(alpha = if (dark) .8f else .5f), u * .18f, Offset(lc.x, h * .22f)) }
    else withTransform({ translate(0f, (1f - k(3)) * -u * 2f) }) { val a = k(3); val shade = listOf(Color(0xFFF2E6C8), Color(0xFFE6C36A), Color(0xFF5AB8A0))[lamp].copy(alpha = a); val top = lc - Offset(0f, u * 4.2f)
        if (dark) drawCircle(roomGlow(listOf(Color(0xFFFFE6A0).copy(alpha = .5f * a), Color.Transparent), top, u * 3.5f), u * 3.5f, top)
        when (lamp) {
            0 -> { drawLine(Color(0xFF3A3530).copy(alpha = a), lc, top, u * .1f); drawOval(Color(0xFF3A3530).copy(alpha = a), Offset(lc.x - u * .5f, lc.y - u * .12f), Size(u, u * .24f)); drawRoundRect(shade, top - Offset(u * .7f, u * .5f), Size(u * 1.4f, u * .9f), CornerRadius(u * .1f)) }
            1 -> { val arc = Path().apply { moveTo(lc.x, lc.y); cubicTo(lc.x, lc.y - u * 5f, lc.x - u * 2.5f, lc.y - u * 5.2f, lc.x - u * 2.6f, top.y + u * .4f) }; drawPath(arc, Color(0xFFB98A3A).copy(alpha = a), style = Stroke(u * .1f)); drawCircle(roomGlow(listOf(Color.White, shade), Offset(lc.x - u * 2.7f, top.y + u * .8f), u * .6f), u * .5f, Offset(lc.x - u * 2.6f, top.y + u * .8f)); drawOval(Color(0xFFB98A3A).copy(alpha = a), Offset(lc.x - u * .5f, lc.y - u * .12f), Size(u, u * .24f)) }
            else -> { for (d in listOf(-1f, 0f, 1f)) drawLine(Color(0xFF8A5634).copy(alpha = a), top + Offset(0f, u * .5f), lc + Offset(d * u * .7f, 0f), u * .08f); val cone = Path().apply { moveTo(top.x - u * .3f, top.y - u * .3f); lineTo(top.x + u * .3f, top.y - u * .3f); lineTo(top.x + u * .7f, top.y + u * .5f); lineTo(top.x - u * .7f, top.y + u * .5f); close() }; drawPath(cone, shade) }
        } }
    // The newest part arrives with a shimmer.
    if (fresh >= 0 && reveal in 0f..1f) { val at = listOf(Offset(w * .2f, h * .3f), rc, sc - Offset(0f, u), lc - Offset(0f, u * 3f), win.center, pc)[fresh % 6]
        for (s in 0 until 12) { val a = s * PI.toFloat() / 6 + reveal * 2f; drawRangeStarShape(at + Offset(cos(a), sin(a)) * u * (.5f + 2.5f * reveal), u * .2f * (1f - reveal), Color(0xFFFFF3B8)) } }
}

/** Where each part sits in a room picture (fractions of its size) and how far a style card zooms in on it. */
private val RoomFocus = listOf(Triple(.5f, .4f, 1.15f), Triple(.45f, .86f, 1.9f), Triple(.36f, .62f, 1.7f), Triple(.8f, .6f, 1.9f), Triple(.76f, .3f, 1.8f), Triple(.3f, .22f, 2.3f))

/** A room picture, zoomed on [part] when it is a style card. */
private fun DrawScope.drawRoomCard(room: Int, picks: List<Int>, fresh: Int, reveal: Float, t: Float, dark: Boolean, part: Int = -1) {
    clipRect {
        if (part < 0) drawRoomScene(room, picks, fresh, reveal, t, dark)
        else { val (fx, fy, z) = RoomFocus[part]; val tx = (size.width / 2 - fx * size.width * z).coerceIn(size.width * (1 - z), 0f); val ty = (size.height / 2 - fy * size.height * z).coerceIn(size.height * (1 - z), 0f)
            withTransform({ translate(tx, ty); scale(z, z, Offset.Zero) }) { drawRoomScene(room, picks, fresh, reveal, t, dark) } }
    }
}

/** The room page: the room as it is, and when a star is ready, three styles to choose from for the next part. */
@Composable
private fun RoomPage(keep: RoomKeep, level: Int, endless: Boolean, onSort: (() -> Unit)?, onPick: (Int) -> Unit, onClose: () -> Unit) {
    var t by remember { mutableFloatStateOf(0f) }; val reveal = remember { Animatable(1f) }; var fresh by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) { var last = 0L; while (true) withFrameNanos { n -> if (last != 0L) t += (n - last) / 1e9f; last = n } }
    val room = keep.picks.size / RoomParts.PER; val part = keep.picks.size % RoomParts.PER; val inRoom = keep.picks.drop(room * RoomParts.PER)
    val canPick = keep.stars > 0 && fresh < 0; val dark = Look.dark
    val scope = rememberCoroutineScope(); val stars by rememberUpdatedState(keep.stars)
    val shownRoom = if (fresh >= 0) (keep.picks.size - 1) / RoomParts.PER else room
    val shownPicks = keep.picks.drop(shownRoom * RoomParts.PER).take(RoomParts.PER)
    // The dim backdrop takes touches only after the cards had theirs, so nothing behind it moves.
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .6f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Final).changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.padding(14.dp).widthIn(max = 520.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(when { fresh >= 0 -> "A new ${RoomParts.name(shownRoom, fresh)}!"; canPick -> "Choose the ${RoomParts.name(room, part)}"; else -> RoomParts.roomName(room) }, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(when { canPick -> "${RoomParts.roomName(room)}  ·  you have ${keep.stars} star${if (keep.stars == 1) "" else "s"}. Tap a style to spend one."; fresh >= 0 && shownPicks.size == RoomParts.PER -> "${RoomParts.roomName(shownRoom)} is finished! A new room is next."; else -> "${RoomParts.roomName(shownRoom)}  ·  ${shownPicks.size} of ${RoomParts.PER} done. Win a level to earn a star." }, color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
                // The whole room, as it is now: the new part arrives with a shimmer.
                Canvas(Modifier.fillMaxWidth().aspectRatio(if (canPick) 1.7f else 1.25f).semantics { contentDescription = "The ${RoomParts.roomName(shownRoom)}, with ${shownPicks.size} of ${RoomParts.PER} parts made over." }) {
                    drawRoomCard(shownRoom, if (canPick) inRoom else shownPicks, fresh, reveal.value, t, dark)
                    drawRoundRect(Color.White.copy(alpha = .7f), Offset.Zero, size, CornerRadius(18.dp.toPx()), style = Stroke(3.dp.toPx()))
                }
                if (canPick) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0..2) Surface(onClick = { fresh = part; onPick(i); scope.launch { reveal.snapTo(0f); reveal.animateTo(1f, tween(1500, easing = FastOutSlowInEasing)); delay(700); if (stars > 0) fresh = -1 } },
                        modifier = Modifier.weight(1f).semantics { contentDescription = "${RoomParts.Styles[part][i]} ${RoomParts.name(room, part)}" }, shape = RoundedCornerShape(18.dp), color = Look.CreamDeep, shadowElevation = 5.dp, border = BorderStroke(2.dp, Look.Accent.copy(alpha = .35f))) {
                        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Canvas(Modifier.fillMaxWidth().aspectRatio(.92f)) { drawRoomCard(room, inRoom + i, -1, 1f, t, dark, part); drawRoundRect(Color.White.copy(alpha = .7f), Offset.Zero, size, CornerRadius(12.dp.toPx()), style = Stroke(2.dp.toPx())) }
                            Text(RoomParts.Styles[part][i], fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (i in 0 until RoomParts.PER) Canvas(Modifier.size(22.dp)) { drawTotStar(center, size.minDimension * .48f, if (i < (if (canPick) inRoom.size else shownPicks.size)) 1f else 0f) } }
                if (onSort != null && fresh == -1) {
                    LookButton("Shelf sort", Modifier.fillMaxWidth(), quiet = canPick) { onSort() }
                }
                if (!canPick) LookButton(if (endless) "Back to the game" else "Play level $level", Modifier.fillMaxWidth()) { onClose() }
                else LookButton("Later", Modifier.fillMaxWidth(), quiet = true) { onClose() }
            }
        }
    }
}


// ==================== THE GAME ====================

@Composable
internal fun RoomMakeoverGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val kept = rememberKeepsake(store, game.id, session)
        var keep by remember(session) { mutableStateOf(kept.read()?.let { decodeSavedGame(it, RoomKeep.serializer()) } ?: RoomKeep()) }
        fun put(k: RoomKeep) { keep = k; kept.put(GameSaveJson.encodeToString(RoomKeep.serializer(), k)) }
        var page by remember(session) { mutableStateOf(keep.stars > 0 && !endless) }
        var sorting by remember(session) { mutableStateOf(false) }
        BloomPlay(game, state, store, RoomSkin, 1, RoomWords, endless,
            backdrop = { t, dark -> drawRoomBackdrop(t, dark) },
            ownTool = { m -> ToolTile(m, Icons.Rounded.Weekend, "Room", active = keep.stars > 0) { store.playTap(); page = true } },
            onWon = { put(keep.copy(stars = keep.stars + 1)) },
            page = {
                if (page) RoomPage(keep, level, endless,
                    onSort = if (state.dailyModeActive) null else ({ store.playTap(); sorting = true }),
                    onPick = { i ->
                        store.playClip("garden_reveal.wav", 2, .7f)
                        put(keep.copy(stars = keep.stars - 1, picks = keep.picks + i))
                    }
                ) { store.playTap(); page = false }
                if (page && sorting) ShelfSortGame(keep, store, state.config.reduceMotion, ::put) { sorting = false }
            })
    }
}

// ==================== GUIDE AND COVER ====================

internal val RoomMakeoverGuide = arcadeGuide(
    GuidePage("Swap to match three", "Drag a piece onto its neighbour. Three or more alike in a line are picked up.", 3.2f) { t, _ ->
        drawRoomBackdrop(t, false)
        val s = size.width / 5f; val y = size.height * .5f; val k = soft(t, .6f, 1.1f); val gone = soft(t, 1.4f, 1.8f)
        val kinds = listOf(3, 3, 0, 3, 1)
        for (i in 0 until 5) drawRoomGround(Rect(Offset(s * i, y - s / 2), Size(s, s)), i % 2 == 0, 0, false)
        for (i in 0 until 5) { var x = s * (i + .5f); if (i == 2) x += s * k; if (i == 3) x -= s * k
            val matched = (i == 0 || i == 1 || i == 3) && t > 1.4f; if (matched && gone >= 1f) continue
            withTransform({ if (matched) scale(1f - gone, 1f - gone, Offset(x, y)) }) { drawRoomTile(kinds[i], Offset(x, y), s * .86f) } }
        drawFinger(Offset(s * (3.5f - k), y + s * .3f), s * .9f, 1f - soft(t, 1.2f, 1.4f), pressed = t in .4f..1.1f)
    },
    GuidePage("Dust and boxes", "Match on dusty tiles to sweep them clean. Match beside a box to unpack it.", 3.0f) { t, _ ->
        drawRoomBackdrop(t, false)
        val s = size.width / 4f; val y = size.height * .5f
        drawRoomGround(Rect(Offset(s * .5f, y - s / 2), Size(s, s)), true, if (t > 1.6f) 0 else 1, false); drawRoomTile(2, Offset(s, y), s * .86f)
        drawRoomGround(Rect(Offset(s * 2.5f, y - s / 2), Size(s, s)), false, 0, false); drawRoomBox(if (t > 1.6f) 1 else 2, Offset(s * 3f, y), s, 2)
    },
    GuidePage("Specials", "Four in a line clears a row, an L makes a sparkle burst, five makes a palette that clears a colour.", 3.0f) { t, _ ->
        drawRoomBackdrop(t, false)
        val s = size.width / 4.5f; val y = size.height * .5f; val pulse = 1f + .06f * sin(t * 5f)
        withTransform({ scale(pulse, pulse, Offset(s * .9f, y)) }) { drawRoomTile(0, Offset(s * .9f, y), s); drawRoomPower(BloomSwap.ROW, Offset(s * .9f, y), s, t) }
        withTransform({ scale(pulse, pulse, Offset(s * 2.25f, y)) }) { drawRoomTile(4, Offset(s * 2.25f, y), s); drawRoomPower(BloomSwap.BURST, Offset(s * 2.25f, y), s, t) }
        withTransform({ rotate(sin(t * 3f) * 12f, Offset(s * 3.6f, y)) }) { drawRoomTile(BloomSwap.BLOOM, Offset(s * 3.6f, y), s) }
    },
    GuidePage("Make the room yours", "Win a level or open Room and try Shelf sort. Spend a star on wallpaper, a rug, a sofa and more.", 3.4f) { t, _ ->
        drawRoomScene(0, listOf(1, 0, 1), 2, soft(t, .5f, 2.4f), t, false)
    }
)

internal val RoomMakeoverCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height); val c = center; val u = s / 4.4f
    drawRoundRect(Color(0xFFFBE0E6), c - Offset(s * .46f, s * .46f), Size(s * .92f, s * .92f), CornerRadius(s * .12f)); for (x in 0..7) if (x % 2 == 0) drawRect(Color.White.copy(alpha = .5f), Offset(c.x - s * .46f + x * s * .115f, c.y - s * .46f), Size(s * .115f, s * .5f))
    drawRoundRect(Color(0xFFD9A873), Offset(c.x - s * .46f, c.y + s * .1f), Size(s * .92f, s * .36f), CornerRadius(s * .12f))
    drawRoomTile(3, c + Offset(-u * .95f, -u * .7f), u * 1.1f); drawRoomTile(1, c + Offset(u * .95f, -u * .75f), u * 1.1f)
    drawRoomTile(2, c + Offset(-u * 1f, u * .85f), u * 1.05f); drawRoomTile(0, c + Offset(u * 1f, u * .85f), u * 1.05f)
    drawRoomTile(BloomSwap.BLOOM, c, u * 1.35f)
}
