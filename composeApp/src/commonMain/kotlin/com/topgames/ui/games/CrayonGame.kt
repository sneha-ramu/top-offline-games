package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Canvas as CrayonCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== PATHS AND LAYERS ====================

private fun crayonColour(i: Int) = Color(CrayonBook.Colours[i.coerceIn(0, CrayonBook.Colours.lastIndex)])
private val CrayonInk = Color(0xFF2E2340)
private val CrayonPaper = Color(0xFFFFFDF6)

private fun crayonPath(pts: FloatArray, closed: Boolean = true) = Path().apply { for (i in 0 until pts.size / 2) { if (i == 0) moveTo(pts[0], pts[1]) else lineTo(pts[2 * i], pts[2 * i + 1]) }; if (closed) close() }

/** Each page's parts as paths on the 100 × 100 sheet, and the part of each that can be seen (nothing in front of it). Made once. */
private class CrayonShapes(page: CrayonPage) {
    val raw = page.regions.map { crayonPath(it.pts) }
    val own = page.regions.mapIndexed { i, r -> if (r.within >= 0) Path().also { p -> p.op(raw[i], raw[r.within], PathOperation.Intersect) } else raw[i] }
    val seen: List<Path> = own.indices.map { i -> var p = own[i]; for (j in i + 1 until own.size) p = Path().also { q -> q.op(p, own[j], PathOperation.Difference) }; p }
    val bounds: List<Rect> = seen.map { it.getBounds() }
    val inks = page.inks.map { crayonPath(it) }; val whites = page.whites.map { crayonPath(it) }
    val lines = page.lines.map { (pts, closed) -> crayonPath(pts, closed) }
}
private val CrayonShapeCache = HashMap<Int, CrayonShapes>()
private fun crayonShapes(page: Int) = CrayonShapeCache.getOrPut(page) { CrayonShapes(CrayonBook.Pages[page]) }

/** A little square of paper tooth: the crayon skips over these specks, so lines look like real wax. */
private val CrayonGrain: ImageBitmap by lazy {
    ImageBitmap(96, 96).also { img -> CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, CrayonCanvas(img), Size(96f, 96f)) {
        val r = Random(21); repeat(900) { drawCircle(Color.White.copy(alpha = .25f + .75f * r.nextFloat()), .5f + r.nextFloat() * .9f, Offset(r.nextFloat() * 96f, r.nextFloat() * 96f)) } } }
}

private fun crayonBitmap(w: Int, h: Int, paint: DrawScope.() -> Unit) = ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1)).also { CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, CrayonCanvas(it), Size(w.toFloat(), h.toFloat()), paint) }

/** Paint in one part: the colour, a soft light from the upper left and a deeper edge, like poster paint. */
private fun DrawScope.crayonPaint(sh: CrayonShapes, i: Int, c: Color) {
    val b = sh.bounds[i]; val p = sh.seen[i]
    drawPath(p, c)
    clipPath(p) {
        val r = max(b.width, b.height).coerceAtLeast(2f)
        drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), Offset(b.left + b.width * .3f, b.top + b.height * .25f), r * .75f), b.topLeft, b.size)
        drawPath(p, lerp(c, Color(0xFF2A1A3A), .22f).copy(alpha = .35f), style = Stroke(2.2f))
    }
}

