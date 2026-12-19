package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.Unblock
import com.topgames.core.games.UnblockBlock
import com.topgames.core.games.UnblockState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Unblock: maple blocks on a green baize tray in a walnut frame. Slide them aside and let the red block glide out of the brass gate.

@Composable
internal fun UnblockGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<UnblockState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.shapes.size && it.start.size == it.shapes.size }
        PreparePuzzle(session, saved, {
            if (endless) Unblock.new(level, Random.nextInt(1, Int.MAX_VALUE), true, unblockGrade(prefs)) else if (state.dailyModeActive) Unblock.new(level, currentEpochDay().toInt() * 37 + 61, grade = 2) else Unblock.new(level, levelSeed(level, 61))
        }) { UnblockTable(game, state, store, prefs, endless, it) }
    }
}
private fun unblockGrade(prefs: PuzzlePrefs) = prefs.number("grade", 1)

@Composable
private fun UnblockTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: UnblockState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<UnblockState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardSize by remember(session) { mutableStateOf(0f) }; var picked by remember(session) { mutableStateOf(-1) }; var chosen by remember(session) { mutableStateOf(-1) }
    val dragAt = remember(session) { mutableFloatStateOf(0f) }
    // Where each block is drawn; they follow the rules with a spring. Made again for every new board.
    val shown = remember(session, now.shapes, now.start) { List(now.shapes.size) { Animatable(now.cells[it].toFloat()) } }
    val lift = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val out = remember(session) { Animatable(0f) }; val hop = remember(session) { Animatable(0f) }
    val bump = remember(session) { Animatable(0f) }; var bumped by remember(session) { mutableStateOf(-1) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.25f, tween(520)) } else glow.snapTo(0f) }
    LaunchedEffect(now.cells, shown) { for (k in shown.indices) if (k != picked && shown[k].targetValue != now.cells[k].toFloat()) launch { shown[k].animateTo(now.cells[k].toFloat(), spring(dampingRatio = .72f, stiffness = 420f)) } }
    fun prepareNext() { if (endless) { val g = unblockGrade(prefs); ahead.prepare(g) { Unblock.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) } } }
    LaunchedEffect(session) { prepareNext() }

    val geo = UnblockGeo(boardSize, now.size)
    suspend fun next(done: Int, points: Int) {
        val g = unblockGrade(prefs); val f = ahead.take(g) { Unblock.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); out.snapTo(0f); hop.snapTo(0f); hint = null; chosen = -1; finished = false
        store.playClip("board_slide.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; chosen = -1
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.playClip("metro_slide.wav", 2, .55f)
            out.animateTo(1f, tween(620, easing = FastOutLinearInEasing))
            sparks.burst(geo.gate, UnblockSparks[0], geo.u * 1.4f, 12, 1f); sparks.burst(geo.gate, UnblockSparks[1], geo.u, 8, .8f)
            launch { for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .7f); delay(150) } }
            hop.animateTo(1f, tween(900, easing = LinearEasing))
            val stars = Unblock.stars(now)
            if (endless) { val points = now.points + Unblock.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "Out in par!" else listOf("Free!", "Out it goes!", "Well done!").random(); delay(1200); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, Unblock.score(now), if (stars == 3) "Out in par!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (Unblock.solved(now)) { shown[0].snapTo(now.cells[0].toFloat()); delay(600); finish() } }

    fun place(k: Int, to: Int, join: Boolean = false) {
        val before = now; now = Unblock.slide(now, k, to, join); if (now === before) return
        hint = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playClip(if (k == 0) "tile_set.wav" else "wood_piece_place_heavy.wav", if (k == 0) 3 else 0, .55f)
        if (Unblock.solved(now)) finish()
    }
    fun change(to: UnblockState) { if (finished || to == now) return; now = to; hint = null; store.playClip("board_slide.wav", gain = .4f); if (Unblock.solved(now)) finish() }
    fun askHint() {
        if (finished || thinking || hint != null) return
        thinking = true
        scope.launch {
            val at = now; val h = withContext(Dispatchers.Default) { Unblock.hint(at) }; thinking = false
            if (h != null && !finished && now == at) { hint = h; chosen = -1; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
        }
    }
    fun follow() { val h = hint ?: return; hint = null; store.playClip("wood_piece_lift.wav", gain = .5f); place(h.at.first(), h.put) }
    fun nudge(k: Int) { bumped = k; scope.launch { bump.snapTo(1f); bump.animateTo(0f, tween(380)) }; store.playClip("wood_capture_thock.wav", -2, .3f) }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            k == Key.Tab -> { chosen = if (chosen < 0) 0 else (chosen + (if (e.isShiftPressed) now.shapes.size - 1 else 1)) % now.shapes.size; store.playClip("wood_piece_lift.wav", gain = .3f); true }
            go != null && !finished -> {
                if (chosen < 0) chosen = 0
                val b = UnblockBlock.of(now.shapes[chosen]); val d = if (b.upright) go.second else go.first
                if (d != 0) { val to = now.cells[chosen] + d; if (to in Unblock.range(now, chosen)) place(chosen, to, join = true) else nudge(chosen) }
                true
            }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(Unblock.redo(now)); true }
            k == Key.Z && cmd -> { change(Unblock.undo(now)); true }
            k == Key.R -> { change(Unblock.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} freed" else "") + "  ·  ${Unblock.Grades[now.grade]}" else if (state.dailyModeActive) "Today's puzzle" else "Level ${now.level}  ·  ${Unblock.Grades[now.grade]}"),
                    if (finished) "Free!  ·  ${now.moves} moves" else "Moves ${now.moves}  ·  par ${now.par}", null, { options = true; store.playTap() }) {
                    val stars = Unblock.stars(now)
                    Canvas(Modifier.size(70.dp, 26.dp).semantics { contentDescription = "$stars stars if you finish now" }) { for (i in 0..2) unblockStar(Offset(size.width * (.17f + .33f * i), size.height * .52f), size.height * .46f, i < stars) }
                }
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    UnblockMeter(now.moves, now.par, if (low) 46.dp else 54.dp)
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(Unblock.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(Unblock.redo(now)) }) else null, buildList {
                        add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(Unblock.restart(now)) })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished && !thinking) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                    }
                }
            }
        ) { _ ->
            val nowState by rememberUpdatedState(now); val placeNow by rememberUpdatedState(::place); val nudgeNow by rememberUpdatedState(::nudge)
            val view = UnblockView(now, shown, picked, { dragAt.floatValue }, { lift.value }, hint, { glow.value }, { rise.value }, { out.value }, { hop.value }, chosen, bumped, { bump.value })
            UnblockBoard(view, Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }
                .semantics { contentDescription = unblockSay(now) }
                .pointerInput(session, now.shapes, now.start) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); val s = nowState; if (finished) return@awaitEachGesture
                        val g = UnblockGeo(size.width.toFloat(), s.size); val k = unblockPick(s, g, down.position) ?: return@awaitEachGesture
                        down.consume(); val b = UnblockBlock.of(s.shapes[k]); val from = s.cells[k]; val r = Unblock.range(s, k)
                        picked = k; chosen = -1; dragAt.floatValue = shown[k].value; val grabbedAt = shown[k].value
                        scope.launch { lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 700f)) }
                        store.playClip("wood_piece_lift.wav", gain = .45f)
                        var lastCell = from; var atEdge = false
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; c.consume()
                            val d = (if (b.upright) c.position.y - down.position.y else c.position.x - down.position.x) / g.u
                            val want = grabbedAt + d; val p = want.coerceIn(r.first.toFloat(), r.last.toFloat()); dragAt.floatValue = p
                            val cell = p.roundToInt(); if (cell != lastCell) { lastCell = cell; store.playClip("wood_piece_lift.wav", cell, .16f) }
                            val pressing = want < r.first - .12f || want > r.last + .12f; if (pressing && !atEdge) store.playClip("wood_capture_thock.wav", -3, .22f); atEdge = pressing
                        }
                        val to = dragAt.floatValue.roundToInt().coerceIn(r.first, r.last)
                        scope.launch { shown[k].snapTo(dragAt.floatValue); picked = -1; launch { lift.animateTo(0f, spring(dampingRatio = .7f, stiffness = 500f)) }; shown[k].animateTo(to.toFloat(), spring(dampingRatio = .62f, stiffness = 520f)) }
                        if (to != from) placeNow(k, to, false) else if (r.first == r.last) nudgeNow(k)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How hard?", "Starts a new board", Unblock.Grades, unblockGrade(prefs)) { prefs.set("grade", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            else Text("Drag a block along its length. Free the red block in as few moves as the par for three stars.", color = Look.InkSoft)
        }
    }
}

