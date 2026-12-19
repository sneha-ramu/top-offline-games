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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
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
internal fun PresidentGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { PresidentTable(game, state, store, mode) }
}

private val PresidentGold = Color(0xFFFFD45E)
private val PresidentMine = Color(0xFFB9C8FF)

@Composable
private fun PresidentTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val endless = mode == BoardMode.ENDLESS; val friends = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PresidentState>(store, slot, session) { it.endless == endless && it.friends == friends && (mode != BoardMode.LEVELS || it.level == level) && (it.phase == PresidentPhase.SETUP || it.hands.size == 4) && !President.gameOver(it) }
    var now by remember(session) { mutableStateOf(saved ?: President.new(level, endless, Random.nextLong(), friends, 2)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }; val pops = rememberLoungePops()
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; val picks = remember(session) { mutableStateListOf<Card>() }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Set<Card>>(emptySet()) }; var panel by remember(session) { mutableStateOf(saved?.phase == PresidentPhase.OVER) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var clearing by remember(session) { mutableStateOf(false) }
    var seen by remember(session) { mutableStateOf(if (friends) -1 else 0) }
    val faces = remember(level, mode) { val l = if (mode == BoardMode.LEVELS) level else 2; listOf((l + 1) % 6, (l + 4) % 6, (l + 2) % 6, (l + 5) % 6) }
    val skill = when (mode) { BoardMode.LEVELS -> PresidentBot.skill(level); BoardMode.ENDLESS -> .8f; else -> .6f }
    fun human(p: Int) = President.human(now, p)
    fun nameOf(p: Int) = if (friends && human(p)) loungePersonName(p) else if (p == 0) "You" else CasinoRivals[faces[p]].name
    val ready = !dealing && !gather && !clearing
    val acting = now.phase == PresidentPhase.PLAY || now.phase == PresidentPhase.SWAP
    val covered = friends && acting && ready && human(now.turn) && now.turn != seen
    val viewer = if (friends) (if (seen >= 0) seen else 0) else 0
    val open = !friends || seen == viewer && !covered
    val yours = acting && ready && !covered && human(now.turn) && now.turn == viewer
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1300); bubbles.remove(b) } }
    fun apply(next: PresidentState) {
        val before = now; hint = emptySet(); picks.retainAll { next.hands.getOrNull(viewer)?.contains(it) == true }
        if (next.said == "Pass" && next.step != before.step) { say(before.turn, "Pass"); store.playTap() }
        if (next.pile.size > before.pile.size || next.order.size > before.order.size) { store.playCardSlide(); if (next.pile.lastOrNull()?.size ?: 0 >= 2) store.playCardSnap() }
        if (next.order.size > before.order.size && next.phase == PresidentPhase.PLAY) { val p = next.order.last(); say(p, if (next.order.size == 1) "I'm out first!" else "Out!"); store.playClip("chime_bamboo_${next.order.size + 2}.wav", 0, .6f) }
        if (before.phase == PresidentPhase.SWAP && next.step != before.step) store.playCardSlide()
        now = next
    }
    fun playPicked(cards: List<Card> = picks.toList()) {
        if (!yours || now.phase != PresidentPhase.PLAY) return
        if (cards.isEmpty()) return
        President.why(now, cards)?.let { motion.shake(cards); store.playTap(); say(viewer, it); return }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); picks.clear(); apply(President.play(now, cards))
    }
    fun pass() { if (!yours || now.phase != PresidentPhase.PLAY || President.leading(now)) return; picks.clear(); apply(President.pass(now)) }
    fun give() { if (!yours || now.phase != PresidentPhase.SWAP || picks.size != now.owe[viewer]) return; haptic.performHapticFeedback(HapticFeedbackType.LongPress); val g = picks.toList(); picks.clear(); apply(President.giveBack(now, viewer, g)) }
    fun tapCard(c: Card) {
        store.playCardSlide()
        if (c in picks) { picks.remove(c); return }
        if (now.phase == PresidentPhase.SWAP) { if (picks.size >= now.owe[viewer].coerceAtLeast(1)) picks.removeAt(0); picks += c; return }
        if (picks.any { it.rank != c.rank }) picks.clear(); picks += c
    }
    fun help() {
        if (!yours) return; now = now.copy(hints = now.hints + 1); store.playTap(); val v = PresidentBot.view(now, viewer)
        when (now.phase) {
            PresidentPhase.SWAP -> { val g = PresidentBot.giveBack(v); picks.clear(); picks.addAll(g); hint = g.toSet() }
            PresidentPhase.PLAY -> { val p = PresidentBot.play(v, 1f, CardRandom(now.step.toLong())); picks.clear(); if (p == null) say(viewer, "Maybe pass this time") else { picks.addAll(p); hint = p.toSet() } }
            else -> {}
        }
        if (hint.isNotEmpty()) scope.launch { val h = hint; tablePause(3200); if (hint == h) hint = emptySet() }
    }
    fun start(people: Int? = null) {
        if (gather || dealing) return; panel = false
        scope.launch {
            if (now.phase != PresidentPhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(500) }
            val base = if (people != null && now.phase == PresidentPhase.SETUP) now.copy(people = people) else now
            picks.clear(); val next = President.deal(base); if (friends) seen = -1; now = next; dealing = true; gather = false
        }
    }
    fun restart() { if (gather || dealing) return; panel = false; finished = false; picks.clear(); now = President.new(level, endless, Random.nextLong(), friends, now.people).copy(showMoves = now.showMoves, games = now.games, wonGames = now.wonGames); seen = if (friends) -1 else 0 }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(13) { tablePause(70); store.playCardSlide() }; tablePause(700); dealing = false }
    // A cleared pile slides away with a soft whoosh.
    LaunchedEffect(session, now.order.size) { val o = now.order; if (o.isEmpty() || now.phase == PresidentPhase.SWAP) return@LaunchedEffect; val who = o.last(); plan?.let { p -> pops.add(listOf("Out first!", "Out second", "Out third", "Last")[(o.size - 1).coerceIn(0, 3)], loungeAbove(p, loungeSpot(who, viewer, 4)), if (o.size == 1) PresidentGold else Color(0xFFE8DDF5), big = o.size == 1) } }
    LaunchedEffect(session, now.cleared) { if (now.cleared == 0) return@LaunchedEffect; plan?.let { p -> pops.add("Clear!", p.mid, Color(0xFFE8DDF5)) }; clearing = true; tablePause(650); store.playCardRiffle(); clearing = false }
    LaunchedEffect(session, now.step, dealing, gather, clearing, finished, panel) {
        val s = now; if (dealing || gather || clearing || finished || panel || President.human(s, s.turn) || !(s.phase == PresidentPhase.PLAY || s.phase == PresidentPhase.SWAP)) return@LaunchedEffect
        tablePause(if (s.phase == PresidentPhase.SWAP) 900 else 620)
        val next = withContext(Dispatchers.Default) { PresidentBot.act(s, skill, CardRandom(s.luck * 7 + s.step)) }
        if (now === s) apply(next)
    }
    LaunchedEffect(session, now.round, now.phase) {
        val s = now; if (s.phase != PresidentPhase.OVER || finished || panel) return@LaunchedEffect
        tablePause(700); val me = viewer; val title = s.titles[me]
        if (!friends && title <= 1) { store.playClip("marimba_win_note.wav", 6, .4f); plan?.let { p -> sparks.burst(p.seats[0], PresidentGold, p.cw * .8f, 18, 1.1f) } } else store.playEffect(FoleyEffect.CARD_SNAP)
        cheer = if (friends) "${nameOf(s.order[0])} ${if (nameOf(s.order[0]) == "You") "are" else "is"} President!" else when (title) { 0 -> "You are President!"; 1 -> "Vice President"; 2 -> "Vice Scum"; else -> "Scum this round" }
        tablePause(1400); cheer = null
        if (President.gameOver(s)) {
            val win = President.youWon(s)
            when (mode) {
                BoardMode.LEVELS -> { cheer = if (win) "You win the game!" else "${nameOf(President.leader(s))} wins"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true
                    if (win) store.recordVaultWin(game, s.totals[0], "Level $level won!", President.stars(s)) else store.recordVaultLoss(game, "${nameOf(President.leader(s))} came first", "You scored ${s.totals[0]}. Keep your 2s and aces for when the pile is high, and try again.") }
                BoardMode.ENDLESS -> { store.updateVaultBestScore(game, s.wonGames); panel = true }
                else -> panel = true
            }
        } else panel = true
    }

    CardRoom(
        top = { m, wide ->
            val title = when (mode) { BoardMode.LEVELS -> "Level $level · round ${now.round.coerceAtLeast(1)} of ${now.rounds}"; BoardMode.ENDLESS -> "Endless · games won ${now.wonGames}"; else -> "Friends · round ${now.round.coerceAtLeast(1)} of ${now.rounds}" }
            val best = (0..3).filter { it != viewer }.maxOf { now.totals[it] }
            SlimGoal(m, title, if (now.phase == PresidentPhase.SETUP) 0f else ((now.round - 1 + if (now.phase == PresidentPhase.OVER) 1 else 0).toFloat() / now.rounds).coerceIn(0f, 1f),
                listOf((if (friends) "P${viewer + 1}" else "you") to "${now.totals[viewer]}", "best" to "$best", "cards" to "${now.hands.getOrNull(viewer)?.size ?: 0}"), wide)
        },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint.isNotEmpty(), ready = yours) { help() } },
                { LoungeMovesTool(it, now.showMoves) { store.playTap(); now = now.copy(showMoves = !now.showMoves) } },
                { LoungeTableTool(it, store, game.id, mode, state.dailyModeActive, ready = !dealing && !gather, newGame = if (friends || endless) ({ restart() }) else null) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.ROYAL); val shown = remember(motion) { arrayOfNulls<Any>(8) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != picks.toList() || shown[4] != clearing || shown[5] != viewer || shown[6] != open || shown[7] != now.showMoves) {
                    val fresh = dealing && (shown[0] as? PresidentState)?.let { it.round != now.round || it.phase == PresidentPhase.SETUP || it.phase == PresidentPhase.OVER } != false
                    if (fresh) { var z = 0; for (c in Cards.deck()) motion.put(c, here.mid - Offset(here.cw / 2f, here.ch / 2), false, 60 + z++) }
                    motion.settle(presidentPlaces(here, now, viewer, open, picks.toSet(), gather, fresh, clearing), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = picks.toList(); shown[4] = clearing; shown[5] = viewer; shown[6] = open; shown[7] = now.showMoves
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (!President.human(now, now.turn) && ready && acting) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint.isNotEmpty()) rememberInfiniteTransition().animateFloat(.3f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val viewerLatest by rememberUpdatedState(viewer); val openLatest by rememberUpdatedState(open); val picksLatest by rememberUpdatedState(picks.toSet())
            LoungeFelt(LoungeLook.THRONE, Modifier.fillMaxSize(), shape = FeltShape.OVAL, markAt = Offset(here.mid.x / area.width, here.mid.y / area.height), mark = { c, r, col -> presidentMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = presidentWords(now, viewer, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }; Key.P -> { pass(); true }
                    Key.Enter, Key.Spacebar -> { if (now.phase == PresidentPhase.SWAP) give() else playPicked(); true }; else -> false } }.focusable()
                    .pointerInput(here, session, viewer, yours) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.hands.isEmpty() || !openLatest || !(s.phase == PresidentPhase.PLAY || s.phase == PresidentPhase.SWAP)) return@awaitEachGesture
                            val h = s.hands[viewerLatest]; val xs = here.hand(h.size)
                            val hit = h.indices.reversed().firstOrNull { i -> val lift = if (h[i] in picksLatest) here.ch * .16f else 0f; Rect(Offset(xs[i], here.handY - lift), Size(here.cw.toFloat(), here.ch)).inflate(3.dp.toPx()).contains(down.position) } ?: return@awaitEachGesture
                            down.consume(); val card = h[hit]; val home = Offset(xs[hit], here.handY); var moved = false; var at = down.position; var lost = false
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }; ch.consume(); at = ch.position
                                if (!moved && (at - down.position).getDistance() > 9.dp.toPx()) { moved = true; motion.grab(listOf(card)) }
                                if (moved) motion.follow(listOf(card), home + (at - down.position), Offset.Zero)
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            if (!moved) { if (!lost) tapCard(card); return@awaitEachGesture }
                            motion.release(listOf(card)); if (lost) return@awaitEachGesture
                            if (at.y < here.handY - here.ch * .35f && latest.phase == PresidentPhase.PLAY) playPicked(if (card in picksLatest) picksLatest.toList() else listOf(card))
                            if (latest.hands.getOrNull(viewerLatest)?.contains(card) == true) motion.settle(presidentPlaces(here, latest, viewerLatest, openLatest, picks.toSet(), gather, false, clearing), here.cw.toFloat())
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { presidentDais(here, now) }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c in hint) drawCardGlow(art, at, pulse?.value ?: .8f) }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 0..3) {
                        if (p == viewer) continue
                        val spot = loungeSpot(p, viewer, 4); val out = now.order.indexOf(p); val n = now.hands.getOrNull(p)?.size ?: 0
                        val line = when {
                            now.phase == PresidentPhase.SETUP -> if (friends && human(p)) "Person" else CasinoRivals[faces[p]].style
                            out >= 0 -> President.Titles[out]
                            now.titles[p] >= 0 -> "${President.Titles[now.titles[p]]} · $n"
                            else -> "$n cards"
                        }
                        parlourSeat(faces[p], here.seats[spot], here.r, nameOf(p), line, ink, mood = if (out == 0) .9f else if (now.phase == PresidentPhase.OVER && out == 3) -.3f else 0f,
                            think = if (now.turn == p && !human(p)) think?.value ?: 0f else 0f, active = if (now.turn == p && ready && acting) 1f else 0f, accent = if (friends && human(p)) PresidentMine else PresidentGold)
                        val crown = if (now.phase == PresidentPhase.OVER || out >= 0) out else now.titles[p]
                        if (crown == 0) presidentCrown(here.seats[spot] + Offset(0f, -here.r * 1.12f), here.r * .55f)
                    }
                    for ((who, text) in bubbles) { val spot = loungeSpot(who, viewer, 4); val at = if (spot == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[spot]; loungeBubble(text, at + Offset(0f, if (spot == 0) 0f else -here.r * 1.55f), if (spot == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                    if (!dealing) presidentStatus(here, now, viewer, yours, covered, picks.size, ink, ::nameOf)
                }
            }
            Canvas(Modifier.fillMaxSize()) { loungePops(pops, ink) }; SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == PresidentPhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { PresidentSetup(mode, level, now.people, now.rounds) { start(it) } }
            val pad = with(LocalDensity.current) { (here.ch * 1.2f + 34 * here.dp).toDp() }
            // On a tall table the buttons sit above the hand; on a low, wide one they stand beside it so the pile stays in view.
            val side = here.wide && here.size.height < here.size.width * .62f
            AnimatedVisibility(yours && now.phase == PresidentPhase.PLAY, if (side) Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = 34.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = pad), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                val playBtn: @Composable (Modifier) -> Unit = { m -> if (picks.isNotEmpty()) LookButton(when (picks.size) { 1 -> "Play it"; 2 -> "Play the pair"; 3 -> "Play three"; else -> "Play four" }, m, height = 46.dp) { playPicked() } }
                val passBtn: @Composable (Modifier) -> Unit = { m -> if (!President.leading(now)) LookButton("Pass", m, quiet = true, height = 46.dp) { pass() } }
                if (side) Column(Modifier.width(130.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { playBtn(Modifier.fillMaxWidth()); passBtn(Modifier.fillMaxWidth()) }
                else Row(Modifier.widthIn(max = 340.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { passBtn(Modifier.weight(1f)); playBtn(Modifier.weight(1.3f)) }
            }
            AnimatedVisibility(yours && now.phase == PresidentPhase.SWAP, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .85f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                PresidentSwapPad(now, viewer, picks.size, ::nameOf) { give() } }
            AnimatedVisibility(panel && now.phase == PresidentPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { PresidentPanel(now, friends, ::nameOf) { if (President.gameOver(now)) restart() else start() } }
            if (covered && !panel) LoungePass(nameOf(now.turn), (if (now.phase == PresidentPhase.SWAP) "Give back your cards." else "It is your turn to play.") + " Keep your cards hidden from the others.") { store.playCardSlide(); seen = now.turn }
        }
    }
}

private fun presidentPlaces(p: ParlourFourPlan, s: PresidentState, viewer: Int, open: Boolean, picks: Set<Card>, gather: Boolean, fresh: Boolean, clearing: Boolean): List<Placed> = buildList {
    val deck = Cards.deck()
    if (gather || s.phase == PresidentPhase.SETUP || s.hands.isEmpty()) { deck.forEachIndexed { i, c -> add(Placed(c, p.mid - Offset(p.cw / 2f, p.ch / 2) + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val dealt = HashMap<Card, Float>(); if (fresh) for (q in 0..3) s.hands[q].forEachIndexed { i, c -> dealt[c] = (i * 4 + q) * (1.1f / 52) }
    val legal = if (s.showMoves && open && s.turn == viewer && s.phase == PresidentPhase.PLAY) President.playable(s, viewer) else null
    val h = s.hands[viewer]; val xs = p.hand(h.size); val got = s.got[viewer].toSet()
    h.forEachIndexed { i, c -> val lift = if (c in picks && open) p.ch * .16f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), open, 400 + i, dealt[c] ?: if (c in got && s.phase == PresidentPhase.SWAP) .1f else 0f, dim = legal != null && c !in legal)) }
    for (q in 0..3) { if (q == viewer) continue; val spot = loungeSpot(q, viewer, 4); val hs = s.hands[q]; val tilt0 = when (spot) { 1 -> 90f; 3 -> -90f; else -> 180f }
        parlourBacks(hs.size, p.backsAt(spot, hs.size), p.cw * p.small, p.backSpread(spot, hs.size)).forEachIndexed { i, (c, tilt) -> val card = hs.sortedBy { it.id }[i]; add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2), false, 100 + spot * 15 + i, dealt[card] ?: 0f, tilt = tilt0 + tilt, size = p.small)) } }
    // The pile: each play a little fan, each new play laid on top and a touch higher.
    val onPile = s.pile.flatten().toSet()
    val heapAt = p.mid + Offset(if (p.wide) p.cw * 2.7f else p.cw * 1.9f, if (p.wide) p.ch * .1f else p.ch * .95f) - Offset(p.cw / 2f, p.ch / 2)
    val gone = deck.filter { c -> s.hands.none { c in it } && c !in onPile }
    gone.forEachIndexed { i, c -> add(Placed(c, heapAt + Offset(((c.id * 37) % 9 - 4) * p.dp, ((c.id * 53) % 9 - 4) * p.dp), false, 10 + i, 0f, tilt = ((c.id * 31) % 40 - 20).toFloat(), size = .55f)) }
    s.pile.forEachIndexed { k, set -> val back = s.pile.size - 1 - k; val n = set.size
        set.forEachIndexed { i, c -> val x = (i - (n - 1) / 2f) * p.cw * .34f; val at = if (clearing) heapAt else p.mid - Offset(p.cw / 2f, p.ch / 2) + Offset(x + back * p.cw * .06f, -back * p.ch * .08f + if (back > 0) -p.ch * .05f else 0f)
            add(Placed(c, at, !clearing, 300 + k * 5 + i, 0f, tilt = if (clearing) 0f else ((c.id * 29) % 9 - 4) * 1.2f + (i - (n - 1) / 2f) * 6f, dim = back > 0 && !clearing, size = if (clearing) .55f else 1f)) } }
}

/** A gold-edged dais in the middle, where the plays land. */
private fun DrawScope.presidentDais(p: ParlourFourPlan, s: PresidentState) {
    if (s.phase == PresidentPhase.SETUP) return
    val r = p.ch * .95f; drawCircle(Color.Black.copy(alpha = .12f), r, p.mid + Offset(0f, 3 * p.dp)); drawCircle(Color.White.copy(alpha = .06f), r, p.mid)
    drawCircle(PresidentGold.copy(alpha = .45f), r, p.mid, style = Stroke(2f * p.dp)); drawCircle(PresidentGold.copy(alpha = .2f), r * .92f, p.mid, style = Stroke(p.dp))
    if (s.pile.isEmpty()) presidentCrown(p.mid, p.cw * .34f, Color.White.copy(alpha = .14f))
}

/** A small gold crown. */
private fun DrawScope.presidentCrown(c: Offset, s: Float, colour: Color = PresidentGold) {
    val path = Path().apply { moveTo(c.x - s, c.y + s * .45f); lineTo(c.x - s, c.y - s * .25f); lineTo(c.x - s * .5f, c.y + s * .1f); lineTo(c.x, c.y - s * .55f); lineTo(c.x + s * .5f, c.y + s * .1f); lineTo(c.x + s, c.y - s * .25f); lineTo(c.x + s, c.y + s * .45f); close() }
    if (colour == PresidentGold) drawPath(path, Color.Black.copy(alpha = .3f), style = Stroke(s * .25f))
    drawPath(path, if (colour == PresidentGold) Brush.verticalGradient(listOf(Color(0xFFFFF1B0), PresidentGold, Color(0xFFB07A1E)), c.y - s * .6f, c.y + s * .5f) else Brush.verticalGradient(listOf(colour, colour)))
    for (x in listOf(-1f, 0f, 1f)) drawCircle(if (colour == PresidentGold) Color(0xFFE0485A) else colour, s * .13f, Offset(c.x + x * s, c.y + if (x == 0f) -s * .62f else -s * .32f))
}

private fun DrawScope.presidentStatus(p: ParlourFourPlan, s: PresidentState, viewer: Int, yours: Boolean, covered: Boolean, picked: Int, ink: TextMeasurer, name: (Int) -> String) {
    if (s.phase == PresidentPhase.SETUP || s.hands.isEmpty()) return
    val y = p.handY - p.ch * .32f; val top = President.top(s)
    val line = when {
        s.phase == PresidentPhase.OVER -> "Round ${s.round}: ${President.Titles[s.titles[viewer]].let { if (name(viewer) == "You") "you are $it" else "${name(viewer)} is $it" }}"
        covered -> "Waiting for ${name(s.turn)}"
        s.phase == PresidentPhase.SWAP -> if (yours) "" else "${name(s.turn)} is giving cards back"
        s.hands[viewer].isEmpty() -> "You are out: ${President.Titles[s.order.indexOf(viewer).coerceAtLeast(0)]}"
        !yours -> if (name(s.turn) == "You") "Your turn" else "${name(s.turn)} to play"
        top == null -> if (picked > 0) "Lead them, or choose more of a kind" else "Your lead: play one card, or a pair or more"
        else -> { val what = when (top.size) { 1 -> "the ${Cards.rankWord(top[0].rank)}"; 2 -> "the pair of ${Cards.rankWord(top[0].rank)}s"; 3 -> "three ${Cards.rankWord(top[0].rank)}s"; else -> "four ${Cards.rankWord(top[0].rank)}s" }; "Beat $what, or pass" }
    }
    if (line.isNotEmpty()) parlourPill(line, Offset(p.size.width / 2, y - 16 * p.dp - if (yours && s.phase == PresidentPhase.PLAY && !(p.wide && p.size.height < p.size.width * .62f)) 56 * p.dp else 0f), ink)
    val mine = s.titles[viewer].takeIf { it >= 0 && s.phase != PresidentPhase.OVER }?.let { President.Titles[it] }; val at = parlourMinePillAt(p, s.hands[viewer].size, y)
    if (mine != null && at != null) parlourPill(mine, at, ink, PresidentMine, Color(0xFF14204A))
}

/** A crown in a laurel ring, woven in the velvet. */
private fun DrawScope.presidentMark(c: Offset, r: Float, col: Color) {
    drawCircle(col, r * 1.1f, c, style = Stroke(r * .014f))
    for (side in listOf(-1f, 1f)) for (i in 0 until 7) { val a = (200f + i * 20f) * (Math.PI.toFloat() / 180f); val at = Offset(c.x + side * kotlin.math.cos(a) * r * .82f, c.y - kotlin.math.sin(a) * r * .82f)
        withTransform({ rotate(side * (i * 20f - 60f), at) }) { drawOval(col, Offset(at.x - r * .05f, at.y - r * .1f), Size(r * .1f, r * .2f)) } }
    presidentCrown(c, r * .42f, col)
}

@Composable
private fun PresidentSetup(mode: BoardMode, level: Int, people: Int, rounds: Int, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(people.coerceIn(2, 4)) }
    when (mode) {
        BoardMode.FRIENDS -> ParlourPanel("President with friends", "Pass the phone round. Seats nobody takes are played by the computer.") {
            LoungePeoplePicker(n, 2..4) { n = it }
            LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) }
        }
        else -> ParlourPanel("President", if (mode == BoardMode.ENDLESS) "Game after game against three computers. Get rid of your cards first." else "$rounds rounds against three computers. Go out first to be President; most points wins level $level.") {
            LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(1) }
        }
    }
}

