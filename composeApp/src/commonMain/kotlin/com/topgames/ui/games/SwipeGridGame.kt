package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.automirrored.rounded.Undo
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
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
import com.topgames.core.games.SwipeGrid
import com.topgames.core.games.SwipeGridState
import com.topgames.core.games.wordGridTouching
import com.topgames.core.games.wordGridTrace
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

// Word Swipe: soft clay tiles on a sea-glass tray. Every letter belongs to one themed word; find them all and the tray empties.

/** Colours for the found words, in the order they are found. */
private val SwipeInks = listOf(Color(0xFFFF8A65), Color(0xFF4DB6AC), Color(0xFFBA68C8), Color(0xFFFFB300), Color(0xFF64B5F6), Color(0xFF81C784), Color(0xFFF06292), Color(0xFF9575CD), Color(0xFF4DD0E1), Color(0xFFAED581), Color(0xFFFF7043), Color(0xFF7986CB))

@Composable
internal fun SwipeGridGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("swipe", "dictionary") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SwipeGridState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == it.size && it.ids.size == it.size && SwipeGrid.themes().any { t -> t.name == it.theme } }
        PreparePuzzle(session, saved, { if (endless) SwipeGrid.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)) else SwipeGrid.new(level) }) { first -> SwipeGridTable(game, state, store, prefs, endless, first) }
    }
}

private class SwipeGeometry(val left: Float, val top: Float, val cell: Float, val n: Int) {
    fun centre(col: Float, row: Float) = Offset(left + (col + .5f) * cell, top + (n - row - .5f) * cell)
    fun cellAt(p: Offset, reach: Float): Int? {
        val c = kotlin.math.floor((p.x - left) / cell).toInt(); val r = n - 1 - kotlin.math.floor((p.y - top) / cell).toInt()
        if (c !in 0 until n || r !in 0 until n) return null
        return if ((centre(c.toFloat(), r.toFloat()) - p).getDistance() <= cell * reach) r * n + c else null
    }
}
private fun swipeGeometry(area: Size, n: Int): SwipeGeometry { val pad = minOf(area.width, area.height) * .07f; val cell = (minOf(area.width, area.height) - pad * 2) / n; return SwipeGeometry((area.width - cell * n) / 2, (area.height - cell * n) / 2, cell, n) }

