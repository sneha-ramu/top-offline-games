package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.WordLadder
import com.topgames.core.games.WordLadderState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Word Ladder: a wooden ladder against a sky at dusk. Each rung is a word; a little climber goes up as you change one letter at a time.

@Composable
internal fun WordLadderGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<WordLadderState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.rungs.isNotEmpty() && it.rungs[0] == it.start && it.start.length == it.goal.length }
        PreparePuzzle(session, saved, { if (endless) WordLadder.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)) else WordLadder.new(level) }) { first -> WordLadderTable(game, state, store, prefs, endless, first) }
    }
}

/** The rows shown, bottom up: a window of the climb, the editing row, empty rungs up to par, and the goal at the top. */
private class LadderLayout(val area: Size, val s: WordLadderState) {
    val climbed = s.rungs.size; val won = WordLadder.won(s)
    /** Rows below the goal: the words, the editing row and empty rungs still to par. */
    val below = if (won) climbed - 1 else maxOf(climbed + 1, s.par)
    val shown = minOf(below, 8); val skip = below - shown
    val rows = shown + 1
    val rowH = area.height / (rows + .25f)
    val n = s.start.length
    val tile = minOf(rowH * .74f, area.width * .62f / n)
    fun y(row: Int) = area.height - rowH * (row - skip + .62f)
    fun x(k: Int) = area.width / 2 + (k - (n - 1) / 2f) * tile * 1.08f
    val goalY get() = area.height - rowH * (rows - 1 + .62f)
    val editRow = if (won) -1 else climbed
}

