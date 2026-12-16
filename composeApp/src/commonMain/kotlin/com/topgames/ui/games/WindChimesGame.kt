package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

// ==================== LOOK ====================

/** Each chime wears a bead on its cord: a colour and a shape, so the tune can be read without telling colours apart. */
private val ChimeBeadColours = listOf(Color(0xFFFF7A6B), Color(0xFFFFB443), Color(0xFF9BD447), Color(0xFF2EC4B0), Color(0xFF52A8F5), Color(0xFF9C7CF4), Color(0xFFF77FC1), Color(0xFFF5EEDC))
private const val ChimeTop = 1.05f
private const val ChimeGround = 1.5f

internal fun DrawScope.drawChimeBead(kind: Int, c: Offset, r: Float, alpha: Float = 1f, outline: Boolean = false) {
    val col = ChimeBeadColours[kind % ChimeBeadColours.size]; val p = Path()
    when (kind % 8) {
        0 -> p.addOval(androidx.compose.ui.geometry.Rect(c, r))
        1 -> p.addRoundRect(androidx.compose.ui.geometry.RoundRect(c.x - r * .86f, c.y - r * .86f, c.x + r * .86f, c.y + r * .86f, CornerRadius(r * .25f)))
        2 -> { p.moveTo(c.x, c.y - r * 1.15f); p.lineTo(c.x + r * .9f, c.y); p.lineTo(c.x, c.y + r * 1.15f); p.lineTo(c.x - r * .9f, c.y); p.close() }
        3 -> { p.moveTo(c.x, c.y - r * 1.1f); p.lineTo(c.x + r * 1.05f, c.y + r * .8f); p.lineTo(c.x - r * 1.05f, c.y + r * .8f); p.close() }
        4 -> { for (k in 0..5) { val a = k * PI.toFloat() / 3f; val q = c + Offset(cos(a) * r, sin(a) * r); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close() }
        5 -> { for (k in 0 until 10) { val a = (-90f + k * 36f) * PI.toFloat() / 180f; val d = if (k % 2 == 0) r * 1.15f else r * .5f; val q = c + Offset(cos(a) * d, sin(a) * d); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close() }
        6 -> { p.moveTo(c.x, c.y - r * 1.15f); p.cubicTo(c.x + r * 1.1f, c.y - r * .1f, c.x + r * .8f, c.y + r * .95f, c.x, c.y + r * .95f); p.cubicTo(c.x - r * .8f, c.y + r * .95f, c.x - r * 1.1f, c.y - r * .1f, c.x, c.y - r * 1.15f); p.close() }
        else -> { p.moveTo(c.x, c.y + r * .95f); p.cubicTo(c.x - r * 1.5f, c.y - r * .05f, c.x - r * .75f, c.y - r * 1.25f, c.x, c.y - r * .42f); p.cubicTo(c.x + r * .75f, c.y - r * 1.25f, c.x + r * 1.5f, c.y - r * .05f, c.x, c.y + r * .95f); p.close() }
    }
    if (outline) { drawPath(p, col, alpha = alpha * .9f, style = Stroke(r * .28f, join = StrokeJoin.Round)); return }
    drawPath(p, lerp(col, Color.Black, .35f), alpha = alpha, style = Stroke(r * .22f, join = StrokeJoin.Round))
    drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .55f), col, lerp(col, Color.Black, .15f)), c - Offset(r * .35f, r * .4f), r * 1.6f), alpha = alpha)
    drawCircle(Color.White, r * .2f, c - Offset(r * .3f, r * .35f), alpha = alpha * .85f)
}

