package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.graphics.PathEffect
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.Killer
import com.topgames.core.games.KillerState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.Sudoku
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

// Killer Sudoku: soft watercolour cages on cotton paper in a leather folder. The numbers in each cage add up to its sum.

@Composable
internal fun KillerGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<KillerState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cages.size == 81 && it.base.cells.size == 81 && it.sums.size == (it.cages.maxOrNull() ?: -1) + 1 }
        PreparePuzzle(session, saved, {
            if (endless) Killer.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 1)) else if (state.dailyModeActive) Killer.new(level, currentEpochDay().toInt() * 53 + 101, grade = 2) else Killer.new(level, levelSeed(level, 101))
        }) { KillerTable(game, state, store, prefs, endless, it) }
    }
}

@Composable
private fun KillerTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: KillerState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val showWrong = prefs.on("mistakes", true); val tidy = prefs.on("tidy", true); val sameOn = prefs.on("same", true); val helperOn = prefs.on("helper", true)
    var picked by remember(session) { mutableStateOf<Int?>(null) }; var held by remember(session) { mutableStateOf<Int?>(null) }; var pencil by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var popped by remember(session) { mutableStateOf(-1) }; val pop = remember(session) { Animatable(1f) }
    var shaken by remember(session) { mutableStateOf(-1) }; val shake = remember(session) { Animatable(0f) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    var happy by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; var waving by remember(session) { mutableStateOf<Job?>(null) }
    val ahead = remember(session) { PuzzleAhead<KillerState>(scope) }; var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    fun centre(i: Int) = KillerGeo(boardPx.width).centre(i)

    LaunchedEffect(session, now.cages) { deal.snapTo(0f); deal.animateTo(1f, tween(900, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(620)); glow.animateTo(.35f, tween(620)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val g = prefs.number("grade", 1); ahead.prepare(g) { Killer.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) } } }
    LaunchedEffect(session) { prepareNext() }
    suspend fun next(done: Int, points: Int) {
        val g = prefs.number("grade", 1); val fresh = ahead.take(g) { Killer.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        picked = null; held = null; hint = null; pencil = false; happy = emptySet(); now = fresh.copy(done = done, points = points); finished = false; store.playClip("paper_swipe_brush.wav", gain = .6f); prepareNext()
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; held = null; val from = picked ?: 40
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); happy = (0 until 81).toSet(); waving?.cancel()
            launch { wave.run(from, 9, step = .5f / 9) }
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .8f); repeat(3) { sparks.burst(centre(Random.nextInt(81)), KillerTone.washes[Random.nextInt(4)], boardPx.width / 9, 6, .8f) }; delay(120) }
            picked = null; delay(350)
            if (endless) { cheer = listOf("Solved!", "Lovely!", "Well done!", "Beautiful!").random(); val points = now.points + Killer.score(now); store.updateVaultBestScore(game, points); delay(1300); cheer = null; next(now.done + 1, points) }
            else { kept = false; store.recordVaultWin(game, Killer.score(now), "Level ${now.level} done!", Killer.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (Killer.won(now)) { delay(800); finish() } }

    fun after(before: KillerState, at: Int) {
        if (Killer.won(now)) { finish(); return }
        val cagesOf = Killer.cageCells(now.cages)
        fun right(s: KillerState, cells: List<Int>) = cells.all { Sudoku.value(s.base.cells[it]) == s.base.answer[it] }
        val groups = Killer.Size.units.map { it.toList() } + cagesOf
        val made = groups.filter { right(now, it) && !right(before, it) }
        if (made.isNotEmpty()) {
            val cells = made.flatten().toSet(); happy = happy + cells
            waving?.cancel(); waving = scope.launch { launch { wave.run(at, 9, cells) }; made.forEachIndexed { k, _ -> store.playClip("marimba_win_note.wav", (groups.count { right(now, it) } + k) % 12, .7f); delay(110) } }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        happy = happy.filter { Sudoku.value(now.base.cells[it]) == now.base.answer[it] }.toSet()
        if (Sudoku.full(now.base) && !showWrong) store.showToast("Something is not right yet. Tap Hint to see where.")
    }
    fun write(i: Int, v: Int, asNote: Boolean) {
        if (finished || Sudoku.fixed(now.base, i)) return
        val before = now
        if (asNote) { if (Sudoku.value(now.base.cells[i]) != 0) return; now = Killer.note(now, i, v); store.playClip("paper_pencil_tap.wav", 3, .45f); return }
        now = Killer.put(now, i, v, tidy); hint = null
        if (Sudoku.value(now.base.cells[i]) == 0) { store.playClip("eraser_swish.wav", gain = .6f); return }
        popped = i; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }
        if (showWrong && Sudoku.wrong(now.base, i)) { store.playClip("sugar_no.wav", gain = .7f); shaken = i; scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } }
        else { store.playClip("paper_pencil_tap.wav", gain = .85f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        if (held == v && Sudoku.left(now.base, v) <= 0) held = null
        after(before, i)
    }
    fun touchCell(i: Int) {
        if (finished) return
        val h = held; picked = i
        if (h == null) { store.playClip("wood_piece_lift.wav", gain = .35f); return }
        if (Sudoku.fixed(now.base, i)) { held = Sudoku.value(now.base.cells[i]); store.playTap() } else write(i, h, pencil)
    }
    fun touchNumber(v: Int, asNote: Boolean = pencil) {
        if (finished) return
        val i = picked
        if (held != null) { held = if (held == v) null else v; store.playTap(); return }
        if (i == null || Sudoku.fixed(now.base, i)) { held = v; picked = null; store.playTap() } else write(i, v, asNote)
    }
    fun wipe() { val i = picked ?: return; if (finished || Sudoku.fixed(now.base, i) || now.base.cells[i] == 0) return; now = Killer.wipe(now, i); hint = null; store.playClip("eraser_swish.wav", gain = .6f) }
    fun back(redo: Boolean) { if (finished) return; now = if (redo) Killer.redo(now) else Killer.undo(now); hint = null; store.playClip("paper_swipe_brush.wav", gain = .5f) }
    fun askHint() { if (finished) return; val h = Killer.hint(now) ?: return; held = null; hint = h; picked = h.at.singleOrNull() ?: picked; now = now.copy(base = now.base.copy(hints = now.base.hints + 1)); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() {
        val h = hint ?: return; hint = null; val before = now; now = Killer.follow(now, h, tidy); val at = h.at.first()
        if (h.put != 0) { picked = at; popped = at; scope.launch { pop.snapTo(.4f); pop.animateTo(1f, spring(dampingRatio = .48f, stiffness = 460f)) }; store.playClip("paper_pencil_tap.wav", gain = .85f) } else store.playClip("eraser_swish.wav", gain = .6f)
        after(before, at)
    }

    val shown = held ?: picked?.let { Sudoku.value(now.base.cells[it]) } ?: 0
    val wrong = remember(now, showWrong) { if (showWrong) (0 until 81).filter { Sudoku.wrong(now.base, it) }.toSet() else emptySet() }
    val trouble = remember(now.base.cells, showWrong) { if (showWrong) Killer.cageTrouble(now) else emptySet() }
    val tap by rememberUpdatedState(::touchCell)

    PuzzleRoom({ k, e ->
        val d = digitOf(k); val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            d != null && d in 1..9 -> { touchNumber(d, pencil != e.isShiftPressed); true }
            d == 0 || k == Key.Backspace || k == Key.Delete -> { wipe(); true }
            go != null -> { val p = picked ?: 40; picked = if (picked == null) p else (p / 9 + go.second).mod(9) * 9 + (p % 9 + go.first).mod(9); held = null; true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { if (now.base.log.canRedo) back(true); true }
            k == Key.Z && cmd -> { if (now.base.log.canUndo) back(false); true }
            k == Key.N -> { pencil = !pencil; true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || held != null) -> { hint = null; held = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { 1f }, side = if (low) 306.dp else 320.dp,
            top = { m, _ ->
                val filled = Sudoku.filled(now.base); val start = now.base.given.count { it != 0 }; val free = 81 - filled
                PuzzleTop(m, (if (endless) "Endless  ·  " else if (state.dailyModeActive) "Today's puzzle  ·  " else "Level ${now.level}  ·  ") + Killer.Grades[now.grade] + (if (endless && now.done > 0) "  ·  ${now.done} solved" else ""),
                    if (finished) "Solved!" else if (free == 1) "1 square to go" else "$free squares to go", (filled - start).toFloat() / (81 - start).coerceAtLeast(1), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else if ((hint?.put ?: 0) != 0) "Write it" else "Got it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (helperOn) KillerHelper(now, picked)
                        val keyInk = rememberPuzzleInk()
                        NumberPad(Modifier.fillMaxWidth(), 9, if (!wide) 9 else if (low) 5 else 3, if (low) 44.dp else if (wide) 60.dp else 54.dp, { Sudoku.left(now.base, it) }, held, pencil, !finished, { "$it" }, { held = if (held == it) null else it; picked = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playTap() }, { touchNumber(it) }) { v, at, px, a -> killerKey(keyInk, v, at, px, a) }
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.base.log.canUndo && !finished) ({ back(false) }) else null, if (now.base.log.canRedo && !finished) ({ back(true) }) else null, buildList {
                            add(PuzzleTool(EraserIcon, "Erase", ready = !finished && picked?.let { !Sudoku.fixed(now.base, it) && now.base.cells[it] != 0 } == true) { wipe() })
                            add(PuzzleTool(Icons.Rounded.Edit, "Notes", active = pencil, ready = !finished) { pencil = !pencil; store.playTap() })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                            if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            KillerBoard(KillerView(now, picked, if (sameOn || held != null) shown else 0, hint, wrong, trouble, { deal.value }, { wave.lift(it) }, { if (it == popped) pop.value else 1f }, { if (it == shaken) shake.value else 0f }, { glow.value }, happy),
                Modifier.fillMaxSize().semantics { contentDescription = killerSay(now, picked) }.pointerInput(session) {
                    boardPx = Size(size.width.toFloat(), size.height.toFloat())
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val g = KillerGeo(size.width.toFloat())
                        var last = g.at(down.position); val holding = held != null; tap(last)
                        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; val i = g.at(c.position); if (i != last && !holding) { last = i; tap(i) }; c.consume() }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        } }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show mistakes", "A wrong number turns red, and so does a cage that can't add up", showWrong) { prefs.set("mistakes", it) }
            SwitchRow("Tidy my notes", "Writing a number clears it from nearby notes", tidy) { prefs.set("tidy", it) }
            SwitchRow("Light up the same", "See every place a number already is", sameOn) { prefs.set("same", it) }
            SwitchRow("Cage helper", "Shows the ways the picked cage can add up", helperOn) { prefs.set("helper", it) }
            if (endless) ChoiceRow("How hard?", "Starts a new puzzle", Killer.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            LookButton("Write all notes for me", Modifier.fillMaxWidth().padding(top = 6.dp), quiet = true, height = 48.dp) { if (!finished) { now = Killer.allNotes(now); options = false; store.playClip("paper_swipe_brush.wav", gain = .6f) } }
        }
    }
}

/** The ways the picked square's cage can add up; ways that no longer fit are struck through. */
@Composable
private fun KillerHelper(s: KillerState, picked: Int?) {
    val cage = picked?.let { s.cages[it] }; val cells = cage?.let { Killer.cageCells(s.cages)[it] }
    val ways = remember(s.base.cells, s.base.ruled, cage) { cage?.let { Killer.helper(s, it) } ?: emptyList() }
    Surface(Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { contentDescription = if (cage == null) "Pick a square to see its cage's ways" else "Cage of ${cells!!.size} adding up to ${s.sums[cage]}: " + ways.filter { it.second }.joinToString("; ") { Killer.digits(it.first) } },
        shape = RoundedCornerShape(18.dp), color = Look.Cream, shadowElevation = 4.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cage == null) { Text("Pick a square to see its cage sums", color = Look.InkSoft, fontSize = 14.sp); return@Row }
            Text("${s.sums[cage]} in ${cells!!.size}", color = Look.Ink, fontWeight = FontWeight.Black, fontSize = 15.sp)
            for ((m, ok) in ways) Surface(shape = RoundedCornerShape(10.dp), color = if (ok) KillerTone.washes[0].copy(alpha = .55f) else Color.Transparent) {
                Text(Killer.digits(m), Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = if (ok) Look.Ink else Look.InkSoft.copy(alpha = .55f), fontSize = 14.sp, fontWeight = if (ok) FontWeight.Bold else FontWeight.Normal, textDecoration = if (ok) null else TextDecoration.LineThrough)
            }
        }
    }
}

private fun killerSay(s: KillerState, picked: Int?): String {
    val free = s.base.cells.count { Sudoku.value(it) == 0 }
    val here = picked?.let { i -> val v = Sudoku.value(s.base.cells[i]); val k = s.cages[i]; " Row ${i / 9 + 1}, column ${i % 9 + 1}: ${if (v == 0) "free" else "$v"}, in a cage of ${Killer.cageCells(s.cages)[k].size} adding up to ${s.sums[k]}." } ?: ""
    return "Killer Sudoku board, $free squares free.$here"
}

// ==================== THE BOARD ====================

private class KillerGeo(val w: Float) {
    val rim = w * .045f; val u = (w - 2 * rim) / 9; val o = Offset(rim, rim)
    fun centre(i: Int) = o + Offset((i % 9 + .5f) * u, (i / 9 + .5f) * u)
    fun at(p: Offset) = ((p.y - o.y) / u).toInt().coerceIn(0, 8) * 9 + ((p.x - o.x) / u).toInt().coerceIn(0, 8)
}

private object KillerTone {
    val paper get() = if (Look.dark) listOf(Color(0xFF2E2A33), Color(0xFF26222B)) else listOf(Color(0xFFFFFCF3), Color(0xFFF6F0E0))
    val leather get() = if (Look.dark) listOf(Color(0xFF4A2A22), Color(0xFF2E1813)) else listOf(Color(0xFF8B4A32), Color(0xFF5C2C1C))
    val gold = listOf(Color(0xFFFFE3A0), Color(0xFFD7A64A), Color(0xFF8C6424))
    val washes get() = if (Look.dark) listOf(Color(0xFF3F5A6E), Color(0xFF5E4A6E), Color(0xFF4E6A4E), Color(0xFF6E5A3E)) else listOf(Color(0xFFBFE0F2), Color(0xFFE3CDEB), Color(0xFFCBE8C4), Color(0xFFF6DDB5))
    val ink get() = if (Look.dark) Color(0xFFF2EADC) else Color(0xFF2C2433)
    val pen get() = if (Look.dark) Color(0xFF8CC4FF) else Color(0xFF2456A8)
    val red = Color(0xFFD8434F)
}

/** Four colours so that no two touching cages share one. */
private fun killerColours(cages: List<Int>): IntArray {
    val n = (cages.maxOrNull() ?: -1) + 1; val near = Array(n) { HashSet<Int>() }
    for (i in 0 until 81) for (j in listOf(i + 1, i + 9)) { if (j >= 81 || (j == i + 1 && i % 9 == 8)) continue; if (cages[i] != cages[j]) { near[cages[i]] += cages[j]; near[cages[j]] += cages[i] } }
    val out = IntArray(n) { -1 }
    for (k in (0 until n).sortedByDescending { near[it].size }) { val used = near[k].map { out[it] }.toSet(); out[k] = (0 until 8).first { it !in used } }
    return out
}

/** The leather folder, the paper, the cage washes and dotted outlines, the grid and the sums. Drawn once per puzzle and colour. */
private fun DrawScope.killerPaper(s: KillerState, ink: PuzzleInk, trouble: Set<Int>) {
    val g = KillerGeo(size.width); val u = g.u; val le = KillerTone.leather; val gd = KillerTone.gold
    drawRoundRect(Color.Black.copy(alpha = .16f), Offset(0f, g.rim * .25f), size, CornerRadius(g.rim * 1.2f))
    drawRoundRect(Brush.linearGradient(le, Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, CornerRadius(g.rim * 1.2f))
    val rnd = Random(5); for (k in 0 until 300) drawCircle(Color.Black.copy(alpha = .05f + rnd.nextFloat() * .05f), g.rim * (.04f + rnd.nextFloat() * .05f), Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height))
    // Gold tooling: a fine double line and corner dots.
    val inset = g.rim * .32f
    drawRoundRect(gd[1].copy(alpha = .85f), Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(g.rim * .8f), style = Stroke(g.rim * .06f))
    drawRoundRect(gd[0].copy(alpha = .5f), Offset(inset * 1.6f, inset * 1.6f), Size(size.width - 3.2f * inset, size.height - 3.2f * inset), CornerRadius(g.rim * .6f), style = Stroke(g.rim * .03f))
    val bed = Size(9 * u, 9 * u)
    drawRect(Color.Black.copy(alpha = .25f), g.o + Offset(0f, u * .04f), bed)
    drawRect(Brush.verticalGradient(KillerTone.paper, g.o.y, g.o.y + bed.height), g.o, bed)
    // Paper grain.
    for (k in 0 until 500) drawCircle((if (Look.dark) Color.White else Color(0xFF8A7A5A)).copy(alpha = .035f), u * (.02f + rnd.nextFloat() * .03f), g.o + Offset(rnd.nextFloat() * bed.width, rnd.nextFloat() * bed.height))
    val cagesOf = Killer.cageCells(s.cages); val colour = killerColours(s.cages); val washes = KillerTone.washes
    for (i in 0 until 81) {
        val k = s.cages[i]; val p = g.o + Offset(i % 9 * u, i / 9 * u); val wsh = washes[colour[k] % 4]
        drawRect(wsh.copy(alpha = if (Look.dark) .55f else .62f), p, Size(u, u))
        // A darker watercolour edge where the cage meets another.
        if (i % 9 == 0 || s.cages[i - 1] != k) drawRect(lerp(wsh, Color.Black, .12f).copy(alpha = .25f), p, Size(u * .08f, u))
        if (i < 9 || s.cages[i - 9] != k) drawRect(lerp(wsh, Color.Black, .12f).copy(alpha = .25f), p, Size(u, u * .08f))
    }
    // Grid: thin lines, thicker for the boxes.
    for (q in 0..9) { val t = if (q % 3 == 0) u * .045f else u * .012f; val c = KillerTone.ink.copy(alpha = if (q % 3 == 0) .75f else .28f)
        drawLine(c, g.o + Offset(q * u, 0f), g.o + Offset(q * u, bed.height), t); drawLine(c, g.o + Offset(0f, q * u), g.o + Offset(bed.width, q * u), t) }
    // Dotted cage outlines, set in from the grid lines.
    val ins = u * .1f; val dash = PathEffect.dashPathEffect(floatArrayOf(u * .07f, u * .06f)); val line = KillerTone.ink.copy(alpha = .7f)
    fun same(i: Int, dx: Int, dy: Int): Boolean { val x = i % 9 + dx; val y = i / 9 + dy; return x in 0..8 && y in 0..8 && s.cages[y * 9 + x] == s.cages[i] }
    for (i in 0 until 81) {
        val l = g.o.x + i % 9 * u; val t = g.o.y + i / 9 * u; val r = l + u; val b = t + u
        fun endH(dx: Int, dy: Int) = if (!same(i, dx, 0)) -ins else if (!same(i, dx, dy)) ins else 0f
        fun endV(dx: Int, dy: Int) = if (!same(i, 0, dy)) -ins else if (!same(i, dx, dy)) ins else 0f
        if (!same(i, 0, -1)) drawLine(line, Offset(l - endH(-1, -1), t + ins), Offset(r + endH(1, -1), t + ins), u * .025f, pathEffect = dash)
        if (!same(i, 0, 1)) drawLine(line, Offset(l - endH(-1, 1), b - ins), Offset(r + endH(1, 1), b - ins), u * .025f, pathEffect = dash)
        if (!same(i, -1, 0)) drawLine(line, Offset(l + ins, t - endV(-1, -1)), Offset(l + ins, b + endV(-1, 1)), u * .025f, pathEffect = dash)
        if (!same(i, 1, 0)) drawLine(line, Offset(r - ins, t - endV(1, -1)), Offset(r - ins, b + endV(1, 1)), u * .025f, pathEffect = dash)
    }
    // Sums in the top left corner of each cage, on a little patch of paper.
    for ((k, cells) in cagesOf.withIndex()) { val i = Killer.labelCell(cells); val p = g.o + Offset(i % 9 * u, i / 9 * u)
        val txt = "${s.sums[k]}"; val bw = u * (if (txt.length > 1) .36f else .24f)
        drawRoundRect(lerp(KillerTone.paper[0], washes[colour[k] % 4], .5f), p + Offset(u * .05f, u * .05f), Size(bw, u * .26f), CornerRadius(u * .06f))
        with(ink) { word(txt, p + Offset(u * .05f + bw / 2, u * .18f), u * .2f, if (k in trouble) KillerTone.red else KillerTone.ink, FontWeight.Black) } }
}

private class KillerView(
    val s: KillerState, val picked: Int?, val same: Int, val hint: LogicHint?, val wrong: Set<Int>, val trouble: Set<Int>, val deal: () -> Float, val lift: (Int) -> Float,
    val pop: (Int) -> Float, val shake: (Int) -> Float, val glow: () -> Float, val happy: Set<Int>
)

@Composable
private fun KillerBoard(v: KillerView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark, s.cages, v.trouble) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { killerPaper(s, ink, v.trouble) } }) { } }
    Canvas(modifier) {
        val g = KillerGeo(size.width); val u = g.u; val deal = v.deal(); val p = v.picked; val h = v.hint; val cagesOf = Killer.cageCells(s.cages)
        fun cell(i: Int) = g.o + Offset(i % 9 * u, i / 9 * u)
        // The picked square's row, column, box and cage.
        if (p != null) {
            for (i in Killer.Size.peers[p]) drawRect(KillerTone.pen.copy(alpha = .07f), cell(i), Size(u, u))
            for (i in cagesOf[s.cages[p]]) drawRect(KillerTone.pen.copy(alpha = .10f), cell(i), Size(u, u))
            drawRect(KillerTone.pen.copy(alpha = .22f), cell(p), Size(u, u)); drawRect(KillerTone.pen.copy(alpha = .8f), cell(p) + Offset(u * .03f, u * .03f), Size(u * .94f, u * .94f), style = Stroke(u * .05f))
        }
        if (v.same != 0) for (i in 0 until 81) if (Sudoku.value(s.base.cells[i]) == v.same) drawCircle(Color(0xFFFFD670).copy(alpha = .5f), u * .38f, cell(i) + Offset(u / 2, u / 2))
        if (h != null) {
            for (i in h.because) drawRect(Color(0xFFFFE08A).copy(alpha = .3f), cell(i), Size(u, u))
            for (i in h.at) { drawRect(Color(if (h.wrong) 0xFFFF9C9C else 0xFFFFD670).copy(alpha = .35f + .4f * v.glow()), cell(i), Size(u, u)); drawRect(Color.White.copy(alpha = .8f * v.glow()), cell(i) + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), style = Stroke(u * .05f)) }
        }
        for (i in 0 until 81) {
            val c = cell(i) + Offset(u / 2, u / 2); val raw = s.base.cells[i]; val value = Sudoku.value(raw); val enter = smooth(deal, (i % 9 + i / 9) * .02f, .35f + (i % 9 + i / 9) * .02f)
            if (enter <= 0f) continue
            val lift = v.lift(i); val shake = v.shake(i) * kotlin.math.sin(v.shake(i) * 30f) * u * .08f
            if (value != 0) {
                val given = Sudoku.fixed(s.base, i); val col = when { i in v.wrong -> KillerTone.red; given -> KillerTone.ink; else -> KillerTone.pen }
                val k = v.pop(i); val px = u * .58f * (if (k < 1f) .7f + .3f * k else 1f) * enter
                translate(shake, -lift * u * .25f + u * .05f) { with(ink) { word("$value", c, px, col, if (given) FontWeight.Black else FontWeight.Bold) } }
                if (i in v.happy) drawCircle(Color(0xFFFFE08A).copy(alpha = .25f * lift), u * .4f, c)
            } else if (raw != 0) {
                val notes = Sudoku.notes(raw); val struck = h?.strike?.get(i) ?: 0
                for (d in 0 until 9) if (notes and (1 shl d) != 0) { val at = cell(i) + Offset(u * (.24f + .26f * (d % 3)), u * (.3f + .25f * (d / 3)))
                    with(ink) { word("${d + 1}", at, u * .2f, if (struck and (1 shl d) != 0) KillerTone.red else KillerTone.ink.copy(alpha = .7f), FontWeight.Bold) }
                    if (struck and (1 shl d) != 0) drawLine(KillerTone.red, at - Offset(u * .07f, -u * .07f), at + Offset(u * .07f, -u * .07f), u * .025f, StrokeCap.Round) }
            }
            if (h != null && h.put != 0 && i in h.at && value == 0) with(ink) { word("${h.put}", c, u * .5f, KillerTone.pen.copy(alpha = .3f + .4f * v.glow()), FontWeight.Bold) }
        }
    }
}

