package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlin.math.sin
import kotlin.random.Random

private val YatzyFelt = Color(0xFF1F6E55)
private val YatzyPaper = Color(0xFFFFFBF1)

@Composable
internal fun YatzyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { YatzyTable(game, state, store, mode) } }

@Composable
private fun YatzyTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<YatzyState>(store, slot, session) { it.friend == friends && it.endless == endless && it.sheets.size == it.seats.size && it.wins.size == it.seats.size && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Yatzy.new(level, Random.nextInt(1, 1_000_000), if (friends) listOf(1, 1) else listOf(1, 2), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }; var asking by remember(session) { mutableStateOf(friends && saved == null) }; var again by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed && !(asking && now.throws == 0)) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val show = remember(session) { TrayDiceShow(5) }
    LaunchedEffect(session) { show.settle(now.throws); for (i in 0..4) show.kept[i].snapTo(if (now.rolls == 0 || now.held[i]) 1f else 0f) }
    var busy by remember(session) { mutableStateOf(false) }; var chosen by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Yatzy.Move?>(null) }
    var peek by remember(session) { mutableStateOf<Int?>(null) }; var fresh by remember(session) { mutableStateOf(-1) }; var ready by remember(session) { mutableStateOf(now.over) }
    var traySpace by remember { mutableStateOf<TrayDiceSpace?>(null) }
    val person = now.person && !now.over; val strength = if (endless) now.strength else if (friends) now.strength else level
    val canRoll = person && Yatzy.canRoll(now) && !busy && !asking && !closed
    val faces = now.dice.map { if (it == 0) 1 else it }
    val lastFaces = remember(session) { mutableStateOf(List(5) { listOf(6, 6, 6, 6, 6)[it] }) }
    if (now.rolls > 0) lastFaces.value = now.dice

    fun name(s: Int) = when { !friends && now.seats[s] == 1 -> "You"; now.seats[s] == 2 && !friends -> "Computer"; now.seats[s] == 2 -> "${RaceNames[s]} (computer)"; else -> RaceNames[s] }
    fun face(s: Int) = if (now.seats[s] == 2) computerFace(strength) else if (friends) raceFace(s, 1) else 0

    fun roll() {
        if (busy || !Yatzy.canRoll(now)) return
        val throwing = (0..4).filter { now.rolls == 0 || !now.held[it] }.toSet(); val before = now
        busy = true; chosen = null; hint = null; peek = null; now = Yatzy.roll(now)
        val slow = before.person
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("yatzy_shake.wav", Random.nextInt(-2, 3), if (slow) .75f else .55f)
            if (before.rolls == 0) for (i in 0..4) launch { show.kept[i].snapTo(0f) }
            delay(160)
            show.throwDice(throwing, now.throws, if (slow) 960 else 760) { bounce -> store.playClip("yatzy_felt_${1 + (now.throws + bounce) % 3}.wav", bounce * 2, if (bounce == 0) .85f else .5f) }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (Yatzy.worth(Yatzy.YATZY, now.dice) > 0 && now.rolls > 0) traySpace?.let { sp -> sparks.burst(sp.felt.center, Color(0xFFFFD45E), sp.s, 22, 1.4f); scope.launch { word.say("Yatzy!", sp.felt.center) }; store.playClip("duel_claim.wav") }
            busy = false
        }
    }
    fun hold(i: Int, on: Boolean = !now.held[i]) {
        if (!Yatzy.canHold(now) || busy) return
        now = Yatzy.hold(now, i, on); hint = null; chosen = null
        store.playClip(if (on) "yatzy_hold.wav" else "yatzy_let.wav", i - 2, .8f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { show.slide(i, on) }
    }
    fun fill(box: Int) {
        if (!Yatzy.open(now, box) || busy) return
        val gain = Yatzy.worth(box, now.dice); val who = now.turn; val bonusBefore = Yatzy.bonus(now.sheets[who])
        now = Yatzy.score(now, box); chosen = null; hint = null; fresh = who * 100 + box; peek = null
        store.playClip("yatzy_write.wav", if (gain == 0) -4 else (gain / 8).coerceAtMost(4), .8f)
        if (gain >= 25) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (Yatzy.bonus(now.sheets[who]) > bonusBefore) { store.playClip("pawn_home.wav", 2, .7f); traySpace?.let { sp -> scope.launch { word.say("Bonus +50", sp.felt.center) } } }
        scope.launch { for (i in 0..4) launch { show.kept[i].animateTo(1f, tween(380, easing = FastOutSlowInEasing)) } }
    }
    fun start(next: YatzyState) { now = next; chosen = null; hint = null; peek = null; busy = false; ready = false; asking = false; scope.launch { show.settle(next.throws); for (i in 0..4) show.kept[i].snapTo(1f) } }

    // The computer plays one step at a time, slowly enough to follow.
    LaunchedEffect(now, busy, asking) {
        if (busy || asking || closed || now.over || now.person) return@LaunchedEffect
        delay(if (now.rolls == 0) 650 else 520)
        when (val m = Yatzy.think(now)) {
            is Yatzy.Move.Roll -> roll()
            is Yatzy.Move.Keep -> { if (m.held == now.held) roll() else { val diff = (0..4).filter { m.held[it] != now.held[it] }; for (i in diff) { hold(i, m.held[i]); delay(170) } } }
            is Yatzy.Move.Fill -> { chosen = m.box; delay(720); fill(m.box) }
        }
    }
    LaunchedEffect(now.over, busy) {
        if (!now.over || busy) { if (!now.over) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        val w = Yatzy.winner(now); delay(700)
        if (w >= 0 && (friends || w == 0)) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); traySpace?.let { sp -> repeat(3) { sparks.burst(sp.felt.center + Offset((it - 1) * sp.s * 2, 0f), RaceColors[(w + it) % 4], sp.s, 16, 1.5f) } } }
        delay(900)
        if (mode != BoardMode.LEVELS) {
            val you = if (friends) null else w == 0
            if (!friends) { now = now.copy(tally = when (you) { true -> now.tally.youWon(); false -> now.tally.theyWon(); null -> now.tally.drawn() }); if (endless) store.updateVaultBestScore(game, Yatzy.total(now.sheets[0])) }
            ready = true; return@LaunchedEffect
        }
        closed = true
        val mine = Yatzy.total(now.sheets[0]); val theirs = Yatzy.total(now.sheets[1])
        if (w == 0) store.recordVaultWin(game, mine, "You win, $mine to $theirs!", Yatzy.stars(now)) else store.recordVaultLoss(game, if (w < 0) "A tie at $mine" else "The computer wins, $theirs to $mine", "Aim for the bonus early: three of each number does it.")
    }

    val shown = peek ?: now.turn; val showSheet = now.sheets[shown]
    val previews = if (now.rolls > 0 && shown == now.turn && !now.over) (0 until 15).map { Yatzy.worth(it, now.dice) } else null
    val hintBox = (hint as? Yatzy.Move.Fill)?.box; val hintKeep = (hint as? Yatzy.Move.Keep)?.held
    val pulse = rememberPulse(hint != null)

    val tray: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m, contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val density = LocalDensity.current
            val sp = remember(w, h) { TrayDiceSpace(w.toFloat(), h.toFloat(), 5) }; SideEffect { traySpace = sp }
            val art = remember(w, h) { boardPicture(w, h, density) { drawTrayDiceArt(sp, YatzyFelt) } }
            val ink = rememberTextMeasurer(); val live by rememberUpdatedState(now); val canTap by rememberUpdatedState(person && Yatzy.canHold(now) && !busy && !asking && !closed)
            val trayRoll by rememberUpdatedState(canRoll && now.rolls == 0)
            val rollNow by rememberUpdatedState({ if (canRoll && now.rolls == 0) roll() })
            val tapHold by rememberUpdatedState({ i: Int -> hold(i) })
            val dimNow = now.rolls == 0 && !now.over
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Dice tray. " + if (trayRoll) "Tap to roll all five dice." else if (now.rolls == 0) "Not thrown yet." else "Dice show ${now.dice.joinToString(", ")}. Held: ${(0..4).filter { now.held[it] }.joinToString(", ") { "${now.dice[it]}" }.ifEmpty { "none" }}." }
                .pointerInput(sp) { awaitEachGesture {
                    val down = awaitFirstDown()
                    if (trayRoll) {
                        down.consume()
                        val up = waitForUpOrCancellation()
                        if (up != null && trayRoll) {
                            up.consume()
                            rollNow()
                        }
                        return@awaitEachGesture
                    }
                    if (!canTap) return@awaitEachGesture
                    down.consume()
                    val i = sp.dieAt(show, live.dice.map { if (it == 0) 1 else it }, down.position); if (i != null) tapHold(i) else store.playClip("board_slide.wav", 0, .25f)
                } }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.rim, sp.rim * .9f); drawImage(art)
                if (dimNow) {
                    val t = if (person) "Tap to roll" else "${name(now.turn)} to roll"
                    drawTrayLabel(ink, t, sp.free.center, sp.s * .36f, .78f, true)
                    if (mode == BoardMode.LEVELS) drawTrayLabel(ink, "Level $level · finish on top", sp.free.center + Offset(0f, sp.s * .44f), sp.s * .22f, .7f, false)
                } else if (now.rolls in 1..2 && person && (0..4).none { now.held[it] }) {
                    drawTrayLabel(ink, "Touch dice to keep them", sp.rail.center, sp.s * .24f, .55f, false)
                }
                val glow = hintKeep?.let { k -> (0..4).filter { k[it] }.toSet() } ?: emptySet()
                drawTrayDice(sp, show, if (dimNow) lastFaces.value else faces, glow, pulse(), if (dimNow) 1f else 0f, mark = if (now.rolls > 0) (0..4).filter { now.held[it] && it !in show.rolling }.toSet() else emptySet())
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
        }
    }
    val rollBar: @Composable (Modifier) -> Unit = { m ->
        val pick = chosen?.takeIf { person && Yatzy.open(now, it) }
        val label = when {
            now.over -> "Game over"; !person -> "${name(now.turn)} is playing"; pick != null -> "Score ${Yatzy.worth(pick, now.dice)} in ${if (pick == Yatzy.YATZY) "Yatzy" else Yatzy.Names[pick].lowercase()}"
            now.rolls == 0 -> "Roll"; now.rolls < 3 && Yatzy.canRoll(now) -> "Roll again"; else -> "Pick a box"
        }
        YatzyRollButton(m, label, 3 - now.rolls, pick != null || canRoll, person && !now.over) { if (pick != null) fill(pick) else if (canRoll) roll() }
    }
    val seats: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in now.seats.indices) YatzySeatChip(Modifier.weight(1f), face(s), name(s), Yatzy.total(now.sheets[s]), RaceColors[s], s == now.turn && !now.over, s == shown && now.players > 1, now.over && Yatzy.winner(now) == s) { if (now.players > 1) { store.playTap(); peek = if (s == now.turn) null else s } }
        }
    }
    val sheet: @Composable (Modifier, Dp) -> Unit = { m, row ->
        YatzySheet(m, showSheet, previews, chosen.takeIf { shown == now.turn }, hintBox, fresh - shown * 100, RaceColors[shown], if (now.players > 1) name(shown) else null, row, person && !busy && shown == now.turn) { box ->
            if (chosen == box) fill(box) else { chosen = box; hint = null; store.playClip("paper_pencil_tap.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }
    val tools: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolTile(Modifier.weight(1f), Icons.AutoMirrored.Rounded.Undo, "Undo", ready = Yatzy.canUndo(now) && !busy && !closed) { now = Yatzy.undo(now); chosen = null; hint = null; peek = null; store.playClip("eraser_swish.wav", 0, .6f); scope.launch { show.settle(now.throws); for (i in 0..4) show.kept[i].snapTo(if (now.rolls == 0 || now.held[i]) 1f else 0f) } }
            ToolTile(Modifier.weight(1f), Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = person && now.rolls > 0 && !busy) { store.playTap(); val h = Yatzy.hint(now); hint = h; now = now.copy(helps = now.helps + 1); if (h is Yatzy.Move.Fill) chosen = null }
            if (!state.dailyModeActive) { if (friends) ToolTile(Modifier.weight(1f), Icons.Rounded.Flag, "Levels") { store.playTap(); store.setFriends(game.id, false) } else ToolTile(Modifier.weight(1f), Icons.Rounded.Group, "Players") { store.playTap(); store.setFriends(game.id, true) } }
            if (friends) ToolTile(Modifier.weight(1f), Icons.Rounded.Replay, "New game") { store.playTap(); asking = true }
            else if (!state.dailyModeActive) EndlessTool(Modifier.weight(1f), store, game.id, endless) else ToolTile(Modifier.weight(1f), Icons.Rounded.Replay, "Again", ready = now.throws > 0) { store.playTap(); again = true }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f; val maxW = maxWidth
        if (wide) {
            val colW = minOf(maxWidth * .48f, 600.dp); val row = ((maxHeight - 24.dp - 64.dp - 16.dp - 36.dp) / 9.4f).coerceIn(20.dp, 50.dp)
            val trayH = minOf(maxHeight - 52.dp - 52.dp - 16.dp - 24.dp, colW / 1.75f).coerceAtLeast(90.dp)
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(colW).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                    seats(Modifier.fillMaxWidth()); tray(Modifier.fillMaxWidth().height(trayH)); rollBar(Modifier.fillMaxWidth())
                }
                Column(Modifier.width(minOf(maxW - colW - 48.dp, 600.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) { sheet(Modifier.fillMaxWidth(), row); tools(Modifier.fillMaxWidth()) }
            }
        } else {
            // Fixed parts first; the tray and the rows of the sheet share what is left.
            val fixed = 52.dp + 52.dp + 64.dp + 32.dp + 20.dp + 30.dp
            val left = maxHeight - fixed; val trayH = (left * .38f).coerceIn(118.dp, minOf(250.dp, maxWidth / 1.6f)); val row = ((left - trayH) / 9.3f).coerceIn(19.dp, 40.dp)
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                seats(Modifier.fillMaxWidth()); tray(Modifier.fillMaxWidth().height(trayH)); rollBar(Modifier.fillMaxWidth()); sheet(Modifier.fillMaxWidth(), row); tools(Modifier.fillMaxWidth())
            }
        }
        val w = Yatzy.winner(now)
        RoundCard(ready && now.over && !closed, if (w >= 0) face(w) else 0, if (w == 0 || friends) Mood.HAPPY else Mood.CALM,
            when { w < 0 -> "A tie!"; !friends && w == 0 -> "You win!"; !friends -> "The computer wins"; else -> "${name(w)} wins!" },
            now.seats.indices.joinToString("   ") { "${name(it)} ${Yatzy.total(now.sheets[it])}" }, if (friends) null else now.tally, "You" to "Computer", if (mode == BoardMode.LEVELS) "Play again" else "Next game") {
            store.playTap(); start(if (friends) Yatzy.new(level, Random.nextInt(1, 1_000_000), now.seats, false, true, now.strength, now.wins) else Yatzy.next(now, if (w < 0) null else w == 0, Random.nextInt(1, 1_000_000)))
        }
    }
    if (asking) YatzyPlayers(now.seats, Yatzy.Skills.indexOfFirst { it >= now.strength }.coerceIn(0, 2), if (now.throws > 0) ({ asking = false }) else null) { seats, skill ->
        store.playTap(); start(Yatzy.new(level, Random.nextInt(1, 1_000_000), seats, false, true, Yatzy.Skills[skill]))
    }
    if (again) AskCard("Start again?", "This game will be cleared away.", listOf("New game" to { again = false; start(Yatzy.new(level, Random.nextInt(1, 1_000_000), now.seats, endless, friends, now.strength, now.wins, now.tally)) }, "Keep playing" to { again = false })) { again = false }
}

/** A seat: face, name and points, glowing while it is their turn. Touch to look at their sheet. */
@Composable
private fun YatzySeatChip(modifier: Modifier, who: Int, name: String, total: Int, color: Color, turn: Boolean, shown: Boolean, won: Boolean, onClick: () -> Unit) {
    val glow by animateFloatAsState(if (turn) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow)); val shownTotal by animateIntAsState(total, tween(600))
    Surface(onClick = onClick, modifier = modifier.height(52.dp).semantics { contentDescription = "$name, $total points${if (turn) ", playing now" else ""}" }, shape = RoundedCornerShape(18.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = if (turn) 8.dp else 3.dp, border = BorderStroke((1.2f + 1.6f * glow).dp, lerp(if (shown) color.copy(alpha = .6f) else Look.Edge, Look.Honey, glow))) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(36.dp)) { if (glow > .01f) drawCircle(SafeBrush.radialGradient(listOf(Look.Honey.copy(alpha = .8f * glow), Color.Transparent), center, size.width * .64f), size.width * .64f); drawFace(who, center, size.width * .46f, if (won) Mood.HAPPY else Mood.CALM); drawCircle(color, size.width * .13f, Offset(size.width * .86f, size.height * .86f)); drawCircle(Color.White, size.width * .13f, Offset(size.width * .86f, size.height * .86f), style = Stroke(size.width * .04f)) }
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$shownTotal", fontSize = 19.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
    }
}

