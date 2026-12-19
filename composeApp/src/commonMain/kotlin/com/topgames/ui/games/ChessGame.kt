package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.TimeSource

/** Where everything lies on the square board picture. */
private class ChessSpace(val side: Float, val turned: Boolean) {
    val edge = side * .058f; val cell = (side - edge * 2) / 8
    fun mid(s: Int): Offset { val f = if (turned) 7 - s % 8 else s % 8; val r = if (turned) s / 8 else 7 - s / 8; return Offset(edge + (f + .5f) * cell, edge + (r + .5f) * cell) }
    fun at(p: Offset): Int? { val x = ((p.x - edge) / cell).toInt(); val y = ((p.y - edge) / cell).toInt(); if (p.x < edge || p.y < edge || x > 7 || y > 7) return null; return if (turned) y * 8 + 7 - x else (7 - y) * 8 + x }
}

/** A move while it is being shown. */
private class ChessShow(val from: Int, val to: Int, val man: Int, val taken: Int, val takenAt: Int, val rook: Pair<Int, Int>?, val dragged: Offset?)

/** Chess men drawn for a few sizes, kept so that covers and guide pages cost nothing. */
internal object ChessPictures {
    private val sets = LinkedHashMap<Int, ChessSet>()
    fun of(cell: Float, density: Density): ChessSet = sets.getOrPut(cell.toInt()) { if (sets.size > 4) sets.remove(sets.keys.first()); ChessSet(cell, density) }
}

@Composable
internal fun ChessGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { ChessTable(game, state, store, mode) }
}