/** One crayon line in pixels: the wax, a little lighter sheen, then specks of paper showing through (only in a layer of its own). */
private fun DrawScope.crayonLine(pts: List<Offset>, c: Color, w: Float, grain: Boolean) {
    if (pts.isEmpty()) return
    if (pts.size == 1) { drawCircle(c.copy(alpha = .94f), w / 2, pts[0]); return }
    val p = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) { val a = pts[i - 1]; val b = pts[i]; quadraticTo(a.x, a.y, (a.x + b.x) / 2, (a.y + b.y) / 2) }; lineTo(pts.last().x, pts.last().y) }
    drawPath(p, c.copy(alpha = .94f), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, lerp(c, Color.White, .35f).copy(alpha = .28f), style = Stroke(w * .35f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val tooth = ShaderBrush(ImageShader(CrayonGrain, TileMode.Repeated, TileMode.Repeated))
    if (grain) drawPath(p, tooth, alpha = .55f, style = Stroke(w * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.DstOut)
    else drawPath(p, tooth, alpha = .35f, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round), colorFilter = ColorFilter.tint(CrayonPaper))
}

/** Draws [paint] on the page (0..100) scaled to [unit] pixels a unit, then lets [pixels] draw in plain pixels inside the same clip. */
private inline fun DrawScope.crayonInPart(sh: CrayonShapes, i: Int, unit: Float, crossinline pixels: DrawScope.() -> Unit) {
    withTransform({ scale(unit, unit, Offset.Zero); clipPath(sh.seen[i]) }) { scale(1f / unit, 1f / unit, Offset.Zero) { pixels() } }
}

private fun DrawScope.crayonMarks(sh: CrayonShapes, marks: List<CrayonMark>, unit: Float, grain: Boolean) {
    for (m in marks) { if (m.region !in sh.seen.indices) continue
        crayonInPart(sh, m.region, unit) { crayonLine(m.pts.map { Offset(CrayonBook.ux(it) * unit, CrayonBook.uy(it) * unit) }, crayonColour(m.colour), CrayonBook.CRAYON * unit, grain) } }
}

private fun DrawScope.crayonOutlines(sh: CrayonShapes, unit: Float) {
    scale(unit, unit, Offset.Zero) {
        val w = 1.25f
        for (p in sh.seen) drawPath(p, CrayonInk, style = Stroke(w, join = StrokeJoin.Round))
        for (p in sh.lines) drawPath(p, CrayonInk, style = Stroke(w * .9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (p in sh.inks) drawPath(p, CrayonInk)
        for (p in sh.whites) drawPath(p, Color.White)
    }
}

/** A whole picture in the current area, for the gallery, the cover and the guide. */
internal fun DrawScope.drawCrayonPicture(pic: CrayonPicture) {
    if (pic.page !in CrayonBook.Pages.indices) return
    val sh = crayonShapes(pic.page); val side = min(size.width, size.height); val unit = side / 100f
    translate((size.width - side) / 2, (size.height - side) / 2) {
        clipRect(0f, 0f, side, side) {
            drawRect(CrayonPaper, Offset.Zero, Size(side, side))
            scale(unit, unit, Offset.Zero) { for ((i, f) in pic.fills.withIndex()) if (f >= 0 && i in sh.seen.indices) crayonPaint(sh, i, crayonColour(f)) }
            crayonMarks(sh, pic.marks, unit, false)
            crayonOutlines(sh, unit)
            for (s in pic.stickers) drawCrayonSticker(s.kind, Offset(s.x / 10f * unit, s.y / 10f * unit), 6.5f * unit, s.turn.toFloat())
        }
    }
}

// ==================== STICKERS ====================

/** A die-cut sticker: a white border all round, a soft shadow and a glossy face. */
internal fun DrawScope.drawCrayonSticker(kind: Int, c: Offset, r: Float, turn: Float = 0f, pop: Float = 1f) {
    if (pop <= .01f) return
    scale(pop, pop, c) { rotate(turn, c) {
        translate(r * .06f, r * .12f) { crayonStickerArt(kind, c, r, r * .2f, Color.Black.copy(alpha = .22f)) }
        crayonStickerArt(kind, c, r, r * .16f, Color.White)
        crayonStickerArt(kind, c, r, 0f, null)
        drawOval(Color.White.copy(alpha = .45f), c + Offset(-r * .55f, -r * .62f), Size(r * .42f, r * .22f))
    } }
}

/** The art of each sticker. With [solid] set, every piece is drawn [grow] bigger in that one colour (the border or the shadow). */
private fun DrawScope.crayonStickerArt(kind: Int, c: Offset, r: Float, grow: Float, solid: Color?) {
    fun disc(at: Offset, rad: Float, col: Color) { if (solid != null) drawCircle(solid, rad + grow, at) else drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .35f), col, lerp(col, Color.Black, .15f)), at - Offset(rad * .35f, rad * .4f), rad * 1.4f), rad, at) }
    fun shape(p: Path, col: Color, light: Offset = c, reach: Float = r * 1.4f) {
        if (solid != null) { drawPath(p, solid); if (grow > 0f) drawPath(p, solid, style = Stroke(grow * 2, join = StrokeJoin.Round)) }
        else drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .35f), col, lerp(col, Color.Black, .15f)), light - Offset(reach * .25f, reach * .3f), reach))
    }
    fun ink(p: Path, col: Color) { if (solid == null) drawPath(p, col) }
    when (kind) {
        0 -> shape(crayonPath(CrayonBook.star(c.x, c.y, r).let { a -> FloatArray(a.size) { a[it] } }), Color(0xFFFFC93C))
        1 -> shape(Path().apply { moveTo(c.x, c.y + r * .85f); cubicTo(c.x - r * 1.3f, c.y - r * .1f, c.x - r * .7f, c.y - r * 1.1f, c.x, c.y - r * .45f); cubicTo(c.x + r * .7f, c.y - r * 1.1f, c.x + r * 1.3f, c.y - r * .1f, c.x, c.y + r * .85f); close() }, Color(0xFFFF4D6D))
        2 -> { for (k in 0 until 5) { val a = (k * 72f - 90f) * PI.toFloat() / 180f; disc(c + Offset(cos(a) * r * .52f, sin(a) * r * .52f), r * .42f, Color(0xFFFF7EC4)) }; disc(c, r * .34f, Color(0xFFFFD93D)) }
        3 -> { for (k in 0 until 10) { val a = k * 36f * PI.toFloat() / 180f; disc(c + Offset(cos(a) * r * .78f, sin(a) * r * .78f), r * .17f, Color(0xFFFFB23D)) }; disc(c, r * .62f, Color(0xFFFFD93D))
            if (solid == null) { drawCircle(CrayonInk, r * .07f, c + Offset(-r * .2f, -r * .1f)); drawCircle(CrayonInk, r * .07f, c + Offset(r * .2f, -r * .1f)); drawArc(CrayonInk, 20f, 140f, false, c + Offset(-r * .25f, -r * .12f), Size(r * .5f, r * .4f), style = Stroke(r * .07f, cap = StrokeCap.Round)) } }
        4 -> { val cols = listOf(Color(0xFFFF4D5E), Color(0xFFFFB23D), Color(0xFFFFE14D), Color(0xFF5CCB6A), Color(0xFF4FA8F0))
            for ((k, col) in cols.withIndex()) { val rr = r * (.95f - k * .14f); val st = r * .15f
                if (solid != null) drawArc(solid, 180f, 180f, false, c + Offset(-rr, -rr + r * .3f), Size(rr * 2, rr * 2), style = Stroke(st + grow * 2, cap = StrokeCap.Round))
                else drawArc(col, 180f, 180f, false, c + Offset(-rr, -rr + r * .3f), Size(rr * 2, rr * 2), style = Stroke(st, cap = StrokeCap.Butt)) }
            for (s in listOf(-1, 1)) { disc(c + Offset(s * r * .8f, r * .35f), r * .2f, Color.White); disc(c + Offset(s * r * .62f, r * .42f), r * .17f, Color.White) } }
        5 -> { if (solid == null) drawLine(CrayonInk, c + Offset(0f, r * .55f), c + Offset(r * .1f, r * 1.1f), r * .05f) else drawLine(solid, c + Offset(0f, r * .55f), c + Offset(r * .1f, r * 1.1f), r * .05f + grow * 2)
            shape(crayonPath(CrayonBook.oval(c.x, c.y - r * .1f, r * .62f, r * .72f, 36)), Color(0xFF8E5CE6)); shape(crayonPath(floatArrayOf(c.x - r * .12f, c.y + r * .72f, c.x + r * .12f, c.y + r * .72f, c.x, c.y + r * .58f)), Color(0xFF8E5CE6)) }
        6 -> { disc(c + Offset(0f, -r * .62f), r * .32f, Color(0xFF3A3340)); disc(c, r * .78f, Color(0xFFFF3B4E))
            if (solid == null) { drawLine(CrayonInk, c + Offset(0f, -r * .75f), c + Offset(0f, r * .78f), r * .07f); for ((x, y) in listOf(-.4f to -.25f, .4f to -.25f, -.35f to .3f, .35f to .3f, 0f to .55f)) drawCircle(CrayonInk, r * .12f, c + Offset(x * r, y * r))
                drawCircle(Color.White, r * .07f, c + Offset(-r * .12f, -r * .68f)); drawCircle(Color.White, r * .07f, c + Offset(r * .12f, -r * .68f)) } }
        7 -> { shape(crayonPath(CrayonBook.rp(.12f, c.x - r * .9f, c.y + r * .55f, c.x - r * .95f, c.y - r * .5f, c.x - r * .45f, c.y - r * .05f, c.x, c.y - r * .75f, c.x + r * .45f, c.y - r * .05f, c.x + r * .95f, c.y - r * .5f, c.x + r * .9f, c.y + r * .55f)), Color(0xFFFFC93C))
            disc(c + Offset(0f, r * .22f), r * .16f, Color(0xFFFF4D6D)); disc(c + Offset(-r * .5f, r * .25f), r * .11f, Color(0xFF3FB8F0)); disc(c + Offset(r * .5f, r * .25f), r * .11f, Color(0xFF5CCB6A)) }
        8 -> shape(Path().also { it.op(crayonPath(CrayonBook.oval(c.x, c.y, r * .85f, r * .85f, 48)), crayonPath(CrayonBook.oval(c.x + r * .42f, c.y - r * .25f, r * .7f, r * .7f, 48)), PathOperation.Difference) }, Color(0xFFFFE066))
        9 -> { val col = Color(0xFF3FB8F0); disc(c + Offset(-r * .35f, r * .5f), r * .3f, col); disc(c + Offset(r * .45f, r * .35f), r * .3f, col)
            shape(crayonPath(floatArrayOf(c.x - r * .12f, c.y + r * .5f, c.x - r * .12f, c.y - r * .7f, c.x + r * .78f, c.y - r * .85f, c.x + r * .78f, c.y + r * .35f, c.x + r * .64f, c.y + r * .35f, c.x + r * .64f, c.y - r * .5f, c.x + r * .02f, c.y - r * .38f, c.x + r * .02f, c.y + r * .5f)), col) }
        10 -> { for ((x, y, rr) in listOf(Triple(-.45f, .1f, .42f), Triple(.05f, -.2f, .55f), Triple(.5f, .12f, .4f))) disc(c + Offset(x * r, y * r), rr * r, Color(0xFFF4F8FF))
            if (solid != null) drawRoundRect(solid, c + Offset(-r * .85f, r * .05f) - Offset(grow, grow), Size(r * 1.7f + 2 * grow, r * .48f + 2 * grow), CornerRadius(r * .24f + grow)) else drawRoundRect(Color(0xFFF4F8FF), c + Offset(-r * .85f, r * .05f), Size(r * 1.7f, r * .48f), CornerRadius(r * .24f))
            if (solid == null) { drawCircle(CrayonInk, r * .07f, c + Offset(-r * .2f, 0f)); drawCircle(CrayonInk, r * .07f, c + Offset(r * .2f, 0f)); drawArc(CrayonInk, 20f, 140f, false, c + Offset(-r * .16f, -r * .02f), Size(r * .32f, r * .26f), style = Stroke(r * .06f, cap = StrokeCap.Round)) } }
        else -> { val col = Color(0xFFFF7EC4)
            shape(crayonPath(CrayonBook.rp(.2f, c.x, c.y, c.x - r * .95f, c.y - r * .6f, c.x - r * .95f, c.y + r * .6f)), col); shape(crayonPath(CrayonBook.rp(.2f, c.x, c.y, c.x + r * .95f, c.y - r * .6f, c.x + r * .95f, c.y + r * .6f)), col)
            disc(c, r * .26f, lerp(col, Color(0xFFB0306E), .25f)) }
    }
    if (solid == null && kind in setOf(1, 7)) drawOval(Color.White.copy(alpha = .5f), c + Offset(-r * .55f, -r * .45f), Size(r * .35f, r * .18f))
}

