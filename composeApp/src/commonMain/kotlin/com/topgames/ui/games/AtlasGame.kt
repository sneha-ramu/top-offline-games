package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import com.topgames.core.games.Atlas
import com.topgames.core.games.AtlasQuestion
import com.topgames.core.games.AtlasState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Atlas Trivia: a brass globe on a map table. Each right answer lifts the little balloon; once answered, the globe turns to the place.

@Composable
internal fun AtlasGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    val prefs = rememberPuzzlePrefs(store, state)
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val saved = rememberSavedGame<AtlasState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.items.isNotEmpty() && it.items.all(Atlas::valid) && it.at in it.items.indices }
        val first = remember(session) { saved ?: if (endless) Atlas.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("topic", -1)) else Atlas.new(level) }
        AtlasTable(game, store, session, endless, first, prefs)
    }
}

private object AtlasTone {
    val table get() = if (Look.dark) Color(0xFF16324A) else Color(0xFF2F7FA8)
    val tableLow get() = if (Look.dark) Color(0xFF0E2233) else Color(0xFF1F5E85)
    val rim get() = if (Look.dark) Color(0xFF8C6A3A) else Color(0xFFC8954E)
    val paper get() = if (Look.dark) Color(0xFF2C2A3D) else Color(0xFFFFF6E2)
    val ink get() = if (Look.dark) Color(0xFFF4EBDD) else Color(0xFF3B2A1E)
    val looks get() = if (Look.dark) listOf(
        BrainAnswerLook(Color(0xFF256F7A), Color(0xFFE9FFFD), Color(0xFF7FD8CF)), BrainAnswerLook(Color(0xFF8A6A2C), Color(0xFFFFF7E2), Color(0xFFF2C14E), Color(0xFF4A3006)),
        BrainAnswerLook(Color(0xFF8E4A4A), Color(0xFFFFF1EC), Color(0xFFFF9A84)), BrainAnswerLook(Color(0xFF3F6B3A), Color(0xFFEFFFE8), Color(0xFF9CD98A), Color(0xFF173312))
    ) else listOf(
        BrainAnswerLook(Color(0xFFD2F1EE), Color(0xFF113F3B), Color(0xFF2A9D8F)), BrainAnswerLook(Color(0xFFFFEDC7), Color(0xFF4E3508), Color(0xFFD99A1E)),
        BrainAnswerLook(Color(0xFFFFDCD3), Color(0xFF5A2218), Color(0xFFE76F51)), BrainAnswerLook(Color(0xFFDDF0D3), Color(0xFF1F3B17), Color(0xFF5E9E4A))
    )
}

