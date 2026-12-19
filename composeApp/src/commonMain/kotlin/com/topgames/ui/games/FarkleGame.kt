package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** A deep red baize, so Farkle never looks like the Yatzy table. */
private val FarkleFelt = Color(0xFF7A2633)

@Composable
internal fun FarkleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { FarkleTable(game, state, store, mode) } }

@Composable
private fun FarkleTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FarkleState>(store, slot, session) { it.friend == friends && it.endless == endless && it.totals.size == it.seats.size && it.seats.size in 2..4 && 1 in it.seats && !it.over && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Farkle.new(level, Random.nextInt(1, 1_000_000), if (friends) listOf(1, 1) else listOf(1, 2), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }; var asking by remember(session) { mutableStateOf(friends && saved == null) }; var again by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed && !(asking && now.throws == 0)) { now }

    val farkleJolt = remember(session) { Animatable(0f) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; fun jolt() { scope.launch { farkleJolt.snapTo(1f); farkleJolt.animateTo(0f, spring(dampingRatio = .2f, stiffness = 650f)) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val show = remember(session) { TrayDiceShow(6) }
    fun railOf(s: FarkleState) = List(6) { !s.thrown || s.aside[it] || s.chosen[it] }
    LaunchedEffect(session) { if (now.farkled) now = Farkle.pass(now); show.settle(now.throws); for (i in 0..5) show.kept[i].snapTo(if (railOf(now)[i]) 1f else 0f) }
    var busy by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<Farkle.Move?>(null) }; var ready by remember(session) { mutableStateOf(now.over) }
    var traySpace by remember { mutableStateOf<TrayDiceSpace?>(null) }
    val person = now.person && !now.over; val strength = if (endless || friends) now.strength else level
    val lastFaces = remember(session) { mutableStateOf(listOf(1, 5, 1, 5, 1, 5)) }
    if (now.thrown) lastFaces.value = now.dice
    val pick = Farkle.picked(now)

    fun name(s: Int) = when { !friends && now.seats[s] == 1 -> "You"; now.seats[s] == 2 && !friends -> if (now.players == 2) "Computer" else "Computer ${RaceNames[s]}"; now.seats[s] == 2 -> "${RaceNames[s]} (computer)"; else -> RaceNames[s] }
    fun face(s: Int) = if (now.seats[s] == 2) computerFace(strength + s) else if (friends) raceFace(s, 1) else 0
    fun start(next: FarkleState) { now = next; hint = null; busy = false; ready = false; asking = false; scope.launch { show.settle(next.throws); for (i in 0..5) show.kept[i].snapTo(1f) } }

    fun roll() {
        if (busy || !Farkle.canRoll(now)) return
        val before = now; val next = Farkle.roll(now); val hot = before.thrown && next.aside.none { it }
        val throwing = (0..5).filter { !next.aside[it] }.toSet()
        busy = true; hint = null; now = next
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("yatzy_shake.wav", Random.nextInt(-3, 1), if (before.person) .75f else .55f)
            if (hot) traySpace?.let { sp -> sparks.burst(sp.felt.center, Color(0xFFFF8A3D), sp.s, 20, 1.4f); launch { word.say("Hot dice!", sp.felt.center) }; store.playClip("duel_claim.wav", 2, .7f) }
            for (i in 0..5) launch { if (i in throwing) show.kept[i].snapTo(0f) else show.slide(i, true) }
            delay(if (hot) 420 else 150)
            show.throwDice(throwing, now.throws, if (before.person) 900 else 720) { bounce -> store.playClip("yatzy_felt_${1 + (now.throws + bounce) % 3}.wav", bounce * 2 - 3, if (bounce == 0) .85f else .5f) }
            if (now.farkled) {
                store.playClip("farkle_bust.wav", 0, .8f); jolt()
                traySpace?.let { sp -> launch { word.say("Farkle!", sp.free.center) } }
                delay(1500); now = Farkle.pass(now); scope.launch { for (i in 0..5) show.kept[i].animateTo(1f, tween(380)) }
            } else { val top = Farkle.best((0..5).filter { !now.aside[it] }.map { now.dice[it] }); if (top >= 1000) traySpace?.let { sp -> sparks.burst(sp.free.center, Color(0xFFFFD45E), sp.s, 18, 1.3f) } }
            busy = false
        }
    }
    fun choose(i: Int, on: Boolean = !now.chosen[i]) {
        if (!Farkle.canChoose(now, i) || busy) return
        now = Farkle.choose(now, i, on); hint = null
        store.playClip(if (on) "yatzy_hold.wav" else "yatzy_let.wav", i - 2, .8f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { show.slide(i, on) }
    }
    fun bank() {
        if (busy || !Farkle.canBank(now)) return
        val seat = now.turn; val gain = now.pot + pick; now = Farkle.bank(now); hint = null
        store.playClip("farkle_bank.wav", (gain / 500).coerceAtMost(5) - 1, .85f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        traySpace?.let { sp -> scope.launch { word.say("+$gain", sp.rail.center - Offset(0f, sp.s)) } }
        if (now.totals[seat] >= Farkle.GOAL && now.lastFrom == seat) traySpace?.let { sp -> sparks.burst(sp.felt.center, Color(0xFFFFD45E), sp.s * 1.2f, 24, 1.5f); scope.launch { delay(700); word.say("Last round!", sp.felt.center) } }
        scope.launch { for (i in 0..5) launch { show.kept[i].animateTo(1f, tween(420, easing = FastOutSlowInEasing)) } }
    }

    // The computer plays one step at a time, slowly enough to follow.
    LaunchedEffect(now, busy, asking) {
        if (busy || asking || closed || now.over || now.person || now.farkled) return@LaunchedEffect
        delay(if (!now.thrown) 650 else if (now.chosen.any { it }) 260 else 560)
        when (val m = Farkle.think(now, if (endless || friends) now.strength else level)) {
            is Farkle.Move.Roll -> roll()
            is Farkle.Move.Bank -> bank()
            is Farkle.Move.Pick -> (0..5).firstOrNull { m.chosen[it] != now.chosen[it] }?.let { choose(it, m.chosen[it]) }
        }
    }
    LaunchedEffect(now.over, busy) {
        if (!now.over || busy) { if (!now.over) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        val w = Farkle.winner(now); delay(600)
        if (w >= 0 && (friends || w == 0)) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); traySpace?.let { sp -> repeat(3) { sparks.burst(sp.felt.center + Offset((it - 1) * sp.s * 2, 0f), RaceColors[(w + it) % 4], sp.s, 16, 1.5f) } } } else store.playClip("board_check.wav", -5, .6f)
        delay(900)
        if (mode != BoardMode.LEVELS) {
            val you = if (friends) null else w == 0
            if (!friends) { now = now.copy(tally = when (you) { true -> now.tally.youWon(); false -> now.tally.theyWon(); null -> now.tally.drawn() }); if (endless && you == true) store.updateVaultBestScore(game, now.totals[0]) }
            ready = true; return@LaunchedEffect
        }
        closed = true
        val mine = now.totals[0]; val theirs = now.totals.drop(1).max()
        if (w == 0) store.recordVaultWin(game, mine, "You win, $mine to $theirs!", Farkle.stars(now)) else store.recordVaultLoss(game, if (w < 0) "A tie at $mine" else "${name(w)} wins, $theirs to $mine", "Bank sooner when only one or two dice are left.")
    }

    val pulse = rememberPulse(true)
    val hintPick = (hint as? Farkle.Move.Pick)?.chosen
    val tray: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m, contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val density = LocalDensity.current
            val sp = remember(w, h) { TrayDiceSpace(w.toFloat(), h.toFloat(), 6) }; SideEffect { traySpace = sp }
            val art = remember(w, h) { boardPicture(w, h, density) { drawTrayDiceArt(sp, FarkleFelt) } }
            val ink = rememberTextMeasurer(); val live by rememberUpdatedState(now); val canTap by rememberUpdatedState(person && now.thrown && !now.farkled && !busy); val tap by rememberUpdatedState({ i: Int -> choose(i) })
            val faces = if (now.thrown) now.dice else lastFaces.value
            Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = farkleJolt.value * 7.dp.toPx() }.semantics { contentDescription = "Dice tray. " + if (!now.thrown) "Not thrown yet." else "Dice show ${(0..5).filter { !now.aside[it] }.joinToString(", ") { "${now.dice[it]}" }}. Picked: ${Farkle.chosenFaces(now).joinToString(", ").ifEmpty { "none" }}." }
                .pointerInput(sp) { awaitEachGesture {
                    val down = awaitFirstDown(); if (!canTap) return@awaitEachGesture; down.consume()
                    val i = sp.dieAt(show, live.dice.map { if (it == 0) 1 else it }, down.position); if (i != null && !live.aside[i]) tap(i) else store.playClip("board_slide.wav", 0, .25f)
                } }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.rim, sp.rim * .9f); drawImage(art)
                val q = pulse()
                if (!now.thrown && !now.over) {
                    val t = if (person) "Roll six dice" else "${name(now.turn)} to roll"
                    drawTrayLabel(ink, t, sp.free.center, sp.s * .34f, .78f, true)
                    if (mode == BoardMode.LEVELS) drawTrayLabel(ink, "Level $level · first to 10,000", sp.free.center + Offset(0f, sp.s * .42f), sp.s * .21f, .7f, false)
                } else if (person && now.thrown && !now.farkled && now.chosen.none { it }) {
                    drawTrayLabel(ink, "Touch scoring dice to set them aside", sp.rail.center, sp.s * .22f, .55f, false)
                }
                // Only a hint the player asked for lights dice up.
                val glow = hintPick?.let { k -> (0..5).filter { k[it] }.toSet() } ?: emptySet()
                val wasted = if (now.thrown && pick < 0) (0..5).filter { now.chosen[it] }.toSet() else emptySet()
                drawTrayDice(sp, show, faces.map { if (it == 0) 1 else it }, glow, q, if (!now.thrown || now.farkled) .9f else 0f,
                    locked = (0..5).filter { now.thrown && now.aside[it] }.toSet(), mark = (0..5).filter { now.thrown && now.chosen[it] && it !in show.rolling }.toSet(),
                    body = Color(0xFFFFFBF2), pip = Color(0xFF7A2633))
                if (now.farkled) drawRoundRect(Color(0xFFE5484D).copy(alpha = .10f + .22f * kotlin.math.abs(farkleJolt.value)), sp.felt.topLeft, sp.felt.size, CornerRadius(sp.rim * .4f))
                for (i in wasted) { val (at, _) = sp.diePose(show, i, now.dice[i]); drawCircle(Color(0xFFE5484D), sp.s * .80f, at + Offset(0f, sp.s * .06f), style = Stroke(sp.s * .08f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
        }
    }
    val potBar: @Composable (Modifier) -> Unit = { m ->
        val pot by animateIntAsState(now.pot + pick.coerceAtLeast(0), tween(400))
        Row(m.height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val canRoll = person && Farkle.canRoll(now) && !busy; val canBank = person && Farkle.canBank(now) && !busy
            val left = (0..5).count { !now.aside[it] && !now.chosen[it] }.let { if (it == 0) 6 else it }
            FarkleButton(Modifier.weight(1.15f), if (!now.thrown) "Roll" else if (pick < 0) "Not all score" else if (pick == 0) "Pick dice" else "Roll $left", if (now.thrown) (if (left == 6 && now.chosen.any { it }) "hot dice" else "") else "", canRoll, true, hint is Farkle.Move.Roll) { roll() }
            FarkleButton(Modifier.weight(1f), if (now.thrown && pick > 0) "Bank $pot" else "Bank", if (now.pot > 0 && pick <= 0) "${now.pot} so far" else "", canBank, false, hint is Farkle.Move.Bank) { bank() }
        }
    }
    val seats: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in now.seats.indices) {
                val style = if (now.seats[s] == 2 && !friends && now.players == 2) Farkle.style(strength).words else null
                FarkleSeatChip(Modifier.weight(1f), face(s), name(s), now.totals[s], RaceColors[s],
                    s == now.turn && !now.over, now.over && Farkle.winner(now) == s, style,
                    if (now.players > 2) s else null, now.seats[s] == 2)
            }
        }
    }
    val tools: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolTile(Modifier.weight(1f), Icons.AutoMirrored.Rounded.Undo, "Undo", ready = Farkle.canUndo(now) && !busy && !closed) { start(Farkle.undo(now)); store.playClip("eraser_swish.wav", 0, .6f); scope.launch { for (i in 0..5) show.kept[i].snapTo(if (railOf(now)[i]) 1f else 0f) } }
            ToolTile(Modifier.weight(1f), Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = person && now.thrown && !now.farkled && !busy) { store.playTap(); hint = Farkle.hint(now); now = now.copy(helps = now.helps + 1) }
            if (!state.dailyModeActive) { if (friends) ToolTile(Modifier.weight(1f), Icons.Rounded.Flag, "Levels") { store.playTap(); store.setFriends(game.id, false) } else ToolTile(Modifier.weight(1f), Icons.Rounded.Group, "Players") { store.playTap(); store.setFriends(game.id, true) } }
            if (friends) ToolTile(Modifier.weight(1f), Icons.Rounded.Replay, "New game") { store.playTap(); asking = true }
            else if (!state.dailyModeActive) EndlessTool(Modifier.weight(1f), store, game.id, endless) else ToolTile(Modifier.weight(1f), Icons.Rounded.Replay, "Again", ready = now.throws > 0) { store.playTap(); again = true }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f; val maxW = maxWidth
        if (wide) {
            val colW = minOf(maxWidth * .5f, 620.dp); val trayH = minOf(maxHeight - 52.dp - 52.dp - 16.dp - 24.dp, colW / 1.6f).coerceAtLeast(100.dp)
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(colW).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) { seats(Modifier.fillMaxWidth()); tray(Modifier.fillMaxWidth().height(trayH)); potBar(Modifier.fillMaxWidth()) }
                Column(Modifier.width(minOf(maxW - colW - 48.dp, 460.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) { FarkleRace(Modifier.fillMaxWidth(), now, ::name); FarkleScores(Modifier.fillMaxWidth()); tools(Modifier.fillMaxWidth()) }
            }
        } else {
            val fixed = 52.dp + 52.dp + 64.dp + 40.dp + 168.dp + 40.dp
            val trayH = (maxHeight - fixed).coerceIn(150.dp, minOf(300.dp, maxWidth / 1.35f))
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                seats(Modifier.fillMaxWidth()); FarkleRace(Modifier.fillMaxWidth(), now, ::name); tray(Modifier.fillMaxWidth().height(trayH)); potBar(Modifier.fillMaxWidth()); FarkleScores(Modifier.fillMaxWidth()); tools(Modifier.fillMaxWidth())
            }
        }
        val w = Farkle.winner(now)
        RoundCard(ready && now.over && !closed, if (w >= 0) face(w) else 0, if (w == 0 || friends) Mood.HAPPY else Mood.CALM,
            when { w < 0 -> "A tie!"; !friends && w == 0 -> "You win!"; else -> "${name(w)} wins!" },
            now.seats.indices.joinToString("   ") { "${name(it)} ${now.totals[it]}" }, if (friends) null else now.tally, "You" to "Computer", if (mode == BoardMode.LEVELS) "Play again" else "Next game") {
            store.playTap(); start(if (friends) Farkle.new(level, Random.nextInt(1, 1_000_000), now.seats, false, true, now.strength) else Farkle.next(now, if (w < 0) null else w == 0, Random.nextInt(1, 1_000_000)))
        }
    }
    if (asking) FarklePlayers(now.seats, if (now.throws > 0) ({ asking = false }) else null) { seats -> store.playTap(); start(Farkle.new(level, Random.nextInt(1, 1_000_000), seats, false, true, now.strength)) }
    if (again) AskCard("Start again?", "This game will be cleared away.", listOf("New game" to { again = false; start(Farkle.new(level, Random.nextInt(1, 1_000_000), now.seats, endless, friends, now.strength, now.tally)) }, "Keep playing" to { again = false })) { again = false }
}

