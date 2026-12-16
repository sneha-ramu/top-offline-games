package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.topgames.core.games.Card
import com.topgames.core.games.Cards
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// The printing house: what is on the front and the back of every card. How to use the cards: CardKit.kt

/** How the fronts are printed. */
internal enum class CardPrint {
    /** For games where cards overlap: rank and suit side by side and very large along the top edge, so a narrow strip is enough. */
    BIG,
    /** For ten columns on a phone: the largest index that fits, and a single portrait below it. */
    NARROW,
    /** The classic two-way face with an index in both corners, for cards that lie free or fan sideways. */
    CLASSIC
}

/** Back designs. */
internal enum class CardBack { ROYAL, GARNET, FERN, NIGHT, PETALS }

internal const val CARD_RATIO = 1.42f

internal val CardRed = Color(0xFFC81E30)
internal val CardBlack = Color(0xFF1C1B26)
private val Line = Color(0xFF2B2030)
private val Gold = Color(0xFFE8B84A)
private val GoldLight = Color(0xFFFFE7A3)
private val GoldDeep = Color(0xFFB07A1E)

/** Makes each picture once, at exactly [w] pixels wide, and keeps it. Drawing a card afterwards is one image copy. */
internal class CardArt(val w: Int, private val density: Density, private val ink: TextMeasurer, val print: CardPrint = CardPrint.BIG, val back: CardBack = CardBack.ROYAL) {
    val h = (w * CARD_RATIO).roundToInt()
    val size = Size(w.toFloat(), h.toFloat())
    val round = w * .092f
    private val faces = arrayOfNulls<ImageBitmap>(52)
    private val extra = HashMap<String, ImageBitmap>()

    fun face(card: Card): ImageBitmap = faces[card.face] ?: make(w, h) { drawCardFace(card.suit, card.rank, print, ink) }.also { faces[card.face] = it }
    val backImage: ImageBitmap by lazy { make(w, h) { drawCardBack(back) } }
    /** A soft shadow, [SOFT] wider than the card on every side. */
    val shadow: ImageBitmap by lazy {
        val m = (w * SOFT).roundToInt()
        make(w + 2 * m, h + 2 * m) { val n = 14; for (i in 0 until n) { val g = m * (1f - i / n.toFloat()) ; drawRoundRect(Color.Black.copy(alpha = .058f), Offset(m - g, m - g), Size(w + 2 * g, h + 2 * g), CornerRadius(round + g)) } }
    }
    /** Any other picture in card size, made once. */
    fun own(key: String, draw: DrawScope.() -> Unit): ImageBitmap = extra.getOrPut(key) { make(w, h, draw) }

    /** Prints one more face if any is missing; returns false when all are ready. Call it once a frame so nothing stutters later. */
    fun warm(): Boolean { val i = faces.indexOfFirst { it == null }; if (i < 0) return false; face(Card(i)); return true }

    private fun make(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap {
        val b = ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1)); CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat()), draw); return b
    }
    companion object { const val SOFT = .16f }
}

// ==================== PIPS ====================

private fun shape(d: String): Path = PathParser().parsePathString(d).toPath()

/** Suit shapes inside a square from -50 to 50. */
internal val SuitShapes: List<Path> by lazy {
    listOf(
        "M0 -50 C9 -30 47 -10 47 17 C47 33 36 41 25 41 C15 41 8 35 4 27 C5 38 10 46 18 50 L-18 50 C-10 46 -5 38 -4 27 C-8 35 -15 41 -25 41 C-36 41 -47 33 -47 17 C-47 -10 -9 -30 0 -50 Z",
        "M0 50 C-9 29 -50 6 -50 -20 C-50 -38 -38 -48 -25 -48 C-13 -48 -4 -40 0 -27 C4 -40 13 -48 25 -48 C38 -48 50 -38 50 -20 C50 6 9 29 0 50 Z",
        "M0 -50 C13 -50 23 -40 23 -27 C23 -18 18 -11 11 -5 C17 -9 22 -10 27 -10 C40 -10 50 0 50 13 C50 26 40 36 27 36 C17 36 9 31 5 22 C6 36 11 46 19 50 L-19 50 C-11 46 -6 36 -5 22 C-9 31 -17 36 -27 36 C-40 36 -50 26 -50 13 C-50 0 -40 -10 -27 -10 C-22 -10 -17 -9 -11 -5 C-18 -11 -23 -18 -23 -27 C-23 -40 -13 -50 0 -50 Z",
        "M0 -50 C10 -30 26 -12 40 0 C26 12 10 30 0 50 C-10 30 -26 12 -40 0 C-26 -12 -10 -30 0 -50 Z"
    ).map(::shape)
}

internal fun suitColour(suit: Int) = if (suit % 2 == 1) CardRed else CardBlack

/** One suit sign, [s] high, round [c]. */
internal fun DrawScope.drawPip(suit: Int, c: Offset, s: Float, color: Color = suitColour(suit), turned: Boolean = false, alpha: Float = 1f) =
    withTransform({ translate(c.x, c.y); scale(s / 100f, s / 100f, Offset.Zero); if (turned) rotate(180f, Offset.Zero) }) {
        drawPath(SuitShapes[suit], Brush.linearGradient(listOf(lerp(color, Color.White, .13f), color, lerp(color, Color.Black, .16f)), Offset(-40f, -50f), Offset(40f, 50f)), alpha = alpha)
    }