/** The big button under the tray: throw, throw again, or write the chosen box. The three dots are the throws left. */
@Composable
private fun YatzyRollButton(modifier: Modifier, label: String, left: Int, enabled: Boolean, mine: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val pulse = rememberPulse(enabled && label.startsWith("Roll"))
    Surface(onClick = onClick, enabled = enabled, interactionSource = touch, modifier = modifier.height(52.dp).pressSink(touch).semantics { contentDescription = "$label, $left throws left" }, shape = RoundedCornerShape(26.dp), color = Color.Transparent, shadowElevation = if (enabled) 8.dp else 0.dp) {
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(size.height / 2)
            val top = if (enabled) listOf(Color(0xFFFFD86B), Color(0xFFF2A93B), Color(0xFFD9822B)) else if (mine) listOf(Color(0xFFE9DCC8), Color(0xFFD7C6AE)) else listOf(Look.Cream, Look.CreamDeep)
            drawRoundRect(Brush.verticalGradient(top), cornerRadius = r)
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent), 0f, size.height * .5f), Offset(size.height * .2f, 2.dp.toPx()), Size(size.width - size.height * .4f, size.height * .42f), CornerRadius(size.height * .3f))
            if (enabled) drawRoundRect(Color.White.copy(alpha = .35f + .4f * pulse()), cornerRadius = r, style = Stroke(2.dp.toPx()))
            for (i in 0..2) { val c = Offset(size.width - size.height * (.55f + .42f * (2 - i)), size.height / 2); drawCircle(Color(0xFF5A3200).copy(alpha = .30f), size.height * .13f, c); if (i < left) drawCircle(Color.White, size.height * .10f, c) }
        }
        Box(Modifier.fillMaxSize().padding(start = 18.dp, end = 70.dp), contentAlignment = Alignment.CenterStart) {
            Text(label, color = if (enabled) Color(0xFF4A2410) else Look.InkSoft, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The score sheet: numbers on the left, the rest on the right, each box showing what the dice would bring. */
@Composable
private fun YatzySheet(modifier: Modifier, sheet: List<Int>, previews: List<Int>?, chosen: Int?, hint: Int?, fresh: Int, color: Color, owner: String?, row: Dp, live: Boolean, onPick: (Int) -> Unit) {
    val pulse = rememberPulse(hint != null || chosen != null)
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp, border = BorderStroke(1.dp, Look.Edge)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (owner != null) Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Text(if (owner == "You") "  Your sheet" else "  $owner's sheet", fontSize = 13.sp, lineHeight = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    for (b in 0..5) YatzyBoxRow(b, sheet[b], previews?.get(b), chosen == b, hint == b, fresh == b, row, live, pulse, onPick)
                    YatzyBonusRow(Yatzy.upper(sheet), row)
                    YatzyTotalRow(Yatzy.total(sheet), row * 2)
                }
                Column(Modifier.weight(1.3f)) { for (b in 6..14) YatzyBoxRow(b, sheet[b], previews?.get(b), chosen == b, hint == b, fresh == b, row, live, pulse, onPick) }
            }
        }
    }
}

