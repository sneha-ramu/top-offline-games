package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.StackBlock
import com.topgames.core.games.WordCommon
import com.topgames.core.games.WordStack
import com.topgames.core.games.WordStackState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Word Stack: wooden toy blocks drop from a bucket into a stone well. Tap or trace blocks that touch to spell words;
// they pop and the blocks above tumble down. Clear the goal before the well is full.

@Composable
internal fun WordStackGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val saved = rememberSavedGame<WordStackState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cols.size == WordStack.COLS && it.cols.all { c -> c.size <= WordStack.ROWS } && !WordStack.over(it) }
        val first = remember(session) { saved ?: if (endless) WordStack.endless(Random.nextInt(1, Int.MAX_VALUE)) else WordStack.new(level, Random.nextInt(1, Int.MAX_VALUE)) }
        WordStackTable(game, state, store, endless, first, saved != null)
    }
}

/** Where the well and its blocks are. Rows count from the bottom. */
private class StackSpace(val size: Size) {
    val wall = size.width * .075f
    val inner = Rect(wall, size.height * .13f, size.width - wall, size.height * .985f)
    val cell = min(inner.width / WordStack.COLS, inner.height / WordStack.ROWS)
    val left = inner.center.x - cell * WordStack.COLS / 2
    val floor = inner.bottom - (inner.height - cell * WordStack.ROWS) * .5f
    val beamY = size.height * .045f
    fun at(col: Int, row: Float) = Offset(left + (col + .5f) * cell, floor - (row + .5f) * cell)
    fun hit(p: Offset): Pair<Int, Int>? {
        val c = ((p.x - left) / cell).toInt(); val r = ((floor - p.y) / cell).toInt()
        return if (p.x < left || c !in 0 until WordStack.COLS || p.y > floor + cell * .3f || r !in 0 until WordStack.ROWS + 1) null else c to r.coerceAtMost(WordStack.ROWS - 1)
    }
    /** Like [hit] but only near the middle of a block, so tracing past a corner does not catch its neighbour. */
    fun core(p: Offset): Pair<Int, Int>? { val h = hit(p) ?: return null; val m = at(h.first, h.second.toFloat()); return if ((p - m).getDistance() < cell * .42f) h else null }
}

private class StackGhost(val b: StackBlock, val at: Offset)

