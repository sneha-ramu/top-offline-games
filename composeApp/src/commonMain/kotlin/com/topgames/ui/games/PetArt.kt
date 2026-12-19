package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.topgames.core.games.Pet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// The pet, its food, hats and rooms. The pet is a round fluffy fox with big ears and a curled tail.

private val PetInk = Color(0xFF3A2238)
private val PetFur = Color(0xFFF59A4A); private val PetBelly = Color(0xFFFFF0DC)

/** How the pet looks right now. */
internal class PetLook(val mood: Float = 80f, val clean: Float = 90f, val asleep: Boolean = false, val munch: Boolean = false, val giggle: Boolean = false, val soap: Float = 0f, val hat: Int = -1, val look: Offset = Offset.Zero, val cheer: Boolean = false, val hungry: Boolean = false, val tired: Boolean = false)

/** The pet sitting with its feet at [f]; [s] is its height. [t] keeps it breathing and blinking. */
internal fun DrawScope.drawPet(f: Offset, s: Float, t: Float, l: PetLook) {
    val breathe = if (l.asleep) .025f * wave(t * .35f) else .015f * wave(t * .6f); val hop = if (l.cheer) abs(sin(t * 5f)) * s * .1f else 0f
    val squash = 1f + breathe; val base = f - Offset(0f, hop)
    shade(f, s * .36f * (1f - hop / s), s * .07f, .28f)
    withTransform({ scale(1f / squash * (2f - 1f / squash), squash, base) }) {
        // Tail curling round from behind.
        val wag = if (l.asleep) 0f else wave(t * (if (l.mood > 70f) 1.2f else .4f)) * (if (l.mood > 70f) 1f else .3f)
        val tb = base + Offset(s * .26f, -s * .16f); val tail = Path().apply { moveTo(tb.x - s * .05f, tb.y + s * .05f); cubicTo(tb.x + s * .3f, tb.y + s * .05f, tb.x + s * (.42f + wag * .05f), tb.y - s * .25f, tb.x + s * (.26f + wag * .08f), tb.y - s * .42f); cubicTo(tb.x + s * (.2f + wag * .06f), tb.y - s * .30f, tb.x + s * .18f, tb.y - s * .12f, tb.x - s * .02f, tb.y - s * .08f); close() }
        drawPath(tail, Brush.linearGradient(listOf(PetFur.warm(.15f), PetFur.dim(.15f)), tb, tb + Offset(s * .4f, -s * .4f))); drawCircle(PetBelly, s * .075f, tb + Offset(s * (.27f + wag * .08f), -s * .38f))
        // Body.
        val body = base - Offset(0f, s * .26f); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(PetFur.warm(.3f), PetFur, PetFur.dim(.22f)), body - Offset(s * .1f, s * .1f), s * .4f), body - Offset(s * .27f, s * .25f), Size(s * .54f, s * .52f))
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, PetBelly), body + Offset(-s * .03f, -s * .02f), s * .22f), body - Offset(s * .16f, s * .12f), Size(s * .32f, s * .36f))
        for (m in intArrayOf(-1, 1)) { val foot = base + Offset(m * s * .14f, -s * .035f); drawOval(PetFur.dim(.12f), foot - Offset(s * .09f, s * .055f), Size(s * .18f, s * .1f)); drawOval(PetBelly, foot - Offset(s * .055f, s * .03f), Size(s * .11f, s * .05f)) }
        val armUp = if (l.cheer) -s * .18f else if (l.munch) -s * .08f else 0f
        for (m in intArrayOf(-1, 1)) drawOval(PetFur.dim(.06f), body + Offset(m * s * .22f - s * .06f, -s * .02f + armUp), Size(s * .12f, s * .17f))
        // Head: big and round, ears up.
        val chew = if (l.munch) .027f * abs(sin(t * 14f)) else 0f
        val bob = if (l.asleep) .035f else if (l.giggle) .019f * sin(t * 18f) else .008f * sin(t * 2.6f)
        val head = base - Offset(0f, s * .64f) + Offset(l.look.x * s * .037f, s * (bob + chew + l.look.y * .024f))
        val droop = if (l.asleep || l.tired) .4f else if (l.mood < 45f) .25f else 0f
        for (m in intArrayOf(-1, 1)) { val ear = if (l.asleep) 0f else (.5f + .5f * sin(t * 1.91f + m)).let { it * it * it * it * .049f * sin(t * 14f) }
            val tip = head + Offset(m * s * (.28f + droop * .1f + ear), -s * (.36f - droop * .2f - abs(ear))); val e = Path().apply { moveTo(head.x + m * s * .08f, head.y - s * .2f); quadraticTo(tip.x - m * s * .02f, tip.y - s * .02f, tip.x, tip.y); quadraticTo(head.x + m * s * .32f, head.y - s * .12f, head.x + m * s * .27f, head.y - s * .02f); close() }
            drawPath(e, PetFur.dim(.05f)); val inner = Path().apply { moveTo(head.x + m * s * .12f, head.y - s * .18f); quadraticTo(tip.x - m * s * .03f, tip.y + s * .03f, tip.x - m * s * .015f, tip.y + s * .05f); quadraticTo(head.x + m * s * .26f, head.y - s * .1f, head.x + m * s * .23f, head.y - s * .05f); close() }; drawPath(inner, Color(0xFFFFC4C4))
            drawLine(PetInk, tip, tip + Offset(-m * s * .02f, s * .05f), s * .03f, StrokeCap.Round, alpha = .7f) }
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(PetFur.warm(.35f), PetFur, PetFur.dim(.2f)), head - Offset(s * .1f, s * .12f), s * .42f), head - Offset(s * .31f, s * .26f), Size(s * .62f, s * .5f))
        val muzzle = head + Offset(0f, s * .08f); drawOval(PetBelly, muzzle - Offset(s * .2f, s * .1f), Size(s * .4f, s * .21f))
        for (m in intArrayOf(-1, 1)) drawOval(Color(0xFFFF9AAE), head + Offset(m * s * .2f - s * .05f, s * .04f), Size(s * .1f, s * .05f), alpha = if (l.giggle || l.cheer) .8f else .45f)
        // Eyes: open and shiny, squeezed with giggles, shut when asleep, heavy when tired.
        val blinkCycle = (t + .8f) % 7.6f
        val blink = blinkCycle < .11f || blinkCycle in 4.1f..4.21f || blinkCycle in 4.36f..4.44f
        for (m in intArrayOf(-1, 1)) { val e = head + Offset(m * s * .12f, -s * .04f)
            when { l.asleep -> drawArc(PetInk, 20f, 140f, false, e - Offset(s * .055f, s * .04f), Size(s * .11f, s * .06f), style = Stroke(s * .022f, cap = StrokeCap.Round))
                l.giggle || l.cheer -> drawArc(PetInk, 200f, 140f, false, e - Offset(s * .055f, s * .02f), Size(s * .11f, s * .07f), style = Stroke(s * .025f, cap = StrokeCap.Round))
                blink -> drawLine(PetInk, e - Offset(s * .05f, 0f), e + Offset(s * .05f, 0f), s * .022f, StrokeCap.Round)
                else -> { val p = e + l.look * (s * .02f); drawOval(PetInk, p - Offset(s * .055f, s * .07f), Size(s * .11f, s * .14f)); drawCircle(Color.White, s * .025f, p + Offset(-s * .018f, -s * .03f)); drawCircle(Color.White, s * .011f, p + Offset(s * .02f, s * .025f))
                    if (l.tired) drawRect(PetFur.warm(.2f), p - Offset(s * .06f, s * .08f), Size(s * .12f, s * .055f))
                    if (l.mood < 40f) drawLine(PetInk, e + Offset(-m * s * .07f, -s * .1f), e + Offset(m * s * .02f, -s * .085f), s * .018f, StrokeCap.Round) } } }
        drawOval(PetInk, muzzle - Offset(s * .04f, s * .065f), Size(s * .08f, s * .05f)); drawCircle(Color.White, s * .012f, muzzle - Offset(s * .015f, s * .055f))
        when { l.munch -> { val o = abs(sin(t * 14f)); drawOval(Color(0xFF8A2A40), muzzle + Offset(-s * .04f, s * .0f), Size(s * .08f, s * (.025f + .04f * o))) }
            l.asleep -> drawOval(Color(0xFF8A2A40), muzzle + Offset(-s * .02f, s * .01f), Size(s * .04f, s * .03f), alpha = .7f)
            l.mood >= 55f || l.giggle -> { drawArc(Color(0xFF8A2A40), 0f, 180f, true, muzzle + Offset(-s * .06f, -s * .01f), Size(s * .12f, s * .09f)); drawOval(Color(0xFFFF8FA0), muzzle + Offset(-s * .03f, s * .035f), Size(s * .06f, s * .03f)) }
            else -> drawArc(PetInk, 200f, 140f, false, muzzle + Offset(-s * .05f, s * .02f), Size(s * .1f, s * .06f), style = Stroke(s * .018f, cap = StrokeCap.Round)) }
        if (l.hungry && !l.asleep && !l.munch) drawOval(Color(0xFFBFE8FF), muzzle + Offset(s * .04f, s * .03f), Size(s * .03f, s * .05f))
        // Mud from not being washed, and soap from the sponge.
        if (l.clean < 60f) { val k = (60f - l.clean) / 60f; for ((x, y) in listOf(-.18f to -.2f, .14f to -.3f, -.08f to -.5f, .2f to -.62f, -.22f to -.72f, .05f to -.15f)) drawOval(Color(0xFF8A6A4A), base + Offset(x * s - s * .04f, y * s), Size(s * .09f, s * .06f), alpha = .3f + .5f * k) }
        if (l.soap > 0f) { val n = (l.soap / 100f * 22).toInt(); for (i in 0 until n) { val a = i * 2.4f; val r = s * (.18f + (i % 4) * .05f); val c = base - Offset(0f, s * .45f) + Offset(cos(a) * r, sin(a) * r * 1.1f); drawCircle(Color.White, s * (.04f + (i % 3) * .015f), c, alpha = .9f); drawCircle(Color(0xFFBFE8FF), s * (.04f + (i % 3) * .015f), c, style = Stroke(s * .006f)) } }
        if (l.hat >= 0) drawPetHat(head - Offset(0f, s * .22f), s * .5f, l.hat)
    }
    if (l.asleep) for (k in 0..2) { val q = ((t * .35f + k / 3f) % 1f); drawPetZ(f + Offset(s * (.3f + q * .2f), -s * (.85f + q * .4f)), s * (.08f + q * .05f), 1f - q) }
}