/** How many moves keep three, two or one star: a brass track with the red block riding along it. */
@Composable
private fun UnblockMeter(moves: Int, par: Int, height: androidx.compose.ui.unit.Dp) {
    val ink = rememberPuzzleInk(); val two = par + maxOf(2, par / 3); val end = two + maxOf(3, par / 2)
    val shownMoves by androidx.compose.animation.core.animateFloatAsState(moves.toFloat(), spring(dampingRatio = .7f, stiffness = 300f))
    androidx.compose.material3.Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$moves moves. Par is $par: up to $par moves gives three stars, up to $two gives two." }, shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            val y = size.height * .55f; val w = size.width; val th = size.height * .16f
            fun x(m: Float) = w * (m / end).coerceIn(0f, 1f)
            val zones = listOf(0f to par + .5f, par + .5f to two + .5f, two + .5f to end.toFloat())
            val tones = listOf(Color(0xFFFFC94A), Color(0xFFD7D2E0), Color(0xFFE2A577))
            for ((i, z) in zones.withIndex()) drawRoundRect(tones[i].copy(alpha = if (Look.dark) .75f else 1f), Offset(x(z.first), y - th / 2), Size(x(z.second) - x(z.first), th), CornerRadius(th / 2))
            for ((i, z) in zones.withIndex()) { val c = (x(z.first) + x(z.second)) / 2; val r = size.height * .13f; for (k in 0 until 3 - i) unblockStar(Offset(c + (k - (2 - i) / 2f) * r * 2.1f, size.height * .22f), r, true) }
            with(ink) { word("par $par", Offset(x(par + .5f), size.height * .86f), size.height * .19f, Look.InkSoft, FontWeight.Bold) }
            val mx = x(shownMoves); val bw = size.height * .62f; val bh = size.height * .36f
            drawRoundRect(Color.Black.copy(alpha = .18f), Offset(mx - bw / 2 + 2f, y - bh / 2 + 3f), Size(bw, bh), CornerRadius(bh * .3f))
            drawRoundRect(Brush.verticalGradient(listOf(UnblockTone.red[0], UnblockTone.red[1]), y - bh / 2, y + bh / 2), Offset(mx - bw / 2, y - bh / 2), Size(bw, bh), CornerRadius(bh * .3f))
            with(ink) { word("$moves", Offset(mx, y), bh * .68f, Color.White, FontWeight.Black) }
        }
    }
}

