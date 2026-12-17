package com.topgames.ui.games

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
import androidx.compose.ui.graphics.drawscope.withTransform
import com.topgames.core.games.DollHouse
import com.topgames.core.games.DollHouseState
import com.topgames.ui.SafeBrush
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Pictures for the Dolls House: six rooms, the family, the pets' places and the toys. Everything is drawn in room units
// through [DollPen], light from the upper left, soft shadows on the floor.

/** Room units to pixels. */
internal class DollPen(val o: Offset, val u: Float) {
    fun at(x: Float, y: Float) = Offset(o.x + x * u, o.y + y * u)
    fun size(w: Float, h: Float) = Size(w * u, h * u)
}

private const val BACK = 8.4f // where the wall meets the floor

internal class DollRoomInk(val wall: Color, val wall2: Color, val floor: Color, val floor2: Color, val trim: Color, val outside: Color)
internal val DollRooms = listOf(
    DollRoomInk(Color(0xFFFFF0C8), Color(0xFFF6DFA6), Color(0xFFE9B97A), Color(0xFFC98E52), Color(0xFFFFFFFF), Color(0xFFF7C66A)),   // kitchen
    DollRoomInk(Color(0xFFEBDDF7), Color(0xFFD9C3EE), Color(0xFFD9A273), Color(0xFFB47A4E), Color(0xFFFFFFFF), Color(0xFFB69BE0)),   // bedroom
    DollRoomInk(Color(0xFFD5F2EC), Color(0xFFB2E3DA), Color(0xFFEAF4F7), Color(0xFFBFD3DC), Color(0xFFFFFFFF), Color(0xFF7FCFD0)),   // bathroom
    DollRoomInk(Color(0xFF9FDCF5), Color(0xFFD8F1FA), Color(0xFF7CC66A), Color(0xFF55A24E), Color(0xFFFFFFFF), Color(0xFF8FD47E)),   // garden
    DollRoomInk(Color(0xFFCFE9FA), Color(0xFFB4D9F4), Color(0xFFF2C784), Color(0xFFD59A52), Color(0xFFFFFFFF), Color(0xFFFF9C8A)),   // playroom
    DollRoomInk(Color(0xFFF6DCCB), Color(0xFFE9C2AA), Color(0xFFB98058), Color(0xFF8A5634), Color(0xFFFFF4E6), Color(0xFFE38A6A))    // music attic
)

/** How far the garden swing has swung, in degrees: high with someone on it, a breath of breeze without. */
internal fun dollSwing(s: DollHouseState, t: Float) = if (s.things.any { it.room == 3 && it.seat == 1 }) sin(t * 2.2f) * 18f else sin(t * .9f) * 3f
/** How far the rocking horse leans: it rocks after a tap and keeps rocking with a rider. */
internal fun dollRock(rk: Float, s: DollHouseState, t: Float) = (if (rk in 0f..1f) sin(rk * PI.toFloat() * 6f) * 14f * (1f - rk) else 0f) + if (s.things.any { it.room == 4 && it.seat == 2 }) sin(t * 3.2f) * 8f else 0f
internal const val DollSwingTop = 3.15f

/** How dim a room is: 0 bright day, up to .55 at night with the lamp off. */
internal fun dollDim(dark: Boolean, lit: Boolean) = if (dark) (if (lit) .28f else .52f) else (if (lit) 0f else .18f)

// ==================== THE ROOMS ====================

