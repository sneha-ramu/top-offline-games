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
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
internal fun OldMaidGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { OldMaidTable(game, state, store, mode) }
}

private val OldMaidPink = Color(0xFFFF8FB1)
private val OldMaidSun = Color(0xFFFFD45E)

/** The order the cards of [from]'s hand are laid out for someone drawing: mixed afresh every turn, so where a card lay tells nothing. */
private fun oldMaidOrder(s: OldMaidState, from: Int): List<Int> { val n = s.hands.getOrNull(from)?.size ?: 0; val r = Random(s.luck xor (s.step * 7919L + from)); return (0 until n).shuffled(r) }

@Composable
private fun OldMaidTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val endless = mode == BoardMode.ENDLESS; val friends = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<OldMaidState>(store, slot, session) { it.endless == endless && it.friends == friends && (mode != BoardMode.LEVELS || it.level == level) && (it.phase == OldMaidPhase.SETUP || it.hands.size == it.players) && !OldMaid.gameOver(it) }
    var now by remember(session) { mutableStateOf(saved ?: OldMaid.new(level, endless, Random.nextLong(), friends, if (mode == BoardMode.LEVELS) OldMaid.playersFor(level) else 3)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }; val pops = rememberLoungePops()
    var plan by remember(session) { mutableStateOf<ParlourFourPlan?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var shownDraw by remember(session) { mutableStateOf<Card?>(null) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var panel by remember(session) { mutableStateOf(false) }; var lift by remember(session) { mutableStateOf(-1) }
    var seen by remember(session) { mutableStateOf(if (friends) -1 else 0) }
    val faces = remember(level, mode) { val l = if (mode == BoardMode.LEVELS) level else 1; listOf(0, (l + 0) % 6, (l + 3) % 6, (l + 4) % 6) }
    fun human(p: Int) = OldMaid.human(now, p)
    fun nameOf(p: Int) = if (friends) loungePersonName(p) else if (p == 0) "You" else CasinoRivals[faces[p]].name
    val n = now.players
    val ready = !dealing && !gather && shownDraw == null
    val acting = now.phase == OldMaidPhase.PLAY
    val covered = friends && acting && ready && now.turn != seen
    val viewer = if (friends) (if (seen >= 0) seen else 0) else 0
    val open = !friends || seen == viewer && !covered
    val yours = acting && ready && !covered && human(now.turn) && now.turn == viewer
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1500); bubbles.remove(b) } }
    fun apply(next: OldMaidState) {
        val before = now; now = next; lift = -1
        if (next.draws > before.draws) {
            store.playCardSlide(); val p = before.turn
            if (next.lastPair) { store.playClip("pet_happy.wav", p, .5f); say(p, if (p == viewer && !friends) "A pair!" else "Pair!"); plan?.let { pl -> sparks.burst(oldMaidHeap(pl) + Offset(pl.cw * .3f, pl.ch * .3f), OldMaidPink, pl.cw * .5f, 12, .9f); pops.add("+1 pair", loungeAbove(pl, loungeSpot(p, viewer, n)), OldMaidPink) } }
            else if (next.lastCard?.rank == 12) store.playClip("pet_squeak.wav", p, .45f)
            if (p == viewer) shownDraw = next.lastCard
            for (q in next.safe - before.safe.toSet()) if (next.phase == OldMaidPhase.PLAY) { say(q, if (q == 0 && !friends) "I'm safe!" else "Safe!"); store.playClip("chime_bamboo_${next.safe.size + 3}.wav", 0, .6f) }
        }
    }
    fun pick(display: Int) {
        if (!yours) return; val from = OldMaid.source(now); val order = oldMaidOrder(now, from); val i = order.getOrNull(display) ?: return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(OldMaid.draw(now, i))
    }
    fun help() { if (!yours) return; now = now.copy(hints = now.hints + 1); store.playTap(); say(viewer, "Nobody can see these cards, so every one is as good a guess. Pick any!") }
    fun start(players: Int? = null) {
        if (gather || dealing) return; panel = false
        scope.launch {
            if (now.phase != OldMaidPhase.SETUP) { gather = true; store.playCardRiffle(); tablePause(450) }
            val next = OldMaid.deal(now, players ?: now.players); if (friends) seen = -1; now = next; dealing = true; gather = false
        }
    }
    fun restart() { if (gather || dealing) return; panel = false; finished = false; now = OldMaid.new(level, endless, Random.nextLong(), friends, now.players).copy(games = now.games, wonGames = now.wonGames); seen = if (friends) -1 else 0 }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(10) { tablePause(80); store.playCardSlide() }; tablePause(700); if (now.down.isNotEmpty()) store.playClip("bubble_pop_soft.wav", 0, .5f); tablePause(500); dealing = false }
    LaunchedEffect(session, shownDraw) { if (shownDraw == null) return@LaunchedEffect; tablePause(900); shownDraw = null }
    LaunchedEffect(session, now.step, dealing, gather, shownDraw, finished) {
        val s = now; if (dealing || gather || shownDraw != null || finished || s.phase != OldMaidPhase.PLAY || OldMaid.human(s, s.turn)) return@LaunchedEffect
        tablePause(500); val from = OldMaid.source(s); val choice = OldMaidBot.pick(OldMaidBot.view(s), CardRandom(s.luck * 7 + s.step))
        // A little wobble over the cards before taking one.
        if (from == viewer || !friends) { lift = choice; store.playTap(); tablePause(450) }
        if (now === s) apply(OldMaid.draw(s, choice))
    }
    LaunchedEffect(session, now.phase) {
        val s = now; if (s.phase != OldMaidPhase.OVER || finished || panel) return@LaunchedEffect
        tablePause(900); val win = !friends && s.loser != 0
        if (friends || win) { store.playEffect(FoleyEffect.SUGAR_WIN); plan?.let { p -> sparks.burst(p.mid, OldMaidPink, p.cw * .9f, 22, 1.2f) } } else store.playClip("pet_boop.wav", 0, .6f)
        cheer = when { friends -> "${nameOf(s.loser)} has the Old Maid!"; win -> "You're safe!"; else -> "You have the Old Maid" }; tablePause(1600); cheer = null
        when (mode) {
            BoardMode.LEVELS -> { finished = true; if (win) store.recordVaultWin(game, s.players - s.safe.indexOf(0), "Level $level won!", OldMaid.stars(s)) else store.recordVaultLoss(game, "You kept the Old Maid", "It is all luck of the draw. Shuffle up and try again!") }
            BoardMode.ENDLESS -> { store.updateVaultBestScore(game, s.wonGames); panel = true }
            else -> panel = true
        }
    }

    CardRoom(
        top = { m, wide ->
            val title = when (mode) { BoardMode.LEVELS -> "Level $level · ${n - 1} ${if (n == 2) "rival" else "rivals"}"; BoardMode.ENDLESS -> "Endless · safe ${now.wonGames} of ${now.games}"; else -> "Friends · $n players" }
            SlimGoal(m, title, if (now.phase == OldMaidPhase.SETUP) 0f else (now.down.size / 50f).coerceIn(0f, 1f), listOf("cards" to "${now.hands.getOrNull(viewer)?.size ?: 0}", "pairs" to "${now.down.size / 2}", "safe" to "${now.safe.size}"), wide)
        },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = yours) { help() } },
                { LoungeTableTool(it, store, game.id, mode, state.dailyModeActive, ready = !dealing && !gather, newGame = if (friends || endless) ({ restart() }) else null) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { ParlourFourPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.PETALS); val shown = remember(motion) { arrayOfNulls<Any>(9) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != shownDraw || shown[4] != viewer || shown[5] != open || shown[6] != lift || shown[7] != dealing || shown[8] != yours) {
                    val fresh = dealing && (shown[0] as? OldMaidState)?.let { it.phase != OldMaidPhase.PLAY || it.step != now.step } != false
                    if (fresh) { var z = 0; for (c in OldMaid.pack()) motion.put(c, here.mid - Offset(here.cw / 2f, here.ch / 2), false, 60 + z++) }
                    motion.settle(oldMaidPlaces(here, now, viewer, open, yours, gather, fresh, shownDraw, lift, dealing), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = shownDraw; shown[4] = viewer; shown[5] = open; shown[6] = lift; shown[7] = dealing; shown[8] = yours
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (!human(now.turn) && ready && acting) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val yoursLatest by rememberUpdatedState(yours)
            LoungeFelt(LoungeLook.NURSERY, Modifier.fillMaxSize(), shape = FeltShape.BOX, rim = 16.dp, markAt = Offset(.5f, here.mid.y / area.height), mark = { c, r, col -> oldMaidMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = oldMaidWords(now, viewer, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.H -> { help(); true }; Key.Enter, Key.Spacebar -> { if (yours) pick(Random.nextInt(now.hands[OldMaid.source(now)].size)); true }; else -> false } }.focusable()
                    // A fresh deal starts with yours=false. Rebind pick when control
                    // passes to a player, including after a shared-phone handoff.
                    .pointerInput(here, session, viewer, yours) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (!yoursLatest) return@awaitEachGesture
                            val from = OldMaid.source(s); val xs = oldMaidFan(here, s.hands[from].size); val top = oldMaidFanY(here)
                            val hit = xs.indices.reversed().firstOrNull { i -> Rect(Offset(xs[i], top), Size(here.cw.toFloat(), here.ch)).inflate(4.dp.toPx()).contains(down.position) } ?: return@awaitEachGesture
                            down.consume(); lift = hit; store.playCardSlide()
                            val up = waitForUpOrCancellation()
                            if (up != null) pick(hit) else lift = -1
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { oldMaidTableMarks(here, now, viewer, yours, ink, ::nameOf) }
                CardLayer(motion, art, Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 0 until n) {
                        if (p == viewer) continue
                        val spot = loungeSpot(p, viewer, n); val out = p in now.safe; val k = now.hands.getOrNull(p)?.size ?: 0
                        val line = when { now.phase == OldMaidPhase.SETUP -> if (friends) "Friend" else "Ready to play"; now.loser == p -> "Old Maid!"; out -> "Safe"; else -> "$k card${if (k == 1) "" else "s"}" }
                        parlourSeat(faces[p].let { if (friends) (p + 1) % 6 else it }, here.seats[spot], here.r, nameOf(p), line, ink, mood = if (now.loser == p) -.4f else if (out) .9f else .25f,
                            think = if (now.turn == p && !human(p)) think?.value ?: 0f else 0f, active = if (now.turn == p && ready && acting) 1f else 0f, accent = OldMaidPink)
                    }
                    for ((who, text) in bubbles) { val spot = loungeSpot(who, viewer, n); val at = if (spot == 0) Offset(here.size.width / 2, here.handY - here.ch * .45f) else here.seats[spot]; loungeBubble(text, at + Offset(0f, if (spot == 0) 0f else -here.r * 1.55f), if (spot == 0) at + Offset(0f, here.ch * .4f) else at, 1f, ink) }
                }
            }
            Canvas(Modifier.fillMaxSize()) { loungePops(pops, ink) }; SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == OldMaidPhase.SETUP && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { OldMaidSetup(mode, level, now.players) { start(it) } }
            AnimatedVisibility(panel && now.phase == OldMaidPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { OldMaidPanel(now, friends, ::nameOf) { start() } }
            if (covered) LoungePass(nameOf(now.turn), "Your turn to draw a card from ${nameOf(OldMaid.source(now))}. Keep your cards hidden from the others.") { store.playCardSlide(); seen = now.turn }
        }
    }
}

