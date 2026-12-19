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
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.Impostor
import com.topgames.core.games.ImpostorState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Impostor: a little theatre stage where animal friends sit for a party game. Pass the phone, peek at your card,
// say one clue each aloud, then vote for the one who is bluffing.

@Composable
internal fun ImpostorGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("party") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<ImpostorState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.players in Impostor.MIN..Impostor.MAX && it.scores.size == it.players && !(it.phase != Impostor.SETUP && it.word.isEmpty()) }
        PreparePuzzle(session, saved, {
            val cats = Impostor.categories()
            Impostor.party(level, endless, prefs.number("players", 4), prefs.number("impostors", 1), cats.getOrNull(prefs.number("category", -1))?.name ?: "Any", Impostor.Timers.getOrElse(prefs.number("timer", 0)) { 0 }, Random.nextInt(1, Int.MAX_VALUE)).let { party ->
                if (endless) party else party.copy(rounds = prefs.number("rounds", party.rounds).coerceIn(1, 7))
            }
        }) { first -> ImpostorTable(game, state, store, prefs, endless, first) }
    }
}

@Composable
private fun ImpostorTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: ImpostorState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var peek by remember(session) { mutableStateOf(false) }; var peeked by remember(session) { mutableStateOf(false) }
    var pick by remember(session) { mutableStateOf(-1) }; var left by remember(session) { mutableStateOf(0) }
    var finished by remember(session) { mutableStateOf(false) }
    val flip = remember(session, now.round, now.viewer, now.phase) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val enter = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(900)); glow.animateTo(0f, tween(900)) } }
    LaunchedEffect(now.phase, now.viewer, now.round) { enter.snapTo(0f); enter.animateTo(1f, spring(dampingRatio = .7f, stiffness = 300f)) }
    LaunchedEffect(peek, flip) {
        if (!peek) {
            flip.snapTo(0f)
            return@LaunchedEffect
        }
        store.playClip("impostor_peek.wav", gain = .6f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        flip.animateTo(1f, tween(240))
        // Do not enable passing on a tap that never exposed a legible card.
        delay(80)
        if (peek) peeked = true
    }
    // The clue round's clock, when the party uses one.
    LaunchedEffect(now.phase, now.round) {
        if (now.phase != Impostor.CLUES || now.timer <= 0) { left = 0; return@LaunchedEffect }
        left = now.timer
        while (left > 0) { delay(1000); left--; if (left in 1..5) store.playClip("wheel_tick.wav", gain = .5f) }
        store.playClip("shop_bell.wav", gain = .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun change(s: ImpostorState) { now = s; pick = -1; peek = false; peeked = false }
    fun deal() { change(Impostor.deal(now)); store.playClip("card_shuffle_riffle.wav", gain = .5f); scope.launch { for (k in 0 until 3) { delay(120); store.playClip("card_deal_slide_0${k + 1}.wav", gain = .45f) } } }
    fun reveal(s: ImpostorState) {
        change(s); store.playClip("impostor_drum.wav", gain = .55f)
        scope.launch {
            delay(720)
            if (s.phase == Impostor.GUESS) store.playClip("crowd_ooh.wav", gain = .45f)
            else if (Impostor.crewWon(s)) { store.playClip("crowd_cheer.wav", gain = .45f) } else store.playClip("crowd_puff.wav", gain = .45f)
        }
    }
    fun finish() {
        if (finished) return
        finished = true; now = now.copy(settled = true)
        scope.launch {
            cheer = Impostor.praise(now); store.playClip("crowd_cheer.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(1300); kept = false; store.recordVaultWin(game, now.scores.maxOrNull()?.times(10) ?: 0, "Party over!", 3)
        }
    }
    fun go() {
        val s = now
        when (s.phase) {
            Impostor.SETUP -> deal()
            Impostor.PASS -> if (peeked && !peek) { change(Impostor.seen(s)); store.playClip("word_card_drop.wav", gain = .45f) }
            Impostor.CLUES -> { change(Impostor.toVote(s)); store.playTap() }
            Impostor.VOTE -> if (pick >= 0) reveal(Impostor.vote(s, pick))
            Impostor.TALLY -> if (Impostor.done(s)) finish() else { if (endless) store.updateVaultBestScore(game, s.round); deal() }
        }
    }
    fun newParty() { change(Impostor.party(now.level, endless, now.players, now.impostors, now.pick, now.timer, Random.nextInt(1, Int.MAX_VALUE)).copy(rounds = now.rounds)); store.playTap() }
    fun setPlayers(n: Int) { if (n !in Impostor.MIN..Impostor.MAX || n == now.players) return; now = Impostor.settings(now, players = n); prefs.set("players", n); store.playClip("sugar_pop_${(n % 8) + 1}.wav", gain = .45f) }

    PuzzleRoom({ k, _ ->
        when {
            options -> false
            k == Key.Spacebar && now.phase == Impostor.PASS -> { peek = !peek; true }
            k == Key.Enter || k == Key.NumPadEnter -> { go(); true }
            k in listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine, Key.Zero) -> {
                val i = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine, Key.Zero).indexOf(k)
                if (now.phase == Impostor.VOTE && i < now.players) { pick = i; store.playTap() }
                if (now.phase == Impostor.GUESS) Impostor.choices(now).getOrNull(i)?.let { reveal(Impostor.guess(now, it)) }
                true
            }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { wide -> if (wide) 1.12f else .74f }, side = if (low) 330.dp else 370.dp,
            top = { m, _ ->
                val s = now
                val title = if (endless) "Endless party  ·  ${s.players} players" else "Party ${s.level}  ·  ${s.players} players"
                val value = when (s.phase) {
                    Impostor.SETUP -> "Who is playing?"
                    Impostor.PASS -> "Round ${s.round + 1}  ·  pass the phone"
                    Impostor.CLUES -> "One clue each, out loud"
                    Impostor.VOTE -> "Who is the impostor?"
                    Impostor.GUESS -> "One last chance"
                    else -> if (Impostor.done(s)) Impostor.praise(s) else "Round ${s.round} scores"
                }
                val progress = if (endless) null else (s.round + if (s.phase == Impostor.TALLY) 0 else 0).toFloat() / s.rounds.coerceAtLeast(1)
                PuzzleTop(m, title, value, progress, if (s.phase == Impostor.SETUP || s.phase == Impostor.TALLY) ({ options = true; store.playTap() }) else null)
            },
            tools = { m, wide -> ImpostorTools(m, wide, low, now, endless, store, game.id, peeked && !peek, pick, ::go, ::newParty, ::setPlayers) { now = Impostor.settings(now, impostors = it); prefs.set("impostors", it); store.playTap() } }
        ) { wide ->
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) { drawImpostorStage(Look.dark, glow.value) }
                val s = now
                Box(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp).graphicsLayer { alpha = enter.value.coerceIn(0f, 1f); translationY = (1f - enter.value) * 24f }) {
                    when (s.phase) {
                        Impostor.SETUP -> ImpostorSeats(s, Modifier.fillMaxSize(), glow.value, title = if (endless) "Endless party" else "Party ${s.level}", note = "Pass the phone round. Everyone sees the secret word, except the impostor.")
                        Impostor.PASS -> ImpostorPass(s, if (peek && !options) flip.value else 0f, peeked, Modifier.fillMaxSize()) { peek = it }
                        Impostor.CLUES -> ImpostorClues(s, left, glow.value, Modifier.fillMaxSize())
                        Impostor.VOTE -> ImpostorVote(s, pick, Modifier.fillMaxSize()) { pick = it; store.playClip("word_card_pick.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        Impostor.GUESS -> ImpostorGuess(s, Modifier.fillMaxSize()) { w -> reveal(Impostor.guess(s, w)) }
                        else -> ImpostorTally(s, glow.value, Modifier.fillMaxSize())
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Party options", { options = false }) {
            val cats = Impostor.categories(); val names = listOf("Any") + cats.map { it.name }
            if (!endless && now.phase == Impostor.SETUP) {
                val lengths = listOf(1, 3, 4, 5, 7)
                ChoiceRow("Rounds", "Choose the length before dealing", lengths.map(Int::toString),
                    lengths.indexOf(now.rounds).coerceAtLeast(0)) { index ->
                    now = now.copy(rounds = lengths[index])
                    prefs.set("rounds", lengths[index])
                }
            }
            ChoiceRow("Words from", "Used from the next round", names, names.indexOf(now.pick).coerceAtLeast(0)) { i ->
                now = Impostor.settings(now, pick = names[i]); prefs.set("category", cats.indexOfFirst { it.name == names[i] })
            }
            ChoiceRow("Clue timer", "A clock for talking it over", Impostor.Timers.map { if (it == 0) "Off" else if (it % 60 == 0) "${it / 60} min" else "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }, Impostor.Timers.indexOf(now.timer).coerceAtLeast(0)) { i ->
                now = Impostor.settings(now, timer = Impostor.Timers[i]); prefs.set("timer", i)
            }
            Text("Scores: catching the impostor gives everyone else one point. An impostor who slips by, or who names the word after being caught, scores two.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(4.dp))
        }
    }
}

// ==================== TOOLS ====================

@Composable
private fun ImpostorTools(m: Modifier, wide: Boolean, low: Boolean, s: ImpostorState, endless: Boolean, store: TopGamesStore, id: String, passReady: Boolean, pick: Int, go: () -> Unit, newParty: () -> Unit, players: (Int) -> Unit, impostors: (Int) -> Unit) {
    Column(m, verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
        if (s.phase == Impostor.SETUP) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = if (low) 6.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(if (low) 4.dp else 8.dp)) {
                    ImpostorStepper("Players", s.players, s.players > Impostor.MIN, s.players < Impostor.MAX, { players(s.players - 1) }, { players(s.players + 1) })
                    if (s.players >= 6) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Impostors", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        for (n in 1..2) { LookChip("$n", s.impostors == n, Modifier.padding(start = 6.dp)) { impostors(n) } }
                    }
                }
            }
        }
        val label = when (s.phase) {
            Impostor.SETUP -> if (endless) "Deal the cards" else "Deal cards  ·  ${s.rounds} " + if (s.rounds == 1) "round" else "rounds"
            Impostor.PASS -> if (s.viewer + 1 < s.players) "Done, pass to ${Impostor.name(s.viewer + 1)}" else "Everyone has looked"
            Impostor.CLUES -> "Ready to vote"
            Impostor.VOTE -> if (pick >= 0) "Reveal ${Impostor.name(pick)}" else "Tap who you pick"
            Impostor.GUESS -> "Tap a word"
            else -> if (Impostor.done(s)) "Finish the party" else "Next round"
        }
        val ready = when (s.phase) { Impostor.PASS -> passReady; Impostor.VOTE -> pick >= 0; Impostor.GUESS -> false; else -> true }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).graphicsLayer { alpha = if (ready) 1f else .5f }) { LookButton(label, Modifier.fillMaxWidth(), height = if (low) 48.dp else 58.dp) { if (ready) go() } }
            if (s.phase == Impostor.SETUP || (s.phase == Impostor.TALLY && endless)) {
                if (s.phase == Impostor.TALLY) LookButton("New", quiet = true, height = if (low) 48.dp else 58.dp) { newParty() }
                RoundTool(endlessTool(store, id, endless, true))
            }
        }
    }
}