@Composable
private fun YatzyBoxRow(box: Int, value: Int, preview: Int?, chosen: Boolean, hint: Boolean, fresh: Boolean, row: Dp, live: Boolean, pulse: () -> Float, onPick: (Int) -> Unit) {
    val open = value < 0 && preview != null && live
    val pop = remember { Animatable(1f) }; LaunchedEffect(fresh, value) { if (fresh && value >= 0) { pop.snapTo(1.5f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 380f)) } }
    val words = "${Yatzy.Names[box]}: " + if (value >= 0) "$value" else if (preview != null) "would score $preview" else "empty"
    Row(Modifier.fillMaxWidth().height(row).clip(RoundedCornerShape(row * .3f)).background(if (chosen) Look.Honey.copy(alpha = .55f) else Color.Transparent).then(if (open) Modifier.clickable(onClickLabel = "Score") { onPick(box) } else Modifier).semantics { contentDescription = words }.padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(minOf(row * .78f, 22.dp))) { drawYatzyIcon(box, size.minDimension) }
        val big = (row.value * .42f).coerceIn(13f, 18f)
        Text(Yatzy.Names[box], Modifier.weight(1f).padding(start = 5.dp), fontSize = big.sp, lineHeight = (big + 2).sp, fontWeight = FontWeight.Bold, color = if (value >= 0) Look.InkSoft else Look.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.width(if (row > 34.dp) 44.dp else 32.dp).height(row * .84f).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(RoundedCornerShape(row * .26f))
            .background(when { value >= 0 -> Color.Transparent; chosen -> Look.Honey; open -> Look.CreamDeep; else -> Look.CreamDeep.copy(alpha = .45f) })
            .then(if (hint) Modifier.border((2f + 1.5f * pulse()).dp, Color(0xFFFFB300), RoundedCornerShape(row * .26f)) else Modifier), contentAlignment = Alignment.Center) {
            when {
                value >= 0 -> Text("$value", fontSize = (big + 3).sp, lineHeight = (big + 5).sp, fontWeight = FontWeight.Black, color = if (value == 0) Look.InkSoft else Look.Ink, maxLines = 1)
                preview != null -> Text("$preview", fontSize = (big + 2).sp, lineHeight = (big + 4).sp, fontWeight = FontWeight.Black, color = if (chosen) Color(0xFF4A2410) else if (preview == 0) Look.InkSoft.copy(alpha = .6f) else Look.Accent, maxLines = 1)
            }
        }
    }
}

