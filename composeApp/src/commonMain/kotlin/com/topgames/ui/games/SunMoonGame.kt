package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.topgames.core.games.SunMoon
import com.topgames.core.games.SunMoonState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Sun & Moon: an observatory board. Half suns and half moons in every row and column, never three alike in a line.

@Composable
internal fun SunMoonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SunMoonState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.answer.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) SunMoon.new(level, Random.nextInt(1, Int.MAX_VALUE), true, sunMoonSunSize(prefs)) else if (state.dailyModeActive) SunMoon.new(level, currentEpochDay().toInt() * 31 + 47, size = 8) else SunMoon.new(level, levelSeed(level, 47))
        }) { SunMoonSkyTable(game, state, store, prefs, endless, it) }
    }
}
private fun sunMoonSunSize(prefs: PuzzlePrefs) = 6 + 2 * prefs.number("size", 1)

@Composable
private fun SunMoonSkyTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: SunMoonState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<SunMoonState>(scope) }
    var now by remember(session) { mutableStateOf(first) }; val n = now.n
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val showBreaks = prefs.on("breaks", true); val moonFirst = prefs.number("order", 0) == 1
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardSize by remember(session) { mutableStateOf(0f) }
    var fresh by remember(session) { mutableStateOf(-1) }; val pop = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shine = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    var lit by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val litFade = remember(session) { Animatable(1f) }
    val spin = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = sunMoonSunSize(prefs); ahead.prepare(z) { SunMoon.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val breaks = remember(now.cells, showBreaks) { if (showBreaks) SunMoon.breaks(now) else emptySet() }

    suspend fun next(done: Int, points: Int) {
        val z = sunMoonSunSize(prefs); val f = ahead.take(z) { SunMoon.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(280)); now = f.copy(done = done, points = points); shine.snapTo(0f); hint = null; cursor = null; fresh = -1; lit = emptySet(); finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun mid(i: Int): Offset { val u = boardSize / n; return Offset((i % n + .5f) * u, (i / n + .5f) * u) }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null; cursor = null
        scope.launch {
            delay(300); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("glass_clink_chime.wav", listOf(0, 4, 7, 12, 16, 19)[k], .6f); delay(150) } }; launch { wave.run(from, n, step = .5f / n) }
            launch { spin.snapTo(0f); spin.animateTo(1f, tween(1600)) }
            launch { repeat(10) { val i = now.cells.indices.random(); sparks.burst(mid(i), if (now.cells[i] == SunMoon.SUN) Color(0xFFFFD54F) else Color(0xFFCFE0FF), boardSize / n, 8, .8f); delay(90) } }
            shine.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) { val points = now.points + SunMoon.score(now); store.updateVaultBestScore(game, points); cheer = listOf("Balanced!", "SunMoonSky in order!", "Well done!", "Day and night!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(250); kept = false; store.recordVaultWin(game, SunMoon.score(now), "Level ${now.level} done!", SunMoon.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (SunMoon.won(now)) { delay(700); finish(0) } }

    fun after(before: SunMoonState, i: Int) {
        val v = now.cells[i]; fresh = i; hint = null
        if (v != 0) scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 420f)) }
        val bad = showBreaks && i in SunMoon.breaks(now) && i !in SunMoon.breaks(before)
        when { v == 0 -> store.playClip("bubble_pop_soft.wav", -3, .4f); bad -> store.playClip("sugar_no.wav", gain = .45f); v == SunMoon.SUN -> store.playClip("glass_clink_chime.wav", 7, .38f); else -> store.playClip("glass_clink_chime.wav", 0, .32f) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (SunMoon.won(now)) { finish(i); return }
        val made = SunMoon.goodLines(now) - SunMoon.goodLines(before)
        if (made.isNotEmpty()) { lit = made.flatMap { SunMoon.line(n, it).toList() }.toSet(); scope.launch { litFade.snapTo(0f); litFade.animateTo(1f, tween(900)) }; store.playClip("marimba_win_note.wav", SunMoon.goodLines(now).size % 12, .5f) }
    }
    /** Empty, then the first choice, then the other, then empty. */
    fun turn(v: Int) = if (!moonFirst) (v + 1) % 3 else when (v) { 0 -> SunMoon.MOON; SunMoon.MOON -> SunMoon.SUN; else -> 0 }
    fun tapAt(i: Int): Int? { if (finished || now.given[i]) { if (!finished) store.playClip("wood_piece_lift.wav", gain = .25f); return null }; val before = now; now = SunMoon.set(now, i, turn(now.cells[i])); after(before, i); return now.cells[i] }
    fun paint(i: Int, v: Int) { if (finished || now.given[i] || now.cells[i] == v) return; val before = now; now = SunMoon.set(now, i, v); after(before, i) }
    fun write(v: Int) { val i = cursor ?: return; paint(i, v) }
    fun askHint() { if (finished) return; val h = SunMoon.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now; now = SunMoon.follow(now, h); if (h.wrong) store.playClip("eraser_swish.wav", gain = .5f) else after(before, h.at.first()) }
    fun change(to: SunMoonState) { if (finished || to == now) return; now = to; fresh = -1; hint = null; store.playClip("eraser_swish.wav", gain = .5f) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val c = cursor ?: 0; val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / n + go.second).coerceIn(0, n - 1) * n + (c % n + go.first).coerceIn(0, n - 1); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { tapAt(c); true }
            (k == Key.One || k == Key.S) && cursor != null -> { write(SunMoon.SUN); true }
            (k == Key.Two || k == Key.M) && cursor != null -> { write(SunMoon.MOON); true }
            (k == Key.Zero || k == Key.Backspace || k == Key.Delete) && cursor != null -> { write(0); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(SunMoon.redo(now)); true }
            k == Key.Z && cmd -> { change(SunMoon.undo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val placed = SunMoon.filled(now); val total = n * n
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's sky" else "Level ${now.level}  ·  ${SunMoon.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "Solved!" else if (breaks.isNotEmpty()) "A rule is broken" else "${total - placed} squares left", placed / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else "Place it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        SunMoonTapOrder(moonFirst, if (low) 46.dp else 54.dp) { prefs.set("order", if (it) 1 else 0); store.playTap() }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(SunMoon.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(SunMoon.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.cells.indices.any { !now.given[it] && now.cells[it] != 0 }) { change(SunMoon.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val tapNow by rememberUpdatedState(::tapAt); val paintNow by rememberUpdatedState(::paint)
            SunMoonSkyBoard(SunMoonSkyView(now, breaks, cursor, hint, fresh, { pop.value }, { glow.value }, { rise.value }, { shine.value }, { wave.lift(it) }, lit, { litFade.value }, { spin.value }),
                Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Sun and moon board, $n by $n. ${total - placed} squares left." }.pointerInput(session, n) {
                    fun cell(p: Offset) = (p.y / (size.height / n)).toInt().coerceIn(0, n - 1) * n + (p.x / (size.width / n)).toInt().coerceIn(0, n - 1)
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); cursor = null; val start = cell(down.position); val v = tapNow(start); val seen = mutableSetOf(start)
                        // Sliding on paints the same choice over the squares it crosses.
                        while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break; val i = cell(e.changes.first().position); if (v != null && seen.add(i)) paintNow(i, v) }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show broken rules", "Three alike, too many in a line, or a sign not kept turns red", showBreaks) { prefs.set("breaks", it) }
            if (endless) ChoiceRow("How big?", "Starts a new board", listOf("6 by 6", "8 by 8", "10 by 10", "12 by 12"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
        }
    }
}

