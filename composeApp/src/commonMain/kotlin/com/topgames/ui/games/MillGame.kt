package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val MillNames = "Light" to "Dark"
private val MillBoardWood = WoodTone(Color(0xFFD9A066), Color(0xFFBF8243), Color(0xFF7A4A22))

/** A turned wooden man from above: a low dome with two cut rings, maple (1) or stained walnut (2). */
private fun DrawScope.drawMillMan(c: Offset, r: Float, color: Int) {
    val base = if (color == 1) listOf(Color(0xFFFFF3DA), Color(0xFFEFD3A0), Color(0xFFB98A52)) else listOf(Color(0xFF8A5A36), Color(0xFF4E2D17), Color(0xFF22120A))
    // The side of the piece shows below the top.
    drawCircle(Brush.verticalGradient(listOf(base[1], base[2]), c.y, c.y + r * 1.2f), r, c + Offset(0f, r * .16f))
    drawCircle(SafeBrush.radialGradient(base, c - Offset(r * .35f, r * .42f), r * 1.5f), r, c)
    // Fine grain across the top.
    for (i in -4..4) { val y = c.y + i * r * .2f; val half = kotlin.math.sqrt((r * r - (y - c.y) * (y - c.y)).coerceAtLeast(0f)) * .9f
        drawLine((if (color == 1) Color(0xFFB98A52) else Color(0xFF140904)).copy(alpha = .16f), Offset(c.x - half, y + sin(i * 1.7f) * r * .03f), Offset(c.x + half, y - sin(i * 1.3f) * r * .03f), r * .035f) }
    // Two rings cut on the lathe.
    for ((k, a) in listOf(.74f to .55f, .40f to .45f)) { drawCircle(Color.Black.copy(alpha = .28f * a), r * k, c, style = Stroke(r * .07f)); drawCircle(Color.White.copy(alpha = (if (color == 1) .55f else .18f) * a), r * k, c + Offset(-r * .02f, -r * .03f), style = Stroke(r * .03f)) }
    drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (color == 1) .75f else .35f), Color.Transparent), c - Offset(r * .38f, r * .44f), r * .5f), r * .5f, c - Offset(r * .38f, r * .44f))
    drawCircle(Color.Black.copy(alpha = .25f), r, c, style = Stroke(r * .04f))
}
private class MillMen(val r: Float, density: Density) {
    private val side = (r * 2.4f).toInt() + 2
    private val maps = listOf(1, 2).map { k -> boardPicture(side, side, density) { drawMillMan(Offset(side / 2f, side / 2f - r * .08f), r, k) } }
    fun DrawScope.man(color: Int, at: Offset, k: Float = 1f, lift: Float = 0f, alpha: Float = 1f) {
        if (alpha <= 0f) return
        drawContact(at + Offset(r * (.10f + lift * .5f), r * (.30f + lift * .7f)), r * (1.05f + lift * .15f) * k, r * (.95f + lift * .1f) * k, (.5f - lift * .22f) * alpha)
        putPicture(maps[color - 1], at - Offset(0f, lift * r * .9f), side * k * (1f + lift * .06f), alpha = alpha)
    }
}
private object MillPictures { private val sets = LinkedHashMap<Int, MillMen>(); fun of(r: Float, d: Density) = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); MillMen(r, d) } }

/** Where the 24 points sit on a square board [side] wide. */
internal class MillSpace(val side: Float) {
    val frame = side * .055f; val m = frame + side * .07f; val gap = (side - m * 2) / 6f
    private val ks = listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2, 1 to 2, 0 to 2, 0 to 1)
    fun at(p: Int): Offset { val r = p / 8; val (kx, ky) = ks[p % 8]; val span = (3 - r) * gap; return Offset(side / 2 + (kx - 1) * span, side / 2 + (ky - 1) * span) }
    fun near(o: Offset): Int? { var best: Int? = null; var bd = gap * .48f; for (p in 0 until 24) { val d = (at(p) - o).getDistance(); if (d < bd) { bd = d; best = p } }; return best }
    val man get() = gap * .36f
}

@Composable
internal fun MillGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { MillTable(game, state, store, mode) } }