/** The still parts of a room: walls, floor, window frame, furniture. Drawn once and kept. */
internal fun DrawScope.drawDollRoomStill(room: Int, p: DollPen, dark: Boolean) {
    val ink = DollRooms[room]; val u = p.u
    val outsideDay = listOf(Color(0xFF8FD6F7), Color(0xFFD7F2FB)); val outsideNight = listOf(Color(0xFF1A1B4B), Color(0xFF4A3B7A))
    fun window(x0: Float, y0: Float, x1: Float, y1: Float, round: Boolean = false) {
        val a = p.at(x0, y0); val sz = p.size(x1 - x0, y1 - y0)
        val shape = Path().apply { if (round) addOval(Rect(a, sz)) else addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(a, sz), CornerRadius(u * .2f))) }
        drawPath(shape, Brush.verticalGradient(if (dark) outsideNight else outsideDay, a.y, a.y + sz.height))
        if (dark) { val r = Random(room * 7 + 3); repeat(9) { drawCircle(Color.White.copy(alpha = .4f + .5f * r.nextFloat()), u * .03f, a + Offset(sz.width * r.nextFloat(), sz.height * .7f * r.nextFloat())) }; drawCircle(Color(0xFFF4F0DC), u * .28f, a + Offset(sz.width * .72f, sz.height * .3f)); drawCircle(Color(0xFF2A2B5E), u * .24f, a + Offset(sz.width * .72f + u * .12f, sz.height * .3f - u * .06f)) }
        else { drawCircle(Color(0xFFFFF3B8), u * .32f, a + Offset(sz.width * .75f, sz.height * .3f)); drawPuffCloud(a + Offset(sz.width * .3f, sz.height * .45f), u * .25f, Color.White.copy(alpha = .9f)) }
        drawPath(shape, ink.trim, style = Stroke(u * .16f)); if (!round) { drawLine(ink.trim, a + Offset(sz.width / 2, 0f), a + Offset(sz.width / 2, sz.height), u * .09f); drawLine(ink.trim, a + Offset(0f, sz.height / 2), a + Offset(sz.width, sz.height / 2), u * .09f) }
        else { drawLine(ink.trim, a + Offset(sz.width / 2, 0f), a + Offset(sz.width / 2, sz.height), u * .08f); drawLine(ink.trim, a + Offset(0f, sz.height / 2), a + Offset(sz.width, sz.height / 2), u * .08f) }
        drawPath(shape, Color.Black.copy(alpha = .12f), style = Stroke(u * .03f))
        if (!round) drawRoundRect(Brush.verticalGradient(listOf(ink.trim, ink.trim.dim(.12f))), a + Offset(-u * .25f, sz.height), Size(sz.width + u * .5f, u * .22f), CornerRadius(u * .06f))
    }
    // Wall and floor.
    if (room == 3) {
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF16174A), Color(0xFF3D3577), Color(0xFF7A5A8E)) else listOf(Color(0xFF7FCBF2), Color(0xFFBFE6F7), Color(0xFFEAF8F4)), p.o.y, p.at(0f, 8f).y), p.o, p.size(12f, 8f))
        if (dark) { val r = Random(5); repeat(30) { drawCircle(Color.White.copy(alpha = .35f + .5f * r.nextFloat()), u * .03f, p.at(12f * r.nextFloat(), 5f * r.nextFloat())) } }
        // Hills far off, then the fence, then the lawn.
        val hill = Path().apply { moveTo(p.at(0f, 6.2f).x, p.at(0f, 6.2f).y); cubicTo(p.at(3f, 4.6f).x, p.at(3f, 4.6f).y, p.at(6f, 6.6f).x, p.at(6f, 6.6f).y, p.at(12f, 5.2f).x, p.at(12f, 5.2f).y); lineTo(p.at(12f, 8f).x, p.at(12f, 8f).y); lineTo(p.at(0f, 8f).x, p.at(0f, 8f).y); close() }
        drawPath(hill, if (dark) Color(0xFF3B4A7A) else Color(0xFFA6D99A))
        for (i in 0..13) { val x = .3f + i * .9f; val a = p.at(x, 5.6f); drawRoundRect(Brush.horizontalGradient(listOf(Color.White.dim(if (dark) .4f else 0f), Color(0xFFE2D8CC).dim(if (dark) .4f else 0f)), a.x, a.x + u * .5f), a, p.size(.5f, 2.4f), CornerRadius(u * .25f, u * .25f)) }
        drawRect(Color(0xFFEFE6DA).dim(if (dark) .4f else 0f), p.at(0f, 6.2f), p.size(12f, .22f)); drawRect(Color(0xFFEFE6DA).dim(if (dark) .4f else 0f), p.at(0f, 7.3f), p.size(12f, .22f))
        drawRect(Brush.verticalGradient(listOf(ink.floor.dim(if (dark) .45f else 0f), ink.floor2.dim(if (dark) .45f else 0f)), p.at(0f, 7.9f).y, p.at(0f, 10f).y), p.at(0f, 7.9f), p.size(12f, 2.1f))
        val r = Random(8); repeat(70) { val g = p.at(12f * r.nextFloat(), 8f + 2f * r.nextFloat()); drawLine(Color(0xFF3F8A3A).copy(alpha = .5f), g, g + Offset(u * .03f, -u * .16f), u * .03f) }
        // The tree on the right with its branch for the swing.
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFA87148), Color(0xFF6E4428)), p.at(10.3f, 0f).x, p.at(11.1f, 0f).x), p.at(10.3f, 2.2f), p.size(.8f, 6.9f), CornerRadius(u * .2f))
        drawLine(Color(0xFF7A4E2E), p.at(10.5f, 3.3f), p.at(7.8f, 3.05f), u * .32f, StrokeCap.Round)
        for ((x, y, rr) in listOf(Triple(10.6f, 1.6f, 1.5f), Triple(9.3f, 1.9f, 1.2f), Triple(11.6f, 2.6f, 1.1f), Triple(10.2f, .6f, 1.1f), Triple(8.4f, 2.5f, .9f))) { val c = p.at(x, y); drawCircle(Color(0xFF2F7A3A).dim(if (dark) .4f else 0f), u * rr, c + Offset(u * .1f, u * .15f)); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF8ED46A), Color(0xFF4CA24A), Color(0xFF2F7A3A)).map { it.dim(if (dark) .4f else 0f) }, c - Offset(u * rr * .3f, u * rr * .4f), u * rr * 1.4f), u * rr, c) }
        for ((x, y) in listOf(9.6f to 1.4f, 11.0f to 2.2f, 10.0f to 2.9f, 8.7f to 2.2f)) drawCircle(Color(0xFFE8434F), u * .14f, p.at(x, y))
        // Bench, table and the flower bed's earth.
        drawRoundRect(Color(0xFF8A5634), p.at(2.3f, 8.0f), p.size(1.5f, .22f), CornerRadius(u * .06f)); drawRoundRect(Color(0xFFB57B4A), p.at(2.3f, 7.15f), p.size(1.5f, .5f), CornerRadius(u * .08f)); for (lx in listOf(2.45f, 3.55f)) drawRect(Color(0xFF6E4428), p.at(lx, 8.2f), p.size(.12f, .8f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD9DDE6))), p.at(4.85f, 7.55f), p.size(2.1f, .2f), CornerRadius(u * .08f)); drawRect(Color(0xFFC9CCD8), p.at(5.8f, 7.75f), p.size(.2f, 1.3f)); drawOval(Color(0xFFC9CCD8), p.at(5.3f, 8.95f), p.size(1.2f, .25f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8A5A3A), Color(0xFF5E3A22))), p.at(.3f, 8.2f), p.size(1.8f, .7f), CornerRadius(u * .3f))
        return
    }
    drawRect(Brush.verticalGradient(listOf(ink.wall, ink.wall2), p.o.y, p.at(0f, BACK).y), p.o, p.size(12f, BACK))
    // Wallpaper patterns, one for each room.
    val pat = ink.wall2.dim(.08f).copy(alpha = .55f)
    when (room) {
        0 -> for (y in 0..7) for (x in 0..11) if ((x + y) % 2 == 0) drawCircle(pat, u * .05f, p.at(x + .5f, y + .6f))
        1 -> for (x in 0..23) drawRect(pat.copy(alpha = .35f), p.at(x * .5f, 0f), p.size(.18f, BACK))
        2 -> { for (y in 0..16) drawLine(Color.White.copy(alpha = .5f), p.at(0f, 3.8f + y * .3f), p.at(12f, 3.8f + y * .3f), u * .02f); for (x in 0..39) drawLine(Color.White.copy(alpha = .5f), p.at(x * .3f, 3.8f), p.at(x * .3f, BACK), u * .02f) }
        4 -> for ((x, y) in listOf(2f to 1.2f, 6.2f to 2.4f, 9.5f to .9f, 4.5f to 5.6f, 10.6f to 5.2f)) drawPuffCloud(p.at(x, y), u * .3f, Color.White.copy(alpha = .7f))
        else -> for (y in 0..7) for (x in 0..11) drawRangeHeart(p.at(x + (y % 2) * .5f + .25f, y + .7f), u * .08f, pat.copy(alpha = .3f))
    }
    // The attic's sloping roof beams.
    if (room == 5) { val roof = Path().apply { val a = p.at(0f, 0f); moveTo(a.x, a.y); lineTo(p.at(0f, 3.2f).x, p.at(0f, 3.2f).y); lineTo(p.at(6f, -.2f).x, p.at(6f, -.2f).y); lineTo(p.at(12f, 3.2f).x, p.at(12f, 3.2f).y); lineTo(p.at(12f, 0f).x, p.at(12f, 0f).y); close() }
        drawPath(roof, Brush.verticalGradient(listOf(Color(0xFF8A5634), Color(0xFF5E3A22)))); drawLine(Color(0xFFB98058), p.at(0f, 3.2f), p.at(6f, -.2f), u * .25f); drawLine(Color(0xFFB98058), p.at(6f, -.2f), p.at(12f, 3.2f), u * .25f) }
    // Skirting board and floor.
    drawRect(ink.trim.dim(.06f), p.at(0f, BACK - .32f), p.size(12f, .32f)); drawRect(Color.Black.copy(alpha = .08f), p.at(0f, BACK - .05f), p.size(12f, .05f))
    drawRect(Brush.verticalGradient(listOf(ink.floor, ink.floor2), p.at(0f, BACK).y, p.at(0f, 10f).y), p.at(0f, BACK), p.size(12f, 10f - BACK))
    if (room == 2) for (x in 0..11) for (y in 0..1) if ((x + y) % 2 == 0) drawRect(Color.White.copy(alpha = .45f), p.at(x * 1f, BACK + y * .8f), p.size(1f, .8f))
    else for (i in 0..5) { val y = BACK + i * .28f; drawLine(Color.Black.copy(alpha = .10f), p.at(0f, y), p.at(12f, y), u * .025f); for (k in 0..6) drawLine(Color.Black.copy(alpha = .07f), p.at((k * 2.1f + i * .9f) % 12f, y), p.at((k * 2.1f + i * .9f) % 12f, y + .28f), u * .02f) }
    // A rug in the bedroom, playroom and attic.
    if (room in listOf(1, 4, 5)) { val c = p.at(6f, 9.3f); drawOval(Color.Black.copy(alpha = .12f), Offset(c.x - u * 3.1f, c.y - u * .38f), Size(u * 6.2f, u * .9f)); drawOval(listOf(Color(0xFFFF9EB7), Color(0xFF7FD3F7), Color(0xFFF5B85A))[room % 3], Offset(c.x - u * 3f, c.y - u * .45f), Size(u * 6f, u * .85f)); drawOval(Color.White.copy(alpha = .4f), Offset(c.x - u * 2.4f, c.y - u * .3f), Size(u * 4.8f, u * .55f), style = Stroke(u * .06f)) }
    when (room) {
        0 -> {
            window(5.2f, .9f, 8.2f, 2.9f)
            // Wall shelf.
            drawWood(p.at(5.1f, 3.35f), p.size(3.2f, .22f), u * .06f, MatchWood.Maple, 3)
            // Counter: tiles, cupboards, sink and hob.
            drawRect(Color.White, p.at(.5f, 3.75f), p.size(2.95f, 2.2f)); for (y in 0..3) for (x in 0..5) drawRect(Color(0xFF7FB8E8).copy(alpha = .35f), p.at(.55f + x * .49f, 3.8f + y * .55f), p.size(.45f, .5f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE2DCD4))), p.at(.45f, 5.92f), p.size(3.05f, .28f), CornerRadius(u * .06f))
            drawRect(Brush.verticalGradient(listOf(Color(0xFF7FC4A8), Color(0xFF5AA084))), p.at(.55f, 6.2f), p.size(2.85f, 2.3f)); for (d in 0..1) { drawRoundRect(Color.White.copy(alpha = .18f), p.at(.7f + d * 1.42f, 6.4f), p.size(1.25f, 1.9f), CornerRadius(u * .08f)); drawCircle(Color(0xFFFFE08A), u * .08f, p.at(1.75f + d * .3f, 7.3f)) }
            drawRoundRect(Color(0xFFB8C2CF), p.at(1.0f, 5.86f), p.size(1.0f, .16f), CornerRadius(u * .06f)); drawRoundRect(Color(0xFF3A3A48), p.at(2.3f, 5.86f), p.size(1.0f, .1f), CornerRadius(u * .04f))
            // The tap (water comes later) and the pot.
            drawLine(Color(0xFFC8D0DA), p.at(1.5f, 5.9f), p.at(1.5f, 5.0f), u * .12f, StrokeCap.Round); drawLine(Color(0xFFC8D0DA), p.at(1.5f, 5.0f), p.at(1.9f, 5.0f), u * .12f, StrokeCap.Round); drawCircle(Color(0xFFE0485A), u * .09f, p.at(1.5f, 5.0f))
            // Fridge.
            drawRoundRect(Color.Black.copy(alpha = .15f), p.at(9.75f, 2.5f), p.size(1.9f, 6.0f), CornerRadius(u * .3f))
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE6EEF6), Color(0xFFC9D6E3)), p.at(9.6f, 0f).x, p.at(11.5f, 0f).x), p.at(9.6f, 2.4f), p.size(1.9f, 6.05f), CornerRadius(u * .3f))
            drawLine(Color(0xFFB0BCCB), p.at(9.6f, 4.3f), p.at(11.5f, 4.3f), u * .05f); drawRoundRect(Color(0xFFB0BCCB), p.at(9.8f, 3.0f), p.size(.12f, .9f), CornerRadius(u * .06f)); drawRoundRect(Color(0xFFB0BCCB), p.at(9.8f, 4.7f), p.size(.12f, 1.4f), CornerRadius(u * .06f))
            for ((i, c) in listOf(Color(0xFFFF7A8A), Color(0xFFFFD84A), Color(0xFF7FD3F7)).withIndex()) drawCircle(c, u * .12f, p.at(10.5f + i * .35f, 5.2f + (i % 2) * .3f))
            // Table and two chairs.
            drawRoundRect(Color.Black.copy(alpha = .12f), p.at(5.5f, 9.05f), p.size(2.6f, .2f), CornerRadius(u * .1f))
            for (lx in listOf(5.75f, 7.65f)) drawRect(Brush.horizontalGradient(listOf(Color(0xFFC98A5A), Color(0xFF8A5634))), p.at(lx, 6.5f), p.size(.18f, 2.6f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF8FA3), Color(0xFFE0485A))), p.at(5.4f, 6.3f), p.size(2.8f, .5f), CornerRadius(u * .12f)); for (k in 0..6) drawRect(Color.White.copy(alpha = .6f), p.at(5.45f + k * .4f, 6.3f), p.size(.2f, .5f))
            for (cx in listOf(4.55f, 8.95f)) { drawRect(Color(0xFF8A5634), p.at(cx - .5f, 7.05f), p.size(1.0f, .18f)); for (lx in listOf(cx - .45f, cx + .33f)) drawRect(Color(0xFF6E4428), p.at(lx, 7.2f), p.size(.12f, 1.95f)); val back = if (cx < 6f) cx - .5f else cx + .38f; drawRoundRect(Color(0xFFB57B4A), p.at(back, 5.4f), p.size(.14f, 1.8f), CornerRadius(u * .06f)) }
        }
        1 -> {
            window(8.9f, 1.0f, 11.3f, 3.2f)
            drawWood(p.at(8.8f, 3.6f), p.size(2.6f, .22f), u * .06f, MatchWood.Maple, 5)
            // Bed: headboard, mattress, legs.
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB57B4A), Color(0xFF7A4E2E))), p.at(1.55f, 4.7f), p.size(.55f, 4.4f), CornerRadius(u * .25f, u * .25f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB57B4A), Color(0xFF7A4E2E))), p.at(6.1f, 6.0f), p.size(.4f, 3.1f), CornerRadius(u * .2f, u * .2f))
            drawRoundRect(Color.White, p.at(1.9f, 6.75f), p.size(4.4f, .6f), CornerRadius(u * .2f)); drawRoundRect(Color(0xFFFFFFFF), p.at(2.0f, 6.15f), p.size(1.3f, .7f), CornerRadius(u * .3f)); drawRoundRect(Color(0xFFE6E0F0), p.at(2.0f, 6.55f), p.size(1.3f, .3f), CornerRadius(u * .15f))
            drawRect(Color(0xFF7A4E2E), p.at(1.9f, 7.35f), p.size(4.4f, .5f))
            // Bedside table.
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE9DCC8))), p.at(6.85f, 6.55f), p.size(1.4f, 2.6f), CornerRadius(u * .12f)); drawCircle(Color(0xFFD9A136), u * .08f, p.at(7.55f, 7.6f)); drawLine(Color(0xFFD9C8B0), p.at(6.9f, 7.15f), p.at(8.2f, 7.15f), u * .03f)
            // Armchair.
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7FB8E8), Color(0xFF4F86C6))), p.at(8.55f, 5.9f), p.size(1.9f, 2.6f), CornerRadius(u * .5f, u * .5f)); drawRoundRect(Color(0xFF6FA8DC), p.at(8.4f, 7.2f), p.size(2.2f, .9f), CornerRadius(u * .3f)); for (lx in listOf(8.7f, 10.2f)) drawRect(Color(0xFF6E4428), p.at(lx, 8.1f), p.size(.12f, 1.0f))
        }
        2 -> {
            drawRect(Color.White.copy(alpha = .25f), p.at(0f, 3.8f), p.size(12f, BACK - 3.8f))
            drawWood(p.at(.8f, 3.4f), p.size(2.2f, .2f), u * .05f, MatchWood.Maple, 7); for (i in 0..2) drawRoundRect(listOf(Color(0xFFFF9EB7), Color(0xFF7FD3F7), Color(0xFFFFE08A))[i], p.at(2.0f + i * .3f, 2.6f), p.size(.26f, .8f), CornerRadius(u * .06f))
            // Mirror and sink.
            drawRoundRect(Color(0xFFFFFFFF), p.at(8.25f, 1.6f), p.size(2.1f, 3.0f), CornerRadius(u * 1f)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFFDDF5FF), Color(0xFF9FD6EE)), p.at(8.4f, 1.75f), p.at(10.2f, 4.45f)), p.at(8.4f, 1.75f), p.size(1.8f, 2.7f), CornerRadius(u * .9f))
            drawLine(Color.White.copy(alpha = .7f), p.at(8.8f, 2.4f), p.at(9.3f, 1.9f), u * .1f, StrokeCap.Round)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFDDE6EE))), p.at(7.95f, 5.7f), p.size(2.7f, .5f), CornerRadius(u * .2f)); drawRect(Color(0xFFDDE6EE), p.at(9.05f, 6.2f), p.size(.5f, 2.9f))
            drawLine(Color(0xFFC8D0DA), p.at(9.3f, 5.75f), p.at(9.3f, 5.2f), u * .1f, StrokeCap.Round); drawLine(Color(0xFFC8D0DA), p.at(9.3f, 5.2f), p.at(9.0f, 5.2f), u * .1f, StrokeCap.Round)
            // Bath tap on the wall.
            drawLine(Color(0xFFC8D0DA), p.at(1.6f, 5.6f), p.at(2.2f, 5.6f), u * .14f, StrokeCap.Round); drawLine(Color(0xFFC8D0DA), p.at(2.2f, 5.6f), p.at(2.2f, 6.0f), u * .12f, StrokeCap.Round); drawCircle(Color(0xFF7FB8E8), u * .12f, p.at(1.6f, 5.6f))
            drawRect(Brush.verticalGradient(listOf(Color(0xFF9FDCEA), Color(0xFF6FBCD0))), p.at(2.0f, 6.85f), p.size(4.3f, .5f))
        }
        4 -> {
            window(4.6f, 1.0f, 6.9f, 3.0f)
            // Toy shelves.
            for (y in listOf(3.5f, 6.1f)) drawWood(p.at(7.3f, y), p.size(4.0f, .24f), u * .06f, MatchWood.Cherry, (y * 3).toInt()); for (x in listOf(7.4f, 11.1f)) drawRect(Color(0xFF8A5634), p.at(x, 3.5f), p.size(.14f, 5.6f))
            // Slide: ladder, platform, chute.
            for (lx in listOf(1.2f, 2.0f)) drawRoundRect(Color(0xFFFFC94A), p.at(lx, 4.4f), p.size(.16f, 4.7f), CornerRadius(u * .08f)); for (k in 0..5) drawLine(Color(0xFFF2A23A), p.at(1.25f, 5.0f + k * .7f), p.at(2.12f, 5.0f + k * .7f), u * .1f)
            drawRoundRect(Color(0xFFFF7A6A), p.at(1.1f, 4.4f), p.size(2.6f, .24f), CornerRadius(u * .1f))
            val chute = Path().apply { val a = p.at(3.5f, 4.45f); moveTo(a.x, a.y); cubicTo(p.at(4.6f, 5.2f).x, p.at(4.6f, 5.2f).y, p.at(5.2f, 8.6f).x, p.at(5.2f, 8.6f).y, p.at(6.9f, 8.95f).x, p.at(6.9f, 8.95f).y) }
            drawPath(chute, Color(0xFFD94A5A), style = Stroke(u * .55f, cap = StrokeCap.Round)); drawPath(chute, Color(0xFFFF8A8A), style = Stroke(u * .36f, cap = StrokeCap.Round)); drawPath(chute, Color.White.copy(alpha = .35f), style = Stroke(u * .08f, cap = StrokeCap.Round))
        }
        else -> {
            window(9.3f, 1.4f, 11.3f, 3.4f, round = true)
            drawWood(p.at(.5f, 3.45f), p.size(2.6f, .22f), u * .06f, MatchWood.Walnut, 9); for (i in 0..4) drawRoundRect(listOf(Color(0xFFE0485A), Color(0xFF4F86C6), Color(0xFFFFC94A), Color(0xFF5AA084), Color(0xFF9B5CF0))[i], p.at(.7f + i * .36f, 2.55f + (i % 2) * .1f), p.size(.3f, .9f - (i % 2) * .1f), CornerRadius(u * .05f))
            // Piano.
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF4A2E3A), Color(0xFF2A1820))), p.at(.4f, 3.9f), p.size(3.9f, 5.2f), CornerRadius(u * .2f)); drawRect(Color.White, p.at(.6f, 5.9f), p.size(3.5f, .55f))
            for (k in 0..9) drawLine(Color(0xFF9A8A9A), p.at(.6f + k * .35f, 5.9f), p.at(.6f + k * .35f, 6.45f), u * .02f); for (k in listOf(0, 1, 3, 4, 5, 7, 8)) drawRect(Color(0xFF1A1018), p.at(.83f + k * .35f, 5.9f), p.size(.2f, .32f))
            drawRect(Color(0xFF3A2430), p.at(.4f, 6.45f), p.size(3.9f, .3f)); drawCircle(Color(0xFFFFE08A), u * .05f, p.at(.8f, 4.3f)); drawCircle(Color(0xFFFFE08A), u * .05f, p.at(3.9f, 4.3f))
            drawRoundRect(Color(0xFF8A5634), p.at(2.0f, 7.4f), p.size(1.3f, .25f), CornerRadius(u * .1f)); for (lx in listOf(2.1f, 3.05f)) drawRect(Color(0xFF6E4428), p.at(lx, 7.6f), p.size(.12f, 1.5f))
            // Record player table.
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC98A5A), Color(0xFF8A5634))), p.at(5.8f, 5.6f), p.size(2.3f, .25f), CornerRadius(u * .06f)); for (lx in listOf(6.0f, 7.75f)) drawRect(Color(0xFF6E4428), p.at(lx, 5.8f), p.size(.12f, 3.3f))
            drawRoundRect(Color(0xFFE0485A), p.at(6.0f, 5.1f), p.size(1.9f, .5f), CornerRadius(u * .1f))
            // Beanbag.
            drawOval(Brush.verticalGradient(listOf(Color(0xFFFFC94A), Color(0xFFE09A2A))), p.at(8.1f, 6.9f), p.size(1.9f, 2.3f))
            // Telescope on its stand by the window.
            drawLine(Color(0xFF6A6A7A), p.at(10.3f, 9.1f), p.at(10.3f, 6.4f), u * .08f); drawLine(Color(0xFF6A6A7A), p.at(10.3f, 6.4f), p.at(9.8f, 9.1f), u * .06f); drawLine(Color(0xFF6A6A7A), p.at(10.3f, 6.4f), p.at(10.8f, 9.1f), u * .06f)
            rotate(-32f, p.at(10.3f, 6.2f)) { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7FB8E8), Color(0xFF3F6FA8)), p.at(0f, 5.95f).y, p.at(0f, 6.45f).y), p.at(9.3f, 5.95f), p.size(2.0f, .5f), CornerRadius(u * .2f)); drawRect(Color(0xFFFFE08A), p.at(11.1f, 5.95f), p.size(.12f, .5f)) }
        }
    }
}