private fun DrawScope.killerKey(ink: PuzzleInk, v: Int, at: Offset, px: Float, a: Float) {
    // A small watercolour dab under the number.
    drawCircle(KillerTone.washes[(v - 1) % 4].copy(alpha = .55f * a), px * .42f, at + Offset(0f, px * .05f))
    with(ink) { word("$v", at, px * .62f, Look.Ink.copy(alpha = a), FontWeight.Black) }
}

// ==================== COVER AND GUIDE ====================

/** A small 4 by 4 corner of a Killer grid for pictures: cage of each square, sums, numbers shown. */
private class KillerMini(val cages: List<Int>, val sums: List<Int>, val values: List<Int>)
private val KillerCoverMini = KillerMini(listOf(0, 0, 1, 2, 3, 0, 1, 2, 3, 4, 4, 5, 6, 6, 4, 5), listOf(15, 10, 7, 9, 13, 11, 8), listOf(6, 0, 3, 0, 0, 9, 7, 0, 5, 0, 0, 0, 0, 0, 0, 2))

private fun DrawScope.killerMiniDraw(m: KillerMini, box: Size, o: Offset, ink: PuzzleInk, values: List<Int> = m.values, glowAt: Set<Int> = emptySet(), glow: Float = 0f) = translate(o.x, o.y) {
    val n = 4; val rim = box.width * .06f; val u = (box.width - 2 * rim) / n; val og = Offset(rim, rim)
    drawRoundRect(Color.Black.copy(alpha = .16f), Offset(0f, rim * .25f), box, CornerRadius(rim * 1.2f))
    drawRoundRect(Brush.linearGradient(KillerTone.leather, Offset.Zero, Offset(box.width, box.height)), Offset.Zero, box, CornerRadius(rim * 1.2f))
    drawRoundRect(KillerTone.gold[1], Offset(rim * .35f, rim * .35f), Size(box.width - rim * .7f, box.height - rim * .7f), CornerRadius(rim), style = Stroke(rim * .08f))
    drawRect(Brush.verticalGradient(KillerTone.paper, og.y, og.y + n * u), og, Size(n * u, n * u))
    val wash = KillerTone.washes; val dash = PathEffect.dashPathEffect(floatArrayOf(u * .07f, u * .06f)); val ins = u * .1f
    for (i in 0 until n * n) { val p = og + Offset(i % n * u, i / n * u); drawRect(wash[m.cages[i] % 4].copy(alpha = .62f), p, Size(u, u)); if (i in glowAt) drawRect(Color(0xFFFFD670).copy(alpha = .3f + .4f * glow), p, Size(u, u)) }
    for (q in 0..n) { drawLine(KillerTone.ink.copy(alpha = .3f), og + Offset(q * u, 0f), og + Offset(q * u, n * u), u * .015f); drawLine(KillerTone.ink.copy(alpha = .3f), og + Offset(0f, q * u), og + Offset(n * u, q * u), u * .015f) }
    fun same(i: Int, dx: Int, dy: Int): Boolean { val x = i % n + dx; val y = i / n + dy; return x in 0 until n && y in 0 until n && m.cages[y * n + x] == m.cages[i] }
    for (i in 0 until n * n) { val l = og.x + i % n * u; val t = og.y + i / n * u
        if (!same(i, 0, -1)) drawLine(KillerTone.ink, Offset(l + ins, t + ins), Offset(l + u - ins, t + ins), u * .025f, pathEffect = dash)
        if (!same(i, 0, 1)) drawLine(KillerTone.ink, Offset(l + ins, t + u - ins), Offset(l + u - ins, t + u - ins), u * .025f, pathEffect = dash)
        if (!same(i, -1, 0)) drawLine(KillerTone.ink, Offset(l + ins, t + ins), Offset(l + ins, t + u - ins), u * .025f, pathEffect = dash)
        if (!same(i, 1, 0)) drawLine(KillerTone.ink, Offset(l + u - ins, t + ins), Offset(l + u - ins, t + u - ins), u * .025f, pathEffect = dash) }
    val seen = HashSet<Int>()
    for (i in 0 until n * n) { val k = m.cages[i]; if (!seen.add(k)) continue; val p = og + Offset(i % n * u, i / n * u); with(ink) { word("${m.sums[k]}", p + Offset(u * .22f, u * .2f), u * .2f, KillerTone.ink, FontWeight.Black) } }
    for (i in 0 until n * n) if (values[i] != 0) with(ink) { word("${values[i]}", og + Offset((i % n + .5f) * u, (i / n + .55f) * u), u * .55f, if (m.values[i] != 0) KillerTone.ink else KillerTone.pen, FontWeight.Bold) }
}
private fun DrawScope.killerBox(): Pair<Size, Offset> { val w = minOf(size.width * .7f, size.height * .66f); return Size(w, w) to Offset((size.width - w) / 2, size.height * .06f + (size.height * .66f - w) / 2) }
private fun DrawScope.killerCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .36f, size.height * .06f), Size(size.width * .72f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .052f, Look.Ink, FontWeight.Black) } }

