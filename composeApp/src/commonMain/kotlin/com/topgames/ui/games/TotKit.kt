package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import com.topgames.ui.B5ModePills
import com.topgames.ui.Look
import com.topgames.ui.Sparks
import com.topgames.ui.pressSink
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Shared parts for the little children's toys (Colouring Book, Jigsaw, ABC Trace, Animal Piano, Shape Sorter, Memory Zoo).
 *
 *   drawTotAnimal(kind, centre, size, pose)       // sixteen friendly animals; pose 0 standing, 1 cheering, 2 blinking
 *   TotAnimalVoice(kind)                          // each animal's own sound, made by tools/audio/make_kids_audio.py
 *   TotLockTile(modifier) { open = true }         // hold for a moment to open the grown-ups' corner
 *   TotGrownUps(open, onClose) { ... }            // the grown-ups' corner: levels or endless, and the size of endless
 */

// ==================== ANIMALS ====================

internal val TotAnimalNames = listOf("cat", "dog", "cow", "pig", "duck", "sheep", "frog", "lion", "elephant", "owl", "bunny", "bear", "monkey", "penguin", "fox", "chick")
internal fun totAnimalVoice(kind: Int) = "tot_voice_${kind.mod(TotAnimalNames.size)}.wav"

/** Fur: the main colour, the light belly and muzzle, the inside of the ears, and the darkest details. */
private class TotFur(val main: Color, val light: Color, val inner: Color, val deep: Color)
private val TotFurs = listOf(
    TotFur(Color(0xFFFFA24A), Color(0xFFFFF1DC), Color(0xFFFFA6B8), Color(0xFFD4661C)),   // cat
    TotFur(Color(0xFFD9A06A), Color(0xFFFFEEDA), Color(0xFF8A5532), Color(0xFF7A4A2A)),   // dog
    TotFur(Color(0xFFFAF7F2), Color(0xFFFFB9C6), Color(0xFFFF9EB3), Color(0xFF3A3340)),   // cow
    TotFur(Color(0xFFFFB3C4), Color(0xFFFF93AA), Color(0xFFFF8CA6), Color(0xFFD85C7E)),   // pig
    TotFur(Color(0xFFFFD84A), Color(0xFFFFF1A6), Color(0xFFFF9B2E), Color(0xFFE59A00)),   // duck
    TotFur(Color(0xFFFDFBF6), Color(0xFFF3D9C2), Color(0xFFE7B9A2), Color(0xFF8E6E5E)),   // sheep
    TotFur(Color(0xFF6CCB5F), Color(0xFFD8F5B8), Color(0xFFFF9EB3), Color(0xFF2F8A3A)),   // frog
    TotFur(Color(0xFFFFC44D), Color(0xFFFFF0C8), Color(0xFFE88A3A), Color(0xFFB9581E)),   // lion
    TotFur(Color(0xFF9DB4D8), Color(0xFFD5E1F2), Color(0xFFFFB3C4), Color(0xFF5D7299)),   // elephant
    TotFur(Color(0xFFB0846A), Color(0xFFF7E4CF), Color(0xFFFFA43A), Color(0xFF6E4A39)),   // owl
    TotFur(Color(0xFFF1EBF7), Color(0xFFFFFFFF), Color(0xFFFFB3C9), Color(0xFF9C8AB2)),   // bunny
    TotFur(Color(0xFFB37A4C), Color(0xFFF0D2AE), Color(0xFFE5A98A), Color(0xFF5E3A22)),   // bear
    TotFur(Color(0xFFA0683F), Color(0xFFF6D7B0), Color(0xFFE9B58A), Color(0xFF5A3620)),   // monkey
    TotFur(Color(0xFF3C4E7A), Color(0xFFFFFFFF), Color(0xFFFFA733), Color(0xFF1E2A48)),   // penguin
    TotFur(Color(0xFFFF8A3A), Color(0xFFFFF6EA), Color(0xFFFFC7A8), Color(0xFF3A2A2A)),   // fox
    TotFur(Color(0xFFFFE35A), Color(0xFFFFF4B0), Color(0xFFFF9B2E), Color(0xFFE0A800)),   // chick
)
/** The main colour of each animal, for cards and sparks. */
internal fun totAnimalColour(kind: Int) = TotFurs[kind.mod(TotFurs.size)].main

