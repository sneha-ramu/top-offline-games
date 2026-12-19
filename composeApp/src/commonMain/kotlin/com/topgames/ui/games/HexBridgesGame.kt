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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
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
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val HexBridgesNames = "Red" to "Blue"
private val HexBridgesInk = listOf(Color(0xFFE5483E), Color(0xFF2F7BEA))
private const val HexBridgesRoot3 = 1.7320508f
private const val HexBridgesFrame = 1.2f
/** The board's size in hex radii, flat. */
private fun hexBridgesWide(n: Int) = 1.5f * HexBridgesRoot3 * (n - 1 + 2 * HexBridgesFrame)
private fun hexBridgesHigh(n: Int) = 1.5f * (n - 1 + 2 * HexBridgesFrame)

/**
 * Where everything sits. Cells are laid out in a rhombus; on a tall screen the whole board is mirrored across its diagonal so it stands upright.
 * In the flat layout red's edges are the top and bottom, blue's the left and right.
 */
private class HexBridgesSpace(val n: Int, w: Float, h: Float, val tall: Boolean) {
    val r: Float; val origin: Offset
    init {
        val sw0 = hexBridgesWide(n); val sh0 = hexBridgesHigh(n); val sw = if (tall) sh0 else sw0; val sh = if (tall) sw0 else sh0
        r = min(w / sw, h / sh); origin = Offset((w - sw * r) / 2, (h - sh * r) / 2)
    }
    /** A point in the flat frame, in units of the radius, measured from the first cell's corner area. */
    fun at(x: Float, y: Float): Offset = if (tall) origin + Offset(y * r, x * r) else origin + Offset(x * r, y * r)
    /** The flat-frame point of a (possibly fractional) row and column. */
    fun flat(row: Float, col: Float) = Offset((col + row * .5f + 1.5f * HexBridgesFrame) * HexBridgesRoot3, (row + HexBridgesFrame) * 1.5f)
    /** Corner [i] (top left, top right, bottom right, bottom left in the flat layout) of the diamond grown by [o] cells. */
    fun corner(o: Float, i: Int): Offset { val e = n - 1f; return when (i) { 0 -> spot(-o, -o); 1 -> spot(-o, e + o); 2 -> spot(e + o, e + o); else -> spot(e + o, -o) } }
    fun mid(c: Int): Offset { val f = flat((c / n).toFloat(), (c % n).toFloat()); return at(f.x, f.y) }
    fun spot(row: Float, col: Float): Offset { val f = flat(row, col); return at(f.x, f.y) }
    fun corners(c: Int, k: Float = 1f): List<Offset> { val f = flat((c / n).toFloat(), (c % n).toFloat()); return (0 until 6).map { i -> val a = (60f * i - 30f) * PI.toFloat() / 180f; at(f.x + cos(a) * k, f.y + sin(a) * k) } }
    fun cellAt(o: Offset): Int? { var best: Int? = null; var d = Float.MAX_VALUE; for (c in 0 until n * n) { val dd = (mid(c) - o).getDistance(); if (dd < d) { d = dd; best = c } }; return if (d < r * .95f) best else null }
}

private fun hexBridgesPath(points: List<Offset>) = Path().apply { moveTo(points[0].x, points[0].y); for (p in points.drop(1)) lineTo(p.x, p.y); close() }

