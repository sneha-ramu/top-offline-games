package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.Nono
import com.topgames.core.games.NonoState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Nonogram: numbers beside a frosty window tell which panes to colour, and a small picture appears.

@Composable
internal fun NonogramGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<NonoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.w * it.h }
        PreparePuzzle(session, saved, { if (endless) Nono.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 1)) else if (state.dailyModeActive) Nono.new(level, currentEpochDay().toInt(), true, 1).copy(endless = false) else Nono.new(level, levelSeed(level, 41)) }) { first -> NonoTable(game, state, store, prefs, endless, first) }
    }
}

/** A stroke under the finger: nothing is painted before the finger lifts. */
private data class PaintStroke(val cells: List<Int>, val value: Int, val erase: Int?, val finger: Offset, val run: Int)

@Composable
private fun NonoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: NonoState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<NonoState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }

    val check = prefs.on("check", true); val tidy = prefs.on("tidy", true)
    var crossing by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var stroke by remember(session) { mutableStateOf<PaintStroke?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }
    val pz = remember(now.w, now.h, now.seed) { PanZoom(now.w, now.h) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val pop = remember(session) { Animatable(1f) }; var oops by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val shake = remember(session) { Animatable(0f) }
    val bloom = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    LaunchedEffect(session) { rise.animateTo(1f, tween(650, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.25f, tween(560)) } else glow.snapTo(0f) }
    LaunchedEffect(session, now.seed, prefs.number("grade", 1)) { if (endless) { val g = prefs.number("grade", 1); val seed = Random.nextInt(1, Int.MAX_VALUE); ahead.prepare(g) { Nono.new(now.level, seed, true, g) } } }

    suspend fun next(done: Int, points: Int) {
        val g = prefs.number("grade", 1); val fresh2 = ahead.take(g) { Nono.new(now.level, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        rise.animateTo(0f, tween(260)); now = fresh2.copy(done = done, points = points); bloom.snapTo(0f); fresh = emptySet(); oops = emptySet(); hint = null; crossing = false; cursor = null; finished = false
        store.playClip("paper_swipe_brush.wav", gain = .5f); rise.animateTo(1f, tween(650, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; stroke = null
        scope.launch {
            pz.zoomBy(.01f, Offset.Zero); delay(320); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .75f); delay(180) } }
            launch { delay(900); for (k in 0..15) { delay(50); sparks.burst(Offset(Random.nextFloat() * pz.view.width, Random.nextFloat() * pz.view.height), paint(now.art.joinToString("").filter { it != '.' }.random()), pz.cell, 5, .7f) } }
            bloom.animateTo(1f, tween(1900, easing = LinearEasing)); cheer = "${now.name}!"
            if (endless) { val points = now.points + Nono.score(now); store.updateVaultBestScore(game, points); delay(1900); cheer = null; next(now.done + 1, points) }
            else { delay(1100); kept = false; store.recordVaultWin(game, Nono.score(now), "${now.name}!", Nono.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (Nono.won(now)) { delay(700); finish() } }

    fun commit(at: List<Int>, value: Int) {
        if (finished || at.isEmpty()) return
        val before = now; val (s, wrong) = Nono.paint(now, at, value, check, tidy); if (s.cells == before.cells) return
        now = s; hint = null; fresh = s.cells.indices.filter { s.cells[it] != before.cells[it] }.toSet(); scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 520f)) }
        if (wrong.isNotEmpty()) { oops = wrong; scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(620, easing = LinearEasing)) }; store.playClip("sugar_no.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        else store.playClip(if (value == NonoState.OPEN) "eraser_swish.wav" else "paper_pencil_tap.wav", if (value == NonoState.CROSS) 5 else 0, if (value == NonoState.CROSS) .45f else .7f)
        if (value == NonoState.FILLED || value == NonoState.CROSS) {
            val lines = at.flatMap { listOf(it / s.w, s.h + it % s.w) }.toSet().filter { n -> val l = Nono.line(s.w, s.h, n); l.all { (s.cells[it] == NonoState.FILLED) == s.full(it) } && l.any { (before.cells[it] == NonoState.FILLED) != before.full(it) } }
            if (Nono.won(s)) finish() else if (lines.isNotEmpty()) { store.playClip("marimba_win_note.wav", minOf(12, Nono.left(before) % 8), .5f); scope.launch { wave.run(at.last(), s.w, lines.flatMap { Nono.line(s.w, s.h, it) }.toSet(), .03f) } }
        }
    }
    fun askHint() { if (finished || hint != null) return; val h = Nono.hint(now) ?: return; hint = h; stroke = null; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; if (h.wrong) { now = Nono.follow(now, h); store.playClip("eraser_swish.wav") } else commit(h.at.toList(), h.put) }
    fun undo() { if (finished || !now.log.canUndo) return; val b = now; now = Nono.undo(now); fresh = now.cells.indices.filter { now.cells[it] != b.cells[it] }.toSet(); hint = null; store.playClip("eraser_swish.wav", gain = .6f) }
    fun redo() { if (finished || !now.log.canRedo) return; val b = now; now = Nono.redo(now); fresh = now.cells.indices.filter { now.cells[it] != b.cells[it] }.toSet(); hint = null; store.playClip("paper_pencil_tap.wav", gain = .6f) }
    /** What a stroke from [from] to [to] would paint. It keeps to one line and leaves squares alone that already hold something. */
    fun plan(from: Int, to: Int, other: Boolean, finger: Offset): PaintStroke {
        val w = now.w; val x0 = from % w; val y0 = from / w; val x1 = to % w; val y1 = to / w; val flat = abs(x1 - x0) >= abs(y1 - y0); val tool = if (crossing != other) NonoState.CROSS else NonoState.FILLED
        val path = if (flat) (if (x1 >= x0) x0..x1 else x0 downTo x1).map { y0 * w + it } else (if (y1 >= y0) y0..y1 else y0 downTo y1).map { it * w + x0 }
        val there = now.cells[from]; val erase = there.takeIf { it != NonoState.OPEN }; val cells = path.filter { now.cells[it] == (erase ?: NonoState.OPEN) && !(erase == NonoState.FILLED && check) }
        val line = Nono.line(w, now.h, if (flat) y0 else now.h + x0); val full = cells.toSet(); var a = line.indexOf(path.last()); var b = a
        val colour = if (erase == null) tool else NonoState.OPEN; fun same(k: Int) = k in line.indices && (line[k] in full || now.cells[line[k]] == colour)
        while (same(a - 1)) a--; while (same(b + 1)) b++
        return PaintStroke(cells, colour, erase, finger, if (path.size > 1 || colour == NonoState.FILLED) b - a + 1 else 0)
    }
    val planNow by rememberUpdatedState { a: Int, b: Int, o: Boolean, f: Offset -> plan(a, b, o, f) }; val commitNow by rememberUpdatedState { a: List<Int>, v: Int -> commit(a, v) }; val free by rememberUpdatedState(!finished && !options)

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / now.w + go.second).coerceIn(0, now.h - 1) * now.w + (c % now.w + go.first).coerceIn(0, now.w - 1); pz.show(cursor!!); true }
            (k == Key.Spacebar || k == Key.Enter || k == Key.X) && cursor != null -> { val p = plan(c, c, k == Key.X && !crossing, Offset.Zero); commit(p.cells, p.value); true }
            k == Key.X -> { crossing = !crossing; true }
            k == Key.Z || k == Key.U -> { undo(); true }
            k == Key.Y -> { redo(); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val room = remember(now.art) { ClueRoom(now) }; val left = Nono.left(now); val all = remember(now.art) { now.cells.indices.count { now.full(it) } }
        GameTable(
            ratio = { _ -> ((now.w + room.left) / (now.h + room.top)).coerceIn(.62f, 1.4f) }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless  ·  ${Nono.Grades[now.grade]}" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's picture" else "Level ${now.level}") + "  ·  ${now.w} by ${now.h}",
                    if (finished) now.name else if (left == 1) "1 square left" else "$left squares left", 1f - left / all.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it back" else if (hint?.put == NonoState.FILLED) "Colour" else "Cross", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(crossing, "Colour", "Cross", if (low) 48.dp else 56.dp, { crossing = it; store.playTap() }) { right -> if (right) crossMark(center, size.width * .26f, Color(0xFF6A7BA8)) else pane(center, size.width * .62f, Frost.full, 1f) }
                        val tools = buildList {
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                            if (pz.most > 1.3f) { val near = pz.zoom > 1.05f; add(PuzzleTool(if (near) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn, if (near) "Smaller" else "Bigger", ready = !finished) { pz.zoomBy(if (near) .01f else pz.most, Offset(pz.view.width / 2, pz.view.height / 2)); store.playTap() }) }
                            if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ::undo else null, if (now.log.canRedo && !finished) ::redo else null, tools)
                    }
                }
            }
        ) { _ ->
            NonoBoard(now, room, pz, stroke, cursor, hint, finished, fresh, { pop.value }, oops, { shake.value }, { bloom.value }, { glow.value }, { rise.value }, wave,
                Modifier.fillMaxSize().semantics { contentDescription = "Picture of ${now.w} by ${now.h} squares, $left still to colour." }.pointerInput(session, pz, room) {
                    fun corner() = Offset(size.width - pz.view.width, size.height - pz.view.height)
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); if (!free) return@awaitEachGesture
                        val start = pz.cellAt(down.position - corner()); var other = currentEvent.buttons.isSecondaryPressed; var at = start; var two = false; var moved = false; cursor = null
                        if (start != null) stroke = planNow(start, start, other, down.position)
                        val until = down.uptimeMillis + 380L; var clock = down.uptimeMillis; var waited = other
                        while (true) {
                            val e = if (waited || moved || two) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { waited = true; if (start != null && now.cells[start] == NonoState.OPEN) { other = !other; haptic.performHapticFeedback(HapticFeedbackType.LongPress); stroke = planNow(start, start, other, down.position) }; continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; if (e.changes.none { it.pressed }) { e.changes.forEach { it.consume() }; break }
                            if (e.changes.count { it.pressed } >= 2) { two = true; stroke = null; pz.zoomBy(e.calculateZoom(), e.calculateCentroid() - corner()); pz.move(e.calculatePan()) }
                            else if (!two && start != null && free) { val p = e.changes.first { it.pressed }.position; val q = p - corner(); val i = pz.cellAt(Offset(q.x.coerceIn(0f, pz.view.width - 1f), q.y.coerceIn(0f, pz.view.height - 1f))) ?: at!!; if (i != at) { moved = true; store.playClip("paper_pencil_tap.wav", 3, .22f) }; at = i; stroke = planNow(start, i, other, p) }
                            e.changes.forEach { it.consume() }
                        }
                        val s = stroke; stroke = null; if (s != null && !two && free) commitNow(s.cells, s.value)
                    }
                }.pointerInput(pz) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { val c = e.changes.first(); pz.zoomBy(if (c.scrollDelta.y < 0) 1.15f else 1f / 1.15f, c.position - Offset(size.width - pz.view.width, size.height - pz.view.height)); c.consume() } } } })
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) { Cheer(cheer) }
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Check as I go", "A square that stays empty turns into a cross when you colour it.", check) { prefs.set("check", it) }
            SwitchRow("Cross for me", "A finished line gets its last crosses by itself.", tidy) { prefs.set("tidy", it) }
            if (endless) ChoiceRow("How big?", "Starts a new picture", Nono.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; scope.launch { next(now.done, now.points) } } }
            val found = if (endless || state.dailyModeActive) store.statsFor(game).currentLevel - 1 else now.level - 1
            Text("Your pictures  ·  ${found.coerceIn(0, Nono.pictures.size)} of ${Nono.pictures.size}", Modifier.padding(start = 4.dp, top = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Album(found)
        }
    }
}

