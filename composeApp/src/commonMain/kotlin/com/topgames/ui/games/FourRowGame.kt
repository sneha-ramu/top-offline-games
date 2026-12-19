package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.*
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val FourRowNames = "Red" to "Gold"
private val FourRowColors = listOf(Color(0xFFE0323F), Color(0xFFF5B42A))
/** Lacquered blue wood for the frame. */
private val FourRowLacquer = WoodTone(Color(0xFF5B8BD8), Color(0xFF2D5BB0), Color(0xFF14336F))

/** A thick disc seen from the front: rim, groove, a raised middle and a sign, a ring on red and a star on gold, so colour is never the only clue. */
private fun DrawScope.drawFourRowDisc(c: Offset, r: Float, color: Int) {
    val col = FourRowColors[color]; val deep = lerp(col, Color(0xFF2A0712), if (color == 0) .55f else .50f); val lit = lerp(col, Color.White, if (color == 0) .40f else .55f)
    drawCircle(deep, r, c)
    drawCircle(Brush.linearGradient(listOf(lit, col, deep), c - Offset(r, r), c + Offset(r, r)), r * .97f, c)
    drawCircle(Brush.linearGradient(listOf(lerp(col, deep, .25f), col, lerp(col, lit, .5f)), c - Offset(r * .8f, r * .8f), c + Offset(r * .8f, r * .8f)), r * .80f, c)
    // A groove that light catches on its far side.
    drawCircle(Brush.linearGradient(listOf(deep.copy(alpha = .85f), Color.Transparent, lit.copy(alpha = .9f)), c - Offset(r * .6f, r * .6f), c + Offset(r * .6f, r * .6f)), r * .66f, c, style = Stroke(r * .07f))
    drawCircle(Brush.linearGradient(listOf(lit, col, lerp(col, deep, .3f)), c - Offset(r * .55f, r * .55f), c + Offset(r * .55f, r * .55f)), r * .55f, c)
    if (color == 0) {
        drawCircle(deep.copy(alpha = .55f), r * .25f, c + Offset(r * .03f, r * .04f), style = Stroke(r * .10f))
        drawCircle(lit.copy(alpha = .9f), r * .25f, c - Offset(r * .015f, r * .02f), style = Stroke(r * .075f))
    } else {
        val star = Path().also { raceStar(it, c + Offset(r * .03f, r * .04f), r * .30f) }; drawPath(star, deep.copy(alpha = .55f))
        val top = Path().also { raceStar(it, c, r * .30f) }; drawPath(top, Brush.linearGradient(listOf(Color.White.copy(alpha = .95f), lit, col), c - Offset(r * .3f, r * .3f), c + Offset(r * .3f, r * .3f)))
    }
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), c - Offset(r * .42f, r * .50f), r * .45f), c - Offset(r * .85f, r * .88f), Size(r * .9f, r * .62f))
    drawCircle(Color.Black.copy(alpha = .30f), r * .985f, c, style = Stroke(r * .03f))
}

private class FourRowDiscs(val r: Float, density: Density) {
    private val side = (r * 2.1f).toInt() + 2
    private val maps = listOf(0, 1).map { k -> boardPicture(side, side, density) { drawFourRowDisc(Offset(side / 2f, side / 2f), r, k) } }
    fun DrawScope.disc(color: Int, at: Offset, k: Float = 1f, alpha: Float = 1f) { if (alpha > 0f) putPicture(maps[color], at, side * k, alpha = alpha) }
}
private object FourRowPictures { private val sets = LinkedHashMap<Int, FourRowDiscs>(); fun of(r: Float, d: Density) = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); FourRowDiscs(r, d) } }

