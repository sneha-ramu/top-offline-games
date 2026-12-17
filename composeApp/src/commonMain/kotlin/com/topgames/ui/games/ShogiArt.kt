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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Shogi pieces: wedges of boxwood, light for the side that moves first and honey-dark for the other, each with a drawn emblem and its name.
// A promoted piece turns red and wears a small star. Pieces point at the other side, so the way they point says whose they are.

internal val ShogiInk = Color(0xFF26160C); internal val ShogiRed = Color(0xFFC0281E)
private val ShogiKaya = WoodTone(Color(0xFFFCE3A6), Color(0xFFF0C878), Color(0xFFC0904A))
private val ShogiLight = listOf(Color(0xFFFFF1CF), Color(0xFFF6DCA4), Color(0xFFE0B672), Color(0xFF9A6A30))
private val ShogiDark = listOf(Color(0xFFF0C27E), Color(0xFFD99A52), Color(0xFFB26E30), Color(0xFF6A3C14))

/** How big each kind is, against the square. Bigger pieces matter more, as on a real set. */
private fun shogiSize(k: Int) = when (k) { 8 -> 1f; 7, 15, 6, 14 -> .96f; 5, 4, 12 -> .925f; 3, 11 -> .895f; 2, 10 -> .87f; else -> .84f }
internal fun shogiLabel(k: Int) = when (k) { 1 -> "Pawn"; 2 -> "Lance"; 3 -> "Knight"; 4 -> "Silver"; 5 -> "Gold"; 6 -> "Bishop"; 7 -> "Rook"; 8 -> "King"; 9 -> "Tokin"; 10 -> "Lance+"; 11 -> "Knight+"; 12 -> "Silver+"; 14 -> "Horse"; 15 -> "Dragon"; else -> "" }

private fun wedge(c: Offset, w: Float, h: Float, down: Boolean = false) = Path().apply {
    val g = if (down) -1f else 1f; fun q(x: Float, y: Float) = Offset(c.x + x * w, c.y + g * y * h)
    val top = q(0f, -.5f); val r = q(.40f, -.25f); val br = q(.5f, .5f)
    moveTo(top.x, top.y); q(.20f, -.40f).let { a -> quadraticTo(a.x, a.y, r.x, r.y) }; q(.47f, .1f).let { a -> quadraticTo(a.x, a.y, br.x, q(0f, .48f).y) }
    q(.49f, .5f).let { a -> val b = q(.45f, .5f); quadraticTo(a.x, a.y, b.x, b.y) }; q(-.45f, .5f).let { lineTo(it.x, it.y) }; q(-.49f, .5f).let { a -> val b = q(-.5f, .48f); quadraticTo(a.x, a.y, b.x, b.y) }
    q(-.47f, .1f).let { a -> val b = q(-.40f, -.25f); quadraticTo(a.x, a.y, b.x, b.y) }; q(-.20f, -.40f).let { a -> quadraticTo(a.x, a.y, top.x, top.y) }; close()
}

/** One piece drawn upright with its middle at [c]; [w] and [h] are the square it stands in. */
internal fun DrawScope.drawShogiPiece(kind: Int, dark: Boolean, c: Offset, w0: Float, h0: Float, ink: TextMeasurer, label: Boolean = true, down: Boolean = false) {
    val k = shogiSize(kind); val w = w0 * .86f * k; val h = h0 * .90f * k; val wood = if (dark) ShogiDark else ShogiLight
    // The side of the piece, seen a little from below the face.
    val side = wedge(c + Offset(0f, h * .055f), w, h, down)
    drawPath(side, Brush.verticalGradient(listOf(wood[2], wood[3]), c.y - h / 2, c.y + h / 2))
    val face = wedge(c, w, h, down)
    drawPath(face, Brush.linearGradient(listOf(wood[0], wood[1], wood[2]), Offset(c.x - w * .5f, c.y - h * .5f), Offset(c.x + w * .5f, c.y + h * .55f)))
    clipPath(face) {
        // Quiet grain, then a soft rounded light on the upper left.
        for (i in 0..5) { val y = c.y - h * .45f + h * (i * .19f + (kind * 7 % 5) * .02f); val p = Path().apply { moveTo(c.x - w, y); quadraticTo(c.x, y + h * (.05f + .03f * (i % 2)), c.x + w, y - h * .02f) }; drawPath(p, wood[3].copy(alpha = .10f), style = Stroke(h * .012f)) }
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .32f), Color.Transparent), c - Offset(w * .25f, h * .25f), w * .7f), w * .7f, c - Offset(w * .25f, h * .25f))
    }
    drawPath(face, Brush.linearGradient(listOf(Color.White.copy(alpha = .75f), Color.White.copy(alpha = .1f), Color.Black.copy(alpha = .30f)), Offset(c.x - w * .5f, c.y - h * .5f), Offset(c.x + w * .5f, c.y + h * .5f)), style = Stroke(h * .028f))
    rotate(if (down) 180f else 0f, c) { shogiMarks(kind, dark, c, w, h, ink, label) }
}