@Composable
private fun AtlasTable(game: VaultGame, store: TopGamesStore, session: Long, endless: Boolean, first: AtlasState, prefs: PuzzlePrefs) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    AutoSaveGame(store, game.id, session, inProgress = !now.settled) { now }
    val q = remember(now.items, now.at) { Atlas.current(now) }
    var shake by remember(session, q.id) { mutableStateOf(0) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }
    var options by remember { mutableStateOf(false) }
    val reveal = remember(session) { Animatable(if (now.picked >= 0) 1f else 0f) }
    val enter = remember(session) { Animatable(1f) }
    val lift = remember(session) { Animatable(minOf(now.streak, 6) / 6f) }
    LaunchedEffect(q.id) { if (now.picked < 0) { reveal.snapTo(0f); enter.snapTo(0f); enter.animateTo(1f, spring(dampingRatio = .78f, stiffness = 300f)) } }

    fun choose(c: Int) {
        if (now.picked >= 0 || now.settled || now.reviewing || c in now.cut) return
        val before = now; now = Atlas.choose(now, c); val ok = c == q.answer
        if (ok) {
            store.playClip("atlas_right.wav", (now.streak - 1).coerceIn(0, 6), .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            sparks.burst(Offset(boardSize.width / 2, boardSize.height * .66f), Color(0xFFFFD45E), boardSize.width / 10f, 12, 1f)
            sparks.say("+${now.score - before.score}", Offset(boardSize.width / 2, boardSize.height * .55f), Color(0xFFFFF2C4), true)
            if (now.streak >= 3 && now.streak % 3 == 0) scope.launch { delay(260); sparks.say("${now.streak} in a row!", Offset(boardSize.width / 2, boardSize.height * .42f), Color(0xFFB8F5D0), false) }
        } else { shake++; store.playClip("atlas_wrong.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        if (endless) { store.updateVaultBestScore(game, now.score); if (now.bestStreak > prefs.number("bestRun", 0)) prefs.set("bestRun", now.bestStreak) }
        scope.launch { lift.animateTo(minOf(now.streak, 6) / 6f, spring(dampingRatio = .5f, stiffness = 120f)) }
        if (q.spot != null) scope.launch { delay(250); store.playClip("atlas_spin.wav", gain = .35f) }
        scope.launch { delay(if (ok) 420 else 650); reveal.animateTo(1f, spring(dampingRatio = .8f, stiffness = 320f)) }
    }
    fun next() {
        if (now.picked < 0 || now.settled) return
        if (now.reviewing) {
            now = now.copy(settled = true); val done = now
            scope.launch {
                delay(600)
                if (Atlas.won(done)) store.recordVaultWin(game, done.score, Atlas.praise(done), Atlas.stars(done))
                else store.recordVaultLoss(game, "${Atlas.right(done)} of ${Atlas.RoundSize}", "Six right answers move you on. A new round has fresh questions.")
            }
            return
        }
        now = Atlas.next(now)
        store.playClip(if (now.reviewing) "atlas_round.wav" else "atlas_tap.wav", gain = .45f)
    }
    fun cut() { if (now.picked >= 0 || now.cut.isNotEmpty() || now.reviewing) return; now = Atlas.cutTwo(now); store.playClip("atlas_tap.wav", 2, .45f) }

    PuzzleRoom({ k, _ ->
        when {
            k == Key.Enter || k == Key.NumPadEnter || k == Key.Spacebar -> { next(); true }
            k == Key.H -> { cut(); true }
            else -> { val d = digitOf(k) ?: when (k) { Key.A -> 1; Key.B -> 2; Key.C -> 3; Key.D -> 4; else -> null }; if (d != null && d in 1..4) { choose(d - 1); true } else false }
        }
    }) { low ->
        ArcadeTable(tall = .56f..1.0f, wide = 1.15f..1.75f, topHeight = 84.dp,
            top = { m, _ ->
                val s = now
                val title = if (endless) "Endless  ·  ${if (s.topic < 0) "all topics" else Atlas.Topics[s.topic].lowercase()}  ·  best run ${maxOf(prefs.number("bestRun", 0), s.bestStreak)}"
                    else if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f) "Question ${minOf(s.at + 1, s.items.size)} of ${s.items.size}"
                    else "Level ${s.level}  ·  ${Atlas.band(s.level)}  ·  question ${minOf(s.at + 1, s.items.size)} of ${s.items.size}"
                PuzzleTop(m, title, if (endless) "Run ${s.streak}" else "${Atlas.right(s)} right", if (endless) null else s.marks.size / s.items.size.toFloat(), if (endless) ({ options = true }) else null)
            },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { mm -> ToolTile(mm, Icons.Rounded.ContentCut, if (now.cut.isNotEmpty()) "Two gone" else "Fifty-fifty", ready = now.picked < 0 && now.cut.isEmpty() && !now.reviewing, onClick = { cut() }) },
                    { mm -> EndlessTool(mm, store, game.id, endless) })
            }
        ) { wide ->
            val flat = wide || boardSize.width > boardSize.height * 1.12f
            val atlasClock = rememberBrainClock()
            Box(Modifier.fillMaxSize().onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }.drawBehind { drawAtlasTable(now, endless); drawBrainMotes(atlasClock.value, 11, 10, Color.White.copy(alpha = .35f), 2.5.dp.toPx(), .5f) }
                .semantics { contentDescription = "Question: ${q.text}" }) {
                if (now.reviewing) AtlasReview(Modifier.fillMaxSize().padding(14.dp), now, ::next)
                else AtlasContent(q, now, flat, low, shake, reveal.value, enter.value, lift.value, ::choose, ::next)
                SparkLayer(sparks, Modifier.fillMaxSize())
            }
        }
    }
    OptionsSheet(options, "Endless questions", { options = false }) {
        ChoiceRow("Topics", "Which questions keep coming.", listOf("All") + Atlas.Topics, now.topic + 1) { t ->
            prefs.set("topic", t - 1); now = now.copy(topic = t - 1)
        }
    }
}

