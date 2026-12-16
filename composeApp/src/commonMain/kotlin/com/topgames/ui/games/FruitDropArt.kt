package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal val FruitNames = listOf("cherry", "strawberry", "grape", "mandarin", "lemon", "apple", "pear", "peach", "pineapple", "melon", "watermelon")
internal val FruitPlurals = listOf("cherries", "strawberries", "grapes", "mandarins", "lemons", "apples", "pears", "peaches", "pineapples", "melons", "watermelons")
internal val FruitJuice = listOf(0xFFE5264A, 0xFFFF4F6E, 0xFF9A4FD6, 0xFFFF9228, 0xFFFFDC3A, 0xFFF0413C, 0xFFB6DC44, 0xFFFF9E86, 0xFFFFC93A, 0xFFBFE89A, 0xFFFF5468).map { Color(it) }
internal enum class FruitMood { CALM, HAPPY, SURPRISED, WORRIED }

private const val ROUND = "M50 0A50 50 0 1 1 50 100A50 50 0 1 1 50 0Z"
private fun DrawScope.leaf(d: String) { solid(d, Color(0xFFA6E86A), Color(0xFF2E8B3C), Color(0xFF1D6128), 2f) }
private fun DrawScope.stalk(d: String, w: Float = 6f) { line(d, Color(0xFF5E3A1A), w); line(d, Color(0xFFA8753E), w * .45f) }

/** A fruit of width [s] round [c], lying turned by [turn] degrees. Light always falls from the upper left, however it rolls. */
internal fun DrawScope.drawFruit(kind: Int, c: Offset, s: Float, mood: FruitMood = FruitMood.CALM, turn: Float = 0f) { sheet(c, s, turn) { fruitBody(kind); fruitFace(kind, mood) }; sheet(c, s) { fruitLight(kind) } }