/** The garden behind the chimes: a veranda eave above, foliage and light, moss and stones below. Drawn once per size. */
private fun DrawScope.drawChimeGarden(u: Float, w: Float, h: Float, dark: Boolean) {
    val sky = if (dark) listOf(Color(0xFF141C45), Color(0xFF26306A), Color(0xFF283A5E)) else listOf(Color(0xFFCDEBF3), Color(0xFFE9F6EA), Color(0xFFCFE8C6))
    drawRect(Brush.verticalGradient(sky, 0f, h))
    if (dark) {
        val moon = Offset(w * .82f, h * .22f)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55E6ECFF), Color.Transparent), moon, u * 2.4f), u * 2.4f, moon)
        drawCircle(Color(0xFFF6F1DC), u * .55f, moon); drawCircle(Color(0xFFE2DCC2), u * .12f, moon + Offset(u * .15f, u * .1f)); drawCircle(Color(0xFFE2DCC2), u * .08f, moon - Offset(u * .2f, u * .18f))
        val r = Random(4); repeat(40) { drawCircle(Color.White, u * (.02f + r.nextFloat() * .03f), Offset(r.nextFloat() * w, r.nextFloat() * h * .55f), alpha = .3f + r.nextFloat() * .5f) }
    } else {
        // Soft light falling through leaves.
        val r = Random(9); repeat(14) { val c = Offset(r.nextFloat() * w, h * (.2f + r.nextFloat() * .5f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), c, u * (.5f + r.nextFloat())), u * (.5f + r.nextFloat()), c) }
    }
    // Far foliage: rounded shrubs in two tones.
    val far = if (dark) Color(0xFF1E3A44) else Color(0xFFA9D49A); val near = if (dark) Color(0xFF173238) else Color(0xFF86BF7A)
    val r = Random(21)
    for (k in 0..9) { val c = Offset(w * (k / 9f) + (r.nextFloat() - .5f) * u, h - ChimeGround * u * 1.3f); drawCircle(far, u * (1f + r.nextFloat() * .8f), c) }
    for (k in 0..7) { val c = Offset(w * (k / 7f) + (r.nextFloat() - .5f) * u, h - ChimeGround * u * .9f); drawCircle(near, u * (.8f + r.nextFloat() * .6f), c) }
    // A stone lantern to the right.
    val lx = w - u * 1.1f; val ly = h - ChimeGround * u * .55f; val stone = if (dark) Color(0xFF5B6478) else Color(0xFFB7B3A6)
    drawRect(lerp(stone, Color.Black, .15f), Offset(lx - u * .12f, ly - u * 1.1f), Size(u * .24f, u * 1.1f))
    drawRoundRect(stone, Offset(lx - u * .38f, ly - u * 1.62f), Size(u * .76f, u * .55f), CornerRadius(u * .08f))
    drawRect(if (dark) Color(0xFFFFD27A) else Color(0xFF6E6A5E), Offset(lx - u * .18f, ly - u * 1.52f), Size(u * .36f, u * .32f))
    if (dark) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x88FFC861), Color.Transparent), Offset(lx, ly - u * 1.36f), u * 1.4f), u * 1.4f, Offset(lx, ly - u * 1.36f))
    val roof = Path().apply { moveTo(lx - u * .62f, ly - u * 1.62f); quadraticTo(lx, ly - u * 2.05f, lx + u * .62f, ly - u * 1.62f); close() }
    drawPath(roof, lerp(stone, Color.Black, .1f)); drawCircle(stone, u * .1f, Offset(lx, ly - u * 1.95f))
    // Moss ground with stepping stones.
    val ground = Path().apply { moveTo(0f, h - ChimeGround * u * .75f); cubicTo(w * .3f, h - ChimeGround * u * 1.0f, w * .6f, h - ChimeGround * u * .55f, w, h - ChimeGround * u * .8f); lineTo(w, h); lineTo(0f, h); close() }
    drawPath(ground, Brush.verticalGradient(if (dark) listOf(Color(0xFF24503F), Color(0xFF16342A)) else listOf(Color(0xFF8CC86F), Color(0xFF5FA457)), h - ChimeGround * u, h))
    for (k in 0..3) { val c = Offset(w * (.18f + .2f * k), h - u * (.38f + .12f * (k % 2))); drawOval(if (dark) Color(0xFF4E5568) else Color(0xFFCFCBBE), c - Offset(u * .5f, u * .17f), Size(u * 1f, u * .34f)); drawOval(Color.White.copy(alpha = if (dark) .08f else .35f), c - Offset(u * .35f, u * .15f), Size(u * .5f, u * .12f)) }
    // The eave of the veranda roof across the top.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3B2618), Color(0xFF5A3A22)), 0f, u * .5f), Offset.Zero, Size(w, u * .5f))
    drawRect(Color(0xFF2A1A10), Offset(0f, u * .5f), Size(w, u * .1f))
    var x = u * .3f; while (x < w) { drawRect(Color(0xFF6E4A2C), Offset(x, u * .08f), Size(u * .06f, u * .38f)); x += u * .9f }
}

