package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFlorist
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
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Garden Bloom: swap flowers, seeds and watering cans to line up three. Every level won brings back one part of an
// overgrown garden: the lawn, the path, the beds, the bench, the pond, the fountain, the gazebo, the lanterns.

/** How much of the gardens has been brought back, kept between levels. */
@Serializable
data class GardenKeep(val restored: Int = 0, val shown: Int = 0)

internal object GardenParts {
    const val PER = 8
    val Names = listOf("lawn", "path", "flower beds", "bench", "pond", "fountain", "gazebo", "lanterns")
    val Back = listOf("The lawn is green again!", "The path is clear!", "The flower beds bloom!", "A bench to rest on!", "The pond sparkles!", "The fountain flows!", "The gazebo stands tall!", "The lanterns glow!")
    val Gardens = listOf("Cottage Garden", "Rose Terrace", "Lily Meadow")
    fun garden(restored: Int) = restored / PER
    fun name(g: Int) = Gardens[g % Gardens.size] + if (g >= Gardens.size) " ${g / Gardens.size + 1}" else ""
}

private val GardenColours = listOf(Color(0xFFE8434F), Color(0xFFFFC21F), Color(0xFF3E8FE0), Color(0xFF4CB04A), Color(0xFF9B5CF0), Color(0xFFFF8A2A))

// ==================== THE PIECES ====================

private fun DrawScope.gardenShadow(c: Offset, s: Float) = drawOval(Color.Black.copy(alpha = .16f), Offset(c.x - s * .34f, c.y + s * .3f), Size(s * .68f, s * .14f))

