package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.SlideTile
import com.topgames.core.games.SlideTileState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Slide Puzzle: glazed porcelain tiles in a walnut tray. Slide whole rows into the gap until the numbers or the picture are back in order.

@Composable
internal fun SlideTileGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SlideTileState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && SlideTile.canSolve(it.n, it.cells) }
        PreparePuzzle(session, saved, {
            if (endless) SlideTile.new(level, Random.nextInt(1, Int.MAX_VALUE), true, slideTileSize(prefs), slideTilePicture(prefs, Random.nextInt(SlideTile.Pictures)))
            else if (state.dailyModeActive) SlideTile.new(level, currentEpochDay().toInt() * 53 + 79, size = 4, picture = 1 + currentEpochDay().toInt() % SlideTile.Pictures)
            else SlideTile.new(level, levelSeed(level, 79))
        }) { SlideTileTable(game, state, store, prefs, endless, it) }
    }
}
private fun slideTileSize(prefs: PuzzlePrefs) = 3 + prefs.number("size", 1)
/** 0 numbers, 1 to 4 a picture, 5 a different picture each time. */
private fun slideTilePicture(prefs: PuzzlePrefs, any: Int) = prefs.number("look", 5).let { if (it == 5) 1 + any else it }

@Composable
private fun SlideTileTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: SlideTileState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<SlideTileState>(scope) }
    var now by remember(session) { mutableStateOf(first) }; val n = now.n
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardSize by remember(session) { mutableStateOf(0f) }
    val bestKey = if (endless) "bestE$n" else if (state.dailyModeActive) "bestDay" else "best${now.level}"
    val best = prefs.number(bestKey, 0)
    val key0 = now.start to now.picture
    // Where each tile is shown, in squares, by tile number.
    val shownX = remember(session, key0) { List(n * n) { t -> Animatable(now.cells.indexOf(t) % n.toFloat()) } }
    val shownY = remember(session, key0) { List(n * n) { t -> Animatable((now.cells.indexOf(t) / n).toFloat()) } }
    val whole = remember(session, key0) { Animatable(0f) }; val rise = remember(session, key0) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }
    val numbers = prefs.on("marks", true)
    LaunchedEffect(session, key0) { rise.animateTo(1f, tween(650, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.25f, tween(520)) } else glow.snapTo(0f) }
    // Tiles let go mid-drag carry on from where the finger left them: (tiles, way, how far).
    var letGo by remember(session) { mutableStateOf<Triple<List<Int>, Pair<Int, Int>, Float>?>(null) }
    LaunchedEffect(now.cells, shownX) {
        letGo?.let { (tiles, way, d) -> for (t in tiles) { shownX[t].snapTo(shownX[t].value + way.first * d); shownY[t].snapTo(shownY[t].value + way.second * d) } }; letGo = null
        for (i in now.cells.indices) { val t = now.cells[i]; if (t == 0) continue; val x = (i % n).toFloat(); val y = (i / n).toFloat()
            if (shownX[t].targetValue != x) launch { shownX[t].animateTo(x, spring(dampingRatio = .8f, stiffness = 900f)) }
            if (shownY[t].targetValue != y) launch { shownY[t].animateTo(y, spring(dampingRatio = .8f, stiffness = 900f)) } }
    }
    fun prepareNext() { if (endless) { val z = slideTileSize(prefs); val look = prefs.number("look", 5); ahead.prepare(z to look) { SlideTile.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z, if (look == 5) 1 + Random.nextInt(SlideTile.Pictures) else look) } } }
    LaunchedEffect(session) { prepareNext() }

    suspend fun next(done: Int, points: Int) {
        val z = slideTileSize(prefs); val look = prefs.number("look", 5)
        val f = ahead.take(z to look) { SlideTile.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z, if (look == 5) 1 + Random.nextInt(SlideTile.Pictures) else look) }
        rise.animateTo(0f, tween(240)); now = f.copy(done = done, points = points); hint = null; finished = false
        store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext()
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null
        val stars = SlideTile.stars(now); val newBest = best == 0 || now.moves < best; if (newBest) prefs.set(bestKey, now.moves)
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(260)
            launch { for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 11, 14)[k], .6f); delay(130) } }
            store.playClip("glass_clink_chime.wav", 5, .4f)
            val g = SlideTileGeo(boardSize, n); launch { for (k in 0 until 8) { sparks.burst(g.o + Offset(Random.nextFloat() * g.side, Random.nextFloat() * g.side), SlideTileSparks.random(), g.u * .7f, 6, .6f); delay(70) } }
            whole.animateTo(1f, tween(1400, easing = LinearEasing))
            if (endless) { val points = now.points + SlideTile.score(now); store.updateVaultBestScore(game, points); cheer = if (newBest && best > 0) "New best: ${now.moves} moves!" else if (stars == 3) "Back in order, in par!" else listOf("All in order!", "Neatly done!", "Well slid!").random(); delay(1200); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, SlideTile.score(now), if (newBest && best > 0) "New best!" else if (stars == 3) "In par!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (SlideTile.solved(now)) { delay(500); finish() } }

    fun press(i: Int) {
        if (finished) return
        val run = SlideTile.line(now, i); if (run.isEmpty()) { store.playClip("wood_capture_thock.wav", -4, .2f); return }
        now = SlideTile.press(now, i); hint = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playClip("tile_set.wav", (run.size - 1).coerceAtMost(4) - 2, .5f); if (run.size > 1) store.playClip("board_slide.wav", 2, .25f)
        if (SlideTile.solved(now)) finish()
    }
    fun change(to: SlideTileState) { if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .4f); if (SlideTile.solved(now)) finish() }
    fun askHint() {
        if (finished || thinking || hint != null) return; thinking = true
        val at = now; scope.launch { val h = withContext(Dispatchers.Default) { SlideTile.hint(at) }; thinking = false; if (now != at || h == null) return@launch; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    }
    fun follow() { val h = hint ?: return; hint = null; press(h.at.first()) }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            // An arrow moves the tile beside the gap in that way.
            go != null -> { val g = SlideTile.gap(now); val x = g % n - go.first; val y = g / n - go.second; if (x in 0 until n && y in 0 until n) press(y * n + x); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(SlideTile.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(SlideTile.undo(now)); true }
            k == Key.R -> { change(SlideTile.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.N -> { prefs.set("marks", !numbers); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val home = SlideTile.placed(now); val total = n * n - 1
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's puzzle" else "Level ${now.level}  ·  ${SlideTile.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "All in order!" else "$home of $total tiles home", home / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        SlideTileStrip(now.moves, now.par, best, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(SlideTile.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(SlideTile.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(SlideTile.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, if (thinking) "Thinking" else "Hint", ready = !finished && !thinking && hint == null) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val pressNow by rememberUpdatedState(::press); val nowState by rememberUpdatedState(now); val finishedNow by rememberUpdatedState(finished)
            var drag by remember(session) { mutableStateOf(0f) }; var dragRun by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var dragWay by remember(session) { mutableStateOf(0 to 0) }
            SlideTileBoard(SlideTileView(now, shownX, shownY, hint, { glow.value }, { rise.value }, { whole.value }, numbers, dragRun, dragWay, { drag }),
                Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Slide board, $n by $n. $home of $total tiles home. ${now.moves} moves, par ${now.par}." }
                    .pointerInput(session, n) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val g = SlideTileGeo(size.width.toFloat(), n); val cell = g.cellAt(down.position) ?: return@awaitEachGesture
                            if (finishedNow) return@awaitEachGesture
                            val s = nowState; val run = SlideTile.line(s, cell); if (run.isEmpty()) { pressNow(cell); return@awaitEachGesture }
                            down.consume(); val gp = SlideTile.gap(s); val way = (gp % n - cell % n).coerceIn(-1, 1) to (gp / n - cell / n).coerceIn(-1, 1)
                            dragRun = run.map { s.cells[it] }; dragWay = way; drag = 0f; var moved = 0f; var travel = 0f
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                val d = c.positionChange(); travel += abs(d.x) + abs(d.y); moved += (d.x * way.first + d.y * way.second) / g.u; drag = moved.coerceIn(0f, 1f); c.consume()
                                if (!c.pressed) break
                            }
                            val go = travel < g.u * .12f || drag > .35f
                            if (go) {
                                if (drag > 0f) letGo = Triple(dragRun, way, drag)
                                dragRun = emptyList(); drag = 0f; pressNow(cell)
                            } else { val from = drag; scope.launch { val a = Animatable(from); a.animateTo(0f, spring(dampingRatio = .7f, stiffness = 700f)) { drag = value }; dragRun = emptyList() } }
                        }
                    })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Numbers on tiles", "Small numbers help with the pictures", numbers) { prefs.set("marks", it) }
            if (endless) {
                ChoiceRow("How big?", "Starts a new puzzle", listOf("3 by 3", "4 by 4", "5 by 5", "6 by 6"), prefs.number("size", 1)) { prefs.set("size", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
                ChoiceRow("Tiles", "Starts a new puzzle", listOf("Numbers", "Sunset", "Mountains", "Balloons", "Night", "Mixed"), prefs.number("look", 5)) { prefs.set("look", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            } else Text("Tap or drag a tile in line with the gap to slide it, and every tile between, into the gap.", color = Look.InkSoft)
        }
    }
}

/** Moves against par, and the best so far. */
@Composable
private fun SlideTileStrip(moves: Int, par: Int, best: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val stars = when { moves <= par -> 3; moves <= par * 3 / 2 + 4 -> 2; else -> 1 }
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$moves moves, par $par" + (if (best > 0) ", best $best" else "") }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            val y = size.height / 2; val r = size.height * .2f
            slideTileFace(Rect(Offset(0f, y - r * 1.25f), Size(r * 2.5f, r * 2.5f)), 0, "", false, 1f, Look.dark)
            with(ink) {
                word("$moves", Offset(r * 4.4f, y), size.height * .38f, Look.Ink, FontWeight.Black)
                word("moves · par $par", Offset(r * 4.4f + size.height * 1.85f, y - (if (best > 0) size.height * .13f else 0f)), size.height * .22f, Look.InkSoft, FontWeight.Bold)
                if (best > 0) word("best $best", Offset(r * 4.4f + size.height * 1.85f, y + size.height * .17f), size.height * .2f, Color(0xFFB9781F), FontWeight.Black)
            }
            for (i in 0..2) slideTileStar(Offset(size.width - r * (1.1f + 2.3f * (2 - i)), y), r, i < stars)
        }
    }
}
private fun DrawScope.slideTileStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * kotlin.math.cos(a)).toFloat(); val y = c.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F)); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } } else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

