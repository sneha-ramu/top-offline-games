package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.Sudoku
import com.topgames.ui.GuidePage
import com.topgames.ui.Look
import com.topgames.ui.drawFinger
import kotlin.math.PI
import kotlin.math.sin

// Mini Sudoku: six numbers, or six animals, on a board with ears. How it is played is in SudokuGame.kt.

private val Tones = listOf(Color(0xFFE8506A), Color(0xFFEE8A1D), Color(0xFF35A35B), Color(0xFF149FB0), Color(0xFF4A72E0), Color(0xFF9A52D6))
private val Cushions = listOf(Color(0xFFFFCDD8), Color(0xFFFFE0B0), Color(0xFFCDEBC9), Color(0xFFBFE6EE), Color(0xFFCBD8FA), Color(0xFFE5CFF7))
private val Animals = listOf("cat", "frog", "chick", "pig", "panda", "rabbit")
private enum class MiniMood { CALM, HAPPY, OOPS }

internal object MiniLook : SudokuLook(Sudoku.Six, 31, Sudoku.Grades.take(4), hasPictures = true) {
    override val sparks = Tones
    override val above = .115f
    override fun name(v: Int, pictures: Boolean) = if (pictures) "the ${Animals[v - 1]}" else "$v"
    override fun DrawScope.keyFace(ink: PuzzleInk, v: Int, at: Offset, px: Float, alpha: Float, pictures: Boolean) {
        if (pictures) animal(v, at, px * .52f, MiniMood.CALM, alpha) else with(ink) { word("$v", at, px, tone(v), FontWeight.Black, alpha) }
    }

    @Composable
    override fun Board(v: SudokuView) {
        val ink = rememberPuzzleInk(); val dark = Look.dark
        androidx.compose.runtime.key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { drawEars(size.width); drawCushions(size.width) } }) { } }
        val ring by animateOffsetAsState(v.picked?.let { Offset((it % 6).toFloat(), (it / 6).toFloat()) } ?: Offset(2.5f, 2.5f), spring(dampingRatio = .62f, stiffness = 800f)); val on by animateFloatAsState(if (v.picked != null) 1f else 0f, tween(140))
        Canvas(v.modifier) { drawTiles(v, ink, ring, on) }
    }
}

private fun tone(v: Int) = Tones[v - 1].let { if (Look.dark) lerp(it, Color.White, .22f) else it }

private fun DrawScope.drawEars(w: Float) {
    val coat = if (Look.dark) Color(0xFF6A4E96) else Color(0xFFFFDDB0); val low = if (Look.dark) Color(0xFF412B66) else Color(0xFFD59F6C); val pink = if (Look.dark) Color(0xFFC27BB0) else Color(0xFFFFB0C0); val t = w * .031f
    for (side in listOf(-1f, 1f)) {
        val c = Offset(w / 2 + side * w * .36f, -t * .4f)
        fun ear(k: Float, dy: Float) = Path().apply { moveTo(c.x - w * .105f * k, c.y + w * .05f + dy); quadraticTo(c.x - w * .085f * k + side * w * .02f, c.y - w * .06f * k + dy, c.x + side * w * .035f, c.y - w * .115f * k + dy); quadraticTo(c.x + w * .085f * k + side * w * .02f, c.y - w * .06f * k + dy, c.x + w * .105f * k, c.y + w * .05f + dy); close() }
        drawPath(ear(1f, w * .008f), low); drawPath(ear(1f, 0f), coat); drawPath(ear(.58f, w * .006f), pink)
    }
    val r = CornerRadius(w * .10f); for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .06f), Offset(-t + i * t * .05f, -t + i * t * .18f), Size(w + 2 * t, w + 2 * t), r)
    drawRoundRect(low, Offset(-t, -t + t * .28f), Size(w + 2 * t, w + 2 * t), r); drawRoundRect(Brush.verticalGradient(listOf(lerp(coat, Color.White, if (Look.dark) .12f else .42f), coat), -t, w), Offset(-t, -t), Size(w + 2 * t, w + 2 * t), r)
}