@Composable
private fun WordStackTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean, first: WordStackState, resumed: Boolean) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    val left = remember(session) { floatArrayOf(first.wait) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now.copy(wait = left[0]) }
    var started by remember(session) { mutableStateOf(false) }; var paused by remember(session) { mutableStateOf(false) }; var finished by remember(session) { mutableStateOf(false) }
    var roundUp by remember(session) { mutableStateOf(false) }
    var path by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var hinted by remember(session) { mutableStateOf<List<Int>>(emptyList()) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var frame by remember { mutableStateOf(0L) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    val rows = remember(session) { HashMap<Int, Animatable<Float, AnimationVector1D>>() }; val fresh = remember(session) { booleanArrayOf(false) }
    val ghosts = remember(session) { mutableStateListOf<StackGhost>() }; val pop = remember(session) { Animatable(1f) }
    val shake = remember(session) { Animatable(0f) }; val lift = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }
    val wobble = remember(session) { Animatable(0f) }
    val running = started && !paused && !finished && !WordStack.over(now)
    fun isRunning() = started && !paused && !finished && !WordStack.over(now)
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(600)); glow.animateTo(0f, tween(600)) } }

    // Every block glides to its row: a new one falls from the bucket, the ones above a cleared word tumble down.
    LaunchedEffect(now.cols) {
        val live = HashSet<Int>()
        for ((c, col) in now.cols.withIndex()) for ((r, b) in col.withIndex()) {
            live += b.id; val a = rows[b.id]; val to = r.toFloat()
            // Animations run in the screen's scope, so a block landing meanwhile never stops a fall halfway.
            if (a == null) rows[b.id] = Animatable(if (started && fresh[0]) WordStack.ROWS + .9f else to).also { na -> if (na.value != to) scope.launch { na.animateTo(to, spring(dampingRatio = .55f, stiffness = 380f)) } }
            else if (a.targetValue != to || (!a.isRunning && a.value != to)) scope.launch { a.animateTo(to, spring(dampingRatio = .6f, stiffness = 300f)) }
        }
        rows.keys.retainAll(live); fresh[0] = true
    }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1700); note = null } }

    fun finish() {
        if (finished) return
        finished = true; path = emptyList(); hinted = emptyList()
        val won = WordStack.won(now); if (!now.settled) now = now.copy(settled = true)
        scope.launch {
            if (won) {
                delay(300); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val sp = StackSpace(boardPx)
                for ((c, col) in now.cols.withIndex()) for ((r, b) in col.withIndex()) launch { delay(((c + r) * 45).toLong()); sparks.burst(sp.at(c, r.toFloat()), stackColour(b.ch), sp.cell * .5f, 3, .6f) }
                for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .6f); delay(105) }
                cheer = WordStack.praise(now); delay(1300)
                kept = false; store.recordVaultWin(game, now.score, WordStack.praise(now), WordStack.stars(now))
            } else {
                store.playClip("word_no.wav", -5, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch { wobble.snapTo(1f); wobble.animateTo(0f, tween(900, easing = LinearEasing)) }
                delay(1400)
                if (endless) { store.updateVaultBestScore(game, now.score); roundUp = true }
                else { kept = false; store.recordVaultLoss(game, "The well is full", "Look for short words near the top, and Mix stirs the letters when none are left.") }
            }
        }
    }
    LaunchedEffect(session) { if (WordStack.over(now)) { started = true; finish() } }

    // The clock: the next block drops when its wait runs out. Only drops and words change the saved state.
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { t ->
            val dt = ((t - last) / 1e9f).coerceIn(0f, .1f); last = t; frame = t
            val (u, landed) = WordStack.tick(now.copy(wait = left[0]), dt)
            left[0] = u.wait
            if (landed != null) {
                now = u; path = path.filter { WordStack.where(u, it) != null }
                store.playClip("tile_set.wav", Random.nextInt(-2, 3), .45f)
                if (WordStack.danger(u) >= 1f) { scope.launch { wobble.snapTo(.5f); wobble.animateTo(0f, tween(500)) } }
                if (WordStack.full(u)) finish()
            }
        }
    }

    fun send() {
        if (!isRunning() || path.isEmpty()) return
        when (val t = WordStack.send(now, path)) {
            is WordStack.Try.Refused -> { say(t.why); store.playClip("word_no.wav", gain = .4f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(380, easing = LinearEasing)) } }
            is WordStack.Try.Found -> {
                val sp = StackSpace(boardPx); val wasPath = path
                ghosts.clear(); for (id in wasPath) { val (c, r) = WordStack.where(now, id) ?: continue; val b = WordStack.block(now, id)!!; val p = sp.at(c, rows[id]?.value ?: r.toFloat()); ghosts += StackGhost(b, p); sparks.burst(p, stackColour(b.ch), sp.cell * .55f, 6, .9f) }
                val mid = ghosts.fold(Offset.Zero) { a, g -> a + g.at } / ghosts.size.coerceAtLeast(1).toFloat()
                now = t.state; left[0] = maxOf(left[0], .6f); path = emptyList(); hinted = emptyList()
                scope.launch { pop.snapTo(0f); pop.animateTo(1f, tween(420, easing = FastOutSlowInEasing)); ghosts.clear() }
                sparks.say("${t.word.uppercase()} +${t.points}", mid, if (t.points >= 100) Color(0xFFFFD45E) else Color.White, t.word.length >= 5)
                store.playClip("word_found_${(t.word.length - 2).coerceIn(1, 3)}.wav", gain = .6f); store.playClip("squish_pop_${Random.nextInt(1, 5)}.wav", gain = .35f)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (t.word.length >= 6) cheer = "Super word!".also { scope.launch { delay(1100); if (cheer == it) cheer = null } }
                if (WordStack.won(now)) finish()
            }
        }
    }
    fun tapBlock(id: Int) {
        if (!isRunning()) return
        hinted = emptyList()
        when {
            path.lastOrNull() == id && path.size >= 3 -> { send(); return }
            id in path -> { path = path.take(path.indexOf(id) + 1); store.playClip("word_back.wav", gain = .35f) }
            WordStack.canAdd(now, path, id) -> { path = path + id; store.playClip("anagram_tile.wav", path.size.coerceAtMost(9), .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .45f, stiffness = 600f)) } }
            else -> { path = listOf(id); store.playClip("anagram_tile.wav", 1, .5f); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .45f, stiffness = 600f)) } }
        }
    }
    fun mix() {
        if (!isRunning() || now.mixes <= 0) return
        now = WordStack.mix(now, WordCommon.prefixes()); path = emptyList(); hinted = emptyList(); store.playClip("wheel_shuffle.wav", gain = .55f)
        scope.launch { wobble.snapTo(.6f); wobble.animateTo(0f, tween(500)) }
    }
    fun hint() {
        if (!isRunning() || now.hints <= 0) return
        val h = WordStack.hint(now, WordCommon.prefixes()) ?: run { say("No word here. Try Mix"); return }
        now = h.first; hinted = h.second; path = emptyList(); store.playClip("marimba_win_note.wav", -5, .5f)
    }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            !running -> if (k == Key.Enter || k == Key.Spacebar) { if (!finished) { started = true; paused = false }; true } else false
            c != null -> {
                // Typing a letter adds the nearest touching block with that letter.
                val cand = now.cols.flatten().filter { it.ch == c && WordStack.canAdd(now, path, it.id) }
                cand.firstOrNull()?.let { tapBlock(it.id) } ?: store.playClip("word_no.wav", gain = .25f); true
            }
            k == Key.Enter || k == Key.NumPadEnter -> { send(); true }
            k == Key.Backspace -> { path = path.dropLast(1); true }
            k == Key.Escape -> { paused = true; true }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        GameTable(
            ratio = { wide -> if (wide) .80f else .70f }, side = if (low) 320.dp else 360.dp,
            top = { m, _ ->
                if (endless) GoalCard(m, "Endless  ·  ${now.words} ${if (now.words == 1) "word" else "words"}", if (now.longest.isEmpty()) "Keep the well from filling" else "Longest: ${now.longest.uppercase()}", null, badge = "${now.score}", badgeLabel = "points")
                else GoalCard(m, "Level ${now.level}  ·  Clear ${now.goal} words", if (WordStack.won(now)) "Goal reached!" else "${now.words} of ${now.goal} words", now.words / now.goal.toFloat(),
                    badge = "${(now.goal - now.words).coerceAtLeast(0)}", badgeLabel = "to go")
            },
            tools = { m, wide ->
                Column(m, verticalArrangement = Arrangement.spacedBy(if (low || short) 6.dp else 9.dp)) {
                    val word = WordStack.spell(now, path)
                    LookButton(if (path.isEmpty()) "Tap blocks that touch" else if (path.size < 3) word.uppercase() else "Play ${word.uppercase()}", Modifier.fillMaxWidth(), height = if (low) 46.dp else if (short) 50.dp else 58.dp) { send() }
                    val list = listOf(
                        PuzzleTool(Icons.Rounded.Shuffle, "Mix", ready = running && now.mixes > 0, left = now.mixes) { mix() },
                        PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = running && now.hints > 0, left = now.hints) { hint() },
                        PuzzleTool(Icons.Rounded.Pause, "Pause", ready = running) { paused = true; store.playTap() },
                    ) + if (!state.dailyModeActive) listOf(endlessTool(store, game.id, endless, true)) else emptyList()
                    if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                    else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { list.forEach { t -> ToolTile(Modifier.weight(1f), t.icon, t.label, left = t.left, ready = t.ready, onClick = t.onClick) } }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = stackReading(now, path) }
                    .pointerInput(session) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val sp = StackSpace(Size(size.width.toFloat(), size.height.toFloat()))
                            val first = sp.hit(down.position)?.let { (c, r) -> now.cols[c].getOrNull(r)?.id }
                            if (first == null) return@awaitEachGesture
                            if (!isRunning()) return@awaitEachGesture
                            down.consume(); tapBlock(first); var moved = false
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                                if (!ch.pressed) break
                                val h = sp.core(ch.position) ?: continue; val id = now.cols[h.first].getOrNull(h.second)?.id ?: continue
                                if (id != path.lastOrNull()) {
                                    if (!moved && path.lastOrNull() != first) continue
                                    moved = true
                                    if (path.size >= 2 && path[path.size - 2] == id) { path = path.dropLast(1); store.playClip("word_back.wav", gain = .3f) }
                                    else if (WordStack.canAdd(now, path, id)) { path = path + id; store.playClip("anagram_tile.wav", path.size.coerceAtMost(9), .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                }
                            }
                            // A trace sends itself when the finger lifts; a tap waits for more.
                            if (moved && path.size >= 3) send()
                        }
                    }) {
                    frame; val sp = StackSpace(size)
                    drawStackWell(ink, sp, now, StackLook(glow.value, wobble.value, if (running || !started) left[0] / now.pace else 1f, started))
                    val jig = sin(shake.value * 30f) * shake.value * sp.cell * .1f
                    for ((c, col) in now.cols.withIndex()) for ((r, b) in col.withIndex()) {
                        val rr = rows[b.id]?.value ?: r.toFloat(); val k = path.indexOf(b.id); val on = k >= 0
                        val p = sp.at(c, rr) + Offset(if (on) jig else 0f, if (on) -sp.cell * .06f * (if (k == path.lastIndex) lift.value else 1f) else 0f)
                        drawStackBlock(ink, p, sp.cell, b, if (on) 1f else 0f, if (b.id in hinted) (if (b.id == hinted.first()) .55f + .45f * glow.value else .45f) else 0f)
                    }
                    if (path.size >= 2) {
                        val pts = path.mapNotNull { id -> WordStack.where(now, id)?.let { (c, r) -> sp.at(c, rows[id]?.value ?: r.toFloat()) } }
                        val line = Path().apply { pts.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
                        drawPath(line, Color(0xFFFFC94A).copy(alpha = .55f), style = Stroke(sp.cell * .16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(line, Color.White.copy(alpha = .6f), style = Stroke(sp.cell * .05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    for (g in ghosts) { val k = pop.value; scale(1f + .45f * k, g.at) { drawStackBlock(ink, g.at, sp.cell, g.b, 1f, 0f, 1f - k) } }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 4.dp)) { WordNote(note) }
                Cheer(cheer)
                StackStartCard(!started || paused, if (endless) "Endless" else "Level ${now.level}  ·  Clear ${now.goal} words",
                    if (started || resumed) "Ready when you are." else "Tap blocks that touch to spell words. Clear ${if (endless) "words" else "the goal"} before the well is full.",
                    if (started || resumed) "Carry on" else "Start") { started = true; paused = false; store.playTap() }
                if (roundUp) RoundCard(true, 0, Mood.HAPPY, "The well is full", "${now.words} ${if (now.words == 1) "word" else "words"} and ${now.score} points. Longest: ${now.longest.uppercase().ifEmpty { "none" }}.", null, "You" to "Computer", "Play again") {
                    rows.clear(); fresh[0] = false; now = WordStack.endless(Random.nextInt(1, Int.MAX_VALUE)); left[0] = now.wait; roundUp = false; finished = false; started = true; store.playTap()
                }
            }
        }
    } }
}

