package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

/** Colours of one board design: the board, the plates, the trim and the bright accent. */
private class FidgetSkin(val board: List<Color>, val plate: List<Color>, val trim: Color, val accent: Color, val cap: Color, val grain: Boolean)
private fun fidgetSkin(board: Int, dark: Boolean): FidgetSkin = when (board) {
    0 -> FidgetSkin(if (dark) listOf(Color(0xFF5A3A26), Color(0xFF3A2416)) else listOf(Color(0xFFB07A4C), Color(0xFF7C4E2C)), if (dark) listOf(Color(0xFF3A2618), Color(0xFF2A1A10)) else listOf(Color(0xFF6E4428), Color(0xFF55331C)), Color(0xFFD8B26A), Color(0xFFFF8A3D), Color(0xFFE8463A), true)
    1 -> FidgetSkin(if (dark) listOf(Color(0xFF4A5276), Color(0xFF363C5C)) else listOf(Color(0xFFBFE8DC), Color(0xFF94D2C2)), if (dark) listOf(Color(0xFF5A5A86), Color(0xFF47476E)) else listOf(Color(0xFFFFF4EA), Color(0xFFF6E2D2)), Color(0xFFFFFFFF), Color(0xFFFF7FA6), Color(0xFF8C7CF4), false)
    else -> FidgetSkin(listOf(Color(0xFF3A3F48), Color(0xFF22252B)), listOf(Color(0xFF1C1E23), Color(0xFF141519)), Color(0xFF8E96A3), Color(0xFFFFA43A), Color(0xFF2EC4B0), false)
}

/** Where each control's plate sits on the board. Two across and four down. */
private class FidgetLay(size: Size) {
    val pad = size.width * .05f; val gap = size.width * .035f
    val w = (size.width - pad * 2 - gap) / 2f; val h = (size.height - pad * 2 - gap * 3) / 4f
    fun plate(i: Int): Rect { val (c, r) = FidgetBoard.slot(i); return Rect(Offset(pad + c * (w + gap), pad + r * (h + gap)), Size(w, h)) }
    fun at(p: Offset): Int? = (0 until 8).firstOrNull { plate(it).inflate(gap / 2).contains(p) }
}

private fun DrawScope.drawFidgetBoard(skin: FidgetSkin, size: Size = this.size) {
    val r = CornerRadius(size.width * .06f)
    drawRoundRect(Brush.linearGradient(skin.board, Offset.Zero, Offset(size.width, size.height)), size = size, cornerRadius = r)
    if (skin.grain) clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), r)) }) { for (k in 0..40) { val y = size.height * k / 40f + size.height * .01f * sin(k * 1.7f); drawLine(Color.Black.copy(alpha = .07f + .04f * (k % 3)), Offset(0f, y), Offset(size.width, y + size.height * .02f * sin(k * .9f)), size.width * .004f) } }
    else drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .10f), Color.Transparent, Color.White.copy(alpha = .05f)), Offset.Zero, Offset(size.width, size.height * .4f)), size = size, cornerRadius = r)
    drawRoundRect(Color.White.copy(alpha = .25f), Offset(2f, 2f), Size(size.width - 4f, size.height - 4f), r, style = Stroke(size.width * .006f))
}

private fun DrawScope.drawFidgetPlate(rect: Rect, skin: FidgetSkin, board: Int) {
    val r = CornerRadius(rect.minDimension * (if (board == 1) .2f else .1f))
    drawRoundRect(Color.Black.copy(alpha = .35f), rect.topLeft + Offset(0f, rect.height * .03f), rect.size, r)
    drawRoundRect(Brush.verticalGradient(skin.plate, rect.top, rect.bottom), rect.topLeft, rect.size, r)
    drawRoundRect(Color.Black.copy(alpha = .3f), rect.topLeft, rect.size, r, style = Stroke(rect.minDimension * .02f))
    if (board != 1) for (cx in listOf(rect.left + rect.width * .07f, rect.right - rect.width * .07f)) for (cy in listOf(rect.top + rect.height * .09f, rect.bottom - rect.height * .09f)) {
        val c = Offset(cx, cy); val s = rect.minDimension * .035f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(skin.trim, Color.White, .5f), skin.trim, lerp(skin.trim, Color.Black, .4f)), c - Offset(s * .3f, s * .3f), s * 1.4f), s, c)
        drawLine(lerp(skin.trim, Color.Black, .5f), c - Offset(s * .6f, -s * .6f), c + Offset(s * .6f, -s * .6f), s * .3f)
    }
}