/** Which comes first when a square is tapped. */
@Composable
private fun SunMoonTapOrder(moonFirst: Boolean, high: androidx.compose.ui.unit.Dp, onChange: (Boolean) -> Unit) =
    ModeSwitch(moonFirst, "Sun first", "Moon first", high, onChange) { right -> if (right) sunMoonDrawMoon(center, size.minDimension * .40f, 1f) else sunMoonDrawSun(center, size.minDimension * .40f, 1f, 0f) }

// ==================== THE SKY BOARD ====================

private object SunMoonSky {
    val rim get() = if (Look.dark) Color(0xFF8C7BD8) else Color(0xFFB8A6F0)
    val bed get() = if (Look.dark) Color(0xFF151A3A) else Color(0xFFE9E3FF)
    val bedLow get() = if (Look.dark) Color(0xFF0D1028) else Color(0xFFD9D0FA)
    val tile get() = if (Look.dark) Color(0xFF232A57) else Color(0xFFFFFDF8)
    val tileLow get() = if (Look.dark) Color(0xFF1C2249) else Color(0xFFF3EEFF)
    val given get() = if (Look.dark) Color(0xFF3D4686) else Color(0xFFD9CFF5)
    val star get() = if (Look.dark) Color(0xFFFFFFFF) else Color(0xFF9C8CE0)
    val token get() = if (Look.dark) Color(0xFF2B2F5C) else Color(0xFFFFF6DE)
    val tokenRim = Color(0xFFE2B655)
    val tokenInk get() = if (Look.dark) Color(0xFFFFE3A0) else Color(0xFF6B4A12)
    val cursor = Color(0xFFFFC94D)
}

