package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sin
import kotlin.random.Random

private val FiveStonesNames = "Black" to "White"
private val FiveStonesKaya = WoodTone(Color(0xFFF6D9A0), Color(0xFFE8BC74), Color(0xFFB98140))

/** Slate and shell stones, round and a little domed, drawn once. 0 black, 1 white. */
private fun DrawScope.drawFiveStone(c: Offset, r: Float, color: Int) {
    if (color == 0) {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF5E5C66), Color(0xFF26252C), Color(0xFF0B0B10)), c - Offset(r * .35f, r * .42f), r * 1.35f), r, c)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .38f), Color.Transparent), c - Offset(r * .38f, r * .45f), r * .45f), r * .45f, c - Offset(r * .38f, r * .45f))
        drawCircle(Color(0xFF8A8A9A).copy(alpha = .30f), r * .96f, c, style = Stroke(r * .05f))
    } else {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1ECE2), Color(0xFFC9C0B2)), c - Offset(r * .35f, r * .42f), r * 1.4f), r, c)
        // The faint growth lines of a shell stone.
        for (i in 1..6) { val y = c.y - r * .7f + i * r * .22f; val half = kotlin.math.sqrt((r * r - (y - c.y) * (y - c.y)).coerceAtLeast(0f)) * .92f; drawLine(Color(0xFFB8AC98).copy(alpha = .16f), Offset(c.x - half, y), Offset(c.x + half, y + r * .05f), r * .035f) }
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .9f), Color.Transparent), c - Offset(r * .36f, r * .44f), r * .5f), r * .5f, c - Offset(r * .36f, r * .44f))
        drawCircle(Color(0xFF8F8270).copy(alpha = .45f), r * .97f, c, style = Stroke(r * .05f))
    }
}
private class FiveStonesSet(val r: Float, density: Density) {
    private val side = (r * 2.2f).toInt() + 2
    private val maps = listOf(0, 1).map { k -> boardPicture(side, side, density) { drawFiveStone(Offset(side / 2f, side / 2f), r, k) } }
    fun DrawScope.stone(color: Int, at: Offset, k: Float = 1f, lift: Float = 0f, alpha: Float = 1f) {
        if (alpha <= 0f) return
        drawContact(at + Offset(r * (.14f + lift * .4f), r * (.20f + lift * .5f)), r * (1.05f + lift * .1f) * k, r * (1.0f + lift * .1f) * k, (.55f - lift * .2f) * alpha)
        putPicture(maps[color], at - Offset(0f, lift * r * .8f), side * k, alpha = alpha)
    }
}
private object FiveStonesPictures { private val sets = LinkedHashMap<Int, FiveStonesSet>(); fun of(r: Float, d: Density) = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); FiveStonesSet(r, d) } }

/** The board seen from above, with its thick front edge showing. */
private class FiveStonesSpace(val side: Float) {
    val edge = side * .035f; val front = side * .03f; val face = side - front; val g = (side - edge * 2 - front) / 15.0f; val m = edge + g * .5f
    fun mid(p: Int) = Offset(m + p % 15 * g, m + p / 15 * g)
    fun at(o: Offset): Int { val x = ((o.x - m) / g + .5f).toInt().coerceIn(0, 14); val y = ((o.y - m) / g + .5f).toInt().coerceIn(0, 14); return y * 15 + x }
}

@Composable
internal fun FiveStonesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { FiveStonesTable(game, state, store, mode) } }

