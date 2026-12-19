package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== BALLOONS ====================

private val BalloonColours = listOf(Color(0xFFFF4D5E), Color(0xFFFF9B2F), Color(0xFFFFD23A), Color(0xFF4CC764), Color(0xFF3E9BF2), Color(0xFF9A63F0), Color(0xFFFF78C0))

/** The rubber skin: an egg, wider at the top, with a little knot underneath. [r] is half its width. */
private fun balloonSkin(c: Offset, r: Float): Path = Path().apply {
    val top = c.y - r * 1.16f; val bottom = c.y + r * 1.02f
    moveTo(c.x, bottom)
    cubicTo(c.x - r * .5f, bottom - r * .08f, c.x - r * 1.02f, c.y + r * .42f, c.x - r * 1.0f, c.y - r * .14f)
    cubicTo(c.x - r * .98f, c.y - r * .82f, c.x - r * .56f, top, c.x, top)
    cubicTo(c.x + r * .56f, top, c.x + r * .98f, c.y - r * .82f, c.x + r * 1.0f, c.y - r * .14f)
    cubicTo(c.x + r * 1.02f, c.y + r * .42f, c.x + r * .5f, bottom - r * .08f, c.x, bottom)
    close()
}

/** A shiny balloon with its middle at [c], [r] half its width, and what is printed on it. */
private fun DrawScope.drawBalloonBody(b: BalloonRide, c: Offset, r: Float, ink: TextMeasurer?) {
    val col = BalloonColours[b.colour.mod(BalloonColours.size)]; val skin = balloonSkin(c, r)
    drawPath(skin, com.topgames.ui.SafeBrush.radialGradient(0f to lerp(col, Color.White, .55f), .35f to lerp(col, Color.White, .12f), .8f to col, 1f to lerp(col, Color.Black, .28f), center = c - Offset(r * .38f, r * .5f), radius = r * 1.75f))
    // The far side is a little darker, and light shines through the rubber at the bottom right.
    drawPath(skin, com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Transparent, lerp(col, Color(0xFF2A0A30), .45f).copy(alpha = .55f)), c - Offset(r * .25f, r * .35f), r * 1.45f))
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .45f).copy(alpha = .55f), Color.Transparent), c + Offset(r * .48f, r * .55f), r * .45f), c + Offset(r * .1f, r * .2f), Size(r * .8f, r * .7f))
    // What is printed on it, in white rubber paint.
    if (ink != null && b.kind != 0) {
        val pc = c + Offset(0f, -r * .08f)
        when (b.kind) {
            1 -> { drawPath(toyShapePath(b.value, pc + Offset(r * .03f, r * .05f), r * .5f), Color.Black.copy(alpha = .14f)); drawPath(toyShapePath(b.value, pc, r * .5f), Color.White.copy(alpha = .95f))
                drawPath(toyShapePath(b.value, pc, r * .5f), lerp(col, Color.Black, .3f).copy(alpha = .3f), style = Stroke(r * .035f)) }
            else -> { val t = Balloon.name(b.kind, b.value); val px = if (t.length > 1) r * .95f else r * 1.15f
                matchText(ink, t, pc + Offset(r * .03f, r * .05f), px, Color.Black.copy(alpha = .16f)); matchText(ink, t, pc, px, Color.White) }
        }
    }
    // The shine: a long soft window reflection and a small bright dot.
    rotate(-28f, c - Offset(r * .45f, r * .52f)) { drawOval(Color.White.copy(alpha = .62f), c - Offset(r * .45f, r * .52f) - Offset(r * .12f, r * .3f), Size(r * .24f, r * .6f)) }
    drawCircle(Color.White.copy(alpha = .8f), r * .07f, c - Offset(r * .2f, r * .82f))
    drawPath(skin, lerp(col, Color(0xFF2A0A30), .5f).copy(alpha = .35f), style = Stroke(r * .03f))
    // The knot.
    val k = Offset(c.x, c.y + r * 1.02f)
    drawPath(toyRounded(listOf(k + Offset(-r * .13f, r * .17f), k + Offset(0f, -r * .02f), k + Offset(r * .13f, r * .17f)), .25f), lerp(col, Color.Black, .22f))
}

