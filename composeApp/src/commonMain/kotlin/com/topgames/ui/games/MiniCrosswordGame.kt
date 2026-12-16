package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.MiniCrossword
import com.topgames.core.games.MiniHint
import com.topgames.core.games.MiniState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

// Mini Crossword: a five by five grid printed on the morning paper, with a pencil-yellow cursor and a sky-blue answer bar.

@Composable
internal fun MiniCrosswordGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("minis", "clues") {
    val daily = state.dailyModeActive; val endless = !daily && game.id in state.config.endlessGames
    key(endless, daily) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<MiniState>(store, game.id, session) { it.endless == endless && it.daily == daily && (endless || daily || it.level == level) && it.grid.length == 25 && it.typed.length == 25 }
        val first = remember(session) {
            saved ?: when { daily -> MiniCrossword.daily(currentEpochDay()); endless -> MiniCrossword.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)); else -> MiniCrossword.new(level) }
        }
        MiniTable(game, state, store, prefs, endless, first)
    }
}

private class MiniColours {
    val dark = Look.dark
    val paper = if (dark) Color(0xFF2B2740) else Color(0xFFFBF7EE)
    val cell = if (dark) Color(0xFF3A3556) else Color.White
    val block = if (dark) Color(0xFF15121F) else Color(0xFF23202E)
    val line = if (dark) Color(0xFF15121F) else Color(0xFF2B2838)
    val word = if (dark) Color(0xFF3B5D86) else Color(0xFFCFE6FA)
    val cursor = if (dark) Color(0xFFB38A1E) else Color(0xFFFFD75E)
    val ink = if (dark) Color(0xFFF4EEDF) else Color(0xFF1F1C2B)
    val given = if (dark) Color(0xFF8EC3FF) else Color(0xFF2A6FC9)
    val wrong = Color(0xFFE0483E)
    val number = if (dark) Color(0xFFC9C0E0) else Color(0xFF4B4660)
}