private class ChimeView { var frame by mutableLongStateOf(0L); val flies = List(12) { Random(it * 13 + 5).let { r -> floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat() * 6f, .5f + r.nextFloat()) } } }

/** One chime in its own frame (hanging straight down from the beam at [p]), turned by its angle. */
private fun DrawScope.drawChime(c: ChimeBody, i: Int, count: Int, set: Int, p: Offset, u: Float, dark: Boolean, hint: Boolean, pulse: Float) {
    val deg = -c.angle * 180f / PI.toFloat()
    rotate(deg, p) {
        val top = p.y + c.string * u; val bot = p.y + c.reach * u; val hw = c.half * u; val x0 = p.x - hw
        // Cord with its bead.
        drawLine(if (dark) Color(0xFFD9C8A8) else Color(0xFF5A4632), p, Offset(p.x, top), u * .035f)
        drawChimeBead(i, Offset(p.x, p.y + c.string * u * .55f), u * .13f)
        // Glow while it rings, and when the hint points at it.
        if (c.glow > 0f) drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf((if (set == 0) Color(0xFFFFE6A0) else Color(0xFFDDF0FF)).copy(alpha = .7f * c.glow), Color.Transparent), Offset(p.x, (top + bot) / 2), (bot - top) * .75f), Offset(x0 - u * .6f, top - u * .3f), Size(hw * 2 + u * 1.2f, bot - top + u * .6f), CornerRadius(u * .6f))
        if (hint) drawRoundRect(Look.Honey, Offset(x0 - u * .12f, top - u * .12f), Size(hw * 2 + u * .24f, bot - top + u * .24f), CornerRadius(u * .2f), style = Stroke(u * (.06f + .04f * pulse)), alpha = .6f + .4f * pulse)
        // Shadow side and contact line for depth.
        drawRoundRect(Color.Black.copy(alpha = if (dark) .35f else .18f), Offset(x0 + u * .08f, top + u * .1f), Size(hw * 2, bot - top), CornerRadius(hw * .4f))
        if (set == 0) drawBambooTube(x0, top, hw * 2, bot - top, u, dark, i) else drawMetalTube(x0, top, hw * 2, bot - top, u, dark)
    }
}

private fun DrawScope.drawBambooTube(x: Float, top: Float, w: Float, h: Float, u: Float, dark: Boolean, seed: Int) {
    val shade = if (dark) .18f else 0f
    val body = listOf(Color(0xFFF1DE95), Color(0xFFD9BE68), Color(0xFFB4953E), Color(0xFF7C632A)).map { lerp(it, Color(0xFF1A2040), shade) }
    // The bottom is cut on a slant, showing the dark hollow inside.
    val slant = w * .55f
    val p = Path().apply { moveTo(x, top + w * .1f); quadraticTo(x + w / 2, top - w * .1f, x + w, top + w * .1f); lineTo(x + w, top + h - slant); lineTo(x, top + h); close() }
    drawPath(p, Brush.horizontalGradient(listOf(body[1], body[0], body[1], body[2], body[3]), x, x + w))
    drawPath(Path().apply { moveTo(x + w * .08f, top + h - slant * .08f); lineTo(x + w * .92f, top + h - slant * .92f); lineTo(x + w * .92f, top + h - slant * .92f + w * .12f); lineTo(x + w * .08f, top + h + w * .04f); close() }, Color(0xFF3B2A12).copy(alpha = .8f))
    // Nodes: a raised ring with a light lip and a dark groove.
    var y = top + u * (.7f + .2f * (seed % 3)); val step = u * 1.15f
    while (y < top + h - slant - u * .3f) {
        drawRoundRect(lerp(body[2], Color.Black, .1f), Offset(x - w * .05f, y - u * .05f), Size(w * 1.1f, u * .1f), CornerRadius(u * .05f))
        drawLine(lerp(body[0], Color.White, .4f), Offset(x + w * .12f, y + u * .07f), Offset(x + w * .7f, y + u * .07f), u * .03f, StrokeCap.Round, alpha = .8f)
        y += step
    }
    // A long soft highlight down the lit side, and the cord hole near the top.
    drawLine(Color.White.copy(alpha = .45f), Offset(x + w * .3f, top + u * .25f), Offset(x + w * .3f, top + h - slant - u * .2f), w * .1f, StrokeCap.Round)
    drawCircle(Color(0xFF3B2A12), w * .1f, Offset(x + w / 2, top + u * .22f))
}