private fun oldMaidFan(p: ParlourFourPlan, n: Int): List<Float> = parlourFan(n, p.cw.toFloat(), p.edge + p.cw * .2f, p.size.width - p.edge - p.cw * .2f, .9f)
private fun oldMaidFanY(p: ParlourFourPlan) = p.mid.y - p.ch * .35f
/** Where the pairs go down: left of the table above your hand, or beside your hand on a wide table so the left seat stays clear. */
private fun oldMaidHeap(p: ParlourFourPlan) = if (p.wide) Offset(p.edge + p.cw * .4f, p.handY - p.ch * .05f) else Offset(p.edge + p.cw * .15f, p.handY - p.ch * 1.85f)

private fun oldMaidPlaces(p: ParlourFourPlan, s: OldMaidState, viewer: Int, open: Boolean, drawing: Boolean, gather: Boolean, fresh: Boolean, shownDraw: Card?, lift: Int, dealing: Boolean): List<Placed> = buildList {
    val pack = OldMaid.pack()
    if (gather || s.phase == OldMaidPhase.SETUP || s.hands.isEmpty()) { pack.forEachIndexed { i, c -> add(Placed(c, p.mid - Offset(p.cw / 2f, p.ch / 2) + packStep(i, p.cw, 6), false, i, (i % 13) * .012f)) }; return@buildList }
    val n = s.players
    val dealtAt = HashMap<Card, Float>(); if (fresh) { var k = 0; for (i in 0 until 26) for (q in 0 until n) s.hands[q].getOrNull(i)?.let { dealtAt[it] = (k++) * .03f } }
    // Pairs go down in a happy heap, face up.
    val heap = oldMaidHeap(p)
    s.down.forEachIndexed { i, c -> add(Placed(c, heap + Offset(((c.id * 37) % 11 - 5) * p.dp * 1.6f + (i / 2 % 6) * p.cw * .09f, ((c.id * 53) % 11 - 5) * p.dp * 1.2f), true, 10 + i, if (fresh) 1.3f + i * .02f else 0f, tilt = ((c.id * 31) % 50 - 25).toFloat(), size = .55f)) }
    // Your hand.
    val h = s.hands[viewer]; val xs = p.hand(h.size)
    h.forEachIndexed { i, c -> add(Placed(c, if (c == shownDraw) Offset(p.size.width / 2 - p.cw / 2f, p.handY - p.ch * .95f) else Offset(xs[i], p.handY), open, if (c == shownDraw) 600 else 400 + i, dealtAt[c] ?: 0f)) }
    if (shownDraw != null && shownDraw in s.down) { val mate = s.down.last { it != shownDraw && it.rank == shownDraw.rank }
        removeAll { it.card == shownDraw || it.card == mate }
        add(Placed(shownDraw, Offset(p.size.width / 2 - p.cw * .9f, p.handY - p.ch * .95f), true, 600)); add(Placed(mate, Offset(p.size.width / 2 - p.cw * .1f, p.handY - p.ch * .95f), true, 601)) }
    // Everyone else: small backs by their seat, except the hand you draw from, spread big across the table.
    val from = if (s.phase == OldMaidPhase.PLAY) OldMaid.source(s) else -1
    for (q in 0 until n) { if (q == viewer) continue; val spot = loungeSpot(q, viewer, n); val hs = s.hands[q]
        if (drawing && q == from && !dealing) { val order = oldMaidOrder(s, q); val fx = oldMaidFan(p, hs.size); val y = oldMaidFanY(p)
            order.forEachIndexed { d, i -> add(Placed(hs[i], Offset(fx[d], y - if (d == lift) p.ch * .14f else 0f), false, 200 + d, 0f, tilt = (d - (hs.size - 1) / 2f) * 1.6f)) }
            continue }
        val tilt0 = when (spot) { 1 -> 90f; 3 -> -90f; else -> 180f }; val sorted = hs.sortedBy { it.id }
        parlourBacks(hs.size, p.backsAt(spot, hs.size), p.cw * p.small, p.backSpread(spot, hs.size)).forEachIndexed { i, (c, tilt) -> val card = sorted[i]
            val lifted = !drawing && q == from && s.turn != viewer && i == lift
            add(Placed(card, c + Offset(p.cw * p.small / 2, p.ch * p.small / 2) - Offset(p.cw / 2f, p.ch / 2) + if (lifted) Offset(0f, p.ch * .12f) else Offset.Zero, s.phase == OldMaidPhase.OVER && q == s.loser, 100 + spot * 30 + i, dealtAt[card] ?: 0f, tilt = tilt0 + tilt, size = if (s.phase == OldMaidPhase.OVER && q == s.loser) .8f else p.small)) } }
}

