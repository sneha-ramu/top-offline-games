package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.topgames.core.games.Bastion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Towers, creatures and shots of Bastion. Light falls from the upper left; every picture stands on its feet at the given point.

private val BastionInk = Color(0xFF2E1A2C)
private val BastionStone = Color(0xFFC9BFB0)
private val BastionWood = Color(0xFFA8683C)

private fun DrawScope.bastionEyes(c: Offset, s: Float, look: Float = 0f, angry: Boolean = false, sleepy: Boolean = false) {
    for (m in intArrayOf(-1, 1)) { val e = c + Offset(m * s * .42f, 0f)
        if (sleepy) { drawArc(BastionInk, 10f, 160f, false, e - Offset(s * .18f, s * .14f), Size(s * .36f, s * .26f), style = Stroke(s * .09f, cap = StrokeCap.Round)); continue }
        drawOval(Color.White, e - Offset(s * .22f, s * .27f), Size(s * .44f, s * .54f)); val p = e + Offset(look * s * .08f, s * .04f)
        drawOval(BastionInk, p - Offset(s * .13f, s * .17f), Size(s * .26f, s * .34f)); drawCircle(Color.White, s * .06f, p - Offset(s * .05f, s * .07f))
        if (angry) drawLine(BastionInk, e + Offset(-m * s * .26f, -s * .30f), e + Offset(m * s * .20f, -s * .44f), s * .10f, StrokeCap.Round) }
}

/** A round stone plinth that every tower stands on. [c] is the middle of its foot. */
private fun DrawScope.bastionPlinth(c: Offset, u: Float, tall: Float, col: Color = BastionStone) {
    val w = u * .78f; val top = c.y - tall
    shade(c + Offset(u * .07f, u * .02f), w * .62f, u * .17f, .30f)
    drawRect(Brush.horizontalGradient(listOf(col.warm(.25f), col, col.dim(.30f)), c.x - w / 2, c.x + w / 2), Offset(c.x - w / 2, top), Size(w, tall))
    drawOval(Brush.horizontalGradient(listOf(col.warm(.18f), col.dim(.08f), col.dim(.34f)), c.x - w / 2, c.x + w / 2), Offset(c.x - w / 2, c.y - u * .13f), Size(w, u * .26f))
    // Rows of blocks.
    val rows = (tall / (u * .16f)).toInt().coerceAtLeast(1); for (k in 1..rows) { val y = c.y - tall * k / (rows + 1f); drawLine(col.dim(.40f), Offset(c.x - w / 2, y), Offset(c.x + w / 2, y), u * .012f, alpha = .6f)
        for (j in 0..3) { val x = c.x - w / 2 + w * ((j + (k % 2) * .5f) / 4f); if (x > c.x - w / 2 + 2 && x < c.x + w / 2 - 2) drawLine(col.dim(.40f), Offset(x, y), Offset(x, y - tall / (rows + 1f)), u * .010f, alpha = .45f) } }
    drawOval(Brush.linearGradient(listOf(col.warm(.45f), col.warm(.1f)), Offset(c.x - w / 2, top - u * .13f), Offset(c.x + w / 2, top + u * .13f)), Offset(c.x - w / 2, top - u * .13f), Size(w, u * .26f))
    drawOval(Color.White.copy(alpha = .35f), Offset(c.x - w / 2, top - u * .13f), Size(w, u * .26f), style = Stroke(u * .012f))
}

/** Little gold chevrons on the front show the tower's level. */
private fun DrawScope.bastionStripes(c: Offset, u: Float, level: Int) {
    for (k in 0 until level) { val y = c.y - u * (.06f + k * .075f); val a = Offset(c.x - u * .09f, y - u * .04f); val b = Offset(c.x, y); val d = Offset(c.x + u * .09f, y - u * .04f)
        drawLine(Color(0xFF7A4A12), a + Offset(0f, u * .012f), b + Offset(0f, u * .012f), u * .036f, StrokeCap.Round); drawLine(Color(0xFF7A4A12), b + Offset(0f, u * .012f), d + Offset(0f, u * .012f), u * .036f, StrokeCap.Round)
        drawLine(Color(0xFFFFD45E), a, b, u * .030f, StrokeCap.Round); drawLine(Color(0xFFFFD45E), b, d, u * .030f, StrokeCap.Round) }
}

/**
 * One tower standing on [c] in a cell of size [u]. [aim] is the way it looks in degrees (0 right, 90 down); [act] seconds since it last fired;
 * [t] the clock, for anything that glows or flutters.
 */