private fun DrawScope.drawMetalTube(x: Float, top: Float, w: Float, h: Float, u: Float, dark: Boolean) {
    val c = if (dark) listOf(Color(0xFF5A6476), Color(0xFFCFD8E4), Color(0xFF808B9C), Color(0xFFEFF4F9), Color(0xFF4A5363)) else listOf(Color(0xFF7D8796), Color(0xFFF2F6FA), Color(0xFF9BA6B4), Color(0xFFFFFFFF), Color(0xFF5F6977))
    val r = CornerRadius(w * .18f)
    drawRoundRect(Brush.horizontalGradient(listOf(c[0], c[1], c[2], c[3], c[2], c[4]), x, x + w), Offset(x, top), Size(w, h), r)
    drawLine(Color.White, Offset(x + w * .62f, top + u * .2f), Offset(x + w * .62f, top + h - u * .15f), w * .08f, StrokeCap.Round, alpha = .9f)
    // Soft reflections of the garden rolling down the tube.
    for (k in 0..2) drawRect(Color.White.copy(alpha = .10f), Offset(x, top + h * (.25f + k * .25f)), Size(w, u * .05f))
    drawOval(lerp(c[4], Color.Black, .2f), Offset(x, top + h - w * .14f), Size(w, w * .28f))
    drawOval(Color(0xFF2E3440), Offset(x + w * .15f, top + h - w * .1f), Size(w * .7f, w * .2f))
    drawCircle(Color(0xFF2E3440), w * .1f, Offset(x + w / 2, top + u * .2f))
}

// ==================== SCREEN ====================

@Composable
internal fun WindChimesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { WindChimesBoard(game, state, store, endless) }
}

