package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private class SnakesShow(val before: SnakesState, val step: SnakesStep)

@Composable
internal fun SnakesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { SnakesTable(game, state, store, mode) } }

@Composable
private fun SnakesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SnakesState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    fun fresh() = if (friends) Snakes.new(4, 4, Random.nextInt(1, 1_000_000), listOf(1, 0, 1, 0), friend = true) else if (endless) Snakes.new(3, Random.nextInt(4, 80), Random.nextInt(1, 1_000_000), listOf(1, 2, 2, 2), endless = true) else Snakes.new(level, level, Random.nextInt(1, 1_000_000), Snakes.rivals(level))
    var now by remember(session) { mutableStateOf(saved ?: fresh()) }
    var closed by remember(session) { mutableStateOf(false) }; var asking by remember(session) { mutableStateOf(friends && saved == null) }; var long by remember(session) { mutableStateOf(1) }; var again by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed && !(asking && now.turns == 0)) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val dice = rememberDice(1, session); LaunchedEffect(session) { if (now.die > 0) dice.show(listOf(now.die)) }
    var busy by remember(session) { mutableStateOf(false) }; var show by remember(session) { mutableStateOf<SnakesShow?>(null) }; var news by remember(session) { mutableStateOf<String?>(null) }; var ready by remember(session) { mutableStateOf(now.winner >= 0) }
    val run = remember(session) { Animatable(0f) }; val ride = remember(session) { Animatable(0f) }; val bite = remember(session) { Animatable(0f) }; val calm = remember(session) { Animatable(0f) }
    var blink by remember(session) { mutableStateOf(-1) }; var spaceNow by remember { mutableStateOf<SnakesSpace?>(null) }
    val board = remember(now.board) { Snakes.board(now.board) }; val seat = now.turn; val person = now.seats[seat] == 1
    val canThrow = person && now.die == 0 && !now.choosing && now.winner < 0 && !busy && !asking && !closed
    fun name(s: Int) = if (!friends && now.seats[s] == 1) "You" else RaceNames[s]

    // A new deal makes the old one's animations that are still running harmless: they may finish, but no longer change anything.
    val round = remember(session) { intArrayOf(0) }
    fun start(next: SnakesState) { round[0]++; now = next; show = null; busy = false; ready = false; asking = false; again = false; news = null }
    fun throwDie() {
        if (busy || closed || asking || now.die != 0 || now.winner >= 0 || now.choosing) return
        busy = true; news = null; val slow = person; now = Snakes.throwDie(now).second; val r = round[0]
        scope.launch { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playEffect(FoleyEffect.DICE_ROLL); dice.throwTo(listOf(now.die), if (slow) 720 else 520); if (r == round[0]) busy = false }
    }
    fun go(step: SnakesStep) {
        val sh = SnakesShow(now, step); val quickly = now.seats[step.seat] == 2; busy = true; news = null; show = sh; now = step.state; val sp = spaceNow; val r = round[0]
        scope.launch {
            run.snapTo(0f); ride.snapTo(0f); bite.snapTo(0f)
            for (i in 1 until step.hops.size) { run.animateTo(i.toFloat(), tween(if (quickly) 135 else 170, easing = LinearEasing)); store.playClip("pawn_hop_${1 + i % 2}.wav", i, .8f); if (!quickly) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            when (step.kind) {
                SnakesStep.Kind.LADDER -> {
                    news = "Climbing"; delay(140); val n = if (sp != null) rungs(sp.mid(step.from), sp.mid(step.to), sp.cell).size - 1 else 4
                    for (i in 1..n) { ride.animateTo(i / n.toFloat(), tween(125, easing = LinearEasing)); store.playClip("pawn_hop_${1 + i % 2}.wav", (i * 2).coerceAtMost(14), .75f) }
                    if (sp != null) sparks.burst(sp.mid(step.to), Color(0xFFFFD23F), sp.cell * .7f, 10)
                }
                SnakesStep.Kind.SNAKE -> {
                    news = "Slipping"; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("snake_gulp.wav"); bite.animateTo(1f, spring(dampingRatio = .5f, stiffness = 500f)); store.playClip("snake_slide.wav")
                    launch { delay(220); bite.animateTo(0f, tween(260)) }; ride.animateTo(1f, tween(760 + 24 * (step.from - step.to).coerceAtMost(30), easing = FastOutSlowInEasing)); store.playClip("pawn_hop_1.wav", -4)
                }
                SnakesStep.Kind.WON -> { store.playClip("pawn_home.wav"); if (sp != null) repeat(4) { sparks.burst(sp.mid(step.to), RaceColors[it], sp.cell * .7f, 14, 1.5f) } }
                else -> {}
            }
            delay(60); if (r != round[0]) return@launch
            show = null; if (step.kind != SnakesStep.Kind.WON && step.kind != SnakesStep.Kind.CHOICE && step.state.turn == step.seat) news = "Go again" else if (step.kind == SnakesStep.Kind.NONE) news = if (step.hops.size > 1) null else if (step.from == 0) "Need a six to start" else "Need exactly ${Snakes.board(step.state.board).last - step.from}"
            busy = false
        }
    }
    fun answer(flute: Boolean) {
        if (busy || !now.choosing) return
        if (!flute) { go(Snakes.choose(now, false)); return }
        busy = true; val s = now.turn; val from = now.at[s]; val step = Snakes.choose(now, true); now = step.state; news = "Safe!"; val r = round[0]
        scope.launch { store.playClip("flute_call.wav"); spaceNow?.let { val p = it.mid(from) - Offset(0f, it.cell * 1.1f); launch { word.say("Shh", p) } }; calm.snapTo(from.toFloat()); delay(1150); calm.snapTo(0f); if (r == round[0]) { news = null; busy = false } }
    }
    LaunchedEffect(now, busy, asking, again) {
        if (busy || asking || again || closed || now.winner >= 0) return@LaunchedEffect
        if (now.choosing) { if (!person) { delay(700); answer(Snakes.wantsFlute(now)) }; return@LaunchedEffect }
        if (now.die == 0) { if (!person) { delay(420); throwDie() }; return@LaunchedEffect }
        delay(160); go(Snakes.walk(now))
    }
    LaunchedEffect(now.winner, busy) {
        if (now.winner < 0 || busy) { if (now.winner < 0) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        delay(1100)
        if (mode != BoardMode.LEVELS) { if (endless && now.seats[now.winner] == 1) store.updateVaultBestScore(game, Snakes.score(now)); ready = true; return@LaunchedEffect }
        closed = true
        if (now.winner == 0) store.recordVaultWin(game, Snakes.score(now), "First to the top!", Snakes.stars(now)) else store.recordVaultLoss(game, "${RaceNames[now.winner]} is first at the top", "A new throw, a new chance. Try this board again.")
    }
    // Now and then a snake blinks.
    LaunchedEffect(now.board) { val rng = Random(now.board); while (true) { delay(1800L + rng.nextInt(2600)); blink = board.snakes.keys.random(rng); delay(140); blink = -1 } }

    val card: @Composable (Modifier, Int) -> Unit = { m, s ->
        val bot = now.seats[s] == 2; val turn = s == seat && now.winner < 0
        val line = when { now.winner == s -> "At the top"; turn && news != null -> news!!; turn && now.choosing -> "A snake!"; turn && !bot && now.die == 0 && !busy -> when (val gap = board.last - now.at[s]) {
                in 1..6 -> "Need $gap"
                else -> if (now.at[s] == 0) "Tap die" else "Roll · ${now.at[s]}"
            }; now.at[s] == 0 -> "At start"; else -> "On ${now.at[s]}" }
        SeatCard(m, raceFace(s, now.seats[s]), name(s), line, turn, if (now.winner == s) Mood.HAPPY else if (turn && news == "Slipping") Mood.SAD else if (turn && news == "Climbing") Mood.HAPPY else Mood.CALM, false, swatch = { drawCircle(Color.White, size.width / 2); drawCircle(RaceColors[s], size.width * .42f); drawRaceSign(s, center, size.width * .20f, Color.White) }, face = 40.dp) {
            if (now.flutes[s] > 0) Column(Modifier.semantics { contentDescription = "${now.flutes[s]} flutes" }, horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(20.dp, 18.dp)) { drawFlute(center, size.width * .48f) }; Text("${now.flutes[s]}", fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black, color = Look.Ink) }
        }
    }
    BoardTable(
        above = { m, _ -> if (now.seats[1] > 0 || now.seats[2] > 0) RaceCards(m, true, now.seats, card) }, below = { m, _ -> if (now.seats[0] > 0 || now.seats[3] > 0) RaceCards(m, false, now.seats, card) }, side = 330.dp, ratio = { SnakesSpace.ratio(board) },
        tools = { m, wide ->
            val anew: @Composable (Modifier) -> Unit = { ToolTile(it, if (friends) Icons.Rounded.Group else Icons.Rounded.Replay, if (friends) "New" else "Restart", ready = !closed && (friends || now.turns > 0)) { store.playTap(); if (friends) asking = true else again = true } }
            val die: @Composable (Modifier) -> Unit = { DieTile(it, dice, RaceColors[seat], canThrow, if (canThrow) "Throw the die. ${board.last - now.at[seat]} to the finish." else "Die shows ${dice.faces[0]}") { throwDie() } }
            val who: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) { if (friends) ToolTile(it, Icons.Rounded.Flag, "Levels") { store.playTap(); store.setFriends(game.id, false) } else ToolTile(it, Icons.Rounded.Group, "Players") { store.playTap(); store.setFriends(game.id, true) } } else Spacer(it) }
            val more: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive && !friends) EndlessTool(it, store, game.id, endless) else if (!friends) Spacer(it) }
            if (wide) Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) { die(Modifier.fillMaxWidth()); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { anew(Modifier.weight(1f)); who(Modifier.weight(1f)); if (!friends) more(Modifier.weight(1f)) } }
            else Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { anew(Modifier.weight(1f)); die(Modifier.weight(1.45f)); who(Modifier.weight(1f)); if (!friends) more(Modifier.weight(1f)) }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val ink = rememberTextMeasurer(); val sp = remember(side, board) { SnakesSpace(side.toFloat(), board) }; SideEffect { spaceNow = sp }
            val art = remember(sp) { boardPicture(side, sp.h.toInt(), density) { drawSnakesBoard(sp, ink, now.board) } }; val set = remember(sp) { RacePictures.of(sp.cell * .74f, density) }; val toss by rememberUpdatedState({ if (canThrow) throwDie() })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Snakes and ladders board with ${board.last} squares, ${board.ladders.size} ladders and ${board.snakes.size} snakes. " + now.seats.indices.filter { now.seats[it] > 0 }.joinToString(" ") { "${RaceNames[it]} on ${now.at[it]}." } }
                .pointerInput(session) { awaitEachGesture { awaitFirstDown().consume(); toss() } }) {
                val c = sp.cell; drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge * 1.3f, sp.edge * 1.3f); drawImage(art)
                val sh = show; val riding = sh?.step?.takeIf { it.kind == SnakesStep.Kind.SNAKE }
                for ((h, s) in sp.snakes) if (h != riding?.from) s.draw(this, 0f, 0f, blink == h, calm.value.toInt() == h)
                riding?.let { sp.snakes.getValue(it.from).draw(this, sin(ride.value * PI.toFloat()) * 2.6f, bite.value) }
                val here = sh?.before ?: now; val stands = ArrayList<Triple<Int, Offset, Float>>()
                for (s in 0..3) { if (here.seats[s] == 0 || s == sh?.step?.seat) continue; val at = here.at[s]; if (at == 0) { stands += Triple(s, sp.mid(0, s), 1f); continue }; val mates = (0..3).filter { here.seats[it] > 0 && here.at[it] == at && it != sh?.step?.seat }; val (off, k) = raceCrowd(mates.indexOf(s), mates.size, c); stands += Triple(s, sp.mid(at) + off + Offset(0f, c * .08f), k) }
                with(set) {
                    for ((s, p, k) in stands.sortedBy { it.second.y }) { if (s == seat && now.winner < 0 && !busy) { val f = p + Offset(0f, c * .16f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF3C0), Color(0xFFFFD23F).copy(alpha = .75f), Color.Transparent), f, c * .52f), c * .52f, f) }; pawn(s, p, k) }
                    if (sh != null) {
                        val st = sh.step; val down = Offset(0f, c * .08f); val k = ride.value
                        when {
                            st.kind == SnakesStep.Kind.LADDER && k > 0f -> { val path = rungs(sp.mid(st.from), sp.mid(st.to), c).map { it + down }; val (at, h) = hopAt(path, k * (path.size - 1)); pawn(st.seat, at, 1f, h * .22f) }
                            st.kind == SnakesStep.Kind.SNAKE && (k > 0f || bite.value > .01f) -> { val s = sp.snakes.getValue(st.from); val at = if (k < .02f) sp.mid(st.from) + down else s.spine(k.coerceIn(0f, 1f), sin(k * PI.toFloat()) * 2.6f); pawn(st.seat, boardGlide(sp.mid(st.from) + down, at, (k * 8f).coerceAtMost(1f)).let { if (k > .9f) boardGlide(it, sp.mid(st.to) + down, (k - .9f) * 10f) else it }, 1f - .14f * sin(k * PI.toFloat()), .05f, 1f, bite.value * .6f) }
                            else -> { val path = st.hops.mapIndexed { _, q -> sp.mid(q, st.seat) + down }; val (at, h) = hopAt(path, run.value); pawn(st.seat, at, 1.06f, h * .50f, 1f, (1 - h * 3f).coerceIn(0f, 1f) * .5f) }
                        }
                    }
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            if (now.choosing && person && !busy) { val high = board.y(now.at[seat]) > board.rows / 2f; SnakesFluteCard(Modifier.align(if (high) Alignment.BottomCenter else Alignment.TopCenter), now.flutes[seat], now.at[seat], board.snakes.getValue(now.at[seat]), spaceNow?.snakes?.get(now.at[seat])?.colors?.first ?: Color(0xFF3FAE6A)) { answer(it) } }
            val w = now.winner
            RoundCard(ready && w >= 0 && !closed, if (w >= 0) raceFace(w, now.seats[w]) else 0, Mood.HAPPY, if (w >= 0 && !friends && now.seats[w] == 1) "You win!" else "${RaceNames[w.coerceAtLeast(0)]} wins!", "Rounds won:\n" + raceWins(now.seats, now.wins, ::name), null, "" to "", "Next board") {
                store.playTap(); val next = if (friends && now.board <= 5) (if (now.board == 1) 1 else 9 - now.board) else Random.nextInt(4, 80).let { if (it == now.board) it + 1 else it }; start(Snakes.new(if (endless) now.level + (if (now.seats[w.coerceAtLeast(0)] == 1) 1 else 0) else now.level, next, Random.nextInt(1, 1_000_000), now.seats, endless, friends, now.wins))
            }
        }
    }
    if (again) AskCard("Start this board again?", "Everyone goes back to the start.", listOf("Start again" to { start(Snakes.new(now.level, now.board, Random.nextInt(1, 1_000_000), now.seats, endless, friends, now.wins)) }, "Keep playing" to { again = false })) { again = false }
    if (asking) PlayersCard("Who is playing?", now.seats, {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(4.dp)) { for ((i, words) in listOf("Short" to "36", "Medium" to "64", "Long" to "100").withIndex()) Column(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (long == i) Look.Plum else Color.Transparent).clickable { long = i }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(words.first, fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (long == i) Color.White else Look.Ink); Text("${words.second} squares", fontSize = 13.sp, color = if (long == i) Color.White.copy(alpha = .85f) else Look.InkSoft, maxLines = 1)
        } }
    }, if (now.turns > 0 || now.die > 0) ({ asking = false }) else null) { seats -> store.playTap(); start(Snakes.new(4, when (long) { 0 -> 1; 1 -> Random.nextInt(4, 6); else -> Random.nextInt(9, 80) }, Random.nextInt(1, 1_000_000), seats, friend = true)) }
}