private fun DrawScope.drawCushions(w: Float) {
    val u = w / 6f
    for (b in 0 until 6) {
        val o = Offset(b % 2 * 3 * u + u * .04f, b / 2 * 2 * u + u * .04f); val area = Size(3 * u - u * .08f, 2 * u - u * .08f); val c = if (Look.dark) lerp(Tones[b], Color(0xFF2A1B4A), .58f) else Cushions[b]; val r = CornerRadius(u * .26f)
        drawRoundRect(lerp(c, Color.Black, .16f), o, area, r); drawRoundRect(c, o + Offset(0f, u * .035f), Size(area.width, area.height - u * .035f), r)
    }
}

/** A plump tile: coloured with a white face when it was there from the start, pale with a coloured face when the player wrote it. */
private fun DrawScope.tile(at: Offset, u: Float, fill: Color, lift: Float = 0f, alpha: Float = 1f) {
    val g = u * .085f; val w = u - 2 * g; val r = CornerRadius(w * .28f); val o = at + Offset(g, g - lift); val foot = w * .075f
    drawRoundRect(Color.Black.copy(alpha = .13f), at + Offset(g, g + foot * .9f), Size(w, w), r, alpha = alpha)
    drawRoundRect(lerp(fill, Color.Black, .22f), o, Size(w, w), r, alpha = alpha); drawRoundRect(Brush.verticalGradient(listOf(lerp(fill, Color.White, .22f), fill), o.y, o.y + w), o, Size(w, w - foot), r, alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = if (Look.dark) .22f else .55f), o + Offset(w * .16f, w * .08f), Size(w * .38f, w * .07f), CornerRadius(w * .04f), alpha = alpha)
}