internal fun DrawScope.drawBastionTower(c: Offset, u: Float, kind: Int, level: Int, aim: Float, act: Float, t: Float) {
    val rad = aim * PI.toFloat() / 180f; val ax = cos(rad); val ay = sin(rad); val kick = if (act < .18f) 1f - act / .18f else 0f
    when (kind) {
        Bastion.ARROW -> { val tall = u * (.26f + level * .05f); bastionPlinth(c, u, tall); val top = c - Offset(0f, tall)
            // A wooden hut with plank walls and a pointed roof.
            val w = u * .58f; val hh = u * (.30f + level * .03f); drawRect(Brush.horizontalGradient(listOf(BastionWood.warm(.25f), BastionWood, BastionWood.dim(.3f)), top.x - w / 2, top.x + w / 2), Offset(top.x - w / 2, top.y - hh), Size(w, hh))
            for (k in 1..3) drawLine(BastionWood.dim(.35f), Offset(top.x - w / 2 + w * k / 4f, top.y - hh), Offset(top.x - w / 2 + w * k / 4f, top.y), u * .012f)
            drawRoundRect(Color(0xFF3B2230), Offset(top.x - w * .22f, top.y - hh * .78f), Size(w * .44f, hh * .42f), CornerRadius(u * .05f))
            // The archer in the window, looking where he shoots.
            val head = Offset(top.x + ax * u * .05f, top.y - hh * .58f); ball(head, u * .085f, Color(0xFFFFD2A8)); drawArc(Color(0xFF3F8F4E), 180f, 180f, true, head - Offset(u * .10f, u * .10f), Size(u * .20f, u * .18f))
            drawCircle(BastionInk, u * .016f, head + Offset(ax * u * .03f - u * .03f, u * .005f)); drawCircle(BastionInk, u * .016f, head + Offset(ax * u * .03f + u * .03f, u * .005f))
            val bow = head + Offset(ax * u * .15f, ay * u * .06f + u * .04f); withTransform({ rotate(aim, bow) }) { drawArc(Color(0xFF6B3A1E), -70f, 140f, false, bow - Offset(u * .10f, u * .12f), Size(u * .12f, u * .24f), style = Stroke(u * .025f, cap = StrokeCap.Round)); drawLine(Color.White.copy(alpha = .8f), bow + Offset(-u * .02f - kick * u * .05f, 0f) + Offset(u * .015f, -u * .11f), bow + Offset(u * .015f, u * .11f), u * .008f) }
            val roof = Color(if (level >= 3) 0xFF3A6FD8 else 0xFFD8484F); val rh = u * (.32f + level * .04f); val e = u * .08f
            poly(Brush.horizontalGradient(listOf(roof.warm(.3f), roof, roof.dim(.3f)), top.x - w / 2 - e, top.x + w / 2 + e), Offset(top.x - w / 2 - e, top.y - hh + u * .02f), Offset(top.x, top.y - hh - rh), Offset(top.x + w / 2 + e, top.y - hh + u * .02f))
            drawLine(roof.dim(.4f), Offset(top.x - w / 2 - e, top.y - hh + u * .02f), Offset(top.x + w / 2 + e, top.y - hh + u * .02f), u * .03f, StrokeCap.Round)
            val pole = Offset(top.x, top.y - hh - rh); stick(pole, pole - Offset(0f, u * .18f), u * .02f, Color(0xFF6B3A1E)); val fl = wave(t * 1.3f) * u * .02f
            poly(Color(0xFFFFD45E), pole - Offset(0f, u * .18f), pole - Offset(-u * .17f, u * .14f - fl), pole - Offset(0f, u * .10f))
            bastionStripes(c, u, level) }
        Bastion.CANNON -> { val tall = u * (.32f + level * .03f); bastionPlinth(c, u, tall, Color(0xFFB9B2C2)); val top = c - Offset(0f, tall)
            // Battlements.
            val w = u * .78f; for (k in 0..4) { val x = top.x - w / 2 + w * (k + .5f) / 5f - u * .055f; if (k % 2 == 0) { drawRect(Brush.verticalGradient(listOf(Color(0xFFDCD6E2), Color(0xFF9C95A8)), top.y - u * .14f, top.y), Offset(x, top.y - u * .14f), Size(u * .11f, u * .14f)) } }
            // The barrel turns to the target and jumps back when it fires.
            val p = top - Offset(0f, u * .10f); val back = kick * u * .07f; val len = u * (.40f + level * .04f)
            drawCircle(Color(0xFF5B4A3A), u * .14f, p + Offset(0f, u * .04f)); val end = p + Offset(ax * (len - back), ay * (len - back) * .55f - u * .03f)
            drawLine(Color(0xFF1E1A26), p - Offset(ax * back, ay * back * .55f), end, u * .19f, StrokeCap.Round); drawLine(Color(0xFF55506A), p - Offset(ax * back, ay * back * .55f) - Offset(0f, u * .04f), end - Offset(0f, u * .04f), u * .05f, StrokeCap.Round, alpha = .8f)
            if (level >= 2) drawCircle(Color(0xFFD9A441), u * .10f, p + (end - p) * .55f, style = Stroke(u * .03f)); drawCircle(Color(0xFF0F0C14), u * .065f, end)
            ball(p + Offset(0f, u * .07f), u * .09f, Color(0xFF8A6A48)); if (kick > .3f) drawCircle(Color(0xFFFFE6A0), u * .12f * kick, end + Offset(ax * u * .06f, ay * u * .04f), alpha = kick)
            bastionStripes(c, u, level) }
        Bastion.FROST -> { val tall = u * .22f; bastionPlinth(c, u, tall, Color(0xFFD6E4F2)); val top = c - Offset(0f, tall)
            // Ice crystals rising from a frosted bowl.
            val glow = .5f + .5f * wave(t * .6f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFBFF4FF).copy(alpha = .55f * glow + .2f), Color.Transparent), top - Offset(0f, u * .35f), u * .55f), u * .55f, top - Offset(0f, u * .35f))
            val ice = Color(0xFF8FD8F5); for ((x, h, wdt) in listOf(Triple(-.20f, .42f, .13f), Triple(.20f, .38f, .12f), Triple(0f, .62f + level * .08f, .17f))) { val b = top + Offset(x * u, u * .02f); val tip = b - Offset(x * u * .25f, h * u)
                poly(Brush.horizontalGradient(listOf(Color(0xFFF2FDFF), ice, ice.dim(.25f)), b.x - wdt * u, b.x + wdt * u), b - Offset(wdt * u, 0f), b - Offset(wdt * u * .8f, h * u * .7f), tip, b + Offset(wdt * u * .8f, -h * u * .7f), b + Offset(wdt * u, 0f))
                drawLine(Color.White, b - Offset(wdt * u * .4f, h * u * .1f), tip + Offset(-wdt * u * .1f, h * u * .2f), u * .02f, StrokeCap.Round, alpha = .7f) }
            drawOval(Brush.verticalGradient(listOf(Color(0xFFE9F6FF), Color(0xFF9CC6E2)), top.y - u * .08f, top.y + u * .1f), Offset(top.x - u * .33f, top.y - u * .08f), Size(u * .66f, u * .18f))
            for (k in 0..2) { val a = t * 1.4f + k * 2.1f; drawCircle(Color.White, u * .025f, top - Offset(0f, u * .45f) + Offset(cos(a) * u * .32f, sin(a) * u * .12f), .85f) }
            if (kick > 0f) drawCircle(Color.White, u * .3f * (1.4f - kick), top - Offset(0f, u * .55f), alpha = kick * .6f, style = Stroke(u * .03f))
            bastionStripes(c, u, level) }
        Bastion.BOLT -> { val tall = u * .24f; bastionPlinth(c, u, tall, Color(0xFFB9A88F)); val top = c - Offset(0f, tall)
            // A copper mast wound with coils and a glowing ball on top.
            val cu = Color(0xFFD98A4A); val mast = u * (.48f + level * .06f); drawRect(Brush.horizontalGradient(listOf(cu.warm(.4f), cu, cu.dim(.35f)), top.x - u * .08f, top.x + u * .08f), Offset(top.x - u * .08f, top.y - mast), Size(u * .16f, mast))
            for (k in 0..(2 + level)) { val y = top.y - u * .06f - k * (mast - u * .1f) / (2f + level); drawOval(Brush.horizontalGradient(listOf(Color(0xFFFFD08A), cu.dim(.2f)), top.x - u * .17f, top.x + u * .17f), Offset(top.x - u * .17f, y - u * .035f), Size(u * .34f, u * .07f)) }
            val orb = top - Offset(0f, mast + u * .1f); val pulse = .6f + .4f * wave(t * 1.7f) + kick * .6f
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF7B0).copy(alpha = .7f * pulse), Color(0xFF9AE4FF).copy(alpha = .25f * pulse), Color.Transparent), orb, u * .45f), u * .45f, orb)
            ball(orb, u * .13f, Color(0xFF7FD6FF)); drawCircle(Color.White, u * .05f, orb - Offset(u * .04f, u * .04f), .8f)
            for (k in 0..2) { val a = t * 5f + k * 2.1f; val q = orb + Offset(cos(a) * u * .2f, sin(a) * u * .2f); drawLine(Color(0xFFE9FBFF), orb, q, u * .015f, alpha = .4f + .5f * kick) }
            bastionStripes(c, u, level) }
        else -> { val tall = u * .16f; bastionPlinth(c, u * 1.08f, tall, Color(0xFFA7A08F)); val top = c - Offset(0f, tall)
            // A squat bunker of earth and stone with a wide barrel pointing at the sky.
            drawArc(Brush.horizontalGradient(listOf(Color(0xFF9FB86A), Color(0xFF66803F)), top.x - u * .42f, top.x + u * .42f), 180f, 180f, true, Offset(top.x - u * .42f, top.y - u * .30f), Size(u * .84f, u * .60f))
            for (k in 0..3) ball(top + Offset(-u * .30f + k * u * .2f, -u * .03f), u * .07f, Color(0xFFC6B28E))
            val p = top - Offset(0f, u * .16f); val tilt = (ax * 22f).coerceIn(-22f, 22f); val drop = kick * u * .05f; val bw = u * (.30f + level * .02f)
            withTransform({ rotate(tilt, p) }) { drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF6A6478), Color(0xFF2C2836)), p.x - bw / 2, p.x + bw / 2), Offset(p.x - bw / 2, p.y - u * .38f + drop), Size(bw, u * .40f), CornerRadius(u * .06f))
                drawOval(Color(0xFF15121C), Offset(p.x - bw / 2, p.y - u * .44f + drop), Size(bw, u * .12f)); drawOval(Color(0xFF8A8499), Offset(p.x - bw / 2, p.y - u * .44f + drop), Size(bw, u * .12f), style = Stroke(u * .025f))
                if (level >= 2) drawRect(Color(0xFFD9A441), Offset(p.x - bw / 2, p.y - u * .20f + drop), Size(bw, u * .04f)) }
            if (act < 1f) for (k in 0..2) { val q = act; drawCircle(Color(0xFFEDE6E0), u * (.08f + q * .14f + k * .03f), p - Offset(tilt * u * .004f - k * u * .05f, u * (.50f + q * .45f + k * .1f)), alpha = (1f - q) * .55f) }
            bastionStripes(c, u, level) }
    }
}

