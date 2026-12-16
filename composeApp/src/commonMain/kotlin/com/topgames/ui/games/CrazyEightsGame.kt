package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Style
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.atan2
import kotlin.random.Random

@Composable
internal fun CrazyEightsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { EightsTable(game, state, store, endless) }
}

private val EightsCoral = Color(0xFFFF8A6B)
private val EightsGold = Color(0xFFFFD36B)
/** The wheel's petals, one per suit: spades, hearts, clubs, diamonds. */
private val EightsPetals = listOf(Color(0xFF3B4A66), Color(0xFFE0465A), Color(0xFF2F7A55), Color(0xFFF08A2A))
private val EightsSuitNames = listOf("Spades", "Hearts", "Clubs", "Diamonds")

/** Which of the four seats a player sits in: two face each other, three leave the top empty. */
private fun eightsSeat(players: Int, p: Int) = when (players) { 2 -> if (p == 0) 0 else 2; 3 -> listOf(0, 1, 3)[p]; else -> p }

@Composable
private fun EightsTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<EightsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && (it.phase == EightsPhase.SETUP || it.hands.size == it.players && it.hands.sumOf { h -> h.size } + it.stock.size + it.pile.size == 52) && !Eights.matchOver(it) }
    var now by remember(session) { mutableStateOf(saved ?: Eights.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Card?>(null) }; var panel by remember(session) { mutableStateOf(saved?.phase == EightsPhase.OVER) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; val wheel = remember(session) { Animatable(0f) }; val badge = remember(session) { Animatable(1f) }
    val faces = remember(level, endless) { val l = if (endless) 3 else level; listOf(l % 6, (l + 2) % 6, (l + 4) % 6) }
    val skill = if (endless) .7f else EightsBot.skill(level)
    fun nameOf(p: Int) = if (p == 0) "You" else CasinoRivals[faces[p - 1]].name
    val live = now.phase == EightsPhase.PLAY || now.phase == EightsPhase.SUIT
    val yours = now.turn == 0 && live && !dealing && !gather
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1500); bubbles.remove(b) } }
    fun apply(next: EightsState) {
        val before = now; hint = null; if (sel != null && next.hands.getOrNull(0)?.contains(sel) != true) sel = null; val p = before.turn
        if (next.pile.size > before.pile.size || next.phase == EightsPhase.OVER && before.phase != EightsPhase.OVER) { store.playCardSlide(); val c = next.pile.last(); if (c.rank == 8) store.playEffect(FoleyEffect.CARD_RIFFLE) }
        if (next.hands.getOrNull(p)?.size?.let { it > before.hands[p].size } == true) { store.playCardSlide(); if (p != 0 && next.drew == 1) say(p, "I'll draw") }
        if (next.suit != before.suit && before.phase == EightsPhase.SUIT) { store.playChipClink(); scope.launch { badge.snapTo(0f); badge.animateTo(1f, spring(.45f, 420f)) }; if (p != 0) say(p, EightsSuitNames[next.suit] + "!") }
        if (next.phase == EightsPhase.PLAY && next.hands.getOrNull(p)?.size == 1 && before.hands[p].size == 2) say(p, if (p == 0) "Last card!" else "Last card")
        if (next.passes > before.passes && p != 0) say(p, "I pass")
        now = next
    }
    fun mine() = now.turn == 0 && (now.phase == EightsPhase.PLAY || now.phase == EightsPhase.SUIT) && !dealing && !gather
    fun play(c: Card) {
        if (!mine() || now.phase != EightsPhase.PLAY) return
        if (!Eights.fits(now, c)) { store.playTap(); say(0, "Match the ${EightsSuitNames[now.suit].lowercase().dropLast(1)} or the ${Cards.rankWord(Eights.top(now).rank)}"); return }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(Eights.play(now, c))
        if (now.phase == EightsPhase.SUIT) scope.launch { wheel.snapTo(0f); wheel.animateTo(1f, spring(.55f, 300f)) }
    }
    fun call(suit: Int) { if (!mine() || now.phase != EightsPhase.SUIT) return; haptic.performHapticFeedback(HapticFeedbackType.LongPress); apply(Eights.call(now, suit)); scope.launch { wheel.animateTo(0f, tween(160)) } }
    fun drawOne() { if (!mine() || now.phase != EightsPhase.PLAY) return; if (Eights.mayDraw(now)) apply(Eights.draw(now)) else if (Eights.mustPass(now)) apply(Eights.pass(now)) else { store.playTap(); say(0, "You have a card that fits") } }
    fun tapCard(c: Card) { if (!mine()) { sel = if (sel == c) null else c; store.playCardSlide(); return }; if (sel == c || Eights.fits(now, c)) play(c) else { sel = c; play(c) } }
    fun help() {
        if (!mine()) return; now = now.copy(hints = now.hints + 1); store.playTap()
        if (now.phase == EightsPhase.SUIT) { val s = EightsBot.callSuit(EightsBot.view(now, 0), 1f, CardRandom(now.step.toLong())); say(0, "Try ${EightsSuitNames[s].lowercase()}"); return }
        val c = EightsBot.choose(EightsBot.view(now, 0), 1f, CardRandom(now.step.toLong())); if (c == null) { say(0, if (Eights.mustPass(now)) "Nothing to draw: pass" else "Nothing fits: draw a card"); return }
        hint = c; sel = c; scope.launch { tablePause(3200); if (hint == c) hint = null }
    }
    fun start(players: Int? = null) { if (gather || dealing) return; panel = false; scope.launch { if (now.phase != EightsPhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(500) }; now = Eights.deal(if (players != null) Eights.seat(now, players) else now); dealing = true; gather = false } }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(8) { tablePause(85); store.playCardSlide() }; tablePause(600); dealing = false }
    LaunchedEffect(session, now.phase, now.turn) { if (now.phase == EightsPhase.SUIT && now.turn == 0 && wheel.value < 1f) wheel.animateTo(1f, spring(.55f, 300f)) }
    LaunchedEffect(session, now.step, dealing, gather, finished) {
        val s = now; if (dealing || gather || finished || s.turn == 0 || !(s.phase == EightsPhase.PLAY || s.phase == EightsPhase.SUIT)) return@LaunchedEffect
        tablePause(if (s.phase == EightsPhase.SUIT) 520 else if (s.drew > 0) 380 else 640)
        val next = withContext(Dispatchers.Default) { EightsBot.act(s, skill, CardRandom(s.luck * 13 + s.step)) }
        if (now === s) apply(next)
    }
    LaunchedEffect(session, now.round, now.phase) {
        val s = now; if (s.phase != EightsPhase.OVER || finished || panel) return@LaunchedEffect
        tablePause(600)
        if (s.winner == 0) { store.playClip("marimba_win_note.wav", 6, .42f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = "Out! +${s.gained[0]}"; plan?.let { p -> sparks.burst(p.mid, EightsGold, p.cw * .8f, 20, 1.2f) } } else { store.playEffect(FoleyEffect.CARD_SNAP); cheer = "${nameOf(s.winner)} goes out" }
        tablePause(1300); cheer = null
        if (endless) store.updateVaultBestScore(game, s.roundsWon)
        if (Eights.matchOver(s)) {
            val win = Eights.youWon(s); val best = s.scores.indices.maxBy { s.scores[it] }
            cheer = if (win) "You win the match!" else "${nameOf(best)} wins the match"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true
            if (win) store.recordVaultWin(game, s.scores[0], "Level $level won!", Eights.stars(s)) else store.recordVaultLoss(game, "${nameOf(best)} reached ${s.scores[best]}", "You had ${s.scores[0]} points. Keep an eight for the end.")
        } else panel = true
    }

    CardRoom(
        top = { m, wide -> val best = if (now.scores.size > 1) (1 until now.players).maxBy { now.scores[it] } else -1
            SlimGoal(m, if (endless) "Endless · rounds won ${now.roundsWon}" else "Level $level · first to ${now.goal} points", if (now.scores.isEmpty()) null else (now.scores[0].toFloat() / now.goal).coerceIn(0f, 1f), if (now.scores.isEmpty()) emptyList() else listOf("you" to "${now.scores[0]}") + (if (best > 0) listOf(nameOf(best).lowercase() to "${now.scores[best]}") else emptyList()), wide) },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Style, if (Eights.mustPass(now)) "Pass" else "Draw", active = yours && (Eights.mayDraw(now) || Eights.mustPass(now)), ready = yours && now.phase == EightsPhase.PLAY && Eights.playable(now).isEmpty()) { drawOne() } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = yours) { help() } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && !gather && (now.phase == EightsPhase.SETUP || now.phase == EightsPhase.OVER)) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.FERN); val shown = remember(motion) { arrayOfNulls<Any>(5) }; val focus = remember { FocusRequester() }
            val stockAt = here.mid + Offset(-here.cw * 1.15f, -here.ch / 2); val pileAt = here.mid + Offset(here.cw * .15f, -here.ch / 2)
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != sel || shown[4] != dealing) {
                    val fresh = dealing && (shown[0] as? EightsState)?.let { it.round != now.round || it.phase == EightsPhase.SETUP } != false
                    if (fresh) { var z = 0; for (c in now.hands.flatten()) motion.put(c, stockAt, false, 60 + z++) }
                    motion.settle(eightsPlaces(here, now, sel, gather, fresh, stockAt, pileAt), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = sel; shown[4] = dealing
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (now.turn != 0 && live && !dealing) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (yours) rememberInfiniteTransition().animateFloat(.3f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val selLatest by rememberUpdatedState(sel)
            ParlourFelt(ParlourCloth.PEACOCK, Modifier.fillMaxSize(), shape = FeltShape.OVAL, markAt = Offset(here.mid.x / area.width, here.mid.y / area.height), mark = { c, r, col -> eightsMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = eightsWords(now, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }; Key.D -> { drawOne(); true }
                    Key.One, Key.Two, Key.Three, Key.Four -> { call(listOf(Key.One, Key.Two, Key.Three, Key.Four).indexOf(e.key)); true }
                    Key.DirectionLeft, Key.DirectionRight -> { val cs = latest.hands.getOrNull(0) ?: emptyList(); if (cs.isNotEmpty()) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                    Key.Enter, Key.Spacebar -> { sel?.let { play(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.hands.isEmpty() || s.phase == EightsPhase.OVER || s.phase == EightsPhase.SETUP) return@awaitEachGesture
                            if (s.phase == EightsPhase.SUIT) { if (s.turn == 0) { val d = down.position - here.mid; if (d.getDistance() < here.cw * 1.9f && d.getDistance() > here.cw * .3f) { val a = (atan2(d.y, d.x) * 180f / kotlin.math.PI.toFloat() + 360f + 135f) % 360f; call((a / 90f).toInt()) } }; return@awaitEachGesture }
                            if (Rect(stockAt, Size(here.cw.toFloat(), here.ch)).inflate(10.dp.toPx()).contains(down.position)) { drawOne(); return@awaitEachGesture }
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
                            if (at.y < here.handY - here.ch * .35f) play(card)
                            if (latest.hands[0].contains(card)) motion.settle(eightsPlaces(here, latest, sel, gather, false, stockAt, pileAt), here.cw.toFloat())
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    if (now.phase != EightsPhase.SETUP) { drawSlot(stockAt, art); drawSlot(pileAt, art)
                        if (pulse != null && now.phase == EightsPhase.PLAY && Eights.playable(now).isEmpty() && Eights.mayDraw(now)) drawCardGlow(art, stockAt + packStep(now.stock.size, here.cw, 6), pulse.value) }
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c == hint) drawCardGlow(art, at, pulse?.value ?: .8f) else if (yours && now.phase == EightsPhase.PLAY && c in now.hands[0] && Eights.fits(now, c)) drawCardGlow(art, at, .35f, Color.White) }
                Canvas(Modifier.fillMaxSize()) {
                    if (now.pile.isNotEmpty() && live) eightsBadge(pileAt + Offset(here.cw * 1.02f, -here.cw * .05f), here.cw * .30f, now.suit, Eights.top(now).rank == 8, badge.value, ink)
                    for (p in 1 until now.players) { val seat = eightsSeat(now.players, p); val n = now.hands.getOrNull(p)?.size ?: 0
                        parlourSeat(faces[p - 1], here.seats[seat], here.r, nameOf(p), if (now.phase == EightsPhase.SETUP) CasinoRivals[faces[p - 1]].style else if (n == 1) "Last card!" else "$n cards", ink,
                            mood = if (now.phase == EightsPhase.OVER) (if (now.winner == p) 1f else -.2f) else if (n <= 2) .5f else 0f, think = if (now.turn == p) think?.value ?: 0f else 0f,
                            active = if (now.turn == p && live) 1f else 0f, accent = EightsCoral, dealer = now.dealer == p && now.phase != EightsPhase.SETUP) }
                    for ((who, text) in bubbles) { val at = if (who == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[eightsSeat(now.players, who)]; parlourBubble(text, at + Offset(0f, if (who == 0) 0f else -here.r * 1.55f), if (who == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                    eightsStatus(here, now, yours, ink, ::nameOf)
                    if (now.phase == EightsPhase.SUIT && now.turn == 0) eightsWheel(here.mid, here.cw * 1.75f, wheel.value, EightsBot.callSuit(EightsBot.view(now, 0), 1f, CardRandom(1)), ink)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == EightsPhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { EightsSeats(now.players, endless) { start(it) } }
            AnimatedVisibility(panel && now.phase == EightsPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { EightsPanel(now, ::nameOf) { start() } }
        }
    }
}

private fun eightsPlaces(p: ParlourFourPlan, s: EightsState, sel: Card?, gather: Boolean, fresh: Boolean, stockAt: Offset, pileAt: Offset): List<Placed> = buildList {
    val deck = Cards.deck()
    if (gather || s.phase == EightsPhase.SETUP || s.hands.isEmpty()) { deck.forEachIndexed { i, c -> add(Placed(c, stockAt + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val dealt = HashMap<Card, Float>(); val k = Eights.handSize(s.players); if (fresh) for (i in 0 until k) for (q in 0 until s.players) { val who = (s.dealer + 1 + q) % s.players; s.hands[who].getOrNull(i)?.let { dealt[it] = (i * s.players + q) * (1f / (k * s.players)) } }
    val h = s.hands[0]; val xs = p.hand(h.size); val mine = s.turn == 0 && s.phase == EightsPhase.PLAY
    h.forEachIndexed { i, c -> val lift = if (c == sel) p.ch * .16f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), true, 400 + i, dealt[c] ?: 0f, dim = mine && !Eights.fits(s, c))) }
    for (q in 1 until s.players) { val seat = eightsSeat(s.players, q); val hs = s.hands[q]; val tilt0 = when (seat) { 1 -> 90f; 3 -> -90f; else -> 180f }
        parlourBacks(hs.size, p.backsAt(seat, hs.size), p.cw * p.small, p.backSpread(seat, hs.size)).forEachIndexed { i, (c, tilt) -> val card = hs.sortedBy { it.id }[i]; add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2), false, 100 + q * 30 + i, dealt[card] ?: 0f, tilt = tilt0 + tilt, size = p.small)) } }
    s.pile.takeLast(8).forEachIndexed { i, c -> add(Placed(c, pileAt, true, 200 + i, if (fresh) 1.1f else 0f, .1f, tilt = ((c.id * 37) % 13 - 6) * 1.5f)) }
    s.pile.dropLast(8).forEach { add(Placed(it, pileAt, true, 199)) }
    s.stock.forEachIndexed { i, c -> add(Placed(c, stockAt + packStep(i, p.cw, 6), false, 10 + i)) }
}

/** The suit to match, on a coin by the pile; after an eight it pops in larger with a ring. */
private fun DrawScope.eightsBadge(c: Offset, r: Float, suit: Int, called: Boolean, k: Float, ink: TextMeasurer) {
    val s = .6f + .4f * k
    withTransform({ scale(s, s, c) }) {
        drawCircle(Color.Black.copy(alpha = .25f), r * 1.05f, c + Offset(0f, r * .12f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFDF6), Color(0xFFEEDFC4)), c - Offset(r * .3f, r * .3f), r * 1.4f), r, c)
        drawCircle(if (called) EightsGold else Color(0xFFB9A684), r, c, style = Stroke(r * (if (called) .16f else .08f))); drawPip(suit, c, r * 1.05f)
    }
}

/** Four petals round the pile, one per suit, that open with a spring; the suit you hold most glows. */
private fun DrawScope.eightsWheel(c: Offset, r: Float, k: Float, best: Int, ink: TextMeasurer) {
    if (k <= .01f) return
    drawCircle(Color.Black.copy(alpha = .35f * k.coerceAtMost(1f)), r * 1.25f, c)
    withTransform({ rotate(-40f * (1 - k), c); scale(k, k, c) }) {
        for (s in 0..3) {
            val mid = -135f + s * 90f + 45f; val a0 = mid - 43f
            drawArc(EightsPetals[s], a0, 86f, true, c - Offset(r, r), Size(r * 2, r * 2))
            drawArc(lerp(EightsPetals[s], Color.White, .25f), a0, 86f, true, c - Offset(r * .98f, r * .98f), Size(r * 1.96f, r * 1.96f), style = Stroke(r * .03f))
            val at = polar(c, mid, r * .62f); drawCircle(Color(0xFFFFFBF2), r * .25f, at); if (s == best) drawCircle(EightsGold, r * .25f, at, style = Stroke(r * .05f)); drawPip(s, at, r * .26f)
        }
        drawCircle(Color(0xFFFFFBF2), r * .26f, c); drawCircle(EightsCoral, r * .26f, c, style = Stroke(r * .04f))
    }
    parlourPill("Choose a suit", Offset(c.x, c.y + r * 1.15f), ink)
}

private fun DrawScope.eightsStatus(p: ParlourFourPlan, s: EightsState, yours: Boolean, ink: TextMeasurer, name: (Int) -> String) {
    if (s.hands.isEmpty() || s.phase == EightsPhase.SETUP) return
    val line = when {
        s.phase == EightsPhase.OVER && s.hands[s.winner].isNotEmpty() -> "Blocked: the lowest hand wins"
        s.phase == EightsPhase.OVER -> if (s.winner == 0) "You went out first" else "${name(s.winner)} went out"
        s.phase == EightsPhase.SUIT -> if (s.turn == 0) "Your eight: pick the next suit" else "${name(s.turn)} is choosing a suit"
        !yours -> "${name(s.turn)} to play"
        Eights.playable(s).isNotEmpty() -> "Match ${EightsSuitNames[s.suit].lowercase()}${if (Eights.top(s).rank != 8) " or ${Cards.rankWord(Eights.top(s).rank)}s" else ""}, or play an eight"
        Eights.mustPass(s) -> "Nothing to draw: pass"
        else -> "Nothing fits: tap the stock to draw"
    }
    parlourPill(line, Offset(p.size.width / 2, p.handY - p.ch * .32f - 16 * p.dp), ink)
}

/** An eight-petalled star woven in the cloth. */
private fun DrawScope.eightsMark(c: Offset, r: Float, col: Color) {
    for (i in 0 until 8) rotate(i * 45f, c) { val tip = c + Offset(0f, -r * .9f); val path = Path().apply { moveTo(c.x, c.y - r * .2f); quadraticTo(c.x + r * .16f, c.y - r * .55f, tip.x, tip.y); quadraticTo(c.x - r * .16f, c.y - r * .55f, c.x, c.y - r * .2f); close() }; drawPath(path, col.copy(alpha = col.alpha * .5f)); drawPath(path, col, style = Stroke(r * .012f)) }
    drawCircle(col, r * .2f, c, style = Stroke(r * .015f)); drawCircle(col, r, c, style = Stroke(r * .01f))
}

@Composable
private fun EightsSeats(players: Int, endless: Boolean, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(players) }
    ParlourPanel("Crazy Eights", "You and ${n - 1} computer ${if (n == 2) "player" else "players"}. ${if (endless) "Round after round." else "First to 100 points wins."}") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in 2..4) LookChip("$k", n == k, Modifier.weight(1f)) { n = k } }
        LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) }
    }
}