/** A balloon flying, popping, or waiting. Kept as a picture so a sky full of them stays light. */
private class BalloonFloat(val ride: BalloonRide, var x: Float, var y: Float, val phase: Float, val size: Float, val drift: Float)

/** The pieces of a popped balloon: a flash ring and rubber scraps that tumble down. */
private class BalloonBurst(val at: Offset, val colour: Color, val r: Float, val right: Boolean, var born: Long = 0L, val count: Int = 0)

private class BalloonLay(val size: Size, val wide: Boolean) {
    val r = min(size.width * (if (wide) .062f else .095f), size.height * .075f)
    val sign = Offset(size.width / 2f, size.height * (if (wide) .17f else .13f))
    val signW = min(size.width * (if (wide) .3f else .44f), size.height * .3f); val signH = signW * .62f
    val grass = size.height * .9f
    fun at(b: BalloonFloat) = Offset(b.x * size.width + sin(b.phase + b.y * 7f) * r * .25f * b.drift, b.y * size.height)
    fun rOf(b: BalloonFloat) = r * b.size
}

// ==================== THE FAIR ====================

/** The sky over the fair, the hills, a striped tent and the bunting. Still, so it is drawn once and kept. */
private fun DrawScope.drawBalloonSky(dark: Boolean, lay: BalloonLay) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1B1D4E), Color(0xFF3A3477), Color(0xFF6B4A8E)) else listOf(Color(0xFF7FCBFA), Color(0xFFBDE6FF), Color(0xFFFFF1D6)), 0f, h))
    if (dark) {
        for (k in 0 until 46) { val p = Offset(w * scatter(k, 31), h * .62f * scatter(k, 37)); val s = min(w, h) * (.002f + .004f * scatter(k, 41))
            drawCircle(Color(0xFFFFF4D0).copy(alpha = .45f + .5f * scatter(k, 43)), s, p) }
        val m = Offset(w * .82f, h * .3f); val mr = min(w, h) * .055f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55FFF4D0), Color.Transparent), m, mr * 3f), mr * 3f, m)
        drawCircle(Color(0xFFFFF4D0), mr, m); drawCircle(Color(0xFF3A3477), mr * .85f, m + Offset(mr * .45f, -mr * .25f))
    } else {
        val sun = Offset(w * .84f, h * .3f); val sr = min(w, h) * .06f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x88FFF2B0), Color.Transparent), sun, sr * 3.2f), sr * 3.2f, sun)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF8C8), Color(0xFFFFD23F)), sun - Offset(sr * .3f, sr * .3f), sr * 1.3f), sr, sun)
    }
    // Far hills, then near hills.
    fun hill(top: Float, amp: Float, k: Float, col: Color) = drawPath(Path().apply { moveTo(0f, h); for (i in 0..30) { val x = w * i / 30f; lineTo(x, top - amp * (.5f + .5f * sin(i * k + 1.3f))) }; lineTo(w, h); close() }, col)
    hill(h * .8f, h * .07f, .35f, if (dark) Color(0xFF2F3A6A) else Color(0xFFA9DDB0))
    // A striped tent on the far hill.
    val tc = Offset(w * .2f, h * .755f); val tw = min(w, h) * .2f; val th = tw * .7f
    drawToyShadow(tc + Offset(0f, th * .02f), tw * 1.2f, th * .12f, .18f)
    val body = Path().apply { moveTo(tc.x - tw * .5f, tc.y); lineTo(tc.x - tw * .42f, tc.y - th * .45f); lineTo(tc.x + tw * .42f, tc.y - th * .45f); lineTo(tc.x + tw * .5f, tc.y); close() }
    val roof = Path().apply { moveTo(tc.x - tw * .5f, tc.y - th * .42f); quadraticTo(tc.x - tw * .2f, tc.y - th * .7f, tc.x, tc.y - th); quadraticTo(tc.x + tw * .2f, tc.y - th * .7f, tc.x + tw * .5f, tc.y - th * .42f); close() }
    val red = if (dark) Color(0xFFB8384A) else Color(0xFFFF5A6E); val cream = if (dark) Color(0xFFC9B8D8) else Color(0xFFFFF6E9)
    drawPath(body, cream); drawPath(roof, cream)
    clipRect(tc.x - tw * .5f, tc.y - th * 1.1f, tc.x + tw * .5f, tc.y) {
        for (i in -3..3) { val x = tc.x + i * tw * .14f; val p = Path().apply { moveTo(tc.x, tc.y - th); lineTo(x - tw * .035f, tc.y); lineTo(x + tw * .035f, tc.y); close() }
            drawPath(Path().apply { op(p, Path().apply { addPath(body); addPath(roof) }, PathOperation.Intersect) }, red) }
    }
    drawPath(Path().apply { moveTo(tc.x - tw * .08f, tc.y); quadraticTo(tc.x, tc.y - th * .45f, tc.x + tw * .08f, tc.y); close() }, Color(0xFF5A2A3A).copy(alpha = .7f))
    drawLine(Color(0xFF6B4A3A), tc - Offset(0f, th), tc - Offset(0f, th * 1.22f), tw * .02f)
    drawPath(Path().apply { moveTo(tc.x, tc.y - th * 1.22f); lineTo(tc.x + tw * .14f, tc.y - th * 1.15f); lineTo(tc.x, tc.y - th * 1.08f); close() }, Color(0xFFFFC23D))
    hill(h * .9f, h * .05f, .5f, if (dark) Color(0xFF26514A) else Color(0xFF7CCB62))
    // Grass tufts along the front.
    val g = if (dark) Color(0xFF1E4038) else Color(0xFF5DB04A)
    for (i in 0 until 26) { val x = w * (i + .5f) / 26f; val y = h * (.93f + .05f * scatter(i, 7)); val s = min(w, h) * .018f
        drawPath(Path().apply { moveTo(x - s, y + s); quadraticTo(x - s * .2f, y - s * .6f, x - s * .4f, y - s * 1.6f); quadraticTo(x + s * .1f, y - s * .4f, x + s, y + s); close() }, g) }
}