/** A rounded body with light from the upper left, a soft rim and a thin darker edge. */
private fun DrawScope.totBall(c: Offset, rx: Float, ry: Float, color: Color, edge: Float, rim: Boolean = true) {
    val tl = c - Offset(rx, ry); val sz = Size(rx * 2, ry * 2)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(0f to lerp(color, Color.White, .30f), .55f to color, 1f to lerp(color, Color.Black, .16f), center = c - Offset(rx * .35f, ry * .42f), radius = maxOf(rx, ry) * 1.35f), tl, sz)
    if (rim) drawOval(lerp(color, Color(0xFF2A1830), .55f).copy(alpha = .55f), tl, sz, style = Stroke(edge))
}

private fun totRoundPoly(pts: List<Offset>, k: Float = .25f): Path = Path().apply {
    val n = pts.size
    for (i in 0 until n) {
        val p = pts[i]; val a = pts[(i - 1 + n) % n]; val b = pts[(i + 1) % n]
        val s = p + (a - p) * k; val e = p + (b - p) * k
        if (i == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
        quadraticTo(p.x, p.y, e.x, e.y)
    }
    close()
}

private fun DrawScope.totShape(path: Path, color: Color, edge: Float, light: Offset, reach: Float) {
    drawPath(path, com.topgames.ui.SafeBrush.radialGradient(0f to lerp(color, Color.White, .28f), .6f to color, 1f to lerp(color, Color.Black, .14f), center = light, radius = reach))
    drawPath(path, lerp(color, Color(0xFF2A1830), .55f).copy(alpha = .5f), style = Stroke(edge, join = StrokeJoin.Round))
}

/**
 * A friendly animal standing with its middle at [c], [s] tall from ears to feet. [pose]: 0 standing, 1 cheering with its
 * arms up and its eyes smiling, 2 blinking. Drawn from rounded parts with light from the upper left.
 */
internal fun DrawScope.drawTotAnimal(kind: Int, c: Offset, s: Float, pose: Int = 0) {
    val k = kind.mod(TotFurs.size); val f = TotFurs[k]; val happy = pose == 1; val edge = s * .012f
    val head = c + Offset(0f, -s * .10f); val r = s * (if (k == 15) .27f else .28f)
    val body = c + Offset(0f, s * .25f); val bw = s * .23f; val bh = s * .19f
    val ink = Color(0xFF2A1830)
    // Shadow on the ground.
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .22f), Color.Transparent), c + Offset(0f, s * .46f), s * .3f), c + Offset(-s * .3f, s * .41f), Size(s * .6f, s * .1f))

    // Behind the body: tails.
    when (k) {
        0 -> { val p = Path().apply { moveTo(body.x + bw * .6f, body.y + bh * .3f); cubicTo(body.x + bw * 1.6f, body.y + bh * .2f, body.x + bw * 1.5f, body.y - bh * 1.4f, body.x + bw * 1.05f, body.y - bh * 1.5f) }
            drawPath(p, f.main, style = Stroke(s * .07f, cap = StrokeCap.Round)); drawPath(p, f.deep.copy(alpha = .35f), style = Stroke(s * .07f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * .03f, s * .05f)))) }
        1, 14 -> { val wag = if (happy) -25f else 0f; rotate(wag, body + Offset(bw * .7f, 0f)) {
            val p = totRoundPoly(listOf(body + Offset(bw * .6f, bh * .1f), body + Offset(bw * 1.6f, -bh * 1.3f), body + Offset(bw * 1.1f, -bh * .2f)), .3f)
            totShape(p, f.main, edge, body + Offset(bw, -bh), s * .3f)
            if (k == 14) drawCircle(f.light, s * .045f, body + Offset(bw * 1.45f, -bh * 1.05f)) } }
        3 -> drawPath(Path().apply { moveTo(body.x + bw * .9f, body.y); cubicTo(body.x + bw * 1.4f, body.y - bh * .5f, body.x + bw * 1.5f, body.y + bh * .4f, body.x + bw * 1.2f, body.y + bh * .1f) }, f.deep, style = Stroke(s * .025f, cap = StrokeCap.Round))
        7 -> { drawLine(f.deep, body + Offset(bw * .7f, bh * .2f), body + Offset(bw * 1.4f, -bh * .6f), s * .03f, StrokeCap.Round); drawCircle(Color(0xFFB9581E), s * .05f, body + Offset(bw * 1.45f, -bh * .7f)) }
        10 -> totBall(body + Offset(bw * .95f, bh * .25f), s * .07f, s * .07f, Color.White, edge)
        12 -> drawPath(Path().apply { moveTo(body.x + bw * .8f, body.y + bh * .3f); cubicTo(body.x + bw * 1.9f, body.y + bh * .5f, body.x + bw * 1.7f, body.y - bh * 1.8f, body.x + bw * 1.2f, body.y - bh * 1.2f) }, f.main, style = Stroke(s * .04f, cap = StrokeCap.Round))
    }

    // Feet, body and belly.
    val foot = when (k) { 4, 13, 15 -> f.inner; 6 -> f.main; else -> lerp(f.main, Color.Black, .1f) }
    for (side in listOf(-1, 1)) totBall(body + Offset(side * bw * .5f, bh * .95f), s * .085f, s * .05f, foot, edge)
    if (k == 5) { // Wool all round.
        for (i in 0 until 10) { val a = i / 10f * 2 * PI.toFloat(); totBall(body + Offset(cos(a) * bw * .78f, sin(a) * bh * .7f), s * .085f, s * .08f, f.main, edge) }
        totBall(body, bw * .85f, bh * .8f, f.main, edge, false)
    } else totBall(body, bw, bh, f.main, edge)
    if (k !in setOf(5, 2)) drawOval(lerp(f.light, Color.White, .2f).copy(alpha = .9f), body - Offset(bw * .55f, bh * .55f) + Offset(0f, bh * .2f), Size(bw * 1.1f, bh * 1.05f))
    if (k == 2) drawOval(f.deep.copy(alpha = .9f), body + Offset(-bw * .8f, -bh * .5f), Size(bw * .6f, bh * .55f))
    if (k == 9) for (i in 0..2) drawArc(f.deep.copy(alpha = .35f), 20f, 140f, false, body + Offset(-bw * .3f + i * bw * .2f, -bh * .1f + (i % 2) * bh * .3f), Size(bw * .2f, bh * .2f), style = Stroke(edge * 1.2f))

    // Arms: down at the sides, or up in the air when cheering. Birds have wings.
    val wing = k in setOf(4, 9, 13, 15)
    for (side in listOf(-1, 1)) {
        val shoulder = body + Offset(side * bw * .82f, -bh * .35f)
        val turn = if (happy) side * -140f else side * 18f
        rotate(turn, shoulder) {
            val armC = shoulder + Offset(0f, s * .09f)
            totBall(armC, if (wing) s * .055f else s * .05f, if (wing) s * .11f else s * .095f, if (k == 13) f.main else if (wing) lerp(f.main, f.deep, .25f) else f.main, edge)
        }
    }

    // Behind the head: big ears, manes, wool and long ears.
    when (k) {
        7 -> for (i in 0 until 14) { val a = i / 14f * 2 * PI.toFloat(); totBall(head + Offset(cos(a) * r * 1.02f, sin(a) * r * 1.02f), r * .32f, r * .32f, Color(0xFFE07A2E), edge) }
        8 -> for (side in listOf(-1, 1)) { val e = head + Offset(side * r * 1.05f, r * .05f); val flap = if (happy) 1.1f else 1f
            totBall(e, r * .62f * flap, r * .72f, f.main, edge); drawOval(f.inner.copy(alpha = .8f), e - Offset(r * .38f, r * .48f), Size(r * .76f, r * .96f)) }
        10 -> for (side in listOf(-1, 1)) { val tip = if (happy) side * 12f else side * 6f; rotate(tip, head + Offset(side * r * .35f, -r * .7f)) {
            val e = head + Offset(side * r * .38f, -r * 1.35f); totBall(e, r * .26f, r * .7f, f.main, edge); drawOval(f.inner, e - Offset(r * .12f, r * .5f), Size(r * .24f, r * 1.0f)) } }
        12 -> for (side in listOf(-1, 1)) { val e = head + Offset(side * r * 1.0f, r * .05f); totBall(e, r * .3f, r * .3f, f.main, edge); drawCircle(f.light, r * .18f, e) }
        2 -> for (side in listOf(-1, 1)) { // horns and side ears
            val hb = head + Offset(side * r * .45f, -r * .8f); totShape(totRoundPoly(listOf(hb + Offset(-r * .13f, 0f), hb + Offset(side * r * .12f, -r * .38f), hb + Offset(r * .13f, 0f)), .3f), Color(0xFFF3E3B6), edge, hb, r * .4f)
            val e = head + Offset(side * r * 1.05f, -r * .25f); rotate(side * -20f, e) { totBall(e, r * .32f, r * .17f, f.main, edge); drawOval(f.inner, e - Offset(r * .2f, r * .08f), Size(r * .4f, r * .16f)) } }
        5 -> { for (side in listOf(-1, 1)) { val e = head + Offset(side * r * 1.0f, -r * .05f); rotate(side * 20f, e) { totBall(e, r * .3f, r * .15f, f.light, edge) } } }
    }

    // The head.
    when (k) {
        5 -> { for (i in 0 until 9) { val a = (i / 9f - .5f) * PI.toFloat() * 1.2f - PI.toFloat() / 2; totBall(head + Offset(cos(a) * r * .75f, sin(a) * r * .75f), r * .38f, r * .36f, f.main, edge) }
            totBall(head + Offset(0f, r * .12f), r * .72f, r * .78f, f.light, edge) }
        15 -> totBall(head, r, r * .96f, f.main, edge)
        else -> totBall(head, r, r * .94f, f.main, edge)
    }

    // Ears on top of the head.
    when (k) {
        0, 14 -> for (side in listOf(-1, 1)) { val b = head + Offset(side * r * .55f, -r * .62f); val perk = if (happy) side * -6f else 0f
            rotate(perk, b) { val p = totRoundPoly(listOf(b + Offset(-r * .32f, r * .15f), b + Offset(side * r * .18f, -r * .55f), b + Offset(r * .32f, r * .15f)), .22f)
                totShape(p, f.main, edge, b + Offset(-r * .1f, -r * .2f), r * .6f)
                val q = totRoundPoly(listOf(b + Offset(-r * .16f, r * .05f), b + Offset(side * r * .12f, -r * .36f), b + Offset(r * .16f, r * .05f)), .25f)
                drawPath(q, if (k == 14) f.deep else f.inner) } }
        1 -> for (side in listOf(-1, 1)) { val e = head + Offset(side * r * .92f, r * .05f); rotate(side * (if (happy) 35f else 18f), e + Offset(0f, -r * .4f)) { totBall(e, r * .26f, r * .55f, f.inner, edge) } }
        3 -> for (side in listOf(-1, 1)) { val b = head + Offset(side * r * .6f, -r * .65f)
            totShape(totRoundPoly(listOf(b + Offset(-r * .25f, r * .1f), b + Offset(side * r * .32f, -r * .32f), b + Offset(r * .25f, r * .1f)), .25f), f.main, edge, b, r * .5f) }
        7, 11 -> for (side in listOf(-1, 1)) { val e = head + Offset(side * r * .72f, -r * .7f); totBall(e, r * .26f, r * .26f, f.main, edge); drawCircle(f.inner.copy(alpha = .8f), r * .14f, e) }
        9 -> for (side in listOf(-1, 1)) { val b = head + Offset(side * r * .62f, -r * .7f)
            totShape(totRoundPoly(listOf(b + Offset(-r * .22f, r * .12f), b + Offset(side * r * .25f, -r * .42f), b + Offset(r * .22f, r * .12f)), .2f), f.main, edge, b, r * .5f) }
        4, 15 -> for (i in -1..1) { val b = head + Offset(i * r * .14f, -r * .9f); rotate(i * 25f, b) { totBall(b + Offset(0f, -r * .12f), r * .07f, r * .17f, f.main, edge) } }
    }

    // Faces: patches and muzzles under the eyes.
    when (k) {
        0 -> { for (i in -1..1) drawLine(f.deep.copy(alpha = .55f), head + Offset(i * r * .2f, -r * .9f), head + Offset(i * r * .16f, -r * .62f), r * .07f, StrokeCap.Round)
            for (side in listOf(-1, 1)) drawCircle(f.light, r * .2f, head + Offset(side * r * .16f, r * .38f)) }
        1 -> { drawOval(f.inner.copy(alpha = .55f), head + Offset(r * .08f, -r * .45f), Size(r * .5f, r * .5f)); drawOval(f.light, head + Offset(-r * .42f, r * .1f), Size(r * .84f, r * .62f)) }
        2 -> { drawOval(f.deep.copy(alpha = .9f), head + Offset(-r * .95f, -r * .55f), Size(r * .55f, r * .55f)); drawOval(f.deep.copy(alpha = .9f), head + Offset(r * .45f, -r * .85f), Size(r * .35f, r * .3f))
            totBall(head + Offset(0f, r * .48f), r * .62f, r * .38f, f.light, edge) }
        3 -> totBall(head + Offset(0f, r * .32f), r * .34f, r * .24f, f.light, edge)
        6 -> for (side in listOf(-1, 1)) totBall(head + Offset(side * r * .45f, -r * .78f), r * .3f, r * .28f, f.main, edge)
        7, 11 -> totBall(head + Offset(0f, r * .42f), r * .45f, r * .32f, f.light, edge)
        9 -> for (side in listOf(-1, 1)) totBall(head + Offset(side * r * .4f, -r * .1f), r * .36f, r * .36f, f.light, edge, false)
        12 -> { for (side in listOf(-1, 1)) drawCircle(f.light, r * .38f, head + Offset(side * r * .28f, -r * .12f)); drawOval(f.light, head + Offset(-r * .5f, -r * .05f), Size(r * 1f, r * .75f)) }
        13 -> { for (side in listOf(-1, 1)) drawCircle(f.light, r * .42f, head + Offset(side * r * .3f, -r * .02f)); drawOval(f.light, head + Offset(-r * .62f, -r * .05f), Size(r * 1.24f, r * .82f)) }
        14 -> drawPath(totRoundPoly(listOf(head + Offset(-r * .95f, r * .05f), head + Offset(0f, r * .92f), head + Offset(r * .95f, r * .05f), head + Offset(0f, r * .32f)), .3f), f.light)
    }

    // Eyes: big and dark with two sparkles, smiling arcs when cheering, closed lines when blinking.
    val eyeY = when (k) { 6 -> -r * .78f; 8 -> -r * .2f; 9 -> -r * .1f; else -> -r * .08f }
    val eyeX = when (k) { 6 -> r * .45f; 9 -> r * .4f; else -> r * .36f }
    for (side in listOf(-1, 1)) {
        val e = head + Offset(side * eyeX, eyeY); val ew = r * (if (k == 9) .17f else .13f); val eh = r * (if (k == 9) .19f else .17f)
        if (k == 6) drawCircle(Color.White, r * .2f, e)
        when (pose) {
            1 -> drawArc(ink, 200f, 140f, false, e - Offset(ew * 1.1f, eh * .55f), Size(ew * 2.2f, eh * 1.6f), style = Stroke(r * .075f, cap = StrokeCap.Round))
            2 -> drawArc(ink, 20f, 140f, false, e - Offset(ew * 1.1f, eh * 1.1f), Size(ew * 2.2f, eh * 1.3f), style = Stroke(r * .07f, cap = StrokeCap.Round))
            else -> { drawOval(ink, e - Offset(ew, eh), Size(ew * 2, eh * 2)); drawCircle(Color.White, ew * .42f, e + Offset(-ew * .3f, -eh * .38f)); drawCircle(Color.White, ew * .2f, e + Offset(ew * .35f, eh * .35f)) }
        }
    }
    // Cheeks.
    if (k !in setOf(9, 13)) for (side in listOf(-1, 1)) drawOval(Color(0xFFFF7A9A).copy(alpha = if (happy) .55f else .35f), head + Offset(side * r * .62f - r * .14f, r * .14f), Size(r * .28f, r * .17f))

    // Noses, beaks, snouts and mouths.
    val mouth = head + Offset(0f, r * .42f)
    fun smile(at: Offset, w: Float) {
        if (happy) { val p = Path().apply { moveTo(at.x - w, at.y - w * .2f); quadraticTo(at.x, at.y - w * .1f, at.x + w, at.y - w * .2f); quadraticTo(at.x + w * .7f, at.y + w * 1.1f, at.x, at.y + w * 1.1f); quadraticTo(at.x - w * .7f, at.y + w * 1.1f, at.x - w, at.y - w * .2f); close() }
            drawPath(p, Color(0xFF8E2342)); drawOval(Color(0xFFFF7E93), at + Offset(-w * .45f, w * .45f), Size(w * .9f, w * .55f)) }
        else { drawArc(ink, 20f, 140f, false, at - Offset(w * .55f, w * .55f), Size(w * .55f, w * .55f), style = Stroke(r * .05f, cap = StrokeCap.Round))
            drawArc(ink, 20f, 140f, false, at - Offset(0f, w * .55f), Size(w * .55f, w * .55f), style = Stroke(r * .05f, cap = StrokeCap.Round)) }
    }
    when (k) {
        2 -> { for (side in listOf(-1, 1)) drawOval(lerp(f.light, Color.Black, .35f), head + Offset(side * r * .25f - r * .07f, r * .36f), Size(r * .14f, r * .1f)); smile(head + Offset(0f, r * .66f), r * .18f) }
        3 -> { for (side in listOf(-1, 1)) drawOval(f.deep, head + Offset(side * r * .12f - r * .06f, r * .26f), Size(r * .12f, r * .14f)); smile(head + Offset(0f, r * .66f), r * .16f) }
        4, 15 -> { val b = head + Offset(0f, r * .3f)
            if (happy) { totShape(totRoundPoly(listOf(b + Offset(-r * .3f, -r * .06f), b + Offset(0f, -r * .2f), b + Offset(r * .3f, -r * .06f)), .3f), f.inner, edge, b, r * .4f)
                totShape(totRoundPoly(listOf(b + Offset(-r * .26f, r * .06f), b + Offset(r * .26f, r * .06f), b + Offset(0f, r * .3f)), .3f), lerp(f.inner, Color(0xFFB34A00), .25f), edge, b, r * .4f) }
            else totShape(totRoundPoly(if (k == 4) listOf(b + Offset(-r * .32f, -r * .1f), b + Offset(r * .32f, -r * .1f), b + Offset(r * .2f, r * .14f), b + Offset(-r * .2f, r * .14f)) else listOf(b + Offset(-r * .18f, -r * .08f), b + Offset(r * .18f, -r * .08f), b + Offset(0f, r * .16f)), .3f), f.inner, edge, b, r * .4f) }
        9, 13 -> { val b = head + Offset(0f, r * .22f); totShape(totRoundPoly(listOf(b + Offset(-r * .16f, -r * .08f), b + Offset(r * .16f, -r * .08f), b + Offset(0f, r * .22f)), .3f), f.inner, edge, b, r * .3f)
            if (happy) drawArc(Color(0xFF8E2342), 0f, 180f, true, b + Offset(-r * .14f, r * .2f), Size(r * .28f, r * .18f)) }
        8 -> { val t0 = head + Offset(0f, r * .05f)
            val trunk = Path().apply { moveTo(t0.x - r * .2f, t0.y); cubicTo(t0.x - r * .22f, t0.y + r * .7f, t0.x + (if (happy) r * .1f else r * .3f), t0.y + r * (if (happy) .6f else 1.05f), t0.x + r * (if (happy) .55f else .5f), t0.y + r * (if (happy) .2f else .95f))
                lineTo(t0.x + r * (if (happy) .62f else .6f), t0.y + r * (if (happy) .38f else .78f)); cubicTo(t0.x + r * .2f, t0.y + r * (if (happy) .7f else .8f), t0.x + r * .2f, t0.y + r * .5f, t0.x + r * .2f, t0.y); close() }
            totShape(trunk, f.main, edge, t0, r * .9f); if (happy) smile(head + Offset(-r * .38f, r * .5f), r * .12f) }
        6 -> smile(head + Offset(0f, r * .12f), r * .42f)
        else -> {
            val nose = head + Offset(0f, when (k) { 1 -> r * .24f; 7, 11 -> r * .3f; 14 -> r * .3f; else -> r * .26f })
            val nc = when (k) { 0, 10 -> Color(0xFFFF7E9A); 7 -> Color(0xFF8A4A2A); 5 -> Color(0xFF8E6E5E); 12 -> Color(0xFF5A3620); else -> Color(0xFF2E2230) }
            totShape(totRoundPoly(listOf(nose + Offset(-r * .13f, -r * .07f), nose + Offset(r * .13f, -r * .07f), nose + Offset(0f, r * .09f)), .35f), nc, edge, nose, r * .2f)
            drawCircle(Color.White.copy(alpha = .6f), r * .035f, nose + Offset(-r * .04f, -r * .03f))
            smile(nose + Offset(0f, r * .2f), r * .16f)
            if (k == 10 && !happy) drawRoundRect(Color.White, nose + Offset(-r * .07f, r * .23f), Size(r * .14f, r * .12f), androidx.compose.ui.geometry.CornerRadius(r * .03f))
            if (k == 0 || k == 14) for (side in listOf(-1, 1)) for (j in -1..1) drawLine(ink.copy(alpha = .45f), nose + Offset(side * r * .3f, r * .08f + j * r * .07f), nose + Offset(side * r * .72f, j * r * .14f), r * .025f, StrokeCap.Round)
            if (k == 1 && happy) drawOval(Color(0xFFFF7E93), nose + Offset(-r * .09f, r * .35f), Size(r * .18f, r * .22f))
        }
    }
    // A shine on top of the head.
    drawOval(Color.White.copy(alpha = .35f), head + Offset(-r * .62f, -r * .78f), Size(r * .4f, r * .2f))
}

