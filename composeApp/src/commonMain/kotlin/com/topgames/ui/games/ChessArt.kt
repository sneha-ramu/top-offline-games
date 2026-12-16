package com.topgames.ui.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// The chess men: turned on a lathe (see drawTurned in BoardKit.kt), the knight carved. One square is 1 unit high.

private const val TILT = .25f

/** Foot, ring and waist are shared, so the men look like one family. */
private fun TurnedShape.foot(r: Float) { start(r * .96f, 0f); line(r, .012f); line(r, .05f); bead(r * 1.02f, .085f, r * .88f); curve(r * .86f, .125f, r * .70f, .135f); bead(r * .78f, .172f, r * .62f) }
private fun TurnedShape.collar(r: Float, at: Float, neck: Float) { bead(r * .86f, at + .022f, neck * 1.06f); line(neck * 1.12f, at + .024f); bead(r, at + .062f, neck * .9f) }

private val Pawn = TurnedShape { foot(.235f); curve(.105f, .215f, .085f, .365f); collar(.135f, .365f, .085f); line(.08f, .432f); ball(.128f, .535f) }
private val Rook = TurnedShape { foot(.265f); curve(.165f, .235f, .150f, .455f); bead(.185f, .490f, .155f); curve(.165f, .51f, .205f, .535f); line(.208f, .60f); line(.208f, .655f) }
private val Bishop = TurnedShape { foot(.255f); curve(.110f, .235f, .088f, .455f); collar(.150f, .455f, .086f); line(.085f, .525f); curve(.172f, .555f, .150f, .635f); curve(.118f, .735f, .036f, .785f); line(.030f, .79f); ball(.044f, .822f) }
private val Queen = TurnedShape { foot(.275f); curve(.120f, .24f, .092f, .53f); collar(.160f, .53f, .090f); line(.088f, .60f); curve(.105f, .70f, .170f, .785f); line(.176f, .80f) }
private val King = TurnedShape { foot(.285f); curve(.128f, .25f, .100f, .56f); collar(.170f, .56f, .098f); line(.096f, .63f); curve(.120f, .74f, .168f, .815f); bead(.180f, .842f, .150f); curve(.140f, .875f, .045f, .893f) }
private val KnightFoot = TurnedShape { foot(.265f); line(.168f, .185f) }

/** Draws one man with its foot's middle on [foot]; [u] is the size of a square. */
internal fun DrawScope.drawChessMan(kind: Int, white: Boolean, foot: Offset, u: Float) {
    val m = if (white) Turned.Ivory else Turned.Ebony; val edge = if (white) Color(0xFF6B4527) else Color(0xFF000000)
    val up = sqrt(1 - TILT * TILT); fun y(h: Float) = foot.y - h * u * up
    when (kind) {
        1 -> drawTurned(foot, u, Pawn, m, TILT)
        2 -> { drawTurned(foot, u, KnightFoot, m, TILT); drawHorse(Offset(foot.x, y(.165f)), u, m, edge) }
        3 -> {
            drawTurned(foot, u, Bishop, m, TILT)
            // The cut in the mitre.
            val a = Offset(foot.x + .020f * u, y(.735f)); val b = Offset(foot.x + .092f * u, y(.640f)); val mid = Offset(foot.x + .030f * u, y(.655f))
            val cut = Path().apply { moveTo(a.x, a.y); quadraticTo(mid.x, mid.y, b.x - .03f * u, b.y + .018f * u) }
            drawPath(cut, m.at(.95f, 0f), style = Stroke(.034f * u, cap = StrokeCap.Round)); drawPath(cut, lerp(m.dark, Color.Black, .35f), style = Stroke(.021f * u, cap = StrokeCap.Round))
        }
        4 -> { drawTurned(foot, u, Rook, m, TILT); drawTower(Offset(foot.x, y(.655f)), u, m) }
        5 -> {
            // Eight points around the rim, the far ones first, each with a bead.
            val rim = .172f * u; val c = Offset(foot.x, y(.795f)); val ry = rim * TILT
            fun point(i: Int) { val a = (i * 45f + 22.5f) * PI.toFloat() / 180f; val p = c + Offset(cos(a) * rim, sin(a) * ry); bead(p - Offset(0f, .040f * u), .034f * u, m) }
            for (i in 4..7) point(i)
            drawTurned(foot, u, Queen, m, TILT)
            drawOval(Brush.horizontalGradient(listOf(m.at(.30f, 0f), m.at(.12f, 0f)), c.x - rim, c.x + rim), Offset(c.x - rim * .86f, c.y - ry * .86f), Size(rim * 1.72f, ry * 1.72f))
            drawTurned(Offset(c.x, c.y + .010f * u), u, TurnedShape { start(.13f, 0f); curve(.11f, .055f, .03f, .075f); ball(.046f, .105f) }, m, TILT)
            for (i in 0..3) point(i)
        }
        else -> {
            drawTurned(foot, u, King, m, TILT)
            val c = Offset(foot.x, y(.95f)); val w = .030f * u
            fun cross(o: Offset, g: Float) = Path().apply {
                val x = c.x + o.x; val yy = c.y + o.y; val l = .072f * u; val f = w * 1.45f + g; val n = w * .78f + g; val e = l + g
                moveTo(x - f, yy - e); lineTo(x + f, yy - e); lineTo(x + n, yy - n); lineTo(x + e * .92f, yy - f); lineTo(x + e * .92f, yy + f); lineTo(x + n, yy + n); lineTo(x + f * .9f, yy + e * 1.1f); lineTo(x - f * .9f, yy + e * 1.1f); lineTo(x - n, yy + n); lineTo(x - e * .92f, yy + f); lineTo(x - e * .92f, yy - f); lineTo(x - n, yy - n); close()
            }
            drawPath(cross(Offset(u * .010f, u * .008f), 0f), m.at(.10f, 0f), style = Stroke(u * .012f, join = StrokeJoin.Round)); drawPath(cross(Offset(u * .010f, u * .008f), 0f), m.at(.10f, 0f))
            drawPath(cross(Offset.Zero, 0f), Brush.linearGradient(listOf(m.at(1f, .6f), m.at(.72f, 0f), m.at(.34f, 0f)), c - Offset(u * .07f, u * .07f), c + Offset(u * .07f, u * .07f)))
        }
    }
}