/** Where things are, in pixels. One unit is the step from hole to hole. */
private const val FourRowRatio = 7.64f / 8.25f
private fun fourRowSpace(w: Float, h: Float): FourRowSpace { val c = minOf(w / 7.64f, h / 8.25f); return FourRowSpace(c, (w - c * 7.64f) / 2, (h - c * 8.25f) / 2) }
private class FourRowSpace(val c: Float, val ox: Float, val oy: Float) {
    val frame = Rect(ox + c * .12f, oy + c * 1.05f, ox + c * 7.52f, oy + c * 7.75f)
    val hover = oy + c * .55f; val hole = c * .43f; val disc = c * .385f
    fun x(col: Float) = ox + c * (.32f + col + .5f)
    fun y(row: Int) = frame.top + c * (.28f + 5 - row + .5f)
    fun mid(col: Int, row: Int) = Offset(x(col.toFloat()), y(row))
    fun col(px: Float) = ((px - ox - c * .32f) / c - .5f).roundToInt().coerceIn(0, 6)
    /** How far a disc falls from above the frame to [row], in units. */
    fun fall(row: Int) = (y(row) - hover) / c
}

/** A disc on its way: along the top, then down, then two small bounces. Times in ms. */
private class FourRowDrop(val col: Int, val row: Int, val color: Int, val from: Float, fall: Float) {
    val slide = if (abs(from - col) > .05f) (110 + 45 * abs(from - col)).toInt() else 0
    val down = (360 * sqrt(fall / 6.6f)).toInt().coerceAtLeast(120)
    val land = slide + down; val total = land + 140
    fun place(t: Float, sp: FourRowSpace): Offset {
        if (t < slide) { val k = (t / slide).let { it * it * (3 - 2 * it) }; return Offset(sp.x(from + (col - from) * k), sp.hover) }
        val u = t - slide; val end = sp.y(row)
        if (u < down) { val k = u / down; return Offset(sp.x(col.toFloat()), sp.hover + (end - sp.hover) * k * k) }
        val v = u - down
        val up = when { v < 80 -> { val k = v / 80; .13f * 4 * k * (1 - k) }; v < 130 -> { val k = (v - 80) / 50; .04f * 4 * k * (1 - k) }; else -> 0f }
        return Offset(sp.x(col.toFloat()), end - up * sp.c)
    }
}

@Composable
internal fun FourRowGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { FourRowTable(game, state, store, mode) } }