@Composable
private fun MillTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<MillState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) && !Mill.over(it) }
    var now by remember(session) { mutableStateOf(saved ?: Mill.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val millJolt = remember(session) { Animatable(0f) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; fun jolt() { scope.launch { millJolt.snapTo(1f); millJolt.animateTo(0f, spring(dampingRatio = .2f, stiffness = 650f)) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val board = remember(now.moves) { Mill.board(now) }; val result = remember(now.moves) { Mill.result(board) }; val over = result != 0
    val turn = board.turn; val mine = (friends || turn == now.you) && !over
    val strength = if (endless) now.strength else level

    var pick by remember(session) { mutableStateOf<Int?>(null) }
    /** A move made by the person that closed a mill and waits for the piece to take. */
    var pending by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var drag by remember(session) { mutableStateOf<Offset?>(null) }
    val glide = remember(session) { Animatable(1f) }; val gone = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }
    var moving by remember(session) { mutableStateOf<Int?>(null) }; var takenFrom by remember(session) { mutableStateOf(-1 to 0) }; var busy by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<MillSpace?>(null) }

    fun commit(m: Int, slide: Boolean = true) {
        val who = board.turn; val f = Mill.from(m); val t = Mill.to(m); val k = Mill.take(m)
        val next = Mill.play(now, m); if (next === now) return
        now = next; pick = null; pending = null; hint = null; busy = true
        scope.launch {
            moving = m; takenFrom = (if (k >= 0) k else -1) to (3 - who)
            if (slide) { glide.snapTo(0f); glide.animateTo(1f, tween(if (f < 0) 300 else if (board.flying(who)) 520 else 380, easing = LinearEasing)) } else glide.snapTo(1f)
            store.playClip("board_place_${1 + t % 3}.wav", (t % 5) - 2, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (k >= 0) {
                glow.snapTo(1f); store.playClip("board_crown.wav", 2, .7f)
                val after = Mill.board(next).cells.copyOf().also { it[k] = 3 - who }
                spaceNow?.let { sp -> launch { word.say("Mill!", sp.at(t) - Offset(0f, sp.gap * .6f)) }; for (l in Mill.LinesAt[t]) if (l.all { after[it] == who }) for (q in l) sparks.burst(sp.at(q), Color(0xFFFFD45E), sp.gap * .5f, 6) }
                launch { glow.animateTo(0f, tween(1500)) }
                delay(380); gone.snapTo(0f); store.playClip("board_take.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                spaceNow?.let { sp -> sparks.burst(sp.at(k), if (who == 1) Color(0xFF6E4020) else Color(0xFFFFF1D0), sp.gap * .6f, 9) }
                gone.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
            }
            moving = null; takenFrom = -1 to 0; busy = false
        }
    }
    fun tapPoint(p: Int) {
        if (!mine || thinking || busy) return
        val pend = pending
        if (pend != null) {
            val (f, t) = pend; val c = board.cells.copyOf(); if (f >= 0) c[f] = 0; c[t] = turn
            if (p in Mill.takeable(c, 3 - turn)) commit(Mill.code(f, t, p), slide = false)
            else if (c[p] == 3 - turn) { store.playClip("board_slide.wav", 0, .3f); jolt(); spaceNow?.let { sp -> scope.launch { word.say("That one is in a mill", sp.at(p)) } } }
            return
        }
        val from = if (board.placing()) -1 else pick
        if (board.placing() || (from != null && board.cells[p] == 0)) {
            if (from == null) return
            if (p !in Mill.targets(board, from)) { store.playClip("board_slide.wav", 0, .3f); return }
            if (Mill.closes(board, from, p)) { pending = from to p; pick = null; store.playClip("board_place_${1 + p % 3}.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); glow.let { g -> scope.launch { g.snapTo(1f); g.animateTo(.55f, tween(500)) } }; return }
            commit(Mill.code(from, p)); return
        }
        if (board.cells[p] == turn) { if (p in Mill.movable(board)) { pick = if (pick == p) null else p; store.playClip("board_lift.wav", 0, .6f) } else { store.playClip("board_slide.wav", 0, .3f); jolt(); spaceNow?.let { sp -> scope.launch { word.say("No free point", sp.at(p)) } } } }
    }

    ComputerTurn(now.moves, !mine && !over && !closed && !friends, { thinking = it }, { busy }, 560, think = { stop -> val place = now; Mill.think(place, if (endless) place.strength else place.level, stop) }) { m -> if (m >= 0) commit(m) }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (busy) delay(30)
        val you = if (friends || result == 3) null else result == now.you
        if (result == 3) store.playClip("board_check.wav", 0, .5f) else if (friends || you == true) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); spaceNow?.let { sp -> repeat(3) { sparks.burst(Offset(sp.side * (.3f + .2f * it), sp.side * .45f), Color(0xFFFFD45E), sp.gap, 16, 1.4f) } } } else store.playClip("board_check.wav", -5, .6f)
        if (mode != BoardMode.LEVELS && !friends) { now = now.copy(tally = when (you) { true -> now.tally.youWon(); false -> now.tally.theyWon(); null -> now.tally.drawn() }); if (endless && you == true) store.updateVaultBestScore(game, Mill.score(now, now.strength)) }
        delay(1200)
        if (mode != BoardMode.LEVELS || result == 3) { if (mode == BoardMode.LEVELS) { closed = true; store.recordVaultLoss(game, "A draw", "Nobody could win. Try to build two mills at once.") } else ready = true; return@LaunchedEffect }
        closed = true
        if (you == true) store.recordVaultWin(game, Mill.score(now), "You win!", Mill.stars(now)) else store.recordVaultLoss(game, "The computer wins", "Keep a piece ready to close a mill each turn.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Mill.hint(place) { !isActive } }; if (now == place && m >= 0) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val bottom = if (friends) 1 else now.you
    val card: @Composable (Modifier, Int, Boolean) -> Unit = { m, color, wide ->
        val bot = !friends && color != now.you
        val line = when {
            over -> when (result) { 3 -> "A draw"; color -> "Won the game"; else -> "Good game" }
            turn == color && pending != null -> "Take a piece"
            turn == color -> if (bot) "Thinking" else if (looking) "Looking for a hint" else if (board.placing(color)) "Place a piece" else if (board.flying(color)) "Fly to any point" else "Move a piece"
            mode == BoardMode.ENDLESS && bot -> "Strength $strength"; bot -> "Level $level · trap or take 7"
            else -> "${board.left(color)} pieces"
        }
        SeatCard(m, if (bot) computerFace(strength) else if (friends && color == 2) 1 else 0, if (bot) "Computer" else if (!friends) "You" else MillNames.toList()[color - 1], line, turn == color && !over,
            if (!over || result == 3) Mood.CALM else if (result == color) Mood.HAPPY else Mood.SAD, bot && thinking, face = if (wide) 46.dp else 40.dp) { MillHand(color, board.hand[color], board.onBoard[color]) }
    }
    BoardTable({ m, wide -> card(m, 3 - bottom, wide) }, { m, wide -> card(m, bottom, wide) }, { m, wide ->
        ToolGrid(m, wide,
            { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = (pending != null || Mill.canUndo(now)) && !thinking && !closed && !busy) { if (pending != null) pending = null else now = Mill.undo(now); pick = null; hint = null; store.playClip("board_lift.wav") } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || looking, ready = mine && !thinking && !busy && pending == null) { store.playTap(); looking = true } },
            { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) },
            { EndlessTool(it, store, game.id, endless, ready = !thinking) })
    }) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val sp = remember(side) { MillSpace(side.toFloat()) }; SideEffect { spaceNow = sp }
            val wood = remember(side) { boardPicture(side, side, density) { drawMillBoard(sp) } }; val men = remember(side) { MillPictures.of(sp.man, density) }
            val pulse = rememberPulse(hint != null || pending != null || pick != null || (mine && !board.placing()))
            val tap by rememberUpdatedState({ p: Int -> tapPoint(p) })
            val canDrag by rememberUpdatedState(mine && !thinking && !busy && pending == null && !board.placing())
            val movable = remember(board) { Mill.movable(board) }
            val cellsNow by rememberUpdatedState(board.cells); val movableNow by rememberUpdatedState(movable); val pickNow by rememberUpdatedState(pick)
            Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = millJolt.value * 7.dp.toPx() }.semantics { contentDescription = "Mill board. " + when { over -> if (result == 3) "A draw." else "${MillNames.toList()[result - 1]} wins."; pending != null -> "Take a piece."; else -> "${MillNames.toList()[turn - 1]} to play, ${board.hand[turn]} to place." } }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); val p0 = sp.near(down.position) ?: return@awaitEachGesture; down.consume()
                        val draggable = canDrag && cellsNow[p0] != 0 && p0 in movableNow; val before = pickNow
                        if (draggable) { pick = p0; if (before != p0) { store.playClip("board_lift.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                        var moved = false
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                            if (draggable && (ch.position - down.position).getDistance() > sp.gap * .25f) { moved = true; drag = ch.position }
                            if (ch.changedToUp() || !ch.pressed) break }
                        val end = drag; drag = null
                        if (moved && end != null) { val q = sp.near(end); if (q != null && q != p0) tap(q) else store.playClip("board_slide.wav", 0, .3f) }
                        else if (draggable) { if (before == p0) pick = null } else tap(p0)
                    }
                }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.frame, sp.frame * .9f); drawImage(wood)
                val g = sp.gap; val q = pulse()
                // A closed mill glows along its groove.
                val lastTo = (moving ?: now.moves.lastOrNull())?.let { Mill.to(it) }
                val glowAt = pending?.second ?: lastTo
                if (glow.value > 0f && glowAt != null) {
                    val cells = board.cells.copyOf(); pending?.let { (f, t) -> if (f >= 0) cells[f] = 0; cells[t] = turn }
                    val who = cells[glowAt]
                    for (l in Mill.LinesAt[glowAt]) if (who != 0 && l.all { cells[it] == who }) { drawLine(Color(0xFFFFD45E).copy(alpha = .55f * glow.value), sp.at(l[0]), sp.at(l[2]), g * .26f, StrokeCap.Round); drawLine(Color(0xFFFFF4C2).copy(alpha = .8f * glow.value), sp.at(l[0]), sp.at(l[2]), g * .09f, StrokeCap.Round) }
                }
                // Where the chosen piece (or a new piece) may go.
                if (mine && !thinking && !busy && pending == null) {
                    val from = if (board.placing()) -1 else pick
                    if (from != null) for (t in Mill.targets(board, from)) { val c = sp.at(t); val closes = Mill.closes(board, from, t); drawCircle((if (closes) Color(0xFFFFC93C) else Color(0xFFFFF4DC)).copy(alpha = if (board.placing()) .30f + .15f * q else .55f + .25f * q), g * (if (closes) .17f else .12f), c) }
                }
                with(men) {
                    val mv = moving; val gf = glide.value
                    val pend = pending
                    for (p in 0 until 24) {
                        var who = board.cells[p]; if (pend != null && pend.first == p) who = 0
                        if (who == 0) continue
                        if (mv != null && Mill.to(mv) == p && gf < 1f) continue
                        val lifted = pick == p && drag == null
                        if (drag != null && pick == p) continue
                        val takeable = pend != null && run { val c = board.cells.copyOf(); if (pend.first >= 0) c[pend.first] = 0; c[pend.second] = turn; p in Mill.takeable(c, 3 - turn) }
                        if (takeable) drawCircle(Color(0xFFE5484D).copy(alpha = .35f + .3f * q), sp.man * 1.32f, sp.at(p))
                        man(who, sp.at(p), lift = if (lifted) .55f + .1f * q else 0f)
                        if (takeable) drawCircle(Color(0xFFE5484D).copy(alpha = .7f + .3f * q), sp.man * 1.18f, sp.at(p), style = Stroke(g * .05f))
                    }
                    if (pend != null) man(turn, sp.at(pend.second))
                    // The piece on its way.
                    if (mv != null && gf < 1f) {
                        val f = Mill.from(mv); val t = sp.at(Mill.to(mv)); val who = board.cells[Mill.to(mv)]
                        val start = if (f >= 0) sp.at(f) else Offset(if (who == bottom) sp.side * .5f else sp.side * .5f, if (who == bottom) sp.side + sp.gap else -sp.gap)
                        val flying = f >= 0 && (sp.at(f) - t).getDistance() > g * 1.6f
                        man(who, boardGlide(start, t, gf), lift = if (f < 0 || flying) liftAt(gf) * 1.3f else liftAt(gf) * .35f)
                    }
                    val (k, kc) = takenFrom
                    if (k >= 0 && gone.value < 1f) { val t = gone.value; man(kc, sp.at(k) - Offset(0f, g * .5f * t), 1f + .2f * t, t * 1.4f, 1f - t) }
                    drag?.let { d -> pick?.let { p -> man(board.cells[p], d - Offset(0f, g * .3f), 1.06f, .8f) } }
                }
                hint?.let { m -> val f = Mill.from(m); val t = sp.at(Mill.to(m))
                    if (f >= 0) drawHintWay(sp.at(f), t, g * .5f, q) else { drawCircle(Color(0xFF5A3200).copy(alpha = .5f), g * (.30f + .05f * q), t, style = Stroke(g * .11f)); drawCircle(Color(0xFFFFC93C), g * (.30f + .05f * q), t, style = Stroke(g * .07f)) } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            DuelRound(ready && over && !closed, mode, strength, MillNames, friends || now.you == 1, if (result == 3) null else result == 1, when (result) { 3 -> "Nobody could win."; 1, 2 -> "${MillNames.toList()[result - 1]} wins."; else -> "" }, now.tally) {
                store.playTap(); val w = result; now = Mill.next(now, if (friends || w == 3) null else w == now.you, Random.nextInt(1, 1_000_000)); pick = null; pending = null; hint = null; ready = false
            }
        }
    }
}

