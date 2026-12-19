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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val MancalaNames = "Amber" to "Jade"
private val MancalaSides = listOf(Color(0xFFF2A93B), Color(0xFF3FBF9B))
private val MancalaTeak = WoodTone(Color(0xFFC98A4E), Color(0xFF9C5F2E), Color(0xFF5E3417))
private val MancalaBeads = listOf(Color(0xFFF2A93B), Color(0xFF3FBF9B), Color(0xFFE0525E), Color(0xFF4C7BE0), Color(0xFFEDE6DA), Color(0xFF9B6BDB))
private const val MancalaW = 8.6f
private const val MancalaH = 3.9f

/** A glass bead: deep colour, a swirl of light inside and a bright spot on top. */
private fun DrawScope.drawMancalaBead(c: Offset, r: Float, col: Color) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .45f), col, lerp(col, Color.Black, .45f)), c - Offset(r * .3f, r * .35f), r * 1.35f), r, c)
    drawArc(Color.White.copy(alpha = .28f), 200f, 110f, false, c - Offset(r * .62f, r * .62f), Size(r * 1.24f, r * 1.24f), style = Stroke(r * .16f, cap = StrokeCap.Round))
    drawCircle(lerp(col, Color.White, .7f).copy(alpha = .35f), r * .42f, c + Offset(r * .25f, r * .3f))
    drawCircle(Color.White.copy(alpha = .9f), r * .2f, c - Offset(r * .38f, r * .42f))
    drawCircle(Color.Black.copy(alpha = .22f), r * .97f, c, style = Stroke(r * .07f))
}
private class MancalaBeadSet(val r: Float, density: Density) {
    private val side = (r * 2.3f).toInt() + 2
    private val maps = MancalaBeads.map { col -> boardPicture(side, side, density) { drawMancalaBead(Offset(side / 2f, side / 2f), r, col) } }
    fun DrawScope.bead(color: Int, at: Offset, lift: Float = 0f, alpha: Float = 1f) {
        drawContact(at + Offset(r * (.18f + lift * .6f), r * (.25f + lift * .9f)), r * (1.0f + lift * .2f), r * (.85f + lift * .2f), (.5f - lift * .25f) * alpha)
        putPicture(maps[color], at - Offset(0f, lift * r * 1.4f), side.toFloat(), alpha = alpha)
    }
}
private object MancalaPictures { private val sets = LinkedHashMap<Int, MancalaBeadSet>(); fun of(r: Float, d: Density) = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); MancalaBeadSet(r, d) } }

/**
 * Where everything is. The board is laid out lying down (8.6 by 3.9 units, north's store on the left);
 * on a tall screen it stands up, turned a quarter to the right, so north's store is at the top and south's at the bottom.
 */
/** Places for seeds in a store, filling an oval from the middle outwards: (across, along) in board units. */
private val MancalaStoreSpots: List<Pair<Float, Float>> = buildList {
    for (i in -6..6) for (j in -2..2) { val along = i * .19f; val across = j * .19f + (if (i % 2 == 0) 0f else .095f); if ((along / 1.12f).let { it * it } + (across / .40f).let { it * it } <= 1f) add(across to along) }
}.sortedBy { (x, y) -> (y / 1.12f) * (y / 1.12f) + (x / .40f) * (x / .40f) + ((x * 13 + y * 7) % .05f) }

