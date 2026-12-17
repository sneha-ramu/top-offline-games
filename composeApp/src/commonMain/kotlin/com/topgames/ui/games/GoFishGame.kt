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
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun GoFishGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { GoFishTable(game, state, store, mode) }
}

private val GoFishFoam = Color(0xFF9FF2E8)
private val GoFishCoral = Color(0xFFFF8A6A)

@Composable
private fun GoFishTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val endless = mode == BoardMode.ENDLESS; val friends = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<GoFishState>(store, slot, session) { it.endless == endless && it.friends == friends && (mode != BoardMode.LEVELS || it.level == level) && (it.phase == GoFishPhase.SETUP || it.hands.size == it.players) && !GoFish.gameOver(it) }
    var now by remember(session) { mutableStateOf(saved ?: GoFish.new(level, endless, Random.nextLong(), friends, if (mode == BoardMode.LEVELS) GoFish.playersFor(level) else 3)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }; val pops = rememberLoungePops()
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var rank by remember(session) { mutableStateOf(0) }; var busy by remember(session) { mutableStateOf(false) }; var catchShown by remember(session) { mutableStateOf<Card?>(null) }
    var hintCard by remember(session) { mutableStateOf(0) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var panel by remember(session) { mutableStateOf(false) }; var heard by remember(session) { mutableStateOf(false) }
    var seen by remember(session) { mutableStateOf(if (friends) -1 else 0) }
    val faces = remember(level, mode) { val l = if (mode == BoardMode.LEVELS) level else 4; listOf(0, (l + 1) % 6, (l + 4) % 6, (l + 2) % 6) }
    val skill = when (mode) { BoardMode.LEVELS -> GoFishBot.skill(level); BoardMode.ENDLESS -> .8f; else -> .6f }
    fun human(p: Int) = GoFish.human(now, p)
    fun nameOf(p: Int) = if (friends) loungePersonName(p) else if (p == 0) "You" else CasinoRivals[faces[p]].name
    val n = now.players
    val ready = !dealing && !gather && !busy && catchShown == null
    val acting = now.phase == GoFishPhase.PLAY
    val covered = friends && acting && ready && now.turn != seen
    val viewer = if (friends) (if (seen >= 0) seen else 0) else 0
    val open = !friends || seen == viewer && !covered
    val yours = acting && ready && !covered && human(now.turn) && now.turn == viewer
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String, ms: Long = 1500) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(ms); bubbles.remove(b) } }
    fun question(by: Int, to: Int, r: Int) = if (nameOf(to) == "You") "Have you got any ${GoFish.rankName(r)}?" else "${nameOf(to)}, any ${GoFish.rankName(r)}?"
    /** Says the question, waits a breath, then the answer comes and the cards move. */
    suspend fun asked(s: GoFishState, to: Int, r: Int) {
        val by = s.turn; busy = true; say(by, question(by, to, r), 1700); store.playClip("bubble_pop_soft.wav", by, .45f); tablePause(850)
        if (now !== s) { busy = false; return }
        val next = GoFish.ask(s, to, r); val a = next.log.last(); rank = 0; hintCard = 0
        if (a.got > 0) { plan?.let { p -> pops.add("+${a.got}", loungeAbove(p, loungeSpot(by, viewer, n)), GoFishFoam, big = a.got >= 2) }; say(to, if (a.got == 1) "Here you go!" else "Here, ${a.got}!"); store.playCardSlide(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        else { say(to, "Go fish!"); store.playClip("sea_splash.wav", to, .4f) }
        now = next
        if (a.fished) { if (by == viewer && open) catchShown = next.caught; store.playClip(if (a.lucky) "reef_gold.wav" else "reef_catch.wav", by, .5f); if (a.lucky) { tablePause(500); say(by, "Lucky catch!") } }
        if (a.book != 0) { tablePause(300); store.playClip("marimba_win_note.wav", by, .35f); say(by, "A book of ${GoFish.rankName(a.book)}!"); plan?.let { p -> pops.add("Book!", p.mid, Color(0xFFFFD54A), big = true) }; plan?.let { p -> sparks.burst(goFishBooksAt(p, loungeSpot(by, viewer, n), next.books[by].size - 1), GoFishFoam, p.cw * .5f, 14, 1f) } }
        tablePause(if (a.fished && by == viewer) 900 else 450); catchShown = null; busy = false
    }
    fun ask(to: Int) {
        if (!yours || rank == 0) return
        GoFish.why(now, to, rank)?.let { store.playTap(); say(viewer, it); return }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); val s = now; val r = rank; scope.launch { asked(s, to, r) }
    }
    fun tapCard(c: Card) { store.playCardSlide(); rank = if (rank == c.rank) 0 else c.rank }
    fun help() {
        if (!yours) return; now = now.copy(hints = now.hints + 1); store.playTap()
        val (to, r) = GoFishBot.choose(GoFishBot.view(now, viewer), 1f, CardRandom(1)); rank = r; hintCard = r; say(viewer, "Try asking ${if (nameOf(to) == "You") "yourself" else nameOf(to)} for ${GoFish.rankName(r)}")
    }
    fun start(players: Int? = null) {
        if (gather || dealing) return; panel = false
        scope.launch {
            if (now.phase != GoFishPhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(450) }
            rank = 0; val next = GoFish.deal(now, players ?: now.players); if (friends) seen = -1; now = next; dealing = true; gather = false
        }
    }
    fun restart() { if (gather || dealing) return; panel = false; finished = false; rank = 0; now = GoFish.new(level, endless, Random.nextLong(), friends, now.players).copy(games = now.games, wonGames = now.wonGames); seen = if (friends) -1 else 0 }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playClip("sea_splash.wav", 0, .35f); repeat(9) { tablePause(90); store.playCardSlide() }; tablePause(700); dealing = false }
    LaunchedEffect(session, now.step, dealing, gather, busy, finished) {
        val s = now; if (dealing || gather || busy || finished || s.phase != GoFishPhase.PLAY || GoFish.human(s, s.turn)) return@LaunchedEffect
        tablePause(700); val (to, r) = withContext(Dispatchers.Default) { GoFishBot.choose(GoFishBot.view(s), skill, CardRandom(s.luck * 7 + s.step)) }
        if (now === s) asked(s, to, r)
    }
    LaunchedEffect(session, now.phase, busy) {
        val s = now; if (s.phase != GoFishPhase.OVER || finished || panel || busy) return@LaunchedEffect
        tablePause(700); val win = !friends && GoFish.youWon(s)
        if (friends || win) { store.playEffect(FoleyEffect.SUGAR_WIN); plan?.let { p -> sparks.burst(p.mid, GoFishFoam, p.cw * .9f, 22, 1.2f) } } else store.playEffect(FoleyEffect.CARD_SNAP)
        cheer = when { friends -> "${nameOf(GoFish.leader(s))} wins!"; win -> "You win!"; else -> "${nameOf(GoFish.leader(s))} wins" }; tablePause(1600); cheer = null
        when (mode) {
            BoardMode.LEVELS -> { finished = true; if (win) store.recordVaultWin(game, s.books[0].size, "Level $level won!", GoFish.stars(s)) else store.recordVaultLoss(game, "${nameOf(GoFish.leader(s))} made more books", "You made ${s.books[0].size}. Listen to what the others ask for, and try again.") }
            BoardMode.ENDLESS -> { store.updateVaultBestScore(game, s.wonGames); panel = true }
            else -> panel = true
        }
    }

    CardRoom(
        top = { m, wide ->
            val title = when (mode) { BoardMode.LEVELS -> "Level $level · ${n - 1} ${if (n == 2) "rival" else "rivals"}"; BoardMode.ENDLESS -> "Endless · games won ${now.wonGames}"; else -> "Friends · $n players" }
            val best = (0 until n).filter { it != viewer }.maxOfOrNull { now.books.getOrNull(it)?.size ?: 0 } ?: 0
            SlimGoal(m, title, (GoFish.bookCount(now) / 13f).coerceIn(0f, 1f), listOf("books" to "${now.books.getOrNull(viewer)?.size ?: 0}", "best" to "$best", "ocean" to "${now.ocean.size}"), wide)
        },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hintCard != 0, ready = yours) { help() } },
                { ToolTile(it, Icons.Rounded.History, "Heard", active = heard, ready = now.log.isNotEmpty()) { heard = !heard; store.playTap() } },
                { LoungeTableTool(it, store, game.id, mode, state.dailyModeActive, ready = !dealing && !gather && !busy, newGame = if (friends || endless) ({ restart() }) else null) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.NIGHT); val shown = remember(motion) { arrayOfNulls<Any>(7) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != rank || shown[4] != viewer || shown[5] != open || shown[6] != catchShown) {
                    val fresh = dealing && (shown[0] as? GoFishState)?.let { it.phase != GoFishPhase.PLAY || it.step != now.step } != false
                    if (fresh) { var z = 0; for (c in Cards.deck()) motion.put(c, here.mid - Offset(here.cw / 2f, here.ch / 2), false, 60 + z++) }
                    motion.settle(goFishPlaces(here, now, viewer, open, rank, gather, fresh, catchShown), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = rank; shown[4] = viewer; shown[5] = open; shown[6] = catchShown
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (!human(now.turn) && acting && !dealing) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse)) else null
            val sea = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)))
            val latest by rememberUpdatedState(now); val viewerLatest by rememberUpdatedState(viewer); val openLatest by rememberUpdatedState(open); val rankLatest by rememberUpdatedState(rank)
            GoFishSea(Modifier.fillMaxSize(), here)
            Canvas(Modifier.fillMaxSize()) { goFishBubbles(sea.value) }
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = goFishWords(now, viewer, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }; Key.Enter, Key.Spacebar -> { GoFish.targets(now).firstOrNull()?.let { ask(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.hands.isEmpty() || !openLatest || s.phase != GoFishPhase.PLAY) return@awaitEachGesture
                            // Tapping someone's seat asks them, once a rank is chosen.
                            if (rankLatest != 0) for (q in 0 until s.players) { if (q == viewerLatest) continue; val c = here.seats[loungeSpot(q, viewerLatest, s.players)]
                                if ((down.position - c).getDistance() < here.r * 1.6f) { down.consume(); ask(q); return@awaitEachGesture } }
                            val h = s.hands[viewerLatest]; val xs = here.hand(h.size)
                            val hit = h.indices.reversed().firstOrNull { i -> val lift = if (h[i].rank == rankLatest) here.ch * .16f else 0f; Rect(Offset(xs[i], here.handY - lift), Size(here.cw.toFloat(), here.ch)).inflate(3.dp.toPx()).contains(down.position) } ?: return@awaitEachGesture
                            down.consume(); tapCard(h[hit])
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { goFishPool(here, now) }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (hintCard != 0 && c.rank == hintCard && c in (now.hands.getOrNull(viewer) ?: emptyList())) drawCardGlow(art, at, .85f, GoFishFoam) }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 0 until n) {
                        if (p == viewer) continue
                        val spot = loungeSpot(p, viewer, n); val k = now.hands.getOrNull(p)?.size ?: 0; val b = now.books.getOrNull(p)?.size ?: 0
                        val line = if (now.phase == GoFishPhase.SETUP) (if (friends) "Friend" else CasinoRivals[faces[p]].style) else "$k card${if (k == 1) "" else "s"} · $b book${if (b == 1) "" else "s"}"
                        parlourSeat(if (friends) (p + 2) % 6 else faces[p], here.seats[spot], here.r, nameOf(p), line, ink, mood = if (now.phase == GoFishPhase.OVER && GoFish.leader(now) == p) .9f else .2f,
                            think = if (now.turn == p && !human(p)) think?.value ?: 0f else 0f, active = if (now.turn == p && acting && !dealing) 1f else 0f, accent = GoFishFoam)
                        if (rank != 0 && yours && k > 0) { val c = here.seats[spot]; drawCircle(GoFishFoam.copy(alpha = .55f), here.r * 1.25f, c, style = Stroke(2.5f * here.dp)) }
                    }
                    for ((who, text) in bubbles) { val spot = loungeSpot(who, viewer, n); val at = if (spot == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[spot]; loungeBubble(text, at + Offset(0f, if (spot == 0) (if (rank != 0 && yours) -96 * here.dp else 0f) else -here.r * 1.55f), if (spot == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                    if (!dealing) goFishStatus(here, now, viewer, yours, rank, ink, ::nameOf)
                    if (heard) goFishHeard(here, now, ink, ::nameOf)
                }
            }
            Canvas(Modifier.fillMaxSize()) { loungePops(pops, ink) }; SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == GoFishPhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { GoFishSetup(mode, level, now.players) { start(it) } }
            AnimatedVisibility(yours && rank != 0, Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { (here.ch * 1.2f + 34 * here.dp).toDp() }), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                Row(Modifier.widthIn(max = 380.dp).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val targets = GoFish.targets(now)
                    for (q in targets) LookButton(if (targets.size == 1) "Ask ${nameOf(q)} for ${GoFish.rankName(rank)}" else "Ask ${nameOf(q)}", Modifier.weight(1f), height = 46.dp) { ask(q) }
                }
            }
            AnimatedVisibility(panel && now.phase == GoFishPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { GoFishPanel(now, friends, ::nameOf) { start() } }
            if (covered) LoungePass(nameOf(now.turn), "Your turn to ask. Keep your cards hidden from the others.") { store.playCardSlide(); seen = now.turn }
        }
    }
}