@Composable
private fun WordLadderTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: WordLadderState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(WordLadder.won(first)) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var cursor by remember(session) { mutableStateOf(0) }
    var hint by remember(session) { mutableStateOf<WordLadder.Hint?>(null) }; var options by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val rise = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val climb = remember(session) { Animatable(first.rungs.size - 1f) }
    val wave = remember(session) { Animatable(0f) }; var wrong by remember(session) { mutableStateOf<String?>(null) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(700)); glow.animateTo(0f, tween(700)) } }
    LaunchedEffect(now.rungs.size, now.seed) { climb.animateTo(now.rungs.size - 1f, spring(dampingRatio = .6f, stiffness = 160f)) }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1900); note = null } }
    fun finish() {
        if (finished) return
        finished = true; hint = null; if (!now.settled) now = now.copy(settled = true)
        scope.launch {
            delay(350); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { wave.snapTo(0f); wave.animateTo(1f, tween(1100, easing = LinearEasing)) }
            for (k in 0..4) { store.playClip("wheel_note_${k + 4}.wav", gain = .65f); delay(110) }
            val l = LadderLayout(boardPx, now); for (k in 0 until l.n) sparks.burst(Offset(l.x(k), l.goalY), Color(0xFFFFD45E), l.tile, 8, 1f)
            val pts = WordLadder.points(now)
            if (endless) {
                cheer = WordLadder.praise(now); delay(1300); cheer = null; store.updateVaultBestScore(game, now.score + pts)
                now = WordLadder.endless(now.grade, Random.nextInt(1, Int.MAX_VALUE), now.solved + 1, now.score + pts); finished = false; cursor = 0; climb.snapTo(0f)
            } else { cheer = WordLadder.praise(now); delay(1100); kept = false; store.recordVaultWin(game, pts, WordLadder.praise(now), WordLadder.stars(now)) }
        }
    }
    fun type(c: Char) {
        if (finished) return
        val top = WordLadder.current(now); if (top[cursor] == c) { say("That is already ${c.uppercase()}"); return }
        val w = top.substring(0, cursor) + c + top.substring(cursor + 1)
        when (val t = WordLadder.climb(now, w)) {
            is WordLadder.Try.Refused -> { wrong = w; say(t.why); now = now.copy(slips = now.slips + 1); store.playClip("word_no.wav", gain = .4f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)); wrong = null } }
            is WordLadder.Try.Climbed -> {
                now = t.state; hint = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                store.playClip("ladder_rung_${((now.rungs.size - 2) % 6) + 1}.wav", gain = .6f)
                val l = LadderLayout(boardPx, now); sparks.burst(Offset(l.x(cursor), l.y(now.rungs.size - 1)), Color(0xFF9BE58A), l.tile, 6, .7f)
                scope.launch { rise.snapTo(0f); rise.animateTo(1f, spring(dampingRatio = .55f, stiffness = 380f)) }
                if (WordLadder.won(now)) finish()
            }
        }
    }
    fun undo() { if (finished || now.rungs.size <= 1) return; now = WordLadder.undo(now); hint = null; store.playClip("word_back.wav", gain = .45f) }
    fun askHint() { if (finished) return; val h = WordLadder.hint(now) ?: return; hint = h; cursor = h.place; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; cursor = h.place; type(h.next[h.place]) }
    fun move(d: Int) { cursor = (cursor + d + now.start.length) % now.start.length; store.playClip("word_key.wav", gain = .3f) }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options -> false
            c != null -> { type(c); true }
            k == Key.DirectionLeft -> { move(-1); true }
            k == Key.DirectionRight || k == Key.Tab -> { move(1); true }
            k == Key.Backspace || k == Key.Delete -> { undo(); true }
            k == Key.Escape -> { hint = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { wide -> if (wide) .9f else 1.05f }, side = if (low) 340.dp else 390.dp,
            top = { m, _ ->
                val s = now
                val title = if (endless) "Endless  ·  ${WordLadder.Grades[s.grade]}  ·  ${s.solved} climbed" else "Level ${s.level}  ·  par ${s.par} steps"
                PuzzleTop(m, title, "${s.start.uppercase()} to ${s.goal.uppercase()}", null, { options = true; store.playTap() }) {
                    Column(horizontalAlignment = Alignment.End) { Text("${WordLadder.steps(s)}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = if (WordLadder.steps(s) > s.par) Look.Berry else Look.Accent); Text("steps", fontSize = 13.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold) }
                }
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Do it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 8.dp)) {
                        val keyLook = WordKeyLook(Look.Cream, Look.CreamDeep, Look.Ink, Look.Plum, Color.White)
                        WordKeyboard(Modifier.fillMaxWidth().height(if (low) 108.dp else if (wide) 150.dp else 150.dp), keyLook, null, !finished, ::type, {}, ::undo)
                        val list = listOf(
                            PuzzleTool(Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.rungs.size > 1 && !finished) { undo() },
                            PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() },
                            endlessTool(store, game.id, endless, true),
                        )
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                        else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { list.forEach { t -> ToolTile(Modifier.weight(1f).height(if (wide) 64.dp else 60.dp), t.icon, t.label, left = t.left, ready = t.ready, onClick = t.onClick) } }
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = "Word ladder from ${now.start} to ${now.goal}. So far: ${now.rungs.joinToString(", ")}. Changing letter ${cursor + 1}." }
                    .pointerInput(session, now.rungs.size, now.seed) {
                        detectTapGestures { p ->
                            val l = LadderLayout(Size(size.width.toFloat(), size.height.toFloat()), now); if (l.editRow < 0) return@detectTapGestures
                            val y = l.y(l.editRow); if (kotlin.math.abs(p.y - y) > l.rowH * .6f) return@detectTapGestures
                            val k = (0 until l.n).minByOrNull { kotlin.math.abs(l.x(it) - p.x) } ?: return@detectTapGestures
                            if (kotlin.math.abs(l.x(k) - p.x) < l.tile * .7f) { cursor = k; store.playClip("word_key.wav", gain = .35f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        }
                    }) {
                    val s = now; val l = LadderLayout(size, s)
                    drawLadderSky(size, Look.dark, glow.value)
                    drawLadderFrame(l)
                    val jig = sin(shake.value * 30f) * shake.value * l.tile * .12f
                    // The goal at the top, letters already matching lit green.
                    val top = WordLadder.current(s)
                    drawLadderPlank(l, l.goalY, gold = true)
                    for (k in 0 until l.n) { val hop = if (wave.value > 0f) sin(((wave.value * 1.6f - k * .12f).coerceIn(0f, 1f)) * PI.toFloat()) * l.tile * .3f else 0f; drawLadderTile(ink, Offset(l.x(k), l.goalY - hop), l.tile, s.goal[k], if (top[k] == s.goal[k]) 2 else 3, 0f) }
                    // The words climbed so far.
                    for ((row, w) in s.rungs.withIndex()) {
                        if (row < l.skip) continue
                        val y = l.y(row) + if (row == s.rungs.size - 1 && row > 0) (1f - rise.value) * l.rowH * .4f else 0f
                        drawLadderPlank(l, y)
                        val before = s.rungs.getOrNull(row - 1)
                        for (k in 0 until l.n) drawLadderTile(ink, Offset(l.x(k), y), l.tile, w[k], if (before != null && before[k] != w[k]) 1 else 0, 0f)
                    }
                    // The row being made: the top word again, one letter chosen to change.
                    if (l.editRow >= 0) {
                        val y = l.y(l.editRow); drawLadderPlank(l, y, faint = true)
                        val shown = wrong ?: top; val h = hint
                        for (k in 0 until l.n) {
                            val on = k == cursor
                            drawLadderTile(ink, Offset(l.x(k) + if (on) jig else 0f, y - if (on) l.tile * .08f else 0f), l.tile, shown[k], if (wrong != null && on) 5 else 4, if (on) 1f else if (h != null && h.place == k) .5f + .5f * glow.value else 0f)
                        }
                        // Empty rungs still to climb to reach par.
                        for (row in l.editRow + 1 until l.below) drawLadderPlank(l, l.y(row), faint = true, empty = true)
                    }
                    if (l.skip > 0) with(ink) { word("${l.skip} more below", Offset(size.width / 2, size.height - l.rowH * .12f), l.tile * .28f, Color.White.copy(alpha = .8f), FontWeight.Bold) }
                    // The climber, beside the top word.
                    val row = climb.value.coerceAtLeast(l.skip.toFloat()); val cy = l.y(0) - (row - 0f) * l.rowH + 0f
                    drawLadderClimber(Offset(l.x(l.n - 1) + l.tile * 1.05f, cy.coerceAtLeast(l.goalY) - l.tile * .1f), l.tile * .42f, if (WordLadder.won(s)) 1f else 0f, glow.value)
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Word length", "Starts a new ladder", WordLadder.Grades, now.grade) { prefs.set("grade", it); options = false; now = WordLadder.endless(it, Random.nextInt(1, Int.MAX_VALUE)); cursor = 0; finished = false; hint = null }
            Text("Tap a letter on the top rung, then type its new letter. Every step must be a real word with just one letter changed. Par is the fewest steps possible; take as many as you like, and Undo takes a step back.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(4.dp))
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawLadderSky(size: Size, dark: Boolean, glow: Float) {
    val r = CornerRadius(size.width * .06f)
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, size.height * .012f), size, r)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0F1838), Color(0xFF2A2458), Color(0xFF5A3A6A)) else listOf(Color(0xFF6FA8E8), Color(0xFFB9C8F0), Color(0xFFFFD2A8))), size = size, cornerRadius = r)
    // A low sun or moon and soft clouds.
    val sun = Offset(size.width * .8f, size.height * .18f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (dark) Color(0xFFFFF4D6) else Color(0xFFFFF1B0)).copy(alpha = .5f), Color.Transparent), sun, size.width * .22f), size.width * .22f, sun)
    drawCircle(if (dark) Color(0xFFFFF4D6) else Color(0xFFFFE07A), size.width * .07f, sun)
    for ((k, p) in listOf(Offset(.18f, .14f), Offset(.62f, .32f), Offset(.12f, .52f)).withIndex()) {
        val c = Offset(size.width * p.x + sin(glow * PI.toFloat() + k) * size.width * .004f, size.height * p.y); val w = size.width * (.09f + k * .015f)
        val cloud = Color.White.copy(alpha = if (dark) .12f else .7f)
        drawCircle(cloud, w * .5f, c); drawCircle(cloud, w * .38f, c + Offset(w * .45f, w * .08f)); drawCircle(cloud, w * .34f, c - Offset(w * .45f, -w * .1f))
    }
    // Hills at the foot of the ladder.
    val hill = Path().apply { moveTo(0f, size.height); lineTo(0f, size.height * .88f); quadraticTo(size.width * .3f, size.height * .78f, size.width * .6f, size.height * .9f); quadraticTo(size.width * .85f, size.height * .82f, size.width, size.height * .86f); lineTo(size.width, size.height); close() }
    drawPath(hill, if (dark) Color(0xFF233A3A) else Color(0xFF8CCB7A))
}

