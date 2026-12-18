package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Where the well and the side panel lie on the board, in pixels. [u] is one cell. */
private class DropGeo(val u: Float, val well: Offset, val side: Offset) {
    fun cell(x: Int, y: Int) = Offset(well.x + x * u, well.y + (y - DropRules.HIDDEN) * u)
    val holdBox get() = Rect(side.x, well.y, side.x + u * 3.4f, well.y + u * 3.4f)
    val nextBox get() = Rect(side.x, well.y + u * 4.2f, side.x + u * 3.4f, well.y + u * 13.6f)
}

private fun dropGeo(w: Float, h: Float): DropGeo {
    val u = min(w / 14.5f, h / 20.7f); val total = u * 14.1f
    val x0 = (w - total) / 2f; val y0 = (h - u * 20f) / 2f
    return DropGeo(u, Offset(x0, y0), Offset(x0 + u * 10.7f, y0))
}

private class DropView {
    val motes = Motes(360); var time = 0f; var shake = 0f; var drawX = -99f; var pop = 0f
    var cleared: DropHappening? = null; var clearAt = -9f; var sinkMap: IntArray? = null
    var landed: List<Int> = emptyList(); var landAt = -9f
    var slamCells: List<Int> = emptyList(); var slamFrom = 0; var slamAt = -9f
    var washed: List<Int> = emptyList(); var washAt = -9f
    var sparkleAt = 0f
    fun step(dt: Float) { time += dt; motes.step(dt); shake = max(0f, shake - dt * 5f); pop = max(0f, pop - dt * 6f) }
    val sinking get() = time - clearAt < DropRules.CLEAR_WAIT + .08f
}

private val DropGems = listOf(
    Color(0xFF4FD8E8), Color(0xFFFF7EB0), Color(0xFFFFC93A), Color(0xFF4AA8FF), Color(0xFFB57BFF), Color(0xFF3FD68A), Color(0xFFFF5A5F),
    Color(0xFFFF9A3C), Color(0xFF6B78FF), Color(0xFFE2DAFF), Color(0xFF8C8FA6)
)

@Composable
internal fun BlockDropGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BlockDropBoard(game, state, store, endless) }
}

