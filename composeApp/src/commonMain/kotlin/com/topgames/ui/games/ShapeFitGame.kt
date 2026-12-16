package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.ShapeFit
import com.topgames.core.games.ShapeFitState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

// Shape Fit: lacquered wooden pieces and an inlaid silhouette on a paper desk. Drag the pieces in, tap to turn them, fill the shape exactly.

@Composable
internal fun ShapeFitGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<ShapeFitState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.board.size == it.w * it.h && it.cells.size == it.pieces.size * 2 }
        PreparePuzzle(session, saved, {
            if (endless) ShapeFit.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 2))
            else if (state.dailyModeActive) ShapeFit.new(level, currentEpochDay().toInt() * 59 + 83, grade = 3) else ShapeFit.new(level, levelSeed(level, 83))
        }) { ShapeFitTable(game, state, store, prefs, endless, it) }
    }
}

/** Where things go on the play area of [size]: the silhouette above, the tray of pieces below. */
private class ShapeFitGeo(val size: IntSize, val s: ShapeFitState) {
    val wide = size.width > size.height * 1.15f
    val trayCols = if (wide) 2 else minOf(s.pieces.size, if (s.pieces.size <= 4) s.pieces.size else (s.pieces.size + 1) / 2)
    val trayRows = (s.pieces.size + trayCols - 1) / trayCols
    // The board takes the top (or left) part; the tray the rest.
    val boardArea = if (wide) Size(size.width * .6f, size.height.toFloat()) else Size(size.width.toFloat(), size.height * .58f)
    val u = minOf(boardArea.width / (s.w + .9f), boardArea.height / (s.h + .9f))
    val o = Offset((boardArea.width - u * s.w) / 2, (boardArea.height - u * s.h) / 2)
    val trayO = if (wide) Offset(size.width * .6f, 0f) else Offset(0f, size.height * .58f)
    val trayS = if (wide) Size(size.width * .4f, size.height.toFloat()) else Size(size.width.toFloat(), size.height * .42f)
    val slot = Size(trayS.width / trayCols, trayS.height / trayRows)
    /** Scale of a piece resting in the tray: it fits its slot. */
    val small = minOf(1f, minOf(slot.width, slot.height) * .8f / (u * 5f) * 1.6f).coerceAtMost(.78f)
    fun slotMid(p: Int) = trayO + Offset((p % trayCols + .5f) * slot.width, (p / trayCols + .5f) * slot.height)
    fun square(i: Int) = o + Offset(i % s.w * u, i / s.w * u)
    /** Top-left of piece [p] turned [k] when it rests in the tray. */
    fun rest(p: Int, k: Int): Offset { val (w, h) = ShapeFit.extent(s.pieces[p], k); return slotMid(p) - Offset(w * u * small / 2, h * u * small / 2) }
}