@Composable
private fun FiveStonesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FiveStonesState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: FiveStones.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now.moves) { FiveStones.board(now.moves) }; val over = board.over(); val line = remember(board) { FiveStones.line(board) }
    val blackMoves = board.turn == 1; val mine = friends || blackMoves == now.black
    val winner: Boolean? = when (board.winner) { 1 -> true; 2 -> false; else -> null }

    val drop = remember(session) { Animatable(1f) }; var busy by remember(session) { mutableStateOf(false) }
    var press by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<FiveStonesSpace?>(null) }
    fun start(next: FiveStonesState) { if (now.moves.isNotEmpty()) store.playClip("seed_scoop.wav", -9, .5f); now = next; hint = null; press = null; ready = false }

    fun play(p: Int) {
        if (board.cells[p] != 0) return
        var next = FiveStones.play(now, p); val after = FiveStones.board(next.moves)
        if (after.over() && mode != BoardMode.LEVELS) {
            val won = when (after.winner) { 1 -> now.black; 2 -> !now.black; else -> null }
            next = next.copy(tally = when (won) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && won == true) store.updateVaultBestScore(game, FiveStones.score(next, next.strength))
        }
        now = next; hint = null; press = null; busy = true
        scope.launch { drop.snapTo(0f); launch { delay(150); store.playClip("go_stone_slate.wav", (p * 7) % 5 - 2, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; drop.animateTo(1f, tween(260, easing = LinearEasing)); busy = false }
    }
    ComputerTurn(now.moves, !mine && !over && !closed, { thinking = it }, { busy }, 520, think = { stop -> val place = now; FiveStones.think(place, if (endless) place.strength else place.level, stop) }) { p -> if (board.cells.getOrNull(p) == 0) play(p) }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (busy) delay(30)
        if (winner != null) { val person = friends || winner == now.black
            spaceNow?.let { sp -> line.forEachIndexed { i, q -> sparks.burst(sp.mid(q), Color(0xFFFFD45E), sp.g, 8); if (person) store.playClip("disc_flip_${1 + i % 3}.wav", i * 2, .6f); delay(60) } }
            if (person) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f) }
        delay(1300)
        if (mode != BoardMode.LEVELS || winner == null) { ready = true; return@LaunchedEffect }
        closed = true
        if (winner == now.black) store.recordVaultWin(game, FiveStones.score(now), "Five in a row!", FiveStones.stars(now)) else store.recordVaultLoss(game, "The computer made five", "Block an open three before it grows into four.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { FiveStones.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && !over && !thinking && !busy); val go by rememberUpdatedState({ p: Int -> play(p) }); val cells by rememberUpdatedState(board.cells)
    val strength = if (endless) now.strength else level

    DuelTable(game, state, store, mode, strength, FiveStonesNames, now.black || friends, if (over) null else blackMoves,
        line = { first -> duelLine(if (over) (if (winner == null) "A draw" else if (winner == first) "Five in a row!" else "Good game") else null, mode, first == (now.black || friends), first == blackMoves, looking, if (now.moves.size < 2 && !friends) "You play ${if (now.black) "black" else "white"}" else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = FiveStones.canUndo(now) && !thinking && !closed && !busy && (!over || !ready), onUndo = { now = FiveStones.undo(now); hint = null; store.playClip("board_lift.wav") },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = null,
        onAgain = { black -> start(FiveStones.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(black = black, tally = now.tally, strength = now.strength)) },
        right = { first -> val density = LocalDensity.current; val set = remember(density) { FiveStonesPictures.of(with(density) { 12.dp.toPx() }, density) }; Canvas(Modifier.size(28.dp)) { with(set) { stone(if (first) 0 else 1, center) } } }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val sp = remember(side) { FiveStonesSpace(side.toFloat()) }; SideEffect { spaceNow = sp }
            val wood = remember(side) { boardPicture(side, side, density) { drawFiveStonesBoard(sp) } }; val set = remember(side) { FiveStonesPictures.of(sp.g * .46f, density) }
            val pulse = rememberPulse(hint != null || (line.isNotEmpty() && !busy))
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Five Stones board. ${if (over) (if (winner == null) "A draw" else "${if (winner == true) "Black" else "White"} made five") else "${if (blackMoves) "Black" else "White"} to play"}. ${board.count} stones down." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; down.consume()
                        fun near(o: Offset) = sp.at(o).takeIf { cells[it] == 0 }
                        press = near(down.position); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val n = near(ch.position); if (n != press) { press = n; if (n != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (ch.changedToUp() || !ch.pressed) break }
                        val p = press; press = null; if (p != null && free) go(p) else store.playClip("board_slide.wav", 0, .3f)
                    }
                }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge, sp.edge * 1.2f); drawImage(wood)
                val g = sp.g; val last = board.last(); val k = drop.value
                press?.let { p -> val m = sp.mid(p); for ((a, b) in listOf(Offset(sp.m, m.y) to Offset(sp.m + g * 14, m.y), Offset(m.x, sp.m) to Offset(m.x, sp.m + g * 14))) drawLine(Color(0xFFFFE9A8).copy(alpha = .75f), a, b, g * .07f) }
                with(set) {
                    for (p in 0 until 225) { val who = board.cells[p]; if (who == 0) continue
                        if (p == last && k < 1f) { val f = (k / .6f).coerceIn(0f, 1f); val bounce = if (k < .6f) (1 - f) * (1 - f) * 1.6f else sin((k - .6f) / .4f * 3.14f) * .12f; stone(who - 1, sp.mid(p), 1f + .10f * (1 - f), bounce, (f * 3f).coerceAtMost(1f)) }
                        else stone(who - 1, sp.mid(p)) }
                    press?.let { p -> stone(board.turn - 1, sp.mid(p), 1.04f, .35f, .62f) }
                }
                if (last >= 0 && line.isEmpty()) { val m = sp.mid(last); drawCircle(Color(0xFFE5484D), g * .12f, m); drawCircle(Color.White.copy(alpha = .7f), g * .12f, m, style = Stroke(g * .03f)) }
                if (line.isNotEmpty() && !busy) { val p = pulse(); val a = sp.mid(line.first()); val b = sp.mid(line.last())
                    for (q in line) { val m = sp.mid(q); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C2).copy(alpha = .7f), Color.Transparent), m, g * (.75f + .08f * p)), g * (.75f + .08f * p), m) }
                    drawLine(Color(0xFF5A3200).copy(alpha = .45f), a, b, g * .2f, StrokeCap.Round); drawLine(Color(0xFFFFE27A), a, b, g * .12f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .5f + .4f * p), a, b, g * .04f, StrokeCap.Round) }
                hint?.let { p -> val m = sp.mid(p); val q = pulse(); drawCircle(Color(0xFF5A3200).copy(alpha = .55f), g * (.42f + .06f * q), m, style = Stroke(g * .14f)); drawCircle(Color(0xFFFFC93C), g * (.42f + .06f * q), m, style = Stroke(g * .09f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            DuelRound(ready && over && !closed, mode, strength, FiveStonesNames, now.black || friends, winner, if (winner == null) "The board is full." else "Five in a row.", now.tally) { store.playTap(); start(if (mode == BoardMode.LEVELS) FiveStones.new(level, Random.nextInt(1, 1_000_000)) else FiveStones.next(now, winner?.let { it == now.black }, Random.nextInt(1, 1_000_000))) }
        }
    }
}

