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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val UltimateNames = "Crosses" to "Noughts"
private val UltimateInk = listOf(Color(0xFFFF9A7E), Color(0xFF8FE6CF))
private val UltimateGlow = Color(0xFFFFD45E)
private val UltimatePlaces = listOf("top left", "top middle", "top right", "middle left", "centre", "middle right", "bottom left", "bottom middle", "bottom right")

/** Nine slates in an oak tray. */
private class UltimateSpace(val side: Float) {
    val edge = side * .05f; val gap = (side - edge * 2) * .035f; val b = (side - edge * 2 - gap * 2) / 3; val u = b / 3
    fun board(k: Int) = Rect(edge + k % 3 * (b + gap), edge + k / 3 * (b + gap), edge + k % 3 * (b + gap) + b, edge + k / 3 * (b + gap) + b)
    fun mid(m: Int): Offset { val r = board(m / 9); val s = m % 9; return Offset(r.left + (s % 3 + .5f) * u, r.top + (s / 3 + .5f) * u) }
    fun at(p: Offset): Int? { for (k in 0..8) { val r = board(k); if (r.contains(p)) { val x = ((p.x - r.left) / u).toInt().coerceIn(0, 2); val y = ((p.y - r.top) / u).toInt().coerceIn(0, 2); return k * 9 + y * 3 + x } }; return null }
}

/** A chalk stroke from [a] towards [b], drawn as far as [k]: a soft wide pass and a few thin rough ones. */
private fun DrawScope.ultimateChalk(a: Offset, b: Offset, w: Float, col: Color, seed: Int, k: Float = 1f, alpha: Float = 1f) {
    if (k <= 0f) return
    val e = a + (b - a) * k.coerceIn(0f, 1f); val d = b - a; val l = d.getDistance().coerceAtLeast(1f); val n = Offset(-d.y / l, d.x / l); val rng = Random(seed)
    drawLine(col.copy(alpha = .30f * alpha), a, e, w * 1.35f, StrokeCap.Round)
    drawLine(col.copy(alpha = .88f * alpha), a, e, w * .78f, StrokeCap.Round)
    repeat(3) { val o = n * (w * (rng.nextFloat() - .5f) * .7f); drawLine(lerp(col, Color.White, .35f).copy(alpha = .45f * alpha), a + o, e + o * .6f, w * .22f, StrokeCap.Round) }
    // Little gaps where the chalk skipped on the slate.
    repeat(4) { val t = rng.nextFloat() * k; val p = a + d * t + n * (w * (rng.nextFloat() - .5f) * .6f); drawCircle(Color(0xFF2A3540).copy(alpha = .55f * alpha), w * (.10f + rng.nextFloat() * .10f), p) }
}
private fun DrawScope.ultimateCross(c: Offset, r: Float, w: Float, col: Color, seed: Int, k: Float = 1f, alpha: Float = 1f) {
    ultimateChalk(c + Offset(-r, -r), c + Offset(r, r), w, col, seed, (k * 2f).coerceAtMost(1f), alpha)
    ultimateChalk(c + Offset(r, -r), c + Offset(-r, r), w, col, seed + 7, (k * 2f - 1f).coerceIn(0f, 1f), alpha)
}
private fun DrawScope.ultimateNought(c: Offset, r: Float, w: Float, col: Color, seed: Int, k: Float = 1f, alpha: Float = 1f) {
    if (k <= 0f) return
    val sweep = 360f * k.coerceIn(0f, 1f) + (if (k >= 1f) 14f else 0f); val rng = Random(seed); val tl = c - Offset(r, r * .96f); val s = Size(r * 2, r * 1.92f)
    drawArc(col.copy(alpha = .30f * alpha), -100f, sweep, false, tl, s, style = Stroke(w * 1.35f, cap = StrokeCap.Round))
    drawArc(col.copy(alpha = .88f * alpha), -100f, sweep, false, tl, s, style = Stroke(w * .78f, cap = StrokeCap.Round))
    repeat(3) { val o = (rng.nextFloat() - .5f) * w * .6f; drawArc(lerp(col, Color.White, .35f).copy(alpha = .45f * alpha), -100f, sweep, false, tl - Offset(o, o), Size(s.width + o * 2, s.height + o * 2), style = Stroke(w * .22f, cap = StrokeCap.Round)) }
    repeat(4) { val a = (-100f + rng.nextFloat() * sweep) * PI.toFloat() / 180f; drawCircle(Color(0xFF2A3540).copy(alpha = .55f * alpha), w * (.10f + rng.nextFloat() * .1f), c + Offset(cos(a) * r, sin(a) * r * .96f)) }
}
private fun DrawScope.ultimateMark(who: Int, c: Offset, r: Float, w: Float, seed: Int, k: Float = 1f, alpha: Float = 1f) = if (who == 1) ultimateCross(c, r, w, UltimateInk[0], seed, k, alpha) else ultimateNought(c, r, w, UltimateInk[1], seed, k, alpha)