internal fun DrawScope.drawGardenTile(kind: Int, c: Offset, s: Float) {
    val ink = Color(0xFF3A1F2A).copy(alpha = .55f); val edge = s * .025f
    gardenShadow(c, s)
    when (kind) {
        0 -> { // A tulip: three rounded petals on a short stem with two leaves.
            drawLine(Color(0xFF3F8A3A), c + Offset(0f, s * .05f), c + Offset(0f, s * .36f), s * .07f, StrokeCap.Round)
            for (d in listOf(-1f, 1f)) { val leaf = Path().apply { moveTo(c.x, c.y + s * .36f); quadraticTo(c.x + d * s * .34f, c.y + s * .3f, c.x + d * s * .3f, c.y + s * .02f); quadraticTo(c.x + d * s * .12f, c.y + s * .2f, c.x, c.y + s * .36f); close() }; drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF8ED46A), Color(0xFF3F8A3A)), c, c + Offset(d * s * .3f, 0f))) }
            val cup = Path().apply { moveTo(c.x - s * .3f, c.y - s * .26f); quadraticTo(c.x - s * .32f, c.y + s * .12f, c.x, c.y + s * .14f); quadraticTo(c.x + s * .32f, c.y + s * .12f, c.x + s * .3f, c.y - s * .26f); lineTo(c.x + s * .16f, c.y - s * .1f); lineTo(c.x, c.y - s * .36f); lineTo(c.x - s * .16f, c.y - s * .1f); close() }
            drawPath(cup, Brush.linearGradient(listOf(Color(0xFFFF8A8A), Color(0xFFE8434F), Color(0xFFA81E33)), c - Offset(s * .3f, s * .3f), c + Offset(s * .3f, s * .15f))); drawPath(cup, ink, style = Stroke(edge, join = StrokeJoin.Round))
            drawLine(Color(0xFFB0233A).copy(alpha = .6f), c + Offset(0f, s * .1f), c + Offset(0f, -s * .3f), edge * 1.2f)
            drawOval(Color.White.copy(alpha = .55f), Offset(c.x - s * .22f, c.y - s * .2f), Size(s * .1f, s * .2f))
        }
        1 -> { // A sunflower: a ring of petals round a seeded middle.
            for (k in 0 until 12) rotate(k * 30f, c) { drawOval(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB400)), c.y - s * .46f, c.y - s * .12f), Offset(c.x - s * .08f, c.y - s * .46f), Size(s * .16f, s * .34f)) }
            for (k in 0 until 12) rotate(k * 30f + 15f, c) { drawOval(Color(0xFFF29E00), Offset(c.x - s * .06f, c.y - s * .4f), Size(s * .12f, s * .26f)) }
            drawCircle(SafeBrushG(listOf(Color(0xFF9A5A2A), Color(0xFF5A3014)), c - Offset(s * .05f, s * .05f), s * .22f), s * .19f, c)
            for (k in 0 until 9) { val a = k * 2.4f; val r = s * .13f * kotlin.math.sqrt((k + 1) / 9f); drawCircle(Color(0xFF3A1E0A), s * .018f, c + Offset(cos(a), sin(a)) * r) }
            drawCircle(Color.White.copy(alpha = .3f), s * .06f, c - Offset(s * .07f, s * .08f))
        }
        2 -> { // A watering can.
            val body = Rect(c.x - s * .26f, c.y - s * .16f, c.x + s * .16f, c.y + s * .3f)
            drawLine(Color(0xFF2F6FB8), c + Offset(s * .12f, s * .1f), c + Offset(s * .42f, -s * .22f), s * .08f, StrokeCap.Round)
            drawOval(Color(0xFF2F6FB8), Offset(c.x + s * .34f, c.y - s * .32f), Size(s * .16f, s * .16f))
            for (k in 0..2) drawCircle(Color(0xFFBFE6FF), s * .014f, c + Offset(s * .4f + k * s * .025f, -s * .25f + k * s * .015f))
            drawArc(Color(0xFF2F6FB8), 180f, 180f, false, Offset(c.x - s * .2f, c.y - s * .4f), Size(s * .3f, s * .42f), style = Stroke(s * .06f, cap = StrokeCap.Round))
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8CCBFF), Color(0xFF3E8FE0), Color(0xFF1F5FA8)), body.left, body.right), body.topLeft, body.size, CornerRadius(s * .08f))
            drawRoundRect(ink, body.topLeft, body.size, CornerRadius(s * .08f), style = Stroke(edge))
            drawRoundRect(Color(0xFF1F5FA8), Offset(body.left - s * .02f, body.top - s * .02f), Size(body.width + s * .04f, s * .06f), CornerRadius(s * .03f))
            drawLine(Color.White.copy(alpha = .55f), Offset(body.left + s * .07f, body.top + s * .08f), Offset(body.left + s * .07f, body.bottom - s * .08f), s * .05f, StrokeCap.Round)
            drawCircle(Color(0xFFFFD84A), s * .05f, Offset(body.center.x, body.center.y + s * .02f))
        }
        3 -> { // A young sprout: two plump leaves.
            drawLine(Color(0xFF2F7A2E), c + Offset(0f, s * .34f), c + Offset(0f, -s * .02f), s * .08f, StrokeCap.Round)
            drawOval(Color(0xFF6E4428), Offset(c.x - s * .2f, c.y + s * .28f), Size(s * .4f, s * .12f))
            for (d in listOf(-1f, 1f)) { val leaf = Path().apply { moveTo(c.x, c.y); cubicTo(c.x + d * s * .05f, c.y - s * .42f, c.x + d * s * .46f, c.y - s * .4f, c.x + d * s * .44f, c.y - s * .1f); cubicTo(c.x + d * s * .4f, c.y + s * .08f, c.x + d * s * .12f, c.y + s * .08f, c.x, c.y); close() }
                drawPath(leaf, Brush.linearGradient(listOf(Color(0xFFB4EA78), Color(0xFF4CB04A), Color(0xFF2F7A2E)), c + Offset(d * s * .1f, -s * .4f), c + Offset(d * s * .4f, s * .05f))); drawPath(leaf, ink, style = Stroke(edge, join = StrokeJoin.Round))
                drawLine(Color(0xFF2F7A2E).copy(alpha = .6f), c, c + Offset(d * s * .3f, -s * .2f), edge) }
            drawOval(Color.White.copy(alpha = .45f), Offset(c.x - s * .3f, c.y - s * .3f), Size(s * .12f, s * .07f))
        }
        4 -> { // A pansy: five round petals and a smiling dark face.
            for ((k, a) in listOf(-125f, -55f, 165f, 15f, 90f).withIndex()) { val r = a * PI.toFloat() / 180f; val pc = c + Offset(cos(r), sin(r)) * s * .2f
                drawCircle(SafeBrushG(listOf(if (k < 2) Color(0xFFD2B4FF) else Color(0xFFB07CFF), Color(0xFF7A3FD6)), pc - Offset(s * .05f, s * .05f), s * .26f), s * .2f, pc) }
            drawCircle(Color(0xFF3A1A5A), s * .14f, c + Offset(0f, s * .03f)); for (k in 0..4) { val a = (k * 72f - 90f) * PI.toFloat() / 180f; drawLine(Color(0xFF3A1A5A), c, c + Offset(cos(a), sin(a)) * s * .22f, s * .02f) }
            drawCircle(Color(0xFFFFD84A), s * .06f, c + Offset(0f, s * .02f)); drawCircle(Color.White.copy(alpha = .5f), s * .05f, c + Offset(-s * .18f, -s * .22f))
        }
        5 -> { // A carrot pulled fresh, with its leafy top.
            for (k in -1..1) rotate(k * 22f, c + Offset(0f, -s * .2f)) { drawOval(Color(0xFF4CB04A), Offset(c.x - s * .06f, c.y - s * .46f), Size(s * .12f, s * .3f)) }
            val root = Path().apply { moveTo(c.x - s * .22f, c.y - s * .18f); quadraticTo(c.x, c.y - s * .28f, c.x + s * .22f, c.y - s * .18f); quadraticTo(c.x + s * .12f, c.y + s * .2f, c.x + s * .02f, c.y + s * .42f); quadraticTo(c.x - s * .02f, c.y + s * .44f, c.x - s * .04f, c.y + s * .4f); quadraticTo(c.x - s * .14f, c.y + s * .2f, c.x - s * .22f, c.y - s * .18f); close() }
            drawPath(root, Brush.horizontalGradient(listOf(Color(0xFFFFB066), Color(0xFFFF8A2A), Color(0xFFD45A10)), c.x - s * .22f, c.x + s * .22f)); drawPath(root, ink, style = Stroke(edge, join = StrokeJoin.Round))
            for (k in 0..3) drawLine(Color(0xFFB8480A).copy(alpha = .6f), c + Offset(-s * .12f + k * s * .02f, -s * .06f + k * s * .1f), c + Offset(-s * .02f + k * s * .02f, -s * .04f + k * s * .1f), edge * 1.3f, StrokeCap.Round)
            drawOval(Color.White.copy(alpha = .45f), Offset(c.x - s * .14f, c.y - s * .14f), Size(s * .07f, s * .2f))
        }
        else -> { // The bloom: a rainbow blossom.
            for (k in 0 until 6) { val a = k * PI.toFloat() / 3; val pc = c + Offset(cos(a), sin(a)) * s * .22f; drawCircle(SafeBrushG(listOf(Color.White, GardenColours[k]), pc - Offset(s * .04f, s * .04f), s * .2f), s * .17f, pc) }
            drawCircle(SafeBrushG(listOf(Color.White, Color(0xFFFFF3B8), Color(0xFFFFC21F)), c - Offset(s * .04f, s * .04f), s * .2f), s * .16f, c)
            drawCircle(Color.White.copy(alpha = .8f), s * .05f, c - Offset(s * .05f, s * .05f))
        }
    }
}

