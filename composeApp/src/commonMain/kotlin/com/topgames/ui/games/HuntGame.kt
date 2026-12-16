package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.Hunt
import com.topgames.core.games.HuntFrac
import com.topgames.core.games.HuntState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Number Hunt: pastel tiles on a navy tray to tap in order, and on every third level, four cards to make 24.

@Composable
internal fun HuntGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    val prefs = rememberPuzzlePrefs(store, state)
    key(endless, prefs.number("mode", 0)) {
        val mode = prefs.number("mode", 0)
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val saved = rememberSavedGame<HuntState>(store, game.id, session) {
            it.endless == endless && (if (endless) it.mode == mode else it.level == level && it.mode == (if (Hunt.isMake24(level)) 1 else 0)) &&
                (if (it.mode == 0) it.cells.size == it.size * it.size && it.cells.sorted() == (1..it.size * it.size).toList() else it.deal.size == 4 && it.nums.isNotEmpty())
        }
        val first = remember(session) { saved ?: if (endless) Hunt.endless(Random.nextInt(1, Int.MAX_VALUE), mode) else Hunt.new(level) }
        HuntTable(game, store, session, endless, first, prefs)
    }
}

private object HuntTone {
    val tray get() = if (Look.dark) Color(0xFF141B3A) else Color(0xFF22306B)
    val trayLow get() = if (Look.dark) Color(0xFF0C1128) else Color(0xFF17214F)
    val rim get() = if (Look.dark) Color(0xFF3B4A8C) else Color(0xFF5B6CC2)
    val pastels = listOf(Color(0xFFFFD6E0), Color(0xFFD7F0FF), Color(0xFFFFF1C9), Color(0xFFDDF7DF), Color(0xFFE9DDFF), Color(0xFFFFE2CC))
    val ink = Color(0xFF26214A)
}