@Composable
private fun YatzyBonusRow(upper: Int, row: Dp) {
    val got = upper >= Yatzy.BONUS_AT
    Row(Modifier.fillMaxWidth().height(row).padding(horizontal = 3.dp).semantics { contentDescription = if (got) "Bonus 50 won" else "Bonus: $upper of 63" }, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(minOf(row * .78f, 22.dp))) { val r = size.minDimension / 2; val p = Path(); raceStar(p, center, r * .95f); drawPath(p, if (got) Look.Honey else Look.InkSoft.copy(alpha = .4f)); drawPath(p, Color(0xFF8A5512).copy(alpha = if (got) .8f else .3f), style = Stroke(r * .12f)) }
        Column(Modifier.weight(1f).padding(start = 5.dp)) {
            Text(if (got) "Bonus" else "Bonus $upper/63", fontSize = (row.value * .42f).coerceIn(13f, 18f).sp, lineHeight = ((row.value * .42f).coerceIn(13f, 18f) + 1).sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1)
            if (!got && row > 26.dp) GoalBar(upper / 63f, Modifier.padding(top = 2.dp, end = 4.dp))
        }
        Box(Modifier.width(if (row > 34.dp) 44.dp else 32.dp), contentAlignment = Alignment.Center) { Text(if (got) "50" else "", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Look.Leaf) }
    }
}