@Composable
private fun BlockDropBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<DropState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(DropRun(saved ?: DropRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { DropView() }; val sparks = remember(session) { Sparks() }
    val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var shown by remember(session) { mutableStateOf(run.state) }; var round by remember(session) { mutableIntStateOf(0) }
    var settled by remember(session) { mutableIntStateOf(0) }; var sinking by remember(session) { mutableStateOf(false) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { shown.pieces; shown.lines; shown.hold; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; dropWait(ms); if (cheer == s) cheer = null } }
    val goal = DropRules.goal(level)
    var bumped = false

    fun react() {
        val geo = dropGeo(boardSize.width, boardSize.height); val u = geo.u
        var changed = false
        for (e in run.events) when (e.event) {
            DropEvent.MOVE -> { store.playClip("drop_move.wav", 0, .3f) }
            DropEvent.TURN -> { store.playClip("drop_turn.wav", e.count, .32f); view.pop = 1f }
            DropEvent.SOFT -> {}
            DropEvent.BUMP -> if (!bumped) { bumped = true; store.playClip("drop_move.wav", -7, .25f) }
            DropEvent.SPAWN -> { changed = true; view.drawX = -99f }
            DropEvent.HOLD -> { store.playClip("drop_hold.wav", 0, .35f); changed = true; view.drawX = -99f }
            DropEvent.SLAM -> { store.playClip("drop_slam.wav", 0, .5f); view.shake = .7f; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                view.slamCells = e.cells; view.slamFrom = e.from; view.slamAt = view.time }
            DropEvent.LAND -> { changed = true
                if (run.events.none { it.event == DropEvent.SLAM }) { store.playClip("drop_lock.wav", Random.nextInt(-1, 2), .42f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                view.landed = e.cells; view.landAt = view.time
                for (i in view.landed) { val c = geo.cell(i % DropRules.W, i / DropRules.W) + Offset(u / 2, u); repeat(2) { view.motes.add(c.x, c.y, (view.motes.rng.nextFloat() - .5f) * u * 3f, -u * view.motes.rng.nextFloat() * 2f, u * .05f, .35f, Color.White.copy(alpha = .8f), u * 9f) } } }
            DropEvent.CLEAR -> {
                changed = true; view.cleared = e; view.clearAt = view.time; sinking = true
                // Where each row of the new board came from, so the rows above can sink into place.
                val map = IntArray(DropRules.H) { -1 }; var ny = DropRules.H - 1
                for (y in DropRules.H - 1 downTo 0) if (y !in e.rows) { map[ny] = y; ny-- }
                view.sinkMap = map
                val big = e.count >= 4
                store.playClip(if (big) "drop_big.wav" else "drop_clear.wav", min(7, (e.count - 1) * 2 + e.from), .5f)
                haptic.performHapticFeedback(if (big) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                val rng = view.motes.rng
                for ((ri, y) in e.rows.withIndex()) for (x in 0 until DropRules.W) { val col = DropGems[(e.cells[ri * DropRules.W + x] - 1).coerceIn(0, 10)]; val c = geo.cell(x, y) + Offset(u / 2, u / 2)
                    repeat(3) { val a = rng.nextFloat() * 6.283f; val sp = u * (2f + rng.nextFloat() * 6f); view.motes.add(c.x, c.y, cos(a) * sp, sin(a) * sp - u * 3f, u * (.08f + rng.nextFloat() * .1f), .6f + rng.nextFloat() * .3f, lerp(col, Color.White, rng.nextFloat() * .5f), u * 16f, kind = 1, spin = (rng.nextFloat() - .5f) * 900f) } }
                val mid = geo.cell(5, e.rows.average().toInt()) + Offset(0f, u / 2)
                val words = when (e.count) { 1 -> null; 2 -> "Double!"; 3 -> "Triple!"; 4 -> "Four rows!"; else -> "Amazing!" }
                sparks.say("+${DropRules.points(e.count, run.state.copy(lines = run.state.lines - e.count, combo = e.from))}", mid, Color.White, e.count >= 3)
                if (words != null) shout(words, 1100) else if (e.from >= 2) shout("Combo ${e.from}!", 900)
            }
            DropEvent.FASTER -> { shout("Faster! Speed ${e.count}", 1200); store.playEffect(FoleyEffect.CANDY_CHIME, min(8, e.count)) }
            DropEvent.RESCUE -> { changed = true; view.washed = e.cells; view.washAt = view.time; store.playClip("drop_wash.wav", 0, .55f); shout("Splash! The lake washed it clear", 1600); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            DropEvent.GOAL -> { finished = true; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("$goal rows cleared!", 1500)
                val s = run.toState(); scope.launch { dropWait(1300); store.recordVaultWin(game, s.score, "Level $level done!", DropRules.stars(s)) } }
            DropEvent.OVER -> { finished = true; val s = run.toState(); store.updateVaultBestScore(game, s.score); store.playClip("drop_wash.wav", -3, .5f); shout("The well is full!", 1400)
                scope.launch { dropWait(1500); store.recordVaultLoss(game, if (s.score > best && best > 0) "A new best!" else "The well is full", "You cleared ${s.lines} rows for ${s.score} points.") } }
        }
        run.events.clear(); shown = run.state; if (changed) settled++
    }

    fun act(f: () -> Unit) { if (finished) return; if (clock.waiting) { clock.go(); return }; f(); if (run.events.isNotEmpty()) react() }
    fun keep() = act { run.keep() }

    RunClock(clock, alive = state.activeOutcome == null && !finished, onFrame = { dt -> view.step(dt); if (sinking && !view.sinking) { sinking = false }
        // Now and then a gem in the well catches the moonlight.
        if (view.time - view.sparkleAt > .35f) { view.sparkleAt = view.time; val b = run.state.board; val i = Random.nextInt(b.size); if (b[i] != 0 && boardSize.width > 1f) { val g = dropGeo(boardSize.width, boardSize.height); val c = g.cell(i % DropRules.W, i / DropRules.W) + Offset(g.u * .3f, g.u * .3f); view.motes.add(c.x, c.y, 0f, 0f, g.u * .22f, .7f, Color.White, kind = 2) } }
    }) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() }
    LaunchedEffect(finished) { if (finished) { var last = withFrameNanos { it }; while (view.motes.busy) withFrameNanos { now -> view.step(((now - last) / 1e9f).coerceIn(0f, .05f)); last = now; clock.frame = now } } }

    val s = shown
    ArcadeTable(tall = .6f..0.7f, wide = .64f..0.72f,
        top = { m, _ -> if (endless) GoalCard(m, "Endless  ·  Best ${max(best, s.score)}", "${s.score}", null, "${DropRules.speedStep(s)}", "speed")
            else GoalCard(m, "Level $level  ·  Clear $goal rows", "${s.lines} / $goal", s.lines / goal.toFloat(), "${s.score}", "points") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Inventory2, "Hold", ready = !finished && !s.held) { store.playTap(); keep() } },
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = DropRun(DropRules.new(level, endless, Random.nextInt(1, 1_000_000))); shown = run.state; round++; settled++; view.motes.clear(); view.cleared = null; clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape).onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }
            .semantics { contentDescription = "Block Drop. Drag sideways to move the falling gems, tap to turn, swipe down to drop. ${s.lines} rows cleared, ${s.score} points." }
            .arcadeKeys { k, d -> if (!d) k in listOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown, Key.Spacebar, Key.X, Key.Z, Key.C, Key.A, Key.D, Key.W, Key.S) else when (k) {
                Key.DirectionLeft, Key.A -> { act { run.move(-1) }; true }; Key.DirectionRight, Key.D -> { act { run.move(1) }; true }
                Key.DirectionUp, Key.X, Key.W -> { act { run.turn(1) }; true }; Key.Z -> { act { run.turn(-1) }; true }
                Key.DirectionDown, Key.S -> { act { run.soft() }; true }; Key.Spacebar -> { act { run.slam() }; true }; Key.C -> { keep(); true }; else -> false } }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); bumped = false
                if (finished) return@awaitEachGesture
                if (clock.waiting) { clock.go(); while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; c.consume(); if (!c.pressed) break }; return@awaitEachGesture }
                val geo = dropGeo(size.width.toFloat(), size.height.toFloat()); val u = geo.u
                val start = d.position; val t0 = d.uptimeMillis; var moved = false; var cols = 0; var rows = 0
                val trail = ArrayList<Pair<Long, Offset>>(); trail += t0 to start
                var last = d
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); last = c
                    if (!c.pressed) break
                    trail += c.uptimeMillis to c.position; while (trail.size > 2 && c.uptimeMillis - trail.first().first > 120) trail.removeAt(0)
                    val dx = c.position.x - start.x; val dy = c.position.y - start.y
                    if (!moved && (abs(dx) > u * .45f || abs(dy) > u * .6f)) moved = true
                    if (!moved) continue
                    val want = floor(dx / (u * .95f) + .5f).toInt()
                    while (cols < want) { if (!run.move(1)) break; cols++ }
                    while (cols > want) { if (!run.move(-1)) break; cols-- }
                    if (dy > u * .8f && abs(dy) > abs(dx) * .8f) { val wantRows = floor((dy - u * .5f) / u).toInt(); while (rows < wantRows) { if (!run.soft()) { rows = wantRows; break }; rows++ } }
                    if (run.events.isNotEmpty()) react()
                }
                val gone = last.uptimeMillis - t0
                val first = trail.first(); val span = (last.uptimeMillis - first.first).coerceAtLeast(1L)
                val vy = (last.position.y - first.second.y) / span * 1000f
                if (!moved && gone < 350) {
                    if (geo.holdBox.inflate(u * .3f).contains(start)) keep() else act { run.turn(if (start.x < geo.well.x + u * 1.2f) -1 else 1) }
                } else if (moved && vy > u * 16f && last.position.y - start.y > u * 1.2f) act { run.slam() }
                if (run.events.isNotEmpty()) react()
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawDropLake(dark, view.time, run.state, dropGeo(size.width, size.height)) }
            Box(Modifier.fillMaxSize().graphicsLayer { clock.frame; translationY = if (view.shake > 0f) sin(view.time * 60f) * view.shake * 4.dp.toPx() else 0f }) {
                Canvas(Modifier.fillMaxSize()) { settled; if (sinking) clock.frame; drawDropSettled(run.state, dropGeo(size.width, size.height), view, ink) }
                Canvas(Modifier.fillMaxSize()) { clock.frame; drawDropLive(run, dropGeo(size.width, size.height), view, clock.waiting && !clock.ran) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            StartCard(clock, "Tap to start", "Drag to move, tap to turn", show = !finished, at = BiasAlignment(0f, .2f))
            LevelGoalRibbon(if (endless) "Endless · Clear rows, faster and faster" else "Level $level · Clear $goal rows", "$level/$endless/$round", gone = !clock.waiting, icon = Icons.Rounded.Diamond)
        }
        Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

/** A faceted glass gem filling one cell: bevels lit from the upper left, a clear table in the middle and a shine. */
private fun DrawScope.drawDropGem(tl: Offset, u: Float, kind: Int, alpha: Float = 1f, scale: Float = 1f) {
    val col = DropGems[kind.coerceIn(0, DropGems.size - 1)]
    val s0 = u * .94f * scale; val o = tl + Offset((u - s0) / 2f, (u - s0) / 2f); val s = s0; val b = s * .2f
    drawRoundRect(lerp(col, Color.Black, .45f), o, Size(s, s), CornerRadius(s * .14f), alpha = alpha)
    val i0 = o + Offset(s * .03f, s * .03f); val si = s * .94f
    fun quad(a: Offset, b2: Offset, c: Offset, d: Offset, color: Color) { drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b2.x, b2.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }, color, alpha = alpha) }
    val tlp = i0; val trp = i0 + Offset(si, 0f); val brp = i0 + Offset(si, si); val blp = i0 + Offset(0f, si)
    val itl = i0 + Offset(b, b); val itr = i0 + Offset(si - b, b); val ibr = i0 + Offset(si - b, si - b); val ibl = i0 + Offset(b, si - b)
    quad(tlp, trp, itr, itl, lerp(col, Color.White, .55f))
    quad(tlp, itl, ibl, blp, lerp(col, Color.White, .22f))
    quad(trp, brp, ibr, itr, lerp(col, Color.Black, .12f))
    quad(blp, ibl, ibr, brp, lerp(col, Color.Black, .32f))
    drawRect(Brush.linearGradient(listOf(lerp(col, Color.White, .35f), col, lerp(col, Color.Black, .12f)), itl, ibr), itl, Size(si - 2 * b, si - 2 * b), alpha = alpha)
    drawPath(Path().apply { moveTo(itl.x + (si - 2 * b) * .08f, itl.y + (si - 2 * b) * .55f); lineTo(itl.x + (si - 2 * b) * .55f, itl.y + (si - 2 * b) * .08f); lineTo(itl.x + (si - 2 * b) * .75f, itl.y + (si - 2 * b) * .08f); lineTo(itl.x + (si - 2 * b) * .08f, itl.y + (si - 2 * b) * .75f); close() }, Color.White, alpha = alpha * .45f)
    drawCircle(Color.White, s * .05f, tlp + Offset(b * .55f, b * .55f), alpha = alpha * .9f)
}