@Composable
private fun HuntTable(game: VaultGame, store: TopGamesStore, session: Long, endless: Boolean, first: HuntState, prefs: PuzzlePrefs) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    AutoSaveGame(store, game.id, session, inProgress = !now.settled) { now }
    var options by remember { mutableStateOf(false) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }
    var hintText by remember(session) { mutableStateOf<String?>(null) }
    var note by remember(session) { mutableStateOf<String?>(null) }
    var pick by remember(session) { mutableStateOf(-1) }; var op by remember(session) { mutableStateOf(-1) }
    val miss = remember(session) { mutableStateMapOf<Int, Animatable<Float, *>>() }
    val running = now.mode == 0 && now.found > 0 && !Hunt.gridDone(now) && !now.settled

    // The grid clock runs from the first right tap to the last.
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = androidx.compose.runtime.withFrameNanos { it }
        while (isActive) { val t = androidx.compose.runtime.withFrameNanos { it }; val dt = ((t - last) / 1_000_000).toInt().coerceIn(0, 100); last = t; now = Hunt.tick(now, dt) }
    }
    fun say(w: String) { note = w; scope.launch { delay(1600); if (note == w) note = null } }

    fun finishGrid(done: HuntState) {
        store.playClip("hunt_join.wav", 4, .6f)
        sparks.burst(Offset(boardSize.width / 2, boardSize.height / 2), Color(0xFFFFD45E), boardSize.width / 5f, 18, 1f)
        if (endless) {
            val key = "best_${done.size}${if (done.letters) "l" else ""}${if (done.reverse) "r" else ""}"; val old = prefs.number(key, 0)
            if (old == 0 || Hunt.gridTime(done) < old) { prefs.set(key, Hunt.gridTime(done)); say("New best for this grid!") } else say("${huntSeconds(Hunt.gridTime(done))} seconds")
            store.updateVaultBestScore(game, done.solved + 1)
            scope.launch { delay(1400); now = Hunt.nextGrid(now) }
        } else {
            now = now.copy(settled = true)
            scope.launch { delay(900); store.recordVaultWin(game, Hunt.gridScore(done), when (Hunt.gridStars(done)) { 3 -> "Eagle eyes!"; 2 -> "Quick hunter!"; else -> "All found!" }, Hunt.gridStars(done)) }
        }
    }
    fun tapCell(i: Int) {
        val before = now; now = Hunt.tapCell(now, i); if (now === before) return
        if (now.found > before.found) {
            store.playClip("hunt_block_${1 + (before.found % 5)}.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val (o, c) = huntGridLayout(boardSize, now.size)
            sparks.burst(o + Offset((i % now.size + .5f) * c, (i / now.size + .5f) * c), HuntTone.pastels[(i * 7 + now.round * 3) % HuntTone.pastels.size], c * .5f, 7, .7f)
            if (Hunt.gridDone(now)) finishGrid(now)
        } else {
            store.playClip("hunt_miss.wav", gain = .4f)
            miss[i] = Animatable(1f).also { a -> scope.launch { a.animateTo(0f, tween(420, easing = LinearEasing)) } }
        }
    }

    fun made() {
        val done = now; store.playClip("hunt_join.wav", 6, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        sparks.burst(Offset(boardSize.width / 2, boardSize.height * .4f), Color(0xFFFFD45E), boardSize.width / 5f, 18, 1f)
        sparks.say("24!", Offset(boardSize.width / 2, boardSize.height * .3f), Color(0xFFFFF2C4), true)
        scope.launch {
            delay(1200); hintText = null
            val after = Hunt.afterDeal(done)
            if (Hunt.levelDone(after)) { now = after.copy(settled = true); delay(300); store.recordVaultWin(game, after.score, if (after.score >= 300) "Twenty-four times three!" else "Well counted!", when { after.score >= 300 -> 3; after.score >= 250 -> 2; else -> 1 }) }
            else { now = after; store.playClip("hunt_card.wav", gain = .45f); if (endless) store.updateVaultBestScore(game, after.solved) }
        }
    }
    fun tapCard(i: Int) {
        if (now.mode != 1 || Hunt.made24(now) || now.settled || i !in now.nums.indices) return
        when {
            pick < 0 || op < 0 -> { pick = if (pick == i) -1 else i; store.playClip("hunt_card.wav", gain = .35f) }
            pick == i -> { pick = -1; op = -1 }
            else -> {
                val next = Hunt.join(now, pick, op, i)
                if (next == null) { store.playClip("hunt_miss.wav", gain = .4f); say("Nothing can be shared out by nought") }
                else {
                    now = next; pick = -1; op = -1; hintText = null
                    if (Hunt.made24(now)) made() else { store.playClip("hunt_block_${(now.past.size).coerceIn(1, 5)}.wav", gain = .45f); if (Hunt.stuck(now)) say("That makes ${now.nums[0]}, not 24. Undo and try again") }
                }
            }
        }
    }
    fun tapOp(o: Int) { if (now.mode == 1 && pick >= 0) { op = if (op == o) -1 else o; store.playClip("hunt_card.wav", 2, .35f) } }
    fun undo() { if (now.past.isNotEmpty() && !Hunt.made24(now)) { now = Hunt.undo(now); pick = -1; op = -1; store.playClip("hunt_card.wav", gain = .35f) } }
    fun restart() { if (now.past.isNotEmpty() && !Hunt.made24(now)) { now = Hunt.restart(now); pick = -1; op = -1; store.playClip("hunt_card.wav", gain = .35f) } }
    fun hint() {
        if (now.mode != 1 || Hunt.made24(now)) return
        val step = Hunt.hint(now)
        hintText = if (step == null) "These numbers cannot make 24 any more. Undo a step." else "Try ${step.a} ${Hunt.OpSigns[step.op]} ${step.b} first."
        now = Hunt.useHint(now); store.playClip("hunt_card.wav", 3, .4f)
    }

    PuzzleRoom({ k, _ ->
        if (now.mode != 1) false else when (k) {
            Key.Plus, Key.NumPadAdd -> { tapOp(0); true }; Key.Minus, Key.NumPadSubtract -> { tapOp(1); true }
            Key.NumPadMultiply, Key.X -> { tapOp(2); true }; Key.Slash, Key.NumPadDivide -> { tapOp(3); true }
            Key.Backspace, Key.U -> { undo(); true }; Key.H -> { hint(); true }
            else -> { val d = digitOf(k); if (d != null && d in 1..now.nums.size) { tapCard(d - 1); true } else false }
        }
    }) { low ->
        ArcadeTable(tall = .62f..1.0f, wide = 1.1f..1.7f, topHeight = 84.dp,
            top = { m, _ ->
                val s = now
                val title = when {
                    endless && s.mode == 1 -> "Endless  ·  Make 24  ·  ${s.solved} made"
                    endless -> "Endless  ·  grids  ·  ${s.solved} cleared"
                    s.mode == 1 -> "Level ${s.level}  ·  Make 24  ·  deal ${minOf(s.solved + 1, Hunt.Deals)} of ${Hunt.Deals}"
                    else -> "Level ${s.level}  ·  ${s.size} by ${s.size}${if (s.letters) "  ·  letters" else ""}${if (s.reverse) "  ·  count down" else ""}"
                }
                val value = if (s.mode == 1) "${s.score} points" else "${huntSeconds(s.elapsed)} s"
                PuzzleTop(m, title, value, if (endless) null else if (s.mode == 1) s.solved / Hunt.Deals.toFloat() else s.found / Hunt.total(s).toFloat(), if (endless) ({ options = true }) else null)
            },
            tools = { m, wide ->
                if (now.mode == 1) ToolGrid(m, wide,
                    { mm -> ToolTile(mm, Icons.Rounded.Lightbulb, "Hint", ready = !Hunt.made24(now), onClick = { hint() }) },
                    { mm -> ToolTile(mm, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.past.isNotEmpty() && !Hunt.made24(now), onClick = { undo() }) },
                    { mm -> ToolTile(mm, Icons.Rounded.RestartAlt, "Start over", ready = now.past.isNotEmpty() && !Hunt.made24(now), onClick = { restart() }) },
                    { mm -> EndlessTool(mm, store, game.id, endless) })
                else ToolGrid(m, wide, { mm -> EndlessTool(mm, store, game.id, endless) })
            }
        ) { _ ->
            val huntClock = rememberBrainClock()
            Box(Modifier.fillMaxSize().onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }.drawBehind { drawHuntTray(); drawBrainMotes(huntClock.value, 21, 14, Color(0xFFBFD0FF).copy(alpha = .45f), 1.6.dp.toPx(), .3f) }) {
                if (now.mode == 0) HuntGrid(Modifier.fillMaxSize(), now, miss, ::tapCell)
                else HuntCards(Modifier.fillMaxSize().padding(if (low) 10.dp else 14.dp), now, pick, op, hintText, low, ::tapCard, ::tapOp)
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) { WordNote(note) }
            }
        }
    }
    OptionsSheet(options, "Endless", { options = false }) {
        ChoiceRow("Play", "What keeps coming in Endless.", listOf("Number grids", "Make 24"), prefs.number("mode", 0)) { prefs.set("mode", it); options = false }
    }
}