/** The pieces a player still holds, as two neat rows, with how many are on the board. */
@Composable
private fun MillHand(color: Int, hand: Int, onBoard: Int) {
    val density = LocalDensity.current; val men = remember(density) { MillPictures.of(with(density) { 6.5.dp.toPx() }, density) }
    Box(Modifier.size(width = 64.dp, height = 40.dp).semantics { contentDescription = "$hand to place, $onBoard on the board" }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = men.r; val gap = r * 2.15f
            with(men) { for (i in 0 until hand) { val row = i / 5; val col = i % 5; man(color, Offset(size.width - r * 1.2f - col * gap - row * gap * .5f, size.height * .36f + row * r * 1.5f), .95f) } }
        }
    }
}

/** A thick oak board with the three squares cut as grooves and a cup at every point. */
private fun DrawScope.drawMillBoard(sp: MillSpace) {
    val w = size.width; val f = sp.frame
    drawWoodFrame(Rect(0f, 0f, w, w), f, Woods.Walnut, f * .5f, brass = false)
    val inner = Rect(f, f, w - f, w - f)
    drawWood(inner, MillBoardWood, 41, along = true, fine = .6f, strong = .32f)
    drawRect(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent, Color.Black.copy(alpha = .14f)), inner.center - Offset(w * .15f, w * .2f), w * .8f), inner.topLeft, inner.size)
    val g = sp.gap; val groove = g * .085f
    fun cut(a: Offset, b: Offset) {
        drawLine(Color(0xFF3A1E0A).copy(alpha = .70f), a, b, groove, StrokeCap.Round)
        drawLine(Color(0xFF1E0E04).copy(alpha = .55f), a - Offset(0f, groove * .22f), b - Offset(0f, groove * .22f), groove * .45f, StrokeCap.Round)
        drawLine(Color(0xFFFFE2B0).copy(alpha = .35f), a + Offset(0f, groove * .55f), b + Offset(0f, groove * .55f), groove * .22f, StrokeCap.Round)
    }
    for (r in 0..2) for (k in 0..7) cut(sp.at(r * 8 + k), sp.at(r * 8 + (k + 1) % 8))
    for (k in listOf(1, 3, 5, 7)) { cut(sp.at(k), sp.at(8 + k)); cut(sp.at(8 + k), sp.at(16 + k)) }
    // A small carved rose in the middle square.
    val c = Offset(w / 2, w / 2); val rr = g * .55f
    for (i in 0 until 8) { val a = i * .785f; val tip = c + Offset(cos(a) * rr, sin(a) * rr); drawLine(Color(0xFF3A1E0A).copy(alpha = .32f), c, tip, g * .04f, StrokeCap.Round) }
    drawCircle(Color(0xFF3A1E0A).copy(alpha = .3f), rr * .35f, c, style = Stroke(g * .04f))
    for (p in 0 until 24) { val o = sp.at(p); val cr = g * .2f
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF2A1406).copy(alpha = .85f), Color(0xFF5A3214).copy(alpha = .7f)), o - Offset(0f, cr * .2f), cr * 1.2f), cr, o)
        drawArc(Color(0xFFFFE2B0).copy(alpha = .45f), 20f, 140f, false, o - Offset(cr, cr), Size(cr * 2, cr * 2), style = Stroke(cr * .18f)) }
}