@Composable
private fun FourRowTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FourRowState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: FourRow.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now.moves) { FourRow.board(now.moves) }; val over = remember(board) { board.over() }; val line = remember(now.moves) { FourRow.line(now.moves) }
    val legal = remember(board) { if (over) emptyList() else FourRow.legal(board) }
    val redMoves = board.redMoves; val mine = friends || redMoves == now.red; val mover = if (redMoves) 0 else 1
    val winner: Boolean? = if (board.won()) !redMoves else null

    var show by remember(session) { mutableStateOf<FourRowDrop?>(null) }; val run = remember(session) { Animatable(0f) }
    var spill by remember(session) { mutableStateOf<List<Triple<Int, Int, Int>>>(emptyList()) }; val spillRun = remember(session) { Animatable(0f) }
    var aim by remember(session) { mutableStateOf(3) }; var pressing by remember(session) { mutableStateOf(false) }; val aimX = remember(session) { Animatable(3f) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<FourRowSpace?>(null) }
    LaunchedEffect(aim) { aimX.animateTo(aim.toFloat(), spring(dampingRatio = .72f, stiffness = 520f)) }

    fun start(next: FourRowState) {
        val b = FourRow.board(now.moves); spill = (0..6).flatMap { c -> (0 until b.height(c)).map { r -> Triple(c, r, if (b.reds and FourRow.bit(c, r) != 0L) 0 else 1) } }
        now = next; hint = null; show = null; ready = false; aim = 3
        if (spill.isNotEmpty()) scope.launch { store.playClip("seed_scoop.wav", -7, .7f); spillRun.snapTo(0f); spillRun.animateTo(1f, tween(620, easing = LinearEasing)); spill = emptyList() }
    }
    fun drop(col: Int) {
        if (!board.canPlay(col) || show != null) return
        val sp = spaceNow ?: return; val row = board.height(col); val color = mover
        var next = FourRow.play(now, col); val after = FourRow.board(next.moves)
        if (after.over() && mode != BoardMode.LEVELS) {
            val won = if (after.won()) (!after.redMoves) == now.red else null
            next = next.copy(tally = when (won) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && won == true) store.updateVaultBestScore(game, FourRow.score(next, next.strength))
        }
        val d = FourRowDrop(col, row, color, aimX.value, sp.fall(row)); show = d; now = next; hint = null; aim = col
        scope.launch {
            run.snapTo(0f); launch { delay(d.land.toLong()); store.playClip("fourrow_drop_${1 + next.moves.size % 3}.wav", (5 - row) / 2, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            run.animateTo(d.total.toFloat(), tween(d.total, easing = LinearEasing)); show = null; aimX.snapTo(col.toFloat())
        }
    }
    ComputerTurn(now.moves, !mine && !over && !closed, { thinking = it }, { show != null || spill.isNotEmpty() }, 560, think = { stop -> val place = now; FourRow.think(place, if (endless) place.strength else place.level, stop) }) { c -> if (c in legal) drop(c) }
    // When four light up: sparks along the line, a rising tune for a person, a quiet knock for the computer.
    LaunchedEffect(line, show == null) {
        if (line.isEmpty() || show != null) return@LaunchedEffect
        val sp = spaceNow ?: return@LaunchedEffect; val col = FourRowColors[if (winner == true) 0 else 1]
        val person = friends || winner == now.red
        line.forEachIndexed { i, (c, r) -> sparks.burst(sp.mid(c, r), lerp(col, Color.White, .3f), sp.c, 9); if (person) store.playClip("disc_flip_${1 + i % 3}.wav", i * 2, .7f); delay(70) }
        if (person) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f)
    }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (show != null) delay(30); delay(1300)
        if (mode != BoardMode.LEVELS || winner == null) { ready = true; return@LaunchedEffect }
        closed = true
        if (winner == now.red) store.recordVaultWin(game, FourRow.score(now), "Four in a row!", FourRow.stars(now)) else store.recordVaultLoss(game, "The computer made four", "Watch for three in a line with a gap. Fill the gap first.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { FourRow.hint(place) { !isActive } }; if (now == place) { hint = m; aim = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && !over && !thinking && show == null && spill.isEmpty()); val go by rememberUpdatedState({ c: Int -> drop(c) })
    val strength = if (endless) now.strength else level; val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    DuelTable(game, state, store, mode, strength, FourRowNames, now.red || friends, if (over) null else redMoves,
        line = { first -> duelLine(if (over) (if (winner == null) "A draw" else if (winner == first) "Four in a row!" else "Good game")
            else if (first == redMoves && free && pressing) "Release to drop"
            else if (first == redMoves && free && !looking && hint == null && now.moves.isEmpty()) "Tap a column"
            else null, mode, first == (now.red || friends), first == redMoves, looking, if (now.moves.size < 2 && !friends) "You play ${if (now.red) "red" else "gold"}" else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = FourRow.canUndo(now) && !thinking && !closed && show == null && (!over || !ready), onUndo = { now = FourRow.undo(now); hint = null; store.playClip("board_slide.wav") },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = null,
        onAgain = { red -> start(FourRow.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(red = red, tally = now.tally, strength = now.strength)) },
        ratio = { FourRowRatio },
        right = { first -> val density = LocalDensity.current; val set = remember(density) { FourRowPictures.of(with(density) { 13.dp.toPx() }, density) }; Canvas(Modifier.size(30.dp)) { with(set) { disc(if (first) 0 else 1, center) } } }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val density = LocalDensity.current
            val sp = remember(w, h) { fourRowSpace(w.toFloat(), h.toFloat()) }; SideEffect { spaceNow = sp }
            val back = remember(w, h) { boardPicture(w, h, density) { drawFourRowBack(sp) } }; val front = remember(w, h) { boardPicture(w, h, density) { drawFourRowFront(sp) } }
            val set = remember(w, h) { FourRowPictures.of(sp.disc, density) }; val pulse = rememberPulse(hint != null || (line.isNotEmpty() && show == null))
            val bob = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)))
            Canvas(Modifier.fillMaxSize().focusRequester(focus).focusable()
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown || !free) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionLeft -> { aim = (aim - 1).coerceAtLeast(0); true }; Key.DirectionRight -> { aim = (aim + 1).coerceAtMost(6); true }
                        Key.DirectionDown, Key.Enter, Key.Spacebar, Key.NumPadEnter -> { go(aim); true }
                        Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven -> { val c = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven).indexOf(e.key); aim = c; go(c); true }
                        else -> false
                    }
                }
                .semantics { contentDescription = "Four in a Row frame. ${if (over) (if (winner == null) "A draw" else "${if (winner == true) "Red" else "Gold"} made four") else "${if (redMoves) "Red" else "Gold"} to play"}. Discs in each column: ${(0..6).joinToString(" ") { "${board.height(it)}" }}." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; down.consume()
                        runCatching { focus.requestFocus() }
                        aim = sp.col(down.position.x); pressing = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        var off = false
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                            val c = sp.col(ch.position.x); if (c != aim) { aim = c; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            // Sliding far below the frame lets go without dropping.
                            off = ch.position.y > size.height + 40.dp.toPx()
                            if (ch.changedToUp() || !ch.pressed) break
                        }
                        pressing = false; if (!off && free) { if (board.canPlay(aim)) go(aim) else store.playClip("board_slide.wav", 0, .35f) }
                    }
                }) {
                val c = sp.c; val d = show; val t = run.value
                drawImage(back)
                // Discs live between the back and the frame, so they show only through the holes.
                clipRect(sp.frame.left, 0f, sp.frame.right, sp.frame.bottom - c * .1f) {
                    with(set) {
                        val k = spillRun.value
                        for ((col, row, color) in spill) { val wait = (6 - col) * .05f + row * .02f; val f = ((k - wait) / (1 - wait)).coerceIn(0f, 1f); disc(color, sp.mid(col, row) + Offset(0f, f * f * c * 8f)) }
                        val shown = if (d != null) now.moves.dropLast(1) else now.moves; val b = if (d != null) FourRow.board(shown) else board
                        for (col in 0..6) for (row in 0 until b.height(col)) disc(if (b.reds and FourRow.bit(col, row) != 0L) 0 else 1, sp.mid(col, row))
                        // Where the next disc would land.
                        val ghost = if (free && (pressing || hint != null)) (hint.takeIf { !pressing } ?: aim) else null
                        if (ghost != null && board.canPlay(ghost)) disc(mover, sp.mid(ghost, board.height(ghost)), alpha = .32f)
                        if (d != null) disc(d.color, d.place(t, sp))
                    }
                }
                drawImage(front)
                // The disc waiting above the frame on your turn.
                if (free) { val x = sp.x(aimX.value); val y = sp.hover - c * (.05f + .04f * sin(bob.value * 2 * PI.toFloat())) * (if (pressing) 0f else 1f) + (if (pressing) c * .08f else 0f)
                    if (pressing) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .20f), Color.White.copy(alpha = .05f)), sp.frame.top, sp.frame.bottom), Offset(sp.x(aimX.value) - c * .5f, sp.frame.top + c * .1f), Size(c, sp.frame.height - c * .4f))
                    with(set) { disc(mover, Offset(x, y), if (pressing) 1.06f else 1f) } }
                if (d != null && run.value < d.slide + 4f) with(set) { disc(d.color, d.place(t, sp)) }
                now.moves.lastOrNull()?.takeIf { d == null && line.isEmpty() }?.let { col -> val m = sp.mid(col, board.height(col) - 1); drawCircle(Color.White.copy(alpha = .55f), sp.hole * .98f, m, style = Stroke(c * .035f)) }
                if (line.isNotEmpty() && d == null) {
                    val p = pulse(); val a = sp.mid(line.first().first, line.first().second); val b = sp.mid(line.last().first, line.last().second)
                    for ((col, row) in line) { val m = sp.mid(col, row); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C2).copy(alpha = .75f), Color(0xFFFFC93C).copy(alpha = .35f), Color.Transparent), m, c * (.62f + .06f * p)), c * (.62f + .06f * p), m); drawCircle(Color(0xFFFFE27A), sp.hole * (1.02f + .04f * p), m, style = Stroke(c * .07f)) }
                    drawLine(Color(0xFF5A3200).copy(alpha = .45f), a, b, c * .17f, StrokeCap.Round); drawLine(Color(0xFFFFE27A), a, b, c * .11f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .55f + .35f * p), a, b, c * .04f, StrokeCap.Round)
                }
                hint?.takeIf { free }?.let { col -> val p = pulse(); val x = sp.x(col.toFloat()); val tip = Offset(x, sp.frame.top - c * .02f + c * .06f * p)
                    val arrow = Path().apply { moveTo(tip.x, tip.y); lineTo(tip.x - c * .22f, tip.y - c * .26f); lineTo(tip.x + c * .22f, tip.y - c * .26f); close() }
                    drawPath(arrow, Color(0xFF5A3200).copy(alpha = .55f), style = Stroke(c * .07f, join = StrokeJoin.Round)); drawPath(arrow, Color(0xFFFFC93C)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            DuelRound(ready && over && !closed, mode, strength, FourRowNames, now.red || friends, winner, if (winner == null) "The frame is full." else "Four in a row.", now.tally) { store.playTap(); start(if (mode == BoardMode.LEVELS) FourRow.new(level, Random.nextInt(1, 1_000_000)) else FourRow.next(now, winner?.let { it == now.red }, Random.nextInt(1, 1_000_000))) }
        }
    }
}

