package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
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
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Where each player sits: 0 bottom, 1 left, 2 top, 3 right. */
private fun dominoesSeat(players: Int, p: Int) = when (players) { 2 -> listOf(0, 2)[p]; 3 -> listOf(0, 1, 3)[p]; else -> p }
private fun dominoesName(s: DominoesState, p: Int) = when { s.friend -> "Player ${p + 1}"; p == 0 -> "You"; s.players == 2 -> "Computer"; else -> listOf("", "Left", "Top", "Right")[dominoesSeat(s.players, p)] }
private fun dominoesFace(s: DominoesState, p: Int) = if (s.friend) p else if (p == 0) 0 else 10 + (computerFace(s.strength) - 10 + p - 1) % 6
private val DominoesFelt = Color(0xFF1F6B4E)

// ==================== TILES ====================

/** Pip places in a half of a tile, standing upright, in units of the half's side. */
private val DominoesPips = listOf(
    emptyList(), listOf(.5f to .5f), listOf(.27f to .27f, .73f to .73f), listOf(.25f to .25f, .5f to .5f, .75f to .75f),
    listOf(.27f to .27f, .73f to .27f, .27f to .73f, .73f to .73f), listOf(.25f to .25f, .75f to .25f, .5f to .5f, .25f to .75f, .75f to .75f),
    listOf(.27f to .22f, .73f to .22f, .27f to .5f, .73f to .5f, .27f to .78f, .73f to .78f)
)

/** One tile, [s] its short side, standing ([vertical]) with [a] on top, or lying with [a] on the left. Face down shows the lacquered back. */
private fun DrawScope.drawDomino(c: Offset, s: Float, vertical: Boolean, a: Int, b: Int, up: Boolean = true, lift: Float = 0f, dim: Float = 0f, glow: Float = 0f) {
    val w = if (vertical) s else s * 2; val h = if (vertical) s * 2 else s; val r = CornerRadius(s * .17f); val thick = s * .09f
    val o = c - Offset(w / 2, h / 2 + lift * s * .5f)
    drawRoundRect(Color(0xFF0A1A12).copy(alpha = .35f - lift * .1f), o + Offset(s * (.06f + lift * .3f), s * (.10f + lift * .5f) + lift * s * .5f), Size(w, h + thick), r)
    if (glow > 0f) drawRoundRect(Color(0xFFFFE27A).copy(alpha = .85f * glow), o - Offset(s * .08f, s * .08f), Size(w + s * .16f, h + thick + s * .16f), CornerRadius(s * .24f), style = Stroke(s * .09f))
    if (!up) {
        drawRoundRect(Color(0xFF3A0A12), o + Offset(0f, thick), Size(w, h), r)
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFB0303E), Color(0xFF7A1624), Color(0xFF4E0B16)), o, o + Offset(w, h)), o, Size(w, h), r)
        drawRoundRect(Color.White.copy(alpha = .22f), o + Offset(s * .05f, s * .05f), Size(w - s * .1f, h - s * .1f), CornerRadius(s * .13f), style = Stroke(s * .03f))
        val m = o + Offset(w / 2, h / 2); drawCircle(Color(0xFFE8C26A), s * .17f, m, style = Stroke(s * .05f)); drawCircle(Color(0xFFE8C26A), s * .05f, m)
        return
    }
    drawRoundRect(Color(0xFFB9AA8C), o + Offset(0f, thick), Size(w, h), r)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFEF8), Color(0xFFF6EEDC), Color(0xFFE4D7BC)), o, o + Offset(w, h)), o, Size(w, h), r)
    drawRoundRect(Color.White.copy(alpha = .8f), o + Offset(s * .04f, s * .04f), Size(w - s * .08f, h - s * .08f), CornerRadius(s * .13f), style = Stroke(s * .025f))
    // The groove between the halves, and the brass pin in its middle.
    val m = o + Offset(w / 2, h / 2)
    if (vertical) { drawLine(Color(0xFF5A4A36).copy(alpha = .55f), Offset(o.x + s * .14f, m.y), Offset(o.x + w - s * .14f, m.y), s * .035f); drawLine(Color.White.copy(alpha = .8f), Offset(o.x + s * .14f, m.y + s * .03f), Offset(o.x + w - s * .14f, m.y + s * .03f), s * .02f) }
    else { drawLine(Color(0xFF5A4A36).copy(alpha = .55f), Offset(m.x, o.y + s * .14f), Offset(m.x, o.y + h - s * .14f), s * .035f); drawLine(Color.White.copy(alpha = .8f), Offset(m.x + s * .03f, o.y + s * .14f), Offset(m.x + s * .03f, o.y + h - s * .14f), s * .02f) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0B8), Color(0xFFC08A2E)), m - Offset(s * .02f, s * .02f), s * .07f), s * .06f, m)
    for ((half, n) in listOf(0 to a, 1 to b)) {
        val ho = if (vertical) o + Offset(0f, half * s) else o + Offset(half * s, 0f)
        for ((px, py) in DominoesPips[n]) { val (x, y) = if (vertical) px to py else py to px; val q = ho + Offset(x * s, y * s)
            drawCircle(Color(0xFF1C1820), s * .085f, q); drawCircle(Color.White.copy(alpha = .45f), s * .03f, q + Offset(s * .03f, s * .035f)) }
    }
    if (dim > 0f) drawRoundRect(Color(0xFF0A1A12).copy(alpha = .38f * dim), o, Size(w, h + thick), r)
}

