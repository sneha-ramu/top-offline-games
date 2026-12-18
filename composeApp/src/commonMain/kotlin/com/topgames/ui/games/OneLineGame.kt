package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.OneLine
import com.topgames.core.games.OneLineState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// One Line: dots and lines on soft paper. Draw the whole picture in one stroke, never over a line twice.

@Composable
internal fun OneLineGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<OneLineState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.xs.size == it.ys.size && it.a.size == it.b.size && it.times.size == it.a.size }
        PreparePuzzle(session, saved, {
            if (endless) OneLine.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 3), 0, 0)
            else if (state.dailyModeActive) OneLine.new(1, currentEpochDay().toInt() * 53 + 11, size = intArrayOf(4, 5, 16, 1, 1))
            else OneLine.new(level, levelSeed(level, 163))
        }) { OneLineTable(game, state, store, prefs, endless, it) }
    }
}

/** Where the dots of a drawing go on a board [w] by [h] pixels. */
private class OneLineGeo(s: OneLineState, w: Float, h: Float) {
    private val x0 = s.xs.min() / 10f; private val x1 = s.xs.max() / 10f; private val y0 = s.ys.min() / 10f; private val y1 = s.ys.max() / 10f
    val u = minOf(w / (x1 - x0 + 1.3f), h / (y1 - y0 + 1.3f)).coerceAtMost(w * .34f)
    private val o = Offset(w / 2 - (x0 + x1) / 2 * u, h / 2 - (y0 + y1) / 2 * u)
    fun dot(s: OneLineState, i: Int) = o + Offset(s.xs[i] / 10f * u, s.ys[i] / 10f * u)
    fun near(s: OneLineState, p: Offset, reach: Float): Int { var best = -1; var bd = reach; for (i in s.xs.indices) { val d = (dot(s, i) - p).getDistance(); if (d < bd) { bd = d; best = i } }; return best }
}
private fun oneLineRatio(s: OneLineState) = ((s.xs.max() - s.xs.min()) / 10f + 1.3f) / ((s.ys.max() - s.ys.min()) / 10f + 1.3f)