private class MancalaSpace(w: Float, h: Float, val vertical: Boolean) {
    /** A little room is left round the board for its shadow. */
    val c = if (vertical) min(w / (MancalaH + .3f), h / (MancalaW + .45f)) else min(w / (MancalaW + .45f), h / (MancalaH + .3f))
    val ox = (w - (if (vertical) MancalaH else MancalaW) * c) / 2; val oy = (h - (if (vertical) MancalaW else MancalaH) * c) / 2
    val pitR = .40f * c; val seedR = .088f * c
    fun at(x: Float, y: Float) = if (vertical) Offset(ox + (MancalaH - y) * c, oy + x * c) else Offset(ox + x * c, oy + y * c)
    fun rect(l: Float, t: Float, r: Float, b: Float): Rect { val p = at(l, t); val q = at(r, b); return Rect(min(p.x, q.x), min(p.y, q.y), max(p.x, q.x), max(p.y, q.y)) }
    val whole get() = rect(0f, 0f, MancalaW, MancalaH)
    private fun col(p: Int) = if (p in 0..5) p else 12 - p
    fun canon(p: Int): Offset = when (p) { 6 -> Offset(7.75f, 1.95f); 13 -> Offset(.85f, 1.95f); else -> Offset(1.95f + col(p) * .94f, if (p <= 5) 2.7f else 1.2f) }
    fun mid(p: Int) = canon(p).let { at(it.x, it.y) }
    fun storeRect(side: Int) = if (side == 0) rect(7.22f, .62f, 8.28f, 3.28f) else rect(.32f, .62f, 1.38f, 3.28f)
    fun label(p: Int): Offset = when (p) { 6 -> at(7.75f, 3.58f); 13 -> at(.85f, .32f); else -> canon(p).let { at(it.x, if (p <= 5) 3.56f else .34f) } }
    /** Where seed [k] lies in pit or store [p], and how high in the heap (0 on the wood). */
    fun spot(p: Int, k: Int): Pair<Offset, Int> {
        val rng = Random(p * 1031 + k * 97)
        if (p == 6 || p == 13) {
            val spots = MancalaStoreSpots; val layer = k / spots.size; val j = k % spots.size; val (across, along) = spots[j]
            val o = canon(p) + Offset(across + (rng.nextFloat() - .5f) * .05f - layer * .05f, along + (rng.nextFloat() - .5f) * .05f - layer * .07f)
            return at(o.x, o.y) to layer
        }
        val layer = k / 11; val j = k % 11
        val ang = j * 2.39996f + p * .7f + layer * 1.3f; val rr = if (j == 0) .02f else min(.29f, .102f * sqrt(j.toFloat()))
        val o = canon(p) + Offset(cos(ang) * rr + (rng.nextFloat() - .5f) * .04f - layer * .04f, sin(ang) * rr + (rng.nextFloat() - .5f) * .04f - layer * .07f)
        return at(o.x, o.y) to layer
    }
    fun colorOf(p: Int, k: Int) = (p * 5 + k * 3 + k / 6) % MancalaBeads.size
    /** The pit under a touch, forgiving: the nearest pit within reach. */
    fun pitAt(o: Offset): Int? { var best: Int? = null; var d = Float.MAX_VALUE; for (p in (0..5) + (7..12)) { val m = mid(p); val dd = (m - o).getDistance(); if (dd < d) { d = dd; best = p } }; return if (d < pitR * 1.35f) best else null }
}

/** A seed in the air: from one place to another, [k] of the way. */
private class MancalaFlight(val from: Offset, val to: Offset, val color: Int)

@Composable
internal fun MancalaGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { MancalaTable(game, state, store, mode) } }