// ==================== THE LINE OF PLAY ====================

private class DominoesSpot(val tile: Int, val c: Offset, val vertical: Boolean, val a: Int, val b: Int)

/** Lays the line out from the middle, the right arm turning down at the edge and the left arm turning up, like a snake round the table. */
private fun dominoesLine(first: Int, left: List<DominoesPlaced>, right: List<DominoesPlaced>, s: Float, area: Rect, centre: Offset): List<DominoesSpot>? {
    if (first < 0) return emptyList()
    val out = ArrayList<DominoesSpot>(); val (fa, fb) = Dominoes.pair(first); val fd = fa == fb
    out += DominoesSpot(first, centre, fd, fa, fb)
    val half = if (fd) s / 2 else s
    // Each arm runs out sideways; at the edge a tile stands upright as a corner and the next row, two tiles' widths further on, runs back.
    for ((arm, dir0) in listOf(right to 1f, left to -1f)) {
        var dir = dir0; var y = centre.y; var x = centre.x + dir * half; val turn = dir0; var fresh = false
        for (pl in arm) {
            val d = pl.double; val cross = d && !fresh; val w = if (cross) s else s * 2
            if ((dir > 0 && x + w > area.right) || (dir < 0 && x - w < area.left)) {
                val cx = x + dir * s / 2; val cy = y + turn * s * .5f
                out += DominoesSpot(pl.tile, Offset(cx, cy), true, if (turn > 0) pl.inner else pl.outer, if (turn > 0) pl.outer else pl.inner)
                y += turn * s * 2f; x += dir * s; dir = -dir; fresh = true
                continue
            }
            val cx = x + dir * w / 2
            out += if (cross) DominoesSpot(pl.tile, Offset(cx, y), true, pl.inner, pl.outer) else DominoesSpot(pl.tile, Offset(cx, y), false, if (dir > 0) pl.inner else pl.outer, if (dir > 0) pl.outer else pl.inner)
            x += dir * w; fresh = false
        }
    }
    // Centre the whole snake up and down, then check it all lies on the felt.
    val top = out.minOf { it.c.y - if (it.vertical) s else s / 2 }; val bottom = out.maxOf { it.c.y + if (it.vertical) s else s / 2 }
    if (bottom - top > area.height) return null
    val shift = centre.y - (top + bottom) / 2
    val moved = out.map { DominoesSpot(it.tile, it.c + Offset(0f, shift), it.vertical, it.a, it.b) }
    val loose = area.height > 1e5f // the last resort keeps whatever it gets
    return if (loose || moved.all { val hw = if (it.vertical) s / 2 else s; it.c.x - hw >= area.left - s * .05f && it.c.x + hw <= area.right + s * .05f }) moved else null
}