@Composable
private fun WindChimesBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<ChimeState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Chimes.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: Chimes.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    val clock = remember(session) { GameClock() }; val view = remember(session) { ChimeView() }
    val rig = remember(session, now.count, now.set) { ChimeRig(now.count, now.set, now.seed).also { it.breeze = now.breeze } }
    var hint by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var lit by remember(session) { mutableStateOf(-1) }
    LaunchedEffect(session) { clock.go() }
    LaunchedEffect(hint) { if (hint != null) { delay(9000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }

    fun tuneFinished() {
        val s = Chimes.advance(now); now = s; hint = null; lit = -1
        scope.launch { delay(350); store.playClip("calm_goal.wav", 0, .6f) }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (Chimes.won(s)) { finished = true; shout("Beautifully played!"); scope.launch { delay(1400); store.playClip("calm_win.wav", 0, .7f); delay(500); store.recordVaultWin(game, s.rings, "Level $level done!", Chimes.stars(s)) } }
        else { if (endless) store.updateVaultBestScore(game, s.done); shout(if (endless) "${s.done} tunes played" else "Lovely! Next: ${s.tuneName}") }
    }
    fun hear() {
        for (r in rig.rings) {
            val file = "chime_${if (now.set == 0) "bamboo" else "metal"}_${Chimes.noteOf(r.chime, now.count) + 1}.wav"
            store.playClip(file, 0, ((if (now.set == 0) .4f else .3f) + .6f * r.strength) * (if (r.byHand) 1f else .7f))
            if (r.byHand && !finished) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val before = now; now = Chimes.ring(now, r.chime)
                if (now.progress > before.progress) { lit = before.progress; if (hint?.first == r.chime) hint = null; if (Chimes.tuneDone(now)) tuneFinished() }
            }
        }
        rig.rings.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { _ -> hear(); view.frame = clock.frame; if (!rig.breeze && rig.stir < .02f) clock.pause() }) { rig.step(1f / clock.hz) }

    GameTable(
        ratio = { rig.width / (ChimeTop + rig.height + ChimeGround - 1.3f) },
        top = { m, _ ->
            GoalCard(m, if (endless) "Endless  ·  ${now.tuneName}" else "Level $level  ·  ${now.tuneName}", null, if (endless) null else (now.done + now.progress / now.tune.size.toFloat()) / now.goal,
                if (endless) "${now.done}" else "${now.done}/${now.goal}", "tunes") {
                ChimeTuneRow(now, lit)
                if (endless) CalmPacePills(now.pace) { p -> store.playTap(); now = Chimes.new(1, true, Random.nextInt(1, 1_000_000), p, now.set).copy(done = now.done, breeze = now.breeze); hint = null }
            }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); hint = Chimes.hint(now); if (!endless) now = now.copy(hints = now.hints + 1); clock.go() } },
                { ToolTile(it, Icons.Rounded.Air, "Breeze", active = now.breeze) { now = now.copy(breeze = !now.breeze); rig.breeze = now.breeze; if (now.breeze) { store.playClip("chime_breeze.wav", 0, .8f); clock.go() } else store.playTap() } },
                { ToolTile(it, Icons.Rounded.SwapHoriz, if (now.set == 0) "Metal" else "Bamboo", ready = !finished) { store.playTap(); now = now.copy(set = 1 - now.set) } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        val hintChime = hint?.first
        Box(Modifier.fillMaxSize().calmBoard()) {
            Canvas(Modifier.fillMaxSize().drawWithCache {
                val u = size.width / rig.width; val img = androidx.compose.ui.graphics.ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(img), size) { drawChimeGarden(u, size.width, size.height, dark) }
                onDrawBehind { drawImage(img) }
            }) {}
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "${now.count} ${if (now.set == 0) "bamboo" else "metal"} chimes hanging in a garden. Brush across them or tap one to ring it." }
                    .pointerInput(session, now.count, now.set) {
                        awaitPointerEventScope {
                            val last = HashMap<PointerId, Pair<Offset, Long>>()
                            while (true) {
                                val e = awaitPointerEvent(); val u = size.width / rig.width
                                fun world(p: Offset) = Offset(p.x / u, p.y / u - ChimeTop)
                                for (ch in e.changes) {
                                    if (!ch.pressed) { last.remove(ch.id); continue }
                                    clock.go(); val w = world(ch.position); val t = ch.uptimeMillis
                                    if (ch.changedToDown()) { rig.hit(w.x, w.y, .25f)?.let { i -> rig.tap(i, w.x < rig.xAt(i, w.y)) } }
                                    else last[ch.id]?.let { (p0, t0) -> val a = world(p0); if ((w - a).getDistance() > .02f) rig.brush(a.x, a.y, w.x, w.y, ((t - t0) / 1000f).coerceAtLeast(1f / 120f)) }
                                    last[ch.id] = ch.position to t; ch.consume()
                                }
                            }
                        }
                    }
            ) {
                view.frame; val u = size.width / rig.width; val t = rig.time; val pulse = .5f + .5f * sin(t * 6f)
                // Grass at the front leaning with the breeze.
                val baseY = size.height - u * .2f
                for (k in 0..26) { val x = size.width * k / 26f + u * .1f * sin(k * 3.1f); val lean = rig.wind * u * .45f + sin(t * 2.2f + k) * u * .05f
                    drawLine(if (dark) Color(0xFF2F6A4E) else Color(0xFF4F9A48), Offset(x, baseY), Offset(x + lean, baseY - u * (.35f + .25f * abs(sin(k * 1.7f)))), u * .05f, StrokeCap.Round) }
                // The beam on two cords from the eave.
                val beamY = ChimeTop * u; val bx0 = u * .55f; val bx1 = size.width - u * .55f
                for (x in listOf(bx0 + u * .4f, bx1 - u * .4f)) drawLine(if (dark) Color(0xFFD9C8A8) else Color(0xFF5A4632), Offset(x, u * .55f), Offset(size.width / 2 + (x - size.width / 2) * .6f, beamY), u * .04f)
                drawRoundRect(Color.Black.copy(alpha = .2f), Offset(bx0, beamY - u * .08f), Size(bx1 - bx0, u * .26f), CornerRadius(u * .13f))
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98A55), Color(0xFF7C5530), Color(0xFF5A3A1E)), beamY - u * .14f, beamY + u * .12f), Offset(bx0, beamY - u * .14f), Size(bx1 - bx0, u * .26f), CornerRadius(u * .13f))
                drawLine(Color.White.copy(alpha = .35f), Offset(bx0 + u * .2f, beamY - u * .07f), Offset(bx1 - u * .2f, beamY - u * .07f), u * .04f, StrokeCap.Round)
                for ((i, c) in rig.chimes.withIndex()) drawChime(c, i, rig.count, now.set, Offset(c.x * u, beamY), u, dark, i == hintChime, pulse)
                // Sound in the air: soft rings that open out from a chime as it sounds.
                for ((i, c) in rig.chimes.withIndex()) if (c.glow > .05f) { val (fx, fy) = rig.foot(i); val mid = Offset((c.x + fx) / 2 * u, (fy / 2 + ChimeTop) * u + c.string * u * .3f); val k = 1f - c.glow
                    for (s in listOf(-1f, 1f)) drawArc(Color.White, if (s < 0) 150f else -30f, 60f, false, mid - Offset(u * (.5f + k * 1.2f), u * (.5f + k * 1.2f)), Size(u * (1f + k * 2.4f), u * (1f + k * 2.4f)), style = Stroke(u * .05f, cap = StrokeCap.Round), alpha = c.glow * .7f) }
                if (dark) for (f in view.flies) { val x = (f[0] + .05f * sin(t * f[3] + f[2])) * size.width; val y = size.height * (.35f + .5f * f[1]) + u * .4f * cos(t * f[3] * .8f + f[2]); val a = .4f + .6f * (.5f + .5f * sin(t * 2.5f + f[2] * 3f))
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xCCF4FF9A), Color.Transparent), Offset(x, y), u * .3f), u * .3f, Offset(x, y), alpha = a); drawCircle(Color(0xFFFBFFD0), u * .04f, Offset(x, y), alpha = a) }
            }
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint?.second, true) { hint = null }
        }
    }
}

