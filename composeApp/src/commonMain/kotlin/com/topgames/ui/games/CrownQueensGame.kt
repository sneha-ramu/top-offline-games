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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.CrownState
import com.topgames.core.games.Crowns
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Crown Queens: one crown in every row, column and colour, and no two crowns side by side, not even at the corners.

@Composable
internal fun CrownQueensGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<CrownState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n }
        PreparePuzzle(session, saved, { if (endless) Crowns.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("size", 2) + 5) else if (state.dailyModeActive) Crowns.new(level, currentEpochDay().toInt(), size = 8) else Crowns.new(level, levelSeed(level, 73)) }) { first -> CrownTable(game, state, store, prefs, endless, first) }
    }
}

@Composable
private fun CrownTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: CrownState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<CrownState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }

    val auto = prefs.on("auto", true); val check = prefs.on("check", false); var marking by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var under by remember(session) { mutableStateOf<Int?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardSize by remember(session) { mutableStateOf(0f) }
    var fresh by remember(session) { mutableStateOf(-1) }; val drop = remember(session) { Animatable(1f) }; var told by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val shake = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shine = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.25f, tween(560)) } else glow.snapTo(0f) }
    LaunchedEffect(session, now.seed, prefs.number("size", 2)) { if (endless) { val g = prefs.number("size", 2); val seed = Random.nextInt(1, Int.MAX_VALUE); ahead.prepare(g) { Crowns.new(now.level, seed, true, g + 5) } } }
    val ruled = remember(now.cells, auto) { if (auto) Crowns.ruled(now) else emptySet() }; val clash = remember(now.cells) { Crowns.clashes(now) }; val bad = remember(now.cells, check) { if (check) now.cells.indices.filter { now.cells[it] == CrownState.CROWN && !now.home(it) }.toSet() else emptySet() }

    suspend fun next(done: Int, points: Int) {
        val g = prefs.number("size", 2); val f = ahead.take(g) { Crowns.new(now.level, Random.nextInt(1, Int.MAX_VALUE), true, g + 5) }
        rise.animateTo(0f, tween(280)); now = f.copy(done = done, points = points); shine.snapTo(0f); hint = null; marking = false; cursor = null; fresh = -1; finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun mid(i: Int): Offset { val u = boardSize / now.n; return Offset((i % now.n + .5f) * u, (i / now.n + .5f) * u) }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null
        scope.launch {
            delay(420); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .75f); delay(160) } }; launch { wave.run(from, now.n, step = .07f) }
            launch { for (i in Crowns.crowns(now)) { delay(110); sparks.burst(mid(i), Color(0xFFFFD34F), boardSize / now.n, 9, .8f) } }
            shine.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) { val points = now.points + Crowns.score(now); store.updateVaultBestScore(game, points); cheer = listOf("All crowned!", "Royal work!", "Well placed!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(250); kept = false; store.recordVaultWin(game, Crowns.score(now), "Level ${now.level} crowned!", Crowns.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (Crowns.won(now)) { delay(700); finish(0) } }

    fun put(i: Int) {
        now = Crowns.set(now, mapOf(i to CrownState.CROWN)); fresh = i; hint = null; scope.launch { drop.snapTo(0f); drop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 330f)) }
        val clash2 = Crowns.clashes(now); val off = i in clash2 || check && !now.home(i); store.playClip("wood_piece_place_heavy.wav", 3, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); scope.launch { delay(90); if (off) store.playClip("sugar_no.wav", gain = .45f) else { store.playClip("glass_clink_chime.wav", Crowns.crowns(now).size, .5f); sparks.burst(mid(i), Color(0xFFFFD34F), boardSize / now.n, 8, .7f) } }
        if (Crowns.won(now)) finish(i) else if (off) { told = if (i in clash2) clash2 else setOf(i); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(600, easing = LinearEasing)) } }
    }
    fun act(i: Int, mark: Boolean) {
        if (finished) return; val v = now.cells[i]
        if (v == CrownState.CROWN) { now = Crowns.set(now, mapOf(i to CrownState.OPEN)); hint = null; store.playClip("wood_piece_lift.wav", gain = .8f); return }
        // A square that a crown rules out stays empty; the crown that does it nods.
        if (i in ruled) { told = Crowns.crowns(now).filter { i in Crowns.blocks(now, it) }.toSet(); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(600, easing = LinearEasing)) }; store.playClip("sugar_no.wav", gain = .35f); return }
        if (mark) { now = Crowns.set(now, mapOf(i to if (v == CrownState.MARK) CrownState.OPEN else CrownState.MARK)); hint = null; store.playClip(if (v == CrownState.MARK) "eraser_swish.wav" else "paper_pencil_tap.wav", 4, .5f) } else put(i)
    }
    fun brush(cells: Set<Int>, off: Boolean) { val c = cells.filter { now.cells[it] == (if (off) CrownState.MARK else CrownState.OPEN) && it !in ruled }; if (c.isNotEmpty()) { now = Crowns.set(now, c.associateWith { if (off) CrownState.OPEN else CrownState.MARK }); hint = null } }
    fun askHint() { if (finished || hint != null) return; val h = Crowns.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; if (h.put == CrownState.CROWN) put(h.at.first()) else { now = Crowns.follow(now, h); store.playClip(if (h.wrong) "eraser_swish.wav" else "paper_pencil_tap.wav", 4, .6f) } }
    fun change(to: CrownState) { if (finished || to == now) return; now = to; fresh = -1; hint = null; store.playClip("eraser_swish.wav", gain = .5f) }

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / now.n + go.second).coerceIn(0, now.n - 1) * now.n + (c % now.n + go.first).coerceIn(0, now.n - 1); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { act(c, marking); true }
            k == Key.X && cursor != null -> { act(c, true); true }
            k == Key.Z || k == Key.U -> { change(Crowns.undo(now)); true }
            k == Key.Y -> { change(Crowns.redo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val set = Crowns.crowns(now).size
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's board" else "Level ${now.level}") + "  ·  ${now.n} by ${now.n}",
                    if (finished) "All crowned!" else if (clash.isNotEmpty()) "Crowns clash" else "$set of ${now.n} crowns", set / now.n.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it away" else if (hint?.put == CrownState.CROWN) "Place it" else "Mark them", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(marking, "Crown", "Mark", if (low) 48.dp else 56.dp, { marking = it; store.playTap() }) { right -> if (right) mark(center, size.width * .20f, if (Look.dark && marking.not()) Color(0xFFC9B4C6) else Color(0xFF6E4B5A), 1f) else crown(center, size.width * .46f) }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(Crowns.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(Crowns.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.cells.any { it != 0 }) { change(Crowns.set(now, now.cells.indices.associateWith { CrownState.OPEN })) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val tapNow by rememberUpdatedState { i: Int, other: Boolean -> cursor = null; act(i, marking != other) }; val brushNow by rememberUpdatedState { c: Set<Int>, off: Boolean -> brush(c, off) }; val markNow by rememberUpdatedState(marking)
            CrownBoard(now, ruled, clash + bad, under, cursor, hint, fresh, { drop.value }, told, { shake.value }, { glow.value }, { rise.value }, { shine.value }, wave,
                Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Board of ${now.n} by ${now.n} with ${now.n} colours. $set crowns placed." }.pointerInput(session, now.n) {
                    fun cell(p: Offset) = (p.y / (size.height / now.n)).toInt().coerceIn(0, now.n - 1) * now.n + (p.x / (size.width / now.n)).toInt().coerceIn(0, now.n - 1)
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val start = cell(down.position); under = start; val second = currentEvent.buttons.isSecondaryPressed; var brushed = false; var held = second; val seen = mutableSetOf(start); val off = now.cells[start] == CrownState.MARK; val until = down.uptimeMillis + 360L; var clock = down.uptimeMillis
                        if (second) tapNow(start, !markNow)
                        while (true) {
                            val e = if (brushed || held) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { held = true; under = null; tapNow(start, true); continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break
                            val i = cell(e.changes.first().position); if (i != start && !held && !brushed && now.cells[start] != CrownState.CROWN) { brushed = true; under = null }
                            // Sliding over squares always marks them, whatever is chosen below.
                            if (brushed && seen.add(i) || brushed && seen.size == 1) { brushNow(seen.toSet(), off); store.playClip("paper_pencil_tap.wav", 4, .25f) }
                        }
                        under = null; if (!brushed && !held) tapNow(start, false)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Mark for me", "Each crown marks the squares that it rules out.", auto) { prefs.set("auto", it) }
            SwitchRow("Check my crowns", "Shows at once when a crown is in the wrong place.", check) { prefs.set("check", it) }
            if (endless) ChoiceRow("How big?", "Starts a new board", (5..10).map { "$it by $it" }, prefs.number("size", 2)) { prefs.set("size", it); options = false; if (!finished) { finished = true; scope.launch { next(now.done, now.points) } } }
        }
    }
}

// ==================== THE BOARD ====================

private val Day = listOf(Color(0xFFFFC2D1), Color(0xFFB9D8FF), Color(0xFFFFEBA0), Color(0xFFBFE6B0), Color(0xFFDCC8FB), Color(0xFFFFD0A3), Color(0xFFB0EBE0), Color(0xFFF7A99C), Color(0xFFD9D5D8), Color(0xFFDDBB97))
private val Night = listOf(Color(0xFF8A4A67), Color(0xFF3B5F96), Color(0xFF85713A), Color(0xFF41754A), Color(0xFF69519A), Color(0xFF96603A), Color(0xFF327A77), Color(0xFF96443F), Color(0xFF605A6B), Color(0xFF6F5039))
private val Garden2 get() = if (Look.dark) Night else Day
private val Hedge get() = if (Look.dark) Color(0xFFEBD9FF).copy(alpha = .85f) else Color(0xFF5B3A4C)

private fun DrawScope.mark(c: Offset, r: Float, col: Color, alpha: Float) { for (q in listOf(-1f, 1f)) drawLine(col, c + Offset(-r, -r * q), c + Offset(r, r * q), r * .46f, StrokeCap.Round, alpha = alpha) }

/** A golden crown with three round points and stones in its band. [r] is half its width. */
private fun DrawScope.crown(c: Offset, r: Float, glint: Float = 0f) {
    if (r < 1f) return; val edge = Color(0xFF9C5A10); val gold = Color(0xFFFFC533); val light = Color(0xFFFFF0B0); val low = Color(0xFFEE9A1B)
    drawOval(Color(0xFF3A1E14).copy(alpha = .24f), c + Offset(-r * .82f, r * .58f), Size(r * 1.64f, r * .34f))
    val body = Path().apply { moveTo(c.x - r * .74f, c.y + r * .66f); lineTo(c.x - r * .94f, c.y - r * .34f); quadraticTo(c.x - r * .60f, c.y + r * .12f, c.x - r * .42f, c.y + r * .02f); quadraticTo(c.x - r * .14f, c.y - r * .20f, c.x, c.y - r * .74f); quadraticTo(c.x + r * .14f, c.y - r * .20f, c.x + r * .42f, c.y + r * .02f); quadraticTo(c.x + r * .60f, c.y + r * .12f, c.x + r * .94f, c.y - r * .34f); lineTo(c.x + r * .74f, c.y + r * .66f); quadraticTo(c.x, c.y + r * .84f, c.x - r * .74f, c.y + r * .66f); close() }
    drawPath(body, edge, style = Stroke(r * .16f, join = StrokeJoin.Round)); drawPath(body, Brush.linearGradient(listOf(light, gold, low), c + Offset(-r * .7f, -r * .7f), c + Offset(r * .6f, r * .8f)))
    clipPath(body) { drawPath(Path().apply { moveTo(c.x, c.y - r * .9f); lineTo(c.x + r * .4f, c.y + r * .3f); lineTo(c.x, c.y + r * .5f); lineTo(c.x - r * .4f, c.y + r * .3f); close() }, Color.White.copy(alpha = .28f)); if (glint > 0f && glint < 1f) { val x = c.x - r * 1.4f + r * 2.8f * glint; drawPath(Path().apply { moveTo(x - r * .20f, c.y + r); lineTo(x + r * .12f, c.y - r); lineTo(x + r * .42f, c.y - r); lineTo(x + r * .10f, c.y + r); close() }, Color.White.copy(alpha = .75f)) } }
    val band = Path().apply { moveTo(c.x - r * .80f, c.y + r * .34f); quadraticTo(c.x, c.y + r * .54f, c.x + r * .80f, c.y + r * .34f); lineTo(c.x + r * .74f, c.y + r * .68f); quadraticTo(c.x, c.y + r * .88f, c.x - r * .74f, c.y + r * .68f); close() }
    drawPath(band, Brush.horizontalGradient(listOf(low, light, gold, low), c.x - r * .8f, c.x + r * .8f)); drawPath(band, edge, style = Stroke(r * .05f), alpha = .8f)
    fun ball(o: Offset, q: Float, col: Color) { drawCircle(edge, q * 1.26f, o); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .65f), col), o - Offset(q * .35f, q * .4f), q * 1.5f), q, o) }
    ball(c + Offset(-r * .94f, -r * .42f), r * .13f, gold); ball(c + Offset(r * .94f, -r * .42f), r * .13f, gold); ball(c + Offset(0f, -r * .84f), r * .16f, gold); ball(c + Offset(0f, r * .62f), r * .12f, Color(0xFFE5355B)); ball(c + Offset(-r * .42f, r * .56f), r * .09f, Color(0xFF2F8FE0)); ball(c + Offset(r * .42f, r * .56f), r * .09f, Color(0xFF2F8FE0))
}

