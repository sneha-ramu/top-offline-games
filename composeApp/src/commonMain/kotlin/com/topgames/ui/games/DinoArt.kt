package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/*
 * The dinosaurs of Dino Dig, drawn from one plan per kind, so the bones and the living animal always line up.
 * Every plan sits in a box one unit wide and .75 tall, facing right, with its feet on the ground at .72.
 */

/** The plan of one kind of dinosaur. [spine] runs from the tip of the tail to where the head starts. */
internal class DinoPlan(
    val spine: List<Offset>, val widths: List<Float>, val hip: Int, val shoulder: Int,
    val head: Offset, val headR: Float,
    val backLeg: List<Offset>, val backW: Float, val frontLeg: List<Offset>, val frontW: Float,
    val skin: Color, val belly: Color, val mark: Color, val extra: Color
)

internal val DinoPlans: List<DinoPlan> = listOf(
    // 0: big-head rex.
    DinoPlan(listOf(Offset(.04f, .36f), Offset(.16f, .38f), Offset(.28f, .41f), Offset(.42f, .44f), Offset(.52f, .42f), Offset(.6f, .37f), Offset(.67f, .29f)),
        listOf(.012f, .035f, .062f, .12f, .125f, .1f, .07f), 3, 5, Offset(.77f, .25f), .1f,
        listOf(Offset(.43f, .47f), Offset(.48f, .6f), Offset(.42f, .705f)), .052f, listOf(Offset(.62f, .42f), Offset(.67f, .48f), Offset(.71f, .46f)), .018f,
        Color(0xFF6CC24A), Color(0xFFFFF1B8), Color(0xFF4A9A34), Color(0xFF4A9A34)),
    // 1: long-neck.
    DinoPlan(listOf(Offset(.02f, .53f), Offset(.12f, .5f), Offset(.24f, .45f), Offset(.36f, .4f), Offset(.47f, .36f), Offset(.58f, .38f), Offset(.66f, .28f), Offset(.72f, .17f), Offset(.77f, .09f)),
        listOf(.01f, .03f, .07f, .14f, .15f, .13f, .06f, .045f, .04f), 3, 5, Offset(.83f, .075f), .055f,
        listOf(Offset(.36f, .48f), Offset(.37f, .6f), Offset(.36f, .705f)), .046f, listOf(Offset(.57f, .47f), Offset(.58f, .6f), Offset(.58f, .705f)), .043f,
        Color(0xFF6FA8E8), Color(0xFFE3F2FF), Color(0xFF4A82C8), Color(0xFF4A82C8)),
    // 2: three-horn.
    DinoPlan(listOf(Offset(.05f, .46f), Offset(.14f, .45f), Offset(.24f, .44f), Offset(.36f, .42f), Offset(.48f, .4f), Offset(.6f, .44f), Offset(.66f, .46f)),
        listOf(.012f, .04f, .08f, .14f, .15f, .13f, .1f), 3, 5, Offset(.76f, .46f), .1f,
        listOf(Offset(.36f, .5f), Offset(.38f, .61f), Offset(.36f, .705f)), .052f, listOf(Offset(.6f, .52f), Offset(.6f, .62f), Offset(.62f, .705f)), .046f,
        Color(0xFFFF9B48), Color(0xFFFFE9C8), Color(0xFFE07428), Color(0xFFFFC23D)),
    // 3: plate-back.
    DinoPlan(listOf(Offset(.03f, .42f), Offset(.14f, .41f), Offset(.25f, .41f), Offset(.36f, .42f), Offset(.48f, .38f), Offset(.6f, .46f), Offset(.69f, .53f)),
        listOf(.012f, .035f, .07f, .13f, .14f, .11f, .06f), 3, 5, Offset(.765f, .55f), .062f,
        listOf(Offset(.37f, .5f), Offset(.38f, .61f), Offset(.36f, .705f)), .047f, listOf(Offset(.6f, .52f), Offset(.61f, .62f), Offset(.62f, .705f)), .042f,
        Color(0xFF52BFA6), Color(0xFFDDF7EE), Color(0xFF2F9A82), Color(0xFFFF8A3D)),
    // 4: swift runner.
    DinoPlan(listOf(Offset(.02f, .3f), Offset(.12f, .33f), Offset(.26f, .38f), Offset(.4f, .42f), Offset(.48f, .41f), Offset(.55f, .37f), Offset(.6f, .29f)),
        listOf(.01f, .025f, .045f, .085f, .085f, .07f, .045f), 3, 5, Offset(.68f, .25f), .07f,
        listOf(Offset(.41f, .46f), Offset(.46f, .58f), Offset(.42f, .705f)), .042f, listOf(Offset(.56f, .4f), Offset(.6f, .46f), Offset(.65f, .45f)), .017f,
        Color(0xFFFFC93C), Color(0xFFFFF6D8), Color(0xFFE08A1E), Color(0xFFE08A1E)),
    // 5: club-tail.
    DinoPlan(listOf(Offset(.05f, .48f), Offset(.15f, .5f), Offset(.25f, .5f), Offset(.36f, .48f), Offset(.49f, .46f), Offset(.62f, .5f), Offset(.69f, .53f)),
        listOf(.02f, .03f, .06f, .14f, .15f, .13f, .07f), 3, 5, Offset(.76f, .545f), .065f,
        listOf(Offset(.37f, .56f), Offset(.38f, .64f), Offset(.37f, .705f)), .047f, listOf(Offset(.61f, .58f), Offset(.62f, .65f), Offset(.63f, .705f)), .042f,
        Color(0xFFD8845A), Color(0xFFF7DEC4), Color(0xFFA85A36), Color(0xFFA85A36)),
    // 6: sky glider.
    DinoPlan(listOf(Offset(.38f, .46f), Offset(.43f, .45f), Offset(.48f, .43f), Offset(.52f, .41f), Offset(.56f, .38f), Offset(.6f, .32f)),
        listOf(.008f, .02f, .042f, .05f, .045f, .03f), 2, 4, Offset(.665f, .275f), .05f,
        listOf(Offset(.48f, .46f), Offset(.49f, .53f), Offset(.47f, .58f)), .014f, listOf(Offset(.56f, .39f), Offset(.58f, .46f), Offset(.6f, .5f)), .012f,
        Color(0xFFFF8FB8), Color(0xFFFFE4EE), Color(0xFFE0608E), Color(0xFFFFB3CF)),
    // 7: crest-head.
    DinoPlan(listOf(Offset(.04f, .42f), Offset(.15f, .42f), Offset(.27f, .43f), Offset(.38f, .44f), Offset(.48f, .42f), Offset(.57f, .42f), Offset(.64f, .34f), Offset(.69f, .265f)),
        listOf(.012f, .035f, .07f, .12f, .125f, .1f, .06f, .05f), 3, 5, Offset(.745f, .22f), .062f,
        listOf(Offset(.39f, .5f), Offset(.43f, .61f), Offset(.38f, .705f)), .046f, listOf(Offset(.58f, .48f), Offset(.6f, .57f), Offset(.63f, .64f)), .024f,
        Color(0xFF3FB8B0), Color(0xFFDDF6F2), Color(0xFF238A84), Color(0xFFFF6A5A))
)