// ==================== THE TRAY ====================

private class SlideTileGeo(val w: Float, val n: Int) {
    val u = w / (n + 2 * RIM); val o = Offset(u * RIM, u * RIM); val side = u * n
    fun cellAt(p: Offset): Int? { val x = kotlin.math.floor((p.x - o.x) / u).toInt(); val y = kotlin.math.floor((p.y - o.y) / u).toInt(); return if (x in 0 until n && y in 0 until n) y * n + x else null }
    companion object { const val RIM = .22f }
}
private val SlideTileSparks = listOf(Color(0xFFFFD27A), Color(0xFF8FD3FF), Color(0xFFFFB3C9), Color(0xFFFFFFFF))

/** A walnut tray with a dark felt floor. Drawn once and kept. */
private fun DrawScope.slideTileTray(n: Int) {
    val g = SlideTileGeo(size.width, n); val u = g.u; val r = CornerRadius(u * .32f)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(u * .02f * i, u * .05f * i), size, r)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF8A5A3A), Color(0xFF5E3A22), Color(0xFF6E4429)), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    val rnd = Random(17); repeat(24) { val y = rnd.nextFloat() * size.height; drawLine(Color(0xFF3E2414).copy(alpha = .18f), Offset(0f, y), Offset(size.width, y + (rnd.nextFloat() - .5f) * u * .4f), u * (.01f + rnd.nextFloat() * .02f)) }
    drawRoundRect(Color.White.copy(alpha = .18f), Offset(u * .03f, u * .03f), Size(size.width - u * .06f, size.height - u * .06f), r, style = Stroke(u * .03f))
    drawRoundRect(if (Look.dark) Color(0xFF10181F) else Color(0xFF1F2E36), g.o - Offset(u * .03f, u * .03f), Size(g.side + u * .06f, g.side + u * .06f), CornerRadius(u * .14f))
    drawInnerShade(g.o, Size(g.side, g.side), u * .14f, u * .18f)
}

