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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal val FoxNames = "Fox" to "Hounds"
private val FoxRed = Color(0xFFE0742A); private val FoxCream = Color(0xFFFFF1DC); private val HoundTan = Color(0xFFC89A62); private val HoundBrown = Color(0xFF6B4226)

// ==================== PIECES ====================

/** The fox: a red wooden token with a fox's face, ears up. */
internal fun DrawScope.drawFoxToken(c: Offset, r: Float) {
    drawDisc(c, r, FoxRed, thick = .22f)
    val f = c - Offset(0f, r * .02f); val u = r * .62f
    val ears = listOf(-1f, 1f).map { s -> Path().apply { moveTo(f.x + s * u * .28f, f.y - u * .55f); lineTo(f.x + s * u * .78f, f.y - u * 1.18f); lineTo(f.x + s * u * .88f, f.y - u * .30f); close() } }
    for (e in ears) { drawPath(e, Color(0xFF8E3A12)); drawPath(e, Color(0xFF3A1A0C), style = Stroke(u * .06f, join = StrokeJoin.Round)) }
    val head = Path().apply { moveTo(f.x - u * .95f, f.y - u * .30f); quadraticTo(f.x, f.y - u * .98f, f.x + u * .95f, f.y - u * .30f); quadraticTo(f.x + u * .60f, f.y + u * .40f, f.x, f.y + u * .92f); quadraticTo(f.x - u * .60f, f.y + u * .40f, f.x - u * .95f, f.y - u * .30f); close() }
    drawPath(head, Brush.verticalGradient(listOf(Color(0xFFF79A4A), Color(0xFFD25A18)), f.y - u, f.y + u))
    val cheeks = Path().apply { moveTo(f.x - u * .88f, f.y - u * .18f); quadraticTo(f.x - u * .35f, f.y + u * .05f, f.x, f.y + u * .40f); quadraticTo(f.x + u * .35f, f.y + u * .05f, f.x + u * .88f, f.y - u * .18f); quadraticTo(f.x + u * .55f, f.y + u * .45f, f.x, f.y + u * .92f); quadraticTo(f.x - u * .55f, f.y + u * .45f, f.x - u * .88f, f.y - u * .18f); close() }
    drawPath(cheeks, FoxCream)
    for (s in listOf(-1f, 1f)) { val e = f + Offset(s * u * .36f, -u * .20f); drawOval(Color(0xFF2A160C), e - Offset(u * .10f, u * .07f), Size(u * .20f, u * .14f)); drawCircle(Color.White.copy(alpha = .8f), u * .03f, e + Offset(-u * .03f, -u * .02f)) }
    drawCircle(Color(0xFF2A160C), u * .11f, f + Offset(0f, u * .78f))
    drawPath(head, Color(0xFF3A1A0C).copy(alpha = .55f), style = Stroke(u * .05f, join = StrokeJoin.Round))
}

/** A hound: a pale wooden token with a hound's face and long soft ears. */
internal fun DrawScope.drawHoundToken(c: Offset, r: Float) {
    drawDisc(c, r, Color(0xFFEBDDC4), thick = .22f)
    val f = c - Offset(0f, r * .02f); val u = r * .62f
    drawOval(Brush.verticalGradient(listOf(Color(0xFFD9B887), HoundTan), f.y - u * .9f, f.y + u * .8f), f - Offset(u * .70f, u * .82f), Size(u * 1.40f, u * 1.55f))
    for (s in listOf(-1f, 1f)) { val ear = Path().apply { moveTo(f.x + s * u * .55f, f.y - u * .62f); cubicTo(f.x + s * u * 1.15f, f.y - u * .55f, f.x + s * u * 1.10f, f.y + u * .35f, f.x + s * u * .78f, f.y + u * .55f); cubicTo(f.x + s * u * .58f, f.y + u * .30f, f.x + s * u * .58f, f.y - u * .20f, f.x + s * u * .55f, f.y - u * .62f); close() }; drawPath(ear, HoundBrown); drawPath(ear, Color(0xFF2E1A0E).copy(alpha = .6f), style = Stroke(u * .05f)) }
    drawOval(Color(0xFFFFF6E6), f + Offset(-u * .40f, u * .05f), Size(u * .80f, u * .66f))
    drawLine(Color.White.copy(alpha = .8f), f + Offset(0f, -u * .78f), f + Offset(0f, u * .1f), u * .16f, StrokeCap.Round)
    for (s in listOf(-1f, 1f)) { val e = f + Offset(s * u * .30f, -u * .16f); drawCircle(Color(0xFF2A160C), u * .085f, e); drawCircle(Color.White.copy(alpha = .8f), u * .028f, e + Offset(-u * .025f, -u * .025f)) }
    drawOval(Color(0xFF2A160C), f + Offset(-u * .16f, u * .14f), Size(u * .32f, u * .20f))
    drawArc(Color(0xFF5A3420), 20f, 140f, false, f + Offset(-u * .18f, u * .22f), Size(u * .36f, u * .30f), style = Stroke(u * .05f, cap = StrokeCap.Round))
}

