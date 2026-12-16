package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.rounded.Gavel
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
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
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
internal fun GinRummyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { GinTable(game, state, store, mode) }
}

/** The game as player [v] sees it: their hand at the bottom as seat 0. For Player 2 everything for the two seats is swapped. */
private fun ginSeat(s: GinState, v: Int): GinState {
    if (v != 1) return s
    fun <T> sw(l: List<T>) = listOf(l[1], l[0])
    val k = s.show?.let { it.copy(knocker = if (it.knocker < 0) it.knocker else 1 - it.knocker, melds = sw(it.melds), dead = sw(it.dead), count = sw(it.count), winner = if (it.winner < 0) it.winner else 1 - it.winner) }
    return s.copy(hands = sw(s.hands), turn = 1 - s.turn, dealer = 1 - s.dealer, points = sw(s.points), took = sw(s.took), threw = sw(s.threw), wonHands = sw(s.wonHands), show = k)
}

private val GinGold = Color(0xFFFFD86A)
private val GinRunBand = Color(0xFFFFE6A0)
private val GinSetBand = Color(0xFFC6F0D0)

/** Your hand as it is shown: the melds first, each a group, then the loose cards. */
internal class GinArrangement(val cards: List<Card>, val groups: List<Pair<Int, Int>>, val kinds: List<Int>, val dead: Int)
internal fun ginArrange(hand: List<Card>): GinArrangement {
    if (hand.isEmpty()) return GinArrangement(emptyList(), emptyList(), emptyList(), 0)
    val b = Gin.best(hand); val cards = ArrayList<Card>(); val groups = ArrayList<Pair<Int, Int>>(); val kinds = ArrayList<Int>()
    for (m in b.melds) { groups += cards.size to m.size; kinds += if (Gin.isRun(m)) 0 else 1; cards += m }
    if (b.dead.isNotEmpty()) { groups += cards.size to b.dead.size; kinds += 2; cards += b.dead }
    return GinArrangement(cards, groups, kinds, b.count)
}
private fun ginShown(melds: List<List<Card>>, dead: List<Card>): GinArrangement {
    val cards = ArrayList<Card>(); val groups = ArrayList<Pair<Int, Int>>(); val kinds = ArrayList<Int>()
    for (m in melds) { groups += cards.size to m.size; kinds += if (Gin.isRun(m)) 0 else 1; cards += m }
    if (dead.isNotEmpty()) { groups += cards.size to dead.size; kinds += 2; cards += dead }
    return GinArrangement(cards, groups, kinds, Gin.count(dead))
}

private class GinPlan(val size: Size, d: Density, val wide: Boolean) {
    val dp = d.density; val edge = (11 + 8) * dp; val cw: Int; val ch: Float; val r: Float; val head: Offset; val backs: Offset; val stock: Offset; val pile: Offset; val handY: Float; val small = .60f; val shown = .74f
    init {
        val w = size.width; val h = size.height
        cw = minOf((w - 2 * edge) / (if (wide) 7.6f else 6.75f), h * (if (wide) .22f else .15f) / CARD_RATIO, 112 * dp).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
        r = minOf(if (wide) h * .07f else w * .075f, 32 * dp)
        head = Offset(edge + r * 1.3f + 4 * dp, edge + r * 1.2f)
        backs = Offset(w * .58f, edge + ch * small * .62f)
        val midY = if (wide) h * .40f else h * .41f
        handY = h - edge - ch - 20 * dp
        val midX = if (handY - ch * .2f - 17 * dp - (midY + ch / 2) < 60 * dp) w * .3f else w / 2
        stock = Offset(midX - cw * 1.16f, midY - ch / 2); pile = Offset(midX + cw * .16f, midY - ch / 2)
    }
    val stockRect get() = Rect(stock, Size(cw.toFloat(), ch)).inflate(8 * dp)
    val pileRect get() = Rect(pile, Size(cw.toFloat(), ch)).inflate(10 * dp)
    /** Left edges of your cards. */
    fun mine(a: GinArrangement) = parlourFan(a.cards.size, cw.toFloat(), edge, size.width - edge, .64f, a.groups.map { it.first }.toSet(), .30f)
    /** Centres of the computer's cards when shown at the end. */
    fun theirs(a: GinArrangement): List<Offset> { val w = cw * shown; val xs = parlourFan(a.cards.size, w, head.x + r * 1.5f, size.width - edge, .62f, a.groups.map { it.first }.toSet(), .30f); return xs.map { Offset(it + w / 2, edge + ch * shown / 2 + 6 * dp) } }
    fun corner(c: Offset) = Offset(c.x - cw / 2f, c.y - ch / 2)
}

private class GinBubble(val text: String, val id: Int)