// ==================== CRAYONS AND TOOLS ====================

/** A wax crayon standing up: a pointed tip, a paper wrapper with stripes, light down one side. */
private fun DrawScope.drawCrayonStick(colour: Color, c: Offset, w: Float, h: Float) {
    val x0 = c.x - w / 2; val top = c.y - h / 2; val tipH = h * .26f
    val body = Path().apply { moveTo(x0, top + tipH); lineTo(c.x - w * .16f, top + h * .03f); quadraticTo(c.x, top - h * .01f, c.x + w * .16f, top + h * .03f); lineTo(x0 + w, top + tipH); lineTo(x0 + w, top + h - w * .3f)
        quadraticTo(x0 + w, top + h, x0 + w * .7f, top + h); lineTo(x0 + w * .3f, top + h); quadraticTo(x0, top + h, x0, top + h - w * .3f); close() }
    drawPath(body, Color.Black.copy(alpha = .22f), style = Stroke(w * .2f))
    drawPath(body, Brush.horizontalGradient(listOf(lerp(colour, Color.White, .35f), colour, lerp(colour, Color.Black, .28f)), x0, x0 + w))
    // The paper wrapper.
    val wrapTop = top + tipH + h * .1f; val wrapBot = top + h * .9f
    drawRect(Brush.horizontalGradient(listOf(lerp(colour, Color.White, .6f), lerp(colour, Color.White, .25f), lerp(colour, Color.Black, .1f)), x0, x0 + w), Offset(x0, wrapTop), Size(w, wrapBot - wrapTop))
    for (y in listOf(wrapTop + h * .05f, wrapBot - h * .05f)) drawLine(lerp(colour, Color.Black, .3f), Offset(x0, y), Offset(x0 + w, y), h * .02f)
    drawLine(lerp(colour, Color.Black, .2f).copy(alpha = .7f), Offset(x0 + w * .2f, (wrapTop + wrapBot) / 2), Offset(x0 + w * .8f, (wrapTop + wrapBot) / 2), h * .025f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = .55f), Offset(x0 + w * .22f, top + tipH * .8f), Offset(x0 + w * .22f, top + h * .92f), w * .12f, StrokeCap.Round)
    if (colour.luminance() > .9f) drawPath(body, Color(0xFFBFB4C8), style = Stroke(w * .05f))
}

