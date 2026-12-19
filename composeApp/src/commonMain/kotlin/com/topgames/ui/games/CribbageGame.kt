package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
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
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun CribbageGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { CribbageTable(game, state, store, mode) }
}

private val CribbageBlue = Color(0xFF3E9BEA)
private val CribbageCoral = Color(0xFFEE6A4E)
private val CribbageBrass = Color(0xFFF2C86A)

/** Where everything lies on the pub table: the opponent across, the peg board, the pack, the count and the crib, your hand. */
private class CribbagePlan(val size: Size, d: Density, val wide: Boolean) {
    val dp = d.density; val edge = 12 * dp; val cw: Int; val ch: Float; val small = .62f; val r: Float
    val oppY: Float; val board: Rect; val rowY: Float; val deckAt: Offset; val starterAt: Offset; val cribAt: Offset; val pileX: Float; val handY: Float; val face: Offset
    init {
        val w = size.width; val h = size.height
        cw = (if (wide) minOf(h * .16f / CARD_RATIO, (w - 2 * edge) / 8f) else minOf((w - 2 * edge) / 4.7f, h * .14f / CARD_RATIO)).coerceAtMost(100 * dp).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
        r = minOf(22 * dp, ch * small * .5f); oppY = edge + ch * small / 2 + 2 * dp
        val top = oppY + ch * small / 2 + 10 * dp; handY = h - edge - ch
        val bh = minOf(h * .23f, (w - 2 * edge) * .36f); val bw = minOf(w - 2 * edge, bh * 3.4f)
        board = Rect((w - bw) / 2, top, (w + bw) / 2, top + bh)
        rowY = (board.bottom + 30 * dp + handY - 30 * dp) / 2 + 6 * dp
        deckAt = Offset(edge + 4 * dp, rowY - ch / 2); starterAt = deckAt + Offset(cw * 1.1f, 0f)
        cribAt = Offset(w - edge - cw - 2 * dp, rowY - ch / 2); pileX = starterAt.x + cw * 1.3f
        face = Offset(edge + r * 1.15f, oppY)
    }
    fun pile(i: Int, n: Int): Offset { val room = cribAt.x - 10 * dp - pileX - cw; val step = if (n <= 1) 0f else minOf(cw * .42f, room / (n - 1)); return Offset(pileX + i * step, rowY - ch / 2) }
    fun hand(n: Int) = parlourFan(n, cw.toFloat(), edge, size.width - edge, .95f)
    fun opp(n: Int): List<Float> { val w = cw * small; val step = w * .58f; val total = step * (n - 1) + w; val c = size.width * .6f; return List(n) { c - total / 2 + it * step } }
    /** The cards being counted in the show: four and the starter, side by side across the middle. */
    fun show(i: Int, n: Int): Offset { val step = cw * .9f; val total = step * (n - 1) + cw; return Offset(size.width / 2 - total / 2 + i * step, rowY - ch / 2) }

    // The board: two blocks of four rows of thirty holes, a start and a game hole at the left end, the scores at the right.
    private val m = board.height * .09f; private val leftZone = board.width * .085f; private val rightZone = board.width * .085f; private val sep = board.height * .07f
    private val rowH = (board.height - 2 * m - sep) / 8f; val pitch = (board.width - leftZone - rightZone - m) / (29f + 5 * .7f)
    private fun hx(i: Int) = board.left + leftZone + i * pitch + (i / 5) * pitch * .7f
    fun rowCentre(row: Int) = board.top + m + rowH * (row + .5f) + if (row >= 4) sep else 0f
    /** The middle of hole [n] (1..120) of player [p]; 0 and -1 are the start holes, 121 the game hole. */
    fun hole(p: Int, n: Int): Offset {
        val firstRow = if (p == 0) 4 else 3
        if (n <= 0) return Offset(board.left + leftZone * (if (n == 0) .66f else .36f), rowCentre(firstRow))
        if (n >= 121) return Offset(board.left + leftZone * .5f, (rowCentre(3) + rowCentre(4)) / 2)
        val k = (n - 1) / 30; val i = (n - 1) % 30; val x = hx(if (k % 2 == 0) i else 29 - i)
        return Offset(x, rowCentre(if (p == 0) 4 + k else 3 - k))
    }
    fun scoreAt(p: Int) = Offset(board.right - rightZone * .52f, if (p == 0) (rowCentre(5) + rowCentre(6)) / 2 else (rowCentre(1) + rowCentre(2)) / 2)
    val holeR get() = minOf(pitch, rowH) * .2f
    val skunkX get() = (hx(29) + hx(0)) / 2
}