private class FoxSet(val r: Float, density: Density) {
    private val s = (r * 2.7f).toInt()
    private val fox = boardPicture(s, s, density) { drawFoxToken(Offset(s / 2f, s / 2f - r * .12f), r) }
    private val hound = boardPicture(s, s, density) { drawHoundToken(Offset(s / 2f, s / 2f - r * .12f), r) }
    fun DrawScope.piece(isFox: Boolean, c: Offset, scale: Float = 1f, alpha: Float = 1f, lift: Float = 0f) {
        val up = r * .5f * lift
        drawContact(c + Offset(r * .08f * (1 + lift), r * (.28f + .12f * lift)), r * 1.12f * scale * (1 + .25f * lift), r * 1.04f * scale * (1 + .2f * lift), .48f * alpha * (1 - .4f * lift))
        putPicture(if (isFox) fox else hound, c - Offset(0f, up - r * .12f * scale), s * scale, s * scale, alpha)
    }
}
private object FoxPictures { private val sets = LinkedHashMap<Int, FoxSet>(); fun of(r: Float, d: Density) = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); FoxSet(r, d) } }

// ==================== BOARD ====================

internal class FoxSpace(val width: Float, val turned: Boolean) {
    val edge = width * .05f; val c = (width - edge * 2) / 8
    fun mid(s: Int): Offset { val r = s / 8; val col = s % 8; val vr = if (turned) 7 - r else r; val vc = if (turned) 7 - col else col; return Offset(edge + (vc + .5f) * c, edge + (vr + .5f) * c) }
    fun at(p: Offset): Int? { val x = ((p.x - edge) / c).toInt(); val y = ((p.y - edge) / c).toInt(); if (p.x < edge || p.y < edge || x !in 0..7 || y !in 0..7) return null; val r = if (turned) 7 - y else y; val col = if (turned) 7 - x else x; return r * 8 + col }
}

/** A woodland board: birch and walnut squares, little leaves in the corners of the light ones, a frame of oak. */
private fun DrawScope.drawFoxBoard(sp: FoxSpace) {
    val w = size.width; val c = sp.c; val whole = Rect(0f, 0f, w, w)
    drawWoodFrame(whole, sp.edge, Woods.Oak, brass = false)
    for (r in 0..7) for (col in 0..7) {
        val o = Offset(sp.edge + col * c, sp.edge + r * c); val rect = Rect(o, Size(c, c))
        if ((r + col) % 2 == 1) { drawWood(rect, WoodTone(Color(0xFF8A6844), Color(0xFF6E4F31), Color(0xFF4A321D)), 7 + r * 8 + col, strong = .3f); drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .06f), Color.Black.copy(alpha = .10f)), o.y, o.y + c), o, Size(c, c)) }
        else { drawWood(rect, WoodTone(Color(0xFFF6EBD3), Color(0xFFEADBBB), Color(0xFFD3BD93)), 101 + r * 8 + col, strong = .15f); val leaf = o + Offset(c * .80f, c * .20f); val a = (r * 37 + col * 11) % 360f; rotateLeaf(leaf, c * .10f, a) }
    }
    drawRect(Color(0xFF3A2414).copy(alpha = .6f), Offset(sp.edge, sp.edge), Size(c * 8, c * 8), style = Stroke(c * .04f))
}
private fun DrawScope.rotateLeaf(at: Offset, s: Float, angle: Float) {
    val a = angle * PI.toFloat() / 180f; val d = Offset(cos(a), sin(a)); val n = Offset(-d.y, d.x)
    val p = Path().apply { val tip = at + d * s; val back = at - d * s; moveTo(back.x, back.y); quadraticTo((at + n * s * .6f).x, (at + n * s * .6f).y, tip.x, tip.y); quadraticTo((at - n * s * .6f).x, (at - n * s * .6f).y, back.x, back.y); close() }
    drawPath(p, Color(0xFFB98A3A).copy(alpha = .28f))
}