internal val DinoBone = Color(0xFFF4E8CC)
private val DinoBoneEdge = Color(0xFF8E6B48)
private val DinoInk = Color(0xFF2A1830)

private fun dinoNorm(a: Offset): Offset { val l = a.getDistance(); return if (l < 1e-5f) Offset(1f, 0f) else a / l }
private fun dinoTangent(p: List<Offset>, i: Int): Offset = dinoNorm(p[(i + 1).coerceAtMost(p.lastIndex)] - p[(i - 1).coerceAtLeast(0)])

/** The outline of the body: along the top of the spine, round the neck end and back under the belly. */
private fun dinoBodyPath(d: DinoPlan, o: Offset, u: Float, sway: Float): Path {
    val pts = dinoSwayed(d, sway)
    val up = ArrayList<Offset>(); val down = ArrayList<Offset>()
    for (i in pts.indices) { val t = dinoTangent(pts, i); val n = Offset(-t.y, t.x); val w = d.widths[i]
        up += o + (pts[i] - n * w) * u; down += o + (pts[i] + n * w * 1.08f) * u }
    return Path().apply {
        moveTo(up[0].x, up[0].y)
        for (i in 1 until up.size) { val m = (up[i - 1] + up[i]) / 2f; quadraticTo(up[i - 1].x, up[i - 1].y, m.x, m.y) }
        val end = o + pts.last() * u; val last = up.last(); quadraticTo(last.x, last.y, (last.x + end.x) / 2f + (end.x - last.x) * .6f, (last.y + down.last().y) / 2f)
        lineTo(down.last().x, down.last().y)
        for (i in down.lastIndex - 1 downTo 0) { val m = (down[i + 1] + down[i]) / 2f; quadraticTo(down[i + 1].x, down[i + 1].y, m.x, m.y) }
        lineTo(down[0].x, down[0].y); close()
    }
}

/** The spine with the tail swung a little by [sway] (in degrees at the tip). */
private fun dinoSwayed(d: DinoPlan, sway: Float): List<Offset> {
    if (sway == 0f) return d.spine
    val hip = d.spine[d.hip]
    return d.spine.mapIndexed { i, p -> if (i >= d.hip) p else { val k = (d.hip - i).toFloat() / d.hip; val a = sway * k * PI.toFloat() / 180f; val v = p - hip; hip + Offset(v.x * cos(a) - v.y * sin(a), v.x * sin(a) + v.y * cos(a)) } }
}