@Composable
private fun ImpostorStepper(label: String, value: Int, less: Boolean, more: Boolean, onLess: () -> Unit, onMore: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    for ((on, icon, act, name) in listOf(Quad(less, Icons.Rounded.Remove, onLess, "Fewer"), Quad(more, Icons.Rounded.Add, onMore, "More"))) {
        if (icon == Icons.Rounded.Add) Text("$value", Modifier.width(44.dp), fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Surface(onClick = act, enabled = on, modifier = Modifier.size(44.dp).semantics { contentDescription = "$name ${label.lowercase()}" }, shape = CircleShape, color = if (on) Look.Plum else Look.CreamDeep, contentColor = if (on) Color.White else Look.InkSoft) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp)) }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

// ==================== PHASES ====================

/** Seats as shares of the area under the notes: one row for up to four, two rows above that. */
private fun impostorSeats(n: Int): List<Offset> {
    val back = (n + 1) / 2; val front = n - back
    fun row(k: Int, y: Float, spread: Float) = List(k) { i -> Offset(.5f + (if (k == 1) 0f else (i / (k - 1f) - .5f) * spread), y) }
    return if (n <= 4) row(n, .5f, minOf(.72f, .24f * (n - 1))) else row(back, .3f, minOf(.78f, .19f * (back - 1))) + row(front, .74f, minOf(.72f, .19f * (front - 1)))
}