/** On a snake's head: stay with a flute, or go down. */
@Composable
private fun SnakesFluteCard(modifier: Modifier, left: Int, at: Int, to: Int, skin: Color, onAnswer: (Boolean) -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .62f, stiffness = 420f)) }; val t = rememberPulse(true)
    Surface(modifier.padding(10.dp).widthIn(max = 330.dp).graphicsLayer { scaleX = .8f + .2f * k.value; scaleY = scaleX; alpha = k.value.coerceIn(0f, 1f) }, shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 16.dp, border = BorderStroke(1.dp, Look.Edge)) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.size(54.dp)) { drawSnakeHead(center - Offset(0f, size.height * .06f), size.width * .34f, skin, -8f + 16f * t()) }
                Column(Modifier.weight(1f, fill = false)) { Text("A snake!", fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black); Text("Play a flute and stay on $at, or slide down to $to.", fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft) }
            }
            LookButton("Play the flute ($left left)", Modifier.fillMaxWidth(), height = 48.dp) { onAnswer(true) }; LookButton("Slide down", Modifier.fillMaxWidth(), quiet = true, height = 44.dp) { onAnswer(false) }
        }
    }
}

// ==================== COVER AND GUIDE ====================

internal val SnakesCover: DrawScope.(TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .86f; val c = u / 2.5f; val o = center - Offset(c * 1.25f, c * 1.1f); val th = SnakesThemes[0]
    for (y in 0..1) for (x in 0..1) { val p = o + Offset(c * .25f + x * c, c * .10f + y * c); drawRoundRect(Color.Black.copy(alpha = .12f), p + Offset(0f, c * .05f), Size(c, c), CornerRadius(c * .12f)); drawRoundRect(Brush.linearGradient(listOf(lerp(if ((x + y) % 2 == 0) th.a else th.b, Color.White, .3f), if ((x + y) % 2 == 0) th.a else th.b), p, p + Offset(c, c)), p, Size(c, c), CornerRadius(c * .12f)) }
    drawLadder(o + Offset(c * .62f, c * 1.95f), o + Offset(c * .95f, c * .30f), c * .95f); SnakeShape(o + Offset(c * 1.85f, c * .42f), o + Offset(c * 1.40f, c * 2.0f), c * 1.25f, 0).draw(this)
    with(RacePictures.of(c * .62f, this)) { pawn(0, o + Offset(c * .42f, c * 1.55f)) }
}

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
/** A little piece of a board, five squares wide, for the guide. */
private fun DrawScope.snakesPage(draw: DrawScope.(c: Float, m: (Int, Int) -> Offset) -> Unit) = clipRect {
    val c = minOf(size.width / 5.3f, size.height / 4.3f); val o = Offset(size.width / 2 - c * 2.5f, size.height / 2 - c * 2f); val th = SnakesThemes[0]; val m = { x: Int, y: Int -> o + Offset((x + .5f) * c, (y + .5f) * c) }
    drawRoundRect(Color.Black.copy(alpha = .20f), o - Offset(c * .12f, c * .06f), Size(c * 5.24f, c * 4.28f), CornerRadius(c * .22f)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFFB98150), Color(0xFF7B4B2C)), o, o + Offset(c * 5, c * 4)), o - Offset(c * .12f, c * .12f), Size(c * 5.24f, c * 4.24f), CornerRadius(c * .22f))
    for (y in 0..3) for (x in 0..4) { val col = if ((x + y) % 2 == 0) th.a else th.b; val p = o + Offset(x * c, y * c); drawRect(Brush.linearGradient(listOf(lerp(col, Color.White, .3f), col), p, p + Offset(c, c)), p, Size(c + .5f, c + .5f)) }
    for ((x, y, k) in listOf(Triple(0, 0, 0), Triple(4, 3, 1), Triple(2, 1, 2))) th.small(this, m(x, y) + Offset(c * .18f, c * .18f), c * .17f, k); draw(c, m)
}
internal val SnakesGuide = listOf(
    GuidePage("Throw and hop", "Tap the die. A six brings your pawn onto the board, and a six throws again.", 3.6f) { t, _ -> snakesPage { c, m ->
        val k = (0..2).sumOf { ease(t, 1.3f + it * .25f, 1.53f + it * .25f).toDouble() }.toFloat(); val (p, h) = hopAt(listOf(m(0, 3), m(1, 3), m(2, 3), m(3, 3)), k); with(RacePictures.of(c * .8f, this)) { pawn(1, m(4, 2)); pawn(0, p, 1f, h * .5f) }
        val r = ease(t, .4f, 1.1f); drawDie(m(2, 1) + Offset(0f, c * .1f), c * 1.15f, if (r < 1f && t > .4f) DieLook(restingDie(1 + (t * 14).toInt() % 6, t * 9f).turn, (1 - r) * kotlin.math.abs(sin(t * 9f)) * .9f, Offset((1 - r) * 1.0f, (1 - r) * .5f)) else restingDie(3, .3f)); drawFinger(m(2, 1) + Offset(c * .1f, c * .5f), c * .95f, 1f - ease(t, .5f, .8f), t < .5f)
    } },
    GuidePage("Ladders go up", "Stop at the foot of a ladder and climb all the way to its top.", 3.4f) { t, _ -> snakesPage { c, m ->
        drawLadder(m(1, 3), m(3, 0), c); val path = rungs(m(1, 3), m(3, 0), c); val n = path.size - 1; val k = ((t - .9f) / 1.3f).coerceIn(0f, 1f) * n; val (p, h) = if (t < .8f) hopAt(listOf(m(0, 3), m(1, 3)), ease(t, .4f, .75f)) else hopAt(path, k); with(RacePictures.of(c * .8f, this)) { pawn(2, m(4, 1)); pawn(0, p, 1f, h * .3f) }
    } },
    GuidePage("Snakes slide down", "Stop on a snake's head and you slide down to the tip of its tail.", 3.6f) { t, _ -> snakesPage { c, m ->
        val s = SnakeShape(m(3, 0), m(1, 3), c, 0); val k = ease(t, 1.1f, 2.2f); val w = sin(k * PI.toFloat()) * 2.4f; s.draw(this, w, (ease(t, .7f, .9f) - ease(t, 1.3f, 1.6f)).coerceIn(0f, 1f)); val (p, h) = if (t < 1f) hopAt(listOf(m(4, 0), m(3, 0)), ease(t, .4f, .75f)) else s.spine(k, w) to 0f; with(RacePictures.of(c * .8f, this)) { pawn(3, m(0, 1)); pawn(0, p, 1f, h * .5f) }
    } },
    GuidePage("Use your flutes wisely", "A flute sends a snake to sleep, so you can stay where you are. You have only a few. First on the cup wins.", 3.8f) { t, _ -> snakesPage { c, m ->
        val z = ease(t, .9f, 1.2f); SnakeShape(m(3, 1), m(1, 3), c, 1).draw(this, 0f, 0f, false, z > .5f); drawGoal(m(0, 0), c * .40f); with(RacePictures.of(c * .8f, this)) { pawn(0, m(3, 1) + Offset(c * .30f, c * .10f)) }; drawFlute(m(1, 1) + Offset(0f, -c * .1f + sin(t * 4f) * c * .05f), c * .62f, notes = t > .6f && (t * 3).toInt() % 2 == 0)
    } }
)