/** Everyone's march to 10,000 on one line. */
@Composable
private fun FarkleRace(modifier: Modifier, s: FarkleState, name: (Int) -> String) {
    Box(modifier.height(28.dp).semantics { contentDescription = s.seats.indices.joinToString(", ") { "${name(it)} ${s.totals[it]} of ${Farkle.GOAL}" } }) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2; val r = size.height * .16f
            drawRoundRect(Look.CreamDeep, Offset(0f, y - r), Size(size.width, r * 2), CornerRadius(r)); drawRoundRect(Look.Edge, Offset(0f, y - r), Size(size.width, r * 2), CornerRadius(r), style = Stroke(1.dp.toPx()))
            for (k in 1..9) drawLine(Look.Edge, Offset(size.width * k / 10f, y - r), Offset(size.width * k / 10f, y + r), 1.dp.toPx())
            val flag = Offset(size.width - r, y); drawLine(Look.Ink, flag, flag - Offset(0f, size.height * .45f), 1.5f.dp.toPx()); drawPath(Path().apply { moveTo(flag.x, flag.y - size.height * .45f); lineTo(flag.x - size.height * .3f, flag.y - size.height * .36f); lineTo(flag.x, flag.y - size.height * .27f); close() }, Color(0xFFE5484D))
            for (i in s.seats.indices.sortedBy { if (it == s.turn) 1 else 0 }) { val x = (s.totals[i].coerceAtMost(Farkle.GOAL) / Farkle.GOAL.toFloat()) * (size.width - size.height * .8f) + size.height * .4f
                drawCircle(Color.Black.copy(alpha = .2f), size.height * .30f, Offset(x + 1.dp.toPx(), y + 1.5f.dp.toPx())); drawCircle(RaceColors[i], size.height * .30f, Offset(x, y)); drawCircle(Color.White, size.height * .30f, Offset(x, y), style = Stroke(if (i == s.turn) 2.5f.dp.toPx() else 1.5f.dp.toPx())) }
        }
    }
}