/** The coloured fields with a hedge between them. */
private fun DrawScope.fields(n: Int, regions: List<Int>, u: Float) {
    val colours = Garden2; val dark = Look.dark
    for (i in regions.indices) { val o = Offset(i % n * u, i / n * u); val col = colours[regions[i]]; drawRect(col, o, Size(u + .6f, u + .6f)); drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) .08f else .34f), Color.Transparent), o, o + Offset(u, u)), o, Size(u, u)) }
    val thin = lerp(Hedge, Color.White, if (dark) 0f else .25f).copy(alpha = if (dark) .16f else .20f); val fat = u * .062f; val path = Path()
    for (i in regions.indices) { val x = i % n; val y = i / n; if (x < n - 1) { val a = Offset((x + 1) * u, y * u); val b = Offset((x + 1) * u, (y + 1) * u); if (regions[i] == regions[i + 1]) drawLine(thin, a, b, u * .02f) else { path.moveTo(a.x, a.y); path.lineTo(b.x, b.y) } }; if (i + n < regions.size) { val a = Offset(x * u, (y + 1) * u); val b = Offset((x + 1) * u, (y + 1) * u); if (regions[i] == regions[i + n]) drawLine(thin, a, b, u * .02f) else { path.moveTo(a.x, a.y); path.lineTo(b.x, b.y) } } }
    drawPath(path, Hedge, style = Stroke(fat, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun CrownBoard(
    s: CrownState, ruled: Set<Int>, wrong: Set<Int>, under: Int?, cursor: Int?, hint: LogicHint?, fresh: Int, drop: () -> Float, told: Set<Int>, shake: () -> Float, glow: () -> Float, rise: () -> Float, shine: () -> Float, wave: BoardWave, modifier: Modifier
) {
    key(Look.dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind {
        val t = 8.dp.toPx(); drawWoodFrame(21.dp.toPx(), t, Size(size.width + 2 * t, size.height + 2 * t), Offset(-t, -t)); clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(13.dp.toPx()))) }) { fields(s.n, s.regions, size.width / s.n) }; drawInnerShade(Offset.Zero, size, 13.dp.toPx(), 7.dp.toPx())
    } }) { } }
    Canvas(modifier) {
        val n = s.n; val u = size.width / n
        fun mid(i: Int) = Offset((i % n + .5f) * u, (i / n + .5f) * u)
        val up = rise(); val sh = shake(); val colours = Garden2; val dark = Look.dark
        // While a board comes or goes, its fields open like leaves.
        if (up < 1f) for (i in s.cells.indices) { val far = (i % n + i / n) / (2f * n); val k = ((up * 1.6f - far * .6f) / 1f).coerceIn(0f, 1f); if (k < 1f) drawRoundRect(if (dark) Color(0xFF33264A) else Color(0xFFFFF4E2), mid(i) - Offset(u / 2, u / 2) * (1.02f - k), Size(u, u) * (1.02f - k), CornerRadius(u * .3f * k)) }
        hint?.let { h -> val g = glow(); for (i in h.because) drawRoundRect(Color.White, mid(i) - Offset(u * .44f, u * .44f), Size(u * .88f, u * .88f), CornerRadius(u * .2f), alpha = if (dark) .16f else .42f); for (i in h.at) { val col = if (h.wrong) Paper.wrong else if (h.put == CrownState.CROWN) Color(0xFFFFB81F) else if (dark) Color.White else Color(0xFF6B3A5C); drawRoundRect(col, mid(i) - Offset(u * .43f, u * .43f), Size(u * .86f, u * .86f), CornerRadius(u * .2f), alpha = .12f + .20f * g); drawRoundRect(col, mid(i) - Offset(u * .42f, u * .42f), Size(u * .84f, u * .84f), CornerRadius(u * .2f), style = Stroke(u * .065f), alpha = .5f + .5f * g) } }
        if (under != null) drawRoundRect(Color.White, mid(under) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .2f), alpha = .45f)
        val soft = if (dark) Color.White else Color(0xFF5B3A4C)
        for (i in s.cells.indices) {
            val c = mid(i); val lift = wave.lift(i); val near = if (fresh >= 0) hypot((i % n - fresh % n).toFloat(), (i / n - fresh / n).toFloat()) else 0f
            if (s.cells[i] == CrownState.CROWN) {
                val k = if (i == fresh) drop() else 1f; val off = i in wrong; val nod = if (i in told) sin(sh * 22f) * sh * 10f else 0f
                if (off) { drawRoundRect(Paper.wrong, c - Offset(u * .43f, u * .43f), Size(u * .86f, u * .86f), CornerRadius(u * .2f), alpha = .22f); drawRoundRect(Paper.wrong, c - Offset(u * .42f, u * .42f), Size(u * .84f, u * .84f), CornerRadius(u * .2f), style = Stroke(u * .05f)) }
                rotate(nod, c) { translate(0f, -(1f - k) * u * .55f - lift * u * .22f) { crown(c, u * .345f * (.5f + .5f * k) * (1f + .14f * lift) * up, (shine() * 1.8f - (i % n + i / n) / (2f * n) * .8f)) } }
            } else if (s.cells[i] == CrownState.MARK) mark(c, u * .13f, soft, .62f * up)
            else if (i in ruled) { val k = ((drop() * 1.5f - near * .06f).coerceIn(0f, 1f)); mark(c, u * .085f * k, soft, .30f * up) }
        }
        if (cursor != null) { drawRoundRect(Color.White, mid(cursor) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .2f), style = Stroke(u * .10f)); drawRoundRect(Color(0xFF3F1B45), mid(cursor) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .2f), style = Stroke(u * .035f)) }
    }
}

