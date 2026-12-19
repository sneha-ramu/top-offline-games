package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.topgames.core.games.RiddleArt
import com.topgames.core.games.RiddleItem
import com.topgames.core.games.RiddleState
import com.topgames.core.games.Riddles
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Brain Riddles: a wise owl reads each riddle from a lamp-lit slate. Answers are raised cards; picture puzzles are drawn on paper.

@Composable
internal fun RiddleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val saved = rememberSavedGame<RiddleState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.items.isNotEmpty() && it.items.all { id -> id in Riddles.all } && it.at in it.items.indices }
        val first = remember(session) { saved ?: if (endless) Riddles.endless(Random.nextInt(1, Int.MAX_VALUE)) else Riddles.new(level) }
        RiddleTable(game, store, session, endless, first)
    }
}

/** The colours of the slate and its paper, by day and by night. */
private object RiddleTone {
    val slateTop get() = if (Look.dark) Color(0xFF1F2547) else Color(0xFF2C3A6E)
    val slateLow get() = if (Look.dark) Color(0xFF151935) else Color(0xFF1E2852)
    val rim get() = if (Look.dark) Color(0xFFB58A3E) else Color(0xFFD7A64C)
    val paper get() = if (Look.dark) Color(0xFF2E2A45) else Color(0xFFFFF9EE)
    val paperEdge get() = if (Look.dark) Color(0xFF453E66) else Color(0xFFE9DCC6)
    val line get() = if (Look.dark) Color(0xFFF3E7D6) else Color(0xFF34284A)
    val soft get() = if (Look.dark) Color(0xFF8D82B4) else Color(0xFFB8A7C4)
    val answerLooks get() = if (Look.dark) listOf(
        BrainAnswerLook(Color(0xFF8E4A5C), Color(0xFFFFF1F1), Color(0xFFFF8FA3)), BrainAnswerLook(Color(0xFF2F6E73), Color(0xFFE9FFFD), Color(0xFF6ED3CB)),
        BrainAnswerLook(Color(0xFF8A6A2C), Color(0xFFFFF7E2), Color(0xFFF2C14E), Color(0xFF4A3006)), BrainAnswerLook(Color(0xFF5B4A8F), Color(0xFFF4EEFF), Color(0xFFB59CFF))
    ) else listOf(
        BrainAnswerLook(Color(0xFFFFD9D4), Color(0xFF5A1F2A), Color(0xFFE0566B)), BrainAnswerLook(Color(0xFFCFF1EC), Color(0xFF163F3C), Color(0xFF2E9C93)),
        BrainAnswerLook(Color(0xFFFFEDC2), Color(0xFF51380C), Color(0xFFD99A1E)), BrainAnswerLook(Color(0xFFE6DDFF), Color(0xFF2E2156), Color(0xFF7457C8))
    )
}

@Composable
private fun RiddleTable(game: VaultGame, store: TopGamesStore, session: Long, endless: Boolean, first: RiddleState) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    AutoSaveGame(store, game.id, session, inProgress = !now.settled) { now }
    val item = remember(now.items, now.at) { Riddles.current(now) }
    var shakes by remember(session, item.id) { mutableStateOf(mapOf<Int, Int>()) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pose by remember(session) { mutableStateOf(0) }; val hop = remember(session) { Animatable(0f) }
    val reveal = remember(session) { Animatable(if (now.solved) 1f else 0f) }
    val enter = remember(session) { Animatable(1f) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }
    LaunchedEffect(item.id) { if (!now.solved) { pose = 0; reveal.snapTo(0f); enter.snapTo(0f); enter.animateTo(1f, spring(dampingRatio = .75f, stiffness = 300f)) } }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1700); note = null } }
    fun choose(c: Int) {
        if (now.settled) return
        when (val a = Riddles.answer(now, c)) {
            is Riddles.Answer.Same -> {}
            is Riddles.Answer.Wrong -> {
                now = a.state; shakes = shakes + (c to ((shakes[c] ?: 0) + 1)); pose = 2
                store.playClip("riddle_wrong.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                say(listOf("Not quite. Try another!", "Hmm, think again.", "Close, but no.").random())
                scope.launch { delay(1200); if (!now.solved) pose = 0 }
            }
            is Riddles.Answer.Right -> { noteJob?.cancel(); note = null
                now = a.state; pose = 1
                store.playClip("riddle_right.wav", (a.state.streak - 1).coerceIn(0, 6), .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                sparks.burst(Offset(boardSize.width / 2, boardSize.height * .62f), Color(0xFFFFD45E), boardSize.width / 9f, 14, 1f)
                sparks.say("+${a.points}", Offset(boardSize.width / 2, boardSize.height * .5f), Color(0xFFFFF2C4), true)
                if (a.state.streak >= 3 && a.state.streak % 3 == 0) scope.launch { delay(260); sparks.say("${a.state.streak} in a row!", Offset(boardSize.width / 2, boardSize.height * .36f), Color(0xFF9FF0C8), false) }
                if (endless) store.updateVaultBestScore(game, a.state.score)
                scope.launch { hop.snapTo(0f); hop.animateTo(1f, tween(520)); hop.snapTo(0f) }
                scope.launch { delay(380); reveal.animateTo(1f, spring(dampingRatio = .78f, stiffness = 320f)) }
            }
        }
    }
    fun next() {
        if (!now.solved || now.settled) return
        if (Riddles.levelDone(now)) {
            now = now.copy(settled = true); val done = now
            scope.launch { store.playClip("riddle_owl.wav", gain = .6f); delay(600); store.recordVaultWin(game, done.score, Riddles.praise(done), Riddles.stars(done)) }
            return
        }
        store.playClip("riddle_tap.wav", gain = .45f); now = Riddles.next(now); note = null
    }
    fun hint() { if (now.solved || now.hinted || now.settled) return; now = Riddles.hint(now); store.playClip("riddle_hint.wav", gain = .5f) }

    PuzzleRoom({ k, _ ->
        when {
            k == Key.Enter || k == Key.NumPadEnter || k == Key.Spacebar -> { next(); true }
            k == Key.H -> { hint(); true }
            else -> { val d = digitOf(k) ?: when (k) { Key.A -> 1; Key.B -> 2; Key.C -> 3; Key.D -> 4; else -> null }; if (d != null && d in 1..item.choices.size && !item.tapArt) { choose(d - 1); true } else false }
        }
    }) { low ->
        ArcadeTable(tall = .58f..1.0f, wide = 1.15f..1.75f, topHeight = 84.dp,
            top = { m, _ ->
                val s = now
                val title = if (endless) "Endless  ·  ${s.count} solved  ·  run ${s.streak}" else "Level ${s.level}  ·  riddle ${s.at + 1} of ${s.items.size}"
                PuzzleTop(m, title, "${s.score} points", if (endless) null else ((s.at + if (s.solved) 1 else 0) / s.items.size.toFloat()), null)
            },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { mm -> ToolTile(mm, Icons.Rounded.Lightbulb, if (now.hinted) "Hint shown" else "Hint", ready = !now.solved && !now.hinted, onClick = { hint() }) },
                    { mm -> EndlessTool(mm, store, game.id, endless) })
            }
        ) { wide ->
            val flat = wide || (boardSize.width > boardSize.height * 1.12f)
            val riddleClock = rememberBrainClock()
            Box(Modifier.fillMaxSize().onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }.drawBehind { drawRiddleSlate(); drawBrainMotes(riddleClock.value, 7, 16, Color(0xFFFFE6A0).copy(alpha = .55f), 1.6.dp.toPx(), .6f) }
                .semantics { contentDescription = "Riddle: ${item.question}" }) {
                RiddleContent(item, now, flat, low || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f, shakes, pose, hop, reveal, enter, ::choose, ::next)
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)) { WordNote(note) }
            }
        }
    }
}