private fun SafeBrushG(cols: List<Color>, at: Offset, r: Float) = com.topgames.ui.SafeBrush.radialGradient(cols, at, r)

private fun DrawScope.drawGardenPower(power: Int, c: Offset, s: Float, t: Float) {
    val glow = .6f + .4f * sin(t * 4f)
    when (power) {
        BloomSwap.ROW, BloomSwap.COL -> rotate(if (power == BloomSwap.COL) 90f else 0f, c) {
            for (d in listOf(-1f, 1f)) { val tip = c + Offset(d * s * .48f, 0f); val arrow = Path().apply { moveTo(tip.x, tip.y); lineTo(tip.x - d * s * .16f, tip.y - s * .12f); lineTo(tip.x - d * s * .16f, tip.y + s * .12f); close() }
                drawPath(arrow, Color(0xFF2F6B2A), style = Stroke(s * .06f, join = StrokeJoin.Round)); drawPath(arrow, Color.White.copy(alpha = glow)) }
            drawLine(Color.White.copy(alpha = .55f * glow), c - Offset(s * .32f, 0f), c + Offset(s * .32f, 0f), s * .05f, StrokeCap.Round)
        }
        BloomSwap.BURST -> { drawCircle(Color(0xFFFFF3B8).copy(alpha = .5f * glow), s * .5f, c, style = Stroke(s * .06f)); for (k in 0 until 5) { val a = t * 2f + k * 1.2566f; drawCircle(Color(0xFF8A5A2A), s * .045f, c + Offset(cos(a), sin(a)) * s * .44f); drawCircle(Color(0xFFFFE08A), s * .02f, c + Offset(cos(a), sin(a)) * s * .44f) } }
    }
}

private fun DrawScope.drawGardenGround(r: Rect, odd: Boolean, under: Int, dark: Boolean) {
    val base = if (odd) Color(0xFF8BCB6A) else Color(0xFF7DBE5E)
    drawRect(base.dim(if (dark) .35f else 0f), r.topLeft, r.size)
    val rr = Random((r.left * 7 + r.top * 13).toInt()); repeat(4) { val p = r.topLeft + Offset(r.width * rr.nextFloat(), r.height * (.2f + .7f * rr.nextFloat())); drawLine(Color(0xFF4F9A3E).copy(alpha = .45f), p, p + Offset(r.width * .02f, -r.height * .1f), r.width * .025f) }
    if (under > 0) { drawRoundRect(Color(0xFF6E4428).copy(alpha = .9f), r.topLeft + Offset(r.width * .06f, r.height * .06f), Size(r.width * .88f, r.height * .88f), CornerRadius(r.width * .2f)); repeat(5) { drawCircle(Color(0xFF4A2A14), r.width * .04f, r.topLeft + Offset(r.width * rr.nextFloat(), r.height * rr.nextFloat())) } }
}

private fun DrawScope.drawGardenWeeds(layers: Int, c: Offset, s: Float, t: Float) {
    val dark = layers >= 2; val vine = if (dark) Color(0xFF2E5A22) else Color(0xFF3F7A2E); val r = Random(7 + layers)
    drawRoundRect(Color(0xFF2E5A22).copy(alpha = if (dark) .35f else .2f), c - Offset(s * .48f, s * .48f), Size(s * .96f, s * .96f), CornerRadius(s * .2f))
    for (k in 0 until (if (dark) 7 else 5)) {
        val a = Offset(c.x - s * .5f + s * r.nextFloat(), c.y + s * .5f); val b = Offset(c.x - s * .5f + s * r.nextFloat(), c.y - s * .5f); val sway = sin(t * 1.3f + k) * s * .03f
        val p = Path().apply { moveTo(a.x, a.y); cubicTo(a.x + s * .4f * (r.nextFloat() - .5f) + sway, c.y + s * .1f, b.x - s * .3f * (r.nextFloat() - .5f), c.y - s * .1f, b.x + sway, b.y) }
        drawPath(p, vine, style = Stroke(s * .06f, cap = StrokeCap.Round)); drawPath(p, Color(0xFF8ED46A).copy(alpha = .4f), style = Stroke(s * .02f, cap = StrokeCap.Round))
        val m = Offset((a.x + b.x) / 2 + sway, c.y + s * (r.nextFloat() - .5f) * .6f); rotate(r.nextFloat() * 360f, m) { drawOval(if (dark) Color(0xFF4F8A34) else Color(0xFF6CC04A), Offset(m.x - s * .07f, m.y - s * .035f), Size(s * .14f, s * .07f)) }
    }
    if (dark) for (k in 0..2) { val q = c + Offset((k - 1) * s * .28f, s * (.2f - .2f * k)); drawCircle(Color(0xFFC7A6E0), s * .035f, q) }
}