/** A thick board of golden wood: grain, ink lines, five star points, and its front edge in shade. */
private fun DrawScope.drawFiveStonesBoard(sp: FiveStonesSpace) {
    val w = size.width; val g = sp.g; val face = Rect(0f, 0f, w, sp.face); val r = CornerRadius(sp.edge * .6f)
    // The front edge, end grain in shade.
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF9A6434), Color(0xFF6B3E1C)), sp.face - sp.edge, w), Offset(0f, sp.edge), Size(w, w - sp.edge), r)
    clipRect(0f, 0f, w, sp.face) { drawRoundRect(Color(0xFFE8BC74), face.topLeft, face.size, r) }
    drawWood(Rect(sp.edge * .3f, sp.edge * .3f, w - sp.edge * .3f, sp.face - sp.edge * .3f), FiveStonesKaya, 31, strong = .32f)
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent, Color.Black.copy(alpha = .10f)), Offset.Zero, Offset(w, sp.face)), Offset.Zero, Size(w, sp.face))
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent, Color.Black.copy(alpha = .30f)), Offset.Zero, Offset(w, sp.face)), Offset(1f, 1f), Size(w - 2f, sp.face - 2f), r, style = Stroke(sp.edge * .25f))
    val ink = Color(0xFF3B220F)
    for (i in 0..14) { val a = sp.m + i * g; val wdt = if (i == 0 || i == 14) g * .05f else g * .028f
        drawLine(ink.copy(alpha = .78f), Offset(sp.m, a), Offset(sp.m + g * 14, a), wdt); drawLine(ink.copy(alpha = .78f), Offset(a, sp.m), Offset(a, sp.m + g * 14), wdt) }
    for ((x, y) in listOf(3 to 3, 11 to 3, 7 to 7, 3 to 11, 11 to 11)) drawCircle(ink, g * .10f, Offset(sp.m + x * g, sp.m + y * g))
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.fiveStonesPiece(o: Offset, g: Float, n: Int, stones: Map<Pair<Int, Int>, Int>, extra: DrawScope.(FiveStonesSet, (Int, Int) -> Offset) -> Unit = { _, _ -> }) {
    val s = g * n; val e = g * .5f
    for (i in 4 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), o - Offset(e + i * 2f, e - i * 3f), Size(s + e * 2 + i * 4f, s + e * 2 + i * 2f), CornerRadius(e))
    drawRoundRect(Color(0xFF7A4A22), o - Offset(e, e) + Offset(0f, e * .5f), Size(s + e * 2, s + e * 2), CornerRadius(e))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF6D9A0), Color(0xFFE2B36A), Color(0xFFD1A055)), o - Offset(e, e), o + Offset(s + e, s + e)), o - Offset(e, e), Size(s + e * 2, s + e * 2), CornerRadius(e))
    fun m(x: Int, y: Int) = o + Offset((x + .5f) * g, (y + .5f) * g)
    for (i in 0 until n) { drawLine(Color(0xFF3B220F).copy(alpha = .7f), m(0, i), m(n - 1, i), g * .035f); drawLine(Color(0xFF3B220F).copy(alpha = .7f), m(i, 0), m(i, n - 1), g * .035f) }
    val set = FiveStonesPictures.of(g * .46f, this); with(set) { for ((p, c) in stones) stone(c, m(p.first, p.second)) }; extra(set, ::m)
}