private fun DrawScope.drawTiles(v: SudokuView, ink: PuzzleInk, ring: Offset, on: Float) = with(ink) {
    val s = v.s; val u = size.width / 6f; val h = v.hint; val blank = if (Look.dark) Color(0xFF3B2C5C) else Color(0xFFFFFDF8); val near = if (Look.dark) Color(0xFF544180) else Color(0xFFFFF0BE); val come = v.deal()
    fun at(i: Int) = Offset(i % 6 * u, i / 6 * u)
    for (i in s.cells.indices) {
        val value = Sudoku.value(s.cells[i]); val notes = Sudoku.notes(s.cells[i]); val fixed = Sudoku.fixed(s, i); val bad = i in v.wrong; val lift = v.lift(i)
        val k = (come * 1.8f - (i / 6 + i % 6) * .08f).coerceIn(0f, 1f).let { it * (2 - it) }; if (k < .02f) continue
        val shakeX = v.shake(i).let { if (it > 0f) sin(it * 22f) * it * u * .09f else 0f }; val o = at(i) + Offset(shakeX, 0f); val c = o + Offset(u / 2, u / 2 - lift * u * .20f); val same = value != 0 && value == v.shown && h == null
        var base = if (fixed) (if (v.pictures) lerp(Tones[value - 1], if (Look.dark) Color(0xFF3B2C5C) else Color.White, if (Look.dark) .45f else .55f) else Tones[value - 1]) else blank
        if (h != null) { if (i in h.because) base = lerp(base, Paper.proof, if (fixed) .0f else .9f); if (i in h.at) base = lerp(base, if (h.wrong) Paper.wrongFill else Paper.answer, v.glow()) }
        else if (!fixed && v.picked != null && v.picked != i && i in Sudoku.Six.peers[v.picked]) base = near
        if (bad) base = Paper.wrongFill
        scale(.6f + .4f * k, .6f + .4f * k, o + Offset(u / 2, u / 2)) {
            tile(o, u, base, lift * u * .20f, k)
            if (h != null && i in h.because) drawRoundRect(Color(0xFF2FA36B), o + Offset(u * .06f, u * .06f), Size(u * .88f, u * .88f), CornerRadius(u * .26f), style = Stroke(u * .05f), alpha = v.glow())
            if (same && i != v.picked) drawRoundRect(if (Look.dark) Color.White else Color(0xFF6A3B7A), o + Offset(u * .055f, u * .055f), Size(u * .89f, u * .89f), CornerRadius(u * .27f), style = Stroke(u * .05f), alpha = .8f)
            if (value != 0) {
                val grow = v.pop(i) * (1f + lift * .12f)
                if (v.pictures) animal(value, c, u * .345f * grow, if (bad) MiniMood.OOPS else if (lift > 0f || i in v.happy) MiniMood.HAPPY else MiniMood.CALM, k) else { if (fixed) word("$value", c + Offset(0f, u * .025f), u * .56f * grow, Color.Black.copy(alpha = .22f), FontWeight.Black, k); word("$value", c, u * .56f * grow, if (fixed) Color.White else if (bad) Paper.wrong else tone(value), FontWeight.Black, k) }
                if (bad) { val q = u * .10f; val x = o + Offset(u * .80f, u * .20f); drawCircle(Paper.wrong, u * .13f, x); drawLine(Color.White, x - Offset(q / 2, q / 2), x + Offset(q / 2, q / 2), u * .035f, StrokeCap.Round); drawLine(Color.White, x + Offset(q / 2, -q / 2), x + Offset(-q / 2, q / 2), u * .035f, StrokeCap.Round) }
            } else if (notes != 0) for (d in 1..6) if (notes and (1 shl (d - 1)) != 0) {
                val p = o + Offset(((d - 1) % 3 - 1) * u * .24f + u / 2, ((d - 1) / 3 - .5f) * u * .30f + u * .48f); val gone = h?.strike?.get(i)?.let { it and (1 shl (d - 1)) != 0 } == true
                if (gone) drawCircle(Paper.wrongFill, u * .13f, p); if (v.pictures) animal(d, p, u * .105f, MiniMood.CALM, k) else word("$d", p, u * .235f, tone(d), FontWeight.Black, k)
            } else if (h != null && h.put != 0 && i in h.at) { if (v.pictures) animal(h.put, c, u * .34f, MiniMood.CALM, v.glow() * .6f) else word("${h.put}", c, u * .56f, tone(h.put), FontWeight.Black, v.glow() * .6f) }
        }
    }
    if (on > .01f && h == null) { val o = ring * u; drawRoundRect(Color(0xFFFFB22E), o + Offset(u * .045f, u * .045f), Size(u * .91f, u * .91f), CornerRadius(u * .28f), style = Stroke(u * .085f), alpha = on); drawRoundRect(Color.White, o + Offset(u * .045f, u * .045f), Size(u * .91f, u * .91f), CornerRadius(u * .28f), style = Stroke(u * .025f), alpha = on) }
}

// ==================== THE ANIMALS ====================

