package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.MarbleBall
import com.topgames.core.games.MarbleMaze
import com.topgames.core.games.MarbleMazeState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Marble Maze: a maple tray with raised walls and dark holes. Tilt it to roll a glass marble into the brass cup.

@Composable
internal fun MarbleMazeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<MarbleMazeState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.walls.size == it.cols * it.rows && it.nudge.size == it.holes.size * 2 }
        PreparePuzzle(session, saved, {
            if (endless) MarbleMaze.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 3), 0, 0)
            else if (state.dailyModeActive) MarbleMaze.new(1, currentEpochDay().toInt() * 29 + 5, size = Triple(7, 9, 5))
            else MarbleMaze.new(level, levelSeed(level, 149))
        }) { MarbleMazeTable(game, state, store, prefs, endless, it) }
    }
}

private val MarbleTilt = listOf(.65f, 1f, 1.3f)

@Composable
private fun MarbleMazeTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: MarbleMazeState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var trail by remember(session) { mutableStateOf<List<Int>>(emptyList()) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val seg = remember(session, now.start, now.walls) { MarbleMaze.segments(now) }
    val ball = remember(session, now.start, now.walls) { MarbleMaze.ball(now) }
    // The tray's tilt: where the finger asks for, and where the tray is (it follows with a little lag).
    var want by remember(session) { mutableStateOf(Offset.Zero) }; var tilt by remember(session) { mutableStateOf(Offset.Zero) }
    var touch by remember(session) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    var tick by remember(session) { mutableStateOf(0L) }; var roll by remember(session) { mutableStateOf(Offset.Zero) }
    var falling by remember(session) { mutableStateOf<Pair<Offset, Offset>?>(null) }; val fall = remember(session) { Animatable(0f) }
    val pop = remember(session, now.start) { Animatable(0f) }; val rise = remember(session, now.start) { Animatable(0f) }; val sink = remember(session, now.start) { Animatable(0f) }
    var moving by remember(session, now.start) { mutableStateOf(now.seconds > 0) }
    val strength = MarbleTilt[prefs.number("tilt", 1).coerceIn(0, 2)]
    val bestKey = if (endless) "bestE" else "best${now.level}"; val best = prefs.number(bestKey, 0)
    LaunchedEffect(session, now.start) { rise.snapTo(0f); launch { rise.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }; pop.snapTo(0f); delay(350); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 380f)) }
    LaunchedEffect(session, finished, moving) { if (!finished && moving) while (true) { delay(1000); now = MarbleMaze.keep(now, ball).copy(seconds = now.seconds + 1) } }
    LaunchedEffect(trail) { if (trail.isNotEmpty()) { delay(7000); trail = emptyList() } }

    fun finish() {
        if (finished) return
        finished = true; hint = null; trail = emptyList(); want = Offset.Zero; touch = null
        val stars = MarbleMaze.stars(now); val newBest = best == 0 || now.seconds < best; if (newBest) prefs.set(bestKey, now.seconds)
        scope.launch {
            store.playClip("pool_pocket_drop.wav", 6, .5f); sink.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .55f); delay(115) } }
            store.playClip("glass_clink_chime.wav", 7, .4f)
            cheer = if (now.falls == 0) "Not one fall!" else listOf("In the cup!", "Rolled home!", "Lovely tilting!").random()
            delay(1400); cheer = null
            if (endless) {
                val points = now.points + MarbleMaze.score(now); store.updateVaultBestScore(game, points)
                rise.animateTo(0f, tween(260)); now = MarbleMaze.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 3), now.done + 1, points); finished = false; moving = false
                store.playClip("bowl_roll.wav", gain = .3f)
            } else { kept = false; store.recordVaultWin(game, MarbleMaze.score(now), if (now.falls == 0) "Not one fall!" else if (stars == 3) "Rolled home!" else "Level ${now.level} done!", stars) }
        }
    }
    fun restart() { if (finished) return; now = MarbleMaze.restart(now); ball.x = now.x; ball.y = now.y; ball.vx = 0f; ball.vy = 0f; moving = false; trail = emptyList(); store.playClip("sand_brush_soft.wav", gain = .4f); scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 380f)) } }
    fun askHint() {
        if (finished) return; now = MarbleMaze.keep(now, ball); val h = MarbleMaze.hint(now) ?: return
        hint = h; trail = MarbleMaze.path(now, MarbleMaze.cellOf(now, ball.x, ball.y)).ifEmpty { h.at.toList() }; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .45f)
    }

    // The rolling: a steady clock, the tray easing toward the finger's tilt, the marble obeying it.
    LaunchedEffect(session, now.start, now.walls) {
        var last = 0L; var lastKnock = 0L; var lastRoll = 0L
        while (isActive) {
            val t = withFrameNanos { it }; val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.034f); last = t
            tilt += (want - tilt) * (1f - kotlin.math.exp(-dt * 14f))
            if (!finished && falling == null && dt > 0f) {
                if (tilt.getDistance() > .05f) moving = true
                val e = MarbleMaze.step(now, seg, ball, tilt.x * strength, tilt.y * strength, dt)
                roll += Offset(ball.vx, ball.vy) * dt
                if (e.knock > 1.1f && t - lastKnock > 70_000_000L) { lastKnock = t; store.playClip(listOf("cradle_wood_1.wav", "cradle_wood_2.wav", "cradle_wood_3.wav")[Random.nextInt(3)], Random.nextInt(-2, 3), (e.knock / 6f).coerceIn(.08f, .6f)); if (e.knock > 3f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                val speed = sqrt(ball.vx * ball.vx + ball.vy * ball.vy)
                if (speed > 2.5f && t - lastRoll > 520_000_000L) { lastRoll = t; store.playClip("bowl_roll.wav", Random.nextInt(2, 6), (speed / 30f).coerceIn(.04f, .14f)) }
                if (e.hole >= 0) {
                    val (hx, hy) = MarbleMaze.holeAt(now, e.hole); falling = Offset(ball.x, ball.y) to Offset(hx, hy)
                    store.playClip("pool_pocket_drop.wav", -2, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        fall.snapTo(0f); fall.animateTo(1f, tween(520, easing = LinearEasing)); delay(250)
                        now = MarbleMaze.fell(now); ball.x = now.x; ball.y = now.y; ball.vx = 0f; ball.vy = 0f; falling = null
                        pop.snapTo(0f); store.playClip("bubble_pop_soft.wav", 2, .4f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 380f))
                    }
                }
                if (e.home) { ball.vx = 0f; ball.vy = 0f; now = MarbleMaze.keep(now, ball); finish() }
            }
            tick = t
        }
    }

    PuzzleRoom({ k, _ ->
        when {
            options -> false
            k == Key.DirectionLeft || k == Key.A -> { want = Offset(-.7f, 0f); scope.launch { delay(260); want = Offset.Zero }; true }
            k == Key.DirectionRight || k == Key.D -> { want = Offset(.7f, 0f); scope.launch { delay(260); want = Offset.Zero }; true }
            k == Key.DirectionUp || k == Key.W -> { want = Offset(0f, -.7f); scope.launch { delay(260); want = Offset.Zero }; true }
            k == Key.DirectionDown || k == Key.S -> { want = Offset(0f, .7f); scope.launch { delay(260); want = Offset.Zero }; true }
            k == Key.R -> { restart(); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> (now.cols + 1.1f) / (now.rows + 1.1f) }, side = if (low) 280.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} rolled home" else "") else if (state.dailyModeActive) "Today's maze" else "Level ${now.level}") + "  ·  ${now.cols} by ${now.rows}",
                    (if (finished) "In the cup!" else (if (now.falls == 0) "No falls" else if (now.falls == 1) "1 fall" else "${now.falls} falls") + "  ·  ${now.seconds / 60}:${(now.seconds % 60).toString().padStart(2, '0')}") + (if (best > 0) "  ·  best ${best / 60}:${(best % 60).toString().padStart(2, '0')}" else ""), null, { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Got it", { hint = null }, { hint = null }, m) {
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, null, null, buildList {
                        add(PuzzleTool(Icons.Rounded.RestartAlt, "Start again", ready = !finished) { restart() })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                        if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                }
            }
        ) { _ ->
            val finishedNow by rememberUpdatedState(finished)
            Box(Modifier.fillMaxSize().semantics { contentDescription = "Marble maze, ${now.cols} by ${now.rows}, ${now.holes.size} holes." }
                .pointerInput(session) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (finishedNow) return@awaitEachGesture
                        down.consume(); val reach = minOf(size.width, size.height) * .2f
                        touch = down.position to down.position
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: e.changes.first(); if (!c.pressed) break
                            c.consume(); val d = (c.position - down.position) / reach; val l = d.getDistance(); want = if (l > 1f) d / l else d; touch = down.position to c.position
                        }
                        want = Offset.Zero; touch = null
                    }
                }) {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationY = tilt.x * 6f; rotationX = -tilt.y * 6f; cameraDistance = 18f * density; val k = rise.value; scaleX = .9f + .1f * k; scaleY = .9f + .1f * k; alpha = k }
                    .drawWithCache {
                        val s = now; val u = size.width / (s.cols + 1.1f); val o = Offset(u * .55f, u * .55f)
                        onDrawBehind { marbleTray(s, u, o) }
                    }) {
                    Canvas(Modifier.fillMaxSize()) {
                        tick.let { }
                        val s = now; val u = size.width / (s.cols + 1.1f); val o = Offset(u * .55f, u * .55f)
                        if (trail.isNotEmpty()) marbleTrail(s, trail, u, o, (tick / 1_000_000L % 100_000L) / 1000f)
                        marbleCup(s, u, o, (tick / 1_000_000L % 100_000L) / 1000f, sink.value)
                        val f = falling
                        if (f != null) {
                            val k = fall.value; val p = f.first + (f.second - f.first) * smooth(k, 0f, .5f)
                            drawMarble(o + p * u, u * MarbleMaze.R * (1f - .55f * smooth(k, .2f, 1f)), roll, Offset.Zero, 1f - smooth(k, .55f, 1f), smooth(k, .3f, 1f))
                        } else if (sink.value > 0f) {
                            val c = Offset(MarbleMaze.cx(s, s.goal), MarbleMaze.cy(s, s.goal)); val p = Offset(ball.x, ball.y) + (c - Offset(ball.x, ball.y)) * sink.value
                            drawMarble(o + p * u, u * MarbleMaze.R * (1f - .22f * sink.value), roll, tilt, 1f, .35f * sink.value)
                        } else drawMarble(o + Offset(ball.x, ball.y) * u, u * MarbleMaze.R * pop.value.coerceAtLeast(0f), roll, tilt, 1f, 0f)
                    }
                }
                touch?.let { (a, b) -> Canvas(Modifier.fillMaxSize()) { marbleTiltKnob(a, b, minOf(size.width, size.height) * .2f) } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (!finished) Calm3Banner(if (endless) "e${now.done}" to now.start else now.level to now.start, (if (endless) "Endless  ·  Maze ${now.done + 1}" else "Level ${now.level}") + "  ·  Roll into the cup",
                if (now.holes.isEmpty()) "Drag anywhere to tilt the tray" else "Drag anywhere to tilt the tray. Mind the holes!", Icons.Rounded.SportsBaseball)
        }
        OptionsSheet(options, "Options", { options = false }) {
            ChoiceRow("How steep a tilt?", "Gentle is easier to steer", listOf("Gentle", "Normal", "Lively"), prefs.number("tilt", 1).coerceIn(0, 2)) { prefs.set("tilt", it) }
            if (endless) ChoiceRow("Which maze?", "Starts a new maze", listOf("Small", "Middle", "Big", "Growing"), prefs.number("size", 3)) {
                prefs.set("size", it); options = false; if (!finished) { hint = null; trail = emptyList(); now = MarbleMaze.endless(Random.nextInt(1, Int.MAX_VALUE), it, now.done, now.points); moving = false }
            }
            else Text("Put a finger anywhere on the tray and move it the way you want the marble to roll. Let go and the tray levels out.", color = Look.InkSoft)
        }
    }
}

