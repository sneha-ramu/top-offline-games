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
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

private class SandTone(val top: Color, val low: Color, val grainDark: Color, val grainLight: Color, val groove: Color, val lip: Color)
private val SandDay = SandTone(Color(0xFFF1E4C6), Color(0xFFE3D0A8), Color(0xFFB89A68), Color(0xFFFFFBF0), Color(0xFF9C7C4C), Color(0xFFFFF8E6))
private val SandNight = SandTone(Color(0xFFB4B2C8), Color(0xFF8F8DAA), Color(0xFF5E5C7C), Color(0xFFE6E8FF), Color(0xFF4A4868), Color(0xFFE8EAFF))
private fun sandTone(dark: Boolean) = if (dark) SandNight else SandDay

private const val SandFrame = .028f

/** Fine sand: a soft wash of colour and thousands of grains, light and dark. */
private fun DrawScope.drawSandBase(u: Float, w: Float, h: Float, tone: SandTone) {
    drawRect(Brush.verticalGradient(listOf(tone.top, tone.low), 0f, h))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .18f), Color.Transparent), Offset(w * .3f, h * .25f), w * .8f))
    val n = (w * h / (u * u) * 2600).toInt().coerceIn(400, 9000)
    for (k in 0 until n) { val x = (sandNoise(k, 1) * .5f + .5f) * w; val y = (sandNoise(k, 2) * .5f + .5f) * h; val light = k % 3 == 0
        drawCircle(if (light) tone.grainLight else tone.grainDark, u * (.0018f + .0012f * (sandNoise(k, 3) * .5f + .5f)), Offset(x, y), alpha = if (light) .55f else .30f) }
}