private fun stackReading(s: WordStackState, path: List<Int>): String =
    "Word Stack well. " + (WordStack.ROWS - 1 downTo 0).joinToString(". ") { r -> "Row ${r + 1}: " + (0 until WordStack.COLS).joinToString(" ") { c -> s.cols[c].getOrNull(r)?.ch?.uppercase() ?: "empty" } } +
        (if (path.isNotEmpty()) ". Picked: ${WordStack.spell(s, path).uppercase()}" else "")

/** Over the well before it starts and while it rests: what to do, and a button to go. */
@Composable
private fun BoxScope.StackStartCard(show: Boolean, title: String, line: String, button: String, onGo: () -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .7f, stiffness = 420f)); if (k < .01f) return
    val ink = rememberPuzzleInk()
    Box(Modifier.matchParentSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
        Surface(Modifier.padding(18.dp).widthIn(max = 320.dp).graphicsLayer { scaleX = .85f + .15f * k; scaleY = scaleX }, shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 16.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.size(width = 120.dp, height = 44.dp)) { for ((i, c) in "word".withIndex()) drawStackBlock(ink, Offset(size.width * (.14f + .24f * i), size.height * .52f - (if (i % 2 == 0) 0f else size.height * .06f)), size.height * .9f, StackBlock(i, c, i == 3), 0f, 0f) }
                Text(title, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(line, fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton(button, Modifier.fillMaxWidth().padding(top = 4.dp), height = 48.dp, onClick = onGo)
            }
        }
    }
}