private fun DrawScope.shogiMarks(kind: Int, dark: Boolean, c: Offset, w: Float, h: Float, ink: TextMeasurer, label: Boolean) {
    val promoted = kind >= 9; val col = if (promoted) ShogiRed else ShogiInk
    val u = w * .27f; val e = Offset(c.x, c.y - h * (if (label) .055f else -.02f))
    drawShogiEmblem(if (promoted) kind - 8 else kind, e, u * (if (label) 1f else 1.15f), col, dark)
    if (promoted) drawShogiStar(e + Offset(u * 1.05f, -u * .75f), u * .36f, ShogiRed)
    if (label) {
        val style = TextStyle(col, fontSize = (h * .135f / density).sp / fontScale, fontWeight = FontWeight.Black, letterSpacing = (-.02f).sp)
        val m = ink.measure(shogiLabel(kind), style); val sx = ((w * .80f) / m.size.width).coerceAtMost(1f)
        val at = Offset(c.x - m.size.width / 2f, c.y + h * .30f - m.size.height / 2f)
        scale(sx, 1f, Offset(c.x, at.y)) { drawText(m, topLeft = at) }
    }
}

internal fun DrawScope.drawShogiStar(c: Offset, r: Float, col: Color) {
    val p = Path(); for (i in 0..9) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val rr = if (i % 2 == 0) r else r * .45f; val x = c.x + cos(a) * rr; val y = c.y + sin(a) * rr; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close(); drawPath(p, col)
}