// ==================== DRAWING ====================

private val MarbleWallTop get() = if (Look.dark) Color(0xFF9A6A45) else Color(0xFFE7BE85)
private val MarbleWallSide get() = if (Look.dark) Color(0xFF5A3A24) else Color(0xFFB07A45)

/** The tray: a maple floor in a deep frame, the start ring, holes and walls. Kept between frames. */
private fun DrawScope.marbleTray(s: MarbleMazeState, u: Float, o: Offset) {
    val dark = Look.dark; val area = Size(s.cols * u, s.rows * u)
    drawWoodFrame(u * .5f, u * .5f)
    // The floor: pale maple with long soft grain.
    drawRoundRect(Brush.linearGradient(listOf(if (dark) Color(0xFF6B4A33) else Color(0xFFF4DDB5), if (dark) Color(0xFF5A3D2A) else Color(0xFFE8C792)), o, o + Offset(area.width, area.height)), o, area, CornerRadius(u * .12f))
    clipPath(Path().apply { addRect(androidx.compose.ui.geometry.Rect(o, area)) }) {
        val r = Random(s.cols * 31 + s.rows)
        repeat(s.rows * 3) { val y = o.y + r.nextFloat() * area.height; val bend = (r.nextFloat() - .5f) * u * .6f
            drawPath(Path().apply { moveTo(o.x, y); cubicTo(o.x + area.width * .3f, y + bend, o.x + area.width * .7f, y - bend, o.x + area.width, y + bend * .4f) }, (if (dark) Color.Black else Color(0xFF9C6B3A)).copy(alpha = .05f + r.nextFloat() * .06f), style = Stroke(u * (.02f + r.nextFloat() * .05f))) }
    }
    drawInnerShade(o, area, u * .12f, u * .4f)
    // The start: a ring cut into the floor.
    val st = o + Offset(MarbleMaze.cx(s, s.start), MarbleMaze.cy(s, s.start)) * u
    drawCircle(Color.Black.copy(alpha = .12f), u * .36f, st); drawCircle(Color.White.copy(alpha = if (dark) .12f else .35f), u * .36f, st + Offset(0f, u * .02f), style = Stroke(u * .03f))
    // Holes: dark pits with a bright lower lip.
    for (i in s.holes.indices) { val (hx, hy) = MarbleMaze.holeAt(s, i); val c = o + Offset(hx, hy) * u; val r = u * MarbleMaze.HOLE
        drawCircle(Color.Black.copy(alpha = .18f), r * 1.18f, c)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF050302), Color(0xFF1A110B), Color(0xFF3B2617)), c + Offset(0f, r * .25f), r * 1.1f), r, c)
        drawArc(Color.White.copy(alpha = if (dark) .18f else .45f), 20f, 140f, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(u * .035f, cap = StrokeCap.Round))
        drawArc(Color.Black.copy(alpha = .45f), 200f, 140f, false, c - Offset(r * .92f, r * .92f), Size(r * 1.84f, r * 1.84f), style = Stroke(u * .05f, cap = StrokeCap.Round)) }
    // Walls: shadow, side and a rounded top catching the light.
    val seg = MarbleMaze.segments(s); val th = MarbleMaze.HALF * 2 * u
    fun each(f: (Offset, Offset) -> Unit) { var i = 0; while (i < seg.size) { f(o + Offset(seg[i], seg[i + 1]) * u, o + Offset(seg[i + 2], seg[i + 3]) * u); i += 4 } }
    each { a, b -> drawLine(Color.Black.copy(alpha = if (dark) .35f else .2f), a + Offset(u * .07f, u * .1f), b + Offset(u * .07f, u * .1f), th * 1.6f, StrokeCap.Round) }
    each { a, b -> drawLine(MarbleWallSide, a + Offset(0f, u * .045f), b + Offset(0f, u * .045f), th * 1.15f, StrokeCap.Round) }
    each { a, b -> drawLine(MarbleWallTop, a, b, th, StrokeCap.Round) }
    each { a, b -> drawLine(Color.White.copy(alpha = if (dark) .18f else .42f), a - Offset(0f, th * .2f), b - Offset(0f, th * .2f), th * .28f, StrokeCap.Round) }
}

