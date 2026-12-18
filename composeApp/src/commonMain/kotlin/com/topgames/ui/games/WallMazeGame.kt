package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

private val WallMazeTile = WoodTone(Color(0xFFF4DDB0), Color(0xFFE6C48C), Color(0xFFB88A52))
private val WallMazeBar = WoodTone(Color(0xFFFFE2A8), Color(0xFFF0AE52), Color(0xFFB8661F))
/** Race colour of each seat: two players are red and blue, four take all four. */
private fun wallMazeColour(players: Int, seat: Int) = if (players == 2) listOf(0, 3)[seat] else seat

/** Squares and grooves on a board [side] wide. */
internal class WallMazeSpace(val side: Float) {
    val frame = side * .045f; val m = frame + side * .012f; val pitch = (side - m * 2) / 9f; val gap = pitch * .2f; val cell = pitch - gap
    fun square(sq: Int) = Rect(m + sq % 9 * pitch + gap / 2, m + sq / 9 * pitch + gap / 2, m + sq % 9 * pitch + gap / 2 + cell, m + sq / 9 * pitch + gap / 2 + cell)
    fun centre(sq: Int) = square(sq).center
    /** The groove crossing a wall sits on. */
    fun cross(r: Int, c: Int) = Offset(m + (c + 1) * pitch, m + (r + 1) * pitch)
    fun wallRect(m0: Int): Rect { val c = cross(WallMaze.wallRow(m0), WallMaze.wallCol(m0)); val long = pitch * 2 - gap * .7f; val thin = gap * .9f
        return if (WallMaze.wallFlat(m0)) Rect(c.x - long / 2, c.y - thin / 2, c.x + long / 2, c.y + thin / 2) else Rect(c.x - thin / 2, c.y - long / 2, c.x + thin / 2, c.y + long / 2) }
    /** A touch: a square (0..80), a wall (100+), or null. */
    fun hit(o: Offset): Int? {
        val u = (o.x - m) / pitch; val v = (o.y - m) / pitch; if (u < -.2f || v < -.2f || u > 9.2f || v > 9.2f) return null
        val fx = u - floor(u); val fy = v - floor(v); val ex = minOf(fx, 1 - fx); val ey = minOf(fy, 1 - fy)
        if (ex > .2f && ey > .2f) { val c = u.toInt().coerceIn(0, 8); val r = v.toInt().coerceIn(0, 8); return r * 9 + c }
        return if (ey < ex) { val r = v.roundToInt() - 1; val c = (u - 1f).roundToInt().coerceIn(0, 7); if (r in 0..7) WallMaze.wall(r, c, true) else null }
        else { val c = u.roundToInt() - 1; val r = (v - 1f).roundToInt().coerceIn(0, 7); if (c in 0..7) WallMaze.wall(r, c, false) else null }
    }
}

@Composable
internal fun WallMazeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { WallMazeTable(game, state, store, mode) } }

