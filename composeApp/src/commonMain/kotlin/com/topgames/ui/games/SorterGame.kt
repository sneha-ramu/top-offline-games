package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== SHAPES ====================

private val SorterColours = listOf(Color(0xFFF2484E), Color(0xFFFFC52E), Color(0xFF3A8EF0), Color(0xFF45C25A), Color(0xFF9B5CF0), Color(0xFFFF8A2A))

/** The outline of [shape] filling a box of half-size [r] round [c]. */
private fun sorterShape(shape: Int, c: Offset, r: Float) = Path().apply {
    fun poly(n: Int, start: Float, rr: Float = r, inner: Float = 0f) { val k = if (inner > 0f) n * 2 else n
        for (i in 0 until k) { val a = start + i * 2f * PI.toFloat() / k; val d = if (inner > 0f && i % 2 == 1) inner else rr; val p = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    when (shape) {
        0 -> addOval(Rect(c, r * .95f))
        1 -> addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(c, r * .84f), CornerRadius(r * .14f)))
        2 -> { moveTo(c.x, c.y - r * .95f); lineTo(c.x + r, c.y + r * .78f); lineTo(c.x - r, c.y + r * .78f); close() }
        3 -> poly(5, -PI.toFloat() / 2f, r, r * .45f)
        4 -> { moveTo(c.x, c.y + r * .9f); cubicTo(c.x - r * 1.25f, c.y + r * .05f, c.x - r * .75f, c.y - r * 1.05f, c.x, c.y - r * .4f); cubicTo(c.x + r * .75f, c.y - r * 1.05f, c.x + r * 1.25f, c.y + r * .05f, c.x, c.y + r * .9f); close() }
        5 -> poly(6, 0f, r * .96f)
        6 -> { addOval(Rect(c, r * .92f)); op(this, Path().apply { addOval(Rect(c + Offset(r * .42f, -r * .28f), r * .78f)) }, PathOperation.Difference) }
        7 -> { moveTo(c.x, c.y - r); lineTo(c.x + r * .72f, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r * .72f, c.y); close() }
        else -> { val a = r * .34f; moveTo(c.x - a, c.y - r * .9f); lineTo(c.x + a, c.y - r * .9f); lineTo(c.x + a, c.y - a); lineTo(c.x + r * .9f, c.y - a); lineTo(c.x + r * .9f, c.y + a); lineTo(c.x + a, c.y + a)
            lineTo(c.x + a, c.y + r * .9f); lineTo(c.x - a, c.y + r * .9f); lineTo(c.x - a, c.y + a); lineTo(c.x - r * .9f, c.y + a); lineTo(c.x - r * .9f, c.y - a); lineTo(c.x - a, c.y - a); close() }
    }
}

/** A chunky wooden block: thick sides, a bright top with a soft shine. [lift] raises it off the ground. */
private fun DrawScope.drawSorterBlock(b: SorterBlock, c: Offset, r: Float, lift: Float = 0f, alpha: Float = 1f) {
    val col = SorterColours[b.colour % SorterColours.size]; val depth = r * .26f
    drawPath(sorterShape(b.shape, c + Offset(r * (.08f + .12f * lift), depth + r * (.1f + .25f * lift)), r), Color.Black.copy(alpha = (.2f + .08f * lift) * alpha))
    for (k in 4 downTo 1) drawPath(sorterShape(b.shape, c + Offset(0f, depth * k / 4f), r), lerp(col, Color.Black, .32f).copy(alpha = alpha))
    val top = sorterShape(b.shape, c, r)
    drawPath(top, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .45f), col, lerp(col, Color.Black, .12f)), c - Offset(r * .35f, r * .4f), r * 1.6f), alpha = alpha)
    drawPath(top, Color.White.copy(alpha = .35f * alpha), style = Stroke(r * .06f))
    drawOval(Color.White.copy(alpha = .45f * alpha), c - Offset(r * .5f, r * .55f), Size(r * .42f, r * .22f))
}

/** A hole in the lid, the shape cut through to the dark inside. Coloured holes have a ring of their colour. */
private fun DrawScope.drawSorterHole(h: SorterBlock, c: Offset, r: Float, coloured: Boolean, glow: Float) {
    val p = sorterShape(h.shape, c, r * 1.04f)
    if (coloured) drawPath(sorterShape(h.shape, c, r * 1.04f), SorterColours[h.colour % SorterColours.size], style = Stroke(r * .26f, join = StrokeJoin.Round))
    else drawPath(p, Color(0xFFFFF4DE).copy(alpha = .5f), style = Stroke(r * .12f, join = StrokeJoin.Round))
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFF1A1020), Color(0xFF3A2A40)), c.y - r, c.y + r))
    drawPath(sorterShape(h.shape, c + Offset(0f, r * .12f), r * .9f), Color.Black.copy(alpha = .3f))
    if (glow > 0f) drawPath(p, Look.Honey.copy(alpha = glow), style = Stroke(r * .18f * glow + r * .06f, join = StrokeJoin.Round))
}