/** Light from a lamp, a dimmed room at night, and the moving parts of each room. */
internal fun DrawScope.drawDollRoomLive(room: Int, p: DollPen, s: DollHouseState, t: Float, dark: Boolean, busy: (String) -> Float) {
    val u = p.u; fun on(k: String) = "$room/$k" in s.on
    when (room) {
        0 -> {
            curtains(p, 5.2f, .9f, 8.2f, 2.9f, on("curtain"), t, Color(0xFFFF8FA3))
            val tap = busy("tap"); if (tap in 0f..1f) water(p, 1.9f, 5.05f, 5.86f, t, tap)
            // The pot simmers and steams while it is busy, otherwise rests.
            val pot = busy("pot"); val bub = if (pot in 0f..1f) 1f - pot else 0f; val pc = p.at(2.8f, 5.86f)
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFF8A7A), Color(0xFFD9433A)), pc.x - u * .45f, pc.x + u * .45f), Offset(pc.x - u * .45f, pc.y - u * .62f), Size(u * .9f, u * .62f), CornerRadius(u * .12f))
            withTransform({ translate(0f, -bub * abs(sin(t * 22f)) * u * .08f); rotate(bub * sin(t * 17f) * 6f, pc - Offset(0f, u * .62f)) }) { drawRoundRect(Color(0xFFB0303A), Offset(pc.x - u * .5f, pc.y - u * .72f), Size(u, u * .13f), CornerRadius(u * .06f)); drawCircle(Color(0xFF3A3A48), u * .07f, pc - Offset(0f, u * .8f)) }
            if (bub > 0f) steam(p, 2.8f, 5.0f, t, bub)
            // Fridge door swings open to show the shelves.
            val fr = busy("fridge"); val open = if (fr in 0f..1f) soft(fr, 0f, .15f) * (1f - soft(fr, .8f, 1f)) else 0f
            if (open > 0f) { drawRect(Color(0xFFFFFDE8), p.at(9.7f, 2.55f), p.size(1.7f, 5.8f)); drawRect(Color(0xFFFFF6B0).copy(alpha = .6f), p.at(9.7f, 2.55f), p.size(1.7f, .5f)); for (y in listOf(4.0f, 5.5f, 7.0f)) drawLine(Color(0xFFCFE3F2), p.at(9.7f, y), p.at(11.4f, y), u * .06f)
                drawCircle(Color(0xFFE8434F), u * .2f, p.at(10.2f, 3.75f)); drawRoundRect(Color(0xFFFFFFFF), p.at(10.6f, 4.6f), p.size(.4f, .9f), CornerRadius(u * .08f)); drawRoundRect(Color(0xFF7FD3F7), p.at(10.6f, 4.6f), p.size(.4f, .3f), CornerRadius(u * .08f)); drawOval(Color(0xFFFFD84A), p.at(10.0f, 6.5f), p.size(.8f, .45f)); drawCircle(Color(0xFF8FD14F), u * .2f, p.at(10.9f, 6.75f))
                val w = u * 1.9f * cos(open * PI.toFloat() * .5f); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC9D6E3))), p.at(9.6f, 2.4f) - Offset(u * 1.9f * open * .25f, 0f), Size(w.coerceAtLeast(u * .2f), u * 6.05f), CornerRadius(u * .3f)) }
            // A wall clock with a swinging pendulum.
            val cc = p.at(4.4f, 1.6f); drawLine(Color(0xFF8A5634), cc, cc + Offset(sin(t * 3.1f) * u * .35f, u * 1.2f), u * .05f); drawCircle(Color(0xFFFFC94A), u * .14f, cc + Offset(sin(t * 3.1f) * u * .35f, u * 1.2f))
            drawCircle(Color(0xFF8A5634), u * .55f, cc); drawCircle(Color.White, u * .45f, cc); for (k in 0 until 12) { val a = k * PI.toFloat() / 6; drawCircle(Color(0xFF8A5634), u * .03f, cc + Offset(cos(a), sin(a)) * u * .36f) }
            val tick = busy("clock"); val spin = if (tick in 0f..1f) tick * 720f else 0f
            rotate(t * 6f + spin, cc) { drawLine(Color(0xFF3F1B45), cc, cc - Offset(0f, u * .34f), u * .045f, StrokeCap.Round) }; rotate(t * .5f + spin / 12f, cc) { drawLine(Color(0xFF3F1B45), cc, cc - Offset(0f, u * .22f), u * .065f, StrokeCap.Round) }
        }
        1 -> {
            curtains(p, 8.9f, 1.0f, 11.3f, 3.2f, on("curtain"), t, Color(0xFF9B7FE0))
            // The lamp: on or off, the shade glows.
            val lit = on("lamp"); val lc = p.at(7.55f, 5.1f)
            drawLine(Color(0xFFD9A136), p.at(7.55f, 6.55f), lc, u * .08f); drawOval(Color(0xFFD9A136), p.at(7.2f, 6.4f), p.size(.7f, .2f))
            if (lit) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE6A0).copy(alpha = if (dark) .55f else .35f), Color.Transparent), lc, u * 3f), u * 3f, lc)
            val shade = Path().apply { moveTo(lc.x - u * .35f, lc.y - u * .55f); lineTo(lc.x + u * .35f, lc.y - u * .55f); lineTo(lc.x + u * .6f, lc.y + u * .1f); lineTo(lc.x - u * .6f, lc.y + u * .1f); close() }
            drawPath(shade, if (lit) Brush.verticalGradient(listOf(Color(0xFFFFF4C4), Color(0xFFFFD36A))) else Brush.verticalGradient(listOf(Color(0xFFFF9EB7), Color(0xFFD9607E))))
            // The mobile of stars above the bed, spinning when tapped.
            val mob = busy("mobile"); val spin = if (mob in 0f..1f) (1f - mob) * 2.5f else .25f; val mc = p.at(4.0f, .5f)
            drawLine(Color(0xFF8A7A9A), mc, p.at(4.0f, 1.2f), u * .03f); drawLine(Color(0xFF8A7A9A), p.at(3.0f, 1.2f), p.at(5.0f, 1.2f), u * .05f)
            for (k in 0..2) { val a = t * spin + k * 2.1f; val x = 4.0f + cos(a) * 1f; val y = 1.2f + .9f + k * .15f; drawLine(Color(0xFF8A7A9A), p.at(x, 1.2f), p.at(x, y - .2f), u * .02f); drawRangeStarShape(p.at(x, y), u * .22f * (.8f + .2f * abs(cos(a))), listOf(Color(0xFFFFD84A), Color(0xFFFF9EB7), Color(0xFF7FD3F7))[k]) }
        }
        2 -> {
            val bt = busy("bathtap"); if (bt in 0f..1f) water(p, 2.2f, 6.05f, 7.0f, t, bt)
            val st = busy("sinktap"); if (st in 0f..1f) water(p, 9.0f, 5.25f, 5.75f, t, st)
            val shine = busy("mirror"); if (shine in 0f..1f) { val k = sin(shine * PI.toFloat()); drawLine(Color.White.copy(alpha = .8f * k), p.at(8.5f + shine * 1.6f, 4.3f), p.at(9.1f + shine * 1.6f, 1.9f), u * .25f, StrokeCap.Round); for (i in 0..3) drawRangeStarShape(p.at(8.6f + i * .45f, 2.2f + (i % 2) * 1.5f), u * .14f * k, Color.White) }
        }
        3 -> {
            // Clouds drift by day; fireflies glow at night.
            if (!dark) for (i in 0..2) { val x = ((t * .12f + i * 4.3f) % 15f) - 1.5f; drawPuffCloud(p.at(x, .9f + i * .55f), u * (.35f + .08f * i), Color.White.copy(alpha = .85f)) }
            else repeat(8) { val x = 1f + ((it * 1.37f + t * .2f * (if (it % 2 == 0) 1 else -1)) % 10f + 10f) % 10f; val y = 6.5f + sin(t * .8f + it) * .8f; val g = .5f + .5f * sin(t * 2.4f + it * 1.7f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFEFFF8A).copy(alpha = .6f * g), Color.Transparent), p.at(x, y), u * .3f), u * .3f, p.at(x, y)) }
            // Flowers in their bed: they nod in the breeze and bloom bigger when tapped.
            val fl = busy("flowers"); val grow = if (fl in 0f..1f) sin(fl * PI.toFloat()) else 0f
            for (i in 0..4) { val x = .55f + i * .35f; val sway = sin(t * 1.3f + i) * 4f; val top = p.at(x, 7.3f - (i % 2) * .3f - grow * .35f)
                rotate(sway, p.at(x, 8.3f)) { drawLine(Color(0xFF3F8A3A), p.at(x, 8.3f), top, u * .06f); drawOval(Color(0xFF5AA84A), top + Offset(u * .02f, u * .3f), Size(u * .3f, u * .14f)); val col = TotRainbow[i % TotRainbow.size]; for (k in 0..4) { val a = k * 1.2566f + t * .2f; drawCircle(col, u * (.14f + .06f * grow), top + Offset(cos(a), sin(a)) * u * (.13f + .05f * grow)) }; drawCircle(Color(0xFFFFE08A), u * .09f, top) } }
            // Sprinkler arcs of water.
            val sp = busy("sprinkler"); val sc = p.at(6.2f, 9.55f); drawOval(Color(0xFF3FA79B), Offset(sc.x - u * .3f, sc.y - u * .12f), Size(u * .6f, u * .24f)); drawRect(Color(0xFF2F7F75), Offset(sc.x - u * .05f, sc.y - u * .35f), Size(u * .1f, u * .3f))
            if (sp in 0f..1f) { val a = sin(sp * PI.toFloat()); for (k in 0..6) { val ang = -PI.toFloat() / 2 + sin(t * 3f) * .9f + (k - 3) * .18f; for (d in 1..8) { val q = sc - Offset(0f, u * .35f) + Offset(cos(ang) * d * u * .38f, sin(ang) * d * u * .38f + d * d * u * .035f); drawCircle(Color(0xFFBFEFFF).copy(alpha = .7f * a), u * .05f, q) } } }
        }
        4 -> {
            curtains(p, 4.6f, 1.0f, 6.9f, 3.0f, true, t, Color(0xFFFFC94A))
            // The rocking horse rocks when tapped or ridden.
            val ang = dollRock(busy("horse"), s, t)
            rotate(ang, p.at(8.4f, 9.0f)) { drawDollHorse(p, 8.4f, 9.0f) }
            // A night light that throws stars on the walls.
            val lit = on("stars"); val nc = p.at(2.6f, .6f); drawLine(Color(0xFF8A7A9A), p.at(2.6f, 0f), nc, u * .03f)
            if (lit) for (k in 0..9) { val a = k * .63f + t * .15f; val q = nc + Offset(cos(a) * u * (2.2f + k % 3), sin(a) * u * 1.4f + u * 1.6f); drawRangeStarShape(q, u * .13f, Color(0xFFFFE6A0).copy(alpha = if (dark) .9f else .5f)) }
            drawCircle(if (lit) Color(0xFFFFE6A0) else Color(0xFFD9CCE0), u * .32f, nc + Offset(0f, u * .3f)); drawRangeStarShape(nc + Offset(0f, u * .3f), u * .22f, if (lit) Color(0xFFFFC94A) else Color(0xFFB0A0C0))
        }
        else -> {
            // Fairy lights along the beam.
            val lit = on("lights"); for (k in 0..11) { val x = .5f + k * .95f; val y = 3.0f - (if (x < 6f) x / 6f else (12f - x) / 6f) * 2.9f + .45f + sin(k * 1.7f) * .05f; val g = if (lit) .6f + .4f * sin(t * 2f + k) else 0f; val col = TotRainbow[k % TotRainbow.size]; if (lit) drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .55f * g), Color.Transparent), p.at(x, y), u * .5f), u * .5f, p.at(x, y)); drawCircle(if (lit) col.warm(.4f) else col.dim(.4f), u * .1f, p.at(x, y)) }
            // The record spins and notes float up while it plays.
            val rec = busy("record"); val rc = p.at(6.95f, 5.0f); drawOval(Color(0xFF1A1018), Offset(rc.x - u * .8f, rc.y - u * .2f), Size(u * 1.6f, u * .4f)); drawOval(Color(0xFFFFC94A), Offset(rc.x - u * .18f, rc.y - u * .05f), Size(u * .36f, u * .1f))
            if (rec in 0f..1f) { val sh = t * 8f; drawLine(Color.White.copy(alpha = .3f), rc + Offset(cos(sh) * u * .6f, sin(sh) * u * .14f), rc - Offset(cos(sh) * u * .6f, sin(sh) * u * .14f), u * .03f); for (k in 0..2) { val f = ((rec * 3f + k / 3f) % 1f); drawDollNote(p.at(6.9f + sin(f * 6f + k) * .5f, 4.6f - f * 2.6f), u * .3f, TotRainbow[k * 2].copy(alpha = 1f - f)) } }
            drawLine(Color(0xFFC8D0DA), rc + Offset(u * .9f, -u * .3f), rc + Offset(u * .3f, -u * .02f), u * .06f, StrokeCap.Round)
            val tel = busy("telescope"); if (tel in 0f..1f) for (k in 0..5) { val q = p.at(9.5f + (k * .37f) % 1.6f, 1.6f + (k * .53f) % 1.6f); drawRangeStarShape(q, u * .14f * sin(tel * PI.toFloat()), Color(0xFFFFF6C8)) }
        }
    }
}