@Composable
private fun RiddleContent(item: RiddleItem, s: RiddleState, flat: Boolean, low: Boolean, shakes: Map<Int, Int>, pose: Int, hop: Animatable<Float, *>, reveal: Animatable<Float, *>, enter: Animatable<Float, *>, choose: (Int) -> Unit, next: () -> Unit) {
    val pad = if (low) 10.dp else 14.dp
    val head: @Composable ColumnScope.() -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RiddleOwl(Modifier.size(if (low) 56.dp else 72.dp), pose, hop)
            RiddleBubble(Modifier.weight(1f).graphicsLayer { alpha = enter.value.coerceIn(0f, 1f); translationX = (1f - enter.value) * 30.dp.toPx() }, item.question, item.art == null, low)
        }
        if (s.hinted && !s.solved) RiddleHintStrip(item.hint)
    }
    val picture: @Composable (Modifier) -> Unit = { m -> if (item.art != null) RiddlePicture(m.graphicsLayer { alpha = enter.value.coerceIn(0f, 1f); scaleX = .94f + .06f * enter.value; scaleY = scaleX }, item, s, choose) }
    val answers: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            if (reveal.value < .99f) RiddleAnswers(flat, Modifier.graphicsLayer { alpha = (1f - reveal.value).coerceIn(0f, 1f) }, item, s, shakes, low, enter.value, choose)
            if (s.solved) RiddleWhy(Modifier.graphicsLayer { alpha = reveal.value.coerceIn(0f, 1f); translationY = (1f - reveal.value) * 50.dp.toPx() }, item, s, low, next)
        }
    }
    if (flat) Row(Modifier.fillMaxSize().padding(pad), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1.08f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) { head(); if (item.art != null) picture(Modifier.weight(1f).fillMaxWidth()) }
        answers(Modifier.weight(1f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 10.dp)) {
        head()
        if (item.art != null) picture(Modifier.weight(1f).fillMaxWidth()) else if (!low) Spacer(Modifier.weight(.25f))
        answers(Modifier.fillMaxWidth().then(if (item.art == null) Modifier.weight(1f) else Modifier.heightIn(min = if (item.tapArt) 54.dp else 120.dp)))
    }
}

@Composable
private fun RiddleBubble(modifier: Modifier, text: String, big: Boolean, low: Boolean) {
    val cream = Look.Cream; val ink = Look.Ink
    Box(modifier.drawBehind {
        val tail = Path().apply { moveTo(0f, 26.dp.toPx()); lineTo(12.dp.toPx(), 18.dp.toPx()); lineTo(12.dp.toPx(), 34.dp.toPx()); close() }
        drawRoundRect(Color.Black.copy(alpha = .22f), Offset(8.dp.toPx(), 4.dp.toPx()), Size(size.width - 8.dp.toPx(), size.height), CornerRadius(20.dp.toPx()))
        drawPath(tail, cream); drawRoundRect(cream, Offset(10.dp.toPx(), 0f), Size(size.width - 10.dp.toPx(), size.height), CornerRadius(20.dp.toPx()))
    }.padding(start = 22.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
        var fs by remember(text, low, big) { mutableStateOf(if (big) (if (low) 19 else 22) else (if (low) 16 else 18)) }
        Text(text, color = ink, fontSize = fs.sp, lineHeight = (fs * 1.28f).sp, fontWeight = FontWeight.Bold, maxLines = if (low) 4 else 6, onTextLayout = { if (it.hasVisualOverflow && fs > 13) fs-- })
    }
}

@Composable
private fun RiddleHintStrip(words: String) {
    val k = remember { Animatable(0f) }; LaunchedEffect(words) { k.animateTo(1f, spring(dampingRatio = .6f, stiffness = 400f)) }
    Surface(Modifier.fillMaxWidth().graphicsLayer { alpha = k.value.coerceIn(0f, 1f); scaleY = .6f + .4f * k.value }, shape = RoundedCornerShape(16.dp), color = Look.Honey, contentColor = Color(0xFF4E2F08), shadowElevation = 4.dp) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.size(22.dp)) { drawRiddleLamp(center, size.minDimension * .5f, 1f) }
            Text(words, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RiddleAnswers(stack: Boolean, modifier: Modifier, item: RiddleItem, s: RiddleState, shakes: Map<Int, Int>, low: Boolean, enter: Float, choose: (Int) -> Unit) {
    if (item.tapArt) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(50), color = Look.Cream.copy(alpha = .92f), contentColor = Look.Ink) {
                Text(if (s.wrong.isEmpty()) "Tap your answer in the picture" else "Not that one. Tap another", Modifier.padding(horizontal = 18.dp, vertical = 10.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }
    val looks = RiddleTone.answerLooks; val long = stack || item.choices.any { it.length > 17 }; val tags = listOf("A", "B", "C", "D")
    val h = if (low) 46.dp else 56.dp; val fs = if (low) 15 else if (long) 16 else 18
    fun mark(i: Int) = if (s.solved && i == item.answer) BrainAnswerMark.Right else if (i in s.wrong) BrainAnswerMark.Wrong else BrainAnswerMark.None
    val scroll = key(item.question) { rememberScrollState() }
    Column(modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp, Alignment.Bottom)) {
        if (long) item.choices.forEachIndexed { i, c ->
            BrainAnswer(Modifier.fillMaxWidth().graphicsLayer { translationY = (1f - enter) * (40 + i * 22).dp.toPx(); alpha = enter.coerceIn(0f, 1f) }, c, tags[i], looks[i % 4], mark(i), s.solved && i != item.answer, shakes[i] ?: 0, h, fs) { choose(i) }
        } else item.choices.indices.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                for (i in row) BrainAnswer(Modifier.weight(1f).graphicsLayer { translationY = (1f - enter) * (40 + i * 22).dp.toPx(); alpha = enter.coerceIn(0f, 1f) }, item.choices[i], tags[i], looks[i % 4], mark(i), s.solved && i != item.answer, shakes[i] ?: 0, h + 8.dp, fs) { choose(i) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** After a right answer: why it is right, and the way on. */
@Composable
private fun RiddleWhy(modifier: Modifier, item: RiddleItem, s: RiddleState, low: Boolean, next: () -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = if (low) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val green = Look.Leaf
                Canvas(Modifier.size(26.dp)) { drawCircle(green); drawBrainTick(center, size.minDimension * .24f, Color.White) }
                Text(item.choices.getOrNull(item.answer)?.let { if (item.tapArt) "Right!" else it } ?: "Right!", Modifier.weight(1f), fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 2)
                Text("+${s.gained}", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Look.Accent)
            }
            Text(item.explain, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), fontSize = 15.sp, lineHeight = 20.sp, color = Look.InkSoft, fontWeight = FontWeight.SemiBold)
            LookButton(if (Riddles.levelDone(s)) "Finish the level" else "Next riddle", Modifier.fillMaxWidth(), height = if (low) 44.dp else 50.dp, onClick = next)
        }
    }
}

// ==================== PICTURES ====================

@Composable
private fun RiddlePicture(modifier: Modifier, item: RiddleItem, s: RiddleState, choose: (Int) -> Unit) {
    val art = item.art ?: return; val ink = rememberPuzzleInk()
    val spin = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart))
    val solvedAt = remember(item.id) { Animatable(if (s.solved) 1f else 0f) }; LaunchedEffect(s.solved) { if (s.solved) solvedAt.animateTo(1f, tween(500)) }
    val cur by rememberUpdatedState(s)
    Canvas(modifier.semantics { contentDescription = riddleArtWords(item) }.pointerInput(item.id) {
        detectTapGestures { p ->
            if (!item.tapArt || cur.solved) return@detectTapGestures
            val area = Size(size.width.toFloat(), size.height.toFloat()); val inner = riddlePaperInner(area)
            val q = p - inner.topLeft; val ts = riddleTargets(art, inner.size)
            // A touch goes to the part it lands on, or the nearest one close by.
            val hit = ts.indexOfFirst { it.contains(q) }.takeIf { it >= 0 } ?: ts.withIndex().minByOrNull { (_, r) -> (r.center - q).getDistance() }?.takeIf { (_, r) -> (r.center - q).getDistance() < r.width * .9f }?.index
            if (hit != null) choose(hit)
        }
    }) {
        drawRiddlePaper()
        val inner = riddlePaperInner(size)
        translate(inner.left, inner.top) { drawRiddleArt(art, ink, inner.size, s, item, spin.value, solvedAt.value) }
    }
}

