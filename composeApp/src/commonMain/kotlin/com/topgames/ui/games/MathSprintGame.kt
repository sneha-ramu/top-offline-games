package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.MathSprint
import com.topgames.core.games.SprintPuzzle
import com.topgames.core.games.SprintState
import com.topgames.core.games.SprintSum
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.random.Random

// Math Sprint: answer sums against the clock on a running track. Every right answer moves your runner on; stay ahead
// of the pace runner and you finish in time. Practice has no clock, Make 24 rounds join four numbers into 24, and two
// players can race head to head on one phone.

/** Which way to play, kept between levels: 0 race, 1 practice, 2 two players. */
@Serializable
data class SprintKeep(val mode: Int = 0, val duelWins: List<Int> = listOf(0, 0))

private val SprintOps = listOf("+", "−", "×", "÷")
private val SprintTrack = Color(0xFFD9573F)
private val SprintInfield = Color(0xFF5DB35A)

@Composable
internal fun MathSprintGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    val session = state.gameSessionKey
    val kept = rememberKeepsake(store, game.id, session)
    var keep by remember(session) { mutableStateOf(kept.read()?.let { decodeSavedGame(it, SprintKeep.serializer()) } ?: SprintKeep()) }
    fun put(k: SprintKeep) { keep = k; kept.put(GameSaveJson.encodeToString(SprintKeep.serializer(), k)) }
    val mode = if (endless) 0 else keep.mode
    key(endless, mode) {
        if (mode == 2) SprintDuel(game, state, store, keep, { put(it) })
        else SprintSolo(game, state, store, endless, mode == 1) { m -> store.playTap(); put(keep.copy(mode = m)) }
    }
}

// ==================== ONE PLAYER ====================