/** Kept pictures of every animal in every pose, so whole boards of animals stay light. */
internal fun DrawScope.putTotAnimal(sprites: MatchSprites, kind: Int, c: Offset, s: Float, pose: Int = 0, alpha: Float = 1f, turn: Float = 0f, squash: Float = 1f) {
    val px = (s * 1.25f).toInt().coerceIn(8, 720)
    val img = sprites.get("tot$kind/$pose", px) { drawTotAnimal(kind, Offset(px / 2f, px * .5f), px / 1.25f, pose) }
    if (turn == 0f && squash == 1f) putSprite(img, c, px.toFloat() * s * 1.25f / px, px.toFloat() * s * 1.25f / px, alpha)
    else rotate(turn, c + Offset(0f, s * .45f)) { putSprite(img, c + Offset(0f, s * .625f * (1f - squash)), s * 1.25f * (2f - squash), s * 1.25f * squash, alpha) }
}

/** The bright colours of the toys, for confetti. */
internal val TotRainbow = listOf(Color(0xFFFF5A6E), Color(0xFFFFA63D), Color(0xFFFFD84A), Color(0xFF6CCB5F), Color(0xFF3FB8F0), Color(0xFF8B6CF0), Color(0xFFFF7EC4))

/** Confetti in every colour from a point; [size] is about one piece of the board in pixels. */
internal fun Sparks.totConfetti(at: Offset, size: Float, n: Int = 3) { for ((i, c) in TotRainbow.withIndex()) if (i % 2 == 0 || n > 2) burst(at, c, size, n, .9f) }