/** A polyline moved sideways by [off] (garden units), following the stroke's bends. */
private fun sandOffsetPath(pts: List<Int>, off: Float, u: Float, dx: Float = 0f, dy: Float = 0f): Path {
    val p = Path(); val n = pts.size
    for (i in 0 until n) {
        val a = pts[(i - 2).coerceAtLeast(0)]; val b = pts[(i + 2).coerceAtMost(n - 1)]
        var tx = SandGarden.ux(b) - SandGarden.ux(a); var ty = SandGarden.uy(b) - SandGarden.uy(a); val l = hypot(tx, ty).coerceAtLeast(1e-6f); tx /= l; ty /= l
        val x = (SandGarden.ux(pts[i]) - ty * off) * u + dx; val y = (SandGarden.uy(pts[i]) + tx * off) * u + dy
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    return p
}

/**
 * One stroke pressed into the sand. A rake first smooths a band, then each tine leaves a groove: shadow on the side away
 * from the light, a bright lip on the side facing it, and a raised ridge between tines. The brush only smooths.
 */
private fun DrawScope.drawSandStroke(st: SandStroke, u: Float, tone: SandTone) {
    if (st.pts.size < 2) return
    val reach = SandGarden.reach(st.tool)
    val band = sandOffsetPath(st.pts, 0f, u)
    drawPath(band, tone.top.copy(alpha = .55f), style = Stroke(reach * 2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(band, lerp(tone.top, tone.low, .5f), style = Stroke(reach * 2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val tines = SandGarden.tines(st.tool)
    if (tines == 0) {
        // Bristle marks: very fine, soft lines along the sweep.
        for (k in -4..4) drawPath(sandOffsetPath(st.pts, k * reach / 4.6f, u), if (k % 2 == 0) tone.grainLight else tone.grainDark, alpha = .16f, style = Stroke(u * .0022f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        return
    }
    val gap = reach * 2f / tines; val lw = gap * .42f * u
    for (t in 0 until tines) {
        val off = -reach + gap * (t + .5f)
        drawPath(sandOffsetPath(st.pts, off, u, u * .0035f, u * .0035f), tone.lip, alpha = .85f, style = Stroke(lw * .55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(sandOffsetPath(st.pts, off, u), tone.groove, alpha = .55f, style = Stroke(lw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(sandOffsetPath(st.pts, off, u, -u * .002f, -u * .002f), lerp(tone.groove, Color.Black, .25f), alpha = .45f, style = Stroke(lw * .45f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (t < tines - 1) drawPath(sandOffsetPath(st.pts, off + gap / 2f, u, -u * .0015f, -u * .0015f), tone.grainLight, alpha = .45f, style = Stroke(lw * .3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** A garden stone: an uneven rounded shape, lit from the upper left, with a soft contact shadow and a trace of lichen. */
internal fun DrawScope.drawSandStone(t: SandThing, u: Float, dark: Boolean, lift: Float = 0f) {
    val c = Offset(t.x * u, t.y * u - lift * u * .02f); val r = t.r * u; val k = t.kind % 3
    val body = Path(); val n = 14
    for (i in 0..n) { val a = i * 2 * PI.toFloat() / n; val d = r * (.9f + .1f * sandNoise(i + k * 31 + (t.x * 1000).toInt(), 7)); val q = c + Offset(cos(a) * d * 1.12f, sin(a) * d * .86f); if (i == 0) body.moveTo(q.x, q.y) else body.lineTo(q.x, q.y) }
    body.close()
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .45f), Color.Transparent), c + Offset(r * .25f, r * .45f), r * 1.5f), c + Offset(-r * 1.1f, -r * .5f), Size(r * 2.6f, r * 2f))
    val cols = when (k) { 0 -> listOf(Color(0xFFB7B4AC), Color(0xFF7E7B74), Color(0xFF4F4C47)); 1 -> listOf(Color(0xFF6E737C), Color(0xFF41454D), Color(0xFF24262B)); else -> listOf(Color(0xFFD8B994), Color(0xFFA88360), Color(0xFF6E5038)) }
    val tint = if (dark) .25f else 0f
    drawPath(body, com.topgames.ui.SafeBrush.radialGradient(cols.map { lerp(it, Color(0xFF2A2C48), tint) }, c - Offset(r * .4f, r * .45f), r * 1.8f))
    drawPath(body, Color.Black.copy(alpha = .25f), style = Stroke(r * .05f))
    for (i in 0..5) drawCircle(Color.White.copy(alpha = .08f), r * (.06f + .05f * (sandNoise(i, k) * .5f + .5f)), c + Offset(sandNoise(i, 11 + k) * r * .6f, sandNoise(i, 12 + k) * r * .4f))
    drawOval(Color.White.copy(alpha = if (dark) .25f else .4f), c - Offset(r * .7f, r * .6f), Size(r * .8f, r * .35f))
    if (k == 0) drawCircle(Color(0xFF9DB86A).copy(alpha = .55f), r * .18f, c + Offset(r * .35f, -r * .45f))
}

/** A cushion of moss: many small round tufts in several greens, with a few bright tips. */
internal fun DrawScope.drawSandMoss(t: SandThing, u: Float, dark: Boolean) {
    val c = Offset(t.x * u, t.y * u); val r = t.r * u
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .3f), Color.Transparent), c + Offset(r * .1f, r * .3f), r * 1.4f), c - Offset(r * 1.3f, r * .9f), Size(r * 2.6f, r * 2.2f))
    val greens = if (dark) listOf(Color(0xFF2E5A40), Color(0xFF3F7550), Color(0xFF558F5E)) else listOf(Color(0xFF4F8A3C), Color(0xFF6BA845), Color(0xFF8CC456))
    val seed = (t.x * 997 + t.y * 131).toInt() + t.kind * 17
    for (i in 0 until 26) { val a = sandNoise(i, seed) * PI.toFloat(); val d = r * .75f * (sandNoise(i, seed + 1) * .5f + .5f); val q = c + Offset(cos(a) * d, sin(a) * d * .8f)
        drawCircle(greens[i % 3], r * (.2f + .12f * (sandNoise(i, seed + 2) * .5f + .5f)), q) }
    for (i in 0 until 12) { val q = c + Offset(sandNoise(i, seed + 5) * r * .7f, sandNoise(i, seed + 6) * r * .55f - r * .1f); drawCircle(Color(0xFFD8F08A).copy(alpha = if (dark) .35f else .7f), r * .05f, q) }
}

/** The kept picture of the sand: the base and every finished stroke, drawn only when something changes. */
private class SandSheet {
    var img: ImageBitmap? = null; var base: ImageBitmap? = null; var w = 0; var h = 0; var dark = false
    var drawn: List<SandStroke> = emptyList(); var version by mutableIntStateOf(0)

    fun ensure(scope: DrawScope, strokes: List<SandStroke>, dark: Boolean) {
        val w = scope.size.width.toInt().coerceAtLeast(1); val h = scope.size.height.toInt().coerceAtLeast(1); val u = scope.size.width; val tone = sandTone(dark)
        val fresh = img == null || w != this.w || h != this.h || dark != this.dark
        if (fresh) { base = ImageBitmap(w, h).also { paint(it, scope) { drawSandBase(u, size.width, size.height, tone) } }; this.w = w; this.h = h; this.dark = dark }
        val grows = !fresh && strokes.size >= drawn.size && (drawn.isEmpty() || strokes.getOrNull(drawn.size - 1) === drawn.last())
        if (!grows) { img = ImageBitmap(w, h).also { paint(it, scope) { drawImage(base!!); for (s in strokes) drawSandStroke(s, u, tone) } } }
        else if (strokes.size > drawn.size) paint(img!!, scope) { for (s in strokes.subList(drawn.size, strokes.size)) drawSandStroke(s, u, tone) }
        drawn = strokes
    }
    private fun paint(to: ImageBitmap, scope: DrawScope, block: DrawScope.() -> Unit) = CanvasDrawScope().draw(scope, LayoutDirection.Ltr, Canvas(to), scope.size, block)
}

/** A whole garden as a small picture, for the gallery and the cover. */
internal fun DrawScope.drawSandPicture(p: SandPicture, dark: Boolean) {
    val u = size.width; val tone = sandTone(dark)
    clipRect { drawSandBase(u, size.width, size.height, tone); for (s in p.strokes) drawSandStroke(s, u, tone); for (m in p.moss) drawSandMoss(m, u, dark); for (s in p.stones) drawSandStone(s, u, dark) }
    drawSandFrame(u, size.height, dark)
}

/** The low wooden edge round the garden. */
private fun DrawScope.drawSandFrame(u: Float, h: Float, dark: Boolean) {
    val f = SandFrame * u; val wood = if (dark) listOf(Color(0xFF4B3A33), Color(0xFF2E221D)) else listOf(Color(0xFF9B6C45), Color(0xFF6A4528))
    val inner = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(f, f, size.width - f, h - f, CornerRadius(f * .6f))) }
    val outer = Path().apply { addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, h)) }
    val ring = Path.combine(PathOperation.Difference, outer, inner)
    drawPath(ring, Brush.linearGradient(listOf(lerp(wood[0], Color.White, .15f), wood[0], wood[1]), Offset.Zero, Offset(size.width, h)))
    drawPath(inner, Color.Black.copy(alpha = .35f), style = Stroke(f * .35f))
    drawRoundRect(Color.White.copy(alpha = .25f), Offset(f * .25f, f * .25f), Size(size.width - f * .5f, h - f * .5f), CornerRadius(f * .5f), style = Stroke(f * .12f))
    for (k in 0..14) drawLine(wood[1].copy(alpha = .35f), Offset(size.width * k / 14f, f * .2f), Offset(size.width * k / 14f + f, f * .8f), f * .06f)
}

private val SandToolNames = listOf("Rake", "Wide", "Brush", "Stone", "Moss")

private fun DrawScope.drawSandToolIcon(i: Int, on: Boolean) {
    val ink = if (on) Color.White else Look.Ink; val s = size.minDimension; val c = center
    when (i) {
        0, 1 -> { val n = if (i == 0) 3 else 5; val w = s * (if (i == 0) .55f else .85f)
            drawLine(ink, c + Offset(s * .25f, -s * .45f), c + Offset(0f, s * .05f), s * .09f, StrokeCap.Round)
            drawLine(ink, c + Offset(-w / 2, s * .05f), c + Offset(w / 2, s * .05f), s * .1f, StrokeCap.Round)
            for (k in 0 until n) { val x = -w / 2 + w * k / (n - 1); drawLine(ink, c + Offset(x, s * .05f), c + Offset(x, s * .35f), s * .07f, StrokeCap.Round) } }
        2 -> { drawRoundRect(ink, c + Offset(-s * .38f, -s * .1f), Size(s * .76f, s * .22f), CornerRadius(s * .08f)); for (k in 0..6) { val x = -s * .33f + s * .66f * k / 6f; drawLine(ink, c + Offset(x, s * .12f), c + Offset(x, s * .4f), s * .05f, StrokeCap.Round) }; drawLine(ink, c + Offset(0f, -s * .1f), c + Offset(s * .2f, -s * .45f), s * .08f, StrokeCap.Round) }
        3 -> drawSandStone(SandThing(.5f, .5f, .3f, 0), s, false)
        else -> drawSandMoss(SandThing(.5f, .55f, .28f, 1), s, false)
    }
}

// ==================== SCREEN ====================

@Composable
internal fun SandGardenGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SandGardenBoard(game, state, store, endless) }
}

@Composable
private fun SandGardenBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SandState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !SandGarden.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: SandGarden.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    val voice = remember(session) { CalmVoice(store, 60_000_000L) }; val rng = remember(session) { Random(11) }
    val shelf = remember(session) { CalmShelf(store, "${game.id}_gallery", SandPicture.serializer(), 24) }
    val sheet = remember(session) { SandSheet() }; val sparks = remember(session) { Sparks() }
    var tool by remember(session) { mutableIntStateOf(0) }
    var hint by remember(session) { mutableStateOf<Triple<Int, Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var gallery by remember(session) { mutableStateOf(false) }
    val live = remember(session) { mutableStateListOf<Int>() }
    var held by remember(session) { mutableIntStateOf(-1) }
    val wipe = remember(session) { Animatable(1f) }; var wipeFrom by remember(session) { mutableStateOf<ImageBitmap?>(null) }
    val glow = remember(session) { Animatable(0f) }; var pulse by remember(session) { mutableFloatStateOf(0f) }
    LaunchedEffect(hint) { if (hint != null) { val t0 = withFrameNanosCalm(); while (hint != null) { val t = withFrameNanosCalm(); pulse = ((t - t0) / 1e9f); if (pulse > 9f) hint = null } } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1400); if (cheer == s) cheer = null } }

    fun patternDone() {
        hint = null; store.playClip("calm_goal.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { glow.snapTo(1f); glow.animateTo(0f, tween(1200)) }
        val s = SandGarden.advance(now)
        if (SandGarden.won(s)) { now = s; finished = true; shout("A peaceful garden!"); scope.launch { delay(1300); store.playClip("calm_win.wav", 0, .7f); delay(400); store.recordVaultWin(game, s.garden.strokes.size, "Level $level done!", SandGarden.stars(s)) } }
        else { store.updateVaultBestScore(game, s.done); shout("${s.done} raked  ·  next: ${SandGarden.PatternNames[s.pattern]}")
            scope.launch { delay(900); wipeFrom = sheet.img; now = s; store.playClip("sand_sweep.wav", 0, .7f); wipe.snapTo(0f); wipe.animateTo(1f, tween(800, easing = FastOutSlowInEasing)); wipeFrom = null } }
    }
    fun commit() {
        if (live.size >= 2 && tool <= 2) { val before = now; now = SandGarden.stroke(now, tool, SandGarden.thin(live.toList()))
            if (hint != null && now.covered != before.covered) hint = null
            if (!finished && SandGarden.patternDone(now) && !SandGarden.patternDone(before)) patternDone() }
        live.clear()
    }

    GameTable(
        ratio = { wide -> if (wide) .74f else .70f },
        top = { m, _ ->
            val pct = (SandGarden.progress(now) * 100).toInt().coerceAtMost(100)
            if (endless) GoalCard(m, "Endless  ·  Rake ${SandGarden.PatternNames[now.pattern]}", "$pct% raked", SandGarden.progress(now) / .92f, "${now.done}", "gardens") { CalmPacePills(now.pace) { p -> store.playTap(); now = SandGarden.new(1, true, Random.nextInt(1, 1_000_000), p).copy(done = now.done); hint = null } }
            else GoalCard(m, "Level $level  ·  Rake ${SandGarden.PatternNames[now.pattern]}", "$pct% raked", (SandGarden.progress(now) / .92f).coerceAtMost(1f), "${now.garden.stones.size + now.garden.moss.size}", "placed")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); hint = SandGarden.hint(now); if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.garden.strokes.isNotEmpty() && !finished) { store.playTap(); now = SandGarden.undo(now) } },
                { ToolTile(it, Icons.Rounded.Waves, "Smooth", ready = now.garden.strokes.isNotEmpty() && !finished) { wipeFrom = sheet.img; now = SandGarden.smooth(now); hint = null; store.playClip("sand_sweep.wav", 0, .8f); scope.launch { wipe.snapTo(0f); wipe.animateTo(1f, tween(800, easing = FastOutSlowInEasing)); wipeFrom = null } } },
                { ToolTile(it, Icons.Rounded.Collections, "Gallery") { store.playTap(); gallery = true } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val w = min(maxWidth.value, maxHeight.value / SandGarden.H).dp
                Box(Modifier.size(w, w * SandGarden.H).calmBoard(14.dp)) {
                    Canvas(
                        Modifier.fillMaxSize().semantics { contentDescription = "A sand garden. Drag to rake lines; choose a stone or moss below and tap to place it." }
                            .pointerInput(session) {
                                awaitPointerEventScope {
                                    var lastX = 0f; var lastY = 0f; var walked = 0f; var buzz = 0f; var grabbed = -1; var pointer: androidx.compose.ui.input.pointer.PointerId? = null
                                    while (true) {
                                        val e = awaitPointerEvent(); val u = size.width.toFloat()
                                        val ch = e.changes.firstOrNull { pointer == null || it.id == pointer } ?: continue
                                        val x = ch.position.x / u; val y = ch.position.y / u
                                        if (ch.changedToDown()) {
                                            pointer = ch.id; lastX = x; lastY = y; walked = 0f; buzz = 0f
                                            when (tool) {
                                                0, 1, 2 -> if (!finished) { live.clear(); live += SandGarden.pack(x, y) }
                                                3 -> { val i = SandGarden.thingAt(now.garden.stones, x, y); if (i >= 0) { grabbed = i; held = i; voice.play("sand_stone.wav", 3, .4f) } else { val n = SandGarden.placeStone(now, x, y, now.garden.stones.size % 3); if (n !== now) { now = n; voice.play("sand_stone.wav", 0, .8f, force = true); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(ch.position, Color(0xFFE9DCC0), u * .05f, 6, .5f) } } }
                                                else -> { val i = SandGarden.thingAt(now.garden.moss, x, y); if (i >= 0) grabbed = i else { now = SandGarden.placeMoss(now, x, y, now.garden.moss.size % 3); voice.play("sand_moss.wav", rng.nextInt(-2, 3), .8f, force = true); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                                            }
                                            ch.consume()
                                        } else if (ch.pressed) {
                                            val d = hypot(x - lastX, y - lastY)
                                            when {
                                                tool <= 2 && live.isNotEmpty() -> if (d > .004f) {
                                                    live += SandGarden.pack(x, y); walked += d; buzz += d
                                                    if (walked > (if (tool == 2) .14f else .085f)) { walked = 0f; if (tool == 2) voice.play("sand_sweep.wav", rng.nextInt(-1, 2), .5f) else voice.play(voice.pick("sand_rake", 3, rng), rng.nextInt(-1, 2), (.35f + d * 18f).coerceAtMost(.9f)) }
                                                    if (buzz > .22f) { buzz = 0f; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                                    if (live.size > 900) { commit(); live += SandGarden.pack(x, y) }
                                                    lastX = x; lastY = y }
                                                grabbed >= 0 && tool == 3 -> { val list = now.garden.stones; val t = list.getOrNull(grabbed); if (t != null) { val nx = x.coerceIn(t.r, 1 - t.r); val ny = y.coerceIn(t.r, SandGarden.H - t.r)
                                                    if (list.withIndex().none { (j, o) -> j != grabbed && hypot(o.x - nx, o.y - ny) < o.r + t.r }) now = now.copy(garden = now.garden.copy(stones = list.toMutableList().also { it[grabbed] = t.copy(x = nx, y = ny) })) } }
                                                grabbed >= 0 && tool == 4 -> { val list = now.garden.moss; list.getOrNull(grabbed)?.let { t -> now = now.copy(garden = now.garden.copy(moss = list.toMutableList().also { it[grabbed] = t.copy(x = x.coerceIn(.04f, .96f), y = y.coerceIn(.04f, SandGarden.H - .04f)) })) } }
                                            }
                                            ch.consume()
                                        } else {
                                            if (tool <= 2) commit()
                                            if (grabbed >= 0 && tool == 3) voice.play("sand_stone.wav", -2, .6f, force = true)
                                            grabbed = -1; held = -1; pointer = null
                                        }
                                    }
                                }
                            }
                    ) {
                        val u = size.width; val tone = sandTone(dark); sheet.ensure(this, now.garden.strokes, dark)
                        val k = wipe.value; val old = wipeFrom
                        drawImage(sheet.img!!)
                        if (old != null && k < 1f) {
                            // The smoothing board sweeps across from left to right, leaving fresh sand behind it.
                            val edge = size.width * k
                            clipRect(left = edge) { drawImage(old) }
                            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, tone.lip.copy(alpha = .6f), tone.groove.copy(alpha = .3f)), edge - u * .06f, edge + u * .01f), Offset(edge - u * .06f, 0f), Size(u * .07f, size.height))
                            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98A55), Color(0xFF6E4A2C)), 0f, size.height), Offset(edge, -u * .02f), Size(u * .03f, size.height + u * .04f), CornerRadius(u * .015f))
                        }
                        if (live.size >= 2) drawSandStroke(SandStroke(tool, live.toList()), u, tone)
                        // The pattern to follow: little marks pressed with a stick, gone once raked.
                        val dot = if (dark) Color(0xFFFFF0C8) else Color(0xFF7A5A2E)
                        for ((i, g) in now.guide.withIndex()) if (now.covered[i] == '0') drawCircle(dot, u * .0055f, Offset(SandGarden.ux(g) * u, SandGarden.uy(g) * u), alpha = .6f)
                        hint?.let { (a, b, _) -> val p = .5f + .5f * sin(pulse * 5f)
                            for (i in a..b) { val g = now.guide[i]; drawCircle(Look.Honey, u * .009f, Offset(SandGarden.ux(g) * u, SandGarden.uy(g) * u), alpha = .5f + .4f * p) }
                            val g = now.guide[a]; val c = Offset(SandGarden.ux(g) * u, SandGarden.uy(g) * u)
                            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Look.Honey.copy(alpha = .8f), Color.Transparent), c, u * .06f), u * .06f, c); drawCircle(Color.White, u * (.014f + .004f * p), c)
                            val g2 = now.guide[(a + 3).coerceAtMost(b)]; val ang = atan2(SandGarden.uy(g2) - SandGarden.uy(g), SandGarden.ux(g2) - SandGarden.ux(g))
                            rotate(ang * 180f / PI.toFloat(), c) { val tip = c + Offset(u * .07f, 0f); drawLine(Look.Honey, c + Offset(u * .025f, 0f), tip, u * .008f, StrokeCap.Round); drawLine(Look.Honey, tip, tip + Offset(-u * .02f, -u * .015f), u * .008f, StrokeCap.Round); drawLine(Look.Honey, tip, tip + Offset(-u * .02f, u * .015f), u * .008f, StrokeCap.Round) } }
                        for (m in now.garden.moss) drawSandMoss(m, u, dark)
                        for ((i, s) in now.garden.stones.withIndex()) drawSandStone(s, u, dark, if (i == held) 1f else 0f)
                        if (glow.value > 0f) drawRect(Color.White.copy(alpha = .35f * glow.value))
                        drawSandFrame(u, size.height, dark)
                    }
                    SparkLayer(sparks, Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
                    CalmHintCard(hint?.third, hint?.let { SandGarden.uy(now.guide[it.first]) < SandGarden.H / 2 } ?: false) { hint = null }
                }
            }
            Spacer(Modifier.height(8.dp))
            CalmPicker(SandToolNames, tool, Modifier.widthIn(max = 420.dp).fillMaxWidth(), onPick = { i -> store.playTap(); tool = i }) { i, on -> drawSandToolIcon(i, on) }
        }
    }
    if (gallery) CalmGallery("Your gardens", shelf.items, "No gardens kept yet. Rake something you like, then keep it here.", onClose = { gallery = false }, onDelete = { i -> shelf.drop(session, i) },
        onOpen = { i -> gallery = false; now = SandGarden.open(now, shelf.items[i]); store.playClip("sand_sweep.wav", 0, .6f) }
    ) { p -> drawSandPicture(p, dark) }
    // Keeping: the gallery opens with a button to keep the garden as it is now.
    if (gallery) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        LookButton("Keep this garden", Modifier.padding(bottom = 28.dp).widthIn(max = 360.dp).fillMaxWidth(.8f)) {
            if (now.garden.strokes.isEmpty() && now.garden.stones.isEmpty() && now.garden.moss.isEmpty()) { store.showToast("Rake something first"); return@LookButton }
            shelf.keep(session, now.garden); store.playClip("sand_keep.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.showToast("Garden kept")
        }
    }
}

