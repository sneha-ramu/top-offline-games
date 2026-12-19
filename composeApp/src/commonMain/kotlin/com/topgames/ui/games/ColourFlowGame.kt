package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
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
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.Flow
import com.topgames.core.games.FlowHint
import com.topgames.core.games.FlowState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Colour Flow: glass tubes on the sea bed. Join the two floats of each colour until every square is full.

@Composable
internal fun ColourFlowGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<FlowState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.lines.size == it.answer.size }
        PreparePuzzle(session, saved, { if (endless) Flow.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("size", 2) + 5) else if (state.dailyModeActive) Flow.new(level, currentEpochDay().toInt(), size = 7) else Flow.new(level, levelSeed(level, 57)) }) { first -> FlowTable(game, state, store, prefs, endless, first) }
    }
}

@Composable
private fun FlowTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: FlowState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<FlowState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }

    var held by remember(session) { mutableStateOf<Int?>(null) }; var live by remember(session) { mutableStateOf<List<List<Int>>?>(null) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }
    var hint by remember(session) { mutableStateOf<FlowHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }
    var boardSize by remember(session) { mutableStateOf(0f) }; var joined by remember(session) { mutableStateOf(-1) }; val ring = remember(session) { Animatable(1f) }; val beads = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val drift = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(session) { while (true) { drift.snapTo(0f); drift.animateTo(1f, tween(9000, easing = LinearEasing)) } }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.25f, tween(560)) } else glow.snapTo(0f) }
    LaunchedEffect(session, now.seed, prefs.number("size", 2)) { if (endless) { val g = prefs.number("size", 2); val seed = Random.nextInt(1, Int.MAX_VALUE); ahead.prepare(g) { Flow.new(now.level, seed, true, g + 5) } } }

    suspend fun next(done: Int, points: Int) {
        val g = prefs.number("size", 2); val fresh = ahead.take(g) { Flow.new(now.level, Random.nextInt(1, Int.MAX_VALUE), true, g + 5) }
        rise.animateTo(0f, tween(280)); now = fresh.copy(done = done, points = points); beads.snapTo(0f); hint = null; live = null; cursor = null; finished = false; store.playClip("liquid_pour_start.wav", 3, .35f); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; held = null; live = null; finger = null
        scope.launch {
            delay(240); haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("liquid_pour_start.wav", gain = .6f)
            launch { for (k in 0..5) { delay(150); store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 11, 14, 19)[k], .7f) } }
            beads.animateTo(1f, tween(1700, easing = LinearEasing))
            if (endless) { val points = now.points + Flow.score(now); store.updateVaultBestScore(game, points); cheer = listOf("All joined!", "Smooth!", "Lovely flow!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(250); kept = false; store.recordVaultWin(game, Flow.score(now), "Level ${now.level} flows!", Flow.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (Flow.won(now)) { delay(700); finish() } }

    fun join(c: Int) { joined = c; scope.launch { ring.snapTo(0f); ring.animateTo(1f, tween(620)) }; store.playClip("glass_clink_chime.wav", Flow.joined(now) * 2 - 4, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun lift() { val l = live; val c = held; live = null; held = null; finger = null; if (l != null && !finished) { val was = c != null && now.joined(c); now = Flow.commit(now, l); if (Flow.won(now)) finish() else if (Flow.joined(now) == now.colours && c != null && !was && now.joined(c)) scope.launch { delay(500); cheer = "Now fill every square"; delay(1500); cheer = null } } }
    fun pick(i: Int) { if (finished) return; val (c, l) = Flow.begin(now, i) ?: return; hint = null; held = c; live = l; store.playClip("bubble_pop_soft.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun moveTo(i: Int) {
        val c = held ?: return; val l = live ?: return; val to = Flow.extend(now, now.lines, l, c, i); if (to == l) return
        val grew = to[c].size > l[c].size; live = to; if (to[c].size > 1 && now.dot(to[c].last()) == c && grew) join(c) else store.playClip("bubble_pop_soft.wav", minOf(12, to[c].size), .28f)
    }
    fun askHint() { if (finished) return; val h = Flow.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; now = Flow.follow(now, h); if (h.wrong) store.playClip("eraser_swish.wav", gain = .6f) else { store.playClip("bubble_pop_soft.wav", 5, .5f); if (now.joined(h.colour)) join(h.colour); if (Flow.won(now)) finish() } }
    fun change(to: FlowState) { if (finished || to == now) return; now = to; hint = null; store.playClip("bubble_pop_soft.wav", -4, .5f) }

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0
        when {
            options -> false
            go != null -> { val to = if (cursor == null) 0 else (c / now.n + go.second).coerceIn(0, now.n - 1) * now.n + (c % now.n + go.first).coerceIn(0, now.n - 1); cursor = to; if (held != null) { moveTo(to); live?.get(held!!)?.lastOrNull()?.let { cursor = it } }; true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { if (held != null) lift() else pick(c); true }
            k == Key.Z || k == Key.U -> { change(Flow.undo(now)); true }
            k == Key.Y -> { change(Flow.redo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val shown = live ?: now.lines; val view = if (live == null) now else now.copy(lines = shown); val done = Flow.joined(view); val full = view.lines.sumOf { it.size }
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's board" else "Level ${now.level}") + "  ·  ${now.n} by ${now.n}",
                    if (finished) "All joined!" else if (now.strokes == 0 && held == null && done == 0) "Drag to match" else if (done == now.colours) "Fill the empty squares" else "$done of ${now.colours} joined", full / (now.n * now.n).toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it back" else "Draw it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Floats(view, if (low) 48.dp else 56.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.past.isNotEmpty() && !finished) ({ change(Flow.undo(now)) }) else null, if (now.next.isNotEmpty() && !finished) ({ change(Flow.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && full > 0) { change(Flow.commit(now, now.lines.map { emptyList() }, true)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val pickNow by rememberUpdatedState { i: Int -> cursor = null; pick(i) }; val moveNow by rememberUpdatedState { i: Int -> moveTo(i) }; val liftNow by rememberUpdatedState { lift() }
            key(Look.dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { seabed(now.n) } }) { } }
            FlowBoard(view, held, finger, cursor, hint, prefs.on("symbols", true), joined, { ring.value }, { beads.value }, { glow.value }, { rise.value }, { drift.value },
                Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Board of ${now.n} by ${now.n}. $done of ${now.colours} pipes joined, ${now.n * now.n - full} squares empty." }.pointerInput(session, now.n) {
                    fun cell(p: Offset) = (p.y / (size.height / now.n)).toInt().coerceIn(0, now.n - 1) * now.n + (p.x / (size.width / now.n)).toInt().coerceIn(0, now.n - 1)
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); pickNow(cell(down.position)); if (held == null) return@awaitEachGesture; finger = down.position
                        while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break; c.consume()
                            finger = c.position
                            moveNow(cell(c.position))
                            if (!c.pressed) break }
                        liftNow()
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            LaunchedEffect(finished) { if (finished) { delay(900); for (k in 0..22) { delay(34); val p = now.answer.random(); sparks.burst(Offset(Random.nextFloat(), Random.nextFloat()) * boardSize, Glass[now.answer.indexOf(p)], boardSize / now.n, 4, .6f) } } }
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Signs on the floats", "A small sign for each colour makes pairs easier to tell apart.", prefs.on("symbols", true)) { prefs.set("symbols", it) }
            if (endless) ChoiceRow("How big?", "Starts a new board", (5..10).map { "$it by $it" }, prefs.number("size", 2)) { prefs.set("size", it); options = false; if (!finished) { finished = true; scope.launch { next(now.done, now.points) } } }
        }
    }
}

/** All colours in a row; joined ones get a tick. */
@Composable
private fun Floats(s: FlowState, high: androidx.compose.ui.unit.Dp) = Surface(Modifier.fillMaxWidth().height(high), shape = RoundedCornerShape(20.dp), color = Look.Cream, shadowElevation = 6.dp) {
    val ticks = List(s.colours) { c -> animateFloatAsState(if (s.joined(c)) 1f else 0f, spring(dampingRatio = .5f, stiffness = 420f)) }; val leaf = Look.Leaf; val soft = Look.CreamDeep
    Canvas(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        val w = size.width / s.colours; val r = minOf(w * .36f, size.height * .30f)
        for (c in 0 until s.colours) { val at = Offset((c + .5f) * w, size.height / 2); val k = ticks[c].value; drawCircle(soft, r * 1.22f, at); float(c, at, r * (1f - .10f * k), true); if (k > .02f) { val q = at + Offset(r * .78f, -r * .78f); drawCircle(Color.White, r * .50f * k, q); drawCircle(leaf, r * .42f * k, q); drawTick(q + Offset(-r * .02f, r * .02f), r * .17f * k, Color.White) } }
    }
}

// ==================== THE BOARD ====================

private val Glass = listOf(Color(0xFFF0413E), Color(0xFF2E7BF0), Color(0xFFFFCB2E), Color(0xFF34B24A), Color(0xFFFF8A26), Color(0xFFFF6FB5), Color(0xFF25CFD6), Color(0xFF9B5BE8), Color(0xFFA2663A), Color(0xFFE9EEF5), Color(0xFFB6E14A), Color(0xFF5560C9))

/** The frame of driftwood and the sand under clear water, with a hollow for each square. */
private fun DrawScope.seabed(n: Int) {
    val dark = Look.dark; val t = 8.dp.toPx(); drawWoodFrame(21.dp.toPx(), t, Size(size.width + 2 * t, size.height + 2 * t), Offset(-t, -t)); val r = CornerRadius(13.dp.toPx())
    drawRoundRect(Brush.linearGradient(if (dark) listOf(Color(0xFF16305A), Color(0xFF0B1B3A)) else listOf(Color(0xFF1F6E8F), Color(0xFF0E4468)), Offset.Zero, Offset(size.width * .4f, size.height)), size = size, cornerRadius = r)
    val u = size.width / n; val g = u * .035f
    for (y in 0 until n) for (x in 0 until n) { val o = Offset(x * u + g, y * u + g); val s = Size(u - 2 * g, u - 2 * g); val q = CornerRadius(u * .20f); drawRoundRect(Color(0xFF04162B).copy(alpha = .40f), o, s, q); drawRoundRect(if (dark) Color(0xFF1B3763) else Color(0xFF17597C), o + Offset(0f, u * .035f), Size(s.width, s.height - u * .035f), q) }
    drawInnerShade(Offset.Zero, size, 13.dp.toPx(), 8.dp.toPx())
}

/** A glossy float with a small sign cut into it. */
private fun DrawScope.float(c: Int, at: Offset, r: Float, signs: Boolean) {
    val col = Glass[c]; val deep = lerp(col, Color(0xFF1A1038), .42f); drawCircle(Color(0xFF020B1C).copy(alpha = .30f), r * 1.02f, at + Offset(r * .05f, r * .16f)); drawCircle(deep, r, at)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .42f), col, lerp(col, deep, .45f)), at + Offset(-r * .30f, -r * .36f), r * 1.45f), r * .94f, at)
    if (signs) sign(c, at + Offset(0f, r * .04f), r * .46f, if (c == 9 || c == 2 || c == 10) Color(0xFF3B2A55).copy(alpha = .62f) else Color.White.copy(alpha = .88f))
    drawOval(Color.White.copy(alpha = .62f), at + Offset(-r * .52f, -r * .78f), Size(r * .62f, r * .30f)); drawArc(Color.White.copy(alpha = .28f), 30f, 80f, false, at - Offset(r * .78f, r * .78f), Size(r * 1.56f, r * 1.56f), style = Stroke(r * .09f, cap = StrokeCap.Round))
}
private fun DrawScope.sign(c: Int, o: Offset, r: Float, col: Color) {
    fun poly(n: Int, turn: Float, inner: Float = 1f) = Path().apply { val m = if (inner < 1f) n * 2 else n; for (i in 0 until m) { val a = (turn + 360f * i / m) * PI.toFloat() / 180f; val q = if (inner < 1f && i % 2 == 1) r * inner else r; val p = o + Offset(cos(a) * q, sin(a) * q); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    val line = Stroke(r * .34f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (c) {
        0 -> drawPath(Path().apply { moveTo(o.x, o.y + r * .9f); cubicTo(o.x - r * 1.5f, o.y - r * .1f, o.x - r * .8f, o.y - r * 1.2f, o.x, o.y - r * .35f); cubicTo(o.x + r * .8f, o.y - r * 1.2f, o.x + r * 1.5f, o.y - r * .1f, o.x, o.y + r * .9f); close() }, col)
        1 -> drawPath(Path().apply { moveTo(o.x, o.y - r); cubicTo(o.x + r * .3f, o.y - r * .4f, o.x + r * .8f, o.y, o.x + r * .8f, o.y + r * .35f); cubicTo(o.x + r * .8f, o.y + r * 1.2f, o.x - r * .8f, o.y + r * 1.2f, o.x - r * .8f, o.y + r * .35f); cubicTo(o.x - r * .8f, o.y, o.x - r * .3f, o.y - r * .4f, o.x, o.y - r); close() }, col)
        2 -> drawPath(poly(5, -90f, .46f), col); 3 -> drawPath(poly(3, -90f), col); 4 -> drawRoundRect(col, o - Offset(r * .74f, r * .74f), Size(r * 1.48f, r * 1.48f), CornerRadius(r * .22f))
        5 -> { for (i in 0 until 5) { val a = (i * 72f - 90f) * PI.toFloat() / 180f; drawCircle(col, r * .40f, o + Offset(cos(a), sin(a)) * (r * .58f)) } }
        6 -> for (q in listOf(-.42f, .42f)) drawPath(Path().apply { moveTo(o.x - r * .9f, o.y + r * q); quadraticTo(o.x - r * .45f, o.y + r * (q - .55f), o.x, o.y + r * q); quadraticTo(o.x + r * .45f, o.y + r * (q + .55f), o.x + r * .9f, o.y + r * q) }, col, style = line)
        7 -> drawPath(poly(4, -90f), col); 8 -> { drawLine(col, o - Offset(r * .8f, 0f), o + Offset(r * .8f, 0f), r * .44f, StrokeCap.Round); drawLine(col, o - Offset(0f, r * .8f), o + Offset(0f, r * .8f), r * .44f, StrokeCap.Round) }
        9 -> drawCircle(col, r * .66f, o, style = Stroke(r * .36f)); 10 -> drawPath(poly(6, 0f), col)
        else -> drawPath(Path().apply { moveTo(o.x + r * .35f, o.y - r * .95f); cubicTo(o.x - r * 1.4f, o.y - r * .9f, o.x - r * 1.4f, o.y + r * .9f, o.x + r * .35f, o.y + r * .95f); cubicTo(o.x - r * .35f, o.y + r * .4f, o.x - r * .35f, o.y - r * .4f, o.x + r * .35f, o.y - r * .95f); close() }, col)
    }
}

/** A round glass tube through [points]. [bright] lights it from inside. */
private fun DrawScope.tube(points: List<Offset>, w: Float, col: Color, bright: Float, alpha: Float = 1f) {
    if (points.size < 2) return
    val p = Path().apply { moveTo(points[0].x, points[0].y); for (i in 1 until points.size) { val a = points[i - 1]; val b = points[i]; if (i < points.size - 1) { val c = points[i + 1]; val r = hypot(b.x - a.x, b.y - a.y) * .42f; val into = (b - a) / hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1f); val out = (c - b) / hypot(c.x - b.x, c.y - b.y).coerceAtLeast(1f); val k = minOf(r, hypot(c.x - b.x, c.y - b.y) * .42f); val s = b - into * k; val e = b + out * k; lineTo(s.x, s.y); quadraticTo(b.x, b.y, e.x, e.y) } else lineTo(b.x, b.y) } }
    fun line(width: Float, c: Color, a: Float = 1f) = drawPath(p, c, alpha = a * alpha, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val deep = lerp(col, Color(0xFF1A1038), .45f)
    translate(w * .08f, w * .20f) { line(w * 1.02f, Color(0xFF020B1C), .30f) }; line(w, deep); line(w * .86f, lerp(col, deep, .18f * (1f - bright))); line(w * .60f, lerp(col, Color.White, .12f + .25f * bright)); translate(-w * .14f, -w * .20f) { line(w * .13f, Color.White, .62f) }
}

/** The place [t] (0..1) of the way along [points]. */
private fun along(points: List<Offset>, t: Float): Offset { val f = (t.coerceIn(0f, 1f)) * (points.size - 1); val i = f.toInt().coerceAtMost(points.size - 2).coerceAtLeast(0); return if (points.size < 2) points[0] else points[i] + (points[i + 1] - points[i]) * (f - i) }

@Composable
private fun FlowBoard(s: FlowState, held: Int?, finger: Offset?, cursor: Int?, hint: FlowHint?, signs: Boolean, joined: Int, ring: () -> Float, beads: () -> Float, glow: () -> Float, rise: () -> Float, drift: () -> Float, modifier: Modifier) {
    val dots = remember(s.answer) { s.answer.map { listOf(it.first(), it.last()) } }
    Canvas(modifier) {
        val n = s.n; val u = size.width / n
        fun mid(i: Int) = Offset((i % n + .5f) * u, (i / n + .5f) * u)
        val w = u * .44f; val up = rise(); val b = beads(); val d = drift()
        // A square takes on a breath of the colour that runs through it.
        s.lines.forEachIndexed { c, l -> if (l.size > 1) for (i in l) drawRoundRect(Glass[c], mid(i) - Offset(u * .465f, u * .465f), Size(u * .93f, u * .93f), CornerRadius(u * .20f), alpha = if (c == held) .34f else .22f) }
        hint?.let { h -> val g = glow(); val way = (listOf(h.from) + h.path).map(::mid); val col = if (h.wrong) Color(0xFFFF8CA3) else Color.White; for (i in h.path) drawRoundRect(col, mid(i) - Offset(u * .44f, u * .44f), Size(u * .88f, u * .88f), CornerRadius(u * .20f), alpha = .14f + .20f * g); if (!h.wrong) tube(way, w * (.80f + .10f * g), Glass[h.colour], .6f, .35f + .35f * g) }
        s.lines.forEachIndexed { c, l ->
            if (l.size > 1) { val pts = l.map(::mid); val full = s.joined(c); tube(pts, if (c == held) w * 1.10f else w, Glass[c], if (b > 0f) sin((b * 1.6f).coerceIn(0f, 1f) * PI.toFloat()) else 0f, up.coerceIn(0f, 1f))
                // Little bubbles drift through finished tubes, and at the end light runs through all of them.
                if (full) { val long = pts.size - 1; for (k in 0 until (long / 3).coerceIn(1, 4)) { val t = (d * 2f + k / (long / 3f).coerceIn(1f, 4f)) % 1f; drawCircle(Color.White, w * .11f, along(pts, t) + Offset(0f, sin(t * 20f) * w * .10f), alpha = .45f * sin(t * PI.toFloat())) } }
                if (b > 0f && b < 1f) { val long = (pts.size - 1).toFloat(); for (k in 0..17) { val t = b * 1.35f - k * .09f / long; if (t in 0f..1f) drawCircle(Color.White, w * (.40f - k * .018f), along(pts, t), alpha = (.30f - k * .015f)) } } }
        }
        hint?.let { h -> if (h.wrong) { val g = glow(); for (i in h.path) drawRoundRect(Color(0xFFFF8CA3), mid(i) - Offset(u * .44f, u * .44f), Size(u * .88f, u * .88f), CornerRadius(u * .20f), style = Stroke(u * .06f), alpha = .5f + .5f * g) } }
        dots.forEachIndexed { c, (a, z) -> for (i in listOf(a, z)) {
            val at = mid(i); val far = (i % n + i / n) / (2f * n); val k = ((up * 1.6f - far * .6f) / .9f).coerceIn(0f, 1f).let { if (it < 1f) it * (1f + .35f * sin(it * PI.toFloat())) else 1f }; val mine = c == held; val pulse = if (hint != null && hint.colour == c) glow() * .08f else if (b > 0f) .14f * sin((b * 3f % 1f) * PI.toFloat()) else if (mine) .08f else 0f
            if (c == joined && ring() < 1f) { val q = ring(); drawCircle(Color.White, u * (.34f + .42f * q), at, style = Stroke(u * .07f * (1f - q)), alpha = 1f - q) }
            float(c, at, u * .345f * k * (1f + pulse), signs)
        } }
        if (held != null) { val tip = s.lines[held].lastOrNull(); if (tip != null && !(s.joined(held))) { drawCircle(Glass[held], w * .66f, mid(tip), alpha = .95f); drawCircle(Color.White, w * .26f, mid(tip) - Offset(w * .14f, w * .16f), alpha = .65f) }; if (finger != null) { drawCircle(Glass[held], u * .95f, finger, alpha = .20f); drawCircle(Color.White, u * .95f, finger, style = Stroke(1.5.dp.toPx()), alpha = .25f) } }
        if (cursor != null) drawRoundRect(Color.White, mid(cursor) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .2f), style = Stroke(u * .06f))
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.miniSea(n: Int, rows: Int, u: Float, o: Offset, inside: DrawScope.(mid: (Int, Int) -> Offset) -> Unit) = translate(o.x, o.y) {
    val t = u * .18f; drawWoodFrame(u * .34f, t, Size(n * u + 2 * t, rows * u + 2 * t), Offset(-t, -t)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFF1F6E8F), Color(0xFF0E4468)), Offset.Zero, Offset(n * u * .4f, rows * u)), size = Size(n * u, rows * u), cornerRadius = CornerRadius(u * .18f))
    for (y in 0 until rows) for (x in 0 until n) { val q = Offset(x * u + u * .035f, y * u + u * .035f); drawRoundRect(Color(0xFF04162B).copy(alpha = .4f), q, Size(u * .93f, u * .93f), CornerRadius(u * .2f)); drawRoundRect(Color(0xFF17597C), q + Offset(0f, u * .035f), Size(u * .93f, u * .895f), CornerRadius(u * .2f)) }
    inside { x, y -> Offset((x + .5f) * u, (y + .5f) * u) }
}
private val Demo = listOf(0 to listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2, 2 to 2), 1 to listOf(1 to 0, 1 to 1, 2 to 1, 3 to 1, 3 to 2), 2 to listOf(2 to 0, 3 to 0))
/** Draws the small sample board with each colour as far as [far] says (0..1). */
private fun DrawScope.demo(mid: (Int, Int) -> Offset, u: Float, far: (Int) -> Float, light: Float = 0f) { for ((c, p) in Demo) { val pts = p.map { mid(it.first, it.second) }; val f = far(c) * (pts.size - 1); if (f > .05f) { for ((i, q) in p.withIndex()) if (i <= f + .5f) drawRoundRect(Glass[c], pts[i] - Offset(u * .465f, u * .465f), Size(u * .93f, u * .93f), CornerRadius(u * .2f), alpha = .26f); tube(pts.take(f.toInt() + 1) + (if (f % 1f > .02f) listOf(along(pts, far(c))) else emptyList()), u * .44f, Glass[c], light) } }; for ((c, p) in Demo) for (q in listOf(p.first(), p.last())) float(c, mid(q.first, q.second), u * .345f * (1f + .1f * light), true) }

internal val ColourFlowCover: DrawScope.(TextMeasurer) -> Unit = { _ -> val u = minOf(size.width * .82f / 4.4f, size.height * .80f / 3.4f); miniSea(4, 3, u, Offset((size.width - 4 * u) / 2, (size.height - 3 * u) / 2)) { mid -> demo(mid, u, { 1f }, .15f) } }

internal val ColourFlowGuide = listOf(
    GuidePage("Join the pairs", "Put your finger on a float and draw a pipe to its twin. Pipes never cross.", 3.2f) { t, _ ->
        val u = minOf(size.width * .80f / 4f, size.height * .80f / 3f); val o = Offset((size.width - 4 * u) / 2, (size.height - 3 * u) / 2); val k = smooth(t, .8f, 2.1f)
        miniSea(4, 3, u, o) { mid -> demo(mid, u, { if (it == 0) k else 0f }) }
        val pts = Demo[0].second.map { o + Offset((it.first + .5f) * u, (it.second + .5f) * u) }; val away = Offset(size.width * .05f, size.height); drawFinger(away + (along(pts, k) - away) * smooth(t, .2f, .7f) + Offset(u * .1f, u * .15f), u * .8f, 1f - smooth(t, 2.3f, 2.8f), pressed = t in .7f..2.15f)
    },
    GuidePage("Fill every square", "The board is done when all pipes are joined and no square is left empty.", 3.4f) { t, _ ->
        val u = minOf(size.width * .80f / 4f, size.height * .80f / 3f); val o = Offset((size.width - 4 * u) / 2, (size.height - 3 * u) / 2)
        miniSea(4, 3, u, o) { mid -> demo(mid, u, { c -> smooth(t, .3f + c * .7f, .9f + c * .7f) }, sin(smooth(t, 2.3f, 3.2f) * PI.toFloat())) }
    },
    GuidePage("Change your mind", "Draw over a pipe to cut it, or touch a float to start that colour again. Nothing is ever lost.", 3.4f) { t, _ ->
        val u = minOf(size.width * .80f / 4f, size.height * .80f / 3f); val o = Offset((size.width - 4 * u) / 2, (size.height - 3 * u) / 2); val k = smooth(t, .9f, 1.8f)
        miniSea(4, 3, u, o) { mid -> val cut = k > .35f; demo(mid, u, { c -> if (c == 0) (if (cut) .25f else 1f) else 0f }); val pts = listOf(mid(1, 0), mid(1, 1), mid(1, 2)); val f = k * 2f; if (f > .05f) { tube(pts.take(f.toInt() + 1) + (if (f % 1f > .02f) listOf(along(pts, k)) else emptyList()), u * .44f, Glass[1], 0f); float(1, pts[0], u * .345f, true) } }
        val a = o + Offset(1.5f * u, .5f * u); val b = o + Offset(1.5f * u, 2.5f * u); val away = Offset(size.width, size.height); drawFinger(away + (a + (b - a) * k - away) * smooth(t, .2f, .8f) + Offset(u * .1f, u * .15f), u * .8f, 1f - smooth(t, 2.4f, 2.9f), pressed = t in .8f..2f)
    }
)