/** Where the books of [spot] start, and the next one along. */
private fun goFishBooksAt(p: ParlourFourPlan, spot: Int, i: Int): Offset {
    val base = loungeTaken(p, spot); val step = p.cw * .26f
    return base + if (spot == 0) Offset(0f, -p.ch * 1.1f - i * p.ch * .12f) else Offset(i * step * (if (spot == 3) -1f else 1f), 0f)
}

private fun goFishPlaces(p: ParlourFourPlan, s: GoFishState, viewer: Int, open: Boolean, rank: Int, gather: Boolean, fresh: Boolean, catchShown: Card?): List<Placed> = buildList {
    val deck = Cards.deck(); val n = s.players
    if (gather || s.phase == GoFishPhase.SETUP || s.hands.isEmpty()) { deck.forEachIndexed { i, c -> add(Placed(c, p.mid - Offset(p.cw / 2f, p.ch / 2) + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val dealt = HashMap<Card, Float>(); if (fresh) { var k = 0; for (i in 0 until 7) for (q in 0 until n) s.hands[q].getOrNull(i)?.let { dealt[it] = (k++) * .05f } }
    // The ocean: cards face down, scattered in a pool in the middle.
    val pool = p.mid; val rr = p.cw * .9f
    s.ocean.forEachIndexed { i, c -> val a = (c.id * 137.5f) * (PI.toFloat() / 180f); val d = rr * (.25f + ((c.id * 61) % 100) / 100f * .75f)
        add(Placed(c, pool + Offset(kotlin.math.cos(a) * d * 1.25f, sin(a) * d * .7f) - Offset(p.cw / 2f, p.ch / 2), false, 20 + i, if (fresh) .2f + i * .006f else 0f, tilt = ((c.id * 47) % 90 - 45).toFloat(), size = .62f)) }
    val h = s.hands[viewer]; val xs = p.hand(h.size)
    h.forEachIndexed { i, c -> val lift = if (open && c.rank == rank) p.ch * .16f else 0f
        add(Placed(c, if (c == catchShown) p.mid - Offset(p.cw / 2f, p.ch * .9f) else Offset(xs[i], p.handY - lift), open, if (c == catchShown) 600 else 400 + i, dealt[c] ?: 0f, size = if (c == catchShown) 1.15f else 1f)) }
    for (q in 0 until n) { if (q == viewer) continue; val spot = loungeSpot(q, viewer, n); val hs = s.hands[q]; val tilt0 = when (spot) { 1 -> 90f; 3 -> -90f; else -> 180f }; val sorted = hs.sortedBy { it.id }
        parlourBacks(hs.size, p.backsAt(spot, hs.size), p.cw * p.small, p.backSpread(spot, hs.size)).forEachIndexed { i, (c, tilt) -> val card = sorted[i]; add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2), false, 100 + spot * 30 + i, dealt[card] ?: 0f, tilt = tilt0 + tilt, size = p.small)) } }
    // Books: four of a kind in a tidy little fan by whoever made them.
    for (q in 0 until n) { val spot = loungeSpot(q, viewer, n)
        s.books[q].forEachIndexed { b, r -> (0..3).forEach { k -> val c = Cards.of(r, k); add(Placed(c, goFishBooksAt(p, spot, b) + Offset(k * p.cw * .07f, 0f), true, 200 + q * 60 + b * 4 + k, 0f, tilt = if (spot % 2 == 1) 0f else -4f + k * 2f, size = .5f)) } } }
}

/** The deep: blue water lit from above, sun rays, sand, weed and coral along the bottom. */
@Composable
private fun GoFishSea(modifier: Modifier, p: ParlourFourPlan) {
    val dark = Look.dark
    Spacer(modifier.drawWithCache {
        val round = 22.dp.toPx(); val top = if (dark) Color(0xFF0E4A6E) else Color(0xFF3FB8D8); val deep = if (dark) Color(0xFF041828) else Color(0xFF0B5A8A)
        val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), CornerRadius(round))) }
        val rng = Random(17); val weeds = List(9) { Triple(rng.nextFloat(), .5f + rng.nextFloat() * .7f, rng.nextInt(3)) }
        onDrawBehind {
            clipPath(shape) {
                drawRect(Brush.verticalGradient(listOf(lerp(top, Color.White, .12f), top, deep)))
                for (i in 0 until 5) { val x = size.width * (.1f + i * .21f); val ray = Path().apply { moveTo(x, 0f); lineTo(x + size.width * .08f, 0f); lineTo(x + size.width * .2f - i * 8f, size.height * .8f); lineTo(x + size.width * .02f, size.height * .8f); close() }
                    drawPath(ray, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .05f else .13f), Color.Transparent), 0f, size.height * .8f)) }
                val sandY = size.height * .93f
                drawPath(Path().apply { moveTo(0f, sandY); quadraticBezierTo(size.width * .3f, sandY - size.height * .03f, size.width * .55f, sandY); quadraticBezierTo(size.width * .8f, sandY + size.height * .02f, size.width, sandY - size.height * .01f); lineTo(size.width, size.height); lineTo(0f, size.height); close() },
                    if (dark) Color(0xFF3A3A2A) else Color(0xFFE8D29A))
                for ((x, hgt, kind) in weeds) { val bx = x * size.width; val hh = size.height * .1f * hgt
                    if (kind == 2) { for (k in 0..2) drawLine(GoFishCoral.copy(alpha = if (dark) .5f else .85f), Offset(bx, sandY), Offset(bx + (k - 1) * hh * .35f, sandY - hh * (.7f + k % 2 * .3f)), 5.dp.toPx()) }
                    else drawPath(Path().apply { moveTo(bx, sandY); cubicTo(bx - hh * .3f, sandY - hh * .4f, bx + hh * .3f, sandY - hh * .7f, bx, sandY - hh) }, Color(0xFF2FA86A).copy(alpha = if (dark) .5f else .8f), style = Stroke(4.dp.toPx())) }
                drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .28f)), Offset(size.width / 2, size.height * .45f), size.maxDimension * .75f))
            }
            drawRoundRect(Color.White.copy(alpha = .25f), size = size, cornerRadius = CornerRadius(round), style = Stroke(density))
        }
    })
}