private fun unblockSay(s: UnblockState): String {
    val gap = s.size - Unblock.blocks(s)[0].long - s.cells[0]
    return "Unblock board, ${s.size} by ${s.size}, ${s.shapes.size} blocks. The red block is $gap squares from the gate. Moves ${s.moves}, par ${s.par}."
}

/** The block under [p], or the nearest one when the finger lands just beside it. */
private fun unblockPick(s: UnblockState, g: UnblockGeo, p: Offset): Int? {
    var best: Int? = null; var near = g.u * .42f
    for ((k, b) in Unblock.blocks(s).withIndex()) {
        val r = g.rect(b, s.cells[k].toFloat()); val dx = maxOf(r.left - p.x, 0f, p.x - r.right); val dy = maxOf(r.top - p.y, 0f, p.y - r.bottom); val d = kotlin.math.hypot(dx, dy)
        if (d < near || d == 0f) { near = d; best = k; if (d == 0f) break }
    }
    return best
}

// ==================== THE TRAY ====================

/** Where things are on a board [w] wide: the walnut rim, the baize and one square [u]. */
private class UnblockGeo(val w: Float, val n: Int) {
    val u = w / (n + 2 * RIM); val rim = u * RIM; val o = Offset(rim, rim)
    fun rect(b: UnblockBlock, at: Float): Rect { val x = if (b.upright) b.lane.toFloat() else at; val y = if (b.upright) at else b.lane.toFloat(); return Rect(o.x + x * u, o.y + y * u, o.x + (x + if (b.upright) 1 else b.long) * u, o.y + (y + if (b.upright) b.long else 1) * u) }
    val gate get() = Offset(w - rim * .5f, o.y + 2.5f * u)
    companion object { const val RIM = .46f }
}