/** The night lake behind the well: sky, stars, the moon and its trail on the water, the far shore and slow ripples. */
private fun DrawScope.drawDropLake(dark: Boolean, t: Float, s: DropState, geo: DropGeo) {
    val w = size.width; val h = size.height; val horizon = h * .42f
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF070B24), Color(0xFF151C4A), Color(0xFF2B2F6E)) else listOf(Color(0xFF26346E), Color(0xFF5A4F9A), Color(0xFFD78FA6)), 0f, horizon), size = Size(w, horizon))
    for (k in 0 until 40) { val tw = .3f + .7f * abs(sin(t * (.4f + scatter(k, 3)) + k * 1.7f)); drawCircle(Color.White, h * (.0012f + .0016f * scatter(k, 4)), Offset(w * scatter(k, 1), horizon * .92f * scatter(k, 2)), alpha = tw * (if (dark) .9f else .6f)) }
    val moon = Offset(w * .8f, h * .12f); val mr = h * .045f
    drawCircle(SafeBrush.radialGradient(listOf(Color(0x66FFF2C8), Color(0x22FFF2C8), Color.Transparent), moon, mr * 4f), mr * 4f, moon)
    drawCircle(Brush.linearGradient(listOf(Color(0xFFFFFBEA), Color(0xFFF1E2B0)), moon - Offset(mr, mr), moon + Offset(mr, mr)), mr, moon)
    for ((dx, dy, r) in listOf(Triple(-.3f, -.2f, .18f), Triple(.25f, .3f, .12f), Triple(.35f, -.35f, .08f))) drawCircle(Color(0xFFE2CF98), mr * r, moon + Offset(mr * dx, mr * dy), alpha = .7f)
    // Far shore: soft hills and a row of pines.
    val shore = if (dark) Color(0xFF0E1530) else Color(0xFF2C2A5A)
    val hill = Path().apply { moveTo(0f, horizon); for (i in 0..24) { val x = w * i / 24f; lineTo(x, horizon - h * (.03f + .02f * sin(i * .9f) + .015f * sin(i * 2.3f))) }; lineTo(w, horizon); close() }
    drawPath(hill, shore)
    for (i in 0 until 26) { val x = w * (i + .5f * scatter(i, 7)) / 25f; val th = h * (.025f + .03f * scatter(i, 8)); val bw = th * .35f
        drawPath(Path().apply { moveTo(x, horizon - th - h * .02f); lineTo(x + bw, horizon - h * .005f); lineTo(x - bw, horizon - h * .005f); close() }, lerp(shore, Color.Black, .25f)) }
    // Water.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1B2558), Color(0xFF0A1030)) else listOf(Color(0xFF4B4E92), Color(0xFF1E2558)), horizon, h), Offset(0f, horizon), Size(w, h - horizon))
    for (k in 0 until 34) { val y = horizon + (h - horizon) * (k / 34f).let { it * it }; val len = w * (.04f + .07f * (k / 34f)) * (.6f + .4f * sin(t * 1.3f + k * 2.1f)); val x = moon.x + sin(t * .8f + k * 1.3f) * w * .015f
        drawLine(Color(0xFFFFF2C8), Offset(x - len / 2, y), Offset(x + len / 2, y), h * .003f * (1f + k / 20f), alpha = .55f * (1f - k / 40f)) }
    for (k in 0 until 9) { val y = horizon + (h - horizon) * ((k + (t * .05f) % 1f) / 9f); val x = w * scatter(k, 11); drawLine(Color.White, Offset(x - w * .08f, y), Offset(x + w * .08f, y), h * .0018f, alpha = .1f) }
    // Reeds and lily pads at the edges.
    for (side in listOf(0f, 1f)) for (k in 0 until 5) { val bx = if (side == 0f) w * (.01f + k * .018f) else w * (.99f - k * .018f); val top = h * (.72f + .05f * scatter(k, 13 + side.toInt())); val sway = sin(t * 1.2f + k) * w * .006f
        drawLine(Color(0xFF1E3A2A), Offset(bx, h), Offset(bx + sway, top), w * .006f, StrokeCap.Round); if (k % 2 == 0) drawRoundRect(Color(0xFF5A3A22), Offset(bx + sway - w * .006f, top - h * .012f), Size(w * .012f, h * .03f), CornerRadius(w * .006f)) }
    for (k in 0 until 6) { val fx = w * scatter(k, 41) + sin(t * .6f + k) * w * .03f; val fy = horizon + (h - horizon) * (.2f + .6f * scatter(k, 42)) + cos(t * .5f + k) * h * .02f; val g = .4f + .6f * abs(sin(t * 1.5f + k * 1.3f))
        drawCircle(SafeBrush.radialGradient(listOf(Color(0x99E8FF9A), Color.Transparent), Offset(fx, fy), h * .018f), h * .018f, Offset(fx, fy), alpha = g) }
    // The glass well and its panels.
    val u = geo.u; val well = Rect(geo.well.x, geo.well.y, geo.well.x + u * DropRules.W, geo.well.y + u * (DropRules.H - DropRules.HIDDEN))
    val danger = (0 until DropRules.W * 6).any { s.board[(it / DropRules.W + DropRules.HIDDEN) * DropRules.W + it % DropRules.W] != 0 }
    dropGlass(well, u, if (danger) .5f + .5f * sin(t * 6f) else 0f)
    for (x in 1 until DropRules.W) drawLine(Color.White, Offset(well.left + x * u, well.top), Offset(well.left + x * u, well.bottom), 1f, alpha = .05f)
    for (y in 1 until DropRules.H - DropRules.HIDDEN) drawLine(Color.White, Offset(well.left, well.top + y * u), Offset(well.right, well.top + y * u), 1f, alpha = .05f)
    dropGlass(geo.holdBox, u, 0f); dropGlass(geo.nextBox, u, 0f)
}