/** All pictures found so far, as small as stamps. */
@Composable
private fun Album(found: Int) {
    val ink = rememberPuzzleInk(); val rows = (Nono.pictures.size + 6) / 7; val deep = Look.CreamDeep; val soft = Look.InkSoft
    Canvas(Modifier.fillMaxWidth().aspectRatio(7f / rows).semantics { contentDescription = "${found.coerceIn(0, Nono.pictures.size)} pictures found" }) {
        val u = size.width / 7
        Nono.pictures.forEachIndexed { i, p ->
            val o = Offset(i % 7 * u + u * .05f, i / 7 * u + u * .05f); val s = u * .9f; drawRoundRect(if (i < found) Frost.sky else deep, o, Size(s, s), CornerRadius(s * .2f))
            if (i < found) { val q = s * .80f / maxOf(p.art.size, p.art[0].length); val c = o + Offset((s - q * p.art[0].length) / 2, (s - q * p.art.size) / 2); p.art.forEachIndexed { y, r -> r.forEachIndexed { x, ch -> if (ch != '.') drawRect(paint(ch), c + Offset(x * q, y * q), Size(q * 1.06f, q * 1.06f)) } } }
            else with(ink) { word("${i + 1}", o + Offset(s / 2, s / 2), s * .34f, soft, alpha = .7f) }
        }
    }
}