/** What stands in front of the family: the bath with its bubbles, the blanket over sleepers. */
internal fun DrawScope.drawDollRoomFront(room: Int, p: DollPen, s: DollHouseState, t: Float) {
    val u = p.u
    when (room) {
        1 -> { val c = Color(0xFF9B7FE0); drawRoundRect(Brush.verticalGradient(listOf(c.warm(.25f), c.dim(.1f))), p.at(3.3f, 6.7f), p.size(3.0f, .75f), CornerRadius(u * .2f)); for (k in 0..4) drawCircle(Color.White.copy(alpha = .5f), u * .07f, p.at(3.6f + k * .6f, 7.05f)) }
        2 -> {
            val foam = "2/bubbles" in s.on
            if (foam) for (k in 0..13) { val x = 2.2f + k * .3f; val y = 6.85f + sin(k * 2.1f) * .08f - abs(sin(t * 1.5f + k)) * .05f; drawCircle(Color.White, u * (.25f + .08f * sin(k * 1.3f)), p.at(x, y)); drawCircle(Color(0xFFDDF5FF), u * .1f, p.at(x - .08f, y - .08f)) }
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD5E2EC))), p.at(1.9f, 6.9f), p.size(4.5f, 1.9f), CornerRadius(u * .5f, u * .5f)); drawRoundRect(Color.White, p.at(1.75f, 6.8f), p.size(4.8f, .28f), CornerRadius(u * .14f))
            for (fx in listOf(2.3f, 5.9f)) drawRoundRect(Color(0xFFFFC94A), p.at(fx, 8.7f), p.size(.3f, .45f), CornerRadius(u * .12f))
            if (foam) repeat(5) { val f = ((t * .18f + it * .21f) % 1f); val q = p.at(2.5f + it * .8f + sin(t + it) * .2f, 6.5f - f * 5.5f); drawCircle(Color.White.copy(alpha = .55f * (1f - f)), u * (.12f + .05f * (it % 2)), q, style = Stroke(u * .03f)); drawCircle(Color.White.copy(alpha = .4f * (1f - f)), u * .03f, q - Offset(u * .04f, u * .04f)) }
        }
        3 -> { val ang = dollSwing(s, t); rotate(ang, p.at(8.75f, 3.15f)) { drawLine(Color(0xFFE9D6B8), p.at(8.3f, 3.15f), p.at(8.3f, 6.75f), u * .05f); drawLine(Color(0xFFE9D6B8), p.at(9.2f, 3.15f), p.at(9.2f, 6.75f), u * .05f); drawRoundRect(Color(0xFFB57B4A), p.at(8.05f, 6.7f), p.size(1.4f, .2f), CornerRadius(u * .08f)) } }
        else -> {}
    }
}