internal fun huntSeconds(ms: Int) = "${ms / 1000}.${(ms % 1000) / 100}"

/** Where the grid sits: a square in the middle of the board, under the strip that says what to find. */
private fun huntGridLayout(area: Size, n: Int): Pair<Offset, Float> {
    val top = area.height * .14f; val side = minOf(area.width * .9f, (area.height - top) * .92f); val c = side / n
    return Offset((area.width - side) / 2, top + (area.height - top - side) / 2) to c
}

@Composable
private fun HuntGrid(modifier: Modifier, s: HuntState, miss: Map<Int, Animatable<Float, *>>, tap: (Int) -> Unit) {
    val ink = rememberPuzzleInk(); val cur by rememberUpdatedState(s)
    val k = remember(s.round, s.size) { Animatable(0f) }; LaunchedEffect(s.round, s.size) { k.animateTo(1f, spring(dampingRatio = .7f, stiffness = 240f)) }
    Canvas(modifier.semantics { contentDescription = "A grid of ${s.size} by ${s.size}. Find ${if (Hunt.gridDone(s)) "nothing more" else Hunt.label(s, Hunt.wanted(s))} next. ${s.found} found." }.pointerInput(s.size, s.round) {
        detectTapGestures { p ->
            val st = cur; val (o, c) = huntGridLayout(Size(size.width.toFloat(), size.height.toFloat()), st.size)
            val col = ((p.x - o.x) / c).toInt(); val row = ((p.y - o.y) / c).toInt()
            if (p.x >= o.x && p.y >= o.y && col in 0 until st.size && row in 0 until st.size) tap(row * st.size + col)
        }
    }) {
        val n = s.size; val (o, c) = huntGridLayout(size, n)
        // The strip: what to find next, and how long it has taken.
        val strip = Rect(Offset(size.width * .2f, size.height * .025f), Size(size.width * .6f, size.height * .09f))
        drawRoundRect(Color.White.copy(alpha = .12f), strip.topLeft, strip.size, CornerRadius(strip.height / 2))
        val want = if (Hunt.gridDone(s)) "All found!" else "Find  ${Hunt.label(s, Hunt.wanted(s))}"
        with(ink) { word(if (s.found == 0 && !Hunt.gridDone(s)) "Tap ${Hunt.label(s, Hunt.wanted(s))} to start" else want, strip.center, strip.height * .5f, Color.White, FontWeight.Black) }
        for (cell in 0 until n * n) {
            val order = s.cells[cell]; val got = if (s.reverse) order > Hunt.total(s) - s.found else order <= s.found
            val rnd = (cell * 7 + s.round * 3) % HuntTone.pastels.size
            val pop = (k.value * 1.4f - cell * .4f / (n * n)).coerceIn(0f, 1f)
            val shake = miss[cell]?.value ?: 0f
            val r = Rect(o + Offset((cell % n) * c + c * .06f + sin(shake * 30f) * shake * c * .06f, (cell / n) * c + c * .06f), Size(c * .88f, c * .88f))
            val face = if (shake > 0f) lerp(HuntTone.pastels[rnd], Color(0xFFFF8A8A), shake) else HuntTone.pastels[rnd]
            drawHuntTile(r, face, got, pop)
            with(ink) { word(Hunt.label(s, order), r.center - Offset(0f, r.height * .03f), r.height * (if (n >= 6) .44f else .48f), HuntTone.ink.copy(alpha = if (got) .3f else 1f), FontWeight.Black) }
        }
    }
}