@Composable
private fun CribbageTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val endless = mode == BoardMode.ENDLESS; val friends = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CribbageState>(store, slot, session) { it.endless == endless && it.friends == friends && (mode != BoardMode.LEVELS || it.level == level) && (it.phase == CribbagePhase.SETUP || it.hands.size == 2 && it.starter != null) && !Cribbage.gameOver(it) }
    var now by remember(session) { mutableStateOf(saved ?: Cribbage.new(level, endless, Random.nextLong(), friends)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }; val pops = rememberLoungePops()
    var plan by remember(session) { mutableStateOf<CribbagePlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; val picks = remember(session) { mutableStateListOf<Card>() }
    var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<Set<Card>>(emptySet()) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    var seen by remember(session) { mutableStateOf(if (friends) -1 else 0) }
    var shown by remember(session) { mutableStateOf(0f) } // how many items of the count on show have been read out
    val face = remember(level, mode) { (if (mode == BoardMode.LEVELS) level + 2 else 4) % 6 }
    val skill = when (mode) { BoardMode.LEVELS -> CribbageBot.skill(level); BoardMode.ENDLESS -> .8f; else -> .6f }
    fun human(p: Int) = Cribbage.human(now, p)
    fun nameOf(p: Int) = if (friends) loungePersonName(p) else if (p == 0) "You" else CasinoRivals[face].name
    fun whose(p: Int) = if (!friends && p == 0) "Your" else "${nameOf(p)}'s"
    val acting = now.phase == CribbagePhase.DISCARD || now.phase == CribbagePhase.PEG
    val ready = !dealing && !gather
    val covered = friends && acting && ready && now.turn != seen
    val viewer = if (friends) (if (seen >= 0) seen else Cribbage.pone(now)) else 0
    val open = !friends || seen == viewer && !covered || now.phase == CribbagePhase.SHOW
    val other = 1 - viewer
    val discarding = now.phase == CribbagePhase.DISCARD && ready && !covered && human(viewer) && !now.thrown[viewer] && (!friends || now.turn == viewer)
    val pegging = now.phase == CribbagePhase.PEG && ready && !covered && now.turn == viewer && human(viewer)
    val cutting = now.phase == CribbagePhase.CUT && ready && human(Cribbage.pone(now))
    val askCount = now.phase == CribbagePhase.SHOW && ready && !Cribbage.counted(now) && now.showStep <= 2 && human(Cribbage.showOwner(now)) && !now.countForMe
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1500); bubbles.remove(b) } }
    fun apply(next: CribbageState) { hint = emptySet(); if (sel != null && next.hands[viewer].contains(sel) != true) sel = null; now = next }
    fun play(c: Card) {
        if (!pegging) return
        if (c !in Cribbage.legal(now)) { motion.shake(listOf(c)); store.playTap(); say(viewer, "That would pass 31"); return }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playCardSlide(); apply(Cribbage.play(now, c))
    }
    fun tapCard(c: Card) {
        when {
            discarding -> { if (c in picks) picks.remove(c) else { if (picks.size >= 2) picks.removeAt(0); picks += c }; store.playCardSlide() }
            pegging -> if (sel == c) play(c) else { sel = c; store.playCardSlide() }
            else -> { sel = if (sel == c) null else c; store.playCardSlide() }
        }
    }
    fun throwTwo() { if (!discarding || picks.size != 2) return; haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playCardSlide(); val two = picks.toList(); picks.clear(); apply(Cribbage.discard(now, viewer, two)) }
    fun cut() { if (!cutting) return; store.playCardRiffle(); apply(Cribbage.cut(now)) }
    fun claim(n: Int?) { if (!askCount) return; store.playTap(); shown = 0f; apply(Cribbage.count(now, n)) }
    fun help() {
        store.playTap()
        when {
            discarding -> { now = now.copy(hints = now.hints + 1); val two = CribbageBot.discard(CribbageBot.view(now, viewer), 1f, CardRandom(1)); hint = two.toSet(); picks.clear(); picks.addAll(two) }
            pegging -> { now = now.copy(hints = now.hints + 1); val c = CribbageBot.peg(CribbageBot.view(now, viewer), 1f, CardRandom(1)); hint = setOf(c); sel = c }
            askCount -> { now = now.copy(hints = now.hints + 1); claim(null) }
        }
        if (hint.isNotEmpty()) scope.launch { val h = hint; tablePause(3200); if (hint == h) hint = emptySet() }
    }
    fun start() {
        if (gather || dealing) return
        scope.launch {
            if (now.phase != CribbagePhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(500) }
            picks.clear(); sel = null; val next = Cribbage.dealNext(now); if (friends) seen = -1; now = next; dealing = true; gather = false
        }
    }
    fun restart() { if (gather || dealing) return; finished = false; now = Cribbage.new(level, endless, Random.nextLong(), friends).copy(countForMe = now.countForMe, showMoves = now.showMoves, games = now.games, wonGames = now.wonGames); seen = if (friends) -1 else 0; picks.clear() }

    // Pegs: the back peg leaps over the front one. Each player's moving peg flies from [pegFrom] to the new front hole.
    val pegK = remember(session) { listOf(Animatable(1f), Animatable(1f)) }; val pegFrom = remember(session) { mutableStateListOf(now.front[0], now.front[1]) }
    val pegSeen = remember(session) { mutableStateListOf(now.front[0], now.front[1], now.back[0], now.back[1]) }
    for (p in 0..1) LaunchedEffect(session, p, now.front[p]) {
        val to = now.front[p]; if (to == pegSeen[p]) return@LaunchedEffect
        val gained = to - pegSeen[p]; val from = if (to > pegSeen[p]) pegSeen[2 + p] else to; pegSeen[p] = to; pegSeen[2 + p] = now.back[p]; pegFrom[p] = from
        if (from == to) { pegK[p].snapTo(1f); return@LaunchedEffect }
        pegK[p].snapTo(0f); store.playClip("wood_piece_lift.wav", 0, .35f)
        pegK[p].animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        store.playClip(listOf("board_place_1.wav", "board_place_2.wav", "board_place_3.wav")[(to + p) % 3], 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        plan?.let { pl -> sparks.burst(pl.hole(p, to), if (p == 0 && !friends) CribbageBlue else CribbageBrass, pl.pitch * 1.4f, 6, .5f); if (gained > 0) pops.add("+$gained", pl.hole(p, to) - Offset(0f, pl.pitch * 2.5f), if (p == 0 && !friends) Color(0xFF8CC8FF) else Color(0xFFFFB199), big = gained >= 6) }
    }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(6) { tablePause(110); store.playCardSlide() }; tablePause(550); dealing = false }
    // What was just scored is said aloud by whoever scored it.
    LaunchedEffect(session, now.newsStep, now.news) {
        val s = now; if (s.news.isEmpty() || s.phase == CribbagePhase.SHOW) return@LaunchedEffect
        for (item in s.news) {
            when {
                item.points == 0 -> say(1 - s.newsBy, item.words)
                item.words == "Go" || item.words == "Last card" -> say(s.newsBy, "${item.words} for 1")
                else -> say(s.newsBy, "${item.words} for ${item.points}")
            }
            if (item.points > 0) store.playClip("chime_bamboo_${(s.front[s.newsBy] / 15 % 8) + 1}.wav", 0, .55f)
            tablePause(700)
        }
    }
    // The computer: throws, cuts, pegs and counts.
    LaunchedEffect(session, now.step, dealing, gather, finished) {
        val s = now; if (dealing || gather || finished) return@LaunchedEffect
        val act = when (s.phase) {
            CribbagePhase.DISCARD -> (0..1).any { !s.thrown[it] && !Cribbage.human(s, it) }
            CribbagePhase.CUT -> !Cribbage.human(s, Cribbage.pone(s))
            CribbagePhase.PEG -> !Cribbage.human(s, s.turn)
            CribbagePhase.SHOW -> !Cribbage.counted(s) && s.showStep <= 2 && (!Cribbage.human(s, Cribbage.showOwner(s)) || s.countForMe)
            else -> false
        }
        if (!act) return@LaunchedEffect
        tablePause(when (s.phase) { CribbagePhase.DISCARD -> 900; CribbagePhase.CUT -> 700; CribbagePhase.SHOW -> 600; else -> 650 })
        val next = withContext(Dispatchers.Default) { CribbageBot.act(s, skill, CardRandom(s.luck * 7 + s.step)) }
        if (now === s) { if (next.played.size > s.played.size) store.playCardSlide(); if (s.phase == CribbagePhase.CUT) store.playCardRiffle(); if (s.phase == CribbagePhase.SHOW) shown = 0f; apply(next) }
    }
    // A count on show is read out item by item, then the next hand comes in.
    LaunchedEffect(session, now.showStep, now.claims.size) {
        val s = now; if (!Cribbage.counted(s)) return@LaunchedEffect
        val items = s.news.filter { it.points > 0 && it.words != "Counted" }
        shown = 0f; tablePause(350)
        for ((i, item) in items.withIndex()) { shown = i + 1f; store.playClip("chime_bamboo_${(i % 8) + 1}.wav", 0, .5f); tablePause(560) }
        shown = items.size + 1f; tablePause(if (items.isEmpty()) 1300 else 1500)
        if (now === s && s.phase == CribbagePhase.SHOW) now = Cribbage.advance(s)
    }
    LaunchedEffect(session, now.phase) {
        val s = now; if (s.phase != CribbagePhase.OVER || finished) return@LaunchedEffect
        tablePause(900); val w = Cribbage.winner(s) ?: 0; val win = !friends && w == 0
        cheer = when { friends -> "${nameOf(w)} wins!"; win -> if (Cribbage.skunk(s)) "A skunk! You win!" else "You win the game!"; else -> "${nameOf(1)} wins the game" }
        if (win || friends) { store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); plan?.let { p -> sparks.burst(p.hole(w, 121), CribbageBrass, p.pitch * 3f, 24, 1.3f) } } else store.playEffect(FoleyEffect.CARD_SNAP)
        tablePause(1600); cheer = null
        when (mode) {
            BoardMode.LEVELS -> { finished = true; if (win) store.recordVaultWin(game, s.front[0], "Level $level won!", Cribbage.stars(s)) else store.recordVaultLoss(game, "${nameOf(1)} reached 121", "You pegged ${s.front[0]}. Keep the cards that score together, and try again.") }
            BoardMode.ENDLESS -> store.updateVaultBestScore(game, s.wonGames)
            else -> {}
        }
    }

    CardRoom(
        top = { m, wide ->
            val title = when (mode) { BoardMode.LEVELS -> "Level $level · first to 121"; BoardMode.ENDLESS -> "Endless · games won ${now.wonGames}"; else -> "Friends · first to 121" }
            SlimGoal(m, title, (now.front[viewer].toFloat() / now.goal).coerceIn(0f, 1f), listOf((if (friends) "P${viewer + 1}" else "you") to "${now.front[viewer]}", (if (friends) "P${other + 1}" else "them") to "${now.front[other]}", "deal" to "${now.deal}"), wide)
        },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint.isNotEmpty(), ready = discarding || pegging || askCount) { help() } },
                { LoungeMovesTool(it, now.showMoves) { store.playTap(); now = now.copy(showMoves = !now.showMoves) } },
                { LoungeTableTool(it, store, game.id, mode, state.dailyModeActive, ready = ready, newGame = if (friends || endless) ({ restart() }) else null) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { CribbagePlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.GARNET); val memo = remember(motion) { arrayOfNulls<Any>(8) }; val focus = remember { FocusRequester() }
            val shownStep = if (Cribbage.counted(now)) now.showStep else -1
            SideEffect {
                plan = here
                if (memo[0] !== now || memo[1] !== here || memo[2] != gather || memo[3] != sel || memo[4] != picks.toList() || memo[5] != viewer || memo[6] != open || memo[7] != now.showMoves) {
                    val fresh = dealing && (memo[0] as? CribbageState)?.let { it.deal != now.deal || it.phase == CribbagePhase.SETUP || it.phase == CribbagePhase.OVER } != false
                    if (fresh) { var z = 0; for (c in Cards.deck()) motion.put(c, here.deckAt + packStep(z, here.cw, 6), false, z++) }
                    motion.settle(cribbagePlaces(here, now, viewer, open, sel, picks.toSet(), gather, fresh), here.cw.toFloat(), jump = !fresh && (memo[0] == null || memo[1] !== here))
                    memo[0] = now; memo[1] = here; memo[2] = gather; memo[3] = sel; memo[4] = picks.toList(); memo[5] = viewer; memo[6] = open; memo[7] = now.showMoves
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (!dealing && !gather && (now.phase == CribbagePhase.PEG && !human(now.turn) || now.phase == CribbagePhase.DISCARD && !friends && !now.thrown[1])) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint.isNotEmpty() || cutting) rememberInfiniteTransition().animateFloat(.3f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val selLatest by rememberUpdatedState(sel); val viewerLatest by rememberUpdatedState(viewer); val openLatest by rememberUpdatedState(open); val picksLatest by rememberUpdatedState(picks.toSet())
            val countGlow = if (shownStep >= 0) now.news.filter { it.points > 0 && it.words != "Counted" }.getOrNull(shown.toInt() - 1)?.cards?.toSet() ?: emptySet() else emptySet()
            CribbageWood(Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = cribbageWords(now, viewer, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }
                    Key.DirectionLeft, Key.DirectionRight -> { val cs = latest.hands[viewerLatest]; if (cs.isNotEmpty() && openLatest) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                    Key.Enter, Key.Spacebar -> { sel?.let { tapCard(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here, session, viewer, discarding, pegging) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest
                            if (s.phase == CribbagePhase.CUT && Rect(here.deckAt, Size(here.cw * 2.2f, here.ch)).inflate(8.dp.toPx()).contains(down.position)) { down.consume(); cut(); return@awaitEachGesture }
                            if (!openLatest || s.phase != CribbagePhase.PEG && s.phase != CribbagePhase.DISCARD) return@awaitEachGesture
                            val h = s.hands[viewerLatest]; val xs = here.hand(h.size)
                            val hit = h.indices.reversed().firstOrNull { i -> val lift = if (h[i] == selLatest || h[i] in picksLatest) here.ch * .16f else 0f; Rect(Offset(xs[i], here.handY - lift), Size(here.cw.toFloat(), here.ch)).inflate(3.dp.toPx()).contains(down.position) } ?: return@awaitEachGesture
                            down.consume(); val card = h[hit]; val home = Offset(xs[hit], here.handY); var moved = false; var at = down.position; var lost = false
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }; ch.consume(); at = ch.position
                                if (!moved && (at - down.position).getDistance() > 9.dp.toPx()) { moved = true; motion.grab(listOf(card)) }
                                if (moved) motion.follow(listOf(card), home + (at - down.position), Offset.Zero)
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            if (!moved) { if (!lost) tapCard(card); return@awaitEachGesture }
                            motion.release(listOf(card)); if (lost) return@awaitEachGesture
                            if (at.y < here.handY - here.ch * .35f) { if (latest.phase == CribbagePhase.PEG) play(card) else tapCard(card) }
                            if (latest.hands[viewerLatest].contains(card)) motion.settle(cribbagePlaces(here, latest, viewerLatest, openLatest, sel, picks.toSet(), gather, false), here.cw.toFloat())
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    cribbageBoard(here, ink)
                    cribbagePegs(here, now, pegFrom, pegK.map { it.value }, ink)
                    cribbageTableMarks(here, now, ink, viewer, ::whose, cutting, pulse?.value ?: 0f)
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c in hint) drawCardGlow(art, at, pulse?.value ?: .8f); if (c in countGlow) drawCardGlow(art, at, .95f, Color.White) }
                Canvas(Modifier.fillMaxSize()) {
                    drawRival(face.takeIf { !friends } ?: (other + 1), here.face, here.r, mood = if (now.phase == CribbagePhase.OVER) (if (Cribbage.winner(now) == other) .9f else -.3f) else 0f, think = think?.value ?: 0f)
                    val tag = Offset(here.face.x + here.r * 1.2f + 34 * here.dp, here.face.y); parlourPill(nameOf(other), tag, ink, cap = 12f)
                    if (now.dealer == other && now.phase != CribbagePhase.SETUP) { val d = here.face + Offset(here.r * .9f, here.r * .7f); val k = here.r * .34f; drawCircle(Color.Black.copy(alpha = .25f), k, d + Offset(0f, here.dp * 1.5f)); drawCircle(Color(0xFFFFFBF0), k, d); drawCircle(Color(0xFFB07A1E), k, d, style = Stroke(here.dp * 1.4f)); clothWords("D", d, k * 1.1f, Color(0xFF3F1B45), ink) }
                    for ((who, text) in bubbles) { val at = if (who == viewer) Offset(here.size.width / 2, here.handY - here.ch * .55f) else here.face + Offset(here.r * 3.2f, here.r * 1.6f); loungeBubble(text, at, if (who == viewer) at + Offset(0f, here.ch * .4f) else here.face, 1f, ink) }
                    cribbageStatus(here, now, viewer, discarding, pegging, cutting, askCount, picks.size, sel, ink, ::nameOf, ::whose, shownStep, shown)
                }
            }
            Canvas(Modifier.fillMaxSize()) { loungePops(pops, ink) }; SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == CribbagePhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                CribbageSetup(mode, level, now.countForMe, { now = now.copy(countForMe = it) }) { start() } }
            AnimatedVisibility(discarding && picks.size == 2, Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { (here.ch * 1.32f + 28 * here.dp).toDp() }), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                LookButton(if (now.dealer == viewer) "Throw to my crib" else "Throw to ${whose(now.dealer).lowercase().replaceFirstChar { c -> c.uppercase() }} crib", height = 48.dp) { throwTwo() } }
            AnimatedVisibility(cutting, Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { (here.ch * 1.32f + 28 * here.dp).toDp() }), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                LookButton("Cut the pack", height = 48.dp) { cut() } }
            AnimatedVisibility(askCount, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                CribbageCountPad(now, ::whose, { now = now.copy(countForMe = true); claim(null) }) { claim(it) } }
            AnimatedVisibility(Cribbage.showDone(now) && ready, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { CribbageDealPanel(now, ::nameOf) { start() } }
            AnimatedVisibility(now.phase == CribbagePhase.OVER && mode != BoardMode.LEVELS && cheer == null, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { CribbageEndPanel(now, friends, ::nameOf) { restart() } }
            if (covered) LoungePass(nameOf(now.turn), if (now.phase == CribbagePhase.DISCARD) "Choose two cards for the crib. Keep your cards hidden from the others." else "It is your turn to peg. Keep your cards hidden from the others.") { store.playCardSlide(); seen = now.turn }
        }
    }
}

