package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.topgames.core.games.Card
import com.topgames.core.games.ColourMatch
import com.topgames.core.games.ColourSign
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The cards and the faces of Colour Match. Every colour also has its own sign: sun, star, leaf and moon, so nobody needs to tell colours apart.

internal val MatchColours = listOf(Color(0xFFE8473F), Color(0xFFF2A31B), Color(0xFF12A091), Color(0xFF7C50D4))
private val MatchDeep = listOf(Color(0xFFB62A2F), Color(0xFFC9740A), Color(0xFF0A6F6C), Color(0xFF4F2CA0))
private val Night = Color(0xFF262B4A)

internal fun DrawScope.matchSign(k: Int, c: Offset, r: Float, color: Color) {
    fun at(a: Float, d: Float) = c + Offset(cos(a) * d, sin(a) * d)
    val pi = PI.toFloat()
    when (k) {
        0 -> { drawCircle(color, r * .50f, c); for (i in 0..7) { val a = i * pi / 4; drawLine(color, at(a, r * .70f), at(a, r * .96f), r * .22f, StrokeCap.Round) } }
        1 -> drawPath(Path().apply { for (i in 0..9) { val p = at(-pi / 2 + i * pi / 5, if (i % 2 == 0) r else r * .47f); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }, color)
        2 -> { drawPath(Path().apply { moveTo(c.x + r * .72f, c.y - r * .88f); cubicTo(c.x + r * .98f, c.y + r * .25f, c.x + r * .30f, c.y + r * .95f, c.x - r * .46f, c.y + r * .62f); cubicTo(c.x - r * 1.0f, c.y + r * .10f, c.x - r * .45f, c.y - r * .72f, c.x + r * .72f, c.y - r * .88f); close() }, color); drawLine(color, c + Offset(-r * .40f, r * .52f), c + Offset(-r * .86f, r * .98f), r * .18f, StrokeCap.Round) }
        else -> drawPath(Path().apply { moveTo(c.x + r * .30f, c.y - r * .94f); cubicTo(c.x - r * 1.05f, c.y - r * .95f, c.x - r * 1.22f, c.y + r * .85f, c.x + r * .05f, c.y + r * .95f); cubicTo(c.x + r * .45f, c.y + r * .97f, c.x + r * .78f, c.y + r * .72f, c.x + r * .90f, c.y + r * .42f); cubicTo(c.x - r * .10f, c.y + r * .75f, c.x - r * .52f, c.y - r * .35f, c.x + r * .30f, c.y - r * .94f); close() }, color)
    }
}

private fun DrawScope.figure(text: String, c: Offset, cap: Float, color: Color, ink: TextMeasurer, edge: Color? = null, under: Boolean = false) {
    val m = ink.measure(text, TextStyle(color, fontSize = (cap * 1.38f / density).sp / fontScale, fontWeight = FontWeight.Black)); val at = c - Offset(m.size.width / 2f, m.size.height / 2f)
    if (edge != null) { drawText(m, edge, at + Offset(0f, cap * .07f)); for (i in 0..7) { val a = i * PI.toFloat() / 4; drawText(m, edge, at + Offset(cos(a) * cap * .055f, sin(a) * cap * .055f)) } }
    drawText(m, color, at); if (under) { val y = c.y + cap * .66f; val w = cap * .26f; if (edge != null) drawLine(edge, Offset(c.x - w, y), Offset(c.x + w, y), cap * .19f, StrokeCap.Round); drawLine(color, Offset(c.x - w, y), Offset(c.x + w, y), cap * .10f, StrokeCap.Round) }
}

/** Two arrows chasing each other. */
private fun DrawScope.turning(c: Offset, r: Float, color: Color) {
    for (i in 0..1) rotate(i * 180f, c) {
        drawArc(color, 200f, 118f, false, c - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(r * .34f, cap = StrokeCap.Round)); val a = 322f * PI.toFloat() / 180f; val p = c + Offset(cos(a) * r, sin(a) * r)
        rotate(52f, p) { drawPath(Path().apply { moveTo(p.x - r * .28f, p.y - r * .46f); lineTo(p.x + r * .50f, p.y); lineTo(p.x - r * .28f, p.y + r * .46f); close() }, color) }
    }
}
/** A hand raised to stop: the next player sits out. */
private fun DrawScope.skipping(c: Offset, r: Float, color: Color) {
    drawCircle(color, r * .86f, c, style = Stroke(r * .30f)); rotate(45f, c) { drawLine(color, c - Offset(r * .78f, 0f), c + Offset(r * .78f, 0f), r * .30f) }
}
private fun DrawScope.little(c: Offset, h: Float, turn: Float, color: Color) = rotate(turn, c) { val w = h * .70f; val o = c - Offset(w / 2, h / 2); drawRoundRect(Color.Black.copy(alpha = .22f), o + Offset(0f, h * .05f), Size(w, h), CornerRadius(h * .12f)); drawRoundRect(Color.White, o, Size(w, h), CornerRadius(h * .12f)); drawRoundRect(color, o + Offset(h * .06f, h * .06f), Size(w - h * .12f, h * .88f), CornerRadius(h * .08f)) }
private fun DrawScope.flower(c: Offset, r: Float) { for (i in 0..3) rotate(45f + i * 90f, c) { drawOval(Brush.verticalGradient(listOf(lerp(MatchColours[i], Color.White, .22f), MatchColours[i]), c.y - r, c.y), Offset(c.x - r * .36f, c.y - r), Size(r * .72f, r * .98f)) } }

internal fun DrawScope.matchFace(card: Card, ink: TextMeasurer) {
    val w = size.width; val h = size.height; val m = w * .055f; val c = center; val k = ColourMatch.colour(card); val sign = ColourMatch.sign(card); drawPaper()
    val area = Path().apply { addRoundRect(RoundRect(m, m, w - m, h - m, CornerRadius(w * .065f))) }; val base = if (k >= 0) MatchColours[k] else Night; val deep = if (k >= 0) MatchDeep[k] else Color(0xFF10132A)
    clipPath(area) {
        drawRect(Brush.linearGradient(listOf(lerp(base, Color.White, .16f), base, lerp(base, deep, .75f)), Offset.Zero, Offset(w, h)))
        if (k >= 0) { val s = w * .25f; for (y in -4..4) for (x in -3..3) matchSign(k, Offset(c.x + (x + (if (y % 2 == 0) 0f else .5f)) * s, c.y + y * s * .84f), s * .24f, Color.White.copy(alpha = .13f)) }
        else for (i in 0..23) { val a = i * PI.toFloat() / 12; drawLine(Color.White.copy(alpha = .07f), c, c + Offset(cos(a) * h, sin(a) * h), w * .03f) }
        // A scalloped plate in the middle.
        val r = w * .335f; for ((grow, col) in listOf(1.09f to deep.copy(alpha = .45f), 1f to Color(0xFFFFFBF2))) { for (i in 0..11) { val a = i * PI.toFloat() / 6; drawCircle(col, r * .28f * grow, c + Offset(cos(a) * r * .80f * grow, sin(a) * r * .80f * grow + if (grow > 1f) w * .012f else 0f)) }; drawCircle(col, r * .86f * grow, c + Offset(0f, if (grow > 1f) w * .012f else 0f)) }
        when (sign) {
            ColourSign.NUMBER -> { val n = ColourMatch.number(card); figure("$n", c, w * .36f, base.let { if (k == 1) lerp(it, MatchDeep[1], .55f) else it }, ink, under = n == 6 || n == 9) }
            ColourSign.SKIP -> skipping(c, r * .68f, if (k == 1) lerp(base, deep, .55f) else base); ColourSign.TURN -> turning(c, r * .56f, if (k == 1) lerp(base, deep, .55f) else base)
            ColourSign.TWO -> { little(c + Offset(-r * .24f, r * .06f), r * 1.12f, -12f, lerp(base, deep, .4f)); little(c + Offset(r * .26f, -r * .02f), r * 1.12f, 11f, base) }
            ColourSign.CHOOSE -> { flower(c, r * .86f); drawCircle(Color.White, r * .24f, c); drawCircle(Color(0xFFFFC93C), r * .15f, c) }
            ColourSign.FOUR -> for (i in 0..3) little(c + Offset((i - 1.5f) * r * .36f, r * .04f + (i - 1.5f) * (i - 1.5f) * r * .05f), r * 1.02f, (i - 1.5f) * 12f, MatchColours[i])
        }
        for (turned in 0..1) rotate(turned * 180f, c) {
            val at = Offset(w * .205f, h * .125f); val edge = deep
            when (sign) { ColourSign.NUMBER -> { val n = ColourMatch.number(card); figure("$n", at, w * .20f, Color.White, ink, edge, n == 6 || n == 9) }; ColourSign.TWO -> figure("+2", at + Offset(w * .02f, 0f), w * .175f, Color.White, ink, edge); ColourSign.FOUR -> figure("+4", at + Offset(w * .02f, 0f), w * .175f, Color.White, ink, Color.Black); ColourSign.SKIP -> { skipping(at, w * .105f, edge); skipping(at, w * .095f, Color.White) }; ColourSign.TURN -> turning(at, w * .080f, Color.White); ColourSign.CHOOSE -> flower(at, w * .125f) }
            if (k >= 0) matchSign(k, Offset(w * .205f, h * .275f), w * .075f, Color.White)
        }
    }
    drawPath(area, deep.copy(alpha = .6f), style = Stroke((w * .010f).coerceAtLeast(1f)))
}
internal fun CardArt.match(card: Card, ink: TextMeasurer): ImageBitmap { val twin = if (card.id < 100 && card.id % 25 in 2..24 && card.id % 2 == card.id / 25 % 2) Card(card.id - 1) else if (card.id in 101..103) Card(100) else if (card.id > 104) Card(104) else card; return own("m${twin.id}") { matchFace(twin, ink) } }

// ==================== FACES ====================

internal val MatchNames = listOf("You", "Mia", "Leo", "Nora")

/** A friendly face in a round frame. [mood]: 1 laughs, 0 smiles, -1 is cross. [shut]: eyes closed. */
internal fun DrawScope.matchPlayer(who: Int, c: Offset, r: Float, mood: Float, shut: Boolean = false) {
    val skin = listOf(Color(0xFFF2C39B), Color(0xFF9A6240), Color(0xFFF7CDA9), Color(0xFFDDA274))[who]; val hair = listOf(Color(0xFF4A2C1A), Color(0xFF241A1C), Color(0xFFC9622B), Color(0xFF3B2320))[who]; val wear = listOf(MatchColours[1], Color(0xFFF4B63A), Color(0xFF3E9E6E), Color(0xFFE2626B))[who]; val back = listOf(Color(0xFFCFE3F7), Color(0xFFBFE6DF), Color(0xFFF7E0B4), Color(0xFFDCD0F4))[who]
    drawCircle(Color.Black.copy(alpha = .25f), r * 1.05f, c + Offset(0f, r * .08f)); drawCircle(Color.White, r * 1.06f, c); val ring = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - r * .96f, c.y - r * .96f, c.x + r * .96f, c.y + r * .96f)) }; val line = lerp(skin, Color(0xFF3A1A10), .55f); val h = c + Offset(0f, -r * .06f)
    clipPath(ring) {
        drawRect(Brush.verticalGradient(listOf(lerp(back, Color.White, .4f), back), c.y - r, c.y + r), c - Offset(r, r), Size(2 * r, 2 * r))
        // Hair behind the head.
        when (who) { 1 -> for (i in 0..11) { val a = i * PI.toFloat() / 6; drawCircle(hair, r * .30f, h + Offset(cos(a) * r * .52f, -r * .16f + sin(a) * r * .50f)) }; 3 -> drawRoundRect(hair, h - Offset(r * .64f, r * .66f), Size(r * 1.28f, r * 1.55f), CornerRadius(r * .60f)) ; else -> drawCircle(hair, r * .60f, h + Offset(0f, -r * .12f)) }
        drawOval(Brush.verticalGradient(listOf(lerp(wear, Color.White, .2f), wear), c.y + r * .5f, c.y + r), c + Offset(-r * .82f, r * .58f), Size(r * 1.64f, r * 1.1f)); drawRoundRect(lerp(skin, line, .22f), c + Offset(-r * .17f, r * .34f), Size(r * .34f, r * .36f), CornerRadius(r * .12f))
        for (q in listOf(-1f, 1f)) drawCircle(lerp(skin, line, .10f), r * .12f, h + Offset(q * r * .52f, r * .06f)); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(skin, Color.White, .18f), skin, lerp(skin, line, .12f)), h - Offset(r * .15f, r * .2f), r * .95f), h - Offset(r * .51f, r * .56f), Size(r * 1.02f, r * 1.14f))
        for (q in listOf(-1f, 1f)) drawCircle(Color(0xFFF0685F).copy(alpha = .20f + .14f * mood.coerceAtLeast(0f)), r * .13f, h + Offset(q * r * .33f, r * .22f))
        // Hair in front.
        when (who) {
            1 -> for (i in 0..5) drawCircle(hair, r * .21f, h + Offset((i - 2.5f) * r * .19f, -r * (.50f - .05f * (i - 2.5f) * (i - 2.5f) * .5f)))
            2 -> drawPath(Path().apply { moveTo(h.x - r * .55f, h.y - r * .10f); cubicTo(h.x - r * .68f, h.y - r * .80f, h.x + r * .10f, h.y - r * .92f, h.x + r * .50f, h.y - r * .58f); cubicTo(h.x + r * .64f, h.y - r * .42f, h.x + r * .58f, h.y - r * .20f, h.x + r * .52f, h.y - r * .10f); cubicTo(h.x + r * .42f, h.y - r * .36f, h.x + r * .05f, h.y - r * .22f, h.x - r * .22f, h.y - r * .40f); cubicTo(h.x - r * .30f, h.y - r * .28f, h.x - r * .46f, h.y - r * .26f, h.x - r * .55f, h.y - r * .10f); close() }, hair)
            3 -> { drawPath(Path().apply { moveTo(h.x - r * .60f, h.y + r * .10f); cubicTo(h.x - r * .72f, h.y - r * .86f, h.x + r * .72f, h.y - r * .86f, h.x + r * .60f, h.y + r * .10f); cubicTo(h.x + r * .52f, h.y - r * .22f, h.x + r * .30f, h.y - r * .36f, h.x + r * .04f, h.y - r * .44f); cubicTo(h.x - r * .10f, h.y - r * .26f, h.x - r * .46f, h.y - r * .22f, h.x - r * .60f, h.y + r * .10f); close() }, hair); matchSign(1, h + Offset(r * .44f, -r * .40f), r * .15f, Color(0xFFFFD45E)) }
            else -> drawArc(hair, 190f, 160f, true, h - Offset(r * .54f, r * .62f), Size(r * 1.08f, r * .72f))
        }
        for (q in listOf(-1f, 1f)) { val e = h + Offset(q * r * .21f, r * .02f); if (shut || mood > .6f) drawArc(Color(0xFF2A1714), 200f, 140f, false, e - Offset(r * .10f, r * .05f), Size(r * .20f, r * .16f), style = Stroke(r * .055f, cap = StrokeCap.Round)) else { drawOval(Color.White, e - Offset(r * .105f, r * .115f), Size(r * .21f, r * .23f)); drawCircle(Color(0xFF2A1714), r * .075f, e + Offset(0f, r * .015f)); drawCircle(Color.White, r * .025f, e + Offset(r * .025f, -r * .015f)) }
            val lift = r * (.20f + .05f * mood); drawLine(hair, e + Offset(-q * r * .10f, -lift + (if (mood < 0) -r * .04f else 0f)), e + Offset(q * r * .11f, -lift + (if (mood < 0) r * .02f else r * .015f)), r * .055f, StrokeCap.Round) }
        if (who == 2) { for (q in listOf(-1f, 1f)) drawCircle(Color(0xFF2F3A52), r * .165f, h + Offset(q * r * .21f, r * .02f), style = Stroke(r * .045f)); drawLine(Color(0xFF2F3A52), h + Offset(-r * .05f, 0f), h + Offset(r * .05f, 0f), r * .045f) }
        drawArc(line.copy(alpha = .6f), 40f, 100f, false, h + Offset(-r * .06f, r * .06f), Size(r * .12f, r * .10f), style = Stroke(r * .035f, cap = StrokeCap.Round)); val mouth = h + Offset(0f, r * .30f)
        if (mood > .6f) { drawPath(Path().apply { moveTo(mouth.x - r * .20f, mouth.y - r * .05f); quadraticTo(mouth.x, mouth.y + r * .02f, mouth.x + r * .20f, mouth.y - r * .05f); quadraticTo(mouth.x, mouth.y + r * .34f, mouth.x - r * .20f, mouth.y - r * .05f); close() }, Color(0xFF7A2230)); drawArc(Color.White, 15f, 150f, true, mouth + Offset(-r * .15f, -r * .11f), Size(r * .30f, r * .15f)) }
        else drawPath(Path().apply { val bend = r * (if (mood < 0f) -.10f else .11f); moveTo(mouth.x - r * .15f, mouth.y - bend * .3f); quadraticTo(mouth.x, mouth.y + bend, mouth.x + r * .15f, mouth.y - bend * .3f) }, Color(0xFF8A3A3A), style = Stroke(r * .055f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