/** The pictures on the tiles, drawn by code to fill [s] squares from the corner [o]. */
private fun DrawScope.slideTilePicture(kind: Int, o: Offset, s: Float) = translate(o.x, o.y) {
    fun at(x: Float, y: Float) = Offset(x * s, y * s)
    when (kind) {
        1 -> { // Sunset over the sea with a sailing boat.
            drawRect(Brush.verticalGradient(listOf(Color(0xFF4B3B8F), Color(0xFFE8628A), Color(0xFFFFB067), Color(0xFFFFE0A3)), 0f, s * .62f), Offset.Zero, Size(s, s * .62f))
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFC75A), Color(0x00FFC75A)), at(.62f, .55f), s * .3f), s * .3f, at(.62f, .55f))
            drawCircle(Color(0xFFFFE89A), s * .13f, at(.62f, .56f))
            drawRect(Brush.verticalGradient(listOf(Color(0xFFE77B6A), Color(0xFF6D4A8C), Color(0xFF263D73)), s * .6f, s), at(0f, .6f), Size(s, s * .4f))
            for (k in 0 until 9) { val y = .64f + k * .04f; drawLine(Color(0xFFFFD98A).copy(alpha = .5f - k * .045f), at(.62f - .14f + k * .005f, y), at(.62f + .14f - k * .005f, y), s * .008f, StrokeCap.Round) }
            val hull = Path().apply { moveTo(s * .16f, s * .7f); lineTo(s * .4f, s * .7f); lineTo(s * .36f, s * .75f); lineTo(s * .2f, s * .75f); close() }; drawPath(hull, Color(0xFF2A1E3A))
            drawLine(Color(0xFF2A1E3A), at(.28f, .7f), at(.28f, .38f), s * .01f)
            drawPath(Path().apply { moveTo(s * .29f, s * .39f); lineTo(s * .29f, s * .68f); lineTo(s * .4f, s * .68f); close() }, Color(0xFFFFF0DC))
            drawPath(Path().apply { moveTo(s * .27f, s * .44f); lineTo(s * .27f, s * .68f); lineTo(s * .18f, s * .68f); close() }, Color(0xFFFFD9C2))
            for ((x, y) in listOf(.2f to .2f, .27f to .16f, .78f to .26f)) drawPath(Path().apply { moveTo(s * (x - .03f), s * y); quadraticTo(s * (x - .015f), s * (y - .02f), s * x, s * y); quadraticTo(s * (x + .015f), s * (y - .02f), s * (x + .03f), s * y) }, Color(0xFF2A1E3A), style = Stroke(s * .007f))
            drawCircle(Color(0xFF3E2C5C), s * .45f, at(.98f, 1.2f)); drawCircle(Color(0xFF2E7A4F), s * .02f, at(.95f, .8f))
        }
        2 -> { // Snowy mountains over a still lake, with pines.
            drawRect(Brush.verticalGradient(listOf(Color(0xFF6DB7F0), Color(0xFFBFE4FF)), 0f, s * .6f), Offset.Zero, Size(s, s * .6f))
            drawCircle(Color.White.copy(alpha = .8f), s * .06f, at(.18f, .16f)); drawCircle(Color.White.copy(alpha = .8f), s * .08f, at(.25f, .15f)); drawCircle(Color.White.copy(alpha = .8f), s * .05f, at(.32f, .17f))
            fun peak(x: Float, top: Float, w: Float, c: Color, snow: Boolean) { drawPath(Path().apply { moveTo(s * (x - w), s * .6f); lineTo(s * x, s * top); lineTo(s * (x + w), s * .6f); close() }, c); if (snow) drawPath(Path().apply { moveTo(s * (x - w * .3f), s * (top + (.6f - top) * .3f)); lineTo(s * x, s * top); lineTo(s * (x + w * .3f), s * (top + (.6f - top) * .3f)); lineTo(s * (x + w * .1f), s * (top + (.6f - top) * .24f)); lineTo(s * (x - w * .05f), s * (top + (.6f - top) * .34f)); close() }, Color.White) }
            peak(.3f, .22f, .4f, Color(0xFF5D6F9B), true); peak(.72f, .14f, .42f, Color(0xFF4A5A86), true); peak(.52f, .34f, .3f, Color(0xFF6E81AE), true)
            drawRect(Color(0xFF3F7A55), at(0f, .56f), Size(s, s * .07f))
            drawRect(Brush.verticalGradient(listOf(Color(0xFF7FB8DC), Color(0xFF3D6E9C)), s * .62f, s), at(0f, .62f), Size(s, s * .38f))
            for (k in 0 until 3) { val x = listOf(.3f, .72f, .52f)[k]; val w = listOf(.4f, .42f, .3f)[k]; val top = listOf(.22f, .14f, .34f)[k]; drawPath(Path().apply { moveTo(s * (x - w), s * .63f); lineTo(s * x, s * (1.26f - top) * .92f + s * .05f); lineTo(s * (x + w), s * .63f); close() }, Color(0xFF6E81AE).copy(alpha = .28f)) }
            for (k in 0 until 7) { val x = .04f + k * .15f + (k % 2) * .03f; val h = .12f + (k % 3) * .03f; drawPath(Path().apply { moveTo(s * x, s * (.6f - h)); lineTo(s * (x + .045f), s * .62f); lineTo(s * (x - .045f), s * .62f); close() }, Color(0xFF1F5A3A)) }
            for (k in 0 until 6) drawLine(Color.White.copy(alpha = .35f), at(.1f + k * .14f, .72f + (k % 3) * .07f), at(.18f + k * .14f, .72f + (k % 3) * .07f), s * .006f, StrokeCap.Round)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xAAFFF6C8), Color.Transparent), at(.86f, .1f), s * .16f), s * .16f, at(.86f, .1f)); drawCircle(Color(0xFFFFF0A8), s * .05f, at(.86f, .1f))
            for ((x, y) in listOf(.55f to .1f, .6f to .13f, .42f to .2f)) drawPath(Path().apply { moveTo(s * (x - .022f), s * y); quadraticTo(s * (x - .011f), s * (y - .016f), s * x, s * y); quadraticTo(s * (x + .011f), s * (y - .016f), s * (x + .022f), s * y) }, Color(0xFF3A4A6A), style = Stroke(s * .006f))
            // A cabin on the shore and a little rowing boat.
            drawRect(Color(0xFF8B5A3C), at(.8f, .5f), Size(s * .1f, s * .08f)); drawPath(Path().apply { moveTo(s * .785f, s * .5f); lineTo(s * .85f, s * .45f); lineTo(s * .915f, s * .5f); close() }, Color(0xFFB8463A)); drawRect(Color(0xFFFFD46B), at(.82f, .52f), Size(s * .025f, s * .025f))
            drawPath(Path().apply { moveTo(s * .3f, s * .84f); lineTo(s * .46f, s * .84f); lineTo(s * .43f, s * .875f); lineTo(s * .33f, s * .875f); close() }, Color(0xFFC0453A)); drawLine(Color(0xFF6B4A2B), at(.34f, .83f), at(.44f, .87f), s * .006f)
            for (k in 0 until 3) drawLine(Color.White.copy(alpha = .4f), at(.28f - k * .03f, .9f + k * .025f), at(.48f + k * .03f, .9f + k * .025f), s * .005f, StrokeCap.Round)
            val fl = Random(4); repeat(18) { drawCircle(listOf(Color(0xFFFFE066), Color.White, Color(0xFFFF8FB1))[it % 3], s * .005f, at(fl.nextFloat(), .575f + fl.nextFloat() * .045f)) }
        }
        3 -> { // Hot-air balloons over green hills.
            drawRect(Brush.verticalGradient(listOf(Color(0xFF8FD0FF), Color(0xFFE1F4FF)), 0f, s), Offset.Zero, Size(s, s))
            for ((x, y, r) in listOf(Triple(.2f, .2f, .07f), Triple(.75f, .12f, .06f), Triple(.55f, .45f, .05f))) { drawCircle(Color.White, s * r, at(x, y)); drawCircle(Color.White, s * r * 1.3f, at(x + r, y - r * .3f)); drawCircle(Color.White, s * r, at(x + r * 2.1f, y)) }
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xCCFFF3B0), Color.Transparent), at(.08f, .06f), s * .22f), s * .22f, at(.08f, .06f)); drawCircle(Color(0xFFFFE07A), s * .07f, at(.08f, .06f))
            for ((x, y) in listOf(.44f to .14f, .5f to .18f, .86f to .52f, .4f to .58f)) drawPath(Path().apply { moveTo(s * (x - .025f), s * y); quadraticTo(s * (x - .012f), s * (y - .018f), s * x, s * y); quadraticTo(s * (x + .012f), s * (y - .018f), s * (x + .025f), s * y) }, Color(0xFF4A5A7A), style = Stroke(s * .006f))
            drawCircle(Color(0xFF9FD48A), s * .9f, at(.5f, 1.62f))
            drawCircle(Color(0xFF7CC46A), s * .7f, at(.2f, 1.35f)); drawCircle(Color(0xFF5AAE57), s * .8f, at(.95f, 1.45f))
            clipPath(Path().apply { addOval(Rect(at(.2f, 1.35f) - Offset(s * .7f, s * .7f), Size(s * 1.4f, s * 1.4f))) }) { for (k in 0 until 6) drawLine(Color(0xFF93D07A), at(-.1f + k * .12f, .74f + k * .04f), at(.5f + k * .12f, .66f + k * .05f), s * .02f, StrokeCap.Round) }
            clipPath(Path().apply { addOval(Rect(at(.95f, 1.45f) - Offset(s * .8f, s * .8f), Size(s * 1.6f, s * 1.6f))) }) { for (k in 0 until 7) drawLine(Color(0xFF4C9A4B), at(.4f + k * .1f, .75f + k * .035f), at(1.1f, .62f + k * .05f), s * .018f, StrokeCap.Round) }
            // A red barn and round trees on the hills.
            drawRect(Color(0xFFC0453A), at(.72f, .8f), Size(s * .13f, s * .09f)); drawPath(Path().apply { moveTo(s * .705f, s * .8f); lineTo(s * .785f, s * .74f); lineTo(s * .865f, s * .8f); close() }, Color(0xFF7A2E2A)); drawRect(Color.White, at(.765f, .835f), Size(s * .04f, s * .055f))
            for ((x, y, r) in listOf(Triple(.1f, .79f, .04f), Triple(.17f, .83f, .03f), Triple(.62f, .9f, .035f), Triple(.92f, .74f, .03f), Triple(.38f, .93f, .04f))) { drawLine(Color(0xFF6B4A2B), at(x, y), at(x, y + r * 1.6f), s * .012f); drawCircle(Color(0xFF2F7A3F), s * r, at(x, y)); drawCircle(Color(0x33FFFFFF), s * r * .45f, at(x - r * .3f, y - r * .3f)) }
            val fr = Random(9); repeat(26) { drawCircle(listOf(Color(0xFFFFE066), Color.White, Color(0xFFFF8FB1))[it % 3], s * .006f, at(fr.nextFloat(), .86f + fr.nextFloat() * .13f)) }
            fun balloon(c: Offset, r: Float, a: Color, b: Color) {
                val body = Path().apply { moveTo(c.x, c.y + r * 1.25f); cubicTo(c.x - r * 1.5f, c.y + r * .2f, c.x - r * 1.1f, c.y - r * 1.2f, c.x, c.y - r * 1.15f); cubicTo(c.x + r * 1.1f, c.y - r * 1.2f, c.x + r * 1.5f, c.y + r * .2f, c.x, c.y + r * 1.25f); close() }
                drawPath(body, a); clipPath(body) { for (k in -2..2 step 2) drawOval(b, Offset(c.x + k * r * .32f - r * .16f, c.y - r * 1.3f), Size(r * .32f, r * 2.8f)) }
                drawPath(body, com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), c - Offset(r * .4f, r * .5f), r * .9f))
                drawLine(Color(0xFF6B4A2B), c + Offset(-r * .2f, r * 1.2f), c + Offset(-r * .18f, r * 1.55f), r * .05f); drawLine(Color(0xFF6B4A2B), c + Offset(r * .2f, r * 1.2f), c + Offset(r * .18f, r * 1.55f), r * .05f)
                drawRoundRect(Color(0xFF8B5A2B), c + Offset(-r * .22f, r * 1.52f), Size(r * .44f, r * .3f), CornerRadius(r * .06f))
            }
            balloon(at(.88f, .78f) - Offset(0f, s * .5f), s * .035f, Color(0xFF3FBF9F), Color(0xFFFFF0C2)); balloon(at(.15f, .62f), s * .03f, Color(0xFFFF7FB0), Color.White)
            balloon(at(.3f, .4f), s * .14f, Color(0xFFE8455A), Color(0xFFFFD45E)); balloon(at(.72f, .33f), s * .11f, Color(0xFF4F8FE8), Color.White); balloon(at(.58f, .66f), s * .08f, Color(0xFFFF9B3D), Color(0xFF9B5DE8))
        }
        else -> { // A moonlit village by a river, busy enough that every tile has something to see.
            drawRect(Brush.verticalGradient(0f to Color(0xFF141B4D), .34f to Color(0xFF3B2F7A), .54f to Color(0xFF8E4F8F), .66f to Color(0xFFE9907A), startY = 0f, endY = s * .7f), Offset.Zero, Size(s, s * .7f))
            val rnd = Random(5); repeat(70) { val y = rnd.nextFloat() * .55f; drawCircle(Color.White.copy(alpha = (.5f + rnd.nextFloat() * .5f) * (1f - y)), s * (.003f + rnd.nextFloat() * .007f), at(rnd.nextFloat(), y)) }
            for ((x, y) in listOf(.86f to .1f, .55f to .07f, .1f to .36f, .92f to .44f)) { drawLine(Color.White, at(x - .018f, y), at(x + .018f, y), s * .005f, StrokeCap.Round); drawLine(Color.White, at(x, y - .018f), at(x, y + .018f), s * .005f, StrokeCap.Round) }
            val moon = at(.3f, .22f)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x80FFF3C2), Color(0x22FFF3C2), Color.Transparent), moon, s * .26f), s * .26f, moon)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFBE6), Color(0xFFFFE7A0)), moon - Offset(s * .03f, s * .03f), s * .13f), s * .11f, moon)
            for ((dx, dy, r) in listOf(Triple(-.03f, -.02f, .022f), Triple(.04f, .03f, .016f), Triple(.01f, .06f, .012f), Triple(-.05f, .04f, .01f))) drawCircle(Color(0x33C9A24A), s * r, moon + Offset(s * dx, s * dy))
            for ((x, y, w) in listOf(Triple(.5f, .3f, .42f), Triple(.05f, .47f, .3f), Triple(.62f, .5f, .32f))) { drawRoundRect(Color(0x55E8C8F0), at(x, y), Size(s * w, s * .035f), CornerRadius(s * .02f)); drawRoundRect(Color(0x40E8C8F0), at(x + w * .2f, y - .025f), Size(s * w * .5f, s * .03f), CornerRadius(s * .02f)) }
            drawPath(Path().apply { moveTo(0f, s * .66f); cubicTo(s * .2f, s * .55f, s * .35f, s * .62f, s * .5f, s * .6f); cubicTo(s * .7f, s * .56f, s * .85f, s * .63f, s, s * .58f); lineTo(s, s * .8f); lineTo(0f, s * .8f); close() }, Color(0xFF4A3F7E))
            drawPath(Path().apply { moveTo(0f, s * .74f); cubicTo(s * .25f, s * .68f, s * .5f, s * .74f, s * .7f, s * .7f); cubicTo(s * .85f, s * .67f, s * .95f, s * .72f, s, s * .7f); lineTo(s, s * .88f); lineTo(0f, s * .88f); close() }, Color(0xFF2F2C5E))
            // A tall tower with a glowing clock face.
            drawRect(Color(0xFF3A3263), at(.6f, .46f), Size(s * .07f, s * .32f)); drawPath(Path().apply { moveTo(s * .59f, s * .46f); lineTo(s * .635f, s * .38f); lineTo(s * .68f, s * .46f); close() }, Color(0xFF7A3E5E))
            drawCircle(Color(0xFFFFE08A), s * .02f, at(.635f, .51f)); drawRect(Color(0xFFFFD46B), at(.623f, .6f), Size(s * .024f, s * .04f))
            val roofs = listOf(Color(0xFF8C3F5C), Color(0xFF2F6F73), Color(0xFFA0553A), Color(0xFF5A4A8C), Color(0xFF8C3F5C), Color(0xFF2F6F73))
            val walls = listOf(Color(0xFF4A4372), Color(0xFF3E4A72), Color(0xFF574468), Color(0xFF42406A), Color(0xFF4E466E), Color(0xFF3C3F66))
            for ((k, h) in listOf(Triple(.03f, .72f, .13f), Triple(.18f, .69f, .16f), Triple(.36f, .73f, .12f), Triple(.49f, .7f, .1f), Triple(.7f, .71f, .14f), Triple(.86f, .68f, .12f)).withIndex()) {
                val (x, y, w) = h
                drawRect(walls[k], at(x, y), Size(s * w, s * (.86f - y))); drawPath(Path().apply { moveTo(s * (x - .015f), s * y); lineTo(s * (x + w / 2), s * (y - w * .5f)); lineTo(s * (x + w + .015f), s * y); close() }, roofs[k])
                if (k % 2 == 0) drawRect(Color(0xFF2A2440), at(x + w * .66f, y - w * .42f), Size(s * w * .14f, s * w * .3f))
                val lit = Color(0xFFFFD46B); val win = s * w * .2f
                drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x40FFD46B), Color.Transparent), at(x + w * .3f, y + .04f), s * w * .5f), s * w * .5f, at(x + w * .3f, y + .04f))
                drawRect(lit, at(x + w * .18f, y + w * .25f), Size(win, win)); drawRect(if (k % 3 == 1) Color(0xFF2A2440) else lit, at(x + w * .6f, y + w * .25f), Size(win, win))
                drawRect(Color(0xFF241C30), at(x + w * .4f, .86f - w * .5f), Size(s * w * .22f, s * w * .5f))
            }
            drawRect(Brush.verticalGradient(listOf(Color(0xFF2B3A7A), Color(0xFF141B4D)), s * .86f, s), at(0f, .86f), Size(s, s * .14f))
            for (k in 0 until 6) { val y = .885f + k * .02f; val half = .09f - k * .012f; drawLine(Color(0xFFFFF3C2).copy(alpha = .7f - k * .1f), at(.3f - half, y), at(.3f + half, y), s * .007f, StrokeCap.Round) }
            for (k in 0 until 5) drawLine(Color(0x55FFD46B), at(.08f + k * .2f, .9f + (k % 2) * .05f), at(.14f + k * .2f, .9f + (k % 2) * .05f), s * .005f, StrokeCap.Round)
            for ((x, h) in listOf(-.01f to .2f, .06f to .15f, .93f to .22f, 1.0f to .16f)) { drawPath(Path().apply { moveTo(s * x, s * (.92f - h)); lineTo(s * (x + .06f), s * .93f); lineTo(s * (x - .06f), s * .93f); close() }, Color(0xFF162238)) }
            for (k in 0 until 9) drawCircle(Color(0xFFFFF59A).copy(alpha = .8f), s * .006f, at(.1f + rnd.nextFloat() * .8f, .78f + rnd.nextFloat() * .2f))
        }
    }
}