/** A drawn letter Z, rising from a sleeping pet. */
private fun DrawScope.drawPetZ(c: Offset, s: Float, a: Float) { val p = Path().apply { moveTo(c.x - s, c.y - s); lineTo(c.x + s, c.y - s); lineTo(c.x - s, c.y + s); lineTo(c.x + s, c.y + s) }; drawPath(p, Color(0xFF7A6AC8), alpha = a.coerceIn(0f, 1f), style = Stroke(s * .35f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }

/** A hat to wear, sitting on the point [c]; [s] is about its width. */
internal fun DrawScope.drawPetHat(c: Offset, s: Float, kind: Int) {
    when (kind) {
        0 -> { val k = c + Offset(s * .3f, s * .05f); for (m in intArrayOf(-1, 1)) poly(Color(0xFFFF5A8A), k, k + Offset(m * s * .25f, -s * .14f), k + Offset(m * s * .25f, s * .14f)); ball(k, s * .07f, Color(0xFFFF7AA0)) }
        1 -> { drawArc(Brush.verticalGradient(listOf(Color(0xFF5AA8FF), Color(0xFF2A62C8)), c.y - s * .3f, c.y), 180f, 180f, true, c - Offset(s * .32f, s * .3f), Size(s * .64f, s * .6f)); drawRoundRect(Color(0xFF2A4A98), c + Offset(-s * .1f, -s * .04f), Size(s * .56f, s * .09f), CornerRadius(s * .05f)); ball(c - Offset(0f, s * .3f), s * .045f, Color.White) }
        2 -> for (k in 0..6) { val a = PI.toFloat() * (1.05f + k * .15f); val p = c + Offset(cos(a) * s * .36f, sin(a) * s * .14f + s * .06f); for (j in 0..4) { val b = j * 1.256f; drawCircle(listOf(Color(0xFFFF8FB3), Color(0xFFFFE27A), Color(0xFFB8A6FF))[k % 3], s * .045f, p + Offset(cos(b), sin(b)) * (s * .05f)) }; drawCircle(Color(0xFFFFB13B), s * .03f, p) }
        3 -> { poly(Brush.linearGradient(listOf(Color(0xFF8FDCF7), Color(0xFFB8A6FF)), c - Offset(s * .2f, 0f), c + Offset(s * .2f, -s * .6f)), c + Offset(-s * .2f, s * .04f), c + Offset(0f, -s * .58f), c + Offset(s * .2f, s * .04f)); for (k in 0..2) drawCircle(Color(0xFFFFE27A), s * .035f, c + Offset(-s * .08f + k * s * .08f, -s * .1f - k * s * .12f)); ball(c - Offset(0f, s * .6f), s * .07f, Color(0xFFFF5A8A)) }
        4 -> { drawArc(Brush.verticalGradient(listOf(Color(0xFFFF7A6A), Color(0xFFD8423A)), c.y - s * .35f, c.y), 180f, 180f, true, c - Offset(s * .34f, s * .36f), Size(s * .68f, s * .72f)); drawRoundRect(Color(0xFFFFF0DC), c + Offset(-s * .36f, -s * .06f), Size(s * .72f, s * .12f), CornerRadius(s * .06f)); ball(c - Offset(0f, s * .38f), s * .1f, Color(0xFFFFF0DC)) }
        5 -> { val p = Path().apply { moveTo(c.x - s * .45f, c.y + s * .02f); quadraticTo(c.x - s * .3f, c.y - s * .45f, c.x, c.y - s * .4f); quadraticTo(c.x + s * .3f, c.y - s * .45f, c.x + s * .45f, c.y + s * .02f); quadraticTo(c.x, c.y - s * .1f, c.x - s * .45f, c.y + s * .02f); close() }; drawPath(p, Color(0xFF2E2840)); drawCircle(Color.White, s * .07f, c - Offset(0f, s * .22f)); for (m in intArrayOf(-1, 1)) drawLine(Color.White, c - Offset(0f, s * .14f), c - Offset(-m * s * .07f, s * .08f), s * .025f, StrokeCap.Round) }
        6 -> { poly(Brush.linearGradient(listOf(Color(0xFF6A5ACD), Color(0xFF3A2A8A)), c, c - Offset(0f, s * .7f)), c + Offset(-s * .3f, s * .02f), c + Offset(s * .1f, -s * .72f), c + Offset(s * .3f, s * .02f)); drawOval(Color(0xFF3A2A8A), c - Offset(s * .42f, s * .06f), Size(s * .84f, s * .14f)); star(c - Offset(-s * .02f, s * .3f), s * .07f, Color(0xFFFFE27A)); star(c - Offset(s * .08f, s * .48f), s * .045f, Color(0xFFFFE27A)) }
        else -> { val p = Path().apply { moveTo(c.x - s * .28f, c.y + s * .04f); lineTo(c.x - s * .32f, c.y - s * .3f); lineTo(c.x - s * .14f, c.y - s * .14f); lineTo(c.x, c.y - s * .36f); lineTo(c.x + s * .14f, c.y - s * .14f); lineTo(c.x + s * .32f, c.y - s * .3f); lineTo(c.x + s * .28f, c.y + s * .04f); close() }; drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFE8A82A)), c.y - s * .36f, c.y)); for (k in -1..1) drawCircle(listOf(Color(0xFFFF5A7A), Color(0xFF5AC8FF), Color(0xFF6BD86B))[k + 1], s * .04f, c + Offset(k * s * .14f, -s * .05f)) }
    }
}