private suspend fun withFrameNanosCalm(): Long = androidx.compose.runtime.withFrameNanos { it }

// ==================== COVER AND GUIDE ====================

private fun sandDemoStroke(tool: Int, f: (Float) -> Pair<Float, Float>, upTo: Float = 1f): SandStroke {
    val pts = ArrayList<Int>(); var t = 0f; while (t <= upTo + 1e-4f) { val (x, y) = f(t); pts += SandGarden.pack(x, y); t += .02f }; return SandStroke(tool, pts)
}

private fun DrawScope.sandDemo(strokes: List<SandStroke>, stones: List<SandThing> = emptyList(), moss: List<SandThing> = emptyList(), guide: List<Pair<Float, Float>> = emptyList()) {
    val w = min(size.width, size.height / SandGarden.H * .9f); val h = w * SandGarden.H * .7f
    translate((size.width - w) / 2f, (size.height - h) / 2f) {
        clipRect(0f, 0f, w, h) {
            drawSandBase(w, w, h, sandTone(Look.dark)); for (s in strokes) drawSandStroke(s, w, sandTone(Look.dark))
            for ((x, y) in guide) drawCircle(if (Look.dark) Color(0xFFFFF0C8) else Color(0xFF7A5A2E), w * .0055f, Offset(x * w, y * w), alpha = .6f)
            for (m in moss) drawSandMoss(m, w, Look.dark); for (s in stones) drawSandStone(s, w, Look.dark)
        }
    }
}

