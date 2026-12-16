package com.topgames.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.Dp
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
import com.topgames.core.games.NumberPath
import com.topgames.core.games.NumberPathState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

// Number Path: one glowing line on a lacquer board, through every square, taking the numbers in order.

@Composable
internal fun NumberPathGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<NumberPathState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.answer.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) NumberPath.new(level, Random.nextInt(1, Int.MAX_VALUE), true, numberPathPathSize(prefs)) else if (state.dailyModeActive) NumberPath.new(level, currentEpochDay().toInt() * 31 + 53, size = 7) else NumberPath.new(level, levelSeed(level, 53))
        }) { NumberPathPathTable(game, state, store, prefs, endless, it) }
    }
}
private fun numberPathPathSize(prefs: PuzzlePrefs) = 5 + prefs.number("size", 1)

@Composable
private fun NumberPathPathTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: NumberPathState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<NumberPathState>(scope) }
    var now by remember(session) { mutableStateOf(first) }; val n = now.n
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardSize by remember(session) { mutableStateOf(0f) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val run = remember(session) { Animatable(0f) }; val bump = remember(session) { Animatable(0f) }; var bumped by remember(session) { mutableStateOf(-1) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(650, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = numberPathPathSize(prefs); ahead.prepare(z) { NumberPath.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }

    suspend fun next(done: Int, points: Int) {
        val z = numberPathPathSize(prefs); val f = ahead.take(z) { NumberPath.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); run.snapTo(0f); hint = null; finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(650, easing = LinearEasing))
    }
    fun mid(i: Int): Offset { val u = boardSize / n; return Offset((i % n + .5f) * u, (i / n + .5f) * u) }
    fun finish() {
        if (finished) return
        finished = true; hint = null; finger = null
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(170) } }
            launch { val t = NumberPath.trail(now); for ((k, i) in t.withIndex()) if (k % 3 == 0) { sparks.burst(mid(i), NumberPathPathSparks.random(), boardSize / n, 5, .7f); delay(1400L / t.size * 3) } }
            run.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) { val points = now.points + NumberPath.score(now); store.updateVaultBestScore(game, points); cheer = listOf("All lit!", "One clean line!", "Well done!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(250); kept = false; store.recordVaultWin(game, NumberPath.score(now), "Level ${now.level} done!", NumberPath.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (NumberPath.won(now)) { delay(700); finish() } }

    /** Steps the line toward [i]: one square, back one, or along a straight run of squares. */
    fun reachTo(i: Int) {
        if (finished) return
        val t = NumberPath.trail(now); val end = t.last()
        if (i == end) return
        if (t.size >= 2 && i == t[t.size - 2]) { now = NumberPath.back(now); hint = null; store.playClip("sand_brush_soft.wav", gain = .25f); return }
        // A quick finger can skip squares: walk there in straight steps.
        var at = end; var s = now; val x = i % n; val y = i / n; var moved = false
        while (at != i) {
            val step = when { at % n < x -> at + 1; at % n > x -> at - 1; at / n < y -> at + n; else -> at - n }
            if (!NumberPath.canStep(s, step)) break
            s = NumberPath.reach(s, step); at = step; moved = true
        }
        if (!moved) { if (now.cells[i] == 0 && i in NumberPath.ways(now, end) && now.marks[i] != 0) { bumped = i; scope.launch { bump.snapTo(1f); bump.animateTo(0f, tween(420)) }; store.playClip("sugar_no.wav", gain = .3f) }; return }
        now = s; hint = null
        val m = now.marks[at]; if (m != 0) { store.playClip("glass_clink_chime.wav", m % 12, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(mid(at), NumberPathPathSparks[0], boardSize / n, 6, .6f) } else store.playClip("bubble_pop_soft.wav", (NumberPath.trail(now).size * 7 / (n * n)) % 12, .3f)
        if (NumberPath.won(now)) finish() else if (NumberPath.trail(now).size == n * n) { store.playClip("sugar_no.wav", gain = .4f); store.showToast("Every square is used, but the line must end on the last number.") }
    }
    fun cutTo(i: Int) { if (finished || now.cells[i] == 0) return; val before = now; now = NumberPath.reach(now, i); if (now != before) { hint = null; store.playClip("sand_brush_soft.wav", gain = .35f) } }
    fun askHint() { if (finished) return; val h = NumberPath.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; if (h.wrong) cutTo(h.at.first()) else reachTo(h.at.first()) }
    fun change(to: NumberPathState) { if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .4f); if (NumberPath.won(now)) finish() }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null -> { val end = NumberPath.trail(now).last(); val x = end % n + go.first; val y = end / n + go.second; if (x in 0 until n && y in 0 until n) reachTo(y * n + x); true }
            k == Key.Backspace || k == Key.Delete -> { change(NumberPath.back(now)); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(NumberPath.redo(now)); true }
            k == Key.Z && cmd -> { change(NumberPath.undo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val len = NumberPath.trail(now).size; val total = n * n; val top = now.marks.max()
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's path" else "Level ${now.level}  ·  ${NumberPath.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "Solved!" else "$len of $total squares  ·  next ${NumberPath.nextNumber(now).coerceAtMost(top)}", len / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Go back" else "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    NumberPathChain(top, if (finished) top + 1 else NumberPath.nextNumber(now), if (low) 48.dp else 56.dp, { glow.value })
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(NumberPath.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(NumberPath.redo(now)) }) else null, buildList {
                        add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && len > 1) { change(NumberPath.clear(now)) })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                    }
                }
            }
        ) { _ ->
            val reachNow by rememberUpdatedState(::reachTo); val cutNow by rememberUpdatedState(::cutTo)
            NumberPathPathBoard(NumberPathPathView(now, hint, finger, { glow.value }, { rise.value }, { run.value }, bumped, { bump.value }),
                Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Number path board, $n by $n. The line covers $len of $total squares. Next number ${NumberPath.nextNumber(now).coerceAtMost(top)}." }.pointerInput(session, n) {
                    fun cell(p: Offset) = (p.y / (size.height / n)).toInt().coerceIn(0, n - 1) * n + (p.x / (size.width / n)).toInt().coerceIn(0, n - 1)
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val start = cell(down.position); finger = down.position
                        // Pressing on the line picks it up there; pressing next to its end starts drawing.
                        if (now.cells[start] > 0) cutNow(start) else reachNow(start)
                        var last = start
                        while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; finger = c.position; val i = cell(c.position); if (i != last) { last = i; reachNow(i) } }
                        finger = null
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How big?", "Starts a new board", listOf("5 by 5", "6 by 6", "7 by 7", "8 by 8"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
            else androidx.compose.material3.Text("Draw from 1 through every square. Drag back over the line to undo it.", color = Look.InkSoft)
        }
    }
}