@Composable
private fun ChessTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ChessState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Chess.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now.moves) { Chess.board(now.moves) }
    val squares = remember(board) { Chess.squares(board) }; val legal = remember(board) { Chess.legal(board) }; val end = remember(board) { Chess.ended(board) }
    val whiteMoves = now.moves.size % 2 == 0; val mine = friends || whiteMoves == now.white; val check = remember(board) { board.inCheck() }
    val kingAt = remember(board) { board.kingAt(board.white).let { (it shr 4) * 8 + (it and 7) } }

    var chosen by remember(session) { mutableStateOf<Int?>(null) }
    var finger by remember(session) { mutableStateOf<Offset?>(null) }
    var aim by remember(session) { mutableStateOf<Int?>(null) }
    var show by remember(session) { mutableStateOf<ChessShow?>(null) }; val run = remember(session) { Animatable(1f) }
    val lift = remember(session) { Animatable(0f) }; val fall = remember(session) { Animatable(if (end == ChessEnd.MATE) 1f else 0f) }
    var asking by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }
    var thinking by remember(session) { mutableStateOf(false) }; var again by remember(session) { mutableStateOf(false) }
    var turnedByHand by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(end != null) }
    val turned = if (friends) turnedByHand else !now.white
    val enter = remember(session) { Animatable(if (now.moves.isEmpty()) 0f else 1f) }
    LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(900, easing = LinearEasing)) }

    fun start(next: ChessState) { now = next; chosen = null; hint = null; asking = null; show = null; again = false; ready = false; scope.launch { fall.snapTo(0f); enter.snapTo(0f); enter.animateTo(1f, tween(900, easing = LinearEasing)) } }

    /** Makes a move: the state first, then the picture. */
    fun play(m: Int, from: Offset? = null) {
        val a = Chess.from(m); val b = Chess.to(m); val man = squares[a]; val ep = man and 7 == 1 && a % 8 != b % 8 && squares[b] == 0; val takenAt = if (ep) (a / 8) * 8 + b % 8 else b; val taken = squares[takenAt]
        val rook = if (man and 7 == 6 && kotlin.math.abs(a % 8 - b % 8) == 2) (if (b % 8 == 6) (a + 3) to (a + 1) else (a - 4) to (a - 1)) else null
        var next = Chess.play(now, m); val after = Chess.board(next.moves); val over = Chess.ended(after)
        if (over != null && mode != BoardMode.LEVELS) {
            val bottomWon = if (over == ChessEnd.MATE) (next.moves.size % 2 == 1) == next.white else null
            next = next.copy(tally = when (bottomWon) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && bottomWon == true) store.updateVaultBestScore(game, Chess.score(next, next.strength))
        }
        show = ChessShow(a, b, man, taken, takenAt, rook, from); now = next; chosen = null; hint = null; finger = null; aim = null
        scope.launch {
            run.snapTo(0f); if (from == null) store.playClip("board_lift.wav", 0, .55f)
            run.animateTo(1f, if (from != null) tween(90) else tween((190 + 26 * (kotlin.math.abs(a % 8 - b % 8) + kotlin.math.abs(a / 8 - b / 8))).coerceAtMost(380), easing = FastOutSlowInEasing))
            show = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            store.playClip(if (taken != 0) "board_take.wav" else "board_place_${1 + now.moves.size % 3}.wav"); if (rook != null) { delay(90); store.playClip("board_place_2.wav") }
            if (Chess.promo(m) != 0) store.playClip("board_crown.wav")
            if (over == null && after.inCheck()) { store.playClip("board_check.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            if (over == ChessEnd.MATE) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(120); fall.animateTo(1f, spring(dampingRatio = .46f, stiffness = 130f)) }
        }
    }
    fun want(a: Int, b: Int, from: Offset? = null): Boolean {
        val fit = legal.filter { Chess.from(it) == a && Chess.to(it) == b }; if (fit.isEmpty()) return false
        if (fit.size > 1) { asking = a to b; chosen = a; finger = null; aim = null; return true }
        play(fit[0], from); return true
    }

    // The computer thinks away from the screen, so nothing ever stops moving.
    LaunchedEffect(now.moves, again, closed) {
        if (mine || end != null || again) return@LaunchedEffect
        val place = now; val clock = TimeSource.Monotonic.markNow(); thinking = true
        try {
            val m = withContext(Dispatchers.Default) { Chess.think(place, if (endless) place.strength else place.level) { !isActive } }
            delay((620 + Random.nextInt(380) - clock.elapsedNow().inWholeMilliseconds).coerceAtLeast(if (enter.value < 1f) 900 else 60)); while (show != null) delay(16)
            thinking = false; if (m != 0 && now == place) play(m)
        } finally { thinking = false }
    }
    LaunchedEffect(end) {
        if (end == null) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        delay(if (end == ChessEnd.MATE) 1500 else 900)
        if (mode != BoardMode.LEVELS || end != ChessEnd.MATE) { ready = true; return@LaunchedEffect }
        closed = true
        if (mine) store.recordVaultLoss(game, "Checkmate", "The computer caught your king. Try again, you can undo a move.") else store.recordVaultWin(game, Chess.score(now), "Checkmate!", Chess.stars(now))
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Chess.hint(place) { !isActive } }; if (now == place && m != 0) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && end == null && asking == null && !thinking && show == null); val places by rememberUpdatedState(legal); val men by rememberUpdatedState(squares)
    val strength = if (endless) now.strength else level; val rival = computerFace(strength)
    val bottomWhite = !turned
    val takenBy = remember(squares) { listOf(true, false).associateWith { white -> takenMen(squares, white) } }
    val words: (Boolean) -> String = { white -> when {
        end == ChessEnd.MATE -> if (whiteMoves == white) "Checkmate" else "Wins!"
        end != null -> "A draw"
        whiteMoves == white -> if (check) "Check!" else if (!friends && white != now.white) "Thinking" else if (looking) "Finding a move"
            else if (hint != null) "Try the arrow"
            else if (chosen != null) "Pick a square"
            else if (now.moves.isEmpty()) "Tap or drag" else "Your turn"
        friends -> "Waiting"
        white == now.white -> if (now.moves.size < 2) "You play ${if (white) "white" else "black"}" else "Waiting"
        endless -> "Strength $strength"
        else -> "Level $level"
    } }
    val card: @Composable (Modifier, Boolean, Boolean) -> Unit = { m, white, tight ->
        val me = !friends && white == now.white; val bot = !friends && !me
        val mood = if (end == ChessEnd.MATE) (if (whiteMoves == white) Mood.SAD else Mood.HAPPY) else Mood.CALM
        SeatCard(m, if (bot) rival else if (me || white) 0 else 1, if (bot) "Computer" else if (me) "You" else if (white) "White" else "Black", words(white), whiteMoves == white && end == null, mood, bot && thinking, face = if (tight) 40.dp else 46.dp) {
            TakenRow(takenBy.getValue(white), !white)
            if (me || (friends && white == bottomWhite)) LookIcon(Icons.Rounded.Replay, "Start again", plain = true, size = 40.dp, on = now.moves.isNotEmpty()) { if (now.moves.isNotEmpty() || !friends) { store.playTap(); again = true } }
        }
    }

    BoardTable(
        above = { m, wide -> card(m, !bottomWhite, !wide) }, below = { m, wide -> card(m, bottomWhite, !wide) },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = Chess.canUndo(now) && !thinking && !closed && (end == null || !ready) && show == null) { now = Chess.undo(now); chosen = null; hint = null; asking = null; store.playClip("board_slide.wav"); scope.launch { fall.snapTo(0f) } } },
                { if (friends) ToolTile(it, Icons.Rounded.SwapVert, "Turn") { turnedByHand = !turnedByHand; store.playClip("board_slide.wav") } else ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || looking, ready = free) { store.playTap(); looking = true } },
                { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) },
                { if (!state.dailyModeActive && !friends) EndlessTool(it, store, game.id, endless) else if (friends) ToolTile(it, Icons.Rounded.Replay, "New game", ready = now.moves.isNotEmpty()) { store.playTap(); again = true } })
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val ink = rememberTextMeasurer()
            val space = remember(side, turned) { ChessSpace(side.toFloat(), turned) }
            val wood = remember(side, turned) { boardPicture(side, side, density) { drawChessBoard(space, ink) } }
            val set = remember(side) { ChessPictures.of(space.cell, density) }
            val pulse = rememberPulse(hint != null)
            // The gesture lives longer than one drawing of the screen, so it must ask for what is true now.
            val go by rememberUpdatedState({ a: Int, b: Int, at: Offset? -> want(a, b, at) }); val whiteNow by rememberUpdatedState(whiteMoves)
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "Chess board. ${if (whiteMoves) "White" else "Black"} to move${if (check) ", in check" else ""}. ${now.moves.lastOrNull()?.let { "Last move ${Chess.squareName(Chess.from(it))} to ${Chess.squareName(Chess.to(it))}" } ?: "New game"}" }
                    .pointerInput(session, space) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (!free) return@awaitEachGesture
                            val s = space.at(down.position) ?: return@awaitEachGesture; down.consume()
                            val was = chosen; val own = places.any { Chess.from(it) == s } || (men[s] != 0 && (men[s] < 8) == whiteNow)
                            if (!own) { if (was != null && !go(was, s, null)) { chosen = null; store.playClip("board_slide.wav", 0, .4f) }; return@awaitEachGesture }
                            chosen = s; hint = null; store.playClip("board_lift.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            var moved = false; scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) }
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                                if (!moved && (ch.position - down.position).getDistance() > 7.dp.toPx()) moved = true
                                if (moved) {
                                    finger = ch.position; val under = space.at(ch.position); val fit = places.filter { Chess.from(it) == s }.map { Chess.to(it) }
                                    val near = if (under in fit) under else if (under == s) null else fit.minByOrNull { (space.mid(it) - ch.position).getDistance() }?.takeIf { (space.mid(it) - ch.position).getDistance() < space.cell * .95f }
                                    if (near != aim) { aim = near; if (near != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                }
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            val to = aim; val at = finger; finger = null; aim = null
                            if (moved) { if (to != null && at != null) go(s, to, at) else store.playClip("board_place_1.wav", 0, .5f) } else if (was == s) chosen = null
                        }
                    }
            ) {
                val c = space.cell; val showing = show; val k = run.value
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), space.edge * .55f, space.edge * .7f); drawImage(wood)
                fun square(s: Int, col: Color) = drawRect(col, space.mid(s) - Offset(c / 2, c / 2), Size(c, c))
                now.moves.lastOrNull()?.let { m -> square(Chess.from(m), Color(0xFFFFD23F).copy(alpha = .40f)); square(Chess.to(m), Color(0xFFFFD23F).copy(alpha = .52f)) }
                chosen?.let { square(it, Color(0xFF6FD08C).copy(alpha = .55f)) }
                if ((check || end == ChessEnd.MATE) && showing == null) { val p = space.mid(kingAt); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF2F3F).copy(alpha = .95f), Color(0xFFFF2F3F).copy(alpha = .45f), Color.Transparent), p, c * .72f), c * .72f, p) }
                // Where the chosen man may go: dots on empty squares, rings around men it can take.
                chosen?.let { s -> for (m in legal) if (Chess.from(m) == s) { val p = space.mid(Chess.to(m)); if (squares[Chess.to(m)] == 0) { drawCircle(Color.Black.copy(alpha = .22f), c * .155f, p + Offset(0f, c * .02f)); drawCircle(Color(0xFF3DB26B), c * .145f, p); drawCircle(Color.White.copy(alpha = .35f), c * .05f, p - Offset(c * .04f, c * .05f)) } else { drawCircle(Color(0xFFE5484D), c * .435f, p, style = Stroke(c * .075f)) } } }
                aim?.let { drawRect(Color.White.copy(alpha = .85f), space.mid(it) - Offset(c * .47f, c * .47f), Size(c * .94f, c * .94f), style = Stroke(c * .055f)) }
                val e = enter.value
                with(set) {
                    val order = if (turned) 0..63 else 63 downTo 0
                    for (s in order) {
                        val p = squares[s]; if (p == 0 || (showing != null && (s == showing.to || s == showing.rook?.second)) || (s == chosen && finger != null)) continue
                        val mid = space.mid(s)
                        if (e < 1f) { val late = (if (p < 8 == bottomWhite) 0f else .12f) + (mid.x / size.width) * .35f; val t = ((e - late) / .5f).coerceIn(0f, 1f); if (t > 0f) man(p, mid, 1f, t, (1 - t) * (1 - t) * 2.6f) }
                        else if (s == kingAt && fall.value > .01f && showing == null) rotate(-84f * fall.value, mid + Offset(-c * .14f, c * .34f)) { man(p, mid) }
                        else man(p, mid, if (s == chosen) 1f + .06f * lift.value else 1f, 1f, if (s == chosen) .45f * lift.value else 0f)
                    }
                    if (showing != null) {
                        if (showing.taken != 0 && k < 1f) man(showing.taken, space.mid(showing.takenAt), 1f - .25f * ((k - .55f) / .45f).coerceIn(0f, 1f), 1f - ((k - .5f) / .5f).coerceIn(0f, 1f))
                        showing.rook?.let { (a, b) -> man(if (showing.man < 8) 4 else 12, boardGlide(space.mid(a), space.mid(b), k), 1f, 1f, liftAt(k) * .9f) }
                        val a = showing.dragged?.let { it - Offset(0f, c * .62f) } ?: space.mid(showing.from); val high = if (showing.dragged != null) (1 - k) else liftAt(k) * (if (showing.man and 7 == 2) 1.9f else .8f)
                        man(showing.man, a + (space.mid(showing.to) - a) * k, 1f + (if (showing.dragged != null) .25f * (1 - k) else .07f * liftAt(k)), 1f, high)
                    }
                    finger?.let { f -> chosen?.let { s -> man(squares[s], f - Offset(0f, c * .62f * lift.value), 1f + .28f * lift.value, 1f, lift.value) } }
                }
                hint?.let { m -> drawHintWay(space.mid(Chess.from(m)), space.mid(Chess.to(m)), c, pulse()) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            asking?.let { (a, b) -> PromotionCard(now.moves.size % 2 == 0, set, onPick = { p -> asking = null; legal.firstOrNull { Chess.from(it) == a && Chess.to(it) == b && Chess.promo(it) == p }?.let { play(it) } }) }
            val bottomWon = end == ChessEnd.MATE && whiteMoves != bottomWhite
            RoundCard(ready && end != null && !closed, if (friends) (if (whiteMoves) 1 else 0) else if (end == ChessEnd.MATE && !bottomWon) rival else 0, if (end != ChessEnd.MATE || friends || bottomWon) Mood.HAPPY else Mood.CALM,
                when { end != ChessEnd.MATE -> "A draw"; friends -> if (whiteMoves) "Black wins!" else "White wins!"; bottomWon -> "You win!"; else -> "The computer wins" },
                when (end) { ChessEnd.STALEMATE -> "No move is left, and the king is safe"; ChessEnd.REPETITION -> "The same position came up three times"; ChessEnd.FIFTY -> "Fifty moves without a capture or a pawn move"; ChessEnd.MATERIAL -> "Too few pieces are left to give checkmate"; else -> "Checkmate in ${(now.moves.size + 1) / 2} moves" },
                if (mode == BoardMode.LEVELS) null else now.tally, if (friends) "White" to "Black" else "You" to "Computer", if (mode == BoardMode.LEVELS) "Play again" else "Next round"
            ) { store.playTap(); start(if (mode == BoardMode.LEVELS) Chess.new(level, Random.nextInt(1, 1_000_000)) else Chess.next(now, now.tally, if (end == ChessEnd.MATE) bottomWon else null, Random.nextInt(1, 1_000_000))) }
        }
    }
    if (again) {
        val fresh = { white: Boolean -> start(Chess.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(white = white, tally = now.tally, strength = now.strength)) }
        if (friends) AskCard("Start a new game?", "This game will be cleared away.", listOf("New game" to { fresh(true) }, "Keep playing" to { again = false })) { again = false }
        else AskCard("Start again?", "Which colour would you like? White moves first.", listOf("Play white" to { fresh(true) }, "Play black" to { fresh(false) }, "Keep playing" to { again = false })) { again = false }
    }
}

