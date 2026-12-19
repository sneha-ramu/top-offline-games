package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlin.math.sin
import kotlin.random.Random

private val CheckersRed = Color(0xFFC92F45); private val CheckersCream = Color(0xFFF3DFB8)
private val CheckersNames = "Red" to "White"

/** Ready pictures of the pieces for a few sizes. Colour 0 is red, 1 is white. */
private object CheckersPictures { private val sets = LinkedHashMap<Int, DiscSet>(); fun of(cell: Float, d: Density) = sets.getOrPut(cell.toInt()) { if (sets.size > 4) sets.remove(sets.keys.first()); DiscSet(cell * .40f, d, listOf(CheckersRed, CheckersCream)) } }

private class CheckersSpace(val side: Float, val turned: Boolean) {
    val edge = side * .045f; val cell = (side - edge * 2) / 8
    fun mid(s: Int): Offset { val c = CheckersBoard.col(s); val r = s / 4; return Offset(edge + ((if (turned) 7 - c else c) + .5f) * cell, edge + ((if (turned) r else 7 - r) + .5f) * cell) }
    fun at(p: Offset): Int? = (0..31).minByOrNull { (mid(it) - p).getDistance() }?.takeIf { (mid(it) - p).getDistance() < cell * .72f }
}

/** A move while it is shown: the board before it, the places it goes through and from which step on. */
private class CheckersShow(val before: List<Int>, val path: List<Int>, val taken: List<Int>, val crowned: Boolean, val start: Int, val dragged: Offset?) { val man = before[path[0]] }

@Composable
internal fun CheckersGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { CheckersTable(game, state, store, mode) } }