@Composable
private fun OneLineTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: OneLineState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var w by remember(session) { mutableStateOf(0f) }; var h by remember(session) { mutableStateOf(0f) }
    var finger by remember(session) { mutableStateOf<Offset?>(null) }
    val grow = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session, now.xs, now.a) { Animatable(0f) }; val win = remember(session, now.xs, now.a) { Animatable(0f) }
    val nudge = remember(session) { Animatable(0f) }
    LaunchedEffect(session, now.xs, now.a) { rise.snapTo(0f); rise.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(500)); glow.animateTo(.25f, tween(500)) } else glow.snapTo(0f) }
    var stuckShown by remember(session) { mutableStateOf(false) }
    LaunchedEffect(now.path, finished) { stuckShown = false; if (!finished && OneLine.stuck(now)) { delay(700); stuckShown = true; store.playClip("chime_bamboo_2.wav", -5, .35f) } }
    val total = now.times.sum(); val drawn = (now.path.size - 1).coerceAtLeast(0)

    fun finish() {
        if (finished) return
        finished = true; hint = null; finger = null
        val stars = OneLine.stars(now)
        scope.launch {
            delay(260); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .55f); delay(110) } }
            store.playClip("glass_clink_chime.wav", 7, .4f)
            val g = OneLineGeo(now, w, h); launch { for (i in now.xs.indices) { sparks.burst(g.dot(now, i), OneLineInk(i / now.xs.size.toFloat()), g.u * .22f, 6, .6f); delay(45) } }
            win.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) {
                val points = now.points + OneLine.score(now); store.updateVaultBestScore(game, points)
                cheer = listOf("One line!", "All drawn!", "Not a line twice!").random(); delay(1000); cheer = null
                rise.animateTo(0f, tween(260)); now = withContext(Dispatchers.Default) { OneLine.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 3), now.done + 1, now.points + OneLine.score(now)) }; finished = false
                store.playClip("paper_swipe_brush.wav", gain = .45f)
            } else { delay(150); kept = false; store.recordVaultWin(game, OneLine.score(now), if (now.name.isNotEmpty()) "You drew ${now.name}!" else if (stars == 3) "All in one line!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (OneLine.solved(now)) { delay(500); finish() } }

    /** The pen moves on to dot [to]; a new line grows in with a note a little higher each time. */
    fun go(to: Int) {
        if (finished || !OneLine.canGo(now, to)) return
        now = OneLine.go(now, to); hint = null; stuckShown = false
        if (now.path.size == 1) store.playClip("paper_pencil_tap.wav", 2, .5f)
        else { val k = now.path.size - 2; store.playClip("bead_note.wav", listOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24)[k % 11] - 5, .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch { grow.snapTo(0f); grow.animateTo(1f, tween(130, easing = FastOutSlowInEasing)) } }
        if (OneLine.solved(now)) finish()
    }
    fun back() { if (finished || now.path.isEmpty()) return; now = OneLine.undo(now); hint = null; store.playClip("paper_swipe_brush.wav", 3, .35f) }
    fun change(to: OneLineState) { if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .4f); if (OneLine.solved(now)) finish() }
    fun askHint() {
        if (finished || thinking) return; thinking = true
        val at = now; scope.launch { val hh = withContext(Dispatchers.Default) { OneLine.hint(at) }; thinking = false; if (now != at || hh == null) return@launch; hint = hh; if (!hh.wrong) now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .45f) }
    }
    fun follow() { val hh = hint ?: return; hint = null; if (hh.wrong) { back(); return }; if (now.path.isEmpty()) go(hh.at.first()); go(hh.put) }
    fun refuse() { store.playClip("wood_capture_thock.wav", -4, .2f); scope.launch { nudge.snapTo(1f); nudge.animateTo(0f, spring(dampingRatio = .3f, stiffness = 600f)) } }

    PuzzleRoom({ k, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(OneLine.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { back(); true }
            k == Key.R -> { change(OneLine.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> oneLineRatio(now).coerceIn(.62f, 1.45f) }, side = if (low) 280.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} drawn" else "") else if (state.dailyModeActive) "Today's drawing" else "Level ${now.level}") + (if (now.name.isNotEmpty()) "  ·  " + now.name.replaceFirstChar { it.uppercase() } else ""),
                    if (finished) "All drawn!" else "$drawn of $total lines", drawn / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Undo one" else "Show me", ::follow, { hint = null }, m) {
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.path.isNotEmpty() && !finished) ({ back() }) else null, if (now.ahead.isNotEmpty() && !finished) ({ change(OneLine.redo(now)) }) else null, buildList {
                        add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.path.isNotEmpty()) { change(OneLine.restart(now)) })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, if (thinking) "Thinking" else "Hint", ready = !finished && !thinking) { askHint() })
                        if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                }
            }
        ) { _ ->
            val nowState by rememberUpdatedState(now); val finishedNow by rememberUpdatedState(finished)
            val goNow by rememberUpdatedState(::go); val backNow by rememberUpdatedState(::back); val refuseNow by rememberUpdatedState(::refuse)
            val ink = rememberTextMeasurer(4)
            Canvas(Modifier.fillMaxSize().onSizeChanged { w = it.width.toFloat(); h = it.height.toFloat() }.semantics { contentDescription = "Drawing board, ${now.xs.size} dots. $drawn of $total lines drawn." }
                .pointerInput(session, now.xs, now.a) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (finishedNow) return@awaitEachGesture
                        val g = OneLineGeo(nowState, size.width.toFloat(), size.height.toFloat()); val reach = g.u * .45f
                        val s = nowState; val at = g.near(s, down.position, reach)
                        when {
                            s.path.isEmpty() -> { if (at < 0) return@awaitEachGesture; goNow(at) }
                            at == OneLine.end(s) -> {}
                            s.path.size == 1 && at >= 0 -> { backNow(); goNow(at) }
                            // Pressing away from the pen's end: the pen waits where it is.
                            (down.position - g.dot(s, OneLine.end(s))).getDistance() > g.u * .7f -> { refuseNow(); return@awaitEachGesture }
                        }
                        down.consume(); finger = down.position
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: e.changes.first(); if (!c.pressed) break
                            c.consume(); finger = c.position; val st = nowState
                            val to = g.near(st, c.position, g.u * .3f); if (to < 0 || to == OneLine.end(st)) continue
                            // Back along the line just drawn takes it away; on along a free line draws it.
                            if (st.path.size >= 2 && to == st.path[st.path.size - 2] && !OneLine.canGo(st, to)) backNow()
                            else if (OneLine.canGo(st, to)) goNow(to)
                        }
                        finger = null
                    }
                }) {
                val g = OneLineGeo(now, size.width, size.height)
                oneLinePaper(g.u)
                oneLineDrawing(now, g, rise.value, grow.value, win.value, finger, if (hint != null && !hint!!.wrong) hint else null, glow.value, nudge.value)
                if (win.value > 0f && now.name.isNotEmpty()) { val k = smooth(win.value, .2f, .5f); readableText(ink, now.name.replaceFirstChar { it.uppercase() } + "!", Offset(size.width / 2, size.height - g.u * .32f), g.u * .3f, Color.White, alpha = k) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (!finished) Calm3Banner(if (endless) "e${now.done}" to now.xs else now.level to now.xs, (if (endless) "Endless  ·  Drawing ${now.done + 1}" else "Level ${now.level}") + "  ·  Draw it all in one line",
                "Start on any dot. Never go over a line twice." + (if (now.times.any { it > 1 }) " Double lines are drawn twice." else "") + (if (now.way.any { it == 1 }) " Arrows go one way." else ""), Icons.Rounded.Gesture)
            OneLineStuck(stuckShown && !finished, { back() }, { change(OneLine.restart(now)) })
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Which drawings?", "Starts a new drawing", listOf("Small", "Middle", "Big", "Growing"), prefs.number("size", 3)) {
                prefs.set("size", it); options = false; if (!finished) { hint = null; now = OneLine.endless(Random.nextInt(1, Int.MAX_VALUE), it, now.done, now.points) }
            }
            else Text("Put your finger on a dot and slide along the lines. Lifting your finger is fine: carry on from the glowing end. Slide back along the last line to take it away.", color = Look.InkSoft)
        }
    }
}

