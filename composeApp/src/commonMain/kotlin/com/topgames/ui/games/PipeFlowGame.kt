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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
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
import com.topgames.core.games.PipeFlow
import com.topgames.core.games.PipeFlowState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Pipe Flow: copper pipes on mossy slate in a garden. Turn the tiles until the water from the brass tap reaches every pipe and every flower blooms.

@Composable
internal fun PipeFlowGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<PipeFlowState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.answer.size == it.cells.size && it.locks.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) PipeFlow.new(level, Random.nextInt(1, Int.MAX_VALUE), true, pipeFlowSize(prefs), prefs.on("wrap", false)) else if (state.dailyModeActive) PipeFlow.new(level, currentEpochDay().toInt() * 47 + 73, size = 7) else PipeFlow.new(level, levelSeed(level, 73))
        }) { PipeFlowTable(game, state, store, prefs, endless, it) }
    }
}
private fun pipeFlowSize(prefs: PuzzlePrefs) = 4 + prefs.number("size", 2)
private fun pipeFlowM4(x: Int) = ((x % 4) + 4) % 4

@Composable
private fun PipeFlowTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: PipeFlowState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<PipeFlowState>(scope) }
    var now by remember(session) { mutableStateOf(first) }; val n = now.n
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardSize by remember(session) { mutableStateOf(0f) }; var cursor by remember(session) { mutableStateOf(-1) }
    val key0 = now.answer to now.start
    // How far each tile is turned on screen (quarter turns, it keeps counting up) and how full of water it looks.
    val turned = remember(session, key0) { List(now.n * now.n) { Animatable(now.cells[it].toFloat()) } }
    val wet = remember(session, key0) { val d = PipeFlow.flow(now); List(now.n * now.n) { Animatable(if (d[it] >= 0) 1f else 0f) } }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val bloom = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.25f, tween(520)) } else glow.snapTo(0f) }
    LaunchedEffect(now.cells, turned) {
        val d = PipeFlow.flow(now); val newly = (0 until n * n).filter { d[it] >= 0 && wet[it].targetValue < 1f }; val low = newly.minOfOrNull { d[it] } ?: 0
        for (i in 0 until n * n) {
            val want = now.cells[i]; val at = turned[i].targetValue; var delta = ((want - at.toInt()) % 4 + 4) % 4; if (delta == 3) delta = -1
            if (pipeFlowM4(at.toInt()) != want || at != at.toInt().toFloat()) launch { turned[i].animateTo(at.toInt().toFloat() + delta, spring(dampingRatio = .62f, stiffness = 520f)) }
            if (d[i] < 0 && wet[i].targetValue > 0f) launch { wet[i].animateTo(0f, tween(160)) }
            if (d[i] >= 0 && wet[i].targetValue < 1f) launch { delay(110L + (d[i] - low) * 55L); wet[i].animateTo(1f, tween(170, easing = LinearEasing)) }
        }
        if (newly.isNotEmpty() && !finished) store.playClip("liquid_pour_start.wav", (newly.size / 3).coerceAtMost(6), .25f)
        val blooms = newly.count { now.answer[it].countOneBits() == 1 }; if (blooms > 0) launch { delay(200L + newly.size * 30L); store.playClip("bubble_pop_soft.wav", 7, .35f) }
    }
    fun prepareNext() { if (endless) { val z = pipeFlowSize(prefs); val w = prefs.on("wrap", false); ahead.prepare(z to w) { PipeFlow.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z, w) } } }
    LaunchedEffect(session) { prepareNext() }

    suspend fun next(done: Int, points: Int) {
        val z = pipeFlowSize(prefs); val w = prefs.on("wrap", false); val f = ahead.take(z to w) { PipeFlow.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z, w) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); bloom.snapTo(0f); hint = null; finished = false
        store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun mid(i: Int) = PipeFlowGeo(boardSize, n).centre(i)
    fun finish() {
        if (finished) return
        finished = true; hint = null; cursor = -1
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(500)
            store.playClip("farm_water.wav", 0, .35f)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .65f); delay(150) } }
            launch { val d = PipeFlow.flow(now); for (i in (0 until n * n).filter { now.answer[it].countOneBits() == 1 }.sortedBy { d[it] }) { sparks.burst(mid(i), PipeFlowSparks.random(), PipeFlowGeo(boardSize, n).u * .8f, 6, .6f); delay(60) } }
            bloom.animateTo(1f, tween(1300, easing = LinearEasing))
            val stars = PipeFlow.stars(now)
            if (endless) { val points = now.points + PipeFlow.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "In full flow, in par!" else listOf("In full bloom!", "Water everywhere!", "Well done!").random(); delay(1100); cheer = null; next(now.done + 1, points) }
            else { delay(150); kept = false; store.recordVaultWin(game, PipeFlow.score(now), if (stars == 3) "In par!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (PipeFlow.solved(now)) { delay(600); finish() } }

    fun press(i: Int) {
        if (finished) return
        if (now.locks[i] != 0) { store.playClip("wood_capture_thock.wav", -2, .25f); store.showToast("This tile is pinned. Hold it to unpin."); return }
        now = PipeFlow.tap(now, i); hint = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playClip("wheel_tick.wav", (now.cells[i] * 2), .5f); store.playClip("tile_set.wav", 4, .18f)
        if (PipeFlow.solved(now)) finish()
    }
    fun pin(i: Int) { if (finished) return; now = PipeFlow.lock(now, i); haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("wood_piece_place_heavy.wav", if (now.locks[i] != 0) 3 else -2, .4f) }
    fun change(to: PipeFlowState) { if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .4f); if (PipeFlow.solved(now)) finish() }
    fun askHint() { if (finished) return; val h = PipeFlow.hint(now) ?: return; hint = h; if (!h.wrong) now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val i = h.at.first(); if (h.wrong) { pin(i); return }; repeat(h.put) { if (!finished) { now = PipeFlow.tap(now, i) } }; store.playClip("wheel_tick.wav", 4, .5f); if (PipeFlow.solved(now)) finish() }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null -> { val c = if (cursor < 0) now.source else cursor; cursor = ((c / n + go.second + n) % n) * n + (c % n + go.first + n) % n; true }
            (k == Key.Spacebar || k == Key.Enter) && cursor >= 0 -> { press(cursor); true }
            k == Key.L && cursor >= 0 -> { pin(cursor); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(PipeFlow.redo(now)); true }
            k == Key.Z && cmd -> { change(PipeFlow.undo(now)); true }
            k == Key.R -> { change(PipeFlow.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val reached = PipeFlow.flow(now).count { it >= 0 }; val total = n * n
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's garden" else "Level ${now.level}  ·  ${PipeFlow.Grades[now.grade]}") + "  ·  $n by $n" + (if (now.wrap) "  ·  wraps" else ""),
                    if (finished) "All watered!" else "$reached of $total tiles watered", reached / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Unpin it" else "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        PipeFlowStrip(now.taps, now.par, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(PipeFlow.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(PipeFlow.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && (now.cells != now.start || now.locks.any { it != 0 })) { change(PipeFlow.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val pressNow by rememberUpdatedState(::press); val pinNow by rememberUpdatedState(::pin)
            PipeFlowBoard(PipeFlowView(now, turned, wet, hint, { glow.value }, { rise.value }, { bloom.value }, cursor),
                Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Pipe board, $n by $n. Water reaches $reached of $total tiles. Taps ${now.taps}, par ${now.par}." }
                    .pointerInput(session, n) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); down.consume(); val cell = PipeFlowGeo(size.width.toFloat(), n).cellAt(down.position) ?: return@awaitEachGesture
                            if (currentEvent.buttons.isSecondaryPressed) { pinNow(cell); while (currentEvent.changes.any { it.pressed }) awaitPointerEvent(); return@awaitEachGesture }
                            val up = withTimeoutOrNull(420L) { while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } ; true }
                            if (up == true) pressNow(cell) else { pinNow(cell); while (currentEvent.changes.any { it.pressed }) awaitPointerEvent() }
                        }
                    })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) {
                ChoiceRow("How big?", "Starts a new garden", listOf("4 by 4", "5 by 5", "6 by 6", "7 by 7", "8 by 8", "9 by 9"), prefs.number("size", 2)) { prefs.set("size", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
                SwitchRow("Wrap around", "Pipes leaving one edge come back at the other", prefs.on("wrap", false)) { prefs.set("wrap", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            } else Text("Tap a tile to turn it. Hold a tile to pin it while you think. Water must reach every pipe, with no loose ends.", color = Look.InkSoft)
        }
    }
}

/** Taps against par, with the stars they keep. */
@Composable
private fun PipeFlowStrip(taps: Int, par: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val two = par + maxOf(3, par / 3); val stars = when { taps <= par -> 3; taps <= two -> 2; else -> 1 }
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$taps taps, par $par. $stars stars if you finish now." }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            val y = size.height / 2; val r = size.height * .2f
            pipeFlowFlower(Offset(r * 1.3f, y + r * .3f), r * 2.1f, 1f)
            with(ink) { word("$taps", Offset(r * 3.9f, y), size.height * .38f, Look.Ink, FontWeight.Black); word("taps · par $par", Offset(r * 3.9f + size.height * 1.7f, y), size.height * .24f, Look.InkSoft, FontWeight.Bold) }
            for (i in 0..2) pipeFlowStar(Offset(size.width - r * (1.1f + 2.3f * (2 - i)), y), r, i < stars)
        }
    }
}
private fun DrawScope.pipeFlowStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * kotlin.math.cos(a)).toFloat(); val y = c.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F)); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } } else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