@Composable
private fun AtlasContent(q: AtlasQuestion, s: AtlasState, flat: Boolean, low: Boolean, shake: Int, reveal: Float, enter: Float, lift: Float, choose: (Int) -> Unit, next: () -> Unit) {
    val pad = if (low) 10.dp else 14.dp
    val globe: @Composable (Modifier) -> Unit = { m -> AtlasGlobeView(m, q, s, lift) }
    val card: @Composable (Modifier) -> Unit = { m ->
        Surface(m.fillMaxWidth().graphicsLayer { alpha = enter.coerceIn(0f, 1f); translationY = (1f - enter) * 24.dp.toPx() }, shape = RoundedCornerShape(20.dp), color = AtlasTone.paper, contentColor = AtlasTone.ink, shadowElevation = 6.dp) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = if (low) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Canvas(Modifier.size(if (low) 30.dp else 38.dp)) { drawAtlasEmblem(q.topic, center, size.minDimension) }
                Column(Modifier.weight(1f)) {
                    Text(Atlas.Topics[q.topic].uppercase(), fontSize = 13.sp, fontWeight = FontWeight.Black, color = AtlasTone.ink.copy(alpha = .55f), letterSpacing = 1.sp)
                    var fs by remember(q.text) { mutableStateOf(if (low) 17 else 20) }
                    Text(q.text, fontSize = fs.sp, lineHeight = (fs * 1.25f).sp, fontWeight = FontWeight.Bold, maxLines = 4, onTextLayout = { if (it.hasVisualOverflow && fs > 13) fs-- })
                }
            }
        }
    }
    val answers: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            if (reveal < .99f) AtlasAnswers(flat, Modifier.fillMaxWidth().align(Alignment.BottomCenter).graphicsLayer { alpha = (1f - reveal).coerceIn(0f, 1f) }, q, s, shake, low, enter, choose)
            if (s.picked >= 0) AtlasFact(Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = reveal.coerceIn(0f, 1f); translationY = (1f - reveal) * 50.dp.toPx() }, q, s, low, next)
        }
    }
    if (flat) Row(Modifier.fillMaxSize().padding(pad), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) { globe(Modifier.weight(1f).fillMaxWidth()); card(Modifier) }
        answers(Modifier.weight(1f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 10.dp)) {
        globe(Modifier.weight(1f).fillMaxWidth())
        card(Modifier)
        answers(Modifier.fillMaxWidth().heightIn(min = if (low) 160.dp else 236.dp))
    }
}

@Composable
private fun AtlasAnswers(stack: Boolean, modifier: Modifier, q: AtlasQuestion, s: AtlasState, shake: Int, low: Boolean, enter: Float, choose: (Int) -> Unit) {
    val looks = AtlasTone.looks; val tags = listOf("A", "B", "C", "D"); val long = stack || q.choices.any { it.length > 15 } ||
        (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f && q.choices.any { it.length > 6 })
    val h = if (low) 44.dp else 54.dp; val fs = if (low) 15 else if (long) 16 else 18
    fun mark(i: Int) = when { s.picked < 0 -> BrainAnswerMark.None; i == q.answer -> BrainAnswerMark.Right; i == s.picked -> BrainAnswerMark.Wrong; else -> BrainAnswerMark.None }
    @Composable fun one(m: Modifier, i: Int, hh: androidx.compose.ui.unit.Dp) =
        BrainAnswer(m.graphicsLayer { translationY = (1f - enter) * (36 + i * 20).dp.toPx(); alpha = enter.coerceIn(0f, 1f) }, q.choices[i], tags[i], looks[i], mark(i), i in s.cut || (s.picked >= 0 && i != q.answer && i != s.picked), if (i == s.picked) shake else 0, hh, fs) { choose(i) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp, Alignment.Bottom)) {
        if (long) for (i in q.choices.indices) one(Modifier.fillMaxWidth(), i, h)
        else q.choices.indices.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (i in row) one(Modifier.weight(1f), i, h + 10.dp) } }
    }
}

@Composable
private fun AtlasFact(modifier: Modifier, q: AtlasQuestion, s: AtlasState, low: Boolean, next: () -> Unit) {
    val ok = s.picked == q.answer
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = if (low) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val c = if (ok) Look.Leaf else Look.Berry
                Canvas(Modifier.size(26.dp)) { drawCircle(c); if (ok) drawBrainTick(center, size.minDimension * .24f, Color.White) else drawBrainCross(center, size.minDimension * .2f, Color.White) }
                Text(if (ok) "Right: ${q.choices[q.answer]}" else "The answer: ${q.choices[q.answer]}", Modifier.weight(1f), fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 2)
            }
            Text(q.fact, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), fontSize = 15.sp, lineHeight = 20.sp, color = Look.InkSoft, fontWeight = FontWeight.SemiBold)
            LookButton(if (Atlas.roundDone(s)) "See the round" else "Next question", Modifier.fillMaxWidth(), height = if (low) 44.dp else 50.dp, onClick = next)
        }
    }
}