private val UnblockSparks = listOf(Color(0xFFFFD27A), Color(0xFFFF6E5E), Color(0xFFFFF1C9))

private object UnblockTone {
    val walnut get() = if (Look.dark) listOf(Color(0xFF5A3720), Color(0xFF3E2414), Color(0xFF2A160B)) else listOf(Color(0xFF8E5A33), Color(0xFF6A3E1F), Color(0xFF4A2812))
    val baize get() = if (Look.dark) Color(0xFF1D4038) else Color(0xFF2F6F5F)
    val baizeLow get() = if (Look.dark) Color(0xFF14302A) else Color(0xFF235748)
    val lane get() = if (Look.dark) Color(0xFF26554A) else Color(0xFF3D8572)
    val brass = listOf(Color(0xFFFFE6A0), Color(0xFFE2B457), Color(0xFF9C6F22))
    /** Maple, birch and teak for the blocks; a darker walnut for the long ones. */
    val woods = listOf(
        listOf(Color(0xFFF6D7A0), Color(0xFFE4B572), Color(0xFFB27C40)), listOf(Color(0xFFFAE8C4), Color(0xFFEBCB93), Color(0xFFBE965A)),
        listOf(Color(0xFFEDBE88), Color(0xFFD69A5D), Color(0xFFA3693A))
    )
    val long = listOf(Color(0xFFD9A273), Color(0xFFBF8150), Color(0xFF85502B))
    val red = listOf(Color(0xFFFF7A66), Color(0xFFE23A32), Color(0xFF981C1F))
}