@Composable
private fun CheckersTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CheckersState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Checkers.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now.moves) { Checkers.board(now.moves) }; val squares = remember(board) { board.sq.toList() }; val legal = remember(board) { board.moves() }; val end = remember(board) { Checkers.ended(now, board) }
    val darkMoves = board.dark; val mine = friends || darkMoves == now.dark; val must = end == null && legal.isNotEmpty() && legal[0].taken.isNotEmpty()
    var turnedByHand by remember(session) { mutableStateOf(false) }; val bottomDark = if (friends) !turnedByHand else now.dark

    /** The squares the chosen piece has been sent through so far; the first is where it stands. */
    var way by remember(session) { mutableStateOf(listOf<Int>()) }
    var finger by remember(session) { mutableStateOf<Offset?>(null) }; var aim by remember(session) { mutableStateOf<Int?>(null) }
    var show by remember(session) { mutableStateOf<CheckersShow?>(null) }; val run = remember(session) { Animatable(0f) }; val crown = remember(session) { Animatable(1f) }; val lift = remember(session) { Animatable(0f) }
    var hint by remember(session) { mutableStateOf<List<Int>?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(end != null) }; val shake = remember(session) { Animatable(0f) }
    val enter = remember(session) { Animatable(if (now.moves.isEmpty()) 0f else 1f) }; LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(900, easing = LinearEasing)) }
    val open = if (way.isEmpty()) emptyList() else legal.filter { m -> m.path.size > way.size && way.indices.all { m.path[it] == way[it] } }

    fun start(next: CheckersState) { now = next; way = emptyList(); hint = null; show = null; ready = false; scope.launch { enter.snapTo(0f); enter.animateTo(1f, tween(900, easing = LinearEasing)) } }

    /** Makes a move: the state first, then the picture, jump by jump. [from] is how far the player already led the piece. */
    fun play(m: CheckersMove, from: Int = 0, dragged: Offset? = null) {
        val path = m.path.toList(); val next0 = Checkers.play(now, path); val after = Checkers.board(next0.moves); val over = Checkers.ended(next0, after); var next = next0
        if (over != null && mode != BoardMode.LEVELS) {
            val won = if (over == CheckersEnd.WON) darkMoves == now.dark else null
            next = next.copy(tally = when (won) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && won == true) store.updateVaultBestScore(game, Checkers.score(next, after.sq.count { it != 0 }, next.strength))
        }
        val crowned = squares[path[0]].let { it == 1 || it == 3 } && after.sq[path.last()].let { it == 2 || it == 4 }
        show = CheckersShow(squares, path, m.taken.toList(), crowned, from, dragged); now = next; way = emptyList(); hint = null; finger = null; aim = null
        scope.launch {
            run.snapTo(from.toFloat()); crown.snapTo(0f); if (dragged == null) store.playClip("board_lift.wav", 0, .5f)
            for (i in from until path.size - 1) {
                val near = i == from && dragged != null; val jump = m.taken.isNotEmpty()
                run.animateTo(i + 1f, tween(if (near) 90 else if (jump) 290 else 210, easing = if (jump) LinearEasing else FastOutSlowInEasing))
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip(if (jump) "board_take.wav" else "board_place_${1 + now.moves.size % 3}.wav", i)
                if (jump && !near && i < path.size - 2) delay(50)
            }
            if (crowned) { store.playClip("board_crown.wav"); crown.animateTo(1f, spring(dampingRatio = .55f, stiffness = 260f)) }
            show = null
            if (over == CheckersEnd.WON) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    /** Leads the chosen piece to [to]. One way left: it goes all the way. Several: it waits there for the next choice. */
    fun lead(to: Int, dragged: Offset? = null): Boolean {
        val fit = open.filter { m -> (way.size until m.path.size).any { m.path[it] == to } }; if (fit.isEmpty()) return false
        val m = fit.firstOrNull { it.path.last() == to } ?: fit[0]; val i = (way.size until m.path.size).first { m.path[it] == to }
        if (fit.size == 1 || m.path.last() == to) play(m, if (dragged != null) i - 1 else way.size - 1, dragged)
        else { way = m.path.take(i + 1); finger = null; aim = null; store.playClip("board_take.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        return true
    }

    ComputerTurn(now.moves, !mine && end == null && !closed, { thinking = it }, { show != null || enter.value < 1f }, think = { stop -> val place = now; Checkers.think(place, if (endless) place.strength else place.level, stop) }) { p -> legal.firstOrNull { it.path.toList() == p }?.let { play(it) } }
    LaunchedEffect(end) {
        if (end == null) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (show != null) delay(30); delay(800)
        if (mode != BoardMode.LEVELS || end != CheckersEnd.WON) { ready = true; return@LaunchedEffect }
        closed = true; val left = squares.count { it != 0 }
        if (mine) store.recordVaultLoss(game, "No move left", "The computer wins this one. Try again, you can undo a move.") else store.recordVaultWin(game, Checkers.score(now, left), "You win!", Checkers.stars(now))
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Checkers.hint(place) { !isActive } }; if (now == place) { hint = m; way = emptyList(); now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && end == null && !thinking && show == null); val places by rememberUpdatedState(legal); val men by rememberUpdatedState(squares); val leads by rememberUpdatedState(open); val redNow by rememberUpdatedState(darkMoves); val go by rememberUpdatedState({ to: Int, at: Offset? -> lead(to, at) })
    val strength = if (endless) now.strength else level; val winner: Boolean? = if (end == CheckersEnd.WON) !darkMoves else null

    DuelTable(game, state, store, mode, strength, CheckersNames, bottomDark, if (end == null) darkMoves else null,
        line = { first -> duelLine(if (winner != null) (if (winner == first) "Wins!" else "No move left") else if (end != null) "A draw" else if (must && first == darkMoves && mine) "You must jump"
            else if (free && first == darkMoves && !looking && hint == null && way.isNotEmpty()) "Pick a square"
            else if (free && first == darkMoves && !looking && hint == null && now.moves.isEmpty()) "Tap or drag"
            else null, mode, first == bottomDark, first == darkMoves, looking, if (now.moves.size < 2 && !friends) "You play ${if (now.dark) "red" else "white"}" else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = Checkers.canUndo(now) && !thinking && !closed && show == null && (end == null || !ready), onUndo = { now = Checkers.undo(now); way = emptyList(); hint = null; store.playClip("board_slide.wav") },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = { turnedByHand = !turnedByHand; store.playClip("board_slide.wav") },
        onAgain = { red -> start(Checkers.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(dark = red, tally = now.tally, strength = now.strength)) },
        right = { first -> CheckersTaken(12 - squares.count { if (first) it >= 3 else it in 1..2 }, if (first) 1 else 0) }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val space = remember(side, bottomDark) { CheckersSpace(side.toFloat(), !bottomDark) }
            val wood = remember(side) { boardPicture(side, side, density) { drawCheckersBoard(space) } }; val set = remember(side) { CheckersPictures.of(space.cell, density) }; val pulse = rememberPulse(hint != null)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Checkers board. ${if (darkMoves) "Red" else "White"} to move${if (must) ", a jump must be taken" else ""}. Red has ${squares.count { it in 1..2 }} pieces, white ${squares.count { it >= 3 }}." }
                .pointerInput(session, space) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture
                        val s = space.at(down.position) ?: return@awaitEachGesture; down.consume()
                        val was = way; val held = was.lastOrNull() == s
                        if (!held) {
                            if (was.isNotEmpty() && go(s, null)) return@awaitEachGesture
                            if (was.size > 1) return@awaitEachGesture
                            if (places.none { it.path[0] == s }) {
                                way = emptyList(); val own = men[s] != 0 && (men[s] <= 2) == redNow
                                // Your own piece that may not move now: the ones that can give a little nod.
                                if (own) { store.playClip("board_slide.wav", 0, .4f); scope.launch { shake.snapTo(0f); shake.animateTo(1f, tween(520, easing = LinearEasing)); shake.snapTo(0f) } }
                                return@awaitEachGesture
                            }
                            way = listOf(s); hint = null; store.playClip("board_lift.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) }
                        }
                        var moved = false
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                            if (!moved && (ch.position - down.position).getDistance() > 7.dp.toPx()) moved = true
                            if (moved) {
                                finger = ch.position; val fit = leads.flatMap { m -> m.path.drop(way.size) }.distinct(); val near = fit.minByOrNull { (space.mid(it) - ch.position).getDistance() }?.takeIf { (space.mid(it) - ch.position).getDistance() < space.cell * .85f }
                                if (near != aim) { aim = near; if (near != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            }
                            if (ch.changedToUp() || !ch.pressed) break
                        }
                        val to = aim; val at = finger; finger = null; aim = null
                        if (moved) { if (to != null && at != null) go(to, at) else store.playClip("board_place_1.wav", 0, .5f) } else if (held && was.size == 1) way = emptyList()
                    }
                }) {
                val c = space.cell; val showing = show; val e = enter.value
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), space.edge * .6f, space.edge * .9f); drawImage(wood)
                fun square(s: Int, col: Color) = drawRect(col, space.mid(s) - Offset(c / 2, c / 2), Size(c, c))
                now.moves.lastOrNull()?.let { p -> for (s in p) square(s, Color(0xFFFFD23F).copy(alpha = if (s == p.last()) .66f else .40f)) }
                // Pieces that can move stand on a soft light when a jump has to be taken.
                if (free && way.isEmpty() && (must || shake.value > 0f)) for (s in legal.map { it.path[0] }.distinct()) drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFFFE27A), .62f to Color(0xFFFFD23F).copy(alpha = .85f), 1f to Color.Transparent, center = space.mid(s), radius = c * .62f), c * .62f, space.mid(s))
                if (way.isNotEmpty()) { square(way.last(), Color(0xFF6FD08C).copy(alpha = .60f))
                    for (m in open) for (i in way.size until m.path.size) { val p = space.mid(m.path[i]); val last = i == m.path.size - 1; if (last) { drawCircle(Color.Black.copy(alpha = .30f), c * .155f, p + Offset(0f, c * .02f)); drawCircle(Color(0xFF4CC47C), c * .145f, p); drawCircle(Color.White.copy(alpha = .4f), c * .05f, p - Offset(c * .04f, c * .05f)) } else drawCircle(Color(0xFF4CC47C).copy(alpha = .8f), c * .08f, p) } }
                aim?.let { drawRect(Color.White.copy(alpha = .9f), space.mid(it) - Offset(c * .46f, c * .46f), Size(c * .92f, c * .92f), style = Stroke(c * .05f)) }
                val gone = if (way.size > 1) open.firstOrNull()?.taken?.take(way.size - 1) ?: emptyList() else emptyList()
                with(set) {
                    val here = showing?.before ?: squares; val k = run.value
                    for (s in (0..31).sortedBy { space.mid(it).y }) {
                        val p = here[s]; if (p == 0 || (showing != null && s == showing.path[0]) || (way.isNotEmpty() && s == way[0])) continue
                        val mid = space.mid(s); val hit = showing?.taken?.indexOf(s) ?: -1; val color = if (p <= 2) 0 else 1; val king = p == 2 || p == 4
                        when {
                            e < 1f -> { val late = (1f - mid.y / size.height).let { if (p <= 2 == bottomDark) it else 1f - it } * .5f + mid.x / size.width * .18f; val t = ((e - late) / .32f).coerceIn(0f, 1f); if (t > 0f) disc(color, king, mid, 1f, t, (1 - t) * (1 - t) * 2.4f) }
                            hit >= 0 -> { val t = ((k - hit - .45f) / .5f).coerceIn(0f, 1f); disc(color, king, mid, 1f - .45f * t, 1f - t, t * .8f) }
                            s in gone -> disc(color, king, mid, 1f, .28f)
                            else -> { val nod = if (shake.value > 0f && legal.any { it.path[0] == s }) kotlin.math.abs(sin(shake.value * 9.42f)) * (1 - shake.value) * .8f else 0f; disc(color, king, mid, 1f, 1f, nod) }
                        }
                    }
                    if (showing != null) {
                        val pts = showing.path.mapIndexed { i, s -> if (i == showing.start && showing.dragged != null) showing.dragged - Offset(0f, c * .35f) else space.mid(s) }; val (at, h) = hopAt(pts, k); val color = if (showing.man <= 2) 0 else 1; val king = showing.man == 2 || showing.man == 4
                        disc(color, king, at, 1f + .08f * h, 1f, if (showing.taken.isNotEmpty()) h * 1.25f else h * .5f)
                        if (showing.crowned && k >= showing.path.size - 1f) { val t = crown.value; drawCrown(at + Offset(0f, -c * .9f * (1 - t)), c * .23f * (1f + .8f * (1 - t).coerceAtLeast(0f))) }
                    } else if (way.isNotEmpty()) { val p = here[way[0]]; val f = finger; disc(if (p <= 2) 0 else 1, p == 2 || p == 4, if (f != null) f - Offset(0f, c * .35f) else space.mid(way.last()), 1f + .10f * lift.value, 1f, if (f != null) 1.1f else .42f * lift.value) }
                }
                hint?.let { p -> for (i in 0 until p.size - 1) drawHintWay(space.mid(p[i]), space.mid(p[i + 1]), c, pulse()) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            DuelRound(ready && end != null && !closed, mode, strength, CheckersNames, bottomDark, winner, when (end) { CheckersEnd.REPETITION -> "The same position came up three times"; CheckersEnd.QUIET -> "Forty moves each without a capture"; else -> "Won in ${(now.moves.size + 1) / 2} moves" }, now.tally) { store.playTap(); start(if (mode == BoardMode.LEVELS) Checkers.new(level, Random.nextInt(1, 1_000_000)) else Checkers.next(now, winner?.let { it == now.dark }, Random.nextInt(1, 1_000_000))) }
        }
    }
}