private fun DrawScope.oldMaidTableMarks(p: ParlourFourPlan, s: OldMaidState, viewer: Int, yours: Boolean, ink: TextMeasurer, name: (Int) -> String) {
    if (s.phase == OldMaidPhase.SETUP || s.hands.isEmpty()) return
    val line = when {
        s.phase == OldMaidPhase.OVER -> if (s.loser == viewer) (if (name(viewer) == "You") "You kept the Old Maid" else "${name(viewer)} kept the Old Maid") else "${name(s.loser)} kept the Old Maid"
        s.hands[viewer].isEmpty() -> "You are safe! Watch the others"
        yours -> "Tap one of ${name(OldMaid.source(s))}'s cards to take it"
        OldMaid.source(s) == viewer -> "${name(s.turn)} takes one of your cards"
        else -> "${name(s.turn)} ${if (name(s.turn) == "You") "draw" else "draws"} from ${name(OldMaid.source(s))}"
    }
    parlourPill(line, Offset(p.size.width / 2, p.handY - p.ch * .32f - 16 * p.dp), ink)
    if (s.down.isNotEmpty()) parlourPill("${s.down.size / 2} pairs", oldMaidHeap(p) + if (p.wide) Offset(p.cw * .62f, -p.ch * .3f) else Offset(p.cw * .62f, p.ch * .98f), ink, OldMaidPink, Color(0xFF4A1C2C), cap = 11f)
}

