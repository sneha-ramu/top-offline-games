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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt
import kotlin.random.Random

private val XiangqiNames = "Red" to "Black"
private val XiangqiRedInk = Color(0xFFB8231B); private val XiangqiBlackInk = Color(0xFF1E1A1C)
private val XiangqiLine = Color(0xFF6B2412)
internal fun xiangqiLabel(k: Int) = when (k) { 1 -> "Soldier"; 2 -> "Cannon"; 3 -> "Chariot"; 4 -> "Horse"; 5 -> "Elephant"; 6 -> "Advisor"; else -> "General" }

// ==================== PIECES ====================

/** The emblem of a kind in a box of half-size [u]. */
private fun DrawScope.drawXiangqiEmblem(k: Int, c: Offset, u: Float, col: Color, paper: Color) {
    fun p(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
    when (k) {
        7 -> { // a helmet with a plume
            val dome = Path().apply { moveTo(p(-.78f, .30f).x, p(0f, .30f).y); quadraticTo(p(-.80f, -.62f).x, p(0f, -.62f).y, p(0f, -.62f).x, p(0f, -.62f).y); quadraticTo(p(.80f, -.62f).x, p(0f, -.62f).y, p(.78f, .30f).x, p(0f, .30f).y); close() }
            drawPath(dome, col); drawRoundRect(col, p(-.95f, .30f), Size(1.9f * u, .26f * u), CornerRadius(.1f * u))
            val plume = Path().apply { moveTo(p(0f, -.58f).x, p(0f, -.58f).y); quadraticTo(p(.10f, -1.0f).x, p(0f, -1.0f).y, p(.55f, -1.02f).x, p(0f, -1.02f).y); quadraticTo(p(.25f, -.82f).x, p(0f, -.82f).y, p(.16f, -.58f).x, p(0f, -.58f).y); close() }; drawPath(plume, col)
            drawLine(paper, p(0f, -.40f), p(0f, .22f), .14f * u, StrokeCap.Round); drawRoundRect(col, p(-.55f, .58f), Size(1.1f * u, .32f * u), CornerRadius(.12f * u))
        }
        6 -> { // a folding fan
            val fan = Path().apply { moveTo(p(0f, .72f).x, p(0f, .72f).y); lineTo(p(-.92f, -.12f).x, p(0f, -.12f).y); quadraticTo(p(0f, -1.12f).x, p(0f, -1.12f).y, p(.92f, -.12f).x, p(0f, -.12f).y); close() }
            drawPath(fan, col); for (i in 1..5) { val a = PI.toFloat() * (1.06f + i * .15f); drawLine(paper, p(0f, .60f), p(cos(a) * .78f, .60f + sin(a) * .98f), .07f * u, StrokeCap.Round) }
            drawCircle(col, .16f * u, p(0f, .72f))
        }
        5 -> { // an elephant's head
            for (d in listOf(-1f, 1f)) drawOval(col, p(d * .62f - .42f, -.62f), Size(.84f * u, 1.0f * u))
            drawOval(col, p(-.48f, -.70f), Size(.96f * u, 1.0f * u))
            val trunk = Path().apply { moveTo(p(-.20f, .10f).x, p(0f, .10f).y); quadraticTo(p(-.24f, .70f).x, p(0f, .70f).y, p(.18f, .86f).x, p(0f, .86f).y); quadraticTo(p(.34f, .84f).x, p(0f, .84f).y, p(.30f, .66f).x, p(0f, .66f).y); quadraticTo(p(.08f, .58f).x, p(0f, .58f).y, p(.20f, .10f).x, p(0f, .10f).y); close() }
            drawPath(trunk, col); for (d in listOf(-1f, 1f)) { drawCircle(paper, .10f * u, p(d * .24f, -.28f)); drawLine(paper, p(d * .30f, .12f), p(d * .48f, .30f), .08f * u, StrokeCap.Round) }
        }
        4 -> drawShogiEmblem(3, c, u, col, false)
        3 -> { // a wheel
            drawCircle(col, .86f * u, c, style = Stroke(.20f * u)); drawCircle(col, .22f * u, c)
            for (i in 0..5) { val a = i * PI.toFloat() / 3 + .3f; drawLine(col, c, c + Offset(cos(a), sin(a)) * (.8f * u), .12f * u) }
        }
        2 -> { // a cannon on its wheel
            rotate(-24f, c) { drawRoundRect(col, p(-.95f, -.42f), Size(1.75f * u, .48f * u), CornerRadius(.20f * u)); drawRoundRect(col, p(.62f, -.50f), Size(.22f * u, .64f * u), CornerRadius(.08f * u)) }
            drawCircle(col, .40f * u, p(-.18f, .36f)); drawCircle(paper, .16f * u, p(-.18f, .36f)); drawCircle(col, .20f * u, p(.66f, .66f))
        }
        else -> { // a round shield with a spear
            drawLine(col, p(.58f, -.98f), p(-.42f, .92f), .12f * u, StrokeCap.Round)
            drawCircle(col, .62f * u, p(-.06f, .06f)); drawCircle(paper, .40f * u, p(-.06f, .06f)); drawCircle(col, .18f * u, p(-.06f, .06f))
        }
    }
}

/** One piece: a turned disc of pale wood with the side's ring, emblem and name cut into it. */
internal fun DrawScope.drawXiangqiPiece(kind: Int, black: Boolean, c: Offset, r: Float, ink: TextMeasurer, label: Boolean = true) {
    val wood = Color(0xFFF1D3A1); drawDisc(c, r, wood, false, .24f, shadow = false)
    val col = if (black) XiangqiBlackInk else XiangqiRedInk; val paper = Color(0xFFF6DDB0)
    drawCircle(col, r * .80f, c, style = Stroke(r * .055f)); drawCircle(Color.White.copy(alpha = .30f), r * .80f, c + Offset(0f, r * .03f), style = Stroke(r * .02f))
    val u = r * (if (label) .34f else .46f); val e = c - Offset(0f, if (label) r * .16f else 0f)
    drawXiangqiEmblem(kind, e, u, col, paper)
    if (label) {
        val style = TextStyle(col, fontSize = (r * .22f / density).sp / fontScale, fontWeight = FontWeight.Black)
        val m = ink.measure(xiangqiLabel(kind), style); val sx = ((r * 1.18f) / m.size.width).coerceAtMost(1f); val at = Offset(c.x - m.size.width / 2f, c.y + r * .45f - m.size.height / 2f)
        scale(sx, 1f, Offset(c.x, at.y)) { drawText(m, topLeft = at) }
    }
}

internal class XiangqiSet(val r: Float, density: Density, ink: TextMeasurer) {
    private val s = (r * 2.7f).toInt()
    private val pics = Array(2) { b -> Array(8) { k -> if (k == 0) null else boardPicture(s, s, density) { drawXiangqiPiece(k, b == 1, Offset(s / 2f, s / 2f - r * .12f), r, ink) } } }
    fun DrawScope.piece(p: Int, c: Offset, scale: Float = 1f, alpha: Float = 1f, lift: Float = 0f) {
        val img = pics[p shr 3][p and 7] ?: return; val up = r * .5f * lift
        drawContact(c + Offset(r * .08f * (1 + lift), r * (.28f + .12f * lift)), r * 1.12f * scale * (1 + .25f * lift), r * 1.04f * scale * (1 + .2f * lift), .48f * alpha * (1 - .4f * lift))
        putPicture(img, c - Offset(0f, up - r * .12f * scale), s * scale, s * scale, alpha)
    }
}

internal object XiangqiPictures {
    private val sets = LinkedHashMap<Int, XiangqiSet>()
    fun of(r: Float, density: Density, ink: TextMeasurer): XiangqiSet = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); XiangqiSet(r, density, ink) }
}

