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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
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
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.Sudoku
import com.topgames.core.games.SudokuSize
import com.topgames.core.games.SudokuState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Classic Sudoku, and the playing part that Mini Sudoku shares. What a board looks like is up to its SudokuLook.

/** What one Sudoku looks like: its board, the faces on its keys, and the names of its numbers. */
internal abstract class SudokuLook(val size: SudokuSize, val salt: Int, val grades: List<String>, val hasPictures: Boolean = false) {
    abstract fun name(v: Int, pictures: Boolean): String
    abstract fun DrawScope.keyFace(ink: PuzzleInk, v: Int, at: Offset, px: Float, alpha: Float, pictures: Boolean)
    @Composable abstract fun Board(v: SudokuView)
    abstract val sparks: List<Color>
    /** Room over the board for what sticks out, such as ears, as a share of its width. */
    open val above = 0f
}

/** Everything a board needs to draw itself right now. The functions are read while drawing. */
internal class SudokuView(
    val s: SudokuState, val picked: Int?, val shown: Int, val hint: LogicHint?, val wrong: Set<Int>, val pictures: Boolean,
    val deal: () -> Float, val lift: (Int) -> Float, val pop: (Int) -> Float, val shake: (Int) -> Float, val glow: () -> Float, val happy: Set<Int>, val modifier: Modifier
)

@Composable
internal fun SudokuPlay(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, look: SudokuLook) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SudokuState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.size == look.size.n && it.cells.size == look.size.count }
        PreparePuzzle(session, saved, { if (endless) Sudoku.new(look.size, 1, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 1)) else Sudoku.new(look.size, level, if (state.dailyModeActive) currentEpochDay().toInt() * 31 + look.salt else levelSeed(level, look.salt)) }) { SudokuTable(game, state, store, look, prefs, endless, it) }
    }
}

