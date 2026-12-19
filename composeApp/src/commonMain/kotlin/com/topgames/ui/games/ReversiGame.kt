package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.text.font.FontWeight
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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val ReversiNames = "Black" to "White"

/** Smooth two-sided stones: black above, white below, or the other way round. [StoneSet.stone] shows one at any moment of its flip. */
private class StoneSet(val r: Float, density: Density) {
    private val side = (r * 2.12f).toInt() + 2
    private val maps = listOf(Color(0xFF2C2B36), Color(0xFFF6F1E6)).map { c -> boardPicture(side, side, density) { face(c) } }
    private fun DrawScope.face(c: Color) {
        val m = center; val deep = lerp(c, Color(0xFF15101E), if (c.red > .5f) .34f else .72f); val lit = lerp(c, Color.White, if (c.red > .5f) .9f else .34f)
        drawCircle(Brush.linearGradient(listOf(lit, c, deep), m - Offset(r * .72f, r * .72f), m + Offset(r * .78f, r * .78f)), r, m)
        drawCircle(Brush.linearGradient(listOf(lerp(c, deep, .34f), c, lerp(c, lit, .6f)), m - Offset(r * .6f, r * .6f), m + Offset(r * .6f, r * .6f)), r * .86f, m)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(c, lit, .35f), c.copy(alpha = 0f)), m - Offset(r * .22f, r * .26f), r * .72f), r * .72f, m - Offset(r * .10f, r * .12f))
        rotate(-38f, m) { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (c.red > .5f) .85f else .50f), Color.Transparent), m - Offset(0f, r * .56f), r * .42f), m - Offset(r * .44f, r * .76f), Size(r * .88f, r * .38f)) }
        drawCircle(Color.White.copy(alpha = if (c.red > .5f) .5f else .16f), r * .975f, m, style = Stroke(r * .03f))
    }
    /** [turn] 0 shows [color] (0 black, 1 white), 1 the other side; in between the stone rolls over towards [way] degrees. */
    fun DrawScope.stone(color: Int, at: Offset, turn: Float = 0f, way: Float = 0f, lift: Float = 0f, k: Float = 1f, alpha: Float = 1f) {
        if (alpha <= 0f) return
        val a = turn.coerceIn(0f, 1f) * PI.toFloat(); val up = sin(a); val high = lift + up * .75f; val wide = abs(cos(a)).coerceAtLeast(.10f); val top = if (turn < .5f) color else 1 - color
        drawContact(at + Offset(r * (.10f + high * .30f), r * (.16f + high * .42f)), r * (1.14f + high * .12f) * k, r * (1.10f + high * .12f) * k, (.50f - high * .16f) * alpha)
        val c = at - Offset(0f, high * r * .60f); val body = listOf(Color(0xFF3A3846), Color(0xFFD9D0C0)); val thick = r * .22f
        // Lying flat the far side peeps out below; on its edge both halves show.
        if (up < .05f) { drawCircle(lerp(body[1 - top], Color(0xFF241A2A), .30f), r * k, c + Offset(0f, thick * .62f), alpha = alpha); drawCircle(lerp(body[top], Color(0xFF241A2A), .22f), r * k, c + Offset(0f, thick * .30f), alpha = alpha); putPicture(maps[top], c, side * k, alpha = alpha) }
        else rotate(way, c) {
            val s = if (turn < .5f) 1f else -1f; val half = r * .20f * up * k; val rr = r * k
            // The far face, the rim in its two colours, then the near face.
            drawOval(body[1 - top], Offset(c.x - half * s - rr * wide, c.y - rr), Size(rr * 2 * wide, rr * 2))
            for ((col, x0, x1) in listOf(Triple(body[1 - top], -half * s, 0f), Triple(body[top], 0f, half * s)))
                drawRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .35f), col, lerp(col, Color.Black, .40f)), c.y - rr, c.y + rr), Offset(c.x + minOf(x0, x1) - .3f, c.y - rr), Size(abs(x1 - x0) + .6f, rr * 2))
            val m = c + Offset(half * s, 0f); scale(wide, 1f, m) { rotate(-way, m) { putPicture(maps[top], m, side * k) } }
        }
    }
}
private object ReversiPictures { private val sets = LinkedHashMap<Int, StoneSet>(); fun of(cell: Float, d: Density) = sets.getOrPut(cell.toInt()) { if (sets.size > 4) sets.remove(sets.keys.first()); StoneSet(cell * .415f, d) } }