/** A creature with its feet at [f], about [g] tall. [step] 0..1 walks; [left] faces left; [flash] white when just hit. */
internal fun DrawScope.drawBastionFoe(f: Offset, g: Float, kind: Int, step: Float, left: Boolean, flash: Boolean = false) {
    val w = wave(step); val bob = abs(w) * g * .04f
    withTransform({ if (left) scale(-1f, 1f, f) }) {
        when (kind) {
            Bastion.GOBLIN -> { shade(f, g * .26f, g * .08f); val skin = Color(0xFF7CC45A); val hip = f - Offset(0f, g * .22f + bob)
                for (m in intArrayOf(-1, 1)) { val foot = f + Offset(m * g * .09f + m * w * g * .06f, -maxOf(0f, m * w) * g * .08f); stick(hip + Offset(m * g * .07f, 0f), foot - Offset(0f, g * .03f), g * .09f, Color(0xFF5B4030)); drawOval(Color(0xFF3B2A22), foot - Offset(g * .07f, g * .05f), Size(g * .15f, g * .07f)) }
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFFC08A52), Color(0xFF8A5A30)), hip - Offset(g * .19f, g * .32f), hip + Offset(g * .19f, 0f)), hip - Offset(g * .19f, g * .32f), Size(g * .38f, g * .36f), CornerRadius(g * .14f))
                drawLine(Color(0xFF5B3A1E), hip - Offset(g * .19f, g * .06f), hip + Offset(g * .19f, -g * .06f), g * .04f)
                // A little club over the shoulder.
                val hand = hip + Offset(g * .21f, -g * .20f + w * g * .02f); stick(hand, hand + Offset(g * .10f, -g * .26f), g * .06f, Color(0xFF8A5A30)); ball(hand + Offset(g * .12f, -g * .30f), g * .07f, Color(0xFF9A6A40)); drawCircle(skin, g * .05f, hand)
                val head = hip - Offset(0f, g * .50f); for (m in intArrayOf(-1, 1)) poly(Brush.horizontalGradient(listOf(skin.warm(.2f), skin.dim(.2f)), head.x - g * .4f, head.x + g * .4f), head + Offset(m * g * .16f, -g * .06f), head + Offset(m * g * .42f, -g * .20f), head + Offset(m * g * .17f, g * .08f))
                ball(head, g * .22f, skin); bastionEyes(head + Offset(g * .02f, -g * .01f), g * .17f, .5f, angry = true); drawArc(BastionInk, 20f, 140f, false, head + Offset(-g * .08f, g * .06f), Size(g * .18f, g * .10f), style = Stroke(g * .025f, cap = StrokeCap.Round))
                poly(Color.White, head + Offset(-g * .04f, g * .105f), head + Offset(-g * .02f, g * .145f), head + Offset(0f, g * .105f)) }
            Bastion.WOLF -> { shade(f, g * .34f, g * .09f); val fur = Color(0xFF8E8AA6); val b = f - Offset(0f, g * .30f + bob)
                for ((k, x) in listOf(-.20f, .16f, -.10f, .24f).withIndex()) stick(b + Offset(x * g, g * .06f), f + Offset(x * g + wave(step + k * .25f) * g * .09f, -g * .02f), g * .075f, if (k < 2) fur.dim(.28f) else fur)
                drawLine(fur, b + Offset(-g * .26f, -g * .02f), b + Offset(-g * .44f, -g * (.12f + .04f * w)), g * .09f, StrokeCap.Round); drawCircle(Color(0xFFEDEAF5), g * .05f, b + Offset(-g * .46f, -g * (.13f + .04f * w)))
                drawRoundRect(Brush.verticalGradient(listOf(fur.warm(.25f), fur, fur.dim(.25f)), b.y - g * .14f, b.y + g * .14f), b - Offset(g * .30f, g * .14f), Size(g * .58f, g * .27f), CornerRadius(g * .13f))
                drawOval(Color(0xFFEDEAF5), b + Offset(-g * .05f, g * .02f), Size(g * .28f, g * .10f), alpha = .8f)
                val n = b + Offset(g * .30f, -g * .18f); for (m in intArrayOf(-1, 1)) poly(fur.dim(.15f), n + Offset(m * g * .07f - g * .03f, -g * .08f), n + Offset(m * g * .05f, -g * .25f), n + Offset(m * g * .11f + g * .03f, -g * .06f))
                ball(n, g * .15f, fur); egg(n + Offset(g * .12f, g * .05f), g * .10f, g * .07f, Color(0xFFEDEAF5)); drawCircle(BastionInk, g * .03f, n + Offset(g * .21f, g * .03f))
                for (m in intArrayOf(-1, 1)) { val e = n + Offset(g * .02f + m * g * .06f, -g * .04f); drawCircle(Color(0xFFFFE27A), g * .032f, e); drawCircle(BastionInk, g * .016f, e + Offset(g * .006f, 0f)) } }
            Bastion.KNIGHT -> { shade(f, g * .30f, g * .09f); val steel = Color(0xFFB8BDD0); val hip = f - Offset(0f, g * .22f + bob)
                for (m in intArrayOf(-1, 1)) { val foot = f + Offset(m * g * .10f + m * w * g * .05f, -maxOf(0f, m * w) * g * .06f); stick(hip + Offset(m * g * .08f, 0f), foot - Offset(0f, g * .03f), g * .11f, steel.dim(.3f)); drawOval(Color(0xFF4A4458), foot - Offset(g * .08f, g * .05f), Size(g * .17f, g * .08f)) }
                drawRoundRect(Brush.linearGradient(listOf(steel.warm(.4f), steel, steel.dim(.35f)), hip - Offset(g * .24f, g * .40f), hip + Offset(g * .24f, 0f)), hip - Offset(g * .24f, g * .40f), Size(g * .48f, g * .44f), CornerRadius(g * .16f))
                val head = hip - Offset(0f, g * .58f); ball(head, g * .22f, steel); drawRoundRect(BastionInk, head + Offset(-g * .13f, -g * .03f), Size(g * .26f, g * .06f), CornerRadius(g * .03f))
                for (m in intArrayOf(-1, 1)) drawCircle(Color(0xFFFFE27A), g * .022f, head + Offset(m * g * .06f + g * .02f, 0f))
                val plume = head - Offset(0f, g * .22f); for (k in 0..3) ball(plume + Offset(-g * .05f * k, -g * .02f * k + g * .01f * w), g * (.07f - k * .008f), Color(0xFFE8475A))
                // The big shield in front.
                val sh = hip + Offset(g * .14f, -g * .22f); val sp = Path().apply { moveTo(sh.x - g * .17f, sh.y - g * .22f); lineTo(sh.x + g * .17f, sh.y - g * .22f); lineTo(sh.x + g * .17f, sh.y + g * .04f); quadraticTo(sh.x + g * .14f, sh.y + g * .22f, sh.x, sh.y + g * .28f); quadraticTo(sh.x - g * .14f, sh.y + g * .22f, sh.x - g * .17f, sh.y + g * .04f); close() }
                drawPath(sp, Brush.linearGradient(listOf(Color(0xFF6FA0F0), Color(0xFF2D56B8)), sh - Offset(g * .17f, g * .22f), sh + Offset(g * .17f, g * .28f))); drawPath(sp, Color(0xFFE9D8A8), style = Stroke(g * .035f))
                drawLine(Color(0xFFE9D8A8), sh - Offset(0f, g * .18f), sh + Offset(0f, g * .22f), g * .03f); drawLine(Color(0xFFE9D8A8), sh - Offset(g * .13f, g * .02f), sh + Offset(g * .13f, -g * .02f), g * .03f) }
            Bastion.BAT -> { val fly = f - Offset(0f, g * (.62f + .06f * wave(step * 2f))); shade(f, g * .22f, g * .06f, .18f); val col = Color(0xFF7D5BC4); val flap = wave(step * 3f)
                for (m in intArrayOf(-1, 1)) { val tip = fly + Offset(m * g * .48f, -g * (.18f + .2f * flap)); val wp = Path().apply { moveTo(fly.x + m * g * .1f, fly.y - g * .06f); quadraticTo(fly.x + m * g * .3f, fly.y - g * (.3f + .15f * flap), tip.x, tip.y); quadraticTo(fly.x + m * g * .36f, fly.y + g * .02f, fly.x + m * g * .30f, fly.y + g * .10f); quadraticTo(fly.x + m * g * .2f, fly.y + g * .02f, fly.x + m * g * .1f, fly.y + g * .08f); close() }
                    drawPath(wp, Brush.verticalGradient(listOf(col.warm(.2f), col.dim(.35f)), fly.y - g * .4f, fly.y + g * .1f)) }
                egg(fly, g * .17f, g * .19f, col); for (m in intArrayOf(-1, 1)) poly(col.dim(.1f), fly + Offset(m * g * .05f, -g * .14f), fly + Offset(m * g * .11f, -g * .30f), fly + Offset(m * g * .14f, -g * .10f))
                bastionEyes(fly + Offset(0f, -g * .03f), g * .11f, .3f); poly(Color.White, fly + Offset(-g * .045f, g * .06f), fly + Offset(-g * .03f, g * .11f), fly + Offset(-g * .015f, g * .06f)); poly(Color.White, fly + Offset(g * .015f, g * .06f), fly + Offset(g * .03f, g * .11f), fly + Offset(g * .045f, g * .06f)) }
            Bastion.SLIME, Bastion.BLOB -> { val small = kind == Bastion.BLOB; val k = if (small) .62f else 1f; val hop = abs(sin(step * PI.toFloat() * 2f)); val sq = 1f + .12f * (1f - hop); val col = if (small) Color(0xFF6FE0C0) else Color(0xFF4FC7A8)
                shade(f, g * .28f * k, g * .08f * k); val c = f - Offset(0f, g * (.20f * k + .10f * hop * k))
                val rx = g * .30f * k * sq; val ry = g * .24f * k / sq; val bp = Path().apply { moveTo(c.x - rx, c.y + ry * .8f); cubicTo(c.x - rx * 1.1f, c.y - ry * .4f, c.x - rx * .5f, c.y - ry * 1.3f, c.x, c.y - ry * 1.25f); cubicTo(c.x + rx * .5f, c.y - ry * 1.3f, c.x + rx * 1.1f, c.y - ry * .4f, c.x + rx, c.y + ry * .8f); quadraticTo(c.x, c.y + ry * 1.05f, c.x - rx, c.y + ry * .8f); close() }
                drawPath(bp, com.topgames.ui.SafeBrush.radialGradient(listOf(col.warm(.5f), col, col.dim(.35f)), c - Offset(rx * .4f, ry * .6f), rx * 1.6f), alpha = .93f)
                drawOval(Color.White.copy(alpha = .55f), c - Offset(rx * .55f, ry * .95f), Size(rx * .45f, ry * .35f)); bastionEyes(c + Offset(g * .02f * k, -ry * .2f), g * .13f * k, .4f); drawArc(BastionInk, 20f, 140f, false, c + Offset(-g * .05f * k, ry * .15f), Size(g * .12f * k, g * .07f * k), style = Stroke(g * .022f * k, cap = StrokeCap.Round)) }
            else -> { shade(f, g * .36f, g * .10f); val skin = Color(0xFF9AA86A); val hip = f - Offset(0f, g * .26f + bob)
                for (m in intArrayOf(-1, 1)) { val foot = f + Offset(m * g * .14f + m * w * g * .05f, -maxOf(0f, m * w) * g * .06f); stick(hip + Offset(m * g * .11f, 0f), foot - Offset(0f, g * .04f), g * .15f, skin.dim(.3f)); drawOval(skin.dim(.45f), foot - Offset(g * .10f, g * .06f), Size(g * .21f, g * .10f)) }
                egg(hip - Offset(0f, g * .22f), g * .33f, g * .30f, skin); egg(hip - Offset(-g * .02f, g * .16f), g * .20f, g * .17f, Color(0xFFD9CFA0))
                drawRoundRect(Color(0xFF7A4A2A), hip - Offset(g * .30f, g * .06f), Size(g * .60f, g * .10f), CornerRadius(g * .04f))
                val hand = hip + Offset(g * .34f, -g * .30f); stick(hip + Offset(g * .22f, -g * .38f), hand, g * .11f, skin.dim(.1f)); stick(hand, hand + Offset(g * .18f, -g * .40f + w * g * .03f), g * .10f, Color(0xFF7A4A2A)); egg(hand + Offset(g * .22f, -g * .46f), g * .11f, g * .13f, Color(0xFF8A5A30))
                val head = hip - Offset(-g * .04f, g * .60f); ball(head, g * .20f, skin); bastionEyes(head + Offset(g * .02f, -g * .03f), g * .13f, .4f, angry = true)
                for (m in intArrayOf(-1, 1)) poly(Color(0xFFFFF6E0), head + Offset(m * g * .07f, g * .08f), head + Offset(m * g * .09f, -g * .02f), head + Offset(m * g * .11f, g * .09f))
                drawArc(BastionInk, 200f, 140f, false, head + Offset(-g * .08f, g * .06f), Size(g * .16f, g * .08f), style = Stroke(g * .025f, cap = StrokeCap.Round))
                val crown = head - Offset(0f, g * .18f); poly(Color(0xFFFFC94A), crown + Offset(-g * .12f, 0f), crown + Offset(-g * .14f, -g * .12f), crown + Offset(-g * .05f, -g * .05f), crown + Offset(0f, -g * .15f), crown + Offset(g * .05f, -g * .05f), crown + Offset(g * .14f, -g * .12f)); drawRect(Color(0xFFFFC94A), crown + Offset(-g * .12f, -g * .02f), Size(g * .26f, g * .04f)) }
        }
    }
    if (flash) drawCircle(Color.White, g * .30f, f - Offset(0f, g * .35f), alpha = .35f)
}

