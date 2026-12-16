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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.SumCross
import com.topgames.core.games.SumCrossState
import com.topgames.core.games.bitsOf
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Sum Cross: a crossword of sums on green leather. Each run of ivory squares makes the sum in its clue, with no number twice.

@Composable
internal fun SumCrossGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SumCrossState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.w * it.h && it.answer.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) SumCross.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("size", 2) + 5)
            else if (state.dailyModeActive) SumCross.new(level, currentEpochDay().toInt() * 31 + 43, size = 8) else SumCross.new(level, levelSeed(level, 43))
        }) { SumCrossSumTable(game, state, store, prefs, endless, it) }
    }
}

@Composable
private fun SumCrossSumTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: SumCrossState) {
    val session = state.gameSessionKey
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ink = rememberPuzzleInk()
    var now by remember(session) { mutableStateOf(first) }; val w = now.w; val h = now.h
    val runs = remember(now.answer) { SumCross.runs(now) }; val runsOf = remember(runs) { SumCross.runsOf(now.cells.size, runs) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }

    val showWrong = prefs.on("mistakes", true); val tidy = prefs.on("tidy", true)
    var picked by remember(session) { mutableStateOf<Int?>(null) }
    var held by remember(session) { mutableStateOf<Int?>(null) }
    var pencil by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }
    var popped by remember(session) { mutableStateOf(-1) }; val pop = remember(session) { Animatable(1f) }
    var shaken by remember(session) { mutableStateOf(-1) }; val shake = remember(session) { Animatable(0f) }
    var bloomRuns by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val bloom = remember(session) { Animatable(1f) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var waving by remember(session) { mutableStateOf<Job?>(null) }
    val ahead = remember(session) { PuzzleAhead<SumCrossState>(scope) }; var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    fun centre(i: Int) = Offset((i % w + .5f) / w * boardPx.width, (i / w + .5f) / h * boardPx.height)

    LaunchedEffect(session) { deal.animateTo(1f, tween(760, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(620)); glow.animateTo(.35f, tween(620)) } else glow.snapTo(0f) }

    fun size() = prefs.number("size", 2) + 5
    fun prepareNext() { if (endless) { val z = size(); ahead.prepare(z) { SumCross.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    suspend fun next(done: Int, points: Int) {
        val z = size(); val fresh = ahead.take(z) { SumCross.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        picked = null; held = null; hint = null; pencil = false; bloomRuns = emptySet(); deal.snapTo(0f); now = fresh.copy(done = done, points = points); finished = false; store.playClip("paper_swipe_brush.wav", gain = .6f); prepareNext()
        deal.animateTo(1f, tween(760, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; held = null; val from = picked ?: now.cells.size / 2
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); waving?.cancel(); bloomRuns = runs.indices.toSet(); launch { bloom.snapTo(0f); bloom.animateTo(1f, tween(1400)) }
            launch { wave.run(from, w, step = .5f / w) }
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .75f); repeat(3) { val i = now.cells.indices.filter { now.open(it) }.random(); sparks.burst(centre(i), SumCrossSumSparks.random(), boardPx.width / w, 6, .8f) }; delay(120) }
            picked = null; delay(350)
            if (endless) { cheer = listOf("Solved!", "All add up!", "Well done!", "Sharp sums!").random(); val points = now.points + SumCross.score(now); store.updateVaultBestScore(game, points); delay(1300); cheer = null; next(now.done + 1, points) }
            else { kept = false; store.recordVaultWin(game, SumCross.score(now), "Level ${now.level} done!", SumCross.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (SumCross.won(now)) { delay(800); finish() } }

    fun after(before: SumCrossState, at: Int) {
        if (SumCross.won(now)) { finish(); return }
        val made = runs.indices.filter { SumCross.runDone(now, runs[it]) == 1 && SumCross.runDone(before, runs[it]) != 1 }
        if (made.isNotEmpty()) {
            bloomRuns = made.toSet()
            waving?.cancel(); waving = scope.launch { launch { bloom.snapTo(0f); bloom.animateTo(1f, tween(900)) }; launch { wave.run(at, w, made.flatMap { runs[it].cells.toList() }.toSet(), .07f) }; store.playClip("marimba_win_note.wav", (runs.indices.count { SumCross.runDone(now, runs[it]) == 1 }) % 12, .6f) }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (SumCross.full(now) && !showWrong) store.showToast("Something is not right yet. Tap Hint to see where.")
    }
    fun write(i: Int, v: Int, asNote: Boolean) {
        if (finished || !now.open(i)) return
        val before = now
        if (asNote) { if (SumCross.value(now.cells[i]) != 0) return; now = SumCross.note(now, i, v); store.playClip("paper_pencil_tap.wav", 3, .45f); return }
        now = SumCross.put(now, i, v, tidy, runs); hint = null
        if (SumCross.value(now.cells[i]) == 0) { store.playClip("eraser_swish.wav", gain = .6f); return }
        popped = i; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }
        if (showWrong && SumCross.wrong(now, i) || i in SumCross.clashes(now, runs)) { store.playClip("sugar_no.wav", gain = .6f); shaken = i; scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } }
        else { store.playClip("paper_pencil_tap.wav", gain = .85f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        after(before, i)
    }
    /** A clue square picks the first free square of its run. */
    fun target(i: Int): Int? = if (now.open(i)) i else runs.filter { it.clue == i }.sortedBy { if (it.across) 0 else 1 }.firstNotNullOfOrNull { r -> r.cells.firstOrNull { SumCross.value(now.cells[it]) == 0 } ?: r.cells.first() }
    fun touchCell(at: Int) {
        if (finished) return
        val i = target(at) ?: return; val hd = held; picked = i
        if (hd == null) { store.playClip("wood_piece_lift.wav", gain = .35f); return }
        write(i, hd, pencil)
    }
    fun touchNumber(v: Int, asNote: Boolean = pencil) {
        if (finished) return
        val i = picked
        if (held != null) { held = if (held == v) null else v; store.playTap(); return }
        if (i == null) { held = v; store.playTap() } else write(i, v, asNote)
    }
    fun wipe() { val i = picked ?: return; if (finished || now.cells[i] == 0) return; now = SumCross.wipe(now, i); hint = null; store.playClip("eraser_swish.wav", gain = .6f) }
    fun back(redo: Boolean) { if (finished) return; val before = now; now = if (redo) SumCross.redo(now) else SumCross.undo(now); hint = null; store.playClip("paper_swipe_brush.wav", gain = .5f); if (redo) after(before, picked ?: 0) }
    fun askHint() { if (finished) return; val hn = SumCross.hint(now) ?: return; held = null; hint = hn; picked = hn.at.singleOrNull() ?: picked; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() {
        val hn = hint ?: return; hint = null; val before = now; now = SumCross.follow(now, hn, tidy); val at = hn.at.first()
        if (hn.put != 0) { picked = at; popped = at; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }; store.playClip("paper_pencil_tap.wav", gain = .85f) } else store.playClip("eraser_swish.wav", gain = .6f)
        after(before, at)
    }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }
    fun step(from: Int, dx: Int, dy: Int): Int { var x = from % w; var y = from / w; repeat(w * h) { x = (x + dx).mod(w); y = (y + dy).mod(h); if (dx != 0 && x == 0 || dy != 0 && y == 0) { y = if (dx != 0) (y + dx).mod(h) else y; x = if (dy != 0) (x + dy).mod(w) else x }; if (now.open(y * w + x)) return y * w + x }; return from }

    val wrong = remember(now, showWrong) { if (showWrong) now.cells.indices.filter { SumCross.wrong(now, it) }.toSet() else emptySet() }
    val clashes = remember(now.cells, runs) { SumCross.clashes(now, runs) }
    val tap by rememberUpdatedState(::touchCell)
    val mine = picked?.let { p -> runsOf[p].filter { it >= 0 }.toSet() } ?: emptySet()

    PuzzleRoom({ k, e ->
        val d = digitOf(k); val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            d != null && d in 1..9 -> { touchNumber(d, pencil != e.isShiftPressed); true }
            d == 0 || k == Key.Backspace || k == Key.Delete -> { wipe(); true }
            go != null -> { val p = picked ?: now.cells.indices.first { now.open(it) }; picked = if (picked == null) p else step(p, go.first, go.second); held = null; true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { if (now.log.canRedo) back(true); true }
            k == Key.Z && cmd -> { if (now.log.canUndo) back(false); true }
            k == Key.N -> { pencil = !pencil; true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || held != null) -> { hint = null; held = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { w / h.toFloat() }, side = if (low) 306.dp else 320.dp,
            top = { m, _ ->
                val filled = SumCross.filled(now); val total = SumCross.toFill(now); val done = runs.count { SumCross.runDone(now, it) == 1 }
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's puzzle" else "Level ${now.level}  ·  ${SumCross.Grades[now.grade]}") + "  ·  ${w - 1} by ${h - 1}",
                    if (finished) "Solved!" else if (filled == total) "Check the red squares" else "$done of ${runs.size} sums made", filled.toFloat() / total, { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else if ((hint?.put ?: 0) != 0) "Write it" else "Got it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (prefs.on("ways", true)) SumCrossWays(now, runs, mine.toList().sortedBy { if (runs[it].across) 0 else 1 }, if (low) 52.dp else 62.dp)
                        NumberPad(Modifier.fillMaxWidth(), 9, if (!wide) 9 else if (low) 9 else 3, if (low) 42.dp else if (wide) 56.dp else 54.dp, { 1 }, held, pencil, !finished, { "$it" },
                            { held = if (held == it) null else it; picked = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playTap() }, { touchNumber(it) }, counts = false) { v, at, px, a -> with(ink) { word("$v", at, px, if (Look.dark) Color(0xFFC4F2D6) else SumCrossLeather.pen, FontWeight.Bold, a) } }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ back(false) }) else null, if (now.log.canRedo && !finished) ({ back(true) }) else null, buildList {
                            add(PuzzleTool(EraserIcon, "Erase", ready = !finished && picked?.let { now.cells[it] != 0 } == true) { wipe() })
                            add(PuzzleTool(Icons.Rounded.Edit, "Notes", active = pencil, ready = !finished) { pencil = !pencil; store.playTap() })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                            if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(w / h.toFloat()), contentAlignment = Alignment.Center) {
            SumCrossSumBoard(SumCrossSumView(now, runs, picked, mine, hint, wrong, clashes, showWrong, { deal.value }, { wave.lift(it) }, { if (it == popped) pop.value else 1f }, { if (it == shaken) shake.value else 0f }, { glow.value }, bloomRuns, { bloom.value }),
                Modifier.fillMaxSize().semantics { contentDescription = sumCrossSumWords(now, runs, picked) }.pointerInput(session, w, h) {
                    boardPx = Size(size.width.toFloat(), size.height.toFloat())
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume()
                        fun at(p: Offset) = (p.y / size.height * h).toInt().coerceIn(0, h - 1) * w + (p.x / size.width * w).toInt().coerceIn(0, w - 1)
                        var last = at(down.position); val holding = held != null; tap(last)
                        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; val i = at(c.position); if (i != last && !holding && now.open(i)) { last = i; tap(i) }; c.consume() }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize())
            Cheer(cheer)
        } }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show mistakes", "A wrong number turns red", showWrong) { prefs.set("mistakes", it) }
            SwitchRow("Tidy my notes", "Writing a number clears it from notes in its runs", tidy) { prefs.set("tidy", it) }
            SwitchRow("Show the ways", "Lists the sets of numbers that can make each sum", prefs.on("ways", true)) { prefs.set("ways", it) }
            if (endless) ChoiceRow("How big?", "Starts a new board", (4..9).map { "$it by $it" }, prefs.number("size", 2)) { prefs.set("size", it); options = false; restart() }
            LookButton("Write all notes for me", Modifier.fillMaxWidth().padding(top = 6.dp), quiet = true, height = 48.dp) { if (!finished) { now = SumCross.allNotes(now); options = false; store.playClip("paper_swipe_brush.wav", gain = .6f) } }
        }
    }
}

private fun sumCrossSumWords(s: SumCrossState, runs: List<SumCross.Run>, picked: Int?): String {
    val free = s.cells.indices.count { s.open(it) && SumCross.value(s.cells[it]) == 0 }
    val here = picked?.let { i -> val v = SumCross.value(s.cells[i]); " Row ${i / s.w}, column ${i % s.w}: ${if (v == 0) "free" else "$v"}." + runs.filter { i in it.cells }.joinToString("") { " ${if (it.across) "Across" else "Down"} ${it.sum} in ${it.cells.size}." } } ?: ""
    return "Sum Cross board, $free squares free.$here"
}

/** The sets of numbers that can make the sums of the chosen square's runs. Sets that no longer fit are faded and struck through. */
@Composable
private fun SumCrossWays(s: SumCrossState, runs: List<SumCross.Run>, mine: List<Int>, high: Dp) = Surface(Modifier.fillMaxWidth().height(high), shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
    if (mine.isEmpty()) Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) { Text("Tap a square to see the ways its sums can be made.", fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft, fontWeight = FontWeight.SemiBold, maxLines = 2) }
    else Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        for (k in mine) {
            val r = runs[k]; val placed = r.cells.map { SumCross.value(s.cells[it]) }.filter { it != 0 }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${if (r.across) "→" else "↓"} ${r.sum} in ${r.cells.size}", fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, modifier = Modifier.width(66.dp))
                for (c in SumCross.combos(r.cells.size, r.sum)) {
                    val digits = bitsOf(c).map { it + 1 }; val fits = placed.all { it in digits }
                    Surface(shape = RoundedCornerShape(8.dp), color = if (fits) SumCrossLeather.chip else Look.CreamDeep.copy(alpha = .5f)) {
                        Text(digits.joinToString(" "), Modifier.padding(horizontal = 7.dp, vertical = 1.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (fits) SumCrossLeather.chipInk else Look.InkSoft.copy(alpha = .6f), maxLines = 1, softWrap = false, textDecoration = if (fits) null else TextDecoration.LineThrough)
                    }
                }
            }
        }
    }
}

// ==================== THE LEATHER BOARD ====================

private val SumCrossSumSparks = listOf(Color(0xFFFFD97A), Color(0xFFFFF2C2), Color(0xFF9EE6B8), Color(0xFFF5C46B))

private object SumCrossLeather {
    val hide get() = if (Look.dark) Color(0xFF1B3A30) else Color(0xFF2C5A47)
    val hideLow get() = if (Look.dark) Color(0xFF10261F) else Color(0xFF1D4234)
    val tile get() = if (Look.dark) Color(0xFF24493C) else Color(0xFF356B55)
    val gold = Color(0xFFE2BC6A)
    val goldDeep = Color(0xFF9A7333)
    val clue get() = if (Look.dark) Color(0xFFF1E4C6) else Color(0xFFFBF1D8)
    val paper get() = if (Look.dark) Color(0xFFEADFC6) else Color(0xFFFFF9EA)
    val paperLow get() = if (Look.dark) Color(0xFFCDBF9F) else Color(0xFFEDE1C6)
    val pen = Color(0xFF14523D)
    val note = Color(0xFF3F7A63)
    val lane get() = if (Look.dark) Color(0xFFF6E2A6) else Color(0xFFFFF0BF)
    val picked = Color(0xFFFFD56E)
    val chip get() = if (Look.dark) Color(0xFF2F6B55) else Color(0xFFD7EEDD)
    val chipInk get() = if (Look.dark) Color(0xFFF1FFF6) else Color(0xFF14523D)
}

/** A brass rim, green leather, tooled clue squares and ivory squares to write on. Drawn once for each board. */
private fun DrawScope.sumCrossDrawLeatherBed(s: SumCrossState) {
    val w = s.w; val h = s.h; val u = size.width / w; val r = CornerRadius(u * .22f); val t = u * .16f
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(-t + t * .1f * i, -t + t * .3f * i), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF6DB95), SumCrossLeather.gold, SumCrossLeather.goldDeep, Color(0xFFD8AE5C)), Offset(-t, -t), Offset(size.width + t, size.height + t)), Offset(-t, -t), Size(size.width + 2 * t, size.height + 2 * t), CornerRadius(r.x + t))
    drawRoundRect(Color.White.copy(alpha = .45f), Offset(-t * .8f, -t * .8f), Size(size.width + 1.6f * t, size.height + 1.6f * t), CornerRadius(r.x + t * .8f), style = Stroke(t * .12f))
    drawRoundRect(Brush.linearGradient(listOf(SumCrossLeather.hide, SumCrossLeather.hideLow), Offset.Zero, Offset(size.width * .3f, size.height)), Offset.Zero, size, r)
    val g = u * .045f
    for (i in s.answer.indices) {
        val o = Offset(i % w * u + g, i / w * u + g); val q = Size(u - 2 * g, u - 2 * g); val c = CornerRadius(u * .10f)
        if (s.open(i)) {
            drawRoundRect(Color.Black.copy(alpha = .30f), o + Offset(0f, u * .03f), q, c)
            drawRoundRect(Brush.linearGradient(listOf(SumCrossLeather.paper, SumCrossLeather.paper, SumCrossLeather.paperLow), o, o + Offset(q.width, q.height)), o, q, c)
        } else {
            val has = s.down[i] != 0 || s.across[i] != 0
            drawRoundRect(SumCrossLeather.hideLow.copy(alpha = .9f), o + Offset(0f, u * .025f), q, c)
            drawRoundRect(Brush.linearGradient(listOf(lerp(SumCrossLeather.tile, Color.White, .08f), SumCrossLeather.tile), o, o + Offset(q.width, q.height)), o, q, c)
            // Gold tooling: a fine frame, and the diagonal on clue squares.
            val inset = u * .07f
            drawRoundRect(SumCrossLeather.gold.copy(alpha = if (has) .55f else .22f), o + Offset(inset, inset), Size(q.width - 2 * inset, q.height - 2 * inset), CornerRadius(u * .06f), style = Stroke(u * .018f))
            if (has) drawLine(SumCrossLeather.gold.copy(alpha = .85f), o + Offset(inset, inset), o + Offset(q.width - inset, q.height - inset), u * .022f, StrokeCap.Round)
            else drawCircle(SumCrossLeather.gold.copy(alpha = .30f), u * .05f, o + Offset(q.width / 2, q.height / 2))
        }
    }
    drawInnerShade(Offset.Zero, size, r.x, u * .14f)
}