@Composable
private fun SprintSolo(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean, practice: Boolean, onMode: (Int) -> Unit) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SprintState>(store, game.id, session) { it.isUsable && it.endless == endless && it.practice == practice && (endless || it.level == level) && !MathSprint.done(it) && !MathSprint.lost(it) }
    var now by remember(session) { mutableStateOf(saved ?: MathSprint.new(level, Random.nextInt(1, 1_000_000), endless, practice)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var started by remember(session) { mutableStateOf(saved != null) }; var countdown by remember(session) { mutableFloatStateOf(if (saved != null) 0f else 3.4f) }
    var t by remember(session) { mutableFloatStateOf(0f) }; var askedAt by remember(session) { mutableFloatStateOf(0f) }
    var marks by remember(session) { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }; var shakes by remember(session) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var hidden by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var pickCard by remember(session) { mutableIntStateOf(-1) }; var pickOp by remember(session) { mutableIntStateOf(-1) }; var tip by remember(session) { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    val run = remember(session) { Animatable(now.right.toFloat()) }; var lock by remember(session) { mutableStateOf(false) }
    LaunchedEffect(now.right) { run.animateTo(now.right.toFloat(), spring(dampingRatio = .7f, stiffness = 120f)) }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }

    fun settle(s: SprintState) {
        if (finished) return
        if (MathSprint.done(s)) { finished = true; store.playClip("crowd_cheer.wav", 0, .55f); store.playClip("calm_win.wav", 0, .7f)
            scope.launch { delay(1200); store.recordVaultWin(game, s.score, if (practice) "Practice done!" else "Finished in time!", MathSprint.stars(s)) } }
        else if (MathSprint.lost(s)) { finished = true; store.playClip("clash_end.wav", 0, .6f)
            scope.launch { delay(900); if (endless) { store.updateVaultBestScore(game, s.score); store.recordVaultLoss(game, "${s.right} right, ${s.score} points", "Each right answer adds three seconds. Keep the streak going!") }
                else store.recordVaultLoss(game, "Time's up", "${s.right} of ${MathSprint.goal(s.level)} right. Try Practice for a calm run first.") } }
    }
    // The clock: runs only once the countdown is over, never in practice.
    LaunchedEffect(session) { var last = 0L; while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.1f); last = n; t += dt
        if (countdown > 0f) { val before = ceil(countdown); countdown -= dt; if (ceil(countdown) != before && countdown > 0f) store.playClip("clash_tick.wav", 0, .5f); if (countdown <= 0f) { started = true; askedAt = t; store.playClip("clash_go.wav", 0, .6f) } }
        else if (!finished && !practice) { now = now.copy(time = now.time + dt); if (MathSprint.lost(now)) settle(now)
            val left = MathSprint.left(now); if (left < 10f && ceil(left) != ceil(left + dt)) store.playClip("clash_tick.wav", 3, .35f) } } }

    fun answer(i: Int, q: SprintSum) {
        if (finished || lock || !started) return
        val pick = q.choices[i]
        if (pick == q.answer) {
            marks = mapOf(i to true); lock = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val streak = now.streak + 1; val mult = MathSprint.multiplier(streak)
            store.playClip("mathtug_right.wav", (streak - 1).coerceAtMost(9), .6f)
            if (mult > MathSprint.multiplier(now.streak)) shout("Streak ×$mult!")
            scope.launch { delay(260); now = MathSprint.answer(now, pick, t - askedAt); askedAt = t; marks = emptyMap(); hidden = emptySet(); lock = false; settle(now) }
        } else {
            marks = marks + (i to false); shakes = shakes + (i to (shakes[i] ?: 0) + 1); store.playClip("mathtug_wrong.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            now = MathSprint.answer(now, pick, 0f); if (now.streak == 0 && !practice) shout(if (endless) "−3 seconds" else "−2 seconds"); settle(now)
        }
    }
    fun cardTap(i: Int) {
        val p = now.puzzle ?: return; if (finished || !started || p.cards[i] == null) return
        tip = null
        when {
            pickCard < 0 || pickOp < 0 -> { pickCard = if (pickCard == i) -1 else i; store.playClip("tot_pick.wav", 3, .4f) }
            i == pickCard -> { pickCard = -1; pickOp = -1 }
            else -> { val n = MathSprint.join(p, pickCard, pickOp, i)
                if (n == null) { store.playClip("tot_unflip.wav", 0, .5f); shout("Can't share by 0"); pickOp = -1; return }
                store.playClip("mathtug_chalk.wav", 0, .6f); pickCard = -1; pickOp = -1
                if (MathSprint.solved(n)) { now = now.copy(puzzle = n); store.playClip("tot_tada.wav", 0, .7f); shout("24!"); scope.launch { delay(700); now = MathSprint.solvedPuzzle(now); settle(now) } }
                else { now = now.copy(puzzle = n); if (MathSprint.stuck(n)) { store.playClip("mathtug_wrong.wav", 0, .4f); shout("Not 24. Undo and try again") } } }
        }
    }
    fun restart() { store.playTap(); now = MathSprint.new(level, Random.nextInt(1, 1_000_000), endless, practice); started = false; countdown = 3.4f; marks = emptyMap(); hidden = emptySet(); pickCard = -1; pickOp = -1; tip = null; finished = false }

    val kindName = if (endless) "Time attack" else MathSprint.Names[MathSprint.kind(level) % MathSprint.Names.size]
    GameTable(
        ratio = { wide -> if (wide) 1.0f else .74f },
        top = { m, _ ->
            val left = MathSprint.left(now); val goal = MathSprint.goal(level)
            if (endless) GoalCard(m, "Endless  ·  Time attack", "${now.right} right  ·  ${grouped(now.score)}", null, "${ceil(left).toInt()}", "seconds", low = left < 8f)
            else GoalCard(m, "Level $level  ·  $kindName", "${now.right} of $goal ${if (now.puzzle != null || MathSprint.kind(level) == MathSprint.MAKE24) "made" else "right"}", now.right / goal.toFloat(), if (practice) "Calm" else "${ceil(left).toInt()}", if (practice) "no clock" else "seconds", low = !practice && left < 10f)
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = started && !finished) {
                    store.playClip("riddle_hint.wav", 0, .5f); now = now.copy(hints = now.hints + 1)
                    val q = now.sum; val p = now.puzzle
                    if (q != null) hidden = q.choices.indices.filter { q.choices[it] != q.answer }.shuffled().take(2).toSet()
                    else if (p != null) { tip = MathSprint.hint(p); if (tip == null) shout("Undo a step first") }
                } },
                { if (now.puzzle != null) ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = (now.puzzle?.history?.isNotEmpty() == true) && !finished) { store.playClip("tot_unflip.wav", 0, .5f); now = now.copy(puzzle = MathSprint.undo(now.puzzle!!)); pickCard = -1; pickOp = -1 }
                  else ToolTile(it, Icons.Rounded.Refresh, "Restart") { restart() } },
                { EndlessTool(it, store, game.id, endless) })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!endless) B5ModePills(listOf("Race", "Practice", "2 players"), if (practice) 1 else 0) { i -> if (i != (if (practice) 1 else 0)) onMode(i) }
                val goal = if (endless) (now.right + 6).coerceAtLeast(12) else MathSprint.goal(level)
                Canvas(Modifier.fillMaxWidth().weight(1.05f).semantics { contentDescription = "Your runner has ${now.right} of $goal. ${if (practice) "No clock." else "${ceil(MathSprint.left(now)).toInt()} seconds left."}" }) {
                    drawSprintTrack(run.value / goal, if (practice || !started) -1f else (now.time / now.limit).coerceIn(0f, 1f), t, Look.dark, now.streak, listOf(0))
                }
                val q = now.sum; val p = now.puzzle
                if (q != null) {
                    SprintQuestion(q.text, now.streak, Modifier.fillMaxWidth().weight(.8f))
                    Column(Modifier.fillMaxWidth().weight(1.25f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (row in 0..1) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (col in 0..1) { val i = row * 2 + col
                                SprintTile(Modifier.weight(1f).fillMaxHeight(), "${q.choices[i]}", marks[i], i in hidden, shakes[i] ?: 0, enabled = started && !finished) { answer(i, q) } }
                        }
                    }
                } else if (p != null) SprintMake24(p, pickCard, pickOp, tip, Modifier.fillMaxWidth().weight(2.05f), onCard = { cardTap(it) }, onOp = { o -> if (pickCard >= 0) { pickOp = if (pickOp == o) -1 else o; store.playClip("tot_pick.wav", 6, .35f) } else shout("Tap a number first") })
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            if (countdown > 0f) SprintCountdown(countdown, if (endless) "Answer fast: each right answer adds 3 seconds" else if (practice) "Practice: no clock, take your time" else if (now.puzzle != null) "Join the four numbers to make 24" else "Get ${MathSprint.goal(level)} right before the clock runs out", Modifier.align(Alignment.Center))
        }
    }
}