// ==================== THE BOARD ====================

/** The numbers, and how much room they need beside the squares, counted in squares. */
private class ClueRoom(s: NonoState) {
    val rows = List(s.h) { Nono.rowClue(s, it).ifEmpty { listOf(0) } }; val columns = List(s.w) { Nono.columnClue(s, it).ifEmpty { listOf(0) } }
    val left = rows.maxOf { wide(it) } + .36f; val top = columns.maxOf { it.size } * HIGH + .30f
    companion object { const val HIGH = .72f; const val DIGIT = .37f; const val GAP = .25f; fun wide(c: List<Int>) = c.sumOf { it.toString().length } * DIGIT + (c.size - 1) * GAP }
}

private object Frost {
    val frame get() = if (Look.dark) Color(0xFF34437A) else Color(0xFFFFFFFF)
    val edge get() = if (Look.dark) Color(0xFF1B2549) else Color(0xFFA9C4E4)
    val strip get() = if (Look.dark) Color(0xFF2A3666) else Color(0xFFE9F2FC)
    val strip2 get() = if (Look.dark) Color(0xFF313F75) else Color(0xFFDCE9F8)
    val line get() = if (Look.dark) Color(0xFF45548F) else Color(0xFFC3D5EC)
    val bold get() = if (Look.dark) Color(0xFF8799DD) else Color(0xFF6F8CC0)
    val cell get() = if (Look.dark) Color(0xFF1F2951) else Color(0xFFFBFDFF)
    val full get() = if (Look.dark) Color(0xFF8FB0FF) else Color(0xFF4457B8)
    val ink get() = if (Look.dark) Color(0xFFF4F1FF) else Color(0xFF2B2C5E)
    val cross get() = if (Look.dark) Color(0xFF6E7EBB) else Color(0xFF9DB0D2)
    val sky get() = if (Look.dark) Color(0xFF3A4A86) else Color(0xFFCFE6F8)
}