/** Where the pips lie: across -1..1, down -1..1. */
private val PipPlaces: List<List<Pair<Float, Float>>> = listOf(
    listOf(), listOf(0f to 0f), listOf(0f to -1f, 0f to 1f), listOf(0f to -1f, 0f to 0f, 0f to 1f),
    listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f), listOf(-1f to -1f, 1f to -1f, 0f to 0f, -1f to 1f, 1f to 1f),
    listOf(-1f to -1f, 1f to -1f, -1f to 0f, 1f to 0f, -1f to 1f, 1f to 1f),
    listOf(-1f to -1f, 1f to -1f, 0f to -.5f, -1f to 0f, 1f to 0f, -1f to 1f, 1f to 1f),
    listOf(-1f to -1f, 1f to -1f, 0f to -.5f, -1f to 0f, 1f to 0f, 0f to .5f, -1f to 1f, 1f to 1f),
    listOf(-1f to -1f, 1f to -1f, -1f to -.333f, 1f to -.333f, 0f to 0f, -1f to .333f, 1f to .333f, -1f to 1f, 1f to 1f),
    listOf(-1f to -1f, 1f to -1f, 0f to -.667f, -1f to -.333f, 1f to -.333f, -1f to .333f, 1f to .333f, 0f to .667f, -1f to 1f, 1f to 1f)
)

// ==================== FRONTS ====================

/** Ivory board with a soft edge, filling the drawing. */
internal fun DrawScope.drawPaper(radius: Float = size.width * .092f, top: Color = Color(0xFFFFFEFA), foot: Color = Color(0xFFF5EEDF)) {
    val w = size.width; val line = (w * .010f).coerceAtLeast(1f); val r = CornerRadius(radius)
    drawRoundRect(Color(0xFFB9AD98), size = size, cornerRadius = r)
    drawRoundRect(Brush.linearGradient(listOf(top, lerp(top, foot, .45f), foot), Offset.Zero, Offset(w, size.height)), Offset(line, line * .8f), Size(w - 2 * line, size.height - line * 2.3f), CornerRadius(radius - line))
    drawRoundRect(Color.White.copy(alpha = .9f), Offset(line * 1.6f, line * 1.4f), Size(w - 3.2f * line, size.height - line * 3.4f), CornerRadius(radius - line * 1.5f), style = Stroke(line * .8f))
}

private fun DrawScope.sign(rank: Int, at: Offset, cap: Float, color: Color, ink: TextMeasurer, slim: Float = .80f) {
    // Letters are measured once and set by their middle, so every system's font lands in the same place.
    val ten = rank == 10; val m = ink.measure(Cards.rankSign(rank), TextStyle(color, fontSize = (cap / .715f / density).sp / fontScale, fontWeight = FontWeight.Bold, letterSpacing = if (ten) (-cap * .085f / density).sp / fontScale else (0f).sp))
    val kx = if (ten) slim else 1f
    withTransform({ translate(at.x, at.y); scale(kx, 1f, Offset.Zero) }) { drawText(m, topLeft = Offset(if (ten) -cap * .06f else 0f, -m.firstBaseline + cap)) }
}
/** How wide a rank of height [cap] is printed. */
private fun DrawScope.signWidth(rank: Int, cap: Float, ink: TextMeasurer): Float = ink.measure(Cards.rankSign(rank), TextStyle(fontSize = (cap / .715f / density).sp / fontScale, fontWeight = FontWeight.Bold)).size.width * (if (rank == 10) .74f else 1f)

internal fun DrawScope.drawCardFace(suit: Int, rank: Int, print: CardPrint, ink: TextMeasurer) {
    val w = size.width; val h = size.height; val col = suitColour(suit); drawPaper()
    if (print == CardPrint.NARROW) {
        val cap = w * .345f; val x = w * .075f; val y = w * .085f
        if (rank > 10) portrait(suit, rank)
        sign(rank, Offset(x, y), cap, col, ink, .70f); drawPip(suit, Offset(w * .755f, y + cap * .52f), w * .33f, col)
        when {
            rank == 1 -> ace(suit, Offset(w * .5f, h * .675f), w * .62f)
            rank <= 10 -> for ((px, py) in PipPlaces[rank]) drawPip(suit, Offset(w * (.5f + px * .28f), h * (.69f + py * .205f)), w * (if (rank >= 9) .178f else .215f), col, py > .01f)
        }
    } else if (print == CardPrint.BIG) {
        if (rank > 10) bigCourt(suit, rank)
        val cap = w * .275f; val x = w * .07f; val y = w * .08f; val s = signWidth(rank, cap, ink)
        sign(rank, Offset(x, y), cap, col, ink); drawPip(suit, Offset(x + s + w * (if (rank == 12) .112f else .128f), y + cap * .52f), w * (if (rank > 10) .205f else .235f), col)
        when {
            rank == 1 -> ace(suit, Offset(w * .5f, h * .640f), w * .58f)
            rank <= 10 -> for ((px, py) in PipPlaces[rank]) drawPip(suit, Offset(w * (.5f + px * .275f), h * (.662f + py * .222f)), w * (if (rank >= 9) .188f else .215f), col, py > .01f)
        }
    } else {
        val cap = w * .172f; val mid = w * .121f; val y = w * .068f
        if (rank > 10) classicCourt(suit, rank)
        for (turn in 0..1) rotate(turn * 180f) {
            val s = signWidth(rank, cap, ink); sign(rank, Offset(if (rank == 10) w * .022f else mid - s / 2, y), cap, col, ink, .74f); drawPip(suit, Offset(mid, y + cap * 1.60f), w * .138f, col)
        }
        when {
            rank == 1 -> ace(suit, Offset(w * .5f, h * .5f), w * .46f, true)
            rank <= 10 -> for ((px, py) in PipPlaces[rank]) drawPip(suit, Offset(w * (.5f + px * .175f), h * (.5f + py * .335f)), w * (if (rank >= 9) .162f else .185f), col, py > .01f)
        }
    }
}

