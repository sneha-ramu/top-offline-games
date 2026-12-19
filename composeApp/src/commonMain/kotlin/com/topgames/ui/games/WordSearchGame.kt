package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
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
import com.topgames.core.games.SearchWord
import com.topgames.core.games.WordSearch
import com.topgames.core.games.WordSearchState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.random.Random

// Word Search: a letter sheet clipped to a wooden board. Drag along a line; a found word keeps a soft coloured band.

@Composable
internal fun WordSearchGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("themes") {
    val daily = state.dailyModeActive; val endless = !daily && game.id in state.config.endlessGames
    key(endless, daily) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<WordSearchState>(store, game.id, session) { it.endless == endless && it.daily == daily && (endless || daily || it.level == level) && it.letters.length == it.size * it.size }
        val first = remember(session) {
            saved ?: when { daily -> WordSearch.daily(currentEpochDay()); endless -> WordSearch.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)); else -> WordSearch.new(level) }
        }
        SearchTable(game, state, store, prefs, endless, first)
    }
}

/** Band colours, one per word in turn. Soft enough to read the letters through. */
private val SearchBands = listOf(Color(0xFFFFB86B), Color(0xFF7FD3C4), Color(0xFFF59AB5), Color(0xFF9DB8F5), Color(0xFFC7E07A), Color(0xFFD4A8F0), Color(0xFFFFD86B), Color(0xFF8FD0F0))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: WordSearchState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<Pair<String, Int>?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var drag by remember(session) { mutableStateOf<List<Int>>(emptyList()) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val landed = remember(session) { Animatable(1f) }; var lastFound by remember(session) { mutableStateOf(-1) }
    val miss = remember(session) { Animatable(0f) }; var missPath by remember(session) { mutableStateOf<List<Int>>(emptyList()) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    LaunchedEffect(session) { deal.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(650)); glow.animateTo(.25f, tween(650)) } }
    LaunchedEffect(session, finished) { while (isActive && !finished && !WordSearch.won(now)) { delay(1000); if (!finished && !options) now = now.copy(seconds = now.seconds + 1) } }

    fun centre(cell: Int): Offset { val g = searchGeometry(boardPx, now.size); return Offset(g.left + (cell % now.size + .5f) * g.step, g.top + (cell / now.size + .5f) * g.step) }

    suspend fun next() {
        val old = now; deal.animateTo(0f, tween(260))
        now = WordSearch.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE), old.theme).copy(streak = old.streak, done = old.done, points = old.points)
        hint = null; cheer = null; finished = false; lastFound = -1; store.playClip("paper_swipe_brush.wav", gain = .5f)
        deal.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null
        if (!now.settled) now = if (endless) now.copy(settled = true, done = now.done + 1, streak = now.streak + 1, points = now.points + WordSearch.score(now)) else now.copy(settled = true)
        scope.launch {
            delay(500); haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = WordSearch.praise(now)
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .7f); delay(100) }
            delay(700)
            when {
                endless -> { store.updateVaultBestScore(game, now.done * 100 + now.points / 20); delay(1300); next() }
                now.daily -> store.recordVaultWin(game, WordSearch.score(now), "Today's search done!", WordSearch.stars(now))
                else -> { kept = false; store.recordVaultWin(game, WordSearch.score(now), WordSearch.praise(now), WordSearch.stars(now)) }
            }
        }
    }
    LaunchedEffect(session) { if (WordSearch.won(now) && !(now.daily && now.settled)) { delay(700); finish() } }

    fun release(path: List<Int>) {
        drag = emptyList(); if (finished || path.size < 2) return
        val r = WordSearch.circle(now, path)
        if (r == null) { if (path.size >= 3) { missPath = path; scope.launch { miss.snapTo(1f); miss.animateTo(0f, tween(450)) }; store.playClip("word_no.wav", gain = .35f) }; return }
        now = r.first; lastFound = r.second; if (hint?.second == r.second) hint = null
        val n = now.found.size; store.playClip("word_found_${(n - 1) % 3 + 1}.wav", (n - 1) % 5 * 2, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val g = searchGeometry(boardPx, now.size); val col = SearchBands[r.second % SearchBands.size]
        for ((k, c) in path.withIndex()) if (k % 2 == 0 || k == path.lastIndex) sparks.burst(centre(c), lerp(col, Color.White, .3f), g.step, 4, .6f)
        scope.launch { landed.snapTo(0f); landed.animateTo(1f, spring(dampingRatio = .5f, stiffness = 300f)) }
        if (WordSearch.won(now)) finish()
    }
    fun askHint() { if (finished) return; val h = WordSearch.hint(now) ?: return; hint = h; store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; now = WordSearch.point(now, h.second); hint = null; store.playClip("word_marker.wav", gain = .6f) }

    PuzzleRoom({ k, _ -> if (k == Key.Escape && hint != null) { hint = null; true } else false }) { low ->
        GameTable(
            ratio = { _ -> SEARCH_RATIO }, side = if (low) 330.dp else 360.dp,
            top = { m, _ ->
                val title = (if (endless) "Endless  ·  ${now.size}×${now.size}" else if (now.daily) "Today's search" else "Level ${now.level}") + "  ·  ${now.theme}"
                PuzzleTop(m, title, if (WordSearch.won(now)) "All ${now.words.size} found!" else "${now.found.size} of ${now.words.size} found", now.found.size / now.words.size.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.first, "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                            FlowRow(Modifier.heightIn(max = if (low) 92.dp else if (wide) 220.dp else 132.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                for ((i, w) in now.words.withIndex().sortedBy { it.value.shown }) SearchChip(w, i in now.found, SearchBands[i % SearchBands.size], low)
                            }
                        }
                        val list = listOf(
                            PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() },
                            PuzzleTool(if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today") { store.playTap(); store.openVaultGame(game, !now.daily) },
                        ) + (if (!now.daily) listOf(endlessTool(store, game.id, endless, true)) else emptyList())
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                        else ToolGrid(Modifier.fillMaxWidth(), false, *list.map { t -> @Composable { md: Modifier -> ToolTile(md, t.icon, t.label, ready = t.ready, onClick = t.onClick) } }.toTypedArray())
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = "Word Search, ${now.theme}. Found ${now.found.joinToString(", ") { now.words[it].shown }}. Still hidden: ${now.words.indices.filter { it !in now.found }.joinToString(", ") { now.words[it].shown }}" }
                    .pointerInput(session, now.size) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val area = Size(size.width.toFloat(), size.height.toFloat())
                            val start = searchCellAt(area, now.size, down.position) ?: return@awaitEachGesture
                            if (finished) return@awaitEachGesture
                            drag = listOf(start); store.playClip("word_key.wav", gain = .35f); var path = drag
                            while (true) {
                                val e = awaitPointerEvent()
                                val p = e.changes.firstOrNull { it.id == down.id } ?: break
                                // A fast swipe can arrive with its final letter only in the up event.
                                if (!p.pressed) {
                                    path = searchSnap(area, now.size, start, p.position)
                                    break
                                }
                                if (p.positionChange() != Offset.Zero) { val nw = searchSnap(area, now.size, start, p.position); if (nw != path) { path = nw; drag = nw; if (nw.size > 1) store.playClip("word_key.wav", nw.size.coerceAtMost(12), .22f) } }
                                p.consume()
                            }
                            release(path)
                        }
                    }) {
                    val g = searchGeometry(size, now.size)
                    drawSearchBoard(g, now.size)
                    for ((k, i) in now.found.withIndex()) { val w = now.words[i]; val grow = if (i == lastFound) landed.value else 1f; drawSearchBand(g, now.size, WordSearch.cells(now.size, w), SearchBands[i % SearchBands.size], .55f, grow) }
                    if (miss.value > 0f && missPath.isNotEmpty()) drawSearchBand(g, now.size, missPath, Color(0xFFE0483E), .35f * miss.value, 1f)
                    if (drag.isNotEmpty()) drawSearchBand(g, now.size, drag, Look.Plum, .30f, 1f)
                    val point = (now.pointed + listOfNotNull(hint?.second)).filter { it !in now.found }.map { now.words[it].start }.toSet()
                    for (c in point) drawCircle(Look.Honey.copy(alpha = .35f + .45f * glow.value), g.step * .44f, Offset(g.left + (c % now.size + .5f) * g.step, g.top + (c / now.size + .5f) * g.step), style = Stroke(g.step * .09f))
                    val d = deal.value
                    for (c in 0 until now.size * now.size) {
                        val r = c / now.size; val col = c % now.size; val k = ((d - (r + col) * .02f) / .4f).coerceIn(0f, 1f); if (k <= 0f) continue
                        val at = Offset(g.left + (col + .5f) * g.step, g.top + (r + .5f) * g.step + (1f - k) * g.step * .3f)
                        val on = c in drag
                        with(ink) { word(now.letters[c].uppercase(), at, g.step * .56f, if (on) Color(0xFF2A1E3A) else searchInk(), FontWeight.Bold, k) }
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Grid size", "Starts a new grid", WordSearch.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; scope.launch { next() } } }
            else Text("Grids grow from 8×8 to 14×14 as the levels go up. Diagonal words arrive at level 23, backwards ones a little later.", color = Look.InkSoft, fontSize = 14.sp, modifier = Modifier.padding(4.dp))
        }
    }
}