/** The emblem of a kind (1..8) in a box of half-size [u]. */
internal fun DrawScope.drawShogiEmblem(k: Int, c: Offset, u: Float, col: Color, dark: Boolean) {
    fun p(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
    fun path(vararg pts: Pair<Float, Float>) = Path().apply { pts.forEachIndexed { i, (x, y) -> val q = p(x, y); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    val paper = (if (dark) ShogiDark else ShogiLight)[1]
    when (k) {
        8 -> { // a crown
            drawPath(path(-.85f to .42f, -.95f to -.50f, -.45f to .02f, 0f to -.78f, .45f to .02f, .95f to -.50f, .85f to .42f), col)
            drawRoundRect(col, p(-.88f, .50f), Size(1.76f * u, .30f * u), CornerRadius(.08f * u))
            for ((x, y) in listOf(-.95f to -.55f, 0f to -.84f, .95f to -.55f)) drawCircle(col, .15f * u, p(x, y))
            drawCircle(paper, .13f * u, p(0f, .18f))
        }
        7 -> { // a tower
            drawPath(path(-.78f to -.82f, -.46f to -.82f, -.46f to -.58f, -.16f to -.58f, -.16f to -.82f, .16f to -.82f, .16f to -.58f, .46f to -.58f, .46f to -.82f, .78f to -.82f, .78f to -.30f, .56f to -.30f, .56f to .56f, .82f to .82f, -.82f to .82f, -.56f to .56f, -.56f to -.30f, -.78f to -.30f), col)
            val door = Path().apply { moveTo(p(-.20f, .82f).x, p(0f, .82f).y); lineTo(p(-.20f, .30f).x, p(0f, .30f).y); quadraticTo(p(0f, .05f).x, p(0f, .05f).y, p(.20f, .30f).x, p(0f, .30f).y); lineTo(p(.20f, .82f).x, p(0f, .82f).y); close() }; drawPath(door, paper)
        }
        6 -> { // a pointed hat with a slit
            val hat = Path().apply { val a = p(0f, -.92f); moveTo(a.x, a.y); quadraticTo(p(.80f, -.25f).x, p(0f, -.25f).y, p(.52f, .52f).x, p(0f, .52f).y); lineTo(p(-.52f, .52f).x, p(0f, .52f).y); quadraticTo(p(-.80f, -.25f).x, p(0f, -.25f).y, a.x, a.y); close() }
            drawPath(hat, col); drawRoundRect(col, p(-.66f, .56f), Size(1.32f * u, .28f * u), CornerRadius(.08f * u))
            drawLine(paper, p(.06f, -.52f), p(.40f, -.02f), .14f * u, StrokeCap.Round); drawCircle(col, .13f * u, p(0f, -.98f))
        }
        5 -> { // a gold coin with a star
            drawCircle(col, .86f * u, c); drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF1B0), Color(0xFFE8B43A), Color(0xFFA9701A)), p(-.7f, -.7f), p(.7f, .7f)), .70f * u, c)
            drawShogiStar(c + Offset(0f, .04f * u), .48f * u, col)
        }
        4 -> { // a silver shield
            val sh = path(-.78f to -.78f, .78f to -.78f, .78f to .02f, 0f to .90f, -.78f to .02f)
            drawPath(sh, col); val inner = Path().apply { val a = p(-.60f, -.62f); moveTo(a.x, a.y); lineTo(p(.60f, -.62f).x, a.y); lineTo(p(.60f, 0f).x, p(0f, 0f).y); lineTo(p(0f, .66f).x, p(0f, .66f).y); lineTo(p(-.60f, 0f).x, p(0f, 0f).y); close() }
            drawPath(inner, Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC9CED6), Color(0xFF7C8592)), p(-.6f, -.6f), p(.6f, .6f)))
            drawLine(col, p(-.36f, -.10f), p(0f, .22f), .16f * u, StrokeCap.Round); drawLine(col, p(0f, .22f), p(.36f, -.10f), .16f * u, StrokeCap.Round)
        }
        3 -> { // a horse's head
            val hh = Path().apply {
                val a = p(-.55f, .90f); moveTo(a.x, a.y)
                quadraticTo(p(-.62f, .10f).x, p(0f, .10f).y, p(-.20f, -.45f).x, p(0f, -.45f).y); lineTo(p(-.10f, -.92f).x, p(0f, -.92f).y); lineTo(p(.10f, -.62f).x, p(0f, -.62f).y)
                quadraticTo(p(.55f, -.55f).x, p(0f, -.55f).y, p(.88f, .02f).x, p(0f, .02f).y); quadraticTo(p(.86f, .26f).x, p(0f, .26f).y, p(.58f, .24f).x, p(0f, .24f).y)
                quadraticTo(p(.30f, .10f).x, p(0f, .10f).y, p(.16f, .22f).x, p(0f, .22f).y); quadraticTo(p(.32f, .58f).x, p(0f, .58f).y, p(.58f, .90f).x, p(0f, .90f).y); close()
            }
            drawPath(hh, col); drawCircle(paper, .10f * u, p(.22f, -.28f))
        }
        2 -> { // a spear
            drawLine(col, p(0f, .92f), p(0f, -.30f), .17f * u, StrokeCap.Round); drawLine(col, p(-.30f, -.22f), p(.30f, -.22f), .14f * u, StrokeCap.Round)
            val tip = Path().apply { val a = p(0f, -.98f); moveTo(a.x, a.y); quadraticTo(p(.42f, -.55f).x, p(0f, -.55f).y, p(0f, -.30f).x, p(0f, -.30f).y); quadraticTo(p(-.42f, -.55f).x, p(0f, -.55f).y, a.x, a.y); close() }
            drawPath(tip, col)
        }
        else -> { // a foot soldier
            drawCircle(col, .32f * u, p(0f, -.42f)); val body = Path().apply { val a = p(-.70f, .82f); moveTo(a.x, a.y); quadraticTo(p(-.66f, -.04f).x, p(0f, -.04f).y, p(0f, -.04f).x, p(0f, -.04f).y); quadraticTo(p(.66f, -.04f).x, p(0f, -.04f).y, p(.70f, .82f).x, p(0f, .82f).y); close() }; drawPath(body, col)
            drawLine(paper, p(-.22f, .30f), p(.22f, .30f), .10f * u, StrokeCap.Round)
        }
    }
}