/** The sign that shows what to pop, hanging from the bunting. [flip] 0..1 turns it over to the next target. */
private fun DrawScope.drawBalloonSign(s: BalloonState, lay: BalloonLay, ink: TextMeasurer, t: Float, flip: Float, shownTarget: Int?, glow: Float) {
    val c = lay.sign; val w = lay.signW; val h = lay.signH; val swing = sin(t * 1.6f) * 2.2f
    val wood = if (Look.dark) Color(0xFFB07A4E) else Color(0xFFE9B97A)
    rotate(swing, c - Offset(0f, h * .9f)) {
        // Ropes up to the bunting.
        for (side in listOf(-1, 1)) drawLine(Color(0xFF6B4A3A), c + Offset(side * w * .3f, -h * .5f), c + Offset(side * w * .18f, -h * 1.05f), w * .012f, StrokeCap.Round)
        val sx = abs(cos(flip * PI.toFloat())).coerceAtLeast(.04f)
        scale(sx, 1f, c) {
            val tl = c - Offset(w / 2f, h / 2f)
            drawRoundRect(Color.Black.copy(alpha = .2f), tl + Offset(w * .02f, h * .06f), Size(w, h), CornerRadius(h * .2f))
            drawRoundRect(Brush.verticalGradient(listOf(lerp(wood, Color.White, .22f), wood, lerp(wood, Color.Black, .14f)), tl.y, tl.y + h), tl, Size(w, h), CornerRadius(h * .2f))
            for (i in 1..3) drawLine(lerp(wood, Color.Black, .12f).copy(alpha = .4f), tl + Offset(w * .08f, h * i / 4f), tl + Offset(w * .92f, h * i / 4f + h * .02f), h * .012f)
            val inner = tl + Offset(w * .06f, h * .1f); val isz = Size(w * .88f, h * .62f)
            drawRoundRect(Color(0xFFFFF8EC), inner, isz, CornerRadius(h * .14f))
            drawRoundRect(lerp(wood, Color.Black, .25f).copy(alpha = .35f), inner, isz, CornerRadius(h * .14f), style = Stroke(h * .02f))
            if (glow > 0f) drawRoundRect(Look.Honey.copy(alpha = glow), tl - Offset(h * .04f, h * .04f), Size(w + h * .08f, h * 1.08f), CornerRadius(h * .24f), style = Stroke(h * .06f))
            // The target: a balloon of the colour, or a balloon with the shape, number or letter.
            val v = shownTarget
            if (v != null) {
                val pc = inner + Offset(isz.width / 2f, isz.height * .5f); val pr = isz.height * .34f
                when (s.kind) {
                    0 -> { drawBalloonBody(BalloonRide(0, v, v), pc + Offset(0f, -pr * .1f), pr, null); drawLine(Color(0xFF8A7A8A), pc + Offset(0f, pr * .95f), pc + Offset(pr * .1f, pr * 1.3f), pr * .05f) }
                    1 -> drawToySticker(v, pc, pr * 1.05f, Color(0xFF9A63F0))
                    else -> { val txt = Balloon.name(s.kind, v); matchText(ink, txt, pc + Offset(pr * .05f, pr * .08f), pr * 2.1f, Color.Black.copy(alpha = .12f)); matchText(ink, txt, pc, pr * 2.1f, Color(0xFF7A3E8E)) }
                }
            }
            // Dots under the picture: one for each balloon to pop, filled as they go.
            val n = s.need; val dr = min(h * .075f, w * .7f / (n * 2.6f)); val y = tl.y + h * .86f
            for (i in 0 until n) { val x = c.x + (i - (n - 1) / 2f) * dr * 2.7f; val on = flip < .5f && i < s.got
                drawCircle(Color.Black.copy(alpha = .15f), dr, Offset(x, y + dr * .15f))
                drawCircle(if (on) Color(0xFFFFC93C) else lerp(wood, Color.White, .45f), dr, Offset(x, y))
                if (on) drawCircle(Color.White.copy(alpha = .6f), dr * .35f, Offset(x - dr * .3f, y - dr * .3f)) }
        }
    }
}

