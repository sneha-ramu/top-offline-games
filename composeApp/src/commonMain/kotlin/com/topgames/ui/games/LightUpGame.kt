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
import com.topgames.core.games.LightUp
import com.topgames.core.games.LightUpState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Light Up: a dusky stone hall with oak walls. Set down lamps until every floor tile glows; light runs out along the rows and columns.

@Composable
internal fun LightUpGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<LightUpState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.walls.size == it.n * it.n }
        PreparePuzzle(session, saved, {
            if (endless) LightUp.new(level, Random.nextInt(1, Int.MAX_VALUE), true, lightUpSize(prefs)) else if (state.dailyModeActive) LightUp.new(level, currentEpochDay().toInt() * 47 + 173, size = 8) else LightUp.new(level, levelSeed(level, 173))
        }) { LightUpTable(game, state, store, prefs, endless, it) }
    }
}
private fun lightUpSize(prefs: PuzzlePrefs) = listOf(5, 7, 8, 10, 12)[prefs.number("size", 1).coerceIn(0, 4)]

@Composable
private fun LightUpTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: LightUpState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<LightUpState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val showClash = prefs.on("clash", true); val glowNumbers = prefs.on("numbers", true)
    var dotting by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var under by remember(session) { mutableStateOf<Int?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardPx by remember(session) { mutableStateOf(1f) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val beam = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    val flicker by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)))
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = lightUpSize(prefs); ahead.prepare(z) { LightUp.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val clash = remember(now.cells, showClash) { if (showClash) LightUp.clashes(now) else emptySet() }
    val lit = remember(now.cells) { LightUp.litSquares(now) }; val floor = remember(now.walls) { now.walls.count { it == LightUp.FLOOR } }; val darkLeft = floor - lit.size

    suspend fun next(done: Int, points: Int) {
        val z = lightUpSize(prefs); val f = ahead.take(z) { LightUp.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); hint = null; cursor = null; fresh = emptySet(); finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun spot(i: Int): Offset { val pad = boardPx * LightUpHall.PAD; val u = (boardPx - 2 * pad) / now.n; return Offset(pad + (i % now.n + .5f) * u, pad + (i / now.n + .5f) * u) }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null; cursor = null
        scope.launch {
            delay(300); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(150) } }
            launch { wave.run(from, now.n, now.walls.indices.filter { now.walls[it] == LightUp.FLOOR }.toSet(), step = .06f) }
            launch { for (i in now.answer.indices.filter { now.answer[it] == 1 }.shuffled()) { sparks.burst(spot(i), LightUpHall.sparks.random(), boardPx / now.n, 8, .75f); delay(80) } }
            delay(1500)
            if (endless) { val points = now.points + LightUp.score(now); store.updateVaultBestScore(game, points); cheer = listOf("All aglow!", "Not a shadow left!", "Lights on!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, LightUp.score(now), "Level ${now.level} done!", LightUp.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (LightUp.won(now)) { delay(700); finish(0) } }

    fun after(before: LightUpState, at: Int) {
        hint = null
        if (LightUp.won(now)) { finish(at); return }
        val bad = LightUp.clashes(now) - LightUp.clashes(before)
        if (bad.isNotEmpty() && showClash) scope.launch { delay(80); store.playClip("sugar_no.wav", gain = .35f); shake.snapTo(1f); shake.animateTo(0f, tween(520)) }
    }
    /** What a touch does: [dot] marks the square dark, else sets a lamp; the same again clears it. [force] paints that value. */
    fun act(i: Int, dot: Boolean, force: Int? = null) {
        if (finished || now.walls[i] != LightUp.FLOOR) return
        val w = force ?: (if (dot) LightUp.DOT else LightUp.LAMP).let { if (now.cells[i] == it) LightUp.OPEN else it }
        if (now.cells[i] == w) return
        val before = now; now = LightUp.set(now, mapOf(i to w)); if (now === before) return
        fresh = setOf(i); scope.launch { beam.snapTo(0f); beam.animateTo(1f, tween(520)) }
        when (w) { LightUp.LAMP -> { store.playClip("glass_clink_chime.wav", (12 * (1f - LightUp.dark(now) / floor.coerceAtLeast(1).toFloat())).toInt(), .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; LightUp.DOT -> store.playClip("paper_pencil_tap.wav", 2, .45f); else -> store.playClip("eraser_swish.wav", gain = .4f) }
        after(before, i)
    }
    fun askHint() { if (finished) return; val h = LightUp.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now; now = LightUp.follow(now, h); fresh = h.at; scope.launch { beam.snapTo(0f); beam.animateTo(1f, tween(520)) }
        store.playClip(if (h.wrong) "eraser_swish.wav" else if (h.put == LightUp.LAMP) "glass_clink_chime.wav" else "paper_pencil_tap.wav", gain = .5f); after(before, h.at.first()) }
    fun change(to: LightUpState) { if (finished || to == now) return; val before = now; now = to; fresh = emptySet(); store.playClip("eraser_swish.wav", gain = .45f); after(before, 0) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0; val n = now.n
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / n + go.second).coerceIn(0, n - 1) * n + (c % n + go.first).coerceIn(0, n - 1); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { act(c, dotting); true }
            k == Key.L && cursor != null -> { act(c, false); true }
            (k == Key.X || k == Key.D || k == Key.Period) && cursor != null -> { act(c, true); true }
            k == Key.Z || k == Key.U -> { change(LightUp.undo(now)); true }
            k == Key.Y -> { change(LightUp.redo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || cursor != null) -> { hint = null; cursor = null; true }
            else -> false
        }
    }) { low ->
        val n = now.n
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's hall" else "Level ${now.level}  ·  ${LightUp.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "Solved!" else if (clash.isNotEmpty()) "A rule is broken" else if (darkLeft == 0) "All lit: check the numbers" else "$darkLeft dark tile${if (darkLeft == 1) "" else "s"} left", lit.size / floor.coerceAtLeast(1).toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Fix it" else if (hint?.put == LightUp.LAMP) "Set lamp" else "Dot it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(dotting, "Lamp", "Dot", if (low) 48.dp else 56.dp, { dotting = it; store.playTap() }) { right -> val c = center; val r = size.minDimension * .38f
                            if (right) drawCircle(Look.Ink, r * .3f, c) else lightUpDrawLamp(c, r * 2.2f, 1f, 1f, false) }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(LightUp.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(LightUp.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.cells.any { it != 0 }) { change(LightUp.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val actNow by rememberUpdatedState { i: Int, other: Boolean, force: Int? -> cursor = null; act(i, dotting != other, force) }; val nowNow by rememberUpdatedState(now)
            LightUpBoard(LightUpView(now, clash, lit, glowNumbers, under, cursor, hint, fresh, { beam.value }, { shake.value }, { glow.value }, { rise.value }, { flicker }, wave),
                Modifier.fillMaxSize().onSizeChanged { boardPx = it.width.toFloat() }.semantics { contentDescription = "Light Up board, $n by $n squares. $darkLeft dark tiles left." }.pointerInput(session, n) {
                    fun cell(p: Offset): Int { val pad = size.width * LightUpHall.PAD; val u = (size.width - 2 * pad) / n; return ((p.y - pad) / u).toInt().coerceIn(0, n - 1) * n + ((p.x - pad) / u).toInt().coerceIn(0, n - 1) }
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val start = cell(down.position); under = start; val second = currentEvent.buttons.isSecondaryPressed
                        var held = second; var painting: Int? = null; val seen = mutableSetOf(start); val until = down.uptimeMillis + 380L; var clock = down.uptimeMillis
                        if (second) { under = null; actNow(start, true, null) }
                        while (true) {
                            val e = if (held || painting != null) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { held = true; under = null; actNow(start, true, null); continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break
                            val i = cell(e.changes.first().position)
                            // Sliding marks dots (or clears them) over every square it passes; lamps are set one at a time.
                            if (i != start && painting == null && !held) { val w = if (nowNow.cells[start] == LightUp.DOT) LightUp.OPEN else LightUp.DOT; painting = w; under = null; actNow(start, false, w) }
                            if (painting != null && seen.add(i) && nowNow.cells[i] != LightUp.LAMP) actNow(i, false, painting)
                        }
                        under = null; if (painting == null && !held) actNow(start, false, null)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Colour the numbers", "A number turns green when it has all its lamps.", glowNumbers) { prefs.set("numbers", it) }
            SwitchRow("Show broken rules", "Lamps that shine on each other, and numbers with too many lamps, turn red.", showClash) { prefs.set("clash", it) }
            if (endless) ChoiceRow("How big?", "Starts a new hall", listOf("5 by 5", "7 by 7", "8 by 8", "10 by 10", "12 by 12"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
        }
    }
}

// ==================== STONE HALL AND LAMPLIGHT ====================

private object LightUpHall {
    const val PAD = .035f
    val sparks = listOf(Color(0xFFFFE9A6), Color(0xFFFFF8E0), Color(0xFFFFD06A), Color(0xFFFFFFFF))
    val frame get() = if (Look.dark) Color(0xFF2B2F3E) else Color(0xFF5B6478)
    val frameLow get() = if (Look.dark) Color(0xFF171A24) else Color(0xFF3A4152)
    val dusk get() = if (Look.dark) Color(0xFF1A2032) else Color(0xFFC9D2E2)
    val duskLow get() = if (Look.dark) Color(0xFF111522) else Color(0xFFB8C2D6)
    val warm get() = if (Look.dark) Color(0xFFB08A3A) else Color(0xFFFFEDB0)
    val warmLow get() = if (Look.dark) Color(0xFF7A5E22) else Color(0xFFFBE09A)
    val oak = Color(0xFF6B4A2E)
    val oakLow = Color(0xFF4A321F)
    val engrave = Color(0xFFF7E7C8)
    val ok = Color(0xFF7FE0A0)
    val wrong = Color(0xFFE2385A)
}

private class LightUpView(val s: LightUpState, val clash: Set<Int>, val lit: Set<Int>, val glowNumbers: Boolean, val under: Int?, val cursor: Int?, val hint: LogicHint?, val fresh: Set<Int>, val beam: () -> Float, val shake: () -> Float, val glow: () -> Float, val rise: () -> Float, val flicker: () -> Float, val wave: BoardWave)

/** A small brass lamp with a glowing glass; [on] 0..1 is how bright it is. */
private fun DrawScope.lightUpDrawLamp(c: Offset, size: Float, alpha: Float, on: Float, bad: Boolean) {
    val r = size * .22f
    if (on > 0f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (bad) Color(0xFFFF7A8A) else Color(0xFFFFE08A)).copy(alpha = .75f * on * alpha), Color.Transparent), c, size * .62f), size * .62f, c)
    drawOval(Color.Black.copy(alpha = .22f * alpha), c + Offset(-r * 1.1f, r * 1.05f), Size(r * 2.2f, r * .55f))
    drawRoundRect(Color(0xFF8C6A2A), c + Offset(-r * .75f, r * .55f), Size(r * 1.5f, r * .5f), CornerRadius(r * .2f), alpha = alpha)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, if (bad) Color(0xFFFF8A9E) else Color(0xFFFFE27A), if (bad) LightUpRed else Color(0xFFF0A830)), c - Offset(r * .25f, r * .3f), r * 1.3f), r, c, alpha = alpha)
    drawCircle(Color(0xFF7A5A20).copy(alpha = .6f * alpha), r, c, style = Stroke(r * .12f))
    drawCircle(Color.White.copy(alpha = .7f * alpha), r * .25f, c - Offset(r * .35f, r * .35f))
}
private val LightUpRed = Color(0xFFC0203C)

/** The frame of the hall, drawn once per size. */
private fun DrawScope.lightUpDrawFrame(radius: Float) {
    val r = CornerRadius(radius); val t = size.width * LightUpHall.PAD
    for (k in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .09f), Offset(0f, t * .25f * k), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(LightUpHall.frame, Color.White, .15f), LightUpHall.frame, LightUpHall.frameLow), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    drawRoundRect(Color.White.copy(alpha = .12f), Offset(t * .2f, t * .15f), Size(size.width - t * .4f, t * .35f), CornerRadius(t * .17f))
    drawRoundRect(Color.Black.copy(alpha = .35f), Offset(t * .8f, t * .8f), Size(size.width - t * 1.6f, size.height - t * 1.6f), CornerRadius(radius * .4f))
}

@Composable
private fun LightUpBoard(v: LightUpView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { lightUpDrawFrame(size.width * .04f) } }) { } }
    Canvas(modifier) {
        val n = s.n; val pad = size.width * LightUpHall.PAD; val u = (size.width - 2 * pad) / n; val up = v.rise(); val hh = v.hint; val sh = v.shake(); val b = v.beam(); val fl = v.flicker()
        fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
        fun shown(i: Int): Float { val far = (i % n + i / n) / (2f * n); return (up * 1.6f - far * .6f).coerceIn(0f, 1f) }
        val room = LightUp.room(s)
        // How far the new lamp's light has run so far, so it spreads out from the lamp.
        val newLamp = v.fresh.firstOrNull { s.cells[it] == LightUp.LAMP }
        fun reached(i: Int): Boolean { if (newLamp == null || b >= 1f || i !in room.sees[newLamp]) return true; val d = maxOf(kotlin.math.abs(i % n - newLamp % n), kotlin.math.abs(i / n - newLamp / n)); return d <= b * n }
        for (i in s.cells.indices) {
            val a = shown(i); if (a <= 0f) continue; val p = Offset(pad + (i % n) * u, pad + (i / n) * u); val c = mid(i) - Offset(0f, v.wave.lift(i) * u * .16f)
            if (s.walls[i] == LightUp.FLOOR) {
                val on = i in v.lit && reached(i)
                drawRoundRect(if (on) LightUpHall.warmLow else LightUpHall.duskLow, p + Offset(u * .04f, u * .06f), Size(u * .92f, u * .92f), CornerRadius(u * .12f), alpha = a)
                drawRoundRect(Brush.linearGradient(if (on) listOf(lerp(LightUpHall.warm, Color.White, .3f), LightUpHall.warm) else listOf(lerp(LightUpHall.dusk, Color.White, .12f), LightUpHall.dusk), p, p + Offset(u, u)), p + Offset(u * .04f, u * .04f), Size(u * .92f, u * .9f), CornerRadius(u * .12f), alpha = a)
            } else {
                val jig = if (i in v.clash && sh > 0f) sin(sh * 24f) * sh * u * .05f else 0f
                translate(jig, 0f) {
                    drawRoundRect(LightUpHall.oakLow, p + Offset(u * .02f, u * .05f), Size(u * .96f, u * .95f), CornerRadius(u * .1f), alpha = a)
                    drawRoundRect(Brush.verticalGradient(listOf(lerp(LightUpHall.oak, Color.White, .12f), LightUpHall.oak), p.y, p.y + u), p + Offset(u * .02f, u * .02f), Size(u * .96f, u * .92f), CornerRadius(u * .1f), alpha = a)
                    for (g in 1..2) drawLine(Color.Black.copy(alpha = .12f), p + Offset(u * .1f, u * (.3f * g)), p + Offset(u * .9f, u * (.3f * g + .04f)), u * .025f)
                    val num = s.walls[i]
                    if (num in 0..4) { val lamps = room.sides[i].count { s.cells[it] == LightUp.LAMP }
                        val col = when { i in v.clash -> LightUpHall.wrong; v.glowNumbers && num > 0 && lamps == num -> LightUpHall.ok; else -> LightUpHall.engrave }
                        with(ink) { word("$num", mid(i) + Offset(0f, u * .01f), u * .5f, col, FontWeight.Black, a) } }
                }
            }
        }
        // Beams: soft bands of light from each lamp along its row and column.
        for (i in s.cells.indices) if (s.cells[i] == LightUp.LAMP) { val a = shown(i); val bad = i in v.clash
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { var x = i % n; var y = i / n; var len = 0
                while (true) { x += dx; y += dy; if (x !in 0 until n || y !in 0 until n || s.walls[y * n + x] != LightUp.FLOOR) break; len++ }
                if (len == 0) continue; val shownLen = if (i == newLamp && b < 1f) minOf(len.toFloat(), b * n) else len.toFloat()
                val from = mid(i); val to = from + Offset(dx * shownLen * u, dy * shownLen * u)
                drawLine(Brush.linearGradient(listOf((if (bad) LightUpHall.wrong else Color(0xFFFFE08A)).copy(alpha = .55f * a), Color(0xFFFFE08A).copy(alpha = .08f * a)), from, to), from, to, u * (.28f + .03f * sin((fl + i * .17f) * 2 * PI.toFloat())), StrokeCap.Round) } }
        for (i in s.cells.indices) if (s.walls[i] == LightUp.FLOOR) {
            val a = shown(i); if (a <= 0f) continue; val c = mid(i) - Offset(0f, v.wave.lift(i) * u * .16f)
            when (s.cells[i]) {
                LightUp.LAMP -> { val k = if (i in v.fresh) b else 1f; val jig = if (i in v.clash && sh > 0f) sin(sh * 24f) * sh * u * .05f else 0f; lightUpDrawLamp(c + Offset(jig, 0f), u * (.8f + .1f * sin(k * PI.toFloat())), a, k * (.85f + .15f * sin((fl + i * .31f) * 2 * PI.toFloat())), i in v.clash) }
                LightUp.DOT -> drawCircle(if (Look.dark) Color(0xFFDCE3F2) else Color(0xFF4A5468), u * .07f, c, alpha = a * .8f)
            }
        }
        if (hh != null) { val g = v.glow()
            for (i in hh.because) drawRoundRect(Color.White, mid(i) - Offset(u * .42f, u * .42f), Size(u * .84f, u * .84f), CornerRadius(u * .18f), style = Stroke(u * .045f), alpha = .3f + .3f * g)
            for (i in hh.at) { val col = if (hh.wrong) LightUpHall.wrong else if (hh.put == LightUp.LAMP) Color(0xFFFFB020) else Color(0xFF5B6FD8)
                drawRoundRect(col, mid(i) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .2f), style = Stroke(u * .08f), alpha = .5f + .5f * g)
                if (!hh.wrong && hh.put == LightUp.LAMP) lightUpDrawLamp(mid(i), u * .7f, .35f * g, .5f, false) }
        }
        v.under?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .18f), alpha = .3f) }
        v.cursor?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .09f)); drawRoundRect(LightUpHall.oakLow, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .03f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A 5 by 5 hall: walls (5 plain, 0..4 numbered) and its three lamps. */
private val LightUpSampleWalls = listOf(2, -1, -1, 5, 0, -1, -1, -1, -1, -1, 1, -1, -1, -1, 1, -1, -1, -1, -1, -1, 0, 0, -1, -1, 0)
private val LightUpSampleLamps = listOf(1, 5, 13, 17)

private fun lightUpSample(cells: (Int) -> Int) = LightUpState(1, 0, 5, false, LightUpSampleWalls, List(25) { if (it in LightUpSampleLamps) 1 else 0 }, cells = List(25) { if (LightUpSampleWalls[it] == LightUp.FLOOR) cells(it) else 0 })

/** A small hall drawn like the real one. */
private fun DrawScope.lightUpMini(ink: PuzzleInk, s: LightUpState, u: Float, o: Offset, clash: Set<Int> = emptySet(), extra: DrawScope.(mid: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val n = s.n; val full = n * u / (1 - 2 * LightUpHall.PAD); val pad = full * LightUpHall.PAD
    val old = drawContext.size; drawContext.size = Size(full, full); lightUpDrawFrame(full * .04f); drawContext.size = old
    val room = LightUp.room(s); val lit = LightUp.litSquares(s)
    fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
    for (i in 0 until n * n) { val p = Offset(pad + (i % n) * u, pad + (i / n) * u)
        if (s.walls[i] == LightUp.FLOOR) drawRoundRect(if (i in lit) LightUpHall.warm else LightUpHall.dusk, p + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), CornerRadius(u * .12f))
        else { drawRoundRect(LightUpHall.oak, p + Offset(u * .02f, u * .02f), Size(u * .96f, u * .94f), CornerRadius(u * .1f)); if (s.walls[i] in 0..4) { val lamps = room.sides[i].count { s.cells[it] == LightUp.LAMP }
            with(ink) { word("${s.walls[i]}", mid(i), u * .5f, if (i in clash) LightUpHall.wrong else if (s.walls[i] > 0 && lamps == s.walls[i]) LightUpHall.ok else LightUpHall.engrave, FontWeight.Black) } } } }
    for (i in 0 until n * n) if (s.cells[i] == LightUp.LAMP) { for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { var x = i % n; var y = i / n; var len = 0
        while (true) { x += dx; y += dy; if (x !in 0 until n || y !in 0 until n || s.walls[y * n + x] != LightUp.FLOOR) break; len++ }
        if (len > 0) drawLine(Brush.linearGradient(listOf((if (i in clash) LightUpHall.wrong else Color(0xFFFFE08A)).copy(alpha = .55f), Color(0xFFFFE08A).copy(alpha = .08f)), mid(i), mid(i) + Offset(dx * len * u, dy * len * u)), mid(i), mid(i) + Offset(dx * len * u, dy * len * u), u * .28f, StrokeCap.Round) }
        lightUpDrawLamp(mid(i), u * .8f, 1f, 1f, i in clash) }
    for (i in 0 until n * n) if (s.cells[i] == LightUp.DOT) drawCircle(Color(0xFF4A5468), u * .07f, mid(i), alpha = .8f)
    extra(::mid)
}
private fun DrawScope.lightUpBox(): Pair<Float, Offset> { val u = minOf(size.width * .62f, size.height * .58f) / 5f * (1 - 2 * LightUpHall.PAD); val full = 5 * u / (1 - 2 * LightUpHall.PAD); return u to Offset((size.width - full) / 2, size.height * .06f + (size.height * .64f - full) / 2) }
private fun DrawScope.lightUpCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .065f), Size(size.width * .68f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .056f, Look.Ink, FontWeight.Black) } }

