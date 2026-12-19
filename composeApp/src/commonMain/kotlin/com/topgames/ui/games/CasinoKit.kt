package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.Look
import com.topgames.ui.drawChip
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * THE CASINO ROOM: what the chip and table games share, on top of CardKit.kt.
 * 1. `Felt(FeltLook.X, shape, Modifier)`: a table with its own cloth and rim (wood, lacquer, leather or brass), light and dark.
 * 2. `casinoStack(amount)`, `drawChipPile(...)`: chips of 1, 5, 25, 100 and 500 in as few as possible; `ChipTray` to pick one under the table.
 * 3. `TablePill(at, text)`: a word or number on a small cream card at a place on the table.
 * 4. `drawRival(who, centre, radius, mood)`: the computer players, each with a face of their own that smiles, frowns, thinks and blinks.
 * 5. `drawBead(...)`: one bead of a score road, with a letter and a colour, so the road reads without colour too.
 */

// ==================== TABLES ====================

internal enum class RimKind { WOOD, LACQUER, LEATHER, BRASS }
internal enum class FeltShape { BOX, OVAL, ARCH }

/** Cloth by day and by night (lit, deep), and what the rim is made of. */
internal enum class FeltLook(val day: Pair<Color, Color>, val night: Pair<Color, Color>, val rim: RimKind, val rimDay: Pair<Color, Color>, val rimNight: Pair<Color, Color>, val inlay: Color) {
    /** Hi-Lo: teal cloth in a light ash frame. */
    LAGOON(Color(0xFF34B3A6) to Color(0xFF0F6E6A), Color(0xFF1E6F6C) to Color(0xFF07302F), RimKind.WOOD, Color(0xFFD9B488) to Color(0xFF9A6B3E), Color(0xFF8A6440) to Color(0xFF3E2716), Color(0xFFFFE7A8)),
    /** Hold'em: deep green inside black padded leather. */
    CLUB(Color(0xFF2E9A68) to Color(0xFF0E5434), Color(0xFF1B6646) to Color(0xFF062A1B), RimKind.LEATHER, Color(0xFF4A3A3A) to Color(0xFF1C1416), Color(0xFF3A2C30) to Color(0xFF120C0E), Color(0xFFE9C46A)),
    /** Baccarat: wine red cloth with a brass rail. */
    SALON(Color(0xFFB3324A) to Color(0xFF5E0F22), Color(0xFF7E2033) to Color(0xFF2E0710), RimKind.BRASS, Color(0xFFF3D58A) to Color(0xFF9C6A22), Color(0xFFC9A257) to Color(0xFF5A3A12), Color(0xFFFFE3A0)),
    /** Dragon Tiger: crimson cloth in black lacquer with gold. */
    LANTERN(Color(0xFFD23A2F) to Color(0xFF7A1010), Color(0xFF8E1F1A) to Color(0xFF330606), RimKind.LACQUER, Color(0xFF3A2A2A) to Color(0xFF120A0A), Color(0xFF2A1C1E) to Color(0xFF0A0506), Color(0xFFFFD36A)),
    /** Teen Patti: saffron and maroon cloth in carved teak. */
    MAHAL(Color(0xFFB8462E) to Color(0xFF5C1622), Color(0xFF7A2A26) to Color(0xFF2A0A12), RimKind.WOOD, Color(0xFFB0703A) to Color(0xFF5E3014), Color(0xFF6A3E1E) to Color(0xFF2A1408), Color(0xFFFFC56A)),
    /** Video poker: the glass of the machine. */
    MACHINE(Color(0xFF253A8C) to Color(0xFF0B1238), Color(0xFF1B2766) to Color(0xFF060A24), RimKind.LACQUER, Color(0xFF8E2A52) to Color(0xFF4A0E2A), Color(0xFF5A1A3C) to Color(0xFF250716), Color(0xFFFFD86E)),
    /** Pyramid: desert sand in a brass frame (a landscape is painted over the cloth). */
    DUNE(Color(0xFFE2A35E) to Color(0xFFA35A2A), Color(0xFF6A4A6E) to Color(0xFF241A36), RimKind.BRASS, Color(0xFFF6D98E) to Color(0xFFA0702A), Color(0xFFC9A257) to Color(0xFF5A3A12), Color(0xFFFFE3A0)),
    /** Yukon: cold northern spruce cloth in a frame of cedar logs. */
    YUKON(Color(0xFF3D8C8E) to Color(0xFF154A57), Color(0xFF1A4A58) to Color(0xFF061C26), RimKind.WOOD, Color(0xFFA8744A) to Color(0xFF5A3420), Color(0xFF5E3D26) to Color(0xFF241309), Color(0xFFBDF5E4)),
    /** Golf: mown fairway green in a padded tan leather frame like a golf bag. */
    FAIRWAY(Color(0xFF7CC25A) to Color(0xFF2F7A34), Color(0xFF2E5A3A) to Color(0xFF0C2418), RimKind.LEATHER, Color(0xFFD9B07A) to Color(0xFF8E6234), Color(0xFF6A4A2C) to Color(0xFF2A1A0C), Color(0xFFFFF4C8)),
    /** Canfield: an old gaming parlour's claret cloth in polished mahogany, with gold leaf. */
    PARLOUR(Color(0xFFB4404E) to Color(0xFF5E1424), Color(0xFF4E1622) to Color(0xFF1A060C), RimKind.LACQUER, Color(0xFF8A4426) to Color(0xFF3E180A), Color(0xFF45200F) to Color(0xFF160804), Color(0xFFFFD98A)),
    /** Forty Thieves: midnight-blue cloth of a lamp-lit treasure cave, in a frame of old bronze. */
    CAVERN(Color(0xFF34628F) to Color(0xFF142A4C), Color(0xFF182C4A) to Color(0xFF060C1A), RimKind.BRASS, Color(0xFFC39A5A) to Color(0xFF6A4618), Color(0xFF6A5026) to Color(0xFF281A08), Color(0xFFFFD27A)),
    /** Clock Patience: plum enamel like an old clock face, in a dark walnut case. */
    ENAMEL(Color(0xFF7A5A9A) to Color(0xFF2E1A48), Color(0xFF34234A) to Color(0xFF0E0818), RimKind.WOOD, Color(0xFF7A4A2A) to Color(0xFF34190A), Color(0xFF3E2414) to Color(0xFF140804), Color(0xFFFFE2A0))
}