private fun DrawScope.bead(c: Offset, r: Float, m: Turned) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to m.at(1f, .8f), .35f to m.at(.80f, 0f), .8f to m.at(.40f, 0f), 1f to m.at(.16f, 0f), center = c - Offset(r * .35f, r * .42f), radius = r * 1.5f), r, c)
}

/** Battlements: a hollow with a wall around it, cut four times. [c] is the middle of the top rim of the turned part. */
private fun DrawScope.drawTower(c: Offset, u: Float, m: Turned) {
    val rx = .208f * u; val ry = rx * TILT; val inX = rx * .70f; val inY = ry * .70f; val tall = .085f * u
    val blocks = 6; val open = 22f
    fun at(a: Float, x: Float, y: Float, h: Float): Offset { val g = a * PI.toFloat() / 180f; return Offset(c.x + cos(g) * x, c.y + sin(g) * y - h) }
    fun wall(a0: Float, a1: Float, x: Float, y: Float, inside: Boolean) {
        val n = 7; for (i in 0 until n) { val p = a0 + (a1 - a0) * i / n; val q = a0 + (a1 - a0) * (i + 1) / n + .6f; val g = (p + q) / 2 * PI.toFloat() / 180f; val k = if (inside) -1f else 1f
            val lit = (cos(g) * k * -.50f + sin(g) * k * .56f).coerceAtLeast(0f); val s = (cos(g) * k * -.26f + sin(g) * k * .93f).coerceAtLeast(0f); var e = s * s; e *= e; e *= e; e *= e
            val shape = Path().apply { val a = at(p, x, y, 0f); val b = at(q, x, y, 0f); val t = at(q, x, y, tall); val d = at(p, x, y, tall); moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(t.x, t.y); lineTo(d.x, d.y); close() }
            drawPath(shape, m.at((if (inside) .04f else .12f) + lit * .9f, e)) }
    }
    fun top(a0: Float, a1: Float) { val shape = Path().apply { for (i in 0..8) { val p = at(a0 + (a1 - a0) * i / 8, rx, ry, tall); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; for (i in 8 downTo 0) { val p = at(a0 + (a1 - a0) * i / 8, inX, inY, tall); lineTo(p.x, p.y) }; close() }; drawPath(shape, m.at(.86f, .12f)); drawPath(shape, m.at(1f, .3f), style = Stroke(u * .006f)) }
    fun side(a: Float) { val shape = Path().apply { val p = at(a, rx, ry, 0f); val q = at(a, inX, inY, 0f); val r = at(a, inX, inY, tall); val s = at(a, rx, ry, tall); moveTo(p.x, p.y); lineTo(q.x, q.y); lineTo(r.x, r.y); lineTo(s.x, s.y); close() }; drawPath(shape, m.at(.22f, 0f)) }
    drawOval(m.at(.62f, 0f), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2)); drawOval(Brush.horizontalGradient(listOf(m.at(.04f, 0f), m.at(.26f, 0f)), c.x - inX, c.x + inX), Offset(c.x - inX, c.y - inY), Size(inX * 2, inY * 2))
    val all = (0 until blocks).map { it * 60f + 30f }.sortedBy { sin(it * PI.toFloat() / 180f) }
    for (a in all) { val a0 = a - 30f + open / 2; val a1 = a + 30f - open / 2; val front = sin(a * PI.toFloat() / 180f) > 0
        if (front) { side(a0); side(a1); wall(a0, a1, rx, ry, false) } else wall(a0, a1, inX, inY, true); top(a0, a1) }
}