/** The end of a level round: how many were right, and every missed question with its answer, before moving on. */
@Composable
private fun AtlasReview(modifier: Modifier, s: AtlasState, next: () -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .7f, stiffness = 260f)) }
    val missed = remember(s.marks) { Atlas.missed(s) }; val won = Atlas.won(s)
    Surface(modifier.graphicsLayer { alpha = k.value.coerceIn(0f, 1f); scaleX = .9f + .1f * k.value; scaleY = scaleX }, shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                val n = s.marks.size; val gap = minOf(size.width / (n + 1), 34.dp.toPx())
                for ((i, m) in s.marks.withIndex()) drawAtlasPennant(Offset(size.width / 2 + (i - (n - 1) / 2f) * gap, 6.dp.toPx()), gap * .8f, if (m == 1) 1 else 2, (k.value * n - i).coerceIn(0f, 1f))
            }
            Text(if (won) Atlas.praise(s) else "Round over", fontSize = 19.sp, fontWeight = FontWeight.Black)
            Text("${Atlas.right(s)} / ${Atlas.RoundSize}", fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Black, color = Look.Accent)
            Text(if (won) "${s.score} points. Six right answers were needed." else "Six right answers move you on.", fontSize = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
            if (missed.isNotEmpty()) {
                Text("Worth remembering", Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = 15.sp, fontWeight = FontWeight.Black)
                Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in missed) Surface(shape = RoundedCornerShape(14.dp), color = Look.CreamDeep, contentColor = Look.Ink) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(26.dp)) { drawAtlasEmblem(m.topic, center, size.minDimension) }
                            Column(Modifier.weight(1f)) {
                                Text(m.text, fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft, fontWeight = FontWeight.SemiBold)
                                Text(m.choices[m.answer], fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, color = Look.Leaf)
                            }
                        }
                    }
                }
            } else Text("Not a single one missed!", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Look.Leaf)
            LookButton(if (won) "Finish the round" else "Finish", Modifier.fillMaxWidth().padding(top = 4.dp), height = 50.dp, onClick = next)
        }
    }
}

// ==================== THE GLOBE ====================

@Composable
private fun AtlasGlobeView(modifier: Modifier, q: AtlasQuestion, s: AtlasState, lift: Float) {
    val turn = remember { Animatable(-20f) }; val tilt = remember { Animatable(18f) }; val pin = remember { Animatable(0f) }
    val answered = s.picked >= 0
    LaunchedEffect(q.id, answered) {
        val spot = q.spot
        if (answered && spot != null) {
            val target = turn.value + (((spot.second - turn.value) % 360f + 540f) % 360f - 180f)
            launch { tilt.animateTo(spot.first.coerceIn(-30f, 40f), tween(900)) }
            turn.animateTo(target, tween(1100)); pin.snapTo(0f); pin.animateTo(1f, spring(dampingRatio = .45f, stiffness = 260f))
        } else {
            pin.snapTo(0f); launch { tilt.animateTo(18f, tween(800)) }
            while (true) turn.animateTo(turn.value + 30f, tween(6000, easing = LinearEasing))
        }
    }
    val bob = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart))
    Canvas(modifier.semantics { contentDescription = if (answered && q.spot != null) "The globe shows where it is" else "A turning globe" }) {
        val r = minOf(size.height * .40f, size.width * .30f); val c = Offset(size.width / 2, size.height * .46f)
        drawAtlasGlobe(c, r, turn.value, tilt.value, if (answered) q.spot else null, pin.value)
        // The balloon rises with every right answer in a row.
        val bx = c.x + r * 1.55f; val top = c.y - r * .9f; val bottom = c.y + r * .55f
        drawAtlasBalloon(Offset(minOf(bx, size.width - r * .35f), bottom + (top - bottom) * lift + sin(bob.value * 2 * PI.toFloat()) * r * .04f), r * .3f, 0)
    }
}

private val AtlasLands: List<List<Pair<Float, Float>>> by lazy {
    fun p(vararg v: Int) = v.toList().chunked(2).map { (lo, la) -> la.toFloat() to lo.toFloat() }
    listOf(
        p(-168, 66, -140, 70, -120, 72, -95, 72, -80, 65, -62, 58, -55, 50, -66, 44, -76, 35, -81, 25, -82, 30, -90, 29, -97, 26, -97, 20, -90, 16, -83, 10, -78, 8, -86, 13, -95, 16, -105, 20, -112, 30, -117, 33, -124, 40, -124, 48, -135, 58, -152, 58, -165, 60),
        p(-78, 8, -72, 12, -62, 10, -50, 0, -35, -6, -39, -14, -41, -22, -48, -26, -58, -35, -65, -42, -68, -52, -72, -50, -74, -40, -71, -30, -71, -18, -76, -14, -81, -5, -80, 1),
        p(-10, 36, -9, 43, -2, 44, -5, 48, 2, 51, 8, 54, 8, 57, 5, 61, 14, 67, 25, 71, 40, 68, 60, 70, 80, 73, 105, 78, 130, 72, 160, 70, 180, 68, 170, 60, 160, 58, 143, 59, 135, 54, 140, 47, 130, 42, 127, 35, 122, 31, 120, 23, 110, 20, 108, 12, 105, 9, 100, 13, 98, 8, 103, 1, 98, 16, 92, 22, 88, 22, 80, 15, 77, 8, 72, 20, 66, 25, 57, 25, 56, 27, 50, 30, 48, 29, 56, 24, 59, 22, 52, 16, 45, 13, 43, 15, 35, 28, 34, 31, 36, 36, 28, 36, 27, 40, 23, 38, 22, 40, 19, 42, 16, 38, 15, 40, 12, 44, 8, 44, 3, 43, -1, 37, -6, 36),
        p(-17, 21, -10, 30, -6, 36, 10, 37, 20, 31, 32, 31, 35, 28, 43, 12, 51, 12, 45, 2, 40, -10, 40, -15, 35, -25, 32, -29, 20, -35, 18, -30, 12, -17, 13, -5, 9, 4, -8, 5, -17, 14),
        p(113, -22, 114, -34, 122, -34, 131, -31, 138, -35, 146, -39, 150, -37, 153, -28, 145, -15, 142, -11, 136, -12, 130, -12, 123, -16),
        p(-55, 60, -45, 60, -20, 70, -20, 82, -40, 83, -60, 80, -70, 76, -55, 68),
        p(-6, 50, 2, 51, 0, 53, -2, 56, -5, 58, -6, 56, -3, 54, -5, 52),
        p(130, 31, 135, 34, 140, 36, 142, 40, 141, 45, 139, 40, 136, 36, 131, 34),
        p(172, -35, 178, -38, 174, -41, 167, -46, 171, -44),
        p(44, -25, 47, -25, 50, -15, 49, -12, 44, -17),
        p(95, 5, 106, -6, 115, -8, 120, -9, 110, -2, 100, 2),
        p(110, 1, 117, 7, 119, 5, 117, -1, 111, -3),
    )
}