private val FeltTiles = HashMap<Int, ImageBitmap>()
private fun feltTile(seed: Int): ImageBitmap = FeltTiles.getOrPut(seed) {
    val rng = Random(seed); val n = 96
    ImageBitmap(n, n).also { b -> val c = Canvas(b); val p = Paint(); repeat(1500) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .025f + rng.nextFloat() * .045f); p.strokeWidth = 1f; val x = rng.nextFloat() * n; val y = rng.nextFloat() * n; val a = rng.nextFloat() * 3.14f; c.drawLine(Offset(x, y), Offset(x + cos(a) * 2.6f, y + sin(a) * 2.6f), p) } }
}

/** The outline of a table of [shape] inside [r]. */
internal fun feltPath(shape: FeltShape, r: Rect, round: Float): Path = Path().apply {
    when (shape) {
        FeltShape.BOX -> addRoundRect(RoundRect(r, CornerRadius(round)))
        FeltShape.OVAL -> { val k = minOf(r.height / 2, r.width / 2); addRoundRect(RoundRect(r, CornerRadius(k))) }
        FeltShape.ARCH -> { val k = minOf(r.width * .24f, r.height * .17f); addRoundRect(RoundRect(r.left, r.top, r.right, r.bottom, CornerRadius(round), CornerRadius(round), CornerRadius(k, k * .9f), CornerRadius(k, k * .9f))) }
    }
}