/** A large engraved pip with a twig of gold leaves on each side. */
private fun DrawScope.ace(suit: Int, c: Offset, s: Float, twigs: Boolean = false) {
    val col = suitColour(suit)
    if (twigs) for (side in listOf(-1f, 1f)) for (end in listOf(-1f, 1f)) withTransform({ translate(c.x, c.y); scale(side, end, Offset.Zero) }) {
        val stem = Path().apply { moveTo(s * .10f, s * .82f); quadraticTo(s * .52f, s * .80f, s * .58f, s * .40f) }
        drawPath(stem, GoldDeep, style = Stroke(s * .016f, cap = StrokeCap.Round))
        for (i in 0..4) { val t = .12f + i * .2f; val x = (1 - t) * (1 - t) * .10f + 2 * t * (1 - t) * .52f + t * t * .58f; val y = (1 - t) * (1 - t) * .82f + 2 * t * (1 - t) * .80f + t * t * .40f; for (o in listOf(-1f, 1f)) leaf(Offset(x * s, y * s), -10f - 80f * t + o * 46f, s * .125f, if (o > 0) Gold else GoldDeep) }
    }
    drawPip(suit, c, s, col)
    withTransform({ translate(c.x, c.y); scale(s / 100f, s / 100f, Offset.Zero) }) {
        clipPath(SuitShapes[suit]) {
            val cream = Color(0xFFFFF4DC); val y = listOf(8f, -10f, 6f, 0f)[suit]
            scale(.80f, .80f, Offset(0f, y * .6f)) { drawPath(SuitShapes[suit], cream.copy(alpha = .55f), style = Stroke(2.2f)) }
            for (i in 0 until 8) rotate(i * 45f + 22.5f, Offset(0f, y)) { petal(Offset(0f, y), 17f, 5.2f, cream.copy(alpha = .75f)) }
            drawCircle(cream, 5f, Offset(0f, y)); drawCircle(col, 2.4f, Offset(0f, y))
        }
    }
}

private fun DrawScope.petal(c: Offset, long: Float, wide: Float, color: Color) = drawPath(Path().apply { moveTo(c.x, c.y - long * .30f); quadraticTo(c.x + wide, c.y - long * .75f, c.x, c.y - long * 1.2f); quadraticTo(c.x - wide, c.y - long * .75f, c.x, c.y - long * .30f); close() }, color)
private fun DrawScope.leaf(at: Offset, turn: Float, long: Float, color: Color) = rotate(turn, at) { drawPath(Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + long * .5f, at.y - long * .36f, at.x + long, at.y); quadraticTo(at.x + long * .5f, at.y + long * .36f, at.x, at.y); close() }, color) }

// ==================== KINGS, QUEENS AND JACKS ====================

/** Cloth, second cloth, hair and skin of each family. */
private class Family(val robe: Color, val second: Color, val hair: Color, val skin: Color)
private val Families = listOf(
    Family(Color(0xFF2C4A94), Color(0xFFB9293B), Color(0xFF3A2C33), Color(0xFFFFE2CC)),
    Family(Color(0xFFC22E42), Color(0xFF2C4A94), Color(0xFFE0A24A), Color(0xFFFFE6D4)),
    Family(Color(0xFF23704F), Color(0xFFC98A1F), Color(0xFF54301F), Color(0xFFD9A37A)),
    Family(Color(0xFFD06A24), Color(0xFF1F6F78), Color(0xFF8E4A22), Color(0xFFF5CDA8))
)

