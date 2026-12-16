package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.Latin
import com.topgames.core.games.LatinGrid
import com.topgames.core.games.LogicHint
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The table shared by the two Latin square puzzles, Greater Than and Skyline: picking, numbers, notes, hints, winning and endless.
// Each game brings its own board, words and look.

/** How one Latin square game works with its own state [T]. */
internal class LatinRules<T>(
    val grades: List<String>, val sparks: List<Color>,
    val base: (T) -> LatinGrid, val withBase: (T, LatinGrid) -> T,
    val level: (T) -> Int, val grade: (T) -> Int, val done: (T) -> Int, val points: (T) -> Int, val tally: (T, Int, Int) -> T,
    val hint: (T) -> LogicHint?, val allNotes: (T) -> T, val score: (T) -> Int, val make: (grade: Int) -> T,
    /** Board width over height, and where the middle of square [i] is on a board [w] wide. */
    val ratio: (T) -> Float, val centre: (T, Float, Int) -> Offset
)

/** What a Latin board needs to draw itself, and [tap] to call with the square touched. */
internal class LatinView(
    val picked: Int?, val same: Int, val hint: LogicHint?, val wrong: Set<Int>, val deal: () -> Float, val lift: (Int) -> Float, val pop: (Int) -> Float,
    val shake: (Int) -> Float, val glow: () -> Float, val happy: Set<Int>, val joy: () -> Float, val tap: (Int) -> Unit
)