/** The size of one player on the stage. */
private fun impostorSeatSize(n: Int, w: Float, h: Float): Float {
    // Neighbours sit .19 to .24 of the width apart, so a player is a little under half that across.
    val across = if (n <= 4) w * .1f else w * minOf(.08f, .7f / ((n + 1) / 2) / 2.3f)
    return minOf(across, h * (if (n <= 4) .2f else .11f))
}

@Composable
private fun ImpostorSeats(s: ImpostorState, m: Modifier, glow: Float, title: String, note: String) = Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    ImpostorBanner(title)
    ImpostorNote(note)
    val seats = impostorSeats(s.players); val ink = rememberPuzzleInk()
    Canvas(Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = "${s.players} players: " + (0 until s.players).joinToString(", ") { Impostor.name(it) } }) {
        val r = impostorSeatSize(s.players, size.width, size.height)
        for ((i, p) in seats.withIndex()) { val c = Offset(p.x * size.width, p.y * size.height); drawImpostorSpot(c, r, .5f); drawImpostorAnimal(c, r, i, pose = if (i % 3 == (glow * 3).toInt() % 3) 1 else 0, bob = sin((glow + i * .3f) * PI.toFloat())); drawImpostorName(ink, c + Offset(0f, r * 1.45f), r, i) }
    }
}

@Composable
private fun ImpostorBanner(text: String) = Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFFFD36B), contentColor = Color(0xFF4A2A00), shadowElevation = 4.dp, border = BorderStroke(2.dp, Color(0xFFB98A1E))) {
    Text(text, Modifier.padding(horizontal = 18.dp, vertical = 5.dp), fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1)
}

@Composable
private fun ImpostorNote(text: String, modifier: Modifier = Modifier) = Surface(modifier, shape = RoundedCornerShape(16.dp), color = Look.Cream.copy(alpha = .94f), contentColor = Look.Ink, shadowElevation = 3.dp) {
    Text(text, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
}

@Composable
private fun ImpostorPass(s: ImpostorState, flip: Float, peeked: Boolean, m: Modifier, onPeek: (Boolean) -> Unit) = BoxWithConstraints(m) {
    val who = s.viewer; val bad = Impostor.isImpostor(s, who); val bw = maxWidth; val bh = maxHeight
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.size(64.dp)) { drawImpostorAnimal(center, size.minDimension * .4f, who, pose = if (peeked) 1 else 0, bob = 0f) }
            Column {
                Text("${Impostor.name(who)}'s turn", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text(if (flip > 0f) "Hide the card before passing." else if (peeked) "Got it? Pass the phone on." else "Everyone else, look away!", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFE6B0))
            }
        }
        Spacer(Modifier.height(8.dp))
        val cardW = minOf(bw * .74f, (bh - 110.dp) * .72f)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(cardW, cardW / .72f).graphicsLayer { rotationY = flip * 180f; cameraDistance = 14f * density }
                .semantics { contentDescription = if (flip > .5f) (if (bad) "You are the impostor. The category is ${s.category}." else "The secret word is ${s.word}. The category is ${s.category}.") else "Card face down. Press and hold to look." }
                .pointerInput(s.viewer, s.round) { awaitEachGesture { awaitFirstDown().consume(); onPeek(true); try { waitForUpOrCancellation() } finally { onPeek(false) } } }) {
                if (flip < .5f) ImpostorCardBack(Modifier.fillMaxSize(), peeked)
                else Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { ImpostorCardFace(s, bad, Modifier.fillMaxSize()) }
            }
        }
    }
}