// ==================== PIECES ====================

@Composable
private fun SprintQuestion(text: String, streak: Int, modifier: Modifier) {
    val pop = remember { Animatable(1f) }; LaunchedEffect(text) { pop.snapTo(.7f); pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 500f)) }
    val ink = rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = "What is ${text.replace("×", "times").replace("÷", "shared by").replace("−", "take away")}?" }) {
        val r = CornerRadius(22.dp.toPx())
        drawRoundRect(Color.Black.copy(alpha = .2f), Offset(0f, 5.dp.toPx()), size, r)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2E3A5C), Color(0xFF1E2640))), Offset.Zero, size, r)
        drawRoundRect(Color.White.copy(alpha = .15f), Offset(4.dp.toPx(), 4.dp.toPx()), Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()), CornerRadius(18.dp.toPx()), style = Stroke(2.dp.toPx()))
        for (k in 0 until 9) drawCircle(Color(0xFFFFE08A).copy(alpha = .5f), 2.dp.toPx(), Offset(size.width * (.08f + k * .105f), 9.dp.toPx()))
        val px = (size.height * .36f).coerceAtMost(54.dp.toPx())
        withTransform({ scale(pop.value, pop.value, center) }) { readableText(ink, "$text = ?", center, px, Color.White, FontWeight.Black) }
        if (streak >= 3) { val m = MathSprint.multiplier(streak); val c = Offset(size.width - 34.dp.toPx(), size.height * .5f); drawCircle(Color(0xFFFF8A2A), 22.dp.toPx(), c); drawCircle(Color(0xFFFFD84A), 22.dp.toPx(), c, style = Stroke(3.dp.toPx())); readableText(ink, "×$m", c, 17.dp.toPx(), Color.White, FontWeight.Black) }
    }
}