private fun riddlePaperInner(area: Size) = Rect(area.width * .04f, area.height * .05f, area.width * .96f, area.height * .95f)

private fun riddleArtWords(item: RiddleItem): String = when (val a = item.art) {
    is RiddleArt.Squares -> "A grid of ${a.cols} by ${a.rows} squares."
    is RiddleArt.Gears -> "${a.n} gears${if (a.ring) " in a ring" else " in a row"}; the first turns clockwise."
    is RiddleArt.Scales -> "Scales: " + a.pans.joinToString("; ") { p -> "${p.leftCount} of thing ${p.left + 1} against ${p.rightCount} of thing ${p.right + 1}, ${when (p.tilt) { -1 -> "left side down"; 1 -> "right side down"; else -> "level" }}" } + ". Things to tap: " + item.choices.joinToString(", ")
    is RiddleArt.OddOne -> "A grid of ${a.cols * a.rows} small drawings."
    is RiddleArt.Numbers -> "Numbers: " + a.values.joinToString(", ")
    is RiddleArt.Fan -> "A triangle cut by ${a.cuts} lines from the top${if (a.across) " and one line across" else ""}."
    is RiddleArt.Next -> "A pattern of three pictures and four answers: " + item.choices.joinToString(", ")
    null -> ""
}

/** Where the parts that can be tapped lie, in the picture's own space. */
private fun riddleTargets(art: RiddleArt, area: Size): List<Rect> = when (art) {
    is RiddleArt.Scales -> { val n = art.things.size; val w = area.width / n; val s = minOf(w * .7f, area.height * .26f); List(n) { i -> Rect(Offset(w * (i + .5f), area.height * .84f), s * .62f) } }
    is RiddleArt.OddOne -> { val c = minOf(area.width / art.cols, area.height / art.rows); val o = Offset((area.width - c * art.cols) / 2, (area.height - c * art.rows) / 2); List(art.cols * art.rows) { i -> Rect(o + Offset(i % art.cols * c, i / art.cols * c), Size(c, c)) } }
    is RiddleArt.Numbers -> { val base = minOf(area.width, area.height) * .30f; art.places.mapIndexed { i, (x, y) -> val h = base * art.sizes[i]; val w = h * .55f * "${art.values[i]}".length + h * .2f; Rect(Offset(area.width * x, area.height * y), Size(w, h)).let { Rect(it.left - w / 2, it.top - h / 2, it.right - w / 2, it.bottom - h / 2) } } }
    is RiddleArt.Next -> { val b = riddleNextBox(area); List(4) { i -> Rect(Offset(area.width / 2 + (i - 1.5f) * b * 1.18f - b / 2, area.height * .74f - b / 2), Size(b, b)) } }
    else -> emptyList()
}
private fun riddleNextBox(area: Size) = minOf(area.width * .21f, area.height * .40f)

private fun DrawScope.drawRiddleSlate() {
    val r = CornerRadius(26.dp.toPx()); val rim = RiddleTone.rim
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, 6.dp.toPx()), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(rim, Color.White, .35f), rim, lerp(rim, Color.Black, .35f)), Offset.Zero, Offset(size.width, size.height)), size = size, cornerRadius = r)
    val e = 5.dp.toPx(); val inner = Size(size.width - e * 2, size.height - e * 2)
    drawRoundRect(Brush.verticalGradient(listOf(RiddleTone.slateTop, RiddleTone.slateLow)), Offset(e, e), inner, CornerRadius(r.x - e))
    // Lamp light from the upper left, and a scatter of faint chalk stars.
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x40FFD98A), Color.Transparent), Offset(size.width * .12f, size.height * .06f), size.minDimension * .8f), Offset(e, e), inner)
    val rnd = Random(9)
    repeat(26) { val p = Offset(e + rnd.nextFloat() * inner.width, e + rnd.nextFloat() * inner.height); drawCircle(Color.White.copy(alpha = .05f + rnd.nextFloat() * .08f), 1.dp.toPx() * (1f + rnd.nextFloat()), p) }
    drawRoundRect(Color.White.copy(alpha = .10f), Offset(e, e), inner, CornerRadius(r.x - e), style = Stroke(1.5.dp.toPx()))
}

private fun DrawScope.drawRiddlePaper() {
    val r = CornerRadius(18.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .28f), Offset(2.dp.toPx(), 5.dp.toPx()), size, r)
    drawRoundRect(RiddleTone.paperEdge, size = size, cornerRadius = r)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(RiddleTone.paper, Color.White, if (Look.dark) .04f else .5f), RiddleTone.paper)), Offset(0f, 0f), Size(size.width, size.height - 3.dp.toPx()), r)
    // Faint ruled lines, like a puzzle book page.
    val gap = 22.dp.toPx(); var y = gap
    while (y < size.height - 8f) { drawLine(RiddleTone.soft.copy(alpha = .16f), Offset(10.dp.toPx(), y), Offset(size.width - 10.dp.toPx(), y), 1.dp.toPx()); y += gap }
}