// ==================== THE FRAME ====================

/** Behind the holes: the dark inside of the frame with its thin walls, and the shadow on the table. */
private fun DrawScope.drawFourRowBack(sp: FourRowSpace) {
    val c = sp.c; val f = sp.frame
    drawBoardShadow(Rect(f.left + c * .1f, f.top + c * .2f, f.right - c * .1f, f.bottom + c * .25f), c * .3f, c * .35f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF0B1630), Color(0xFF111F44), Color(0xFF0A1229)), f.top, f.bottom), f.topLeft, f.size, CornerRadius(c * .22f))
    for (i in 0..7) { val x = sp.ox + c * (.32f + i); drawLine(Color(0xFF3E5E9E).copy(alpha = .45f), Offset(x, f.top + c * .2f), Offset(x, f.bottom - c * .3f), c * .05f); drawLine(Color.Black.copy(alpha = .4f), Offset(x + c * .04f, f.top + c * .2f), Offset(x + c * .04f, f.bottom - c * .3f), c * .03f) }
}

/** The lacquered frame with its holes, bevelled edges, brass and feet. */
private fun DrawScope.drawFourRowFront(sp: FourRowSpace, cols: Int = 7, rows: Int = 6) {
    val c = sp.c; val f = sp.frame; val radius = CornerRadius(c * .22f)
    // Feet first: the frame stands in two curved wooden stands.
    for (side in listOf(0, 1)) {
        val mx = if (side == 0) f.left + c * .55f else f.right - c * .55f; val top = f.bottom - c * .55f; val low = f.bottom + c * .47f
        drawContact(Offset(mx + c * .1f, low - c * .02f), c * 1.0f, c * .14f, .55f)
        val foot = Path().apply { moveTo(mx - c * .42f, top); lineTo(mx + c * .42f, top); cubicTo(mx + c * .5f, low - c * .35f, mx + c * .72f, low - c * .1f, mx + c * .70f, low); lineTo(mx - c * .70f, low); cubicTo(mx - c * .72f, low - c * .1f, mx - c * .5f, low - c * .35f, mx - c * .42f, top); close() }
        val box = Rect(mx - c * .72f, top, mx + c * .72f, low)
        drawPath(foot, Color(0xFF2B1609)); clipPath(foot) { drawWood(box, Woods.Walnut, 70 + side, along = true, strong = .6f); drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent, Color.Black.copy(alpha = .40f)), box.left, box.right), box.topLeft, box.size); drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .30f)), box.top, box.bottom), box.topLeft, box.size) }
        drawLine(Color(0xFFFFE2B8).copy(alpha = .35f), Offset(mx - c * .66f, low - c * .05f), Offset(mx + c * .66f, low - c * .05f), c * .03f, StrokeCap.Round)
    }
    val body = Path().apply { fillType = PathFillType.EvenOdd; addRoundRect(RoundRect(f, radius)); for (col in 0 until cols) for (row in 0 until rows) addOval(Rect(sp.mid(col, row), sp.hole)) }
    clipPath(body) {
        drawWood(f, FourRowLacquer, 7, along = true, strong = .5f)
        drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .22f), .12f to Color.White.copy(alpha = .05f), .8f to Color.Transparent, 1f to Color.Black.copy(alpha = .30f), startY = f.top, endY = f.bottom), f.topLeft, f.size)
        drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .10f), Color.Transparent, Color.Black.copy(alpha = .14f)), f.left, f.right), f.topLeft, f.size)
        // A long soft shine across the lacquer.
        drawPath(Path().apply { moveTo(f.left, f.top + c * 1.6f); lineTo(f.left + c * 2.2f, f.top); lineTo(f.left + c * 3.1f, f.top); lineTo(f.left, f.top + c * 2.6f); close() }, Color.White.copy(alpha = .06f))
    }
    for (col in 0 until cols) for (row in 0 until rows) {
        val m = sp.mid(col, row); val r = sp.hole
        // The chamfer round each hole: light on the lower right, dark on the upper left. Then the wall's shadow falling on what is inside.
        drawCircle(Brush.linearGradient(listOf(Color(0xFF07122B).copy(alpha = .85f), Color.Transparent, Color(0xFFCFE0FF).copy(alpha = .9f)), m - Offset(r, r), m + Offset(r, r)), r + c * .03f, m, style = Stroke(c * .07f))
        clipPath(Path().apply { addOval(Rect(m, r)) }) {
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addOval(Rect(m, r)); addOval(Rect(m + Offset(c * .09f, c * .11f), r)) }, Color(0xFF020713).copy(alpha = .62f))
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addOval(Rect(m, r)); addOval(Rect(m - Offset(c * .03f, c * .035f), r)) }, Color(0xFF9FC0FF).copy(alpha = .35f))
        }
    }
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .55f), Color.White.copy(alpha = .08f), Color.Black.copy(alpha = .45f)), f.topLeft, f.bottomRight), f.topLeft + Offset(c * .02f, c * .02f), Size(f.width - c * .04f, f.height - c * .04f), radius, style = Stroke(c * .04f))
    drawRoundRect(Color(0xFF071233).copy(alpha = .8f), f.topLeft, f.size, radius, style = Stroke(c * .02f))
    // Brass caps on the corners and a plate on the foot rail.
    for ((x, y) in listOf(f.left + c * .16f to f.top + c * .15f, f.right - c * .16f to f.top + c * .15f, f.left + c * .16f to f.bottom - c * .21f, f.right - c * .16f to f.bottom - c * .21f)) fourRowRivet(Offset(x, y), c * .075f)
    val plate = Rect(f.center.x - c * .9f, f.bottom - c * .33f, f.center.x + c * .9f, f.bottom - c * .1f)
    drawRoundRect(Color.Black.copy(alpha = .35f), plate.topLeft + Offset(0f, c * .02f), plate.size, CornerRadius(c * .1f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFE7A8), Color(0xFFC08A35), Color(0xFFF3CD7A), Color(0xFF8F5E1E)), plate.topLeft, plate.bottomRight), plate.topLeft, plate.size, CornerRadius(c * .1f))
    for (i in 0..3) { val q = Offset(plate.left + c * (.48f + i * .28f), plate.center.y); drawCircle(Color(0xFF6A4214).copy(alpha = .55f), c * .062f, q + Offset(c * .01f, c * .012f)); drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF4C8), Color(0xFFB98232)), q - Offset(c * .06f, c * .06f), q + Offset(c * .06f, c * .06f)), c * .055f, q) }
}
private fun DrawScope.fourRowRivet(m: Offset, r: Float) { drawCircle(Color.Black.copy(alpha = .4f), r, m + Offset(r * .2f, r * .3f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C8), Color(0xFFD9A645), Color(0xFF7A4E16)), m - Offset(r * .35f, r * .4f), r * 1.4f), r, m) }