// ==================== SCREEN ====================

private class FoxShow(val from: Int, val to: Int, val fox: Boolean, val dragged: Offset?)

@Composable
internal fun FoxHoundsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { FoxHoundsTable(game, state, store, mode) } }

@Composable
private fun FoxHoundsTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FoxState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: FoxHounds.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }
    val opts = rememberEastOptions(store, state)

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val fx = rememberEastFx(session)
    val place = remember(now.moves) { FoxHounds.place(now.moves) }; val legal = remember(place) { place.legal().toList() }
    val end = remember(place) { FoxHounds.ended(place) }; val foxMoves = place.foxToMove; val mine = friends || foxMoves == now.fox
    var turnedByHand by remember(session) { mutableStateOf(false) }; val bottomFox = if (friends) !turnedByHand else now.fox
    // The fox starts at the bottom; whoever plays the hounds sees them at the bottom instead.
    val turned = !bottomFox

    var chosen by remember(session) { mutableStateOf<Int?>(null) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }; var aim by remember(session) { mutableStateOf<Int?>(null) }
    var show by remember(session) { mutableStateOf<FoxShow?>(null) }; val run = remember(session) { Animatable(1f) }; val lift = remember(session) { Animatable(0f) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(end != null) }; val glow = remember(session) { Animatable(if (end != null) 1f else 0f) }
    var spaceNow by remember { mutableStateOf<FoxSpace?>(null) }
    val enter = remember(session) { Animatable(if (now.moves.isEmpty()) 0f else 1f) }; LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(700, easing = LinearEasing)) }

    fun start(next: FoxState) { now = next; chosen = null; hint = null; show = null; ready = false; scope.launch { glow.snapTo(0f); enter.snapTo(0f); enter.animateTo(1f, tween(700, easing = LinearEasing)) } }
    fun play(m: Int, dragged: Offset? = null) {
        val a = FoxHounds.from(m); val b = FoxHounds.to(m); val wasFox = place.foxToMove
        var next = FoxHounds.play(now, m); val np = FoxHounds.place(next.moves); val over = np.ended()
        if (over != null && mode != BoardMode.LEVELS) {
            val bottomWon = (over == FoxEnd.FOX) == bottomFox
            next = next.copy(tally = if (bottomWon) next.tally.youWon() else next.tally.theyWon())
            if (endless && bottomWon) store.updateVaultBestScore(game, FoxHounds.score(next, next.strength))
        }
        show = FoxShow(a, b, wasFox, dragged); now = next; chosen = null; hint = null; finger = null; aim = null
        fx.job = {
            run.snapTo(0f); if (dragged == null) store.playClip("board_lift.wav", 0, .45f)
            run.animateTo(1f, if (dragged != null) tween(100) else tween(260, easing = FastOutSlowInEasing))
            show = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            spaceNow?.let { sp -> sparks.burst(sp.mid(b) + Offset(0f, sp.c * .25f), if (wasFox) Color(0xFFE9A15B) else Color(0xFFD9C7A3), sp.c * .55f, 7, .7f) }
            store.playClip(if (wasFox) "pawn_hop_${1 + next.moves.size % 2}.wav" else "board_place_${1 + next.moves.size % 3}.wav", 0, .8f)
            if (over != null) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); val sp = spaceNow
                if (over == FoxEnd.FOX) { store.playClip("chime_breeze.wav"); sp?.let { sparks.burst(it.mid(np.fox), FoxRed, it.c, 18, 1.4f) } } else { store.playClip("board_check.wav", 0, .7f); sp?.let { s -> for (h in np.hounds) sparks.burst(s.mid(h), HoundTan, s.c * .6f, 6) } }
                glow.animateTo(1f, tween(700))
            }
        }
    }
    fun want(a: Int, b: Int, at: Offset?): Boolean { val m = legal.firstOrNull { FoxHounds.from(it) == a && FoxHounds.to(it) == b } ?: return false; play(m, at); return true }

    ComputerTurn(now.moves, !mine && end == null && !closed, { thinking = it }, { show != null || enter.value < 1f }, think = { stop -> val s = now; FoxHounds.think(s, if (endless) s.strength else s.level, stop) }) { m -> if (m != 0 && m in legal) play(m) }
    LaunchedEffect(end) {
        if (end == null) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (show != null) delay(30); delay(900)
        if (mode != BoardMode.LEVELS) { ready = true; return@LaunchedEffect }
        closed = true
        val won = (end == FoxEnd.FOX) == now.fox
        if (won) store.recordVaultWin(game, FoxHounds.score(now), if (now.fox) "The fox got away!" else "The fox is caught!", FoxHounds.stars(now))
        else store.recordVaultLoss(game, if (now.fox) "The hounds caught you" else "The fox slipped past", if (now.fox) "Look for a gap before the line closes. You can undo a move." else "Keep the hounds in a line and close the gaps. You can undo a move.")
    }
    if (looking) LaunchedEffect(Unit) { val s = now; try { val m = withContext(Dispatchers.Default) { FoxHounds.hint(s) { !isActive } }; if (now == s && m != 0) { hint = m; chosen = null; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && end == null && !thinking && show == null); val moves by rememberUpdatedState(legal); val live by rememberUpdatedState(place)
    val strength = if (endless) now.strength else level; val winner: Boolean? = end?.let { it == FoxEnd.FOX }

    DuelTable(game, state, store, mode, strength, FoxNames, bottomFox, if (end == null) foxMoves else null,
        line = { first -> duelLine(if (winner != null) (if (winner == first) (if (first) "Got away!" else "Caught it!") else (if (first) "Caught" else "It got past")) else null, mode, first == bottomFox, first == foxMoves, looking, if (now.moves.size < 2 && !friends) (if (now.fox) "You are the fox" else "You are the hounds") else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = FoxHounds.canUndo(now) && !thinking && !closed && show == null && (end == null || !ready), onUndo = { now = FoxHounds.undo(now); chosen = null; hint = null; store.playClip("board_slide.wav"); scope.launch { glow.snapTo(0f) } },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = { turnedByHand = !turnedByHand; store.playClip("board_slide.wav") },
        pickSide = false, askLine = "Which side would you like? The fox moves first.", answers = if (friends) listOf("New game" to true) else listOf("Be the fox" to true, "Be the hounds" to false),
        onAgain = { fox -> start(FoxHounds.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(fox = fox || friends, tally = now.tally, strength = now.strength)) },
        swatch = { first -> { if (first) drawFoxToken(center, size.minDimension * .42f) else drawHoundToken(center, size.minDimension * .42f) } },
        right = { first -> if (first == bottomFox) EastOptionsButton(opts, store) }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current; val side = minOf(constraints.maxWidth, constraints.maxHeight).toFloat()
            val sp = remember(side, turned) { FoxSpace(side, turned) }; SideEffect { spaceNow = sp }
            val wood = remember(side) { boardPicture(side.toInt(), side.toInt(), density) { drawFoxBoard(FoxSpace(side, false)) } }
            val set = remember(sp) { FoxPictures.of(sp.c * .42f, density) }; val pulse = rememberPulse(hint != null); val showMoves = opts.showMoves
            val dapple by rememberInfiniteTransition(label = "dapple").animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse), label = "dapple")
            val go by rememberUpdatedState({ a: Int, b: Int, at: Offset? -> want(a, b, at) })
            Canvas(Modifier.size(with(density) { side.toDp() }).semantics { contentDescription = "Fox and hounds board. ${if (foxMoves) "Fox" else "Hounds"} to move. Fox on ${FoxHounds.squareName(place.fox)}, hounds on ${place.hounds.sorted().joinToString(" ") { FoxHounds.squareName(it) }}" }
                .pointerInput(sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture
                        val s = sp.at(down.position) ?: run { chosen = null; return@awaitEachGesture }; down.consume()
                        val p = live; val was = chosen; val own = if (p.foxToMove) s == p.fox else p.hounds.any { it == s }
                        if (!own) { if (was != null && !go(was, s, null)) { chosen = null; store.playClip("board_slide.wav", 0, .4f) }; return@awaitEachGesture }
                        chosen = s; hint = null; store.playClip("board_lift.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) }
                        var moved = false
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                            if (!moved && (ch.position - down.position).getDistance() > 7.dp.toPx()) moved = true
                            if (moved) { finger = ch.position; val fit = moves.filter { FoxHounds.from(it) == s }.map { FoxHounds.to(it) }; val near = fit.minByOrNull { (sp.mid(it) - ch.position).getDistance() }?.takeIf { (sp.mid(it) - ch.position).getDistance() < sp.c * .8f }; if (near != aim) { aim = near; if (near != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                            if (ch.changedToUp() || !ch.pressed) break
                        }
                        val to = aim; val at = finger; finger = null; aim = null
                        if (moved) { if (to != null && at != null) go(s, to, at) else store.playClip("board_place_1.wav", 0, .5f) } else if (was == s) chosen = null
                    }
                }) {
                val c = sp.c; val showing = show; val k = run.value; val e = enter.value
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge * .4f, sp.edge * .6f)
                drawImage(wood)
                // Soft light through the leaves drifts slowly over the board.
                run { val glow = if (Look.dark) Color(0xFFBFD4FF).copy(alpha = .10f) else Color(0xFFFFF1C2).copy(alpha = .20f); val tau = 2 * PI.toFloat()
                    for (k in 0..3) { val ph = dapple * tau + k * 1.7f; val at = Offset(size.width * (.18f + .22f * k) + cos(ph) * sp.c * .8f, size.width * (if (k % 2 == 0) .3f else .68f) + sin(ph * .7f) * sp.c * .6f); val r = sp.c * (1.6f + .4f * (k % 2))
                        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(glow, Color.Transparent), at, r), r, at) } }
                // The fox's way out: the far row glows softly when the fox gets away.
                if (end == FoxEnd.FOX) for (col in 0..7) { val p = sp.mid(col); drawRect(Color(0xFFFFE08A).copy(alpha = .30f * glow.value), p - Offset(c / 2, c / 2), Size(c, c)) }
                now.moves.lastOrNull()?.let { m -> for ((s, a) in listOf(FoxHounds.from(m) to .35f, FoxHounds.to(m) to .55f)) { val p = sp.mid(s); drawRoundRect(Color(0xFFFFD23F).copy(alpha = a), p - Offset(c * .46f, c * .46f), Size(c * .92f, c * .92f), CornerRadius(c * .12f), style = Stroke(c * .05f)) } }
                chosen?.let { val p = sp.mid(it); drawRoundRect(Color(0xFF6FD08C).copy(alpha = .55f), p - Offset(c * .48f, c * .48f), Size(c * .96f, c * .96f), CornerRadius(c * .12f)) }
                if (end == FoxEnd.HOUNDS && showing == null) { val p = sp.mid(place.fox); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF2F3F).copy(alpha = .55f * glow.value), Color.Transparent), p, c * .9f), c * .9f, p) }
                if (showMoves) chosen?.let { s -> for (m in legal) if (FoxHounds.from(m) == s) { val p = sp.mid(FoxHounds.to(m)); drawCircle(Color.Black.copy(alpha = .22f), c * .14f, p + Offset(0f, c * .02f)); drawCircle(Color(0xFF3DB26B), c * .13f, p); drawCircle(Color.White.copy(alpha = .35f), c * .045f, p - Offset(c * .04f, c * .05f)) } }
                aim?.let { val p = sp.mid(it); drawRoundRect(Color.White.copy(alpha = .9f), p - Offset(c * .46f, c * .46f), Size(c * .92f, c * .92f), CornerRadius(c * .12f), style = Stroke(c * .06f)) }
                with(set) {
                    val all = listOf(place.fox to true) + place.hounds.map { it to false }
                    for ((s, isFox) in all.sortedBy { sp.mid(it.first).y }) {
                        if ((showing != null && s == showing.to) || (s == chosen && finger != null)) continue
                        val mid = sp.mid(s)
                        if (e < 1f) { val t = ((e - (if (isFox) .25f else mid.x / size.width * .3f)) / .5f).coerceIn(0f, 1f); if (t > 0f) piece(isFox, mid, 1f, t, (1 - t) * (1 - t) * 2.2f) }
                        else if (isFox && end == FoxEnd.FOX && showing == null) piece(true, mid, 1f + .08f * glow.value, 1f, .35f * glow.value * (1 + sin(glow.value * PI.toFloat())))
                        else piece(isFox, mid, if (s == chosen) 1.06f else 1f, 1f, if (s == chosen) .45f * lift.value else 0f)
                    }
                    if (showing != null) { val a = showing.dragged?.let { it - Offset(0f, c * .5f) } ?: sp.mid(showing.from); piece(showing.fox, a + (sp.mid(showing.to) - a) * k, 1f + .06f * liftAt(k), 1f, if (showing.dragged != null) 1 - k else liftAt(k) * (if (showing.fox) 1.1f else .7f)) }
                    finger?.let { f -> chosen?.let { s -> piece(s == place.fox, f - Offset(0f, c * .5f * lift.value), 1f + .2f * lift.value, 1f, lift.value) } }
                }
                hint?.let { m -> drawHintWay(sp.mid(FoxHounds.from(m)), sp.mid(FoxHounds.to(m)), c, pulse()) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            EastGoalBanner(now.moves.size <= 1, if (friends) "The fox slips past, or the hounds trap it." else if (now.fox) "You are the fox: slip past the hounds." else "You are the hounds: trap the fox.")
            DuelRound(ready && end != null && !closed, mode, strength, FoxNames, bottomFox, winner, if (end == FoxEnd.FOX) "The fox got past in ${(now.moves.size + 1) / 2} moves" else "The fox was shut in after ${(now.moves.size + 1) / 2} moves", now.tally) {
                store.playTap(); start(if (mode == BoardMode.LEVELS) FoxHounds.new(level, Random.nextInt(1, 1_000_000)) else FoxHounds.next(now, winner?.let { it == now.fox }, Random.nextInt(1, 1_000_000)))
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.foxCorner(o: Offset, c: Float, cols: Int, rows: Int) {
    val r = Rect(o, Size(c * cols, c * rows)); drawRoundRect(Color.Black.copy(alpha = .16f), r.topLeft + Offset(c * .06f, c * .12f), r.size, CornerRadius(c * .1f))
    for (y in 0 until rows) for (x in 0 until cols) { val q = Rect(o + Offset(x * c, y * c), Size(c, c)); if ((x + y) % 2 == 1) drawWood(q, WoodTone(Color(0xFF8A6844), Color(0xFF6E4F31), Color(0xFF4A321D)), 3 + x + y * 7, strong = .3f) else drawWood(q, WoodTone(Color(0xFFF6EBD3), Color(0xFFEADBBB), Color(0xFFD3BD93)), 40 + x + y * 7, strong = .15f) }
    drawRoundRect(Color(0xFF3A2414).copy(alpha = .5f), r.topLeft, r.size, CornerRadius(c * .06f), style = Stroke(c * .04f))
}

internal val FoxHoundsCover: DrawScope.(TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .9f; val c = u / 4.2f; val o = Offset(size.width / 2 - c * 2f, size.height / 2 - c * 1.5f)
    foxCorner(o, c, 4, 3); val set = FoxPictures.of(c * .40f, this)
    with(set) { piece(false, o + Offset(c * .5f, c * .5f)); piece(false, o + Offset(c * 2.5f, c * .5f)); piece(false, o + Offset(c * 3.5f, c * 1.5f)); piece(true, o + Offset(c * 1.5f, c * 2.5f), 1.15f) }
}

private fun fhEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private class FoxPage(d: DrawScope) { val c = minOf(d.size.width / 6f, d.size.height / 5f); val o = Offset(d.size.width / 2 - c * 2.5f, d.size.height / 2 - c * 2f); fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c) }

internal val FoxHoundsGuide = listOf(
    GuidePage("One fox, four hounds", "Play either side. The fox steps one square diagonally any way. Hounds step diagonally forward only.", 4.2f) { t, _ ->
        val g = FoxPage(this); foxCorner(g.o, g.c, 5, 4); val set = FoxPictures.of(g.c * .38f, this)
        val k = fhEase(t, .6f, 1.2f); val k2 = fhEase(t, 1.8f, 2.4f)
        with(set) { piece(false, g.m(1, 0)); if (k2 <= 0f) piece(false, g.m(3, 0)); piece(true, boardGlide(g.m(2, 3), g.m(3, 2), k), 1f, 1f, liftAt(k) * .8f)
            if (k2 > 0f) { piece(false, boardGlide(g.m(3, 0), g.m(4, 1), k2), 1f, 1f, liftAt(k2) * .6f) } }
    },
    GuidePage("The fox gets past", "The fox wins once no hound is left in front of it. Look for a gap in the line.", 4.4f) { t, _ ->
        val g = FoxPage(this); foxCorner(g.o, g.c, 5, 4); val set = FoxPictures.of(g.c * .38f, this)
        val path = listOf(g.m(2, 3), g.m(3, 2), g.m(4, 1), g.m(3, 0)); val (p, h) = hopAt(path, fhEase(t, .5f, 3f) * 3f)
        with(set) { piece(false, g.m(0, 2)); piece(false, g.m(2, 2)); piece(false, g.m(1, 1)); piece(false, g.m(4, 3)); piece(true, p, 1f, 1f, h * .8f) }
        val a = fhEase(t, 3.1f, 3.6f); if (a > 0f) for (x in 0..4) drawRect(Color(0xFFFFE08A).copy(alpha = .35f * a), g.o + Offset(x * g.c, 0f), Size(g.c, g.c))
    },
    GuidePage("The hounds close in", "The hounds win when the fox cannot move. Keep them in a line and leave no gaps.", 4.4f) { t, _ ->
        val g = FoxPage(this); foxCorner(g.o, g.c, 5, 4); val set = FoxPictures.of(g.c * .38f, this); val k = fhEase(t, .8f, 1.6f)
        with(set) { piece(false, g.m(0, 2)); piece(false, g.m(2, 2)); piece(false, boardGlide(g.m(3, 1), g.m(4, 2), k), 1f, 1f, liftAt(k) * .6f); piece(false, g.m(2, 0)); piece(true, g.m(3, 3)) }
        val a = fhEase(t, 1.8f, 2.4f); if (a > 0f) { val p = g.m(3, 3); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF2F3F).copy(alpha = .5f * a), Color.Transparent), p, g.c * .9f), g.c * .9f, p) }
    },
    GuidePage("Quick and calm", "A game takes a few minutes. Play the computer on either side, or a friend on one phone.", 4f) { t, _ ->
        val r = size.minDimension * .2f; val n = ((t / 4f) * 2).toInt().coerceIn(0, 1)
        drawFoxToken(Offset(size.width * .32f, size.height * (.45f - if (n == 0) .03f else 0f)), r * (if (n == 0) 1.1f else .9f)); drawHoundToken(Offset(size.width * .68f, size.height * (.45f - if (n == 1) .03f else 0f)), r * (if (n == 1) 1.1f else .9f))
    }
)