/** The table: where hands, the yard and the line go. */
private class DominoesSpace(val w: Float, val h: Float, val players: Int) {
    val e = min(w, h) * .03f
    val felt = Rect(e, e, w - e, h - e)
    val back = min(w, h) * .03f
    val handZone = Rect(felt.left, felt.bottom - min(h * .21f, w * .26f), felt.right, felt.bottom)
    private val sides = (0 until players).map { dominoesSeat(players, it) }
    val area = Rect(felt.left + (if (1 in sides) back * 3.6f else back * .8f), felt.top + back * 3.4f, felt.right - (if (3 in sides) back * 3.6f else back * .8f), handZone.top - back * .4f)
    val yard = Offset(felt.left + back * 3.2f, felt.top + back * 1.6f)
    /** The short side for hand tiles holding [n]. */
    fun handS(n: Int) = min(handZone.height * .40f, (handZone.width * .96f) / (n.coerceAtLeast(1) * 1.12f))
    fun hand(i: Int, n: Int): Offset { val s = handS(n); val span = s * 1.12f * n; return Offset(handZone.center.x - span / 2 + s * 1.12f * (i + .5f), handZone.center.y + s * .1f) }
    /** Where the face-down tiles of the player sitting at [seat] lie. */
    fun backAt(seat: Int, i: Int, n: Int): Pair<Offset, Boolean> = when (seat) {
        2 -> { val gap = back * 1.08f; Offset(felt.center.x - gap * (n - 1) / 2 + gap * i, felt.top + back * 1.25f) to true }
        1 -> { val gap = back * 1.08f; Offset(felt.left + back * 1.25f, area.center.y - gap * (n - 1) / 2 + gap * i) to false }
        else -> { val gap = back * 1.08f; Offset(felt.right - back * 1.25f, area.center.y - gap * (n - 1) / 2 + gap * i) to false }
    }
    fun line(first: Int, left: List<DominoesPlaced>, right: List<DominoesPlaced>): Pair<Float, List<DominoesSpot>> {
        var s = min(area.width / 12.5f, area.height / 6f)
        repeat(14) { val got = dominoesLine(first, left, right, s, area, area.center); if (got != null) return s to got; s *= .91f }
        return s to (dominoesLine(first, left, right, s, Rect(area.left, -1e6f, area.right, 1e6f), area.center) ?: emptyList())
    }
}

private class DominoesFly(val tile: Int, val from: Offset, val to: Offset, val s0: Float, val s1: Float, val v0: Boolean, val v1: Boolean, val up0: Boolean, val up1: Boolean, val a: Int, val b: Int)

@Composable
internal fun DominoesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { DominoesTable(game, state, store, mode) } }