/** Where a place on the Earth sits on the drawn globe: x, y on a unit circle, and whether it faces us. */
private fun atlasProject(lat: Float, lon: Float, lon0: Float, lat0: Float): Triple<Float, Float, Boolean> {
    val d = PI.toFloat() / 180f; val l = (lon - lon0) * d; val f = lat * d; val f0 = lat0 * d
    val x = cos(f) * sin(l); val y = cos(f0) * sin(f) - sin(f0) * cos(f) * cos(l); val z = sin(f0) * sin(f) + cos(f0) * cos(f) * cos(l)
    if (z >= 0f) return Triple(x, y, true)
    val n = sqrt(x * x + y * y).coerceAtLeast(1e-4f); return Triple(x / n, y / n, false)
}

private fun DrawScope.drawAtlasGlobe(c: Offset, r: Float, lon0: Float, lat0: Float, pin: Pair<Float, Float>?, pinK: Float) {
    val brass = Color(0xFFD4A04C); val brassDark = Color(0xFF8A5E22)
    // Stand and the half ring of the meridian.
    drawLine(brassDark, c + Offset(0f, r * 1.08f), c + Offset(0f, r * 1.32f), r * .09f, StrokeCap.Round)
    drawOval(Brush.verticalGradient(listOf(brass, brassDark), c.y + r * 1.25f, c.y + r * 1.45f), c + Offset(-r * .5f, r * 1.26f), Size(r, r * .2f))
    drawArc(Brush.linearGradient(listOf(lerp(brass, Color.White, .4f), brassDark), c - Offset(r, r), c + Offset(r, r)), 100f, 200f, false, c - Offset(r * 1.1f, r * 1.1f), Size(r * 2.2f, r * 2.2f), style = Stroke(r * .07f, cap = StrokeCap.Round))
    drawCircle(Color.Black.copy(alpha = .25f), r * 1.01f, c + Offset(r * .04f, r * .06f))
    val sea = if (Look.dark) listOf(Color(0xFF3B7FB8), Color(0xFF1C4C80), Color(0xFF0F2C52)) else listOf(Color(0xFF8ED3F0), Color(0xFF3C9FD6), Color(0xFF1E6FA8))
    drawCircle(SafeBrush.radialGradient(sea, c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
    val globe = Path().apply { addOval(Rect(c, r)) }
    clipPath(globe) {
        // Lines of latitude and longitude.
        val grid = Color.White.copy(alpha = .16f)
        for (la in listOf(-60, -30, 0, 30, 60)) { val pts = (0..36).map { atlasProject(la.toFloat(), it * 10f, lon0, lat0) }; for (i in 1 until pts.size) if (pts[i].third && pts[i - 1].third) drawLine(grid, c + Offset(pts[i - 1].first, -pts[i - 1].second) * r, c + Offset(pts[i].first, -pts[i].second) * r, r * .012f) }
        for (lo in 0 until 360 step 30) { val pts = (-9..9).map { atlasProject(it * 10f, lo.toFloat(), lon0, lat0) }; for (i in 1 until pts.size) if (pts[i].third && pts[i - 1].third) drawLine(grid, c + Offset(pts[i - 1].first, -pts[i - 1].second) * r, c + Offset(pts[i].first, -pts[i].second) * r, r * .012f) }
        val land = if (Look.dark) Color(0xFF6FA85A) else Color(0xFF8CC56E); val shore = if (Look.dark) Color(0xFF3F6B33) else Color(0xFF5E9A48)
        for (poly in AtlasLands) {
            val pts = poly.map { (la, lo) -> atlasProject(la, lo, lon0, lat0) }
            if (pts.none { it.third }) continue
            val path = Path(); pts.forEachIndexed { i, (x, y) -> val p = c + Offset(x, -y) * r; if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }; path.close()
            drawPath(path, land); drawPath(path, shore, style = Stroke(r * .018f))
        }
        // Light from the upper left and shade at the far side.
        drawCircle(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .35f)), c - Offset(r * .3f, r * .35f), r * 1.5f), r, c)
        drawCircle(Color.White.copy(alpha = .22f), r * .28f, c - Offset(r * .42f, r * .45f))
    }
    drawCircle(Color.White.copy(alpha = .25f), r, c, style = Stroke(r * .02f))
    if (pin != null && pinK > 0f) {
        val (x, y, front) = atlasProject(pin.first, pin.second, lon0, lat0)
        if (front) {
            val p = c + Offset(x, -y) * r; val h = r * .34f * pinK
            drawCircle(Color(0xFFFFE08A).copy(alpha = .45f * pinK), r * .12f * (2f - pinK), p)
            drawLine(Color(0xFF5A3A1E), p, p - Offset(0f, h), r * .03f, StrokeCap.Round)
            drawCircle(Color(0xFFE5484D), r * .075f, p - Offset(0f, h)); drawCircle(Color.White.copy(alpha = .6f), r * .025f, p - Offset(r * .02f, h + r * .02f))
        }
    }
}