// Every figure is drawn round the middle of its face; the head is 100 wide.
private val Robe by lazy { shape("M-30 52 C-62 74 -122 78 -146 108 C-166 134 -176 190 -184 300 L184 300 C176 190 166 134 146 108 C122 78 62 74 30 52 Z") }
private val Panel by lazy { shape("M-34 92 L34 92 L48 300 L-48 300 Z") }
private val Neck by lazy { shape("M-20 34 L-20 70 C-12 82 12 82 20 70 L20 34 Z") }
private val Face by lazy { shape("M0 -54 C32 -54 45 -32 45 -4 C45 28 26 58 0 58 C-26 58 -45 28 -45 -4 C-45 -32 -32 -54 0 -54 Z") }
private val Ermine by lazy { shape("M-34 56 C-66 72 -112 78 -134 104 C-128 122 -110 130 -92 132 C-56 136 -26 130 0 142 C26 130 56 136 92 132 C110 130 128 122 134 104 C112 78 66 72 34 56 C18 84 -18 84 -34 56 Z") }
private val KingHair by lazy { shape("M-40 -44 C-66 -32 -72 6 -66 40 C-62 62 -70 70 -82 68 C-72 86 -46 84 -40 62 C-36 44 -42 20 -40 -4 Z M40 -44 C66 -32 72 6 66 40 C62 62 70 70 82 68 C72 86 46 84 40 62 C36 44 42 20 40 -4 Z") }
private val Beard by lazy { shape("M-46 -2 C-50 40 -44 76 -24 96 C-14 108 -4 106 0 118 C4 106 14 108 24 96 C44 76 50 40 46 -2 C42 18 34 24 22 24 C10 24 6 20 0 20 C-6 20 -10 24 -22 24 C-34 24 -42 18 -46 -2 Z") }
private val Moustache by lazy { shape("M0 22 C-8 14 -24 14 -32 26 C-36 32 -42 32 -46 28 C-44 42 -26 46 -14 40 C-8 37 -3 33 0 30 C3 33 8 37 14 40 C26 46 44 42 46 28 C42 32 36 32 32 26 C24 14 8 14 0 22 Z") }
private val KingCap by lazy { shape("M-48 -58 C-58 -96 -24 -112 0 -108 C24 -112 58 -96 48 -58 Z") }
private val KingCrown by lazy { shape("M-52 -40 C-20 -54 20 -54 52 -40 L55 -58 L68 -108 L40 -82 L26 -118 L0 -84 L-26 -118 L-40 -82 L-68 -108 L-55 -58 Z") }
private val CrownBand by lazy { shape("M-52 -40 C-20 -54 20 -54 52 -40 L55 -58 C20 -72 -20 -72 -55 -58 Z") }
private val QueenHair by lazy { shape("M0 -66 C-52 -66 -68 -26 -64 14 C-62 42 -78 56 -76 84 C-74 112 -44 116 -34 94 C-28 80 -32 62 -34 50 L34 50 C32 62 28 80 34 94 C44 116 74 112 76 84 C78 56 62 42 64 14 C68 -26 52 -66 0 -66 Z") }
private val QueenFringe by lazy { shape("M0 -50 C-26 -44 -42 -22 -46 8 C-58 -18 -52 -62 0 -64 C52 -62 58 -18 46 8 C42 -22 26 -44 0 -50 Z") }
private val QueenCrown by lazy { shape("M-46 -46 C-18 -60 18 -60 46 -46 L60 -94 C48 -82 36 -80 28 -90 C22 -98 8 -104 0 -124 C-8 -104 -22 -98 -28 -90 C-36 -80 -48 -82 -60 -94 Z") }
private val QueenBand by lazy { shape("M-46 -46 C-18 -60 18 -60 46 -46 L50 -60 C18 -74 -18 -74 -50 -60 Z") }
private val Ruff by lazy { shape("M-30 58 C-58 44 -84 46 -104 60 C-120 56 -132 70 -128 84 C-140 94 -136 112 -122 114 C-118 128 -100 130 -92 120 C-82 130 -64 126 -62 114 C-40 128 -20 108 0 130 C20 108 40 128 62 114 C64 126 82 130 92 120 C100 130 118 128 122 114 C136 112 140 94 128 84 C132 70 120 56 104 60 C84 46 58 44 30 58 C16 78 -16 78 -30 58 Z") }
private val JackHair by lazy { shape("M-36 -48 C-64 -36 -70 4 -64 34 C-60 56 -36 60 -32 44 C-30 32 -40 24 -42 2 Z M36 -48 C64 -36 70 4 64 34 C60 56 36 60 32 44 C30 32 40 24 42 2 Z") }
private val JackFringe by lazy { shape("M-46 2 C-40 -20 -28 -30 -12 -28 C2 -26 20 -20 46 2 C52 -34 30 -58 0 -58 C-30 -58 -52 -34 -46 2 Z") }
private val JackHat by lazy { shape("M-54 -34 C-78 -52 -76 -88 -38 -98 C2 -110 62 -104 74 -72 C80 -54 66 -42 54 -34 C20 -50 -20 -50 -54 -34 Z") }
private val JackBand by lazy { shape("M-54 -34 C-20 -50 20 -50 54 -34 L56 -48 C20 -64 -20 -64 -56 -48 Z") }
private val Plume by lazy { shape("M-40 -54 C-74 -70 -92 -104 -70 -128 C-66 -118 -60 -122 -52 -130 C-50 -120 -42 -120 -32 -126 C-34 -114 -26 -112 -16 -114 C-22 -100 -18 -96 -10 -94 C-22 -78 -30 -66 -40 -54 Z") }
private val JackCollar by lazy { shape("M-30 56 C-52 66 -66 74 -70 90 C-52 98 -24 98 0 82 C24 98 52 98 70 90 C66 74 52 66 30 56 C14 76 -14 76 -30 56 Z") }
private val Sash by lazy { shape("M-120 88 L-84 80 L120 300 L60 300 Z") }