/** The board: a walnut frame cut in a diamond, red and blue enamel edges, and pale stone cells set into it. */
private fun DrawScope.drawHexBridgesBoard(sp: HexBridgesSpace) {
    val outer = (0..3).map { sp.corner(HexBridgesFrame, it) }; val frame = hexBridgesPath(outer)
    drawPath(frame, Brush.linearGradient(listOf(Color(0xFF7A4B2A), Color(0xFF4A2B17), Color(0xFF6E4429)), outer[0], outer[2]))
    val grain = kotlin.random.Random(5); repeat(70) { val a = outer[0] + (outer[1] - outer[0]) * grain.nextFloat() + (outer[3] - outer[0]) * grain.nextFloat(); drawLine(Color(0xFF2A160B).copy(alpha = .10f), a, a + Offset(sp.r * (1f + grain.nextFloat() * 3f), sp.r * .12f), sp.r * .05f) }
    drawPath(frame, Color(0xFF2A160B), style = Stroke(sp.r * .08f, join = StrokeJoin.Round))
    drawPath(hexBridgesPath((0..3).map { sp.corner(HexBridgesFrame - .08f, it) }), Color(0xFFC9925A).copy(alpha = .35f), style = Stroke(sp.r * .04f, join = StrokeJoin.Round))
    // Enamel edges: red along the first and last rows, blue along the first and last columns.
    fun band(i: Int, col: Color) { val j = (i + 1) % 4; val a = sp.corner(1f, i); val b = sp.corner(1f, j); val p = hexBridgesPath(listOf(a, b, sp.corner(.68f, j), sp.corner(.68f, i)))
        drawPath(p, Brush.linearGradient(listOf(lerp(col, Color.White, .22f), col, lerp(col, Color.Black, .2f)), a, b)); drawPath(p, lerp(col, Color.Black, .5f).copy(alpha = .5f), style = Stroke(sp.r * .03f, join = StrokeJoin.Round)) }
    band(0, HexBridgesInk[0]); band(2, HexBridgesInk[0]); band(1, HexBridgesInk[1]); band(3, HexBridgesInk[1])
    // The middle under the cells, darker so the gaps read as grooves.
    drawPath(hexBridgesPath((0..3).map { sp.corner(.68f, it) }), Color(0xFF3A2414))
    for (cell in 0 until sp.n * sp.n) {
        val m = sp.mid(cell); val hx = hexBridgesPath(sp.corners(cell, .93f))
        drawPath(hx, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF4EBDA), Color(0xFFE2D3B8), Color(0xFFC9B48F)), m - Offset(sp.r * .3f, sp.r * .35f), sp.r * 1.25f))
        drawPath(hx, Color(0xFF8C7350).copy(alpha = .55f), style = Stroke(sp.r * .045f))
        drawPath(hexBridgesPath(sp.corners(cell, .78f)), Color.White.copy(alpha = .14f), style = Stroke(sp.r * .03f))
    }
}
/** A glossy glass stone. */
private fun DrawScope.drawHexBridgesStone(at: Offset, r: Float, side: Int, alpha: Float = 1f) {
    val col = HexBridgesInk[side]
    drawCircle(Color.Black.copy(alpha = .3f * alpha), r * 1.0f, at + Offset(r * .1f, r * .16f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .45f), col, lerp(col, Color.Black, .45f)), at - Offset(r * .35f, r * .4f), r * 1.5f), r, at, alpha = alpha)
    drawCircle(lerp(col, Color.Black, .5f).copy(alpha = .6f * alpha), r, at, style = Stroke(r * .07f))
    drawOval(Color.White.copy(alpha = .55f * alpha), at - Offset(r * .55f, r * .62f), androidx.compose.ui.geometry.Size(r * .62f, r * .36f))
}

@Composable
internal fun HexBridgesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { HexBridgesTable(game, state, store, mode) } }