/** A table: shadow, rim of its own material, cloth with fibres, light from the upper left. [rim] is the rim's width. */
@Composable
internal fun Felt(look: FeltLook, modifier: Modifier = Modifier, shape: FeltShape = FeltShape.BOX, rim: Dp = 10.dp) {
    val dark = Look.dark
    androidx.compose.foundation.layout.Spacer(modifier.drawWithCache {
        val w = rim.toPx(); val round = 22.dp.toPx(); val (lit, deep) = if (dark) look.night else look.day; val (ra, rb) = if (dark) look.rimNight else look.rimDay
        val outer = Rect(Offset.Zero, size); val inner = Rect(w, w, size.width - w, size.height - w)
        val outerPath = feltPath(shape, outer, round); val innerPath = feltPath(shape, inner, (round - w * .55f).coerceAtLeast(4f))
        val cloth = com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(lit, Color.White, .06f), lerp(lit, deep, .5f), deep), Offset(size.width * .40f, size.height * .30f), size.maxDimension * .80f)
        val felt = ShaderBrush(ImageShader(feltTile(look.ordinal + 3), TileMode.Repeated, TileMode.Repeated))
        val fine = 1.dp.toPx(); val rng = Random(look.ordinal * 7 + 1)
        val grain = List(70) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        onDrawBehind {
            for (i in 0..4) withTransform({ translate(0f, i * 1.3f * fine) }) { drawPath(outerPath, Color.Black.copy(alpha = .07f)) }
            when (look.rim) {
                RimKind.WOOD -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(ra, rb, lerp(ra, rb, .35f), rb), Offset.Zero, Offset(size.width, size.height)))
                    clipPath(outerPath) { for ((a, b, c) in grain) { val y = a * size.height; drawLine(Color.Black.copy(alpha = .05f + .09f * c), Offset(0f, y), Offset(size.width, y + (b - .5f) * w * 3), fine * (1f + c)) } }
                }
                RimKind.LACQUER -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .10f), ra, rb)))
                    clipPath(outerPath) { drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent, Color.Transparent), Offset.Zero, Offset(size.width * .5f, size.height * .5f))) }
                }
                RimKind.LEATHER -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .14f), ra, rb)))
                    // Stitches along the padding.
                    val mid = feltPath(shape, Rect(w * .5f, w * .5f, size.width - w * .5f, size.height - w * .5f), round - w * .3f)
                    drawPath(mid, Color.White.copy(alpha = .16f), style = Stroke(fine * 1.2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(fine * 4, fine * 3))))
                    drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), 0f, w * 1.2f), style = Stroke(w * .5f))
                }
                RimKind.BRASS -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(lerp(ra, Color.White, .3f), rb, ra, lerp(rb, Color.Black, .2f), ra), Offset.Zero, Offset(size.width * .6f, size.height)))
                    val mid = feltPath(shape, Rect(w * .45f, w * .45f, size.width - w * .45f, size.height - w * .45f), round - w * .3f)
                    drawPath(mid, Color.White.copy(alpha = .35f), style = Stroke(fine * 1.4f))
                }
            }
            drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .25f else .5f), Color.Transparent, Color.Black.copy(alpha = .3f))), style = Stroke(fine))
            withTransform({ translate(0f, 0f) }) { drawPath(feltPath(shape, inner.inflate(fine), round - w * .55f + fine), Color(0xFF140A06)) }
            drawPath(innerPath, cloth); drawPath(innerPath, felt)
            clipPath(innerPath) {
                // The rim throws a soft shadow on the cloth.
                for (i in 0..6) drawPath(feltPath(shape, Rect(inner.left + i * fine * .8f, inner.top + i * fine * .9f, inner.right - i * fine * .5f, inner.bottom - i * fine * .5f), round - w * .55f), Color.Black.copy(alpha = .085f - i * .011f), style = Stroke(fine * 1.6f))
            }
            drawPath(feltPath(shape, inner.deflate(6.dp.toPx()), (round - w * .55f - 5.dp.toPx()).coerceAtLeast(3f)), look.inlay.copy(alpha = if (dark) .22f else .38f), style = Stroke(fine * 1.2f))
        }
    })
}

