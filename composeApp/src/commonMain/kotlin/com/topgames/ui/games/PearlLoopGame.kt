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
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.PearlLoop
import com.topgames.core.games.PearlLoopState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Pearl Loop: a jeweller's tray of tufted velvet. Thread one gold chain through every pearl.

@Composable
internal fun PearlLoopGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<PearlLoopState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.pearls.size == it.n * it.n && it.lines.size == 2 * it.n * (it.n - 1) }
        PreparePuzzle(session, saved, {
            if (endless) PearlLoop.new(level, Random.nextInt(1, Int.MAX_VALUE), true, pearlLoopSize(prefs)) else if (state.dailyModeActive) PearlLoop.new(level, currentEpochDay().toInt() * 53 + 191, size = 7) else PearlLoop.new(level, levelSeed(level, 191))
        }) { PearlLoopTable(game, state, store, prefs, endless, it) }
    }
}
private fun pearlLoopSize(prefs: PuzzlePrefs) = listOf(6, 7, 8, 10)[prefs.number("size", 1).coerceIn(0, 3)]

@Composable
private fun PearlLoopTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: PearlLoopState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<PearlLoopState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val showClash = prefs.on("clash", true); val glowHappy = prefs.on("happy", true)
    var crossing by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardPx by remember(session) { mutableStateOf(1f) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val pop = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val shine = remember(session) { Animatable(0f) }
    val sheen by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = LinearEasing)))
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = pearlLoopSize(prefs); ahead.prepare(z) { PearlLoop.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val clash = remember(now.lines, showClash) { if (showClash) PearlLoop.clashes(now) else emptySet() }
    val happy = remember(now.lines) { PearlLoop.happy(now) }; val pearls = remember(now.pearls) { now.pearls.count { it != 0 } }
    val drawn = now.lines.count { it == PearlLoop.LINE }; val need = remember(now.answer) { now.answer.count { it == 1 } }

    suspend fun next(done: Int, points: Int) {
        val z = pearlLoopSize(prefs); val f = ahead.take(z) { PearlLoop.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); hint = null; cursor = null; fresh = emptySet(); shine.snapTo(0f); finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun mid(i: Int): Offset { val pad = boardPx * PearlLoopVelvet.PAD; val u = (boardPx - 2 * pad) / now.n; return Offset(pad + (i % now.n + .5f) * u, pad + (i / now.n + .5f) * u) }
    fun finish() {
        if (finished) return
        finished = true; hint = null; cursor = null
        scope.launch {
            delay(250); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..6) { store.playClip("chime_metal_${listOf(1, 3, 5, 6, 8, 5, 8)[k]}.wav", gain = .55f); delay(130) } }
            launch { shine.snapTo(0f); shine.animateTo(1f, tween(1800, easing = LinearEasing)) }
            launch { val b = PearlLoop.board(now); for (i in b.pearlCells.shuffled()) { sparks.burst(mid(i), PearlLoopVelvet.sparks.random(), boardPx / now.n, 8, .75f); delay(70) } }
            delay(1700)
            if (endless) { val points = now.points + PearlLoop.score(now); store.updateVaultBestScore(game, points); cheer = listOf("Strung!", "A perfect strand!", "Lovely necklace!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, PearlLoop.score(now), "Level ${now.level} done!", PearlLoop.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (PearlLoop.won(now)) { delay(700); finish() } }

    fun after(before: PearlLoopState) {
        hint = null
        if (PearlLoop.won(now)) { finish(); return }
        val bad = PearlLoop.clashes(now) - PearlLoop.clashes(before)
        if (bad.isNotEmpty() && showClash) scope.launch { delay(80); store.playClip("sugar_no.wav", gain = .35f); shake.snapTo(1f); shake.animateTo(0f, tween(520)) }
    }
    /** Marks an edge the way the chosen mode says, or takes the mark away if it is already there. [v] paints that value. */
    fun touchEdge(e: Int, v: Int? = null, other: Boolean = false) {
        if (finished) return
        val want = v ?: (if (crossing != other) PearlLoop.CROSS else PearlLoop.LINE).let { if (now.lines[e] == it) PearlLoop.OPEN else it }
        val before = now; now = PearlLoop.set(now, mapOf(e to want)); if (now === before) return
        fresh = setOf(e); scope.launch { pop.snapTo(0f); pop.animateTo(1f, tween(420)) }
        when (want) { PearlLoop.LINE -> store.playClip("chime_metal_${2 + (now.lines.count { it == PearlLoop.LINE } % 6)}.wav", gain = .3f); PearlLoop.CROSS -> store.playClip("paper_pencil_tap.wav", -3, .35f); else -> store.playClip("eraser_swish.wav", gain = .35f) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); after(before)
    }
    fun askHint() { if (finished) return; val h = PearlLoop.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now; now = PearlLoop.follow(now, h); fresh = h.at; scope.launch { pop.snapTo(0f); pop.animateTo(1f, tween(420)) }
        store.playClip(if (h.wrong) "eraser_swish.wav" else if (h.put == PearlLoop.LINE) "chime_metal_4.wav" else "paper_pencil_tap.wav", gain = .5f); after(before) }
    fun change(to: PearlLoopState) { if (finished || to == now) return; val before = now; now = to; fresh = emptySet(); store.playClip("eraser_swish.wav", gain = .45f); after(before) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val c = cursor ?: 0; val n = now.n; val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null && e.isShiftPressed && cursor != null -> {
                // Shift and an arrow draws from the cursor that way, and moves along with it.
                val d = when (go) { 1 to 0 -> 0; 0 to 1 -> 1; -1 to 0 -> 2; else -> 3 }; val edge = PearlLoop.board(now).out[c][d]
                if (edge >= 0) { touchEdge(edge); cursor = PearlLoop.board(now).step(c, d) }; true }
            go != null -> { cursor = if (cursor == null) 0 else (c / n + go.second).coerceIn(0, n - 1) * n + (c % n + go.first).coerceIn(0, n - 1); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y -> { change(PearlLoop.redo(now)); true }
            k == Key.Z || k == Key.U -> { change(PearlLoop.undo(now)); true }
            k == Key.X || k == Key.Spacebar -> { crossing = !crossing; true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || cursor != null) -> { hint = null; cursor = null; true }
            else -> false
        }
    }) { low ->
        val n = now.n
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's strand" else "Level ${now.level}  ·  ${PearlLoop.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "Solved!" else if (clash.isNotEmpty()) "A rule is broken" else "${happy.size} of $pearls pearls strung", (drawn / need.toFloat()).coerceAtMost(1f), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it away" else if (hint?.put == PearlLoop.LINE) "Draw it" else "Cross it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(crossing, "Chain", "Cross", if (low) 46.dp else 54.dp, { crossing = it; store.playTap() }) { right ->
                            val c = center; val r = size.minDimension * .3f
                            if (right) { val col = if (Look.dark) Color(0xFFE6C9D8) else Color(0xFF7A4A62); drawLine(col, c - Offset(r, r) * .6f, c + Offset(r, r) * .6f, r * .26f, StrokeCap.Round); drawLine(col, c + Offset(-r, r) * .6f, c + Offset(r, -r) * .6f, r * .26f, StrokeCap.Round) }
                            else { pearlLoopChain(c - Offset(r * 1.3f, 0f), c + Offset(r * 1.3f, 0f), r * 2.2f, 1f, 0f); pearlLoopPearl(c, r * 1.5f, PearlLoop.WHITE, 1f, 0f) }
                        }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(PearlLoop.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(PearlLoop.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.lines.any { it != 0 }) { change(PearlLoop.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val touchNow by rememberUpdatedState(::touchEdge); val nowNow by rememberUpdatedState(now)
            PearlLoopBoard(PearlLoopView(now, clash, if (glowHappy) happy else emptySet(), cursor, hint, fresh, { pop.value }, { shake.value }, { glow.value }, { rise.value }, { shine.value }, { sheen }),
                Modifier.fillMaxSize().onSizeChanged { boardPx = it.width.toFloat() }.semantics { contentDescription = "Pearl Loop board, $n by $n squares, $pearls pearls, ${happy.size} strung." }.pointerInput(session, n) {
                    val b = PearlLoop.board(nowNow)
                    fun pad() = size.width * PearlLoopVelvet.PAD
                    fun u() = (size.width - 2 * pad()) / n
                    fun cellAt(p: Offset): Int { val u = u(); return ((p.y - pad()) / u).toInt().coerceIn(0, n - 1) * n + ((p.x - pad()) / u).toInt().coerceIn(0, n - 1) }
                    /** The square whose middle is near the point, so a slide only counts once it reaches the next middle. */
                    fun nearMiddle(p: Offset): Int? { val i = cellAt(p); val u = u(); val c = Offset(pad() + (i % n + .5f) * u, pad() + (i / n + .5f) * u); return if (abs(p.x - c.x) < u * .36f && abs(p.y - c.y) < u * .36f) i else null }
                    /** The edge nearest a point, if the point is close enough to its middle. */
                    fun edgeAt(p: Offset): Int? { val u = u(); val i = cellAt(p); val c = Offset(pad() + (i % n + .5f) * u, pad() + (i / n + .5f) * u)
                        val best = (0 until 4).filter { b.out[i][it] >= 0 }.minByOrNull { d -> val m = c + Offset(listOf(.5f, 0f, -.5f, 0f)[d] * u, listOf(0f, .5f, 0f, -.5f)[d] * u); (m - p).getDistance() } ?: return null
                        val m = c + Offset(listOf(.5f, 0f, -.5f, 0f)[best] * u, listOf(0f, .5f, 0f, -.5f)[best] * u); return if ((m - p).getDistance() < u * .45f) b.out[i][best] else null }
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val second = currentEvent.buttons.isSecondaryPressed
                        var at = nearMiddle(down.position) ?: cellAt(down.position); var moved = false; var paint: Int? = null; val until = down.uptimeMillis + 380L; var clock = down.uptimeMillis; var held = second
                        if (second) { edgeAt(down.position)?.let { touchNow(it, null, true) } }
                        while (true) {
                            val e = if (held || moved) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { held = true; edgeAt(down.position)?.let { touchNow(it, null, true) }; continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break
                            if (held) continue
                            // Sliding from middle to middle draws the chain between them (or takes it away, or crosses it in Cross mode).
                            val to = nearMiddle(e.changes.first().position) ?: continue; if (to == at) continue
                            val d = (0 until 4).firstOrNull { b.step(at, it) == to }
                            if (d != null) { val edge = b.out[at][d]; moved = true
                                val v = paint ?: (if (crossing) PearlLoop.CROSS else PearlLoop.LINE).let { w -> if (nowNow.lines[edge] == w) PearlLoop.OPEN else w }.also { paint = it }; touchNow(edge, v, false) }
                            at = to
                        }
                        if (!moved && !held) edgeAt(down.position)?.let { touchNow(it, null, false) }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Glow strung pearls", "A pearl glows softly once the chain keeps its rule.", glowHappy) { prefs.set("happy", it) }
            SwitchRow("Show broken rules", "Pearls whose rule is broken, and squares with a branching chain, turn red.", showClash) { prefs.set("clash", it) }
            if (endless) ChoiceRow("How big?", "Starts a new tray", listOf("6 by 6", "7 by 7", "8 by 8", "10 by 10"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
        }
    }
}

// ==================== VELVET, GOLD AND PEARLS ====================

private object PearlLoopVelvet {
    const val PAD = .045f
    val sparks = listOf(Color(0xFFFFF3D6), Color(0xFFFFE08A), Color(0xFFF7D9E6), Color(0xFFFFFFFF))
    val velvet get() = if (Look.dark) Color(0xFF2A1638) else Color(0xFF7A2848)
    val velvetLow get() = if (Look.dark) Color(0xFF170B22) else Color(0xFF4E1530)
    val velvetHigh get() = if (Look.dark) Color(0xFF3E2352) else Color(0xFF9B3A60)
    val brass = Color(0xFFD9B25A)
    val brassLow = Color(0xFF8C6A2A)
    val gold = Color(0xFFF2CB62)
    val goldLow = Color(0xFF9A7420)
    val ok = Color(0xFFB8F0C8)
    val wrong = Color(0xFFFF4D6D)
}

private class PearlLoopView(val s: PearlLoopState, val clash: Set<Int>, val happy: Set<Int>, val cursor: Int?, val hint: LogicHint?, val fresh: Set<Int>, val pop: () -> Float, val shake: () -> Float, val glow: () -> Float, val rise: () -> Float, val shine: () -> Float, val sheen: () -> Float)

/** A gold chain from [a] to [b], [u] the square size; [glint] 0..1 runs a bright spot along it. */
private fun DrawScope.pearlLoopChain(a: Offset, b: Offset, u: Float, alpha: Float, glint: Float, tint: Color? = null) {
    val w = u * .13f
    drawLine(Color.Black.copy(alpha = .28f * alpha), a + Offset(0f, w * .5f), b + Offset(0f, w * .5f), w * 1.15f, StrokeCap.Round)
    drawLine(tint ?: PearlLoopVelvet.goldLow, a, b, w * 1.1f, StrokeCap.Round, alpha = alpha)
    drawLine(tint?.let { lerp(it, Color.White, .3f) } ?: PearlLoopVelvet.gold, a, b, w * .7f, StrokeCap.Round, alpha = alpha)
    // Little links along the chain.
    val links = 4; for (k in 1 until links) { val p = a + (b - a) * (k / links.toFloat()); drawCircle(PearlLoopVelvet.goldLow, w * .42f, p, alpha = .55f * alpha); drawCircle(Color.White, w * .16f, p - Offset(w * .12f, w * .12f), alpha = .6f * alpha) }
    if (glint > 0f) { val p = a + (b - a) * glint; drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .9f * alpha), Color.Transparent), p, w * 1.6f), w * 1.6f, p) }
}

/** A pearl: [kind] 1 white, 2 black. [sheen] turns its sheen slowly. */
private fun DrawScope.pearlLoopPearl(c: Offset, size: Float, kind: Int, alpha: Float, sheen: Float) {
    val r = size * .3f
    drawOval(Color.Black.copy(alpha = .35f * alpha), c + Offset(-r * .95f, r * .55f), Size(r * 1.9f, r * .8f))
    if (kind == PearlLoop.WHITE) {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFF6EEE4), Color(0xFFD9CBBE), Color(0xFFB8A89C)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c, alpha = alpha)
        val tint = lerp(Color(0xFFFFD6E8), Color(0xFFD6ECFF), (sin(sheen * 2 * PI.toFloat()) + 1) / 2)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(tint.copy(alpha = .55f), Color.Transparent), c + Offset(r * .35f, r * .3f), r * .8f), r, c, alpha = alpha)
    } else {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7D8590), Color(0xFF2E333A), Color(0xFF14171C), Color(0xFF07080A)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c, alpha = alpha)
        val tint = lerp(Color(0xFF5FD3A8), Color(0xFFB07CFF), (sin(sheen * 2 * PI.toFloat()) + 1) / 2)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(tint.copy(alpha = .45f), Color.Transparent), c + Offset(r * .3f, r * .35f), r * .85f), r, c, alpha = alpha)
        drawCircle(Color.White.copy(alpha = .22f * alpha), r * .97f, c, style = Stroke(r * .07f))
    }
    drawCircle(Color.White.copy(alpha = (if (kind == PearlLoop.WHITE) .95f else .7f) * alpha), r * .24f, c - Offset(r * .38f, r * .42f))
    drawCircle(Color.White.copy(alpha = .35f * alpha), r * .1f, c + Offset(r * .45f, r * .1f))
}