/** A wooden toy box surface: warm, light by day, deeper at night, with a soft grain. */
internal fun DrawScope.drawTotWood(tl: Offset, area: Size, radius: Float, dark: Boolean, tone: Color = Color(0xFFE9B97A)) {
    val base = if (dark) lerp(tone, Color(0xFF2A1830), .45f) else tone
    val cr = androidx.compose.ui.geometry.CornerRadius(radius)
    drawRoundRect(Color.Black.copy(alpha = if (dark) .35f else .18f), tl + Offset(0f, radius * .25f), area, cr)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(base, Color.White, .18f), base, lerp(base, Color.Black, .12f)), tl.y, tl.y + area.height), tl, area, cr)
    val rng = kotlin.random.Random(9)
    for (i in 0 until 14) { val y = tl.y + area.height * (i + .5f) / 14f + (rng.nextFloat() - .5f) * radius * .3f
        drawLine(lerp(base, Color.Black, .10f).copy(alpha = .35f), Offset(tl.x + radius * .5f, y), Offset(tl.x + area.width - radius * .5f, y + (rng.nextFloat() - .5f) * radius * .4f), radius * .05f, StrokeCap.Round) }
    drawRoundRect(Color.White.copy(alpha = if (dark) .12f else .45f), tl, area, cr, style = Stroke(radius * .08f))
}