// ==================== DRAWING ====================

private class StackLook(val glow: Float, val wobble: Float, val wait: Float, val started: Boolean)

private val StackFaces = listOf(Color(0xFFE8546B), Color(0xFF3D8BD9), Color(0xFF3FAE6A), Color(0xFFF29A2E), Color(0xFF8E5BD6), Color(0xFF1FA6A0))
private fun stackColour(c: Char): Color = if (c in "aeiou") StackFaces[0] else StackFaces[1 + (c - 'a') % 5]

/** The stone well: brick walls, a dark shaft with water at the bottom, the beam and the bucket holding the next block. */
private fun DrawScope.drawStackWell(ink: PuzzleInk?, sp: StackSpace, s: WordStackState, l: StackLook) {
    val dark = Look.dark; val w = size.width; val h = size.height; val inner = sp.inner; val jig = sin(l.wobble * 40f) * l.wobble * sp.cell * .06f
    translate(jig, 0f) {
        // Shadow, walls and the shaft.
        drawRoundRect(Color.Black.copy(alpha = .22f), Offset(w * .01f, inner.top + h * .015f), Size(w * .98f, inner.height + h * .01f), CornerRadius(sp.wall * .6f))
        val stone = if (dark) listOf(Color(0xFF6E6A86), Color(0xFF4C4865)) else listOf(Color(0xFFC9C0B2), Color(0xFF9C9284))
        for (side in 0..1) {
            val x0 = if (side == 0) 0f else w - sp.wall; val rect = Rect(x0, inner.top - sp.wall * .3f, x0 + sp.wall, inner.bottom + sp.wall * .2f)
            drawRoundRect(Brush.horizontalGradient(if (side == 0) stone else stone.reversed(), rect.left, rect.right), rect.topLeft, rect.size, CornerRadius(sp.wall * .3f))
            val bh = sp.cell * .55f; var y = rect.top; var k = 0
            while (y < rect.bottom - bh * .3f) { drawLine(Color.Black.copy(alpha = .16f), Offset(rect.left, y), Offset(rect.right, y), 1.2f); val off = if (k % 2 == 0) .35f else .7f; drawLine(Color.Black.copy(alpha = .13f), Offset(rect.left + rect.width * off, y), Offset(rect.left + rect.width * off, y + bh), 1.2f); drawLine(Color.White.copy(alpha = .16f), Offset(rect.left + 2f, y + 2f), Offset(rect.right - 2f, y + 2f), 1f); y += bh; k++ }
        }
        val shaft = Path().apply { addRoundRect(RoundRect(inner, CornerRadius(sp.cell * .15f))) }
        drawPath(shaft, Brush.verticalGradient(if (dark) listOf(Color(0xFF1A1636), Color(0xFF231C47), Color(0xFF13233A)) else listOf(Color(0xFF3B3557), Color(0xFF2C2A4A), Color(0xFF1E3550)), inner.top, inner.bottom))
        clipPath(shaft) {
            // Faint brick lines inside, and a little water shining at the bottom.
            var y = inner.top + sp.cell * .3f; while (y < inner.bottom) { drawLine(Color.White.copy(alpha = .035f), Offset(inner.left, y), Offset(inner.right, y), 1f); y += sp.cell * .55f }
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF3FA7C9).copy(alpha = .35f)), inner.bottom - sp.cell * .8f, inner.bottom), Offset(inner.left, inner.bottom - sp.cell * .8f), Size(inner.width, sp.cell * .8f))
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .35f)), inner.left, inner.right), inner.topLeft, inner.size)
            // A warning glow when a column nears the top.
            val d = WordStack.danger(s); if (d >= .78f) drawRect(Brush.verticalGradient(listOf(Color(0xFFFF4D5E).copy(alpha = (.18f + .22f * l.glow) * ((d - .7f) / .3f).coerceIn(0f, 1f)), Color.Transparent), inner.top, inner.top + sp.cell * 2.2f), inner.topLeft, Size(inner.width, sp.cell * 2.2f))
            // Thin column guides.
            for (c in 1 until WordStack.COLS) { val x = sp.left + c * sp.cell; drawLine(Color.White.copy(alpha = .04f), Offset(x, inner.top), Offset(x, inner.bottom), 1f) }
        }
        drawRoundRect(Color.White.copy(alpha = if (dark) .15f else .25f), inner.topLeft, inner.size, CornerRadius(sp.cell * .15f), style = Stroke(1.5f))
        // The wooden beam across the top, with two posts.
        val by = sp.beamY; val bt = sp.cell * .32f
        for (x in listOf(sp.wall * .5f, w - sp.wall * .5f)) drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF9C6A3F), Color(0xFF6A4222)), x - bt * .45f, x + bt * .45f), Offset(x - bt * .45f, by), Size(bt * .9f, inner.top - by + sp.wall * .2f), CornerRadius(bt * .2f))
        drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, by + bt * .25f), Size(w, bt), CornerRadius(bt * .4f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB27D4B), Color(0xFF7A4E2A)), by, by + bt), Offset(0f, by), Size(w, bt), CornerRadius(bt * .4f))
        drawLine(Color.White.copy(alpha = .25f), Offset(bt, by + bt * .2f), Offset(w - bt, by + bt * .2f), bt * .08f)
        // The bucket slides over the column where the next block will drop; it sways more as the drop comes.
        if (!WordStack.over(s)) {
            val x = sp.at(s.nextCol, 0f).x; val ready = (1f - l.wait).coerceIn(0f, 1f); val sway = sin(stackSeconds() * 9f) * ready * ready * sp.cell * .06f
            val top = Offset(x, by + bt * .5f); val bucket = Offset(x + sway, inner.top - sp.cell * .55f)
            drawCircle(Color.Black.copy(alpha = .25f), sp.cell * .5f, bucket + Offset(0f, sp.cell * .06f))
            drawStackBlock(ink, bucket, sp.cell * .78f, s.next, 0f, 0f)
            // A ring that fills while the drop comes nearer.
            val rr = sp.cell * .52f
            drawArc(Color.White.copy(alpha = .25f), -90f, 360f, false, bucket - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(sp.cell * .05f))
            drawArc(if (ready > .75f) Color(0xFFFF8A5B) else Color(0xFFFFC94A), -90f, 360f * ready, false, bucket - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(sp.cell * .06f, cap = StrokeCap.Round))
        }
    }
}