// ==================== THE LACQUER BOARD ====================

private val NumberPathPathSparks = listOf(Color(0xFFFFD27A), Color(0xFFFF9E7A), Color(0xFFFFE9B8), Color(0xFFFF7FA0))

private object NumberPathLacquer {
    val rim = Color(0xFFC9973F)
    val bed get() = if (Look.dark) Color(0xFF2A1420) else Color(0xFFFBEEDC)
    val bedLow get() = if (Look.dark) Color(0xFF1A0B14) else Color(0xFFF1DDC4)
    val line get() = if (Look.dark) Color(0xFF4A2A38) else Color(0xFFE2C9AC)
    val wall get() = if (Look.dark) Color(0xFFE7B95A) else Color(0xFF5A2A1C)
    val disc get() = if (Look.dark) Color(0xFFF3E3C4) else Color(0xFF3B1A24)
    val discInk get() = if (Look.dark) Color(0xFF3B1A24) else Color(0xFFFFF2DA)
    val start = Color(0xFFFFB547)
    val end = Color(0xFFE8457A)
}
private fun numberPathPathColour(f: Float) = lerp(NumberPathLacquer.start, NumberPathLacquer.end, f.coerceIn(0f, 1f))

/** The gold rim, the lacquer and the faint square grid. Walls are drawn on top later. */
private fun DrawScope.numberPathDrawLacquer(n: Int) {
    val u = size.width / n; val t = u * .1f + 4f; val r = CornerRadius(u * .22f)
    drawRoundRect(Color.Black.copy(alpha = .16f), Offset(-t, -t + t * .6f), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF2D38A), NumberPathLacquer.rim, Color(0xFF8E6224), Color(0xFFDDB264)), Offset(-t, -t), Offset(size.width + t, size.height + t)), Offset(-t, -t), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Brush.linearGradient(listOf(NumberPathLacquer.bed, NumberPathLacquer.bedLow), Offset.Zero, Offset(size.width * .4f, size.height)), Offset.Zero, size, r)
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (Look.dark) .05f else .35f), Color.Transparent), Offset(size.width * .3f, size.height * .2f), size.width * .8f), Offset.Zero, size, r)
    for (k in 1 until n) { drawLine(NumberPathLacquer.line, Offset(k * u, u * .12f), Offset(k * u, size.height - u * .12f), 1.2f); drawLine(NumberPathLacquer.line, Offset(u * .12f, k * u), Offset(size.width - u * .12f, k * u), 1.2f) }
    for (i in 0 until n * n) drawCircle(NumberPathLacquer.line, u * .035f, Offset((i % n + .5f) * u, (i / n + .5f) * u))
    drawInnerShade(Offset.Zero, size, r.x, u * .14f)
}
private fun DrawScope.numberPathDrawWalls(n: Int, right: List<Boolean>, below: List<Boolean>, u: Float) {
    for (i in 0 until n * n) {
        if (right[i]) { val x = (i % n + 1) * u; val y = i / n * u; drawLine(Color.Black.copy(alpha = .25f), Offset(x, y + u * .08f + 2f), Offset(x, y + u * .92f + 2f), u * .11f, StrokeCap.Round); drawLine(NumberPathLacquer.wall, Offset(x, y + u * .08f), Offset(x, y + u * .92f), u * .09f, StrokeCap.Round) }
        if (below[i]) { val y = (i / n + 1) * u; val x = i % n * u; drawLine(Color.Black.copy(alpha = .25f), Offset(x + u * .08f, y + 2f), Offset(x + u * .92f, y + 2f), u * .11f, StrokeCap.Round); drawLine(NumberPathLacquer.wall, Offset(x + u * .08f, y), Offset(x + u * .92f, y), u * .09f, StrokeCap.Round) }
    }
}
/** The line: a soft glow, then the coloured core, warm at the start and rose at the end. */
private fun DrawScope.numberPathDrawTrail(cells: List<Offset>, u: Float, total: Int, alpha: Float = 1f, run: Float = 0f) {
    if (cells.isEmpty()) return
    val w = u * .40f
    for (k in 1 until cells.size) drawLine(numberPathPathColour(k / total.toFloat()).copy(alpha = .22f * alpha), cells[k - 1], cells[k], w * 1.9f, StrokeCap.Round)
    for (k in 1 until cells.size) drawLine(numberPathPathColour(k / total.toFloat()).copy(alpha = alpha), cells[k - 1], cells[k], w, StrokeCap.Round)
    for (k in 1 until cells.size) drawLine(Color.White.copy(alpha = .28f * alpha), cells[k - 1] - Offset(0f, w * .16f), cells[k] - Offset(0f, w * .16f), w * .22f, StrokeCap.Round)
    if (run > 0f && run < 1f) { val f = run * (cells.size - 1); val k = f.toInt().coerceAtMost(cells.size - 2); val p = cells[k] + (cells[k + 1] - cells[k]) * (f - k); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFE6A8).copy(alpha = .6f), Color.Transparent), p, u * .8f), u * .8f, p) }
}
private fun DrawScope.numberPathDrawMark(ink: PuzzleInk, c: Offset, u: Float, m: Int, on: Boolean, alpha: Float = 1f) {
    val r = u * .30f
    drawCircle(Color.Black.copy(alpha = .25f * alpha), r, c + Offset(0f, r * .12f))
    drawCircle(if (on) Color.White else NumberPathLacquer.disc, r, c, alpha = alpha); drawCircle(if (on) NumberPathLacquer.rim else NumberPathLacquer.rim.copy(alpha = .7f), r, c, style = Stroke(r * .12f), alpha = alpha)
    with(ink) { word("$m", c, r * 1.15f, if (on) Color(0xFF3B1A24) else NumberPathLacquer.discInk, FontWeight.Black, alpha) }
}

