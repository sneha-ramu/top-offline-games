package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.isSecondaryPressed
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
import com.topgames.core.games.SeaIslands
import com.topgames.core.games.SeaIslandsState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Sea Islands: an old sea chart in a driftwood frame. Pour the sea in; what is left becomes sandy islands, and finished ones turn green.

@Composable
internal fun SeaIslandsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SeaIslandsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.w * it.h && it.clues.size == it.w * it.h }
        PreparePuzzle(session, saved, {
            if (endless) SeaIslands.new(level, Random.nextInt(1, Int.MAX_VALUE), true, seaIslandsSize(prefs)) else if (state.dailyModeActive) SeaIslands.new(level, currentEpochDay().toInt() * 37 + 157, size = 7) else SeaIslands.new(level, levelSeed(level, 157))
        }) { SeaIslandsTable(game, state, store, prefs, endless, it) }
    }
}
private fun seaIslandsSize(prefs: PuzzlePrefs) = listOf(5, 7, 8, 9)[prefs.number("size", 1).coerceIn(0, 3)]

@Composable
private fun SeaIslandsTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: SeaIslandsState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<SeaIslandsState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val wash = prefs.on("wash", false); val showClash = prefs.on("clash", true)
    var landing by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var under by remember(session) { mutableStateOf<Int?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }; var boardPx by remember(session) { mutableStateOf(1f) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val pour = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    val tide by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)))
    LaunchedEffect(session) { rise.animateTo(1f, tween(800, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = seaIslandsSize(prefs); ahead.prepare(z) { SeaIslands.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val clash = remember(now.cells, showClash) { if (showClash) SeaIslands.clashes(now) else emptySet() }
    val done = remember(now.cells) { SeaIslands.complete(now) }; val islands = remember(now.clues) { now.clues.count { it > 0 } }
    val seaWant = remember(now.clues) { SeaIslands.map(now).seaTotal }; val seaNow = now.cells.count { it == SeaIslands.SEA }

    suspend fun next(count: Int, points: Int) {
        val z = seaIslandsSize(prefs); val f = ahead.take(z) { SeaIslands.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = count, points = points); hint = null; cursor = null; fresh = emptySet(); finished = false; store.playClip("sand_brush_soft.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(800, easing = LinearEasing))
    }
    fun spot(i: Int): Offset { val pad = boardPx * SeaIslandsChart.PAD; val u = (boardPx - 2 * pad) / now.w; return Offset(pad + (i % now.w + .5f) * u, pad + (i / now.w + .5f) * u) }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null; cursor = null
        scope.launch {
            delay(300); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(150) } }
            launch { wave.run(from, now.w, now.cells.indices.filter { now.answer[it] == 0 }.toSet(), step = .06f) }
            launch { for (i in now.clues.indices.filter { now.clues[it] > 0 }.shuffled()) { sparks.burst(spot(i), SeaIslandsChart.sparks.random(), boardPx / now.w, 7, .7f); delay(90) } }
            delay(1500)
            if (endless) { val points = now.points + SeaIslands.score(now); store.updateVaultBestScore(game, points); cheer = listOf("Land ahoy!", "Every island found!", "Calm seas!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, SeaIslands.score(now), "Level ${now.level} done!", SeaIslands.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (SeaIslands.won(now)) { delay(700); finish(0) } }

    fun after(before: SeaIslandsState, at: Int, sound: Boolean = true) {
        hint = null
        if (SeaIslands.won(now)) { finish(at); return }
        val bad = SeaIslands.clashes(now) - SeaIslands.clashes(before)
        if (bad.isNotEmpty() && showClash) scope.launch { delay(80); store.playClip("sugar_no.wav", gain = .35f); shake.snapTo(1f); shake.animateTo(0f, tween(520)) }
        else if (sound && (SeaIslands.complete(now) - SeaIslands.complete(before)).isNotEmpty()) scope.launch { delay(90); store.playClip("glass_clink_chime.wav", (SeaIslands.complete(now).size * 12 / islands.coerceAtLeast(1)), .45f) }
    }
    /** Sea all round islands that have just been finished, when that switch is on. */
    fun washed(s: SeaIslandsState, change: Map<Int, Int>): Map<Int, Int> {
        if (!wash) return change
        val t = SeaIslands.set(s, change); val m = SeaIslands.map(t); val out = HashMap(change)
        for (c in SeaIslands.complete(t) - SeaIslands.complete(s)) { val seen = HashSet<Int>(); val todo = ArrayDeque(listOf(c)); seen += c
            while (todo.isNotEmpty()) { val i = todo.removeFirst(); for (j in m.sides[i]) if (j !in seen) { if (t.cells[j] == SeaIslands.SEA) continue; if (t.cells[j] == SeaIslands.LAND || t.clues[j] > 0) { seen += j; todo += j } else out[j] = SeaIslands.SEA } } }
        return out
    }
    /** What a touch does: [land] dots the square, else pours sea in; the same again clears it. [force] paints that value. */
    fun act(i: Int, land: Boolean, force: Int? = null) {
        if (finished || now.clues[i] > 0) return
        val want = force ?: (if (land) SeaIslands.LAND else SeaIslands.SEA).let { if (now.cells[i] == it) SeaIslands.OPEN else it }
        if (now.cells[i] == want) return
        val change = washed(now, mapOf(i to want))
        val before = now; now = SeaIslands.set(now, change); if (now === before) return
        fresh = change.keys; scope.launch { pour.snapTo(0f); pour.animateTo(1f, tween(380)) }
        when (want) { SeaIslands.SEA -> { store.playClip("farm_water.wav", Random.nextInt(-2, 3), .32f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; SeaIslands.LAND -> store.playClip("sand_brush_soft.wav", 3, .5f); else -> store.playClip("eraser_swish.wav", gain = .4f) }
        after(before, i)
    }
    fun askHint() { if (finished) return; val h = SeaIslands.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now; val change = if (h.wrong) h.at.associateWith { SeaIslands.OPEN } else washed(now, h.at.associateWith { h.put }); now = SeaIslands.set(now, change); fresh = change.keys; scope.launch { pour.snapTo(0f); pour.animateTo(1f, tween(380)) }
        store.playClip(if (h.wrong) "eraser_swish.wav" else if (h.put == SeaIslands.SEA) "farm_water.wav" else "sand_brush_soft.wav", gain = .5f); after(before, h.at.first()) }
    fun change(to: SeaIslandsState) { if (finished || to == now) return; val before = now; now = to; fresh = emptySet(); store.playClip("eraser_swish.wav", gain = .45f); after(before, 0, false) }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: 0; val w = now.w
        when {
            options -> false
            go != null -> { cursor = if (cursor == null) 0 else (c / w + go.second).coerceIn(0, now.h - 1) * w + (c % w + go.first).coerceIn(0, w - 1); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { act(c, landing); true }
            k == Key.S && cursor != null -> { act(c, false); true }
            (k == Key.L || k == Key.Period || k == Key.D) && cursor != null -> { act(c, true); true }
            k == Key.Z || k == Key.U -> { change(SeaIslands.undo(now)); true }
            k == Key.Y -> { change(SeaIslands.redo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || cursor != null) -> { hint = null; cursor = null; true }
            else -> false
        }
    }) { low ->
        val w = now.w; val h = now.h
        GameTable(
            ratio = { _ -> seaIslandsRatio(w, h) }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's chart" else "Level ${now.level}  ·  ${SeaIslands.Grades[now.grade]}") + "  ·  $w by $h",
                    if (finished) "Solved!" else if (clash.isNotEmpty()) "A rule is broken" else "${done.size} of $islands island${if (islands == 1) "" else "s"} found", (seaNow.coerceAtMost(seaWant) + done.size * 2f) / (seaWant + islands * 2f), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Fix it" else if (hint?.put == SeaIslands.SEA) "Pour sea" else "Mark land", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(landing, "Sea", "Land", if (low) 48.dp else 56.dp, { landing = it; store.playTap() }) { right -> val c = center; val r = size.minDimension * .36f
                            if (right) { drawCircle(SeaIslandsChart.sand, r, c); drawCircle(SeaIslandsChart.pebble, r * .28f, c) }
                            else { drawCircle(SeaIslandsChart.seaTop, r, c); for (k in 0..1) { val y = c.y - r * .2f + k * r * .45f; drawLine(Color.White.copy(alpha = .8f), Offset(c.x - r * .55f, y), Offset(c.x + r * .55f, y - r * .08f), r * .14f, StrokeCap.Round) } } }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(SeaIslands.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(SeaIslands.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.cells.any { it != 0 }) { change(SeaIslands.clear(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val actNow by rememberUpdatedState { i: Int, other: Boolean, force: Int? -> cursor = null; act(i, landing != other, force) }; val nowNow by rememberUpdatedState(now); val landNow by rememberUpdatedState(landing)
            SeaIslandsBoard(SeaIslandsView(now, clash, done, under, cursor, hint, fresh, { pour.value }, { shake.value }, { glow.value }, { rise.value }, { tide }, wave),
                Modifier.fillMaxSize().onSizeChanged { boardPx = it.width.toFloat() }.semantics { contentDescription = "Sea Islands board, $w by $h squares. ${done.size} of $islands islands found." }.pointerInput(session, w, h) {
                    fun cell(p: Offset): Int { val pad = size.width * SeaIslandsChart.PAD; val u = (size.width - 2 * pad) / w; return ((p.y - pad) / u).toInt().coerceIn(0, h - 1) * w + ((p.x - pad) / u).toInt().coerceIn(0, w - 1) }
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val start = cell(down.position); under = start; val second = currentEvent.buttons.isSecondaryPressed
                        var held = second; var painting: Int? = null; val seen = mutableSetOf(start); val until = down.uptimeMillis + 380L; var clock = down.uptimeMillis
                        if (second) { under = null; actNow(start, true, null) }
                        while (true) {
                            val e = if (held || painting != null) awaitPointerEvent() else withTimeoutOrNull((until - clock).coerceAtLeast(1L)) { awaitPointerEvent() }
                            if (e == null) { held = true; under = null; actNow(start, true, null); continue }
                            clock = e.changes.maxOf { it.uptimeMillis }; e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break
                            val i = cell(e.changes.first().position)
                            if (i != start && painting == null && !held) { val want = (if (landNow) SeaIslands.LAND else SeaIslands.SEA).let { if (nowNow.cells[start] == it) SeaIslands.OPEN else it }; painting = want; under = null; actNow(start, false, want) }
                            // Sliding paints the same thing over every square it passes.
                            if (painting != null && seen.add(i)) actNow(i, false, painting)
                        }
                        under = null; if (painting == null && !held) actNow(start, false, null)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Sea around finished islands", "When an island reaches its number, the squares around it fill with sea.", wash) { prefs.set("wash", it) }
            SwitchRow("Show broken rules", "Pools of four, joined numbers and islands walled in too small turn red.", showClash) { prefs.set("clash", it) }
            if (endless) ChoiceRow("How big?", "Starts a new chart", listOf("5 by 5", "7 by 7", "8 by 9", "9 by 10"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
        }
    }
}

/** Width over height of the whole chart, frame included. */
private fun seaIslandsRatio(w: Int, h: Int) = w / (h * (1 - 2 * SeaIslandsChart.PAD) + 2 * SeaIslandsChart.PAD * w)

// ==================== CHART, SEA AND SAND ====================

private object SeaIslandsChart {
    const val PAD = .045f
    val sparks = listOf(Color(0xFFFFF3C4), Color(0xFFB8F0E6), Color(0xFFFFFFFF), Color(0xFF9EE29A))
    val paper get() = if (Look.dark) Color(0xFF2A3346) else Color(0xFFF4E9D0)
    val paperLow get() = if (Look.dark) Color(0xFF222A3B) else Color(0xFFE8D8B4)
    val paperLine get() = if (Look.dark) Color(0xFF3B4760) else Color(0xFFD2BE94)
    val seaTop get() = if (Look.dark) Color(0xFF1F6F8F) else Color(0xFF3AA6C4)
    val seaLow get() = if (Look.dark) Color(0xFF0F3E5C) else Color(0xFF1F7CA6)
    val foam = Color(0xFFE8FBFF)
    val sand = Color(0xFFF3D69A)
    val sandLow = Color(0xFFD9AE67)
    val grass = Color(0xFF79C26E)
    val grassLow = Color(0xFF4E9A52)
    val pebble = Color(0xFF9C7A4C)
    val number = Color(0xFF4A3220)
    val wrong = Color(0xFFE2385A)
    val frame get() = if (Look.dark) Color(0xFF4A3A2C) else Color(0xFF8C6A48)
    val frameLow get() = if (Look.dark) Color(0xFF2E241B) else Color(0xFF5E4430)
}

private class SeaIslandsView(val s: SeaIslandsState, val clash: Set<Int>, val done: Set<Int>, val under: Int?, val cursor: Int?, val hint: LogicHint?, val fresh: Set<Int>, val pour: () -> Float, val shake: () -> Float, val glow: () -> Float, val rise: () -> Float, val tide: () -> Float, val wave: BoardWave)

/** The driftwood frame and the chart paper under it, drawn once per size. */
private fun DrawScope.seaIslandsDrawFrame(radius: Float) {
    val r = CornerRadius(radius); val t = size.width * SeaIslandsChart.PAD
    for (k in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(0f, t * .2f * k), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(SeaIslandsChart.frame, Color.White, .22f), SeaIslandsChart.frame, SeaIslandsChart.frameLow), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    // Grain along the wood.
    for (k in 0 until 9) { val y = size.height * (k + .5f) / 9f; drawLine(Color.Black.copy(alpha = .07f), Offset(t * .2f, y), Offset(size.width - t * .2f, y + t * .3f * sin(k * 1.7f)), t * .06f) }
    drawRoundRect(Color.White.copy(alpha = .16f), Offset(t * .18f, t * .14f), Size(size.width - t * .36f, t * .3f), CornerRadius(t * .15f))
    // A rope round the chart.
    val inset = t * .5f; drawRoundRect(Color(0xFFE9D2A6).copy(alpha = .9f), Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(radius * .7f), style = Stroke(t * .16f))
    val step = t * .55f; var x = inset + step; while (x < size.width - inset - step) { for (y in listOf(inset, size.height - inset)) drawLine(Color(0xFFA9875A), Offset(x - t * .05f, y - t * .07f), Offset(x + t * .05f, y + t * .07f), t * .04f); x += step }
    drawRoundRect(SeaIslandsChart.paper, Offset(t, t), Size(size.width - 2 * t, size.height - 2 * t), CornerRadius(radius * .35f))
    drawInnerShade(Offset(t, t), Size(size.width - 2 * t, size.height - 2 * t), radius * .35f, t * .35f)
}

/** Water over the squares in [sea], one joined body with foam where it meets land and slow ripples on top. */
private fun DrawScope.seaIslandsDrawSea(w: Int, h: Int, u: Float, o: Offset, sea: (Int) -> Float, land: (Int) -> Boolean, tide: Float) {
    val grad = Brush.verticalGradient(listOf(SeaIslandsChart.seaTop, SeaIslandsChart.seaLow), o.y, o.y + h * u)
    for (i in 0 until w * h) { val a = sea(i); if (a <= 0f) continue
        val x = o.x + (i % w) * u; val y = o.y + (i / w) * u; val g = u * .5f * (1 - a)
        drawRect(grad, Offset(x + g - .5f, y + g - .5f), Size(u - 2 * g + 1f, u - 2 * g + 1f), alpha = a) }
    for (i in 0 until w * h) { val a = sea(i); if (a < .99f) continue
        val x = o.x + (i % w) * u; val y = o.y + (i / w) * u; val col = i % w; val row = i / w
        // Ripples: two soft strokes that drift with the tide.
        for (k in 0..1) { val ph = (tide + (col * .37f + row * .61f + k * .5f)) % 1f; val yy = y + u * (.28f + .44f * k) + sin(ph * 2 * PI.toFloat()) * u * .05f
            val xx = x + u * (.18f + .2f * ((ph + k * .3f) % 1f)); drawLine(Color.White.copy(alpha = .22f + .12f * sin(ph * PI.toFloat())), Offset(xx, yy), Offset(xx + u * .34f, yy - u * .03f), u * .045f, StrokeCap.Round) }
        // Foam along shores.
        val sides = listOf(Triple(row > 0 && land(i - w), Offset(x, y), Offset(x + u, y)), Triple(row < h - 1 && land(i + w), Offset(x, y + u), Offset(x + u, y + u)), Triple(col > 0 && land(i - 1), Offset(x, y), Offset(x, y + u)), Triple(col < w - 1 && land(i + 1), Offset(x + u, y), Offset(x + u, y + u)))
        for ((on, a1, a2) in sides) if (on) { val inward = Offset(x + u / 2, y + u / 2); val m1 = a1 + (inward - a1) * .1f; val m2 = a2 + (inward - a2) * .1f; drawLine(SeaIslandsChart.foam.copy(alpha = .75f), m1, m2, u * .07f, StrokeCap.Round) }
    }
}

/** Sand under the squares in [land], joined to its land neighbours. [green] squares belong to finished islands. */
private fun DrawScope.seaIslandsDrawLand(w: Int, h: Int, u: Float, o: Offset, land: (Int) -> Float, green: (Int) -> Boolean, lift: (Int) -> Float) {
    val g = u * .07f; val r = CornerRadius(u * .22f)
    fun top(i: Int) = Offset(o.x + (i % w) * u, o.y + (i / w) * u - lift(i) * u * .16f)
    for (pass in 0..2) for (i in 0 until w * h) { val a = land(i); if (a <= 0f) continue
        val p = top(i); val k = .55f + .45f * a; val inset = g + u * .5f * (1 - k)
        val col = when (pass) { 0 -> Color.Black.copy(alpha = .16f); 1 -> SeaIslandsChart.sandLow; else -> SeaIslandsChart.sand }
        val dy = when (pass) { 0 -> u * .06f; 1 -> u * .03f; else -> 0f }
        drawRoundRect(col, p + Offset(inset, inset + dy), Size(u - 2 * inset, u - 2 * inset - (if (pass == 2) u * .03f else 0f)), r, alpha = a)
        // Bridges to land on the right and below, so an island reads as one piece.
        if (a >= .99f) { val col2 = i % w; val row = i / w
            if (col2 < w - 1 && land(i + 1) >= .99f) drawRect(col, p + Offset(u - inset - r.x, inset + dy), Size(2 * (inset + r.x), u - 2 * inset - (if (pass == 2) u * .03f else 0f)))
            if (row < h - 1 && land(i + w) >= .99f) drawRect(col, p + Offset(inset, u - inset - r.y + dy), Size(u - 2 * inset, 2 * (inset + r.y))) }
    }
    for (i in 0 until w * h) if (land(i) >= .99f && green(i)) { val p = top(i); val gi = g + u * .1f
        drawRoundRect(Brush.verticalGradient(listOf(SeaIslandsChart.grass, SeaIslandsChart.grassLow), p.y, p.y + u), p + Offset(gi, gi), Size(u - 2 * gi, u - 2 * gi - u * .03f), CornerRadius(u * .18f))
        val col2 = i % w; val row = i / w
        if (col2 < w - 1 && land(i + 1) >= .99f && green(i + 1)) drawRect(SeaIslandsChart.grass, p + Offset(u - gi - u * .18f, gi), Size(2 * (gi + u * .18f), u - 2 * gi - u * .03f))
        if (row < h - 1 && land(i + w) >= .99f && green(i + w)) drawRect(SeaIslandsChart.grassLow, p + Offset(gi, u - gi - u * .18f), Size(u - 2 * gi, 2 * (gi + u * .18f))) }
}

/** A little palm on a finished island's number square. */
private fun DrawScope.seaIslandsDrawPalm(c: Offset, u: Float, alpha: Float) {
    val base = c + Offset(u * .3f, u * .32f); val top = base + Offset(-u * .05f, -u * .3f)
    drawLine(Color(0xFF8A5A33), base, top, u * .05f, StrokeCap.Round, alpha = alpha)
    for (k in 0 until 4) { val ang = (-160f + k * 45f) * PI.toFloat() / 180f; val end = top + Offset(kotlin.math.cos(ang) * u * .16f, kotlin.math.sin(ang) * u * .1f + u * .04f); drawLine(Color(0xFF2F7D3A), top, end, u * .05f, StrokeCap.Round, alpha = alpha) }
}

@Composable
private fun SeaIslandsBoard(v: SeaIslandsView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { seaIslandsDrawFrame(size.width * .04f) } }) { } }
    Canvas(modifier) {
        val w = s.w; val h = s.h; val pad = size.width * SeaIslandsChart.PAD; val u = (size.width - 2 * pad) / w; val o = Offset(pad, pad); val up = v.rise(); val hh = v.hint; val sh = v.shake(); val k = v.pour()
        fun mid(i: Int) = Offset(pad + (i % w + .5f) * u, pad + (i / w + .5f) * u)
        fun shown(i: Int): Float { val far = (i % w + i / w) / (w + h).toFloat(); return (up * 1.6f - far * .6f).coerceIn(0f, 1f) }
        fun grow(i: Int) = if (i in v.fresh) k else 1f
        // Chart lines over the open paper.
        for (x in 1 until w) drawLine(SeaIslandsChart.paperLine, Offset(pad + x * u, pad), Offset(pad + x * u, pad + h * u), u * .02f, alpha = up)
        for (y in 1 until h) drawLine(SeaIslandsChart.paperLine, Offset(pad, pad + y * u), Offset(pad + w * u, pad + y * u), u * .02f, alpha = up)
        val isLand = { i: Int -> s.clues[i] > 0 || s.cells[i] == SeaIslands.LAND }
        clipRect(pad, pad, pad + w * u, pad + h * u) {
            seaIslandsDrawSea(w, h, u, o, { i -> if (s.cells[i] == SeaIslands.SEA) grow(i) * shown(i) else 0f }, isLand, v.tide())
        }
        val greenSet = HashSet<Int>()
        if (v.done.isNotEmpty()) { val seen = HashSet<Int>(); for (c in v.done) { val todo = ArrayDeque(listOf(c)); seen += c; while (todo.isNotEmpty()) { val i = todo.removeFirst(); greenSet += i; val x = i % w; val y = i / w
            for (j in listOfNotNull(if (x > 0) i - 1 else null, if (x < w - 1) i + 1 else null, if (y > 0) i - w else null, if (y < h - 1) i + w else null)) if (j !in seen && isLand(j)) { seen += j; todo += j } } } }
        seaIslandsDrawLand(w, h, u, o, { i -> if (isLand(i)) (if (s.clues[i] > 0) 1f else grow(i)) * shown(i) else 0f }, { it in greenSet }, { v.wave.lift(it) })
        for (i in s.cells.indices) {
            val a = shown(i); if (a <= 0f) continue
            val c = mid(i) - Offset(0f, v.wave.lift(i) * u * .16f); val jiggle = if (i in v.clash && sh > 0f) sin(sh * 24f) * sh * u * .05f else 0f
            if (s.clues[i] > 0) translate(jiggle, 0f) {
                val g = i in greenSet; if (g && i in v.done) seaIslandsDrawPalm(c, u, a)
                drawCircle(if (g) Color(0xFFEAF7DF) else Color(0xFFFFF6E0), u * .3f, c, alpha = a * .9f)
                drawCircle(if (g) SeaIslandsChart.grassLow else SeaIslandsChart.sandLow, u * .3f, c, style = Stroke(u * .035f), alpha = a)
                with(ink) { word("${s.clues[i]}", c + Offset(0f, u * .01f), u * .36f, if (g) Color(0xFF235A2A) else SeaIslandsChart.number, FontWeight.Black, a) }
            } else if (s.cells[i] == SeaIslands.LAND && i !in greenSet) drawCircle(SeaIslandsChart.pebble, u * .08f * grow(i), c, alpha = a)
            if (i in v.clash) drawRoundRect(SeaIslandsChart.wrong, mid(i) - Offset(u * .45f - jiggle, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .2f), style = Stroke(u * .06f), alpha = a)
        }
        if (hh != null) { val g = v.glow()
            for (i in hh.because) drawCircle(Color.White, u * .42f, mid(i), style = Stroke(u * .05f), alpha = .35f + .3f * g)
            for (i in hh.at) { val col = if (hh.wrong) SeaIslandsChart.wrong else if (hh.put == SeaIslands.SEA) Color(0xFF1B8FD0) else Color(0xFFE0A030)
                drawRoundRect(col, mid(i) - Offset(u * .47f, u * .47f), Size(u * .94f, u * .94f), CornerRadius(u * .2f), style = Stroke(u * .08f), alpha = .45f + .55f * g)
                drawRoundRect(col, mid(i) - Offset(u * .44f, u * .44f), Size(u * .88f, u * .88f), CornerRadius(u * .18f), alpha = .2f * g) }
        }
        v.under?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .18f), alpha = .35f) }
        v.cursor?.let { drawRoundRect(Color.White, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .09f)); drawRoundRect(SeaIslandsChart.number, mid(it) - Offset(u * .48f, u * .48f), Size(u * .96f, u * .96f), CornerRadius(u * .2f), style = Stroke(u * .03f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A solved 5 by 5 chart: islands of 3, 4, 1, 2 and 1. */
private val SeaIslandsSampleClues = listOf(0, 0, 0, 0, 0, 3, 0, 4, 0, 0, 0, 0, 0, 0, 1, 0, 0, 2, 0, 0, 1, 0, 0, 0, 0)
private val SeaIslandsSampleSea = listOf(0, 1, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 1, 1, 0, 1, 1, 0, 0, 1, 0, 1, 1, 1, 1)

/** A small chart of [w] by [h]. [cell] gives 0 open, 1 sea, 2 land for each square; [green] squares are finished islands. */
private fun DrawScope.seaIslandsMini(ink: PuzzleInk, w: Int, h: Int, clues: List<Int>, cell: (Int) -> Int, u: Float, o: Offset, tide: Float, green: Set<Int> = emptySet(), bad: Set<Int> = emptySet(), seaK: (Int) -> Float = { 1f }, extra: DrawScope.(mid: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val full = w * u / (1 - 2 * SeaIslandsChart.PAD); val pad = full * SeaIslandsChart.PAD; val hgt = h * u + 2 * pad
    val old = drawContext.size; drawContext.size = Size(full, hgt); seaIslandsDrawFrame(full * .04f); drawContext.size = old
    fun mid(i: Int) = Offset(pad + (i % w + .5f) * u, pad + (i / w + .5f) * u)
    for (x in 1 until w) drawLine(SeaIslandsChart.paperLine, Offset(pad + x * u, pad), Offset(pad + x * u, pad + h * u), u * .02f)
    for (y in 1 until h) drawLine(SeaIslandsChart.paperLine, Offset(pad, pad + y * u), Offset(pad + w * u, pad + y * u), u * .02f)
    val isLand = { i: Int -> clues[i] > 0 || cell(i) == 2 }
    seaIslandsDrawSea(w, h, u, Offset(pad, pad), { if (cell(it) == 1) seaK(it) else 0f }, isLand, tide)
    seaIslandsDrawLand(w, h, u, Offset(pad, pad), { if (isLand(it)) 1f else 0f }, { it in green }, { 0f })
    for (i in clues.indices) { val c = mid(i)
        if (clues[i] > 0) { val g = i in green; if (g) seaIslandsDrawPalm(c, u, 1f); drawCircle(if (g) Color(0xFFEAF7DF) else Color(0xFFFFF6E0), u * .3f, c, alpha = .9f); drawCircle(if (g) SeaIslandsChart.grassLow else SeaIslandsChart.sandLow, u * .3f, c, style = Stroke(u * .035f))
            with(ink) { word("${clues[i]}", c, u * .36f, if (g) Color(0xFF235A2A) else SeaIslandsChart.number, FontWeight.Black) } }
        else if (cell(i) == 2 && i !in green) drawCircle(SeaIslandsChart.pebble, u * .08f, c)
        if (i in bad) drawRoundRect(SeaIslandsChart.wrong, c - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .2f), style = Stroke(u * .06f)) }
    extra(::mid)
}
private fun DrawScope.seaIslandsBox(w: Int, h: Int): Pair<Float, Offset> { val u = minOf(size.width * .62f / w, size.height * .58f / h) * (1 - 2 * SeaIslandsChart.PAD); val full = w * u / (1 - 2 * SeaIslandsChart.PAD); val hgt = h * u + full * 2 * SeaIslandsChart.PAD; return u to Offset((size.width - full) / 2, size.height * .06f + (size.height * .64f - hgt) / 2) }
private fun DrawScope.seaIslandsCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .065f), Size(size.width * .68f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .056f, Look.Ink, FontWeight.Black) } }
private val SeaIslandsAllLand = SeaIslandsSampleSea.indices.filter { SeaIslandsSampleSea[it] == 0 }.toSet()

internal val SeaIslandsCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width, size.height) * .80f / 5f * (1 - 2 * SeaIslandsChart.PAD); val full = 5 * u / (1 - 2 * SeaIslandsChart.PAD)
    seaIslandsMini(PuzzleInk(m), 5, 5, SeaIslandsSampleClues, { if (SeaIslandsSampleSea[it] == 1) 1 else 2 }, u, Offset((size.width - full) / 2, (size.height - full) / 2), .2f, green = SeaIslandsAllLand)
}

internal val SeaIslandsGuide = listOf(
    GuidePage("Numbers are islands", "Each number is an island of exactly that many squares, with one number on it.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = seaIslandsBox(5, 5); val grown = listOf(7, 2, 3, 4).take((smooth(t, .4f, 2.4f) * 4).toInt().coerceAtMost(4)).toSet()
        seaIslandsMini(ink, 5, 5, SeaIslandsSampleClues, { if (it in grown) 2 else 0 }, u, o, t / 4f, green = if (grown.size == 4) setOf(7, 2, 3, 4) else emptySet()) { mid -> if (grown.size < 4) drawCircle(Color(0xFFFFC94A), u * .46f, mid(7), style = Stroke(u * .06f)) }
        seaIslandsCaption(ink, if (grown.size == 4) "an island of 4" else "4 squares of land")
    },
    GuidePage("One joined sea", "Every other square is sea, and all the sea must flow together as one body.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = seaIslandsBox(5, 5); val order = listOf(1, 6, 11, 16, 21, 22, 23, 24, 19, 15, 12, 13, 8, 9); val k = smooth(t, .3f, 2.8f) * order.size
        seaIslandsMini(ink, 5, 5, SeaIslandsSampleClues, { if (SeaIslandsSampleSea[it] == 0) 2 else if (order.indexOf(it) < k) 1 else 0 }, u, o, t / 4f, green = SeaIslandsAllLand, seaK = { (k - order.indexOf(it)).coerceIn(0f, 1f) })
        seaIslandsCaption(ink, if (k >= order.size) "all one sea" else "the sea flows on")
    },
    GuidePage("No pools of four", "Sea may never fill a 2 by 2 block. Islands must touch only at corners.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = seaIslandsBox(5, 5); val wrong = t in 1f..2.4f
        seaIslandsMini(ink, 5, 5, SeaIslandsSampleClues, { if (wrong && it == 18) 1 else if (SeaIslandsSampleSea[it] == 1) 1 else 2 }, u, o, t / 3.6f, green = if (wrong) SeaIslandsAllLand - setOf(17, 18) else SeaIslandsAllLand, bad = if (wrong) setOf(18, 19, 23, 24) else emptySet())
        seaIslandsCaption(ink, if (wrong) "a pool: not allowed" else "no 2 by 2 sea")
    },
    GuidePage("Tap, hold or slide", "Tap to pour sea. Hold, or switch to Land, to mark land. Slide to do many.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = seaIslandsBox(5, 5); val tapped = t > .9f; val slid = smooth(t, 1.3f, 2f); val held = t > 2.7f
        seaIslandsMini(ink, 5, 5, SeaIslandsSampleClues, { if (tapped && it == 1) 1 else if (slid > 0f && it in listOf(6, 11, 16).take((slid * 3).toInt() + 1)) 1 else if (held && it == 0) 2 else 0 }, u, o, t / 3.6f) { mid ->
            val a = when { t < 1.2f -> mid(1); t < 2.2f -> mid(6) + (mid(16) - mid(6)) * slid; else -> mid(0) }; drawFinger(a + Offset(u * .12f, u * .25f), u * 1.1f, 1f, pressed = t in .7f..1.1f || t in 1.3f..2.1f || t in 2.3f..2.8f)
        }
        seaIslandsCaption(ink, if (held) "hold: mark land" else if (slid > 0f) "slide: pour more" else "tap: pour sea")
    }
)