private fun DrawScope.drawCrayonPot(colour: Color) {
    val c = center; val s = size.minDimension
    val pot = Path().apply { moveTo(c.x - s * .32f, c.y - s * .12f); lineTo(c.x - s * .26f, c.y + s * .36f); quadraticTo(c.x, c.y + s * .44f, c.x + s * .26f, c.y + s * .36f); lineTo(c.x + s * .32f, c.y - s * .12f); close() }
    drawPath(pot, Brush.horizontalGradient(listOf(Color(0xFFE8EEF6), Color(0xFFB8C4D4)), c.x - s * .32f, c.x + s * .32f))
    drawOval(colour, Offset(c.x - s * .32f, c.y - s * .22f), Size(s * .64f, s * .2f)); drawOval(lerp(colour, Color.White, .35f), Offset(c.x - s * .2f, c.y - s * .19f), Size(s * .25f, s * .07f))
    drawPath(Path().apply { moveTo(c.x + s * .18f, c.y - s * .14f); quadraticTo(c.x + s * .24f, c.y + s * .1f, c.x + s * .18f, c.y + s * .16f); quadraticTo(c.x + s * .12f, c.y + s * .1f, c.x + s * .12f, c.y - s * .1f); close() }, colour)
    drawPath(pot, Color(0xFF5C6B80), style = Stroke(s * .03f))
}

// ==================== SCREEN ====================

@Composable
internal fun CrayonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CrayonBoard(game, state, store, endless) }
}

private class CrayonLayers {
    var w = 0; var page = -1; var fills: List<Int>? = null; var held = -1; var heldColour = -2; var marks: List<CrayonMark>? = null
    var fillImg: ImageBitmap? = null; var markImg: ImageBitmap? = null; var lineImg: ImageBitmap? = null
}

private class CrayonRipple(val region: Int, val old: Int, val at: Offset, var born: Long = 0L)
private class CrayonPop(val index: Int, var born: Long = 0L)