// ==================== LAYOUT ====================

private class SorterLay(val size: Size, val s: SorterState, val wide: Boolean) {
    val road = size.height * (if (wide) .64f else .5f)
    val truckW = min(size.width * (if (wide) .62f else .94f), (road - size.height * .06f) * 1.9f)
    val truckX = if (wide) size.width * .04f else (size.width - truckW) / 2f
    val wheelR = truckW * .085f
    val bodyBottom = road - wheelR * 1.1f
    val box = Rect(truckX + truckW * .03f, bodyBottom - truckW * .44f, truckX + truckW * .66f, bodyBottom - truckW * .06f)
    val rows = if (s.holes.size <= 3) 1 else 2
    val cols = (s.holes.size + rows - 1) / rows
    val hole = min(box.width / cols * .41f, box.height / rows * .39f)
    fun holeAt(i: Int): Offset { val r = i / cols; val inRow = if (r == rows - 1) s.holes.size - r * cols else cols; val k = i % cols
        return Offset(box.left + box.width * (k + .5f + (cols - inRow) / 2f) / cols, box.top + box.height * (.12f + .8f * (r + .5f) / rows)) }
    val mat = if (wide) Rect(truckX + truckW + size.width * .03f, size.height * .06f, size.width * .97f, size.height * .94f) else Rect(size.width * .03f, road + size.height * .06f, size.width * .97f, size.height * .97f)
    private val slotCols = if (wide) 2 else 3
    fun slot(i: Int): Offset { val rowsN = (s.blocks.size + slotCols - 1) / slotCols; val r = i / slotCols; val inRow = min(slotCols, s.blocks.size - r * slotCols); val k = i % slotCols
        return Offset(mat.left + mat.width * (k + .5f + (slotCols - inRow) / 2f) / slotCols, mat.top + mat.height * (r + .5f) / max(rowsN, 2).coerceAtLeast(if (wide) 3 else 2)) }
    fun blockR(b: SorterBlock) = hole * (if (b.big) 1f else .72f)
    fun holeR(h: SorterBlock) = hole * (if (h.big) 1f else .72f)
}

/** A block in flight: dropping into a hole, or tumbling back to the grass. */
private class SorterFlight(val block: Int, val from: Offset, val into: Boolean, var born: Long = 0L)

// ==================== TRUCK ====================

private fun DrawScope.drawSorterTruck(lay: SorterLay, dx: Float, spin: Float, dark: Boolean) {
    val x0 = lay.truckX + dx; val w = lay.truckW; val bb = lay.bodyBottom; val wr = lay.wheelR
    // The chassis and the cab.
    drawRoundRect(Color.Black.copy(alpha = .18f), Offset(x0 + w * .02f, lay.road - wr * .2f), Size(w * .96f, wr * .4f), CornerRadius(wr * .2f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5A6B88), Color(0xFF39465C)), bb - w * .05f, bb), Offset(x0, bb - w * .06f), Size(w * .98f, w * .07f), CornerRadius(w * .02f))
    val cab = Rect(x0 + w * .69f, bb - w * .38f, x0 + w * .98f, bb - w * .04f)
    drawPath(Path().apply { moveTo(cab.left, cab.bottom); lineTo(cab.left, cab.top + w * .02f); quadraticTo(cab.left, cab.top, cab.left + w * .03f, cab.top); lineTo(cab.left + cab.width * .62f, cab.top)
        quadraticTo(cab.right - w * .01f, cab.top + cab.height * .1f, cab.right, cab.top + cab.height * .5f); lineTo(cab.right, cab.bottom); close() },
        Brush.verticalGradient(listOf(Color(0xFFFF6A5A), Color(0xFFE0383E)), cab.top, cab.bottom))
    val win = Rect(cab.left + cab.width * .12f, cab.top + cab.height * .1f, cab.left + cab.width * .72f, cab.top + cab.height * .5f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFD6F2FF), Color(0xFF8ECDF2)), win.topLeft, win.bottomRight), win.topLeft, win.size, CornerRadius(w * .02f))
    clipRect(win.left, win.top, win.right, win.bottom) { drawTotAnimal(11, Offset(win.center.x, win.bottom + win.height * .05f), win.height * 1.3f, 0) }
    drawLine(Color.White.copy(alpha = .6f), Offset(win.left + win.width * .1f, win.bottom - win.height * .2f), Offset(win.left + win.width * .4f, win.top + win.height * .15f), w * .008f, StrokeCap.Round)
    drawRoundRect(Color(0xFFFFE07A), Offset(cab.right - w * .03f, cab.top + cab.height * .62f), Size(w * .03f, w * .04f), CornerRadius(w * .01f))
    drawRoundRect(Color(0xFFB02A30), Offset(cab.left + cab.width * .2f, cab.top + cab.height * .62f), Size(cab.width * .2f, w * .012f), CornerRadius(w * .006f))
    // The sorter box on the back: a wooden crate with a lid.
    val b = lay.box; val bx = b.translate(dx, 0f)
    drawRoundRect(Color(0xFFA0683F), Offset(bx.left - w * .01f, bx.bottom - w * .02f), Size(bx.width + w * .02f, w * .05f), CornerRadius(w * .01f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF6CC3F5), Color(0xFF3A93DA)), bx.top, bx.bottom), bx.topLeft, bx.size, CornerRadius(w * .03f))
    drawRoundRect(Color.White.copy(alpha = .25f), bx.topLeft + Offset(w * .012f, w * .01f), Size(bx.width - w * .024f, w * .02f), CornerRadius(w * .01f))
    drawRoundRect(Color(0xFF2A6FB0), bx.topLeft, bx.size, CornerRadius(w * .03f), style = Stroke(w * .008f))
    // A painted bevel along the foot, bolts at the corners and a long shine across the top.
    drawRoundRect(Color(0xFF2A78C0).copy(alpha = .55f), Offset(bx.left + w * .01f, bx.bottom - w * .035f), Size(bx.width - w * .02f, w * .025f), CornerRadius(w * .012f))
    for (c in listOf(Offset(bx.left + w * .025f, bx.top + w * .025f), Offset(bx.right - w * .025f, bx.top + w * .025f), Offset(bx.left + w * .025f, bx.bottom - w * .05f), Offset(bx.right - w * .025f, bx.bottom - w * .05f))) {
        drawCircle(Color(0xFF2A6FB0), w * .009f, c + Offset(0f, w * .002f)); drawCircle(Color(0xFFCFE8FA), w * .008f, c); drawCircle(Color.White, w * .003f, c - Offset(w * .002f, w * .002f)) }
    // Big chunky wheels.
    for (wx in listOf(.16f, .5f, .84f)) { val c = Offset(x0 + w * wx, lay.road - wr)
        drawCircle(Color(0xFF2A2530), wr, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE8ECF2), Color(0xFFA8B0BE)), c - Offset(wr * .2f, wr * .2f), wr * .7f), wr * .55f, c)
        rotate(spin, c) { for (k in 0 until 5) { val a = k * 72f * PI.toFloat() / 180f; drawCircle(Color(0xFF7A8494), wr * .09f, c + Offset(cos(a), sin(a)) * wr * .32f) } }
        drawCircle(Color.White.copy(alpha = .15f), wr * .9f, c - Offset(wr * .1f, wr * .1f), style = Stroke(wr * .08f)) }
}