private val RiddleThingColours = listOf(Color(0xFFE5484D), Color(0xFF3E7BE0), Color(0xFFF2B81F), Color(0xFF52B45A))

private fun DrawScope.drawRiddleArt(art: RiddleArt, ink: PuzzleInk, area: Size, s: RiddleState, item: RiddleItem, spin: Float, done: Float) {
    val line = RiddleTone.line; val w = area.width; val h = area.height; val thin = maxOf(1.5f, minOf(w, h) * .008f)
    fun mark(i: Int, r: Rect) {
        if (i in s.wrong) { drawRoundRect(RiddleTone.paper.copy(alpha = .6f), r.topLeft, r.size, CornerRadius(r.width * .2f)); drawBrainCross(r.center, minOf(r.width, r.height) * .22f, Color(0xFFD8315B)) }
        if (s.solved && i == item.answer) { drawRoundRect(Color(0xFF3BB273), r.topLeft - Offset(4f, 4f), Size(r.width + 8f, r.height + 8f), CornerRadius(r.width * .24f), style = Stroke(thin * 2.2f * done)) }
    }
    when (art) {
        is RiddleArt.Squares -> {
            val c = minOf(w * .86f / art.cols, h * .86f / art.rows); val o = Offset((w - c * art.cols) / 2, (h - c * art.rows) / 2)
            val tints = listOf(Color(0xFFFFD9D4), Color(0xFFCFF1EC), Color(0xFFFFEDC2), Color(0xFFE6DDFF))
            for (i in 0 until art.cols * art.rows) { val x = i % art.cols; val y = i / art.cols; drawRect(tints[(x + y * 3) % 4].copy(alpha = if (Look.dark) .35f else .9f), o + Offset(x * c, y * c), Size(c, c)) }
            for (x in 0..art.cols) drawLine(line, o + Offset(x * c, 0f), o + Offset(x * c, art.rows * c), thin * 2.2f, StrokeCap.Round)
            for (y in 0..art.rows) drawLine(line, o + Offset(0f, y * c), o + Offset(art.cols * c, y * c), thin * 2.2f, StrokeCap.Round)
            // Once solved, the big squares light up one size after another.
            if (done > 0f) { val k = minOf(art.cols, art.rows); val sz = 1 + ((spin * 3f * k).toInt() % k); drawRect(Color(0xFF3BB273), o, Size(c * sz, c * sz), style = Stroke(thin * 3f), alpha = done) }
        }
        is RiddleArt.Gears -> drawRiddleGears(art, area, spin, s.solved, item.answer, done)
        is RiddleArt.Scales -> {
            val n = art.pans.size; val bw = w / n
            art.pans.forEachIndexed { i, p -> drawRiddleBalance(p, Offset(bw * (i + .5f), h * .1f), minOf(bw * .88f, h * .62f), thin) }
            // The shelf the things sit on.
            drawRoundRect(Color(0xFFB98A5A), Offset(w * .03f, h * .93f), Size(w * .94f, h * .04f), CornerRadius(h * .02f))
            riddleTargets(art, area).forEachIndexed { i, r -> drawRiddleThing(art.things[i], Offset(r.center.x, r.bottom - r.height * .44f), r.width * .78f); mark(i, r) }
        }
        is RiddleArt.OddOne -> {
            val ts = riddleTargets(art, area)
            ts.forEachIndexed { i, r -> drawRiddleGlyph(art.kind, r.center, r.width * .78f, i == art.odd, art.subtle, line); mark(i, r) }
        }
        is RiddleArt.Numbers -> {
            val ts = riddleTargets(art, area); val cols = listOf(Color(0xFFE0566B), Color(0xFF2E9C93), Color(0xFFD99A1E), Color(0xFF7457C8), Color(0xFF3E7BE0), Color(0xFF52A15A))
            ts.forEachIndexed { i, r -> with(ink) { word("${art.values[i]}", r.center, r.height * .9f, cols[i % cols.size], FontWeight.Black) }; mark(i, r) }
        }
        is RiddleArt.Fan -> {
            val top = Offset(w / 2, h * .08f); val l = Offset(w / 2 - minOf(w * .42f, h * .55f), h * .92f); val r = Offset(w / 2 + minOf(w * .42f, h * .55f), h * .92f)
            val tri = Path().apply { moveTo(top.x, top.y); lineTo(l.x, l.y); lineTo(r.x, r.y); close() }
            drawPath(tri, Brush.verticalGradient(listOf(Color(0xFFFFEDC2).copy(alpha = if (Look.dark) .25f else 1f), Color(0xFFFFD9D4).copy(alpha = if (Look.dark) .25f else 1f)), top.y, l.y))
            val seg = art.cuts + 1
            for (k in 1 until seg) { val b = l + (r - l) * (k / seg.toFloat()); drawLine(line, top, b, thin * 2f, StrokeCap.Round) }
            if (art.across) { val y = .56f; drawLine(line, top + (l - top) * y, top + (r - top) * y, thin * 2f, StrokeCap.Round) }
            drawPath(tri, line, style = Stroke(thin * 2.6f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            if (done > 0f) { drawPath(tri, Color(0xFF3BB273).copy(alpha = done), style = Stroke(thin * 4f)) }
        }
        is RiddleArt.Next -> {
            val b = riddleNextBox(area)
            for (i in 0 until 4) {
                val c = Offset(w / 2 + (i - 1.5f) * b * 1.18f, h * .26f)
                drawRoundRect(RiddleTone.soft.copy(alpha = .22f), c - Offset(b / 2, b / 2), Size(b, b), CornerRadius(b * .18f))
                if (i < 3) drawRiddleStep(art.kind, art.shown[i], c, b * .8f, line)
                else if (s.solved) drawRiddleStep(art.kind, art.options[item.answer], c, b * .8f, Color(0xFF2E9C73))
                else drawRiddleQuestion(c, b * .3f, RiddleTone.soft)
            }
            drawLine(RiddleTone.soft.copy(alpha = .5f), Offset(w * .06f, h * .5f), Offset(w * .94f, h * .5f), thin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
            riddleTargets(art, area).forEachIndexed { i, r ->
                drawRoundRect(Color.Black.copy(alpha = .12f), r.topLeft + Offset(0f, 4f), r.size, CornerRadius(r.width * .18f))
                drawRoundRect(lerp(RiddleTone.paper, Color.White, .4f), r.topLeft, r.size, CornerRadius(r.width * .18f)); drawRoundRect(RiddleTone.soft, r.topLeft, r.size, CornerRadius(r.width * .18f), style = Stroke(thin))
                drawRiddleStep(art.kind, art.options[i], r.center, r.width * .8f, line); mark(i, r)
            }
        }
    }
}

private fun DrawScope.drawRiddleQuestion(c: Offset, q: Float, color: Color) {
    val p = Path().apply { moveTo(c.x - q * .7f, c.y - q * .6f); cubicTo(c.x - q * .7f, c.y - q * 1.5f, c.x + q * .8f, c.y - q * 1.5f, c.x + q * .7f, c.y - q * .5f); cubicTo(c.x + q * .6f, c.y + q * .1f, c.x, c.y, c.x, c.y + q * .45f) }
    drawPath(p, color, style = Stroke(q * .34f, cap = StrokeCap.Round)); drawCircle(color, q * .2f, c + Offset(0f, q * 1.05f))
}

/** One drawing of a pattern step: shapes with [v] sides, an arrow, a clock hand, quarters of a circle or dots. */
private fun DrawScope.drawRiddleStep(kind: Int, v: Int, c: Offset, s: Float, line: Color) {
    val st = maxOf(1.5f, s * .06f)
    when (kind) {
        0 -> { val p = Path(); for (k in 0 until v) { val a = -PI / 2 + k * 2 * PI / v; val pt = c + Offset(cos(a).toFloat(), sin(a).toFloat()) * (s * .42f); if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }; p.close(); drawPath(p, Color(0xFF7457C8).copy(alpha = .25f)); drawPath(p, line, style = Stroke(st, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
        1 -> rotate(v * 45f, c) { val q = s * .38f; drawLine(line, c + Offset(0f, q), c + Offset(0f, -q * .7f), st * 1.4f, StrokeCap.Round); val head = Path().apply { moveTo(c.x, c.y - q); lineTo(c.x - q * .45f, c.y - q * .35f); lineTo(c.x + q * .45f, c.y - q * .35f); close() }; drawPath(head, Color(0xFFE0566B)) }
        2 -> { val r = s * .42f; drawCircle(Color.White.copy(alpha = if (Look.dark) .1f else .8f), r, c); drawCircle(line, r, c, style = Stroke(st)); for (k in 0 until 12) { val a = k * PI / 6; drawCircle(line, st * .5f, c + Offset(sin(a).toFloat(), -cos(a).toFloat()) * (r * .82f)) }
            val a = v * PI / 6; drawLine(Color(0xFFE0566B), c, c + Offset(sin(a).toFloat(), -cos(a).toFloat()) * (r * .66f), st * 1.4f, StrokeCap.Round); drawCircle(line, st, c) }
        3 -> { val r = s * .4f; drawCircle(line.copy(alpha = .12f), r, c); if (v > 0) drawArc(Color(0xFF2E9C93), -90f, 90f * v.coerceAtMost(4), true, c - Offset(r, r), Size(r * 2, r * 2)); drawCircle(line, r, c, style = Stroke(st)) }
        else -> { val n = v; val cols = when { n <= 2 -> n; n <= 4 -> 2; n <= 9 -> 3; else -> 4 }; val rows = (n + cols - 1) / cols; val g = s * .8f / maxOf(cols, rows); val o = c - Offset(g * (cols - 1) / 2f, g * (rows - 1) / 2f)
            for (k in 0 until n) drawCircle(Color(0xFFE0566B), g * .32f, o + Offset(k % cols * g, k / cols * g)) }
    }
}

private fun DrawScope.drawRiddleGear(c: Offset, r: Float, teeth: Int, angle: Float, tint: Color) {
    val p = Path(); val inner = r * .82f; val n = teeth * 4
    for (k in 0 until n) { val a = angle + k * 2 * PI.toFloat() / n; val rr = if (k % 4 == 1 || k % 4 == 2) r else inner; val pt = c + Offset(cos(a), sin(a)) * rr; if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }
    p.close()
    drawPath(p, Color.Black.copy(alpha = .18f), style = Stroke(r * .08f)); translate(r * .04f, r * .07f) { drawPath(p, Color.Black.copy(alpha = .15f)) }
    drawPath(p, Brush.linearGradient(listOf(lerp(tint, Color.White, .45f), tint, lerp(tint, Color.Black, .3f)), c - Offset(r, r), c + Offset(r, r)))
    drawCircle(lerp(tint, Color.Black, .25f), r * .5f, c, style = Stroke(r * .08f))
    for (k in 0 until 4) { val a = angle + k * PI.toFloat() / 2; drawLine(lerp(tint, Color.Black, .22f), c, c + Offset(cos(a), sin(a)) * (r * .5f), r * .1f, StrokeCap.Round) }
    drawCircle(lerp(tint, Color.White, .6f), r * .16f, c); drawCircle(lerp(tint, Color.Black, .4f), r * .07f, c)
}

private fun DrawScope.drawRiddleGears(art: RiddleArt.Gears, area: Size, spin: Float, solved: Boolean, answer: Int, done: Float) {
    val w = area.width; val h = area.height; val teeth = 10
    val centres: List<Offset>; val r: Float
    if (!art.ring) {
        r = minOf(w * .92f / ((art.n - 1) * 1.61f + 2f), h * .30f); val d = r * 1.86f; val dx = d * .866f; val a = d * .25f
        val total = (art.n - 1) * dx; centres = List(art.n) { i -> Offset(w / 2 - total / 2 + i * dx, h * .55f + if (i % 2 == 0) -a else a) }
    } else {
        val k = sin(PI / art.n).toFloat(); r = minOf(w, h) * .44f / (1f + .93f / k); val rr = r * .93f / k
        centres = List(art.n) { i -> val a = -PI / 2 + i * 2 * PI / art.n; Offset(w / 2 + cos(a).toFloat() * rr, h * .52f + sin(a).toFloat() * rr) }
    }
    val jam = art.ring && art.n % 2 == 1
    val turn = if (solved && !jam) spin * 2 * PI.toFloat() * done else 0f
    val wiggle = if (solved && jam) sin(spin * 60f) * .04f * done else 0f
    val tints = listOf(Color(0xFFD9A441), Color(0xFFB7BEC9))
    for ((i, c) in centres.withIndex()) {
        val dir = if (i % 2 == 0) 1f else -1f
        val base = if (i % 2 == 0) 0f else PI.toFloat() / teeth
        drawRiddleGear(c, r, teeth, base + dir * turn + wiggle * dir, tints[i % 2])
    }
    // The first gear's arrow: clockwise.
    val c0 = centres[0]; val ar = r * 1.28f
    drawArc(Color(0xFFE0566B), -150f, 110f, false, c0 - Offset(ar, ar), Size(ar * 2, ar * 2), style = Stroke(r * .12f, cap = StrokeCap.Round))
    val tip = c0 + Offset(cos(-40 * PI / 180).toFloat(), sin(-40 * PI / 180).toFloat()) * ar
    val head = Path().apply { moveTo(tip.x + r * .16f, tip.y + r * .2f); lineTo(tip.x - r * .22f, tip.y + r * .08f); lineTo(tip.x + r * .06f, tip.y - r * .24f); close() }; drawPath(head, Color(0xFFE0566B))
    if (!art.ring) { val cl = centres.last(); if (!solved) drawRiddleQuestion(cl, r * .32f, Color(0xFF7457C8)) }
}

private fun DrawScope.drawRiddleThing(kind: Int, foot: Offset, s: Float) {
    val col = RiddleThingColours[kind % 4]; val hi = lerp(col, Color.White, .5f); val lo = lerp(col, Color.Black, .3f)
    drawOval(Color.Black.copy(alpha = .18f), foot + Offset(-s * .42f, -s * .06f), Size(s * .84f, s * .14f))
    when (kind) {
        0 -> { val c = foot - Offset(0f, s * .42f); drawCircle(SafeBrush.radialGradient(listOf(hi, col, lo), c - Offset(s * .14f, s * .14f), s * .6f), s * .42f, c); drawCircle(Color.White.copy(alpha = .55f), s * .09f, c - Offset(s * .15f, s * .16f)) }
        1 -> { val q = s * .38f; val top = foot - Offset(0f, q * 2.1f)
            val front = Path().apply { moveTo(foot.x - q, foot.y - q * .5f); lineTo(foot.x, foot.y); lineTo(foot.x, foot.y - q * 1.3f); lineTo(foot.x - q, foot.y - q * 1.8f); close() }
            val side = Path().apply { moveTo(foot.x, foot.y); lineTo(foot.x + q, foot.y - q * .5f); lineTo(foot.x + q, foot.y - q * 1.8f); lineTo(foot.x, foot.y - q * 1.3f); close() }
            val lid = Path().apply { moveTo(foot.x - q, foot.y - q * 1.8f); lineTo(foot.x, foot.y - q * 1.3f); lineTo(foot.x + q, foot.y - q * 1.8f); lineTo(top.x, top.y - q * .2f); close() }
            drawPath(front, col); drawPath(side, lo); drawPath(lid, hi) }
        2 -> { val q = s * .44f; val p = Path().apply { moveTo(foot.x, foot.y - q * 2f); lineTo(foot.x + q, foot.y - q * .15f); quadraticBezierTo(foot.x, foot.y + q * .2f, foot.x - q, foot.y - q * .15f); close() }
            drawPath(p, Brush.horizontalGradient(listOf(hi, col, lo), foot.x - q, foot.x + q)) }
        else -> { val c = foot - Offset(0f, s * .32f); drawCircle(SafeBrush.radialGradient(listOf(hi, col, lo), c - Offset(s * .1f, s * .1f), s * .5f), s * .32f, c); val c2 = c - Offset(0f, s * .34f); drawCircle(SafeBrush.radialGradient(listOf(hi, col), c2 - Offset(s * .05f, s * .05f), s * .3f), s * .2f, c2)
            drawLine(Color(0xFF6B4A2B), c2 - Offset(0f, s * .16f), c2 - Offset(-s * .06f, s * .3f), s * .05f, StrokeCap.Round); riddleOval(Color(0xFF52B45A), Rect(c2 + Offset(s * .02f, -s * .34f), Size(s * .18f, s * .09f))) }
    }
}

private fun DrawScope.drawRiddleBalance(p: RiddleArt.Pan, top: Offset, s: Float, thin: Float) {
    val wood = Color(0xFF8A5A33); val brass = Color(0xFFCFA046); val tilt = p.tilt * 12f
    val foot = top + Offset(0f, s * .9f)
    drawLine(wood, top + Offset(0f, s * .1f), foot, s * .05f, StrokeCap.Round)
    drawRoundRect(lerp(wood, Color.Black, .2f), foot - Offset(s * .18f, s * .02f), Size(s * .36f, s * .06f), CornerRadius(s * .03f))
    val pivot = top + Offset(0f, s * .14f); val half = s * .44f
    val rad = tilt * PI.toFloat() / 180f; val dir = Offset(cos(rad), sin(rad))
    val lEnd = pivot - dir * half; val rEnd = pivot + dir * half
    drawLine(brass, lEnd, rEnd, s * .035f, StrokeCap.Round); drawCircle(lerp(brass, Color.Black, .3f), s * .04f, pivot)
    for ((end, thing, count) in listOf(Triple(lEnd, p.left, p.leftCount), Triple(rEnd, p.right, p.rightCount))) {
        val pan = end + Offset(0f, s * .36f)
        drawLine(brass.copy(alpha = .8f), end, pan + Offset(-s * .16f, 0f), thin); drawLine(brass.copy(alpha = .8f), end, pan + Offset(s * .16f, 0f), thin)
        val k = s * .2f / maxOf(1, count).let { if (it >= 3) 1.6f else if (it == 2) 1.2f else 1f }
        for (j in 0 until count) drawRiddleThing(thing, pan + Offset((j - (count - 1) / 2f) * k * .95f, 0f), k)
        drawArc(lerp(brass, Color.Black, .1f), 0f, 180f, true, pan - Offset(s * .18f, s * .06f), Size(s * .36f, s * .12f))
    }
}

private fun DrawScope.drawRiddleGlyph(kind: Int, c: Offset, s: Float, odd: Boolean, subtle: Boolean, line: Color) {
    val st = maxOf(1.5f, s * .07f)
    when (kind) {
        0 -> rotate(if (odd) (if (subtle) 14f else 35f) else 0f, c) { drawLine(line, c - Offset(s * .36f, 0f), c + Offset(s * .26f, 0f), st * 1.3f, StrokeCap.Round); val h = Path().apply { moveTo(c.x + s * .4f, c.y); lineTo(c.x + s * .12f, c.y - s * .22f); lineTo(c.x + s * .12f, c.y + s * .22f); close() }; drawPath(h, Color(0xFF3E7BE0)) }
        1 -> { val r = s * .4f; drawCircle(Color(0xFFFFEDC2), r, c); drawCircle(line, r, c, style = Stroke(st)); val min = if (odd) (if (subtle) 2 else 4) else 0
            drawLine(line, c, c + Offset(0f, -r * .72f), st, StrokeCap.Round); val a = (3 + min) * PI / 6; drawLine(Color(0xFFE0566B), c, c + Offset(sin(a).toFloat(), -cos(a).toFloat()) * (r * .5f), st * 1.2f, StrokeCap.Round) }
        2 -> scale(if (odd) -1f else 1f, 1f, c) { val p = Path().apply { moveTo(c.x - s * .36f, c.y + s * .2f); cubicTo(c.x - s * .3f, c.y - s * .4f, c.x + s * .3f, c.y - s * .4f, c.x + s * .38f, c.y - s * .3f); cubicTo(c.x + s * .3f, c.y + s * .25f, c.x - s * .1f, c.y + s * .35f, c.x - s * .36f, c.y + s * .2f); close() }
            drawPath(p, Color(0xFF52B45A)); drawLine(lerp(Color(0xFF52B45A), Color.Black, .35f), c + Offset(-s * .3f, s * .16f), c + Offset(s * .3f, -s * .26f), st * .8f, StrokeCap.Round); drawLine(Color(0xFF6B4A2B), c + Offset(-s * .36f, s * .2f), c + Offset(-s * .46f, s * .36f), st, StrokeCap.Round) }
        3 -> scale(if (odd && !subtle) -1f else 1f, 1f, c) { val body = Path().apply { moveTo(c.x + s * .38f, c.y); cubicTo(c.x + s * .2f, c.y - s * .3f, c.x - s * .2f, c.y - s * .26f, c.x - s * .2f, c.y); cubicTo(c.x - s * .2f, c.y + s * .26f, c.x + s * .2f, c.y + s * .3f, c.x + s * .38f, c.y); close() }
            val tail = Path().apply { moveTo(c.x - s * .18f, c.y); lineTo(c.x - s * .42f, c.y - s * .2f); lineTo(c.x - s * .42f, c.y + s * .2f); close() }
            drawPath(tail, Color(0xFFE88A3A)); drawPath(body, Color(0xFFF2A14E)); if (!(odd && subtle)) drawCircle(line, s * .045f, c + Offset(s * .2f, -s * .05f)) else drawCircle(line, s * .045f, c + Offset(s * .02f, -s * .05f)) }
        4 -> { val p = Offset(c.x - s * .2f, c.y); drawCircle(Color(0xFFD9A441), s * .2f, p); drawCircle(RiddleTone.paper, s * .08f, p); drawRect(Color(0xFFD9A441), Offset(p.x + s * .14f, c.y - s * .05f), Size(s * .44f, s * .1f))
            val teeth = if (odd) (if (subtle) listOf(0, 2) else listOf(1)) else listOf(0, 1)
            for (t in teeth) drawRect(Color(0xFFD9A441), Offset(p.x + s * (.3f + t * .12f), c.y + s * .05f), Size(s * .07f, s * .12f)) }
        else -> scale(if (odd) -1f else 1f, 1f, c) { val r = s * .38f; val p = Path().apply { addOval(Rect(c, r)) }; val cut = Path().apply { addOval(Rect(c + Offset(r * .45f, -r * .2f), r * .9f)) }
            drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, p, cut), Color(0xFFF2C14E)) }
    }
}

private fun DrawScope.riddleOval(color: Color, r: Rect) = drawOval(color, r.topLeft, r.size)
private fun DrawScope.riddleOval(brush: Brush, r: Rect) = drawOval(brush, r.topLeft, r.size)

private fun DrawScope.drawRiddleLamp(c: Offset, r: Float, glow: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xAAFFE9A8), Color.Transparent), c, r * 1.4f * glow), r * 1.4f * glow, c)
    drawCircle(Color(0xFFFFF3C4), r * .55f, c - Offset(0f, r * .1f)); drawRect(Color(0xFF8A6A2C), c + Offset(-r * .25f, r * .42f), Size(r * .5f, r * .32f))
}