private fun DrawScope.drawGardenStone(hp: Int, c: Offset, s: Float, seed: Int) {
    val r = Random(seed); val big = hp >= 2
    gardenShadow(c, s)
    val n = 9; val pts = (0 until n).map { k -> val a = k * 2 * PI.toFloat() / n; val d = s * (if (big) .44f else .38f) * (.85f + .15f * r.nextFloat()); c + Offset(cos(a) * d, sin(a) * d * .88f) }
    val rock = Path().apply { moveTo((pts[0].x + pts[1].x) / 2, (pts[0].y + pts[1].y) / 2); for (k in 1..n) { val p = pts[k % n]; val q = pts[(k + 1) % n]; quadraticTo(p.x, p.y, (p.x + q.x) / 2, (p.y + q.y) / 2) }; close() }
    drawPath(rock, Brush.linearGradient(listOf(Color(0xFFD6D2CC), Color(0xFF9A948C), Color(0xFF6E6862)), c - Offset(s * .3f, s * .35f), c + Offset(s * .3f, s * .35f)))
    drawPath(rock, Color(0xFF4A4540).copy(alpha = .6f), style = Stroke(s * .025f))
    drawOval(Color.White.copy(alpha = .35f), Offset(c.x - s * .25f, c.y - s * .28f), Size(s * .2f, s * .1f))
    if (big) { for (k in 0..3) drawCircle(Color(0xFF6CA84A).copy(alpha = .8f), s * (.06f + .02f * k), c + Offset(-s * .2f + k * s * .08f, -s * .3f + (k % 2) * s * .04f)) }
    else { val crack = Path().apply { moveTo(c.x - s * .05f, c.y - s * .35f); lineTo(c.x + s * .04f, c.y - s * .1f); lineTo(c.x - s * .06f, c.y + s * .05f); lineTo(c.x + s * .08f, c.y + s * .3f) }; drawPath(crack, Color(0xFF3A3530), style = Stroke(s * .03f, join = StrokeJoin.Round)) }
}

private fun DrawScope.drawGardenFrame(r: Rect, cell: Float, dark: Boolean) {
    val pad = cell * .22f; val outer = Rect(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad)
    drawRoundRect(Color.Black.copy(alpha = .22f), outer.topLeft + Offset(0f, cell * .12f), outer.size, CornerRadius(cell * .45f))
    drawWood(outer.topLeft, outer.size, cell * .45f, MatchWood.Maple, 11)
    drawRoundRect(Color(0xFF5A3A1E), r.topLeft - Offset(cell * .05f, cell * .05f), Size(r.width + cell * .1f, r.height + cell * .1f), CornerRadius(cell * .2f))
}

/** Behind the board: a sunny lawn edged with flowers, butterflies drifting. */
private fun DrawScope.drawGardenBackdrop(t: Float, dark: Boolean) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1B2450), Color(0xFF2E4A4A)) else listOf(Color(0xFFBFE8FF), Color(0xFFDFF5D8)), 0f, h * .3f), Offset.Zero, Size(w, h * .3f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF8BCB6A), Color(0xFF5FA84A)).map { it.dim(if (dark) .4f else 0f) }, h * .25f, h), Offset(0f, h * .25f), Size(w, h * .75f))
    for (i in 0..12) { val x = w * (i / 12f); drawCircle(Color(0xFF3F8A3A).dim(if (dark) .4f else 0f), w * .07f, Offset(x, h * .28f)) }
    val rr = Random(4); repeat(40) { val p = Offset(w * rr.nextFloat(), h * (.32f + .68f * rr.nextFloat())); drawCircle(GardenColours[it % 6].copy(alpha = .6f).dim(if (dark) .4f else 0f), w * .008f, p) }
    repeat(3) { val x = (w * (.2f + .3f * it) + sin(t * .7f + it) * w * .1f); val y = h * (.12f + .05f * it) + sin(t * 2.1f + it) * h * .02f; val flap = abs(sin(t * 9f + it)); val col = listOf(Color(0xFFFF9EB7), Color(0xFFFFD84A), Color(0xFF9FD6EE))[it]
        for (d in listOf(-1f, 1f)) drawOval(col.copy(alpha = if (dark) .3f else .9f), Offset(x + d * w * .012f * flap - w * .009f, y - w * .01f), Size(w * .018f, w * .022f)) }
}

internal val GardenSkin = BloomSkin(
    "garden", tile = { k, c, s -> drawGardenTile(k, c, s) }, power = { p, c, s, t -> drawGardenPower(p, c, s, t) },
    ground = { r, odd, under, dark -> drawGardenGround(r, odd, under, dark) }, cover = { n, c, s, t -> drawGardenWeeds(n, c, s, t) },
    block = { hp, c, s, seed -> drawGardenStone(hp, c, s, seed) }, frame = { r, cell, dark -> drawGardenFrame(r, cell, dark) },
    colours = GardenColours, popClip = { k -> "garden_pop.wav" to (k * 2).coerceAtMost(10) }, blastClip = "garden_whoosh.wav", hitClip = "garden_snip.wav",
    swapClip = "tot_pick.wav", bumpClip = "tot_unflip.wav", landClip = "garden_land.wav"
)

