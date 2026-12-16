package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.isSecondaryPressed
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
import com.topgames.core.games.TentsTrees
import com.topgames.core.games.TentsTreesState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Tents & Trees: a meadow campsite with wooden signs along the edges. Pitch a tent beside every tree; at night the tents glow.

@Composable
internal fun TentsTreesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<TentsTreesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.w * it.h && it.trees.size == it.w * it.h }
        PreparePuzzle(session, saved, {
            if (endless) TentsTrees.new(level, Random.nextInt(1, Int.MAX_VALUE), true, tentsTreesSize(prefs)) else if (state.dailyModeActive) TentsTrees.new(level, currentEpochDay().toInt() * 43 + 167, size = 8) else TentsTrees.new(level, levelSeed(level, 167))
        }) { TentsTreesTable(game, state, store, prefs, endless, it) }
    }
}
private fun tentsTreesSize(prefs: PuzzlePrefs) = listOf(5, 7, 8, 10, 12)[prefs.number("size", 1).coerceIn(0, 4)]

@Composable
private fun TentsTreesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: TentsTreesState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<TentsTreesState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val auto = prefs.on("auto", false); val showClash = prefs.on("clash", true)
    var grassing by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var under by remember(session) { mutableStateOf<Int?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardPx by remember(session) { mutableStateOf(1f) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val pitch = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    val breeze by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing)))
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = tentsTreesSize(prefs); ahead.prepare(z) { TentsTrees.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val clash = remember(now.cells, showClash) { if (showClash) TentsTrees.clashes(now) else emptySet() }
    val ruled = remember(now.cells, auto) { if (auto) TentsTrees.ruled(now) else emptySet() }
    val pairs = remember(now.cells) { TentsTrees.housed(now) }; val counts = remember(now.cells) { TentsTrees.counts(now) }
    val treeCount = remember(now.trees) { now.trees.sum() }

    suspend fun next(done: Int, points: Int) {
        val z = tentsTreesSize(prefs); val f = ahead.take(z) { TentsTrees.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); hint = null; cursor = null; fresh = emptySet(); finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun spot(i: Int): Offset { val pad = boardPx * TentsTreesMeadow.PAD; val u = (boardPx - 2 * pad) / (now.w + 1); return Offset(pad + (i % now.w + 1.5f) * u, pad + (i / now.w + 1.5f) * u) }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null; cursor = null
        scope.launch {
            delay(300); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(150) } }
            launch { wave.run(from, now.w, step = .06f) }
            launch { for (i in now.answer.indices.filter { now.answer[it] == 1 }.shuffled()) { sparks.burst(spot(i), TentsTreesMeadow.sparks.random(), boardPx / (now.w + 1), 7, .7f); delay(80) } }
            delay(1500)
            if (endless) { val points = now.points + TentsTrees.score(now); store.updateVaultBestScore(game, points); cheer = listOf("Happy campers!", "Every tree has a tent!", "Camp is set!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, TentsTrees.score(now), "Level ${now.level} done!", TentsTrees.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (TentsTrees.won(now)) { delay(700); finish(0) } }

    fun after(before: TentsTreesState, at: Int) {
        hint = null
        if (TentsTrees.won(now)) { finish(at); return }
        val bad = TentsTrees.clashes(now) - TentsTrees.clashes(before)
        if (bad.isNotEmpty() && showClash) scope.launch { delay(80); store.playClip("sugar_no.wav", gain = .35f); shake.snapTo(1f); shake.animateTo(0f, tween(520)) }
        else { val c = TentsTrees.counts(now); val b = TentsTrees.counts(before); val camp = TentsTrees.camp(now)
            if (c.indices.any { c[it] == camp.want[it] && b[it] != camp.want[it] && c[it] > 0 }) scope.launch { delay(90); store.playClip("glass_clink_chime.wav", 5, .35f) } }
    }
    /** What a touch does: [grass] marks grass, else pitches a tent; the same again clears it. [force] paints that value. */
    fun act(i: Int, grass: Boolean, force: Int? = null) {
        if (finished || now.trees[i] == 1) return
        val w = force ?: (if (grass) TentsTrees.GRASS else TentsTrees.TENT).let { if (now.cells[i] == it) TentsTrees.OPEN else it }
        if (now.cells[i] == w) return
        val before = now; now = TentsTrees.set(now, mapOf(i to w)); if (now === before) return
        fresh = setOf(i); scope.launch { pitch.snapTo(0f); pitch.animateTo(1f, tween(420)) }
        when (w) { TentsTrees.TENT -> { store.playClip("wood_piece_place_heavy.wav", Random.nextInt(-1, 2), .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; TentsTrees.GRASS -> store.playClip("sand_brush_soft.wav", 5, .4f); else -> store.playClip("eraser_swish.wav", gain = .4f) }
        after(before, i)
    }
    fun askHint() { if (finished) return; val h = TentsTrees.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now; now = TentsTrees.follow(now, h); fresh = h.at; scope.launch { pitch.snapTo(0f); pitch.animateTo(1f, tween(420)) }
        store.playClip(if (h.wrong) "eraser_swish.wav" else if (h.put == TentsTrees.TENT) "wood_piece_place_heavy.wav" else "sand_brush_soft.wav", gain = .5f); after(before, h.at.first()) }
    fun change(to: TentsTreesState) { if (finished || to == now) return; val before = now; now = to; fresh = emptySet(); store.playClip("eraser_swish.wav", gain = .45f); after(before, 0) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0; val w = now.w
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / w + go.second).coerceIn(0, now.h - 1) * w + (c % w + go.first).coerceIn(0, w - 1); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { act(c, grassing); true }
            k == Key.T && cursor != null -> { act(c, false); true }
            (k == Key.G || k == Key.X || k == Key.Period) && cursor != null -> { act(c, true); true }
            k == Key.Z || k == Key.U -> { change(TentsTrees.undo(now)); true }
            k == Key.Y -> { change(TentsTrees.redo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || cursor != null) -> { hint = null; cursor = null; true }
            else -> false
        }
    }) { low ->
        val w = now.w; val h = now.h
        GameTable(
            ratio = { _ -> tentsTreesRatio(w, h) }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's camp" else "Level ${now.level}  ·  ${TentsTrees.Grades[now.grade]}") + "  ·  $w by $h",
                    if (finished) "Solved!" else if (clash.isNotEmpty()) "A rule is broken" else "${pairs.size} of $treeCount trees have a tent", pairs.size / treeCount.coerceAtLeast(1).toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Fix it" else if (hint?.put == TentsTrees.TENT) "Pitch tent" else "Mark grass", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(grassing, "Tent", "Grass", if (low) 48.dp else 56.dp, { grassing = it; store.playTap() }) { right -> val c = center; val r = size.minDimension * .40f
                            if (right) tentsTreesDrawTuft(c, r * 1.3f, 1f) else tentsTreesDrawTent(c, r * 1.9f, 1f, 1f, false, false) }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(TentsTrees.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(TentsTrees.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.cells.any { it != 0 }) { change(TentsTrees.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val actNow by rememberUpdatedState { i: Int, other: Boolean, force: Int? -> cursor = null; act(i, grassing != other, force) }; val nowNow by rememberUpdatedState(now)
            TentsTreesBoard(TentsTreesView(now, clash, ruled, pairs, counts, under, cursor, hint, fresh, { pitch.value }, { shake.value }, { glow.value }, { rise.value }, { breeze }, wave),
                Modifier.fillMaxSize().onSizeChanged { boardPx = it.width.toFloat() }.semantics { contentDescription = "Tents and Trees board, $w by $h squares. ${pairs.size} of $treeCount trees have a tent." }.pointerInput(session, w, h) {
                    fun cell(p: Offset): Int? { val pad = size.width * TentsTreesMeadow.PAD; val u = (size.width - 2 * pad) / (w + 1); val x = ((p.x - pad) / u - 1).toInt(); val y = ((p.y - pad) / u - 1).toInt()
                        return if (p.x < pad + u || p.y < pad + u) null else y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1) }
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val start = cell(down.position) ?: return@awaitEachGesture; under = start; val second = currentEvent.buttons.isSecondaryPressed
                        var held = second; var painting: Int? = null; val seen = mutableSetOf(start); val until = down.uptimeMillis + 380L; var clock = down.uptimeMillis
                        if (second) { under = null; actNow(start, true, null) }
                        while (true) {
                            val e = if (held || painting != null) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { held = true; under = null; actNow(start, true, null); continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break
                            val i = cell(e.changes.first().position) ?: continue
                            // Sliding marks grass (or clears it) over every square it passes; tents are pitched one at a time.
                            if (i != start && painting == null && !held) { val g = if (nowNow.cells[start] == TentsTrees.GRASS) TentsTrees.OPEN else TentsTrees.GRASS; painting = g; under = null; actNow(start, false, g) }
                            if (painting != null && seen.add(i) && nowNow.cells[i] != TentsTrees.TENT) actNow(i, false, painting)
                        }
                        under = null; if (painting == null && !held) actNow(start, false, null)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Fade squares with no chance", "Squares that can't hold a tent fade: beside a tent, beside no tree, or in a full line.", auto) { prefs.set("auto", it) }
            SwitchRow("Show broken rules", "Touching tents, tents with no tree, and lines with too many turn red.", showClash) { prefs.set("clash", it) }
            if (endless) ChoiceRow("How big?", "Starts a new camp", listOf("5 by 5", "7 by 7", "8 by 8", "10 by 10", "12 by 12"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
        }
    }
}

/** Width over height of the whole meadow, signs and frame included. */
private fun tentsTreesRatio(w: Int, h: Int) = (w + 1) / ((h + 1) * (1 - 2 * TentsTreesMeadow.PAD) + 2 * TentsTreesMeadow.PAD * (w + 1))

// ==================== MEADOW, TREES AND TENTS ====================

private object TentsTreesMeadow {
    const val PAD = .035f
    val sparks = listOf(Color(0xFFFFE6A0), Color(0xFFB6F0A8), Color(0xFFFFFFFF), Color(0xFFFFB870))
    val grass get() = if (Look.dark) Color(0xFF244A33) else Color(0xFF8FCB6E)
    val grassLow get() = if (Look.dark) Color(0xFF1A3826) else Color(0xFF76B55A)
    val edge get() = if (Look.dark) Color(0xFF3B2A1E) else Color(0xFF8A6440)
    val edgeLow get() = if (Look.dark) Color(0xFF241910) else Color(0xFF5E4128)
    val sign = Color(0xFFE9C893)
    val signLow = Color(0xFFC79A5E)
    val ink = Color(0xFF4A3220)
    val leaf = Color(0xFF2F8A48)
    val leafLow = Color(0xFF1F6236)
    val trunk = Color(0xFF7A4E2A)
    val canvas = Color(0xFFF28A3C)
    val canvasLow = Color(0xFFC9652A)
    val ok = Color(0xFF2E9A5A)
    val wrong = Color(0xFFE2385A)
}

private class TentsTreesView(val s: TentsTreesState, val clash: Set<Int>, val ruled: Set<Int>, val pairs: Map<Int, Int>, val counts: List<Int>, val under: Int?, val cursor: Int?, val hint: LogicHint?, val fresh: Set<Int>, val pitch: () -> Float, val shake: () -> Float, val glow: () -> Float, val rise: () -> Float, val breeze: () -> Float, val wave: BoardWave)

/** A round tree seen from above, with a little trunk and a shadow. [sway] moves the crown with the breeze. */
private fun DrawScope.tentsTreesDrawTree(c: Offset, u: Float, alpha: Float, sway: Float, happy: Boolean) {
    drawOval(Color.Black.copy(alpha = .18f * alpha), c + Offset(-u * .3f, u * .18f), Size(u * .66f, u * .22f))
    drawLine(TentsTreesMeadow.trunk, c + Offset(0f, u * .26f), c + Offset(0f, u * .02f), u * .1f, StrokeCap.Round, alpha = alpha)
    val top = c + Offset(sway * u * .03f, -u * .08f)
    for ((o, r) in listOf(Offset(-u * .13f, u * .02f) to .2f, Offset(u * .13f, u * .03f) to .19f, Offset(0f, -u * .1f) to .23f)) drawCircle(TentsTreesMeadow.leafLow, u * r, top + o, alpha = alpha)
    for ((o, r) in listOf(Offset(-u * .12f, -u * .01f) to .16f, Offset(u * .11f, 0f) to .15f, Offset(-u * .02f, -u * .13f) to .18f)) drawCircle(TentsTreesMeadow.leaf, u * r, top + o, alpha = alpha)
    drawCircle(Color.White.copy(alpha = .25f * alpha), u * .06f, top + Offset(-u * .08f, -u * .17f))
    if (happy) for (k in 0..2) drawCircle(Color(0xFFFF6F6F), u * .035f, top + listOf(Offset(-u * .1f, -u * .05f), Offset(u * .09f, -u * .02f), Offset(0f, -u * .2f))[k], alpha = alpha)
}

/** A small ridge tent of width [size]; [k] 0..1 is how far it is pitched. At night it glows from inside. */
private fun DrawScope.tentsTreesDrawTent(c: Offset, size: Float, alpha: Float, k: Float, bad: Boolean, night: Boolean) {
    val hw = size * .42f; val ht = size * .62f * (.3f + .7f * k); val base = c + Offset(0f, size * .3f)
    if (night) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFD27A).copy(alpha = .45f * alpha), Color.Transparent), base - Offset(0f, ht * .4f), size * .75f), size * .75f, base - Offset(0f, ht * .4f))
    drawOval(Color.Black.copy(alpha = .2f * alpha), base + Offset(-hw * 1.05f, -size * .05f), Size(hw * 2.1f, size * .14f))
    val body = Path().apply { moveTo(base.x - hw, base.y); lineTo(base.x, base.y - ht); lineTo(base.x + hw, base.y); close() }
    val col = if (bad) TentsTreesMeadow.wrong else TentsTreesMeadow.canvas; val low = if (bad) Color(0xFFA3203C) else TentsTreesMeadow.canvasLow
    drawPath(body, Brush.horizontalGradient(listOf(lerp(col, Color.White, .2f), col, low), base.x - hw, base.x + hw), alpha = alpha)
    val door = Path().apply { moveTo(base.x - hw * .32f, base.y); lineTo(base.x, base.y - ht * .62f); lineTo(base.x + hw * .32f, base.y); close() }
    drawPath(door, if (night) Color(0xFFFFE3A0) else Color(0xFF5A2E18), alpha = alpha)
    drawLine(low, Offset(base.x, base.y - ht), Offset(base.x, base.y - ht - size * .08f), size * .035f, StrokeCap.Round, alpha = alpha)
    drawPath(body, Color(0xFF5A2E18).copy(alpha = .5f * alpha), style = Stroke(size * .03f))
}

/** A tuft of grass: what a square the player marked as having no tent shows. */
private fun DrawScope.tentsTreesDrawTuft(c: Offset, s: Float, alpha: Float) {
    val col = if (Look.dark) Color(0xFF7FC48A) else Color(0xFF3F8A3A)
    for (k in -1..1) drawLine(col, c + Offset(k * s * .12f, s * .14f), c + Offset(k * s * .2f, -s * .14f - (if (k == 0) s * .06f else 0f)), s * .07f, StrokeCap.Round, alpha = alpha)
}

/** The wooden frame and the grass with mown stripes, drawn once per size. */
private fun DrawScope.tentsTreesDrawGround(w: Int, h: Int, radius: Float) {
    val r = CornerRadius(radius); val pad = size.width * TentsTreesMeadow.PAD; val u = (size.width - 2 * pad) / (w + 1)
    for (k in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(0f, pad * .25f * k), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(TentsTreesMeadow.edge, Color.White, .18f), TentsTreesMeadow.edge, TentsTreesMeadow.edgeLow), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    val o = Offset(pad + u, pad + u); val area = Size(w * u, h * u)
    drawRoundRect(TentsTreesMeadow.grass, o, area, CornerRadius(u * .2f))
    for (x in 0 until w) if (x % 2 == 1) drawRect(TentsTreesMeadow.grassLow, o + Offset(x * u, 0f), Size(u, h * u))
    for (x in 1 until w) drawLine(Color.Black.copy(alpha = .08f), o + Offset(x * u, 0f), o + Offset(x * u, h * u), u * .015f)
    for (y in 1 until h) drawLine(Color.Black.copy(alpha = .08f), o + Offset(0f, y * u), o + Offset(w * u, y * u), u * .015f)
    drawInnerShade(o, area, u * .2f, u * .15f)
}

@Composable
private fun TentsTreesBoard(v: TentsTreesView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark, s.w, s.h) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { tentsTreesDrawGround(s.w, s.h, size.width * .04f) } }) { } }
    Canvas(modifier) {
        val w = s.w; val h = s.h; val pad = size.width * TentsTreesMeadow.PAD; val u = (size.width - 2 * pad) / (w + 1); val up = v.rise(); val hh = v.hint; val sh = v.shake(); val k = v.pitch(); val br = v.breeze()
        fun mid(i: Int) = Offset(pad + (i % w + 1.5f) * u, pad + (i / w + 1.5f) * u)
        fun shown(i: Int): Float { val far = (i % w + i / w) / (w + h).toFloat(); return (up * 1.6f - far * .6f).coerceIn(0f, 1f) }
        val camp = TentsTrees.camp(s)
        // Signs along the top and the left with the tents each line wants.
        for (l in camp.lines.indices) { val isRow = l < h; val idx = if (isRow) l else l - h
            val c = if (isRow) Offset(pad + u * .5f, pad + (idx + 1.5f) * u) else Offset(pad + (idx + 1.5f) * u, pad + u * .5f)
            val got = v.counts[l]; val want = camp.want[l]; val col = when { got > want -> TentsTreesMeadow.wrong; got == want && want > 0 -> TentsTreesMeadow.ok; else -> TentsTreesMeadow.ink }
            drawRoundRect(TentsTreesMeadow.signLow, c - Offset(u * .36f, u * .3f) + Offset(0f, u * .04f), Size(u * .72f, u * .6f), CornerRadius(u * .12f), alpha = up)
            drawRoundRect(if (got == want && want > 0) Color(0xFFDDEFCB) else TentsTreesMeadow.sign, c - Offset(u * .36f, u * .3f), Size(u * .72f, u * .6f), CornerRadius(u * .12f), alpha = up)
            with(ink) { word("$want", c, u * .4f, col, FontWeight.Black, up) } }
        // Ropes from each tree to its own tent.
        for ((tree, tent) in v.pairs) { val a = minOf(shown(tree), shown(tent)); drawLine(Color(0xFFEFD9A8), mid(tree), mid(tent), u * .05f, StrokeCap.Round, alpha = .7f * a) }
        val night = Look.dark
        for (i in s.cells.indices) {
            val a = shown(i); if (a <= 0f) continue
            val c = mid(i) - Offset(0f, v.wave.lift(i) * u * .2f); val g = if (i in v.fresh) k else 1f; val jig = if (i in v.clash && sh > 0f) sin(sh * 24f) * sh * u * .05f else 0f
            if (s.trees[i] == 1) translate(jig, 0f) { tentsTreesDrawTree(c, u, a, sin((br + i * .13f) * 2 * PI.toFloat()), i in v.pairs.keys && v.wave.lift(i) > 0f)
                if (i in v.clash) drawCircle(TentsTreesMeadow.wrong, u * .42f, mid(i), style = Stroke(u * .05f), alpha = a) }
            else when (s.cells[i]) {
                TentsTrees.TENT -> translate(jig, 0f) { tentsTreesDrawTent(c, u * .8f, a, g, i in v.clash, night) }
                TentsTrees.GRASS -> tentsTreesDrawTuft(c, u * .5f * (.5f + .5f * g), a * .9f)
                else -> if (i in v.ruled) drawCircle(Color.White, u * .05f, c, alpha = a * .35f)
            }
        }
        if (hh != null) { val gl = v.glow()
            for (i in hh.because) drawRoundRect(Color.White, mid(i) - Offset(u * .42f, u * .42f), Size(u * .84f, u * .84f), CornerRadius(u * .18f), style = Stroke(u * .045f), alpha = .3f + .3f * gl)
            for (i in hh.at) { val col = if (hh.wrong) TentsTreesMeadow.wrong else if (hh.put == TentsTrees.TENT) Color(0xFFFFB347) else Color(0xFFE8FFD8)
                drawRoundRect(col, mid(i) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .2f), style = Stroke(u * .08f), alpha = .5f + .5f * gl)
                if (!hh.wrong && hh.put == TentsTrees.TENT) tentsTreesDrawTent(mid(i), u * .7f, .3f * gl, 1f, false, false) }
        }
        v.under?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .18f), alpha = .3f) }
        v.cursor?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .09f)); drawRoundRect(TentsTreesMeadow.ink, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .03f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A 5 by 5 camp: trees and the tents that go with them. */
private val TentsTreesSampleTrees = listOf(0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0)
private val TentsTreesSampleTents = listOf(0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0, 0, 1, 0, 0)

/** A small camp. [cell] gives 0 open, 1 grass, 2 tent. [lit] squares are lit up. */
private fun DrawScope.tentsTreesMini(ink: PuzzleInk, cell: (Int) -> Int, u: Float, o: Offset, bad: Set<Int> = emptySet(), lit: Set<Int> = emptySet(), pairs: Map<Int, Int> = emptyMap(), extra: DrawScope.(mid: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val n = 5; val full = (n + 1) * u / (1 - 2 * TentsTreesMeadow.PAD); val pad = full * TentsTreesMeadow.PAD
    val old = drawContext.size; drawContext.size = Size(full, full); tentsTreesDrawGround(n, n, full * .04f); drawContext.size = old
    fun mid(i: Int) = Offset(pad + (i % n + 1.5f) * u, pad + (i / n + 1.5f) * u)
    for (l in 0 until 2 * n) { val isRow = l < n; val idx = l % n; val c = if (isRow) Offset(pad + u * .5f, pad + (idx + 1.5f) * u) else Offset(pad + (idx + 1.5f) * u, pad + u * .5f)
        val want = (0 until n).count { j -> TentsTreesSampleTents[if (isRow) idx * n + j else j * n + idx] == 1 }
        drawRoundRect(TentsTreesMeadow.sign, c - Offset(u * .36f, u * .3f), Size(u * .72f, u * .6f), CornerRadius(u * .12f)); with(ink) { word("$want", c, u * .4f, TentsTreesMeadow.ink, FontWeight.Black) } }
    for (i in lit) drawRoundRect(Color.White.copy(alpha = .35f), mid(i) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .15f))
    for ((t, p) in pairs) drawLine(Color(0xFFEFD9A8), mid(t), mid(p), u * .05f, StrokeCap.Round, alpha = .7f)
    for (i in 0 until n * n) { val c = mid(i)
        if (TentsTreesSampleTrees[i] == 1) tentsTreesDrawTree(c, u, 1f, 0f, false)
        else when (cell(i)) { 2 -> tentsTreesDrawTent(c, u * .8f, 1f, 1f, i in bad, Look.dark); 1 -> tentsTreesDrawTuft(c, u * .5f, .9f) } }
    extra(::mid)
}
private fun DrawScope.tentsTreesBox(): Pair<Float, Offset> { val u = minOf(size.width * .62f, size.height * .58f) / 6f * (1 - 2 * TentsTreesMeadow.PAD); val full = 6 * u / (1 - 2 * TentsTreesMeadow.PAD); return u to Offset((size.width - full) / 2, size.height * .06f + (size.height * .64f - full) / 2) }
private fun DrawScope.tentsTreesCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .065f), Size(size.width * .68f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .056f, Look.Ink, FontWeight.Black) } }
private val TentsTreesSamplePairs = mapOf(1 to 2, 9 to 14, 10 to 15, 17 to 22)