// ==================== BOARD ====================

internal class XiangqiSpace(val width: Float, val turned: Boolean) {
    val c = width / 9.5f; val edge = c * .75f; val height = c * 9 + edge * 2
    fun mid(s: Int): Offset { val r = s / 9; val col = s % 9; val vr = if (turned) 9 - r else r; val vc = if (turned) 8 - col else col; return Offset(edge + vc * c, edge + vr * c) }
    fun at(p: Offset): Int? { val x = ((p.x - edge) / c).roundToInt(); val y = ((p.y - edge) / c).roundToInt(); if (x !in 0..8 || y !in 0..9) return null; if ((Offset(edge + x * c, edge + y * c) - p).getDistance() > c * .62f) return null; val r = if (turned) 9 - y else y; val col = if (turned) 8 - x else x; return r * 9 + col }
}

private val XiangqiWood = WoodTone(Color(0xFFFBE2B0), Color(0xFFF1CB8A), Color(0xFFC98F4B))

private fun DrawScope.drawXiangqiBoard(sp: XiangqiSpace, ink: TextMeasurer) {
    val c = sp.c; val e = sp.edge; val frame = e * .5f; val whole = Rect(0f, 0f, size.width, size.height); val inner = whole.deflate(frame)
    drawWood(inner, XiangqiWood, 21, false, fine = .8f, strong = .28f)
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .14f), Color.Transparent, Color.Black.copy(alpha = .10f)), inner.topLeft, inner.bottomRight), inner.topLeft, inner.size)
    fun pt(x: Int, y: Int) = Offset(e + x * c, e + y * c)
    val w = c * .028f
    // The river: water between the two halves, with soft waves.
    val river = Rect(pt(0, 4).x, pt(0, 4).y, pt(8, 5).x, pt(8, 5).y)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF9DC9C6).copy(alpha = .55f), Color(0xFF6FAEB0).copy(alpha = .62f), Color(0xFF9DC9C6).copy(alpha = .55f)), river.top, river.bottom), river.topLeft, river.size)
    for (row in 0..2) for (i in 0..10) { val x = river.left + river.width * (i + (row % 2) * .5f) / 10.5f; val y = river.top + river.height * (.28f + row * .22f); val p = Path().apply { moveTo(x - c * .22f, y); quadraticTo(x - c * .11f, y - c * .07f, x, y); quadraticTo(x + c * .11f, y + c * .07f, x + c * .22f, y) }; drawPath(p, Color.White.copy(alpha = .45f), style = Stroke(c * .025f, cap = StrokeCap.Round)) }
    for (y in 0..9) drawLine(XiangqiLine, pt(0, y), pt(8, y), w)
    for (x in 0..8) { if (x == 0 || x == 8) drawLine(XiangqiLine, pt(x, 0), pt(x, 9), w) else { drawLine(XiangqiLine, pt(x, 0), pt(x, 4), w); drawLine(XiangqiLine, pt(x, 5), pt(x, 9), w) } }
    for ((a, b) in listOf(pt(3, 0) to pt(5, 2), pt(5, 0) to pt(3, 2), pt(3, 7) to pt(5, 9), pt(5, 7) to pt(3, 9))) drawLine(XiangqiLine, a, b, w)
    drawRect(XiangqiLine, pt(0, 0) - Offset(c * .09f, c * .09f), Size(c * 8.18f, c * 9.18f), style = Stroke(w * 2.2f))
    // Small corner marks where the soldiers and cannons start.
    val marks = listOf(1 to 2, 7 to 2, 1 to 7, 7 to 7) + (0..8 step 2).flatMap { listOf(it to 3, it to 6) }
    for ((x, y) in marks) { val m = pt(x, y); val g = c * .07f; val l = c * .16f; for (dx in listOf(-1f, 1f)) for (dy in listOf(-1f, 1f)) { if ((x == 0 && dx < 0) || (x == 8 && dx > 0)) continue; val o = m + Offset(dx * g, dy * g); drawLine(XiangqiLine, o, o + Offset(dx * l, 0f), w); drawLine(XiangqiLine, o, o + Offset(0f, dy * l), w) } }
    drawWoodFrame(whole, frame, Woods.Cherry, brass = false)
}