private val GardenWords = BloomWords(listOf("tulips", "sunflowers", "watering cans", "sprouts", "pansies", "carrots"), "weeds", "stones", "soil", "Garden blooming!", "Out of moves", "The weeds held on this time. Have another go!")

// ==================== THE GARDEN ====================

/**
 * One garden, with [parts] of its eight parts brought back; the newest one grows in as [reveal] goes 0..1.
 * [v] picks the garden's colours.
 */
internal fun DrawScope.drawGardenScene(v: Int, parts: Int, reveal: Float, t: Float, dark: Boolean) {
    val w = size.width; val h = size.height; val u = w / 12f; val g = v % 3
    fun has(i: Int) = i < parts - 1 || (i == parts - 1 && reveal >= 1f)
    fun grow(i: Int) = if (i < parts - 1) 1f else if (i == parts - 1) soft(reveal) else 0f
    val night = if (dark) .45f else 0f
    // Sky and far hills.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF141A44), Color(0xFF3A3A78)) else listOf(listOf(Color(0xFF8FD6F7), Color(0xFFFFD6A8), Color(0xFFBFE6FF))[g], Color(0xFFE9F8FF)), 0f, h * .4f), Offset.Zero, Size(w, h * .4f))
    if (!dark) drawCircle(Color(0xFFFFF3B8), u * .8f, Offset(w * .82f, h * .1f)) else { drawCircle(Color(0xFFF4F0DC), u * .55f, Offset(w * .82f, h * .1f)); val rr = Random(3); repeat(20) { drawCircle(Color.White.copy(alpha = .6f), u * .04f, Offset(w * rr.nextFloat(), h * .3f * rr.nextFloat())) } }
    drawPuffCloud(Offset(w * (.2f + .05f * sin(t * .1f)), h * .1f), u * .5f, Color.White.copy(alpha = if (dark) .15f else .9f))
    drawRect(Color(0xFF6FAE5A).dim(night), Offset(0f, h * .36f), Size(w, h * .1f))
    // The lawn: brown and patchy until it is brought back.
    val lawn = grow(0)
    drawRect(Brush.verticalGradient(listOf(lerp(Color(0xFFB59A5A), Color(0xFF8BCB6A), lawn), lerp(Color(0xFF8A7040), Color(0xFF5FA84A), lawn)).map { it.dim(night) }, h * .42f, h), Offset(0f, h * .42f), Size(w, h * .58f))
    val rr = Random(9 + g)
    repeat(40) { val p = Offset(w * rr.nextFloat(), h * (.45f + .55f * rr.nextFloat())); if (lawn < 1f) { drawLine(Color(0xFF6E5A2A).copy(alpha = 1f - lawn), p, p + Offset(u * .1f, -u * .5f), u * .06f, StrokeCap.Round); drawLine(Color(0xFF7A6A30).copy(alpha = 1f - lawn), p, p + Offset(-u * .15f, -u * .4f), u * .05f, StrokeCap.Round) } else drawLine(Color(0xFF4F9A3E).copy(alpha = .5f), p, p + Offset(u * .03f, -u * .15f), u * .04f) }
    // The hedge at the back, with the gazebo before it.
    for (i in 0..12) drawCircle(Color(0xFF3F8A3A).dim(night), u * (.75f + .1f * (i % 2)), Offset(i * u, h * .4f))
    val gz = Offset(w * .74f, h * .52f); val gk = grow(6)
    withTransform({ translate(0f, (1f - gk) * u * .3f) }) {
        val roofCol = listOf(Color(0xFFE0485A), Color(0xFF4F86C6), Color(0xFF5AB87A))[g]
        if (gk > 0f) { for (x in listOf(-1.3f, -.45f, .45f, 1.3f)) drawRoundRect(Color.White.dim(night).copy(alpha = gk), gz + Offset(x * u - u * .08f, -u * 2.2f), Size(u * .16f, u * 2.2f), CornerRadius(u * .05f))
            val roof = Path().apply { moveTo(gz.x - u * 1.8f, gz.y - u * 2.1f); lineTo(gz.x, gz.y - u * 3.3f); lineTo(gz.x + u * 1.8f, gz.y - u * 2.1f); close() }; drawPath(roof, roofCol.dim(night).copy(alpha = gk)); drawPath(roof, Color.White.copy(alpha = .5f * gk), style = Stroke(u * .08f))
            drawRoundRect(Color.White.dim(night).copy(alpha = gk), gz + Offset(-u * 1.6f, -u * .3f), Size(u * 3.2f, u * .3f), CornerRadius(u * .1f)); drawCircle(Color(0xFFFFD84A).copy(alpha = gk), u * .15f, gz + Offset(0f, -u * 3.3f)) }
        if (gk < 1f) { for (x in listOf(-1.3f, 1.3f)) drawLine(Color(0xFF7A6A5A).copy(alpha = 1f - gk), gz + Offset(x * u, 0f), gz + Offset(x * u * .9f, -u * 1.8f), u * .14f); drawLine(Color(0xFF7A6A5A).copy(alpha = 1f - gk), gz + Offset(-u * 1.4f, -u * 1.7f), gz + Offset(u * .6f, -u * 2.1f), u * .14f)
            for (k in 0..5) drawCircle(Color(0xFF4A6A2A).copy(alpha = (1f - gk) * .9f), u * .3f, gz + Offset((k - 2.5f) * u * .5f, -u * (.4f + (k % 3) * .5f))) }
    }
    // The path from the front to the fountain.
    val pk = grow(1)
    for (k in 0..6) { val q = Offset(w * (.42f + .04f * sin(k * .9f)), h * (.98f - k * .075f)); val sz = u * (.75f - k * .06f)
        drawOval(lerp(Color(0xFF7A6A40), Color(0xFFE9DCC8), pk).dim(night), Offset(q.x - sz, q.y - sz * .35f), Size(sz * 2f, sz * .7f))
        if (pk < 1f) for (j in 0..2) drawLine(Color(0xFF5A7A2A).copy(alpha = 1f - pk), q + Offset((j - 1) * sz * .5f, 0f), q + Offset((j - 1) * sz * .6f, -sz * .7f), u * .07f, StrokeCap.Round) }
    // Flower beds left and right.
    val fb = grow(2)
    for (side in listOf(.12f, .88f)) { val bc = Offset(w * side, h * .78f)
        drawOval(Color(0xFF6E4428).dim(night), Offset(bc.x - u * 1.5f, bc.y - u * .5f), Size(u * 3f, u * 1.1f)); drawOval(Color(0xFF8A5A34).dim(night), Offset(bc.x - u * 1.5f, bc.y - u * .55f), Size(u * 3f, u * .3f), style = Stroke(u * .08f))
        for (k in 0..6) { val fx = bc.x + (k - 3) * u * .4f; val fy = bc.y - u * .1f + (k % 2) * u * .2f
            if (fb > 0f) { val col = GardenColours[(k + g * 2) % 6]; val hgt = u * .6f * fb; drawLine(Color(0xFF3F8A3A), Offset(fx, fy), Offset(fx, fy - hgt), u * .06f); for (p in 0..4) { val a = p * 1.2566f + t * .2f; drawCircle(col.dim(night), u * .13f * fb, Offset(fx, fy - hgt) + Offset(cos(a), sin(a)) * u * .12f * fb) }; drawCircle(Color(0xFFFFE08A), u * .07f * fb, Offset(fx, fy - hgt)) }
            if (fb < 1f) drawLine(Color(0xFF5A4A2A).copy(alpha = 1f - fb), Offset(fx, fy), Offset(fx + u * .1f, fy - u * .35f), u * .05f) } }
    // The bench.
    val bk = grow(3); val bc = Offset(w * .2f, h * .58f)
    if (bk > 0f) { val col = listOf(Color.White, Color(0xFF8A5634), Color(0xFF5AA084))[g].dim(night).copy(alpha = bk); drawRoundRect(col, bc + Offset(-u * 1.1f, -u * .9f), Size(u * 2.2f, u * .5f), CornerRadius(u * .1f)); drawRoundRect(col, bc + Offset(-u * 1.2f, -u * .3f), Size(u * 2.4f, u * .25f), CornerRadius(u * .08f)); for (x in listOf(-1f, .9f)) drawRect(col, bc + Offset(x * u, -u * .1f), Size(u * .12f, u * .5f)) }
    if (bk < 1f) { drawLine(Color(0xFF8A8078).copy(alpha = 1f - bk), bc + Offset(-u, 0f), bc + Offset(u * .4f, -u * .4f), u * .15f); drawLine(Color(0xFF8A8078).copy(alpha = 1f - bk), bc + Offset(-u * .2f, u * .1f), bc + Offset(u, -u * .1f), u * .15f) }
    // The pond, front right.
    val pd = grow(4); val pc = Offset(w * .74f, h * .86f)
    drawOval(lerp(Color(0xFF6A5A3A), Color(0xFF4FA8D8), pd).dim(night), Offset(pc.x - u * 1.7f, pc.y - u * .6f), Size(u * 3.4f, u * 1.2f))
    if (pd > 0f) { drawOval(Color.White.copy(alpha = .35f * pd), Offset(pc.x - u * 1.2f, pc.y - u * .45f), Size(u * 1.2f, u * .2f)); for (k in 0..2) { val lp = pc + Offset((k - 1) * u * .9f, (k % 2) * u * .2f); drawArc(Color(0xFF4CB04A).copy(alpha = pd), 30f, 300f, true, lp - Offset(u * .28f, u * .14f), Size(u * .56f, u * .28f)) }
        drawCircle(Color(0xFFFF9EB7).copy(alpha = pd), u * .1f, pc + Offset(-u * .9f, -u * .05f)); val rip = (t * .5f) % 1f; drawOval(Color.White.copy(alpha = (1f - rip) * .4f * pd), Offset(pc.x + u * .3f - u * rip, pc.y - u * .2f * rip), Size(u * 2f * rip, u * .4f * rip), style = Stroke(u * .04f)) }
    // The fountain in the middle.
    val fk = grow(5); val fc = Offset(w * .45f, h * .6f)
    drawOval(Color(0xFFC9C2B8).dim(night), Offset(fc.x - u * 1.2f, fc.y - u * .35f), Size(u * 2.4f, u * .7f)); drawRect(Color(0xFFB8B0A6).dim(night), Offset(fc.x - u * 1.2f, fc.y - u * .05f), Size(u * 2.4f, u * .35f)); drawOval(Color(0xFFB8B0A6).dim(night), Offset(fc.x - u * 1.2f, fc.y + u * .05f), Size(u * 2.4f, u * .5f))
    drawOval(lerp(Color(0xFF7A6A50), Color(0xFF6FC4EE), fk).dim(night), Offset(fc.x - u * 1f, fc.y - u * .25f), Size(u * 2f, u * .45f))
    drawRect(Color(0xFFD6D0C6).dim(night), Offset(fc.x - u * .12f, fc.y - u * 1.3f), Size(u * .24f, u * 1.2f)); drawOval(Color(0xFFD6D0C6).dim(night), Offset(fc.x - u * .5f, fc.y - u * 1.45f), Size(u, u * .3f))
    if (fk > 0f) for (k in 0 until 10) { val f = ((t * .9f + k / 10f) % 1f); val side = if (k % 2 == 0) 1f else -1f; val q = Offset(fc.x + side * u * .9f * f, fc.y - u * 1.5f - u * 1.4f * f + u * 2.2f * f * f); drawCircle(Color(0xFFBFEFFF).copy(alpha = fk * (1f - f) * .9f), u * .07f, q) }
    if (fk < 1f) for (k in 0..2) drawLine(Color(0xFF5A5048).copy(alpha = 1f - fk), fc + Offset(-u * .9f + k * u * .6f, -u * .1f), fc + Offset(-u * .7f + k * u * .6f, u * .2f), u * .04f)
    // Lanterns on a string, glowing.
    val lk = grow(7)
    if (lk > 0f) { val sag = Path().apply { moveTo(0f, h * .3f); quadraticTo(w * .5f, h * .42f, w, h * .3f) }; drawPath(sag, Color(0xFF3A2A1A).copy(alpha = lk), style = Stroke(u * .04f))
        for (k in 1..7) { val x = w * k / 8f; val y = h * .3f + (1f - (2f * k / 8f - 1f).let { it * it }) * h * .12f * .5f + h * .03f; val col = listOf(Color(0xFFFFD84A), Color(0xFFFF8FA3), Color(0xFF9FD6EE))[(k + g) % 3]
            val glow = .7f + .3f * sin(t * 2.4f + k); if (dark) drawCircle(SafeBrushG(listOf(col.copy(alpha = .5f * lk * glow), Color.Transparent), Offset(x, y + u * .3f), u * 1.2f), u * 1.2f, Offset(x, y + u * .3f))
            drawRoundRect(col.copy(alpha = lk), Offset(x - u * .2f, y), Size(u * .4f, u * .55f), CornerRadius(u * .18f)); drawRect(Color(0xFF3A2A1A).copy(alpha = lk), Offset(x - u * .12f, y - u * .06f), Size(u * .24f, u * .08f)) } }
    // The newest part arrives with a ring of sparkles.
    if (reveal in 0f..1f && parts > 0) { val at = listOf(Offset(w * .5f, h * .75f), Offset(w * .43f, h * .8f), Offset(w * .5f, h * .76f), bc, pc, fc, gz - Offset(0f, u * 1.5f), Offset(w * .5f, h * .33f))[(parts - 1) % 8]
        val k = reveal; for (s in 0 until 12) { val a = s * PI.toFloat() / 6 + k * 2f; drawRangeStarShape(at + Offset(cos(a), sin(a)) * u * (.5f + 2.5f * k), u * .18f * (1f - k), Color(0xFFFFF3B8)) } }
}