@Composable
private fun PresidentSwapPad(s: PresidentState, viewer: Int, picked: Int, name: (Int) -> String, give: () -> Unit) {
    val n = s.owe[viewer]; val to = s.titles.indexOf(3 - s.titles[viewer]); val got = s.got[viewer]
    ParlourPanel(if (s.titles[viewer] == 0) "You are President" else "You are Vice President", "${name(to)} gave you ${got.joinToString(" and ") { "the " + it.words }}. Choose $n card${if (n > 1) "s" else ""} to give back.", width = 310.dp) {
        LookButton(if (picked == n) "Give ${if (n == 1) "it" else "them"} to ${name(to)}" else "Choose $n card${if (n > 1) "s" else ""} below", Modifier.fillMaxWidth(), height = 48.dp) { give() }
    }
}

@Composable
private fun PresidentPanel(s: PresidentState, friends: Boolean, name: (Int) -> String, next: () -> Unit) {
    val over = President.gameOver(s); val lead = President.leader(s)
    val title = if (over) (if (!friends && President.youWon(s)) "You win the game" else "${name(lead)} ${if (name(lead) == "You") "win" else "wins"} the game") else "Round ${s.round} of ${s.rounds}"
    ParlourPanel(title, if (over) "Final points after ${s.rounds} rounds." else "Next round the Scum gives the President two best cards.", width = 330.dp) {
        ParlourScores(listOf("", "Title", "Total"), s.order.map { p -> listOf(name(p), President.Titles[s.titles[p]].replace("Vice President", "Vice P.").replace("Vice Scum", "Vice S."), "${s.totals[p]}  (+${President.Points[s.titles[p]]})") }, mark = s.order.indexOf(if (friends) lead else 0))
        LookButton(if (over) "New game" else "Next round", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun presidentWords(s: PresidentState, viewer: Int, name: (Int) -> String) = buildString {
    append("President, round ${s.round} of ${s.rounds}. "); if (s.hands.isEmpty()) return@buildString
    President.top(s)?.let { append("On the pile: ${it.joinToString { c -> c.words }}. ") }
    for (p in 0..3) if (p != viewer) append("${name(p)} has ${s.hands[p].size} cards. ")
    append("Your cards: ${s.hands[viewer].joinToString { it.words }}. "); append(if (s.turn == viewer) "Your turn." else "${name(s.turn)} to play.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.presidentCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF4A5FC8), Color(0xFF141A5A)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.presidentCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.ROYAL)

internal val PresidentGuide = listOf(
    GuidePage("Get rid of your cards", "Be the first to play all your cards. The 3 is lowest; aces are high and 2s are highest of all.", 3.4f) { t, ink ->
        presidentCloth(); val a = presidentCards(size.width * .13f, ink); val cs = Cards.list("3C 7D TH QS AC 2H")
        cs.forEachIndexed { i, c -> val k = parlourEase(t, .1f + i * .2f, .5f + i * .2f); drawCard(a, c, Offset(size.width * .1f + i * a.w * .9f, size.height * .45f - i * size.height * .04f * k), 1f, if (i == 5) .4f * k else 0f, 0f) }
        clothWords("low  →  high", Offset(size.width * .5f, size.height * .18f), size.width * .05f, PresidentGold, ink)
    },
    GuidePage("Beat the pile", "Play the same number of cards, higher. A pair beats a pair; three beat three.", 3.6f) { t, ink ->
        presidentCloth(); val a = presidentCards(size.width * .16f, ink); val c = Offset(size.width * .5f, size.height * .45f)
        for ((k, pair) in listOf(Cards.list("6S 6H"), Cards.list("9C 9D"), Cards.list("KH KS")).withIndex()) { val e = parlourEase(t, .2f + k * .8f, .6f + k * .8f); if (e > 0f) pair.forEachIndexed { i, card -> drawCard(a, card, c + Offset((i - .5f) * a.w * .4f - a.w / 2f + k * 6f, -a.h / 2f - k * a.h * .08f + (1 - e) * size.height * .3f), 1f, parlourHump(e) * .3f, (i - .5f) * 10f) } }
    },
    GuidePage("Pass and clear", "You may always pass. When everyone else has passed, the last player clears the pile and leads anything.", 3.4f) { t, ink ->
        presidentCloth(); val u = size.width
        listOf("Pass", "Pass", "Pass").forEachIndexed { i, w -> val k = parlourEase(t, .2f + i * .45f, .5f + i * .45f); if (k > 0f) { val at = Offset(u * (.22f + i * .28f), size.height * .3f); drawRoundRect(Color(0xFFFFFBF2).copy(alpha = k), at - Offset(u * .1f, u * .045f), Size(u * .2f, u * .09f), CornerRadius(u * .045f)); clothWords(w, at, u * .045f, Color(0xFF14204A).copy(alpha = k), ink) } }
        val a = presidentCards(u * .16f, ink); val e = parlourEase(t, 1.8f, 2.6f); drawCard(a, Cards.of("QD"), Offset(u * .5f - a.w / 2f + e * u * .3f, size.height * .55f), 1f - e, 0f, e * 30f, scale = 1f - e * .4f)
    },
    GuidePage("President and Scum", "First out is President, last is Scum. Next round the Scum hands over their two best cards and gets two back.", 3.6f) { t, ink ->
        presidentCloth(); val u = size.width; presidentCrown(Offset(u * .25f, size.height * .3f), u * .08f); clothWords("President", Offset(u * .25f, size.height * .5f), u * .045f, PresidentGold, ink); clothWords("Scum", Offset(u * .75f, size.height * .5f), u * .045f, Color.White.copy(alpha = .8f), ink)
        val a = presidentCards(u * .12f, ink); val k = parlourEase(t, .6f, 1.6f); for ((i, c) in Cards.list("2S AH").withIndex()) drawCard(a, c, Offset(u * (.72f - .47f * k) - a.w / 2f + i * a.w * .4f, size.height * .62f - parlourHump(k) * size.height * .1f), 1f, parlourHump(k) * .4f, 0f)
    }
)

/** A crown resting on a pair of 2s. */
internal fun DrawScope.presidentCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = presidentCards(u * .28f, ink); val c = Offset(center.x, center.y + u * .08f)
    drawWinGlow(c, u * .5f, .45f, PresidentGold)
    withTransform({ rotate(-10f, Offset(c.x, c.y + a.h)) }) { drawCard(a, Cards.of("2S"), Offset(c.x - a.w * .85f, c.y - a.h / 2), 1f, .2f, 0f) }
    withTransform({ rotate(10f, Offset(c.x, c.y + a.h)) }) { drawCard(a, Cards.of("2H"), Offset(c.x - a.w * .15f, c.y - a.h / 2), 1f, .3f, 0f) }
    presidentCrown(Offset(c.x, c.y - a.h * .62f), u * .15f)
}