@Composable
private fun SudokuTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, look: SudokuLook, prefs: PuzzlePrefs, endless: Boolean, first: SudokuState) {
    val session = state.gameSessionKey; val n = look.size.n
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ink = rememberPuzzleInk()
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    // The save is only let go once the win is written down, so leaving during the last animation loses nothing.
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }

    val showWrong = prefs.on("mistakes", true); val tidy = prefs.on("tidy", true); val sameOn = prefs.on("same", true); val pictures = look.hasPictures && prefs.on("pictures", false)
    var picked by remember(session) { mutableStateOf<Int?>(null) }
    var held by remember(session) { mutableStateOf<Int?>(null) }
    var pencil by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }
    var popped by remember(session) { mutableStateOf(-1) }; val pop = remember(session) { Animatable(1f) }
    var shaken by remember(session) { mutableStateOf(-1) }; val shake = remember(session) { Animatable(0f) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    var happy by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var waving by remember(session) { mutableStateOf<Job?>(null) }
    val ahead = remember(session) { PuzzleAhead<SudokuState>(scope) }; var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val name: (Int) -> String = { look.name(it, pictures) }
    fun centre(i: Int) = Offset((i % n + .5f) / n * boardPx.width, (i / n + .5f) / n * boardPx.height)

    LaunchedEffect(session) { deal.animateTo(1f, tween(760, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(620)); glow.animateTo(.35f, tween(620)) } else glow.snapTo(0f) }

    fun prepareNext() { if (endless) { val g = prefs.number("grade", 1); ahead.prepare(g) { Sudoku.new(look.size, 1, Random.nextInt(1, Int.MAX_VALUE), true, g) } } }
    LaunchedEffect(session) { prepareNext() }
    /** Endless: lays out the next puzzle. [done] and [points] are the running tally. */
    suspend fun next(done: Int, points: Int) {
        val g = prefs.number("grade", 1); val fresh = ahead.take(g) { Sudoku.new(look.size, 1, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        picked = null; held = null; hint = null; pencil = false; happy = emptySet(); deal.snapTo(0f); now = fresh.copy(done = done, points = points); finished = false; store.playClip("paper_swipe_brush.wav", gain = .6f); prepareNext()
        deal.animateTo(1f, tween(760, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; held = null; val from = picked ?: n * n / 2
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); happy = now.cells.indices.toSet(); waving?.cancel()
            launch { wave.run(from, n, step = .5f / n) }
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .8f); repeat(3) { sparks.burst(centre(Random.nextInt(n * n)), look.sparks.random(), boardPx.width / n, 6, .8f) }; delay(120) }
            picked = null; delay(350)
            if (endless) { cheer = listOf("Solved!", "Lovely!", "Well done!", "Beautiful!").random(); val points = now.points + Sudoku.score(now); store.updateVaultBestScore(game, points); delay(1300); cheer = null; next(now.done + 1, points) }
            else {
                kept = false
                val label = if (state.dailyModeActive) "Daily puzzle" else "Level ${now.level}"
                val summary = if (now.slips + now.hints == 0) "Perfect solve!" else "$label solved!"
                store.recordVaultWin(game, Sudoku.score(now), summary, Sudoku.stars(now))
            }
        }
    }
    LaunchedEffect(session) { if (Sudoku.won(now)) { delay(800); finish() } }

    /** Looks at what the last move did: finished lines hop and ring, a full grid ends the puzzle. */
    fun after(before: SudokuState, at: Int) {
        if (Sudoku.won(now)) { finish(); return }
        fun whole(s: SudokuState, u: Int) = look.size.units[u].all { Sudoku.value(s.cells[it]) == s.answer[it] }
        val made = look.size.units.indices.filter { whole(now, it) && !whole(before, it) }
        if (made.isNotEmpty()) {
            val cells = made.flatMap { look.size.units[it].toList() }.toSet(); happy = happy + cells
            waving?.cancel(); waving = scope.launch { launch { wave.run(at, n, cells) }; made.forEachIndexed { k, _ -> store.playClip("marimba_win_note.wav", (look.size.units.indices.count { whole(now, it) } + k) % 12, .7f); delay(110) } }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        happy = happy.filter { Sudoku.value(now.cells[it]) == now.answer[it] }.toSet()
        if (Sudoku.full(now) && !showWrong) store.showToast("Something is not right yet. Tap Hint to see where.")
    }
    fun write(i: Int, v: Int, asNote: Boolean) {
        if (finished || Sudoku.fixed(now, i)) return
        val before = now
        if (asNote) { if (Sudoku.value(now.cells[i]) != 0) return; now = Sudoku.note(now, i, v); store.playClip("paper_pencil_tap.wav", 3, .45f); return }
        now = Sudoku.put(now, i, v, tidy); hint = null
        if (Sudoku.value(now.cells[i]) == 0) { store.playClip("eraser_swish.wav", gain = .6f); return }
        popped = i; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }
        if (showWrong && Sudoku.wrong(now, i)) { store.playClip("sugar_no.wav", gain = .7f); shaken = i; scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } }
        else { store.playClip("paper_pencil_tap.wav", gain = .85f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        if (held == v && Sudoku.left(now, v) <= 0) held = null
        after(before, i)
    }
    fun touchCell(i: Int) {
        if (finished) return
        val h = held; picked = i
        if (h == null) { store.playClip("wood_piece_lift.wav", gain = .35f); return }
        if (Sudoku.fixed(now, i)) { held = Sudoku.value(now.cells[i]); store.playTap() } else write(i, h, pencil)
    }
    fun touchNumber(v: Int, asNote: Boolean = pencil) {
        if (finished) return
        val i = picked
        if (held != null) { held = if (held == v) null else v; store.playTap(); return }
        if (i == null || Sudoku.fixed(now, i)) { held = v; picked = null; store.playTap() } else write(i, v, asNote)
    }
    fun wipe() { val i = picked ?: return; if (finished || Sudoku.fixed(now, i) || now.cells[i] == 0) return; now = Sudoku.wipe(now, i); hint = null; store.playClip("eraser_swish.wav", gain = .6f); after(now, i) }
    fun back(redo: Boolean) { if (finished) return; now = if (redo) Sudoku.redo(now) else Sudoku.undo(now); hint = null; store.playClip("paper_swipe_brush.wav", gain = .5f); if (redo) after(now, picked ?: 0) }
    fun askHint() { if (finished) return; val h = Sudoku.hint(now, name) ?: return; held = null; hint = h; picked = h.at.singleOrNull() ?: picked; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() {
        val h = hint ?: return; hint = null; val before = now; now = Sudoku.follow(now, h, tidy); val at = h.at.first()
        if (h.put != 0) { picked = at; popped = at; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }; store.playClip("paper_pencil_tap.wav", gain = .85f) } else store.playClip("eraser_swish.wav", gain = .6f)
        after(before, at)
    }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    val shownNumber = held ?: picked?.let { Sudoku.value(now.cells[it]) } ?: 0
    val wrong = remember(now, showWrong) { if (showWrong) now.cells.indices.filter { Sudoku.wrong(now, it) }.toSet() else emptySet() }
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
            ratio = { 1f / (1f + look.above) }, side = if (low) 306.dp else 320.dp,
            top = { m, _ ->
                val filled = Sudoku.filled(now); val start = now.given.count { it != 0 }; val free = now.cells.size - filled
                val errors = if (showWrong) now.cells.indices.count { Sudoku.wrong(now, it) } else 0
                val status = when {
                    finished || Sudoku.won(now) -> "Solved!"
                    free == 0 -> "Check the grid"
                    errors == 1 -> "1 mistake · $free left"
                    errors > 1 -> "$errors errors · $free left"
                    free == 1 -> "1 square to go"
                    else -> "$free squares to go"
                }
                PuzzleTop(m, (if (endless) "Endless  ·  " else if (state.dailyModeActive) "Today's puzzle  ·  " else "Level ${now.level}  ·  ") + look.grades[now.grade] + (if (endless && now.done > 0) "  ·  ${now.done} solved" else ""),
                    status, (filled - start - errors).coerceAtLeast(0).toFloat() / (now.cells.size - start).coerceAtLeast(1), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else if ((hint?.put ?: 0) != 0) "Write it" else "Got it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        NumberPad(Modifier.fillMaxWidth(), n, if (!wide) n else if (n == 6) (if (low) 6 else 3) else if (low) 5 else 3, if (low) 46.dp else if (wide) 62.dp else 58.dp, { Sudoku.left(now, it) }, held, pencil, !finished, name, { held = if (held == it) null else it; picked = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playTap() }, { touchNumber(it) }) { v, at, px, a -> with(look) { keyFace(ink, v, at, px, a, pictures) } }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ back(false) }) else null, if (now.log.canRedo && !finished) ({ back(true) }) else null, buildList {
                            add(PuzzleTool(EraserIcon, "Erase", ready = !finished && picked?.let { !Sudoku.fixed(now, it) && now.cells[it] != 0 } == true) { wipe() })
                            add(PuzzleTool(Icons.Rounded.Edit, "Notes", active = pencil, ready = !finished) { pencil = !pencil; store.playTap() })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                            if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            look.Board(SudokuView(now, picked, if (sameOn || held != null) shownNumber else 0, hint, wrong, pictures, { deal.value }, { wave.lift(it) }, { if (it == popped) pop.value else 1f }, { if (it == shaken) shake.value else 0f }, { glow.value }, happy,
                Modifier.fillMaxSize().semantics { contentDescription = boardWords(now, picked, name) + when {
                    picked != null && showWrong && Sudoku.wrong(now, picked!!) -> " Check this square."
                    pencil -> " Notes on."
                    else -> ""
                } }.pointerInput(session) {
                    boardPx = Size(size.width.toFloat(), size.height.toFloat())
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume()
                        fun at(p: Offset) = (p.y / size.height * n).toInt().coerceIn(0, n - 1) * n + (p.x / size.width * n).toInt().coerceIn(0, n - 1)
                        var last = at(down.position); val holding = held != null; tap(last)
                        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; val i = at(c.position); if (i != last && !holding && c.position.x in 0f..size.width.toFloat() && c.position.y in 0f..size.height.toFloat()) { last = i; tap(i) }; c.consume(); if (!c.pressed) break }
                    }
                }))
            SparkLayer(sparks, Modifier.fillMaxSize())
            Cheer(cheer)
        } }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show mistakes", "A wrong number turns red", showWrong) { prefs.set("mistakes", it) }
            SwitchRow("Tidy my notes", "Writing a number clears it from nearby notes", tidy) { prefs.set("tidy", it) }
            SwitchRow("Light up the same", "See every place a number already is", sameOn) { prefs.set("same", it) }
            if (look.hasPictures) SwitchRow("Pictures", "Play with animals instead of numbers", pictures) { prefs.set("pictures", it) }
            if (endless) ChoiceRow("How hard?", "Starts a new puzzle", look.grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; restart() }
            LookButton("Write all notes for me", Modifier.fillMaxWidth().padding(top = 6.dp), quiet = true, height = 48.dp) { if (!finished) { now = Sudoku.allNotes(now); options = false; store.playClip("paper_swipe_brush.wav", gain = .6f) } }
        }
    }
}