/** A value that swells and fades while [on]; stands still otherwise. */
@Composable
internal fun rememberPulse(on: Boolean): () -> Float {
    if (!on) return { 0f }
    val t = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(760, easing = FastOutSlowInEasing), RepeatMode.Reverse)); return { t.value }
}

/** A golden way from one square to another, for hints in any board game. */
internal fun DrawScope.drawHintWay(a: Offset, b: Offset, c: Float, pulse: Float) {
    val d = b - a; val l = d.getDistance().coerceAtLeast(1f); val n = d / l; val side = Offset(-n.y, n.x); val start = a + n * (c * .30f); val neck = b - n * (c * .42f); val w = c * (.085f + .02f * pulse)
    for ((grow, col) in listOf(c * .035f to Color(0xFF5A3200).copy(alpha = .75f), 0f to Color(0xFFFFC93C))) {
        drawLine(col, start, neck, w * 2 + grow * 2, StrokeCap.Round)
        val tip = b - n * (c * .10f) + n * grow; val p = Path().apply { moveTo(tip.x, tip.y); val x = neck + side * (c * .25f + grow); val y = neck - side * (c * .25f + grow); lineTo(x.x, x.y); lineTo(y.x, y.y); close() }; drawPath(p, col); drawPath(p, col, style = Stroke(c * .05f, join = StrokeJoin.Round))
    }
    drawLine(Color.White.copy(alpha = .35f + .4f * pulse), start - side * (w * .35f), neck - side * (w * .35f), w * .5f, StrokeCap.Round)
}