/** One porcelain tile in [r]. Numbers tiles are glazed in soft colours by row; picture tiles show their piece of the picture with a small number. */
private fun DrawScope.slideTileFace(r: Rect, picture: Int, label: String, home: Boolean, alpha: Float, dark: Boolean, n: Int = 4, t: Int = 1, pictureAt: Offset = Offset.Zero, pictureSide: Float = 0f, joins: Float = 1f) {
    val cr = CornerRadius(r.width * .14f * joins); val inset = r.width * .035f * joins
    val box = Rect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset)
    drawRoundRect(Color.Black.copy(alpha = .3f * alpha * joins), box.topLeft + Offset(0f, r.width * .05f), box.size, cr)
    val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(box, cr)) }
    if (picture == 0) {
        val row = if (t == 0) 0 else (t - 1) / n
        val hue = listOf(Color(0xFFFFF4E0), Color(0xFFE6F3EA), Color(0xFFE5EEFA), Color(0xFFF7E6EF), Color(0xFFFFF0D6), Color(0xFFEAE7F7))[row % 6]
        val base = if (dark) lerp(hue, Color(0xFF2A3440), .55f) else hue
        drawPath(shape, Brush.verticalGradient(listOf(lerp(base, Color.White, .45f), base, lerp(base, Color.Black, .12f)), box.top, box.bottom), alpha = alpha)
    } else clipPath(shape) { slideTilePicture(picture, pictureAt, pictureSide) }
    // Glaze: a soft highlight top-left and a darker rim.
    drawPath(shape, Brush.linearGradient(listOf(Color.White.copy(alpha = .38f * joins), Color.Transparent, Color.Black.copy(alpha = .12f * joins)), box.topLeft, box.bottomRight), alpha = alpha)
    drawPath(shape, (if (home && picture == 0) Color(0xFFD9A441) else Color.Black.copy(alpha = .18f)).copy(alpha = (if (home && picture == 0) .9f else .18f) * alpha * joins), style = Stroke(r.width * (if (home && picture == 0) .03f else .015f)))
    if (label.isNotEmpty()) {
        if (picture == 0) slideTileNumber(label, box.center, box.width * .42f, if (dark) Color(0xFFF4EBDD) else Color(0xFF3B2A20), alpha)
        else { val c = box.topLeft + Offset(box.width * .19f, box.width * .19f); drawCircle(Color.Black.copy(alpha = .35f * alpha * joins), box.width * .14f, c); slideTileNumber(label, c, box.width * .15f, Color.White.copy(alpha = joins), alpha) }
    }
}

