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
internal fun EuchreGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { EuchreTable(game, state, store, mode) }
}

private val EuchreBrass = Color(0xFFF3D27A)
private val EuchreMine = Color(0xFF9FD8FF)

@Composable
private fun EuchreTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val endless = mode == BoardMode.ENDLESS; val friends = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<EuchreState>(store, slot, session) { it.endless == endless && it.friends == friends && (mode != BoardMode.LEVELS || it.level == level) && (it.phase == EuchrePhase.SETUP || it.hands.size == 4 && it.up != null) && !Euchre.gameOver(it) }
    var now by remember(session) { mutableStateOf(saved ?: Euchre.new(level, endless, Random.nextLong(), friends, 2)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }; val pops = rememberLoungePops()
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var swept by remember(session) { mutableStateOf(now.cards.size) }; var hint by remember(session) { mutableStateOf<Card?>(null) }; var callHint by remember(session) { mutableStateOf<String?>(null) }
    var panel by remember(session) { mutableStateOf(saved?.phase == EuchrePhase.OVER) }; var peek by remember(session) { mutableStateOf(false) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var seen by remember(session) { mutableStateOf(if (friends) -1 else 0) }
    val faces = remember(level, mode) { val l = if (mode == BoardMode.LEVELS) level else 3; listOf((l + 2) % 6, (l + 5) % 6, (l + 1) % 6, (l + 3) % 6) }
    val skill = when (mode) { BoardMode.LEVELS -> EuchreBot.skill(level); BoardMode.ENDLESS -> .8f; else -> .65f }
    fun human(p: Int) = Euchre.human(now, p)
    fun nameOf(p: Int) = if (friends && human(p)) loungePersonName(p) else if (p == 0) "You" else CasinoRivals[faces[p]].name
    val per = Euchre.perTrick(now)
    val trickDone = now.phase.let { it == EuchrePhase.PLAY || it == EuchrePhase.OVER } && now.cards.size % per == 0 && now.cards.size > swept
    val ready = !dealing && !gather && !trickDone
    val acting = now.phase == EuchrePhase.ORDER || now.phase == EuchrePhase.NAME || now.phase == EuchrePhase.DISCARD || now.phase == EuchrePhase.PLAY
    val covered = friends && acting && ready && human(now.turn) && now.turn != seen
    val viewer = if (friends) (if (seen >= 0) seen else 0) else 0
    val open = !friends || seen == viewer && !covered
    val yours = acting && ready && !covered && human(now.turn) && now.turn == viewer
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1500); bubbles.remove(b) } }
    fun apply(next: EuchreState) {
        val before = now; hint = null; callHint = null; if (sel != null && next.hands.getOrNull(viewer)?.contains(sel) != true) sel = null
        if ((before.phase == EuchrePhase.ORDER || before.phase == EuchrePhase.NAME) && next.said.isNotEmpty()) {
            val p = before.turn; say(p, next.said + if (next.alone && !before.alone) ", alone!" else "")
            if (next.trump >= 0 && before.trump < 0) { store.playChipClink(); store.playClip("chip_stack_clink_02.wav", 2, .3f) } else store.playTap()
        }
        if (next.cards.size > before.cards.size || before.phase == EuchrePhase.DISCARD && next.phase != before.phase) store.playCardSlide()
        now = next
    }
    fun mine() = yours
    fun play(c: Card) {
        if (!mine()) return
        when (now.phase) {
            EuchrePhase.DISCARD -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(Euchre.discard(now, c)) }
            EuchrePhase.PLAY -> {
                if (c !in Euchre.legal(now)) { motion.shake(listOf(c)); store.playTap(); val t = Euchre.trick(now); val led = Euchre.suitOf(t[0], now.trump); say(viewer, if (led == now.trump) "Follow trumps" else "Follow ${Cards.SuitWords[led]}"); return }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(Euchre.play(now, c))
            }
            else -> {}
        }
    }
    fun tapCard(c: Card) { if (!mine() || now.phase != EuchrePhase.PLAY && now.phase != EuchrePhase.DISCARD) { sel = if (sel == c) null else c; store.playCardSlide(); return }; if (sel == c) play(c) else { sel = c; store.playCardSlide() } }
    fun order(yes: Boolean, alone: Boolean) { if (!mine() || now.phase != EuchrePhase.ORDER) return; haptic.performHapticFeedback(HapticFeedbackType.LongPress); apply(Euchre.order(now, yes, alone)) }
    fun name(suit: Int?, alone: Boolean) { if (!mine() || now.phase != EuchrePhase.NAME) return; haptic.performHapticFeedback(HapticFeedbackType.LongPress); apply(Euchre.name(now, suit, alone)) }
    fun help() {
        if (!mine()) return; now = now.copy(hints = now.hints + 1); store.playTap(); val v = EuchreBot.view(now, viewer); val r = CardRandom(now.step.toLong())
        when (now.phase) {
            EuchrePhase.ORDER -> { val (yes, alone) = EuchreBot.order(v, 1f, r); callHint = if (!yes) "Pass" else if (alone) "Order it up and go alone" else if (viewer == now.dealer) "Pick it up" else "Order it up" }
            EuchrePhase.NAME -> { val (suit, alone) = EuchreBot.name(v, 1f, r, Euchre.mustName(now)); callHint = if (suit == null) "Pass" else "Name ${Cards.SuitWords[suit]}" + if (alone) " and go alone" else "" }
            EuchrePhase.DISCARD -> { val c = EuchreBot.discard(EuchreBot.view(now, now.dealer)); hint = c; sel = c }
            EuchrePhase.PLAY -> { val c = EuchreBot.play(v, 1f, r); hint = c; sel = c }
            else -> {}
        }
        if (hint != null) scope.launch { val h = hint; tablePause(3200); if (hint == h) hint = null }
    }
    fun start(people: Int? = null) {
        if (gather || dealing) return; panel = false
        scope.launch {
            if (now.phase != EuchrePhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(500) }
            val base = if (people != null && now.phase == EuchrePhase.SETUP) now.copy(people = people) else now
            val next = Euchre.deal(base); swept = 0; if (friends) seen = -1; now = next; dealing = true; gather = false
        }
    }
    fun restart() { if (gather || dealing) return; panel = false; finished = false; now = Euchre.new(level, endless, Random.nextLong(), friends, now.people).copy(showMoves = now.showMoves, games = now.games, wonGames = now.wonGames); swept = 0; seen = if (friends) -1 else 0 }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(8) { tablePause(90); store.playCardSlide() }; tablePause(600); dealing = false }
    LaunchedEffect(session, now.cards.size) {
        val s = now; val n = Euchre.perTrick(s); if (s.cards.isEmpty() || s.cards.size % n != 0 || s.cards.size <= swept) return@LaunchedEffect
        tablePause(900); val who = Euchre.lastTrick(s)?.third ?: 0; val ours = Euchre.team(who) == Euchre.team(viewer)
        if (ours) store.playClip("chip_stack_clink_02.wav", 3, .25f); swept = s.cards.size
        plan?.let { p -> pops.add("+1 trick", loungeAbove(p, loungeSpot(who, viewer, 4)), if (ours) Color(0xFF7CF0A8) else EuchreBrass) }
        if (ours) plan?.let { p -> val at = loungeTaken(p, loungeSpot(who, viewer, 4)); sparks.burst(at + Offset(p.cw * .25f, p.ch * .25f), EuchreBrass, p.cw * .35f, 8, .8f) }
    }
    LaunchedEffect(session, now.step, dealing, gather, swept, finished) {
        val s = now; if (dealing || gather || finished || Euchre.human(s, s.turn) || !(s.phase == EuchrePhase.ORDER || s.phase == EuchrePhase.NAME || s.phase == EuchrePhase.DISCARD || s.phase == EuchrePhase.PLAY)) return@LaunchedEffect
        if (s.phase == EuchrePhase.PLAY && s.cards.isNotEmpty() && s.cards.size % Euchre.perTrick(s) == 0 && s.cards.size > swept) return@LaunchedEffect
        tablePause(when (s.phase) { EuchrePhase.ORDER, EuchrePhase.NAME -> 800; EuchrePhase.DISCARD -> 700; else -> 560 })
        val next = withContext(Dispatchers.Default) { EuchreBot.act(s, skill, CardRandom(s.luck * 7 + s.step)) }
        if (now === s) apply(next)
    }
    LaunchedEffect(session, now.handNo, now.phase, swept) {
        val s = now; if (s.phase != EuchrePhase.OVER || s.cards.size > swept || finished || panel) return@LaunchedEffect
        tablePause(400); val mt = Euchre.team(s.maker); val us = Euchre.team(viewer); val euchred = s.tricks[mt] < 3; val march = s.tricks[mt] == 5
        val line = when { euchred -> if (mt == us) "Euchred!" else "We euchred them!"; march -> if (mt == us) "A march!" else "They took all five"; else -> if (mt == us) "Made it" else "They made it" }
        val good = s.gained[us] > 0
        plan?.let { p -> val t = if (s.gained[0] > 0) 0 else 1; pops.add("+${s.gained[t]} ${if (t == us) "us" else "them"}", p.mid + Offset(0f, p.ch * .9f), if (t == us) Color(0xFF7CF0A8) else Color(0xFFFF9A8A), big = true) }
        if (good) { store.playClip("marimba_win_note.wav", 6, .4f); plan?.let { p -> sparks.burst(p.mid, EuchreBrass, p.cw * .8f, 18, 1.1f) } } else store.playEffect(FoleyEffect.CARD_SNAP)
        cheer = if (friends) (if (euchred) "Euchred!" else if (march) "A march!" else "Made it") else line; tablePause(1300); cheer = null
        if (Euchre.gameOver(s)) {
            val win = Euchre.youWon(s)
            when (mode) {
                BoardMode.LEVELS -> { cheer = if (win) "You win the game!" else "They win the game"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true
                    if (win) store.recordVaultWin(game, s.scores[0], "Level $level won!", Euchre.stars(s)) else store.recordVaultLoss(game, "They reached ${s.goal}", "You and ${nameOf(2)} scored ${s.scores[0]}. Order up only with two or three good trumps, and try again.") }
                BoardMode.ENDLESS -> { store.updateVaultBestScore(game, s.wonGames); cheer = if (win) "Game won!" else "They take this one"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; panel = true }
                else -> { cheer = "${euchreTeamName(if (s.scores[0] > s.scores[1]) 0 else 1, ::nameOf)} win!"; store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; panel = true }
            }
        } else panel = true
    }

    CardRoom(
        top = { m, wide ->
            val title = when (mode) { BoardMode.LEVELS -> "Level $level · first to ${now.goal}"; BoardMode.ENDLESS -> "Endless · games won ${now.wonGames}"; else -> "Friends · first to ${now.goal}" }
            val us = Euchre.team(viewer)
            SlimGoal(m, title, (now.scores[us].toFloat() / now.goal).coerceIn(0f, 1f), listOf("us" to "${now.scores[us]}", "them" to "${now.scores[1 - us]}", "tricks" to (if (now.phase == EuchrePhase.PLAY || now.phase == EuchrePhase.OVER) "${now.tricks[us]}–${now.tricks[1 - us]}" else "–")), wide)
        },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || callHint != null, ready = yours) { help() } },
                { ToolTile(it, Icons.Rounded.History, "Last trick", active = peek, ready = Euchre.lastTrick(now) != null && now.phase == EuchrePhase.PLAY && ready && open) { peek = !peek; store.playTap(); if (peek) scope.launch { tablePause(2600); peek = false } } },
                { LoungeMovesTool(it, now.showMoves) { store.playTap(); now = now.copy(showMoves = !now.showMoves) } },
                { LoungeTableTool(it, store, game.id, mode, state.dailyModeActive, ready = !dealing && !gather, newGame = if (friends || endless) ({ restart() }) else null) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.NIGHT); val shown = remember(motion) { arrayOfNulls<Any>(9) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != sel || shown[4] != swept || shown[5] != peek || shown[6] != viewer || shown[7] != open || shown[8] != now.showMoves) {
                    val fresh = dealing && (shown[0] as? EuchreState)?.let { it.handNo != now.handNo || it.phase == EuchrePhase.SETUP } != false
                    if (fresh) { var z = 0; for (c in Euchre.pack()) motion.put(c, here.mid - Offset(here.cw / 2f, here.ch / 2), false, 60 + z++) }
                    motion.settle(euchrePlaces(here, now, viewer, open, sel, gather, fresh, swept, peek), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = sel; shown[4] = swept; shown[5] = peek; shown[6] = viewer; shown[7] = open; shown[8] = now.showMoves
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (!Euchre.human(now, now.turn) && ready && acting) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint != null) rememberInfiniteTransition().animateFloat(.3f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val selLatest by rememberUpdatedState(sel); val viewerLatest by rememberUpdatedState(viewer); val openLatest by rememberUpdatedState(open)
            LoungeFelt(LoungeLook.TAVERN, Modifier.fillMaxSize(), shape = FeltShape.OVAL, markAt = Offset(here.mid.x / area.width, here.mid.y / area.height), mark = { c, r, col -> euchreMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = euchreWords(now, viewer, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }
                    Key.DirectionLeft, Key.DirectionRight -> { val cs = latest.hands.getOrNull(viewerLatest) ?: emptyList(); if (cs.isNotEmpty() && openLatest) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                    Key.Enter, Key.Spacebar -> { sel?.let { play(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here, session, viewer, yours) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.hands.isEmpty() || !openLatest || s.phase == EuchrePhase.SETUP || s.phase == EuchrePhase.OVER) return@awaitEachGesture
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
                            if (latest.hands.getOrNull(viewerLatest)?.contains(card) == true) { sel = null; motion.settle(euchrePlaces(here, latest, viewerLatest, openLatest, null, gather, false, swept, peek), here.cw.toFloat()) }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { euchreRing(here, now, ink, viewer, ::nameOf) }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c == hint) drawCardGlow(art, at, pulse?.value ?: .8f) }
                Canvas(Modifier.fillMaxSize()) {
                    val sitting = Euchre.out(now)
                    for (p in 0..3) {
                        if (p == viewer) continue
                        val spot = loungeSpot(p, viewer, 4)
                        val line = when {
                            now.phase == EuchrePhase.SETUP -> if (friends && human(p)) "Person" else if (Euchre.team(p) == Euchre.team(viewer)) "Partner" else CasinoRivals[faces[p]].style
                            p == sitting -> "Sitting out"
                            p == now.maker -> if (now.alone) "Alone" else "Maker"
                            Euchre.team(p) == Euchre.team(viewer) -> "Partner"
                            else -> null
                        }
                        parlourSeat(faces[p], here.seats[spot], here.r, nameOf(p), line, ink,
                            mood = if (now.phase == EuchrePhase.OVER) (if (now.gained[Euchre.team(p)] > 0) .9f else -.3f) else 0f, think = if (now.turn == p && !human(p)) think?.value ?: 0f else 0f,
                            active = if (now.turn == p && ready && acting) 1f else 0f, shut = p == sitting, accent = if (Euchre.team(p) == Euchre.team(viewer)) EuchreMine else EuchreBrass, dealer = now.dealer == p && now.phase != EuchrePhase.SETUP)
                    }
                    for ((who, text) in bubbles) { val spot = loungeSpot(who, viewer, 4); val at = if (spot == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[spot]; loungeBubble(text, at + Offset(0f, if (spot == 0) 0f else -here.r * 1.55f), if (spot == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                    euchreStatus(here, now, viewer, yours, covered, sel, ink, ::nameOf, trickDone)
                }
            }
            Canvas(Modifier.fillMaxSize()) { loungePops(pops, ink) }; SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == EuchrePhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { EuchreSetup(mode, level, now.people, now.goal) { start(it) } }
            AnimatedVisibility(yours && (now.phase == EuchrePhase.ORDER || now.phase == EuchrePhase.NAME), Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { (here.ch * 1.25f + 30 * here.dp).toDp() }), enter = scaleIn(spring(.65f, 380f), .85f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                EuchreCallPad(now, viewer, callHint, ::nameOf, { y, a -> order(y, a) }) { s, a -> name(s, a) } }
            AnimatedVisibility(panel && now.phase == EuchrePhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { EuchrePanel(now, viewer, friends, ::nameOf) { if (Euchre.gameOver(now)) restart() else start() } }
            if (covered && !panel) LoungePass(nameOf(now.turn), when (now.phase) { EuchrePhase.ORDER, EuchrePhase.NAME -> "Your turn to choose trumps or pass."; EuchrePhase.DISCARD -> "You picked up the card: put one away."; else -> "It is your turn to play." } + " Keep your cards hidden from the others.") { store.playCardSlide(); seen = now.turn }
        }
    }
}

private fun euchreTeamName(team: Int, name: (Int) -> String, short: Boolean = false): String {
    val a = name(team); val b = name(team + 2); val join = if (short) " & " else " and "
    fun cut(n: String) = if (short) n.replace("Player ", "P") else n
    return cut(a) + join + cut(b)
}

private fun euchrePlaces(p: ParlourFourPlan, s: EuchreState, viewer: Int, open: Boolean, sel: Card?, gather: Boolean, fresh: Boolean, swept: Int, peek: Boolean): List<Placed> = buildList {
    val pack = Euchre.pack()
    if (gather || s.phase == EuchrePhase.SETUP || s.hands.isEmpty()) { pack.forEachIndexed { i, c -> add(Placed(c, p.mid - Offset(p.cw / 2f, p.ch / 2) + packStep(i, p.cw, 6), false, i, (i % 8) * .02f)) }; return@buildList }
    val dealt = HashMap<Card, Float>(); if (fresh) for (i in 0 until 5) for (k in 0 until 4) { val who = (s.dealer + 1 + k) % 4; s.hands[who].getOrNull(i)?.let { dealt[it] = (i * 4 + k) * (1f / 20) } }
    val n = Euchre.perTrick(s)
    val playing = s.turn == viewer && s.phase == EuchrePhase.PLAY && !(s.cards.isNotEmpty() && s.cards.size % n == 0 && s.cards.size > swept)
    val legal = if (s.showMoves && playing && open) Euchre.legal(s, viewer).toSet() else null
    val h = s.hands[viewer]; val xs = p.hand(h.size)
    h.forEachIndexed { i, c -> val lift = if (c == sel && open) p.ch * .16f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), open, 400 + i, dealt[c] ?: 0f, dim = legal != null && c !in legal)) }
    for (q in 0..3) { if (q == viewer) continue; val spot = loungeSpot(q, viewer, 4); val hs = s.hands[q]; val tilt0 = when (spot) { 1 -> 90f; 3 -> -90f; else -> 180f }; val out = q == Euchre.out(s)
        parlourBacks(hs.size, p.backsAt(spot, hs.size), p.cw * p.small, p.backSpread(spot, if (out) 1 else hs.size) * if (out) .3f else 1f).forEachIndexed { i, (c, tilt) -> val card = hs.sortedBy { it.id }[i]; add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2), false, 100 + spot * 15 + i, dealt[card] ?: 0f, tilt = tilt0 + tilt, size = p.small, dim = out)) } }
    // The kitty: in the middle while trumps are chosen, the turned card face up on it; then beside the trick area.
    val held = (s.hands.flatten() + s.cards).toSet(); val kitty = pack.filter { it !in held }.sortedBy { if (it == s.up) 1 else 0 }
    val choosing = s.phase == EuchrePhase.ORDER || s.phase == EuchrePhase.NAME
    val kAt = if (choosing) p.mid - Offset(p.cw / 2f, p.ch / 2) else p.mid + Offset(-p.cw * 2.2f, -p.ch * 1.05f).let { if (p.wide) Offset(-p.cw * 2.6f, -p.ch * .7f) else it } - Offset(p.cw / 2f, p.ch / 2)
    kitty.forEachIndexed { i, c -> val faceUp = c == s.up && s.phase == EuchrePhase.ORDER; add(Placed(c, kAt + Offset(i * 1.2f * p.dp, -i * 1.2f * p.dp), faceUp, 30 + i, if (fresh) .95f + i * .03f else 0f, size = if (choosing) 1f else .5f, tilt = if (faceUp || choosing) 0f else 8f)) }
    val shownFrom = when { s.cards.size % n != 0 -> s.cards.size - s.cards.size % n; s.cards.size > swept -> s.cards.size - n; else -> s.cards.size }
    for (i in 0 until shownFrom) { val start = i - i % n; val cs = s.cards.subList(start, start + n); val who = s.seats[start + Euchre.taker(cs, s.trump)]; val spot = loungeSpot(who, viewer, 4); val k = (i / n).toFloat()
        add(Placed(s.cards[i], loungeTaken(p, spot) + Offset(k * 1.4f * p.dp, -k * 1.4f * p.dp), false, 20 + i, 0f, tilt = if (spot % 2 == 1) 90f else 0f, size = .5f)) }
    for (i in shownFrom until s.cards.size) add(Placed(s.cards[i], p.inTrick(loungeSpot(s.seats[i], viewer, 4)), true, 300 + i - shownFrom, 0f, tilt = ((s.cards[i].id * 29) % 9 - 4) * 1.4f))
    if (peek) Euchre.lastTrick(s)?.let { (cs, ss, _) -> if (s.cards.size % n == 0) Unit else cs.forEachIndexed { i, c -> removeAll { it.card == c }; add(Placed(c, p.inTrick(loungeSpot(ss[i], viewer, 4)) - Offset(0f, p.ch * .2f), true, 320 + i, 0f, size = .8f)) } }
}

