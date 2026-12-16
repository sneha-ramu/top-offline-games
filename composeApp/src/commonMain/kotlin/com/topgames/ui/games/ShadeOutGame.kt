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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import com.topgames.core.games.ShadeOut
import com.topgames.core.games.ShadeOutState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Shade Out: ivory number tiles on a cherry lacquer tray. Ink the repeats away; the white tiles must stay joined.

@Composable
internal fun ShadeOutGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<ShadeOutState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.numbers.size == it.n * it.n }
        PreparePuzzle(session, saved, {
            if (endless) ShadeOut.new(level, Random.nextInt(1, Int.MAX_VALUE), true, shadeOutSize(prefs)) else if (state.dailyModeActive) ShadeOut.new(level, currentEpochDay().toInt() * 31 + 151, size = 9) else ShadeOut.new(level, levelSeed(level, 151))
        }) { ShadeOutTable(game, state, store, prefs, endless, it) }
    }
}
private fun shadeOutSize(prefs: PuzzlePrefs) = listOf(5, 7, 9, 10, 12)[prefs.number("size", 1).coerceIn(0, 4)]

@Composable
private fun ShadeOutTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: ShadeOutState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<ShadeOutState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val ring = prefs.on("ring", false); val showClash = prefs.on("clash", true)
    var keeping by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var under by remember(session) { mutableStateOf<Int?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardPx by remember(session) { mutableStateOf(1f) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val ink = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = shadeOutSize(prefs); ahead.prepare(z) { ShadeOut.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val clash = remember(now.cells, showClash) { if (showClash) ShadeOut.clashes(now) else emptySet() }
    val repeats = remember(now.cells) { ShadeOut.repeats(now) }; val startRepeats = remember(now.numbers) { ShadeOut.repeats(now.copy(cells = List(now.n * now.n) { 0 })).coerceAtLeast(1) }

    suspend fun next(done: Int, points: Int) {
        val z = shadeOutSize(prefs); val f = ahead.take(z) { ShadeOut.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); hint = null; cursor = null; fresh = emptySet(); finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun spot(i: Int): Offset { val pad = boardPx * ShadeOutTray.PAD; val u = (boardPx - 2 * pad) / now.n; return Offset(pad + (i % now.n + .5f) * u, pad + (i / now.n + .5f) * u) }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null; cursor = null
        scope.launch {
            delay(300); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(150) } }
            launch { wave.run(from, now.n, step = .06f) }
            launch { for (i in now.cells.indices.filter { now.cells[it] != ShadeOut.SHADE }.shuffled().take(14)) { sparks.burst(spot(i), ShadeOutTray.sparks.random(), boardPx / now.n, 6, .7f); delay(70) } }
            delay(1500)
            if (endless) { val points = now.points + ShadeOut.score(now); store.updateVaultBestScore(game, points); cheer = listOf("All clear!", "No repeats!", "Neatly shaded!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, ShadeOut.score(now), "Level ${now.level} done!", ShadeOut.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (ShadeOut.won(now)) { delay(700); finish(0) } }

    fun after(before: ShadeOutState, at: Int, sound: Boolean = true) {
        hint = null
        if (ShadeOut.won(now)) { finish(at); return }
        val bad = ShadeOut.clashes(now) - ShadeOut.clashes(before)
        if (bad.isNotEmpty() && showClash) { scope.launch { delay(80); store.playClip("sugar_no.wav", gain = .35f); shake.snapTo(1f); shake.animateTo(0f, tween(520)) } }
        else if (sound && ShadeOut.repeats(now) < ShadeOut.repeats(before)) scope.launch { delay(90); store.playClip("glass_clink_chime.wav", ((1f - ShadeOut.repeats(now) / startRepeats.toFloat()) * 12).toInt(), .4f) }
    }
    /** What a touch does: [keep] rings the square, else shades it; the same again clears it. [force] paints that value. */
    fun act(i: Int, keep: Boolean, force: Int? = null) {
        if (finished) return
        val want = force ?: (if (keep) ShadeOut.KEEP else ShadeOut.SHADE).let { if (now.cells[i] == it) ShadeOut.OPEN else it }
        if (now.cells[i] == want) return
        val change = HashMap<Int, Int>(); change[i] = want
        if (want == ShadeOut.SHADE && ring) for (j in ShadeOut.board(now).sides[i]) if (now.cells[j] == ShadeOut.OPEN) change[j] = ShadeOut.KEEP
        val before = now; now = ShadeOut.set(now, change); if (now === before) return
        fresh = change.keys; scope.launch { ink.snapTo(0f); ink.animateTo(1f, tween(330)) }
        when (want) { ShadeOut.SHADE -> { store.playClip("domino_click_2.wav", gain = .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; ShadeOut.KEEP -> store.playClip("paper_pencil_tap.wav", 4, .5f); else -> store.playClip("eraser_swish.wav", gain = .4f) }
        after(before, i)
    }
    fun askHint() { if (finished) return; val h = ShadeOut.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now; now = ShadeOut.follow(now, h); fresh = h.at; scope.launch { ink.snapTo(0f); ink.animateTo(1f, tween(330)) }
        store.playClip(if (h.wrong) "eraser_swish.wav" else if (h.put == ShadeOut.SHADE) "domino_click_2.wav" else "paper_pencil_tap.wav", 4, .6f); after(before, h.at.first()) }
    fun change(to: ShadeOutState) { if (finished || to == now) return; val before = now; now = to; fresh = emptySet(); store.playClip("eraser_swish.wav", gain = .45f); after(before, 0, false) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0; val n = now.n
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / n + go.second).coerceIn(0, n - 1) * n + (c % n + go.first).coerceIn(0, n - 1); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { act(c, keeping); true }
            (k == Key.X || k == Key.O) && cursor != null -> { act(c, true); true }
            k == Key.Z || k == Key.U -> { change(ShadeOut.undo(now)); true }
            k == Key.Y -> { change(ShadeOut.redo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || cursor != null) -> { hint = null; cursor = null; true }
            else -> false
        }
    }) { low ->
        val n = now.n
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's tiles" else "Level ${now.level}  ·  ${ShadeOut.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "Solved!" else if (clash.isNotEmpty()) "A rule is broken" else if (repeats == 0) "No repeats left" else "$repeats repeat${if (repeats == 1) "" else "s"} left", 1f - repeats / startRepeats.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Fix it" else if (hint?.put == ShadeOut.SHADE) "Shade it" else "Keep white", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(keeping, "Shade", "Keep", if (low) 48.dp else 56.dp, { keeping = it; store.playTap() }) { right -> val c = center; val r = size.minDimension * .34f
                            if (right) { drawCircle(ShadeOutTray.ivory, r, c); drawCircle(ShadeOutTray.jade, r * .78f, c, style = Stroke(r * .2f)) }
                            else { drawRoundRect(ShadeOutTray.inkTop, c - Offset(r, r), Size(2 * r, 2 * r), CornerRadius(r * .35f)); drawRoundRect(Color.White.copy(alpha = .25f), c - Offset(r * .7f, r * .75f), Size(r * 1.1f, r * .3f), CornerRadius(r * .15f)) } }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(ShadeOut.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(ShadeOut.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.cells.any { it != 0 }) { change(ShadeOut.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val actNow by rememberUpdatedState { i: Int, other: Boolean, force: Int? -> cursor = null; act(i, keeping != other, force) }; val nowNow by rememberUpdatedState(now); val keepNow by rememberUpdatedState(keeping)
            ShadeOutBoard(ShadeOutView(now, clash, under, cursor, hint, fresh, { ink.value }, { shake.value }, { glow.value }, { rise.value }, wave),
                Modifier.fillMaxSize().onSizeChanged { boardPx = it.width.toFloat() }.semantics { contentDescription = "Shade Out board, $n by $n numbers. $repeats repeats left." }.pointerInput(session, n) {
                    fun cell(p: Offset): Int { val pad = size.width * ShadeOutTray.PAD; val u = (size.width - 2 * pad) / n; return ((p.y - pad) / u).toInt().coerceIn(0, n - 1) * n + ((p.x - pad) / u).toInt().coerceIn(0, n - 1) }
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val start = cell(down.position); under = start; val second = currentEvent.buttons.isSecondaryPressed
                        var held = second; var painting: Int? = null; val seen = mutableSetOf(start); val until = down.uptimeMillis + 380L; var clock = down.uptimeMillis
                        if (second) { under = null; actNow(start, true, null) }
                        while (true) {
                            val e = if (held || painting != null) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { held = true; under = null; actNow(start, true, null); continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break
                            val i = cell(e.changes.first().position)
                            if (i != start && painting == null && !held) { val want = (if (keepNow) ShadeOut.KEEP else ShadeOut.SHADE).let { if (nowNow.cells[start] == it) ShadeOut.OPEN else it }; painting = want; under = null; actNow(start, false, want) }
                            // Sliding paints the same thing over every square it passes.
                            if (painting != null && seen.add(i)) actNow(i, false, painting)
                        }
                        under = null; if (painting == null && !held) actNow(start, false, null)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Ring the neighbours", "Shading a square rings the squares beside it, as they must stay white.", ring) { prefs.set("ring", it) }
            SwitchRow("Show broken rules", "Touching shades, two rings on one number, or white cut apart turn red.", showClash) { prefs.set("clash", it) }
            if (endless) ChoiceRow("How big?", "Starts a new board", listOf("5 by 5", "7 by 7", "9 by 9", "10 by 10", "12 by 12"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
        }
    }
}

// ==================== IVORY AND LACQUER ====================

private object ShadeOutTray {
    const val PAD = .035f
    val sparks = listOf(Color(0xFFFFE6A8), Color(0xFFFFF7E8), Color(0xFF9FE3C8), Color(0xFFFFC970))
    val lacquer get() = if (Look.dark) Color(0xFF5A1622) else Color(0xFF9A2B35)
    val lacquerLow get() = if (Look.dark) Color(0xFF320A12) else Color(0xFF6A1622)
    val gold = Color(0xFFE6B95C)
    val ivory = Color(0xFFFFF8EA)
    val ivoryLow = Color(0xFFEBD8BA)
    val ivoryEdge = Color(0xFFC9AE88)
    val number = Color(0xFF3A2638)
    val inkTop = Color(0xFF2E3A63)
    val inkLow = Color(0xFF161C36)
    val jade = Color(0xFF2B9C78)
    val wrong = Color(0xFFE2385A)
}

private class ShadeOutView(val s: ShadeOutState, val clash: Set<Int>, val under: Int?, val cursor: Int?, val hint: LogicHint?, val fresh: Set<Int>, val ink: () -> Float, val shake: () -> Float, val glow: () -> Float, val rise: () -> Float, val wave: BoardWave)

/** The lacquer tray with its gold line, drawn once per size. */
private fun DrawScope.shadeOutDrawTray(radius: Float) {
    val r = CornerRadius(radius); val t = size.width * ShadeOutTray.PAD
    for (k in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(0f, t * .25f * k), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(ShadeOutTray.lacquer, Color.White, .18f), ShadeOutTray.lacquer, ShadeOutTray.lacquerLow), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), Color.Transparent), 0f, size.height * .25f), Offset(t * .3f, t * .2f), Size(size.width - t * .6f, size.height * .25f), CornerRadius(radius * .9f))
    drawRoundRect(ShadeOutTray.gold.copy(alpha = .85f), Offset(t * .45f, t * .45f), Size(size.width - t * .9f, size.height - t * .9f), CornerRadius(radius * .8f), style = Stroke(t * .12f))
    drawRoundRect(ShadeOutTray.lacquerLow.copy(alpha = .8f), Offset(t * .8f, t * .8f), Size(size.width - t * 1.6f, size.height - t * 1.6f), CornerRadius(radius * .6f))
}

/** One tile: ivory with a bevel, or pressed down and inked. [inked] 0..1 is how far the ink has spread. */
private fun DrawScope.shadeOutDrawTile(ink: PuzzleInk, c: Offset, u: Float, number: Int, inked: Float, ringed: Float, bad: Boolean, lift: Float, alpha: Float) {
    val h = u * .44f; val r = CornerRadius(u * .16f); val top = c - Offset(h, h) - Offset(0f, lift * u * .2f); val sz = Size(2 * h, 2 * h); val foot = u * .055f
    drawRoundRect(Color.Black.copy(alpha = .28f * alpha), top + Offset(0f, foot * 1.2f), sz, r)
    drawRoundRect(ShadeOutTray.ivoryEdge, top + Offset(0f, foot * (1f - inked * .6f)), sz, r, alpha = alpha)
    val face = top + Offset(0f, inked * foot * .6f)
    drawRoundRect(Brush.linearGradient(listOf(ShadeOutTray.ivory, ShadeOutTray.ivoryLow), face, face + Offset(sz.width, sz.height)), face, Size(sz.width, sz.height - foot * .3f), r, alpha = alpha)
    if (inked > 0f) {
        val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(face.x, face.y, face.x + sz.width, face.y + sz.height - foot * .3f, r)) }
        clipPath(shape) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(ShadeOutTray.inkTop, ShadeOutTray.inkLow), face + Offset(sz.width * .35f, sz.height * .3f), sz.width * 1.1f), sz.width * .78f * inked, face + Offset(sz.width / 2, sz.height / 2), alpha = alpha) }
    }
    drawRoundRect(Color.White.copy(alpha = (.65f - .5f * inked) * alpha), face + Offset(h * .18f, h * .12f), Size(sz.width - h * .36f, h * .14f), CornerRadius(h * .07f))
    val mid = face + Offset(h, h - foot * .15f)
    if (ringed > 0f) drawCircle(ShadeOutTray.jade, h * .70f * (.7f + .3f * ringed), mid, style = Stroke(h * .11f), alpha = ringed * alpha)
    if (bad) drawRoundRect(ShadeOutTray.wrong, face - Offset(u * .02f, u * .02f), Size(sz.width + u * .04f, sz.height + u * .04f), CornerRadius(r.x * 1.2f), style = Stroke(u * .05f), alpha = alpha)
    with(ink) { word("$number", mid, h * 1.05f, lerp(ShadeOutTray.number, Color(0xFF8E9BC6), inked), FontWeight.Black, alpha * (1f - .45f * inked)) }
}

@Composable
private fun ShadeOutBoard(v: ShadeOutView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { shadeOutDrawTray(size.width * .045f) } }) { } }
    Canvas(modifier) {
        val n = s.n; val pad = size.width * ShadeOutTray.PAD; val u = (size.width - 2 * pad) / n; val up = v.rise(); val hh = v.hint; val sh = v.shake()
        fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
        val fresh = v.fresh; val k = v.ink()
        for (i in s.cells.indices) {
            val c = mid(i); val far = (i % n + i / n) / (2f * n); val a = ((up * 1.6f - far * .6f)).coerceIn(0f, 1f); if (a <= 0f) continue
            val st = s.cells[i]; val now = if (i in fresh) k else 1f
            val inked = if (st == ShadeOut.SHADE) now else if (i in fresh && st != ShadeOut.SHADE) 0f else 0f
            val ringed = if (st == ShadeOut.KEEP) now else 0f
            val jiggle = if (i in v.clash && sh > 0f) sin(sh * 24f) * sh * u * .05f else 0f
            translate(jiggle, 0f) { shadeOutDrawTile(ink, c, u, s.numbers[i], inked, ringed, i in v.clash, v.wave.lift(i), a) }
        }
        if (hh != null) { val g = v.glow()
            for (i in hh.because) drawCircle(Color.White, u * .40f, mid(i), style = Stroke(u * .05f), alpha = .35f + .3f * g)
            for (i in hh.at) { val col = if (hh.wrong) ShadeOutTray.wrong else if (hh.put == ShadeOut.SHADE) Color(0xFF5B6FD8) else ShadeOutTray.jade
                drawRoundRect(col, mid(i) - Offset(u * .47f, u * .47f), Size(u * .94f, u * .94f), CornerRadius(u * .2f), style = Stroke(u * .07f), alpha = .45f + .55f * g)
                if (!hh.wrong && hh.put == ShadeOut.SHADE) drawRoundRect(col, mid(i) - Offset(u * .44f, u * .44f), Size(u * .88f, u * .88f), CornerRadius(u * .18f), alpha = .22f * g) }
        }
        v.under?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .18f), alpha = .35f) }
        v.cursor?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .09f)); drawRoundRect(ShadeOutTray.number, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .03f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small tray of [n] by [rows] tiles. [state] gives each tile 0 open, 1 shaded, 2 ringed; [bad] tiles show red. */
private fun DrawScope.shadeOutMini(ink: PuzzleInk, n: Int, nums: List<Int>, state: (Int) -> Int, u: Float, o: Offset, bad: Set<Int> = emptySet(), inkK: (Int) -> Float = { 1f }, extra: DrawScope.(mid: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val rows = nums.size / n; val w = n * u / (1 - 2 * ShadeOutTray.PAD); val pad = w * ShadeOutTray.PAD; val hgt = rows * u + 2 * pad
    val old = drawContext.size; drawContext.size = Size(w, hgt); shadeOutDrawTray(w * .045f); drawContext.size = old
    fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
    for (i in nums.indices) { val st = state(i); shadeOutDrawTile(ink, mid(i), u, nums[i], if (st == 1) inkK(i) else 0f, if (st == 2) 1f else 0f, i in bad, 0f, 1f) }
    extra(::mid)
}
private fun DrawScope.shadeOutBox(cols: Int, rows: Int): Pair<Float, Offset> { val u = minOf(size.width * .62f / cols, size.height * .58f / rows) * (1 - 2 * ShadeOutTray.PAD); val w = cols * u / (1 - 2 * ShadeOutTray.PAD); val hgt = rows * u + w * 2 * ShadeOutTray.PAD; return u to Offset((size.width - w) / 2, size.height * .06f + (size.height * .64f - hgt) / 2) }
private fun DrawScope.shadeOutCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .065f), Size(size.width * .68f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .056f, Look.Ink, FontWeight.Black) } }