/** The numbers in order as a string of lanterns: the ones reached are lit, the next one glows. */
@Composable
private fun NumberPathChain(top: Int, next: Int, height: Dp, pulse: () -> Float) {
    val ink = rememberPuzzleInk(); val reached = next - 1
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "Numbers reached: $reached of $top" }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            val gap = size.width / top; val r = minOf(gap * .40f, size.height * .30f); val y = size.height / 2
            val lit = NumberPathLacquer.start; val far = if (Look.dark) Color(0xFF6E5A64) else Color(0xFFD9C6B4)
            for (k in 1 until top) { val a = Offset(gap * (k - .5f), y); val b = Offset(gap * (k + .5f), y); drawLine(if (k < reached) numberPathPathColour((k - 1f) / maxOf(1, top - 2)) else far, a, b, strokeWidth = r * (if (k < reached) .42f else .2f), cap = StrokeCap.Round) }
            for (k in 1..top) {
                val c = Offset(gap * (k - .5f), y); val on = k <= reached; val isNext = k == next
                if (isNext) drawCircle(lit.copy(alpha = .25f + .35f * pulse()), r * 1.45f, c)
                drawCircle(if (on) numberPathPathColour((k - 1f) / maxOf(1, top - 1)) else if (isNext) Color.White else far.copy(alpha = .55f), r * (if (isNext) 1.12f else 1f), c)
                if (isNext) drawCircle(lit, r * 1.12f, c, style = Stroke(r * .16f))
                if (r > 7.dp.toPx() || on || isNext || k == top) with(ink) { word("$k", c, r * (if (k > 9) .95f else 1.15f), if (on) Color.White else Color(0xFF3B1A24).copy(alpha = if (isNext) 1f else .55f), FontWeight.Black) }
            }
        }
    }
}