/** A hot-air balloon: striped envelope, ropes and a wicker basket. */
private fun DrawScope.drawAtlasBalloon(c: Offset, r: Float, style: Int) {
    val cols = listOf(listOf(Color(0xFFE76F51), Color(0xFFFFD166)), listOf(Color(0xFF2A9D8F), Color(0xFFF4F1DE)))[style % 2]
    val env = Path().apply { moveTo(c.x, c.y + r * 1.15f); cubicTo(c.x - r * 1.3f, c.y + r * .2f, c.x - r * 1.1f, c.y - r * 1.1f, c.x, c.y - r * 1.1f); cubicTo(c.x + r * 1.1f, c.y - r * 1.1f, c.x + r * 1.3f, c.y + r * .2f, c.x, c.y + r * 1.15f); close() }
    drawPath(env, cols[0])
    clipPath(env) { for (k in -2..2 step 2) drawAtlasOval(cols[1], Rect(c + Offset(k * r * .36f - r * .17f, -r * 1.2f), Size(r * .34f, r * 2.4f))) }
    drawPath(env, Brush.horizontalGradient(listOf(Color.White.copy(alpha = .25f), Color.Transparent, Color.Black.copy(alpha = .22f)), c.x - r, c.x + r))
    val bt = c + Offset(0f, r * 1.55f)
    for (sx in listOf(-1f, 1f)) drawLine(Color(0xFF6B4A2B), c + Offset(sx * r * .3f, r * 1.05f), bt + Offset(sx * r * .22f, 0f), r * .05f)
    drawRoundRect(Color(0xFFB07A3E), bt - Offset(r * .25f, 0f), Size(r * .5f, r * .36f), CornerRadius(r * .06f))
    drawLine(Color(0xFF7A5228), bt + Offset(-r * .25f, r * .12f), bt + Offset(r * .25f, r * .12f), r * .03f)
}

private fun DrawScope.drawAtlasPennant(top: Offset, w: Float, kind: Int, k: Float) {
    if (k <= 0f) return
    val col = when (kind) { 1 -> Color(0xFF3BB273); 2 -> Color(0xFFE5484D); else -> Color(0xFFBFB2A3) }
    val p = Path().apply { moveTo(top.x - w / 2, top.y); lineTo(top.x + w / 2, top.y); lineTo(top.x, top.y + w * 1.1f * k); close() }
    drawPath(p, col)
    if (kind == 1) drawBrainTick(Offset(top.x, top.y + w * .38f), w * .16f, Color.White) else if (kind == 2) drawBrainCross(Offset(top.x, top.y + w * .38f), w * .13f, Color.White)
}