internal fun DrawScope.fruitBody(kind: Int) {
    when (kind) {
        0 -> { stalk("M50 8C52 -8 60 -22 74 -30", 7f); leaf("M62 -14C72 -34 96 -34 104 -24C94 -8 76 -4 62 -14Z"); solid(ROUND, Color(0xFFFF7088), Color(0xFFB80F32), Color(0xFF7A0620), 3f); flat("M36 8C44 16 56 16 64 8C58 2 42 2 36 8Z", Color(0xAA7A0620)) }
        1 -> { solid("M50 6C70 -4 98 6 99 34C100 66 70 96 50 100C30 96 0 66 1 34C2 6 30 -4 50 6Z", Color(0xFFFF8A94), Color(0xFFDE1F44), Color(0xFF98102C), 2.6f)
            for ((x, y) in listOf(20f to 30f, 80f to 30f, 12f to 48f, 88f to 48f, 24f to 70f, 76f to 70f, 38f to 88f, 62f to 88f, 50f to 78f, 36f to 24f, 64f to 24f)) { drawOval(Color(0x77980F2A), Offset(x - 2.8f, y - 3.4f), Size(5.6f, 8.6f)); drawOval(Color(0xFFFFE08A), Offset(x - 2.2f, y - 3.4f), Size(4.4f, 7f)) }
            stalk("M50 2L52 -12", 6f); leaf("M50 10C44 18 34 20 26 16C30 12 30 8 28 4C20 6 12 4 8 -2C20 -8 34 -8 44 -4C48 -8 54 -8 58 -4C68 -8 82 -8 92 -2C88 4 80 6 72 4C70 8 70 12 74 16C66 20 56 18 50 10Z") }
        2 -> { stalk("M50 6L50 -12", 7f); leaf("M52 -4C62 -22 84 -22 92 -12C84 2 66 6 52 -4Z"); for ((x, y) in listOf(50f to 14f, 24f to 20f, 76f to 20f, 12f to 44f, 88f to 44f, 16f to 68f, 84f to 68f, 34f to 86f, 66f to 86f, 50f to 88f)) { drawCircle(Color(0xFF4A1A80), 15.5f, Offset(x, y)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD9A8FF), Color(0xFF9348D8), Color(0xFF5A1FA0)), Offset(x - 5f, y - 6f), 20f), 14f, Offset(x, y)) }
            drawCircle(Color(0xFF4A1A80), 35f, Offset(50f, 52f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFDDB0FF), Color(0xFFA055E4), Color(0xFF6A28B4)), Offset(38f, 36f), 46f), 33.4f, Offset(50f, 52f)) }
        3 -> { solid(ROUND, Color(0xFFFFC46A), Color(0xFFF07A10), Color(0xFFB04E06), 2.6f); val r = Random(4); repeat(34) { val a = r.nextFloat() * 6.28f; val d = 44f * r.nextFloat(); drawCircle(Color(0x44B04E06), 1.1f, Offset(50 + cos(a) * d, 50 + sin(a) * d)) }; flat("M38 8C42 2 58 2 62 8C58 14 42 14 38 8Z", Color(0x88B04E06)); solid("M44 4L50 -1L56 4L55 10L50 13L45 10Z", Color(0xFF9ADB62), Color(0xFF2E8B3C), Color(0xFF1D6128), 1.6f); leaf("M54 2C64 -16 90 -16 98 -4C88 10 68 14 54 2Z") }
        4 -> { solid("M50 2C72 2 86 12 93 30C96 37 106 42 106 50C106 58 96 63 93 70C86 88 72 98 50 98C28 98 14 88 7 70C4 63 -6 58 -6 50C-6 42 4 37 7 30C14 12 28 2 50 2Z", Color(0xFFFFF6A0), Color(0xFFF5BE12), Color(0xFFB88406), 2.4f); val r = Random(9); repeat(40) { val a = r.nextFloat() * 6.28f; val d = 43f * r.nextFloat(); drawCircle(Color(0x50C08A08), 1.2f, Offset(50 + cos(a) * d, 50 + sin(a) * d)) }; leaf("M50 5C46 -14 62 -26 78 -24C82 -8 70 6 50 5Z"); line("M53 1C60 -8 67 -15 74 -20", Color(0x99E8FFC4), 1.6f) }
        5 -> { stalk("M50 12C50 -2 54 -10 60 -16", 6f); solid("M50 8C62 -4 98 -4 100 40C101 72 78 101 62 100C56 99 54 97 50 97C46 97 44 99 38 100C22 101 -1 72 0 40C2 -4 38 -4 50 8Z", Color(0xFFFF8B78), Color(0xFFCC1526), Color(0xFF860A1A), 2.2f)
            line("M22 20C14 40 16 66 28 84M78 20C86 40 84 66 72 84M36 14C30 36 32 70 40 90M64 14C70 36 68 70 60 90", Color(0x30FFE08A), 4f); flat("M34 10C42 18 58 18 66 10C58 4 56 6 50 8C44 6 42 4 34 10Z", Color(0x99700816)); leaf("M56 0C64 -18 88 -20 98 -10C90 6 70 10 56 0Z"); line("M60 -2C70 -8 82 -11 92 -9", Color(0x99E8FFC4), 1.5f) }
        6 -> { stalk("M50 -8C50 -20 56 -26 62 -30", 5f); solid("M50 -12C66 -12 70 2 76 12C86 26 100 32 100 58C100 86 78 100 50 100C22 100 0 86 0 58C0 32 14 26 24 12C30 2 34 -12 50 -12Z", Color(0xFFF2FA9C), Color(0xFF94BC2A), Color(0xFF5C7C12), 2f); val r = Random(2); repeat(46) { val a = r.nextFloat() * 6.28f; val d = 45f * r.nextFloat(); drawCircle(Color(0x665C7C12), .9f, Offset(50 + cos(a) * d, 55 + sin(a) * d * .9f)) }; drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55FF9A5A), Color.Transparent), Offset(82f, 66f), 26f), Offset(58f, 40f), Size(44f, 52f)); leaf("M54 -14C64 -30 84 -30 92 -20C84 -6 66 -4 54 -14Z") }
        7 -> { solid(ROUND, Color(0xFFFFE2BE), Color(0xFFFF8A78), Color(0xFFC84E4A), 1.8f); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x77F2415E), Color.Transparent), Offset(78f, 60f), 42f), Offset(38f, 18f), Size(62f, 78f)); line("M52 3C66 22 68 44 60 62", Color(0x55B83A46), 3f); flat("M38 4C44 12 58 12 64 4C56 0 46 0 38 4Z", Color(0x88B83A46)); leaf("M50 4C40 -14 14 -18 4 -6C14 10 34 14 50 4Z"); leaf("M52 4C60 -14 84 -18 96 -8C86 8 68 12 52 4Z"); stalk("M51 5L52 -8", 4.4f) }
        8 -> { for ((a, l) in listOf(-52f to 26f, 52f to 26f, -32f to 34f, 32f to 34f, -14f to 40f, 14f to 40f, 0f to 44f)) rotate(a, Offset(50f, 8f)) { solid("M42 10C38 ${-l * .4f} 46 ${-l * .8f} 50 ${-l}C54 ${-l * .8f} 62 ${-l * .4f} 58 10Z", Color(0xFFA2E470), Color(0xFF2A8240), Color(0xFF185626), 1.6f) }
            solid(ROUND, Color(0xFFFFE27A), Color(0xFFE08A14), Color(0xFF965408), 2f); clipPath(MatchInk.path(ROUND)) { for (i in -5..11) { line("M${i * 16} -4L${i * 16 + 64} 104", Color(0x77A85E0A), 2.2f); line("M${i * 16 + 4} -4L${i * 16 - 60} 104", Color(0x77A85E0A), 2.2f) }; for (y in 0..7) for (x in 0..7) { val c = Offset(x * 16f + (if (y % 2 == 0) 2f else 10f), y * 13.6f + 4f); drawCircle(Color(0x66FFF6C0), 2.4f, c) } } }
        9 -> { solid(ROUND, Color(0xFFEAF7C4), Color(0xFF8DBF6A), Color(0xFF55803A), 1.6f); clipPath(MatchInk.path(ROUND)) { val r = Random(12); for (i in 0..9) { val x = 2f + i * 10.7f; val bend = (x - 50f) * .55f; line("M${50 + (x - 50) * .35f} -2C${x + bend * .5f} 24 ${x + bend * .5f + r.nextInt(6) - 3} 76 ${50 + (x - 50) * .35f} 102", Color(0xB3F8FBE2), 1.5f) }; for (i in 0..8) { val y = 6f + i * 11f; line("M-2 ${y + r.nextInt(6)}C20 ${y - 6 + r.nextInt(10)} 40 ${y + 8 - r.nextInt(8)} 60 ${y - 4 + r.nextInt(8)}C76 ${y + 4} 90 ${y - 4 + r.nextInt(8)} 102 ${y + r.nextInt(6)}", Color(0x99F8FBE2), 1.3f) } }
            stalk("M50 4L50 -12", 6f); stalk("M36 -13C44 -10 56 -10 66 -15", 5f) }
        else -> { solid(ROUND, Color(0xFF8EDB6C), Color(0xFF2B8A3A), Color(0xFF14522A), 1.6f); clipPath(MatchInk.path(ROUND)) { for ((i, x) in listOf(-4f, 17f, 39f, 61f, 83f, 104f).withIndex()) { val b = (x - 50f) * .42f; val d = StringBuilder("M50 -2"); for (k in 1..9) { val t = k / 10f; val bow = 4 * t * (1 - t); d.append("L${50 + (x - 50) * bow + (if (k % 2 == 0) 3.4f else -3.4f) + b * 0f} ${-2 + 104 * t}") }; d.append("L50 102"); line(d.toString(), Color(0xFF17602E), 8.5f - i % 2 * 1.5f) } }
            stalk("M50 2C48 -8 56 -14 62 -10C68 -5 60 1 56 -4", 4.2f) }
    }
}