private fun DrawScope.dinoLimb(pts: List<Offset>, o: Offset, u: Float, w: Float, col: Color, foot: Boolean) {
    val p = pts.map { o + it * u }
    val path = Path().apply { moveTo(p[0].x, p[0].y); quadraticTo(p[1].x, p[1].y, (p[1].x + p[2].x) / 2f, (p[1].y + p[2].y) / 2f); lineTo(p[2].x, p[2].y) }
    drawPath(path, lerp(col, DinoInk, .45f).copy(alpha = .5f), style = Stroke(w * u * 2.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, col, style = Stroke(w * u * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, lerp(col, Color.White, .22f), style = Stroke(w * u * .7f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .45f)
    if (foot) { val f = p[2]; drawOval(lerp(col, Color.Black, .08f), f - Offset(w * u * 1.1f, w * u * .55f) + Offset(w * u * .5f, 0f), Size(w * u * 2.4f, w * u * 1.1f))
        for (k in 0..2) drawCircle(Color.White.copy(alpha = .85f), w * u * .22f, f + Offset(w * u * (.75f + k * .5f), w * u * .25f)) }
}

/**
 * The living dinosaur. [o] is the top left of its box and [u] pixels one unit. [blink] closes its eyes, [roar] 0..1 opens its
 * mouth, [sway] swings the tail.
 */
internal fun DrawScope.drawDinoAlive(kind: Int, o: Offset, u: Float, blink: Boolean = false, roar: Float = 0f, sway: Float = 0f, tint: Color? = null) {
    val d = DinoPlans[kind.mod(DinoPlans.size)]; val skin = tint ?: d.skin; val far = lerp(skin, DinoInk, .22f)
    drawToyShadow(o + Offset(.45f * u, .715f * u), .62f * u, .05f * u, .25f)
    // Wings go behind everything.
    if (kind == 6) dinoWings(d, o, u, skin, sway, false)
    // The far legs, a little darker and behind.
    dinoLimb(d.backLeg.map { it + Offset(.035f, -.012f) }, o, u, d.backW * .9f, far, true)
    dinoLimb(d.frontLeg.map { it + Offset(.035f, -.012f) }, o, u, d.frontW * .9f, far, kind != 0 && kind != 4 && kind != 6)
    // Plates behind the back.
    if (kind == 3) dinoPlates(d, o, u, d.extra, false)
    val body = dinoBodyPath(d, o, u, sway)
    val top = o.y + (d.spine.minOf { it.y } - .15f) * u; val bottom = o.y + (d.spine.maxOf { it.y } + .15f) * u
    drawPath(body, Brush.verticalGradient(listOf(lerp(skin, Color.White, .25f), skin, lerp(skin, Color.Black, .18f)), top, bottom))
    clipPath(body) {
        // A pale belly, a few spots or stripes, a soft shine along the back.
        val hip = o + d.spine[d.hip] * u; val sh = o + d.spine[d.shoulder] * u; val mid = (hip + sh) / 2f
        drawOval(d.belly, mid + Offset(-(sh.x - hip.x) * .75f, d.widths[d.hip] * u * .35f), Size((sh.x - hip.x) * 1.5f, d.widths[d.hip] * u * 1.4f))
        val sp = dinoSwayed(d, sway)
        for (i in 1 until sp.lastIndex) { val p = o + sp[i] * u; val t = dinoTangent(sp, i); val n = Offset(-t.y, t.x); val w = d.widths[i] * u
            if (kind == 4 || kind == 1) drawLine(d.mark.copy(alpha = .55f), p - n * w * .95f, p - n * w * .25f, w * .22f, StrokeCap.Round)
            else drawCircle(d.mark.copy(alpha = .45f), w * .22f, p - n * w * .55f + t * w * .3f) }
        drawPath(Path().apply { val q = sp.map { o + it * u }; moveTo(q[0].x, q[0].y); for (i in 1 until q.size) lineTo(q[i].x, q[i].y - d.widths[i] * u * .7f) }, Color.White.copy(alpha = .25f), style = Stroke(u * .012f, cap = StrokeCap.Round))
    }
    drawPath(body, lerp(skin, DinoInk, .5f).copy(alpha = .45f), style = Stroke(u * .006f))
    if (kind == 2 || kind == 7) Unit
    if (kind == 5) dinoArmour(d, o, u, sway)
    if (kind == 3) dinoPlates(d, o, u, d.extra, true)
    // The near legs.
    dinoLimb(d.backLeg, o, u, d.backW, skin, true)
    dinoLimb(d.frontLeg, o, u, d.frontW, skin, kind != 0 && kind != 4 && kind != 6)
    if (kind == 6) dinoWings(d, o, u, skin, sway, true)
    dinoHead(kind, d, o, u, skin, blink, roar)
}

private fun DrawScope.dinoPlates(d: DinoPlan, o: Offset, u: Float, col: Color, front: Boolean) {
    for (i in 1..5) {
        val k = i / 6f; val idx = 1 + (k * (d.spine.size - 3)).toInt(); val p = o + d.spine[idx] * u; val w = d.widths[idx] * u; val h = (.045f + .03f * sin(k * PI.toFloat())) * u
        val base = p - Offset(0f, w * .8f) + Offset(if (front) 0f else u * .02f, 0f)
        val c = if (front) col else lerp(col, DinoInk, .25f)
        val path = toyRounded(listOf(base + Offset(-h * .55f, h * .2f), base + Offset(0f, -h), base + Offset(h * .55f, h * .2f)), .3f)
        drawPath(path, Brush.verticalGradient(listOf(lerp(c, Color.White, .3f), c), base.y - h, base.y)); drawPath(path, lerp(c, DinoInk, .45f).copy(alpha = .5f), style = Stroke(u * .005f))
    }
    if (front) { val t = o + d.spine[1] * u; for (s in listOf(-1f, 1f)) drawLine(lerp(DinoBone, d.extra, .3f), t, t + Offset(-u * .02f * s, -u * .05f), u * .012f, StrokeCap.Round) }
}

private fun DrawScope.dinoArmour(d: DinoPlan, o: Offset, u: Float, sway: Float) {
    val sp = dinoSwayed(d, sway)
    for (i in 2 until sp.lastIndex) { val p = o + sp[i] * u; val w = d.widths[i] * u
        for (j in -1..1) { val q = p + Offset(j * w * .45f, -w * .7f + kotlin.math.abs(j) * w * .2f); drawCircle(lerp(d.skin, Color.White, .2f), w * .16f, q); drawCircle(lerp(d.skin, DinoInk, .4f).copy(alpha = .5f), w * .16f, q, style = Stroke(u * .004f)) } }
    // The club at the end of the tail.
    val tip = o + sp[0] * u; for (s in listOf(-1f, 1f)) { val c = tip + Offset(u * .015f, s * u * .022f); drawCircle(lerp(d.skin, Color.White, .15f), u * .032f, c); drawCircle(lerp(d.skin, DinoInk, .45f).copy(alpha = .5f), u * .032f, c, style = Stroke(u * .005f)) }
}

private fun DrawScope.dinoWings(d: DinoPlan, o: Offset, u: Float, skin: Color, sway: Float, front: Boolean) {
    val sh = o + d.spine[d.shoulder] * u; val flap = sway * .02f
    val tip = if (front) o + Offset(.92f, .1f + flap) * u else o + Offset(.12f, .12f - flap) * u
    val elbow = if (front) o + Offset(.74f, .22f) * u else o + Offset(.3f, .22f) * u
    val back = o + Offset(.48f, .44f) * u
    val p = Path().apply { moveTo(sh.x, sh.y); quadraticTo(elbow.x, elbow.y - u * .06f, tip.x, tip.y); quadraticTo((tip.x + back.x) / 2f, (tip.y + back.y) / 2f + u * .12f, back.x, back.y); close() }
    val c = if (front) skin else lerp(skin, DinoInk, .2f)
    drawPath(p, Brush.verticalGradient(listOf(lerp(c, Color.White, .25f), c, lerp(c, d.belly, .4f)), tip.y, back.y + u * .05f))
    drawPath(p, lerp(c, DinoInk, .45f).copy(alpha = .5f), style = Stroke(u * .006f))
    drawPath(Path().apply { moveTo(sh.x, sh.y); quadraticTo(elbow.x, elbow.y - u * .06f, tip.x, tip.y) }, lerp(c, DinoInk, .25f), style = Stroke(u * .014f, cap = StrokeCap.Round))
}

private fun DrawScope.dinoEye(c: Offset, r: Float, blink: Boolean) {
    if (blink) { drawArc(DinoInk, 20f, 140f, false, c - Offset(r, r * .8f), Size(r * 2f, r * 1.3f), style = Stroke(r * .35f, cap = StrokeCap.Round)); return }
    drawCircle(Color.White, r, c); drawCircle(DinoInk.copy(alpha = .3f), r, c, style = Stroke(r * .12f))
    drawCircle(DinoInk, r * .62f, c + Offset(r * .15f, r * .05f)); drawCircle(Color.White, r * .24f, c + Offset(-r * .05f, -r * .2f)); drawCircle(Color.White, r * .11f, c + Offset(r * .32f, r * .3f))
}

private fun DrawScope.dinoHead(kind: Int, d: DinoPlan, o: Offset, u: Float, skin: Color, blink: Boolean, roar: Float) {
    val h = o + d.head * u; val r = d.headR * u
    fun blob(c: Offset, rx: Float, ry: Float, col: Color) {
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .3f), col, lerp(col, Color.Black, .14f)), c - Offset(rx * .35f, ry * .4f), max(rx, ry) * 1.4f), c - Offset(rx, ry), Size(rx * 2, ry * 2))
        drawOval(lerp(col, DinoInk, .5f).copy(alpha = .45f), c - Offset(rx, ry), Size(rx * 2, ry * 2), style = Stroke(u * .006f))
    }
    // Behind the head: frill and crest.
    if (kind == 2) { val f = h + Offset(-r * .55f, -r * .15f); drawCircle(lerp(d.extra, skin, .3f), r * 1.15f, f); drawCircle(lerp(d.extra, DinoInk, .35f).copy(alpha = .5f), r * 1.15f, f, style = Stroke(u * .006f))
        for (k in 0 until 7) { val a = (-150f + k * 25f) * PI.toFloat() / 180f; drawCircle(lerp(d.extra, Color.White, .4f), r * .13f, f + Offset(cos(a), sin(a)) * (r * .95f)) } }
    if (kind == 7) { val p = Path().apply { moveTo(h.x - r * .2f, h.y - r * .6f); quadraticTo(h.x - r * 1.4f, h.y - r * 1.9f, h.x - r * 2.6f, h.y - r * 1.5f); quadraticTo(h.x - r * 1.3f, h.y - r * 1.0f, h.x - r * .4f, h.y - r * .1f); close() }
        drawPath(p, Brush.linearGradient(listOf(lerp(d.extra, Color.White, .3f), d.extra), h - Offset(r * 2.5f, r * 1.8f), h)); drawPath(p, lerp(d.extra, DinoInk, .45f).copy(alpha = .5f), style = Stroke(u * .006f)) }
    if (kind == 6) { val p = Path().apply { moveTo(h.x - r * .3f, h.y - r * .5f); lineTo(h.x - r * 2.0f, h.y - r * 1.2f); lineTo(h.x - r * .6f, h.y + r * .1f); close() }; drawPath(p, d.extra) }
    // The head itself, with a snout.
    val snout = when (kind) { 0 -> 1.0f; 4 -> 1.1f; 6 -> 1.9f; 7 -> 1.0f; 2 -> .9f; else -> .55f }
    val sc = h + Offset(r * snout * .75f, r * (if (kind == 0) .2f else .15f))
    blob(sc, r * snout * .72f, r * (if (kind == 0) .62f else .5f), skin)
    blob(h, r, r * .92f, skin)
    val jawOpen = roar * r * .45f
    if (kind == 0 || kind == 4) {
        // A wide friendly mouth, with a row of small round teeth.
        val m0 = h + Offset(-r * .1f, r * .48f); val m1 = sc + Offset(r * snout * .6f, r * .25f)
        if (jawOpen > 1f) { val mouth = Path().apply { moveTo(m0.x, m0.y); quadraticTo((m0.x + m1.x) / 2f, m1.y - r * .05f, m1.x, m1.y); quadraticTo((m0.x + m1.x) / 2f, m1.y + jawOpen * 2f, m0.x, m0.y); close() }; drawPath(mouth, Color(0xFF8E2342)); drawOval(Color(0xFFFF7E93), Offset((m0.x + m1.x) / 2f - r * .25f, m1.y + jawOpen * .7f), Size(r * .5f, jawOpen * .9f)) }
        else drawPath(Path().apply { moveTo(m0.x, m0.y); quadraticTo((m0.x + m1.x) / 2f, m1.y + r * .25f, m1.x, m1.y) }, DinoInk, style = Stroke(u * .007f, cap = StrokeCap.Round))
        for (k in 0..3) { val t = (k + .5f) / 4f; val p = m0 + (m1 - m0) * t + Offset(0f, r * .04f); drawPath(toyRounded(listOf(p + Offset(-r * .06f, 0f), p + Offset(0f, r * .12f), p + Offset(r * .06f, 0f)), .3f), Color.White) }
    } else if (kind == 6) {
        drawLine(DinoInk.copy(alpha = .6f), h + Offset(r * .4f, r * .3f), sc + Offset(r * snout * .65f, r * .05f), u * .005f, StrokeCap.Round)
    } else {
        val m = sc + Offset(r * snout * .1f, r * .25f)
        if (jawOpen > 1f) drawOval(Color(0xFF8E2342), m - Offset(r * .3f, jawOpen * .3f), Size(r * .6f, jawOpen * 1.1f))
        else drawArc(DinoInk, 10f, 150f, false, m - Offset(r * .35f, r * .3f), Size(r * .7f, r * .4f), style = Stroke(u * .007f, cap = StrokeCap.Round))
    }
    // Nostril, cheek, eye.
    drawCircle(lerp(skin, DinoInk, .5f), r * .07f, sc + Offset(r * snout * .5f, -r * .18f))
    drawOval(Color(0xFFFF7A9A).copy(alpha = .4f), h + Offset(r * .05f, r * .2f), Size(r * .38f, r * .22f))
    dinoEye(h + Offset(r * .12f, -r * .22f), r * .3f, blink)
    // Horns and beaks on top.
    if (kind == 2) { for ((p, l) in listOf(h + Offset(r * .1f, -r * .7f) to 1f, h + Offset(-r * .25f, -r * .75f) to .85f)) { val path = toyRounded(listOf(p + Offset(-r * .14f, 0f), p + Offset(r * .55f * l, -r * .95f * l), p + Offset(r * .14f, r * .05f)), .2f); drawPath(path, DinoBone); drawPath(path, DinoBoneEdge.copy(alpha = .5f), style = Stroke(u * .005f)) }
        val nh = sc + Offset(r * snout * .2f, -r * .45f); drawPath(toyRounded(listOf(nh + Offset(-r * .1f, r * .05f), nh + Offset(r * .1f, -r * .35f), nh + Offset(r * .14f, r * .05f)), .2f), DinoBone) }
    if (kind == 5) for (s in listOf(-1f, 1f)) { val p = h + Offset(-r * .55f, -r * .55f * s.coerceAtLeast(0f) - r * .2f); drawCircle(lerp(skin, Color.White, .3f), r * .14f, p + Offset(0f, if (s < 0) r * .5f else 0f)) }
}