// ==================== THE GROWN-UPS' CORNER ====================

/** A small tile with a lock. Hold it for a second to open the grown-ups' corner; a quick tap only wiggles it. */
@Composable
internal fun TotLockTile(modifier: Modifier, onOpen: () -> Unit) {
    val fill = remember { Animatable(0f) }; val wiggle = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val open by rememberUpdatedState(onOpen)
    Surface(modifier.height(64.dp).semantics { contentDescription = "Grown-ups: hold to open the settings" }, shape = RoundedCornerShape(20.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(); var job: Job? = scope.launch { fill.animateTo(1f, tween(1100)); haptic.performHapticFeedback(HapticFeedbackType.LongPress); open(); fill.snapTo(0f) }
                val up = waitForUpOrCancellation()
                if (fill.value < 1f) { job?.cancel(); job = null; scope.launch { fill.animateTo(0f, tween(200)) }; if (up != null) scope.launch { wiggle.snapTo(1f); wiggle.animateTo(0f, tween(420)) } }
            }
        }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) { val k = fill.value; if (k > 0f) drawArc(Look.Accent, -90f, 360f * k, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) }
                    val w = wiggle.value
                    Icon(Icons.Rounded.Lock, null, Modifier.size(20.dp).graphicsLayer { rotationZ = sin(w * 3 * PI.toFloat()) * 14f * w }, tint = Look.Accent)
                }
                Text("Grown-ups", color = Look.Ink, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** The grown-ups' corner over the game: levels or endless, the size of endless, and whatever the game adds. */
@Composable
internal fun TotGrownUps(open: Boolean, store: TopGamesStore, game: VaultGame, endless: Boolean, daily: Boolean, pace: Int, onPace: (Int) -> Unit, onClose: () -> Unit, extra: @Composable ColumnScope.() -> Unit = {}) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("For grown-ups", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("Choose how the game plays.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                if (!daily) {
                    Text("Play", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    B5ModePills(listOf("Levels", "Endless"), if (endless) 1 else 0) { i -> if ((i == 1) != endless) { store.playTap(); store.setEndless(game.id, i == 1); onClose() } }
                }
                if (endless) {
                    Text("Endless size", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    CalmPacePills(pace) { p -> store.playTap(); onPace(p) }
                }
                extra()
            }
        }
    }
}