@Composable
private fun MancalaTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<MancalaState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Mancala.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val board = remember(now) { Mancala.board(now) }; val over = board.over
    val southMoves = board.turn == 0; val mine = friends || southMoves
    val winner: Boolean? = when (board.winner) { 1 -> true; 2 -> false; else -> null }
    val last = remember(now.moves) { if (now.moves.isEmpty()) null else Mancala.preview(now.copy(moves = now.moves.dropLast(1)), now.moves.last()) }
    val lastMover = remember(now.moves) { Mancala.movers(now).lastOrNull() }

    var shown by remember(session) { mutableStateOf<IntArray?>(null) }; var hand by remember(session) { mutableStateOf(0) }; var handAt by remember(session) { mutableStateOf<Offset?>(null) }
    val hop = remember(session) { Animatable(1f) }; var flights by remember(session) { mutableStateOf<List<MancalaFlight>>(emptyList()) }
    var busy by remember(session) { mutableStateOf(false) }
    var press by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<MancalaSpace?>(null) }
    fun start(next: MancalaState) { if (now.moves.isNotEmpty()) store.playClip("seed_scoop.wav", -4, .6f); now = next; hint = null; press = null; ready = false }

    suspend fun gather(sp: MancalaSpace, cur: IntArray, moves: List<Pair<Int, Int>>) {
        // Every seed in each 'from' pit slides into its 'to' store together.
        val fly = ArrayList<MancalaFlight>(); val add = IntArray(14)
        for ((from, to) in moves) { for (k in 0 until cur[from]) { val dest = sp.spot(to, cur[to] + add[to]).first; fly += MancalaFlight(sp.spot(from, k).first, dest, sp.colorOf(from, k)); add[to]++ }; cur[from] = 0 }
        if (fly.isEmpty()) return
        shown = cur.copyOf(); flights = fly; hop.snapTo(0f); store.playClip("seed_scoop.wav", 3, .6f); hop.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        for (i in 0 until 14) cur[i] += add[i]; shown = cur.copyOf(); flights = emptyList(); store.playClip("wood_capture_thock.wav", 0, .55f)
    }

    fun play(i: Int) {
        val sw = Mancala.preview(now, i) ?: return; val mover = board.turn
        var next = Mancala.play(now, i); val after = Mancala.board(next)
        if (after.over && mode != BoardMode.LEVELS) {
            val won = when (after.winner) { 1 -> true; 2 -> false; else -> null }
            next = next.copy(tally = when (won) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && won == true) store.updateVaultBestScore(game, Mancala.score(next, next.strength))
        }
        hint = null; press = null; busy = true; val cur = sw.before.copyOf(); shown = cur.copyOf(); now = next
        scope.launch {
            try {
                val sp = spaceNow ?: return@launch
                hand = cur[sw.from]; cur[sw.from] = 0; shown = cur.copyOf(); handAt = sp.mid(sw.from); store.playClip("seed_scoop.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                hop.snapTo(0f); flights = listOf(MancalaFlight(sp.mid(sw.from), sp.mid(sw.from), 0)); hop.animateTo(1f, tween(170)); flights = emptyList()
                val step = (210 - sw.path.size * 7).coerceIn(105, 190); var prev = sw.from
                for ((n, t) in sw.path.withIndex()) {
                    flights = listOf(MancalaFlight(sp.mid(prev), sp.spot(t, cur[t]).first, sp.colorOf(t, cur[t]))); hop.snapTo(0f); hop.animateTo(1f, tween(step, easing = FastOutSlowInEasing))
                    cur[t]++; hand--; shown = cur.copyOf(); flights = emptyList(); handAt = sp.mid(t)
                    store.playClip("seed_drop_${1 + (t + n) % 4}.wav", (if (t == 6 || t == 13) -3 else 0) + (n % 3) - 1, if (t == 6 || t == 13) .9f else .75f)
                    if (n % 2 == 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); prev = t
                }
                handAt = null; hand = 0
                if (sw.captureFrom >= 0) { delay(200); store.playClip("board_take.wav", 0, .6f); val home = if (mover == 0) 6 else 13; gather(sp, cur, listOf(12 - sw.captureFrom to home, sw.captureFrom to home)); sparks.burst(sp.mid(home), MancalaSides[mover], sp.pitR, 12) }
                else if (sw.extra) { val home = if (mover == 0) 6 else 13; sparks.burst(sp.mid(home), Color(0xFFFFE27A), sp.pitR * .8f, 8); store.playClip("marimba_win_note.wav", 5, .35f) }
                if (sw.sweep) { delay(350); gather(sp, cur, (0..5).map { it to 6 } + (7..12).map { it to 13 }) }
            } finally { shown = null; flights = emptyList(); handAt = null; hand = 0; busy = false }
        }
    }
    ComputerTurn(now.moves, !mine && !over && !closed, { thinking = it }, { busy }, 560, think = { stop -> val place = now; Mancala.think(place, if (endless) place.strength else place.level, stop) }) { i -> if (board.can(i)) play(i) }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        delay(100); while (busy) delay(30)
        if (winner != null) { val person = friends || winner == true
            spaceNow?.let { sp -> sparks.burst(sp.mid(if (winner) 6 else 13), Color(0xFFFFD45E), sp.pitR * 1.4f, 22) }
            if (person) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f) }
        delay(1300)
        if (mode != BoardMode.LEVELS || winner == null) { ready = true; return@LaunchedEffect }
        closed = true
        if (winner == true) store.recordVaultWin(game, Mancala.score(now), "You won ${board.a[6]} to ${board.a[13]}", Mancala.stars(now)) else store.recordVaultLoss(game, "The computer won ${board.a[13]} to ${board.a[6]}", "Look for pits that end in your store, and keep an empty pit ready to capture.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Mancala.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val free by rememberUpdatedState(mine && !over && !thinking && !busy); val go by rememberUpdatedState({ p: Int -> play(p) }); val turnNow by rememberUpdatedState(board.turn); val boardNow by rememberUpdatedState(board)
    val strength = if (endless) now.strength else level
    val freeTurn = !busy && !over && last?.extra == true && lastMover == board.turn
    val took = if (!busy && last != null && last.captured > 0) last.captured else 0

    DuelTable(game, state, store, mode, strength, MancalaNames, true, if (over) null else southMoves,
        line = { first -> val side = if (first) 0 else 1
            val special = when {
                over -> if (winner == null) "A draw, ${board.a[6]} each" else if (winner == first) "Wins ${board.a[if (first) 6 else 13]} to ${board.a[if (first) 13 else 6]}" else "Good game"
                freeTurn && board.turn == side -> if (!friends && side == 1) "Free turn" else "Free turn! Go again"
                took > 0 && lastMover == side -> "Captured $took"
                free && board.turn == side && press != null -> "Release to sow"
                free && board.turn == side && !looking && hint == null && now.moves.isEmpty() -> "Tap a pit"
                else -> null }
            duelLine(special, mode, first, first == southMoves, looking, if (now.moves.isEmpty() && !friends) (if (now.first) "You start" else "The computer starts") else null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty(),
        canUndo = Mancala.canUndo(now) && !thinking && !closed && !busy && (!over || !ready), onUndo = { now = Mancala.undo(now); hint = null; store.playClip("seed_scoop.wav", 2, .45f) },
        canHint = free, hinting = hint != null || looking, onHint = { store.playTap(); looking = true }, onTurn = null, pickSide = false,
        askLine = "These seeds will be gathered up.", answers = if (friends) listOf("New game" to true) else listOf("You start" to true, "Computer starts" to false),
        onAgain = { first -> start(Mancala.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(first = first, tally = now.tally, strength = now.strength)) },
        ratio = { wide -> if (wide) MancalaW / MancalaH else MancalaH / MancalaW },
        right = { first -> val density = LocalDensity.current; val set = remember(density) { MancalaPictures.of(with(density) { 9.dp.toPx() }, density) }; Canvas(Modifier.size(26.dp)) { with(set) { bead(if (first) 0 else 1, center) } } }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val density = LocalDensity.current; val ink = rememberTextMeasurer()
            val sp = remember(w, h) { MancalaSpace(w.toFloat(), h.toFloat(), h > w) }; SideEffect { spaceNow = sp }
            val wood = remember(w, h) { boardPicture(w, h, density) { drawMancalaBoard(sp, true) } }; val set = remember(w, h) { MancalaPictures.of(sp.seedR, density) }
            val pulse = rememberPulse(hint != null || free)
            val counts = shown ?: board.a
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Mancala board. Your store ${counts[6]}, the other store ${counts[13]}. Your pits from the left: ${(0..5).joinToString { "${counts[it]}" }}. ${if (over) "Game over" else if (southMoves) "South to play" else "North to play"}." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; down.consume()
                        fun near(o: Offset) = sp.pitAt(o)?.takeIf { p -> val side = if (p <= 5) 0 else 1; side == turnNow && boardNow.a[p] > 0 }
                        press = near(down.position); if (press != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val n = near(ch.position); if (n != press) { press = n; if (n != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (ch.changedToUp() || !ch.pressed) break }
                        val p = press; press = null; if (p != null && free) go(if (p <= 5) p else p - 7) else store.playClip("board_slide.wav", 0, .3f)
                    }
                }) {
                drawImage(wood); val q = pulse()
                // The pits the player may sow from glow softly.
                if (free) for (i in 0..5) { val p = board.pit(board.turn, i); if (board.a[p] == 0) continue; val m = sp.mid(p); drawCircle(Color(0xFFFFE9A8).copy(alpha = .30f + .25f * q), sp.pitR * 1.04f, m, style = Stroke(sp.c * .045f)) }
                press?.let { p -> val m = sp.mid(p); drawCircle(Color(0xFFFFE9A8).copy(alpha = .18f), sp.pitR, m); drawCircle(Color(0xFFFFE9A8), sp.pitR * 1.04f, m, style = Stroke(sp.c * .06f))
                    // Where the last seed will land, and what it will do there.
                    Mancala.preview(now, if (p <= 5) p else p - 7)?.let { pv -> val end = pv.path.last(); val e = sp.mid(end); val big = end == 6 || end == 13
                        val r = if (big) sp.pitR * 1.0f else sp.pitR * .92f; val dash = PathEffect.dashPathEffect(floatArrayOf(sp.c * .09f, sp.c * .06f))
                        drawCircle(Color.White.copy(alpha = .9f), r, e, style = Stroke(sp.c * .04f, pathEffect = dash))
                        if (pv.captureFrom >= 0) { val o = sp.mid(12 - pv.captureFrom); drawCircle(Color(0xFFFF6B6B).copy(alpha = .85f), sp.pitR * 1.02f, o, style = Stroke(sp.c * .055f, pathEffect = dash)) } } }
                // Seeds, heaped in each pit and store.
                with(set) {
                    for (p in 0 until 14) { val n = counts[p]; for (k in 0 until n) { val (o, layer) = sp.spot(p, k); bead(sp.colorOf(p, k), o, layer * .12f) } }
                    val k = hop.value
                    for (f in flights) { val pos = boardGlide(f.from, f.to, k); bead(f.color, pos, liftAt(k) * 1.6f + .1f) }
                    handAt?.let { at -> if (hand > 0 && flights.size <= 1) { val f = flights.firstOrNull(); val base = if (f != null) boardGlide(f.from, f.to, k) else at
                        for (j in 0 until min(hand - (if (f != null) 1 else 0), 8)) { val a = j * 2.4f; val rr = sp.seedR * (.4f + .45f * sqrt(j.toFloat())); bead((j * 3 + 1) % MancalaBeads.size, base + Offset(cos(a) * rr, sin(a) * rr - sp.seedR * 1.2f), 1.5f) } } }
                }
                // Counts beside every pit and store.
                for (p in 0 until 14) { val big = p == 6 || p == 13; mancalaCount(ink, "${counts[p]}", sp.label(p), sp.c * (if (big) .30f else .25f), if (big) MancalaSides[if (p == 6) 0 else 1] else Color(0xFFFFF4DF), p == press) }
                hint?.let { i -> val m = sp.mid(board.pit(board.turn, i)); drawCircle(Color(0xFF5A3200).copy(alpha = .55f), sp.pitR * (1.08f + .06f * q), m, style = Stroke(sp.c * .13f)); drawCircle(Color(0xFFFFC93C), sp.pitR * (1.08f + .06f * q), m, style = Stroke(sp.c * .08f)) }
                if (over && !busy && winner != null) { val r = sp.storeRect(if (winner) 0 else 1); drawRoundRect(Color(0xFFFFE27A).copy(alpha = .5f + .4f * q), r.topLeft, r.size, CornerRadius(min(r.width, r.height) / 2), style = Stroke(sp.c * .07f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            DuelRound(ready && over && !closed, mode, strength, MancalaNames, true, winner, "Stores: ${board.a[6]} to ${board.a[13]}.", now.tally) { store.playTap(); start(if (mode == BoardMode.LEVELS) Mancala.new(level, Random.nextInt(1, 1_000_000)) else Mancala.next(now, winner, Random.nextInt(1, 1_000_000))) }
        }
    }
}

/** A small engraved tag with a number on it. */
private fun DrawScope.mancalaCount(ink: TextMeasurer, text: String, at: Offset, h: Float, col: Color, lit: Boolean = false) {
    val t = ink.measure(text, TextStyle(Color(0xFF3A1E0C), fontSize = (h * .78f).toSp(), fontWeight = FontWeight.Black))
    val w = max(h * 1.5f, t.size.width + h * .6f); val r = Rect(at.x - w / 2, at.y - h / 2, at.x + w / 2, at.y + h / 2)
    drawRoundRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(0f, h * .08f), r.size, CornerRadius(h / 2))
    drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .35f), col), r.top, r.bottom), r.topLeft, r.size, CornerRadius(h / 2))
    if (lit) drawRoundRect(Color.White, r.topLeft, r.size, CornerRadius(h / 2), style = Stroke(h * .1f))
    drawText(t, topLeft = Offset(at.x - t.size.width / 2f, at.y - t.size.height / 2f))
}

