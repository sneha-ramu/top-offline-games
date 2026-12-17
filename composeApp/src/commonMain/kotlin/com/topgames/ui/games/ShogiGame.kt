package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import kotlin.math.sin
import kotlin.random.Random

private val ShogiNames = "Light" to "Dark"

/** A move while it is shown: where it comes from (a square, or a place on a stand), the piece before and after, what it takes. */
private class ShogiShow(val from: Offset, val to: Int, val before: Int, val after: Int, val taken: Int, val dragged: Boolean, val takenTo: Offset?)

@Composable
internal fun ShogiGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { ShogiTable(game, state, store, mode) } }

@Composable
private fun ShogiTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ShogiState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Shogi.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }
    val opts = rememberEastOptions(store, state)

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val fx = rememberEastFx(session)
    val board = remember(now.moves) { Shogi.board(now.moves) }; val squares = remember(board) { board.sq.toList() }; val hands = remember(board) { board.hand.toList() }
    val legal = remember(board) { board.legal().toList() }; val end = remember(board) { Shogi.ended(now, board) }; val check = remember(board) { board.inCheck() }
    val firstMoves = board.side == 0; val mine = friends || firstMoves == now.first
    var turnedByHand by remember(session) { mutableStateOf(false) }; val bottomFirst = if (friends) !turnedByHand else now.first

    var chosen by remember(session) { mutableStateOf<Int?>(null) }        // a square
    var chosenDrop by remember(session) { mutableStateOf<Int?>(null) }    // a kind in hand
    var finger by remember(session) { mutableStateOf<Offset?>(null) }; var aim by remember(session) { mutableStateOf<Int?>(null) }
    var show by remember(session) { mutableStateOf<ShogiShow?>(null) }; val run = remember(session) { Animatable(1f) }; val flip = remember(session) { Animatable(1f) }
    val lift = remember(session) { Animatable(0f) }; val fall = remember(session) { Animatable(if (end == ShogiEnd.MATE) 1f else 0f) }
    var asking by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(end != null) }
    val enter = remember(session) { Animatable(if (now.moves.isEmpty()) 0f else 1f) }; LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(900, easing = LinearEasing)) }
    var space by remember { mutableStateOf<ShogiSpace?>(null) }

    fun clear() { chosen = null; chosenDrop = null; finger = null; aim = null }
    fun start(next: ShogiState) { now = next; clear(); hint = null; asking = null; show = null; ready = false; scope.launch { fall.snapTo(0f); enter.snapTo(0f); enter.animateTo(1f, tween(900, easing = LinearEasing)) } }

    /** Makes a move: the state first, then the picture. */
    fun play(m: Int, dragged: Offset? = null) {
        val sp = space ?: return; val f = Shogi.from(m); val t = Shogi.to(m); val me = board.side
        val before = if (f >= 81) (f - 81) + me * 16 else squares[f]; val after = if (Shogi.promotes(m)) before + 8 else before; val taken = squares[t]
        var next = Shogi.play(now, m); val nb = Shogi.board(next.moves); val over = Shogi.ended(next, nb)
        if (over != null && mode != BoardMode.LEVELS) {
            val bottomWon = if (over == ShogiEnd.MATE) (nb.side == 1) == bottomFirst else null
            next = next.copy(tally = when (bottomWon) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && bottomWon == true) store.updateVaultBestScore(game, Shogi.score(next, next.strength))
        }
        val start = dragged?.let { it - Offset(0f, sp.ch * .55f) } ?: if (f >= 81) sp.slot(me, f - 81) else sp.mid(f)
        show = ShogiShow(start, t, before, after, taken, dragged != null, if (taken != 0) sp.slot(me, ShogiBoard.base(taken and 15)) else null)
        now = next; clear(); hint = null
        fx.job = {
            run.snapTo(0f); flip.snapTo(if (after != before) 0f else 1f); if (dragged == null) store.playClip("board_lift.wav", 0, .55f)
            val far = (sp.mid(t) - start).getDistance() / sp.cw
            run.animateTo(1f, if (dragged != null) tween(110) else tween((200 + 32 * far).toInt().coerceAtMost(420), easing = FastOutSlowInEasing))
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (taken != 0) sparks.burst(sp.mid(t), Color(0xFFE9B949), sp.cw * .9f, 12, 1.1f); if (after != before) sparks.burst(sp.mid(t), Color(0xFFE0453A), sp.cw, 14, 1.2f)
            store.playClip(if (taken != 0) "board_take.wav" else if (f >= 81) "wood_piece_place_heavy.wav" else "board_place_${1 + now.moves.size % 3}.wav", 0, if (f >= 81) .7f else 1f)
            if (after != before) { store.playClip("board_crown.wav"); flip.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
            if (taken != 0) eastPause(160)
            show = null
            if (over == null && nb.inCheck()) { store.playClip("board_check.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            if (over == ShogiEnd.MATE) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); eastPause(120); fall.animateTo(1f, spring(dampingRatio = .46f, stiffness = 130f)) }
        }
    }
    /** The player wants the chosen piece (or the piece in hand) at [to]. */
    fun want(to: Int, dragged: Offset? = null): Boolean {
        val f = chosen ?: chosenDrop?.let { 81 + it } ?: return false
        val fit = legal.filter { Shogi.from(it) == f && Shogi.to(it) == to }; if (fit.isEmpty()) return false
        if (fit.size > 1) { asking = f to to; finger = null; aim = null; return true }
        play(fit[0], dragged); return true
    }

    ComputerTurn(now.moves, !mine && end == null && !closed && space != null, { thinking = it }, { show != null || enter.value < 1f }, think = { stop -> val place = now; Shogi.think(place, if (endless) place.strength else place.level, stop) }) { m -> if (m != 0 && m in legal) play(m) }
    LaunchedEffect(end) {
        if (end == null) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (show != null) delay(30); delay(if (end == ShogiEnd.MATE) 1400 else 800)
        if (mode != BoardMode.LEVELS || end != ShogiEnd.MATE) { ready = true; return@LaunchedEffect }
        closed = true
        if (mine) store.recordVaultLoss(game, "Checkmate", "The computer caught your king. Try again, you can undo a move.") else store.recordVaultWin(game, Shogi.score(now), "Checkmate!", Shogi.stars(now))
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Shogi.hint(place) { !isActive } }; if (now == place && m != 0) { hint = m; clear(); now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && end == null && asking == null && !thinking && show == null); val places by rememberUpdatedState(legal); val men by rememberUpdatedState(squares); val inHand by rememberUpdatedState(hands); val sideNow by rememberUpdatedState(board.side)
    val strength = if (endless) now.strength else level; val winner: Boolean? = if (end == ShogiEnd.MATE) !firstMoves else null

    DuelTable(game, state, store, mode, strength, ShogiNames, bottomFirst, if (end == null) firstMoves else null,
        line = { first -> duelLine(if (winner != null) (if (winner == first) "Wins!" else "Checkmate") else if (end != null) "A draw" else if (check && first == firstMoves) "Check!" else null, mode, first == bottomFirst, first == firstMoves, looking, if (now.moves.size < 2 && !friends) (if (now.first) "You move first" else "You move second") else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = Shogi.canUndo(now) && !thinking && !closed && show == null && (end == null || !ready), onUndo = { now = Shogi.undo(now); clear(); hint = null; asking = null; store.playClip("board_slide.wav"); scope.launch { fall.snapTo(0f) } },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = { turnedByHand = !turnedByHand; store.playClip("board_slide.wav") },
        pickSide = false, askLine = if (friends) "This game will be cleared away." else "Light moves first. Which side would you like?",
        answers = if (friends) listOf("New game" to true) else listOf("Move first" to true, "Move second" to false),
        onAgain = { first -> start(Shogi.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(first = first, tally = now.tally, strength = now.strength)) },
        ratio = { ShogiSpace(964f, false).let { it.width / it.height } },
        right = { first -> if (first == bottomFirst) EastOptionsButton(opts, store, about = "Light up where a picked piece can go or be dropped") }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current; val ink = rememberTextMeasurer(); val turned = !bottomFirst
            val sp = remember(constraints.maxWidth, turned) { ShogiSpace(constraints.maxWidth.toFloat(), turned) }; SideEffect { space = sp }
            val table = remember(sp) { boardPicture(sp.width.toInt(), sp.height.toInt(), density) { drawShogiTable(sp) } }
            val set = remember(sp) { ShogiPictures.of(sp.cw, density, ink) }; val pulse = rememberPulse(hint != null); val showMoves = opts.showMoves
            val go by rememberUpdatedState({ to: Int, at: Offset? -> want(to, at) })
            Canvas(Modifier.size(with(density) { sp.width.toDp() }, with(density) { sp.height.toDp() }).semantics { contentDescription = "Shogi board. ${if (firstMoves) "Light" else "Dark"} to move${if (check) ", in check" else ""}. ${now.moves.lastOrNull()?.let { "Last move to ${Shogi.squareName(Shogi.to(it))}" } ?: "New game"}" }
                .pointerInput(sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture
                        val me = sideNow; val s = sp.at(down.position); val kind = sp.standAt(down.position, me)?.takeIf { inHand[me * 8 + it] > 0 }
                        if (s == null && kind == null) { clear(); return@awaitEachGesture }
                        down.consume()
                        val own = kind != null || (s != null && men[s] != 0 && men[s] shr 4 == me)
                        if (!own) { if (s != null && (chosen != null || chosenDrop != null) && go(s, null)) return@awaitEachGesture; if (chosen != null || chosenDrop != null) store.playClip("board_slide.wav", 0, .4f); clear(); return@awaitEachGesture }
                        val was = chosen to chosenDrop
                        if (kind != null) { chosen = null; chosenDrop = kind } else { chosenDrop = null; chosen = s }
                        hint = null; store.playClip("board_lift.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) }
                        var moved = false; val from = if (kind != null) 81 + kind else s!!
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                            if (!moved && (ch.position - down.position).getDistance() > 7.dp.toPx()) moved = true
                            if (moved) {
                                finger = ch.position; val under = sp.at(ch.position - Offset(0f, sp.ch * .35f)); val fit = places.filter { Shogi.from(it) == from }.map { Shogi.to(it) }.distinct()
                                val near = if (under in fit) under else fit.minByOrNull { (sp.mid(it) - ch.position).getDistance() }?.takeIf { (sp.mid(it) - ch.position).getDistance() < sp.cw * .9f }
                                if (near != aim) { aim = near; if (near != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            }
                            if (ch.changedToUp() || !ch.pressed) break
                        }
                        val to = aim; val at = finger; finger = null; aim = null
                        if (moved) { if (to != null && at != null && go(to, at)) Unit else store.playClip("board_place_1.wav", 0, .5f) }
                        else if (was.first == s && kind == null || was.second == kind && kind != null) clear()
                    }
                }) {
                val cw = sp.cw; val ch = sp.ch; val showing = show; val k = run.value; val e = enter.value
                drawImage(table)
                fun square(s: Int, col: Color) { val m = sp.mid(s); drawRect(col, m - Offset(cw / 2, ch / 2), Size(cw, ch)) }
                now.moves.lastOrNull()?.let { m -> if (Shogi.from(m) < 81) square(Shogi.from(m), Color(0xFFFFD23F).copy(alpha = .30f)); square(Shogi.to(m), Color(0xFFFFD23F).copy(alpha = .45f)) }
                chosen?.let { square(it, Color(0xFF6FD08C).copy(alpha = .50f)) }
                val bottom = sp.bottomSide()
                chosenDrop?.let { kd -> val p = sp.slot(board.side, kd); drawRoundRect(Color(0xFF6FD08C).copy(alpha = .55f), p - Offset(cw * .58f, ch * .50f), Size(cw * 1.16f, ch), androidx.compose.ui.geometry.CornerRadius(cw * .18f)) }
                val kingSq = board.king[board.side]
                if ((check || end == ShogiEnd.MATE) && showing == null) { val p = sp.mid(kingSq); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF2F3F).copy(alpha = .9f), Color(0xFFFF2F3F).copy(alpha = .4f), Color.Transparent), p, cw * .75f), cw * .75f, p) }
                // Where the chosen piece may go, only when the player has asked for it.
                if (showMoves) { val f = chosen ?: chosenDrop?.let { 81 + it }; if (f != null) for (t in legal.filter { Shogi.from(it) == f }.map { Shogi.to(it) }.distinct()) { val p = sp.mid(t); if (squares[t] == 0) { drawCircle(Color.Black.copy(alpha = .22f), cw * .15f, p + Offset(0f, cw * .02f)); drawCircle(Color(0xFF3DB26B), cw * .14f, p); drawCircle(Color.White.copy(alpha = .35f), cw * .05f, p - Offset(cw * .04f, cw * .05f)) } else drawCircle(Color(0xFFE5484D), cw * .45f, p, style = Stroke(cw * .07f)) } }
                aim?.let { val p = sp.mid(it); drawRect(Color.White.copy(alpha = .85f), p - Offset(cw * .47f, ch * .47f), Size(cw * .94f, ch * .94f), style = Stroke(cw * .055f)) }
                with(set) {
                    // Pieces in hand, with how many when there are more than one.
                    for (side in 0..1) for (kd in 1..7) {
                        var n = hands[side * 8 + kd]; if (showing != null && showing.takenTo != null && side == 1 - board.side && ShogiBoard.base(showing.taken and 15) == kd && k < 1f) n -= 1
                        if (n <= 0) continue; val p = sp.slot(side, kd); val lifted = chosenDrop == kd && side == board.side
                        if (lifted && finger != null && n == 1) continue
                        piece(kd + side * 16, p, side != bottom, .92f, 1f, if (lifted) .5f * lift.value else 0f)
                        if (n > 1) { val b = p + Offset(cw * .42f, -ch * .30f); drawCircle(Color(0xFF7A3E8E), cw * .19f, b); drawCircle(Color.White, cw * .19f, b, style = Stroke(cw * .03f)); val m = ink.measure("$n", TextStyle(Color.White, fontSize = (cw * .24f / density.density).sp / density.fontScale, fontWeight = FontWeight.Black)); drawText(m, topLeft = b - Offset(m.size.width / 2f, m.size.height / 2f)) }
                    }
                    val order = (0..80).sortedBy { sp.mid(it).y }
                    for (s in order) {
                        val p = squares[s]; if (p == 0 || (showing != null && s == showing.to) || (s == chosen && finger != null)) continue
                        val mid = sp.mid(s); val dn = (p shr 4) != bottom
                        if (e < 1f) { val late = (if (!dn) 0f else .12f) + (mid.x / sp.width) * .30f; val t = ((e - late) / .5f).coerceIn(0f, 1f); if (t > 0f) piece(p, mid, dn, 1f, t, (1 - t) * (1 - t) * 2.4f) }
                        else if (s == kingSq && fall.value > .01f && showing == null) rotate(-80f * fall.value, mid + Offset(-cw * .2f, ch * .4f)) { piece(p, mid, dn) }
                        else piece(p, mid, dn, if (s == chosen) 1.05f else 1f, 1f, if (s == chosen) .45f * lift.value else 0f)
                    }
                    if (showing != null) {
                        val end2 = sp.mid(showing.to); val pos = showing.from + (end2 - showing.from) * k; val dn = (showing.before shr 4) != bottom
                        if (showing.taken != 0 && showing.takenTo != null) { val t = ((k - .55f) / .45f).coerceIn(0f, 1f); val tk = ShogiBoard.base(showing.taken and 15) + (showing.before shr 4) * 16; val q = boardGlide(end2, showing.takenTo, t); if (t <= 0f) piece(showing.taken, end2, (showing.taken shr 4) != bottom) else piece(tk, q, (showing.before shr 4) != bottom, 1f - .08f * t, 1f, liftAt(t) * 1.3f) }
                        val face = if (k < 1f) showing.before else if (flip.value < .5f) showing.before else showing.after; val fx = if (showing.before != showing.after && k >= 1f) kotlin.math.abs(1f - 2f * flip.value).coerceAtLeast(.04f) else 1f
                        piece(face, pos, dn, 1f + .06f * liftAt(k), 1f, if (showing.dragged) (1 - k) * .8f else liftAt(k) * .9f, fx)
                    }
                    finger?.let { f -> val p = chosen?.let { squares[it] } ?: chosenDrop?.let { it + board.side * 16 }; if (p != null) piece(p, f - Offset(0f, ch * .55f * lift.value), (p shr 4) != bottom, 1f + .22f * lift.value, 1f, lift.value) }
                }
                hint?.let { m -> val a = if (Shogi.from(m) >= 81) sp.slot(board.side, Shogi.from(m) - 81) else sp.mid(Shogi.from(m)); drawHintWay(a, sp.mid(Shogi.to(m)), cw, pulse()) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            EastGoalBanner(now.moves.size <= 1, "Checkmate the rival king. Pieces you take join your hand.")
            asking?.let { (f, t) -> ShogiPromoteCard(squares[f], set) { yes -> asking = null; legal.firstOrNull { Shogi.from(it) == f && Shogi.to(it) == t && Shogi.promotes(it) == yes }?.let { play(it) } } }
            DuelRound(ready && end != null && !closed, mode, strength, ShogiNames, bottomFirst, winner, when (end) { ShogiEnd.REPETITION -> "The same position came up four times"; ShogiEnd.LONG -> "A very long game, called a draw"; else -> "Checkmate in ${(now.moves.size + 1) / 2} moves" }, now.tally) {
                store.playTap(); start(if (mode == BoardMode.LEVELS) Shogi.new(level, Random.nextInt(1, 1_000_000)) else Shogi.next(now, winner?.let { it == now.first }, Random.nextInt(1, 1_000_000)))
            }
        }
    }
}

/** Promote or keep: both pieces side by side. */
@Composable
private fun ShogiPromoteCard(piece: Int, set: ShogiSet, onPick: (Boolean) -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .6f, stiffness = 420f)) }
    Surface(Modifier.graphicsLayer { scaleX = .7f + .3f * k.value; scaleY = scaleX; alpha = k.value.coerceIn(0f, 1f) }, shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 16.dp) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Promote this piece?", fontSize = 17.sp, fontWeight = FontWeight.Black)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((yes, words) in listOf(true to "Promote", false to "Keep")) Surface(shape = RoundedCornerShape(18.dp), color = Look.CreamDeep, modifier = Modifier.clickable(onClickLabel = words) { onPick(yes) }.semantics { contentDescription = words }) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(62.dp, 66.dp)) { with(set) { val p = (piece and 15) + if (yes) 8 else 0; piece((piece and 16) or p, center, false, size.width / (set.w * 1.15f)) } }
                        Text(words, fontSize = 14.sp, fontWeight = FontWeight.Black); Text(shogiLabel((piece and 15) + if (yes) 8 else 0), fontSize = 13.sp, color = Look.InkSoft)
                    }
                }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