/** A soft round glow; [com.topgames.ui.SafeBrush] keeps a zero-size one from crashing on Android. */
private fun DrawScope.sorterGlow(c: Offset, r: Float, colour: Color) {
    if (r < 1f || colour.alpha <= .005f) return
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(colour, colour.copy(alpha = colour.alpha * .35f), Color.Transparent), c, r), r, c)
}

/** A round tree: a trunk and a soft ball of leaves lit from the upper left. */
private fun DrawScope.drawSorterTree(foot: Offset, r: Float, dark: Boolean, sway: Float) {
    drawLine(if (dark) Color(0xFF4A3A3A) else Color(0xFF8A5A3A), foot, foot - Offset(0f, r * 1.1f), r * .22f, StrokeCap.Round)
    val c = foot - Offset(-sway, r * 1.45f)
    drawCircle(Color.Black.copy(alpha = .12f), r, c + Offset(r * .12f, r * .15f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(if (dark) listOf(Color(0xFF3E7A5A), Color(0xFF1E4A38)) else listOf(Color(0xFF9EE07A), Color(0xFF4AA84A)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(if (dark) listOf(Color(0xFF4A8A68), Color(0xFF2A5A44)) else listOf(Color(0xFFB4EC8A), Color(0xFF62B858)), c + Offset(r * .45f, r * .2f) - Offset(r * .2f, r * .2f), r), r * .62f, c + Offset(r * .45f, r * .2f))
}

/**
 * The park: sky with a turning sun (or the moon and twinkling stars), clouds drifting at two speeds, far and near hills
 * with round trees, a road with a kerb, flowery grass, and the play mat the blocks wait on.
 */
private fun DrawScope.drawSorterPark(lay: SorterLay, t: Float, dark: Boolean) {
    val w = size.width; val h = size.height; val road = lay.road; val m0 = min(w, h)
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF121840), Color(0xFF283070), Color(0xFF4A3F7A)) else listOf(Color(0xFF5FBDF2), Color(0xFF9ED8FA), Color(0xFFE6F6FF)), 0f, road), size = Size(w, road))
    // The sun sits clear of the mat; at night the moon does.
    val sunC = Offset(if (lay.mat.top < road) lay.truckX + lay.truckW * .9f else w * .84f, road * .17f); val sr = m0 * .055f
    if (!dark) { sorterGlow(sunC, sr * 3.2f, Color(0xFFFFF3B0).copy(alpha = .75f))
        rotate(t * 10f, sunC) { for (k in 0 until 12) { val a = k * PI.toFloat() / 6f; drawLine(Color(0xFFFFE07A).copy(alpha = .8f), sunC + Offset(cos(a), sin(a)) * sr * 1.3f, sunC + Offset(cos(a), sin(a)) * sr * (1.75f + .15f * sin(t * 2f + k)), sr * .16f, StrokeCap.Round) } }
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFBD0), Color(0xFFFFD84A), Color(0xFFFFB83A)), sunC - Offset(sr * .3f, sr * .3f), sr * 1.3f), sr, sunC) }
    else { for (i in 0 until 26) { val p = Offset(w * scatter(i, 91), road * .7f * scatter(i, 92)); val tw = .5f + .5f * sin(t * (1.2f + scatter(i, 93) * 1.5f) + i); drawCircle(Color(0xFFFFF6D8).copy(alpha = .35f + .6f * tw), m0 * (.003f + .003f * tw), p) }
        sorterGlow(sunC, sr * 2.8f, Color(0xFFFFF4D0).copy(alpha = .35f)); drawCircle(Color(0xFFFFF4D0), sr * .85f, sunC); drawCircle(Color(0xFFE8DDB8).copy(alpha = .6f), sr * .18f, sunC + Offset(-sr * .25f, sr * .1f)); drawCircle(Color(0xFFE8DDB8).copy(alpha = .5f), sr * .12f, sunC + Offset(sr * .3f, -sr * .25f)) }
    // Clouds: far ones small and slow, near ones bigger and a little quicker.
    for (i in 0 until 4) { val far = i < 2; val r = m0 * (if (far) .026f else .038f); val speed = if (far) .006f else .011f
        val x = ((scatter(i, 94) * 1.5f + t * speed) % 1.5f - .25f) * w; val y = road * (if (far) .14f + .1f * i else .3f + .1f * (i - 2))
        drawPuffCloud(Offset(x, y), r, Color.White.copy(alpha = if (dark) .16f else if (far) .75f else .95f)) }
    // Far hills, pale with distance, then the near hills with a row of round trees.
    // In a tall park the far hills rise higher, so they still peek out over the truck.
    val hillH = h * (if (lay.wide) .17f else .27f)
    drawPath(Path().apply { moveTo(0f, road); for (k in 0..24) lineTo(w * k / 24f, road - hillH * (1f + .3f * sin(k * .5f + 1.3f) + .12f * sin(k * 1.7f))); lineTo(w, road); close() }, Brush.verticalGradient(if (dark) listOf(Color(0xFF2E3E6A), Color(0xFF26405A)) else listOf(Color(0xFFB8E4C8), Color(0xFFA6DDB0)), road - hillH * 1.4f, road))
    val near = { x: Float -> road - h * (.085f + .035f * sin(x / w * 14f * .7f)) }
    drawPath(Path().apply { moveTo(0f, road); for (k in 0..40) lineTo(w * k / 40f, near(w * k / 40f)); lineTo(w, road); close() }, Brush.verticalGradient(if (dark) listOf(Color(0xFF2E6A50), Color(0xFF24503E)) else listOf(Color(0xFF9ADE74), Color(0xFF7CCB5E)), road - h * .13f, road))
    for (k in 0 until 7) { val x = w * (k + .3f + .4f * scatter(k, 95)) / 7f; drawSorterTree(Offset(x, near(x) + h * .012f), m0 * (.028f + .012f * scatter(k, 96)), dark, sin(t * 1.3f + k) * m0 * .002f) }
    // The road: a kerb, soft asphalt and a dashed line.
    drawRect(if (dark) Color(0xFFB8B4C8) else Color(0xFFF2EEE6), Offset(0f, road - h * .016f), Size(w, h * .008f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF7A7686), Color(0xFF5E5A6A)), road - h * .01f, road + h * .025f), Offset(0f, road - h * .01f), Size(w, h * .035f))
    for (k in 0 until 10) drawRoundRect(Color.White.copy(alpha = .75f), Offset(w * k / 10f + w * .02f, road + h * .005f), Size(w * .05f, h * .006f), CornerRadius(h * .003f))
    drawRect(if (dark) Color(0xFF9A96AA) else Color(0xFFE2DED4), Offset(0f, road + h * .025f), Size(w, h * .007f))
    // Grass with tufts and little flowers.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2E5A3E), Color(0xFF22462F)) else listOf(Color(0xFF86D468), Color(0xFF6CBE54)), road + h * .032f, h), Offset(0f, road + h * .032f), Size(w, h - road))
    for (i in 0 until 40) { val p = Offset(w * scatter(i, 97), road + h * .04f + (h - road) * scatter(i, 98)); if (lay.mat.contains(p)) continue
        if (i % 3 == 0 && !dark) { val col = listOf(Color.White, Color(0xFFFFD84A), Color(0xFFFF8AB8))[(i / 3) % 3]; for (k in 0 until 5) { val a = k * 2f * PI.toFloat() / 5f; drawCircle(col, m0 * .006f, p + Offset(cos(a), sin(a)) * m0 * .008f) }; drawCircle(Color(0xFFFFB23D), m0 * .005f, p) }
        else drawLine((if (dark) Color(0xFF3E7A50) else Color(0xFF4E9E40)).copy(alpha = .6f), p, p + Offset(m0 * .004f, -m0 * .016f), m0 * .004f, StrokeCap.Round) }
    // The mat the blocks wait on: soft felt with a stitched edge and a pattern of little stars.
    val m = lay.mat; val mr = CornerRadius(m0 * .045f)
    drawRoundRect(Color.Black.copy(alpha = .16f), m.topLeft + Offset(0f, h * .01f), m.size, mr)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF574872), Color(0xFF41345A)) else listOf(Color(0xFFFFF6E6), Color(0xFFFFE8C8)), m.top, m.bottom), m.topLeft, m.size, mr)
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(m, mr)) }) {
        val st = m0 * .09f; var row = 0; var y = m.top + st * .5f
        while (y < m.bottom) { var x = m.left + st * (if (row % 2 == 0) .5f else 1f); while (x < m.right) { sorterStarFlat(Offset(x, y), st * .1f, if (dark) Color(0x22FFFFFF) else Color(0x1AE08A3A)); x += st }; y += st * .8f; row++ }
    }
    drawRoundRect(if (dark) Color(0xFF7A66A0) else Color(0xFFFFC98A), m.topLeft + Offset(m0 * .018f, m0 * .018f), Size(m.size.width - m0 * .036f, m.size.height - m0 * .036f), CornerRadius(mr.x * .8f), style = Stroke(m0 * .006f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(m0 * .024f, m0 * .016f))))
    // A soft resting spot under each place on the mat.
    for (i in lay.s.blocks.indices) { val c = lay.slot(i); val r = lay.blockR(lay.s.blocks[i]); drawOval(Color.Black.copy(alpha = if (dark) .14f else .07f), Offset(c.x - r * .95f, c.y + r * .35f), Size(r * 1.9f, r * .7f)) }
}