// ==================== BONES ====================

/** The box round one part of a kind's skeleton, in plan units. */
internal fun dinoPieceBox(kind: Int, piece: Int): Rect {
    val d = DinoPlans[kind.mod(DinoPlans.size)]
    val pts: List<Offset>; val pad: Float
    when (piece) {
        0 -> { val snout = when (kind) { 0 -> 1.0f; 4 -> 1.1f; 6 -> 1.9f; 7 -> 1.0f; 2 -> .9f; else -> .55f }; pts = listOf(d.head - Offset(d.headR, d.headR), d.head + Offset(d.headR * (snout * 1.5f), d.headR)); pad = .01f }
        1 -> { pts = d.spine.subList(d.shoulder, d.spine.size) + d.head; pad = .025f }
        2 -> { pts = d.spine.subList(d.hip, d.shoulder + 1).flatMap { p -> listOf(p, p + Offset(0f, d.widths[d.hip] * .9f)) }; pad = .02f }
        3 -> { pts = d.spine.subList(0, d.hip + 1); pad = .025f }
        4 -> { pts = d.frontLeg + d.frontLeg.map { it + Offset(.035f, -.012f) }; pad = .03f }
        5 -> { pts = d.backLeg + d.backLeg.map { it + Offset(.035f, -.012f) } + (d.spine[d.hip] + Offset(-.05f, 0f)); pad = .03f }
        else -> { pts = when (kind) {
            2 -> listOf(d.head + Offset(-d.headR * 1.75f, -d.headR * 1.6f), d.head + Offset(d.headR * .7f, d.headR * .9f))
            3 -> d.spine.subList(1, d.spine.size - 1).map { it - Offset(0f, .12f) } + d.spine.subList(1, d.spine.size - 1)
            5 -> listOf(d.spine[0] - Offset(.03f, .05f), d.spine[0] + Offset(.06f, .05f))
            6 -> listOf(Offset(.1f, .08f), Offset(.94f, .46f))
            7 -> listOf(d.head + Offset(-d.headR * 2.7f, -d.headR * 2f), d.head + Offset(0f, 0f))
            else -> listOf(d.head, d.head + Offset(.05f, .05f)) }; pad = .02f }
    }
    return Rect(pts.minOf { it.x } - pad, pts.minOf { it.y } - pad, pts.maxOf { it.x } + pad, pts.maxOf { it.y } + pad)
}