// ==================== COVER AND GUIDE ====================

private fun millSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.millScene(at: Map<Int, Int>, extra: DrawScope.(MillSpace, MillMen, Offset) -> Unit = { _, _, _ -> }) {
    val s = minOf(size.width, size.height) * .92f; val o = Offset((size.width - s) / 2, (size.height - s) / 2); val sp = MillSpace(s)
    millTranslate(o) { drawBoardShadow(Rect(0f, 0f, s, s), sp.frame, sp.frame * .8f); drawMillBoardPainted(sp, s); val men = MillPictures.of(sp.man, this); with(men) { for ((p, c) in at) man(c, sp.at(p)) }; extra(sp, men, o) }
}
private inline fun DrawScope.millTranslate(o: Offset, block: DrawScope.() -> Unit) = translate(o.x, o.y, block)
private fun DrawScope.drawMillBoardPainted(sp: MillSpace, s: Float) { val img = MillBoardCache.of(s.toInt(), this, sp); drawImage(img) }
private object MillBoardCache { private var key = -1; private var img: ImageBitmap? = null; fun of(s: Int, d: Density, sp: MillSpace): ImageBitmap { if (key != s || img == null) { img = boardPicture(s, s, d) { drawMillBoard(sp) }; key = s }; return img!! } }

internal val MillCover: DrawScope.(TextMeasurer) -> Unit = {
    millScene(mapOf(0 to 1, 1 to 1, 2 to 1, 9 to 2, 17 to 2, 12 to 2, 20 to 1, 6 to 2, 15 to 1)) { sp, _, _ -> drawLine(Color(0xFFFFD45E).copy(alpha = .6f), sp.at(0), sp.at(2), sp.gap * .2f, StrokeCap.Round) }
}