@Composable
private fun YatzyTotalRow(total: Int, h: Dp) {
    val shown by animateIntAsState(total, tween(700))
    Row(Modifier.fillMaxWidth().height(h).padding(top = 4.dp).clip(RoundedCornerShape(14.dp)).background(Look.CreamDeep).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Total", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Black, color = Look.InkSoft)
        Text("$shown", fontSize = if (h > 50.dp) 28.sp else 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

/** A small picture for each box: a die for the numbers, little dice in groups for the rest. */
private fun DrawScope.drawYatzyIcon(box: Int, s: Float) {
    fun cube(c: Offset, k: Float, pips: Int, tint: Color = Color(0xFFFFFBF2)) {
        val o = c - Offset(k / 2, k / 2); drawRoundRect(Color(0xFF3A2A40).copy(alpha = .35f), o + Offset(k * .06f, k * .1f), Size(k, k), CornerRadius(k * .24f))
        drawRoundRect(Brush.linearGradient(listOf(Color.White, tint, lerp(tint, Color(0xFF8E7A9A), .25f)), o, o + Offset(k, k)), o, Size(k, k), CornerRadius(k * .24f))
        drawRoundRect(Color(0xFF8E7A9A).copy(alpha = .5f), o, Size(k, k), CornerRadius(k * .24f), style = Stroke(k * .05f))
        val d = k * .27f; val pr = k * (if (pips == 1) .14f else .095f)
        val at = when (pips) { 1 -> listOf(0f to 0f); 2 -> listOf(-1f to -1f, 1f to 1f); 3 -> listOf(-1f to -1f, 0f to 0f, 1f to 1f); 4 -> listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f); 5 -> listOf(-1f to -1f, 1f to -1f, 0f to 0f, -1f to 1f, 1f to 1f); else -> listOf(-1f to -1f, 1f to -1f, -1f to 0f, 1f to 0f, -1f to 1f, 1f to 1f) }
        for ((x, y) in at) drawCircle(if (pips == 1) Color(0xFFD8315B) else Color(0xFF2A1B2E), pr, c + Offset(x * d, y * d))
    }
    val m = Offset(s / 2, s / 2)
    when (box) {
        in 0..5 -> cube(m, s * .86f, box + 1)
        Yatzy.PAIR -> { cube(m + Offset(-s * .2f, -s * .08f), s * .55f, 2); cube(m + Offset(s * .2f, s * .12f), s * .55f, 2) }
        Yatzy.TWO_PAIRS -> for (i in 0..3) cube(Offset(s * (.27f + .46f * (i % 2)), s * (.27f + .46f * (i / 2))), s * .42f, if (i < 2) 2 else 5)
        Yatzy.THREE -> for (i in 0..2) cube(Offset(s * (.25f + .25f * i), s * (.62f - .2f * (i % 2))), s * .44f, 3)
        Yatzy.FOUR -> for (i in 0..3) cube(Offset(s * (.27f + .46f * (i % 2)), s * (.27f + .46f * (i / 2))), s * .42f, 4)
        Yatzy.SMALL, Yatzy.LARGE -> { val n = if (box == Yatzy.SMALL) 4 else 5; for (i in 0 until n) { val bw = s / (n + .6f); val hgt = s * (.25f + .7f * (i + 1) / n); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7FD3B0), Color(0xFF2F9E74))), Offset(s * .06f + i * bw * 1.08f, s - hgt - s * .04f), Size(bw * .9f, hgt), CornerRadius(bw * .3f)) } }
        Yatzy.HOUSE -> { val p = Path().apply { moveTo(s * .5f, s * .08f); lineTo(s * .94f, s * .46f); lineTo(s * .06f, s * .46f); close() }; drawPath(p, Brush.verticalGradient(listOf(Color(0xFFE8546B), Color(0xFFB8304A)))); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE6B0), Color(0xFFE8B86A))), Offset(s * .16f, s * .44f), Size(s * .68f, s * .48f), CornerRadius(s * .05f)); drawRoundRect(Color(0xFF7A4A22), Offset(s * .42f, s * .62f), Size(s * .18f, s * .30f), CornerRadius(s * .04f)) }
        Yatzy.CHANCE -> { for (a in 0 until 4) rotate(a * 90f + 45f, m) { drawOval(SafeBrush.radialGradient(listOf(Color(0xFF7CD67E), Color(0xFF2E9447)), m - Offset(0f, s * .2f), s * .25f), Offset(s * .36f, s * .1f), Size(s * .28f, s * .36f)) }; drawCircle(Color(0xFF2E9447), s * .08f, m) }
        else -> { val p = Path(); raceStar(p, m, s * .48f, 5, .5f); drawPath(p, SafeBrush.radialGradient(listOf(Color(0xFFFFF1B8), Color(0xFFF2B93B), Color(0xFFC07F1B)), m - Offset(s * .1f, s * .12f), s * .55f)); drawPath(p, Color(0xFF8A5512), style = Stroke(s * .05f)) }
    }
}