private fun boardWords(s: SudokuState, picked: Int?, name: (Int) -> String): String {
    val free = s.cells.count { Sudoku.value(it) == 0 }; val here = picked?.let { i -> val v = Sudoku.value(s.cells[i]); " Row ${i / s.size + 1}, column ${i % s.size + 1}: ${if (v == 0) "free" else name(v)}." } ?: ""
    return "Sudoku board, $free squares free.$here"
}

/** A rubber, drawn to match the rounded icons. */
internal val EraserIcon: ImageVector by lazy {
    ImageVector.Builder("Eraser", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(15.2f, 3.6f); curveTo(16f, 2.8f, 17.3f, 2.8f, 18.1f, 3.6f); lineTo(21.4f, 6.9f); curveTo(22.2f, 7.7f, 22.2f, 9f, 21.4f, 9.8f); lineTo(15.6f, 15.6f); lineTo(9.4f, 9.4f); close()
            moveTo(8.3f, 10.5f); lineTo(14.5f, 16.7f); lineTo(12.2f, 19f); horizontalLineTo(20f); curveTo(20.6f, 19f, 21f, 19.4f, 21f, 20f); curveTo(21f, 20.6f, 20.6f, 21f, 20f, 21f); horizontalLineTo(7.2f); curveTo(6.7f, 21f, 6.2f, 20.8f, 5.8f, 20.4f); lineTo(2.9f, 17.5f); curveTo(2.1f, 16.7f, 2.1f, 15.4f, 2.9f, 14.6f); close()
        }
    }.build()
}