/** A corner of the board for covers and guide pages: [cols] x [rows] points. */
internal fun DrawScope.drawXiangqiCorner(o: Offset, c: Float, cols: Int, rows: Int, palace: Boolean = false, river: Int = -1) {
    val r = Rect(o.x - c * .6f, o.y - c * .6f, o.x + c * (cols - 1) + c * .6f, o.y + c * (rows - 1) + c * .6f)
    drawBoardShadow(r, c * .2f, c * .3f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFEBC2), Color(0xFFF1CB8A), Color(0xFFD9A462)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(c * .18f))
    drawRoundRect(Color(0xFF7A3418), r.topLeft, r.size, CornerRadius(c * .18f), style = Stroke(c * .10f))
    if (river >= 0) drawRect(Color(0xFF7FB8B8).copy(alpha = .6f), Offset(o.x, o.y + river * c), Size(c * (cols - 1), c))
    for (y in 0 until rows) drawLine(XiangqiLine, Offset(o.x, o.y + y * c), Offset(o.x + (cols - 1) * c, o.y + y * c), c * .03f)
    for (x in 0 until cols) { if (river >= 0 && x in 1 until cols - 1) { drawLine(XiangqiLine, Offset(o.x + x * c, o.y), Offset(o.x + x * c, o.y + river * c), c * .03f); drawLine(XiangqiLine, Offset(o.x + x * c, o.y + (river + 1) * c), Offset(o.x + x * c, o.y + (rows - 1) * c), c * .03f) } else drawLine(XiangqiLine, Offset(o.x + x * c, o.y), Offset(o.x + x * c, o.y + (rows - 1) * c), c * .03f) }
    if (palace) { drawLine(XiangqiLine, Offset(o.x + c, o.y + (rows - 3) * c), Offset(o.x + 3 * c, o.y + (rows - 1) * c), c * .03f); drawLine(XiangqiLine, Offset(o.x + 3 * c, o.y + (rows - 3) * c), Offset(o.x + c, o.y + (rows - 1) * c), c * .03f) }
}