/** Numbers drawn from strokes, so they need no font and scale cleanly. */
private fun DrawScope.slideTileNumber(text: String, c: Offset, h: Float, col: Color, alpha: Float) {
    val w = h * .56f; val gap = w * .3f; val total = text.length * w + (text.length - 1) * gap; var x = c.x - total / 2
    for (ch in text) { slideTileDigit(ch - '0', Offset(x, c.y - h / 2), w, h, col.copy(alpha = col.alpha * alpha)); x += w + gap }
}
private fun DrawScope.slideTileDigit(d: Int, o: Offset, w: Float, h: Float, col: Color) {
    // Seven bars: top, top-right, bottom-right, bottom, bottom-left, top-left, middle.
    val bars = listOf(0b1111110, 0b0110000, 0b1101101, 0b1111001, 0b0110011, 0b1011011, 0b1011111, 0b1110000, 0b1111111, 0b1111011)[d.coerceIn(0, 9)]
    val t = h * .14f; val m = o.y + h / 2
    fun bar(on: Int, a: Offset, b: Offset) { if (bars and (1 shl (6 - on)) != 0) drawLine(col, a, b, t, StrokeCap.Round) }
    val l = o.x + t / 2; val r = o.x + w - t / 2; val tp = o.y + t / 2; val bt = o.y + h - t / 2
    bar(0, Offset(l, tp), Offset(r, tp)); bar(1, Offset(r, tp), Offset(r, m)); bar(2, Offset(r, m), Offset(r, bt)); bar(3, Offset(l, bt), Offset(r, bt)); bar(4, Offset(l, m), Offset(l, bt)); bar(5, Offset(l, tp), Offset(l, m)); bar(6, Offset(l, m), Offset(r, m))
}