private fun DrawScope.dropGlass(r: Rect, u: Float, warn: Float) {
    val pad = u * .14f; val o = Offset(r.left - pad, r.top - pad); val sz = Size(r.width + pad * 2, r.height + pad * 2); val cr = CornerRadius(u * .35f)
    drawRoundRect(Color.Black.copy(alpha = .35f), o + Offset(u * .08f, u * .14f), sz, cr)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xE6182046), Color(0xF00C1230)), o.y, o.y + sz.height), o, sz, cr)
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .07f), Color.Transparent), o, o + Offset(sz.width * .6f, sz.height * .4f)), o, sz, cr)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE6A8), Color(0xFFB98BFF), Color(0xFF6E7BD8)), o.y, o.y + sz.height), o, sz, cr, style = Stroke(u * .08f), alpha = .75f)
    if (warn > 0f) drawRoundRect(Color(0xFFFF5A7A), o, sz, cr, style = Stroke(u * .14f), alpha = warn * .7f)
}

/** The gems at rest, sinking into place after a row has gone, and the pieces in the hold and next boxes. */
private fun DrawScope.drawDropSettled(s: DropState, geo: DropGeo, v: DropView, ink: TextMeasurer) {
    val u = geo.u; val map = v.sinkMap; val k = if (v.sinking && map != null) ((v.time - v.clearAt - .12f) / (DropRules.CLEAR_WAIT - .1f)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) } else 1f
    for (y in DropRules.HIDDEN until DropRules.H) {
        val from = if (k < 1f && map != null && map[y] >= 0) map[y] else y
        val dy = (y - from) * (1f - k)
        for (x in 0 until DropRules.W) { val c = s.board[y * DropRules.W + x]; if (c != 0) drawDropGem(geo.cell(x, y) - Offset(0f, dy * u), u, c - 1) }
    }
    // Hold and next.
    readableText(ink, "Hold", Offset(geo.holdBox.center.x, geo.holdBox.top + u * .45f), u * .5f, Color(0xFFFFF1D6))
    if (s.hold >= 0) drawDropMini(s.hold, Offset(geo.holdBox.center.x, geo.holdBox.center.y + u * .3f), u * .62f, if (s.held) .4f else 1f)
    readableText(ink, "Next", Offset(geo.nextBox.center.x, geo.nextBox.top + u * .45f), u * .5f, Color(0xFFFFF1D6))
    for ((i, p) in s.queue.take(DropRules.SHOW).withIndex()) drawDropMini(p, Offset(geo.nextBox.center.x, geo.nextBox.top + u * (2.2f + i * 2.55f)), u * (if (i == 0) .7f else .55f), 1f)
}