/** The time in seconds, for gentle sways that need no state of their own. */
private fun stackSeconds(): Float = (StackEpoch.elapsedNow().inWholeMilliseconds % 100_000L) / 1000f
private val StackEpoch = kotlin.time.TimeSource.Monotonic.markNow()

/** A wooden toy block: a coloured frame with a bevel, a pale face, the letter and its value. [picked] lifts it and rings it in gold. */
private fun DrawScope.drawStackBlock(ink: PuzzleInk?, c: Offset, s: Float, b: StackBlock, picked: Float, hint: Float, alpha: Float = 1f) {
    if (alpha <= .01f) return
    val z = s * .92f; val o = c - Offset(z / 2, z / 2); val r = CornerRadius(z * .16f); val col = if (b.gold) Color(0xFFE5A823) else stackColour(b.ch)
    drawRoundRect(Color.Black.copy(alpha = .32f * alpha), o + Offset(z * .03f, z * .08f), Size(z, z), r)
    drawRoundRect(lerp(col, Color.Black, .32f), o, Size(z, z), r, alpha = alpha)
    drawRoundRect(Brush.linearGradient(listOf(lerp(col, Color.White, .35f), col), o, o + Offset(z, z)), o, Size(z, z * .93f), r, alpha = alpha)
    val f = z * .14f; val fo = o + Offset(f, f * .85f); val fs = Size(z - 2 * f, z * .93f - 2 * f)
    drawRoundRect(Brush.verticalGradient(if (b.gold) listOf(Color(0xFFFFF5CF), Color(0xFFFFE08A)) else listOf(Color(0xFFFFFCF3), Color(0xFFF1E6D2)), fo.y, fo.y + fs.height), fo, fs, CornerRadius(z * .09f), alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = .45f * alpha), o + Offset(z * .1f, z * .04f), Size(z * .55f, z * .06f), CornerRadius(z * .03f))
    if (picked > 0f) drawRoundRect(Color(0xFFFFC94A).copy(alpha = picked * alpha), o - Offset(z * .05f, z * .05f), Size(z * 1.1f, z * 1.06f), CornerRadius(z * .2f), style = Stroke(z * .08f))
    if (hint > 0f) drawRoundRect(Color(0xFF7CF0B0).copy(alpha = hint * alpha), o - Offset(z * .06f, z * .06f), Size(z * 1.12f, z * 1.08f), CornerRadius(z * .2f), style = Stroke(z * .07f))
    if (ink != null) with(ink) {
        word(b.ch.uppercase(), fo + Offset(fs.width / 2, fs.height * .47f), fs.height * .72f, lerp(col, Color.Black, .45f), FontWeight.Black, alpha)
        word("${WordStack.value(b.ch)}", fo + Offset(fs.width * .86f, fs.height * .84f), fs.height * .22f, lerp(col, Color.Black, .25f), FontWeight.Bold, alpha)
    }
}