/** Walnut rim with grain, a recessed baize bed with soft square sockets, a lighter lane to the brass gate. */
private fun DrawScope.unblockTray(n: Int, exitRow: Int) {
    val g = UnblockGeo(size.width, n); val u = g.u; val rim = g.rim; val wal = UnblockTone.walnut; val r = CornerRadius(rim * 1.1f)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(rim * .04f * i, rim * .14f * i), size, r)
    drawRoundRect(wal[2], Offset(0f, rim * .1f), size, r)
    drawRoundRect(Brush.linearGradient(listOf(wal[0], wal[1], wal[2]), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    val grain = Random(17)
    clipRect { for (k in 0 until 34) { val y = grain.nextFloat() * size.height; val bend = (grain.nextFloat() - .5f) * rim; val p = Path().apply { moveTo(0f, y); cubicTo(size.width * .3f, y + bend, size.width * .7f, y - bend, size.width, y + bend * .4f) }; drawPath(p, wal[2].copy(alpha = .12f + grain.nextFloat() * .16f), style = Stroke(rim * (.03f + grain.nextFloat() * .06f))) } }
    drawRoundRect(Color.White.copy(alpha = if (Look.dark) .12f else .28f), Offset(rim * .06f, rim * .06f), Size(size.width - rim * .12f, size.height - rim * .12f), r, style = Stroke(rim * .08f))
    // The gate: a cut through the right side of the rim, lined with brass.
    val gy = g.o.y + exitRow * u; val gx = g.o.x + n * u
    drawRect(UnblockTone.baizeLow, Offset(gx, gy), Size(rim + 2f, u))
    val bed = Size(n * u, n * u); val br = CornerRadius(u * .16f)
    drawRoundRect(Brush.verticalGradient(listOf(UnblockTone.baizeLow, UnblockTone.baize), g.o.y, g.o.y + u * 1.2f), g.o, bed, br)
    drawRect(UnblockTone.lane.copy(alpha = .55f), Offset(g.o.x, gy + u * .08f), Size(n * u + rim, u * .84f))
    for (i in 0 until n * n) {
        val p = g.o + Offset(i % n * u + u * .07f, i / n * u + u * .07f); val s = Size(u * .86f, u * .86f); val cr = CornerRadius(u * .14f)
        drawRoundRect(Color.Black.copy(alpha = .16f), p, s, cr); drawRoundRect(lerp(UnblockTone.baize, Color.White, .05f), p + Offset(u * .02f, u * .03f), Size(s.width - u * .02f, s.height - u * .03f), cr)
    }
    for (side in listOf(gy, gy + u)) { drawLine(UnblockTone.brass[2], Offset(gx - u * .04f, side + 1.5f), Offset(size.width - rim * .1f, side + 1.5f), u * .07f, StrokeCap.Round); drawLine(UnblockTone.brass[1], Offset(gx - u * .04f, side), Offset(size.width - rim * .1f, side), u * .05f, StrokeCap.Round) }
    for (k in 0..1) { val cx = gx + rim * (.30f + .34f * k); val cy = gy + u / 2; val a = u * .11f; drawPath(Path().apply { moveTo(cx - a * .6f, cy - a); lineTo(cx + a * .5f, cy); lineTo(cx - a * .6f, cy + a) }, UnblockTone.brass[0].copy(alpha = .85f), style = Stroke(u * .045f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    drawInnerShade(g.o, bed, br.x, u * .22f)
}

/** One wooden block, lit from the upper left, with grain along its length. [lift] raises it under a finger. */
private fun DrawScope.unblockBlock(r: Rect, upright: Boolean, tone: List<Color>, hero: Boolean, seed: Int, lift: Float = 0f, alpha: Float = 1f, ghost: Boolean = false) {
    val u = minOf(r.width, r.height); val g = u * .06f; val o = Offset(r.left + g, r.top + g - lift * u * .06f); val s = Size(r.width - 2 * g, r.height - 2 * g); val cr = CornerRadius(u * .2f)
    if (ghost) { drawRoundRect(Color.White.copy(alpha = .22f * alpha), o, s, cr); drawRoundRect(Color.White.copy(alpha = .75f * alpha), o, s, cr, style = Stroke(u * .05f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(u * .16f, u * .1f)))); return }
    val drop = u * (.07f + .10f * lift)
    drawRoundRect(Color.Black.copy(alpha = (.20f + .08f * lift) * alpha), o + Offset(drop * .5f, drop * 1.1f), s, cr)
    drawRoundRect(Color.Black.copy(alpha = .10f * alpha), o + Offset(drop * .2f, drop * 1.8f), Size(s.width + drop * .4f, s.height), cr)
    drawRoundRect(tone[2], o, s, cr, alpha = alpha)
    val face = Size(s.width, s.height - u * .07f)
    drawRoundRect(Brush.linearGradient(listOf(tone[0], tone[1], lerp(tone[1], tone[2], .25f)), o, o + Offset(s.width, s.height)), o, face, cr, alpha = alpha)
    val rnd = Random(seed * 31 + 7)
    if (!hero) clipRect(o.x, o.y, o.x + face.width, o.y + face.height) {
        for (k in 0 until 6) {
            val t = (k + .4f + rnd.nextFloat() * .5f) / 6.5f; val bend = (rnd.nextFloat() - .5f) * u * .16f; val w = u * (.012f + rnd.nextFloat() * .025f)
            val p = Path().apply { if (upright) { val x = o.x + face.width * t; moveTo(x, o.y); cubicTo(x + bend, o.y + face.height * .35f, x - bend, o.y + face.height * .65f, x + bend * .5f, o.y + face.height) } else { val y = o.y + face.height * t; moveTo(o.x, y); cubicTo(o.x + face.width * .35f, y + bend, o.x + face.width * .65f, y - bend, o.x + face.width, y + bend * .5f) } }
            drawPath(p, tone[2].copy(alpha = (.16f + rnd.nextFloat() * .14f) * alpha), style = Stroke(w))
        }
        // A knot in the wood.
        val kx = o.x + face.width * (.25f + rnd.nextFloat() * .5f); val ky = o.y + face.height * (.25f + rnd.nextFloat() * .5f)
        drawOval(tone[2].copy(alpha = .22f * alpha), Offset(kx - u * .07f, ky - u * .04f), Size(u * .14f, u * .08f), style = Stroke(u * .02f))
    }
    drawRoundRect(Color.White.copy(alpha = (if (hero) .30f else .38f) * alpha), o + Offset(u * .05f, u * .04f), Size(face.width - u * .1f, face.height - u * .1f), CornerRadius(cr.x * .8f), style = Stroke(u * .035f))
    if (hero) {
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .55f * alpha), Color.Transparent), o.y, o.y + face.height * .5f), o + Offset(u * .1f, u * .07f), Size(face.width - u * .2f, face.height * .34f), CornerRadius(u * .12f))
        for (k in 0..1) { val cx = o.x + face.width * (.55f + .2f * k); val cy = o.y + face.height * .54f; val a = u * .14f; drawPath(Path().apply { moveTo(cx - a * .6f, cy - a); lineTo(cx + a * .45f, cy); lineTo(cx - a * .6f, cy + a) }, Color.White.copy(alpha = .85f * alpha), style = Stroke(u * .07f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        drawCircle(Color(0xFF7A1013).copy(alpha = .35f * alpha), u * .07f, Offset(o.x + face.width * .22f, o.y + face.height * .54f)); drawCircle(Color.White.copy(alpha = .5f * alpha), u * .03f, Offset(o.x + face.width * .21f, o.y + face.height * .5f))
    }
}
private fun unblockTone(k: Int, b: UnblockBlock): List<Color> {
    val t = if (k == 0) UnblockTone.red else if (b.long == 3) UnblockTone.long else UnblockTone.woods[k % 3]
    return if (Look.dark) t.map { lerp(it, Color(0xFF20131F), .14f) } else t
}

private fun DrawScope.unblockStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * kotlin.math.cos(a)).toFloat(); val y = c.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F), alpha = .9f); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } }
    else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