@Composable
private fun MiniTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: MiniState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<MiniHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var reveal by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val pop = remember(session) { Animatable(1f) }; var popAt by remember(session) { mutableStateOf(-1) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }; val shine = remember(session) { Animatable(0f) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val colours = MiniColours(); val ink = rememberPuzzleInk()
    LaunchedEffect(session) { deal.animateTo(1f, tween(650, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(600)); glow.animateTo(.3f, tween(600)) } else glow.snapTo(0f) }
    // The clock runs while the grid is open and unsolved.
    LaunchedEffect(session, finished) { while (isActive && !finished && !MiniCrossword.solved(now)) { delay(1000); if (!finished && !MiniCrossword.solved(now) && !options && !reveal) now = now.copy(seconds = now.seconds + 1) } }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1600); note = null } }
    fun centre(cell: Int): Offset { val g = miniGeometry(boardPx); return Offset(g.left + (cell % 5 + .5f) * g.step, g.top + (cell / 5 + .5f) * g.step) }

    suspend fun next() {
        val old = now; deal.animateTo(0f, tween(260))
        now = MiniCrossword.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE), old.puzzle).copy(streak = old.streak, done = old.done, points = old.points)
        hint = null; cheer = null; finished = false; shine.snapTo(0f); store.playClip("paper_swipe_brush.wav", gain = .5f)
        deal.animateTo(1f, tween(650, easing = LinearEasing))
    }

    fun finish() {
        if (finished) return
        finished = true; hint = null
        if (!now.settled) {
            prefs.set("solved", prefs.number("solved", 0) + 1); if (MiniCrossword.helped(now) == 0) { val b = prefs.number("bestTime", 0); if (b == 0 || now.seconds < b) prefs.set("bestTime", now.seconds) }
            now = if (endless) now.copy(settled = true, done = now.done + 1, streak = now.streak + 1, points = now.points + MiniCrossword.score(now)) else now.copy(settled = true)
        }
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = MiniCrossword.praise(now)
            launch { shine.animateTo(1f, tween(900)) }
            launch { wave.run(0, 5, (0 until 25).filter { now.grid[it] != '#' }.toSet(), .05f) }
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .7f); sparks.burst(centre(k * 6), listOf(colours.cursor, Color(0xFF8CC8F5), Color.White)[k % 3], miniGeometry(boardPx).step, 8, .9f); delay(100) }
            delay(700)
            when {
                endless -> { store.updateVaultBestScore(game, now.done * 100 + now.points / 20); delay(1400); next() }
                now.daily -> store.recordVaultWin(game, MiniCrossword.score(now), "Today's grid in ${MiniCrossword.clock(now.seconds)}!", MiniCrossword.stars(now))
                else -> { kept = false; store.recordVaultWin(game, MiniCrossword.score(now), "${MiniCrossword.praise(now)} ${MiniCrossword.clock(now.seconds)}", MiniCrossword.stars(now)) }
            }
        }
    }
    LaunchedEffect(session) { if (MiniCrossword.solved(now) && !(now.daily && now.settled)) { delay(700); finish() } }

    fun afterWrite() {
        if (MiniCrossword.solved(now)) finish()
        else if (MiniCrossword.full(now)) { say("Not quite. Check finds the wrong squares"); store.playClip("word_no.wav", gain = .45f) }
    }
    fun letter(c: Char) {
        if (finished) return
        val at = now.cursor; now = MiniCrossword.type(now, c); popAt = at
        scope.launch { pop.snapTo(.6f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 700f)) }
        store.playClip("word_key.wav", gain = .55f); if (hint?.cell == at) hint = null; afterWrite()
    }
    fun back() { if (finished) return; now = MiniCrossword.back(now); store.playClip("word_back.wav", gain = .45f) }
    fun tapCell(cell: Int) { if (finished) return; val before = now; now = MiniCrossword.tap(now, cell); if (now != before) store.playClip("word_tile_set.wav", gain = .35f) }
    fun step(k: Int) { if (finished) return; now = MiniCrossword.nextEntry(now, k); store.playClip("word_tile_set.wav", gain = .35f) }
    fun check() {
        if (finished) return; now = MiniCrossword.check(now)
        if (now.wrong.isEmpty()) { say(if (MiniCrossword.full(now)) "All right" else "No mistakes so far"); store.playClip("word_found_1.wav", gain = .5f) }
        else { say("${now.wrong.size} square${if (now.wrong.size == 1) " is" else "s are"} wrong"); store.playClip("word_no.wav", gain = .5f) }
    }
    fun doReveal(what: Int) { reveal = false; if (finished) return; now = when (what) { 0 -> MiniCrossword.revealCell(now); 1 -> MiniCrossword.revealEntry(now); else -> MiniCrossword.revealAll(now) }; store.playClip("word_tile_set.wav", gain = .6f); afterWrite() }
    fun askHint() { if (finished) return; hint = MiniCrossword.hint(now) ?: return; store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; now = MiniCrossword.follow(now, h); popAt = h.cell; scope.launch { pop.snapTo(.6f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 700f)) }; store.playClip("word_tile_set.wav", gain = .6f); afterWrite() }

    val entry = MiniCrossword.entryAt(now)
    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options || reveal -> false
            c != null -> { letter(c); true }
            k == Key.Backspace || k == Key.Delete -> { back(); true }
            k == Key.Enter || k == Key.NumPadEnter || k == Key.Tab -> { step(1); true }
            k == Key.Spacebar -> { tapCell(now.cursor); true }
            k == Key.DirectionRight || k == Key.DirectionLeft || k == Key.DirectionUp || k == Key.DirectionDown -> {
                val d = when (k) { Key.DirectionRight -> 1; Key.DirectionLeft -> -1; Key.DirectionUp -> -5; else -> 5 }
                now = miniArrow(now, d); true
            }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 330.dp else 380.dp,
            top = { m, _ ->
                val title = (if (endless) "Endless  ·  ${MiniCrossword.Grades[now.grade]}" else if (now.daily) "Today's mini" else "Level ${now.level}") + (if (endless && now.done > 0) "  ·  ${now.done} solved" else "")
                val filled = (0 until 25).count { now.grid[it] != '#' && now.typed[it] != ' ' }; val open = (0 until 25).count { now.grid[it] != '#' }
                PuzzleTop(m, title, if (MiniCrossword.solved(now)) "Solved in ${MiniCrossword.clock(now.seconds)}" else MiniCrossword.clock(now.seconds), filled / open.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.fix == true) "Clear it" else "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 8.dp)) {
                        MiniClueBar(entry?.label ?: "", entry?.clue ?: "", low || short, { step(-1) }, { step(1) }) { if (entry != null) tapCell(now.cursor) }
                        WordKeyboard(Modifier.fillMaxWidth().height(if (low) 112.dp else if (short) 124.dp else if (wide) 146.dp else 156.dp), WordKeyLook(colours.cell, if (Look.dark) Color(0xFF15121F) else Color(0xFFCFC6B4), colours.ink, if (Look.dark) Color(0xFF4A4468) else Color(0xFFE8E0CF), colours.ink) { null }, "Next", !finished, ::letter, { step(1) }, ::back)
                        val ready = !finished
                        val list = listOf(
                            PuzzleTool(Icons.Rounded.TaskAlt, "Check", ready = ready) { check() },
                            PuzzleTool(Icons.Rounded.Visibility, "Reveal", ready = ready) { reveal = true; store.playTap() },
                            PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = ready) { askHint() },
                            PuzzleTool(if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today") { store.playTap(); store.openVaultGame(game, !now.daily) },
                        ) + (if (!now.daily) listOf(endlessTool(store, game.id, endless, true)) else emptyList())
                        if (low || short) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) { list.forEach { RoundTool(it) } }
                        else ToolGrid(Modifier.fillMaxWidth(), false, *list.map { t -> @Composable { md: Modifier -> ToolTile(md, t.icon, t.label, ready = t.ready, onClick = t.onClick) } }.toTypedArray())
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = miniWords(now) }
                    .pointerInput(session) { detectTapGestures { p -> val g = miniGeometry(Size(size.width.toFloat(), size.height.toFloat())); val c = ((p.x - g.left) / g.step).toInt(); val r = ((p.y - g.top) / g.step).toInt(); if (c in 0..4 && r in 0..4 && p.x >= g.left && p.y >= g.top) tapCell(r * 5 + c) } }) {
                    drawMiniBoard(ink, colours, miniGeometry(size), now, entry?.cells ?: emptyList(), popAt, pop.value, deal.value, hint, glow.value, wave, shine.value, !finished)
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(reveal, "Reveal", { reveal = false }) {
            Text("Shown letters turn blue. A clean solve has none.", color = Look.InkSoft, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            LookButton("This square", Modifier.fillMaxWidth(), quiet = true) { doReveal(0) }
            LookButton("This answer", Modifier.fillMaxWidth(), quiet = true) { doReveal(1) }
            LookButton("The whole grid", Modifier.fillMaxWidth()) { doReveal(2) }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Which grids?", "Starts a new grid", MiniCrossword.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; scope.launch { next() } } }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                val best = prefs.number("bestTime", 0)
                for ((v, label) in listOf("${prefs.number("solved", 0)}" to "Solved", (if (best == 0) "-" else MiniCrossword.clock(best)) to "Best clean time")) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black); Text(label, fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                }
            }
        }
    } }
}