private fun DrawScope.drawLadderFrame(l: LadderLayout) {
    val size = l.area; val half = l.tile * (l.n * 1.08f) / 2 + l.tile * .45f; val top = l.goalY - l.rowH * .55f; val wood = Color(0xFF9A6236)
    for (s in listOf(-1f, 1f)) {
        val x = size.width / 2 + s * half
        drawLine(Color.Black.copy(alpha = .22f), Offset(x + l.tile * .06f, top + l.tile * .1f), Offset(x + l.tile * .06f, size.height), l.tile * .2f)
        drawLine(Brush.horizontalGradient(listOf(Color(0xFFC88A55), wood, Color(0xFF6E3F1E)), x - l.tile * .1f, x + l.tile * .1f), Offset(x, top), Offset(x, size.height), l.tile * .2f, StrokeCap.Round)
    }
}

private fun DrawScope.drawLadderPlank(l: LadderLayout, y: Float, gold: Boolean = false, faint: Boolean = false, empty: Boolean = false) {
    val size = l.area; val half = l.tile * (l.n * 1.08f) / 2 + l.tile * .5f; val h = l.tile * .34f; val o = Offset(size.width / 2 - half, y + l.tile * .3f)
    val a = if (empty) .55f else 1f
    drawRoundRect(Color.Black.copy(alpha = .2f * a), o + Offset(0f, h * .25f), Size(half * 2, h), CornerRadius(h * .4f))
    drawRoundRect(Brush.verticalGradient(if (gold) listOf(Color(0xFFFFE08A), Color(0xFFD9A030)) else listOf(Color(0xFFD9A06A), Color(0xFF9A6236)), o.y, o.y + h), o, Size(half * 2, h), CornerRadius(h * .4f), alpha = a)
    if (empty) for (k in 0 until 3) drawCircle(Color.White.copy(alpha = .5f), l.tile * .05f, Offset(size.width / 2 + (k - 1) * l.tile * .3f, y))
}