/** Every piece drawn once at one size, both woods. */
internal class ShogiSet(val w: Float, val h: Float, density: Density, ink: TextMeasurer) {
    private val iw = (w + 2).toInt(); private val ih = (h * 1.12f + 2).toInt()
    private val pics = Array(4) { i -> Array(16) { k -> if (k == 0 || k == 13) null else boardPicture(iw, ih, density) { drawShogiPiece(k, i % 2 == 1, Offset(iw / 2f, h / 2f + 1f), w, h, ink, down = i >= 2) } } }
    /** Draws piece [p] (kind + 16 * side) at [c]; [down] when it points at the bottom. */
    fun DrawScope.piece(p: Int, c: Offset, down: Boolean, scale: Float = 1f, alpha: Float = 1f, lift: Float = 0f, flipX: Float = 1f) {
        val k = p and 15; val img = pics[(p shr 4) + if (down) 2 else 0][k] ?: return
        val up = h * .22f * lift; drawContact(c + Offset(w * .05f * (1 + lift), h * (.36f + .04f * lift)), w * .40f * scale * (1 + .25f * lift), h * .14f * scale * (1 + .2f * lift), .38f * alpha * (1 - .4f * lift))
        val at = c - Offset(0f, up)
        scale(flipX, 1f, at) { putPicture(img, at + Offset(0f, (ih / 2f - h / 2f - 1f) * scale), iw * scale, ih * scale, alpha) }
    }
}

internal object ShogiPictures {
    private val sets = LinkedHashMap<Int, ShogiSet>()
    fun of(w: Float, density: Density, ink: TextMeasurer): ShogiSet = sets.getOrPut(w.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); ShogiSet(w, w * 1.08f, density, ink) }
}

/** Where everything lies: the stand of the top player, the board, the stand of the bottom player. */
internal class ShogiSpace(val width: Float, val turned: Boolean) {
    val cw = width / 9.64f; val ch = cw * 1.08f; val edge = cw * .32f; val stand = ch * 1.06f; val gap = cw * .16f
    val boardTop = stand + gap; val board = Rect(0f, boardTop, width, boardTop + ch * 9 + edge * 2); val height = board.bottom + gap + stand
    val top = Rect(cw * .10f, 0f, width - cw * .10f, stand); val bottom = Rect(cw * .10f, board.bottom + gap, width - cw * .10f, height)
    fun mid(s: Int): Offset { val r = s / 9; val c = s % 9; val vr = if (turned) 8 - r else r; val vc = if (turned) 8 - c else c; return Offset(edge + (vc + .5f) * cw, boardTop + edge + (vr + .5f) * ch) }
    fun at(p: Offset): Int? { val x = ((p.x - edge) / cw); val y = ((p.y - boardTop - edge) / ch); if (x < -.25f || y < -.25f || x > 9.25f || y > 9.25f) return null; val vc = x.toInt().coerceIn(0, 8); val vr = y.toInt().coerceIn(0, 8); val r = if (turned) 8 - vr else vr; val c = if (turned) 8 - vc else vc; return r * 9 + c }
    /** Whether the side's stand is the bottom one. */
    fun bottomSide() = if (turned) 1 else 0
    fun standRect(side: Int) = if (side == bottomSide()) bottom else top
    /** The place of kind [k] (1..7) on a side's stand: rook and bishop to the owner's left, pawns to the right. */
    fun slot(side: Int, k: Int): Offset { val r = standRect(side); val i = 7 - k; val step = r.width / 7f; val x = if (side == bottomSide()) r.left + step * (i + .5f) else r.right - step * (i + .5f); return Offset(x, r.center.y) }
    fun standAt(p: Offset, side: Int): Int? { val r = standRect(side); if (!r.inflate(cw * .1f).contains(p)) return null; return (1..7).minByOrNull { (slot(side, it) - p).getDistance() } }
}