private fun DrawScope.dinoBoneStick(a: Offset, b: Offset, w: Float, col: Color, edge: Color) {
    drawLine(edge, a, b, w * 1.25f, StrokeCap.Round); drawLine(col, a, b, w, StrokeCap.Round)
    for (p in listOf(a, b)) { val n = dinoNorm(b - a); val side = Offset(-n.y, n.x); for (s in listOf(-1f, 1f)) { drawCircle(edge, w * .62f, p + side * (w * .38f * s)); drawCircle(col, w * .5f, p + side * (w * .38f * s)) } }
    drawLine(Color.White.copy(alpha = .5f), a + (b - a) * .2f, a + (b - a) * .75f, w * .28f, StrokeCap.Round)
}

private fun DrawScope.dinoVertebrae(pts: List<Offset>, widths: List<Float>, o: Offset, u: Float, scale: Float, col: Color, edge: Color, ribs: Boolean) {
    // Walk along the line and put a small round bone every few steps, linked by a thin cord.
    val q = pts.map { o + it * u }
    drawPath(Path().apply { moveTo(q[0].x, q[0].y); for (i in 1 until q.size) lineTo(q[i].x, q[i].y) }, edge, style = Stroke(u * .012f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (i in 0 until q.size - 1) {
        val a = q[i]; val b = q[i + 1]; val len = (b - a).getDistance(); val n = (len / (u * .032f)).toInt().coerceAtLeast(1)
        for (k in 0 until n) {
            val t = (k + .5f) / n; val p = a + (b - a) * t; val w = (widths[i] + (widths[i + 1] - widths[i]) * t) * u
            val s = (w * .38f).coerceIn(u * .008f, u * .026f) * scale; val ang = atan2(b.y - a.y, b.x - a.x) * 180f / PI.toFloat()
            rotate(ang, p) { drawRoundRect(edge, p - Offset(s * 1.1f, s * .95f), Size(s * 2.2f, s * 1.9f), CornerRadius(s * .7f)); drawRoundRect(col, p - Offset(s * .9f, s * .75f), Size(s * 1.8f, s * 1.5f), CornerRadius(s * .6f))
                drawLine(edge.copy(alpha = .6f), p - Offset(0f, s * 1.6f), p - Offset(0f, s * .7f), s * .5f, StrokeCap.Round) }
            if (ribs && k % 1 == 0) { val dn = dinoNorm(b - a).let { Offset(-it.y, it.x) }; val rl = w * 1.6f
                val r = Path().apply { moveTo(p.x, p.y); quadraticTo(p.x + dn.x * rl * .6f + (b - a).x / len * rl * .35f, p.y + dn.y * rl * .6f, p.x + dn.x * rl - (b - a).x / len * rl * .1f, p.y + dn.y * rl) }
                drawPath(r, edge, style = Stroke(u * .016f * scale, cap = StrokeCap.Round)); drawPath(r, col, style = Stroke(u * .011f * scale, cap = StrokeCap.Round)) }
        }
    }
}

/** The parts [pieces] of a kind's skeleton at their places, [ghost] as a pale outline where they belong. */
internal fun DrawScope.drawDinoBones(kind: Int, o: Offset, u: Float, pieces: Collection<Int>, ghost: Boolean = false, alpha: Float = 1f) {
    val d = DinoPlans[kind.mod(DinoPlans.size)]
    val col = if (ghost) Color.White.copy(alpha = .3f * alpha) else DinoBone.copy(alpha = alpha); val edge = if (ghost) Color.White.copy(alpha = .45f * alpha) else DinoBoneEdge.copy(alpha = alpha)
    fun leg(pts: List<Offset>, w: Float) { val p = pts.map { o + it * u }; val bw = (w * u * .75f).coerceAtLeast(u * .012f)
        dinoBoneStick(p[0], p[1], bw, col, edge); dinoBoneStick(p[1], p[2], bw * .85f, col, edge)
        for (k in 0..2) drawLine(edge, p[2], p[2] + Offset(bw * (1.2f + k * .7f), bw * (.3f - k * .1f)), bw * .45f, StrokeCap.Round) }
    for (piece in pieces.sorted()) when (piece) {
        3 -> dinoVertebrae(d.spine.subList(0, d.hip + 1), d.widths.subList(0, d.hip + 1), o, u, 1f, col, edge, false)
        2 -> dinoVertebrae(d.spine.subList(d.hip, d.shoulder + 1), d.widths.subList(d.hip, d.shoulder + 1), o, u, 1.1f, col, edge, true)
        1 -> dinoVertebrae(d.spine.subList(d.shoulder, d.spine.size) + d.head, d.widths.subList(d.shoulder, d.spine.size) + d.headR * .5f, o, u, .9f, col, edge, false)
        5 -> { leg(d.backLeg.map { it + Offset(.035f, -.012f) }, d.backW * .85f); leg(d.backLeg, d.backW)
            // The hip bone: a rounded blade on the backbone with two prongs reaching down, and the round socket of the leg.
            val hip = o + d.spine[d.hip] * u + Offset(0f, d.widths[d.hip] * u * .15f); val hw = (d.widths[d.hip] * u * .7f).coerceAtMost(u * .07f)
            val blade = Path().apply { moveTo(hip.x - hw * .95f, hip.y + hw * .05f); cubicTo(hip.x - hw * .9f, hip.y - hw * .5f, hip.x + hw * .9f, hip.y - hw * .55f, hip.x + hw * .95f, hip.y)
                quadraticTo(hip.x + hw * .7f, hip.y + hw * .25f, hip.x + hw * .55f, hip.y + hw * .55f); lineTo(hip.x + hw * .75f, hip.y + hw * 1.05f); quadraticTo(hip.x + hw * .55f, hip.y + hw * 1.15f, hip.x + hw * .35f, hip.y + hw * .6f)
                quadraticTo(hip.x, hip.y + hw * .45f, hip.x - hw * .35f, hip.y + hw * .6f); quadraticTo(hip.x - hw * .6f, hip.y + hw * 1.15f, hip.x - hw * .85f, hip.y + hw * 1f); lineTo(hip.x - hw * .6f, hip.y + hw * .45f)
                quadraticTo(hip.x - hw * .85f, hip.y + hw * .3f, hip.x - hw * .95f, hip.y + hw * .05f); close() }
            drawPath(blade, edge, style = Stroke(u * .014f, join = StrokeJoin.Round)); drawPath(blade, col)
            drawCircle(edge.copy(alpha = edge.alpha * .45f), hw * .17f, hip + Offset(0f, hw * .3f), style = Stroke(u * .008f))
            if (!ghost) drawPath(Path().apply { moveTo(hip.x - hw * .6f, hip.y - hw * .2f); quadraticTo(hip.x, hip.y - hw * .42f, hip.x + hw * .6f, hip.y - hw * .2f) }, Color.White.copy(alpha = .4f * alpha), style = Stroke(u * .008f, cap = StrokeCap.Round)) }
        4 -> { leg(d.frontLeg.map { it + Offset(.035f, -.012f) }, d.frontW * .85f); leg(d.frontLeg, d.frontW) }
        0 -> { val h = o + d.head * u; val r = d.headR * u; val snout = when (kind) { 0 -> 1.0f; 4 -> 1.1f; 6 -> 1.9f; 7 -> 1.0f; 2 -> .9f; else -> .55f }
            val sc = h + Offset(r * snout * .75f, r * (if (kind == 0) .2f else .15f))
            for ((c, rx, ry) in listOf(Triple(sc, r * snout * .72f, r * (if (kind == 0) .62f else .5f)), Triple(h, r, r * .92f))) { drawOval(edge, c - Offset(rx + u * .006f, ry + u * .006f), Size(rx * 2 + u * .012f, ry * 2 + u * .012f)); drawOval(col, c - Offset(rx, ry), Size(rx * 2, ry * 2)) }
            if (!ghost) { drawOval(Color(0xFF5A4030).copy(alpha = alpha), h + Offset(-r * .2f, -r * .55f), Size(r * .65f, r * .6f)); drawOval(Color(0xFF5A4030).copy(alpha = .7f * alpha), sc + Offset(r * snout * .35f, -r * .3f), Size(r * .22f, r * .16f))
                drawLine(edge, h + Offset(-r * .4f, r * .45f), sc + Offset(r * snout * .6f, r * .25f), u * .006f, StrokeCap.Round)
                for (k in 0..3) { val p = h + Offset(-r * .2f, r * .45f) + (sc + Offset(r * snout * .6f, r * .25f) - h - Offset(-r * .2f, r * .45f)) * ((k + .5f) / 4f); drawLine(edge, p, p + Offset(0f, r * .12f), u * .006f, StrokeCap.Round) }
                drawOval(Color.White.copy(alpha = .45f * alpha), h + Offset(-r * .7f, -r * .75f), Size(r * .5f, r * .22f)) } }
        else -> when (kind) {
            2 -> { val h = o + d.head * u; val r = d.headR * u; val f = h + Offset(-r * .55f, -r * .15f); drawCircle(edge, r * 1.18f, f, style = Stroke(u * .02f)); drawCircle(col, r * 1.15f, f, style = Stroke(u * .014f))
                for (p in listOf(h + Offset(r * .1f, -r * .7f), h + Offset(-r * .25f, -r * .75f))) { val path = toyRounded(listOf(p + Offset(-r * .14f, 0f), p + Offset(r * .55f, -r * .95f), p + Offset(r * .14f, r * .05f)), .2f); drawPath(path, col); drawPath(path, edge, style = Stroke(u * .006f)) } }
            3 -> dinoPlates(d, o, u, if (ghost) Color.White.copy(alpha = .3f * alpha) else DinoBone, true)
            5 -> { val tip = o + d.spine[0] * u; for (s in listOf(-1f, 1f)) { val c = tip + Offset(u * .015f, s * u * .022f); drawCircle(edge, u * .036f, c); drawCircle(col, u * .03f, c) } }
            6 -> for (front in listOf(false, true)) { val sh = o + d.spine[d.shoulder] * u; val tip = if (front) o + Offset(.92f, .1f) * u else o + Offset(.12f, .12f) * u; val el = if (front) o + Offset(.74f, .22f) * u else o + Offset(.3f, .22f) * u
                dinoBoneStick(sh, el, u * .016f, col, edge); dinoBoneStick(el, tip, u * .012f, col, edge) }
            7 -> { val h = o + d.head * u; val r = d.headR * u; val p = Path().apply { moveTo(h.x - r * .2f, h.y - r * .6f); quadraticTo(h.x - r * 1.4f, h.y - r * 1.9f, h.x - r * 2.6f, h.y - r * 1.5f) }
                drawPath(p, edge, style = Stroke(r * .5f, cap = StrokeCap.Round)); drawPath(p, col, style = Stroke(r * .38f, cap = StrokeCap.Round)) }
            else -> Unit
        }
    }
}

/** One part of a skeleton on its own, its middle at [c], fitting a box [s] across. */
internal fun DrawScope.drawDinoPiece(kind: Int, piece: Int, c: Offset, s: Float, alpha: Float = 1f, turn: Float = 0f) {
    val b = dinoPieceBox(kind, piece); val u = s / max(b.width, b.height * 1.15f)
    rotate(turn, c) { drawDinoBones(kind, c - b.center * u, u, listOf(piece), false, alpha) }
}

/** How big a part is on the whole skeleton, so loose bones can be drawn at the size they will have. */
internal fun dinoPieceSpan(kind: Int, piece: Int): Float { val b = dinoPieceBox(kind, piece); return max(b.width, b.height * 1.15f) }

internal fun dinoPieceCentre(kind: Int, piece: Int, o: Offset, u: Float) = o + dinoPieceBox(kind, piece).center * u

/** A sparkle: four soft points, for found things and hints. */
internal fun DrawScope.drawDinoSparkle(c: Offset, r: Float, alpha: Float = 1f, turn: Float = 0f) {
    rotate(turn, c) {
        val p = Path().apply { for (i in 0 until 8) { val a = i * PI.toFloat() / 4f; val d = if (i % 2 == 0) r else r * .28f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
        drawPath(p, Color(0xFFFFF2A8).copy(alpha = alpha)); drawCircle(Color.White.copy(alpha = alpha), r * .22f, c)
    }
}

/** Little dust and gravel specks for the sand, the same every time. */
internal fun dinoJitter(i: Int, salt: Int) = scatter(i, salt)

internal fun dinoHypot(a: Offset) = hypot(a.x, a.y)
internal fun DrawScope.dinoAt(o: Offset, block: DrawScope.() -> Unit) = translate(o.x, o.y, block)