/** The brass cup at the goal, gently shining. */
private fun DrawScope.marbleCup(s: MarbleMazeState, u: Float, o: Offset, t: Float, sink: Float) {
    val c = o + Offset(MarbleMaze.cx(s, s.goal), MarbleMaze.cy(s, s.goal)) * u; val r = u * MarbleMaze.CUP * 1.15f
    val shine = .5f + .5f * sin(t * 3f)
    drawCircle(Color(0xFFFFD45A).copy(alpha = .16f + .14f * shine), r * 1.7f, c)
    drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE7A0), Color(0xFFC8902A), Color(0xFF7A5112)), c - Offset(r, r), c + Offset(r, r)), r, c)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF2A1A05), Color(0xFF5A3A0E)), c + Offset(0f, r * .15f), r * .8f), r * .74f, c)
    drawCircle(Color.White.copy(alpha = .5f), r * .9f, c, style = Stroke(u * .025f))
    // A small star on the lip, so the cup reads at a glance.
    val star = Path(); for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r * .42f else r * .18f; val p = c + Offset(cos(a) * rr, sin(a) * rr) - Offset(0f, r * 1.55f + sink * u * .1f); if (k == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y) }
    star.close(); drawPath(star, Color(0xFFFFC93C)); drawPath(star, Color(0xFF9A6A12), style = Stroke(u * .02f))
}