/** A carved board: rounded ends, two rows of bowls and a long store at each end, each store with its owner's colour inlaid. */
private fun DrawScope.drawMancalaBoard(sp: MancalaSpace, fine: Boolean) {
    val o = sp.whole; val c = sp.c; val rad = CornerRadius(c * .95f)
    drawBoardShadow(o, c * .9f, c * .35f)
    val body = Path().apply { addRoundRect(RoundRect(o, rad)) }
    drawPath(body, MancalaTeak.dark)
    clipPath(body) {
        if (fine) drawWood(o, MancalaTeak, 41, strong = .45f) else drawRect(Brush.linearGradient(listOf(MancalaTeak.light, MancalaTeak.mid), o.topLeft, o.bottomRight), o.topLeft, o.size)
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .18f), Color.Transparent, Color.Black.copy(alpha = .22f)), o.topLeft, o.bottomRight), o.topLeft, o.size)
    }
    // A bevelled rim and a carved groove just inside it.
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .5f), Color.Transparent, Color.Black.copy(alpha = .45f)), o.topLeft, o.bottomRight), o.topLeft + Offset(c * .02f, c * .02f), Size(o.width - c * .04f, o.height - c * .04f), rad, style = Stroke(c * .06f))
    val g = o.deflate(c * .14f); drawRoundRect(Color.Black.copy(alpha = .28f), g.topLeft, g.size, CornerRadius(c * .8f), style = Stroke(c * .035f)); drawRoundRect(Color.White.copy(alpha = .16f), g.topLeft + Offset(c * .02f, c * .025f), g.size, CornerRadius(c * .8f), style = Stroke(c * .02f))
    // A carved line between the rows, with a little arrow at each end for the way the seeds go round.
    val a = sp.at(1.55f, 1.95f); val b = sp.at(7.05f, 1.95f); drawLine(Color.Black.copy(alpha = .22f), a, b, c * .03f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .14f), a + Offset(0f, c * .025f), b + Offset(0f, c * .025f), c * .015f, StrokeCap.Round)
    for ((x, y, dir) in listOf(Triple(6.85f, 1.95f, 1f), Triple(1.75f, 1.95f, -1f))) { val p0 = sp.at(x - .12f * dir, y - .09f); val p1 = sp.at(x + .12f * dir, y); val p2 = sp.at(x - .12f * dir, y + .09f)
        val tri = Path().apply { moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close() }; drawPath(tri, Color.Black.copy(alpha = .26f)); translate(0f, c * .02f) { drawPath(tri, Color.White.copy(alpha = .10f), style = Stroke(c * .012f)) } }
    fun bowl(r: Rect, round: Float, tint: Color?) {
        val rr = CornerRadius(round); val m = r.center
        drawRoundRect(Color.White.copy(alpha = .22f), r.topLeft + Offset(c * .03f, c * .04f), r.size, rr)
        drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6E3C17), Color(0xFF4A250C), Color(0xFF2A1405)), m + Offset(r.width * .08f, r.height * .1f), max(r.width, r.height) * .65f), r.topLeft, r.size, rr)
        if (fine) clipPath(Path().apply { addRoundRect(RoundRect(r, rr)) }) { drawWood(r, WoodTone(Color(0xFF8A5126), Color(0xFF6A3A17), Color(0xFF3A1D08)), (m.x + m.y).toInt(), strong = .5f); drawRoundRect(Color(0xFF2A1405).copy(alpha = .35f), r.topLeft, r.size, rr) }
        // Shade inside the far wall, light on the near one.
        drawRoundRect(Brush.linearGradient(listOf(Color.Black.copy(alpha = .55f), Color.Transparent, Color.White.copy(alpha = .14f)), r.topLeft, r.bottomRight), r.topLeft, r.size, rr)
        drawRoundRect(Color.Black.copy(alpha = .45f), r.topLeft, r.size, rr, style = Stroke(c * .03f))
        tint?.let { t -> drawRoundRect(t.copy(alpha = .9f), r.topLeft - Offset(c * .05f, c * .05f), Size(r.width + c * .1f, r.height + c * .1f), CornerRadius(round + c * .05f), style = Stroke(c * .045f)) }
    }
    for (p in (0..5) + (7..12)) { val m = sp.mid(p); bowl(Rect(m, sp.pitR), sp.pitR, null) }
    for (side in 0..1) { val r = sp.storeRect(side); bowl(r, min(r.width, r.height) / 2, MancalaSides[side]) }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.mancalaPiece(sp: MancalaSpace, counts: IntArray, extra: DrawScope.(MancalaBeadSet) -> Unit = {}) {
    drawMancalaBoard(sp, false); val set = MancalaPictures.of(sp.seedR, this)
    with(set) { for (p in 0 until 14) for (k in 0 until counts[p]) { val (o, layer) = sp.spot(p, k); bead(sp.colorOf(p, k), o, layer * .12f) } }
    extra(set)
}