/** A gold sun with soft rays. [turn] spins the rays. */
internal fun DrawScope.sunMoonDrawSun(c: Offset, r: Float, alpha: Float, turn: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE082).copy(alpha = .55f * alpha), Color.Transparent), c, r * 1.5f), r * 1.5f, c)
    rotate(turn * 360f + 22.5f, c) { for (k in 0 until 8) { val a = k * PI.toFloat() / 4; val d = Offset(cos(a), sin(a)); drawLine(Color(0xFFF6A821).copy(alpha = alpha), c + d * r * .72f, c + d * r * 1.02f, r * .16f, StrokeCap.Round) } }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFCB3D), Color(0xFFF29A12)), c - Offset(r * .18f, r * .2f), r * .8f), r * .6f, c, alpha = alpha)
    drawCircle(Color.White.copy(alpha = .55f * alpha), r * .14f, c - Offset(r * .22f, r * .24f))
}
/** A silver crescent moon. */
internal fun DrawScope.sunMoonDrawMoon(c: Offset, r: Float, alpha: Float) {
    val rr = r * .72f
    val crescent = Path().apply { op(Path().apply { addOval(Rect(c, rr)) }, Path().apply { addOval(Rect(c + Offset(rr * .52f, -rr * .36f), rr * .86f)) }, PathOperation.Difference) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB9CCFF).copy(alpha = .45f * alpha), Color.Transparent), c, r * 1.4f), r * 1.4f, c)
    drawPath(crescent, Brush.linearGradient(listOf(Color(0xFFF4F7FF), Color(0xFFB5C3E8), Color(0xFF7E8FC4)), c - Offset(rr, rr), c + Offset(rr * .4f, rr)), alpha = alpha)
    drawCircle(Color(0xFF8C9BCB).copy(alpha = .5f * alpha), rr * .12f, c + Offset(-rr * .42f, rr * .18f)); drawCircle(Color(0xFF8C9BCB).copy(alpha = .4f * alpha), rr * .08f, c + Offset(-rr * .18f, rr * .52f))
}
/** An = or × token on the line between two squares. */
private fun DrawScope.sunMoonDrawSign(c: Offset, u: Float, same: Boolean, alpha: Float = 1f) {
    val r = maxOf(u * .19f, 7.dp.toPx())
    drawCircle(Color.Black.copy(alpha = .18f * alpha), r, c + Offset(0f, r * .18f)); drawCircle(SunMoonSky.token, r, c, alpha = alpha); drawCircle(SunMoonSky.tokenRim, r, c, alpha = alpha, style = Stroke(r * .2f))
    val w = r * .46f; val st = r * .2f
    if (same) { drawLine(SunMoonSky.tokenInk, c + Offset(-w, -r * .2f), c + Offset(w, -r * .2f), st, StrokeCap.Round, alpha = alpha); drawLine(SunMoonSky.tokenInk, c + Offset(-w, r * .2f), c + Offset(w, r * .2f), st, StrokeCap.Round, alpha = alpha) }
    else { val d = w * .82f; drawLine(SunMoonSky.tokenInk, c + Offset(-d, -d), c + Offset(d, d), st, StrokeCap.Round, alpha = alpha); drawLine(SunMoonSky.tokenInk, c + Offset(-d, d), c + Offset(d, -d), st, StrokeCap.Round, alpha = alpha) }
}