/** The jewellery tray: brass rim, satin edge and tufted velvet. */
private fun DrawScope.pearlLoopTray(radius: Float, n: Int) {
    val r = CornerRadius(radius); val t = size.width * PearlLoopVelvet.PAD
    for (k in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .1f), Offset(0f, t * .2f * k), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(PearlLoopVelvet.brass, Color.White, .35f), PearlLoopVelvet.brass, PearlLoopVelvet.brassLow, PearlLoopVelvet.brass), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    val inner = Offset(t * .55f, t * .55f); val innerSize = Size(size.width - t * 1.1f, size.height - t * 1.1f)
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(PearlLoopVelvet.velvetHigh, PearlLoopVelvet.velvet, PearlLoopVelvet.velvetLow), Offset(size.width * .4f, size.height * .3f), size.width * .85f), inner, innerSize, CornerRadius(radius * .6f))
    drawRoundRect(Color.Black.copy(alpha = .35f), inner, innerSize, CornerRadius(radius * .6f), style = Stroke(t * .25f))
    // Tufted buttons at each square's middle and soft folds between them.
    val u = (size.width - 2 * t) / n
    for (y in 0 until n) for (x in 0 until n) { val c = Offset(t + (x + .5f) * u, t + (y + .5f) * u)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent), c, u * .42f), u * .42f, c)
        drawCircle(PearlLoopVelvet.velvetLow, u * .055f, c); drawCircle(Color.White.copy(alpha = .14f), u * .03f, c - Offset(u * .015f, u * .02f)) }
    for (k in 0..n) { val p = t + k * u
        if (k in 1 until n) { drawLine(Color.Black.copy(alpha = .07f), Offset(p, t), Offset(p, size.height - t), u * .05f); drawLine(Color.Black.copy(alpha = .07f), Offset(t, p), Offset(size.width - t, p), u * .05f) } }
}