// ==================== THE GARDEN ====================

private class PipeFlowGeo(val w: Float, val n: Int) {
    val u = w / (n + 2 * RIM); val o = Offset(u * RIM, u * RIM)
    fun centre(i: Int) = o + Offset((i % n + .5f) * u, (i / n + .5f) * u)
    fun cellAt(p: Offset): Int? { val x = kotlin.math.floor((p.x - o.x) / u).toInt(); val y = kotlin.math.floor((p.y - o.y) / u).toInt(); return if (x in 0 until n && y in 0 until n) y * n + x else null }
    companion object { const val RIM = .26f }
}

private val PipeFlowSparks = listOf(Color(0xFF8FD3FF), Color(0xFFFFD27A), Color(0xFFFF9EC2), Color(0xFFB8F0C8))

private object PipeFlowTone {
    val slate get() = if (Look.dark) Color(0xFF263A36) else Color(0xFF4F6E62)
    val slateLow get() = if (Look.dark) Color(0xFF18262A) else Color(0xFF3B574D)
    val stone get() = if (Look.dark) Color(0xFF34504A) else Color(0xFF6E8F80)
    val stoneHi get() = if (Look.dark) Color(0xFF41615A) else Color(0xFF86A797)
    val copper = listOf(Color(0xFFFFC9A0), Color(0xFFD9824E), Color(0xFF8E4A26))
    val water = listOf(Color(0xFFE6F7FF), Color(0xFF59B8F0), Color(0xFF2C7FCB))
    val brass = listOf(Color(0xFFFFE6A0), Color(0xFFE2B457), Color(0xFF9C6F22))
}