// ==================== COVER AND GUIDE ====================

private val Sample = listOf(0, 0, 1, 1, 2, 0, 1, 1, 2, 2, 3, 3, 1, 2, 4, 3, 3, 3, 4, 4, 3, 3, 4, 4, 4)
private val SampleCrowns = listOf(1, 8, 10, 17, 24)
private fun DrawScope.miniBoard(n: Int, regions: List<Int>, u: Float, o: Offset, inside: DrawScope.(mid: (Int) -> Offset) -> Unit) = translate(o.x, o.y) {
    val rows = regions.size / n; val t = u * .18f; val area = Size(n * u, rows * u); drawWoodFrame(u * .34f, t, Size(area.width + 2 * t, area.height + 2 * t), Offset(-t, -t)); clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, area.width, area.height, CornerRadius(u * .16f))) }) { fields(n, regions, u) }
    inside { i -> Offset((i % n + .5f) * u, (i / n + .5f) * u) }
}
internal val CrownQueensCover: DrawScope.(TextMeasurer) -> Unit = { _ -> val u = minOf(size.width * .86f / 4.36f, size.height * .80f / 3.36f); val soft = if (Look.dark) Color.White else Color(0xFF5B3A4C); val w = 4
    val r = listOf(0, 0, 1, 1, 0, 2, 2, 1, 3, 3, 2, 2); miniBoard(w, r, u, Offset((size.width - w * u) / 2, (size.height - 3 * u) / 2)) { mid -> val c = listOf(1, 7, 8); for (i in r.indices) if (i in c) crown(mid(i), u * .37f) else mark(mid(i), u * .09f, soft, .30f) } }