@Composable
private fun ImpostorCardBack(m: Modifier, peeked: Boolean) = Box(m) {
    Canvas(Modifier.fillMaxSize()) {
        val r = CornerRadius(size.width * .08f)
        drawRoundRect(Color.Black.copy(alpha = .3f), Offset(size.width * .02f, size.height * .025f), size, r)
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFF5B3FA8), Color(0xFF34216E)), Offset.Zero, Offset(size.width, size.height)), size = size, cornerRadius = r)
        val inset = size.width * .06f
        drawRoundRect(Color(0xFFFFD36B), Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), CornerRadius(size.width * .05f), style = Stroke(size.width * .012f))
        // A pattern of little question marks and stars.
        for (y in 0 until 7) for (x in 0 until 5) { val p = Offset(size.width * (.14f + x * .18f + (y % 2) * .09f), size.height * (.1f + y * .135f)); if (p.x < size.width * .9f) drawCircle(Color.White.copy(alpha = .08f), size.width * .045f, p) }
        drawCircle(Color(0xFFFFD36B).copy(alpha = .25f), size.width * .26f, center)
        drawCircle(Color(0xFFFFD36B), size.width * .2f, center)
        drawImpostorMask(center, size.width * .17f, Color(0xFF34216E))
    }
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (peeked) "Hold to look again" else "Press and hold", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
        Text("to see your card", color = Color(0xFFE6D8FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ImpostorCardFace(s: ImpostorState, bad: Boolean, m: Modifier) = Surface(m, shape = RoundedCornerShape(20.dp), color = if (bad) Color(0xFF2B1B3D) else Color(0xFFFFF7E6), border = BorderStroke(3.dp, Color(0xFFFFD36B)), shadowElevation = 6.dp) {
    Column(Modifier.fillMaxSize().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (bad) {
            Canvas(Modifier.size(60.dp)) { drawImpostorMask(center, size.width * .42f, Color(0xFFFF6F8E)) }
            Spacer(Modifier.height(4.dp))
            Text("You are the impostor", color = Color(0xFFFF9BB0), fontSize = 20.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, lineHeight = 26.sp)
            Spacer(Modifier.height(6.dp))
            Text("The category is", color = Color(0xFFD9C9F2), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(s.category, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, lineHeight = 24.sp)
            Spacer(Modifier.height(6.dp))
            Text("Listen to the clues and blend in.", color = Color(0xFFD9C9F2), fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
        } else {
            Text(s.category.uppercase(), color = Color(0xFF9A6A2A), fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("The secret word is", color = Color(0xFF6B5A4A), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            var big by remember(s.word) { mutableStateOf(34) }
            Text(s.word.replaceFirstChar { it.uppercase() }, color = Color(0xFF3A2A6E), fontSize = big.sp, lineHeight = (big + 4).sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, onTextLayout = { if (it.hasVisualOverflow && big > 20) big -= 3 })
            Spacer(Modifier.height(10.dp))
            Text("Give a clue that shows you know it, without giving it away.", color = Color(0xFF6B5A4A), fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun ImpostorClues(s: ImpostorState, left: Int, glow: Float, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    ImpostorBanner("${Impostor.name(s.first)} starts")
    ImpostorNote("Going round, each player says one word or short clue aloud. Then talk it over: who sounds unsure?")
    val seats = impostorSeats(s.players); val ink = rememberPuzzleInk()
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val bw = maxWidth; val bh = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val r = impostorSeatSize(s.players, size.width, size.height)
            for ((i, p) in seats.withIndex()) {
                val c = Offset(p.x * size.width, p.y * size.height); val on = i == s.first
                drawImpostorSpot(c, r, if (on) .85f + .15f * glow else .35f)
                drawImpostorAnimal(c, r * (if (on) 1.1f else 1f), i, pose = if (on) 1 else 0, bob = if (on) sin(glow * PI.toFloat()) else 0f)
                drawImpostorName(ink, c + Offset(0f, r * 1.45f), r, i)
                if (on) drawImpostorBubble(c + Offset(r * .95f, -r * 1.05f), r * .45f)
            }
            if (s.timer > 0) {
                val rr = minOf(size.width, size.height) * .1f; val c = Offset(size.width - rr * 1.2f, rr * 1.15f)
                drawCircle(Color.Black.copy(alpha = .35f), rr * 1.12f, c)
                drawCircle(Color(0xFFFFF7E6), rr, c)
                val k = left / s.timer.toFloat()
                drawArc(if (left in 1..10) Color(0xFFE5484D) else Color(0xFF6B4FC8), -90f, 360f * k, false, c - Offset(rr * .78f, rr * .78f), Size(rr * 1.56f, rr * 1.56f), style = Stroke(rr * .2f, cap = StrokeCap.Round))
            }
        }
        if (s.timer > 0) {
            val rr = minOf(bw, bh) * .1f
            Text(if (left > 0) "${left / 60}:${(left % 60).toString().padStart(2, '0')}" else "Vote!", Modifier.offset(bw - rr * 2.2f, rr * 1.15f - 10.dp).width(rr * 2), color = Color(0xFF3A2A6E), fontSize = 15.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ImpostorVote(s: ImpostorState, pick: Int, m: Modifier, onPick: (Int) -> Unit) = Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ImpostorBanner("Vote together")
    ImpostorNote("Agree on one player, then tap them.")
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val cols = if (s.players <= 4) 2 else if (s.players <= 9) 3 else 4
        val rows = (s.players + cols - 1) / cols
        val cell: Dp = minOf((maxWidth - 8.dp * (cols - 1)) / cols, (maxHeight - 8.dp * (rows - 1)) / rows)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            (0 until s.players).chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in row) {
                        val on = pick == i; val lift by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .5f, stiffness = 500f))
                        Surface(onClick = { onPick(i) }, modifier = Modifier.size(cell, cell * .92f).graphicsLayer { scaleX = 1f + lift * .06f; scaleY = 1f + lift * .06f }.semantics { contentDescription = "Vote for ${Impostor.name(i)}" },
                            shape = RoundedCornerShape(20.dp), color = if (on) Color(0xFFFFE08A) else Look.Cream, border = BorderStroke(if (on) 3.dp else 1.dp, if (on) Color(0xFFE5484D) else Look.Edge), shadowElevation = if (on) 8.dp else 3.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Canvas(Modifier.size(cell * .58f)) { drawImpostorAnimal(center, size.minDimension * .4f, i, pose = if (on) 2 else 0, bob = 0f); if (on) drawImpostorPoint(Offset(size.width * .9f, size.height * .1f), size.minDimension * .2f) }
                                Text(Impostor.name(i), color = Look.Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImpostorGuess(s: ImpostorState, m: Modifier, onGuess: (String) -> Unit) = Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Canvas(Modifier.size(96.dp)) { drawImpostorAnimal(center, size.minDimension * .4f, s.accused, pose = 2, bob = 0f); drawImpostorMask(center - Offset(0f, size.height * .08f), size.width * .3f, Color(0xFF2B1B3D), alpha = .92f) }
    ImpostorBanner("Caught! ${Impostor.name(s.accused)} is ${if (s.bad.size > 1) "an" else "the"} impostor")
    ImpostorNote("${Impostor.name(s.accused)}, name the secret word to steal the round. The category is ${s.category}.")
    val words = Impostor.choices(s)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        words.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { w ->
            Surface(onClick = { onGuess(w) }, modifier = Modifier.width(150.dp).height(48.dp), shape = RoundedCornerShape(16.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 3.dp, border = BorderStroke(1.dp, Look.Edge)) {
                Box(contentAlignment = Alignment.Center) { Text(w.replaceFirstChar { it.uppercase() }, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1) }
            }
        } } }
    }
}

@Composable
private fun ImpostorTally(s: ImpostorState, glow: Float, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val crew = Impostor.crewWon(s)
    ImpostorBanner(if (crew) "The crew wins the round" else if (s.bad.size > 1) "The impostors win the round" else "The impostor wins the round")
    Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFFFFF7E6), contentColor = Color(0xFF3A2A6E), shadowElevation = 4.dp, border = BorderStroke(2.dp, Color(0xFFFFD36B))) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column { Text(s.category.uppercase(), color = Color(0xFF9A6A2A), fontSize = 13.sp, fontWeight = FontWeight.Black); Text(s.word.replaceFirstChar { it.uppercase() }, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 1) }
        }
    }
    ImpostorNote(Impostor.outcome(s))
    // Scores, best first, with the impostors in masks.
    val order = s.scores.indices.sortedByDescending { s.scores[it] }; val top = s.scores.maxOrNull() ?: 0
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val cols = if (s.players <= 5) 1 else 2; val rows = (s.players + cols - 1) / cols; val h = minOf(46.dp, (maxHeight - 4.dp * rows) / rows)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            order.chunked(rows).forEach { part -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { part.forEach { i ->
                val bad = i in s.bad
                Surface(Modifier.fillMaxWidth().height(h), shape = RoundedCornerShape(14.dp), color = if (s.scores[i] == top && top > 0) Color(0xFFFFE9A8) else Look.Cream, contentColor = if (s.scores[i] == top && top > 0) Color(0xFF3A2A6E) else Look.Ink, shadowElevation = 2.dp) {
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Canvas(Modifier.size(h - 6.dp)) { drawImpostorAnimal(center, size.minDimension * .42f, i, pose = if (bad != crew) 1 else 0, bob = 0f); if (bad) drawImpostorMask(center - Offset(0f, size.height * .08f), size.width * .3f, Color(0xFF2B1B3D), alpha = .9f) }
                        Text(Impostor.name(i), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${s.scores[i]}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Look.Accent)
                    }
                }
            } } }
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawImpostorStage(dark: Boolean, glow: Float) {
    val w = size.width; val h = size.height; val r = CornerRadius(w * .06f)
    drawRoundRect(Color.Black.copy(alpha = .3f), Offset(0f, h * .012f), size, r)
    // Back wall in deep plum, the floor in warm wood.
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1C1233), Color(0xFF2A1A47)) else listOf(Color(0xFF3B2466), Color(0xFF55337F))), size = size, cornerRadius = r)
    val floorTop = h * .58f
    val floor = Path().apply { moveTo(w * .02f, h); lineTo(w * .98f, h); lineTo(w * .9f, floorTop); lineTo(w * .1f, floorTop); close() }
    drawPath(floor, Brush.verticalGradient(listOf(Color(0xFF8A5530), Color(0xFFC9884F)), floorTop, h))
    for (k in 1..6) { val y = floorTop + (h - floorTop) * (k / 6f).let { it * it }; drawLine(Color(0xFF5E3418).copy(alpha = .35f), Offset(w * (.1f - .08f * k / 6f), y), Offset(w * (.9f + .08f * k / 6f), y), h * .003f) }
    // Light from above.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF2C4).copy(alpha = .28f + .06f * glow), Color.Transparent), Offset(w * .5f, h * .62f), w * .55f), w * .55f, Offset(w * .5f, h * .62f))
    // Velvet curtains with folds, tied back.
    val red = if (dark) Color(0xFF8E1F3A) else Color(0xFFB8283F)
    for (side in listOf(-1f, 1f)) {
        val x0 = if (side < 0) 0f else w; val inner = w * .17f
        val p = Path().apply { moveTo(x0, 0f); lineTo(x0 - side * inner * 1.25f, 0f); cubicTo(x0 - side * inner * .9f, h * .3f, x0 - side * inner * .35f, h * .45f, x0 - side * inner * .55f, h * .62f); cubicTo(x0 - side * inner * .8f, h * .8f, x0 - side * inner * .9f, h * .92f, x0 - side * inner, h); lineTo(x0, h); close() }
        drawPath(p, Brush.horizontalGradient(listOf(lerp(red, Color.Black, .25f), red, lerp(red, Color.White, .12f), red, lerp(red, Color.Black, .3f)), x0 - side * inner * 1.2f, x0))
        for (k in 1..3) drawLine(Color.Black.copy(alpha = .16f), Offset(x0 - side * inner * k * .3f, 0f), Offset(x0 - side * inner * (k * .2f + .1f), h * .6f), w * .006f)
        drawCircle(Color(0xFFFFC94A), w * .018f, Offset(x0 - side * inner * .5f, h * .6f))
    }
    // The valance along the top with gold fringe.
    val top = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * .07f); for (k in 8 downTo 0) { val x = w * k / 8f; quadraticTo(x + w / 16f, h * .11f, x, h * .07f) }; close() }
    drawPath(top, Brush.verticalGradient(listOf(lerp(red, Color.Black, .3f), red), 0f, h * .1f))
    for (k in 0 until 8) drawCircle(Color(0xFFFFC94A), w * .008f, Offset(w * (k + .5f) / 8f, h * .105f))
}