private class NumberPathPathView(val s: NumberPathState, val hint: LogicHint?, val finger: Offset?, val glow: () -> Float, val rise: () -> Float, val run: () -> Float, val bumped: Int, val bump: () -> Float)

@Composable
private fun NumberPathPathBoard(v: NumberPathPathView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark, s.n) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { numberPathDrawLacquer(s.n) } }) { } }
    Canvas(modifier) {
        val n = s.n; val u = size.width / n; val h = v.hint; val rise = v.rise()
        fun c(i: Int) = Offset((i % n + .5f) * u, (i / n + .5f) * u)
        val trail = NumberPath.trail(s)
        if (h != null) {
            if (h.wrong) { for (i in h.because) drawCircle(Paper.wrongFill, u * .42f, c(i), alpha = .9f); for (i in h.at) drawCircle(Paper.answer, u * .45f, c(i), alpha = v.glow()) }
            else for (i in h.at) { drawRoundRect(Paper.answer, Offset(i % n * u + u * .08f, i / n * u + u * .08f), Size(u * .84f, u * .84f), CornerRadius(u * .2f), alpha = v.glow()); drawLine(numberPathPathColour(trail.size / (n * n).toFloat()).copy(alpha = .5f * v.glow()), c(trail.last()), c(i), u * .40f, StrokeCap.Round) }
        }
        numberPathDrawTrail(trail.map(::c), u, n * n, rise, v.run())
        numberPathDrawWalls(n, s.right, s.below, u)
        val head = c(trail.last()); val pulse = .5f + .5f * sin(v.glow() * 3f)
        if (v.run() == 0f) drawCircle(numberPathPathColour(trail.size / (n * n).toFloat()).copy(alpha = .30f + .1f * pulse), u * .34f, head)
        for (i in 0 until n * n) { val m = s.marks[i]; if (m == 0) continue; val shake = if (i == v.bumped) sin(v.bump() * 30f) * v.bump() * u * .08f else 0f; numberPathDrawMark(ink, c(i) + Offset(shake, 0f), u, m, s.cells[i] > 0, rise) }
        v.finger?.let { drawCircle(numberPathPathColour(trail.size / (n * n).toFloat()).copy(alpha = .18f), u * .6f, it) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small board with a line along [path] (its first [shown] squares) and numbers at [marks]. */
private fun DrawScope.numberPathMiniPath(ink: PuzzleInk, n: Int, path: List<Int>, shown: Float, marks: Map<Int, Int>, walls: List<Pair<Int, Boolean>>, u: Float, o: Offset) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(n * u, n * u); numberPathDrawLacquer(n); drawContext.size = old
    fun c(i: Int) = Offset((i % n + .5f) * u, (i / n + .5f) * u)
    val whole = shown.toInt().coerceIn(0, path.size - 1); val pts = path.take(whole + 1).map(::c).toMutableList()
    if (whole + 1 < path.size && shown > whole) pts += c(path[whole]) + (c(path[whole + 1]) - c(path[whole])) * (shown - whole)
    numberPathDrawTrail(pts, u, path.size)
    numberPathDrawWalls(n, List(n * n) { i -> walls.any { it.first == i && !it.second } }, List(n * n) { i -> walls.any { it.first == i && it.second } }, u)
    for ((i, m) in marks) numberPathDrawMark(ink, c(i), u, m, path.indexOf(i) <= whole)
}

private val NumberPathGuidePath = listOf(0, 1, 2, 3, 7, 6, 5, 4, 8, 12, 13, 9, 10, 14, 15, 11)
private val NumberPathGuideMarks = mapOf(0 to 1, 7 to 2, 10 to 3, 11 to 4)
private fun DrawScope.numberPathPathBox(cols: Int): Pair<Float, Offset> { val u = minOf(size.width * .62f / cols, size.height * .66f / cols); return u to Offset((size.width - cols * u) / 2, size.height * .06f + (size.height * .66f - cols * u) / 2) }
private fun DrawScope.numberPathPathCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .3f, size.height * .065f), Size(size.width * .6f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .06f, Look.Ink, FontWeight.Black) } }