/** The men a side has taken, big ones first. */
private fun takenMen(squares: List<Int>, by: Boolean): List<Int> {
    val off = if (by) 8 else 0; val full = mapOf(5 to 1, 4 to 2, 3 to 2, 2 to 2, 1 to 8)
    return full.flatMap { (k, n) -> val left = squares.count { it == k + off }; List((n - left).coerceAtLeast(0)) { k } }
}

@Composable
private fun TakenRow(men: List<Int>, white: Boolean) {
    val density = LocalDensity.current; val set = remember(density) { ChessPictures.of(with(density) { 26.dp.toPx() }, density) }
    if (men.isEmpty()) return
    val step = { i: Int -> if (i > 0 && men[i] == men[i - 1]) (if (men[i] == 1) 6f else 8f) else if (i > 0) 14f else 0f }
    val width = men.indices.sumOf { step(it).toDouble() }.toFloat() + 22f
    Canvas(Modifier.size(width.dp, 30.dp).semantics { contentDescription = "${men.size} pieces taken" }) { var x = 11.dp.toPx(); with(set) { men.forEachIndexed { i, k -> x += step(i).dp.toPx(); man(k + if (white) 0 else 8, Offset(x, size.height * .52f)) } } }
}

@Composable
private fun PromotionCard(white: Boolean, set: ChessSet, onPick: (Int) -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .6f, stiffness = 420f)) }
    Surface(Modifier.graphicsLayer { scaleX = .7f + .3f * k.value; scaleY = scaleX; alpha = k.value.coerceIn(0f, 1f) }, shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 16.dp) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your pawn becomes a", fontSize = 16.sp, fontWeight = FontWeight.Black)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((p, name) in listOf(5 to "Queen", 4 to "Rook", 3 to "Bishop", 2 to "Knight")) Surface(shape = RoundedCornerShape(18.dp), color = Look.CreamDeep, modifier = Modifier.clickable(onClickLabel = name) { onPick(p) }.semantics { contentDescription = name }) {
                    Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(58.dp)) { with(set) { man(p + if (white) 0 else 8, center, size.width / (set.cell * 1.06f)) } }; Text(name, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

private val squareSeeds = List(64) { (it * 37 + it / 8 * 11) % 12 }

/** Maple and walnut squares in a walnut frame, with letters and numbers on the frame. */
private fun DrawScope.drawChessBoard(sp: ChessSpace, ink: TextMeasurer) {
    val c = sp.cell; val whole = Rect(0f, 0f, size.width, size.height)
    // Twelve pieces of each wood, laid in turn: every square its own grain, at little cost.
    val tiles = listOf(Woods.Maple, Woods.Cherry).map { tone -> List(6) { i -> boardPicture(c.toInt() + 2, c.toInt() + 2, this) { drawWood(Rect(0f, 0f, size.width, size.height), tone, i * 5 + 2, true) } } }
    drawRect(Color(0xFF3A1D10), Offset(sp.edge / 2, sp.edge / 2), Size(size.width - sp.edge, size.height - sp.edge))
    for (s in 0..63) { val light = (s / 8 + s % 8) % 2 == 1; val m = sp.mid(s); val v = squareSeeds[s]; rotate(if (v >= 6) 180f else 0f, m) { putPicture(tiles[if (light) 0 else 1][v % 6], m, c + 1f) }; drawRect(Color.Black.copy(alpha = (v % 4) * .018f), m - Offset(c / 2, c / 2), Size(c, c)) }
    for (i in 0..8) { val x = sp.edge + i * c; drawLine(Color(0xFF2A130A).copy(alpha = .45f), Offset(x, sp.edge), Offset(x, size.height - sp.edge), c * .014f); drawLine(Color(0xFF2A130A).copy(alpha = .45f), Offset(sp.edge, x), Offset(size.width - sp.edge, x), c * .014f) }
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .13f), Color.Transparent, Color.Black.copy(alpha = .13f)), Offset.Zero, Offset(size.width, size.height)), Offset(sp.edge, sp.edge), Size(size.width - sp.edge * 2, size.height - sp.edge * 2))
    drawWoodFrame(whole, sp.edge, Woods.Walnut)
    for (i in 0..7) {
        val style = TextStyle(Color(0xFFFFE9BF), fontSize = (sp.edge / density * .60f).sp / fontScale, fontWeight = FontWeight.Black)
        val a = ink.measure("${'a' + if (sp.turned) 7 - i else i}", style); drawText(a, topLeft = Offset(sp.edge + (i + .5f) * c - a.size.width / 2f, size.height - sp.edge * .50f - a.size.height / 2f))
        val n = ink.measure("${if (sp.turned) i + 1 else 8 - i}", style); drawText(n, topLeft = Offset(sp.edge * .46f - n.size.width / 2f, sp.edge + (i + .5f) * c - n.size.height / 2f))
    }
}