/** The arrow keys walk the cursor over black squares to the next open one. */
private fun miniArrow(s: MiniState, d: Int): MiniState {
    var i = s.cursor
    repeat(5) {
        val n = i + d; if (n !in 0..24 || (d == 1 && n % 5 == 0) || (d == -1 && i % 5 == 0)) return s
        i = n
        if (s.grid[i] != '#') { val t = s.copy(cursor = i, across = d == 1 || d == -1); return if (MiniCrossword.entries(t.grid).any { it.across == t.across && i in it.cells }) t else t.copy(across = !t.across) }
    }
    return s
}

/** The clue for the answer the cursor is in, with arrows to step through the answers. A tap turns the direction. */
@Composable
private fun MiniClueBar(label: String, clue: String, low: Boolean, onBack: () -> Unit, onNext: () -> Unit, onTurn: () -> Unit) {
    Surface(Modifier.fillMaxWidth().height(if (low) 48.dp else 58.dp), shape = RoundedCornerShape(18.dp), color = if (Look.dark) Color(0xFF3B5D86) else Color(0xFFCFE6FA), contentColor = if (Look.dark) Color.White else Color(0xFF1F1C2B), shadowElevation = 4.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clickable(onClick = onBack).semantics { contentDescription = "Previous clue" }, contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, Modifier.size(28.dp)) }
            Column(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onTurn).semantics { contentDescription = "$label. $clue" }, verticalArrangement = Arrangement.Center) {
                Text(label, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
                Text(clue, fontSize = if (low) 15.sp else 17.sp, lineHeight = if (low) 18.sp else 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(48.dp).clickable(onClick = onNext).semantics { contentDescription = "Next clue" }, contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(28.dp)) }
        }
    }
}

private fun miniWords(s: MiniState): String {
    val all = MiniCrossword.entries(s.grid)
    return "Mini Crossword. " + all.joinToString(". ") { e -> "${e.label}, ${e.clue}: " + e.cells.joinToString("") { c -> if (s.typed[c] == ' ') "blank " else "${s.typed[c].uppercaseChar()} " }.trim() }
}

// ==================== THE GRID ====================

private class MiniGeometry(val left: Float, val top: Float, val step: Float, val frame: Float)
private fun miniGeometry(area: Size): MiniGeometry { val frame = minOf(area.width, area.height) * .05f; val step = (minOf(area.width, area.height) - frame * 2) / 5f; return MiniGeometry((area.width - step * 5) / 2, (area.height - step * 5) / 2, step, frame) }