@Composable
private fun GinTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<GinState>(store, slot, session) { (if (two) it.two && !Gin.gameOver(it) else !it.two && it.endless == endless && (endless || it.level == level) && (endless || !Gin.gameOver(it))) && it.hands.size == 2 && it.hands[0].isNotEmpty() }
    var now by remember(session) { mutableStateOf(saved ?: if (two) Gin.new(1, false, Random.nextLong()).copy(two = true) else Gin.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    // For two: who is holding the phone now. Until they say who they are, a cover hides every card.
    var viewer by remember(session) { mutableStateOf(if (two) -1 else 0) }
    var nudge by remember(session) { mutableStateOf<String?>(null) }; val words = remember(session) { Duel2pSay() }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<GinPlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; var dealing by remember(session) { mutableStateOf(saved == null) }; var gather by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Pair<Card?, Boolean>?>(null) }; var panel by remember(session) { mutableStateOf(saved?.phase == GinPhase.OVER) }; var bubble by remember(session) { mutableStateOf<GinBubble?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val seat = viewer.coerceAtLeast(0); val view = if (two) ginSeat(now, seat) else now
    val face = if (two) (if (seat == 0) 1 else 0) else if (endless) 3 else (level - 1) % CasinoRivals.size; val name = if (two) duel2pName(1 - seat) else CasinoRivals[face].name; val skill = if (endless) .8f else GinBot.skill(level)
    val over = now.phase == GinPhase.OVER; val covered = two && !over && now.turn != viewer
    val yours = (if (two) now.turn == viewer else now.turn == 0) && !over && !dealing && !gather
    val mine = remember(view.hands[0]) { ginArrange(view.hands[0]) }
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(text: String) { val b = GinBubble(text, Random.nextInt()); bubble = b; scope.launch { tablePause(1500); if (bubble?.id == b.id) bubble = null } }
    fun apply(next: GinState) {
        val before = now; hint = null; sel = null
        nudge = null
        if (next.phase == GinPhase.DISCARD && before.phase == GinPhase.DRAW) { store.playCardSlide(); if (!two && next.turn == 1 && next.fromPile) say(listOf("I'll take that", "Thank you", "Just what I need")[next.step % 3]) }
        if (next.phase == GinPhase.OVER && next.show?.kind != 3) { val k = next.show!!; if (k.knocker == 1 && !two) say(if (k.kind == 1) "Gin!" else "Knock!") ; store.playEffect(FoleyEffect.WOOD_THUD) }
        now = next
    }
    fun draw(fromPile: Boolean) { if (!yours || now.phase != GinPhase.DRAW) return; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(Gin.draw(now, fromPile)) }
    fun throwAway(c: Card) { if (!yours) return; if (!Gin.mayDiscard(now, c)) { motion.shake(listOf(c)); store.playTap(); return }; apply(Gin.discard(now, c)) }
    /** Knocks with the card the player chose to throw away; the game never picks it for them. */
    fun knock() { if (!yours || now.phase != GinPhase.DISCARD) return; val c = sel
        if (c == null) { nudge = "Choose the card to throw away, then knock"; store.playTap(); return }
        if (!Gin.mayKnock(now, c)) { motion.shake(listOf(c)); store.playTap(); nudge = if (!Gin.mayDiscard(now, c)) "That card was just taken from the pile" else "Over ${Gin.KNOCK} deadwood without that card: no knock yet"; return }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); apply(Gin.knock(now, c)) }
    fun tapCard(c: Card) { if (!yours || now.phase != GinPhase.DISCARD) { if (yours) { motion.shake(listOf(c)); store.playTap() }; return }; if (sel == c) throwAway(c) else { sel = c; store.playCardSlide() } }
    fun help() {
        if (!yours) return; val s = now; val v = GinBot.view(s, s.turn); now = now.copy(hints = now.hints + 1); store.playTap()
        val h: Pair<Card?, Boolean> = if (s.phase == GinPhase.DRAW) null to GinBot.takePile(v, 1f, CardRandom(s.step.toLong())) else { val k = Gin.knockCard(s); if (k != null && GinBot.knocks(v, Gin.deadwood(s.hands[s.turn] - k), 1f)) k to true else GinBot.discard(v, 1f, CardRandom(s.step.toLong())) to false }
        hint = h; if (h.first != null) sel = h.first; scope.launch { tablePause(3200); if (hint === h) hint = null }
    }
    fun nextHand() {
        if (!over || gather) return; panel = false
        scope.launch { gather = true; store.playCardRiffle(); tablePause(520); now = Gin.deal(now); dealing = true; gather = false }
    }

    // Dealing: ten each, one at a time.
    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(10) { tablePause(90); store.playCardSlide() }; tablePause(600); dealing = false }
    // The computer plays at a calm pace.
    LaunchedEffect(session, now.step, dealing, gather, finished) {
        val s = now; if (two || dealing || gather || finished || s.phase == GinPhase.OVER || s.turn != 1) return@LaunchedEffect
        tablePause(if (s.phase == GinPhase.DRAW) 760 else 820)
        val next = withContext(Dispatchers.Default) { GinBot.act(s, skill, CardRandom(s.luck * 31 + s.step)) }
        if (now === s) apply(next)
    }
    // The end of a hand: cards are shown, the score flies, then the card with the numbers.
    LaunchedEffect(session, now.round, over) {
        if (!over || finished || panel) return@LaunchedEffect
        val s = now; val k = (if (two) ginSeat(s, viewer.coerceAtLeast(0)) else s).show ?: return@LaunchedEffect; tablePause(900); val p = plan
        if (k.winner == 0) { store.playClip("marimba_win_note.wav", 5, .4f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); p?.let { sparks.burst(Offset(it.size.width / 2, it.handY), GinGold, it.cw * .7f, 16, 1.2f); words.say("+${k.gained}", Offset(it.size.width / 2, it.handY - it.ch * .3f), GinGold, true) } }
        else if (k.winner == 1) { store.playEffect(FoleyEffect.CARD_SNAP); p?.let { words.say("+${k.gained}", it.head + Offset(it.r * 2.5f, 0f), Color.White) } }
        if (two && Gin.gameOver(s)) { tablePause(900); val w = if (s.points[0] >= s.points[1]) 0 else 1; cheer = "${duel2pName(w)} wins the game"; store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1500); cheer = null; panel = true }
        else if (Gin.gameOver(s)) {
            tablePause(900); val win = Gin.youWon(s)
            if (endless) { store.updateVaultBestScore(game, s.won); cheer = if (win) "Game won!" else "$name wins the game"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1500); cheer = null; panel = true }
            else { cheer = if (win) "You win the game!" else "$name wins the game"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1500); cheer = null; finished = true
                if (win) store.recordVaultWin(game, s.points[0], "Level $level won!", Gin.stars(s)) else store.recordVaultLoss(game, "$name wins this game", "You scored ${s.points[0]}. The next game may be yours.") }
        } else { tablePause(700); panel = true }
    }

    CardRoom(
        top = { m, wide -> if (two) SlimGoal(m, "Two players · first to ${Gin.GOAL}", null, listOf(duel2pName(0) to "${now.points[0]}", duel2pName(1) to "${now.points[1]}"), wide)
            else SlimGoal(m, if (endless) "Endless · games won ${now.won}" else "Level $level · first to ${Gin.GOAL}", if (endless) null else (now.points[0] / Gin.GOAL.toFloat()).coerceIn(0f, 1f), listOf("you" to "${now.points[0]}", name to "${now.points[1]}"), wide) },
        tools = { m, wide ->
            // Knock always reads "Knock": it lights up only when the player asked for a hint that says to knock.
            val knockTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Gavel, "Knock", active = hint?.second == true, ready = yours && now.phase == GinPhase.DISCARD) { knock() } }
            val hintTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = yours) { help() } }
            val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode, ready = !dealing && !gather) }
            if (two) ToolGrid(m, wide, knockTile, hintTile, people)
            else ToolGrid(m, wide, knockTile, hintTile, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && !gather) }, people)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { GinPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.GARNET); val shown = remember(motion) { arrayOfNulls<Any>(6) }; val focus = remember { FocusRequester() }
            val theirShow = remember(view.show) { view.show?.let { ginShown(it.melds[1], it.dead[1]) } }; val myShow = remember(view.show) { view.show?.let { ginShown(it.melds[0], it.dead[0]) } }
            val handNow = myShow ?: mine
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != sel || shown[4] != dealing || shown[5] != seat) {
                    val fresh = dealing && (shown[0] as? GinState)?.round != now.round
                    val places = ginPlaces(here, view, handNow, theirShow, sel, gather, fresh)
                    if (fresh) { var z = 0; for (c in now.hands.flatten()) motion.put(c, here.stock, false, 60 + z++) }
                    // A new player at the phone: the cards go straight to their places, so no card turns over in sight.
                    motion.settle(places, here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here || shown[5] != seat))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = sel; shown[4] = dealing; shown[5] = seat
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (!two && now.turn == 1 && !over && !dealing) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint != null || yours && now.phase == GinPhase.DRAW) rememberInfiniteTransition().animateFloat(.30f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val bubbleK by animateFloatAsState(if (bubble != null) 1f else 0f, spring(.5f, 420f)); val lastBubble = remember { mutableStateOf("") }; bubble?.let { lastBubble.value = it.text }
            val busy by rememberUpdatedState(!yours); val handLatest by rememberUpdatedState(handNow); val tapLatest by rememberUpdatedState<(Card) -> Unit>({ tapCard(it) }); val drawLatest by rememberUpdatedState<(Boolean) -> Unit>({ draw(it) }); val throwLatest by rememberUpdatedState<(Card) -> Unit>({ throwAway(it) })
            val phaseLatest by rememberUpdatedState(now.phase)
            ParlourFelt(ParlourCloth.MOSS, Modifier.fillMaxSize(), mark = { c, r, col -> ginLeaves(c, r, col) }, markAt = Offset(.5f, .42f))
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = if (covered) "The cards are hidden. Pass the phone to ${duel2pName(now.turn)}." else ginWords(view, mine, name) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.S -> { draw(false); true }; Key.P -> { draw(true); true }; Key.K -> { knock(); true }; Key.H -> { help(); true }
                        Key.DirectionLeft, Key.DirectionRight -> { val cs = handNow.cards; if (yours && now.phase == GinPhase.DISCARD && cs.isNotEmpty()) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                        Key.Enter, Key.Spacebar -> { sel?.let { throwAway(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (busy) return@awaitEachGesture
                            val a = handLatest; val xs = here.mine(a); val hit = xs.indices.reversed().firstOrNull { i -> val lift = if (a.cards[i] == sel) here.ch * .2f else 0f; Rect(Offset(xs[i], here.handY - lift), Size(here.cw.toFloat(), here.ch)).inflate(4.dp.toPx()).contains(down.position) }
                            if (hit == null) { down.consume(); if (phaseLatest == GinPhase.DRAW) { if (here.stockRect.contains(down.position)) drawLatest(false) else if (here.pileRect.contains(down.position)) drawLatest(true) } else if (sel != null && here.pileRect.contains(down.position)) throwLatest(sel!!); return@awaitEachGesture }
                            down.consume(); val card = a.cards[hit]; val home = Offset(xs[hit], here.handY); var moved = false; var lost = false; var at = down.position
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }; ch.consume(); at = ch.position
                                if (!moved && (at - down.position).getDistance() > 9.dp.toPx() && phaseLatest == GinPhase.DISCARD) { moved = true; motion.grab(listOf(card)) }
                                if (moved) motion.follow(listOf(card), home + (at - down.position), Offset.Zero)
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            if (moved) { motion.release(listOf(card)); if (!lost && here.pileRect.inflate(here.cw * .3f).contains(at)) throwLatest(card) else if (!lost) { sel = card } }
                            else if (!lost) tapLatest(card)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    ginSlots(here, art)
                    if (pulse != null && yours && now.phase == GinPhase.DRAW && (hint == null || hint!!.first == null)) { val take = hint?.second; if (take != false) drawCardGlow(art, here.pile, pulse.value * (if (take == true) 1f else .55f)); if (take != true) drawCardGlow(art, here.stock + packStep(now.stock.size, here.cw, 4), pulse.value * (if (take == false) 1f else .55f)) }
                    ginBands(here, handNow, sel, ink)
                    if (theirShow == null) parlourSeat(face, here.head, here.r, name, if (now.round == 0) null else "${view.points[1]} points", ink, mood = if (two) 0f else ginMood(now), think = think?.value ?: 0f, active = if (view.turn == 1 && !over) 1f else 0f, dealer = view.dealer == 1)
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (hint?.first == c) drawCardGlow(art, at, pulse?.value ?: .8f) else if (c == view.drawn && view.turn == 0 && view.phase == GinPhase.DISCARD) drawCardGlow(art, at, .55f, Color.White) }
                Canvas(Modifier.fillMaxSize()) {
                    if (theirShow != null) ginBandsTheirs(here, theirShow, ink)
                    if (bubbleK > .01f) parlourBubble(lastBubble.value, here.head + Offset(here.r * 2.6f, here.r * .1f), here.head + Offset(here.r * .8f, 0f), bubbleK, ink)
                    ginStatus(here, view, mine, yours, sel, name, ink, if (two) duel2pName(seat) else null, nudge)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(panel && over, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { GinPanel(now, name, endless, if (two) duel2pName(0) to duel2pName(1) else null) { nextHand() } }
            if (two) { val who = now.turn
                Duel2pCover(covered, who, if (viewer < 0) "${duel2pName(who)} starts" else "Pass to ${duel2pName(who)}",
                    if (viewer < 0) "Hand ${now.round}. Only ${duel2pName(who)} should look at the cards now." else "${duel2pName(1 - who)} has played. ${duel2pName(who)}, take the phone; your hand stays hidden until you are ready.",
                    "Show my cards") { viewer = who; sel = null; hint = null; nudge = null; store.playTap() } }
        }
    }
}

private fun ginMood(s: GinState): Float { val k = s.show ?: return if (s.took[1].size > s.took[0].size) .3f else 0f; return if (k.winner == 1) 1f else if (k.winner == 0) -.6f else 0f }

private fun ginPlaces(p: GinPlan, s: GinState, mine: GinArrangement, theirs: GinArrangement?, sel: Card?, gather: Boolean, fresh: Boolean): List<Placed> = buildList {
    val all = Cards.deck()
    if (gather) { all.forEachIndexed { i, c -> add(Placed(c, p.stock + packStep(i, p.cw, 4), false, i, (i % 9) * .015f)) }; return@buildList }
    val onTable = HashSet<Int>(); val dealtAt = HashMap<Card, Float>()
    if (fresh) { for (i in 0 until Gin.HAND) for (k in 0..1) { val who = if (k == 0) s.turn else 1 - s.turn; s.hands[who].getOrNull(i)?.let { dealtAt[it] = (i * 2 + k) * .055f } } }
    // The computer's cards: a small closed fan, or open in melds at the end.
    if (theirs != null) { val cs = p.theirs(theirs); theirs.cards.forEachIndexed { i, c -> onTable += c.id; add(Placed(c, p.corner(cs[i]), true, 200 + i, i * .03f, size = p.shown, dim = i >= (theirs.groups.lastOrNull()?.takeIf { theirs.kinds.last() == 2 }?.first ?: 99))) } }
    else { val h = s.hands[1]; parlourBacks(h.size, p.backs, p.cw * p.small, p.cw * 2.6f).forEachIndexed { i, (c, tilt) -> val card = h.sortedBy { it.id }[i]; onTable += card.id; add(Placed(card, p.corner(c + Offset(p.cw * p.small / 2, p.ch * p.small / 2)), false, 200 + i, dealtAt[card] ?: 0f, tilt = tilt, size = p.small)) } }
    // Your cards, melds first.
    val xs = p.mine(mine); val deadFrom = mine.groups.lastOrNull()?.takeIf { mine.kinds.last() == 2 }?.first ?: 99
    mine.cards.forEachIndexed { i, c -> onTable += c.id; val lift = if (c == sel) p.ch * .2f else 0f; add(Placed(c, Offset(xs[i], p.handY - lift), true, 400 + i, dealtAt[c] ?: 0f, dim = s.phase == GinPhase.OVER && i >= deadFrom)) }
    s.pile.takeLast(6).forEachIndexed { i, c -> onTable += c.id; add(Placed(c, p.pile, true, 100 + i, if (fresh) 1.2f else 0f, .08f, tilt = ((c.id * 37) % 11 - 5) * 1.2f)) }
    s.pile.dropLast(6).forEach { onTable += it.id }
    var k = 0; for (c in s.stock) { onTable += c.id; add(Placed(c, p.stock + packStep(k, p.cw, 4), false, k++)) }
    for (c in all) if (c.id !in onTable) add(Placed(c, p.pile, true, 99))
}

/** The empty places of the two piles, and words under them. */
private fun DrawScope.ginSlots(p: GinPlan, art: CardArt) {
    drawSlot(p.stock, art) { drawRecycle(it, p.cw * .16f, Color.White.copy(alpha = .35f)) }; drawSlot(p.pile, art)
}

/** Light bands under your melds with a word on each: runs gold, sets mint, the loose cards none. */
private fun DrawScope.ginBands(p: GinPlan, a: GinArrangement, sel: Card?, ink: TextMeasurer) {
    val xs = p.mine(a); val dp = p.dp
    a.groups.forEachIndexed { g, (from, n) ->
        val kind = a.kinds[g]; if (kind == 2) return@forEachIndexed
        val x0 = xs[from] - 4 * dp; val x1 = xs[from + n - 1] + p.cw + 4 * dp; val y0 = p.handY + p.ch * .45f; val y1 = p.handY + p.ch + 17 * dp
        val band = if (kind == 0) GinRunBand else GinSetBand
        drawRoundRect(Color.Black.copy(alpha = .25f), Offset(x0, y0 + 2 * dp), Size(x1 - x0, y1 - y0), CornerRadius(10 * dp))
        drawRoundRect(Brush.verticalGradient(listOf(lerp(band, Color.White, .3f), band), y0, y1), Offset(x0, y0), Size(x1 - x0, y1 - y0), CornerRadius(10 * dp))
        val m = ink.measure(if (kind == 0) "Run" else "Set", TextStyle(Color(0xFF3F2A12), fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black))
        drawText(m, topLeft = Offset((x0 + x1) / 2 - m.size.width / 2f, y1 - m.size.height - 1 * dp))
    }
}

private fun DrawScope.ginBandsTheirs(p: GinPlan, a: GinArrangement, ink: TextMeasurer) {
    val cs = p.theirs(a); val w = p.cw * p.shown; val h = p.ch * p.shown; val dp = p.dp
    a.groups.forEachIndexed { g, (from, n) ->
        val kind = a.kinds[g]; val x0 = cs[from].x - w / 2 - 3 * dp; val x1 = cs[from + n - 1].x + w / 2 + 3 * dp; val y = cs[from].y + h / 2 + 3 * dp
        val m = ink.measure(when (kind) { 0 -> "Run"; 1 -> "Set"; else -> "Deadwood ${a.dead}" }, TextStyle(if (kind == 2) Color.White else Color(0xFF3F2A12), fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black))
        val bw = maxOf(x1 - x0, m.size.width + 12 * dp); val c = (x0 + x1) / 2
        drawRoundRect(Color.Black.copy(alpha = .22f), Offset(c - bw / 2, y + 2 * dp), Size(bw, m.size.height + 2 * dp), CornerRadius(8 * dp))
        drawRoundRect(when (kind) { 0 -> GinRunBand; 1 -> GinSetBand; else -> Color(0xFF6E3A2E) }, Offset(c - bw / 2, y), Size(bw, m.size.height + 2 * dp), CornerRadius(8 * dp))
        if (kind == 2) duel2pRimmed(m, Offset(c - m.size.width / 2f, y + 1 * dp), Color.White, r = 1.1f * dp) else drawText(m, topLeft = Offset(c - m.size.width / 2f, y + 1 * dp))
    }
}

/** One line of what to do now, between the piles and your hand, and your deadwood. */
private fun DrawScope.ginStatus(p: GinPlan, s: GinState, a: GinArrangement, yours: Boolean, sel: Card?, name: String, ink: TextMeasurer, me: String? = null, nudge: String? = null) {
    val dp = p.dp; val y = p.handY - p.ch * .2f - 17 * dp; val k = s.show
    val line = when {
        k != null && me != null -> { val w = if (k.winner == 0) me else name; when (k.kind) { 3 -> "The stock ran out: no winner"; 1 -> "Gin! $w wins ${k.gained}"; 2 -> "Undercut! $w wins ${k.gained}"; else -> "${if (k.knocker == 0) me else name} knocks: $w wins ${k.gained}" } }
        nudge != null && yours -> nudge
        k != null -> when (k.kind) { 3 -> "The stock ran out: no winner"; 1 -> if (k.knocker == 0) "Gin! You win ${k.gained}" else "$name has gin: ${k.gained} to $name"; 2 -> if (k.winner == 0) "Undercut! You win ${k.gained}" else "$name undercuts you: ${k.gained}"; else -> if (k.winner == 0) "You knock and win ${k.gained}" else "$name knocks and wins ${k.gained}" }
        !yours -> if (s.turn == 1) "$name is playing" else null
        s.phase == GinPhase.DRAW -> "Take the open card or one from the stock"
        sel != null -> "Tap it again to throw it away"
        else -> "Throw one card away"
    }
    // On a short wide screen there is no room under the piles: words go beside them instead.
    val tight = y - (p.pile.y + p.ch) < 60 * dp
    val at = if (tight) Offset((p.pile.x + p.cw + size.width - p.edge) / 2, p.pile.y + p.ch * .5f) else Offset(size.width / 2, (p.pile.y + p.ch + y) / 2 + 4 * dp)
    if (line != null) parlourPill(line, at, ink, if (k != null && k.winner == 0) Look.Leaf else Look.Cream, if (k != null && k.winner == 0) Color.White else Look.Ink)
    if (k == null && a.cards.isNotEmpty()) parlourPill("Deadwood ${a.dead}", if (tight) at + Offset(0f, 34 * dp) else Offset(p.edge + 52 * dp, y), ink, if (a.dead <= Gin.KNOCK) GinGold else Look.Cream, Color(0xFF3F1B45).takeIf { a.dead <= Gin.KNOCK } ?: Look.Ink)
    if (s.stock.isNotEmpty()) { val m = ink.measure("${s.stock.size}", TextStyle(fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); val c = p.stock + Offset(p.cw / 2f, p.ch + 12 * dp); drawRoundRect(Color.Black.copy(alpha = .35f), c - Offset(m.size.width / 2f + 8 * dp, m.size.height / 2f + 1 * dp), Size(m.size.width + 16 * dp, m.size.height + 2 * dp), CornerRadius(10 * dp)); duel2pRimmed(m, c - Offset(m.size.width / 2f, m.size.height / 2f), Color.White, r = 1.2f * dp) }
}

/** Three oak leaves woven into the cloth. */
private fun DrawScope.ginLeaves(c: Offset, r: Float, col: Color) {
    for (i in 0..2) { val a = -90f + (i - 1) * 38f; rotate(a, c) { val p = Path().apply { moveTo(c.x, c.y); cubicTo(c.x + r * .34f, c.y - r * .1f, c.x + r * .38f, c.y - r * .6f, c.x, c.y - r * .92f); cubicTo(c.x - r * .38f, c.y - r * .6f, c.x - r * .34f, c.y - r * .1f, c.x, c.y); close() }; drawPath(p, col, style = Stroke(r * .025f)); drawLine(col, c, Offset(c.x, c.y - r * .85f), r * .02f) } }
    drawCircle(col, r * .98f, c, style = Stroke(r * .02f)); drawCircle(col, r * 1.06f, c, style = Stroke(r * .012f))
}

@Composable
private fun GinPanel(s: GinState, name: String, endless: Boolean, two: Pair<String, String>? = null, next: () -> Unit) {
    val k = s.show ?: return; val over = Gin.gameOver(s)
    if (two != null) { val n = listOf(two.first, two.second); val w = n.getOrNull(k.winner) ?: ""
        val title = if (over) "${n[if (s.points[0] >= s.points[1]) 0 else 1]} wins the game" else when (k.kind) { 3 -> "No winner this hand"; 1 -> "Gin! $w wins the hand"; 2 -> "Undercut! $w wins the hand"; else -> "$w wins the hand" }
        val line = when (k.kind) { 3 -> "Only two cards were left in the stock."; 1 -> "${Gin.GIN_BONUS} for gin plus the other deadwood."; 2 -> "Lower or equal deadwood after a knock: ${Gin.UNDERCUT} extra."; else -> "The difference in deadwood." }
        ParlourPanel(title, line) {
            ParlourScores(listOf("", n[0], n[1]), listOf(listOf("Deadwood", "${k.count[0]}", "${k.count[1]}"), listOf("This hand", if (k.winner == 0) "+${k.gained}" else "0", if (k.winner == 1) "+${k.gained}" else "0"), listOf("Total", "${s.points[0]}", "${s.points[1]}")), mark = 2)
            if (k.laid.isNotEmpty()) androidx.compose.material3.Text("Laid off: ${k.laid.joinToString { it.words }}", fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            androidx.compose.material3.Text("First to ${Gin.GOAL} wins the game", fontSize = 13.sp, color = Look.InkSoft)
            LookButton(if (over) "New game" else "Next hand", Modifier.fillMaxWidth(), height = 50.dp) { next() }
        }; return }
    val title = when (k.kind) { 3 -> "No winner this hand"; 1 -> if (k.winner == 0) "Gin! You win the hand" else "$name has gin"; 2 -> if (k.winner == 0) "Undercut! You win the hand" else "$name undercuts you"; else -> if (k.winner == 0) "You win the hand" else "$name wins the hand" }
    val line = when (k.kind) { 3 -> "Only two cards were left in the stock."; 1 -> "${Gin.GIN_BONUS} for gin plus the other deadwood."; 2 -> "Lower or equal deadwood after a knock: ${Gin.UNDERCUT} extra."; else -> "The difference in deadwood." }
    ParlourPanel(if (over && endless) (if (Gin.youWon(s)) "Game won!" else "$name wins the game") else title, line) {
        ParlourScores(listOf("", "You", name), listOf(listOf("Deadwood", "${k.count[0]}", "${k.count[1]}"), listOf("This hand", if (k.winner == 0) "+${k.gained}" else "0", if (k.winner == 1) "+${k.gained}" else "0"), listOf("Total", "${s.points[0]}", "${s.points[1]}")), mark = 2)
        if (k.laid.isNotEmpty()) androidx.compose.material3.Text("Laid off: ${k.laid.joinToString { it.words }}", fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        androidx.compose.material3.Text(if (over && endless) "Games won: ${s.won} of ${s.games}" else "First to ${Gin.GOAL} wins the game", fontSize = 13.sp, color = Look.InkSoft)
        LookButton(if (over) "New game" else "Next hand", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun ginWords(s: GinState, a: GinArrangement, name: String) = buildString {
    append("Gin Rummy against $name. You have ${s.points[0]} points, $name ${s.points[1]}. ")
    s.pile.lastOrNull()?.let { append("Open card: ${it.words}. ") }; append("${s.stock.size} cards in the stock. ")
    a.groups.forEachIndexed { g, (from, n) -> append(when (a.kinds[g]) { 0 -> "Run: "; 1 -> "Set: "; else -> "Loose cards: " }); append(a.cards.subList(from, from + n).joinToString { it.words }); append(". ") }
    append("Deadwood ${a.dead}. "); append(if (s.turn == 0 && s.phase == GinPhase.DRAW) "Your turn: take a card." else if (s.turn == 0 && s.phase == GinPhase.DISCARD) "Throw one card away." else "")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.ginCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.GARNET)
private fun DrawScope.ginCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6FA552), Color(0xFF2A5A2A)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.ginBand(x0: Float, x1: Float, y: Float, h: Float, run: Boolean, ink: TextMeasurer) {
    drawRoundRect(if (run) GinRunBand else GinSetBand, Offset(x0, y), Size(x1 - x0, h), CornerRadius(h * .3f)); clothWords(if (run) "Run" else "Set", Offset((x0 + x1) / 2, y + h * .78f), h * .26f, Color(0xFF3F2A12), ink)
}

internal val GinRummyGuide = listOf(
    GuidePage("Make sets and runs", "A set is three or four of a kind; a run is three or more in a row of one suit. Loose cards are deadwood.", 3.6f) { t, ink ->
        ginCloth(); val a = ginCards(size.width * .14f, ink); val y = size.height * .30f; val k = parlourEase(t, .4f, 1.2f)
        val run = Cards.list("5H 6H 7H"); val set = Cards.list("9S 9D 9C"); val loose = Cards.list("KC 2D")
        ginBand(size.width * .04f, size.width * .04f + a.w * 2.1f, y + a.h * .5f, a.h * .75f, true, ink); ginBand(size.width * .43f, size.width * .43f + a.w * 2.1f, y + a.h * .5f, a.h * .75f, false, ink)
        run.forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .05f + i * a.w * .55f, y - (1 - k) * a.h * .4f * (i % 2))) }
        set.forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .44f + i * a.w * .55f, y - (1 - k) * a.h * .4f * ((i + 1) % 2))) }
        loose.forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .80f + i * a.w * .5f - size.width * .03f, y + a.h * .1f), dim = .35f * k) }
    },
    GuidePage("Take one, throw one", "On your turn take the open card or one from the stock, then throw one card away.", 3.4f) { t, ink ->
        ginCloth(); val a = ginCards(size.width * .17f, ink); val stock = Offset(size.width * .26f, size.height * .12f); val pile = Offset(size.width * .55f, size.height * .12f)
        for (i in 0..3) drawCard(a, null, stock - Offset(i * 1.5f, i * 1.5f), 0f); drawCard(a, Cards.of("3C"), pile)
        val k = parlourEase(t, .4f, 1.1f); val q = parlourEase(t, 1.8f, 2.5f)
        val hand = Offset(size.width * .30f, size.height * .58f); drawCard(a, Cards.of("4C"), stock + (hand - stock) * k, k, parlourHump(k))
        drawCard(a, Cards.of("QD"), Offset(size.width * .56f, size.height * .58f) + (pile + Offset(0f, 0f) - Offset(size.width * .56f, size.height * .58f)) * q, 1f, parlourHump(q), q * 8f)
    },
    GuidePage("Knock at ten or less", "With ten points of deadwood or less, knock. Gin means no deadwood at all and earns 25 extra.", 3.4f) { t, ink ->
        ginCloth(); val a = ginCards(size.width * .12f, ink); val y = size.height * .36f
        Cards.list("AS 2S 3S 7D 7H 7C JH QH KH 4C").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .03f + i * a.w * .66f + (if (i >= 3) a.w * .25f else 0f) + (if (i >= 6) a.w * .25f else 0f) + (if (i >= 9) a.w * .25f else 0f), y - if (i == 9) parlourEase(t, .8f, 1.3f) * a.h * .25f else 0f), dim = if (i == 9) .2f else 0f) }
        val k = parlourEase(t, 1.5f, 1.9f); if (k > 0f) { drawWinGlow(Offset(size.width * .5f, size.height * .2f), size.width * .3f, k, GinGold); clothWords("Knock: 4 points", Offset(size.width * .5f, size.height * .18f), size.width * .055f * (.8f + .2f * k), Color.White, ink) }
    },
    GuidePage("Lay off and score", "The other player lays loose cards on your melds. The lower deadwood wins the difference. First to 100 wins.", 3.6f) { t, ink ->
        ginCloth(); val a = ginCards(size.width * .14f, ink); val y = size.height * .16f
        Cards.list("8S 9S TS").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * .25f + i * a.w * .55f, y)) }
        val k = parlourEase(t, .6f, 1.4f); val from = Offset(size.width * .55f, size.height * .62f); val to = Offset(size.width * .25f + 3 * a.w * .55f, y)
        drawCard(a, Cards.of("JS"), from + (to - from) * k, 1f, parlourHump(k), (1 - k) * 10f); drawCard(a, Cards.of("5D"), Offset(size.width * .55f + a.w * .6f, size.height * .62f), dim = .3f)
        val q = parlourEase(t, 1.8f, 2.3f); if (q > 0f) clothWords("+11", Offset(size.width * .2f, size.height * .75f), size.width * .09f * q, GinGold, ink)
    }
)

/** A hand of melds over a gold band. */
internal fun DrawScope.ginRummyCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = ginCards(u * .27f, ink); val c = Offset(center.x, center.y + u * .02f)
    drawWinGlow(c, u * .52f, .55f, GinGold)
    Cards.list("7H 8H 9H KS KD").forEachIndexed { i, card -> val q = i - 2f; drawCard(a, card, Offset(c.x - a.w / 2 + q * a.w * .52f + (if (i >= 3) a.w * .12f else -a.w * .05f), c.y - a.h / 2 + q * q * a.h * .035f), 1f, .25f, q * 7f) }
}