/** A brass ring round the trick, and once trumps are chosen a cream medallion with the trump suit and who chose it. */
private fun DrawScope.euchreRing(p: ParlourFourPlan, s: EuchreState, ink: TextMeasurer, viewer: Int, name: (Int) -> String) {
    if (s.phase == EuchrePhase.SETUP) return
    val r = p.ch * .95f; drawCircle(Color.White.copy(alpha = .05f), r, p.mid); drawCircle(EuchreBrass.copy(alpha = .30f), r, p.mid, style = Stroke(1.5f * p.dp))
    if (s.trump < 0) return
    // The trump medallion sits just below the trick ring, with who chose it written beside it.
    val m = p.cw * .36f; val c = p.mid + if (p.wide) Offset(p.cw * 2.7f, -p.ch * .7f) else Offset(-p.cw * .35f, r + m + 8 * p.dp)
    drawCircle(Color.Black.copy(alpha = .3f), m, c + Offset(0f, 2 * p.dp)); drawCircle(Color(0xFFFFFBF0), m, c); drawCircle(EuchreBrass, m, c, style = Stroke(2.2f * p.dp)); drawCircle(Color(0xFF8A6A2A).copy(alpha = .4f), m * .84f, c, style = Stroke(p.dp))
    drawPip(s.trump, c - Offset(0f, m * .08f), m * .95f, if (s.trump == 1 || s.trump == 3) Color(0xFFC8283C) else Color(0xFF1E1E2A))
    parlourPill("Trumps · " + (if (name(s.maker) == "You") "you" else name(s.maker)) + if (s.alone) " alone" else "", if (p.wide) c + Offset(0f, m + 13 * p.dp) else c - Offset(m + p.cw * 1.05f, 0f), ink, cap = 11f)
}