/** The hint's trail: soft glowing dots from the marble to the cup, running along. */
private fun DrawScope.marbleTrail(s: MarbleMazeState, trail: List<Int>, u: Float, o: Offset, t: Float) {
    for (i in 0 until trail.size - 1) {
        val a = o + Offset(MarbleMaze.cx(s, trail[i]), MarbleMaze.cy(s, trail[i])) * u; val b = o + Offset(MarbleMaze.cx(s, trail[i + 1]), MarbleMaze.cy(s, trail[i + 1])) * u
        for (k in 0 until 3) { val f = (k / 3f + t * .9f) % 1f; val p = a + (b - a) * f; val wave = .5f + .5f * sin((i + f) * 1.6f - t * 6f)
            drawCircle(Color(0xFFFFE08A).copy(alpha = .35f + .45f * wave), u * (.07f + .03f * wave), p) }
    }
}

/** A glass marble with a coloured twist inside that turns as it rolls, and its shadow. */
private fun DrawScope.drawMarble(c: Offset, r: Float, roll: Offset, tilt: Offset, alpha: Float, dark: Float) {
    if (r <= .5f) return
    drawCircle(Color.Black.copy(alpha = .3f * alpha), r * 1.02f, c + Offset(r * .28f, r * .42f))
    val a = alpha.coerceIn(0f, 1f)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFD9F4FF), Color(0xFF6FC3E8), Color(0xFF1F6FA8)), c - Offset(r * .3f, r * .35f), r * 1.5f), r, c, alpha = a)
    // The twist: a ribbon across the marble whose place follows how far it has rolled.
    val dir = if (roll.getDistance() > 0f) atan2(roll.y, roll.x) else 0f; val phase = roll.getDistance() / (MarbleMaze.R * 2f)
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r * .97f)) }) {
        rotate(dir * 180f / PI.toFloat() + 90f, c) {
            val off = sin(phase) * r * .9f; val wide = (cos(phase) * .5f + .5f) * r * .35f + r * .12f
            drawOval(Color(0xFFFF5C7A).copy(alpha = .85f * a), Offset(c.x - r * 1.1f, c.y + off - wide / 2), Size(r * 2.2f, wide))
            drawOval(Color(0xFFFFC94A).copy(alpha = .7f * a), Offset(c.x - r * 1.1f, c.y + off - wide * .15f), Size(r * 2.2f, wide * .3f))
        }
    }
    drawCircle(Color.White.copy(alpha = .8f * a), r * .26f, c - Offset(r * .38f, r * .4f) - Offset(tilt.x, tilt.y) * r * .1f)
    drawCircle(Color.White.copy(alpha = .35f * a), r * .12f, c + Offset(r * .42f, r * .45f))
    drawCircle(Color(0xFF0E3A5C).copy(alpha = .5f * a), r, c, style = Stroke(r * .08f))
    if (dark > 0f) drawCircle(Color.Black.copy(alpha = dark * .85f), r * 1.01f, c)
}

