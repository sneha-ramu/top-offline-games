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
internal fun HeartsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HeartsTable(game, state, store, endless) }
}

private val HeartsBlush = Color(0xFFFFC2CF)
private val HeartsRed = Color(0xFFE0364F)

@Composable
private fun HeartsTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HeartsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.hands.size == 4 && it.hands.sumOf { h -> h.size } + it.cards.size == 52 && (endless || !Hearts.gameOver(it)) }
    var now by remember(session) { mutableStateOf(saved ?: Hearts.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; var dealing by remember(session) { mutableStateOf(saved == null) }; var gather by remember(session) { mutableStateOf(false) }
    var swept by remember(session) { mutableStateOf(now.cards.size) }; var hint by remember(session) { mutableStateOf<Card?>(null) }; val picks = remember(session) { mutableStateListOf<Card>() }
    var panel by remember(session) { mutableStateOf(saved?.phase == HeartsPhase.OVER) }; var peek by remember(session) { mutableStateOf(false) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var fresh by remember(session) { mutableStateOf<List<Card>>(emptyList()) }
    val faces = remember(level, endless) { val l = if (endless) 2 else level; listOf((l + 2) % 6, (l + 4) % 6, (l + 5) % 6) }
    val skill = if (endless) .75f else HeartsBot.skill(level)
    fun nameOf(p: Int) = if (p == 0) "You" else CasinoRivals[faces[p - 1]].name
    val trickDone = now.cards.size % 4 == 0 && now.cards.size > swept
    val ready = !dealing && !gather && !trickDone
    val yours = ready && (now.phase == HeartsPhase.PASS || now.phase == HeartsPhase.PLAY && now.turn == 0)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1500); bubbles.remove(b) } }
    fun apply(next: HeartsState) {
        val before = now; hint = null; if (sel != null && next.hands.getOrNull(0)?.contains(sel) != true) sel = null
        if (next.cards.size > before.cards.size) { store.playCardSlide(); val c = next.cards.last(); val who = next.seats.last()
            if (c == Hearts.QS) { say(who, if (who == 0) "There she goes" else "Sorry!"); store.playEffect(FoleyEffect.WOOD_THUD) } else if (c.suit == 1 && !before.broken) say(who, "Hearts broken") }
        now = next
    }
    fun mine() = now.phase == HeartsPhase.PLAY && now.turn == 0 && !dealing && !gather && !(now.cards.size % 4 == 0 && now.cards.size > swept)
    fun play(c: Card) {
        if (!mine()) return
        if (c !in Hearts.legal(now)) { val t = Hearts.trick(now); store.playTap(); say(0, when { now.cards.isEmpty() -> "The two of clubs leads"; t.isNotEmpty() && now.hands[0].any { it.suit == t[0].suit } -> "Follow suit"; now.cards.size < 4 -> "No points on the first trick"; else -> "Hearts are not broken yet" }); return }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(Hearts.play(now, c))
    }
    fun tapCard(c: Card) {
        if (now.phase == HeartsPhase.PASS && !dealing && !gather) { if (c in picks) picks.remove(c) else if (picks.size < 3) picks += c else { picks.removeAt(0); picks += c }; store.playCardSlide(); return }
        if (!mine()) { sel = if (sel == c) null else c; store.playCardSlide(); return }; if (sel == c) play(c) else { sel = c; store.playCardSlide() }
    }
    fun passNow() {
        if (now.phase != HeartsPhase.PASS || picks.size != 3 || dealing || gather) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playCardRiffle()
        val next = HeartsBot.passAll(now, picks.toList(), skill, CardRandom(now.luck * 3 + now.step)); picks.clear(); fresh = next.got; now = next
        scope.launch { tablePause(2600); fresh = emptyList() }
    }
    fun help() {
        if (dealing || gather) return; now = now.copy(hints = now.hints + 1); store.playTap()
        if (now.phase == HeartsPhase.PASS) { picks.clear(); picks += HeartsBot.pass(now.hands[0], 1f, CardRandom(now.step.toLong())); return }
        if (!mine()) return
        val c = HeartsBot.play(HeartsBot.view(now, 0), 1f, CardRandom(now.step.toLong())); hint = c; sel = c; scope.launch { tablePause(3200); if (hint == c) hint = null }
    }
    fun next() { if (gather || dealing) return; panel = false; scope.launch { gather = true; store.playCardRiffle(); tablePause(500); val n = Hearts.deal(now); swept = 0; picks.clear(); now = n; dealing = true; gather = false } }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(13) { tablePause(80); store.playCardSlide() }; tablePause(650); dealing = false }
    LaunchedEffect(session, now.cards.size) {
        if (now.cards.size % 4 != 0 || now.cards.size <= swept) return@LaunchedEffect
        val s = now; tablePause(950); val (cs, _, who) = Hearts.lastTrick(s) ?: return@LaunchedEffect
        val pts = cs.sumOf { Hearts.points(it) }; if (pts > 0 && who == 0) store.playClip("sugar_no.wav", 0, .35f) else if (pts == 0 && who == 0) store.playClip("chip_stack_clink_02.wav", 2, .2f)
        if (pts > 0 && who != 0 && pts < 13) say(who, if (pts == 1) "One heart" else "$pts hearts")
        swept = s.cards.size
    }
    LaunchedEffect(session, now.step, dealing, gather, swept, finished) {
        val s = now; if (dealing || gather || finished || s.phase != HeartsPhase.PLAY || s.turn == 0 || s.cards.size % 4 == 0 && s.cards.size > swept) return@LaunchedEffect
        tablePause(560)
        val next = withContext(Dispatchers.Default) { HeartsBot.act(s, skill, CardRandom(s.luck * 11 + s.step)) }
        if (now === s) apply(next)
    }
    LaunchedEffect(session, now.handNo, now.phase, swept) {
        val s = now; if (s.phase != HeartsPhase.OVER || s.cards.size > swept || finished || panel) return@LaunchedEffect
        tablePause(500)
        when { s.moon == 0 -> { cheer = "You shot the moon!"; store.playEffect(FoleyEffect.SUGAR_WIN); plan?.let { p -> sparks.burst(p.mid, HeartsBlush, p.cw * .9f, 22, 1.2f) } }
            s.moon > 0 -> { cheer = "${nameOf(s.moon)} shot the moon"; store.playEffect(FoleyEffect.CARD_SNAP) }
            s.gained[0] == 0 -> { cheer = "Not a single point!"; store.playClip("marimba_win_note.wav", 6, .4f); plan?.let { p -> sparks.burst(p.mid, HeartsBlush, p.cw * .7f, 14, 1f) } }
            else -> store.playEffect(FoleyEffect.CARD_SNAP) }
        tablePause(1400); cheer = null
        if (Hearts.gameOver(s)) {
            val win = Hearts.youWon(s)
            if (endless) { store.updateVaultBestScore(game, s.wonGames); cheer = if (win) "Game won!" else "Game over"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; panel = true }
            else { cheer = if (win) "You win the game!" else "${nameOf(s.scores.indices.minBy { s.scores[it] })} wins"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true
                if (win) store.recordVaultWin(game, (s.goal * 2 - s.scores[0]).coerceAtLeast(1), "Level $level won!", Hearts.stars(s)) else store.recordVaultLoss(game, "${nameOf(s.scores.indices.minBy { s.scores[it] })} had fewer points", "You came ${listOf("", "first", "second", "third", "fourth")[Hearts.place(s)]} with ${s.scores[0]}. Dodge the queen and try again.") }
        } else panel = true
    }

    CardRoom(
        top = { m, wide -> val lead = (1..3).minBy { now.scores[it] }
            SlimGoal(m, if (endless) "Endless · games won ${now.wonGames}" else "Level $level · low score wins", (now.scores.max().toFloat() / now.goal).coerceIn(0f, 1f), listOf("you" to "${now.scores[0]}", nameOf(lead).lowercase() to "${now.scores[lead]}"), wide) },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = yours) { help() } },
                { ToolTile(it, Icons.Rounded.History, "Last trick", active = peek, ready = Hearts.lastTrick(now) != null && now.phase == HeartsPhase.PLAY && ready) { peek = !peek; store.playTap(); if (peek) scope.launch { tablePause(2600); peek = false } } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && !gather && (now.phase == HeartsPhase.OVER || now.cards.isEmpty())) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.PETALS); val shown = remember(motion) { arrayOfNulls<Any>(7) }; val focus = remember { FocusRequester() }
            val pickList = picks.toList()
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != sel || shown[4] != swept || shown[5] != peek || shown[6] != pickList) {
                    val deal = dealing && (shown[0] as? HeartsState)?.let { it.handNo != now.handNo } != false
                    if (deal) { var z = 0; for (c in now.hands.flatten()) motion.put(c, here.mid - Offset(here.cw / 2f, here.ch / 2), false, 60 + z++) }
                    motion.settle(heartsPlaces(here, now, sel, pickList, gather, deal, swept, peek), here.cw.toFloat(), jump = !deal && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = sel; shown[4] = swept; shown[5] = peek; shown[6] = pickList
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (now.turn != 0 && ready && now.phase == HeartsPhase.PLAY) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint != null || fresh.isNotEmpty()) rememberInfiniteTransition().animateFloat(.3f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val selLatest by rememberUpdatedState(sel)
            ParlourFelt(ParlourCloth.ROSE, Modifier.fillMaxSize(), shape = FeltShape.OVAL, markAt = Offset(here.mid.x / area.width, here.mid.y / area.height), mark = { c, r, col -> heartsMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = heartsWords(now, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }; Key.P -> { passNow(); true }
                    Key.DirectionLeft, Key.DirectionRight -> { val cs = latest.hands.getOrNull(0) ?: emptyList(); if (cs.isNotEmpty()) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                    Key.Enter, Key.Spacebar -> { sel?.let { tapCard(it); if (latest.phase == HeartsPhase.PLAY) play(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.hands.isEmpty() || s.phase == HeartsPhase.OVER) return@awaitEachGesture
                            val h = s.hands[0]; val xs = here.hand(h.size)
                            val hit = h.indices.reversed().firstOrNull { i -> val lift = if (h[i] == selLatest || h[i] in picks) here.ch * .16f else 0f; Rect(Offset(xs[i], here.handY - lift), Size(here.cw.toFloat(), here.ch)).inflate(3.dp.toPx()).contains(down.position) } ?: return@awaitEachGesture
                            down.consume(); val card = h[hit]; val home = Offset(xs[hit], here.handY); var moved = false; var at = down.position; var lost = false
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }; ch.consume(); at = ch.position
                                if (!moved && s.phase == HeartsPhase.PLAY && (at - down.position).getDistance() > 9.dp.toPx()) { moved = true; motion.grab(listOf(card)) }
                                if (moved) motion.follow(listOf(card), home + (at - down.position), Offset.Zero)
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            if (!moved) { if (!lost) tapCard(card); return@awaitEachGesture }
                            motion.release(listOf(card)); if (lost) return@awaitEachGesture
                            if (at.y < here.handY - here.ch * .35f) play(card) else { sel = null; motion.settle(heartsPlaces(here, latest, null, picks.toList(), gather, false, swept, peek), here.cw.toFloat()) }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { drawCircle(Color.White.copy(alpha = .07f), here.ch * .95f, here.mid); drawCircle(Color(0xFFFFE4EA).copy(alpha = .3f), here.ch * .95f, here.mid, style = Stroke(1.5f * here.dp)) }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c == hint) drawCardGlow(art, at, pulse?.value ?: .8f) else if (c in fresh) drawCardGlow(art, at, (pulse?.value ?: .8f) * .8f, Color.White) }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 1..3) parlourSeat(faces[p - 1], here.seats[p], here.r, nameOf(p), "${now.scores[p]} points" + if (now.taken[p] > 0 && now.phase == HeartsPhase.PLAY) " · +${now.taken[p]}" else "", ink,
                        mood = if (now.phase == HeartsPhase.OVER) (if (now.gained[p] == 0) .9f else if (now.gained[p] >= 13) -.6f else -.2f) else if (now.taken[p] >= 13) -.4f else 0f, think = if (now.turn == p) think?.value ?: 0f else 0f,
                        active = if (now.turn == p && ready && now.phase == HeartsPhase.PLAY) 1f else 0f, accent = HeartsBlush)
                    for ((who, text) in bubbles) { val at = if (who == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[who]; parlourBubble(text, at + Offset(0f, if (who == 0) 0f else -here.r * 1.55f), if (who == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                    heartsStatus(here, now, yours, sel, picks.size, fresh.isNotEmpty(), ink, ::nameOf, trickDone)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == HeartsPhase.PASS && !dealing && !gather, Modifier.align(Alignment.TopCenter).padding(top = with(LocalDensity.current) { (here.mid.y + here.ch * .25f).toDp() }), enter = scaleIn(spring(.65f, 380f), .85f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LookButton(if (picks.size == 3) "Pass ${Hearts.passWords(now.handNo)}" else "Choose ${3 - picks.size} more", Modifier.width(210.dp), quiet = picks.size != 3, height = 50.dp) { passNow() }
                }
            }
            AnimatedVisibility(panel && now.phase == HeartsPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { HeartsPanel(now, ::nameOf) { next() } }
        }
    }
}

private fun heartsPlaces(p: ParlourFourPlan, s: HeartsState, sel: Card?, picks: List<Card>, gather: Boolean, fresh: Boolean, swept: Int, peek: Boolean): List<Placed> = buildList {
    val deck = Cards.deck()
    if (gather || s.hands.isEmpty()) { deck.forEachIndexed { i, c -> add(Placed(c, p.mid - Offset(p.cw / 2f, p.ch / 2) + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val dealt = HashMap<Card, Float>(); if (fresh) for (i in 0 until 13) for (k in 0 until 4) s.hands[k].getOrNull(i)?.let { dealt[it] = (i * 4 + k) * (1.1f / 52) }
    val legal = Hearts.legal(s, 0).toSet(); val playing = s.turn == 0 && s.phase == HeartsPhase.PLAY && !(s.cards.size % 4 == 0 && s.cards.size > swept)
    val h = s.hands[0]; val xs = p.hand(h.size)
    h.forEachIndexed { i, c -> val lift = if (c == sel || c in picks) p.ch * .16f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), true, 400 + i, dealt[c] ?: 0f, dim = playing && c !in legal)) }
    for (q in 1..3) { val hs = s.hands[q]; val tilt0 = when (q) { 1 -> 90f; 3 -> -90f; else -> 180f }
        parlourBacks(hs.size, p.backsAt(q, hs.size), p.cw * p.small, p.backSpread(q, hs.size)).forEachIndexed { i, (c, tilt) -> val card = hs.sortedBy { it.id }[i]; add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2), false, 100 + q * 15 + i, dealt[card] ?: 0f, tilt = tilt0 + tilt, size = p.small)) } }
    // Taken tricks: points lie open beside whoever took them, the rest in a pile.
    val shownFrom = when { s.cards.size % 4 != 0 -> s.cards.size - s.cards.size % 4; s.cards.size > swept -> s.cards.size - 4; else -> s.cards.size }
    val open = IntArray(4)
    for (i in 0 until shownFrom) { val start = i - i % 4; val cs = s.cards.subList(start, start + 4); val who = s.seats[start + ParlourTricks.taker(cs)]; val c = s.cards[i]
        if (Hearts.points(c) > 0) { val k = open[who]++; val base = p.taken(who); val step = when (who) { 0 -> Offset(p.cw * .2f, 0f); 2 -> Offset(p.cw * .1f, 0f); else -> Offset(0f, p.cw * .14f) }
            add(Placed(c, base + step * k.toFloat() + Offset(if (who == 0) 0f else p.cw * .1f, 0f), true, 40 + i, 0f, size = .46f, tilt = if (who == 0) 0f else -8f)) }
        else add(Placed(c, p.taken(who) - Offset(if (who == 0) 0f else p.cw * .12f, -p.ch * .1f), false, 20 + i / 4, 0f, size = .4f, tilt = 12f)) }
    for (i in shownFrom until s.cards.size) add(Placed(s.cards[i], p.inTrick(s.seats[i]), true, 300 + i - shownFrom, 0f, tilt = ((s.cards[i].id * 29) % 9 - 4) * 1.4f))
    if (peek && s.cards.size % 4 == 0) Hearts.lastTrick(s)?.let { (cs, ss, _) -> cs.forEachIndexed { i, c -> removeAll { it.card == c }; add(Placed(c, p.inTrick(ss[i]) - Offset(0f, p.ch * .2f), true, 320 + i, 0f, size = .8f)) } }
}

private fun DrawScope.heartsStatus(p: ParlourFourPlan, s: HeartsState, yours: Boolean, sel: Card?, picked: Int, gotNew: Boolean, ink: TextMeasurer, name: (Int) -> String, trickDone: Boolean) {
    if (s.hands.isEmpty()) return
    val line = when {
        s.phase == HeartsPhase.OVER -> if (s.gained[0] == 0) "No points for you this hand" else "You take ${s.gained[0]} this hand"
        s.phase == HeartsPhase.PASS -> "Pick three cards to pass ${Hearts.passWords(s.handNo)}"
        gotNew -> "These three were passed to you"
        trickDone -> Hearts.lastTrick(s)?.let { (cs, _, w) -> val pts = cs.sumOf { Hearts.points(it) }; "${name(w)} ${if (w == 0) "take" else "takes"} the trick" + if (pts > 0) " and $pts ${if (pts == 1) "point" else "points"}" else "" } ?: ""
        !yours -> "${name(s.turn)} to play"
        sel != null -> "Tap it again or drag it up to play"
        s.cards.isEmpty() -> "Lead the two of clubs"
        Hearts.trick(s).isEmpty() -> "Your lead"
        else -> "Follow suit if you can, play low"
    }
    val at = parlourMinePillAt(p, s.hands[0].size, p.handY - p.ch * .32f)
    // With no corner free, the points you took this hand join the line.
    val folded = if (at == null && s.taken[0] > 0 && s.phase == HeartsPhase.PLAY) "$line · you +${s.taken[0]}" else line
    parlourPill(folded, Offset(p.size.width / 2, p.handY - p.ch * .32f - 16 * p.dp), ink)
    if (at != null && (s.taken[0] > 0 || s.scores[0] > 0)) parlourPill("${s.scores[0]} points" + if (s.taken[0] > 0 && s.phase == HeartsPhase.PLAY) " · +${s.taken[0]}" else "", at, ink, HeartsBlush, Color(0xFF4A1830))
}

/** A heart of fine lines in the cloth. */
private fun heartsShape(c: Offset, k: Float) = Path().apply {
    moveTo(c.x, c.y + k * .85f); cubicTo(c.x - k * 1.2f, c.y + k * .05f, c.x - k * .75f, c.y - k * .95f, c.x, c.y - k * .35f); cubicTo(c.x + k * .75f, c.y - k * .95f, c.x + k * 1.2f, c.y + k * .05f, c.x, c.y + k * .85f); close() }
private fun DrawScope.heartsMark(c: Offset, r: Float, col: Color) {
    drawPath(heartsShape(c, r * .5f), col.copy(alpha = col.alpha * .5f)); drawPath(heartsShape(c, r * .5f), col, style = Stroke(r * .015f))
    for (i in 0 until 12) rotate(i * 30f, c) { drawPath(heartsShape(c + Offset(0f, -r * .92f), r * .07f), col) }
    drawCircle(col, r * .8f, c, style = Stroke(r * .01f))
}

@Composable
private fun HeartsPanel(s: HeartsState, name: (Int) -> String, next: () -> Unit) {
    val over = Hearts.gameOver(s); val order = (0..3).sortedBy { s.scores[it] }
    ParlourPanel(if (over) (if (Hearts.youWon(s)) "You win the game" else "${name(order[0])} wins the game") else "Hand ${s.handNo} done", if (s.moon >= 0) "${name(s.moon)} took every point: the others take 26." else "Hearts are one point, the queen of spades thirteen.") {
        ParlourScores(listOf("", "Hand", "Total"), order.map { listOf(name(it), "+${s.gained[it]}", "${s.scores[it]}") }, mark = order.indexOf(0))
        if (!over) Text("Next: ${Hearts.passWords(s.handNo + 1).ifEmpty { "no passing" }.let { if (it == "no passing") "keep your cards" else "pass $it" }}", fontSize = 13.sp, color = Look.InkSoft)
        LookButton(if (over) "New game" else "Next hand", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun heartsWords(s: HeartsState, name: (Int) -> String) = buildString {
    append("Hearts. "); for (p in 0..3) append("${name(p)} ${s.scores[p]}. "); if (s.hands.isEmpty()) return@buildString
    val t = Hearts.trick(s); if (t.isNotEmpty()) append("On the table: ${t.joinToString { it.words }}. ")
    append("Your cards: ${s.hands[0].joinToString { it.words }}. ")
    append(when { s.phase == HeartsPhase.PASS -> "Choose three cards to pass."; s.turn == 0 -> "Your turn."; else -> "${name(s.turn)} to play." })
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.heartsCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD9879A), Color(0xFF8E3A58)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.heartsCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.PETALS)

internal val HeartsGuide = listOf(
    GuidePage("Pass three cards", "Before each hand, pass three cards: left, then right, then across, then keep.", 3.2f) { t, ink ->
        heartsCloth(); val a = heartsCards(size.width * .15f, ink); val k = parlourEase(t, .8f, 1.7f)
        Cards.list("QS KH AD").forEachIndexed { i, c -> val from = Offset(size.width * .3f + i * a.w * .55f, size.height * .58f); val to = Offset(size.width * .02f + i * a.w * .2f, size.height * .2f); drawCard(a, c, from + (to - from) * k, 1f - k * .99f, parlourHump(k) * .4f, -k * 70f) }
        Cards.list("4C 7D").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .3f + (i + 3) * a.w * .55f, size.height * .58f), 1f) }
    },
    GuidePage("Take no hearts", "Follow suit if you can. Whoever plays highest of the suit led takes the trick and its points.", 3.4f) { t, ink ->
        heartsCloth(); val a = heartsCards(size.width * .16f, ink); val c = Offset(size.width * .5f, size.height * .45f)
        val cs = Cards.list("9C KC 4H 2C"); val at = listOf(Offset(0f, a.h * .35f), Offset(-a.w * .8f, 0f), Offset(0f, -a.h * .35f), Offset(a.w * .8f, 0f))
        cs.forEachIndexed { i, card -> val k = parlourEase(t, .2f + i * .35f, .5f + i * .35f); if (k > 0f) drawCard(a, card, c + at[i] * k + Offset(-a.w / 2f, -a.h / 2f) + Offset(0f, (1 - k) * size.height * .3f), 1f, parlourHump(k) * .4f) }
        val w = parlourEase(t, 1.9f, 2.3f); if (w > 0f) { drawWinGlow(c + at[1], a.w * .9f, w, HeartsBlush); clothWords("+1", c + at[1] + Offset(0f, -a.h * .75f), size.width * .06f * w, Color.White, ink) }
    },
    GuidePage("Dodge the queen", "The queen of spades is thirteen points. Hearts cannot be led until one has been played.", 3.2f) { t, ink ->
        heartsCloth(); val a = heartsCards(size.width * .22f, ink); val k = parlourEase(t, .3f, 1.2f); val c = Offset(size.width * .5f, size.height * .45f)
        drawCard(a, Hearts.QS, c - Offset(a.w / 2f, a.h / 2f) + Offset(0f, (1 - k) * size.height * .4f), 1f, parlourHump(k) * .5f, (1 - k) * 20f); if (k >= 1f) clothWords("13", c + Offset(a.w * .9f, -a.h * .4f), size.width * .08f, Color.White, ink)
    },
    GuidePage("Or shoot the moon", "Take every heart and the queen, and everyone else gets 26. Fewest points wins when somebody reaches the end.", 3.6f) { t, ink ->
        heartsCloth(); val c = Offset(size.width * .5f, size.height * .42f); val k = parlourEase(t, .3f, 1.6f)
        drawCircle(Color(0xFFFFF6D8), size.width * .16f, c); drawCircle(Color(0xFFE8D7A8), size.width * .04f, c + Offset(size.width * .05f, -size.width * .04f)); drawCircle(Color(0xFFE8D7A8), size.width * .025f, c + Offset(-size.width * .06f, size.width * .05f))
        for (i in 0 until 8) { val q = polar(c, i * 45f - 90f, size.width * (.22f + .08f * (1 - k))); drawPath(heartsShape(q, size.width * .035f), HeartsRed.copy(alpha = k)) }
        clothWords("+26 each", Offset(size.width * .5f, size.height * .84f), size.width * .06f, Color.White, ink)
    }
)

/** The queen of spades over a fan of hearts. */
internal fun DrawScope.heartsCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = heartsCards(u * .3f, ink); val c = Offset(center.x, center.y + u * .04f)
    drawWinGlow(c, u * .5f, .45f, HeartsBlush)
    listOf("2H", "7H", "KH").forEachIndexed { i, s -> val q = i - 1f; drawCard(a, Cards.of(s), Offset(c.x - a.w / 2 + q * a.w * .45f, c.y - a.h / 2 + kotlin.math.abs(q) * a.h * .05f), 1f, .1f, q * 14f) }
    drawCard(a, Hearts.QS, Offset(c.x - a.w / 2, c.y - a.h / 2 - u * .05f), 1f, .4f, 0f)
}