// ==================== COVER AND GUIDE ====================

/** A small piece of frame for the cover and the guide: [discs] gives the colour in each hole (or -1). */
private fun DrawScope.fourRowPiece(sp: FourRowSpace, cols: Int, rows: Int, discs: (Int, Int) -> Int, extra: DrawScope.(FourRowDiscs) -> Unit = {}) {
    val set = FourRowPictures.of(sp.disc, this); val f = Rect(sp.frame.left, sp.frame.top, sp.ox + sp.c * (cols + .52f), sp.frame.top + sp.c * (rows + .70f))
    drawRoundRect(Color(0xFF0B1630), f.topLeft, f.size, CornerRadius(sp.c * .22f))
    with(set) { for (col in 0 until cols) for (row in 0 until rows) { val k = discs(col, row); if (k >= 0) disc(k, pieceMid(sp, col, row, rows)) }; extra(set) }
    val c = sp.c; val body = Path().apply { fillType = PathFillType.EvenOdd; addRoundRect(RoundRect(f, CornerRadius(c * .22f))); for (col in 0 until cols) for (row in 0 until rows) addOval(Rect(pieceMid(sp, col, row, rows), sp.hole)) }
    clipPath(body) { drawRect(Brush.linearGradient(listOf(Color(0xFF5B8BD8), Color(0xFF2D5BB0), Color(0xFF173A7A)), f.topLeft, f.bottomRight), f.topLeft, f.size); drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .2f), Color.Transparent, Color.Black.copy(alpha = .25f)), f.top, f.bottom), f.topLeft, f.size) }
    for (col in 0 until cols) for (row in 0 until rows) { val m = pieceMid(sp, col, row, rows); val r = sp.hole; drawCircle(Brush.linearGradient(listOf(Color(0xFF07122B).copy(alpha = .75f), Color.Transparent, Color(0xFFB9D2FF).copy(alpha = .7f)), m - Offset(r, r), m + Offset(r, r)), r + c * .025f, m, style = Stroke(c * .055f)) }
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .5f), Color.Black.copy(alpha = .4f)), f.topLeft, f.bottomRight), f.topLeft, f.size, CornerRadius(c * .22f), style = Stroke(c * .04f))
}
private fun pieceMid(sp: FourRowSpace, col: Int, row: Int, rows: Int) = Offset(sp.x(col.toFloat()), sp.frame.top + sp.c * (.28f + rows - 1 - row + .5f))
/** A frame of [cols] by [rows] holes, as large as fits and centred, with room above for a falling disc. */
private fun DrawScope.fourRowPieceSpace(cols: Int, rows: Int, scale: Float = .86f): FourRowSpace {
    val c = minOf(size.width * scale / (cols + .64f), size.height * scale / (rows + 1.9f))
    return FourRowSpace(c, size.width / 2 - c * (cols + .64f) / 2, size.height / 2 - c * (rows + 1.9f) / 2 + c * .15f)
}

