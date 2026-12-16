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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.unit.Density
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
import kotlin.random.Random

@Composable
internal fun SpadesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SpadesTable(game, state, store, endless) }
}

private val SpadesSilver = Color(0xFFDCE4EE)
private val SpadesUs = Color(0xFF7FD1A8)
private val SpadesThem = Color(0xFFF0A48C)

@Composable
private fun SpadesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SpadesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && (it.phase == SpadesPhase.SETUP || it.hands.size == 4 && it.hands.sumOf { h -> h.size } + it.cards.size == 52) && (endless || !Spades.gameOver(it)) }
    var now by remember(session) { mutableStateOf(saved ?: Spades.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var swept by remember(session) { mutableStateOf(now.cards.size) }; var hint by remember(session) { mutableStateOf<Card?>(null) }; var bidHint by remember(session) { mutableStateOf<Int?>(null) }
    var panel by remember(session) { mutableStateOf(saved?.phase == SpadesPhase.OVER) }; var peek by remember(session) { mutableStateOf(false) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    val faces = remember(level, endless) { val l = if (endless) 5 else level; listOf((l + 1) % 6, (l + 3) % 6, (l + 4) % 6) }
    val skill = if (endless) .75f else SpadesBot.skill(level)
    fun nameOf(p: Int) = if (p == 0) "You" else CasinoRivals[faces[p - 1]].name
    val trickDone = now.cards.size % 4 == 0 && now.cards.size > swept
    val ready = !dealing && !gather && !trickDone
    val yours = now.turn == 0 && ready && (now.phase == SpadesPhase.BID || now.phase == SpadesPhase.PLAY)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1500); bubbles.remove(b) } }
    fun apply(next: SpadesState) {
        val before = now; hint = null; bidHint = null; if (sel != null && next.hands.getOrNull(0)?.contains(sel) != true) sel = null
        if (next.phase == SpadesPhase.BID || before.phase == SpadesPhase.BID) { val p = before.turn; if (p != 0 && next.bids[p] >= 0) say(p, if (next.bids[p] == 0) "Nil!" else "${next.bids[p]}"); store.playTap() }
        if (next.cards.size > before.cards.size) { store.playCardSlide(); val c = next.cards.last(); if (c.suit == 0 && !before.broken) say(next.seats.last(), "Spades broken") }
        now = next
    }
    /** Reads the newest state, for the touch and key handlers that keep the first picture's functions. */
    fun mine() = now.turn == 0 && !dealing && !gather && !(now.cards.size % 4 == 0 && now.cards.size > swept)
    fun play(c: Card) { if (!mine() || now.phase != SpadesPhase.PLAY) return; if (c !in Spades.legal(now)) { val t = Spades.trick(now); store.playTap(); say(0, if (t.isNotEmpty() && now.hands[0].any { it.suit == t[0].suit }) "Follow suit" else "Spades are not broken yet"); return }; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(Spades.play(now, c)) }
    fun tapCard(c: Card) { if (!mine() || now.phase != SpadesPhase.PLAY) { sel = if (sel == c) null else c; store.playCardSlide(); return }; if (sel == c) play(c) else { sel = c; store.playCardSlide() } }
    fun bid(n: Int) { if (!mine() || now.phase != SpadesPhase.BID) return; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playChipClink(); apply(Spades.bid(now, n)) }
    fun help() {
        if (!mine()) return; now = now.copy(hints = now.hints + 1); store.playTap()
        if (now.phase == SpadesPhase.BID) { bidHint = SpadesBot.bid(SpadesBot.view(now, 0), 1f, CardRandom(now.step.toLong())); return }
        if (now.phase != SpadesPhase.PLAY) return
        val c = SpadesBot.play(SpadesBot.view(now, 0), 1f, CardRandom(now.step.toLong())); hint = c; sel = c; scope.launch { tablePause(3200); if (hint == c) hint = null }
    }
    fun start(short: Boolean? = null) { if (gather || dealing) return; panel = false; scope.launch { if (now.phase != SpadesPhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(500) }; val next = Spades.deal(if (short != null) Spades.choose(now, short) else now); swept = 0; now = next; dealing = true; gather = false } }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(13) { tablePause(80); store.playCardSlide() }; tablePause(650); dealing = false }
    // A finished trick stays a moment, then slides to whoever took it.
    LaunchedEffect(session, now.cards.size) {
        if (now.cards.size % 4 != 0 || now.cards.size <= swept) return@LaunchedEffect
        val s = now; tablePause(900); val who = Spades.lastTrick(s)?.third ?: 0
        if (who == 0 || who == 2) store.playClip("chip_stack_clink_02.wav", 3, .25f); swept = s.cards.size
        if (who % 2 == 0 && plan != null) plan?.let { p -> sparks.burst(p.taken(who) + Offset(p.cw * .5f, p.ch * .5f), SpadesSilver, p.cw * .35f, 8, .8f) }
    }
    LaunchedEffect(session, now.step, dealing, gather, swept, finished) {
        val s = now; if (dealing || gather || finished || s.turn == 0 || !(s.phase == SpadesPhase.BID || s.phase == SpadesPhase.PLAY) || s.cards.size % 4 == 0 && s.cards.size > swept) return@LaunchedEffect
        tablePause(if (s.phase == SpadesPhase.BID) 700 else 560)
        val next = withContext(Dispatchers.Default) { SpadesBot.act(s, skill, CardRandom(s.luck * 7 + s.step)) }
        if (now === s) apply(next)
    }
    LaunchedEffect(session, now.handNo, now.phase, swept) {
        val s = now; if (s.phase != SpadesPhase.OVER || s.cards.size > swept || finished || panel) return@LaunchedEffect
        tablePause(500); val us = s.gained[0]
        if (us > 0) { store.playClip("marimba_win_note.wav", 6, .4f); cheer = if (s.bids[0] == 0 && s.won[0] == 0) "Nil made!" else "Bid made!"; plan?.let { p -> sparks.burst(p.mid, SpadesSilver, p.cw * .8f, 18, 1.1f) } } else store.playEffect(FoleyEffect.CARD_SNAP)
        tablePause(1300); cheer = null
        if (Spades.gameOver(s)) {
            val win = Spades.youWon(s)
            if (endless) { store.updateVaultBestScore(game, s.wonGames); cheer = if (win) "Game won!" else "They take the game"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; panel = true }
            else { cheer = if (win) "You win the game!" else "They win the game"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true
                if (win) store.recordVaultWin(game, s.scores[0].coerceAtLeast(1), "Level $level won!", Spades.stars(s)) else store.recordVaultLoss(game, "They reached ${s.scores[1]}", "Your team had ${s.scores[0]}. Bid a little lower and try again.") }
        } else panel = true
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · games won ${now.wonGames}" else "Level $level · first team to ${now.goal}", ((now.scores[0].coerceAtLeast(0)).toFloat() / now.goal).coerceIn(0f, 1f), listOf("us" to "${now.scores[0]}", "them" to "${now.scores[1]}", "bags" to "${now.bags[0]}"), wide) },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || bidHint != null, ready = yours) { help() } },
                { ToolTile(it, Icons.Rounded.History, "Last trick", active = peek, ready = Spades.lastTrick(now) != null && now.phase == SpadesPhase.PLAY && ready) { peek = !peek; store.playTap(); if (peek) scope.launch { tablePause(2600); peek = false } } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && !gather && (now.phase == SpadesPhase.SETUP || now.phase == SpadesPhase.OVER)) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.NIGHT); val shown = remember(motion) { arrayOfNulls<Any>(6) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != sel || shown[4] != swept || shown[5] != peek) {
                    val fresh = dealing && (shown[0] as? SpadesState)?.let { it.handNo != now.handNo || it.phase == SpadesPhase.SETUP } != false
                    if (fresh) { var z = 0; for (c in now.hands.flatten()) motion.put(c, here.mid - Offset(here.cw / 2f, here.ch / 2), false, 60 + z++) }
                    motion.settle(spadesPlaces(here, now, sel, gather, fresh, swept, peek), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = sel; shown[4] = swept; shown[5] = peek
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (now.turn != 0 && ready && (now.phase == SpadesPhase.BID || now.phase == SpadesPhase.PLAY)) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint != null) rememberInfiniteTransition().animateFloat(.3f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val selLatest by rememberUpdatedState(sel)
            ParlourFelt(ParlourCloth.SLATE, Modifier.fillMaxSize(), shape = FeltShape.OVAL, markAt = Offset(here.mid.x / area.width, here.mid.y / area.height), mark = { c, r, col -> spadesMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = spadesWords(now, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }
                    Key.DirectionLeft, Key.DirectionRight -> { val cs = latest.hands.getOrNull(0) ?: emptyList(); if (cs.isNotEmpty()) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                    Key.Enter, Key.Spacebar -> { sel?.let { play(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.hands.isEmpty() || s.phase != SpadesPhase.PLAY && s.phase != SpadesPhase.BID) return@awaitEachGesture
                            val h = s.hands[0]; val xs = here.hand(h.size)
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
                            if ((at.y < here.handY - here.ch * .35f)) play(card) else { sel = null; motion.settle(spadesPlaces(here, latest, null, gather, false, swept, peek), here.cw.toFloat()) }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { spadesTrickRing(here, now, ink) }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c == hint) drawCardGlow(art, at, pulse?.value ?: .8f) }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 1..3) {
                        val b = now.bids.getOrElse(p) { -1 }; val line = when { now.phase == SpadesPhase.SETUP -> CasinoRivals[faces[p - 1]].style; b < 0 -> if (now.phase == SpadesPhase.BID) "Thinking" else ""; else -> "${if (b == 0) "Nil" else "Bid $b"} · won ${now.won[p]}" }
                        parlourSeat(faces[p - 1], here.seats[p], here.r, if (p == 2) "${nameOf(p)} (partner)" else nameOf(p), line.ifEmpty { null }, ink,
                            mood = if (now.phase == SpadesPhase.OVER) (if (now.gained[p % 2] > 0) .9f else -.3f) else 0f, think = if (now.turn == p) think?.value ?: 0f else 0f,
                            active = if (now.turn == p && ready && now.phase != SpadesPhase.OVER && now.phase != SpadesPhase.SETUP) 1f else 0f, accent = if (p == 2) SpadesUs else SpadesThem, dealer = now.dealer == p && now.phase != SpadesPhase.SETUP)
                    }
                    for ((who, text) in bubbles) { val at = if (who == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[who]; parlourBubble(text, at + Offset(0f, if (who == 0) 0f else -here.r * 1.55f), if (who == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                    spadesStatus(here, now, yours, sel, ink, ::nameOf, trickDone)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == SpadesPhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { SpadesSetup(now.goal, endless) { start(it) } }
            AnimatedVisibility(yours && now.phase == SpadesPhase.BID, Modifier.align(if (wide) Alignment.Center else Alignment.Center).padding(bottom = with(LocalDensity.current) { (here.ch * .6f).toDp() }), enter = scaleIn(spring(.65f, 380f), .85f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                SpadesBidPad(now, bidHint, SpadesBot.count(now.hands.getOrElse(0) { emptyList() })) { bid(it) } }
            AnimatedVisibility(panel && now.phase == SpadesPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { SpadesPanel(now, ::nameOf) { start() } }
        }
    }
}

private fun spadesPlaces(p: ParlourFourPlan, s: SpadesState, sel: Card?, gather: Boolean, fresh: Boolean, swept: Int, peek: Boolean): List<Placed> = buildList {
    val deck = Cards.deck()
    if (gather || s.phase == SpadesPhase.SETUP || s.hands.isEmpty()) { deck.forEachIndexed { i, c -> add(Placed(c, p.mid - Offset(p.cw / 2f, p.ch / 2) + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val dealt = HashMap<Card, Float>(); if (fresh) for (i in 0 until 13) for (k in 0 until 4) { val who = (s.dealer + 1 + k) % 4; s.hands[who].getOrNull(i)?.let { dealt[it] = (i * 4 + k) * (1.1f / 52) } }
    val legal = Spades.legal(s, 0).toSet(); val playing = s.turn == 0 && s.phase == SpadesPhase.PLAY && !(s.cards.size % 4 == 0 && s.cards.size > swept)
    val h = s.hands[0]; val xs = p.hand(h.size)
    h.forEachIndexed { i, c -> val lift = if (c == sel) p.ch * .16f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), true, 400 + i, dealt[c] ?: 0f, dim = playing && c !in legal)) }
    for (q in 1..3) { val hs = s.hands[q]; val tilt0 = when (q) { 1 -> 90f; 3 -> -90f; else -> 180f }
        parlourBacks(hs.size, p.backsAt(q, hs.size), p.cw * p.small, p.backSpread(q, hs.size)).forEachIndexed { i, (c, tilt) -> val card = hs.sortedBy { it.id }[i]; add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2), false, 100 + q * 15 + i, dealt[card] ?: 0f, tilt = tilt0 + tilt, size = p.small)) } }
    // Tricks: the one on the table in the middle, the earlier ones stacked by whoever took them.
    val shownFrom = when { s.cards.size % 4 != 0 -> s.cards.size - s.cards.size % 4; s.cards.size > swept -> s.cards.size - 4; else -> s.cards.size }
    for (i in 0 until shownFrom) { val start = i - i % 4; val cs = s.cards.subList(start, start + 4); val who = s.seats[start + ParlourTricks.taker(cs, 0)]; val k = (i / 4).toFloat()
        add(Placed(s.cards[i], p.taken(who) + Offset(k * 1.2f * p.dp, -k * 1.2f * p.dp), false, 20 + i, 0f, tilt = if (who % 2 == 1) 90f else 0f, size = .5f)) }
    for (i in shownFrom until s.cards.size) add(Placed(s.cards[i], p.inTrick(s.seats[i]), true, 300 + i - shownFrom, 0f, tilt = ((s.cards[i].id * 29) % 9 - 4) * 1.4f))
    if (peek) Spades.lastTrick(s)?.let { (cs, ss, _) -> if (s.cards.size % 4 == 0) Unit else cs.forEachIndexed { i, c -> removeAll { it.card == c }; add(Placed(c, p.inTrick(ss[i]) - Offset(0f, p.ch * .2f), true, 320 + i, 0f, size = .8f)) } }
}

/** A ring round the middle of the table, brighter when it is your lead. */
private fun DrawScope.spadesTrickRing(p: ParlourFourPlan, s: SpadesState, ink: TextMeasurer) {
    if (s.phase == SpadesPhase.SETUP) return
    val r = p.ch * .95f; drawCircle(Color.White.copy(alpha = .05f), r, p.mid); drawCircle(SpadesSilver.copy(alpha = .22f), r, p.mid, style = Stroke(1.5f * p.dp))
}

private fun DrawScope.spadesStatus(p: ParlourFourPlan, s: SpadesState, yours: Boolean, sel: Card?, ink: TextMeasurer, name: (Int) -> String, trickDone: Boolean) {
    if (s.phase == SpadesPhase.SETUP || s.hands.isEmpty()) return
    val y = p.handY - p.ch * .32f; val b = s.bids[0]
    val line = when {
        s.phase == SpadesPhase.OVER -> if (s.gained[0] > 0) "Your team scores ${s.gained[0]}" else "Your team scores ${s.gained[0]}"
        trickDone -> Spades.lastTrick(s)?.let { "${name(it.third)} ${if (it.third == 0) "take" else "takes"} the trick" } ?: ""
        s.phase == SpadesPhase.BID -> if (yours) "How many tricks will you take?" else "${name(s.turn)} is bidding"
        !yours -> "${name(s.turn)} to play"
        sel != null -> "Tap it again or drag it up to play"
        Spades.trick(s).isEmpty() -> "Your lead"
        else -> "Your turn: follow suit if you can"
    }
    val mine = if (b >= 0) "${if (b == 0) "Nil" else "Bid $b"} · won ${s.won[0]}" else null; val at = parlourMinePillAt(p, s.hands[0].size, y)
    parlourPill(if (mine != null && at == null && s.phase == SpadesPhase.PLAY) "$line · ${mine.lowercase()}" else line, Offset(p.size.width / 2, y - 16 * p.dp), ink)
    if (mine != null && at != null) parlourPill(mine, at, ink, SpadesUs, Color(0xFF14382A))
}

/** A large spade drawn in the leather, with a silver line round it. */
private fun DrawScope.spadesMark(c: Offset, r: Float, col: Color) {
    val k = r * .55f; val p = Path().apply {
        moveTo(c.x, c.y - k); cubicTo(c.x + k * .2f, c.y - k * .55f, c.x + k * .95f, c.y - k * .25f, c.x + k * .85f, c.y + k * .25f)
        cubicTo(c.x + k * .75f, c.y + k * .7f, c.x + k * .2f, c.y + k * .7f, c.x + k * .05f, c.y + k * .35f); lineTo(c.x + k * .3f, c.y + k * .95f); lineTo(c.x - k * .3f, c.y + k * .95f); lineTo(c.x - k * .05f, c.y + k * .35f)
        cubicTo(c.x - k * .2f, c.y + k * .7f, c.x - k * .75f, c.y + k * .7f, c.x - k * .85f, c.y + k * .25f); cubicTo(c.x - k * .95f, c.y - k * .25f, c.x - k * .2f, c.y - k * .55f, c.x, c.y - k); close() }
    drawPath(p, col.copy(alpha = col.alpha * .6f)); drawPath(p, col, style = Stroke(r * .015f)); drawCircle(col, r, c, style = Stroke(r * .012f)); drawCircle(col, r * 1.06f, c, style = Stroke(r * .006f))
}

@Composable
private fun SpadesSetup(goal: Int, endless: Boolean, go: (Boolean) -> Unit) {
    var short by remember { mutableStateOf(goal <= 250) }
    ParlourPanel("Spades with a partner", "You and your partner sit across the table. ${if (endless) "Game after game, as long as you like." else "Choose how long a game lasts."}") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { LookChip("Short · 250", short, Modifier.weight(1f)) { short = true }; LookChip("Full · 500", !short, Modifier.weight(1f)) { short = false } }
        LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(short) }
    }
}

/** Fourteen round buttons, Nil to 13, with the hint glowing and your partner's bid beside. */
@Composable
private fun SpadesBidPad(s: SpadesState, hint: Int?, count: Float, bid: (Int) -> Unit) {
    var pick by remember(s.handNo) { mutableStateOf<Int?>(null) }; LaunchedEffect(hint) { if (hint != null) pick = hint }
    val mate = s.bids[2]
    ParlourPanel("Your bid", if (mate >= 0) "Your partner bid ${if (mate == 0) "nil" else "$mate"}." else "You bid first for your team.", width = 320.dp) {
        for (row in 0..2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in 0..4) { val n = row * 5 + k; if (n > 13) Spacer(Modifier.weight(1f)) else LookChip(if (n == 0) "Nil" else "$n", pick == n, Modifier.weight(1f)) { pick = n } }
        }
        Text("Your sure tricks look like about ${kotlin.math.round(count).toInt()}.", fontSize = 13.sp, color = Look.InkSoft)
        LookButton(pick?.let { if (it == 0) "Bid nil" else "Bid $it" } ?: "Choose a number", Modifier.fillMaxWidth(), height = 48.dp) { pick?.let(bid) }
    }
}

@Composable
private fun SpadesPanel(s: SpadesState, name: (Int) -> String, next: () -> Unit) {
    val over = Spades.gameOver(s)
    fun bidOf(t: Int) = listOf(t, t + 2).joinToString(" + ") { if (s.bids[it] == 0) "nil" else "${s.bids[it]}" }
    ParlourPanel(if (over) (if (Spades.youWon(s)) "You win the game" else "They win the game") else if (s.gained[0] >= 0) "Hand ${s.handNo}: well bid" else "Hand ${s.handNo}: set", "Bags: ten over your bids cost 100 points.") {
        ParlourScores(listOf("", "Bid", "Won", "Hand", "Total"), listOf(
            listOf("Us", bidOf(0), "${s.won[0] + s.won[2]}", "${if (s.gained[0] > 0) "+" else ""}${s.gained[0]}", "${s.scores[0]}"),
            listOf("Them", bidOf(1), "${s.won[1] + s.won[3]}", "${if (s.gained[1] > 0) "+" else ""}${s.gained[1]}", "${s.scores[1]}")), mark = 0)
        Text("Bags now: you ${s.bags[0]}, them ${s.bags[1]}", fontSize = 13.sp, color = Look.InkSoft)
        LookButton(if (over) "New game" else "Next hand", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun spadesWords(s: SpadesState, name: (Int) -> String) = buildString {
    append("Spades. Your team ${s.scores[0]}, them ${s.scores[1]}. "); if (s.hands.isEmpty()) return@buildString
    for (p in 0..3) if (s.bids[p] >= 0) append("${name(p)} bid ${if (s.bids[p] == 0) "nil" else s.bids[p]} and won ${s.won[p]}. ")
    val t = Spades.trick(s); if (t.isNotEmpty()) append("On the table: ${t.joinToString { it.words }}. ")
    append("Your cards: ${s.hands[0].joinToString { it.words }}. "); append(if (s.turn == 0) "Your turn." else "${name(s.turn)} to play.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.spadesCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3B4250), Color(0xFF15181E)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.spadesCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.NIGHT)

internal val SpadesGuide = listOf(
    GuidePage("Bid your tricks", "Everyone says how many tricks they will take. Your bid and your partner's are added up.", 3.4f) { t, ink ->
        spadesCloth(); val a = spadesCards(size.width * .14f, ink); Cards.list("AS KH QS 7D 4C").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .2f + i * a.w * .62f, size.height * .52f), 1f, 0f, (i - 2) * 5f) }
        val k = parlourEase(t, .4f, 1.1f); val c = Offset(size.width * .5f, size.height * .28f); drawCircle(Color(0xFFFFFBF2), size.width * .09f * (.6f + .4f * k), c); clothWords("3", c, size.width * .07f * k, Color(0xFF3F1B45), ink)
        clothWords("Bid", Offset(size.width * .5f, size.height * .1f), size.width * .045f, SpadesSilver, ink)
    },
    GuidePage("Follow suit", "Play a card of the suit that was led if you can. The highest card of that suit takes the trick.", 3.2f) { t, ink ->
        spadesCloth(); val a = spadesCards(size.width * .16f, ink); val c = Offset(size.width * .5f, size.height * .45f)
        val cs = Cards.list("9H QH 4H KH"); val at = listOf(Offset(0f, a.h * .35f), Offset(-a.w * .8f, 0f), Offset(0f, -a.h * .35f), Offset(a.w * .8f, 0f))
        cs.forEachIndexed { i, card -> val k = parlourEase(t, .2f + i * .35f, .5f + i * .35f); if (k > 0f) drawCard(a, card, c + at[i] * k + Offset(-a.w / 2f, -a.h / 2f) + Offset(0f, (1 - k) * size.height * .3f), 1f, parlourHump(k) * .4f, 0f) }
        val w = parlourEase(t, 1.8f, 2.2f); if (w > 0f) drawWinGlow(c + at[3], a.w * .9f, w, SpadesSilver)
    },
    GuidePage("Spades always win", "With none of the suit led, a spade takes the trick. Spades cannot be led until one has been played.", 3.4f) { t, ink ->
        spadesCloth(); val a = spadesCards(size.width * .16f, ink); val c = Offset(size.width * .5f, size.height * .45f)
        drawCard(a, Cards.of("AD"), c + Offset(-a.w * 1.3f, -a.h / 2f), 1f); drawCard(a, Cards.of("KD"), c + Offset(-a.w * .5f, -a.h / 2f - a.h * .1f), 1f)
        val k = parlourEase(t, .6f, 1.3f); drawCard(a, Cards.of("2S"), c + Offset(a.w * .3f, -a.h / 2f) + Offset(0f, (1 - k) * size.height * .35f), 1f, parlourHump(k) * .4f, (1 - k) * 10f)
        val w = parlourEase(t, 1.6f, 2f); if (w > 0f) drawWinGlow(c + Offset(a.w * .8f, 0f), a.w.toFloat(), w, SpadesSilver)
    },
    GuidePage("Make it, not much more", "Make your bid for ten points a trick. Each extra trick is a bag; ten bags cost a hundred. Nil scores a hundred if you take none.", 3.6f) { t, ink ->
        spadesCloth(); val n = (t * 3.2f).toInt().coerceAtMost(10); val c = Offset(size.width * .5f, size.height * .55f)
        for (i in 0 until n) { val q = Offset(size.width * (.2f + (i % 5) * .15f), size.height * (.32f + (i / 5) * .2f)); drawRoundRect(Color(0xFFC9A46A), q - Offset(size.width * .05f, size.width * .04f), Size(size.width * .1f, size.width * .085f), CornerRadius(size.width * .02f)); drawCircle(Color(0xFF8A6A3A), size.width * .012f, q - Offset(0f, size.width * .03f)) }
        if (n >= 10) clothWords("-100", c + Offset(0f, size.height * .3f), size.width * .07f, Color(0xFFFF9A8A), ink)
    }
)

/** The ace of spades on a fan of the other three aces. */
internal fun DrawScope.spadesCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = spadesCards(u * .3f, ink); val c = Offset(center.x, center.y + u * .04f)
    drawWinGlow(c, u * .5f, .45f, SpadesSilver)
    listOf("AD", "AC", "AH").forEachIndexed { i, s -> val q = i - 1f; drawCard(a, Cards.of(s), Offset(c.x - a.w / 2 + q * a.w * .45f, c.y - a.h / 2 + kotlin.math.abs(q) * a.h * .05f), 1f, .1f, q * 14f) }
    drawCard(a, Cards.of("AS"), Offset(c.x - a.w / 2, c.y - a.h / 2 - u * .05f), 1f, .4f, 0f)
}