@Composable
private fun SprintTile(modifier: Modifier, text: String, right: Boolean?, hidden: Boolean, shake: Int, enabled: Boolean, onClick: () -> Unit) {
    val wobble = remember { Animatable(0f) }; LaunchedEffect(shake) { if (shake > 0) { wobble.snapTo(1f); wobble.animateTo(0f, tween(400)) } }
    val touch = remember { MutableInteractionSource() }; val down by touch.collectIsPressedAsState()
    val sink by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = .6f, stiffness = 900f)); val gone by animateFloatAsState(if (hidden || right == false) 1f else 0f, tween(240))
    val face = when (right) { true -> Color(0xFF3BB273); false -> Color(0xFFE2D9D2); else -> if (Look.dark) Color(0xFF5A4A8A) else Color(0xFFFFF4E2) }
    val inkCol = if (right == true) Color.White else if (Look.dark && right == null) Color.White else Look.Ink
    Box(modifier.graphicsLayer { translationX = sin(wobble.value * 26f) * wobble.value * 9.dp.toPx(); alpha = 1f - gone * .6f }
        .semantics { contentDescription = "Answer $text" }
        .clickable(touch, null, enabled = enabled && !hidden && right != false) { onClick() }
        .drawBehind {
            val r = CornerRadius(20.dp.toPx()); val foot = 6.dp.toPx() * (1f - sink * .7f)
            drawRoundRect(Color.Black.copy(alpha = .18f), Offset(0f, 6.dp.toPx()), size, r)
            drawRoundRect(lerp(face, Color.Black, .28f), Offset(0f, sink * 4.dp.toPx()), Size(size.width, size.height - sink * 4.dp.toPx()), r)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .25f), face)), Offset(0f, sink * 4.dp.toPx()), Size(size.width, size.height - foot - sink * 4.dp.toPx()), r)
            drawRoundRect(Color.White.copy(alpha = .35f), Offset(size.width * .08f, 5.dp.toPx() + sink * 4.dp.toPx()), Size(size.width * .4f, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
            if (right == true) drawBrainTick(Offset(size.width - 22.dp.toPx(), 22.dp.toPx()), 7.dp.toPx(), Color.White)
        }, contentAlignment = Alignment.Center) {
        Text(text, color = inkCol, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun SprintMake24(p: SprintPuzzle, pickCard: Int, pickOp: Int, tip: Triple<Int, Int, Int>?, modifier: Modifier, onCard: (Int) -> Unit, onOp: (Int) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Make 24 from  ${p.start.joinToString("  ")}", color = Look.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background24())
        Row(Modifier.fillMaxWidth().weight(1.2f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until 4) { val c = p.cards[i]
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (c != null) SprintTile(Modifier.fillMaxSize().then(if (i == pickCard || tip?.first == i || tip?.third == i) Modifier.drawBehind { drawRoundRect(if (i == pickCard) Color(0xFFFFC93C) else Color(0xFF3FB8F0), Offset(-4.dp.toPx(), -4.dp.toPx()), Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()), CornerRadius(24.dp.toPx()), style = Stroke(4.dp.toPx())) } else Modifier),
                        c.toString(), if (MathSprint.solved(p)) true else null, false, 0, true) { onCard(i) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (o in 0..3) Surface(onClick = { onOp(o) }, modifier = Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = listOf("add", "take away", "times", "share")[o] }, shape = RoundedCornerShape(18.dp),
                color = if (o == pickOp) Look.Plum else if (tip?.second == o) Color(0xFF3FB8F0) else Look.Cream, shadowElevation = if (o == pickOp) 1.dp else 5.dp) {
                Box(contentAlignment = Alignment.Center) { Text(SprintOps[o], fontSize = 32.sp, fontWeight = FontWeight.Black, color = if (o == pickOp || tip?.second == o) Color.White else Look.Ink) }
            }
        }
        Text(if (pickCard < 0) "Tap a number" else if (pickOp < 0) "Now a sign" else "Now another number", color = Look.InkSoft, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background24())
    }
}

private fun Modifier.background24() = this.drawBehind { drawRoundRect(Look.Cream, Offset(-10.dp.toPx(), -3.dp.toPx()), Size(size.width + 20.dp.toPx(), size.height + 6.dp.toPx()), CornerRadius(12.dp.toPx())) }

@Composable
private fun SprintCountdown(left: Float, line: String, modifier: Modifier) {
    val n = ceil(left - .4f).toInt(); val k = (left - .4f) - (n - 1)
    Surface(modifier.padding(24.dp).widthIn(max = 340.dp), shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 14.dp) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (n >= 1) "$n" else "Go!", fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Black, color = Look.Accent, modifier = Modifier.graphicsLayer { val s = .8f + .3f * k.coerceIn(0f, 1f); scaleX = s; scaleY = s })
            Text(line, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

// ==================== THE TRACK ====================

/**
 * The stadium: the infield, the red track, the finish. [you] 0..1 how far your runner is; [pace] the pace runner
 * (-1: none). [lanes] which runners to draw: 0 you (blue), 1 the second player (red).
 */
internal fun DrawScope.drawSprintTrack(you: Float, pace: Float, t: Float, dark: Boolean, streak: Int, lanes: List<Int>, other: Float = 0f) {
    val w = size.width; val h = size.height; val r = CornerRadius(20.dp.toPx()); val night = if (dark) .35f else 0f
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8FD6F7), Color(0xFFDFF4FF)).map { it.dim(night) }, 0f, h * .35f), Offset.Zero, Size(w, h), r)
    // The stand with its crowd.
    drawRect(Color(0xFF6A5A8A).dim(night), Offset(0f, h * .1f), Size(w, h * .22f)); val rr = Random(5)
    for (k in 0 until 46) { val x = w * (k + .5f) / 46f; val y = h * (.15f + .08f * (k % 2)) - abs(sin(t * 3f + k)) * h * .02f * (if (streak >= 3) 1f else .2f); drawCircle(TotRainbow[rr.nextInt(TotRainbow.size)].dim(night), h * .028f, Offset(x, y)) }
    drawRect(SprintInfield.dim(night), Offset(0f, h * .32f), Size(w, h * .14f))
    val top = h * .46f; val bottom = h * .96f
    drawRect(SprintTrack.dim(night), Offset(0f, top), Size(w, bottom - top))
    val laneH = (bottom - top) / 2f
    for (k in 0..2) drawLine(Color.White.copy(alpha = .85f), Offset(0f, top + k * laneH), Offset(w, top + k * laneH), 2.dp.toPx())
    val start = w * .08f; val end = w * .9f
    for (k in 0..8) { drawRect(if (k % 2 == 0) Color.White else Color(0xFF2A1830), Offset(end, top + k * (bottom - top) / 9f), Size(w * .015f, (bottom - top) / 9f)) }
    for (k in 1..4) { val x = start + (end - start) * k / 5f; drawLine(Color.White.copy(alpha = .3f), Offset(x, top), Offset(x, bottom), 1.dp.toPx()) }
    val fl = Offset(end + w * .008f, top - h * .02f); drawLine(Color(0xFF3A2A1A), fl, fl - Offset(0f, h * .22f), 2.dp.toPx()); val wave = sin(t * 6f) * h * .015f
    drawPath(Path().apply { moveTo(fl.x, fl.y - h * .22f); lineTo(fl.x + w * .05f, fl.y - h * .19f + wave); lineTo(fl.x, fl.y - h * .15f); close() }, Color(0xFFFFD84A))
    // The pace runner, a soft ghost in the far lane.
    if (pace >= 0f) drawSprinter(Offset(start + (end - start) * pace, top + laneH * .92f), laneH * 1.25f, t * 9f, Color.White.copy(alpha = .55f), true)
    for (who in lanes) { val k = if (who == 0) you else other; val run = k.coerceIn(0f, 1f)
        drawSprinter(Offset(start + (end - start) * run, top + laneH * (1.92f - (if (pace >= 0f || lanes.size > 1) 0f else .5f) - if (who == 1) 1f else 0f)), laneH * 1.4f, t * (if (run < 1f) 9f else 2f), if (who == 0) Color(0xFF3F8FE8) else Color(0xFFE8475A), false) }
}