private fun DrawScope.place(): Pair<Float, Offset> { val u = minOf(size.width * .84f / 5.4f, size.height * .86f / 5.4f); return u to Offset((size.width - 5 * u) / 2, (size.height - 5 * u) / 2) }
internal val CrownQueensGuide = listOf(
    GuidePage("One crown each", "Every row, every column and every colour gets exactly one crown.", 3.6f) { t, _ ->
        val (u, o) = place(); miniBoard(5, Sample, u, o) { mid -> SampleCrowns.forEachIndexed { k, i -> val g = smooth(t, .3f + k * .35f, .6f + k * .35f); if (g > 0f) translate(0f, -(1f - g) * u * .6f) { crown(mid(i), u * .36f * g, t - 2.3f - k * .08f) } } }
    },
    GuidePage("Crowns need room", "Two crowns never touch, not even at their corners. Squares that fall away are marked for you.", 3.4f) { t, _ ->
        val (u, o) = place(); val soft = if (Look.dark) Color.White else Color(0xFF5B3A4C); miniBoard(5, Sample, u, o) { mid -> val c = 10; val g = smooth(t, .8f, 1.1f); if (g > 0f) crown(mid(c), u * .36f * g); for (i in 0 until 25) if (i != c && (i % 5 == 0 || i / 5 == 2 || Sample[i] == 3 || i in listOf(5, 6, 11, 15, 16))) { val far = hypot(i % 5 - 0f, i / 5 - 2f); val k = smooth(t, 1f + far * .12f, 1.3f + far * .12f); mark(mid(i), u * .12f * k, soft, .6f) } }
        val a = o + Offset(.5f * u, 2.5f * u); val away = Offset(size.width, size.height); drawFinger(away + (a - away) * smooth(t, .1f, .7f) + Offset(u * .1f, u * .2f), u * 1.1f, 1f - smooth(t, 1.2f, 1.7f), pressed = t in .7f..1f)
    },
    GuidePage("Mark what can't be", "Slide over squares, or hold one, to mark them as empty. Tap a crown to take it back.", 3.2f) { t, _ ->
        val (u, o) = place(); val soft = if (Look.dark) Color.White else Color(0xFF5B3A4C); val k = smooth(t, .8f, 2f); miniBoard(5, Sample, u, o) { mid -> crown(mid(1), u * .36f); for (x in 1..4) if (k * 3f >= x - 1.1f && t > .75f) mark(mid(10 + x), u * .14f, soft, .7f) }
        val a = o + Offset((1.5f + 3f * k) * u, 2.5f * u); val away = Offset(0f, size.height); drawFinger(away + (a - away) * smooth(t, .1f, .7f) + Offset(u * .1f, u * .2f), u * 1.1f, 1f - smooth(t, 2.2f, 2.7f), pressed = t in .7f..2.1f)
    }
)