/** Bubbles drifting up, each on its own wobble. */
private fun DrawScope.goFishBubbles(t: Float) {
    for (i in 0 until 14) { val speed = .6f + (i * 37 % 10) / 10f; val k = ((t * speed + i * .137f) % 1f); val x = size.width * ((i * 71 % 100) / 100f) + sin((k * 6f + i) * PI.toFloat()) * 8f * density; val y = size.height * (1f - k)
        val r = (3f + (i % 4) * 2f) * density; drawCircle(Color.White.copy(alpha = .28f * (1f - k * .6f)), r, Offset(x, y), style = Stroke(density)); drawCircle(Color.White.copy(alpha = .35f), r * .25f, Offset(x - r * .35f, y - r * .35f)) }
}

/** A sandy ring round the ocean pool. */
private fun DrawScope.goFishPool(p: ParlourFourPlan, s: GoFishState) {
    if (s.phase == GoFishPhase.SETUP) return
    val w = p.cw * 2.7f; val h = p.cw * 1.75f; val tl = p.mid - Offset(w / 2, h / 2)
    drawOval(Color.Black.copy(alpha = .18f), tl + Offset(0f, 4 * p.dp), Size(w, h)); drawOval(Color(0xFF0A3E66).copy(alpha = .55f), tl, Size(w, h)); drawOval(GoFishFoam.copy(alpha = .5f), tl, Size(w, h), style = Stroke(2f * p.dp))
}