private class ReversiSpace(val side: Float) {
    val edge = side * .045f; val cell = (side - edge * 2) / 8
    fun mid(s: Int) = Offset(edge + (s % 8 + .5f) * cell, edge + (s / 8 + .5f) * cell)
    fun at(p: Offset): Int? { val x = ((p.x - edge) / cell).toInt(); val y = ((p.y - edge) / cell).toInt(); return if (p.x < edge || p.y < edge || x > 7 || y > 7) null else y * 8 + x }
}

/** A move while it is shown. Every turned stone knows when it starts, so the change runs outwards like a wave. */
private class ReversiShow(val black: Long, val white: Long, val at: Int, val color: Int, flips: Long) {
    val turned = (0..63).filter { flips ushr it and 1L != 0L }.associateWith { s -> DROP + (maxOf(abs(s % 8 - at % 8), abs(s / 8 - at / 8)) - 1) * STEP }
    val total = (turned.values.maxOrNull() ?: 0) + FLIP
    fun way(s: Int) = atan2((s / 8 - at / 8).toFloat(), (s % 8 - at % 8).toFloat()) * 180f / PI.toFloat()
    companion object { const val DROP = 170; const val STEP = 85; const val FLIP = 360 }
}

@Composable
internal fun ReversiGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { ReversiTable(game, state, store, mode) } }

