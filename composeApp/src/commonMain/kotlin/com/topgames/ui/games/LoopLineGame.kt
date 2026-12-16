package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.LoopLine
import com.topgames.core.games.LoopLineState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Loop Line: one closed loop drawn on a frosty slate between the dots. Each number counts the sides of its square the loop uses.

@Composable
internal fun LoopLineGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<LoopLineState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.clues.size == it.w * it.h && it.edges.size == it.answer.size }
        PreparePuzzle(session, saved, {
            if (endless) LoopLine.new(level, Random.nextInt(1, Int.MAX_VALUE), true, loopLineLoopSize(prefs)) else if (state.dailyModeActive) LoopLine.new(level, currentEpochDay().toInt() * 31 + 59, size = 7) else LoopLine.new(level, levelSeed(level, 59))
        }) { LoopLineLoopTable(game, state, store, prefs, endless, it) }
    }
}
private fun loopLineLoopSize(prefs: PuzzlePrefs) = listOf(5, 7, 8, 10)[prefs.number("size", 1).coerceIn(0, 3)]

@Composable
private fun LoopLineLoopTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: LoopLineState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<LoopLineState>(scope) }
    var now by remember(session) { mutableStateOf(first) }; val w = now.w; val h = now.h
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val showBreaks = prefs.on("breaks", true); val dimMet = prefs.on("dim", true)
    var crossing by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardPx by remember(session) { mutableStateOf(Size(1f, 1f)) }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shine = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(650, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = loopLineLoopSize(prefs); ahead.prepare(z) { LoopLine.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val breaks = remember(now.edges, showBreaks) { if (showBreaks) LoopLine.breaks(now) else emptySet<Int>() to emptySet() }
    val met = remember(now.edges, dimMet) { if (dimMet) LoopLine.met(now) else emptySet() }
    val closed = remember(now.edges) { LoopLine.closed(now) }

    suspend fun next(done: Int, points: Int) {
        val z = loopLineLoopSize(prefs); val f = ahead.take(z) { LoopLine.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); shine.snapTo(0f); hint = null; finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(650, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("glass_clink_chime.wav", listOf(0, 4, 7, 12, 16, 19)[k], .6f); delay(160) } }
            launch { val g = LoopLine.grid(now); val u = boardPx.width / w; repeat(14) { val k = now.answer.indices.filter { now.answer[it] == 1 }.random(); val (a, b) = g.ends[k].let { it[0] to it[1] }; val p = (Offset(a % (w + 1) * u, a / (w + 1) * u) + Offset(b % (w + 1) * u, b / (w + 1) * u)) / 2f; sparks.burst(p, LoopLineIceSparks.random(), u, 6, .7f); delay(80) } }
            shine.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) { val points = now.points + LoopLine.score(now); store.updateVaultBestScore(game, points); cheer = listOf("Loop closed!", "Clean loop!", "Well done!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(250); kept = false; store.recordVaultWin(game, LoopLine.score(now), "Level ${now.level} done!", LoopLine.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (LoopLine.won(now)) { delay(700); finish() } }

    fun after(before: LoopLineState) {
        hint = null
        if (LoopLine.won(now)) { finish(); return }
        if (LoopLine.closed(now) && !LoopLine.closed(before)) { store.playClip("sugar_no.wav", gain = .35f); store.showToast("The loop is closed, but some numbers are not met yet.") }
    }
    /** Marks an edge the way the chosen mode says, or takes the mark away if it is already there. */
    fun touchEdge(k: Int, v: Int? = null) {
        if (finished) return
        val want = v ?: (if (crossing) LoopLine.CROSS else LoopLine.LINE).let { if (now.edges[k] == it) 0 else it }
        val before = now; now = LoopLine.mark(now, k, want); if (now == before) return
        when (want) { LoopLine.LINE -> store.playClip("paper_pencil_tap.wav", 2, .55f); LoopLine.CROSS -> store.playClip("paper_pencil_tap.wav", -3, .35f); else -> store.playClip("eraser_swish.wav", gain = .35f) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); after(before)
    }
    fun askHint() { if (finished) return; val hh = LoopLine.hint(now) ?: return; hint = hh; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val hh = hint ?: return; hint = null; val before = now; now = LoopLine.follow(now, hh); store.playClip(if (hh.wrong) "eraser_swish.wav" else "paper_pencil_tap.wav", gain = .55f); after(before) }
    fun change(to: LoopLineState) { if (finished || to == now) return; val before = now; now = to; store.playClip("eraser_swish.wav", gain = .45f); after(before) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(LoopLine.redo(now)); true }
            k == Key.Z && cmd -> { change(LoopLine.undo(now)); true }
            k == Key.X || k == Key.Spacebar -> { crossing = !crossing; true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val lines = LoopLine.lines(now); val need = now.answer.count { it == 1 }
        GameTable(
            ratio = { _ -> w / h.toFloat() }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's loop" else "Level ${now.level}  ·  ${LoopLine.Grades[now.grade]}") + "  ·  $w by $h",
                    if (finished) "Solved!" else if (breaks.first.isNotEmpty() || breaks.second.isNotEmpty()) "A rule is broken" else if (closed) "Closed, check the numbers" else "$lines lines drawn", (lines / need.toFloat()).coerceAtMost(1f), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it away" else if (hint?.put == LoopLine.CROSS) "Cross it" else "Draw it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(crossing, "Line", "Cross", if (low) 46.dp else 54.dp, { crossing = it; store.playTap() }) { right ->
                            val c = center; val r = size.minDimension * .3f
                            if (right) { val col = if (Look.dark) Color(0xFFB9C8E0) else Color(0xFF5B6E8C); drawLine(col, c - Offset(r, r) * .7f, c + Offset(r, r) * .7f, r * .3f, StrokeCap.Round); drawLine(col, c + Offset(-r, r) * .7f, c + Offset(r, -r) * .7f, r * .3f, StrokeCap.Round) }
                            else { drawLine(LoopLineIce.line, c - Offset(r * 1.2f, 0f), c + Offset(r * 1.2f, 0f), r * .38f, StrokeCap.Round); drawCircle(LoopLineIce.dot, r * .26f, c - Offset(r * 1.2f, 0f)); drawCircle(LoopLineIce.dot, r * .26f, c + Offset(r * 1.2f, 0f)) }
                        }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(LoopLine.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(LoopLine.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.edges.any { it != 0 }) { change(LoopLine.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val touchNow by rememberUpdatedState(::touchEdge); val crossNow by rememberUpdatedState(crossing)
            Box(Modifier.align(androidx.compose.ui.Alignment.Center).fillMaxSize().padding(6.dp)) {
                LoopLineLoopBoard(LoopLineLoopView(now, breaks, met, closed, hint, { glow.value }, { rise.value }, { shine.value }),
                    Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = "Loop board, $w by $h squares, $lines lines drawn." }.pointerInput(session, w, h) {
                        val g = LoopLine.grid(w, h)
                        fun u() = size.width / w.toFloat()
                        /** The edge nearest a point, if the point is close enough to it. */
                        fun edgeAt(p: Offset): Int? {
                            val u = u(); val fx = p.x / u; val fy = p.y / u; val x = fx.toInt().coerceIn(0, w - 1); val y = fy.toInt().coerceIn(0, h - 1); val dx = fx - x; val dy = fy - y
                            val near = listOf(dy to g.top(x, y), 1 - dy to g.top(x, y + 1), dx to g.left(x, y), 1 - dx to g.left(x + 1, y)).minBy { it.first }
                            return if (near.first < .42f) near.second else null
                        }
                        fun cornerAt(p: Offset): Int? { val u = u(); val x = (p.x / u + .5f).toInt(); val y = (p.y / u + .5f).toInt(); if (x !in 0..w || y !in 0..h) return null; return if (abs(p.x - x * u) < u * .32f && abs(p.y - y * u) < u * .32f) y * (w + 1) + x else null }
                        awaitEachGesture {
                            val down = awaitFirstDown(); down.consume(); var corner = cornerAt(down.position); var moved = false; var paint: Int? = null
                            while (true) {
                                val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break
                                // Sliding from dot to dot draws the line between them (or crosses it in Cross mode).
                                val at = cornerAt(c.position) ?: continue
                                val from = corner; if (from == null) { corner = at; continue }; if (at == from) continue
                                val k = g.corner[from].firstOrNull { it in g.corner[at] }
                                if (k != null) { moved = true; val v = paint ?: (if (crossNow) LoopLine.CROSS else LoopLine.LINE).let { want -> if (now.edges[k] == want) 0 else want }.also { paint = it }; touchNow(k, v) }
                                corner = at
                            }
                            if (!moved) edgeAt(down.position)?.let { touchNow(it, null) }
                        }
                    })
                SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show broken rules", "A number with too many lines, or a branching corner, turns red", showBreaks) { prefs.set("breaks", it) }
            SwitchRow("Fade met numbers", "A number with all its lines drawn fades back", dimMet) { prefs.set("dim", it) }
            if (endless) ChoiceRow("How big?", "Starts a new board", listOf("5 by 5", "7 by 7", "8 by 8", "10 by 10"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
        }
    }
}

// ==================== THE FROSTY SLATE ====================

private val LoopLineIceSparks = listOf(Color(0xFFDDF3FF), Color(0xFF9FD8FF), Color(0xFFFFFFFF), Color(0xFFB8E1FF))

private object LoopLineIce {
    val bed get() = if (Look.dark) Color(0xFF1B2733) else Color(0xFFF4F9FD)
    val bedLow get() = if (Look.dark) Color(0xFF121B24) else Color(0xFFE2EEF7)
    val rim get() = if (Look.dark) Color(0xFF5E7A94) else Color(0xFFB7CCDD)
    val dot get() = if (Look.dark) Color(0xFFC9DDF0) else Color(0xFF3E5670)
    val number get() = if (Look.dark) Color(0xFFEAF4FF) else Color(0xFF22344A)
    val line get() = if (Look.dark) Color(0xFF7FCBFF) else Color(0xFF2B6CB0)
    val cross get() = if (Look.dark) Color(0xFF7E92A8) else Color(0xFF9AAABB)
    val done = Color(0xFF7FE0FF)
}

private fun DrawScope.loopLineDrawFrost(w: Int, h: Int) {
    val u = size.width / w; val t = u * .32f; val r = CornerRadius(u * .3f)
    drawRoundRect(Color.Black.copy(alpha = .12f), Offset(-t, -t + t * .3f), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Brush.linearGradient(listOf(lerp(LoopLineIce.rim, Color.White, .5f), LoopLineIce.rim, lerp(LoopLineIce.rim, Color.Black, .2f)), Offset(-t, -t), Offset(size.width + t, size.height + t)), Offset(-t, -t), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Brush.linearGradient(listOf(LoopLineIce.bed, LoopLineIce.bedLow), Offset(-t * .8f, -t * .8f), Offset(size.width, size.height)), Offset(-t * .8f, -t * .8f), Size(size.width + 1.6f * t, size.height + 1.6f * t), CornerRadius(r.x + t * .8f))
    // Frost in the corners.
    val rng = Random(w * 31 + h); repeat(w * h / 2 + 8) { val c = Offset(if (rng.nextBoolean()) rng.nextFloat() * size.width * .3f else size.width - rng.nextFloat() * size.width * .3f, if (rng.nextBoolean()) rng.nextFloat() * size.height * .25f else size.height - rng.nextFloat() * size.height * .25f); drawCircle(Color.White.copy(alpha = if (Look.dark) .04f else .5f), u * (.05f + rng.nextFloat() * .2f), c) }
}

private class LoopLineLoopView(val s: LoopLineState, val breaks: Pair<Set<Int>, Set<Int>>, val met: Set<Int>, val closed: Boolean, val hint: LogicHint?, val glow: () -> Float, val rise: () -> Float, val shine: () -> Float)

private fun DrawScope.loopLineEdgeEnds(g: LoopLine.Grid, k: Int, u: Float): Pair<Offset, Offset> { val (a, b) = g.ends[k].let { it[0] to it[1] }; return Offset(a % (g.w + 1) * u, a / (g.w + 1) * u) to Offset(b % (g.w + 1) * u, b / (g.w + 1) * u) }
private fun DrawScope.loopLineDrawCross(c: Offset, u: Float, col: Color, a: Float = 1f) { val d = u * .09f; drawLine(col, c - Offset(d, d), c + Offset(d, d), u * .045f, StrokeCap.Round, alpha = a); drawLine(col, c + Offset(-d, d), c + Offset(d, -d), u * .045f, StrokeCap.Round, alpha = a) }

@Composable
private fun LoopLineLoopBoard(v: LoopLineLoopView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark, s.w, s.h) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { loopLineDrawFrost(s.w, s.h) } }) { } }
    Canvas(modifier) {
        val g = LoopLine.grid(s); val w = s.w; val u = size.width / w; val hh = v.hint; val rise = v.rise(); val shine = v.shine()
        if (hh != null) {
            for (c in hh.because) if (c >= 0) drawRoundRect(Paper.proof, Offset(c % w * u + u * .08f, c / w * u + u * .08f), Size(u * .84f, u * .84f), CornerRadius(u * .16f), alpha = .8f) else { val vtx = -1 - c; drawCircle(Paper.proof, u * .28f, Offset(vtx % (w + 1) * u, vtx / (w + 1) * u)) }
            for (k in hh.at) { val (a, b) = loopLineEdgeEnds(g, k, u); drawLine(if (hh.wrong) Paper.wrongFill else Paper.answer, a, b, u * .22f, StrokeCap.Round, alpha = v.glow()) }
        }
        for (c in v.breaks.first) drawRoundRect(Paper.wrongFill, Offset(c % w * u + u * .1f, c / w * u + u * .1f), Size(u * .8f, u * .8f), CornerRadius(u * .16f), alpha = .9f)
        // Numbers.
        for (c in s.clues.indices) { val n = s.clues[c]; if (n < 0) continue; val p = Offset((c % w + .5f) * u, (c / w + .5f) * u); val bad = c in v.breaks.first
            with(ink) { word("$n", p, u * .52f, if (bad) Paper.wrong else LoopLineIce.number, FontWeight.Bold, (if (c in v.met && !bad) .38f else 1f) * rise) } }
        // Lines and crosses.
        val glowA = if (v.closed) .55f else .22f
        for (k in s.edges.indices) { if (s.edges[k] != LoopLine.LINE) continue; val (a, b) = loopLineEdgeEnds(g, k, u); drawLine(LoopLineIce.line.copy(alpha = glowA * rise), a, b, u * .22f, StrokeCap.Round) }
        for (k in s.edges.indices) { val (a, b) = loopLineEdgeEnds(g, k, u); when (s.edges[k]) { LoopLine.LINE -> { drawLine(lerp(LoopLineIce.line, LoopLineIce.done, shine), a, b, u * .10f, StrokeCap.Round, alpha = rise); drawLine(Color.White.copy(alpha = .35f * rise), a, b, u * .03f, StrokeCap.Round) }; LoopLine.CROSS -> loopLineDrawCross((a + b) / 2f, u, LoopLineIce.cross, rise) } }
        if (hh != null && !hh.wrong) for (k in hh.at) { val (a, b) = loopLineEdgeEnds(g, k, u); if (hh.put == LoopLine.LINE) drawLine(LoopLineIce.line, a, b, u * .10f, StrokeCap.Round, alpha = .45f * v.glow()) else loopLineDrawCross((a + b) / 2f, u, LoopLineIce.cross, v.glow()) }
        // Dots.
        for (vtx in g.corner.indices) { val p = Offset(vtx % (w + 1) * u, vtx / (w + 1) * u); val bad = vtx in v.breaks.second; drawCircle(if (bad) Paper.wrong else LoopLineIce.dot, u * (if (bad) .09f else .055f), p, alpha = rise) }
        if (shine in .01f..0.99f) drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f), Color.Transparent), Offset(size.width * (shine * 2 - .6f), 0f), Offset(size.width * (shine * 2 - .2f), size.height)))
    }
}