// ==================== CHIPS ====================

internal val ChipValues = listOf(1, 5, 25, 100, 500)

/** [amount] in as few chips as possible, largest first. */
internal fun casinoStack(amount: Int): List<Int> { var a = amount; return buildList { for (c in ChipValues.reversed()) while (a >= c) { add(c); a -= c } } }

/** A pile of chips standing on [at] (its foot), at most [most] high, the top one with its value. */
internal fun DrawScope.drawChipPile(at: Offset, r: Float, amount: Int, ink: TextMeasurer, most: Int = 7) {
    val chips = casinoStack(amount).take(most)
    chips.forEachIndexed { i, c -> drawChip(at - Offset(0f, i * r * .17f), r, c, ink, i == chips.lastIndex) }
}

/** Chips to choose from under the table. The chosen one is lifted with a gold ring; those too dear for the chips left are pale. */
@Composable
internal fun ChipTray(values: List<Int>, chosen: Int?, can: (Int) -> Boolean, ink: TextMeasurer, modifier: Modifier = Modifier, chip: Dp = 50.dp, pick: (Int) -> Unit) =
    Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        for (v in values) {
            val on = can(v); val sel = chosen == v
            Canvas(Modifier.size(chip).graphicsLayer { alpha = if (on) 1f else .35f; translationY = if (sel) -4.dp.toPx() else 0f }.clip(CircleShape).clickable(onClickLabel = "Chip of $v") { pick(v) }.semantics { contentDescription = "Chip of $v" + if (sel) ", chosen" else "" }) {
                if (sel) drawCircle(Color(0xFFFFD45E), this.size.width * .5f)
                drawChip(center, this.size.width * (if (sel) .40f else .44f), v, ink)
            }
        }
    }

// ==================== WORDS ON THE TABLE ====================