@Composable
private fun PearlLoopBoard(v: PearlLoopView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark; val n = s.n
    key(dark, n) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { pearlLoopTray(size.width * .045f, n) } }) { } }
    Canvas(modifier) {
        val pad = size.width * PearlLoopVelvet.PAD; val u = (size.width - 2 * pad) / n; val up = v.rise(); val hh = v.hint; val sh = v.shake(); val pop = v.pop(); val shine = v.shine(); val sheen = v.sheen()
        val b = PearlLoop.board(s)
        fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
        fun shown(i: Int): Float { val far = (i % n + i / n) / (2f * n); return (up * 1.6f - far * .6f).coerceIn(0f, 1f) }
        // Crosses: small stitched x's at the middle of an edge.
        for (e in s.lines.indices) if (s.lines[e] == PearlLoop.CROSS) { val (p, q) = b.ends[e]; val c = (mid(p) + mid(q)) / 2f; val r = u * .09f * (if (e in v.fresh) .6f + .4f * pop else 1f)
            val col = if (dark) Color(0xFFE6C9D8) else Color(0xFFF2D4E0)
            drawLine(col.copy(alpha = .75f * shown(p)), c - Offset(r, r), c + Offset(r, r), u * .035f, StrokeCap.Round); drawLine(col.copy(alpha = .75f * shown(p)), c + Offset(-r, r), c + Offset(r, -r), u * .035f, StrokeCap.Round) }
        // The chain. A bright glint runs round it when the loop is done.
        for (e in s.lines.indices) if (s.lines[e] == PearlLoop.LINE) { val (p, q) = b.ends[e]; val a = mid(p); val z = mid(q)
            val grow = if (e in v.fresh) pop else 1f; val c = (a + z) / 2f
            val glint = if (shine > 0f && shine < 1f) ((shine * 3f + (p % n + p / n) * .07f) % 1f) else 0f
            pearlLoopChain(c + (a - c) * grow, c + (z - c) * grow, u, shown(p), glint, if (p in v.clash || q in v.clash) PearlLoopVelvet.wrong.takeIf { (0 until 4).count { d -> b.out[p][d].let { it >= 0 && s.lines[it] == PearlLoop.LINE } } > 2 || (0 until 4).count { d -> b.out[q][d].let { it >= 0 && s.lines[it] == PearlLoop.LINE } } > 2 } else null) }
        // Bends get a round link so corners look smooth.
        for (i in 0 until n * n) { val c = (0 until 4).count { d -> b.out[i][d].let { it >= 0 && s.lines[it] == PearlLoop.LINE } }; if (c >= 1 && s.pearls[i] == 0) { drawCircle(PearlLoopVelvet.goldLow, u * .075f, mid(i), alpha = shown(i)); drawCircle(PearlLoopVelvet.gold, u * .05f, mid(i), alpha = shown(i)) } }
        for (i in b.pearlCells) { val a = shown(i); if (a <= 0f) continue
            val jig = if (i in v.clash && sh > 0f) sin(sh * 24f) * sh * u * .05f else 0f; val c = mid(i) + Offset(jig, 0f)
            if (i in v.happy) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(PearlLoopVelvet.ok.copy(alpha = .45f * a), Color.Transparent), c, u * .55f), u * .55f, c)
            if (i in v.clash) drawCircle(PearlLoopVelvet.wrong, u * .36f, c, style = Stroke(u * .05f), alpha = a)
            pearlLoopPearl(c, u * (.82f + .18f * a), s.pearls[i], a, sheen + i * .13f)
            if (shine > 0f && shine < 1f) drawCircle(Color.White.copy(alpha = .5f * sin(shine * PI.toFloat())), u * .3f, c, style = Stroke(u * .04f)) }
        if (hh != null) { val g = v.glow()
            for (i in hh.because) drawCircle(Color.White, u * .44f, mid(i), style = Stroke(u * .045f), alpha = .3f + .35f * g)
            for (e in hh.at) { val (p, q) = b.ends[e]; val a = mid(p); val z = mid(q); val col = if (hh.wrong) PearlLoopVelvet.wrong else if (hh.put == PearlLoop.LINE) Color(0xFFFFE08A) else Color(0xFF9FC8FF)
                drawLine(col.copy(alpha = .35f + .55f * g), a, z, u * .26f, StrokeCap.Round); if (!hh.wrong && hh.put == PearlLoop.LINE) pearlLoopChain(a, z, u, .4f * g, 0f) } }
        v.cursor?.let { drawCircle(Color.White, u * .4f, mid(it), style = Stroke(u * .07f)); drawCircle(PearlLoopVelvet.velvetLow, u * .4f, mid(it), style = Stroke(u * .025f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A 6 by 6 sample: pearls and the loop through them, as a list of squares in order. */
private val PearlLoopSamplePearls = mapOf(0 to PearlLoop.BLACK, 11 to PearlLoop.BLACK, 9 to PearlLoop.WHITE, 23 to PearlLoop.WHITE, 28 to PearlLoop.WHITE, 31 to PearlLoop.WHITE, 24 to PearlLoop.WHITE)
private val PearlLoopSamplePath = listOf(0, 1, 2, 8, 9, 10, 11, 17, 23, 29, 28, 27, 33, 32, 31, 30, 24, 18, 12, 6, 0)

/** The sample's pearls and the first [k] links of its loop, drawn small. */
private fun DrawScope.pearlLoopMini(path: List<Int>, links: Float, pearls: Map<Int, Int>, u: Float, o: Offset, bad: Set<Int> = emptySet(), sheen: Float = 0f, extra: DrawScope.(mid: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val n = 6; val full = n * u / (1 - 2 * PearlLoopVelvet.PAD); val pad = full * PearlLoopVelvet.PAD
    val old = drawContext.size; drawContext.size = Size(full, full); pearlLoopTray(full * .045f, n); drawContext.size = old
    fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
    val whole = links.toInt()
    for (k in 0 until minOf(whole, path.size - 1)) pearlLoopChain(mid(path[k]), mid(path[k + 1]), u, 1f, 0f)
    if (whole < path.size - 1 && links > whole) pearlLoopChain(mid(path[whole]), mid(path[whole]) + (mid(path[whole + 1]) - mid(path[whole])) * (links - whole), u, 1f, 0f)
    for ((i, kind) in pearls) { if (i in bad) drawCircle(PearlLoopVelvet.wrong, u * .36f, mid(i), style = Stroke(u * .05f)); pearlLoopPearl(mid(i), u, kind, 1f, sheen + i * .1f) }
    extra(::mid)
}
private fun DrawScope.pearlLoopBox(): Pair<Float, Offset> { val u = minOf(size.width * .62f, size.height * .58f) / 6f * (1 - 2 * PearlLoopVelvet.PAD); val full = 6 * u / (1 - 2 * PearlLoopVelvet.PAD); return u to Offset((size.width - full) / 2, size.height * .06f + (size.height * .64f - full) / 2) }
private fun DrawScope.pearlLoopCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .36f, size.height * .065f), Size(size.width * .72f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .056f, Look.Ink, FontWeight.Black) } }

internal val PearlLoopCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = minOf(size.width, size.height) * .80f / 6f * (1 - 2 * PearlLoopVelvet.PAD); val full = 6 * u / (1 - 2 * PearlLoopVelvet.PAD)
    pearlLoopMini(PearlLoopSamplePath, PearlLoopSamplePath.size.toFloat(), PearlLoopSamplePearls, u, Offset((size.width - full) / 2, (size.height - full) / 2), sheen = .2f)
}