internal val ShogiCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val u = minOf(size.width, size.height) * .86f; val cw = u / 3.4f; val ch = cw * 1.08f; val o = Offset(size.width / 2 - cw * 1.5f, size.height / 2 - ch * 1.0f)
    drawShogiCorner(o, cw, ch, 3, 2)
    val set = ShogiPictures.of(cw * 1.05f, this, ink)
    with(set) { piece(7 + 16, o + Offset(cw * .5f, ch * .5f), true); piece(8, o + Offset(cw * 1.5f, ch * 1.45f), false, 1.12f); piece(15, o + Offset(cw * 2.5f, ch * .55f), false) }
}

private fun shogiEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private class ShogiPage(d: DrawScope) { val cw = minOf(d.size.width / 5.8f, d.size.height / 5.2f); val ch = cw * 1.08f; val o = Offset(d.size.width / 2 - cw * 2.5f, d.size.height / 2 - ch * 2f); fun m(x: Int, y: Int) = o + Offset((x + .5f) * cw, (y + .5f) * ch) }

internal val ShogiGuide = listOf(
    GuidePage("Each piece has its moves", "Tap or drag a piece. The rook goes any distance in a line; the gold steps one square, but not back on a slant.", 4.4f) { t, ink ->
        val g = ShogiPage(this); drawShogiCorner(g.o, g.cw, g.ch, 5, 4); val set = ShogiPictures.of(g.cw, this, ink)
        val k = shogiEase(t, .8f, 1.6f); val a = g.m(0, 3); val b = g.m(0, 0); val k2 = shogiEase(t, 2.2f, 2.8f); val c = g.m(3, 2); val d = g.m(3, 1)
        with(set) { piece(1 + 16, g.m(2, 0), true); piece(7, boardGlide(a, b, k), false, 1f, 1f, liftAt(k) * .7f); piece(5, boardGlide(c, d, k2), false, 1f, 1f, liftAt(k2) * .7f); piece(3 + 16, g.m(4, 0), true) }
        drawFinger((if (t < 2f) boardGlide(a, b, k) else boardGlide(c, d, k2)) + Offset(g.cw * .05f, g.ch * .30f), g.cw, 1f - shogiEase(t, 3.4f, 3.8f), pressed = t in .5f..1.7f || t in 2f..2.9f)
    },
    GuidePage("Take and use again", "A piece you take joins your stand. On your turn, drop it on any empty square instead of moving.", 4.6f) { t, ink ->
        val g = ShogiPage(this); drawShogiCorner(g.o, g.cw, g.ch, 5, 4); val set = ShogiPictures.of(g.cw, this, ink)
        val stand = Offset(size.width / 2, g.o.y + g.ch * 4.85f); drawRoundRect(Color(0xFF8A4E26), stand - Offset(g.cw * 1.6f, g.ch * .55f), Size(g.cw * 3.2f, g.ch * 1.1f), androidx.compose.ui.geometry.CornerRadius(g.cw * .2f))
        val k = shogiEase(t, .5f, 1.2f); val fly = shogiEase(t, 1.2f, 1.8f); val drop = shogiEase(t, 2.6f, 3.3f)
        with(set) {
            if (fly < 1f) piece(if (fly > 0f) 6 else 6 + 16, if (fly > 0f) boardGlide(g.m(2, 1), stand, fly) else g.m(2, 1), fly <= 0f, 1f, 1f, liftAt(fly))
            piece(7, boardGlide(g.m(2, 3), g.m(2, 1), k), false, 1f, 1f, liftAt(k) * .6f)
            if (fly >= 1f) piece(6, boardGlide(stand, g.m(4, 2), drop), false, .92f + .08f * drop, 1f, liftAt(drop))
        }
    },
    GuidePage("Promote on the far side", "Moving into the last three rows, a piece may turn over. It goes red and moves in a new way.", 4.2f) { t, ink ->
        val g = ShogiPage(this); drawShogiCorner(g.o, g.cw, g.ch, 5, 4); drawRect(Color(0xFFD9562E).copy(alpha = .12f), g.o, Size(g.cw * 5, g.ch * 3)); val set = ShogiPictures.of(g.cw, this, ink)
        val k = shogiEase(t, .6f, 1.2f); val f = shogiEase(t, 1.4f, 2.0f); val p = boardGlide(g.m(2, 3), g.m(2, 2), k)
        with(set) { piece(if (f < .5f) 1 else 9, p, false, 1f + .2f * sin(f * PI.toFloat()), 1f, liftAt(k) * .5f + sin(f * PI.toFloat()) * .6f, kotlin.math.abs(1f - 2f * f).coerceAtLeast(.05f)); piece(7 + 16, g.m(0, 0), true); piece(6, g.m(4, 3), false) }
        if (f > 0f && f < 1f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = .8f), Color.Transparent), p, g.cw), g.cw, p, alpha = sin(f * PI.toFloat()))
    },
    GuidePage("Catch the king", "Attack the king so it has no escape. Light moves first. Undo and hints are always there, or play a friend.", 4f) { t, ink ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.30f - if (on) .03f else 0f)), r * (if (on) .72f else .50f), if (on) Mood.HAPPY else Mood.CALM) }
        val set = ShogiPictures.of(size.minDimension * .20f, this, ink); with(set) { for ((i, kd) in listOf(1, 3, 5, 7, 8).withIndex()) piece(kd, Offset(size.width * (.14f + .18f * i), size.height * .74f), false, if (i == n) 1.1f else .95f, if (i <= n) 1f else .4f) }
    }
)