@Composable
private fun SearchChip(w: SearchWord, found: Boolean, colour: Color, low: Boolean) {
    Surface(shape = RoundedCornerShape(10.dp), color = if (found) colour.copy(alpha = .5f) else Look.CreamDeep, contentColor = Look.Ink) {
        Text(w.shown.uppercase(), Modifier.padding(horizontal = 8.dp, vertical = 3.dp).semantics { contentDescription = w.shown + if (found) ", found" else "" }, fontSize = if (low) 13.sp else 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black,
            textDecoration = if (found) TextDecoration.LineThrough else null, color = if (found) Look.Ink.copy(alpha = .6f) else Look.Ink)
    }
}

// ==================== THE BOARD ====================

private const val SEARCH_RATIO = .9f
private fun searchInk() = if (Look.dark) Color(0xFFEDE6F7) else Color(0xFF2E2A3E)

private class SearchGeometry(val left: Float, val top: Float, val step: Float, val pad: Float, val board: Offset, val boardSize: Size)
private fun searchGeometry(area: Size, n: Int): SearchGeometry {
    // A clipboard: the sheet is square, with room for the clip above it.
    val w = minOf(area.width, area.height * SEARCH_RATIO); val h = w / SEARCH_RATIO; val board = Offset((area.width - w) / 2, (area.height - h) / 2)
    val pad = w * .07f; val sheet = w - pad * 2; val step = sheet * .94f / n
    val top = board.y + h - pad - sheet + (sheet - step * n) / 2; val left = board.x + pad + (sheet - step * n) / 2
    return SearchGeometry(left, top, step, pad, board, Size(w, h))
}
private fun searchCellAt(area: Size, n: Int, p: Offset): Int? { val g = searchGeometry(area, n); val c = ((p.x - g.left) / g.step).toInt(); val r = ((p.y - g.top) / g.step).toInt(); return if (p.x >= g.left && p.y >= g.top && c in 0 until n && r in 0 until n) r * n + c else null }