// ==================== COVER AND GUIDE ====================

/** A corner of a board without the cost of grain: for covers and guides. */
internal fun DrawScope.drawSmallBoard(o: Offset, c: Float, cols: Int, rows: Int, light: Color = Color(0xFFF3D8A8), dark: Color = Color(0xFFB0643A), firstLight: Boolean = true) {
    val w = c * cols; val h = c * rows; val e = c * .16f
    for (i in 4 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), o - Offset(e + c * .02f * i, e - c * .06f), Size(w + e * 2 + c * .04f * i, h + e * 2 + c * .035f * i), CornerRadius(e * 1.3f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF9A6843), Color(0xFF5E361E)), o, o + Offset(w, h)), o - Offset(e, e), Size(w + e * 2, h + e * 2), CornerRadius(e * 1.1f))
    drawRoundRect(Color.White.copy(alpha = .25f), o - Offset(e, e) * .93f, Size(w + e * 1.86f, h + e * 1.86f), CornerRadius(e), style = Stroke(e * .10f))
    for (r in 0 until rows) for (x in 0 until cols) { val l = ((r + x) % 2 == 0) == firstLight; val p = o + Offset(x * c, r * c); val col = if (l) light else dark; drawRect(Brush.linearGradient(listOf(lerp(col, Color.White, .16f), col, lerp(col, Color.Black, .07f)), p, p + Offset(c, c)), p, Size(c + .5f, c + .5f)) }
    drawRect(Color.Black.copy(alpha = .35f), o, Size(w, h), style = Stroke(c * .02f)); drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent), o.y, o.y + c * .12f), o, Size(w, c * .12f))
}