@Composable
internal fun UltimateGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { UltimateTable(game, state, store, mode) } }

@Composable
private fun UltimateTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<UltimateState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Ultimate.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now.moves) { Ultimate.board(now.moves) }; val over = board.over(); val legal = remember(board) { if (over) emptyList() else board.legal().toList() }
    val crossMoves = board.turn == 1; val mine = friends || crossMoves == now.cross
    val winner: Boolean? = when (board.winner) { 1 -> true; 2 -> false; else -> null }

    // The newest mark draws itself; a small board it wins gets its big mark after.
    val run = remember(session) { Animatable(1f) }; val claim = remember(session) { Animatable(1f) }; var claimed by remember(session) { mutableStateOf(-1) }
    val glow = remember(session) { Animatable(1f) }; var busy by remember(session) { mutableStateOf(false) }
    var press by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<UltimateSpace?>(null) }
    fun start(next: UltimateState) { now = next; hint = null; press = null; ready = false; claimed = -1; scope.launch { run.snapTo(1f); claim.snapTo(1f); glow.snapTo(0f); glow.animateTo(1f, tween(500)) } }

    fun play(m: Int) {
        val before = Ultimate.board(now.moves); val k = m / 9; var next = Ultimate.play(now, m); val after = Ultimate.board(next.moves)
        val takes = before.small[k] == 0 && (after.small[k] == 1 || after.small[k] == 2)
        if (after.over() && mode != BoardMode.LEVELS) {
            val won = when (after.winner) { 1 -> now.cross; 2 -> !now.cross; else -> null }
            next = next.copy(tally = when (won) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && won == true) store.updateVaultBestScore(game, Ultimate.score(next, next.strength))
        }
        now = next; hint = null; press = null; busy = true; claimed = if (takes) k else -1
        scope.launch {
            glow.snapTo(0f); run.snapTo(0f); store.playClip("paper_pencil_tap.wav", if (after.turn == 2) 0 else -3, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            run.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
            if (takes) {
                claim.snapTo(0f); store.playClip("eraser_swish.wav", 2, .5f); launch { delay(200); store.playClip("duel_claim.wav", if (after.small[k] == 1) 0 else -2, .8f) }
                spaceNow?.let { sp -> val r = sp.board(k); sparks.burst(r.center, UltimateInk[after.small[k] - 1], sp.u, 14, 1.2f) }
                claim.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            }
            busy = false; glow.animateTo(1f, tween(320))
        }
    }
    ComputerTurn(now.moves, !mine && !over && !closed, { thinking = it }, { busy }, 560, think = { stop -> val place = now; Ultimate.think(place, if (endless) place.strength else place.level, stop) }) { m -> if (m in legal) play(m) }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (busy) delay(30)
        if (winner != null) { val person = friends || winner == now.cross; if (person) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f)
            spaceNow?.let { sp -> Ultimate.bigLine(board)?.forEach { k -> sparks.burst(sp.board(k).center, UltimateGlow, sp.u, 16, 1.4f) } } }
        delay(1300)
        if (mode != BoardMode.LEVELS || winner == null) { ready = true; return@LaunchedEffect }
        closed = true; val mineWon = (0..8).count { board.small[it] == if (now.cross) 1 else 2 }
        if (winner == now.cross) store.recordVaultWin(game, Ultimate.score(now), "Three boards in a row!", Ultimate.stars(now)) else store.recordVaultLoss(game, "The computer wins", if (mineWon >= 3) "So close. Watch which board each move sends it to." else "Try not to send the computer to a board it can take.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Ultimate.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && !over && !thinking && !busy); val places by rememberUpdatedState(legal); val go by rememberUpdatedState({ m: Int -> play(m) })
    val strength = if (endless) now.strength else level
    val where = if (over) null else if (board.next >= 0) "Play in the ${UltimatePlaces[board.next]} board" else "Play in any open board"

    DuelTable(game, state, store, mode, strength, UltimateNames, now.cross || friends, if (over) null else crossMoves,
        line = { first -> duelLine(if (over) (if (winner == null) "A draw" else if (winner == first) "Three in a row!" else "Good game") else if (first == crossMoves && (friends || first == now.cross) && !looking && now.moves.isNotEmpty()) (if (board.next >= 0) "Your turn: ${UltimatePlaces[board.next]}" else "Your turn: anywhere") else null, mode, first == (now.cross || friends), first == crossMoves, looking, if (now.moves.isEmpty() && !friends) "You play ${if (now.cross) "crosses" else "noughts"}" else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = Ultimate.canUndo(now) && !thinking && !closed && !busy && (!over || !ready), onUndo = { now = Ultimate.undo(now); hint = null; claimed = -1; store.playClip("eraser_swish.wav", 0, .7f) },
        canHint = free, hinting = hint != null || looking, onHint = { if (hint == null && !looking) { store.playTap(); looking = true } }, onTurn = null,
        onAgain = { cross -> start(Ultimate.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(cross = cross, tally = now.tally, strength = now.strength)) },
        right = { first -> Canvas(Modifier.size(28.dp)) { drawCircle(Color(0xFF26313B), size.width / 2); ultimateMark(if (first) 1 else 2, center, size.width * .24f, size.width * .11f, 3) } }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val sp = remember(side) { UltimateSpace(side.toFloat()) }; SideEffect { spaceNow = sp }
            val slate = remember(side) { boardPicture(side, side, density) { drawUltimateBoard(sp) } }; val pulse = rememberPulse(free || hint != null)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Ultimate Noughts board. ${if (over) (if (winner == null) "A draw" else "${if (winner == true) "Crosses" else "Noughts"} win") else "${if (crossMoves) "Crosses" else "Noughts"} to play. $where"}. Boards won: crosses ${(0..8).count { board.small[it] == 1 }}, noughts ${(0..8).count { board.small[it] == 2 }}." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; down.consume()
                        fun near(p: Offset) = sp.at(p)?.takeIf { it in places } ?: places.minByOrNull { (sp.mid(it) - p).getDistance() }?.takeIf { (sp.mid(it) - p).getDistance() < sp.u * .75f }
                        press = near(down.position); if (press != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) else store.playClip("board_slide.wav", 0, .3f)
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val n = near(ch.position); if (n != press) { press = n; if (n != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (ch.changedToUp() || !ch.pressed) break }
                        val m = press; press = null; if (m != null && free) go(m)
                        else if (free && level <= 2) store.showToast(if (board.next >= 0) "Use the ${UltimatePlaces[board.next]} board" else "Tap an empty square in an open board")
                    }
                }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge * .8f, sp.edge); drawImage(slate)
                val u = sp.u; val g = glow.value; val p = pulse(); val last = now.moves.lastOrNull()
                // Where the next move may go: the board lights up, the others rest.
                if (!over && !busy) for (k in 0..8) if (board.open(k)) { val r = sp.board(k).inflate(u * .06f); val a = g * (if (mine) .75f + .25f * p else .45f)
                    drawRoundRect(UltimateGlow.copy(alpha = .10f * a), r.topLeft, r.size, CornerRadius(u * .25f))
                    drawRoundRect(UltimateGlow.copy(alpha = .35f * a), r.topLeft - Offset(u * .03f, u * .03f), Size(r.width + u * .06f, r.height + u * .06f), CornerRadius(u * .28f), style = Stroke(u * .16f))
                    drawRoundRect(UltimateGlow.copy(alpha = a), r.topLeft, r.size, CornerRadius(u * .25f), style = Stroke(u * .07f)) }
                last?.let { m -> val c = sp.mid(m); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .20f), Color.Transparent), c, u * .55f), u * .55f, c) }
                for (m in 0 until 81) { val who = board.cells[m]; if (who == 0) continue; val k = m / 9; val dim = if (board.small[k] != 0 && !(k == claimed && claim.value < 1f)) .24f else 1f
                    ultimateMark(who, sp.mid(m), u * .30f, u * .10f, m * 13, if (m == last) run.value else 1f, dim) }
                // Small boards that are finished: a big mark, or a quiet slate for a full one.
                for (k in 0..8) { val s = board.small[k]; if (s == 0) continue; val r = sp.board(k)
                    if (s == 3) drawRoundRect(Color(0xFF151C22).copy(alpha = .35f), r.topLeft, r.size, CornerRadius(u * .2f))
                    else { val kk = if (k == claimed) claim.value else 1f; drawRoundRect(UltimateInk[s - 1].copy(alpha = .16f * kk), r.topLeft, r.size, CornerRadius(u * .2f)); Ultimate.smallLine(board, k)?.let { l -> if (kk > 0f) ultimateChalk(sp.mid(k * 9 + l[0]), sp.mid(k * 9 + l[2]), u * .07f, Color.White, k, kk, .6f) }; ultimateMark(s, r.center, u * 1.08f, u * .24f, 100 + k, kk) } }
                press?.let { m -> val c = sp.mid(m); drawCircle(Color.White.copy(alpha = .14f), u * .44f, c); ultimateMark(board.turn, c, u * .30f, u * .10f, m * 13, 1f, .55f) }
                hint?.let { m -> val c = sp.mid(m); drawCircle(Color(0xFF5A3200).copy(alpha = .55f), u * (.38f + .05f * p), c, style = Stroke(u * .13f)); drawCircle(Color(0xFFFFC93C), u * (.38f + .05f * p), c, style = Stroke(u * .085f)) }
                if (winner != null && !busy) Ultimate.bigLine(board)?.let { l -> val a = sp.board(l[0]).center; val b = sp.board(l[2]).center; ultimateChalk(a, b, u * .26f, UltimateGlow, 77, 1f, .9f) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            DuelRound(ready && over && !closed, mode, strength, UltimateNames, now.cross || friends, winner, "Boards won: crosses ${(0..8).count { board.small[it] == 1 }}, noughts ${(0..8).count { board.small[it] == 2 }}", now.tally) { store.playTap(); start(if (mode == BoardMode.LEVELS) Ultimate.new(level, Random.nextInt(1, 1_000_000)) else Ultimate.next(now, winner?.let { it == now.cross }, Random.nextInt(1, 1_000_000))) }
        }
    }
}