@Composable
private fun ShapeFitTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: ShapeFitState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<ShapeFitState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var area by remember(session) { mutableStateOf(IntSize.Zero) }
    val key0 = now.board to now.pieces
    val k = now.pieces.size
    // Each piece's top-left on screen, its scale (1 on the board, smaller in the tray) and its turn, which keeps counting up.
    val px = remember(session, key0) { List(k) { Animatable(Float.NaN) } }; val py = remember(session, key0) { List(k) { Animatable(Float.NaN) } }
    val sc = remember(session, key0) { List(k) { Animatable(.6f) } }; val tr = remember(session, key0) { List(k) { Animatable(now.cells[it].toFloat()) } }
    var held by remember(session, key0) { mutableStateOf(-1) }; var dragAt by remember(session, key0) { mutableStateOf(Offset.Zero) }
    var letGo by remember(session, key0) { mutableStateOf<Pair<Int, Offset>?>(null) }
    val glow = remember(session) { Animatable(0f) }; val shine = remember(session, key0) { Animatable(0f) }; val rise = remember(session, key0) { Animatable(0f) }
    LaunchedEffect(session, key0) { rise.animateTo(1f, tween(650, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.25f, tween(520)) } else glow.snapTo(0f) }
    // Move every piece that isn't held to where the state says it is.
    LaunchedEffect(now.cells, area, held, px) {
        if (area == IntSize.Zero) return@LaunchedEffect
        val g = ShapeFitGeo(area, now)
        letGo?.let { (p, at) -> px[p].snapTo(at.x); py[p].snapTo(at.y) }; letGo = null
        for (p in 0 until k) {
            if (p == held) continue
            val t = ShapeFit.turn(now, p); val at = ShapeFit.spot(now, p)
            val to = if (at >= 0) g.square(at) else g.rest(p, t); val scale = if (at >= 0) 1f else g.small
            if (px[p].value.isNaN()) { px[p].snapTo(to.x); py[p].snapTo(to.y); sc[p].snapTo(scale); continue }
            launch { px[p].animateTo(to.x, spring(dampingRatio = .75f, stiffness = 520f)) }; launch { py[p].animateTo(to.y, spring(dampingRatio = .75f, stiffness = 520f)) }
            launch { sc[p].animateTo(scale, spring(dampingRatio = .7f, stiffness = 480f)) }
            val was = tr[p].targetValue.roundToInt(); val diff = ((was - t) % 4 + 4) % 4
            val want = if (diff == 1) was - 1 else was + (4 - diff) % 4
            if (diff != 0) launch { tr[p].animateTo(want.toFloat(), spring(dampingRatio = .65f, stiffness = 600f)) }
        }
    }
    fun prepareNext() { if (endless) { val gr = prefs.number("grade", 2); ahead.prepare(gr) { ShapeFit.new(1, Random.nextInt(1, Int.MAX_VALUE), true, gr) } } }
    LaunchedEffect(session) { prepareNext() }

    suspend fun next(done: Int, points: Int) {
        val gr = prefs.number("grade", 2); val f = ahead.take(gr) { ShapeFit.new(1, Random.nextInt(1, Int.MAX_VALUE), true, gr) }
        rise.animateTo(0f, tween(240)); now = f.copy(done = done, points = points); hint = null; finished = false
        store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext()
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(250)
            launch { for (i in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 5, 9, 12, 17)[i], .6f); delay(130) } }
            store.playClip("glass_clink_chime.wav", 3, .45f)
            val g = ShapeFitGeo(area, now); launch { for (i in now.board.indices.filter { now.board[it] == 1 }.shuffled().take(10)) { sparks.burst(g.square(i) + Offset(g.u / 2, g.u / 2), ShapeFitSparks.random(), g.u * .7f, 5, .6f); delay(60) } }
            shine.animateTo(1f, tween(1300, easing = LinearEasing))
            val stars = ShapeFit.stars(now)
            if (endless) { val points = now.points + ShapeFit.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "A perfect fit!" else listOf("Snug fit!", "Shape filled!", "Well done!").random(); delay(1100); cheer = null; next(now.done + 1, points) }
            else { delay(150); kept = false; store.recordVaultWin(game, ShapeFit.score(now), if (stars == 3) "Perfect fit!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (ShapeFit.solved(now)) { delay(500); finish() } }

    fun change(to: ShapeFitState) { if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .4f); if (ShapeFit.solved(now)) finish() }
    fun turnPiece(p: Int) { if (finished) return; val was = ShapeFit.spot(now, p); now = ShapeFit.rotate(now, p); hint = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("wood_piece_lift.wav", 3, .4f); if (was >= 0 && ShapeFit.spot(now, p) < 0) store.playClip("tile_set.wav", -3, .3f); if (ShapeFit.solved(now)) finish() }
    /** Drops piece [p] with its top-left at [where] on screen: on the board if it fits nearby, otherwise back to the tray. */
    fun drop(p: Int, where: Offset) {
        val g = ShapeFitGeo(area, now); val t = ShapeFit.turn(now, p); val fx = (where.x - g.o.x) / g.u; val fy = (where.y - g.o.y) / g.u
        val bx = fx.roundToInt(); val by = fy.roundToInt()
        val spots = listOf(0 to 0, 1 to 0, -1 to 0, 0 to 1, 0 to -1).map { (dx, dy) -> (bx + dx) to (by + dy) }.filter { (x, y) -> x in 0 until now.w && y in 0 until now.h }.sortedBy { (x, y) -> abs(x - fx) + abs(y - fy) }
        val inside = fx > -1.2f && fy > -1.2f && fx < now.w + .2f && fy < now.h + .2f
        val fit = if (inside) spots.firstOrNull { (x, y) -> abs(x - fx) < .75f && abs(y - fy) < .75f && ShapeFit.fits(now, p, t, y * now.w + x) } else null
        held = -1
        if (fit != null) { now = ShapeFit.place(now, p, t, fit.second * now.w + fit.first)!!; hint = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("wood_piece_place_heavy.wav", 2, .55f); if (ShapeFit.solved(now)) finish() }
        else if (ShapeFit.spot(now, p) >= 0) { now = ShapeFit.lift(now, p); store.playClip("tile_set.wav", -3, .35f) }
        else { if (inside) store.playClip("wood_capture_thock.wav", -4, .3f); now = now.copy() }
    }
    fun askHint() {
        if (finished || thinking) return; thinking = true
        val at = now; scope.launch { val h = withContext(Dispatchers.Default) { ShapeFit.hint(at) }; thinking = false; if (now != at || h == null) return@launch; hint = h; if (!h.wrong) now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    }
    fun follow() { val h = hint ?: return; hint = null; change(ShapeFit.follow(now, h)); store.playClip("wood_piece_place_heavy.wav", 2, .5f) }

    var picked by remember(session) { mutableStateOf(0) }
    PuzzleRoom({ key, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            key == Key.Tab -> { picked = (picked + 1) % k; true }
            key == Key.Spacebar || key == Key.T -> { turnPiece(picked); true }
            key == Key.Z && cmd && e.isShiftPressed || key == Key.Y && cmd -> { change(ShapeFit.redo(now)); true }
            key == Key.Z && cmd || key == Key.U || key == Key.Backspace -> { change(ShapeFit.undo(now)); true }
            key == Key.R -> { change(ShapeFit.restart(now)); true }
            key == Key.H -> { askHint(); true }
            key == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val filled = ShapeFit.cover(now).count { it >= 0 }; val total = now.board.sum()
        GameTable(
            ratio = { wide -> if (wide) 1.25f else .78f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's shape" else "Level ${now.level}  ·  ${ShapeFit.Grades[now.grade]}") + "  ·  $k pieces",
                    if (finished) "A perfect fit!" else "${ShapeFit.placedCount(now)} of $k pieces in", filled / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it off" else "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ShapeFitStrip(filled, total, now.hints, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(ShapeFit.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(ShapeFit.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(ShapeFit.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, if (thinking) "Thinking" else "Hint", ready = !finished && !thinking) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val nowState by rememberUpdatedState(now); val finishedNow by rememberUpdatedState(finished); val dropNow by rememberUpdatedState(::drop); val turnNow by rememberUpdatedState(::turnPiece)
            ShapeFitBoard(ShapeFitView(now, px, py, sc, tr, held, { dragAt }, hint, { glow.value }, { rise.value }, { shine.value }, picked),
                Modifier.fillMaxSize().onSizeChanged { area = it }.semantics { contentDescription = "Shape Fit board. ${ShapeFit.placedCount(now)} of $k pieces in, $filled of $total squares filled." }
                    .pointerInput(session, key0) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (finishedNow) return@awaitEachGesture
                            val s = nowState; val g = ShapeFitGeo(size, s)
                            // The piece under the finger: on the board by square, in the tray by its drawn squares (with some slack).
                            val p = shapeFitPick(g, s, px, py, sc, tr, down.position) ?: return@awaitEachGesture
                            down.consume(); dragAt = Offset.Zero; held = p; picked = p; store.playClip("wood_piece_lift.wav", 0, .3f)
                            var travel = 0f; var at = down.position; var dragging = false
                            val (w, h) = ShapeFit.extent(s.pieces[p], ShapeFit.turn(s, p))
                            while (true) {
                                val e = awaitPointerEvent(); val c = e.changes.first(); if (!c.pressed) break
                                travel += abs(c.positionChange().x) + abs(c.positionChange().y); at = c.position; c.consume()
                                if (travel > g.u * .15f) {
                                    // While dragged the piece is full size and sits a little above the finger so it can be seen.
                                    val lift = Offset(-w * g.u / 2, -h * g.u / 2 - g.u * .9f)
                                    if (!dragging) { dragging = true; dragAt = Offset(px[p].value, py[p].value); scope.launch { sc[p].animateTo(1.04f, spring(stiffness = 900f)) } }
                                    dragAt = Offset(lerpF(dragAt.x, (at + lift).x, .6f), lerpF(dragAt.y, (at + lift).y, .6f))
                                }
                            }
                            if (!dragging) { held = -1; turnNow(p) } else {
                                val lift = Offset(-w * g.u / 2, -h * g.u / 2 - g.u * .9f); val goal = at + lift
                                letGo = p to dragAt; dropNow(p, goal); dragAt = Offset.Zero
                            }
                        }
                    })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How hard?", "Starts a new shape", ShapeFit.Grades, prefs.number("grade", 2)) { prefs.set("grade", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            else Text("Drag a piece onto the shape. Tap a piece to turn it. Fill every square, with nothing left over.", color = Look.InkSoft)
        }
    }
}
private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

/** The piece whose drawn squares are under [at], with half a square of slack for small pieces in the tray. */
private fun shapeFitPick(g: ShapeFitGeo, s: ShapeFitState, px: List<Animatable<Float, *>>, py: List<Animatable<Float, *>>, sc: List<Animatable<Float, *>>, tr: List<Animatable<Float, *>>, at: Offset): Int? {
    var best: Int? = null; var bestD = Float.MAX_VALUE
    for (p in s.pieces.indices.reversed()) {
        val t = ShapeFit.turn(s, p); val cell = g.u * sc[p].value; val o = Offset(px[p].value, py[p].value)
        for ((x, y) in ShapeFit.shape(s.pieces[p], t)) { val c = o + Offset((x + .5f) * cell, (y + .5f) * cell); val d = (c - at).getDistance(); val reach = if (ShapeFit.spot(s, p) >= 0) cell * .5f else cell * 1.0f; if (d < reach && d < bestD) { bestD = d; best = p } }
    }
    return best
}

/** Squares filled and hints taken. */
@Composable
private fun ShapeFitStrip(filled: Int, total: Int, hints: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val stars = if (hints == 0) 3 else if (hints <= 1) 2 else 1
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$filled of $total squares filled, $hints hints used" }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            val y = size.height / 2; val r = size.height * .2f
            shapeFitPiece(listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1), Offset(0f, y - r * .9f), r * .9f, 2, 1f)
            with(ink) { word("$filled / $total", Offset(r * 5.6f, y), size.height * .34f, Look.Ink, FontWeight.Black); word(if (hints == 0) "squares · no hints" else "squares · $hints hint" + (if (hints > 1) "s" else ""), Offset(r * 5.6f + size.height * 2.1f, y), size.height * .22f, Look.InkSoft, FontWeight.Bold) }
            for (i in 0..2) shapeFitStar(Offset(size.width - r * (1.1f + 2.3f * (2 - i)), y), r, i < stars)
        }
    }
}
private fun DrawScope.shapeFitStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * kotlin.math.cos(a)).toFloat(); val y = c.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F)); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } } else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