private fun cribbagePlaces(p: CribbagePlan, s: CribbageState, viewer: Int, open: Boolean, sel: Card?, picks: Set<Card>, gather: Boolean, fresh: Boolean): List<Placed> = buildList {
    val deck = Cards.deck(); val other = 1 - viewer
    if (gather || s.phase == CribbagePhase.SETUP || s.starter == null) { deck.forEachIndexed { i, c -> add(Placed(c, p.deckAt + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val inPlay = (s.hands.flatten() + s.crib + s.played + s.starter).toSet()
    val rest = deck.filter { it !in inPlay }
    rest.forEachIndexed { i, c -> add(Placed(c, p.deckAt + packStep(i, p.cw, 6), false, i)) }
    val dealt = HashMap<Card, Float>(); if (fresh) for (i in 0 until 6) for (k in 0..1) { val who = (s.dealer + 1 + k) % 2; s.hands[who].getOrNull(i)?.let { dealt[it] = (i * 2 + k) * .09f } }
    val cutDone = s.phase != CribbagePhase.DISCARD && s.phase != CribbagePhase.CUT
    add(Placed(s.starter, if (cutDone) p.starterAt else p.deckAt + packStep(rest.size, p.cw, 6), cutDone, if (cutDone) 60 else rest.size + 1, if (cutDone) .1f else 0f, bend = .2f))
    val showing = s.phase == CribbagePhase.SHOW || s.phase == CribbagePhase.OVER && s.played.size == 8 && s.hands.all { it.isEmpty() }
    val onShow = if (s.phase == CribbagePhase.SHOW && s.showStep <= 2) Cribbage.showCards(s).toSet() else emptySet()
    // Your hand (or the kept four in the show) along the foot.
    val mine = if (showing) s.kept[viewer] else s.hands[viewer]; val xs = p.hand(mine.size)
    val legal = if (s.showMoves && s.phase == CribbagePhase.PEG && s.turn == viewer) Cribbage.legal(s, viewer).toSet() else null
    mine.forEachIndexed { i, c -> if (c in onShow) return@forEachIndexed; val lift = if (open && (c == sel || c in picks)) p.ch * .16f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), open, 400 + i, dealt[c] ?: 0f, dim = legal != null && open && c !in legal)) }
    // The other hand across the table: small backs, turned up for the show.
    val theirs = if (showing) s.kept[other] else s.hands[other]; val ox = p.opp(theirs.size)
    theirs.sortedBy { it.id }.forEachIndexed { i, c -> if (c in onShow) return@forEachIndexed; add(Placed(c, Offset(ox[i] + p.cw * p.small / 2 - p.cw / 2f, p.oppY - p.ch / 2), showing, 100 + i, dealt[c] ?: 0f, size = p.small)) }
    // The crib beside the dealer's side of the table.
    s.crib.forEachIndexed { i, c -> if (c in onShow) return@forEachIndexed; add(Placed(c, p.cribAt + Offset(i * 1.5f * p.dp, -i * 1.5f * p.dp), false, 200 + i, .15f + i * .05f, size = .78f)) }
    // The pegging: this count's cards in a row, the earlier ones turned over beneath.
    if (!showing) {
        val done = s.played.dropLast(s.pile.size)
        done.forEachIndexed { i, c -> add(Placed(c, p.pile(0, 1) + Offset(-p.cw * .16f + i * .8f * p.dp, i * .8f * p.dp), false, 250 + i, size = .9f)) }
        s.pile.forEachIndexed { i, c -> add(Placed(c, p.pile(i, s.pile.size), true, 300 + i, tilt = ((c.id * 29) % 7 - 3) * 1.1f)) }
    }
    // The show: the hand being counted and the starter, side by side in the middle.
    if (onShow.isNotEmpty()) { val row = Cribbage.showCards(s).sortedWith(compareBy({ it.rank }, { it.suit })) + s.starter; row.forEachIndexed { i, c -> removeAll { it.card == c }; add(Placed(c, p.show(i, row.size), true, 500 + i, i * .05f, bend = .15f)) } }
}

/** The pub table: warm planks of oak, lit from the upper left, darker at the edges. */
@Composable
private fun CribbageWood(modifier: Modifier) {
    val dark = Look.dark
    // A pub lamp sways gently over the table; its warm pool of light drifts across the planks.
    val sway = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)))
    Spacer(modifier.drawWithCache {
        val round = 22.dp.toPx(); val light = if (dark) Color(0xFF6A4228) else Color(0xFFC99A64); val deep = if (dark) Color(0xFF2A160C) else Color(0xFF7E5230)
        val rng = Random(41); val planks = 5; val ph = size.height / planks
        val lines = List(140) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        val knots = List(6) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), CornerRadius(round))) }
        onDrawBehind {
            for (i in 0..4) drawRoundRect(Color.Black.copy(alpha = .07f), Offset(0f, i * 1.3f * density), size, CornerRadius(round))
            clipPath(shape) {
                for (k in 0 until planks) {
                    val y = k * ph; val tone = lerp(light, deep, .15f + .12f * ((k * 7) % 3))
                    drawRect(Brush.verticalGradient(listOf(lerp(tone, Color.White, .06f), tone, lerp(tone, Color.Black, .12f)), y, y + ph), Offset(0f, y), Size(size.width, ph))
                    drawLine(Color.Black.copy(alpha = .35f), Offset(0f, y), Offset(size.width, y), 1.2f * density); drawLine(Color.White.copy(alpha = .10f), Offset(0f, y + 1.5f * density), Offset(size.width, y + 1.5f * density), density)
                }
                for ((a, b, c) in lines) { val y = a * size.height; drawLine(Color.Black.copy(alpha = .04f + .07f * c), Offset(0f, y), Offset(size.width, y + (b - .5f) * ph * .3f), density * (.6f + c)) }
                for ((a, b, c) in knots) { val o = Offset(a * size.width, b * size.height); drawOval(Color.Black.copy(alpha = .08f), o - Offset(10f * density * (1 + c), 4f * density), Size(20f * density * (1 + c), 8f * density)) }
                drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .08f else .16f), Color.Transparent, Color.Black.copy(alpha = .30f)), Offset(size.width * .38f, size.height * .3f), size.maxDimension * .85f))
            }
            clipPath(shape) {
                val a = sway.value * 2 * kotlin.math.PI.toFloat(); val lamp = Offset(size.width * (.5f + .18f * kotlin.math.cos(a)), size.height * (.42f + .06f * kotlin.math.sin(a * 2))); val lr = size.maxDimension * .45f + 1f
                drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE2A8).copy(alpha = if (dark) .10f else .14f), Color(0xFFFFE2A8).copy(alpha = 0f)), lamp, lr), lr, lamp)
            }
            drawRoundRect(Color.White.copy(alpha = if (dark) .15f else .35f), size = size, cornerRadius = CornerRadius(round), style = Stroke(density))
        }
    })
}

