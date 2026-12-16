package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.core.games.CaribStudPhase.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun CaribStudGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CaribStudTable(game, state, store, endless) }
}

private val CaribSand = Color(0xFFFFF0B8)
private val CaribWin = Color(0xFFFFD45E)

/** The dealer's five along the top, the pay table in the middle, your five and the two circles below. */
private class CaribPlan(val size: Size, d: Density) {
    val dp: Float; val cw: Int; val ch: Float; val big: Float; val gap: Float; val dealer: Offset; val you: Offset; val circles: List<Offset>; val r: Float; val shoe: Offset; val table: Rect; val flat: Boolean; val motto: Offset
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height; val pad = 16.dp.toPx(); flat = h < w * 1.05f && w >= 480.dp.toPx(); gap = 5.dp.toPx(); big = if (flat) 1.08f else 1.12f
            r = minOf(w * .10f, h * (if (flat) .085f else .058f), 38.dp.toPx())
            val across = if (flat) w * .62f else w - 2 * pad - 8.dp.toPx()
            // Wide: the pay table on the left, the dealer's row between it and the shoe.
            val tw = minOf(w * .26f, 200.dp.toPx())
            val side = if (flat) (w - 2 * pad - 24.dp.toPx() - tw - 4 * gap) / 6.05f else 999f
            cw = minOf((across - 4 * gap) / (5 * big), side, (h - pad * 2 - (if (flat) 0f else r * 2.3f + 22.dp.toPx()) - 96.dp.toPx()) / (1f + big) / CARD_RATIO, if (flat) 100.dp.toPx() else 84.dp.toPx()).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
            val shoeX = if (flat) w - pad - cw * 1.05f else w + 6.dp.toPx()
            dealer = if (flat) Offset((pad + 6.dp.toPx() + tw + 12.dp.toPx() + shoeX - 6.dp.toPx()) / 2 - (5 * cw + 4 * gap) / 2, pad + 22.dp.toPx()) else Offset(w / 2 - (5 * cw + 4 * gap) / 2, pad + 22.dp.toPx())
            val yw = 5 * cw * big + 4 * gap
            if (flat) {
                you = Offset(w * .38f - yw / 2, h - pad - ch * big - 4.dp.toPx())
                circles = List(2) { Offset(w * .80f + (it - .5f) * r * 2.9f, h - pad - ch * big * .5f - 8.dp.toPx()) }
                table = Rect(pad + 6.dp.toPx(), dealer.y, pad + 6.dp.toPx() + tw, dealer.y + minOf(you.y - 34.dp.toPx() - dealer.y, 230.dp.toPx()))
            } else {
                val circleY = h - pad - r * 1.12f - 22.dp.toPx()
                circles = List(2) { Offset(w / 2 + (it - .5f) * minOf(r * 3.4f, w * .34f), circleY) }
                you = Offset(w / 2 - yw / 2, circleY - r * 1.12f - 12.dp.toPx() - ch * big)
                val top = dealer.y + ch + 40.dp.toPx(); val bottom = you.y - 34.dp.toPx(); val th = minOf(bottom - top, 210.dp.toPx()).coerceAtLeast(0f); val pw = minOf(w * .66f, 280.dp.toPx())
                table = Rect(w / 2 - pw / 2, top + (bottom - top - th) / 2, w / 2 + pw / 2, top + (bottom - top - th) / 2 + th)
            }
            shoe = Offset(shoeX, pad + 4.dp.toPx())
            motto = Offset(w / 2, dealer.y + ch + 20.dp.toPx())
        }
    }
    fun dealerCard(k: Int) = Offset(dealer.x + k * (cw + gap), dealer.y)
    fun yourCard(k: Int) = Offset(you.x + k * (cw * big + gap) + cw * (big - 1) / 2, you.y + ch * (big - 1) / 2)
    val youMid get() = Offset(you.x + (5 * cw * big + 4 * gap) / 2, you.y)
}