private class SlideTileView(val s: SlideTileState, val x: List<Animatable<Float, *>>, val y: List<Animatable<Float, *>>, val hint: LogicHint?, val glow: () -> Float, val rise: () -> Float, val whole: () -> Float, val numbers: Boolean, val dragRun: List<Int>, val dragWay: Pair<Int, Int>, val drag: () -> Float)

@Composable
private fun SlideTileBoard(v: SlideTileView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.n) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { slideTileTray(s.n) } }) { } }
    Canvas(modifier) {
        val g = SlideTileGeo(size.width, s.n); val u = g.u; val n = s.n; val rise = v.rise(); val whole = v.whole(); val joins = 1f - smooth(whole, .1f, .6f)
        val h = v.hint
        if (h != null) { val home = h.because.last(); val p = g.o + Offset(home % n * u, home / n * u); drawRoundRect(Color(0xFFFFE08A).copy(alpha = .35f + .4f * v.glow()), p + Offset(u * .06f, u * .06f), Size(u * .88f, u * .88f), CornerRadius(u * .12f), style = Stroke(u * .04f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .1f, u * .07f)))) }
        val drag = v.drag()
        for (t in 1 until n * n) {
            val k = smooth(rise, (t % n + t / n) * .02f, .5f + (t % n + t / n) * .02f); if (k <= 0f) continue
            val inDrag = t in v.dragRun
            val px = v.x[t].value + (if (inDrag) v.dragWay.first * drag else 0f); val py = v.y[t].value + (if (inDrag) v.dragWay.second * drag else 0f)
            val lift = if (inDrag && drag > 0f) u * .02f else 0f
            val r = Rect(g.o + Offset(px * u, py * u - lift + (1f - k) * u * .3f), Size(u, u))
            val homeSq = SlideTile.home(n, t); val atHome = s.cells[homeSq] == t
            slideTileFace(r, s.picture, if (v.numbers || s.picture == 0) "$t" else "", atHome, k, dark, n, t, r.topLeft - Offset(homeSq % n * u, homeSq / n * u), g.side, if (s.picture == 0) 1f else joins)
            if (h != null && s.cells.getOrNull(h.at.first()) == t) drawRoundRect(Color(0xFFFFE08A).copy(alpha = .5f + .5f * v.glow()), r.topLeft + Offset(u * .03f, u * .03f), Size(u * .94f, u * .94f), CornerRadius(u * .14f), style = Stroke(u * .06f))
        }
        // The last tile drops into the gap when the puzzle is done.
        if (whole > 0f) {
            val t = 0; val k = smooth(whole, 0f, .4f); val r = Rect(g.o + Offset((n - 1) * u, (n - 1) * u - (1f - k) * u * .6f), Size(u, u))
            slideTileFace(r, s.picture, if (s.picture == 0) "" else "", true, k, dark, n, n * n, r.topLeft - Offset((n - 1) * u, (n - 1) * u), g.side, if (s.picture == 0) 1f else joins)
            val sweep = smooth(whole, .45f, 1f); if (sweep in .01f..0.99f) { val x = g.o.x + (sweep * 1.6f - .3f) * g.side; drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f), Color.Transparent), Offset(x - u, g.o.y), Offset(x + u, g.o.y + u)), g.o, Size(g.side, g.side)) }
        }
        if (h != null) { val i = h.at.first(); val gp = SlideTile.gap(s); val a = g.o + Offset((i % n + .5f) * u, (i / n + .5f) * u); val b = g.o + Offset((gp % n + .5f) * u, (gp / n + .5f) * u); val d = (b - a); val tip = a + d * (.55f + .1f * v.glow()); drawLine(Color(0xFFFFE08A), a + d * .15f, tip, u * .07f, StrokeCap.Round); val back = d / d.getDistance() * (u * .14f); val side = Offset(-back.y, back.x); drawLine(Color(0xFFFFE08A), tip, tip - back + side, u * .07f, StrokeCap.Round); drawLine(Color(0xFFFFE08A), tip, tip - back - side, u * .07f, StrokeCap.Round) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small tray of [n] by [n] with [cells] in it; [shift] slides the tiles listed in [moving] towards the gap. */
private fun DrawScope.slideTileMini(n: Int, cells: List<Int>, picture: Int, w: Float, o: Offset, moving: Set<Int> = emptySet(), way: Pair<Int, Int> = 0 to 0, shift: Float = 0f, finger: Int = -1, pressed: Boolean = false, numbers: Boolean = true) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w, w); slideTileTray(n); drawContext.size = old
    val g = SlideTileGeo(w, n); val u = g.u
    for (i in cells.indices) { val t = cells[i]; if (t == 0) continue; val m = if (t in moving) shift else 0f
        val r = Rect(g.o + Offset((i % n + way.first * m) * u, (i / n + way.second * m) * u), Size(u, u)); val hs = SlideTile.home(n, t)
        slideTileFace(r, picture, if (numbers || picture == 0) "$t" else "", i == hs, 1f, Look.dark, n, t, r.topLeft - Offset(hs % n * u, hs / n * u), g.side) }
    if (finger >= 0) drawFinger(g.o + Offset((finger % n + .6f) * u, (finger / n + .75f) * u), u * 1.1f, 1f, pressed)
}
private fun DrawScope.slideTileBox(): Pair<Float, Offset> { val w = minOf(size.width * .62f, size.height * .68f); return w to Offset((size.width - w) / 2, size.height * .04f + (size.height * .70f - w) / 2) }
private fun DrawScope.slideTileCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .3f, size.height * .06f), Size(size.width * .6f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

internal val SlideTileCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = minOf(size.width, size.height) * .86f
    slideTileMini(3, listOf(1, 2, 3, 4, 5, 6, 7, 0, 8), 1, w, Offset((size.width - w) / 2, (size.height - w) / 2), setOf(8), -1 to 0, .35f, numbers = false)
}