// ==================== THE OWL ====================

/** The owl who reads the riddles. [pose] 0 thinking, 1 pleased, 2 puzzled. [hop] runs 0..1 when it jumps for joy. */
@Composable
private fun RiddleOwl(modifier: Modifier, pose: Int, hop: Animatable<Float, *>) {
    val blink = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)))
    val k by androidx.compose.animation.core.animateFloatAsState(pose.toFloat(), spring(dampingRatio = .6f, stiffness = 300f))
    Canvas(modifier.semantics { contentDescription = when (pose) { 1 -> "The owl is pleased"; 2 -> "The owl is puzzled"; else -> "The owl is thinking" } }) {
        val b = blink.value; val shut = if (b > .95f) sin((b - .95f) / .05f * PI.toFloat()) else 0f
        drawRiddleOwl(Offset(size.width / 2, size.height * .56f - sin(hop.value * PI.toFloat()) * size.height * .14f), size.minDimension * .46f, pose, k, shut)
    }
}

internal fun DrawScope.drawRiddleOwl(c: Offset, r: Float, pose: Int, k: Float, shut: Float) {
    val tilt = if (pose == 2) -10f else 0f
    rotate(tilt, c) {
        val brown = Color(0xFF8C5A3C); val light = Color(0xFFC58B5E); val belly = Color(0xFFF3DDBD)
        riddleOval(Color.Black.copy(alpha = .22f), Rect(c + Offset(-r * .7f, r * .86f), Size(r * 1.4f, r * .22f)))
        // Ear tufts and body.
        for (sx in listOf(-1f, 1f)) { val t = Path().apply { moveTo(c.x + sx * r * .35f, c.y - r * .62f); lineTo(c.x + sx * r * .78f, c.y - r * 1.05f); lineTo(c.x + sx * r * .74f, c.y - r * .42f); close() }; drawPath(t, brown) }
        riddleOval(SafeBrush.radialGradient(listOf(light, brown), c - Offset(r * .3f, r * .4f), r * 1.4f), Rect(c - Offset(r * .82f, r * .78f), Size(r * 1.64f, r * 1.72f)))
        riddleOval(belly, Rect(c + Offset(-r * .48f, r * .02f), Size(r * .96f, r * .84f)))
        for (j in 0 until 3) for (i in 0 until 3 - j % 2) drawArc(Color(0xFFD9B48D), 0f, 180f, false, c + Offset(-r * .3f + i * r * .22f + (j % 2) * r * .11f, r * .2f + j * r * .18f), Size(r * .16f, r * .1f), style = Stroke(r * .03f))
        // Wings: raised for joy, one at the chin when thinking, one scratching when puzzled.
        val joy = (k - 0f).coerceIn(0f, 1f) * if (pose == 1) 1f else 0f
        for (sx in listOf(-1f, 1f)) {
            val up = if (pose == 1) 1f else if (pose == 0 && sx > 0) .55f else if (pose == 2 && sx < 0) .9f else 0f
            rotate(sx * (-20f - 70f * up), c + Offset(sx * r * .66f, r * .1f)) { riddleOval(lerp(brown, Color.Black, .12f), Rect(c + Offset(sx * r * .66f - r * .2f, -r * .1f), Size(r * .4f, r * .78f))) }
        }
        // Face discs and eyes.
        for (sx in listOf(-1f, 1f)) {
            val e = c + Offset(sx * r * .33f, -r * .34f)
            drawCircle(Color(0xFFF7E8D2), r * .33f, e); drawCircle(Color(0xFFEBC68F), r * .33f, e, style = Stroke(r * .04f))
            if (pose == 1 || shut > .5f) drawArc(Color(0xFF3A2416), 200f, 140f, false, e - Offset(r * .16f, r * .06f), Size(r * .32f, r * .26f), style = Stroke(r * .07f, cap = StrokeCap.Round))
            else {
                val look = if (pose == 0) Offset(r * .05f, -r * .08f) else if (pose == 2 && sx > 0) Offset(0f, 0f) else Offset(0f, r * .02f)
                val pr = if (pose == 2 && sx > 0) r * .1f else r * .15f
                drawCircle(Color(0xFF2B1A12), pr, e + look); drawCircle(Color.White, pr * .35f, e + look - Offset(pr * .3f, pr * .35f))
            }
        }
        val beak = Path().apply { moveTo(c.x - r * .09f, c.y - r * .2f); lineTo(c.x + r * .09f, c.y - r * .2f); lineTo(c.x, c.y - r * .02f); close() }; drawPath(beak, Color(0xFFF2A033))
        if (joy > 0f) for (i in 0 until 3) { val a = -PI / 2 + (i - 1) * .7; drawLine(Color(0xFFFFD45E).copy(alpha = joy), c + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * 1.25f), c + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * 1.45f), r * .07f, StrokeCap.Round) }
        // Feet on a little branch.
        drawLine(Color(0xFF6B4A2B), c + Offset(-r * .95f, r * .94f), c + Offset(r * .95f, r * .9f), r * .12f, StrokeCap.Round)
        for (sx in listOf(-1f, 1f)) for (t in -1..1) drawLine(Color(0xFFF2A033), c + Offset(sx * r * .25f, r * .84f), c + Offset(sx * r * .25f + t * r * .07f, r * .96f), r * .05f, StrokeCap.Round)
    }
}