/** Health over a creature's head. */
internal fun DrawScope.drawBastionBar(c: Offset, w: Float, part: Float, chill: Boolean) {
    drawRoundRect(Color(0xFF2A1650).copy(alpha = .55f), c - Offset(w / 2 + w * .05f, w * .07f), Size(w * 1.1f, w * .14f), CornerRadius(w * .07f))
    val col = if (chill) Color(0xFF7FD6FF) else if (part > .5f) Color(0xFF6BD86B) else if (part > .25f) Color(0xFFFFC94A) else Color(0xFFF0694F)
    drawRoundRect(col, c - Offset(w / 2, w * .04f), Size(w * part.coerceIn(.04f, 1f), w * .08f), CornerRadius(w * .04f))
}

/** Arrows, balls, shards and shells: [dir] is the way it flies on screen, [lift] how high above its shadow. */
internal fun DrawScope.drawBastionShot(at: Offset, u: Float, kind: Int, dir: Offset, lift: Float, t: Float) {
    val l = dir.getDistance().coerceAtLeast(.001f); val d = dir / l; val p = at - Offset(0f, lift)
    if (lift > u * .05f) shade(at, u * .07f, u * .03f, .22f)
    when (kind) {
        Bastion.ARROW -> { drawLine(Color(0xFF7A4A2A), p - d * u * .20f, p + d * u * .12f, u * .025f, StrokeCap.Round); poly(Color(0xFFDCD6E2), p + d * u * .20f, p + d * u * .10f + Offset(-d.y, d.x) * u * .05f, p + d * u * .10f - Offset(-d.y, d.x) * u * .05f)
            for (m in intArrayOf(-1, 1)) drawLine(Color.White, p - d * u * .18f, p - d * u * .26f + Offset(-d.y, d.x) * (m * u * .05f), u * .02f, StrokeCap.Round) }
        Bastion.FROST -> { drawLine(Color(0xFFBFF4FF), p - d * u * .32f, p, u * .07f, StrokeCap.Round, alpha = .35f); withTransform({ rotate(t * 400f, p) }) { poly(Brush.linearGradient(listOf(Color.White, Color(0xFF6FC8F0)), p - Offset(u * .06f, u * .1f), p + Offset(u * .06f, u * .1f)), p - Offset(0f, u * .11f), p + Offset(u * .06f, 0f), p + Offset(0f, u * .11f), p - Offset(u * .06f, 0f)) } }
        Bastion.CANNON -> ball(p, u * .09f, Color(0xFF3A3448))
        else -> { ball(p, u * .12f, Color(0xFF4A4458)); drawLine(Color(0xFFFFB25E), p - d * u * .12f, p - d * u * .22f, u * .05f, StrokeCap.Round, alpha = .8f) }
    }
}