@Composable
private fun CrayonBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CrayonState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !CrayonBook.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: CrayonBook.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val voice = remember(session) { CalmVoice(store, 200_000_000L) }; val rng = remember(session) { Random(11) }
    val shelf = remember(session) { CalmShelf(store, "${game.id}_gallery", CrayonPicture.serializer(), 30) }
    val layers = remember(session) { CrayonLayers() }
    val live = remember(session) { mutableStateListOf<Offset>() }; var liveRegion by remember(session) { mutableIntStateOf(-1) }
    var ripple by remember(session) { mutableStateOf<CrayonRipple?>(null) }; val pops = remember(session) { mutableStateListOf<CrayonPop>() }
    var frame by remember(session) { mutableLongStateOf(0L) }; var ticking by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var gallery by remember(session) { mutableStateOf(false) }; var grown by remember(session) { mutableStateOf(false) }
    val shine = remember(session) { Animatable(0f) }; val enter = remember(session) { Animatable(if (saved == null) 0f else 1f) }
    var sheetSize by remember(session) { mutableStateOf(Size.Zero) }
    LaunchedEffect(session) { if (enter.value < 1f) { store.playClip("tot_page.wav", 0, .7f); enter.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) } }
    LaunchedEffect(hint) { if (hint != null) { ticking = true; totFrameDelay(9000); hint = null } }
    LaunchedEffect(ticking) { if (!ticking) return@LaunchedEffect; while (true) { val t = withFrameNanos { it }; frame = t
        ripple?.let { if (it.born == 0L) it.born = t else if (t - it.born > 420_000_000L) ripple = null }
        for (p in pops) if (p.born == 0L) p.born = t; pops.removeAll { t - it.born > 600_000_000L && it.born > 0 }
        if (ripple == null && pops.isEmpty() && hint == null && live.isEmpty() && shine.value == 0f) { ticking = false; break } } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }
    val wonNow = CrayonBook.won(now)

    fun keepInGallery(p: CrayonPicture) { val old = shelf.items.indexOfFirst { it.id == p.id && it.page == p.page }; if (old >= 0) shelf.drop(session, old); shelf.keep(session, p) }
    fun celebrate() {
        hint = null; store.playClip("tot_tada.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { ticking = true; shine.snapTo(0f); shine.animateTo(1f, tween(1300)); shine.snapTo(0f) }
        val sz = sheetSize; if (sz.width > 0f) for (k in 0 until 6) sparks.totConfetti(Offset(sz.width * (.15f + .14f * k), sz.height * (.3f + .25f * (k % 2))), sz.width * .05f, 2)
        keepInGallery(now.pic)
        shout(listOf("Beautiful!", "Lovely colours!", "What a picture!")[now.pic.page % 3])
    }
    fun after(before: CrayonState, at: Offset?) {
        val was = CrayonBook.count(before.pic); val got = CrayonBook.count(now.pic)
        if (hint != null && CrayonBook.coloured(now.pic, hint!!.first)) hint = null
        if (got > was && !CrayonBook.won(now)) { store.playClip("tot_tone_${((got - 1) % 8) + 1}.wav", 0, .35f); at?.let { sparks.burst(it, crayonColour(now.colour), sheetSize.width * .03f, 5, .6f) } }
        if (CrayonBook.won(now) && !CrayonBook.won(before)) {
            celebrate()
            if (endless) store.updateVaultBestScore(game, now.done + 1)
            else if (!finished) { finished = true; val s = now; scope.launch { delay(2200); store.recordVaultWin(game, s.pic.fills.size * 10, "Picture finished!", CrayonBook.stars(s)) } }
        }
    }
    fun nextPicture(counted: Boolean) {
        val n = CrayonBook.next(now, Random.nextInt(1, 1_000_000)); now = if (counted) n else n.copy(done = now.done)
        hint = null; live.clear(); store.playClip("tot_page.wav", 0, .7f); scope.launch { enter.snapTo(0f); enter.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    }

    val current by rememberUpdatedState(now); val locked by rememberUpdatedState(finished)
    GameTable(
        ratio = { wide -> if (wide) 1.32f else .68f },
        top = { m, _ ->
            val total = now.pic.fills.size; val got = CrayonBook.count(now.pic)
            if (endless) GoalCard(m, "Endless  ·  Picture ${now.done + 1}", "$got of $total coloured", got / total.toFloat(), "${now.done + if (wonNow) 1 else 0}", "done")
            else GoalCard(m, "Level $level  ·  Colour it all", "$got of $total coloured", got / total.toFloat(), badgeIcon = Icons.Rounded.Palette)
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !wonNow) { store.playTap(); hint = CrayonBook.hint(now); if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.undo.isNotEmpty() && !finished) { store.playClip("tot_unflip.wav", 0, .6f); now = CrayonBook.undo(now) } },
                { ToolTile(it, Icons.Rounded.Collections, "Gallery") { store.playTap(); gallery = true } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        val sheet: @Composable (Modifier) -> Unit = { mod ->
            Box(mod.aspectRatio(1f)) {
                Canvas(
                    Modifier.fillMaxSize().semantics { contentDescription = "A colouring page of ${CrayonBook.Pages[now.pic.page].name}. ${CrayonBook.count(now.pic)} of ${now.pic.fills.size} parts coloured. Tap a part to paint it, or scribble with the crayon." }
                        .pointerInput(session) {
                            awaitPointerEventScope {
                                var lastSound = 0L
                                while (true) {
                                    val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                    val side = min(size.width, size.height).toFloat(); val m = side * .05f; val unit = (side - 2 * m) / 100f
                                    val o = Offset((size.width - side) / 2 + m, (size.height - side) / 2 + m)
                                    val x = (ch.position.x - o.x) / unit; val y = (ch.position.y - o.y) / unit
                                    if (ch.changedToDown()) {
                                        if (locked) continue
                                        val s = current; val r = CrayonBook.regionAt(s.pic.page, x, y)
                                        when (s.tool) {
                                            0 -> if (r != null) { val before = s; val old = s.pic.fills[r]; now = CrayonBook.fill(s, r)
                                                if (now !== before) { ripple = CrayonRipple(r, old, Offset(x, y)); ticking = true; store.playClip("tot_fill_${rng.nextInt(1, 4)}.wav", rng.nextInt(-2, 3), .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); after(before, ch.position) } }
                                            1 -> if (r != null) { live.clear(); live += Offset(x, y); liveRegion = r; ticking = true; voice.play(voice.pick("tot_crayon", 3, rng), 0, .55f) }
                                            else -> if (x in 0f..100f && y in 0f..100f) { val before = s; now = CrayonBook.stick(s, x, y, s.sticker, rng.nextInt(-18, 19)); pops += CrayonPop(now.pic.stickers.size - 1); ticking = true
                                                store.playClip("tot_sticker.wav", rng.nextInt(-1, 2), .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); after(before, null) }
                                        }
                                        ch.consume()
                                    } else if (ch.pressed && live.isNotEmpty()) {
                                        val p = Offset(x.coerceIn(-2f, 102f), y.coerceIn(-2f, 102f)); val l = live.last()
                                        if (hypot(p.x - l.x, p.y - l.y) > .7f) { live += p
                                            val t = calmNanos(); if (t - lastSound > 220_000_000L) { lastSound = t; voice.play(voice.pick("tot_crayon", 3, rng), rng.nextInt(-1, 2), .5f) }
                                            if (live.size >= CrayonBook.MAX_POINTS) { val before = current; now = CrayonBook.mark(current, liveRegion, live.map { CrayonBook.pack(it.x, it.y) }); after(before, ch.position); val keep = live.last(); live.clear(); live += keep } }
                                        ch.consume()
                                    } else if (!ch.pressed && live.isNotEmpty()) {
                                        val before = current; now = CrayonBook.mark(current, liveRegion, live.map { CrayonBook.pack(it.x, it.y) }); live.clear(); after(before, ch.position)
                                    }
                                }
                            }
                        }
                ) {
                    frame; sheetSize = size
                    val side = min(size.width, size.height); val m = side * .05f; val unit = (side - 2 * m) / 100f; val w = (side - 2 * m).toInt().coerceAtLeast(2)
                    val o = Offset((size.width - side) / 2 + m, (size.height - side) / 2 + m)
                    val e = enter.value; val s = now; val sh = crayonShapes(s.pic.page)
                    // The easel board and the paper on it.
                    drawTotWood(Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side), side * .06f, Look.dark, Color(0xFFE2AE72))
                    translate(0f, (1f - e) * side * .08f) {
                        drawRoundRect(Color.Black.copy(alpha = .25f * e), o + Offset(unit * .6f, unit * 1.4f), Size(w.toFloat(), w.toFloat()), CornerRadius(unit * 1.5f))
                        drawRoundRect(CrayonPaper.copy(alpha = e), o, Size(w.toFloat(), w.toFloat()), CornerRadius(unit * 1.5f))
                        // Layers: paint, then crayon, then the printed lines; each is drawn again only when it changes.
                        val rp = ripple
                        if (layers.w != w || layers.page != s.pic.page) { layers.w = w; layers.page = s.pic.page; layers.fills = null; layers.marks = null; layers.lineImg = crayonBitmap(w, w) { crayonOutlines(sh, unit) } }
                        val held = rp?.region ?: -1; val heldColour = rp?.old ?: -2
                        if (layers.fills != s.pic.fills || layers.held != held || layers.heldColour != heldColour) {
                            layers.fills = s.pic.fills; layers.held = held; layers.heldColour = heldColour
                            layers.fillImg = crayonBitmap(w, w) { scale(unit, unit, Offset.Zero) { for ((i, f) in s.pic.fills.withIndex()) { val c = if (i == held) heldColour else f; if (c >= 0) crayonPaint(sh, i, crayonColour(c)) } } }
                        }
                        val oldMarks = layers.marks
                        if (oldMarks != s.pic.marks) {
                            val img = layers.markImg
                            if (img != null && oldMarks != null && s.pic.marks.size == oldMarks.size + 1 && (oldMarks.isEmpty() || s.pic.marks[oldMarks.size - 1] == oldMarks.last()) && img.width == w)
                                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, CrayonCanvas(img), Size(w.toFloat(), w.toFloat())) { crayonMarks(sh, listOf(s.pic.marks.last()), unit, true) }
                            else layers.markImg = crayonBitmap(w, w) { crayonMarks(sh, s.pic.marks, unit, true) }
                            layers.marks = s.pic.marks
                        }
                        translate(o.x, o.y) {
                            clipRect(0f, 0f, w.toFloat(), w.toFloat()) {
                                layers.fillImg?.let { drawImage(it, alpha = e) }
                                if (rp != null && rp.born > 0L) { val k = calmEase((frame - rp.born) / 4.2e8f, 0f, 1f); val b = sh.bounds[rp.region]
                                    val reach = hypot(max(rp.at.x - b.left, b.right - rp.at.x), max(rp.at.y - b.top, b.bottom - rp.at.y)) * 1.05f
                                    scale(unit, unit, Offset.Zero) { clipPath(sh.seen[rp.region]) { clipPath(Path().apply { addOval(Rect(rp.at, reach * k)) }) { crayonPaint(sh, rp.region, crayonColour(s.pic.fills[rp.region].coerceAtLeast(0))) } } }
                                    drawCircle(Color.White.copy(alpha = .5f * (1f - k)), reach * k * unit, rp.at * unit, style = Stroke(unit * 1.2f)) }
                                layers.markImg?.let { drawImage(it, alpha = e) }
                                if (live.isNotEmpty() && liveRegion in sh.seen.indices) crayonInPart(sh, liveRegion, unit) { crayonLine(live.map { it * unit }, crayonColour(s.colour), CrayonBook.CRAYON * unit, false) }
                                layers.lineImg?.let { drawImage(it, alpha = e) }
                                hint?.let { (r, _) -> if (r in sh.seen.indices) { val pulse = .5f + .5f * sin(frame / 1e9f * 5f)
                                    scale(unit, unit, Offset.Zero) { drawPath(sh.seen[r], Look.Honey.copy(alpha = .25f + .3f * pulse)); drawPath(sh.seen[r], Look.Honey, style = Stroke(1.6f + 1.2f * pulse, join = StrokeJoin.Round)) }
                                    val (hx, hy) = CrayonBook.spot(s.pic.page, r); drawFinger(Offset(hx, hy) * unit + Offset(0f, unit * (2f + 2f * pulse)), unit * 9f, 1f, pulse > .5f) } }
                                for ((i, st) in s.pic.stickers.withIndex()) { val pop = pops.firstOrNull { it.index == i }?.let { p -> if (p.born == 0L) 0f else { val k = ((frame - p.born) / 4.5e8f).coerceIn(0f, 1f); 1f + .35f * sin(k * PI.toFloat()) * (1f - k) - (1f - calmEase(k, 0f, .35f)) } } ?: 1f
                                    drawCrayonSticker(st.kind, Offset(st.x / 10f, st.y / 10f) * unit, 6.5f * unit, st.turn.toFloat(), pop) }
                                if (shine.value > 0f) { val k = shine.value; val x = (-.3f + 1.6f * k) * w
                                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .55f), Color.Transparent), Offset(x - w * .2f, 0f), Offset(x + w * .2f, w * .3f)), Offset.Zero, Size(w.toFloat(), w.toFloat()), blendMode = BlendMode.SrcOver) }
                            }
                        }
                        // Two clips hold the paper to the board.
                        for (cx in listOf(o.x + w * .22f, o.x + w * .78f)) { val top = o.y - m * .55f
                            drawRoundRect(Color.Black.copy(alpha = .25f), Offset(cx - m * .9f, top + m * .2f), Size(m * 1.8f, m * 1.3f), CornerRadius(m * .3f))
                            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE9EEF5), Color(0xFF9AA6B8)), top, top + m * 1.2f), Offset(cx - m * .9f, top), Size(m * 1.8f, m * 1.2f), CornerRadius(m * .3f))
                            drawRoundRect(Color.White.copy(alpha = .7f), Offset(cx - m * .7f, top + m * .15f), Size(m * 1.4f, m * .18f), CornerRadius(m * .09f)) }
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
                CalmHintCard(hint?.second, hint?.let { CrayonBook.spot(now.pic.page, it.first).second < 45f } ?: false) { hint = null }
                if (endless && wonNow) TotPictureButton("Next picture", Modifier.align(Alignment.BottomEnd).padding(14.dp).size(72.dp), onClick = { nextPicture(true) }) { _ ->
                    val c = center; val s = size.minDimension
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7BE07B), Color(0xFF2FA84F)), c - Offset(s * .1f, s * .1f), s * .6f), s * .42f, c)
                    drawPath(Path().apply { moveTo(c.x - s * .16f, c.y - s * .22f); lineTo(c.x + s * .22f, c.y); lineTo(c.x - s * .16f, c.y + s * .22f); close() }, Color.White)
                }
            }
        }
        val controls: @Composable (Modifier) -> Unit = { mod -> CrayonControls(mod, now, wide, enabled = !finished, onTool = { t -> store.playClip("tot_pick.wav", 0, .6f); now = now.copy(tool = t); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
            onColour = { i -> store.playClip("tot_pick.wav", (i % 7) - 3, .55f); now = now.copy(colour = i, tool = if (now.tool == 2) 0 else now.tool) },
            onSticker = { i -> store.playClip("tot_pick.wav", 2, .55f); now = now.copy(sticker = i) }) }
        if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { sheet(Modifier.weight(1f, fill = false)); controls(Modifier.width(200.dp).fillMaxHeight()) }
        else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { sheet(Modifier.weight(1f, fill = false)); controls(Modifier.fillMaxWidth()) }
    }
    if (gallery) CalmGallery("Your pictures", shelf.items, "Finished pictures are kept here. Colour one in and it appears.", onClose = { gallery = false }, onDelete = { i -> shelf.drop(session, i) },
        onOpen = { i -> gallery = false; val p = shelf.items[i]; if (p.page in CrayonBook.Pages.indices) { now = now.copy(pic = p, undo = emptyList()); hint = null; store.playClip("tot_page.wav", 0, .7f) } }
    ) { p -> drawCrayonPicture(p) }
    if (gallery) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        LookButton("Keep this picture", Modifier.padding(bottom = 28.dp).widthIn(max = 360.dp).fillMaxWidth(.8f)) {
            keepInGallery(now.pic); store.playClip("tot_keep.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.showToast("Picture kept")
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = CrayonBook.next(now.copy(pace = p), Random.nextInt(1, 1_000_000)).copy(done = now.done); grown = false }, onClose = { grown = false }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (endless) LookButton("New picture", Modifier.weight(1f), quiet = true) { grown = false; nextPicture(false) }
            LookButton("Clear picture", Modifier.weight(1f), quiet = true) { grown = false; now = CrayonBook.clear(now); finished = false; store.playClip("tot_page.wav", 0, .7f) }
        }
    }
}