/** The line from [start] towards the finger, snapped to the nearest of the eight directions and kept inside the grid. */
private fun searchSnap(area: Size, n: Int, start: Int, p: Offset): List<Int> {
    val g = searchGeometry(area, n); val sx = g.left + (start % n + .5f) * g.step; val sy = g.top + (start / n + .5f) * g.step
    val dx = p.x - sx; val dy = p.y - sy; val dist = kotlin.math.sqrt(dx * dx + dy * dy)
    if (dist < g.step * .45f) return listOf(start)
    val a = ((atan2(dy, dx) / (kotlin.math.PI / 4)).roundToInt() + 8) % 8
    val (dr, dc) = listOf(0 to 1, 1 to 1, 1 to 0, 1 to -1, 0 to -1, -1 to -1, -1 to 0, -1 to 1)[a]
    val unit = if (dr != 0 && dc != 0) g.step * 1.414f else g.step
    var len = (dist / unit).roundToInt()
    val r0 = start / n; val c0 = start % n
    while (len > 0 && (r0 + dr * len !in 0 until n || c0 + dc * len !in 0 until n)) len--
    return (0..len).map { (r0 + dr * it) * n + c0 + dc * it }
}

/** A wooden clipboard with a steel clip, holding a sheet of pale paper with a faint grid. */
private fun DrawScope.drawSearchBoard(g: SearchGeometry, n: Int) {
    val dark = Look.dark; val b = g.board; val s = g.boardSize; val r = CornerRadius(g.pad * .9f)
    drawRoundRect(Color.Black.copy(alpha = .2f), b + Offset(0f, g.pad * .2f), s, r)
    drawRoundRect(Brush.linearGradient(listOf(if (dark) Color(0xFF6B4A33) else Color(0xFFC48A55), if (dark) Color(0xFF52382A) else Color(0xFFA86E3E)), b, b + Offset(s.width, s.height)), b, s, r)
    for (k in 0 until 7) { val y = b.y + s.height * (.1f + k * .13f); drawLine(Color.Black.copy(alpha = .05f), Offset(b.x + g.pad * .3f, y), Offset(b.x + s.width - g.pad * .3f, y + g.pad * .2f), g.pad * .08f) }
    val sheetSide = s.width - g.pad * 2; val sheet = Offset(b.x + g.pad, b.y + s.height - g.pad - sheetSide)
    drawRoundRect(Color.Black.copy(alpha = .12f), sheet + Offset(0f, g.pad * .12f), Size(sheetSide, sheetSide), CornerRadius(g.pad * .3f))
    drawRoundRect(if (dark) Color(0xFF2F2A45) else Color(0xFFF6FBF4), sheet, Size(sheetSide, sheetSide), CornerRadius(g.pad * .3f))
    for (k in 1 until n) { drawLine((if (dark) Color.White else Color(0xFF9BC5B0)).copy(alpha = .14f), Offset(g.left + k * g.step, g.top), Offset(g.left + k * g.step, g.top + n * g.step), 1f); drawLine((if (dark) Color.White else Color(0xFF9BC5B0)).copy(alpha = .14f), Offset(g.left, g.top + k * g.step), Offset(g.left + n * g.step, g.top + k * g.step), 1f) }
    // The clip.
    val cw = s.width * .36f; val ch = g.pad * 1.5f; val clip = Offset(b.x + (s.width - cw) / 2, sheet.y - ch * .55f)
    drawRoundRect(Color.Black.copy(alpha = .22f), clip + Offset(0f, ch * .12f), Size(cw, ch), CornerRadius(ch * .3f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE7EBF0), Color(0xFF9AA3AE)), clip.y, clip.y + ch), clip, Size(cw, ch), CornerRadius(ch * .3f))
    drawRoundRect(Color(0xFF7D8590), clip + Offset(cw * .3f, -ch * .35f), Size(cw * .4f, ch * .55f), CornerRadius(ch * .25f), style = Stroke(ch * .16f))
}