@Composable
private fun BoxScope.OneLineStuck(show: Boolean, undo: () -> Unit, again: () -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .7f, stiffness = 380f)); if (k < .01f) return
    Surface(Modifier.align(Alignment.BottomCenter).padding(14.dp).widthIn(max = 380.dp).graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * 40.dp.toPx() }.semantics { contentDescription = "No lines left from here" },
        shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("No lines left from here", fontSize = 19.sp, fontWeight = FontWeight.Black)
            Text("Some lines are still grey. Take a line back, or start again from another dot.", fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LookButton("Undo", Modifier.weight(1f), quiet = true, height = 46.dp, onClick = undo); LookButton("Start again", Modifier.weight(1f), height = 46.dp, onClick = again) }
        }
    }
}

// ==================== DRAWING ====================

/** The ink colour along the line: from rose through amber to teal as the drawing goes on. */
private fun OneLineInk(t: Float): Color { val stops = listOf(Color(0xFFFF4F8B), Color(0xFFFF8A3D), Color(0xFFFFC23D), Color(0xFF3CC48A), Color(0xFF2FA7E0), Color(0xFF7A6CF0)); val f = (t.coerceIn(0f, 1f) * (stops.size - 1)); val i = f.toInt().coerceAtMost(stops.size - 2); return lerp(stops[i], stops[i + 1], f - i) }

/** Soft squared paper. */
private fun DrawScope.oneLinePaper(u: Float) {
    val dark = Look.dark
    drawRoundRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF2B2440) else Color(0xFFFFFCF5), if (dark) Color(0xFF241E36) else Color(0xFFF7EFE2))), Offset.Zero, size, CornerRadius(u * .25f))
    val step = u / 2f; val line = if (dark) Color.White.copy(alpha = .05f) else Color(0xFF6A8BC2).copy(alpha = .10f)
    var x = (size.width / 2) % step; while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.2f); x += step }
    var y = (size.height / 2) % step; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1.2f); y += step }
    drawInnerShade(Offset.Zero, size, u * .25f, u * .2f)
}