/** A soft round light on the floor under a player. */
private fun DrawScope.drawImpostorSpot(c: Offset, r: Float, k: Float) {
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0B8).copy(alpha = .55f * k), Color.Transparent), c + Offset(0f, r * .95f), r * 1.6f), Offset(c.x - r * 1.6f, c.y + r * .55f), Size(r * 3.2f, r * .8f))
}

private fun DrawScope.drawImpostorName(ink: PuzzleInk, at: Offset, r: Float, i: Int) {
    drawRoundRect(Color.Black.copy(alpha = .42f), Offset(at.x - r * .78f, at.y - r * .02f), Size(r * 1.56f, r * .46f), CornerRadius(r * .23f))
    with(ink) { word(Impostor.name(i), at + Offset(0f, r * .21f), r * .3f, Color.White, FontWeight.Bold) }
}

private class ImpostorLook(val body: Color, val muzzle: Color, val ear: Int, val ink: Color = Color(0xFF2A1E2E))

/** Ears: 0 pointed, 1 round, 2 long, 3 tufts, 4 none (beak), 5 frog eyes, 6 mane, 7 big round. */
private val ImpostorLooks = listOf(
    ImpostorLook(Color(0xFFF08A3C), Color(0xFFFFF1E0), 0), ImpostorLook(Color(0xFF9C7A5B), Color(0xFFEBD9BA), 3), ImpostorLook(Color(0xFF9A6A45), Color(0xFFDDB894), 1),
    ImpostorLook(Color(0xFF7CC66B), Color(0xFFC9EDB5), 5), ImpostorLook(Color(0xFFA3ABBE), Color(0xFFF2F2F6), 0), ImpostorLook(Color(0xFFF3EEF2), Color(0xFFFFD6E2), 2),
    ImpostorLook(Color(0xFFF7F7F7), Color(0xFFFFFFFF), 1), ImpostorLook(Color(0xFFFFD84D), Color(0xFFFFB347), 4), ImpostorLook(Color(0xFFA9B0B8), Color(0xFFE6E9EC), 7), ImpostorLook(Color(0xFFF2B54A), Color(0xFFFFE3B0), 6),
)