/** The table: a sea-blue map cloth with a brass rim, a compass rose and the round's pennants on a string. */
private fun DrawScope.drawAtlasTable(s: AtlasState, endless: Boolean) {
    val r = CornerRadius(26.dp.toPx()); val rim = AtlasTone.rim
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, 6.dp.toPx()), size, r)
    drawRoundRect(Brush.linearGradient(listOf(lerp(rim, Color.White, .35f), rim, lerp(rim, Color.Black, .35f)), Offset.Zero, Offset(size.width, size.height)), size = size, cornerRadius = r)
    val e = 5.dp.toPx(); val inner = Size(size.width - e * 2, size.height - e * 2)
    drawRoundRect(Brush.verticalGradient(listOf(AtlasTone.table, AtlasTone.tableLow)), Offset(e, e), inner, CornerRadius(r.x - e))
    // Faint map lines and a compass rose in the corner.
    val line = Color.White.copy(alpha = .07f); val g = 36.dp.toPx(); var x = e + g
    while (x < size.width - e) { drawLine(line, Offset(x, e), Offset(x, size.height - e), 1.dp.toPx()); x += g }
    var y = e + g; while (y < size.height - e) { drawLine(line, Offset(e, y), Offset(size.width - e, y), 1.dp.toPx()); y += g }
    val cr = Offset(size.width - 40.dp.toPx(), size.height - 40.dp.toPx()); val rr = 24.dp.toPx()
    for (k in 0 until 8) rotate(k * 45f, cr) { val l = if (k % 2 == 0) rr else rr * .6f; val pth = Path().apply { moveTo(cr.x, cr.y - l); lineTo(cr.x + rr * .14f, cr.y); lineTo(cr.x - rr * .14f, cr.y); close() }; drawPath(pth, Color.White.copy(alpha = if (k == 0) .22f else .1f)) }
    drawCircle(Color.White.copy(alpha = .1f), rr * .8f, cr, style = Stroke(1.dp.toPx()))
    if (!endless && !s.reviewing) {
        val n = s.items.size; val w = minOf((size.width - 60.dp.toPx()) / n, 26.dp.toPx()); val top = e + 8.dp.toPx()
        drawLine(Color.White.copy(alpha = .35f), Offset(size.width / 2 - n * w / 2 - 6f, top), Offset(size.width / 2 + n * w / 2 + 6f, top), 1.5.dp.toPx())
        for (i in 0 until n) drawAtlasPennant(Offset(size.width / 2 + (i - (n - 1) / 2f) * w, top), w * .7f, s.marks.getOrNull(i)?.let { if (it == 1) 1 else 2 } ?: 0, 1f)
    }
    drawRoundRect(Color.White.copy(alpha = .10f), Offset(e, e), inner, CornerRadius(r.x - e), style = Stroke(1.5.dp.toPx()))
}

/** A small drawn sign for each topic: a compass for geography, a leaf for nature, an atom for science, a column for history. */
internal fun DrawScope.drawAtlasEmblem(topic: Int, c: Offset, s: Float) {
    val cols = listOf(Color(0xFF2A9D8F), Color(0xFF5E9E4A), Color(0xFF7457C8), Color(0xFFD08A2E))
    drawCircle(cols[topic], s * .5f, c); drawCircle(Color.White.copy(alpha = .25f), s * .5f, c, style = Stroke(s * .05f))
    val w = Color.White; val q = s * .3f
    when (topic) {
        0 -> { val n = Path().apply { moveTo(c.x, c.y - q); lineTo(c.x + q * .3f, c.y); lineTo(c.x - q * .3f, c.y); close() }; drawPath(n, Color(0xFFFFD6CC)); val so = Path().apply { moveTo(c.x, c.y + q); lineTo(c.x + q * .3f, c.y); lineTo(c.x - q * .3f, c.y); close() }; drawPath(so, w); drawCircle(cols[0], q * .12f, c) }
        1 -> { val l = Path().apply { moveTo(c.x - q * .8f, c.y + q * .8f); cubicTo(c.x - q, c.y - q * .6f, c.x + q * .2f, c.y - q * 1.1f, c.x + q * .9f, c.y - q * .9f); cubicTo(c.x + q * .9f, c.y + q * .3f, c.x - q * .1f, c.y + q * .9f, c.x - q * .8f, c.y + q * .8f); close() }; drawPath(l, w); drawLine(cols[1], c + Offset(-q * .6f, q * .6f), c + Offset(q * .6f, -q * .6f), s * .04f, StrokeCap.Round) }
        2 -> { for (a in listOf(0f, 60f, 120f)) rotate(a, c) { drawAtlasOval(w, Rect(c - Offset(q, q * .38f), Size(q * 2, q * .76f)), Stroke(s * .045f)) }; drawCircle(Color(0xFFFFD166), q * .22f, c) }
        else -> { drawRect(w, c + Offset(-q * .9f, -q * .9f), Size(q * 1.8f, q * .3f)); drawRect(w, c + Offset(-q * .9f, q * .65f), Size(q * 1.8f, q * .3f)); for (k in -1..1) drawRect(w, c + Offset(k * q * .6f - q * .13f, -q * .6f), Size(q * .26f, q * 1.25f)) }
    }
}

private fun DrawScope.drawAtlasOval(color: Color, r: Rect, style: Stroke? = null) = if (style == null) drawOval(color, r.topLeft, r.size) else drawOval(color, r.topLeft, r.size, style = style)

// ==================== COVER AND GUIDE ====================