/** Tile kinds: 0 a word, 1 the letter just changed, 2 goal letter already matched, 3 goal letter still to reach, 4 the row being made, 5 a refused try. */
private fun DrawScope.drawLadderTile(ink: PuzzleInk, c: Offset, t: Float, ch: Char, kind: Int, lit: Float) {
    val s = t * .92f; val o = c - Offset(s / 2, s / 2); val rr = CornerRadius(s * .22f)
    val (face, words) = when (kind) {
        1 -> Color(0xFF9BE58A) to Color(0xFF1E4A12)
        2 -> Color(0xFF7FD67A) to Color(0xFF123F10)
        3 -> Color(0xFFFFF0C2) to Color(0xFF7A4E00)
        4 -> Color(0xFFFFFFFF) to Color(0xFF2B2A5A)
        5 -> Color(0xFFFFB4B4) to Color(0xFF7A1010)
        else -> Color(0xFFFFF6E6) to Color(0xFF3A2A1A)
    }
    if (kind == 4 && lit <= 0f) { drawRoundRect(Color.White.copy(alpha = .25f), o, Size(s, s), rr); drawRoundRect(Color.White.copy(alpha = .8f), o, Size(s, s), rr, style = Stroke(s * .04f)); with(ink) { word(ch.uppercase(), c, s * .52f, Color.White, FontWeight.Black) }; return }
    drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(0f, s * .07f), Size(s, s), rr)
    drawRoundRect(lerp(face, Color.Black, .2f), o, Size(s, s), rr)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .4f), face), o.y, o.y + s * .9f), o, Size(s, s * .92f), rr)
    if (lit > 0f) drawRoundRect(Color(0xFFFFB300).copy(alpha = lit), o - Offset(s * .06f, s * .06f), Size(s * 1.12f, s * 1.08f), CornerRadius(s * .28f), style = Stroke(s * .09f))
    with(ink) { word(ch.uppercase(), c - Offset(0f, s * .03f), s * .56f, words, FontWeight.Black) }
}

