package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.topgames.core.games.PaiGowPhase.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun PaiGowGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PaiGowTable(game, state, store, endless) }
}

private val PaiGold = Color(0xFFE8C46A)
private val PaiWin = Color(0xFFFFD45E)

/** The dealer's seven along the top; your two-card box and the bet in the middle; your five (or seven, while you choose) along the foot. */
private class PaiPlan(val size: Size, d: Density) {
    val dp: Float; val cw: Int; val ch: Float; val gap: Float; val step: Float; val them = .74f; val dealerY: Float; val boxY: Float; val rowY: Float; val boxX: Float; val circle: Offset; val r: Float; val shoe: Offset
    /** Short wide screens put the bet, your seven and the two-card box side by side along the foot. */
    val low: Boolean; val rowMid: Float; val twoPillY: Float; val ruleY: Float; val showRule: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height; val pad = 16.dp.toPx(); gap = 6.dp.toPx()
            val flat = h < w * 1.05f; val across = if (flat) minOf(w * .62f, w - 2 * pad) else w - 2 * pad
            low = flat && h < 430.dp.toPx() && w >= 480.dp.toPx()
            dealerY = pad + 20.dp.toPx()
            if (low) {
                cw = minOf((w - 2 * pad - 70.dp.toPx()) / 8.6f, (h - 2 * pad - 110.dp.toPx()) / ((them + 1f) * CARD_RATIO), 100.dp.toPx()).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO; step = cw * .8f
                rowY = h - pad - ch - 6.dp.toPx(); boxY = rowY; r = minOf(ch * .42f, 40.dp.toPx(), w * .1f)
                val seven = cw + 6 * step; val group = 2.4f * r + 14.dp.toPx() + seven + 18.dp.toPx() + 2 * cw + gap + 16.dp.toPx(); val start = (w - group) / 2
                circle = Offset(start + 1.2f * r, rowY + ch / 2); rowMid = start + 2.4f * r + 14.dp.toPx() + seven / 2
                boxX = start + 2.4f * r + 14.dp.toPx() + seven + 18.dp.toPx() + 8.dp.toPx() + cw + gap / 2
                twoPillY = boxY - 16.dp.toPx(); val dealerBottom = dealerY + ch * them + 34.dp.toPx(); ruleY = (dealerBottom + rowY - 34.dp.toPx()) / 2; showRule = rowY - dealerBottom > 70.dp.toPx()
            } else {
                cw = minOf(across / (1 + 6 * .8f), (h - 2 * pad - 128.dp.toPx()) / ((them + 2f) * CARD_RATIO), 100.dp.toPx()).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO; step = cw * .8f
                rowY = h - pad - ch - 6.dp.toPx()
                val dealerBottom = dealerY + ch * them + 34.dp.toPx(); boxY = dealerBottom + (rowY - 40.dp.toPx() - dealerBottom - ch) / 2
                boxX = w * (if (flat) .42f else .40f); r = minOf(ch * .42f, 40.dp.toPx(), w * .1f)
                circle = Offset(minOf(w * (if (flat) .7f else .8f), w - pad - r * 1.2f), boxY + ch / 2); rowMid = w / 2
                twoPillY = boxY + ch + 22.dp.toPx(); ruleY = rowY - 42.dp.toPx(); showRule = ruleY - twoPillY > 34.dp.toPx()
            }
            // The shoe stays in the top corner when the dealer's hands leave room for it, else the cards come in from the edge.
            val dw = cw * them; val dealerRight = w / 2 + (5.75f * dw + gap) / 2
            shoe = if (dealerRight + 8.dp.toPx() < w - pad - dw * 1.05f) Offset(w - pad - dw * 1.05f, pad + 4.dp.toPx()) else Offset(w + 6.dp.toPx(), pad)
        }
    }
    fun row(k: Int, n: Int) = Offset(rowMid - (cw + (n - 1) * step) / 2 + k * step, rowY)
    fun box(k: Int) = Offset(boxX - cw - gap / 2 + k * (cw + gap), boxY)
    val boxRect get() = Rect(boxX - cw - gap / 2 - 8 * dp, boxY - 8 * dp, boxX + cw + gap / 2 + 8 * dp, boxY + ch + 8 * dp)
    /** The dealer's cards: seven face down in a row, then set as five and two. */
    fun dealer(k: Int, set: Boolean): Offset {
        val w = cw * them; val s = w * .8f
        if (!set) return Offset(size.width / 2 - (w + 6 * s) / 2 + k * s, dealerY)
        val total = w + 4 * s + w * .55f + w + gap; val left = size.width / 2 - total / 2
        return if (k < 5) Offset(left + k * s, dealerY) else Offset(left + w + 4 * s + w * .55f + (k - 5) * (w + gap), dealerY)
    }
}