/** A flat little five-point star, for patterns. */
private fun DrawScope.sorterStarFlat(c: Offset, r: Float, colour: Color) {
    drawPath(Path().apply { for (i in 0 until 10) { val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f; val d = if (i % 2 == 0) r else r * .45f; val p = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }, colour)
}

/** Puffs of smoke from the exhaust: a gentle one now and then while idling, a stream while driving. */
private fun DrawScope.drawSorterExhaust(lay: SorterLay, dx: Float, t: Float, driving: Boolean) {
    val pipe = Offset(lay.truckX + dx - lay.truckW * .01f, lay.bodyBottom - lay.truckW * .02f); val rate = if (driving) 3.2f else .7f; val n = if (driving) 6 else 3
    for (j in 0 until n) { val age = ((t * rate + j / n.toFloat()) % 1f); if (!driving && age > .7f) continue
        val r = lay.wheelR * (.18f + .45f * age); val p = pipe + Offset(-lay.truckW * (.04f + .12f * age) * (if (driving) 1.6f else 1f), -lay.wheelR * .9f * age)
        drawCircle(Color.White.copy(alpha = (if (driving) .6f else .45f) * (1f - age)), r, p) }
}

// ==================== SCREEN ====================

@Composable
internal fun SorterGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SorterBoard(game, state, store, endless) }
}