internal val ChessCover: DrawScope.(TextMeasurer) -> Unit = {
    val u = minOf(size.width * .86f, size.height * .86f * 1.5f); val c = u / 3.4f; val o = Offset(size.width / 2 - c * 1.5f, size.height / 2 - c * .42f)
    drawSmallBoard(o, c, 3, 1); val set = ChessPictures.of(c * 1.22f, this)
    with(set) { man(14, o + Offset(c * .5f, c * .12f)); man(5, o + Offset(c * 2.5f, c * .12f)); man(2, o + Offset(c * 1.5f, c * .24f), 1.12f) }
}

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.guideDot(p: Offset, c: Float, a: Float) { drawCircle(Color(0xFF3DB26B), c * .14f, p, alpha = a); drawCircle(Color.White, c * .045f, p - Offset(c * .035f, c * .045f), alpha = a * .4f) }

internal val ChessGuide = listOf(
    GuidePage("Tap or drag a piece", "Green dots show every place it can go. A red ring means you can take that piece.", 3.8f) { t, _ ->
        val c = minOf(size.width / 5.6f, size.height / 4.7f); val o = Offset(size.width / 2 - c * 2.5f, size.height / 2 - c * 2f); drawSmallBoard(o, c, 5, 4); fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c)
        val a = m(1, 3); val b = m(2, 1); val on = ease(t, .5f, .7f) * (1 - ease(t, 1.9f, 2.0f)); val k = ease(t, 1.5f, 2.1f)
        if (on > 0f) { drawRect(Color(0xFF6FD08C), a - Offset(c / 2, c / 2), Size(c, c), alpha = .55f * on); for ((x, y) in listOf(0 to 1, 3 to 2)) guideDot(m(x, y), c, on); drawCircle(Color(0xFFE5484D), c * .43f, b, style = Stroke(c * .075f), alpha = on) }
        with(ChessPictures.of(c, this)) { man(9, m(3, 0)); man(14, m(4, 0)); if (k < .8f) man(11, b, 1f, 1f - k); man(1, m(0, 3)); man(1, m(4, 3)); man(2, a + (b - a) * k, 1f + .1f * liftAt(k), 1f, liftAt(k) * 1.4f) }
        drawFinger((if (t < 1.5f) a else a + (b - a) * k) + Offset(c * .05f, c * .30f), c * .95f, 1f - ease(t, 2.6f, 3.0f), pressed = t in .5f..2.1f)
    },
    GuidePage("Catch the king", "Attack the king so that it cannot get away. That is checkmate, and you win.", 3.8f) { t, _ ->
        val c = minOf(size.width / 5.6f, size.height / 4.7f); val o = Offset(size.width / 2 - c * 2.5f, size.height / 2 - c * 2f); drawSmallBoard(o, c, 5, 4); fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c)
        val k = ease(t, .7f, 1.4f); val hit = ease(t, 1.5f, 1.8f); val a = m(0, 3); val b = m(0, 0); val king = m(3, 0); val fall = ease(t, 1.9f, 2.4f)
        if (hit > 0f) { drawRect(Color(0xFFFF2F3F), m(1, 0) - Offset(c * .5f, c * .06f), Size(c * 2.5f, c * .12f), alpha = .6f * hit); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF2F3F), Color.Transparent), king, c * .7f), c * .7f, king, alpha = hit) }
        with(ChessPictures.of(c, this)) { rotate(-84f * fall, king + Offset(-c * .14f, c * .34f)) { man(14, king) }; for (x in 2..4) man(9, m(x, 1)); man(6, m(3, 3)); man(4, a + (b - a) * k, 1f, 1f, liftAt(k)) }
    },
    GuidePage("Three special moves", "Castle: the king hides behind a rook. A pawn that reaches the far side becomes a queen. Pawns can also take in passing.", 6.4f) { t, _ ->
        val c = minOf(size.width / 5.6f, size.height / 4.7f); val o = Offset(size.width / 2 - c * 2.5f, size.height / 2 - c * 2f); drawSmallBoard(o, c, 5, 4); fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c)
        with(ChessPictures.of(c, this)) {
            if (t < 3.1f) { val k = ease(t, .7f, 1.3f); val r = ease(t, 1.1f, 1.7f); for (x in 2..4) man(1, m(x, 2)); man(4, boardGlide(m(4, 3), m(2, 3), r), 1f, 1f, liftAt(r)); man(6, boardGlide(m(1, 3), m(3, 3), k), 1f, 1f, liftAt(k) * .5f) }
            else { val k = ease(t, 3.7f, 4.3f); val q = ease(t, 4.4f, 4.8f); val p = boardGlide(m(2, 1), m(2, 0), k); if (q < 1f) man(1, p, 1f, 1f - q, liftAt(k)); if (q > 0f) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A), Color.Transparent), p, c * .9f), c * .9f, p, alpha = sin(q * PI.toFloat())); man(5, p, .6f + .4f * q, q) }; man(14, m(4, 2)); man(6, m(0, 3)) }
        }
    },
    GuidePage("Grow with the computer", "Every level it plays a little better. Undo and hints are always there, or play a friend on this phone.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val c = size.minDimension * .25f; with(ChessPictures.of(c, this)) { for ((i, p) in listOf(1, 2, 3, 4, 5).withIndex()) man(p, Offset(size.width * (.14f + .18f * i), size.height * .74f), if (i == n) 1.08f else .92f, if (i <= n) 1f else .35f) }
    }
)