// ==================== THE CLASSIC BOARD ====================

internal object ClassicLook : SudokuLook(Sudoku.Nine, 23, Sudoku.Grades) {
    override val above = .03f
    override val sparks = listOf(Color(0xFFFFB3CB), Color(0xFFFFD6E2), Color(0xFFFF8FB3), Color(0xFFFFE9A8))
    override fun name(v: Int, pictures: Boolean) = "$v"
    override fun DrawScope.keyFace(ink: PuzzleInk, v: Int, at: Offset, px: Float, alpha: Float, pictures: Boolean) = with(ink) { word("$v", at, px, Paper.pen, FontWeight.Bold, alpha) }

    @Composable
    override fun Board(v: SudokuView) {
        val ink = rememberPuzzleInk(); val s = v.s; val dark = Look.dark
        // Wood, paper and twig stand still and are only drawn once.
        Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { drawDesk() } }) { }
        val ring by animateOffsetAsState(v.picked?.let { Offset((it % 9).toFloat(), (it / 9).toFloat()) } ?: Offset(4f, 4f), spring(dampingRatio = .74f, stiffness = 900f)); val ringOn by animateFloatAsState(if (v.picked != null) 1f else 0f, tween(140))
        Canvas(v.modifier) { drawSheet(v, ink, { ring }, { ringOn }, dark) }
        key(dark) { Canvas(Modifier.fillMaxSize()) { drawTwig(size.width) } }
    }

    private fun DrawScope.drawDesk() { val t = size.width * .023f; drawWoodFrame(size.width * .038f, t, Size(size.width + t * 2, size.height + t * 2), Offset(-t, -t)); drawPaperSheet(Offset.Zero, size, size.width * .018f) }
}