// ==================== COVER AND GUIDE ====================

private val RiddleSampleAnswers = listOf("An egg", "A promise", "A window", "A pencil")

/** A small slate with the owl, a riddle bubble and answer cards, for the cover and the guide. */
private fun DrawScope.riddleMini(ink: PuzzleInk, area: Size, at: Offset, pose: Int, picked: Int, hint: Float = 0f, shut: Float = 0f) = translate(at.x, at.y) {
    val r = CornerRadius(area.minDimension * .07f)
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, area.height * .02f), area, r)
    drawRoundRect(Color(0xFFD7A64C), size = area, cornerRadius = r)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2C3A6E), Color(0xFF1E2852))), Offset(area.width * .025f, area.width * .025f), Size(area.width * .95f, area.height - area.width * .05f), r)
    drawRiddleOwl(Offset(area.width * .17f, area.height * .22f), area.width * .1f, pose, pose.toFloat(), shut)
    val bub = Rect(area.width * .32f, area.height * .07f, area.width * .94f, area.height * .40f)
    drawRoundRect(Color(0xFFFFF6E9), bub.topLeft, bub.size, CornerRadius(bub.height * .25f))
    for (k in 0 until 3) drawRoundRect(Color(0xFF3F1B45).copy(alpha = .75f), bub.topLeft + Offset(bub.width * .1f, bub.height * (.22f + k * .22f)), Size(bub.width * (if (k == 2) .5f else .8f), bub.height * .1f), CornerRadius(bub.height * .05f))
    if (hint > 0f) drawRoundRect(Color(0xFFFFC94A).copy(alpha = hint), Offset(area.width * .06f, area.height * .44f), Size(area.width * .88f, area.height * .09f), CornerRadius(area.height * .04f))
    val faces = listOf(Color(0xFFFFD9D4), Color(0xFFCFF1EC), Color(0xFFFFEDC2), Color(0xFFE6DDFF)); val badges = listOf(Color(0xFFE0566B), Color(0xFF2E9C93), Color(0xFFD99A1E), Color(0xFF7457C8))
    for (i in 0 until 4) {
        val o = Offset(area.width * (.06f + (i % 2) * .45f), area.height * (.58f + (i / 2) * .2f)); val sz = Size(area.width * .43f, area.height * .16f)
        val face = if (i == picked) Color(0xFF3BB273) else faces[i]
        drawRoundRect(lerp(face, Color.Black, .25f), o, sz, CornerRadius(sz.height * .3f)); drawRoundRect(face, o, Size(sz.width, sz.height * .88f), CornerRadius(sz.height * .3f))
        drawCircle(if (i == picked) Color.White else badges[i], sz.height * .26f, o + Offset(sz.height * .45f, sz.height * .44f))
        if (i == picked) drawBrainTick(o + Offset(sz.height * .45f, sz.height * .44f), sz.height * .14f, Color(0xFF3BB273))
        with(ink) { word(RiddleSampleAnswers[i], o + Offset(sz.width * .58f, sz.height * .44f), sz.height * .32f, if (i == picked) Color.White else Color(0xFF3F1B45)) }
    }
}