/** What dice are worth, always in view. */
@Composable
private fun FarkleScores(modifier: Modifier) {
    val rows = listOf(listOf(1) to "100", listOf(5) to "50", listOf(1, 1, 1) to "1000", listOf(4, 4, 4) to "4 × 100", listOf(6, 6, 6, 6) to "1200", listOf(1, 2, 3, 4, 5, 6) to "1500", listOf(2, 2, 3, 3, 6, 6) to "1500")
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp, border = BorderStroke(1.dp, Look.Edge)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).semantics { contentDescription = "Scores: a one 100, a five 50, three ones 1000, three alike 100 times the number, each extra alike doubles, a run of six 1500, three pairs 1500" }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (pair in rows.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((faces, worth) in pair) Row(Modifier.weight(1f).height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.width((faces.size * 15 + 4).dp).fillMaxHeight()) { val s = minOf(size.height * .72f, (size.width - 2.dp.toPx()) / (faces.size * 1.1f)); for ((i, f) in faces.withIndex()) drawDie(Offset(s * .6f + i * s * 1.1f, size.height / 2), s, restingDie(f, 0f), Color(0xFFFFFBF2), Color(0xFF7A2633)) }
                    Text(worth, Modifier.padding(start = 6.dp), fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black, color = Look.Accent, maxLines = 1)
                }
                if (pair.size == 1) Text("Each extra alike: ×2", Modifier.weight(1f), fontSize = 13.sp, lineHeight = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun FarkleButton(modifier: Modifier, label: String, small: String, enabled: Boolean, warm: Boolean, hinted: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val pulse = rememberPulse(enabled || hinted)
    Surface(onClick = onClick, enabled = enabled, interactionSource = touch, modifier = modifier.height(52.dp).pressSink(touch).semantics { contentDescription = label }, shape = RoundedCornerShape(26.dp), color = Color.Transparent, shadowElevation = if (enabled) 8.dp else 0.dp) {
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(size.height / 2)
            val top = when { !enabled -> listOf(Look.Cream, Look.CreamDeep); warm -> listOf(Color(0xFFFFD86B), Color(0xFFF2A93B), Color(0xFFD9822B)); else -> listOf(Color(0xFF8FE3B0), Color(0xFF3FB97A), Color(0xFF248A55)) }
            drawRoundRect(Brush.verticalGradient(top), cornerRadius = r)
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent), 0f, size.height * .5f), Offset(size.height * .2f, 2.dp.toPx()), Size(size.width - size.height * .4f, size.height * .42f), CornerRadius(size.height * .3f))
            if (hinted) drawRoundRect(Color(0xFFFFC93C), cornerRadius = r, style = Stroke((3 + 2 * pulse()).dp.toPx())) else if (enabled) drawRoundRect(Color.White.copy(alpha = .3f + .35f * pulse()), cornerRadius = r, style = Stroke(2.dp.toPx()))
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = if (!enabled) Look.InkSoft else if (warm) Color(0xFF4A2410) else Color(0xFF0E3B23), fontSize = 17.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (small.isNotEmpty()) Text(small, color = if (!enabled) Look.InkSoft else Color(0xFF4A2410).copy(alpha = .8f), fontSize = 13.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun FarkleSeatChip(modifier: Modifier, who: Int, name: String, total: Int, color: Color, turn: Boolean, won: Boolean, style: String?, seat: Int?, computer: Boolean) {
    val glow by animateFloatAsState(if (turn) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow)); val shown by animateIntAsState(total, tween(700))
    val fontScale = LocalDensity.current.fontScale
    val compact = seat != null || fontScale > 1.25f
    val label = when {
        seat == null -> name
        fontScale > 1.25f -> (if (computer) "CPU" else "P") + (seat + 1)
        else -> RaceNames[seat]
    }
    Surface(modifier.heightIn(min = 52.dp).semantics { contentDescription = "$name, $total points${if (turn) ", playing now" else ""}" }, shape = RoundedCornerShape(18.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = if (turn) 8.dp else 3.dp, border = BorderStroke((1.2f + 1.6f * glow).dp, lerp(Look.Edge, Look.Honey, glow))) {
        if (compact) {
            Column(Modifier.padding(vertical = 5.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(15.dp)) {
                        drawCircle(color)
                        drawFace(who, center, size.width * .41f, if (won) Mood.HAPPY else Mood.CALM)
                    }
                    Spacer(Modifier.width(3.dp))
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1)
                }
                Text("$shown", fontWeight = FontWeight.Black, fontSize = if (seat == null) 18.sp else 15.sp,
                    lineHeight = 19.sp, maxLines = 1)
            }
        } else Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(36.dp)) { if (glow > .01f) drawCircle(SafeBrush.radialGradient(listOf(Look.Honey.copy(alpha = .8f * glow), Color.Transparent), center, size.width * .64f), size.width * .64f); drawFace(who, center, size.width * .46f, if (won) Mood.HAPPY else Mood.CALM); drawCircle(color, size.width * .13f, Offset(size.width * .86f, size.height * .86f)); drawCircle(Color.White, size.width * .13f, Offset(size.width * .86f, size.height * .86f), style = Stroke(size.width * .04f)) }
            Column(Modifier.weight(1f)) {
                Text(if (style != null) "$style computer" else name, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$shown", fontSize = 19.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
    }
}