private fun DrawScope.euchreStatus(p: ParlourFourPlan, s: EuchreState, viewer: Int, yours: Boolean, covered: Boolean, sel: Card?, ink: TextMeasurer, name: (Int) -> String, trickDone: Boolean) {
    if (s.phase == EuchrePhase.SETUP || s.hands.isEmpty()) return
    val y = p.handY - p.ch * .32f; val me = name(viewer); val up = s.up!!
    val line = when {
        s.phase == EuchrePhase.OVER -> { val mt = Euchre.team(s.maker); val words = if (s.tricks[mt] < 3) "euchred" else if (s.tricks[mt] == 5) "a march" else "made it"; "${s.tricks[mt]} tricks for the makers: $words" }
        trickDone -> Euchre.lastTrick(s)?.let { "${name(it.third)} ${if (it.third == viewer && me == "You") "take" else "takes"} the trick" } ?: ""
        covered -> "Waiting for ${name(s.turn)}"
        s.phase == EuchrePhase.ORDER -> if (yours) "Make ${Cards.SuitWords[up.suit]} trumps?" else "${name(s.turn)} is deciding"
        s.phase == EuchrePhase.NAME -> if (yours) (if (Euchre.mustName(s)) "You are the dealer: name trumps" else "Name trumps, or pass") else "${name(s.turn)} is deciding"
        s.phase == EuchrePhase.DISCARD -> if (yours) (if (sel != null) "Tap it again to put it away" else "Six cards: put one away") else "${name(s.dealer)} puts one away"
        !yours -> "${name(s.turn)} to play"
        sel != null -> "Tap it again or drag it up to play"
        Euchre.trick(s).isEmpty() -> "Your lead"
        else -> "Your turn"
    }
    val us = Euchre.team(viewer); val mine = if (s.phase == EuchrePhase.PLAY || s.phase == EuchrePhase.OVER) "Tricks: us ${s.tricks[us]}, them ${s.tricks[1 - us]}" else null; val at = parlourMinePillAt(p, s.hands[viewer].size, y)
    parlourPill(if (mine != null && at == null && s.phase == EuchrePhase.PLAY) "$line · ${mine.lowercase()}" else line, Offset(p.size.width / 2, y - 16 * p.dp), ink)
    if (mine != null && at != null) parlourPill(mine, at, ink, EuchreMine, Color(0xFF0E2A44))
}