private fun DrawScope.curtains(p: DollPen, x0: Float, y0: Float, x1: Float, y1: Float, open: Boolean, t: Float, colour: Color) {
    val u = p.u; val w = (x1 - x0) / 2; val k = if (open) .3f else 1f; drawLine(Color(0xFF8A5634), p.at(x0 - .4f, y0 - .25f), p.at(x1 + .4f, y0 - .25f), u * .1f, StrokeCap.Round)
    for (side in 0..1) { val a = if (side == 0) x0 - .3f else x1 + .3f - w * k - .1f; val width = w * k + .1f
        val pth = Path().apply { val tl = p.at(a, y0 - .25f); moveTo(tl.x, tl.y); lineTo(tl.x + width * u, tl.y); val sway = sin(t * .9f + side) * u * .06f; quadraticTo(tl.x + width * u + sway, p.at(0f, (y0 + y1) / 2).y, tl.x + width * u * (if (side == 0) .85f else 1.1f), p.at(0f, y1 + .4f).y); lineTo(tl.x - (if (side == 0) 0f else -width * u * .1f), p.at(0f, y1 + .4f).y); close() }
        drawPath(pth, Brush.horizontalGradient(listOf(colour.warm(.2f), colour, colour.dim(.15f), colour.warm(.1f)), p.at(a, 0f).x, p.at(a + width, 0f).x)) }
}