/** The tune as a row of beads: the ones rung so far are full, the next one waits a little larger. */
@Composable
private fun ChimeTuneRow(s: ChimeState, lit: Int) {
    Canvas(Modifier.fillMaxWidth().height(30.dp).semantics { contentDescription = "Tune of ${s.tune.size} notes, ${s.progress} rung" }) {
        val n = s.tune.size; val step = min(size.width / n, size.height * 1.25f); val r = min(step * .34f, size.height * .36f)
        for ((k, chime) in s.tune.withIndex()) { val c = Offset(step * (k + .5f), size.height / 2)
            if (k < s.progress) drawChimeBead(chime, c, r) else drawChimeBead(chime, c, r * (if (k == s.progress) 1.08f else .9f), if (k == s.progress) 1f else .75f, outline = true)
            if (k < n - 1) drawLine(Look.InkSoft.copy(alpha = .3f), c + Offset(r * 1.3f, 0f), c + Offset(step - r * 1.3f, 0f), r * .12f, StrokeCap.Round) }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.chimeDemo(rig: ChimeRig, set: Int, ring: Int = -1, hint: Int = -1, t: Float = 0f) {
    val u = min(size.width / rig.width, size.height / (ChimeTop + rig.height + .2f)); val ox = (size.width - rig.width * u) / 2
    translate(ox, 0f) {
        val beamY = ChimeTop * u * .6f
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98A55), Color(0xFF5A3A1E)), beamY - u * .14f, beamY + u * .12f), Offset(u * .55f, beamY - u * .14f), Size(rig.width * u - u * 1.1f, u * .26f), CornerRadius(u * .13f))
        for ((i, c) in rig.chimes.withIndex()) { if (i == ring) c.glow = .5f + .5f * sin(t * 3f).let { abs(it) } else c.glow = 0f; drawChime(c, i, rig.count, set, Offset(c.x * u, beamY), u, Look.dark, i == hint, .5f + .5f * sin(t * 6f)) }
    }
}