/** The maple peg board with brass ends: lanes of holes in fives, a skunk line, the start and game holes, the scores at the end. */
private fun DrawScope.cribbageBoard(p: CribbagePlan, ink: TextMeasurer) {
    val b = p.board; val dark = Look.dark; val r = CornerRadius(b.height * .18f)
    drawRoundRect(Color.Black.copy(alpha = .28f), b.topLeft + Offset(2 * p.dp, 5 * p.dp), b.size, r)
    val wa = if (dark) Color(0xFFB88A58) else Color(0xFFF0CC92); val wb = if (dark) Color(0xFF7A5434) else Color(0xFFC8935A)
    drawRoundRect(Brush.linearGradient(listOf(lerp(wa, Color.White, .12f), wa, wb, wa), b.topLeft, b.bottomRight), b.topLeft, b.size, r)
    val rng = Random(9); for (i in 0 until 60) { val y = b.top + rng.nextFloat() * b.height; drawLine(Color(0xFF6A3E1A).copy(alpha = .05f + rng.nextFloat() * .08f), Offset(b.left + 4 * p.dp, y), Offset(b.right - 4 * p.dp, y + (rng.nextFloat() - .5f) * 6 * p.dp), p.dp * (.6f + rng.nextFloat())) }
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent, Color.Black.copy(alpha = .25f)), b.top, b.bottom), b.topLeft, b.size, r, style = Stroke(1.4f * p.dp))
    // Lanes tinted with each player's colour, a brass inlay between the two blocks.
    for (q in 0..1) { val rows = if (q == 0) 4..7 else 0..3; val top = p.rowCentre(rows.first) - (p.rowCentre(1) - p.rowCentre(0)) * .5f; val bot = p.rowCentre(rows.last) + (p.rowCentre(1) - p.rowCentre(0)) * .5f
        drawRoundRect((if (q == 0) CribbageBlue else CribbageCoral).copy(alpha = .13f), Offset(p.hole(q, 1).x - p.pitch * .6f, top), Size(p.hole(q, 30).x - p.hole(q, 1).x + p.pitch * 1.2f, bot - top), CornerRadius(p.pitch * .5f)) }
    val mid = (p.rowCentre(3) + p.rowCentre(4)) / 2; drawLine(Color(0xFF7A5A20), Offset(b.left + b.width * .1f, mid + p.dp), Offset(b.right - b.width * .1f, mid + p.dp), 2.6f * p.dp); drawLine(CribbageBrass, Offset(b.left + b.width * .1f, mid), Offset(b.right - b.width * .1f, mid), 1.8f * p.dp)
    // The skunk line, between 90 and 91, on the last street.
    for (q in 0..1) { val y = p.rowCentre(if (q == 0) 7 else 0); val x = (p.hole(q, 90).x + p.hole(q, 91).x) / 2; drawLine(Color(0xFF5A3418).copy(alpha = .55f), Offset(p.hole(q, 91).x + p.pitch * .5f, y - p.pitch * .6f), Offset(p.hole(q, 91).x + p.pitch * .5f, y + p.pitch * .6f), 1.4f * p.dp); if (x < 0) Unit }
    val hr = p.holeR
    for (q in 0..1) for (n in -1..120) { val c = p.hole(q, n); drawCircle(Color(0xFF2A160A).copy(alpha = .85f), hr, c); drawCircle(Color.White.copy(alpha = .35f), hr, c + Offset(.5f * p.dp, .8f * p.dp), style = Stroke(.6f * p.dp)) }
    val g = p.hole(0, 121); drawCircle(Color(0xFF8A5E1A), hr * 2.4f, g); drawCircle(CribbageBrass, hr * 2.0f, g); drawCircle(Color(0xFF2A160A), hr * 1.1f, g)
    // Scores at the end of each block.
    for (q in 0..1) { val c = p.scoreAt(q); val col = if (q == 0) CribbageBlue else CribbageCoral; val w = p.board.width * .07f; val h = minOf(w * .78f, (p.rowCentre(2) - p.rowCentre(0)) * 1.1f)
        drawRoundRect(Color.Black.copy(alpha = .25f), c - Offset(w / 2, h / 2 - p.dp), Size(w, h), CornerRadius(h * .3f)); drawRoundRect(lerp(col, Color.Black, .2f), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h * .3f)) }
}