/** A balloon's string, swaying under it. */
private fun DrawScope.drawBalloonString(c: Offset, r: Float, t: Float, phase: Float, dark: Boolean) {
    val k = c + Offset(0f, r * 1.18f); val len = r * 1.9f; val sw = sin(t * 2.4f + phase) * r * .22f
    val p = Path().apply { moveTo(k.x, k.y); cubicTo(k.x + sw, k.y + len * .33f, k.x - sw, k.y + len * .66f, k.x + sw * .6f, k.y + len) }
    drawPath(p, (if (dark) Color(0xFFE8DDF0) else Color(0xFF7A6A80)).copy(alpha = .75f), style = Stroke(r * .035f, cap = StrokeCap.Round))
}

private fun DrawScope.drawBalloonBurst(b: BalloonBurst, k: Float, ink: TextMeasurer? = null) {
    // The count pops out of the balloon in a little badge: it springs up big, settles, floats and fades.
    if (b.count > 0 && ink != null) {
        val grow = if (k < .22f) { val q = k / .22f; 1f + 2.2f * (q - 1f) * (q - 1f) * (q - 1f) + 1.2f * (q - 1f) * (q - 1f) } else 1f
        val a = 1f - calmEase(k, .72f, 1f); val c = b.at - Offset(0f, b.r * (.1f + .9f * calmEase(k, 0f, 1f))); val br = b.r * .5f * grow.coerceAtLeast(0f)
        if (br > 1f) {
            drawCircle(Color.Black.copy(alpha = .2f * a), br * 1.05f, c + Offset(0f, br * .14f))
            drawCircle(Color.White.copy(alpha = a), br, c); drawCircle(b.colour.copy(alpha = a), br, c, style = Stroke(br * .16f))
            matchText(ink, "${b.count}", c + Offset(0f, br * .04f), br * 1.25f, lerp(b.colour, Color(0xFF2A1844), .55f).copy(alpha = a))
        }
    }
    // A quick white ring, then rubber scraps that fly out and tumble down.
    val ring = calmEase(k, 0f, .35f)
    if (k < .45f) drawCircle(Color.White.copy(alpha = .7f * (1f - ring)), b.r * (.7f + ring * .9f), b.at, style = Stroke(b.r * .12f * (1f - ring) + 1f))
    for (i in 0 until 7) {
        val a = i * 2f * PI.toFloat() / 7f + (if (b.right) .3f else 0f); val v = b.r * (1.1f + .5f * scatter(i, 3))
        val p = b.at + Offset(cos(a) * v * calmEase(k, 0f, .5f), sin(a) * v * calmEase(k, 0f, .5f) + b.r * 1.4f * k * k)
        rotate(k * 400f * (if (i % 2 == 0) 1 else -1) + i * 50f, p) {
            drawPath(Path().apply { moveTo(p.x - b.r * .14f, p.y); quadraticTo(p.x, p.y - b.r * .12f, p.x + b.r * .14f, p.y); quadraticTo(p.x, p.y + b.r * .05f, p.x - b.r * .14f, p.y) }, b.colour.copy(alpha = (1f - calmEase(k, .55f, 1f))))
        }
    }
}

