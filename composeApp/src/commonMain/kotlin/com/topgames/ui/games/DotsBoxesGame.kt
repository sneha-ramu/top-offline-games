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
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val DotsBoxesNames = "Blue" to "Coral"
private val DotsBoxesInk = listOf(Color(0xFF2F6FE0), Color(0xFFEF5A4C))

/** The page: dots 6 by 6, with room round them. */
private class DotsBoxesSpace(val side: Float) {
    val pad = side * .09f; val gap = (side - pad * 2) / DotsBoxes.C
    fun dot(r: Int, c: Int) = Offset(pad + c * gap, pad + r * gap)
    fun ends(l: Int): Pair<Offset, Offset> = if (l < DotsBoxes.H) { val r = l / DotsBoxes.C; val c = l % DotsBoxes.C; dot(r, c) to dot(r, c + 1) } else { val k = l - DotsBoxes.H; val r = k / (DotsBoxes.C + 1); val c = k % (DotsBoxes.C + 1); dot(r, c) to dot(r + 1, c) }
    fun box(b: Int) = Rect(dot(b / DotsBoxes.C, b % DotsBoxes.C), Size(gap, gap))
    /** The line nearest a touch, if it is close enough. */
    fun near(o: Offset, taken: BooleanArray): Int? {
        var best: Int? = null; var d = Float.MAX_VALUE
        for (l in 0 until DotsBoxes.L) { if (taken[l]) continue; val (a, b) = ends(l); val m = (a + b) / 2f; val dd = if (l < DotsBoxes.H) abs(o.y - m.y) + abs(o.x - m.x) * .55f else abs(o.x - m.x) + abs(o.y - m.y) * .55f; if (dd < d) { d = dd; best = l } }
        return if (d < gap * .55f) best else null
    }
}

/** A hand-drawn marker line: a little wobble, a darker core and soft edges. */
private fun DrawScope.drawDotsBoxesStroke(a: Offset, b: Offset, col: Color, w: Float, k: Float = 1f, seed: Int = 0, alpha: Float = 1f) {
    if (k <= 0f) return
    val e = a + (b - a) * k.coerceIn(0f, 1f); val rng = Random(seed); val n = (b - a).let { Offset(-it.y, it.x) / (it.getDistance().coerceAtLeast(1f)) }
    val mid = (a + e) / 2f + n * (rng.nextFloat() - .5f) * w * .8f
    val p = Path().apply { moveTo(a.x, a.y); quadraticTo(mid.x, mid.y, e.x, e.y) }
    drawPath(p, col.copy(alpha = .28f * alpha), style = Stroke(w * 1.6f, cap = StrokeCap.Round))
    drawPath(p, col.copy(alpha = alpha), style = Stroke(w, cap = StrokeCap.Round))
    drawPath(p, lerp(col, Color.White, .45f).copy(alpha = .5f * alpha), style = Stroke(w * .28f, cap = StrokeCap.Round))
}

@Composable
internal fun DotsBoxesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { DotsBoxesTable(game, state, store, mode) } }