/** The rim, the night (or dawn) bed with faint stars, and the tiles. Drawn once for each board. */
private fun DrawScope.sunMoonDrawSkyBed(s: SunMoonState, rows: Int = s.n) {
    val n = s.n; val u = size.width / n; val t = u * .12f + 4f; val r = CornerRadius(u * .3f)
    drawRoundRect(Color.Black.copy(alpha = .14f), Offset(-t, -t + t * .5f), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Brush.linearGradient(listOf(lerp(SunMoonSky.rim, Color.White, .35f), SunMoonSky.rim, lerp(SunMoonSky.rim, Color.Black, .25f)), Offset(-t, -t), Offset(size.width + t, size.height + t)), Offset(-t, -t), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Brush.verticalGradient(listOf(SunMoonSky.bed, SunMoonSky.bedLow)), Offset.Zero, size, r)
    val rng = Random(n * 7 + 3); repeat(n * rows / 2) { drawCircle(SunMoonSky.star.copy(alpha = .10f + rng.nextFloat() * .25f), u * (.012f + rng.nextFloat() * .02f), Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height)) }
    val g = u * .055f
    for (i in 0 until n * rows) {
        val o = Offset(i % n * u + g, i / n * u + g); val q = Size(u - 2 * g, u - 2 * g); val c = CornerRadius(u * .18f)
        drawRoundRect(Color.Black.copy(alpha = if (Look.dark) .35f else .08f), o + Offset(0f, u * .025f), q, c)
        drawRoundRect(if (s.given[i]) Brush.verticalGradient(listOf(SunMoonSky.given, lerp(SunMoonSky.given, Color.Black, .06f)), o.y, o.y + q.height) else Brush.verticalGradient(listOf(SunMoonSky.tile, SunMoonSky.tileLow), o.y, o.y + q.height), o, q, c)
    }
    drawInnerShade(Offset.Zero, size, r.x, u * .16f)
}

private class SunMoonSkyView(val s: SunMoonState, val breaks: Set<Int>, val cursor: Int?, val hint: LogicHint?, val fresh: Int, val pop: () -> Float, val glow: () -> Float, val rise: () -> Float, val shine: () -> Float, val lift: (Int) -> Float, val lit: Set<Int>, val litFade: () -> Float, val spin: () -> Float)