private class UnblockView(
    val s: UnblockState, val shown: List<Animatable<Float, *>>, val picked: Int, val dragAt: () -> Float, val lift: () -> Float, val hint: LogicHint?, val glow: () -> Float,
    val rise: () -> Float, val out: () -> Float, val hop: () -> Float, val chosen: Int, val bumped: Int, val bump: () -> Float
)

@Composable
private fun UnblockBoard(v: UnblockView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.size) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { unblockTray(s.size, s.exitRow) } }) { } }
    Canvas(modifier) {
        val g = UnblockGeo(size.width, s.size); val parts = Unblock.blocks(s); val h = v.hint; val rise = v.rise(); val hop = v.hop()
        fun at(k: Int) = if (k == v.picked) v.dragAt() else v.shown[k].value
        if (h != null) {
            val k = h.at.first(); val b = parts[k]; val from = g.rect(b, at(k)); val to = g.rect(b, h.put.toFloat())
            drawRoundRect(Color(0xFFFFE08A).copy(alpha = .55f * v.glow()), from.topLeft - Offset(g.u * .06f, g.u * .06f), Size(from.width + g.u * .12f, from.height + g.u * .12f), CornerRadius(g.u * .26f))
            unblockBlock(to, b.upright, emptyList(), false, 0, alpha = .55f + .45f * v.glow(), ghost = true)
            val a = from.center; val z = to.center; val tip = a + (z - a) * (.35f + .65f * v.glow()); drawLine(Color.White.copy(alpha = .8f), a, tip, g.u * .08f, StrokeCap.Round); drawCircle(Color.White, g.u * .09f, tip)
        }
        val order = parts.indices.sortedBy { if (it == v.picked) 1 else 0 }
        val gx = g.o.x + s.size * g.u
        for (k in order) {
            val b = parts[k]; val enter = smooth(rise, k * .045f, .45f + k * .045f); if (enter <= 0f) continue
            var r = g.rect(b, at(k))
            if (k == 0 && v.out() > 0f) r = r.translate(v.out() * (size.width - g.o.x - 2 * g.u + g.u * .4f), 0f)
            val jump = if (hop > 0f) sin(smooth(hop, k * .04f, .35f + k * .04f) * PI.toFloat()) * g.u * .16f else 0f
            val shake = if (k == v.bumped) sin(v.bump() * 28f) * v.bump() * g.u * .06f else 0f
            r = r.translate(if (b.upright) 0f else shake, (1f - enter) * -g.u * .5f - jump + if (b.upright) shake else 0f)
            val fade = if (k == 0 && r.right > gx) (1f - (r.right - gx - g.u * .4f) / (g.u * 1.6f)).coerceIn(0f, 1f) else 1f
            if (k == 0 && r.right > gx + g.rim) clipRect(0f, 0f, gx + g.rim, size.height) { unblockBlock(r, b.upright, unblockTone(k, b), true, k, alpha = enter * fade) }
            else unblockBlock(r, b.upright, unblockTone(k, b), k == 0, k, if (k == v.picked) v.lift() else 0f, enter * fade)
            if (k == v.chosen) drawRoundRect(Color(0xFFFFE08A), r.topLeft + Offset(g.u * .02f, g.u * .02f), Size(r.width - g.u * .04f, r.height - g.u * .04f), CornerRadius(g.u * .22f), style = Stroke(g.u * .07f))
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small tray with [blocks] (shape and place, which may be between squares), drawn inside a square of [w] at [o]. */
private fun DrawScope.unblockMini(blocks: List<Pair<UnblockBlock, Float>>, w: Float, o: Offset, out: Float = 0f, finger: Int = -1, pressed: Boolean = false) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w, w); unblockTray(6, 2); drawContext.size = old
    val g = UnblockGeo(w, 6)
    for ((k, p) in blocks.withIndex()) {
        val (b, at) = p; var r = g.rect(b, at); if (k == 0 && out > 0f) r = r.translate(out * g.u * 3f, 0f)
        val fade = if (k == 0) (1f - out * 1.2f).coerceIn(0f, 1f) else 1f
        clipRect(0f, 0f, w, w) { unblockBlock(r, b.upright, unblockTone(k, b), k == 0, k, if (k == finger && pressed) .8f else 0f, fade) }
    }
    if (finger >= 0) { val r = g.rect(blocks[finger].first, blocks[finger].second); drawFinger(r.center + Offset(g.u * .15f, g.u * .25f), g.u * 1.1f, 1f, pressed) }
}
private fun unblockBlocks(vararg b: Triple<Int, Boolean, Int>) = b.map { UnblockBlock(it.first, it.second, it.third) }
private val UnblockGuideParts = unblockBlocks(Triple(2, false, 2), Triple(3, true, 4), Triple(2, true, 3), Triple(2, false, 4), Triple(3, false, 0), Triple(2, true, 0), Triple(2, true, 5))
private fun DrawScope.unblockBox(): Pair<Float, Offset> { val w = minOf(size.width * .64f, size.height * .70f); return w to Offset((size.width - w) / 2, size.height * .04f + (size.height * .70f - w) / 2) }
private fun DrawScope.unblockCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .3f, size.height * .06f), Size(size.width * .6f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

internal val UnblockCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = minOf(size.width, size.height) * .84f
    unblockMini(UnblockGuideParts.zip(listOf(3.2f, 3f, 0f, 2f, 0f, 3f, 0f)), w, Offset((size.width - w) / 2, (size.height - w) / 2))
}