/** One half figure. [prop] adds what the hand holds, left of the head. */
private fun DrawScope.figure(suit: Int, rank: Int, prop: Boolean) {
    val f = Families[suit]; val line = Stroke(3.4f, join = StrokeJoin.Round); val thin = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val gold = Brush.linearGradient(listOf(GoldLight, Gold, GoldDeep), Offset(-50f, -120f), Offset(50f, -40f))
    fun part(p: Path, c: Color, shade: Float = .16f) { drawPath(p, Brush.linearGradient(listOf(lerp(c, Color.White, shade), c, lerp(c, Color.Black, shade)), Offset(-120f, -100f), Offset(120f, 220f))); drawPath(p, Line, style = line) }
    fun goldPart(p: Path) { drawPath(p, gold); drawPath(p, Line, style = line) }

    if (rank == 12) part(QueenHair, f.hair)
    part(Robe, f.robe)
    for (s in listOf(-1f, 1f)) { drawPath(shape("M${s * 100} 116 C${s * 92} 160 ${s * 96} 220 ${s * 90} 300"), lerp(f.robe, Color.Black, .35f), style = thin); drawPath(shape("M${s * 140} 128 C${s * 128} 180 ${s * 134} 230 ${s * 130} 300"), lerp(f.robe, Color.White, .35f), style = thin) }
    if (rank != 11) {
        part(Panel, f.second); for (s in listOf(-1f, 1f)) drawLine(Gold, Offset(s * 36f, 95f), Offset(s * 52f, 300f), 6f)
        for (i in 0..4) { val y = 150f + i * 30f; drawPath(Path().apply { moveTo(0f, y - 13f); lineTo(10f, y); lineTo(0f, y + 13f); lineTo(-10f, y); close() }, GoldLight) }
    } else {
        clipPath(Robe) { for (i in 0..8) drawLine(lerp(f.robe, Color.Black, .22f), Offset(-190f + i * 52f, 60f), Offset(-250f + i * 52f, 300f), 4f) }
        part(Sash, f.second); drawLine(Gold, Offset(-114f, 92f), Offset(68f, 300f), 5f); drawLine(Gold, Offset(-90f, 84f), Offset(112f, 300f), 5f)
    }
    part(Neck, lerp(f.skin, Color(0xFF8A4A30), .22f), .05f)
    when (rank) {
        13 -> { part(Ermine, Color(0xFFFFFAEE), .04f); for ((x, y) in listOf(-100f to 108f, -66f to 100f, -34f to 112f, 34f to 112f, 66f to 100f, 100f to 108f, -80f to 120f, 80f to 120f)) drawPath(Path().apply { moveTo(x, y - 8f); lineTo(x + 4.5f, y + 6f); lineTo(x - 4.5f, y + 6f); close() }, Line) }
        12 -> { part(Ruff, Color(0xFFFFFAF0), .05f); for (i in -4..4) if (i != 0) drawLine(Color(0xFFC9B79C), Offset(i * 9f, 74f + 3f * (4 - kotlin.math.abs(i))), Offset(i * 27f, 112f), 2.4f, StrokeCap.Round); drawCircle(Gold, 10f, Offset(0f, 118f)); drawCircle(f.second, 6.4f, Offset(0f, 118f)) }
        else -> { part(JackCollar, Color(0xFFFFFAF0), .04f); drawCircle(Gold, 8f, Offset(0f, 96f)); drawCircle(Line, 8f, Offset(0f, 96f), style = Stroke(2.4f)) }
    }
    if (rank == 13) part(KingHair, f.hair); if (rank == 11) part(JackHair, f.hair)
    part(Face, f.skin, .06f)
    for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFE8604A).copy(alpha = .30f), 9f, Offset(s * 27f, 17f))
    // Eyes, brows, nose and mouth.
    for (s in listOf(-1f, 1f)) {
        drawPath(shape("M${s * 8} -2 C${s * 13} -11 ${s * 26} -11 ${s * 31} -2 C${s * 25} 5 ${s * 13} 5 ${s * 8} -2 Z"), Color.White)
        drawCircle(lerp(f.robe, Color.Black, .45f), 6f, Offset(s * 19f, -3f)); drawCircle(Color.White, 1.8f, Offset(s * 19f - 2f, -5.5f))
        drawPath(shape("M${s * 7} -2 C${s * 13} -12 ${s * 26} -12 ${s * 33} -${if (rank == 12) 5 else 2}"), Line, style = Stroke(if (rank == 12) 4f else 3.2f, cap = StrokeCap.Round))
        drawPath(shape("M${s * 9} -18 C${s * 16} -${if (rank == 12) 26 else 23} ${s * 26} -${if (rank == 12) 25 else 22} ${s * 34} -15"), if (rank == 13) lerp(f.hair, Color.Black, .15f) else lerp(f.hair, Color.Black, .3f), style = Stroke(if (rank == 13) 5f else 3f, cap = StrokeCap.Round))
    }
    drawPath(shape("M-2 -2 C-4 8 -8 14 -5 18 C-2 20 3 20 6 18"), lerp(f.skin, Color(0xFF7A3020), .55f), style = thin)
    when (rank) {
        13 -> { part(Beard, f.hair); drawPath(shape("M-12 33 C-4 39 4 39 12 33 C6 46 -6 46 -12 33 Z"), Color(0xFFC0444A)); drawPath(Moustache, lerp(f.hair, Color.White, .18f)); drawPath(Moustache, Line, style = Stroke(2.6f, join = StrokeJoin.Round)); for (x in listOf(-18f, -7f, 7f, 18f)) drawPath(shape("M$x 58 C${x * 1.2f} 70 ${x * .9f} 80 ${x * .6f} 92"), lerp(f.hair, Color.White, .30f), style = thin) }
        12 -> { drawPath(shape("M-12 33 C-6 28 -3 28 0 30 C3 28 6 28 12 33 C6 42 -6 42 -12 33 Z"), Color(0xFFCB2B40)); drawPath(shape("M-12 33 C-4 35 4 35 12 33"), Color(0xFF7A1626), style = Stroke(1.8f)); part(QueenFringe, f.hair); for (s in listOf(-1f, 1f)) { drawCircle(Gold, 6f, Offset(s * 49f, 24f)); drawCircle(GoldLight, 3f, Offset(s * 49f - 1f, 22f)) } }
        else -> { drawPath(shape("M-13 33 C-5 41 6 41 14 31"), Color(0xFFA8323C), style = Stroke(3.6f, cap = StrokeCap.Round)); part(JackFringe, f.hair) }
    }
    when (rank) {
        13 -> { part(KingCap, f.second); goldPart(KingCrown); goldPart(CrownBand); for ((x, y) in listOf(-68f to -110f, -26f to -120f, 26f to -120f, 68f to -110f)) { drawCircle(GoldLight, 8f, Offset(x, y)); drawCircle(Line, 8f, Offset(x, y), style = Stroke(2.4f)) }; jewels(f) }
        12 -> { goldPart(QueenCrown); goldPart(QueenBand); for ((x, y) in listOf(-60f to -97f, 0f to -126f, 60f to -97f)) { drawCircle(Color(0xFFFFFBF0), 8f, Offset(x, y)); drawCircle(Line, 8f, Offset(x, y), style = Stroke(2.4f)) }; drawCircle(f.second, 7f, Offset(0f, -84f)); jewels(f) }
        else -> { part(Plume, Color(0xFFFFF6E2), .06f); drawPath(shape("M-40 -54 C-56 -74 -62 -96 -56 -114"), GoldDeep, style = thin); part(JackHat, f.robe); goldPart(JackBand); drawPath(shape("M-30 -84 C0 -94 34 -90 52 -76"), lerp(f.robe, Color.White, .4f), style = thin); drawCircle(Gold, 10f, Offset(-42f, -56f)); drawCircle(f.second, 6f, Offset(-42f, -56f)); drawCircle(Line, 10f, Offset(-42f, -56f), style = Stroke(2.4f)) }
    }
    if (prop) when (rank) {
        13 -> { drawLine(Line, Offset(-124f, -60f), Offset(-124f, 300f), 17f); drawLine(Color(0xFFDDE5EE), Offset(-124f, -58f), Offset(-124f, 300f), 11f); drawLine(Color.White, Offset(-126.5f, -50f), Offset(-126.5f, 300f), 3f); drawPath(shape("M-133 -58 L-124 -84 L-115 -58 Z"), Color(0xFFDDE5EE)); drawPath(shape("M-133 -58 L-124 -84 L-115 -58"), Line, style = Stroke(3f, join = StrokeJoin.Round)) }
        12 -> { drawPath(shape("M-122 34 C-118 70 -124 110 -116 160"), Color(0xFF3E7C46), style = Stroke(6f, cap = StrokeCap.Round)); leaf(Offset(-120f, 84f), -150f, 34f, Color(0xFF4E9A58)); for (i in 0 until 6) rotate(i * 60f, Offset(-122f, 14f)) { drawCircle(if (suit % 2 == 1) Color(0xFFFFE08A) else Color(0xFFF07C92), 13f, Offset(-122f, -2f)) }; for (i in 0 until 6) rotate(i * 60f, Offset(-122f, 14f)) { drawCircle(Line, 13f, Offset(-122f, -2f), style = Stroke(1.6f), alpha = .5f) }; drawCircle(Gold, 10f, Offset(-122f, 14f)) }
        else -> { drawLine(Line, Offset(-122f, -50f), Offset(-122f, 300f), 13f); drawLine(Color(0xFFA9713C), Offset(-122f, -50f), Offset(-122f, 300f), 8f); val axe = shape("M-122 -92 L-114 -62 C-100 -70 -92 -64 -90 -54 C-98 -42 -104 -34 -112 -32 L-132 -32 C-138 -44 -142 -50 -150 -54 C-146 -62 -138 -64 -130 -62 Z"); drawPath(axe, Brush.linearGradient(listOf(Color.White, Color(0xFFB9C6D4)), Offset(-150f, -90f), Offset(-90f, -30f))); drawPath(axe, Line, style = line) }
    }
}