internal val KillerCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val w = minOf(size.width, size.height) * .86f; killerMiniDraw(KillerCoverMini, Size(w, w), Offset((size.width - w) / 2, (size.height - w) / 2), PuzzleInk(m))
}

internal val KillerGuide = listOf(
    GuidePage("Cages add up", "Each dotted cage shows a sum. The numbers inside add up to it and never repeat.", 4f) { t, m ->
        val (box, o) = killerBox(); val vals = KillerCoverMini.values.toMutableList(); if (t > 1.4f) vals[1] = 0
        killerMiniDraw(KillerCoverMini, box, o, PuzzleInk(m), glowAt = setOf(0, 1, 5), glow = .5f + .5f * kotlin.math.sin(t * 3f)); killerCaption(PuzzleInk(m), "6 + 9 + ? = 15")
    },
    GuidePage("Sudoku rules too", "Every row, column and 3 by 3 box still holds 1 to 9 once each.", 3.6f) { t, m ->
        val (box, o) = killerBox(); val row = ((t / 1.2f).toInt() % 3).let { r -> (0 until 4).map { r * 4 + it }.toSet() }
        killerMiniDraw(KillerCoverMini, box, o, PuzzleInk(m), glowAt = row, glow = .6f); killerCaption(PuzzleInk(m), "no number twice in a row")
    },
    GuidePage("Ask the cage helper", "Pick a square and the helper lists every way its cage can add up. Ways that can't work are struck out.", 4f) { t, m ->
        val (box, o) = killerBox(); killerMiniDraw(KillerCoverMini, box, o, PuzzleInk(m), glowAt = setOf(2, 6), glow = .6f); killerCaption(PuzzleInk(m), "10 in 2:  1 9 · 2 8 · 3 7 · 4 6")
    },
    GuidePage("Hints show the way", "Stuck? A hint shows the next step and says why, from easy sums to the rule of 45.", 3.6f) { t, m ->
        val (box, o) = killerBox(); val vals = KillerCoverMini.values.toMutableList(); if (t > 1.6f) vals[1] = 0
        killerMiniDraw(KillerCoverMini, box, o, PuzzleInk(m), glowAt = setOf(1), glow = .5f + .5f * kotlin.math.sin(t * 3f))
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) logic4ParStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