@Composable
private fun WallMazeTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<WallMazeState>(store, slot, session) { it.friend == friends && it.endless == endless && it.players in listOf(2, 4) && 1 in it.seats && (mode != BoardMode.LEVELS || it.level == level) && !WallMaze.over(it) }
    var now by remember(session) { mutableStateOf(saved ?: WallMaze.new(level, Random.nextInt(1, 1_000_000), if (friends) listOf(1, 1) else listOf(1, 2), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }; var asking by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val wallMazeJolt = remember(session) { Animatable(0f) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; fun jolt() { scope.launch { wallMazeJolt.snapTo(1f); wallMazeJolt.animateTo(0f, spring(dampingRatio = .2f, stiffness = 650f)) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val board = remember(now.moves, now.seats) { WallMaze.board(now) }; val winner = remember(now.moves, now.seats) { WallMaze.winner(now, board) }; val over = winner >= 0
    val turn = board.turn; val person = now.seats[turn] == 1 && !over; val strength = if (endless) now.strength else level
    val steps = remember(board) { WallMaze.steps(board) }

    var ghost by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    val glide = remember(session) { Animatable(1f) }; var moving by remember(session) { mutableStateOf<Triple<Int, Int, Int>?>(null) }; var busy by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<WallMazeSpace?>(null) }
    fun colour(seat: Int) = wallMazeColour(now.players, seat)
    fun name(seat: Int) = when { friends -> RaceNames[colour(seat)]; seat == 0 -> "You"; now.players == 2 -> "Computer"; else -> "Computer ${RaceNames[colour(seat)]}" }
    fun face(seat: Int) = if (now.seats[seat] == 2) computerFace(strength + seat) else if (friends) raceFace(colour(seat), 1) else 0
    fun start(next: WallMazeState) { now = next; ghost = null; hint = null; ready = false; moving = null; busy = false }

    fun commit(m: Int) {
        val seat = board.turn; val from = board.pawn[seat]; val next = WallMaze.play(now, m); if (next === now) return
        now = next; ghost = null; hint = null; busy = true
        scope.launch {
            moving = Triple(m, seat, from); glide.snapTo(0f)
            if (WallMaze.isWall(m)) { store.playClip("wall_slide.wav", 0, .55f); glide.animateTo(1f, tween(380, easing = FastOutSlowInEasing)); store.playClip("wall_set.wav", 0, .9f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                spaceNow?.let { sp -> val r = sp.wallRect(m); for (k in 0..2) sparks.burst(Offset(r.left + r.width * (.2f + .3f * k), r.top + r.height * (.2f + .3f * k)), Color(0xFFE8C9A0), sp.gap * 1.4f, 4) } }
            else { glide.animateTo(1f, tween(300, easing = LinearEasing)); store.playClip("pawn_hop_${1 + m % 2}.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            moving = null; busy = false
        }
    }
    fun touch(t: Int) {
        if (!person || busy || thinking) return
        if (!WallMaze.isWall(t)) {
            if (t in steps) { commit(t); return }
            ghost = null
            if (t == board.pawn[turn]) { store.playClip("board_lift.wav", 0, .45f); spaceNow?.let { sp -> scope.launch { word.say(if (steps.isEmpty()) "No step" else "Touch a glowing square", sp.centre(t) - Offset(0f, sp.pitch * .7f)) } } }
            else store.playClip("board_slide.wav", 0, .3f)
            return
        }
        if (ghost == t) {
            if (WallMaze.wallFits(board, t)) commit(t)
            else { store.playClip("board_slide.wav", 0, .35f); jolt(); spaceNow?.let { sp -> scope.launch { word.say(if (board.walls[turn] <= 0) "No walls left" else if (WallMaze.wallFits(board, t, false)) "Every pawn needs a way" else "Walls cannot cross", sp.wallRect(t).center) } } }
            return
        }
        ghost = t; store.playClip("tile_lift.wav", 0, .4f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    ComputerTurn(now.moves.size, !person && !over && !closed && !asking, { thinking = it }, { busy }, 480, think = { stop -> val place = now; WallMaze.think(place, if (endless) place.strength else place.level, stop) }) { m -> if (m >= 0) commit(m) }
    LaunchedEffect(over, busy) {
        if (!over || busy) { if (!over) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        val you = if (friends) null else winner == 0
        if (friends || you == true) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); spaceNow?.let { sp -> repeat(4) { sparks.burst(sp.centre(board.pawn[winner]) + Offset((it - 1.5f) * sp.pitch, 0f), RaceColors[colour(winner)], sp.pitch * .6f, 14, 1.3f) } } } else store.playClip("board_check.wav", -5, .6f)
        delay(1200)
        if (mode != BoardMode.LEVELS) { if (!friends) { now = now.copy(tally = if (you == true) now.tally.youWon() else now.tally.theyWon()); if (endless && you == true) store.updateVaultBestScore(game, WallMaze.score(now, now.strength)) }; ready = true; return@LaunchedEffect }
        closed = true
        if (you == true) store.recordVaultWin(game, WallMaze.score(now), "Through the maze!", WallMaze.stars(now)) else store.recordVaultLoss(game, "${name(winner)} got across first", "Save walls for when the computer is close to its side.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { WallMaze.hint(place) { !isActive } }; if (now == place && m >= 0) { hint = m; ghost = if (WallMaze.isWall(m)) m else null; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val tools: @Composable (Modifier, Boolean) -> Unit = { m, wide ->
        ToolGrid(m, wide,
            { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = (ghost != null || WallMaze.canUndo(now)) && !thinking && !busy && !closed) { if (ghost != null) ghost = null else start(WallMaze.undo(now).copy(tally = now.tally)); store.playClip("board_lift.wav") } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || looking, ready = person && !thinking && !busy) { store.playTap(); looking = true } },
            { ToolTile(it, Icons.Rounded.Groups, "Players", ready = !thinking && !busy) { store.playTap(); asking = true } },
            { if (friends) FriendsTool(it, store, game.id, mode) else EndlessTool(it, store, game.id, endless, ready = !thinking) })
    }
    val strip: @Composable (Modifier, Boolean) -> Unit = { m, _ ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (seat in 0 until now.players) WallMazeChip(Modifier.weight(1f), face(seat), if (now.players > 2) (if (seat == 0 && !friends) "You" else RaceNames[colour(seat)]) else name(seat), board.walls[seat], WallMaze.distance(board, seat), RaceColors[colour(seat)], seat == turn && !over, over && winner == seat) }
    }
    val status: @Composable (Modifier, Boolean) -> Unit = { m, wide ->
        val line = when {
            over -> if (name(winner) == "You") "You got across first!" else "Got across first"
            !person -> "Thinking"
            looking -> "Looking for a hint"
            ghost != null -> if (WallMaze.wallFits(board, ghost!!)) "Touch the wall again to place it" else "That wall does not fit"
            mode == BoardMode.LEVELS -> "Level $level · cross first"
            board.walls[turn] > 0 -> "Step, or touch a groove for a wall"
            else -> "Step to a glowing square"
        }
        val who = if (over) winner else turn
        SeatCard(m, face(who), name(who), line, !over, if (over) Mood.HAPPY else Mood.CALM, thinking, swatch = { drawCircle(RaceColors[colour(who)], size.width * .45f); drawCircle(Color.White, size.width * .45f, style = Stroke(size.width * .1f)) }, face = if (wide) 46.dp else 40.dp)
    }
    BoardTable(strip, status, tools) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val sp = remember(side) { WallMazeSpace(side.toFloat()) }; SideEffect { spaceNow = sp }
            val art = remember(side, now.players) { boardPicture(side, side, density) { drawWallMazeBoard(sp, now.players) } }; val pawns = remember(side) { RacePawns(sp.cell * .9f, density) }
            val pulse = rememberPulse(true); val go by rememberUpdatedState({ t: Int -> touch(t) })
            Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = wallMazeJolt.value * 7.dp.toPx() }.semantics { contentDescription = "Wall board. " + if (over) "${name(winner)} wins." else "${name(turn)} to play, ${WallMaze.distance(board, turn)} steps from the far side, ${board.walls[turn]} walls left." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); val t0 = sp.hit(down.position) ?: return@awaitEachGesture; down.consume(); var last = t0
                        // Dragging a wall slides its ghost along the grooves.
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                            if (WallMaze.isWall(t0) && (ch.position - down.position).getDistance() > sp.pitch * .3f) { val t = sp.hit(ch.position); if (t != null && WallMaze.isWall(t) && WallMaze.wallFlat(t) == WallMaze.wallFlat(t0) && t != ghost) { ghost = t; last = -1 } }
                            if (ch.changedToUp() || !ch.pressed) break }
                        if (last >= 0) go(last)
                    }
                }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.frame, sp.frame); drawImage(art)
                val q = pulse(); val mv = moving
                if (person && !busy) for (sq in steps) { val r = sp.square(sq); drawRoundRect(RaceColors[colour(turn)].copy(alpha = .16f + .12f * q), r.topLeft, r.size, CornerRadius(sp.cell * .12f)); drawCircle(Color.White.copy(alpha = .75f), sp.cell * .16f, r.center); drawCircle(RaceColors[colour(turn)], sp.cell * .16f, r.center, style = Stroke(sp.cell * .05f)) }
                // Walls.
                for (i in 0 until 64) for (flat in listOf(true, false)) { val m = WallMaze.wall(i / 8, i % 8, flat); if (!(if (flat) board.flat[i] else board.stand[i])) continue
                    if (mv != null && mv.first == m && glide.value < 1f) { val k = glide.value; val r = sp.wallRect(m); drawWallMazeBar(r.translate(0f, -(1 - k) * sp.pitch * 1.2f), 1f + (1 - k) * .6f, k) } else drawWallMazeBar(sp.wallRect(m)) }
                ghost?.let { g -> val fits = WallMaze.wallFits(board, g); val r = sp.wallRect(g); val h = hint == g
                    drawRoundRect((if (h) Color(0xFFFFC93C) else if (fits) Color(0xFF3FCF7A) else Color(0xFFE5484D)).copy(alpha = .6f + .25f * q), r.topLeft - Offset(sp.gap * .3f, sp.gap * .3f), Size(r.width + sp.gap * .6f, r.height + sp.gap * .6f), CornerRadius(sp.gap * .6f))
                    drawWallMazeBar(r, 1f, .85f) }
                with(pawns) { for (seat in 0 until now.players) {
                    var at = sp.centre(board.pawn[seat]); var lift = 0f
                    if (mv != null && mv.second == seat && !WallMaze.isWall(mv.first) && glide.value < 1f) { at = boardGlide(sp.centre(mv.third), sp.centre(mv.first), glide.value); lift = liftAt(glide.value) * .6f }
                    if (seat == turn && person && !over) drawCircle(SafeBrush.radialGradient(listOf(RaceColors[colour(seat)].copy(alpha = .45f * (.6f + .4f * q)), Color.Transparent), at, sp.cell * .8f), sp.cell * .8f, at)
                    pawn(colour(seat), at - Offset(0f, sp.cell * .14f), lift = lift) } }
                hint?.let { m -> if (!WallMaze.isWall(m)) { val r = sp.square(m); drawRoundRect(Color(0xFFFFC93C), r.topLeft, r.size, CornerRadius(sp.cell * .12f), style = Stroke(sp.gap * .5f + sp.gap * .2f * q)) } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            RoundCard(ready && over && !closed, face(winner.coerceAtLeast(0)), if (friends || winner == 0) Mood.HAPPY else Mood.CALM, if (!friends && winner == 0) "You win!" else "${name(winner.coerceAtLeast(0))} wins!",
                if (friends) "Across the board first." else "Walls left: ${board.walls[0]}", if (friends) null else now.tally, "You" to "Computer", "Next game") {
                store.playTap(); start(WallMaze.next(now, if (friends) null else winner == 0, Random.nextInt(1, 1_000_000)))
            }
        }
    }
    if (asking) WallMazePlayers(now.seats, friends, { asking = false }) { seats -> store.playTap(); asking = false; start(WallMaze.new(level, Random.nextInt(1, 1_000_000), seats, endless, friends, now.strength).copy(tally = now.tally)) }
}

