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
import androidx.compose.ui.graphics.PathEffect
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
import com.topgames.core.games.StarBattle
import com.topgames.core.games.StarBattleState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Star Battle: a patchwork quilt in a night sky frame. Sew a gold star into every row, column and patch; stars never touch.

@Composable
internal fun StarBattleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<StarBattleState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.regions.size == it.n * it.n }
        PreparePuzzle(session, saved, {
            if (endless) StarBattle.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("size", 1).coerceIn(0, 5)) else if (state.dailyModeActive) StarBattle.new(level, currentEpochDay().toInt() * 41 + 163, choice = 1) else StarBattle.new(level, levelSeed(level, 163))
        }) { StarBattleTable(game, state, store, prefs, endless, it) }
    }
}

@Composable
private fun StarBattleTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: StarBattleState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<StarBattleState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val auto = prefs.on("auto", false); val showClash = prefs.on("clash", true)
    var dotting by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var under by remember(session) { mutableStateOf<Int?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardPx by remember(session) { mutableStateOf(1f) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val pop = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    val twinkle by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)))
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun choice() = prefs.number("size", 1).coerceIn(0, 5)
    fun prepareNext() { if (endless) { val z = choice(); ahead.prepare(z) { StarBattle.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val clash = remember(now.cells, showClash) { if (showClash) StarBattle.clashes(now) else emptySet() }
    val ruled = remember(now.cells, auto) { if (auto) StarBattle.ruled(now) else emptySet() }
    val placed = now.cells.count { it == StarBattleState.STAR }; val want = now.n * now.k

    suspend fun next(done: Int, points: Int) {
        val z = choice(); val f = ahead.take(z) { StarBattle.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); hint = null; cursor = null; fresh = emptySet(); finished = false; store.playClip("chime_breeze.wav", gain = .4f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun spot(i: Int): Offset { val pad = boardPx * StarBattleQuilt.PAD; val u = (boardPx - 2 * pad) / now.n; return Offset(pad + (i % now.n + .5f) * u, pad + (i / now.n + .5f) * u) }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null; cursor = null
        scope.launch {
            delay(300); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(150) } }
            launch { wave.run(from, now.n, step = .06f) }
            launch { for (i in now.answer.shuffled()) { sparks.burst(spot(i), StarBattleQuilt.sparks.random(), boardPx / now.n, 8, .75f); delay(80) } }
            delay(1500)
            if (endless) { val points = now.points + StarBattle.score(now); store.updateVaultBestScore(game, points); cheer = listOf("Starry night!", "Every star in place!", "Well sewn!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, StarBattle.score(now), "Level ${now.level} done!", StarBattle.rating(now)) }
        }
    }
    LaunchedEffect(session) { if (StarBattle.won(now)) { delay(700); finish(0) } }

    fun after(before: StarBattleState, at: Int) {
        hint = null
        if (StarBattle.won(now)) { finish(at); return }
        val bad = StarBattle.clashes(now) - StarBattle.clashes(before)
        if (bad.isNotEmpty() && showClash) scope.launch { delay(80); store.playClip("sugar_no.wav", gain = .35f); shake.snapTo(1f); shake.animateTo(0f, tween(520)) }
    }
    /** What a touch does: [dot] marks the square empty, else sews a star; the same again clears it. [force] paints that value. */
    fun act(i: Int, dot: Boolean, force: Int? = null) {
        if (finished) return
        val w = force ?: (if (dot) StarBattleState.DOT else StarBattleState.STAR).let { if (now.cells[i] == it) StarBattleState.OPEN else it }
        if (now.cells[i] == w) return
        val before = now; now = StarBattle.set(now, mapOf(i to w)); if (now === before) return
        fresh = setOf(i); scope.launch { pop.snapTo(0f); pop.animateTo(1f, tween(420)) }
        when (w) { StarBattleState.STAR -> { store.playClip("chime_metal_${(placed % 8) + 1}.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; StarBattleState.DOT -> store.playClip("paper_pencil_tap.wav", 2, .45f); else -> store.playClip("eraser_swish.wav", gain = .4f) }
        after(before, i)
    }
    fun askHint() { if (finished) return; val h = StarBattle.hint(now, auto) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now; now = StarBattle.follow(now, h); fresh = h.at; scope.launch { pop.snapTo(0f); pop.animateTo(1f, tween(420)) }
        store.playClip(if (h.wrong) "eraser_swish.wav" else if (h.put == StarBattleState.STAR) "chime_metal_5.wav" else "paper_pencil_tap.wav", gain = .5f); after(before, h.at.first()) }
    fun change(to: StarBattleState) { if (finished || to == now) return; val before = now; now = to; fresh = emptySet(); store.playClip("eraser_swish.wav", gain = .45f); after(before, 0) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0; val n = now.n
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / n + go.second).coerceIn(0, n - 1) * n + (c % n + go.first).coerceIn(0, n - 1); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { act(c, dotting); true }
            k == Key.S && cursor != null -> { act(c, false); true }
            (k == Key.X || k == Key.D || k == Key.Period) && cursor != null -> { act(c, true); true }
            k == Key.Z || k == Key.U -> { change(StarBattle.undo(now)); true }
            k == Key.Y -> { change(StarBattle.redo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || cursor != null) -> { hint = null; cursor = null; true }
            else -> false
        }
    }) { low ->
        val n = now.n
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's quilt" else "Level ${now.level}  ·  ${StarBattle.Grades[now.grade]}") + "  ·  ${if (now.k == 1) "one star" else "two stars"} each",
                    if (finished) "Solved!" else if (clash.isNotEmpty()) "A rule is broken" else "$placed of $want stars", placed.coerceAtMost(want) / want.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Fix it" else if (hint?.put == StarBattleState.STAR) "Place star" else "Mark empty", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(dotting, "Star", "Dot", if (low) 48.dp else 56.dp, { dotting = it; store.playTap() }) { right -> val c = center; val r = size.minDimension * .40f
                            if (right) drawCircle(Look.Ink, r * .3f, c) else starBattleDrawStar(c, r, 1f, 0f) }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(StarBattle.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(StarBattle.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.cells.any { it != 0 }) { change(StarBattle.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val actNow by rememberUpdatedState { i: Int, other: Boolean, force: Int? -> cursor = null; act(i, dotting != other, force) }; val nowNow by rememberUpdatedState(now); val dotNow by rememberUpdatedState(dotting)
            StarBattleBoard(StarBattleView(now, clash, ruled, under, cursor, hint, fresh, { pop.value }, { shake.value }, { glow.value }, { rise.value }, { twinkle }, wave),
                Modifier.fillMaxSize().onSizeChanged { boardPx = it.width.toFloat() }.semantics { contentDescription = "Star Battle board, $n by $n squares. $placed of $want stars placed." }.pointerInput(session, n) {
                    fun cell(p: Offset): Int { val pad = size.width * StarBattleQuilt.PAD; val u = (size.width - 2 * pad) / n; return ((p.y - pad) / u).toInt().coerceIn(0, n - 1) * n + ((p.x - pad) / u).toInt().coerceIn(0, n - 1) }
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val start = cell(down.position); under = start; val second = currentEvent.buttons.isSecondaryPressed
                        var held = second; var painting: Int? = null; val seen = mutableSetOf(start); val until = down.uptimeMillis + 380L; var clock = down.uptimeMillis
                        if (second) { under = null; actNow(start, true, null) }
                        while (true) {
                            val e = if (held || painting != null) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { held = true; under = null; actNow(start, true, null); continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break
                            val i = cell(e.changes.first().position)
                            // Sliding marks dots (or clears them) over every square it passes; stars are placed one at a time.
                            if (i != start && painting == null && !held) { val w = if (nowNow.cells[start] == StarBattleState.DOT) StarBattleState.OPEN else StarBattleState.DOT; painting = w; under = null; actNow(start, false, w) }
                            if (painting != null && seen.add(i) && nowNow.cells[i] != StarBattleState.STAR) actNow(i, false, painting)
                        }
                        under = null; if (painting == null && !held) actNow(start, false, null)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Dim ruled-out squares", "Squares a star rules out fade, as no star can go there.", auto) { prefs.set("auto", it) }
            SwitchRow("Show broken rules", "Touching stars and lines with too many stars turn red.", showClash) { prefs.set("clash", it) }
            if (endless) ChoiceRow("Which quilt?", "Starts a new quilt", listOf("5 by 5, one star", "7 by 7, one star", "9 by 9, one star", "8 by 8, two stars", "9 by 9, two stars", "10 by 10, two stars"), choice()) { prefs.set("size", it); options = false; restart() }
        }
    }
}

// ==================== QUILT AND NIGHT SKY ====================

private object StarBattleQuilt {
    const val PAD = .04f
    val sparks = listOf(Color(0xFFFFE27A), Color(0xFFFFF6D0), Color(0xFFFFFFFF), Color(0xFFFFC94A))
    /** Patch colours in the order of the region names: rose, blue, gold, green, violet, amber, teal, coral, silver, plum. */
    private val light = listOf(0xFFF5B3C3, 0xFFA9C8F2, 0xFFF4DA7E, 0xFFAEDBA4, 0xFFC7B4EE, 0xFFF6C182, 0xFF94DCD3, 0xFFF5AD99, 0xFFD3D8E2, 0xFFD5A2C8).map { Color(it) }
    private val night = listOf(0xFF9E4A66, 0xFF3F67A8, 0xFFA88A2E, 0xFF4C8A4A, 0xFF6E55A8, 0xFFB0702E, 0xFF2E8C86, 0xFFB05A48, 0xFF6E7688, 0xFF8A4A7E).map { Color(it) }
    fun patch(r: Int) = if (Look.dark) night[r % night.size] else light[r % light.size]
    val seam get() = if (Look.dark) Color(0xFF0B0E22) else Color(0xFF3B2F52)
    val sky get() = if (Look.dark) Color(0xFF0E1230) else Color(0xFF26305E)
    val skyLow get() = if (Look.dark) Color(0xFF070918) else Color(0xFF151B3D)
    val gold = Color(0xFFFFD45A)
    val goldLow = Color(0xFFE0962A)
    val dot get() = if (Look.dark) Color(0xFFE8E4F4) else Color(0xFF3B2F52)
    val wrong = Color(0xFFE2385A)
}

private class StarBattleView(val s: StarBattleState, val clash: Set<Int>, val ruled: Set<Int>, val under: Int?, val cursor: Int?, val hint: LogicHint?, val fresh: Set<Int>, val pop: () -> Float, val shake: () -> Float, val glow: () -> Float, val rise: () -> Float, val twinkle: () -> Float, val wave: BoardWave)

/** A five pointed gold star of radius [r]; [glow] adds a soft halo, [bad] turns it red. */
private fun DrawScope.starBattleDrawStar(c: Offset, r: Float, alpha: Float, glow: Float, bad: Boolean = false) {
    if (glow > 0f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(StarBattleQuilt.gold.copy(alpha = .55f * glow * alpha), Color.Transparent), c, r * 1.7f), r * 1.7f, c)
    val p = Path(); for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r else r * .45f; val q = c + Offset(cos(a) * rr, sin(a) * rr); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
    translate(0f, r * .08f) { drawPath(p, Color.Black.copy(alpha = .25f * alpha)) }
    drawPath(p, if (bad) Brush.linearGradient(listOf(Color(0xFFFF8A9E), StarBattleQuilt.wrong), c - Offset(r, r), c + Offset(r, r)) else Brush.linearGradient(listOf(Color(0xFFFFF1A8), StarBattleQuilt.gold, StarBattleQuilt.goldLow), c - Offset(r * .6f, r), c + Offset(r * .6f, r)), alpha = alpha)
    drawPath(p, Color(0xFF9A5A10).copy(alpha = .55f * alpha), style = Stroke(r * .07f))
    drawCircle(Color.White.copy(alpha = .55f * alpha), r * .13f, c + Offset(-r * .18f, -r * .2f))
}

/** The night sky frame with a scatter of small stars, drawn once per size. */
private fun DrawScope.starBattleDrawFrame(radius: Float) {
    val r = CornerRadius(radius); val t = size.width * StarBattleQuilt.PAD
    for (k in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .09f), Offset(0f, t * .2f * k), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(StarBattleQuilt.sky, Color.White, .12f), StarBattleQuilt.sky, StarBattleQuilt.skyLow), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    val rnd = Random(7); repeat(46) { val p = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height); if (p.x < t * .9f || p.x > size.width - t * .9f || p.y < t * .9f || p.y > size.height - t * .9f) drawCircle(Color.White.copy(alpha = .35f + rnd.nextFloat() * .5f), t * (.05f + rnd.nextFloat() * .08f), p) }
    drawRoundRect(StarBattleQuilt.gold.copy(alpha = .7f), Offset(t * .55f, t * .55f), Size(size.width - t * 1.1f, size.height - t * 1.1f), CornerRadius(radius * .6f), style = Stroke(t * .07f))
    drawRoundRect(StarBattleQuilt.seam, Offset(t * .85f, t * .85f), Size(size.width - t * 1.7f, size.height - t * 1.7f), CornerRadius(radius * .35f))
}

/** The quilt: one patch per region with stitched seams. */
private fun DrawScope.starBattleDrawQuilt(n: Int, regions: List<Int>, u: Float, o: Offset, alpha: (Int) -> Float = { 1f }) {
    for (i in 0 until n * n) { val a = alpha(i); if (a <= 0f) continue; val p = o + Offset((i % n) * u, (i / n) * u); val col = StarBattleQuilt.patch(regions[i])
        drawRect(Brush.linearGradient(listOf(lerp(col, Color.White, .16f), col, lerp(col, Color.Black, .06f)), p, p + Offset(u, u)), p, Size(u + .5f, u + .5f), alpha = a) }
    // Thin lines inside a patch, thick seams between patches, and a row of stitches just inside each seam.
    val thin = u * .02f; val thick = u * .085f; val stitch = PathEffect.dashPathEffect(floatArrayOf(u * .1f, u * .08f))
    for (y in 0 until n) for (x in 0 until n) { val i = y * n + x; val p = o + Offset(x * u, y * u)
        if (x < n - 1) { val diff = regions[i] != regions[i + 1]; drawLine(StarBattleQuilt.seam.copy(alpha = if (diff) 1f else .16f), p + Offset(u, 0f), p + Offset(u, u), if (diff) thick else thin)
            if (diff) for (side in listOf(-1f, 1f)) drawLine(Color.White.copy(alpha = .45f), p + Offset(u + side * u * .13f, u * .1f), p + Offset(u + side * u * .13f, u * .9f), u * .025f, pathEffect = stitch) }
        if (y < n - 1) { val diff = regions[i] != regions[i + n]; drawLine(StarBattleQuilt.seam.copy(alpha = if (diff) 1f else .16f), p + Offset(0f, u), p + Offset(u, u), if (diff) thick else thin)
            if (diff) for (side in listOf(-1f, 1f)) drawLine(Color.White.copy(alpha = .45f), p + Offset(u * .1f, u + side * u * .13f), p + Offset(u * .9f, u + side * u * .13f), u * .025f, pathEffect = stitch) }
    }
}

@Composable
private fun StarBattleBoard(v: StarBattleView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { starBattleDrawFrame(size.width * .04f) } }) { } }
    Canvas(modifier) {
        val n = s.n; val pad = size.width * StarBattleQuilt.PAD; val u = (size.width - 2 * pad) / n; val up = v.rise(); val hh = v.hint; val sh = v.shake(); val k = v.pop(); val tw = v.twinkle()
        fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
        fun shown(i: Int): Float { val far = (i % n + i / n) / (2f * n); return (up * 1.6f - far * .6f).coerceIn(0f, 1f) }
        starBattleDrawQuilt(n, s.regions, u, Offset(pad, pad), ::shown)
        for (i in s.cells.indices) {
            val a = shown(i); if (a <= 0f) continue
            val c = mid(i) - Offset(0f, v.wave.lift(i) * u * .2f); val g = if (i in v.fresh) k else 1f
            when (s.cells[i]) {
                StarBattleState.STAR -> { val jig = if (i in v.clash && sh > 0f) sin(sh * 24f) * sh * u * .05f else 0f; val bounce = if (g < 1f) 1f + sin(g * PI.toFloat()) * .25f else 1f
                    val shine = .55f + .25f * sin((tw + i * .137f) * 2 * PI.toFloat())
                    starBattleDrawStar(c + Offset(jig, 0f), u * .36f * g.coerceAtLeast(.2f) * bounce, a, shine, i in v.clash) }
                StarBattleState.DOT -> drawCircle(StarBattleQuilt.dot, u * .075f * (.4f + .6f * g), c, alpha = a * .85f)
                else -> if (i in v.ruled) drawCircle(StarBattleQuilt.dot, u * .05f, c, alpha = a * .3f)
            }
        }
        if (hh != null) { val g = v.glow()
            for (i in hh.because) drawRoundRect(Color.White, mid(i) - Offset(u * .4f, u * .4f), Size(u * .8f, u * .8f), CornerRadius(u * .18f), style = Stroke(u * .045f), alpha = .3f + .3f * g)
            for (i in hh.at) { val col = if (hh.wrong) StarBattleQuilt.wrong else if (hh.put == StarBattleState.STAR) StarBattleQuilt.gold else Color(0xFF5B6FD8)
                drawRoundRect(col, mid(i) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .2f), style = Stroke(u * .08f), alpha = .5f + .5f * g)
                if (!hh.wrong && hh.put == StarBattleState.STAR) starBattleDrawStar(mid(i), u * .3f, .35f * g, 0f) }
        }
        v.under?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .18f), alpha = .35f) }
        v.cursor?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .09f)); drawRoundRect(StarBattleQuilt.seam, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .03f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A 5 by 5 quilt with its five stars. */
private val StarBattleSampleRegions = listOf(0, 0, 0, 0, 0, 2, 0, 0, 1, 1, 2, 2, 0, 0, 0, 2, 2, 3, 3, 3, 3, 3, 3, 4, 4)
private val StarBattleSampleStars = listOf(1, 8, 10, 17, 24)

/** A small quilt. [cell] gives 0 open, 1 dot, 2 star; [bad] stars show red; [lit] squares get a soft light. */
private fun DrawScope.starBattleMini(n: Int, regions: List<Int>, cell: (Int) -> Int, u: Float, o: Offset, bad: Set<Int> = emptySet(), lit: Set<Int> = emptySet(), starK: (Int) -> Float = { 1f }, extra: DrawScope.(mid: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val full = n * u / (1 - 2 * StarBattleQuilt.PAD); val pad = full * StarBattleQuilt.PAD
    val old = drawContext.size; drawContext.size = Size(full, full); starBattleDrawFrame(full * .04f); drawContext.size = old
    fun mid(i: Int) = Offset(pad + (i % n + .5f) * u, pad + (i / n + .5f) * u)
    starBattleDrawQuilt(n, regions, u, Offset(pad, pad))
    for (i in lit) drawRect(Color.White.copy(alpha = .35f), mid(i) - Offset(u / 2, u / 2), Size(u, u))
    for (i in 0 until n * n) when (cell(i)) { 2 -> starBattleDrawStar(mid(i), u * .36f * starK(i), 1f, .6f, i in bad); 1 -> drawCircle(StarBattleQuilt.dot, u * .075f, mid(i), alpha = .85f) }
    extra(::mid)
}
private fun DrawScope.starBattleBox(n: Int): Pair<Float, Offset> { val u = minOf(size.width * .62f, size.height * .58f) / n * (1 - 2 * StarBattleQuilt.PAD); val full = n * u / (1 - 2 * StarBattleQuilt.PAD); return u to Offset((size.width - full) / 2, size.height * .06f + (size.height * .64f - full) / 2) }
private fun DrawScope.starBattleCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .065f), Size(size.width * .68f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .056f, Look.Ink, FontWeight.Black) } }