@Composable
private fun SwipeGridTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: SwipeGridState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(SwipeGrid.won(first)) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<SwipeGrid.Hint?>(null) }; var options by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var path by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var typed by remember(session) { mutableStateOf("") }; var busy by remember(session) { mutableStateOf(false) }
    val fall = remember(session) { Animatable(1f) }; var from by remember(session) { mutableStateOf<Map<Int, Offset>>(emptyMap()) }
    val vanish = remember(session) { Animatable(0f) }; var gone by remember(session) { mutableStateOf<List<Pair<Offset, Char>>>(emptyList()) }; var goneInk by remember { mutableStateOf(Color.White) }
    val glow = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val deal = remember(session) { Animatable(0f) }; val pop = remember(session) { Animatable(0f) }
    var popped by remember(session) { mutableStateOf(-1) }
    /** Trays before each word, for Undo. Kept for this visit only. */
    var past by remember(session, first.seed) { mutableStateOf<List<SwipeGridState>>(emptyList()) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    LaunchedEffect(now.seed) { deal.snapTo(0f); deal.animateTo(1f, tween(800, easing = LinearEasing)) }
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(650)); glow.animateTo(0f, tween(650)) } }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(2000); note = null } }
    fun places(s: SwipeGridState): Map<Int, Offset> = buildMap { for (c in 0 until s.size) for ((r, id) in s.ids[c].withIndex()) put(id, Offset(c.toFloat(), r.toFloat())) }
    fun shake() { scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } }

    fun finish() {
        if (finished) return
        finished = true; hint = null; if (!now.settled) now = now.copy(settled = true)
        scope.launch {
            delay(500); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            for (k in 0..4) { store.playClip("wheel_note_${k + 3}.wav", gain = .65f); delay(100) }
            if (endless) {
                cheer = "Board ${now.solved + 1} cleared!"; delay(1300); cheer = null
                store.updateVaultBestScore(game, now.score)
                now = SwipeGrid.endless(now.grade, Random.nextInt(1, Int.MAX_VALUE), now.solved + 1, now.score); finished = false; path = emptyList(); past = emptyList()
            } else { cheer = SwipeGrid.praise(now); delay(1000); kept = false; store.recordVaultWin(game, now.score, SwipeGrid.praise(now), SwipeGrid.stars(now)) }
        }
    }

    fun submit(p: List<Int>) {
        if (finished || busy || p.isEmpty()) return
        when (val t = SwipeGrid.send(now, p)) {
            is SwipeGrid.Try.Refused -> if (p.size >= 2) { say(t.why); now = now.copy(slips = now.slips + if (p.size >= 3) 1 else 0); store.playClip("word_no.wav", gain = .4f); shake() }
            is SwipeGrid.Try.Bonus -> { now = t.state; say("${t.word.uppercase()}: bonus word!"); store.playClip("hive_pangram.wav", gain = .45f); val g = swipeGeometry(boardPx, now.size); sparks.burst(g.centre(p.last() % now.size.toFloat(), (p.last() / now.size).toFloat()), Color(0xFFFFD45E), g.cell, 8, .8f) }
            is SwipeGrid.Try.Found -> {
                val before = now; val g = swipeGeometry(boardPx, before.size); val was = places(before)
                val inkCol = SwipeInks[before.found.size % SwipeInks.size]; goneInk = inkCol
                gone = p.map { cell -> g.centre((cell % before.size).toFloat(), (cell / before.size).toFloat()) to (SwipeGrid.at(before, cell) ?: ' ') }
                past = past + before; now = t.state; hint = null; busy = true; popped = t.index
                for ((k, cell) in p.withIndex()) sparks.burst(g.centre((cell % before.size).toFloat(), (cell / before.size).toFloat()), inkCol, g.cell * .9f, 4 + k % 2, .7f)
                store.playClip("swipe_clear.wav", gain = .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (t.word.length >= 6) sparks.say("Lovely!", g.centre((before.size - 1) / 2f, before.size * .55f), inkCol, true)
                scope.launch {
                    launch { pop.snapTo(1f); pop.animateTo(0f, spring(dampingRatio = .45f, stiffness = 300f)) }
                    launch { vanish.snapTo(1f); vanish.animateTo(0f, tween(300)) }
                    from = was; fall.snapTo(0f); delay(140); fall.animateTo(1f, tween(380, easing = LinearEasing)); store.playClip("word_tile_set.wav", gain = .35f); busy = false
                    if (SwipeGrid.won(now)) finish() else if (t.stuck) say("The words left can no longer all be traced. Undo to try another order.")
                }
            }
        }
    }
    fun undo() {
        if (finished || busy || past.isEmpty()) return
        val back = past.last(); past = past.dropLast(1); hint = null; path = emptyList(); from = emptyMap()
        now = back.copy(hints = now.hints, slips = now.slips); store.playClip("word_back.wav", gain = .5f)
    }
    fun askHint() {
        if (finished || busy) return
        val h = SwipeGrid.hint(now) ?: run { say(if (past.isNotEmpty()) "No way to clear the tray from here. Undo a word and try another order." else "No hint here"); return }
        hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f)
    }
    fun follow() { val h = hint ?: return; hint = null; submit(h.path) }
    fun retrace() { path = wordGridTrace(typed, now.size, now.size) { SwipeGrid.at(now, it) } ?: emptyList() }

    PuzzleRoom({ k, ev ->
        val c = wordLetterOf(k)
        when {
            options -> false
            c != null && !ev.isCtrlPressed && !ev.isMetaPressed -> { if (!finished && !busy) { typed += c; retrace(); store.playClip("word_key.wav", gain = .4f) }; true }
            k == Key.Backspace -> { typed = typed.dropLast(1); retrace(); true }
            k == Key.Enter || k == Key.NumPadEnter -> { val p = path; val w = typed; typed = ""; path = emptyList(); if (p.isNotEmpty()) submit(p) else if (w.isNotEmpty()) say("${w.uppercase()} is not on the tray"); true }
            k == Key.Escape -> { hint = null; typed = ""; path = emptyList(); true }
            k == Key.Z && (ev.isCtrlPressed || ev.isMetaPressed) -> { undo(); true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 330.dp else 380.dp,
            top = { m, _ ->
                val s = now
                val title = if (endless) "Endless  ·  ${SwipeGrid.Grades[s.grade]}  ·  ${s.solved} cleared" else "Level ${s.level}  ·  ${s.size} by ${s.size}"
                PuzzleTop(m, title, s.theme, s.found.size / s.words.size.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Find it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 10.dp)) {
                        SwipeWordList(now, popped, pop.value, path.takeIf { it.isNotEmpty() }?.let { SwipeGrid.spell(now, it) } ?: typed, low)
                        val list = listOf(PuzzleTool(Icons.AutoMirrored.Rounded.Undo, "Undo", ready = past.isNotEmpty() && !finished) { undo() }, PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }, endlessTool(store, game.id, endless, true))
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { list.forEach { t -> ToolTile(Modifier.weight(1f).height(if (wide) 72.dp else 64.dp), t.icon, t.label, left = t.left, ready = t.ready, onClick = t.onClick) } }
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = "Word Swipe tray, ${now.theme}. " + (now.size - 1 downTo 0).joinToString(". ") { r -> "Row ${now.size - r}: " + (0 until now.size).joinToString(" ") { c -> SwipeGrid.at(now, r * now.size + c)?.uppercase() ?: "empty" } } }
                    .pointerInput(session, now.size) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (finished || busy) return@awaitEachGesture
                            val g = swipeGeometry(Size(size.width.toFloat(), size.height.toFloat()), now.size)
                            val start = g.cellAt(down.position, .7f)?.takeIf { SwipeGrid.at(now, it) != null } ?: return@awaitEachGesture
                            down.consume(); typed = ""; var chain = listOf(start); path = chain; store.playClip("word_key.wav", gain = .4f)
                            while (true) {
                                val e = awaitPointerEvent(); val pt = e.changes.firstOrNull() ?: break
                                if (!pt.pressed) break
                                val at = g.cellAt(pt.position, .43f)
                                if (at != null && at !in chain && SwipeGrid.at(now, at) != null && wordGridTouching(at, chain.last(), now.size)) { chain = chain + at; path = chain; store.playClip("word_key.wav", chain.size.coerceAtMost(12), .3f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                else if (at != null && chain.size >= 2 && at == chain[chain.size - 2]) { chain = chain.dropLast(1); path = chain }
                                pt.consume()
                            }
                            path = emptyList(); submit(chain)
                        }
                    }) {
                    val s = now; val g = swipeGeometry(size, s.size)
                    drawSwipeTray(g, Look.dark)
                    val lit = path.toSet(); val hinted = hint?.path ?: emptyList(); val jig = sin(shake.value * 30f) * shake.value * g.cell * .1f
                    val to = places(s); val k = fall.value
                    if (path.size >= 2) drawSwipeTrail(g, path, Color(0xFFFF8A65).copy(alpha = .55f))
                    if (hinted.size >= 2) drawSwipeTrail(g, hinted, Color(0xFFFFC94A).copy(alpha = .25f + .25f * glow.value))
                    for (c in 0 until s.size) for ((r, id) in s.ids[c].withIndex()) {
                        val p0 = to[id] ?: continue; val f = from[id]; val p = if (f != null && k < 1f) f + (p0 - f) * swipeDrop(k) else p0
                        val cell = r * s.size + c; val d = ((deal.value - (c + (s.size - r)) * .05f) / .35f).coerceIn(0f, 1f); if (d <= 0f) continue
                        val at = g.centre(p.x, p.y) + Offset(if (cell in lit) jig else 0f, (1f - swipeDrop(d)) * -g.cell * 1.2f)
                        drawSwipeTile(ink, at, g.cell, s.columns[c][r], if (cell in lit) 1f else 0f, if (cell == hinted.firstOrNull()) .5f + .5f * glow.value else if (cell in hinted) .35f else 0f, d)
                    }
                    if (vanish.value > 0f) for ((at, ch) in gone) drawSwipeTile(ink, at - Offset(0f, (1f - vanish.value) * g.cell * .3f), g.cell * (.7f + .3f * vanish.value), ch, 1f, 0f, vanish.value, goneInk)
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Tray size", "Starts a new tray", SwipeGrid.Grades.mapIndexed { i, g -> "$g ${4 + i}×${4 + i}" }, now.grade) { prefs.set("grade", it); options = false; now = SwipeGrid.endless(it, Random.nextInt(1, Int.MAX_VALUE), 0, 0); finished = false; hint = null; past = emptyList() }
            Text("Swipe through touching letters, across or on a slant, to spell a word from the list. Its tiles leave and the letters above drop down. Every letter is part of one word, so the order matters: a word taken too early can leave others with no way through. Undo takes a word back.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(4.dp))
            if (now.bonus.isNotEmpty()) Text("Bonus words: " + now.bonus.joinToString(", ") { it.uppercase() }, color = Look.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(4.dp))
        }
    }
}

private fun swipeDrop(t: Float): Float { val x = t.coerceIn(0f, 1f); return if (x < .75f) { val k = x / .75f; k * k } else { val k = (x - .75f) / .25f; 1f - sin(k * Math.PI.toFloat()) * .06f } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeWordList(s: SwipeGridState, popped: Int, pop: Float, current: String, low: Boolean) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = if (low) 6.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (current.isNotEmpty()) current.uppercase() else "${s.found.size} of ${s.words.size} words", Modifier.weight(1f), fontSize = if (current.isNotEmpty()) 20.sp else 14.sp, fontWeight = FontWeight.Black, color = if (current.isNotEmpty()) Look.Ink else Look.InkSoft, maxLines = 1)
                if (s.bonus.isNotEmpty()) Text("+${s.bonus.size} bonus", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.words.forEachIndexed { i, w ->
                    val order = s.found.indexOf(i); val got = order >= 0; val col = if (got) SwipeInks[order % SwipeInks.size] else Look.CreamDeep
                    val lift = if (i == popped) pop else 0f
                    val text = when { got || s.show == 0 -> w.uppercase(); s.show == 1 -> w[0].uppercase() + " _".repeat(w.length - 1); else -> "_ ".repeat(w.length).trim() }
                    Surface(Modifier.height(36.dp).graphicsLayer { scaleX = 1f + lift * .25f; scaleY = scaleX }.semantics { contentDescription = if (got) "Found $w" else "A word of ${w.length} letters" },
                        shape = RoundedCornerShape(12.dp), color = col, contentColor = if (got) Color.White else Look.Ink, border = if (got) null else BorderStroke(1.dp, Look.Edge)) {
                        Box(Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, letterSpacing = if (got || s.show == 0) 1.sp else 0.sp) }
                    }
                }
            }
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawSwipeTray(g: SwipeGeometry, dark: Boolean) {
    val pad = g.cell * .28f; val o = Offset(g.left - pad, g.top - pad); val sz = Size(g.cell * g.n + pad * 2, g.cell * g.n + pad * 2); val r = CornerRadius(g.cell * .42f)
    drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(0f, g.cell * .1f), sz, r)
    // A sea-glass tray: a lip of lighter glass, a deeper well inside.
    drawRoundRect(Brush.linearGradient(if (dark) listOf(Color(0xFF2E6F6A), Color(0xFF1C4A52)) else listOf(Color(0xFF9EE3D2), Color(0xFF5DBFB0)), o, o + Offset(sz.width, sz.height)), o, sz, r)
    val inner = pad * .45f
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF173B42), Color(0xFF214C52)) else listOf(Color(0xFF6CC7B6), Color(0xFF86D6C5)), o.y + inner, o.y + sz.height - inner), o + Offset(inner, inner), Size(sz.width - inner * 2, sz.height - inner * 2), CornerRadius(r.x * .8f))
    drawRoundRect(Color.White.copy(alpha = .35f), o + Offset(pad * .2f, pad * .15f), Size(sz.width * .5f, pad * .18f), CornerRadius(pad * .1f))
    // Little sockets where tiles sit.
    for (c in 0 until g.n) for (row in 0 until g.n) { val p = g.centre(c.toFloat(), row.toFloat()); drawCircle(Color.Black.copy(alpha = .08f), g.cell * .18f, p) }
}