/** A wall: a bar of dark walnut standing in its groove, lit from above. */
private fun DrawScope.drawWallMazeBar(r: Rect, k: Float = 1f, alpha: Float = 1f) {
    // A rounded honey-wood rod, lit across its width, outlined so it stands out from grooves and tiles alike.
    val c = r.center; val flat = r.width > r.height; val w = r.width * k * (if (flat) 1f else 1.45f); val h = r.height * k * (if (flat) 1.45f else 1f)
    val rr = Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2); val thin = minOf(w, h); val rad = CornerRadius(thin * .45f)
    drawRoundRect(Color.Black.copy(alpha = .38f * alpha), rr.topLeft + Offset(thin * .18f, thin * .32f), rr.size, rad)
    val across = if (flat) Brush.verticalGradient(listOf(WallMazeBar.light, WallMazeBar.mid, WallMazeBar.dark), rr.top, rr.bottom) else Brush.horizontalGradient(listOf(WallMazeBar.light, WallMazeBar.mid, WallMazeBar.dark), rr.left, rr.right)
    drawRoundRect(across, rr.topLeft, rr.size, rad, alpha = alpha)
    // Grain lines along the rod.
    for (g in 1..2) { val f = g / 3f; if (flat) drawLine(WallMazeBar.dark.copy(alpha = .25f * alpha), Offset(rr.left + thin * .5f, rr.top + rr.height * f), Offset(rr.right - thin * .5f, rr.top + rr.height * f), thin * .05f) else drawLine(WallMazeBar.dark.copy(alpha = .25f * alpha), Offset(rr.left + rr.width * f, rr.top + thin * .5f), Offset(rr.left + rr.width * f, rr.bottom - thin * .5f), thin * .05f) }
    val shine = if (flat) Rect(rr.left + thin * .4f, rr.top + thin * .14f, rr.right - thin * .4f, rr.top + thin * .3f) else Rect(rr.left + thin * .14f, rr.top + thin * .4f, rr.left + thin * .3f, rr.bottom - thin * .4f)
    drawRoundRect(Color.White.copy(alpha = .55f * alpha), shine.topLeft, shine.size, CornerRadius(thin * .1f))
    drawRoundRect(Color(0xFF3A1E0C).copy(alpha = .85f * alpha), rr.topLeft, rr.size, rad, style = Stroke(thin * .09f))
}