/** A tavern sign in the cloth: two crossed jacks' swords inside a ring. */
private fun DrawScope.euchreMark(c: Offset, r: Float, col: Color) {
    drawCircle(col, r * 1.1f, c, style = Stroke(r * .014f)); drawCircle(col, r * .98f, c, style = Stroke(r * .006f))
    for (a in listOf(-38f, 38f)) withTransform({ rotate(a, c) }) {
        drawLine(col, Offset(c.x, c.y - r * .8f), Offset(c.x, c.y + r * .55f), r * .035f)
        drawLine(col, Offset(c.x - r * .16f, c.y + r * .42f), Offset(c.x + r * .16f, c.y + r * .42f), r * .045f)
        drawCircle(col, r * .05f, Offset(c.x, c.y + r * .66f))
    }
    for (i in 0..3) drawPip(i, c + listOf(Offset(0f, -r * .45f), Offset(r * .45f, 0f), Offset(0f, r * .45f), Offset(-r * .45f, 0f))[i], r * .16f, col)
}

@Composable
private fun EuchreSetup(mode: BoardMode, level: Int, people: Int, goal: Int, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(people.coerceIn(2, 4)) }
    when (mode) {
        BoardMode.FRIENDS -> ParlourPanel("Euchre with friends", "Pass the phone round. Players 1 and 3 are partners against 2 and 4; empty seats are played by the computer.") {
            LoungePeoplePicker(n, 2..4) { n = it }
            LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) }
        }
        else -> ParlourPanel("Euchre", if (mode == BoardMode.ENDLESS) "You and your partner across the table, game after game." else "You and your partner across the table. First team to $goal points wins level $level.") {
            LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(1) }
        }
    }
}