@Composable
private fun CaribStudTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CaribStudState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !CaribStud.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: CaribStud.new(level, endless, Random.nextLong()).let { CaribStud.place(it) }) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }; val motion = remember(session) { CardMotion() }
    var busy by remember(session) { mutableStateOf(false) }; var tip by remember(session) { mutableStateOf<CaribStud.Advice?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var plan by remember(session) { mutableStateOf<CaribPlan?>(null) }; val glow = remember(session) { Animatable(if (now.phase == PAID) 1f else 0f) }; val goal = CaribStud.goal(level)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun deal(again: Boolean) {
        if (busy || finished) return
        var s = now; if (again) { if (!CaribStud.canRebet(s)) return; val lent = s.loans; s = CaribStud.rebet(s); if (s.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.") }
        if (!CaribStud.canDeal(s)) { store.showToast(if (s.ante == 0) "Put chips on the ante first." else "Keep three times the ante for a raise."); now = s; view = s; return }
        val next = CaribStud.deal(s); busy = true; tip = null; store.playCardRiffle(); store.playChipClink()
        scope.launch {
            glow.snapTo(0f)
            if (now.phase == PAID || now.you.isNotEmpty()) { now = CaribStud.open(now); tablePause(330) }
            val order = (0..4).flatMap { listOf(next.you[it], next.dealer[it]) }
            motion.next = Flight(.05f) { order.indexOf(it).coerceAtLeast(0) * .10f }; now = next
            repeat(10) { store.playCardSlide(); tablePause(100) }
            tablePause(300); view = next; busy = false
        }
    }
    fun decide(raise: Boolean) {
        if (busy || finished || now.phase != DECIDE) return
        val next = if (raise) CaribStud.raise(now) else CaribStud.fold(now); busy = true; tip = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (raise) store.playChipClink() else store.playCardSlide()
        motion.next = Flight(-.04f) { c -> next.dealer.indexOf(c).let { if (it <= 0) 0f else .15f + it * .26f } }; now = next
        scope.launch { tablePause(1650); view = next; busy = false }
    }
    fun place() {
        if (busy || finished) return
        val lent = now.loans; val next = CaribStud.place(now)
        if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        if (next.ante != now.ante) { store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else store.showToast("Keep three times the ante for a raise.")
        now = next; view = next
    }
    fun help() {
        if (busy || thinking || now.phase != DECIDE) return
        val s = now; thinking = true; store.playTap()
        scope.launch { val a = withContext(Dispatchers.Default) { CaribStud.advice(s.you, s.dealer[0]) }; thinking = false; if (now === s) { now = now.copy(hints = now.hints + 1); view = now; tip = a } }
    }

    LaunchedEffect(session, view.round, view.phase) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (s.phase != PAID || finished || busy) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, s.best)
        launch { glow.animateTo(1f, spring(dampingRatio = .5f, stiffness = 160f)) }
        val home = Offset(p.size.width / 2, p.size.height + 40 * p.dp); val rack = p.shoe + Offset(p.cw / 2f, p.ch / 2)
        val bets = listOf(s.lastAnte to s.anteBack, (if (s.raised) 2 * s.lastAnte else 0) to s.raiseBack)
        bets.forEachIndexed { i, (bet, back) -> if (bet == 0) return@forEachIndexed; val at = p.circles[i]
            if (back == 0) croupierStream(sparks, at, rack, bet, p.r * .45f, ink, i * .06f, 2)
            else { if (back > bet) croupierStream(sparks, rack, at, back - bet, p.r * .45f, ink, .1f + i * .06f, 4) { store.playChipClink() }; croupierStream(sparks, at, home, back, p.r * .45f, ink, .8f + i * .06f, 4) } }
        val net = s.won - s.staked; val k = PokerHands.kind(PokerHands.value(s.you))
        if (net > 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("marimba_win_note.wav", 3 + k, .4f) } else if (net < 0) store.playEffect(FoleyEffect.SOFT_TICK)
        if (s.raised && s.qualifies && s.result > 0 && k >= PokerHands.STRAIGHT) { cheer = "${PokerHands.Words[k]} pays ${CaribStud.Pays[k]} to 1!"; store.playClip("glass_clink_chime.wav", k, .5f); sparks.burst(p.youMid + Offset(0f, p.ch * p.big / 2), CaribWin, p.cw * .8f, 24, 1.1f); tablePause(1600); cheer = null }
        if (CaribStud.reached(s)) { tablePause(900); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", CaribStud.stars(s)) }
    }

    val onTable = if (now.phase == BET) now.ante else 0
    val mine = when { now.phase == BET -> now.chips - onTable; busy && now.phase == PAID -> now.chips - now.won; else -> now.chips }
    val canAgain = now.phase == PAID && CaribStud.canRebet(now)
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else ((mine + onTable).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(mine), "ante" to grouped(if (now.phase == BET) now.ante else now.lastAnte)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (now.phase != DECIDE) CroupierChipBar(CaribStud.Chips, now.chip, ink, wide, if (canAgain && !busy) "Deal again" else "Deal", busy || (now.phase == BET && !CaribStud.canDeal(now)), { c -> store.playChipClink(); now = CaribStud.chip(now, c); if (!busy) view = now }) { deal(now.phase == PAID) }
                else {
                    val good = tip?.raise
                    val fold: @Composable (Modifier) -> Unit = { LookButton("Fold", it, quiet = good != false, height = 56.dp) { decide(false) } }
                    val raise: @Composable (Modifier) -> Unit = { LookButton("Raise ${grouped(now.ante * 2)}", it, quiet = good == false, height = 56.dp) { decide(true) } }
                    if (wide) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { raise(Modifier.fillMaxWidth()); fold(Modifier.fillMaxWidth()) }
                    else Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { fold(Modifier.weight(1f)); raise(Modifier.weight(1.3f)) }
                }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Backspace, "Clear", ready = !busy && now.phase == BET && onTable > 0) { store.playChipClink(); now = CaribStud.clear(now); view = now } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && CaribStud.canRebet(now) && now.phase != DECIDE) { store.playChipClink(); now = CaribStud.rebet(now); view = now } }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, if (thinking) "Thinking" else "Hint", active = tip != null, ready = !busy && !thinking && now.phase == DECIDE) { help() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && now.phase != DECIDE) }
                ToolGrid(Modifier.fillMaxWidth(), wide, wipe, again, bulb, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { CaribPlan(area, density) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.FERN); val bigArt = rememberCardArt((here.cw * here.big).toInt(), CardPrint.CLASSIC, CardBack.FERN); val seen = remember(motion) { arrayOfNulls<Any>(2) }
            SideEffect {
                plan = here
                if (seen[0] !== now || seen[1] !== here) { val f = motion.next ?: Flight(.05f); motion.next = null; motion.settle(caribPlaces(here, now, f.wait), here.cw.toFloat(), jump = seen[1] !== here); seen[0] = now; seen[1] = here }
            }
            CroupierFelt(CroupierCloths.Reef, Modifier.fillMaxSize(), FeltShape.ARCH, 12.dp) { r -> caribPrint(here, r, ink) }
            val settled = view === now && now.phase == PAID && !busy
            Box(Modifier.fillMaxSize().semantics { contentDescription = caribWords(view) }.pointerInput(here) {
                awaitEachGesture { val down = awaitFirstDown(); if ((here.circles[0] - down.position).getDistance() < here.r * 1.35f) { down.consume(); place() } }
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    val k = if (settled && now.raised && now.result > 0 && now.qualifies) PokerHands.kind(PokerHands.value(now.you)) else -1
                    croupierPays(here.table, "A raise pays", (9 downTo 1).map { PokerHands.Words[it] to "${CaribStud.Pays[it]} to 1" }, ink, here.dp, CaribSand, lit = if (k >= 1) 9 - k else -1)
                    if (now.you.isEmpty()) for (i in 0..4) { drawSlot(here.dealerCard(i), art); drawSlot(here.yourCard(i), bigArt) }
                    val bet = now.phase == BET
                    val amounts = if (bet) listOf(now.ante, 0) else if (!settled) listOf(now.lastAnte, if (now.raised) 2 * now.lastAnte else 0) else listOf(0, 0)
                    val back = listOf(now.anteBack, now.raiseBack); val staked = listOf(now.lastAnte, if (now.raised) 2 * now.lastAnte else 0)
                    for (i in 0..1) croupierCircle(here.circles[i], here.r, listOf("Ante", "Raise")[i], amounts[i], ink, here.dp, CaribSand, lit = if (settled && back[i] > staked[i]) glow.value else 0f, dim = if (settled && staked[i] > 0 && back[i] == 0) glow.value else 0f, ready = bet && i == 0)
                }
                CardLayer(motion, art, Modifier.fillMaxSize(), big = bigArt) { c, at -> if (settled && now.result > 0 && now.raised && c in now.you) drawCardGlow(art, at, glow.value * .8f, CaribWin) }
                if (now.you.isNotEmpty() && view.you.isNotEmpty()) TablePill(here.youMid - Offset(0f, 16 * here.dp), PokerHands.name(PokerHands.value(view.you)) + if (settled) caribOutcome(now) else "", density, if (settled && now.won > now.staked) Look.Leaf else null, big = settled && now.won > now.staked)
                if (settled) { val dv = PokerHands.value(now.dealer); TablePill(Offset(here.dealer.x + (5 * here.cw + 4 * here.gap) / 2, here.dealer.y + here.ch + 16 * here.dp), "Dealer: ${PokerHands.name(dv)}" + if (!now.qualifies) " · no game" else "", density, Color(0xFF0E4A46)) }
                if (!settled && now.phase == BET && !busy && now.you.isEmpty()) TablePill(Offset(here.youMid.x, here.you.y + here.ch * here.big / 2), if (now.ante == 0) "Tap the ante to bet" else "Deal when you are ready", density)
                tip?.let { a -> if (now.phase == DECIDE) TablePill(Offset(here.dealer.x + (5 * here.cw + 4 * here.gap) / 2, here.dealer.y + here.ch + 16 * here.dp), "${if (a.raise) "Raise" else "Fold"} · you win or tie ${a.beat} in 100", density, Color(0xFF2E6F9E)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

private fun caribOutcome(s: CaribStudState): String { val net = s.won - s.staked; return when { s.folded -> " · folded"; net > 0 -> " · +${grouped(net)}"; net == 0 -> " · even"; else -> " · -${grouped(-net)}" } }

/** All 52 cards: the dealer's first card is face up from the start, the rest turn when you decide. */
private fun caribPlaces(p: CaribPlan, s: CaribStudState, wait: (Card) -> Float): List<Placed> = buildList {
    val used = HashSet<Int>(); val open = s.phase == CaribStudPhase.PAID
    s.dealer.forEachIndexed { k, c -> used += c.id; add(Placed(c, p.dealerCard(k), open || k == 0, 200 + k, wait(c), turnWait = .06f)) }
    s.you.forEachIndexed { k, c -> used += c.id; add(Placed(c, p.yourCard(k), !s.folded, 300 + k, wait(c), turnWait = .1f, tilt = (k - 2) * 1.6f, dim = s.folded, size = p.big)) }
    var z = 0; for (c in Cards.deck()) if (c.id !in used) { add(Placed(c, p.shoe + packStep(z, p.cw, 6), false, z)); z++ }
}

/** Printed once on the cloth: the dealer's line, soft waves and a shell. */
private fun DrawScope.caribPrint(p: CaribPlan, r: Rect, ink: TextMeasurer) {
    clothWords("Dealer needs ace and king", Offset(p.dealer.x + (5 * p.cw + 4 * p.gap) / 2, p.dealer.y - 11 * p.dp), 13 * p.dp, CaribSand.copy(alpha = .8f), ink, spacing = 1 * p.dp)
    clothWords("Caribbean Stud", p.motto, minOf(17 * p.dp, p.size.width * .05f), CaribSand.copy(alpha = .30f), ink, spacing = 2 * p.dp)
    val line = Stroke(1.6f * p.dp, cap = StrokeCap.Round); val c = CaribSand.copy(alpha = .14f)
    for (row in 0..2) { val y = r.bottom - r.height * (.06f + row * .035f); val wave = Path().apply { moveTo(r.left, y); var x = r.left; while (x < r.right) { quadraticTo(x + 14 * p.dp, y - 6 * p.dp, x + 28 * p.dp, y); quadraticTo(x + 42 * p.dp, y + 6 * p.dp, x + 56 * p.dp, y); x += 56 * p.dp } }; drawPath(wave, c, style = line) }
    // A scallop shell where the waves begin.
    val o = Offset(r.left + r.width * .1f, r.top + r.height * .5f); val s = minOf(r.width, r.height) * .07f
    for (k in -3..3) drawLine(c, o + Offset(0f, s * .5f), o + Offset(k * s * .28f, -s * .6f), 1.4f * p.dp)
    drawArc(c, 200f, 140f, false, o - Offset(s, s), Size(2 * s, 2 * s), style = line)
}

private fun caribWords(s: CaribStudState) = buildString {
    append("Caribbean Stud. ${s.chips} chips. ")
    when (s.phase) {
        CaribStudPhase.BET -> append("Ante ${s.ante}.")
        CaribStudPhase.DECIDE -> append("Your cards: ${s.you.joinToString { it.words }}, ${PokerHands.name(PokerHands.value(s.you))}. The dealer shows ${s.dealer[0].words}. Raise or fold.")
        CaribStudPhase.PAID -> append("You: ${PokerHands.name(PokerHands.value(s.you))}. Dealer: ${PokerHands.name(PokerHands.value(s.dealer))}. ${if (s.won > s.staked) "You win ${s.won - s.staked}." else if (s.won == s.staked) "Even." else "You lose ${s.staked - s.won}."}")
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.caribCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF22B59A), Color(0xFF0B6A63)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }

internal val CaribStudGuide = listOf(
    GuidePage("Five cards each", "Put up an ante. You get five cards, and one of the dealer's five is face up.", 3.4f) { t, ink ->
        caribCloth(); val a = artFor(size.width * .16f, ink, CardPrint.CLASSIC, CardBack.FERN); val mine = Cards.list("9S 9H KD 4C 2S")
        for (k in 0..4) { drawCard(a, Cards.of("AD"), Offset(size.width * (.08f + k * .175f), size.height * .08f), if (k == 0) croupierEase(t, .4f, .8f) else 0f); drawCard(a, mine[k], Offset(size.width * (.08f + k * .175f), size.height * .52f), croupierEase(t, .9f + k * .12f, 1.2f + k * .12f)) }
    },
    GuidePage("Raise or fold", "Raise twice the ante to play on, or fold and leave the ante. Raise with a pair or better.", 3.4f) { t, ink ->
        caribCloth()
        for (j in 0..1) { val c = Offset(size.width * (.32f + j * .36f), size.height * .55f); croupierCircle(c, size.width * .09f, if (j == 0) "Ante" else "Raise", if (j == 0) 25 else if (t > 1f) 50 else 0, ink, size.width / 360f, CaribSand, lit = if (j == 1 && t > 1.3f) .6f else 0f) }
    },
    GuidePage("Ace and king to play", "Below ace and king the dealer has no game: your ante wins and the raise comes back.", 3.4f) { t, ink ->
        caribCloth(); val a = artFor(size.width * .16f, ink, CardPrint.CLASSIC, CardBack.FERN)
        Cards.list("AD QS 8H 5C 3D").forEachIndexed { k, c -> drawCard(a, c, Offset(size.width * (.08f + k * .175f), size.height * .2f), if (k == 0) 1f else croupierEase(t, .4f + k * .2f, .7f + k * .2f)) }
        if (t > 1.6f) clothWords("Ace, queen: no game", Offset(size.width / 2, size.height * .76f), size.width * .055f, CaribSand, ink)
    },
    GuidePage("Big hands pay big", "Beat a dealer who has a game and the raise pays by your hand: up to 100 to 1.", 3.2f) { t, ink ->
        caribCloth(); val a = artFor(size.width * .16f, ink, CardPrint.CLASSIC, CardBack.FERN); val g = .5f + .5f * sin(t * 4f)
        Cards.list("TH JH QH KH AH").forEachIndexed { k, c -> val at = Offset(size.width * (.08f + k * .175f), size.height * .22f); drawCardGlow(a, at, if (t > .8f) g else 0f, CaribWin); drawCard(a, c, at) }
        if (t > 1.2f) clothWords("Royal flush: 100 to 1", Offset(size.width / 2, size.height * .78f), size.width * .06f, CaribSand, ink)
    }
)

/** A fanned flush over the sea-green cloth. */
internal fun DrawScope.caribStudCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = artFor(u * .24f, ink, CardPrint.CLASSIC, CardBack.FERN); val c = Offset(center.x, center.y + u * .02f)
    drawWinGlow(c, u * .5f, .7f, Color(0xFF7FF0D0))
    Cards.list("TS JS QS KS AS").forEachIndexed { k, card -> rotate((k - 2) * 13f, c + Offset(0f, u * .3f)) { drawCard(a, card, Offset(c.x - a.w / 2f, c.y - a.h * .72f), 1f, .2f) } }
}