internal val LightUpCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width, size.height) * .80f / 5f * (1 - 2 * LightUpHall.PAD); val full = 5 * u / (1 - 2 * LightUpHall.PAD)
    lightUpMini(PuzzleInk(m), lightUpSample { if (it in LightUpSampleLamps) LightUp.LAMP else 0 }, u, Offset((size.width - full) / 2, (size.height - full) / 2))
}

internal val LightUpGuide = listOf(
    GuidePage("Light every tile", "A lamp lights its row and column until a wall. Every floor tile must be lit.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = lightUpBox(); val shown = (smooth(t, .3f, 2.8f) * LightUpSampleLamps.size).toInt()
        lightUpMini(ink, lightUpSample { if (it in LightUpSampleLamps.take(shown)) LightUp.LAMP else 0 }, u, o)
        lightUpCaption(ink, if (shown >= LightUpSampleLamps.size) "all tiles lit" else "light runs to walls")
    },
    GuidePage("Lamps never meet", "No lamp may shine on another lamp. A wall between them blocks the light.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = lightUpBox(); val wrong = t in 1f..2.3f
        lightUpMini(ink, lightUpSample { if (it == 1 || wrong && it == 2) LightUp.LAMP else 0 }, u, o, clash = if (wrong) setOf(1, 2) else emptySet())
        lightUpCaption(ink, if (wrong) "they see each other" else "one lamp per beam")
    },
    GuidePage("Numbers count lamps", "A number on a wall says how many lamps touch its sides. A 0 wants none.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = lightUpBox(); val k = smooth(t, .6f, 1.6f)
        lightUpMini(ink, lightUpSample { if (k > 0f && it in listOf(1, 5)) LightUp.LAMP else if (t > 2f && it in listOf(15, 16, 22)) LightUp.DOT else 0 }, u, o) { mid -> val c = if (t > 2f) mid(20) + (mid(21) - mid(20)) * .5f else mid(0); drawCircle(Color(0xFFFFC94A), u * (if (t > 2f) .9f else .5f), c, style = Stroke(u * .06f)) }
        lightUpCaption(ink, if (t > 2f) "0: no lamps here" else "2: two lamps beside")
    },
    GuidePage("Tap, hold or slide", "Tap to set a lamp. Hold, or switch to Dot, to mark a tile with no lamp. Slide to dot many.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = lightUpBox(); val tapped = t > .9f; val held = t > 2.1f; val slid = smooth(t, 2.5f, 3.3f)
        lightUpMini(ink, lightUpSample { if (tapped && it == 1) LightUp.LAMP else if (held && it == 6) LightUp.DOT else if (slid > 0f && it in listOf(22, 23).take((slid * 2).toInt() + 1)) LightUp.DOT else 0 }, u, o) { mid ->
            val a = when { t < 1.5f -> mid(1); t < 2.4f -> mid(6); else -> mid(22) + (mid(23) - mid(22)) * slid }; drawFinger(a + Offset(u * .12f, u * .25f), u * 1.1f, 1f, pressed = t in .7f..1.1f || t in 1.7f..2.3f || t in 2.5f..3.4f)
        }
        lightUpCaption(ink, if (slid > 0f) "slide: dot many" else if (held) "hold: dot" else "tap: lamp")
    }
)