/** A 4 by 4 example: 2 3 2 4 / 1 2 4 3 / 4 4 3 1 / 3 1 1 2, with the squares 2, 9 and 14 shaded. */
private val ShadeOutSampleNums = listOf(2, 3, 2, 4, 1, 2, 4, 3, 4, 4, 3, 1, 3, 1, 1, 2)
private val ShadeOutSampleShade = setOf(2, 9, 14)

internal val ShadeOutCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width, size.height) * .80f / 4f * (1 - 2 * ShadeOutTray.PAD); val w = 4 * u / (1 - 2 * ShadeOutTray.PAD)
    shadeOutMini(PuzzleInk(m), 4, ShadeOutSampleNums, { if (it in ShadeOutSampleShade) 1 else 0 }, u, Offset((size.width - w) / 2, (size.height - w) / 2))
}

internal val ShadeOutGuide = listOf(
    GuidePage("No repeats in a line", "Shade squares until no number shows twice in a row or column.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = shadeOutBox(4, 4); val k = smooth(t, .8f, 1.3f); val k2 = smooth(t, 1.8f, 2.3f)
        shadeOutMini(ink, 4, ShadeOutSampleNums, { if (it == 2 && k > 0f || it == 9 && k2 > 0f) 1 else 0 }, u, o, inkK = { if (it == 2) k else k2 }) { mid -> if (k < 1f) for (i in listOf(0, 2)) drawCircle(Color(0xFFFFC94A), u * .46f, mid(i), style = Stroke(u * .06f), alpha = 1f - k) }
        shadeOutCaption(ink, if (k2 >= 1f) "no more repeats" else "two 2s in a row")
    },
    GuidePage("Shades never touch", "Two shaded squares may meet at a corner, but never side by side.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = shadeOutBox(4, 4); val wrong = t in 1f..2.2f
        shadeOutMini(ink, 4, ShadeOutSampleNums, { if (it == 2 || it == 14 || it == (if (wrong) 13 else 9)) 1 else 0 }, u, o, bad = if (wrong) setOf(13, 14) else emptySet())
        shadeOutCaption(ink, if (wrong) "side by side: no" else "corners are fine")
    },
    GuidePage("White stays joined", "The white squares must form one piece. Shade only to take a repeat away.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = shadeOutBox(4, 4); val k = smooth(t, .3f, 2.6f)
        shadeOutMini(ink, 4, ShadeOutSampleNums, { if (it in ShadeOutSampleShade) 1 else 0 }, u, o) { mid ->
            val path = listOf(0, 1, 5, 4, 8, 12, 13, 12, 8, 4, 5, 6, 7, 3, 7, 11, 10, 11, 15); val upTo = (k * (path.size - 1)); val p = Path()
            for (j in 0..upTo.toInt().coerceAtMost(path.size - 1)) { val c = mid(path[j]); if (j == 0) p.moveTo(c.x, c.y) else p.lineTo(c.x, c.y) }
            drawPath(p, ShadeOutTray.jade.copy(alpha = .75f), style = Stroke(u * .14f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        shadeOutCaption(ink, if (k >= 1f) "all in one piece" else "one white path")
    },
    GuidePage("Tap, hold or slide", "Tap to shade. Hold, or switch to Keep, to ring a square that stays white.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = shadeOutBox(4, 4); val tapped = t > .9f; val held = t > 2.3f
        shadeOutMini(ink, 4, ShadeOutSampleNums, { if (it == 2 && tapped) 1 else if (tapped && (it == 3 || it == 1 || it == 6) || held && it == 10) 2 else 0 }, u, o, inkK = { smooth(t, .9f, 1.2f) }) { mid ->
            val a = if (t < 1.6f) mid(2) else mid(10); drawFinger(a + Offset(u * .12f, u * .25f), u * 1.1f, 1f, pressed = t in .7f..1.1f || t in 1.9f..2.4f)
        }
        shadeOutCaption(ink, if (held) "hold: keep white" else "tap: shade")
    }
)