/** A runner seen from the side, mid-stride at [phase]. */
private fun DrawScope.drawSprinter(feet: Offset, h: Float, phase: Float, colour: Color, ghost: Boolean) {
    val skin = if (ghost) colour else Color(0xFFE8B48E); val a = sin(phase); val hip = feet - Offset(0f, h * .45f + abs(a) * h * .04f)
    drawOval(Color.Black.copy(alpha = .15f), Offset(feet.x - h * .2f, feet.y - h * .04f), Size(h * .4f, h * .08f))
    for (m in listOf(-1f, 1f)) { val sw = a * m; val knee = hip + Offset(sw * h * .16f, h * .22f); val foot = knee + Offset(sw * h * .02f - (if (sw < 0) h * .1f else 0f), h * .21f - (if (sw < 0) h * .06f else 0f))
        drawLine(if (ghost) colour else colour.dim(.3f), hip, knee, h * .09f, StrokeCap.Round); drawLine(if (ghost) colour else skin, knee, foot, h * .08f, StrokeCap.Round); drawLine(if (ghost) colour else Color(0xFFFFFFFF), foot, foot + Offset(h * .08f, 0f), h * .06f, StrokeCap.Round) }
    val chest = hip - Offset(-h * .04f, h * .3f)
    drawLine(colour, hip, chest, h * .17f, StrokeCap.Round)
    for (m in listOf(-1f, 1f)) { val sw = -a * m; val el = chest + Offset(sw * h * .14f, h * .1f); drawLine(if (ghost) colour else skin, chest, el, h * .06f, StrokeCap.Round); drawLine(if (ghost) colour else skin, el, el + Offset(h * .06f, -h * .06f * sw), h * .055f, StrokeCap.Round) }
    val head = chest - Offset(-h * .04f, h * .15f); drawCircle(skin, h * .1f, head); if (!ghost) { drawArc(Color(0xFF3A2418), 180f, 180f, true, head - Offset(h * .1f, h * .11f), Size(h * .2f, h * .16f)); drawCircle(Color(0xFF2A1830), h * .015f, head + Offset(h * .045f, -h * .01f)); drawRect(Color.White, Offset(chest.x - h * .05f, chest.y + h * .06f), Size(h * .1f, h * .07f)) }
}