/** 1 cat, 2 frog, 3 chick, 4 pig, 5 panda, 6 rabbit: told apart by their outline as well as by colour. [r] is about half the head's width. */
private fun DrawScope.animal(kind: Int, c: Offset, r: Float, mood: MiniMood, alpha: Float = 1f) {
    val dark = Color(0xFF3B2438)
    fun ball(x: Float, y: Float, s: Float, col: Color) = drawCircle(col, r * s, c + Offset(x * r, y * r), alpha = alpha)
    fun oval(x: Float, y: Float, w: Float, h: Float, col: Color, turn: Float = 0f) = rotate(turn, c + Offset(x * r, y * r)) { drawOval(col, c + Offset((x - w) * r, (y - h) * r), Size(2 * w * r, 2 * h * r), alpha = alpha) }
    fun head(w: Float, h: Float, y: Float, light: Color, low: Color) { oval(0f, y + .06f, w, h, lerp(low, Color.Black, .12f)); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(light, low), c + Offset(-.3f * r, (y - .45f) * r), r * 1.9f), c + Offset(-w * r, (y - h) * r), Size(2 * w * r, 2 * h * r), alpha = alpha) }
    fun eyes(dx: Float, y: Float, s: Float = .13f, ink: Color = dark) = when (mood) {
        MiniMood.CALM -> for (q in listOf(-1f, 1f)) { oval(q * dx, y, s * .86f, s, ink); ball(q * dx - s * .25f, y - s * .35f, s * .34f, Color.White) }
        MiniMood.HAPPY -> for (q in listOf(-1f, 1f)) drawArc(ink, 200f, 140f, false, c + Offset((q * dx - s * 1.15f) * r, (y - s * .7f) * r), Size(s * 2.3f * r, s * 2f * r), style = Stroke(r * .085f, cap = StrokeCap.Round), alpha = alpha)
        MiniMood.OOPS -> for (q in listOf(-1f, 1f)) { ball(q * dx, y, s * 1.35f, Color.White); ball(q * dx, y, s * .75f, ink) }
    }
    fun mouth(y: Float, w: Float = .16f) = if (mood == MiniMood.OOPS) oval(0f, y + .06f, .08f, .10f, dark) else drawArc(dark, 20f, 140f, false, c + Offset(-w * r, (y - w) * r), Size(2 * w * r, 2 * w * r), style = Stroke(r * .07f, cap = StrokeCap.Round), alpha = alpha)
    fun blush(dx: Float, y: Float) { oval(-dx, y, .15f, .10f, Color(0xFFFF8FA6).copy(alpha = .65f)); oval(dx, y, .15f, .10f, Color(0xFFFF8FA6).copy(alpha = .65f)) }
    when (kind) {
        1 -> {
            for (q in listOf(-1f, 1f)) { fun ear(k: Float) = Path().apply { moveTo(c.x + q * r * (.62f - .34f * k), c.y - r * .62f); lineTo(c.x + q * r * .72f, c.y - r * (.62f + .50f * k)); lineTo(c.x + q * r * (.62f + .28f * k), c.y - r * .28f); close() }
                drawPath(ear(1f), Color(0xFFF09438), alpha = alpha); drawPath(ear(1f), Color(0xFFF09438), style = Stroke(r * .12f, join = androidx.compose.ui.graphics.StrokeJoin.Round), alpha = alpha); drawPath(ear(.5f), Color(0xFFFFB9C2), alpha = alpha) }
            head(1f, .84f, .10f, Color(0xFFFFC46B), Color(0xFFF59A3C)); for (x in listOf(-.22f, 0f, .22f)) drawLine(Color(0xFFD9701F), c + Offset(x * r, -.70f * r), c + Offset(x * .8f * r, -.46f * r), r * .09f, StrokeCap.Round, alpha = alpha)
            oval(0f, .42f, .40f, .28f, Color(0xFFFFEBCF)); eyes(.42f, .06f); oval(0f, .28f, .10f, .07f, Color(0xFFE8607A)); mouth(.40f, .13f); blush(.68f, .36f)
            for (q in listOf(-1f, 1f)) for (y in listOf(.30f, .44f)) drawLine(Color.White.copy(alpha = .9f), c + Offset(q * .55f * r, y * r), c + Offset(q * 1.06f * r, (y + (y - .36f) * 1.2f) * r), r * .045f, StrokeCap.Round, alpha = alpha)
        }
        2 -> {
            for (q in listOf(-1f, 1f)) { ball(q * .52f, -.50f, .40f, Color(0xFF4FAF4A)); ball(q * .52f, -.53f, .36f, Color(0xFF83D36A)) }
            head(1.04f, .76f, .16f, Color(0xFFA5E584), Color(0xFF5FBF55)); oval(0f, .48f, .70f, .36f, Color(0xFFDDF6BE).copy(alpha = .9f))
            for (q in listOf(-1f, 1f)) if (mood != MiniMood.HAPPY) { ball(q * .52f, -.50f, .25f, Color.White); ball(q * .52f, -.48f, if (mood == MiniMood.OOPS) .10f else .15f, dark); ball(q * .52f - .05f, -.54f, .05f, Color.White) } else drawArc(dark, 200f, 140f, false, c + Offset((q * .52f - .18f) * r, -.60f * r), Size(.36f * r, .30f * r), style = Stroke(r * .085f, cap = StrokeCap.Round), alpha = alpha)
            if (mood == MiniMood.OOPS) oval(0f, .42f, .12f, .14f, dark) else drawArc(dark, 15f, 150f, false, c + Offset(-.46f * r, -.06f * r), Size(.92f * r, .62f * r), style = Stroke(r * .075f, cap = StrokeCap.Round), alpha = alpha); blush(.76f, .20f)
        }
        3 -> {
            for ((x, t) in listOf(-.14f to -24f, .02f to 4f, .18f to 30f)) oval(x, -.92f, .085f, .22f, Color(0xFFF2A91E), t)
            head(.96f, .90f, .06f, Color(0xFFFFEE96), Color(0xFFFFCB3A)); for (q in listOf(-1f, 1f)) oval(q * .94f, .30f, .15f, .30f, Color(0xFFF5B526), q * -24f)
            eyes(.38f, -.06f, .14f); val b = Path().apply { moveTo(c.x - .23f * r, c.y + .18f * r); quadraticTo(c.x, c.y - .02f * r, c.x + .23f * r, c.y + .18f * r); quadraticTo(c.x, c.y + (if (mood == MiniMood.CALM) .46f else .60f) * r, c.x - .23f * r, c.y + .18f * r); close() }
            drawPath(b, Color(0xFFF27C2B), alpha = alpha); drawLine(Color(0xFFB9501A), c + Offset(-.20f * r, .19f * r), c + Offset(.20f * r, .19f * r), r * .045f, StrokeCap.Round, alpha = alpha); blush(.62f, .22f)
        }
        4 -> {
            for (q in listOf(-1f, 1f)) { oval(q * .70f, -.60f, .27f, .36f, Color(0xFFEF86A4), q * 34f); oval(q * .68f, -.56f, .15f, .22f, Color(0xFFD9607F), q * 34f) }
            head(1f, .86f, .08f, Color(0xFFFFCBD8), Color(0xFFF79DB6)); eyes(.46f, -.08f); oval(0f, .30f, .36f, .25f, Color(0xFFE97C9B)); oval(0f, .28f, .34f, .22f, Color(0xFFFFAFC4)); for (q in listOf(-1f, 1f)) oval(q * .13f, .28f, .06f, .09f, Color(0xFFB64E6E)); mouth(.58f, .13f); blush(.72f, .24f)
        }
        5 -> {
            for (q in listOf(-1f, 1f)) ball(q * .68f, -.62f, .33f, Color(0xFF3A3444)); head(1f, .88f, .08f, Color.White, Color(0xFFE6E2EC))
            for (q in listOf(-1f, 1f)) oval(q * .42f, .02f, .24f, .30f, Color(0xFF3A3444), q * 24f)
            when (mood) { MiniMood.HAPPY -> for (q in listOf(-1f, 1f)) drawArc(Color.White, 200f, 140f, false, c + Offset((q * .40f - .14f) * r, -.08f * r), Size(.28f * r, .26f * r), style = Stroke(r * .075f, cap = StrokeCap.Round), alpha = alpha); else -> for (q in listOf(-1f, 1f)) { ball(q * .40f, .02f, if (mood == MiniMood.OOPS) .16f else .12f, Color.White); ball(q * .40f, .03f, .075f, dark) } }
            oval(0f, .32f, .13f, .09f, Color(0xFF3A3444)); mouth(.46f, .13f); blush(.70f, .38f)
        }
        else -> {
            for (q in listOf(-1f, 1f)) { oval(q * .36f, -.86f, .22f, .52f, Color(0xFFBFB4DA), q * 9f); oval(q * .36f, -.84f, .19f, .48f, Color(0xFFF1ECFB), q * 9f); oval(q * .36f, -.80f, .095f, .34f, Color(0xFFFFB3C6), q * 9f) }
            head(.92f, .78f, .20f, Color.White, Color(0xFFD9CFF0)); eyes(.38f, .12f); oval(0f, .34f, .09f, .065f, Color(0xFFF0708E)); mouth(.46f, .12f); blush(.62f, .38f)
            drawRoundRect(Color.White, c + Offset(-.085f * r, .56f * r), Size(.17f * r, .15f * r), CornerRadius(.04f * r), alpha = alpha)
        }
    }
}