private fun DrawScope.water(p: DollPen, x: Float, y0: Float, y1: Float, t: Float, k: Float) {
    val u = p.u; val a = sin(k.coerceIn(0f, 1f) * PI.toFloat()).coerceAtMost(.85f) + .15f
    drawLine(Color(0xFF9FDCF5).copy(alpha = .8f * a), p.at(x, y0), p.at(x + sin(t * 30f) * .02f, y1), u * .12f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .6f * a), p.at(x - .02f, y0), p.at(x - .02f, y1), u * .03f)
    for (i in 0..3) { val q = p.at(x + sin(t * 9f + i * 2f) * .2f, y1 - abs(sin(t * 11f + i)) * .2f); drawCircle(Color(0xFFBFEFFF).copy(alpha = .8f * a), u * .05f, q) }
}

private fun DrawScope.steam(p: DollPen, x: Float, y: Float, t: Float, k: Float) { for (i in 0..2) { val f = ((t * .6f + i / 3f) % 1f); drawCircle(Color.White.copy(alpha = .45f * (1f - f) * k), p.u * (.15f + .25f * f), p.at(x + sin(t * 2f + i * 2f) * .25f, y - f * 1.4f)) } }

private fun DrawScope.drawDollHorse(p: DollPen, x: Float, y: Float) {
    val u = p.u; val rocker = Path().apply { val a = p.at(x - 1.2f, y - .3f); moveTo(a.x, a.y); quadraticTo(p.at(x, y + .15f).x, p.at(x, y + .15f).y, p.at(x + 1.2f, y - .3f).x, p.at(x + 1.2f, y - .3f).y) }
    drawPath(rocker, Color(0xFFB57B4A), style = Stroke(u * .2f, cap = StrokeCap.Round))
    for (lx in listOf(-.6f, .6f)) drawLine(Color(0xFFE0485A), p.at(x + lx, y - .2f), p.at(x + lx * .6f, y - 1.0f), u * .16f, StrokeCap.Round)
    drawOval(Brush.verticalGradient(listOf(Color(0xFFFFF4E2), Color(0xFFE9D6B8))), p.at(x - .85f, y - 1.6f), p.size(1.7f, .75f))
    drawRoundRect(Color(0xFFFFF4E2), p.at(x + .45f, y - 2.4f), p.size(.42f, 1.0f), CornerRadius(u * .2f)); drawOval(Color(0xFFFFF4E2), p.at(x + .4f, y - 2.55f), p.size(.85f, .5f))
    drawCircle(Color(0xFF3F1B45), u * .05f, p.at(x + .82f, y - 2.35f)); drawRoundRect(Color(0xFFE0485A), p.at(x + .25f, y - 2.5f), p.size(.25f, .9f), CornerRadius(u * .1f)); drawLine(Color(0xFFE0485A), p.at(x - .85f, y - 1.3f), p.at(x - 1.2f, y - .9f), u * .14f, StrokeCap.Round)
    drawRoundRect(Color(0xFF4F86C6), p.at(x - .3f, y - 1.75f), p.size(.6f, .3f), CornerRadius(u * .08f))
}

internal fun DrawScope.drawDollNote(c: Offset, s: Float, colour: Color) { drawOval(colour, Offset(c.x - s * .4f, c.y), Size(s * .55f, s * .4f)); drawLine(colour, c + Offset(s * .12f, s * .15f), c + Offset(s * .12f, -s * .7f), s * .1f); drawLine(colour, c + Offset(s * .12f, -s * .7f), c + Offset(s * .45f, -s * .5f), s * .1f) }

internal fun DrawScope.drawRangeStarShape(c: Offset, r: Float, colour: Color) {
    if (r <= .2f) return; val pth = Path(); for (i in 0 until 10) { val a = (-90f + i * 36f) * PI.toFloat() / 180f; val d = if (i % 2 == 0) r else r * .5f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) pth.moveTo(q.x, q.y) else pth.lineTo(q.x, q.y) }; pth.close(); drawPath(pth, colour)
}
private fun DrawScope.drawRangeHeart(c: Offset, r: Float, colour: Color) { val pth = Path().apply { moveTo(c.x, c.y + r); cubicTo(c.x - r * 1.5f, c.y, c.x - r * .7f, c.y - r * 1.2f, c.x, c.y - r * .4f); cubicTo(c.x + r * .7f, c.y - r * 1.2f, c.x + r * 1.5f, c.y, c.x, c.y + r); close() }; drawPath(pth, colour) }

// ==================== THE FAMILY ====================

private class DollLook(val skin: Color, val hair: Color, val top: Color, val bottom: Color, val shoes: Color)
private val DollLooks = mapOf(
    DollHouse.GIRL to DollLook(Color(0xFFE8B48E), Color(0xFF4A2A1A), Color(0xFFFFC94A), Color(0xFFFFC94A), Color(0xFFE0485A)),
    DollHouse.BOY to DollLook(Color(0xFF9A6440), Color(0xFF1E1418), Color(0xFF3FA7E0), Color(0xFFE0485A), Color(0xFF3F1B45)),
    DollHouse.MUM to DollLook(Color(0xFFF3CBA8), Color(0xFFB2552E), Color(0xFF5AB87A), Color(0xFF3F7FC0), Color(0xFF5A3A2A)),
    DollHouse.GRANDPA to DollLook(Color(0xFFF0C2A0), Color(0xFFF2F2F2), Color(0xFFB0703A), Color(0xFF6A6A7A), Color(0xFF3A2A22)),
    DollHouse.BABY to DollLook(Color(0xFFFAD2B8), Color(0xFFE0A040), Color(0xFFFF9EB7), Color(0xFFFF9EB7), Color(0xFFFF9EB7))
)

/**
 * One of the family, feet at [feet], [h] pixels for a room unit. [held] lifts the arms and lets the legs dangle;
 * [wave] 0..1 waves one hand; [lean] tips the whole doll (degrees) as it is carried.
 */