private fun DrawScope.goFishStatus(p: ParlourFourPlan, s: GoFishState, viewer: Int, yours: Boolean, rank: Int, ink: TextMeasurer, name: (Int) -> String) {
    if (s.phase == GoFishPhase.SETUP || s.hands.isEmpty()) return
    val line = when {
        s.phase == GoFishPhase.OVER -> "All 13 books are down"
        s.hands[viewer].isEmpty() -> "No cards: wait for your turn to fish"
        !yours -> if (name(s.turn) == "You") "Your turn" else "${name(s.turn)} is asking"
        rank == 0 -> "Tap a card to choose what to ask for"
        else -> "Ask someone for ${GoFish.rankName(rank)}: tap a button or a face"
    }
    parlourPill(line, Offset(p.size.width / 2, p.handY - p.ch * .32f - 16 * p.dp - if (yours && rank != 0) 56 * p.dp else 0f), ink)
    if (s.ocean.isNotEmpty()) parlourPill("Ocean ${s.ocean.size}", p.mid + Offset(0f, p.cw * .98f), ink, GoFishFoam, Color(0xFF06324A), cap = 11f)
}

/** The questions heard so far, newest first: what the computers remember too. */
private fun DrawScope.goFishHeard(p: ParlourFourPlan, s: GoFishState, ink: TextMeasurer, name: (Int) -> String) {
    val rows = s.log.takeLast(6).reversed(); if (rows.isEmpty()) return
    val w = minOf(p.size.width - 2 * p.edge, 330 * p.dp); val h = (rows.size * 24 + 18) * p.dp; val tl = Offset((p.size.width - w) / 2, p.mid.y - h / 2)
    drawRoundRect(Color.Black.copy(alpha = .25f), tl + Offset(0f, 3 * p.dp), Size(w, h), CornerRadius(16 * p.dp)); drawRoundRect(Look.Cream, tl, Size(w, h), CornerRadius(16 * p.dp))
    rows.forEachIndexed { i, a -> val words = "${name(a.by)} asked ${if (name(a.to) == "You") "you" else name(a.to)} for ${GoFish.rankName(a.rank)}: " + if (a.got > 0) "got ${a.got}" else if (a.lucky) "fished it!" else "go fish"
        clothWords(words, Offset(p.size.width / 2, tl.y + (21 + i * 24) * p.dp), 12f * p.dp, Look.Ink.copy(alpha = 1f - i * .1f), ink, androidx.compose.ui.text.font.FontWeight.SemiBold) }
}