/** The carved horse's head, looking left. */
private fun DrawScope.drawHorse(o: Offset, u: Float, m: Turned, edge: Color) {
    fun p(x: Float, y: Float) = Offset(o.x + x * u, o.y - y * u)
    fun Path.to(x: Float, y: Float) = p(x, y).let { lineTo(it.x, it.y) }
    fun Path.c(a: Float, b: Float, c: Float, d: Float, x: Float, y: Float) { val q = p(a, b); val r = p(c, d); val e = p(x, y); cubicTo(q.x, q.y, r.x, r.y, e.x, e.y) }
    val head = Path().apply {
        p(-.172f, -.01f).let { moveTo(it.x, it.y) }
        c(-.165f, .10f, -.075f, .165f, -.055f, .245f)                 // chest up to the throat
        c(-.085f, .240f, -.105f, .215f, -.135f, .200f)                // under the jaw
        c(-.165f, .160f, -.215f, .155f, -.242f, .190f)                // chin
        c(-.275f, .215f, -.268f, .262f, -.240f, .288f)                // lips and nose
        c(-.205f, .335f, -.180f, .390f, -.155f, .440f)                // bridge of the nose
        c(-.140f, .490f, -.110f, .515f, -.078f, .535f)                // forehead
        c(-.070f, .575f, -.055f, .605f, -.028f, .640f)                // ear
        c(-.008f, .610f, .004f, .580f, .010f, .552f)
        c(.115f, .520f, .200f, .400f, .205f, .240f)                   // neck
        c(.208f, .140f, .190f, .060f, .182f, -.01f)
        c(.100f, -.052f, -.090f, -.052f, -.172f, -.01f); close()
    }
    val box = Rect(p(-.27f, .64f), p(.21f, -.04f))
    drawPath(head, m.at(.06f, 0f), style = Stroke(u * .016f, join = StrokeJoin.Round))
    drawPath(head, Brush.linearGradient(0f to m.at(.96f, .10f), .38f to m.at(.74f, 0f), .72f to m.at(.46f, 0f), 1f to m.at(.16f, 0f), start = box.topLeft, end = box.bottomRight))
    clipPath(head) {
        // Rounded towards the light and away from it: a bright edge inside the upper left, a dark one inside the lower right.
        for (i in 1..7) { val w = u * .018f * i; drawPath(Path().apply { addPath(head, Offset(-u * .010f * i, -u * .006f * i)) }, m.at(.05f, 0f).copy(alpha = .085f), style = Stroke(w)) }
        for (i in 1..5) drawPath(Path().apply { addPath(head, Offset(u * .006f * i, u * .006f * i)) }, m.at(1f, .5f).copy(alpha = .10f), style = Stroke(u * .010f * i))
        // Neck muscle and cheek.
        fun glow(x: Float, y: Float, r: Float, lit: Boolean, a: Float) { val q = p(x, y); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (lit) m.at(1f, .35f) else m.at(.05f, 0f)).copy(alpha = a), Color.Transparent), q, r * u), r * u, q) }
        glow(-.045f, .385f, .115f, true, .55f); glow(.030f, .130f, .15f, true, .35f); glow(-.045f, .205f, .085f, false, .55f); glow(-.205f, .245f, .07f, true, .45f)
        // Mane: carved locks along the neck.
        val dark = m.at(.04f, 0f); val bright = m.at(.98f, .2f)
        val locks = listOf(floatArrayOf(.012f, .545f, .060f, .470f, .020f, .420f), floatArrayOf(.070f, .515f, .115f, .430f, .060f, .365f), floatArrayOf(.120f, .465f, .155f, .370f, .088f, .300f), floatArrayOf(.160f, .400f, .185f, .300f, .104f, .230f), floatArrayOf(.188f, .320f, .200f, .220f, .112f, .155f), floatArrayOf(.202f, .230f, .205f, .140f, .120f, .080f))
        for (l in locks) { val a = p(l[0], l[1]); val b = p(l[2], l[3]); val c = p(l[4], l[5]); fun lock(d: Float) = Path().apply { moveTo(a.x + d, a.y + d); quadraticTo(b.x + d, b.y + d, c.x + d, c.y + d) }
            drawPath(lock(u * .009f), bright.copy(alpha = .55f), style = Stroke(u * .010f, cap = StrokeCap.Round)); drawPath(lock(0f), dark.copy(alpha = .78f), style = Stroke(u * .013f, cap = StrokeCap.Round)) }
        // The line of the jaw.
        val jaw = Path().apply { p(-.052f, .250f).let { moveTo(it.x, it.y) }; val q = p(-.005f, .300f); val e = p(-.030f, .375f); quadraticTo(q.x, q.y, e.x, e.y) }
        drawPath(jaw, dark.copy(alpha = .55f), style = Stroke(u * .012f, cap = StrokeCap.Round))
        val bridle = Path().apply { p(-.245f, .205f).let { moveTo(it.x, it.y) }; val q = p(-.210f, .222f); val e = p(-.178f, .212f); quadraticTo(q.x, q.y, e.x, e.y) }
        drawPath(bridle, dark.copy(alpha = .85f), style = Stroke(u * .012f, cap = StrokeCap.Round))
        drawCircle(dark.copy(alpha = .9f), u * .011f, p(-.230f, .262f))
    }
    // Eye: a small almond with a spark.
    val eye = p(-.092f, .435f); val almond = Path().apply { moveTo(eye.x - u * .030f, eye.y + u * .010f); quadraticTo(eye.x - u * .004f, eye.y - u * .030f, eye.x + u * .028f, eye.y - u * .002f); quadraticTo(eye.x, eye.y + u * .018f, eye.x - u * .030f, eye.y + u * .010f); close() }
    drawPath(almond, if (m === Turned.Ebony) Color(0xFFE9C98E) else Color(0xFF2A1710)); drawCircle(if (m === Turned.Ebony) Color(0xFF1A0E0A) else Color.White, u * .0075f, eye + Offset(-u * .004f, -u * .006f))
    val ear = Path().apply { p(-.048f, .548f).let { moveTo(it.x, it.y) }; p(-.030f, .606f).let { lineTo(it.x, it.y) }; p(-.016f, .556f).let { lineTo(it.x, it.y) } }
    drawPath(ear, m.at(.14f, 0f), style = Stroke(u * .012f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (m === Turned.Ebony) drawPath(head, Color(0xFFB79A86).copy(alpha = .30f), style = Stroke(u * .006f)) else drawPath(head, edge.copy(alpha = .45f), style = Stroke(u * .007f))
}

/** All twelve men, drawn once for squares of [cell] pixels. Index = square value from the engine (1..6 white, 9..14 black). */
internal class ChessSet(val cell: Float, density: Density) {
    private val u = cell; private val w = (cell * 1.08f).toInt() + 2; private val h = (cell * 1.30f).toInt() + 2
    private val men = arrayOfNulls<ImageBitmap>(15)
    init { for (k in 1..6) for (white in listOf(true, false)) men[k + if (white) 0 else 8] = boardPicture(w, h, density) { drawChessMan(k, white, Offset(size.width / 2, h - cell * .115f), cell * 1.05f) } }
    /** [at] is the middle of the square the man stands on, [k] its size. */
    fun DrawScope.man(p: Int, at: Offset, k: Float = 1f, alpha: Float = 1f, lift: Float = 0f) {
        val map = men.getOrNull(p) ?: return; val foot = at.y + u * .395f * k
        drawContact(Offset(at.x + u * (.05f + lift * .22f), foot - u * .035f + lift * u * .20f), u * (.36f + lift * .06f) * k, u * (.115f + lift * .05f) * k, (.62f - lift * .25f) * alpha)
        val ww = w * k; val hh = h * k; putPicture(map, Offset(at.x, foot + u * .115f * k - hh / 2 - lift * u * .22f), ww, hh, alpha)
    }
}