private class SumCrossSumView(
    val s: SumCrossState, val runs: List<SumCross.Run>, val picked: Int?, val mine: Set<Int>, val hint: LogicHint?, val wrong: Set<Int>, val clashes: Set<Int>, val checkSums: Boolean,
    val deal: () -> Float, val lift: (Int) -> Float, val pop: (Int) -> Float, val shake: (Int) -> Float, val glow: () -> Float, val bloomRuns: Set<Int>, val bloom: () -> Float
)

@Composable
private fun SumCrossSumBoard(v: SumCrossSumView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { sumCrossDrawLeatherBed(s) } }) { } }
    val ring by animateOffsetAsState(v.picked?.let { Offset((it % s.w).toFloat(), (it / s.w).toFloat()) } ?: Offset(s.w / 2f, s.h / 2f), spring(dampingRatio = .74f, stiffness = 900f)); val ringOn by animateFloatAsState(if (v.picked != null) 1f else 0f, tween(140))
    Canvas(modifier) {
        val w = s.w; val u = size.width / w; val h = v.hint; val g = u * .045f
        fun at(i: Int) = Offset(i % w * u, i / w * u)
        fun card(i: Int, c: Color, a: Float = 1f) = drawRoundRect(c, at(i) + Offset(g, g), Size(u - 2 * g, u - 2 * g), CornerRadius(u * .10f), alpha = a)
        if (h != null) { for (i in h.because) if (s.open(i)) card(i, Paper.proof, .9f); for (i in h.at) card(i, if (h.wrong) Paper.wrongFill else Paper.answer, v.glow()) }
        else for (k in v.mine) for (i in v.runs[k].cells) card(i, SumCrossLeather.lane)
        val b = v.bloom(); if (b < 1f) for (k in v.bloomRuns) for (i in v.runs[k].cells) card(i, Color(0xFFBFF0CF), (1f - b))
        for (i in v.wrong + v.clashes) if (i != v.picked) card(i, Paper.wrongFill, .95f)
        val on = ringOn; if (on > .01f && h == null) {
            val o = ring * u + Offset(g, g); val q = Size(u - 2 * g, u - 2 * g); val r = CornerRadius(u * .10f)
            drawRoundRect(if (v.picked in v.wrong || v.picked in v.clashes) Paper.wrongFill else SumCrossLeather.picked, o, q, r, alpha = on); drawRoundRect(Color.White.copy(alpha = .85f * on), o + Offset(u * .03f, u * .03f), Size(q.width - u * .06f, q.height - u * .06f), r, style = Stroke(u * .03f))
        }
        val come = v.deal()
        // The sums in the clue squares: gold when they belong to the chosen square, green with a tick when made.
        for ((k, r) in v.runs.withIndex()) {
            val c = at(r.clue); val done = SumCross.runDone(s, r); val lit = k in v.mine && h == null; val bad = done == -1 && v.checkSums
            val p = if (r.across) c + Offset(u * .69f, u * .33f) else c + Offset(u * .32f, u * .69f); val px = u * (if (r.sum >= 10) .29f else .32f)
            if (lit) drawCircle(SumCrossLeather.gold.copy(alpha = .35f), u * .21f, p)
            if (done == 1) drawCircle(Color(0xFF6FD39A).copy(alpha = .30f), u * .20f, p)
            with(ink) { word("${r.sum}", p, px, if (bad) Color(0xFFFF9AAA) else if (done == 1) Color(0xFFB8F5CB) else if (lit) Color(0xFFFFE29A) else SumCrossLeather.clue, FontWeight.Black, come.coerceIn(0f, 1f)) }
        }
        for (i in s.cells.indices) {
            if (!s.open(i)) continue
            val c = at(i) + Offset(u / 2, u / 2); val value = SumCross.value(s.cells[i]); val notes = SumCross.notes(s.cells[i])
            val k = ((come * 1.9f - (i / w + i % w) * .05f)).coerceIn(0f, 1f).let { it * (2 - it) }; if (k < .02f) continue
            val lift = v.lift(i); val sway = v.shake(i).let { if (it > 0f) sin(it * 22f) * it * u * .10f else 0f }; val p = c + Offset(sway, -lift * u * .22f + (1 - k) * u * .25f)
            if (value != 0) {
                val bad = i in v.wrong || i in v.clashes
                with(ink) { word("$value", p, u * .58f * v.pop(i) * (1f + lift * .18f), if (bad) Paper.wrong else if (lift > 0f) lerp(SumCrossLeather.pen, Color(0xFFB8860B), lift) else SumCrossLeather.pen, FontWeight.Bold, k) }
            } else if (notes != 0) for (d in 1..9) if (notes and (1 shl (d - 1)) != 0) {
                val o = at(i) + Offset(((d - 1) % 3 + .5f) * u * .28f + u * .08f, ((d - 1) / 3 + .5f) * u * .28f + u * .08f); val gone = h?.strike?.get(i)?.let { it and (1 shl (d - 1)) != 0 } == true
                if (gone) drawCircle(Paper.wrongFill, u * .14f, o)
                with(ink) { word("$d", o, maxOf(u * .25f, 8.dp.toPx()), if (gone) Paper.wrong else SumCrossLeather.note, if (gone) FontWeight.Black else FontWeight.SemiBold, k) }
            } else if (h != null && h.put != 0 && i in h.at) with(ink) { word("${h.put}", c, u * .58f, SumCrossLeather.pen, FontWeight.Bold, v.glow() * .55f) }
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small board for the cover and the guide. [a] holds the numbers (0 for clue squares); sums are worked out from it. */
private fun DrawScope.sumCrossMiniLeather(w: Int, a: List<Int>, u: Float, o: Offset, ink: PuzzleInk, shown: (Int) -> Float, lit: Set<Int> = emptySet(), inside: DrawScope.(at: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val h = a.size / w; val runs = SumCross.runs(w, h, a); val down = IntArray(a.size); val across = IntArray(a.size); for (r in runs) if (r.across) across[r.clue] = r.sum else down[r.clue] = r.sum
    val s = SumCrossState(1, 0, w, h, false, a, down.toList(), across.toList())
    val area = Size(w * u, h * u)
    sumCrossWithSize(area) { sumCrossDrawLeatherBed(s) }
    for ((k, r) in runs.withIndex()) { val c = Offset(r.clue % w * u, r.clue / w * u); val p = if (r.across) c + Offset(u * .69f, u * .33f) else c + Offset(u * .32f, u * .69f); if (k in lit) drawCircle(SumCrossLeather.gold.copy(alpha = .4f), u * .21f, p); with(ink) { word("${r.sum}", p, u * .3f, if (k in lit) Color(0xFFFFE29A) else SumCrossLeather.clue, FontWeight.Black) } }
    for (i in a.indices) if (a[i] != 0) { val f = shown(i); if (f > 0f) with(ink) { word("${a[i]}", Offset((i % w + .5f) * u, (i / w + .5f) * u), u * .58f * (.6f + .4f * f), SumCrossLeather.pen, FontWeight.Bold, f.coerceIn(0f, 1f)) } }
    inside { i -> Offset((i % w + .5f) * u, (i / w + .5f) * u) }
}
/** Lets a drawing that fills `size` be drawn into a smaller area. */
private inline fun DrawScope.sumCrossWithSize(area: Size, draw: DrawScope.() -> Unit) { val old = drawContext.size; drawContext.size = area; draw(); drawContext.size = old }

private val SumCrossCoverCells = listOf(0, 0, 0, 0, 9, 7, 0, 2, 1)
internal val SumCrossCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width * .80f / 3f, size.height * .78f / 3f); val ink = PuzzleInk(m)
    sumCrossMiniLeather(3, SumCrossCoverCells, u, Offset((size.width - 3 * u) / 2, (size.height - 3 * u) / 2), ink, { 1f })
}

// 0 = clue square. Across 16 (9 7), 11 (8 1 2), 8 (3 5); down 17 (9 8), 11 (7 1 3), 7 (2 5).
private val SumCrossGuideCells = listOf(0, 0, 0, 0, 0, 9, 7, 0, 0, 8, 1, 2, 0, 0, 3, 5)
private fun DrawScope.sumCrossGuideAt(cols: Int, rows: Int): Pair<Float, Offset> { val u = minOf(size.width * .72f / cols, size.height * .64f / rows); return u to Offset((size.width - cols * u) / 2, size.height * .07f) }

internal val SumCrossGuide = listOf(
    GuidePage("Runs make their sum", "Each run of squares adds up to the number at its start: across on the right, down below.", 4.2f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sumCrossGuideAt(4, 4); val runs = SumCross.runs(4, 4, SumCrossGuideCells); val order = listOf(3, 0, 4); val turn = (t / 1.4f).toInt().coerceAtMost(2); val pick = order[turn]
        val cells = runs[pick].cells.toSet(); val before = order.take(turn).flatMap { runs[it].cells.toList() }.toSet(); val k = smooth(t % 1.4f, .1f, .6f)
        sumCrossMiniLeather(4, SumCrossGuideCells, u, o, ink, { i -> if (i in before) 1f else if (i in cells) k else 0f }, setOf(pick))
        val r = runs[pick]; val words = r.cells.joinToString(" + ") { "${SumCrossGuideCells[it]}" } + " = ${r.sum}"
        with(ink) { val c = Offset(size.width / 2, size.height * .86f); drawRoundRect(Look.Cream, c - Offset(size.width * .24f, size.height * .07f), Size(size.width * .48f, size.height * .14f), CornerRadius(size.height * .07f)); word(words, c, size.height * .07f, Look.Ink, FontWeight.Black) }
    },
    GuidePage("Never twice in a run", "Use 1 to 9, and never the same number twice in one run.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sumCrossGuideAt(4, 4); val bad = t in 1.0f..2.0f; val good = t > 2.0f
        sumCrossMiniLeather(4, SumCrossGuideCells, u, o, ink, { i -> if (i == 10 || i == 11) 0f else if (i in listOf(5, 6, 9)) 1f else 0f }) { at ->
            val shake = if (bad) sin(t * 40f) * u * .04f else 0f
            if (bad) { drawRoundRect(Paper.wrongFill, at(10) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .1f)); with(ink) { word("8", at(10) + Offset(shake, 0f), u * .58f, Paper.wrong, FontWeight.Bold) } }
            if (good) { val f = smooth(t, 2f, 2.4f); with(ink) { word("1", at(10), u * .58f * (.6f + .4f * f), SumCrossLeather.pen, FontWeight.Bold, f); word("2", at(11), u * .58f * (.6f + .4f * f), SumCrossLeather.pen, FontWeight.Bold, f) } }
        }
        with(ink) { val c = Offset(size.width / 2, size.height * .86f); drawRoundRect(Look.Cream, c - Offset(size.width * .26f, size.height * .07f), Size(size.width * .52f, size.height * .14f), CornerRadius(size.height * .07f)); word(if (bad) "Two 8s? No" else "8 + 1 + 2 = 11", c, size.height * .07f, Look.Ink, FontWeight.Black) }
    },
    GuidePage("The ways help you", "Tap a square to see every set of numbers that can make its sums. Notes keep your ideas.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sumCrossGuideAt(4, 4); val runs = SumCross.runs(4, 4, SumCrossGuideCells)
        sumCrossMiniLeather(4, SumCrossGuideCells, u * .86f, o + Offset(u * .28f, 0f), ink, { i -> if (i == 5) 0f else 1f }, if (t > .8f) runs.indices.filter { 5 in runs[it].cells }.toSet() else emptySet()) { at ->
            if (t > .8f) drawRoundRect(SumCrossLeather.picked, at(5) - Offset(u * .38f, u * .38f), Size(u * .76f, u * .76f), CornerRadius(u * .08f))
            if (t > 2f) with(ink) { word("9", at(5), u * .5f * (1f + .3f * sin(smooth(t, 2f, 2.4f) * PI.toFloat())), SumCrossLeather.pen, FontWeight.Bold) }
        }
        val y = size.height * .85f; val cw = size.width * .78f; drawRoundRect(Look.Cream, Offset((size.width - cw) / 2, y - size.height * .08f), Size(cw, size.height * .16f), CornerRadius(size.height * .05f))
        with(ink) { word("→ 16 in 2", Offset(size.width * .27f, y), size.height * .055f, Look.Ink, FontWeight.Black); drawRoundRect(SumCrossLeather.chip, Offset(size.width * .48f, y - size.height * .04f), Size(size.width * .14f, size.height * .08f), CornerRadius(size.height * .02f)); word("7 9", Offset(size.width * .55f, y), size.height * .055f, SumCrossLeather.chipInk, FontWeight.Bold) }
        val cell = o + Offset(u * .28f, 0f) + Offset(1.5f * u * .86f, 1.5f * u * .86f); val from = Offset(size.width * .9f, size.height * .75f)
        drawFinger(from + (cell - from) * smooth(t, .2f, .8f) + Offset(u * .1f, u * .18f), u * .8f, 1f - smooth(t, 1.6f, 2f), pressed = t in .8f..1.2f)
    },
    GuidePage("A hint shows why", "Stuck? A hint lights the next step and says why it is right. Endless brings board after board.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = sumCrossGuideAt(4, 4); val a = smooth(t, .3f, .8f); val b = smooth(t, 1.1f, 1.5f)
        sumCrossMiniLeather(4, SumCrossGuideCells, u, o, ink, { i -> if (i == 15) smooth(t, 1.7f, 2f) else if (i == 14 || i == 6 || i == 10) 1f else 0f }) { at ->
            drawRoundRect(Paper.proof, at(14) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .1f), alpha = a)
            drawRoundRect(Paper.answer, at(15) - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .1f), alpha = b * (.7f + .3f * sin(t * 5f)))
            with(ink) { word("3", at(14), u * .58f, SumCrossLeather.pen, FontWeight.Bold); word("5", at(15), u * .58f, SumCrossLeather.pen, FontWeight.Bold, smooth(t, 1.7f, 2f)) }
        }
        val c = Offset(size.width / 2, size.height * .86f); val r = size.height * .085f; drawCircle(Look.Cream, r, c); val lamp = .6f + .4f * kotlin.math.abs(sin(t * 2.6f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = lamp * .8f), Color.Transparent), c, r * 2f), r * 2f, c)
        drawCircle(Color(0xFFF2A41F), r * .42f, c - Offset(0f, r * .14f)); drawRoundRect(Color(0xFFB87A1C), c + Offset(-r * .20f, r * .28f), Size(r * .40f, r * .26f), CornerRadius(r * .08f))
    }
)