/** One of the five foods, or a falling thing in Catch: 0 apple, 1 soup, 2 cookie, 3 milk, 4 cake; 10 golden star; 11 old boot. */
internal fun DrawScope.drawPetFood(c: Offset, s: Float, kind: Int) {
    when (kind) {
        0 -> { ball(c, s * .3f, Color(0xFFE8423A)); drawLine(Color(0xFF6B4A2A), c - Offset(0f, s * .28f), c - Offset(-s * .03f, s * .4f), s * .05f, StrokeCap.Round); drawOval(Color(0xFF6BC85A), c + Offset(s * .03f, -s * .44f), Size(s * .2f, s * .1f)) }
        1 -> { drawArc(Brush.verticalGradient(listOf(Color(0xFFFFF6E9), Color(0xFFD8C8B8)), c.y, c.y + s * .3f), 0f, 180f, true, c - Offset(s * .38f, s * .2f), Size(s * .76f, s * .5f)); drawOval(Color(0xFFFF9A3C), c - Offset(s * .34f, s * .1f), Size(s * .68f, s * .2f)); for (k in 0..2) drawCircle(Color(0xFFFFD45E), s * .04f, c + Offset(-s * .15f + k * s * .15f, -s * .01f)); for (k in 0..1) drawLine(Color.White, c + Offset(-s * .08f + k * s * .16f, -s * .2f), c + Offset(-s * .05f + k * s * .16f, -s * .38f), s * .03f, StrokeCap.Round, alpha = .6f) }
        2 -> { ball(c, s * .3f, Color(0xFFD89A5A)); for ((x, y) in listOf(-.1f to -.1f, .12f to -.02f, -.02f to .12f, .08f to -.16f)) drawCircle(Color(0xFF5A3420), s * .045f, c + Offset(x * s, y * s)) }
        3 -> { drawRoundRect(Brush.horizontalGradient(listOf(Color.White, Color(0xFFDCE8F4)), c.x - s * .2f, c.x + s * .2f), c - Offset(s * .2f, s * .3f), Size(s * .4f, s * .6f), CornerRadius(s * .08f)); drawRect(Color(0xFF5AA8FF), c - Offset(s * .2f, s * .05f), Size(s * .4f, s * .16f)); poly(Color(0xFFDCE8F4), c - Offset(s * .2f, s * .3f), c - Offset(0f, s * .45f), c + Offset(s * .2f, -s * .3f)) }
        4 -> { drawRoundRect(Color(0xFFFFE0B8), c - Offset(s * .32f, s * .1f), Size(s * .64f, s * .36f), CornerRadius(s * .06f)); drawRoundRect(Color(0xFFFF8FB3), c - Offset(s * .34f, s * .2f), Size(s * .68f, s * .16f), CornerRadius(s * .08f)); for (k in 0..3) drawCircle(Color(0xFFFF8FB3), s * .06f, c + Offset(-s * .24f + k * s * .16f, -s * .04f)); ball(c - Offset(0f, s * .28f), s * .08f, Color(0xFFE8233A)) }
        10 -> { star(c, s * .34f, Color(0xFFFFD45E)); star(c - Offset(s * .04f, s * .04f), s * .14f, Color(0xFFFFF6B0)) }
        else -> { drawRoundRect(Color(0xFF7A5A40), c - Offset(s * .1f, s * .3f), Size(s * .22f, s * .4f), CornerRadius(s * .05f)); drawRoundRect(Color(0xFF6A4A30), c + Offset(-s * .1f, s * .02f), Size(s * .42f, s * .18f), CornerRadius(s * .08f)); for (k in 0..2) drawLine(Color(0xFF9AB86A), c + Offset(s * (.05f + k * .1f), s * .0f), c + Offset(s * (.08f + k * .1f), -s * .12f), s * .02f, StrokeCap.Round) }
    }
}