// ==================== SCREEN ====================

private class XiangqiShow(val from: Int, val to: Int, val man: Int, val taken: Int, val dragged: Offset?)

@Composable
internal fun XiangqiGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { XiangqiTable(game, state, store, mode) } }

@Composable
private fun XiangqiTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<XiangqiState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Xiangqi.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }
    val opts = rememberEastOptions(store, state)

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val fx = rememberEastFx(session)
    val board = remember(now.moves) { Xiangqi.board(now.moves) }; val squares = remember(board) { board.sq.toList() }; val legal = remember(board) { board.legal().toList() }
    val end = remember(board) { Xiangqi.ended(now, board) }; val check = remember(board) { board.inCheck() }
    val redMoves = board.side == 0; val mine = friends || redMoves == now.red
    var turnedByHand by remember(session) { mutableStateOf(false) }; val bottomRed = if (friends) !turnedByHand else now.red

    var chosen by remember(session) { mutableStateOf<Int?>(null) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }; var aim by remember(session) { mutableStateOf<Int?>(null) }
    var show by remember(session) { mutableStateOf<XiangqiShow?>(null) }; val run = remember(session) { Animatable(1f) }; val lift = remember(session) { Animatable(0f) }
    val fall = remember(session) { Animatable(if (end == XiangqiEnd.MATE) 1f else 0f) }
    var spaceNow by remember { mutableStateOf<XiangqiSpace?>(null) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(end != null) }
    val enter = remember(session) { Animatable(if (now.moves.isEmpty()) 0f else 1f) }; LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(900, easing = LinearEasing)) }

    fun start(next: XiangqiState) { now = next; chosen = null; hint = null; show = null; ready = false; scope.launch { fall.snapTo(0f); enter.snapTo(0f); enter.animateTo(1f, tween(900, easing = LinearEasing)) } }
    fun play(m: Int, dragged: Offset? = null) {
        val a = Xiangqi.from(m); val b = Xiangqi.to(m); val man = squares[a]; val taken = squares[b]
        var next = Xiangqi.play(now, m); val nb = Xiangqi.board(next.moves); val over = Xiangqi.ended(next, nb)
        if (over != null && mode != BoardMode.LEVELS) {
            val bottomWon = if (over == XiangqiEnd.MATE) (nb.side == 1) == bottomRed else null
            next = next.copy(tally = when (bottomWon) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && bottomWon == true) store.updateVaultBestScore(game, Xiangqi.score(next, next.strength))
        }
        show = XiangqiShow(a, b, man, taken, dragged); now = next; chosen = null; hint = null; finger = null; aim = null
        fx.job = {
            run.snapTo(0f); if (dragged == null) store.playClip("board_lift.wav", 0, .5f)
            val far = kotlin.math.abs(a % 9 - b % 9) + kotlin.math.abs(a / 9 - b / 9)
            run.animateTo(1f, if (dragged != null) tween(100) else tween((190 + 28 * far).coerceAtMost(420), easing = FastOutSlowInEasing))
            show = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            spaceNow?.let { sp -> if (taken != 0) sparks.burst(sp.mid(b), Color(0xFFE9B949), sp.c * .9f, 12, 1.1f) }
            store.playClip(if (taken != 0) "wood_capture_thock.wav" else "board_place_${1 + now.moves.size % 3}.wav")
            if (over == null && nb.inCheck()) { store.playClip("board_check.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            if (over == XiangqiEnd.MATE) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); eastPause(120); fall.animateTo(1f, spring(dampingRatio = .46f, stiffness = 130f)) }
        }
    }
    fun want(a: Int, b: Int, at: Offset?): Boolean { val m = legal.firstOrNull { Xiangqi.from(it) == a && Xiangqi.to(it) == b } ?: return false; play(m, at); return true }

    ComputerTurn(now.moves, !mine && end == null && !closed, { thinking = it }, { show != null || enter.value < 1f }, think = { stop -> val place = now; Xiangqi.think(place, if (endless) place.strength else place.level, stop) }) { m -> if (m != 0 && m in legal) play(m) }
    LaunchedEffect(end) {
        if (end == null) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (show != null) delay(30); delay(if (end == XiangqiEnd.MATE) 1400 else 800)
        if (mode != BoardMode.LEVELS || end != XiangqiEnd.MATE) { ready = true; return@LaunchedEffect }
        closed = true
        if (mine) store.recordVaultLoss(game, "Your general is caught", "The computer wins this one. Try again, you can undo a move.") else store.recordVaultWin(game, Xiangqi.score(now), "You win!", Xiangqi.stars(now))
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Xiangqi.hint(place) { !isActive } }; if (now == place && m != 0) { hint = m; chosen = null; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && end == null && !thinking && show == null); val places by rememberUpdatedState(legal); val men by rememberUpdatedState(squares); val sideNow by rememberUpdatedState(board.side)
    val strength = if (endless) now.strength else level; val winner: Boolean? = if (end == XiangqiEnd.MATE) !redMoves else null
    val takenBy = remember(squares) { listOf(true, false).associateWith { red -> xiangqiTaken(squares, red) } }

    DuelTable(game, state, store, mode, strength, XiangqiNames, bottomRed, if (end == null) redMoves else null,
        line = { first -> duelLine(if (winner != null) (if (winner == first) "Wins!" else "No way out") else if (end != null) "A draw" else if (check && first == redMoves) "Check!" else null, mode, first == bottomRed, first == redMoves, looking, if (now.moves.size < 2 && !friends) "You play ${if (now.red) "red" else "black"}" else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = Xiangqi.canUndo(now) && !thinking && !closed && show == null && (end == null || !ready), onUndo = { now = Xiangqi.undo(now); chosen = null; hint = null; store.playClip("board_slide.wav"); scope.launch { fall.snapTo(0f) } },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = { turnedByHand = !turnedByHand; store.playClip("board_slide.wav") },
        onAgain = { red -> start(Xiangqi.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(red = red, tally = now.tally, strength = now.strength)) },
        ratio = { 9.5f / 10.5f },
        right = { first -> XiangqiTakenRow(takenBy.getValue(first), !first); if (first == bottomRed) EastOptionsButton(opts, store) }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current; val ink = rememberTextMeasurer(); val turned = !bottomRed
            val sp = remember(constraints.maxWidth, turned) { XiangqiSpace(constraints.maxWidth.toFloat(), turned) }; SideEffect { spaceNow = sp }
            val wood = remember(sp) { boardPicture(sp.width.toInt(), sp.height.toInt(), density) { drawXiangqiBoard(sp, ink) } }
            val set = remember(sp) { XiangqiPictures.of(sp.c * .45f, density, ink) }; val pulse = rememberPulse(hint != null); val showMoves = opts.showMoves
            val go by rememberUpdatedState({ a: Int, b: Int, at: Offset? -> want(a, b, at) })
            Canvas(Modifier.size(with(density) { sp.width.toDp() }, with(density) { sp.height.toDp() }).semantics { contentDescription = "Xiangqi board. ${if (redMoves) "Red" else "Black"} to move${if (check) ", in check" else ""}. ${now.moves.lastOrNull()?.let { "Last move ${Xiangqi.pointName(Xiangqi.from(it))} to ${Xiangqi.pointName(Xiangqi.to(it))}" } ?: "New game"}" }
                .pointerInput(sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture
                        val s = sp.at(down.position) ?: run { chosen = null; return@awaitEachGesture }; down.consume()
                        val was = chosen; val own = men[s] != 0 && men[s] shr 3 == sideNow
                        if (!own) { if (was != null && !go(was, s, null)) { chosen = null; store.playClip("board_slide.wav", 0, .4f) }; return@awaitEachGesture }
                        chosen = s; hint = null; store.playClip("board_lift.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) }
                        var moved = false
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                            if (!moved && (ch.position - down.position).getDistance() > 7.dp.toPx()) moved = true
                            if (moved) { finger = ch.position; val fit = places.filter { Xiangqi.from(it) == s }.map { Xiangqi.to(it) }; val near = fit.minByOrNull { (sp.mid(it) - ch.position).getDistance() }?.takeIf { (sp.mid(it) - ch.position).getDistance() < sp.c * .8f }; if (near != aim) { aim = near; if (near != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                            if (ch.changedToUp() || !ch.pressed) break
                        }
                        val to = aim; val at = finger; finger = null; aim = null
                        if (moved) { if (to != null && at != null) go(s, to, at) else store.playClip("board_place_1.wav", 0, .5f) } else if (was == s) chosen = null
                    }
                }) {
                val c = sp.c; val showing = show; val k = run.value; val e = enter.value
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge * .3f, sp.edge * .6f); drawImage(wood)
                now.moves.lastOrNull()?.let { m -> for ((s, a) in listOf(Xiangqi.from(m) to .5f, Xiangqi.to(m) to .7f)) { val p = sp.mid(s); drawCircle(Color(0xFFFFD23F).copy(alpha = a), c * .50f, p, style = Stroke(c * .06f)) } }
                chosen?.let { drawCircle(Color(0xFF6FD08C).copy(alpha = .75f), c * .56f, sp.mid(it)) }
                val gen = board.general[board.side]
                if ((check || end == XiangqiEnd.MATE) && showing == null) { val p = sp.mid(gen); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF2F3F).copy(alpha = .9f), Color(0xFFFF2F3F).copy(alpha = .4f), Color.Transparent), p, c * .8f), c * .8f, p) }
                if (showMoves) chosen?.let { s -> for (m in legal) if (Xiangqi.from(m) == s) { val p = sp.mid(Xiangqi.to(m)); if (squares[Xiangqi.to(m)] == 0) { drawCircle(Color.Black.copy(alpha = .22f), c * .15f, p + Offset(0f, c * .02f)); drawCircle(Color(0xFF3DB26B), c * .14f, p); drawCircle(Color.White.copy(alpha = .35f), c * .05f, p - Offset(c * .04f, c * .05f)) } else drawCircle(Color(0xFFE5484D), c * .52f, p, style = Stroke(c * .07f)) } }
                aim?.let { drawCircle(Color.White.copy(alpha = .9f), c * .52f, sp.mid(it), style = Stroke(c * .06f)) }
                with(set) {
                    for (s in (0..89).sortedBy { sp.mid(it).y }) {
                        val p = squares[s]; if (p == 0 || (showing != null && s == showing.to) || (s == chosen && finger != null)) continue
                        val mid = sp.mid(s)
                        if (e < 1f) { val late = (if ((p shr 3 == 0) == bottomRed) 0f else .12f) + (mid.x / size.width) * .3f; val t = ((e - late) / .5f).coerceIn(0f, 1f); if (t > 0f) piece(p, mid, 1f, t, (1 - t) * (1 - t) * 2.4f) }
                        else if (s == gen && fall.value > .01f && showing == null) rotate(-70f * fall.value, mid + Offset(-c * .3f, c * .3f)) { piece(p, mid) }
                        else piece(p, mid, if (s == chosen) 1.06f else 1f, 1f, if (s == chosen) .45f * lift.value else 0f)
                    }
                    if (showing != null) {
                        if (showing.taken != 0 && k < 1f) piece(showing.taken, sp.mid(showing.to), 1f - .3f * ((k - .5f) / .5f).coerceIn(0f, 1f), 1f - ((k - .55f) / .45f).coerceIn(0f, 1f))
                        val a = showing.dragged?.let { it - Offset(0f, c * .55f) } ?: sp.mid(showing.from)
                        piece(showing.man, a + (sp.mid(showing.to) - a) * k, 1f + .06f * liftAt(k), 1f, if (showing.dragged != null) (1 - k) else liftAt(k) * (if (showing.man and 7 == 4 || showing.man and 7 == 5) 1.4f else .8f))
                    }
                    finger?.let { f -> chosen?.let { s -> piece(squares[s], f - Offset(0f, c * .55f * lift.value), 1f + .22f * lift.value, 1f, lift.value) } }
                }
                hint?.let { m -> drawHintWay(sp.mid(Xiangqi.from(m)), sp.mid(Xiangqi.to(m)), c, pulse()) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            EastGoalBanner(now.moves.size <= 1, "Checkmate the rival general across the river.")
            DuelRound(ready && end != null && !closed, mode, strength, XiangqiNames, bottomRed, winner, when (end) { XiangqiEnd.REPETITION -> "The same position came up three times"; XiangqiEnd.LONG -> "A very long game, called a draw"; else -> "Won in ${(now.moves.size + 1) / 2} moves" }, now.tally) {
                store.playTap(); start(if (mode == BoardMode.LEVELS) Xiangqi.new(level, Random.nextInt(1, 1_000_000)) else Xiangqi.next(now, winner?.let { it == now.red }, Random.nextInt(1, 1_000_000)))
            }
        }
    }
}

/** The pieces a side has taken from the other, big ones first. */
private fun xiangqiTaken(squares: List<Int>, byRed: Boolean): List<Int> {
    val off = if (byRed) 8 else 0; val full = mapOf(3 to 2, 2 to 2, 4 to 2, 5 to 2, 6 to 2, 1 to 5)
    return full.flatMap { (k, n) -> val left = squares.count { it == k + off }; List((n - left).coerceAtLeast(0)) { k + off } }
}

@Composable
private fun XiangqiTakenRow(men: List<Int>, @Suppress("UNUSED_PARAMETER") black: Boolean) {
    if (men.isEmpty()) return
    val density = LocalDensity.current; val ink = rememberTextMeasurer(); val set = remember(density) { XiangqiPictures.of(with(density) { 11.dp.toPx() }, density, ink) }
    val step = if (men.size > 1) minOf(9f, 46f / (men.size - 1)) else 0f
    Canvas(Modifier.size((24 + (men.size - 1) * step).dp, 30.dp).semantics { contentDescription = "${men.size} pieces taken" }) { with(set) { men.forEachIndexed { i, p -> piece(p, Offset((12 + i * step).dp.toPx(), size.height * .48f)) } } }
}

// ==================== COVER AND GUIDE ====================

internal val XiangqiCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val u = minOf(size.width, size.height) * .86f; val c = u / 3.6f; val o = Offset(size.width / 2 - c * 1.5f, size.height / 2 - c * .55f)
    drawXiangqiCorner(o, c, 4, 2, river = -1)
    val set = XiangqiPictures.of(c * .55f, this, ink)
    with(set) { piece(2 + 8, o + Offset(0f, 0f)); piece(7, o + Offset(c * 1.5f, c * .55f), 1.15f); piece(4, o + Offset(c * 3f, c)) }
}