@Composable
internal fun SudokuMiniGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = SudokuPlay(game, state, store, MiniLook)

// ==================== COVER AND GUIDE ====================

internal val SudokuMiniCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = minOf(size.width * .80f, size.height * .72f); val o = Offset((size.width - w) / 2, (size.height - w) / 2 + w * .08f); val u = w / 2f
    translate(o.x, o.y) {
        drawEars(w)
        for (i in 0..3) { val c = if (Look.dark) lerp(Tones[listOf(0, 4, 2, 1)[i]], Color(0xFF2A1B4A), .55f) else Cushions[listOf(0, 4, 2, 1)[i]]; drawRoundRect(c, Offset(i % 2 * u + u * .04f, i / 2 * u + u * .04f), Size(u * .92f, u * .92f), CornerRadius(u * .22f)) }
        fun mid(i: Int) = Offset((i % 2 + .5f) * u, (i / 2 + .5f) * u)
        tile(Offset(u * .06f, u * .06f), u * .88f, Tones[4]); with(ink) { word("5", mid(0), u * .50f, Color.White, FontWeight.Black) }
        val pale = if (Look.dark) Color(0xFF3B2C5C) else Color(0xFFFFFDF8)
        tile(Offset(u * 1.06f, u * .06f), u * .88f, pale); animal(1, mid(1), u * .28f, MiniMood.HAPPY); tile(Offset(u * .06f, u * 1.06f), u * .88f, pale); animal(2, mid(2), u * .28f, MiniMood.CALM); tile(Offset(u * 1.06f, u * 1.06f), u * .88f, Tones[0]); with(ink) { word("1", mid(3), u * .50f, Color.White, FontWeight.Black) }
    }
}