internal fun DrawScope.fruitFace(kind: Int, mood: FruitMood) {
    val k = when (kind) { 0, 1 -> 1.22f; 2 -> .98f; 3, 4 -> 1.08f; 5, 6, 7 -> .96f; else -> .84f }; val y = when (kind) { 2 -> 52f; 5 -> 54f; 6 -> 58f; else -> 53f }; val gap = 17f * k; val dark = Color(0xFF3A1A1E); val m = Offset(50f, y)
    // On busy skin the face gets a soft bright patch.
    if (kind >= 8) drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf((if (kind == 8) Color(0xFFFFE08A) else if (kind == 9) Color(0xFFE4F3BE) else Color(0xFF7CCB62)).copy(alpha = .92f), (if (kind == 10) Color(0xFF7CCB62) else Color(0xFFF0E6A0)).copy(alpha = 0f)), m + Offset(0f, 4f), 38f), m + Offset(-38f, -24f), Size(76f, 56f))
    for (d in listOf(-1f, 1f)) { val e = m + Offset(d * gap, 0f)
        drawOval(Color(0xFFFF6E7E).copy(alpha = if (kind in listOf(0, 1, 5)) .75f else .55f), e + Offset(d * 8f * k - 6.5f * k, 7.5f * k), Size(13f * k, 8f * k))
        when (mood) {
            FruitMood.HAPPY -> line("M${e.x - 6.5f * k} ${e.y + 2 * k}C${e.x - 3 * k} ${e.y - 6 * k} ${e.x + 3 * k} ${e.y - 6 * k} ${e.x + 6.5f * k} ${e.y + 2 * k}", dark, 3.6f * k)
            else -> { val h = if (mood == FruitMood.SURPRISED) 8.2f * k else 7f * k; drawOval(dark, e - Offset(5.6f * k, h), Size(11.2f * k, h * 2)); drawCircle(Color.White, 2.7f * k, e + Offset(-1.6f * k, -h * .42f)); drawCircle(Color.White.copy(alpha = .8f), 1.2f * k, e + Offset(2f * k, h * .40f)); if (mood == FruitMood.WORRIED) line("M${e.x - 7 * k} ${e.y - 11 * k - d * 2.4f * k}L${e.x + 7 * k} ${e.y - 11 * k + d * 2.4f * k}", dark, 2.8f * k) }
        } }
    val b = m + Offset(0f, 9f * k)
    when (mood) {
        FruitMood.CALM -> line("M${b.x - 6 * k} ${b.y}C${b.x - 3 * k} ${b.y + 5.5f * k} ${b.x + 3 * k} ${b.y + 5.5f * k} ${b.x + 6 * k} ${b.y}", dark, 3f * k)
        FruitMood.HAPPY -> { val p = "M${b.x - 8 * k} ${b.y - 1}L${b.x + 8 * k} ${b.y - 1}C${b.x + 7 * k} ${b.y + 11 * k} ${b.x - 7 * k} ${b.y + 11 * k} ${b.x - 8 * k} ${b.y - 1}Z"; flat(p, dark); clipPath(MatchInk.path(p)) { drawCircle(Color(0xFFFF6A7C), 6f * k, b + Offset(0f, 10f * k)) } }
        FruitMood.SURPRISED -> drawOval(dark, b + Offset(-3.6f * k, -1f * k), Size(7.2f * k, 9f * k))
        FruitMood.WORRIED -> line("M${b.x - 6 * k} ${b.y + 4 * k}C${b.x - 3 * k} ${b.y - 1.5f * k} ${b.x + 3 * k} ${b.y - 1.5f * k} ${b.x + 6 * k} ${b.y + 4 * k}", dark, 3f * k)
    }
}