/** A mossy slate bed in a rounded stone rim; each tile a slightly raised flag with moss in the joints. Drawn once and kept. */
private fun DrawScope.pipeFlowBed(n: Int, wrap: Boolean) {
    val g = PipeFlowGeo(size.width, n); val u = g.u; val r = CornerRadius(u * .45f)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(u * .02f * i, u * .06f * i), size, r)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFB9A88C), Color(0xFF8C7A60), Color(0xFF6B5B45)), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    drawRoundRect(Color.White.copy(alpha = .25f), Offset(u * .03f, u * .03f), Size(size.width - u * .06f, size.height - u * .06f), r, style = Stroke(u * .04f))
    drawRoundRect(Brush.verticalGradient(listOf(PipeFlowTone.slateLow, PipeFlowTone.slate), g.o.y, g.o.y + n * u), g.o, Size(n * u, n * u), CornerRadius(u * .22f))
    val rnd = Random(29)
    for (i in 0 until n * n) {
        val p = g.o + Offset(i % n * u, i / n * u); val k = rnd.nextFloat() * .12f
        drawRoundRect(lerp(PipeFlowTone.stone, PipeFlowTone.slateLow, k), p + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .14f))
        drawRoundRect(Brush.linearGradient(listOf(PipeFlowTone.stoneHi.copy(alpha = .7f), Color.Transparent), p, p + Offset(u * .6f, u * .6f)), p + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .14f))
        repeat(2) { drawCircle(Color(0xFF7FB069).copy(alpha = .35f), u * (.03f + rnd.nextFloat() * .03f), p + Offset(if (rnd.nextBoolean()) u * .05f else u * .95f, u * (.15f + rnd.nextFloat() * .7f))) }
    }
    if (wrap) for (k in 0 until n) for (side in 0..3) {
        val c = when (side) { 0 -> g.o + Offset((k + .5f) * u, -u * .12f); 1 -> g.o + Offset(n * u + u * .12f, (k + .5f) * u); 2 -> g.o + Offset((k + .5f) * u, n * u + u * .12f); else -> g.o + Offset(-u * .12f, (k + .5f) * u) }
        drawCircle(PipeFlowTone.copper[2].copy(alpha = .8f), u * .05f, c); drawCircle(PipeFlowTone.copper[0].copy(alpha = .8f), u * .03f, c)
    }
    drawInnerShade(g.o, Size(n * u, n * u), u * .22f, u * .25f)
}