@Composable
private fun HexBridgesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HexBridgesState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: HexBridges.new(level, Random.nextInt(1, 1_000_000), endless, friends, strength = level)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now) { HexBridges.board(now) }; val win = board.winner(); val over = win >= 0
    val me = HexBridges.personSide(now); val mine = friends || board.turn == me
    val winner: Boolean? = if (over) win == 0 else null
    val line = remember(now) { if (over) HexBridges.path(board, win) else null }
    val canSwap = HexBridges.canSwap(now) && !over

    val drop = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; var busy by remember(session) { mutableStateOf(false) }
    var press by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<HexBridgesSpace?>(null) }
    fun start(next: HexBridgesState) { if (now.moves.isNotEmpty()) store.playClip("seed_scoop.wav", -6, .5f); now = next; hint = null; press = null; ready = false; scope.launch { glow.snapTo(0f) } }

    fun play(c: Int) {
        if (c != HexBridges.SWAP && board.cells[c] >= 0) return
        var next = HexBridges.play(now, c); val nb = HexBridges.board(next); val w = nb.winner()
        if (w >= 0 && mode != BoardMode.LEVELS) {
            val won = w == me
            next = next.copy(tally = if (friends) (if (w == 0) next.tally.youWon() else next.tally.theyWon()) else if (won) next.tally.youWon() else next.tally.theyWon())
            if (endless && won) store.updateVaultBestScore(game, HexBridges.score(next, next.strength))
        }
        now = next; hint = null; press = null; busy = true
        scope.launch {
            try {
                drop.snapTo(0f)
                launch { delay(120); if (c == HexBridges.SWAP) store.playClip("tile_set.wav", 0, .7f) else store.playClip("glass_clink_chime.wav", Random.nextInt(-3, 2), .45f); store.playClip("go_stone_slate.wav", Random.nextInt(-2, 3), .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                drop.animateTo(1f, tween(240, easing = LinearEasing))
                if (w >= 0) { val path = HexBridges.path(nb, w).orEmpty(); glow.snapTo(0f); spaceNow?.let { sp -> scope.launch { for ((i, q) in path.reversed().withIndex()) { sparks.burst(sp.mid(q), Color(0xFFFFD45E), sp.r, 6); if (i % 2 == 0) store.playClip("disc_flip_${1 + i % 3}.wav", i, .4f); delay(55) } } }
                    glow.animateTo(1f, tween(900)) }
            } finally { busy = false }
        }
    }
    ComputerTurn(now.moves, !mine && !over && !closed, { thinking = it }, { busy }, 600, think = { stop -> val place = now; HexBridges.think(place, if (endless) place.strength else place.level, stop) }) { c -> if (c == HexBridges.SWAP || board.cells[c] < 0) play(c) }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        delay(100); while (busy) delay(30)
        if (friends || winner == (me == 0)) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f)
        delay(1500)
        if (mode != BoardMode.LEVELS) { ready = true; return@LaunchedEffect }
        closed = true
        if (win == me) store.recordVaultWin(game, HexBridges.score(now), "You joined your sides in ${HexBridges.movers(now).count { it == me }} stones", HexBridges.stars(now))
        else store.recordVaultLoss(game, "The computer joined its sides", "Two stones with two empty cells between them are a bridge: they cannot be cut apart.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { HexBridges.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val strength = if (endless) now.strength else level
    val free by rememberUpdatedState(mine && !over && !thinking && !busy); val go by rememberUpdatedState({ c: Int -> play(c) }); val cells by rememberUpdatedState(board.cells)
    val youRed = now.youRed || friends
    DuelTable(game, state, store, mode, strength, HexBridgesNames, youRed, if (over) null else board.turn == 0,
        line = { first -> val side = if (first) 0 else 1
            duelLine(when {
                over -> if (win == side) "Joined!" else "Good game"
                now.moves.isEmpty() && side == 0 && !friends && board.turn != me -> null
                now.moves.isEmpty() -> if (side == 0) (if (friends || me == 0) "Join top and bottom" else null) else if (friends || me == 1) "Join left and right" else null
                canSwap && side == 1 && (friends || me == 1) -> "Play, or swap"
                now.moves.lastOrNull() == HexBridges.SWAP && side == 1 -> "Swapped!"
                else -> null }, mode, first == youRed, board.turn == side, looking, null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = HexBridges.canUndo(now) && !thinking && !closed && !busy && (!over || !ready), onUndo = { now = HexBridges.undo(now); hint = null; store.playClip("board_lift.wav"); scope.launch { glow.snapTo(0f) } },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = null, pickSide = !friends,
        askLine = "The stones will be cleared away.",
        onAgain = { first -> start(HexBridges.new(level, Random.nextInt(1, 1_000_000), endless, friends, now.swapRule, now.strength).copy(youRed = friends || first, tally = now.tally)) },
        ratio = { wide -> val n = now.size; if (wide) hexBridgesWide(n) / hexBridgesHigh(n) else hexBridgesHigh(n) / hexBridgesWide(n) },
        swatch = { first -> { drawHexBridgesStone(center, size.width * .42f, if (first) 0 else 1) } }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val density = LocalDensity.current; val n = now.size
            val sp = remember(w, h, n) { HexBridgesSpace(n, w.toFloat(), h.toFloat(), h > w) }; SideEffect { spaceNow = sp }
            val wood = remember(sp) { boardPicture(w, h, density) { drawHexBridgesBoard(sp) } }
            val pulse = rememberPulse(hint != null || canSwap)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Hex Bridges board, $n by $n. Red joins ${if (sp.tall) "left and right" else "top and bottom"}, blue joins ${if (sp.tall) "top and bottom" else "left and right"}. ${if (over) (if (win == 0) "Red" else "Blue") + " has won" else (if (board.turn == 0) "Red" else "Blue") + " to play"}." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; down.consume()
                        fun pick(o: Offset) = sp.cellAt(o)?.takeIf { cells[it] < 0 }
                        press = pick(down.position); if (press != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val p = pick(ch.position); if (p != press) { press = p; if (p != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (ch.changedToUp() || !ch.pressed) break }
                        val c = press; press = null; if (c != null && free) go(c)
                    }
                }) {
                drawImage(wood); val q = pulse(); val r = sp.r * .66f
                val last = now.moves.lastOrNull()
                // Links between touching stones of one colour: the bridges that grow into a path.
                for (c in 0 until n * n) { val s = board.cells[c]; if (s < 0) continue; for (m in HexBridges.neighbours(n)[c]) if (m > c && board.cells[m] == s) {
                    val k = if (last == c || last == m) drop.value else 1f; val a = sp.mid(c); val b = sp.mid(m)
                    drawLine(lerp(HexBridgesInk[s], Color.Black, .35f).copy(alpha = .9f * k), a, b, sp.r * .36f, StrokeCap.Round); drawLine(lerp(HexBridgesInk[s], Color.White, .2f).copy(alpha = .9f * k), a, b, sp.r * .2f, StrokeCap.Round) } }
                line?.let { path -> val g = glow.value; for (i in 0 until path.size - 1) { val a = sp.mid(path[i]); val b = sp.mid(path[i + 1]); drawLine(Color(0xFFFFE07A).copy(alpha = .55f * g), a, b, sp.r * .7f, StrokeCap.Round) } }
                for (c in 0 until n * n) { val s = board.cells[c]; if (s < 0) continue
                    val k = if (c == last || (last == HexBridges.SWAP && now.moves.size == 2)) drop.value else 1f; val lift = (1 - k) * sp.r * .9f
                    drawHexBridgesStone(sp.mid(c) - Offset(0f, lift), r * (1f + .25f * (1 - k)), s, k.coerceIn(.3f, 1f))
                    if (c == last && !over) drawCircle(Color.White.copy(alpha = .85f), r * .18f, sp.mid(c)) }
                if (last == HexBridges.SWAP) { val c = board.cells.indexOfFirst { it == 1 }; if (c >= 0) drawCircle(Color.White.copy(alpha = .85f), r * .18f, sp.mid(c)) }
                press?.let { c -> drawHexBridgesStone(sp.mid(c), r, board.turn, .45f) }
                hint?.let { c -> if (c == HexBridges.SWAP) return@let; val m = sp.mid(c); drawPath(hexBridgesPath(sp.corners(c, .86f + .05f * q)), Color(0xFF5A3200).copy(alpha = .5f), style = Stroke(sp.r * .2f)); drawPath(hexBridgesPath(sp.corners(c, .86f + .05f * q)), Color(0xFFFFC93C), style = Stroke(sp.r * .12f)); drawCircle(Color(0xFFFFC93C).copy(alpha = .3f), r * .5f, m) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            // Before the first stone: the swap rule can be switched on. After red's first stone: blue may swap.
            val showRule = now.moves.isEmpty() && !over
            val swapNow = canSwap && free
            if (showRule || swapNow) Box(Modifier.align(Alignment.BottomStart).padding(6.dp)) /* the empty corner beside the slanted board */ {
                if (swapNow) LookButton(if (hint == HexBridges.SWAP) "Swap (good idea)" else "Swap", Modifier.width(if (sp.tall) 200.dp else 160.dp), height = 44.dp) { store.playTap(); go(HexBridges.SWAP) }
                else {
                    val large = LocalDensity.current.fontScale > 1.15f
                    val action = if (now.swapRule) "Swap rule: on" else "Swap rule: off"
                    val short = if (now.swapRule) "Swap on" else "Swap off"
                    LookButton(if (large) short else action,
                        Modifier.width(if (sp.tall) 200.dp else 160.dp).semantics { contentDescription = action },
                        quiet = !now.swapRule, height = 40.dp
                    ) { store.playTap(); now = now.copy(swapRule = !now.swapRule) }
                }
            }
            DuelRound(ready && over && !closed, mode, strength, HexBridgesNames, youRed, winner, if (win >= 0) "${if (win == 0) "Red" else "Blue"} joined in ${HexBridges.movers(now).count { it == win }} stones" else "", now.tally) {
                store.playTap(); val up = if (win == me) 1 else -1
                start(HexBridges.new(level, Random.nextInt(1, 1_000_000), endless, friends, now.swapRule, (now.strength + if (endless) up else 0).coerceAtLeast(1)).copy(youRed = if (friends) true else !now.youRed, tally = now.tally))
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.hexBridgesMini(n: Int, stones: Map<Int, Int>, k: Float = 1f, links: Boolean = true): HexBridgesSpace {
    val sp = HexBridgesSpace(n, size.width, size.height, false); drawHexBridgesBoard(sp)
    if (links) for ((c, s) in stones) for (m in HexBridges.neighbours(n)[c]) if (m > c && stones[m] == s) { drawLine(lerp(HexBridgesInk[s], Color.Black, .35f), sp.mid(c), sp.mid(m), sp.r * .36f, StrokeCap.Round); drawLine(lerp(HexBridgesInk[s], Color.White, .2f), sp.mid(c), sp.mid(m), sp.r * .2f, StrokeCap.Round) }
    for ((c, s) in stones) drawHexBridgesStone(sp.mid(c), sp.r * .66f * k, s)
    return sp
}

internal val HexBridgesCover: DrawScope.(TextMeasurer) -> Unit = {
    // A little smaller than the card, so the frame does not touch its edges.
    val n = 5; scale(.86f) { hexBridgesMini(n, mapOf(2 to 0, 7 to 0, 11 to 0, 16 to 0, 21 to 0, 10 to 1, 6 to 1, 13 to 1, 14 to 1, 18 to 1)) }
}
private fun hexBridgesSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

internal val HexBridgesGuide = listOf(
    GuidePage("Join your sides", "Red joins the two red edges, blue the two blue edges. Take turns placing one stone on any empty cell.", 4f) { t, _ ->
        val n = 5; val seq = listOf(2, 7, 12, 16, 21); val shown = (t / .6f).toInt().coerceIn(0, seq.size)
        val sp = hexBridgesMini(n, seq.take(shown).associateWith { 0 } + mapOf(11 to 1, 13 to 1))
        if (shown == seq.size) for (i in 0 until seq.size - 1) drawLine(Color(0xFFFFE07A).copy(alpha = .55f * hexBridgesSwell(t, 3f, 3.5f)), sp.mid(seq[i]), sp.mid(seq[i + 1]), sp.r * .7f, StrokeCap.Round)
    },
    GuidePage("Bridges", "Two stones with two empty cells between them cannot be cut: if your rival takes one cell, take the other.", 4f) { t, _ ->
        val n = 5; val stones = mutableMapOf(6 to 0, 12 to 0); if (t > 1.4f) stones[11] = 1; if (t > 2.4f) stones[7] = 0
        val sp = hexBridgesMini(n, stones)
        if (t < 1.4f) for (c in listOf(7, 11)) drawPath(hexBridgesPath(sp.corners(c, .82f)), Color(0xFFFFC93C).copy(alpha = .5f + .4f * sin(t * 7f)), style = Stroke(sp.r * .12f))
        if (t in 1.8f..2.6f) drawFinger(sp.mid(7) + Offset(sp.r * .3f, sp.r * .4f), sp.r * 1.8f, 1f, pressed = t > 2.2f)
    },
    GuidePage("No draws", "The board always fills with a winner: blocking your rival is the same as building your own path.", 3.6f) { t, _ ->
        val n = 5; val all = (0 until 25).associateWith { c -> val r = c / 5; val q = c % 5; if ((r * 3 + q * 7 + (if (q == 2) 0 else 1)) % 2 == 0 || q == 2) 0 else 1 }
        val k = (t / 3f * 25).toInt().coerceIn(0, 25); hexBridgesMini(n, all.filterKeys { it < k })
    },
    GuidePage("Swap rule and levels", "Turn on the swap rule and blue may take over red's first stone, so red cannot open too strongly. The computer grows with every level.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val nIdx = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == nIdx; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.32f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val a = Offset(size.width * .38f, size.height * .72f); val b = Offset(size.width * .62f, size.height * .72f); val s = hexBridgesSwell(t, 1f, 2f)
        drawHexBridgesStone(boardGlide(a, b, s), r * .5f, if (s > .5f) 1 else 0)
    }
)