internal val NumberPathCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width * .80f / 4f, size.height * .80f / 4f); numberPathMiniPath(PuzzleInk(m), 4, NumberPathGuidePath, 10.6f, NumberPathGuideMarks, listOf(5 to true), u, Offset((size.width - 4 * u) / 2, (size.height - 4 * u) / 2))
}

internal val NumberPathGuide = listOf(
    GuidePage("One line, every square", "Draw one line from 1 that passes through every square once.", 4.4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = numberPathPathBox(4); val f = smooth(t, .2f, 3.4f) * 15f
        numberPathMiniPath(ink, 4, NumberPathGuidePath, f, NumberPathGuideMarks, emptyList(), u, o); numberPathPathCaption(ink, "${(f.toInt() + 1).coerceAtMost(16)} of 16 squares")
    },
    GuidePage("Take the numbers in order", "The line meets 1, 2, 3 and on in order, and ends on the last number.", 4.4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = numberPathPathBox(4); val f = smooth(t, .2f, 3.4f) * 15f; val got = NumberPathGuideMarks.filter { NumberPathGuidePath.indexOf(it.key) <= f }.values.maxOrNull() ?: 1
        numberPathMiniPath(ink, 4, NumberPathGuidePath, f, NumberPathGuideMarks, emptyList(), u, o); numberPathPathCaption(ink, if (got == 4) "1 · 2 · 3 · 4 done" else "next: ${got + 1}")
    },
    GuidePage("Walls block the way", "The line can't cross a thick wall. Go around it.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = numberPathPathBox(4); val f = smooth(t, .2f, 3f) * 15f
        numberPathMiniPath(ink, 4, NumberPathGuidePath, f, NumberPathGuideMarks, listOf(5 to true, 8 to false), u, o); numberPathPathCaption(ink, "around the walls")
    },
    GuidePage("Drag back to undo", "Slide back along the line to take steps away. A hint shows the next square and why.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = numberPathPathBox(4); val f = if (t < 1.6f) 9f - smooth(t, .3f, 1.5f) * 4f else 5f + smooth(t, 2f, 3.2f) * 4f
        numberPathMiniPath(ink, 4, NumberPathGuidePath, f, NumberPathGuideMarks, emptyList(), u, o)
        val k = f.toInt().coerceIn(0, 14); val a = Offset((NumberPathGuidePath[k] % 4 + .5f) * u, (NumberPathGuidePath[k] / 4 + .5f) * u); val b = Offset((NumberPathGuidePath[k + 1] % 4 + .5f) * u, (NumberPathGuidePath[k + 1] / 4 + .5f) * u)
        drawFinger(o + a + (b - a) * (f - k) + Offset(u * .1f, u * .2f), u * .9f, 1f, pressed = true); numberPathPathCaption(ink, if (t < 1.6f) "back..." else "and on again")
    }
)