/** A little round climber in a red cap. [happy] 1 waves from the top. */
internal fun DrawScope.drawLadderClimber(c: Offset, r: Float, happy: Float, glow: Float) {
    val body = Color(0xFF7FB8FF); val ink = Color(0xFF1F2340)
    drawOval(Color.Black.copy(alpha = .2f), Offset(c.x - r * .7f, c.y + r * .85f), Size(r * 1.4f, r * .3f))
    // Arms: holding the rail, or both up.
    val up = happy > .5f
    for (s in listOf(-1f, 1f)) drawLine(lerp(body, Color.Black, .2f), c + Offset(s * r * .6f, 0f), c + Offset(s * r * (if (up) 1.05f else .95f), if (up) -r * (1.1f + .15f * sin(glow * PI.toFloat() * 2 + s)) else -r * .2f), r * .26f, StrokeCap.Round)
    drawCircle(lerp(body, Color.Black, .25f), r, c + Offset(0f, r * .05f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(body, Color.White, .5f), body), c - Offset(r * .3f, r * .35f), r * 1.4f), r * .95f, c)
    // Cap.
    drawArc(Color(0xFFE5484D), 180f, 180f, true, c - Offset(r * .9f, r * 1.0f), Size(r * 1.8f, r * 1.3f))
    drawRoundRect(Color(0xFFB8323A), c + Offset(-r * .2f, -r * .42f), Size(r * 1.15f, r * .18f), CornerRadius(r * .09f))
    for (s in listOf(-1f, 1f)) {
        val e = c + Offset(s * r * .32f, -r * .05f)
        if (up) drawArc(ink, 200f, 140f, false, e - Offset(r * .14f, r * .1f), Size(r * .28f, r * .22f), style = Stroke(r * .08f, cap = StrokeCap.Round))
        else { drawCircle(Color.White, r * .15f, e); drawCircle(ink, r * .09f, e - Offset(0f, r * .03f)); drawCircle(Color.White, r * .03f, e + Offset(r * .03f, -r * .06f)) }
    }
    drawCircle(Color(0xFFFF8FA8).copy(alpha = .5f), r * .13f, c + Offset(-r * .55f, r * .22f)); drawCircle(Color(0xFFFF8FA8).copy(alpha = .5f), r * .13f, c + Offset(r * .55f, r * .22f))
    if (up) drawArc(ink, 10f, 160f, true, c + Offset(-r * .2f, r * .12f), Size(r * .4f, r * .32f)) else drawArc(ink, 20f, 140f, false, c + Offset(-r * .14f, r * .15f), Size(r * .28f, r * .18f), style = Stroke(r * .07f, cap = StrokeCap.Round))
}

// ==================== COVER AND GUIDE ====================

private val LadderSample = WordLadderState("cold", "warm", listOf("cold", "cord", "card"), 4)