private fun DrawScope.guideTray(cols: Int, rows: Int, draw: DrawScope.(u: Float) -> Unit) {
    val u = minOf(size.width * .82f / cols, size.height * .54f / rows); val o = Offset((size.width - u * cols) / 2, size.height * .10f); val p = u * .14f
    translate(o.x, o.y) { drawRoundRect(Color.Black.copy(alpha = .14f), Offset(-p, -p * .6f), Size(u * cols + 2 * p, u * rows + 2 * p), CornerRadius(u * .34f)); drawRoundRect(if (Look.dark) Color(0xFF6A4E96) else Color(0xFFFFDDB0), Offset(-p, -p), Size(u * cols + 2 * p, u * rows + 2 * p), CornerRadius(u * .34f)); draw(u) }
}
private fun DrawScope.guideTile(ink: PuzzleInk, u: Float, c: Int, r: Int, v: Int, fixed: Boolean = true, k: Float = 1f, lift: Float = 0f, near: Float = 0f) {
    val o = Offset(c * u, r * u); val pale = if (Look.dark) Color(0xFF3B2C5C) else Color(0xFFFFFDF8); tile(o, u, if (v != 0 && fixed) Tones[v - 1] else lerp(pale, Color(0xFFFFE08A), near), lift * u * .2f); if (v != 0) with(ink) { word("$v", o + Offset(u / 2, u / 2 - lift * u * .2f), u * .56f * k, if (fixed) Color.White else tone(v), FontWeight.Black) }
}