internal val FiveStonesCover: DrawScope.(TextMeasurer) -> Unit = {
    val g = minOf(size.width, size.height) * .84f / 6.2f; val o = Offset(size.width / 2 - g * 3, size.height / 2 - g * 3)
    val st = HashMap<Pair<Int, Int>, Int>(); for (i in 0..4) st[i to 4 - i] = 0; for ((x, y) in listOf(1 to 1, 2 to 1, 4 to 3, 3 to 4, 0 to 3, 5 to 2)) st[x to y] = 1
    fiveStonesPiece(o, g, 6, st) { _, m -> drawLine(Color(0xFFFFE27A), m(0, 4), m(4, 0), g * .12f, StrokeCap.Round); for (i in 0..4) drawCircle(Color(0xFFFFE27A), g * .48f, m(i, 4 - i), style = Stroke(g * .06f)) }
}

private fun fiveStonesSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.fiveStonesPage(stones: Map<Pair<Int, Int>, Int>, extra: DrawScope.(FiveStonesSet, (Int, Int) -> Offset) -> Unit) { val g = minOf(size.width / 7.6f, size.height / 7.2f); fiveStonesPiece(Offset(size.width / 2 - g * 3.5f, size.height / 2 - g * 3.5f), g, 7, stones, extra) }

internal val FiveStonesGuide = listOf(
    GuidePage("Place a stone", "Touch a point where the lines cross. Slide to adjust, then let go.", 3.6f) { t, _ ->
        fiveStonesPage(mapOf((3 to 3) to 1, (2 to 4) to 0, (4 to 2) to 1)) { set, m -> val k = fiveStonesSwell(t, 1.4f, 1.7f); val at = m(3, 4)
            if (t in .5f..1.4f) { drawLine(Color(0xFFFFE9A8).copy(alpha = .75f), m(0, 4), m(6, 4), 4f); drawLine(Color(0xFFFFE9A8).copy(alpha = .75f), m(3, 0), m(3, 6), 4f); with(set) { stone(0, at, 1.04f, .35f, .6f) } }
            if (t > 1.4f) with(set) { stone(0, at, 1f + .1f * (1 - k), (1 - k) * 1.2f, k) }
            drawFinger(at + Offset(0f, set.r * .9f), set.r * 2.4f, 1f - fiveStonesSwell(t, 1.5f, 1.9f), pressed = t in .5f..1.4f) }
    },
    GuidePage("Five in a row wins", "Line up five of your stones across, down or on a slant.", 3.6f) { t, _ ->
        val n = (t / .4f).toInt().coerceIn(0, 5); val st = HashMap<Pair<Int, Int>, Int>(); for (i in 0 until n) st[(1 + i) to (5 - i)] = 0; for ((x, y) in listOf(2 to 2, 4 to 4, 1 to 3)) st[x to y] = 1
        fiveStonesPage(st) { _, m -> if (n == 5) { val p = .5f + .5f * sin(t * 6f); drawLine(Color(0xFFFFE27A), m(1, 5), m(5, 1), 9f + 4f * p, StrokeCap.Round) } }
    },
    GuidePage("Stop open threes", "Three in a line with both ends free soon becomes four. Block one end in time.", 4f) { t, _ ->
        val k = fiveStonesSwell(t, 1.4f, 1.7f); val st = mutableMapOf((2 to 3) to 1, (3 to 3) to 1, (4 to 3) to 1, (3 to 2) to 0, (2 to 4) to 0)
        fiveStonesPage(st) { set, m -> val warn = (1f - k) * (.5f + .5f * sin(t * 8f)); for (x in listOf(1, 5)) drawCircle(Color(0xFFE5484D), set.r * 1.05f, m(x, 3), style = Stroke(set.r * .2f), alpha = .4f + .5f * warn)
            if (t > 1.4f) with(set) { stone(0, m(5, 3), 1f + .1f * (1 - k), (1 - k) * 1.2f, k) } }
    },
    GuidePage("Grow with the computer", "Every level it reads your threats a little better. Undo and hints are always there, or play a friend.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val set = FiveStonesPictures.of(size.minDimension * .08f, this); with(set) { for (i in 0..4) stone(i % 2, Offset(size.width * (.14f + .18f * i), size.height * .74f), if (i == n) 1.1f else .9f, 0f, if (i <= n) 1f else .35f) }
    }
)