// ==================== THE DESK ====================

private val ShapeFitSparks = listOf(Color(0xFFFFD27A), Color(0xFFFF9E80), Color(0xFF8FE0C8), Color(0xFFFFFFFF))
/** Lacquer colours for the pieces, picked by piece number. */
private val ShapeFitLacquer = listOf(Color(0xFFE0533D), Color(0xFF2FA58A), Color(0xFFE9A93B), Color(0xFF5A7BD8), Color(0xFFB45AA8), Color(0xFF3FA7C9), Color(0xFFE77A9B), Color(0xFF7DAE48), Color(0xFFCF7A3A))

/** A piece of lacquered wood: [cells] as (x, y) squares of side [u] from [o]; joined squares melt into one shape with rounded outer corners. */
private fun DrawScope.shapeFitPiece(cells: List<Pair<Int, Int>>, o: Offset, u: Float, colour: Int, alpha: Float, lifted: Boolean = false, ghost: Boolean = false) {
    val set = cells.toSet(); val base = ShapeFitLacquer[colour % ShapeFitLacquer.size]; val r = u * .16f; val gap = u * .04f
    fun outline(shift: Offset, grow: Float): Path = Path().apply {
        for ((x, y) in cells) {
            val l = o.x + x * u + shift.x + (if ((x - 1 to y) in set) -1f else gap - grow); val t = o.y + y * u + shift.y + (if ((x to y - 1) in set) -1f else gap - grow)
            val rr = o.x + (x + 1) * u + shift.x - (if ((x + 1 to y) in set) -1f else gap - grow); val b = o.y + (y + 1) * u + shift.y - (if ((x to y + 1) in set) -1f else gap - grow)
            val tl = if ((x - 1 to y) !in set && (x to y - 1) !in set) r else 0f; val tr = if ((x + 1 to y) !in set && (x to y - 1) !in set) r else 0f
            val br = if ((x + 1 to y) !in set && (x to y + 1) !in set) r else 0f; val bl = if ((x - 1 to y) !in set && (x to y + 1) !in set) r else 0f
            addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, rr, b, CornerRadius(tl), CornerRadius(tr), CornerRadius(br), CornerRadius(bl)))
        }
    }
    if (ghost) { drawPath(outline(Offset.Zero, 0f), base.copy(alpha = .28f * alpha)); drawPath(outline(Offset.Zero, 0f), Color.White.copy(alpha = .8f * alpha), style = Stroke(u * .05f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .12f, u * .08f)))); return }
    drawPath(outline(Offset(u * .03f, u * (if (lifted) .16f else .07f)), 0f), Color.Black.copy(alpha = (if (lifted) .25f else .32f) * alpha))
    drawPath(outline(Offset(0f, u * .05f), 0f), lerp(base, Color.Black, .35f).copy(alpha = alpha))
    val face = outline(Offset.Zero, 0f)
    val minY = cells.minOf { it.second }; val maxY = cells.maxOf { it.second } + 1
    drawPath(face, Brush.verticalGradient(listOf(lerp(base, Color.White, .28f), base, lerp(base, Color.Black, .12f)), o.y + minY * u, o.y + maxY * u), alpha = alpha)
    // Grain lines and a soft gloss on each square.
    for ((x, y) in cells) { val c = o + Offset((x + .5f) * u, (y + .5f) * u); drawLine(lerp(base, Color.Black, .18f).copy(alpha = .35f * alpha), c + Offset(-u * .3f, -u * .12f), c + Offset(u * .3f, -u * .08f), u * .02f); drawLine(lerp(base, Color.Black, .18f).copy(alpha = .25f * alpha), c + Offset(-u * .28f, u * .14f), c + Offset(u * .25f, u * .18f), u * .015f)
        drawOval(Color.White.copy(alpha = .22f * alpha), Offset(o.x + x * u + u * .14f, o.y + y * u + u * .1f), Size(u * .42f, u * .2f)) }
    drawPath(face, Color.White.copy(alpha = .22f * alpha), style = Stroke(u * .025f))
}