@Composable
private fun DominoesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val last = remember(session) { runCatching { store.loadGameJson(store.saveSlotFor(slot))?.let { GameSaveJson.decodeFromString(DominoesState.serializer(), it) } }.getOrNull() }
    val saved = rememberSavedGame<DominoesState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Dominoes.new(level, Random.nextInt(1, 1_000_000), last?.players ?: 2, endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val round = remember(now) { Dominoes.round(now) }; val over = round.over; val turn = round.turn
    val person = friends || turn == 0
    val legal = remember(now) { round.legal() }
    var seen by remember(session) { mutableStateOf(0) }
    val viewer = if (friends) (if (seen in 0..1) seen else turn) else 0
    fun seatOf(p: Int) = if (friends) (if (p == viewer) 0 else 2) else dominoesSeat(now.players, p)
    val covered = friends && !over && turn != seen

    val fly = remember(session) { Animatable(1f) }; var flying by remember(session) { mutableStateOf<DominoesFly?>(null) }; var busy by remember(session) { mutableStateOf(false) }
    var chosen by remember(session) { mutableStateOf<Int?>(null) }; var dragAt by remember(session) { mutableStateOf<Offset?>(null) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var news by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var asking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<DominoesSpace?>(null) }
    val gained = if (over && round.winner >= 0) round.points else 0
    val finalScores = now.scores.mapIndexed { i, v -> if (over && i == round.winner) v + round.points else v }
    val matchDone = over && !now.endless && finalScores.any { it >= now.target }

    fun startMatch(players: Int) { store.playClip("domino_slide.wav", -2, .7f); now = Dominoes.new(level, Random.nextInt(1, 1_000_000), players, endless, friends, now.strength).copy(tally = now.tally); seen = 0; chosen = null; hint = null; ready = false }

    fun perform(m: Int) {
        val r = round; val p = r.turn; val sp = spaceNow; chosen = null; dragAt = null; hint = null
        if (m == Dominoes.PASS) { news = p to "Pass"; store.playClip("board_slide.wav", -4, .4f); now = Dominoes.play(now, m); scope.launch { sp?.let { word.say("Pass", seatPoint(it, seatOf(p))) }; delay(900); news = null }; return }
        val next = Dominoes.play(now, m); val after = Dominoes.round(next)
        if (sp == null) { now = next; return }
        val seat = seatOf(p); val mine = p == viewer && (!friends || !covered)
        val f: DominoesFly = if (m == Dominoes.DRAW) {
            val t = r.yard.last(); val (a, b) = Dominoes.pair(t); val n = after.hands[p].size
            val to = if (seat == 0) sp.hand(n - 1, n) else sp.backAt(seat, n - 1, n).first
            DominoesFly(t, sp.yard, to, sp.back, if (seat == 0) sp.handS(n) else sp.back, false, seat == 0 || seat == 2, false, seat == 0 && mine, a, b)
        } else {
            val t = m / 2; val i = r.hands[p].indexOf(t); val n = r.hands[p].size
            val from = if (seat == 0) sp.hand(i, n) else sp.backAt(seat, i, n).first
            val (s1, spots) = sp.line(after.first, after.left, after.right); val spot = spots.first { it.tile == t }
            DominoesFly(t, from, spot.c, if (seat == 0) sp.handS(n) else sp.back, s1, seat == 0 || seat == 2, spot.vertical, seat == 0, true, spot.a, spot.b)
        }
        now = next; busy = true; flying = f
        scope.launch {
            try {
                store.playClip(if (m == Dominoes.DRAW) "tile_lift.wav" else "domino_slide.wav", if (m == Dominoes.DRAW) 2 else 0, .6f)
                fly.snapTo(0f); fly.animateTo(1f, tween(if (m == Dominoes.DRAW) 330 else 420, easing = FastOutSlowInEasing))
                if (m != Dominoes.DRAW) { store.playClip("domino_click_${1 + (m / 2) % 3}.wav", 0, .85f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val (a, b) = Dominoes.pair(m / 2); if (a == b) sparks.burst(f.to, Color(0xFFFFE27A), f.s1, 8) }
                else store.playClip("tile_set.wav", 3, .45f)
            } finally { flying = null; busy = false }
        }
    }

    // The computer plays; a person who cannot play draws, and passes when the yard is empty.
    ComputerTurn(now.moves.size to now.round, !person && !over && !closed && legal.isNotEmpty(), { thinking = it }, { busy }, if (legal.size == 1) 380 else 640,
        think = { stop -> val place = now; Dominoes.think(place, if (endless) place.strength else place.level, stop) }) { m -> if (m in Dominoes.round(now).legal()) perform(m) }
    LaunchedEffect(now.moves.size, now.round, busy, covered) {
        if (!person || over || busy || covered || closed) return@LaunchedEffect
        if (legal.size == 1 && legal[0] >= Dominoes.DRAW) { delay(if (legal[0] == Dominoes.DRAW) 420 else 700); perform(legal[0]) }
    }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        delay(100); while (busy) delay(30)
        val w = round.winner
        if (w >= 0) { val good = friends || w == 0; spaceNow?.let { sp -> sparks.burst(seatPoint(sp, seatOf(w)), Color(0xFFFFD45E), sp.back * 2, 18) }
            if (good) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f) }
        if (endless && w == 0) store.updateVaultBestScore(game, finalScores[0])
        delay(1500); ready = true
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Dominoes.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val strength = if (endless) now.strength else level
    val myTurn = person && !over && !busy && !thinking && !covered && legal.any { it < Dominoes.DRAW }
    val card: @Composable (Modifier, Int, Boolean) -> Unit = { m, p, wide ->
        val bot = !friends && p != 0; val t = p == turn && !over
        val line = when {
            over && p == round.winner -> if (gained > 0) "+$gained points" else "Wins"
            news?.first == p -> news!!.second
            t && bot -> if (legal.firstOrNull() == Dominoes.DRAW) "Drawing" else "Thinking"
            t -> if (legal.firstOrNull() == Dominoes.DRAW) "Drawing" else if (covered) "Waiting" else "Your turn"
            else -> if (now.endless) "${finalScores[p]} points" else "${finalScores[p]} of ${now.target}"
        }
        // Three computers share one narrow row: score in big type, tiles left (or what they are doing) underneath, a smaller face, nothing on the right.
        val compact = now.players > 2 && p != 0
        val hand = round.hands[p].size
        val name = if (!compact) dominoesName(now, p) else if (now.endless) "${finalScores[p]}" else "${finalScores[p]}/${now.target}"
        val small = when {
            !compact -> line
            over && p == round.winner -> line
            news?.first == p -> news!!.second
            t -> if (legal.firstOrNull() == Dominoes.DRAW) "Draws" else "Turn"
            else -> if (hand == 1) "1 tile" else "$hand tiles"
        }
        SeatCard(m.semantics { if (compact) contentDescription = "${dominoesName(now, p)}: ${finalScores[p]} points, $hand tiles" }, dominoesFace(now, p), name, small, t, if (over && round.winner == p) Mood.HAPPY else Mood.CALM, bot && thinking && t, face = if (wide || now.players == 2 || p == 0) 40.dp else 28.dp) {
            if (!compact) {
                Text("$hand", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Look.InkSoft, modifier = Modifier.semantics { contentDescription = "$hand tiles" })
                Canvas(Modifier.size(12.dp, 22.dp)) { drawDomino(center, size.width * .9f, true, 0, 0, up = false) }
            }
            if (p == 0) LookIcon(Icons.Rounded.Replay, "Start again", plain = true, size = 40.dp, on = true) { store.playTap(); asking = true }
        }
    }
    BoardTable(
        above = { m, wide -> Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (p in (1 until now.players).sortedBy { listOf(1, 2, 3).indexOf(dominoesSeat(now.players, it)) }) card(Modifier.weight(1f), p, wide) } },
        below = { m, wide -> card(m, 0, wide) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = Dominoes.canUndo(now) && !busy && !thinking && !over && !closed && person && !covered) { now = Dominoes.undo(now); chosen = null; hint = null; store.playClip("tile_lift.wav") } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || looking, ready = myTurn) { if (hint == null && !looking) { store.playTap(); looking = true } } },
            { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) },
            { if (friends) ToolTile(it, Icons.Rounded.Replay, "New game", ready = now.moves.isNotEmpty() || now.round > 1) { store.playTap(); asking = true } else if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless) }) },
        ratio = { wide -> if (wide) 1.45f else .80f }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val density = LocalDensity.current; val ink = rememberTextMeasurer()
            val sp = remember(w, h, now.players) { DominoesSpace(w.toFloat(), h.toFloat(), now.players) }; SideEffect { spaceNow = sp }
            val felt = remember(w, h) { boardPicture(w, h, density) { drawDominoesTable(sp) } }
            val pulse = rememberPulse(myTurn || hint != null)
            val hand = round.hands[viewer]; val handN = hand.size
            val f = flying; val hiddenTile = f?.tile
            val (s, spots) = remember(now, w, h) { sp.line(round.first, round.left, round.right) }
            /** Where a tile would go at each end it fits. */
            fun ghosts(t: Int): List<Pair<Int, DominoesSpot>> = (0..1).filter { side -> t * 2 + side in legal }.mapNotNull { side ->
                if (round.first < 0) return@mapNotNull side to DominoesSpot(t, sp.area.center, Dominoes.pair(t).let { it.first == it.second }, Dominoes.pair(t).first, Dominoes.pair(t).second)
                val e = if (side == 0) round.leftEnd else round.rightEnd; val (a, b) = Dominoes.pair(t); val pl = DominoesPlaced(t, e, if (a == e) b else a)
                val (_, sps) = sp.line(round.first, if (side == 0) round.left + pl else round.left, if (side == 1) round.right + pl else round.right); sps.firstOrNull { it.tile == t }?.let { side to it } }
            val sNow by rememberUpdatedState(s); val canPlay by rememberUpdatedState(myTurn); val handNow by rememberUpdatedState(hand); val ghostOf by rememberUpdatedState(::ghosts); val go by rememberUpdatedState({ m: Int -> perform(m) })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Dominoes table. Open ends ${if (round.first < 0) "none" else "${round.leftEnd} and ${round.rightEnd}"}. Your tiles: ${hand.joinToString { Dominoes.pair(it).let { (a, b) -> "$a $b" } }}. ${round.yard.size} in the yard." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!canPlay) return@awaitEachGesture
                        val hs = sp.handS(handNow.size)
                        val picked = handNow.indices.firstOrNull { i -> val c = sp.hand(i, handNow.size); abs(down.position.x - c.x) < hs * .58f && abs(down.position.y - c.y) < hs * 1.25f }?.let { handNow[it] }
                        val sel = chosen
                        if (picked == null) {
                            // A touch on a lit end places the chosen tile there.
                            if (sel != null) ghostOf(sel).minByOrNull { (it.second.c - down.position).getDistance() }?.takeIf { (it.second.c - down.position).getDistance() < sNow * 1.6f }?.let { down.consume(); go(sel * 2 + it.first); return@awaitEachGesture }
                            chosen = null; return@awaitEachGesture
                        }
                        down.consume(); val options = ghostOf(picked)
                        if (options.isEmpty()) { store.playClip("board_slide.wav", 0, .3f); chosen = null; return@awaitEachGesture }
                        chosen = picked; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("tile_lift.wav", 0, .4f)
                        var moved = false
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); if ((ch.position - down.position).getDistance() > hs * .4f) { moved = true; dragAt = ch.position }; if (ch.changedToUp() || !ch.pressed) break }
                        val at = dragAt; dragAt = null
                        if (moved && at != null) { val near = options.minByOrNull { (it.second.c - at).getDistance() }!!; if ((near.second.c - at).getDistance() < sNow * 2.2f || options.size == 1 && at.y < sp.handZone.top) go(picked * 2 + near.first) }
                        else if (options.size == 1) go(picked * 2 + options[0].first)
                    }
                }) {
                drawImage(felt); val q = pulse()
                // The yard: a loose heap of face-down tiles.
                val yr = Random(now.seed); for (i in 0 until round.yard.size - (if (f != null && f.from == sp.yard && fly.value < 1f) 1 else 0)) { val o = sp.yard + Offset((yr.nextFloat() - .5f) * sp.back * 3.6f, (yr.nextFloat() - .5f) * sp.back * 1.6f); rotate(yr.nextFloat() * 70f - 35f, o) { drawDomino(o, sp.back, false, 0, 0, up = false) } }
                if (round.yard.isNotEmpty()) dominoesChip(ink, "${round.yard.size}", sp.yard + Offset(sp.back * 2.6f, sp.back * 1.2f), sp.back * .9f)
                // The others' tiles, face down; shown face up when the round is over.
                for (p in 0 until now.players) { if (p == viewer) continue; val seat = seatOf(p); val hp = round.hands[p]; val n = hp.size - (if (f != null && f.tile in hp) 1 else 0)
                    for (i in 0 until n) { val (o, v) = sp.backAt(seat, i, hp.size); val (a, b) = Dominoes.pair(hp[i]); drawDomino(o, if (over) sp.back * 1.05f else sp.back, v, a, b, up = over && !busy) } }
                // The line.
                for (sp0 in spots) { if (sp0.tile == hiddenTile) continue; drawDomino(sp0.c, s, sp0.vertical, sp0.a, sp0.b) }
                if (spots.isEmpty() && f == null && !over) { val c = sp.area.center; drawRoundRect(Color.White.copy(alpha = .10f + .08f * q), c - Offset(s, s / 2), Size(s * 2, s), CornerRadius(s * .2f), style = Stroke(s * .05f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * .2f, s * .14f)))) }
                // Lit ends for the chosen tile, or the hint.
                val lit = chosen ?: hint?.takeIf { it < Dominoes.DRAW }?.div(2)
                if (lit != null && f == null) for ((side, g) in ghosts(lit)) { if (hint != null && chosen == null && hint!! % 2 != side) continue
                    val gw = if (g.vertical) s else s * 2; val gh = if (g.vertical) s * 2 else s; val o = g.c - Offset(gw / 2, gh / 2)
                    drawRoundRect(Color(0xFFFFE27A).copy(alpha = .22f + .18f * q), o, Size(gw, gh), CornerRadius(s * .18f)); drawRoundRect(Color(0xFFFFE27A), o, Size(gw, gh), CornerRadius(s * .18f), style = Stroke(s * .07f)) }
                // My hand, standing at the bottom.
                val hs = sp.handS(handN)
                for ((i, t) in hand.withIndex()) {
                    if (t == hiddenTile && f?.up1 == true && fly.value < 1f) continue
                    if (t == chosen && dragAt != null) continue
                    val (a, b) = Dominoes.pair(t); val can = myTurn && legal.any { it < Dominoes.DRAW && it / 2 == t }
                    val up = !covered && (!friends || viewer == turn || over)
                    drawDomino(sp.hand(i, handN), hs, true, a, b, up = up, lift = if (t == chosen) .7f else if (can) .18f + .1f * q else 0f, dim = if (myTurn && !can) 1f else 0f, glow = if (hint?.div(2) == t && chosen == null) q else if (t == chosen) 1f else 0f)
                }
                chosen?.let { t -> dragAt?.let { at -> val (a, b) = Dominoes.pair(t); drawDomino(at, hs, true, a, b, lift = .9f) } }
                if (f != null) { val k = fly.value; val c = boardGlide(f.from, f.to, k); val sz = f.s0 + (f.s1 - f.s0) * k; val lift = liftAt(k) * .8f
                    drawDomino(c, sz, if (k < .5f) f.v0 else f.v1, f.a, f.b, up = if (k < .5f) f.up0 else f.up1, lift = lift) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            if (covered && !busy) AskCard("Pass the phone", "${dominoesName(now, turn)}, it is your turn. Keep your tiles hidden from the others.", listOf("Show my tiles" to { store.playTap(); seen = turn })) { }
            val w0 = round.winner
            RoundCard(ready && over && !closed, if (w0 >= 0) dominoesFace(now, w0) else 0, if (w0 == 0 || friends) Mood.HAPPY else Mood.CALM,
                when { w0 < 0 -> "Blocked: a tie"; matchDone -> if (friends) "${dominoesName(now, w0)} wins the match!" else if (Dominoes.leader(now.copy(scores = finalScores)) == 0) "You win the match!" else "${dominoesName(now, Dominoes.leader(now.copy(scores = finalScores)))} wins the match"; w0 == 0 && !friends -> "You win the round"; else -> "${dominoesName(now, w0)} wins the round" },
                (if (round.blocked && w0 >= 0) "Blocked: fewest pips wins. " else "") + (if (gained > 0) "+$gained points. " else "") + (0 until now.players).joinToString("  ·  ") { "${dominoesName(now, it)} ${finalScores[it]}" } + if (now.endless) "" else "\nFirst to ${now.target}",
                null, "" to "", if (matchDone) (if (mode == BoardMode.LEVELS) "Finish" else "New match") else "Next round") {
                store.playTap()
                if (matchDone && mode == BoardMode.LEVELS) { closed = true; val win = Dominoes.leader(now.copy(scores = finalScores)) == 0
                    if (win) store.recordVaultWin(game, Dominoes.score(now.copy(scores = finalScores)), "You reached ${finalScores[0]} points", Dominoes.stars(now)) else store.recordVaultLoss(game, "${dominoesName(now, Dominoes.leader(now.copy(scores = finalScores)))} reached ${finalScores.max()} points", "Shed your heavy tiles early and keep a number you hold many of open.") }
                else if (matchDone) { val win = Dominoes.leader(now.copy(scores = finalScores)) == 0; now = Dominoes.new(level, Random.nextInt(1, 1_000_000), now.players, endless, friends, now.strength).copy(tally = if (win) now.tally.youWon() else now.tally.theyWon()); seen = 0 }
                else { val up = if (endless) (if (w0 == 0) 1 else if (w0 > 0) -1 else 0) else 0; now = Dominoes.nextRound(now, Random.nextInt(1, 1_000_000)).let { it.copy(strength = (it.strength + up).coerceAtLeast(1)) }; seen = if (friends) -1 else 0 }
                ready = false; store.playClip("domino_slide.wav", -3, .6f)
            }
        }
    }
    if (asking) AskCard(if (friends) "Start a new game?" else "Start a new match?", if (friends) "The scores go back to nothing." else "How many computers would you like to play against?",
        (if (friends) listOf("New game" to { asking = false; startMatch(2) }) else listOf("One computer" to { asking = false; startMatch(2) }, "Two computers" to { asking = false; startMatch(3) }, "Three computers" to { asking = false; startMatch(4) })) + ("Keep playing" to { asking = false })) { asking = false }
}