private fun paint(c: Char): Color = when (c) {
    'r' -> Color(0xFFE2434B); 'o' -> Color(0xFFF58A2C); 'y' -> Color(0xFFFFCF3F); 'g' -> Color(0xFF4BA94F); 'd' -> Color(0xFF2C7A3D); 'l' -> Color(0xFFA3D65C); 'b' -> Color(0xFF3F7FDB); 'c' -> Color(0xFF8FD3F2); 'n' -> Color(0xFF2B3F86); 'p' -> Color(0xFFFF9DB5)
    'v' -> Color(0xFF9A63D8); 'w' -> Color(0xFFFFFFFF); 'k' -> Color(0xFF33293B); 's' -> Color(0xFF98A2B3); 'e' -> Color(0xFFD9DEE6); 'm' -> Color(0xFF8A5638); 't' -> Color(0xFFE3B57C); else -> Color.Transparent
}

/** One coloured pane: glass with a light edge above and a deep one below. */
private fun DrawScope.pane(c: Offset, side: Float, color: Color, alpha: Float, flat: Float = 0f) {
    if (side < .5f) return; val s = side; val o = c - Offset(s / 2, s / 2); val r = CornerRadius(s * .20f * (1f - flat))
    drawRoundRect(lerp(color, Color(0xFF14123A), .34f), o, Size(s, s), r, alpha = alpha * (1f - flat * .75f)); val h = s * (.90f + .10f * flat)
    drawRoundRect(Brush.linearGradient(listOf(lerp(color, Color.White, .24f * (1f - flat * .7f)), color), o, o + Offset(s * .6f, h)), o, Size(s, h), r, alpha = alpha)
    drawRoundRect(Color.White, o + Offset(s * .14f, s * .10f), Size(s * .34f, s * .10f), CornerRadius(s * .05f), alpha = alpha * .42f * (1f - flat * .65f))
}
private fun DrawScope.crossMark(c: Offset, r: Float, color: Color, alpha: Float = 1f) { for (q in listOf(-1f, 1f)) drawLine(color, c + Offset(-r, -r * q), c + Offset(r, r * q), r * .42f, StrokeCap.Round, alpha = alpha) }