internal val UnblockGuide = listOf(
    GuidePage("Free the red block", "Slide the red block out through the gate on the right.", 3.6f) { t, m ->
        val (w, o) = unblockBox(); val k = smooth(t, .4f, 1.6f); val out = smooth(t, 1.6f, 2.5f)
        unblockMini(listOf(UnblockGuideParts[0] to (1f + 3f * k)), w, o, out, if (t < 1.7f) 0 else -1, t > .3f); unblockCaption(PuzzleInk(m), if (out > .5f) "Free!" else "to the gate")
    },
    GuidePage("Blocks slide one way", "Each block moves only along its length: up and down, or left and right.", 4f) { t, m ->
        val (w, o) = unblockBox(); val y = 1f + sin(smooth(t, .3f, 3.4f) * 2 * PI.toFloat()) * 1f
        unblockMini(listOf(UnblockGuideParts[0] to 0f, UnblockGuideParts[2] to y, UnblockGuideParts[3] to 1f), w, o, finger = 1, pressed = t in .3f..3.4f); unblockCaption(PuzzleInk(m), "up and down")
    },
    GuidePage("Make room", "Move the other blocks aside to clear the red block's way.", 4.4f) { t, m ->
        val (w, o) = unblockBox(); val a = smooth(t, .3f, 1.3f); val b = smooth(t, 1.6f, 2.6f); val c = smooth(t, 2.8f, 3.8f)
        unblockMini(listOf(UnblockGuideParts[0] to 1f + 3f * c, UnblockGuideParts[1] to 1f + 2f * b, UnblockGuideParts[2] to 2f - 2f * a, UnblockGuideParts[3] to 0f), w, o, finger = if (t < 1.4f) 2 else if (t < 2.7f) 1 else -1, pressed = true)
        unblockCaption(PuzzleInk(m), if (c > .1f) "the way is clear" else "make room")
    },
    GuidePage("Beat the par", "Free it in the fewest moves for three stars. Undo and Hint are always there.", 3.6f) { t, m ->
        val (w, o) = unblockBox(); unblockMini(UnblockGuideParts.zip(listOf(1f, 1f, 0f, 2f, 0f, 3f, 0f)), w, o)
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) unblockStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