/** A soft rounded band over [cells]. [grow] stretches a new band out from its first letter. */
private fun DrawScope.drawSearchBand(g: SearchGeometry, n: Int, cells: List<Int>, colour: Color, alpha: Float, grow: Float) {
    if (cells.isEmpty()) return
    fun at(c: Int) = Offset(g.left + (c % n + .5f) * g.step, g.top + (c / n + .5f) * g.step)
    val a = at(cells.first()); val e = at(cells.last()); val end = a + (e - a) * grow.coerceIn(0f, 1.1f)
    drawLine(colour.copy(alpha = alpha), a, end, g.step * .78f, StrokeCap.Round)
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.searchMini(ink: PuzzleInk, w: Float, at: Offset, bands: List<Pair<List<Int>, Color>>, drag: List<Int> = emptyList(), glowAt: Int = -1) {
    val n = 6; val letters = "SUNCAT" + "OWLFOX" + "MBIRDE" + "OAKERN" + "NSTARA" + "FISHEP"
    translate(at.x, at.y) {
        val area = Size(w, w / SEARCH_RATIO); val g = searchGeometry(area, n)
        drawSearchBoard(g, n)
        for ((cells, c) in bands) drawSearchBand(g, n, cells, c, .55f, 1f)
        if (drag.isNotEmpty()) drawSearchBand(g, n, drag, Look.Plum, .3f, 1f)
        if (glowAt >= 0) drawCircle(Look.Honey, g.step * .44f, Offset(g.left + (glowAt % n + .5f) * g.step, g.top + (glowAt / n + .5f) * g.step), style = Stroke(g.step * .09f))
        for (c in 0 until n * n) with(ink) { word(letters[c].toString(), Offset(g.left + (c % n + .5f) * g.step, g.top + (c / n + .5f) * g.step), g.step * .56f, Color(0xFF2E2A3E), FontWeight.Bold) }
    }
}

internal val WordSearchCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = minOf(size.width * .6f, size.height * .9f * SEARCH_RATIO)
    searchMini(ink, w, Offset((size.width - w) / 2, (size.height - w / SEARCH_RATIO) / 2), listOf(listOf(0, 1, 2) to SearchBands[0], listOf(3, 4, 5) to SearchBands[1], listOf(13, 14, 15, 16) to SearchBands[2]))
}