/** Who plays: one to four seats, each a person or the computer, and how well the computer plays. */
@Composable
private fun YatzyPlayers(start: List<Int>, skill0: Int, onClose: (() -> Unit)?, onStart: (List<Int>, Int) -> Unit) {
    var seats by remember { mutableStateOf(List(4) { start.getOrElse(it) { 0 } }) }; var skill by remember { mutableStateOf(skill0) }; val fit = 1 in seats
    androidx.compose.ui.window.Popup(alignment = Alignment.Center, onDismissRequest = { onClose?.invoke() }, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 360.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Who is playing?", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                for (row in listOf(listOf(0, 1), listOf(2, 3))) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (s in row) {
                    val v = seats[s]; val words = listOf("Nobody", "Person", "Computer")[v]
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (v == 0) Look.CreamDeep.copy(alpha = .5f) else Look.CreamDeep).clickable(onClickLabel = "Change") { seats = seats.mapIndexed { i, x -> if (i == s) (x + 1) % 3 else x } }.padding(vertical = 9.dp).semantics { contentDescription = "${RaceNames[s]}: $words" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Canvas(Modifier.size(46.dp)) { drawCircle(RaceColors[s], size.width * .5f, alpha = if (v == 0) .35f else 1f); if (v > 0) drawFace(if (v == 1) raceFace(s, 1) else computerFace(Yatzy.Skills[skill]), center, size.width * .42f) else drawRaceSign(s, center, size.width * .20f, Color.White, .8f) }
                        Text(RaceNames[s], fontSize = 14.sp, fontWeight = FontWeight.Black); Text(words, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (v == 0) Look.InkSoft else Look.Accent)
                    }
                } }
                if (2 in seats) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(4.dp)) { for ((i, words) in listOf("Easy", "Good", "Best").withIndex()) Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (skill == i) Look.Plum else Color.Transparent).clickable { skill = i }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) { Text(words, fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (skill == i) Color.White else Look.Ink) } }
                Text(if (fit) "Touch a seat to change it. One person can play alone." else "At least one person is needed", fontSize = 13.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton("Start", Modifier.fillMaxWidth().graphicsLayer { alpha = if (fit) 1f else .45f }, height = 50.dp) { if (fit) onStart(seats.filter { it > 0 }, skill) }
                if (onClose != null) LookButton("Keep playing", Modifier.fillMaxWidth(), quiet = true, height = 44.dp) { onClose() }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.yatzyMiniTray(r: Rect, faces: List<Int>, kept: Set<Int> = emptySet(), roll: Float = 1f, glow: Set<Int> = emptySet(), seed: Int = 3) {
    val sp = TrayDiceSpace(r.width, r.height, 5); val show = TrayDiceShow(5); show.settle(seed)
    translate(r.left, r.top) { clipRect(-sp.rim, -sp.rim * 3, r.width + sp.rim * .2f, r.height + sp.rim) {
        drawBoardShadow(Rect(0f, 0f, r.width, r.height), sp.rim, sp.rim * .8f); drawTrayDiceArt(sp, YatzyFelt)
        // The cover and guide cannot run animations, so the dice are placed by hand: tumbling while [roll] < 1, kept ones on the rail.
        val spots = sp.spots(seed)
        for (i in (0..4).sortedBy { spots[it].y }) {
            val k = if (i in kept) 1f else 0f; val at = spots[i] + (sp.slot(i) - spots[i]) * k
            val t = if (i in kept) 1f else roll; val start = Offset(r.width + sp.s * (1.2f + i * .35f), r.height * (.3f + .13f * i)); val e = 1f - (1f - t) * (1f - t)
            val p = if (t >= 1f) at else start + (at - start) * e; val rest = restingDie(faces[i], ((seed * 13 + i * 37) % 23 - 11) * .09f)
            val look = if (t >= 1f) rest else DieLook(restingDie(1 + (i + (t * 11).toInt()) % 6, t * 7f + i).turn, (1 - t) * 1.1f)
            if (i in glow) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFC93C).copy(alpha = .5f), Color.Transparent), p, sp.s), sp.s, p)
            if (i in kept) drawCircle(Color(0xFFFFE27A), sp.s * .80f, p + Offset(0f, sp.s * .06f), style = Stroke(sp.s * .07f))
            drawDie(p, sp.s, look, Color(0xFFFFFBF2), Color(0xFF22202C))
        }
    } }
}