internal val SlideTileGuide = listOf(
    GuidePage("Slide into the gap", "Tap a tile next to the gap and it slides in.", 3.4f) { t, m ->
        val (w, o) = slideTileBox(); val k = smooth(t, .7f, 1.1f)
        slideTileMini(3, if (k >= 1f) listOf(1, 2, 3, 4, 5, 6, 7, 8, 0) else listOf(1, 2, 3, 4, 5, 6, 7, 0, 8), 0, w, o, setOf(8), -1 to 0, if (k >= 1f) 0f else k, finger = if (t < 1.4f) 8 else -1, pressed = t in .5f..1.1f)
        slideTileCaption(PuzzleInk(m), if (k >= 1f) "back in order" else "tap beside the gap")
    },
    GuidePage("Move a whole row", "Tap further along a row or column and every tile between slides at once.", 3.6f) { t, m ->
        val (w, o) = slideTileBox(); val k = smooth(t, .8f, 1.3f)
        val before = listOf(1, 2, 3, 4, 5, 6, 0, 7, 8); val after = listOf(1, 2, 3, 4, 5, 6, 7, 8, 0)
        slideTileMini(3, if (k >= 1f) after else before, 0, w, o, setOf(7, 8), -1 to 0, if (k >= 1f) 0f else k, finger = if (t < 1.6f) 8 else -1, pressed = t in .6f..1.3f)
        slideTileCaption(PuzzleInk(m), "two tiles, one move")
    },
    GuidePage("Numbers or pictures", "Put the numbers in order, or rebuild the picture. Small numbers can help.", 3.2f) { t, m ->
        val (w, o) = slideTileBox(); val pic = if (t < 1.6f) 0 else 3
        slideTileMini(3, listOf(1, 2, 3, 4, 5, 6, 7, 8, 0), pic, w, o, numbers = pic == 0)
        slideTileCaption(PuzzleInk(m), if (pic == 0) "1 to 8, row by row" else "or the whole picture")
    },
    GuidePage("Beat the par", "Fewer moves earn more stars. Your best is kept for every level.", 3.4f) { t, m ->
        val (w, o) = slideTileBox(); slideTileMini(3, listOf(1, 2, 3, 4, 5, 6, 7, 8, 0), 1, w, o, numbers = false)
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) slideTileStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