// ==================== THE BOARD ====================

private fun DrawScope.ultimateSlate(r: Rect, seed: Int) {
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3E4C58), Color(0xFF2F3B46), Color(0xFF26313B)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(r.width * .03f))
    // Fine stone grain and old chalk dust wiped across.
    val rng = Random(seed); val u = 1.1f * density
    repeat((r.width * r.height / (u * u * 30)).toInt().coerceAtMost(7000)) { val p = Offset(r.left + rng.nextFloat() * r.width, r.top + rng.nextFloat() * r.height); drawCircle((if (it % 3 == 0) Color.White else Color.Black).copy(alpha = .05f), u * (.3f + rng.nextFloat() * .5f), p) }
    repeat(5) { val y = r.top + rng.nextFloat() * r.height; val x = r.left + rng.nextFloat() * r.width * .4f; drawOval(Color.White.copy(alpha = .025f), Offset(x, y), Size(r.width * (.4f + rng.nextFloat() * .4f), r.height * .08f)) }
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .06f), Color.Transparent, Color.Black.copy(alpha = .12f)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(r.width * .03f))
}
private fun DrawScope.drawUltimateBoard(sp: UltimateSpace) {
    val w = size.width; val e = sp.edge; val u = sp.u
    drawRect(Color(0xFF3A1D10), Offset(e / 2, e / 2), Size(w - e, w - e))
    drawWood(Rect(e * .6f, e * .6f, w - e * .6f, w - e * .6f), Woods.Oak, 21)
    for (k in 0..8) { val r = sp.board(k)
        // Each slate sits a little lower than the oak around it.
        drawRoundRect(Color.Black.copy(alpha = .45f), r.topLeft - Offset(u * .03f, u * .03f), Size(r.width + u * .06f, r.height + u * .06f), CornerRadius(u * .22f))
        ultimateSlate(r, 30 + k)
        drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .45f), Color.Transparent), r.top, r.top + u * .18f), r.topLeft, Size(r.width, u * .18f), CornerRadius(u * .2f))
        drawRoundRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent), r.left, r.left + u * .14f), r.topLeft, Size(u * .14f, r.height), CornerRadius(u * .2f))
        drawRoundRect(Color(0xFFFFE9C2).copy(alpha = .35f), r.topLeft, r.size, CornerRadius(u * .2f), style = Stroke(u * .02f))
        // The small grid in chalk.
        for (i in 1..2) { val x = r.left + i * u; val y = r.top + i * u; ultimateChalk(Offset(x, r.top + u * .16f), Offset(x, r.bottom - u * .16f), u * .045f, Color(0xFFF2EEE4), k * 10 + i, 1f, .55f); ultimateChalk(Offset(r.left + u * .16f, y), Offset(r.right - u * .16f, y), u * .045f, Color(0xFFF2EEE4), k * 10 + i + 5, 1f, .55f) }
    }
    drawWoodFrame(Rect(0f, 0f, w, w), e, Woods.Walnut)
}