/** The pieces a side has taken, as a small pile. */
@Composable
private fun CheckersTaken(n: Int, color: Int) {
    if (n <= 0) return
    val density = LocalDensity.current; val set = remember(density) { CheckersPictures.of(with(density) { 26.dp.toPx() }, density) }
    val step = if (n > 1) minOf(7f, 42f / (n - 1)) else 0f // a long pile lies closer together, so the words beside it keep their room
    Canvas(Modifier.size((22 + (n - 1) * step).dp, 30.dp).semantics { contentDescription = "$n taken" }) { with(set) { for (i in 0 until n) disc(color, false, Offset((11 + i * step).dp.toPx(), size.height * .46f)) } }
}

private fun DrawScope.drawCheckersBoard(sp: CheckersSpace) {
    val c = sp.cell; val tiles = listOf(Woods.Maple, Woods.Walnut).map { tone -> List(6) { i -> boardPicture(c.toInt() + 2, c.toInt() + 2, this) { drawWood(Rect(0f, 0f, size.width, size.height), tone, i * 7 + 3, true) } } }
    drawRect(Color(0xFF2A130A), Offset(sp.edge / 2, sp.edge / 2), Size(size.width - sp.edge, size.height - sp.edge))
    for (r in 0..7) for (x in 0..7) { val m = Offset(sp.edge + (x + .5f) * c, sp.edge + (r + .5f) * c); val v = (r * 5 + x * 7 + r * x) % 6; putPicture(tiles[(r + x) % 2][v], m, c + 1f); drawRect(Color.Black.copy(alpha = (v % 3) * .02f), m - Offset(c / 2, c / 2), Size(c, c)) }
    for (i in 0..8) { val x = sp.edge + i * c; drawLine(Color(0xFF1C0C06).copy(alpha = .45f), Offset(x, sp.edge), Offset(x, size.height - sp.edge), c * .014f); drawLine(Color(0xFF1C0C06).copy(alpha = .45f), Offset(sp.edge, x), Offset(size.width - sp.edge, x), c * .014f) }
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .12f), Color.Transparent, Color.Black.copy(alpha = .14f)), Offset.Zero, Offset(size.width, size.height)), Offset(sp.edge, sp.edge), Size(size.width - sp.edge * 2, size.height - sp.edge * 2))
    drawWoodFrame(Rect(0f, 0f, size.width, size.height), sp.edge, Woods.Mahogany)
}