@Composable
internal fun <T : Any> LatinTable(
    game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: T, rules: LatinRules<T>,
    save: @Composable (now: T, kept: Boolean) -> Unit, board: @Composable BoxScope.(T, LatinView, Modifier) -> Unit
) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    save(now, kept)
    val g = rules.base(now); val n = g.n
    val showWrong = prefs.on("mistakes", true); val tidy = prefs.on("tidy", true); val sameOn = prefs.on("same", true)
    var picked by remember(session) { mutableStateOf<Int?>(null) }; var held by remember(session) { mutableStateOf<Int?>(null) }; var pencil by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var popped by remember(session) { mutableStateOf(-1) }; val pop = remember(session) { Animatable(1f) }
    var shaken by remember(session) { mutableStateOf(-1) }; val shake = remember(session) { Animatable(0f) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val joy = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    var happy by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; var waving by remember(session) { mutableStateOf<Job?>(null) }
    val ahead = remember(session) { PuzzleAhead<T>(scope) }; var boardW by remember { mutableStateOf(1f) }
    fun set(b: LatinGrid) { now = rules.withBase(now, b) }

    LaunchedEffect(session, rules.base(now).answer) { deal.snapTo(0f); deal.animateTo(1f, tween(900, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(620)); glow.animateTo(.35f, tween(620)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val gr = prefs.number("grade", 1); ahead.prepare(gr) { rules.make(gr) } } }
    LaunchedEffect(session) { prepareNext() }
    suspend fun next(done: Int, points: Int) {
        val gr = prefs.number("grade", 1); val fresh = ahead.take(gr) { rules.make(gr) }
        picked = null; held = null; hint = null; pencil = false; happy = emptySet(); joy.snapTo(0f); now = rules.tally(fresh, done, points); finished = false; store.playClip("paper_swipe_brush.wav", gain = .6f); prepareNext()
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; held = null; val from = picked ?: (n * n / 2)
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); happy = (0 until n * n).toSet(); waving?.cancel()
            launch { wave.run(from, n, step = .5f / n) }; launch { joy.animateTo(1f, tween(1600, easing = LinearEasing)) }
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .8f); repeat(3) { sparks.burst(rules.centre(now, boardW, kotlin.random.Random.nextInt(n * n)), rules.sparks.random(), boardW / (n + 2), 6, .8f) }; delay(120) }
            picked = null; delay(450)
            val stars = Latin.stars(rules.base(now))
            if (endless) { cheer = listOf("Solved!", "Lovely!", "Well done!", "Beautiful!").random(); val points = rules.points(now) + rules.score(now); store.updateVaultBestScore(game, points); delay(1300); cheer = null; next(rules.done(now) + 1, points) }
            else { kept = false; store.recordVaultWin(game, rules.score(now), "Level ${rules.level(now)} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (Latin.won(rules.base(now))) { delay(800); finish() } }

    fun after(before: LatinGrid, at: Int) {
        val b = rules.base(now); if (Latin.won(b)) { finish(); return }
        fun right(x: LatinGrid, line: IntArray) = line.all { Latin.value(x.cells[it]) == x.answer[it] }
        val made = Latin.lines(n).filter { right(b, it) && !right(before, it) }
        if (made.isNotEmpty()) {
            val cells = made.flatMap { it.toList() }.toSet(); happy = happy + cells
            waving?.cancel(); waving = scope.launch { launch { wave.run(at, n, cells) }; made.forEachIndexed { k, _ -> store.playClip("marimba_win_note.wav", (Latin.lines(n).count { right(b, it) } + k) % 12, .7f); delay(110) } }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        happy = happy.filter { Latin.value(b.cells[it]) == b.answer[it] }.toSet()
        if (Latin.full(b) && !showWrong) store.showToast("Something is not right yet. Tap Hint to see where.")
    }
    fun write(i: Int, v: Int, asNote: Boolean) {
        val b = rules.base(now); if (finished || Latin.fixed(b, i)) return
        if (asNote) { if (Latin.value(b.cells[i]) != 0) return; set(Latin.note(b, i, v)); store.playClip("paper_pencil_tap.wav", 3, .45f); return }
        set(Latin.put(b, i, v, tidy)); hint = null; val a = rules.base(now)
        if (Latin.value(a.cells[i]) == 0) { store.playClip("eraser_swish.wav", gain = .6f); return }
        popped = i; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }
        if (showWrong && Latin.wrong(a, i)) { store.playClip("sugar_no.wav", gain = .7f); shaken = i; scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } }
        else { store.playClip("tile_set.wav", gain = .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        if (held == v && Latin.left(a, v) <= 0) held = null
        after(b, i)
    }
    fun touchCell(i: Int) {
        if (finished) return
        val h = held; picked = i; val b = rules.base(now)
        if (h == null) { store.playClip("wood_piece_lift.wav", gain = .35f); return }
        if (Latin.fixed(b, i)) { held = Latin.value(b.cells[i]); store.playTap() } else write(i, h, pencil)
    }
    fun touchNumber(v: Int, asNote: Boolean = pencil) {
        if (finished) return
        val i = picked; val b = rules.base(now)
        if (held != null) { held = if (held == v) null else v; store.playTap(); return }
        if (i == null || Latin.fixed(b, i)) { held = v; picked = null; store.playTap() } else write(i, v, asNote)
    }
    fun wipe() { val i = picked ?: return; val b = rules.base(now); if (finished || Latin.fixed(b, i) || b.cells[i] == 0) return; set(Latin.wipe(b, i)); hint = null; store.playClip("eraser_swish.wav", gain = .6f) }
    fun back(redo: Boolean) { if (finished) return; val b = rules.base(now); set(if (redo) Latin.redo(b) else Latin.undo(b)); hint = null; store.playClip("paper_swipe_brush.wav", gain = .5f) }
    fun askHint() { if (finished) return; val h = rules.hint(now) ?: return; held = null; hint = h; picked = h.at.singleOrNull() ?: picked; val b = rules.base(now); set(b.copy(hints = b.hints + 1)); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() {
        val h = hint ?: return; hint = null; val before = rules.base(now); set(Latin.follow(before, h, tidy)); val at = h.at.first()
        if (h.put != 0) { picked = at; popped = at; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }; store.playClip("tile_set.wav", gain = .7f) } else store.playClip("eraser_swish.wav", gain = .6f)
        after(before, at)
    }

    val shown = held ?: picked?.let { Latin.value(g.cells[it]) } ?: 0
    val wrong = remember(g.cells, showWrong) { if (showWrong) g.cells.indices.filter { Latin.wrong(g, it) }.toSet() else emptySet() }
    val tap by rememberUpdatedState(::touchCell)

    PuzzleRoom({ k, e ->
        val d = digitOf(k); val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed; val b = rules.base(now)
        when {
            options -> false
            d != null && d in 1..n -> { touchNumber(d, pencil != e.isShiftPressed); true }
            d == 0 || k == Key.Backspace || k == Key.Delete -> { wipe(); true }
            go != null -> { val p = picked ?: (n * n / 2); picked = if (picked == null) p else (p / n + go.second).mod(n) * n + (p % n + go.first).mod(n); held = null; true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { if (b.log.canRedo) back(true); true }
            k == Key.Z && cmd -> { if (b.log.canUndo) back(false); true }
            k == Key.N -> { pencil = !pencil; true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || held != null) -> { hint = null; held = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> rules.ratio(now) }, side = if (low) 306.dp else 320.dp,
            top = { m, _ ->
                val filled = Latin.filled(g); val start = g.given.count { it != 0 }; val free = n * n - filled
                PuzzleTop(m, (if (endless) "Endless  ·  " else if (state.dailyModeActive) "Today's puzzle  ·  " else "Level ${rules.level(now)}  ·  ") + rules.grades[rules.grade(now)] + "  ·  $n by $n" + (if (endless && rules.done(now) > 0) "  ·  ${rules.done(now)} solved" else ""),
                    if (finished) "Solved!" else if (free == 1) "1 square to go" else "$free squares to go", (filled - start).toFloat() / (n * n - start).coerceAtLeast(1), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else if ((hint?.put ?: 0) != 0) "Write it" else "Got it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        val keyInk = rememberPuzzleInk()
                        NumberPad(Modifier.fillMaxWidth(), n, if (!wide) n else if (low) minOf(n, 5) else 3, if (low) 46.dp else if (wide) 62.dp else 58.dp, { Latin.left(g, it) }, held, pencil, !finished, { "$it" }, { held = if (held == it) null else it; picked = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playTap() }, { touchNumber(it) }) { v, at, px, a -> keyFace(keyInk, v, at, px, a, rules.sparks[(v - 1) % rules.sparks.size]) }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (g.log.canUndo && !finished) ({ back(false) }) else null, if (g.log.canRedo && !finished) ({ back(true) }) else null, buildList {
                            add(PuzzleTool(EraserIcon, "Erase", ready = !finished && picked?.let { !Latin.fixed(g, it) && g.cells[it] != 0 } == true) { wipe() })
                            add(PuzzleTool(Icons.Rounded.Edit, "Notes", active = pencil, ready = !finished) { pencil = !pencil; store.playTap() })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                            if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val view = LatinView(picked, if (sameOn || held != null) shown else 0, hint, wrong, { deal.value }, { wave.lift(it) }, { if (it == popped) pop.value else 1f }, { if (it == shaken) shake.value else 0f }, { glow.value }, happy, { joy.value }) { tap(it) }
            Box(Modifier.fillMaxSize().onSizeChanged { boardW = it.width.toFloat() }) { board(now, view, Modifier.fillMaxSize()) }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show mistakes", "A wrong number turns red", showWrong) { prefs.set("mistakes", it) }
            SwitchRow("Tidy my notes", "Writing a number clears it from its row and column notes", tidy) { prefs.set("tidy", it) }
            SwitchRow("Light up the same", "See every place a number already is", sameOn) { prefs.set("same", it) }
            if (endless) ChoiceRow("How hard?", "Starts a new puzzle", rules.grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) scope.launch { finished = true; next(rules.done(now), rules.points(now)) } }
            LookButton("Write all notes for me", Modifier.fillMaxWidth().padding(top = 6.dp), quiet = true, height = 48.dp) { if (!finished) { now = rules.allNotes(now); options = false; store.playClip("paper_swipe_brush.wav", gain = .6f) } }
        }
    }
}


private fun DrawScope.keyFace(ink: PuzzleInk, v: Int, at: Offset, px: Float, a: Float, dab: Color) {
    drawCircle(dab.copy(alpha = .28f * a), px * .4f, at + Offset(0f, px * .04f))
    with(ink) { word("$v", at, px * .62f, Look.Ink.copy(alpha = a), FontWeight.Black) }
}