private fun DrawScope.drawSheet(v: SudokuView, ink: PuzzleInk, ring: () -> Offset, ringOn: () -> Float, dark: Boolean) = with(ink) {
    val s = v.s; val u = size.width / 9f; val round = CornerRadius(size.width * .018f); val line = 1.dp.toPx().coerceAtLeast(u * .014f); val bold = u * .052f
    fun at(i: Int) = Offset(i % 9 * u, i / 9 * u)
    fun fill(i: Int, c: Color, a: Float = 1f) { drawRect(c, at(i), Size(u, u), alpha = a) }
    val sheet = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, round)) }
    drawContext.canvas.save(); drawContext.canvas.clipPath(sheet)
    for (b in 0 until 9) if (b % 2 == 1) drawRect(Paper.shade, Offset(b % 3 * 3 * u, b / 3 * 3 * u), Size(3 * u, 3 * u))
    val h = v.hint
    if (h != null) { for (i in h.because) fill(i, Paper.proof); for (i in h.at) fill(i, if (h.wrong) Paper.wrongFill else Paper.answer, v.glow()) }
    else {
        v.picked?.let { p -> for (i in Sudoku.Nine.peers[p]) fill(i, Paper.near) }
        if (v.shown != 0) for (i in s.cells.indices) if (Sudoku.value(s.cells[i]) == v.shown && i != v.picked) drawRoundRect(Paper.same, at(i) + Offset(u * .06f, u * .06f), Size(u * .88f, u * .88f), CornerRadius(u * .24f))
    }
    for (i in v.wrong) if (i != v.picked) drawRoundRect(Paper.wrongFill, at(i) + Offset(u * .06f, u * .06f), Size(u * .88f, u * .88f), CornerRadius(u * .24f))
    for (i in 1..8) if (i % 3 != 0) { drawLine(Paper.line, Offset(i * u, 0f), Offset(i * u, size.height), line); drawLine(Paper.line, Offset(0f, i * u), Offset(size.width, i * u), line) }
    for (i in 1..2) { drawLine(Paper.bold, Offset(i * 3 * u, 0f), Offset(i * 3 * u, size.height), bold); drawLine(Paper.bold, Offset(0f, i * 3 * u), Offset(size.width, i * 3 * u), bold) }
    drawContext.canvas.restore()
    drawInnerShade(Offset.Zero, size, round.x, u * .16f)
    val on = ringOn(); if (on > .01f && h == null) {
        val o = ring() * u; val r = CornerRadius(u * .2f)
        drawRoundRect(Color.Black.copy(alpha = .22f * on), o + Offset(0f, u * .05f), Size(u, u), r)
        drawRoundRect(if (v.picked in v.wrong) Paper.wrongFill else Paper.picked, o, Size(u, u), r, alpha = on); drawRoundRect(Color.White.copy(alpha = .75f * on), o + Offset(u * .03f, u * .03f), Size(u * .94f, u * .94f), r, style = Stroke(u * .035f))
    }
    val come = v.deal()
    for (i in s.cells.indices) {
        val c = at(i) + Offset(u / 2, u / 2); val value = Sudoku.value(s.cells[i]); val notes = Sudoku.notes(s.cells[i])
        val k = ((come * 1.9f - (i / 9 + i % 9) * .056f)).coerceIn(0f, 1f).let { it * (2 - it) }; if (k < .02f) continue
        val lift = v.lift(i); val sway = v.shake(i).let { if (it > 0f) sin(it * 22f) * it * u * .10f else 0f }; val p = c + Offset(sway, -lift * u * .30f + (1 - k) * u * .25f)
        if (value != 0) {
            val fixed = Sudoku.fixed(s, i); val bad = i in v.wrong
            val colour = if (bad) Paper.wrong else if (lift > 0f) lerp(if (fixed) Paper.ink else Paper.pen, if (dark) Color(0xFFFFD98A) else Color(0xFFE0588A), lift) else if (fixed) Paper.ink else Paper.pen
            word("$value", p, u * .62f * v.pop(i) * (1f + lift * .22f), colour, if (fixed) FontWeight.Bold else FontWeight.SemiBold, k)
            if (bad) { val w = Path().apply { moveTo(c.x - u * .24f, c.y + u * .36f); for (q in 0..3) relativeQuadraticTo(u * .06f, if (q % 2 == 0) u * .09f else -u * .09f, u * .12f, 0f) }; drawPath(w, Paper.wrong, style = Stroke(u * .045f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        } else if (notes != 0) for (d in 1..9) if (notes and (1 shl (d - 1)) != 0) {
            val o = at(i) + Offset(((d - 1) % 3 + .5f) * u * .30f + u * .05f, ((d - 1) / 3 + .5f) * u * .30f + u * .05f); val same = d == v.shown && h == null; val gone = h?.strike?.get(i)?.let { it and (1 shl (d - 1)) != 0 } == true
            if (same) drawCircle(Paper.same, u * .155f, o); if (gone) drawCircle(Paper.wrongFill, u * .155f, o)
            word("$d", o, u * .265f, if (gone) Paper.wrong else if (same) Paper.ink else Paper.pen, if (same || gone) FontWeight.Bold else FontWeight.Medium, k * .95f)
        } else if (h != null && h.put != 0 && i in h.at) word("${h.put}", c, u * .62f, Paper.ink, FontWeight.Bold, v.glow() * .55f)
    }
}

/** A cherry twig over the corner of the frame. */
internal fun DrawScope.drawTwig(w: Float) {
    val o = Offset(w * 1.004f, -w * .022f); val bark = if (Look.dark) Color(0xFF8A6150) else Color(0xFF7B4B3A)
    val stem = Path().apply { moveTo(o.x + w * .015f, o.y + w * .13f); cubicTo(o.x + w * .01f, o.y + w * .04f, o.x - w * .06f, o.y - w * .005f, o.x - w * .20f, o.y - w * .010f) }
    drawPath(stem, Color.Black.copy(alpha = .15f), style = Stroke(w * .011f, cap = StrokeCap.Round)); drawPath(stem, bark, style = Stroke(w * .008f, cap = StrokeCap.Round))
    drawBlossom(o + Offset(-w * .020f, w * .012f), w * .034f, 12f); drawBlossom(o + Offset(-w * .105f, -w * .012f), w * .027f, 40f); drawBlossom(o + Offset(w * .006f, w * .082f), w * .021f, 70f)
    for ((x, y) in listOf(-.160f to -.012f, -.195f to -.010f, .014f to .128f)) { drawCircle(Color(0xFFF07FA4), w * .0085f, o + Offset(x * w, y * w)); drawCircle(Color(0xFFFFC4D6), w * .004f, o + Offset(x * w - w * .002f, y * w - w * .003f)) }
}

internal fun DrawScope.drawBlossom(c: Offset, r: Float, turn: Float) {
    drawCircle(Color.Black.copy(alpha = .16f), r * .95f, c + Offset(r * .10f, r * .20f))
    for (i in 0 until 5) rotate(turn + i * 72f, c) {
        val p = Path().apply { moveTo(c.x, c.y); cubicTo(c.x - r * .85f, c.y - r * .35f, c.x - r * .55f, c.y - r * 1.15f, c.x - r * .12f, c.y - r * 1.05f); lineTo(c.x, c.y - r * .90f); lineTo(c.x + r * .12f, c.y - r * 1.05f); cubicTo(c.x + r * .55f, c.y - r * 1.15f, c.x + r * .85f, c.y - r * .35f, c.x, c.y); close() }
        drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF58FB0), Color(0xFFFFC9D9), Color(0xFFFFEAF0)), c, r * 1.1f))
    }
    for (i in 0 until 5) { val a = (turn + 36f + i * 72f) * PI.toFloat() / 180f; val q = c + Offset(sin(a), -cos(a)) * (r * .42f); drawLine(Color(0xFFE0668E), c, q, r * .05f); drawCircle(Color(0xFFFFD35C), r * .09f, q) }
    drawCircle(Color(0xFFE0668E), r * .12f, c)
}