private fun DrawScope.drawSwipeTile(ink: PuzzleInk, c: Offset, cell: Float, ch: Char, lit: Float, hint: Float, alpha: Float = 1f, tint: Color? = null) {
    val s = cell * .86f; val o = c - Offset(s / 2, s / 2 + lit * cell * .05f); val rr = CornerRadius(s * .26f)
    val face = tint ?: lerp(Color(0xFFFFF6E8), Color(0xFFFFD8B0), lit)
    drawRoundRect(Color.Black.copy(alpha = .22f * alpha), o + Offset(0f, s * .08f), Size(s, s), rr)
    drawRoundRect(lerp(face, Color(0xFF8A6A50), .35f), o, Size(s, s), rr, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .5f), face), o.y, o.y + s * .9f), o, Size(s, s * .9f), rr, alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = .55f * alpha), o + Offset(s * .18f, s * .09f), Size(s * .36f, s * .08f), CornerRadius(s * .04f))
    if (hint > 0f) drawRoundRect(Color(0xFFFFB300).copy(alpha = hint * alpha), o - Offset(s * .05f, s * .05f), Size(s * 1.1f, s * 1.0f), CornerRadius(s * .3f), style = Stroke(s * .09f))
    with(ink) { word(ch.uppercase(), c + Offset(0f, -s * .05f - lit * cell * .05f), s * .56f, if (tint != null) Color.White else Color(0xFF1F4E5A), FontWeight.Black, alpha) }
}