// ==================== COVER AND GUIDE ====================

/** A small version of the big board for the cover and the guide. */
private fun DrawScope.ultimateMini(o: Offset, s: Float, draw: DrawScope.(UltimateSpace) -> Unit = {}) {
    val sp = UltimateSpace(s); val e = sp.edge
    translate(o.x, o.y) {
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE3B57A), Color(0xFFB07A40)), Offset.Zero, Offset(s, s)), Offset.Zero, Size(s, s), CornerRadius(e * 1.2f))
        drawRoundRect(Color.White.copy(alpha = .3f), Offset(e * .2f, e * .2f), Size(s - e * .4f, s - e * .4f), CornerRadius(e), style = Stroke(e * .12f))
        for (k in 0..8) { val r = sp.board(k); drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3E4C58), Color(0xFF26313B)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(sp.u * .2f))
            for (i in 1..2) { drawLine(Color(0xFFF2EEE4).copy(alpha = .45f), Offset(r.left + i * sp.u, r.top + sp.u * .16f), Offset(r.left + i * sp.u, r.bottom - sp.u * .16f), sp.u * .04f, StrokeCap.Round); drawLine(Color(0xFFF2EEE4).copy(alpha = .45f), Offset(r.left + sp.u * .16f, r.top + i * sp.u), Offset(r.right - sp.u * .16f, r.top + i * sp.u), sp.u * .04f, StrokeCap.Round) } }
        draw(sp)
    }
}