// ==================== COVER AND GUIDE ====================

/** A 3 by 3 example: the loop runs round five squares. Edge marks: 1 line, 2 cross. */
private val LoopLineGuideClues = listOf(2, 2, -1, 1, 2, -1, 3, 2, 0)
private val LoopLineGuideLoop: List<Int> = run {
    val g = LoopLine.grid(3, 3); val inside = setOf(0, 1, 3, 4, 6)
    List(g.count) { k -> val (a, b) = g.sides[k].let { it[0] to it[1] }; if ((a >= 0 && a in inside) != (b >= 0 && b in inside)) 1 else 0 }
}
private fun DrawScope.loopLineMiniLoop(ink: PuzzleInk, w: Int, h: Int, clues: List<Int>, edges: List<Int>, u: Float, o: Offset, closed: Boolean = false, lit: Set<Int> = emptySet()) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w * u, h * u); loopLineDrawFrost(w, h); drawContext.size = old
    val g = LoopLine.grid(w, h)
    for (c in lit) drawRoundRect(Paper.proof, Offset(c % w * u + u * .08f, c / w * u + u * .08f), Size(u * .84f, u * .84f), CornerRadius(u * .16f))
    for (c in clues.indices) if (clues[c] >= 0) with(ink) { word("${clues[c]}", Offset((c % w + .5f) * u, (c / w + .5f) * u), u * .5f, LoopLineIce.number, FontWeight.Bold) }
    for (k in edges.indices) { val (a, b) = loopLineEdgeEnds(g, k, u); when (edges[k]) { 1 -> { drawLine(LoopLineIce.line.copy(alpha = if (closed) .5f else .2f), a, b, u * .22f, StrokeCap.Round); drawLine(LoopLineIce.line, a, b, u * .10f, StrokeCap.Round) }; 2 -> loopLineDrawCross((a + b) / 2f, u, LoopLineIce.cross) } }
    for (vtx in g.corner.indices) drawCircle(LoopLineIce.dot, u * .055f, Offset(vtx % (w + 1) * u, vtx / (w + 1) * u))
}
private fun DrawScope.loopLineLoopBox(cols: Int, rows: Int): Pair<Float, Offset> { val u = minOf(size.width * .6f / cols, size.height * .6f / rows); return u to Offset((size.width - cols * u) / 2, size.height * .1f + (size.height * .6f - rows * u) / 2) }
private fun DrawScope.loopLineLoopCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .065f), Size(size.width * .64f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .058f, Look.Ink, FontWeight.Black) } }
/** The loop's edges in drawing order, for the animations. */
private val LoopLineGuideOrder: List<Int> = run {
    val g = LoopLine.grid(3, 3); val lines = LoopLineGuideLoop.indices.filter { LoopLineGuideLoop[it] == 1 }.toMutableList(); val out = ArrayList<Int>(); var at = g.ends[lines[0]][0]
    while (lines.isNotEmpty()) { val k = lines.first { at in g.ends[it] }; lines -= k; out += k; at = g.ends[k].first { it != at } }
    out
}