internal val PearlLoopGuide = listOf(
    GuidePage("One closed chain", "Draw one loop through the middles of the squares. It never branches or crosses itself, and passes every pearl.", 4.2f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = pearlLoopBox(); val k = smooth(t, .3f, 3.3f) * (PearlLoopSamplePath.size - 1)
        pearlLoopMini(PearlLoopSamplePath, k, PearlLoopSamplePearls, u, o, sheen = t / 4f)
        pearlLoopCaption(ink, if (k >= PearlLoopSamplePath.size - 1.01f) "closed: one strand" else "slide to draw")
    },
    GuidePage("Black pearls turn", "On a black pearl the chain turns a corner, then runs straight for at least one more square on both sides.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = pearlLoopBox(); val show = smooth(t, .3f, 1.4f) * 4
        pearlLoopMini(listOf(19, 13, 7, 8, 9), show, mapOf(7 to PearlLoop.BLACK), u, o, sheen = t / 4f) { mid -> if (t > 1.6f) { drawCircle(Color(0xFFFFE08A), u * .5f, mid(7), style = Stroke(u * .05f)) } }
        pearlLoopCaption(ink, if (t > 1.6f) "turn, then two straight" else "a corner on black")
    },
    GuidePage("White pearls go straight", "On a white pearl the chain goes straight through, and turns on the square just before or after it.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = pearlLoopBox(); val wrong = t in 1.5f..2.6f
        val path = if (wrong) listOf(8, 9, 10, 11) else listOf(8, 9, 10, 16)
        pearlLoopMini(path, smooth(t, .2f, 1.2f).let { if (wrong) 3f else it * 3 }, mapOf(9 to PearlLoop.WHITE), u, o, bad = if (wrong) setOf(9) else emptySet(), sheen = t / 4f)
        pearlLoopCaption(ink, if (wrong) "no turn beside it" else "straight, then a turn")
    },
    GuidePage("Tap, hold or slide", "Slide between squares to draw. Tap a link to draw or remove it. Hold, or switch to Cross, to mark a gap.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = pearlLoopBox(); val slid = smooth(t, .3f, 1.5f) * 2
        pearlLoopMini(listOf(14, 15, 16), slid, mapOf(15 to PearlLoop.WHITE), u, o, sheen = t / 4f) { mid ->
            if (t > 2.2f) { val c = (mid(26) + mid(27)) / 2f; val r = u * .09f; drawLine(Color(0xFFF2D4E0), c - Offset(r, r), c + Offset(r, r), u * .035f, StrokeCap.Round); drawLine(Color(0xFFF2D4E0), c + Offset(-r, r), c + Offset(r, -r), u * .035f, StrokeCap.Round) }
            val a = if (t < 1.8f) mid(14) + (mid(16) - mid(14)) * smooth(t, .3f, 1.5f) else (mid(26) + mid(27)) / 2f
            drawFinger(a + Offset(u * .12f, u * .25f), u * 1.1f, 1f, pressed = t in .3f..1.5f || t in 2f..2.9f)
        }
        pearlLoopCaption(ink, if (t > 2f) "hold: cross a gap" else "slide: draw the chain")
    }
)