/** A big round picture button for small hands, drawn in code. */
@Composable
internal fun TotPictureButton(label: String, modifier: Modifier = Modifier, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit, picture: DrawScope.(on: Boolean) -> Unit) {
    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(onClick = onClick, enabled = enabled, interactionSource = touch, modifier = modifier.semantics { contentDescription = label + if (on) ", chosen" else "" }.pressSink(touch),
        shape = RoundedCornerShape(20.dp), color = if (on) Look.Plum else Look.Cream, shadowElevation = if (on) 2.dp else 5.dp, border = if (on) BorderStroke(2.dp, Color.White) else null) {
        Canvas(Modifier.fillMaxSize().padding(6.dp).graphicsLayer { alpha = if (enabled) 1f else .4f }) { picture(on) }
    }
}

/** A star, for progress and rewards. [fill] 0..1 lights it from grey to gold. */
internal fun DrawScope.drawTotStar(c: Offset, r: Float, fill: Float = 1f, turn: Float = 0f) {
    val pts = (0 until 10).map { i -> val a = (i * 36f - 90f + turn) * PI.toFloat() / 180f; val d = if (i % 2 == 0) r else r * .48f; c + Offset(cos(a) * d, sin(a) * d) }
    val p = totRoundPoly(pts, .18f); val gold = Color(0xFFFFC93C); val off = Color(0xFFD9CCE0)
    val col = lerp(off, gold, fill.coerceIn(0f, 1f))
    drawPath(p, Color.Black.copy(alpha = .18f), style = Stroke(r * .2f, join = StrokeJoin.Round)).also { translate(0f, r * .08f) { drawPath(p, lerp(col, Color(0xFF7A4A00), .35f)) } }
    drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .45f), col, lerp(col, Color(0xFFB36B00), .2f)), c - Offset(r * .3f, r * .35f), r * 1.2f))
    drawPath(p, lerp(col, Color(0xFF7A4A00), .45f), style = Stroke(r * .07f, join = StrokeJoin.Round))
    drawOval(Color.White.copy(alpha = .55f * fill.coerceIn(0f, 1f) + .15f), c + Offset(-r * .35f, -r * .45f), Size(r * .32f, r * .2f))
}

/** Waits [ms] of frame time, so a hint stays up as long as the board has actually been shown, however slow the frames come. */
internal suspend fun totFrameDelay(ms: Long) { val start = androidx.compose.runtime.withFrameNanos { it }; while (androidx.compose.runtime.withFrameNanos { it } - start < ms * 1_000_000L) Unit }