@Composable
private fun NonoBoard(
    s: NonoState, room: ClueRoom, pz: PanZoom, stroke: PaintStroke?, cursor: Int?, hint: LogicHint?, finished: Boolean, fresh: Set<Int>, pop: () -> Float, oops: Set<Int>, shake: () -> Float,
    bloom: () -> Float, glow: () -> Float, rise: () -> Float, wave: BoardWave, modifier: Modifier
) {
    val ink = rememberPuzzleInk(); val density = LocalDensity.current
    val ticks = remember(s.cells) { List(s.w + s.h) { n -> val c = if (n < s.h) room.rows[n] else room.columns[n - s.h]; if (c == listOf(0)) listOf(Nono.line(s.w, s.h, n).none { s.cells[it] == NonoState.OPEN }) else Nono.ticks(Nono.line(s.w, s.h, n).map { s.cells[it] }, c) } }
    Canvas(modifier.onSizeChanged { val f = minOf(it.width / (s.w + room.left), it.height / (s.h + room.top)); with(density) { pz.fitTo(Size(it.width - room.left * f, it.height - room.top * f), 0f, 0f, 42.dp.toPx()) } }) {
        val f = minOf(size.width / (s.w + room.left), size.height / (s.h + room.top)); val grid = Offset(size.width - pz.view.width, size.height - pz.view.height); val b = bloom(); val k = smooth(b, .62f, .92f); val calm = 1f - smooth(b, .05f, .40f); val u0 = pz.cell; if (u0 <= 0f) return@Canvas
        // The frame, painted white like a window.
        val t = 8.dp.toPx(); for (i in 3 downTo 1) drawRoundRect(Color(0xFF14264A).copy(alpha = .06f), Offset(-t, -t + i * 2.dp.toPx()), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(22.dp.toPx()))
        drawRoundRect(Frost.edge, Offset(-t, -t + 3.dp.toPx()), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(22.dp.toPx())); drawRoundRect(Frost.frame, Offset(-t, -t), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(22.dp.toPx())); drawRoundRect(lerp(Frost.cell, Frost.sky, 1f - calm), size = size, cornerRadius = CornerRadius(9.dp.toPx()))
        val big = minOf(size.width * .90f / s.w, size.height * .90f / s.h); val u = u0 + (big - u0) * k; val o0 = grid + pz.corner; val o = o0 + (Offset((size.width - big * s.w) / 2, (size.height - big * s.h) / 2) - o0) * k
        val look = stroke?.let { st -> st.cells.lastOrNull() } ?: cursor; val ready = rise()
        if (calm > .01f) {
            // Strips with the numbers; the line under the finger stands out.
            clipRect(0f, grid.y, grid.x, size.height) { for (y in 0 until s.h) { val top = o.y + y * u; if (top > size.height || top + u < grid.y) continue; val on = look != null && look / s.w == y || hint != null && hint.because.size == s.w && hint.because.all { it / s.w == y }
                drawRoundRect(if (on) Paper.picked else if (y % 2 == 0) Frost.strip else Frost.strip2, Offset(0f, top + u * .05f), Size(grid.x - f * .07f, u * .90f), CornerRadius(f * .24f), alpha = calm); var x = grid.x - f * .22f
                for (j in room.rows[y].indices.reversed()) { val n = room.rows[y][j]; val wd = n.toString().length * ClueRoom.DIGIT * f; val done = ticks[y][j]; with(ink) { word("$n", Offset(x - wd / 2, top + u / 2), f * .62f, if (done) Frost.cross else if (on && Look.dark) Color.White else Frost.ink, FontWeight.ExtraBold, calm * ready) }; if (done) drawLine(Frost.cross, Offset(x - wd * 1.05f, top + u / 2), Offset(x + wd * .05f, top + u / 2), f * .06f, StrokeCap.Round, alpha = calm); x -= wd + ClueRoom.GAP * f } } }
            clipRect(grid.x, 0f, size.width, grid.y) { for (x in 0 until s.w) { val lft = o.x + x * u; if (lft > size.width || lft + u < grid.x) continue; val on = look != null && look % s.w == x || hint != null && hint.because.size == s.h && hint.because.all { it % s.w == x }
                drawRoundRect(if (on) Paper.picked else if (x % 2 == 0) Frost.strip else Frost.strip2, Offset(lft + u * .05f, 0f), Size(u * .90f, grid.y - f * .07f), CornerRadius(f * .24f), alpha = calm); var y = grid.y - f * .20f - f * ClueRoom.HIGH / 2
                for (j in room.columns[x].indices.reversed()) { val n = room.columns[x][j]; val done = ticks[s.h + x][j]; val c = Offset(lft + u / 2, y); with(ink) { word("$n", c, f * .62f, if (done) Frost.cross else if (on && Look.dark) Color.White else Frost.ink, FontWeight.ExtraBold, calm * ready) }; if (done) { val wd = n.toString().length * f * .20f; drawLine(Frost.cross, c - Offset(wd, 0f), c + Offset(wd, 0f), f * .06f, StrokeCap.Round, alpha = calm) }; y -= f * ClueRoom.HIGH } } }
        }
        clipRect(if (k > 0f) 0f else grid.x, if (k > 0f) 0f else grid.y, size.width, size.height) {
            hint?.let { h -> if (!h.wrong) for (i in h.because) drawRect(Paper.near, o + Offset(i % s.w * u, i / s.w * u), Size(u, u)) }
            if (look != null && stroke != null) { drawRect(Paper.near, Offset(o.x, o.y + look / s.w * u), Size(u * s.w, u), alpha = .8f); drawRect(Paper.near, Offset(o.x + look % s.w * u, o.y), Size(u, u * s.h), alpha = .8f) }
            val thin = maxOf(1f, u * .025f); val fat = maxOf(2f, u * .075f)
            if (calm > .01f) { for (x in 0..s.w) drawLine(if (x % 5 == 0 || x == s.w) Frost.bold else Frost.line, o + Offset(x * u, 0f), o + Offset(x * u, u * s.h), if (x % 5 == 0 || x == s.w) fat else thin, alpha = calm); for (y in 0..s.h) drawLine(if (y % 5 == 0 || y == s.h) Frost.bold else Frost.line, o + Offset(0f, y * u), o + Offset(u * s.w, y * u), if (y % 5 == 0 || y == s.h) fat else thin, alpha = calm) }
            val going = stroke?.cells?.toSet() ?: emptySet(); val mid = Offset((s.w - 1) / 2f, (s.h - 1) / 2f); val far = hypot(mid.x, mid.y) + .01f; val sh = shake(); val p = pop()
            for (i in s.cells.indices) {
                val x = i % s.w; val y = i / s.w; val c = o + Offset((x + .5f) * u, (y + .5f) * u); if (c.x < grid.x - u && k == 0f || c.y < grid.y - u && k == 0f || c.x > size.width + u || c.y > size.height + u) continue
                val turn = if (b > 0f) ((b - hypot(x - mid.x, y - mid.y) / far * .34f) / .22f).coerceIn(0f, 1f) else 0f; val hop = wave.lift(i); val grow = if (i in fresh) p else 1f
                when (s.cells[i]) {
                    NonoState.FILLED -> { val side = u * .86f * grow * (1f + .12f * hop); if (turn <= 0f) pane(c - Offset(0f, hop * u * .10f), side, Frost.full, if (i in going) .35f else 1f) else { val w = abs(cos(turn * PI.toFloat())); val done = turn > .5f; val full = smooth(turn, .5f, 1f); val sz = u * (.86f + .145f * full); val col = if (done) paint(s.art[y][x]) else Frost.full; scale(maxOf(.02f, w), 1f, c) { pane(c, sz, col, 1f, full) } } }
                    NonoState.CROSS -> { val bad = i in oops && sh > 0f; val dx = if (bad) sin(sh * 26f) * sh * u * .14f else 0f; if (bad) drawRoundRect(Paper.wrongFill, c - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .2f), alpha = sh); crossMark(c + Offset(dx, 0f), u * .17f * grow, if (bad) Paper.wrong else Frost.cross, calm * if (i in going) .3f else 1f) }
                }
                if (i in going) when (stroke!!.value) { NonoState.FILLED -> pane(c, u * .80f, lerp(Frost.full, Color.White, .12f), .85f); NonoState.CROSS -> crossMark(c, u * .20f, Frost.full, .9f) }
            }
            hint?.let { h -> val g = glow(); for (i in h.at) { val at = o + Offset(i % s.w * u + u * .07f, i / s.w * u + u * .07f); val col = if (h.wrong) Paper.wrong else if (h.put == NonoState.FILLED) Frost.full else Frost.cross; drawRoundRect(col, at, Size(u * .86f, u * .86f), CornerRadius(u * .2f), alpha = .15f + .40f * g); drawRoundRect(col, at, Size(u * .86f, u * .86f), CornerRadius(u * .2f), style = Stroke(u * .07f), alpha = .5f + .5f * g); if (h.put == NonoState.CROSS && !h.wrong) crossMark(at + Offset(u * .43f, u * .43f), u * .17f, Frost.full, .4f + .6f * g) } }
            if (cursor != null) drawRoundRect(Color(0xFFF2A01E), o + Offset(cursor % s.w * u, cursor / s.w * u), Size(u, u), CornerRadius(u * .18f), style = Stroke(u * .10f))
        }
        // How long the run under the finger is.
        if (stroke != null && stroke.run > 0 && (stroke.cells.size > 1 || stroke.value == NonoState.FILLED)) { val r = 21.dp.toPx(); val c = Offset(stroke.finger.x.coerceIn(r, size.width - r), (stroke.finger.y - 62.dp.toPx()).coerceAtLeast(r - t)); drawCircle(Color.Black.copy(alpha = .22f), r * 1.04f, c + Offset(0f, r * .12f)); drawCircle(Color(0xFFFFD466), r, c); drawCircle(Color.White, r * .92f, c, style = Stroke(r * .08f), alpha = .7f); with(ink) { word("${stroke.run}", c, r * 1.05f, Color(0xFF3F1B45), FontWeight.Black) } }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small finished or half finished picture with its frame. [shown] tells how each square looks: 0 open, 1 coloured in blue, 2 cross, 3 in its own colour. */
private fun DrawScope.miniNono(ink: PuzzleInk, art: List<String>, u: Float, o: Offset, clues: Boolean, shown: (Int, Int) -> Int) {
    val w = art[0].length; val h = art.size; val rows = art.map { r -> Nono.clue(r.map { it != '.' }) }; val cols = List(w) { x -> Nono.clue(art.map { it[x] != '.' }) }; val l = if (clues) rows.maxOf { ClueRoom.wide(it) } + .4f else 0f; val tp = if (clues) cols.maxOf { it.size } * ClueRoom.HIGH + .35f else 0f; val t = u * .22f; val area = Size((w + l) * u, (h + tp) * u); val g = o + Offset(l * u, tp * u)
    drawRoundRect(Frost.edge, o + Offset(-t, -t + u * .10f), Size(area.width + 2 * t, area.height + 2 * t), CornerRadius(u * .42f)); drawRoundRect(Frost.frame, o + Offset(-t, -t), Size(area.width + 2 * t, area.height + 2 * t), CornerRadius(u * .42f)); drawRoundRect(if (clues) Frost.cell else Frost.sky, o, area, CornerRadius(u * .18f))
    if (clues) {
        rows.forEachIndexed { y, c -> val c0 = g + Offset(0f, y * u); drawRoundRect(if (y % 2 == 0) Frost.strip else Frost.strip2, Offset(o.x, c0.y + u * .05f), Size(l * u - u * .07f, u * .9f), CornerRadius(u * .24f)); var x = g.x - u * .22f; for (n in c.reversed()) { val wd = "$n".length * ClueRoom.DIGIT * u; with(ink) { word("$n", Offset(x - wd / 2, c0.y + u / 2), u * .62f, Frost.ink, FontWeight.ExtraBold) }; x -= wd + ClueRoom.GAP * u } }
        cols.forEachIndexed { x, c -> val c0 = g + Offset(x * u, 0f); drawRoundRect(if (x % 2 == 0) Frost.strip else Frost.strip2, Offset(c0.x + u * .05f, o.y), Size(u * .9f, tp * u - u * .07f), CornerRadius(u * .24f)); var y = g.y - u * .2f - u * ClueRoom.HIGH / 2; for (n in c.reversed()) { with(ink) { word("$n", Offset(c0.x + u / 2, y), u * .62f, Frost.ink, FontWeight.ExtraBold) }; y -= u * ClueRoom.HIGH } }
        for (x in 0..w) drawLine(if (x % 5 == 0) Frost.bold else Frost.line, g + Offset(x * u, 0f), g + Offset(x * u, h * u), u * if (x % 5 == 0) .06f else .03f); for (y in 0..h) drawLine(if (y % 5 == 0) Frost.bold else Frost.line, g + Offset(0f, y * u), g + Offset(w * u, y * u), u * if (y % 5 == 0) .06f else .03f)
    }
    for (y in 0 until h) for (x in 0 until w) { val c = g + Offset((x + .5f) * u, (y + .5f) * u); when (shown(x, y)) { 1 -> pane(c, u * .86f, Frost.full, 1f); 2 -> crossMark(c, u * .17f, Frost.cross); 3 -> if (art[y][x] != '.') pane(c, u * 1.005f, paint(art[y][x]), 1f, 1f) } }
}

private val HeartArt = listOf(".r.r.", "rrrrr", "rrrrr", ".rrr.", "..r..")

internal val NonogramCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val art = Nono.pictures.first { it.name == "Fox" }.art; val w = art[0].length; val h = art.size; val u = minOf(size.width * .80f / w, size.height * .78f / h); val o = Offset((size.width - u * w) / 2, (size.height - u * h) / 2)
    miniNono(PuzzleInk(m), art, u, o, false) { _, _ -> 3 }
}