/** The inlaid silhouette: a dark recessed shape with a brass lip, on a warm paper desk. Drawn once and kept. */
private fun DrawScope.shapeFitDesk(g: ShapeFitGeo) {
    val s = g.s; val u = g.u; val dark = Look.dark
    drawRoundRect(Brush.linearGradient(if (dark) listOf(Color(0xFF2A2420), Color(0xFF1C1814)) else listOf(Color(0xFFF6EBD6), Color(0xFFEAD9BC)), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, CornerRadius(u * .4f))
    val rnd = Random(11); repeat(60) { drawCircle((if (dark) Color.White else Color(0xFF8A6A40)).copy(alpha = .04f), u * (.05f + rnd.nextFloat() * .2f), Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)) }
    // Tray: a felt-lined wooden box.
    val tp = g.trayO + Offset(u * .2f, u * .1f); val ts = Size(g.trayS.width - u * .4f, g.trayS.height - u * .3f)
    drawRoundRect(Color.Black.copy(alpha = .12f), tp + Offset(0f, u * .06f), ts, CornerRadius(u * .35f))
    drawRoundRect(if (dark) Color(0xFF3A2C22) else Color(0xFFB9875A), tp, ts, CornerRadius(u * .35f))
    drawRoundRect(if (dark) Color(0xFF1E2A28) else Color(0xFF2F4A44), tp + Offset(u * .12f, u * .12f), Size(ts.width - u * .24f, ts.height - u * .24f), CornerRadius(u * .25f))
    drawInnerShade(tp + Offset(u * .12f, u * .12f), Size(ts.width - u * .24f, ts.height - u * .24f), u * .25f, u * .2f)
    // Silhouette.
    val set = s.board.indices.filter { s.board[it] == 1 }.map { (it % s.w) to (it / s.w) }.toSet()
    fun shape(grow: Float): Path = Path().apply { for ((x, y) in set) { val l = g.o.x + x * u - (if ((x - 1 to y) in set) 1f else grow); val t = g.o.y + y * u - (if ((x to y - 1) in set) 1f else grow); val r = g.o.x + (x + 1) * u + (if ((x + 1 to y) in set) 1f else grow); val b = g.o.y + (y + 1) * u + (if ((x to y + 1) in set) 1f else grow); addRect(androidx.compose.ui.geometry.Rect(l, t, r, b)) } }
    drawPath(shape(u * .1f), Brush.linearGradient(listOf(Color(0xFFFFE6A0), Color(0xFFC99A3E), Color(0xFF8E6420)), g.o, g.o + Offset(s.w * u, s.h * u)))
    drawPath(shape(u * .02f), if (dark) Color(0xFF151A22) else Color(0xFF2B3346))
    for ((x, y) in set) { val p = g.o + Offset(x * u, y * u); drawRect(Color.White.copy(alpha = .05f), p + Offset(u * .08f, u * .08f), Size(u * .84f, u * .84f)); drawCircle(Color.White.copy(alpha = .12f), u * .04f, p + Offset(u * .5f, u * .5f)) }
    drawPath(shape(u * .02f), Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), g.o.y, g.o.y + u * .5f))
}