internal val MillGuide = listOf(
    GuidePage("Place nine pieces", "Take turns putting a piece on any empty point.", 3.6f) { t, _ ->
        millScene(mapOf(0 to 1, 9 to 2, 4 to 2)) { sp, men, _ -> val k = millSwell(t, 1.2f, 1.6f); val at = sp.at(14)
            with(men) { if (t > 1.2f) man(1, at, 1f + .1f * (1 - k), (1 - k) * 1.4f, k) }
            drawFinger(at + Offset(0f, sp.man * .8f), sp.man * 2.6f, 1f - millSwell(t, 1.5f, 1.9f), pressed = t in .6f..1.3f) }
    },
    GuidePage("Three in a line", "Make a mill and take one of your rival's pieces.", 4f) { t, _ ->
        val k = millSwell(t, .8f, 1.3f); val gone = millSwell(t, 1.8f, 2.4f)
        millScene(mapOf(0 to 1, 2 to 1, 9 to 2, 12 to 2)) { sp, men, _ ->
            with(men) { man(1, sp.at(1), 1f + .1f * (1 - k), (1 - k) * 1.2f, k) }
            if (t > 1.3f) drawLine(Color(0xFFFFD45E).copy(alpha = .6f * (1 - gone * .5f)), sp.at(0), sp.at(2), sp.gap * .22f, StrokeCap.Round)
            if (t > 1.6f) with(men) { drawCircle(Color(0xFFE5484D).copy(alpha = .5f * (1 - gone)), sp.man * 1.3f, sp.at(12)); man(2, sp.at(12) - Offset(0f, sp.gap * .5f * gone), 1f + .2f * gone, gone * 1.4f, 1f - gone) }
        }
    },
    GuidePage("Slide along the lines", "With all pieces down, move one step to a free point.", 4f) { t, _ ->
        val k = millSwell(t, .9f, 1.7f)
        millScene(mapOf(0 to 1, 7 to 2, 10 to 2, 13 to 1, 21 to 2, 4 to 1)) { sp, men, _ -> with(men) { man(1, boardGlide(sp.at(3), sp.at(11), k), lift = liftAt(k) * .35f) }; drawFinger(boardGlide(sp.at(3), sp.at(11), k) + Offset(0f, sp.man), sp.man * 2.6f, 1f - millSwell(t, 1.8f, 2.2f), pressed = t in .5f..1.8f) }
    },
    GuidePage("Three left: fly", "With three pieces you may jump anywhere. Under three, you lose.", 4f) { t, _ ->
        val k = millSwell(t, .8f, 1.8f)
        millScene(mapOf(8 to 2, 10 to 2, 20 to 1, 22 to 1, 5 to 2, 3 to 1, 18 to 1)) { sp, men, _ -> with(men) { man(2, boardGlide(sp.at(0), sp.at(9), k), lift = liftAt(k) * 1.4f) } }
    }
)