/** The arms of pipe [m] around the middle of a tile [u] wide: copper with a shine, joined by a brass collar. [water] fills them from 0 to 1. */
private fun DrawScope.pipeFlowPipe(c: Offset, u: Float, m: Int, water: Float, from: Int, alpha: Float = 1f) {
    val w = u * .30f; val ends = (0..3).filter { m and (1 shl it) != 0 }
    fun tip(d: Int, k: Float = .5f) = c + when (d) { 0 -> Offset(0f, -u * k); 1 -> Offset(u * k, 0f); 2 -> Offset(0f, u * k); else -> Offset(-u * k, 0f) }
    for (d in ends) drawLine(Color.Black.copy(alpha = .25f * alpha), c + Offset(u * .03f, u * .05f), tip(d) + Offset(u * .03f, u * .05f), w, StrokeCap.Butt)
    for (d in ends) {
        drawLine(PipeFlowTone.copper[2].copy(alpha = alpha), c, tip(d), w, StrokeCap.Butt)
        drawLine(PipeFlowTone.copper[1].copy(alpha = alpha), c, tip(d), w * .72f, StrokeCap.Butt)
        val shine = if (d == 0 || d == 2) Offset(-w * .16f, 0f) else Offset(0f, -w * .16f); drawLine(PipeFlowTone.copper[0].copy(alpha = .75f * alpha), c + shine, tip(d) + shine, w * .18f, StrokeCap.Butt)
        // A ring where the pipe meets the edge of the tile.
        val ring = tip(d, .44f); val across = if (d == 0 || d == 2) Offset(w * .62f, 0f) else Offset(0f, w * .62f); drawLine(PipeFlowTone.copper[2].copy(alpha = alpha), ring - across, ring + across, u * .06f, StrokeCap.Round)
    }
    if (water > 0f) {
        val ww = w * .42f
        for (d in ends) {
            val k = if (d == from) (water * 2f).coerceAtMost(1f) else ((water - .5f) * 2f).coerceIn(0f, 1f); if (k <= 0f) continue
            val a = if (d == from) tip(d) else c; val b = if (d == from) tip(d) + (c - tip(d)) * k else c + (tip(d) - c) * k
            drawLine(PipeFlowTone.water[2].copy(alpha = alpha), a, b, ww, StrokeCap.Round); drawLine(PipeFlowTone.water[1].copy(alpha = alpha), a, b, ww * .62f, StrokeCap.Round)
            drawLine(PipeFlowTone.water[0].copy(alpha = .8f * alpha), a, b, ww * .2f, StrokeCap.Round)
        }
    }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(PipeFlowTone.brass[0], PipeFlowTone.brass[1], PipeFlowTone.brass[2]), c - Offset(w * .2f, w * .2f), w * .8f), w * .62f, c, alpha = alpha)
    drawCircle(if (water > .45f) PipeFlowTone.water[1] else PipeFlowTone.copper[2], w * .3f, c, alpha = alpha)
}