internal fun DrawScope.drawDoll(kind: Int, feet: Offset, h: Float, pose: Int, t: Float, held: Boolean = false, wave: Float = 0f, flip: Boolean = false, lean: Float = 0f, blink: Boolean = false) {
    val look = DollLooks[kind] ?: return; val tall = DollHouse.height(kind) * h; val headR = tall * (if (kind == DollHouse.BABY) .27f else .2f); val ink = Color(0xFF3F1B45)
    val sleeping = pose == DollHouse.LIE
    val turn = when (pose) { DollHouse.LIE -> -90f; else -> lean }
    val pivot = if (pose == DollHouse.LIE) feet else feet - Offset(0f, tall * .5f)
    withTransform({ rotate(turn, pivot); if (flip) scale(-1f, 1f, feet) }) {
        val breath = 1f + .015f * sin(t * 2.2f + kind)
        val sitting = pose == DollHouse.SIT || pose == DollHouse.SWING || pose == DollHouse.SLIDE
        val hip = if (sitting) feet else feet - Offset(0f, tall * .3f)
        val neck = hip - Offset(0f, tall * .34f * breath); val head = neck - Offset(0f, headR * .9f)
        val bodyW = tall * (if (kind == DollHouse.MUM || kind == DollHouse.GRANDPA) .2f else .18f)
        // Shadow, legs, shoes.
        if (!held && pose == DollHouse.STAND) drawOval(Color.Black.copy(alpha = .16f), Offset(feet.x - bodyW * 1.2f, feet.y - tall * .03f), Size(bodyW * 2.4f, tall * .06f))
        val legW = bodyW * .42f
        if (sitting) { for (d in listOf(-1f, 1f)) { val k0 = hip + Offset(d * bodyW * .4f, -legW * .3f); val knee = k0 + Offset(bodyW * 1.1f, 0f); val foot = knee + Offset(bodyW * .1f, tall * .2f)
                drawLine(look.bottom.dim(.1f), k0, knee, legW, StrokeCap.Round); drawLine(look.skin.dim(.05f), knee, foot, legW * .8f, StrokeCap.Round); drawOval(look.shoes, Offset(foot.x - legW * .4f, foot.y - legW * .35f), Size(legW * 1.4f, legW * .8f)) } }
        else { val dangle = if (held) sin(t * 9f) * .12f else 0f
            for (d in listOf(-1f, 1f)) { val top = hip + Offset(d * bodyW * .4f, -legW * .3f); val foot = top + Offset(d * (if (held) bodyW * .25f else 0f) + dangle * d * tall, tall * .3f - legW * .2f)
                drawLine(if (kind == DollHouse.GIRL || kind == DollHouse.BABY) look.skin.dim(.05f) else look.bottom.dim(.08f), top, foot, legW, StrokeCap.Round); drawOval(look.shoes, Offset(foot.x - legW * .6f + d * legW * .15f, foot.y - legW * .3f), Size(legW * 1.25f, legW * .7f)) } }
        // Body: a dress for the girl and mum, a top for the rest.
        val dress = kind == DollHouse.GIRL || kind == DollHouse.MUM
        val body = Path().apply { moveTo(neck.x - bodyW * .55f, neck.y); lineTo(neck.x + bodyW * .55f, neck.y); lineTo(hip.x + bodyW * (if (dress) 1.05f else .7f), hip.y + (if (dress && !sitting) tall * .05f else 0f)); lineTo(hip.x - bodyW * (if (dress) 1.05f else .7f), hip.y + (if (dress && !sitting) tall * .05f else 0f)); close() }
        drawPath(body, Brush.horizontalGradient(listOf(look.top.warm(.25f), look.top, look.top.dim(.18f)), neck.x - bodyW, neck.x + bodyW))
        if (!dress && kind != DollHouse.BABY) drawRect(look.bottom, Offset(hip.x - bodyW * .7f, hip.y - tall * .05f), Size(bodyW * 1.4f, tall * .06f))
        if (kind == DollHouse.GRANDPA) for (k in 0..2) drawCircle(Color(0xFF7A4A22), bodyW * .07f, neck + Offset(0f, tall * (.08f + k * .08f)))
        if (kind == DollHouse.GIRL) drawCircle(Color.White, bodyW * .35f, neck + Offset(0f, bodyW * .1f))
        // Arms: down, up when held, one waving.
        val sh = neck + Offset(0f, tall * .05f); val armW = legW * .78f
        for (d in listOf(-1f, 1f)) { val waving = wave > 0f && d > 0
            val ang = when { held -> -135f * d; waving -> -150f + sin(wave * PI.toFloat() * 6f) * 25f; pose == DollHouse.BATH -> -100f * d + sin(t * 3f + d) * 10f; pose == DollHouse.SWING -> -160f * d; else -> 12f * d + sin(t * 1.5f + d) * 3f }
            val a = (ang + 90f) * PI.toFloat() / 180f; val len = tall * .26f; val hand = sh + Offset(d * bodyW * .55f, 0f) + Offset(cos(a) * len * (if (waving) 1f else d.coerceAtLeast(-1f)) * (if (waving) 1f else 1f), sin(a) * len).let { if (waving) Offset(sh.x + bodyW * .55f + cos((ang + 90f) * PI.toFloat() / 180f) * -len, sh.y + sin((ang + 90f) * PI.toFloat() / 180f) * len) else it }
            drawLine(look.top.dim(.08f), sh + Offset(d * bodyW * .5f, 0f), hand, armW, StrokeCap.Round); drawCircle(look.skin, armW * .62f, hand) }
        // Head, hair and face.
        drawCircle(look.skin.dim(.12f), headR * .35f, neck + Offset(0f, -headR * .05f))
        if (kind == DollHouse.GIRL) for (d in listOf(-1f, 1f)) { drawCircle(look.hair, headR * .38f, head + Offset(d * headR * 1.0f, headR * .1f)); drawCircle(Color(0xFFE0485A), headR * .12f, head + Offset(d * headR * .78f, -headR * .1f)) }
        if (kind == DollHouse.MUM) drawCircle(look.hair, headR * .45f, head + Offset(0f, -headR * 1.0f))
        drawCircle(SafeBrush.radialGradient(listOf(look.skin.warm(.3f), look.skin, look.skin.dim(.12f)), head - Offset(headR * .35f, headR * .4f), headR * 1.5f), headR, head)
        when (kind) {
            DollHouse.GIRL, DollHouse.MUM -> drawArc(look.hair, 180f, 180f, true, head - Offset(headR * 1.04f, headR * 1.08f), Size(headR * 2.08f, headR * 1.5f))
            DollHouse.BOY -> { drawArc(look.hair, 170f, 200f, true, head - Offset(headR * 1.04f, headR * 1.1f), Size(headR * 2.08f, headR * 1.3f)); for (k in 0..4) drawCircle(look.hair, headR * .25f, head + Offset((k - 2) * headR * .38f, -headR * .78f)) }
            DollHouse.GRANDPA -> { for (d in listOf(-1f, 1f)) drawCircle(look.hair, headR * .32f, head + Offset(d * headR * .88f, -headR * .15f)); drawRoundRect(Color(0xFFEDEDED), Offset(head.x - headR * .42f, head.y + headR * .25f), Size(headR * .84f, headR * .2f), CornerRadius(headR * .1f)) }
            else -> { drawCircle(look.hair, headR * .16f, head - Offset(0f, headR * .95f)); drawArc(Color.White, 180f, 180f, true, head - Offset(headR * 1.08f, headR * 1.1f), Size(headR * 2.16f, headR * 1.7f)); drawArc(look.top, 180f, 180f, false, head - Offset(headR * 1.08f, headR * 1.1f), Size(headR * 2.16f, headR * 1.7f), style = Stroke(headR * .14f)) }
        }
        val eyeY = head.y + headR * .08f; val eyeX = headR * .38f
        for (d in listOf(-1f, 1f)) { val e = Offset(head.x + d * eyeX, eyeY)
            if (sleeping || blink) drawArc(ink, 0f, 180f, false, e - Offset(headR * .14f, headR * .08f), Size(headR * .28f, headR * .16f), style = Stroke(headR * .07f, cap = StrokeCap.Round))
            else { drawOval(ink, Offset(e.x - headR * .1f, e.y - headR * .14f), Size(headR * .2f, headR * .28f)); drawCircle(Color.White, headR * .05f, e - Offset(headR * .03f, headR * .06f)) } }
        if (kind == DollHouse.GRANDPA) for (d in listOf(-1f, 1f)) drawCircle(Color(0xFF7A4A22), headR * .22f, Offset(head.x + d * eyeX, eyeY), style = Stroke(headR * .05f))
        for (d in listOf(-1f, 1f)) drawCircle(Color(0xFFFF8FA3).copy(alpha = .5f), headR * .14f, Offset(head.x + d * headR * .62f, eyeY + headR * .3f))
        if (held || wave > 0f) drawOval(ink, Offset(head.x - headR * .12f, eyeY + headR * .32f), Size(headR * .24f, headR * .2f))
        else if (!sleeping) drawArc(ink, 20f, 140f, false, Offset(head.x - headR * .22f, eyeY + headR * .12f), Size(headR * .44f, headR * .32f), style = Stroke(headR * .07f, cap = StrokeCap.Round))
    }
}

// ==================== TOYS AND THINGS ====================