@Composable
private fun SorterBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SorterState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Sorter.won(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (Sorter.won(it)) Sorter.next(it, Random.nextInt(1, 1_000_000)) else it } ?: Sorter.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var frame by remember(session) { mutableLongStateOf(0L) }; val start = remember(session) { calmNanos() }
    var held by remember(session) { mutableIntStateOf(-1) }; var heldAt by remember(session) { mutableStateOf(Offset.Zero) }; var grab by remember(session) { mutableStateOf(Offset.Zero) }
    val flights = remember(session) { mutableStateListOf<SorterFlight>() }
    val drive = remember(session) { Animatable(0f) }; val arrive = remember(session) { Animatable(if (saved == null) 1f else 0f) }
    var hint by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var leaving by remember(session) { mutableStateOf(false) }
    val rng = remember(session) { Random(9) }
    // When each hole was last filled (frame time), for its flash and the little dip of the truck.
    val filledAt = remember(session) { LongArray(8) }; var dipAt by remember(session) { mutableLongStateOf(0L) }
    LaunchedEffect(session) { while (true) { val t = withFrameNanos { it }; frame = t; for (f in flights) if (f.born == 0L) f.born = t; flights.removeAll { it.born > 0 && t - it.born > 420_000_000L } } }
    LaunchedEffect(now.seed, now.done) { if (arrive.value > 0f) { store.playClip("tot_truck.wav", 2, .45f); arrive.animateTo(0f, tween(900, easing = FastOutSlowInEasing)) } }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }

    fun full(lay: SorterLay) {
        val s = now; hint = null; leaving = true
        shout(listOf("All in!", "Beep beep!", "Hooray!")[s.holes.size % 3]); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        sparks.totConfetti(lay.box.center, lay.hole * .5f, 3)
        scope.launch {
            delay(700); store.playClip("tot_truck.wav", 0, .8f); delay(250)
            drive.animateTo(1f, tween(1400, easing = androidx.compose.animation.core.CubicBezierEasing(.5f, 0f, .8f, 1f)))
            if (endless) { store.updateVaultBestScore(game, s.done + 1); if (now === s) { now = Sorter.next(s, Random.nextInt(1, 1_000_000)); drive.snapTo(0f); arrive.snapTo(1f); leaving = false } }
            else if (!finished) { finished = true; delay(200); store.recordVaultWin(game, s.holes.size * 10, "Truck full!", if (s.hints == 0) 3 else 2) }
        }
    }

    val current by rememberUpdatedState(now)
    // On a tall phone the park grows taller rather than leaving bare wallpaper above and below it.
    BoxWithConstraints(Modifier.fillMaxSize()) { val tall = ((minOf(maxWidth, 620.dp) - 24.dp) / (maxHeight - 205.dp).coerceAtLeast(1.dp)).coerceIn(.66f, .82f)
    GameTable(
        ratio = { wide -> if (wide) 1.7f else tall },
        top = { m, _ ->
            val got = Sorter.filled(now); val n = now.holes.size
            if (endless) GoalCard(m, "Endless  ·  Truck ${now.done + 1}", "$got of $n shapes in", got / n.toFloat(), "${now.done + if (Sorter.won(now)) 1 else 0}", "trucks")
            else GoalCard(m, "Level $level  ·  Fill the truck" + if (now.colours) " by colour" else "", "$got of $n shapes in", got / n.toFloat(), "$n", "holes")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !Sorter.won(now) && hint == null) {
                    if (hint == null) {
                        store.playTap()
                        hint = Sorter.hint(now)
                        if (!endless && hint != null) now = now.copy(hints = now.hints + 1)
                    }
                } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A toy truck with ${now.holes.size} holes: " + now.holes.joinToString { Sorter.describe(it, now.colours) } + ". Drag each block into its hole." }
                    .pointerInput(session, wide) {
                        var owner: PointerId? = null
                        try {
                            awaitPointerEventScope {
                                while (true) {
                                    val changes = awaitPointerEvent().changes
                                    val ch = if (owner == null) changes.firstOrNull { it.changedToDown() }
                                             else changes.firstOrNull { it.id == owner }
                                    if (ch == null || ch.isConsumed) {
                                        owner = null
                                        held = -1
                                        continue
                                    }
                                    val s = current; val lay = SorterLay(Size(size.width.toFloat(), size.height.toFloat()), s, wide)
                                    if (ch.changedToDown()) {
                                        if (leaving || held >= 0) continue
                                        var best = -1; var bd = Float.MAX_VALUE
                                        for (i in s.blocks.indices) { if (s.inHole[i] >= 0 || flights.any { it.block == i }) continue; val d = (ch.position - lay.slot(i)).getDistance() / max(lay.blockR(s.blocks[i]) * 1.5f, lay.hole * .9f); if (d < 1f && d < bd) { bd = d; best = i } }
                                        if (best >= 0) { owner = ch.id; held = best; grab = lay.slot(best) - ch.position; heldAt = ch.position; store.playClip("tot_lift.wav", rng.nextInt(-1, 3), .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (hint?.first != best) hint = null }
                                        ch.consume()
                                    } else if (ch.pressed && held >= 0) { heldAt = ch.position; ch.consume() }
                                    else if (!ch.pressed && held >= 0) {
                                        val i = held; owner = null; held = -1; val c = ch.position + grab
                                        // The hole it is let go over decides, as with the real toy: in it goes, or back it hops.
                                        val near = s.holes.indices.filter { !s.inHole.contains(it) }.minByOrNull { (lay.holeAt(it) - c).getDistance() }
                                        val close = near != null && (lay.holeAt(near) - c).getDistance() < lay.hole * 1.25f
                                        val target = if (close) near!! else -1
                                        if (target >= 0 && Sorter.fits(s, i, target)) {
                                            now = Sorter.put(s, i, target) ?: s; flights += SorterFlight(i, c, true); hint = null
                                            scope.launch { delay(230); store.playClip("tot_plonk_${rng.nextInt(1, 4)}.wav", Sorter.filled(now) - 1, .85f); sparks.burst(lay.holeAt(target), SorterColours[s.blocks[i].colour % 6], lay.hole * .4f, 9, .8f); if (target < filledAt.size) filledAt[target] = frame; dipAt = frame }
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (Sorter.won(now)) full(lay)
                                        } else {
                                            flights += SorterFlight(i, c, false)
                                            store.playClip(if (target >= 0) "tot_boing.wav" else "tot_pat.wav", 0, .7f)
                                        }
                                        ch.consume()
                                    }
                                }
                            }
                        } finally {
                            held = -1
                        }
                    }
            ) {
                val tn = frame; val t = (tn - start).coerceAtLeast(0L) / 1e9f; val s = now; val lay = SorterLay(size, s, wide); val dark = Look.dark
                // The whole park sits in a rounded frame, like a toy box lid.
                val frameR = CornerRadius(min(size.width, size.height) * .05f)
                clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), frameR)) }) {
                drawSorterPark(lay, t, dark)
                val dx = drive.value * (size.width - lay.truckX + lay.truckW * .1f) - arrive.value * (lay.truckX + lay.truckW * 1.1f)
                val spin = dx / lay.wheelR * 180f / PI.toFloat(); val moving = drive.value > 0f || arrive.value > 0f
                // The engine idles: the truck rocks very gently; on the move it bumps along. A filled hole makes it dip.
                val dip = if (dipAt == 0L) 0f else ((tn - dipAt) / 4e8f).let { if (it in 0f..1f) sin(it * PI.toFloat()) * (1f - it) else 0f }
                val bump = (if (moving) sin(t * 30f) * lay.wheelR * .03f else sin(t * 9f) * lay.wheelR * .012f) + dip * lay.wheelR * .12f
                drawSorterExhaust(lay, dx, t, moving)
                translate(0f, bump) { drawSorterTruck(lay, dx, spin, dark) }
                // The holes, and the blocks already in them.
                val pulse = .5f + .5f * sin(t * 5f)
                val hintHole = hint?.let { Sorter.homeOf(s.copy(inHole = s.inHole.toMutableList().also { l -> l[it.first] = -1 }), it.first) } ?: -1
                // While a block is carried, the hole it would drop into (any hole, right or wrong) gets a soft outline.
                val over = if (held < 0) -1 else (heldAt + grab).let { c -> s.holes.indices.filter { !s.inHole.contains(it) }.minByOrNull { (lay.holeAt(it) - c).getDistance() }?.takeIf { (lay.holeAt(it) - c).getDistance() < lay.hole * 1.25f } ?: -1 }
                for (h in s.holes.indices) { val c = lay.holeAt(h) + Offset(dx, bump); drawSorterHole(s.holes[h], c, lay.holeR(s.holes[h]), s.colours, if (h == hintHole) pulse else 0f)
                    if (h == over) drawPath(sorterShape(s.holes[h].shape, c, lay.holeR(s.holes[h]) * 1.2f), Color.White.copy(alpha = .55f + .25f * pulse), style = Stroke(lay.hole * .07f, join = StrokeJoin.Round))
                    val b = s.inHole.indexOf(h); if (b >= 0 && flights.none { it.block == b }) drawSorterBlock(s.blocks[b], c + Offset(0f, lay.hole * .08f), lay.blockR(s.blocks[b]) * .94f)
                    // A flash and a ring of light as a block drops home.
                    val fk = if (h < filledAt.size && filledAt[h] != 0L) (tn - filledAt[h]) / 5e8f else 9f
                    if (fk in 0f..1f) { sorterGlow(c, lay.hole * (1.3f + .5f * fk), Color(0xFFFFF4B0).copy(alpha = .65f * (1f - fk)))
                        drawPath(sorterShape(s.holes[h].shape, c, lay.holeR(s.holes[h]) * (1.05f + .5f * fk)), Color.White.copy(alpha = .9f * (1f - fk)), style = Stroke(lay.hole * .08f * (1f - fk) + 1f, join = StrokeJoin.Round)) } }
                // Blocks waiting on the mat.
                for (i in s.blocks.indices) { if (s.inHole[i] >= 0 || i == held || flights.any { it.block == i }) continue
                    val c = lay.slot(i) + Offset(0f, -arrive.value * 0f); val r = lay.blockR(s.blocks[i]); drawSorterBlock(s.blocks[i], c, r)
                    if (hint?.first == i) drawPath(sorterShape(s.blocks[i].shape, c, r * 1.12f), Look.Honey.copy(alpha = .5f + .5f * pulse), style = Stroke(r * .12f)) }
                // Blocks in flight.
                for (f in flights) { val k = if (f.born == 0L) 0f else ((tn - f.born) / 4.2e8f).coerceIn(0f, 1f); val b = s.blocks[f.block]; val r = lay.blockR(b)
                    if (f.into) { val to = lay.holeAt(s.inHole[f.block].coerceAtLeast(0)) + Offset(dx, lay.hole * .08f); val e = calmEase(k, 0f, .55f)
                        drawSorterBlock(b, f.from + (to - f.from) * e - Offset(0f, sin(e * PI.toFloat()) * lay.hole * .3f), r * (1.08f - .14f * e), 1f - e) }
                    else { val back = 1f - k; val e = 1f + 2.2f * (k - 1f) * (k - 1f) * (k - 1f) + 1.2f * (k - 1f) * (k - 1f)
                        drawSorterBlock(b, f.from + (lay.slot(f.block) - f.from) * e - Offset(0f, sin(k * PI.toFloat()) * lay.hole * .5f), r, back * .5f) } }
                // The block in the hand.
                if (held >= 0) { val c = heldAt + grab; val r = lay.blockR(s.blocks[held])
                    sorterGlow(c, r * 1.9f, Color.White.copy(alpha = .35f))
                    drawSorterBlock(s.blocks[held], c, r * 1.1f, 1f) }
                // Show me: a finger moves from the block to its hole.
                hint?.let { (b, _) -> if (held < 0 && b in s.blocks.indices && s.inHole[b] < 0 && hintHole >= 0) { val k = (t % 2f) / 2f; val e = calmEase(k, .15f, .75f); val from = lay.slot(b); val to = lay.holeAt(hintHole) + Offset(dx, 0f)
                    drawFinger(from + (to - from) * e + Offset(0f, lay.hole * .3f), lay.hole * .9f, 1f - calmEase(k, .85f, 1f), e > 0f && e < 1f) } }
                }
                drawRoundRect(Color.White.copy(alpha = if (dark) .18f else .6f), Offset.Zero, size, frameR, style = Stroke(min(size.width, size.height) * .008f))
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint?.second, false) { hint = null }
        }
    }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = Sorter.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); grown = false; hint = null }, onClose = { grown = false })
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.sorterDemo(s: SorterState, t: Float, held: Int = -1, at: Offset = Offset.Zero, drive: Float = 0f) {
    val lay = SorterLay(size, s, false); drawSorterPark(lay, t, false)
    val dx = drive * size.width; drawSorterTruck(lay, dx, dx / lay.wheelR * 57f, false)
    for (h in s.holes.indices) { drawSorterHole(s.holes[h], lay.holeAt(h) + Offset(dx, 0f), lay.holeR(s.holes[h]), s.colours, 0f); val b = s.inHole.indexOf(h); if (b >= 0) drawSorterBlock(s.blocks[b], lay.holeAt(h) + Offset(dx, lay.hole * .08f), lay.blockR(s.blocks[b]) * .94f) }
    for (i in s.blocks.indices) if (s.inHole[i] < 0 && i != held) drawSorterBlock(s.blocks[i], lay.slot(i), lay.blockR(s.blocks[i]))
    if (held >= 0) drawSorterBlock(s.blocks[held], at, lay.blockR(s.blocks[held]) * 1.1f, 1f)
}