/** The garden page: shows the garden, and grows the newest part back in when there is one. */
@Composable
private fun GardenPage(keep: GardenKeep, reveal: Boolean, level: Int, onClose: () -> Unit) {
    val k = remember { Animatable(if (reveal) 0f else 1f) }; var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { var last = 0L; while (true) withFrameNanos { n -> if (last != 0L) t += (n - last) / 1e9f; last = n } }
    LaunchedEffect(reveal) { if (reveal) { kotlinx.coroutines.delay(500); k.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)) } }
    val shown = if (keep.restored == 0) 0 else keep.restored; val g = GardenParts.garden((shown - 1).coerceAtLeast(0)); val parts = if (shown == 0) 0 else (shown - 1) % GardenParts.PER + 1
    val dark = Look.dark
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Final).changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.padding(16.dp).widthIn(max = 480.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (reveal && parts > 0) GardenParts.Back[parts - 1] else GardenParts.name(g), fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(if (parts == 0) "Win a level to bring back the first part of the garden." else "${GardenParts.name(g)}  ·  $parts of ${GardenParts.PER} restored", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.25f).semantics { contentDescription = "The garden, with $parts of ${GardenParts.PER} parts restored." }) {
                    clipRect { drawGardenScene(g, parts, if (reveal) k.value else 1f, t, dark) }
                    drawRoundRect(Color.White.copy(alpha = .6f), Offset.Zero, size, CornerRadius(18.dp.toPx()), style = Stroke(3.dp.toPx()))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (i in 0 until GardenParts.PER) Canvas(Modifier.size(22.dp)) { drawTotStar(center, size.minDimension * .48f, if (i < parts) 1f else 0f) } }
                LookButton(if (reveal) "Play level $level" else "Back to the game", Modifier.fillMaxWidth()) { onClose() }
            }
        }
    }
}