internal val MancalaCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val sp = MancalaSpace(size.width * 1.0f, size.height * 1.0f, false); val counts = intArrayOf(4, 5, 0, 6, 4, 3, 9, 4, 2, 7, 4, 1, 5, 6)
    mancalaPiece(sp, counts); for (p in listOf(6, 13)) mancalaCount(ink, "${counts[p]}", sp.label(p), sp.c * .32f, MancalaSides[if (p == 6) 0 else 1])
}

private fun mancalaSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** A guide page: the board, with seeds sown from [from] one by one as time passes. */
private fun DrawScope.mancalaSowPage(t: Float, start: IntArray, from: Int, extra: DrawScope.(MancalaSpace, MancalaBeadSet, IntArray, Boolean) -> Unit) {
    val sp = MancalaSpace(size.width * .96f, size.height * .9f, false)
    val cur = start.copyOf(); val n = cur[from]; val path = ArrayList<Int>(); var pos = from; var left = n; while (left > 0) { pos = (pos + 1) % 14; if (pos == 13) continue; path += pos; left-- }
    val steps = ((t - .8f) / .35f).toInt().coerceIn(-1, path.size); if (steps >= 0) cur[from] = 0; for (i in 0 until steps.coerceAtMost(path.size)) cur[path[i]]++
    translate(size.width * .02f, size.height * .05f) { mancalaPiece(sp, cur) { set -> extra(sp, set, cur, steps >= path.size)
        if (t < .8f) drawFinger(sp.mid(from) + Offset(0f, sp.pitR * .5f), sp.pitR * 1.6f, mancalaSwell(t, .1f, .4f), pressed = t > .5f) } }
}