private fun DrawScope.jewels(f: Family) { for ((x, y, big) in listOf(Triple(0f, -60f, true), Triple(-28f, -57f, false), Triple(28f, -57f, false))) { drawCircle(if (big) f.second else Color(0xFFFFFBF0), if (big) 7f else 5f, Offset(x, y)); drawCircle(Line, if (big) 7f else 5f, Offset(x, y), style = Stroke(2f)) } }

/** The upper half of the card above a slanting band, the lower half the same turned round. */
private fun DrawScope.twoWay(area: Path, slant: Float, left: Float, right: Float, suit: Int, rank: Int, head: Offset, unit: Float, prop: Boolean) {
    val c = center; val band = size.width * .045f
    clipPath(area) {
        for (turn in 0..1) rotate(turn * 180f, c) {
            val half = Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, c.y + slant); lineTo(0f, c.y - slant); close() }
            clipPath(half) { withTransform({ translate(head.x, head.y); scale(unit / 100f, unit / 100f, Offset.Zero) }) { figure(suit, rank, prop) } }
        }
        drawLine(Line, Offset(0f, c.y - slant), Offset(size.width, c.y + slant), band * 1.35f); drawLine(Gold, Offset(0f, c.y - slant), Offset(size.width, c.y + slant), band)
        val n = 9; for (i in 0..n) { val t = i / n.toFloat(); drawCircle(if (i % 2 == 0) Families[suit].robe else Color(0xFFFFFBF0), band * .27f, Offset(left + (right - left) * t, c.y - slant + 2 * slant * (left + (right - left) * t) / size.width)) }
    }
}