/** A little bonnet with a bow, painted on the mat. */
private fun DrawScope.oldMaidMark(c: Offset, r: Float, col: Color) {
    val brim = Path().apply { moveTo(c.x - r * .8f, c.y + r * .2f); cubicTo(c.x - r * .8f, c.y - r * .9f, c.x + r * .8f, c.y - r * .9f, c.x + r * .8f, c.y + r * .2f); quadraticBezierTo(c.x, c.y - r * .1f, c.x - r * .8f, c.y + r * .2f); close() }
    drawPath(brim, col.copy(alpha = col.alpha * .5f)); drawPath(brim, col, style = Stroke(r * .03f))
    for (s in listOf(-1f, 1f)) drawOval(col, Offset(c.x + s * r * .32f - r * .18f, c.y + r * .25f), Size(r * .36f, r * .22f), style = Stroke(r * .03f))
    drawCircle(col, r * .07f, Offset(c.x, c.y + r * .36f))
    for (i in 0 until 5) drawCircle(col, r * .05f, Offset(c.x - r * .5f + i * r * .25f, c.y - r * .5f + if (i % 2 == 0) 0f else -r * .08f))
}

@Composable
private fun OldMaidSetup(mode: BoardMode, level: Int, players: Int, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(players.coerceIn(2, 4)) }
    when (mode) {
        BoardMode.LEVELS -> ParlourPanel("Old Maid", "Match pairs, and don't be left with the lonely queen! On level $level you play against ${if (players == 2) "one computer" else "${players - 1} computers"}.") { LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(players) } }
        BoardMode.ENDLESS -> ParlourPanel("Old Maid", "Game after game. How many at the table?") { LoungePeoplePicker(n, 2..4) { n = it }; LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) } }
        else -> ParlourPanel("Old Maid with friends", "Pass the phone round: everyone draws from the next player.") { LoungePeoplePicker(n, 2..4) { n = it }; LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) } }
    }
}