// ==================== THE GAME ====================

@Composable
internal fun GardenBloomGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val kept = rememberKeepsake(store, game.id, session)
        var keep by remember(session) { mutableStateOf(kept.read()?.let { decodeSavedGame(it, GardenKeep.serializer()) } ?: GardenKeep()) }
        fun put(k: GardenKeep) { keep = k; kept.put(GameSaveJson.encodeToString(GardenKeep.serializer(), k)) }
        var page by remember(session) { mutableStateOf(keep.restored > keep.shown && !endless) }
        var reveal by remember(session) { mutableStateOf(keep.restored > keep.shown) }
        LaunchedEffect(page) { if (page && reveal) { store.playClip("garden_reveal.wav", 0, .7f); put(keep.copy(shown = keep.restored)) } }
        BloomPlay(game, state, store, GardenSkin, 0, GardenWords, endless,
            backdrop = { t, dark -> drawGardenBackdrop(t, dark) },
            ownTool = { m -> ToolTile(m, Icons.Rounded.LocalFlorist, "Garden") { store.playTap(); reveal = false; page = true } },
            onWon = { put(keep.copy(restored = keep.restored + 1)) },
            page = { if (page) GardenPage(keep, reveal, level) { store.playTap(); page = false; reveal = false } })
    }
}