private fun DrawScope.drawDropMini(kind: Int, c: Offset, cu: Float, alpha: Float) {
    val cells = DropRules.cells(kind, 0).chunked(2)
    val minX = cells.minOf { it[0] }; val maxX = cells.maxOf { it[0] }; val minY = cells.minOf { it[1] }; val maxY = cells.maxOf { it[1] }
    val o = c - Offset((maxX - minX + 1) * cu / 2f, (maxY - minY + 1) * cu / 2f)
    for ((x, y) in cells) drawDropGem(o + Offset((x - minX) * cu, (y - minY) * cu), cu, kind, alpha)
}

/** The falling piece with its shadow where it would land, and every effect: shattering rows, landing flashes, the drop streak, the wash. */
private fun DrawScope.drawDropLive(r: DropRun, geo: DropGeo, v: DropView, intro: Boolean) {
    val s = r.state; val u = geo.u
    if (s.piece >= 0) {
        val cells = DropRules.cells(s.piece, s.rot).chunked(2)
        val col = DropGems[s.piece]
        val gy = r.ghostY()
        val falls = DropRules.fits(s.board, s.piece, s.rot, s.px, s.py + 1)
        val fy = s.py + (if (falls) s.fall.coerceIn(0f, 1f) else 0f)
        if (v.drawX < -50f) v.drawX = s.px.toFloat()
        v.drawX += (s.px - v.drawX) * .45f; if (abs(s.px - v.drawX) < .01f) v.drawX = s.px.toFloat()
        if (gy > s.py) for ((x, y) in cells) { val p = geo.cell(s.px + x, gy + y); if (gy + y >= DropRules.HIDDEN) { drawRoundRect(col.copy(alpha = .14f), p + Offset(u * .06f, u * .06f), Size(u * .88f, u * .88f), CornerRadius(u * .14f)); drawRoundRect(col, p + Offset(u * .08f, u * .08f), Size(u * .84f, u * .84f), CornerRadius(u * .14f), style = Stroke(u * .06f), alpha = .5f) } }
        val pop = 1f + v.pop * .06f
        for ((x, y) in cells) { val yy = fy + y; if (yy < DropRules.HIDDEN - .5f) continue
            val p = Offset(geo.well.x + (v.drawX + x) * u, geo.well.y + (yy - DropRules.HIDDEN) * u)
            drawDropGem(p, u, s.piece, if (intro) .5f else 1f, pop) }
    }
    // A short bright streak where a piece was thrown down.
    val sa = v.time - v.slamAt
    if (sa < .25f) for (x in v.slamCells.map { it % DropRules.W }.distinct()) { val top = geo.cell(x, max(DropRules.HIDDEN, v.slamFrom)); val bot = geo.cell(x, v.slamCells.filter { it % DropRules.W == x }.minOf { it / DropRules.W })
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f * (1f - sa / .25f))), top.y, bot.y), Offset(top.x + u * .15f, top.y), Size(u * .7f, (bot.y - top.y).coerceAtLeast(0f))) }
    // The landed piece flashes once.
    val la = v.time - v.landAt
    if (la < .2f) for (i in v.landed) { val y = i / DropRules.W; if (y >= DropRules.HIDDEN) drawRoundRect(Color.White, geo.cell(i % DropRules.W, y) + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .14f), alpha = .45f * (1f - la / .2f)) }
    // Rows that shatter: a white flash that shrinks away, then shards.
    val e = v.cleared; val ca = v.time - v.clearAt
    if (e != null && ca < .3f) for ((ri, y) in e.rows.withIndex()) { val k = (ca / .3f)
        for (x in 0 until DropRules.W) { val c = e.cells[ri * DropRules.W + x]; if (c != 0) drawDropGem(geo.cell(x, y), u, c - 1, 1f - k, 1f - k * .6f) }
        drawRect(Color.White, geo.cell(0, y) - Offset(0f, u * .1f * k), Size(u * DropRules.W, u * (1f + .2f * k)), alpha = (1f - k) * .7f) }
    // The wash: the well's upper gems drift up and fade like bubbles.
    val wa = v.time - v.washAt
    if (wa < .7f) { for (j in 0 until v.washed.size / 2) { val i = v.washed[j * 2]; val c = v.washed[j * 2 + 1]; val y = i / DropRules.W; if (y < DropRules.HIDDEN) continue
            drawDropGem(geo.cell(i % DropRules.W, y) - Offset(sin(wa * 6f + j) * u * .2f, wa * u * 4f), u, c - 1, (1f - wa / .7f).coerceIn(0f, 1f)) }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF7FD3FF).copy(alpha = .4f * (1f - wa / .7f))), geo.well.y, geo.well.y + u * 20f), geo.well, Size(u * DropRules.W, u * 20f)) }
    v.motes.each { m -> when (m.kind) {
        1 -> { val p = Offset(m.x, m.y); val rr = m.r * (1f - m.k * .5f); drawPath(Path().apply { moveTo(p.x, p.y - rr); lineTo(p.x + rr * .7f, p.y); lineTo(p.x, p.y + rr); lineTo(p.x - rr * .7f, p.y); close() }, m.color, alpha = 1f - m.k) }
        2 -> { val a = sin(m.k * PI.toFloat()); val rr = m.r * a; drawLine(Color.White, Offset(m.x - rr, m.y), Offset(m.x + rr, m.y), rr * .18f, alpha = a); drawLine(Color.White, Offset(m.x, m.y - rr), Offset(m.x, m.y + rr), rr * .18f, alpha = a) }
        else -> drawCircle(m.color, m.r * (1f - m.k), Offset(m.x, m.y), alpha = 1f - m.k) } }
}