// ==================== TWO PLAYERS ====================

private class SprintSide { var sum by mutableStateOf<SprintSum?>(null); var right by mutableIntStateOf(0); var frozen by mutableFloatStateOf(0f); var wrongAt by mutableIntStateOf(-1); var asked = 0; val run = Animatable(0f) }

@Composable
private fun SprintDuel(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, keep: SprintKeep, put: (SprintKeep) -> Unit) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    var round by remember(session) { mutableIntStateOf(0) }; var tier by remember(session) { mutableIntStateOf(0) }
    val sides = remember(session, round) { List(2) { SprintSide() } }; val seed = remember(session, round) { Random.nextInt(1, 1_000_000) }
    var winner by remember(session, round) { mutableIntStateOf(-1) }; var ready by remember(session, round) { mutableStateOf(false) }; var countdown by remember(session, round) { mutableFloatStateOf(0f) }
    var t by remember(session) { mutableFloatStateOf(0f) }
    val goal = 10; val kinds = listOf(MathSprint.ADD_SMALL, MathSprint.MIX, MathSprint.TIMES, MathSprint.ALL)
    fun ask(who: Int) { val s = sides[who]; s.asked++; s.sum = MathSprint.sum(Random(seed + s.asked * 97), kinds[tier], 0); s.wrongAt = -1 }
    LaunchedEffect(session, round) { ask(0); ask(1) }
    LaunchedEffect(session, round) { var last = 0L; while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.1f); last = n; t += dt
        for (s in sides) if (s.frozen > 0f) s.frozen -= dt
        if (countdown > 0f) { val b = ceil(countdown); countdown -= dt; if (ceil(countdown) != b && countdown > 0f) store.playClip("clash_tick.wav", 0, .5f); if (countdown <= 0f) store.playClip("clash_go.wav", 0, .6f) } } }
    fun tap(who: Int, i: Int) {
        val s = sides[who]; val q = s.sum ?: return; if (winner >= 0 || countdown > 0f || !ready || s.frozen > 0f) return
        if (q.choices[i] == q.answer) { s.right++; store.playClip("mathtug_right.wav", s.right.coerceAtMost(9), .55f); scope.launch { s.run.animateTo(s.right / goal.toFloat(), spring(dampingRatio = .7f, stiffness = 140f)) }
            if (s.right >= goal) { winner = who; store.playClip("crowd_cheer.wav", 0, .6f); put(keep.copy(duelWins = keep.duelWins.mapIndexed { k, v -> if (k == who) v + 1 else v })) } else ask(who) }
        else { s.frozen = 1.2f; s.wrongAt = i; store.playClip("mathtug_wrong.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    Box(Modifier.fillMaxSize().padding(10.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SprintHalf(sides[1], 1, goal, Modifier.weight(1f).graphicsLayer { rotationZ = 180f }, ready && countdown <= 0f && winner < 0) { tap(1, it) }
            Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = "Player 1 has ${sides[0].right}, Player 2 has ${sides[1].right}. First to $goal wins." }) { drawSprintTrack(sides[0].run.value, -1f, t, Look.dark, 0, listOf(0, 1), sides[1].run.value) }
            SprintHalf(sides[0], 0, goal, Modifier.weight(1f), ready && countdown <= 0f && winner < 0) { tap(0, it) }
        }
        Duel2pCover(!ready, 0, "Two players", "Sit face to face. Each of you answers your own sums. First to $goal right wins; a wrong answer freezes you for a moment.", "Start") { ready = true; countdown = 3.4f; store.playTap() }
        Duel2pCover(winner >= 0, maxOf(winner, 0), "${duel2pName(maxOf(winner, 0))} wins!", "${sides[0].right} to ${sides[1].right}. Rounds won: ${keep.duelWins[0]} to ${keep.duelWins[1]}.", "Play again") { round++; store.playTap() }
        if (ready && countdown > 0f) SprintCountdown(countdown, "First to $goal right", Modifier.align(Alignment.Center))
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((k, name) in listOf("Easy", "Mixed", "Times", "All").withIndex()) PickChip(tier == k, { if (winner >= 0 || !ready || countdown > 0f || sides.all { it.right == 0 }) { tier = k; store.playTap(); ask(0); ask(1) } }) { Text(name, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.align(Alignment.TopStart).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuietButton({ store.playTap(); put(keep.copy(mode = 0)) }) { Text("One player", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.Ink) }
        }
    }
}