@Composable
private fun EightsPanel(s: EightsState, name: (Int) -> String, next: () -> Unit) {
    val over = Eights.matchOver(s)
    ParlourPanel(if (s.hands[s.winner].isNotEmpty()) (if (s.winner == 0) "Blocked: you win" else "Blocked: ${name(s.winner)} wins") else if (s.winner == 0) "You went out!" else "${name(s.winner)} went out", "The winner scores the cards left: eights 50, faces 10, aces 1.") {
        ParlourScores(listOf("", "Left", "Round", "Total"), List(s.players) { p -> listOf(name(p), "${s.hands[p].size}", if (s.gained[p] > 0) "+${s.gained[p]}" else "0", "${s.scores[p]}") }, mark = 0)
        Text(if (s.endless) "Rounds won: ${s.roundsWon}" else "First to ${s.goal} wins the match", fontSize = 13.sp, color = Look.InkSoft)
        LookButton(if (over) "New match" else "Next round", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun eightsWords(s: EightsState, name: (Int) -> String) = buildString {
    append("Crazy Eights. "); if (s.hands.isEmpty()) { append("Choose how many players."); return@buildString }
    append("Top card: ${Eights.top(s).words}. Suit to match: ${EightsSuitNames[s.suit].lowercase()}. ")
    for (p in 1 until s.players) append("${name(p)} has ${s.hands[p].size} cards. ")
    append("Your cards: ${s.hands[0].joinToString { it.words }}. "); append(if (s.turn == 0) "Your turn." else "${name(s.turn)} to play.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.eightsCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF27AECB), Color(0xFF0B5574)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.eightsCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.FERN)

internal val CrazyEightsGuide = listOf(
    GuidePage("Match suit or number", "Play a card of the same suit or the same number as the top card.", 3.2f) { t, ink ->
        eightsCloth(); val a = eightsCards(size.width * .2f, ink); val pile = Offset(size.width * .4f, size.height * .14f); drawCard(a, Cards.of("7H"), pile, 1f)
        val k = parlourEase(t, .4f, 1.2f); val from = Offset(size.width * .2f, size.height * .62f); drawCard(a, Cards.of("7C"), from + (pile + Offset(a.w * .08f, a.h * .04f) - from) * k, 1f, parlourHump(k) * .5f, k * 8f)
        drawCard(a, Cards.of("2H"), Offset(size.width * .55f, size.height * .62f), 1f)
    },
    GuidePage("Eights are wild", "An eight fits on anything. Then you choose the suit the next player must match.", 3.6f) { t, ink ->
        eightsCloth(); val c = Offset(size.width * .5f, size.height * .46f); val k = parlourEase(t, .3f, 1f)
        eightsWheel(c, size.width * .28f, k, 1, ink)
    },
    GuidePage("Nothing fits? Draw", "Draw from the stock, one card at a time, until you can play.", 3.2f) { t, ink ->
        eightsCloth(); val a = eightsCards(size.width * .2f, ink); val stock = Offset(size.width * .2f, size.height * .14f)
        for (i in 0..4) drawCard(a, null, stock - Offset(i * 2f, i * 2f), 0f)
        for (i in 0..2) { val k = parlourEase(t, .3f + i * .7f, .8f + i * .7f); if (k > 0f) { val to = Offset(size.width * (.25f + i * .2f), size.height * .6f); drawCard(a, Cards.list("3S QD 9H")[i], stock + (to - stock) * k, k, parlourHump(k) * .4f) } }
    },
    GuidePage("Go out first", "Empty your hand to win the round and score the cards the others still hold. Eights count 50.", 3.4f) { t, ink ->
        eightsCloth(); val a = eightsCards(size.width * .18f, ink); val k = parlourEase(t, .4f, 1.1f); val c = Offset(size.width * .5f, size.height * .4f)
        drawCard(a, Cards.of("8S"), c - Offset(a.w / 2f, a.h / 2f) + Offset(0f, (1 - k) * size.height * .35f), 1f, parlourHump(k) * .5f)
        val w = parlourEase(t, 1.3f, 1.8f); if (w > 0f) { drawWinGlow(c, a.w * 1.2f, w, EightsGold); clothWords("Out!", Offset(c.x, size.height * .84f), size.width * .08f * w, Color.White, ink) }
    }
)

/** An eight on top of a fan, with the suit wheel behind. */
internal fun DrawScope.crazyEightsCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = eightsCards(u * .3f, ink); val c = Offset(center.x, center.y + u * .04f)
    for (s in 0..3) drawArc(EightsPetals[s].copy(alpha = .85f), -135f + s * 90f + 2f, 86f, true, c - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f))
    listOf("8H", "8C", "8D").forEachIndexed { i, s -> val q = i - 1f; drawCard(a, Cards.of(s), Offset(c.x - a.w / 2 + q * a.w * .45f, c.y - a.h / 2 + kotlin.math.abs(q) * a.h * .05f), 1f, .1f, q * 14f) }
    drawCard(a, Cards.of("8S"), Offset(c.x - a.w / 2, c.y - a.h / 2 - u * .05f), 1f, .4f, 0f)
}