/** Where the finger began and where it is: a soft ring and a pointer showing the tilt. */
private fun DrawScope.marbleTiltKnob(a: Offset, b: Offset, reach: Float) {
    val d = b - a; val l = d.getDistance(); val tip = if (l > reach) a + d / l * reach else b
    drawCircle(Color.White.copy(alpha = .14f), reach, a); drawCircle(Color.White.copy(alpha = .38f), reach, a, style = Stroke(reach * .03f))
    drawLine(Color.White.copy(alpha = .55f), a, tip, reach * .06f, StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = .85f), reach * .16f, tip); drawCircle(Color.Black.copy(alpha = .2f), reach * .16f, tip, style = Stroke(reach * .025f))
}

// ==================== COVER AND GUIDE ====================

private val MarbleSample by lazy { MarbleMaze.new(1, 8, size = Triple(5, 6, 3)) }

private fun DrawScope.marbleScene(s: MarbleMazeState, box: Size, at: Offset, ball: Offset, roll: Offset, trail: List<Int> = emptyList(), t: Float = 0f) {
    translate(at.x, at.y) {
        val old = drawContext.size; drawContext.size = box
        val u = box.width / (s.cols + 1.1f); val o = Offset(u * .55f, u * .55f)
        marbleTray(s, u, o); if (trail.isNotEmpty()) marbleTrail(s, trail, u, o, t); marbleCup(s, u, o, t, 0f); drawMarble(o + ball * u, u * MarbleMaze.R, roll, Offset.Zero, 1f, 0f)
        drawContext.size = old
    }
}
private fun DrawScope.marbleBox(s: MarbleMazeState, most: Float = .8f): Pair<Size, Offset> {
    val ratio = (s.cols + 1.1f) / (s.rows + 1.1f); val w = minOf(size.width * most, size.height * .8f * ratio); val box = Size(w, w / ratio)
    return box to Offset((size.width - box.width) / 2, (size.height * .82f - box.height) / 2)
}
/** The middle of each cell along the way, for the guide's marble to roll along. */
private fun marbleAlong(s: MarbleMazeState, k: Float): Offset {
    val p = MarbleMaze.path(s, s.start); val f = (k * (p.size - 1)).coerceIn(0f, p.size - 1f); val i = f.toInt().coerceAtMost(p.size - 2); val r = f - i
    return Offset(MarbleMaze.cx(s, p[i]) + (MarbleMaze.cx(s, p[i + 1]) - MarbleMaze.cx(s, p[i])) * r, MarbleMaze.cy(s, p[i]) + (MarbleMaze.cy(s, p[i + 1]) - MarbleMaze.cy(s, p[i])) * r)
}