/** Ordering up or naming trumps: big plain buttons, and a switch to go alone. The hint, when asked for, is said above them. */
@Composable
private fun EuchreCallPad(s: EuchreState, viewer: Int, hint: String?, name: (Int) -> String, order: (Boolean, Boolean) -> Unit, pick: (Int?, Boolean) -> Unit) {
    var alone by remember(s.handNo, s.phase) { mutableStateOf(false) }; val up = s.up!!
    val dealerWord = if (viewer == s.dealer) "Pick it up" else if (Euchre.team(viewer) == Euchre.team(s.dealer)) "Order it up" else "Order it up"
    val head = if (s.phase == EuchrePhase.ORDER) "${Cards.SuitWords[up.suit].replaceFirstChar { it.uppercase() }} as trumps?" else "Name trumps"
    val line = hint?.let { "Hint: $it." } ?: if (s.phase == EuchrePhase.ORDER) (if (viewer == s.dealer) "You would take the ${up.words} into your hand." else "${name(s.dealer)} would take the ${up.words}.") else if (Euchre.mustName(s)) "Everyone passed, so the dealer must choose." else "Any suit but ${Cards.SuitWords[up.suit]}."
    ParlourPanel(head, line, width = 320.dp) {
        if (s.phase == EuchrePhase.ORDER) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LookButton("Pass", Modifier.weight(1f), quiet = true, height = 48.dp) { order(false, false) }
            LookButton(dealerWord, Modifier.weight(1.4f), height = 48.dp) { order(true, alone) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (suit in 0..3) if (suit != up.suit) LookButton("♠♥♣♦"[suit].toString(), Modifier.weight(1f), quiet = true, height = 52.dp) { pick(suit, alone) }
            }
            if (!Euchre.mustName(s)) LookButton("Pass", Modifier.fillMaxWidth(), quiet = true, height = 42.dp) { pick(null, false) }
        }
        LookChip(if (alone) "Going alone" else "Go alone", alone, Modifier.fillMaxWidth()) { alone = !alone }
    }
}