/** A short word or number on a cream pill, centred on [at] (pixels of the surrounding box). [colour] fills it instead, with white words. */
@Composable
internal fun TablePill(at: Offset, text: String, d: Density, colour: Color? = null, big: Boolean = false) = with(d) {
    Box(Modifier.offset(at.x.toDp() - 150.dp, at.y.toDp() - 14.dp).width(300.dp), contentAlignment = Alignment.Center) {
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp), color = colour ?: Look.Cream, contentColor = if (colour != null) Color.White else Look.Ink, shadowElevation = 5.dp) {
            Text(text, Modifier.padding(horizontal = 12.dp, vertical = 3.dp), fontSize = if (big) 18.sp else 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** Words printed into the cloth, centred on [c], [cap] high. */
internal fun DrawScope.clothWords(text: String, c: Offset, cap: Float, color: Color, ink: TextMeasurer, weight: FontWeight = FontWeight.Black, spacing: Float = 0f) {
    val m = ink.measure(text, TextStyle(color, fontSize = (cap / density).sp / fontScale, fontWeight = weight, letterSpacing = (spacing / density).sp / fontScale))
    drawWords(m, c - Offset(m.size.width / 2f, m.size.height / 2f))
}

/** Words starting at [at] (or ending there when [right]), centred in height. */
internal fun DrawScope.sideWords(text: String, at: Offset, cap: Float, color: Color, ink: TextMeasurer, right: Boolean = false, weight: FontWeight = FontWeight.Bold) {
    val m = ink.measure(text, TextStyle(color, fontSize = (cap / density).sp / fontScale, fontWeight = weight))
    drawWords(m, Offset(if (right) at.x - m.size.width else at.x, at.y - m.size.height / 2f))
}

// ==================== THE OTHER PLAYERS ====================

/** Who sits at the table: a name, the way they play in words, skin, hair, shirt. */
internal class CasinoRival(val name: String, val style: String, val skin: Color, val hair: Color, val shirt: Color, val look: Int)

internal val CasinoRivals = listOf(
    CasinoRival("Rosa", "careful", Color(0xFFF2C7A5), Color(0xFFB9B4C2), Color(0xFF3E7CB1), 0),
    CasinoRival("Max", "bold", Color(0xFFE0A47C), Color(0xFF3B2A20), Color(0xFFE0533D), 1),
    CasinoRival("Kit", "tricky", Color(0xFFF5D3B8), Color(0xFFC0602A), Color(0xFF2E2E3E), 2),
    CasinoRival("Ivy", "steady", Color(0xFF8D5A3B), Color(0xFF1E1412), Color(0xFF2FA37A), 3),
    CasinoRival("Bo", "lively", Color(0xFFD69A6E), Color(0xFF5A3A26), Color(0xFFF2A93B), 4),
    CasinoRival("Sam", "patient", Color(0xFFFFDDC4), Color(0xFFE2B451), Color(0xFF8A5CC8), 5)
)

/**
 * A friendly half figure round [c]: the head is [r] across the middle. [mood] -1 sad .. 1 glad; [think] 0..1 looks up and aside;
 * [shut] closes the eyes (folded, or blinking).
 */
internal fun DrawScope.drawRival(who: Int, c: Offset, r: Float, mood: Float = 0f, think: Float = 0f, shut: Boolean = false) {
    val p = CasinoRivals[who % CasinoRivals.size]; val line = Color(0xFF2B1D24); val m = mood.coerceIn(-1f, 1f)
    // Use the existing turn animation, so idle players need no extra frame clock.
    val focus = think.coerceIn(0f, 1f)
    val nod = 4f * focus * (1f - focus)
    val glance = if (who % 2 == 0) 1f else -1f
    val bob = (nod * .065f - m.coerceAtLeast(0f) * .05f) * r
    val head = c + Offset(glance * focus * .055f * r, bob)
    // Shoulders.
    val body = Path().apply { moveTo(c.x - r * 1.25f, c.y + r * 1.75f); cubicTo(c.x - r * 1.2f, c.y + r * .95f, c.x - r * .7f, c.y + r * .78f, c.x, c.y + r * .78f); cubicTo(c.x + r * .7f, c.y + r * .78f, c.x + r * 1.2f, c.y + r * .95f, c.x + r * 1.25f, c.y + r * 1.75f); close() }
    drawPath(body, Brush.verticalGradient(listOf(lerp(p.shirt, Color.White, .18f), p.shirt, lerp(p.shirt, Color.Black, .25f)), c.y + r * .8f, c.y + r * 1.75f))
    drawPath(Path().apply { moveTo(c.x - r * .26f, c.y + r * .8f); lineTo(c.x, c.y + r * 1.15f); lineTo(c.x + r * .26f, c.y + r * .8f); close() }, lerp(p.skin, Color.Black, .12f))
    // Hair behind the head.
    when (p.look) {
        0 -> drawCircle(p.hair, r * .34f, head + Offset(0f, -r * .98f))
        3 -> drawRoundRect(p.hair, head + Offset(-r * 1.02f, -r * .7f), Size(r * 2.04f, r * 1.75f), CornerRadius(r * .6f))
        5 -> drawRoundRect(p.hair, head + Offset(-r * .98f, -r * .6f), Size(r * 1.96f, r * 1.3f), CornerRadius(r * .5f))
        else -> {}
    }
    drawCircle(Color.Black.copy(alpha = .18f), r * 1.0f, head + Offset(r * .04f, r * .08f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(p.skin, Color.White, .22f), p.skin, lerp(p.skin, Color.Black, .14f)), head - Offset(r * .3f, r * .35f), r * 1.5f), r, head)
    for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFE8604A).copy(alpha = .22f + .18f * m.coerceAtLeast(0f)), r * .17f, head + Offset(s * r * .55f, r * .28f))
    // Hair on top.
    when (p.look) {
        0 -> drawArc(p.hair, 180f, 180f, true, head - Offset(r * 1.02f, r * 1.02f), Size(r * 2.04f, r * 1.5f))
        1 -> { drawArc(p.hair, 180f, 180f, true, head - Offset(r, r * 1.0f), Size(r * 2f, r * 1.3f)); drawArc(p.shirt, 180f, 180f, true, head - Offset(r * 1.04f, r * 1.12f), Size(r * 2.08f, r * 1.4f)); drawRoundRect(lerp(p.shirt, Color.Black, .25f), head + Offset(-r * .2f, -r * .5f), Size(r * 1.45f, r * .24f), CornerRadius(r * .12f)) }
        2 -> { val tuft = Path().apply { moveTo(head.x - r, head.y - r * .1f); cubicTo(head.x - r * 1.05f, head.y - r * 1.2f, head.x + r * .3f, head.y - r * 1.45f, head.x + r * 1.02f, head.y - r * .2f); cubicTo(head.x + r * .4f, head.y - r * .55f, head.x - r * .2f, head.y - r * .7f, head.x - r, head.y - r * .1f); close() }; drawPath(tuft, p.hair) }
        3 -> drawArc(p.hair, 170f, 200f, true, head - Offset(r * 1.04f, r * 1.04f), Size(r * 2.08f, r * 1.7f))
        4 -> { drawArc(p.hair, 180f, 180f, true, head - Offset(r * .96f, r * .98f), Size(r * 1.92f, r * 1.2f)); val beard = Path().apply { moveTo(head.x - r * .92f, head.y + r * .05f); cubicTo(head.x - r * .9f, head.y + r * 1.05f, head.x + r * .9f, head.y + r * 1.05f, head.x + r * .92f, head.y + r * .05f); cubicTo(head.x + r * .5f, head.y + r * .5f, head.x - r * .5f, head.y + r * .5f, head.x - r * .92f, head.y + r * .05f); close() }; drawPath(beard, p.hair) }
        else -> { drawArc(p.hair, 180f, 180f, true, head - Offset(r * 1.0f, r * 1.0f), Size(r * 2f, r * 1.35f)); drawRoundRect(Color(0xFF3B3150), head + Offset(-r * 1.15f, -r * .78f), Size(r * 2.3f, r * .2f), CornerRadius(r * .1f)); drawRoundRect(Color(0xFF3B3150), head + Offset(-r * .7f, -r * 1.35f), Size(r * 1.4f, r * .65f), CornerRadius(r * .25f)); drawRect(Color(0xFFD94A4A), head + Offset(-r * .7f, -r * .92f), Size(r * 1.4f, r * .14f)) }
    }
    // Eyes look aside and up while thinking.
    val look = Offset(r * .065f * focus * glance, -r * .055f * focus)
    for (s in listOf(-1f, 1f)) {
        val e = head + Offset(s * r * .36f, -r * .02f)
        if (shut || focus in 0.70f..0.78f) drawArc(line, 20f, 140f, false, e - Offset(r * .14f, r * .14f), Size(r * .28f, r * .2f), style = Stroke(r * .07f, cap = StrokeCap.Round))
        else {
            val pupil = e + look + Offset(0f, r * .02f)
            drawOval(Color.White, e - Offset(r * .17f, r * .19f), Size(r * .34f, r * .38f))
            drawCircle(line, r * .105f, pupil)
            drawCircle(Color.White, r * .038f, pupil - Offset(r * .035f, r * .045f))
        }
        // Brows: raised when glad, slanting when sad.
        val lift = r * (.30f + .06f * m); drawLine(lerp(p.hair, line, .5f), e + Offset(-s * r * .14f, -lift - s * 0f + if (m < 0) -r * .06f * -m else 0f), e + Offset(s * r * .16f, -lift + if (m < 0) r * .05f * -m else 0f), r * .07f, StrokeCap.Round)
    }
    if (p.look == 2) { for (s in listOf(-1f, 1f)) drawRoundRect(Color(0xFF1E1E2A).copy(alpha = if (shut) .9f else .82f), head + Offset(s * r * .36f - r * .22f, -r * .2f), Size(r * .44f, r * .3f), CornerRadius(r * .1f)); drawLine(Color(0xFF1E1E2A), head + Offset(-r * .14f, -r * .1f), head + Offset(r * .14f, -r * .1f), r * .06f) }
    if (p.look == 0) for (s in listOf(-1f, 1f)) drawCircle(Color(0xFF6A5A70), r * .21f, head + Offset(s * r * .36f, -r * .02f), style = Stroke(r * .05f))
    // Nose and mouth: the smile bends with the mood.
    drawArc(lerp(p.skin, Color(0xFF7A3020), .45f), 20f, 140f, false, head + Offset(-r * .09f, r * .08f), Size(r * .18f, r * .12f), style = Stroke(r * .05f, cap = StrokeCap.Round))
    val mouthY = head.y + r * .48f; val wide = r * (.30f + .08f * m.coerceAtLeast(0f)); val bend = r * (.075f * (1f - focus) * (1f - kotlin.math.abs(m)) + .22f * m)
    val mouth = Path().apply { moveTo(head.x - wide, mouthY - bend * .3f); quadraticTo(head.x, mouthY + bend, head.x + wide, mouthY - bend * .3f) }
    if (m > .5f) { val open = Path().apply { addPath(mouth); quadraticTo(head.x, mouthY + bend * .25f, head.x - wide, mouthY - bend * .3f); close() }; drawPath(open, Color(0xFF8E2A32)); drawPath(mouth, line, style = Stroke(r * .06f, cap = StrokeCap.Round)) }
    else drawPath(mouth, line, style = Stroke(r * .07f, cap = StrokeCap.Round))
    if (think > .3f) drawCircle(Color.White.copy(alpha = .9f * think), r * .12f, head + Offset(r * 1.05f, -r * .95f)).also { drawCircle(Color.White.copy(alpha = .9f * think), r * .2f, head + Offset(r * 1.35f, -r * 1.35f)) }
}