internal val MarbleMazeCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = MarbleSample; val ratio = (s.cols + 1.1f) / (s.rows + 1.1f); val w = minOf(size.width * .98f, size.height * .98f * ratio); val box = Size(w, w / ratio)
    drawRect(Brush.verticalGradient(listOf(Color(0xFFBFE3F2), Color(0xFF8CC7E0))), Offset.Zero, size)
    marbleScene(s, box, Offset((size.width - box.width) / 2, (size.height - box.height) / 2), marbleAlong(s, .45f), Offset(1.3f, .4f))
}

private fun DrawScope.marbleCaption(m: TextMeasurer, text: String) { val ink = PuzzleInk(m); val c = Offset(size.width / 2, size.height * .9f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .055f), Size(size.width * .68f, size.height * .11f), CornerRadius(size.height * .055f)); with(ink) { word(text, c, size.height * .05f, Look.Ink, FontWeight.Black) } }

internal val MarbleMazeGuide = listOf(
    GuidePage("Tilt the tray", "Put a finger anywhere and move it the way you want the marble to roll.", 3.6f) { t, m ->
        val s = MarbleSample; val (box, at) = marbleBox(s); val k = smooth(t, .3f, 3f) * .5f; val p = marbleAlong(s, k)
        marbleScene(s, box, at, p, Offset(k * 8f, 0f))
        val c = at + Offset(box.width * .5f, box.height * .55f); val dir = (marbleAlong(s, k + .03f) - p).let { val l = it.getDistance(); if (l > 0f) it / l else Offset(1f, 0f) }
        marbleTiltKnob(c, c + dir * box.width * .14f, box.width * .17f); drawFinger(c + dir * box.width * .14f + Offset(0f, box.width * .05f), box.width * .22f, 1f, true)
        marbleCaption(m, "drag to tilt")
    },
    GuidePage("Into the cup", "Roll the marble all the way to the shining brass cup.", 3f) { t, m ->
        val s = MarbleSample; val (box, at) = marbleBox(s); val k = .5f + smooth(t, .2f, 2.3f) * .5f
        marbleScene(s, box, at, marbleAlong(s, k), Offset(k * 8f, 0f), t = t)
        marbleCaption(m, "the cup is the goal")
    },
    GuidePage("Mind the holes", "Roll too fast past a hole and the marble drops in. It comes back to the start.", 3f) { t, m ->
        val s = MarbleSample; val (box, at) = marbleBox(s); val (hx, hy) = MarbleMaze.holeAt(s, 0); val k = smooth(t, .3f, 1.6f)
        val from = Offset(hx, hy) + Offset(.8f, 0f); val p = from + (Offset(hx, hy) - from) * k
        translate(at.x, at.y) { val old = drawContext.size; drawContext.size = box; val u = box.width / (s.cols + 1.1f); val o = Offset(u * .55f, u * .55f)
            marbleTray(s, u, o); marbleCup(s, u, o, t, 0f); drawMarble(o + p * u, u * MarbleMaze.R * (1f - .55f * smooth(t, 1.4f, 2.2f)), Offset(k, 0f), Offset.Zero, 1f - smooth(t, 1.9f, 2.4f), smooth(t, 1.5f, 2.3f)); drawContext.size = old }
        marbleCaption(m, "gently past the holes")
    },
    GuidePage("A trail when you want one", "Hint lights a trail from the marble to the cup for a few seconds.", 3f) { t, m ->
        val s = MarbleSample; val (box, at) = marbleBox(s)
        marbleScene(s, box, at, Offset(MarbleMaze.cx(s, s.start), MarbleMaze.cy(s, s.start)), Offset.Zero, MarbleMaze.path(s, s.start), t)
        marbleCaption(m, "follow the glowing trail")
    },
)
