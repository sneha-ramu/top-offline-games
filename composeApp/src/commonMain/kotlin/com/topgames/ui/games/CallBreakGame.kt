package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun CallBreakGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { CallBreakTable(game, state, store, mode) }
}

private val CallBreakBrass = Color(0xFFFFD27A)
private val CallBreakMine = Color(0xFF8FE3C4)

@Composable
private fun CallBreakTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val endless = mode == BoardMode.ENDLESS; val friends = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CallBreakState>(store, slot, session) { it.endless == endless && it.friends == friends && (mode != BoardMode.LEVELS || it.level == level) && (it.phase == CallBreakPhase.SETUP || it.hands.size == 4 && it.hands.sumOf { h -> h.size } + it.cards.size == 52) && (mode != BoardMode.LEVELS || !CallBreak.gameOver(it)) }
    var now by remember(session) { mutableStateOf(saved ?: CallBreak.new(level, endless, Random.nextLong(), friends, 2)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }; val pops = rememberLoungePops()
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var swept by remember(session) { mutableStateOf(now.cards.size) }; var hint by remember(session) { mutableStateOf<Card?>(null) }; var callHint by remember(session) { mutableStateOf<Int?>(null) }
    var panel by remember(session) { mutableStateOf(saved?.phase == CallBreakPhase.OVER) }; var peek by remember(session) { mutableStateOf(false) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    // With friends: the person whose cards are face up at the foot. -1 until someone takes the phone.
    var seen by remember(session) { mutableStateOf(if (friends) -1 else 0) }
    val faces = remember(level, mode) { val l = if (mode == BoardMode.LEVELS) level else 5; listOf((l + 4) % 6, (l + 1) % 6, (l + 3) % 6, (l + 5) % 6) }
    val skill = when (mode) { BoardMode.LEVELS -> CallBreakBot.skill(level); BoardMode.ENDLESS -> .78f; else -> .6f }
    fun human(p: Int) = CallBreak.human(now, p)
    fun nameOf(p: Int) = if (friends && human(p)) loungePersonName(p) else if (p == 0) "You" else CasinoRivals[faces[p]].name
    val trickDone = now.cards.size % 4 == 0 && now.cards.size > swept
    val ready = !dealing && !gather && !trickDone
    val acting = now.phase == CallBreakPhase.BID || now.phase == CallBreakPhase.PLAY
    val covered = friends && acting && ready && human(now.turn) && now.turn != seen
    val viewer = if (friends) (if (seen >= 0) seen else 0) else 0
    val open = !friends || seen == viewer && !covered
    val yours = acting && ready && !covered && human(now.turn) && now.turn == viewer
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1500); bubbles.remove(b) } }
    fun apply(next: CallBreakState) {
        val before = now; hint = null; callHint = null; if (sel != null && next.hands.getOrNull(viewer)?.contains(sel) != true) sel = null
        if (before.phase == CallBreakPhase.BID) { val p = before.turn; if (next.bids[p] > 0 && (!human(p) || friends)) say(p, "Call ${next.bids[p]}"); store.playChipClink() }
        if (next.cards.size > before.cards.size) store.playCardSlide()
        now = next
    }
    fun mine() = now.turn == viewer && human(now.turn) && !dealing && !gather && !(now.cards.size % 4 == 0 && now.cards.size > swept) && !(friends && now.turn != seen)
    fun play(c: Card) {
        if (!mine() || now.phase != CallBreakPhase.PLAY) return
        CallBreak.why(now, c)?.let { motion.shake(listOf(c)); store.playTap(); haptic.performHapticFeedback(HapticFeedbackType.LongPress); say(viewer, it); return }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(CallBreak.play(now, c))
    }
    fun tapCard(c: Card) { if (!mine() || now.phase != CallBreakPhase.PLAY) { sel = if (sel == c) null else c; store.playCardSlide(); return }; if (sel == c) play(c) else { sel = c; store.playCardSlide() } }
    fun call(n: Int) { if (!mine() || now.phase != CallBreakPhase.BID) return; haptic.performHapticFeedback(HapticFeedbackType.LongPress); apply(CallBreak.call(now, n)) }
    fun help() {
        if (!mine()) return; now = now.copy(hints = now.hints + 1); store.playTap()
        if (now.phase == CallBreakPhase.BID) { callHint = CallBreakBot.call(CallBreakBot.view(now, viewer), 1f, CardRandom(now.step.toLong())); return }
        if (now.phase != CallBreakPhase.PLAY) return
        val c = CallBreakBot.play(CallBreakBot.view(now, viewer), 1f, CardRandom(now.step.toLong())); hint = c; sel = c; scope.launch { tablePause(3200); if (hint == c) hint = null }
    }
    fun start(people: Int? = null) {
        if (gather || dealing) return; panel = false
        scope.launch {
            if (now.phase != CallBreakPhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(500) }
            val base = if (people != null && now.phase == CallBreakPhase.SETUP) now.copy(people = people) else now
            val next = CallBreak.deal(base); swept = 0; if (friends) seen = -1; now = next; dealing = true; gather = false
        }
    }
    fun restart() { if (gather || dealing) return; panel = false; finished = false; now = CallBreak.new(level, endless, Random.nextLong(), friends, now.people).copy(showMoves = now.showMoves, games = now.games, wonGames = now.wonGames); swept = 0; seen = if (friends) -1 else 0 }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(13) { tablePause(80); store.playCardSlide() }; tablePause(650); dealing = false }
    // A finished trick stays a moment, then slides to whoever took it.
    LaunchedEffect(session, now.cards.size) {
        if (now.cards.size % 4 != 0 || now.cards.size <= swept) return@LaunchedEffect
        val s = now; tablePause(900); val who = CallBreak.lastTrick(s)?.third ?: 0
        if (human(who)) store.playClip("chip_stack_clink_02.wav", 3, .25f); swept = s.cards.size
        plan?.let { p -> val won = s.won[who]; val bid = s.bids[who]; pops.add(if (bid > 0 && won == bid) "Call made!" else "$won of $bid", loungeAbove(p, loungeSpot(who, viewer, 4)), if (bid > 0 && won >= bid) Color(0xFF7CF0A8) else CallBreakBrass) }
        if (human(who)) plan?.let { p -> val at = loungeTaken(p, loungeSpot(who, viewer, 4)); sparks.burst(at + Offset(p.cw * .25f, p.ch * .25f), CallBreakBrass, p.cw * .35f, 8, .8f) }
    }
    LaunchedEffect(session, now.step, dealing, gather, swept, finished) {
        val s = now; if (dealing || gather || finished || CallBreak.human(s, s.turn) || !(s.phase == CallBreakPhase.BID || s.phase == CallBreakPhase.PLAY) || s.cards.size % 4 == 0 && s.cards.size > swept) return@LaunchedEffect
        tablePause(if (s.phase == CallBreakPhase.BID) 700 else 560)
        val next = withContext(Dispatchers.Default) { CallBreakBot.act(s, skill, CardRandom(s.luck * 7 + s.step)) }
        if (now === s) apply(next)
    }
    LaunchedEffect(session, now.round, now.phase, swept) {
        val s = now; if (s.phase != CallBreakPhase.OVER || s.cards.size > swept || finished || panel) return@LaunchedEffect
        tablePause(500); val me = if (friends) -1 else 0; val made = me == 0 && s.won[0] >= s.bids[0]
        if (made) { store.playClip("marimba_win_note.wav", 6, .4f); cheer = "Call made!"; plan?.let { p -> sparks.burst(p.mid, CallBreakBrass, p.cw * .8f, 18, 1.1f) } } else store.playEffect(FoleyEffect.CARD_SNAP)
        tablePause(1300); cheer = null
        if (CallBreak.gameOver(s)) {
            val win = CallBreak.youWon(s)
            when (mode) {
                BoardMode.LEVELS -> { cheer = if (win) "You win the game!" else "${nameOf(CallBreak.leader(s))} wins"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true
                    if (win) store.recordVaultWin(game, (s.totals[0] / 10).coerceAtLeast(1), "Level $level won!", CallBreak.stars(s)) else store.recordVaultLoss(game, "${nameOf(CallBreak.leader(s))} came first", "You scored ${loungeTenths(s.totals[0])}. Call what you can surely take, and try again.") }
                BoardMode.ENDLESS -> { store.updateVaultBestScore(game, s.wonGames); cheer = if (win) "Game won!" else "${nameOf(CallBreak.leader(s))} takes this one"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; panel = true }
                else -> { cheer = "${nameOf(CallBreak.leader(s))} wins!"; store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; panel = true }
            }
        } else panel = true
    }

    CardRoom(
        top = { m, wide ->
            val title = when (mode) { BoardMode.LEVELS -> "Level $level · round ${now.round.coerceAtLeast(1)} of ${now.rounds}"; BoardMode.ENDLESS -> "Endless · games won ${now.wonGames}"; else -> "Friends · round ${now.round.coerceAtLeast(1)} of ${now.rounds}" }
            val best = (0..3).filter { it != viewer }.maxOf { now.totals[it] }
            SlimGoal(m, title, if (now.phase == CallBreakPhase.SETUP) 0f else ((now.round - 1 + if (now.phase == CallBreakPhase.OVER) 1 else 0).toFloat() / now.rounds).coerceIn(0f, 1f),
                listOf((if (friends) "P${viewer + 1}" else "you") to loungeTenths(now.totals[viewer]), "best" to loungeTenths(best), "call" to (if (now.bids[viewer] > 0) "${now.won[viewer]}/${now.bids[viewer]}" else "–")), wide)
        },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || callHint != null, ready = yours) { help() } },
                { ToolTile(it, Icons.Rounded.History, "Last trick", active = peek, ready = CallBreak.lastTrick(now) != null && now.phase == CallBreakPhase.PLAY && ready && open) { peek = !peek; store.playTap(); if (peek) scope.launch { tablePause(2600); peek = false } } },
                { LoungeMovesTool(it, now.showMoves) { store.playTap(); now = now.copy(showMoves = !now.showMoves) } },
                { LoungeTableTool(it, store, game.id, mode, state.dailyModeActive, ready = !dealing && !gather, newGame = if (friends || endless) ({ restart() }) else null) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.FERN); val shown = remember(motion) { arrayOfNulls<Any>(9) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != sel || shown[4] != swept || shown[5] != peek || shown[6] != viewer || shown[7] != open || shown[8] != now.showMoves) {
                    val fresh = dealing && (shown[0] as? CallBreakState)?.let { it.round != now.round || it.phase == CallBreakPhase.SETUP || it.phase == CallBreakPhase.OVER } != false
                    if (fresh) { var z = 0; for (c in now.hands.flatten()) motion.put(c, here.mid - Offset(here.cw / 2f, here.ch / 2), false, 60 + z++) }
                    motion.settle(callBreakPlaces(here, now, viewer, open, sel, gather, fresh, swept, peek), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = sel; shown[4] = swept; shown[5] = peek; shown[6] = viewer; shown[7] = open; shown[8] = now.showMoves
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (!CallBreak.human(now, now.turn) && ready && acting) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint != null) rememberInfiniteTransition().animateFloat(.3f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val selLatest by rememberUpdatedState(sel); val viewerLatest by rememberUpdatedState(viewer); val openLatest by rememberUpdatedState(open)
            LoungeFelt(LoungeLook.JADE, Modifier.fillMaxSize(), shape = FeltShape.OVAL, markAt = Offset(here.mid.x / area.width, here.mid.y / area.height), mark = { c, r, col -> callBreakMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = callBreakWords(now, viewer, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }
                    Key.DirectionLeft, Key.DirectionRight -> { val cs = latest.hands.getOrNull(viewerLatest) ?: emptyList(); if (cs.isNotEmpty() && openLatest) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                    Key.Enter, Key.Spacebar -> { sel?.let { play(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here, session, viewer, yours) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.hands.isEmpty() || !openLatest || s.phase != CallBreakPhase.PLAY && s.phase != CallBreakPhase.BID) return@awaitEachGesture
                            val h = s.hands[viewerLatest]; val xs = here.hand(h.size)
                            val hit = h.indices.reversed().firstOrNull { i -> val lift = if (h[i] == selLatest) here.ch * .16f else 0f; Rect(Offset(xs[i], here.handY - lift), Size(here.cw.toFloat(), here.ch)).inflate(3.dp.toPx()).contains(down.position) } ?: return@awaitEachGesture
                            down.consume(); val card = h[hit]; val home = Offset(xs[hit], here.handY); var moved = false; var at = down.position; var lost = false
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }; ch.consume(); at = ch.position
                                if (!moved && (at - down.position).getDistance() > 9.dp.toPx()) { moved = true; motion.grab(listOf(card)) }
                                if (moved) motion.follow(listOf(card), home + (at - down.position), Offset.Zero)
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            if (!moved) { if (!lost) tapCard(card); return@awaitEachGesture }
                            motion.release(listOf(card)); if (lost) return@awaitEachGesture
                            if (at.y < here.handY - here.ch * .35f) play(card)
                            if (latest.hands.getOrNull(viewerLatest)?.contains(card) == true) { sel = null; motion.settle(callBreakPlaces(here, latest, viewerLatest, openLatest, null, gather, false, swept, peek), here.cw.toFloat()) }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { callBreakRing(here, now) }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c == hint) drawCardGlow(art, at, pulse?.value ?: .8f) }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 0..3) {
                        if (p == viewer) continue
                        val spot = loungeSpot(p, viewer, 4); val b = now.bids[p]
                        val line = when { now.phase == CallBreakPhase.SETUP -> if (friends && human(p)) "Person" else CasinoRivals[faces[p]].style; b == 0 -> if (now.phase == CallBreakPhase.BID) "Thinking" else ""; else -> "Call $b · won ${now.won[p]}" }
                        parlourSeat(faces[p], here.seats[spot], here.r, nameOf(p), line.ifEmpty { null }, ink,
                            mood = if (now.phase == CallBreakPhase.OVER) (if (now.won[p] >= now.bids[p]) .9f else -.3f) else 0f, think = if (now.turn == p && !human(p)) think?.value ?: 0f else 0f,
                            active = if (now.turn == p && ready && acting) 1f else 0f, accent = if (friends && human(p)) CallBreakMine else CallBreakBrass, dealer = now.dealer == p && now.phase != CallBreakPhase.SETUP)
                    }
                    for ((who, text) in bubbles) { val spot = loungeSpot(who, viewer, 4); val at = if (spot == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[spot]; loungeBubble(text, at + Offset(0f, if (spot == 0) 0f else -here.r * 1.55f), if (spot == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                    callBreakStatus(here, now, viewer, yours, covered, sel, ink, ::nameOf, trickDone)
                }
            }
            Canvas(Modifier.fillMaxSize()) { loungePops(pops, ink) }; SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == CallBreakPhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { CallBreakSetup(mode, level, now.people) { start(it) } }
            AnimatedVisibility(yours && now.phase == CallBreakPhase.BID, Modifier.align(Alignment.Center).padding(bottom = with(LocalDensity.current) { (here.ch * .6f).toDp() }), enter = scaleIn(spring(.65f, 380f), .85f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                CallBreakCallPad(now, viewer, callHint, ::nameOf) { call(it) } }
            AnimatedVisibility(panel && now.phase == CallBreakPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { CallBreakPanel(now, viewer, friends, ::nameOf) { if (CallBreak.gameOver(now)) restart() else start() } }
            if (covered && !panel) LoungePass(nameOf(now.turn), if (now.phase == CallBreakPhase.BID) "It is your turn to call. Keep your cards hidden from the others." else "It is your turn to play. Keep your cards hidden from the others.") { store.playCardSlide(); seen = now.turn }
        }
    }
}

private fun callBreakPlaces(p: ParlourFourPlan, s: CallBreakState, viewer: Int, open: Boolean, sel: Card?, gather: Boolean, fresh: Boolean, swept: Int, peek: Boolean): List<Placed> = buildList {
    val deck = Cards.deck()
    if (gather || s.phase == CallBreakPhase.SETUP || s.hands.isEmpty()) { deck.forEachIndexed { i, c -> add(Placed(c, p.mid - Offset(p.cw / 2f, p.ch / 2) + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val dealt = HashMap<Card, Float>(); if (fresh) for (i in 0 until 13) for (k in 0 until 4) { val who = (s.dealer + 1 + k) % 4; s.hands[who].getOrNull(i)?.let { dealt[it] = (i * 4 + k) * (1.1f / 52) } }
    val playing = s.turn == viewer && s.phase == CallBreakPhase.PLAY && !(s.cards.size % 4 == 0 && s.cards.size > swept)
    val legal = if (s.showMoves && playing && open) CallBreak.legal(s, viewer).toSet() else null
    val h = s.hands[viewer]; val xs = p.hand(h.size)
    h.forEachIndexed { i, c -> val lift = if (c == sel && open) p.ch * .16f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), open, 400 + i, dealt[c] ?: 0f, dim = legal != null && c !in legal)) }
    for (q in 0..3) { if (q == viewer) continue; val spot = loungeSpot(q, viewer, 4); val hs = s.hands[q]; val tilt0 = when (spot) { 1 -> 90f; 3 -> -90f; else -> 180f }
        parlourBacks(hs.size, p.backsAt(spot, hs.size), p.cw * p.small, p.backSpread(spot, hs.size)).forEachIndexed { i, (c, tilt) -> val card = hs.sortedBy { it.id }[i]; add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2), false, 100 + spot * 15 + i, dealt[card] ?: 0f, tilt = tilt0 + tilt, size = p.small)) } }
    // Tricks: the one on the table in the middle, the earlier ones stacked by whoever took them.
    val shownFrom = when { s.cards.size % 4 != 0 -> s.cards.size - s.cards.size % 4; s.cards.size > swept -> s.cards.size - 4; else -> s.cards.size }
    for (i in 0 until shownFrom) { val start = i - i % 4; val cs = s.cards.subList(start, start + 4); val who = s.seats[start + ParlourTricks.taker(cs, CallBreak.TRUMP)]; val spot = loungeSpot(who, viewer, 4); val k = (i / 4).toFloat()
        add(Placed(s.cards[i], loungeTaken(p, spot) + Offset(k * 1.2f * p.dp, -k * 1.2f * p.dp), false, 20 + i, 0f, tilt = if (spot % 2 == 1) 90f else 0f, size = .5f)) }
    for (i in shownFrom until s.cards.size) add(Placed(s.cards[i], p.inTrick(loungeSpot(s.seats[i], viewer, 4)), true, 300 + i - shownFrom, 0f, tilt = ((s.cards[i].id * 29) % 9 - 4) * 1.4f))
    if (peek) CallBreak.lastTrick(s)?.let { (cs, ss, _) -> if (s.cards.size % 4 == 0) Unit else cs.forEachIndexed { i, c -> removeAll { it.card == c }; add(Placed(c, p.inTrick(loungeSpot(ss[i], viewer, 4)) - Offset(0f, p.ch * .2f), true, 320 + i, 0f, size = .8f)) } }
}

/** A brass ring round the middle of the table, with a small spade: spades are always trumps. */
private fun DrawScope.callBreakRing(p: ParlourFourPlan, s: CallBreakState) {
    if (s.phase == CallBreakPhase.SETUP) return
    val r = p.ch * .95f; drawCircle(Color.White.copy(alpha = .05f), r, p.mid); drawCircle(CallBreakBrass.copy(alpha = .30f), r, p.mid, style = Stroke(1.5f * p.dp))
    if (CallBreak.trick(s).isEmpty()) { drawPip(0, p.mid, p.cw * .34f, Color.White.copy(alpha = .16f)) }
}

private fun DrawScope.callBreakStatus(p: ParlourFourPlan, s: CallBreakState, viewer: Int, yours: Boolean, covered: Boolean, sel: Card?, ink: TextMeasurer, name: (Int) -> String, trickDone: Boolean) {
    if (s.phase == CallBreakPhase.SETUP || s.hands.isEmpty()) return
    val y = p.handY - p.ch * .32f; val b = s.bids[viewer]; val me = name(viewer)
    val line = when {
        s.phase == CallBreakPhase.OVER -> "Round ${s.round}: ${if (s.won[viewer] >= b) "call made" else "call missed"}, ${loungeTenths(CallBreak.points(b, s.won[viewer]))}"
        trickDone -> CallBreak.lastTrick(s)?.let { "${name(it.third)} ${if (it.third == viewer && me == "You") "take" else "takes"} the trick" } ?: ""
        covered -> "Waiting for ${name(s.turn)}"
        s.phase == CallBreakPhase.BID -> if (yours) "How many tricks will you take?" else "${name(s.turn)} is calling"
        !yours -> "${name(s.turn)} to play"
        sel != null -> "Tap it again or drag it up to play"
        CallBreak.trick(s).isEmpty() -> "Your lead"
        else -> "Your turn"
    }
    val mine = if (b > 0) "Call $b · won ${s.won[viewer]}" else null; val at = parlourMinePillAt(p, s.hands[viewer].size, y)
    parlourPill(if (mine != null && at == null && s.phase == CallBreakPhase.PLAY) "$line · ${mine.lowercase()}" else line, Offset(p.size.width / 2, y - 16 * p.dp), ink)
    if (mine != null && at != null) parlourPill(mine, at, ink, CallBreakMine, Color(0xFF0E3A2C))
}

/** A rangoli woven in the cloth: eight petals round a spade. */
private fun DrawScope.callBreakMark(c: Offset, r: Float, col: Color) {
    for (i in 0 until 8) withTransform({ rotate(i * 45f, c) }) {
        val petal = Path().apply { moveTo(c.x, c.y - r * .32f); cubicTo(c.x + r * .2f, c.y - r * .5f, c.x + r * .16f, c.y - r * .82f, c.x, c.y - r * .96f); cubicTo(c.x - r * .16f, c.y - r * .82f, c.x - r * .2f, c.y - r * .5f, c.x, c.y - r * .32f); close() }
        drawPath(petal, col.copy(alpha = col.alpha * .5f)); drawPath(petal, col, style = Stroke(r * .012f)); drawCircle(col, r * .035f, Offset(c.x, c.y - r * 1.06f))
    }
    drawCircle(col, r * .3f, c, style = Stroke(r * .014f)); drawCircle(col, r * 1.16f, c, style = Stroke(r * .01f))
    drawPip(0, c, r * .3f, col)
}

@Composable
private fun CallBreakSetup(mode: BoardMode, level: Int, people: Int, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(people.coerceIn(2, 4)) }
    when (mode) {
        BoardMode.FRIENDS -> ParlourPanel("Call Break with friends", "Pass the phone round. Seats nobody takes are played by the computer.") {
            LoungePeoplePicker(n, 2..4) { n = it }
            LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) }
        }
        else -> ParlourPanel("Call Break", if (mode == BoardMode.ENDLESS) "Game after game against three computers, for as long as you like." else "Five rounds against three computers. Finish with the most points to win level $level.") {
            LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(1) }
        }
    }
}