/** A terracotta pot with a bud that opens into a flower as [k] goes from 0 to 1. */
private fun DrawScope.pipeFlowFlower(c: Offset, u: Float, k: Float, alpha: Float = 1f) {
    val pot = Path().apply { moveTo(c.x - u * .2f, c.y - u * .02f); lineTo(c.x + u * .2f, c.y - u * .02f); lineTo(c.x + u * .15f, c.y + u * .22f); lineTo(c.x - u * .15f, c.y + u * .22f); close() }
    drawOval(Color.Black.copy(alpha = .2f * alpha), Offset(c.x - u * .17f, c.y + u * .17f), Size(u * .34f, u * .1f))
    drawPath(pot, Brush.horizontalGradient(listOf(Color(0xFFE8916A), Color(0xFFC0603A), Color(0xFF8E3F22)), c.x - u * .2f, c.x + u * .2f), alpha = alpha)
    drawRoundRect(Color(0xFFD9764C).copy(alpha = alpha), Offset(c.x - u * .23f, c.y - u * .07f), Size(u * .46f, u * .09f), CornerRadius(u * .03f))
    val stem = c + Offset(0f, -u * .07f); val head = stem + Offset(0f, -u * (.12f + .06f * k))
    drawLine(Color(0xFF3F8F4A).copy(alpha = alpha), stem, head, u * .035f)
    drawOval(Color(0xFF5DB55E).copy(alpha = alpha), Offset(stem.x + u * .01f, stem.y - u * .1f), Size(u * .12f, u * .06f))
    if (k < .05f) { drawOval(Color(0xFF6E9E58).copy(alpha = alpha), Offset(head.x - u * .05f, head.y - u * .08f), Size(u * .1f, u * .13f)); return }
    val petal = lerp(Color(0xFFFFB3C9), Color(0xFFFF7FA8), .3f); val r = u * .15f * (.4f + .6f * k)
    for (p in 0 until 5) { val a = p * 72f * PI.toFloat() / 180f + k; drawCircle(petal.copy(alpha = alpha), r * .55f, head + Offset(kotlin.math.cos(a) * r * .65f, kotlin.math.sin(a) * r * .65f)) }
    drawCircle(Color(0xFFFFD45E).copy(alpha = alpha), r * .42f, head); drawCircle(Color.White.copy(alpha = .6f * alpha), r * .14f, head - Offset(r * .12f, r * .12f))
}

/** The brass tap the water comes from, with its wheel. */
private fun DrawScope.pipeFlowTap(c: Offset, u: Float) {
    drawCircle(Color.Black.copy(alpha = .25f), u * .27f, c + Offset(u * .03f, u * .05f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(PipeFlowTone.brass[0], PipeFlowTone.brass[1], PipeFlowTone.brass[2]), c - Offset(u * .08f, u * .08f), u * .3f), u * .26f, c)
    for (k in 0 until 4) { val a = k * PI.toFloat() / 2 + PI.toFloat() / 4; drawLine(PipeFlowTone.brass[2], c, c + Offset(kotlin.math.cos(a), kotlin.math.sin(a)) * (u * .2f), u * .05f, StrokeCap.Round) }
    drawCircle(PipeFlowTone.water[1], u * .1f, c); drawCircle(Color.White.copy(alpha = .7f), u * .035f, c - Offset(u * .03f, u * .03f))
}

private class PipeFlowView(val s: PipeFlowState, val turned: List<Animatable<Float, *>>, val wet: List<Animatable<Float, *>>, val hint: LogicHint?, val glow: () -> Float, val rise: () -> Float, val bloom: () -> Float, val cursor: Int)