private fun DrawScope.drawHuntTile(r: Rect, face: Color, got: Boolean, pop: Float) {
    if (pop <= 0f) return
    val inset = r.width * (1f - pop) / 2; val rr = Rect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset); val cr = CornerRadius(rr.width * .2f)
    drawRoundRect(Color.Black.copy(alpha = .3f), rr.topLeft + Offset(0f, rr.height * .06f), rr.size, cr)
    val f = if (got) lerp(face, HuntTone.tray, .55f) else face
    drawRoundRect(lerp(f, Color.Black, .18f), rr.topLeft, rr.size, cr)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(f, Color.White, .45f), f), rr.top, rr.bottom), rr.topLeft, Size(rr.width, rr.height * .93f), cr)
    if (got) drawBrainTick(rr.topLeft + Offset(rr.width * .8f, rr.height * .2f), rr.width * .08f, Color(0xFF3BB273))
}

private fun DrawScope.drawHuntTray() {
    val r = CornerRadius(26.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, 6.dp.toPx()), size, r)
    drawRoundRect(HuntTone.rim, size = size, cornerRadius = r)
    val e = 5.dp.toPx(); val inner = Size(size.width - e * 2, size.height - e * 2)
    drawRoundRect(Brush.verticalGradient(listOf(HuntTone.tray, HuntTone.trayLow)), Offset(e, e), inner, CornerRadius(r.x - e))
    val rnd = Random(21)
    repeat(30) { drawCircle(Color.White.copy(alpha = .04f + rnd.nextFloat() * .08f), (1 + rnd.nextFloat() * 1.5f).dp.toPx(), Offset(e + rnd.nextFloat() * inner.width, e + rnd.nextFloat() * inner.height)) }
    drawRoundRect(Color.White.copy(alpha = .10f), Offset(e, e), inner, CornerRadius(r.x - e), style = Stroke(1.5.dp.toPx()))
}