@Composable
private fun DotsBoxesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DotsBoxesState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: DotsBoxes.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now) { DotsBoxes.board(now) }; val over = board.over()
    val bottomMoves = board.turn == 0; val mine = friends || bottomMoves
    val winner: Boolean? = if (!over) null else if (board.score[0] > board.score[1]) true else if (board.score[1] > board.score[0]) false else null
    val movers = remember(now.moves) { DotsBoxes.movers(now) }
    val lastLine = now.moves.lastOrNull(); val again = !over && now.moves.isNotEmpty() && movers.last() == board.turn

    val draw = remember(session) { Animatable(1f) }; val fill = remember(session) { Animatable(1f) }; var filling by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var busy by remember(session) { mutableStateOf(false) }
    var press by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<DotsBoxesSpace?>(null) }
    fun start(next: DotsBoxesState) { if (now.moves.isNotEmpty()) store.playClip("eraser_swish.wav", 0, .6f); now = next; hint = null; press = null; ready = false }

    fun play(l: Int) {
        if (board.lines[l]) return
        val who = board.turn; val before = (0 until DotsBoxes.B).filter { board.owner[it] >= 0 }.toSet()
        var next = DotsBoxes.play(now, l); val after = DotsBoxes.board(next); val made = (0 until DotsBoxes.B).filter { after.owner[it] >= 0 && it !in before }
        if (after.over() && mode != BoardMode.LEVELS) {
            val won = if (after.score[0] > after.score[1]) true else if (after.score[1] > after.score[0]) false else null
            next = next.copy(tally = when (won) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && won == true) store.updateVaultBestScore(game, DotsBoxes.score(next, next.strength))
        }
        now = next; hint = null; press = null; busy = true; filling = made
        scope.launch {
            try {
                store.playClip("paper_pencil_tap.wav", Random.nextInt(-2, 3), .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                draw.snapTo(0f); draw.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
                if (made.isNotEmpty()) { fill.snapTo(0f); store.playClip("duel_claim.wav", if (who == 0) 0 else -2, .75f); if (made.size > 1) store.playClip("marimba_win_note.wav", 4, .4f)
                    spaceNow?.let { sp -> for (bx in made) sparks.burst(sp.box(bx).center, DotsBoxesInk[who], sp.gap * .5f, 10) }
                    fill.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
            } finally { filling = emptyList(); busy = false }
        }
    }
    ComputerTurn(now.moves, !mine && !over && !closed, { thinking = it }, { busy }, if (again) 380 else 560, think = { stop -> val place = now; DotsBoxes.think(place, if (endless) place.strength else place.level, stop) }) { l -> if (!board.lines[l]) play(l) }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        delay(100); while (busy) delay(30)
        if (winner != null) { if (friends || winner == true) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f) }
        delay(1300)
        if (mode != BoardMode.LEVELS || winner == null) { ready = true; return@LaunchedEffect }
        closed = true
        if (winner == true) store.recordVaultWin(game, DotsBoxes.score(now), "You won ${board.score[0]} boxes to ${board.score[1]}", DotsBoxes.stars(now)) else store.recordVaultLoss(game, "The computer won ${board.score[1]} boxes to ${board.score[0]}", "Avoid drawing the third side of a box, and give away the shortest chain first.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { DotsBoxes.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && !over && !thinking && !busy); val go by rememberUpdatedState({ l: Int -> play(l) }); val taken by rememberUpdatedState(board.lines)
    val strength = if (endless) now.strength else level
    DuelTable(game, state, store, mode, strength, DotsBoxesNames, true, if (over) null else bottomMoves,
        line = { first -> val side = if (first) 0 else 1
            duelLine(when { over -> if (winner == null) "A draw" else if (winner == first) "Wins ${board.score[side]} to ${board.score[1 - side]}" else "Good game"; again && board.turn == side -> if (!friends && side == 1) "Another turn" else "Box! Go again"
                free && board.turn == side && !looking && hint == null && now.moves.isEmpty() -> "Join two dots"
                else -> null }, mode, first, first == bottomMoves, looking,
                if (now.moves.isEmpty() && !friends) (if (now.youFirst) "You start" else "The computer starts") else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = DotsBoxes.canUndo(now) && !thinking && !closed && !busy && (!over || !ready), onUndo = { now = DotsBoxes.undo(now); hint = null; store.playClip("eraser_swish.wav", 3, .45f) },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = null, pickSide = false,
        askLine = "The page will be wiped clean.", answers = if (friends) listOf("New game" to true) else listOf("You start" to true, "Computer starts" to false),
        onAgain = { first -> start(DotsBoxes.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(youFirst = first, tally = now.tally, strength = now.strength)) },
        swatch = { first -> { drawCircle(Color.White, size.width / 2); drawRoundRect(DotsBoxesInk[if (first) 0 else 1], Offset(size.width * .2f, size.height * .2f), Size(size.width * .6f, size.height * .6f), CornerRadius(size.width * .12f)) } },
        right = { first -> androidx.compose.material3.Text("${board.score[if (first) 0 else 1]}", fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, color = DotsBoxesInk[if (first) 0 else 1], modifier = Modifier.padding(horizontal = 6.dp)) }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val sp = remember(side) { DotsBoxesSpace(side.toFloat()) }; SideEffect { spaceNow = sp }
            val paper = remember(side) { boardPicture(side, side, density) { drawDotsBoxesPaper(sp) } }
            val pulse = rememberPulse(hint != null || free)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Dots and Boxes page. Blue ${board.score[0]}, Coral ${board.score[1]}. ${DotsBoxes.L - board.count} lines left. ${if (over) "Game over" else if (bottomMoves) "Blue to draw" else "Coral to draw"}." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; down.consume()
                        press = sp.near(down.position, taken); if (press != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val n = sp.near(ch.position, taken); if (n != press) { press = n; if (n != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (ch.changedToUp() || !ch.pressed) break }
                        val l = press; press = null; if (l != null && free) go(l)
                    }
                }) {
                drawImage(paper); val g = sp.gap; val q = pulse()
                // Won boxes, washed in their colour with the owner's mark.
                for (bx in 0 until DotsBoxes.B) { val o = board.owner[bx]; if (o < 0) continue; val k = if (bx in filling) fill.value else 1f; val r = sp.box(bx).deflate(g * (.08f + .3f * (1 - k)))
                    drawRoundRect(DotsBoxesInk[o].copy(alpha = .30f * k), r.topLeft, r.size, CornerRadius(g * .12f))
                    val c = r.center; val s = g * .2f * k
                    if (o == 0) drawRoundRect(DotsBoxesInk[0].copy(alpha = .75f * k), c - Offset(s, s), Size(s * 2, s * 2), CornerRadius(s * .35f)) else drawCircle(DotsBoxesInk[1].copy(alpha = .75f * k), s * 1.1f, c) }
                // Boxes with three sides: a soft warning.
                if (free) for (bx in 0 until DotsBoxes.B) if (board.owner[bx] < 0 && board.sides[bx] == 3) { val r = sp.box(bx).deflate(g * .12f); drawRoundRect(Color(0xFFFFC93C).copy(alpha = .16f + .12f * q), r.topLeft, r.size, CornerRadius(g * .12f)) }
                for (l in 0 until DotsBoxes.L) { if (!board.lines[l]) continue; val (a, b) = sp.ends(l); val i = now.moves.indexOf(l); val who = movers[i]; drawDotsBoxesStroke(a, b, DotsBoxesInk[who], g * .085f, if (l == lastLine) draw.value else 1f, l) }
                press?.let { l -> val (a, b) = sp.ends(l); drawDotsBoxesStroke(a, b, DotsBoxesInk[board.turn], g * .085f, 1f, l, .45f) }
                hint?.let { l -> val (a, b) = sp.ends(l); drawLine(Color(0xFF5A3200).copy(alpha = .4f), a, b, g * (.22f + .04f * q), StrokeCap.Round); drawLine(Color(0xFFFFC93C), a, b, g * (.14f + .04f * q), StrokeCap.Round) }
                // The dots, like little pressed-in ink spots.
                for (r in 0..DotsBoxes.R) for (c in 0..DotsBoxes.C) { val d = sp.dot(r, c); drawCircle(Color(0xFF1E2333), g * .085f, d); drawCircle(Color.White.copy(alpha = .5f), g * .03f, d - Offset(g * .025f, g * .025f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            DuelRound(ready && over && !closed, mode, strength, DotsBoxesNames, true, winner, "Boxes: ${board.score[0]} to ${board.score[1]}", now.tally) { store.playTap(); start(if (mode == BoardMode.LEVELS) DotsBoxes.new(level, Random.nextInt(1, 1_000_000)) else DotsBoxes.next(now, winner, Random.nextInt(1, 1_000_000))) }
        }
    }
}

/** A sheet of squared paper on a clipboard: faint blue squares, a red margin line, a shadow under it. */
private fun DrawScope.drawDotsBoxesPaper(sp: DotsBoxesSpace) {
    // The sheet sits a little inside the canvas so its shadow is not cut off.
    val full = size.width; val inset = full * .018f; val w = full - inset * 2; val r = CornerRadius(w * .03f)
    translate(inset, inset * .6f) {
    drawBoardShadow(Rect(0f, 0f, w, w), w * .03f, w * .02f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFDF7), Color(0xFFF6F1E4)), Offset.Zero, Offset(w, w)), Offset.Zero, Size(w, w), r)
    val step = sp.gap / 4; var x = sp.pad % step; while (x < w) { drawLine(Color(0xFF8FB3E6).copy(alpha = .28f), Offset(x, 0f), Offset(x, w), 1.2f); x += step }
    var y = sp.pad % step; while (y < w) { drawLine(Color(0xFF8FB3E6).copy(alpha = .28f), Offset(0f, y), Offset(w, y), 1.2f); y += step }
    drawLine(Color(0xFFE86A6A).copy(alpha = .45f), Offset(sp.pad * .45f, 0f), Offset(sp.pad * .45f, w), 2.4f)
    drawRoundRect(Color(0xFFC9B99A).copy(alpha = .6f), Offset.Zero, Size(w, w), r, style = Stroke(w * .004f))
    val rng = Random(7); repeat(240) { drawCircle(Color(0xFF8A7A5A).copy(alpha = .04f), w * (.002f + rng.nextFloat() * .004f), Offset(rng.nextFloat() * w, rng.nextFloat() * w)) }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.dotsBoxesPiece(n: Int, lines: List<Pair<Pair<Int, Int>, Pair<Int, Int>>>, owners: Map<Pair<Int, Int>, Int>, extra: DrawScope.(Float, (Int, Int) -> Offset) -> Unit = { _, _ -> }) {
    val side = min(size.width, size.height) * .74f; val o = Offset((size.width - side) / 2, (size.height - side) / 2); val g = side / n
    drawRoundRect(Color(0xFFFFFDF7), o - Offset(g * .3f, g * .3f), Size(side + g * .6f, side + g * .6f), CornerRadius(g * .2f))
    fun d(r: Int, c: Int) = o + Offset(c * g, r * g)
    for ((rc, who) in owners) { val (r, c) = rc; drawRoundRect(DotsBoxesInk[who].copy(alpha = .3f), d(r, c) + Offset(g * .08f, g * .08f), Size(g * .84f, g * .84f), CornerRadius(g * .1f)) }
    for ((i, ln) in lines.withIndex()) drawDotsBoxesStroke(d(ln.first.first, ln.first.second), d(ln.second.first, ln.second.second), DotsBoxesInk[i % 2], g * .09f, 1f, i)
    extra(g, ::d)
    for (r in 0..n) for (c in 0..n) drawCircle(Color(0xFF1E2333), g * .09f, d(r, c))
}

internal val DotsBoxesCover: DrawScope.(TextMeasurer) -> Unit = {
    dotsBoxesPiece(3, listOf((0 to 0) to (0 to 1), (0 to 0) to (1 to 0), (1 to 0) to (1 to 1), (0 to 1) to (1 to 1), (1 to 1) to (1 to 2), (0 to 2) to (0 to 3), (2 to 0) to (2 to 1), (1 to 2) to (2 to 2), (2 to 2) to (3 to 2), (3 to 0) to (3 to 1)), mapOf((0 to 0) to 0, (1 to 1) to 1))
}
private fun dotsBoxesSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

internal val DotsBoxesGuide = listOf(
    GuidePage("Draw a line", "Touch between two dots that sit side by side to join them.", 3.4f) { t, _ ->
        dotsBoxesPiece(3, listOf((0 to 0) to (0 to 1), (1 to 1) to (1 to 2)), emptyMap()) { g, d -> val k = dotsBoxesSwell(t, 1.0f, 1.4f); drawDotsBoxesStroke(d(2, 1), d(2, 2), DotsBoxesInk[0], g * .09f, k, 5)
            drawFinger((d(2, 1) + d(2, 2)) / 2f + Offset(0f, g * .1f), g * .8f, 1f - dotsBoxesSwell(t, 1.8f, 2.2f), pressed = t in .6f..1.5f) }
    },
    GuidePage("Close a box", "Draw the fourth side of a box to win it, then draw again.", 3.4f) { t, _ ->
        val k = dotsBoxesSwell(t, .9f, 1.3f)
        dotsBoxesPiece(3, listOf((1 to 1) to (1 to 2), (1 to 1) to (2 to 1), (2 to 1) to (2 to 2)), if (k >= 1f) mapOf((1 to 1) to 0) else emptyMap()) { g, d -> drawDotsBoxesStroke(d(1, 2), d(2, 2), DotsBoxesInk[0], g * .09f, k, 9) }
    },
    GuidePage("Mind the third side", "A third side lets your rival close the box. Late in the game, give away the shortest chain.", 3.8f) { t, _ ->
        val p = .5f + .5f * sin(t * 6f)
        // The top left box has two sides; drawing the third (flashing) would hand it to the other player.
        dotsBoxesPiece(3, listOf((0 to 0) to (0 to 1), (0 to 0) to (1 to 0), (0 to 1) to (0 to 2), (1 to 1) to (1 to 2)), emptyMap()) { g, d ->
            drawLine(Color(0xFFE5484D).copy(alpha = .35f + .5f * p), d(1, 0), d(1, 1), g * .12f, StrokeCap.Round)
            val m = (d(0, 0) + d(1, 1)) / 2f; val k = g * .14f; drawLine(Color(0xFFE5484D).copy(alpha = .35f + .5f * p), m - Offset(k, k), m + Offset(k, k), g * .05f, StrokeCap.Round); drawLine(Color(0xFFE5484D).copy(alpha = .35f + .5f * p), m + Offset(-k, k), m + Offset(k, -k), g * .05f, StrokeCap.Round) }
    },
    GuidePage("Grow with the computer", "Every level it plays the chains a little better. Undo and hints are always there, or play a friend.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        for (i in 0..4) { val c = Offset(size.width * (.14f + .18f * i), size.height * .74f); val s = size.minDimension * .05f; drawRoundRect(DotsBoxesInk[i % 2].copy(alpha = if (i <= n) .7f else .2f), c - Offset(s, s), Size(s * 2, s * 2), CornerRadius(s * .3f)) }
    }
)