@Composable
private fun OldMaidPanel(s: OldMaidState, friends: Boolean, name: (Int) -> String, again: () -> Unit) {
    val title = if (friends) "${name(s.loser)} has the Old Maid" else if (s.loser == 0) "You have the Old Maid" else "You're safe!"
    ParlourPanel(title, if (!friends) "Safe in ${s.wonGames} of ${s.games} games." else "Everyone else got away!", width = 300.dp) {
        ParlourScores(listOf("", "Finished"), (s.safe + s.loser).filter { it >= 0 }.mapIndexed { i, p -> listOf(name(p), if (p == s.loser) "Old Maid" else listOf("First", "Second", "Third")[i]) }, mark = if (friends) -1 else (s.safe + s.loser).indexOf(0))
        LookButton("Play again", Modifier.fillMaxWidth(), height = 50.dp) { again() }
    }
}

private fun oldMaidWords(s: OldMaidState, viewer: Int, name: (Int) -> String) = buildString {
    append("Old Maid. "); if (s.hands.isEmpty()) return@buildString
    for (p in 0 until s.players) if (p != viewer) append("${name(p)} has ${s.hands[p].size} cards. ")
    append("Your cards: ${s.hands[viewer].joinToString { it.words }}. "); append(if (s.turn == viewer) "Your turn to draw from ${name(OldMaid.source(s))}." else "${name(s.turn)} to draw.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.oldMaidMat() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFBDF0D8), Color(0xFF5DB596)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)); drawRoundRect(Color(0xFFFFB8C8), size = size, cornerRadius = CornerRadius(size.height * .08f), style = Stroke(size.minDimension * .03f)) }
private fun DrawScope.oldMaidCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.PETALS)

internal val OldMaidGuide = listOf(
    GuidePage("Find the pairs", "Two cards of the same number make a pair. Pairs go down on the table.", 3.2f) { t, ink ->
        oldMaidMat(); val a = oldMaidCards(size.width * .17f, ink); val k = parlourEase(t, .6f, 1.4f)
        drawCard(a, Cards.of("7H"), Offset(size.width * .2f + k * size.width * .12f, size.height * .4f - parlourHump(k) * size.height * .15f), 1f, parlourHump(k) * .4f, -k * 8f)
        drawCard(a, Cards.of("7S"), Offset(size.width * .58f - k * size.width * .1f, size.height * .4f - parlourHump(k) * size.height * .15f), 1f, parlourHump(k) * .4f, k * 8f)
        if (k > .95f) clothWords("Pair!", Offset(size.width * .5f, size.height * .22f), size.width * .07f, Color(0xFFE0507A), ink)
    },
    GuidePage("Take a card", "On your turn, take a hidden card from the next player. If it makes a pair, put the pair down.", 3.6f) { t, ink ->
        oldMaidMat(); val a = oldMaidCards(size.width * .15f, ink)
        for (i in 0 until 5) { val pick = i == 2; val k = if (pick) parlourEase(t, .8f, 1.6f) else 0f; drawCard(a, if (pick && k > .5f) Cards.of("4D") else null, Offset(size.width * .14f + i * a.w * .8f, size.height * .2f + k * size.height * .42f - (if (pick && t > .4f) a.h * .1f else 0f)), if (pick && k > .5f) 1f else 0f, parlourHump(k) * .4f, (i - 2) * 4f * (1 - k)) }
    },
    GuidePage("The Old Maid", "One queen can never be paired. Whoever holds her at the very end is the Old Maid.", 3.4f) { t, ink ->
        oldMaidMat(); val a = oldMaidCards(size.width * .22f, ink); val k = parlourEase(t, .3f, 1f); val c = Offset(size.width * .5f - a.w / 2f, size.height * .3f)
        drawCard(a, Cards.of("QS"), c, k, .3f, 0f); if (k > .9f) oldMaidBonnet(Offset(size.width * .5f, size.height * .27f), size.width * .1f)
    },
    GuidePage("Be safe", "Run out of cards and you are safe. Luck decides: every card you take is an equal guess.", 3.2f) { t, ink ->
        oldMaidMat(); val k = parlourEase(t, .3f, 1.2f); clothWords("Safe!", Offset(size.width * .5f, size.height * .45f), size.width * (.06f + .04f * k), Color(0xFFE0507A), ink)
        for (i in 0 until 8) { val ang = i * 0.785f; drawCircle(OldMaidSun.copy(alpha = k), size.width * .015f, Offset(size.width * .5f + kotlin.math.cos(ang) * size.width * .25f * k, size.height * .45f + kotlin.math.sin(ang) * size.width * .2f * k)) }
    }
)

/** A frilly pink bonnet. */
private fun DrawScope.oldMaidBonnet(c: Offset, s: Float) {
    val hat = Path().apply { moveTo(c.x - s, c.y + s * .3f); cubicTo(c.x - s, c.y - s * 1.1f, c.x + s, c.y - s * 1.1f, c.x + s, c.y + s * .3f); quadraticBezierTo(c.x, c.y - s * .05f, c.x - s, c.y + s * .3f); close() }
    drawPath(hat, Color.Black.copy(alpha = .2f), style = Stroke(s * .2f)); drawPath(hat, OldMaidPink)
    for (i in 0 until 7) drawCircle(Color.White, s * .12f, Offset(c.x - s * .9f + i * s * .3f, c.y + s * .22f - if (i in 1..5) s * .05f else 0f))
    for (d in listOf(-1f, 1f)) drawOval(Color(0xFFE0507A), Offset(c.x + d * s * .35f - s * .2f, c.y + s * .32f), Size(s * .4f, s * .24f))
    drawCircle(Color(0xFFE0507A), s * .1f, Offset(c.x, c.y + s * .44f))
}

/** Three queens in a fan, the middle one wearing a bonnet. */
internal fun DrawScope.oldMaidCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = oldMaidCards(u * .27f, ink); val c = Offset(center.x, center.y + u * .08f)
    drawWinGlow(c, u * .5f, .45f, OldMaidPink)
    listOf("QH", "QS", "QD").forEachIndexed { i, q -> withTransform({ rotate((i - 1) * 16f, Offset(c.x, c.y + a.h * .9f)) }) { drawCard(a, Cards.of(q), Offset(c.x - a.w / 2, c.y - a.h / 2), 1f, .1f + i * .1f, 0f) } }
    oldMaidBonnet(Offset(c.x, c.y - a.h * .52f), u * .12f)
}