private fun DrawScope.bigCourt(suit: Int, rank: Int) {
    val w = size.width; val h = size.height; val m = w * .045f
    val area = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(m, m, w - m, h - m, CornerRadius(w * .06f))) }
    twoWay(area, h * .045f, w * .08f, w * .92f, suit, rank, Offset(w * .742f, w * .345f), w * .222f, false)
}

private fun DrawScope.portrait(suit: Int, rank: Int) {
    val w = size.width; val h = size.height; val m = w * .05f; val top = w * .50f
    val area = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(m, top, w - m, h - m, CornerRadius(w * .06f))) }
    drawPath(area, Color(0xFFFFF3D6))
    clipPath(area) { withTransform({ translate(w * .5f, w * .895f); scale(w * .0029f, w * .0029f, Offset.Zero) }) { figure(suit, rank, false) } }
    drawPath(area, GoldDeep.copy(alpha = .75f), style = Stroke((w * .014f).coerceAtLeast(1f)))
}

private fun DrawScope.classicCourt(suit: Int, rank: Int) {
    val w = size.width; val h = size.height; val box = androidx.compose.ui.geometry.Rect(w * .222f, h * .085f, w * .778f, h * .915f)
    drawRect(Color(0xFFFFF8E6), box.topLeft, box.size)
    val area = Path().apply { addRect(box) }
    twoWay(area, h * .03f, box.left, box.right, suit, rank, Offset(w * .512f, h * .085f + w * .272f), w * .194f, true)
    drawRect(Line, box.topLeft, box.size, style = Stroke((w * .009f).coerceAtLeast(1f)))
}

// ==================== BACKS ====================