@Composable
private fun SunMoonSkyBoard(v: SunMoonSkyView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.answer) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { sunMoonDrawSkyBed(s) } }) { } }
    Canvas(modifier) {
        val n = s.n; val u = size.width / n; val g = u * .055f; val h = v.hint
        fun at(i: Int) = Offset(i % n * u, i / n * u)
        fun card(i: Int, c: Color, a: Float) = drawRoundRect(c, at(i) + Offset(g, g), Size(u - 2 * g, u - 2 * g), CornerRadius(u * .18f), alpha = a)
        if (h != null) { for (i in h.because) card(i, Paper.proof, .85f); for (i in h.at) card(i, if (h.wrong) Paper.wrongFill else Paper.answer, v.glow()) }
        val lf = v.litFade(); if (lf < 1f) for (i in v.lit) card(i, Color(0xFFFFE7A3), (1f - lf) * .8f)
        for (i in v.breaks) { card(i, Paper.wrongFill, .9f); drawRoundRect(Paper.wrong, at(i) + Offset(g * 1.6f, g * 1.6f), Size(u - 3.2f * g, u - 3.2f * g), CornerRadius(u * .16f), style = Stroke(u * .035f), alpha = .8f) }
        v.cursor?.let { drawRoundRect(SunMoonSky.cursor, at(it) + Offset(g * .6f, g * .6f), Size(u - 1.2f * g, u - 1.2f * g), CornerRadius(u * .2f), style = Stroke(u * .06f)) }
        val rise = v.rise(); val spin = v.spin(); val shine = v.shine()
        for (i in 0 until n * n) {
            val x = s.cells[i]; val k = (rise * 1.8f - (i / n + i % n) * .7f / n).coerceIn(0f, 1f); if (k <= 0f) continue
            val lift = v.lift(i); val c = at(i) + Offset(u / 2, u / 2 - lift * u * .14f); val p = if (i == v.fresh) v.pop() else 1f; val r = u * .40f * (.7f + .3f * k) * (.55f + .45f * p) * (1f + lift * .12f)
            if (x == SunMoon.SUN) sunMoonDrawSun(c, r, k, spin * .25f + shine * .05f) else if (x == SunMoon.MOON) sunMoonDrawMoon(c, r, k)
            else if (h != null && h.put != 0 && i in h.at) { if (h.put == SunMoon.SUN) sunMoonDrawSun(c, r, v.glow() * .5f, 0f) else sunMoonDrawMoon(c, r, v.glow() * .5f) }
            if (s.given[i] && x != 0) drawCircle(if (dark) Color.White.copy(alpha = .3f) else Color(0xFF7D6BC2).copy(alpha = .45f), u * .035f, at(i) + Offset(u * .17f, u * .17f))
        }
        val a = rise.coerceIn(0f, 1f)
        for (i in 0 until n * n) {
            if (i % n + 1 < n && s.right[i] != 0) sunMoonDrawSign(Offset((i % n + 1) * u, (i / n + .5f) * u), u, s.right[i] == SunMoon.SAME, a)
            if (i / n + 1 < n && s.below[i] != 0) sunMoonDrawSign(Offset((i % n + .5f) * u, (i / n + 1) * u), u, s.below[i] == SunMoon.SAME, a)
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small board: [v] holds 0, sun or moon; [signs] are (square, 0 right / 1 below, same). */
private fun DrawScope.sunMoonMiniSky(n: Int, v: List<Int>, given: Set<Int>, signs: List<Triple<Int, Int, Boolean>>, u: Float, o: Offset, alpha: (Int) -> Float = { 1f }, extra: DrawScope.(at: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val s = SunMoonState(1, 0, n, false, List(n * n) { 1 }, List(n * n) { it in given }, List(n * n) { 0 }, List(n * n) { 0 })
    val rows = (v.size + n - 1) / n; val old = drawContext.size; drawContext.size = Size(n * u, rows * u); sunMoonDrawSkyBed(s, rows); drawContext.size = old
    fun at(i: Int) = Offset((i % n + .5f) * u, (i / n + .5f) * u)
    extra(::at)
    for (i in v.indices) { val a = alpha(i); if (a <= 0f) continue; if (v[i] == SunMoon.SUN) sunMoonDrawSun(at(i), u * .40f * (.7f + .3f * a), a, 0f) else if (v[i] == SunMoon.MOON) sunMoonDrawMoon(at(i), u * .40f * (.7f + .3f * a), a) }
    for ((i, d, same) in signs) sunMoonDrawSign(if (d == 0) Offset((i % n + 1) * u, (i / n + .5f) * u) else Offset((i % n + .5f) * u, (i / n + 1) * u), u, same)
}

private const val SunMoonS = SunMoon.SUN
private const val SunMoonM = SunMoon.MOON
private val SunMoonCoverSky = listOf(SunMoonS, SunMoonM, SunMoonM, SunMoonS, SunMoonM, SunMoonS, SunMoonS, SunMoonM, SunMoonS, SunMoonS, SunMoonM, SunMoonM, SunMoonM, SunMoonM, SunMoonS, SunMoonS)
internal val SunMoonCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = minOf(size.width * .78f / 4f, size.height * .78f / 4f)
    sunMoonMiniSky(4, SunMoonCoverSky.mapIndexed { i, x -> if (i in setOf(2, 5, 10, 13, 15)) 0 else x }, setOf(0, 6, 9), listOf(Triple(1, 0, true), Triple(10, 1, false)), u, Offset((size.width - 4 * u) / 2, (size.height - 4 * u) / 2))
}

private val SunMoonGuideRow = listOf(SunMoonS, SunMoonM, SunMoonS, SunMoonS, SunMoonM, SunMoonM)
private fun DrawScope.sunMoonGuideBox(cols: Int, rows: Int): Pair<Float, Offset> { val u = minOf(size.width * .80f / cols, size.height * .62f / rows); return u to Offset((size.width - cols * u) / 2, size.height * .08f + (size.height * .62f - rows * u) / 2) }
private fun DrawScope.sunMoonCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .86f); drawRoundRect(Look.Cream, c - Offset(size.width * .3f, size.height * .07f), Size(size.width * .6f, size.height * .14f), CornerRadius(size.height * .07f)); with(ink) { word(text, c, size.height * .065f, Look.Ink, FontWeight.Black) } }