/** A toy or thing standing with its foot at [foot]; [bounce] 0..1 plays its little trick. */
internal fun DrawScope.drawDollToy(kind: Int, foot: Offset, h: Float, t: Float, bounce: Float = 0f) {
    val hh = DollHouse.height(kind) * h; val ww = DollHouse.width(kind) * h; val c = foot - Offset(0f, hh / 2)
    drawOval(Color.Black.copy(alpha = .15f), Offset(foot.x - ww * .5f, foot.y - hh * .04f), Size(ww, hh * .08f))
    val jump = if (bounce > 0f) abs(sin(bounce * PI.toFloat() * 3f)) * (1f - bounce) * hh * .5f else 0f
    withTransform({ translate(0f, -jump) }) {
        when (kind) {
            DollHouse.TEDDY -> { val b = Color(0xFFC98A5A); drawCircle(b, hh * .3f, c + Offset(0f, hh * .18f)); for (d in listOf(-1f, 1f)) { drawCircle(b, hh * .13f, c + Offset(d * hh * .28f, -hh * .38f)); drawCircle(b, hh * .12f, c + Offset(d * hh * .3f, hh * .4f)) }; drawCircle(SafeBrush.radialGradient(listOf(b.warm(.3f), b, b.dim(.2f)), c - Offset(hh * .1f, hh * .3f), hh * .4f), hh * .27f, c - Offset(0f, hh * .2f)); drawOval(Color(0xFFF2D2AE), Offset(c.x - hh * .12f, c.y - hh * .16f), Size(hh * .24f, hh * .16f)); for (d in listOf(-1f, 1f)) drawCircle(Color(0xFF3F1B45), hh * .035f, c + Offset(d * hh * .1f, -hh * .26f)); drawCircle(Color(0xFF3F1B45), hh * .035f, c - Offset(0f, hh * .12f)); drawRoundRect(Color(0xFFE0485A), Offset(c.x - hh * .18f, c.y - hh * .02f), Size(hh * .36f, hh * .08f), CornerRadius(hh * .04f)) }
            DollHouse.BALL -> { val r = hh * .5f; drawCircle(Color(0xFFE0485A), r, c); clipRect(c.x - r, c.y - r, c.x + r, c.y + r) { rotate(t * 20f * (1f - bounce), c) { drawRect(Color.White, Offset(c.x - r, c.y - r * .25f), Size(r * 2, r * .5f)); drawRect(Color(0xFF3FA7E0), Offset(c.x - r * .25f, c.y - r), Size(r * .5f, r * 2)) } }; drawCircle(Color.White.copy(alpha = .4f), r * .25f, c - Offset(r * .35f, r * .4f)) }
            DollHouse.PLANT -> { drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFE38A5A), Color(0xFFB0552E)), c.x - ww * .35f, c.x + ww * .35f), Offset(c.x - ww * .35f, c.y + hh * .1f), Size(ww * .7f, hh * .4f), CornerRadius(hh * .05f)); for (k in 0..6) { val a = (-150f + k * 20f) * PI.toFloat() / 180f; drawLine(Color(0xFF4CA24A), c + Offset(0f, hh * .1f), c + Offset(cos(a) * hh * .45f, sin(a) * hh * .5f), hh * .09f, StrokeCap.Round) } }
            DollHouse.CAKE -> { drawOval(Color(0xFFE6EEF6), Offset(c.x - ww * .55f, foot.y - hh * .1f), Size(ww * 1.1f, hh * .18f)); drawRoundRect(Color(0xFFFFE6C8), Offset(c.x - ww * .45f, c.y - hh * .2f), Size(ww * .9f, hh * .7f), CornerRadius(hh * .1f)); drawRoundRect(Color(0xFFFF8FB0), Offset(c.x - ww * .47f, c.y - hh * .25f), Size(ww * .94f, hh * .3f), CornerRadius(hh * .12f)); for (k in 0..3) drawCircle(Color(0xFFFF8FB0), hh * .07f, Offset(c.x - ww * .35f + k * ww * .23f, c.y + hh * .05f)); drawLine(Color(0xFF7FD3F7), c - Offset(0f, hh * .25f), c - Offset(0f, hh * .5f), hh * .06f); val fl = .8f + .2f * sin(t * 12f); drawOval(Color(0xFFFFC94A), Offset(c.x - hh * .05f, c.y - hh * .65f * fl), Size(hh * .1f, hh * .16f)) }
            DollHouse.DUCKY -> { val y = Color(0xFFFFD84A); drawOval(y, Offset(c.x - ww * .5f, c.y), Size(ww, hh * .45f)); drawCircle(y, hh * .26f, c + Offset(ww * .15f, -hh * .12f)); drawOval(Color(0xFFFF8A2E), Offset(c.x + ww * .3f, c.y - hh * .15f), Size(hh * .26f, hh * .12f)); drawCircle(Color(0xFF3F1B45), hh * .04f, c + Offset(ww * .2f, -hh * .2f)) }
            DollHouse.BOOK -> { drawRoundRect(Color(0xFF4F86C6), Offset(c.x - ww * .45f, c.y - hh * .45f), Size(ww * .9f, hh * .9f), CornerRadius(hh * .05f)); drawRect(Color.White, Offset(c.x + ww * .33f, c.y - hh * .4f), Size(ww * .08f, hh * .8f)); drawRangeStarShape(c, hh * .2f, Color(0xFFFFE08A)) }
            DollHouse.APPLE -> { drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF8A8A), Color(0xFFE0303A), Color(0xFF9A1A22)), c - Offset(hh * .15f, hh * .2f), hh * .7f), hh * .42f, c + Offset(0f, hh * .05f)); drawLine(Color(0xFF6E4428), c - Offset(0f, hh * .3f), c - Offset(-hh * .05f, hh * .52f), hh * .06f); drawOval(Color(0xFF4CA24A), Offset(c.x + hh * .02f, c.y - hh * .52f), Size(hh * .25f, hh * .12f)) }
            DollHouse.VASE -> { drawOval(Brush.horizontalGradient(listOf(Color(0xFF9FD6EE), Color(0xFF4F86C6)), c.x - ww * .3f, c.x + ww * .3f), Offset(c.x - ww * .3f, c.y), Size(ww * .6f, hh * .5f)); for (k in 0..2) { val top = c + Offset((k - 1) * ww * .25f, -hh * .35f - (k % 2) * hh * .1f); drawLine(Color(0xFF3F8A3A), c + Offset(0f, hh * .05f), top, hh * .03f); for (q in 0..4) { val a = q * 1.2566f; drawCircle(TotRainbow[(k * 2) % TotRainbow.size], hh * .06f, top + Offset(cos(a), sin(a)) * hh * .06f) }; drawCircle(Color(0xFFFFE08A), hh * .04f, top) } }
            DollHouse.BLOCKS -> { val cols = listOf(Color(0xFFE0485A), Color(0xFF3FA7E0), Color(0xFFFFC94A)); val bs = hh * .5f; for ((i, o) in listOf(Offset(-bs * .55f, 0f), Offset(bs * .55f, 0f), Offset(0f, -bs)).withIndex()) { val tl = foot + o - Offset(bs / 2, bs); drawRoundRect(cols[i], tl, Size(bs, bs), CornerRadius(bs * .12f)); drawRoundRect(Color.White.copy(alpha = .3f), tl + Offset(bs * .15f, bs * .15f), Size(bs * .7f, bs * .7f), CornerRadius(bs * .1f), style = Stroke(bs * .06f)) } }
            DollHouse.GUITAR -> { val g = Color(0xFFE38A3A); drawLine(Color(0xFF6E4428), c + Offset(0f, hh * .1f), c - Offset(0f, hh * .5f), ww * .12f); drawCircle(g, ww * .38f, c + Offset(0f, hh * .28f)); drawCircle(g, ww * .3f, c + Offset(0f, hh * .02f)); drawCircle(Color(0xFF3F1B45), ww * .1f, c + Offset(0f, hh * .2f)); drawRoundRect(Color(0xFF6E4428), Offset(c.x - ww * .1f, c.y - hh * .55f), Size(ww * .2f, hh * .12f), CornerRadius(ww * .04f)) }
            DollHouse.TRAIN -> { drawRoundRect(Color(0xFFE0485A), Offset(c.x - ww * .5f, c.y - hh * .1f), Size(ww * .75f, hh * .5f), CornerRadius(hh * .08f)); drawRoundRect(Color(0xFF3FA7E0), Offset(c.x + ww * .1f, c.y - hh * .45f), Size(ww * .38f, hh * .85f), CornerRadius(hh * .08f)); drawRect(Color(0xFF3F1B45), Offset(c.x - ww * .4f, c.y - hh * .35f), Size(ww * .12f, hh * .3f)); for (wx in listOf(-.3f, .05f, .32f)) drawCircle(Color(0xFF3F1B45), hh * .14f, Offset(c.x + wx * ww, foot.y - hh * .14f)) }
            DollHouse.ROBOT -> { drawRoundRect(Color(0xFFB8C2CF), Offset(c.x - ww * .35f, c.y - hh * .05f), Size(ww * .7f, hh * .5f), CornerRadius(hh * .08f)); drawRoundRect(Color(0xFFD8DEE8), Offset(c.x - ww * .3f, c.y - hh * .48f), Size(ww * .6f, hh * .4f), CornerRadius(hh * .1f)); val blink = (sin(t * 3f) > .9f); for (d in listOf(-1f, 1f)) drawCircle(if (blink || bounce > 0f) Color(0xFFFFE08A) else Color(0xFF3FA7E0), hh * .06f, c + Offset(d * ww * .12f, -hh * .3f)); drawLine(Color(0xFF8A90A0), c - Offset(0f, hh * .48f), c - Offset(0f, hh * .6f), hh * .03f); drawCircle(Color(0xFFE0485A), hh * .05f, c - Offset(0f, hh * .62f)) }
            DollHouse.KITE -> { val k = Path().apply { moveTo(c.x, c.y - hh * .5f); lineTo(c.x + ww * .4f, c.y - hh * .1f); lineTo(c.x, c.y + hh * .3f); lineTo(c.x - ww * .4f, c.y - hh * .1f); close() }; drawPath(k, Color(0xFFFF7AA8)); drawLine(Color.White, c - Offset(0f, hh * .5f), c + Offset(0f, hh * .3f), hh * .02f); drawLine(Color.White, c + Offset(-ww * .4f, -hh * .1f), c + Offset(ww * .4f, -hh * .1f), hh * .02f); for (q in 0..2) drawCircle(TotRainbow[q * 2], hh * .04f, c + Offset(sin(t * 3f + q) * ww * .08f, hh * (.38f + q * .1f))) }
            DollHouse.DRUM -> { drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFF8A8A), Color(0xFFC0303A)), c.x - ww * .45f, c.x + ww * .45f), Offset(c.x - ww * .45f, c.y - hh * .25f), Size(ww * .9f, hh * .7f), CornerRadius(hh * .1f)); drawOval(Color(0xFFFFF4E2), Offset(c.x - ww * .45f, c.y - hh * .38f), Size(ww * .9f, hh * .25f)); for (k in 0..3) drawLine(Color(0xFFFFE08A), Offset(c.x - ww * .4f + k * ww * .27f, c.y - hh * .15f), Offset(c.x - ww * .27f + k * ww * .27f, c.y + hh * .4f), hh * .03f) }
            DollHouse.TEAPOT -> { drawCircle(Color.White, hh * .4f, c + Offset(0f, hh * .08f)); drawLine(Color.White, c + Offset(hh * .3f, hh * .05f), c + Offset(hh * .6f, -hh * .2f), hh * .1f, StrokeCap.Round); drawCircle(Color.White, hh * .16f, c - Offset(hh * .4f, -hh * .05f), style = Stroke(hh * .07f)); drawCircle(Color(0xFF4F86C6), hh * .07f, c - Offset(0f, hh * .34f)); for (k in 0..2) drawCircle(Color(0xFF7FB8E8), hh * .06f, c + Offset((k - 1) * hh * .2f, hh * .1f)) }
            else -> { drawPath(Path().apply { moveTo(c.x - ww * .5f, c.y + hh * .05f); lineTo(c.x + ww * .5f, c.y + hh * .05f); lineTo(c.x + ww * .35f, c.y + hh * .4f); lineTo(c.x - ww * .35f, c.y + hh * .4f); close() }, Color(0xFF8A5634)); drawLine(Color(0xFF6E4428), c + Offset(0f, hh * .05f), c - Offset(0f, hh * .5f), hh * .04f); drawPath(Path().apply { moveTo(c.x + hh * .03f, c.y - hh * .45f); lineTo(c.x + ww * .4f, c.y - hh * .02f); lineTo(c.x + hh * .03f, c.y - hh * .02f); close() }, Color.White) }
        }
    }
}