internal val StarBattleCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = minOf(size.width, size.height) * .80f / 5f * (1 - 2 * StarBattleQuilt.PAD); val full = 5 * u / (1 - 2 * StarBattleQuilt.PAD)
    starBattleMini(5, StarBattleSampleRegions, { if (it in StarBattleSampleStars) 2 else 0 }, u, Offset((size.width - full) / 2, (size.height - full) / 2))
}

internal val StarBattleGuide = listOf(
    GuidePage("A star in every line", "Every row and every column holds one star. Later quilts ask for two in each.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = starBattleBox(5); val shown = (smooth(t, .3f, 2.6f) * 5).toInt(); val row = (t * 1.4f).toInt() % 5
        starBattleMini(5, StarBattleSampleRegions, { if (it in StarBattleSampleStars.sortedBy { s -> s / 5 }.take(shown)) 2 else 0 }, u, o, lit = if (shown >= 5) (0 until 5).map { row * 5 + it }.toSet() else emptySet())
        starBattleCaption(ink, if (shown >= 5) "one in each row" else "a star per row")
    },
    GuidePage("One in every patch", "Each coloured patch of the quilt holds the same number of stars too.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = starBattleBox(5); val r = (t / .72f).toInt().coerceIn(0, 4)
        starBattleMini(5, StarBattleSampleRegions, { if (it in StarBattleSampleStars) 2 else 0 }, u, o, lit = StarBattleSampleRegions.indices.filter { StarBattleSampleRegions[it] == r }.toSet())
        starBattleCaption(ink, "one star per patch")
    },
    GuidePage("Stars never touch", "No two stars may touch, not even at a corner. Squares around a star stay empty.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = starBattleBox(5); val wrong = t in 1f..2.3f
        starBattleMini(5, StarBattleSampleRegions, { if (it == 1 || wrong && it == 7) 2 else if (!wrong && t > 2.3f && it in listOf(0, 2, 5, 6, 7)) 1 else 0 }, u, o, bad = if (wrong) setOf(1, 7) else emptySet())
        starBattleCaption(ink, if (wrong) "corners touch: no" else "keep them apart")
    },
    GuidePage("Tap, hold or slide", "Tap to place a star. Hold, or switch to Dot, to mark an empty square. Slide to dot many.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = starBattleBox(5); val tapped = t > .9f; val held = t > 2.1f; val slid = smooth(t, 2.5f, 3.3f)
        starBattleMini(5, StarBattleSampleRegions, { if (tapped && it == 1) 2 else if (held && it == 15) 1 else if (slid > 0f && it in listOf(20, 21, 22).take((slid * 3).toInt() + 1)) 1 else 0 }, u, o, starK = { smooth(t, .9f, 1.2f).coerceAtLeast(.2f) }) { mid ->
            val a = when { t < 1.5f -> mid(1); t < 2.4f -> mid(15); else -> mid(20) + (mid(22) - mid(20)) * slid }; drawFinger(a + Offset(u * .12f, u * .25f), u * 1.1f, 1f, pressed = t in .7f..1.1f || t in 1.7f..2.3f || t in 2.5f..3.4f)
        }
        starBattleCaption(ink, if (slid > 0f) "slide: dot many" else if (held) "hold: dot" else "tap: star")
    }
)