internal val YatzyCover: DrawScope.(TextMeasurer) -> Unit = {
    val w = minOf(size.width, size.height * 1.3f) * .84f; val h = w * .62f; val r = Rect(size.width / 2 - w / 2, size.height / 2 - h / 2, size.width / 2 + w / 2, size.height / 2 + h / 2)
    // A score pad leaning behind the tray.
    rotate(-8f, Offset(r.right - w * .1f, r.top)) { val pad = Rect(r.right - w * .42f, r.top - h * .22f, r.right + w * .02f, r.top + h * .5f); drawRoundRect(Color.Black.copy(alpha = .18f), pad.topLeft + Offset(6f, 8f), pad.size, CornerRadius(w * .03f)); drawRoundRect(YatzyPaper, pad.topLeft, pad.size, CornerRadius(w * .03f)); for (i in 1..6) drawLine(Color(0xFFB9C9E8), Offset(pad.left + w * .03f, pad.top + i * h * .1f), Offset(pad.right - w * .03f, pad.top + i * h * .1f), w * .004f); drawLine(Color(0xFFE8546B).copy(alpha = .6f), Offset(pad.left + w * .12f, pad.top), Offset(pad.left + w * .12f, pad.bottom), w * .004f) }
    yatzyMiniTray(r, listOf(6, 6, 6, 6, 6), seed = 11)
}