@Composable
private fun EuchrePanel(s: EuchreState, viewer: Int, friends: Boolean, name: (Int) -> String, next: () -> Unit) {
    val over = Euchre.gameOver(s); val win = if (s.scores[0] >= s.scores[1]) 0 else 1; val mt = Euchre.team(s.maker)
    val title = if (over) (if (!friends && win == 0) "You win the game" else "${euchreTeamName(win, name)} win") else "Hand ${s.handNo}"
    val line = if (over) "First to ${s.goal} points." else "${name(s.maker)} chose ${Cards.SuitWords[s.trump]}${if (s.alone) " alone" else ""} and took ${s.tricks[mt]} tricks."
    ParlourPanel(title, line, width = 320.dp) {
        ParlourScores(listOf("", "Tricks", "Hand", "Score"), (0..1).map { t -> listOf(euchreTeamName(t, name, short = true), "${s.tricks[t]}", if (s.gained[t] > 0) "+${s.gained[t]}" else "0", "${s.scores[t]}") }, mark = Euchre.team(viewer))
        LookButton(if (over) "New game" else "Next hand", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun euchreWords(s: EuchreState, viewer: Int, name: (Int) -> String) = buildString {
    append("Euchre. Your team ${s.scores[Euchre.team(viewer)]}, the others ${s.scores[1 - Euchre.team(viewer)]}. "); if (s.hands.isEmpty()) return@buildString
    if (s.trump >= 0) append("Trumps are ${Cards.SuitWords[s.trump]}. ") else s.up?.let { append("The turned card is the ${it.words}. ") }
    val t = Euchre.trick(s); if (t.isNotEmpty()) append("On the table: ${t.joinToString { it.words }}. ")
    append("Your cards: ${s.hands[viewer].joinToString { it.words }}. "); append(if (s.turn == viewer) "Your turn." else "${name(s.turn)} to play.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.euchreCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB84A4A), Color(0xFF4A1018)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.euchreCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.NIGHT)

internal val EuchreGuide = listOf(
    GuidePage("Partners across", "Four players, two teams. Only the nines to aces are used, five cards each.", 3.4f) { t, ink ->
        euchreCloth(); val a = euchreCards(size.width * .14f, ink); Cards.list("9C TD QS KH AC").forEachIndexed { i, c -> val k = parlourEase(t, .1f + i * .15f, .5f + i * .15f); drawCard(a, c, Offset(size.width * .2f + i * a.w * .62f, size.height * .52f + (1 - k) * size.height * .3f), k, 0f, (i - 2) * 5f) }
        clothWords("You  +  partner", Offset(size.width * .5f, size.height * .2f), size.width * .05f, EuchreBrass, ink)
    },
    GuidePage("Choose trumps", "A card is turned up. In turn, order it up as trumps or pass. If all pass, name another suit.", 3.6f) { t, ink ->
        euchreCloth(); val a = euchreCards(size.width * .18f, ink); val c = Offset(size.width * .5f - a.w / 2f, size.height * .3f)
        for (i in 0..2) drawCard(a, null, c + Offset(i * 2f, -i * 2f), 0f); val k = parlourEase(t, .3f, .9f); drawCard(a, Cards.of("JH"), c + Offset(6f, -6f), k, .2f, 0f)
        if (t > 1.4f) clothWords("Order it up!", Offset(size.width * .5f, size.height * .82f), size.width * .06f, Color.White, ink)
    },
    GuidePage("The bowers", "The jack of trumps is the best card, then the other jack of the same colour. Then ace, king, queen, ten, nine.", 3.8f) { t, ink ->
        euchreCloth(); val a = euchreCards(size.width * .15f, ink); val cs = Cards.list("JH JD AH KH QH")
        cs.forEachIndexed { i, c -> val k = parlourEase(t, .2f + i * .3f, .6f + i * .3f); val at = Offset(size.width * .08f + i * a.w * 1.12f, size.height * .4f); if (i < 2 && k > .9f) drawWinGlow(at + Offset(a.w / 2f, a.h / 2f), a.w * .8f, .6f, EuchreBrass); drawCard(a, c, at + Offset(0f, (1 - k) * size.height * .2f), 1f, if (i < 2) .3f else 0f, 0f) }
        clothWords("Right  ·  Left", Offset(size.width * .08f + a.w * 1.06f, size.height * .28f), size.width * .04f, EuchreBrass, ink)
    },
    GuidePage("Take three tricks", "Follow suit if you can. Makers need three tricks for a point; all five is a march for two. Fail and you are euchred: two to the others. First to ten wins (five on the first levels).", 4f) { t, ink ->
        euchreCloth(); val u = size.width
        listOf("1", "2", "2").forEachIndexed { i, s -> val k = parlourEase(t, .3f + i * .7f, .8f + i * .7f); val c = Offset(u * (.24f + i * .26f), size.height * .5f); drawCircle(Color(0xFFFFFBF2), u * .09f * (.6f + .4f * k), c); clothWords(s, c, u * .07f * k, Color(0xFF5C1620), ink) }
        listOf("3 tricks", "march", "euchred").forEachIndexed { i, s -> clothWords(s, Offset(u * (.24f + i * .26f), size.height * .76f), u * .04f, Color.White, ink) }
    }
)

/** The two bowers crossed over a brass rail, the ace of hearts behind them. */
internal fun DrawScope.euchreCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = euchreCards(u * .28f, ink); val c = Offset(center.x, center.y + u * .04f)
    drawWinGlow(c, u * .5f, .45f, EuchreBrass)
    val rail = c.y + a.h * .52f; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF1C0), EuchreBrass, Color(0xFF8A6A2A)), rail - u * .02f, rail + u * .02f), Offset(c.x - u * .4f, rail - u * .02f), Size(u * .8f, u * .04f), CornerRadius(u * .02f))
    drawCard(a, Cards.of("AH"), Offset(c.x - a.w / 2, c.y - a.h / 2 - u * .07f), 1f, .1f, 0f)
    withTransform({ rotate(-16f, Offset(c.x, c.y + a.h * .6f)) }) { drawCard(a, Cards.of("JD"), Offset(c.x - a.w * .9f, c.y - a.h / 2), 1f, .2f, 0f) }
    withTransform({ rotate(16f, Offset(c.x, c.y + a.h * .6f)) }) { drawCard(a, Cards.of("JH"), Offset(c.x - a.w * .1f, c.y - a.h / 2), 1f, .3f, 0f) }
}