private fun seatPoint(sp: DominoesSpace, seat: Int) = when (seat) { 0 -> Offset(sp.felt.center.x, sp.handZone.top); 1 -> Offset(sp.felt.left + sp.back * 4, sp.area.center.y); 2 -> Offset(sp.felt.center.x, sp.felt.top + sp.back * 3); else -> Offset(sp.felt.right - sp.back * 4, sp.area.center.y) }

private fun DrawScope.dominoesChip(ink: TextMeasurer, text: String, at: Offset, h: Float) {
    val t = ink.measure(text, TextStyle(Look.Ink, fontSize = (h * .72f).toSp(), fontWeight = FontWeight.Black)); val w = max(h * 1.4f, t.size.width + h * .6f)
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(at.x - w / 2, at.y - h / 2 + h * .08f), Size(w, h), CornerRadius(h / 2)); drawRoundRect(Look.Cream, Offset(at.x - w / 2, at.y - h / 2), Size(w, h), CornerRadius(h / 2))
    drawText(t, topLeft = Offset(at.x - t.size.width / 2f, at.y - t.size.height / 2f))
}

/** A card table: a walnut edge round deep green baize, with a soft light in the middle. */
private fun DrawScope.drawDominoesTable(sp: DominoesSpace) {
    val all = Rect(0f, 0f, size.width, size.height); val r = CornerRadius(sp.e * 2.2f)
    drawRoundRect(Color(0xFF2B1609), all.topLeft, all.size, r)
    drawWoodFrame(all, sp.e * 1.15f, Woods.Walnut, sp.e * 2.2f, brass = false)
    val f = sp.felt; drawRect(DominoesFelt, f.topLeft, f.size)
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2E8A66), DominoesFelt, Color(0xFF0F3F2C)), f.center, max(f.width, f.height) * .75f), f.topLeft, f.size)
    val rng = Random(5); repeat((f.width * f.height / 90f).toInt().coerceAtMost(26000)) { val o = Offset(f.left + rng.nextFloat() * f.width, f.top + rng.nextFloat() * f.height); drawCircle(if (rng.nextBoolean()) Color.White.copy(alpha = .035f) else Color.Black.copy(alpha = .05f), .9f + rng.nextFloat(), o) }
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), f.top, f.top + sp.e * 1.5f), f.topLeft, Size(f.width, sp.e * 1.5f))
    // A faint stitched line where the hand rests.
    val y = sp.handZone.top; drawLine(Color.White.copy(alpha = .10f), Offset(f.left + sp.e, y), Offset(f.right - sp.e, y), sp.e * .08f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(sp.e * .5f, sp.e * .35f)))
}