private fun DrawScope.cribbagePeg(c: Offset, colour: Color, r: Float, lift: Float) {
    val ground = c; val top = c - Offset(0f, r * (1.6f + lift * 5f))
    drawOval(Color.Black.copy(alpha = .35f - lift * .15f), ground - Offset(r * (1.1f + lift), r * .45f) + Offset(r * .5f, r * .3f), Size(r * (2.2f + lift * 2), r * .9f))
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(colour, Color.White, .35f), colour, lerp(colour, Color.Black, .35f)), top.x - r * .55f, top.x + r * .55f), Offset(top.x - r * .55f, top.y), Size(r * 1.1f, (ground.y - top.y).coerceAtLeast(r * .5f)), CornerRadius(r * .3f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(colour, Color.White, .6f), colour, lerp(colour, Color.Black, .3f)), top - Offset(r * .3f, r * .35f), r * 1.4f), r * .95f, top)
}

private fun DrawScope.cribbagePegs(p: CribbagePlan, s: CribbageState, from: List<Int>, k: List<Float>, ink: TextMeasurer) {
    val r = maxOf(p.holeR * 2.3f, 3.6f * p.dp)
    for (q in 0..1) {
        val col = if (q == 0) CribbageBlue else CribbageCoral
        val still = p.hole(q, s.back[q]); cribbagePeg(still, col, r, 0f)
        val e = k[q]; val a = p.hole(q, from[q]); val b = p.hole(q, s.front[q]); val hop = sin(e * PI.toFloat())
        cribbagePeg(a + (b - a) * e, col, r, hop)
    }
    // The scores in the board's end panels.
    for (q in 0..1) clothWords("${s.front[q]}", p.scoreAt(q), p.board.width * .035f, Color.White, ink)
}