private class ShapeFitView(val s: ShapeFitState, val px: List<Animatable<Float, *>>, val py: List<Animatable<Float, *>>, val sc: List<Animatable<Float, *>>, val tr: List<Animatable<Float, *>>, val held: Int, val dragAt: () -> Offset, val hint: LogicHint?, val glow: () -> Float, val rise: () -> Float, val shine: () -> Float, val picked: Int)

@Composable
private fun ShapeFitBoard(v: ShapeFitView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.board, s.w) { Canvas(Modifier.fillMaxSize().drawWithCache { val g = ShapeFitGeo(IntSize(size.width.toInt(), size.height.toInt()), s); onDrawBehind { shapeFitDesk(g) } }) { } }
    Canvas(modifier) {
        val g = ShapeFitGeo(IntSize(size.width.toInt(), size.height.toInt()), s); val u = g.u; val rise = v.rise(); val shine = v.shine(); val h = v.hint
        if (h != null) {
            val p = h.at.first()
            if (h.wrong) for (q in h.because) drawRect(Color(0xFFFF6B6B).copy(alpha = .25f + .35f * v.glow()), g.square(q), Size(u, u))
            else { val k = h.put / 10000; val at = h.put % 10000; shapeFitPiece(ShapeFit.shape(s.pieces[p], k), g.square(at), u, p, .6f + .4f * v.glow(), ghost = true) }
        }
        val order = s.pieces.indices.sortedBy { if (it == v.held) 2 else if (ShapeFit.spot(s, it) >= 0) 0 else 1 }
        for (p in order) {
            val at = if (p == v.held && v.dragAt() != Offset.Zero) v.dragAt() else Offset(v.px[p].value, v.py[p].value); val x = at.x; val y = at.y; if (x.isNaN()) continue
            val enter = smooth(rise, p * .05f, .5f + p * .05f); if (enter <= 0f) continue
            val t = ShapeFit.turn(s, p); val sc = v.sc[p].value; val cells = ShapeFit.shape(s.pieces[p], t); val (w, hh) = ShapeFit.extent(s.pieces[p], t)
            val cell = u * sc; val mid = Offset(x + w * cell / 2, y + hh * cell / 2 + (1f - enter) * u * .4f)
            // Turning shows as a short spin about the middle from the old way round.
            val spin = (v.tr[p].value - v.tr[p].targetValue) * 90f
            rotate(spin, mid) { shapeFitPiece(cells, mid - Offset(w * cell / 2, hh * cell / 2), cell, p, enter, lifted = p == v.held) }
            if (h != null && h.at.first() == p) { val pad = cell * .12f; drawRoundRect(Color(0xFFFFE08A).copy(alpha = .4f + .5f * v.glow()), mid - Offset(w * cell / 2 + pad, hh * cell / 2 + pad), Size(w * cell + pad * 2, hh * cell + pad * 2), CornerRadius(cell * .3f), style = Stroke(cell * .07f)) }
        }
        if (shine > 0f) {
            val sweep = shine * 1.6f - .3f; val x = g.o.x + sweep * s.w * u
            for (i in s.board.indices) if (s.board[i] == 1) { val p = g.square(i); val d = abs(p.x + u / 2 - x) / (u * 1.5f); if (d < 1f) drawRect(Color.White.copy(alpha = .35f * (1f - d)), p, Size(u, u)) }
            drawRect(Color(0xFFFFE08A).copy(alpha = .25f * kotlin.math.sin(shine * PI.toFloat())), g.o - Offset(u * .1f, u * .1f), Size(s.w * u + u * .2f, s.h * u + u * .2f), style = Stroke(u * .08f))
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small desk showing pieces at fixed spots: (cells, x, y, colour). */
private fun DrawScope.shapeFitMini(board: Set<Pair<Int, Int>>, w: Int, h: Int, pieces: List<Triple<List<Pair<Int, Int>>, Offset, Int>>, u: Float, o: Offset, finger: Offset? = null, pressed: Boolean = false, glowAll: Float = 0f) {
    fun shape(grow: Float): Path = Path().apply { for ((x, y) in board) { val l = o.x + x * u - (if ((x - 1 to y) in board) 1f else grow); val t = o.y + y * u - (if ((x to y - 1) in board) 1f else grow); val r = o.x + (x + 1) * u + (if ((x + 1 to y) in board) 1f else grow); val b = o.y + (y + 1) * u + (if ((x to y + 1) in board) 1f else grow); addRect(androidx.compose.ui.geometry.Rect(l, t, r, b)) } }
    drawPath(shape(u * .1f), Brush.linearGradient(listOf(Color(0xFFFFE6A0), Color(0xFFC99A3E), Color(0xFF8E6420)), o, o + Offset(w * u, h * u)))
    drawPath(shape(u * .02f), if (Look.dark) Color(0xFF151A22) else Color(0xFF2B3346))
    for ((cells, at, c) in pieces) shapeFitPiece(cells, at, u, c, 1f)
    if (glowAll > 0f) drawPath(shape(u * .1f), Color(0xFFFFE08A).copy(alpha = .5f * glowAll), style = Stroke(u * .08f))
    if (finger != null) drawFinger(finger, u * 1.2f, 1f, pressed)
}
private val ShapeFitL = listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2)
private val ShapeFitT = listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1)
private val ShapeFitTop = listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1)
private val ShapeFitSq = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)
private val ShapeFitBoard3 = (0 until 4).flatMap { x -> (0 until 3).map { y -> x to y } }.toSet()