internal val UltimateCover: DrawScope.(TextMeasurer) -> Unit = {
    val s = minOf(size.width, size.height) * .84f; val o = Offset(size.width / 2 - s / 2, size.height / 2 - s / 2)
    for (i in 4 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), o + Offset(-i * 2f, i * 3f), Size(s + i * 4f, s + i * 2f), CornerRadius(s * .07f))
    ultimateMini(o, s) { sp -> val u = sp.u
        ultimateMark(1, sp.board(0).center, u * 1.05f, u * .24f, 1); ultimateMark(2, sp.board(8).center, u * 1.05f, u * .24f, 2)
        for ((m, who) in listOf(36 + 0 to 1, 36 + 4 to 2, 36 + 8 to 1, 18 + 4 to 2, 18 + 2 to 1, 54 + 6 to 2, 54 + 1 to 1, 9 + 3 to 2)) ultimateMark(who, sp.mid(m), u * .27f, u * .09f, m)
        val r = sp.board(4).inflate(u * .06f); drawRoundRect(UltimateGlow, r.topLeft, r.size, CornerRadius(u * .25f), style = Stroke(u * .09f))
    }
}

private fun ultimateSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.ultimatePage(draw: DrawScope.(UltimateSpace) -> Unit) { val s = minOf(size.width, size.height) * .92f; ultimateMini(Offset(size.width / 2 - s / 2, size.height / 2 - s / 2), s, draw) }
private fun DrawScope.ultimateLit(sp: UltimateSpace, k: Int, a: Float) { val r = sp.board(k).inflate(sp.u * .06f); drawRoundRect(UltimateGlow.copy(alpha = .12f * a), r.topLeft, r.size, CornerRadius(sp.u * .25f)); drawRoundRect(UltimateGlow.copy(alpha = a), r.topLeft, r.size, CornerRadius(sp.u * .25f), style = Stroke(sp.u * .08f)) }