/** A small lamp in the plate's corner: it shows what the pattern asks of this control and turns green once it is right. */
private fun DrawScope.drawFidgetTarget(rect: Rect, k: FidgetKind, target: Int, value: Int, flash: Float, hint: Boolean, pulse: Float) {
    if (target < 0) return
    val ok = value == target; val c = Offset(rect.left + rect.width * .16f, rect.top + rect.height * .2f); val s = rect.minDimension * .07f
    val col = if (ok) Color(0xFF5BE08A) else Look.Honey
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .6f + .4f * flash), Color.Transparent), c, s * 2.6f), s * 2.6f, c)
    drawCircle(lerp(col, Color.White, .3f), s, c); drawCircle(Color.White.copy(alpha = .7f), s * .35f, c - Offset(s * .3f, s * .3f))
    // The goal itself, drawn next to the lamp: I and O for things that switch, a number of marks for dials and sliders.
    val g = c + Offset(s * 2.4f, 0f); val ink = if (ok) Color(0xFF5BE08A) else Look.Honey
    when (k.places) {
        2 -> if (target == 1) drawLine(ink, g - Offset(0f, s * .9f), g + Offset(0f, s * .9f), s * .45f, StrokeCap.Round) else drawCircle(ink, s * .75f, g, style = Stroke(s * .4f))
        else -> for (d in 0..target) { val x = g.x + (d % 4) * s * .75f; val y = g.y + (d / 4 - .5f * (target / 4)) * s * .9f; drawCircle(ink, s * .28f, Offset(x, y)) }
    }
    if (hint) drawRoundRect(Look.Honey, rect.topLeft - Offset(4f, 4f), Size(rect.width + 8f, rect.height + 8f), CornerRadius(rect.minDimension * .14f), style = Stroke(rect.minDimension * (.025f + .015f * pulse)), alpha = .6f + .4f * pulse)
}

private fun chrome(top: Float, bottom: Float) = Brush.verticalGradient(listOf(Color(0xFFF7F9FC), Color(0xFFB8C0CC), Color(0xFF6E7684), Color(0xFFD6DCE4)), top, bottom)