// ==================== COVER AND GUIDE ====================

internal val DominoesCover: DrawScope.(TextMeasurer) -> Unit = {
    val s = minOf(size.width, size.height) * .16f; val c = center
    drawDomino(c + Offset(-s * 1.6f, -s * .2f), s, false, 3, 5); drawDomino(c + Offset(s * .9f, -s * .2f), s, true, 5, 5); drawDomino(c + Offset(s * 2.4f, -s * .2f), s, false, 5, 2)
    rotate(-12f, c) { drawDomino(c + Offset(-s * .7f, s * 1.9f), s * .9f, true, 6, 6, lift = .3f) }; rotate(10f, c) { drawDomino(c + Offset(s * .6f, s * 1.9f), s * .9f, true, 1, 4, lift = .3f) }
    drawDomino(c + Offset(-s * 1.2f, -s * 2.1f), s * .8f, false, 0, 0, up = false)
}

private fun dominoesSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.dominoesFeltPage() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2E8A66), DominoesFelt, Color(0xFF0F3F2C)), center, size.maxDimension * .7f), Offset(size.width * .04f, size.height * .06f), Size(size.width * .92f, size.height * .88f), CornerRadius(size.minDimension * .08f)) }

internal val DominoesGuide = listOf(
    GuidePage("Match the numbers", "Play a tile whose number matches an open end of the line. A double lies across.", 3.6f) { t, _ ->
        dominoesFeltPage(); val s = size.minDimension * .12f; val c = center - Offset(0f, s * .6f); val k = dominoesSwell(t, 1.2f, 1.9f)
        drawDomino(c + Offset(-s * 1.5f, 0f), s, false, 2, 4); drawDomino(c + Offset(s * 1f, 0f), s, true, 4, 4)
        val g = c + Offset(s * 2.5f, 0f); if (k < 1f) drawRoundRect(Color(0xFFFFE27A).copy(alpha = .8f), g - Offset(s, s / 2), Size(s * 2, s), CornerRadius(s * .18f), style = Stroke(s * .07f))
        val from = Offset(size.width * .6f, size.height * .82f); drawDomino(boardGlide(from, g, k), s, k > .5f, 4, 1, lift = liftAt(k) * .8f)
        drawFinger(boardGlide(from, g, k) + Offset(0f, s * .5f), s * 1.4f, 1f - dominoesSwell(t, 1.9f, 2.3f), pressed = t > .9f)
    },
    GuidePage("No match? Draw", "If nothing fits, tiles are drawn from the yard until one does. With the yard empty, you pass.", 3.4f) { t, _ ->
        dominoesFeltPage(); val s = size.minDimension * .1f; val yard = Offset(size.width * .26f, size.height * .3f)
        val rng = Random(3); repeat(5) { val o = yard + Offset((rng.nextFloat() - .5f) * s * 2.4f, (rng.nextFloat() - .5f) * s); rotate(rng.nextFloat() * 60f - 30f, o) { drawDomino(o, s * .7f, false, 0, 0, up = false) } }
        for (i in 0..2) { val k = dominoesSwell(t, .5f + i * .8f, 1.1f + i * .8f); if (k <= 0f) continue; val to = Offset(size.width * (.38f + i * .14f), size.height * .76f); drawDomino(boardGlide(yard, to, k), s * (.7f + .3f * k), k > .5f, listOf(6, 5, 3)[i], listOf(6, 2, 1)[i], up = k > .5f, lift = liftAt(k)) }
    },
    GuidePage("Empty your hand", "The first to play every tile wins the round and scores the pips left in the other hands.", 3.6f) { t, _ ->
        dominoesFeltPage(); val s = size.minDimension * .1f; val n = 4 - (t / .7f).toInt().coerceIn(0, 4)
        for (i in 0 until 4) { val o = Offset(size.width * (.32f + i * .12f), size.height * .74f); if (i < n) drawDomino(o, s, true, i + 1, 6 - i) }
        if (n == 0) { val p = .5f + .5f * kotlin.math.sin(t * 6f); drawCircle(Color(0xFFFFE27A).copy(alpha = .4f + .4f * p), s * 1.5f, Offset(size.width / 2, size.height * .4f), style = Stroke(s * .2f)) }
        drawFace(0, Offset(size.width / 2, size.height * .4f), s * 1.2f, if (n == 0) Mood.HAPPY else Mood.CALM)
    },
    GuidePage("Grow with the computer", "It learns to remember who could not play. Use the restart button to play one, two or three computers, or play a friend.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * kotlin.math.sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val s = size.minDimension * .06f; for (i in 0..4) drawDomino(Offset(size.width * (.14f + .18f * i), size.height * .76f), s, true, i, i + 1, up = i <= n)
    }
)