private fun DrawScope.drawSwipeTrail(g: SwipeGeometry, path: List<Int>, color: Color) {
    val line = Path(); for ((k, cell) in path.withIndex()) { val p = g.centre((cell % g.n).toFloat(), (cell / g.n).toFloat()); if (k == 0) line.moveTo(p.x, p.y) else line.lineTo(p.x, p.y) }
    drawPath(line, color, style = Stroke(g.cell * .3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ==================== COVER AND GUIDE ====================

/** Rows from the top: KIWI, LIME, PEAR, PLUM. */
private val SwipeSample = SwipeGridState(4, "Fruit", listOf("kiwi", "lime", "pear", "plum"), listOf("plpk", "leii", "uamw", "mrei"), List(4) { c -> List(4) { c * 4 + it } })

private fun DrawScope.swipeMini(ink: PuzzleInk, s: SwipeGridState, area: Size, at: Offset, lit: List<Int> = emptyList(), hinted: List<Int> = emptyList(), glow: Float = 0f) {
    val g = swipeGeometry(area, s.size).let { SwipeGeometry(it.left + at.x, it.top + at.y, it.cell, it.n) }
    drawSwipeTray(g, false)
    if (lit.size >= 2) drawSwipeTrail(g, lit, Color(0xFFFF8A65).copy(alpha = .55f))
    for (c in 0 until s.size) for (r in s.columns[c].indices) { val cell = r * s.size + c; drawSwipeTile(ink, g.centre(c.toFloat(), r.toFloat()), g.cell, s.columns[c][r], if (cell in lit) 1f else 0f, if (cell in hinted) .5f + .5f * glow else 0f) }
}

internal val SwipeGridCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val side = size.height * .92f
    swipeMini(ink, SwipeSample, Size(side, side), Offset((size.width - side) / 2, (size.height - side) / 2), lit = listOf(4, 5, 6, 7))
}

internal val SwipeGridGuide = listOf(
    GuidePage("Swipe a word", "Slide through touching letters, across or on a slant, to spell a word from the list.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val side = minOf(size.width * .7f, size.height * .95f); val at = Offset((size.width - side) / 2, size.height * .02f)
        val word = listOf(0, 1, 2, 3); val k = ((t - .5f) / 1.6f).coerceIn(0f, 1f); val lit = if (t < 2.4f) word.take((k * word.size).toInt().coerceIn(if (t > .5f) 1 else 0, word.size)) else emptyList()
        swipeMini(ink, SwipeSample, Size(side, side), at, lit)
        val g = swipeGeometry(Size(side, side), 4); val cell = word[(k * (word.size - 1)).toInt()]
        drawFinger(at + g.centre((cell % 4).toFloat(), (cell / 4).toFloat()) + Offset(g.cell * .2f, g.cell * .3f), size.width * .1f, smooth(t, .2f, .5f) * (1f - smooth(t, 2.3f, 2.7f)), t in .5f..2.4f)
    },
    GuidePage("Letters drop down", "A found word leaves the tray and the letters above it fall into the gap.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val side = minOf(size.width * .7f, size.height * .95f); val at = Offset((size.width - side) / 2, size.height * .02f)
        val cleared = SwipeGrid.take(SwipeSample.columns, 4, setOf(0, 1, 2, 3)); val k = smooth(t, .6f, 1.2f)
        if (t < .6f) swipeMini(ink, SwipeSample, Size(side, side), at, listOf(0, 1, 2, 3)) else swipeMini(ink, SwipeSample.copy(columns = cleared), Size(side, side), at + Offset(0f, -(1f - k) * side * .1f))
    },
    GuidePage("Every letter counts", "Each letter belongs to one word, so order matters. A word taken too soon can strand another; Undo puts it back.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val side = minOf(size.width * .7f, size.height * .95f); swipeMini(ink, SwipeSample, Size(side, side), Offset((size.width - side) / 2, size.height * .02f), glow = (sin(t * 4f) + 1f) / 2f, hinted = listOf(8, 9, 10, 11))
    },
    GuidePage("Hints and Endless", "Hint lights up a word that is safe to take. Levels grow from 3 by 3 to 6 by 6; Endless keeps going.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val side = minOf(size.width * .7f, size.height * .95f); swipeMini(ink, SwipeSample, Size(side, side), Offset((size.width - side) / 2, size.height * .02f), hinted = listOf(4, 5, 6, 7), glow = (sin(t * 4f) + 1f) / 2f)
    }
)