// ==================== COVER AND GUIDE ====================

private fun dropDemoBoard(rows: List<String>): List<Int> {
    val b = MutableList(DropRules.W * DropRules.H) { 0 }
    for ((i, row) in rows.withIndex()) { val y = DropRules.H - rows.size + i; for ((x, ch) in row.withIndex()) if (ch != '.') b[y * DropRules.W + x] = ch.digitToInt() + 1 }
    return b
}

private val DropDemoRows = listOf("..........", "......2...", "1.....22.7", "11.5..4777", "3155.44466", "3.08886660", "3008888660", "3022288860")

private fun DrawScope.drawDropDemo(ink: TextMeasurer, t: Float, board: List<Int>, piece: Int, rot: Int, px: Int, py: Float, hold: Int = -1, cleared: List<Int> = emptyList(), clearK: Float = 0f) {
    val geo = dropGeo(size.width, size.height); val s = DropState(board = board, piece = piece, rot = rot, px = px, py = py.toInt(), fall = py - py.toInt(), hold = hold, queue = listOf(4, 3, 1, 2))
    drawDropLake(Look.dark, t, s, geo); val v = DropView().also { it.time = t; it.drawX = px.toFloat() }
    drawDropSettled(s, geo, v, ink)
    val r = DropRun(s); drawDropLive(r, geo, v, false)
    for (y in cleared) drawRect(Color.White, geo.cell(0, y), Size(geo.u * DropRules.W, geo.u), alpha = clearK * .8f)
}