/** The grid on a sheet of newsprint, folded at the corner, with a pencil lying along the edge. */
private fun DrawScope.drawMiniBoard(ink: PuzzleInk, c: MiniColours, g: MiniGeometry, s: MiniState, word: List<Int>, popAt: Int, pop: Float, deal: Float, hint: MiniHint?, glow: Float, wave: BoardWave, shine: Float, live: Boolean) {
    val w = g.step * 5; val sheet = Offset(g.left - g.frame, g.top - g.frame); val ss = Size(w + g.frame * 2, w + g.frame * 2)
    drawRoundRect(Color.Black.copy(alpha = .18f), sheet + Offset(g.frame * .15f, g.frame * .3f), ss, CornerRadius(g.frame * .4f))
    drawRoundRect(c.paper, sheet, ss, CornerRadius(g.frame * .4f))
    // A few faint lines of print around the edge, as on a newspaper page.
    for (k in 0 until 3) { val y = sheet.y + g.frame * (.28f + k * .22f); drawLine(c.number.copy(alpha = .18f), Offset(sheet.x + g.frame, y), Offset(sheet.x + ss.width * (if (k == 2) .55f else .92f), y), g.frame * .07f) }
    val fold = g.frame * 1.6f; val corner = Offset(sheet.x + ss.width, sheet.y + ss.height)
    drawPath(Path().apply { moveTo(corner.x - fold, corner.y); lineTo(corner.x, corner.y - fold); lineTo(corner.x - fold, corner.y - fold); close() }, lerp(c.paper, Color.Black, .12f))
    drawRect(c.line, Offset(g.left - g.step * .03f, g.top - g.step * .03f), Size(w + g.step * .06f, w + g.step * .06f))
    val numbers = MiniCrossword.numbers(s.grid)
    for (i in 0 until 25) {
        val col = i % 5; val row = i / 5; val k = ((deal - (col + row) * .05f) / .5f).coerceIn(0f, 1f); val o = Offset(g.left + col * g.step, g.top + row * g.step)
        val ctr = o + Offset(g.step / 2, g.step / 2); val lift = wave.lift(i)
        if (s.grid[i] == '#') { drawRect(c.block, o, Size(g.step, g.step)); drawRect(Color.White.copy(alpha = .04f), o + Offset(g.step * .1f, g.step * .1f), Size(g.step * .8f, g.step * .8f), style = Stroke(g.step * .02f)); continue }
        val bg = when { i == s.cursor && live -> c.cursor; i in word && live -> c.word; else -> c.cell }
        drawRect(lerp(c.cell, bg, k), o + Offset(g.step * .02f, g.step * .02f), Size(g.step * .96f, g.step * .96f))
        if (shine > 0f) drawRect(Color(0xFFFFE8A0).copy(alpha = (1f - kotlin.math.abs(shine * 9f - (col + row) - 1f) / 2.5f).coerceIn(0f, .55f)), o, Size(g.step, g.step))
        if (hint != null && hint.cell == i) drawRect(Look.Honey.copy(alpha = .4f + .5f * glow), o + Offset(g.step * .06f, g.step * .06f), Size(g.step * .88f, g.step * .88f), style = Stroke(g.step * .07f))
        numbers[i]?.let { n -> with(ink) { word("$n", o + Offset(g.step * .17f, g.step * .18f), g.step * .21f, c.number, FontWeight.Bold) } }
        val ch = s.typed[i]
        if (ch != ' ') { val sc = if (i == popAt) pop else 1f
            translate(0f, -lift * g.step * .3f) { scale(sc, sc, ctr) { with(ink) { word(ch.uppercase(), ctr + Offset(0f, g.step * .07f), g.step * .56f, if (i in s.given) c.given else c.ink, FontWeight.Black) } } }
            if (i in s.given) drawPath(Path().apply { moveTo(o.x + g.step, o.y); lineTo(o.x + g.step, o.y + g.step * .26f); lineTo(o.x + g.step * .74f, o.y); close() }, c.given)
            if (i in s.wrong) drawLine(c.wrong, o + Offset(g.step * .16f, g.step * .84f), o + Offset(g.step * .84f, g.step * .16f), g.step * .07f)
        }
    }
    for (k in 0..5) { drawLine(c.line, Offset(g.left + k * g.step, g.top), Offset(g.left + k * g.step, g.top + w), g.step * .03f); drawLine(c.line, Offset(g.left, g.top + k * g.step), Offset(g.left + w, g.top + k * g.step), g.step * .03f) }
}