/** Who plays: two to four seats, each a person or the computer. */
@Composable
private fun FarklePlayers(start: List<Int>, onClose: (() -> Unit)?, onStart: (List<Int>) -> Unit) {
    var seats by remember { mutableStateOf(List(4) { start.getOrElse(it) { 0 } }) }; val fit = 1 in seats && seats.count { it > 0 } >= 2
    androidx.compose.ui.window.Popup(alignment = Alignment.Center, onDismissRequest = { onClose?.invoke() }, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 360.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Who is playing?", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                for (row in listOf(listOf(0, 1), listOf(2, 3))) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (s in row) {
                    val v = seats[s]; val words = listOf("Nobody", "Person", "Computer")[v]
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (v == 0) Look.CreamDeep.copy(alpha = .5f) else Look.CreamDeep).clickable(onClickLabel = "Change") { seats = seats.mapIndexed { i, x -> if (i == s) (x + 1) % 3 else x } }.padding(vertical = 9.dp).semantics { contentDescription = "${RaceNames[s]}: $words" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Canvas(Modifier.size(46.dp)) { drawCircle(RaceColors[s], size.width * .5f, alpha = if (v == 0) .35f else 1f); if (v > 0) drawFace(if (v == 1) raceFace(s, 1) else computerFace(8), center, size.width * .42f) else drawRaceSign(s, center, size.width * .20f, Color.White, .8f) }
                        Text(RaceNames[s], fontSize = 14.sp, fontWeight = FontWeight.Black); Text(words, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (v == 0) Look.InkSoft else Look.Accent)
                    }
                } }
                Text(if (fit) "Touch a seat to change it." else "At least one person and two seats are needed", fontSize = 13.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton("Start", Modifier.fillMaxWidth().graphicsLayer { alpha = if (fit) 1f else .45f }, height = 50.dp) { if (fit) onStart(seats.filter { it > 0 }) }
                if (onClose != null) LookButton("Keep playing", Modifier.fillMaxWidth(), quiet = true, height = 44.dp) { onClose() }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun farkleSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
/** A still tray for the cover and the guide: dice at rest, some on the rail. */
private fun DrawScope.farkleMiniTray(r: Rect, faces: List<Int>, rail: Set<Int> = emptySet(), roll: Float = 1f, glow: Set<Int> = emptySet(), dark: Set<Int> = emptySet(), seed: Int = 4) {
    val sp = TrayDiceSpace(r.width, r.height, 6); val show = TrayDiceShow(6); show.settle(seed)
    translate(r.left, r.top) { clipRect(-sp.rim, -sp.rim * 3, r.width + sp.rim * .2f, r.height + sp.rim) {
        drawBoardShadow(Rect(0f, 0f, r.width, r.height), sp.rim, sp.rim * .8f); drawTrayDiceArt(sp, FarkleFelt)
        val spots = sp.spots(seed)
        for (i in (0..5).sortedBy { spots[it].y }) {
            val k = if (i in rail) 1f else 0f; val at = spots[i] + (sp.slot(i) - spots[i]) * k
            val t = if (i in rail) 1f else roll; val start = Offset(r.width + sp.s * (1.2f + i * .3f), r.height * (.25f + .1f * i)); val e = 1f - (1f - t) * (1f - t)
            val p = if (t >= 1f) at else start + (at - start) * e; val rest = restingDie(faces[i], ((seed * 13 + i * 37) % 23 - 11) * .09f)
            val look = if (t >= 1f) rest else DieLook(restingDie(1 + (i + (t * 11).toInt()) % 6, t * 7f + i).turn, (1 - t) * 1.1f)
            if (i in glow) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFC93C).copy(alpha = .5f), Color.Transparent), p, sp.s), sp.s, p)
            drawDie(p, sp.s, look, if (i in dark) Color(0xFFD9CFBC) else Color(0xFFFFFBF2), Color(0xFF7A2633), if (i in dark) .85f else 1f)
        }
    } }
}