internal val WordSearchGuide = listOf(
    GuidePage("Drag across a word", "Find the words from the list in the letters. Put your finger on the first letter and slide to the last.", 4.4f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .62f, size.height * .86f * SEARCH_RATIO); val at = Offset((size.width - w) / 2, size.height * .04f)
        val k = ((t - .6f) / 1.2f).coerceIn(0f, 1f); val cells = listOf(13, 14, 15, 16).take((k * 4).toInt().coerceAtLeast(if (t > .6f) 1 else 0))
        searchMini(ink, w, at, if (t > 2.0f) listOf(listOf(13, 14, 15, 16) to SearchBands[2]) else emptyList(), if (t <= 2.0f) cells else emptyList())
        val g = searchGeometry(Size(w, w / SEARCH_RATIO), 6); val x = 1 + k * 3
        drawFinger(at + Offset(g.left + (x + .55f) * g.step, g.top + 2.7f * g.step), size.width * .1f, smooth(t, .2f, .5f) * (1f - smooth(t, 2.2f, 2.6f)), t in .6f..2.0f)
    },
    GuidePage("Any of eight ways", "Words run across, down or on a slant. In bigger grids some run backwards too.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .62f, size.height * .86f * SEARCH_RATIO); val at = Offset((size.width - w) / 2, size.height * .04f)
        val bands = listOf(listOf(0, 1, 2) to SearchBands[0], listOf(6, 7, 8) to SearchBands[1], listOf(9, 10, 11) to SearchBands[3], listOf(30, 31, 32, 33) to SearchBands[4], listOf(25, 26, 27, 28) to SearchBands[5])
        searchMini(ink, w, at, bands.take((t / .6f).toInt().coerceIn(0, bands.size)))
    },
    GuidePage("Found words light up", "Each word keeps its colour on the board and is crossed off the list. Find them all to finish.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .5f, size.height * .7f * SEARCH_RATIO); val at = Offset(size.width * .06f, size.height * .1f)
        searchMini(ink, w, at, listOf(listOf(3, 4, 5) to SearchBands[1], listOf(13, 14, 15, 16) to SearchBands[2]))
        val words = listOf("BIRD" to true, "CAT" to true, "FOX" to (t > 1.5f), "STAR" to false); val x = size.width * .62f
        for ((i, p) in words.withIndex()) { val y = size.height * (.2f + i * .17f); drawRoundRect(if (p.second) SearchBands[i + 1].copy(alpha = .5f) else Look.Cream, Offset(x, y), Size(size.width * .3f, size.height * .12f), CornerRadius(size.height * .03f)); with(ink) { word(p.first, Offset(x + size.width * .15f, y + size.height * .06f), size.height * .06f, Look.Ink, FontWeight.Black) }; if (p.second) drawLine(Look.Ink, Offset(x + size.width * .06f, y + size.height * .06f), Offset(x + size.width * .24f, y + size.height * .06f), size.height * .008f) }
    },
    GuidePage("A nudge when stuck", "Hint makes a word's first letter glow and says which way it runs. Grids grow as you go, and Endless never stops.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .62f, size.height * .86f * SEARCH_RATIO); val at = Offset((size.width - w) / 2, size.height * .04f)
        searchMini(ink, w, at, listOf(listOf(3, 4, 5) to SearchBands[1]), glowAt = if ((t * 2).toInt() % 2 == 0) 25 else -1)
    }
)