/** The three tools and the box of crayons (or the sheet of stickers). Upright: under the page; sideways: beside it. */
@Composable
private fun CrayonControls(modifier: Modifier, s: CrayonState, wide: Boolean, enabled: Boolean, onTool: (Int) -> Unit, onColour: (Int) -> Unit, onSticker: (Int) -> Unit) {
    val colour = crayonColour(s.colour)
    val tools: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TotPictureButton("Paint pot", Modifier.weight(1f).height(54.dp), on = s.tool == 0, enabled = enabled, onClick = { onTool(0) }) { drawCrayonPot(colour) }
            TotPictureButton("Crayon", Modifier.weight(1f).height(54.dp), on = s.tool == 1, enabled = enabled, onClick = { onTool(1) }) { rotate(35f) { drawCrayonStick(colour, center, size.minDimension * .3f, size.minDimension * 1.05f) } }
            TotPictureButton("Stickers", Modifier.weight(1f).height(54.dp), on = s.tool == 2, enabled = enabled, onClick = { onTool(2) }) { drawCrayonSticker(s.sticker, center, size.minDimension * .36f, -8f) }
        }
    }
    val box: @Composable (Modifier) -> Unit = { m ->
        val stickers = s.tool == 2; val n = if (stickers) CrayonBook.STICKERS else CrayonBook.Colours.size; val per = if (wide) (if (stickers) 3 else 4) else n / 2
        androidx.compose.material3.Surface(m, shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 5.dp) {
            Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (row in 0 until (n + per - 1) / per) Row(Modifier.fillMaxWidth().height(if (wide) 46.dp else 50.dp)) {
                    for (j in 0 until per) { val i = row * per + j
                        if (i >= n) { Spacer(Modifier.weight(1f)); continue }
                        val on = if (stickers) i == s.sticker else i == s.colour
                        val lift by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = .55f, stiffness = 500f))
                        Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = (if (stickers) "${CrayonBook.StickerNames[i]} sticker" else "${CrayonBook.ColourNames[i]} crayon") + if (on) ", chosen" else "" }
                            .pointerInput(i, stickers, enabled) { awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); if (enabled && ev.changes.any { it.changedToDown() }) { if (stickers) onSticker(i) else onColour(i) } } } }) {
                            Canvas(Modifier.fillMaxSize()) {
                                if (stickers) { if (on) drawCircle(Look.Plum.copy(alpha = .18f), size.minDimension * .5f, center); drawCrayonSticker(i, center, size.minDimension * (.3f + .06f * lift), 0f) }
                                else { val h = size.height * .92f; val wd = min(size.width * .5f, h * .34f)
                                    if (on) { drawRoundRect(Look.Plum.copy(alpha = .16f), Offset(size.width / 2 - min(size.width * .46f, h * .42f), size.height * .02f), Size(min(size.width * .92f, h * .84f), size.height * .96f), CornerRadius(size.height * .22f))
                                        drawOval(lerp(crayonColour(i), Color.White, .5f).copy(alpha = .5f), Offset(center.x - wd * 1.1f, size.height * .72f), Size(wd * 2.2f, size.height * .22f)) }
                                    drawCrayonStick(crayonColour(i), center + Offset(0f, size.height * (.08f - .14f * lift)), wd, h * .86f) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (wide) Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) { tools(Modifier.fillMaxWidth()); box(Modifier.fillMaxWidth()) }
    else Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) { tools(Modifier.fillMaxWidth()); box(Modifier.fillMaxWidth()) }
}