/** A tray of oak with raised maple squares; each goal side carries a strip of its player's colour. */
private fun DrawScope.drawWallMazeBoard(sp: WallMazeSpace, players: Int) {
    val w = size.width
    drawWoodFrame(Rect(0f, 0f, w, w), sp.frame, Woods.Oak, sp.frame * .6f, brass = false)
    val inner = Rect(sp.frame, sp.frame, w - sp.frame, w - sp.frame)
    drawRect(Brush.linearGradient(listOf(Color(0xFF4A2A14), Color(0xFF2C170A)), inner.topLeft, inner.bottomRight), inner.topLeft, inner.size)
    for (seat in 0 until players) { val col = RaceColors[wallMazeColour(players, seat)].copy(alpha = .75f); val t = sp.frame * .55f
        when (WallMaze.side(players, seat)) { 0 -> drawRect(col, Offset(sp.frame, sp.frame - t), Size(inner.width, t)); 2 -> drawRect(col, Offset(sp.frame, w - sp.frame), Size(inner.width, t)); 1 -> drawRect(col, Offset(w - sp.frame, sp.frame), Size(t, inner.height)); else -> drawRect(col, Offset(sp.frame - t, sp.frame), Size(t, inner.height)) } }
    for (sq in 0 until 81) { val r = sp.square(sq); val rad = CornerRadius(sp.cell * .12f)
        drawRoundRect(Color.Black.copy(alpha = .35f), r.topLeft + Offset(sp.gap * .12f, sp.gap * .2f), r.size, rad)
        wallMazeClipRound(r, rad) { drawWood(r, WallMazeTile, sq * 7 + 3, along = sq % 2 == 0, fine = .5f, strong = .2f) }
        drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent, Color.Black.copy(alpha = .18f)), r.topLeft, r.bottomRight), r.topLeft, r.size, rad, style = Stroke(sp.cell * .05f))
        val goalOf = (0 until players).firstOrNull { WallMaze.atGoal(players, it, sq) }
        if (goalOf != null && players == 2) drawRoundRect(RaceColors[wallMazeColour(players, goalOf)].copy(alpha = .10f), r.topLeft, r.size, rad) }
}
private inline fun DrawScope.wallMazeClipRound(r: Rect, rad: CornerRadius, block: DrawScope.() -> Unit) = clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, rad)) }, block = block)