@Composable
private fun GoFishSetup(mode: BoardMode, level: Int, players: Int, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(players.coerceIn(2, 4)) }
    when (mode) {
        BoardMode.LEVELS -> ParlourPanel("Go Fish", "Ask for cards, catch books of four. On level $level you play against ${if (players == 2) "one computer" else "${players - 1} computers"}.") { LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(players) } }
        BoardMode.ENDLESS -> ParlourPanel("Go Fish", "Game after game. How many at the table?") { LoungePeoplePicker(n, 2..4) { n = it }; LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) } }
        else -> ParlourPanel("Go Fish with friends", "Pass the phone round. Everyone hears every question!") { LoungePeoplePicker(n, 2..4) { n = it }; LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) } }
    }
}

@Composable
private fun GoFishPanel(s: GoFishState, friends: Boolean, name: (Int) -> String, again: () -> Unit) {
    val lead = GoFish.leader(s)
    ParlourPanel(if (!friends && GoFish.youWon(s)) "You win!" else "${name(lead)} ${if (name(lead) == "You") "win" else "wins"}", if (friends) "Most books wins." else "Won ${s.wonGames} of ${s.games} games.", width = 300.dp) {
        ParlourScores(listOf("", "Books"), (0 until s.players).sortedByDescending { s.books[it].size }.map { listOf(name(it), "${s.books[it].size}") }, mark = (0 until s.players).sortedByDescending { s.books[it].size }.indexOf(if (friends) lead else 0))
        LookButton("Play again", Modifier.fillMaxWidth(), height = 50.dp) { again() }
    }
}