// ==================== MAKE 24 ====================

@Composable
private fun HuntCards(modifier: Modifier, s: HuntState, pick: Int, op: Int, hint: String?, low: Boolean, tapCard: (Int) -> Unit, tapOp: (Int) -> Unit) {
    val ink = rememberPuzzleInk()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (low) 8.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = .12f), contentColor = Color.White) {
            Text(if (Hunt.made24(s)) "24!" else "Make 24 with all four cards", Modifier.padding(horizontal = 18.dp, vertical = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Black)
        }
        if (hint != null) Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Look.Honey, contentColor = Color(0xFF4E2F08)) { Text(hint, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Cards share the width, never taller than the space left, never larger than a real card in the hand.
            val n = s.nums.size.coerceAtLeast(1); val gap = 12.dp
            // On a tall board the cards sit two by two, so they can be bigger.
            val cols = if (n > 2 && maxHeight > maxWidth * 1.05f) 2 else n; val rows = (n + cols - 1) / cols
            val cw = minOf((maxWidth - gap * (cols - 1)) / cols, (maxHeight - gap * (rows - 1)) / rows * .7f * .9f, 150.dp); val ch = cw / .7f
            Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
                for (line in s.nums.indices.chunked(cols)) Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                    for (i in line) {
                        val v = s.nums[i]
                        val lift by animateFloatAsState(if (pick == i) 1f else 0f, spring(dampingRatio = .55f, stiffness = 500f))
                        val k = remember(s.nums.size, i, v) { Animatable(0f) }; LaunchedEffect(s.nums.size, i, v) { k.animateTo(1f, spring(dampingRatio = .6f, stiffness = 320f)) }
                        Canvas(Modifier.size(cw, ch)
                            .graphicsLayer { translationY = -lift * 14.dp.toPx(); scaleX = .7f + .3f * k.value; scaleY = scaleX; alpha = k.value.coerceIn(0f, 1f) }
                            .semantics { contentDescription = "Card ${i + 1}: $v${if (pick == i) ", picked" else ""}" }
                            .clickable(remember { MutableInteractionSource() }, null) { tapCard(i) }) {
                            drawHuntCard(ink, v, if (s.past.isEmpty()) s.deal.getOrNull(i) else null, i, lift, Hunt.made24(s))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (o in 0..3) {
                val on = op == o; val ready = pick >= 0
                Surface(Modifier.weight(1f).height(if (low) 48.dp else 58.dp).semantics { contentDescription = listOf("add", "take away", "times", "share by")[o] }.clickable(remember { MutableInteractionSource() }, null) { tapOp(o) },
                    shape = RoundedCornerShape(16.dp), color = if (on) Look.Honey else Color.White.copy(alpha = if (ready) .9f else .45f), contentColor = HuntTone.ink, shadowElevation = if (on) 2.dp else 6.dp) {
                    Box(contentAlignment = Alignment.Center) { Text(Hunt.OpSigns[o], fontSize = 28.sp, fontWeight = FontWeight.Black) }
                }
            }
        }
    }
}

/** A playing card: the number big in the middle and small in the corners, with a suit drawn for cards from the deal. */
private fun DrawScope.drawHuntCard(ink: PuzzleInk, v: HuntFrac, card: Int?, i: Int, lift: Float, won: Boolean) {
    val r = CornerRadius(size.width * .12f)
    if (lift > 0f) drawRoundRect(Color(0xFFFFD45E).copy(alpha = .6f * lift), Offset(-6f, -6f), Size(size.width + 12f, size.height + 12f), CornerRadius(r.x + 6f))
    drawRoundRect(Color.Black.copy(alpha = .3f), Offset(0f, size.height * .03f), size, r)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFF3EEE4))), size = size, cornerRadius = r)
    drawRoundRect(if (won) Color(0xFF3BB273) else Color(0xFFD9CFC0), size = size, cornerRadius = r, style = Stroke(size.width * (if (won) .05f else .02f)))
    val red = i % 2 == 0; val suitCol = if (red) Color(0xFFD6344A) else Color(0xFF2B2440)
    val text = when { card == 1 && v.whole -> "A"; card == 11 && v.whole -> "J"; card == 12 && v.whole -> "Q"; card == 13 && v.whole -> "K"; else -> v.toString() }
    if (card != null) { drawHuntSuit(i, Offset(size.width * .2f, size.height * .26f), size.width * .1f, suitCol); drawHuntSuit(i, Offset(size.width * .8f, size.height * .78f), size.width * .1f, suitCol) }
    with(ink) {
        if (card != null) word(text, Offset(size.width * .2f, size.height * .12f), size.width * .18f, suitCol, FontWeight.Black)
        word(v.toString(), center, minOf(size.width * (if (v.toString().length > 2) .3f else .48f), size.height * .3f), if (won) Color(0xFF2E9C5E) else HuntTone.ink, FontWeight.Black)
    }
}