private fun xqEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private class XiangqiPage(d: DrawScope) { val c = minOf(d.size.width / 5.6f, d.size.height / 4.8f); val o = Offset(d.size.width / 2 - c * 2f, d.size.height / 2 - c * 1.5f); fun m(x: Int, y: Int) = o + Offset(x * c, y * c) }

internal val XiangqiGuide = listOf(
    GuidePage("Pieces stand on points", "Tap or drag a piece to a crossing. Soldiers step forward, and also sideways once over the river.", 4.2f) { t, ink ->
        val g = XiangqiPage(this); drawXiangqiCorner(g.o, g.c, 5, 4, river = 1); val set = XiangqiPictures.of(g.c * .44f, this, ink)
        val k = xqEase(t, .6f, 1.2f); val k2 = xqEase(t, 1.8f, 2.4f); val k3 = xqEase(t, 2.8f, 3.4f)
        val p = if (k3 > 0f) boardGlide(g.m(2, 1), g.m(3, 1), k3) else if (k2 > 0f) boardGlide(g.m(2, 2), g.m(2, 1), k2) else boardGlide(g.m(2, 3), g.m(2, 2), k)
        with(set) { piece(3 + 8, g.m(0, 0)); piece(1, p, 1f, 1f, liftAt(k) * .6f + liftAt(k2) * .6f + liftAt(k3) * .6f); piece(4 + 8, g.m(4, 0)) }
    },
    GuidePage("The cannon jumps to take", "A cannon moves like a chariot, but to take it must jump over exactly one piece.", 4.2f) { t, ink ->
        val g = XiangqiPage(this); drawXiangqiCorner(g.o, g.c, 5, 4); val set = XiangqiPictures.of(g.c * .44f, this, ink)
        val k = xqEase(t, .8f, 1.6f); val gone = xqEase(t, 1.3f, 1.7f)
        with(set) { piece(1 + 8, g.m(2, 1)); if (gone < 1f) piece(3 + 8, g.m(2, 0), 1f - .3f * gone, 1f - gone); piece(2, boardGlide(g.m(2, 3), g.m(2, 0), k), 1f, 1f, liftAt(k) * 1.6f) }
    },
    GuidePage("Stay in the palace", "The general and advisors never leave the palace. The two generals may never face each other with nothing between.", 4.4f) { t, ink ->
        val g = XiangqiPage(this); drawXiangqiCorner(g.o, g.c, 5, 4, palace = true); val set = XiangqiPictures.of(g.c * .44f, this, ink)
        val k = xqEase(t, .8f, 1.4f); val k2 = xqEase(t, 2.0f, 2.6f)
        with(set) { piece(6, boardGlide(g.m(1, 3), g.m(2, 2), k2), 1f, 1f, liftAt(k2) * .5f); piece(7, boardGlide(g.m(2, 3), g.m(3, 3), k), 1f, 1f, liftAt(k) * .5f); piece(5, g.m(0, 3)) }
    },
    GuidePage("Catch the general", "Win when the other general has no safe move left. The computer gets better with every level.", 4f) { t, ink ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.30f - if (on) .03f else 0f)), r * (if (on) .72f else .50f), if (on) Mood.HAPPY else Mood.CALM) }
        val set = XiangqiPictures.of(size.minDimension * .085f, this, ink); with(set) { for ((i, kd) in listOf(1, 2, 4, 3, 7).withIndex()) piece(kd + (if (i % 2 == 1) 8 else 0), Offset(size.width * (.14f + .18f * i), size.height * .72f), if (i == n) 1.1f else .95f, if (i <= n) 1f else .4f) }
    }
)