// ==================== COVER AND GUIDE ====================

internal val CrayonCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = min(size.width * .86f, size.height * .86f); val c = center
    val tl = c - Offset(u * .46f, u * .46f)
    drawTotWood(tl - Offset(u * .03f, u * .03f), Size(u * .98f, u * .98f), u * .06f, false, Color(0xFFE2AE72))
    translate(tl.x + u * .02f, tl.y + u * .02f) {
        drawRoundRect(Color.Black.copy(alpha = .2f), Offset(u * .006f, u * .014f), Size(u * .88f, u * .88f), CornerRadius(u * .015f))
        drawIntoCanvasArea(Size(u * .88f, u * .88f)) { drawCrayonPicture(CrayonBook.painted(1, 5)) }
    }
    rotate(-38f, c + Offset(u * .28f, u * .26f)) { drawCrayonStick(Color(0xFFFF4D5E), c + Offset(u * .28f, u * .26f), u * .085f, u * .5f) }
    rotate(-22f, c + Offset(u * .38f, u * .3f)) { drawCrayonStick(Color(0xFF3A7BEA), c + Offset(u * .38f, u * .3f), u * .085f, u * .5f) }
    drawCrayonSticker(0, c + Offset(-u * .36f, -u * .36f), u * .09f, -12f)
}