@Composable
private fun PipeFlowBoard(v: PipeFlowView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.n, s.wrap) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { pipeFlowBed(s.n, s.wrap) } }) { } }
    Canvas(modifier) {
        val g = PipeFlowGeo(size.width, s.n); val u = g.u; val n = s.n; val rise = v.rise(); val bloom = v.bloom(); val h = v.hint
        val dist = PipeFlow.flow(s)
        if (h != null) { for (i in h.because) drawRoundRect(Color(0xFFB8F0C8).copy(alpha = .25f), g.o + Offset(i % n * u + u * .05f, i / n * u + u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .14f)); val i = h.at.first(); drawRoundRect(Color(0xFFFFE08A).copy(alpha = .4f + .5f * v.glow()), g.o + Offset(i % n * u + u * .03f, i / n * u + u * .03f), Size(u * .94f, u * .94f), CornerRadius(u * .16f), style = Stroke(u * .07f)) }
        val loose = if (v.wet.any { it.isRunning }) emptyList() else PipeFlow.loose(s).filter { dist[it.first] >= 0 }
        for (i in 0 until n * n) {
            val enter = smooth(rise, (i % n + i / n) * .025f, .45f + (i % n + i / n) * .025f); if (enter <= 0f) continue
            val c = g.centre(i) + Offset(0f, (1f - enter) * -u * .3f); val turn = v.turned[i].value; val settle = s.cells[i].toFloat()
            // The water comes in through the side that faces the tile it came from.
            val inSide = if (dist[i] > 0) (0..3).firstOrNull { d -> val e = PipeFlow.next(n, s.wrap, i, d); e >= 0 && dist[e] == dist[i] - 1 && PipeFlow.pipe(s, i) and (1 shl d) != 0 && PipeFlow.pipe(s, e) and (1 shl ((d + 2) % 4)) != 0 } ?: -1 else -1
            val local = if (inSide >= 0) ((inSide - s.cells[i]) % 4 + 4) % 4 else -1
            val moving = kotlin.math.abs(turn - kotlin.math.round(turn)) > .02f || pipeFlowM4(kotlin.math.round(turn).toInt()) != pipeFlowM4(settle.toInt())
            rotate(turn * 90f, c) { pipeFlowPipe(c, u, s.answer[i], if (moving) 0f else v.wet[i].value, local, enter) }
            if (s.answer[i].countOneBits() == 1 && i != s.source) pipeFlowFlower(c + Offset(0f, -u * .02f), u, if (moving) 0f else maxOf(v.wet[i].value, 0f) * (1f + .25f * sin(bloom * PI.toFloat())), enter)
            if (s.locks[i] != 0) { val p = g.o + Offset(i % n * u + u * .8f, i / n * u + u * .2f); drawCircle(Color.Black.copy(alpha = .3f), u * .08f, p + Offset(u * .01f, u * .02f)); drawCircle(Color(0xFFE8455A), u * .075f, p); drawCircle(Color.White.copy(alpha = .7f), u * .025f, p - Offset(u * .02f, u * .02f)) }
        }
        pipeFlowTap(g.centre(s.source), u)
        // Water spills from pipe ends that lead nowhere.
        for ((i, d) in loose) { val c = g.centre(i) + when (d) { 0 -> Offset(0f, -u * .47f); 1 -> Offset(u * .47f, 0f); 2 -> Offset(0f, u * .47f); else -> Offset(-u * .47f, 0f) }; drawCircle(PipeFlowTone.water[1].copy(alpha = .55f), u * .1f, c); drawCircle(PipeFlowTone.water[0].copy(alpha = .8f), u * .04f, c - Offset(u * .02f, u * .02f)) }
        if (v.cursor >= 0) { val c = g.centre(v.cursor); drawRoundRect(Color.White.copy(alpha = .85f), c - Offset(u * .47f, u * .47f), Size(u * .94f, u * .94f), CornerRadius(u * .16f), style = Stroke(u * .05f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small garden of [n] by [n]: [pipes] are the pipe ends of each tile as they lie, [water] which ones are wet. */
private fun DrawScope.pipeFlowMini(n: Int, pipes: List<Int>, source: Int, water: (Int) -> Float, w: Float, o: Offset, turn: Map<Int, Float> = emptyMap(), finger: Int = -1, pressed: Boolean = false) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w, w); pipeFlowBed(n, false); drawContext.size = old
    val g = PipeFlowGeo(w, n)
    for (i in pipes.indices) { val c = g.centre(i); rotate((turn[i] ?: 0f) * 90f, c) { pipeFlowPipe(c, g.u, pipes[i], water(i), -1) }; if (pipes[i].countOneBits() == 1 && i != source) pipeFlowFlower(c, g.u, water(i)) }
    pipeFlowTap(g.centre(source), g.u)
    if (finger >= 0) drawFinger(g.centre(finger) + Offset(g.u * .1f, g.u * .25f), g.u * 1.0f, 1f, pressed)
}
private fun DrawScope.pipeFlowBox(): Pair<Float, Offset> { val w = minOf(size.width * .62f, size.height * .68f); return w to Offset((size.width - w) / 2, size.height * .04f + (size.height * .70f - w) / 2) }
private fun DrawScope.pipeFlowCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .3f, size.height * .06f), Size(size.width * .6f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }
// A 3 by 3 garden: the tap in the middle, pipes to every tile, flowers at the four dead ends.
private val PipeFlowSmall = listOf(2, 14, 8, 6, 11, 12, 3, 8, 1)
private val PipeFlowDepth = listOf(2, 1, 2, 1, 0, 1, 2, 3, 2)

internal val PipeFlowCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = minOf(size.width, size.height) * .84f
    pipeFlowMini(3, PipeFlowSmall.mapIndexed { i, p -> if (i == 7) PipeFlow.turn(p, 1) else p }, 4, { if (it == 7) 0f else 1f }, w, Offset((size.width - w) / 2, (size.height - w) / 2))
}