internal val SunMoonGuide = listOf(
    GuidePage("Half suns, half moons", "Every row and every column holds as many suns as moons.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sunMoonGuideBox(6, 1); val shown = (t / .5f).toInt().coerceAtMost(6)
        sunMoonMiniSky(6, SunMoonGuideRow.mapIndexed { i, x -> if (i < shown) x else 0 }, emptySet(), emptyList(), u, o, { i -> if (i < shown - 1) 1f else smooth(t - i * .5f, 0f, .4f) })
        val suns = SunMoonGuideRow.take(shown).count { it == SunMoonS }; sunMoonCaption(ink, "$suns sun${if (suns == 1) "" else "s"} · ${shown - suns} moon${if (shown - suns == 1) "" else "s"}")
    },
    GuidePage("Never three alike", "Two the same side by side? The squares either side must be the other kind.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sunMoonGuideBox(6, 1); val row = listOf(0, SunMoonS, SunMoonS, 0, 0, 0); val k = smooth(t, 1.2f, 1.7f)
        sunMoonMiniSky(6, row.mapIndexed { i, x -> if (i == 0 || i == 3) SunMoonM else x }, emptySet(), emptyList(), u, o, { i -> if (i == 0 || i == 3) k else 1f }) { at ->
            if (t < 1.2f) { drawRoundRect(Paper.answer, at(0) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .16f), alpha = .6f + .4f * sin(t * 6f)); drawRoundRect(Paper.answer, at(3) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .16f), alpha = .6f + .4f * sin(t * 6f)) }
        }
        sunMoonCaption(ink, if (t < 1.2f) "sun, sun, ...?" else "moon, sun, sun, moon")
    },
    GuidePage("= and × signs", "= joins two squares that match. × joins two that differ.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sunMoonGuideBox(4, 2); val a = smooth(t, .8f, 1.2f); val b = smooth(t, 1.8f, 2.2f)
        sunMoonMiniSky(4, listOf(SunMoonS, SunMoonS, 0, 0, SunMoonM, 0, 0, 0).mapIndexed { i, x -> if (i == 5) SunMoonS else x }, setOf(0, 4), listOf(Triple(0, 0, true), Triple(4, 0, false)), u, o, { i -> when (i) { 1 -> a; 5 -> b; else -> 1f } })
        sunMoonCaption(ink, if (t < 1.8f) "sun = sun" else "moon × sun")
    },
    GuidePage("Tap to change", "Tap a square: sun, then moon, then empty. Slide to fill more. A hint shows the next step and why.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sunMoonGuideBox(4, 1); val phase = when { t < 1f -> 0; t < 2f -> 1; t < 3f -> 2; else -> 0 }
        sunMoonMiniSky(4, listOf(SunMoonM, if (phase == 1) SunMoonS else if (phase == 2) SunMoonM else 0, SunMoonS, SunMoonM), setOf(0), emptyList(), u, o)
        val cell = o + Offset(1.5f * u, .5f * u); drawFinger(cell + Offset(u * .1f, u * .2f), u * .9f, 1f, pressed = (t % 1f) < .25f)
        sunMoonCaption(ink, listOf("empty", "sun", "moon")[phase])
    }
)