/** A butterfly for the garden. [t] flaps the wings. */
internal fun DrawScope.drawPetFly(c: Offset, s: Float, t: Float, hue: Int) {
    val col = listOf(Color(0xFFFF8FB3), Color(0xFF8FDCF7), Color(0xFFFFD45E))[hue % 3]; val f = .3f + .7f * abs(sin(t * 9f))
    for (m in intArrayOf(-1, 1)) { drawOval(col, Offset(c.x + (if (m < 0) -s * .5f * f else 0f), c.y - s * .4f), Size(s * .5f * f, s * .45f)); drawOval(col.dim(.15f), Offset(c.x + (if (m < 0) -s * .35f * f else 0f), c.y), Size(s * .35f * f, s * .3f)) }
    drawOval(PetInk, c - Offset(s * .04f, s * .35f), Size(s * .08f, s * .65f))
}

/** A bubble for the Bubbles game; a gold one is worth three. */
internal fun DrawScope.drawPetBubble(c: Offset, r: Float, gold: Boolean, gone: Float) {
    if (gone >= 0f) { val q = (gone / .3f).coerceIn(0f, 1f); for (k in 0..7) { val a = k * .785f; drawCircle(if (gold) Color(0xFFFFE27A) else Color.White, r * .12f * (1f - q), c + Offset(cos(a), sin(a)) * (r * (1f + q * .6f)), alpha = 1f - q) }; return }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .05f), (if (gold) Color(0xFFFFD45E) else Color(0xFF9AD8FF)).copy(alpha = .45f)), c, r), r, c); drawCircle(Color.White, r, c, alpha = .75f, style = Stroke(r * .06f))
    drawOval(Color.White.copy(alpha = .8f), c - Offset(r * .55f, r * .6f), Size(r * .4f, r * .25f)); if (gold) star(c, r * .4f, Color(0xFFFFD45E))
}