internal val TentsTreesCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width, size.height) * .82f / 6f * (1 - 2 * TentsTreesMeadow.PAD); val full = 6 * u / (1 - 2 * TentsTreesMeadow.PAD)
    tentsTreesMini(PuzzleInk(m), { if (TentsTreesSampleTents[it] == 1) 2 else 0 }, u, Offset((size.width - full) / 2, (size.height - full) / 2), pairs = TentsTreesSamplePairs)
}

internal val TentsTreesGuide = listOf(
    GuidePage("A tent for every tree", "Each tree gets its own tent on a square just beside it, above, below, left or right.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = tentsTreesBox(); val shown = TentsTreesSamplePairs.entries.toList().take((smooth(t, .3f, 2.6f) * 4).toInt())
        tentsTreesMini(ink, { if (shown.any { e -> e.value == it }) 2 else 0 }, u, o, pairs = shown.associate { it.key to it.value })
        tentsTreesCaption(ink, if (shown.size == 4) "every tree has one" else "one tent each")
    },
    GuidePage("Tents never touch", "Two tents may never touch, not even at a corner.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = tentsTreesBox(); val wrong = t in 1f..2.3f
        tentsTreesMini(ink, { if (it == 14 || (if (wrong) it == 8 else it == 2)) 2 else if (!wrong && t > 2.3f && it in listOf(8, 13, 18, 19)) 1 else 0 }, u, o, bad = if (wrong) setOf(8, 14) else emptySet())
        tentsTreesCaption(ink, if (wrong) "touching: no" else "keep them apart")
    },
    GuidePage("Count the signs", "The signs say how many tents stand in each row and column.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = tentsTreesBox(); val row = (t / .72f).toInt().coerceIn(0, 4)
        tentsTreesMini(ink, { if (TentsTreesSampleTents[it] == 1) 2 else 0 }, u, o, lit = (0 until 5).map { row * 5 + it }.toSet(), pairs = TentsTreesSamplePairs)
        tentsTreesCaption(ink, "row ${row + 1}: ${(0 until 5).count { TentsTreesSampleTents[row * 5 + it] == 1 }} tent${if ((0 until 5).count { TentsTreesSampleTents[row * 5 + it] == 1 } == 1) "" else "s"}")
    },
    GuidePage("Tap, hold or slide", "Tap to pitch a tent. Hold, or switch to Grass, to mark a square with no tent. Slide for many.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = tentsTreesBox(); val tapped = t > .9f; val held = t > 2.1f; val slid = smooth(t, 2.5f, 3.3f)
        tentsTreesMini(ink, { if (tapped && it == 2) 2 else if (held && it == 0) 1 else if (slid > 0f && it in listOf(20, 21, 23).take((slid * 3).toInt() + 1)) 1 else 0 }, u, o) { mid ->
            val a = when { t < 1.5f -> mid(2); t < 2.4f -> mid(0); else -> mid(20) + (mid(23) - mid(20)) * slid }; drawFinger(a + Offset(u * .12f, u * .25f), u * 1.1f, 1f, pressed = t in .7f..1.1f || t in 1.7f..2.3f || t in 2.5f..3.4f)
        }
        tentsTreesCaption(ink, if (slid > 0f) "slide: grass" else if (held) "hold: grass" else "tap: tent")
    }
)