private fun DrawScope.ladderMini(ink: PuzzleInk, s: WordLadderState, cursor: Int, climb: Float, hintAt: Int = -1, glow: Float = 0f, area: Size = size) {
    val l = LadderLayout(area, s)
    drawLadderSky(area, false, glow); drawLadderFrame(l); val top = WordLadder.current(s)
    drawLadderPlank(l, l.goalY, gold = true); for (k in 0 until l.n) drawLadderTile(ink, Offset(l.x(k), l.goalY), l.tile, s.goal[k], if (top[k] == s.goal[k]) 2 else 3, 0f)
    for ((row, w) in s.rungs.withIndex()) { drawLadderPlank(l, l.y(row)); val b = s.rungs.getOrNull(row - 1); for (k in 0 until l.n) drawLadderTile(ink, Offset(l.x(k), l.y(row)), l.tile, w[k], if (b != null && b[k] != w[k]) 1 else 0, 0f) }
    if (l.editRow >= 0) { drawLadderPlank(l, l.y(l.editRow), faint = true); for (k in 0 until l.n) drawLadderTile(ink, Offset(l.x(k), l.y(l.editRow)), l.tile, top[k], 4, if (k == cursor) 1f else if (k == hintAt) .5f + .5f * glow else 0f); for (row in l.editRow + 1 until l.below) drawLadderPlank(l, l.y(row), faint = true, empty = true) }
    drawLadderClimber(Offset(l.x(l.n - 1) + l.tile * 1.05f, (l.y(0) - climb * l.rowH).coerceAtLeast(l.goalY) - l.tile * .1f), l.tile * .42f, if (WordLadder.won(s)) 1f else 0f, glow)
}

internal val WordLadderCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val h = size.height * .96f; val w = minOf(size.width * .62f, h * 1.05f)
    translate((size.width - w) / 2, (size.height - w / 1.05f) / 2) { ladderMini(ink, LadderSample, 1, 2f, area = Size(w, w / 1.05f)) }
}

/** The ladder centred in a guide picture; gives back its size and where it starts. */
private fun DrawScope.ladderGuideMini(ink: PuzzleInk, s: WordLadderState, cursor: Int, climb: Float, hintAt: Int = -1, glow: Float = 0f): Pair<Size, Offset> {
    val h = size.height * .98f; val w = minOf(size.width * .7f, h * 1.05f); val area = Size(w, w / 1.05f); val at = Offset((size.width - w) / 2, size.height * .01f)
    translate(at.x, at.y) { ladderMini(ink, s, cursor, climb, hintAt, glow, area) }
    return area to at
}

internal val WordLadderGuide = listOf(
    GuidePage("One letter at a time", "Climb from the bottom word to the top one. Each step changes one letter and makes a real word.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val n = when { t < 1.2f -> 1; t < 2.4f -> 2; else -> 3 }
        ladderGuideMini(ink, LadderSample.copy(rungs = LadderSample.rungs.take(n)), 2, n - 1f)
    },
    GuidePage("Tap, then type", "Tap the letter to change on the white row, then type its new letter.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val cur = if (t < 1.4f) 0 else 1; val (area, at) = ladderGuideMini(ink, LadderSample, cur, 2f)
        val l = LadderLayout(area, LadderSample); drawFinger(at + Offset(l.x(1), l.y(l.editRow)) + Offset(l.tile * .2f, l.tile * .3f), size.width * .1f, smooth(t, .6f, 1f) * (1f - smooth(t, 2.4f, 2.8f)), t in 1.2f..1.6f)
    },
    GuidePage("Beat the par", "Par is the fewest steps possible. Green letters at the top already match.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); ladderGuideMini(ink, LadderSample.copy(rungs = LadderSample.rungs + "ward"), 3, 3f, glow = (sin(t * 4f) + 1f) / 2f)
    },
    GuidePage("Never stuck", "Undo steps back as far as you like. Hint lights the letter to change next.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); ladderGuideMini(ink, LadderSample, -1, 2f, hintAt = 1, glow = (sin(t * 4f) + 1f) / 2f)
    }
)