// ==================== COVER AND GUIDE ====================

private const val MiniSample = "##mop" + "##owe" + "adult" + "was##" + "eye##"

private fun DrawScope.miniSampleBoard(ink: PuzzleInk, w: Float, at: Offset, typed: String, cursor: Int = 7, across: Boolean = true, given: Set<Int> = emptySet(), live: Boolean = true) {
    val s = MiniState(0, MiniSample, typed = typed, cursor = cursor, across = across, given = given)
    val word = MiniCrossword.entries(MiniSample).let { all -> (all.firstOrNull { it.across == across && cursor in it.cells } ?: all.first()).cells }
    translate(at.x, at.y) { drawMiniBoard(ink, MiniColours(), miniGeometry(Size(w, w)), s, word, -1, 1f, 1f, null, 0f, BoardWave(), 0f, live) }
}
private fun miniTyped(letters: Int): String { var n = 0; return MiniSample.map { if (it == '#') '#' else if (n++ < letters) it else ' ' }.joinToString("") }

internal val MiniCrosswordCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = minOf(size.width * .62f, size.height * .86f)
    miniSampleBoard(ink, w, Offset((size.width - w) / 2, (size.height - w) / 2), miniTyped(13), 8, true)
}

internal val MiniCrosswordGuide = listOf(
    GuidePage("Five squares across", "Tap a square and type. The blue bar shows the answer you are in, and its clue sits above the keys.", 4.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .7f, size.height * .66f); val at = Offset((size.width - w) / 2, size.height * .05f)
        val n = ((t - .6f) / .5f).toInt().coerceIn(0, 3); val typed = miniTyped(3).toCharArray(); for (k in 0 until n) typed[7 + k] = "owe"[k]
        miniSampleBoard(ink, w, at, String(typed), (7 + n).coerceAtMost(9))
        val bar = Offset(size.width * .08f, size.height * .78f); drawRoundRect(Color(0xFFCFE6FA), bar, Size(size.width * .84f, size.height * .13f), CornerRadius(size.height * .04f))
        with(ink) { word("4 Across:  Be in debt", Offset(size.width / 2, bar.y + size.height * .065f), size.height * .05f, Color(0xFF1F1C2B), FontWeight.Black) }
    },
    GuidePage("Turn with a tap", "Tap the yellow square again to switch between across and down. Next jumps to the next clue.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .7f, size.height * .66f); val at = Offset((size.width - w) / 2, size.height * .05f)
        val down = (t % 2.6f) > 1.3f; miniSampleBoard(ink, w, at, miniTyped(13), 8, !down)
        val g = miniGeometry(Size(w, w)); drawFinger(at + Offset(g.left + 3.6f * g.step, g.top + 1.75f * g.step), size.width * .11f, 1f, (t % 1.3f) < .2f)
    },
    GuidePage("Check or reveal", "Check marks wrong squares with a red line. Reveal shows a square, an answer or the grid, in blue.", 4.2f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .7f, size.height * .66f); val at = Offset((size.width - w) / 2, size.height * .05f)
        val typed = miniTyped(13).toCharArray(); typed[11] = 'e'
        val s = MiniState(0, MiniSample, typed = String(typed), cursor = 11, wrong = if (t > 1.2f) setOf(11) else emptySet(), given = if (t > 2.6f) setOf(13) else emptySet())
        val shown = if (t > 2.6f) String(typed).let { it.substring(0, 13) + MiniSample[13] + it.substring(14) } else String(typed)
        translate(at.x, at.y) { drawMiniBoard(ink, MiniColours(), miniGeometry(Size(w, w)), s.copy(typed = shown), emptyList(), -1, 1f, 1f, null, 0f, BoardWave(), 0f, false) }
    },
    GuidePage("Beat the clock", "The clock runs while you solve. A clean solve with no help earns three stars. Try today's mini or keep going in Endless.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .6f, size.height * .56f); val at = Offset((size.width - w) / 2, size.height * .05f)
        miniSampleBoard(ink, w, at, miniTyped(16), 0, true, live = false)
        val c = Offset(size.width / 2, size.height * .80f); val r = size.height * .1f
        drawCircle(Look.Cream, r, c); drawCircle(Look.Ink, r, c, style = Stroke(r * .1f))
        val a = t / 3.6f * 2 * kotlin.math.PI.toFloat(); drawLine(Look.Ink, c, c + Offset(kotlin.math.sin(a) * r * .7f, -kotlin.math.cos(a) * r * .7f), r * .1f)
        drawLine(Look.Ink, c, c + Offset(0f, -r * .45f), r * .12f)
    }
)