// ==================== ROADS ====================

/** One bead of a score road: a coloured ball with a letter, and a small mark under it for a side win such as a pair. */
internal fun DrawScope.drawBead(c: Offset, r: Float, colour: Color, letter: String, ink: TextMeasurer, ring: Boolean = false) {
    drawCircle(Color.Black.copy(alpha = .22f), r, c + Offset(r * .06f, r * .12f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(colour, Color.White, .35f), colour, lerp(colour, Color.Black, .2f)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
    if (ring) drawCircle(Color(0xFFFFE08A), r * 1.12f, c, style = Stroke(r * .16f))
    clothWords(letter, c, r * 1.15f, Color.White, ink)
}

/** A round lamp of light, for what has just won. */
internal fun DrawScope.drawWinGlow(c: Offset, r: Float, strength: Float, colour: Color = Color(0xFFFFE08A)) {
    if (strength <= .01f) return
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(colour.copy(alpha = .55f * strength), colour.copy(alpha = .18f * strength), Color.Transparent), c, r), r, c)
}

/** Angle helper for drawings: a point at [deg] degrees, [d] away from [c]. */
internal fun polar(c: Offset, deg: Float, d: Float) = c + Offset(cos(deg * PI.toFloat() / 180f) * d, sin(deg * PI.toFloat() / 180f) * d)

/**
 * Waits [ms] of drawn frames. Table sequences use this instead of a clock delay, so they keep step with the screen
 * (and never resume on a timer thread in the desktop picture tests).
 */
internal suspend fun tablePause(ms: Number) { val start = androidx.compose.runtime.withFrameMillis { it }; while (androidx.compose.runtime.withFrameMillis { it } - start < ms.toLong()) Unit }