/** A round animal friend. [pose] 0 calm, 1 happy, 2 suspicious. [bob] is a small bounce from -1 to 1. */
internal fun DrawScope.drawImpostorAnimal(c0: Offset, r: Float, i: Int, pose: Int, bob: Float) {
    val l = ImpostorLooks[i % ImpostorLooks.size]; val c = c0 + Offset(0f, -bob * r * .06f); val dark = lerp(l.body, Color.Black, .28f)
    val panda = i % 10 == 6; val earCol = if (panda) Color(0xFF2B2B33) else l.body
    drawOval(Color.Black.copy(alpha = .25f), Offset(c0.x - r * .8f, c0.y + r * .82f), Size(r * 1.6f, r * .3f))
    // Ears behind the head.
    when (l.ear) {
        0 -> for (s in listOf(-1f, 1f)) { val p = Path().apply { moveTo(c.x + s * r * .25f, c.y - r * .7f); lineTo(c.x + s * r * .78f, c.y - r * 1.2f); lineTo(c.x + s * r * .85f, c.y - r * .35f); close() }; drawPath(p, dark); val q = Path().apply { moveTo(c.x + s * r * .38f, c.y - r * .7f); lineTo(c.x + s * r * .74f, c.y - r * 1.05f); lineTo(c.x + s * r * .76f, c.y - r * .5f); close() }; drawPath(q, l.muzzle) }
        1 -> for (s in listOf(-1f, 1f)) { drawCircle(lerp(earCol, Color.Black, .15f), r * .32f, c + Offset(s * r * .68f, -r * .72f)); if (!panda) drawCircle(l.muzzle, r * .17f, c + Offset(s * r * .68f, -r * .72f)) }
        2 -> for (s in listOf(-1f, 1f)) { rotate(s * 12f, c + Offset(s * r * .3f, -r * .6f)) { drawOval(dark, Offset(c.x + s * r * .3f - r * .2f, c.y - r * 1.75f), Size(r * .4f, r * 1.2f)); drawOval(l.muzzle, Offset(c.x + s * r * .3f - r * .1f, c.y - r * 1.6f), Size(r * .2f, r * .9f)) } }
        3 -> for (s in listOf(-1f, 1f)) { val p = Path().apply { moveTo(c.x + s * r * .35f, c.y - r * .8f); lineTo(c.x + s * r * .8f, c.y - r * 1.15f); lineTo(c.x + s * r * .75f, c.y - r * .55f); close() }; drawPath(p, dark) }
        5 -> for (s in listOf(-1f, 1f)) drawCircle(dark, r * .34f, c + Offset(s * r * .45f, -r * .8f))
        6 -> for (k in 0 until 14) { val a = k / 14f * 2f * PI.toFloat(); drawCircle(Color(0xFFB8692A), r * .36f, c + Offset(cos(a) * r * .95f, sin(a) * r * .95f)) }
        7 -> for (s in listOf(-1f, 1f)) { drawCircle(dark, r * .45f, c + Offset(s * r * .82f, -r * .55f)); drawCircle(Color(0xFFF2E6EC), r * .26f, c + Offset(s * r * .82f, -r * .55f)) }
    }
    drawCircle(dark, r, c + Offset(0f, r * .06f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(l.body, Color.White, .45f), l.body, lerp(l.body, Color.Black, .1f)), c - Offset(r * .35f, r * .4f), r * 1.5f), r * .96f, c)
    if (l.ear == 1 && panda) for (s in listOf(-1f, 1f)) rotate(s * -25f, c + Offset(s * r * .33f, -r * .18f)) { drawOval(Color(0xFF2B2B33), Offset(c.x + s * r * .33f - r * .2f, c.y - r * .4f), Size(r * .4f, r * .48f)) }
    if (l.ear == 3) for (s in listOf(-1f, 1f)) drawCircle(l.muzzle, r * .36f, c + Offset(s * r * .33f, -r * .2f))
    // Muzzle and cheeks.
    if (l.ear != 4) drawOval(l.muzzle, Offset(c.x - r * .45f, c.y + r * .02f), Size(r * .9f, r * .62f))
    drawCircle(Color(0xFFFF7E9B).copy(alpha = .4f), r * .15f, c + Offset(-r * .6f, r * .2f)); drawCircle(Color(0xFFFF7E9B).copy(alpha = .4f), r * .15f, c + Offset(r * .6f, r * .2f))
    val eyeY = if (l.ear == 5) -r * .78f else -r * .2f; val eyeX = if (l.ear == 5) r * .45f else r * .33f; val ink = l.ink
    for (s in listOf(-1f, 1f)) {
        val e = c + Offset(s * eyeX, eyeY)
        when (pose) {
            1 -> drawArc(ink, 200f, 140f, false, e - Offset(r * .14f, r * .1f), Size(r * .28f, r * .24f), style = Stroke(r * .08f, cap = StrokeCap.Round))
            2 -> { drawCircle(Color.White, r * .15f, e, alpha = if (panda) 1f else .95f); drawCircle(ink, r * .08f, e + Offset(s * -r * .04f + r * .05f, r * .02f)); drawLine(ink, e + Offset(-r * .17f, -r * .05f - s * r * .02f), e + Offset(r * .17f, -r * .08f + s * r * .02f), r * .07f, StrokeCap.Round) }
            else -> { drawCircle(Color.White, r * .15f, e); drawCircle(ink, r * .095f, e + Offset(0f, r * .02f)); drawCircle(Color.White, r * .035f, e + Offset(r * .035f, -r * .02f)) }
        }
    }
    // Nose or beak, and the mouth.
    if (l.ear == 4 || l.ear == 3) { val b = Path().apply { moveTo(c.x - r * .18f, c.y + r * .02f); lineTo(c.x + r * .18f, c.y + r * .02f); lineTo(c.x, c.y + r * (if (l.ear == 4) .3f else .26f)); close() }; drawPath(b, if (l.ear == 4) Color(0xFFFF9A2E) else Color(0xFFE0A030)) }
    else drawOval(if (l.ear == 7) Color(0xFF2B2B33) else ink, Offset(c.x - r * (if (l.ear == 7) .14f else .1f), c.y + r * .06f), Size(r * (if (l.ear == 7) .28f else .2f), r * (if (l.ear == 7) .2f else .13f)))
    val mouthY = c.y + r * .3f
    when (pose) {
        1 -> { drawArc(ink, 10f, 160f, true, Offset(c.x - r * .2f, mouthY - r * .1f), Size(r * .4f, r * .3f)); drawArc(Color(0xFFFF6F8E), 30f, 120f, true, Offset(c.x - r * .12f, mouthY), Size(r * .24f, r * .16f)) }
        2 -> drawLine(ink, Offset(c.x - r * .14f, mouthY + r * .04f), Offset(c.x + r * .16f, mouthY - r * .03f), r * .06f, StrokeCap.Round)
        else -> drawArc(ink, 20f, 140f, false, Offset(c.x - r * .14f, mouthY - r * .1f), Size(r * .28f, r * .2f), style = Stroke(r * .06f, cap = StrokeCap.Round))
    }
}