/** Gloss and shade. Kept apart from the fruit so that it stays in place while the fruit rolls. */
internal fun DrawScope.fruitLight(kind: Int) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.Transparent, .62f to Color.Transparent, 1f to Color(0x4A2A0A20), center = Offset(38f, 34f), radius = 72f), 49f, Offset(50f, 50f))
    val a = when (kind) { 7 -> .34f; 9 -> .40f; 3, 4 -> .55f; else -> .68f }; shine(25f, 23f, 14f, 26f, a, 44f); drawCircle(Color.White.copy(alpha = a), 3f, Offset(14f, 42f))
    drawArc(Color.White.copy(alpha = .22f), 30f, 70f, false, Offset(6f, 6f), Size(88f, 88f), style = Stroke(3.4f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
}

// ==================== THE BOX ====================

/** Places on screen for a box one unit wide. [u] is that width in pixels. */
internal class FruitLayout(size: Size) {
    val u = minOf(size.width / WIDE, size.height / HIGH); val at = Offset((size.width - u) / 2, (size.height - HIGH * u) / 2 + ABOVE * u)
    fun p(x: Float, y: Float) = at + Offset(x * u, y * u)
    companion object { const val WIDE = 1.12f; const val ABOVE = .30f; const val FOOT = .135f; const val HIGH = ABOVE + com.topgames.core.games.FruitDrop.DEEP + FOOT }
}

internal fun DrawScope.drawFruitBoxBack(l: FruitLayout, dark: Boolean) {
    val u = l.u; val deep = com.topgames.core.games.FruitDrop.DEEP
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55101828), Color.Transparent), l.p(.5f, deep + .13f), u * .60f), l.p(-.10f, deep + .085f), Size(u * 1.20f, u * .09f))
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0x30E6F2FF), Color(0x55C8DCF8)) else listOf(Color(0x66FFFFFF), Color(0xB8F4FBFF)), l.at.y, l.at.y + deep * u), l.at, Size(u, deep * u), CornerRadius(u * .03f))
    // The far rim and the far corners give the box its depth.
    drawRoundRect(Color.White.copy(alpha = .55f), l.p(.03f, .022f), Size(u * .94f, u * .010f), CornerRadius(u * .005f)); for (x in listOf(.035f, .958f)) drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .50f), Color.White.copy(alpha = .12f)), l.at.y, l.at.y + deep * u), l.p(x, .03f), Size(u * .007f, (deep - .06f) * u), CornerRadius(u * .003f))
    drawOval(Color(0x22204060), l.p(.02f, deep - .05f), Size(u * .96f, u * .08f))
}