// ==================== ROOMS ====================

/** The room behind the pet, filling the whole area; [floor] is where the floor begins, as a share of the height. */
internal fun DrawScope.drawPetRoom(room: Int, floor: Float, night: Boolean, asleep: Boolean) {
    val w = size.width; val h = size.height; val fy = h * floor; val u = minOf(w, h) / 10f
    if (room == Pet.GARDEN) { drawRect(Brush.verticalGradient(listOf(Color(0xFF8FD3F5), Color(0xFFD8F1FA)), 0f, fy)); drawCircle(Color(0xFFFFF0A0), u * 1.1f, Offset(w * .82f, h * .14f), alpha = .9f); puffyCloud(Offset(w * .25f, h * .14f), u * 1.6f); puffyCloud(Offset(w * .6f, h * .24f), u * 1.1f)
        for (k in 0..4) drawCircle(Color(0xFF8CC86A).dim(.08f * (k % 2)), u * 2.4f, Offset(w * (k / 4f), fy + u * .8f)); drawRect(Brush.verticalGradient(listOf(Color(0xFF8CCB5E), Color(0xFF6FB04E)), fy, h), Offset(0f, fy), Size(w, h - fy))
        for (k in 0 until (w / (u * .7f)).toInt() + 1) { val x = k * u * .7f; drawRoundRect(Color(0xFFFFF6E9), Offset(x, fy - u * 1.3f), Size(u * .38f, u * 1.4f), CornerRadius(u * .19f)); drawRoundRect(Color(0xFFE8DCC8), Offset(x + u * .3f, fy - u * 1.3f), Size(u * .08f, u * 1.4f)) }
        drawRect(Color(0xFFFFF6E9), Offset(0f, fy - u * 1.0f), Size(w, u * .14f)); drawRect(Color(0xFFFFF6E9), Offset(0f, fy - u * .45f), Size(w, u * .14f))
        drawTree(Offset(w * .12f, fy + u * .6f), u * 3.2f, 2); drawBush(Offset(w * .9f, fy + u * .3f), u * 1.6f, Color(0xFF5FA84A), Color(0xFFFF8FB3))
        for (k in 0..14) { val p = Offset(w * ((k * 37 % 100) / 100f), fy + (h - fy) * ((k * 53 % 90) / 100f + .05f)); for (j in 0..4) { val a = j * 1.256f; drawCircle(listOf(Color.White, Color(0xFFFFE27A), Color(0xFFFF9CC0))[k % 3], u * .07f, p + Offset(cos(a), sin(a)) * (u * .09f)) }; drawCircle(Color(0xFFFFB13B), u * .05f, p) }
        if (night) nightVeil(); return }
    val wall = listOf(Color(0xFFFFE9C8), Color(0xFFD8F0F4), Color(0xFFF4E2FF), Color(0xFFDCE2FF))[room]; val stripe = listOf(Color(0xFFFFDDB0), Color(0xFFC4E6EE), Color(0xFFEAD2FA), Color(0xFFCCD4F8))[room]
    drawRect(wall, size = Size(w, fy)); if (room == Pet.BATH) { var y = 0f; while (y < fy) { var x = if (((y / (u * .8f)).toInt()) % 2 == 0) 0f else u * .4f; while (x < w) { drawRoundRect(stripe, Offset(x + u * .03f, y + u * .03f), Size(u * .74f, u * .74f), CornerRadius(u * .1f)); x += u * .8f }; y += u * .8f } }
    else { var x = u * .2f; while (x < w) { drawRect(stripe, Offset(x, 0f), Size(u * .5f, fy)); x += u * 1.2f } }
    drawRect(Color.White.copy(alpha = .6f), Offset(0f, fy - u * .35f), Size(w, u * .35f)); drawRect(wall.dim(.15f), Offset(0f, fy - u * .05f), Size(w, u * .05f))
    val fl = listOf(Color(0xFFD8A06A), Color(0xFFE8E2D8), Color(0xFFC8A0D8), Color(0xFFB88A6A))[room]; drawRect(Brush.verticalGradient(listOf(fl.warm(.15f), fl.dim(.12f)), fy, h), Offset(0f, fy), Size(w, h - fy))
    if (room != Pet.BATH) { var y = fy + u * .35f; var k = 0; while (y < h) { drawLine(fl.dim(.2f), Offset(0f, y), Offset(w, y), u * .02f, alpha = .5f); var x = (k % 2) * u * 1.3f; while (x < w) { drawLine(fl.dim(.2f), Offset(x, y - u * (.35f + k * .06f)), Offset(x, y), u * .02f, alpha = .4f); x += u * 2.6f }; y += u * (.35f + k * .06f); k++ } }
    // A window on every wall.
    val win = Offset(w * .74f, fy * .42f); val ww = u * 2.2f; val outside = if (night || asleep) listOf(Color(0xFF2A2A6A), Color(0xFF5A4A9A)) else listOf(Color(0xFF8FD3F5), Color(0xFFD8F1FA))
    drawRoundRect(Color.White, win - Offset(ww / 2 + u * .12f, ww / 2 + u * .12f), Size(ww + u * .24f, ww + u * .24f), CornerRadius(u * .2f)); drawRoundRect(Brush.verticalGradient(outside, win.y - ww / 2, win.y + ww / 2), win - Offset(ww / 2, ww / 2), Size(ww, ww), CornerRadius(u * .12f))
    if (night || asleep) { drawCircle(Color(0xFFFFF6C0), u * .35f, win + Offset(ww * .2f, -ww * .2f)); drawCircle(outside[0], u * .3f, win + Offset(ww * .28f, -ww * .26f)); for (k in 0..3) star(win + Offset(-ww * .3f + k * u * .4f, ww * (.1f - (k % 2) * .25f)), u * .07f, Color.White) } else puffyCloud(win + Offset(-ww * .1f, -ww * .1f), u * .6f)
    drawLine(Color.White, win - Offset(0f, ww / 2), win + Offset(0f, ww / 2), u * .1f); drawLine(Color.White, win - Offset(ww / 2, 0f), win + Offset(ww / 2, 0f), u * .1f)
    when (room) {
        Pet.KITCHEN -> { val c = Offset(w * .08f, fy); drawRoundRect(Color(0xFFFFF6E9), c - Offset(0f, u * 2.2f), Size(u * 2.2f, u * 2.2f), CornerRadius(u * .1f)); drawRoundRect(Color(0xFFE8D8C0), c - Offset(-u * .1f, u * 2.4f), Size(u * 2.4f, u * .25f), CornerRadius(u * .08f))
            for (k in 0..1) { drawRoundRect(Color(0xFFF0E2CC), c + Offset(u * (.15f + k * 1.05f), -u * 1.9f), Size(u * .9f, u * 1.7f), CornerRadius(u * .08f)); drawCircle(Color(0xFFB89A6A), u * .06f, c + Offset(u * (.95f + k * .1f), -u * 1.1f)) }
            drawRoundRect(Color(0xFFFFFFFF), Offset(w * .3f, fy - u * 3.4f), Size(u * 1.4f, u * 3.4f), CornerRadius(u * .25f)); drawLine(Color(0xFFDCE2E8), Offset(w * .3f, fy - u * 2.2f), Offset(w * .3f + u * 1.4f, fy - u * 2.2f), u * .04f); for (k in 0..1) drawRoundRect(Color(0xFFB8C4D0), Offset(w * .3f + u * 1.15f, fy - u * (3.1f - k * 1.2f)), Size(u * .08f, u * .6f), CornerRadius(u * .04f))
            drawPetFood(Offset(w * .3f + u * .7f, fy - u * 3.65f), u * .7f, 0) }
        Pet.BATH -> { val c = Offset(w * .2f, fy + u * .2f); drawRoundRect(Color(0xFFFFFFFF), c - Offset(u * 1.6f, u * 1.4f), Size(u * 3.2f, u * 1.5f), CornerRadius(u * .7f)); drawRoundRect(Color(0xFF9AD8FF), c - Offset(u * 1.4f, u * 1.35f), Size(u * 2.8f, u * .35f), CornerRadius(u * .2f)); for (m in intArrayOf(-1, 1)) drawCircle(Color(0xFFD8DCE2), u * .16f, c + Offset(m * u * 1.2f, u * .15f))
            for (k in 0..4) drawCircle(Color.White, u * (.2f + k % 2 * .08f), c + Offset(-u + k * u * .5f, -u * 1.4f), alpha = .9f); drawLine(Color(0xFFB8C4D0), c + Offset(u * 1.3f, -u * 1.4f), c + Offset(u * 1.3f, -u * 3.4f), u * .1f, StrokeCap.Round); drawArc(Color(0xFFB8C4D0), 180f, 90f, false, c + Offset(u * .5f, -u * 3.8f), Size(u * 1.6f, u * .8f), style = Stroke(u * .1f, cap = StrokeCap.Round)); drawOval(Color(0xFF9AA8B8), c + Offset(u * .2f, -u * 3.5f), Size(u * .6f, u * .25f))
            drawRoundRect(Color(0xFFFFE27A), Offset(w * .86f, fy - u * .5f), Size(u * .9f, u * .5f), CornerRadius(u * .25f)); drawCircle(Color(0xFFFFE27A), u * .25f, Offset(w * .86f + u * .7f, fy - u * .65f)); drawCircle(PetInk, u * .04f, Offset(w * .86f + u * .75f, fy - u * .7f)); poly(Color(0xFFFF9A3C), Offset(w * .86f + u * .9f, fy - u * .65f), Offset(w * .86f + u * 1.1f, fy - u * .6f), Offset(w * .86f + u * .9f, fy - u * .55f)) }
        Pet.PLAYROOM -> { drawOval(Color(0xFFFF8FB3).copy(alpha = .5f), Offset(w * .1f, fy + (h - fy) * .35f), Size(w * .8f, (h - fy) * .5f)); drawOval(Color(0xFFFFE27A).copy(alpha = .5f), Offset(w * .2f, fy + (h - fy) * .45f), Size(w * .6f, (h - fy) * .3f))
            val sh = Offset(w * .06f, fy * .3f); drawRoundRect(Color(0xFFB88A6A), sh, Size(u * 2.6f, u * .18f), CornerRadius(u * .06f)); for (k in 0..2) drawRoundRect(listOf(Color(0xFFE8423A), Color(0xFF3A8FD8), Color(0xFF6BC85A))[k], sh + Offset(u * (.2f + k * .7f), -u * .9f), Size(u * .5f, u * .9f), CornerRadius(u * .06f))
            for (k in 0..2) { val b = Offset(w * .12f + k * u * .8f, fy + u * .2f); drawRoundRect(listOf(Color(0xFFFFD45E), Color(0xFF8FDCF7), Color(0xFFFF8FB3))[k], b - Offset(0f, u * .7f), Size(u * .7f, u * .7f), CornerRadius(u * .08f)) }
            drawRoundRect(Color(0xFF8FDCF7), Offset(w * .12f + u * .4f, fy - u * 1.2f), Size(u * .7f, u * .7f), CornerRadius(u * .08f)); ball(Offset(w * .86f, fy + u * .1f), u * .55f, Color(0xFFE8423A)); drawArc(Color.White, -30f, 120f, false, Offset(w * .86f - u * .55f, fy + u * .1f - u * .55f), Size(u * 1.1f, u * 1.1f), style = Stroke(u * .1f)) }
        else -> { val b = Offset(w * .03f, fy + u * .3f); drawRoundRect(Color(0xFF9A6A4A), b - Offset(0f, u * 2.6f), Size(u * .3f, u * 2.6f), CornerRadius(u * .1f)); drawRoundRect(Color(0xFFB88AE8), b - Offset(-u * .2f, u * 1.4f), Size(u * 3.2f, u * 1.1f), CornerRadius(u * .3f)); drawRoundRect(Color.White, b - Offset(-u * .3f, u * 1.75f), Size(u * 1.1f, u * .55f), CornerRadius(u * .25f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFB8D8), Color(0xFFE88AB8)), b.y - u * 1.6f, b.y), b - Offset(-u * 1.2f, u * 1.6f), Size(u * 2.3f, u * 1.0f), CornerRadius(u * .3f)); for (k in 0..2) star(b + Offset(u * (1.6f + k * .6f), -u * 1.1f), u * .1f, Color.White)
            val lamp = Offset(w * .88f, fy); drawLine(Color(0xFF9A6A4A), lamp, lamp - Offset(0f, u * 1.8f), u * .1f); poly(Color(0xFFFFE27A), lamp - Offset(u * .5f, u * 1.6f), lamp - Offset(u * .25f, u * 2.4f), lamp - Offset(-u * .25f, u * 2.4f), lamp - Offset(-u * .5f, u * 1.6f))
            if (night || asleep) lampGlow(lamp - Offset(0f, u * 2f), u * 2.5f, .45f) }
    }
    if (night || asleep) { nightVeil(); if (room == Pet.BEDROOM) lampGlow(Offset(w * .88f, fy - u * 2f), u * 3f, .5f) }
}