private fun DrawScope.drawHuntSuit(i: Int, c: Offset, q: Float, col: Color) {
    val p = Path()
    when (i % 4) {
        0 -> { p.moveTo(c.x, c.y + q * .9f); p.cubicTo(c.x - q * 1.4f, c.y - q * .1f, c.x - q * .6f, c.y - q * 1.2f, c.x, c.y - q * .4f); p.cubicTo(c.x + q * .6f, c.y - q * 1.2f, c.x + q * 1.4f, c.y - q * .1f, c.x, c.y + q * .9f) }
        1 -> { p.moveTo(c.x, c.y - q); p.cubicTo(c.x + q * 1.4f, c.y + q * .1f, c.x + q * .6f, c.y + q * 1.1f, c.x, c.y + q * .4f); p.cubicTo(c.x - q * .6f, c.y + q * 1.1f, c.x - q * 1.4f, c.y + q * .1f, c.x, c.y - q); p.addRect(Rect(c.x - q * .12f, c.y + q * .2f, c.x + q * .12f, c.y + q)) }
        2 -> { p.moveTo(c.x, c.y - q); p.lineTo(c.x + q * .7f, c.y); p.lineTo(c.x, c.y + q); p.lineTo(c.x - q * .7f, c.y); p.close() }
        else -> { p.addOval(Rect(c + Offset(0f, -q * .45f), q * .42f)); p.addOval(Rect(c + Offset(-q * .45f, q * .1f), q * .42f)); p.addOval(Rect(c + Offset(q * .45f, q * .1f), q * .42f)); p.addRect(Rect(c.x - q * .1f, c.y, c.x + q * .1f, c.y + q)) }
    }
    drawPath(p, col)
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.huntMiniGrid(n: Int, found: Int, ink: PuzzleInk, labels: List<String>) {
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF22306B), Color(0xFF17214F))), size = size, cornerRadius = CornerRadius(size.minDimension * .08f))
    val side = minOf(size.width, size.height) * .8f; val c = side / n; val o = Offset((size.width - side) / 2, (size.height - side) / 2)
    for (cell in 0 until n * n) {
        val r = Rect(o + Offset(cell % n * c + c * .06f, cell / n * c + c * .06f), Size(c * .88f, c * .88f)); val order = labels[cell].toIntOrNull() ?: (labels[cell][0] - 'A' + 1)
        drawHuntTile(r, HuntTone.pastels[cell % 6], order <= found, 1f)
        with(ink) { word(labels[cell], r.center, r.height * .48f, HuntTone.ink.copy(alpha = if (order <= found) .3f else 1f), FontWeight.Black) }
    }
}

private val HuntSample = listOf(7, 2, 9, 4, 1, 6, 3, 8, 5)