internal fun DrawScope.drawFruitBoxFront(l: FruitLayout, warning: Float, ladder: Int, icon: DrawScope.(Int, Offset, Float, Float) -> Unit) {
    val u = l.u; val deep = com.topgames.core.games.FruitDrop.DEEP; val t = u * .030f
    for (d in 0..1) { val x = if (d == 0) l.at.x - t else l.at.x + u; drawRoundRect(Brush.horizontalGradient(listOf(Color(0xE6FFFFFF), Color(0x88BFDDF4), Color(0xCCE6F4FF), Color(0x9986AFD0)), x, x + t), Offset(x, l.at.y - u * .01f), Size(t, deep * u + u * .02f), CornerRadius(t * .5f)); drawRoundRect(Color(0x66507CA0), Offset(x, l.at.y - u * .01f), Size(t, deep * u + u * .02f), CornerRadius(t * .5f), style = Stroke(u * .003f)) }
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .60f), Color.White.copy(alpha = .06f)), l.at.y, l.at.y + deep * u * .8f), l.p(.050f, .06f), Size(u * .022f, deep * u * .66f), CornerRadius(u * .011f)); drawRoundRect(Color.White.copy(alpha = .22f), l.p(.086f, .09f), Size(u * .009f, deep * u * .34f), CornerRadius(u * .005f))
    // The line: quiet dashes, warm and pulsing only while something rests above it.
    val y = l.at.y + com.topgames.core.games.FruitDrop.LINE * u; val c = lerp(Color.White.copy(alpha = .75f), Color(0xFFF2385F), warning.coerceIn(0f, 1f)); for (i in 0 until 17) drawRoundRect(c, Offset(l.at.x + u * (.018f + i * .0572f), y - u * .004f), Size(u * .034f, u * (.008f + .005f * warning)), CornerRadius(u * .005f))
    drawWood(l.p(-.055f, deep), Size(u * 1.11f, u * .108f), u * .032f, MatchWood.Maple, 11, foot = u * .014f); drawHollow(l.p(-.030f, deep + .016f), Size(u * 1.06f, u * .076f), u * .036f, MatchWood.Maple, .26f)
    for (k in 0..10) icon(k, l.p(.026f + k * .0948f, deep + .0555f), u * (.048f + .0022f * k), if (k <= ladder) 1f else .42f)
}

/** The rail with its little brass carriage, from which the next fruit hangs. */
internal fun DrawScope.drawFruitRail(l: FruitLayout, x: Float, r: Float, drop: Float) {
    val u = l.u; val y = -.272f; drawWood(l.p(-.04f, y - .014f), Size(u * 1.08f, u * .026f), u * .013f, MatchWood.Walnut, 3, foot = u * .006f); for (d in listOf(-.04f, 1.015f)) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0A8), Color(0xFFC08418)), l.p(d + .008f, y - .006f), u * .03f), u * .022f, l.p(d + .012f, y))
    val c = l.p(x, y); drawLine(Color(0xFF7A5210), c, Offset(c.x, l.p(0f, drop - r * .92f).y), u * .009f); drawLine(Color(0xFFF2CF7A), c, Offset(c.x, l.p(0f, drop - r * .92f).y), u * .004f)
    drawRoundRect(Color(0xFF7A5210), c - Offset(u * .036f, u * .022f), Size(u * .072f, u * .048f), CornerRadius(u * .016f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF3B8), Color(0xFFD79A2A)), c.y - u * .02f, c.y + u * .02f), c - Offset(u * .033f, u * .020f), Size(u * .066f, u * .040f), CornerRadius(u * .014f)); for (d in listOf(-.018f, .018f)) drawCircle(Color(0xFF7A5210), u * .006f, c + Offset(d * u, 0f))
}