@Composable
private fun PaiGowTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PaiGowState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !PaiGow.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: PaiGow.new(level, endless, Random.nextLong()).let { PaiGow.place(it) }) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }; val motion = remember(session) { CardMotion() }
    var busy by remember(session) { mutableStateOf(false) }; var tip by remember(session) { mutableStateOf<List<Int>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var plan by remember(session) { mutableStateOf<PaiPlan?>(null) }; val glow = remember(session) { Animatable(if (now.phase == PAID) 1f else 0f) }; val goal = PaiGow.goal(level)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun deal(again: Boolean) {
        if (busy || finished) return
        var s = now; if (again) { if (!PaiGow.canRebet(s)) return; val lent = s.loans; s = PaiGow.rebet(s); if (s.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.") }
        if (!PaiGow.canDeal(s)) { store.showToast("Put chips on the bet first."); now = s; view = s; return }
        val next = PaiGow.deal(s); busy = true; tip = null; store.playCardRiffle(); store.playChipClink()
        scope.launch {
            glow.snapTo(0f)
            if (now.phase == PAID || now.you.isNotEmpty()) { now = PaiGow.open(now); tablePause(330) }
            val order = (0 until 7).flatMap { listOf(next.you.getOrNull(it), next.dealer.getOrNull(it)) }.filterNotNull()
            motion.next = Flight(.05f) { c -> order.indexOf(c).coerceAtLeast(0) * .055f }; now = next
            repeat(7) { store.playCardSlide(); tablePause(110) }
            tablePause(200); view = next; busy = false
        }
    }
    fun pick(i: Int) {
        if (busy || finished || now.phase != SET) return
        now = PaiGow.toggle(now, i); view = now; tip = null; store.playCardSlide(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun house() { if (busy || finished || now.phase != SET) return; motion.next = Flight(.08f); now = PaiGow.house(now); view = now; tip = null; store.playCardSlide() }
    fun play() {
        if (busy || finished || now.phase != SET) return
        if (now.low.size < 2) { store.showToast("Tap two cards for your two-card hand."); return }
        if (!PaiGow.valid(now.you, now.low)) { store.showToast("Your five-card hand must beat your two-card hand."); store.playEffect(FoleyEffect.SOFT_TICK); return }
        val next = PaiGow.play(now); busy = true; tip = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playChipClink()
        motion.next = Flight(-.05f) { c -> next.dealer.indexOf(c).let { if (it < 0) 0f else .1f + it * .09f } }; now = next
        scope.launch { tablePause(1500); view = next; busy = false }
    }
    fun place() {
        if (busy || finished) return
        val lent = now.loans; val next = PaiGow.place(now)
        if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        if (next.bet != now.bet) { store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else store.showToast("Not enough chips for that.")
        now = next; view = next
    }

    LaunchedEffect(session, view.round, view.phase) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (s.phase != PAID || finished || busy) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, s.best)
        launch { glow.animateTo(1f, spring(dampingRatio = .5f, stiffness = 160f)) }
        val home = Offset(p.size.width / 2, p.size.height + 40 * p.dp); val rack = p.shoe + Offset(p.cw * .37f, p.ch * .37f)
        when {
            s.won > s.staked -> { croupierStream(sparks, rack, p.circle, s.won - s.staked, p.r * .45f, ink, .1f, 4) { store.playChipClink() }; croupierStream(sparks, p.circle, home, s.won, p.r * .45f, ink, .8f, 4); haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("marimba_win_note.wav", 6, .4f) }
            s.won == s.staked -> { croupierStream(sparks, p.circle, home, s.won, p.r * .45f, ink, .2f, 3); store.playTap() }
            else -> { croupierStream(sparks, p.circle, rack, s.staked, p.r * .45f, ink, 0f, 3); store.playEffect(FoleyEffect.SOFT_TICK) }
        }
        val mine = PaiGow.five(PaiGow.split(s.you, s.low).first)
        if (s.won > s.staked && PaiGow.kind(mine) >= PokerHands.FULL) { cheer = PaiGow.fiveName(mine) + "!"; store.playClip("glass_clink_chime.wav", PaiGow.kind(mine), .5f); sparks.burst(p.row(2, 5) + Offset(p.cw / 2f, p.ch / 2), PaiWin, p.cw.toFloat(), 24, 1.1f); tablePause(1500); cheer = null }
        if (PaiGow.reached(s)) { tablePause(900); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", PaiGow.stars(s)) }
    }

    val onTable = if (now.phase == BET) now.bet else 0
    val mine = when { now.phase == BET -> now.chips - onTable; busy && now.phase == PAID -> now.chips - now.won; else -> now.chips }
    val canAgain = now.phase == PAID && PaiGow.canRebet(now)
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else ((mine + onTable).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(mine), "bet" to grouped(if (now.phase == BET) now.bet else now.lastBet)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (now.phase != SET) CroupierChipBar(PaiGow.Chips, now.chip, ink, wide, if (canAgain && !busy) "Deal again" else "Deal", busy || (now.phase == BET && !PaiGow.canDeal(now)), { c -> store.playChipClink(); now = PaiGow.chip(now, c); if (!busy) view = now }) { deal(now.phase == PAID) }
                else {
                    val ok = PaiGow.valid(now.you, now.low)
                    val way: @Composable (Modifier) -> Unit = { LookButton("House way", it, quiet = true, height = 56.dp) { house() } }
                    val go: @Composable (Modifier) -> Unit = { LookButton(if (now.low.size < 2) "Pick ${2 - now.low.size} more" else "Play", it, quiet = !ok, height = 56.dp) { play() } }
                    if (wide) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { go(Modifier.fillMaxWidth()); way(Modifier.fillMaxWidth()) }
                    else Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { way(Modifier.weight(1f)); go(Modifier.weight(1f)) }
                }
                val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Reset", ready = !busy && now.phase == SET && now.low.isNotEmpty()) { now = now.copy(low = emptyList()); view = now; store.playCardSlide() } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && PaiGow.canRebet(now) && now.phase != SET) { store.playChipClink(); now = PaiGow.rebet(now); view = now } }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = tip != null, ready = !busy && now.phase == SET) { tip = PaiGow.houseWay(now.you); now = now.copy(hints = now.hints + 1); view = now; store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && now.phase != SET) }
                ToolGrid(Modifier.fillMaxWidth(), wide, undo, again, bulb, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { PaiPlan(area, density) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.NIGHT); val seen = remember(motion) { arrayOfNulls<Any>(2) }
            val faces = remember(art, ink) { { c: Card -> if (PaiGow.joker(c)) art.own("paigow-joker") { paiJoker(ink) } else art.face(c) } }
            SideEffect {
                plan = here
                if (seen[0] !== now || seen[1] !== here) { val f = motion.next ?: Flight(.05f); motion.next = null; motion.settle(paiPlaces(here, now, f.wait), here.cw.toFloat(), jump = seen[1] !== here); seen[0] = now; seen[1] = here }
            }
            CroupierFelt(CroupierCloths.Indigo, Modifier.fillMaxSize(), FeltShape.BOX, 12.dp) { r -> paiPrint(here, r, ink) }
            val settled = view === now && now.phase == PAID && !busy
            Box(Modifier.fillMaxSize().semantics { contentDescription = paiWords(view) }.pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown(); val p = down.position; val s = now
                    if ((p - here.circle).getDistance() < here.r * 1.35f) { down.consume(); place(); return@awaitEachGesture }
                    if (s.phase != SET) return@awaitEachGesture
                    // The card drawn on top wins: the two-card box first, then the row from the right.
                    val rest = s.you.indices.filter { it !in s.low }
                    val hit = s.low.withIndex().firstOrNull { (k, _) -> Rect(here.box(k), Size(here.cw.toFloat(), here.ch)).contains(p) }?.value
                        ?: rest.withIndex().reversed().firstOrNull { (k, _) -> Rect(here.row(k, rest.size), Size(here.cw.toFloat(), here.ch)).contains(p) }?.value
                    if (hit != null) { down.consume(); pick(hit) }
                }
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    // The two-card box: a dashed frame that fills as you choose.
                    val box = here.boxRect; val ok = now.phase != SET || now.low.size < 2 || PaiGow.valid(now.you, now.low)
                    drawRoundRect(Color.Black.copy(alpha = .16f), box.topLeft, box.size, CornerRadius(12 * here.dp))
                    drawRoundRect((if (ok) PaiGold else Color(0xFFFF8A80)).copy(alpha = .7f), box.topLeft, box.size, CornerRadius(12 * here.dp), style = Stroke(1.6f * here.dp, pathEffect = if (now.phase == SET && now.low.size < 2) PathEffect.dashPathEffect(floatArrayOf(8 * here.dp, 6 * here.dp)) else null))
                    for (k in 0..1) if (now.phase != PAID && now.low.size <= k) drawSlot(here.box(k), art)
                    if (now.you.isEmpty()) for (k in 0 until 7) drawSlot(here.row(k, 7), art)
                    val staked = if (now.phase == BET) now.bet else if (!settled) now.lastBet else 0
                    croupierCircle(here.circle, here.r, "Bet", staked, ink, here.dp, PaiGold, lit = if (settled && now.won > now.staked) glow.value else 0f, dim = if (settled && now.won == 0) glow.value else 0f, ready = now.phase == BET)
                }
                val (yh, yl) = if (now.phase == PAID) PaiGow.split(now.you, now.low) else emptyList<Card>() to emptyList()
                val (dh, dl) = if (now.phase == PAID) PaiGow.split(now.dealer, now.dealerLow) else emptyList<Card>() to emptyList()
                CardLayer(motion, art, Modifier.fillMaxSize(), faces) { c, at ->
                    val i = now.you.indexOf(c)
                    if (tip != null && i in tip!! && now.phase == SET) drawCardGlow(art, at, .9f, Color(0xFF8FD3FF))
                    if (settled && (c in yh && now.high > 0 || c in yl && now.two > 0)) drawCardGlow(art, at, glow.value * .8f, PaiWin)
                }
                // Names of the hands, on small plates by the cards.
                if (now.phase == SET && view === now) {
                    if (now.low.size == 2) { val ok = PaiGow.valid(now.you, now.low); val (h, l) = PaiGow.split(now.you, now.low)
                        TablePill(Offset(here.boxX, here.twoPillY), PaiGow.twoName(PaiGow.two(l)), density, if (ok) null else Color(0xFFB3261E))
                        TablePill(Offset(here.rowMid, here.rowY - 16 * here.dp), if (ok) PaiGow.fiveName(PaiGow.five(h)) else "Five-card hand must be higher", density, if (ok) null else Color(0xFFB3261E)) }
                    else TablePill(Offset(here.rowMid, here.rowY - 16 * here.dp), "Tap two cards to move them up", density)
                }
                if (settled) {
                    TablePill(Offset(here.rowMid, here.rowY - 16 * here.dp), PaiGow.fiveName(PaiGow.five(yh)) + if (now.high > 0) " · wins" else " · loses", density, if (now.high > 0) Look.Leaf else null)
                    TablePill(Offset(here.boxX, here.twoPillY), PaiGow.twoName(PaiGow.two(yl)) + if (now.two > 0) " · wins" else " · loses", density, if (now.two > 0) Look.Leaf else null)
                    TablePill(Offset(here.size.width / 2, here.dealerY + here.ch * here.them + 16 * here.dp), "${PaiGow.fiveName(PaiGow.five(dh))} · ${PaiGow.twoName(PaiGow.two(dl))}", density, Color(0xFF1C2350))
                    TablePill(Offset(here.circle.x, here.circle.y - here.r - 18 * here.dp), when { now.won > now.staked -> "+${grouped(now.won - now.staked)}"; now.won == now.staked -> "Push"; else -> "-${grouped(now.staked)}" }, density, if (now.won > now.staked) Look.Leaf else Color(0xFF3C2A4E), big = now.won > now.staked)
                }
                if (now.phase == BET && !busy && now.you.isEmpty()) TablePill(Offset(here.rowMid, here.rowY - 16 * here.dp), if (now.bet == 0) "Tap the bet circle to bet" else "Deal when you are ready", density)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** All 53 cards: your hand and the dealer's where they lie, the rest in the shoe. */
private fun paiPlaces(p: PaiPlan, s: PaiGowState, wait: (Card) -> Float): List<Placed> = buildList {
    val used = HashSet<Int>(); val set = s.phase == PaiGowPhase.PAID
    val dealerOrder = if (set) s.dealer.indices.filter { it !in s.dealerLow } + s.dealerLow else s.dealer.indices.toList()
    dealerOrder.forEachIndexed { k, i -> val c = s.dealer[i]; used += c.id; add(Placed(c, p.dealer(k, set), set, 200 + k, wait(c), turnWait = .04f, size = p.them)) }
    val rest = s.you.indices.filter { it !in s.low }
    rest.forEachIndexed { k, i -> val c = s.you[i]; used += c.id; add(Placed(c, p.row(k, rest.size), true, 300 + k, wait(c), turnWait = .08f)) }
    s.low.forEachIndexed { k, i -> val c = s.you[i]; used += c.id; add(Placed(c, p.box(k), true, 320 + k, wait(c), turnWait = .08f)) }
    var z = 0; for (c in Cards.deck() + PaiGow.JOKER) if (c.id !in used) { add(Placed(c, p.shoe + packStep(z, p.cw, 6), false, z, size = p.them)); z++ }
}

/** Printed once on the indigo cloth: the house rule and a pair of gold cloud scrolls. */
private fun DrawScope.paiPrint(p: PaiPlan, r: Rect, ink: TextMeasurer) {
    clothWords("Dealer", Offset(p.size.width / 2, p.dealerY - 11 * p.dp), 13 * p.dp, PaiGold.copy(alpha = .8f), ink, spacing = 2 * p.dp)
    clothWords("Two-card hand", Offset(p.boxX, p.boxY - 20 * p.dp), 12 * p.dp, PaiGold.copy(alpha = .85f), ink, spacing = 1 * p.dp)
    if (p.showRule) clothWords("Win both: 19 to 20 · win one: push · copies to the dealer", Offset(p.size.width / 2, p.ruleY), minOf(11.5f * p.dp, p.size.width * .03f), PaiGold.copy(alpha = .5f), ink)
    for (sx in listOf(-1f, 1f)) paiCloud(Offset(p.size.width / 2 + sx * p.size.width * .36f, p.dealerY + p.ch * p.them + 40 * p.dp), 16 * p.dp, PaiGold.copy(alpha = .22f), sx)
}

/** A curled cloud scroll, mirrored by [dir]. */
private fun DrawScope.paiCloud(c: Offset, s: Float, colour: Color, dir: Float) {
    val line = Stroke(s * .12f)
    drawArc(colour, 180f, 270f, false, c + Offset(-s * .5f, -s * .5f), Size(s, s), style = line)
    drawArc(colour, 0f, 300f, false, c + Offset(dir * s * .55f - s * .3f, -s * .2f), Size(s * .6f, s * .6f), style = line)
    drawLine(colour, c + Offset(-s * 1.3f * dir, s * .5f), c + Offset(s * 1.2f * dir, s * .5f), s * .12f)
}

/** The joker: a jester's crescent face on a starry indigo panel, the word down both corners. */
private fun DrawScope.paiJoker(ink: TextMeasurer) {
    val w = size.width; val h = size.height; drawPaper(); val m = w * .14f
    val panel = Rect(m, m * .9f, w - m, h - m * .9f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3A3F9E), Color(0xFF1B1E5C)), panel.topLeft, panel.bottomRight), panel.topLeft, panel.size, CornerRadius(w * .06f))
    drawRoundRect(PaiGold, panel.topLeft, panel.size, CornerRadius(w * .06f), style = Stroke((w * .02f).coerceAtLeast(1f)))
    val c = panel.center; val rr = panel.width * .32f
    for (i in 0 until 5) { val a = (i * 72f - 90f) * PI.toFloat() / 180f; drawCircle(Color.White.copy(alpha = .7f), w * .012f, c + Offset(cos(a) * rr * 1.35f, sin(a) * rr * 1.35f)) }
    // A three-pointed cap with bells, over a crescent face.
    val cap = Path().apply { moveTo(c.x - rr, c.y - rr * .1f); quadraticTo(c.x - rr * 1.2f, c.y - rr * 1.1f, c.x - rr * .9f, c.y - rr * 1.25f); quadraticTo(c.x - rr * .4f, c.y - rr * .7f, c.x, c.y - rr * 1.4f); quadraticTo(c.x + rr * .4f, c.y - rr * .7f, c.x + rr * .9f, c.y - rr * 1.25f); quadraticTo(c.x + rr * 1.2f, c.y - rr * 1.1f, c.x + rr, c.y - rr * .1f); close() }
    drawPath(cap, Brush.linearGradient(listOf(Color(0xFFE0455B), Color(0xFF9E1F3A)), Offset(c.x - rr, c.y - rr), Offset(c.x + rr, c.y)))
    for (q in listOf(Offset(c.x - rr * .9f, c.y - rr * 1.25f), Offset(c.x, c.y - rr * 1.4f), Offset(c.x + rr * .9f, c.y - rr * 1.25f))) drawCircle(PaiGold, rr * .13f, q)
    drawCircle(Color(0xFFFFF2D6), rr * .72f, c + Offset(0f, rr * .25f))
    drawArc(Color(0xFF1B1E5C), 20f, 140f, false, c + Offset(-rr * .4f, rr * .05f), Size(rr * .8f, rr * .6f), style = Stroke(rr * .08f))
    drawCircle(Color(0xFF1B1E5C), rr * .07f, c + Offset(-rr * .25f, rr * .1f)); drawCircle(Color(0xFF1B1E5C), rr * .07f, c + Offset(rr * .25f, rr * .1f))
    val style = TextStyle(Color(0xFF9E1F3A), fontSize = (w * .085f / density).sp / fontScale, fontWeight = FontWeight.Black)
    "JOKER".forEachIndexed { i, ch -> val t = ink.measure(ch.toString(), style); drawText(t, topLeft = Offset(m * .5f - t.size.width / 2f, w * .06f + i * t.size.height * .82f)); drawText(t, topLeft = Offset(w - m * .5f - t.size.width / 2f, h - w * .06f - (5 - i) * t.size.height * .82f)) }
}

private fun paiWords(s: PaiGowState) = buildString {
    append("Pai Gow Poker. ${s.chips} chips. ")
    when (s.phase) {
        PaiGowPhase.BET -> append("Bet ${s.bet}.")
        PaiGowPhase.SET -> append("Your cards: ${s.you.joinToString { if (PaiGow.joker(it)) "joker" else it.words }}. Choose two for the two-card hand.")
        PaiGowPhase.PAID -> append(if (s.won > s.staked) "You win both hands." else if (s.won == s.staked) "One hand each: push." else "The dealer wins.")
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.paiCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3B4AB0), Color(0xFF121848)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }
private fun DrawScope.paiArt(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.NIGHT)
private fun DrawScope.paiCard(a: CardArt, c: Card?, at: Offset, ink: TextMeasurer, turn: Float = 1f, tilt: Float = 0f) = if (c != null && PaiGow.joker(c) && turn > .5f) drawCard(a, null, at, 1f, 0f, tilt, picture = a.own("paigow-joker") { paiJoker(ink) }) else drawCard(a, c, at, turn, 0f, tilt)

internal val PaiGowGuide = listOf(
    GuidePage("Seven cards to set", "Bet, then take seven cards. Split them into a hand of five and a hand of two.", 3.4f) { t, ink ->
        paiCloth(); val a = paiArt(size.width * .15f, ink); val cards = listOf(PaiGow.JOKER) + Cards.list("KS KD 9H 7C 4S 2D")
        cards.forEachIndexed { k, c -> paiCard(a, c, Offset(size.width * (.06f + k * .12f), size.height * .36f), ink, croupierEase(t, .3f + k * .14f, .6f + k * .14f)) }
    },
    GuidePage("Two must be lower", "Tap two cards for the two-card hand. Your five-card hand must beat it.", 3.6f) { t, ink ->
        paiCloth(); val a = paiArt(size.width * .15f, ink); val k = croupierEase(t, .8f, 1.6f)
        Cards.list("KS KD 7C 4S 2D").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * (.1f + i * .16f), size.height * .56f)) }
        listOf(PaiGow.JOKER, Cards.of("9H")).forEachIndexed { i, c -> paiCard(a, c, Offset(size.width * (.33f + i * .18f), size.height * (.56f - .42f * k)), ink) }
    },
    GuidePage("The joker helps", "The joker is an ace, or it fills a straight or a flush. Stuck? The House way button sets your hand like the dealer.", 3.4f) { t, ink ->
        paiCloth(); val a = paiArt(size.width * .16f, ink); val g = .5f + .5f * sin(t * 4f)
        listOf(Cards.of("8H"), Cards.of("9C"), PaiGow.JOKER, Cards.of("JD"), Cards.of("QS")).forEachIndexed { i, c -> val at = Offset(size.width * (.07f + i * .175f), size.height * .3f); drawCardGlow(a, at, if (t > 1f) g else 0f, PaiWin); paiCard(a, c, at, ink) }
        if (t > 1.2f) clothWords("Straight to the queen", Offset(size.width / 2, size.height * .82f), size.width * .055f, PaiGold, ink)
    },
    GuidePage("Win both to win", "Beat both dealer hands and win 19 for every 20 bet. Win one each and your bet comes back. Copies go to the dealer.", 3.4f) { t, ink ->
        paiCloth()
        croupierCircle(Offset(size.width * .5f, size.height * .45f), size.width * .12f, "Bet", 100, ink, size.width / 360f, PaiGold, lit = if (t > 1f) .7f else 0f)
        if (t > 1.2f) clothWords("+95", Offset(size.width / 2, size.height * .82f), size.width * .08f, PaiGold, ink)
    }
)

/** The joker over a fan of kings on indigo. */
internal fun DrawScope.paiGowCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = paiArt(u * .3f, ink); val c = Offset(center.x, center.y)
    drawWinGlow(c, u * .5f, .7f, Color(0xFF9EB0FF))
    drawCard(a, Cards.of("KH"), Offset(c.x - a.w * 1.05f, c.y - a.h / 2f + u * .03f), 1f, .2f, -14f); drawCard(a, Cards.of("KS"), Offset(c.x + a.w * .05f, c.y - a.h / 2f + u * .03f), 1f, .2f, 14f)
    paiCard(a, PaiGow.JOKER, Offset(c.x - a.w / 2f, c.y - a.h / 2f - u * .04f), ink)
}