internal val LoopLineCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width * .7f / 3f, size.height * .7f / 3f)
    loopLineMiniLoop(PuzzleInk(m), 3, 3, LoopLineGuideClues, LoopLineGuideLoop, u, Offset((size.width - 3 * u) / 2, (size.height - 3 * u) / 2), closed = true)
}

internal val LoopLineGuide = listOf(
    GuidePage("Draw one loop", "Join the dots into one closed loop. It never crosses or branches.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = loopLineLoopBox(3, 3); val k = (smooth(t, .2f, 3f) * LoopLineGuideOrder.size).toInt()
        val shown = LoopLineGuideOrder.take(k).toSet(); loopLineMiniLoop(ink, 3, 3, List(9) { -1 }, LoopLineGuideLoop.indices.map { if (it in shown) 1 else 0 }, u, o, closed = k >= LoopLineGuideOrder.size); loopLineLoopCaption(ink, if (k >= LoopLineGuideOrder.size) "closed!" else "dot to dot")
    },
    GuidePage("Numbers count sides", "A number says how many of its four sides the loop uses. Squares without one can have any.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = loopLineLoopBox(3, 3); val pick = listOf(6, 0, 8)[(t / 1.2f).toInt().coerceIn(0, 2)]
        loopLineMiniLoop(ink, 3, 3, LoopLineGuideClues, LoopLineGuideLoop, u, o, true, setOf(pick)); loopLineLoopCaption(ink, "this ${LoopLineGuideClues[pick]} uses ${LoopLineGuideClues[pick]} side${if (LoopLineGuideClues[pick] == 1) "" else "s"}")
    },
    GuidePage("Cross what can't be", "Switch to Cross to mark sides the loop can't use. A 0 crosses all four.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = loopLineLoopBox(3, 3); val g = LoopLine.grid(3, 3); val crossed = if (t > 1f) g.ring[8].toSet() else emptySet()
        loopLineMiniLoop(ink, 3, 3, LoopLineGuideClues, LoopLineGuideLoop.indices.map { if (it in crossed) 2 else 0 }, u, o, lit = setOf(8)); loopLineLoopCaption(ink, if (t > 1f) "0: four crosses" else "a 0...")
    },
    GuidePage("Tap or slide", "Tap between two dots, or slide from dot to dot. A hint shows the next step and why.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = loopLineLoopBox(3, 3); val k = (smooth(t, .3f, 2.6f) * 4).toInt()
        loopLineMiniLoop(ink, 3, 3, LoopLineGuideClues, LoopLineGuideLoop.indices.map { if (it in LoopLineGuideOrder.take(k)) 1 else 0 }, u, o)
        val g = LoopLine.grid(3, 3); val e = LoopLineGuideOrder[k.coerceAtMost(LoopLineGuideOrder.size - 1)]; val (a, b) = loopLineEdgeEnds(g, e, u); drawFinger(o + b + Offset(u * .05f, u * .12f), u * .8f, 1f, pressed = true); loopLineLoopCaption(ink, "slide")
    }
)