// ==================== COVER AND GUIDE ====================

internal val CheckersCover: DrawScope.(TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .86f; val c = u / 2.3f; val o = Offset(size.width / 2 - c, size.height / 2 - c * .95f)
    drawSmallBoard(o, c, 2, 2, Color(0xFFF3D8A8), Color(0xFF7B4B2C)); val set = CheckersPictures.of(c * 1.06f, this)
    with(set) { disc(1, false, o + Offset(c * .5f, c * 1.46f)); disc(0, false, o + Offset(c * 1.5f, c * .62f)); disc(0, true, o + Offset(c * 1.5f, c * .40f)) }
}

private fun ramp(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private class CheckersPage(d: DrawScope) { val c = minOf(d.size.width / 5.6f, d.size.height / 4.7f); val o = Offset(d.size.width / 2 - c * 2.5f, d.size.height / 2 - c * 2f); fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c) }
private fun DrawScope.checkersPage(draw: DrawScope.(CheckersPage, DiscSet) -> Unit) { val g = CheckersPage(this); drawSmallBoard(g.o, g.c, 5, 4, Color(0xFFF3D8A8), Color(0xFF7B4B2C)); draw(g, CheckersPictures.of(g.c, this)) }

internal val CheckersGuide = listOf(
    GuidePage("Step to the corner", "Pieces move one step forward, from corner to corner, on the dark squares. Tap or drag.", 3.4f) { t, _ ->
        checkersPage { g, set -> val k = ramp(t, 1.2f, 1.7f); val a = g.m(1, 2); val b = g.m(2, 1); val on = ramp(t, .4f, .6f) * (1 - ramp(t, 1.6f, 1.7f))
            if (on > 0f) { drawRect(Color(0xFF6FD08C), a - Offset(g.c / 2, g.c / 2), Size(g.c, g.c), alpha = .6f * on); for (p in listOf(g.m(0, 1), b)) drawCircle(Color(0xFF4CC47C), g.c * .145f, p, alpha = on) }
            with(set) { disc(1, false, g.m(4, 1)); disc(1, false, g.m(3, 0)); disc(0, false, g.m(3, 2)); disc(0, false, g.m(0, 3)); disc(0, false, boardGlide(a, b, k), 1f, 1f, liftAt(k) * .5f) }
            drawFinger(boardGlide(a, b, k) + Offset(g.c * .05f, g.c * .25f), g.c * .95f, 1f - ramp(t, 2.3f, 2.7f), pressed = t in .4f..1.8f) }
    },
    GuidePage("Jump to take", "Jump over a piece to take it, and go on as long as you can. If a jump is there, you must take it.", 4f) { t, _ ->
        checkersPage { g, set -> val path = listOf(g.m(0, 3), g.m(2, 1), g.m(4, 3)); val k = ramp(t, .9f, 1.4f) + ramp(t, 1.55f, 2.05f); val (p, h) = hopAt(path, k)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFFFE27A), .62f to Color(0xFFFFD23F).copy(alpha = .85f), 1f to Color.Transparent, center = path[0], radius = g.c * .62f), g.c * .62f, path[0], alpha = 1f - ramp(t, .8f, 1f))
            with(set) { for ((i, q) in listOf(g.m(1, 2), g.m(3, 2)).withIndex()) { val x = ((k - i - .45f) / .5f).coerceIn(0f, 1f); disc(1, false, q, 1f - .45f * x, 1f - x, x * .8f) }; disc(1, false, g.m(1, 0)); disc(0, false, p, 1f + .08f * h, 1f, h * 1.25f) } }
    },
    GuidePage("Reach the far side", "There a piece becomes a king. Kings move and jump forward and back.", 4f) { t, _ ->
        checkersPage { g, set -> val k = ramp(t, .6f, 1.1f); val cr = ramp(t, 1.15f, 1.5f); val b = ramp(t, 2.2f, 2.7f); val top = g.m(3, 0).let { if (b > 0f) boardGlide(it, g.m(4, 1), b) else boardGlide(g.m(2, 1), it, k) }
            with(set) { disc(1, false, g.m(0, 1)); disc(0, false, g.m(2, 3)); disc(0, cr >= 1f, top, 1f, 1f, (liftAt(k) + liftAt(b)) * .5f) }
            if (cr > 0f && cr < 1f) drawCrown(top - Offset(0f, g.c * .9f * (1 - cr)), g.c * .232f * (1 + .8f * (1 - cr))) }
    },
    GuidePage("Win the board", "Take every piece, or leave the other side without a move. The computer gets better with every level.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * (if (on) .72f else .50f), if (on) Mood.HAPPY else Mood.CALM) }
        val set = CheckersPictures.of(size.minDimension * .20f, this); with(set) { for (i in 0..4) for (j in 0..i) disc(if (i == n) 0 else 1, i == n && j == i, Offset(size.width * (.14f + .18f * i), size.height * (.84f - j * .052f)), 1f, 1f) }
    }
)