internal val FourRowCover: DrawScope.(TextMeasurer) -> Unit = {
    val sp = fourRowPieceSpace(4, 3)
    fourRowPiece(sp, 4, 3, { x, y -> when (x to y) { 0 to 0, 1 to 1, 2 to 2, 3 to 0, 1 to 0 -> 0; 2 to 0, 2 to 1, 3 to 1, 0 to 1 -> 1; else -> -1 } })
    val m = listOf(0 to 0, 1 to 1, 2 to 2).map { (x, y) -> pieceMid(sp, x, y, 3) }
    for (p in m) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C2).copy(alpha = .7f), Color.Transparent), p, sp.c * .62f), sp.c * .62f, p); drawCircle(Color(0xFFFFE27A), sp.hole * 1.03f, p, style = Stroke(sp.c * .07f)) }
    with(FourRowPictures.of(sp.disc, this)) { disc(0, Offset(sp.x(3f), sp.frame.top - sp.c * .62f)) }
}

private fun fourRowSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

internal val FourRowGuide = listOf(
    GuidePage("Drop a disc", "Touch a column and let go. Your disc falls to the lowest free hole.", 3.6f) { t, _ ->
        val sp = fourRowPieceSpace(5, 4, .80f); val k = fourRowSwell(t, 1.2f, 1.6f)
        fourRowPiece(sp, 5, 4, { x, y -> when (x to y) { 0 to 0, 2 to 1 -> 0; 1 to 0, 2 to 0 -> 1; else -> -1 } }) { set ->
            if (t > 1.2f) { val from = sp.frame.top - sp.c * .6f; val to = pieceMid(sp, 3, 0, 4).y; with(set) { disc(0, Offset(sp.x(3f), from + (to - from) * k * k)) } }
        }
        val x = sp.x(1f + 2f * fourRowSwell(t, .4f, 1.0f)); if (t < 1.2f) with(FourRowPictures.of(sp.disc, this)) { disc(0, Offset(x, sp.frame.top - sp.c * .6f)) }
        drawFinger(Offset(x, sp.frame.top + sp.c * 1.2f), sp.c * .9f, 1f - fourRowSwell(t, 1.3f, 1.7f), pressed = t in .3f..1.2f)
    },
    GuidePage("Four in a line wins", "Across, up and down, or on a slant: four of your discs in a line win the game.", 4.5f) { t, _ ->
        val sp = fourRowPieceSpace(5, 4, .80f); val which = (t / 1.5f).toInt().coerceIn(0, 2)
        val lines = listOf(listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0), listOf(4 to 0, 4 to 1, 4 to 2, 4 to 3), listOf(0 to 0, 1 to 1, 2 to 2, 3 to 3))
        val on = lines[which]; val p = .5f + .5f * sin(t * 6f)
        fourRowPiece(sp, 5, 4, { x, y -> if (x to y in on) 0 else if ((x + y * 2) % 3 == 0 && y < 2) 1 else -1 })
        for ((x, y) in on) { val m = pieceMid(sp, x, y, 4); drawCircle(Color(0xFFFFE27A), sp.hole * (1.03f + .03f * p), m, style = Stroke(sp.c * .07f)) }
        drawLine(Color(0xFFFFE27A), pieceMid(sp, on.first().first, on.first().second, 4), pieceMid(sp, on.last().first, on.last().second, 4), sp.c * .1f, StrokeCap.Round)
    },
    GuidePage("Fill the gap first", "Three of theirs in a line with a free hole beside it means danger. Drop a disc there to stop it.", 4f) { t, _ ->
        val sp = fourRowPieceSpace(5, 4, .80f); val k = fourRowSwell(t, 1.5f, 1.9f); val warn = (1f - fourRowSwell(t, 1.8f, 2.1f)) * (.5f + .5f * sin(t * 8f))
        fourRowPiece(sp, 5, 4, { x, y -> when (x to y) { 0 to 0, 1 to 0, 2 to 0 -> 1; 0 to 1, 1 to 1 -> 0; else -> -1 } }) { set ->
            val m = pieceMid(sp, 3, 0, 4); if (t < 1.5f) drawCircle(Color(0xFFE5484D), sp.hole * 1.02f, m, style = Stroke(sp.c * .08f), alpha = .4f + .6f * warn)
            if (t > 1.5f) { val from = sp.frame.top - sp.c * .6f; with(set) { disc(0, Offset(sp.x(3f), from + (m.y - from) * k * k)) } }
        }
        if (t < 1.5f) with(FourRowPictures.of(sp.disc, this)) { disc(0, Offset(sp.x(3f), sp.frame.top - sp.c * .6f)) }
    },
    GuidePage("Grow with the computer", "Every level it plays a little better. Undo and hints are always there, or play a friend on this phone.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val d = size.minDimension * .09f; with(FourRowPictures.of(d, this)) { for (i in 0..4) disc(i % 2, Offset(size.width * (.14f + .18f * i), size.height * .74f), if (i == n) 1.1f else .9f, if (i <= n) 1f else .35f) }
    }
)