// ==================== SCREEN ====================

@Composable
internal fun BalloonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BalloonBoard(game, state, store, endless) }
}

@Composable
private fun BalloonBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BalloonState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Balloon.won(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (Balloon.won(it)) Balloon.next(it, Random.nextInt(1, 1_000_000)) else it } ?: Balloon.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val ink = rememberTextMeasurer(); val sprites = remember(session) { MatchSprites() }
    var frame by remember(session) { mutableLongStateOf(0L) }; val start = remember(session) { calmNanos() }
    val floats = remember(session) { mutableListOf<BalloonFloat>() }; val bursts = remember(session) { mutableListOf<BalloonBurst>() }
    val flip = remember(session) { Animatable(0f) }; var shown by remember(session) { mutableStateOf(Balloon.target(now)) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var hintOn by remember(session) { mutableStateOf<BalloonRide?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var grown by remember(session) { mutableStateOf(false) }
    var boardSize by remember(session) { mutableStateOf(Size.Zero) }
    val rng = remember(session) { Random(calmNanos().toInt()) }; val voice = remember(session) { CalmVoice(store, 20_000_000L) }

    /** Lets one balloon go from below the grass, in a lane away from the others. */
    fun letGo(y: Float = 1.12f) {
        val (s2, ride) = Balloon.release(now); now = s2
        val lanes = (0 until 6).map { .12f + .76f * it / 5f }
        val x = lanes.maxByOrNull { lx -> floats.filter { abs(it.y - y) < .35f }.minOfOrNull { abs(it.x - lx) } ?: 1f }!! + (rng.nextFloat() - .5f) * .06f
        floats += BalloonFloat(ride, x, y, rng.nextFloat() * 6.28f, .9f + rng.nextFloat() * .22f, .6f + rng.nextFloat() * .8f)
    }
    LaunchedEffect(session) {
        // The sky starts with balloons already up, so there is something to pop at once.
        val first = Balloon.crowd(now) - 1; repeat(first) { letGo(.98f - it * .62f / (first - 1).coerceAtLeast(1)) }
        var last = withFrameNanos { it }; var nextAt = last
        while (true) {
            val t = withFrameNanos { it }; val dt = ((t - last) / 1e9f).coerceIn(0f, .05f); last = t
            val sp = Balloon.speed(now)
            for (b in floats) b.y -= sp * dt * (1.1f - .2f * b.size)
            floats.removeAll { it.y < -.2f }
            for (b in bursts) if (b.born == 0L) b.born = t
            bursts.removeAll { t - it.born > 900_000_000L }
            // A new balloon now and then; sooner when the sky is getting empty.
            val crowd = Balloon.crowd(now)
            if (floats.size < crowd && t >= nextAt && !finished) { letGo(); nextAt = t + ((if (floats.size < crowd / 2 + 1) .55e9f else 1.5e9f) / (sp / .09f)).toLong() }
            if (hintOn != null && floats.none { it.ride == hintOn }) hintOn = floats.filter { Balloon.isTarget(now, it.ride) && it.y > .25f }.maxByOrNull { it.y }?.ride
            frame = t
        }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; hintOn = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }

    fun popAt(p: Offset, lay: BalloonLay) {
        if (finished) return
        val b = floats.filter { val c = lay.at(it); val r = lay.rOf(it); (p - c).let { d -> abs(d.x) < r * 1.2f && d.y > -r * 1.4f && d.y < r * 1.5f } }.minByOrNull { (p - lay.at(it)).getDistance() } ?: return
        val c = lay.at(b); val r = lay.rOf(b); val col = BalloonColours[b.ride.colour.mod(BalloonColours.size)]
        val s = now; val good = Balloon.isTarget(s, b.ride); val s2 = Balloon.pop(s, b.ride); now = s2
        floats.remove(b); bursts += BalloonBurst(c, col, r, rng.nextBoolean(), count = if (!good) 0 else if (s2.step > s.step) s.need else s2.got)
        if (hintOn == b.ride) hintOn = null
        voice.play(voice.pick("balloon_pop", 4, rng), rng.nextInt(-1, 2), if (good) .9f else .6f, force = true)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (!good) { sparks.burst(c, col, r * .5f, 6, .6f); return }
        sparks.totConfetti(c, r * .45f, 2)
        val count = if (s2.step > s.step) s.need else s2.got
        scope.launch { delay(90); store.playClip("tot_tone_${count.coerceIn(1, 8)}.wav", 0, .55f) }
        if (s2.step > s.step) {
            hint = null; hintOn = null
            if (Balloon.won(s2)) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                shout(listOf("Hooray!", "Well done!", "Pop pop pop!")[s2.popped % 3])
                scope.launch { delay(250); store.playClip("tot_tada.wav", 0, .7f); sparks.totConfetti(lay.sign, lay.r * .8f, 4); sparks.totConfetti(Offset(lay.size.width * .25f, lay.size.height * .5f), lay.r * .7f, 3); sparks.totConfetti(Offset(lay.size.width * .75f, lay.size.height * .5f), lay.r * .7f, 3) }
                if (endless) scope.launch {
                    store.updateVaultBestScore(game, s2.done + 1); delay(900)
                    if (Balloon.won(now) && now.done == s2.done && now.seed == s2.seed) { now = Balloon.next(s2, Random.nextInt(1, 1_000_000)); flip.snapTo(0f); flip.animateTo(.5f, tween(220)); shown = Balloon.target(now); store.playClip("tot_flip.wav", 0, .6f); flip.animateTo(1f, tween(260, easing = FastOutSlowInEasing)); flip.snapTo(0f) }
                } else if (!finished) { finished = true; scope.launch { delay(1100); store.recordVaultWin(game, Balloon.total(s2) * 10, "All popped!", if (s2.hints == 0) 3 else 2) } }
            } else {
                shout(listOf("Yes!", "Super!", "Great popping!")[s2.step % 3]); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    delay(200); store.playClip("tot_star.wav", 0, .55f); sparks.totConfetti(lay.sign, lay.r * .6f, 3)
                    flip.snapTo(0f); flip.animateTo(.5f, tween(240)); shown = Balloon.target(now); store.playClip("tot_flip.wav", 0, .6f)
                    flip.animateTo(1f, tween(280, easing = FastOutSlowInEasing)); flip.snapTo(0f)
                }
            }
        }
    }

    GameTable(
        ratio = { wide -> if (wide) 1.25f else .74f },
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless  ·  Round ${now.done + 1}", "${if (Balloon.won(now)) now.need else now.got} of ${now.need} popped", if (Balloon.won(now)) 1f else now.got / now.need.toFloat(), "${now.done + if (Balloon.won(now)) 1 else 0}", "rounds")
            else GoalCard(m, "Level $level  ·  Match the sign", "${Balloon.poppedRight(now)} of ${Balloon.total(now)} popped", Balloon.progress(now), "${Balloon.total(now)}", "to pop")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = hint == null && !Balloon.won(now)) {
                    store.playTap(); hint = Balloon.hint(now)
                    hintOn = floats.filter { Balloon.isTarget(now, it.ride) && it.y > .2f }.maxByOrNull { it.y }?.ride
                    if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            // The fair: drawn once and kept until the size or the time of day changes.
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize()) {
                val img = sprites.get("sky$dark", size.width.toInt(), size.height.toInt()) { drawBalloonSky(dark, BalloonLay(size, wide)) }
                putSprite(img, center, size.width, size.height)
            }
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "Balloons float up into the sky. The sign shows which to pop: " + (Balloon.target(now)?.let { Balloon.name(now.kind, it) } ?: "all done") + ". Tap a balloon to pop it." }
                    .pointerInput(session, wide) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                for (ch in e.changes) if (ch.changedToDown()) { popAt(ch.position, BalloonLay(Size(size.width.toFloat(), size.height.toFloat()), wide)); ch.consume() }
                            }
                        }
                    }
            ) {
                val tn = frame; val t = (tn - start).coerceAtLeast(0L) / 1e9f; val lay = BalloonLay(size, wide); val dk = Look.dark; boardSize = size
                // Drifting clouds.
                for (k in 0 until 3) { val cw = size.width * 1.4f; val x = ((size.width * (.15f + .4f * k) + t * size.width * (.008f + .004f * k)) % cw) - size.width * .2f
                    drawPuffCloud(Offset(x, size.height * (.4f + .14f * k)), min(size.width, size.height) * (.05f - .008f * k), Color.White.copy(alpha = if (dk) .14f else .75f)) }
                drawToyBunting(-size.width * .02f, size.width * 1.02f, size.height * .015f, size.height * .05f, min(size.width, size.height) * .05f, t * 1.4f, if (dk) .25f else 0f)
                drawBalloonSign(now, lay, ink, t, flip.value, shown, if (hint != null) .5f + .5f * sin(t * 6f) else 0f)
                // The balloons, the furthest (smallest) first.
                for (b in floats.sortedBy { it.size }) {
                    val c = lay.at(b); val r = lay.rOf(b)
                    drawBalloonString(c, r, t, b.phase, dk)
                    val px = (r * 2.4f).toInt().coerceIn(8, 640); val py = (r * 2.7f).toInt().coerceIn(8, 720)
                    val img = sprites.get("b${b.ride.kind}/${b.ride.value}/${b.ride.colour}", px, py) { drawBalloonBody(b.ride, Offset(px / 2f, py * .46f), px / 2.4f, ink) }
                    rotate(sin(t * 1.3f + b.phase) * 5f, c + Offset(0f, r * 1.1f)) { putSprite(img, c + Offset(0f, r * .108f), r * 2.4f, r * 2.7f) }
                    if (hintOn == b.ride) { val k = .5f + .5f * sin(t * 6f)
                        drawCircle(Look.Honey.copy(alpha = .5f + .4f * k), r * (1.35f + .1f * k), c, style = Stroke(r * .12f))
                        drawFinger(c + Offset(r * .4f, r * .5f + k * r * .15f), r * 1.1f, 1f, k > .6f) }
                }
                for (b in bursts) drawBalloonBurst(b, if (b.born == 0L) 0f else ((tn - b.born) / 9e8f).coerceIn(0f, 1f), ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { ToyCheer(cheer) }
            CalmHintCard(hint, true) { hint = null; hintOn = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = Balloon.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); shown = Balloon.target(now); grown = false; hint = null }, onClose = { grown = false })
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.balloonDemo(s: BalloonState, t: Float, ink: TextMeasurer, rides: List<Pair<BalloonRide, Offset>>, popped: Int = -1, popK: Float = 0f, flip: Float = 0f) {
    val lay = BalloonLay(size, false); drawBalloonSky(false, lay)
    drawPuffCloud(Offset(size.width * .3f, size.height * .45f), min(size.width, size.height) * .05f, Color.White.copy(alpha = .75f))
    drawToyBunting(-size.width * .02f, size.width * 1.02f, size.height * .015f, size.height * .05f, min(size.width, size.height) * .05f, t * 1.4f)
    drawBalloonSign(s, lay, ink, t, flip, Balloon.target(s), 0f)
    for ((i, rp) in rides.withIndex()) { val (ride, at) = rp; val c = Offset(at.x * size.width, at.y * size.height - (t * .02f % .1f) * 0f)
        if (i == popped && popK > 0f) { drawBalloonBurst(BalloonBurst(c, BalloonColours[ride.colour], lay.r, false), popK); continue }
        drawBalloonString(c, lay.r, t, i.toFloat(), false); drawBalloonBody(ride, c, lay.r, ink) }
}