/** The count, the crib's owner and the pack's place, written on the table. */
private fun DrawScope.cribbageTableMarks(p: CribbagePlan, s: CribbageState, ink: TextMeasurer, viewer: Int, whose: (Int) -> String, cutting: Boolean, pulse: Float) {
    if (s.phase == CribbagePhase.SETUP) return
    if (s.crib.isNotEmpty() && s.phase != CribbagePhase.SHOW) parlourPill("${whose(s.dealer)} crib", Offset(p.cribAt.x + p.cw / 2f, p.rowY - p.ch * .5f - 14 * p.dp).let { Offset(it.x.coerceAtMost(p.size.width - 52 * p.dp), it.y) }, ink, cap = 12f)
    if (cutting) drawCardGlow(artFor(p.cw.toFloat(), ink), p.deckAt, pulse, Color.White)
    if (s.phase == CribbagePhase.PEG) {
        val c = Offset((p.pileX + p.cw * 1.4f).coerceAtMost(p.cribAt.x - 30 * p.dp), p.rowY - p.ch / 2 - 22 * p.dp); val rr = 19 * p.dp
        drawCircle(Color.Black.copy(alpha = .3f), rr, c + Offset(0f, 2 * p.dp)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1C0), CribbageBrass, Color(0xFF9A6A20)), c - Offset(rr * .3f, rr * .35f), rr * 1.5f), rr, c)
        drawCircle(Color.White.copy(alpha = .6f), rr * .82f, c, style = Stroke(p.dp)); clothWords("${s.count}", c, rr * 1.05f, Color(0xFF3A2408), ink)
    }
}

