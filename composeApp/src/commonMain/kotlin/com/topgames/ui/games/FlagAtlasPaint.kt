package com.topgames.ui.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.topgames.core.games.FlagAtlasFlag
import com.topgames.ui.SafeBrush
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The flag painter for Flag Atlas. Every flag is a short list of drawing steps (see FlagAtlasEngine's book):
// stripes, crosses, stars, discs, crescents, triangles and a few plain emblems, all drawn here from shapes and colours.

private class FlagAtlasStep(val op: String, val a: List<String>)

private val FlagAtlasSteps = HashMap<String, List<FlagAtlasStep>>()
private fun flagAtlasSteps(spec: String) = FlagAtlasSteps.getOrPut(spec) {
    spec.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { s -> val t = s.split(' ').filter { it.isNotEmpty() }; FlagAtlasStep(t[0], t.drop(1)) }
}

private fun flagAtlasColor(s: String): Color = when (s.substringBefore(':')) {
    "w" -> Color.White; "k" -> Color(0xFF111111)
    else -> { val h = s.substringBefore(':').removePrefix("#"); Color(0xFF000000 or h.toLong(16)) }
}
private fun flagAtlasWeight(s: String) = s.substringAfter(':', "1").toFloat()

/** Points of a star around (cx, cy): [n] points, outer radius [r], turned [rot] degrees (0 = a point straight up). */
internal fun flagAtlasStar(cx: Float, cy: Float, r: Float, n: Int = 5, rot: Float = 0f): Path {
    val inner = when { n == 5 -> .382f; n <= 4 -> .4f; n <= 8 -> .48f; else -> .56f }
    return Path().apply {
        for (i in 0 until n * 2) {
            val a = (-90f + rot + i * 180f / n) * PI.toFloat() / 180f; val rr = if (i % 2 == 0) r else r * inner
            val x = cx + cos(a) * rr; val y = cy + sin(a) * rr; if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/** The maple leaf, a simple eleven point outline, [s] tall. */
private fun flagAtlasLeaf(cx: Float, cy: Float, s: Float): Path {
    val p = floatArrayOf(0f, 1f, .13f, .74f, .3f, .82f, .24f, .42f, .5f, .62f, .56f, .5f, .82f, .56f, .72f, .3f, .86f, .2f, .48f, -.06f, .55f, -.22f,
        .08f, -.16f, .05f, -.62f, -.05f, -.62f, -.08f, -.16f, -.55f, -.22f, -.48f, -.06f, -.86f, .2f, -.72f, .3f, -.82f, .56f, -.56f, .5f, -.5f, .62f, -.24f, .42f, -.3f, .82f, -.13f, .74f)
    return Path().apply { for (i in p.indices step 2) { val x = cx + p[i] * s / 2; val y = cy - p[i + 1] * s / 2; if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
}

/** The union flag inside [r]: blue field, white and red diagonals, white and red cross. */
private fun DrawScope.flagAtlasUnion(r: Rect) {
    clipRect(r.left, r.top, r.right, r.bottom) {
        drawRect(Color(0xFF012169), r.topLeft, r.size); val h = r.height
        drawLine(Color.White, r.topLeft, r.bottomRight, h * .2f); drawLine(Color.White, Offset(r.left, r.bottom), Offset(r.right, r.top), h * .2f)
        drawLine(Color(0xFFC8102E), r.topLeft, r.bottomRight, h * .067f); drawLine(Color(0xFFC8102E), Offset(r.left, r.bottom), Offset(r.right, r.top), h * .067f)
        drawRect(Color.White, Offset(r.left, r.center.y - h / 6), Size(r.width, h / 3)); drawRect(Color.White, Offset(r.center.x - h / 6, r.top), Size(h / 3, h))
        drawRect(Color(0xFFC8102E), Offset(r.left, r.center.y - h / 10), Size(r.width, h / 5)); drawRect(Color(0xFFC8102E), Offset(r.center.x - h / 10, r.top), Size(h / 5, h))
    }
}

/** Paints a flat flag filling this whole DrawScope. */
internal fun DrawScope.drawFlagAtlasFlat(f: FlagAtlasFlag) {
    val W = size.width; val H = size.height
    fun x(s: String) = s.toFloat() * W
    fun y(s: String) = s.toFloat() * H
    fun u(s: String) = s.toFloat() * H
    for (st in flagAtlasSteps(f.spec)) {
        val a = st.a
        when (st.op) {
            "H" -> { val tot = a.sumOf { flagAtlasWeight(it).toDouble() }.toFloat(); var at = 0f
                for (c in a) { val k = flagAtlasWeight(c) / tot; drawRect(flagAtlasColor(c), Offset(0f, at * H), Size(W, k * H + 1f)); at += k } }
            "V" -> { val tot = a.sumOf { flagAtlasWeight(it).toDouble() }.toFloat(); var at = 0f
                for (c in a) { val k = flagAtlasWeight(c) / tot; drawRect(flagAtlasColor(c), Offset(at * W, 0f), Size(k * W + 1f, H)); at += k } }
            "L" -> { val n = a[2].toInt(); for (i in 0 until n) drawRect(flagAtlasColor(if (i % 2 == 0) a[0] else a[1]), Offset(0f, H * i / n), Size(W, H / n + 1f)) }
            "N" -> {
                drawRect(flagAtlasColor(a[0])); val inner = a.getOrNull(2); val t = H * (if (inner != null) .25f else .19f); val cx = H * (if (inner != null) .5f else .52f)
                drawRect(flagAtlasColor(a[1]), Offset(cx - t / 2, 0f), Size(t, H)); drawRect(flagAtlasColor(a[1]), Offset(0f, H / 2 - t / 2), Size(W, t))
                if (inner != null) { val q = t / 2; drawRect(flagAtlasColor(inner), Offset(cx - q / 2, 0f), Size(q, H)); drawRect(flagAtlasColor(inner), Offset(0f, H / 2 - q / 2), Size(W, q)) }
            }
            "P" -> { val t = u(a[1]); drawRect(flagAtlasColor(a[0]), Offset(0f, H / 2 - t / 2), Size(W, t)); drawRect(flagAtlasColor(a[0]), Offset(W / 2 - t / 2, 0f), Size(t, H)) }
            "Q" -> { val s = u(a[3]); val t = s * .3f; val c = Offset(x(a[1]), y(a[2]))
                drawRect(flagAtlasColor(a[0]), Offset(c.x - s / 2, c.y - t / 2), Size(s, t)); drawRect(flagAtlasColor(a[0]), Offset(c.x - t / 2, c.y - s / 2), Size(t, s)) }
            "X" -> { val t = u(a[1]); drawLine(flagAtlasColor(a[0]), Offset(-t, -t * H / W), Offset(W + t, H + t * H / W), t); drawLine(flagAtlasColor(a[0]), Offset(-t, H + t * H / W), Offset(W + t, -t * H / W), t) }
            "R" -> drawRect(flagAtlasColor(a[0]), Offset(x(a[1]), y(a[2])), Size(x(a[3]) + .5f, y(a[4]) + .5f))
            "D" -> drawCircle(flagAtlasColor(a[0]), u(a[3]), Offset(x(a[1]), y(a[2])))
            "O" -> drawCircle(flagAtlasColor(a[0]), u(a[3]), Offset(x(a[1]), y(a[2])), style = Stroke(u(a[4])))
            "E" -> { val rx = u(a[3]); val ry = u(a[4]); drawOval(flagAtlasColor(a[0]), Offset(x(a[1]) - rx, y(a[2]) - ry), Size(rx * 2, ry * 2)) }
            "S" -> drawPath(flagAtlasStar(x(a[1]), y(a[2]), u(a[3]), a.getOrNull(4)?.toInt() ?: 5, a.getOrNull(5)?.toFloat() ?: 0f), flagAtlasColor(a[0]))
            "So" -> { val c = Offset(x(a[1]), y(a[2])); val r = u(a[3]); val pts = (0 until 5).map { val g = (-90f + it * 144f) * PI.toFloat() / 180f; c + Offset(cos(g) * r, sin(g) * r) }
                val p = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until 5) lineTo(pts[i].x, pts[i].y); close() }; drawPath(p, flagAtlasColor(a[0]), style = Stroke(u(a[4]), join = StrokeJoin.Miter)) }
            "Dv" -> { val c = Offset(x(a[1]), y(a[2])); val r = u(a[3])
                for (k in 0..1) { val p = Path(); for (i in 0..2) { val g = ((if (k == 0) -90f else 90f) + i * 120f) * PI.toFloat() / 180f; val q = c + Offset(cos(g) * r, sin(g) * r); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, flagAtlasColor(a[0]), style = Stroke(u(a[4]))) } }
            "C" -> { val c = Offset(x(a[1]), y(a[2])); val r = u(a[3]); val g = a[5].toFloat() * PI.toFloat() / 180f; val off = u(a[4])
                val disc = Path().apply { addOval(Rect(c, r)) }; val cut = Path().apply { addOval(Rect(c + Offset(cos(g) * off, sin(g) * off), r * .82f)) }
                drawPath(Path().apply { op(disc, cut, PathOperation.Difference) }, flagAtlasColor(a[0])) }
            "T" -> drawPath(Path().apply { moveTo(0f, 0f); lineTo(x(a[1]), H / 2); lineTo(0f, H); close() }, flagAtlasColor(a[0]))
            "F" -> drawPath(Path().apply { moveTo(0f, 0f); lineTo(x(a[1]), y(a[2])); lineTo(x(a[1]), H - y(a[2])); lineTo(0f, H); close() }, flagAtlasColor(a[0]))
            "Z" -> { val p = when (a[1].toInt()) { 0 -> listOf(0f, 0f, W, 0f, 0f, H); 1 -> listOf(0f, 0f, W, 0f, W, H); 2 -> listOf(0f, H, W, H, W, 0f); else -> listOf(0f, 0f, 0f, H, W, H) }
                drawPath(Path().apply { moveTo(p[0], p[1]); lineTo(p[2], p[3]); lineTo(p[4], p[5]); close() }, flagAtlasColor(a[0])) }
            "B" -> { val t = u(a[1]); val e = t
                if (a.getOrNull(2) == "1") drawLine(flagAtlasColor(a[0]), Offset(-e, -e * H / W), Offset(W + e, H + e * H / W), t)
                else drawLine(flagAtlasColor(a[0]), Offset(-e, H + e * H / W), Offset(W + e, -e * H / W), t) }
            "Pg" -> { val v = a.drop(1).map { it.toFloat() }; drawPath(Path().apply { for (i in v.indices step 2) { val px = v[i] * W; val py = v[i + 1] * H; if (i == 0) moveTo(px, py) else lineTo(px, py) }; close() }, flagAtlasColor(a[0])) }
            "U" -> flagAtlasUnion(Rect(Offset(x(a[0]), y(a[1])), Size(x(a[2]), y(a[3]))))
            "Y" -> { val jx = x(a[2]); val p = Path().apply { moveTo(-W * .05f, -H * .05f * 1.2f); lineTo(jx, H / 2); lineTo(-W * .05f, H * 1.06f); moveTo(jx, H / 2); lineTo(W * 1.05f, H / 2) }
                drawPath(p, flagAtlasColor(a[0]), style = Stroke(u(a[1]), join = StrokeJoin.Miter)) }
            "A" -> { val c = Offset(x(a[1]), y(a[2])); val r = u(a[3]); val n = a[4].toInt(); val col = flagAtlasColor(a[0])
                val p = Path(); for (i in 0 until n) { val g = (i * 360f / n - 90f) * PI.toFloat() / 180f; val w = PI.toFloat() / n * .55f
                    p.moveTo(c.x + cos(g - w) * r * .58f, c.y + sin(g - w) * r * .58f); p.lineTo(c.x + cos(g) * r, c.y + sin(g) * r); p.lineTo(c.x + cos(g + w) * r * .58f, c.y + sin(g + w) * r * .58f); p.close() }
                drawPath(p, col); drawCircle(col, r * .52f, c) }
            "W" -> { val x0 = x(a[1]); val n = a[2].toInt(); val d = x(a[3])
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(x0, 0f); for (i in 0 until n) { lineTo(x0 + d, H * (i + .5f) / n); lineTo(x0, H * (i + 1f) / n) }; lineTo(0f, H); close() }, flagAtlasColor(a[0])) }
            "Rs" -> { val cx = x(a[1]); val cy = y(a[2]); val R = u(a[3]); val r = u(a[4]); val n = a[5].toInt(); val s0 = a[6].toFloat(); val sw = a[7].toFloat()
                for (i in 0 until n) { val g = (s0 + sw * i / (if (sw >= 360f) n else (n - 1).coerceAtLeast(1)).toFloat()) * PI.toFloat() / 180f
                    drawPath(flagAtlasStar(cx + cos(g) * R, cy + sin(g) * R, r), flagAtlasColor(a[0])) } }
            "G" -> { val r0 = Rect(Offset(x(a[1]), y(a[2])), Size(x(a[3]), y(a[4]))); val rows = a[5].toInt(); val cols = a[6].toInt(); val r = u(a[7])
                for (i in 0 until rows) { val n = if (i % 2 == 0) cols else cols - 1; val dx = r0.width / cols
                    for (j in 0 until n) drawPath(flagAtlasStar(r0.left + dx * (j + if (i % 2 == 0) .5f else 1f), r0.top + r0.height * (i + .5f) / rows, r), flagAtlasColor(a[0])) } }
            "M" -> { val c = Offset(x(a[1]), y(a[2])); val len = u(a[3]); val th = u(a[4]); val n = a[6].toInt()
                rotate(a[5].toFloat(), c) { for (i in 0 until n) { val yy = c.y + (i - (n - 1) / 2f) * th * 1.55f; drawRect(flagAtlasColor(a[0]), Offset(c.x - len / 2, yy - th / 2), Size(len, th)) } } }
            "K" -> { val c = Offset(x(a[0]), y(a[1])); val r = u(a[2]); val red = Color(0xFFCD2E3A); val blue = Color(0xFF0047A0)
                rotate(33.7f, c) { drawArc(red, 180f, 180f, true, c - Offset(r, r), Size(r * 2, r * 2)); drawArc(blue, 0f, 180f, true, c - Offset(r, r), Size(r * 2, r * 2))
                    drawCircle(red, r / 2, c - Offset(r / 2, 0f)); drawCircle(blue, r / 2, c + Offset(r / 2, 0f)) } }
            "Ck" -> { val s = u(a[2]); val n = a[3].toInt(); val c = Offset(x(a[0]), y(a[1])); val q = s / n
                for (i in 0 until n) for (j in 0 until n) drawRect(if ((i + j) % 2 == 0) Color(0xFFFF0000) else Color.White, Offset(c.x - s / 2 + j * q, c.y - s / 2 + i * q), Size(q + .5f, q + .5f))
                drawRect(Color(0xFF171796).copy(alpha = .6f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), style = Stroke(s * .03f)) }
            "J" -> drawPath(flagAtlasLeaf(x(a[1]), y(a[2]), u(a[3]) * 2f), flagAtlasColor(a[0]))
            "Sp" -> { val c = Offset(x(a[1]), y(a[2])); val r = u(a[3]); val n = a[4].toInt(); for (i in 0 until n) { val g = i * 2 * PI.toFloat() / n; drawLine(flagAtlasColor(a[0]), c, c + Offset(cos(g) * r, sin(g) * r), u(a[5])) } }
            "Ar" -> { val c = Offset(x(a[1]), y(a[2])); val R = u(a[3]); val clip = Path().apply { addOval(Rect(Offset(x(a[5]), y(a[6])), u(a[7]))) }
                clipPath(clip) { drawCircle(flagAtlasColor(a[0]), R, c, style = Stroke(u(a[4]))) } }
        }
    }
}

/**
 * A flag on cloth: drawn flat into [r], then lit with soft folds that ripple with [t] (seconds), a thin dark edge and a sheen.
 * [wave] 0 lies still (for small tiles), 1 waves gently.
 */
internal fun DrawScope.drawFlagAtlasCloth(f: FlagAtlasFlag, r: Rect, t: Float, wave: Float = 1f, corner: Float = r.height * .04f) {
    val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, androidx.compose.ui.geometry.CornerRadius(corner))) }
    // A soft shadow below the cloth.
    drawRoundRect(Color.Black.copy(alpha = .22f), r.topLeft + Offset(r.height * .03f, r.height * .06f), r.size, androidx.compose.ui.geometry.CornerRadius(corner))
    clipPath(shape) {
        translate(r.left, r.top) { inset(0f, 0f, size.width - r.width, size.height - r.height) { drawFlagAtlasFlat(f) } }
        if (wave > 0f) {
            // Folds: bands of light and shade running across, travelling toward the fly.
            val n = 26; val bw = r.width / n
            for (i in 0 until n) {
                val px = i / n.toFloat(); val k = sin(px * 9f - t * 3.1f) * (.35f + .65f * px) * wave
                val c = if (k > 0) Color.White.copy(alpha = .17f * k) else Color.Black.copy(alpha = -.2f * k)
                drawRect(c, Offset(r.left + i * bw, r.top), Size(bw + 1f, r.height))
            }
        }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent, Color.Black.copy(alpha = .10f)), r.top, r.bottom), r.topLeft, r.size)
    }
    drawPath(shape, Color.Black.copy(alpha = .28f), style = Stroke(maxOf(1f, r.height * .012f)))
}