// ==================== COVER AND GUIDE ====================

private fun stackSample(): WordStackState {
    val cols = listOf("tsa", "reo", "wnit", "dola", "eps", "rk").mapIndexed { ci, w -> w.mapIndexed { r, ch -> StackBlock(ci * 10 + r, ch, ci == 3 && r == 1) } }
    return WordStackState(cols, StackBlock(99, 'e'), 2, 1.5f, 3f, "", 100, 1, goal = 6, words = 2)
}

private fun DrawScope.stackMini(ink: PuzzleInk, s: WordStackState, path: List<Int> = emptyList(), hinted: List<Int> = emptyList(), glow: Float = 0f, scaleBy: Float = .92f, drop: Float = 1f) {
    val h = size.height * scaleBy; val w = h * .70f
    translate((size.width - w) / 2, (size.height - h) / 2) {
        val sp = StackSpace(Size(w, h)); drawStackWell(ink, sp, s, StackLook(glow, 0f, .4f, true))
        for ((c, col) in s.cols.withIndex()) for ((r, b) in col.withIndex()) {
            val last = b.id == 99; val rr = if (last) r + (1f - drop) * (WordStack.ROWS - r + .9f) else r.toFloat()
            drawStackBlock(ink, sp.at(c, rr) - Offset(0f, if (b.id in path) sp.cell * .06f else 0f), sp.cell, b, if (b.id in path) 1f else 0f, if (b.id in hinted) .5f + .5f * glow else 0f)
        }
        if (path.size >= 2) { val pts = path.mapNotNull { id -> s.cols.withIndex().firstNotNullOfOrNull { (c, col) -> col.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { sp.at(c, it.toFloat()) - Offset(0f, sp.cell * .06f) } } }
            drawPath(Path().apply { pts.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }, Color(0xFFFFC94A).copy(alpha = .6f), style = Stroke(sp.cell * .16f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

internal val WordStackCover: DrawScope.(TextMeasurer) -> Unit = { m -> stackMini(PuzzleInk(m), stackSample(), path = listOf(0, 1, 2), scaleBy = .9f) }

internal val WordStackGuide = listOf(
    GuidePage("Spell with touching blocks", "Tap blocks that touch, side by side or corner to corner, or trace them with a finger.", 3.8f) { t, m ->
        val n = ((t - .3f) / .5f).toInt().coerceIn(0, 3); stackMini(PuzzleInk(m), stackSample(), path = listOf(0, 1, 2).take(n))
    },
    GuidePage("Pop and tumble", "A real word pops, and the blocks above fall down into the gap.", 3.4f) { t, m ->
        val s = stackSample(); val gone = t > 1.2f
        val cut = if (gone) s.copy(cols = s.cols.mapIndexed { i, c -> if (i == 2) c.drop(1) else if (i == 1) c.drop(1) else if (i == 0) c.drop(1) else c }) else s
        stackMini(PuzzleInk(m), cut, path = if (gone) emptyList() else listOf(0, 10, 20))
    },
    GuidePage("Watch the bucket", "A new block drops from the bucket when its ring is full. Keep the well from filling up.", 3.6f) { t, m ->
        val s = stackSample(); val k = smooth(t, 1.4f, 1.9f); val dropped = s.copy(cols = s.cols.mapIndexed { i, c -> if (i == 2 && t > 1.4f) c + StackBlock(99, 'e') else c })
        stackMini(PuzzleInk(m), dropped, drop = k)
    },
    GuidePage("Mix, hints and Endless", "Mix stirs the letters and Hint lights a word. Gold blocks score double. Endless keeps on dropping.", 3.6f) { t, m ->
        stackMini(PuzzleInk(m), stackSample(), hinted = listOf(30, 31, 32), glow = (sin(t * 4f) + 1f) / 2f)
    }
)