/** A party mask over the eyes. */
internal fun DrawScope.drawImpostorMask(c: Offset, r: Float, color: Color, alpha: Float = 1f) {
    val p = Path().apply {
        moveTo(c.x - r * 1.1f, c.y - r * .25f)
        cubicTo(c.x - r * .6f, c.y - r * .6f, c.x - r * .2f, c.y - r * .4f, c.x, c.y - r * .2f)
        cubicTo(c.x + r * .2f, c.y - r * .4f, c.x + r * .6f, c.y - r * .6f, c.x + r * 1.1f, c.y - r * .25f)
        cubicTo(c.x + r * 1.05f, c.y + r * .3f, c.x + r * .45f, c.y + r * .5f, c.x + r * .1f, c.y + r * .15f)
        quadraticTo(c.x, c.y + r * .05f, c.x - r * .1f, c.y + r * .15f)
        cubicTo(c.x - r * .45f, c.y + r * .5f, c.x - r * 1.05f, c.y + r * .3f, c.x - r * 1.1f, c.y - r * .25f); close()
    }
    drawPath(p, color, alpha = alpha)
    for (s in listOf(-1f, 1f)) drawOval(Color.White.copy(alpha = .9f * alpha), Offset(c.x + s * r * .5f - r * .22f, c.y - r * .2f), Size(r * .44f, r * .26f))
    drawLine(Color.White.copy(alpha = .35f * alpha), Offset(c.x - r * .9f, c.y - r * .3f), Offset(c.x - r * .5f, c.y - r * .45f), r * .06f, StrokeCap.Round)
}

private fun DrawScope.drawImpostorBubble(c: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = .2f), r, c + Offset(r * .06f, r * .1f))
    drawCircle(Color.White, r, c); val t = Path().apply { moveTo(c.x - r * .5f, c.y + r * .7f); lineTo(c.x - r * .95f, c.y + r * 1.3f); lineTo(c.x - r * .1f, c.y + r * .9f); close() }; drawPath(t, Color.White)
    for (k in -1..1) drawCircle(Color(0xFF6B4FC8), r * .13f, c + Offset(k * r * .38f, 0f))
}

private fun DrawScope.drawImpostorPoint(c: Offset, r: Float) {
    drawCircle(Color(0xFFE5484D), r, c); drawLine(Color.White, c - Offset(0f, r * .5f), c + Offset(0f, r * .15f), r * .25f, StrokeCap.Round); drawCircle(Color.White, r * .13f, c + Offset(0f, r * .5f))
}