/** Draws [paint] as if the drawing area were only [area], at the current origin. */
private inline fun DrawScope.drawIntoCanvasArea(area: Size, crossinline paint: DrawScope.() -> Unit) {
    clipRect(0f, 0f, area.width, area.height) { val keep = drawContext.size; drawContext.size = area; paint(); drawContext.size = keep }
}

private fun DrawScope.crayonGuidePage(pic: CrayonPicture, frame: Float = 0f): Pair<Offset, Float> {
    val side = min(size.width, size.height) * .9f; val o = Offset((size.width - side) / 2, (size.height - side) / 2)
    drawTotWood(o - Offset(side * .03f, side * .03f), Size(side * 1.06f, side * 1.06f), side * .05f, Look.dark, Color(0xFFE2AE72))
    translate(o.x, o.y) { drawIntoCanvasArea(Size(side, side)) { drawCrayonPicture(pic) } }
    return o to side / 100f
}

internal val CrayonGuide = arcadeGuide(
    GuidePage("Tap to paint", "Pick a colour, then tap any part of the picture. It fills right up to the lines.", 3.2f) { t, _ ->
        val k = ((t - .4f) / .8f).toInt().coerceIn(0, 3); val parts = listOf(0, 4, 5, 6)
        val pic = CrayonBook.painted(1, 0).let { p -> p.copy(fills = p.fills.mapIndexed { i, _ -> val j = parts.indexOf(i); if (j in 0 until k + if (t > .4f + k * .8f + .2f) 1 else 0) CrayonBook.Pages[1].look[i] else -1 }) }
        val (o, unit) = crayonGuidePage(pic); val (x, y) = CrayonBook.spot(1, parts[k]); val press = ((t - .4f) % .8f) < .25f
        drawFinger(o + Offset(x, y + 3f) * unit, unit * 12f, 1f, press)
    },
    GuidePage("Scribble with a crayon", "Choose the crayon and draw. It stays inside the part you start in, like magic.", 3.2f) { t, _ ->
        val k = calmEase(t, .3f, 2.6f); val pts = (0..(k * 40).toInt()).map { i -> val q = i / 40f; CrayonBook.pack(34f + 30f * q, 46f + 7f * sin(q * 18f)) }
        val pic = CrayonBook.painted(9, 3).copy(marks = if (pts.size > 1) listOf(CrayonMark(4, 0, pts)) else emptyList())
        val (o, unit) = crayonGuidePage(pic); val last = pts.lastOrNull() ?: CrayonBook.pack(34f, 46f)
        drawFinger(o + Offset(CrayonBook.ux(last), CrayonBook.uy(last) + 3f) * unit, unit * 12f, 1f - calmEase(t, 2.8f, 3.1f), true)
    },
    GuidePage("Add stickers", "Tap the stickers button, choose one and tap the page to stick it on.", 3f) { t, _ ->
        val n = ((t - .3f) / .6f).toInt().coerceIn(0, 4); val spots = listOf(Triple(20f, 20f, 0), Triple(78f, 76f, 1), Triple(30f, 82f, 2), Triple(82f, 30f, 6))
        val pic = CrayonBook.painted(2).copy(stickers = spots.take(n).map { (x, y, k) -> CrayonStick(k, (x * 10).toInt(), (y * 10).toInt(), -10) })
        val (o, unit) = crayonGuidePage(pic); val (x, y, _) = spots[n.coerceAtMost(3)]; drawFinger(o + Offset(x, y + 3f) * unit, unit * 12f, if (n >= 4) 0f else 1f, ((t - .3f) % .6f) < .2f)
    },
    GuidePage("Your own gallery", "Every finished picture is kept in the gallery. Grown-ups can hold the lock for more choices.", 3f) { t, _ ->
        val k = calmEase(t, .5f, 1.6f); val side = min(size.width, size.height)
        for ((i, p) in listOf(0, 3, 7).withIndex()) { val s = side * .42f; val tl = Offset(size.width / 2 - s * 1.55f + i * s * 1.05f, size.height / 2 - s / 2 + (1f - k) * side * .3f * (i + 1) / 3f)
            drawRoundRect(Color.Black.copy(alpha = .2f), tl + Offset(0f, s * .04f), Size(s, s), CornerRadius(s * .08f))
            translate(tl.x, tl.y) { drawIntoCanvasArea(Size(s, s)) { drawCrayonPicture(CrayonBook.painted(p)) } } }
    }
)