private val SorterDemoState = SorterState(1, holes = listOf(SorterBlock(0, 0), SorterBlock(3, 1), SorterBlock(2, 2)), blocks = listOf(SorterBlock(2, 2), SorterBlock(0, 0), SorterBlock(3, 1)), inHole = listOf(-1, -1, -1))

internal val SorterCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height) * .9f; val o = Offset((size.width - s) / 2f, (size.height - s) / 2f)
    clipRect(o.x, o.y, o.x + s, o.y + s) { translate(o.x, o.y) { val keep = drawContext.size; drawContext.size = Size(s, s)
        sorterDemo(SorterDemoState.copy(inHole = listOf(2, 0, -1)), .5f, 2, Offset(s * .62f, s * .62f)); drawContext.size = keep } }
}

internal val SorterGuide = arcadeGuide(
    GuidePage("Drag a block", "Pick up a block and drag it to the hole with the same shape.", 3f) { t, _ ->
        val lay = SorterLay(size, SorterDemoState, false); val e = calmEase(t, .3f, 2f); val from = lay.slot(1); val to = lay.holeAt(0); val c = from + (to - from) * e
        if (t < 2.1f) { sorterDemo(SorterDemoState, t, 1, c); drawFinger(c + Offset(0f, lay.hole * .4f), lay.hole, 1f, true) } else sorterDemo(SorterDemoState.copy(inHole = listOf(-1, 0, -1)), t)
    },
    GuidePage("Wrong hole? Try again", "If a block does not fit, it hops back to the grass. Nothing is lost.", 3f) { t, _ ->
        val lay = SorterLay(size, SorterDemoState, false); val k = (t % 3f) / 3f; val out = calmEase(k, .1f, .45f) - calmEase(k, .55f, .85f)
        val c = lay.slot(0) + (lay.holeAt(1) - lay.slot(0)) * out; sorterDemo(SorterDemoState, t, 0, c - Offset(0f, sin(out * PI.toFloat()) * lay.hole * .3f))
    },
    GuidePage("Off goes the truck", "Fill every hole and the truck honks and drives away. Another one comes along.", 3f) { t, _ ->
        sorterDemo(SorterDemoState.copy(inHole = listOf(2, 0, 1)), t, drive = calmEase(t, .8f, 2.6f).let { it * it })
    },
    GuidePage("Colours and sizes", "Later trucks want the right colour or size too. Grown-ups hold the lock for Endless.", 3f) { t, _ ->
        val s = SorterState(1, holes = listOf(SorterBlock(0, 0), SorterBlock(0, 2), SorterBlock(1, 3), SorterBlock(1, 1)), blocks = listOf(SorterBlock(0, 2), SorterBlock(1, 1), SorterBlock(0, 0), SorterBlock(1, 3)), inHole = listOf(1, -1, -1, -1), colours = true)
        sorterDemo(s, t)
    }
)