/** The castle wall at the end of the road, with our gate open in the middle. [shake] when something got through. */
internal fun DrawScope.drawBastionGate(c: Offset, u: Float, t: Float, shake: Float, across: Boolean) {
    withTransform({ translate(shake * u * .03f * wave(t * 9f), 0f); if (!across) rotate(-90f, c) }) {
        val stone = Color(0xFFD8CCBA); val w = u * 1.5f; val h = u * .62f
        shade(c + Offset(u * .1f, u * .05f), w * .6f, u * .14f, .3f)
        for (m in intArrayOf(-1, 1)) { val tw = c + Offset(m * u * .62f, 0f); drawRect(Brush.horizontalGradient(listOf(stone.warm(.3f), stone, stone.dim(.3f)), tw.x - u * .2f, tw.x + u * .2f), Offset(tw.x - u * .2f, tw.y - h * 1.35f), Size(u * .4f, h * 1.35f))
            for (k in 0..2) drawRect(stone.warm(.2f), Offset(tw.x - u * .2f + k * u * .15f, tw.y - h * 1.35f - u * .09f), Size(u * .10f, u * .09f))
            poly(Brush.horizontalGradient(listOf(Color(0xFF5A86E0), Color(0xFF2D4FA0)), tw.x - u * .24f, tw.x + u * .24f), Offset(tw.x - u * .25f, tw.y - h * 1.35f - u * .02f), Offset(tw.x, tw.y - h * 1.35f - u * .42f), Offset(tw.x + u * .25f, tw.y - h * 1.35f - u * .02f))
            val pole = Offset(tw.x, tw.y - h * 1.35f - u * .42f); stick(pole, pole - Offset(0f, u * .2f), u * .02f, Color(0xFF6B3A1E)); poly(Color(0xFFFFD45E), pole - Offset(0f, u * .2f), pole - Offset(-u * .2f, u * .15f - wave(t * 1.4f + m) * u * .025f), pole - Offset(0f, u * .1f))
            drawRoundRect(Color(0xFF3B2230), Offset(tw.x - u * .05f, tw.y - h * .95f), Size(u * .1f, u * .16f), CornerRadius(u * .05f)) }
        drawRect(Brush.verticalGradient(listOf(stone.warm(.15f), stone.dim(.15f)), c.y - h, c.y), Offset(c.x - u * .42f, c.y - h), Size(u * .84f, h))
        drawArc(Color(0xFF4A2E22), 180f, 180f, true, Offset(c.x - u * .26f, c.y - h * .82f), Size(u * .52f, h * .6f)); drawRect(Color(0xFF4A2E22), Offset(c.x - u * .26f, c.y - h * .52f), Size(u * .52f, h * .52f))
        for (k in 0..3) drawLine(Color(0xFF8A6A48), Offset(c.x - u * .2f + k * u * .13f, c.y - h * .75f), Offset(c.x - u * .2f + k * u * .13f, c.y), u * .02f)
    }
}

/** A tree for the edges of the map; [kind] 0 round, 1 pine. */
internal fun DrawScope.drawBastionTree(at: Offset, s: Float, kind: Int) = drawTree(at, s, if (kind == 1) 1 else if (kind == 2) 4 else 0)