internal val AtlasCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val r = minOf(size.width, size.height) * .3f; val c = Offset(size.width * .44f, size.height * .45f)
    drawAtlasGlobe(c, r, 10f, 25f, 48.9f to 2.4f, 1f)
    drawAtlasBalloon(Offset(size.width * .8f, size.height * .3f), r * .34f, 0)
    drawAtlasBalloon(Offset(size.width * .14f, size.height * .2f), r * .2f, 1)
}

private fun DrawScope.atlasGuideCard(at: Offset, w: Float, h: Float, picked: Int, cut: Boolean) {
    val looks = listOf(Color(0xFFD2F1EE), Color(0xFFFFEDC7), Color(0xFFFFDCD3), Color(0xFFDDF0D3)); val badges = listOf(Color(0xFF2A9D8F), Color(0xFFD99A1E), Color(0xFFE76F51), Color(0xFF5E9E4A))
    drawRoundRect(Color(0xFFFFF6E2), at, Size(w, h * .28f), CornerRadius(h * .05f))
    drawAtlasEmblem(0, at + Offset(h * .14f, h * .14f), h * .16f)
    for (k in 0 until 2) drawRoundRect(Color(0xFF3B2A1E).copy(alpha = .7f), at + Offset(h * .28f, h * (.08f + k * .1f)), Size(w * (if (k == 1) .4f else .62f), h * .05f), CornerRadius(h * .025f))
    for (i in 0 until 4) {
        val o = at + Offset((i % 2) * w * .52f, h * (.36f + (i / 2) * .32f)); val sz = Size(w * .48f, h * .26f)
        val gone = cut && (i == 1 || i == 2); val face = when { picked == i -> Color(0xFF3BB273); gone -> Color(0xFFE2D9D2); else -> looks[i] }
        drawRoundRect(lerp(face, Color.Black, .25f), o, sz, CornerRadius(sz.height * .3f)); drawRoundRect(face, o, Size(sz.width, sz.height * .88f), CornerRadius(sz.height * .3f))
        drawCircle(if (picked == i) Color.White else if (gone) Color(0xFFC9BFB6) else badges[i], sz.height * .24f, o + Offset(sz.height * .42f, sz.height * .44f))
        if (picked == i) drawBrainTick(o + Offset(sz.height * .42f, sz.height * .44f), sz.height * .13f, Color(0xFF3BB273))
        drawRoundRect((if (picked == i) Color.White else Color(0xFF3B2A1E)).copy(alpha = if (gone) .2f else .6f), o + Offset(sz.height * .8f, sz.height * .36f), Size(sz.width * .45f, sz.height * .14f), CornerRadius(sz.height * .07f))
    }
}

internal val AtlasGuide = listOf(
    GuidePage("Ten questions a round", "Places, nature, science and history. Six right answers move you to the next level.", 4f) { t, _ ->
        val r = size.minDimension * .22f; drawAtlasGlobe(Offset(size.width / 2, size.height * .42f), r, t * 40f, 20f, null, 0f)
        val n = 10; val w = size.width * .07f
        for (i in 0 until n) drawAtlasPennant(Offset(size.width / 2 + (i - 4.5f) * w, size.height * .06f), w * .7f, if (t > .3f + i * .3f) (if (i == 3 || i == 7) 2 else 1) else 0, 1f)
    },
    GuidePage("Tap an answer", "Any answer goes. Then a short fact, and the globe turns to show the place.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val answered = t > 1.6f
        val k = smooth(t, 1.6f, 2.6f)
        drawAtlasGlobe(Offset(size.width / 2, size.height * .24f), r, -20f + k * 22.4f, 18f + k * 30f, if (answered) 48.9f to 2.4f else null, smooth(t, 2.4f, 2.9f))
        val w = size.width * .8f; val h = size.height * .52f; val o = Offset((size.width - w) / 2, size.height * .45f)
        atlasGuideCard(o, w, h, if (answered) 0 else -1, false)
        drawFinger(o + Offset(w * .3f, h * .52f), size.width * .12f, smooth(t, .4f, .9f) * (1f - smooth(t, 2.6f, 3f)), t in 1.3f..1.8f)
    },
    GuidePage("Fifty-fifty", "Stuck? Fifty-fifty takes two wrong answers away. That question then earns half points.", 3.6f) { t, _ ->
        val w = size.width * .8f; val h = size.height * .7f; atlasGuideCard(Offset((size.width - w) / 2, size.height * .15f), w, h, -1, t > 1.2f)
    },
    GuidePage("Endless runs", "In Endless the questions never stop. Each right answer in a row lifts your balloon.", 3.6f) { t, _ ->
        val r = size.minDimension * .2f; drawAtlasGlobe(Offset(size.width * .4f, size.height * .5f), r, t * 30f, 18f, null, 0f)
        drawAtlasBalloon(Offset(size.width * .78f, size.height * (.75f - smooth(t, .3f, 2.6f) * .45f)), r * .32f, 0)
    },
)