private fun DrawScope.fit(art: List<String>): Pair<Float, Offset> { val u = minOf(size.width * .80f / (art[0].length + 1.6f), size.height * .80f / (art.size + 1.3f)); return u to Offset((size.width - u * (art[0].length + 1.4f)) / 2, (size.height - u * (art.size + 1.07f)) / 2) }

internal val NonogramGuide = listOf(
    GuidePage("Numbers hide a picture", "A 3 means three coloured squares in a row. A 1 and a 1 means two single ones with a gap between them.", 4f) { t, m ->
        val (u, o) = fit(HeartArt); val g = o + Offset(1.39f * u, 1.07f * u); val row = if (t < 1.7f) 0 else 3
        miniNono(PuzzleInk(m), HeartArt, u, o, true) { x, y -> val on = HeartArt[y][x] != '.'; if (y == 0 && on && t > .6f + x * .12f) 1 else if (y == 3 && on && t > 2f + x * .12f) 1 else 0 }
        drawRoundRect(Color(0xFFF2A01E), Offset(o.x, g.y + row * u), Size(g.x - o.x, u), CornerRadius(u * .25f), style = Stroke(u * .08f), alpha = .4f + .6f * abs(sin(t * 3f)))
    },
    GuidePage("Drag to colour", "Slide along a line to colour many squares at once. A bubble counts them for you.", 3.2f) { t, m ->
        val (u, o) = fit(HeartArt); val g = o + Offset(1.39f * u, 1.07f * u); val far = smooth(t, .7f, 1.7f) * 4f; val n = if (t < .7f) 0 else (far + .5f).toInt() + 1; val ink = PuzzleInk(m)
        miniNono(ink, HeartArt, u, o, true) { x, y -> if (y == 1 && x < n) 1 else 0 }
        val tip = g + Offset((.5f + far) * u, 1.5f * u); val off = Offset(size.width * .2f, size.height) ; val p = off + (tip - off) * smooth(t, .1f, .6f)
        if (n > 0 && t < 2.3f) { drawCircle(Color(0xFFFFD466), u * .52f, tip - Offset(0f, u * 1.25f)); with(ink) { word("$n", tip - Offset(0f, u * 1.25f), u * .6f, Color(0xFF3F1B45), FontWeight.Black) } }
        drawFinger(p + Offset(u * .1f, u * .2f), u * .85f, 1f - smooth(t, 2.2f, 2.7f), pressed = t in .65f..2f)
    },
    GuidePage("Cross out the rest", "Switch to Cross, or hold a square. Crosses keep track of the squares you can rule out.", 3.2f) { t, m ->
        val (u, o) = fit(HeartArt); val g = o + Offset(1.39f * u, 1.07f * u); val spots = listOf(0 to 3, 4 to 3, 0 to 4); val n = listOf(.8f, 1.4f, 2f).count { t > it }
        miniNono(PuzzleInk(m), HeartArt, u, o, true) { x, y -> if (y in 1..2) 1 else if (y == 3 && x in 1..3) 1 else if (spots.take(n).any { it.first == x && it.second == y }) 2 else 0 }
        val k = minOf(n, 2); val a = g + Offset((spots[k].first + .5f) * u, (spots[k].second + .5f) * u); val b = if (k == 0) Offset(size.width * .1f, size.height) else g + Offset((spots[k - 1].first + .5f) * u, (spots[k - 1].second + .5f) * u); val st = listOf(.2f, .9f, 1.5f)[k]
        drawFinger(b + (a - b) * smooth(t, st, st + .45f) + Offset(u * .1f, u * .2f), u * .85f, 1f - smooth(t, 2.3f, 2.8f), pressed = listOf(.8f, 1.4f, 2f).any { t in it - .12f..it + .12f })
    },
    GuidePage("A picture appears", "When every line is right, the squares turn over and show their colours. You never have to guess.", 3f) { t, m ->
        val art = Nono.pictures.first { it.name == "Penguin" }.art; val u = minOf(size.width * .74f / art[0].length, size.height * .80f / art.size); val o = Offset((size.width - u * art[0].length) / 2, (size.height - u * art.size) / 2)
        miniNono(PuzzleInk(m), art, u, o, false) { x, y -> if (hypot(x - 4.5f, y - 4.5f) < (t - .5f) * 5.5f) 3 else if (art[y][x] != '.') 1 else 0 }
    }
)