internal val UltimateGuide = listOf(
    GuidePage("Win small, then big", "Three in a row wins a small board. Three small boards in a row win the game.", 4.4f) { t, _ ->
        ultimatePage { sp -> val u = sp.u
            for ((i, sq) in listOf(0, 4, 8).withIndex()) ultimateMark(1, sp.mid(sq), u * .27f, u * .09f, sq, ultimateSwell(t, .3f + i * .35f, .6f + i * .35f))
            val k1 = ultimateSwell(t, 1.5f, 1.9f); if (k1 > 0f) ultimateMark(1, sp.board(0).center, u * 1.05f, u * .24f, 50, k1)
            if (t > 2.1f) { ultimateMark(1, sp.board(4).center, u * 1.05f, u * .24f, 51, ultimateSwell(t, 2.1f, 2.4f)); ultimateMark(1, sp.board(8).center, u * 1.05f, u * .24f, 52, ultimateSwell(t, 2.5f, 2.8f)) }
            ultimateChalk(sp.board(0).center, sp.board(8).center, u * .24f, UltimateGlow, 3, ultimateSwell(t, 3.0f, 3.5f), .9f)
            ultimateMark(2, sp.mid(9 + 1), u * .27f, u * .09f, 7); ultimateMark(2, sp.mid(27 + 4), u * .27f, u * .09f, 8)
        }
    },
    GuidePage("Your move sends them", "The square you pick in a small board sends your rival to the board in the same place.", 4f) { t, _ ->
        ultimatePage { sp -> val u = sp.u; val k = ultimateSwell(t, .8f, 1.1f)
            ultimateLit(sp, 4, 1f - ultimateSwell(t, 1.1f, 1.4f)); ultimateMark(1, sp.mid(36 + 2), u * .27f, u * .09f, 4, k)
            if (t > 1.3f) { ultimateLit(sp, 2, ultimateSwell(t, 1.3f, 1.7f)); val a = sp.mid(36 + 2); val b = sp.board(2).center; ultimateChalk(a, b, u * .08f, Color.White, 9, ultimateSwell(t, 1.3f, 1.8f), .7f) }
            drawFinger(sp.mid(36 + 2) + Offset(u * .1f, u * .35f), u * 1.1f, 1f - ultimateSwell(t, 1.2f, 1.6f), pressed = t in .5f..1.1f)
        }
    },
    GuidePage("Play where it glows", "Only the glowing board is open. If it is already finished, you may play in any open board.", 4f) { t, _ ->
        ultimatePage { sp -> val u = sp.u; val free = t > 2f
            ultimateMark(2, sp.board(5).center, u * 1.05f, u * .24f, 1)
            if (!free) ultimateLit(sp, 3, .6f + .4f * sin(t * 5f)) else for (k in listOf(0, 1, 2, 3, 4, 6, 7, 8)) ultimateLit(sp, k, ultimateSwell(t, 2f, 2.4f) * (.6f + .4f * sin(t * 5f)))
            ultimateMark(1, sp.mid(9 * 7 + 5), u * .27f, u * .09f, 3, ultimateSwell(t, 1.4f, 1.8f))
        }
    },
    GuidePage("Grow with the computer", "Every level it looks a little further ahead. Undo and hints are always there, or play a friend on this phone.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val d = size.minDimension * .085f; for (i in 0..4) { val c = Offset(size.width * (.14f + .18f * i), size.height * .74f); drawCircle(Color(0xFF26313B), d * 1.2f, c, alpha = if (i <= n) 1f else .35f); ultimateMark(1 + i % 2, c, d * .6f, d * .22f, i, 1f, if (i <= n) 1f else .35f) }
    }
)
