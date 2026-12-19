package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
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
import com.topgames.core.currentEpochDay
import com.topgames.core.games.MathCagesState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.MathCages
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Math Cages: a Latin square in glazed tiles. Each cage of tiles must make its number with its sign.

@Composable
internal fun MathCagesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<MathCagesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.cage.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) MathCages.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("size", 2) + 4)
            else if (state.dailyModeActive) MathCages.new(level, currentEpochDay().toInt() * 31 + 41, size = 6) else MathCages.new(level, levelSeed(level, 41))
        }) { MathCagesCageTable(game, state, store, prefs, endless, it) }
    }
}

@Composable
private fun MathCagesCageTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: MathCagesState) {
    val session = state.gameSessionKey
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ink = rememberPuzzleInk()
    var now by remember(session) { mutableStateOf(first) }; val n = now.n
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }

    val showWrong = prefs.on("mistakes", true); val tidy = prefs.on("tidy", true); val sameOn = prefs.on("same", true)
    var picked by remember(session) { mutableStateOf<Int?>(null) }
    var held by remember(session) { mutableStateOf<Int?>(null) }
    var pencil by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }
    var popped by remember(session) { mutableStateOf(-1) }; val pop = remember(session) { Animatable(1f) }
    var shaken by remember(session) { mutableStateOf(-1) }; val shake = remember(session) { Animatable(0f) }
    var bloomCages by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val bloom = remember(session) { Animatable(1f) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var waving by remember(session) { mutableStateOf<Job?>(null) }
    val ahead = remember(session) { PuzzleAhead<MathCagesState>(scope) }; var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    fun centre(i: Int) = Offset((i % n + .5f) / n * boardPx.width, (i / n + .5f) / n * boardPx.height)

    LaunchedEffect(session) { deal.animateTo(1f, tween(760, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(620)); glow.animateTo(.35f, tween(620)) } else glow.snapTo(0f) }

    fun size() = prefs.number("size", 2) + 4
    fun prepareNext() { if (endless) { val z = size(); ahead.prepare(z) { MathCages.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    suspend fun next(done: Int, points: Int) {
        val z = size(); val fresh = ahead.take(z) { MathCages.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        picked = null; held = null; hint = null; pencil = false; bloomCages = emptySet(); deal.snapTo(0f); now = fresh.copy(done = done, points = points); finished = false; store.playClip("paper_swipe_brush.wav", gain = .6f); prepareNext()
        deal.animateTo(1f, tween(760, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; held = null; val from = picked ?: n * n / 2
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); waving?.cancel(); bloomCages = now.ops.indices.toSet(); launch { bloom.snapTo(0f); bloom.animateTo(1f, tween(1400)) }
            launch { wave.run(from, n, step = .5f / n) }
            for (k in 0..4) { store.playClip("glass_clink_chime.wav", listOf(0, 4, 7, 12, 16)[k], .6f); repeat(3) { sparks.burst(centre(Random.nextInt(n * n)), MathCagesCageSparks.random(), boardPx.width / n, 6, .8f) }; delay(120) }
            picked = null; delay(350)
            if (endless) { cheer = listOf("Solved!", "Neat work!", "Well done!", "Lovely sums!").random(); val points = now.points + MathCages.score(now); store.updateVaultBestScore(game, points); delay(1300); cheer = null; next(now.done + 1, points) }
            else { kept = false; store.recordVaultWin(game, MathCages.score(now), "Level ${now.level} done!", MathCages.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (MathCages.won(now)) { delay(800); finish() } }

    /** Looks at what the last move did: a cage that now makes its number glows and chimes, a full board ends the puzzle. */
    fun after(before: MathCagesState, at: Int) {
        if (MathCages.won(now)) { finish(); return }
        val made = now.ops.indices.filter { MathCages.cageDone(now, it) == 1 && MathCages.cageDone(before, it) != 1 }
        if (made.isNotEmpty()) {
            bloomCages = made.toSet()
            waving?.cancel(); waving = scope.launch { launch { bloom.snapTo(0f); bloom.animateTo(1f, tween(900)) }; launch { wave.run(at, n, made.flatMap { MathCages.members(now, it) }.toSet(), .07f) }; store.playClip("glass_clink_chime.wav", (now.ops.indices.count { MathCages.cageDone(now, it) == 1 } * 2) % 14 - 2, .5f) }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (MathCages.full(now) && !showWrong) store.showToast("Something is not right yet. Tap Hint to see where.")
    }
    fun write(i: Int, v: Int, asNote: Boolean) {
        if (finished) return
        val before = now
        if (asNote) { if (MathCages.value(now.cells[i]) != 0) return; now = MathCages.note(now, i, v); store.playClip("paper_pencil_tap.wav", 3, .45f); return }
        now = MathCages.put(now, i, v, tidy); hint = null
        if (MathCages.value(now.cells[i]) == 0) { store.playClip("eraser_swish.wav", gain = .6f); return }
        popped = i; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }
        val clash = i in MathCages.clashes(now)
        if (showWrong && MathCages.wrong(now, i) || clash) { store.playClip("sugar_no.wav", gain = .6f); shaken = i; scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } }
        else { store.playClip("go_stone_slate.wav", 2, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        if (held == v && MathCages.left(now, v) <= 0) held = null
        after(before, i)
    }
    fun touchCell(i: Int) {
        if (finished) return
        val h = held; picked = i
        if (h == null) { store.playClip("wood_piece_lift.wav", gain = .35f); return }
        write(i, h, pencil)
    }
    fun touchNumber(v: Int, asNote: Boolean = pencil) {
        if (finished) return
        val i = picked
        if (held != null) { held = if (held == v) null else v; store.playTap(); return }
        if (i == null) { held = v; store.playTap() } else write(i, v, asNote)
    }
    fun wipe() { val i = picked ?: return; if (finished || now.cells[i] == 0) return; now = MathCages.wipe(now, i); hint = null; store.playClip("eraser_swish.wav", gain = .6f) }
    fun back(redo: Boolean) { if (finished) return; val before = now; now = if (redo) MathCages.redo(now) else MathCages.undo(now); hint = null; store.playClip("paper_swipe_brush.wav", gain = .5f); if (redo) after(before, picked ?: 0) }
    fun askHint() { if (finished) return; val h = MathCages.hint(now) ?: return; held = null; hint = h; picked = h.at.singleOrNull() ?: picked; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() {
        val h = hint ?: return; hint = null; val before = now; now = MathCages.follow(now, h, tidy); val at = h.at.first()
        if (h.put != 0) { picked = at; popped = at; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }; store.playClip("go_stone_slate.wav", 2, .55f) } else store.playClip("eraser_swish.wav", gain = .6f)
        after(before, at)
    }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    val shownNumber = held ?: picked?.let { MathCages.value(now.cells[it]) } ?: 0
    val wrong = remember(now, showWrong) { if (showWrong) now.cells.indices.filter { MathCages.wrong(now, it) }.toSet() else emptySet() }
    val clashes = remember(now.cells) { MathCages.clashes(now) }
    val tap by rememberUpdatedState(::touchCell)

    PuzzleRoom({ k, e ->
        val d = digitOf(k); val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            d != null && d in 1..n -> { touchNumber(d, pencil != e.isShiftPressed); true }
            d == 0 || k == Key.Backspace || k == Key.Delete -> { wipe(); true }
            go != null -> { val p = picked ?: (n * n / 2); picked = if (picked == null) p else (p / n + go.second).mod(n) * n + (p % n + go.first).mod(n); held = null; true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { if (now.log.canRedo) back(true); true }
            k == Key.Z && cmd -> { if (now.log.canUndo) back(false); true }
            k == Key.N -> { pencil = !pencil; true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || held != null) -> { hint = null; held = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { 1f }, side = if (low) 306.dp else 320.dp,
            top = { m, _ ->
                val filled = MathCages.filled(now); val free = now.cells.size - filled; val cagesDone = now.ops.indices.count { MathCages.cageDone(now, it) == 1 }
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's puzzle" else if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f) "Level ${now.level}" else "Level ${now.level}  ·  ${MathCages.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "Solved!" else if (free == 0) "Check the red squares" else "$cagesDone of ${now.ops.size} cages done", filled.toFloat() / now.cells.size, { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else if ((hint?.put ?: 0) != 0) "Write it" else "Got it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        NumberPad(Modifier.fillMaxWidth(), n, if (!wide) n else if (low) (if (n > 6) 5 else n) else if (n == 4) 4 else 3, if (low) 46.dp else if (wide) 60.dp else 58.dp, { MathCages.left(now, it) }, held, pencil, !finished, { "$it" },
                            { held = if (held == it) null else it; picked = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playTap() }, { touchNumber(it) }) { v, at, px, a -> with(ink) { word("$v", at, px, MathCagesTiles.pen, FontWeight.Bold, a) } }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ back(false) }) else null, if (now.log.canRedo && !finished) ({ back(true) }) else null, buildList {
                            add(PuzzleTool(EraserIcon, "Erase", ready = !finished && picked?.let { now.cells[it] != 0 } == true) { wipe() })
                            add(PuzzleTool(Icons.Rounded.Edit, "Notes", active = pencil, ready = !finished) { pencil = !pencil; store.playTap() })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                            if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            MathCagesCageBoard(MathCagesCageView(now, picked, if (sameOn || held != null) shownNumber else 0, hint, wrong, clashes, showWrong, { deal.value }, { wave.lift(it) }, { if (it == popped) pop.value else 1f }, { if (it == shaken) shake.value else 0f }, { glow.value }, bloomCages, { bloom.value }),
                Modifier.fillMaxSize().semantics { contentDescription = mathCagesCageWords(now, picked) }.pointerInput(session) {
                    boardPx = Size(size.width.toFloat(), size.height.toFloat())
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume()
                        fun at(p: Offset) = (p.y / size.height * n).toInt().coerceIn(0, n - 1) * n + (p.x / size.width * n).toInt().coerceIn(0, n - 1)
                        var last = at(down.position); val holding = held != null; tap(last)
                        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; val i = at(c.position); if (i != last && !holding) { last = i; tap(i) }; c.consume() }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize())
            Cheer(cheer)
        } }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show mistakes", "A wrong number turns red", showWrong) { prefs.set("mistakes", it) }
            SwitchRow("Tidy my notes", "Writing a number clears it from notes in its row and column", tidy) { prefs.set("tidy", it) }
            SwitchRow("Light up the same", "See every place a number already is", sameOn) { prefs.set("same", it) }
            if (endless) ChoiceRow("How big?", "Starts a new board", (4..9).map { "$it by $it" }, prefs.number("size", 2)) { prefs.set("size", it); options = false; restart() }
            LookButton("Write all notes for me", Modifier.fillMaxWidth().padding(top = 6.dp), quiet = true, height = 48.dp) { if (!finished) { now = MathCages.allNotes(now); options = false; store.playClip("paper_swipe_brush.wav", gain = .6f) } }
        }
    }
}

private fun mathCagesCageWords(s: MathCagesState, picked: Int?): String {
    val free = s.cells.count { MathCages.value(it) == 0 }
    val here = picked?.let { i -> val v = MathCages.value(s.cells[i]); " Row ${i / s.n + 1}, column ${i % s.n + 1}: ${if (v == 0) "free" else "$v"}, in the ${MathCages.label(s, s.cage[i]).replace("−", " minus").replace("×", " times").replace("÷", " divided").replace("+", " plus")} cage." } ?: ""
    return "Math Cages board, $free squares free.$here"
}

// ==================== THE TILES ====================

private val MathCagesCageSparks = listOf(Color(0xFF8FD3FF), Color(0xFFFFE08A), Color(0xFFB7F0C8), Color(0xFFFFB8C8))

/** The mathCagesGlazes and inks of the tile board by day and by night. */
private object MathCagesTiles {
    private val day = listOf(Color(0xFFFFE0D1), Color(0xFFD3EEDF), Color(0xFFD5E5FA), Color(0xFFE9DDF7), Color(0xFFFFEFC4), Color(0xFFF8D9E4))
    private val night = listOf(Color(0xFF5E3752), Color(0xFF235449), Color(0xFF2A4676), Color(0xFF4D3C7A), Color(0xFF3A5936), Color(0xFF65403A))
    fun glaze(k: Int) = (if (Look.dark) night else day)[k % 6]
    val grout get() = if (Look.dark) Color(0xFF181427) else Color(0xFFE7DDD2)
    val border get() = if (Look.dark) Color(0xFFEDE3FF) else Color(0xFF33264D)
    val pen get() = if (Look.dark) Color(0xFFF7F0E2) else Color(0xFF283A8C)
    val note get() = if (Look.dark) Color(0xFFB9C9FF) else Color(0xFF4C5CA8)
    val tag get() = if (Look.dark) Color(0xFF15111F).copy(alpha = .40f) else Color.White.copy(alpha = .80f)
    val tagInk get() = if (Look.dark) Color(0xFFF2E9FF) else Color(0xFF33264D)
    val good get() = if (Look.dark) Color(0xFF2F7A55) else Color(0xFFC9EFD5)
    val goodInk get() = if (Look.dark) Color(0xFFE6FFF0) else Color(0xFF186B3C)
    val picked get() = if (Look.dark) Color(0xFF9B7BE3) else Color(0xFFFFD36A)
    val lane get() = if (Look.dark) Color.White.copy(alpha = .07f) else Color.White.copy(alpha = .42f)
    val same get() = if (Look.dark) Color(0xFF5E8FD0) else Color(0xFF9CC4F2)
}

/** MathCagesTiles of one cage share a glaze; neighbouring cages always differ. */
private fun mathCagesGlazes(s: MathCagesState): IntArray {
    val n = s.n; val out = IntArray(s.ops.size) { -1 }
    for (k in s.ops.indices) {
        val used = HashSet<Int>()
        for (i in s.cage.indices) if (s.cage[i] == k) for (j in listOf(i - 1, i + 1, i - n, i + n)) if (j in s.cage.indices && (j == i - n || j == i + n || j / n == i / n) && s.cage[j] != k && out[s.cage[j]] >= 0) used += out[s.cage[j]]
        out[k] = (0 until 6).firstOrNull { (it + k) % 6 !in used }?.let { (it + k) % 6 } ?: (k % 6)
    }
    return out
}

/** Writes short words from their left edge, kept once measured. */
private class MathCagesTagInk(private val measurer: TextMeasurer) {
    private val kept = HashMap<Pair<String, Int>, TextLayoutResult>()
    fun size(text: String, px: Float, density: Float, fontScale: Float) = kept.getOrPut(text to (px * 2).toInt()) { measurer.measure(text, TextStyle(fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1) }
    fun DrawScope.left(text: String, at: Offset, px: Float, color: Color) { val m = size(text, px, density, fontScale); drawText(m, color, at) }
}

/** The slate frame and the glazed tiles; drawn once for each board. */
private fun DrawScope.mathCagesDrawTileBed(s: MathCagesState, glaze: IntArray, frame: Boolean = true) {
    val n = s.n; val u = size.width / n; val dark = Look.dark; val r = CornerRadius(size.width * .022f)
    if (frame) mathCagesDrawSlate(size.width * .045f, size.width * .028f)
    drawRoundRect(MathCagesTiles.grout, Offset.Zero, size, r)
    val g = u * .035f
    clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, r)) }) {
        for (i in s.cage.indices) {
            val o = Offset(i % n * u + g, i / n * u + g); val t = Size(u - 2 * g, u - 2 * g); val col = MathCagesTiles.glaze(glaze[s.cage[i]]); val q = CornerRadius(u * .10f)
            drawRoundRect(lerp(col, Color.Black, if (dark) .30f else .10f), o + Offset(0f, u * .02f), t, q)
            drawRoundRect(Brush.linearGradient(listOf(lerp(col, Color.White, if (dark) .10f else .55f), col, lerp(col, Color.Black, if (dark) .10f else .04f)), o, o + Offset(t.width, t.height)), o, Size(t.width, t.height - u * .02f), q)
            drawRoundRect(Color.White.copy(alpha = if (dark) .07f else .55f), o + Offset(u * .06f, u * .05f), Size(t.width * .55f, u * .07f), CornerRadius(u * .04f))
        }
    }
    drawInnerShade(Offset.Zero, size, r.x, u * .12f)
}

/** A bevelled frame of blue-grey slate around the board. */
private fun DrawScope.mathCagesDrawSlate(radius: Float, thick: Float, area: Size = size, topLeft: Offset = Offset.Zero) {
    val dark = Look.dark; val hi = if (dark) Color(0xFF66718D) else Color(0xFFD3DCE6); val mid = if (dark) Color(0xFF434D69) else Color(0xFF9CAABD); val lo = if (dark) Color(0xFF262C42) else Color(0xFF66778D)
    val o = topLeft - Offset(thick, thick); val a = Size(area.width + 2 * thick, area.height + 2 * thick); val r = CornerRadius(radius)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), o + Offset(thick * .05f * i, thick * .18f * i), a, r)
    drawRoundRect(lo, o + Offset(0f, thick * .14f), a, r)
    drawRoundRect(Brush.linearGradient(listOf(hi, mid, lerp(mid, lo, .4f)), o, o + Offset(a.width, a.height)), o, a, r)
    // Fine speckles, as in real stone.
    val rng = Random(11); repeat(70) { val p = o + Offset(rng.nextFloat() * a.width, rng.nextFloat() * a.height); if (p.x - topLeft.x in -thick * .2f..area.width + thick * .2f && p.y - topLeft.y in -thick * .2f..area.height + thick * .2f) return@repeat; drawCircle((if (rng.nextBoolean()) Color.White else Color.Black).copy(alpha = .10f), thick * (.04f + rng.nextFloat() * .06f), p) }
    drawRoundRect(Color.White.copy(alpha = if (dark) .18f else .55f), o + Offset(thick * .06f, thick * .06f), Size(a.width - thick * .12f, a.height - thick * .12f), r, style = Stroke(thick * .08f))
    drawRoundRect(lo.copy(alpha = .8f), topLeft - Offset(thick * .14f, thick * .14f), Size(area.width + thick * .28f, area.height + thick * .28f), CornerRadius(radius * .6f))
}

/** Thick ink lines where two cages meet, and round the edge. */
private fun mathCagesCageLines(s: MathCagesState, u: Float): Path {
    val n = s.n; val p = Path()
    for (i in s.cage.indices) {
        val x = i % n; val y = i / n
        if (x < n - 1 && s.cage[i] != s.cage[i + 1]) { p.moveTo((x + 1) * u, y * u); p.lineTo((x + 1) * u, (y + 1) * u) }
        if (y < n - 1 && s.cage[i] != s.cage[i + n]) { p.moveTo(x * u, (y + 1) * u); p.lineTo((x + 1) * u, (y + 1) * u) }
    }
    return p
}

/** Everything a board needs to draw itself right now. The functions are read while drawing. */
private class MathCagesCageView(
    val s: MathCagesState, val picked: Int?, val shown: Int, val hint: LogicHint?, val wrong: Set<Int>, val clashes: Set<Int>, val checkSums: Boolean,
    val deal: () -> Float, val lift: (Int) -> Float, val pop: (Int) -> Float, val shake: (Int) -> Float, val glow: () -> Float, val bloomCages: Set<Int>, val bloom: () -> Float
)

@Composable
private fun MathCagesCageBoard(v: MathCagesCageView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val tags = rememberTextMeasurer(0).let { remember(it) { MathCagesTagInk(it) } }; val dark = Look.dark
    val glaze = remember(s.cage, s.ops) { mathCagesGlazes(s) }
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { mathCagesDrawTileBed(s, glaze) } }) { } }
    val ring by animateOffsetAsState(v.picked?.let { Offset((it % s.n).toFloat(), (it / s.n).toFloat()) } ?: Offset(s.n / 2f, s.n / 2f), spring(dampingRatio = .74f, stiffness = 900f)); val ringOn by animateFloatAsState(if (v.picked != null) 1f else 0f, tween(140))
    val heads = remember(s.cage, s.ops) { s.ops.indices.map { MathCages.head(s, it) } }
    Canvas(modifier) {
        val n = s.n; val u = size.width / n; val h = v.hint
        fun at(i: Int) = Offset(i % n * u, i / n * u)
        fun soft(i: Int, c: Color, a: Float = 1f) = drawRoundRect(c, at(i) + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .12f), alpha = a)
        if (h != null) { for (i in h.because) soft(i, Paper.proof, .85f); for (i in h.at) soft(i, if (h.wrong) Paper.wrongFill else Paper.answer, v.glow()) }
        else v.picked?.let { p -> for (j in 0 until n) { soft(p / n * n + j, MathCagesTiles.lane); soft(j * n + p % n, MathCagesTiles.lane) } }
        val b = v.bloom(); if (b < 1f) for (k in v.bloomCages) for (i in s.cage.indices) if (s.cage[i] == k) soft(i, Color.White, (1f - b) * (if (dark) .35f else .65f))
        for (i in v.wrong + v.clashes) if (i != v.picked) soft(i, Paper.wrongFill, .9f)
        if (v.shown != 0 && h == null) for (i in s.cells.indices) if (MathCages.value(s.cells[i]) == v.shown && i != v.picked) drawRoundRect(MathCagesTiles.same, at(i) + Offset(u * .09f, u * .09f), Size(u * .82f, u * .82f), CornerRadius(u * .14f), style = Stroke(u * .06f))
        val on = ringOn; if (on > .01f && h == null) {
            val o = ring * u; val r = CornerRadius(u * .14f)
            drawRoundRect(Color.Black.copy(alpha = .20f * on), o + Offset(u * .04f, u * .08f), Size(u * .92f, u * .92f), r)
            drawRoundRect(if (v.picked in v.wrong || v.picked in v.clashes) Paper.wrongFill else MathCagesTiles.picked, o + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), r, alpha = on); drawRoundRect(Color.White.copy(alpha = .8f * on), o + Offset(u * .07f, u * .07f), Size(u * .86f, u * .86f), r, style = Stroke(u * .03f))
        }
        // Cage walls, then the labels in their corners.
        drawPath(mathCagesCageLines(s, u), MathCagesTiles.border, style = Stroke(u * .055f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawRoundRect(MathCagesTiles.border, Offset.Zero, size, CornerRadius(size.width * .022f), style = Stroke(u * .055f))
        val come = v.deal()
        for ((k, i) in heads.withIndex()) {
            val text = MathCages.label(s, k); val done = MathCages.cageDone(s, k); val px = maxOf(u * (if (text.length >= 5) .19f else .23f), 9.5.dp.toPx()).coerceAtMost(u * (if (text.length >= 5) .25f else .30f))
            val m = tags.size(text, px, density, fontScale); val o = at(i) + Offset(u * .10f, u * .08f); val pad = u * .045f; val w = m.size.width + pad * 2 + (if (done == 1) px * .95f else 0f)
            val k2 = (come * 1.9f - (i / n + i % n) * .056f).coerceIn(0f, 1f); if (k2 < .02f) continue
            val bad = done == -1 && v.checkSums
            drawRoundRect(if (done == 1) MathCagesTiles.good else if (bad) Paper.wrongFill else MathCagesTiles.tag, o - Offset(pad * .6f, pad * .4f), Size(w, m.size.height + pad * .8f), CornerRadius(m.size.height * .45f), alpha = k2)
            with(tags) { left(text, o + Offset(pad * .4f, 0f), px, if (done == 1) MathCagesTiles.goodInk else if (bad) Paper.wrong else MathCagesTiles.tagInk) }
            if (done == 1) drawTick(o + Offset(pad * .4f + m.size.width + px * .5f, m.size.height * .52f), px * .26f, MathCagesTiles.goodInk)
        }
        for (i in s.cells.indices) {
            val c = at(i) + Offset(u / 2, u * .56f); val value = MathCages.value(s.cells[i]); val notes = MathCages.notes(s.cells[i])
            val k = ((come * 1.9f - (i / n + i % n) * .056f)).coerceIn(0f, 1f).let { it * (2 - it) }; if (k < .02f) continue
            val lift = v.lift(i); val sway = v.shake(i).let { if (it > 0f) sin(it * 22f) * it * u * .10f else 0f }; val p = c + Offset(sway, -lift * u * .10f + (1 - k) * u * .25f)
            if (value != 0) {
                val bad = i in v.wrong || i in v.clashes
                val colour = if (bad) Paper.wrong else if (lift > 0f) lerp(MathCagesTiles.pen, if (dark) Color(0xFFFFD98A) else Color(0xFFE0588A), lift) else MathCagesTiles.pen
                with(ink) { word("$value", p, u * .54f * v.pop(i) * (1f + lift * .12f), colour, FontWeight.Bold, k) }
            } else if (notes != 0) {
                val cols = if (n <= 4) 2 else 3; val rows = (n + cols - 1) / cols; val top = u * .34f; val cw = u * .84f / cols; val ch = (u * .62f) / rows
                for (d in 1..n) if (notes and (1 shl (d - 1)) != 0) {
                    val o = at(i) + Offset(u * .08f + ((d - 1) % cols + .5f) * cw, top + ((d - 1) / cols + .5f) * ch); val same = d == v.shown && h == null; val gone = h?.strike?.get(i)?.let { it and (1 shl (d - 1)) != 0 } == true
                    if (same) drawCircle(MathCagesTiles.same, minOf(cw, ch) * .46f, o, alpha = .7f); if (gone) drawCircle(Paper.wrongFill, minOf(cw, ch) * .46f, o)
                    with(ink) { word("$d", o, maxOf(minOf(cw, ch) * .86f, 8.dp.toPx()), if (gone) Paper.wrong else MathCagesTiles.note, if (same || gone) FontWeight.Black else FontWeight.SemiBold, k) }
                }
            } else if (h != null && h.put != 0 && i in h.at) with(ink) { word("${h.put}", c, u * .54f, MathCagesTiles.pen, FontWeight.Bold, v.glow() * .55f) }
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small board of [cols] by [rows] tiles for the cover and the guide; [cage] and [labels] as in a real one. */
private fun DrawScope.mathCagesMiniTiles(cols: Int, rows: Int, cage: List<Int>, glaze: List<Int>, u: Float, o: Offset, inside: DrawScope.(at: (Int) -> Offset) -> Unit) = translate(o.x, o.y) {
    val w = cols * u; val h = rows * u; val r = CornerRadius(u * .14f); val t = u * .16f
    mathCagesDrawSlate(u * .30f, t, Size(w, h)); drawRoundRect(MathCagesTiles.grout, Offset.Zero, Size(w, h), r)
    for (i in cage.indices) {
        val p = Offset(i % cols * u + u * .035f, i / cols * u + u * .035f); val col = MathCagesTiles.glaze(glaze[cage[i]]); val s = Size(u * .93f, u * .93f)
        drawRoundRect(lerp(col, Color.Black, if (Look.dark) .3f else .1f), p + Offset(0f, u * .02f), s, CornerRadius(u * .1f)); drawRoundRect(Brush.linearGradient(listOf(lerp(col, Color.White, if (Look.dark) .1f else .55f), col), p, p + Offset(s.width, s.height)), p, Size(s.width, s.height - u * .02f), CornerRadius(u * .1f))
    }
    val lines = Path(); for (i in cage.indices) { val x = i % cols; val y = i / cols; if (x < cols - 1 && cage[i] != cage[i + 1]) { lines.moveTo((x + 1) * u, y * u); lines.lineTo((x + 1) * u, (y + 1) * u) }; if (y < rows - 1 && cage[i] != cage[i + cols]) { lines.moveTo(x * u, (y + 1) * u); lines.lineTo((x + 1) * u, (y + 1) * u) } }
    drawPath(lines, MathCagesTiles.border, style = Stroke(u * .06f, cap = StrokeCap.Round)); drawRoundRect(MathCagesTiles.border, Offset.Zero, Size(w, h), r, style = Stroke(u * .06f))
    inside { i -> Offset((i % cols + .5f) * u, (i / cols + .5f) * u) }
}
private fun DrawScope.mathCagesMiniTag(ink: PuzzleInk, text: String, cell: Offset, u: Float, good: Boolean = false) {
    val w = u * (.20f + .14f * text.length); val c = cell + Offset(-u * .44f + w / 2, -u * .29f); drawRoundRect(if (good) MathCagesTiles.good else MathCagesTiles.tag, c - Offset(w / 2, u * .15f), Size(w, u * .30f), CornerRadius(u * .15f))
    with(ink) { word(text, c, u * .27f, if (good) MathCagesTiles.goodInk else MathCagesTiles.tagInk, FontWeight.Black) }
}

private val MathCagesCoverCage = listOf(0, 0, 1, 2, 3, 1, 2, 3, 3); private val CoverGlaze = listOf(0, 2, 1, 4)
internal val MathCagesCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width * .80f / 3f, size.height * .78f / 3f); val ink = PuzzleInk(m); val o = Offset((size.width - 3 * u) / 2, (size.height - 3 * u) / 2)
    mathCagesMiniTiles(3, 3, MathCagesCoverCage, CoverGlaze, u, o) { at ->
        listOf(1, 3, 2, 3, 2, 1, 2, 1, 3).forEachIndexed { i, v -> with(ink) { word("$v", at(i) + Offset(u * .04f, u * .13f), u * .46f, MathCagesTiles.pen, FontWeight.Bold) } }
        mathCagesMiniTag(ink, "4+", at(0), u, true); mathCagesMiniTag(ink, "2÷", at(2), u); mathCagesMiniTag(ink, "1−", at(3), u); mathCagesMiniTag(ink, "6+", at(4), u)
    }
}

private val MathCagesGuideCage = listOf(0, 0, 1, 1, 2, 3, 3, 4, 2, 5, 6, 4, 7, 5, 6, 6); private val GuideGlaze = listOf(0, 2, 1, 3, 4, 5, 0, 2)
private val MathCagesGuideAnswer = listOf(1, 3, 4, 2, 4, 2, 1, 3, 2, 4, 3, 1, 3, 1, 2, 4)
private val MathCagesGuideLabels = listOf("4+", "8×", "2÷", "1−", "3÷", "5+", "9+", "3")
private fun DrawScope.mathCagesGuidePlace(): Pair<Float, Offset> { val u = minOf(size.width * .74f / 4f, size.height * .66f / 4f); return u to Offset((size.width - 4 * u) / 2, size.height * .06f) }

internal val MathCagesGuide = listOf(
    GuidePage("Each number once", "Every row and every column holds 1 to 4 once. Bigger boards go up to 9.", 4.4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = mathCagesGuidePlace(); val turn = (t / 2.2f).toInt(); val k = smooth(t % 2.2f, .1f, .5f) * (1f - smooth(t % 2.2f, 1.8f, 2.2f))
        mathCagesMiniTiles(4, 4, MathCagesGuideCage, GuideGlaze, u, o) { at ->
            val lit = if (turn == 0) (0..3).map { 4 + it } else (0..3).map { it * 4 + 2 }
            for (i in lit) drawRoundRect(MathCagesTiles.picked, at(i) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .12f), alpha = k * .8f)
            MathCagesGuideAnswer.forEachIndexed { i, v -> val hop = if (i in lit) sin(smooth(t % 2.2f, .2f + lit.indexOf(i) * .1f, .6f + lit.indexOf(i) * .1f) * PI.toFloat()) else 0f; with(ink) { word("$v", at(i) + Offset(0f, u * .06f - hop * u * .18f), u * .5f, MathCagesTiles.pen, FontWeight.Bold) } }
        }
        with(ink) { val c = Offset(size.width / 2, size.height * .86f); drawRoundRect(Look.Cream, c - Offset(size.width * .17f, size.height * .07f), Size(size.width * .34f, size.height * .14f), CornerRadius(size.height * .07f)); word(if (turn == 0) "Row" else "Column", c, size.height * .075f, Look.Ink, FontWeight.Black) }
    },
    GuidePage("Hit each cage's target", "The numbers in a cage make its target with its sign: add, take away, times or divide.", 5.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = mathCagesGuidePlace(); val step = (t / 1.4f).toInt().coerceAtMost(3); val k = smooth(t % 1.4f, .15f, .55f)
        val order = listOf(0, 1, 6, 3)
        mathCagesMiniTiles(4, 4, MathCagesGuideCage, GuideGlaze, u, o) { at ->
            val cells = MathCagesGuideCage.indices.filter { MathCagesGuideCage[it] == order[step] }
            for (i in cells) drawRoundRect(Color.White, at(i) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .12f), alpha = (if (Look.dark) .25f else .55f) * k)
            for (i in MathCagesGuideAnswer.indices) { val j = order.indexOf(MathCagesGuideCage[i]); val a = if (j == step) k else if (j in 0 until step) 1f else 0f; if (a > 0f) with(ink) { word("${MathCagesGuideAnswer[i]}", at(i) + Offset(u * .04f, u * .13f), u * .46f * (.7f + .3f * a), MathCagesTiles.pen, FontWeight.Bold, a) } }
            for ((j, kk) in order.withIndex()) mathCagesMiniTag(ink, MathCagesGuideLabels[kk], at(MathCagesGuideCage.indexOf(kk)), u, j < step || j == step && k > .9f)
        }
        val words = listOf("1 + 3 = 4", "4 × 2 = 8", "3 + 2 + 4 = 9", "2 − 1 = 1")[step]
        with(ink) { val c = Offset(size.width / 2, size.height * .86f); drawRoundRect(Look.Cream, c - Offset(size.width * .24f, size.height * .07f), Size(size.width * .48f, size.height * .14f), CornerRadius(size.height * .07f)); word(words, c, size.height * .07f, Look.Ink, FontWeight.Black) }
    },
    GuidePage("Tap, then choose", "Tap a square, then a number. Switch on Notes to keep small ideas in a square.", 4f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = mathCagesGuidePlace(); val put = t > 2.1f; val target = 6
        mathCagesMiniTiles(4, 4, MathCagesGuideCage, GuideGlaze, u, o) { at ->
            if (t > .9f) drawRoundRect(MathCagesTiles.picked, at(target) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .12f))
            for (i in MathCagesGuideAnswer.indices) if (i != target && i % 3 == 0) with(ink) { word("${MathCagesGuideAnswer[i]}", at(i) + Offset(0f, u * .12f), u * .46f, MathCagesTiles.pen, FontWeight.Bold) }
            if (put) with(ink) { word("1", at(target) + Offset(0f, u * .12f), u * .46f * (1f + .4f * sin(smooth(t, 2.1f, 2.5f) * PI.toFloat())), MathCagesTiles.pen, FontWeight.Bold) }
            else if (t > 1.2f) with(ink) { for ((j, d) in listOf(1, 3).withIndex()) word("$d", at(target) + Offset((j - .5f) * u * .3f, u * .2f), u * .2f, MathCagesTiles.note, FontWeight.SemiBold, smooth(t, 1.2f, 1.5f)) }
            for (kk in MathCagesGuideLabels.indices) mathCagesMiniTag(ink, MathCagesGuideLabels[kk], at(MathCagesGuideCage.indexOf(kk)), u)
        }
        val s = size.width * .14f; val y = size.height * .86f; for (k in 0..3) { val c = Offset(size.width / 2 + (k - 1.5f) * s * 1.2f, y); val on = if (k == 0 && t in 1.9f..2.5f) 1f else 0f; drawRoundRect(Color.Black.copy(alpha = .16f), c - Offset(s / 2, s / 2 - s * .07f), Size(s, s), CornerRadius(s * .26f)); drawRoundRect(lerp(Look.Cream, Look.Honey, on), c - Offset(s / 2, s / 2), Size(s, s), CornerRadius(s * .26f)); with(ink) { word("${k + 1}", c, s * .56f, MathCagesTiles.pen) } }
        val cell = o + Offset((target % 4 + .5f) * u, (target / 4 + .5f) * u); val key = Offset(size.width / 2 - 1.5f * s * 1.2f, y); val from = Offset(size.width * .9f, size.height * .7f)
        val c = if (t < .9f) from + (cell - from) * smooth(t, .2f, .8f) else cell + (key - cell) * smooth(t, 1.2f, 1.9f)
        drawFinger(c + Offset(s * .15f, s * .25f), s, 1f - smooth(t, 2.6f, 3.1f), pressed = t in .8f..1.1f || t in 1.9f..2.3f)
    },
    GuidePage("A hint shows why", "Stuck? A hint lights the next step and says why it is right. Endless brings board after board.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = mathCagesGuidePlace(); val a = smooth(t, .3f, .8f); val b = smooth(t, 1.1f, 1.5f)
        mathCagesMiniTiles(4, 4, MathCagesGuideCage, GuideGlaze, u, o) { at ->
            drawRoundRect(Paper.proof, at(9) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .12f), alpha = a)
            drawRoundRect(Paper.answer, at(13) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .12f), alpha = b * (.7f + .3f * sin(t * 5f)))
            for (i in MathCagesGuideAnswer.indices) if (i != 13 && (i < 8 || i % 2 == 1)) with(ink) { word("${MathCagesGuideAnswer[i]}", at(i) + Offset(0f, u * .12f), u * .46f, MathCagesTiles.pen, FontWeight.Bold) }
            with(ink) { word("1", at(13) + Offset(0f, u * .12f), u * .46f, MathCagesTiles.pen, FontWeight.Bold, smooth(t, 1.7f, 2f)) }
            for (kk in MathCagesGuideLabels.indices) mathCagesMiniTag(ink, MathCagesGuideLabels[kk], at(MathCagesGuideCage.indexOf(kk)), u, kk == 5 && t > 2f)
        }
        val c = Offset(size.width / 2, size.height * .86f); val r = size.height * .085f; drawCircle(Look.Cream, r, c); val on = .6f + .4f * kotlin.math.abs(sin(t * 2.6f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = on * .8f), Color.Transparent), c, r * 2f), r * 2f, c)
        drawCircle(Color(0xFFF2A41F), r * .42f, c - Offset(0f, r * .14f)); drawRoundRect(Color(0xFFB87A1C), c + Offset(-r * .20f, r * .28f), Size(r * .40f, r * .26f), CornerRadius(r * .08f))
    }
)