private fun DrawScope.cribbageStatus(p: CribbagePlan, s: CribbageState, viewer: Int, discarding: Boolean, pegging: Boolean, cutting: Boolean, askCount: Boolean, picked: Int, sel: Card?, ink: TextMeasurer, name: (Int) -> String, whose: (Int) -> String, shownStep: Int, shown: Float) {
    if (s.phase == CribbagePhase.SETUP) return
    val y = p.handY - p.ch * .32f - 16 * p.dp
    val line = when {
        s.phase == CribbagePhase.OVER -> "${name(Cribbage.winner(s) ?: 0)} reached 121"
        discarding -> if (picked < 2) "Choose two cards for ${whose(s.dealer).lowercase().let { if (it == "your") "your" else whose(s.dealer) }} crib" else "Throw them, or choose again"
        s.phase == CribbagePhase.DISCARD -> "Waiting for the crib"
        cutting -> "Cut the pack for the starter"
        s.phase == CribbagePhase.CUT -> "${name(Cribbage.pone(s))} cuts the pack"
        pegging -> if (sel != null) "Tap it again or drag it up" else "Your turn: the count is ${s.count}"
        s.phase == CribbagePhase.PEG -> "${name(s.turn)} to play"
        askCount -> ""
        shownStep >= 0 -> { val items = s.news.filter { it.points > 0 && it.words != "Counted" }; val n = shown.toInt().coerceAtMost(items.size); val who = if (shownStep == 2) "${whose(s.dealer)} crib" else "${whose(Cribbage.showOwner(s.copy(showStep = shownStep)))} hand"
            if (n == 0 && items.isEmpty()) "$who: nothing to count" else { var t = 0; val said = items.take(n).joinToString(" · ") { t += it.points; "${it.words.replace("Run of ", "run of ").replace("Fifteen", "fifteen").replace("Pair", "pair")} $t" }.replaceFirstChar { it.uppercase() }
                if (shown > items.size) "$who: ${s.claims.getOrElse(shownStep) { t }}" + (if (s.claims.getOrElse(shownStep) { t } < items.sumOf { it.points }) " (there were ${items.sumOf { it.points }})" else "") else "$who · $said" } }
        Cribbage.showDone(s) -> ""
        else -> ""
    }
    if (line.isNotEmpty()) parlourPill(line, Offset(p.size.width / 2, if (shownStep >= 0) p.rowY + p.ch / 2 + 22 * p.dp else y), ink)
}

@Composable
private fun CribbageSetup(mode: BoardMode, level: Int, auto: Boolean, setAuto: (Boolean) -> Unit, go: () -> Unit) {
    ParlourPanel(if (mode == BoardMode.FRIENDS) "Cribbage for two" else "Cribbage", when (mode) {
        BoardMode.FRIENDS -> "Two people pass the phone. First to 121 holes wins."
        BoardMode.ENDLESS -> "Game after game against the computer, for as long as you like."
        else -> "Peg your way round the board. Reach 121 first to win level $level."
    }) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 290.dp || LocalDensity.current.fontScale > 1.1f
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LookChip("I count", !auto, Modifier.weight(1f)) { setAuto(false) }
                LookChip(if (compact) "Auto" else "Count for me", auto, Modifier.weight(1f)) { setAuto(true) }
            }
        }
        LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go() }
    }
}

/** Counting your own hand: say how many points you see. You peg what you say, never more than is there. */
@Composable
private fun CribbageCountPad(s: CribbageState, whose: (Int) -> String, auto: () -> Unit, claim: (Int) -> Unit) {
    var n by remember(s.showStep, s.deal) { mutableStateOf(0) }
    val what = if (s.showStep == 2) "${whose(s.dealer)} crib" else "${whose(Cribbage.showOwner(s))} hand"
    ParlourPanel("Count ${what.replaceFirst("Your ", "your ")}", "Fifteens, pairs, runs, a flush and his nobs. How many points?", width = 320.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LookButton("−", Modifier.width(64.dp), quiet = true, height = 52.dp) { if (n > 0) n-- }
            Text("$n", Modifier.weight(1f), fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            LookButton("+", Modifier.width(64.dp), quiet = true, height = 52.dp) { if (n < 29) n++ }
        }
        LookButton("Peg $n", Modifier.fillMaxWidth(), height = 48.dp) { claim(n) }
        LookButton("Count for me from now on", Modifier.fillMaxWidth(), quiet = true, height = 42.dp) { auto() }
    }
}