/** Eight round buttons, one to eight. The hint, when asked for, is chosen for you. */
@Composable
private fun CallBreakCallPad(s: CallBreakState, viewer: Int, hint: Int?, name: (Int) -> String, call: (Int) -> Unit) {
    var pick by remember(s.round, viewer) { mutableStateOf<Int?>(null) }; LaunchedEffect(hint) { if (hint != null) pick = hint }
    val before = (0..3).filter { it != viewer && s.bids[it] > 0 }
    ParlourPanel(if (name(viewer) == "You") "Your call" else "${name(viewer)}, your call", if (before.isEmpty()) "You call first. How many tricks will you take?" else before.joinToString(", ") { "${name(it)} ${s.bids[it]}" } + ".", width = 316.dp) {
        for (row in 0..1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in 1..4) { val v = row * 4 + k; LookChip("$v", pick == v, Modifier.weight(1f)) { pick = v } }
        }
        LookButton(pick?.let { "Call $it" } ?: "Choose a number", Modifier.fillMaxWidth(), height = 48.dp) { pick?.let(call) }
    }
}

@Composable
private fun CallBreakPanel(s: CallBreakState, viewer: Int, friends: Boolean, name: (Int) -> String, next: () -> Unit) {
    val over = CallBreak.gameOver(s); val lead = CallBreak.leader(s)
    val title = if (over) (if (!friends && CallBreak.youWon(s)) "You win the game" else "${name(lead)} ${if (name(lead) == "You") "win" else "wins"} the game") else "Round ${s.round} of ${s.rounds}"
    ParlourPanel(title, if (over) "Final scores after five rounds." else "Make your call to score it; miss it and lose it.", width = 330.dp) {
        ParlourScores(listOf("", "Call", "Won", "Round", "Total"), (0..3).map { p ->
            val got = CallBreak.points(s.bids[p], s.won[p]); listOf(name(p), "${s.bids[p]}", "${s.won[p]}", (if (got > 0) "+" else "") + loungeTenths(got), loungeTenths(s.totals[p]))
        }, mark = if (friends) lead else 0)
        LookButton(if (over) "New game" else "Next round", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun callBreakWords(s: CallBreakState, viewer: Int, name: (Int) -> String) = buildString {
    append("Call Break, round ${s.round} of ${s.rounds}. "); for (p in 0..3) append("${name(p)} ${loungeTenths(s.totals[p])}. "); if (s.hands.isEmpty()) return@buildString
    for (p in 0..3) if (s.bids[p] > 0) append("${name(p)} called ${s.bids[p]} and won ${s.won[p]}. ")
    val t = CallBreak.trick(s); if (t.isNotEmpty()) append("On the table: ${t.joinToString { it.words }}. ")
    append("Your cards: ${s.hands[viewer].joinToString { it.words }}. "); append(if (s.turn == viewer) "Your turn." else "${name(s.turn)} to play.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.callBreakCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2FA58A), Color(0xFF0B4A3E)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.callBreakCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.FERN)

internal val CallBreakGuide = listOf(
    GuidePage("Call your tricks", "Everyone calls how many tricks they will take, from one to eight.", 3.4f) { t, ink ->
        callBreakCloth(); val a = callBreakCards(size.width * .14f, ink); Cards.list("AS KH QS 7D 4C").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .2f + i * a.w * .62f, size.height * .52f), 1f, 0f, (i - 2) * 5f) }
        val k = parlourEase(t, .4f, 1.1f); val c = Offset(size.width * .5f, size.height * .28f); drawCircle(Color(0xFFFFFBF2), size.width * .09f * (.6f + .4f * k), c); clothWords("3", c, size.width * .07f * k, Color(0xFF0E3A2C), ink)
        clothWords("Call", Offset(size.width * .5f, size.height * .1f), size.width * .045f, CallBreakBrass, ink)
    },
    GuidePage("Follow and go higher", "Play the suit that was led. If you can beat the best card on the table, you must.", 3.4f) { t, ink ->
        callBreakCloth(); val a = callBreakCards(size.width * .16f, ink); val c = Offset(size.width * .5f, size.height * .45f)
        val cs = Cards.list("9H QH KH 4H"); val at = listOf(Offset(0f, a.h * .35f), Offset(-a.w * .8f, 0f), Offset(0f, -a.h * .35f), Offset(a.w * .8f, 0f))
        cs.forEachIndexed { i, card -> val k = parlourEase(t, .2f + i * .35f, .5f + i * .35f); if (k > 0f) drawCard(a, card, c + at[i] * k + Offset(-a.w / 2f, -a.h / 2f) + Offset(0f, (1 - k) * size.height * .3f), 1f, parlourHump(k) * .4f, 0f) }
        val w = parlourEase(t, 1.8f, 2.2f); if (w > 0f) drawWinGlow(c + at[2], a.w * .9f, w, CallBreakBrass)
    },
    GuidePage("Spades are trumps", "With none of the suit led you must play a spade. The highest spade takes the trick.", 3.4f) { t, ink ->
        callBreakCloth(); val a = callBreakCards(size.width * .16f, ink); val c = Offset(size.width * .5f, size.height * .45f)
        drawCard(a, Cards.of("AD"), c + Offset(-a.w * 1.3f, -a.h / 2f), 1f); drawCard(a, Cards.of("KD"), c + Offset(-a.w * .5f, -a.h / 2f - a.h * .1f), 1f)
        val k = parlourEase(t, .6f, 1.3f); drawCard(a, Cards.of("3S"), c + Offset(a.w * .3f, -a.h / 2f) + Offset(0f, (1 - k) * size.height * .35f), 1f, parlourHump(k) * .4f, (1 - k) * 10f)
        val w = parlourEase(t, 1.6f, 2f); if (w > 0f) drawWinGlow(c + Offset(a.w * .8f, 0f), a.w.toFloat(), w, CallBreakBrass)
    },
    GuidePage("Make your call", "Make it and score your call, with a tenth for each extra trick. Miss it and lose your call. Five rounds make a game.", 3.8f) { t, ink ->
        callBreakCloth(); val u = size.width
        val k = parlourEase(t, .3f, .9f); val q = parlourEase(t, 1.6f, 2.2f)
        clothWords("Call 3, took 4", Offset(u * .5f, size.height * .26f), u * .05f, Color.White, ink)
        drawCircle(Color(0xFFFFFBF2), u * .11f * (.6f + .4f * k), Offset(u * .32f, size.height * .58f)); clothWords("+3.1", Offset(u * .32f, size.height * .58f), u * .055f * k, Color(0xFF0E7A52), ink)
        drawCircle(Color(0xFFFFFBF2), u * .11f * (.6f + .4f * q), Offset(u * .68f, size.height * .58f)); clothWords("-3", Offset(u * .68f, size.height * .58f), u * .06f * q, Color(0xFFB8323A), ink)
        clothWords("Call 3, took 2", Offset(u * .68f, size.height * .82f), u * .038f * q, Color.White.copy(alpha = .85f), ink)
    }
)

/** The four spade honours in a fan over a brass glow. */
internal fun DrawScope.callBreakCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = callBreakCards(u * .28f, ink); val c = Offset(center.x, center.y + u * .05f)
    drawWinGlow(c, u * .52f, .5f, CallBreakBrass)
    listOf("JS", "QS", "KS", "AS").forEachIndexed { i, s -> val q = i - 1.5f; withTransform({ rotate(q * 13f, Offset(c.x, c.y + a.h * .9f)) }) { drawCard(a, Cards.of(s), Offset(c.x - a.w / 2, c.y - a.h / 2 - u * .02f), 1f, .1f + i * .08f, 0f) } }
    val chip = Offset(c.x + u * .24f, c.y + u * .2f); val r = u * .075f
    drawCircle(Color.Black.copy(alpha = .25f), r, chip + Offset(r * .08f, r * .14f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1C0), CallBreakBrass, Color(0xFF9A6A20)), chip - Offset(r * .3f, r * .35f), r * 1.5f), r, chip)
    for (i in 0 until 8) { val ang = i * PI.toFloat() / 4; drawCircle(Color.White.copy(alpha = .7f), r * .09f, chip + Offset(cos(ang), sin(ang)) * r * .78f) }
    clothWords("3", chip, r * 1.05f, Color(0xFF3A2408), ink)
}