@Composable
private fun SprintHalf(s: SprintSide, who: Int, goal: Int, modifier: Modifier, live: Boolean, onTap: (Int) -> Unit) {
    val q = s.sum
    Column(modifier.padding(top = 30.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.size(28.dp)) { drawFace(who, center, size.width * .48f) }
            Text("${duel2pName(who)}  ·  ${s.right} of $goal", color = Look.Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.background24())
            if (s.frozen > 0f) Text("Wait…", color = Color(0xFFE8475A), fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.background24())
        }
        if (q != null) {
            SprintQuestion(q.text, 0, Modifier.fillMaxWidth().weight(.8f))
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0..3) SprintTile(Modifier.weight(1f).fillMaxHeight(), "${q.choices[i]}", if (s.wrongAt == i) false else null, false, if (s.wrongAt == i) s.asked * 10 + i else 0, enabled = live && s.frozen <= 0f) { onTap(i) }
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

internal val MathSprintGuide = arcadeGuide(
    GuidePage("Tap the right answer", "A sum appears. Tap the answer you think is right. Each one moves your runner on.", 3.2f) { t, ink ->
        val w = size.width; val h = size.height
        drawRoundRect(Color(0xFF2E3A5C), Offset(w * .1f, h * .2f), Size(w * .8f, h * .22f), CornerRadius(h * .04f)); readableText(ink, "7 + 8 = ?", Offset(w * .5f, h * .31f), h * .09f, Color.White, FontWeight.Black)
        for (i in 0..3) { val c = Offset(w * (.3f + .4f * (i % 2)), h * (.58f + .17f * (i / 2))); val right = i == 1 && t > 1.2f
            drawRoundRect(if (right) Color(0xFF3BB273) else Color(0xFFFFF4E2), c - Offset(w * .17f, h * .07f), Size(w * .34f, h * .14f), CornerRadius(h * .03f)); readableText(ink, listOf("14", "15", "16", "25")[i], c, h * .06f, if (right) Color.White else Color(0xFF2A1830), FontWeight.Black) }
        drawFinger(Offset(w * .72f, h * .62f), w * .1f, 1f - soft(t, 2.6f, 3f), pressed = t in .8f..1.3f)
    },
    GuidePage("Beat the pace runner", "The white runner shows the clock. Stay ahead of it to finish in time. Streaks score double, triple, even four times.", 3.2f) { t, _ ->
        drawSprintTrack(soft(t, 0f, 3f) * .7f + .1f, soft(t, 0f, 3f) * .5f, t, false, 4, listOf(0))
    },
    GuidePage("Make 24", "Some rounds give four numbers. Tap a number, a sign, then another number, until one card says 24.", 4.4f) { t, ink ->
        val w = size.width; val h = size.height; val step = (t / 1.1f).toInt().coerceIn(0, 3)
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2E3A5C), Color(0xFF1E2640))), Offset.Zero, size)
        val cards = listOf(listOf("1", "2", "3", "4"), listOf("3", "3", "4"), listOf("6", "4"), listOf("24"))[step]
        val says = listOf("1 + 2 = 3", "3 + 3 = 6", "6 × 4 = 24", "24!")[step]
        val cw = w * .19f; val gap = w * .04f; val x0 = (w - cards.size * cw - (cards.size - 1) * gap) / 2
        for ((i, c) in cards.withIndex()) { val tl = Offset(x0 + i * (cw + gap), h * .3f); val done = step == 3; val picked = !done && i < 2
            drawRoundRect(Color.Black.copy(alpha = .25f), tl + Offset(0f, h * .02f), Size(cw, h * .3f), CornerRadius(h * .04f))
            drawRoundRect(if (done) Color(0xFF3BB273) else Color(0xFFFFF4E2), tl, Size(cw, h * .3f), CornerRadius(h * .04f))
            if (picked) drawRoundRect(Color(0xFFFFC93C), tl - Offset(4f, 4f), Size(cw + 8f, h * .3f + 8f), CornerRadius(h * .045f), style = Stroke(h * .015f))
            readableText(ink, c, tl + Offset(cw / 2, h * .15f), h * .12f, if (done) Color.White else Color(0xFF2A1830), FontWeight.Black, rim = if (done) Color(0xFF1E5A3A) else Color.White) }
        readableText(ink, says, Offset(w / 2, h * .8f), h * .09f, Color.White, FontWeight.Black)
    },
    GuidePage("Practice or two players", "Practice has no clock. Two players sit face to face and race on one phone.", 3.0f) { t, _ ->
        drawSprintTrack(soft(t, 0f, 2.6f) * .8f, -1f, t, false, 0, listOf(0, 1), soft(t, 0f, 2.6f) * .65f)
    }
)

internal val MathSprintCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val s = minOf(size.width, size.height); val c = center
    drawCircle(SprintTrack, s * .46f, c); drawCircle(SprintInfield, s * .36f, c); drawCircle(Color.White, s * .41f, c, style = Stroke(s * .01f))
    drawRoundRect(Color(0xFF2E3A5C), c - Offset(s * .3f, s * .16f), Size(s * .6f, s * .3f), CornerRadius(s * .06f))
    readableText(ink, "7×8", c - Offset(0f, s * .01f), s * .15f, Color.White, FontWeight.Black)
    drawSprinter(c + Offset(s * .26f, s * .38f), s * .3f, 1.2f, Color(0xFF3F8FE8), false)
}