@Composable
private fun WallMazeChip(modifier: Modifier, who: Int, name: String, walls: Int, steps: Int, color: Color, turn: Boolean, won: Boolean) {
    val glow by animateFloatAsState(if (turn) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow))
    Surface(modifier.height(50.dp).semantics { contentDescription = "$name, $walls walls, $steps steps to go${if (turn) ", playing now" else ""}" }, shape = RoundedCornerShape(16.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = if (turn) 8.dp else 3.dp, border = BorderStroke((1.2f + 1.6f * glow).dp, lerp(Look.Edge, Look.Honey, glow))) {
        Row(Modifier.padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(Modifier.size(32.dp)) { if (glow > .01f) drawCircle(SafeBrush.radialGradient(listOf(Look.Honey.copy(alpha = .8f * glow), Color.Transparent), center, size.width * .64f), size.width * .64f); drawFace(who, center, size.width * .44f, if (won) Mood.HAPPY else Mood.CALM); drawCircle(color, size.width * .14f, Offset(size.width * .85f, size.height * .85f)); drawCircle(Color.White, size.width * .14f, Offset(size.width * .85f, size.height * .85f), style = Stroke(size.width * .04f)) }
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(width = 14.dp, height = 14.dp)) { drawWallMazeBar(Rect(size.width * .38f, 0f, size.width * .62f, size.height)) }
                    Text("$walls", fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Text("  $steps to go", fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Two or four players; with friends, each colour a person or the computer. */
@Composable
private fun WallMazePlayers(start: List<Int>, friends: Boolean, onClose: () -> Unit, onStart: (List<Int>) -> Unit) {
    var count by remember { mutableStateOf(start.size) }; var kinds by remember { mutableStateOf(List(4) { start.getOrElse(it) { if (friends) 1 else 2 } }) }
    val seats = if (friends) kinds.take(count) else listOf(1) + List(count - 1) { 2 }
    androidx.compose.ui.window.Popup(alignment = Alignment.Center, onDismissRequest = onClose, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 360.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Who is playing?", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(4.dp)) { for (n in listOf(2, 4)) Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (count == n) Look.Plum else Color.Transparent).clickable { count = n }.padding(vertical = 9.dp).semantics { contentDescription = "$n players" }, contentAlignment = Alignment.Center) { Text("$n players", fontSize = 15.sp, fontWeight = FontWeight.Black, color = if (count == n) Color.White else Look.Ink) } }
                if (friends) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (s in 0 until count) { val v = kinds[s]; val col = wallMazeColour(count, s)
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).clickable(onClickLabel = "Change") { kinds = kinds.mapIndexed { i, x -> if (i == s) 3 - x else x } }.padding(vertical = 7.dp).semantics { contentDescription = "${RaceNames[col]}: ${if (v == 1) "Person" else "Computer"}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(28.dp)) { drawCircle(RaceColors[col], size.width * .45f) }
                        Text(RaceNames[col], fontSize = 13.sp, fontWeight = FontWeight.Black); Text(if (v == 1) "Person" else "Computer", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.Accent)
                    } } }
                val fit = 1 in seats
                Text(if (!fit) "At least one person is needed" else if (count == 2) "Ten walls each." else "Five walls each; the first across wins.", fontSize = 13.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton("Start", Modifier.fillMaxWidth(), height = 50.dp) { if (fit) onStart(seats) }
                LookButton("Keep playing", Modifier.fillMaxWidth(), quiet = true, height = 44.dp) { onClose() }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun wallMazeSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private object WallMazeArt { private var key = -1; private var img: ImageBitmap? = null; fun of(s: Int, d: androidx.compose.ui.unit.Density, sp: WallMazeSpace): ImageBitmap { if (key != s || img == null) { img = boardPicture(s, s, d) { drawWallMazeBoard(sp, 2) }; key = s }; return img!! } }
private fun DrawScope.wallMazeScene(pawnsAt: List<Int>, walls: List<Int>, extra: DrawScope.(WallMazeSpace, RacePawns) -> Unit = { _, _ -> }) {
    val s = minOf(size.width, size.height) * .9f; val o = Offset((size.width - s) / 2, (size.height - s) / 2); val sp = WallMazeSpace(s)
    translate(o.x, o.y) {
        drawBoardShadow(Rect(0f, 0f, s, s), sp.frame, sp.frame); drawImage(WallMazeArt.of(s.toInt(), this, sp))
        for (m in walls) drawWallMazeBar(sp.wallRect(m)); val pawns = RacePawns(sp.cell * .9f, this)
        extra(sp, pawns); with(pawns) { for ((seat, sq) in pawnsAt.withIndex()) if (sq >= 0) pawn(listOf(0, 3)[seat], sp.centre(sq) - Offset(0f, sp.cell * .14f)) }
    }
}

internal val WallMazeCover: DrawScope.(TextMeasurer) -> Unit = {
    wallMazeScene(listOf(58, 22), listOf(WallMaze.wall(4, 3, true), WallMaze.wall(1, 2, false), WallMaze.wall(5, 5, false), WallMaze.wall(2, 5, true), WallMaze.wall(6, 1, true)))
}

internal val WallMazeGuide = listOf(
    GuidePage("Cross the board", "Be first to bring your pawn to the far side.", 3.8f) { t, _ ->
        val k = wallMazeSwell(t, .5f, 3f); val row = 8 - (k * 8).toInt()
        wallMazeScene(listOf(row * 9 + 4, 4), emptyList()) { sp, _ -> val r = sp.square(4); drawRoundRect(Color(0xFFE23D4B).copy(alpha = .25f), Offset(sp.m, r.top), Size(sp.pitch * 9, r.height), CornerRadius(sp.cell * .1f)) }
    },
    GuidePage("Step or jump", "Move one square. A pawn in the way can be jumped.", 4f) { t, _ ->
        val k = wallMazeSwell(t, 1f, 1.6f); val hop = wallMazeSwell(t, 2f, 2.8f)
        wallMazeScene(listOf(-1, 31), emptyList()) { sp, pawns -> val a = sp.centre(49); val b = sp.centre(40); val c = sp.centre(22)
            val at = if (t < 2f) boardGlide(a, b, k) else boardGlide(b, c, hop); val lift = if (t < 2f) liftAt(k) * .5f else liftAt(hop) * 1.3f
            with(pawns) { pawn(0, at - Offset(0f, sp.cell * .14f), lift = lift) } }
    },
    GuidePage("Place a wall", "Touch a groove, then touch the wall again to set it.", 4.2f) { t, _ ->
        val m = WallMaze.wall(2, 3, true); val k = wallMazeSwell(t, 1.8f, 2.2f)
        wallMazeScene(listOf(67, 31), emptyList()) { sp, _ -> val r = sp.wallRect(m)
            if (t in .6f..1.8f) { drawRoundRect(Color(0xFF7BE0A0).copy(alpha = .55f), r.topLeft - Offset(sp.gap * .3f, sp.gap * .3f), Size(r.width + sp.gap * .6f, r.height + sp.gap * .6f), CornerRadius(sp.gap * .6f)); drawWallMazeBar(r, 1f, .75f) }
            if (t > 1.8f) drawWallMazeBar(r.translate(0f, -(1 - k) * sp.pitch), 1f + (1 - k) * .5f, k)
            drawFinger(r.center + Offset(0f, sp.gap), sp.cell * 1.6f, 1f - wallMazeSwell(t, 2.4f, 2.8f), pressed = t in .5f..0.8f || t in 1.6f..1.9f) }
    },
    GuidePage("Never close the way", "Walls may slow a pawn but every pawn must keep a way through.", 4f) { t, _ ->
        val walls = listOf(WallMaze.wall(3, 0, true), WallMaze.wall(3, 2, true), WallMaze.wall(3, 4, true), WallMaze.wall(3, 6, false))
        wallMazeScene(listOf(67, 13), walls) { sp, _ -> val bad = WallMaze.wall(3, 6, true); val r = sp.wallRect(bad); val q = .5f + .5f * kotlin.math.sin(t * 6f)
            drawRoundRect(Color(0xFFE5484D).copy(alpha = .4f + .25f * q), r.topLeft - Offset(sp.gap * .3f, sp.gap * .3f), Size(r.width + sp.gap * .6f, r.height + sp.gap * .6f), CornerRadius(sp.gap * .6f)); drawWallMazeBar(r, 1f, .6f) }
    }
)