internal fun DrawScope.drawCardBack(back: CardBack) {
    val w = size.width; val h = size.height; drawPaper()
    val m = w * .055f; val area = Size(w - 2 * m, h - 2 * m); val r = CornerRadius(w * .055f); val c = center
    val (a, b, fine) = when (back) {
        CardBack.ROYAL -> Triple(Color(0xFF3158B8), Color(0xFF172E74), Color(0xFFBCD2FF))
        CardBack.GARNET -> Triple(Color(0xFFC23048), Color(0xFF7A1226), Color(0xFFFFD3C4))
        CardBack.FERN -> Triple(Color(0xFF2A8A63), Color(0xFF0F4634), Color(0xFFC9F0D2))
        CardBack.NIGHT -> Triple(Color(0xFF6A3F9C), Color(0xFF2A1652), Color(0xFFE7CCFF))
        CardBack.PETALS -> Triple(Color(0xFF3B4470), Color(0xFF1B2040), Color(0xFFC9D2FF))
    }
    val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(m, m, w - m, h - m, r)) }
    clipPath(clip) {
        drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(a, Color.White, .10f), a, b), c, h * .62f))
        val thin = (w * .008f).coerceAtLeast(.8f)
        when (back) {
            CardBack.ROYAL -> {
                val s = w * .115f; val n = (h / s).toInt() + 6
                for (i in -n..n) { drawLine(fine.copy(alpha = .42f), Offset(c.x + i * s - h, c.y - h), Offset(c.x + i * s + h, c.y + h), thin); drawLine(fine.copy(alpha = .42f), Offset(c.x + i * s + h, c.y - h), Offset(c.x + i * s - h, c.y + h), thin) }
                for (y in -14..14) for (x in -10..10) if ((x + y) % 2 == 0) { val p = Offset(c.x + x * s / 2, c.y + y * s / 2); drawCircle(if (x % 2 == 0) GoldLight.copy(alpha = .95f) else fine.copy(alpha = .75f), s * (if (x % 2 == 0) .13f else .09f), p) }
            }
            CardBack.GARNET -> {
                val s = w * .155f
                for (y in -6..6) for (x in -5..5) { val p = Offset(c.x + (x + (if (y % 2 == 0) 0f else .5f)) * s, c.y + y * s * .80f); rotate(45f, p) { drawRect(fine.copy(alpha = .50f), p - Offset(s * .25f, s * .25f), Size(s * .5f, s * .5f), style = Stroke(thin)) }; for (i in 0 until 4) rotate(i * 90f, p) { petal(p, s * .20f, s * .075f, GoldLight.copy(alpha = .85f)) } }
            }
            CardBack.FERN -> {
                val s = w * .165f
                for (y in (h / s * 2).toInt() + 2 downTo -2) for (x in -1..7) { val p = Offset((x + (if (y % 2 == 0) 0f else .5f)) * s + m * .4f, y * s * .5f + s * .6f); drawCircle(lerp(b, a, .25f + .55f * ((x + y * 3).mod(4)) / 4f), s * .5f, p); for (k in listOf(.5f, .36f, .22f)) drawCircle(if (k > .4f) GoldLight.copy(alpha = .85f) else fine.copy(alpha = .55f), s * k, p, style = Stroke(thin)); drawCircle(GoldLight, s * .06f, p) }
            }
            CardBack.PETALS -> {
                val s = w * .20f; for (y in -5..5) for (x in -4..4) { val p = Offset(c.x + (x + (if (y % 2 == 0) 0f else .5f)) * s, c.y + y * s * .80f); drawCircle(fine.copy(alpha = .13f), s * .30f, p); drawCircle(fine.copy(alpha = .20f), s * .10f, p) }
                for (i in 0..3) rotate(45f + i * 90f, c) { petal(Offset(c.x, c.y - w * .205f), w * .20f, w * .115f, listOf(Color(0xFFF0584F), Color(0xFFF7B02E), Color(0xFF1DB0A0), Color(0xFF8A60DC))[i]) }
                drawCircle(Color.White, w * .075f, c); drawCircle(GoldLight, w * .045f, c)
            }
            CardBack.NIGHT -> {
                val rr = kotlin.random.Random(4); for (i in 0..5) drawCircle(fine.copy(alpha = .34f - i * .05f), w * (.31f + i * .055f), c, style = Stroke(thin))
                for (i in 0 until 46) { val p = Offset(rr.nextFloat() * w, rr.nextFloat() * h / 2); for (q in listOf(p, Offset(w - p.x, h - p.y))) drawCircle(Color.White.copy(alpha = .35f + .5f * rr.nextFloat()), w * (.004f + .007f * rr.nextFloat()), q) }
                for (turn in 0..1) rotate(turn * 180f, c) { star(Offset(c.x, h * .155f), w * .075f, GoldLight); star(Offset(c.x - w * .24f, h * .22f), w * .038f, fine); star(Offset(c.x + w * .24f, h * .22f), w * .038f, fine) }
            }
        }
        // The medallion in the middle.
        val k = w * .235f
        if (back != CardBack.PETALS) {
            drawCircle(b, k * 1.10f, c); drawCircle(GoldLight, k * 1.10f, c, style = Stroke(thin * 1.6f)); drawCircle(a, k * .96f, c); drawCircle(GoldLight.copy(alpha = .8f), k * .96f, c, style = Stroke(thin))
            for (i in 0 until 16) rotate(i * 22.5f, c) { petal(c, k * .70f, k * .13f, if (i % 2 == 0) GoldLight else fine.copy(alpha = .8f)) }
            for (i in 0 until 8) rotate(i * 45f, c) { petal(c, k * .34f, k * .10f, b) }
            drawCircle(GoldLight, k * .13f, c); drawCircle(b, k * .065f, c)
        }
        val inset = w * .035f
        drawRoundRect(GoldLight.copy(alpha = .9f), Offset(m + inset, m + inset), Size(area.width - 2 * inset, area.height - 2 * inset), CornerRadius(w * .035f), style = Stroke(thin * 1.5f))
    }
    drawRoundRect(b, Offset(m, m), area, r, style = Stroke((w * .010f).coerceAtLeast(1f)))
}

private fun DrawScope.star(c: Offset, r: Float, color: Color) = drawPath(Path().apply { for (i in 0 until 8) { val a = (i * 45f - 90f) * PI.toFloat() / 180f; val d = if (i % 2 == 0) r else r * .34f; val p = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }, color)