@Composable
internal fun SudokuClassicGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = SudokuPlay(game, state, store, ClassicLook)

// ==================== COVER AND GUIDE ====================

internal val SudokuClassicCover: DrawScope.(androidx.compose.ui.text.TextMeasurer) -> Unit = { m ->
    val w = minOf(size.width * .86f, size.height * .80f); val o = Offset((size.width - w) / 2, (size.height - w) / 2 + size.height * .015f); val u = w / 3f; val ink = PuzzleInk(m)
    translate(o.x, o.y) {
        val t = w * .05f; drawWoodFrame(w * .09f, t, Size(w + 2 * t, w + 2 * t), Offset(-t, -t)); drawPaperSheet(Offset.Zero, Size(w, w), w * .04f)
        drawRoundRect(Paper.picked, Offset(u, u), Size(u, u), CornerRadius(u * .16f))
        for (i in 1..2) { drawLine(Paper.line, Offset(i * u, 0f), Offset(i * u, w), u * .03f); drawLine(Paper.line, Offset(0f, i * u), Offset(w, i * u), u * .03f) }
        drawInnerShade(Offset.Zero, Size(w, w), w * .04f, u * .12f)
        with(ink) { listOf(8, 0, 5, 1, 6, 0, 0, 9, 4).forEachIndexed { i, v -> if (v != 0) word("$v", Offset((i % 3 + .5f) * u, (i / 3 + .5f) * u), u * .66f, if (i == 4) Paper.pen else Paper.ink, FontWeight.Bold) }
            for ((k, d) in listOf(2, 3, 7).withIndex()) word("$d", Offset(u * (1.26f + .24f * k), u * (.28f + .22f * k)), u * .24f, Paper.pen, FontWeight.SemiBold) }
        drawTwig(w)
    }
}