private fun DrawScope.oneLineDrawing(s: OneLineState, g: OneLineGeo, rise: Float, grow: Float, win: Float, finger: Offset?, hint: LogicHint?, glow: Float, nudge: Float) {
    val dark = Look.dark; val u = g.u; val thick = u * .11f
    val left = OneLine.left(s)
    // Lines still to draw: soft grey, double lines as two strands, one-way lines with arrows.
    for (i in s.a.indices) {
        val p = g.dot(s, s.a[i]); val q = g.dot(s, s.b[i]); val d = q - p; val l = d.getDistance(); if (l < 1f) continue
        val n = Offset(-d.y / l, d.x / l); val grey = if (dark) Color(0xFF55497A) else Color(0xFFD9D0E3); val a = rise
        if (s.times[i] == 2) { for (side in listOf(-1f, 1f)) { val done = side > 0 && left[i] < 2; if (!done) { drawLine(grey.copy(alpha = a), p + n * side * thick * .75f, q + n * side * thick * .75f, thick * .7f, StrokeCap.Round) } } }
        else if (left[i] > 0) drawLine(grey.copy(alpha = a), p, q, thick, StrokeCap.Round)
        if (s.way[i] == 1 && left[i] > 0) { val dir = d / l; val count = (l / (u * .55f)).toInt().coerceAtLeast(1)
            for (k in 1..count) { val c = p + d * (k / (count + 1f)); val tip = c + dir * thick * .9f; val back = c - dir * thick * .5f
                drawLine(if (dark) Color(0xFFB9A8E8) else Color(0xFF8C7AA8), back + n * thick * .8f, tip, thick * .32f, StrokeCap.Round); drawLine(if (dark) Color(0xFFB9A8E8) else Color(0xFF8C7AA8), back - n * thick * .8f, tip, thick * .32f, StrokeCap.Round) } }
        if (hint != null && (s.path.isNotEmpty() && OneLine.lineOf(s, OneLine.end(s), hint.put) == i || s.path.isEmpty() && OneLine.lineOf(s, hint.at.first(), hint.put) == i))
            drawLine(Color(0xFFFFD04A).copy(alpha = .35f + .55f * glow), p, q, thick * 1.7f, StrokeCap.Round)
    }
    // The line drawn so far, in ink that shifts colour as it goes, the newest stroke growing in.
    val steps = s.path.size - 1; val wave = if (win > 0f) win * 1.4f else -1f
    for (k in 0 until steps) {
        val p = g.dot(s, s.path[k]); var q = g.dot(s, s.path[k + 1]); if (k == steps - 1) q = p + (q - p) * grow
        val i = OneLine.lineOf(s, s.path[k], s.path[k + 1]); val twice = s.times[i] == 2
        val shift = if (twice) { val d = g.dot(s, s.b[i]) - g.dot(s, s.a[i]); val l = d.getDistance(); val n = Offset(-d.y / l, d.x / l); val first = s.path.subList(0, k + 1).windowed(2).none { OneLine.lineOf(s, it[0], it[1]) == i }; n * (if (first) 1f else -1f) * thick * .75f } else Offset.Zero
        val t = if (steps <= 1) 0f else k / (steps - 1f); val c = OneLineInk(t)
        val lit = if (wave >= 0f) (1f - kotlin.math.abs(wave - t) * 4f).coerceIn(0f, 1f) else 0f
        drawLine(c.copy(alpha = .25f), p + shift, q + shift, thick * (if (twice) 1.6f else 2.1f), StrokeCap.Round)
        drawLine(lerp(c, Color.White, lit * .6f), p + shift, q + shift, thick * (if (twice) .8f else 1.05f), StrokeCap.Round)
    }
    // The dots, the pen's end glowing.
    val end = OneLine.end(s)
    for (i in s.xs.indices) {
        val c = g.dot(s, i); val used = i in s.path; val r = u * .13f
        drawCircle(Color.Black.copy(alpha = .16f * rise), r * 1.08f, c + Offset(0f, r * .25f))
        drawCircle(if (dark) Color(0xFFF6F0FF) else Color.White, r * rise, c)
        drawCircle(if (used) OneLineInk(s.path.indexOf(i) / s.path.size.coerceAtLeast(1).toFloat()) else (if (dark) Color(0xFF7D6FA8) else Color(0xFFB3A6C6)), r * .55f * rise, c)
        if (hint != null && (i == hint.put || s.path.isEmpty() && i in hint.at)) drawCircle(Color(0xFFFFD04A), r * (1.6f + .4f * glow), c, style = Stroke(u * .04f))
    }
    if (end >= 0) {
        val c = g.dot(s, end) + Offset(sin(nudge * 12f) * nudge * u * .1f, 0f)
        finger?.let { f -> drawLine(OneLineInk(1f).copy(alpha = .55f), g.dot(s, end), f, thick * .45f, StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(thick * .9f, thick * .7f))) }
        drawCircle(OneLineInk(if (s.path.size <= 1) 0f else 1f).copy(alpha = .28f), u * .3f, c)
        drawCircle(OneLineInk(if (s.path.size <= 1) 0f else 1f), u * .17f, c); drawCircle(Color.White, u * .07f, c)
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.oneLineIn(s: OneLineState, box: Size, at: Offset, grow: Float = 1f, finger: Offset? = null, hint: LogicHint? = null, glow: Float = 0f) {
    translate(at.x, at.y) { val old = drawContext.size; drawContext.size = box; val g = OneLineGeo(s, box.width, box.height); oneLinePaper(g.u); oneLineDrawing(s, g, 1f, grow, 0f, finger?.let { it - at }, hint, glow, 0f); drawContext.size = old }
}
private fun DrawScope.oneLineBox(s: OneLineState): Pair<Size, Offset> { val r = oneLineRatio(s).coerceIn(.62f, 1.45f); val w = minOf(size.width * .8f, size.height * .74f * r); val box = Size(w, w / r); return box to Offset((size.width - box.width) / 2, (size.height * .82f - box.height) / 2) }
private val OneLineHouse by lazy { OneLine.Pictures.first { it.name == "a little house" } }
private val OneLineHouseWay by lazy { OneLine.finish(OneLineHouse)!! }

internal val OneLineCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = OneLineHouse.copy(path = OneLineHouseWay.take(6)); val r = oneLineRatio(s); val w = minOf(size.width * .96f, size.height * .96f * r); val box = Size(w, w / r)
    oneLineIn(s, box, Offset((size.width - box.width) / 2, (size.height - box.height) / 2), .6f)
}