internal val HuntCover: DrawScope.(TextMeasurer) -> Unit = { m -> huntMiniGrid(3, 3, PuzzleInk(m), HuntSample.map { "$it" }) }

internal val HuntGuide = listOf(
    GuidePage("Find them in order", "Tap 1, then 2, then 3, as fast as you can. The clock starts at your first find.", 4f) { t, m ->
        val found = (t / .7f).toInt().coerceAtMost(5); val ink = PuzzleInk(m); huntMiniGrid(3, found, ink, HuntSample.map { "$it" })
        val next = HuntSample.indexOf(found + 1); val side = minOf(size.width, size.height) * .8f; val c = side / 3; val o = Offset((size.width - side) / 2, (size.height - side) / 2)
        if (next >= 0) drawFinger(o + Offset((next % 3 + .6f) * c, (next / 3 + .7f) * c), size.width * .11f, 1f, (t % .7f) > .45f)
    },
    GuidePage("Bigger grids, new twists", "Grids grow to seven by seven. Some use letters, some count down.", 3.6f) { _, m -> huntMiniGrid(4, 2, PuzzleInk(m), listOf("D", "K", "A", "G", "B", "M", "F", "I", "N", "C", "H", "P", "E", "L", "O", "J")) },
    GuidePage("Make 24", "Every third level deals four cards. Join two with a sign until one card says 24.", 4.4f) { t, m ->
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF22306B), Color(0xFF17214F))), size = size, cornerRadius = CornerRadius(size.minDimension * .08f))
        val ink = PuzzleInk(m); val step = (t / 1.1f).toInt().coerceAtMost(3)
        val shown = listOf(listOf(1, 2, 3, 4), listOf(1, 6, 4), listOf(1, 24), listOf(24))[step]
        val w = size.width / 5.2f; val h = w / .7f
        for ((i, v) in shown.withIndex()) {
            val x = size.width / 2 + (i - (shown.size - 1) / 2f) * w * 1.15f - w / 2
            drawContextAt(Offset(x, size.height * .3f), Size(w, h)) { drawHuntCard(ink, HuntFrac(v.toLong()), if (step == 0) v else null, i, 0f, shown.size == 1) }
        }
        val words = listOf("2 \u00D7 3 = 6", "6 \u00D7 4 = 24", "24 \u00D7 1 = 24", "Made 24!")[step]
        with(ink) { word(words, Offset(size.width / 2, size.height * .14f), size.height * .07f, Color.White, FontWeight.Black) }
    },
    GuidePage("Stuck? Ask for a hint", "A hint shows a first step. Undo and Start over let you try another way.", 3.6f) { _, m ->
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF22306B), Color(0xFF17214F))), size = size, cornerRadius = CornerRadius(size.minDimension * .08f))
        val ink = PuzzleInk(m); val w = size.width / 5.2f; val h = w / .7f
        for ((i, v) in listOf(6, 6, 1, 3).withIndex()) drawContextAt(Offset(size.width / 2 + (i - 1.5f) * w * 1.15f - w / 2, size.height * .32f), Size(w, h)) { drawHuntCard(ink, HuntFrac(v.toLong()), v, i, if (i < 2) 1f else 0f, false) }
        drawRoundRect(Color(0xFFFFC94A), Offset(size.width * .15f, size.height * .1f), Size(size.width * .7f, size.height * .12f), CornerRadius(size.height * .06f))
        with(ink) { word("Try 6 × 3 first", Offset(size.width / 2, size.height * .16f), size.height * .06f, Color(0xFF4E2F08), FontWeight.Black) }
    },
)

/** Draws [block] in a box of [area] placed at [at]. */
private fun DrawScope.drawContextAt(at: Offset, area: Size, block: DrawScope.() -> Unit) {
    val full = size
    drawContext.transform.translate(at.x, at.y)
    drawContext.transform.inset(0f, 0f, full.width - area.width, full.height - area.height)
    try { block() } finally { drawContext.transform.inset(0f, 0f, -(full.width - area.width), -(full.height - area.height)); drawContext.transform.translate(-at.x, -at.y) }
}