// ==================== GUIDE AND COVER ====================

internal val GardenBloomGuide = arcadeGuide(
    GuidePage("Swap to match three", "Drag a piece onto its neighbour. Three or more of a kind in a line are picked.", 3.2f) { t, _ ->
        val s = size.width / 5f; val y = size.height * .5f; val k = soft(t, .6f, 1.1f); val gone = soft(t, 1.4f, 1.8f)
        val kinds = listOf(0, 0, 1, 0, 2)
        for (i in 0 until 5) { val x = s * (i + .5f); drawRect(if (i % 2 == 0) Color(0xFF8BCB6A) else Color(0xFF7DBE5E), Offset(x - s / 2, y - s / 2), Size(s, s)) }
        for (i in 0 until 5) { var x = s * (i + .5f); var kind = kinds[i]
            if (i == 2) x += s * k; if (i == 3) x -= s * k
            val matched = (i == 0 || i == 1 || i == 3) && t > 1.4f
            if (matched && gone >= 1f) continue
            withTransform({ if (matched) scale(1f - gone, 1f - gone, Offset(x, y)) }) { drawGardenTile(kind, Offset(x, y), s * .86f) } }
        drawFinger(Offset(s * (3.5f - k), y + s * .3f), s * .9f, 1f - soft(t, 1.2f, 1.4f), pressed = t in .4f..1.1f)
    },
    GuidePage("Make a special", "Four in a line makes a clearer, an L makes a seed burst, five makes a rainbow bloom.", 3.0f) { t, _ ->
        val s = size.width / 4.5f; val y = size.height * .5f
        val pulse = 1f + .06f * sin(t * 5f)
        withTransform({ scale(pulse, pulse, Offset(s * .9f, y)) }) { drawGardenTile(1, Offset(s * .9f, y), s); drawGardenPower(BloomSwap.ROW, Offset(s * .9f, y), s, t) }
        withTransform({ scale(pulse, pulse, Offset(s * 2.25f, y)) }) { drawGardenTile(4, Offset(s * 2.25f, y), s); drawGardenPower(BloomSwap.BURST, Offset(s * 2.25f, y), s, t) }
        withTransform({ rotate(t * 40f, Offset(s * 3.6f, y)) }) { drawGardenTile(BloomSwap.BLOOM, Offset(s * 3.6f, y), s) }
    },
    GuidePage("Clear weeds and stones", "Match on weeds to pull them away. Match beside a stone to crack it.", 3.0f) { t, _ ->
        val s = size.width / 4f; val y = size.height * .5f; val k = soft(t, 1f, 1.6f)
        drawGardenGround(Rect(Offset(s * .5f, y - s / 2), Size(s, s)), true, 0, false); drawGardenTile(3, Offset(s, y), s * .86f); if (k < 1f) withTransform({ scale(1f + k * .3f, 1f + k * .3f, Offset(s, y)) }) { drawGardenWeeds(1, Offset(s, y), s, t) }
        drawGardenGround(Rect(Offset(s * 2.5f, y - s / 2), Size(s, s)), false, 0, false); drawGardenStone(if (t > 1.6f) 1 else 2, Offset(s * 3f, y), s, 4)
    },
    GuidePage("Bring the garden back", "Every level you win restores part of the garden: a lawn, a pond, a fountain and more.", 3.4f) { t, _ ->
        drawGardenScene(0, 6, soft(t, .5f, 2.6f), t, false)
    }
)

internal val GardenBloomCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height); val c = center
    drawCircle(Color(0xFF8BCB6A), s * .46f, c); drawCircle(Color(0xFF5FA84A), s * .46f, c, style = Stroke(s * .03f))
    val u = s / 4.4f
    drawGardenTile(1, c + Offset(-u * .95f, -u * .7f), u * 1.1f); drawGardenTile(0, c + Offset(u * .95f, -u * .75f), u * 1.1f)
    drawGardenTile(2, c + Offset(-u * 1f, u * .85f), u * 1.05f); drawGardenTile(5, c + Offset(u * 1f, u * .85f), u * 1.05f)
    drawGardenTile(BloomSwap.BLOOM, c, u * 1.4f)
}