internal val MancalaGuide = listOf(
    GuidePage("Sow the seeds", "Touch one of your pits. Its seeds are dropped one by one into the next pits, going round to the right.", 3.4f) { t, _ ->
        mancalaSowPage(t, intArrayOf(4, 4, 4, 4, 4, 4, 0, 4, 4, 4, 4, 4, 4, 0), 1) { _, _, _, _ -> }
    },
    GuidePage("End in your store", "If the last seed lands in your store, you go again.", 3.4f) { t, _ ->
        mancalaSowPage(t, intArrayOf(4, 4, 4, 4, 4, 4, 0, 4, 4, 4, 4, 4, 4, 0), 2) { sp, _, _, done -> if (done) { val r = sp.storeRect(0); val k = .5f + .5f * sin(t * 7f); drawRoundRect(Color(0xFFFFE27A).copy(alpha = .5f + .4f * k), r.topLeft, r.size, CornerRadius(r.width / 2), style = Stroke(sp.c * .08f)) } }
    },
    GuidePage("Capture across", "If your last seed lands in an empty pit on your side, you take it and every seed opposite.", 3.6f) { t, _ ->
        mancalaSowPage(t, intArrayOf(2, 0, 0, 3, 5, 4, 3, 2, 4, 3, 6, 5, 4, 2), 0) { sp, _, _, done -> if (done) { val k = .5f + .5f * sin(t * 7f); for (p in listOf(2, 10)) drawCircle(Color(0xFFFF6B6B).copy(alpha = .6f + .3f * k), sp.pitR * 1.05f, sp.mid(p), style = Stroke(sp.c * .07f)) } }
    },
    GuidePage("Grow with the computer", "Every level it looks a little further ahead. Undo and hints are always there, or play a friend on this phone.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val set = MancalaPictures.of(size.minDimension * .05f, this); with(set) { for (i in 0..4) for (j in 0..i) bead((i + j) % MancalaBeads.size, Offset(size.width * (.14f + .18f * i) + (j % 3 - 1) * size.minDimension * .07f, size.height * (.76f - (j / 3) * .07f)), 0f, if (i <= n) 1f else .35f) }
    }
)