/** The world as a flat map in [r]: oceans, soft land, a fine grid. [dots] lights places (lat, lon) in their colours. */
internal fun DrawScope.drawFlagAtlasWorld(r: Rect, land: Color, shore: Color, grid: Color) {
    fun p(la: Float, lo: Float) = Offset(r.left + (lo + 180f) / 360f * r.width, r.top + (90f - la) / 150f * r.height)
    for (la in -60..75 step 15) drawLine(grid, p(la.toFloat(), -180f), p(la.toFloat(), 180f), 1f)
    for (lo in -180..180 step 30) drawLine(grid, p(75f, lo.toFloat()), p(-60f, lo.toFloat()), 1f)
    for (poly in FlagAtlasLands) {
        val path = Path(); poly.forEachIndexed { i, (la, lo) -> val q = p(la, lo); if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }; path.close()
        drawPath(path, land); drawPath(path, shore, style = Stroke(maxOf(1f, r.width * .003f), join = StrokeJoin.Round))
    }
}
internal fun flagAtlasOnMap(r: Rect, lat: Float, lon: Float) = Offset(r.left + (lon + 180f) / 360f * r.width, r.top + (90f - lat) / 150f * r.height)

/** Rough outlines of the land, as latitude and longitude pairs. A copy of the outline Atlas Trivia draws on its globe, plus a few islands. */
internal val FlagAtlasLands: List<List<Pair<Float, Float>>> by lazy {
    fun p(vararg v: Int) = v.toList().chunked(2).map { (lo, la) -> la.toFloat() to lo.toFloat() }
    listOf(
        p(-168, 66, -140, 70, -120, 72, -95, 72, -80, 65, -62, 58, -55, 50, -66, 44, -76, 35, -81, 25, -82, 30, -90, 29, -97, 26, -97, 20, -90, 16, -83, 10, -78, 8, -86, 13, -95, 16, -105, 20, -112, 30, -117, 33, -124, 40, -124, 48, -135, 58, -152, 58, -165, 60),
        p(-78, 8, -72, 12, -62, 10, -50, 0, -35, -6, -39, -14, -41, -22, -48, -26, -58, -35, -65, -42, -68, -52, -72, -50, -74, -40, -71, -30, -71, -18, -76, -14, -81, -5, -80, 1),
        p(-10, 36, -9, 43, -2, 44, -5, 48, 2, 51, 8, 54, 8, 57, 5, 61, 14, 67, 25, 71, 40, 68, 60, 70, 80, 73, 105, 78, 130, 72, 160, 70, 180, 68, 170, 60, 160, 58, 143, 59, 135, 54, 140, 47, 130, 42, 127, 35, 122, 31, 120, 23, 110, 20, 108, 12, 105, 9, 100, 13, 98, 8, 103, 1, 98, 16, 92, 22, 88, 22, 80, 15, 77, 8, 72, 20, 66, 25, 57, 25, 56, 27, 50, 30, 48, 29, 56, 24, 59, 22, 52, 16, 45, 13, 43, 15, 35, 28, 34, 31, 36, 36, 28, 36, 27, 40, 23, 38, 22, 40, 19, 42, 16, 38, 15, 40, 12, 44, 8, 44, 3, 43, -1, 37, -6, 36),
        p(-17, 21, -10, 30, -6, 36, 10, 37, 20, 31, 32, 31, 35, 28, 43, 12, 51, 12, 45, 2, 40, -10, 40, -15, 35, -25, 32, -29, 20, -35, 18, -30, 12, -17, 13, -5, 9, 4, -8, 5, -17, 14),
        p(113, -22, 114, -34, 122, -34, 131, -31, 138, -35, 146, -39, 150, -37, 153, -28, 145, -15, 142, -11, 136, -12, 130, -12, 123, -16),
        p(-55, 60, -45, 60, -20, 70, -20, 82, -40, 83, -60, 80, -70, 76, -55, 68),
        p(-6, 50, 2, 51, 0, 53, -2, 56, -5, 58, -6, 56, -3, 54, -5, 52),
        p(130, 31, 135, 34, 140, 36, 142, 40, 141, 45, 139, 40, 136, 36, 131, 34),
        p(172, -35, 178, -38, 174, -41, 167, -46, 171, -44),
        p(44, -25, 47, -25, 50, -15, 49, -12, 44, -17),
        p(95, 5, 106, -6, 115, -8, 120, -9, 110, -2, 100, 2),
        p(110, 1, 117, 7, 119, 5, 117, -1, 111, -3),
        p(-10, 52, -6, 52, -6, 55, -9, 55),
        p(141, -3, 150, -6, 147, -10, 141, -9),
        p(120, 18, 123, 13, 126, 7, 122, 7, 120, 13),
        p(-24, 64, -14, 64, -14, 66, -22, 66),
        p(-85, 22, -74, 20, -77, 22, -84, 23),
        p(80, 10, 82, 7, 80, 6),
    )
}