internal val FarkleCover: DrawScope.(TextMeasurer) -> Unit = {
    val w = minOf(size.width * .9f, size.height * 1.5f); val h = w / 1.55f
    farkleMiniTray(Rect(size.width / 2 - w / 2, size.height / 2 - h / 2, size.width / 2 + w / 2, size.height / 2 + h / 2), listOf(1, 1, 1, 5, 3, 6), rail = setOf(0, 1, 2), glow = setOf(3), seed = 6)
}

internal val FarkleGuide = listOf(
    GuidePage("Throw six dice", "Throw, then set aside at least one die that scores.", 3.6f) { t, _ ->
        val w = minOf(size.width * .86f, size.height * 1.4f); val h = w / 1.6f; val r = Rect(size.width / 2 - w / 2, size.height / 2 - h / 2, size.width / 2 + w / 2, size.height / 2 + h / 2)
        farkleMiniTray(r, listOf(1, 3, 5, 2, 6, 4), rail = if (t > 2f) setOf(0) else emptySet(), roll = farkleSwell(t, .2f, 1.2f), glow = if (t in 1.2f..2f) setOf(0, 2) else emptySet())
    },
    GuidePage("Roll on or bank", "Throw the rest for more, or bank the points. A throw with nothing that scores is a farkle: the turn's points are lost.", 4.2f) { t, _ ->
        val w = minOf(size.width * .86f, size.height * 1.4f); val h = w / 1.6f; val r = Rect(size.width / 2 - w / 2, size.height / 2 - h / 2, size.width / 2 + w / 2, size.height / 2 + h / 2)
        val bust = t > 2.2f
        farkleMiniTray(r, listOf(1, 5, 3, 4, 2, 6), rail = setOf(0, 1), roll = if (bust) 1f else farkleSwell(t, .4f, 1.6f), dark = if (bust) setOf(2, 3, 4, 5) else emptySet(), seed = 8)
        if (bust) { val k = farkleSwell(t, 2.2f, 2.5f); drawCircle(Color(0xFFE5484D).copy(alpha = .25f * k), r.height * .3f, r.center - Offset(0f, r.height * .1f)) }
    },
    GuidePage("Hot dice", "Score with all six and throw all six again, keeping your points.", 3.8f) { t, _ ->
        val w = minOf(size.width * .86f, size.height * 1.4f); val h = w / 1.6f; val r = Rect(size.width / 2 - w / 2, size.height / 2 - h / 2, size.width / 2 + w / 2, size.height / 2 + h / 2)
        val again = t > 1.8f
        farkleMiniTray(r, if (again) listOf(5, 2, 1, 4, 6, 3) else listOf(1, 1, 1, 5, 5, 5), rail = if (again) emptySet() else (0..5).toSet(), roll = if (again) farkleSwell(t, 1.8f, 2.8f) else 1f, glow = if (!again && t > .8f) (0..5).toSet() else emptySet(), seed = 3)
    },
    GuidePage("First to 10,000", "When someone reaches 10,000, everyone else has one last turn.", 3.6f) { t, _ ->
        val k = farkleSwell(t, .3f, 2.6f); val y = size.height / 2; val x0 = size.width * .1f; val x1 = size.width * .9f
        drawRoundRect(Color(0xFFEFE3CF), Offset(x0, y - size.height * .03f), Size(x1 - x0, size.height * .06f), CornerRadius(size.height * .03f))
        for ((i, c) in RaceColors.take(2).withIndex()) { val p = if (i == 0) k else k * .82f; drawCircle(c, size.height * .07f, Offset(x0 + (x1 - x0) * p, y + (i - .5f) * size.height * .16f)); drawCircle(Color.White, size.height * .07f, Offset(x0 + (x1 - x0) * p, y + (i - .5f) * size.height * .16f), style = Stroke(size.height * .015f)) }
        drawLine(Color(0xFF4A2410), Offset(x1, y + size.height * .15f), Offset(x1, y - size.height * .2f), size.height * .012f); drawPath(Path().apply { moveTo(x1, y - size.height * .2f); lineTo(x1 - size.height * .12f, y - size.height * .16f); lineTo(x1, y - size.height * .12f); close() }, Color(0xFFE5484D))
    }
)