private val BalloonDemoState = BalloonState(1, kind = 0, targets = listOf(0, 4), need = 3, got = 1, pool = listOf(0, 4, 2))
private val BalloonDemoRides = listOf(BalloonRide(0, 0, 0) to Offset(.25f, .62f), BalloonRide(0, 4, 4) to Offset(.55f, .5f), BalloonRide(0, 2, 2) to Offset(.78f, .7f), BalloonRide(0, 0, 0) to Offset(.6f, .8f))

internal val BalloonCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val s = min(size.width, size.height) * .9f; val o = Offset((size.width - s) / 2f, (size.height - s) / 2f)
    clipRect(o.x, o.y, o.x + s, o.y + s) { translate(o.x, o.y) { val keep = drawContext.size; drawContext.size = Size(s, s)
        balloonDemo(BalloonDemoState, .4f, ink, listOf(BalloonRide(0, 0, 0) to Offset(.27f, .62f), BalloonRide(2, 2, 4) to Offset(.55f, .48f), BalloonRide(1, 3, 2) to Offset(.78f, .68f))); drawContext.size = keep } }
}

internal val BalloonGuide = arcadeGuide(
    GuidePage("Look at the sign", "The sign shows which balloons to pop. Here it wants red ones.", 3f) { t, ink ->
        balloonDemo(BalloonDemoState, t, ink, BalloonDemoRides.map { (r, p) -> r to p.copy(y = p.y - t * .03f) }, flip = 0f)
        val lay = BalloonLay(size, false); drawFinger(lay.sign + Offset(lay.signW * .1f, lay.signH * .55f), lay.r, (calmBump(t / 3f) * 1.6f).coerceAtMost(1f), false)
    },
    GuidePage("Pop the same ones", "Tap a red balloon to pop it. Other balloons pop too, but only red ones count.", 3f) { t, ink ->
        val pk = calmEase(t, 1.1f, 2.1f); balloonDemo(BalloonDemoState.copy(got = if (t > 1.1f) 2 else 1), t, ink, BalloonDemoRides, popped = 0, popK = pk)
        val lay = BalloonLay(size, false); val c = Offset(.25f * size.width, .62f * size.height)
        if (t < 1.4f) drawFinger(c + Offset(lay.r * .3f, lay.r * .4f + (1f - calmEase(t, .3f, 1f)) * lay.r), lay.r * 1.1f, 1f, t > .95f)
    },
    GuidePage("Shapes, numbers, letters", "Later the sign shows a shape, a number or a letter. Find the balloons that match.", 3f) { t, ink ->
        val k = (t / 1f).toInt().coerceIn(0, 2) + 1; val s = BalloonState(1, kind = k, targets = listOf(if (k == 3) 1 else 2), need = 3, pool = listOf(1, 2, 3))
        balloonDemo(s, t, ink, listOf(BalloonRide(k, if (k == 3) 1 else 2, 1) to Offset(.27f, .6f), BalloonRide(k, 3, 4) to Offset(.55f, .52f), BalloonRide(k, if (k == 3) 1 else 2, 6) to Offset(.78f, .72f)))
    },
    GuidePage("Hooray!", "Pop them all to finish. Grown-ups hold the lock for free play, where balloons never stop.", 3f) { t, ink ->
        balloonDemo(BalloonDemoState.copy(step = 1, got = 2), t, ink, BalloonDemoRides.drop(1))
        val lay = BalloonLay(size, false)
        for (i in 0 until 3) drawTotStar(Offset(size.width * (.3f + .2f * i), size.height * .45f - calmBump((t * .8f + i * .2f) % 1f) * lay.r * .5f), lay.r * .55f, 1f, t * 40f)
    }
)