internal val ShapeFitCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = minOf(size.width, size.height) / 5.2f; val o = Offset((size.width - 4 * u) / 2, size.height * .12f)
    shapeFitMini(ShapeFitBoard3, 4, 3, listOf(Triple(ShapeFitL, o, 0), Triple(ShapeFitSq, o + Offset(2 * u, u), 1)), u, o)
    rotate(-8f, o + Offset(2.6f * u, .2f * u)) { shapeFitPiece(ShapeFitTop, o + Offset(1.15f * u, -0.45f * u), u, 2, 1f, lifted = true) }
}

private fun DrawScope.shapeFitCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .3f, size.height * .06f), Size(size.width * .6f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

internal val ShapeFitGuide = listOf(
    GuidePage("Fill the shape", "Drag every piece onto the dark shape. Fill each square, with nothing left over.", 3.8f) { t, m ->
        val u = minOf(size.width / 7f, size.height / 6.5f); val o = Offset((size.width - 4 * u) / 2, size.height * .1f)
        val k = smooth(t, .5f, 1.6f); val from = Offset(o.x + 1.5f * u, o.y + 4.2f * u); val to = o + Offset(2 * u, u); val at = from + (to - from) * k
        shapeFitMini(ShapeFitBoard3, 4, 3, listOf(Triple(ShapeFitL, o, 0), Triple(ShapeFitTop, o + Offset(u, 0f), 2)), u, o, glowAll = smooth(t, 1.8f, 2.4f))
        shapeFitPiece(ShapeFitSq, at, u, 1, 1f, lifted = k < 1f)
        if (t < 1.8f) drawFinger(at + Offset(u, u * 1.4f), u * 1.2f, 1f, t in .4f..1.6f)
        shapeFitCaption(PuzzleInk(m), if (k >= 1f) "it snaps into place" else "drag a piece in")
    },
    GuidePage("Tap to turn", "Tap a piece to turn it a quarter. Turn it until it fits.", 3.6f) { t, m ->
        val u = minOf(size.width / 7f, size.height / 6.5f); val c = Offset(size.width / 2, size.height * .38f)
        val k = (smooth(t, .5f, .9f) + smooth(t, 1.5f, 1.9f)); val cells = ShapeFit.shape(listOf(0, 16, 32, 33), k.roundToInt().coerceAtMost(2))
        rotate((k - k.roundToInt()) * 90f, c) { val (w, h) = (cells.maxOf { it.first } + 1) to (cells.maxOf { it.second } + 1); shapeFitPiece(cells, c - Offset(w * u / 2, h * u / 2), u, 4, 1f) }
        drawFinger(c + Offset(u * .4f, u * .7f), u * 1.2f, 1f, t in .4f..0.9f || t in 1.4f..1.9f)
        shapeFitCaption(PuzzleInk(m), "tap, tap: turned twice")
    },
    GuidePage("Every piece counts", "All the pieces fit together in at least one way. If one blocks the rest, drag it back to the tray.", 3.6f) { t, m ->
        val u = minOf(size.width / 7f, size.height / 6.5f); val o = Offset((size.width - 4 * u) / 2, size.height * .12f)
        val k = smooth(t, 1f, 1.8f)
        shapeFitMini(ShapeFitBoard3, 4, 3, listOf(Triple(ShapeFitL, o, 0)), u, o)
        shapeFitPiece(ShapeFitT, o + Offset(u, 0f) + Offset(0f, k * u * 3.4f), u, 2, 1f - .3f * k, lifted = k > 0f)
        shapeFitCaption(PuzzleInk(m), if (k > .5f) "back to the tray" else "this one doesn't belong")
    },
    GuidePage("Perfect fit", "Finish without hints for three stars. A hint shows where one piece goes and why.", 3.4f) { t, m ->
        val u = minOf(size.width / 7f, size.height / 6.5f); val o = Offset((size.width - 4 * u) / 2, size.height * .12f)
        shapeFitMini(ShapeFitBoard3, 4, 3, listOf(Triple(ShapeFitL, o, 0), Triple(ShapeFitSq, o + Offset(2 * u, u), 1), Triple(ShapeFitTop, o + Offset(u, 0f), 2)), u, o, glowAll = smooth(t, .2f, .8f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) shapeFitStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