/** A 3 by 3 corner for the moving pictures. */
private fun DrawScope.guideSheet(cols: Int, rows: Int, draw: DrawScope.(u: Float, at: (Int, Int) -> Offset) -> Unit) {
    val u = minOf(size.width * .80f / cols, size.height * .56f / rows); val w = u * cols; val h = u * rows; val o = Offset((size.width - w) / 2, size.height * .09f); val t = u * .13f
    translate(o.x, o.y) {
        drawWoodFrame(u * .30f, t, Size(w + 2 * t, h + 2 * t), Offset(-t, -t)); drawPaperSheet(Offset.Zero, Size(w, h), u * .1f)
        draw(u) { c, r -> Offset((c + .5f) * u, (r + .5f) * u) }
    }
}
private fun DrawScope.guideLines(u: Float, cols: Int, rows: Int) { for (i in 1 until cols) drawLine(if (i % 3 == 0) Paper.bold else Paper.line, Offset(i * u, 0f), Offset(i * u, rows * u), if (i % 3 == 0) u * .06f else u * .025f); for (i in 1 until rows) drawLine(if (i % 3 == 0) Paper.bold else Paper.line, Offset(0f, i * u), Offset(cols * u, i * u), if (i % 3 == 0) u * .06f else u * .025f) }
private fun DrawScope.guideKey(ink: PuzzleInk, c: Offset, s: Float, word: String, on: Float, colour: Color = Paper.pen) { drawRoundRect(Color.Black.copy(alpha = .18f), c - Offset(s / 2, s / 2 - s * .07f), Size(s, s), CornerRadius(s * .26f)); drawRoundRect(lerp(Look.Cream, Look.Honey, on), c - Offset(s / 2, s / 2), Size(s, s), CornerRadius(s * .26f)); with(ink) { word(word, c, s * .6f, if (on > .5f) Color(0xFF3F1B45) else colour) } }