// ==================== COVER AND GUIDE ====================

internal val ImpostorCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val r = size.height * .17f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF2C4).copy(alpha = .5f), Color.Transparent), Offset(size.width * .5f, size.height * .6f), size.width * .4f), size.width * .4f, Offset(size.width * .5f, size.height * .6f))
    drawImpostorAnimal(Offset(size.width * .26f, size.height * .6f), r * .85f, 4, 0, 0f)
    drawImpostorAnimal(Offset(size.width * .74f, size.height * .6f), r * .85f, 5, 0, 0f)
    drawImpostorAnimal(Offset(size.width * .5f, size.height * .52f), r, 0, 2, 0f)
    drawImpostorMask(Offset(size.width * .5f, size.height * .52f - r * .2f), r * .72f, Color(0xFF2B1B3D), .95f)
    drawImpostorBubble(Offset(size.width * .66f, size.height * .2f), r * .38f)
}

private fun DrawScope.impostorGuideCard(c: Offset, w: Float, face: Int, ink: PuzzleInk, turn: Float = 0f) {
    val h = w / .72f; val o = c - Offset(w / 2, h / 2); val sx = kotlin.math.abs(cos(turn * PI.toFloat())).coerceAtLeast(.02f)
    val showFace = turn > .5f
    val ww = w * sx; val oo = Offset(c.x - ww / 2, o.y)
    drawRoundRect(Color.Black.copy(alpha = .3f), oo + Offset(w * .03f, w * .04f), Size(ww, h), CornerRadius(w * .08f))
    if (!showFace) { drawRoundRect(Brush.linearGradient(listOf(Color(0xFF5B3FA8), Color(0xFF34216E)), oo, oo + Offset(ww, h)), oo, Size(ww, h), CornerRadius(w * .08f)); drawCircle(Color(0xFFFFD36B), w * .2f * sx, c); drawImpostorMask(c, w * .16f * sx, Color(0xFF34216E)) }
    else if (face == 0) { drawRoundRect(Color(0xFFFFF7E6), oo, Size(ww, h), CornerRadius(w * .08f)); drawRoundRect(Color(0xFFFFD36B), oo, Size(ww, h), CornerRadius(w * .08f), style = Stroke(w * .03f)); with(ink) { word("FOOD", c - Offset(0f, h * .22f), w * .1f, Color(0xFF9A6A2A), FontWeight.Black); word("Pizza", c, w * .2f, Color(0xFF3A2A6E), FontWeight.Black) } }
    else { drawRoundRect(Color(0xFF2B1B3D), oo, Size(ww, h), CornerRadius(w * .08f)); drawRoundRect(Color(0xFFFFD36B), oo, Size(ww, h), CornerRadius(w * .08f), style = Stroke(w * .03f)); drawImpostorMask(c - Offset(0f, h * .18f), w * .22f, Color(0xFFFF6F8E)); with(ink) { word("Impostor", c + Offset(0f, h * .05f), w * .13f, Color(0xFFFF9BB0), FontWeight.Black); word("Food", c + Offset(0f, h * .22f), w * .14f, Color.White, FontWeight.Black) } }
}

internal val ImpostorGuide = listOf(
    GuidePage("Peek in secret", "Pass the phone round. Hold the card to see it. Everyone gets the same secret word...", 4.4f) { t, m ->
        val ink = PuzzleInk(m); drawImpostorStage(false, (sin(t * 3f) + 1f) / 2f)
        val turn = smooth(t, .8f, 1.2f) * (1f - smooth(t, 3.2f, 3.6f)); impostorGuideCard(Offset(size.width * .5f, size.height * .5f), size.width * .3f, 0, ink, turn)
        drawFinger(Offset(size.width * .55f, size.height * .62f), size.width * .1f, smooth(t, .2f, .6f) * (1f - smooth(t, 3.4f, 3.8f)), t in .7f..3.4f)
    },
    GuidePage("One is bluffing", "...except the impostor, who only sees the category and has to blend in.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); drawImpostorStage(false, .5f)
        impostorGuideCard(Offset(size.width * .5f, size.height * .5f), size.width * .3f, 1, ink, .5f + smooth(t, .4f, .8f) * .5f)
        drawImpostorAnimal(Offset(size.width * .22f, size.height * .74f), size.width * .07f, 0, 2, sin(t * 4f))
    },
    GuidePage("Clue, clue, clue", "Going round, each player says one clue aloud. Too clear helps the impostor; too vague looks suspicious.", 4.0f) { _, _ ->
        drawImpostorStage(false, .5f); val seats = impostorSeats(5); val r = size.minDimension * .085f
        for ((i, p) in seats.withIndex()) { val c = Offset(p.x * size.width, (.3f + p.y * .6f) * size.height); drawImpostorSpot(c, r, .5f); drawImpostorAnimal(c, r, i, if (i == 1) 1 else 0, 0f) }
        val c = Offset(seats[1].x * size.width, (.3f + seats[1].y * .6f) * size.height); drawImpostorBubble(c + Offset(r * .9f, -r * 1.3f), r * .55f)
    },
    GuidePage("Vote and reveal", "Pick who you think is bluffing. A caught impostor can still win by naming the word.", 4.0f) { t, _ ->
        drawImpostorStage(false, .5f); val r = size.minDimension * .14f; val c = Offset(size.width * .5f, size.height * .58f)
        drawImpostorSpot(c, r, 1f); drawImpostorAnimal(c, r, 0, 2, 0f)
        val k = smooth(t, .8f, 1.3f); drawImpostorMask(c - Offset(0f, r * .2f + (1f - k) * size.height * .3f), r * .72f, Color(0xFF2B1B3D), k)
        drawImpostorPoint(c + Offset(r * 1.1f, -r * 1.1f), r * .3f)
    }
)