@Composable
private fun ReversiTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ReversiState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Reversi.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now.moves) { Reversi.board(now.moves) }; val over = remember(board) { board.over() }; val legal = remember(board) { if (over) emptyList() else Reversi.legal(board) }
    val blackMoves = board.blackMoves; val mine = friends || blackMoves == now.black
    // Did the last player keep the turn because the other side had no move?
    val skipped: Boolean? = remember(now.moves) { if (now.moves.isEmpty() || over) null else { val b = Reversi.board(now.moves.dropLast(1)); if (b.blackMoves == blackMoves) !blackMoves else null } }

    var show by remember(session) { mutableStateOf<ReversiShow?>(null) }; val run = remember(session) { Animatable(0f) }
    var press by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }
    val enter = remember(session) { Animatable(if (now.moves.isEmpty()) 0f else 1f) }; LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(700, easing = LinearEasing)) }
    fun start(next: ReversiState) { now = next; hint = null; show = null; press = null; ready = false; scope.launch { enter.snapTo(0f); enter.animateTo(1f, tween(700, easing = LinearEasing)) } }

    fun play(s: Int) {
        val flips = Reversi.flips(board.me, board.you, s); var next = Reversi.play(now, s); val after = Reversi.board(next.moves)
        if (after.over() && mode != BoardMode.LEVELS) {
            val b = Reversi.count(after.black); val w = Reversi.count(after.white); val won = if (b == w) null else (b > w) == now.black
            next = next.copy(tally = when (won) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && won == true) store.updateVaultBestScore(game, Reversi.score(next, if (now.black) b else w, next.strength))
        }
        val sh = ReversiShow(board.black, board.white, s, if (blackMoves) 0 else 1, flips); show = sh; now = next; hint = null; press = null
        scope.launch {
            run.snapTo(0f); launch { delay(ReversiShow.DROP - 40L); store.playClip("board_place_${1 + next.moves.size % 3}.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            sh.turned.values.distinct().sorted().forEachIndexed { i, t -> launch { delay(t + 120L); store.playClip("disc_flip_${1 + i % 3}.wav", i, (.55f + .05f * sh.turned.values.count { it == t }).coerceAtMost(.9f)) } }
            run.animateTo(sh.total.toFloat(), tween(sh.total, easing = LinearEasing)); show = null
        }
    }
    ComputerTurn(now.moves, !mine && !over && !closed, { thinking = it }, { show != null || enter.value < 1f }, 520, think = { stop -> val place = now; Reversi.think(place, if (endless) place.strength else place.level, stop) }) { s -> if (s in legal) play(s) }
    val blacks = Reversi.count(board.black); val whites = Reversi.count(board.white); val winner: Boolean? = if (!over || blacks == whites) null else blacks > whites
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (show != null) delay(30); delay(1100)
        if (mode != BoardMode.LEVELS || winner == null) { ready = true; return@LaunchedEffect }
        closed = true; val you = if (now.black) blacks else whites; val they = blacks + whites - you
        if (winner == now.black) store.recordVaultWin(game, Reversi.score(now, you), "You win $you to $they!", Reversi.stars(now)) else store.recordVaultLoss(game, "The computer wins $they to $you", "Corners can never be turned. Try to get one first.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Reversi.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && !over && !thinking && show == null); val places by rememberUpdatedState(legal); val go by rememberUpdatedState({ s: Int -> play(s) })
    val strength = if (endless) now.strength else level
    /** The count follows the stones as they turn. */
    val counts by remember { derivedStateOf { val s = show; if (s == null) { val b = Reversi.board(now.moves); Reversi.count(b.black) to Reversi.count(b.white) } else { val t = run.value; val done = s.turned.values.count { t > it + ReversiShow.FLIP / 2 }; val put = if (t > ReversiShow.DROP) 1 else 0; val b = Reversi.count(s.black); val w = Reversi.count(s.white); if (s.color == 0) b + put + done to w - done else b - done to w + put + done } } }

    DuelTable(game, state, store, mode, strength, ReversiNames, now.black || friends, if (over) null else blackMoves,
        line = { first -> duelLine(if (over) (if (winner == null) "A draw" else if (winner == first) "Wins!" else "Good game") else if (skipped == first) "Turn skipped"
            else if (first == blackMoves && free && press != null) {
                val flips = Reversi.count(Reversi.flips(board.me, board.you, press!!))
                if (flips == 1) "Flip 1 disc" else "Flip $flips discs"
            } else if (first == blackMoves && free && !looking && hint == null && now.moves.isEmpty()) "Hold a dot"
            else null, mode, first == (now.black || friends), first == blackMoves, looking, if (now.moves.size < 2 && !friends) "You play ${if (now.black) "black" else "white"}" else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = Reversi.canUndo(now) && !thinking && !closed && show == null && (!over || !ready), onUndo = { now = Reversi.undo(now); hint = null; store.playClip("board_slide.wav") },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = null,
        onAgain = { black -> start(Reversi.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(black = black, tally = now.tally, strength = now.strength)) },
        right = { first -> ReversiCount({ if (first) counts.first else counts.second }, if (first) 0 else 1) }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val space = remember(side) { ReversiSpace(side.toFloat()) }
            val felt = remember(side) { boardPicture(side, side, density) { drawReversiBoard(space) } }; val set = remember(side) { ReversiPictures.of(space.cell, density) }; val pulse = rememberPulse(hint != null)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Reversi board. ${if (over) "The game is over" else if (blackMoves) "Black to move" else "White to move"}. Black has $blacks discs, white $whites. ${legal.size} places to go." }
                .pointerInput(session, space) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; down.consume()
                        fun near(p: Offset) = space.at(p)?.takeIf { it in places } ?: places.minByOrNull { (space.mid(it) - p).getDistance() }?.takeIf { (space.mid(it) - p).getDistance() < space.cell * .85f }
                        press = near(down.position); if (press != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) else store.playClip("board_slide.wav", 0, .3f)
                        var last = down.position
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); last = ch.position; val n = near(last); if (n != press) { press = n; if (n != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (ch.changedToUp() || !ch.pressed) break }
                        val s = press; press = null; if (s != null && free) go(s)
                    }
                }) {
                val c = space.cell; val sh = show; val t = run.value; val e = enter.value
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), space.edge * .6f, space.edge * .9f); drawImage(felt)
                val b = sh?.black ?: board.black; val w = sh?.white ?: board.white; val mover = if (blackMoves) 0 else 1
                val aimed = press?.let { Reversi.flips(board.me, board.you, it) } ?: 0L
                now.moves.lastOrNull()?.let { drawRoundRect(Color(0xFFFFE27A).copy(alpha = .30f), space.mid(it) - Offset(c * .46f, c * .46f), Size(c * .92f, c * .92f), androidx.compose.ui.geometry.CornerRadius(c * .12f)) }
                with(set) {
                    if (free && press == null) for (s in legal) { val m = space.mid(s); drawCircle(Color.Black.copy(alpha = .22f), c * .175f, m + Offset(0f, c * .02f)); drawCircle(if (mover == 0) Color(0xFF2C2B36) else Color(0xFFF6F1E6), c * .16f, m, alpha = .85f); drawCircle(Color.White.copy(alpha = if (mover == 0) .25f else .7f), c * .05f, m - Offset(c * .045f, c * .05f)) }
                    for (s in 0..63) {
                        val color = if (b ushr s and 1L != 0L) 0 else if (w ushr s and 1L != 0L) 1 else continue; val m = space.mid(s); val from = sh?.turned?.get(s)
                        if (from != null) { val k = ((t - from) / ReversiShow.FLIP).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; stone(if (k >= 1f) 1 - color else color, m, if (k >= 1f) 0f else k, sh.way(s)) }
                        else if (e < 1f) { val k = ((e * 2.2f) - listOf(27, 28, 36, 35).indexOf(s).coerceAtLeast(0) * .35f).coerceIn(0f, 1f); stone(color, m, 0f, 0f, (1 - k) * (1 - k) * 2f, 1f, k) }
                        else { val aim = aimed ushr s and 1L != 0L; stone(color, m, 0f, 0f, if (aim) .28f else 0f); if (aim) drawCircle(Color(0xFFFFD23F), c * .405f, m - Offset(0f, c * .07f), style = Stroke(c * .05f)) }
                    }
                    if (sh != null) { val k = (t / ReversiShow.DROP).coerceIn(0f, 1f); stone(sh.color, space.mid(sh.at), 0f, 0f, (1 - k * k) * 1.5f, 1f + .16f * (1 - k), (k * 3f).coerceAtMost(1f)) }
                    press?.let { stone(mover, space.mid(it), 0f, 0f, .55f, 1.04f, .86f) }
                }
                hint?.let { s -> val m = space.mid(s); val p = pulse(); drawCircle(Color(0xFF5A3200).copy(alpha = .55f), c * (.36f + .05f * p), m, style = Stroke(c * .13f)); drawCircle(Color(0xFFFFC93C), c * (.36f + .05f * p), m, style = Stroke(c * .085f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            DuelRound(ready && over && !closed, mode, strength, ReversiNames, now.black || friends, winner, "Black $blacks, white $whites", now.tally) { store.playTap(); start(if (mode == BoardMode.LEVELS) Reversi.new(level, Random.nextInt(1, 1_000_000)) else Reversi.next(now, winner?.let { it == now.black }, Random.nextInt(1, 1_000_000))) }
        }
    }
}

/** One side's stone and how many of them lie on the board. */
@Composable
private fun ReversiCount(n: () -> Int, color: Int) {
    val density = LocalDensity.current; val set = remember(density) { ReversiPictures.of(with(density) { 32.dp.toPx() }, density) }; val v = n(); val hop = remember { Animatable(1f) }
    LaunchedEffect(v) { hop.snapTo(1.22f); hop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 600f)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(32.dp)) { with(set) { stone(color, center - Offset(0f, size.height * .04f)) } }
        Text("$v", Modifier.widthIn(min = 30.dp).graphicsLayer { scaleX = hop.value; scaleY = hop.value }, color = Look.Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

private fun DrawScope.drawReversiFelt(r: Rect, seed: Int) {
    drawRect(Brush.linearGradient(listOf(Color(0xFF2FA073), Color(0xFF1D7F5A), Color(0xFF14664A)), r.topLeft, r.bottomRight), r.topLeft, r.size)
    val rng = Random(seed); val u = 1.2f * density; repeat((r.width * r.height / (u * u * 26)).toInt().coerceAtMost(9000)) { val p = Offset(r.left + rng.nextFloat() * r.width, r.top + rng.nextFloat() * r.height); val a = rng.nextFloat() * 6.28f; val l = u * (1f + rng.nextFloat() * 2f); drawLine((if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .035f), p, p + Offset(cos(a) * l, sin(a) * l), u * .5f) }
}
private fun DrawScope.drawReversiBoard(sp: ReversiSpace) {
    val c = sp.cell; val e = sp.edge; val w = size.width; drawReversiFelt(Rect(e * .6f, e * .6f, w - e * .6f, w - e * .6f), 5)
    for (i in 0..8) { val x = e + i * c; for ((d, col) in listOf(0f to Color(0xFF0A3B29).copy(alpha = .75f), c * .018f to Color.White.copy(alpha = .13f))) { drawLine(col, Offset(x + d, e), Offset(x + d, w - e), c * .020f); drawLine(col, Offset(e, x + d), Offset(w - e, x + d), c * .020f) } }
    for (x in listOf(2, 6)) for (y in listOf(2, 6)) drawCircle(Color(0xFF0A3B29), c * .06f, Offset(e + x * c, e + y * c))
    drawWoodFrame(Rect(0f, 0f, w, w), e, Woods.Walnut)
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.reversiFelt(o: Offset, c: Float, cols: Int, rows: Int) { drawSmallBoard(o, c, cols, rows, Color(0xFF2A9A6D), Color(0xFF2A9A6D)); for (i in 1 until cols) drawLine(Color(0xFF0A3B29).copy(alpha = .7f), o + Offset(i * c, 0f), o + Offset(i * c, rows * c), c * .022f); for (i in 1 until rows) drawLine(Color(0xFF0A3B29).copy(alpha = .7f), o + Offset(0f, i * c), o + Offset(cols * c, i * c), c * .022f) }

internal val ReversiCover: DrawScope.(TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .86f; val c = u / 2.4f; val o = Offset(size.width / 2 - c * 1.5f, size.height / 2 - c); reversiFelt(o, c, 3, 2)
    fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c)
    with(ReversiPictures.of(c, this)) { stone(1, m(0, 0)); stone(0, m(2, 0)); stone(0, m(0, 1)); stone(1, m(2, 1)); stone(0, m(1, 1)); stone(1, m(1, 0) + Offset(0f, c * .10f), .34f, 20f, .35f, 1.06f) }
}

private fun swell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private class ReversiPage(d: DrawScope) { val c = minOf(d.size.width / 5.6f, d.size.height / 4.7f); val o = Offset(d.size.width / 2 - c * 2.5f, d.size.height / 2 - c * 2f); fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c) }
private fun DrawScope.reversiPage(draw: DrawScope.(ReversiPage, StoneSet) -> Unit) { val g = ReversiPage(this); reversiFelt(g.o, g.c, 5, 4); draw(g, ReversiPictures.of(g.c, this)) }

internal val ReversiGuide = listOf(
    GuidePage("Trap and turn", "Put your disc so that a line of theirs lies between two of yours. They all turn to your colour.", 4f) { t, _ ->
        reversiPage { g, set -> val k = swell(t, .9f, 1.15f)
            with(set) { stone(0, g.m(0, 1)); stone(1, g.m(2, 2)); stone(0, g.m(3, 3)); stone(1, g.m(1, 0))
                for (x in 1..3) { val f = swell(t, 1.2f + (3 - x) * .16f, 1.65f + (3 - x) * .16f); stone(if (f >= 1f) 0 else 1, g.m(x, 1), if (f >= 1f) 0f else f, 180f) }
                if (k > 0f) stone(0, g.m(4, 1), 0f, 0f, (1 - k) * 1.5f, 1f, k) else drawCircle(Color(0xFF2C2B36), g.c * .13f, g.m(4, 1)) }
            drawFinger(g.m(4, 1) + Offset(0f, g.c * .22f), g.c * .95f, (1f - swell(t, 1.5f, 1.9f)), pressed = t in .7f..1.3f) }
    },
    GuidePage("In every direction", "Lines turn across, up and down, and corner to corner, all at once. Dots show where you can go.", 4f) { t, _ ->
        reversiPage { g, set -> val k = swell(t, .7f, .95f); fun f(i: Int) = swell(t, 1f + i * .16f, 1.45f + i * .16f)
            with(set) { for ((x, y) in listOf(2 to 0, 0 to 2, 4 to 0)) stone(0, g.m(x, if (y == 2 && x == 0) 3 else y)); for ((i, q) in listOf(Triple(2, 2, -90f) to 0, Triple(2, 1, -90f) to 1, Triple(1, 3, 180f) to 0, Triple(3, 2, -45f) to 0).withIndex()) { val (p, d) = q; val z = f(d); if (i == 3) { stone(if (z >= 1f) 0 else 1, g.m(3, 2), if (z >= 1f) 0f else z, -45f); continue }; stone(if (z >= 1f) 0 else 1, g.m(p.first, p.second), if (z >= 1f) 0f else z, p.third) }
                stone(0, g.m(4, 1)); if (k > 0f) stone(0, g.m(2, 3), 0f, 0f, (1 - k) * 1.5f, 1f, k) else drawCircle(Color(0xFF2C2B36), g.c * .13f, g.m(2, 3)) } }
    },
    GuidePage("Take the corners", "A disc in a corner can never be turned back. Be careful with the squares beside it.", 3.6f) { t, _ ->
        reversiPage { g, set -> val k = swell(t, .8f, 1.1f); val glow = .5f + .5f * sin(t * 5f)
            drawRect(Color(0xFFFFD23F), g.o, Size(g.c, g.c), alpha = .30f + .25f * glow); for ((x, y) in listOf(1 to 0, 0 to 1, 1 to 1)) drawRect(Color(0xFFE5484D), g.o + Offset(x * g.c, y * g.c), Size(g.c, g.c), alpha = .22f)
            with(set) { stone(0, g.m(3, 0)); stone(0, g.m(3, 3)); stone(1, g.m(2, 1)); for (x in 1..2) { val f = swell(t, 1.1f + x * .16f, 1.5f + x * .16f); stone(if (f >= 1f) 0 else 1, g.m(x, 0), if (f >= 1f) 0f else f, 0f) }; if (k > 0f) stone(0, g.m(0, 0), 0f, 0f, (1 - k) * 1.5f, 1f, k) } }
    },
    GuidePage("Most discs win", "When nobody can move, count the discs. If you have no move, your turn is skipped.", 4f) { t, _ ->
        val c = size.minDimension * .19f; val set = ReversiPictures.of(c, this); val n = (t * 6).toInt(); drawFace(0, Offset(size.width * .16f, size.height * .33f), size.height * .13f, Mood.HAPPY); drawFace(11, Offset(size.width * .16f, size.height * .70f), size.height * .13f, Mood.CALM)
        with(set) { for (i in 0..8) { if (i < n) stone(0, Offset(size.width * (.34f + .066f * i), size.height * .33f)); if (i < n && i < 6) stone(1, Offset(size.width * (.34f + .066f * i), size.height * .70f)) } }
    }
)