internal val WindChimesCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val rig = ChimeRig(5, 0); rig.chimes.forEachIndexed { i, c -> c.angle = (i - 2) * .05f + if (i == 1) .12f else 0f }
    val u = min(size.width * .86f, size.height * .86f); val s = u / size.minDimension
    translate(size.width * (1f - .8f) / 2f, size.height * .07f) { scale(.8f * s, .8f * s, Offset.Zero) { chimeDemo(rig, 0, 1) } }
}

internal val WindChimesGuide = arcadeGuide(
    GuidePage("Brush or tap to ring", "Sweep a finger across the chimes, or tap one. They swing and sing, and every order sounds kind.", 3.2f) { t, _ ->
        val rig = ChimeRig(5, 0); val k = calmEase(t % 3.2f, .4f, 1.6f); rig.chimes.forEachIndexed { i, c -> val d = k * 5f - i; c.angle = if (d > 0f) .18f * sin(d * 2.2f) * kotlin.math.exp(-d * .3f) else 0f }
        chimeDemo(rig, 0, (k * 5f).toInt().coerceIn(0, 4), t = t)
        val u = min(size.width / rig.width, size.height / (ChimeTop + rig.height + .2f)); val ox = (size.width - rig.width * u) / 2
        drawFinger(Offset(ox + (rig.chimes[0].x - .5f + k * 4.9f) * u, size.height * .55f), u * 1.1f, 1f - calmEase(t, 2.2f, 2.8f), true)
    },
    GuidePage("Play the tune", "The beads at the top are the tune. Ring the chimes that wear those beads, one after another.", 3.2f) { t, _ ->
        val rig = ChimeRig(5, 1); val step = (t / 3.2f * 4).toInt().coerceIn(0, 3); val tune = listOf(0, 2, 4, 2)
        chimeDemo(rig, 1, tune[step], t = t)
        val r = size.minDimension * .045f; for ((k, b) in tune.withIndex()) drawChimeBead(b, Offset(size.width / 2 + (k - 1.5f) * r * 3.2f, size.height * .92f), r, outline = k > step)
    },
    GuidePage("A breeze plays too", "Leave the breeze on and the chimes knock each other softly. Only your own rings count for the tune.", 3f) { t, _ ->
        val rig = ChimeRig(6, 0); rig.chimes.forEachIndexed { i, c -> c.angle = .12f * sin(t * 2.4f + i * .9f) }; chimeDemo(rig, 0, (t * 1.3f).toInt() % 6, t = t)
    },
    GuidePage("Bamboo or metal", "Switch between warm bamboo and long ringing metal. Endless plays one tune after another.", 3f) { t, _ ->
        val set = if (t < 1.5f) 0 else 1; val rig = ChimeRig(5, set); rig.chimes.forEachIndexed { i, c -> c.angle = .05f * sin(t * 2f + i) }; chimeDemo(rig, set, -1, t = t)
    }
)