internal val SandGardenCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = min(size.width, size.height) * .9f
    translate((size.width - u) / 2f, (size.height - u) / 2f) {
        val stone = SandThing(.62f, .45f, .1f, 0)
        val strokes = listOf(.11f, .19f, .27f).map { r -> sandDemoStroke(0, { t -> val a = t * 2 * PI.toFloat(); (stone.x + cos(a) * r) to (stone.y + sin(a) * r * .95f) }) } +
            listOf(.82f, .92f).map { y -> sandDemoStroke(0, { t -> (t * 1.1f - .05f) to (y + .02f * sin(t * 9f)) }) }
        clipRect(0f, 0f, u, u) { drawSandBase(u, u, u, SandDay); for (s in strokes) drawSandStroke(s, u, SandDay); drawSandMoss(SandThing(.2f, .2f, .09f, 1), u, false); drawSandStone(stone, u, false); drawSandStone(SandThing(.25f, .62f, .06f, 1), u, false) }
        drawRoundRect(Color(0xFF7A5232), Offset.Zero, Size(u, u), CornerRadius(u * .06f), style = Stroke(u * .04f))
    }
}

internal val SandGardenGuide = arcadeGuide(
    GuidePage("Drag to rake", "Draw with your finger and the rake leaves soft grooves in the sand.", 3f) { t, _ ->
        val k = calmEase(t, .2f, 2.2f); val f = { q: Float -> (.1f + q * .8f) to (.45f + .08f * sin(q * 7f)) }
        sandDemo(listOf(sandDemoStroke(0, f, k)))
        val w = min(size.width, size.height / SandGarden.H * .9f); val h = w * SandGarden.H * .7f; val (x, y) = f(k)
        drawFinger(Offset((size.width - w) / 2f + x * w, (size.height - h) / 2f + y * w), w * .18f, 1f - calmEase(t, 2.4f, 2.9f), true)
    },
    GuidePage("Follow the dots", "Each level marks a pattern with little dots. Rake over them until they are all gone.", 3.2f) { t, _ ->
        val k = calmEase(t, .3f, 2.4f); val f = { q: Float -> (.12f + q * .76f) to (.42f + .07f * sin(q * 2 * PI.toFloat() * 1.5f)) }
        val dots = (0..24).map { f(it / 24f) }.filter { it.first > .12f + k * .76f + .03f }
        sandDemo(listOf(sandDemoStroke(0, f, k)), guide = dots)
    },
    GuidePage("Stones and moss", "Choose a stone or moss below, tap to place it, and drag it where you like.", 3f) { t, _ ->
        val s = SandThing(.5f, .42f, .085f, (t * .7f).toInt() % 3); val r = listOf(.13f, .2f).map { rr -> sandDemoStroke(0, { q -> val a = q * 2 * PI.toFloat(); (s.x + cos(a) * rr) to (s.y + sin(a) * rr) }) }
        sandDemo(r, if (t > .5f) listOf(s) else emptyList(), if (t > 1.6f) listOf(SandThing(.2f, .25f, .07f, 1)) else emptyList())
    },
    GuidePage("Smooth and keep", "Smooth brushes the sand flat again. Keep your favourite gardens in the gallery.", 3f) { t, _ ->
        val strokes = listOf(.3f, .4f, .5f, .6f).map { y -> sandDemoStroke(1, { q -> q to y }) }
        val k = calmEase(t, .6f, 2.2f)
        sandDemo(strokes.map { st -> SandStroke(st.tool, st.pts.filter { SandGarden.ux(it) > k }) }.filter { it.pts.size >= 2 })
    }
)