/** One control, drawn in its plate at the animated place [v] (0..places-1, in between while moving). */
private fun DrawScope.drawFidgetControl(rect: Rect, k: FidgetKind, v: Float, pressed: Float, spin: Float, skin: FidgetSkin, dark: Boolean) {
    val c = rect.center + Offset(rect.width * .06f, rect.height * .04f); val s = rect.minDimension
    when (k) {
        FidgetKind.TOGGLE -> {
            drawCircle(Color.Black.copy(alpha = .4f), s * .2f, c + Offset(0f, s * .02f))
            drawCircle(chrome(c.y - s * .19f, c.y + s * .19f), s * .19f, c)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE0E5EC), Color(0xFF6E7684)), c, s * .1f), s * .1f, c)
            val end = c + Offset(0f, -s * .36f * (2 * v - 1))
            drawLine(Color.Black.copy(alpha = .3f), c + Offset(s * .03f, s * .03f), end + Offset(s * .05f, s * .04f), s * .085f, StrokeCap.Round)
            drawLine(Brush.horizontalGradient(listOf(Color(0xFF7E8794), Color(0xFFFFFFFF), Color(0xFF9AA3AF)), c.x - s * .04f, c.x + s * .04f), c, end, s * .08f, StrokeCap.Round)
            drawCircle(chrome(end.y - s * .06f, end.y + s * .06f), s * .065f, end)
            val led = Offset(rect.right - rect.width * .16f, rect.top + rect.height * .2f)
            drawCircle(if (v > .5f) Color(0xFF5BE08A) else Color(0xFF2B3A30), s * .035f, led); if (v > .5f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x995BE08A), Color.Transparent), led, s * .1f), s * .1f, led)
        }
        FidgetKind.ROCKER -> {
            val w = s * .34f; val h = s * .5f; val tl = c - Offset(w / 2, h / 2)
            drawRoundRect(Color.Black, tl - Offset(s * .02f, s * .02f), Size(w + s * .04f, h + s * .04f), CornerRadius(s * .05f))
            val on = v; val glowC = Color(0xFFFF5A4E)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(Color(0xFF3A3A40), glowC, on * .9f), lerp(Color(0xFF1E1E22), lerp(glowC, Color.Black, .45f), on), lerp(Color(0xFF4A4A52), lerp(glowC, Color.Black, .25f), on)), tl.y, tl.y + h), tl, Size(w, h), CornerRadius(s * .04f))
            // The pressed half sits lower and darker.
            val half = if (on > .5f) tl.y + h / 2 else tl.y
            drawRect(Color.Black.copy(alpha = .25f), Offset(tl.x, half), Size(w, h / 2))
            drawLine(Color.White.copy(alpha = .85f), Offset(c.x, tl.y + h * .12f), Offset(c.x, tl.y + h * .34f), s * .025f, StrokeCap.Round)
            drawCircle(Color.White.copy(alpha = .85f), s * .045f, Offset(c.x, tl.y + h * .76f), style = Stroke(s * .02f))
            if (on > .1f) drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(glowC.copy(alpha = .4f * on), Color.Transparent), c, s * .5f), c - Offset(s * .5f, s * .5f), Size(s, s), CornerRadius(s * .2f))
        }
        FidgetKind.BUTTON -> {
            val r = s * .27f; val sink = pressed * s * .03f; val lit = v
            drawCircle(Color.Black.copy(alpha = .45f), r * 1.18f, c + Offset(0f, s * .03f))
            drawCircle(chrome(c.y - r * 1.15f, c.y + r * 1.15f), r * 1.15f, c)
            drawCircle(lerp(skin.cap, Color.Black, .55f), r * 1.0f, c + Offset(0f, s * .03f - sink * .5f))
            val top = c + Offset(0f, -s * .015f + sink)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(skin.cap, Color.White, .35f + .3f * lit), lerp(skin.cap, Color.Black, .1f * (1 - lit)), lerp(skin.cap, Color.Black, .35f - .2f * lit)), top - Offset(r * .3f, r * .35f), r * 1.4f), r * .95f, top)
            if (lit > .05f) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(skin.cap, Color.White, .5f).copy(alpha = .55f * lit), Color.Transparent), top, r * 2.2f), r * 2.2f, top); drawCircle(Color.White.copy(alpha = .5f * lit), r * .45f, top) }
            drawOval(Color.White.copy(alpha = .55f), top - Offset(r * .55f, r * .7f), Size(r * .6f, r * .3f))
        }
        FidgetKind.CLICKER -> {
            val bw = s * .13f; val top = c.y - s * .22f; val bot = c.y + s * .38f; val out = (1f - v) * s * .1f + pressed * -s * .03f
            drawRoundRect(chrome(top - s * .2f, top), Offset(c.x - bw * .3f, top - s * .1f - out), Size(bw * .6f, s * .14f), CornerRadius(bw * .3f))
            drawRoundRect(Color.Black.copy(alpha = .3f), Offset(c.x - bw / 2 + s * .02f, top + s * .02f), Size(bw, bot - top), CornerRadius(bw / 2))
            drawRoundRect(Brush.horizontalGradient(listOf(lerp(skin.accent, Color.Black, .3f), lerp(skin.accent, Color.White, .35f), skin.accent, lerp(skin.accent, Color.Black, .4f)), c.x - bw / 2, c.x + bw / 2), Offset(c.x - bw / 2, top), Size(bw, bot - top), CornerRadius(bw / 2))
            drawRoundRect(chrome(top, top + s * .3f), Offset(c.x + bw * .35f, top + s * .02f), Size(bw * .25f, s * .28f), CornerRadius(bw * .12f))
            drawRect(chrome(top, top + s * .05f), Offset(c.x - bw / 2, top), Size(bw, s * .04f))
            if (v > .5f) drawCircle(Color.White.copy(alpha = .6f), s * .02f, Offset(c.x, bot - s * .02f))
        }
        FidgetKind.DIAL -> {
            val r = s * .27f; val a = -135f + v * (270f / 7f)
            for (d in 0..7) { val ta = (-135f + d * 270f / 7f - 90f) * PI.toFloat() / 180f; val p0 = c + Offset(cos(ta) * r * 1.22f, sin(ta) * r * 1.22f); val p1 = c + Offset(cos(ta) * r * (1.32f + if (d == 0 || d == 7) .08f else 0f), sin(ta) * r * (1.32f + if (d == 0 || d == 7) .08f else 0f))
                drawLine(skin.trim.copy(alpha = .9f), p0, p1, s * .018f, StrokeCap.Round) }
            drawCircle(Color.Black.copy(alpha = .45f), r * 1.05f, c + Offset(s * .02f, s * .04f))
            rotate(a, c) {
                // A knurled edge: many small ridges round the knob.
                for (k2 in 0 until 36) { val ka = k2 * 10f * PI.toFloat() / 180f; drawLine(if (k2 % 2 == 0) Color(0xFF2A2D33) else Color(0xFF5A606B), c + Offset(cos(ka) * r * .86f, sin(ka) * r * .86f), c + Offset(cos(ka) * r, sin(ka) * r), s * .02f) }
                drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6A717C), Color(0xFF2E3238)), c - Offset(r * .3f, r * .3f), r * 1.2f), r * .86f, c)
                drawCircle(chrome(c.y - r * .6f, c.y + r * .6f), r * .6f, c)
                drawLine(skin.accent, c + Offset(0f, -r * .15f), c + Offset(0f, -r * .8f), s * .035f, StrokeCap.Round)
            }
            drawCircle(Color.White.copy(alpha = .35f), r * .2f, c - Offset(r * .25f, r * .28f))
        }
        FidgetKind.SLIDER -> {
            val x0 = rect.left + rect.width * .2f; val x1 = rect.right - rect.width * .14f; val y = c.y + s * .05f
            drawRoundRect(Color.Black.copy(alpha = .6f), Offset(x0 - s * .02f, y - s * .025f), Size(x1 - x0 + s * .04f, s * .05f), CornerRadius(s * .025f))
            drawRoundRect(skin.accent.copy(alpha = .8f), Offset(x0, y - s * .012f), Size((x1 - x0) * v / 4f, s * .024f), CornerRadius(s * .012f))
            for (d in 0..4) { val x = x0 + (x1 - x0) * d / 4f; drawLine(skin.trim.copy(alpha = .8f), Offset(x, y + s * .07f), Offset(x, y + s * (if (d % 2 == 0) .12f else .1f)), s * .015f, StrokeCap.Round) }
            val kx = x0 + (x1 - x0) * v / 4f; val kw = s * .12f; val kh = s * .2f
            drawRoundRect(Color.Black.copy(alpha = .4f), Offset(kx - kw / 2 + s * .015f, y - kh / 2 + s * .03f), Size(kw, kh), CornerRadius(s * .03f))
            drawRoundRect(chrome(y - kh / 2, y + kh / 2), Offset(kx - kw / 2, y - kh / 2), Size(kw, kh), CornerRadius(s * .03f))
            for (g in -2..2) drawLine(Color(0xFF59616E).copy(alpha = .7f), Offset(kx - kw * .3f, y + g * kh * .12f), Offset(kx + kw * .3f, y + g * kh * .12f), s * .008f)
        }
        FidgetKind.SPINNER -> {
            val r = s * .14f
            rotate(spin, c) {
                for (k2 in 0..2) { val a = (k2 * 120f - 90f) * PI.toFloat() / 180f; val p = c + Offset(cos(a) * r * 1.55f, sin(a) * r * 1.55f)
                    drawLine(Color.Black.copy(alpha = .3f), c + Offset(s * .02f, s * .03f), p + Offset(s * .02f, s * .03f), r * 1.3f, StrokeCap.Round) }
                for (k2 in 0..2) { val a = (k2 * 120f - 90f) * PI.toFloat() / 180f; val p = c + Offset(cos(a) * r * 1.55f, sin(a) * r * 1.55f)
                    drawLine(Brush.linearGradient(listOf(lerp(skin.cap, Color.White, .4f), skin.cap, lerp(skin.cap, Color.Black, .4f)), c - Offset(r, r), c + Offset(r * 2, r * 2)), c, p, r * 1.25f, StrokeCap.Round)
                    drawCircle(chrome(p.y - r * .5f, p.y + r * .5f), r * .48f, p); drawCircle(Color(0xFF3A3F48), r * .2f, p) }
                drawCircle(chrome(c.y - r * .7f, c.y + r * .7f), r * .7f, c)
                drawCircle(lerp(skin.cap, Color.Black, .2f), r * .4f, c)
            }
            drawCircle(Color.White.copy(alpha = .6f), r * .14f, c - Offset(r * .15f, r * .15f))
        }
        FidgetKind.KEY -> {
            val w = s * .44f; val sink = pressed * s * .035f; val tl = c - Offset(w / 2, w / 2)
            drawRoundRect(Color.Black.copy(alpha = .5f), tl + Offset(0f, s * .05f), Size(w, w), CornerRadius(s * .06f))
            drawRoundRect(lerp(skin.cap, Color.Black, .45f), tl + Offset(0f, s * .03f), Size(w, w), CornerRadius(s * .06f))
            val top = tl + Offset(w * .08f, w * .04f + sink); val tw = w * .84f
            drawRoundRect(Brush.verticalGradient(listOf(lerp(skin.cap, Color.White, .45f), lerp(skin.cap, Color.White, .2f)), top.y, top.y + tw * .9f), top, Size(tw, tw * .9f), CornerRadius(s * .05f))
            val m = top + Offset(tw / 2, tw * .45f)
            val star = Path().apply { for (k2 in 0 until 10) { val a = (-90f + k2 * 36f) * PI.toFloat() / 180f; val d = if (k2 % 2 == 0) tw * .2f else tw * .09f; val q = m + Offset(cos(a) * d, sin(a) * d); if (k2 == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
            drawPath(star, Color.White.copy(alpha = .9f))
        }
    }
}

// ==================== SCREEN ====================

@Composable
internal fun FidgetBoardGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FidgetBoardScreen(game, state, store, endless) }
}