internal val BlockDropCover: DrawScope.(TextMeasurer) -> Unit = { ink -> clipRect { drawDropDemo(ink, 2f, dropDemoBoard(DropDemoRows), DropRules.TEE, 2, 1, 13.4f, DropRules.LONG) } }

internal val BlockDropGuide = arcadeGuide(
    GuidePage("Move and turn", "Drag sideways to move the falling gems. Tap to turn them.", 3f) { t, ink ->
        val k = t % 3f; val px = when { k < 1f -> 4; k < 2f -> 2; else -> 1 }; val rot = if (k < 2f) 0 else 1
        drawDropDemo(ink, t, dropDemoBoard(DropDemoRows.drop(3)), DropRules.HOOK_L, rot, px, 4f + k * 2f)
        val geo = dropGeo(size.width, size.height); drawFinger(geo.cell(px + 1, 11) + Offset(0f, geo.u), geo.u * 2.4f, 1f, k in 2f..2.3f) },
    GuidePage("Fill a row", "A row with no gaps shatters, and the gems above sink down.", 3f) { t, ink ->
        val k = t % 3f; val board = dropDemoBoard(listOf("..........", "3.08886660", "3.08888660", "3.22288860"))
        if (k < 1.4f) drawDropDemo(ink, t, board, DropRules.LONG, 1, -1, 14f + k * 4f) else drawDropDemo(ink, t, dropDemoBoard(listOf("..........", "..........", "..........", ".3........")), -1, 0, 0, 0f, cleared = listOf(DropRules.H - 1, DropRules.H - 2, DropRules.H - 3), clearK = (1f - (k - 1.4f) / .6f).coerceIn(0f, 1f)) },
    GuidePage("Drop and hold", "Swipe down to drop at once. Tap Hold to keep a piece for later.", 3f) { t, ink ->
        val k = t % 3f; drawDropDemo(ink, t, dropDemoBoard(DropDemoRows.drop(2)), DropRules.SQUARE, 0, 6, if (k < 1f) 6f else min(18f, 6f + (k - 1f) * 40f), if (k > 2f) DropRules.ARCH else -1)
        val geo = dropGeo(size.width, size.height); drawFinger(geo.cell(7, 8) + Offset(0f, min(1f, k) * geo.u * 4f), geo.u * 2.4f, if (k < 1.3f) 1f else 0f, k < 1.2f) },
    GuidePage("Rows to clear", "Each level asks for more rows and drops a little faster. Endless goes on and on.", 3f) { t, ink ->
        drawDropDemo(ink, t, dropDemoBoard(DropDemoRows), DropRules.STEP_S, 0, 3, 5f + (t % 3f) * 3f, DropRules.NOOK) }
)

private suspend fun dropWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