internal val RiddleCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val h = size.height * .9f; val w = minOf(size.width * .8f, h * 1.18f); val hh = w / 1.18f
    riddleMini(ink, Size(w, hh), Offset((size.width - w) / 2, (size.height - hh) / 2), 1, 0)
}

internal val RiddleGuide = listOf(
    GuidePage("Read, then tap", "The owl reads a riddle with a twist. Tap the answer you think is right.", 4f) { t, m ->
        val ink = PuzzleInk(m); val w = size.width * .8f; val hh = w / 1.18f; val o = Offset((size.width - w) / 2, (size.height - hh) / 2)
        val done = t > 2f; riddleMini(ink, Size(w, hh), o, if (done) 1 else 0, if (done) 0 else -1)
        drawFinger(o + Offset(w * .3f, hh * .7f), size.width * .12f, smooth(t, .4f, .9f) * (1f - smooth(t, 2.6f, 3f)), t in 1.6f..2.2f)
    },
    GuidePage("Answer in the picture", "Some riddles are pictures: count, compare, or tap the right thing on the page.", 4f) { t, m ->
        val w = size.width * .8f; val hh = size.height * .86f; val o = Offset((size.width - w) / 2, (size.height - hh) / 2)
        translate(o.x, o.y) {
            drawRoundRect(Color(0xFFFFF9EE), size = Size(w, hh), cornerRadius = CornerRadius(hh * .08f))
            val art = RiddleArt.Scales(listOf(RiddleArt.Pan(0, 1, 1, 1, -1), RiddleArt.Pan(2, 1, 1, 1, 1)), listOf(0, 1, 2))
            val s = RiddleState(items = listOf(0), solved = t > 2.2f)
            val item = RiddleItem(0, 1, "", listOf("a", "b", "c"), 0, "", "", art, true)
            drawRiddleArt(art, PuzzleInk(m), Size(w, hh), s, item, 0f, smooth(t, 2.2f, 2.6f))
            val tr = riddleTargets(art, Size(w, hh))[0]
            drawFinger(tr.center + Offset(tr.width * .2f, tr.height * .3f), size.width * .12f, smooth(t, .4f, .9f) * (1f - smooth(t, 3f, 3.4f)), t in 1.8f..2.4f)
        }
    },
    GuidePage("Stuck? Ask the lamp", "Hint gives you one helpful sentence. A wrong answer is fine: try another one.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = size.width * .8f; val hh = w / 1.18f
        riddleMini(ink, Size(w, hh), Offset((size.width - w) / 2, (size.height - hh) / 2), 2, -1, smooth(t, .6f, 1.2f))
    },
    GuidePage("Five riddles a level", "First-try answers earn the most and build a run. Endless keeps the riddles coming.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = size.width * .8f; val hh = w / 1.18f
        riddleMini(ink, Size(w, hh), Offset((size.width - w) / 2, (size.height - hh) / 2), 1, 0, 0f, if ((t % 1.8f) > 1.7f) 1f else 0f)
        for (i in 0 until 5) { val on = t > .4f + i * .45f; drawCircle(if (on) Color(0xFFFFC94A) else Color.White.copy(alpha = .5f), size.width * .025f, Offset(size.width / 2 + (i - 2) * size.width * .08f, size.height * .06f)) }
    },
)