internal val SudokuMiniGuide = listOf(
    GuidePage("Only six numbers", "Each row, each column and each coloured box holds 1 to 6, each one time.", 4.2f) { t, m ->
        val ink = PuzzleInk(m); val g = listOf(1, 2, 3, 4, 5, 6, 4, 5, 6, 1, 2, 3); val box = t > 2.1f; val q = t % 2.1f
        guideTray(6, 2) { u ->
            for (b in 0..1) drawRoundRect(if (Look.dark) lerp(Tones[b * 3], Color(0xFF2A1B4A), .55f) else Cushions[b * 3], Offset(b * 3 * u + u * .03f, u * .03f), Size(u * 2.94f, u * 1.94f), CornerRadius(u * .26f))
            g.forEachIndexed { i, v -> val c = i % 6; val r = i / 6; val on = if (box) c < 3 else r == 0; val n = if (box) r * 3 + c else c; guideTile(ink, u, c, r, v, lift = if (on) sin(smooth(q, .3f + n * .16f, .8f + n * .16f) * PI.toFloat()) else 0f) }
        }
        for (v in 1..6) { val k = smooth(q, .3f + (v - 1) * .16f, .6f + (v - 1) * .16f); val u = size.width * .10f; val c = Offset(size.width / 2 + (v - 3.5f) * u * 1.15f, size.height * .82f); drawCircle(Look.Cream, u * .48f, c); with(ink) { word("$v", c, u * .56f, tone(v), FontWeight.Black, .3f + .7f * k) } }
    },
    GuidePage("Find what is missing", "Tap an empty tile, then the number that fits. Or hold a number to keep it in hand.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val put = t > 2f; var u0 = 0f
        guideTray(6, 1) { u -> u0 = u; drawRoundRect(if (Look.dark) lerp(Tones[2], Color(0xFF2A1B4A), .55f) else Cushions[2], Offset(u * .03f, u * .03f), Size(u * 5.94f, u * .94f), CornerRadius(u * .26f)); listOf(3, 6, 1, 0, 2, 5).forEachIndexed { i, v -> if (v != 0) guideTile(ink, u, i, 0, v) else guideTile(ink, u, i, 0, if (put) 4 else 0, false, 1f + .4f * sin(smooth(t, 2f, 2.4f) * PI.toFloat()), near = smooth(t, .8f, 1f) * (if (put) 0f else 1f)) } }
        val u = u0; val a = Offset((size.width - u * 6) / 2 + u * 3.5f, size.height * .10f + u * .5f); val y = size.height * .72f; val s = size.width * .125f
        for (v in 1..6) { val c = Offset(size.width / 2 + (v - 3.5f) * s * 1.15f, y); val on = v == 4 && t in 1.8f..2.3f; drawRoundRect(Color.Black.copy(alpha = .15f), c - Offset(s * .5f, s * .42f), Size(s, s * 1.1f), CornerRadius(s * .28f)); drawRoundRect(if (on) Look.Honey else Look.Cream, c - Offset(s * .5f, s * .5f), Size(s, s * 1.1f), CornerRadius(s * .28f)); with(ink) { word("$v", c, s * .62f, tone(v), FontWeight.Black) } }
        val key = Offset(size.width / 2 + .5f * s * 1.15f, y); val from = Offset(size.width * .9f, size.height * .5f); val c = if (t < .9f) from + (a - from) * smooth(t, .2f, .8f) else a + (key - a) * smooth(t, 1.1f, 1.8f)
        drawFinger(c + Offset(s * .15f, s * .25f), s, 1f - smooth(t, 2.5f, 3f), pressed = t in .75f..1.05f || t in 1.8f..2.2f)
    },
    GuidePage("Play with animals", "Open the options at the top and switch on Pictures. The rules stay the same.", 4f) { t, _ ->
        val r = minOf(size.width * .115f, size.height * .15f)
        for (v in 1..6) { val c = Offset(size.width * (.22f + .28f * ((v - 1) % 3)), size.height * (if (v <= 3) .31f else .75f)); val hop = sin(smooth(t, .3f + v * .4f, .8f + v * .4f) * PI.toFloat()); drawOval(Color.Black.copy(alpha = .13f), c + Offset(-r * (.9f - hop * .2f), r * .92f), Size(r * (1.8f - hop * .4f), r * .28f)); animal(v, c - Offset(0f, hop * r * .5f), r, if (hop > .05f) MiniMood.HAPPY else MiniMood.CALM) }
    }
)