internal val PipeFlowGuide = listOf(
    GuidePage("Turn the pipes", "Tap a tile to turn it a quarter. Water flows from the brass tap.", 4f) { t, m ->
        val (w, o) = pipeFlowBox(); val k = smooth(t, .6f, 1.1f); val wetAll = smooth(t, 1.3f, 2.4f)
        pipeFlowMini(3, PipeFlowSmall.mapIndexed { i, p -> if (i == 5) PipeFlow.turn(p, 3) else p }, 4, { i -> if (i == 5 || i == 8) wetAll else 1f }, w, o, turn = mapOf(5 to k), finger = 5, pressed = t in .4f..1.1f)
        pipeFlowCaption(PuzzleInk(m), if (wetAll > .5f) "the water flows on" else "tap to turn")
    },
    GuidePage("Water every tile", "Every pipe must be joined to the tap. Flowers bloom when water reaches them.", 3.6f) { t, m ->
        val (w, o) = pipeFlowBox(); val f = smooth(t, .3f, 2.6f) * 4f
        pipeFlowMini(3, PipeFlowSmall, 4, { i -> (f - PipeFlowDepth[i]).coerceIn(0f, 1f) }, w, o); pipeFlowCaption(PuzzleInk(m), "every flower blooms")
    },
    GuidePage("No loose ends", "No pipe may point at nothing or off the board. Hold a tile to pin it.", 4f) { t, m ->
        val (w, o) = pipeFlowBox(); val pipes = PipeFlowSmall.mapIndexed { i, p -> if (i == 7) PipeFlow.turn(p, 1) else p }; val k = smooth(t, 1.8f, 2.3f)
        pipeFlowMini(3, pipes, 4, { i -> if (i == 7) k else 1f }, w, o, turn = mapOf(7 to 3f * k), finger = if (t > 1.5f) 7 else -1, pressed = t in 1.6f..2.3f)
        pipeFlowCaption(PuzzleInk(m), if (k > .5f) "now it fits" else "this one points away")
    },
    GuidePage("Fewest taps", "Finish within the par for three stars. A hint turns one tile and says why.", 3.6f) { t, m ->
        val (w, o) = pipeFlowBox(); pipeFlowMini(3, PipeFlowSmall, 4, { 1f }, w, o)
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) pipeFlowStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