private fun goFishWords(s: GoFishState, viewer: Int, name: (Int) -> String) = buildString {
    append("Go Fish. "); if (s.hands.isEmpty()) return@buildString
    for (p in 0 until s.players) append("${name(p)} has ${s.books[p].size} books. ")
    append("${s.ocean.size} cards in the ocean. Your cards: ${s.hands[viewer].joinToString { it.words }}. "); append(if (s.turn == viewer) "Your turn to ask." else "${name(s.turn)} is asking.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.goFishWater() { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5FD0EA), Color(0xFF0B5A8A))), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.goFishCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.NIGHT)

/** A round little fish. */
private fun DrawScope.goFishFish(c: Offset, s: Float, colour: Color, flip: Boolean = false) {
    val d = if (flip) -1f else 1f
    drawPath(Path().apply { moveTo(c.x - d * s * .8f, c.y); lineTo(c.x - d * s * 1.35f, c.y - s * .45f); lineTo(c.x - d * s * 1.35f, c.y + s * .45f); close() }, lerp(colour, Color.Black, .15f))
    drawOval(colour, c - Offset(s, s * .62f), Size(s * 2f, s * 1.24f)); drawCircle(Color.White, s * .2f, c + Offset(d * s * .45f, -s * .15f)); drawCircle(Color(0xFF1A2030), s * .1f, c + Offset(d * s * .5f, -s * .15f))
}

internal val GoFishGuide = listOf(
    GuidePage("Ask for a rank", "On your turn, choose a card and ask another player for that rank. They must hand over every one.", 3.4f) { t, ink ->
        goFishWater(); val a = goFishCards(size.width * .15f, ink); val k = parlourEase(t, .8f, 1.6f)
        drawCard(a, Cards.of("7H"), Offset(size.width * .15f, size.height * .5f), 1f, .2f, -6f)
        for ((i, c) in Cards.list("7S 7D").withIndex()) drawCard(a, c, Offset(size.width * (.65f - .4f * k) + i * a.w * .3f, size.height * (.2f + .3f * k)), 1f, parlourHump(k) * .4f, 0f)
        clothWords("Any 7s?", Offset(size.width * .4f, size.height * .14f), size.width * .055f, Color.White, ink)
    },
    GuidePage("Go fish!", "If they have none, they say go fish: take a card from the ocean. Catch the rank you asked for and you go again.", 3.4f) { t, ink ->
        goFishWater(); val a = goFishCards(size.width * .14f, ink)
        for (i in 0 until 7) drawCard(a, null, Offset(size.width * (.3f + (i % 4) * .1f), size.height * (.45f + (i / 4) * .12f)), 0f, 0f, (i * 37 % 40 - 20).toFloat(), scale = .8f)
        val k = parlourEase(t, .8f, 1.6f); drawCard(a, Cards.of("7C"), Offset(size.width * .4f, size.height * (.5f - .35f * k)), k, parlourHump(k) * .5f, 0f)
        goFishFish(Offset(size.width * .8f, size.height * .3f + sin(t * 3f) * 6f), size.width * .06f, GoFishCoral, true)
    },
    GuidePage("Make books", "Four of a kind is a book. It goes down in front of you at once.", 3.2f) { t, ink ->
        goFishWater(); val a = goFishCards(size.width * .15f, ink)
        Cards.list("QS QH QC QD").forEachIndexed { i, c -> val k = parlourEase(t, .3f + i * .2f, .7f + i * .2f); drawCard(a, c, Offset(size.width * (.15f + i * .17f * (1 - k) + .3f * k + i * .03f * k), size.height * .4f), 1f, parlourHump(k) * .3f, (i - 1.5f) * 4f * k) }
    },
    GuidePage("Listen well", "When all thirteen books are down, most books wins. Remember who asked for what: they still hold it!", 3.4f) { t, ink ->
        goFishWater(); for (i in 0 until 3) goFishFish(Offset(size.width * (.2f + i * .3f), size.height * (.4f + .1f * sin(t * 2f + i))), size.width * .07f, listOf(GoFishCoral, Color(0xFFFFD45E), Color(0xFF8FD0FF))[i], i % 2 == 1)
        clothWords("13 books", Offset(size.width * .5f, size.height * .78f), size.width * .06f, Color.White, ink)
    }
)

/** A fish leaping from a fan of cards in the water. */
internal fun DrawScope.goFishCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = goFishCards(u * .24f, ink); val c = Offset(center.x, center.y + u * .1f)
    drawWinGlow(c, u * .5f, .45f, GoFishFoam)
    listOf("7S", "7H", "7D").forEachIndexed { i, q -> withTransform({ rotate((i - 1) * 15f, Offset(c.x, c.y + a.h * .9f)) }) { drawCard(a, Cards.of(q), Offset(c.x - a.w / 2, c.y - a.h / 2), 1f, .1f + i * .1f, 0f) } }
    goFishFish(Offset(c.x + u * .2f, c.y - a.h * .62f), u * .1f, GoFishCoral, true)
    for (i in 0 until 3) drawCircle(Color.White.copy(alpha = .7f), u * (.015f + i * .006f), Offset(c.x - u * .02f - i * u * .05f, c.y - a.h * .7f - i * u * .06f), style = Stroke(u * .006f))
}