internal val SudokuClassicGuide = listOf(
    GuidePage("Every number once", "Each row, each column and each box of nine holds the numbers 1 to 9, each one time.", 5.4f) { t, m ->
        val ink = PuzzleInk(m); val g = listOf(5, 3, 4, 6, 7, 8, 9, 1, 2, 6, 7, 2, 1, 9, 5, 3, 4, 8, 1, 9, 8, 3, 4, 2, 5, 6, 7)
        guideSheet(9, 3) { u, at ->
            val turn = (t / 1.8f).toInt(); val k = smooth(t % 1.8f, .1f, .5f) * (1f - smooth(t % 1.8f, 1.4f, 1.8f))
            val lit = when (turn) { 0 -> (0..8).map { it to 1 }; 1 -> (0..2).map { 4 to it }; else -> (0..8).map { it % 3 + 6 to it / 3 } }
            for ((c, r) in lit) drawRect(Paper.picked, at(c, r) - Offset(u / 2, u / 2), Size(u, u), alpha = k); guideLines(u, 9, 3)
            with(ink) { g.forEachIndexed { i, v -> val on = (i % 9 to i / 9) in lit; val hop = if (on) sin(smooth(t % 1.8f, .2f + lit.indexOf(i % 9 to i / 9) * .06f, .7f + lit.indexOf(i % 9 to i / 9) * .06f) * PI.toFloat()) else 0f; word("$v", at(i % 9, i / 9) - Offset(0f, hop * u * .2f), u * .62f * (1 + hop * .15f), Paper.ink) } }
        }
        with(ink) { val words = listOf("Row", "Column", "Box")[(t / 1.8f).toInt().coerceAtMost(2)]; val c = Offset(size.width / 2, size.height * .80f); drawRoundRect(Look.Cream, c - Offset(size.width * .16f, size.height * .075f), Size(size.width * .32f, size.height * .15f), CornerRadius(size.height * .075f)); word(words, c, size.height * .08f, Look.Ink, FontWeight.Black) }
    },
    GuidePage("Tap, then choose", "Tap a square, then a number. Or hold a number to keep it in hand for many squares.", 4f) { t, m ->
        val ink = PuzzleInk(m); val put = t > 2.1f
        var a = Offset.Zero; val o = guideSheet(3, 3) { u, at ->
            if (t > .9f) drawRoundRect(Paper.picked, at(1, 1) - Offset(u / 2, u / 2), Size(u, u), CornerRadius(u * .16f)); guideLines(u, 3, 3)
            with(ink) { listOf(8, 3, 5, 1, 0, 6, 2, 9, 4).forEachIndexed { i, v -> if (v != 0) word("$v", at(i % 3, i / 3), u * .62f, Paper.ink) }; if (put) word("7", at(1, 1), u * .62f * (1f + .4f * sin(smooth(t, 2.1f, 2.5f) * PI.toFloat())), Paper.pen) }
        }
        val u = minOf(size.width * .80f / 3, size.height * .56f / 3); a = Offset(size.width / 2, size.height * .09f + u * 1.5f)
        val s = size.width * .125f; val y = size.height * .83f; for (k in 0..4) guideKey(ink, Offset(size.width / 2 + (k - 2) * s * 1.2f, y), s, "${k + 5}", if (k == 2 && t in 1.9f..2.5f) 1f else 0f)
        val key = Offset(size.width / 2, y); val go = smooth(t, 1.2f, 1.9f); val from = Offset(size.width * .85f, size.height * .7f); val c = if (t < .9f) from + (a - from) * smooth(t, .2f, .8f) else a + (key - a) * go
        drawFinger(c + Offset(s * .15f, s * .25f), s, 1f - smooth(t, 2.6f, 3.1f), pressed = t in .8f..1.1f || t in 1.9f..2.3f)
    },
    GuidePage("Notes keep your ideas", "Switch on Notes to write small numbers. They tidy themselves when you find the answer.", 4f) { t, m ->
        val ink = PuzzleInk(m); val gone = smooth(t, 2.3f, 2.7f)
        guideSheet(3, 3) { u, at ->
            guideLines(u, 3, 3)
            with(ink) {
                listOf(8, 0, 0, 1, 0, 6, 0, 9, 4).forEachIndexed { i, v -> if (v != 0) word("$v", at(i % 3, i / 3), u * .62f, Paper.ink) }
                val notes = listOf(1 to listOf(2, 3, 7), 2 to listOf(2, 5, 7), 4 to listOf(5, 7), 6 to listOf(2, 3, 7)); var k = 0
                for ((i, ds) in notes) for (d in ds) { val a = smooth(t, .2f + k * .11f, .4f + k * .11f); k++; if (i == 4) { word("$d", at(1, 1) + Offset(((d - 1) % 3 - 1) * u * .28f, ((d - 1) / 3 - 1) * u * .28f), u * .26f, Paper.pen, FontWeight.Medium, a * (1 - smooth(t, 2.1f, 2.25f))) } else word("$d", at(i % 3, i / 3) + Offset(((d - 1) % 3 - 1) * u * .28f, ((d - 1) / 3 - 1) * u * .28f), u * .26f, if (d == 7 && t > 2.2f) Paper.wrong else Paper.pen, FontWeight.Medium, a * (if (d == 7) 1f - gone else 1f)) }
                if (t > 2.2f) word("7", at(1, 1), u * .62f * (1f + .4f * sin(smooth(t, 2.2f, 2.6f) * PI.toFloat())), Paper.pen)
            }
        }
        val c = Offset(size.width / 2, size.height * .82f); val w = size.width * .30f; val h = size.height * .16f; drawRoundRect(Look.Honey, c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h * .34f)); with(ink) { word("Notes", c, h * .48f, Color(0xFF3F1B45), FontWeight.Black) }
    },
    GuidePage("A hint tells you why", "Tap Hint to see the next step and the squares that prove it. Endless gives you puzzle after puzzle.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val a = smooth(t, .3f, .8f); val b = smooth(t, 1.1f, 1.5f)
        guideSheet(6, 3) { u, at ->
            for ((c, r) in listOf(4 to 0)) drawRect(Paper.proof, at(c, r) - Offset(u / 2, u / 2), Size(u, u), alpha = a); drawRect(Paper.answer, at(0, 1) - Offset(u / 2, u / 2), Size(u, u), alpha = b); guideLines(u, 6, 3)
            with(ink) { mapOf(0 to 2, 2 to 6, 4 to 4, 7 to 1, 8 to 5, 9 to 3, 11 to 8, 12 to 8, 13 to 9, 14 to 3, 15 to 2, 17 to 1).forEach { (i, v) -> word("$v", at(i % 6, i / 6), u * .6f, Paper.ink) }; word("4", at(0, 1), u * .62f, Paper.pen, FontWeight.Bold, smooth(t, 1.6f, 1.9f)) }
            if (a > 0f) for ((f, e) in listOf(at(4, 0) to at(1, 0))) drawLine(Color(0xFF2FA36B), f + Offset(-u * .4f, 0f), f + (e - f) * a, u * .05f, StrokeCap.Round, alpha = a * .8f)
        }
        val c = Offset(size.width / 2, size.height * .81f); val r = size.height * .095f; drawCircle(Look.Cream, r, c); val on = .6f + .4f * abs(sin(t * 2.6f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = on * .8f), Color.Transparent), c, r * 2f), r * 2f, c)
        drawCircle(Color(0xFFF2A41F), r * .42f, c - Offset(0f, r * .14f)); drawRoundRect(Color(0xFFB87A1C), c + Offset(-r * .20f, r * .28f), Size(r * .40f, r * .26f), CornerRadius(r * .08f))
    }
)