private fun DrawScope.oneLineCaption(m: TextMeasurer, text: String) { val ink = PuzzleInk(m); val c = Offset(size.width / 2, size.height * .9f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .055f), Size(size.width * .68f, size.height * .11f), CornerRadius(size.height * .055f)); with(ink) { word(text, c, size.height * .05f, Look.Ink, FontWeight.Black) } }

internal val OneLineGuide = listOf(
    GuidePage("Slide from dot to dot", "Put your finger on a dot and slide along a line to the next dot.", 3.6f) { t, m ->
        val all = OneLineHouseWay; val n = (smooth(t, .3f, 3f) * (all.size - 1)).toInt(); val s = OneLineHouse.copy(path = all.take(n + 1))
        val (box, at) = oneLineBox(s); val g = OneLineGeo(s, box.width, box.height); val k = (smooth(t, .3f, 3f) * (all.size - 1)) - n
        val tip = if (n + 1 < all.size) at + g.dot(s, all[n]) + (g.dot(s, all[n + 1]) - g.dot(s, all[n])) * k else at + g.dot(s, all.last())
        oneLineIn(s, box, at, 1f, tip); drawFinger(tip + Offset(0f, g.u * .1f), g.u * 1.1f, 1f, t < 3.1f)
        oneLineCaption(m, "slide along the lines")
    },
    GuidePage("Every line, once", "Draw every grey line exactly once. Going over a line twice is not allowed.", 3f) { _, m ->
        val s = OneLineHouse.copy(path = OneLineHouseWay); val (box, at) = oneLineBox(s); oneLineIn(s, box, at)
        oneLineCaption(m, "all lines, one go")
    },
    GuidePage("Double lines and arrows", "A double line is drawn twice. An arrow line only goes the way it points.", 3f) { _, m ->
        val s = OneLine.new(30, 3); val (box, at) = oneLineBox(s); oneLineIn(s, box, at)
        oneLineCaption(m, "twice, or one way")
    },
    GuidePage("Help when you want it", "Hint lights the next line. Slide back along your last line to take it away.", 3f) { t, m ->
        val s = OneLineHouse.copy(path = OneLineHouseWay.take(3)); val (box, at) = oneLineBox(s); oneLineIn(s, box, at, hint = OneLine.hint(s), glow = .5f + .5f * sin(t * 5f))
        oneLineCaption(m, "the hint glows")
    },
)