@Composable
private fun CribbageDealPanel(s: CribbageState, name: (Int) -> String, next: () -> Unit) {
    val pone = Cribbage.pone(s)
    ParlourPanel("Deal ${s.deal} counted", "Next, ${name(pone)} deals and ${name(s.dealer)} counts first.", width = 310.dp) {
        ParlourScores(listOf("", "Hand", "Crib", "Score"), listOf(
            listOf(name(pone), "${s.claims.getOrElse(0) { 0 }}", "", "${s.front[pone]}"),
            listOf(name(s.dealer), "${s.claims.getOrElse(1) { 0 }}", "${s.claims.getOrElse(2) { 0 }}", "${s.front[s.dealer]}")), mark = if (pone == 0) 0 else 1)
        LookButton("Next deal", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

@Composable
private fun CribbageEndPanel(s: CribbageState, friends: Boolean, name: (Int) -> String, again: () -> Unit) {
    val w = Cribbage.winner(s) ?: 0
    ParlourPanel(if (friends) "${name(w)} wins" else if (w == 0) "You win the game" else "${name(1)} wins the game", if (Cribbage.skunk(s)) "A skunk: the other peg never passed 90." else "Games won: ${s.wonGames} of ${s.games}.") {
        ParlourScores(listOf("", "Holes"), listOf(listOf(name(0), "${s.front[0]}"), listOf(name(1), "${s.front[1]}")), mark = w)
        LookButton("New game", Modifier.fillMaxWidth(), height = 50.dp) { again() }
    }
}

private fun cribbageWords(s: CribbageState, viewer: Int, name: (Int) -> String) = buildString {
    append("Cribbage. ${name(0)} ${s.front[0]}, ${name(1)} ${s.front[1]}. "); if (s.starter == null) return@buildString
    if (s.phase == CribbagePhase.PEG) append("The count is ${s.count}. ")
    if (s.phase != CribbagePhase.DISCARD && s.phase != CribbagePhase.CUT) append("The starter is the ${s.starter!!.words}. ")
    append("Your cards: ${s.hands[viewer].joinToString { it.words }}. ")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.cribbageGuideWood() { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC99A64), Color(0xFF8E5E34))), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.cribbageCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.GARNET)

internal val CribbageGuide = listOf(
    GuidePage("Two to the crib", "Each player gets six cards and throws two into the dealer's crib. The crib scores for the dealer.", 3.4f) { t, ink ->
        cribbageGuideWood(); val a = cribbageCards(size.width * .15f, ink); val cs = Cards.list("5H 5C JD 6S KC 2H")
        cs.forEachIndexed { i, c -> val go = i >= 4; val k = if (go) parlourEase(t, .6f + (i - 4) * .3f, 1.2f + (i - 4) * .3f) else 0f
            val home = Offset(size.width * .1f + i * a.w * .78f, size.height * .58f); val to = Offset(size.width * .72f + (i - 4) * 3f, size.height * .14f)
            drawCard(a, c, home + (to - home) * k, if (go && k > .5f) 0f else 1f, parlourHump(k) * .4f, 0f) }
        clothWords("Crib", Offset(size.width * .72f + a.w * .5f, size.height * .1f), size.width * .04f, Color.White, ink)
    },
    GuidePage("Peg to 31", "Take turns laying cards and adding them up. Fifteen or 31 scores two, so do pairs and runs.", 3.6f) { t, ink ->
        cribbageGuideWood(); val a = cribbageCards(size.width * .16f, ink); val cs = Cards.list("7S 8D 9H"); val counts = listOf(7, 15, 24)
        var n = 0; cs.forEachIndexed { i, c -> val k = parlourEase(t, .2f + i * .7f, .6f + i * .7f); if (k > 0f) { n = i; drawCard(a, c, Offset(size.width * .18f + i * a.w * .5f, size.height * .45f + (1 - k) * size.height * .3f), 1f, parlourHump(k) * .3f, 0f) } }
        val c = Offset(size.width * .78f, size.height * .3f); drawCircle(CribbageBrass, size.width * .08f, c); clothWords("${counts[n]}", c, size.width * .06f, Color(0xFF3A2408), ink)
        if (t > 1.0f && t < 1.9f) clothWords("Fifteen for 2", Offset(size.width * .5f, size.height * .2f), size.width * .045f, Color.White, ink)
        if (t > 1.9f) clothWords("Run of 3 for 3", Offset(size.width * .5f, size.height * .2f), size.width * .045f, Color.White, ink)
    },
    GuidePage("Count your hand", "With the starter, count fifteens, pairs, runs, a flush and the jack of the starter's suit.", 3.8f) { t, ink ->
        cribbageGuideWood(); val a = cribbageCards(size.width * .15f, ink); val cs = Cards.list("5H 5C 6S 4D JC")
        val lit = when { t < 1f -> setOf(0, 4); t < 1.8f -> setOf(1, 4); t < 2.6f -> setOf(0, 1); else -> setOf(0, 2, 3) }
        cs.forEachIndexed { i, c -> val at = Offset(size.width * .08f + i * a.w * 1.12f, size.height * .42f); if (i in lit) drawCardGlow(a, at, .9f, Color.White); drawCard(a, c, at, 1f, if (i in lit) .3f else 0f, 0f) }
        clothWords(when { t < 1f -> "Fifteen 2"; t < 1.8f -> "Fifteen 4"; t < 2.6f -> "Pair 6"; else -> "Run of 3, 9" }, Offset(size.width * .5f, size.height * .2f), size.width * .05f, Color.White, ink)
    },
    GuidePage("Peg round to 121", "Every point moves your peg. The back peg leaps over the front one. First home wins.", 3.6f) { t, _ ->
        cribbageGuideWood(); val y = size.height * .5f; val pitch = size.width * .06f
        drawRoundRect(Color(0xFFF0CC92), Offset(size.width * .05f, y - pitch * 1.6f), Size(size.width * .9f, pitch * 3.2f), CornerRadius(pitch))
        for (i in 0 until 14) drawCircle(Color(0xFF2A160A), pitch * .18f, Offset(size.width * .1f + i * pitch, y))
        val k = parlourEase(t, .6f, 1.4f); val a = Offset(size.width * .1f + 2 * pitch, y); val b = Offset(size.width * .1f + 9 * pitch, y)
        cribbagePeg(Offset(size.width * .1f + 5 * pitch, y), CribbageBlue, pitch * .3f, 0f); cribbagePeg(a + (b - a) * k, CribbageBlue, pitch * .3f, sin(k * PI.toFloat()))
    }
)

/** A peg board with two pegs, the five of hearts and a jack fanned over it. */
internal fun DrawScope.cribbageCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val c = Offset(center.x, center.y)
    val bw = u * .78f; val bh = u * .26f; val tl = Offset(c.x - bw / 2, c.y + u * .02f)
    drawRoundRect(Color.Black.copy(alpha = .25f), tl + Offset(0f, u * .015f), Size(bw, bh), CornerRadius(bh * .3f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF6D6A0), Color(0xFFC8935A)), tl, tl + Offset(bw, bh)), tl, Size(bw, bh), CornerRadius(bh * .3f))
    for (row in 0..3) for (i in 0 until 14) drawCircle(Color(0xFF2A160A).copy(alpha = .85f), u * .007f, tl + Offset(bw * .08f + i * bw * .062f + (i / 5) * bw * .02f, bh * (.2f + row * .2f)))
    drawLine(CribbageBrass, tl + Offset(bw * .06f, bh * .5f), tl + Offset(bw * .94f, bh * .5f), u * .006f)
    cribbagePeg(tl + Offset(bw * .4f, bh * .2f), CribbageCoral, u * .018f, 0f); cribbagePeg(tl + Offset(bw * .62f, bh * .8f), CribbageBlue, u * .018f, 0f)
    val a = cribbageCards(u * .24f, ink)
    drawCard(a, Cards.of("JD"), Offset(c.x - a.w * .95f, c.y - a.h * 1.02f), 1f, .2f, -12f); drawCard(a, Cards.of("5H"), Offset(c.x - a.w * .1f, c.y - a.h * 1.08f), 1f, .35f, 8f)
}