private fun yatzySwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.yatzyPageTray(): Rect { val w = minOf(size.width * .9f, size.height * 1.45f); val h = w * .6f; return Rect(size.width / 2 - w / 2, size.height / 2 - h / 2, size.width / 2 + w / 2, size.height / 2 + h / 2) }

internal val YatzyGuide = listOf(
    GuidePage("Three throws a turn", "Throw all five dice, then up to two more times.", 3.4f) { t, _ ->
        val r = yatzyPageTray(); val k = yatzySwell(t, .3f, 1.3f); yatzyMiniTray(r, listOf(3, 5, 3, 1, 6), roll = k, seed = 21)
        drawFinger(Offset(r.center.x, r.bottom + r.height * .02f), r.height * .22f, 1f - yatzySwell(t, .4f, .8f), pressed = t < .4f)
    },
    GuidePage("Keep what you like", "Touch dice to keep them on the rail. The rest are thrown again.", 4f) { t, _ ->
        val r = yatzyPageTray(); val kept = buildSet { if (t > .8f) add(0); if (t > 1.5f) add(2) }; val k = yatzySwell(t, 2.3f, 3.2f)
        yatzyMiniTray(r, if (t > 2.3f) listOf(3, 3, 3, 4, 3) else listOf(3, 5, 3, 1, 6), kept, if (t > 2.3f) k else 1f, seed = if (t > 2.3f) 22 else 21)
        val sp = TrayDiceSpace(r.width, r.height, 5); val target = when { t < .8f -> sp.spots(21)[0]; t < 1.5f -> sp.spots(21)[2]; else -> Offset(r.width / 2, r.height * 1.02f) }
        drawFinger(r.topLeft + target + Offset(0f, sp.s * .3f), sp.s * 1.3f, if (t < 2.2f) 1f else 0f, pressed = t in .6f..0.85f || t in 1.3f..1.55f)
    },
    GuidePage("Fill one box", "Each box shows what your dice would bring. Pick one; every box is used once.", 4f) { t, ink ->
        val w = minOf(size.width * .84f, size.height * 1.5f); val rh = minOf(size.height * .2f, w * .2f); val o = Offset(size.width / 2 - w / 2, size.height / 2 - rh * 1.65f)
        val rows = listOf(Yatzy.THREE to 12, Yatzy.HOUSE to 18, Yatzy.CHANCE to 18); val pick = if (t > 1.6f) 1 else -1
        rows.forEachIndexed { i, (b, v) ->
            val y = o.y + i * rh * 1.15f; val on = i == 1 && t > 1.0f
            drawRoundRect(if (on) Color(0xFFFFE08A) else YatzyPaper, Offset(o.x, y), Size(w, rh), CornerRadius(rh * .3f)); drawRoundRect(Color(0xFFD9C2BE), Offset(o.x, y), Size(w, rh), CornerRadius(rh * .3f), style = Stroke(2f))
            translate(o.x + rh * .2f, y + rh * .2f) { drawYatzyIcon(b, rh * .6f) }
            val name = ink.measure(Yatzy.Names[b], TextStyle(Color(0xFF3F1B45), fontSize = (rh * .32f / density / fontScale).sp, fontWeight = FontWeight.Bold)); drawText(name, topLeft = Offset(o.x + rh, y + rh / 2 - name.size.height / 2f))
            val num = ink.measure("$v", TextStyle(if (pick == i) Color(0xFF3F1B45) else Color(0xFF7A3E8E), fontSize = (rh * (if (pick == i) .46f else .38f) / density / fontScale).sp, fontWeight = FontWeight.Black)); drawText(num, topLeft = Offset(o.x + w - rh * .5f - num.size.width / 2f, y + rh / 2 - num.size.height / 2f), alpha = if (pick == i || pick < 0) 1f else .5f)
        }
        drawFinger(Offset(o.x + w - rh * .5f, o.y + rh * 1.15f + rh * .7f), rh * 1.1f, 1f - yatzySwell(t, 2.4f, 2.8f), pressed = t in 1.0f..2.2f)
    },
    GuidePage("Bonus and Yatzy", "Score 63 in the numbers for 50 more. Five alike is a Yatzy: 50 points.", 4f) { t, _ ->
        val r = yatzyPageTray(); yatzyMiniTray(r, listOf(5, 5, 5, 5, 5), roll = yatzySwell(t, .2f, 1.1f), glow = if (t > 1.2f) (0..4).toSet() else emptySet(), seed = 31)
        if (t > 1.2f) { val k = yatzySwell(t, 1.2f, 1.6f); for (i in 0 until 10) { val a = i * .628f + t * .4f; val d = r.height * (.30f + .12f * k); val p = r.center + Offset(kotlin.math.cos(a) * d * 1.5f, kotlin.math.sin(a) * d); drawCircle(Color(0xFFFFE27A), r.height * .018f * (1f + sin(t * 7f + i)), p, alpha = k) } }
    }
)