private val standWood = WoodTone(Color(0xFFB0703E), Color(0xFF8A4E26), Color(0xFF4E2610))

/** The board and both stands, drawn once. */
internal fun DrawScope.drawShogiTable(sp: ShogiSpace) {
    val b = sp.board; val cw = sp.cw; val ch = sp.ch
    for (r in listOf(sp.top, sp.bottom)) {
        drawBoardShadow(r, cw * .25f, cw * .35f)
        val box = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, CornerRadius(cw * .22f))) }
        clipPath(box) { drawWood(r, standWood, (r.top * 7).toInt(), true, strong = .45f) }
        val inner = r.deflate(cw * .14f)
        drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .38f), Color.Black.copy(alpha = .12f), Color.White.copy(alpha = .10f)), inner.top, inner.bottom), inner.topLeft, inner.size, CornerRadius(cw * .12f))
        drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent, Color.Black.copy(alpha = .35f)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(cw * .22f), style = Stroke(cw * .045f))
    }
    drawBoardShadow(b, cw * .12f, cw * .55f)
    // The block of golden wood, a little thicker at the foot.
    val foot = cw * .13f; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB07A36), Color(0xFF6E4518)), b.bottom - foot * 2, b.bottom), Offset(b.left, b.bottom - foot * 2), Size(b.width, foot * 2), CornerRadius(cw * .10f))
    val face = Rect(b.left, b.top, b.right, b.bottom - foot)
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(face, CornerRadius(cw * .10f))) }) { drawWood(face, ShogiKaya, 7, true, fine = .8f, strong = .30f) }
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent, Color.Black.copy(alpha = .25f)), face.topLeft, face.bottomRight), face.topLeft, face.size, CornerRadius(cw * .10f), style = Stroke(cw * .04f))
    val gx = sp.edge; val gy = sp.boardTop + sp.edge; val line = ShogiInk.copy(alpha = .78f)
    // The three far rows of each side are where pieces promote: a faint warm wash marks them.
    drawRect(Color(0xFFD9562E).copy(alpha = .07f), Offset(gx, gy), Size(cw * 9, ch * 3)); drawRect(Color(0xFFD9562E).copy(alpha = .07f), Offset(gx, gy + ch * 6), Size(cw * 9, ch * 3))
    for (i in 0..9) { val w = if (i == 0 || i == 9) cw * .035f else cw * .018f; drawLine(line, Offset(gx + i * cw, gy), Offset(gx + i * cw, gy + ch * 9), w); drawLine(line, Offset(gx, gy + i * ch), Offset(gx + cw * 9, gy + i * ch), w) }
    for ((x, y) in listOf(3 to 3, 6 to 3, 3 to 6, 6 to 6)) drawCircle(ShogiInk, cw * .065f, Offset(gx + x * cw, gy + y * ch))
}

/** A small board corner for covers and guide pages: [cols] x [rows] squares of golden wood with lines. */
internal fun DrawScope.drawShogiCorner(o: Offset, cw: Float, ch: Float, cols: Int, rows: Int) {
    val w = cw * cols; val h = ch * rows; val e = cw * .22f; val r = Rect(o.x - e, o.y - e, o.x + w + e, o.y + h + e)
    drawBoardShadow(r, e, e * 1.6f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB07A36), Color(0xFF6E4518))), Offset(r.left, r.bottom - e * .3f), Size(r.width, e * .9f), CornerRadius(e * .5f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFE8B0), Color(0xFFF0C878), Color(0xFFD8A65A)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(e * .5f))
    drawRoundRect(Color.White.copy(alpha = .45f), r.topLeft, r.size, CornerRadius(e * .5f), style = Stroke(e * .12f))
    for (i in 0..cols) drawLine(ShogiInk.copy(alpha = .75f), Offset(o.x + i * cw, o.y), Offset(o.x + i * cw, o.y + h), cw * .02f)
    for (i in 0..rows) drawLine(ShogiInk.copy(alpha = .75f), Offset(o.x, o.y + i * ch), Offset(o.x + w, o.y + i * ch), cw * .02f)
}