private class FidgetMotion(n: Int) {
    /** Where each control is drawn: it eases towards its place. */
    val shown = FloatArray(n); val pressed = FloatArray(n); var spin = 0f; var spinSpeed = 0f; var frame by mutableLongStateOf(0L)
    val held = HashSet<Int>(); val dragging = HashMap<Int, Float>(); var flash = 0f; var spunAt = 0f
}

@Composable
private fun FidgetBoardScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FidgetState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !FidgetBoard.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: FidgetBoard.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    val voice = remember(session) { CalmVoice(store, 22_000_000L) }; val rng = remember(session) { Random(5) }
    val motion = remember(session, now.board) { FidgetMotion(8).also { m -> now.values.forEachIndexed { i, v -> m.shown[i] = v.toFloat() } } }
    var ticking by remember(session) { mutableStateOf(true) }
    var hint by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var waiting by remember(session) { mutableStateOf(false) }
    LaunchedEffect(hint) { if (hint != null) { ticking = true; delay(9000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }
    val ks = FidgetBoard.kinds(now.board)

    LaunchedEffect(ticking, motion) {
        if (!ticking) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val t = withFrameNanos { it }; val dt = ((t - last) / 1e9f).coerceIn(0f, .05f); last = t
            var moving = false
            for (i in 0 until 8) {
                val target = motion.dragging[i] ?: now.values.getOrElse(i) { 0 }.toFloat()
                val d = target - motion.shown[i]; if (abs(d) > .002f) { motion.shown[i] += d * (1f - kotlin.math.exp(-dt * 22f)); moving = true } else motion.shown[i] = target
                val p = if (i in motion.held) 1f else 0f; val dp = p - motion.pressed[i]; if (abs(dp) > .01f) { motion.pressed[i] += dp * (1f - kotlin.math.exp(-dt * 30f)); moving = true } else motion.pressed[i] = p
            }
            if (abs(motion.spinSpeed) > 4f) {
                motion.spin += motion.spinSpeed * dt; motion.spinSpeed *= kotlin.math.exp(-dt * .55f); moving = true
                // A soft tick every third of a turn, louder when it is fast.
                if (abs(motion.spin - motion.spunAt) >= 120f) { motion.spunAt = motion.spin; voice.play("fid_spin.wav", 0, (abs(motion.spinSpeed) / 1400f).coerceIn(.15f, .7f)) }
            } else motion.spinSpeed = 0f
            motion.flash = (motion.flash - dt * 1.2f).coerceAtLeast(0f); if (motion.flash > 0f) moving = true
            motion.frame = t
            if (!moving && hint == null && motion.held.isEmpty()) { ticking = false; break }
        }
    }

    fun patternDone() {
        motion.flash = 1f; ticking = true; hint = null; waiting = true
        store.playClip("calm_goal.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val s = FidgetBoard.advance(now)
        if (FidgetBoard.won(s)) { now = s; finished = true; shout("All set!"); scope.launch { delay(900); store.playClip("calm_win.wav", 0, .7f); delay(500); store.recordVaultWin(game, s.touches, "Level $level done!", FidgetBoard.stars(s)) } }
        else { if (endless) store.updateVaultBestScore(game, s.done); shout(if (endless) "${s.done} patterns" else "Pattern ${s.done} done"); scope.launch { delay(800); now = s; waiting = false } }
    }
    fun change(i: Int, v: Int) {
        if (finished) return
        val before = now; now = FidgetBoard.set(now, i, v); ticking = true
        if (hint?.first == i && now.values[i] == now.target[i]) hint = null
        if (!waiting && FidgetBoard.patternDone(now) && !FidgetBoard.patternDone(before)) patternDone()
    }
    fun sound(k: FidgetKind, v: Int, down: Boolean = true) {
        when (k) {
            FidgetKind.TOGGLE -> voice.play(if (v == 1) "fid_toggle_on.wav" else "fid_toggle_off.wav", 0, .85f, force = true)
            FidgetKind.ROCKER -> voice.play("fid_rocker.wav", if (v == 1) 0 else -2, .85f, force = true)
            FidgetKind.BUTTON -> voice.play(if (down) "fid_button_down.wav" else "fid_button_up.wav", 0, .85f, force = true)
            FidgetKind.CLICKER -> voice.play("fid_pen.wav", if (v == 1) 0 else -3, .9f, force = true)
            FidgetKind.KEY -> voice.play("fid_key.wav", if (down) 0 else 4, if (down) .85f else .5f, force = true)
            FidgetKind.DIAL -> voice.play(voice.pick("fid_dial", 2, rng), v - 3, .7f)
            FidgetKind.SLIDER -> voice.play("fid_slide.wav", v * 2 - 4, .7f)
            FidgetKind.SPINNER -> {}
        }
        haptic.performHapticFeedback(if (k == FidgetKind.TOGGLE || k == FidgetKind.ROCKER || k == FidgetKind.CLICKER) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
    }

    GameTable(
        ratio = { _ -> .6f },
        top = { m, _ ->
            val need = FidgetBoard.needed(now); val got = FidgetBoard.matched(now)
            if (endless) GoalCard(m, "Endless  ·  ${FidgetBoard.BoardNames[now.board]} board", "$got of $need set", got / need.coerceAtLeast(1).toFloat(), "${now.done}", "patterns") { CalmPacePills(now.pace) { p -> store.playTap(); now = FidgetBoard.nextPattern(now.copy(pace = p)); hint = null } }
            else GoalCard(m, "Level $level  ·  Pattern ${(now.done + 1).coerceAtMost(now.goal)} of ${now.goal}", "$got of $need set", got / need.coerceAtLeast(1).toFloat(), "${now.done}/${now.goal}", "done")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); hint = FidgetBoard.hint(now); if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { ToolTile(it, Icons.Rounded.Dashboard, FidgetBoard.BoardNames[(now.board + 1) % 3], ready = !finished) { store.playClip("fid_toggle_on.wav", -5, .6f); val b = (now.board + 1) % 3; now = FidgetBoard.nextPattern(now.copy(board = b, values = List(8) { 0 }, target = List(8) { -1 })); hint = null } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        val skin = fidgetSkin(now.board, dark)
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A ${FidgetBoard.BoardNames[now.board]} fidget board with " + ks.joinToString { it.word } + ". Lamps show the pattern to set." }
                    .pointerInput(session, now.board) {
                        awaitPointerEventScope {
                            val grab = HashMap<PointerId, Int>(); val startAngle = HashMap<PointerId, Float>(); val startValue = HashMap<PointerId, Float>(); val moved = HashMap<PointerId, Boolean>(); val lastPos = HashMap<PointerId, Pair<Offset, Long>>()
                            while (true) {
                                val e = awaitPointerEvent(); val lay = FidgetLay(Size(size.width.toFloat(), size.height.toFloat()))
                                for (ch in e.changes) {
                                    val id = ch.id
                                    if (ch.changedToDown()) {
                                        val i = lay.at(ch.position) ?: continue; val k = ks[i]; grab[id] = i; moved[id] = false; lastPos[id] = ch.position to ch.uptimeMillis; ticking = true
                                        val rect = lay.plate(i); val c = rect.center + Offset(rect.width * .06f, rect.height * .04f)
                                        when (k) {
                                            FidgetKind.TOGGLE, FidgetKind.ROCKER, FidgetKind.CLICKER, FidgetKind.BUTTON -> { motion.held += i; val v = 1 - now.values[i]; change(i, v); sound(k, v) }
                                            FidgetKind.KEY -> { motion.held += i; now = FidgetBoard.set(now, i, 0); sound(k, 0) }
                                            FidgetKind.DIAL -> { startAngle[id] = atan2(ch.position.y - c.y, ch.position.x - c.x); startValue[id] = motion.shown[i]; motion.dragging[i] = motion.shown[i] }
                                            FidgetKind.SLIDER -> { motion.dragging[i] = motion.shown[i] }
                                            FidgetKind.SPINNER -> { motion.spinSpeed *= .6f }
                                        }
                                        ch.consume()
                                    } else if (ch.pressed) {
                                        val i = grab[id] ?: continue; val k = ks[i]; val rect = lay.plate(i); val c = rect.center + Offset(rect.width * .06f, rect.height * .04f)
                                        val (p0, t0) = lastPos[id] ?: (ch.position to ch.uptimeMillis)
                                        if ((ch.position - p0).getDistance() > 2f) moved[id] = true
                                        when (k) {
                                            FidgetKind.DIAL -> { val a = atan2(ch.position.y - c.y, ch.position.x - c.x); var d = a - startAngle[id]!!; if (d > PI) d -= 2 * PI.toFloat(); if (d < -PI) d += 2 * PI.toFloat()
                                                startAngle[id] = a; val nv = (motion.dragging[i]!! + d * 180f / PI.toFloat() / (270f / 7f)).coerceIn(0f, 7f); val old = motion.dragging[i]!!.roundToInt(); motion.dragging[i] = nv
                                                if (nv.roundToInt() != old) { change(i, nv.roundToInt()); sound(k, nv.roundToInt()) } }
                                            FidgetKind.SLIDER -> { val x0 = rect.left + rect.width * .2f; val x1 = rect.right - rect.width * .14f; val nv = ((ch.position.x - x0) / (x1 - x0) * 4f).coerceIn(0f, 4f); val old = motion.dragging[i]!!.roundToInt(); motion.dragging[i] = nv
                                                if (nv.roundToInt() != old) { change(i, nv.roundToInt()); sound(k, nv.roundToInt()) } }
                                            FidgetKind.SPINNER -> { val r0 = p0 - c; val r1 = ch.position - c; val da = (atan2(r1.y, r1.x) - atan2(r0.y, r0.x)).let { if (it > PI) it - 2 * PI.toFloat() else if (it < -PI) it + 2 * PI.toFloat() else it }
                                                val dt = ((ch.uptimeMillis - t0) / 1000f).coerceAtLeast(1f / 120f); motion.spin += da * 180f / PI.toFloat(); motion.spinSpeed = (motion.spinSpeed * .5f + da * 180f / PI.toFloat() / dt * .5f).coerceIn(-2400f, 2400f) }
                                            else -> {}
                                        }
                                        lastPos[id] = ch.position to ch.uptimeMillis; ticking = true; ch.consume()
                                    } else {
                                        val i = grab.remove(id) ?: continue; val k = ks[i]; motion.held -= i
                                        when (k) {
                                            FidgetKind.BUTTON, FidgetKind.KEY -> sound(k, now.values[i], down = false)
                                            FidgetKind.DIAL -> { motion.dragging.remove(i); if (moved[id] != true) { val v = (now.values[i] + 1) % 8; change(i, v); sound(k, v) } }
                                            FidgetKind.SLIDER -> { motion.dragging.remove(i); if (moved[id] != true) { val x0 = lay.plate(i).left + lay.plate(i).width * .2f; val x1 = lay.plate(i).right - lay.plate(i).width * .14f; val v = ((ch.position.x - x0) / (x1 - x0) * 4f).roundToInt().coerceIn(0, 4); if (v != now.values[i]) { change(i, v); sound(k, v) } } }
                                            FidgetKind.SPINNER -> if (abs(motion.spinSpeed) > 300f) { now = FidgetBoard.spun(now, 1); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                            else -> {}
                                        }
                                        ticking = true
                                    }
                                }
                            }
                        }
                    }
            ) {
                motion.frame; val lay = FidgetLay(size); val pulse = .5f + .5f * sin(motion.frame / 1e9f * 6f)
                drawFidgetBoard(skin)
                for (i in 0 until 8) { val rect = lay.plate(i); drawFidgetPlate(rect, skin, now.board)
                    drawFidgetControl(rect, ks[i], motion.shown[i], motion.pressed[i], motion.spin, skin, dark)
                    drawFidgetTarget(rect, ks[i], now.target[i], now.values[i], motion.flash, hint?.first == i, pulse) }
            }
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint?.second, hint?.let { FidgetBoard.slot(it.first).second < 2 } ?: false) { hint = null }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.fidgetDemo(board: Int, values: List<Float>, target: List<Int> = List(8) { -1 }, spin: Float = 0f, pressed: Int = -1, only: List<Int> = (0 until 8).toList()) {
    val w = min(size.width, size.height * .6f); val h = w / .6f
    translate((size.width - w) / 2f, (size.height - h) / 2f) {
        val sz = Size(w, h); val lay = FidgetLay(sz); val skin = fidgetSkin(board, Look.dark); val ks = FidgetBoard.kinds(board)
        drawFidgetBoard(skin, sz)
        for (i in only) { val r = lay.plate(i); drawFidgetPlate(r, skin, board); drawFidgetControl(r, ks[i], values[i], if (i == pressed) 1f else 0f, spin, skin, Look.dark); drawFidgetTarget(r, ks[i], target[i], values[i].roundToInt(), 0f, false, 0f) }
    }
}

internal val FidgetBoardCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = min(size.width, size.height) * .9f; val skin = fidgetSkin(0, false)
    translate((size.width - u) / 2f, (size.height - u) / 2f) {
        drawRoundRect(Brush.linearGradient(skin.board, Offset.Zero, Offset(u, u)), Offset.Zero, Size(u, u), CornerRadius(u * .08f))
        val cells = listOf(Rect(u * .06f, u * .06f, u * .48f, u * .48f) to FidgetKind.TOGGLE, Rect(u * .52f, u * .06f, u * .94f, u * .48f) to FidgetKind.DIAL, Rect(u * .06f, u * .52f, u * .48f, u * .94f) to FidgetKind.BUTTON, Rect(u * .52f, u * .52f, u * .94f, u * .94f) to FidgetKind.SPINNER)
        for ((r, k) in cells) { drawFidgetPlate(r, skin, 0); drawFidgetControl(r, k, when (k) { FidgetKind.TOGGLE -> 1f; FidgetKind.DIAL -> 5f; FidgetKind.BUTTON -> 1f; else -> 0f }, 0f, 20f, skin, false) }
    }
}

internal val FidgetBoardGuide = arcadeGuide(
    GuidePage("Flick, press and turn", "Every switch, button and dial clicks the way it should. Play with them as much as you like.", 3f) { t, _ ->
        val k = (t / .75f).toInt(); val vals = listOf(if (k % 2 == 1) 1f else 0f, if (k >= 2) 1f else 0f, calmEase(t, .3f, 2.2f) * 5f, calmEase(t, 1f, 2.6f) * 3f, if (k % 2 == 0) 1f else 0f, 0f, if (k >= 3) 1f else 0f, 0f)
        fidgetDemo(0, vals, spin = t * 240f, pressed = if (k % 2 == 0) 4 else -1)
    },
    GuidePage("Match the lamps", "A lamp beside a control shows what it should be: I for on, O for off, dots for a dial or slider.", 3.2f) { t, _ ->
        val k = calmEase(t, .4f, 2.4f); fidgetDemo(0, listOf(if (t > .8f) 1f else 0f, 0f, k * 3f, 0f, 0f, 0f, 0f, 0f), listOf(1, 0, 3, -1, -1, -1, -1, -1))
    },
    GuidePage("Lamps turn green", "When every lamp is green the pattern is done and a new one lights up.", 3f) { t, _ ->
        fidgetDemo(2, listOf(4f, 2f, 3f, 1f, 1f, 0f, 1f, 0f), listOf(4, 2, if (t > 1.2f) 3 else -1, -1, 1, -1, -1, -1), spin = t * 90f)
    },
    GuidePage("Three boards", "Switch between walnut, pastel and studio boards. Endless brings pattern after pattern.", 3f) { t, _ ->
        val b = (t / 1f).toInt().coerceIn(0, 2); fidgetDemo(b, List(8) { if (it % 3 == 0) 1f else 0f }, spin = t * 120f)
    }
)
